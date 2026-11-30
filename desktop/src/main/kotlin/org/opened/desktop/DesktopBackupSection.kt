package org.opened.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.formdev.flatlaf.util.SystemFileChooser
import org.opened.app.ui.settings.RestoreConflictDialog
import org.opened.app.ui.settings.SettingsUiState
import org.opened.app.ui.settings.SettingsViewModel
import org.opened.desktop.ui.components.DesktopCard
import org.opened.desktop.ui.theme.LocalDesktopTokens
import java.awt.Desktop
import java.awt.Window
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.swing.SwingUtilities

@Composable
fun DesktopBackupAndExportSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val tokens = LocalDesktopTokens.current
    val parentWindow = LocalDesktopWindow.current
    var pendingRestoreFile by remember { mutableStateOf<File?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // Multi-Device Sync Architecture Card
        DesktopCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = 22.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Devices,
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Multi-Device Sync Architecture",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
            }

            Text(
                text = "Local SQLite database stays on this PC and syncs seamlessly with Android backups ('opened_backup_v1.zip') or WebDAV/Nextcloud.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )

            Text(
                text = "Active Sync Provider",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = uiState.syncProviderId != "WEBDAV",
                    onClick = { viewModel.setSyncProviderId("LOCAL") },
                    label = { Text("Local Archive", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                )
                FilterChip(
                    selected = uiState.syncProviderId == "WEBDAV",
                    onClick = { viewModel.setSyncProviderId("WEBDAV") },
                    label = { Text("WebDAV", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                )
            }

            if (uiState.syncProviderId == "WEBDAV") {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = uiState.webDavServerUrl,
                    onValueChange = { viewModel.setWebDavConfig(it, uiState.webDavUsername) },
                    label = { Text("WebDAV / Nextcloud Server URL") },
                    placeholder = { Text("https://nextcloud.example.com/remote.php/webdav") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = uiState.webDavUsername,
                    onValueChange = { viewModel.setWebDavConfig(uiState.webDavServerUrl, it) },
                    label = { Text("WebDAV Username (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { viewModel.syncWithActiveProvider() },
                modifier = Modifier.fillMaxWidth(),
                enabled = !uiState.isBusy,
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Synchronize Now")
            }
        }

        // Local File Backup & Restore Card
        DesktopCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = 22.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.CloudSync,
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "PC Local Backup & Restore",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
            }

            Text(
                text = "Export or restore your full knowledge base as 'opened_backup_v1.zip' (100% cross-compatible between Windows, Linux, and Android). API keys are never included.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        pickSaveFile(
                            parentWindow = parentWindow,
                            dialogTitle = "Save openED Backup",
                            initialDirectory = DesktopPaths.backupsDir,
                            defaultFileName = "opened_backup_v1.zip",
                            filterDescription = "ZIP Archives (*.zip)",
                            extension = "zip"
                        ) { file ->
                            viewModel.setLinkedBackupUri(file.absolutePath)
                            viewModel.backupToFile(file)
                        }
                    },
                    enabled = !uiState.isBusy,
                    modifier = Modifier.weight(1f).height(46.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (uiState.isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Save Backup (.zip)", maxLines = 1, softWrap = false)
                    }
                }

                OutlinedButton(
                    onClick = {
                        pickOpenFile(
                            parentWindow = parentWindow,
                            dialogTitle = "Select openED Backup (.zip)",
                            initialDirectory = DesktopPaths.backupsDir,
                            filterDescription = "ZIP Archives (*.zip)",
                            extension = "zip"
                        ) { file ->
                            pendingRestoreFile = file
                        }
                    },
                    enabled = !uiState.isBusy,
                    modifier = Modifier.weight(1f).height(46.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    border = BorderStroke(1.dp, tokens.border),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Restore (.zip)", maxLines = 1, softWrap = false)
                }
            }

            if (uiState.lastBackupTimestamp > 0L) {
                Spacer(modifier = Modifier.height(10.dp))
                val sdf = remember { SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.getDefault()) }
                Text(
                    text = "Last Backup: ${sdf.format(Date(uiState.lastBackupTimestamp))}",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.accent,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Local Data Folder: ${viewModel.getAppDataDirectoryPath()}",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textMuted
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { openDirectoryInSystemExplorer(DesktopPaths.dataDir) },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, tokens.border),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open Data Folder")
            }
        }

        // Export Knowledge Base Card
        DesktopCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = 22.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.CloudSync,
                    contentDescription = null,
                    tint = tokens.accent
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Export Knowledge Base",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
            }
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Export as Obsidian Markdown Vault (.zip)",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary
            )
            Text(
                text = "Exports all courses as folders of .md files with YAML frontmatter and [[WikiLinks]].",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted
            )
            Spacer(modifier = Modifier.height(10.dp))
            FilledTonalButton(
                onClick = {
                    viewModel.exportObsidianVault { generatedFile ->
                        pickSaveFile(
                            parentWindow = parentWindow,
                            dialogTitle = "Save Obsidian Vault",
                            initialDirectory = DesktopPaths.exportsDir,
                            defaultFileName = "openED_obsidian_vault.zip",
                            filterDescription = "ZIP Archives (*.zip)",
                            extension = "zip"
                        ) { dest ->
                            generatedFile.copyTo(dest, overwrite = true)
                        }
                    }
                },
                enabled = !uiState.isBusy,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.CloudSync, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Export Obsidian Vault")
            }
        }
    }

    pendingRestoreFile?.let { file ->
        RestoreConflictDialog(
            onDismiss = { pendingRestoreFile = null },
            onConfirm = { resolution ->
                pendingRestoreFile = null
                viewModel.restoreFromFile(file, resolution)
            }
        )
    }
}

