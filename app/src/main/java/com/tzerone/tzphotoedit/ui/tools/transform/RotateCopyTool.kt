package com.tzerone.tzphotoedit.ui.tools

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.LayerContainerKind
import com.tzerone.tzphotoedit.model.LayerGroup
import com.tzerone.tzphotoedit.model.MediaImportHelper
import com.tzerone.tzphotoedit.model.ProjectState
import com.tzerone.tzphotoedit.ui.ThemeManager
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Adobe Illustrator-style Rotate Copy (Radial Repeat) tool matching reference workflow:
 *  - Pinned Enabled / Disabled toggle button matching standard tool panels.
 *  - Top action row: Copy (+1) | Fill 360° | Clear for immediate access.
 *  - Clean Quantity slider (no extra circular -/+ stepper pill).
 *  - Ring / Circle Size slider (orbit radius scale %) that expands/contracts the radial
 *    circle from the center pivot while preserving the original shape's own size.
 *  - All generated copies stay grouped with the original layer in a shared GROUP.
 */
internal fun ToolPanelHost.buildRotateCopyToolUi(body: LinearLayout, sel: CanvasLayer?): Boolean {
    val originLayer = sel ?: getSelectedLayer() ?: return true
    val baseSnapshot: ProjectState = snapshotBeforeEdit ?: getProject()
    val sessionTs = System.currentTimeMillis()
    val sharedGroupId = originLayer.groupId ?: "grp_rotcopy_${sessionTs}_${MediaImportHelper.nextSequenceId()}"
    val needsNewGroup = originLayer.groupId == null
    val createdIds = mutableListOf<String>()

    var toolEnabled = true
    var angleDeg = 15
    var pivotOffsetX = 0
    var pivotOffsetY = 160
    var circleSizePct = 100
    var copyCount = 0

    fun scaledPivotX(): Float = pivotOffsetX * (circleSizePct / 100f)
    fun scaledPivotY(): Float = pivotOffsetY * (circleSizePct / 100f)

    fun spawnRotatedCopy(stepIndex: Int): CanvasLayer {
        val pivotX = originLayer.x + scaledPivotX()
        val pivotY = originLayer.y + scaledPivotY()
        val deltaDeg = angleDeg * stepIndex
        val rad = deltaDeg * PI / 180.0
        val dx = (originLayer.x - pivotX).toDouble()
        val dy = (originLayer.y - pivotY).toDouble()
        val cosA = cos(rad)
        val sinA = sin(rad)
        val nx = (pivotX + dx * cosA - dy * sinA).toFloat()
        val ny = (pivotY + dx * sinA + dy * cosA).toFloat()
        val nRot = originLayer.rotation + deltaDeg.toFloat()
        val newId = "rotcopy_${sessionTs}_${stepIndex}_${MediaImportHelper.nextSequenceId()}"
        return originLayer.copyBase(
            id = newId,
            name = "${originLayer.name} Copy $stepIndex",
            x = nx,
            y = ny,
            width = originLayer.width,
            height = originLayer.height,
            rotation = nRot,
            rotX = originLayer.rotX,
            rotY = originLayer.rotY,
            opacity = originLayer.opacity,
            locked = false,
            hidden = originLayer.hidden,
            groupId = sharedGroupId,
            linkGroupId = originLayer.linkGroupId,
            blendMode = originLayer.blendMode
        )
    }

    fun rebuildGroupedCopies(targetCount: Int) {
        copyCount = targetCount.coerceIn(0, 72)
        val baseLayers = baseSnapshot.layers.filterNot { it.id in createdIds }
        createdIds.clear()
        if (!toolEnabled || copyCount == 0) {
            updateProjectLive(baseSnapshot.copy(layers = baseLayers))
            return
        }
        val origIndex = baseLayers.indexOfFirst { it.id == originLayer.id }
        val groupedOrigin = if (originLayer.groupId == sharedGroupId) {
            originLayer
        } else {
            originLayer.copyBase(groupId = sharedGroupId)
        }
        val copies = ArrayList<CanvasLayer>(copyCount)
        for (i in 1..copyCount) {
            val c = spawnRotatedCopy(i)
            createdIds.add(c.id)
            copies.add(c)
        }
        val updatedGroups = if (needsNewGroup && baseSnapshot.layerGroups.none { it.id == sharedGroupId }) {
            baseSnapshot.layerGroups + LayerGroup(
                id = sharedGroupId,
                name = "${originLayer.name} Rotate Group",
                parentGroupId = null,
                expanded = true,
                hidden = false,
                locked = false,
                kind = LayerContainerKind.GROUP
            )
        } else {
            baseSnapshot.layerGroups
        }
        val merged = ArrayList<CanvasLayer>(baseLayers.size + copies.size)
        if (origIndex >= 0) {
            merged.addAll(baseLayers.subList(0, origIndex))
            merged.add(groupedOrigin)
            merged.addAll(copies)
            if (origIndex + 1 < baseLayers.size) {
                merged.addAll(baseLayers.subList(origIndex + 1, baseLayers.size))
            }
        } else {
            merged.addAll(baseLayers)
            merged.addAll(copies)
        }
        updateProjectLive(baseSnapshot.copy(layers = merged, layerGroups = updatedGroups))
    }

    buildPopupShell(
        body = body,
        centerVertically = false,
        onReset = {
            angleDeg = 15
            pivotOffsetX = 0
            pivotOffsetY = 160
            circleSizePct = 100
            rebuildGroupedCopies(0)
            refreshActiveTool()
        }
    ) { left ->
        val d = isDark()
        val qtySliderRef = arrayOfNulls<SliderControl>(1)
        val statusView = TextView(context).apply {
            text = "Copies grouped: $copyCount"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ThemeManager.textSecondary(d))
            setPadding(dp(2), dp(2), dp(2), dp(4))
        }

        fun syncQtyUi() {
            statusView.text = if (!toolEnabled) "Rotate Copy disabled"
            else if (copyCount == 0) "No copies yet"
            else "Copies grouped: $copyCount"
        }

        // Standard pinned Enabled / Disabled toggle button
        val contentBox = addEnabledSection(left, initialEnabled = toolEnabled) { checked ->
            toolEnabled = checked
            rebuildGroupedCopies(copyCount)
            syncQtyUi()
        }

        contentBox.addView(statusView)

        // Top symmetrical action row for quick access: Copy (+1) | Fill 360° | Clear
        val actRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(2), 0, dp(8)) }
        }
        fun makeActionBtn(label: String, primary: Boolean, onClick: () -> Unit): TextView =
            TextView(context).apply {
                text = label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (primary) Color.WHITE else if (d) Color.WHITE else ThemeManager.textPrimary(false))
                background = GradientDrawable().apply {
                    setColor(
                        if (primary) tealColor()
                        else if (d) Color.parseColor("#2A2A2F")
                        else ThemeManager.cardElevatedBg(false)
                    )
                    cornerRadius = dp(10).toFloat()
                    if (!primary) setStroke(dp(1), if (d) Color.parseColor("#44444C") else ThemeManager.borderColor(false))
                }
                layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
                setOnClickListener { onClick() }
            }

        actRow.addView(makeActionBtn("Copy (+1)", true) {
            toolEnabled = true
            val next = (copyCount + 1).coerceAtMost(72)
            rebuildGroupedCopies(next)
            qtySliderRef[0]?.setValue(next)
            syncQtyUi()
        })
        actRow.addView(makeActionBtn("Fill 360°", true) {
            toolEnabled = true
            val safeAngle = angleDeg.coerceIn(1, 180)
            val total = (floor(360.0 / safeAngle.toDouble()).toInt() - 1).coerceIn(1, 72)
            rebuildGroupedCopies(total)
            qtySliderRef[0]?.setValue(total)
            syncQtyUi()
            Toast.makeText(context, "Grouped $total radial copies", Toast.LENGTH_SHORT).show()
        })
        actRow.addView(makeActionBtn("Clear", false) {
            rebuildGroupedCopies(0)
            qtySliderRef[0]?.setValue(0)
            syncQtyUi()
        })
        contentBox.addView(actRow)

        // Quantity slider (clean single slider control — no extra +/- pill)
        qtySliderRef[0] = addPixelLabSlider(contentBox, "quantity", 0, 72, copyCount, { "$it" }) { v ->
            rebuildGroupedCopies(v)
            syncQtyUi()
        }

        // Circle / Orbit Size slider (scales ring radius from center while keeping shape size fixed)
        addPixelLabSlider(contentBox, "circle size", 20, 250, circleSizePct, { "${it}%" }) { v ->
            circleSizePct = v
            if (copyCount > 0) rebuildGroupedCopies(copyCount)
        }

        // Angle slider
        val angleSliderRef = arrayOfNulls<SliderControl>(1)
        angleSliderRef[0] = addPixelLabSlider(contentBox, "angle", 1, 180, angleDeg, { "${it}°" }) { v ->
            angleDeg = v
            if (copyCount > 0) rebuildGroupedCopies(copyCount)
        }

        // Quick Illustrator angle presets (15° default matches reference video)
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(4), 0, dp(8)) }
        }
        val presets = listOf(15, 30, 45, 60, 90)
        val presetBtns = ArrayList<TextView>(presets.size)
        fun syncPresets() {
            val activeFill = if (d) Color.parseColor("#3A3A40") else Color.parseColor("#DCECE9")
            val activeStroke = if (d) Color.parseColor("#8A8A94") else Color.parseColor("#5FA399")
            val offFill = if (d) Color.parseColor("#262628") else ThemeManager.cardElevatedBg(false)
            val offStroke = if (d) Color.parseColor("#37363B") else ThemeManager.borderColor(false)
            for (i in presets.indices) {
                val act = presets[i] == angleDeg
                presetBtns[i].background = GradientDrawable().apply {
                    setColor(if (act) activeFill else offFill)
                    cornerRadius = dp(9).toFloat()
                    setStroke(dp(1), if (act) activeStroke else offStroke)
                }
                presetBtns[i].setTextColor(if (d) Color.WHITE else ThemeManager.textPrimary(false))
            }
        }
        for (ang in presets) {
            val btn = TextView(context).apply {
                text = "${ang}°"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
                setOnClickListener {
                    angleDeg = ang
                    angleSliderRef[0]?.setValue(ang)
                    syncPresets()
                    if (copyCount > 0) rebuildGroupedCopies(copyCount)
                }
            }
            presetBtns.add(btn)
            presetRow.addView(btn)
        }
        syncPresets()
        contentBox.addView(presetRow)

        addPixelLabSlider(contentBox, "pivot x", -450, 450, pivotOffsetX, { "${it}px" }) { v ->
            pivotOffsetX = v
            if (copyCount > 0) rebuildGroupedCopies(copyCount)
        }
        addPixelLabSlider(contentBox, "pivot y", -450, 450, pivotOffsetY, { "${it}px" }) { v ->
            pivotOffsetY = v
            if (copyCount > 0) rebuildGroupedCopies(copyCount)
        }
    }
    return true
}
