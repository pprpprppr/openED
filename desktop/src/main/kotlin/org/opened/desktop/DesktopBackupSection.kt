package org.opened.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.formdev.flatlaf.util.SystemFileChooser
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.settings.RestoreConflictDialog
import org.opened.app.ui.settings.SettingsUiState
import org.opened.app.ui.settings.SettingsViewModel
import org.opened.app.ui.theme.AppTheme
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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val parentWindow = LocalDesktopWindow.current
    var pendingRestoreFile by remember { mutableStateOf<File?>(null) }

    val syncProviders = remember {
        listOf(
            SelectionChipOption("LOCAL", "Local Archive"),
            SelectionChipOption("WEBDAV", "WebDAV")
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)) {
        // Multi-Device Sync
        AppCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader(
                title = "Multi-Device Sync",
                icon = Icons.Default.Devices,
                infoText = "Local SQLite remains the source of truth and syncs with Android backups (opened_backup_v1.zip) or WebDAV/Nextcloud."
            )
            Text(
                text = "Local-first sync across PC and mobile",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(spacing.xs))

            SelectionChips(
                options = syncProviders,
                isSelected = { id -> if (id == "LOCAL") uiState.syncProviderId != "WEBDAV" else uiState.syncProviderId == "WEBDAV" },
                onSelect = viewModel::setSyncProviderId
            )

            if (uiState.syncProviderId == "WEBDAV") {
                Spacer(modifier = Modifier.height(spacing.sm))
                AppTextField(
                    value = uiState.webDavServerUrl,
                    onValueChange = { viewModel.setWebDavConfig(it, uiState.webDavUsername) },
                    label = "WebDAV / Nextcloud URL",
                    placeholder = "https://nextcloud.example.com/remote.php/webdav",
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(spacing.xs))
                AppTextField(
                    value = uiState.webDavUsername,
                    onValueChange = { viewModel.setWebDavConfig(uiState.webDavServerUrl, it) },
                    label = "Username (Optional)",
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(spacing.sm))

            AppButton(
                text = "Sync Now",
                onClick = { viewModel.syncWithActiveProvider() },
                leadingIcon = Icons.Default.Sync,
                enabled = !uiState.isBusy,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Local Backup & Restore
        AppCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader(
                title = "Local Backup & Restore",
                icon = Icons.Default.CloudQueue,
                infoText = "Exports or restores opened_backup_v1.zip (compatible across Windows, Linux, and Android). API keys are never included."
            )
            Text(
                text = "Archive or restore library (keys excluded)",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(spacing.sm))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                AppButton(
                    text = "Backup",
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
                    variant = AppButtonVariant.PRIMARY,
                    leadingIcon = Icons.Default.CloudUpload,
                    enabled = !uiState.isBusy,
                    loading = uiState.isBusy,
                    modifier = Modifier.weight(1f)
                )

                AppButton(
                    text = "Restore",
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
                    variant = AppButtonVariant.OUTLINED,
                    leadingIcon = Icons.Default.Restore,
                    enabled = !uiState.isBusy,
                    modifier = Modifier.weight(1f)
                )
            }

            if (uiState.lastBackupTimestamp > 0L) {
                Spacer(modifier = Modifier.height(spacing.xs))
                val sdf = remember { SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.getDefault()) }
                Text(
                    text = "Last backup: ${sdf.format(Date(uiState.lastBackupTimestamp))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(spacing.xs))
            Text(
                text = "Data folder: ${viewModel.getAppDataDirectoryPath()}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            AppButton(
                text = "Open Folder",
                onClick = { openDirectoryInSystemExplorer(DesktopPaths.dataDir) },
                variant = AppButtonVariant.OUTLINED,
                leadingIcon = Icons.Default.FolderOpen,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Export Knowledge Base
        AppCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader(
                title = "Export Knowledge Base",
                icon = Icons.Default.Archive,
                infoText = "Exports all courses as folders of .md files with YAML frontmatter and [[WikiLinks]] compatible with Obsidian."
            )
            Text(
                text = "Obsidian Markdown Vault (.zip)",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            AppButton(
                text = "Export Vault",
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
                variant = AppButtonVariant.TONAL,
                leadingIcon = Icons.Default.Archive,
                enabled = !uiState.isBusy,
                modifier = Modifier.fillMaxWidth()
            )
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
