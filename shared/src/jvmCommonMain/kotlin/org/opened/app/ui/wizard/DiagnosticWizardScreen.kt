package org.opened.app.ui.wizard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.opened.app.core.ai.DiagnosticQuestion
import org.opened.app.core.ai.SyllabusResponse
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppChip
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.AppTopBar
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.designsystem.StatusBanner
import org.opened.app.ui.designsystem.StatusSeverity
import org.opened.app.ui.platform.PlatformBackHandler
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.platform.rememberIsImeVisible
import org.opened.app.ui.theme.AppTheme

@Composable
fun DiagnosticWizardScreen(
    onNavigateBack: () -> Unit,
    onCourseCreated: (String) -> Unit,
    viewModel: DiagnosticWizardViewModel = openEdViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    PlatformBackHandler {
        if (uiState.isBusy) {
            viewModel.cancelCurrentGeneration()
        } else if (uiState.currentStep == WizardStep.ENTER_TOPIC) {
            onNavigateBack()
        } else {
            viewModel.stepBack()
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            AppTopBar(
                title = when (uiState.currentStep) {
                    WizardStep.ENTER_TOPIC -> "New Course"
                    WizardStep.GENERATING_QUESTIONS -> "Analyzing Subject"
                    WizardStep.ANSWERING_QUESTIONS -> "Diagnostic Interview"
                    WizardStep.GENERATING_SYLLABUS -> "Building Syllabus"
                    WizardStep.REVIEW_SYLLABUS -> "Curriculum Preview"
                },
                onNavigateBack = {
                    if (uiState.isBusy) {
                        viewModel.cancelCurrentGeneration()
                    } else if (uiState.currentStep == WizardStep.ENTER_TOPIC) {
                        onNavigateBack()
                    } else {
                        viewModel.stepBack()
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .padding(horizontal = spacing.screenHorizontal)
        ) {
            when (uiState.currentStep) {
                WizardStep.ENTER_TOPIC -> {
                    EnterTopicContent(
                        topic = uiState.topic,
                        userLevel = uiState.userLevel,
                        customInstructions = uiState.customInstructions,
                        isCustomInstructionsExpanded = uiState.isCustomInstructionsExpanded,
                        isGeneratingPrompt = uiState.isGeneratingPrompt,
                        promptGenerationError = uiState.promptGenerationError,
                        errorMessage = uiState.errorMessage,
                        onTopicChange = { viewModel.setTopic(it) },
                        onLevelChange = { viewModel.setUserLevel(it) },
                        onCustomInstructionsChange = { viewModel.setCustomInstructions(it) },
                        onToggleCustomInstructions = { viewModel.toggleCustomInstructions() },
                        onToggleTemplate = { viewModel.toggleCustomTemplate(it) },
                        onGeneratePrompt = { viewModel.generateCustomPromptFromTopic() },
                        onStart = { viewModel.startDiagnosticInterview() }
                    )
                }

                WizardStep.GENERATING_QUESTIONS -> {
                    LoadingStepIndicator(
                        title = "Generating Diagnostic Questions",
                        subtitle = "${uiState.activeProviderName} is preparing 3-5 assessment questions for '${uiState.topic}'...",
                        onCancel = { viewModel.cancelCurrentGeneration() }
                    )
                }

                WizardStep.ANSWERING_QUESTIONS -> {
                    AnsweringQuestionsContent(
                        questions = uiState.questions,
                        selectedAnswers = uiState.selectedAnswers,
                        customAnswers = uiState.customTextAnswers,
                        errorMessage = uiState.errorMessage,
                        providerName = uiState.activeProviderName,
                        onToggleOption = { qId, opt, isMulti ->
                            viewModel.toggleAnswerOption(qId, opt, isMulti)
                        },
                        onCustomAnswer = { qId, text ->
                            viewModel.setCustomAnswer(qId, text)
                        },
                        onSubmit = { viewModel.generateSyllabus() }
                    )
                }

                WizardStep.GENERATING_SYLLABUS -> {
                    LoadingStepIndicator(
                        title = "Structuring Curriculum",
                        subtitle = "Tailoring modules, prerequisites, and chapters to your goals...",
                        onCancel = { viewModel.cancelCurrentGeneration() }
                    )
                }

                WizardStep.REVIEW_SYLLABUS -> {
                    uiState.generatedSyllabus?.let { syllabus ->
                        ReviewSyllabusContent(
                            syllabus = syllabus,
                            isBusy = uiState.isBusy,
                            onAccept = {
                                viewModel.saveAndStartCourse(onSuccess = onCourseCreated)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun EnterTopicContent(
    topic: String,
    userLevel: String,
    customInstructions: String,
    isCustomInstructionsExpanded: Boolean,
    isGeneratingPrompt: Boolean,
    promptGenerationError: String?,
    errorMessage: String?,
    onTopicChange: (String) -> Unit,
    onLevelChange: (String) -> Unit,
    onCustomInstructionsChange: (String) -> Unit,
    onToggleCustomInstructions: () -> Unit,
    onToggleTemplate: (String) -> Unit,
    onGeneratePrompt: () -> Unit,
    onStart: () -> Unit
) {
    val sampleTopics = listOf(
        "eBPF Kernel Programming",
        "Nutritional Biochemistry",
        "Distributed Systems & Raft Consensus",
        "Transformer Architectures",
        "Quantum Computing & Qiskit"
    )

    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val topicRequester = remember { BringIntoViewRequester() }
    val customPromptRequester = remember { BringIntoViewRequester() }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    val isImeVisible = rememberIsImeVisible()
    LaunchedEffect(isImeVisible, isCustomInstructionsExpanded) {
        if (isImeVisible && isCustomInstructionsExpanded) {
            delay(250)
            customPromptRequester.bringIntoView()
        } else if (isCustomInstructionsExpanded) {
            delay(150)
            customPromptRequester.bringIntoView()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(vertical = spacing.sm)
    ) {
        Text(
            text = "What do you want to master?",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        Text(
            text = "Pick your starting level and subject for a short diagnostic interview.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
            modifier = Modifier.padding(top = spacing.xxs, bottom = spacing.md)
        )

        SectionHeader(
            title = "Difficulty Level",
            infoTitle = "Starting Depth",
            infoText = "Beginner builds from zero assumptions, Intermediate focuses on practical patterns, and Advanced targets proofs and internals."
        )
        Spacer(modifier = Modifier.height(spacing.xs))

        SelectionChips(
            options = listOf(
                SelectionChipOption("BEGINNER", "Beginner"),
                SelectionChipOption("INTERMEDIATE", "Intermediate"),
                SelectionChipOption("ADVANCED", "Advanced")
            ),
            isSelected = { userLevel.equals(it, ignoreCase = true) },
            onSelect = onLevelChange,
            scrollable = true
        )

        Spacer(modifier = Modifier.height(spacing.md))

        AppTextField(
            value = topic,
            onValueChange = onTopicChange,
            label = "Topic or Subject",
            placeholder = "e.g. Molecular Biology, Constitutional Law, Rust Async",
            errorText = errorMessage,
            singleLine = false,
            maxLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(topicRequester)
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) {
                        scope.launch {
                            delay(150)
                            topicRequester.bringIntoView()
                        }
                    }
                }
        )

        Spacer(modifier = Modifier.height(spacing.md))

        SectionHeader(title = "Popular Topics")
        Spacer(modifier = Modifier.height(spacing.xs))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            sampleTopics.forEach { sample ->
                AppChip(
                    label = sample,
                    selected = topic.equals(sample, ignoreCase = true),
                    onClick = { onTopicChange(sample) },
                    showCheckWhenSelected = false
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.md))

        AppCard(
            onClick = onToggleCustomInstructions,
            subtle = true,
            contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xs),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(AppTheme.sizes.iconMd)
                )
                Spacer(modifier = Modifier.width(spacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tutor Persona (Optional)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (customInstructions.isNotBlank()) "Custom rules (${customInstructions.length} chars)" else "Customize tone, style, or focus",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                Icon(
                    imageVector = if (isCustomInstructionsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isCustomInstructionsExpanded) "Collapse" else "Expand",
                    tint = colors.textMuted
                )
            }
        }

        AnimatedVisibility(visible = isCustomInstructionsExpanded) {
            Column(modifier = Modifier.padding(top = spacing.sm)) {
                SectionHeader(title = "Quick Templates")
                Spacer(modifier = Modifier.height(spacing.xs))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    val templates = listOf(
                        "Socratic" to "Act as a rigorous Socratic mentor: prompt me with thought-provoking questions and challenge my assumptions rather than just presenting facts.",
                        "First-Principles" to "Emphasize first-principles derivations, formal mathematical and theoretical proofs, and step-by-step logic.",
                        "Analogies" to "Explain complex concepts through intuitive, vivid real-world analogies before diving into technical details.",
                        "Engineering" to "Ground every concept in practical engineering trade-offs, architecture patterns, and production scenarios.",
                        "3 Takeaways" to "Always conclude each lesson with 3 concise summary takeaways and bulleted key points.",
                        "Self-Test" to "At the end of each chapter, provide 3 multiple-choice self-test questions with detailed answer explanations."
                    )
                    templates.forEach { (label, snippet) ->
                        val isSelected = customInstructions.contains(snippet, ignoreCase = true)
                        AppChip(
                            label = label,
                            selected = isSelected,
                            onClick = { onToggleTemplate(snippet) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(spacing.sm))

                AppTextField(
                    value = customInstructions,
                    onValueChange = onCustomInstructionsChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(customPromptRequester)
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) {
                                scope.launch {
                                    delay(250)
                                    customPromptRequester.bringIntoView()
                                }
                            }
                        },
                    label = "Tutor Instructions",
                    placeholder = "e.g. Derive formulas step-by-step with real-world examples.",
                    singleLine = false,
                    minLines = 3,
                    maxLines = 6,
                    errorText = promptGenerationError
                )

                Spacer(modifier = Modifier.height(spacing.xs))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    AppButton(
                        text = when {
                            isGeneratingPrompt -> "Generating..."
                            customInstructions.isBlank() -> "Generate from Topic"
                            else -> "Polish with AI"
                        },
                        onClick = onGeneratePrompt,
                        enabled = !isGeneratingPrompt,
                        loading = isGeneratingPrompt,
                        leadingIcon = Icons.Default.AutoAwesome,
                        variant = AppButtonVariant.TONAL,
                        compactHeight = true
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.lg))

        AppButton(
            text = "Start Interview",
            onClick = onStart,
            enabled = topic.isNotBlank(),
            leadingIcon = Icons.Default.AutoAwesome,
            variant = AppButtonVariant.PRIMARY,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = spacing.md)
        )

        Spacer(modifier = Modifier.height(140.dp))
    }
}

@Composable
private fun AnsweringQuestionsContent(
    questions: List<DiagnosticQuestion>,
    selectedAnswers: Map<String, List<String>>,
    customAnswers: Map<String, String>,
    errorMessage: String?,
    providerName: String = "AI",
    onToggleOption: (String, String, Boolean) -> Unit,
    onCustomAnswer: (String, String) -> Unit,
    onSubmit: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        contentPadding = PaddingValues(bottom = 160.dp, top = spacing.xs)
    ) {
        item {
            Text(
                text = "Quick Diagnostic",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = "Help $providerName adapt pacing, examples, and technical depth.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                modifier = Modifier.padding(top = spacing.xxs)
            )
        }

        itemsIndexed(questions, key = { index, q -> "${index}_${q.id}" }) { _, q ->
            DiagnosticQuestionCard(
                question = q,
                selected = selectedAnswers[q.id].orEmpty(),
                customText = customAnswers[q.id].orEmpty(),
                onToggle = { opt -> onToggleOption(q.id, opt, q.isMultiSelect) },
                onCustomText = { text -> onCustomAnswer(q.id, text) }
            )
        }

        if (errorMessage != null) {
            item {
                StatusBanner(message = errorMessage, severity = StatusSeverity.ERROR)
            }
        }

        item {
            AppButton(
                text = "Generate Syllabus",
                onClick = onSubmit,
                leadingIcon = Icons.Default.School,
                variant = AppButtonVariant.PRIMARY,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = spacing.xs)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiagnosticQuestionCard(
    question: DiagnosticQuestion,
    selected: List<String>,
    customText: String,
    onToggle: (String) -> Unit,
    onCustomText: (String) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = question.question,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )

        if (question.rationale.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.xxs))
            Text(
                text = question.rationale,
                style = MaterialTheme.typography.bodySmall,
                color = colors.primary
            )
        }

        Spacer(modifier = Modifier.height(spacing.sm))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            question.options.forEach { option ->
                val isChecked = selected.contains(option)
                AppChip(
                    label = option,
                    selected = isChecked,
                    onClick = { onToggle(option) }
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.sm))

        AppTextField(
            value = customText,
            onValueChange = onCustomText,
            placeholder = "Optional notes or specific goals...",
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ReviewSyllabusContent(
    syllabus: SyllabusResponse,
    isBusy: Boolean,
    onAccept: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        contentPadding = PaddingValues(bottom = spacing.xl, top = spacing.xs)
    ) {
        item {
            AppCard(
                containerColor = colors.primarySoft.copy(alpha = 0.28f),
                borderColor = colors.primary.copy(alpha = 0.28f),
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

                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    AppBadge(
                        text = "${syllabus.estimatedTotalHours}h total",
                        color = colors.primary
                    )
                    AppBadge(
                        text = "${syllabus.modules.size} modules • ${syllabus.modules.sumOf { it.chapters.size }} chapters",
                        color = colors.secondary
                    )
                }
            }
        }

        item {
            SectionHeader(title = "Syllabus", count = syllabus.modules.size)
        }

        items(syllabus.modules, key = { it.title }) { module ->
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = module.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = module.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier.padding(top = spacing.xxs, bottom = spacing.sm)
                )

                HorizontalDivider(color = colors.border)
                Spacer(modifier = Modifier.height(spacing.xs))

                module.chapters.forEachIndexed { idx, ch ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = spacing.xxs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}.",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary,
                                modifier = Modifier.width(24.dp)
                            )
                            Column {
                                Text(
                                    text = ch.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = ch.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted,
                                    maxLines = 1
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "${ch.estimatedMinutes}m",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }
        }

        item {
            AppButton(
                text = if (isBusy) "Saving Course..." else "Accept Syllabus & Start",
                onClick = onAccept,
                enabled = !isBusy,
                loading = isBusy,
                leadingIcon = Icons.Default.School,
                variant = AppButtonVariant.PRIMARY,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = spacing.xs)
            )
        }
    }
}

@Composable
private fun LoadingStepIndicator(
    title: String,
    subtitle: String,
    onCancel: (() -> Unit)? = null
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(spacing.lg)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                strokeWidth = 3.5.dp,
                color = colors.primary
            )
            Spacer(modifier = Modifier.height(spacing.md))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted,
                textAlign = TextAlign.Center
            )
            if (onCancel != null) {
                Spacer(modifier = Modifier.height(spacing.md))
                AppButton(
                    text = "Cancel Generation",
                    onClick = onCancel,
                    leadingIcon = Icons.Default.Close,
                    variant = AppButtonVariant.DESTRUCTIVE
                )
            }
        }
    }
}
