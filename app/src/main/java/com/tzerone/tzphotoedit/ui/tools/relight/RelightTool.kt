package com.tzerone.tzphotoedit.ui.tools.relight

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.ImageLayer
import com.tzerone.tzphotoedit.model.JsonPresetCodec
import com.tzerone.tzphotoedit.model.RelightConfig
import com.tzerone.tzphotoedit.model.RelightKelvinPreset
import com.tzerone.tzphotoedit.model.RelightLightSource
import com.tzerone.tzphotoedit.model.ShapeLayer
import com.tzerone.tzphotoedit.model.TextLayer
import com.tzerone.tzphotoedit.model.defaultRelightLights
import com.tzerone.tzphotoedit.ui.CompactDropdown
import com.tzerone.tzphotoedit.ui.Dialogs
import com.tzerone.tzphotoedit.ui.ThemeManager
import com.tzerone.tzphotoedit.ui.tools.SliderControl
import com.tzerone.tzphotoedit.ui.tools.ToolPanelHost
import com.tzerone.tzphotoedit.ui.tools.addEnabledSection
import com.tzerone.tzphotoedit.ui.tools.addPixelLabSlider
import com.tzerone.tzphotoedit.ui.tools.buildPopupShell
import com.tzerone.tzphotoedit.ui.tools.dp
import com.tzerone.tzphotoedit.ui.tools.isDark

internal data class RelightPreset(val title: String, val config: RelightConfig)

