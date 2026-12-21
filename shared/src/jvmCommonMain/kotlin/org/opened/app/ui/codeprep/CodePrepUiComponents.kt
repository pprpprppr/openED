package org.opened.app.ui.codeprep

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.opened.app.core.ai.GenerationProgress
import org.opened.app.core.codeprep.CodePrepCatalog
import org.opened.app.core.codeprep.CodePrepEngine
import org.opened.app.core.codeprep.CodePrepTopicPreset
import org.opened.app.core.database.entity.CodePrepCategory
import org.opened.app.core.database.entity.CodePrepModeMix
import org.opened.app.core.database.entity.CodePrepQuestionEntity
import org.opened.app.core.database.entity.CodePrepSessionStatus
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.CodePrepValidationFeedback
import org.opened.app.core.database.entity.CodePrepValidationStatus
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.ui.components.CodeBlockView
import org.opened.app.ui.components.RichMarkdownRenderer
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.CodeBackgroundDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatCodePrepClock(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val hrs = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return if (hrs > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

fun formatCodePrepDifficulty(raw: String): String {
    return when (raw.trim().uppercase()) {
        "BEGINNER" -> "Beginner"
        "ADVANCED" -> "Advanced"
        else -> "Intermediate"
    }
}

fun formatCodePrepModeMixShort(mix: CodePrepModeMix): String {
    return when (mix) {
        CodePrepModeMix.MIXED -> "Mixed"
        CodePrepModeMix.COMPLETE_ONLY -> "Complete Code"
        CodePrepModeMix.FIX_ONLY -> "Fix Bug"
        CodePrepModeMix.WRITE_ONLY -> "From Scratch"
    }
}

fun codePrepShortPresetName(preset: CodePrepTopicPreset): String {
    return when (preset.id) {
        "yaml_github_actions" -> "GitHub Actions"
        "yaml_ansible_helm" -> "Ansible & Helm"
        "k8s_workloads" -> "Deployments & Services"
        "k8s_reliability" -> "Probes & HPA"
        "k8s_security" -> "Ingress & RBAC"
        "tf_basics" -> "Variables & State"
        "tf_aws_infra" -> "Cloud VPC & IAM"
        "tf_modules" -> "Modules & Loops"
        "ops_dockerfile" -> "Dockerfile"
        "ops_nginx_json" -> "Nginx & JSON"
        "sql_queries" -> "SQL & Joins"
        else -> preset.label
    }
}

fun formatCodePrepLanguageDisplay(lang: String): String {
    return when (lang.trim().lowercase()) {
        "python", "py" -> "Python"
        "kotlin", "kt" -> "Kotlin"
        "java" -> "Java"
        "typescript", "ts" -> "TypeScript"
        "javascript", "js" -> "JavaScript"
        "go", "golang" -> "Go"
        "rust", "rs" -> "Rust"
        "bash", "sh", "shell" -> "Bash"
        "yaml", "yml" -> "YAML"
        "kubernetes", "k8s" -> "Kubernetes"
        "terraform", "hcl", "tf" -> "Terraform"
        "dockerfile", "docker" -> "Dockerfile"
        "sql", "sqlite" -> "SQL"
        "json" -> "JSON"
        else -> lang.trim().lowercase().replaceFirstChar { it.uppercase() }.ifEmpty { "Code" }
    }
}

@Composable
fun CodePrepSegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val shape = MaterialTheme.shapes.small
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val bg = when {
        selected -> colors.primarySoft
        isHovered -> colors.surfaceHover
        else -> colors.surfaceSubtle
    }
    val fg = when {
        selected -> colors.onPrimarySoft
        isHovered -> colors.textPrimary
        else -> colors.textMuted
    }
    val border = when {
        selected -> BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f))
        colors.isBorderless -> null
        isHovered -> BorderStroke(1.dp, colors.borderStrong)
        else -> BorderStroke(1.dp, colors.border)
    }

    Surface(
        modifier = modifier
            .heightIn(min = 32.dp)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            ),
        shape = shape,
        color = bg,
        contentColor = fg,
        border = border
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CodePrepSetCard(
    set: CodePrepSetEntity,
    savedCount: Int,
    onStartOrResume: () -> Unit,
    onViewResults: () -> Unit,
    onResumeGeneration: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val sdf = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }

    val statusColor = when (set.status) {
        CodePrepSessionStatus.COMPLETED -> if (set.scorePercentage >= 70) colors.success else colors.warning
        CodePrepSessionStatus.IN_PROGRESS -> colors.primary
        CodePrepSessionStatus.PARTIAL -> colors.warning
        CodePrepSessionStatus.GENERATING -> colors.info
        CodePrepSessionStatus.NOT_STARTED -> colors.textMuted
    }
    val statusLabel = when (set.status) {
        CodePrepSessionStatus.COMPLETED -> "${set.scorePercentage}% · ${set.passedCount}/${set.totalQuestions}"
        CodePrepSessionStatus.IN_PROGRESS -> "${set.passedCount}/$savedCount passed"
        CodePrepSessionStatus.PARTIAL -> "Partial $savedCount/${set.totalQuestions}"
        CodePrepSessionStatus.GENERATING -> "Generating"
        CodePrepSessionStatus.NOT_STARTED -> "Ready"
    }

    val cardClick = when (set.status) {
        CodePrepSessionStatus.PARTIAL, CodePrepSessionStatus.GENERATING -> onResumeGeneration
        else -> onStartOrResume
    }
    val totalDenominator = set.totalQuestions.coerceAtLeast(1).toFloat()
    val progressRatio = (set.passedCount.toFloat() / totalDenominator).coerceIn(0f, 1f)

    AppCard(
        onClick = cardClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = colors.surfaceSubtle,
                    border = if (colors.isBorderless) null else BorderStroke(1.dp, colors.border)
                ) {
                    Text(
                        text = formatCodePrepLanguageDisplay(set.language),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = "· ${set.category.shortLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AppBadge(text = statusLabel, color = statusColor)
                AppIconButton(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = "Delete",
                    tint = colors.textMuted,
                    onClick = onDelete
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.xs))
        Text(
            text = set.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        val countLabel = if (set.totalQuestions == 1) "1 Q" else "${set.totalQuestions} Qs"
        Text(
            text = "$countLabel · ${formatCodePrepDifficulty(set.difficulty)} · ${formatCodePrepModeMixShort(set.modeMix)} · ${sdf.format(Date(set.createdAt))}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (set.status != CodePrepSessionStatus.NOT_STARTED) {
            Spacer(modifier = Modifier.height(spacing.sm))
            LinearProgressIndicator(
                progress = { progressRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(MaterialTheme.shapes.small),
                color = statusColor,
                trackColor = colors.surfaceSubtle
            )
        }

        Spacer(modifier = Modifier.height(spacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            when (set.status) {
                CodePrepSessionStatus.COMPLETED -> {
                    AppButton(
                        text = "Review",
                        onClick = onViewResults,
                        variant = AppButtonVariant.OUTLINED,
                        compactHeight = true,
                        modifier = Modifier.weight(1f)
                    )
                    AppButton(
                        text = "Playground",
                        onClick = onStartOrResume,
                        variant = AppButtonVariant.TONAL,
                        leadingIcon = Icons.Default.Code,
                        compactHeight = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                CodePrepSessionStatus.GENERATING, CodePrepSessionStatus.PARTIAL -> {
                    AppButton(
                        text = "Resume Generation",
                        onClick = onResumeGeneration,
                        variant = AppButtonVariant.TONAL,
                        leadingIcon = Icons.Default.AutoAwesome,
                        compactHeight = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> {
                    AppButton(
                        text = if (set.status == CodePrepSessionStatus.IN_PROGRESS) "Resume Prep" else "Start Prep",
                        onClick = onStartOrResume,
                        variant = AppButtonVariant.TONAL,
                        leadingIcon = Icons.Default.PlayArrow,
                        compactHeight = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateCodePrepDialog(
    enrolledCourses: List<StudyPathSummary>,
    preselectedCourseId: String?,
    preselectedCategory: CodePrepCategory? = null,
    preselectedPresetId: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (
        pathId: String?,
        title: String,
        category: CodePrepCategory,
        topicLabel: String,
        language: String,
        difficulty: String,
        modeMix: CodePrepModeMix,
        count: Int,
        customFocusPrompt: String
    ) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val initialPreset = remember(preselectedPresetId, preselectedCategory) {
        preselectedPresetId?.let { id -> CodePrepCatalog.presets.firstOrNull { it.id == id } }
            ?: preselectedCategory?.let { CodePrepCatalog.presetsForCategory(it).first() }
            ?: CodePrepCatalog.presetsForCategory(CodePrepCategory.LANGUAGES).first()
    }
    var selectedCategory by remember(initialPreset) { mutableStateOf(initialPreset.category) }
    val presetsForCategory = remember(selectedCategory) { CodePrepCatalog.presetsForCategory(selectedCategory) }
    var selectedPreset by remember(initialPreset) { mutableStateOf(initialPreset) }
    var topicLabel by remember(initialPreset) { mutableStateOf(initialPreset.label) }
    var languageInput by remember(initialPreset) { mutableStateOf(initialPreset.language) }
    var titleInput by remember { mutableStateOf("") }
    var selectedDifficulty by remember { mutableStateOf("INTERMEDIATE") }
    var selectedModeMix by remember { mutableStateOf(CodePrepModeMix.MIXED) }
    var selectedCount by remember { mutableStateOf(6) }
    var selectedCourseId by remember { mutableStateOf(preselectedCourseId) }
    var customPrompt by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(preselectedCourseId != null) }
    val hasCustomAdvanced = titleInput.isNotBlank() ||
        selectedCourseId != null ||
        customPrompt.isNotBlank() ||
        !languageInput.equals(selectedPreset.language, ignoreCase = true)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.borderStrong),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 620.dp)
                .heightIn(max = 760.dp)
                .systemBarsPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.lg, vertical = spacing.md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "New Code Prep",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Choose stack, challenge style, and set size",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                    AppIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = colors.textMuted,
                        onClick = onDismiss
                    )
                }

                if (!colors.isBorderless) {
                    HorizontalDivider(color = colors.border)
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = spacing.lg, vertical = spacing.md)
                ) {
                    val isWide = maxWidth >= 480.dp
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            SectionHeader(title = "Track")
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CodePrepCategory.entries.forEach { cat ->
                                    CodePrepSegmentPill(
                                        label = cat.shortLabel,
                                        selected = cat == selectedCategory,
                                        onClick = {
                                            selectedCategory = cat
                                            val nextPreset = CodePrepCatalog.presetsForCategory(cat).first()
                                            selectedPreset = nextPreset
                                            topicLabel = nextPreset.label
                                            languageInput = nextPreset.language
                                        }
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            SectionHeader(title = "Preset")
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                presetsForCategory.forEach { preset ->
                                    CodePrepSegmentPill(
                                        label = codePrepShortPresetName(preset),
                                        selected = preset.id == selectedPreset.id,
                                        onClick = {
                                            selectedPreset = preset
                                            topicLabel = preset.label
                                            languageInput = preset.language
                                        }
                                    )
                                }
                            }
                        }

                        AppTextField(
                            value = topicLabel,
                            onValueChange = { topicLabel = it },
                            label = "Topic / Technology",
                            placeholder = "e.g. Kubernetes RBAC, Terraform AWS VPC, Python Async",
                            modifier = Modifier.fillMaxWidth()
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            SectionHeader(title = "Challenge Style")
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CodePrepModeMix.entries.forEach { mix ->
                                    CodePrepSegmentPill(
                                        label = formatCodePrepModeMixShort(mix),
                                        selected = mix == selectedModeMix,
                                        onClick = { selectedModeMix = mix }
                                    )
                                }
                            }
                        }

                        val difficultySection: @Composable (Modifier) -> Unit = { mod ->
                            Column(
                                modifier = mod,
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                SectionHeader(title = "Difficulty")
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("BEGINNER", "INTERMEDIATE", "ADVANCED").forEach { diff ->
                                        CodePrepSegmentPill(
                                            label = formatCodePrepDifficulty(diff),
                                            selected = diff == selectedDifficulty,
                                            onClick = { selectedDifficulty = diff }
                                        )
                                    }
                                }
                            }
                        }

                        val countSection: @Composable (Modifier) -> Unit = { mod ->
                            Column(
                                modifier = mod,
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                SectionHeader(title = "Questions")
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    CodePrepCountStepper(
                                        value = selectedCount,
                                        minValue = CodePrepEngine.MIN_QUESTIONS_PER_SET,
                                        maxValue = CodePrepEngine.MAX_QUESTIONS_PER_SET,
                                        onStep = { delta ->
                                            selectedCount = (selectedCount + delta).coerceIn(
                                                CodePrepEngine.MIN_QUESTIONS_PER_SET,
                                                CodePrepEngine.MAX_QUESTIONS_PER_SET
                                            )
                                        }
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf(3, 6, 10, 15).forEach { presetCount ->
                                            CodePrepSegmentPill(
                                                label = "$presetCount",
                                                selected = presetCount == selectedCount,
                                                onClick = { selectedCount = presetCount }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isWide) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.md)
                            ) {
                                difficultySection(Modifier.weight(1f))
                                countSection(Modifier.weight(1f))
                            }
                        } else {
                            difficultySection(Modifier.fillMaxWidth())
                            countSection(Modifier.fillMaxWidth())
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { showAdvanced = !showAdvanced },
                            shape = MaterialTheme.shapes.small,
                            color = colors.surfaceSubtle,
                            border = if (colors.isBorderless) null else BorderStroke(1.dp, colors.border)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = null,
                                        tint = colors.textMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Customize title, syntax, course & focus",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (hasCustomAdvanced) {
                                        AppBadge(text = "Custom", color = colors.primary)
                                    }
                                }
                                Icon(
                                    imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = showAdvanced) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                if (isWide) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                        AppTextField(
                                            value = titleInput,
                                            onValueChange = { titleInput = it },
                                            label = "Session Title (Optional)",
                                            placeholder = "Auto-named from topic",
                                            modifier = Modifier.weight(1.3f)
                                        )
                                        AppTextField(
                                            value = languageInput,
                                            onValueChange = { languageInput = it },
                                            label = "Syntax Mode",
                                            placeholder = "python / yaml / k8s / sql",
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                } else {
                                    AppTextField(
                                        value = titleInput,
                                        onValueChange = { titleInput = it },
                                        label = "Session Title (Optional)",
                                        placeholder = "Auto-named from topic",
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    AppTextField(
                                        value = languageInput,
                                        onValueChange = { languageInput = it },
                                        label = "Syntax Mode",
                                        placeholder = "python / yaml / k8s / sql",
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (enrolledCourses.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                        SectionHeader(title = "Link Course (Optional)")
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            CodePrepSegmentPill(
                                                label = "Standalone",
                                                selected = selectedCourseId == null,
                                                onClick = { selectedCourseId = null }
                                            )
                                            enrolledCourses.forEach { course ->
                                                CodePrepSegmentPill(
                                                    label = course.studyPath.topic.ifBlank { course.studyPath.title },
                                                    selected = course.studyPath.id == selectedCourseId,
                                                    onClick = { selectedCourseId = course.studyPath.id }
                                                )
                                            }
                                        }
                                    }
                                }

                                AppTextField(
                                    value = customPrompt,
                                    onValueChange = { customPrompt = it },
                                    label = "Custom Focus (Optional)",
                                    placeholder = "e.g. Multi-stage builds, liveness probes, or IAM least privilege",
                                    singleLine = false,
                                    minLines = 2,
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                if (!colors.isBorderless) {
                    HorizontalDivider(color = colors.border)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.lg, vertical = spacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val summaryTopic = topicLabel.ifBlank { codePrepShortPresetName(selectedPreset) }
                    val summaryCountLabel = if (selectedCount == 1) "1 Q" else "$selectedCount Qs"
                    Text(
                        text = "$summaryTopic · $summaryCountLabel · ${formatCodePrepDifficulty(selectedDifficulty)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = spacing.xs)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppButton(
                            text = "Cancel",
                            onClick = onDismiss,
                            variant = AppButtonVariant.GHOST,
                            compactHeight = true
                        )
                        AppButton(
                            text = "Generate",
                            onClick = {
                                val guidance = if (customPrompt.isBlank()) {
                                    selectedPreset.promptGuidance
                                } else {
                                    "${selectedPreset.promptGuidance} $customPrompt"
                                }
                                onConfirm(
                                    selectedCourseId,
                                    titleInput,
                                    selectedCategory,
                                    topicLabel.ifBlank { selectedPreset.label },
                                    languageInput.ifBlank { selectedPreset.language },
                                    selectedDifficulty,
                                    selectedModeMix,
                                    selectedCount,
                                    guidance
                                )
                            },
                            leadingIcon = Icons.Default.AutoAwesome,
                            compactHeight = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CodePrepGenerationDialog(
    progress: GenerationProgress,
    onCancel: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.borderStrong),
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .widthIn(max = 440.dp)
                .systemBarsPadding()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(spacing.lg),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Text(
                    text = "Preparing Code Prep",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                if (progress.total > 0) {
                    Text(
                        text = "${progress.done}/${progress.total} challenges ready",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary
                    )
                    LinearProgressIndicator(
                        progress = { (progress.done.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(MaterialTheme.shapes.small)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(MaterialTheme.shapes.small)
                    )
                }
                Text(
                    text = progress.status.ifBlank { "Synthesizing code templates, validation specs, and explanations..." },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    AppButton(
                        text = "Cancel",
                        onClick = onCancel,
                        variant = AppButtonVariant.OUTLINED,
                        compactHeight = true
                    )
                }
            }
        }
    }
}

@Composable
fun CodePrepCountStepper(
    value: Int,
    minValue: Int,
    maxValue: Int,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        modifier = modifier.height(32.dp),
        shape = MaterialTheme.shapes.small,
        color = colors.surfaceSubtle,
        border = if (colors.isBorderless) null else BorderStroke(1.dp, colors.border)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CodePrepStepperButton(
                icon = Icons.Default.Remove,
                contentDescription = "Decrease questions",
                enabled = value > minValue,
                onClick = { onStep(-1) }
            )
            if (!colors.isBorderless) {
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))
            }
            Box(
                modifier = Modifier
                    .widthIn(min = 38.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$value",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1
                )
            }
            if (!colors.isBorderless) {
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))
            }
            CodePrepStepperButton(
                icon = Icons.Default.Add,
                contentDescription = "Increase questions",
                enabled = value < maxValue,
                onClick = { onStep(1) }
            )
        }
    }
}

@Composable
private fun CodePrepStepperButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    Box(
        modifier = Modifier
            .size(width = 32.dp, height = 32.dp)
            .background(if (isHovered && enabled) colors.surfaceHover else Color.Transparent)
            .alpha(if (enabled) 1f else 0.35f)
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) colors.textPrimary else colors.textMuted,
            modifier = Modifier.size(16.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CodePrepValidationFeedbackCard(
    question: CodePrepQuestionEntity,
    feedback: CodePrepValidationFeedback,
    hasNext: Boolean,
    onRetryFocus: () -> Unit,
    onRevealSolution: () -> Unit,
    onNextQuestion: () -> Unit,
    showNextButton: Boolean = true
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val verdictColor = if (feedback.isPassed) colors.success else colors.danger
    val verdictBg = if (feedback.isPassed) colors.successSoft else colors.dangerSoft

    AppCard(borderColor = verdictColor.copy(alpha = 0.6f)) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = verdictBg
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (feedback.isPassed) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = verdictColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = feedback.verdictTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = verdictColor
                    )
                }
                AppBadge(text = "${feedback.score}%", color = verdictColor)
            }
        }

        if (feedback.diagnostics.isNotEmpty()) {
            Spacer(modifier = Modifier.height(spacing.xs))
            feedback.diagnostics.forEach { diag ->
                Text(
                    text = "• $diag",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
            }
        }

        if (feedback.runtimeOutput.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.xs))
            SectionHeader(title = if (feedback.usedLocalSandbox) "Local Sandbox Output" else "Execution Output")
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = CodeBackgroundDark,
                modifier = Modifier.fillMaxWidth()
            ) {
                SelectionContainer {
                    Text(
                        text = feedback.runtimeOutput,
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Color(0xFFE6EDF3)),
                        modifier = Modifier.padding(spacing.sm).horizontalScroll(rememberScrollState())
                    )
                }
            }
        }

        val explanation = feedback.shortExplanation.ifBlank { question.shortExplanation }
        if (explanation.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.xs))
            HorizontalDivider(color = colors.border)
            Spacer(modifier = Modifier.height(spacing.xs))
            SectionHeader(title = "Short Explanation")
            SelectionContainer {
                Text(
                    text = explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.sm))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            AppButton(
                text = "Retry",
                onClick = onRetryFocus,
                variant = AppButtonVariant.OUTLINED,
                leadingIcon = Icons.Default.Refresh,
                compactHeight = true
            )
            if (!question.solutionRevealed) {
                AppButton(
                    text = "Reveal Solution",
                    onClick = onRevealSolution,
                    variant = AppButtonVariant.TONAL,
                    leadingIcon = Icons.Default.Visibility,
                    compactHeight = true
                )
            }
            if (hasNext && showNextButton) {
                AppButton(
                    text = "Next Question",
                    onClick = onNextQuestion,
                    trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                    compactHeight = true
                )
            }
        }
    }
}

