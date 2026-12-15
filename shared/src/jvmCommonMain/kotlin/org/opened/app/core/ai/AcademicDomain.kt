package org.opened.app.core.ai

enum class AcademicDomain(val displayName: String) {
    SOFTWARE_AND_CS("Software & Computer Science"),
    MATH_AND_PHYSICAL_SCIENCES("Mathematics & Physical Sciences"),
    LIFE_SCIENCES_AND_MEDICINE("Life Sciences & Medicine"),
    COMMERCE_ECONOMICS_AND_FINANCE("Commerce, Economics & Finance"),
    HISTORY_GEOPOLITICS_AND_SOCIAL("History, Geopolitics & Law"),
    PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES("Philosophy, Psychology & Humanities"),
    GENERAL_INTERDISCIPLINARY("General & Interdisciplinary")
}

enum class LearnerLevel {
    BEGINNER,
    INTERMEDIATE,
    ADVANCED
}

/**
 * Normalizes free-form learner level strings to a canonical [LearnerLevel].
 * Checks advanced/expert/master and intermediate before beginner tokens, and defaults
 * unrecognized values to [LearnerLevel.INTERMEDIATE] so unknown/master strings never
 * accidentally trigger complete-beginner rules.
 */
fun normalizeLevel(userLevel: String): LearnerLevel {
    val levelNormalized = userLevel.trim().lowercase()
    return when {
        levelNormalized.contains("adv") ||
            levelNormalized.contains("expert") ||
            levelNormalized.contains("master") -> LearnerLevel.ADVANCED
        levelNormalized.contains("intermed") -> LearnerLevel.INTERMEDIATE
        levelNormalized.contains("begin") ||
            levelNormalized.contains("found") ||
            levelNormalized.contains("intro") ||
            levelNormalized.contains("novice") -> LearnerLevel.BEGINNER
        else -> LearnerLevel.INTERMEDIATE
    }
}

data class DomainClassificationResult(
    val primaryDomain: AcademicDomain,
    val confidence: Float,
    val isInterdisciplinary: Boolean,
    val secondaryDomains: List<AcademicDomain> = emptyList(),
    val domainScores: Map<AcademicDomain, Float> = emptyMap(),
    val matchedKeywords: List<String> = emptyList()
)

data class CurriculumSizeSpec(
    val minModules: Int,
    val maxModules: Int,
    val minChaptersPerModule: Int,
    val maxChaptersPerModule: Int,
    val totalChaptersRange: IntRange,
    val isNarrowTopic: Boolean,
    val rationale: String
)

data class PrerequisiteDependency(
    val concept: String,
    val requiredForChapterTitle: String,
    val prerequisiteChapterTitle: String? = null,
    val isMissing: Boolean = false
)

data class PrerequisiteMapResult(
    val dependencies: List<PrerequisiteDependency> = emptyList(),
    val hasCircularDependency: Boolean = false,
    val missingPrerequisites: List<String> = emptyList()
)

object AcademicDomainClassifier {

    private data class KeywordRule(
        val keyword: String,
        val regex: Regex
    )

    private fun compileKeywordRules(keywords: List<String>): List<KeywordRule> {
        return keywords.map { raw ->
            val trimmed = raw.trim().lowercase()
            val body = trimmed
                .split(Regex("\\s+"))
                .joinToString("\\s+") { Regex.escape(it) }
            val rightBoundary = if (trimmed.last().isLetterOrDigit()) "(?![a-z0-9])" else "(?![+#a-z])"
            KeywordRule(
                keyword = trimmed,
                regex = "(?<![a-z0-9])$body$rightBoundary".toRegex()
            )
        }
    }

    private fun matchesAny(text: String, rules: List<KeywordRule>): List<String> {
        val matched = mutableListOf<String>()
        for (rule in rules) {
            if (rule.regex.containsMatchIn(text)) {
                matched.add(rule.keyword)
            }
        }
        return matched
    }

