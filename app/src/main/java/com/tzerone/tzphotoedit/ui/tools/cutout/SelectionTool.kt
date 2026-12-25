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
import com.tzerone.tzphotoedit.ui.ThemeManager
import com.tzerone.tzphotoedit.view.applySelectionColorAdjustImpl
import com.tzerone.tzphotoedit.view.runAutoBgRemovalImpl
import kotlin.math.roundToInt

/**
 * Dedicated non-destructive Selection tool.
 * Sub-tools: Subject, Background, Manual, Auto Circle, Adjust (Brightness/Contrast/Saturation/Hue/Tint
 * applied strictly inside the active selection mask), Invert, Hide/Unhide overlay, and Undo/Redo.
 */
internal fun ToolPanelHost.buildSelectionToolUi(body: LinearLayout) {
    val d = isDark()
    val accent = tealColor()

    canvasStage.cutoutLiveBgRemoval = false
    canvasStage.setCutoutRubylithOverlay(true)
    var activeSub = "subject"
    var manualErase = false

    // Live non-destructive in-selection adjustments
    var adjBrightness = 0
    var adjContrast = 0
    var adjSaturation = 0
    var adjHue = 0
    var adjTintColor = 0

    fun applyAdjustIfActive() {
        canvasStage.applySelectionColorAdjustImpl(
            brightness = adjBrightness,
            contrast = adjContrast,
            saturation = adjSaturation,
            hueDeg = adjHue,
            tintColor = adjTintColor
        )
    }

    buildPopupShell(
        body = body,
        centerVertically = false,
        showActionCol = true,
        onReset = {
            adjBrightness = 0
            adjContrast = 0
            adjSaturation = 0
            adjHue = 0
            adjTintColor = 0
            canvasStage.resetCutout()
            canvasStage.cutoutLiveBgRemoval = false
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

        fun makeBoxBtn(iconRes: Int, label: String, minWidthDp: Int = 72, onClick: () -> Unit): LinearLayout {
            return LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(dp(8), dp(8), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    dp(maxOf(minWidthDp, 70)),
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

        val sliderWrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        lateinit var btnSubject: LinearLayout
        lateinit var btnBackground: LinearLayout
        lateinit var btnManual: LinearLayout
        lateinit var btnAutoCircle: LinearLayout
        lateinit var btnAdjust: LinearLayout
        lateinit var btnInvert: LinearLayout
        lateinit var btnHideOverlay: LinearLayout
        lateinit var btnUndoHist: LinearLayout
        lateinit var btnRedoHist: LinearLayout

        fun syncButtons() {
            val running = canvasStage.isAutoBgRunning
            btnSubject.isEnabled = !running
            btnBackground.isEnabled = !running
            btnSubject.alpha = if (running) 0.55f else 1f
            btnBackground.alpha = if (running) 0.55f else 1f
            styleBoxBtn(btnSubject, activeSub == "subject")
            styleBoxBtn(btnBackground, activeSub == "background")
            styleBoxBtn(btnManual, activeSub == "manual", danger = manualErase)
            styleBoxBtn(btnAutoCircle, activeSub == "auto_circle")
            styleBoxBtn(btnAdjust, activeSub == "adjust")
            styleBoxBtn(btnInvert, false)

            val overlayOn = canvasStage.cutoutOverlayVisible
            (btnHideOverlay.getChildAt(0) as? ImageView)?.setImageResource(
                if (overlayOn) R.drawable.ic_eye else R.drawable.ic_eye_off
            )
            (btnHideOverlay.getChildAt(1) as? TextView)?.text = if (overlayOn) "Hide Mask" else "Unhide"
            styleBoxBtn(btnHideOverlay, overlayOn)

            val canUndo = canvasStage.canUndoCutout()
            val canRedo = canvasStage.canRedoCutout()
            btnUndoHist.isEnabled = canUndo
            btnUndoHist.alpha = if (canUndo) 1f else 0.42f
            styleBoxBtn(btnUndoHist, false)
            btnRedoHist.isEnabled = canRedo
            btnRedoHist.alpha = if (canRedo) 1f else 0.42f
            styleBoxBtn(btnRedoHist, false)
        }

        fun renderSliders() {
            sliderWrap.removeAllViews()
            when (activeSub) {
                "manual" -> {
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
                }
                "adjust" -> {
                    // Quick Tint presets applied inside the active selection only
                    val tintScroll = HorizontalScrollView(context).apply {
                        isHorizontalScrollBarEnabled = false
                        overScrollMode = View.OVER_SCROLL_NEVER
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(4) }
                    }
                    val tintRow = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    val tintSpecs = listOf(
                        "None" to 0,
                        "Warm" to Color.parseColor("#FF9F43"),
                        "Cool" to Color.parseColor("#38BDF8"),
                        "Gold" to Color.parseColor("#FACC15"),
                        "Rose" to Color.parseColor("#FB7185"),
                        "Emerald" to Color.parseColor("#34D399")
                    )
                    val tintChips = ArrayList<Pair<Int, TextView>>()
                    tintSpecs.forEach { (label, col) ->
                        val tv = TextView(context).apply {
                            text = label
                            textSize = 11f
                            typeface = Typeface.DEFAULT_BOLD
                            setPadding(dp(10), dp(5), dp(10), dp(5))
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { marginEnd = dp(6) }
                            styleChip(this, col == adjTintColor)
                            setOnClickListener {
                                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                adjTintColor = col
                                tintChips.forEach { (c, chip) -> styleChip(chip, c == adjTintColor) }
                                applyAdjustIfActive()
                            }
                        }
                        tintChips.add(col to tv)
                        tintRow.addView(tv)
                    }
                    tintScroll.addView(tintRow)
                    sliderWrap.addView(tintScroll)

                    addPixelLabSlider(
                        parent = sliderWrap,
                        label = "Brightness",
                        min = -100,
                        max = 100,
                        current = adjBrightness,
                        formatValue = { if (it > 0) "+$it" else "$it" }
                    ) { v ->
                        adjBrightness = v
                        applyAdjustIfActive()
                    }
                    addPixelLabSlider(
                        parent = sliderWrap,
                        label = "Contrast",
                        min = -100,
                        max = 100,
                        current = adjContrast,
                        formatValue = { if (it > 0) "+$it" else "$it" }
                    ) { v ->
                        adjContrast = v
                        applyAdjustIfActive()
                    }
                    addPixelLabSlider(
                        parent = sliderWrap,
                        label = "Saturation",
                        min = -100,
                        max = 100,
                        current = adjSaturation,
                        formatValue = { if (it > 0) "+$it" else "$it" }
                    ) { v ->
                        adjSaturation = v
                        applyAdjustIfActive()
                    }
                    addPixelLabSlider(
                        parent = sliderWrap,
                        label = "Hue",
                        min = -180,
                        max = 180,
                        current = adjHue,
                        formatValue = { "${it}°" }
                    ) { v ->
                        adjHue = v
                        applyAdjustIfActive()
                    }
                }
                else -> {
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
        }

        fun runSubjectSelection(invertForBackground: Boolean) {
            if (!canvasStage.hasCutoutSession()) {
                Toast.makeText(context, "Preparing image...", Toast.LENGTH_SHORT).show()
                return
            }
            if (canvasStage.isAutoBgRunning) return
            canvasStage.cutoutLiveBgRemoval = false
            canvasStage.setCutoutRubylithOverlay(true)
            canvasStage.cutoutOverlayVisible = true
            canvasStage.runAutoBgRemovalImpl(
                applyTransparentNow = false,
                onStart = {
                    syncButtons()
                    canvasStage.invalidate()
                },
                onComplete = { success, _ ->
                    if (!body.isAttachedToWindow) return@runAutoBgRemovalImpl
                    if (success && invertForBackground) {
                        canvasStage.invertCutoutSelection()
                    }
                    if (!success) {
                        Toast.makeText(context, "Detection failed — use Manual or Auto Circle", Toast.LENGTH_SHORT).show()
                    }
                    syncButtons()
                }
            )
        }

        btnSubject = makeBoxBtn(R.drawable.ic_auto_select, "Subject", minWidthDp = 72) {
            activeSub = "subject"
            canvasStage.cutoutMode = CutoutEngine.CutoutMode.BRUSH_RESTORE
            renderSliders()
            runSubjectSelection(invertForBackground = false)
        }
        btnBackground = makeBoxBtn(R.drawable.ic_invert, "Background", minWidthDp = 80) {
            activeSub = "background"
            canvasStage.cutoutMode = CutoutEngine.CutoutMode.BRUSH_RESTORE
            renderSliders()
            runSubjectSelection(invertForBackground = true)
        }
        btnManual = makeBoxBtn(R.drawable.ic_draw, "Manual", minWidthDp = 70) {
            if (activeSub == "manual") {
                manualErase = !manualErase
            } else {
                activeSub = "manual"
            }
            canvasStage.cutoutMode = if (manualErase) {
                CutoutEngine.CutoutMode.BRUSH_ERASE
            } else {
                CutoutEngine.CutoutMode.BRUSH_RESTORE
            }
            (btnManual.getChildAt(1) as? TextView)?.text = if (manualErase) "Manual (-)" else "Manual (+)"
            renderSliders()
            syncButtons()
        }
        btnAutoCircle = makeBoxBtn(R.drawable.ic_mask_circle, "Auto Circle", minWidthDp = 80) {
            activeSub = "auto_circle"
            canvasStage.cutoutOp = CutoutEngine.SelectionOp.NEW
            canvasStage.cutoutMode = CutoutEngine.CutoutMode.LASSO
            canvasStage.setCutoutRubylithOverlay(true)
            canvasStage.cutoutOverlayVisible = true
            renderSliders()
            syncButtons()
            Toast.makeText(context, "Draw a circle around the object to select", Toast.LENGTH_SHORT).show()
        }
        btnAdjust = makeBoxBtn(R.drawable.ic_effects, "Adjust", minWidthDp = 68) {
            if (!canvasStage.hasCutoutSelection()) {
                Toast.makeText(context, "Select an area first (Subject, Manual, or Auto Circle)", Toast.LENGTH_SHORT).show()
            }
            activeSub = "adjust"
            renderSliders()
            syncButtons()
        }
        btnInvert = makeBoxBtn(R.drawable.ic_invert, "Invert", minWidthDp = 60) {
            canvasStage.invertCutoutSelection()
            if (adjBrightness != 0 || adjContrast != 0 || adjSaturation != 0 || adjHue != 0 || adjTintColor != 0) {
                applyAdjustIfActive()
            }
            syncButtons()
        }
        btnHideOverlay = makeBoxBtn(R.drawable.ic_eye, "Hide Mask", minWidthDp = 74) {
            canvasStage.cutoutOverlayVisible = !canvasStage.cutoutOverlayVisible
            syncButtons()
        }
        btnUndoHist = makeBoxBtn(R.drawable.ic_undo, "Undo", minWidthDp = 60) {
            if (canvasStage.undoCutoutStep()) {
                canvasStage.invalidate()
                syncButtons()
            }
        }
        btnRedoHist = makeBoxBtn(R.drawable.ic_hdr_redo, "Redo", minWidthDp = 60) {
            if (canvasStage.redoCutoutStep()) {
                canvasStage.invalidate()
                syncButtons()
            }
        }

        actionRow.addView(btnSubject)
        actionRow.addView(btnBackground)
        actionRow.addView(btnManual)
        actionRow.addView(btnAutoCircle)
        actionRow.addView(btnAdjust)
        actionRow.addView(btnInvert)
        actionRow.addView(btnHideOverlay)
        actionRow.addView(btnUndoHist)
        actionRow.addView(btnRedoHist)
        actionScroll.addView(actionRow)
        leftCol.addView(actionScroll)
        bindScrollMemory("selection_tool_actions", actionScroll)

        leftCol.addView(sliderWrap)
        syncButtons()
        renderSliders()
    }
}
