package com.tzerone.tzphotoedit.ui.tools

import android.widget.LinearLayout
import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.ImageLayer
import com.tzerone.tzphotoedit.ui.tools.relight.buildRelightToolUi
import com.tzerone.tzphotoedit.ui.tools.shadow3d.buildThreeDShadowToolUi
import com.tzerone.tzphotoedit.model.ShapeLayer
import com.tzerone.tzphotoedit.model.TextLayer

internal fun ToolPanelHost.populateShadowLightingBlurTool(
    toolId: String,
    body: LinearLayout,
    sel: CanvasLayer?
): Boolean {
    when (toolId) {
        "text_stroke", "shape_stroke" -> return buildStrokeToolUi(body, sel)
        "text_shadow", "shape_shadow" -> return buildDropShadowToolUi(body, sel)
        "text_inner_shadow", "shape_inner_shadow" -> return buildInnerShadowToolUi(body, sel)
        "text_3d_shadow", "shape_3d_shadow", "img_3d_shadow" -> {
            buildThreeDShadowToolUi(body, sel)
            return true
        }

        "text_3d", "shape_3d", "img_3d" -> return buildThreeDTransformToolUi(body, sel)
        "text_emboss", "shape_emboss", "img_emboss" -> return buildEmbossToolUi(body, sel)
        "img_blur" -> {
            buildBlurToolUi(body, isBackground = false)
            return true
        }

        "bg_blur" -> {
            buildBlurToolUi(body, isBackground = true)
            return true
        }

        "layer_shining" -> return buildShiningToolUi(body, sel)
        "layer_glow" -> return buildGlowToolUi(body, sel)
        "layer_relight" -> {
            buildRelightToolUi(body, sel)
            return true
        }

        "layer_rim_light" -> return buildRimLightToolUi(body, sel)
        "layer_color_grading" -> {
            val valid = getTargetLayers().any { it is TextLayer || it is ShapeLayer || it is ImageLayer } ||
                sel is TextLayer || sel is ShapeLayer || sel is ImageLayer
            if (!valid) return true
            buildColorGradingToolUi(body, isGlobalEffects = false)
            return true
        }

        "fx_color_grading" -> {
            buildColorGradingToolUi(body, isGlobalEffects = true)
            return true
        }

        "layer_blend" -> return buildLayerBlendToolUi(body, sel)
    }
    return false
}

