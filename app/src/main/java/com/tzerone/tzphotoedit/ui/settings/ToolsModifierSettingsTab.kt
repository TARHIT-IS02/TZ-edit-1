package com.tzerone.tzphotoedit.ui

import android.app.Dialog
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tzerone.tzphotoedit.model.AppSettingsStore
import com.tzerone.tzphotoedit.model.ToolArea
import com.tzerone.tzphotoedit.model.ToolsModifierStore

internal fun buildToolsModifierSettingsTab(
    ui: SettingsTabUiContext
): Pair<LinearLayout, () -> Unit> {
    val context = ui.context
    val callbacks = ui.callbacks
    val dp = ui.dp
    val makeSectionLabel = ui.makeSectionLabel
    val makeSectionCard = ui.makeSectionCard
    val addSwitchRow = ui.addSwitchRow
    val wrapInScrollPage = ui.wrapInScrollPage
    val makeActionButton = ui.makeActionButton
    val themeRefreshHooks = ui.themeRefreshHooks
    var tmCategory = SettingsDialogController.ToolCategory.FOOTER
    var tmSubEmpty = false
        fun currentToolArea(): ToolArea = when (tmCategory) {
            SettingsDialogController.ToolCategory.FOOTER -> ToolArea.FOOTER
            SettingsDialogController.ToolCategory.MAIN_TOOLS -> ToolArea.MAIN_TOOLS
            SettingsDialogController.ToolCategory.TEXT -> if (tmSubEmpty) ToolArea.TEXT_EMPTY else ToolArea.TEXT_SELECTED
            SettingsDialogController.ToolCategory.IMAGE -> if (tmSubEmpty) ToolArea.IMAGE_EMPTY else ToolArea.IMAGE_SELECTED
            SettingsDialogController.ToolCategory.SHAPES -> if (tmSubEmpty) ToolArea.SHAPES_EMPTY else ToolArea.SHAPES_SELECTED
            SettingsDialogController.ToolCategory.BACKGROUND -> ToolArea.BACKGROUND
            SettingsDialogController.ToolCategory.EFFECTS -> ToolArea.EFFECTS
        }

        val tmAdapter = ToolsModifierAdapter(context) {
            if (currentToolArea() == ToolArea.FOOTER) {
                val footerEntries = ToolsModifierStore.getTools(context, ToolArea.FOOTER).associateBy { it.id }
                val updated = AppSettingsStore.update(context) { s ->
                    s.copy(
                        footerShowTemplates = footerEntries["footer_themes"]?.visible ?: s.footerShowTemplates,
                        footerShowText = footerEntries["footer_text"]?.visible ?: s.footerShowText,
                        footerShowImage = footerEntries["footer_image"]?.visible ?: s.footerShowImage,
                        footerShowShapes = footerEntries["footer_shapes"]?.visible ?: s.footerShowShapes,
                        footerShowBg = footerEntries["footer_bg"]?.visible ?: s.footerShowBg,
                        footerShowEffectsTab = footerEntries["footer_effects"]?.visible ?: s.footerShowEffectsTab
                    )
                }
                callbacks.onSettingsChanged(updated)
            }
            callbacks.onToolsModifierChanged()
        }

        val pageToolsModifier = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = true
            clipToPadding = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }

        val catScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val catRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        catScroll.addView(catRow)
        val catBtns = mutableMapOf<SettingsDialogController.ToolCategory, TextView>()
        val subRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        val btnSubSelected = TextView(context)
        val btnSubEmpty = TextView(context)
        val btnCustomizeHud = TextView(context).apply {
            text = "Customize HUD Layout (Drag & Drop)"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isSingleLine = true
            setPadding(dp(12), dp(9), dp(12), dp(9))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        val tvDragHint = TextView(context).apply {
            text = "Hold (~0.5s) and drag any tool (or handle) directly to reorder."
            textSize = 11.5f
            setPadding(dp(2), dp(2), dp(2), dp(6))
        }

        fun refreshToolsModifierList() {
            val d = ui.isDark()
            for ((cat, tv) in catBtns) {
                val active = cat == tmCategory
                tv.background = ThemeManager.pillDrawable(context, d, active = active, radiusDp = 8)
                tv.setTextColor(ThemeManager.pillTextColor(d, active))
            }
            val showSub = tmCategory == SettingsDialogController.ToolCategory.TEXT || tmCategory == SettingsDialogController.ToolCategory.IMAGE || tmCategory == SettingsDialogController.ToolCategory.SHAPES
            subRow.visibility = if (showSub) View.VISIBLE else View.GONE
            if (showSub) {
                btnSubSelected.background = ThemeManager.pillDrawable(context, d, active = !tmSubEmpty, radiusDp = 8)
                btnSubSelected.setTextColor(ThemeManager.pillTextColor(d, !tmSubEmpty))
                btnSubEmpty.background = ThemeManager.pillDrawable(context, d, active = tmSubEmpty, radiusDp = 8)
                btnSubEmpty.setTextColor(ThemeManager.pillTextColor(d, tmSubEmpty))
            }
            val showHudPos = tmCategory == SettingsDialogController.ToolCategory.MAIN_TOOLS
            btnCustomizeHud.visibility = if (showHudPos) View.VISIBLE else View.GONE
            if (showHudPos) {
                btnCustomizeHud.background = ThemeManager.pillDrawable(context, d, active = true, radiusDp = 10)
                btnCustomizeHud.setTextColor(ThemeManager.pillTextColor(d, true))
            }
            val area = currentToolArea()
            tmAdapter.setDarkTheme(d)
            tmAdapter.submitArea(area, ToolsModifierStore.getTools(context, area))
        }

        SettingsDialogController.ToolCategory.values().forEachIndexed { idx, cat ->
            val tv = TextView(context).apply {
                text = cat.title
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isSingleLine = true
                setPadding(dp(12), dp(7), dp(12), dp(7))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx < SettingsDialogController.ToolCategory.values().lastIndex) marginEnd = dp(6)
                }
                setOnClickListener {
                    if (tmCategory != cat) {
                        tmCategory = cat
                        refreshToolsModifierList()
                    }
                }
            }
            catBtns[cat] = tv
            catRow.addView(tv)
        }
        pageToolsModifier.addView(catScroll)

        fun setupSubPill(tv: TextView, label: String, emptyState: Boolean, endMarginDp: Int) {
            tv.apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isSingleLine = true
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (endMarginDp > 0) marginEnd = dp(endMarginDp)
                }
                setOnClickListener {
                    if (tmSubEmpty != emptyState) {
                        tmSubEmpty = emptyState
                        refreshToolsModifierList()
                    }
                }
            }
        }
        setupSubPill(btnSubSelected, "Layer Selected", false, 6)
        setupSubPill(btnSubEmpty, "No Layer Selected", true, 0)
        subRow.addView(btnSubSelected)
        subRow.addView(btnSubEmpty)
        pageToolsModifier.addView(subRow)
        btnCustomizeHud.setOnClickListener {
            val d = ui.isDark()
            val accent = ThemeManager.accentPrimary(d)
            val draftSlots = LinkedHashMap(ToolsModifierStore.getMainToolsHudSlots(context))
            val slotLabels = arrayOf("Top Left", "Top Center", "Top Right", "Mid Left", "Center", "Mid Right", "Bottom Left", "Bottom Center", "Bottom Right")
            val widgetSpecs = listOf(
                "zoom" to "Zoom",
                "layers" to "Layers",
                "history" to "Undo / Redo",
                "tools" to "Grid / Hand"
            )

            val dialog = Dialog(context)
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = GradientDrawable().apply {
                    setColor(ThemeManager.cardElevatedBg(d))
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1), ThemeManager.borderColor(d))
                }
            }

            root.addView(TextView(context).apply {
                text = "Custom HUD Layout"
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ThemeManager.textPrimary(d))
            })
            val tvDrawerHint = TextView(context).apply {
                textSize = 11.5f
                setTextColor(ThemeManager.textSecondary(d))
                setPadding(0, dp(2), 0, dp(10))
            }
            root.addView(tvDrawerHint)

            val popupW = ThemeManager.standardPopupWidth(context)
            val stageW = (popupW - dp(32)).coerceAtLeast(dp(220))
            val stageH = dp(246)
            val stage = FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    stageH
                ).apply {
                    bottomMargin = dp(12)
                }
                background = GradientDrawable().apply {
                    setColor(if (d) Color.parseColor("#111318") else Color.parseColor("#F1F5F9"))
                    cornerRadius = dp(12).toFloat()
                    setStroke(dp(1), ThemeManager.borderColor(d))
                }
            }

            val cellW = stageW / 3f
            val cellH = stageH / 3f
            val slotViews = ArrayList<FrameLayout>(9)
            for (s in 0 until 9) {
                val r = s / 3
                val c = s % 3
                val isCenterBlank = (s == ToolsModifierStore.CENTER_HUD_SLOT)
                val zone = FrameLayout(context).apply {
                    layoutParams = FrameLayout.LayoutParams(cellW.toInt() - dp(10), cellH.toInt() - dp(10)).apply {
                        leftMargin = (c * cellW).toInt() + dp(5)
                        topMargin = (r * cellH).toInt() + dp(5)
                    }
                    background = GradientDrawable().apply {
                        if (isCenterBlank) {
                            setColor(Color.TRANSPARENT)
                            cornerRadius = dp(10).toFloat()
                            setStroke(
                                dp(1),
                                if (d) Color.parseColor("#2A2F3A") else Color.parseColor("#CBD5E1"),
                                dp(5).toFloat(),
                                dp(4).toFloat()
                            )
                        } else {
                            setColor(if (d) Color.parseColor("#1A1E26") else Color.parseColor("#E2E8F0"))
                            cornerRadius = dp(10).toFloat()
                            setStroke(dp(1), ThemeManager.borderColor(d))
                        }
                    }
                    if (!isCenterBlank) {
                        addView(TextView(context).apply {
                            text = slotLabels[s]
                            textSize = 9.5f
                            gravity = Gravity.CENTER
                            setTextColor(ThemeManager.textSecondary(d))
                            alpha = 0.65f
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        })
                    }
                }
                slotViews.add(zone)
                stage.addView(zone)
            }

            fun updateDrawerHint() {
                val lSlot = draftSlots["layers"] ?: 2
                val side = if (lSlot % 3 == 0) "LEFT" else "RIGHT"
                tvDrawerHint.text = "Drag HUD items to any outer slot (center stays blank). Layers Drawer: $side"
            }

            fun highlightSlot(idx: Int?) {
                for (i in slotViews.indices) {
                    if (i == ToolsModifierStore.CENTER_HUD_SLOT) continue
                    val active = (idx == i)
                    slotViews[i].background = GradientDrawable().apply {
                        setColor(
                            if (active) ThemeManager.accentSoftBg(d)
                            else if (d) Color.parseColor("#1A1E26") else Color.parseColor("#E2E8F0")
                        )
                        cornerRadius = dp(10).toFloat()
                        setStroke(dp(if (active) 2 else 1), if (active) accent else ThemeManager.borderColor(d))
                    }
                }
            }

            val pills = LinkedHashMap<String, TextView>()
            fun layoutAllPills() {
                for ((key, pill) in pills) {
                    val rawSlot = (draftSlots[key] ?: 0).coerceIn(0, 8)
                    val s = if (rawSlot == ToolsModifierStore.CENTER_HUD_SLOT) {
                        ToolsModifierStore.getDefaultHudSlots()[key] ?: 0
                    } else {
                        rawSlot
                    }
                    val r = s / 3
                    val c = s % 3
                    val pw = cellW.toInt() - dp(16)
                    val ph = dp(40)
                    pill.layoutParams = FrameLayout.LayoutParams(pw, ph).apply {
                        leftMargin = (c * cellW).toInt() + dp(8)
                        topMargin = (r * cellH + (cellH - ph) * 0.5f).toInt()
                    }
                    pill.translationX = 0f
                    pill.translationY = 0f
                    pill.scaleX = 1f
                    pill.scaleY = 1f
                }
                updateDrawerHint()
            }

            for ((key, label) in widgetSpecs) {
                val pill = TextView(context).apply {
                    text = label
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    isSingleLine = true
                    elevation = dp(4).toFloat()
                    background = ThemeManager.pillDrawable(context, d, active = true, radiusDp = 10)
                    setTextColor(ThemeManager.pillTextColor(d, true))
                }
                var downRawX = 0f
                var downRawY = 0f
                pill.setOnTouchListener { v, ev ->
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                            v.bringToFront()
                            v.scaleX = 1.07f
                            v.scaleY = 1.07f
                            downRawX = ev.rawX
                            downRawY = ev.rawY
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = ev.rawX - downRawX
                            val dy = ev.rawY - downRawY
                            v.translationX = dx
                            v.translationY = dy
                            val cx = v.left + v.width * 0.5f + dx
                            val cy = v.top + v.height * 0.5f + dy
                            val col = (cx / cellW).toInt().coerceIn(0, 2)
                            val row = (cy / cellH).toInt().coerceIn(0, 2)
                            val hoveredSlot = row * 3 + col
                            highlightSlot(if (hoveredSlot == ToolsModifierStore.CENTER_HUD_SLOT) null else hoveredSlot)
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            val cx = v.left + v.width * 0.5f + v.translationX
                            val cy = v.top + v.height * 0.5f + v.translationY
                            val col = (cx / cellW).toInt().coerceIn(0, 2)
                            val row = (cy / cellH).toInt().coerceIn(0, 2)
                            val targetSlot = row * 3 + col
                            val oldSlot = draftSlots[key] ?: 0
                            if (targetSlot != ToolsModifierStore.CENTER_HUD_SLOT && targetSlot != oldSlot) {
                                val occupant = draftSlots.entries.firstOrNull { it.value == targetSlot && it.key != key }?.key
                                draftSlots[key] = targetSlot
                                if (occupant != null) {
                                    draftSlots[occupant] = oldSlot
                                }
                            }
                            highlightSlot(null)
                            layoutAllPills()
                            true
                        }
                        else -> false
                    }
                }
                pills[key] = pill
                stage.addView(pill)
            }
            layoutAllPills()
            root.addView(stage)

            val btnRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            val btnReset = TextView(context).apply {
                text = "Reset"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(14), dp(8), dp(14), dp(8))
                background = ThemeManager.pillDrawable(context, d, active = false, radiusDp = 8)
                setTextColor(ThemeManager.pillTextColor(d, false))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
                setOnClickListener {
                    draftSlots.clear()
                    draftSlots.putAll(ToolsModifierStore.getDefaultHudSlots())
                    layoutAllPills()
                }
            }
            val btnCancel = TextView(context).apply {
                text = "Cancel"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(14), dp(8), dp(14), dp(8))
                background = ThemeManager.pillDrawable(context, d, active = false, radiusDp = 8)
                setTextColor(ThemeManager.pillTextColor(d, false))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
                setOnClickListener { dialog.dismiss() }
            }
            val btnSave = TextView(context).apply {
                text = "Apply"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(16), dp(8), dp(16), dp(8))
                background = ThemeManager.pillDrawable(context, d, active = true, radiusDp = 8)
                setTextColor(ThemeManager.pillTextColor(d, true))
                setOnClickListener {
                    ToolsModifierStore.setMainToolsHudSlots(context, draftSlots)
                    callbacks.onToolsModifierChanged()
                    dialog.dismiss()
                }
            }
            btnRow.addView(btnReset)
            btnRow.addView(btnCancel)
            btnRow.addView(btnSave)
            root.addView(btnRow)

            dialog.setContentView(root)
            dialog.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setGravity(Gravity.CENTER)
                setDimAmount(if (d) 0.62f else 0.45f)
                setLayout(popupW, WindowManager.LayoutParams.WRAP_CONTENT)
            }
            dialog.show()
        }
        pageToolsModifier.addView(btnCustomizeHud)
        pageToolsModifier.addView(tvDragHint)

        val rvToolsPadV = dp(6)
        val toolsCardRadius = dp(12).toFloat()

        val rvTools = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = tmAdapter
            clipChildren = true
            clipToPadding = false
            setPadding(dp(8), rvToolsPadV, dp(8), rvToolsPadV)
            overScrollMode = View.OVER_SCROLL_NEVER
            itemAnimator = null
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        tmAdapter.attachToRecyclerView(rvTools)

        val rvToolsCard = FrameLayout(context).apply {
            clipChildren = true
            clipToPadding = false
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    if (view.width > 0 && view.height > 0) {
                        outline.setRoundRect(0, 0, view.width, view.height, toolsCardRadius)
                    }
                }
            }
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply { bottomMargin = dp(8) }
            addView(rvTools)
        }
        pageToolsModifier.addView(rvToolsCard)

        val btnResetOrder = makeActionButton("Reset to default order", false, 0) {
            val area = currentToolArea()
            com.tzerone.tzphotoedit.ui.dialogs.DialogUiHelpers.showConfirmDialog(
                context = context,
                title = "Confirmation :",
                message = "Are you sure you want to reset the tool order and visibility for ${area.displayTitle} to default?",
                isNested = true
            ) {
                ToolsModifierStore.resetArea(context, area)
                if (area == ToolArea.FOOTER) {
                    val updated = AppSettingsStore.update(context) { s ->
                        s.copy(
                            footerShowTemplates = true,
                            footerShowText = true,
                            footerShowImage = true,
                            footerShowShapes = true,
                            footerShowBg = true,
                            footerShowEffectsTab = true
                        )
                    }
                    callbacks.onSettingsChanged(updated)
                }
                refreshToolsModifierList()
                callbacks.onToolsModifierChanged()
                Toast.makeText(context, "Restored default order for ${area.displayTitle}", Toast.LENGTH_SHORT).show()
            }
        }
        pageToolsModifier.addView(btnResetOrder)
        themeRefreshHooks.add { d ->
            tvDragHint.setTextColor(ThemeManager.textSecondary(d))
            rvToolsCard.background = android.graphics.drawable.GradientDrawable().apply {
                setColor(ThemeManager.panelSecondaryBg(d))
                cornerRadius = toolsCardRadius
            }
            rvToolsCard.foreground = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = toolsCardRadius
                setStroke(dp(1), ThemeManager.borderColor(d))
            }
            refreshToolsModifierList()
        }

    return pageToolsModifier to { refreshToolsModifierList() }
}
