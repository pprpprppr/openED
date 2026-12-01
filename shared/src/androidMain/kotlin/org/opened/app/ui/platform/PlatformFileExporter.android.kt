package org.opened.app.ui.platform

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.mocktest.formatExportSizeLabel
import org.opened.app.ui.mocktest.pruneStaleExportFiles
import org.opened.app.ui.mocktest.sanitizePlatformExportFileName
import org.opened.app.ui.theme.AppTheme
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
actual fun rememberPlatformFileExporter(
    onResult: (String) -> Unit
): (PlatformExportFileRequest) -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    val scope = rememberCoroutineScope()

    // Persist only file metadata/path so SAF activity recreation never drops exported bytes.
    var stagedFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var stagedFileName by rememberSaveable { mutableStateOf<String?>(null) }
    var stagedMimeType by rememberSaveable { mutableStateOf<String?>(null) }
    var stagedExtension by rememberSaveable { mutableStateOf<String?>(null) }
    var stagedByteSize by rememberSaveable { mutableLongStateOf(0L) }
    var showActionSheet by rememberSaveable { mutableStateOf(false) }

    fun handleSelectedUri(uri: Uri?) {
        val path = stagedFilePath ?: return
        val fileName = stagedFileName ?: "openED_export"
        if (uri == null) return

        val sourceFile = File(path)
        if (!sourceFile.exists()) {
            currentOnResult("Export expired — please generate it again.")
            return
        }

        scope.launch {
            val writeResult = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { input ->
                            input.copyTo(out)
                        }
                        out.flush()
                    } ?: error("Unable to open output stream for export.")
                }
            }
            writeResult.fold(
                onSuccess = {
                    showActionSheet = false
                    currentOnResult("Saved $fileName")
                },
                onFailure = { error ->
                    currentOnResult("Export failed: ${error.localizedMessage ?: "unable to write file"}")
                }
            )
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> handleSelectedUri(uri) }

    val htmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri -> handleSelectedUri(uri) }

    val genericLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri -> handleSelectedUri(uri) }

    if (showActionSheet && stagedFilePath != null && stagedFileName != null) {
        val activeFile = File(stagedFilePath!!)
        val fileName = stagedFileName!!
        val mimeType = stagedMimeType ?: "*/*"
        val ext = (stagedExtension ?: "").lowercase()
        AndroidExportActionsSheet(
            fileName = fileName,
            extension = ext,
            byteSize = stagedByteSize,
            onSaveToDevice = {
                when (ext) {
                    "pdf" -> pdfLauncher.launch(fileName)
                    "html", "htm" -> htmlLauncher.launch(fileName)
                    else -> genericLauncher.launch(fileName)
                }
            },
            onShare = {
                val shareResult = launchShareExportIntent(context, activeFile, fileName, mimeType)
                showActionSheet = false
                currentOnResult(shareResult)
            },
            onOpenFile = {
                val openResult = launchViewExportIntent(context, activeFile, fileName, mimeType, ext)
                showActionSheet = false
                if (openResult != null) currentOnResult(openResult)
            },
            onDismiss = { showActionSheet = false }
        )
    }

    return remember(context) {
        { request ->
            scope.launch {
                val stageResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
                        pruneStaleExportFiles(exportDir)
                        val safeName = sanitizePlatformExportFileName(request.suggestedFileName)
                        val target = File(exportDir, safeName)
                        target.writeBytes(request.bytes)
                        target
                    }
                }
                stageResult.fold(
                    onSuccess = { staged ->
                        stagedFilePath = staged.absolutePath
                        stagedFileName = staged.name
                        stagedMimeType = request.mimeType
                        stagedExtension = request.extension.lowercase()
                        stagedByteSize = request.bytes.size.toLong()
                        showActionSheet = true
                    },
                    onFailure = { error ->
                        currentOnResult("Export failed: ${error.localizedMessage ?: "unable to prepare file"}")
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AndroidExportActionsSheet(
    fileName: String,
    extension: String,
    byteSize: Long,
    onSaveToDevice: () -> Unit,
    onShare: () -> Unit,
    onOpenFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val isPdf = extension == "pdf"
    val isHtml = extension == "html" || extension == "htm"
    val formatIcon = when {
        isPdf -> Icons.Default.PictureAsPdf
        isHtml -> Icons.Default.OpenInBrowser
        else -> Icons.Default.Description
    }
    val formatColor = if (isPdf) colors.primary else colors.secondary
    val formatLabel = if (extension.isNotBlank()) extension.uppercase() else "FILE"
    val helperCopy = when {
        isPdf -> "Printable question paper with answer key and explanations."
        isHtml -> "Self-contained interactive offline exam. Share or open in a browser."
        else -> "Ready to save to device storage or share."
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = spacing.lg, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            AppCard(subtle = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    Icon(
                        imageVector = formatIcon,
                        contentDescription = null,
                        tint = formatColor,
                        modifier = Modifier.size(AppTheme.sizes.iconLg)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = helperCopy,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(spacing.xxs)
                    ) {
                        AppBadge(text = formatLabel, color = formatColor)
                        AppBadge(text = formatExportSizeLabel(byteSize), color = colors.textMuted)
                    }
                }
            }

            AppButton(
                text = "Save to Device",
                onClick = onSaveToDevice,
                variant = AppButtonVariant.PRIMARY,
                leadingIcon = Icons.Default.Download,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                AppButton(
                    text = "Share File",
                    onClick = onShare,
                    variant = AppButtonVariant.TONAL,
                    leadingIcon = Icons.Default.Share,
                    modifier = Modifier.weight(1f)
                )
                AppButton(
                    text = if (isHtml) "Open in Browser" else "Open File",
                    onClick = onOpenFile,
                    variant = AppButtonVariant.OUTLINED,
                    leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(spacing.xs))
        }
    }
}

private fun launchShareExportIntent(
    context: android.content.Context,
    stagedFile: File,
    fileName: String,
    mimeType: String
): String {
    if (!stagedFile.exists()) return "Export expired — please generate it again."
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", stagedFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share $fileName"))
        "Sharing $fileName"
    }.getOrElse { err ->
        "Share failed: ${err.localizedMessage ?: "unable to share file"}"
    }
}

private fun launchViewExportIntent(
    context: android.content.Context,
    stagedFile: File,
    fileName: String,
    mimeType: String,
    extension: String
): String? {
    if (!stagedFile.exists()) return "Export expired — please generate it again."
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", stagedFile)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(viewIntent, "Open $fileName"))
        null
    }.getOrElse {
        val label = if (extension.isNotBlank()) ".$extension" else "this"
        "No app could open $label directly — try Save to Device or Share."
    }
}
