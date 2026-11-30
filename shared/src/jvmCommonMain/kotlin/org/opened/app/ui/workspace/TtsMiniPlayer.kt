package org.opened.app.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import org.opened.app.core.tts.TtsPlaybackState
import org.opened.app.core.tts.TtsState
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.theme.AppTheme

@Composable
fun TtsMiniPlayer(
    ttsState: TtsState,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    AppCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = colors.surface,
        borderColor = colors.borderStrong,
        shape = MaterialTheme.shapes.large,
        contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xs)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Audio Reader",
                    tint = colors.primary,
                    modifier = Modifier.size(AppTheme.sizes.iconMd)
                )

                Spacer(Modifier.width(spacing.xs))

                when (ttsState.playbackState) {
                    TtsPlaybackState.PLAYING -> {
                        AppIconButton(
                            icon = Icons.Default.Pause,
                            contentDescription = "Pause audio",
                            onClick = onPause
                        )
                    }
                    TtsPlaybackState.PAUSED -> {
                        AppIconButton(
                            icon = Icons.Default.PlayArrow,
                            contentDescription = "Resume audio",
                            onClick = onResume
                        )
                    }
                    else -> {
                        AppIconButton(
                            icon = Icons.Default.PlayArrow,
                            contentDescription = "Play audio",
                            onClick = onPlay
                        )
                    }
                }

                AppIconButton(
                    icon = Icons.Default.Stop,
                    contentDescription = "Stop audio",
                    onClick = onStop
                )

                Spacer(Modifier.width(spacing.xs))

                if (ttsState.totalChunks > 0) {
                    val current = (ttsState.currentChunkIndex + 1).coerceAtMost(ttsState.totalChunks)
                    Text(
                        text = "Paragraph $current of ${ttsState.totalChunks}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.textMuted
                    )
                } else {
                    Text(
                        text = "Audio Reader",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.textMuted
                    )
                }

                Spacer(Modifier.weight(1f))

                AppIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = "Dismiss audio player",
                    onClick = onDismiss
                )
            }

            SelectionChips(
                options = listOf(1.0f, 1.25f, 1.5f, 2.0f).map { SelectionChipOption(it, "${it}x") },
                isSelected = { ttsState.speedRate == it },
                onSelect = onSetSpeed,
                scrollable = true
            )
        }
    }
}
