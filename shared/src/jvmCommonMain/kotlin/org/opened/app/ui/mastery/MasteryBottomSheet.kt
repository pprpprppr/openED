package org.opened.app.ui.mastery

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.ai.FeynmanEvaluationResponse
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.StatusBanner
import org.opened.app.ui.designsystem.StatusSeverity
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MasteryBottomSheet(
    chapterId: String,
    onDismiss: () -> Unit,
    viewModel: MasteryViewModel = openEdViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors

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
        ) {
            Row(
                modifier = Modifier.padding(horizontal = spacing.screenHorizontal, vertical = spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Default.School,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(AppTheme.sizes.iconMd)
                )
                Text(
                    text = "Test Mastery",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }

            Spacer(Modifier.height(spacing.xs))

            TabRow(
                selectedTabIndex = state.selectedTabIndex,
                containerColor = colors.surface
            ) {
                Tab(
                    selected = state.selectedTabIndex == 0,
                    onClick = { viewModel.selectTab(0) },
                    icon = { Icon(Icons.Default.Quiz, null, modifier = Modifier.size(AppTheme.sizes.iconSm)) },
                    text = { Text("Adaptive Quiz") }
                )
                Tab(
                    selected = state.selectedTabIndex == 1,
                    onClick = { viewModel.selectTab(1) },
                    icon = { Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(AppTheme.sizes.iconSm)) },
                    text = { Text("Feynman Mode") }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(spacing.screenHorizontal)
            ) {
                when (state.selectedTabIndex) {
                    0 -> QuizTab(state = state, chapterId = chapterId, viewModel = viewModel)
                    1 -> FeynmanTab(state = state, chapterId = chapterId, viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
private fun QuizTab(state: MasteryUiState, chapterId: String, viewModel: MasteryViewModel) {
    val quiz = state.quizResult
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors

    when {
        state.quizLoading -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.xl),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = colors.primary)
                    Spacer(Modifier.height(spacing.sm))
                    Text(
                        text = "Generating quiz...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
                }
            }
        }

        quiz == null -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Generate 5 scenario-based questions tailored to this chapter.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
                state.errorMessage?.let {
                    Spacer(Modifier.height(spacing.sm))
                    StatusBanner(message = it, severity = StatusSeverity.ERROR)
                }
                Spacer(Modifier.height(spacing.lg))
                AppButton(
                    text = "Generate Quiz",
                    onClick = { viewModel.generateQuiz(chapterId) },
                    leadingIcon = Icons.Default.AutoAwesome,
                    variant = AppButtonVariant.PRIMARY,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        else -> {
            quiz.questions.forEachIndexed { qi, question ->
                Text(
                    text = "Q${qi + 1}: ${question.question}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(spacing.sm))

                question.options.forEachIndexed { oi, option ->
                    val isSelected = state.quizAnswers[qi] == oi
                    val isCorrect = oi == question.correctIndex
                    val containerColor = when {
                        !state.quizSubmitted && isSelected -> colors.primarySoft.copy(alpha = 0.45f)
                        state.quizSubmitted && isCorrect -> colors.success.copy(alpha = 0.14f)
                        state.quizSubmitted && isSelected && !isCorrect -> colors.danger.copy(alpha = 0.14f)
                        else -> colors.surfaceSubtle
                    }
                    val borderColor = when {
                        !state.quizSubmitted && isSelected -> colors.primary
                        state.quizSubmitted && isCorrect -> colors.success
                        state.quizSubmitted && isSelected && !isCorrect -> colors.danger
                        else -> colors.border
                    }

                    AppCard(
                        onClick = if (!state.quizSubmitted) {
                            { viewModel.answerQuestion(qi, oi) }
                        } else {
                            null
                        },
                        selected = !state.quizSubmitted && isSelected,
                        containerColor = containerColor,
                        borderColor = borderColor,
                        contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = AppTheme.sizes.minTouchTarget)
                    ) {
                        Text(
                            text = "${('A' + oi)}. $option",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                    Spacer(Modifier.height(spacing.xs))
                }

                if (state.quizSubmitted) {
                    AppCard(
                        containerColor = colors.success.copy(alpha = 0.10f),
                        borderColor = colors.success.copy(alpha = 0.35f),
                        contentPadding = PaddingValues(spacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = colors.success,
                                modifier = Modifier.size(AppTheme.sizes.iconSm)
                            )
                            Text(
                                text = question.explanation,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(spacing.md))
                HorizontalDivider(color = colors.border)
                Spacer(Modifier.height(spacing.md))
            }

            if (!state.quizSubmitted) {
                AppButton(
                    text = "Submit Quiz",
                    onClick = { viewModel.submitQuiz(chapterId) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = state.quizAnswers.size == quiz.questions.size,
                    variant = AppButtonVariant.PRIMARY
                )
            } else {
                AppCard(
                    containerColor = colors.primarySoft.copy(alpha = 0.45f),
                    borderColor = colors.primary.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Your Score: ${state.quizScore}%",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                }
                Spacer(Modifier.height(spacing.sm))
                AppButton(
                    text = "Retake Quiz",
                    onClick = { viewModel.generateQuiz(chapterId) },
                    variant = AppButtonVariant.TONAL,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun FeynmanTab(state: MasteryUiState, chapterId: String, viewModel: MasteryViewModel) {
    val result = state.feynmanResult
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors

    if (result == null) {
        Column {
            Text(
                text = "Explain the core concept of this chapter in your own words, as if teaching a beginner.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted
            )
            Spacer(Modifier.height(spacing.md))
            AppTextField(
                value = state.feynmanText,
                onValueChange = viewModel::updateFeynmanText,
                modifier = Modifier.fillMaxWidth(),
                label = "Your Explanation",
                placeholder = "Write your explanation here...",
                singleLine = false,
                minLines = 5,
                maxLines = 8
            )
            state.errorMessage?.let {
                Spacer(Modifier.height(spacing.sm))
                StatusBanner(message = it, severity = StatusSeverity.ERROR)
            }
            Spacer(Modifier.height(spacing.md))
            AppButton(
                text = if (state.feynmanLoading) "Evaluating..." else "Evaluate Explanation",
                onClick = { viewModel.evaluateFeynman(chapterId) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.feynmanLoading && state.feynmanText.isNotBlank(),
                loading = state.feynmanLoading,
                leadingIcon = Icons.Default.AutoAwesome,
                variant = AppButtonVariant.PRIMARY
            )
        }
    } else {
        FeynmanResultCard(
            result = result,
            onTryAgain = {
                viewModel.updateFeynmanText("")
                viewModel.clearError()
            }
        )
    }
}

@Composable
private fun FeynmanResultCard(result: FeynmanEvaluationResponse, onTryAgain: () -> Unit) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val scoreColor = when {
        result.score >= 80 -> colors.success
        result.score >= 60 -> colors.warning
        else -> colors.danger
    }

    Column {
        AppCard(
            containerColor = scoreColor.copy(alpha = 0.12f),
            borderColor = scoreColor.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Mastery Score",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted
                )
                Text(
                    text = "${result.score}/100",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = scoreColor
                )
            }
        }

        if (result.whatYouGotRight.isNotEmpty()) {
            Spacer(Modifier.height(spacing.md))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = colors.success,
                    modifier = Modifier.size(AppTheme.sizes.iconSm)
                )
                Text(
                    text = "What you got right",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.success
                )
            }
            Spacer(Modifier.height(spacing.xs))
            result.whatYouGotRight.forEach { item ->
                Text(
                    text = "• $item",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
            }
        }

        if (result.missingConcepts.isNotEmpty()) {
            Spacer(Modifier.height(spacing.md))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = colors.warning,
                    modifier = Modifier.size(AppTheme.sizes.iconSm)
                )
                Text(
                    text = "Missing concepts",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.warning
                )
            }
            Spacer(Modifier.height(spacing.xs))
            result.missingConcepts.forEach { item ->
                Text(
                    text = "• $item",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
            }
        }

        if (result.refinedExplanation.isNotBlank()) {
            Spacer(Modifier.height(spacing.md))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(AppTheme.sizes.iconSm)
                )
                Text(
                    text = "Refined Explanation",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }
            Spacer(Modifier.height(spacing.xs))
            AppCard(
                subtle = true,
                contentPadding = PaddingValues(spacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = result.refinedExplanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }
        }

        Spacer(Modifier.height(spacing.lg))
        AppButton(
            text = "Try Again",
            onClick = onTryAgain,
            variant = AppButtonVariant.TONAL,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
