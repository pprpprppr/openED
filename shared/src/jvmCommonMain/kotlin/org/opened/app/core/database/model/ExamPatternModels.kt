package org.opened.app.core.database.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import kotlin.math.roundToInt

/**
 * NTA / official CBT question-palette state classification.
 */
enum class QuestionPaletteState(val label: String) {
    NOT_VISITED("Not Visited"),
    NOT_ANSWERED("Not Answered"),
    ANSWERED("Answered"),
    MARKED_FOR_REVIEW("Marked for Review"),
    ANSWERED_AND_MARKED("Answered & Marked")
}

@Serializable
data class ExamSectionConfig(
    val name: String,
    val questionCount: Int,
    val timeLimitMinutes: Int,
    val positiveMarks: Float = 1.0f,
    val negativeMarks: Float = 0.0f,
    val cutoffPercent: Float = 0.0f
) {
    val maxMarks: Float
        get() = (questionCount.coerceAtLeast(0)) * positiveMarks

    val cutoffMarks: Float
        get() = maxMarks * (cutoffPercent.coerceIn(0f, 100f) / 100f)
}

@Serializable
data class ExamPatternConfig(
    val patternId: String,
    val examName: String,
    val examCategory: ExamCategory,
    val description: String = "",
    val defaultPositiveMarks: Float = 1.0f,
    val defaultNegativeMarks: Float = 0.0f,
    val strictSectionTimers: Boolean = false,
    val enforceSectionCutoffs: Boolean = false,
    val useNtaPaletteStates: Boolean = true,
    val overallCutoffPercent: Float = 0.0f,
    val recommendedTotalQuestions: Int = 30,
    val recommendedDurationMinutes: Int = 60,
    val sections: List<ExamSectionConfig> = emptyList()
) {
    val maxMarks: Float
        get() = if (sections.isNotEmpty()) {
            sections.sumOf { it.maxMarks.toDouble() }.toFloat()
        } else {
            recommendedTotalQuestions.coerceAtLeast(1) * defaultPositiveMarks
        }

    fun hasNegativeMarking(): Boolean =
        defaultNegativeMarks > 0f || sections.any { it.negativeMarks > 0f }

    fun encode(): String = ExamPatternCatalog.encodePattern(this)
}

data class SectionScoreSummary(
    val sectionName: String,
    val totalQuestions: Int,
    val attemptedQuestions: Int,
    val correctCount: Int,
    val incorrectCount: Int,
    val rawMarks: Float,
    val maxMarks: Float,
    val cutoffMarks: Float,
    val passedCutoff: Boolean
) {
    val accuracyPercent: Int
        get() = if (totalQuestions > 0) ((correctCount.toFloat() / totalQuestions.toFloat()) * 100f).roundToInt() else 0
}

data class ExamScoreEvaluation(
    val rawMarks: Float,
    val maxMarks: Float,
    val percentage: Int,
    val overallCutoffMarks: Float,
    val passedOverallCutoff: Boolean,
    val passedSectionCutoffs: Boolean,
    val passedCutoffs: Boolean,
    val totalCorrect: Int,
    val totalIncorrect: Int,
    val totalUnattempted: Int,
    val sectionSummaries: List<SectionScoreSummary>
)

