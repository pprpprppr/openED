package org.opened.app.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AcademicDomainClassifierTest {

    @Test
    fun testConfidenceScoringForClearTopics() {
        val csResult = AcademicDomainClassifier.classify("Advanced Rust Concurrency and Tokio Runtime")
        assertEquals(AcademicDomain.SOFTWARE_AND_CS, csResult.primaryDomain)
        assertTrue("Confidence should be high (> 0.7)", csResult.confidence >= 0.7f)
        assertFalse(csResult.isInterdisciplinary)

        val bioResult = AcademicDomainClassifier.classify("Cellular Respiration and Mitochondrial Bioenergetics")
        assertEquals(AcademicDomain.LIFE_SCIENCES_AND_MEDICINE, bioResult.primaryDomain)
        assertTrue(bioResult.confidence >= 0.7f)

        val econResult = AcademicDomainClassifier.classify("Macroeconomics, Inflation, and Central Bank Monetary Policy")
        assertEquals(AcademicDomain.COMMERCE_ECONOMICS_AND_FINANCE, econResult.primaryDomain)
        assertTrue(econResult.confidence >= 0.7f)
    }

    @Test
    fun testInterdisciplinaryDetection() {
        val bioinfo = AcademicDomainClassifier.classify("Bioinformatics and Genomic Algorithms with Python")
        assertTrue("Should detect interdisciplinary nature", bioinfo.isInterdisciplinary)
        assertTrue("Should have secondary domains", bioinfo.secondaryDomains.isNotEmpty())
        val domains = listOf(bioinfo.primaryDomain) + bioinfo.secondaryDomains
        assertTrue(domains.contains(AcademicDomain.SOFTWARE_AND_CS))
        assertTrue(domains.contains(AcademicDomain.LIFE_SCIENCES_AND_MEDICINE))
    }

    @Test
    fun testUserAndChapterOverrides() {
        val overridden = AcademicDomainClassifier.classify(
            topic = "Python Programming",
            userOverride = AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES
        )
        assertEquals(AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES, overridden.primaryDomain)
        assertEquals(1.0f, overridden.confidence, 0.01f)
    }

    @Test
    fun testAdaptiveCurriculumSizing() {
        // Narrow topics should generate 3-4 modules and 9-16 chapters
        val narrow1 = AcademicDomainClassifier.determineCurriculumSize("Derivation of Black-Scholes Formula")
        assertTrue(narrow1.isNarrowTopic)
        assertEquals(3, narrow1.minModules)
        assertEquals(4, narrow1.maxModules)
        assertEquals(9..16, narrow1.totalChaptersRange)

        val narrow2 = AcademicDomainClassifier.determineCurriculumSize("Krebs Cycle")
        assertTrue(narrow2.isNarrowTopic)

        // Standard broad courses should generate 6-8 modules and 24-40 chapters
        val broad = AcademicDomainClassifier.determineCurriculumSize("Introduction to Organic Chemistry")
        assertFalse(broad.isNarrowTopic)
        assertEquals(6, broad.minModules)
        assertEquals(8, broad.maxModules)
        assertEquals(24..40, broad.totalChaptersRange)
    }

    @Test
    fun testStrictNonCsCodeProhibitionInPrompts() {
        val nonCsDomains = listOf(
            AcademicDomain.LIFE_SCIENCES_AND_MEDICINE,
            AcademicDomain.COMMERCE_ECONOMICS_AND_FINANCE,
            AcademicDomain.HISTORY_GEOPOLITICS_AND_SOCIAL,
            AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES,
            AcademicDomain.MATH_AND_PHYSICAL_SCIENCES,
            AcademicDomain.GENERAL_INTERDISCIPLINARY
        )

        for (domain in nonCsDomains) {
            val blueprint = Prompts.buildDomainPedagogicalBlueprint(domain, "BEGINNER")
            assertTrue("Blueprint for ${domain.name} must mandate non-programming",
                blueprint.contains("STRICT NON-PROGRAMMING RULE") || blueprint.contains("Strictly forbid"))
            assertFalse("Blueprint for ${domain.name} should not contain python code block examples",
                blueprint.contains("```python\ndef"))
        }
    }

    @Test
    fun testPrerequisiteDependencyAnalysis() {
        val modules = listOf(
            SyllabusModuleItem(
                title = "Module 1: Foundations",
                summary = "Basic setup",
                chapters = listOf(
                    SyllabusChapterItem(title = "Chapter 1", summary = "Intro", keyConcepts = listOf("Concept A"))
                )
            ),
            SyllabusModuleItem(
                title = "Module 2: Advanced Topics",
                summary = "Advanced mechanics",
                chapters = listOf(
                    SyllabusChapterItem(title = "Chapter 2", summary = "Deep dive", keyConcepts = listOf("Advanced Concept Z"))
                )
            )
        )

        val result = AcademicDomainClassifier.analyzePrerequisites(modules)
        // Advanced Concept Z in Module 2 was not introduced earlier
        assertTrue(result.missingPrerequisites.contains("Advanced Concept Z") || result.dependencies.isNotEmpty())
    }

    @Test
    fun testDevOpsAndCloudToolingClassifyAsSoftwareAndCs() {
        assertEquals(
            AcademicDomain.SOFTWARE_AND_CS,
            AcademicDomainClassifier.detectAcademicDomain("Mastering Terraform HCL Configurations for AWS and GCP")
        )
        assertEquals(
            AcademicDomain.SOFTWARE_AND_CS,
            AcademicDomainClassifier.detectAcademicDomain(
                topic = "Mastering Terraform HCL Configurations for AWS and GCP",
                courseTitle = "Mastering Terraform HCL Configurations for AWS and GCP",
                chapterTitle = "The Philosophy of Declarative Infrastructure vs Imperative Scripting"
            )
        )

        val devOpsTopics = listOf(
            "Kubernetes Cluster Administration",
            "Production K8s & Helm Charts",
            "Docker Containers in Production",
            "Automating Servers with Ansible",
            "CI/CD Pipelines with GitHub Actions",
            "Jenkins Declarative Pipelines",
            "OpenTofu & Pulumi Infrastructure as Code",
            "IaC on Azure with CloudFormation and YAML",
            "JSON Schema Validation for REST APIs",
            "Serverless Architecture & Nginx Reverse Proxy",
            "SRE On-Call Runbooks and Linux Bash Shell Scripting",
            "Mastering Git & SQL on the Command Line Terminal/CLI"
        )
        for (topic in devOpsTopics) {
            assertEquals(
                "Expected SOFTWARE_AND_CS for topic: $topic",
                AcademicDomain.SOFTWARE_AND_CS,
                AcademicDomainClassifier.detectAcademicDomain(topic)
            )
        }
    }

    @Test
    fun testChapterTitleHumanitiesNeverOverridesCourseLevelCs() {
        val topicsAndChapters = listOf(
            "Docker" to "The Philosophy, Logic, Reasoning, Bias & Mindset of Isolation",
            "Kubernetes" to "Philosophy and Ethics of Control Plane Scheduling",
            "GitHub Actions" to "Reasoning About Cognitive Bias in Review Workflows",
            "AWS" to "Epistemology & Logic of Distributed Failure Modes"
        )
        for ((topic, chapter) in topicsAndChapters) {
            assertEquals(
                "Expected SOFTWARE_AND_CS for '$topic' even with chapter '$chapter'",
                AcademicDomain.SOFTWARE_AND_CS,
                AcademicDomainClassifier.detectAcademicDomain(
                    topic = topic,
                    courseTitle = topic,
                    chapterTitle = chapter
                )
            )
        }
    }

    @Test
    fun testRealPhilosophyCourseRemainsHumanitiesAndWordBoundariesHold() {
        assertEquals(
            AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES,
            AcademicDomainClassifier.detectAcademicDomain(
                topic = "Existentialism, Stoicism & Ancient Greek Philosophy",
                courseTitle = "Moral Philosophy and Human Reasoning",
                chapterTitle = "Deductive Logic and Cognitive Bias"
            )
        )
        assertEquals(
            AcademicDomain.LIFE_SCIENCES_AND_MEDICINE,
            AcademicDomainClassifier.detectAcademicDomain("Clinical Medicine & Cardiac Anatomy")
        )
        assertEquals(
            AcademicDomain.COMMERCE_ECONOMICS_AND_FINANCE,
            AcademicDomainClassifier.detectAcademicDomain("Capital Markets, Banking & Economics")
        )
    }

    @Test
    fun testSyllabusDomainFallbackUsedOnlyWhenKeywordScoreIsZero() {
        // Unrecognized topic -> GENERAL_INTERDISCIPLINARY from keywords -> fallback applies
        assertEquals(
            AcademicDomain.SOFTWARE_AND_CS,
            AcademicDomainClassifier.resolveCourseDomain(
                topic = "Mastering NixOS Flakes",
                courseTitle = "Reproducible Environments",
                fallbackDomain = "SOFTWARE_AND_CS"
            )
        )
        // Recognized CS topic -> keywords win even if fallback says GENERAL_INTERDISCIPLINARY
        assertEquals(
            AcademicDomain.SOFTWARE_AND_CS,
            AcademicDomainClassifier.resolveCourseDomain(
                topic = "Mastering Terraform HCL Configurations for AWS and GCP",
                courseTitle = "Terraform Course",
                fallbackDomain = "GENERAL_INTERDISCIPLINARY"
            )
        )
        // Real philosophy topic keeps humanities even if fallback is blank/general
        assertEquals(
            AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES,
            AcademicDomainClassifier.resolveCourseDomain(
                topic = "Kantian Ethics & Epistemology",
                courseTitle = "Moral Philosophy",
                fallbackDomain = "GENERAL_INTERDISCIPLINARY"
            )
        )
    }

    @Test
    fun testNormalizeLevelMappingsAndMasterUnknownBugFix() {
        for (adv in listOf("ADVANCED", "advanced", "adv", "EXPERT", "expert", "MASTER", "master", "Master Practitioner")) {
            assertEquals("Expected ADVANCED for '$adv'", LearnerLevel.ADVANCED, normalizeLevel(adv))
        }
        for (inter in listOf("INTERMEDIATE", "intermediate", "intermed", "Intermed Dev")) {
            assertEquals("Expected INTERMEDIATE for '$inter'", LearnerLevel.INTERMEDIATE, normalizeLevel(inter))
        }
        for (beg in listOf("BEGINNER", "beginner", "Foundation", "foundational", "Intro", "introductory", "Novice")) {
            assertEquals("Expected BEGINNER for '$beg'", LearnerLevel.BEGINNER, normalizeLevel(beg))
        }
        for (unknown in listOf("UNKNOWN", "senior", "practitioner", "")) {
            assertEquals("Unknown '$unknown' must not fall into BEGINNER", LearnerLevel.INTERMEDIATE, normalizeLevel(unknown))
        }
    }

    @Test
    fun testIsToolingOrInfraTopicSeparatesToolingFromProgrammingLanguages() {
        val toolingTopics = listOf(
            "Mastering Terraform HCL Configurations for AWS and GCP",
            "Kubernetes Cluster Administration",
            "Docker Containers in Production",
            "Automating Infrastructure with Ansible",
            "CI/CD Pipelines with GitHub Actions",
            "Cloud Architecture on AWS and Azure"
        )
        for (topic in toolingTopics) {
            assertTrue("Expected tooling/infra for: $topic", AcademicDomainClassifier.isToolingOrInfraTopic(topic))
        }

        val programmingTopics = listOf(
            "Python Fundamentals",
            "Data Structures & Algorithms in Kotlin",
            "Advanced Rust Concurrency and Tokio Runtime"
        )
        for (topic in programmingTopics) {
            assertFalse("Expected programming language path (not tooling) for: $topic", AcademicDomainClassifier.isToolingOrInfraTopic(topic))
        }
    }
}
