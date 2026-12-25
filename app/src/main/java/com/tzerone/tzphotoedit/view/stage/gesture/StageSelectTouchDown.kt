package com.tzerone.tzphotoedit.view

import android.view.MotionEvent
import com.tzerone.tzphotoedit.engine.LayerTransformMath
import com.tzerone.tzphotoedit.engine.RadialRepeatMath
import com.tzerone.tzphotoedit.engine.RadialRepeatMath.RadialWidgetHit
import com.tzerone.tzphotoedit.engine.radialRepeatConfig
import com.tzerone.tzphotoedit.engine.MultiSelectAndArtboardMath
import com.tzerone.tzphotoedit.model.TextLayer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import com.tzerone.tzphotoedit.view.CanvasStageView.DragMode

internal fun CanvasStageView.handleSelectActionDown(event: MotionEvent, px: Float, py: Float): Boolean {
    clearDragBoundsCache()
    dragSnapshotSent = false
    dragSlopPassed = false
    touchStartViewX = event.x
    touchStartViewY = event.y
    lastTouchViewX = event.x
    lastTouchViewY = event.y
    touchStartProjX = px
    touchStartProjY = py

    // Priority 1: Dragging an editable Grid Guide when gridEditMode is ON
    if (grid.enabled && gridEditMode && grid.showGuides) {
        val ab = project.activeArtboard()
        val lx = px - ab.x
        val ly = py - ab.y
        val hitDist = max(28f / baseScale, 20f)
        val pw = ab.width.toFloat().coerceAtLeast(1f)
        val ph = ab.height.toFloat().coerceAtLeast(1f)
        var bestH = -1
        var bestHD = hitDist
        for (i in grid.hGuides.indices) {
            val d = abs(ly - grid.hGuides[i] * ph)
            if (d < bestHD) {
                bestHD = d; bestH = i
            }
        }
        var bestV = -1
        var bestVD = hitDist
        for (i in grid.vGuides.indices) {
            val d = abs(lx - grid.vGuides[i] * pw)
            if (d < bestVD) {
                bestVD = d; bestV = i
            }
        }
        if (bestH >= 0 || bestV >= 0) {
            val pickH = bestH >= 0 && (bestV < 0 || bestHD <= bestVD)
            selectedGuideIsHorizontal = pickH
            selectedGuideIndex = if (pickH) bestH else bestV
            dragMode = DragMode.MOVE_GUIDE
            val normPos = if (pickH) grid.hGuides[bestH] else grid.vGuides[bestV]
            onGuideSelected?.invoke(pickH, selectedGuideIndex, normPos)
            invalidate()
            return true
        }
    }

    if (selectedLayerIds.size >= 2) {
        val gMapMulti = project.groupMap()
        val selLayersMulti = project.layers.filter {
            it.id in selectedLayerIds &&
                !project.isLayerEffectivelyHidden(it, gMapMulti) &&
                !project.isLayerEffectivelyLocked(it, gMapMulti)
        }
        val radHostMulti = selLayersMulti.firstOrNull { it.radialRepeatConfig().isActive() }
        if (radHostMulti != null) {
            val radCfgMulti = radHostMulti.radialRepeatConfig()
            val vbRadMulti = LayerTransformMath.computeLayerLocalVisualBounds(radHostMulti)
            val wHitMulti = RadialRepeatMath.hitTestWidget(radHostMulti, radCfgMulti, vbRadMulti, px, py, 1f / baseScale.coerceAtLeast(0.05f))
            if (wHitMulti != RadialWidgetHit.NONE) {
                activeRadialWidget = wHitMulti
                dragMode = DragMode.RADIAL_WIDGET
                radialWidgetStartInstances = radCfgMulti.normalizedInstances()
                radialWidgetStartRadius = radCfgMulti.normalizedRadius()
                radialWidgetStartAngleDeg = radCfgMulti.startAngleDeg
                radialWidgetStartSweepDeg = radCfgMulti.normalizedSweepDeg()
                radialWidgetStartEndDeg = radCfgMulti.startAngleDeg + radCfgMulti.normalizedSweepDeg()
                radialWidgetOrigLayer = radHostMulti
                origLayerX = radHostMulti.x
                origLayerY = radHostMulti.y
                postInvalidateOnAnimation()
                return true
            }
        }
        val multiHandle = hitTestMultiTransformHandle(px, py)
        if (multiHandle != LayerTransformMath.StageHandleHit.NONE) {
            val selLayers = selLayersMulti
            val union = MultiSelectAndArtboardMath.computeLayersUnionBounds(selLayers)
            if (union != null && selLayers.isNotEmpty()) {
                multiTransformOrigins = selLayers.map { layer ->
                    MultiSelectAndArtboardMath.LayerOriginSnapshot(
                        id = layer.id,
                        x = layer.x,
                        y = layer.y,
                        width = layer.width,
                        height = layer.height,
                        rotation = layer.rotation,
                        fontSize = (layer as? TextLayer)?.fontSize ?: 0f
                    )
                }
                multiPadOrigins = selLayers.associate { layer ->
                    layer.id to LayerTransformMath.getLayerPaddingConfig(layer)
                }
                multiRadialRadiusOrigins = selLayers
                    .filter { it.radialRepeatConfig().isActive() }
                    .associate { it.id to it.radialRepeatConfig().normalizedRadius() }
                multiGroupOrigCx = union.centerX
                multiGroupOrigCy = union.centerY
                multiGroupCx = union.centerX
                multiGroupCy = union.centerY
                multiGroupOrigW = union.width.coerceAtLeast(0.5f)
                multiGroupOrigH = union.height.coerceAtLeast(0.5f)
                multiGroupActiveW = multiGroupOrigW
                multiGroupActiveH = multiGroupOrigH
                multiGroupPreviewRot = 0f
                multiRotateSnappedDeg = null
                lastRotateSnapDeg = null
                multiOriginRotations = multiTransformOrigins.map { it.rotation }
                activeSelectionHandle = multiHandle
                if (multiHandle == LayerTransformMath.StageHandleHit.ROTATE) {
                    dragMode = DragMode.MULTI_ROTATE
                    origTouchAngleDeg = (atan2(py - multiGroupCy, px - multiGroupCx) * 180.0 / PI).toFloat()
                } else {
                    dragMode = DragMode.MULTI_RESIZE_CORNER
                    multiScaleEdgeMode = when (multiHandle) {
                        LayerTransformMath.StageHandleHit.RESIZE_LEFT,
                        LayerTransformMath.StageHandleHit.RESIZE_RIGHT -> 1
                        LayerTransformMath.StageHandleHit.RESIZE_TOP,
                        LayerTransformMath.StageHandleHit.RESIZE_BOTTOM -> 2
                        else -> 0
                    }
                }
                invalidate()
                return true
            }
        }
    }

    val gMap = project.groupMap()
    val sel = if (selectedLayerIds.size <= 1) {
        project.layers.firstOrNull {
            it.id == selectedLayerId && LayerTransformMath.isLayerSelectableOnArtboard(
                project.isLayerEffectivelyHidden(it, gMap),
                project.isLayerEffectivelyLocked(it, gMap)
            )
        }
    } else null
    if (sel != null) {
        val radCfg = sel.radialRepeatConfig()
        if (radCfg.isActive()) {
            val vbRad = LayerTransformMath.computeLayerLocalVisualBounds(sel)
            val wHit = RadialRepeatMath.hitTestWidget(sel, radCfg, vbRad, px, py, 1f / baseScale.coerceAtLeast(0.05f))
            if (wHit != RadialWidgetHit.NONE) {
                activeRadialWidget = wHit
                dragMode = DragMode.RADIAL_WIDGET
                radialWidgetStartInstances = radCfg.normalizedInstances()
                radialWidgetStartRadius = radCfg.normalizedRadius()
                radialWidgetStartAngleDeg = radCfg.startAngleDeg
                radialWidgetStartSweepDeg = radCfg.normalizedSweepDeg()
                radialWidgetStartEndDeg = radCfg.startAngleDeg + radCfg.normalizedSweepDeg()
                radialWidgetOrigLayer = sel
                origLayerX = sel.x
                origLayerY = sel.y
                postInvalidateOnAnimation()
                return true
            }
        }
        val hitHandleEnum = resolveHandleHitEnum(sel, px, py)
        val handleDragMode = handleHitToDragMode(hitHandleEnum)
        if (handleDragMode != DragMode.NONE) {
            activeSelectionHandle = hitHandleEnum
            dragMode = handleDragMode
            val vb = LayerTransformMath.computeLayerLocalVisualBounds(sel)
            origLayerX = sel.x
            origLayerY = sel.y
            origLayerW = sel.width
            origLayerH = sel.height
            origRot = sel.rotation
            radialWidgetStartRadius = sel.radialRepeatConfig().normalizedRadius()
            origFontSize = (sel as? TextLayer)?.fontSize ?: 0f
            origPadConfig = LayerTransformMath.getLayerPaddingConfig(sel)
            origBoxL = vb.left
            origBoxT = vb.top
            origBoxR = vb.right
            origBoxB = vb.bottom
            origTextPadL = (sel as? TextLayer)?.paddingLeft ?: 12f
            origTextPadR = (sel as? TextLayer)?.paddingRight ?: 12f
            origAspect = (vb.width / vb.height.coerceAtLeast(0.01f)).coerceAtLeast(0.0001f)
            origTouchAngleDeg = (atan2(py - sel.y, px - sel.x) * 180.0 / PI).toFloat()
            singleRotateSnappedDeg = null
            lastRotateSnapDeg = null
            val (lx, ly) = projectToLayerLocal(sel, px, py)
            origLocalX = lx
            origLocalY = ly
            origHandleEdgeOffsetX = when (handleDragMode) {
                DragMode.RESIZE_LEFT -> lx - vb.left
                else -> lx - vb.right
            }
            origHandleEdgeOffsetY = when (handleDragMode) {
                DragMode.RESIZE_TOP -> ly - vb.top
                else -> ly - vb.bottom
            }
            invalidate()
            return true
        }
    }

    cancelPendingContextMenu()
    pendingMultiTapSingleId = null
    lastTouchProjX = px
    lastTouchProjY = py
    moveAnchorProjX = px
    moveAnchorProjY = py

    // Exact bounding-box deselection: resize/rotate handles are already hit-tested above,
    // so any tap outside the bounding box immediately deselects the active layer.
    val nearZoneMargin = 0f
    val deselectMargin = 0f
    val activeMultiUnion = if (selectedLayerIds.size >= 2) {
        val visSel = project.layers.filter {
            it.id in selectedLayerIds && !project.isLayerEffectivelyHidden(it, gMap)
        }
        MultiSelectAndArtboardMath.computeLayersUnionBounds(visSel)
    } else null

    val hit = hitTestLayer(px, py, preferIds = selectedLayerIds)
    if (hit != null) {
        val isAlreadyActiveHit = if (selectedLayerIds.size >= 2) {
            hit.id in selectedLayerIds
        } else {
            hit.id == selectedLayerId
        }
        val hitIdx = if (selectedLayerIds.size >= 2 && !isAlreadyActiveHit) {
            project.layers.indexOfFirst { it.id == hit.id }
        } else -1
        val minSelIdx = if (selectedLayerIds.size >= 2 && !isAlreadyActiveHit) {
            var m = Int.MAX_VALUE
            for (idx in project.layers.indices) {
                if (project.layers[idx].id in selectedLayerIds) {
                    m = idx
                    break
                }
            }
            m
        } else Int.MAX_VALUE
        val hitIsBehindActiveMulti = selectedLayerIds.size >= 2 &&
            !isAlreadyActiveHit &&
            hitIdx in 0 until minSelIdx &&
            MultiSelectAndArtboardMath.isPointWithinMultiSelectZone(px, py, activeMultiUnion, nearZoneMargin)

        if (lockLayerSelectionOnCanvas && !isAlreadyActiveHit) {
            multiMoveOrigins = emptyMap()
            dragMode = DragMode.NONE
            emptyTapPending = false
        } else if ((selectedLayerIds.size >= 2 && hit.id in selectedLayerIds) || hitIsBehindActiveMulti) {
            // Keep multi-selection active on drag or tap; never collapse to a single layer here.
            pendingMultiTapSingleId = null
            multiMoveOrigins = project.layers
                .filter {
                    it.id in selectedLayerIds &&
                        !project.isLayerEffectivelyHidden(it, gMap) &&
                        !project.isLayerEffectivelyLocked(it, gMap)
                }
                .associate { it.id to (it.x to it.y) }
            if (multiMoveOrigins.isNotEmpty()) {
                dragMode = DragMode.MOVE
                origLayerX = activeMultiUnion?.centerX ?: hit.x
                origLayerY = activeMultiUnion?.centerY ?: hit.y
                scheduleContextMenuHold()
            } else {
                dragMode = DragMode.NONE
            }
        } else if (lockLayerSelectionOnCanvas) {
            multiMoveOrigins = emptyMap()
            if (!project.isLayerEffectivelyLocked(hit, gMap)) {
                dragMode = DragMode.MOVE
                origLayerX = hit.x
                origLayerY = hit.y
                scheduleContextMenuHold()
            } else {
                dragMode = DragMode.NONE
            }
        } else {
            val (grpIds, singleId) = MultiSelectAndArtboardMath.resolveCanvasTapSelection(
                project = project,
                tappedLayerId = hit.id,
                activeEnteredGroupId = activeEnteredGroupId
            )
            if (grpIds.size >= 2) {
                val enteredGid = activeEnteredGroupId
                if (enteredGid != null && hit.groupId !in project.descendantGroupIds(enteredGid)) {
                    activeEnteredGroupId = null
                    onEnteredGroupChanged?.invoke(null)
                }
                if (selectedLayerIds != grpIds) {
                    selectedLayerIds = grpIds
                    onMultiLayerSelected?.invoke(grpIds)
                }
                multiMoveOrigins = project.layers
                    .filter {
                        it.id in grpIds &&
                            !project.isLayerEffectivelyHidden(it, gMap) &&
                            !project.isLayerEffectivelyLocked(it, gMap)
                    }
                    .associate { it.id to (it.x to it.y) }
                if (multiMoveOrigins.isNotEmpty()) {
                    dragMode = DragMode.MOVE
                    scheduleContextMenuHold()
                } else {
                    dragMode = DragMode.NONE
                }
                origLayerX = hit.x
                origLayerY = hit.y
            } else {
                val enteredGid = activeEnteredGroupId
                if (enteredGid != null && (hit.groupId == null || hit.groupId !in project.descendantGroupIds(enteredGid))) {
                    activeEnteredGroupId = null
                    onEnteredGroupChanged?.invoke(null)
                }
                multiMoveOrigins = emptyMap()
                val targetId = singleId ?: hit.id
                if (!(selectedLayerId == targetId && selectedLayerIds.isEmpty())) {
                    selectedLayerIds = emptySet()
                    onLayerSelected?.invoke(targetId)
                }
                if (!project.isLayerEffectivelyLocked(hit, gMap)) {
                    dragMode = DragMode.MOVE
                    origLayerX = hit.x
                    origLayerY = hit.y
                    scheduleContextMenuHold()
                } else {
                    dragMode = DragMode.NONE
                }
            }
        }
    } else if (selectedLayerIds.size >= 2 &&
        MultiSelectAndArtboardMath.isPointWithinMultiSelectZone(px, py, activeMultiUnion, nearZoneMargin)
    ) {
        // Touching empty gap inside or right around the multi-selection bounding box drags all selected layers
        pendingMultiTapSingleId = null
        emptyTapPending = false
        multiMoveOrigins = project.layers
            .filter {
                it.id in selectedLayerIds &&
                    !project.isLayerEffectivelyHidden(it, gMap) &&
                    !project.isLayerEffectivelyLocked(it, gMap)
            }
            .associate { it.id to (it.x to it.y) }
        if (multiMoveOrigins.isNotEmpty()) {
            dragMode = DragMode.MOVE
            origLayerX = activeMultiUnion?.centerX ?: px
            origLayerY = activeMultiUnion?.centerY ?: py
            scheduleContextMenuHold()
        } else {
            dragMode = DragMode.NONE
        }
    } else if (selectedLayerIds.size >= 2 &&
        MultiSelectAndArtboardMath.isPointWithinMultiSelectZone(px, py, activeMultiUnion, deselectMargin)
    ) {
        // Near multi-select edges/handles/rotation arc: keep multi-selection intact and avoid accidental deselect/marquee
        multiMoveOrigins = emptyMap()
        dragMode = DragMode.NONE
        emptyTapPending = false
    } else if (sel != null && isPointNearLayer(sel, px, py, deselectMargin)) {
        // Near active single selection / thin line / handle: keep selection intact
        multiMoveOrigins = emptyMap()
        dragMode = DragMode.NONE
        emptyTapPending = false
    } else {
        multiMoveOrigins = emptyMap()
        dragMode = DragMode.NONE
        emptyTapPending = !lockLayerSelectionOnCanvas
    }
    return true
}
