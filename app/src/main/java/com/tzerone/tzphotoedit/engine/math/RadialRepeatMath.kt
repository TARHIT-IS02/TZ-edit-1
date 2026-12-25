package com.tzerone.tzphotoedit.engine

import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.ImageLayer
import com.tzerone.tzphotoedit.model.RadialRepeatConfig
import com.tzerone.tzphotoedit.model.ShapeLayer
import com.tzerone.tzphotoedit.model.TextLayer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure math and widget layout helpers for Adobe Illustrator-style live Radial Repeat.
 * Keeps a single CanvasLayer inside one bounding box (no Group container) with zero-allocation
 * instance iteration for 120 FPS rendering and interactive on-canvas dragging.
 */
object RadialRepeatMath {

    enum class RadialWidgetHit {
        NONE,
        INSTANCES,
        RADIUS,
        SWEEP_START,
        SWEEP_END
    }

    data class WidgetPositions(
        val cx: Float,
        val cy: Float,
        val radius: Float,
        val instancesX: Float,
        val instancesY: Float,
        val radiusX: Float,
        val radiusY: Float,
        val sweepStartX: Float,
        val sweepStartY: Float,
        val sweepEndX: Float,
        val sweepEndY: Float,
        val startAngleDeg: Float,
        val endAngleDeg: Float,
        val sweepAngleDeg: Float
    )

    fun normalizeAngleDeg(deg: Float): Float {
        var a = deg % 360f
        if (a < 0f) a += 360f
        return a
    }

    fun stepAngleDeg(cfg: RadialRepeatConfig): Float {
        val count = cfg.normalizedInstances()
        val sweep = cfg.normalizedSweepDeg()
        return if (cfg.isFullCircle()) {
            360f / count.toFloat()
        } else {
            sweep / (count - 1).coerceAtLeast(1).toFloat()
        }
    }

    inline fun forEachInstance(
        cfg: RadialRepeatConfig,
        block: (index: Int, offsetX: Float, offsetY: Float, itemRotDeg: Float) -> Unit
    ) {
        val count = cfg.normalizedInstances()
        val r = cfg.normalizedRadius()
        val start = cfg.startAngleDeg
        val step = stepAngleDeg(cfg)
        val cx = cfg.centerOffsetX
        val cy = cfg.centerOffsetY
        val rotateItems = cfg.rotateItems
        val degToRad = PI / 180.0
        for (i in 0 until count) {
            val angDeg = start + i * step
            val rad = angDeg * degToRad
            val ox = cx + (cos(rad) * r).toFloat()
            val oy = cy + (sin(rad) * r).toFloat()
            val rot = if (rotateItems) angDeg + 90f else 0f
            block(i, ox, oy, rot)
        }
    }

    /**
     * Exact local bounding box enclosing all rotated instances of the radial pattern.
     */
    fun computeLocalRepeatBounds(
        layer: CanvasLayer,
        cfg: RadialRepeatConfig,
        extraPadPx: Float = 0f
    ): LayerTransformMath.LocalBoxBounds {
        val hw = layer.width * 0.5f + extraPadPx
        val hh = layer.height * 0.5f + extraPadPx
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        val degToRad = PI / 180.0
        forEachInstance(cfg) { _, ox, oy, itemRotDeg ->
            val rad = itemRotDeg * degToRad
            val c = abs(cos(rad)).toFloat()
            val s = abs(sin(rad)).toFloat()
            val ex = hw * c + hh * s
            val ey = hw * s + hh * c
            minX = min(minX, ox - ex)
            minY = min(minY, oy - ey)
            maxX = max(maxX, ox + ex)
            maxY = max(maxY, oy + ey)
        }
        // Always ensure orbit circle itself stays comfortably inside the box
        val r = cfg.normalizedRadius()
        minX = min(minX, cfg.centerOffsetX - r)
        minY = min(minY, cfg.centerOffsetY - r)
        maxX = max(maxX, cfg.centerOffsetX + r)
        maxY = max(maxY, cfg.centerOffsetY + r)
        if (minX > maxX || minY > maxY) {
            return LayerTransformMath.LocalBoxBounds(-hw, -hh, hw, hh)
        }
        return LayerTransformMath.LocalBoxBounds(minX, minY, maxX, maxY)
    }

