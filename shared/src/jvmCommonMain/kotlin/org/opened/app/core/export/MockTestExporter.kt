package org.opened.app.core.export

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.model.ExamPatternCatalog
import org.opened.app.core.database.model.ExamPatternConfig
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shared cross-platform Mock Exam exporter generating:
 * 1. Printable multi-page PDF-1.4 document (Question Paper + trailing Answer Key & Explanations pages).
 * 2. Self-contained offline-ready Interactive HTML5 Exam Web App (timer, negative marking, section locks,
 *    NTA 5-state palette, instant grading & explanations, and @media print support).
 */
object MockTestExporter {

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @Serializable
    private data class HtmlQuestionPayload(
        val index: Int,
        val topic: String,
        val section: String,
        val questionText: String,
        val options: List<String>,
        val isMultiSelect: Boolean,
        val correctIndices: List<Int>,
        val explanation: String,
        val positiveMarks: Float,
        val negativeMarks: Float
    )

    @Serializable
    private data class HtmlSectionPayload(
        val name: String,
        val questionCount: Int,
        val timeLimitMinutes: Int,
        val cutoffPercent: Float
    )

    @Serializable
    private data class HtmlExamPayload(
        val title: String,
        val targetExamName: String,
        val category: String,
        val timeLimitMinutes: Int,
        val strictSectionTimers: Boolean,
        val enforceSectionCutoffs: Boolean,
        val overallCutoffPercent: Float,
        val defaultPositiveMarks: Float,
        val defaultNegativeMarks: Float,
        val sections: List<HtmlSectionPayload>,
        val questions: List<HtmlQuestionPayload>
    )

    fun sanitizeFileBase(title: String): String {
        val cleaned = title.replace(Regex("""[^a-zA-Z0-9._-]+"""), "_").trim('_', '.')
        return cleaned.ifBlank { "openED_mock_exam" }.take(60)
    }

    /**
     * Converts LaTeX escapes and mathematical Unicode symbols into clean WinAnsi/ASCII-safe text
     * so PDF Type1 standard fonts render equations cleanly without garbled bytes.
     */
    fun formatTextForPdf(raw: String): String {
        var s = raw
            .replace("\\%", "%")
            .replace("\\$", "$")
            .replace("\\&", "&")
            .replace("\\#", "#")
            .replace(Regex("""`?\[\[(.*?)\]\]`?""")) { it.groupValues[1] }
            .replace("✦", "")
            .replace("★", "")
            .replace("\r\n", "\n")

        // Convert common LaTeX constructs into clear readable notation
        s = s.replace(Regex("""\$\$|\$"""), "")
        repeat(3) {
            s = s.replace(Regex("""\\frac\{([^{}]+)\}\{([^{}]+)\}""")) { "(${it.groupValues[1]})/(${it.groupValues[2]})" }
            s = s.replace(Regex("""\\sqrt\{([^{}]+)\}""")) { "sqrt(${it.groupValues[1]})" }
        }
        val latexMap = listOf(
            "\\leq" to "<=", "\\le" to "<=",
            "\\geq" to ">=", "\\ge" to ">=",
            "\\neq" to "!=", "\\ne" to "!=",
            "\\approx" to "~=",
            "\\times" to "x", "\\cdot" to "*", "\\pm" to "+/-",
            "\\rightarrow" to "->", "\\to" to "->", "\\Rightarrow" to "=>",
            "\\leftrightarrow" to "<->",
            "\\infty" to "infinity",
            "\\alpha" to "alpha", "\\beta" to "beta", "\\gamma" to "gamma",
            "\\delta" to "delta", "\\Delta" to "Delta", "\\theta" to "theta",
            "\\lambda" to "lambda", "\\mu" to "mu", "\\sigma" to "sigma",
            "\\Sigma" to "Sigma", "\\pi" to "pi", "\\omega" to "omega",
            "\\Omega" to "Ohm", "\\sum" to "sum", "\\int" to "integral",
            "\\partial" to "d", "\\nabla" to "grad",
            "\\in" to " in ", "\\notin" to " not in ",
            "\\subset" to " subset ", "\\cup" to " U ", "\\cap" to " & ",
            "\\circ" to " deg"
        )
        for ((k, v) in latexMap) {
            s = s.replace(k, v)
        }
        s = s.replace(Regex("""\\(?:text|mathrm|mathbf|mathit)\{([^{}]+)\}""")) { it.groupValues[1] }
        s = s.replace("^{", "^(").replace("_{", "_(")
            .replace("{", "").replace("}", "")

        val unicodeMap = mapOf(
            '≤' to "<=", '≥' to ">=", '≠' to "!=", '≈' to "~=",
            '×' to "x", '÷' to "/", '±' to "+/-", '·' to "*",
            '→' to "->", '⇒' to "=>", '←' to "<-", '↔' to "<->",
            '∞' to "infinity", '√' to "sqrt", '∑' to "sum", '∫' to "integral",
            'α' to "alpha", 'β' to "beta", 'γ' to "gamma", 'δ' to "delta",
            'Δ' to "Delta", 'θ' to "theta", 'λ' to "lambda", 'μ' to "mu",
            'π' to "pi", 'σ' to "sigma", 'Σ' to "Sigma", 'ω' to "omega", 'Ω' to "Ohm",
            '–' to "-", '—' to "-", '’' to "'", '‘' to "'", '“' to "\"", '”' to "\"",
            '•' to "*", '°' to " deg"
        )
        val out = StringBuilder(s.length)
        for (ch in s) {
            val mapped = unicodeMap[ch]
            when {
                mapped != null -> out.append(mapped)
                ch == '\n' || ch == '\t' -> out.append(ch)
                ch.code in 32..126 -> out.append(ch)
                ch.code == 160 -> out.append(' ')
                else -> out.append(' ')
            }
        }
        return out.toString()
    }

