package com.tzerone.tzphotoedit.view

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import com.tzerone.tzphotoedit.engine.RenderCacheManager

    internal fun CanvasStageView.getWorkspaceDotsPaintImpl(): Paint {
    workspaceDotsPaintCache?.let { return it }
    val spacing = kotlin.math.round(22f * resources.displayMetrics.density).toInt().coerceAtLeast(16)
    val dotRadius = (1.1f * resources.displayMetrics.density).coerceAtLeast(1.2f)
    val bmp = Bitmap.createBitmap(spacing, spacing, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(if (isDarkTheme) Color.parseColor("#121212") else Color.parseColor("#FAFAFA"))
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkTheme) Color.argb(40, 255, 255, 255) else Color.argb(46, 127, 127, 127)
        style = Paint.Style.FILL
    }
    c.drawCircle(spacing * 0.5f, spacing * 0.5f, dotRadius, dotPaint)
    return Paint().apply {
        shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }.also { workspaceDotsPaintCache = it }
}

    internal fun CanvasStageView.dpPxImpl(dpVal: Float): Float = dpVal * context.resources.displayMetrics.density

    internal fun CanvasStageView.uiDensityScaleImpl(): Float = (context.resources.displayMetrics.density / 2f).coerceIn(1f, 1.8f)

    internal fun CanvasStageView.onAttachedToWindowImpl() {
    RenderCacheManager.addAsyncFrameListener(asyncFrameListener)
    syncCutoutAntsLoop()
}

    internal fun CanvasStageView.onDetachedFromWindowImpl() {
    cancelPendingContextMenu()
    removeCallbacks(cutoutAntsRunnable)
    cutoutAntsRunning = false
    cutoutJobGen.incrementAndGet()
    eyedropperSnapshotGen++
    eyedropperBitmap?.recycle()
    eyedropperBitmap = null
    clearDragBoundsCache()
    RenderCacheManager.setInteractiveDrag(false)
    RenderCacheManager.setViewportZooming(false)
    shadowDragging = false
    dragSnapshotSent = false
    RenderCacheManager.removeAsyncFrameListener(asyncFrameListener)
}

    internal fun CanvasStageView.onWindowVisibilityChangedImpl(visibility: Int) {
    if (visibility != View.VISIBLE) {
        cancelPendingContextMenu()
        removeCallbacks(cutoutAntsRunnable)
        cutoutAntsRunning = false
        RenderCacheManager.setInteractiveDrag(false)
    RenderCacheManager.setViewportZooming(false)
    } else {
        syncCutoutAntsLoop()
    }
}

    internal fun CanvasStageView.onSizeChangedImpl(w: Int, h: Int, oldw: Int, oldh: Int) {
    if (w > 0 && h > 0 && autoFit) {
        fitToScreen()
    } else if (w > 0 && h > 0) {
        notifyViewportOrGridChanged()
    }
}

