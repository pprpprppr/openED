package org.opened.app.core.export

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.entity.QuestionType

class MockTestExporterTest {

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
    }
}
