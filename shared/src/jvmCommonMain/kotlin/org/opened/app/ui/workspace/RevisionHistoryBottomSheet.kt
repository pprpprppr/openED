package org.opened.app.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.opened.app.core.database.entity.ChapterRevisionEntity
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.EmptyState
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.OpenEDMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RevisionHistoryBottomSheet(
    revisions: List<ChapterRevisionEntity>,
    onRestoreRevision: (ChapterRevisionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var revisionToRestore by remember { mutableStateOf<ChapterRevisionEntity?>(null) }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = spacing.screenHorizontal)
                .padding(bottom = spacing.xl)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(AppTheme.sizes.iconMd)
                    )
                    Text(
                        text = "Revision History",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    if (revisions.isNotEmpty()) {
                        AppBadge(
                            text = revisions.size.toString(),
                            color = colors.primary
                        )
                    }
                }
                AppIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = "Close",
                    onClick = onDismiss
                )
            }

            Spacer(Modifier.height(spacing.xs))
            Text(
                text = "Inline mutations save a snapshot automatically so you can inspect or restore past versions.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )

            Spacer(Modifier.height(spacing.sm))
            HorizontalDivider(color = colors.border)
            Spacer(Modifier.height(spacing.sm))

            if (revisions.isEmpty()) {
                EmptyState(
                    icon = Icons.Default.History,
                    title = "No revisions yet",
                    description = "Snapshots appear here whenever you refine this chapter."
                )
            } else {
                val sortedRevisions = remember(revisions) {
                    revisions.sortedByDescending { it.timestamp }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 500.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    items(sortedRevisions, key = { it.id }) { rev ->
                        RevisionCard(
                            revision = rev,
                            onRestoreClick = { revisionToRestore = rev }
                        )
                    }
                }
            }
        }
    }

    revisionToRestore?.let { targetRev ->
        val sdf = remember { SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { revisionToRestore = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Restore,
                    contentDescription = null,
                    tint = colors.primary
                )
            },
            title = { Text("Restore Revision?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        text = "Rollback to version from ${sdf.format(Date(targetRev.timestamp))}?",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Reason: \"${targetRev.changeReason}\"",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary
                    )
                    Text(
                        text = "Your current chapter is saved as a snapshot before restoring.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            },
            confirmButton = {
                AppButton(
                    text = "Restore",
                    onClick = {
                        val rev = revisionToRestore
                        revisionToRestore = null
                        if (rev != null) {
                            onRestoreRevision(rev)
                        }
                    },
                    variant = AppButtonVariant.PRIMARY,
                    compactHeight = true
                )
            },
            dismissButton = {
                AppButton(
                    text = "Cancel",
                    onClick = { revisionToRestore = null },
                    variant = AppButtonVariant.GHOST,
                    compactHeight = true
                )
            }
        )
    }
}

@Composable
private fun RevisionCard(
    revision: ChapterRevisionEntity,
    onRestoreClick: () -> Unit
) {
    val sdf = remember { SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()) }
    var expanded by remember { mutableStateOf(false) }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    AppCard(
        subtle = true,
        contentPadding = PaddingValues(spacing.md),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sdf.format(Date(revision.timestamp)),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                Spacer(Modifier.height(spacing.xxs))
                AppBadge(
                    text = revision.changeReason,
                    color = colors.primary
                )
            }

            AppButton(
                text = "Restore",
                onClick = onRestoreClick,
                leadingIcon = Icons.Default.Restore,
                variant = AppButtonVariant.TONAL,
                compactHeight = true
            )
        }

        Spacer(Modifier.height(spacing.sm))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppTheme.sizes.minTouchTarget)
                .clip(MaterialTheme.shapes.small)
                .clickable { expanded = !expanded }
                .padding(vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (expanded) "Hide Preview" else "View Preview (${revision.previousMarkdown.length} chars)",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Hide preview" else "View preview",
                modifier = Modifier.size(AppTheme.sizes.iconSm),
                tint = colors.textMuted
            )
        }

        AnimatedVisibility(visible = expanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = spacing.xs)
                    .background(colors.surfaceSubtle, MaterialTheme.shapes.small)
                    .padding(spacing.sm)
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = revision.previousMarkdown,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = OpenEDMonoFontFamily),
                    color = colors.textPrimary
                )
            }
        }
    }
}
