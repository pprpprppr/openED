package org.opened.app.core.codeprep

import kotlinx.serialization.json.Json
import org.opened.app.core.database.entity.CodePrepChallengeMode
import org.opened.app.core.database.entity.CodePrepValidationSpec

data class LocalValidatorReport(
    val hardFailure: Boolean,
    val passedAllLocalChecks: Boolean,
    val diagnostics: List<String>,
    val runtimeOutput: String = "",
    val usedLocalSandbox: Boolean = false
)

object CodePrepValidators {

    private val strictJson = Json { isLenient = false }
    private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    private val commentTodoRegex = Regex("""(?i)(#|//|--|\*|/\*)\s*(TODO|FIXME)\b""")
    private val bareTodoRegex = Regex("""\b(TODO|FIXME)\b\s*[:\-]?""")
    private val blankSlotRegex = Regex("""_{3,}|<YOUR_[A-Z0-9_]+>""")

    fun parseSpec(rawJson: String): CodePrepValidationSpec {
        if (rawJson.isBlank()) return CodePrepValidationSpec()
        return runCatching { lenientJson.decodeFromString(CodePrepValidationSpec.serializer(), rawJson) }
            .getOrDefault(CodePrepValidationSpec())
    }

    suspend fun runValidationPipeline(
        language: String,
        challengeMode: CodePrepChallengeMode,
        starterCode: String,
        userCode: String,
        spec: CodePrepValidationSpec,
        useLocalSandbox: Boolean,
        sqlSandbox: CodePrepSqlSandbox = PlatformCodePrepSandboxes.defaultSqlSandbox,
        toolchainRunner: CodePrepToolchainRunner = PlatformCodePrepSandboxes.defaultToolchainRunner
    ): LocalValidatorReport {
        val normalizedLang = CodePrepCatalog.normalizeLanguageId(language)
        val trimmed = userCode.trim()
        val diagnostics = mutableListOf<String>()

        if (trimmed.isEmpty()) {
            return LocalValidatorReport(
                hardFailure = true,
                passedAllLocalChecks = false,
                diagnostics = listOf("Editor is empty. Enter or complete your solution before validating.")
            )
        }

        if (challengeMode == CodePrepChallengeMode.COMPLETE_CODE &&
            starterCode.isNotBlank() &&
            trimmed == starterCode.trim()
        ) {
            return LocalValidatorReport(
                hardFailure = true,
                passedAllLocalChecks = false,
                diagnostics = listOf("Starter template is unchanged. Complete the marked sections before validating.")
            )
        }

        if (spec.strictPlaceholderCheck || challengeMode == CodePrepChallengeMode.COMPLETE_CODE) {
            val placeholderLines = findPlaceholderLines(userCode)
            if (placeholderLines.isNotEmpty()) {
                diagnostics.add(
                    "Uncompleted starter placeholder(s) found on line(s) ${placeholderLines.joinToString(", ")}."
                )
                return LocalValidatorReport(
                    hardFailure = true,
                    passedAllLocalChecks = false,
                    diagnostics = diagnostics
                )
            }
        }

        val structureErrors = when {
            normalizedLang == "yaml" || normalizedLang == "kubernetes" ->
                validateYamlStructure(
                    code = userCode,
                    requiredPaths = spec.requiredYamlPaths,
                    requireK8sKeys = spec.kubernetesChecks || normalizedLang == "kubernetes"
                )
            normalizedLang == "terraform" -> validateTerraformHclStructure(userCode)
            normalizedLang == "json" -> validateJsonStructure(userCode)
            normalizedLang == "dockerfile" -> validateDockerfileStructure(userCode)
            normalizedLang == "sql" -> emptyList()
            else -> validateDelimitersAndQuotes(userCode, normalizedLang)
        }
        diagnostics.addAll(structureErrors)

        val missingTokens = spec.requiredTokens.filter { token ->
            token.isNotBlank() && !userCode.contains(token, ignoreCase = false)
        }
        if (missingTokens.isNotEmpty()) {
            diagnostics.add("Missing expected construct(s): ${missingTokens.joinToString(", ")}")
        }

        val forbiddenPresent = spec.forbiddenTokens.filter { token ->
            token.isNotBlank() && userCode.contains(token, ignoreCase = false)
        }
        if (forbiddenPresent.isNotEmpty()) {
            diagnostics.add("Forbidden placeholder or unsafe construct present: ${forbiddenPresent.joinToString(", ")}")
        }

        var runtimeOutput = ""
        var sqlFailed = false
        if (normalizedLang == "sql") {
            val sqlResult = executeSqlInMemorySandbox(
                setupSql = spec.sqlSetupSql,
                userSql = userCode,
                assertionQuery = spec.sqlAssertionQuery,
                expectedOutputContains = spec.expectedOutputContains,
                sqlSandbox = sqlSandbox
            )
            runtimeOutput = sqlResult.output
            if (sqlResult.errors.isNotEmpty()) {
                sqlFailed = true
                diagnostics.addAll(sqlResult.errors)
            }
        }

        var sandboxUsed = false
        var sandboxFailed = false
        if (useLocalSandbox && toolchainRunner.supportsLocalCliExecution && normalizedLang != "sql" && structureErrors.isEmpty()) {
            val sandboxResult = toolchainRunner.executeInSandbox(
                language = normalizedLang,
                code = userCode,
                stdinInput = spec.stdinInput
            )
            sandboxUsed = sandboxResult.executed
            if (sandboxResult.output.isNotBlank()) {
                runtimeOutput = if (runtimeOutput.isBlank()) sandboxResult.output else "$runtimeOutput\n${sandboxResult.output}"
            }
            if (sandboxResult.executed && !sandboxResult.success) {
                sandboxFailed = true
                diagnostics.add("Local sandbox check exited with code ${sandboxResult.exitCode}.")
            } else if (sandboxResult.executed && spec.expectedOutputContains.isNotEmpty()) {
                val missingOutputs = spec.expectedOutputContains.filterNot { expected ->
                    runtimeOutput.contains(expected, ignoreCase = false)
                }
                if (missingOutputs.isNotEmpty()) {
                    sandboxFailed = true
                    diagnostics.add("Local output did not contain expected text: ${missingOutputs.joinToString(", ")}")
                }
            }
        }

        val hardFailure = structureErrors.isNotEmpty() || sqlFailed || sandboxFailed || forbiddenPresent.isNotEmpty()
        return LocalValidatorReport(
            hardFailure = hardFailure,
            passedAllLocalChecks = diagnostics.isEmpty(),
            diagnostics = diagnostics,
            runtimeOutput = runtimeOutput,
            usedLocalSandbox = sandboxUsed
        )
    }

