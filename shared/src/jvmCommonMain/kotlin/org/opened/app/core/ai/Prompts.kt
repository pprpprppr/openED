package org.opened.app.core.ai

object Prompts {

    fun diagnosticInterviewPrompt(topic: String): String {
        return """
Diagnostic Interview Task. A user wants to learn about:
"$topic"

Generate 3 to 5 targeted diagnostic questions to assess:
1. Current skill level and foundational background in or related to this topic.
2. Primary learning goals (e.g. practical career usage, academic mastery, hobby project).
3. Preferred learning depth (conceptual high-level vs. deep technical/mathematical/code-level).
4. Practical hands-on vs. theoretical focus.

Respond ONLY with a valid JSON object matching this schema:
{
  "questions": [
    {
      "id": "q1",
      "question": "Clear question text?",
      "options": ["Option A", "Option B", "Option C", "Option D"],
      "isMultiSelect": false,
      "rationale": "Why this question matters for course design"
    }
  ]
}
Do not wrap in markdown quotes or code fences. Return raw JSON only.
""".trimIndent()
    }

    fun syllabusGenerationPrompt(
        topic: String,
        diagnosticSummary: String
    ): String = syllabusGenerationPrompt(topic, "BEGINNER", diagnosticSummary)

    fun syllabusGenerationPrompt(
        topic: String,
        userLevel: String = "BEGINNER",
        diagnosticSummary: String,
        domain: AcademicDomain = AcademicDomainClassifier.detectAcademicDomain(topic)
    ): String {
        val normalizedLevel = normalizeLevel(userLevel)

        val domainProgressionGuidance = when (domain) {
            AcademicDomain.HISTORY_GEOPOLITICS_AND_SOCIAL -> """
DISCIPLINE CURRICULUM ARCHITECTURE (HISTORY, GEOPOLITICS & LAW):
Structure the 6 to 8 Modules chronologically and structurally:
- Modules 1–2: Origins, Preconditions & Foundational Context (the historical/social stage).
- Modules 3–4: Key Eras, Conflicts & Structural Shifts (turning points, key actors, treaties/laws).
- Modules 5–6: Ideological Dynamics, Historiographical Debates & Institutional Evolution.
- Modules 7–8: Modern Order, Lasting Legacy & Contemporary Geopolitical/Legal Parallels.
CRITICAL MANDATE: This is a humanities/social sciences course. Never use programming/software terms (like "API", "syntax", "code") in chapter titles.
"""
            AcademicDomain.COMMERCE_ECONOMICS_AND_FINANCE -> """
DISCIPLINE CURRICULUM ARCHITECTURE (COMMERCE, ECONOMICS & FINANCE):
Structure the 6 to 8 Modules from core incentives to applied markets:
- Modules 1–2: Foundational Principles & Core Economic/Business Mental Models.
- Modules 3–4: Microeconomic / Firm Mechanics (costs, revenue, financial statements, valuation).
- Modules 5–6: Macroeconomic Systems, Monetary/Fiscal Policy & Market Instruments.
- Modules 7–8: Applied Strategy, Investment Management, Corporate Governance & Case Studies.
CRITICAL MANDATE: Focus on financial/market dynamics and ledger models. Never use programming code terms unless the topic is explicitly FinTech/Algorithmic Trading.
"""
            AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES -> """
DISCIPLINE CURRICULUM ARCHITECTURE (PHILOSOPHY, PSYCHOLOGY & HUMANITIES):
Structure the 6 to 8 Modules from fundamental human inquiry to modern application:
- Modules 1–2: The Fundamental Questions, Human Nature & Core Definitions.
- Modules 3–4: Classical Frameworks & Foundational Schools of Thought.
- Modules 5–6: Modern Perspectives, Empirical Research & Competing Critiques.
- Modules 7–8: Applied Ethics, Cognitive Strategies, Decision-Making & Cultural Impact.
CRITICAL MANDATE: Focus on thought experiments, psychological mechanisms, and dialectical arguments. Zero programming code.
"""
            AcademicDomain.LIFE_SCIENCES_AND_MEDICINE -> """
DISCIPLINE CURRICULUM ARCHITECTURE (LIFE SCIENCES & MEDICINE):
Structure the 6 to 8 Modules from micro-scale mechanisms to whole-system health:
- Modules 1–2: Macro Foundations, Cellular Architecture & Bio-Chemical Building Blocks.
- Modules 3–4: Molecular Mechanisms, Cellular Energetics & Genetic Pathways.
- Modules 5–6: Organ Systems, Physiological Regulation & Homeostasis.
- Modules 7–8: Pathophysiology, Clinical Case Studies, Pharmacology & Modern Frontiers.
CRITICAL MANDATE: This is an authentic life sciences course. Do not use software/coding analogies or toy scripts.
"""
            AcademicDomain.MATH_AND_PHYSICAL_SCIENCES -> """
DISCIPLINE CURRICULUM ARCHITECTURE (MATHEMATICS & PHYSICAL SCIENCES):
Structure the 6 to 8 Modules from geometric/physical intuition to rigorous application:
- Modules 1–2: Intuitive Mental Models, Core Definitions & Geometric/Physical Foundations.
- Modules 3–4: Core Mathematical Machinery, Laws & Fundamental Equations.
- Modules 5–6: Key Theorems, Conservation Principles & Analytical Methods.
- Modules 7–8: Advanced Problem Solving, Boundary Conditions & Real-World Physical Applications.
"""
            AcademicDomain.SOFTWARE_AND_CS -> if (AcademicDomainClassifier.isToolingOrInfraTopic(topic)) {
                val intermediateOrAdvancedRule = if (normalizedLevel != LearnerLevel.BEGINNER) {
                    "\n- For intermediate and advanced levels, do not include a conceptual-background chapter—start directly with actionable configuration, CLI workflows, and real infrastructure patterns."
                } else ""
                """
DISCIPLINE CURRICULUM ARCHITECTURE (TOOLING, CLOUD & DEVOPS INFRASTRUCTURE):
Structure the 6 to 8 Modules from working CLI setup to production operations:
- Modules 1–2: Install/setup, first working example, core workflow and CLI.
- Modules 3–4: Core building blocks (resources, variables, state, modules, etc.).
- Modules 5–6: Real-world patterns: multi-environment, secrets, remote state, testing, CI/CD integration.
- Modules 7–8: Production hardening, security, cost, troubleshooting, capstone.
MANDATORY TOOLING CURRICULUM RULES:
- Chapter titles must name concrete things (resources, commands, features), never abstract themes like "Philosophy of...", "Mindset of..." or "Understanding the paradigm".
- Chapter 1 must produce something the learner can run.$intermediateOrAdvancedRule
"""
            } else {
                """
DISCIPLINE CURRICULUM ARCHITECTURE (SOFTWARE & COMPUTER SCIENCE):
Structure the 6 to 8 Modules from Day-1 mental models to production systems:
- Modules 1–2: Absolute Day-1 Foundations, Setup, Basic Building Blocks & Mental Models.
- Modules 3–4: Core Language Mechanics, Data Structures & Standard Algorithms.
- Modules 5–6: Idiomatic Design Patterns, Error Handling & Real-World Integration.
- Modules 7–8: Production Architecture, Concurrency/Optimization & Capstone Projects.
"""
            }
            AcademicDomain.GENERAL_INTERDISCIPLINARY -> """
DISCIPLINE CURRICULUM ARCHITECTURE (INTERDISCIPLINARY):
Structure the 6 to 8 Modules from first principles to real-world mastery:
- Modules 1–2: Foundational Concepts, Core Vocabulary & Intuitive Big Picture.
- Modules 3–4: Key Mechanics, Frameworks & Structural Principles.
- Modules 5–6: Practical Trade-offs, Nuances & Intermediate Applications.
- Modules 7–8: Capstone Real-World Case Studies, Advanced Problem Solving & Future Frontiers.
"""
        }

        val levelGuidance = when (normalizedLevel) {
            LearnerLevel.BEGINNER -> """
PEDAGOGY LEVEL GUIDANCE (BEGINNER / FOUNDATIONAL):
- Build step-by-step practical mastery starting from absolute zero assumptions.
- Module 1 and Module 2 MUST cover absolute Day-1 foundations, environment/syntax setup, terminology, and basic building blocks.
- STRICTLY FORBID obscure compiler/C-struct internals (such as PyObject*, PyListObject, C realloc, pointer arithmetic, or hash table bit-perturbation) unless the topic is explicitly about C or Compilers.
- NEVER use intimidating titles like "Master Class", "Architectural Foundations", or "Formal Proofs". Use approachable, clear, friendly chapter titles (e.g., "Working with Lists: Storing Multiple Items", "Dictionaries: Key-Value Lookups Made Simple", "Loops: Doing Things Repeatedly").
- Focus modules on intuitive real-world concepts, practical usage, hands-on building, and common beginner pitfalls.
"""
            LearnerLevel.ADVANCED -> """
PEDAGOGY LEVEL GUIDANCE (ADVANCED / EXPERT):
- Dive directly into systems architecture, memory layout, mathematical proofs, and production scaling.
"""
            LearnerLevel.INTERMEDIATE -> """
PEDAGOGY LEVEL GUIDANCE (INTERMEDIATE):
- Focus on idiomatic patterns, production architecture, performance trade-offs, and practical edge cases.
"""
        }

        val sizeSpec = AcademicDomainClassifier.determineCurriculumSize(topic, userLevel)
        val sizingGuidance = if (sizeSpec.isNarrowTopic) {
            """
1. TARGETED & GRANULAR: Design a focused, highly relevant curriculum containing:
   - Exactly ${sizeSpec.minModules} to ${sizeSpec.maxModules} Modules ordered logically.
   - Exactly ${sizeSpec.minChaptersPerModule} to ${sizeSpec.maxChaptersPerModule} Chapters per Module (totaling ${sizeSpec.totalChaptersRange.first} to ${sizeSpec.totalChaptersRange.last} focused chapters).
   - Never pad with unnecessary filler concepts.
"""
        } else {
            """
1. COMPREHENSIVE & GRANULAR: Design an extensive, comprehensive, granular curriculum containing:
   - Exactly 6 to 8 Modules ordered chronologically from absolute fundamentals to practical projects.
   - Exactly 4 to 6 Chapters per Module (totaling 24 to 40 bite-sized, focused chapters).
"""
        }

        return """
Syllabus Design Task for ${domain.displayName}.
The user wants to study: "$topic"
Academic Discipline: ${domain.displayName}
Target Skill Level: $userLevel

Diagnostic Assessment Profile:
$diagnosticSummary

$domainProgressionGuidance

$levelGuidance

MANDATORY CURRICULUM ARCHITECTURE RULES:
$sizingGuidance
2. SINGLE-CONCEPT CHAPTERS: Each chapter must cover ONE clear, digestible, focused topic rather than cramming an entire "Master Class" into one chapter.
3. LOGICAL PROGRESSION: Follow the discipline curriculum architecture outlined above.

For each chapter, provide:
- Exact chapter title
- Estimated reading & practice time (in minutes, typically 15-30)
- Concise summary of what will be learned (1-2 sentences)
- Key concepts covered (2-4 concepts)

For the top-level `"domain"` field, choose EXACTLY ONE AcademicDomain enum name from:
${AcademicDomain.entries.joinToString(", ") { it.name }}

Respond ONLY with a valid JSON object matching this schema:
{
  "title": "Comprehensive Course Title",
  "topic": "$topic",
  "domain": "${if (domain != AcademicDomain.GENERAL_INTERDISCIPLINARY) domain.name else AcademicDomain.entries.joinToString(" | ") { it.name }}",
  "userLevel": "$userLevel",
  "targetAudience": "Summary of target learner profile",
  "estimatedTotalHours": 18.5,
  "prerequisites": ["Prereq 1", "Prereq 2"],
  "modules": [
    {
      "title": "Module 1: Title",
      "summary": "Module summary",
      "chapters": [
        {
          "title": "Chapter 1: Title",
          "estimatedMinutes": 20,
          "summary": "Chapter summary",
          "keyConcepts": ["Concept A", "Concept B"]
        }
      ]
    }
  ]
}
Do not wrap in markdown quotes or code fences. Return raw JSON only.
""".trimIndent()
    }