    private val csKeywords = listOf(
        "programming", "software", "coding", "python", "javascript", "typescript", "kotlin",
        "java", "c++", "c#", "rust lang", "rust", "golang", "go lang", "swift", "sql",
        "web dev", "frontend", "backend", "fullstack", "devops", "sre", "docker", "kubernetes", "k8s",
        "helm", "terraform", "hcl", "opentofu", "pulumi", "cloudformation", "ansible", "infrastructure as code",
        "iac", "aws", "gcp", "azure", "cloud", "serverless", "linux", "bash", "shell", "nginx",
        "terminal", "cli", "ci/cd", "github actions", "gitlab", "gitlab ci", "jenkins", "argocd",
        "packer", "vagrant", "yaml", "json schema", "git", "github", "api", "rest api",
        "graphql", "microservice", "microservices", "compiler", "runtime", "jvm", "bytecode", "assembly",
        "wasm", "webassembly", "data structures", "algorithm", "algorithms", "bioinformatics",
        "database", "postgres", "postgresql", "mysql", "sqlite", "dynamodb", "mongodb", "redis",
        "kafka", "rabbitmq", "prometheus", "grafana", "containerization", "system design", "distributed systems",
        "kernel", "ebpf", "operating system", "cybersecurity", "qiskit", "quantum computing",
        "machine learning engineering", "deep learning", "pytorch", "tensorflow", "transformer model",
        "llm", "prompt engineering", "neural network", "computer science", "html", "css", "react",
        "vue", "angular", "svelte", "node.js", "nodejs", "next.js", "nextjs", "django", "fastapi",
        "spring boot", "spring framework", "flutter", "jetpack compose", "ruby", "ruby on rails",
        "php", "laravel", "scala", "elixir", "haskell", "clojure", "dart", "lua", "perl", "zig",
        "solidity", "powershell", "dotnet", "asp.net", "android dev"
    )

    private val strongCsKeywords = setOf(
        "terraform", "hcl", "opentofu", "aws", "gcp", "azure", "kubernetes", "k8s", "helm",
        "docker", "ansible", "pulumi", "cloudformation", "devops", "sre", "ci/cd", "github actions",
        "gitlab", "gitlab ci", "jenkins", "argocd", "packer", "vagrant", "yaml", "json schema",
        "infrastructure as code", "iac", "cloud", "serverless", "linux", "bash", "shell", "nginx",
        "sql", "git", "github", "api", "rest api", "terminal", "cli",
        "programming", "software", "python", "javascript", "typescript", "kotlin", "java",
        "c++", "c#", "rust", "golang", "swift", "graphql", "postgres", "postgresql", "mysql",
        "sqlite", "dynamodb", "mongodb", "redis", "kafka", "prometheus", "grafana", "react",
        "angular", "svelte", "node.js", "nodejs", "next.js", "nextjs", "django", "fastapi",
        "flutter", "ruby", "php", "scala", "haskell", "clojure", "dart", "solidity", "dotnet"
    )

    private val toolingInfraKeywords = listOf(
        "terraform", "hcl", "opentofu", "pulumi", "cloudformation", "ansible",
        "infrastructure as code", "iac", "packer", "vagrant",
        "docker", "kubernetes", "k8s", "helm", "containerization", "containers", "argocd", "istio", "envoy",
        "aws", "gcp", "azure", "cloud", "cloud computing", "serverless", "s3", "ec2", "lambda", "vpc", "eks", "gke", "aks",
        "devops", "sre", "ci/cd", "github actions", "gitlab", "gitlab ci", "jenkins", "circleci",
        "linux", "bash", "shell", "powershell", "nginx", "terminal", "cli",
        "git", "github", "yaml", "json schema", "prometheus", "grafana", "datadog"
    )

    private val lifeScienceKeywords = listOf(
        "biology", "biological", "cellular", "cell biology", "molecular biology", "genetics", "gene",
        "dna", "rna", "genomics", "genomic", "genome", "bioinformatics", "bioenergetics", "mitochondria", "cellular respiration", "atp",
        "biochemistry", "neuroscience", "neuron", "synapse", "brain", "anatomy", "anatomical",
        "physiology", "physiological", "medicine", "medical", "clinical", "pharmacology", "drug",
        "immunology", "virology", "microbiology", "pathology", "disease", "human body",
        "ecology", "ecosystem", "evolution", "evolutionary", "zoology", "botany", "plant",
        "agriculture", "nutrition", "nutritional", "metabolism", "metabolic", "protein", "enzyme",
        "hormone", "endocrine", "cardiovascular"
    )

