package org.opened.desktop.codeprep

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.opened.app.core.database.entity.CodePrepChallengeMode
import org.opened.app.core.database.entity.CodePrepValidationSpec
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import java.util.concurrent.TimeUnit

data class LocalValidatorReport(
    val hardFailure: Boolean,
    val passedAllLocalChecks: Boolean,
    val diagnostics: List<String>,
    val runtimeOutput: String = "",
    val usedLocalSandbox: Boolean = false
)

data class AvailableToolchainInfo(
    val id: String,
    val label: String,
    val binary: String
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
        useLocalSandbox: Boolean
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
                expectedOutputContains = spec.expectedOutputContains
            )
            runtimeOutput = sqlResult.output
            if (sqlResult.errors.isNotEmpty()) {
                sqlFailed = true
                diagnostics.addAll(sqlResult.errors)
            }
        }

        var sandboxUsed = false
        var sandboxFailed = false
        if (useLocalSandbox && normalizedLang != "sql" && structureErrors.isEmpty()) {
            val sandboxResult = LocalToolchainRunner.executeInSandbox(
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

    data class SqlExecutionResult(
        val output: String,
        val errors: List<String>
    )

    fun executeSqlInMemorySandbox(
        setupSql: String,
        userSql: String,
        assertionQuery: String = "",
        expectedOutputContains: List<String> = emptyList()
    ): SqlExecutionResult {
        val normalizedUser = userSql.trim()
        if (normalizedUser.contains(Regex("""(?i)\b(ATTACH\s+DATABASE|load_extension)\b"""))) {
            return SqlExecutionResult(
                output = "",
                errors = listOf("SQLite sandbox blocks ATTACH DATABASE and load_extension statements.")
            )
        }
        val errors = mutableListOf<String>()
        val outputLines = mutableListOf<String>()
        try {
            DriverManager.getConnection("jdbc:sqlite::memory:").use { conn ->
                if (setupSql.isNotBlank()) {
                    executeSqlScript(conn, setupSql, outputLines)
                }
                val userRowOutput = mutableListOf<String>()
                executeSqlScript(conn, normalizedUser, userRowOutput)
                outputLines.addAll(userRowOutput)

                if (assertionQuery.isNotBlank()) {
                    val assertOutput = mutableListOf<String>()
                    executeSqlScript(conn, assertionQuery, assertOutput)
                    if (assertOutput.isNotEmpty()) {
                        outputLines.add("-- Assertion Query Output --")
                        outputLines.addAll(assertOutput)
                    }
                }
            }
        } catch (e: Exception) {
            errors.add("SQLite error: ${e.message ?: "Query failed"}")
        }

        val combined = outputLines.joinToString("\n").take(4096)
        if (errors.isEmpty() && expectedOutputContains.isNotEmpty()) {
            val missing = expectedOutputContains.filterNot { combined.contains(it, ignoreCase = false) }
            if (missing.isNotEmpty()) {
                errors.add("Query result did not match expected output item(s): ${missing.joinToString(", ")}")
            }
        }
        return SqlExecutionResult(output = combined, errors = errors)
    }

    private fun executeSqlScript(
        conn: java.sql.Connection,
        sqlScript: String,
        outputSink: MutableList<String>
    ) {
        val statements = splitSqlStatements(sqlScript)
        for (stmt in statements) {
            conn.createStatement().use { st ->
                st.queryTimeout = 3
                val hasResultSet = st.execute(stmt)
                if (hasResultSet) {
                    st.resultSet.use { rs ->
                        val meta = rs.metaData
                        val cols = meta.columnCount
                        val header = (1..cols).joinToString(" | ") { meta.getColumnLabel(it) }
                        outputSink.add(header)
                        var rows = 0
                        while (rs.next() && rows < 50) {
                            val row = (1..cols).joinToString(" | ") { rs.getString(it) ?: "NULL" }
                            outputSink.add(row)
                            rows++
                        }
                    }
                } else {
                    val count = st.updateCount
                    if (count >= 0) {
                        outputSink.add("OK ($count row(s) affected)")
                    }
                }
            }
        }
    }

    private fun splitSqlStatements(script: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var inSingle = false
        var inDouble = false
        var i = 0
        while (i < script.length) {
            val c = script[i]
            if (!inSingle && !inDouble && c == '-' && script.getOrNull(i + 1) == '-') {
                while (i < script.length && script[i] != '\n') i++
                continue
            }
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle
            } else if (c == '"' && !inSingle) {
                inDouble = !inDouble
            } else if (c == ';' && !inSingle && !inDouble) {
                val trimmed = current.toString().trim()
                if (trimmed.isNotEmpty()) out.add(trimmed)
                current.clear()
                i++
                continue
            }
            current.append(c)
            i++
        }
        val tail = current.toString().trim()
        if (tail.isNotEmpty()) out.add(tail)
        return out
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

data class LocalSandboxExecutionResult(
    val executed: Boolean,
    val success: Boolean,
    val exitCode: Int = 0,
    val output: String = ""
)

object LocalToolchainRunner {

    @Volatile
    private var cachedTools: List<AvailableToolchainInfo>? = null

    private val candidates = listOf(
        Triple("python", "Python", listOf("python3", "python")),
        Triple("javascript", "Node.js", listOf("node")),
        Triple("bash", "Bash", listOf("bash")),
        Triple("go", "Go", listOf("go")),
        Triple("java", "Java", listOf("javac")),
        Triple("terraform", "Terraform", listOf("terraform"))
    )

    suspend fun detectAvailableToolchains(forceRefresh: Boolean = false): List<AvailableToolchainInfo> =
        withContext(Dispatchers.IO) {
            cachedTools?.takeIf { !forceRefresh }?.let { return@withContext it }
            val detected = candidates.mapNotNull { (id, label, bins) ->
                val resolved = bins.firstNotNullOfOrNull { findBinaryOnPath(it) } ?: return@mapNotNull null
                AvailableToolchainInfo(id = id, label = label, binary = resolved)
            }
            cachedTools = detected
            detected
        }

    suspend fun executeInSandbox(
        language: String,
        code: String,
        stdinInput: String = "",
        timeoutSeconds: Long = 5L
    ): LocalSandboxExecutionResult = withContext(Dispatchers.IO) {
        val normalized = CodePrepCatalog.normalizeLanguageId(language)
        val tool = detectAvailableToolchains().firstOrNull { it.id == normalized }
            ?: return@withContext LocalSandboxExecutionResult(
                executed = false,
                success = true,
                output = "No local runtime installed for `$normalized`; validated structurally and semantically."
            )

        val workDir = Files.createTempDirectory("opened-codeprep-").toFile()
        try {
            val command = prepareCommand(tool.binary, normalized, workDir, code)
                ?: return@withContext LocalSandboxExecutionResult(executed = false, success = true)

            val process = ProcessBuilder(command)
                .directory(workDir)
                .redirectErrorStream(true)
                .start()

            if (stdinInput.isNotBlank()) {
                process.outputStream.bufferedWriter().use { writer ->
                    writer.write(stdinInput)
                    writer.newLine()
                    writer.flush()
                }
            } else {
                process.outputStream.close()
            }

            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return@withContext LocalSandboxExecutionResult(
                    executed = true,
                    success = false,
                    exitCode = -1,
                    output = "Timed out after ${timeoutSeconds}s."
                )
            }
            val exitCode = process.exitValue()
            val rawOut = process.inputStream.bufferedReader().readText().trim().take(4096)
            LocalSandboxExecutionResult(
                executed = true,
                success = exitCode == 0,
                exitCode = exitCode,
                output = rawOut.ifBlank { if (exitCode == 0) "(exit 0, no output)" else "(exit $exitCode)" }
            )
        } catch (e: Exception) {
            LocalSandboxExecutionResult(
                executed = false,
                success = true,
                output = "Local sandbox skipped: ${e.message ?: "unable to execute"}"
            )
        } finally {
            workDir.deleteRecursively()
        }
    }

    private fun prepareCommand(binary: String, language: String, dir: File, code: String): List<String>? {
        return when (language) {
            "python" -> {
                val file = File(dir, "solution.py").apply { writeText(code) }
                listOf(binary, "-I", file.absolutePath)
            }
            "javascript" -> {
                val file = File(dir, "solution.js").apply { writeText(code) }
                listOf(binary, file.absolutePath)
            }
            "bash" -> {
                val file = File(dir, "solution.sh").apply { writeText(code) }
                listOf(binary, "-n", file.absolutePath)
            }
            "go" -> {
                File(dir, "go.mod").writeText("module opened/codeprep\n\ngo 1.21\n")
                val file = File(dir, "main.go").apply { writeText(code) }
                listOf(binary, "vet", file.absolutePath)
            }
            "java" -> {
                val file = File(dir, "Solution.java").apply { writeText(code) }
                listOf(binary, file.absolutePath)
            }
            "terraform" -> {
                File(dir, "main.tf").writeText(code)
                listOf(binary, "fmt", "-check", "-no-color", dir.absolutePath)
            }
            else -> null
        }
    }

    private fun findBinaryOnPath(name: String): String? {
        val isWindows = System.getProperty("os.name").orEmpty().contains("win", ignoreCase = true)
        val probeCmd = if (isWindows) listOf("where", name) else listOf("which", name)
        return runCatching {
            val proc = ProcessBuilder(probeCmd).redirectErrorStream(true).start()
            if (!proc.waitFor(2, TimeUnit.SECONDS)) {
                proc.destroyForcibly()
                return null
            }
            if (proc.exitValue() == 0) {
                proc.inputStream.bufferedReader().readLines().firstOrNull { it.isNotBlank() }?.trim()
            } else null
        }.getOrNull()
    }
}