@Composable
fun CodePrepReferenceSolutionCard(
    question: CodePrepQuestionEntity,
    showFallbackExplanation: Boolean,
    onLoadSolutionToEditor: () -> Unit,
    userCode: String? = null
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var showDiff by remember(question.id) { mutableStateOf(false) }
    val canDiff = !userCode.isNullOrBlank() && userCode.trim() != question.referenceSolution.trim()
    AppCard(borderColor = colors.info.copy(alpha = 0.55f)) {
        SectionHeader(
            title = if (showDiff && canDiff) "Solution Diff (Yours vs Reference)" else "Reference Solution",
            action = {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    if (canDiff) {
                        AppButton(
                            text = if (showDiff) "Solution" else "Diff",
                            onClick = { showDiff = !showDiff },
                            variant = if (showDiff) AppButtonVariant.TONAL else AppButtonVariant.GHOST,
                            compactHeight = true
                        )
                    }
                    AppButton(
                        text = "Load into Editor",
                        onClick = onLoadSolutionToEditor,
                        variant = AppButtonVariant.OUTLINED,
                        compactHeight = true
                    )
                }
            }
        )
        Spacer(modifier = Modifier.height(spacing.xs))
        if (showDiff && canDiff && userCode != null) {
            CodeDiffView(
                userCode = userCode,
                referenceCode = question.referenceSolution,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            CodeBlockView(
                code = question.referenceSolution,
                language = question.language,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (showFallbackExplanation && question.shortExplanation.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.xs))
            SectionHeader(title = "Short Explanation")
            SelectionContainer {
                Text(
                    text = question.shortExplanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
            }
        }
    }
}

@Composable
fun CodePrepReviewCard(question: CodePrepQuestionEntity) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val badgeColor = when (question.validationStatus) {
        CodePrepValidationStatus.PASSED -> colors.success
        CodePrepValidationStatus.ASSISTED -> colors.info
        CodePrepValidationStatus.FAILED -> colors.danger
        CodePrepValidationStatus.UNANSWERED -> colors.textMuted
    }
    val statusText = when (question.validationStatus) {
        CodePrepValidationStatus.PASSED -> "Passed"
        CodePrepValidationStatus.ASSISTED -> "Assisted"
        CodePrepValidationStatus.FAILED -> "Needs Work"
        CodePrepValidationStatus.UNANSWERED -> "Unanswered"
    }
    val feedback = remember(question.lastFeedbackJson) {
        CodePrepPlaygroundUiState.parseFeedbackSafely(question.lastFeedbackJson)
    }

    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Q${question.questionIndex + 1} · ${formatCodePrepLanguageDisplay(question.language)} · ${question.challengeMode.shortTag}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
            AppBadge(text = statusText, color = badgeColor)
        }
        Spacer(modifier = Modifier.height(spacing.xs))
        Text(
            text = question.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(spacing.xs))
        RichMarkdownRenderer(markdown = question.promptMarkdown, onChapterClick = {})

        if (question.userCode.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.sm))
            SectionHeader(title = "Your Code")
            CodeBlockView(code = question.userCode, language = question.language)
        }

        if (question.referenceSolution.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.sm))
            SectionHeader(title = "Reference Solution")
            CodeBlockView(code = question.referenceSolution, language = question.language)
        }

        val explanation = feedback?.shortExplanation?.ifBlank { null } ?: question.shortExplanation
        if (explanation.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.sm))
            AppCard(subtle = true, contentPadding = PaddingValues(spacing.sm)) {
                SectionHeader(title = "Short Explanation")
                SelectionContainer {
                    Text(explanation, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                }
            }
        }
    }
}