    fun executeSqlInMemorySandbox(
        setupSql: String,
        userSql: String,
        assertionQuery: String = "",
        expectedOutputContains: List<String> = emptyList(),
        sqlSandbox: CodePrepSqlSandbox = PlatformCodePrepSandboxes.defaultSqlSandbox
    ): SqlExecutionResult {
        return sqlSandbox.execute(
            setupSql = setupSql,
            userSql = userSql,
            assertionQuery = assertionQuery,
            expectedOutputContains = expectedOutputContains
        )
    }

    fun findPlaceholderLines(code: String): List<Int> {
        val result = mutableListOf<Int>()
        code.lines().forEachIndexed { idx, line ->
            if (commentTodoRegex.containsMatchIn(line) ||
                bareTodoRegex.containsMatchIn(line) ||
                blankSlotRegex.containsMatchIn(line)
            ) {
                result.add(idx + 1)
            }
        }
        return result
    }

    fun validateJsonStructure(code: String): List<String> {
        return try {
            strictJson.parseToJsonElement(code)
            emptyList()
        } catch (e: Exception) {
            listOf("Invalid JSON: ${e.message ?: "Syntax error"}")
        }
    }

    fun validateYamlStructure(
        code: String,
        requiredPaths: List<String> = emptyList(),
        requireK8sKeys: Boolean = false
    ): List<String> {
        val errors = mutableListOf<String>()
        val indentStack = ArrayDeque<Int>().apply { addLast(-1) }
        val keysByIndent = mutableMapOf<Int, MutableSet<String>>()
        val topLevelKeys = mutableSetOf<String>()
        val observedKeys = mutableSetOf<String>()

        var inBlockScalarIndent: Int? = null
        var k8sKind: String? = null
        val selectorLabels = mutableMapOf<String, String>()
        val templateLabels = mutableMapOf<String, String>()
        var sectionContext = ""
        var sectionContextIndent = -1

        val lines = code.lines()
        for ((zeroIdx, rawLine) in lines.withIndex()) {
            val lineNum = zeroIdx + 1
            if (rawLine.isBlank()) continue
            val leadingTabs = rawLine.takeWhile { it == ' ' || it == '\t' }
            if ('\t' in leadingTabs) {
                errors.add("Line $lineNum: Tab indentation is invalid in YAML; use spaces.")
                continue
            }
            val indent = rawLine.indexOfFirst { it != ' ' }
            if (indent < 0) continue
            val content = rawLine.substring(indent).trimEnd()
            if (content.startsWith("#")) continue

            if (inBlockScalarIndent != null) {
                if (indent > inBlockScalarIndent) continue
                inBlockScalarIndent = null
            }

            if (content == "---" || content == "...") {
                keysByIndent.clear()
                indentStack.clear()
                indentStack.addLast(-1)
                selectorLabels.clear()
                templateLabels.clear()
                sectionContext = ""
                sectionContextIndent = -1
                continue
            }

            if (content.startsWith("-")) {
                val afterDash = content.removePrefix("-").trimStart()
                if (content.length > 1 && content[1] != ' ') {
                    errors.add("Line $lineNum: YAML sequence items need a space after '-'.")
                }
                while (indentStack.last() > indent) {
                    val popped = indentStack.removeLast()
                    keysByIndent.remove(popped)
                }
                if (afterDash.isEmpty()) continue
                extractKeyFromYamlSegment(afterDash)?.let { key ->
                    observedKeys.add(key)
                    if (afterDash.endsWith("|") || afterDash.endsWith(">") || afterDash.endsWith("|-") || afterDash.endsWith(">-")) {
                        inBlockScalarIndent = indent
                    }
                }
                continue
            }

            if (indent <= sectionContextIndent) {
                sectionContext = ""
                sectionContextIndent = -1
            }

            val colonIdx = findUnquotedColon(content)
            if (colonIdx <= 0) {
                if (!content.startsWith("[") && !content.startsWith("]") && !content.startsWith("{") && !content.startsWith("}")) {
                    errors.add("Line $lineNum: Expected a YAML `key: value` mapping or `-` list item.")
                }
                continue
            }

            while (indentStack.last() > indent) {
                val popped = indentStack.removeLast()
                keysByIndent.remove(popped)
            }
            if (indentStack.last() < indent) {
                indentStack.addLast(indent)
            }

            val rawKey = content.substring(0, colonIdx).trim().trim('"', '\'')
            val rawVal = stripYamlInlineComment(content.substring(colonIdx + 1)).trim()
            if (rawKey.isEmpty()) {
                errors.add("Line $lineNum: Empty YAML key before ':'.")
                continue
            }

            val siblingKeys = keysByIndent.getOrPut(indent) { mutableSetOf() }
            if (!siblingKeys.add(rawKey)) {
                errors.add("Line $lineNum: Duplicate YAML key '$rawKey' at indentation level $indent.")
            }
            if (indent == 0) topLevelKeys.add(rawKey)
            observedKeys.add(rawKey)

            if (rawKey == "kind" && indent == 0 && rawVal.isNotBlank()) {
                k8sKind = rawVal.trim('"', '\'')
            }
            if (rawKey == "matchLabels" && rawVal.isEmpty()) {
                sectionContext = "matchLabels"
                sectionContextIndent = indent
            } else if (rawKey == "labels" && rawVal.isEmpty() && indent >= 4) {
                sectionContext = "templateLabels"
                sectionContextIndent = indent
            } else if (sectionContext == "matchLabels" && indent > sectionContextIndent && rawVal.isNotEmpty()) {
                selectorLabels[rawKey] = rawVal.trim('"', '\'')
            } else if (sectionContext == "templateLabels" && indent > sectionContextIndent && rawVal.isNotEmpty()) {
                templateLabels[rawKey] = rawVal.trim('"', '\'')
            }

            if (rawVal == "|" || rawVal == ">" || rawVal == "|-" || rawVal == ">-") {
                inBlockScalarIndent = indent
            } else if (rawVal.isNotEmpty()) {
                checkInlineBalance(rawVal, lineNum, errors)
            }
        }

        if (requireK8sKeys && errors.isEmpty()) {
            if ("apiVersion" !in topLevelKeys) errors.add("Kubernetes manifest is missing top-level `apiVersion`.")
            if ("kind" !in topLevelKeys) errors.add("Kubernetes manifest is missing top-level `kind`.")
            if ("metadata" !in topLevelKeys) errors.add("Kubernetes manifest is missing top-level `metadata`.")
            val kindsRequiringSpec = setOf(
                "Deployment", "Service", "Ingress", "StatefulSet", "DaemonSet",
                "Job", "CronJob", "HorizontalPodAutoscaler", "NetworkPolicy", "Pod", "PodDisruptionBudget"
            )
            if (k8sKind in kindsRequiringSpec && "spec" !in topLevelKeys) {
                errors.add("Kubernetes $k8sKind manifest is missing top-level `spec`.")
            }
            if (selectorLabels.isNotEmpty() && templateLabels.isNotEmpty()) {
                for ((k, v) in selectorLabels) {
                    val tmplVal = templateLabels[k]
                    if (tmplVal != null && tmplVal != v) {
                        errors.add("Kubernetes selector mismatch: `matchLabels.$k=$v` does not match `template.metadata.labels.$k=$tmplVal`.")
                    }
                }
            }
        }

        for (reqPath in requiredPaths) {
            val segments = reqPath.split('.').map { it.trim() }.filter { it.isNotEmpty() }
            if (segments.any { it !in observedKeys }) {
                errors.add("Missing expected YAML path `$reqPath`.")
            }
        }
        return errors
    }

