package org.opened.app.core.database.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import kotlinx.serialization.Serializable

@Serializable
enum class CodePrepCategory(val displayName: String, val shortLabel: String) {
    LANGUAGES("Programming Languages", "Languages"),
    YAML_CICD("YAML & CI/CD Pipelines", "YAML & CI/CD"),
    KUBERNETES("Kubernetes Configs", "Kubernetes"),
    TERRAFORM_IAC("Terraform & IaC (HCL)", "Terraform"),
    CONTAINERS_OPS("Containers, Nginx & Ops", "Containers & Ops"),
    SQL_DATA("SQL & Data Modeling", "SQL"),
    GENERAL_ENGINEERING("Engineering & Scripts", "General");

    companion object {
        fun fromId(raw: String?): CodePrepCategory {
            return entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.shortLabel.equals(raw, ignoreCase = true)
            } ?: LANGUAGES
        }
    }
}

@Serializable
enum class CodePrepChallengeMode(val label: String, val shortTag: String) {
    COMPLETE_CODE("Complete Partial Code", "Complete"),
    FIX_BUG("Debug & Fix Code", "Fix Bug"),
    WRITE_FROM_SCRATCH("Write from Scratch", "Write");

    companion object {
        fun fromId(raw: String?): CodePrepChallengeMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WRITE_FROM_SCRATCH
        }
    }
}

@Serializable
enum class CodePrepModeMix(val label: String) {
    MIXED("Mixed (Complete + Fix + Write)"),
    COMPLETE_ONLY("Mostly Complete Partial Code"),
    FIX_ONLY("Debug & Fix Configs/Code"),
    WRITE_ONLY("Write from Scratch");

    companion object {
        fun fromId(raw: String?): CodePrepModeMix {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MIXED
        }
    }
}

@Serializable
enum class CodePrepSessionStatus {
    NOT_STARTED,
    GENERATING,
    PARTIAL,
    IN_PROGRESS,
    COMPLETED;

    companion object {
        fun fromId(raw: String?): CodePrepSessionStatus {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NOT_STARTED
        }
    }
}

@Serializable
enum class CodePrepValidationStatus {
    UNANSWERED,
    PASSED,
    FAILED,
    ASSISTED;

    companion object {
        fun fromId(raw: String?): CodePrepValidationStatus {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNANSWERED
        }
    }
}

@Serializable
@Entity(
    tableName = "code_prep_sets",
    indices = [
        Index(value = ["pathId"]),
        Index(value = ["category"]),
        Index(value = ["createdAt"])
    ]
)
data class CodePrepSetEntity(
    @PrimaryKey
    val id: String,
    val pathId: String? = null,
    val title: String,
    val category: CodePrepCategory = CodePrepCategory.LANGUAGES,
    val topicLabel: String,
    val language: String,
    val difficulty: String = "INTERMEDIATE",
    val modeMix: CodePrepModeMix = CodePrepModeMix.MIXED,
    val totalQuestions: Int = 6,
    val status: CodePrepSessionStatus = CodePrepSessionStatus.NOT_STARTED,
    val passedCount: Int = 0,
    val scorePercentage: Int = 0,
    val timeSpentSeconds: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L
)

@Serializable
@Entity(
    tableName = "code_prep_questions",
    foreignKeys = [
        ForeignKey(
            entity = CodePrepSetEntity::class,
            parentColumns = ["id"],
            childColumns = ["setId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["setId"]),
        Index(value = ["setId", "questionIndex"])
    ]
)
data class CodePrepQuestionEntity(
    @PrimaryKey
    val id: String,
    val setId: String,
    val questionIndex: Int,
    val topic: String,
    val language: String,
    val challengeMode: CodePrepChallengeMode = CodePrepChallengeMode.WRITE_FROM_SCRATCH,
    val title: String,
    val promptMarkdown: String,
    val starterCode: String = "",
    val referenceSolution: String = "",
    val shortExplanation: String = "",
    val hintText: String = "",
    val validationSpecJson: String = "{}",
    val userCode: String = "",
    val validationStatus: CodePrepValidationStatus = CodePrepValidationStatus.UNANSWERED,
    val lastFeedbackJson: String = "",
    val attemptsCount: Int = 0,
    val solutionRevealed: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val effectiveEditorCode: String
        get() = userCode.ifBlank { starterCode }

    val hasAttemptedValidation: Boolean
        get() = validationStatus != CodePrepValidationStatus.UNANSWERED
}

@Serializable
@Entity(
    tableName = "code_prep_attempts",
    foreignKeys = [
        ForeignKey(
            entity = CodePrepSetEntity::class,
            parentColumns = ["id"],
            childColumns = ["setId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["setId"]),
        Index(value = ["completedAt"])
    ]
)
data class CodePrepAttemptEntity(
    @PrimaryKey
    val id: String,
    val setId: String,
    val title: String,
    val category: String,
    val language: String,
    val totalQuestions: Int,
    val passedCount: Int,
    val scorePercentage: Int,
    val timeSpentSeconds: Int,
    val completedAt: Long = System.currentTimeMillis()
)

@Serializable
data class CodePrepSetWithQuestions(
    @Embedded
    val set: CodePrepSetEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "setId"
    )
    val questions: List<CodePrepQuestionEntity>
)

@Serializable
data class CodePrepValidationSpec(
    val requiredTokens: List<String> = emptyList(),
    val forbiddenTokens: List<String> = emptyList(),
    val requiredYamlPaths: List<String> = emptyList(),
    val kubernetesChecks: Boolean = false,
    val sqlSetupSql: String = "",
    val sqlAssertionQuery: String = "",
    val expectedOutputContains: List<String> = emptyList(),
    val stdinInput: String = "",
    val strictPlaceholderCheck: Boolean = true
)

@Serializable
data class CodePrepValidationFeedback(
    val isPassed: Boolean,
    val score: Int = if (isPassed) 100 else 0,
    val verdictTitle: String = if (isPassed) "Passed" else "Needs Work",
    val diagnostics: List<String> = emptyList(),
    val runtimeOutput: String = "",
    val shortExplanation: String = "",
    val usedLocalSandbox: Boolean = false,
    val validatedAt: Long = System.currentTimeMillis()
)
