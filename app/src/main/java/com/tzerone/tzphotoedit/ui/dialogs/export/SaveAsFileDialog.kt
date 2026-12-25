package com.tzerone.tzphotoedit.ui.dialogs

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import com.tzerone.tzphotoedit.R
import com.tzerone.tzphotoedit.engine.RenderCacheManager
import com.tzerone.tzphotoedit.engine.SvgVectorCodec
import com.tzerone.tzphotoedit.engine.adobe.PsdCodec
import com.tzerone.tzphotoedit.model.AppSettingsStore
import com.tzerone.tzphotoedit.model.AppStorageManager
import com.tzerone.tzphotoedit.model.ArtboardState
import com.tzerone.tzphotoedit.model.ProjectState
import com.tzerone.tzphotoedit.ui.CompactDropdown
import com.tzerone.tzphotoedit.ui.ThemeManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun ExportAndSizeDialogs.showSaveAsFileDialogImpl(
    context: Context,
    project: ProjectState
) {
    if (!isUiAlive(context)) return
    val dark = ThemeManager.isDark(context)
    val artboards = project.effectiveArtboards()
    var selectedAbIndex = artboards.indexOfFirst { it.id == project.activeArtboard().id }.coerceAtLeast(0)

    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(
            DialogUiHelpers.dp(context, 4),
            DialogUiHelpers.dp(context, 6),
            DialogUiHelpers.dp(context, 4),
            DialogUiHelpers.dp(context, 6)
        )
    }


    val tvHint = TextView(context).apply {
        text = "Export your design at original artboard dimensions in a layered or vector file format."
        textSize = 12.5f
        setTextColor(ThemeManager.textSecondary(dark))
        setPadding(0, 0, 0, DialogUiHelpers.dp(context, 10))
    }
    root.addView(tvHint)

    val tvFmtLabel = TextView(context).apply {
        text = "File Format"
        textSize = 13f
        setTypeface(null, Typeface.BOLD)
        setTextColor(ThemeManager.textPrimary(dark))
        setPadding(0, 0, 0, DialogUiHelpers.dp(context, 6))
    }
    root.addView(tvFmtLabel)

    val formatItems = listOf(
        CompactDropdown.Item("svg", "SVG (Vector)", "SVG (.svg)"),
        CompactDropdown.Item("psd", "PSD (Photoshop)", "PSD (.psd)")
    )
    val initFmtCode = AppSettingsStore.get(context).saveFileDefaultFormat
        .lowercase(Locale.US)
        .let { if (it == "svg") "svg" else "psd" }
    val formatDropdown = CompactDropdown.create(context, formatItems, initFmtCode) {}
    root.addView(
        formatDropdown.trigger,
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = DialogUiHelpers.dp(context, 10)
        }
    )

    if (artboards.size > 1) {
        val tvAbLabel = TextView(context).apply {
            text = "Artboard"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ThemeManager.textPrimary(dark))
            setPadding(0, DialogUiHelpers.dp(context, 2), 0, DialogUiHelpers.dp(context, 6))
        }
        root.addView(tvAbLabel)
        val abItems = artboards.mapIndexed { idx, ab ->
            CompactDropdown.Item(
                id = idx.toString(),
                label = "${ab.name} (${ab.width}×${ab.height})",
                displayLabel = ab.name
            )
        }
        val abDropdown = CompactDropdown.create(context, abItems, selectedAbIndex.toString()) { item ->
            selectedAbIndex = item.id.toIntOrNull()?.coerceIn(0, artboards.lastIndex) ?: 0
        }
        root.addView(
            abDropdown.trigger,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = DialogUiHelpers.dp(context, 4)
            }
        )
    }

    fun safeFilePart(raw: String, fallback: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").trim('_')
        return cleaned.ifBlank { fallback }.take(36)
    }

    fun encodeFileBytes(fmt: String, ab: ArtboardState, appCtx: Context): ByteArray {
        val w = ab.width.coerceAtLeast(64)
        val h = ab.height.coerceAtLeast(64)
        return when (fmt) {
            "svg" -> SvgVectorCodec.generateSvgForArtboard(project, ab, w, h).toByteArray(Charsets.UTF_8)
            else -> PsdCodec.encodeProjectToPsdBytes(appCtx, project, ab, w, h)
        }
    }

    fun mimeFor(fmt: String): String = when (fmt) {
        "svg" -> "image/svg+xml"
        else -> "image/vnd.adobe.photoshop"
    }

    lateinit var scaffold: ThemeManager.UnifiedPopupScaffold
    fun openSaveFileDefaultsPopup() {
        val cur = AppSettingsStore.get(context)
        val d = ThemeManager.isDark(context)
        val defItems = listOf(
            CompactDropdown.Item("PSD", "PSD (Photoshop)", "PSD (.psd)"),
            CompactDropdown.Item("SVG", "SVG (Vector)", "SVG (.svg)")
        )
        val curDef = cur.saveFileDefaultFormat.uppercase(Locale.US).let { if (it == "SVG") "SVG" else "PSD" }
        val defDrop = CompactDropdown.create(context, defItems, curDef) {}
        val defBody = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                DialogUiHelpers.dp(context, 2),
                DialogUiHelpers.dp(context, 4),
                DialogUiHelpers.dp(context, 2),
                DialogUiHelpers.dp(context, 4)
            )
            addView(TextView(context).apply {
                text = "Default File Format"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ThemeManager.textSecondary(d))
                setPadding(0, 0, 0, DialogUiHelpers.dp(context, 4))
            })
            addView(defDrop.trigger)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(
                    DialogUiHelpers.dp(context, 12),
                    DialogUiHelpers.dp(context, 10),
                    DialogUiHelpers.dp(context, 12),
                    DialogUiHelpers.dp(context, 10)
                )
                background = GradientDrawable().apply {
                    setColor(ThemeManager.panelSecondaryBg(d))
                    cornerRadius = DialogUiHelpers.dp(context, 10).toFloat()
                    setStroke(DialogUiHelpers.dp(context, 1), ThemeManager.borderColor(d))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = DialogUiHelpers.dp(context, 14) }
                addView(TextView(context).apply {
                    text = "This default pre-selects your preferred format every time you open Save as File."
                    textSize = 11.5f
                    setLineSpacing(0f, 1.25f)
                    setTextColor(ThemeManager.textSecondary(d))
                })
            })
        }
        val parentH = scaffold.rootCard.height.takeIf { it > 0 } ?: ThemeManager.standardPopupDialogHeight(context)
        val defScaffold = ThemeManager.buildUnifiedPopupScaffold(
            context = context,
            title = "File Save Defaults",
            subtitle = "Applied automatically when opening Save as File",
            fixedHeight = parentH,
            scrollableBody = true,
            isNested = true,
            footerActions = listOf(
                ThemeManager.PopupFooterAction("CANCEL", ThemeManager.textSecondary(d)) { cd -> cd.dismiss() },
                ThemeManager.PopupFooterAction("SAVE", ThemeManager.accentPrimary(d)) { cd ->
                    val nextFmt = defDrop.selectedId.uppercase(Locale.US).let { if (it == "SVG") "SVG" else "PSD" }
                    AppSettingsStore.update(context) { it.copy(saveFileDefaultFormat = nextFmt) }
                    formatDropdown.selectById(nextFmt.lowercase(Locale.US), notify = true)
                    Toast.makeText(context, "File save defaults saved", Toast.LENGTH_SHORT).show()
                    cd.dismiss()
                }
            )
        ) { body, _ ->
            body.addView(defBody)
        }
        defScaffold.dialog.show()
    }

    val btnSaveFileSettings = ImageButton(context).apply {
        val sz = DialogUiHelpers.dp(context, 32)
        layoutParams = LinearLayout.LayoutParams(sz, sz)
        background = ThemeManager.circleButtonDrawable(context, dark)
        setImageResource(R.drawable.ic_settings)
        setColorFilter(ThemeManager.textPrimary(dark))
        val pad = DialogUiHelpers.dp(context, 6)
        setPadding(pad, pad, pad, pad)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        contentDescription = "File Save Defaults"
        ThemeManager.styleOutlineCircleView(this)
        setOnClickListener { openSaveFileDefaultsPopup() }
    }

    scaffold = ThemeManager.buildUnifiedPopupScaffold(
        context = context,
        title = "Save as File",
        trailingHeaderView = btnSaveFileSettings,
        scrollableBody = true,
        footerActions = listOf(
            ThemeManager.PopupFooterAction("SHARE", ThemeManager.accentBlue(dark), alignLeft = true) { d ->
                val fmt = formatDropdown.selectedId
                val ab = artboards.getOrElse(selectedAbIndex) { project.activeArtboard() }
                if (fmt == "svg") {
                    val elig = SvgVectorCodec.checkSvgExportEligibility(project, listOf(ab))
                    if (!elig.eligible) {
                        SvgInputDialogs.showSvgExportWarningDialog(context, elig.reasonTitle, elig.reasonMessage, isNested = true) {
                            formatDropdown.selectById("psd", notify = true)
                        }
                        return@PopupFooterAction
                    }
                }
                d.dismiss()
                val appCtx = context.applicationContext
                Toast.makeText(context, "Preparing .${fmt.uppercase(Locale.US)} file…", Toast.LENGTH_SHORT).show()
                RenderCacheManager.renderExecutor.execute {
                    try {
                        val intentRes = runCatching {
                            val dir = File(appCtx.cacheDir, "exports").apply { mkdirs() }
                            val base = safeFilePart(project.name.ifBlank { ab.name }, "Design")
                            val f = File(dir, "${base}_${System.currentTimeMillis()}.$fmt")
                            f.writeBytes(encodeFileBytes(fmt, ab, appCtx))
                            val uri = FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.fileprovider", f)
                            Intent(Intent.ACTION_SEND).apply {
                                type = mimeFor(fmt)
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        }
                        Handler(Looper.getMainLooper()).post {
                            if (!isUiAlive(context)) return@post
                            intentRes.onSuccess { share ->
                                context.startActivity(Intent.createChooser(share, "Share .${fmt.uppercase(Locale.US)}"))
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Share failed", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } catch (_: OutOfMemoryError) {
                        com.tzerone.tzphotoedit.engine.PixelLabRenderer.trimMemoryCritical()
                    } catch (_: Throwable) {}
                }
            },
            ThemeManager.PopupFooterAction("SAVE", ThemeManager.accentBlue(dark)) { d ->
                val fmt = formatDropdown.selectedId
                val ab = artboards.getOrElse(selectedAbIndex) { project.activeArtboard() }
                if (fmt == "svg") {
                    val elig = SvgVectorCodec.checkSvgExportEligibility(project, listOf(ab))
                    if (!elig.eligible) {
                        SvgInputDialogs.showSvgExportWarningDialog(context, elig.reasonTitle, elig.reasonMessage, isNested = true) {
                            formatDropdown.selectById("psd", notify = true)
                        }
                        return@PopupFooterAction
                    }
                }
                d.dismiss()
                val appCtx = context.applicationContext
                Toast.makeText(context, "Saving .${fmt.uppercase(Locale.US)} file…", Toast.LENGTH_SHORT).show()
                RenderCacheManager.renderExecutor.execute {
                    try {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                        val base = "TZ_${stamp}_${safeFilePart(project.name.ifBlank { ab.name }, "Design")}"
                        val res = runCatching {
                            if (fmt == "svg") {
                                val svgText = SvgVectorCodec.generateSvgForArtboard(project, ab, ab.width.coerceAtLeast(64), ab.height.coerceAtLeast(64))
                                AppStorageManager.saveExportedSvg(appCtx, svgText, base)
                            } else {
                                val bytes = encodeFileBytes(fmt, ab, appCtx)
                                AppStorageManager.saveExportedDocument(appCtx, bytes, fmt, mimeFor(fmt), base)
                            }
                        }
                        Handler(Looper.getMainLooper()).post {
                            if (!isUiAlive(context)) return@post
                            res.onSuccess { (ok, msg) ->
                                Toast.makeText(context, msg, if (ok) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Save failed", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } catch (_: OutOfMemoryError) {
                        com.tzerone.tzphotoedit.engine.PixelLabRenderer.trimMemoryCritical()
                    } catch (_: Throwable) {}
                }
            }
        )
    ) { body, _ ->
        body.addView(root)
    }
    scaffold.dialog.show()
}
