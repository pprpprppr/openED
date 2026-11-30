package org.opened.app.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.opened.app.ui.theme.AppTheme

/**
 * Compact section heading. Automatically hides [count] when <= 0 so empty sections
 * don't display noisy "(0)" badges. Optionally includes a 48dp info icon that opens
 * longer explanatory text in a dialog.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    icon: ImageVector? = null,
    iconTint: Color = AppTheme.colors.primary,
    infoTitle: String = title,
    infoText: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    val colors = AppTheme.colors
    val sizes = AppTheme.sizes
    var showInfoDialog by remember { mutableStateOf(false) }

    val displayTitle = if (count != null && count > 0) {
        "${title.uppercase()} ($count)"
    } else {
        title.uppercase()
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(sizes.iconSm)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textMuted,
                letterSpacing = 0.7.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!infoText.isNullOrBlank()) {
                AppIconButton(
                    icon = Icons.Outlined.Info,
                    contentDescription = "About $title",
                    onClick = { showInfoDialog = true },
                    tint = colors.textMuted,
                    iconSize = sizes.iconSm
                )
            }
        }
        if (action != null) {
            action()
        }
    }

    if (showInfoDialog && !infoText.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text(infoTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
            text = { Text(infoText, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted) },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text("Got it")
                }
            }
        )
    }
}