    private val commerceKeywords = listOf(
        "economics", "microeconomics", "macroeconomics", "econometric", "fiscal", "monetary",
        "inflation", "gdp", "interest rate", "central bank", "finance", "corporate finance",
        "accounting", "accountancy", "balance sheet", "income statement", "cash flow", "bookkeeping",
        "stock market", "equities", "bonds", "derivatives", "option trading", "futures", "valuation",
        "dcf", "portfolio", "banking", "investment", "venture capital", "private equity", "fintech",
        "business", "business strategy", "marketing", "supply chain", "logistics", "trade",
        "commerce", "taxation", "taxes", "entrepreneurship", "startup", "management", "mba",
        "market equilibrium", "price elasticity"
    )

    private val historyGeopoliticsKeywords = listOf(
        "history", "historical", "ancient", "medieval", "renaissance", "revolution", "empire",
        "world war", "cold war", "civilization", "dynasty", "treaty", "geopolitics", "geopolitical",
        "international relations", "foreign policy", "diplomacy", "diplomatic", "alliance", "nato",
        "united nations", "political science", "politics", "government", "democracy", "authoritarian",
        "regime", "public policy", "sociology", "sociological", "anthropology", "anthropological",
        "geography", "demography", "law", "legal", "jurisprudence", "constitution", "constitutional",
        "supreme court", "criminal law", "civil law", "tort", "contract law", "judiciary", "civics",
        "human rights"
    )

    private val humanitiesKeywords = listOf(
        "philosophy", "philosophical", "philosopher", "ethics", "ethical", "morality", "moral",
        "epistemology", "metaphysics", "logic", "existentialism", "stoicism", "utilitarianism",
        "kantian", "socrates", "plato", "aristotle", "nietzsche", "descartes", "reasoning",
        "psychology", "psychological", "cognitive science", "cognitive", "behavioral", "behavior",
        "psychoanalysis", "psychiatry", "mental health", "perception", "consciousness",
        "developmental psychology", "social psychology", "bias", "fallacy", "literature", "literary",
        "poetry", "novel", "prose", "linguistics", "semantics", "art history", "music theory",
        "musicology", "religious studies", "theology", "mythology"
    )

    private val mathPhysicsKeywords = listOf(
        "mathematics", "math", "calculus", "linear algebra", "discrete math", "statistics",
        "statistical", "probability", "differential equation", "topology", "number theory",
        "geometry", "trigonometry", "algebra", "matrix", "vector", "eigenvalue", "physics",
        "quantum mechanics", "quantum physics", "relativity", "thermodynamics", "electromagnetism",
        "optics", "astrophysics", "astronomy", "mechanics", "fluid dynamics", "electronics",
        "electrical engineering", "mechanical engineering", "chemical engineering", "chemistry",
        "inorganic", "organic chemistry", "physical chemistry"
    )

    private val csRules by lazy { compileKeywordRules(csKeywords) }
    private val toolingInfraRules by lazy { compileKeywordRules(toolingInfraKeywords) }
    private val lifeScienceRules by lazy { compileKeywordRules(lifeScienceKeywords) }
    private val commerceRules by lazy { compileKeywordRules(commerceKeywords) }
    private val historyGeopoliticsRules by lazy { compileKeywordRules(historyGeopoliticsKeywords) }
    private val humanitiesRules by lazy { compileKeywordRules(humanitiesKeywords) }
    private val mathPhysicsRules by lazy { compileKeywordRules(mathPhysicsKeywords) }

    private fun calculateScore(domain: AcademicDomain, matches: List<String>): Float {
        return matches.sumOf { kw ->
            val isStrong = kw.contains(" ") ||
                kw.length > 8 ||
                (domain == AcademicDomain.SOFTWARE_AND_CS && kw in strongCsKeywords)
            if (isStrong) 3.0 else 2.0
        }.toFloat()
    }

