package org.opened.app.core.codeprep

data class SqlExecutionResult(
    val output: String,
    val errors: List<String>
)

data class AvailableToolchainInfo(
    val id: String,
    val label: String,
    val binary: String
)

data class LocalSandboxExecutionResult(
    val executed: Boolean,
    val success: Boolean,
    val exitCode: Int = 0,
    val output: String = ""
)

/**
 * Platform-backed in-memory SQLite execution sandbox.
 * Desktop uses JDBC (`jdbc:sqlite::memory:`); Android uses `android.database.sqlite.SQLiteDatabase.create(null)`.
 */
interface CodePrepSqlSandbox {
    fun execute(
        setupSql: String,
        userSql: String,
        assertionQuery: String = "",
        expectedOutputContains: List<String> = emptyList()
    ): SqlExecutionResult
}

/**
 * Platform-backed local CLI compiler/interpreter runner (Desktop opt-in only; no-op on Android).
 */
interface CodePrepToolchainRunner {
    val supportsLocalCliExecution: Boolean
    suspend fun detectAvailableToolchains(forceRefresh: Boolean = false): List<AvailableToolchainInfo>
    suspend fun executeInSandbox(
        language: String,
        code: String,
        stdinInput: String = "",
        timeoutSeconds: Long = 5L
    ): LocalSandboxExecutionResult
}

object CodePrepSqlUtils {
    private val blockedSqlRegex = Regex("""(?i)\b(ATTACH\s+DATABASE|load_extension)\b""")

    fun containsDisallowedSql(sql: String): Boolean = blockedSqlRegex.containsMatchIn(sql)

    fun splitSqlStatements(script: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var inSingle = false
        var inDouble = false
        var i = 0
        while (i < script.length) {
            val c = script[i]
            val next = script.getOrNull(i + 1)
            if (!inSingle && !inDouble && c == '-' && next == '-') {
                while (i < script.length && script[i] != '\n') i++
                continue
            }
            if (!inSingle && !inDouble && c == '/' && next == '*') {
                i += 2
                while (i < script.length && !(script[i] == '*' && script.getOrNull(i + 1) == '/')) {
                    i++
                }
                i = (i + 2).coerceAtMost(script.length)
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

    fun isResultSetQuery(statement: String): Boolean {
        val stripped = stripLeadingSqlComments(statement).trimStart()
        val firstWord = stripped.takeWhile { it.isLetter() }.uppercase()
        return when (firstWord) {
            "SELECT", "EXPLAIN", "VALUES" -> true
            "WITH" -> {
                // Only treat WITH ... SELECT as a query; WITH ... INSERT/UPDATE/DELETE mutates data
                val upper = stripped.uppercase()
                !Regex("""\)\s*(INSERT|UPDATE|DELETE|REPLACE)\b""").containsMatchIn(upper)
            }
            "PRAGMA" -> !stripped.contains('=')
            else -> false
        }
    }

    fun isDmlMutationStatement(statement: String): Boolean {
        val firstWord = stripLeadingSqlComments(statement).trimStart().takeWhile { it.isLetter() }.uppercase()
        return firstWord in setOf("INSERT", "UPDATE", "DELETE", "REPLACE")
    }

    fun finalizeSqlResult(
        outputLines: List<String>,
        errors: MutableList<String>,
        expectedOutputContains: List<String>
    ): SqlExecutionResult {
        val combined = outputLines.joinToString("\n").take(4096)
        if (errors.isEmpty() && expectedOutputContains.isNotEmpty()) {
            val missing = expectedOutputContains.filterNot { combined.contains(it, ignoreCase = false) }
            if (missing.isNotEmpty()) {
                errors.add("Query result did not match expected output item(s): ${missing.joinToString(", ")}")
            }
        }
        return SqlExecutionResult(output = combined, errors = errors)
    }

    private fun stripLeadingSqlComments(sql: String): String {
        var i = 0
        while (i < sql.length) {
            while (i < sql.length && sql[i].isWhitespace()) i++
            if (i + 1 < sql.length && sql[i] == '-' && sql[i + 1] == '-') {
                while (i < sql.length && sql[i] != '\n') i++
                continue
            }
            if (i + 1 < sql.length && sql[i] == '/' && sql[i + 1] == '*') {
                i += 2
                while (i + 1 < sql.length && !(sql[i] == '*' && sql[i + 1] == '/')) i++
                i = (i + 2).coerceAtMost(sql.length)
                continue
            }
            break
        }
        return sql.substring(i)
    }
}

expect object PlatformCodePrepSandboxes {
    val defaultSqlSandbox: CodePrepSqlSandbox
    val defaultToolchainRunner: CodePrepToolchainRunner
}
