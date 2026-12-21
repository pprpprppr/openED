package org.opened.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import org.opened.app.core.AppBuildInfo
import org.opened.app.core.update.ReleaseUpdateChecker
import org.opened.app.core.update.UpdateCheckResult
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.StatusBanner
import org.opened.app.ui.designsystem.StatusSeverity
import org.opened.app.ui.theme.AppTheme

@Composable
fun CheckForUpdatesCard(modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    var isChecking by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var checkError by remember { mutableStateOf<String?>(null) }

    AppCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Updates",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Current version: v${AppBuildInfo.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.textMuted
                    )
                }
                AppButton(
                    text = if (isChecking) "Checking..." else "Check for Updates",
                    onClick = {
                        isChecking = true
                        checkError = null
                        scope.launch {
                            ReleaseUpdateChecker.checkLatestRelease().fold(
                                onSuccess = { result ->
                                    checkResult = result
                                    isChecking = false
                                },
                                onFailure = { err ->
                                    checkError = err.localizedMessage ?: "Failed to check GitHub Releases."
                                    isChecking = false
                                }
                            )
                        }
                    },
                    loading = isChecking,
                    leadingIcon = Icons.Default.SystemUpdate,
                    variant = AppButtonVariant.OUTLINED,
                    compactHeight = true
                )
            }

            checkError?.let { err ->
                StatusBanner(
                    message = err,
                    severity = StatusSeverity.WARNING
                )
            }

            checkResult?.let { result ->
                if (result.hasUpdate) {
                    StatusBanner(
                        title = "Update Available: v${result.latestVersion}",
                        message = result.assetName?.let { "Ready to download: $it" } ?: "A newer release is available on GitHub.",
                        severity = StatusSeverity.INFO
                    )
                    AppButton(
                        text = "Download v${result.latestVersion}",
                        onClick = { runCatching { uriHandler.openUri(result.downloadUrl) } },
                        leadingIcon = Icons.Default.Download,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    AppBadge(
                        text = "Up to date (v${result.latestVersion})",
                        color = colors.success,
                        containerColor = colors.successSoft
                    )
                }
            }
        }
    }
}
