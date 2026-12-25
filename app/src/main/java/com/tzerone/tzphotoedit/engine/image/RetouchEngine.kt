package com.tzerone.tzphotoedit.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import com.tzerone.tzphotoedit.model.MediaImportHelper
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

object RetouchEngine {

    enum class RetouchMode(val label: String) {
        HEAL("Heal"),
        DODGE("Dodge"),
        BURN("Burn"),
        BLUR("Blur"),
        MOSAIC("Mosaic")
    }

    private class RetouchScratch {
        var srcBuf = IntArray(0)
        var outBuf = IntArray(0)

        fun ensureSize(size: Int) {
            if (srcBuf.size < size) {
                srcBuf = IntArray(size)
                outBuf = IntArray(size)
            }
        }
    }

    private val scratchHolder = ThreadLocal.withInitial { RetouchScratch() }

    class RetouchSession(
        val initialBmp: Bitmap,
        var workBmp: Bitmap,
        val w: Int,
        val h: Int
    ) {
        var hasChanges: Boolean = false
        fun reset() {
            if (initialBmp.isRecycled || workBmp.isRecycled) return
            val c = Canvas(workBmp)
            c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            c.drawBitmap(initialBmp, 0f, 0f, null)
            hasChanges = false
        }

        fun recycle() {
            if (!initialBmp.isRecycled) initialBmp.recycle()
            if (!workBmp.isRecycled) workBmp.recycle()
        }
    }

