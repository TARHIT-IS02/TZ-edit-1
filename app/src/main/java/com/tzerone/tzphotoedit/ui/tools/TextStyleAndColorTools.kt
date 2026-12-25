package com.tzerone.tzphotoedit.ui.tools

import android.widget.LinearLayout
import com.tzerone.tzphotoedit.model.CanvasLayer

internal fun ToolPanelHost.populateTextStyleAndColorTool(
    toolId: String,
    body: LinearLayout,
    sel: CanvasLayer?
): Boolean {
    when (toolId) {
        "text_styles" -> return buildTextStylesPresetToolUi(body, sel)
        "text_size" -> return buildTextSizeToolUi(body, sel)
        "text_padding", "layer_padding" -> return buildPaddingToolUi(body, sel)
        "text_color", "shape_color" -> {
            openFillSheet(body, isBackground = false)
            return true
        }

        "bg_color" -> {
            openFillSheet(body, isBackground = true)
            return true
        }

        "text_style" -> return buildTextStyleToolUi(body, sel)
        "text_curve" -> return buildTextCurveToolUi(body, sel)
        "text_bg" -> return buildTextBgToolUi(body, sel)
        "text_align" -> return buildTextAlignToolUi(body, sel)
        "text_spacing" -> return buildTextSpacingToolUi(body, sel)
        "text_reflection", "img_reflection" -> return buildReflectionToolUi(body, sel)
        "text_texture", "shape_texture" -> return buildTextureToolUi(body, sel)
    }
    return false
}