    /**
     * Comprehensive multi-discipline classification with confidence scoring,
     * interdisciplinary detection, and support for user or chapter-level overrides.
     */
    fun classify(
        topic: String,
        courseTitle: String = "",
        chapterTitle: String = "",
        userOverride: AcademicDomain? = null
    ): DomainClassificationResult {
        if (userOverride != null && userOverride != AcademicDomain.GENERAL_INTERDISCIPLINARY) {
            return DomainClassificationResult(
                primaryDomain = userOverride,
                confidence = 1.0f,
                isInterdisciplinary = false,
                secondaryDomains = emptyList(),
                domainScores = mapOf(userOverride to 10.0f)
            )
        }

        val topicLower = topic.lowercase()
        val courseLower = "$topic $courseTitle".lowercase()
        val combined = "$topic $courseTitle $chapterTitle".lowercase()

        val topicCsMatches = matchesAny(topicLower, csRules)
        val topicCsScore = calculateScore(AcademicDomain.SOFTWARE_AND_CS, topicCsMatches)

        val courseScores = mapOf(
            AcademicDomain.SOFTWARE_AND_CS to calculateScore(AcademicDomain.SOFTWARE_AND_CS, matchesAny(courseLower, csRules)),
            AcademicDomain.LIFE_SCIENCES_AND_MEDICINE to calculateScore(AcademicDomain.LIFE_SCIENCES_AND_MEDICINE, matchesAny(courseLower, lifeScienceRules)),
            AcademicDomain.COMMERCE_ECONOMICS_AND_FINANCE to calculateScore(AcademicDomain.COMMERCE_ECONOMICS_AND_FINANCE, matchesAny(courseLower, commerceRules)),
            AcademicDomain.HISTORY_GEOPOLITICS_AND_SOCIAL to calculateScore(AcademicDomain.HISTORY_GEOPOLITICS_AND_SOCIAL, matchesAny(courseLower, historyGeopoliticsRules)),
            AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES to calculateScore(AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES, matchesAny(courseLower, humanitiesRules)),
            AcademicDomain.MATH_AND_PHYSICAL_SCIENCES to calculateScore(AcademicDomain.MATH_AND_PHYSICAL_SCIENCES, matchesAny(courseLower, mathPhysicsRules))
        )
        val coursePrimary = courseScores.entries
            .sortedWith(
                compareByDescending<Map.Entry<AcademicDomain, Float>> { it.value }
                    .thenByDescending { topicCsScore > 0f && it.key == AcademicDomain.SOFTWARE_AND_CS }
            )
            .firstOrNull { it.value > 0f }
            ?.key

        val csMatches = matchesAny(combined, csRules)
        val lifeMatches = matchesAny(combined, lifeScienceRules)
        val commerceMatches = matchesAny(combined, commerceRules)
        val historyMatches = matchesAny(combined, historyGeopoliticsRules)
        val rawHumanitiesMatches = matchesAny(combined, humanitiesRules)
        val mathMatches = matchesAny(combined, mathPhysicsRules)

        // Guard: chapter-title humanities/philosophy words (e.g. "Philosophy", "Logic", "Reasoning", "Bias")
        // must never override a topic or course-level SOFTWARE_AND_CS classification.
        val protectCsFromChapterHumanities =
            chapterTitle.isNotBlank() && (topicCsScore > 0f || coursePrimary == AcademicDomain.SOFTWARE_AND_CS)
        val humanitiesMatches = if (protectCsFromChapterHumanities) {
            matchesAny(courseLower, humanitiesRules)
        } else {
            rawHumanitiesMatches
        }

        val scoreMap = mutableMapOf<AcademicDomain, Float>()
        scoreMap[AcademicDomain.SOFTWARE_AND_CS] = calculateScore(AcademicDomain.SOFTWARE_AND_CS, csMatches)
        scoreMap[AcademicDomain.LIFE_SCIENCES_AND_MEDICINE] = calculateScore(AcademicDomain.LIFE_SCIENCES_AND_MEDICINE, lifeMatches)
        scoreMap[AcademicDomain.COMMERCE_ECONOMICS_AND_FINANCE] = calculateScore(AcademicDomain.COMMERCE_ECONOMICS_AND_FINANCE, commerceMatches)
        scoreMap[AcademicDomain.HISTORY_GEOPOLITICS_AND_SOCIAL] = calculateScore(AcademicDomain.HISTORY_GEOPOLITICS_AND_SOCIAL, historyMatches)
        scoreMap[AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES] = calculateScore(AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES, humanitiesMatches)
        scoreMap[AcademicDomain.MATH_AND_PHYSICAL_SCIENCES] = calculateScore(AcademicDomain.MATH_AND_PHYSICAL_SCIENCES, mathMatches)

        val totalScore = scoreMap.values.sum()
        if (totalScore <= 0f) {
            return DomainClassificationResult(
                primaryDomain = AcademicDomain.GENERAL_INTERDISCIPLINARY,
                confidence = 0.5f,
                isInterdisciplinary = false,
                secondaryDomains = emptyList(),
                domainScores = scoreMap
            )
        }

        val preferCsTieBreak = topicCsScore > 0f || (scoreMap[AcademicDomain.SOFTWARE_AND_CS] ?: 0f) > 0f && coursePrimary == AcademicDomain.SOFTWARE_AND_CS
        val sortedScores = scoreMap.entries.sortedWith(
            compareByDescending<Map.Entry<AcademicDomain, Float>> { it.value }
                .thenByDescending { preferCsTieBreak && it.key == AcademicDomain.SOFTWARE_AND_CS }
        )
        val primary = sortedScores[0].key
        val primaryScore = sortedScores[0].value

        val confidence = (primaryScore / totalScore).coerceIn(0.5f, 1.0f)
        val secondary = sortedScores.drop(1).filter { it.value >= 2.0f && it.value >= (0.35f * primaryScore) }.map { it.key }
        val isInterdisciplinary = secondary.isNotEmpty()

        val allMatched = (csMatches + lifeMatches + commerceMatches + historyMatches + humanitiesMatches + mathMatches).distinct()

        return DomainClassificationResult(
            primaryDomain = primary,
            confidence = confidence,
            isInterdisciplinary = isInterdisciplinary,
            secondaryDomains = secondary,
            domainScores = scoreMap,
            matchedKeywords = allMatched
        )
    }

