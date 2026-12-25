package com.tzerone.tzphotoedit.ui.tools

import android.widget.LinearLayout
import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.DrawPoint
import com.tzerone.tzphotoedit.model.ImageLayer
import com.tzerone.tzphotoedit.model.ShapeLayer
import com.tzerone.tzphotoedit.model.TextLayer

internal fun ToolPanelHost.buildPerspectiveToolUi(body: LinearLayout, sel: CanvasLayer?): Boolean {
    val en = when (sel) {
        is TextLayer -> sel.perspectiveEnabled
        is ShapeLayer -> sel.perspectiveEnabled
        is ImageLayer -> sel.perspectiveEnabled
        else -> return true
    }
    val defaultPerspPts = listOf(
        DrawPoint(0f, 0f),
        DrawPoint(1f, 0f),
        DrawPoint(1f, 1f),
        DrawPoint(0f, 1f)
    )
    buildPopupShell(
        body = body,
        centerVertically = false,
        onReset = {
            updateTargetLayersLive { cur ->
                when (cur) {
                    is TextLayer -> cur.copy(perspectiveEnabled = false, perspectivePoints = defaultPerspPts)
                    is ShapeLayer -> cur.copy(perspectiveEnabled = false, perspectivePoints = defaultPerspPts)
                    is ImageLayer -> cur.copy(perspectiveEnabled = false, perspectivePoints = defaultPerspPts)
                    else -> cur
                }
            }
            refreshActiveTool()
        }
    ) { left ->
        val content = addEnabledSection(left, en) { checked ->
            updateTargetLayersLive { cur ->
                when (cur) {
                    is TextLayer -> cur.copy(perspectiveEnabled = checked)
                    is ShapeLayer -> cur.copy(perspectiveEnabled = checked)
                    is ImageLayer -> cur.copy(perspectiveEnabled = checked)
                    else -> cur
                }
            }
        }
        addPillButtonRow(
            content,
            listOf(
                "Reset Corners" to {
                    updateTargetLayersLive { cur ->
                        when (cur) {
                            is TextLayer -> cur.copy(perspectiveEnabled = false, perspectivePoints = defaultPerspPts)
                            is ShapeLayer -> cur.copy(perspectiveEnabled = false, perspectivePoints = defaultPerspPts)
                            is ImageLayer -> cur.copy(perspectiveEnabled = false, perspectivePoints = defaultPerspPts)
                            else -> cur
                        }
                    }
                    refreshActiveTool()
                }
            )
        )
    }
    return true
}