    /**
     * Computes exact local coordinates of the 4 Adobe Illustrator Radial Repeat widgets:
     * - Instances (up/down circle): right side of the outer bounding box/orbit ring
     * - Radius (ring dot): top-center of the orbit ring (-90°)
     * - Sweep Start / End (splitter wedges): on the orbit ring at start/end of the gap
     */
    fun computeWidgetPositions(
        cfg: RadialRepeatConfig,
        box: LayerTransformMath.LocalBoxBounds
    ): WidgetPositions {
        val cx = cfg.centerOffsetX
        val cy = cfg.centerOffsetY
        val r = cfg.normalizedRadius()
        val start = cfg.startAngleDeg
        val sweep = cfg.normalizedSweepDeg()
        val end = start + sweep
        val degToRad = PI / 180.0

        // Instances handle sits cleanly on the right side of the bounding box (like Illustrator)
        val instX = max(box.right, cx + r)
        val instY = cy

        // Radius handle sits on the orbit ring at top-right (-45°) or top (-90°);
        // keep it clearly separated from sweep handles at bottom (90°).
        val radiusAngRad = -90.0 * degToRad
        val radX = cx + (cos(radiusAngRad) * r).toFloat()
        val radY = cy + (sin(radiusAngRad) * r).toFloat()

        // Sweep start/end splitter wedges on the orbit ring.
        // When closed (360°), place them together at bottom (90°) so user can drag open the gap naturally.
        val sAngDeg = if (cfg.isFullCircle()) 90f else start
        val eAngDeg = if (cfg.isFullCircle()) 90f else end
        val sRad = sAngDeg * degToRad
        val eRad = eAngDeg * degToRad

        return WidgetPositions(
            cx = cx,
            cy = cy,
            radius = r,
            instancesX = instX,
            instancesY = instY,
            radiusX = radX,
            radiusY = radY,
            sweepStartX = cx + (cos(sRad) * r).toFloat(),
            sweepStartY = cy + (sin(sRad) * r).toFloat(),
            sweepEndX = cx + (cos(eRad) * r).toFloat(),
            sweepEndY = cy + (sin(eRad) * r).toFloat(),
            startAngleDeg = sAngDeg,
            endAngleDeg = eAngDeg,
            sweepAngleDeg = sweep
        )
    }

    /**
     * Converts project-space touch point to the layer's local unrotated coordinate space
     * and hit-tests the radial repeat interactive widgets with generous touch slop.
     */
    fun hitTestWidget(
        layer: CanvasLayer,
        cfg: RadialRepeatConfig,
        box: LayerTransformMath.LocalBoxBounds,
        px: Float,
        py: Float,
        invScale: Float
    ): RadialWidgetHit {
        val dx = px - layer.x
        val dy = py - layer.y
        val rad = Math.toRadians(-layer.rotation.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val lx = dx * cosR - dy * sinR
        val ly = dx * sinR + dy * cosR

        val wp = computeWidgetPositions(cfg, box)
        val hitR = max(28f * invScale, 20f)
        val instXOffset = wp.instancesX + 18f * invScale

        // Priority 1: Instances handle (right side circle pill)
        if (hypot(lx - instXOffset, ly - wp.instancesY) <= hitR * 1.15f) {
            return RadialWidgetHit.INSTANCES
        }

        // Priority 2: Sweep end / start splitter wedges (slightly offset outward if closed)
        val wedgeOffset = if (cfg.isFullCircle()) 8f * invScale else 0f
        if (hypot(lx - (wp.sweepEndX + wedgeOffset), ly - wp.sweepEndY) <= hitR) {
            return RadialWidgetHit.SWEEP_END
        }
        if (hypot(lx - (wp.sweepStartX - wedgeOffset), ly - wp.sweepStartY) <= hitR) {
            return RadialWidgetHit.SWEEP_START
        }

        // Priority 3: Radius dot handle OR dragging directly on the blue orbit ring line
        if (hypot(lx - wp.radiusX, ly - wp.radiusY) <= hitR) {
            return RadialWidgetHit.RADIUS
        }
        val distToCenter = hypot(lx - wp.cx, ly - wp.cy)
        if (abs(distToCenter - wp.radius) <= max(14f * invScale, 10f)) {
            return RadialWidgetHit.RADIUS
        }

        return RadialWidgetHit.NONE
    }

    /**
     * Converts a project-space point to the layer's local unrotated coordinate space.
     */
    fun worldToLocal(layer: CanvasLayer, px: Float, py: Float): Pair<Float, Float> {
        val dx = px - layer.x
        val dy = py - layer.y
        val rad = Math.toRadians(-layer.rotation.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        return (dx * cosR - dy * sinR) to (dx * sinR + dy * cosR)
    }

    fun angleDegFromCenter(cx: Float, cy: Float, lx: Float, ly: Float): Float {
        return (atan2(ly - cy, lx - cx) * 180.0 / PI).toFloat()
    }
}

fun CanvasLayer.supportsRadialRepeat(): Boolean =
    this is ShapeLayer || this is TextLayer || this is ImageLayer

fun CanvasLayer.radialRepeatConfig(): RadialRepeatConfig = when (this) {
    is ShapeLayer -> radialRepeat
    is TextLayer -> radialRepeat
    is ImageLayer -> radialRepeat
    else -> RadialRepeatConfig()
}

fun CanvasLayer.withRadialRepeat(cfg: RadialRepeatConfig): CanvasLayer = when (this) {
    is ShapeLayer -> copy(radialRepeat = cfg)
    is TextLayer -> copy(radialRepeat = cfg)
    is ImageLayer -> copy(radialRepeat = cfg)
    else -> this
}
