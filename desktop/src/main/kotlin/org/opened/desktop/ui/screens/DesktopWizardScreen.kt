package org.opened.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.ai.DiagnosticQuestion
import org.opened.app.core.ai.SyllabusResponse
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppChip
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.designsystem.StatusBanner
import org.opened.app.ui.designsystem.StatusSeverity
import org.opened.app.ui.platform.PlatformBackHandler
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.wizard.DiagnosticWizardUiState
import org.opened.app.ui.wizard.DiagnosticWizardViewModel
import org.opened.app.ui.wizard.WizardStep
import org.opened.desktop.ui.components.DesktopPageHeader

@Composable
fun DesktopWizardScreen(
    onNavigateBack: () -> Unit,
    onCourseCreated: (String) -> Unit,
    viewModel: DiagnosticWizardViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val handleBack = {
        when (uiState.currentStep) {
            WizardStep.ENTER_TOPIC -> onNavigateBack()
            WizardStep.GENERATING_QUESTIONS, WizardStep.GENERATING_SYLLABUS -> viewModel.cancelCurrentGeneration()
            WizardStep.ANSWERING_QUESTIONS, WizardStep.REVIEW_SYLLABUS -> viewModel.stepBack()
        }
    }

    PlatformBackHandler(onBack = handleBack)

    Scaffold(containerColor = colors.background) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.background)
        ) {
            DesktopPageHeader(
                title = "New Course",
                subtitle = "${uiState.activeProviderName} • Adaptive Diagnostic & Syllabus Architect",
                onBack = handleBack,
                actions = {
                    DesktopWizardStepPills(currentStep = uiState.currentStep)
                }
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = spacing.lg, vertical = spacing.md),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = AppTheme.sizes.maxContentWidth)
                        .fillMaxSize()
                ) {
                    when (uiState.currentStep) {
                        WizardStep.ENTER_TOPIC -> {
                            DesktopWizardTopicStep(
                                uiState = uiState,
                                onTopicChange = viewModel::setTopic,
                                onLevelChange = viewModel::setUserLevel,
                                onCustomInstructionsChange = viewModel::setCustomInstructions,
                                onToggleTemplate = viewModel::toggleCustomTemplate,
                                onGeneratePrompt = viewModel::generateCustomPromptFromTopic,
                                onStart = viewModel::startDiagnosticInterview
                            )
                        }

                        WizardStep.GENERATING_QUESTIONS -> {
                            DesktopWizardLoadingStep(
                                title = "Designing Diagnostic Interview...",
                                subtitle = "Analyzing \"${uiState.topic}\" (${uiState.userLevel.lowercase()}) via ${uiState.activeProviderName}",
                                onCancel = viewModel::cancelCurrentGeneration
                            )
                        }

                        WizardStep.ANSWERING_QUESTIONS -> {
                            DesktopWizardQuestionsStep(
                                questions = uiState.questions,
                                selectedAnswers = uiState.selectedAnswers,
                                customTextAnswers = uiState.customTextAnswers,
                                errorMessage = uiState.errorMessage,
                                onToggleOption = viewModel::toggleAnswerOption,
                                onCustomAnswer = viewModel::setCustomAnswer,
                                onBack = viewModel::stepBack,
                                onSubmit = viewModel::generateSyllabus
                            )
                        }

                        WizardStep.GENERATING_SYLLABUS -> {
                            DesktopWizardLoadingStep(
                                title = "Synthesizing Curriculum...",
                                subtitle = "Structuring modules, chapters, and estimated study durations...",
                                onCancel = viewModel::cancelCurrentGeneration
                            )
                        }

                        WizardStep.REVIEW_SYLLABUS -> {
                            uiState.generatedSyllabus?.let { syllabus ->
                                DesktopWizardReviewStep(
                                    syllabus = syllabus,
                                    isBusy = uiState.isBusy,
                                    errorMessage = uiState.errorMessage,
                                    onBack = viewModel::stepBack,
                                    onAccept = { viewModel.saveAndStartCourse(onCourseCreated) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopWizardStepPills(currentStep: WizardStep) {
    val activeIdx = when (currentStep) {
        WizardStep.ENTER_TOPIC, WizardStep.GENERATING_QUESTIONS -> 0
        WizardStep.ANSWERING_QUESTIONS, WizardStep.GENERATING_SYLLABUS -> 1
        WizardStep.REVIEW_SYLLABUS -> 2
    }
    val labels = listOf("1. Topic", "2. Diagnostic", "3. Syllabus")
    val colors = AppTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        labels.forEachIndexed { idx, label ->
            val color = if (idx <= activeIdx) colors.primary else colors.textMuted
            AppBadge(
                text = label,
                color = color,
                containerColor = if (idx == activeIdx) colors.primarySoft else colors.surfaceSubtle
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopWizardTopicStep(
    uiState: DiagnosticWizardUiState,
    onTopicChange: (String) -> Unit,
    onLevelChange: (String) -> Unit,
    onCustomInstructionsChange: (String) -> Unit,
    onToggleTemplate: (String) -> Unit,
    onGeneratePrompt: () -> Unit,
    onStart: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val sampleTopics = listOf(
        "eBPF Kernel Programming",
        "Nutritional Biochemistry",
        "Distributed Systems & Raft Consensus",
        "Transformer Architectures",
        "Quantum Computing & Qiskit"
    )
    val levelOptions = listOf(
        SelectionChipOption("BEGINNER", "Beginner"),
        SelectionChipOption("INTERMEDIATE", "Intermediate"),
        SelectionChipOption("ADVANCED", "Advanced")
    )
    val templates = listOf(
        "Socratic" to "Act as a rigorous Socratic mentor: prompt me with thought-provoking questions and challenge my assumptions rather than just presenting facts.",
        "First-Principles" to "Emphasize first-principles derivations, formal mathematical and theoretical proofs, and step-by-step logic.",
        "Analogies" to "Explain complex concepts through intuitive, vivid real-world analogies before diving into technical details.",
        "Engineering" to "Ground every concept in practical engineering trade-offs, architecture patterns, and production scenarios.",
        "3 Takeaways" to "Always conclude each lesson with 3 concise summary takeaways and bulleted key points.",
        "Self-Test" to "At the end of each chapter, provide 3 multiple-choice self-test questions with detailed answer explanations."
    )

    Row(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
        verticalAlignment = Alignment.Top
    ) {
        AppCard(
            modifier = Modifier.weight(1.05f),
            contentPadding = PaddingValues(spacing.lg)
        ) {
            Text(
                text = "What do you want to master?",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(spacing.xxs))
            Text(
                text = "Choose starting depth and enter any discipline for a quick diagnostic interview.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )

            Spacer(modifier = Modifier.height(spacing.md))

            SectionHeader(title = "Difficulty Level")
            Spacer(modifier = Modifier.height(spacing.xs))

            SelectionChips(
                options = levelOptions,
                isSelected = { uiState.userLevel.equals(it, ignoreCase = true) },
                onSelect = onLevelChange,
                scrollable = true
            )

            Spacer(modifier = Modifier.height(spacing.md))

            AppTextField(
                value = uiState.topic,
                onValueChange = onTopicChange,
                label = "Topic or Subject",
                placeholder = "e.g. Molecular Biology, Constitutional Law, Rust Concurrency",
                errorText = uiState.errorMessage,
                singleLine = false,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(spacing.md))

            SectionHeader(title = "Popular Domains")
            Spacer(modifier = Modifier.height(spacing.xs))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                sampleTopics.forEach { sample ->
                    AppChip(
                        label = sample,
                        selected = uiState.topic.equals(sample, ignoreCase = true),
                        onClick = { onTopicChange(sample) },
                        showCheckWhenSelected = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.lg))

            AppButton(
                text = "Start Interview",
                onClick = onStart,
                enabled = uiState.topic.isNotBlank() && !uiState.isBusy,
                trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                variant = AppButtonVariant.PRIMARY,
                modifier = Modifier.fillMaxWidth()
            )
        }

        AppCard(
            modifier = Modifier.weight(0.95f),
            contentPadding = PaddingValues(spacing.lg)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(AppTheme.sizes.iconMd)
                )
                Spacer(modifier = Modifier.width(spacing.xs))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tutor Persona (Optional)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Customize tone, proofs, analogies, and examples.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.md))

            SectionHeader(title = "Quick Templates")
            Spacer(modifier = Modifier.height(spacing.xs))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                templates.forEach { (label, snippet) ->
                    val isSelected = uiState.customInstructions.contains(snippet, ignoreCase = true)
                    AppChip(
                        label = label,
                        selected = isSelected,
                        onClick = { onToggleTemplate(snippet) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.md))

            AppTextField(
                value = uiState.customInstructions,
                onValueChange = onCustomInstructionsChange,
                label = "Custom System Prompt",
                placeholder = "Optional mentorship rules, case studies, mathematical depth...",
                errorText = uiState.promptGenerationError,
                singleLine = false,
                minLines = 5,
                maxLines = 9,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(spacing.sm))

            AppButton(
                text = when {
                    uiState.isGeneratingPrompt -> "Generating Prompt..."
                    uiState.customInstructions.isBlank() -> "Generate from Topic"
                    else -> "Polish with AI"
                },
                onClick = onGeneratePrompt,
                enabled = !uiState.isGeneratingPrompt && !uiState.isBusy,
                loading = uiState.isGeneratingPrompt,
                leadingIcon = Icons.Default.AutoAwesome,
                variant = AppButtonVariant.TONAL,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DesktopWizardLoadingStep(
    title: String,
    subtitle: String,
    onCancel: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AppCard(
            modifier = Modifier.widthIn(max = 460.dp),
            contentPadding = PaddingValues(spacing.xl)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(40.dp),
                    strokeWidth = 3.dp,
                    color = colors.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center
                )
                AppButton(
                    text = "Cancel",
                    onClick = onCancel,
                    leadingIcon = Icons.Default.Close,
                    variant = AppButtonVariant.DESTRUCTIVE,
                    compactHeight = true
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopWizardQuestionsStep(
    questions: List<DiagnosticQuestion>,
    selectedAnswers: Map<String, List<String>>,
    customTextAnswers: Map<String, String>,
    errorMessage: String?,
    onToggleOption: (String, String, Boolean) -> Unit,
    onCustomAnswer: (String, String) -> Unit,
    onBack: () -> Unit,
    onSubmit: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            contentPadding = PaddingValues(bottom = spacing.lg)
        ) {
            if (errorMessage != null) {
                item {
                    StatusBanner(message = errorMessage, severity = StatusSeverity.ERROR)
                }
            }

            itemsIndexed(questions, key = { index, q -> "${index}_${q.id}" }) { index, q ->
                val selected = selectedAnswers[q.id].orEmpty()
                val customText = customTextAnswers[q.id].orEmpty()
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppBadge(text = "Question ${index + 1} of ${questions.size}", color = colors.primary)
                        if (q.isMultiSelect) {
                            AppBadge(text = "Multi-Select", color = colors.secondary)
                        }
                    }
                    Spacer(modifier = Modifier.height(spacing.xs))
                    Text(
                        text = q.question,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    if (q.rationale.isNotBlank()) {
                        Spacer(modifier = Modifier.height(spacing.xxs))
                        Text(
                            text = q.rationale,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(spacing.sm))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        q.options.forEach { option ->
                            AppChip(
                                label = option,
                                selected = selected.contains(option),
                                onClick = { onToggleOption(q.id, option, q.isMultiSelect) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(spacing.sm))
                    AppTextField(
                        value = customText,
                        onValueChange = { onCustomAnswer(q.id, it) },
                        placeholder = "Optional personal context or specific goal...",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        HorizontalDivider(color = colors.border)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppButton(
                text = "Edit Topic",
                onClick = onBack,
                variant = AppButtonVariant.OUTLINED
            )
            AppButton(
                text = "Generate Syllabus",
                onClick = onSubmit,
                trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                variant = AppButtonVariant.PRIMARY
            )
        }
    }
}

@Composable
private fun DesktopWizardReviewStep(
    syllabus: SyllabusResponse,
    isBusy: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onAccept: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            contentPadding = PaddingValues(bottom = spacing.lg)
        ) {
            if (errorMessage != null) {
                item {
                    StatusBanner(message = errorMessage, severity = StatusSeverity.ERROR)
                }
            }

            item {
                AppCard(
                    containerColor = colors.primarySoft.copy(alpha = 0.25f),
                    borderColor = colors.primary.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = syllabus.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(spacing.xxs))
                    Text(
                        text = syllabus.targetAudience,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                    Spacer(modifier = Modifier.height(spacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Timer, null, tint = colors.primary, modifier = Modifier.size(AppTheme.sizes.iconSm))
                            Spacer(modifier = Modifier.width(spacing.xs))
                            Text(
                                text = "${syllabus.estimatedTotalHours} Total Hours",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = colors.secondary, modifier = Modifier.size(AppTheme.sizes.iconSm))
                            Spacer(modifier = Modifier.width(spacing.xs))
                            Text(
                                text = "${syllabus.modules.size} Modules • ${syllabus.modules.sumOf { it.chapters.size }} Chapters",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            itemsIndexed(syllabus.modules, key = { idx, mod -> "${idx}_${mod.title}" }) { mIdx, module ->
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Module ${mIdx + 1}: ${module.title}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    if (module.summary.isNotBlank()) {
                        Spacer(modifier = Modifier.height(spacing.xxs))
                        Text(module.summary, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                    }
                    Spacer(modifier = Modifier.height(spacing.sm))
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        module.chapters.forEachIndexed { cIdx, ch ->
                            AppCard(
                                subtle = true,
                                contentPadding = PaddingValues(horizontal = spacing.sm, vertical = spacing.xs),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${mIdx + 1}.${cIdx + 1}  ${ch.title}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textPrimary
                                        )
                                        if (ch.summary.isNotBlank()) {
                                            Text(
                                                text = ch.summary,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textMuted
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(spacing.sm))
                                    AppBadge(text = "${ch.estimatedMinutes}m", color = colors.primary)
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = colors.border)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppButton(
                text = "Back to Interview",
                onClick = onBack,
                enabled = !isBusy,
                variant = AppButtonVariant.OUTLINED
            )
            AppButton(
                text = if (isBusy) "Creating Course..." else "Create Course & Start",
                onClick = onAccept,
                enabled = !isBusy,
                loading = isBusy,
                variant = AppButtonVariant.PRIMARY
            )
        }
    }
}