    private enum class PdfFont(val resourceName: String) {
        REGULAR("F1"),
        BOLD("F2"),
        ITALIC("F3")
    }

    private data class StyledLine(
        val text: String,
        val font: PdfFont = PdfFont.REGULAR,
        val fontSize: Float = 10f,
        val leading: Float = 14f,
        val indentX: Float = 0f,
        val isDivider: Boolean = false
    )

    fun generatePdfBytes(
        test: MockTestEntity,
        questions: List<MockTestQuestionEntity>
    ): ByteArray {
        val sortedQuestions = questions.sortedBy { it.questionIndex }
        val pattern = ExamPatternCatalog.decodePattern(test.examPatternJson)
        val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(test.createdAt))

        val pageWidth = 595f
        val pageHeight = 842f
        val marginX = 48f
        val usableWidth = pageWidth - marginX * 2f
        val topY = pageHeight - 50f
        val bottomMargin = 52f

        val pages = mutableListOf<List<Pair<Float, StyledLine>>>()
        var currentPageLines = mutableListOf<Pair<Float, StyledLine>>()
        var cursorY = topY

        fun startNewPage() {
            if (currentPageLines.isNotEmpty()) {
                pages.add(currentPageLines)
                currentPageLines = mutableListOf()
            }
            cursorY = topY
        }

        fun approxCharWidth(fontSize: Float, font: PdfFont): Float {
            return fontSize * when (font) {
                PdfFont.BOLD -> 0.54f
                else -> 0.50f
            }
        }

        fun wrapText(text: String, font: PdfFont, fontSize: Float, indentX: Float): List<String> {
            val maxChars = ((usableWidth - indentX) / approxCharWidth(fontSize, font)).toInt().coerceAtLeast(24)
            val result = mutableListOf<String>()
            for (paragraph in text.split('\n')) {
                val trimmed = paragraph.trimEnd()
                if (trimmed.isEmpty()) {
                    result.add("")
                    continue
                }
                val words = trimmed.split(Regex("""\s+"""))
                var current = StringBuilder()
                for (w in words) {
                    if (w.length > maxChars) {
                        if (current.isNotEmpty()) {
                            result.add(current.toString())
                            current = StringBuilder()
                        }
                        var idx = 0
                        while (idx < w.length) {
                            val end = (idx + maxChars).coerceAtMost(w.length)
                            result.add(w.substring(idx, end))
                            idx = end
                        }
                    } else if (current.isEmpty()) {
                        current.append(w)
                    } else if (current.length + 1 + w.length <= maxChars) {
                        current.append(' ').append(w)
                    } else {
                        result.add(current.toString())
                        current = StringBuilder(w)
                    }
                }
                if (current.isNotEmpty()) result.add(current.toString())
            }
            return result
        }

        fun appendBlock(text: String, font: PdfFont = PdfFont.REGULAR, fontSize: Float = 10f, leading: Float = 14f, indentX: Float = 0f) {
            val wrapped = wrapText(formatTextForPdf(text), font, fontSize, indentX)
            for (line in wrapped) {
                if (cursorY - leading < bottomMargin) {
                    startNewPage()
                }
                currentPageLines.add(cursorY to StyledLine(line, font, fontSize, leading, indentX))
                cursorY -= leading
            }
        }

        fun appendDivider() {
            if (cursorY - 12f < bottomMargin) startNewPage()
            currentPageLines.add(cursorY to StyledLine("", isDivider = true, leading = 10f))
            cursorY -= 10f
        }

        // === Part 1: Printable Question Paper ===
        appendBlock(test.title, PdfFont.BOLD, 16f, 22f)
        val examMeta = buildString {
            if (test.targetExamName.isNotBlank()) append("${test.targetExamName} • ")
            append("${test.examCategory.name} • ${sortedQuestions.size} Questions • ${test.timeLimitMinutes} mins")
            if (pattern != null) {
                append(" • Marking: +${formatNum(pattern.defaultPositiveMarks)} / -${formatNum(pattern.defaultNegativeMarks)}")
            }
        }
        appendBlock(examMeta, PdfFont.ITALIC, 9.5f, 14f)
        appendBlock("Created: $dateStr    Name: ________________________    Score: ____ / ____", PdfFont.REGULAR, 9.5f, 16f)
        appendDivider()

