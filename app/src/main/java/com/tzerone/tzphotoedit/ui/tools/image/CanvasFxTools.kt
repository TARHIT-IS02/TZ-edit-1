package com.tzerone.tzphotoedit.ui.tools

import android.widget.LinearLayout
import com.tzerone.tzphotoedit.model.EffectsState
import com.tzerone.tzphotoedit.model.ProjectState

internal fun ToolPanelHost.buildFxVignetteToolUi(body: LinearLayout, proj: ProjectState): Boolean {
    buildPopupShell(
        body = body,
        centerVertically = false,
        onReset = {
            val def = EffectsState()
            val p = getProject()
            updateProjectLive(
                p.copy(
                    effects = p.effects.copy(
                        vignetteEnabled = def.vignetteEnabled,
                        vignetteAlpha = def.vignetteAlpha,
                        vignetteColor = def.vignetteColor
                    )
                )
            )
            refreshActiveTool()
        }
    ) { left ->
        val content = addUnifiedColorSection(
            parent = left,
            sectionKey = "fx_vignette",
            showEnableToggle = true,
            initialEnabled = proj.effects.vignetteEnabled,
            currentColor = { getProject().effects.vignetteColor },
            onToggleEnabled = { en ->
                val p = getProject()
                updateProjectLive(p.copy(effects = p.effects.copy(vignetteEnabled = en)))
            },
            onPickColor = { c ->
                val p = getProject()
                updateProjectLive(p.copy(effects = p.effects.copy(vignetteEnabled = true, vignetteColor = c)))
            }
        )
        addPixelLabSlider(content, "alpha", 0, 255, proj.effects.vignetteAlpha, { "$it" }) { v ->
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(vignetteEnabled = true, vignetteAlpha = v)))
        }
    }
    return true
}

internal fun ToolPanelHost.buildFxNoiseToolUi(body: LinearLayout, proj: ProjectState): Boolean {
    buildPopupShell(
        body = body,
        centerVertically = false,
        onReset = {
            val def = EffectsState()
            val p = getProject()
            updateProjectLive(
                p.copy(
                    effects = p.effects.copy(
                        noiseEnabled = def.noiseEnabled,
                        noiseAlpha = def.noiseAlpha,
                        noiseScale = def.noiseScale
                    )
                )
            )
            refreshActiveTool()
        }
    ) { left ->
        val content = addEnabledSection(left, proj.effects.noiseEnabled) { en ->
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(noiseEnabled = en)))
        }
        addPixelLabSlider(content, "alpha", 0, 200, proj.effects.noiseAlpha, { "$it" }) { v ->
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(noiseEnabled = true, noiseAlpha = v)))
        }
        addPixelLabSlider(content, "grain scale", 2, 20, proj.effects.noiseScale, { "$it" }) { v ->
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(noiseEnabled = true, noiseScale = v)))
        }
    }
    return true
}

internal fun ToolPanelHost.buildFxStripesToolUi(body: LinearLayout, proj: ProjectState): Boolean {
    buildPopupShell(
        body = body,
        centerVertically = false,
        onReset = {
            val def = EffectsState()
            val p = getProject()
            updateProjectLive(
                p.copy(
                    effects = p.effects.copy(
                        stripesEnabled = def.stripesEnabled,
                        stripesAlpha = def.stripesAlpha,
                        stripesRepeat = def.stripesRepeat
                    )
                )
            )
            refreshActiveTool()
        }
    ) { left ->
        val content = addEnabledSection(left, proj.effects.stripesEnabled) { en ->
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(stripesEnabled = en)))
        }
        addPixelLabSlider(content, "alpha", 0, 200, proj.effects.stripesAlpha, { "$it" }) { v ->
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(stripesEnabled = true, stripesAlpha = v)))
        }
        addPixelLabSlider(content, "repeat count", 2, 40, proj.effects.stripesRepeat, { "$it" }) { v ->
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(stripesEnabled = true, stripesRepeat = v)))
        }
    }
    return true
}

internal fun ToolPanelHost.buildFxBrightnessToolUi(body: LinearLayout, proj: ProjectState): Boolean {
    buildPopupShell(
        body = body,
        onReset = {
            val def = EffectsState()
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(brightness = def.brightness)))
            refreshActiveTool()
        }
    ) { left ->
        addPixelLabSlider(left, "brightness", -100, 100, proj.effects.brightness, { "$it" }) { v ->
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(brightness = v)))
        }
    }
    return true
}

internal fun ToolPanelHost.buildFxContrastToolUi(body: LinearLayout, proj: ProjectState): Boolean {
    buildPopupShell(
        body = body,
        onReset = {
            val def = EffectsState()
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(contrast = def.contrast)))
            refreshActiveTool()
        }
    ) { left ->
        addPixelLabSlider(left, "contrast", -80, 150, proj.effects.contrast, { "$it" }) { v ->
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(contrast = v)))
        }
    }
    return true
}

internal fun ToolPanelHost.buildFxHueToolUi(body: LinearLayout, proj: ProjectState): Boolean {
    buildPopupShell(
        body = body,
        onReset = {
            val def = EffectsState()
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(hue = def.hue)))
            refreshActiveTool()
        }
    ) { left ->
        addPixelLabSlider(left, "hue", -180, 180, proj.effects.hue, { "${it}°" }) { v ->
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(hue = v)))
        }
    }
    return true
}

internal fun ToolPanelHost.buildFxSaturationToolUi(body: LinearLayout, proj: ProjectState): Boolean {
    buildPopupShell(
        body = body,
        onReset = {
            val def = EffectsState()
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(saturation = def.saturation)))
            refreshActiveTool()
        }
    ) { left ->
        addPixelLabSlider(left, "saturation", -100, 150, proj.effects.saturation, { "$it" }) { v ->
            val p = getProject()
            updateProjectLive(p.copy(effects = p.effects.copy(saturation = v)))
        }
    }
    return true
}
