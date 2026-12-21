package org.opened.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.ai.AiProvider
import org.opened.app.core.ai.AiProviderModels
import org.opened.app.core.ai.MockTestBatchPlanner
import org.opened.app.core.ai.TutorPersona
import org.opened.app.core.ai.TutorPersonaCategory
import org.opened.app.core.ai.TutorPersonaRegistry
import org.opened.app.core.ai.provider.ModelSelectionMode
import org.opened.app.core.datastore.UserPreferences
import org.opened.app.core.drive.SyncConflictResolution
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.AppTopBar
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.designsystem.SettingsRow
import org.opened.app.ui.designsystem.SettingsToggleRow
import org.opened.app.ui.designsystem.StatusBanner
import org.opened.app.ui.designsystem.StatusSeverity
import org.opened.app.ui.platform.LocalPlatformBackupSection
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.theme.AppDensity
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.AppThemePreset

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = openEdViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatus()
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { err ->
            snackbarHostState.showSnackbar(err)
            viewModel.clearStatus()
        }
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = "Settings",
                subtitle = "${uiState.selectedProvider.displayName} • ${uiState.uiDensity.label} density",
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = spacing.screenHorizontal),
            contentPadding = PaddingValues(top = spacing.md, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)
        ) {
            item(key = "sec_ai_provider") {
                AiProviderSettingsSection(uiState = uiState, viewModel = viewModel)
            }
            item(key = "sec_active_model") {
                ActiveModelSettingsSection(uiState = uiState, viewModel = viewModel)
            }
            item(key = "sec_token_usage") {
                TokenCostTrackerSection(
                    summary = uiState.tokenCostSummary,
                    onClearHistory = viewModel::clearTokenUsageLogs,
                    monthlySpendUsd = uiState.monthlySpendUsd,
                    monthlyBudgetUsd = uiState.monthlyBudgetUsd,
                    onUpdateMonthlyBudget = viewModel::setMonthlyBudgetUsd
                )
            }
            item(key = "sec_tutor_persona") {
                TutorPersonaSettingsSection(uiState = uiState, viewModel = viewModel)
            }
            item(key = "sec_appearance_accessibility") {
                AppearanceAccessibilitySettingsSection(uiState = uiState, viewModel = viewModel)
            }
            item(key = "sec_backup_sync") {
                LocalPlatformBackupSection.current(uiState, viewModel)
            }
            item(key = "sec_updates") {
                CheckForUpdatesCard()
            }
        }
    }

    if (uiState.showGeneratePromptDialog) {
        GeneratePromptDialog(
            uiState = uiState,
            onDraftChange = viewModel::setPromptIdeaDraft,
            onGenerate = viewModel::generateSystemInstructionPrompt,
            onApply = viewModel::applyGeneratedPrompt,
            onDismiss = viewModel::closeGeneratePromptDialog
        )
    }
}

