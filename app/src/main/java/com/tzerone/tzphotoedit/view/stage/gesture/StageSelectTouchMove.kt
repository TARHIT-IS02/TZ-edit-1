package com.tzerone.tzphotoedit.view

import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import com.tzerone.tzphotoedit.engine.LayerTransformMath
import com.tzerone.tzphotoedit.engine.RadialRepeatMath
import com.tzerone.tzphotoedit.engine.RadialRepeatMath.RadialWidgetHit
import com.tzerone.tzphotoedit.engine.radialRepeatConfig
import com.tzerone.tzphotoedit.engine.withRadialRepeat
import com.tzerone.tzphotoedit.engine.MultiSelectAndArtboardMath
import com.tzerone.tzphotoedit.engine.PixelLabRenderer
import com.tzerone.tzphotoedit.engine.RenderCacheManager
import com.tzerone.tzphotoedit.model.AppSettingsStore
import com.tzerone.tzphotoedit.engine.SnapEngine
import com.tzerone.tzphotoedit.model.ShapeLayer
import com.tzerone.tzphotoedit.model.TextLayer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import com.tzerone.tzphotoedit.view.CanvasStageView.DragMode

internal fun CanvasStageView.handleSelectActionMove(event: MotionEvent, px: Float, py: Float): Boolean {
    lastTouchViewX = event.x
    lastTouchViewY = event.y
    if (hypot(event.x - touchStartViewX, event.y - touchStartViewY) >= dpPx(4f)) {
        cancelPendingContextMenu()
    }
    val gMap = project.groupMap()
    if (dragMode == DragMode.NONE && emptyTapPending && dragToSelectEnabled && !lockLayerSelectionOnCanvas) {
        if (hypot(event.x - touchStartViewX, event.y - touchStartViewY) >= dpPx(5f)) {
            tempSelectableLayers.clear()
            for (l in project.layers) {
                if (!project.isLayerEffectivelyHidden(l, gMap) && !project.isLayerEffectivelyLocked(l, gMap)) {
                    tempSelectableLayers.add(l)
                }
            }
            dragMode = DragMode.MARQUEE
            emptyTapPending = false
            marqueeRect = RectF(touchStartProjX, touchStartProjY, px, py)
            selectedLayerIds = MultiSelectAndArtboardMath.selectIntersectingLayers(
                tempSelectableLayers, touchStartProjX, touchStartProjY, px, py
            )
            invalidate()
            return true
        }
    }
    if (dragMode == DragMode.RADIAL_WIDGET && activeRadialWidget != RadialWidgetHit.NONE) {
        val origLayer = radialWidgetOrigLayer ?: return true
        val baseLayer = project.layers.firstOrNull { it.id == origLayer.id } ?: origLayer
        val curCfg = baseLayer.radialRepeatConfig()
        if (!curCfg.isActive()) return true
        if (!dragSnapshotSent) {
            dragSnapshotSent = true
            RenderCacheManager.setInteractiveDrag(true)
        }
        val updatedCfg = when (activeRadialWidget) {
            RadialWidgetHit.INSTANCES -> {
                // Drag UP increases copy count, drag DOWN decreases copy count (matching Illustrator 00:13-00:14)
                val dyDp = (touchStartViewY - event.y) / resources.displayMetrics.density.coerceAtLeast(1f)
                val deltaCount = (dyDp / 14f).toInt()
                val nextCount = (radialWidgetStartInstances + deltaCount).coerceIn(2, 72)
                curCfg.copy(instances = nextCount)
            }
            RadialWidgetHit.RADIUS -> {
                val (lx, ly) = RadialRepeatMath.worldToLocal(baseLayer, px, py)
                val dist = hypot(lx - curCfg.centerOffsetX, ly - curCfg.centerOffsetY)
                curCfg.copy(radius = if (dist <= 12f) 0f else dist.coerceIn(0f, 800f))
            }
            RadialWidgetHit.SWEEP_START -> {
                val (lx, ly) = RadialRepeatMath.worldToLocal(baseLayer, px, py)
                val touchAng = RadialRepeatMath.angleDegFromCenter(curCfg.centerOffsetX, curCfg.centerOffsetY, lx, ly)
                val fixedEnd = if (radialWidgetStartSweepDeg >= 359.5f) 90f else radialWidgetStartEndDeg
                var newSweep = RadialRepeatMath.normalizeAngleDeg(fixedEnd - touchAng)
                if (newSweep < 15f) newSweep = 15f
                if (newSweep > 356f) newSweep = 360f
                val newStart = if (newSweep >= 359.5f) -90f else fixedEnd - newSweep
                curCfg.copy(startAngleDeg = newStart, sweepAngleDeg = newSweep)
            }
            RadialWidgetHit.SWEEP_END -> {
                val (lx, ly) = RadialRepeatMath.worldToLocal(baseLayer, px, py)
                val touchAng = RadialRepeatMath.angleDegFromCenter(curCfg.centerOffsetX, curCfg.centerOffsetY, lx, ly)
                val fixedStart = if (radialWidgetStartSweepDeg >= 359.5f) 90f else radialWidgetStartAngleDeg
                var newSweep = RadialRepeatMath.normalizeAngleDeg(touchAng - fixedStart)
                if (newSweep < 15f) newSweep = 15f
                if (newSweep > 356f) newSweep = 360f
                val newStart = if (newSweep >= 359.5f) -90f else fixedStart
                curCfg.copy(startAngleDeg = newStart, sweepAngleDeg = newSweep)
            }
            RadialWidgetHit.NONE -> curCfg
        }
        if (selectedLayerIds.size >= 2) {
            val updatedLayers = project.layers.map { l ->
                if (l.id in selectedLayerIds && l.radialRepeatConfig().isActive()) {
                    l.withRadialRepeat(updatedCfg)
                } else {
                    l
                }
            }
            project = project.copy(layers = updatedLayers)
            onMultiLayersTransformed?.invoke(updatedLayers)
        } else {
            val nextLayer = baseLayer.withRadialRepeat(updatedCfg)
            project = project.copy(layers = project.layers.map { if (it.id == nextLayer.id) nextLayer else it })
            onLayerTransform?.invoke(nextLayer)
        }
        postInvalidateOnAnimation()
        return true
    }
    if (dragMode == DragMode.MARQUEE) {
        tempSelectableLayers.clear()
        for (l in project.layers) {
            if (!project.isLayerEffectivelyHidden(l, gMap) && !project.isLayerEffectivelyLocked(l, gMap)) {
                tempSelectableLayers.add(l)
            }
        }
        marqueeRect = RectF(touchStartProjX, touchStartProjY, px, py)
        val hitIds = MultiSelectAndArtboardMath.selectIntersectingLayers(
            tempSelectableLayers, touchStartProjX, touchStartProjY, px, py
        )
        if (hitIds != selectedLayerIds) {
            selectedLayerIds = hitIds
        }
        invalidate()
        return true
    }
    if (emptyTapPending && hypot(event.x - touchStartViewX, event.y - touchStartViewY) >= dpPx(5f)) {
        emptyTapPending = false
    }
    if (dragMode == DragMode.MOVE_GUIDE) {
        val ab = project.activeArtboard()
        val pw = ab.width.toFloat().coerceAtLeast(1f)
        val ph = ab.height.toFloat().coerceAtLeast(1f)
        var snappedLx = px - ab.x
        var snappedLy = py - ab.y
        if (advancedGridTool && grid.snap) {
            val sp = SnapEngine.snapPoint(
                x = snappedLx,
                y = snappedLy,
                canvasWidth = pw,
                canvasHeight = ph,
                gridEnabled = grid.enabled,
                gridSize = grid.size,
                zoom = baseScale,
                magneticFieldPx = grid.magneticField,
                snapStrengthPct = grid.snapStrength,
                showGuides = false
            )
            snappedLx += sp.dx
            snappedLy += sp.dy
            onActiveSnapGuidesChanged?.invoke(
                if (selectedGuideIsHorizontal) null else sp.guideX,
                if (selectedGuideIsHorizontal) sp.guideY else null
            )
        } else {
            onActiveSnapGuidesChanged?.invoke(null, null)
        }
        if (selectedGuideIsHorizontal && selectedGuideIndex in grid.hGuides.indices) {
            val norm = (snappedLy / ph).coerceIn(0.01f, 0.99f)
            val updated = grid.hGuides.toMutableList().apply { set(selectedGuideIndex, norm) }
            grid = grid.copy(hGuides = updated)
            onGridChanged?.invoke(grid)
            onGuideSelected?.invoke(true, selectedGuideIndex, norm)
        } else if (!selectedGuideIsHorizontal && selectedGuideIndex in grid.vGuides.indices) {
            val norm = (snappedLx / pw).coerceIn(0.01f, 0.99f)
            val updated = grid.vGuides.toMutableList().apply { set(selectedGuideIndex, norm) }
            grid = grid.copy(vGuides = updated)
            onGridChanged?.invoke(grid)
            onGuideSelected?.invoke(false, selectedGuideIndex, norm)
        }
        return true
    }
    if (dragMode == DragMode.NONE) return true
    if ((dragMode == DragMode.MULTI_RESIZE_CORNER || dragMode == DragMode.MULTI_ROTATE) && multiTransformOrigins.isNotEmpty()) {
        if (!dragSlopPassed) {
            if (hypot(event.x - touchStartViewX, event.y - touchStartViewY) < dpPx(4f)) {
                return true
            }
            dragSlopPassed = true
        }
        if (!dragSnapshotSent) {
            dragSnapshotSent = true
            RenderCacheManager.setInteractiveDrag(true)
            onBeforeTransform?.invoke()
        }
        if (dragMode == DragMode.MULTI_ROTATE) {
            val curAngleDeg = (atan2(py - multiGroupCy, px - multiGroupCx) * 180.0 / PI).toFloat()
            val rawDelta = MultiSelectAndArtboardMath.normalizeSignedAngleDeg(curAngleDeg - origTouchAngleDeg)
            val snapRes = MultiSelectAndArtboardMath.snapGroupRotationDelta(
                rawDeltaDeg = rawDelta,
                originRotations = multiOriginRotations,
                snapEnabled = rotationSnapEnabled
            )
            val deltaDeg = snapRes.deltaDeg
            multiRotateSnappedDeg = snapRes.snappedDisplayDeg
            val canonicalSnap = snapRes.snappedDisplayDeg?.let { if (it == -180f) 180f else it }
            if (canonicalSnap != null) {
                if (lastRotateSnapDeg != canonicalSnap) {
                    lastRotateSnapDeg = canonicalSnap
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            } else {
                lastRotateSnapDeg = null
            }
            multiGroupPreviewRot = deltaDeg
            val poses = MultiSelectAndArtboardMath.computeGroupRotateTransform(
                origins = multiTransformOrigins,
                pivotX = multiGroupCx,
                pivotY = multiGroupCy,
                deltaDeg = deltaDeg
            )
            val updated = project.layers.map { l ->
                val pose = poses[l.id]
                if (pose != null) l.copyBase(x = pose.x, y = pose.y, rotation = pose.rotation) else l
            }
            onMultiLayersTransformed?.invoke(updated)
            invalidate()
        } else {
            var rawScale = if (multiScaleEdgeMode == 1) {
                val origDx = touchStartProjX - multiScaleAnchorX
                if (abs(origDx) > 0.5f) ((px - multiScaleAnchorX) / origDx) else 1f
            } else if (multiScaleEdgeMode == 2) {
                val origDy = touchStartProjY - multiScaleAnchorY
                if (abs(origDy) > 0.5f) ((py - multiScaleAnchorY) / origDy) else 1f
            } else {
                val diagX = touchStartProjX - multiScaleAnchorX
                val diagY = touchStartProjY - multiScaleAnchorY
                val lenSq = (diagX * diagX + diagY * diagY).coerceAtLeast(0.25f)
                (((px - multiScaleAnchorX) * diagX + (py - multiScaleAnchorY) * diagY) / lenSq)
            }.coerceAtLeast(0.001f)

            if (grid.snap || grid.artboardSnap) {
                val ab = project.activeArtboard()
                val pw = ab.width.toFloat().coerceAtLeast(1f)
                val ph = ab.height.toFloat().coerceAtLeast(1f)
                val sxPreview = if (multiScaleEdgeMode == 2) 1f else rawScale
                val syPreview = if (multiScaleEdgeMode == 1) 1f else rawScale
                val activeW = multiGroupOrigW * sxPreview
                val activeH = multiGroupOrigH * syPreview
                val activeCx = multiScaleAnchorX + (multiGroupOrigCx - multiScaleAnchorX) * sxPreview
                val activeCy = multiScaleAnchorY + (multiGroupOrigCy - multiScaleAnchorY) * syPreview
                val candEdgeX = if (multiScaleEdgeMode == 2) Float.NaN else if (touchStartProjX >= multiScaleAnchorX) activeCx + activeW * 0.5f else activeCx - activeW * 0.5f
                val candEdgeY = if (multiScaleEdgeMode == 1) Float.NaN else if (touchStartProjY >= multiScaleAnchorY) activeCy + activeH * 0.5f else activeCy - activeH * 0.5f
                val effGridMesh = grid.snap && (grid.showPixelGrid || advancedGridTool)
                val snapX = if (!candEdgeX.isNaN()) {
                    LayerTransformMath.snapEdgeCoordinate(
                        rawCoord = candEdgeX - ab.x,
                        draggedCrossStart = (activeCy - activeH * 0.5f) - ab.y,
                        draggedCrossEnd = (activeCy + activeH * 0.5f) - ab.y,
                        isHorizontalAxisCoord = true,
                        canvasWidth = pw,
                        canvasHeight = ph,
                        otherBounds = emptyList(),
                        snapEnabled = true,
                        gridEnabled = grid.enabled,
                        showGuides = grid.showGuides,
                        guidesNorm = grid.vGuides,
                        showPixelGrid = effGridMesh,
                        gridStep = grid.size,
                        baseScale = baseScale,
                        magneticFieldPx = grid.magneticField,
                        includeArtboardLines = grid.artboardSnap
                    )
                } else null
                val snapY = if (!candEdgeY.isNaN()) {
                    LayerTransformMath.snapEdgeCoordinate(
                        rawCoord = candEdgeY - ab.y,
                        draggedCrossStart = (activeCx - activeW * 0.5f) - ab.x,
                        draggedCrossEnd = (activeCx + activeW * 0.5f) - ab.x,
                        isHorizontalAxisCoord = false,
                        canvasWidth = pw,
                        canvasHeight = ph,
                        otherBounds = emptyList(),
                        snapEnabled = true,
                        gridEnabled = grid.enabled,
                        showGuides = grid.showGuides,
                        guidesNorm = grid.hGuides,
                        showPixelGrid = effGridMesh,
                        gridStep = grid.size,
                        baseScale = baseScale,
                        magneticFieldPx = grid.magneticField,
                        includeArtboardLines = grid.artboardSnap
                    )
                } else null
                val distX = if (snapX?.snapped == true) abs((snapX.snappedCoord + ab.x) - candEdgeX) else Float.MAX_VALUE
                val distY = if (snapY?.snapped == true) abs((snapY.snappedCoord + ab.y) - candEdgeY) else Float.MAX_VALUE
                val guidesOut = ArrayList<LayerTransformMath.SmartGuideLine>(4)
                if (snapX?.snapped == true && distX <= distY) {
                    val targetWorldX = snapX.snappedCoord + ab.x
                    val origSpanX = abs((if (touchStartProjX >= multiScaleAnchorX) multiGroupOrigCx + multiGroupOrigW * 0.5f else multiGroupOrigCx - multiGroupOrigW * 0.5f) - multiScaleAnchorX).coerceAtLeast(0.5f)
                    rawScale = (abs(targetWorldX - multiScaleAnchorX) / origSpanX).coerceAtLeast(0.001f)
                    for (g in snapX.guides) {
                        guidesOut.add(g.copy(coord = g.coord + ab.x, startSpan = g.startSpan + ab.y, endSpan = g.endSpan + ab.y))
                    }
                } else if (snapY?.snapped == true) {
                    val targetWorldY = snapY.snappedCoord + ab.y
                    val origSpanY = abs((if (touchStartProjY >= multiScaleAnchorY) multiGroupOrigCy + multiGroupOrigH * 0.5f else multiGroupOrigCy - multiGroupOrigH * 0.5f) - multiScaleAnchorY).coerceAtLeast(0.5f)
                    rawScale = (abs(targetWorldY - multiScaleAnchorY) / origSpanY).coerceAtLeast(0.001f)
                    for (g in snapY.guides) {
                        guidesOut.add(g.copy(coord = g.coord + ab.y, startSpan = g.startSpan + ab.x, endSpan = g.endSpan + ab.x))
                    }
                }
                activeSmartGuides = guidesOut
            } else {
                activeSmartGuides = emptyList()
                activeSmartSpacingGuides = emptyList()
            }

            val hasActiveRadialInGroup = multiRadialRadiusOrigins.isNotEmpty()
            val scaleX = if (multiScaleEdgeMode == 2 && !hasActiveRadialInGroup) 1f else rawScale
            val scaleY = if (multiScaleEdgeMode == 1 && !hasActiveRadialInGroup) 1f else rawScale
            multiGroupActiveW = multiGroupOrigW * scaleX
            multiGroupActiveH = multiGroupOrigH * scaleY
            multiGroupCx = multiScaleAnchorX + (multiGroupOrigCx - multiScaleAnchorX) * scaleX
            multiGroupCy = multiScaleAnchorY + (multiGroupOrigCy - multiScaleAnchorY) * scaleY
            val poses = MultiSelectAndArtboardMath.computeGroupAxisScaleTransform(
                origins = multiTransformOrigins,
                anchorX = multiScaleAnchorX,
                anchorY = multiScaleAnchorY,
                scaleX = scaleX,
                scaleY = scaleY
            )
            val updated = project.layers.map { l ->
                val pose = poses[l.id]
                if (pose == null) {
                    l
                } else {
                    val scaledLayer = LayerTransformMath.withScaledPadding(
                        l,
                        multiPadOrigins[l.id],
                        scaleX,
                        scaleY
                    )
                    if (scaledLayer is TextLayer) {
                        if (pose.fontSize > 0f && multiScaleEdgeMode == 0) {
                            val probe = scaledLayer.copy(fontSize = pose.fontSize.coerceAtLeast(0.5f))
                            val (nw, nh) = PixelLabRenderer.measureWrappedTextBounds(probe, pose.width, context)
                            probe.copy(x = pose.x, y = pose.y, width = nw, height = nh)
                        } else if (multiScaleEdgeMode == 1) {
                            val (nw, nh) = PixelLabRenderer.measureWrappedTextBounds(scaledLayer, pose.width, context)
                            scaledLayer.copy(x = pose.x, y = pose.y, width = nw, height = nh)
                        } else {
                            val origSnap = multiTransformOrigins.firstOrNull { it.id == scaledLayer.id }
                            val origH = origSnap?.height?.coerceAtLeast(0.01f) ?: scaledLayer.height.coerceAtLeast(0.01f)
                            val ratio = (pose.height / origH).coerceAtLeast(0.001f)
                            val baseFs = (origSnap?.fontSize ?: scaledLayer.fontSize).coerceAtLeast(0.5f)
                            val probe = scaledLayer.copy(fontSize = (baseFs * ratio).coerceAtLeast(0.5f))
                            val (nw, nh) = PixelLabRenderer.measureWrappedTextBounds(probe, pose.width, context)
                            probe.copy(x = pose.x, y = pose.y, width = nw, height = nh)
                        }
                    } else {
                        val moved = scaledLayer.copyBase(x = pose.x, y = pose.y, width = pose.width, height = pose.height)
                        val startRad = multiRadialRadiusOrigins[moved.id]
                        if (startRad != null && moved.radialRepeatConfig().isActive()) {
                            moved.withRadialRepeat(
                                moved.radialRepeatConfig().copy(
                                    radius = (startRad * rawScale).coerceIn(0f, 800f)
                                )
                            )
                        } else {
                            moved
                        }
                    }
                }
            }
            onMultiLayersTransformed?.invoke(updated)
            invalidate()
        }
        return true
    }
    if (dragMode == DragMode.MOVE && multiMoveOrigins.size >= 2) {
        lastTouchProjX = px
        lastTouchProjY = py
        if (!dragSlopPassed) {
            val moveSlop = moveTouchSlopPx()
            if (hypot(event.x - touchStartViewX, event.y - touchStartViewY) < moveSlop) {
                return true
            }
            cancelPendingContextMenu()
            pendingMultiTapSingleId = null
            val (anchorVx, anchorVy) = LayerTransformMath.computeSlopBoundaryViewPoint(
                touchStartViewX, touchStartViewY, event.x, event.y, moveSlop
            )
            val (axProj, ayProj) = viewToProject(anchorVx, anchorVy)
            moveAnchorProjX = axProj
            moveAnchorProjY = ayProj
            dragSlopPassed = true
        }
        if (!dragSnapshotSent) {
            dragSnapshotSent = true
            RenderCacheManager.setInteractiveDrag(true)
            onBeforeTransform?.invoke()
        }
        var dx = px - moveAnchorProjX
        var dy = py - moveAnchorProjY
        if (grid.snap || grid.artboardSnap) {
            val ab = project.activeArtboard()
            val selectedOrigBounds = multiMoveOrigins.entries.mapNotNull { (id, origPos) ->
                val layer = project.layers.firstOrNull { it.id == id } ?: return@mapNotNull null
                val abRect = MultiSelectAndArtboardMath.computeLayerAabb(
                    layer.copyBase(x = origPos.first, y = origPos.second)
                )
                LayerTransformMath.LayerBounds(
                    id = id,
                    left = abRect.left,
                    centerX = abRect.centerX,
                    right = abRect.right,
                    top = abRect.top,
                    centerY = abRect.centerY,
                    bottom = abRect.bottom
                )
            }
            if (selectedOrigBounds.isNotEmpty()) {
                val uLeft = selectedOrigBounds.minOf { it.left }
                val uTop = selectedOrigBounds.minOf { it.top }
                val uRight = selectedOrigBounds.maxOf { it.right }
                val uBottom = selectedOrigBounds.maxOf { it.bottom }
                val otherBounds = if (grid.snap) {
                    project.layers.filter {
                        it.id !in multiMoveOrigins.keys && !project.isLayerEffectivelyHidden(it, gMap)
                    }.map { l ->
                        val abRect = MultiSelectAndArtboardMath.computeLayerAabb(l)
                        LayerTransformMath.LayerBounds(
                            id = l.id,
                            left = abRect.left,
                            centerX = abRect.centerX,
                            right = abRect.right,
                            top = abRect.top,
                            centerY = abRect.centerY,
                            bottom = abRect.bottom
                        )
                    }.toMutableList()
                } else mutableListOf()
                if (grid.artboardSnap) {
                    for (art in project.effectiveArtboards()) {
                        if (art.id != ab.id) {
                            otherBounds.add(
                                LayerTransformMath.LayerBounds(
                                    id = "__ab_${art.id}",
                                    left = art.x,
                                    centerX = art.x + art.width * 0.5f,
                                    right = art.x + art.width,
                                    top = art.y,
                                    centerY = art.y + art.height * 0.5f,
                                    bottom = art.y + art.height
                                )
                            )
                        }
                    }
                }
                val mSnap = LayerTransformMath.snapMultiSelectMove(
                    unionLeft = uLeft,
                    unionTop = uTop,
                    unionRight = uRight,
                    unionBottom = uBottom,
                    rawDx = dx,
                    rawDy = dy,
                    artboardX = ab.x,
                    artboardY = ab.y,
                    artboardWidth = ab.width.toFloat(),
                    artboardHeight = ab.height.toFloat(),
                    otherBounds = otherBounds,
                    advancedGridTool = advancedGridTool,
                    snapEnabled = grid.snap,
                    artboardSnap = grid.artboardSnap,
                    gridEnabled = grid.enabled,
                    gridSize = grid.size,
                    showGuides = grid.showGuides,
                    vGuidesNorm = grid.vGuides,
                    hGuidesNorm = grid.hGuides,
                    showPixelGrid = grid.showPixelGrid || advancedGridTool,
                    baseScale = baseScale,
                    magneticFieldPx = grid.magneticField,
                    snapStrengthPct = grid.snapStrength
                )
                dx = mSnap.snappedDx
                dy = mSnap.snappedDy
                activeSmartGuides = mSnap.guides
                onActiveSnapGuidesChanged?.invoke(mSnap.advGuideX, mSnap.advGuideY)
            }
        } else {
            activeSmartGuides = emptyList()
            activeSmartSpacingGuides = emptyList()
            onActiveSnapGuidesChanged?.invoke(null, null)
        }
        val movedMap = HashMap<String, Pair<Float, Float>>(multiMoveOrigins.size)
        for ((id, orig) in multiMoveOrigins) {
            movedMap[id] = (orig.first + dx) to (orig.second + dy)
        }
        onMultiLayersMoved?.invoke(movedMap)
        return true
    }
    if (dragMode == DragMode.MOVE) {
        lastTouchProjX = px
        lastTouchProjY = py
    }
    val sel = project.layers.firstOrNull {
        it.id == selectedLayerId &&
            !project.isLayerEffectivelyHidden(it, gMap) &&
            !project.isLayerEffectivelyLocked(it, gMap)
    } ?: return true

    if (!dragSlopPassed) {
        if (dragMode == DragMode.MOVE) {
            val moveSlop = moveTouchSlopPx()
            if (hypot(event.x - touchStartViewX, event.y - touchStartViewY) < moveSlop) {
                return true
            }
            cancelPendingContextMenu()
            val (anchorVx, anchorVy) = LayerTransformMath.computeSlopBoundaryViewPoint(
                touchStartViewX, touchStartViewY, event.x, event.y, moveSlop
            )
            val (axProj, ayProj) = viewToProject(anchorVx, anchorVy)
            moveAnchorProjX = axProj
            moveAnchorProjY = ayProj
            dragSlopPassed = true
        } else {
            if (hypot(event.x - touchStartViewX, event.y - touchStartViewY) < dpPx(5f)) {
                return true
            }
            dragSlopPassed = true
        }
    }

    if (!dragSnapshotSent) {
        dragSnapshotSent = true
        RenderCacheManager.setInteractiveDrag(true)
        onBeforeTransform?.invoke()
    }

    when (dragMode) {
        DragMode.MOVE -> {
            var nx = origLayerX + (px - moveAnchorProjX)
            var ny = origLayerY + (py - moveAnchorProjY)
            val ab = project.activeArtboard()
            val selAabb = MultiSelectAndArtboardMath.computeLayerAabb(sel.copyBase(x = nx, y = ny))
            val vCxOffset = selAabb.centerX - nx
            val vCyOffset = selAabb.centerY - ny
            val halfW = (selAabb.width * 0.5f).coerceAtLeast(0.5f)
            val halfH = (selAabb.height * 0.5f).coerceAtLeast(0.5f)
            if (advancedGridTool && (grid.snap || grid.artboardSnap)) {
                activeSmartGuides = emptyList()
                activeSmartSpacingGuides = emptyList()
                val sd = SnapEngine.snapDelta(
                    left = selAabb.left - ab.x,
                    centerX = selAabb.centerX - ab.x,
                    right = selAabb.right - ab.x,
                    top = selAabb.top - ab.y,
                    centerY = selAabb.centerY - ab.y,
                    bottom = selAabb.bottom - ab.y,
                    canvasWidth = ab.width.toFloat(),
                    canvasHeight = ab.height.toFloat(),
                    gridEnabled = grid.enabled,
                    gridSize = grid.size,
                    zoom = baseScale,
                    magneticFieldPx = grid.magneticField,
                    snapStrengthPct = grid.snapStrength,
                    showGuides = grid.showGuides,
                    vGuidesNorm = grid.vGuides,
                    hGuidesNorm = grid.hGuides
                )
                nx += sd.dx
                ny += sd.dy
                onActiveSnapGuidesChanged?.invoke(sd.guideX, sd.guideY)
            } else {
                val posSnapOn = AppSettingsStore.get(context).positionSnapEnabled
                if (grid.snap || grid.artboardSnap || posSnapOn) {
                onActiveSnapGuidesChanged?.invoke(null, null)
                val relBounds = getCachedOtherBoundsRelative(
                    excludeLayerId = sel.id,
                    ab = ab,
                    snapLayers = grid.snap || posSnapOn,
                    snapArtboards = grid.artboardSnap,
                    excludeActiveArtboard = false
                )
                val snapRes = LayerTransformMath.snapMoveWithSmartGuides(
                    centerX = selAabb.centerX - ab.x,
                    centerY = selAabb.centerY - ab.y,
                    halfW = halfW,
                    halfH = halfH,
                    canvasWidth = ab.width.toFloat(),
                    canvasHeight = ab.height.toFloat(),
                    otherBounds = relBounds,
                    snapEnabled = grid.snap || grid.artboardSnap || posSnapOn,
                    gridEnabled = grid.enabled,
                    showGuides = grid.showGuides,
                    vGuidesNorm = grid.vGuides,
                    hGuidesNorm = grid.hGuides,
                    showPixelGrid = grid.showPixelGrid,
                    gridStep = grid.size,
                    baseScale = baseScale,
                    magneticFieldPx = grid.magneticField,
                    includeArtboardLines = grid.artboardSnap || grid.snap,
                    equalSpacingSnapEnabled = posSnapOn
                )
                nx = snapRes.snappedX + ab.x - vCxOffset
                ny = snapRes.snappedY + ab.y - vCyOffset
                activeSmartGuides = snapRes.guides.map { g ->
                    LayerTransformMath.SmartGuideLine(
                        isHorizontal = g.isHorizontal,
                        coord = g.coord + if (g.isHorizontal) ab.y else ab.x,
                        startSpan = g.startSpan + if (g.isHorizontal) ab.x else ab.y,
                        endSpan = g.endSpan + if (g.isHorizontal) ab.x else ab.y,
                        isCanvasOrCenter = g.isCanvasOrCenter
                    )
                }
                activeSmartSpacingGuides = snapRes.spacingGuides.map { sg ->
                    LayerTransformMath.SmartSpacingGuide(
                        isHorizontal = sg.isHorizontal,
                        start = sg.start + if (sg.isHorizontal) ab.x else ab.y,
                        end = sg.end + if (sg.isHorizontal) ab.x else ab.y,
                        crossCoord = sg.crossCoord + if (sg.isHorizontal) ab.y else ab.x,
                        gapPx = sg.gapPx
                    )
                }
                } else {
                    activeSmartGuides = emptyList()
                    activeSmartSpacingGuides = emptyList()
                    onActiveSnapGuidesChanged?.invoke(null, null)
                }
            }
            onLayerTransform?.invoke(sel.copyBase(x = nx, y = ny))
        }
        DragMode.RESIZE_CORNER -> {
            val radCornerCfg = sel.radialRepeatConfig()
            if (radCornerCfg.isActive()) {
                val (lx, ly) = projectToOriginLocal(px, py)
                val cx = radCornerCfg.centerOffsetX
                val cy = radCornerCfg.centerOffsetY
                val origDist = hypot(origLocalX - cx, origLocalY - cy).coerceAtLeast(1f)
                val curDist = hypot(lx - cx, ly - cy).coerceAtLeast(0.5f)
                val uniformScale = (curDist / origDist).coerceIn(0.05f, 8f)
                val nextW = (origLayerW * uniformScale).coerceAtLeast(8f)
                val nextH = (origLayerH * uniformScale).coerceAtLeast(8f)
                val nextR = (radialWidgetStartRadius * uniformScale).coerceIn(0f, 800f)
                val scaledRad = sel.copyBase(x = origLayerX, y = origLayerY, width = nextW, height = nextH)
                    .withRadialRepeat(radCornerCfg.copy(radius = nextR))
                onLayerTransform?.invoke(scaledRad)
                postInvalidateOnAnimation()
                return true
            }
            val (lx, ly) = projectToOriginLocal(px, py)
            val origBoxW = (origBoxR - origBoxL).coerceAtLeast(0.5f)
            val origBoxH = (origBoxB - origBoxT).coerceAtLeast(0.5f)
            val ax = origBoxL
            val ay = origBoxT
            val origDx = origLocalX - ax
            val origDy = origLocalY - ay
            val lenSq = (origDx * origDx + origDy * origDy).coerceAtLeast(0.25f)
            var scale = (((lx - ax) * origDx + (ly - ay) * origDy) / lenSq).coerceAtLeast(0.001f)
            val minW = 0.5f
            val minH = 0.5f
            sizeSnapMatchedW = false
            sizeSnapMatchedH = false
            sizeSnapRefWBounds = null
            sizeSnapRefHBounds = null

            val ab = project.activeArtboard()
            val others = getCachedOtherBoundsWorld(
                excludeLayerId = sel.id,
                ab = ab,
                snapLayers = grid.snap,
                snapArtboards = grid.artboardSnap,
                excludeActiveArtboard = true
            )
            val rawCornerW = (origBoxW * scale).coerceAtLeast(minW)
            val rawCornerH = (rawCornerW / origAspect).coerceAtLeast(minH)
            val normRot = ((origRot % 360f) + 360f) % 360f
            val isHorizRot = abs(normRot) < 2.5f || abs(normRot - 180f) < 2.5f || abs(normRot - 360f) < 2.5f
            val isVertRot = abs(normRot - 90f) < 2.5f || abs(normRot - 270f) < 2.5f
            val (anchorCanvasX, anchorCanvasY) = originLocalShiftToCanvas(ax, ay)
            val (rawCornerCanvasX, rawCornerCanvasY) = originLocalShiftToCanvas(
                ax + rawCornerW,
                ay + rawCornerH
            )
            val cornerSnap = LayerTransformMath.snapCornerResize(
                rawW = rawCornerW,
                rawH = rawCornerH,
                origAspect = origAspect,
                isShapeLayer = sel is ShapeLayer,
                isHorizRot = isHorizRot,
                isVertRot = isVertRot,
                anchorCanvasX = anchorCanvasX,
                anchorCanvasY = anchorCanvasY,
                rawCornerCanvasX = rawCornerCanvasX,
                rawCornerCanvasY = rawCornerCanvasY,
                artboardX = ab.x,
                artboardY = ab.y,
                artboardWidth = ab.width.toFloat(),
                artboardHeight = ab.height.toFloat(),
                otherBounds = others,
                snapEnabled = grid.snap,
                artboardSnap = grid.artboardSnap,
                gridEnabled = grid.enabled,
                showGuides = grid.showGuides,
                vGuidesNorm = grid.vGuides,
                hGuidesNorm = grid.hGuides,
                showPixelGrid = grid.showPixelGrid || advancedGridTool,
                gridStep = grid.size,
                baseScale = baseScale,
                magneticFieldPx = grid.magneticField,
                minW = minW,
                minH = minH
            )
            activeSmartGuides = cornerSnap.guides
            val edgeSnappedCorner = cornerSnap.edgeSnapped
            var targetCornerW = cornerSnap.width
            var targetCornerH = cornerSnap.height
            scale = (targetCornerW / origBoxW.coerceAtLeast(0.01f)).coerceAtLeast(0.001f)

            if (grid.snap && !edgeSnappedCorner) {
                val sizeSnap = LayerTransformMath.snapResizeDimensions(
                    rawW = targetCornerW,
                    rawH = targetCornerH,
                    centerX = origLayerX,
                    centerY = origLayerY,
                    otherBounds = others,
                    snapEnabled = true,
                    gridEnabled = grid.enabled,
                    baseScale = baseScale,
                    magneticFieldPx = grid.magneticField,
                    snapW = true,
                    snapH = true
                )
                val dw = if (sizeSnap.matchedWidth) abs(sizeSnap.snappedW - targetCornerW) else Float.MAX_VALUE
                val dh = if (sizeSnap.matchedHeight) abs(sizeSnap.snappedH - targetCornerH) else Float.MAX_VALUE
                if (sizeSnap.matchedWidth && dw <= dh) {
                    scale = (sizeSnap.snappedW / origBoxW.coerceAtLeast(0.01f)).coerceAtLeast(0.001f)
                    targetCornerW = (origBoxW * scale).coerceAtLeast(minW)
                    targetCornerH = (targetCornerW / origAspect).coerceAtLeast(minH)
                    sizeSnapMatchedW = true
                    sizeSnapRefWBounds = sizeSnap.matchedWidthBounds
                } else if (sizeSnap.matchedHeight) {
                    scale = ((sizeSnap.snappedH * origAspect) / origBoxW.coerceAtLeast(0.01f)).coerceAtLeast(0.001f)
                    targetCornerW = (origBoxW * scale).coerceAtLeast(minW)
                    targetCornerH = (targetCornerW / origAspect).coerceAtLeast(minH)
                    sizeSnapMatchedH = true
                    sizeSnapRefHBounds = sizeSnap.matchedHeightBounds
                }
            }
            val scaleX = (targetCornerW / origBoxW).coerceAtLeast(0.001f)
            val scaleY = (targetCornerH / origBoxH).coerceAtLeast(0.001f)
            val padded = LayerTransformMath.withScaledPadding(sel, origPadConfig, scaleX, scaleY)
            if (padded is TextLayer) {
                val nextFont = (origFontSize * scale).coerceAtLeast(0.5f)
                val fontRatio = (nextFont / origFontSize.coerceAtLeast(0.01f)).coerceAtLeast(0.001f)
                val targetW = (origLayerW * fontRatio).coerceAtLeast(0.5f)
                val probe = padded.copy(fontSize = nextFont)
                val (nw, nh) = PixelLabRenderer.measureWrappedTextBounds(probe, targetW, context)
                val measured = probe.copy(width = nw, height = nh)
                val newVb = LayerTransformMath.computeLayerLocalVisualBounds(measured)
                val (nx, ny) = originLocalShiftToCanvas(origBoxL - newVb.left, origBoxT - newVb.top)
                onLayerTransform?.invoke(measured.copy(x = nx, y = ny))
            } else {
                val nw = (origLayerW * scaleX).coerceAtLeast(0.5f)
                val nh = (origLayerH * scaleY).coerceAtLeast(0.5f)
                val resized = padded.copyBase(width = nw, height = nh)
                val newVb = LayerTransformMath.computeLayerLocalVisualBounds(resized)
                val (nx, ny) = originLocalShiftToCanvas(origBoxL - newVb.left, origBoxT - newVb.top)
                onLayerTransform?.invoke(resized.copyBase(x = nx, y = ny))
            }
        }
        DragMode.RESIZE_RIGHT -> {
            val (lx, _) = projectToOriginLocal(px, py)
            val origBoxW = (origBoxR - origBoxL).coerceAtLeast(0.5f)
            val origBoxH = (origBoxB - origBoxT).coerceAtLeast(0.5f)
            val rawRightEdge = lx - origHandleEdgeOffsetX
            val rightEdge = snapLocalEdge(sel.id, rawRightEdge, isLocalXEdge = true, isPositiveSide = true)
            val edgeDidSnap = activeSmartGuides.isNotEmpty()
            val minW = 0.5f
            var targetBoxW = (rightEdge - origBoxL).coerceAtLeast(minW)
            sizeSnapMatchedW = false
            sizeSnapMatchedH = false
            sizeSnapRefWBounds = null
            sizeSnapRefHBounds = null
            if (grid.snap && !edgeDidSnap) {
                val sizeSnap = LayerTransformMath.snapResizeDimensions(
                    rawW = targetBoxW,
                    rawH = origBoxH,
                    centerX = origLayerX,
                    centerY = origLayerY,
                    otherBounds = getCachedOtherBoundsWorld(sel.id, project.activeArtboard(), snapLayers = true, snapArtboards = false, excludeActiveArtboard = true),
                    snapEnabled = true,
                    gridEnabled = grid.enabled,
                    baseScale = baseScale,
                    magneticFieldPx = grid.magneticField,
                    snapW = true,
                    snapH = false
                )
                if (sizeSnap.matchedWidth && sizeSnap.snappedW >= minW) {
                    targetBoxW = sizeSnap.snappedW
                    sizeSnapMatchedW = true
                    sizeSnapRefWBounds = sizeSnap.matchedWidthBounds
                }
            }
            val scaleX = (targetBoxW / origBoxW).coerceAtLeast(0.001f)
            val padded = LayerTransformMath.withScaledPadding(sel, origPadConfig, scaleX, 1f)
            val targetInnerW = (origLayerW * scaleX).coerceAtLeast(0.5f)
            if (padded is TextLayer) {
                val (nw, nh) = PixelLabRenderer.measureWrappedTextBounds(padded, targetInnerW, context)
                val measured = padded.copy(width = nw, height = nh)
                val newVb = LayerTransformMath.computeLayerLocalVisualBounds(measured)
                val (nx, ny) = originLocalShiftToCanvas(origBoxL - newVb.left, origBoxT - newVb.top)
                onLayerTransform?.invoke(measured.copy(x = nx, y = ny))
            } else {
                val resized = padded.copyBase(width = targetInnerW)
                val newVb = LayerTransformMath.computeLayerLocalVisualBounds(resized)
                val (nx, ny) = originLocalShiftToCanvas(
                    origBoxL - newVb.left,
                    (origBoxT + origBoxB) * 0.5f - newVb.centerY
                )
                onLayerTransform?.invoke(resized.copyBase(x = nx, y = ny))
            }
        }
        DragMode.RESIZE_LEFT -> {
            val (lx, _) = projectToOriginLocal(px, py)
            val origBoxW = (origBoxR - origBoxL).coerceAtLeast(0.5f)
            val origBoxH = (origBoxB - origBoxT).coerceAtLeast(0.5f)
            val rawLeftEdge = lx - origHandleEdgeOffsetX
            val leftEdge = snapLocalEdge(sel.id, rawLeftEdge, isLocalXEdge = true, isPositiveSide = false)
            val edgeDidSnap = activeSmartGuides.isNotEmpty()
            val minW = 0.5f
            var targetBoxW = (origBoxR - leftEdge).coerceAtLeast(minW)
            sizeSnapMatchedW = false
            sizeSnapMatchedH = false
            sizeSnapRefWBounds = null
            sizeSnapRefHBounds = null
            if (grid.snap && !edgeDidSnap) {
                val sizeSnap = LayerTransformMath.snapResizeDimensions(
                    rawW = targetBoxW,
                    rawH = origBoxH,
                    centerX = origLayerX,
                    centerY = origLayerY,
                    otherBounds = getCachedOtherBoundsWorld(sel.id, project.activeArtboard(), snapLayers = true, snapArtboards = false, excludeActiveArtboard = true),
                    snapEnabled = true,
                    gridEnabled = grid.enabled,
                    baseScale = baseScale,
                    magneticFieldPx = grid.magneticField,
                    snapW = true,
                    snapH = false
                )
                if (sizeSnap.matchedWidth && sizeSnap.snappedW >= minW) {
                    targetBoxW = sizeSnap.snappedW
                    sizeSnapMatchedW = true
                    sizeSnapRefWBounds = sizeSnap.matchedWidthBounds
                }
            }
            val scaleX = (targetBoxW / origBoxW).coerceAtLeast(0.001f)
            val padded = LayerTransformMath.withScaledPadding(sel, origPadConfig, scaleX, 1f)
            val targetInnerW = (origLayerW * scaleX).coerceAtLeast(0.5f)
            if (padded is TextLayer) {
                val (nw, nh) = PixelLabRenderer.measureWrappedTextBounds(padded, targetInnerW, context)
                val measured = padded.copy(width = nw, height = nh)
                val newVb = LayerTransformMath.computeLayerLocalVisualBounds(measured)
                val (nx, ny) = originLocalShiftToCanvas(origBoxR - newVb.right, origBoxT - newVb.top)
                onLayerTransform?.invoke(measured.copy(x = nx, y = ny))
            } else {
                val resized = padded.copyBase(width = targetInnerW)
                val newVb = LayerTransformMath.computeLayerLocalVisualBounds(resized)
                val (nx, ny) = originLocalShiftToCanvas(
                    origBoxR - newVb.right,
                    (origBoxT + origBoxB) * 0.5f - newVb.centerY
                )
                onLayerTransform?.invoke(resized.copyBase(x = nx, y = ny))
            }
        }
        DragMode.RESIZE_BOTTOM -> {
            val (_, ly) = projectToOriginLocal(px, py)
            val origBoxW = (origBoxR - origBoxL).coerceAtLeast(0.5f)
            val origBoxH = (origBoxB - origBoxT).coerceAtLeast(0.5f)
            val rawBottomEdge = ly - origHandleEdgeOffsetY
            val bottomEdge = snapLocalEdge(sel.id, rawBottomEdge, isLocalXEdge = false, isPositiveSide = true)
            val edgeDidSnap = activeSmartGuides.isNotEmpty()
            val minH = 0.5f
            var targetBoxH = (bottomEdge - origBoxT).coerceAtLeast(minH)
            sizeSnapMatchedW = false
            sizeSnapMatchedH = false
            sizeSnapRefWBounds = null
            sizeSnapRefHBounds = null
            if (grid.snap && !edgeDidSnap) {
                val sizeSnap = LayerTransformMath.snapResizeDimensions(
                    rawW = origBoxW,
                    rawH = targetBoxH,
                    centerX = origLayerX,
                    centerY = origLayerY,
                    otherBounds = getCachedOtherBoundsWorld(sel.id, project.activeArtboard(), snapLayers = true, snapArtboards = false, excludeActiveArtboard = true),
                    snapEnabled = true,
                    gridEnabled = grid.enabled,
                    baseScale = baseScale,
                    magneticFieldPx = grid.magneticField,
                    snapW = false,
                    snapH = true
                )
                if (sizeSnap.matchedHeight && sizeSnap.snappedH >= minH) {
                    targetBoxH = sizeSnap.snappedH
                    sizeSnapMatchedH = true
                    sizeSnapRefHBounds = sizeSnap.matchedHeightBounds
                }
            }
            val scaleY = (targetBoxH / origBoxH).coerceAtLeast(0.001f)
            val padded = LayerTransformMath.withScaledPadding(sel, origPadConfig, 1f, scaleY)
            if (padded is TextLayer) {
                val nextFont = (origFontSize * scaleY).coerceAtLeast(0.5f)
                val probe = padded.copy(fontSize = nextFont)
                val (nw, nh) = PixelLabRenderer.measureWrappedTextBounds(probe, origLayerW, context)
                val measured = probe.copy(width = nw, height = nh)
                val newVb = LayerTransformMath.computeLayerLocalVisualBounds(measured)
                val (nx, ny) = originLocalShiftToCanvas(
                    (origBoxL + origBoxR) * 0.5f - newVb.centerX,
                    origBoxT - newVb.top
                )
                onLayerTransform?.invoke(measured.copy(x = nx, y = ny))
            } else {
                val targetInnerH = (origLayerH * scaleY).coerceAtLeast(0.5f)
                val resized = padded.copyBase(height = targetInnerH)
                val newVb = LayerTransformMath.computeLayerLocalVisualBounds(resized)
                val (nx, ny) = originLocalShiftToCanvas(
                    (origBoxL + origBoxR) * 0.5f - newVb.centerX,
                    origBoxT - newVb.top
                )
                onLayerTransform?.invoke(resized.copyBase(x = nx, y = ny))
            }
        }
        DragMode.RESIZE_TOP -> {
            val (_, ly) = projectToOriginLocal(px, py)
            val origBoxW = (origBoxR - origBoxL).coerceAtLeast(0.5f)
            val origBoxH = (origBoxB - origBoxT).coerceAtLeast(0.5f)
            val rawTopEdge = ly - origHandleEdgeOffsetY
            val topEdge = snapLocalEdge(sel.id, rawTopEdge, isLocalXEdge = false, isPositiveSide = false)
            val edgeDidSnap = activeSmartGuides.isNotEmpty()
            val minH = 0.5f
            var targetBoxH = (origBoxB - topEdge).coerceAtLeast(minH)
            sizeSnapMatchedW = false
            sizeSnapMatchedH = false
            sizeSnapRefWBounds = null
            sizeSnapRefHBounds = null
            if (grid.snap && !edgeDidSnap) {
                val sizeSnap = LayerTransformMath.snapResizeDimensions(
                    rawW = origBoxW,
                    rawH = targetBoxH,
                    centerX = origLayerX,
                    centerY = origLayerY,
                    otherBounds = getCachedOtherBoundsWorld(sel.id, project.activeArtboard(), snapLayers = true, snapArtboards = false, excludeActiveArtboard = true),
                    snapEnabled = true,
                    gridEnabled = grid.enabled,
                    baseScale = baseScale,
                    magneticFieldPx = grid.magneticField,
                    snapW = false,
                    snapH = true
                )
                if (sizeSnap.matchedHeight && sizeSnap.snappedH >= minH) {
                    targetBoxH = sizeSnap.snappedH
                    sizeSnapMatchedH = true
                    sizeSnapRefHBounds = sizeSnap.matchedHeightBounds
                }
            }
            val scaleY = (targetBoxH / origBoxH).coerceAtLeast(0.001f)
            val padded = LayerTransformMath.withScaledPadding(sel, origPadConfig, 1f, scaleY)
            if (padded is TextLayer) {
                val nextFont = (origFontSize * scaleY).coerceAtLeast(0.5f)
                val probe = padded.copy(fontSize = nextFont)
                val (nw, nh) = PixelLabRenderer.measureWrappedTextBounds(probe, origLayerW, context)
                val measured = probe.copy(width = nw, height = nh)
                val newVb = LayerTransformMath.computeLayerLocalVisualBounds(measured)
                val (nx, ny) = originLocalShiftToCanvas(
                    (origBoxL + origBoxR) * 0.5f - newVb.centerX,
                    origBoxB - newVb.bottom
                )
                onLayerTransform?.invoke(measured.copy(x = nx, y = ny))
            } else {
                val targetInnerH = (origLayerH * scaleY).coerceAtLeast(0.5f)
                val resized = padded.copyBase(height = targetInnerH)
                val newVb = LayerTransformMath.computeLayerLocalVisualBounds(resized)
                val (nx, ny) = originLocalShiftToCanvas(
                    (origBoxL + origBoxR) * 0.5f - newVb.centerX,
                    origBoxB - newVb.bottom
                )
                onLayerTransform?.invoke(resized.copyBase(x = nx, y = ny))
            }
        }
        DragMode.ROTATE -> {
            activeSmartGuides = emptyList()
            activeSmartSpacingGuides = emptyList()
            val curAngleDeg = (atan2(py - sel.y, px - sel.x) * 180.0 / PI).toFloat()
            val rawDeg = LayerTransformMath.normalizeSignedRotationDeg(origRot + (curAngleDeg - origTouchAngleDeg))
            val snapRes = LayerTransformMath.snapRotationAngle45(
                rawAngleDeg = rawDeg,
                snapEnabled = rotationSnapEnabled
            )
            val deg = snapRes.angleDeg
            singleRotateSnappedDeg = snapRes.snappedDisplayDeg
            val canonicalSnap = snapRes.snappedDisplayDeg?.let { if (it == -180f) 180f else it }
            if (canonicalSnap != null) {
                if (lastRotateSnapDeg != canonicalSnap) {
                    lastRotateSnapDeg = canonicalSnap
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            } else {
                lastRotateSnapDeg = null
            }
            onLayerTransform?.invoke(sel.copyBase(rotation = deg))
        }
        else -> Unit
    }
    return true
}