        var lastSection = ""
        for ((i, q) in sortedQuestions.withIndex()) {
            if (q.sectionName.isNotBlank() && !q.sectionName.equals(lastSection, ignoreCase = true)) {
                lastSection = q.sectionName
                if (cursorY < bottomMargin + 70f) startNewPage()
                cursorY -= 4f
                appendBlock("SECTION: ${q.sectionName.uppercase(Locale.US)} (+${formatNum(q.positiveMarks)} / -${formatNum(q.negativeMarks)})", PdfFont.BOLD, 11f, 16f)
            }

            if (cursorY < bottomMargin + 60f) startNewPage()
            val multiTag = if (q.isMultiSelect) " [Multi-Select]" else ""
            val topicSuffix = if (q.topic.isNotBlank()) " [${q.topic}]" else ""
            appendBlock("Q${i + 1}.$multiTag$topicSuffix ${q.questionText}", PdfFont.BOLD, 10f, 14f)

            q.optionsList.forEachIndexed { optIdx, optText ->
                val letter = ('A' + optIdx)
                appendBlock("[ ] $letter. $optText", PdfFont.REGULAR, 9.5f, 13f, indentX = 14f)
            }
            cursorY -= 6f
        }

        // === Part 2: Answer Key & Explanations Appendix (Fresh Page) ===
        startNewPage()
        appendBlock("ANSWER KEY & EXPLANATIONS — ${test.title}", PdfFont.BOLD, 14f, 20f)
        appendBlock("Offline Answer Reference • ${sortedQuestions.size} Questions", PdfFont.ITALIC, 9.5f, 14f)
        appendDivider()

        // Compact Key Table Rows (4 per line)
        val keyEntries = sortedQuestions.mapIndexed { idx, q ->
            val letters = q.effectiveCorrectIndices.joinToString(",") { ('A' + it).toString() }
            "Q${idx + 1}: $letters"
        }
        keyEntries.chunked(4).forEach { chunk ->
            appendBlock(chunk.joinToString("     |     "), PdfFont.BOLD, 9.5f, 14f)
        }
        appendDivider()

        for ((i, q) in sortedQuestions.withIndex()) {
            if (cursorY < bottomMargin + 44f) startNewPage()
            val letters = q.effectiveCorrectIndices.joinToString(", ") { ('A' + it).toString() }
            val answerTexts = q.effectiveCorrectIndices.mapNotNull { q.optionsList.getOrNull(it) }.joinToString(" | ")
            val topicTag = if (q.topic.isNotBlank()) " (${q.topic})" else ""
            appendBlock("Q${i + 1}$topicTag — Answer: $letters ($answerTexts)", PdfFont.BOLD, 9.5f, 13.5f)
            if (q.explanation.isNotBlank()) {
                appendBlock("Explanation: ${q.explanation}", PdfFont.REGULAR, 9f, 12.5f, indentX = 12f)
            }
            cursorY -= 5f
        }

        if (currentPageLines.isNotEmpty()) pages.add(currentPageLines)