@Composable
fun AiProviderSettingsSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var passwordVisible by remember { mutableStateOf(false) }

    val providerOptions = remember {
        AiProvider.entries.map { provider ->
            SelectionChipOption(
                value = provider,
                label = when (provider) {
                    AiProvider.GEMINI -> "Gemini"
                    AiProvider.CLAUDE -> "Claude"
                    AiProvider.OPENAI -> "OpenAI"
                    AiProvider.CUSTOM -> "Custom"
                }
            )
        }
    }

    val currentEndpoint = if (uiState.selectedProvider == AiProvider.CUSTOM) {
        uiState.customBaseUrl.ifBlank { uiState.selectedProvider.defaultBaseUrl }
    } else {
        uiState.selectedProvider.defaultBaseUrl
    }

    AppCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "AI Engine & API Keys",
            icon = Icons.Default.Key,
            infoText = "API keys are encrypted strictly on this device with AES-256-GCM and sent only to your chosen provider endpoint. Keys are never included in backups."
        )
        Text(
            text = "Encrypted on-device BYOK vault",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(spacing.xs))

        SelectionChips(
            options = providerOptions,
            isSelected = { it == uiState.selectedProvider },
            onSelect = viewModel::selectProvider
        )

        Spacer(modifier = Modifier.height(spacing.xs))

        AppBadge(
            text = currentEndpoint,
            color = colors.primary,
            containerColor = colors.surfaceSubtle
        )

        if (uiState.selectedProvider == AiProvider.CUSTOM) {
            Spacer(modifier = Modifier.height(spacing.sm))
            val presets = remember {
                listOf(
                    SelectionChipOption("https://openrouter.ai/api/v1", "OpenRouter", Icons.Default.Public),
                    SelectionChipOption("https://api.groq.com/openai/v1", "Groq", Icons.Default.Bolt),
                    SelectionChipOption("http://localhost:11434/v1", "Ollama", Icons.Default.Terminal)
                )
            }
            SelectionChips(
                options = presets,
                isSelected = { it == uiState.customBaseUrl },
                onSelect = viewModel::selectCustomPreset
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppTextField(
                    value = uiState.customBaseUrl,
                    onValueChange = viewModel::setCustomBaseUrlInput,
                    label = "Base URL",
                    placeholder = "http://localhost:11434/v1",
                    modifier = Modifier.weight(1f)
                )
                AppButton(
                    text = "Save",
                    onClick = viewModel::saveCustomBaseUrl,
                    variant = AppButtonVariant.TONAL
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.sm))

        val keyPlaceholder = when (uiState.selectedProvider) {
            AiProvider.GEMINI -> "AIzaSy..."
            AiProvider.CLAUDE -> "sk-ant-..."
            AiProvider.OPENAI -> "sk-..."
            AiProvider.CUSTOM -> "Optional for local Ollama"
        }

        AppTextField(
            value = uiState.apiKey,
            onValueChange = viewModel::setApiKeyInput,
            label = "${uiState.selectedProvider.displayName} API Key",
            placeholder = keyPlaceholder,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingContent = {
                AppIconButton(
                    icon = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (passwordVisible) "Hide key" else "Show key",
                    onClick = { passwordVisible = !passwordVisible },
                    tint = colors.textMuted
                )
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppButton(
                text = "Clear",
                onClick = viewModel::clearApiKey,
                variant = AppButtonVariant.DESTRUCTIVE,
                enabled = uiState.hasApiKey || uiState.apiKey.isNotBlank()
            )
            AppButton(
                text = "Save",
                onClick = viewModel::saveApiKey,
                variant = AppButtonVariant.PRIMARY,
                enabled = uiState.apiKey.isNotBlank()
            )
            AppButton(
                text = if (uiState.isTestingConnection) "Testing..." else "Test",
                onClick = viewModel::testConnection,
                variant = AppButtonVariant.OUTLINED,
                loading = uiState.isTestingConnection,
                leadingIcon = Icons.Default.Bolt,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun ActiveModelSettingsSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var modelFilterQuery by remember { mutableStateOf("") }

    val modeOptions = remember {
        ModelSelectionMode.entries.map { SelectionChipOption(it, it.displayName) }
    }

    val filteredModels = remember(uiState.availableModels, modelFilterQuery) {
        if (modelFilterQuery.isBlank()) uiState.availableModels
        else {
            val q = modelFilterQuery.trim()
            uiState.availableModels.filter { model ->
                model.contains(q, ignoreCase = true) ||
                    AiProviderModels.getModelDescription(model).contains(q, ignoreCase = true)
            }
        }
    }

    var customTokensInput by remember(uiState.maxOutputTokensOverride) {
        mutableStateOf(
            if (uiState.maxOutputTokensOverride > 0) uiState.maxOutputTokensOverride.toString() else ""
        )
    }
    val plannedBatchSize = MockTestBatchPlanner.maxBatchSizeForOutputTokens(uiState.effectiveModelMaxOutputTokens)
    val tokenPresetOptions = remember {
        listOf(0, 4096, 8192, 16384, 32768, 65536).map { cap ->
            SelectionChipOption(cap, if (cap == 0) "Auto" else cap.toString())
        }
    }

    AppCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Active Model & Limits",
            icon = Icons.Default.SmartToy,
            iconTint = colors.secondary,
            infoText = "Choose a routing strategy or pin an exact model ID. Output token limits control how many mock-test questions are batched per request.",
            action = {
                AppButton(
                    text = if (uiState.isSyncingModels) "Syncing" else "Sync",
                    onClick = viewModel::syncLiveModels,
                    variant = AppButtonVariant.TONAL,
                    leadingIcon = Icons.Default.Refresh,
                    loading = uiState.isSyncingModels,
                    compactHeight = true
                )
            }
        )

        SelectionChips(
            options = modeOptions,
            isSelected = { it == uiState.selectionMode },
            onSelect = viewModel::selectSelectionMode,
            scrollable = true
        )

        Text(
            text = uiState.selectionMode.description,
            style = MaterialTheme.typography.bodySmall,
            color = colors.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(spacing.sm))

        AppTextField(
            value = modelFilterQuery,
            onValueChange = { modelFilterQuery = it },
            placeholder = "Filter models (flash, claude, gpt, llama)...",
            leadingIcon = Icons.Default.Search,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(spacing.sm))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp, max = 230.dp),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, colors.border),
            color = colors.surfaceSubtle
        ) {
            if (filteredModels.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(spacing.md),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (modelFilterQuery.isNotBlank()) "No models matching \"$modelFilterQuery\"" else "No models available. Tap Sync above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(spacing.xs)
                ) {
                    items(filteredModels, key = { it }) { model ->
                        val isSelected = uiState.selectedModel == model
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AppTheme.sizes.minTouchTarget)
                                .clip(MaterialTheme.shapes.small)
                                .clickable { viewModel.selectModel(model) }
                                .padding(horizontal = spacing.xs, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { viewModel.selectModel(model) }
                            )
                            Spacer(modifier = Modifier.width(spacing.xs))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = model,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) colors.primary else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val desc = AiProviderModels.getModelDescription(model)
                                if (desc.isNotEmpty()) {
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppTextField(
                value = uiState.customModelInput,
                onValueChange = viewModel::setCustomModelInput,
                label = "Custom Model ID",
                placeholder = "e.g. gemini-3.8-flash",
                modifier = Modifier.weight(1f)
            )
            AppButton(
                text = "Set",
                onClick = viewModel::applyCustomModel,
                enabled = uiState.customModelInput.isNotBlank()
            )
        }

        Spacer(modifier = Modifier.height(spacing.sm))
        HorizontalDivider(thickness = 1.dp, color = colors.border)
        Spacer(modifier = Modifier.height(spacing.sm))

        SectionHeader(
            title = "Max Output Tokens",
            infoText = "Overrides the model's default output token budget. Higher budgets fit more mock-test questions per AI request."
        )
        Text(
            text = "Effective: ${uiState.effectiveModelMaxOutputTokens} tokens (~$plannedBatchSize Qs/batch)",
            style = MaterialTheme.typography.labelSmall,
            color = colors.primary
        )

        SelectionChips(
            options = tokenPresetOptions,
            isSelected = { it == uiState.maxOutputTokensOverride },
            onSelect = viewModel::setMaxOutputTokensOverride,
            scrollable = true
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppTextField(
                value = customTokensInput,
                onValueChange = { raw -> customTokensInput = raw.filter { it.isDigit() }.take(6) },
                label = "Custom Token Cap",
                placeholder = "Blank = Auto",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            AppButton(
                text = "Apply",
                onClick = { viewModel.setMaxOutputTokensOverride(customTokensInput.toIntOrNull() ?: 0) }
            )
        }
    }
}