    fun createSession(src: Bitmap): RetouchSession {
        val swSrc = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            src.config == Bitmap.Config.HARDWARE
        ) {
            src.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            src
        }
        val maxSides = floatArrayOf(4096f, 3072f, 2560f, 2048f, 1536f)
        var lastOom: OutOfMemoryError? = null
        try {
            for (maxSide in maxSides) {
                var scaled: Bitmap? = null
                var work: Bitmap? = null
                try {
                    val scale = min(1f, maxSide / max(swSrc.width, swSrc.height).coerceAtLeast(1))
                    val w = (swSrc.width * scale).roundToInt().coerceAtLeast(16)
                    val h = (swSrc.height * scale).roundToInt().coerceAtLeast(16)
                    scaled = Bitmap.createScaledBitmap(swSrc, w, h, true)
                    work = if (scaled.config == Bitmap.Config.ARGB_8888 && scaled.isMutable) {
                        scaled.also { scaled = null }
                    } else {
                        scaled.copy(Bitmap.Config.ARGB_8888, true).also {
                            if (scaled !== swSrc && scaled?.isRecycled == false) scaled?.recycle()
                            scaled = null
                        }
                    }
                    val init = work.copy(Bitmap.Config.ARGB_8888, false)
                    return RetouchSession(init, work, w, h)
                } catch (oom: OutOfMemoryError) {
                    lastOom = oom
                    scaled?.let { if (it !== swSrc && !it.isRecycled) it.recycle() }
                    work?.let { if (it !== swSrc && !it.isRecycled) it.recycle() }
                    PixelLabRenderer.trimMemoryCritical()
                }
            }
            throw lastOom ?: OutOfMemoryError("Unable to allocate RetouchSession")
        } finally {
            if (swSrc !== src && !swSrc.isRecycled) swSrc.recycle()
        }
    }

    fun retouchSegment(
        bmp: Bitmap,
        mode: RetouchMode,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        radiusPx: Float,
        strengthPct: Int,
        opacityPct: Int = 100
    ) {
        if (bmp.isRecycled) return
        val r = max(3f, radiusPx)
        val dist = hypot(bx - ax, by - ay)
        val step = max(2f, r * 0.38f)
        val n = min(14, max(1, ceil(dist / step).toInt()))
        val dx = (bx - ax) / n
        val dy = (by - ay) / n
        val strength = strengthPct.coerceIn(5, 100) / 100f
        val opacity = opacityPct.coerceIn(1, 100) / 100f

        val pad = when (mode) {
            RetouchMode.HEAL -> max(6, (r * 0.35f).roundToInt())
            RetouchMode.BLUR -> 3
            else -> 1
        }
        val sx = max(0, floor(min(ax, bx) - r - pad).toInt())
        val sy = max(0, floor(min(ay, by) - r - pad).toInt())
        val ex = min(bmp.width, ceil(max(ax, bx) + r + pad).toInt())
        val ey = min(bmp.height, ceil(max(ay, by) + r + pad).toInt())
        val w = ex - sx
        val h = ey - sy
        if (w < 2 || h < 2) return

        val count = w * h
        val sc = scratchHolder.get() ?: RetouchScratch().also { scratchHolder.set(it) }
        sc.ensureSize(count)
        val src = sc.srcBuf
        val out = sc.outBuf
        bmp.getPixels(src, 0, w, sx, sy, w, h)
        System.arraycopy(src, 0, out, 0, count)
        for (i in 0..n) {
            retouchDabInRegion(src, out, sx, sy, w, h, mode, ax + dx * i, ay + dy * i, r, pad, strength, opacity)
            if (i < n) System.arraycopy(out, 0, src, 0, count)
        }
        bmp.setPixels(out, 0, w, sx, sy, w, h)
    }

    private fun retouchDabInRegion(
        src: IntArray,
        out: IntArray,
        sx: Int,
        sy: Int,
        w: Int,
        h: Int,
        mode: RetouchMode,
        cx: Float,
        cy: Float,
        r: Float,
        pad: Int,
        strength: Float,
        opacity: Float
    ) {
        val rr = r * r
        val block = max(4, (r * 0.28f).roundToInt())

        var ringR = 0
        var ringG = 0
        var ringB = 0
        var ringCnt = 0
        var bestPatchDx = 0
        var bestPatchDy = 0
        var hasBestPatch = false

        val localSy = max(0, floor(cy - r - pad - sy).toInt())
        val localEy = min(h - 1, ceil(cy + r + pad - sy).toInt())
        val localSx = max(0, floor(cx - r - pad - sx).toInt())
        val localEx = min(w - 1, ceil(cx + r + pad - sx).toInt())
        if (localEy < localSy || localEx < localSx) return

        val centerLx = (cx - sx).roundToInt().coerceIn(0, w - 1)
        val centerLy = (cy - sy).roundToInt().coerceIn(0, h - 1)

        if (mode == RetouchMode.HEAL) {
            val innerR2 = rr * 0.80f
            val outerR2 = (r + pad) * (r + pad)
            for (y in localSy..localEy step 2) {
                val wy = sy + y + 0.5f - cy
                val wy2 = wy * wy
                val row = y * w
                for (x in localSx..localEx step 2) {
                    val wx = sx + x + 0.5f - cx
                    val d2 = wx * wx + wy2
                    if (d2 in innerR2..outerR2) {
                        val px = src[row + x]
                        val a = (px ushr 24) and 0xFF
                        if (a > 16) {
                            ringR += (px ushr 16) and 0xFF
                            ringG += (px ushr 8) and 0xFF
                            ringB += px and 0xFF
                            ringCnt++
                        }
                    }
                }
            }
            // Pick best-matching texture donor offset from 8 surrounding ring directions
            val avgR = if (ringCnt > 0) ringR.toFloat() / ringCnt else 128f
            val avgG = if (ringCnt > 0) ringG.toFloat() / ringCnt else 128f
            val avgB = if (ringCnt > 0) ringB.toFloat() / ringCnt else 128f
            val sampleDist = (r * 1.15f).roundToInt().coerceAtLeast(3)
            var bestScore = Float.MAX_VALUE
            val dirs = intArrayOf(1, 0, -1, 0, 0, 1, 0, -1, 1, 1, -1, 1, 1, -1, -1, -1)
            for (d in 0 until 8) {
                val dx = (dirs[d * 2] * sampleDist * if (d >= 4) 707 else 1000) / 1000
                val dy = (dirs[d * 2 + 1] * sampleDist * if (d >= 4) 707 else 1000) / 1000
                val sx0 = centerLx + dx
                val sy0 = centerLy + dy
                if (sx0 in 1 until w - 1 && sy0 in 1 until h - 1) {
                    val sp = src[sy0 * w + sx0]
                    if (((sp ushr 24) and 0xFF) > 24) {
                        val dr = ((sp ushr 16) and 0xFF) - avgR
                        val dg = ((sp ushr 8) and 0xFF) - avgG
                        val db = (sp and 0xFF) - avgB
                        val score = dr * dr + dg * dg + db * db
                        if (score < bestScore) {
                            bestScore = score
                            bestPatchDx = dx
                            bestPatchDy = dy
                            hasBestPatch = true
                        }
                    }
                }
            }
        }
        val avgRingR = if (ringCnt > 0) ringR.toFloat() / ringCnt else 0f
        val avgRingG = if (ringCnt > 0) ringG.toFloat() / ringCnt else 0f
        val avgRingB = if (ringCnt > 0) ringB.toFloat() / ringCnt else 0f

        for (y in localSy..localEy) {
            val wy = sy + y + 0.5f - cy
            val wy2 = wy * wy
            val row = y * w
            for (x in localSx..localEx) {
                val wx = sx + x + 0.5f - cx
                val d2 = wx * wx + wy2
                if (d2 >= rr) continue
                val t = (1f - sqrt(d2) / r).coerceIn(0f, 1f)
                // Smoothstep Hermite falloff for seamless feathering with zero harsh rings
                val falloff = t * t * (3f - 2f * t)
                val f = falloff * strength * opacity
                val idx = row + x
                val px = src[idx]
                val a = (px ushr 24) and 0xFF
                if (a == 0) continue
                val r0 = (px ushr 16) and 0xFF
                val g0 = (px ushr 8) and 0xFF
                val b0 = px and 0xFF

                when (mode) {
                    RetouchMode.HEAL -> {
                        // Texture-preserving patch healing: combines matched donor grain with ring tone
                        var donorR = avgRingR
                        var donorG = avgRingG
                        var donorB = avgRingB
                        if (hasBestPatch) {
                            val dx = (x + bestPatchDx).coerceIn(0, w - 1)
                            val dy = (y + bestPatchDy).coerceIn(0, h - 1)
                            val dp = src[dy * w + dx]
                            if (((dp ushr 24) and 0xFF) > 16) {
                                val dr = ((dp ushr 16) and 0xFF).toFloat()
                                val dg = ((dp ushr 8) and 0xFF).toFloat()
                                val db = (dp and 0xFF).toFloat()
                                // Match donor texture brightness smoothly to surrounding clean ring
                                donorR = if (ringCnt > 0) (dr * 0.58f + avgRingR * 0.42f) else dr
                                donorG = if (ringCnt > 0) (dg * 0.58f + avgRingG * 0.42f) else dg
                                donorB = if (ringCnt > 0) (db * 0.58f + avgRingB * 0.42f) else db
                            }
                        } else {
                            var sr = 0; var sg = 0; var sb = 0; var cnt = 0
                            val kx0 = max(0, x - 3)
                            val kx1 = min(w - 1, x + 3)
                            val ky0 = max(0, y - 3)
                            val ky1 = min(h - 1, y + 3)
                            for (ky in ky0..ky1 step 2) {
                                val kRow = ky * w
                                for (kx in kx0..kx1 step 2) {
                                    val kp = src[kRow + kx]
                                    if (((kp ushr 24) and 0xFF) > 16) {
                                        sr += (kp ushr 16) and 0xFF
                                        sg += (kp ushr 8) and 0xFF
                                        sb += kp and 0xFF
                                        cnt++
                                    }
                                }
                            }
                            if (cnt > 0) {
                                donorR = if (ringCnt > 0) ((sr / cnt) * 0.55f + avgRingR * 0.45f) else (sr / cnt).toFloat()
                                donorG = if (ringCnt > 0) ((sg / cnt) * 0.55f + avgRingG * 0.45f) else (sg / cnt).toFloat()
                                donorB = if (ringCnt > 0) ((sb / cnt) * 0.55f + avgRingB * 0.45f) else (sb / cnt).toFloat()
                            }
                        }
                        val blend = (f * 0.94f).coerceIn(0f, 1f)
                        val rc = (r0 + (donorR - r0) * blend).roundToInt().coerceIn(0, 255)
                        val gc = (g0 + (donorG - g0) * blend).roundToInt().coerceIn(0, 255)
                        val bc = (b0 + (donorB - b0) * blend).roundToInt().coerceIn(0, 255)
                        out[idx] = (a shl 24) or (rc shl 16) or (gc shl 8) or bc
                    }
                    RetouchMode.DODGE -> {
                        // Tonal-protected midtone dodge curve prevents blown-out highlights
                        val luma = (0.299f * r0 + 0.587f * g0 + 0.114f * b0) / 255f
                        val midWeight = 0.22f + 0.78f * (4f * luma * (1f - luma)).coerceIn(0f, 1f)
                        val lift = f * 0.34f * midWeight
                        val rc = (r0 + (255f - r0) * lift).roundToInt().coerceIn(0, 255)
                        val gc = (g0 + (255f - g0) * lift).roundToInt().coerceIn(0, 255)
                        val bc = (b0 + (255f - b0) * lift).roundToInt().coerceIn(0, 255)
                        out[idx] = (a shl 24) or (rc shl 16) or (gc shl 8) or bc
                    }
                    RetouchMode.BURN -> {
                        // Tonal-protected midtone burn curve preserves shadow detail without crushing to black
                        val luma = (0.299f * r0 + 0.587f * g0 + 0.114f * b0) / 255f
                        val midWeight = 0.24f + 0.76f * (4f * luma * (1f - luma)).coerceIn(0f, 1f)
                        val darken = f * 0.32f * midWeight
                        val rc = (r0 * (1f - darken)).roundToInt().coerceIn(0, 255)
                        val gc = (g0 * (1f - darken)).roundToInt().coerceIn(0, 255)
                        val bc = (b0 * (1f - darken)).roundToInt().coerceIn(0, 255)
                        out[idx] = (a shl 24) or (rc shl 16) or (gc shl 8) or bc
                    }
                    RetouchMode.BLUR -> {
                        // Edge-preserving bilateral-weighted 5x5 Gaussian blur
                        var sr = 0f; var sg = 0f; var sb = 0f; var wSum = 0f
                        val kx0 = max(0, x - 2)
                        val kx1 = min(w - 1, x + 2)
                        val ky0 = max(0, y - 2)
                        val ky1 = min(h - 1, y + 2)
                        for (ky in ky0..ky1) {
                            val kRow = ky * w
                            val dy2 = (ky - y) * (ky - y)
                            for (kx in kx0..kx1) {
                                val kp = src[kRow + kx]
                                if (((kp ushr 24) and 0xFF) == 0) continue
                                val kr = (kp ushr 16) and 0xFF
                                val kg = (kp ushr 8) and 0xFF
                                val kb = kp and 0xFF
                                val dx2 = (kx - x) * (kx - x)
                                val spatialW = 1f / (1f + 0.28f * (dx2 + dy2))
                                val dr = kr - r0; val dg = kg - g0; val db = kb - b0
                                val rangeW = 1f / (1f + (dr * dr + dg * dg + db * db) * 0.00045f)
                                val kw = spatialW * rangeW
                                sr += kr * kw
                                sg += kg * kw
                                sb += kb * kw
                                wSum += kw
                            }
                        }
                        if (wSum > 0.001f) {
                            val blend = (f * 0.90f).coerceIn(0f, 1f)
                            val rc = (r0 + (sr / wSum - r0) * blend).roundToInt().coerceIn(0, 255)
                            val gc = (g0 + (sg / wSum - g0) * blend).roundToInt().coerceIn(0, 255)
                            val bc = (b0 + (sb / wSum - b0) * blend).roundToInt().coerceIn(0, 255)
                            out[idx] = (a shl 24) or (rc shl 16) or (gc shl 8) or bc
                        }
                    }
                    RetouchMode.MOSAIC -> {
                        // True tile-averaged mosaic with smooth feather edge blending
                        val tx0 = ((((sx + x) / block) * block) - sx).coerceIn(0, w - 1)
                        val ty0 = ((((sy + y) / block) * block) - sy).coerceIn(0, h - 1)
                        val tx1 = min(w - 1, tx0 + block - 1)
                        val ty1 = min(h - 1, ty0 + block - 1)
                        var mrSum = 0; var mgSum = 0; var mbSum = 0; var mCnt = 0
                        val mStep = max(1, block / 4)
                        var ty = ty0
                        while (ty <= ty1) {
                            val mRow = ty * w
                            var tx = tx0
                            while (tx <= tx1) {
                                val mp = src[mRow + tx]
                                if (((mp ushr 24) and 0xFF) > 16) {
                                    mrSum += (mp ushr 16) and 0xFF
                                    mgSum += (mp ushr 8) and 0xFF
                                    mbSum += mp and 0xFF
                                    mCnt++
                                }
                                tx += mStep
                            }
                            ty += mStep
                        }
                        val mr = if (mCnt > 0) mrSum / mCnt else r0
                        val mg = if (mCnt > 0) mgSum / mCnt else g0
                        val mb = if (mCnt > 0) mbSum / mCnt else b0
                        val blend = (falloff * opacity).coerceIn(0f, 1f)
                        val rc = (r0 + (mr - r0) * blend).roundToInt().coerceIn(0, 255)
                        val gc = (g0 + (mg - g0) * blend).roundToInt().coerceIn(0, 255)
                        val bc = (b0 + (mb - b0) * blend).roundToInt().coerceIn(0, 255)
                        out[idx] = (a shl 24) or (rc shl 16) or (gc shl 8) or bc
                    }
                }
            }
        }
    }

    fun saveRetouchBitmap(context: Context, bmp: Bitmap): String? {
        if (bmp.isRecycled) return null
        return runCatching {
            val dir = File(context.filesDir, "media").apply { mkdirs() }
            val file = File(dir, "retouch_${System.currentTimeMillis()}_${MediaImportHelper.nextSequenceId()}.webp")
            FileOutputStream(file).use { out ->
                val fmt = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSLESS
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                bmp.compress(fmt, 100, out)
            }
            file.absolutePath
        }.getOrNull()
    }
}