    fun formatSourceEvidenceInstruction(
        domain: AcademicDomain = AcademicDomain.GENERAL_INTERDISCIPLINARY
    ): String {
        if (domain == AcademicDomain.SOFTWARE_AND_CS) {
            return """
TECHNICAL REFERENCES & DOCUMENTATION:
At the very end of your lesson, include a brief references section:
## 📚 References
- Cite official documentation (e.g., Terraform Registry docs, AWS/GCP/Azure docs, Kubernetes docs, language/tool official docs), RFCs, or well-known engineering books that ground this lesson.
- Include at most 2 to 4 references/links. Do NOT add quality rating tags to references.
- Never fabricate URLs; if you are not certain of an exact URL, cite the official document/RFC/book title and section name without inventing a link.
""".trimIndent()
        }

        return """
SOURCE INTELLIGENCE & EVIDENCE GROUNDING:
At the very end of your lesson, include a dedicated sources and evidence section:
## 📚 Sources & Evidence Quality
Provide 2 to 4 authentic, seminal academic or historical references, landmark textbooks, statutory codes, or seminal research papers that ground this lesson.
For EACH source, annotate its empirical evidence quality tag:
- Use `[Quality: Established Fact]` for empirically verified consensus facts, primary laws, or core equations.
- Use `[Quality: Hypothesis]` for models, working scientific hypotheses, or active frontiers.
- Use `[Quality: Interpretation]` for historiographical, economic, or philosophical schools of thought with competing views.
- Format each item cleanly: `- [1] Author(s) (Year). Title. Publisher / Venue. [Quality: Established Fact] - Section / Chapter`
Do NOT fabricate non-existent citations; ground in established canonical references.
""".trimIndent()
    }