@Composable
fun TutorPersonaSettingsSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var selectedCategory by remember { mutableStateOf(TutorPersonaCategory.ALL) }

    val categoryOptions = remember {
        TutorPersonaCategory.entries.map { cat ->
            SelectionChipOption(cat, cat.displayName, personaCategoryIcon(cat))
        }
    }
    val personasInCategory = remember(selectedCategory) {
        TutorPersonaRegistry.getByCategory(selectedCategory)
    }
    val personaOptions = remember(personasInCategory) {
        personasInCategory.map { persona ->
            SelectionChipOption(persona, persona.title, personaVectorIcon(persona))
        }
    }
    val templates = remember {
        listOf(
            "3 Takeaways" to "Always conclude each lesson with 3 concise summary takeaways and bulleted key points.",
            "Self-Test Quiz" to "At the end of each chapter, provide 3 multiple-choice self-test questions with detailed answer explanations.",
            "Case Studies" to "Ground every conceptual theory in an authentic real-world case study or empirical experiment.",
            "Socratic Inquirer" to "Include thought-provoking Socratic reflection questions throughout to stimulate critical thinking.",
            "Step-by-Step Proofs" to "Derive equations and workflows step-by-step with clear theoretical justification before every formula.",
            "Analogy-Driven" to "Explain abstract concepts using relatable everyday analogies before technical formalisms."
        )
    }
    val templateOptions = remember(templates) {
        templates.map { (label, snippet) -> SelectionChipOption(snippet, label) }
    }

    AppCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Tutor Persona & Instructions",
            icon = Icons.Default.Psychology,
            infoText = "Choose a discipline persona or blend custom formatting rules into your AI tutor's system prompt.",
            action = if (uiState.customSystemInstructions.isNotBlank()) {
                { AppBadge(text = "Active", color = colors.primary) }
            } else null
        )
        Text(
            text = "Tailor teaching voice and lesson structure",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(spacing.xs))

        SelectionChips(
            options = categoryOptions,
            isSelected = { it == selectedCategory },
            onSelect = { selectedCategory = it },
            scrollable = true,
            showCheckWhenSelected = false
        )

        SelectionChips(
            options = personaOptions,
            isSelected = { persona ->
                if (persona.instruction.isBlank()) {
                    uiState.customSystemInstructions.isNotBlank() &&
                        TutorPersonaRegistry.ALL_PERSONAS.none {
                            it.instruction.isNotBlank() && uiState.customSystemInstructions.contains(it.instruction.take(40), ignoreCase = true)
                        }
                } else {
                    uiState.customSystemInstructions.contains(persona.instruction.take(40), ignoreCase = true)
                }
            },
            onSelect = { persona ->
                if (persona.instruction.isNotBlank()) {
                    viewModel.setCustomSystemInstructions(persona.instruction)
                    viewModel.saveCustomSystemInstructions()
                }
            },
            scrollable = true
        )

        Spacer(modifier = Modifier.height(spacing.xs))
        HorizontalDivider(thickness = 1.dp, color = colors.border)
        Spacer(modifier = Modifier.height(spacing.sm))

        SectionHeader(title = "Quick Rule Templates")

        SelectionChips(
            options = templateOptions,
            isSelected = { snippet -> uiState.customSystemInstructions.contains(snippet, ignoreCase = true) },
            onSelect = viewModel::toggleCustomTemplate
        )

        Spacer(modifier = Modifier.height(spacing.xs))

        AppTextField(
            value = uiState.customSystemInstructions,
            onValueChange = viewModel::setCustomSystemInstructions,
            label = "Custom Instructions",
            placeholder = "Add personalized teaching rules or structure...",
            singleLine = false,
            minLines = 3,
            maxLines = 6,
            showClearButton = false,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppButton(
                text = "Generate",
                onClick = { viewModel.openGeneratePromptDialog() },
                variant = AppButtonVariant.TONAL,
                leadingIcon = Icons.Default.AutoAwesome
            )
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                if (uiState.customSystemInstructions.isNotBlank()) {
                    AppButton(
                        text = "Clear",
                        onClick = viewModel::clearCustomSystemInstructions,
                        variant = AppButtonVariant.OUTLINED
                    )
                }
                AppButton(
                    text = "Save",
                    onClick = viewModel::saveCustomSystemInstructions,
                    variant = AppButtonVariant.PRIMARY
                )
            }
        }
    }
}

