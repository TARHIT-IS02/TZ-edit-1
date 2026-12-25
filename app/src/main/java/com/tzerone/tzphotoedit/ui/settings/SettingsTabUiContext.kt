package com.tzerone.tzphotoedit.ui

import android.content.Context
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

internal class SettingsTabUiContext(
    val context: Context,
    val callbacks: SettingsDialogController.HostCallbacks,
    val dp: (Int) -> Int,
    val isDark: () -> Boolean,
    val makeSectionLabel: (String) -> TextView,
    val makeSectionCard: () -> LinearLayout,
    val addSwitchRow: (LinearLayout, String, String, Boolean, Boolean, (Boolean) -> Unit) -> TzStretchSwitch,
    val makeActionButton: (String, Boolean, Int, () -> Unit) -> TextView,
    val wrapInScrollPage: ((LinearLayout) -> Unit) -> ScrollView,
    val getShowSwitchThumbLabels: () -> Boolean,
    val getShowAllCategories: () -> Boolean,
    val setShowAllCategories: (Boolean) -> Unit,
    val themeRefreshHooks: MutableList<(Boolean) -> Unit>,
    var syncingGridUi: Boolean = false
)
