package org.opened.app.ui.mocktest

import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.export.MockTestExporter
import org.opened.app.ui.platform.PlatformExportFileRequest
import java.io.File
import java.util.Locale

enum class MockTestExportFormat {
    PDF,
    HTML,
    ANKI_CSV
}

/**
 * Normalizes a requested export filename to a safe basename without path traversal segments.
 */
fun sanitizePlatformExportFileName(rawName: String): String {
    val baseName = File(rawName).name
        .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
        .trim('.', ' ')
    return baseName.ifBlank { "openED_export" }
}

/**
 * Formats byte sizes concisely for export confirmation sheets.
 */
fun formatExportSizeLabel(byteCount: Long): String {
    val safeBytes = byteCount.coerceAtLeast(0L)
    return when {
        safeBytes < 1024L -> "$safeBytes B"
        safeBytes < 1024L * 1024L -> "${(safeBytes / 1024.0).toInt().coerceAtLeast(1)} KB"
        else -> String.format(Locale.US, "%.1f MB", safeBytes / (1024.0 * 1024.0))
    }
}

/**
 * Removes staged temporary exports older than [maxAgeMillis] from the private export cache.
 */
fun pruneStaleExportFiles(
    exportDir: File,
    nowMillis: Long = System.currentTimeMillis(),
    maxAgeMillis: Long = 24L * 60L * 60L * 1000L
) {
    val cutoff = nowMillis - maxAgeMillis
    exportDir.listFiles()?.forEach { child ->
        if (child.isFile && child.lastModified() < cutoff) {
            child.delete()
        }
    }
}

fun buildMockTestExportRequest(
    test: MockTestEntity,
    questions: List<MockTestQuestionEntity>,
    format: MockTestExportFormat
): PlatformExportFileRequest {
    val fileBase = MockTestExporter.sanitizeFileBase(test.title)
    return when (format) {
        MockTestExportFormat.PDF -> PlatformExportFileRequest(
            suggestedFileName = "${fileBase}_mock_test.pdf",
            mimeType = "application/pdf",
            extension = "pdf",
            filterDescription = "PDF Documents (*.pdf)",
            bytes = MockTestExporter.generatePdfBytes(test, questions),
            openAfterSave = true
        )

        MockTestExportFormat.HTML -> PlatformExportFileRequest(
            suggestedFileName = "${fileBase}_interactive_exam.html",
            mimeType = "text/html",
            extension = "html",
            filterDescription = "Interactive HTML Exam (*.html)",
            bytes = MockTestExporter.generateInteractiveHtml(test, questions).toByteArray(Charsets.UTF_8),
            openAfterSave = true
        )

        MockTestExportFormat.ANKI_CSV -> PlatformExportFileRequest(
            suggestedFileName = "${fileBase}_anki_cards.csv",
            mimeType = "text/csv",
            extension = "csv",
            filterDescription = "Anki CSV Deck (*.csv)",
            bytes = MockTestExporter.generateAnkiCsv(test, questions, missedOnly = false).toByteArray(Charsets.UTF_8),
            openAfterSave = false
        )
    }
}
