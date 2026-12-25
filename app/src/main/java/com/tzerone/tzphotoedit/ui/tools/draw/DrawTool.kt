package com.tzerone.tzphotoedit.ui.tools

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.tzerone.tzphotoedit.R
import com.tzerone.tzphotoedit.engine.BrushEngine
import com.tzerone.tzphotoedit.ui.AdvanceDialogs
import com.tzerone.tzphotoedit.ui.ColorAndGradientDialogs
import com.tzerone.tzphotoedit.ui.ThemeManager
import com.tzerone.tzphotoedit.view.CanvasStageView
import kotlin.math.roundToInt

internal fun ToolPanelHost.buildDrawToolUi(body: LinearLayout, isEraserMode: Boolean) {
    val brush = canvasStage.brushConfig
    val proj = getProject()
    brush.eraser = isEraserMode
    canvasStage.toolMode = CanvasStageView.StageToolMode.DRAW

    buildPopupShell(
        body = body,
        centerVertically = isEraserMode,
        onReset = {
            canvasStage.clearPendingDrawing()
            canvasStage.hideBrushCenterPreview()
        }
    ) { left ->
        val d = isDark()
        val cardBgCol = ThemeManager.cardBg(d)
        val borderCol = ThemeManager.borderColor(d)
        val txtPri = ThemeManager.textPrimary(d)
        val txtSec = ThemeManager.textSecondary(d)
        val panelSecBg = ThemeManager.panelSecondaryBg(d)
        val accentPaint = ThemeManager.accentPrimary(d)
        val accentEraser = Color.parseColor("#EF4444")

        val curPreset = BrushEngine.presetOf(brush.presetId)
        val previewTint = if (isEraserMode) accentEraser else brush.color

        fun switchDrawMode(targetEraser: Boolean) {
            if (targetEraser == isEraserMode) return
            cancelHideBrushPreview()
            canvasStage.hideBrushCenterPreview()
            canvasStage.onEyedropperColor = null
            canvasStage.onEyedropperCommit = null
            drawEraserMode = targetEraser
            canvasStage.brushConfig.eraser = targetEraser
            canvasStage.toolMode = CanvasStageView.StageToolMode.DRAW
            refreshActiveTool()
            animateBodyFade()
        }

        fun makeModeButton(
            label: String,
            iconRes: Int,
            active: Boolean,
            activeColor: Int,
            marginEndDp: Int,
            onClick: () -> Unit
        ): LinearLayout {
            return LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                contentDescription = label
                background = GradientDrawable().apply {
                    setColor(if (active) activeColor else Color.TRANSPARENT)
                    cornerRadius = dp(8).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                    if (marginEndDp > 0) marginEnd = dp(marginEndDp)
                }
                setPadding(dp(8), dp(6), dp(8), dp(6))
                addView(ImageView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(17), dp(17)).apply { marginEnd = dp(6) }
                    setImageResource(iconRes)
                    setColorFilter(if (active) Color.WHITE else txtSec)
                })
                addView(TextView(context).apply {
                    text = label
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (active) Color.WHITE else txtPri)
                    isSingleLine = true
                })
                setOnClickListener { onClick() }
            }
        }

        // Dedicated segmented switcher: Paint & Eraser clearly visible side-by-side
        val modeSwitcher = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(panelSecBg)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), borderCol)
            }
            setPadding(dp(3), dp(3), dp(3), dp(3))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
            addView(
                makeModeButton(
                    label = "Paint",
                    iconRes = R.drawable.ic_draw,
                    active = !isEraserMode,
                    activeColor = accentPaint,
                    marginEndDp = 4
                ) { switchDrawMode(false) }
            )
            addView(
                makeModeButton(
                    label = "Eraser",
                    iconRes = R.drawable.ic_eraser,
                    active = isEraserMode,
                    activeColor = accentEraser,
                    marginEndDp = 0
                ) { switchDrawMode(true) }
            )
        }
        left.addView(modeSwitcher)

        // Action row: Brush selector, Color swatch, Eyedropper, Undo
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }

        val presetBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            contentDescription = "Select Brush"
            background = GradientDrawable().apply {
                setColor(cardBgCol)
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), borderCol)
            }
            setPadding(dp(9), dp(4), dp(9), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                marginEnd = dp(6)
            }
        }
        val ivPresetPreview = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(22)).apply { marginEnd = dp(6) }
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageBitmap(BrushEngine.drawBrushStrokePreview(dp(44), dp(22), curPreset, previewTint, brush.hardness))
        }
        val tvPresetName = TextView(context).apply {
            text = curPreset.name
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(txtPri)
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        presetBtn.addView(ivPresetPreview)
        presetBtn.addView(tvPresetName)
        topRow.addView(presetBtn)

        lateinit var hardnessCtrl: SliderControl

        fun updatePaintVisuals() {
            val activePreset = BrushEngine.presetOf(brush.presetId)
            val pTint = if (isEraserMode) Color.parseColor("#EF4444") else brush.color
            ivPresetPreview.setImageBitmap(
                BrushEngine.drawBrushStrokePreview(dp(44), dp(22), activePreset, pTint, brush.hardness)
            )
            tvPresetName.text = activePreset.name
        }

        fun showLiveDrawPreview(label: String = "${brush.width.roundToInt()} px") {
            cancelHideBrushPreview()
            canvasStage.showBrushCenterPreview(brush.width, label)
            scheduleHideBrushPreview()
        }

        presetBtn.setOnClickListener {
            val activeTint = if (isEraserMode) Color.parseColor("#EF4444") else brush.color
            AdvanceDialogs.showBrushPickerDialog(context, brush.presetId, activeTint) { picked ->
                brush.presetId = picked.id
                brush.hardness = picked.defaultHardness
                brush.eraser = isEraserMode
                hardnessCtrl.setValue(picked.defaultHardness)
                canvasStage.toolMode = CanvasStageView.StageToolMode.DRAW
                updatePaintVisuals()
            }
        }

        var syncSwatchesAction: (() -> Unit)? = null

        var syncColorSwatch: (() -> Unit)? = null
        if (!isEraserMode) {
            val btnColor = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(6) }
                ThemeManager.styleOutlineCircleView(this)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(brush.color)
                    setStroke(dp(2), if (d) Color.parseColor("#94A3B8") else Color.parseColor("#64748B"))
                }
            }
            syncColorSwatch = {
                (btnColor.background as? GradientDrawable)?.setColor(brush.color)
                updatePaintVisuals()
                syncSwatchesAction?.invoke()
            }
            btnColor.setOnClickListener {
                val prevCol = brush.color
                ColorAndGradientDialogs.showColorPickerDialog(
                    context = context,
                    initialColor = prevCol,
                    project = proj,
                    onLiveChange = { c ->
                        brush.color = c
                        brush.eraser = false
                        syncColorSwatch?.invoke()
                    },
                    onCancel = {
                        brush.color = prevCol
                        syncColorSwatch?.invoke()
                    }
                ) { c ->
                    brush.color = c
                    brush.eraser = false
                    syncColorSwatch?.invoke()
                }
            }
            topRow.addView(btnColor)

            val btnEye = android.widget.ImageButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(6) }
                ThemeManager.styleOutlineCircleView(this)
                setImageResource(R.drawable.ic_eyedropper)
                setPadding(dp(7), dp(7), dp(7), dp(7))
                scaleType = ImageView.ScaleType.CENTER_INSIDE
            }
            fun styleEyeBtn(eyeOn: Boolean) {
                btnEye.background = ThemeManager.circleButtonDrawable(context, d, eyeOn)
                btnEye.setColorFilter(if (eyeOn) tealColor() else txtPri)
            }
            styleEyeBtn(canvasStage.toolMode == CanvasStageView.StageToolMode.EYEDROPPER)
            btnEye.setOnClickListener {
                if (canvasStage.toolMode == CanvasStageView.StageToolMode.EYEDROPPER) {
                    canvasStage.onEyedropperColor = null
                    canvasStage.onEyedropperCommit = null
                    canvasStage.toolMode = CanvasStageView.StageToolMode.DRAW
                    styleEyeBtn(false)
                } else {
                    canvasStage.onEyedropperColor = { c ->
                        brush.color = c
                        brush.eraser = false
                        syncColorSwatch?.invoke()
                    }
                    canvasStage.onEyedropperCommit = { c ->
                        brush.color = c
                        brush.eraser = false
                        syncColorSwatch?.invoke()
                        canvasStage.onEyedropperColor = null
                        canvasStage.onEyedropperCommit = null
                        canvasStage.toolMode = CanvasStageView.StageToolMode.DRAW
                        styleEyeBtn(false)
                    }
                    canvasStage.toolMode = CanvasStageView.StageToolMode.EYEDROPPER
                    styleEyeBtn(true)
                }
            }
            topRow.addView(btnEye)
        }

        // Stroke undo is routed through the main toolbar Undo button while Draw mode is active.
        left.addView(topRow)

        if (!isEraserMode) {
            addUnifiedColorSection(
                parent = left,
                sectionKey = "draw_color",
                showEnableToggle = false,
                title = "Paint Color",
                supportsGradient = false,
                currentColor = { brush.color },
                onPickColor = { c ->
                    brush.color = c
                    brush.eraser = false
                    syncColorSwatch?.invoke()
                },
                onProvideSwatchRefresher = { refresher ->
                    syncSwatchesAction = refresher
                }
            )
        }

        addPixelLabSlider(
            parent = left,
            label = "size",
            min = 1,
            max = 400,
            current = brush.width.roundToInt().coerceIn(1, 400),
            formatValue = { "${it}px" },
            onStopTracking = { scheduleHideBrushPreview() }
        ) { v ->
            brush.width = v.toFloat()
            showLiveDrawPreview()
        }
        hardnessCtrl = addPixelLabSlider(
            parent = left,
            label = "hardness",
            min = 0,
            max = 100,
            current = brush.hardness,
            formatValue = { "$it%" },
            onStopTracking = { scheduleHideBrushPreview() }
        ) { v ->
            brush.hardness = v
            updatePaintVisuals()
            showLiveDrawPreview("Hardness $v%")
        }
        addPixelLabSlider(
            parent = left,
            label = "opacity",
            min = 1,
            max = 100,
            current = brush.opacity,
            formatValue = { "$it%" },
            onStopTracking = { scheduleHideBrushPreview() }
        ) { v ->
            brush.opacity = v
            showLiveDrawPreview("Opacity $v%")
        }
        addPixelLabSlider(
            parent = left,
            label = "flow",
            min = 1,
            max = 100,
            current = brush.flow,
            formatValue = { "$it%" },
            onStopTracking = { scheduleHideBrushPreview() }
        ) { v ->
            brush.flow = v
            showLiveDrawPreview("Flow $v%")
        }
    }
}
