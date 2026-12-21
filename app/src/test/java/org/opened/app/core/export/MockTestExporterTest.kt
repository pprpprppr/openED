package org.opened.app.core.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.entity.QuestionType
import org.opened.app.ui.mocktest.MockTestExportFormat
import org.opened.app.ui.mocktest.buildMockTestExportRequest
import org.opened.app.ui.mocktest.formatExportSizeLabel
import org.opened.app.ui.mocktest.pruneStaleExportFiles
import org.opened.app.ui.mocktest.sanitizePlatformExportFileName
import java.io.File

class MockTestExporterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleTest(): MockTestEntity {
        return MockTestEntity(
            id = "test_export_1",
            pathId = "path_1",
            title = "JEE Advanced Physics & Calculus",
            examCategory = ExamCategory.ENTRANCE,
            targetExamName = "JEE Advanced",
            totalQuestions = 12,
            timeLimitMinutes = 60,
            status = MockTestStatus.NOT_STARTED,
            maxMarks = 48f
        )
    }

    private fun sampleQuestions(count: Int = 12): List<MockTestQuestionEntity> {
        return (0 until count).map { idx ->
            val multi = idx == 1
            val opts = listOf(
                "Zero net torque",
                "Constant L </script>",
                "Harmonic decay",
                "Unbounded growth"
            )
            MockTestQuestionEntity(
                id = "q_$idx",
                testId = "test_export_1",
                questionIndex = idx,
                topic = if (idx % 2 == 0) "Mechanics" else "Linear Algebra",
                questionText = if (idx == 0) {
                    "Evaluate </script> x < y & conservation of angular momentum in a central force field."
                } else {
                    "Question ${idx + 1}: Determine the steady-state response and eigenvalues of matrix $idx."
                },
                optionsJson = """["Zero net torque","Constant L </script>","Harmonic decay","Unbounded growth"]""",
                correctOptionIndex = 1,
                explanation = "By Noether's theorem, rotational symmetry yields angular momentum conservation.",
                questionType = if (multi) QuestionType.MULTI_SELECT else QuestionType.SINGLE_CHOICE,
                correctAnswers = if (multi) listOf(opts[0], opts[1]) else listOf(opts[1]),
                sectionName = if (idx < 6) "Physics" else "Mathematics",
                positiveMarks = 4.0f,
                negativeMarks = if (multi) 0.0f else 1.0f
            )
        }
    }

    @Test
    fun generatePdfBytesProducesValidMultiPagePdfWithAnswerKey() {
        val test = sampleTest()
        val questions = sampleQuestions(18)

        val pdfBytes = MockTestExporter.generatePdfBytes(test, questions)
        val pdfText = pdfBytes.toString(Charsets.ISO_8859_1)

        assertTrue(pdfText.startsWith("%PDF-1.4"))
        assertTrue(pdfText.trimEnd().endsWith("%%EOF"))
        assertTrue(pdfText.contains("/Type /Pages"))
        assertTrue(pdfText.contains("JEE Advanced Physics & Calculus"))
        assertTrue(pdfText.contains("ANSWER KEY & EXPLANATIONS"))
        assertTrue(pdfText.contains("Q1:") || pdfText.contains("Q1 "))
        assertTrue(pdfText.contains("A, B") || pdfText.contains("Q2"))
        assertTrue(pdfText.contains("+4") && pdfText.contains("-1"))
    }

    @Test
    fun generateInteractiveHtmlEscapesScriptTagsAndIncludesExamMetadata() {
        val test = sampleTest()
        val questions = sampleQuestions(4)

        val html = MockTestExporter.generateInteractiveHtml(test, questions)

        assertTrue(html.startsWith("<!DOCTYPE html>"))
        assertTrue(html.contains("<title>JEE Advanced Physics &amp; Calculus"))
        val dataMarker = html.indexOf("""<script id="exam-data" type="application/json">""")
        assertTrue(dataMarker > 0)
        val jsonStart = html.indexOf('>', startIndex = dataMarker) + 1
        val scriptEndAfterData = html.indexOf("</script>", startIndex = jsonStart)
        assertTrue(scriptEndAfterData > jsonStart)
        val jsonSlice = html.substring(jsonStart, scriptEndAfterData)
        assertFalse("Unescaped </script> found inside embedded exam-data JSON", jsonSlice.contains("</script>", ignoreCase = true))
        assertTrue(html.contains("@media print"))
        assertTrue(html.contains("positiveMarks"))
        assertTrue(html.contains("negativeMarks"))
        assertTrue(html.contains("Mechanics"))
        assertTrue(html.contains("@media (max-width: 900px)"))
        assertTrue(html.contains("grid-template-columns: minmax(0, 1fr);"))
        assertTrue(html.contains("id=\"mobile-dock\""))
        assertTrue(html.contains("function renderRichText"))
        assertTrue(html.contains("cleanTopic.toLowerCase() !== cleanSection.toLowerCase()"))
        assertTrue(html.contains("opened_html_exam_"))
        assertTrue(html.contains("data-filter"))
        assertTrue(html.contains("id=\"font-menu\""))
        assertTrue(html.contains("[0.80, 0.90, 1.00, 1.15, 1.30, 1.50]"))
    }

    @Test
    fun buildMockTestExportRequestBuildsValidPdfAndHtmlRequests() {
        val test = sampleTest()
        val questions = sampleQuestions(2)

        val pdfReq = buildMockTestExportRequest(test, questions, MockTestExportFormat.PDF)
        assertEquals("application/pdf", pdfReq.mimeType)
        assertEquals("pdf", pdfReq.extension)
        assertTrue(pdfReq.suggestedFileName.endsWith("_mock_test.pdf"))
        assertTrue(pdfReq.bytes.toString(Charsets.ISO_8859_1).startsWith("%PDF-1.4"))

        val htmlReq = buildMockTestExportRequest(test, questions, MockTestExportFormat.HTML)
        assertEquals("text/html", htmlReq.mimeType)
        assertEquals("html", htmlReq.extension)
        assertTrue(htmlReq.suggestedFileName.endsWith("_interactive_exam.html"))
        assertTrue(htmlReq.bytes.toString(Charsets.UTF_8).startsWith("<!DOCTYPE html>"))
    }

    @Test
    fun sanitizePlatformExportFileNameAndSizeFormattingHandleEdgeCases() {
        assertEquals("test_mock_.pdf", sanitizePlatformExportFileName("../../evil/test:mock?.pdf"))
        assertEquals("openED_export", sanitizePlatformExportFileName("   ...   "))
        assertEquals("512 B", formatExportSizeLabel(512L))
        assertEquals("2 KB", formatExportSizeLabel(2048L))
        assertEquals("1.5 MB", formatExportSizeLabel((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun pruneStaleExportFilesDeletesExpiredButKeepsRecentFiles() {
        val dir = tempFolder.newFolder("exports")
        val now = 1_700_000_000_000L
        val oldFile = File(dir, "old.pdf").apply {
            writeText("old")
            setLastModified(now - 25L * 60L * 60L * 1000L)
        }
        val freshFile = File(dir, "fresh.html").apply {
            writeText("fresh")
            setLastModified(now - 10L * 60L * 1000L)
        }

        pruneStaleExportFiles(dir, nowMillis = now)

        assertFalse("Expired staged export should be deleted", oldFile.exists())
        assertTrue("Recent staged export should be kept", freshFile.exists())
    }

    @Test
    fun generatePdfAndHtmlPreserveCustomDecimalMarks() {
        val pattern = org.opened.app.core.database.model.ExamPatternConfig(
            patternId = "custom_entrance",
            examName = "Custom Decimal Test",
            examCategory = ExamCategory.ENTRANCE,
            defaultPositiveMarks = 2.5f,
            defaultNegativeMarks = 0.5f,
            recommendedTotalQuestions = 2,
            recommendedDurationMinutes = 10
        )
        val test = sampleTest().copy(
            title = "Decimal Marking Test",
            totalQuestions = 2,
            maxMarks = 5f,
            patternId = pattern.patternId,
            examPatternJson = pattern.encode()
        )
        val questions = sampleQuestions(2).map {
            it.copy(positiveMarks = 2.5f, negativeMarks = 0.5f)
        }

        val pdfText = MockTestExporter.generatePdfBytes(test, questions).toString(Charsets.ISO_8859_1)
        assertTrue("Expected trimmed decimal marking in PDF", pdfText.contains("+2.5 / -0.5"))
        assertTrue("Expected unattempted skip rule in PDF", pdfText.contains("Skip: 0"))

        val html = MockTestExporter.generateInteractiveHtml(test, questions)
        assertTrue(html.contains("function fmtMark"))
        assertTrue(html.contains("\"defaultPositiveMarks\":2.5"))
        assertTrue(html.contains("\"defaultNegativeMarks\":0.5"))
    }

    @Test
    fun generateInteractiveHtmlNeverLocksSectionsOrQuestionsEvenWithLegacyStrictPattern() {
        val pattern = org.opened.app.core.database.model.ExamPatternConfig(
            patternId = "cat",
            examName = "CAT",
            examCategory = ExamCategory.ENTRANCE,
            strictSectionTimers = true,
            sections = listOf(
                org.opened.app.core.database.model.ExamSectionConfig("Physics", 2, 10),
                org.opened.app.core.database.model.ExamSectionConfig("Mathematics", 2, 10)
            )
        )
        val test = sampleTest().copy(
            totalQuestions = 4,
            patternId = pattern.patternId,
            examPatternJson = pattern.encode()
        )
        val questions = sampleQuestions(4).mapIndexed { idx, q ->
            q.copy(sectionName = if (idx < 2) "Physics" else "Mathematics")
        }

        val html = MockTestExporter.generateInteractiveHtml(test, questions)
        assertTrue(html.contains("\"strictSectionTimers\":false"))
        assertTrue(html.contains("const canPrev = state.current > 0;"))
        assertTrue(html.contains("const hasNext = state.current < data.questions.length - 1;"))
        assertFalse(html.contains("canAccessQuestion"))
        assertFalse(html.contains("ICONS.lock"))
    }

    @Test
    fun generateInteractiveHtmlIncludesPauseAndResumeControlsWithPersistence() {
        val test = sampleTest()
        val questions = sampleQuestions(4)

        val html = MockTestExporter.generateInteractiveHtml(test, questions)

        assertTrue(html.contains("id=\"pause-btn\""))
        assertTrue(html.contains("function togglePause()"))
        assertTrue(html.contains("paused: state.paused"))
        assertTrue(html.contains("if (typeof p.paused === 'boolean' && !state.submitted) state.paused = p.paused;"))
        assertTrue(html.contains("Exam Paused"))
        assertTrue(html.contains("id=\"resume-overlay-btn\""))
        assertTrue(html.contains("id=\"paused-submit-btn\""))
        assertTrue(html.contains("if (state.submitted || state.paused) return;"))
        assertTrue(html.contains("if (state.paused && !state.submitted) return;"))
        assertTrue(html.contains("e.shiftKey && !e.ctrlKey && !e.metaKey && !e.altKey && (e.key === 'P' || e.key === 'p')"))
        assertTrue(html.contains("Shift+P"))
        assertTrue(html.contains("id=\"scratchpad-panel\""))
        assertTrue(html.contains("questionTimes"))
        assertTrue(html.contains("Print Mistakes"))
        assertTrue(html.contains(".timer-pill.paused"))
    }

    @Test
    fun generateAnkiCsvEscapesQuotesAndSupportsMissedOnly() {
        val test = sampleTest()
        val qs = sampleQuestions(2).mapIndexed { idx, q ->
            if (idx == 0) {
                q.copy(
                    questionText = "What does \"conservation\" mean?",
                    userSelectedOption = 0,
                    userSelectedAnswers = listOf(q.optionsList[0])
                )
            } else {
                q.copy(
                    userSelectedOption = 0,
                    userSelectedAnswers = q.correctAnswers
                )
            }
        }
        val allCsv = MockTestExporter.generateAnkiCsv(test, qs, missedOnly = false)
        assertTrue(allCsv.startsWith("Front,Back,Tags"))
        assertTrue(allCsv.contains("\"\"conservation\"\""))
        val missedCsv = MockTestExporter.generateAnkiCsv(test, qs, missedOnly = true)
        val missedLines = missedCsv.lines().filter { it.isNotBlank() }
        // Header + 1 missed question (multi-line content uses quoted fields)
        assertTrue(missedCsv.contains("conservation"))
        assertFalse(missedCsv.contains("Question 2:"))
        assertTrue(missedLines.isNotEmpty())
    }
}