@Composable
fun AppearanceAccessibilitySettingsSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
    topSlot: (@Composable () -> Unit)? = null
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val densityOptions = remember {
        AppDensity.entries.map { SelectionChipOption(it, it.label) }
    }
    val themePresetOptions = remember {
        AppThemePreset.entries.map { preset ->
            val tag = when {
                preset == AppThemePreset.SYSTEM -> preset.label
                preset.isBorderlessDefault && preset.isDarkOverride == true -> "${preset.label} (Dark Borderless)"
                preset.isBorderlessDefault && preset.isDarkOverride == false -> "${preset.label} (Light Borderless)"
                else -> preset.label
            }
            SelectionChipOption(preset, tag)
        }
    }
    val languageOptions = remember {
        UserPreferences.SUPPORTED_LANGUAGES.map { SelectionChipOption(it, it) }
    }

    AppCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Appearance & Accessibility",
            icon = Icons.Default.Palette,
            infoText = "Choose light, dark, or 2026 borderless themes, adjust density, language, high contrast, and motion."
        )

        if (topSlot != null) {
            Spacer(modifier = Modifier.height(spacing.xs))
            topSlot()
            Spacer(modifier = Modifier.height(spacing.sm))
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Spacer(modifier = Modifier.height(spacing.sm))
        } else {
            Spacer(modifier = Modifier.height(spacing.xs))
            SectionHeader(
                title = "Theme & Style",
                infoText = "Pick System, Classic, or 2026 tonal borderless dark & light themes."
            )
            SelectionChips(
                options = themePresetOptions,
                isSelected = { it == uiState.themePreset },
                onSelect = viewModel::setThemePreset,
                scrollable = true
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Spacer(modifier = Modifier.height(spacing.sm))
        }

        SettingsToggleRow(
            title = "Borderless Layout Mode",
            subtitle = "Replace card & chip outlines with 2026 tonal surface layering",
            checked = uiState.borderlessEnabled,
            onCheckedChange = viewModel::setBorderlessEnabled
        )

        Spacer(modifier = Modifier.height(spacing.xs))
        HorizontalDivider(thickness = 1.dp, color = colors.border)
        Spacer(modifier = Modifier.height(spacing.sm))

        SectionHeader(
            title = "Layout Density",
            infoText = "Compact fits more content per screen with tighter padding while keeping 48dp touch targets. Comfortable adds breathing room."
        )
        SelectionChips(
            options = densityOptions,
            isSelected = { it == uiState.uiDensity },
            onSelect = viewModel::setUiDensity
        )

        Spacer(modifier = Modifier.height(spacing.sm))
        HorizontalDivider(thickness = 1.dp, color = colors.border)
        Spacer(modifier = Modifier.height(spacing.sm))

        SectionHeader(
            title = "Teaching Language",
            icon = Icons.Default.Language
        )
        SelectionChips(
            options = languageOptions,
            isSelected = { uiState.learningLanguage.equals(it, ignoreCase = true) },
            onSelect = viewModel::setLearningLanguage,
            scrollable = true
        )

        Spacer(modifier = Modifier.height(spacing.xs))

        SettingsToggleRow(
            title = "Bilingual Technical Terms",
            subtitle = "Pair native terms with English domain terms",
            checked = uiState.bilingualTerminologyEnabled,
            onCheckedChange = viewModel::setBilingualTerminologyEnabled
        )
        SettingsToggleRow(
            title = "High-Contrast Palette",
            subtitle = "WCAG AAA contrast and stronger borders",
            checked = uiState.highContrastEnabled,
            onCheckedChange = viewModel::setHighContrastEnabled
        )
        SettingsToggleRow(
            title = "Reduced Motion",
            subtitle = "Minimize animations and transitions",
            checked = uiState.reducedMotionEnabled,
            onCheckedChange = viewModel::setReducedMotionEnabled
        )
    }
}