internal object RelightPresetCatalog {
    val presets: List<RelightPreset> = listOf(
        RelightPreset(
            "Neutral Studio",
            RelightConfig(
                enabled = true,
                originalLighting = 85,
                opacity = 95,
                lights = listOf(
                    RelightLightSource(
                        id = "light_1",
                        name = "Light 1",
                        color = RelightKelvinPreset.K5500.colorInt,
                        kelvinPreset = RelightKelvinPreset.K5500.name,
                        posX = 48,
                        posY = 52,
                        distance = 42,
                        intensity = 86,
                        diffusion = 58
                    )
                )
            )
        ),
        RelightPreset(
            "Golden + Cool",
            RelightConfig(
                enabled = true,
                originalLighting = 68,
                opacity = 96,
                lights = listOf(
                    RelightLightSource(
                        id = "light_1",
                        name = "Light 1",
                        color = RelightKelvinPreset.K2800.colorInt,
                        kelvinPreset = RelightKelvinPreset.K2800.name,
                        posX = 68,
                        posY = 44,
                        distance = 36,
                        intensity = 92,
                        diffusion = 48
                    ),
                    RelightLightSource(
                        id = "light_2",
                        name = "Light 2",
                        color = RelightKelvinPreset.K9000.colorInt,
                        kelvinPreset = RelightKelvinPreset.K9000.name,
                        posX = -72,
                        posY = 20,
                        distance = 44,
                        intensity = 78,
                        diffusion = 55
                    )
                )
            )
        ),
        RelightPreset(
            "Cyberpunk Split",
            RelightConfig(
                enabled = true,
                originalLighting = 32,
                opacity = 98,
                lights = listOf(
                    RelightLightSource(
                        id = "light_1",
                        name = "Light 1",
                        color = Color.parseColor("#EC4899"),
                        kelvinPreset = RelightKelvinPreset.CUSTOM.name,
                        posX = -75,
                        posY = 38,
                        distance = 34,
                        intensity = 95,
                        diffusion = 46
                    ),
                    RelightLightSource(
                        id = "light_2",
                        name = "Light 2",
                        color = Color.parseColor("#06B6D4"),
                        kelvinPreset = RelightKelvinPreset.CUSTOM.name,
                        posX = 76,
                        posY = 26,
                        distance = 38,
                        intensity = 92,
                        diffusion = 48
                    )
                )
            )
        ),
        RelightPreset(
            "Triple Drama",
            RelightConfig(
                enabled = true,
                originalLighting = 18,
                opacity = 100,
                lights = listOf(
                    RelightLightSource(
                        id = "light_1",
                        name = "Light 1",
                        color = Color.parseColor("#FFD166"),
                        kelvinPreset = RelightKelvinPreset.CUSTOM.name,
                        posX = -70,
                        posY = 60,
                        distance = 36,
                        intensity = 90,
                        diffusion = 45
                    ),
                    RelightLightSource(
                        id = "light_2",
                        name = "Light 2",
                        color = RelightKelvinPreset.K1800.colorInt,
                        kelvinPreset = RelightKelvinPreset.K1800.name,
                        posX = 72,
                        posY = 18,
                        distance = 34,
                        intensity = 88,
                        diffusion = 42
                    ),
                    RelightLightSource(
                        id = "light_3",
                        name = "Light 3",
                        color = Color.parseColor("#3B82F6"),
                        kelvinPreset = RelightKelvinPreset.CUSTOM.name,
                        posX = 12,
                        posY = -68,
                        distance = 40,
                        intensity = 82,
                        diffusion = 54
                    )
                )
            )
        ),
        RelightPreset(
            "Warm Sunset",
            RelightConfig(
                enabled = true,
                originalLighting = 58,
                opacity = 94,
                lights = listOf(
                    RelightLightSource(
                        id = "light_1",
                        name = "Light 1",
                        color = RelightKelvinPreset.K1800.colorInt,
                        kelvinPreset = RelightKelvinPreset.K1800.name,
                        posX = 70,
                        posY = 15,
                        distance = 40,
                        intensity = 92,
                        diffusion = 62
                    ),
                    RelightLightSource(
                        id = "light_2",
                        name = "Light 2",
                        color = Color.parseColor("#A855F7"),
                        kelvinPreset = RelightKelvinPreset.CUSTOM.name,
                        posX = -62,
                        posY = 55,
                        distance = 52,
                        intensity = 64,
                        diffusion = 68
                    )
                )
            )
        ),
        RelightPreset(
            "Moonlight Rim",
            RelightConfig(
                enabled = true,
                originalLighting = 28,
                opacity = 96,
                lights = listOf(
                    RelightLightSource(
                        id = "light_1",
                        name = "Light 1",
                        color = RelightKelvinPreset.K9000.colorInt,
                        kelvinPreset = RelightKelvinPreset.K9000.name,
                        posX = -64,
                        posY = 66,
                        distance = 42,
                        intensity = 90,
                        diffusion = 44
                    ),
                    RelightLightSource(
                        id = "light_2",
                        name = "Light 2",
                        color = RelightKelvinPreset.K6600.colorInt,
                        kelvinPreset = RelightKelvinPreset.K6600.name,
                        posX = 64,
                        posY = 12,
                        distance = 58,
                        intensity = 46,
                        diffusion = 72
                    )
                )
            )
        )
    )
}