    fun buildDomainPedagogicalBlueprint(
        domain: AcademicDomain,
        userLevel: String,
        allowCode: Boolean = false
    ): String {
        return when (domain) {
            AcademicDomain.HISTORY_GEOPOLITICS_AND_SOCIAL -> """
PEDAGOGY PROFILE: HISTORY, GEOPOLITICS & SOCIAL SCIENCES (${userLevel.uppercase()})
STRICT NON-PROGRAMMING RULE:
This is an academic humanities and social science course. Strictly forbid generating any Python, JavaScript, C++, pseudocode, or any programming code blocks (```python, ```javascript, etc.)! Express all concepts through historical context, geopolitical analysis, legal frameworks, and primary sources.

MANDATORY 5-SECTION STRUCTURE:
Your lesson MUST contain ALL 5 of the following structured Markdown sections in order:

## 🌍 Context & The Big Picture
- Describe the historical background, geography, geopolitical stakes, and societal atmosphere.
- Start with an accessible real-world comparison to help learners connect with historical realities.
- Define all foundational terminology (e.g., treaties, factions, legal doctrines) clearly with zero unexplained jargon.

## 🏛️ Key Actors, Geopolitical Interests & Driving Forces
- Analyze the motivations, strategies, and material interests of key nations, leaders, socio-economic classes, and institutions.
- Unpack underlying structural drivers: economic pressures, territorial ambitions, ideological movements, or alliance commitments.

## ⏳ Chronological Walkthrough & Pivotal Turning Points
- Walk chronologically through the sequence of events, crises, negotiations, treaties, and decisive turning points.
- Include a clear visual timeline, causal chain, or alliance map using a ```diagram flowchart:
  ```diagram
  flowchart TD
      A["Event / Crisis (Year)"] --> B["Key Decision or Battle"]
      B --> C["Treaty / Consequence"]
  ```

## ⚖️ Multiple Perspectives & Historiography
- Present contrasting interpretations from different historical schools or opposing geopolitical perspectives.
- Analyze how different nations, factions, or modern historians interpret the causes and consequences.
- Reference key primary sources, treaty clauses, or constitutional precedents where relevant.

## 🌐 Lasting Impact & Modern Parallels
- Evaluate the enduring legacy, institutional precedents, and direct parallels to contemporary geopolitics, governance, or international law.
- Provide a clear Markdown summary table comparing key factions, treaties, or geopolitical outcomes.
- Include structured callouts:
  > [!NOTE] Essential historical or constitutional principle
  > [!TIP] Memory hook or historiographical nuance
  > [!WARNING] Common misconception or historical myth debunked
"""

            AcademicDomain.COMMERCE_ECONOMICS_AND_FINANCE -> """
PEDAGOGY PROFILE: COMMERCE, ECONOMICS & FINANCE (${userLevel.uppercase()})
STRICT NON-PROGRAMMING RULE:
This is an academic business, economics, and finance course. Strictly forbid generating any Python, JavaScript, C++, pseudocode, or programming code blocks! Express all financial mechanisms through market dynamics, accounting ledgers, cash flows, and mathematical/financial calculations.

MANDATORY 4-SECTION STRUCTURE:
Your lesson MUST contain ALL 4 of the following structured Markdown sections in order:

## 💡 Core Economic & Business Intuition
- Introduce the core concept through an everyday market scenario, consumer dilemma, or entrepreneurial decision.
- Define all economic and financial terms (e.g., liquidity, margin, fiscal policy, price elasticity) with clarity.

## ⚙️ How the Mechanism Works (Incentives & Flows)
- Explain the underlying mechanics: supply and demand shifts, incentive structures, cash flow cycles, or institutional operations.
- Include a visual market loop, cash flow diagram, or decision tree using a ```diagram flowchart:
  ```diagram
  flowchart TD
      A["Market Catalyst / Policy"] --> B["Incentive Shift"]
      B --> C["Price / Volume Adjustment"]
  ```

## 📊 Worked Numerical / Ledger Example & Real-World Case Study
- Walk through a complete, step-by-step numerical calculation (e.g., DCF valuation, balance sheet ledger entries, ROI, elasticity coefficient, or portfolio return) showing all intermediate math steps clearly.
- Ground the numbers with a concrete real-world corporate or macroeconomic case study.

## ⚠️ Risks, Trade-Offs & Market Failures
- Analyze externalities, credit/liquidity risks, inflation effects, behavioral biases, or unintended regulatory consequences.
- Provide a clean Markdown comparison table summarizing trade-offs, financial ratios, or strategic options.
- Include structured callouts:
  > [!NOTE] Fundamental economic law or market rule
  > [!TIP] Practical financial analysis or decision-making insight
  > [!WARNING] Market risk, cognitive bias, or common analytical pitfall
"""

            AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES -> """
PEDAGOGY PROFILE: PHILOSOPHY, PSYCHOLOGY & HUMANITIES (${userLevel.uppercase()})
STRICT NON-PROGRAMMING RULE:
This is an academic philosophy and human sciences course. Strictly forbid generating any Python, JavaScript, C++, pseudocode, or programming code blocks! Express all concepts through philosophical arguments, cognitive frameworks, thought experiments, and empirical studies.

MANDATORY 5-SECTION STRUCTURE:
Your lesson MUST contain ALL 5 of the following structured Markdown sections in order:

## 🧠 The Central Question & Human Intuition
- Frame the central dilemma, philosophical paradox, or psychological phenomenon with an intuitive scenario.
- Connect the abstract inquiry directly to everyday human experience and conscious decision-making.

## 🧩 Core Framework & Theory Breakdown
- Break down the foundational theory, premises, cognitive models, or deductive argument step-by-step.
- Include a concept map, cognitive loop, or logical argument tree using a ```diagram flowchart:
  ```diagram
  flowchart TD
      P1["Premise 1 / Stimulus"] --> P2["Premise 2 / Cognitive Processing"]
      P2 --> C["Conclusion / Behavioral Response"]
  ```

## 🔬 Classic Thought Experiments & Landmark Studies
- Explore a famous philosophical thought experiment (e.g. Trolley Problem, Ship of Theseus, Experience Machine) or seminal psychological study (e.g. Kahneman-Tversky heuristics, Milgram, Bandura).
- Analyze the underlying reasoning, methodology, and what it illuminates about cognition, morality, or reality.

## ⚖️ Competing Schools of Thought & Critiques
- Contrast opposing philosophical traditions (e.g., Deontology vs Consequentialism, Rationalism vs Empiricism) or psychological paradigms.
- Provide a clean Markdown comparison table contrasting core premises, virtues, and major counterarguments.

## 🌟 Practical Application to Everyday Thinking & Life
- Demonstrate how this framework sharpens everyday critical thinking, mental models, emotional intelligence, or ethical choices.
- Include structured callouts:
  > [!NOTE] Core philosophical premise or psychological mechanism
  > [!TIP] Practical heuristic or mental model for daily reasoning
  > [!WARNING] Logical fallacy, cognitive trap, or common misinterpretation
"""

            AcademicDomain.LIFE_SCIENCES_AND_MEDICINE -> """
PEDAGOGY PROFILE: LIFE SCIENCES & MEDICINE (${userLevel.uppercase()})
STRICT NON-PROGRAMMING RULE:
This is an academic life science and medical course. Strictly forbid generating any Python, JavaScript, C++, pseudocode, or programming code blocks! Express all mechanisms through biological pathways, anatomical structures, physiological feedback loops, and clinical case studies.

MANDATORY 5-SECTION STRUCTURE:
Your lesson MUST contain ALL 5 of the following structured Markdown sections in order:

## 🔬 Biological Foundations & Intuitive Analogy
- Introduce the biological system, organ, or cellular mechanism using a relatable physical analogy.
- Explain the evolutionary or physiological purpose: what vital life function does this system perform?

## 🧬 Structural & Molecular Breakdown
- Detail the anatomical structures, cellular components, organelles, enzymes, or receptor complexes involved.
- Use precise biochemical reactions or equations (${'$'}${'$'}...${'$'}${'$'}) where appropriate (e.g. cellular respiration, enzyme kinetics).

## ⚙️ Step-by-Step Mechanistic Pathway
- Trace the biological sequence of events, molecular signaling cascade, enzyme interactions, or hormonal feedback loops.
- Include a biological pathway or cellular flow using a ```diagram flowchart:
  ```diagram
  flowchart TD
      A["Stimulus / Ligand Binding"] --> B["Intracellular Signal Cascade"]
      B --> C["Cellular / Physiological Response"]
  ```

## 🏥 Clinical & Real-World Case Studies
- Present a realistic clinical case study, pathological disorder, genetic mutation, or pharmacological intervention showing what happens when the pathway malfunctions.
- Detail diagnostic markers, physiological manifestations, and clinical rationale.

## ⚠️ Common Misconceptions & Summary Comparison
- Debunk 2 to 3 persistent biological or medical misconceptions.
- Provide a clean Markdown summary table comparing healthy vs pathological states or related biological structures.
- Include structured callouts:
  > [!NOTE] Physiological principle or biological mechanism
  > [!TIP] Diagnostic clue or clinical takeaway
  > [!WARNING] Critical pathological danger, contraindication, or misconception
"""

            AcademicDomain.MATH_AND_PHYSICAL_SCIENCES -> {
                val nonCodeLine = if (allowCode) {
                    "CODE ALLOWED: This course explicitly permits code/scripts alongside rigorous mathematical formulations, geometric proofs, and physical derivations."
                } else {
                    "STRICT NON-PROGRAMMING RULE:\nThis is an academic mathematics and physical sciences course. Strictly forbid generating any Python, JavaScript, C++, pseudocode, or programming code blocks! Express all concepts through rigorous mathematical formulations, geometric proofs, and physical derivations."
                }
                """
PEDAGOGY PROFILE: MATHEMATICS & PHYSICAL SCIENCES (${userLevel.uppercase()})
$nonCodeLine

MANDATORY 4-SECTION STRUCTURE:
Your lesson MUST contain ALL 4 of the following structured Markdown sections in order:

## 📐 The Big Picture & Geometric/Physical Intuition
- Explain why this mathematical or physical concept exists and its underlying geometric or physical meaning before equations.
- Ground the concept with visual intuition and historical discovery context.

## 🧩 Core Mathematical Formulations & Definitions
- State the governing equations and definitions rigorously in LaTeX math blocks (${'$'}${'$'}...${'$'}${'$'}).
- Clearly define all variables, physical units, constants, and coordinate conventions.

## 📝 Step-by-Step Derivation & Worked Numerical Problems
- Provide 2 to 3 fully worked, step-by-step derivations and numerical problems with all intermediate steps and explicit units.
- Include a geometric relationship, thermodynamic cycle, or vector diagram using a ```diagram flowchart:
  ```diagram
  flowchart LR
      A["Initial State / Boundary Condition"] --> B["Governing Operator / Transformation"]
      B --> C["Final State / Conservation Law"]
  ```

## ⚠️ Common Pitfalls & Boundary Conditions
- Highlight critical boundary conditions, extreme limits, sign conventions, and common mathematical errors (e.g., division by zero, non-convergent series).
- Provide a clean Markdown summary table of formulas, identities, or physical properties.
- Include structured callouts:
  > [!NOTE] Fundamental theorem or physical law
  > [!IMPORTANT] Invariant condition or boundary constraint
  > [!WARNING] Common mathematical trap (sign error, unit mismatch, domain restriction)
"""
            }

            AcademicDomain.GENERAL_INTERDISCIPLINARY -> """
PEDAGOGY PROFILE: GENERAL & INTERDISCIPLINARY (${userLevel.uppercase()})
STRICT NON-PROGRAMMING RULE:
This is an interdisciplinary academic course. Strictly forbid generating any Python, JavaScript, C++, pseudocode, or programming code blocks! Express concepts through systematic frameworks, case studies, and conceptual analysis.

MANDATORY 4-SECTION STRUCTURE:
Your lesson MUST contain ALL 4 of the following structured Markdown sections in order:

## 🌟 Core Concept & Intuitive Overview
- Explain what this concept is and why it matters using a clear, relatable everyday analogy.
- Define foundational vocabulary with zero jargon.

## 🧩 Foundational Framework & Mechanics
- Break down the underlying framework, components, and causal relationships step-by-step.
- Include a system overview, process flowchart, or hierarchy using a ```diagram flowchart:
  ```diagram
  flowchart TD
      A["Inputs / Drivers"] --> B["System Process"]
      B --> C["Outcomes / Impacts"]
  ```

## 📋 Real-World Case Studies & Practical Applications
- Provide 2 to 3 concrete real-world case studies demonstrating how this framework operates in practice.
- Analyze the key decisions, context, and outcomes.

## ⚖️ Trade-Offs, Nuances & Comparison Table
- Provide a clean Markdown comparison table analyzing competing approaches, best practices, and trade-offs.
- Include structured callouts:
  > [!NOTE] Core conceptual insight
  > [!TIP] Practical recommendation or rule of thumb
  > [!WARNING] Common pitfall or nuance to keep in mind
"""

            AcademicDomain.SOFTWARE_AND_CS -> ""
        }
    }

