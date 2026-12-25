package com.tzerone.tzphotoedit.ui.tools

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.tzerone.tzphotoedit.engine.VectorBooleanEngine
import com.tzerone.tzphotoedit.model.BoundedShapeLabel
import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.FillType
import com.tzerone.tzphotoedit.model.LayerContainerKind
import com.tzerone.tzphotoedit.model.LayerGroup
import com.tzerone.tzphotoedit.model.MediaImportHelper
import com.tzerone.tzphotoedit.model.ProjectState
import com.tzerone.tzphotoedit.model.ShapeLayer
import com.tzerone.tzphotoedit.model.StrokeConfig
import com.tzerone.tzphotoedit.model.TextLayer
import com.tzerone.tzphotoedit.ui.ThemeManager
import kotlin.math.abs

/**
 * Adobe Illustrator-grade Offset Path tool (Object -> Path -> Offset Path).
 * Generates a TRUE solid filled vector ShapeLayer (NOT a stroked outline):
 *  - Enabled toggle button matches 3D Text / standard tool panels (pinned header).
 *  - Default join mode is Rounded (Paint.Join.ROUND).
 *  - Uses the standard unified Color tool UI (swatches + Shades / Tints / Tones).
 *  - Commits cleanly via the tool panel Check button (no extra Apply Offset button).
 */