    fun validateTerraformHclStructure(code: String): List<String> {
        val delimiterErrors = validateDelimitersAndQuotes(code, "terraform")
        if (delimiterErrors.isNotEmpty()) return delimiterErrors
        val errors = mutableListOf<String>()

        val singleLabelBlocks = setOf("variable", "output", "provider", "module")
        val doubleLabelBlocks = setOf("resource", "data")
        val blockStartRegex = Regex("""^\s*(resource|data|variable|output|provider|module|locals|terraform)\b(.*)$""")
        val lines = code.lines()
        var foundHclBlock = false
        for ((idx, line) in lines.withIndex()) {
            val lineNum = idx + 1
            val stripped = line.substringBefore("#").substringBefore("//").trim()
            if (stripped.isEmpty()) continue
            val match = blockStartRegex.matchEntire(stripped) ?: continue
            val keyword = match.groupValues[1]
            val rest = match.groupValues[2].trim()
            if (!rest.endsWith("{") && !rest.contains("{")) {
                errors.add("Line $lineNum: HCL block `$keyword` must open with `{`.")
                continue
            }
            foundHclBlock = true
            val beforeBrace = rest.substringBefore("{").trim()
            val quotedLabels = Regex(""""[^"]+"""").findAll(beforeBrace).count()
            when {
                keyword in doubleLabelBlocks && quotedLabels != 2 ->
                    errors.add("Line $lineNum: `$keyword` block requires 2 quoted labels (type and name), e.g. `$keyword \"aws_s3_bucket\" \"main\" {`.")
                keyword in singleLabelBlocks && quotedLabels != 1 ->
                    errors.add("Line $lineNum: `$keyword` block requires 1 quoted label, e.g. `$keyword \"name\" {`.")
            }
        }
        if (!foundHclBlock && !code.contains("=")) {
            errors.add("Terraform snippet does not contain any valid HCL blocks or attribute assignments.")
        }
        return errors
    }

    fun validateDockerfileStructure(code: String): List<String> {
        val validInstructions = setOf(
            "FROM", "RUN", "CMD", "LABEL", "MAINTAINER", "EXPOSE", "ENV", "ADD",
            "COPY", "ENTRYPOINT", "VOLUME", "USER", "WORKDIR", "ARG", "ONBUILD",
            "STOPSIGNAL", "HEALTHCHECK", "SHELL"
        )
        val errors = mutableListOf<String>()
        var seenFrom = false
        val logicalLines = joinContinuationLines(code)
        for ((lineNum, raw) in logicalLines) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val verb = trimmed.split(Regex("""\s+"""), limit = 2).first().uppercase()
            if (verb !in validInstructions) {
                errors.add("Line $lineNum: Unknown Dockerfile instruction `$verb`.")
                continue
            }
            if (verb == "FROM") seenFrom = true
            if (!seenFrom && verb != "ARG") {
                errors.add("Line $lineNum: `$verb` appears before the initial `FROM` instruction.")
            }
        }
        if (!seenFrom) errors.add("Dockerfile must include at least one `FROM` instruction.")
        return errors
    }

