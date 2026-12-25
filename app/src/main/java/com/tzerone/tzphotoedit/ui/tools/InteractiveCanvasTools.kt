package com.tzerone.tzphotoedit.ui.tools

import android.widget.LinearLayout
import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.ImageLayer

internal fun ToolPanelHost.populateInteractiveCanvasTool(
    toolId: String,
    body: LinearLayout,
    sel: CanvasLayer?
): Boolean {
    when (toolId) {
        "layer_mask", "layer_masking" -> return buildLayerMaskToolUi(toolId, body, sel)
        "layer_perspective" -> return buildPerspectiveToolUi(body, sel)
        "bezier_edit" -> return buildBezierEditToolUi(body, sel)
        "shape_edit_points" -> return buildShapeEditPointsToolUi(body, sel)
        "vector_path" -> return buildOffsetPathToolUi(body, sel)
        "rotate_copy" -> return buildRotateCopyToolUi(body, sel)
        "img_eraser" -> return buildImageEraserToolUi(body, sel)
        "eyedropper" -> return buildGlobalEyedropperToolUi(body)
        "img_eyedropper_pos", "shape_eyedropper", "bg_eyedropper" -> return buildScopedEyedropperToolUi(toolId, body, sel)
        "draw", "draw_eraser" -> {
            buildDrawToolUi(body, isEraserMode = drawEraserMode)
            return true
        }

        "img_warp" -> {
            if (sel !is ImageLayer) return true
            buildWarpToolUi(body)
            return true
        }

        "img_auto_bg" -> {
            if (sel !is ImageLayer) return true
            buildAutoBgRemoverToolUi(body)
            return true
        }

        "img_selection" -> {
            if (sel !is ImageLayer) return true
            buildSelectionToolUi(body)
            return true
        }

        "img_cutout" -> {
            if (sel !is ImageLayer) return true
            buildCutoutToolUi(body)
            return true
        }

        "img_retouch" -> {
            if (sel !is ImageLayer) return true
            buildRetouchToolUi(body)
            return true
        }

        "img_retouch_opacity" -> {
            if (sel !is ImageLayer) return true
            buildPopupShell(
                body = body,
                onReset = {
                    canvasStage.retouchOpacity = 100
                    refreshActiveTool()
                }
            ) { left ->
                addPixelLabSlider(
                    parent = left,
                    label = "Retouch Opacity",
                    min = 1,
                    max = 100,
                    current = canvasStage.retouchOpacity.coerceIn(1, 100),
                    formatValue = { "$it%" }
                ) { v ->
                    canvasStage.retouchOpacity = v.coerceIn(1, 100)
                }
                addPillButtonRow(
                    left,
                    listOf(
                        "Open Retouch Brush" to {
                            retouchControlMode = "opacity"
                            openTool("img_retouch", "Retouch")
                        }
                    )
                )
            }
            return true
        }
    }
    return false
}

