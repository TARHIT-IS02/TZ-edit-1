package com.tzerone.tzphotoedit.engine

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import org.tensorflow.lite.Interpreter
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Google AI Edge LiteRT (`com.google.ai.edge.litert:litert:1.4.2`) inference engine for the
 * embedded U2NetP (`u2netp.tflite`, ~4.36 MB) salient object / background removal model.
 *
 * Loads `app/src/main/assets/background_remover/u2netp.tflite` via zero-copy memory mapping,
 * runs NHWC float32 inference off the main thread, reads the fused primary `d0` output
 * (`PartitionedCall:0`), and produces a crisp full-resolution `[0..255]` alpha mask.
 */
object U2NetpEngine {

    const val ACTIVE_MODEL_LABEL: String = "U2NetP (LiteRT • 320×320)"

    internal val ASSET_CANDIDATES = arrayOf(
        "background_remover/u2netp.tflite",
        "u2netp.tflite"
    )

    internal const val MODEL_INPUT_SIZE = 320
    internal const val MEAN_R = 0.485f
    internal const val MEAN_G = 0.456f
    internal const val MEAN_B = 0.406f
    internal const val STD_R = 0.229f
    internal const val STD_G = 0.224f
    internal const val STD_B = 0.225f

    private val modelLock = Any()
    private val inferenceLock = Any()

    @Volatile
    private var cachedInterpreter: Interpreter? = null
    @Volatile
    private var cachedModelBuffer: ByteBuffer? = null
    @Volatile
    private var primaryOutputIndex: Int = 0
    @Volatile
    private var outputCount: Int = 1
    @Volatile
    private var inputWidth: Int = MODEL_INPUT_SIZE
    @Volatile
    private var inputHeight: Int = MODEL_INPUT_SIZE
    @Volatile
    private var outputWidth: Int = MODEL_INPUT_SIZE
    @Volatile
    private var outputHeight: Int = MODEL_INPUT_SIZE

    private val cachedSubjectMasks = object : LruCache<String, ByteArray>(4) {}

    fun trimMemory() {
        synchronized(inferenceLock) {
            synchronized(modelLock) {
                runCatching { cachedInterpreter?.close() }
                cachedInterpreter = null
                cachedModelBuffer = null
            }
        }
        cachedSubjectMasks.evictAll()
    }

    fun prewarmWeights(context: Context) {
        runCatching { getOrCreateInterpreter(context.applicationContext) }
    }

    fun segmentSubjectMaskCached(
        context: Context,
        src: Bitmap,
        cacheKey: String,
        inputSize: Int = defaultInputSize(),
        isCancelled: () -> Boolean = { false }
    ): ByteArray? {
        cachedSubjectMasks.get(cacheKey)?.let { cached ->
            if (cached.size == src.width * src.height) return cached.copyOf()
        }
        val mask = segmentSubjectMask(context, src, inputSize, isCancelled) ?: return null
        if (mask.size == src.width * src.height) {
            cachedSubjectMasks.put(cacheKey, mask)
        }
        return mask.copyOf()
    }

