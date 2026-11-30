package org.opened.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.api.services.drive.DriveScopes
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.designsystem.SettingsToggleRow
import org.opened.app.ui.designsystem.StatusBanner
import org.opened.app.ui.designsystem.StatusSeverity
import org.opened.app.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AndroidBackupAndExportSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var showRestoreDialog by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (_: Exception) {}
                viewModel.setLinkedBackupUri(uri.toString())
                viewModel.backupToLinkedUri(uri.toString())
            } catch (_: Exception) {}
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {}
            viewModel.setLinkedBackupUri(uri.toString())
            pendingRestoreUri = uri
            showRestoreDialog = true
        }
    }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val email = account?.email
            if (email != null) {
                viewModel.onGoogleAccountConnected(email)
            } else {
                viewModel.onGoogleSignInError(-1, "No Google account selected")
            }
        } catch (e: ApiException) {
            viewModel.onGoogleSignInError(e.statusCode, e.message)
        } catch (e: Exception) {
            val account = GoogleSignIn.getLastSignedInAccount(context)
            val email = account?.email
            if (email != null) {
                viewModel.onGoogleAccountConnected(email)
            } else {
                viewModel.onGoogleSignInError(-1, e.message)
            }
        }
    }

    val syncProviders = remember {
        listOf(
            SelectionChipOption("LOCAL", "Local Archive"),
            SelectionChipOption("GOOGLE_DRIVE", "Google Drive"),
            SelectionChipOption("WEBDAV", "WebDAV")
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)) {
        // Multi-Device Sync
        AppCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader(
                title = "Multi-Device Sync",
                icon = Icons.Default.Devices,
                infoText = "Your local Room SQLite database stays the source of truth with record-level conflict resolution, revision history, and deletion tombstones."
            )
            Text(
                text = "Local-first sync across devices",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(spacing.xs))

            SelectionChips(
                options = syncProviders,
                isSelected = { it == uiState.syncProviderId },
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
                onClick = {
                    if (uiState.hasLinkedBackupFile) {
                        viewModel.backupToLinkedUri(uiState.linkedBackupUri!!)
                    } else if (uiState.syncProviderId == "LOCAL" || (uiState.syncProviderId == "GOOGLE_DRIVE" && !uiState.isDriveAuthorized)) {
                        createBackupLauncher.launch("opened_backup_v1.zip")
                    } else {
                        viewModel.syncWithActiveProvider()
                    }
                },
                leadingIcon = Icons.Default.Sync,
                enabled = !uiState.isBusy,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Google Drive & Local Backup
        AppCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader(
                title = "Local & Cloud Backup",
                icon = Icons.Default.CloudQueue,
                infoText = "Exports courses, chapters, links, edits, and Q&A history as opened_backup_v1.zip. API keys are always excluded."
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
                        if (uiState.hasLinkedBackupFile) {
                            viewModel.backupToLinkedUri(uiState.linkedBackupUri!!)
                        } else if (uiState.isDriveAuthorized) {
                            viewModel.backupToGoogleDrive()
                        } else {
                            createBackupLauncher.launch("opened_backup_v1.zip")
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
                        if (uiState.isDriveAuthorized) {
                            pendingRestoreUri = null
                            showRestoreDialog = true
                        } else {
                            openBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        }
                    },
                    variant = AppButtonVariant.OUTLINED,
                    leadingIcon = Icons.Default.Restore,
                    enabled = !uiState.isBusy,
                    modifier = Modifier.weight(1f)
                )
            }

            if (uiState.hasLinkedBackupFile) {
                Spacer(modifier = Modifier.height(spacing.sm))
                StatusBanner(
                    message = "Linked backup file ready",
                    severity = StatusSeverity.SUCCESS,
                    icon = Icons.Default.CheckCircle,
                    actionLabel = "Change",
                    onAction = { createBackupLauncher.launch("opened_backup_v1.zip") }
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

            Spacer(modifier = Modifier.height(spacing.sm))
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Spacer(modifier = Modifier.height(spacing.sm))

            SectionHeader(
                title = "Background Auto-Sync",
                infoText = "Sign in with Google or link a Drive file to run automated daily backups via WorkManager while charging."
            )

            if (uiState.googleAccountEmail != null) {
                AppCard(
                    subtle = true,
                    contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Signed in as", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                            Text(
                                text = uiState.googleAccountEmail.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        AppButton(
                            text = "Disconnect",
                            onClick = viewModel::signOutGoogle,
                            variant = AppButtonVariant.GHOST,
                            compactHeight = true
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    AppButton(
                        text = "Link File",
                        onClick = { createBackupLauncher.launch("opened_backup_v1.zip") },
                        variant = AppButtonVariant.TONAL,
                        leadingIcon = Icons.Default.Link,
                        modifier = Modifier.weight(1f)
                    )
                    AppButton(
                        text = "Google",
                        onClick = {
                            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                                .requestEmail()
                                .requestScopes(Scope(DriveScopes.DRIVE_FILE), Scope(DriveScopes.DRIVE_APPDATA))
                                .build()
                            val client = GoogleSignIn.getClient(context, gso)
                            googleSignInLauncher.launch(client.signInIntent)
                        },
                        variant = AppButtonVariant.OUTLINED,
                        leadingIcon = Icons.Default.AccountCircle,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.xs))

            SettingsToggleRow(
                title = "Automated Daily Backup",
                subtitle = "Runs on Wi-Fi while charging",
                checked = uiState.autoBackupEnabled,
                onCheckedChange = viewModel::toggleAutoBackup
            )
        }

        // Export Knowledge Base
        AppCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader(
                title = "Export Knowledge Base",
                icon = Icons.Default.Archive,
                infoText = "Exports all courses as folders of Markdown files with YAML frontmatter and [[WikiLinks]] compatible with Obsidian."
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
                    viewModel.exportObsidianVault { file ->
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/zip"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Obsidian Vault"))
                    }
                },
                variant = AppButtonVariant.TONAL,
                leadingIcon = Icons.Default.Archive,
                enabled = !uiState.isBusy,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showRestoreDialog) {
        RestoreConflictDialog(
            onDismiss = {
                showRestoreDialog = false
                pendingRestoreUri = null
            },
            onConfirm = { selectedConflictResolution ->
                showRestoreDialog = false
                val fileUri = pendingRestoreUri
                if (fileUri != null) {
                    pendingRestoreUri = null
                    try {
                        context.contentResolver.openInputStream(fileUri)?.let { inputStream ->
                            viewModel.restoreFromStream(inputStream, selectedConflictResolution)
                        }
                    } catch (_: Exception) {}
                } else {
                    viewModel.restoreFromGoogleDrive(selectedConflictResolution)
                }
            }
        )
    }
}
