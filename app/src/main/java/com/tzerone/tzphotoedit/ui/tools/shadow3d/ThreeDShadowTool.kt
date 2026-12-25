package com.tzerone.tzphotoedit.ui.tools.shadow3d

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.tzerone.tzphotoedit.engine.render.RenderPools
import com.tzerone.tzphotoedit.engine.ShadowPolarMath
import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.FillType
import com.tzerone.tzphotoedit.model.GradientFill
import com.tzerone.tzphotoedit.model.ImageLayer
import com.tzerone.tzphotoedit.model.ShapeLayer
import com.tzerone.tzphotoedit.model.TextLayer
import com.tzerone.tzphotoedit.model.ThreeDShadowConfig
import com.tzerone.tzphotoedit.model.ThreeDShadowPreset
import com.tzerone.tzphotoedit.ui.tools.SliderControl
import com.tzerone.tzphotoedit.ui.ThemeManager
import com.tzerone.tzphotoedit.ui.tools.ToolPanelHost
import com.tzerone.tzphotoedit.ui.tools.addAutoColorGradientSection
import com.tzerone.tzphotoedit.ui.tools.addPixelLabSlider
import com.tzerone.tzphotoedit.ui.tools.buildPopupShell
import com.tzerone.tzphotoedit.ui.tools.dp
import com.tzerone.tzphotoedit.ui.tools.isDark
import com.tzerone.tzphotoedit.ui.tools.refreshPanelScroll
import com.tzerone.tzphotoedit.ui.tools.shadow3d.attach.Shadow3DAttachSection
import com.tzerone.tzphotoedit.ui.tools.shadow3d.floorline.Shadow3DFloorLineSection
import com.tzerone.tzphotoedit.ui.tools.shadow3d.shape.Shadow3DShapeSection
import kotlin.math.roundToInt

