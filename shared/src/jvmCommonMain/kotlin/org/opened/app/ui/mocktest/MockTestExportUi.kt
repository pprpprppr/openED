package org.opened.app.ui.mocktest

import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.export.MockTestExporter
import org.opened.app.ui.platform.PlatformExportFileRequest

enum class MockTestExportFormat {
    PDF,
    HTML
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
    }
}