    fun validateDelimitersAndQuotes(code: String, language: String): List<String> {
        val stack = ArrayDeque<Pair<Char, Int>>()
        var inSingle = false
        var inDouble = false
        var inTripleDouble = false
        var inTripleSingle = false
        var inBacktick = false
        var inBlockComment = false
        val lines = code.lines()

        for ((zeroIdx, line) in lines.withIndex()) {
            val lineNum = zeroIdx + 1
            var i = 0
            while (i < line.length) {
                val c = line[i]
                val next = line.getOrNull(i + 1)

                if (inTripleDouble) {
                    if (line.startsWith("\"\"\"", i)) {
                        inTripleDouble = false
                        i += 3
                    } else {
                        i++
                    }
                    continue
                }
                if (inTripleSingle) {
                    if (line.startsWith("'''", i)) {
                        inTripleSingle = false
                        i += 3
                    } else {
                        i++
                    }
                    continue
                }
                if (inBlockComment) {
                    if (c == '*' && next == '/') {
                        inBlockComment = false
                        i += 2
                        continue
                    }
                    i++
                    continue
                }
                if (!inSingle && !inDouble && !inBacktick) {
                    if ((language == "python" || language == "bash" || language == "terraform" || language == "yaml") && c == '#') {
                        break
                    }
                    if (language != "python" && language != "bash" && c == '/' && next == '/') {
                        break
                    }
                    if (language != "python" && language != "bash" && c == '/' && next == '*') {
                        inBlockComment = true
                        i += 2
                        continue
                    }
                    if ((language == "python" || language == "kotlin") && line.startsWith("\"\"\"", i)) {
                        inTripleDouble = true
                        i += 3
                        continue
                    }
                    if (language == "python" && line.startsWith("'''", i)) {
                        inTripleSingle = true
                        i += 3
                        continue
                    }
                }

                if ((c == '\\') && (inSingle || inDouble)) {
                    i += 2
                    continue
                }
                if (c == '"' && !inSingle && !inBacktick) {
                    inDouble = !inDouble
                    i++
                    continue
                }
                if (c == '\'' && !inDouble && !inBacktick) {
                    if (language == "rust" && next?.isLetter() == true) {
                        i++
                        continue
                    }
                    inSingle = !inSingle
                    i++
                    continue
                }
                if (c == '`' && !inSingle && !inDouble && (language == "javascript" || language == "typescript" || language == "go" || language == "bash")) {
                    inBacktick = !inBacktick
                    i++
                    continue
                }

                if (!inSingle && !inDouble && !inBacktick) {
                    when (c) {
                        '(', '[', '{' -> stack.addLast(c to lineNum)
                        ')', ']', '}' -> {
                            val expectedOpen = when (c) {
                                ')' -> '('
                                ']' -> '['
                                else -> '{'
                            }
                            if (stack.isEmpty()) {
                                return listOf("Line $lineNum: Unexpected closing '$c'.")
                            }
                            val (topChar, topLine) = stack.removeLast()
                            if (topChar != expectedOpen) {
                                return listOf("Line $lineNum: Mismatched '$c' (opened '$topChar' on line $topLine).")
                            }
                        }
                    }
                }
                i++
            }
            if (inDouble && language !in setOf("python", "terraform", "bash", "javascript", "typescript", "kotlin", "go", "rust")) {
                return listOf("Line $lineNum: Unclosed double-quoted string.")
            }
        }
        if (inBlockComment) return listOf("Unclosed `/* ... */` block comment.")
        if (inTripleDouble || inTripleSingle) return listOf("Unclosed multi-line triple-quoted string.")
        if (stack.isNotEmpty()) {
            val (unclosed, lineNum) = stack.last()
            return listOf("Line $lineNum: Unclosed '$unclosed'.")
        }
        return emptyList()
    }