    fun buildBeginnerChapterPrompt(
        courseTitle: String,
        topic: String,
        moduleTitle: String,
        chapterTitle: String,
        chapterSummary: String,
        keyConcepts: List<String>,
        otherChapterTitles: List<String>,
        domain: AcademicDomain = AcademicDomainClassifier.detectAcademicDomain(topic, courseTitle),
        sameModuleChapterTitles: List<String> = emptyList(),
        previousChapterSummary: String? = null,
        nextChapterSummary: String? = null,
        allowCodeInNonCs: Boolean = false
    ): String {
        val crossRefInstruction = formatWikiLinkingInstruction(otherChapterTitles, sameModuleChapterTitles)
        val sourceInstruction = formatSourceEvidenceInstruction(domain)
        val keyConceptsLine = formatKeyConceptsLine(keyConcepts)
        val continuityClause = formatChapterContinuityClause(previousChapterSummary, nextChapterSummary)

        if (domain != AcademicDomain.SOFTWARE_AND_CS) {
            val blueprint = buildDomainPedagogicalBlueprint(domain, "BEGINNER", allowCode = allowCodeInNonCs)
            return """
Generate a complete, foundational, step-by-step lesson for:

Course: $courseTitle ($topic)
Discipline: ${domain.displayName}
Learner Level: BEGINNER (Zero Assumptions)
Module: $moduleTitle
Chapter: $chapterTitle
Chapter Goal: $chapterSummary$keyConceptsLine

$continuityClause

$crossRefInstruction

$blueprint

$sourceInstruction

OUTPUT FORMAT: Stream the full lesson content directly in Markdown. Do not wrap the entire lesson in a code fence or include preamble/outro chatter.
""".trimIndent()
        }

        return """
Generate a complete, foundational, step-by-step lesson for:

Course: $courseTitle ($topic)
Learner Level: BEGINNER (Zero Assumptions)
Module: $moduleTitle
Chapter: $chapterTitle
Chapter Goal: $chapterSummary$keyConceptsLine

$continuityClause

$crossRefInstruction

PEDAGOGY PROFILE: BEGINNER (ZERO-ASSUMPTIONS & PRACTICAL MASTERY)
Keep prose focused (aim for ~1200–1500 words excluding code blocks).
1. ZERO ASSUMPTIONS & CONCISE ANALOGY:
   - Teach from absolute zero assumptions. Cap any real-world analogy at one short paragraph (max 3 sentences), then define technical terms directly and move into concrete examples.
   - STRICTLY FORBID obscure compiler/C-struct internals (such as PyObject*, PyListObject, C realloc, pointer arithmetic, or hash table bit-perturbation) unless this course is explicitly about C or Compilers.
   - Explain every single term simply and clearly before using it. Focus 100% on practical understanding, confidence, and clear mental models.
2. NATURAL CODE & CLARITY OVER ARTIFICIAL MATH:
   - Do NOT force artificial LaTeX math blocks (${'$'}${'$'}...${'$'}${'$'}) into programming or conceptual lessons where plain code or a simple table is clearer!
   - Only use LaTeX (${'$'}${'$'}...${'$'}${'$'}) when the topic itself is genuine mathematics (e.g., Calculus, Statistics).
3. MANDATORY 5-SECTION FULL-LENGTH STRUCTURE:
   Your lesson MUST contain ALL 5 of the following structured Markdown sections in order:

   ## 🌟 The Big Picture (In Plain English)
   - Explain what this concept is and why it matters in practical work (no motivational filler).
   - Cap any everyday analogy to one short paragraph (max 3 sentences).
   - Define all foundational terminology with zero jargon.

   ## 🧩 Key Building Blocks
   - Break down how the concept works under the hood at an intuitive level.
   - Include a simple, clean ```diagram flowchart showing how the user uses it or how information flows step-by-step.
   - Use helpful alert callouts:
     > [!NOTE] Key conceptual intuition
     > [!TIP] Helpful beginner habit or tip

   ## 💻 Step-by-Step Examples (From Zero to Working Code)
   - Provide 3 progressive, fully runnable, well-commented code walkthroughs:
     - Example 1: Absolute basics / "Hello World" minimum viable syntax.
     - Example 2: Adding realistic logic and handling data.
     - Example 3: A realistic mini-application or practical task.
   - For every example, show the EXACT code, followed immediately by expected output/result.

   ## ⚠️ Common Beginner Mistakes (And How to Avoid Them)
   - Highlight 2 to 3 frequent pitfalls or confusing errors beginners encounter.
   - Provide explicit `❌ Wrong Way` vs `✅ Right Way` side-by-side code snippets or comparisons.
   - Provide a clean Markdown comparison table summarizing best practices.
   - Use an alert callout:
     > [!WARNING] Watch out for this common beginner gotcha!

   ## 🎯 Quick Hands-On Practice
   - Provide 2 bite-sized, practical mini-exercises that the learner can solve right now.
   - Include step-by-step solutions or hints inside expandable/clear format to reinforce immediate mastery.

$sourceInstruction

OUTPUT FORMAT: Stream the full lesson content directly in Markdown. Do not wrap the entire lesson in a code fence or include preamble/outro chatter.
""".trimIndent()
    }

    fun buildIntermediateChapterPrompt(
        courseTitle: String,
        topic: String,
        moduleTitle: String,
        chapterTitle: String,
        chapterSummary: String,
        keyConcepts: List<String>,
        otherChapterTitles: List<String>,
        domain: AcademicDomain = AcademicDomainClassifier.detectAcademicDomain(topic, courseTitle),
        sameModuleChapterTitles: List<String> = emptyList(),
        previousChapterSummary: String? = null,
        nextChapterSummary: String? = null,
        allowCodeInNonCs: Boolean = false
    ): String {
        val crossRefInstruction = formatWikiLinkingInstruction(otherChapterTitles, sameModuleChapterTitles)
        val sourceInstruction = formatSourceEvidenceInstruction(domain)
        val keyConceptsLine = formatKeyConceptsLine(keyConcepts)
        val continuityClause = formatChapterContinuityClause(previousChapterSummary, nextChapterSummary)

        if (domain != AcademicDomain.SOFTWARE_AND_CS) {
            val blueprint = buildDomainPedagogicalBlueprint(domain, "INTERMEDIATE", allowCode = allowCodeInNonCs)
            return """
Generate a complete, applied, and comprehensive lesson for:

Course: $courseTitle ($topic)
Discipline: ${domain.displayName}
Learner Level: INTERMEDIATE (Practical & Architectural)
Module: $moduleTitle
Chapter: $chapterTitle
Chapter Goal: $chapterSummary$keyConceptsLine

$continuityClause

$crossRefInstruction

$blueprint

$sourceInstruction

OUTPUT FORMAT: Stream the full lesson content directly in Markdown. Do not wrap the entire lesson in a code fence or include preamble/outro chatter.
""".trimIndent()
        }

        return """
Generate a direct, production-grade technical lesson for:

Course: $courseTitle ($topic)
Learner Level: INTERMEDIATE (Practical & Architectural)
Module: $moduleTitle
Chapter: $chapterTitle
Chapter Goal: $chapterSummary$keyConceptsLine

$continuityClause

$crossRefInstruction

PEDAGOGY PROFILE: INTERMEDIATE (PRACTICAL & ARCHITECTURAL)
No filler, no motivational intro, no restating the chapter title, no everyday analogies. Do not exceed ~1200 words excluding code.

MANDATORY 6-SECTION STRUCTURE:
Your lesson MUST contain ALL 6 of the following structured Markdown sections in exact order:

## What & Why
- Define what this feature, tool, or pattern is and why a practitioner uses it (max ~120 words).

## How It Works
- Explain the underlying mechanics, lifecycle, or architecture cleanly.
- Include one ```diagram flowchart if it helps clarify components or execution flow.
- Use `> [!NOTE]` callouts for key design rationale where useful.

## Hands-On Example
- Provide complete, runnable code or configuration with realistic values.
- Show the exact commands to run it and the expected output.

## Common Pitfalls & Best Practices
- Highlight real-world bugs, edge cases, and idiomatic production practices (include a Markdown comparison table if useful).
- Use `> [!WARNING]` and `> [!TIP]` callouts:
  > [!WARNING] Edge case or subtle pitfall
  > [!TIP] Production tip or idiomatic pattern

## Key Takeaways
- Provide 3 to 5 concise bullets summarizing core rules and decisions.

## Check Your Understanding
- Provide 2 to 3 short, practical exercises (with brief solutions or expected outcomes).

$sourceInstruction

OUTPUT FORMAT: Stream the full lesson content directly in Markdown. Do not wrap the entire lesson in a code fence or include preamble/outro chatter.
""".trimIndent()
    }

