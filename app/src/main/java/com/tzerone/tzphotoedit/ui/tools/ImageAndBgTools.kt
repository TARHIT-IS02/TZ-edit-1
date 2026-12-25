package com.tzerone.tzphotoedit.ui.tools

import android.widget.LinearLayout
import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.ProjectState

internal fun ToolPanelHost.populateImageAndBgTool(
    toolId: String,
    body: LinearLayout,
    sel: CanvasLayer?,
    proj: ProjectState
): Boolean {
    when (toolId) {
        "img_crop" -> {
            buildCropToolUi(body, isImageLayer = true)
            return true
        }

        "bg_crop" -> {
            buildCropToolUi(body, isImageLayer = false)
            return true
        }

        "img_filters" -> return buildImageFiltersToolUi(body, sel)
        "img_remove_color" -> return buildRemoveColorToolUi(body, sel)
        "bg_presets" -> return buildBgPresetsToolUi(body)
        "fx_vignette" -> return buildFxVignetteToolUi(body, proj)
        "fx_noise" -> return buildFxNoiseToolUi(body, proj)
        "fx_stripes" -> return buildFxStripesToolUi(body, proj)
        "fx_brightness" -> return buildFxBrightnessToolUi(body, proj)
        "fx_contrast" -> return buildFxContrastToolUi(body, proj)
        "fx_hue" -> return buildFxHueToolUi(body, proj)
        "fx_saturation" -> return buildFxSaturationToolUi(body, proj)
    }
    return false
}

