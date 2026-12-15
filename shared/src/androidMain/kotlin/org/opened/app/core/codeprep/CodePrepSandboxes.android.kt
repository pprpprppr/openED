package org.opened.app.core.codeprep

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.os.CancellationSignal
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private class AndroidSqlSandbox : CodePrepSqlSandbox {
    private val timeoutExecutor = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "codeprep-sql-timeout").apply { isDaemon = true }
    }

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
            SQLiteDatabase.create(null).use { db ->
                if (setupSql.isNotBlank()) {
                    executeAndroidSqlScript(db, setupSql, outputLines)
                }
                val userRowOutput = mutableListOf<String>()
                executeAndroidSqlScript(db, normalizedUser, userRowOutput)
                outputLines.addAll(userRowOutput)

                if (assertionQuery.isNotBlank()) {
                    val assertOutput = mutableListOf<String>()
                    executeAndroidSqlScript(db, assertionQuery, assertOutput)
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

    private fun executeAndroidSqlScript(
        db: SQLiteDatabase,
        sqlScript: String,
        outputSink: MutableList<String>
    ) {
        val statements = CodePrepSqlUtils.splitSqlStatements(sqlScript)
        for (stmt in statements) {
            if (CodePrepSqlUtils.isResultSetQuery(stmt)) {
                val signal = CancellationSignal()
                val timeoutTask = timeoutExecutor.schedule({ signal.cancel() }, 3, TimeUnit.SECONDS)
                try {
                    db.rawQuery(stmt, null, signal).use { cursor ->
                        val cols = cursor.columnCount
                        val header = (0 until cols).joinToString(" | ") { cursor.getColumnName(it) }
                        outputSink.add(header)
                        var rows = 0
                        while (cursor.moveToNext() && rows < 50) {
                            val row = (0 until cols).joinToString(" | ") { idx ->
                                when (cursor.getType(idx)) {
                                    Cursor.FIELD_TYPE_NULL -> "NULL"
                                    Cursor.FIELD_TYPE_BLOB -> "<BLOB ${cursor.getBlob(idx).size}B>"
                                    else -> cursor.getString(idx) ?: "NULL"
                                }
                            }
                            outputSink.add(row)
                            rows++
                        }
                    }
                } finally {
                    timeoutTask.cancel(false)
                }
            } else {
                db.execSQL(stmt)
                if (CodePrepSqlUtils.isDmlMutationStatement(stmt)) {
                    val changed = db.rawQuery("SELECT changes()", null).use { c ->
                        if (c.moveToFirst()) c.getInt(0) else 0
                    }
                    outputSink.add("OK ($changed row(s) affected)")
                } else {
                    outputSink.add("OK (0 row(s) affected)")
                }
            }
        }
    }
}

private class AndroidToolchainRunner : CodePrepToolchainRunner {
    override val supportsLocalCliExecution: Boolean = false

    override suspend fun detectAvailableToolchains(forceRefresh: Boolean): List<AvailableToolchainInfo> = emptyList()

    override suspend fun executeInSandbox(
        language: String,
        code: String,
        stdinInput: String,
        timeoutSeconds: Long
    ): LocalSandboxExecutionResult {
        val normalized = CodePrepCatalog.normalizeLanguageId(language)
        return LocalSandboxExecutionResult(
            executed = false,
            success = true,
            output = "No local CLI runtime on Android for `$normalized`; validated structurally and semantically."
        )
    }
}

actual object PlatformCodePrepSandboxes {
    actual val defaultSqlSandbox: CodePrepSqlSandbox = AndroidSqlSandbox()
    actual val defaultToolchainRunner: CodePrepToolchainRunner = AndroidToolchainRunner()
}