@Composable
fun RestoreConflictDialog(
    onDismiss: () -> Unit,
    onConfirm: (SyncConflictResolution) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var selectedResolution by remember { mutableStateOf(SyncConflictResolution.MERGE_LOCAL) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Restore, contentDescription = null, tint = colors.primary)
                Spacer(modifier = Modifier.width(spacing.sm))
                Text("Restore Backup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(
                    text = "Choose how to apply this backup archive:",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )

                AppCard(
                    onClick = { selectedResolution = SyncConflictResolution.MERGE_LOCAL },
                    selected = selectedResolution == SyncConflictResolution.MERGE_LOCAL,
                    contentPadding = PaddingValues(spacing.sm)
                ) {
                    Text(
                        text = "Merge with Local (Recommended)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Keeps existing courses and adds new items from backup.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }

                AppCard(
                    onClick = { selectedResolution = SyncConflictResolution.OVERWRITE_LOCAL },
                    selected = selectedResolution == SyncConflictResolution.OVERWRITE_LOCAL,
                    borderColor = if (selectedResolution == SyncConflictResolution.OVERWRITE_LOCAL) colors.danger else colors.border,
                    contentPadding = PaddingValues(spacing.sm)
                ) {
                    Text(
                        text = "Overwrite Local Database",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.danger
                    )
                    Text(
                        text = "Replaces all local data with the backup snapshot.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }
        },
        confirmButton = {
            AppButton(
                text = "Restore",
                onClick = { onConfirm(selectedResolution) }
            )
        },
        dismissButton = {
            AppButton(
                text = "Cancel",
                onClick = onDismiss,
                variant = AppButtonVariant.GHOST
            )
        }
    )
}

@Composable
fun GeneratePromptDialog(
    uiState: SettingsUiState,
    onDraftChange: (String) -> Unit,
    onGenerate: () -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val inspirations = remember {
        listOf(
            SelectionChipOption("Focus on high-yield exam concepts with active recall and practice problems.", "Exam Prep"),
            SelectionChipOption("Derive key formulas from first principles with theoretical rigor.", "First-Principles"),
            SelectionChipOption("Use intuitive everyday analogies and avoid unnecessary jargon.", "Analogies"),
            SelectionChipOption("Provide real-world code examples, architecture trade-offs, and debugging patterns.", "Systems & Code")
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = colors.primary)
                Spacer(modifier = Modifier.width(spacing.sm))
                Column {
                    Text("Prompt Architect", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Craft custom AI mentor rules", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                SelectionChips(
                    options = inspirations,
                    isSelected = { uiState.promptIdeaDraft.contains(it, ignoreCase = true) },
                    onSelect = { snippet ->
                        val current = uiState.promptIdeaDraft.trim()
                        val updated = if (current.contains(snippet, ignoreCase = true)) {
                            current.replace(snippet, "").lines().filter { it.isNotBlank() }.joinToString(" ").trim()
                        } else {
                            if (current.isBlank()) snippet else "$current $snippet"
                        }
                        onDraftChange(updated)
                    }
                )

                AppTextField(
                    value = uiState.promptIdeaDraft,
                    onValueChange = onDraftChange,
                    label = "Learning Goals / Style",
                    placeholder = "Describe goals, exam focus, or teaching style...",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    showClearButton = false,
                    modifier = Modifier.fillMaxWidth()
                )

                if (uiState.promptGenerationError != null) {
                    StatusBanner(
                        message = uiState.promptGenerationError,
                        severity = StatusSeverity.ERROR
                    )
                }

                uiState.generatedPromptPreview?.let { preview ->
                    AppCard(subtle = true, contentPadding = PaddingValues(spacing.sm)) {
                        SectionHeader(title = "Preview")
                        Spacer(modifier = Modifier.height(spacing.xs))
                        Text(preview, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                if (uiState.generatedPromptPreview != null) {
                    AppButton(
                        text = "Retry",
                        onClick = onGenerate,
                        variant = AppButtonVariant.OUTLINED,
                        enabled = !uiState.isGeneratingPrompt
                    )
                    AppButton(
                        text = "Apply",
                        onClick = onApply,
                        leadingIcon = Icons.Default.Check
                    )
                } else {
                    AppButton(
                        text = if (uiState.isGeneratingPrompt) "Generating..." else "Generate",
                        onClick = onGenerate,
                        loading = uiState.isGeneratingPrompt,
                        leadingIcon = Icons.Default.AutoAwesome
                    )
                }
            }
        },
        dismissButton = {
            AppButton(
                text = "Close",
                onClick = onDismiss,
                variant = AppButtonVariant.GHOST
            )
        }
    )
}

private fun personaCategoryIcon(category: TutorPersonaCategory): ImageVector = when (category) {
    TutorPersonaCategory.ALL -> Icons.Default.AutoAwesome
    TutorPersonaCategory.STEM -> Icons.Default.Science
    TutorPersonaCategory.HUMANITIES_SOCIAL -> Icons.Default.AccountBalance
    TutorPersonaCategory.FOUNDATIONAL -> Icons.Default.Explore
}

private fun personaVectorIcon(persona: TutorPersona): ImageVector = when (persona.id) {
    "BIOLOGY" -> Icons.Default.Biotech
    "HISTORY" -> Icons.Default.HistoryEdu
    "POLITICS" -> Icons.Default.AccountBalance
    "CHEMISTRY" -> Icons.Default.Science
    "PHYSICS" -> Icons.Default.Bolt
    "MATHEMATICS" -> Icons.Default.Calculate
    "COMPUTER_SCIENCE" -> Icons.Default.Code
    "ECONOMICS" -> Icons.AutoMirrored.Filled.TrendingUp
    "PSYCHOLOGY" -> Icons.Default.Psychology
    "PHILOSOPHY" -> Icons.AutoMirrored.Filled.MenuBook
    "BEGINNER" -> Icons.Default.RocketLaunch
    "CUSTOM" -> Icons.Default.Tune
    else -> Icons.Default.AutoAwesome
}
