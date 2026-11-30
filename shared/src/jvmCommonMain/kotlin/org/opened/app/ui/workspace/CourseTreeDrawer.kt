package org.opened.app.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.opened.app.core.database.entity.ChapterEntity
import org.opened.app.core.database.model.ChapterStatus
import org.opened.app.core.database.model.ModuleWithChapters
import org.opened.app.core.database.model.StudyPathWithModules
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.theme.AppTheme

@Composable
fun CourseTreeDrawer(
    pathWithModules: StudyPathWithModules?,
    activeChapterId: String?,
    onChapterSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    isExpandingCourse: Boolean = false,
    onExpandCourse: () -> Unit = {},
    onNavigateToMockTests: () -> Unit = {}
) {
    if (pathWithModules == null) return

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val path = pathWithModules.studyPath
    val expandedModules = remember(path.id) {
        mutableStateMapOf<String, Boolean>().apply {
            pathWithModules.modules.forEach { put(it.module.id, true) }
        }
    }
    val sortedModules = remember(pathWithModules) {
        pathWithModules.sortedModules
    }

    ModalDrawerSheet(
        modifier = modifier.width(312.dp),
        drawerContainerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(spacing.screenHorizontal)
        ) {
            Text(
                text = path.topic.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(spacing.xxs))
            Text(
                text = path.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(spacing.sm))

            val progress = pathWithModules.calculatedProgress
            val completed = pathWithModules.completedChaptersCount
            val total = pathWithModules.totalChaptersCount

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$completed / $total completed",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary
                )
            }

            Spacer(modifier = Modifier.height(spacing.xxs))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(MaterialTheme.shapes.small),
                color = colors.primary,
                trackColor = colors.surfaceSubtle
            )

            Spacer(modifier = Modifier.height(spacing.md))
            HorizontalDivider(color = colors.border)
            Spacer(modifier = Modifier.height(spacing.xs))

            SectionHeader(title = "Syllabus")
            Spacer(modifier = Modifier.height(spacing.xs))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                items(sortedModules, key = { it.module.id }) { modWithChapters ->
                    val isExpanded = expandedModules[modWithChapters.module.id] ?: true
                    ModuleTreeItem(
                        moduleWithChapters = modWithChapters,
                        isExpanded = isExpanded,
                        activeChapterId = activeChapterId,
                        onToggleExpand = {
                            expandedModules[modWithChapters.module.id] = !isExpanded
                        },
                        onChapterSelect = onChapterSelect
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(spacing.sm))
                    AppButton(
                        text = "Exam Prep & Mock Tests",
                        onClick = onNavigateToMockTests,
                        leadingIcon = Icons.AutoMirrored.Filled.Assignment,
                        variant = AppButtonVariant.PRIMARY,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(spacing.xs))
                    AppButton(
                        text = if (isExpandingCourse) "Generating 2 Modules..." else "Add 2 Modules",
                        onClick = onExpandCourse,
                        enabled = !isExpandingCourse,
                        loading = isExpandingCourse,
                        leadingIcon = Icons.Default.Add,
                        variant = AppButtonVariant.OUTLINED,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(spacing.md))
                }
            }
        }
    }
}

@Composable
private fun ModuleTreeItem(
    moduleWithChapters: ModuleWithChapters,
    isExpanded: Boolean,
    activeChapterId: String?,
    onToggleExpand: () -> Unit,
    onChapterSelect: (String) -> Unit
) {
    val module = moduleWithChapters.module
    val chapters = remember(moduleWithChapters) { moduleWithChapters.sortedChapters }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppTheme.sizes.minTouchTarget)
                .clip(MaterialTheme.shapes.small)
                .clickable { onToggleExpand() }
                .padding(vertical = spacing.xs, horizontal = spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                contentDescription = if (isExpanded) "Collapse module" else "Expand module",
                tint = colors.textMuted,
                modifier = Modifier.size(AppTheme.sizes.iconSm)
            )
            Spacer(modifier = Modifier.width(spacing.xs))
            Text(
                text = module.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(spacing.xs))
            AppBadge(
                text = "${chapters.size}",
                color = colors.textMuted,
                containerColor = colors.surfaceSubtle
            )
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = spacing.md, top = spacing.xxs, bottom = spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xxs)
            ) {
                chapters.forEach { chapter ->
                    ChapterTreeItem(
                        chapter = chapter,
                        isSelected = chapter.id == activeChapterId,
                        onClick = { onChapterSelect(chapter.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChapterTreeItem(
    chapter: ChapterEntity,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppTheme.sizes.minTouchTarget),
        color = if (isSelected) colors.primarySoft else Color.Transparent,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (chapter.status) {
                ChapterStatus.COMPLETED -> {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Completed",
                        tint = colors.success,
                        modifier = Modifier.size(AppTheme.sizes.iconSm)
                    )
                }
                ChapterStatus.GENERATING -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = colors.primary
                    )
                }
                ChapterStatus.PENDING -> {
                    Icon(
                        imageVector = Icons.Default.RadioButtonUnchecked,
                        contentDescription = "Pending",
                        tint = colors.textMuted,
                        modifier = Modifier.size(AppTheme.sizes.iconSm)
                    )
                }
            }

            Spacer(modifier = Modifier.width(spacing.xs))

            Text(
                text = chapter.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) colors.onPrimarySoft else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