internal fun ToolPanelHost.buildThreeDShadowToolUi(body: LinearLayout, sel: CanvasLayer?) {
    val refLayer = getTargetLayers().firstOrNull {
        it is TextLayer || it is ShapeLayer || it is ImageLayer
    } ?: sel
    val tdSh = when (refLayer) {
        is TextLayer -> refLayer.threeDShadow
        is ShapeLayer -> refLayer.threeDShadow
        is ImageLayer -> refLayer.threeDShadow
        else -> return
    }

    fun updateThreeDShadowLocal(transform: (ThreeDShadowConfig) -> ThreeDShadowConfig) {
        updateTargetLayersLive { layer ->
            when (layer) {
                is TextLayer -> layer.copy(threeDShadow = transform(layer.threeDShadow))
                is ShapeLayer -> layer.copy(threeDShadow = transform(layer.threeDShadow))
                is ImageLayer -> layer.copy(threeDShadow = transform(layer.threeDShadow))
                else -> layer
            }
        }
    }

    fun currentThreeDShadow(): ThreeDShadowConfig = when (val cur = getTargetLayers().firstOrNull() ?: getSelectedLayer()) {
        is TextLayer -> cur.threeDShadow
        is ShapeLayer -> cur.threeDShadow
        is ImageLayer -> cur.threeDShadow
        else -> tdSh
    }

    fun seededShadowColorFromLayer(curLayer: CanvasLayer?): Int {
        val raw = when (curLayer) {
            is TextLayer -> if (curLayer.fillType == FillType.GRADIENT && curLayer.gradient.stops.isNotEmpty()) {
                curLayer.gradient.stops.first().color
            } else {
                curLayer.color
            }
            is ShapeLayer -> if (curLayer.fillType == FillType.GRADIENT && curLayer.gradient.stops.isNotEmpty()) {
                curLayer.gradient.stops.first().color
            } else {
                curLayer.color
            }
            is ImageLayer -> if (curLayer.colorOverlayEnabled) {
                if (curLayer.colorOverlayFillType == FillType.GRADIENT && curLayer.colorOverlayGradient.stops.isNotEmpty()) {
                    curLayer.colorOverlayGradient.stops.first().color
                } else {
                    curLayer.colorOverlay
                }
            } else {
                RenderPools.loadBitmap(context, curLayer.uriString)?.let { RenderPools.getOrSampleDominantColor(it) }
                    ?: Color.parseColor("#252B36")
            }
            else -> Color.parseColor("#252B36")
        }
        return RenderPools.deriveAutoShadowColor(raw)
    }

    fun seededShadowGradientFromLayer(curLayer: CanvasLayer?, fallback: GradientFill): GradientFill {
        val baseGrad = when (curLayer) {
            is TextLayer -> if (curLayer.textureUri == null && curLayer.fillType == FillType.GRADIENT) curLayer.gradient else null
            is ShapeLayer -> if (curLayer.textureUri == null && curLayer.fillType == FillType.GRADIENT) curLayer.gradient else null
            is ImageLayer -> if (curLayer.colorOverlayEnabled && curLayer.colorOverlayFillType == FillType.GRADIENT) {
                curLayer.colorOverlayGradient
            } else null
            else -> null
        }
        return if (baseGrad != null) RenderPools.deriveAutoShadowGradient(baseGrad) else fallback
    }

    buildPopupShell(
        body = body,
        centerVertically = false,
        onReset = {
            updateThreeDShadowLocal { ThreeDShadowConfig(enabled = false) }
            refreshActiveTool()
        }
    ) { left ->
        val content = addAutoColorGradientSection(
            parent = left,
            sectionKey = "${activeToolId ?: "three_d_shadow"}_color",
            modeHeading = "Shadow Color",
            showEnableToggle = true,
            initialEnabled = tdSh.enabled,
            onToggleEnabled = { en ->
                updateThreeDShadowLocal { it.copy(enabled = en) }
            },
            isAutoMode = { currentThreeDShadow().colorAuto },
            isGradientMode = { currentThreeDShadow().isGradient },
            currentColor = { currentThreeDShadow().color },
            currentGradient = { currentThreeDShadow().gradient },
            onSelectAuto = {
                updateThreeDShadowLocal { it.copy(enabled = true, colorAuto = true) }
            },
            onSelectColorMode = {
                val curLayer = getTargetLayers().firstOrNull() ?: getSelectedLayer()
                val curSh = currentThreeDShadow()
                val nextColor = if (curSh.colorAuto) seededShadowColorFromLayer(curLayer) else curSh.color
                updateThreeDShadowLocal {
                    it.copy(enabled = true, colorAuto = false, isGradient = false, color = nextColor)
                }
            },
            onSelectGradientMode = {
                val curLayer = getTargetLayers().firstOrNull() ?: getSelectedLayer()
                val curSh = currentThreeDShadow()
                val nextGrad = if (curSh.colorAuto) seededShadowGradientFromLayer(curLayer, curSh.gradient) else curSh.gradient
                updateThreeDShadowLocal {
                    it.copy(enabled = true, colorAuto = false, isGradient = true, gradient = nextGrad)
                }
            },
            onPickColor = { c ->
                updateThreeDShadowLocal { it.copy(enabled = true, colorAuto = false, isGradient = false, color = c) }
            },
            onPickGradient = { g ->
                updateThreeDShadowLocal { it.copy(enabled = true, colorAuto = false, isGradient = true, gradient = g) }
            }
        )

        val presetScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, dp(4), 0, dp(6))
        }
        bindScrollMemory("td_shadow_presets_${activeToolId}", presetScroll)
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val presets = listOf(
            Triple(Shadow3DAttachSection.preset, Shadow3DAttachSection.label, Shadow3DAttachSection.iconRes),
            Triple(Shadow3DShapeSection.preset, Shadow3DShapeSection.label, Shadow3DShapeSection.iconRes),
            Triple(Shadow3DFloorLineSection.preset, Shadow3DFloorLineSection.label, Shadow3DFloorLineSection.iconRes)
        )
        fun currentPreset(): ThreeDShadowPreset = currentThreeDShadow().preset

        val floorSizeBox = Shadow3DFloorLineSection.buildControls(
            host = this@buildThreeDShadowToolUi,
            initial = tdSh,
            visibleInitially = currentPreset() == ThreeDShadowPreset.FLOOR_LINE,
            onUpdate = ::updateThreeDShadowLocal
        )

        fun rebuildPresetPills() {
            presetRow.removeAllViews()
            val activePreset = currentPreset()
            floorSizeBox.visibility = if (activePreset == ThreeDShadowPreset.FLOOR_LINE) View.VISIBLE else View.GONE
            refreshPanelScroll(left)
            val darkMode = isDark()
            for ((presetVal, label, _) in presets) {
                val isAct = presetVal == activePreset
                val pill = TextView(context).apply {
                    text = label
                    textSize = 11.8f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    isSingleLine = true
                    setTextColor(ThemeManager.pillTextColor(darkMode, isAct))
                    setPadding(dp(14), dp(8), dp(14), dp(8))
                    background = GradientDrawable().apply {
                        setColor(if (isAct) ThemeManager.accentSoftBg(darkMode) else ThemeManager.panelSecondaryBg(darkMode))
                        cornerRadius = dp(11).toFloat()
                        setStroke(
                            if (isAct) dp(2) else dp(1),
                            if (isAct) {
                                if (darkMode) android.graphics.Color.parseColor("#E5E7EB") else android.graphics.Color.parseColor("#0F766E")
                            } else ThemeManager.borderColor(darkMode)
                        )
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        dp(44),
                        1f
                    ).apply {
                        setMargins(dp(3), dp(2), dp(3), dp(4))
                    }
                    setOnClickListener {
                        updateThreeDShadowLocal { cur ->
                            when (presetVal) {
                                ThreeDShadowPreset.ATTACHED -> Shadow3DAttachSection.applyDefaults(cur)
                                ThreeDShadowPreset.EXTRUDED_PROJECTION -> Shadow3DShapeSection.applyDefaults(cur)
                                ThreeDShadowPreset.FLOOR_LINE -> Shadow3DFloorLineSection.applyDefaults(cur)
                            }
                        }
                        rebuildPresetPills()
                    }
                }
                presetRow.addView(pill)
            }
        }
        rebuildPresetPills()
        content.addView(presetRow)

        val darkCards = isDark()
        fun makeSectionCard(title: String): LinearLayout {
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(ThemeManager.panelSecondaryBg(darkCards))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), ThemeManager.borderColor(darkCards))
                }
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, dp(4), 0, dp(6)) }
            }
            card.addView(TextView(context).apply {
                text = title
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ThemeManager.textPrimary(darkCards))
                setPadding(dp(2), dp(2), 0, dp(6))
            })
            content.addView(card)
            return card
        }

        val shapeCard = makeSectionCard("Shape & Depth")
        addPixelLabSlider(shapeCard, "opacity", 0, 100, tdSh.opacity.coerceIn(0, 100), { "$it%" }) { v ->
            updateThreeDShadowLocal { it.copy(enabled = true, opacity = v) }
        }
        shapeCard.addView(floorSizeBox)
        addPixelLabSlider(shapeCard, "stretch", 15, 350, tdSh.stretch.coerceIn(15, 350), { "$it%" }) { v ->
            updateThreeDShadowLocal { it.copy(enabled = true, stretch = v) }
        }
        addPixelLabSlider(shapeCard, "expand", 0, 200, tdSh.expand.coerceIn(0, 200), { "$it%" }) { v ->
            updateThreeDShadowLocal { it.copy(enabled = true, expand = v) }
        }
        addPixelLabSlider(shapeCard, "hardness", 0, 100, tdSh.hardness.coerceIn(0, 100), { "$it%" }) { v ->
            updateThreeDShadowLocal { it.copy(enabled = true, hardness = v) }
        }
        addPixelLabSlider(shapeCard, "blur radius", 0, 100, tdSh.blur.roundToInt().coerceIn(0, 100), { "$it" }) { v ->
            updateThreeDShadowLocal { it.copy(enabled = true, blur = v.toFloat()) }
        }

        val offsetCard = makeSectionCard("Angle & Offset")
        val initPolar = ShadowPolarMath.toPolar(tdSh.offsetX, tdSh.offsetY)
        var curAngle = tdSh.shadowAngle.roundToInt().coerceIn(0, 360)
        var curDist = initPolar.distancePx
        var curOx = tdSh.offsetX
        var curOy = tdSh.offsetY
        lateinit var angleCtrl: SliderControl
        lateinit var distCtrl: SliderControl
        lateinit var oxCtrl: SliderControl
        lateinit var oyCtrl: SliderControl

        angleCtrl = addPixelLabSlider(offsetCard, "angle", 0, 360, curAngle, { "${it}°" }) { ang ->
            curAngle = ang
            updateThreeDShadowLocal { it.copy(enabled = true, shadowAngle = ang.toFloat()) }
        }
        distCtrl = addPixelLabSlider(offsetCard, "distance", 0, 700, curDist.roundToInt().coerceIn(0, 700), { "${it}px" }) { d ->
            curDist = d.toFloat()
            val cart = ShadowPolarMath.fromPolar(curAngle, curDist)
            curOx = cart.offsetX.coerceIn(-500f, 500f)
            curOy = cart.offsetY.coerceIn(-500f, 500f)
            oxCtrl.setValue(curOx.roundToInt())
            oyCtrl.setValue(curOy.roundToInt())
            updateThreeDShadowLocal { it.copy(enabled = true, offsetX = curOx, offsetY = curOy) }
        }
        oxCtrl = addPixelLabSlider(offsetCard, "horizontal offset", -500, 500, tdSh.offsetX.roundToInt().coerceIn(-500, 500), { "${it}px" }) { v ->
            curOx = v.toFloat()
            val polar = ShadowPolarMath.toPolar(curOx, curOy)
            curDist = polar.distancePx
            distCtrl.setValue(curDist.roundToInt().coerceIn(0, 700))
            updateThreeDShadowLocal { it.copy(enabled = true, offsetX = curOx) }
        }
        oyCtrl = addPixelLabSlider(offsetCard, "vertical offset", -500, 500, tdSh.offsetY.roundToInt().coerceIn(-500, 500), { "${it}px" }) { v ->
            curOy = v.toFloat()
            val polar = ShadowPolarMath.toPolar(curOx, curOy)
            curDist = polar.distancePx
            distCtrl.setValue(curDist.roundToInt().coerceIn(0, 700))
            updateThreeDShadowLocal { it.copy(enabled = true, offsetY = curOy) }
        }
    }
}