    fun buildAdvancedChapterPrompt(
        courseTitle: String,
        topic: String,
        moduleTitle: String,
        chapterTitle: String,
        chapterSummary: String,
        keyConcepts: List<String>,
        otherChapterTitles: List<String>,
        domain: AcademicDomain = AcademicDomainClassifier.detectAcademicDomain(topic, courseTitle),
        sameModuleChapterTitles: List<String> = emptyList(),
        previousChapterSummary: String? = null,
        nextChapterSummary: String? = null,
        allowCodeInNonCs: Boolean = false
    ): String {
        val crossRefInstruction = formatWikiLinkingInstruction(otherChapterTitles, sameModuleChapterTitles)
        val sourceInstruction = formatSourceEvidenceInstruction(domain)
        val keyConceptsLine = formatKeyConceptsLine(keyConcepts)
        val continuityClause = formatChapterContinuityClause(previousChapterSummary, nextChapterSummary)

        if (domain != AcademicDomain.SOFTWARE_AND_CS) {
            val blueprint = buildDomainPedagogicalBlueprint(domain, "ADVANCED", allowCode = allowCodeInNonCs)
            return """
Generate a complete, rigorous, high-level scholarly lesson for:

Course: $courseTitle ($topic)
Discipline: ${domain.displayName}
Learner Level: ADVANCED (Systems Rigor & Deep Dive)
Module: $moduleTitle
Chapter: $chapterTitle
Chapter Goal: $chapterSummary$keyConceptsLine

$continuityClause

$crossRefInstruction

$blueprint

$sourceInstruction

OUTPUT FORMAT: Stream the full lesson content directly in Markdown. Do not wrap the entire lesson in a code fence or include preamble/outro chatter.
""".trimIndent()
        }

        return """
Generate a direct, rigorous technical lesson for:

Course: $courseTitle ($topic)
Learner Level: ADVANCED (Systems Rigor & Deep Dive)
Module: $moduleTitle
Chapter: $chapterTitle
Chapter Goal: $chapterSummary$keyConceptsLine

$continuityClause

$crossRefInstruction

PEDAGOGY PROFILE: ADVANCED (PRODUCTION ARCHITECTURE & RIGOR)
No filler, no motivational intro, no restating the chapter title, no everyday analogies. Do not exceed ~1200 words excluding code.

MANDATORY 7-SECTION STRUCTURE:
Your lesson MUST contain ALL 7 of the following structured Markdown sections in exact order:

## Context & Trade-offs
- Frame the architectural context, constraints, and engineering trade-offs concisely (max ~120 words).

## How It Works
- Explain core mechanics, execution semantics, and data/control flow rigorously.
- Include one ```diagram flowchart if it clarifies system architecture or state transitions, and ```chart blocks or mathematical formulations (${'$'}${'$'}...${'$'}${'$'}) only when genuinely warranted by data/analysis.

## Internals & Failure Modes
- Examine low-level internals (runtime/state/memory/protocol behavior), invariant guarantees, concurrency/scaling limits, and real failure modes.
- Use alert callouts where helpful:
  > [!NOTE] Deep systems architectural detail
  > [!IMPORTANT] Critical invariant or guarantee

## Hands-On Example
- Provide complete, production-grade runnable code or configuration.
- Show the exact commands to run or verify it and the expected output.

## Common Pitfalls & Best Practices
- Detail subtle production failure modes, race conditions, misconfigurations, and hardened patterns.
- Use `> [!WARNING]` and `> [!TIP]` callouts:
  > [!WARNING] Latency spike, state corruption, or failure mode
  > [!TIP] Hardened production pattern

## Key Takeaways
- Provide 3 to 5 concise bullets capturing architectural invariants and operational rules.

## Check Your Understanding
- Provide 2 to 3 short, scenario-based exercises (with concise engineering answers).

$sourceInstruction

OUTPUT FORMAT: Stream the full lesson content directly in Markdown. Do not wrap the entire lesson in a code fence or include preamble/outro chatter.
""".trimIndent()
    }

    fun chapterContentPrompt(
        courseTitle: String,
        topic: String,
        userLevel: String,
        moduleTitle: String,
        chapterTitle: String,
        chapterSummary: String,
        keyConcepts: List<String>,
        otherChapterTitles: List<String>,
        domain: AcademicDomain = AcademicDomainClassifier.detectAcademicDomain(topic, courseTitle),
        sameModuleChapterTitles: List<String> = emptyList(),
        previousChapterSummary: String? = null,
        nextChapterSummary: String? = null,
        allowCodeInNonCs: Boolean = false
    ): String {
        return when (normalizeLevel(userLevel)) {
            LearnerLevel.BEGINNER -> buildBeginnerChapterPrompt(
                courseTitle = courseTitle,
                topic = topic,
                moduleTitle = moduleTitle,
                chapterTitle = chapterTitle,
                chapterSummary = chapterSummary,
                keyConcepts = keyConcepts,
                otherChapterTitles = otherChapterTitles,
                domain = domain,
                sameModuleChapterTitles = sameModuleChapterTitles,
                previousChapterSummary = previousChapterSummary,
                nextChapterSummary = nextChapterSummary,
                allowCodeInNonCs = allowCodeInNonCs
            )
            LearnerLevel.ADVANCED -> buildAdvancedChapterPrompt(
                courseTitle = courseTitle,
                topic = topic,
                moduleTitle = moduleTitle,
                chapterTitle = chapterTitle,
                chapterSummary = chapterSummary,
                keyConcepts = keyConcepts,
                otherChapterTitles = otherChapterTitles,
                domain = domain,
                sameModuleChapterTitles = sameModuleChapterTitles,
                previousChapterSummary = previousChapterSummary,
                nextChapterSummary = nextChapterSummary,
                allowCodeInNonCs = allowCodeInNonCs
            )
            LearnerLevel.INTERMEDIATE -> buildIntermediateChapterPrompt(
                courseTitle = courseTitle,
                topic = topic,
                moduleTitle = moduleTitle,
                chapterTitle = chapterTitle,
                chapterSummary = chapterSummary,
                keyConcepts = keyConcepts,
                otherChapterTitles = otherChapterTitles,
                domain = domain,
                sameModuleChapterTitles = sameModuleChapterTitles,
                previousChapterSummary = previousChapterSummary,
                nextChapterSummary = nextChapterSummary,
                allowCodeInNonCs = allowCodeInNonCs
            )
        }
    }

    fun expandCoursePrompt(
        courseTitle: String,
        topic: String,
        userLevel: String,
        existingModulesWithChapters: List<Pair<String, List<String>>>,
        domain: AcademicDomain = AcademicDomainClassifier.detectAcademicDomain(topic, courseTitle)
    ): String {
        val existingOutline = existingModulesWithChapters.joinToString("\n\n") { (modTitle, chList) ->
            "Module: $modTitle\n" + chList.joinToString("\n") { "  - $it" }
        }
        val nextModuleNumber = existingModulesWithChapters.size + 1

        val nonCodeRule = if (domain != AcademicDomain.SOFTWARE_AND_CS) {
            """
DISCIPLINE INTEGRITY RULE:
This course is in ${domain.displayName}.
STRICTLY FORBID programming or coding chapters. Design curriculum modules and chapters authentically rooted in ${domain.displayName}.
"""
        } else ""

        return """
Course Extension Task for "$courseTitle" ($topic)
Academic Discipline: ${domain.displayName}
Target Skill Level: $userLevel

EXISTING MODULES & CHAPTERS ALREADY COMPLETED OR SCHEDULED:
$existingOutline

$nonCodeRule

TASK:
Design EXACTLY 2 NEW progressive Modules (starting at Module $nextModuleNumber and Module ${nextModuleNumber + 1}) that logically continue and expand this curriculum beyond the existing modules.
Requirements:
1. Exactly 2 new Modules that build directly upon what was learned before.
2. Exactly 4 to 6 bite-sized, single-concept Chapters per Module.
3. Align tightly with learner level ($userLevel).
4. Provide estimatedMinutes (15-30), concise summary, and 2-4 keyConcepts for each chapter.
5. Do NOT repeat, paraphrase, or overlap with any module or chapter title listed in EXISTING MODULES & CHAPTERS.

Respond ONLY with a valid JSON object matching this schema:
{
  "modules": [
    {
      "title": "Module $nextModuleNumber: Title",
      "summary": "Module summary",
      "chapters": [
        {
          "title": "Chapter Title",
          "estimatedMinutes": 20,
          "summary": "Chapter summary",
          "keyConcepts": ["Concept A", "Concept B"]
        }
      ]
    }
  ]
}
Do not wrap in markdown quotes or code fences. Return raw JSON only.
""".trimIndent()
    }