private fun openDirectoryInSystemExplorer(directory: File) {
    directory.mkdirs()
    val opened = runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().open(directory)
            true
        } else {
            false
        }
    }.getOrDefault(false)
    if (!opened && !DesktopPaths.isWindows) {
        runCatching { ProcessBuilder("xdg-open", directory.absolutePath).start() }
    }
}

internal fun createSystemFileChooser(
    dialogTitle: String,
    initialDirectory: File,
    filterDescription: String,
    extension: String,
    defaultFileName: String? = null
): SystemFileChooser {
    initialDirectory.mkdirs()
    return SystemFileChooser(initialDirectory).apply {
        this.dialogTitle = dialogTitle
        if (!defaultFileName.isNullOrBlank()) {
            selectedFile = File(initialDirectory, defaultFileName)
            putPlatformProperty(SystemFileChooser.WINDOWS_DEFAULT_EXTENSION, extension)
        }
        val filter = SystemFileChooser.FileNameExtensionFilter(filterDescription, extension)
        addChoosableFileFilter(filter)
        fileFilter = filter
    }
}

internal fun ensureFileExtension(
    target: File,
    fallbackDirectory: File,
    extension: String
): File {
    return if (target.name.endsWith(".$extension", ignoreCase = true)) {
        target
    } else {
        File(target.parentFile ?: fallbackDirectory, "${target.name}.$extension")
    }
}

private fun pickSaveFile(
    parentWindow: Window?,
    dialogTitle: String,
    initialDirectory: File,
    defaultFileName: String,
    filterDescription: String,
    extension: String,
    onSelected: (File) -> Unit
) {
    SwingUtilities.invokeLater {
        val chooser = createSystemFileChooser(
            dialogTitle = dialogTitle,
            initialDirectory = initialDirectory,
            filterDescription = filterDescription,
            extension = extension,
            defaultFileName = defaultFileName
        )
        if (chooser.showSaveDialog(parentWindow) == SystemFileChooser.APPROVE_OPTION) {
            val target = chooser.selectedFile ?: return@invokeLater
            onSelected(ensureFileExtension(target, initialDirectory, extension))
        }
    }
}

internal fun saveExportedFileWithSystemFileChooser(
    parentWindow: Window?,
    request: org.opened.app.ui.platform.PlatformExportFileRequest,
    onCompleted: (String) -> Unit
) {
    pickSaveFile(
        parentWindow = parentWindow,
        dialogTitle = "Save ${request.suggestedFileName}",
        initialDirectory = DesktopPaths.exportsDir,
        defaultFileName = request.suggestedFileName,
        filterDescription = request.filterDescription,
        extension = request.extension
    ) { dest ->
        runCatching {
            dest.parentFile?.mkdirs()
            dest.writeBytes(request.bytes)
            if (request.openAfterSave) {
                val opened = runCatching {
                    if (Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().open(dest)
                        true
                    } else {
                        false
                    }
                }.getOrDefault(false)
                if (!opened && !DesktopPaths.isWindows) {
                    runCatching { ProcessBuilder("xdg-open", dest.absolutePath).start() }
                }
            }
        }.fold(
            onSuccess = { onCompleted("Saved ${dest.name}") },
            onFailure = { error ->
                onCompleted("Export failed: ${error.localizedMessage ?: "I/O error"}")
            }
        )
    }
}

private fun pickOpenFile(
    parentWindow: Window?,
    dialogTitle: String,
    initialDirectory: File,
    filterDescription: String,
    extension: String,
    onSelected: (File) -> Unit
) {
    SwingUtilities.invokeLater {
        val chooser = createSystemFileChooser(
            dialogTitle = dialogTitle,
            initialDirectory = initialDirectory,
            filterDescription = filterDescription,
            extension = extension
        )
        if (chooser.showOpenDialog(parentWindow) == SystemFileChooser.APPROVE_OPTION) {
            chooser.selectedFile?.let(onSelected)
        }
    }
}