        return buildPdfBinary(pages, pageWidth, pageHeight, marginX)
    }

    private fun buildPdfBinary(
        pages: List<List<Pair<Float, StyledLine>>>,
        pageWidth: Float,
        pageHeight: Float,
        marginX: Float
    ): ByteArray {
        val totalPages = pages.size
        // Object numbering:
        // 1: Catalog, 2: Pages, 3: F1 Regular, 4: F2 Bold, 5: F3 Italic
        // For each page idx p in 0 until totalPages:
        //   pageObj = 6 + p * 2
        //   contentObj = 7 + p * 2
        val objects = linkedMapOf<Int, ByteArray>()
        objects[3] = "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>".toByteArray(StandardCharsets.US_ASCII)
        objects[4] = "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>".toByteArray(StandardCharsets.US_ASCII)
        objects[5] = "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Oblique /Encoding /WinAnsiEncoding >>".toByteArray(StandardCharsets.US_ASCII)

        val pageRefs = mutableListOf<Int>()
        pages.forEachIndexed { pageIdx, items ->
            val pageObjId = 6 + pageIdx * 2
            val contentObjId = 7 + pageIdx * 2
            pageRefs.add(pageObjId)

            val stream = StringBuilder()
            for ((y, item) in items) {
                if (item.isDivider) {
                    stream.append(String.format(Locale.US, "0.75 w 0.78 0.78 0.78 RG %.1f %.1f m %.1f %.1f l S 0 0 0 RG\n", marginX, y + 4f, pageWidth - marginX, y + 4f))
                } else if (item.text.isNotEmpty()) {
                    val x = marginX + item.indentX
                    val esc = pdfEscape(item.text)
                    stream.append(String.format(Locale.US, "BT /%s %.1f Tf %.2f %.2f Td (%s) Tj ET\n", item.font.resourceName, item.fontSize, x, y, esc))
                }
            }
            // Page Footer
            val footer = pdfEscape("openED Printable Exam • Page ${pageIdx + 1} of $totalPages")
            stream.append(String.format(Locale.US, "BT /F3 8.5 Tf %.2f 26.0 Td (%s) Tj ET\n", marginX, footer))

            val streamBytes = stream.toString().toByteArray(StandardCharsets.ISO_8859_1)
            val contentHeader = "<< /Length ${streamBytes.size} >>\nstream\n".toByteArray(StandardCharsets.US_ASCII)
            val contentFooter = "\nendstream".toByteArray(StandardCharsets.US_ASCII)
            val contentFull = ByteArrayOutputStream().apply {
                write(contentHeader)
                write(streamBytes)
                write(contentFooter)
            }.toByteArray()
            objects[contentObjId] = contentFull

            objects[pageObjId] = (
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${pageWidth.toInt()} ${pageHeight.toInt()}] " +
                    "/Resources << /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R >> >> /Contents $contentObjId 0 R >>"
                ).toByteArray(StandardCharsets.US_ASCII)
        }

        objects[2] = "<< /Type /Pages /Kids [${pageRefs.joinToString(" ") { "$it 0 R" }}] /Count ${pageRefs.size} >>".toByteArray(StandardCharsets.US_ASCII)
        objects[1] = "<< /Type /Catalog /Pages 2 0 R >>".toByteArray(StandardCharsets.US_ASCII)

        val bos = ByteArrayOutputStream()
        bos.write("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n".toByteArray(StandardCharsets.ISO_8859_1))

        val maxObj = 5 + pages.size * 2
        val offsets = LongArray(maxObj + 1)
        for (id in 1..maxObj) {
            offsets[id] = bos.size().toLong()
            bos.write("$id 0 obj\n".toByteArray(StandardCharsets.US_ASCII))
            bos.write(objects[id]!!)
            bos.write("\nendobj\n".toByteArray(StandardCharsets.US_ASCII))
        }

        val xrefStart = bos.size().toLong()
        bos.write("xref\n0 ${maxObj + 1}\n".toByteArray(StandardCharsets.US_ASCII))
        bos.write("0000000000 65535 f \n".toByteArray(StandardCharsets.US_ASCII))
        for (id in 1..maxObj) {
            bos.write(String.format(Locale.US, "%010d 00000 n \n", offsets[id]).toByteArray(StandardCharsets.US_ASCII))
        }
        bos.write("trailer\n<< /Size ${maxObj + 1} /Root 1 0 R >>\nstartxref\n$xrefStart\n%%EOF\n".toByteArray(StandardCharsets.US_ASCII))
        return bos.toByteArray()
    }

    private fun pdfEscape(text: String): String {
        val sb = StringBuilder(text.length + 8)
        for (ch in text) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '(' -> sb.append("\\(")
                ')' -> sb.append("\\)")
                '\r', '\n' -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun formatNum(value: Float): String {
        return if (value % 1f == 0f) value.toInt().toString() else String.format(Locale.US, "%.2f", value)
    }

    /**
     * Generates a single-file offline-ready interactive HTML5 CBT exam simulator with:
     * - Countdown timer & strict per-section timers (if configured)
     * - Negative marking & sectional cutoff scoring
     * - NTA 5-state palette
     * - Single & multi-select question handling
     * - Instant grading, solutions & print mode
     */
    fun generateInteractiveHtml(
        test: MockTestEntity,
        questions: List<MockTestQuestionEntity>
    ): String {
        val sortedQuestions = questions.sortedBy { it.questionIndex }
        val pattern: ExamPatternConfig? = ExamPatternCatalog.decodePattern(test.examPatternJson)

        val payload = HtmlExamPayload(
            title = test.title,
            targetExamName = test.targetExamName,
            category = test.examCategory.displayName,
            timeLimitMinutes = test.timeLimitMinutes.coerceAtLeast(1),
            strictSectionTimers = pattern?.strictSectionTimers ?: false,
            enforceSectionCutoffs = pattern?.enforceSectionCutoffs ?: false,
            overallCutoffPercent = pattern?.overallCutoffPercent ?: 0f,
            defaultPositiveMarks = pattern?.defaultPositiveMarks ?: (sortedQuestions.firstOrNull()?.positiveMarks ?: 1f),
            defaultNegativeMarks = pattern?.defaultNegativeMarks ?: (sortedQuestions.firstOrNull()?.negativeMarks ?: 0f),
            sections = pattern?.sections?.map {
                HtmlSectionPayload(it.name, it.questionCount, it.timeLimitMinutes, it.cutoffPercent)
            }.orEmpty(),
            questions = sortedQuestions.mapIndexed { idx, q ->
                HtmlQuestionPayload(
                    index = idx,
                    topic = q.topic,
                    section = q.sectionName,
                    questionText = formatTextForHtmlSource(q.questionText),
                    options = q.optionsList.map { formatTextForHtmlSource(it) },
                    isMultiSelect = q.isMultiSelect,
                    correctIndices = q.effectiveCorrectIndices,
                    explanation = formatTextForHtmlSource(q.explanation),
                    positiveMarks = q.positiveMarks,
                    negativeMarks = q.negativeMarks
                )
            }
        )

        val safeJson = json.encodeToString(payload).replace("</", "<\\/")
        val safeHtmlTitle = escapeHtml(test.title)

        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>$safeHtmlTitle — openED Interactive Mock Exam</title>
<style>
  :root {
    --bg: #0f172a; --surface: #1e293b; --surface-2: #273449; --border: #334155;
    --text: #f8fafc; --muted: #94a3b8; --accent: #38bdf8; --accent-bg: rgba(56,189,248,0.14);
    --green: #22c55e; --red: #ef4444; --amber: #f59e0b; --purple: #a855f7;
  }
  body.light {
    --bg: #f8fafc; --surface: #ffffff; --surface-2: #f1f5f9; --border: #cbd5e1;
    --text: #0f172a; --muted: #475569; --accent: #0284c7; --accent-bg: rgba(2,132,199,0.10);
    --green: #16a34a; --red: #dc2626; --amber: #d97706; --purple: #7e22ce;
  }
  * { box-sizing: border-box; }
  body { margin: 0; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; background: var(--bg); color: var(--text); }
  header {
    display: flex; flex-wrap: wrap; gap: 12px; justify-content: space-between; align-items: center;
    padding: 14px 22px; background: var(--surface); border-bottom: 1px solid var(--border); position: sticky; top: 0; z-index: 20;
  }
  .title-wrap h1 { margin: 0; font-size: 18px; }
  .title-wrap small { color: var(--muted); font-size: 12px; }
  .header-actions { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
  .timer-pill { padding: 7px 12px; border-radius: 999px; font-weight: 700; font-variant-numeric: tabular-nums; background: var(--accent-bg); color: var(--accent); border: 1px solid var(--accent); }
  .timer-pill.low { color: var(--red); border-color: var(--red); background: rgba(239,68,68,0.14); }
  button {
    cursor: pointer; border-radius: 9px; border: 1px solid var(--border); background: var(--surface-2);
    color: var(--text); padding: 8px 14px; font-weight: 600; font-size: 13px;
  }
  button.primary { background: var(--accent); color: #0b1120; border-color: transparent; }
  body.light button.primary { color: #ffffff; }
  button.danger { background: var(--red); color: #ffffff; border-color: transparent; }
  button.warn { border-color: var(--amber); color: var(--amber); }
  button:disabled { opacity: 0.45; cursor: not-allowed; }
  .layout { display: grid; grid-template-columns: 1fr 310px; gap: 18px; max-width: 1260px; margin: 20px auto; padding: 0 18px 48px; }
  @media (max-width: 900px) { .layout { grid-template-columns: 1fr; } }
  .card { background: var(--surface); border: 1px solid var(--border); border-radius: 14px; padding: 20px; }
  .section-bar { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 14px; }
  .sec-tab { padding: 6px 12px; border-radius: 8px; font-size: 12px; border: 1px solid var(--border); background: var(--surface-2); }
  .sec-tab.active { border-color: var(--accent); background: var(--accent-bg); color: var(--accent); }
  .q-meta { display: flex; flex-wrap: wrap; gap: 8px; justify-content: space-between; align-items: center; margin-bottom: 14px; }
  .badge { font-size: 11px; font-weight: 700; padding: 3px 9px; border-radius: 999px; background: var(--surface-2); border: 1px solid var(--border); }
  .q-stem { font-size: 16px; line-height: 1.55; margin-bottom: 18px; white-space: pre-wrap; }
  .opt-list { display: flex; flex-direction: column; gap: 10px; }
  .opt-btn {
    display: flex; align-items: flex-start; gap: 12px; text-align: left; width: 100%; padding: 13px 15px;
    border-radius: 11px; border: 1.5px solid var(--border); background: var(--surface-2); font-weight: 500; line-height: 1.45;
  }
  .opt-btn.selected { border-color: var(--accent); background: var(--accent-bg); }
  .opt-btn.correct-review { border-color: var(--green); background: rgba(34,197,94,0.14); }
  .opt-btn.wrong-review { border-color: var(--red); background: rgba(239,68,68,0.14); }
  .opt-letter { min-width: 26px; height: 26px; border-radius: 50%; display: grid; place-items: center; font-weight: 700; font-size: 12px; background: var(--surface); border: 1px solid var(--border); }
  .opt-btn.selected .opt-letter { background: var(--accent); color: #0f172a; border-color: transparent; }
  .nav-row { display: flex; flex-wrap: wrap; gap: 10px; justify-content: space-between; margin-top: 20px; padding-top: 16px; border-top: 1px solid var(--border); }
  .palette-grid { display: grid; grid-template-columns: repeat(5, 1fr); gap: 8px; margin-top: 12px; }
  .pal-btn { height: 36px; padding: 0; border-radius: 8px; font-weight: 700; font-size: 12px; }
  .pal-not-visited { background: var(--surface-2); color: var(--muted); }
  .pal-not-answered { background: rgba(239,68,68,0.18); border-color: var(--red); color: var(--red); }
  .pal-answered { background: rgba(34,197,94,0.20); border-color: var(--green); color: var(--green); }
  .pal-marked { background: rgba(168,85,247,0.20); border-color: var(--purple); color: var(--purple); }
  .pal-ans-marked { background: rgba(56,189,248,0.20); border-color: var(--purple); color: var(--accent); box-shadow: inset 0 -3px 0 var(--green); }
  .pal-current { outline: 2px solid var(--accent); outline-offset: 2px; }
  .legend { display: grid; grid-template-columns: 1fr 1fr; gap: 6px; font-size: 11px; color: var(--muted); margin-top: 12px; }
  .explanation { margin-top: 16px; padding: 13px; border-radius: 10px; background: var(--surface-2); border-left: 3px solid var(--accent); font-size: 14px; line-height: 1.5; }
  .results-banner { margin-bottom: 16px; }
  .metrics { display: grid; grid-template-columns: repeat(auto-fit, minmax(135px, 1fr)); gap: 10px; margin: 14px 0; }
  .metric-box { background: var(--surface-2); padding: 12px; border-radius: 10px; border: 1px solid var(--border); }
  .metric-box .val { font-size: 20px; font-weight: 800; color: var(--accent); }
  .metric-box .lbl { font-size: 11px; color: var(--muted); text-transform: uppercase; }
  #print-sheet { display: none; }
  @media print {
    body, body.light { background: #ffffff !important; color: #000000 !important; }
    header, .layout { display: none !important; }
    #print-sheet { display: block !important; padding: 12px; font-size: 12px; color: #000; }
    .print-q { margin-bottom: 14px; page-break-inside: avoid; }
    .print-key { page-break-before: always; }
  }
</style>
</head>
<body>
<header>
  <div class="title-wrap">
    <h1 id="exam-title"></h1>
    <small id="exam-subtitle"></small>
  </div>
  <div class="header-actions">
    <span id="section-timer-pill" class="timer-pill" style="display:none;"></span>
    <span id="global-timer-pill" class="timer-pill"></span>
    <button id="theme-btn" type="button">Light / Dark</button>
    <button id="print-btn" type="button">Print Paper</button>
    <button id="submit-btn" type="button" class="primary">Submit Exam</button>
  </div>
</header>

<main class="layout">
  <div>
    <div id="results-card" class="card results-banner" style="display:none;"></div>
    <div id="question-card" class="card"></div>
  </div>
  <aside class="card" id="palette-sidebar"></aside>
</main>

<section id="print-sheet"></section>

<script id="exam-data" type="application/json">$safeJson</script>
<script>
(function() {
  const data = JSON.parse(document.getElementById('exam-data').textContent);
  const state = {
    current: 0,
    submitted: false,
    answers: {},
    flagged: new Set(),
    visited: new Set([0]),
    timeRemaining: data.timeLimitMinutes * 60,
    sectionIndex: 0,
    sectionRemaining: data.sections.length ? (data.sections[0].timeLimitMinutes * 60) : 0,
    filter: 'ALL'
  };

  const titleEl = document.getElementById('exam-title');
  const subEl = document.getElementById('exam-subtitle');
  const qCard = document.getElementById('question-card');
  const palEl = document.getElementById('palette-sidebar');
  const resCard = document.getElementById('results-card');
  const timerPill = document.getElementById('global-timer-pill');
  const secTimerPill = document.getElementById('section-timer-pill');
  const submitBtn = document.getElementById('submit-btn');

  titleEl.textContent = data.title;
  subEl.textContent = [data.targetExamName || data.category, data.questions.length + ' Qs', '+' + data.defaultPositiveMarks + ' / -' + data.defaultNegativeMarks].filter(Boolean).join(' • ');

  function fmt(sec) {
    const s = Math.max(0, sec | 0);
    const m = Math.floor(s / 60), r = s % 60;
    return String(m).padStart(2, '0') + ':' + String(r).padStart(2, '0');
  }

  function esc(str) {
    return String(str).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');
  }

  function sectionRanges() {
    if (!data.sections.length) return [];
    const out = [];
    let start = 0;
    for (const s of data.sections) {
      const end = Math.min(data.questions.length - 1, start + s.questionCount - 1);
      if (start < data.questions.length) out.push({ name: s.name, start, end, sec: s });
      start = end + 1;
    }
    return out;
  }
  const ranges = sectionRanges();

  function canAccessQuestion(idx) {
    if (state.submitted || !data.strictSectionTimers || !ranges.length) return true;
    const r = ranges[state.sectionIndex];
    return idx >= r.start && idx <= r.end;
  }

  function getPaletteClass(idx) {
    const ans = (state.answers[idx] || []).length > 0;
    const mk = state.flagged.has(idx);
    if (ans && mk) return 'pal-ans-marked';
    if (mk) return 'pal-marked';
    if (ans) return 'pal-answered';
    if (state.visited.has(idx)) return 'pal-not-answered';
    return 'pal-not-visited';
  }

  function isCorrect(idx) {
    const q = data.questions[idx];
    const sel = new Set(state.answers[idx] || []);
    const cor = new Set(q.correctIndices || []);
    if (sel.size === 0 || sel.size !== cor.size) return false;
    for (const x of sel) if (!cor.has(x)) return false;
    return true;
  }

  function evaluate() {
    let raw = 0, max = 0, correct = 0, wrong = 0, answered = 0;
    const secMap = {};
    data.questions.forEach((q, idx) => {
      const sName = q.section || 'General';
      if (!secMap[sName]) secMap[sName] = { total: 0, correct: 0, wrong: 0, raw: 0, max: 0 };
      secMap[sName].total++;
      secMap[sName].max += q.positiveMarks;
      max += q.positiveMarks;
      const sel = state.answers[idx] || [];
      if (sel.length > 0) {
        answered++;
        if (isCorrect(idx)) {
          correct++; secMap[sName].correct++; raw += q.positiveMarks; secMap[sName].raw += q.positiveMarks;
        } else {
          wrong++; secMap[sName].wrong++; raw -= q.negativeMarks; secMap[sName].raw -= q.negativeMarks;
        }
      }
    });
    const pct = max > 0 ? Math.max(0, Math.min(100, Math.round((raw / max) * 100))) : 0;
    return { raw, max, pct, correct, wrong, answered, secMap };
  }

  function render() {
    state.visited.add(state.current);
    timerPill.textContent = '⏱ ' + fmt(state.timeRemaining);
    timerPill.className = 'timer-pill' + (state.timeRemaining <= 120 ? ' low' : '');
    if (data.strictSectionTimers && ranges.length && !state.submitted) {
      secTimerPill.style.display = 'inline-block';
      secTimerPill.textContent = ranges[state.sectionIndex].name + ': ' + fmt(state.sectionRemaining);
    } else {
      secTimerPill.style.display = 'none';
    }

    const q = data.questions[state.current];
    const sel = new Set(state.answers[state.current] || []);
    const cor = new Set(q.correctIndices || []);

    let html = '';
    if (ranges.length) {
      html += '<div class="section-bar">';
      ranges.forEach((r, sIdx) => {
        const active = (state.current >= r.start && state.current <= r.end);
        const locked = !state.submitted && data.strictSectionTimers && sIdx !== state.sectionIndex;
        html += '<button type="button" class="sec-tab ' + (active ? 'active' : '') + '" ' + (locked ? 'disabled' : 'data-jump="' + r.start + '"') + '>' + esc(r.name) + (locked ? ' 🔒' : '') + '</button>';
      });
      html += '</div>';
    }

    html += '<div class="q-meta"><div style="display:flex;gap:6px;flex-wrap:wrap;">';
    html += '<span class="badge">Q' + (state.current + 1) + ' / ' + data.questions.length + '</span>';
    if (q.section) html += '<span class="badge">' + esc(q.section) + '</span>';
    if (q.topic) html += '<span class="badge">' + esc(q.topic) + '</span>';
    if (q.isMultiSelect) html += '<span class="badge" style="color:var(--amber);">Multi-Select</span>';
    html += '<span class="badge">+' + q.positiveMarks + ' / -' + q.negativeMarks + '</span></div>';
    if (!state.submitted) {
      html += '<button type="button" class="warn" id="flag-btn">' + (state.flagged.has(state.current) ? '★ Flagged' : '☆ Mark for Review') + '</button>';
    }
    html += '</div>';

    html += '<div class="q-stem">' + esc(q.questionText) + '</div>';
    html += '<div class="opt-list">';
    q.options.forEach((opt, oi) => {
      const letter = String.fromCharCode(65 + oi);
      const isSel = sel.has(oi);
      const isCor = cor.has(oi);
      let cls = 'opt-btn';
      if (state.submitted) {
        if (isCor) cls += ' correct-review';
        else if (isSel && !isCor) cls += ' wrong-review';
      } else if (isSel) cls += ' selected';
      html += '<button type="button" class="' + cls + '" ' + (state.submitted ? 'disabled' : 'data-opt="' + oi + '"') + '>';
      html += '<span class="opt-letter">' + letter + '</span><span>' + esc(opt) + '</span></button>';
    });
    html += '</div>';

    if (state.submitted && q.explanation) {
      html += '<div class="explanation"><strong>Explanation:</strong><br>' + esc(q.explanation) + '</div>';
    }

    html += '<div class="nav-row"><div style="display:flex;gap:8px;">';
    html += '<button type="button" id="prev-btn" ' + ((state.current === 0 || !canAccessQuestion(state.current - 1)) ? 'disabled' : '') + '>← Previous</button>';
    if (!state.submitted) html += '<button type="button" id="clear-btn">Clear Response</button>';
    html += '</div><div style="display:flex;gap:8px;">';
    const hasNext = state.current < data.questions.length - 1;
    if (hasNext && canAccessQuestion(state.current + 1)) {
      html += '<button type="button" class="primary" id="next-btn">Next Question →</button>';
    } else if (!state.submitted && data.strictSectionTimers && state.sectionIndex < ranges.length - 1) {
      html += '<button type="button" class="primary" id="next-sec-btn">Next Section →</button>';
    }
    html += '</div></div>';
    qCard.innerHTML = html;

    // Bind question card events
    qCard.querySelectorAll('[data-jump]').forEach(el => el.onclick = () => { state.current = Number(el.dataset.jump); render(); });
    qCard.querySelectorAll('[data-opt]').forEach(el => el.onclick = () => {
      const oi = Number(el.dataset.opt);
      const cur = state.answers[state.current] ? [...state.answers[state.current]] : [];
      if (q.isMultiSelect) {
        const pos = cur.indexOf(oi);
        if (pos >= 0) cur.splice(pos, 1); else cur.push(oi);
        state.answers[state.current] = cur.sort((a,b) => a - b);
      } else {
        state.answers[state.current] = [oi];
      }
      render();
    });
    const flagBtn = document.getElementById('flag-btn');
    if (flagBtn) flagBtn.onclick = () => {
      if (state.flagged.has(state.current)) state.flagged.delete(state.current);
      else state.flagged.add(state.current);
      render();
    };
    const prevBtn = document.getElementById('prev-btn');
    if (prevBtn) prevBtn.onclick = () => { if (state.current > 0 && canAccessQuestion(state.current - 1)) { state.current--; render(); } };
    const nextBtn = document.getElementById('next-btn');
    if (nextBtn) nextBtn.onclick = () => { if (canAccessQuestion(state.current + 1)) { state.current++; render(); } };
    const clearBtn = document.getElementById('clear-btn');
    if (clearBtn) clearBtn.onclick = () => { delete state.answers[state.current]; render(); };
    const nextSecBtn = document.getElementById('next-sec-btn');
    if (nextSecBtn) nextSecBtn.onclick = () => advanceSection();

    // Render Palette
    let pHtml = '<strong>Question Palette</strong>';
    pHtml += '<div class="palette-grid">';
    data.questions.forEach((_, idx) => {
      const locked = !canAccessQuestion(idx);
      const curCls = idx === state.current ? ' pal-current' : '';
      pHtml += '<button type="button" class="pal-btn ' + getPaletteClass(idx) + curCls + '" ' + (locked ? 'disabled' : 'data-pal="' + idx + '"') + '>' + (idx + 1) + '</button>';
    });
    pHtml += '</div>';
    pHtml += '<div class="legend"><span>🟩 Answered</span><span>🟥 Not Answered</span><span>🟪 Marked Review</span><span>🟦 Ans &amp; Marked</span><span>⬜ Not Visited</span></div>';
    if (state.submitted) {
      const ev = evaluate();
      resCard.style.display = 'block';
      let rHtml = '<h2 style="margin:0 0 6px;">Exam Score: ' + ev.pct + '%</h2>';
      rHtml += '<div class="metrics">' +
        '<div class="metric-box"><div class="val">' + ev.raw.toFixed(2) + ' / ' + ev.max.toFixed(2) + '</div><div class="lbl">Net Marks</div></div>' +
        '<div class="metric-box"><div class="val">' + ev.correct + '</div><div class="lbl">Correct</div></div>' +
        '<div class="metric-box"><div class="val">' + ev.wrong + '</div><div class="lbl">Wrong</div></div>' +
        '<div class="metric-box"><div class="val">' + (data.questions.length - ev.answered) + '</div><div class="lbl">Skipped</div></div>' +
        '</div>';
      resCard.innerHTML = rHtml;
    }
    palEl.innerHTML = pHtml;
    palEl.querySelectorAll('[data-pal]').forEach(el => el.onclick = () => { state.current = Number(el.dataset.pal); render(); });
  }

  function advanceSection() {
    if (state.sectionIndex < ranges.length - 1) {
      state.sectionIndex++;
      state.sectionRemaining = ranges[state.sectionIndex].sec.timeLimitMinutes * 60;
      state.current = ranges[state.sectionIndex].start;
      render();
    } else {
      finishExam();
    }
  }

  function finishExam() {
    if (state.submitted) return;
    state.submitted = true;
    submitBtn.disabled = true;
    submitBtn.textContent = 'Submitted';
    render();
  }

  function buildPrintSheet() {
    let p = '<h1>' + esc(data.title) + '</h1><p>' + esc(subEl.textContent) + '</p><hr>';
    data.questions.forEach((q, idx) => {
      p += '<div class="print-q"><strong>Q' + (idx + 1) + '. ' + esc(q.questionText) + '</strong><ul>';
      q.options.forEach((o, oi) => p += '<li>' + String.fromCharCode(65 + oi) + '. ' + esc(o) + '</li>');
      p += '</ul></div>';
    });
    p += '<div class="print-key"><h2>Answer Key &amp; Explanations</h2>';
    data.questions.forEach((q, idx) => {
      const key = (q.correctIndices || []).map(i => String.fromCharCode(65 + i)).join(', ');
      p += '<p><strong>Q' + (idx + 1) + ' (' + esc(q.topic) + '): ' + key + '</strong><br>' + esc(q.explanation) + '</p>';
    });
    p += '</div>';
    document.getElementById('print-sheet').innerHTML = p;
  }

  document.getElementById('theme-btn').onclick = () => document.body.classList.toggle('light');
  document.getElementById('print-btn').onclick = () => { buildPrintSheet(); window.print(); };
  submitBtn.onclick = () => { if (confirm('Submit mock exam now?')) finishExam(); };

  setInterval(() => {
    if (state.submitted) return;
    state.timeRemaining = Math.max(0, state.timeRemaining - 1);
    if (data.strictSectionTimers && ranges.length) {
      state.sectionRemaining = Math.max(0, state.sectionRemaining - 1);
      if (state.sectionRemaining === 0) advanceSection();
    }
    if (state.timeRemaining === 0) finishExam();
    else {
      timerPill.textContent = '⏱ ' + fmt(state.timeRemaining);
      if (data.strictSectionTimers && ranges.length) {
        secTimerPill.textContent = ranges[state.sectionIndex].name + ': ' + fmt(state.sectionRemaining);
      }
    }
  }, 1000);

  render();
})();
</script>
</body>
</html>
        """.trimIndent()
    }

    private fun formatTextForHtmlSource(raw: String): String {
        return raw
            .replace("\\%", "%")
            .replace("\\$", "$")
            .replace("\\&", "&")
            .replace("\\#", "#")
            .replace(Regex("""`?\[\[(.*?)\]\]`?""")) { it.groupValues[1] }
            .replace("✦", "")
            .replace("★", "")
            .trim()
    }

    private fun escapeHtml(text: String): String {
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }
}