    private fun extractKeyFromYamlSegment(segment: String): String? {
        val colonIdx = findUnquotedColon(segment)
        return if (colonIdx > 0) segment.substring(0, colonIdx).trim().trim('"', '\'') else null
    }

    private fun findUnquotedColon(line: String): Int {
        var inSingle = false
        var inDouble = false
        for (i in line.indices) {
            val c = line[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle && line.getOrNull(i - 1) != '\\') inDouble = !inDouble
            else if (c == ':' && !inSingle && !inDouble) {
                val next = line.getOrNull(i + 1)
                if (next == null || next == ' ' || next == '\t') return i
            }
        }
        return -1
    }

    private fun stripYamlInlineComment(value: String): String {
        var inSingle = false
        var inDouble = false
        for (i in value.indices) {
            val c = value[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle && value.getOrNull(i - 1) != '\\') inDouble = !inDouble
            else if (c == '#' && !inSingle && !inDouble && (i == 0 || value[i - 1] == ' ')) {
                return value.substring(0, i)
            }
        }
        return value
    }

    private fun checkInlineBalance(value: String, lineNum: Int, errors: MutableList<String>) {
        var inSingle = false
        var inDouble = false
        var brackets = 0
        var braces = 0
        for (i in value.indices) {
            val c = value[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle && value.getOrNull(i - 1) != '\\') inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '[' -> brackets++
                    ']' -> brackets--
                    '{' -> braces++
                    '}' -> braces--
                }
            }
        }
        if (inSingle || inDouble) errors.add("Line $lineNum: Unclosed string quote in YAML value.")
        if (brackets != 0 || braces != 0) errors.add("Line $lineNum: Unbalanced inline '['/']' or '{'/'}' in YAML.")
    }

    private fun joinContinuationLines(code: String): List<Pair<Int, String>> {
        val result = mutableListOf<Pair<Int, String>>()
        val current = StringBuilder()
        var startLine = 1
        code.lines().forEachIndexed { idx, line ->
            val trimmedRight = line.trimEnd()
            if (current.isEmpty()) startLine = idx + 1
            if (trimmedRight.endsWith("\\")) {
                current.append(trimmedRight.dropLast(1)).append(' ')
            } else {
                current.append(trimmedRight)
                result.add(startLine to current.toString())
                current.clear()
            }
        }
        if (current.isNotEmpty()) result.add(startLine to current.toString())
        return result
    }
}