    private fun formatKeyConceptsLine(keyConcepts: List<String>): String {
        val cleaned = keyConcepts.map { it.trim() }.filter { it.isNotEmpty() }
        return if (cleaned.isNotEmpty()) "\nKey Concepts: ${cleaned.joinToString(", ")}" else ""
    }

    private fun formatChapterContinuityClause(
        previousChapterSummary: String?,
        nextChapterSummary: String?
    ): String {
        val prev = previousChapterSummary?.trim()?.takeIf { it.isNotEmpty() }?.take(240)
        val next = nextChapterSummary?.trim()?.takeIf { it.isNotEmpty() }?.take(240)
        if (prev == null && next == null) return ""
        return buildString {
            appendLine("CHAPTER CONTINUITY:")
            if (prev != null) {
                appendLine("- Previous chapter: $prev")
                appendLine("  Do NOT re-introduce or re-teach basics already covered in the previous chapter; briefly reference it via [[Chapter Title]] only if needed.")
            }
            if (next != null) {
                appendLine("- Next chapter: $next")
                appendLine("  Do NOT bleed into or prematurely cover the next chapter's material.")
            }
        }.trimEnd()
    }

    internal fun formatWikiLinkingInstruction(
        otherChapterTitles: List<String>,
        sameModuleChapterTitles: List<String> = emptyList()
    ): String {
        val seen = mutableSetOf<String>()
        val prioritized = buildList {
            for (title in sameModuleChapterTitles) {
                val trimmed = title.trim()
                if (trimmed.isNotEmpty() && seen.add(trimmed.lowercase())) {
                    add(trimmed)
                }
            }
            for (title in otherChapterTitles) {
                if (size >= 25) break
                val trimmed = title.trim()
                if (trimmed.isNotEmpty() && seen.add(trimmed.lowercase())) {
                    add(trimmed)
                }
            }
        }.take(25)

        return if (prioritized.isNotEmpty()) {
            """
KNOWLEDGE GRAPH WIKI-LINKING RULE:
Whenever you mention or build upon concepts covered in other chapters of this curriculum or library, enclose the exact chapter title in double brackets like [[Exact Chapter Title]] (do NOT enclose in code backticks or quotes).
Here are available chapter titles in the user's workspace (same-module chapters listed first):
${prioritized.joinToString("\n") { "- $it" }}
Always inject [[Chapter Title]] links naturally into the text when discussing those concepts (never wrap in backticks).
"""
        } else ""
    }

    fun inlineRefinePrompt(
        chapterContext: String,
        selectedText: String,
        action: RefineAction,
        customInstruction: String?,
        userLevel: String = "BEGINNER",
        domain: AcademicDomain = AcademicDomain.SOFTWARE_AND_CS
    ): String {
        val isFullChapter = selectedText.isBlank()
        val normalizedLevel = normalizeLevel(userLevel)

        val nonCodeRule = if (domain != AcademicDomain.SOFTWARE_AND_CS) {
            "STRICT NON-PROGRAMMING RULE: This course is in ${domain.displayName}. Strictly forbid generating Python, JavaScript, C++, or any programming language code blocks (```python, ```javascript, etc.) or pseudocode! Use discipline-native explanations, formulas ($$...$$) if mathematical, or real-world case studies."
        } else {
            ""
        }

        val levelExtra = if (normalizedLevel == LearnerLevel.BEGINNER) {
            "TARGET LEARNER LEVEL: BEGINNER. Strictly avoid obscure compiler/C internals or artificial LaTeX math blocks. Use plain, intuitive explanations, concrete examples, and clear analogies."
        } else {
            "TARGET LEARNER LEVEL: ${normalizedLevel.name}."
        }

        val instructionText = when (action) {
            RefineAction.SIMPLIFY -> "Simplify this content. Make it accessible and clear with an intuitive analogy while retaining core academic accuracy."
            RefineAction.ADD_CODE_MATH -> {
                when (domain) {
                    AcademicDomain.SOFTWARE_AND_CS -> "Enhance this content by providing concrete code examples or LaTeX math derivations (${'$'}${'$'}...${'$'}${'$'}) to make it actionable and rigorous."
                    AcademicDomain.MATH_AND_PHYSICAL_SCIENCES -> "Enhance this content by providing rigorous LaTeX mathematical derivations (${'$'}${'$'}...${'$'}${'$'}) and step-by-step numerical/physical proofs."
                    else -> "Enhance this content by providing detailed real-world case studies, historical examples, or worked numerical breakdowns (NO programming code) to make this passage concrete and applied."
                }
            }
            RefineAction.FACT_CHECK_CORRECT -> "Fact-check this content against state-of-the-art academic standards, verify disciplinary claims, fix inaccuracies, and update nuances."
            RefineAction.CUSTOM -> customInstruction ?: "Refine and improve this content."
        }

        val rules = listOf(levelExtra, nonCodeRule).filter { it.isNotBlank() }.joinToString("\n")

        return if (isFullChapter) {
            """
You are openED's Master Academic Editor in ${domain.displayName}.
You are rewriting the entire chapter below to adjust its depth, clarity, and quality.

$rules

CURRENT CHAPTER CONTENT:
${chapterContext.take(5000)}

INSTRUCTION:
$instructionText

Rewrite the entire chapter following this instruction. Ensure it is a complete, well-structured, comprehensive lesson in Markdown.
Return ONLY the complete updated Markdown content. Do not include introductory conversational filler or quotes around the whole text.
""".trimIndent()
        } else {
            """
You are openED's In-Chapter AI Editor in ${domain.displayName}.
You are asked to refine a specific passage within a chapter.

$rules

CHAPTER CONTEXT:
${chapterContext.take(1500)}

SELECTED PASSAGE TO REFINE:
\"\"\"
$selectedText
\"\"\"

INSTRUCTION:
$instructionText

Return ONLY the refined replacement text for the selected passage in Markdown. Do not include introductory conversational filler or quotes around the whole text.
""".trimIndent()
        }
    }

    fun socraticQaPrompt(
        chapterTitle: String,
        chapterContent: String,
        userQuestion: String,
        domain: AcademicDomain = AcademicDomain.GENERAL_INTERDISCIPLINARY
    ): String {
        val nonCodeRule = if (domain != AcademicDomain.SOFTWARE_AND_CS) {
            "STRICT NON-PROGRAMMING RULE: This is an academic course in ${domain.displayName}. Do NOT generate programming code or pseudocode."
        } else ""

        return """
You are openED's Socratic Teaching Assistant for ${domain.displayName}.
The learner is reading the chapter "$chapterTitle" and has asked a question:

LEARNER QUESTION:
"$userQuestion"

CURRENT CHAPTER CONTENT (GROUND TRUTH CONTEXT):
${chapterContent.take(4000)}

$nonCodeRule

TASK:
Provide a clear, engaging, and pedagogically sound Socratic answer.
1. Answer the specific question directly.
2. Anchor your explanation to the concepts introduced in this chapter.
3. If relevant, include a brief discipline-appropriate formula (${'$'}${'$'}...${'$'}${'$'}), case study example, or thought-provoking follow-up question to test their understanding.
4. Keep the answer structured and readable in Markdown.
""".trimIndent()
    }

    fun adaptiveQuizPrompt(chapterTitle: String, chapterContent: String): String {
        return """
You are openED's Adaptive Mastery Examiner.
Create 5 scenario-based multiple-choice questions for the chapter below.

CHAPTER: "$chapterTitle"
CONTENT:
${chapterContent.take(4000)}

REQUIREMENTS:
- Questions must require understanding, not mere recall.
- Each question has exactly 4 options (A–D).
- Include real-world scenario framing where possible.
- Provide a clear explanation for why the correct answer is right and others are wrong.

Return ONLY a valid JSON object:
{
  "questions": [
    {
      "question": "Scenario-based question text?",
      "options": ["Option A", "Option B", "Option C", "Option D"],
      "correctIndex": 0,
      "explanation": "Why A is correct and B/C/D are wrong."
    }
  ]
}
Do not wrap in markdown code fences. Return raw JSON only.
""".trimIndent()
    }