    fun isModelAvailable(context: Context): Boolean {
        val am = context.assets
        for (path in ASSET_CANDIDATES) {
            val ok = runCatching {
                am.open(path).use { true }
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    /**
     * Runs U2NetP LiteRT foreground segmentation on [src] and returns a full-resolution
     * `[0..255]` alpha mask `ByteArray` (`src.width * src.height`), or `null` if
     * cancelled or if the model asset cannot be loaded.
     *
     * Must be called from a background thread.
     */
    fun segmentSubjectMask(
        context: Context,
        src: Bitmap,
        inputSize: Int = defaultInputSize(),
        isCancelled: () -> Boolean = { false }
    ): ByteArray? {
        if (src.isRecycled || src.width <= 0 || src.height <= 0) return null
        if (isCancelled()) return null

        val interpreter = getOrCreateInterpreter(context.applicationContext) ?: return null
        if (isCancelled()) return null

        val inW = inputWidth.coerceAtLeast(64)
        val inH = inputHeight.coerceAtLeast(64)
        val outW = outputWidth.coerceAtLeast(64)
        val outH = outputHeight.coerceAtLeast(64)

        val inputBuffer = preprocessBitmapNhwc(src, inW, inH) ?: return null
        if (isCancelled()) return null

        val rawProb: FloatArray = synchronized(inferenceLock) {
            val active = cachedInterpreter ?: interpreter
            val count = outputCount.coerceAtLeast(1)
            val primaryIdx = primaryOutputIndex.coerceIn(0, count - 1)
            val outputsMap = HashMap<Int, Any>(count)
            val primaryOut = Array(1) { Array(outH) { Array(outW) { FloatArray(1) } } }
            for (i in 0 until count) {
                outputsMap[i] = if (i == primaryIdx) {
                    primaryOut
                } else {
                    val shape = runCatching { active.getOutputTensor(i).shape() }.getOrNull()
                    val oh = shape?.getOrNull(1)?.takeIf { it > 0 } ?: outH
                    val ow = shape?.getOrNull(2)?.takeIf { it > 0 } ?: outW
                    val oc = shape?.getOrNull(3)?.takeIf { it > 0 } ?: 1
                    Array(1) { Array(oh) { Array(ow) { FloatArray(oc) } } }
                }
            }
            try {
                inputBuffer.rewind()
                active.runForMultipleInputsOutputs(arrayOf(inputBuffer), outputsMap)
            } catch (_: Throwable) {
                return null
            }

            val flat = FloatArray(outW * outH)
            val hArr = primaryOut[0]
            var k = 0
            for (y in 0 until outH) {
                val row = hArr[y]
                for (x in 0 until outW) {
                    flat[k++] = row[x][0]
                }
            }
            flat
        }

        if (isCancelled()) return null
        normalizeSaliencyInPlace(rawProb)
        return upsampleAndRefineMask(rawProb, outW, outH, src.width, src.height, isCancelled)
    }

    internal fun defaultInputSize(): Int = MODEL_INPUT_SIZE

    private fun getOrCreateInterpreter(context: Context): Interpreter? {
        cachedInterpreter?.let { return it }
        synchronized(modelLock) {
            cachedInterpreter?.let { return it }
            val modelBuf = loadModelBuffer(context) ?: return null
            return try {
                val cores = Runtime.getRuntime().availableProcessors()
                val options = Interpreter.Options().apply {
                    setNumThreads(min(4, max(2, cores - 1)))
                }
                val interp = Interpreter(modelBuf, options)
                val inShape = interp.getInputTensor(0).shape()
                if (inShape.size == 4) {
                    inputHeight = inShape[1].takeIf { it > 0 } ?: MODEL_INPUT_SIZE
                    inputWidth = inShape[2].takeIf { it > 0 } ?: MODEL_INPUT_SIZE
                } else {
                    inputHeight = MODEL_INPUT_SIZE
                    inputWidth = MODEL_INPUT_SIZE
                }

                val oCount = interp.outputTensorCount.coerceAtLeast(1)
                outputCount = oCount
                var bestIdx = 0
                for (i in 0 until oCount) {
                    val tName = runCatching { interp.getOutputTensor(i).name() }.getOrNull().orEmpty()
                    if (tName.endsWith(":0") || tName.equals("d0", ignoreCase = true)) {
                        bestIdx = i
                        break
                    }
                }
                primaryOutputIndex = bestIdx
                val outShape = interp.getOutputTensor(bestIdx).shape()
                if (outShape.size >= 3) {
                    outputHeight = outShape[1].takeIf { it > 0 } ?: MODEL_INPUT_SIZE
                    outputWidth = outShape[2].takeIf { it > 0 } ?: MODEL_INPUT_SIZE
                } else {
                    outputHeight = MODEL_INPUT_SIZE
                    outputWidth = MODEL_INPUT_SIZE
                }

                cachedModelBuffer = modelBuf
                cachedInterpreter = interp
                interp
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun loadModelBuffer(context: Context): ByteBuffer? {
        val am = context.assets
        for (path in ASSET_CANDIDATES) {
            // Fast path: zero-copy mmap when asset is stored uncompressed (`noCompress += "tflite"`)
            val mapped = runCatching {
                am.openFd(path).use { afd ->
                    FileInputStream(afd.fileDescriptor).use { fis ->
                        val channel = fis.channel
                        channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
                    }
                }
            }.getOrNull()
            if (mapped != null) return mapped

            // Safe fallback if asset happens to be compressed
            val copied = runCatching {
                am.open(path).use { input ->
                    val baos = ByteArrayOutputStream(4 * 1024 * 1024)
                    val tmp = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(tmp)
                        if (n <= 0) break
                        baos.write(tmp, 0, n)
                    }
                    val bytes = baos.toByteArray()
                    ByteBuffer.allocateDirect(bytes.size).apply {
                        order(ByteOrder.nativeOrder())
                        put(bytes)
                        rewind()
                    }
                }
            }.getOrNull()
            if (copied != null) return copied
        }
        return null
    }

    private fun preprocessBitmapNhwc(src: Bitmap, width: Int, height: Int): ByteBuffer? {
        val scaled = if (src.width == width && src.height == height) {
            src
        } else {
            runCatching { Bitmap.createScaledBitmap(src, width, height, true) }.getOrNull() ?: return null
        }
        val n = width * height
        val px = IntArray(n)
        return try {
            scaled.getPixels(px, 0, width, 0, 0, width, height)
            var maxVal = 0f
            for (i in 0 until n) {
                val c = px[i]
                val r = ((c ushr 16) and 0xFF).toFloat()
                val g = ((c ushr 8) and 0xFF).toFloat()
                val b = (c and 0xFF).toFloat()
                if (r > maxVal) maxVal = r
                if (g > maxVal) maxVal = g
                if (b > maxVal) maxVal = b
            }
            val invMax = if (maxVal > 1e-5f) 1f / maxVal else 1f / 255f

            val buf = ByteBuffer.allocateDirect(4 * 3 * n).apply {
                order(ByteOrder.nativeOrder())
            }
            for (i in 0 until n) {
                val c = px[i]
                val a = ((c ushr 24) and 0xFF) / 255f
                val r = (((c ushr 16) and 0xFF) * a) * invMax
                val g = (((c ushr 8) and 0xFF) * a) * invMax
                val b = ((c and 0xFF) * a) * invMax
                buf.putFloat((r - MEAN_R) / STD_R)
                buf.putFloat((g - MEAN_G) / STD_G)
                buf.putFloat((b - MEAN_B) / STD_B)
            }
            buf.rewind()
            buf
        } finally {
            if (scaled !== src && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    private fun normalizeSaliencyInPlace(prob: FloatArray) {
        if (prob.isEmpty()) return
        var minV = Float.POSITIVE_INFINITY
        var maxV = Float.NEGATIVE_INFINITY
        for (v in prob) {
            val finite = if (v.isFinite()) v else 0f
            if (finite < minV) minV = finite
            if (finite > maxV) maxV = finite
        }
        // Apply sigmoid if the model emitted raw logits outside [0, 1]
        if (minV < -0.05f || maxV > 1.05f) {
            minV = Float.POSITIVE_INFINITY
            maxV = Float.NEGATIVE_INFINITY
            for (i in prob.indices) {
                val raw = if (prob[i].isFinite()) prob[i] else 0f
                val sig = (1.0 / (1.0 + exp(-raw.coerceIn(-40f, 40f).toDouble()))).toFloat()
                prob[i] = sig
                if (sig < minV) minV = sig
                if (sig > maxV) maxV = sig
            }
        }
        val span = maxV - minV
        if (span > 1e-4f) {
            val invSpan = 1f / span
            for (i in prob.indices) {
                val v = if (prob[i].isFinite()) prob[i] else 0f
                prob[i] = ((v - minV) * invSpan).coerceIn(0f, 1f)
            }
        } else {
            for (i in prob.indices) {
                val v = if (prob[i].isFinite()) prob[i] else 0f
                prob[i] = v.coerceIn(0f, 1f)
            }
        }
    }

    internal fun upsampleAndRefineMask(
        prob: FloatArray,
        pw: Int,
        ph: Int,
        dstW: Int,
        dstH: Int,
        isCancelled: () -> Boolean
    ): ByteArray? {
        val out = ByteArray(dstW * dstH)
        val scaleX = if (dstW > 1) (pw - 1).toFloat() / (dstW - 1).toFloat() else 0f
        val scaleY = if (dstH > 1) (ph - 1).toFloat() / (dstH - 1).toFloat() else 0f

        for (y in 0 until dstH) {
            if ((y and 63) == 0 && isCancelled()) return null
            val sy = (y * scaleY).coerceIn(0f, (ph - 1).toFloat())
            val y0 = sy.toInt()
            val y1 = min(y0 + 1, ph - 1)
            val fy = sy - y0
            val fy0 = 1f - fy
            val r0 = y0 * pw
            val r1 = y1 * pw
            val dstRow = y * dstW
            for (x in 0 until dstW) {
                val sx = (x * scaleX).coerceIn(0f, (pw - 1).toFloat())
                val x0 = sx.toInt()
                val x1 = min(x0 + 1, pw - 1)
                val fx = sx - x0
                val top = prob[r0 + x0] * (1f - fx) + prob[r0 + x1] * fx
                val bot = prob[r1 + x0] * (1f - fx) + prob[r1 + x1] * fx
                val p = top * fy0 + bot * fy

                // Clean background noise & keep crisp anti-aliased transition band
                val refined = when {
                    p <= 0.08f -> 0f
                    p >= 0.86f -> 1f
                    else -> {
                        val t = (p - 0.08f) / (0.86f - 0.08f)
                        t * t * (3f - 2f * t)
                    }
                }
                out[dstRow + x] = (refined * 255f).roundToInt().coerceIn(0, 255).toByte()
            }
        }
        return out
    }
}
