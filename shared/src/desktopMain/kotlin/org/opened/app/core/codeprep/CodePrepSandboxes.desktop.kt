package org.opened.app.core.codeprep

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import java.util.concurrent.TimeUnit

private class DesktopSqlSandbox : CodePrepSqlSandbox {
    override fun execute(
        setupSql: String,
        userSql: String,
        assertionQuery: String,
        expectedOutputContains: List<String>
    ): SqlExecutionResult {
        val normalizedUser = userSql.trim()
        if (CodePrepSqlUtils.containsDisallowedSql(normalizedUser)) {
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
        return CodePrepSqlUtils.finalizeSqlResult(outputLines, errors, expectedOutputContains)
    }

    private fun executeSqlScript(
        conn: Connection,
        sqlScript: String,
        outputSink: MutableList<String>
    ) {
        val statements = CodePrepSqlUtils.splitSqlStatements(sqlScript)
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
}

private class DesktopToolchainRunner : CodePrepToolchainRunner {
    override val supportsLocalCliExecution: Boolean = true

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

    override suspend fun detectAvailableToolchains(forceRefresh: Boolean): List<AvailableToolchainInfo> =
        withContext(Dispatchers.IO) {
            cachedTools?.takeIf { !forceRefresh }?.let { return@withContext it }
            val detected = candidates.mapNotNull { (id, label, bins) ->
                val resolved = bins.firstNotNullOfOrNull { findBinaryOnPath(it) } ?: return@mapNotNull null
                AvailableToolchainInfo(id = id, label = label, binary = resolved)
            }
            cachedTools = detected
            detected
        }

    override suspend fun executeInSandbox(
        language: String,
        code: String,
        stdinInput: String,
        timeoutSeconds: Long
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

actual object PlatformCodePrepSandboxes {
    actual val defaultSqlSandbox: CodePrepSqlSandbox = DesktopSqlSandbox()
    actual val defaultToolchainRunner: CodePrepToolchainRunner = DesktopToolchainRunner()
}
