package com.tzerone.tzphotoedit.ui.tools

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.tzerone.tzphotoedit.engine.RadialRepeatMath
import com.tzerone.tzphotoedit.engine.radialRepeatConfig
import com.tzerone.tzphotoedit.engine.supportsRadialRepeat
import com.tzerone.tzphotoedit.engine.withRadialRepeat
import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.MediaImportHelper
import com.tzerone.tzphotoedit.model.RadialRepeatConfig
import com.tzerone.tzphotoedit.ui.ThemeManager
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Adobe Illustrator-style live Radial Repeat (Rotate Copy) tool.
 *
 * Keeps the repeated pattern as a SINGLE live CanvasLayer inside ONE bounding box
 * (never forces a Group container), so the user can:
 *  - Drag the right-side (↕) handle on canvas to change Instances live.
 *  - Drag the orbit ring / top dot to adjust Radius live.
 *  - Drag the bottom wedge splitters to open/close the Arc Sweep Angle live.
 *  - Re-select the layer and reopen Rotate Copy anytime to tweak every parameter.
 */
internal fun ToolPanelHost.buildRotateCopyToolUi(body: LinearLayout, sel: CanvasLayer?): Boolean {
    val allTargets = getTargetLayers().filter { it.supportsRadialRepeat() }
    val fallbackSingle = (sel ?: getSelectedLayer())?.takeIf { it.supportsRadialRepeat() }
    val targets = if (allTargets.isNotEmpty()) allTargets else listOfNotNull(fallbackSingle)
    if (targets.isEmpty()) {
        Toast.makeText(context, "Radial Repeat supports shapes, text, and images", Toast.LENGTH_SHORT).show()
        return true
    }
    val targetIds = targets.map { it.id }.toSet()
    val originLayer = targets.first()

    val existingCfg = targets.firstOrNull { it.radialRepeatConfig().enabled }?.radialRepeatConfig()
        ?: originLayer.radialRepeatConfig()
    var cfg = if (existingCfg.enabled) {
        existingCfg
    } else {
        RadialRepeatConfig.defaultForLayerSize(originLayer.width, originLayer.height)
    }

    fun applyCfg(next: RadialRepeatConfig) {
        cfg = next
        if (targetIds.size <= 1) {
            val cur = getSelectedLayer() ?: originLayer
            updateSelectedLayerLive(cur.withRadialRepeat(next))
        } else {
            val proj = getProject()
            val updatedLayers = proj.layers.map { l ->
                if (l.id in targetIds && l.supportsRadialRepeat()) l.withRadialRepeat(next) else l
            }
            updateProjectLive(proj.copy(layers = updatedLayers))
        }
    }

    // Auto-enable live Radial Repeat immediately when opening on a fresh layer
    if (!existingCfg.enabled) {
        applyCfg(cfg)
    }

    buildPopupShell(
        body = body,
        centerVertically = false,
        onReset = {
            applyCfg(RadialRepeatConfig(enabled = false))
            refreshActiveTool()
        }
    ) { left ->
        val d = isDark()
        val instSliderRef = arrayOfNulls<SliderControl>(1)
        val radiusSliderRef = arrayOfNulls<SliderControl>(1)
        val sweepSliderRef = arrayOfNulls<SliderControl>(1)
        val startSliderRef = arrayOfNulls<SliderControl>(1)

        val statusView = TextView(context).apply {
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ThemeManager.textSecondary(d))
            setPadding(dp(2), dp(2), dp(2), dp(6))
        }

        fun syncStatus() {
            statusView.text = if (!cfg.enabled) {
                "Radial Repeat disabled"
            } else {
                val arcStr = if (cfg.isFullCircle()) "360°" else "${cfg.normalizedSweepDeg().roundToInt()}°"
                "Live Radial Repeat · ${cfg.normalizedInstances()} copies · R ${cfg.normalizedRadius().roundToInt()}px · $arcStr"
            }
        }
        syncStatus()

        val contentBox = addEnabledSection(left, initialEnabled = cfg.enabled) { checked ->
            applyCfg(cfg.copy(enabled = checked))
            syncStatus()
        }

        contentBox.addView(statusView)

        // Quick instance count presets (matches Illustrator workflow)
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(2), 0, dp(8)) }
        }
        val presets = listOf(6, 8, 12, 16, 24)
        val presetBtns = ArrayList<TextView>(presets.size)
        fun syncPresets() {
            val activeFill = if (d) Color.parseColor("#3A3A40") else Color.parseColor("#DCECE9")
            val activeStroke = if (d) Color.parseColor("#8A8A94") else Color.parseColor("#5FA399")
            val offFill = if (d) Color.parseColor("#262628") else ThemeManager.cardElevatedBg(false)
            val offStroke = if (d) Color.parseColor("#37363B") else ThemeManager.borderColor(false)
            for (i in presets.indices) {
                val act = cfg.enabled && presets[i] == cfg.normalizedInstances()
                presetBtns[i].background = GradientDrawable().apply {
                    setColor(if (act) activeFill else offFill)
                    cornerRadius = dp(9).toFloat()
                    setStroke(dp(1), if (act) activeStroke else offStroke)
                }
                presetBtns[i].setTextColor(if (d) Color.WHITE else ThemeManager.textPrimary(false))
            }
        }
        for (n in presets) {
            val btn = TextView(context).apply {
                text = "$n"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
                setOnClickListener {
                    applyCfg(cfg.copy(enabled = true, instances = n))
                    instSliderRef[0]?.setValue(n)
                    syncPresets()
                    syncStatus()
                }
            }
            presetBtns.add(btn)
            presetRow.addView(btn)
        }
        syncPresets()
        contentBox.addView(presetRow)

        // Instances (Quantity) slider
        instSliderRef[0] = addPixelLabSlider(contentBox, "instances", 2, 72, cfg.normalizedInstances(), { "$it" }) { v ->
            applyCfg(cfg.copy(enabled = true, instances = v))
            syncPresets()
            syncStatus()
        }

        // Radius slider
        radiusSliderRef[0] = addPixelLabSlider(
            contentBox, "radius", 0, 600, cfg.normalizedRadius().roundToInt().coerceIn(0, 600), { "${it}px" }
        ) { v ->
            applyCfg(cfg.copy(enabled = true, radius = v.toFloat()))
            syncStatus()
        }

        // Arc Sweep Angle slider (360° = closed ring, <360° = partial arc)
        sweepSliderRef[0] = addPixelLabSlider(
            contentBox, "arc angle", 15, 360, cfg.normalizedSweepDeg().roundToInt(), { "${it}°" }
        ) { v ->
            applyCfg(cfg.copy(enabled = true, sweepAngleDeg = v.toFloat()))
            syncStatus()
        }

        // Start Angle slider
        startSliderRef[0] = addPixelLabSlider(
            contentBox, "start angle", -180, 180, cfg.startAngleDeg.roundToInt().coerceIn(-180, 180), { "${it}°" }
        ) { v ->
            applyCfg(cfg.copy(enabled = true, startAngleDeg = v.toFloat()))
            syncStatus()
        }

        // Rotate items radially toggle
        val rotToggleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(2), dp(6), dp(2), dp(4)) }
        }
        val rotToggleLabel = TextView(context).apply {
            text = "Rotate copies radially"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ThemeManager.textPrimary(d))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val rotSwitch = androidx.appcompat.widget.SwitchCompat(context).apply {
            isChecked = cfg.rotateItems
            setOnCheckedChangeListener { _, checked ->
                applyCfg(cfg.copy(rotateItems = checked))
                syncStatus()
            }
        }
        rotToggleRow.addView(rotToggleLabel)
        rotToggleRow.addView(rotSwitch)
        contentBox.addView(rotToggleRow)

        // Compact utility actions: Full 360° | Release to Layers | Disable
        val actRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(8), 0, dp(4)) }
        }
        fun makeActionBtn(label: String, primary: Boolean, onClick: () -> Unit): TextView =
            TextView(context).apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (primary) Color.WHITE else if (d) Color.WHITE else ThemeManager.textPrimary(false))
                background = GradientDrawable().apply {
                    setColor(
                        if (primary) tealColor()
                        else if (d) Color.parseColor("#2A2A2F")
                        else ThemeManager.cardElevatedBg(false)
                    )
                    cornerRadius = dp(10).toFloat()
                    if (!primary) setStroke(dp(1), if (d) Color.parseColor("#44444C") else ThemeManager.borderColor(false))
                }
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
                setOnClickListener { onClick() }
            }

        actRow.addView(makeActionBtn("Full 360°", true) {
            applyCfg(cfg.copy(enabled = true, sweepAngleDeg = 360f, startAngleDeg = -90f))
            sweepSliderRef[0]?.setValue(360)
            startSliderRef[0]?.setValue(-90)
            syncStatus()
        })

        actRow.addView(makeActionBtn("Release", false) {
            val cur = getSelectedLayer() ?: originLayer
            val activeCfg = cur.radialRepeatConfig()
            if (!activeCfg.isActive()) return@makeActionBtn
            val proj = getProject()
            val ts = System.currentTimeMillis()
            val layerRotRad = cur.rotation * PI / 180.0
            val cosL = cos(layerRotRad)
            val sinL = sin(layerRotRad)
            val released = ArrayList<CanvasLayer>(activeCfg.normalizedInstances())
            RadialRepeatMath.forEachInstance(activeCfg) { idx, ox, oy, itemRot ->
                val wx = (cur.x + ox * cosL - oy * sinL).toFloat()
                val wy = (cur.y + ox * sinL + oy * cosL).toFloat()
                val copyLayer = cur.withRadialRepeat(RadialRepeatConfig(enabled = false))
                    .copyBase(
                        id = if (idx == 0) cur.id else "radrel_${ts}_${idx}_${MediaImportHelper.nextSequenceId()}",
                        name = if (idx == 0) cur.name else "${cur.name} ${idx + 1}",
                        x = wx,
                        y = wy,
                        rotation = cur.rotation + itemRot
                    )
                released.add(copyLayer)
            }
            val origIdx = proj.layers.indexOfFirst { it.id == cur.id }
            val newLayers = if (origIdx >= 0) {
                proj.layers.subList(0, origIdx) + released + proj.layers.subList(origIdx + 1, proj.layers.size)
            } else {
                proj.layers + released
            }
            updateProjectLive(proj.copy(layers = newLayers))
            Toast.makeText(context, "Released ${released.size} separate layers", Toast.LENGTH_SHORT).show()
            refreshActiveTool()
        })

        actRow.addView(makeActionBtn("Off", false) {
            applyCfg(cfg.copy(enabled = false))
            syncPresets()
            syncStatus()
        })

        contentBox.addView(actRow)
    }
    return true
}
