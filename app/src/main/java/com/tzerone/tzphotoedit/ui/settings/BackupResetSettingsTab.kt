package com.tzerone.tzphotoedit.ui

import android.widget.ScrollView
import android.widget.Toast
import com.tzerone.tzphotoedit.model.AppSettingsStore
import com.tzerone.tzphotoedit.model.AppStorageManager
import com.tzerone.tzphotoedit.model.SettingsBackupCodec
import com.tzerone.tzphotoedit.model.ToolsModifierStore

internal fun buildBackupResetSettingsTab(ui: SettingsTabUiContext, onSyncControlsFromState: () -> Unit): ScrollView {
    val context = ui.context
    val callbacks = ui.callbacks
    val dp = ui.dp
    val makeSectionLabel = ui.makeSectionLabel
    val makeSectionCard = ui.makeSectionCard
    val makeActionButton = ui.makeActionButton
    val wrapInScrollPage = ui.wrapInScrollPage
        // =========================================================================
        // TAB 5: BACKUP & RESET
        // =========================================================================
        val pageBackup = wrapInScrollPage { root ->
            root.addView(makeSectionLabel("SETTINGS BACKUP (JSON)"))
            val btnExport = makeActionButton("Export Settings JSON", false, 8) {
                val payload = SettingsBackupCodec.exportFromApp(context, callbacks.getProject().grid)
                Dialogs.showExportJsonConfirmDialog(
                    context = context,
                    title = "Export Settings JSON",
                    defaultFileNameBase = "tz_settings_backup",
                    folderType = AppStorageManager.JsonFolderType.SETTINGS_BACKUPS,
                    jsonContent = payload,
                    isNested = true
                )
            }
            val btnImport = makeActionButton("Import Settings JSON", false, 14) {
                Dialogs.showImportJsonSourceDialog(
                    context = context,
                    title = "Import Settings JSON",
                    folderType = AppStorageManager.JsonFolderType.SETTINGS_BACKUPS,
                    isNested = true
                ) { rawJson ->
                    val parsed = SettingsBackupCodec.parseAndValidateBackupJson(rawJson)
                    parsed.onSuccess { backup ->
                        ThemeManager.setThemeMode(context, backup.themeMode)
                        AppSettingsStore.replace(context, backup.appSettings)
                        ToolsModifierStore.importJson(context, ToolsModifierStore.encodeToJson(backup.toolsModifier))
                        callbacks.onUpdateGrid(backup.grid, true)
                        callbacks.onApplyTheme()
                        callbacks.onSettingsChanged(backup.appSettings)
                        callbacks.onToolsModifierChanged()
                        onSyncControlsFromState()
                        Toast.makeText(context, "Settings imported successfully", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            err.message ?: "Invalid settings backup file",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            root.addView(btnExport)
            root.addView(btnImport)

            root.addView(makeSectionLabel("RESET TO DEFAULTS"))
            val btnResetAll = makeActionButton("Reset All Settings", true, 0) {
                // Wired below with dialog theme refresh
            }
            btnResetAll.tag = "reset_all_settings"
            root.addView(btnResetAll)
        }

    return pageBackup
}