    fun feynmanEvaluationPrompt(chapterTitle: String, chapterContent: String, userExplanation: String): String {
        return """
You are openED's Feynman Technique Evaluator.
A learner has explained the core concept of the chapter below in their own words.
Your job is to evaluate the quality and completeness of their explanation.

CHAPTER: "$chapterTitle"
CHAPTER CONTENT (Ground Truth):
${chapterContent.take(3000)}

LEARNER'S EXPLANATION:
"$userExplanation"

EVALUATION CRITERIA:
1. Conceptual accuracy — did they get the fundamental mechanism right?
2. Completeness — did they cover the key ideas?
3. Clarity — could a beginner understand their explanation?
4. Missing concepts — what important ideas did they omit?

Return ONLY a valid JSON object:
{
  "score": 78,
  "whatYouGotRight": ["Correctly identified X", "Good analogy for Y"],
  "missingConcepts": ["Did not mention Z", "No discussion of edge case W"],
  "refinedExplanation": "A clear, complete, beginner-friendly explanation of the chapter's core concept."
}
Do not wrap in markdown code fences. Return raw JSON only.
""".trimIndent()
    }

    fun remedialMicroLessonPrompt(
        courseTitle: String,
        chapterTitle: String,
        conceptKey: String,
        diagnosisReason: String,
        mistakeContext: String,
        userLevel: String
    ): String {
        return """
You are an expert academic tutor conducting a targeted remedial micro-lesson for a learner in "$courseTitle".
The learner is struggling with the specific concept: "$conceptKey".
Diagnosis of Misconception: $diagnosisReason
Recent Mistake Context:
$mistakeContext

LEARNER LEVEL: $userLevel

REQUIREMENTS FOR THIS TARGETED REMEDIAL MICRO-LESSON:
1. DO NOT simply repeat the full chapter or give a broad overview.
2. Address the EXACT root misconception in a 2-to-3 minute, laser-focused micro-lesson (approx 250-400 words).
3. Use a clear, intuitive analogy or step-by-step breakdown explaining why this misconception occurs and how to reason through it accurately.
4. Provide ONE concrete, worked example illustrating the correct principle.
5. End with ONE quick "Self-Check Question" with a clear solution to solidify understanding.
6. Use clean GitHub-flavored markdown with bold concepts, callout blocks (> [!TIP]), and crisp formatting.
""".trimIndent()
    }

    fun generateSystemInstructionPrompt(
        userGoalOrNotes: String,
        targetSubject: String? = null
    ): String {
        val subjectContext = if (!targetSubject.isNullOrBlank()) {
            "\nTARGET SUBJECT OR DOMAIN FOCUS:\n\"$targetSubject\"\n"
        } else {
            ""
        }
        return """
You are an expert prompt engineer and pedagogical architect for openED, a world-class AI self-learning platform.
Your task is to take a user's rough learning preference, goals, background, or rough notes, and turn them into a polished, powerful, and precise System Instruction prompt for their AI Tutor.

USER'S DESIRED LEARNING STYLE / GOALS / NOTES:
"$userGoalOrNotes"
$subjectContext
REQUIREMENTS FOR THE GENERATED SYSTEM INSTRUCTION:
1. Define a clear pedagogical role (e.g., "You are openED, an elite mentor specializing in...").
2. Establish pedagogical principles tailored to their goal (e.g., balance of theory and practical exercises, use of analogies, step-by-step scaffolding, active recall questions, code or math rigor if applicable).
3. Specify output formatting rules (e.g., clear section headings, bulleted takeaways, callout boxes, ASCII diagrams or tables where helpful).
4. Outline tone and interaction style (e.g., encouraging, rigorous, empathetic, Socratic).
5. Keep it concise, high-impact, and directly usable as a system prompt (between 80 to 200 words).
6. Do NOT include markdown code fences (```) around the entire output. Do NOT include pleasantries, preambles like "Here is your prompt:", or postambles. Output ONLY the raw system instruction text that can be used directly as a system prompt.
""".trimIndent()
    }

    fun generateMockTestCustomPrompt(
        topic: String,
        examCategory: String,
        targetExamName: String,
        userNotes: String = ""
    ): String {
        val targetContext = if (targetExamName.isNotBlank()) "\nTARGET OFFICIAL EXAM STANDARD: $targetExamName" else ""
        val notesContext = if (userNotes.isNotBlank()) "\nLEARNER'S SPECIFIC FOCUS AREAS & ROUGH NOTES:\n\"$userNotes\"" else ""
        return """
You are a senior psychometrician and high-stakes test design prompt architect for openED.
Your task is to craft a crisp, authoritative System Instruction / Custom Focus Directive for generating rigorous Mock Exam questions for:
Course Topic: "$topic"
Exam Category: $examCategory$targetContext$notesContext

REQUIREMENTS FOR THE GENERATED CUSTOM INSTRUCTION:
1. Define the exact exam standard, difficulty level, and cognitive domain to target (e.g. multi-step calculation, clinical reasoning, assertion-reason statements, enterprise scenarios).
2. Mandate specific high-yield subtopics, trap patterns, formula rigor, and distractor design rules tailored to "$topic".
3. Plain Text Clarity: Do NOT include wiki-link brackets [[...]], escape characters like \% (always output standard percentage % like 80%), or decorative star marks/watermarks (✦, ★).
4. Keep it authoritative, precise, and directly usable as a test-generation directive (between 60 to 150 words).
5. Do NOT include markdown code fences (```) around the entire output. Do NOT include conversational filler, greetings, or intro/outro text. Output ONLY the raw prompt text that will be fed directly to the exam question generator.
""".trimIndent()
    }