object ExamPatternCatalog {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        coerceInputValues = true
    }

    val presets: List<ExamPatternConfig> = listOf(
        ExamPatternConfig(
            patternId = "jee_advanced",
            examName = "JEE Advanced",
            examCategory = ExamCategory.ENTRANCE,
            description = "+4 / -1 marking, 3 PCM sections, 10% subject & 35% aggregate cutoffs, NTA 5-state palette",
            defaultPositiveMarks = 4.0f,
            defaultNegativeMarks = 1.0f,
            strictSectionTimers = false,
            enforceSectionCutoffs = true,
            useNtaPaletteStates = true,
            overallCutoffPercent = 35f,
            recommendedTotalQuestions = 54,
            recommendedDurationMinutes = 180,
            sections = listOf(
                ExamSectionConfig("Physics", 18, 60, positiveMarks = 4.0f, negativeMarks = 1.0f, cutoffPercent = 10f),
                ExamSectionConfig("Chemistry", 18, 60, positiveMarks = 4.0f, negativeMarks = 1.0f, cutoffPercent = 10f),
                ExamSectionConfig("Mathematics", 18, 60, positiveMarks = 4.0f, negativeMarks = 1.0f, cutoffPercent = 10f)
            )
        ),
        ExamPatternConfig(
            patternId = "neet_ug",
            examName = "NEET-UG",
            examCategory = ExamCategory.ENTRANCE,
            description = "+4 / -1 marking, Physics / Chemistry / Biology sections, 50th-percentile benchmark",
            defaultPositiveMarks = 4.0f,
            defaultNegativeMarks = 1.0f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 50f,
            recommendedTotalQuestions = 180,
            recommendedDurationMinutes = 180,
            sections = listOf(
                ExamSectionConfig("Physics", 45, 45, positiveMarks = 4.0f, negativeMarks = 1.0f),
                ExamSectionConfig("Chemistry", 45, 45, positiveMarks = 4.0f, negativeMarks = 1.0f),
                ExamSectionConfig("Biology (Botany & Zoology)", 90, 90, positiveMarks = 4.0f, negativeMarks = 1.0f)
            )
        ),
        ExamPatternConfig(
            patternId = "gate_cse",
            examName = "GATE CSE",
            examCategory = ExamCategory.ENTRANCE,
            description = "1/3rd negative penalty, General Aptitude (+1/-0.33) & Core CS (+2/-0.66), NTA palette",
            defaultPositiveMarks = 2.0f,
            defaultNegativeMarks = 0.67f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 30f,
            recommendedTotalQuestions = 65,
            recommendedDurationMinutes = 180,
            sections = listOf(
                ExamSectionConfig("General Aptitude", 10, 25, positiveMarks = 1.5f, negativeMarks = 0.5f),
                ExamSectionConfig("Engineering Math & Core CS", 55, 155, positiveMarks = 2.0f, negativeMarks = 0.67f)
            )
        ),
        ExamPatternConfig(
            patternId = "cat",
            examName = "CAT",
            examCategory = ExamCategory.ENTRANCE,
            description = "+3 / -1 marking across VARC, DILR & Quantitative Ability with sectional cutoffs",
            defaultPositiveMarks = 3.0f,
            defaultNegativeMarks = 1.0f,
            strictSectionTimers = false,
            enforceSectionCutoffs = true,
            useNtaPaletteStates = true,
            overallCutoffPercent = 40f,
            recommendedTotalQuestions = 66,
            recommendedDurationMinutes = 120,
            sections = listOf(
                ExamSectionConfig("VARC", 24, 40, positiveMarks = 3.0f, negativeMarks = 1.0f, cutoffPercent = 35f),
                ExamSectionConfig("DILR", 20, 40, positiveMarks = 3.0f, negativeMarks = 1.0f, cutoffPercent = 30f),
                ExamSectionConfig("Quantitative Ability", 22, 40, positiveMarks = 3.0f, negativeMarks = 1.0f, cutoffPercent = 35f)
            )
        ),
        ExamPatternConfig(
            patternId = "gre",
            examName = "GRE",
            examCategory = ExamCategory.ENTRANCE,
            description = "+1 / 0 marking (no penalty), Verbal & Quantitative Reasoning sections",
            defaultPositiveMarks = 1.0f,
            defaultNegativeMarks = 0.0f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 0f,
            recommendedTotalQuestions = 54,
            recommendedDurationMinutes = 118,
            sections = listOf(
                ExamSectionConfig("Verbal Reasoning", 27, 41, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Quantitative Reasoning", 27, 47, positiveMarks = 1.0f, negativeMarks = 0.0f)
            )
        ),
        ExamPatternConfig(
            patternId = "mcat",
            examName = "MCAT",
            examCategory = ExamCategory.ENTRANCE,
            description = "No negative marking (+1 / 0), 4 medical sciences sections with section breaks",
            defaultPositiveMarks = 1.0f,
            defaultNegativeMarks = 0.0f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 0f,
            recommendedTotalQuestions = 120,
            recommendedDurationMinutes = 180,
            sections = listOf(
                ExamSectionConfig("Chem & Phys Foundations", 30, 45, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("CARS", 30, 45, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Bio & Biochem Systems", 30, 45, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Psych & Soc Foundations", 30, 45, positiveMarks = 1.0f, negativeMarks = 0.0f)
            )
        ),
        ExamPatternConfig(
            patternId = "upsc_prelims",
            examName = "UPSC Prelims Paper 1",
            examCategory = ExamCategory.COMPETITIVE,
            description = "+2 / -0.66 (1/3rd penalty) across GS subjects with 45% benchmark cutoff",
            defaultPositiveMarks = 2.0f,
            defaultNegativeMarks = 0.66f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 45f,
            recommendedTotalQuestions = 100,
            recommendedDurationMinutes = 120,
            sections = listOf(
                ExamSectionConfig("Polity & Governance", 25, 30, positiveMarks = 2.0f, negativeMarks = 0.66f),
                ExamSectionConfig("Economy & Social Dev", 25, 30, positiveMarks = 2.0f, negativeMarks = 0.66f),
                ExamSectionConfig("History & Geography", 25, 30, positiveMarks = 2.0f, negativeMarks = 0.66f),
                ExamSectionConfig("Environment, Sci-Tech & Current", 25, 30, positiveMarks = 2.0f, negativeMarks = 0.66f)
            )
        ),
        ExamPatternConfig(
            patternId = "ibps_po",
            examName = "IBPS PO",
            examCategory = ExamCategory.COMPETITIVE,
            description = "+1 / -0.25 marking across English, Quantitative Aptitude & Reasoning with sectional cutoffs",
            defaultPositiveMarks = 1.0f,
            defaultNegativeMarks = 0.25f,
            strictSectionTimers = false,
            enforceSectionCutoffs = true,
            useNtaPaletteStates = true,
            overallCutoffPercent = 50f,
            recommendedTotalQuestions = 100,
            recommendedDurationMinutes = 60,
            sections = listOf(
                ExamSectionConfig("English Language", 30, 20, positiveMarks = 1.0f, negativeMarks = 0.25f, cutoffPercent = 30f),
                ExamSectionConfig("Quantitative Aptitude", 35, 20, positiveMarks = 1.0f, negativeMarks = 0.25f, cutoffPercent = 25f),
                ExamSectionConfig("Reasoning Ability", 35, 20, positiveMarks = 1.0f, negativeMarks = 0.25f, cutoffPercent = 25f)
            )
        ),
        ExamPatternConfig(
            patternId = "ssc_cgl",
            examName = "SSC CGL",
            examCategory = ExamCategory.COMPETITIVE,
            description = "+2 / -0.50 marking across 4 CBT sections, shared 60-min timer & NTA palette",
            defaultPositiveMarks = 2.0f,
            defaultNegativeMarks = 0.50f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 55f,
            recommendedTotalQuestions = 100,
            recommendedDurationMinutes = 60,
            sections = listOf(
                ExamSectionConfig("General Intelligence", 25, 15, positiveMarks = 2.0f, negativeMarks = 0.50f),
                ExamSectionConfig("General Awareness", 25, 15, positiveMarks = 2.0f, negativeMarks = 0.50f),
                ExamSectionConfig("Quantitative Aptitude", 25, 15, positiveMarks = 2.0f, negativeMarks = 0.50f),
                ExamSectionConfig("English Comprehension", 25, 15, positiveMarks = 2.0f, negativeMarks = 0.50f)
            )
        ),
        ExamPatternConfig(
            patternId = "state_psc",
            examName = "State PSC",
            examCategory = ExamCategory.COMPETITIVE,
            description = "+2 / -0.66 marking for General Studies & Regional Policy sections",
            defaultPositiveMarks = 2.0f,
            defaultNegativeMarks = 0.66f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 40f,
            recommendedTotalQuestions = 100,
            recommendedDurationMinutes = 120,
            sections = listOf(
                ExamSectionConfig("General Studies", 70, 84, positiveMarks = 2.0f, negativeMarks = 0.66f),
                ExamSectionConfig("CSAT / Analytical Aptitude", 30, 36, positiveMarks = 2.0f, negativeMarks = 0.66f)
            )
        ),
        ExamPatternConfig(
            patternId = "cds",
            examName = "CDS",
            examCategory = ExamCategory.COMPETITIVE,
            description = "1/3rd negative penalty (+1 / -0.33) across English, GK & Elementary Mathematics",
            defaultPositiveMarks = 1.0f,
            defaultNegativeMarks = 0.33f,
            strictSectionTimers = false,
            enforceSectionCutoffs = true,
            useNtaPaletteStates = true,
            overallCutoffPercent = 40f,
            recommendedTotalQuestions = 90,
            recommendedDurationMinutes = 120,
            sections = listOf(
                ExamSectionConfig("English", 30, 40, positiveMarks = 1.0f, negativeMarks = 0.33f, cutoffPercent = 20f),
                ExamSectionConfig("General Knowledge", 30, 40, positiveMarks = 1.0f, negativeMarks = 0.33f, cutoffPercent = 20f),
                ExamSectionConfig("Elementary Mathematics", 30, 40, positiveMarks = 1.0f, negativeMarks = 0.33f, cutoffPercent = 20f)
            )
        ),
        ExamPatternConfig(
            patternId = "aws_saa_c03",
            examName = "AWS SAA-C03",
            examCategory = ExamCategory.CERTIFICATION,
            description = "No negative penalty (+1 / 0), 72% pass threshold across 4 AWS SAA domains",
            defaultPositiveMarks = 1.0f,
            defaultNegativeMarks = 0.0f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 72f,
            recommendedTotalQuestions = 65,
            recommendedDurationMinutes = 130,
            sections = listOf(
                ExamSectionConfig("Secure Architectures", 20, 40, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Resilient Architectures", 17, 34, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("High-Performing Architectures", 15, 30, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Cost-Optimized Architectures", 13, 26, positiveMarks = 1.0f, negativeMarks = 0.0f)
            )
        ),
        ExamPatternConfig(
            patternId = "gcp_pca",
            examName = "Google Cloud PCA",
            examCategory = ExamCategory.CERTIFICATION,
            description = "No negative penalty (+1 / 0), 70% pass cutoff across GCP architecture domains",
            defaultPositiveMarks = 1.0f,
            defaultNegativeMarks = 0.0f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 70f,
            recommendedTotalQuestions = 50,
            recommendedDurationMinutes = 120,
            sections = listOf(
                ExamSectionConfig("Designing Cloud Architecture", 20, 48, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Managing & Provisioning", 15, 36, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Security, Compliance & Reliability", 15, 36, positiveMarks = 1.0f, negativeMarks = 0.0f)
            )
        ),
        ExamPatternConfig(
            patternId = "azure_az_104",
            examName = "Azure AZ-104",
            examCategory = ExamCategory.CERTIFICATION,
            description = "No negative penalty (+1 / 0), 70% passing score across Azure Admin domains",
            defaultPositiveMarks = 1.0f,
            defaultNegativeMarks = 0.0f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 70f,
            recommendedTotalQuestions = 50,
            recommendedDurationMinutes = 100,
            sections = listOf(
                ExamSectionConfig("Identity & Governance", 10, 20, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Storage & Compute", 20, 40, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Networking & Monitoring", 20, 40, positiveMarks = 1.0f, negativeMarks = 0.0f)
            )
        ),
        ExamPatternConfig(
            patternId = "cissp",
            examName = "CISSP",
            examCategory = ExamCategory.CERTIFICATION,
            description = "No negative penalty (+1 / 0), 70% passing cutoff across ISC2 security domains",
            defaultPositiveMarks = 1.0f,
            defaultNegativeMarks = 0.0f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 70f,
            recommendedTotalQuestions = 100,
            recommendedDurationMinutes = 180,
            sections = listOf(
                ExamSectionConfig("Security & Risk Management", 25, 45, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Architecture & IAM", 25, 45, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Network & Assessment", 25, 45, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Security Operations & SDLC", 25, 45, positiveMarks = 1.0f, negativeMarks = 0.0f)
            )
        ),
        ExamPatternConfig(
            patternId = "cka",
            examName = "CKA",
            examCategory = ExamCategory.CERTIFICATION,
            description = "No negative penalty (+1 / 0), 66% pass cutoff across Kubernetes cluster domains",
            defaultPositiveMarks = 1.0f,
            defaultNegativeMarks = 0.0f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 66f,
            recommendedTotalQuestions = 40,
            recommendedDurationMinutes = 120,
            sections = listOf(
                ExamSectionConfig("Cluster Architecture & RBAC", 10, 30, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Workloads, Services & Networking", 16, 48, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Storage & Troubleshooting", 14, 42, positiveMarks = 1.0f, negativeMarks = 0.0f)
            )
        ),
        ExamPatternConfig(
            patternId = "comptia_security_plus",
            examName = "CompTIA Security+",
            examCategory = ExamCategory.CERTIFICATION,
            description = "No negative penalty (+1 / 0), ~83% pass threshold across Security+ domains",
            defaultPositiveMarks = 1.0f,
            defaultNegativeMarks = 0.0f,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true,
            overallCutoffPercent = 83f,
            recommendedTotalQuestions = 90,
            recommendedDurationMinutes = 90,
            sections = listOf(
                ExamSectionConfig("Threats & Vulnerabilities", 30, 30, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Architecture & Operations", 36, 36, positiveMarks = 1.0f, negativeMarks = 0.0f),
                ExamSectionConfig("Program Management & Oversight", 24, 24, positiveMarks = 1.0f, negativeMarks = 0.0f)
            )
        )
    )

    fun presetsForCategory(category: ExamCategory?): List<ExamPatternConfig> {
        return if (category == null) presets else presets.filter { it.examCategory == category }
    }

    fun findById(patternId: String?): ExamPatternConfig? {
        if (patternId.isNullOrBlank()) return null
        return presets.firstOrNull { it.patternId.equals(patternId.trim(), ignoreCase = true) }
    }

    fun findPreset(examName: String?, category: ExamCategory? = null): ExamPatternConfig? {
        val raw = examName?.trim().orEmpty()
        if (raw.isBlank()) return null
        val exact = presets.firstOrNull { it.examName.equals(raw, ignoreCase = true) }
        if (exact != null) return exact
        val candidates = if (category != null) presets.filter { it.examCategory == category } else presets
        return candidates.firstOrNull {
            raw.contains(it.examName, ignoreCase = true) ||
                it.examName.contains(raw, ignoreCase = true) ||
                (it.patternId == "jee_advanced" && raw.contains("jee", ignoreCase = true)) ||
                (it.patternId == "neet_ug" && raw.contains("neet", ignoreCase = true)) ||
                (it.patternId == "gate_cse" && raw.contains("gate", ignoreCase = true)) ||
                (it.patternId == "upsc_prelims" && raw.contains("upsc", ignoreCase = true)) ||
                (it.patternId == "aws_saa_c03" && raw.contains("aws", ignoreCase = true)) ||
                (it.patternId == "gcp_pca" && (raw.contains("gcp", ignoreCase = true) || raw.contains("google cloud", ignoreCase = true))) ||
                (it.patternId == "azure_az_104" && raw.contains("azure", ignoreCase = true)) ||
                (it.patternId == "comptia_security_plus" && raw.contains("security+", ignoreCase = true))
        }
    }

    /**
     * Proportionally scales an exam pattern's sections and section timers so the sum matches
     * [totalQuestions] and [totalTimeMinutes] cleanly using the Largest Remainder Method.
     */
    fun scaleToQuestionCount(
        pattern: ExamPatternConfig,
        totalQuestions: Int,
        totalTimeMinutes: Int
    ): ExamPatternConfig {
        val targetQ = totalQuestions.coerceAtLeast(1)
        val targetTime = totalTimeMinutes.coerceAtLeast(1)
        val baseSections = pattern.sections
        if (baseSections.isEmpty()) {
            return pattern.copy(
                recommendedTotalQuestions = targetQ,
                recommendedDurationMinutes = targetTime
            )
        }

        // If fewer questions than sections, keep only the leading targetQ sections (1 each)
        val activeSections = if (targetQ < baseSections.size) {
            baseSections.take(targetQ)
        } else {
            baseSections
        }

        val totalBaseQ = activeSections.sumOf { it.questionCount.coerceAtLeast(1) }.coerceAtLeast(1)
        val rawQShares = activeSections.map { sec ->
            (sec.questionCount.coerceAtLeast(1).toDouble() / totalBaseQ.toDouble()) * targetQ
        }
        val flooredQ = rawQShares.map { kotlin.math.floor(it).toInt().coerceAtLeast(1) }.toMutableList()
        var currentSumQ = flooredQ.sum()
        // If coercing >= 1 pushed above targetQ, trim from smallest base weight
        while (currentSumQ > targetQ) {
            val idxToTrim = flooredQ.indices.filter { flooredQ[it] > 1 }
                .minByOrNull { rawQShares[it] - flooredQ[it] } ?: break
            flooredQ[idxToTrim] = flooredQ[idxToTrim] - 1
            currentSumQ--
        }
        if (currentSumQ < targetQ) {
            val order = activeSections.indices.sortedByDescending { rawQShares[it] - kotlin.math.floor(rawQShares[it]) }
            var cursor = 0
            while (currentSumQ < targetQ) {
                val idx = order[cursor % order.size]
                flooredQ[idx] = flooredQ[idx] + 1
                currentSumQ++
                cursor++
            }
        }

        val totalBaseTime = activeSections.sumOf { it.timeLimitMinutes.coerceAtLeast(1) }.coerceAtLeast(1)
        val rawTimeShares = activeSections.mapIndexed { idx, sec ->
            if (targetTime >= activeSections.size) {
                (sec.timeLimitMinutes.coerceAtLeast(1).toDouble() / totalBaseTime.toDouble()) * targetTime
            } else {
                (flooredQ[idx].toDouble() / targetQ.toDouble()) * targetTime
            }
        }
        val minPerSec = if (targetTime >= activeSections.size) 1 else 0
        val flooredTime = rawTimeShares.map { kotlin.math.floor(it).toInt().coerceAtLeast(minPerSec) }.toMutableList()
        var currentSumT = flooredTime.sum()
        while (currentSumT > targetTime) {
            val idxToTrim = flooredTime.indices.filter { flooredTime[it] > minPerSec }
                .minByOrNull { rawTimeShares[it] - flooredTime[it] } ?: break
            flooredTime[idxToTrim] = flooredTime[idxToTrim] - 1
            currentSumT--
        }
        if (currentSumT < targetTime) {
            val order = activeSections.indices.sortedByDescending { rawTimeShares[it] - kotlin.math.floor(rawTimeShares[it]) }
            var cursor = 0
            while (currentSumT < targetTime) {
                val idx = order[cursor % order.size]
                flooredTime[idx] = flooredTime[idx] + 1
                currentSumT++
                cursor++
            }
        }

        val scaledSections = activeSections.mapIndexed { idx, sec ->
            sec.copy(
                questionCount = flooredQ[idx],
                timeLimitMinutes = flooredTime[idx]
            )
        }

        return pattern.copy(
            recommendedTotalQuestions = targetQ,
            recommendedDurationMinutes = targetTime,
            sections = scaledSections
        )
    }

    fun encodePattern(pattern: ExamPatternConfig): String = json.encodeToString(pattern)

    fun decodePattern(raw: String?): ExamPatternConfig? {
        if (raw.isNullOrBlank()) return null
        return try {
            json.decodeFromString<ExamPatternConfig>(raw)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Evaluates an attempt across negative marking, sections, and cutoffs consistently
     * for live exam submission, result display, HTML browser runner, and analytics.
     */
    fun evaluateScore(
        test: MockTestEntity,
        questions: List<MockTestQuestionEntity>,
        pattern: ExamPatternConfig? = decodePattern(test.examPatternJson)
    ): ExamScoreEvaluation {
        val defaultPos = pattern?.defaultPositiveMarks ?: 1.0f
        val defaultNeg = pattern?.defaultNegativeMarks ?: 0.0f

        var rawMarks = 0f
        var maxMarks = 0f
        var totalCorrect = 0
        var totalIncorrect = 0
        var totalUnattempted = 0

        data class Accumulator(
            var total: Int = 0,
            var attempted: Int = 0,
            var correct: Int = 0,
            var incorrect: Int = 0,
            var raw: Float = 0f,
            var max: Float = 0f
        )

        val sectionAcc = linkedMapOf<String, Accumulator>()
        for (q in questions) {
            val secName = q.sectionName.ifBlank { "General" }
            val secConfig = pattern?.sections?.firstOrNull { it.name.equals(secName, ignoreCase = true) }
            val pos = if (q.positiveMarks > 0f) q.positiveMarks else (secConfig?.positiveMarks ?: defaultPos)
            val neg = if (test.patternId.isNotBlank() || q.negativeMarks > 0f) q.negativeMarks else (secConfig?.negativeMarks ?: defaultNeg)

            val acc = sectionAcc.getOrPut(secName) { Accumulator() }
            acc.total++
            acc.max += pos
            maxMarks += pos

            if (!q.isAnswered) {
                totalUnattempted++
            } else {
                acc.attempted++
                if (q.isCorrect) {
                    totalCorrect++
                    acc.correct++
                    rawMarks += pos
                    acc.raw += pos
                } else {
                    totalIncorrect++
                    acc.incorrect++
                    rawMarks -= neg
                    acc.raw -= neg
                }
            }
        }

        val overallCutoffPercent = pattern?.overallCutoffPercent ?: 0f
        val overallCutoffMarks = maxMarks * (overallCutoffPercent.coerceIn(0f, 100f) / 100f)
        val passedOverall = overallCutoffPercent <= 0f || rawMarks >= overallCutoffMarks

        val enforceSecCutoffs = pattern?.enforceSectionCutoffs == true
        val sectionSummaries = sectionAcc.map { (secName, acc) ->
            val secConfig = pattern?.sections?.firstOrNull { it.name.equals(secName, ignoreCase = true) }
            val cutoffPct = secConfig?.cutoffPercent ?: 0f
            val cutoffMarks = acc.max * (cutoffPct.coerceIn(0f, 100f) / 100f)
            val secPassed = !enforceSecCutoffs || cutoffPct <= 0f || acc.raw >= cutoffMarks
            SectionScoreSummary(
                sectionName = secName,
                totalQuestions = acc.total,
                attemptedQuestions = acc.attempted,
                correctCount = acc.correct,
                incorrectCount = acc.incorrect,
                rawMarks = acc.raw,
                maxMarks = acc.max,
                cutoffMarks = cutoffMarks,
                passedCutoff = secPassed
            )
        }
        val passedSections = sectionSummaries.all { it.passedCutoff }

        val pct = if (maxMarks > 0f) {
            ((rawMarks.coerceAtLeast(0f) / maxMarks) * 100f).roundToInt().coerceIn(0, 100)
        } else if (questions.isNotEmpty()) {
            ((totalCorrect.toFloat() / questions.size.toFloat()) * 100f).roundToInt()
        } else 0

        return ExamScoreEvaluation(
            rawMarks = rawMarks,
            maxMarks = maxMarks,
            percentage = pct,
            overallCutoffMarks = overallCutoffMarks,
            passedOverallCutoff = passedOverall,
            passedSectionCutoffs = passedSections,
            passedCutoffs = passedOverall && passedSections,
            totalCorrect = totalCorrect,
            totalIncorrect = totalIncorrect,
            totalUnattempted = totalUnattempted,
            sectionSummaries = sectionSummaries
        )
    }

    fun resolvePaletteState(question: MockTestQuestionEntity): QuestionPaletteState {
        return when {
            question.isAnswered && question.isFlagged -> QuestionPaletteState.ANSWERED_AND_MARKED
            !question.isAnswered && question.isFlagged -> QuestionPaletteState.MARKED_FOR_REVIEW
            question.isAnswered -> QuestionPaletteState.ANSWERED
            question.isVisited -> QuestionPaletteState.NOT_ANSWERED
            else -> QuestionPaletteState.NOT_VISITED
        }
    }
}
