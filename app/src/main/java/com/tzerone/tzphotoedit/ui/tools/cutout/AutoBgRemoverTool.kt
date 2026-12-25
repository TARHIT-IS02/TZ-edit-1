package com.tzerone.tzphotoedit.ui.tools

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.tzerone.tzphotoedit.R
import com.tzerone.tzphotoedit.engine.CutoutEngine
import com.tzerone.tzphotoedit.engine.U2NetpEngine
import com.tzerone.tzphotoedit.ui.ThemeManager
import com.tzerone.tzphotoedit.view.AutoBgDetectedRegion
import com.tzerone.tzphotoedit.view.applyAutoBgRegionsImpl
import com.tzerone.tzphotoedit.view.detectAutoBgRegionsImpl
import kotlin.math.roundToInt

internal fun ToolPanelHost.buildAutoBgRemoverToolUi(body: LinearLayout) {
    val d = isDark()
    val accent = tealColor()

    // Default state: Auto mode active, Brush OFF by default, Refine sliders shown below.
    var brushModeOn = false
    var detectMode = "subject" // "subject", "box", "elements"
    var detectedRegions: List<AutoBgDetectedRegion> = emptyList()
    val selectedRegionIds = LinkedHashSet<Int>()

    canvasStage.cutoutMode = CutoutEngine.CutoutMode.AUTO_SELECT
    canvasStage.cutoutLiveBgRemoval = true
    canvasStage.setCutoutRubylithOverlay(true)

    buildPopupShell(
        body = body,
        centerVertically = false,
        showActionCol = true,
        onReset = {
            brushModeOn = false
            detectedRegions = emptyList()
            selectedRegionIds.clear()
            canvasStage.resetCutout()
            canvasStage.cutoutMode = CutoutEngine.CutoutMode.AUTO_SELECT
            canvasStage.cutoutLiveBgRemoval = true
            canvasStage.setCutoutRubylithOverlay(true)
            canvasStage.hideBrushCenterPreview()
            refreshActiveTool()
        }
    ) { leftCol ->
        leftCol.setPadding(dp(8), dp(4), dp(8), dp(4))

        fun styleBoxBtn(btn: LinearLayout, active: Boolean, danger: Boolean = false) {
            val iv = btn.getChildAt(0) as? ImageView
            val tv = btn.getChildAt(1) as? TextView
            val activeCol = if (danger) Color.parseColor("#EF4444") else accent
            val fill = if (d) {
                if (active) Color.parseColor("#24242B") else Color.parseColor("#1A1A20")
            } else {
                if (active) ThemeManager.accentSoftBg(false) else ThemeManager.cardElevatedBg(false)
            }
            val strokeCol = when {
                active -> activeCol
                d -> Color.parseColor("#2E2E36")
                else -> ThemeManager.borderColor(false)
            }
            val fg = when {
                active && danger -> Color.parseColor("#F87171")
                active -> if (d) Color.WHITE else activeCol
                d -> Color.parseColor("#E5E7EB")
                else -> ThemeManager.textPrimary(false)
            }
            iv?.setColorFilter(fg)
            tv?.setTextColor(fg)
            btn.background = GradientDrawable().apply {
                setColor(fill)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), strokeCol)
            }
        }

        fun styleChip(tv: TextView, active: Boolean) {
            tv.background = ThemeManager.pillDrawable(context, d, active = active, radiusDp = 8)
            tv.setTextColor(ThemeManager.pillTextColor(d, active))
        }

        fun makeBoxBtn(iconRes: Int, label: String, minWidthDp: Int = 68, onClick: () -> Unit): LinearLayout {
            return LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(dp(8), dp(8), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    dp(maxOf(minWidthDp, 68)),
                    dp(62)
                ).apply {
                    marginEnd = dp(8)
                }
                addView(ImageView(context).apply {
                    setImageResource(iconRes)
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                    layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                        bottomMargin = dp(4)
                    }
                })
                addView(TextView(context).apply {
                    text = label
                    textSize = 10.5f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    isSingleLine = true
                    includeFontPadding = false
                })
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onClick()
                }
            }
        }

        val actionScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
        }
        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Compact Auto Detection Mode row: Subject | Box / Edges | Elements
        val modeScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
        }
        val modeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Detected elements selector row (shown after detection returns regions)
        val regionScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
        }
        val regionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        regionScroll.addView(regionRow)

        lateinit var btnAutoRemove: LinearLayout
        lateinit var btnBrushToggle: LinearLayout
        lateinit var btnErase: LinearLayout
        lateinit var btnRestore: LinearLayout
        lateinit var btnMask: LinearLayout
        lateinit var btnInvert: LinearLayout
        lateinit var btnUndoHist: LinearLayout
        lateinit var btnRedoHist: LinearLayout

        val modeChips = LinkedHashMap<String, TextView>()
        val sliderWrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        fun rebuildRegionChips() {
            regionRow.removeAllViews()
            if (detectedRegions.isEmpty()) {
                regionScroll.visibility = View.GONE
                return
            }
            regionScroll.visibility = View.VISIBLE
            val allSelected = selectedRegionIds.size == detectedRegions.size
            val allChip = TextView(context).apply {
                text = "All (${detectedRegions.size})"
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(10), dp(5), dp(10), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                styleChip(this, allSelected)
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    selectedRegionIds.clear()
                    detectedRegions.forEach { selectedRegionIds.add(it.id) }
                    canvasStage.applyAutoBgRegionsImpl(detectedRegions, selectedRegionIds, applyTransparentNow = true)
                    rebuildRegionChips()
                }
            }
            regionRow.addView(allChip)

            for (r in detectedRegions) {
                val active = r.id in selectedRegionIds
                val chip = TextView(context).apply {
                    text = r.label
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(10), dp(5), dp(10), dp(5))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(6) }
                    styleChip(this, active)
                    setOnClickListener {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        if (r.id in selectedRegionIds && selectedRegionIds.size > 1) {
                            selectedRegionIds.remove(r.id)
                        } else if (r.id !in selectedRegionIds) {
                            selectedRegionIds.add(r.id)
                        } else {
                            // Tapping the only active chip isolates it back to All if tapped again
                            selectedRegionIds.clear()
                            detectedRegions.forEach { selectedRegionIds.add(it.id) }
                        }
                        canvasStage.applyAutoBgRegionsImpl(detectedRegions, selectedRegionIds, applyTransparentNow = true)
                        rebuildRegionChips()
                    }
                }
                regionRow.addView(chip)
            }
        }

        fun syncButtons() {
            val running = canvasStage.isAutoBgRunning
            btnAutoRemove.isEnabled = !running
            btnAutoRemove.alpha = if (running) 0.55f else 1f
            (btnAutoRemove.getChildAt(1) as? TextView)?.text = if (running) "Working..." else "Auto"
            styleBoxBtn(btnAutoRemove, !brushModeOn || running)

            (btnBrushToggle.getChildAt(1) as? TextView)?.text = if (brushModeOn) "Brush: ON" else "Brush"
            styleBoxBtn(btnBrushToggle, brushModeOn)

            btnErase.visibility = if (brushModeOn) View.VISIBLE else View.GONE
            btnRestore.visibility = if (brushModeOn) View.VISIBLE else View.GONE
            styleBoxBtn(btnErase, brushModeOn && canvasStage.cutoutMode == CutoutEngine.CutoutMode.BRUSH_ERASE, danger = true)
            styleBoxBtn(btnRestore, brushModeOn && canvasStage.cutoutMode == CutoutEngine.CutoutMode.BRUSH_RESTORE)

            val maskOn = canvasStage.cutoutOverlayVisible
            (btnMask.getChildAt(1) as? TextView)?.text = if (maskOn) "Hide Mask" else "Show Mask"
            styleBoxBtn(btnMask, maskOn)
            styleBoxBtn(btnInvert, false)

            val canUndo = canvasStage.canUndoCutout()
            val canRedo = canvasStage.canRedoCutout()
            btnUndoHist.isEnabled = canUndo
            btnUndoHist.alpha = if (canUndo) 1f else 0.42f
            styleBoxBtn(btnUndoHist, false)
            btnRedoHist.isEnabled = canRedo
            btnRedoHist.alpha = if (canRedo) 1f else 0.42f
            styleBoxBtn(btnRedoHist, false)

            for ((key, tv) in modeChips) {
                styleChip(tv, key == detectMode)
            }
        }

        fun renderSliders() {
            sliderWrap.removeAllViews()
            if (brushModeOn) {
                addPixelLabSlider(
                    parent = sliderWrap,
                    label = "Brush Size",
                    min = 6,
                    max = 150,
                    current = canvasStage.cutoutBrushRadius.roundToInt().coerceIn(6, 150),
                    formatValue = { "${it}px" },
                    onStopTracking = { scheduleHideBrushPreview() }
                ) { v ->
                    canvasStage.cutoutBrushRadius = v.toFloat()
                    cancelHideBrushPreview()
                    canvasStage.showBrushCenterPreview(v * 2f, "$v px")
                    scheduleHideBrushPreview()
                }
                addPixelLabSlider(
                    parent = sliderWrap,
                    label = "Hardness",
                    min = 10,
                    max = 100,
                    current = canvasStage.cutoutBrushHardness.coerceIn(10, 100),
                    formatValue = { "$it%" },
                    onStopTracking = { scheduleHideBrushPreview() }
                ) { v ->
                    canvasStage.cutoutBrushHardness = v.coerceIn(10, 100)
                    cancelHideBrushPreview()
                    canvasStage.showBrushCenterPreview(canvasStage.cutoutBrushRadius * 2f, "Hardness $v%")
                    scheduleHideBrushPreview()
                }
            } else {
                addPixelLabSlider(
                    parent = sliderWrap,
                    label = "Feather",
                    min = 0,
                    max = 40,
                    current = canvasStage.cutoutFeather.coerceIn(0, 40),
                    formatValue = { "${it}px" }
                ) { v ->
                    canvasStage.updateCutoutModifiers(featherPx = v)
                }
                addPixelLabSlider(
                    parent = sliderWrap,
                    label = "Expand",
                    min = 0,
                    max = 25,
                    current = canvasStage.cutoutExpand.coerceIn(0, 25),
                    formatValue = { "${it}px" }
                ) { v ->
                    canvasStage.updateCutoutModifiers(expandPx = v.coerceIn(0, 25))
                }
                addPixelLabSlider(
                    parent = sliderWrap,
                    label = "Contrast",
                    min = 0,
                    max = 100,
                    current = canvasStage.cutoutContrast.coerceIn(0, 100),
                    formatValue = { "$it%" }
                ) { v ->
                    canvasStage.updateCutoutModifiers(contrastPct = v)
                }
                addPixelLabSlider(
                    parent = sliderWrap,
                    label = "Smooth",
                    min = 0,
                    max = 25,
                    current = canvasStage.cutoutSmooth.coerceIn(0, 25),
                    formatValue = { "${it}px" }
                ) { v ->
                    canvasStage.updateCutoutModifiers(smoothPx = v)
                }
            }
        }

        fun triggerAutoDetect() {
            if (!canvasStage.hasCutoutSession()) {
                Toast.makeText(context, "Preparing image...", Toast.LENGTH_SHORT).show()
                return
            }
            if (canvasStage.isAutoBgRunning) return
            canvasStage.cutoutLiveBgRemoval = true
            canvasStage.setCutoutRubylithOverlay(true)
            canvasStage.cutoutOverlayVisible = true
            canvasStage.detectAutoBgRegionsImpl(
                mode = detectMode,
                applyTransparentNow = true,
                onStart = {
                    syncButtons()
                    canvasStage.invalidate()
                },
                onComplete = { regions, _ ->
                    if (!body.isAttachedToWindow) return@detectAutoBgRegionsImpl
                    if (regions.isEmpty()) {
                        Toast.makeText(context, "Detection failed — toggle Brush to refine", Toast.LENGTH_SHORT).show()
                    } else {
                        detectedRegions = regions
                        selectedRegionIds.clear()
                        regions.forEach { selectedRegionIds.add(it.id) }
                        if (canvasStage.cutoutFeather == 0 && canvasStage.cutoutSmooth == 0 && detectMode != "box") {
                            canvasStage.updateCutoutModifiers(featherPx = 1, smoothPx = 1)
                            renderSliders()
                        }
                        rebuildRegionChips()
                    }
                    syncButtons()
                }
            )
        }

        btnAutoRemove = makeBoxBtn(R.drawable.ic_auto_select, "Auto", minWidthDp = 64) {
            brushModeOn = false
            canvasStage.cutoutMode = CutoutEngine.CutoutMode.AUTO_SELECT
            canvasStage.hideBrushCenterPreview()
            renderSliders()
            syncButtons()
            triggerAutoDetect()
        }
        btnBrushToggle = makeBoxBtn(R.drawable.ic_draw, "Brush", minWidthDp = 64) {
            brushModeOn = !brushModeOn
            if (brushModeOn) {
                if (canvasStage.cutoutMode != CutoutEngine.CutoutMode.BRUSH_ERASE &&
                    canvasStage.cutoutMode != CutoutEngine.CutoutMode.BRUSH_RESTORE
                ) {
                    canvasStage.cutoutMode = CutoutEngine.CutoutMode.BRUSH_ERASE
                }
            } else {
                canvasStage.cutoutMode = CutoutEngine.CutoutMode.AUTO_SELECT
                canvasStage.hideBrushCenterPreview()
            }
            renderSliders()
            syncButtons()
        }
        btnErase = makeBoxBtn(R.drawable.ic_eraser, "Erase", minWidthDp = 58) {
            brushModeOn = true
            canvasStage.cutoutMode = CutoutEngine.CutoutMode.BRUSH_ERASE
            renderSliders()
            syncButtons()
        }
        btnRestore = makeBoxBtn(R.drawable.ic_draw, "Restore", minWidthDp = 62) {
            brushModeOn = true
            canvasStage.cutoutMode = CutoutEngine.CutoutMode.BRUSH_RESTORE
            renderSliders()
            syncButtons()
        }
        btnMask = makeBoxBtn(R.drawable.ic_eye, "Hide Mask", minWidthDp = 68) {
            canvasStage.cutoutOverlayVisible = !canvasStage.cutoutOverlayVisible
            syncButtons()
        }
        btnInvert = makeBoxBtn(R.drawable.ic_invert, "Invert", minWidthDp = 56) {
            canvasStage.invertCutoutSelection()
            syncButtons()
        }
        btnUndoHist = makeBoxBtn(R.drawable.ic_undo, "Undo", minWidthDp = 58) {
            if (canvasStage.undoCutoutStep()) {
                canvasStage.invalidate()
                syncButtons()
            }
        }
        btnRedoHist = makeBoxBtn(R.drawable.ic_hdr_redo, "Redo", minWidthDp = 58) {
            if (canvasStage.redoCutoutStep()) {
                canvasStage.invalidate()
                syncButtons()
            }
        }

        val modeSpecs = listOf(
            "subject" to "Subject",
            "box" to "Box / Edges",
            "elements" to "Elements"
        )
        modeSpecs.forEach { (key, label) ->
            val tv = TextView(context).apply {
                text = label
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(11), dp(5), dp(11), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    if (detectMode != key) {
                        detectMode = key
                        brushModeOn = false
                        canvasStage.cutoutMode = CutoutEngine.CutoutMode.AUTO_SELECT
                        renderSliders()
                        syncButtons()
                        triggerAutoDetect()
                    }
                }
            }
            modeChips[key] = tv
            modeRow.addView(tv)
        }
        modeScroll.addView(modeRow)

        actionRow.addView(btnAutoRemove)
        actionRow.addView(btnBrushToggle)
        actionRow.addView(btnErase)
        actionRow.addView(btnRestore)
        actionRow.addView(btnUndoHist)
        actionRow.addView(btnRedoHist)
        actionRow.addView(btnMask)
        actionRow.addView(btnInvert)
        actionScroll.addView(actionRow)

        // Header title bar with compact LiteRT model subtitle badge
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
        }
        headerRow.addView(TextView(context).apply {
            text = "Auto Background Remover"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ThemeManager.textPrimary(d))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        headerRow.addView(TextView(context).apply {
            text = "Model: ${U2NetpEngine.ACTIVE_MODEL_LABEL}"
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ThemeManager.textSecondary(d))
            setPadding(dp(8), dp(2), dp(8), dp(2))
            background = GradientDrawable().apply {
                setColor(if (d) Color.parseColor("#24242B") else ThemeManager.cardElevatedBg(false))
                cornerRadius = dp(999).toFloat()
                setStroke(dp(1), if (d) Color.parseColor("#353540") else ThemeManager.borderColor(false))
            }
        })
        leftCol.addView(headerRow)

        leftCol.addView(actionScroll)
        bindScrollMemory("auto_bg_actions", actionScroll)

        // Grouped detection mode & detected items card
        val detectGroup = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(2))
            background = GradientDrawable().apply {
                setColor(if (d) Color.parseColor("#18181E") else ThemeManager.cardElevatedBg(false))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), if (d) Color.parseColor("#2A2A33") else ThemeManager.borderColor(false))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
        }
        detectGroup.addView(modeScroll)
        detectGroup.addView(regionScroll)
        leftCol.addView(detectGroup)

        leftCol.addView(sliderWrap)

        syncButtons()
        renderSliders()

        val tryStartAutoDetect = {
            if (body.isAttachedToWindow &&
                canvasStage.hasCutoutSession() &&
                !canvasStage.hasCutoutImageChanges() &&
                !canvasStage.hasCutoutSelection() &&
                !canvasStage.isAutoBgRunning
            ) {
                triggerAutoDetect()
            }
        }
        if (canvasStage.hasCutoutSession()) {
            body.post { tryStartAutoDetect() }
        } else {
            canvasStage.onCutoutSessionReady = {
                tryStartAutoDetect()
            }
        }
    }
}