internal fun ToolPanelHost.buildOffsetPathToolUi(body: LinearLayout, sel: CanvasLayer?): Boolean {
    val target = sel ?: getSelectedLayer()
    if (target !is TextLayer && target !is ShapeLayer) {
        buildPopupShell(body = body, centerVertically = true, onReset = null) { left ->
            left.addView(TextView(context).apply {
                text = "Select a Text or Shape layer to use Offset Path."
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(ThemeManager.textSecondary(isDark()))
                setPadding(dp(12), dp(16), dp(12), dp(16))
            })
        }
        return true
    }

    val baseSnapshot: ProjectState = snapshotBeforeEdit ?: getProject()
    val sessionTs = System.currentTimeMillis()
    val autoGroupId = target.groupId ?: "grp_offset_${sessionTs}_${MediaImportHelper.nextSequenceId()}"
    val needsNewGroup = target.groupId == null
    val createdIds = mutableSetOf<String>()

    var offsetEnabled = true
    var offsetPx = 20
    var joinStyle = 0 // 0=Round (default), 1=Bevel, 2=Miter
    var miterLimit = 4
    var offsetColor = Color.BLACK

    fun buildTrueOffsetShapeLayer(
        src: CanvasLayer,
        off: Int,
        join: Int,
        miter: Int,
        col: Int,
        groupId: String
    ): ShapeLayer? {
        if (off == 0) return null
        val basePath = VectorBooleanEngine.extractWorldVectorPath(context, src)
        if (basePath.isEmpty) return null

        val absOff = abs(off).toFloat()
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = absOff * 2f
            strokeJoin = when (join) {
                0 -> Paint.Join.ROUND
                1 -> Paint.Join.BEVEL
                else -> Paint.Join.MITER
            }
            strokeCap = if (join == 0) Paint.Cap.ROUND else Paint.Cap.SQUARE
            strokeMiter = miter.toFloat().coerceAtLeast(1f)
        }

        val bandPath = Path()
        strokePaint.getFillPath(basePath, bandPath)

        val resultPath = Path()
        val opSucceeded = if (off > 0) {
            resultPath.op(basePath, bandPath, Path.Op.UNION)
        } else {
            resultPath.op(basePath, bandPath, Path.Op.DIFFERENCE)
        }
        if (!opSucceeded || resultPath.isEmpty) return null

        val bounds = RectF()
        resultPath.computeBounds(bounds, true)
        if (bounds.width() < 2f || bounds.height() < 2f) return null
        if (!VectorBooleanEngine.hasNonEmptyArea(resultPath)) return null

        val cvp = VectorBooleanEngine.serializePathToNormalizedCvp(
            worldPath = resultPath,
            bounds = bounds,
            flatStepPx = 0.4f
        ) ?: return null

        val newId = "offset_path_${System.currentTimeMillis()}_${MediaImportHelper.nextSequenceId()}"
        return ShapeLayer(
            id = newId,
            name = "${src.name} Offset",
            x = bounds.centerX(),
            y = bounds.centerY(),
            width = bounds.width(),
            height = bounds.height(),
            rotation = 0f,
            rotX = 0f,
            rotY = 0f,
            opacity = src.opacity,
            locked = false,
            hidden = src.hidden,
            groupId = groupId,
            linkGroupId = src.linkGroupId,
            blendMode = src.blendMode,
            shapeLabel = BoundedShapeLabel.CUSTOM_PATH,
            cornerRadius = 0,
            cornerRadii = null,
            fillType = FillType.COLOR,
            colorEnabled = true,
            color = col,
            fillOpacity = 100,
            stroke = StrokeConfig(enabled = false),
            maskEnabled = false,
            perspectiveEnabled = false,
            customVectorPath = cvp
        )
    }

    fun applyPreview() {
        val baseLayers = baseSnapshot.layers.filterNot { it.id in createdIds }
        createdIds.clear()
        if (!offsetEnabled || offsetPx == 0) {
            updateProjectLive(baseSnapshot.copy(layers = baseLayers))
            return
        }
        val origIndex = baseLayers.indexOfFirst { it.id == target.id }
        if (origIndex < 0) return

        val offsetLayer = buildTrueOffsetShapeLayer(
            src = target,
            off = offsetPx,
            join = joinStyle,
            miter = miterLimit,
            col = offsetColor,
            groupId = autoGroupId
        )
        if (offsetLayer == null) {
            updateProjectLive(baseSnapshot.copy(layers = baseLayers))
            return
        }
        createdIds.add(offsetLayer.id)

        val groupedTarget = if (target.groupId == autoGroupId) {
            target
        } else {
            target.copyBase(groupId = autoGroupId)
        }
        val updatedGroups = if (needsNewGroup && baseSnapshot.layerGroups.none { it.id == autoGroupId }) {
            baseSnapshot.layerGroups + LayerGroup(
                id = autoGroupId,
                name = "${target.name} Group",
                parentGroupId = null,
                expanded = true,
                hidden = false,
                locked = false,
                kind = LayerContainerKind.GROUP
            )
        } else {
            baseSnapshot.layerGroups
        }

        val merged = ArrayList<CanvasLayer>(baseLayers.size + 1)
        merged.addAll(baseLayers.subList(0, origIndex))
        merged.add(offsetLayer)
        merged.add(groupedTarget)
        if (origIndex + 1 < baseLayers.size) {
            merged.addAll(baseLayers.subList(origIndex + 1, baseLayers.size))
        }
        updateProjectLive(baseSnapshot.copy(layers = merged, layerGroups = updatedGroups))
    }

    buildPopupShell(
        body = body,
        centerVertically = false,
        onReset = {
            offsetEnabled = false
            offsetPx = 0
            joinStyle = 0
            miterLimit = 4
            applyPreview()
            refreshActiveTool()
        }
    ) { left ->
        val d = isDark()
        // Standard pinned Enabled toggle button matching 3D Text & other tools
        val contentBox = addEnabledSection(left, initialEnabled = offsetEnabled) { checked ->
            offsetEnabled = checked
            applyPreview()
        }

        // Offset slider (-80..120 px)
        addPixelLabSlider(contentBox, "offset", -80, 120, offsetPx, { "${if (it > 0) "+" else ""}${it}px" }) { v ->
            offsetPx = v
            applyPreview()
        }

        // Joins selector (Round default / Bevel / Miter)
        contentBox.addView(TextView(context).apply {
            text = "Joins"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ThemeManager.textSecondary(d))
            setPadding(dp(2), dp(8), dp(2), dp(4))
        })
        val joinRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val joinLabels = listOf("Round" to 0, "Bevel" to 1, "Miter" to 2)
        val joinBtns = ArrayList<TextView>(3)
        fun syncJoins() {
            val activeFill = if (d) Color.parseColor("#3A3A40") else Color.parseColor("#DCECE9")
            val activeStroke = if (d) Color.parseColor("#8A8A94") else Color.parseColor("#5FA399")
            val offFill = if (d) Color.parseColor("#262628") else ThemeManager.cardElevatedBg(false)
            val offStroke = if (d) Color.parseColor("#37363B") else ThemeManager.borderColor(false)
            for (i in joinLabels.indices) {
                val act = joinLabels[i].second == joinStyle
                joinBtns[i].background = GradientDrawable().apply {
                    setColor(if (act) activeFill else offFill)
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(1), if (act) activeStroke else offStroke)
                }
                joinBtns[i].setTextColor(if (d) Color.WHITE else ThemeManager.textPrimary(false))
            }
        }
        for ((label, modeVal) in joinLabels) {
            val btn = TextView(context).apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
                setOnClickListener {
                    joinStyle = modeVal
                    syncJoins()
                    applyPreview()
                }
            }
            joinBtns.add(btn)
            joinRow.addView(btn)
        }
        syncJoins()
        contentBox.addView(joinRow)

        // Miter limit slider
        addPixelLabSlider(contentBox, "miter limit", 1, 20, miterLimit, { "$it" }) { v ->
            miterLimit = v
            applyPreview()
        }

        // Standard Color tool swatch UI (includes Shades / Tints / Tones)
        addUnifiedColorSection(
            parent = contentBox,
            sectionKey = "offset_path_fill",
            showEnableToggle = false,
            title = "Path Fill Color",
            supportsGradient = false,
            currentColor = { offsetColor },
            onPickColor = { chosen ->
                offsetColor = chosen
                applyPreview()
            }
        )
    }

    // Show immediately when the tool opens
    applyPreview()
    return true
}