    /**
     * Backward-compatible domain detector.
     */
    fun detectAcademicDomain(
        topic: String,
        courseTitle: String = "",
        chapterTitle: String = ""
    ): AcademicDomain {
        return classify(topic, courseTitle, chapterTitle).primaryDomain
    }

    fun parseDomainOrNull(raw: String?): AcademicDomain? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        return AcademicDomain.entries.firstOrNull {
            it.name.equals(trimmed, ignoreCase = true) ||
                it.displayName.equals(trimmed, ignoreCase = true)
        }
    }

    /**
     * Classifies a course from [topic] and [courseTitle] only. When keyword scoring returns
     * [AcademicDomain.GENERAL_INTERDISCIPLINARY] (score <= 0), falls back to [fallbackDomain]
     * (e.g., from syllabus-generation JSON) if valid.
     */
    fun resolveCourseDomain(
        topic: String,
        courseTitle: String = "",
        fallbackDomain: String? = null
    ): AcademicDomain {
        val keywordDomain = detectAcademicDomain(topic = topic, courseTitle = courseTitle)
        if (keywordDomain != AcademicDomain.GENERAL_INTERDISCIPLINARY) {
            return keywordDomain
        }
        return parseDomainOrNull(fallbackDomain) ?: AcademicDomain.GENERAL_INTERDISCIPLINARY
    }

    /**
     * Returns the course's stored domain if present and valid, or derives it deterministically
     * from [StudyPathEntity.topic] and [StudyPathEntity.title] (never from chapter titles).
     */
    fun resolveStudyPathDomain(
        studyPath: org.opened.app.core.database.entity.StudyPathEntity?
    ): AcademicDomain {
        if (studyPath == null) return AcademicDomain.GENERAL_INTERDISCIPLINARY
        return parseDomainOrNull(studyPath.domain)
            ?: detectAcademicDomain(topic = studyPath.topic, courseTitle = studyPath.title)
    }

    /**
     * Returns true when [topic]/[courseTitle] describes an infrastructure, cloud, container,
     * CI/CD, CLI, or DevOps tooling subject rather than a general programming language.
     */
    fun isToolingOrInfraTopic(topic: String, courseTitle: String = ""): Boolean {
        val text = "$topic $courseTitle".lowercase()
        return matchesAny(text, toolingInfraRules).isNotEmpty()
    }

    /**
     * Adaptive curriculum sizing: determines whether the topic is narrow/focused
     * (e.g. "Derivation of Black-Scholes", "Mitochondrial Complex I", "Git Rebase vs Merge")
     * vs. a broad discipline course, returning appropriate module and chapter bounds.
     */
    fun determineCurriculumSize(topic: String, userLevel: String = "BEGINNER"): CurriculumSizeSpec {
        val lower = topic.trim().lowercase()
        val words = lower.split("\\s+".toRegex()).filter { it.isNotBlank() }

        val narrowIndicators = listOf(
            "derivation", "proof of", "mechanism of", "vs", "versus", "comparison of",
            "algorithm for", "crash course", "mini course", "quick guide", "walkthrough"
        )

        val isNarrowPhrase = narrowIndicators.any { lower.contains(it) }
        val isShortSpecific = words.size in 1..3 && (lower.endsWith("equation") || lower.endsWith("cycle") || lower.endsWith("theorem") || lower.endsWith("paradox") || lower.endsWith("formula"))

        val isNarrow = isNarrowPhrase || isShortSpecific

        return if (isNarrow) {
            CurriculumSizeSpec(
                minModules = 3,
                maxModules = 4,
                minChaptersPerModule = 3,
                maxChaptersPerModule = 4,
                totalChaptersRange = 9..16,
                isNarrowTopic = true,
                rationale = "Targeted subject: concise, single-concept curriculum preventing artificial padding"
            )
        } else {
            CurriculumSizeSpec(
                minModules = 6,
                maxModules = 8,
                minChaptersPerModule = 4,
                maxChaptersPerModule = 6,
                totalChaptersRange = 24..40,
                isNarrowTopic = false,
                rationale = "Comprehensive discipline curriculum: 6-8 modules with 24-40 bite-sized chapters"
            )
        }
    }

    /**
     * Analyzes prerequisite dependency links between modules and chapters.
     */
    fun analyzePrerequisites(modules: List<SyllabusModuleItem>): PrerequisiteMapResult {
        val chapterTitles = modules.flatMap { it.chapters }.map { it.title }
        val dependencies = mutableListOf<PrerequisiteDependency>()
        val missing = mutableListOf<String>()

        modules.forEachIndexed { modIdx, module ->
            module.chapters.forEachIndexed { chapIdx, chapter ->
                chapter.keyConcepts.forEach { concept ->
                    // Check if concept is introduced in an earlier chapter
                    val foundEarlier = modules.take(modIdx + 1).flatMap {
                        if (it == module) it.chapters.take(chapIdx) else it.chapters
                    }.any { it.keyConcepts.any { c -> c.equals(concept, ignoreCase = true) } }

                    if (!foundEarlier && (modIdx > 0 || chapIdx > 0)) {
                        dependencies.add(
                            PrerequisiteDependency(
                                concept = concept,
                                requiredForChapterTitle = chapter.title,
                                prerequisiteChapterTitle = null,
                                isMissing = true
                            )
                        )
                        if (!missing.contains(concept)) {
                            missing.add(concept)
                        }
                    }
                }
            }
        }

        return PrerequisiteMapResult(
            dependencies = dependencies,
            hasCircularDependency = false,
            missingPrerequisites = missing
        )
    }
}