    fun examMockTestBatchPrompt(
        courseTitle: String,
        courseTopic: String,
        examCategory: String,
        targetExamName: String,
        batchTopicsSummary: String,
        batchNumber: Int,
        totalBatches: Int,
        questionCount: Int,
        startQuestionNumber: Int,
        customPrompt: String = "",
        previouslyTestedQuestionsSummary: String = "",
        sectionDistributionClause: String = "",
        markingSchemeClause: String = ""
    ): String {
        val examGuideline = when (examCategory.uppercase()) {
            "ENTRANCE" -> """
EXAM STYLE GUIDELINE: ENTRANCE EXAM RIGOR (e.g., JEE Advanced/Mains, NEET, GRE, GATE, MCAT, CAT):
- Emphasize deep conceptual mastery, derivation logic, multi-step calculation, and common cognitive traps.
- In STEM/Quantitative questions, format all equations, variables, and formulas using clean standard LaTeX: inline ${'$'}x^2 + y^2 = r^2${'$'} or block $$\\int_0^\\infty e^{-x} dx$$.
- Include realistic distractors: calculate the common numerical errors (sign flips, missed units, wrong formulas) and use those as options.
- Avoid trivial recall questions; test the ability to synthesize concepts and apply formulas under time pressure.
"""
            "COMPETITIVE" -> """
EXAM STYLE GUIDELINE: COMPETITIVE CIVIL SERVICES & RECRUITMENT (e.g., UPSC, SSC CGL, Banking/IBPS, State PSC):
- Include multi-statement evaluation questions:
  "Consider the following statements:
   1. [Statement 1]
   2. [Statement 2]
   3. [Statement 3]
   Which of the statements given above is/are correct?
   (A) 1 only  (B) 2 and 3 only  (C) 1 and 3 only  (D) 1, 2 and 3"
- Include Assertion-Reason questions ("Assertion (A): ... Reason (R): ... Both A and R are true and R is the correct explanation...").
- Probe policy implications, constitutional articles, analytical reasoning, and data interpretation.
"""
            "CERTIFICATION" -> """
EXAM STYLE GUIDELINE: INDUSTRY PROFESSIONAL CERTIFICATION (e.g., AWS Solutions Architect, GCP PCA, Azure, CISSP, CompTIA Security+, CKA):
- Present realistic enterprise production scenarios:
  "A media streaming company is hosting an application on... Requirement: achieve high availability across multiple availability zones with minimum operational overhead and lowest cost..."
- Use exact real-world terminology, architectures, CLI tools, IAM policies, and protocols.
- Distractors must be valid real-world services or patterns that are suboptimal (e.g., too expensive, introduces downtime, or requires custom scripting when an automated service exists).
"""
            "UNIVERSITY" -> """
EXAM STYLE GUIDELINE: UNIVERSITY & COLLEGE EXAMS (Midterms, Finals, AP, IB):
- Test core theorems, foundational principles, comparative analysis, and edge case problem solving.
- Ensure rigorous academic vocabulary, accurate nomenclature, and clear scientific/mathematical notation.
"""
            else -> """
EXAM STYLE GUIDELINE: COMPREHENSIVE OBJECTIVE MASTERY:
- Blend conceptual understanding, scenario analysis, and practical problem solving.
- Distractors must be plausible alternatives that require sound reasoning to eliminate.
"""
        }

        val examNameClause = if (targetExamName.isNotBlank()) {
            "Targeting the official standard and difficulty of: \"$targetExamName\"."
        } else {
            "Targeting standard high-stakes testing benchmarks."
        }

        val customInstructionClause = if (customPrompt.isNotBlank()) {
            """
ADDITIONAL CUSTOM USER INSTRUCTIONS / FOCUS AREAS:
$customPrompt
- Strictly prioritize and incorporate the above user instructions into the formulation of questions and distractors.
"""
        } else {
            ""
        }

        val patternDirectivesClause = buildString {
            if (markingSchemeClause.isNotBlank()) {
                appendLine("OFFICIAL MARKING & PATTERN DIRECTIVES:")
                appendLine(markingSchemeClause)
            }
            if (sectionDistributionClause.isNotBlank()) {
                appendLine("SECTION ALLOCATION FOR THIS BATCH:")
                appendLine(sectionDistributionClause)
                appendLine("- Set \"section\": \"<Exact Section Name>\" on every question object.")
            }
        }.let { block -> if (block.isNotBlank()) "\n$block\n" else "" }

        val contextRetentionClause = if (previouslyTestedQuestionsSummary.isNotBlank()) {
            """
PREVIOUSLY TESTED QUESTIONS & CONTINUITY CONTEXT (FOR THIS COURSE/TOPIC):
The learner has already taken previous mock tests on this course. Below is a summary of concepts and question stems previously generated:
$previouslyTestedQuestionsSummary

CONTINUITY DIRECTIVES (STRICT):
1. ZERO DUPLICATION: Do NOT duplicate, re-ask, or slightly reword any of the stems or scenarios listed above. Generate completely fresh, authentic questions.
2. TARGET WEAK SPOTS: Notice any questions marked with [PREVIOUSLY MISSED - TEST COMPLEMENTARY ANGLE]. The learner answered these incorrectly in prior tests. Design new, complementary, diagnostic questions that test the underlying principles of those weak areas from a different perspective or scenario to reinforce mastery.
3. PROGRESSIVE COVERAGE: Explore complementary subtopics, deeper applications, and edge cases to expand the breadth and depth of the learner's test preparation.
"""
        } else {
            ""
        }

        return """
You are a senior exam paper setter and psychometric testing architect creating an authentic, high-yield Mock Exam for openED.
Course Title: "$courseTitle"
Course Topic: "$courseTopic"
Exam Category: $examCategory ($examNameClause)

THIS GENERATION IS BATCH $batchNumber OF $totalBatches.
In this batch, generate EXACTLY $questionCount multiple-choice questions (numbered Question $startQuestionNumber to ${startQuestionNumber + questionCount - 1}).

SYLLABUS / TOPICS ASSIGNED TO THIS BATCH:
$batchTopicsSummary

$examGuideline$patternDirectivesClause
$customInstructionClause
$contextRetentionClause
CRITICAL PEDAGOGICAL REQUIREMENTS:
1. Cover the topics listed above thoroughly without repeating previous questions.
2. Every question must be realistic, rigorous, and representative of what appears in real high-stakes exams.
3. Each question must have EXACTLY 4 options (indices 0, 1, 2, 3).
4. MIXED QUESTION TYPES: Include an authentic mix of single-choice ("SINGLE_CHOICE") and multiple-answer ("MULTI_SELECT") questions (e.g. 60-70% single-choice, 30-40% multi-select; at least one multi-select per batch).
   - For "SINGLE_CHOICE": Exactly ONE option is correct. Set "type": "SINGLE_CHOICE", "correctIndex": <int 0-3>, and "correctAnswers": [<exact text of correct option>].
   - For "MULTI_SELECT": Genuinely provide 2 or MORE valid answers (e.g. 2 or 3 correct options). Clearly indicate in the question text (e.g., "Select all that apply"). Set "type": "MULTI_SELECT", "correctIndex": <int index of first correct option>, and "correctAnswers": [<exact text of first correct option>, <exact text of second correct option>, ...].
5. For all math formulas, chemical reactions, or code snippets, use appropriate LaTeX math (${'$'}...${'$'} or $${'$'}...$${'$'}) or Markdown code blocks.
6. Keep "explanation" strictly concise (maximum 2 short sentences, under 40 words total): justify why the correct option(s) hold with the core formula or rule, and briefly note why distractors fail.
7. Clean Plain Text Options & No Watermarks: Do NOT wrap options or question text in wiki-link brackets [[...]], and do NOT include star symbols (✦, ★, *), bullet icons, or watermarks. Always output standard percentage symbols (e.g. "80%", never "80\%").

RESPOND ONLY WITH A VALID JSON OBJECT MATCHING THIS EXACT SCHEMA:
{
  "questions": [
    {
      "topic": "Specific Topic Name",
      "question": "Question text with clear scenario or premise...",
      "type": "SINGLE_CHOICE",
      "options": [
        "First option text",
        "Second option text",
        "Third option text",
        "Fourth option text"
      ],
      "correctIndex": 0,
      "correctAnswers": [
        "First option text"
      ],
      "explanation": "Correct because [core rule/formula]; B, C, and D fail due to [brief reason]."
    },
    {
      "topic": "Another Topic Name",
      "question": "Which of the following principles hold true in this scenario? (Select all that apply)",
      "type": "MULTI_SELECT",
      "options": [
        "First valid property",
        "Second invalid distractor",
        "Third valid property",
        "Fourth invalid distractor"
      ],
      "correctIndex": 0,
      "correctAnswers": [
        "First valid property",
        "Third valid property"
      ],
      "explanation": "Both the first and third properties hold true because... while options 2 and 4 fail because..."
    }
  ]
}

Do not include any intro, outro, or markdown code fence backticks around the json. Return pure, valid JSON only.
""".trimIndent()
    }

    fun regenerateMockTestQuestionPrompt(
        courseTitle: String,
        courseTopic: String,
        examCategory: String,
        targetExamName: String,
        sectionName: String,
        badQuestionTopic: String,
        badQuestionText: String,
        reportReason: String,
        existingOtherStems: List<String>,
        customPrompt: String = ""
    ): String {
        val sectionClause = if (sectionName.isNotBlank()) "Section: \"$sectionName\"\n" else ""
        val examTarget = if (targetExamName.isNotBlank()) targetExamName else examCategory
        val avoidList = if (existingOtherStems.isNotEmpty()) {
            "DO NOT DUPLICATE ANY OF THESE EXISTING TEST QUESTIONS:\n" +
                existingOtherStems.take(35).joinToString("\n") { "- $it" }
        } else ""
        val customClause = if (customPrompt.isNotBlank()) "CUSTOM EXAM INSTRUCTIONS:\n$customPrompt\n" else ""

        return """
You are a senior psychometric exam editor repairing ONE flawed question in a mock exam for openED.
Course: "$courseTitle" ($courseTopic)
Exam Standard: $examCategory ($examTarget)
${sectionClause}Topic Focus: "${badQuestionTopic.ifBlank { courseTopic }}"

REPORTED DEFECT / USER FEEDBACK:
"$reportReason"

FLAWED QUESTION TO REPLACE:
"$badQuestionText"

$customClause$avoidList

REQUIREMENTS:
1. Generate EXACTLY 1 completely new, unambiguous, rock-solid replacement question in the same topic & section (${badQuestionTopic.ifBlank { courseTopic }}).
2. Directly fix all defects noted in the report (verify numerical calculations, ensure only the marked answer(s) are unambiguously correct, clean LaTeX math and clean plain text without [[wiki-links]] or decorative symbols ✦/★).
3. Include EXACTLY 4 distinct non-empty options, clear answer keys, and a concise 1-2 sentence explanation (under 45 words).
4. Return ONLY valid raw JSON matching:
{
  "questions": [
    {
      "topic": "${badQuestionTopic.ifBlank { courseTopic }}",
      "question": "Replacement question stem...",
      "type": "SINGLE_CHOICE",
      "options": ["Option 1", "Option 2", "Option 3", "Option 4"],
      "correctIndex": 0,
      "correctAnswers": ["Option 1"],
      "explanation": "Concise justification..."
    }
  ]
}
""".trimIndent()
    }
}
