package com.tzerone.tzphotoedit.ui.dialogs

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import com.tzerone.tzphotoedit.R
import com.tzerone.tzphotoedit.engine.AdvanceImageResampler
import com.tzerone.tzphotoedit.engine.MultiSelectAndArtboardMath
import com.tzerone.tzphotoedit.engine.PixelLabRenderer
import com.tzerone.tzphotoedit.engine.RenderCacheManager
import com.tzerone.tzphotoedit.engine.render.RenderPools
import com.tzerone.tzphotoedit.model.AdvanceSizeSettings
import com.tzerone.tzphotoedit.model.AppDefaults
import com.tzerone.tzphotoedit.model.AppSettingsStore
import com.tzerone.tzphotoedit.model.AppStorageManager
import com.tzerone.tzphotoedit.model.ArtboardState
import com.tzerone.tzphotoedit.model.BackgroundType
import com.tzerone.tzphotoedit.model.ImageLayer
import com.tzerone.tzphotoedit.model.ProjectState
import com.tzerone.tzphotoedit.ui.AdvanceDialogs
import com.tzerone.tzphotoedit.ui.CompactDropdown
import com.tzerone.tzphotoedit.ui.ThemeManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

internal fun ExportAndSizeDialogs.showExportDialogImpl(
        context: Context,
        project: ProjectState,
        initialExportScope: Int = 0,
        onAdvanceSettingsUpdated: ((AdvanceSizeSettings) -> Unit)? = null
) {
    if (!isUiAlive(context)) return
    val dark = ThemeManager.isDark(context)
    val artboards = project.effectiveArtboards()
    val activeAb = project.activeArtboard()
    val hasMultiArtboards = artboards.size > 1
    var exportScope = if (hasMultiArtboards) initialExportScope.coerceIn(0, 2) else 0 // 0 = Active Artboard, 1 = All Artboards (Images), 2 = All Artboards (ZIP)

    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        isFocusableInTouchMode = true
        requestFocus()
        setPadding(DialogUiHelpers.dp(context, 2), DialogUiHelpers.dp(context, 4), DialogUiHelpers.dp(context, 2), DialogUiHelpers.dp(context, 4))
    }
    lateinit var exportScaffold: ThemeManager.UnifiedPopupScaffold
    val parentExportHeight: () -> Int = {
        exportScaffold.rootCard.height.takeIf { it > 0 } ?: ThemeManager.standardPopupDialogHeight(context)
    }

    var activeAdv = project.advanceSize ?: AdvanceSizeSettings(
        width = activeAb.width.coerceAtLeast(1),
        height = activeAb.height.coerceAtLeast(1),
        dpi = project.dpi.coerceIn(1f, 99999f),
        resample = true,
        methodCode = AdvanceImageResampler.ResampleMethod.AUTO.code,
        reduceNoisePct = 0,
        fitKey = "orig"
    )
    var isAdvancedSelected = false

    val initSettings = AppSettingsStore.get(context)
    fun presetKeyForLabel(label: String): String = when {
        label.equals("Original", ignoreCase = true) -> "original"
        label.startsWith("Default", ignoreCase = true) -> "default"
        label.equals("Custom", ignoreCase = true) -> "custom"
        label.startsWith("Low", ignoreCase = true) -> "low"
        label.startsWith("Medium", ignoreCase = true) -> "medium"
        label.startsWith("High", ignoreCase = true) -> "high"
        label.startsWith("Very High", ignoreCase = true) -> "very_high"
        label.startsWith("Ultra", ignoreCase = true) -> "ultra"
        label.equals("Advanced", ignoreCase = true) -> "advanced"
        else -> "default"
    }
    fun presetIdForSetting(code: String): String = when (code.uppercase(Locale.US)) {
        "ORIGINAL" -> "original"
        "LOW" -> "low"
        "MEDIUM", "1K" -> "medium"
        "HIGH", "2K" -> "high"
        "VERY_HIGH", "4K" -> "very_high"
        "ULTRA", "8K" -> "ultra"
        else -> "default"
    }
    fun formatIdForSetting(code: String): String = when (code.uppercase(Locale.US)) {
        "JPG" -> "0"
        "PNG" -> "1"
        "WEBP" -> "2"
        else -> if (activeAb.background.type == BackgroundType.TRANSPARENT) "1" else "0"
    }
    fun readRawUriDims(uri: String?): Pair<Int, Int>? {
        if (uri.isNullOrBlank()) return null
        return runCatching {
            val appCtx = context.applicationContext
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            RenderPools.openUriStream(appCtx, uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return@runCatching null
            val orient = runCatching {
                RenderPools.openUriStream(appCtx, uri)?.use { s ->
                    android.media.ExifInterface(s).getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL
                    )
                }
            }.getOrNull() ?: android.media.ExifInterface.ORIENTATION_NORMAL
            val swapped = orient == android.media.ExifInterface.ORIENTATION_ROTATE_90 ||
                orient == android.media.ExifInterface.ORIENTATION_ROTATE_270 ||
                orient == android.media.ExifInterface.ORIENTATION_TRANSPOSE ||
                orient == android.media.ExifInterface.ORIENTATION_TRANSVERSE
            if (swapped) opts.outHeight to opts.outWidth else opts.outWidth to opts.outHeight
        }.getOrNull()
    }
    fun resolveOriginalDimsForArtboard(ab: ArtboardState): Pair<Int, Int> {
        val bgDims = if (ab.background.type == BackgroundType.IMAGE) readRawUriDims(ab.background.imageUri) else null
        val abLayers = if (artboards.size <= 1) {
            project.layers
        } else {
            val containedIds = MultiSelectAndArtboardMath.findContainedLayerIds(ab, project.layers)
            project.layers.filter { it.id in containedIds }
        }
        val primaryImgLayer = abLayers
            .filterIsInstance<ImageLayer>()
            .filter { !project.isLayerEffectivelyHidden(it) && it.uriString.isNotBlank() }
            .maxByOrNull { it.width * it.height }
        val primaryImgDims = primaryImgLayer?.let { readRawUriDims(it.uriString) }
        return MultiSelectAndArtboardMath.computeOriginalExportDimensions(
            abW = ab.width,
            abH = ab.height,
            bgImageW = bgDims?.first ?: 0,
            bgImageH = bgDims?.second ?: 0,
            bgRotationDeg = ab.background.imageRotation,
            primaryImgW = primaryImgDims?.first ?: 0,
            primaryImgH = primaryImgDims?.second ?: 0,
            maxDim = AdvanceImageResampler.MAX_DIM
        )
    }

    val formats = context.resources.getStringArray(R.array.image_format)
    val formatItems = formats.mapIndexed { idx, label ->
        CompactDropdown.Item(id = idx.toString(), label = label, displayLabel = label)
    }
    val initFmtId = formatIdForSetting(initSettings.exportDefaultFormat)
    val formatDropdown = CompactDropdown.create(context, formatItems, initFmtId) {}

    val etW = EditText(context).apply {
        inputType = InputType.TYPE_CLASS_NUMBER
        isSingleLine = true
        maxLines = 1
        minimumHeight = DialogUiHelpers.dp(context, 44)
        gravity = Gravity.CENTER_VERTICAL
        imeOptions = EditorInfo.IME_ACTION_DONE
        setText(activeAb.width.toString())
        DialogUiHelpers.styleEditText(context, this, dark)
    }
    val etH = EditText(context).apply {
        inputType = InputType.TYPE_CLASS_NUMBER
        isSingleLine = true
        maxLines = 1
        minimumHeight = DialogUiHelpers.dp(context, 44)
        gravity = Gravity.CENTER_VERTICAL
        imeOptions = EditorInfo.IME_ACTION_DONE
        setText(activeAb.height.toString())
        DialogUiHelpers.styleEditText(context, this, dark)
    }

    val tvAdvSummary = TextView(context).apply {
        textSize = 11.5f
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(ThemeManager.textSecondary(dark))
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = DialogUiHelpers.dp(context, 8)
        }
    }
    val btnEditAdv = TextView(context).apply {
        text = "Edit"
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        isSingleLine = true
        setTextColor(ThemeManager.accentPrimary(dark))
        gravity = Gravity.CENTER
        background = ThemeManager.pillDrawable(context, dark, active = false, radiusDp = 8)
        setPadding(DialogUiHelpers.dp(context, 12), DialogUiHelpers.dp(context, 6), DialogUiHelpers.dp(context, 12), DialogUiHelpers.dp(context, 6))
    }
    val advInfoRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply {
            setColor(ThemeManager.panelSecondaryBg(dark))
            cornerRadius = DialogUiHelpers.dp(context, 8).toFloat()
            if (dark) setStroke(DialogUiHelpers.dp(context, 1), ThemeManager.borderColor(true))
        }
        setPadding(DialogUiHelpers.dp(context, 10), DialogUiHelpers.dp(context, 7), DialogUiHelpers.dp(context, 10), DialogUiHelpers.dp(context, 7))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = DialogUiHelpers.dp(context, 8) }
        visibility = View.GONE
        addView(tvAdvSummary)
        addView(btnEditAdv)
    }

    fun syncAdvSummaryText() {
        val m = AdvanceImageResampler.ResampleMethod.entries.find { it.code == activeAdv.methodCode }
            ?: AdvanceImageResampler.ResampleMethod.AUTO
        val dpiInt = activeAdv.dpi.roundToInt()
        val modeLbl = if (activeAdv.resample) m.label else "No Resample"
        val noiseSuffix = if (activeAdv.resample && activeAdv.reduceNoisePct > 0) " • Noise ${activeAdv.reduceNoisePct}%" else ""
        tvAdvSummary.text = "${activeAdv.width}×${activeAdv.height} px • $dpiInt DPI • $modeLbl$noiseSuffix"
    }
    syncAdvSummaryText()

    btnEditAdv.setOnClickListener {
        AdvanceDialogs.showAdvanceImageSizeDialog(
            context = context,
            project = project.copy(advanceSize = activeAdv),
            applyCanvasResize = false,
            initialSettings = activeAdv,
            fixedHeight = parentExportHeight()
        ) { updated ->
            val saved = updated.advanceSize ?: return@showAdvanceImageSizeDialog
            activeAdv = saved
            etW.setText(saved.width.toString())
            etH.setText(saved.height.toString())
            syncAdvSummaryText()
            onAdvanceSettingsUpdated?.invoke(saved)
        }
    }

    val mainHandler = Handler(Looper.getMainLooper())
    var exportDialogDismissed = false
    var userEditedDims = false
    var isProgrammaticDimUpdate = false
    var originalDimsReqToken = 0

    fun setDimsProgrammatic(w: Int, h: Int) {
        isProgrammaticDimUpdate = true
        etW.setText(w.toString())
        etH.setText(h.toString())
        isProgrammaticDimUpdate = false
    }
    val dimWatcher = object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: android.text.Editable?) {
            if (!isProgrammaticDimUpdate) {
                userEditedDims = true
            }
        }
    }
    etW.addTextChangedListener(dimWatcher)
    etH.addTextChangedListener(dimWatcher)

    val presets = context.resources.getStringArray(R.array.quality_presets)
    val qualityItems = presets.map { label ->
        val key = presetKeyForLabel(label)
        CompactDropdown.Item(id = key, label = label, displayLabel = label)
    }
    lateinit var qualityDropdown: CompactDropdown.Controller
    fun applyQualitySelection(presetKey: String) {
        isAdvancedSelected = (presetKey == "advanced")
        advInfoRow.visibility = if (isAdvancedSelected) View.VISIBLE else View.GONE
        userEditedDims = false
        originalDimsReqToken++
        if (isAdvancedSelected) {
            val adv = project.advanceSize ?: activeAdv
            activeAdv = adv
            setDimsProgrammatic(adv.width, adv.height)
            syncAdvSummaryText()
            return
        }
        if (presetKey == "original") {
            val reqToken = originalDimsReqToken
            setDimsProgrammatic(activeAb.width, activeAb.height)
            val abSnap = activeAb
            RenderCacheManager.ioExecutor.execute {
                try {
                    val (w, h) = resolveOriginalDimsForArtboard(abSnap)
                    mainHandler.post {
                        if (!exportDialogDismissed &&
                            isUiAlive(context) &&
                            reqToken == originalDimsReqToken &&
                            qualityDropdown.selectedId == "original" &&
                            !userEditedDims
                        ) {
                            setDimsProgrammatic(w, h)
                        }
                    }
            
                } catch (_: OutOfMemoryError) {
                    com.tzerone.tzphotoedit.engine.PixelLabRenderer.trimMemoryCritical()
                } catch (_: Throwable) {}
            }
            return
        }
        if (presetKey == "default") {
            setDimsProgrammatic(activeAb.width, activeAb.height)
            return
        }
        val targetBase = when (presetKey) {
            "low" -> AppDefaults.DIM_PRESET_LOW
            "medium" -> AppDefaults.DIM_PRESET_DEFAULT
            "high" -> AppDefaults.DIM_PRESET_HIGH
            "very_high" -> AppDefaults.DIM_PRESET_VERY_HIGH
            "ultra" -> AppDefaults.DIM_PRESET_ULTRA
            else -> null
        }
        if (targetBase != null) {
            val (w, h) = MultiSelectAndArtboardMath.computePresetExportDimensions(
                activeAb.width,
                activeAb.height,
                targetBase,
                AdvanceImageResampler.MAX_DIM
            )
            setDimsProgrammatic(w, h)
        }
    }
    val initQualityId = presetIdForSetting(initSettings.exportDefaultPreset)
    qualityDropdown = CompactDropdown.create(context, qualityItems, initQualityId) { item ->
        applyQualitySelection(item.id)
    }
    applyQualitySelection(initQualityId)

    fun makeFieldLabel(textStr: String, topDp: Int = 0): TextView {
        return TextView(context).apply {
            text = textStr
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ThemeManager.textSecondary(dark))
            setPadding(0, DialogUiHelpers.dp(context, topDp), 0, DialogUiHelpers.dp(context, 4))
        }
    }

    val tvScopeNote = TextView(context).apply {
        textSize = 11f
        setTextColor(ThemeManager.textSecondary(dark))
        setPadding(0, DialogUiHelpers.dp(context, 4), 0, 0)
        visibility = if (hasMultiArtboards) View.VISIBLE else View.GONE
    }

    if (hasMultiArtboards) {
        root.addView(makeFieldLabel("Export Scope (${artboards.size} Artboards)", 0))
        val scopeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, DialogUiHelpers.dp(context, 2), 0, DialogUiHelpers.dp(context, 6))
        }
        val scopeLabels = listOf("Active", "All Images", "All (ZIP)")
        val scopeViews = ArrayList<TextView>(scopeLabels.size)
        fun syncScopePills() {
            scopeViews.forEachIndexed { idx, tv ->
                val on = idx == exportScope
                tv.background = ThemeManager.pillDrawable(context, dark, active = on, radiusDp = 8)
                tv.setTextColor(if (on) ThemeManager.accentPrimary(dark) else ThemeManager.textPrimary(dark))
            }
            tvScopeNote.text = when (exportScope) {
                0 -> "Exports active artboard (${activeAb.name}: ${activeAb.width}×${activeAb.height} px)."
                1 -> "Exports all ${artboards.size} artboards as separate image files preserving each artboard's aspect ratio."
                else -> "Bundles all ${artboards.size} artboards into a single compressed .zip archive in TZ Photo Edit/ZIP/."
            }
        }
        scopeLabels.forEachIndexed { idx, lbl ->
            val pill = TextView(context).apply {
                text = lbl
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isSingleLine = true
                setPadding(DialogUiHelpers.dp(context, 6), DialogUiHelpers.dp(context, 8), DialogUiHelpers.dp(context, 6), DialogUiHelpers.dp(context, 8))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < scopeLabels.lastIndex) marginEnd = DialogUiHelpers.dp(context, 6)
                }
                setOnClickListener {
                    exportScope = idx
                    syncScopePills()
                }
            }
            scopeViews.add(pill)
            scopeRow.addView(pill)
        }
        syncScopePills()
        root.addView(scopeRow)
        root.addView(tvScopeNote)
    }

    root.addView(makeFieldLabel("Image Format", if (hasMultiArtboards) 8 else 0))
    root.addView(formatDropdown.trigger)

    root.addView(makeFieldLabel("Quality / Dimensions", 10))
    root.addView(qualityDropdown.trigger)
    root.addView(advInfoRow)
    val dimsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, DialogUiHelpers.dp(context, 12), 0, 0)
    }
    val colW = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = DialogUiHelpers.dp(context, 10)
        }
        addView(makeFieldLabel("Width (px)", 0))
        addView(etW)
    }
    val colH = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        addView(makeFieldLabel("Height (px)", 0))
        addView(etH)
    }
    dimsRow.addView(colW)
    dimsRow.addView(colH)
    root.addView(dimsRow)

    fun scaledDimsForArtboard(ab: ArtboardState, requestedActiveW: Int, requestedActiveH: Int): Pair<Int, Int> {
        return if (ab.id == activeAb.id) {
            requestedActiveW.coerceIn(64, AdvanceImageResampler.MAX_DIM) to requestedActiveH.coerceIn(64, AdvanceImageResampler.MAX_DIM)
        } else if (qualityDropdown.selectedId == "original") {
            resolveOriginalDimsForArtboard(ab)
        } else {
            val scale = requestedActiveW.toFloat() / activeAb.width.toFloat().coerceAtLeast(1f)
            (ab.width * scale).roundToInt().coerceIn(64, AdvanceImageResampler.MAX_DIM) to
                (ab.height * scale).roundToInt().coerceIn(64, AdvanceImageResampler.MAX_DIM)
        }
    }

    fun renderOutputForArtboard(
        ab: ArtboardState,
        isPng: Boolean,
        requestedActiveW: Int,
        requestedActiveH: Int
    ): Bitmap {
        val (outW, outH) = scaledDimsForArtboard(ab, requestedActiveW, requestedActiveH)
        val rawBmp = try {
            val nativeBmp = PixelLabRenderer.exportArtboardToBitmap(
                context.applicationContext,
                project,
                ab,
                outW,
                outH,
                includeBackground = true
            )
            if (isAdvancedSelected && activeAdv.resample && activeAdv.reduceNoisePct > 0) {
                val method = AdvanceImageResampler.ResampleMethod.entries.find { it.code == activeAdv.methodCode }
                    ?: AdvanceImageResampler.ResampleMethod.AUTO
                val resampled = AdvanceImageResampler.resampleBitmap(
                    src = nativeBmp,
                    nw = outW,
                    nh = outH,
                    method = method,
                    reduceNoisePct = activeAdv.reduceNoisePct
                )
                if (resampled !== nativeBmp && !nativeBmp.isRecycled) nativeBmp.recycle()
                resampled
            } else {
                nativeBmp
            }
        } catch (oom: OutOfMemoryError) {
            PixelLabRenderer.clearCache()
            PixelLabRenderer.trimMemoryCritical()
            throw IllegalStateException("Requested dimensions ($outW×$outH) exceed device memory", oom)
        }
        if (!isPng && ab.background.type == BackgroundType.TRANSPARENT) {
            val flat = try {
                Bitmap.createBitmap(rawBmp.width, rawBmp.height, Bitmap.Config.ARGB_8888)
            } catch (oom: OutOfMemoryError) {
                if (!rawBmp.isRecycled) rawBmp.recycle()
                PixelLabRenderer.clearCache()
                throw IllegalStateException("Export bitmap exceeds device memory", oom)
            }
            val c = Canvas(flat)
            c.drawColor(Color.WHITE)
            c.drawBitmap(rawBmp, 0f, 0f, null)
            if (!rawBmp.isRecycled) rawBmp.recycle()
            return flat
        }
        return rawBmp
    }

    fun safeFilePart(raw: String, fallback: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('_').ifBlank { fallback }
    }

    fun openExportDefaultsPopup() {
        val cur = AppSettingsStore.get(context)
        val d = ThemeManager.isDark(context)
        val presetOptions = listOf(
            CompactDropdown.Item("ORIGINAL", "Original (Source Quality)"),
            CompactDropdown.Item("DEFAULT", "Default (1280)"),
            CompactDropdown.Item("LOW", "Low (720p)"),
            CompactDropdown.Item("MEDIUM", "Medium (1280)"),
            CompactDropdown.Item("HIGH", "High - 2K (2048)"),
            CompactDropdown.Item("VERY_HIGH", "Very High - 4K (3840)"),
            CompactDropdown.Item("ULTRA", "Ultra - 8K (7680)")
        )
        val fmtOptions = listOf(
            CompactDropdown.Item("AUTO", "Auto (JPG / PNG for Transparent)"),
            CompactDropdown.Item("JPG", "JPG (No Transparency)"),
            CompactDropdown.Item("PNG", "PNG (Transparent Supported)"),
            CompactDropdown.Item("WEBP", "WebP (Web Optimized, Transparency)")
        )
        val initPresetCode = when (cur.exportDefaultPreset) {
            "1K" -> "MEDIUM"
            "2K" -> "HIGH"
            "4K" -> "VERY_HIGH"
            "8K" -> "ULTRA"
            else -> cur.exportDefaultPreset
        }
        val presetDrop = CompactDropdown.create(context, presetOptions, initPresetCode) {}
        val initDefFmt = cur.exportDefaultFormat.uppercase(Locale.US).let {
            if (it in setOf("AUTO", "JPG", "PNG", "WEBP")) it else "AUTO"
        }
        val fmtDrop = CompactDropdown.create(context, fmtOptions, initDefFmt) {}

        val defBody = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                DialogUiHelpers.dp(context, 2),
                DialogUiHelpers.dp(context, 4),
                DialogUiHelpers.dp(context, 2),
                DialogUiHelpers.dp(context, 4)
            )
            addView(makeFieldLabel("Default Resolution / Preset", 0))
            addView(presetDrop.trigger)
            addView(makeFieldLabel("Default Image Format", 12))
            addView(fmtDrop.trigger)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(
                    DialogUiHelpers.dp(context, 12),
                    DialogUiHelpers.dp(context, 10),
                    DialogUiHelpers.dp(context, 12),
                    DialogUiHelpers.dp(context, 10)
                )
                background = GradientDrawable().apply {
                    setColor(ThemeManager.panelSecondaryBg(d))
                    cornerRadius = DialogUiHelpers.dp(context, 10).toFloat()
                    setStroke(DialogUiHelpers.dp(context, 1), ThemeManager.borderColor(d))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = DialogUiHelpers.dp(context, 14) }
                addView(TextView(context).apply {
                    text = "These defaults pre-populate the Export Design screen every time you export your work."
                    textSize = 11.5f
                    setLineSpacing(0f, 1.25f)
                    setTextColor(ThemeManager.textSecondary(d))
                })
            })
        }
        val defScaffold = ThemeManager.buildUnifiedPopupScaffold(
            context = context,
            title = "Export Defaults",
            subtitle = "Applied automatically when opening Export Design",
            fixedHeight = parentExportHeight(),
            scrollableBody = true,
            isNested = true,
            footerActions = listOf(
                ThemeManager.PopupFooterAction("CANCEL", ThemeManager.textSecondary(d)) { cd -> cd.dismiss() },
                ThemeManager.PopupFooterAction("SAVE", ThemeManager.accentPrimary(d)) { cd ->
                    val nextPreset = presetDrop.selectedId
                    val nextFmt = fmtDrop.selectedId
                    AppSettingsStore.update(context) {
                        it.copy(exportDefaultPreset = nextPreset, exportDefaultFormat = nextFmt)
                    }
                    val nextFmtId = formatIdForSetting(nextFmt)
                    formatDropdown.selectById(nextFmtId, notify = true)
                    val nextQId = presetIdForSetting(nextPreset)
                    qualityDropdown.selectById(nextQId, notify = true)
                    Toast.makeText(context, "Export defaults saved", Toast.LENGTH_SHORT).show()
                    cd.dismiss()
                }
            )
        ) { body, _ ->
            body.addView(defBody)
        }
        defScaffold.dialog.show()
    }

    val btnExportSettings = ImageButton(context).apply {
        val sz = DialogUiHelpers.dp(context, 32)
        layoutParams = LinearLayout.LayoutParams(sz, sz)
        background = ThemeManager.circleButtonDrawable(context, dark)
        setImageResource(R.drawable.ic_settings)
        setColorFilter(ThemeManager.textPrimary(dark))
        val pad = DialogUiHelpers.dp(context, 6)
        setPadding(pad, pad, pad, pad)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        contentDescription = "Export Defaults"
        ThemeManager.styleOutlineCircleView(this)
        setOnClickListener { openExportDefaultsPopup() }
    }

    exportScaffold = ThemeManager.buildUnifiedPopupScaffold(
        context = context,
        title = if (hasMultiArtboards) "Export Design" else "Export Image",
        trailingHeaderView = btnExportSettings,
        scrollableBody = true,
        softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN,
        footerActions = listOf(
            ThemeManager.PopupFooterAction("SHARE", ThemeManager.accentBlue(dark), alignLeft = true) { d ->
                val fmtId = formatDropdown.selectedId
                val isPng = fmtId == "1"
                val isWebp = fmtId == "2"
                val supportsAlpha = isPng || isWebp
                val fmtCode = when {
                    isWebp -> "webp"
                    isPng -> "png"
                    else -> "jpg"
                }
                val docExt = fmtCode
                val docMime = when {
                    isWebp -> "image/webp"
                    isPng -> "image/png"
                    else -> "image/jpeg"
                }
                val compressFormat = when {
                    isWebp -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSLESS
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    isPng -> Bitmap.CompressFormat.PNG
                    else -> Bitmap.CompressFormat.JPEG
                }
                val compressQuality = 100
                val chosenScope = exportScope
                d.dismiss()
                val maxCap = AdvanceImageResampler.MAX_DIM
                val w = etW.text.toString().toIntOrNull()?.coerceIn(64, maxCap) ?: activeAb.width
                val h = etH.text.toString().toIntOrNull()?.coerceIn(64, maxCap) ?: activeAb.height
                val appCtx = context.applicationContext
                RenderCacheManager.renderExecutor.execute {
                    try {
                        val intentRes = runCatching {
                            when (chosenScope) {
                                0 -> {
                                    val bmp = renderOutputForArtboard(activeAb, supportsAlpha, w, h)
                                    val shareIntent = createShareBitmapIntent(appCtx, bmp, isPng, fmtCode)
                                    if (!bmp.isRecycled) bmp.recycle()
                                    shareIntent
                                }
                                1 -> {
                                    val dir = File(appCtx.cacheDir, "exports").apply { mkdirs() }
                                    val uris = ArrayList<Uri>(artboards.size)
                                    val stamp = System.currentTimeMillis()
                                    artboards.forEachIndexed { idx, ab ->
                                        val f = File(dir, "share_${stamp}_${idx + 1}_${safeFilePart(ab.name, "artboard_${idx + 1}")}.$docExt")
                                        val bmp = renderOutputForArtboard(ab, supportsAlpha, w, h)
                                        FileOutputStream(f).use { out -> bmp.compress(compressFormat, compressQuality, out) }
                                        if (!bmp.isRecycled) bmp.recycle()
                                        uris.add(FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.fileprovider", f))
                                    }
                                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                        type = docMime
                                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                }
                                else -> {
                                    val dir = File(appCtx.cacheDir, "exports").apply { mkdirs() }
                                    val projPart = safeFilePart(project.name, "TZ_Design")
                                    val zipFile = File(dir, "${projPart}_artboards_${System.currentTimeMillis()}.zip")
                                    ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                                        artboards.forEachIndexed { idx, ab ->
                                            val entryName = "${String.format(Locale.US, "%02d", idx + 1)}_${safeFilePart(ab.name, "Artboard_${idx + 1}")}.$docExt"
                                            val bmp = renderOutputForArtboard(ab, supportsAlpha, w, h)
                                            val baos = ByteArrayOutputStream()
                                            bmp.compress(compressFormat, compressQuality, baos)
                                            if (!bmp.isRecycled) bmp.recycle()
                                            zos.putNextEntry(ZipEntry(entryName))
                                            zos.write(baos.toByteArray())
                                            zos.closeEntry()
                                        }
                                        zos.finish()
                                    }
                                    val uri = FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.fileprovider", zipFile)
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "application/zip"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                }
                            }
                        }
                        mainHandler.post {
                            if (!isUiAlive(context)) return@post
                            val shareIntent = intentRes.getOrNull()
                            if (shareIntent != null) {
                                runCatching {
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Design"))
                                }.onFailure {
                                    Toast.makeText(appCtx, "Unable to share export", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(appCtx, "Unable to export artboards", Toast.LENGTH_SHORT).show()
                            }
                        }
                
                    } catch (_: OutOfMemoryError) {
                        com.tzerone.tzphotoedit.engine.PixelLabRenderer.trimMemoryCritical()
                    } catch (_: Throwable) {}
                }
            },
            ThemeManager.PopupFooterAction("CANCEL", ThemeManager.accentPrimary(dark)) { d ->
                d.dismiss()
            },
            ThemeManager.PopupFooterAction("SAVE TO GALLERY", ThemeManager.accentPrimary(dark)) { d ->
                val fmtId = formatDropdown.selectedId
                val isPng = fmtId == "1"
                val isWebp = fmtId == "2"
                val supportsAlpha = isPng || isWebp
                val fmtCode = when {
                    isWebp -> "webp"
                    isPng -> "png"
                    else -> "jpg"
                }
                val docExt = fmtCode
                val compressFormat = when {
                    isWebp -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSLESS
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    isPng -> Bitmap.CompressFormat.PNG
                    else -> Bitmap.CompressFormat.JPEG
                }
                val compressQuality = 100
                val chosenScope = exportScope
                d.dismiss()
                val maxCap = AdvanceImageResampler.MAX_DIM
                val w = etW.text.toString().toIntOrNull()?.coerceIn(64, maxCap) ?: activeAb.width
                val h = etH.text.toString().toIntOrNull()?.coerceIn(64, maxCap) ?: activeAb.height
                Toast.makeText(
                    context,
                    when {
                        chosenScope == 1 -> "Saving ${artboards.size} artboards…"
                        chosenScope == 2 -> "Creating ZIP archive…"
                        isWebp -> "Saving WebP image…"
                        else -> "Saving image…"
                    },
                    Toast.LENGTH_SHORT
                ).show()
                val appCtx = context.applicationContext
                RenderCacheManager.renderExecutor.execute {
                    try {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                        val result = runCatching {
                            when (chosenScope) {
                                0 -> {
                                    val bmp = renderOutputForArtboard(activeAb, supportsAlpha, w, h)
                                    val saved = AppStorageManager.saveExportedBitmap(appCtx, bmp, isPng, formatCode = fmtCode)
                                    if (!bmp.isRecycled) bmp.recycle()
                                    saved
                                }
                                1 -> {
                                    var savedCount = 0
                                    artboards.forEachIndexed { idx, ab ->
                                        val base = "TZ_${stamp}_${idx + 1}_${safeFilePart(ab.name, "Artboard_${idx + 1}")}"
                                        val bmp = renderOutputForArtboard(ab, supportsAlpha, w, h)
                                        val (ok, _) = AppStorageManager.saveExportedBitmap(appCtx, bmp, isPng, fileNameBase = base, formatCode = fmtCode)
                                        if (!bmp.isRecycled) bmp.recycle()
                                        if (ok) savedCount++
                                    }
                                    (savedCount > 0) to if (savedCount == artboards.size) {
                                        "Saved $savedCount artboards to ${AppStorageManager.ROOT_FOLDER_NAME}/"
                                    } else {
                                        "Saved $savedCount of ${artboards.size} artboards"
                                    }
                                }
                                else -> {
                                    val entries = ArrayList<Pair<String, ByteArray>>(artboards.size)
                                    artboards.forEachIndexed { idx, ab ->
                                        val entryName = "${String.format(Locale.US, "%02d", idx + 1)}_${safeFilePart(ab.name, "Artboard_${idx + 1}")}.$docExt"
                                        val bmp = renderOutputForArtboard(ab, supportsAlpha, w, h)
                                        val baos = ByteArrayOutputStream()
                                        bmp.compress(compressFormat, compressQuality, baos)
                                        if (!bmp.isRecycled) bmp.recycle()
                                        entries.add(entryName to baos.toByteArray())
                                    }
                                    val zipBase = "${safeFilePart(project.name, "TZ_Design")}_Artboards_$stamp"
                                    AppStorageManager.saveExportedZip(appCtx, zipBase, entries)
                                }
                            }
                        }
                        mainHandler.post {
                            val msg = result.fold(
                                onSuccess = { (_, label) -> label },
                                onFailure = { "Image too large for device memory" }
                            )
                            Toast.makeText(appCtx, msg, Toast.LENGTH_SHORT).show()
                        }
                
                    } catch (_: OutOfMemoryError) {
                        com.tzerone.tzphotoedit.engine.PixelLabRenderer.trimMemoryCritical()
                    } catch (_: Throwable) {}
                }
            }
        )
    ) { body, _ ->
        body.addView(root)
    }
    exportScaffold.dialog.setOnDismissListener { exportDialogDismissed = true }
    exportScaffold.dialog.show()
}