internal fun ToolPanelHost.buildRelightToolUi(body: LinearLayout, sel: CanvasLayer?) {
    val refLayer = getTargetLayers().firstOrNull {
        it is TextLayer || it is ShapeLayer || it is ImageLayer
    } ?: sel
    val rl = when (refLayer) {
        is TextLayer -> refLayer.relight
        is ShapeLayer -> refLayer.relight
        is ImageLayer -> refLayer.relight
        else -> return
    }

    fun updateRelightLocal(transform: (RelightConfig) -> RelightConfig) {
        updateTargetLayersLive { layer ->
            when (layer) {
                is TextLayer -> layer.copy(relight = transform(layer.relight))
                is ShapeLayer -> layer.copy(relight = transform(layer.relight))
                is ImageLayer -> layer.copy(relight = transform(layer.relight))
                else -> layer
            }
        }
    }

    fun currentRelight(): RelightConfig = when (val cur = getTargetLayers().firstOrNull {
        it is TextLayer || it is ShapeLayer || it is ImageLayer
    } ?: getSelectedLayer()) {
        is TextLayer -> cur.relight
        is ShapeLayer -> cur.relight
        is ImageLayer -> cur.relight
        else -> rl
    }

    fun updateSelectedLight(transform: (RelightLightSource) -> RelightLightSource) {
        updateRelightLocal { cfg ->
            val list = cfg.effectiveLights().toMutableList()
            val idx = cfg.activeSelectedIndex().coerceIn(0, (list.size - 1).coerceAtLeast(0))
            if (list.isNotEmpty()) {
                list[idx] = transform(list[idx])
            }
            cfg.copy(enabled = true, lights = list, selectedLightIndex = idx)
        }
    }

    buildPopupShell(
        body = body,
        centerVertically = false,
        onReset = {
            updateRelightLocal {
                RelightConfig(
                    enabled = false,
                    originalLighting = 100,
                    selectedLightIndex = 0,
                    lights = defaultRelightLights()
                )
            }
            refreshActiveTool()
        }
    ) { left ->
        val d = isDark()
        val content = addEnabledSection(left, rl.enabled) { en ->
            updateRelightLocal { it.copy(enabled = en) }
            canvasStage.toolMode = if (en) {
                com.tzerone.tzphotoedit.view.CanvasStageView.StageToolMode.RELIGHT
            } else {
                com.tzerone.tzphotoedit.view.CanvasStageView.StageToolMode.NORMAL
            }
            canvasStage.invalidate()
        }

        fun makeRoundedCard(topMarginDp: Int = 6, bottomMarginDp: Int = 6): LinearLayout =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(ThemeManager.panelSecondaryBg(d))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), ThemeManager.borderColor(d))
                }
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, dp(topMarginDp), 0, dp(bottomMarginDp)) }
            }

        fun makeSectionLabel(textStr: String, bottomDp: Int = 6): TextView =
            TextView(context).apply {
                text = textStr
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ThemeManager.textPrimary(d))
                setPadding(dp(2), dp(2), 0, dp(bottomDp))
            }

        fun makePillButton(
            label: String,
            isActive: Boolean = false,
            isDanger: Boolean = false,
            onClick: () -> Unit
        ): TextView {
            val bgCol = when {
                isDanger -> if (d) Color.parseColor("#3B1D24") else Color.parseColor("#FEE2E2")
                isActive -> ThemeManager.accentSoftBg(d)
                else -> ThemeManager.panelBg(d)
            }
            val strokeCol = when {
                isDanger -> if (d) Color.parseColor("#7F1D1D") else Color.parseColor("#FCA5A5")
                isActive -> if (d) Color.parseColor("#8A8A94") else Color.parseColor("#5FA399")
                else -> ThemeManager.borderColor(d)
            }
            val txtCol = when {
                isDanger -> if (d) Color.parseColor("#FCA5A5") else Color.parseColor("#B91C1C")
                else -> ThemeManager.pillTextColor(d, isActive)
            }
            return TextView(context).apply {
                text = label
                textSize = 11.2f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isSingleLine = true
                setTextColor(txtCol)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = GradientDrawable().apply {
                    setColor(bgCol)
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(1), strokeCol)
                }
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    dp(38),
                    1f
                ).apply { setMargins(dp(3), 0, dp(3), 0) }
                setOnClickListener { onClick() }
            }
        }

        // Quick Multi-Light Presets Strip
        val presetScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, dp(2), 0, dp(6))
        }
        bindScrollMemory("relight_presets_strip", presetScroll)
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        presetScroll.addView(presetRow)
        content.addView(presetScroll)

        // Card 1: Light Manager (up to 3 independent lights)
        val lightsCard = makeRoundedCard(topMarginDp = 2, bottomMarginDp = 6)
        val lightsHeaderRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        val lightsTitle = TextView(context).apply {
            text = "Lights"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ThemeManager.textPrimary(d))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val lightsCountBadge = TextView(context).apply {
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ThemeManager.textSecondary(d))
        }
        lightsHeaderRow.addView(lightsTitle)
        lightsHeaderRow.addView(lightsCountBadge)
        lightsCard.addView(lightsHeaderRow)

        val lightSelectorRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        lightsCard.addView(lightSelectorRow)

        val lightActionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        lightsCard.addView(lightActionRow)
        content.addView(lightsCard)

        // Card 2: Selected Light Controls (Kelvin Dropdown + Custom Swatch + Position + Shape)
        val lightDetailCard = makeRoundedCard(topMarginDp = 2, bottomMarginDp = 6)
        val selectedLightHeader = makeSectionLabel("Light 1 Controls", bottomDp = 8)
        lightDetailCard.addView(selectedLightHeader)

        val colorRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        val colorLabel = TextView(context).apply {
            text = "Color"
            textSize = 11.8f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ThemeManager.textPrimary(d))
            layoutParams = LinearLayout.LayoutParams(
                dp(52),
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val colorSwatchDot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(8) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(RelightKelvinPreset.K5500.colorInt)
                setStroke(dp(1), ThemeManager.borderColor(d))
            }
        }
        colorRow.addView(colorLabel)
        colorRow.addView(colorSwatchDot)

        val kelvinItems = RelightKelvinPreset.entries.map { preset ->
            val iconDot = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setSize(dp(14), dp(14))
                setColor(preset.colorInt)
                setStroke(dp(1), ThemeManager.borderColor(d))
            }
            CompactDropdown.Item(
                id = preset.name,
                label = preset.label,
                displayLabel = preset.label,
                icon = iconDot
            )
        }

        lateinit var syncRelightUi: () -> Unit
        lateinit var rebuildLightManager: () -> Unit
        lateinit var rebuildPresets: () -> Unit

        val initialLights = rl.effectiveLights()
        val initialSel = initialLights.getOrElse(rl.activeSelectedIndex()) { initialLights.first() }
        val kelvinDropdown = CompactDropdown.create(
            context = context,
            items = kelvinItems,
            initialId = initialSel.kelvinPreset,
            align = CompactDropdown.PopupAlign.START
        ) { chosen ->
            val preset = RelightKelvinPreset.fromKey(chosen.id)
            if (preset == RelightKelvinPreset.CUSTOM) {
                val curColor = currentRelight().effectiveLights()
                    .getOrNull(currentRelight().activeSelectedIndex())?.color ?: Color.WHITE
                Dialogs.showColorPickerDialog(
                    context = context,
                    initialColor = curColor,
                    project = getProject(),
                    onLiveChange = { c ->
                        updateSelectedLight {
                            it.copy(color = c, kelvinPreset = RelightKelvinPreset.CUSTOM.name)
                        }
                        (colorSwatchDot.background as? GradientDrawable)?.setColor(c)
                        rebuildLightManager()
                    },
                    onCancel = {
                        updateSelectedLight { it.copy(color = curColor) }
                        (colorSwatchDot.background as? GradientDrawable)?.setColor(curColor)
                        rebuildLightManager()
                    },
                    onConfirm = { picked ->
                        JsonPresetCodec.saveCustomColor(context, picked)
                        updateSelectedLight {
                            it.copy(color = picked, kelvinPreset = RelightKelvinPreset.CUSTOM.name)
                        }
                        (colorSwatchDot.background as? GradientDrawable)?.setColor(picked)
                        rebuildLightManager()
                        rebuildPresets()
                    }
                )
            } else {
                updateSelectedLight {
                    it.copy(color = preset.colorInt, kelvinPreset = preset.name)
                }
                (colorSwatchDot.background as? GradientDrawable)?.setColor(preset.colorInt)
                rebuildLightManager()
                rebuildPresets()
            }
        }
        colorRow.addView(
            kelvinDropdown.trigger,
            LinearLayout.LayoutParams(0, dp(36), 1f)
        )
        lightDetailCard.addView(colorRow)

        colorSwatchDot.setOnClickListener {
            val curLight = currentRelight().effectiveLights()
                .getOrNull(currentRelight().activeSelectedIndex()) ?: return@setOnClickListener
            val prevCol = curLight.color
            Dialogs.showColorPickerDialog(
                context = context,
                initialColor = prevCol,
                project = getProject(),
                onLiveChange = { c ->
                    updateSelectedLight {
                        it.copy(color = c, kelvinPreset = RelightKelvinPreset.CUSTOM.name)
                    }
                    (colorSwatchDot.background as? GradientDrawable)?.setColor(c)
                    kelvinDropdown.selectById(RelightKelvinPreset.CUSTOM.name, notify = false)
                    rebuildLightManager()
                },
                onCancel = {
                    updateSelectedLight { it.copy(color = prevCol) }
                    (colorSwatchDot.background as? GradientDrawable)?.setColor(prevCol)
                    rebuildLightManager()
                },
                onConfirm = { picked ->
                    JsonPresetCodec.saveCustomColor(context, picked)
                    updateSelectedLight {
                        it.copy(color = picked, kelvinPreset = RelightKelvinPreset.CUSTOM.name)
                    }
                    (colorSwatchDot.background as? GradientDrawable)?.setColor(picked)
                    kelvinDropdown.selectById(RelightKelvinPreset.CUSTOM.name, notify = false)
                    rebuildLightManager()
                    rebuildPresets()
                }
            )
        }

        val posLabel = makeSectionLabel("Position", bottomDp = 2)
        lightDetailCard.addView(posLabel)

        val posXCtrl: SliderControl = addPixelLabSlider(
            lightDetailCard,
            "left / right",
            -100,
            100,
            initialSel.posX.coerceIn(-100, 100),
            { v ->
                when {
                    v < 0 -> "L ${-v}"
                    v > 0 -> "R $v"
                    else -> "Center"
                }
            }
        ) { v ->
            updateSelectedLight { it.copy(posX = v) }
        }
        val posYCtrl: SliderControl = addPixelLabSlider(
            lightDetailCard,
            "low / high",
            -100,
            100,
            initialSel.posY.coerceIn(-100, 100),
            { v ->
                when {
                    v < 0 -> "Low ${-v}"
                    v > 0 -> "High $v"
                    else -> "Mid"
                }
            }
        ) { v ->
            updateSelectedLight { it.copy(posY = v) }
        }
        val distCtrl: SliderControl = addPixelLabSlider(
            lightDetailCard,
            "close / far",
            0,
            100,
            initialSel.distance.coerceIn(0, 100),
            { v ->
                when {
                    v < 35 -> "Close $v%"
                    v > 65 -> "Far $v%"
                    else -> "Mid $v%"
                }
            }
        ) { v ->
            updateSelectedLight { it.copy(distance = v) }
        }
        val intCtrl: SliderControl = addPixelLabSlider(
            lightDetailCard,
            "intensity",
            0,
            100,
            initialSel.intensity.coerceIn(0, 100),
            { "$it%" }
        ) { v ->
            updateSelectedLight { it.copy(intensity = v) }
        }
        val diffCtrl: SliderControl = addPixelLabSlider(
            lightDetailCard,
            "diffusion",
            0,
            100,
            initialSel.diffusion.coerceIn(0, 100),
            { "$it%" }
        ) { v ->
            updateSelectedLight { it.copy(diffusion = v) }
        }
        content.addView(lightDetailCard)

        // Card 3: Global Scene Balance (Original Lighting + Master Opacity)
        val sceneCard = makeRoundedCard(topMarginDp = 2, bottomMarginDp = 6)
        sceneCard.addView(makeSectionLabel("Scene Balance", bottomDp = 2))
        val origLightCtrl: SliderControl = addPixelLabSlider(
            sceneCard,
            "original lighting",
            0,
            100,
            rl.originalLighting.coerceIn(0, 100),
            { "$it%" }
        ) { v ->
            updateRelightLocal { it.copy(enabled = true, originalLighting = v) }
        }
        val opCtrl: SliderControl = addPixelLabSlider(
            sceneCard,
            "opacity",
            0,
            100,
            rl.opacity.coerceIn(0, 100),
            { "$it%" }
        ) { v ->
            updateRelightLocal { it.copy(enabled = true, opacity = v) }
        }
        content.addView(sceneCard)

        syncRelightUi = {
            val cur = currentRelight()
            val list = cur.effectiveLights()
            val idx = cur.activeSelectedIndex()
            val selLight = list.getOrElse(idx) { list.first() }
            selectedLightHeader.text = "${selLight.name} Controls"
            (colorSwatchDot.background as? GradientDrawable)?.setColor(selLight.color)
            kelvinDropdown.selectById(selLight.kelvinPreset, notify = false)
            posXCtrl.setValue(selLight.posX.coerceIn(-100, 100))
            posYCtrl.setValue(selLight.posY.coerceIn(-100, 100))
            distCtrl.setValue(selLight.distance.coerceIn(0, 100))
            intCtrl.setValue(selLight.intensity.coerceIn(0, 100))
            diffCtrl.setValue(selLight.diffusion.coerceIn(0, 100))
            origLightCtrl.setValue(cur.originalLighting.coerceIn(0, 100))
            opCtrl.setValue(cur.opacity.coerceIn(0, 100))
        }

        rebuildLightManager = {
            val cur = currentRelight()
            val list = cur.effectiveLights()
            val selIdx = cur.activeSelectedIndex()
            val selLight = list.getOrElse(selIdx) { list.first() }

            lightsCountBadge.text = "${list.size} / ${RelightConfig.MAX_LIGHTS}"

            lightSelectorRow.removeAllViews()
            for ((index, ls) in list.withIndex()) {
                val isSelected = index == selIdx
                val pill = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    alpha = if (ls.enabled) 1f else 0.45f
                    background = GradientDrawable().apply {
                        setColor(if (isSelected) ThemeManager.accentSoftBg(d) else ThemeManager.panelBg(d))
                        cornerRadius = dp(12).toFloat()
                        setStroke(
                            if (isSelected) dp(2) else dp(1),
                            if (isSelected) {
                                if (d) Color.parseColor("#E5E7EB") else Color.parseColor("#0F766E")
                            } else ThemeManager.borderColor(d)
                        )
                    }
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        dp(40),
                        1f
                    ).apply {
                        if (index < list.lastIndex) marginEnd = dp(6)
                    }
                    val dot = View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) }
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(ls.color)
                            setStroke(dp(1), ThemeManager.borderColor(d))
                        }
                    }
                    val nameTv = TextView(context).apply {
                        text = if (ls.enabled) ls.name else "${ls.name} (Off)"
                        textSize = 11.2f
                        typeface = Typeface.DEFAULT_BOLD
                        isSingleLine = true
                        setTextColor(ThemeManager.pillTextColor(d, isSelected))
                    }
                    addView(dot)
                    addView(nameTv)
                    setOnClickListener {
                        updateRelightLocal { it.copy(selectedLightIndex = index) }
                        syncRelightUi()
                        rebuildLightManager()
                    }
                }
                lightSelectorRow.addView(pill)
            }

            lightActionRow.removeAllViews()
            // Add Light button (capped at 3)
            val canAdd = list.size < RelightConfig.MAX_LIGHTS
            val addBtn = makePillButton(
                label = if (canAdd) "+ Add Light" else "Max 3 Lights",
                isActive = canAdd
            ) {
                if (!canAdd) return@makePillButton
                updateRelightLocal { cfg ->
                    val existing = cfg.effectiveLights().toMutableList()
                    if (existing.size >= RelightConfig.MAX_LIGHTS) return@updateRelightLocal cfg
                    val newNum = existing.size + 1
                    val newLight = when (newNum) {
                        2 -> RelightLightSource(
                            id = "light_2",
                            name = "Light 2",
                            enabled = true,
                            color = RelightKelvinPreset.K2800.colorInt,
                            kelvinPreset = RelightKelvinPreset.K2800.name,
                            posX = -65,
                            posY = 30,
                            distance = 45,
                            intensity = 82,
                            diffusion = 52
                        )
                        else -> RelightLightSource(
                            id = "light_3",
                            name = "Light 3",
                            enabled = true,
                            color = RelightKelvinPreset.K9000.colorInt,
                            kelvinPreset = RelightKelvinPreset.K9000.name,
                            posX = 0,
                            posY = -65,
                            distance = 48,
                            intensity = 78,
                            diffusion = 55
                        )
                    }
                    existing.add(newLight)
                    cfg.copy(
                        enabled = true,
                        lights = existing,
                        selectedLightIndex = existing.lastIndex
                    )
                }
                syncRelightUi()
                rebuildLightManager()
                rebuildPresets()
            }
            addBtn.alpha = if (canAdd) 1f else 0.45f
            lightActionRow.addView(addBtn)

            // Visibility toggle for selected light
            val visBtn = makePillButton(
                label = if (selLight.enabled) "Hide" else "Show",
                isActive = !selLight.enabled
            ) {
                updateSelectedLight { it.copy(enabled = !it.enabled) }
                syncRelightUi()
                rebuildLightManager()
            }
            lightActionRow.addView(visBtn)

            // Delete button for selected light (keep at least 1 light)
            if (list.size > 1) {
                val delBtn = makePillButton(
                    label = "Delete",
                    isDanger = true
                ) {
                    updateRelightLocal { cfg ->
                        val existing = cfg.effectiveLights().toMutableList()
                        val idx = cfg.activeSelectedIndex()
                        if (existing.size > 1 && idx in existing.indices) {
                            existing.removeAt(idx)
                        }
                        val nextIdx = idx.coerceIn(0, (existing.size - 1).coerceAtLeast(0))
                        cfg.copy(lights = existing, selectedLightIndex = nextIdx)
                    }
                    syncRelightUi()
                    rebuildLightManager()
                    rebuildPresets()
                }
                lightActionRow.addView(delBtn)
            }
        }

        rebuildPresets = {
            presetRow.removeAllViews()
            val cur = currentRelight()
            val activeBg = ThemeManager.accentSoftBg(d)
            val activeStroke = if (d) Color.parseColor("#8A8A94") else Color.parseColor("#5FA399")
            for (pr in RelightPresetCatalog.presets) {
                val prLights = pr.config.effectiveLights()
                val curLights = cur.effectiveLights()
                val active = cur.enabled &&
                    cur.originalLighting == pr.config.originalLighting &&
                    curLights.size == prLights.size &&
                    curLights.firstOrNull()?.color == prLights.firstOrNull()?.color
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        dp(98),
                        dp(64)
                    ).apply { setMargins(dp(3), dp(2), dp(4), dp(2)) }
                    background = GradientDrawable().apply {
                        setColor(if (active) activeBg else ThemeManager.panelSecondaryBg(d))
                        cornerRadius = dp(12).toFloat()
                        setStroke(dp(1), if (active) activeStroke else ThemeManager.borderColor(d))
                    }
                    val dotsRow = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(6) }
                        for ((i, ls) in prLights.withIndex()) {
                            addView(View(context).apply {
                                layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply {
                                    if (i > 0) marginStart = dp(4)
                                }
                                background = GradientDrawable().apply {
                                    shape = GradientDrawable.OVAL
                                    setColor(ls.color)
                                    setStroke(dp(1), ThemeManager.borderColor(d))
                                }
                            })
                        }
                    }
                    addView(dotsRow)
                    addView(TextView(context).apply {
                        text = pr.title
                        textSize = 10.6f
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                        isSingleLine = true
                        setTextColor(ThemeManager.pillTextColor(d, active))
                    })
                    setOnClickListener {
                        updateRelightLocal {
                            pr.config.copy(enabled = true, selectedLightIndex = 0)
                        }
                        syncRelightUi()
                        rebuildLightManager()
                        rebuildPresets()
                    }
                }
                presetRow.addView(card)
            }
        }

        canvasStage.toolMode = if (rl.enabled) {
            com.tzerone.tzphotoedit.view.CanvasStageView.StageToolMode.RELIGHT
        } else {
            com.tzerone.tzphotoedit.view.CanvasStageView.StageToolMode.NORMAL
        }
        canvasStage.onRelightChanged = { updatedRl ->
            updateRelightLocal { updatedRl }
            syncRelightUi()
            rebuildLightManager()
        }
        syncRelightUi()
        rebuildLightManager()
        rebuildPresets()
    }
}
