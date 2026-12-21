package org.opened.app.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptEngineeringTest {

    @Test
    fun testDiagnosticInterviewPromptContainsSchema() {
        val topic = "Nutritional Biochemistry"
        val prompt = Prompts.diagnosticInterviewPrompt(topic)

        assertTrue(prompt.contains(topic))
        assertTrue(prompt.contains("\"questions\":"))
        assertTrue(prompt.contains("\"isMultiSelect\":"))
        assertTrue(prompt.contains("\"rationale\":"))
    }

    @Test
    fun testSyllabusGenerationPromptContainsStructure() {
        val topic = "eBPF Kernel Programming"
        val summary = "Beginner to advanced C & kernel knowledge"
        val prompt = Prompts.syllabusGenerationPrompt(topic, "BEGINNER", summary)

        assertTrue(prompt.contains(topic))
        assertTrue(prompt.contains(summary))
        assertTrue(prompt.contains("\"modules\":"))
        assertTrue(prompt.contains("\"chapters\":"))
        assertTrue(prompt.contains("6 to 8 Modules"))
        assertTrue(prompt.contains("4 to 6 Chapters per Module"))
        assertTrue(prompt.contains("24 to 40 bite-sized, focused chapters"))
    }

    @Test
    fun testChapterContentPromptIncludesWikiLinkingRule() {
        val availableChapters = listOf("Chapter 1: Intro", "Chapter 2: Verifier", "Chapter 3: Maps")
        val prompt = Prompts.chapterContentPrompt(
            courseTitle = "Deep eBPF",
            topic = "Linux Kernel",
            userLevel = "ADVANCED",
            moduleTitle = "Module 1",
            chapterTitle = "Chapter 2: Verifier",
            chapterSummary = "Learn the safety guarantees",
            keyConcepts = listOf("Safety checks", "DAG acyclicity"),
            otherChapterTitles = availableChapters
        )

        assertTrue(prompt.contains("KNOWLEDGE GRAPH WIKI-LINKING RULE"))
        assertTrue(prompt.contains("[[Exact Chapter Title]]"))
        assertTrue(prompt.contains("Chapter 1: Intro"))
    }

    @Test
    fun testBeginnerChapterContentPromptIncludesStrictPedagogyMandates() {
        val prompt = Prompts.chapterContentPrompt(
            courseTitle = "Python Fundamentals",
            topic = "Python",
            userLevel = "BEGINNER",
            moduleTitle = "Module 1",
            chapterTitle = "Chapter 1: Lists & Dictionaries",
            chapterSummary = "Learn list and dict basics",
            keyConcepts = listOf("Lists", "Dictionaries"),
            otherChapterTitles = emptyList()
        )

        assertTrue("Should include Beginner profile", prompt.contains("PEDAGOGY PROFILE: BEGINNER"))
        assertTrue("Should teach from zero assumptions", prompt.contains("ZERO ASSUMPTIONS"))
        assertTrue("Should forbid obscure C-struct internals", prompt.contains("PyObject*") || prompt.contains("obscure compiler/C-struct internals"))
        assertTrue("Section 1 required", prompt.contains("## 🌟 The Big Picture (In Plain English)"))
        assertTrue("Section 2 required", prompt.contains("## 🧩 Key Building Blocks"))
        assertTrue("Section 3 required", prompt.contains("## 💻 Step-by-Step Examples (From Zero to Working Code)"))
        assertTrue("Section 4 required", prompt.contains("## ⚠️ Common Beginner Mistakes (And How to Avoid Them)"))
        assertTrue("Section 5 required", prompt.contains("## 🎯 Quick Hands-On Practice"))
        assertTrue("Should advise against artificial math", prompt.contains("Do NOT force artificial LaTeX math blocks"))
    }

    @Test
    fun testDedicatedPromptBuilders() {
        val beginner = Prompts.buildBeginnerChapterPrompt(
            courseTitle = "Kotlin 101",
            topic = "Kotlin",
            moduleTitle = "Module 1",
            chapterTitle = "Variables",
            chapterSummary = "val vs var",
            keyConcepts = listOf("val", "var"),
            otherChapterTitles = emptyList()
        )
        assertTrue(beginner.contains("BEGINNER (Zero Assumptions)"))

        val intermediate = Prompts.buildIntermediateChapterPrompt(
            courseTitle = "Kotlin Coroutines",
            topic = "Kotlin",
            moduleTitle = "Module 2",
            chapterTitle = "Flows",
            chapterSummary = "Cold vs hot streams",
            keyConcepts = listOf("Flow", "SharedFlow"),
            otherChapterTitles = emptyList()
        )
        assertTrue(intermediate.contains("INTERMEDIATE (Practical & Architectural)"))

        val advanced = Prompts.buildAdvancedChapterPrompt(
            courseTitle = "JVM Internals",
            topic = "JVM",
            moduleTitle = "Module 3",
            chapterTitle = "Bytecode Generation",
            chapterSummary = "Stack operations",
            keyConcepts = listOf("invokevirtual", "invokedynamic"),
            otherChapterTitles = emptyList()
        )
        assertTrue(advanced.contains("ADVANCED (Systems Rigor & Deep Dive)"))
    }

    @Test
    fun testExpandCoursePrompt() {
        val prompt = Prompts.expandCoursePrompt(
            courseTitle = "Python 101",
            topic = "Python",
            userLevel = "BEGINNER",
            existingModulesWithChapters = listOf(
                "Module 1: Intro" to listOf("Chapter 1: Print", "Chapter 2: Variables")
            )
        )
        assertTrue(prompt.contains("EXACTLY 2 NEW progressive Modules"))
        assertTrue(prompt.contains("4 to 6 bite-sized, single-concept Chapters"))
        assertTrue(prompt.contains("Module 1: Intro"))
    }

    @Test
    fun testInlineRefinePromptFullChapterRewriteWhenSelectedSnippetBlank() {
        val fullPrompt = Prompts.inlineRefinePrompt(
            chapterContext = "# Chapter 1 Content",
            selectedText = "",
            action = RefineAction.CUSTOM,
            customInstruction = "Rewrite this entire chapter from zero assumptions for a beginner."
        )

        assertTrue("Should state full chapter rewrite", fullPrompt.contains("rewriting the entire chapter") || fullPrompt.contains("Rewrite the entire chapter"))
        assertTrue("Should contain custom instruction", fullPrompt.contains("zero assumptions for a beginner"))
    }

    @Test
    fun testAcademicDomainClassifierDetection() {
        assertEquals(
            AcademicDomain.LIFE_SCIENCES_AND_MEDICINE,
            AcademicDomainClassifier.detectAcademicDomain("Nutritional Biochemistry")
        )
        assertEquals(
            AcademicDomain.HISTORY_GEOPOLITICS_AND_SOCIAL,
            AcademicDomainClassifier.detectAcademicDomain("The Cold War & Geopolitics")
        )
        assertEquals(
            AcademicDomain.COMMERCE_ECONOMICS_AND_FINANCE,
            AcademicDomainClassifier.detectAcademicDomain("Corporate Valuation & DCF")
        )
        assertEquals(
            AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES,
            AcademicDomainClassifier.detectAcademicDomain("Kantian Ethics & Epistemology")
        )
        assertEquals(
            AcademicDomain.MATH_AND_PHYSICAL_SCIENCES,
            AcademicDomainClassifier.detectAcademicDomain("Differential Equations & Fluid Dynamics")
        )
        assertEquals(
            AcademicDomain.SOFTWARE_AND_CS,
            AcademicDomainClassifier.detectAcademicDomain("Python Fundamentals")
        )
        assertEquals(
            AcademicDomain.GENERAL_INTERDISCIPLINARY,
            AcademicDomainClassifier.detectAcademicDomain("Culinary Arts & Gastronomy")
        )
    }

    @Test
    fun testHistoryGeopoliticsChapterContentPrompt() {
        val prompt = Prompts.chapterContentPrompt(
            courseTitle = "Cold War Geopolitics",
            topic = "The Cold War & International Relations",
            userLevel = "BEGINNER",
            moduleTitle = "Module 1: Origins",
            chapterTitle = "The Yalta & Potsdam Conferences",
            chapterSummary = "Post-war partition and competing spheres of influence",
            keyConcepts = listOf("Spheres of influence", "Iron Curtain"),
            otherChapterTitles = emptyList()
        )

        assertTrue("Should contain non-programming rule", prompt.contains("STRICT NON-PROGRAMMING RULE"))
        assertFalse("Must NOT contain coding walkthrough header", prompt.contains("Step-by-Step Examples (From Zero to Working Code)"))
        assertTrue("Section 1 required", prompt.contains("## 🌍 Context & The Big Picture"))
        assertTrue("Section 2 required", prompt.contains("## 🏛️ Key Actors, Geopolitical Interests & Driving Forces"))
        assertTrue("Section 3 required", prompt.contains("## ⏳ Chronological Walkthrough & Pivotal Turning Points"))
        assertTrue("Section 4 required", prompt.contains("## ⚖️ Multiple Perspectives & Historiography"))
        assertTrue("Section 5 required", prompt.contains("## 🌐 Lasting Impact & Modern Parallels"))
    }

    @Test
    fun testLifeSciencesChapterContentPrompt() {
        val prompt = Prompts.chapterContentPrompt(
            courseTitle = "Cellular Bioenergetics",
            topic = "Mitochondria & ATP Synthesis",
            userLevel = "INTERMEDIATE",
            moduleTitle = "Module 2: Cellular Respiration",
            chapterTitle = "Electron Transport Chain & Chemiosmosis",
            chapterSummary = "Proton gradient dynamics and ATP synthase mechanics",
            keyConcepts = listOf("ATP Synthase", "Proton Gradient"),
            otherChapterTitles = emptyList()
        )

        assertTrue("Should contain non-programming rule", prompt.contains("STRICT NON-PROGRAMMING RULE"))
        assertFalse("Must NOT contain coding header", prompt.contains("Working Code"))
        assertTrue("Section 1 required", prompt.contains("## 🔬 Biological Foundations & Intuitive Analogy"))
        assertTrue("Section 2 required", prompt.contains("## 🧬 Structural & Molecular Breakdown"))
        assertTrue("Section 3 required", prompt.contains("## ⚙️ Step-by-Step Mechanistic Pathway"))
        assertTrue("Section 4 required", prompt.contains("## 🏥 Clinical & Real-World Case Studies"))
        assertTrue("Section 5 required", prompt.contains("## ⚠️ Common Misconceptions & Summary Comparison"))
    }

    @Test
    fun testCommerceEconomicsChapterContentPrompt() {
        val prompt = Prompts.chapterContentPrompt(
            courseTitle = "Corporate Finance",
            topic = "Corporate Valuation & DCF",
            userLevel = "BEGINNER",
            moduleTitle = "Module 1: Fundamentals of Value",
            chapterTitle = "Discounted Cash Flow (DCF) Analysis",
            chapterSummary = "Time value of money and weighted average cost of capital",
            keyConcepts = listOf("WACC", "Free Cash Flow"),
            otherChapterTitles = emptyList()
        )

        assertTrue("Should contain non-programming rule", prompt.contains("STRICT NON-PROGRAMMING RULE"))
        assertFalse("Must NOT contain coding header", prompt.contains("Working Code"))
        assertTrue("Section 1 required", prompt.contains("## 💡 Core Economic & Business Intuition"))
        assertTrue("Section 2 required", prompt.contains("## ⚙️ How the Mechanism Works (Incentives & Flows)"))
        assertTrue("Section 3 required", prompt.contains("## 📊 Worked Numerical / Ledger Example & Real-World Case Study"))
        assertTrue("Section 4 required", prompt.contains("## ⚠️ Risks, Trade-Offs & Market Failures"))
    }

    @Test
    fun testPhilosophyHumanitiesChapterContentPrompt() {
        val prompt = Prompts.chapterContentPrompt(
            courseTitle = "Moral Philosophy",
            topic = "Kantian Ethics & Epistemology",
            userLevel = "BEGINNER",
            moduleTitle = "Module 1: Deontology",
            chapterTitle = "The Categorical Imperative",
            chapterSummary = "Universalizability and duty vs consequentialism",
            keyConcepts = listOf("Categorical Imperative", "Maxims"),
            otherChapterTitles = emptyList()
        )

        assertTrue("Should contain non-programming rule", prompt.contains("STRICT NON-PROGRAMMING RULE"))
        assertFalse("Must NOT contain coding header", prompt.contains("Working Code"))
        assertTrue("Section 1 required", prompt.contains("## 🧠 The Central Question & Human Intuition"))
        assertTrue("Section 2 required", prompt.contains("## 🧩 Core Framework & Theory Breakdown"))
        assertTrue("Section 3 required", prompt.contains("## 🔬 Classic Thought Experiments & Landmark Studies"))
        assertTrue("Section 4 required", prompt.contains("## ⚖️ Competing Schools of Thought & Critiques"))
        assertTrue("Section 5 required", prompt.contains("## 🌟 Practical Application to Everyday Thinking & Life"))
    }

    @Test
    fun testMathPhysicalSciencesChapterContentPrompt() {
        val prompt = Prompts.chapterContentPrompt(
            courseTitle = "Vector Calculus",
            topic = "Differential Equations & Fluid Dynamics",
            userLevel = "BEGINNER",
            moduleTitle = "Module 1: Vector Fields",
            chapterTitle = "Divergence and Stokes' Theorem",
            chapterSummary = "Flux through surfaces and circulation",
            keyConcepts = listOf("Divergence", "Curl"),
            otherChapterTitles = emptyList()
        )

        assertTrue("Section 1 required", prompt.contains("## 📐 The Big Picture & Geometric/Physical Intuition"))
        assertTrue("Section 2 required", prompt.contains("## 🧩 Core Mathematical Formulations & Definitions"))
        assertTrue("Section 3 required", prompt.contains("## 📝 Step-by-Step Derivation & Worked Numerical Problems"))
        assertTrue("Section 4 required", prompt.contains("## ⚠️ Common Pitfalls & Boundary Conditions"))
    }

    @Test
    fun testNonCsInlineRefinePromptAdaptsAction() {
        val historyPrompt = Prompts.inlineRefinePrompt(
            chapterContext = "The Treaty of Versailles was signed in 1919.",
            selectedText = "The Treaty of Versailles was signed in 1919.",
            action = RefineAction.ADD_CODE_MATH,
            customInstruction = null,
            userLevel = "INTERMEDIATE",
            domain = AcademicDomain.HISTORY_GEOPOLITICS_AND_SOCIAL
        )

        assertTrue("Should include non-programming rule", historyPrompt.contains("STRICT NON-PROGRAMMING RULE"))
        assertFalse("Must NOT mention code examples", historyPrompt.contains("concrete code examples"))
        assertTrue("Should mention real-world case studies or historical examples", historyPrompt.contains("real-world case studies") || historyPrompt.contains("historical examples"))
    }

    @Test
    fun testSyllabusGenerationPromptIncludesDomainSchemaField() {
        val prompt = Prompts.syllabusGenerationPrompt(
            topic = "Mastering NixOS Flakes",
            userLevel = "INTERMEDIATE",
            diagnosticSummary = "Practical focus"
        )
        assertTrue("Should request domain field in syllabus JSON", prompt.contains("\"domain\":"))
        assertTrue("Should list SOFTWARE_AND_CS enum option", prompt.contains("SOFTWARE_AND_CS"))
        assertTrue("Should list PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES enum option", prompt.contains("PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES"))
    }

    @Test
    fun testTerraformChapterPromptUsesSoftwareAndCsEvenWithPhilosophyChapterTitle() {
        val prompt = Prompts.chapterContentPrompt(
            courseTitle = "Mastering Terraform HCL Configurations for AWS and GCP",
            topic = "Mastering Terraform HCL Configurations for AWS and GCP",
            userLevel = "BEGINNER",
            moduleTitle = "Module 1: Foundations",
            chapterTitle = "The Philosophy of Declarative Infrastructure vs Imperative Scripting",
            chapterSummary = "Understand declarative state graphs and HCL syntax",
            keyConcepts = listOf("Declarative State", "HCL Blocks"),
            otherChapterTitles = emptyList()
        )
        assertFalse("Terraform must NOT get non-programming ban", prompt.contains("STRICT NON-PROGRAMMING RULE"))
        assertFalse("Terraform must NOT get humanities blueprint", prompt.contains("## 🧠 The Central Question & Human Intuition"))
        assertTrue("Terraform beginner lesson must use CS examples template", prompt.contains("## 💻 Step-by-Step Examples (From Zero to Working Code)"))
    }

    @Test
    fun testDefaultSystemInstructionAndNormalizedLevelRouting() {
        val defaultInstr = org.opened.app.core.datastore.UserPreferences.DEFAULT_SYSTEM_INSTRUCTIONS
        assertTrue(defaultInstr.contains("senior practitioner's handbook or official documentation"))
        assertTrue(defaultInstr.contains("Respect the learner's level and do not re-teach what they already know."))
        assertFalse(defaultInstr.contains("polymath mentor"))

        val masterChapterPrompt = Prompts.chapterContentPrompt(
            courseTitle = "Terraform Cloud",
            topic = "Terraform",
            userLevel = "MASTER",
            moduleTitle = "Module 1",
            chapterTitle = "State Locking",
            chapterSummary = "Backend state locking",
            keyConcepts = listOf("DynamoDB Lock"),
            otherChapterTitles = emptyList()
        )
        assertTrue("MASTER should route to ADVANCED path", masterChapterPrompt.contains("Learner Level: ADVANCED"))
        assertFalse("MASTER must not route to BEGINNER", masterChapterPrompt.contains("BEGINNER (Zero Assumptions)"))

        val unknownChapterPrompt = Prompts.chapterContentPrompt(
            courseTitle = "Terraform Cloud",
            topic = "Terraform",
            userLevel = "UNKNOWN_LEVEL",
            moduleTitle = "Module 1",
            chapterTitle = "State Locking",
            chapterSummary = "Backend state locking",
            keyConcepts = listOf("DynamoDB Lock"),
            otherChapterTitles = emptyList()
        )
        assertTrue("Unknown level should route to INTERMEDIATE path", unknownChapterPrompt.contains("Learner Level: INTERMEDIATE"))
        assertFalse("Unknown level must not route to BEGINNER", unknownChapterPrompt.contains("BEGINNER (Zero Assumptions)"))

        val masterSyllabusPrompt = Prompts.syllabusGenerationPrompt("Terraform", "master", "Summary")
        assertTrue("MASTER should trigger ADVANCED syllabus guidance", masterSyllabusPrompt.contains("PEDAGOGY LEVEL GUIDANCE (ADVANCED / EXPERT):"))

        val foundationalSyllabusPrompt = Prompts.syllabusGenerationPrompt("Terraform", "foundational", "Summary")
        assertTrue("Foundational should trigger BEGINNER syllabus guidance", foundationalSyllabusPrompt.contains("PEDAGOGY LEVEL GUIDANCE (BEGINNER / FOUNDATIONAL):"))
    }

    @Test
    fun testCsIntermediateAndAdvancedMandatorySectionsAndTechnicalReferences() {
        val otherChapters = listOf("Providers & State Backends", "Modules & Composition")

        val beginner = Prompts.buildBeginnerChapterPrompt(
            courseTitle = "Mastering Terraform",
            topic = "Terraform",
            moduleTitle = "Module 1",
            chapterTitle = "HCL Basics",
            chapterSummary = "Blocks and variables",
            keyConcepts = listOf("resource", "variable"),
            otherChapterTitles = otherChapters,
            domain = AcademicDomain.SOFTWARE_AND_CS
        )
        assertTrue("Beginner CS must cap analogy at one short paragraph", beginner.contains("one short paragraph"))
        assertTrue("Beginner CS must use technical references", beginner.contains("## 📚 References"))
        assertFalse("Beginner CS must not ask for Established Fact tags", beginner.contains("Established Fact"))

        val intermediate = Prompts.buildIntermediateChapterPrompt(
            courseTitle = "Mastering Terraform",
            topic = "Terraform",
            moduleTitle = "Module 2",
            chapterTitle = "Remote State Locking",
            chapterSummary = "Configure S3/GCS backends and state locking",
            keyConcepts = listOf("backend", "state lock"),
            otherChapterTitles = otherChapters,
            domain = AcademicDomain.SOFTWARE_AND_CS
        )
        assertTrue(intermediate.contains("No filler, no motivational intro, no restating the chapter title, no everyday analogies. Do not exceed ~1200 words excluding code."))
        assertTrue(intermediate.contains("## What & Why"))
        assertTrue(intermediate.contains("## How It Works"))
        assertTrue(intermediate.contains("## Hands-On Example"))
        assertTrue(intermediate.contains("## Common Pitfalls & Best Practices"))
        assertTrue(intermediate.contains("## Key Takeaways"))
        assertTrue(intermediate.contains("## Check Your Understanding"))
        assertTrue(intermediate.contains("```diagram"))
        assertTrue(intermediate.contains("> [!WARNING]"))
        assertTrue(intermediate.contains("> [!TIP]"))
        assertTrue(intermediate.contains("[[Exact Chapter Title]]"))
        assertTrue(intermediate.contains("Stream the full lesson content directly in Markdown."))
        assertTrue(intermediate.contains("## 📚 References"))
        assertTrue(intermediate.contains("Terraform Registry docs"))
        assertTrue(intermediate.contains("Never fabricate URLs"))
        assertFalse(intermediate.contains("Established Fact"))
        assertFalse(intermediate.contains("Hypothesis"))
        assertFalse(intermediate.contains("Interpretation"))

        val advanced = Prompts.buildAdvancedChapterPrompt(
            courseTitle = "Mastering Terraform",
            topic = "Terraform",
            moduleTitle = "Module 5",
            chapterTitle = "DAG Execution & State Concurrency",
            chapterSummary = "Graph walk parallelism and state race handling",
            keyConcepts = listOf("DAG", "terraform apply"),
            otherChapterTitles = otherChapters,
            domain = AcademicDomain.SOFTWARE_AND_CS
        )
        assertTrue(advanced.contains("No filler, no motivational intro, no restating the chapter title, no everyday analogies. Do not exceed ~1200 words excluding code."))
        assertFalse("Advanced should use Context & Trade-offs instead of What & Why", advanced.contains("## What & Why"))
        assertTrue(advanced.contains("## Context & Trade-offs"))
        assertTrue(advanced.contains("## How It Works"))
        assertTrue(advanced.contains("## Internals & Failure Modes"))
        assertTrue(
            "Internals & Failure Modes must appear after How It Works",
            advanced.indexOf("## Internals & Failure Modes") > advanced.indexOf("## How It Works")
        )
        assertTrue(advanced.contains("## Hands-On Example"))
        assertTrue(advanced.contains("## Common Pitfalls & Best Practices"))
        assertTrue(advanced.contains("## Key Takeaways"))
        assertTrue(advanced.contains("## Check Your Understanding"))
        assertTrue(advanced.contains("```diagram"))
        assertTrue(advanced.contains("```chart"))
        assertTrue(advanced.contains("> [!IMPORTANT]"))
        assertTrue(advanced.contains("[[Exact Chapter Title]]"))
        assertTrue(advanced.contains("Stream the full lesson content directly in Markdown."))
        assertFalse(advanced.contains("Established Fact"))

        // Non-CS continues to preserve academic Sources & Evidence Quality tags
        val academicRefs = Prompts.formatSourceEvidenceInstruction(AcademicDomain.HISTORY_GEOPOLITICS_AND_SOCIAL)
        assertTrue(academicRefs.contains("## 📚 Sources & Evidence Quality"))
        assertTrue(academicRefs.contains("[Quality: Established Fact]"))
    }

    @Test
    fun testSyllabusGenerationPromptUsesToolingInfraVariantForInfraAndCloudTopics() {
        val toolingTopics = listOf(
            "Mastering Terraform HCL Configurations for AWS and GCP",
            "Kubernetes Operations & Helm",
            "Docker & Compose Workflows",
            "Ansible Playbooks & Roles",
            "CI/CD Pipelines with GitHub Actions",
            "AWS Serverless & VPC Networking"
        )
        for (topic in toolingTopics) {
            val beginnerPrompt = Prompts.syllabusGenerationPrompt(
                topic = topic,
                userLevel = "BEGINNER",
                diagnosticSummary = "Hands-on production goal"
            )
            assertTrue(beginnerPrompt.contains("DISCIPLINE CURRICULUM ARCHITECTURE (TOOLING, CLOUD & DEVOPS INFRASTRUCTURE):"))
            assertTrue(beginnerPrompt.contains("Install/setup, first working example, core workflow and CLI."))
            assertTrue(beginnerPrompt.contains("Core building blocks (resources, variables, state, modules, etc.)."))
            assertTrue(beginnerPrompt.contains("multi-environment, secrets, remote state, testing, CI/CD integration."))
            assertTrue(beginnerPrompt.contains("Production hardening, security, cost, troubleshooting, capstone."))
            assertTrue(beginnerPrompt.contains("Chapter 1 must produce something the learner can run."))
            assertFalse("Tooling topic '$topic' must not use data-structures language template", beginnerPrompt.contains("Core Language Mechanics, Data Structures & Standard Algorithms"))

            val intermediatePrompt = Prompts.syllabusGenerationPrompt(
                topic = topic,
                userLevel = "INTERMEDIATE",
                diagnosticSummary = "Experienced engineer"
            )
            assertTrue(intermediatePrompt.contains("start directly with actionable configuration, CLI workflows, and real infrastructure patterns"))
        }

        val programmingPrompt = Prompts.syllabusGenerationPrompt(
            topic = "Data Structures & Algorithms in Kotlin",
            userLevel = "BEGINNER",
            diagnosticSummary = "CS fundamentals"
        )
        assertTrue(programmingPrompt.contains("Core Language Mechanics, Data Structures & Standard Algorithms."))
        assertFalse(programmingPrompt.contains("TOOLING, CLOUD & DEVOPS INFRASTRUCTURE"))
    }

    @Test
    fun testEmptyVsPopulatedKeyConceptsLine() {
        val levels = listOf("BEGINNER", "INTERMEDIATE", "ADVANCED")
        for (level in levels) {
            val emptyCs = Prompts.chapterContentPrompt(
                courseTitle = "Kotlin Deep Dive",
                topic = "Kotlin",
                userLevel = level,
                moduleTitle = "Module 1",
                chapterTitle = "Coroutines",
                chapterSummary = "Structured concurrency basics",
                keyConcepts = listOf("", "   "),
                otherChapterTitles = emptyList(),
                domain = AcademicDomain.SOFTWARE_AND_CS
            )
            assertFalse("$level CS must omit blank Key Concepts line", emptyCs.contains("Key Concepts:"))

            val emptyNonCs = Prompts.chapterContentPrompt(
                courseTitle = "World History",
                topic = "Roman Empire",
                userLevel = level,
                moduleTitle = "Module 1",
                chapterTitle = "Pax Romana",
                chapterSummary = "Two centuries of relative stability",
                keyConcepts = emptyList(),
                otherChapterTitles = emptyList(),
                domain = AcademicDomain.HISTORY_GEOPOLITICS_AND_SOCIAL
            )
            assertFalse("$level non-CS must omit blank Key Concepts line", emptyNonCs.contains("Key Concepts:"))

            val populated = Prompts.chapterContentPrompt(
                courseTitle = "Kotlin Deep Dive",
                topic = "Kotlin",
                userLevel = level,
                moduleTitle = "Module 1",
                chapterTitle = "Coroutines",
                chapterSummary = "Structured concurrency basics",
                keyConcepts = listOf("Dispatchers", "SupervisorJob"),
                otherChapterTitles = emptyList(),
                domain = AcademicDomain.SOFTWARE_AND_CS
            )
            assertTrue("$level CS must include populated Key Concepts", populated.contains("Key Concepts: Dispatchers, SupervisorJob"))
        }
    }

    @Test
    fun testToolingSyllabusRemovesDuplicateConceptualChapterRule() {
        val target = "do not include a conceptual-background chapter"
        val intermediate = Prompts.syllabusGenerationPrompt("Terraform Operations", "INTERMEDIATE", "Experienced")
        val advanced = Prompts.syllabusGenerationPrompt("Kubernetes Operations", "ADVANCED", "SRE")
        val beginner = Prompts.syllabusGenerationPrompt("Docker Compose", "BEGINNER", "New")

        assertEquals(1, Regex(Regex.escape(target), RegexOption.IGNORE_CASE).findAll(intermediate).count())
        assertEquals(1, Regex(Regex.escape(target), RegexOption.IGNORE_CASE).findAll(advanced).count())
        assertEquals(0, Regex(Regex.escape(target), RegexOption.IGNORE_CASE).findAll(beginner).count())
    }

    @Test
    fun testAdjacentChapterContinuityClause() {
        val prompt = Prompts.chapterContentPrompt(
            courseTitle = "Terraform",
            topic = "Terraform",
            userLevel = "INTERMEDIATE",
            moduleTitle = "Module 2",
            chapterTitle = "Remote State Locking",
            chapterSummary = "Prevent concurrent applies",
            keyConcepts = emptyList(),
            otherChapterTitles = emptyList(),
            previousChapterSummary = "Local State Basics — Introduces terraform.tfstate",
            nextChapterSummary = "Workspaces — Isolates dev/prod environments"
        )
        assertTrue(prompt.contains("CHAPTER CONTINUITY:"))
        assertTrue(prompt.contains("Previous chapter: Local State Basics"))
        assertTrue(prompt.contains("Do NOT re-introduce or re-teach basics already covered"))
        assertTrue(prompt.contains("Next chapter: Workspaces"))
        assertTrue(prompt.contains("Do NOT bleed into or prematurely cover the next chapter"))

        val withoutNeighbors = Prompts.chapterContentPrompt(
            courseTitle = "Terraform",
            topic = "Terraform",
            userLevel = "INTERMEDIATE",
            moduleTitle = "Module 2",
            chapterTitle = "Remote State Locking",
            chapterSummary = "Prevent concurrent applies",
            keyConcepts = emptyList(),
            otherChapterTitles = emptyList()
        )
        assertFalse(withoutNeighbors.contains("CHAPTER CONTINUITY:"))
    }

    @Test
    fun testWikiLinkingPrioritizesSameModuleThenBackfillsUpTo25() {
        val sameModule = listOf("Same 1", "Same 2", "Same 3")
        val others = (1..30).map { "Other $it" } + listOf("same 2")
        val block = Prompts.chapterContentPrompt(
            courseTitle = "Kubernetes",
            topic = "Kubernetes",
            userLevel = "INTERMEDIATE",
            moduleTitle = "Module 1",
            chapterTitle = "Deployments",
            chapterSummary = "Rolling updates",
            keyConcepts = emptyList(),
            otherChapterTitles = others,
            sameModuleChapterTitles = sameModule
        )
        val lines = block.substringAfter("same-module chapters listed first):").substringBefore("Always inject").lines().filter { it.startsWith("- ") }
        assertEquals(25, lines.size)
        assertEquals(listOf("- Same 1", "- Same 2", "- Same 3"), lines.take(3))
        assertEquals("- Other 1", lines[3])
        assertEquals(1, lines.count { it.equals("- Same 2", ignoreCase = true) })
    }

    @Test
    fun testMathBlueprintRespectsAllowCodeInNonCsAndPersonaDeduplication() {
        val defaultMath = Prompts.buildDomainPedagogicalBlueprint(AcademicDomain.MATH_AND_PHYSICAL_SCIENCES, "INTERMEDIATE")
        assertFalse(defaultMath.contains("unless explicitly requested"))
        assertTrue(defaultMath.contains("STRICT NON-PROGRAMMING RULE:"))

        val codeAllowedMath = Prompts.buildDomainPedagogicalBlueprint(
            AcademicDomain.MATH_AND_PHYSICAL_SCIENCES,
            "INTERMEDIATE",
            allowCode = true
        )
        assertTrue(codeAllowedMath.contains("CODE ALLOWED:"))
        assertFalse(codeAllowedMath.contains("STRICT NON-PROGRAMMING RULE:"))

        val diag = Prompts.diagnosticInterviewPrompt("Rust")
        val syll = Prompts.syllabusGenerationPrompt("Rust", "INTERMEDIATE", "Goal")
        val exp = Prompts.expandCoursePrompt("Rust", "Rust", "INTERMEDIATE", listOf("Module 1: Basics" to listOf("Ownership"), "Module 2: Traits" to listOf("Generics")))
        val ch = Prompts.buildBeginnerChapterPrompt("Rust", "Rust", "Module 1", "Ownership", "Borrow checker", emptyList(), emptyList(), AcademicDomain.SOFTWARE_AND_CS)
        assertFalse(diag.contains("You are openED"))
        assertFalse(syll.contains("You are openED"))
        assertFalse(exp.contains("You are openED"))
        assertFalse(ch.contains("You are openED"))
        assertTrue(ch.contains("Provide 3 progressive, fully runnable"))
        assertTrue(ch.contains("OUTPUT FORMAT: Stream the full lesson content directly in Markdown."))
        assertTrue(exp.contains("starting at Module 3 and Module 4"))
        assertTrue(exp.contains("Do NOT repeat, paraphrase, or overlap"))
        assertTrue(diag.contains("Return raw JSON only."))
        assertTrue(syll.contains("Return raw JSON only."))
    }
}
