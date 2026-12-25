package com.tzerone.tzphotoedit

import com.tzerone.tzphotoedit.model.AppStorageManager
import com.tzerone.tzphotoedit.model.ProjectState
import com.tzerone.tzphotoedit.ui.dialogs.StartupRecoveryDialog
import java.io.File

internal data class RecoverableAutoSave(
        val file: File,
        val project: ProjectState,
        val modifiedAtMs: Long
    )

internal fun MainActivity.loadRecoverableAutoSaveCandidate(): RecoverableAutoSave? {

    return runCatching {
        val f = AppStorageManager.getLatestAutosaveFile(this)
        if (f.exists() && f.isFile && f.length() > 0L) {
            val restored = AppStorageManager.readProjectStateFromFile(
                this,
                f,
                extractAssetsToLocalDir = true
            ) ?: return@runCatching null
            RecoverableAutoSave(
                file = f,
                project = restored,
                modifiedAtMs = f.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
            )
        } else {
            null
        }
    }.getOrNull()
}

internal fun MainActivity.showStartupRecoveryDialogImpl(candidate: RecoverableAutoSave) {
    StartupRecoveryDialog.show(
        context = this,
        project = candidate.project,
        modifiedAtMs = candidate.modifiedAtMs,
        onRecover = {
            recoveryPromptPending = false
            history.clear()
            applyLoadedProject(
                nextProject = candidate.project,
                selectedId = candidate.project.layers.lastOrNull()?.id,
                pushHistory = false
            )
            saveAutoSave(immediate = false)
            if (!isDestroyed && !isFinishing) {
                promptStoragePermissionIfNeeded()
            }
        },
        onDiscard = {
            recoveryPromptPending = false
            AppStorageManager.clearLatestAutosave(this)
            syncUi()
            if (!isDestroyed && !isFinishing) {
                promptStoragePermissionIfNeeded()
            }
        }
    )
}
