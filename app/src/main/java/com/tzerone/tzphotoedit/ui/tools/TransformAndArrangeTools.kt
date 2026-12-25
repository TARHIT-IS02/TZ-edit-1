package com.tzerone.tzphotoedit.ui.tools

import android.widget.LinearLayout
import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.ProjectState

internal fun ToolPanelHost.populateTransformAndArrangeTool(
    toolId: String,
    body: LinearLayout,
    sel: CanvasLayer?,
    proj: ProjectState
): Boolean {
    when (toolId) {
        "position" -> return buildPositionToolUi(body, sel)
        "rel_position" -> return buildRelPositionToolUi(body, sel)
        "rel_size" -> return buildRelSizeToolUi(body, sel, proj)
        "opacity" -> return buildOpacityToolUi(body, sel)
        "rotate" -> return buildRotateToolUi(body, sel)
        "3d_rotate" -> return buildThreeDRotateToolUi(body, sel)
        "layer_radius" -> {
            openRadiusSheet(body, isBackground = false)
            return true
        }

        "bg_radius" -> {
            openRadiusSheet(body, isBackground = true)
            return true
        }

        "pick_shape" -> return buildPickShapeToolUi(body, sel, proj)
        "arrow_edit" -> return buildArrowEditToolUi(body, sel)
    }
    return false
}

