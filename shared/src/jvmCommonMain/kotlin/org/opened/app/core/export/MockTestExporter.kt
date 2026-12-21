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
 * 2. Self-contained offline-ready Interactive HTML5 Exam Web App (timer, pause/resume, negative marking, section tabs,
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
                append(" • Marking: +${formatNum(pattern.defaultPositiveMarks)} / -${formatNum(pattern.defaultNegativeMarks)} (Skip: 0)")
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
        if (!value.isFinite()) return "0"
        val rounded = java.math.BigDecimal.valueOf(value.toDouble())
            .setScale(2, java.math.RoundingMode.HALF_UP)
        if (rounded.abs() < java.math.BigDecimal("0.005")) return "0"
        return rounded.stripTrailingZeros().toPlainString()
    }

    /**
     * Generates a single-file offline-ready interactive HTML5 CBT exam simulator with:
     * - Countdown timer with pause/resume & free cross-section question navigation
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
            strictSectionTimers = false,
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
<meta name="viewport" content="width=device-width, initial-scale=1.0, viewport-fit=cover">
<title>$safeHtmlTitle — openED Interactive Mock Exam</title>
<style>
  :root {
    --bg: #0c1018; --surface: #141a26; --surface-2: #1c2436; --surface-hover: #253048;
    --border: #2a3449; --border-strong: #3b4966;
    --text: #f1f5f9; --muted: #94a3b8;
    --accent: #38bdf8; --accent-ink: #07131d; --accent-bg: rgba(56,189,248,0.14);
    --green: #34d399; --green-bg: rgba(52,211,153,0.14);
    --red: #f87171; --red-bg: rgba(248,113,113,0.14);
    --amber: #fbbf24; --amber-bg: rgba(251,191,36,0.14);
    --purple: #c084fc; --purple-bg: rgba(192,132,252,0.16);
    --code-bg: #0a0e16;
    --fs: 1;
  }
  body.light {
    --bg: #f6f7fb; --surface: #ffffff; --surface-2: #eff2f8; --surface-hover: #e5eaf3;
    --border: #d9e0ec; --border-strong: #b9c4d6;
    --text: #0f172a; --muted: #475569;
    --accent: #0284c7; --accent-ink: #ffffff; --accent-bg: rgba(2,132,199,0.10);
    --green: #047857; --green-bg: rgba(4,120,87,0.11);
    --red: #dc2626; --red-bg: rgba(220,38,38,0.10);
    --amber: #b45309; --amber-bg: rgba(180,83,9,0.11);
    --purple: #7e22ce; --purple-bg: rgba(126,34,206,0.10);
    --code-bg: #0f172a;
  }
  * { box-sizing: border-box; }
  html, body {
    margin: 0;
    max-width: 100%;
    overflow-x: hidden;
  }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Inter, sans-serif;
    background: var(--bg); color: var(--text);
    -webkit-font-smoothing: antialiased;
  }
  button {
    font-family: inherit; cursor: pointer; border-radius: 10px;
    border: 1px solid var(--border); background: var(--surface-2); color: var(--text);
    padding: 8px 12px; font-weight: 600; font-size: 13px;
    display: inline-flex; align-items: center; justify-content: center; gap: 6px;
    transition: background-color 0.14s ease, border-color 0.14s ease;
    min-height: 38px;
  }
  button:hover:not(:disabled) { background: var(--surface-hover); }
  button.primary { background: var(--accent); color: var(--accent-ink); border-color: transparent; }
  button.primary:hover:not(:disabled) { filter: brightness(1.06); background: var(--accent); }
  button.ghost { background: transparent; border-color: transparent; color: var(--muted); }
  button.ghost:hover:not(:disabled) { background: var(--surface-2); color: var(--text); }
  button.warn { border-color: var(--amber); color: var(--amber); background: transparent; }
  button.warn.flagged { background: var(--amber-bg); }
  button.icon-btn { width: 38px; height: 38px; padding: 0; }
  button:disabled { opacity: 0.42; cursor: not-allowed; }
  .svg-ic { width: 15px; height: 15px; flex: 0 0 auto; stroke: currentColor; fill: none; stroke-width: 2; stroke-linecap: round; stroke-linejoin: round; }

  header {
    display: flex; flex-wrap: wrap; gap: 10px; justify-content: space-between; align-items: center;
    padding: 10px 20px; background: var(--surface); border-bottom: 1px solid var(--border);
    position: sticky; top: 0; z-index: 20;
  }
  .title-wrap { min-width: 0; flex: 1 1 240px; }
  .title-wrap h1 { margin: 0; font-size: 16px; line-height: 1.3; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .title-wrap small { color: var(--muted); font-size: 12px; display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .header-actions { display: flex; flex-wrap: wrap; gap: 6px; align-items: center; }
  .timer-pill {
    padding: 6px 11px; border-radius: 999px; font-weight: 700; font-size: 13px;
    font-variant-numeric: tabular-nums; background: var(--accent-bg); color: var(--accent);
    border: 1px solid var(--accent); display: inline-flex; align-items: center; gap: 5px;
    cursor: pointer; min-height: 36px;
  }
  .timer-pill.low { color: var(--red); border-color: var(--red); background: var(--red-bg); }
  .timer-pill.muted { color: var(--muted); border-color: var(--border); background: var(--surface-2); }
  .timer-pill.paused { color: var(--amber); border-color: var(--amber); background: var(--amber-bg); }
  .layout.paused-layout { grid-template-columns: minmax(0, 1fr); }
  .pause-card {
    max-width: 440px; margin: 24px auto; padding: 28px 24px; text-align: center;
    display: flex; flex-direction: column; align-items: center; gap: 12px;
  }
  .pause-icon-ring {
    width: 56px; height: 56px; border-radius: 50%; display: grid; place-items: center;
    background: var(--amber-bg); color: var(--amber); border: 1px solid var(--amber);
  }
  .pause-icon-ring .svg-ic { width: 26px; height: 26px; }
  .pause-card h2 { margin: 0; font-size: 20px; }
  .pause-card p { margin: 0; font-size: 14px; color: var(--muted); line-height: 1.5; }
  .pause-badges { display: flex; gap: 8px; flex-wrap: wrap; justify-content: center; }
  .pause-actions { display: flex; flex-direction: column; gap: 8px; width: 100%; margin-top: 6px; }
  .pause-actions button { width: 100%; }
  .scratchpad-panel { margin-top: 12px; display: none; }
  .scratchpad-panel.open { display: block; }
  .scratchpad-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 6px; gap: 6px; }
  .scratchpad-area {
    width: 100%; min-height: 110px; max-height: 260px; resize: vertical;
    padding: 10px 12px; border-radius: 10px; border: 1px solid var(--border);
    background: var(--surface-2); color: var(--text);
    font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 13px; line-height: 1.45;
  }

  .layout { display: grid; grid-template-columns: minmax(0, 1fr) 316px; gap: 16px; max-width: 1320px; width: 100%; margin: 16px auto; padding: 0 18px 40px; }
  .layout > div { min-width: 0; }
  .card { background: var(--surface); border: 1px solid var(--border); border-radius: 14px; padding: 18px; min-width: 0; max-width: 100%; }
  .section-bar { display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 12px; }
  .sec-tab { padding: 6px 11px; border-radius: 8px; font-size: 12px; min-height: 32px; background: var(--surface-2); border: 1px solid var(--border); }
  .sec-tab.active { border-color: var(--accent); background: var(--accent-bg); color: var(--accent); }
  .q-meta { display: flex; flex-wrap: wrap; gap: 6px; justify-content: space-between; align-items: center; margin-bottom: 12px; }
  .q-badges { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; min-width: 0; flex: 1 1 auto; }
  .badge { font-size: 11px; font-weight: 700; padding: 3px 9px; border-radius: 999px; background: var(--surface-2); border: 1px solid var(--border); white-space: nowrap; max-width: 100%; overflow: hidden; text-overflow: ellipsis; }
  .badge.accent { color: var(--accent); border-color: var(--accent); background: var(--accent-bg); }
  .badge.amber { color: var(--amber); border-color: var(--amber); background: var(--amber-bg); }

  .q-stem { font-size: calc(16px * var(--fs)); line-height: 1.55; margin-bottom: 16px; overflow-wrap: anywhere; }
  .q-stem p { margin: 0 0 8px; }
  .q-stem p:last-child { margin-bottom: 0; }
  .q-stem pre.code-block, .explanation pre.code-block {
    background: var(--code-bg); color: #e2e8f0; padding: 11px 13px; border-radius: 10px;
    overflow-x: auto; font-size: calc(13px * var(--fs)); line-height: 1.45; margin: 10px 0; border: 1px solid var(--border);
  }
  code.inline-code {
    background: var(--surface-2); border: 1px solid var(--border); padding: 1px 5px;
    border-radius: 5px; font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 0.9em;
  }

  .font-menu {
    display: none; position: fixed; z-index: 60; width: 264px; max-width: calc(100vw - 16px);
    background: var(--surface); border: 1px solid var(--border-strong); border-radius: 12px;
    padding: 12px; box-shadow: 0 12px 30px rgba(0,0,0,0.38);
  }
  .font-menu.open { display: block; }
  .font-step-row { display: flex; align-items: center; justify-content: space-between; gap: 6px; margin-bottom: 10px; }
  .font-pct-label { font-weight: 700; font-size: 13px; font-variant-numeric: tabular-nums; color: var(--accent); min-width: 48px; text-align: center; }
  .font-preset-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 6px; }
  .font-preset-btn { min-height: 34px; padding: 4px 6px; font-size: 12px; }
  .font-preset-btn.active { background: var(--accent-bg); border-color: var(--accent); color: var(--accent); }

  .opt-list { display: flex; flex-direction: column; gap: 9px; }
  .opt-btn {
    display: flex; align-items: flex-start; gap: 11px; text-align: left; width: 100%; padding: 12px 14px;
    border-radius: 11px; border: 1.5px solid var(--border); background: var(--surface-2); font-weight: 500;
    font-size: calc(14.5px * var(--fs)); line-height: 1.45; min-height: 48px; justify-content: flex-start;
  }
  .opt-btn .opt-body { flex: 1 1 auto; min-width: 0; overflow-wrap: anywhere; }
  .opt-btn.selected { border-color: var(--accent); background: var(--accent-bg); }
  .opt-btn.correct-review { border-color: var(--green); background: var(--green-bg); }
  .opt-btn.wrong-review { border-color: var(--red); background: var(--red-bg); }
  .opt-letter {
    min-width: 26px; height: 26px; border-radius: 50%; display: grid; place-items: center;
    font-weight: 700; font-size: 12px; background: var(--surface); border: 1px solid var(--border); flex: 0 0 auto; margin-top: 1px;
  }
  .opt-btn.selected .opt-letter { background: var(--accent); color: var(--accent-ink); border-color: transparent; }

  .nav-row { display: flex; flex-wrap: wrap; gap: 8px; justify-content: space-between; align-items: center; margin-top: 18px; padding-top: 14px; border-top: 1px solid var(--border); }
  .nav-group { display: flex; gap: 8px; align-items: center; }

  #palette-sidebar { position: sticky; top: 72px; align-self: start; }
  .pal-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
  .pal-summary { display: flex; gap: 10px; flex-wrap: wrap; font-size: 11px; color: var(--muted); margin-top: 6px; }
  .palette-grid { display: grid; grid-template-columns: repeat(5, 1fr); gap: 7px; margin-top: 10px; max-height: 430px; overflow-y: auto; padding: 2px; }
  .pal-btn { height: 36px; min-height: 36px; padding: 0; border-radius: 8px; font-weight: 700; font-size: 12px; }
  .pal-not-visited { background: var(--surface-2); color: var(--muted); }
  .pal-not-answered { background: var(--red-bg); border-color: var(--red); color: var(--red); }
  .pal-answered { background: var(--green-bg); border-color: var(--green); color: var(--green); }
  .pal-marked { background: var(--purple-bg); border-color: var(--purple); color: var(--purple); }
  .pal-ans-marked { background: var(--accent-bg); border-color: var(--purple); color: var(--accent); box-shadow: inset 0 -3px 0 var(--green); }
  .pal-current { outline: 2px solid var(--accent); outline-offset: 2px; }

  .legend { display: grid; grid-template-columns: 1fr 1fr; gap: 6px 10px; font-size: 11px; color: var(--muted); margin-top: 12px; }
  .legend-item { display: inline-flex; align-items: center; gap: 6px; }
  .dot { width: 10px; height: 10px; border-radius: 3px; border: 1px solid var(--border); display: inline-block; flex: 0 0 auto; }
  .dot-ans { background: var(--green); border-color: var(--green); }
  .dot-noans { background: var(--red); border-color: var(--red); }
  .dot-mark { background: var(--purple); border-color: var(--purple); }
  .dot-ansmark { background: linear-gradient(135deg, var(--accent) 55%, var(--green) 55%); border-color: var(--purple); }
  .dot-unvis { background: var(--surface-2); }

  .explanation { margin-top: 14px; padding: 12px 14px; border-radius: 10px; background: var(--surface-2); border-left: 3px solid var(--accent); font-size: calc(14px * var(--fs)); line-height: 1.5; }
  .results-banner { margin-bottom: 14px; }
  .metrics { display: grid; grid-template-columns: repeat(auto-fit, minmax(115px, 1fr)); gap: 8px; margin: 12px 0; }
  .metric-box { background: var(--surface-2); padding: 10px 12px; border-radius: 10px; border: 1px solid var(--border); }
  .metric-box .val { font-size: 18px; font-weight: 800; color: var(--accent); }
  .metric-box .lbl { font-size: 11px; color: var(--muted); text-transform: uppercase; }
  .filter-bar { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 10px; }
  .filter-chip { padding: 5px 10px; min-height: 32px; border-radius: 999px; font-size: 12px; }
  .filter-chip.active { background: var(--accent-bg); border-color: var(--accent); color: var(--accent); }

  .mobile-dock { display: none; }
  .drawer-backdrop { display: none; }
  .pal-close-btn { display: none; }

  @media (max-width: 900px) {
    header { position: static; width: 100%; padding: 10px 12px; gap: 8px; }
    .title-wrap { flex-basis: 100%; }
    .title-wrap h1 { font-size: 15px; white-space: normal; }
    .header-actions { width: 100%; justify-content: space-between; }
    .hide-mobile-label { display: none; }
    .layout { grid-template-columns: minmax(0, 1fr); width: 100%; margin: 8px auto 76px; padding: 0 8px 16px; gap: 10px; }
    .card { padding: 14px; border-radius: 12px; }
    .section-bar { flex-wrap: nowrap; max-width: 100%; overflow-x: auto; -webkit-overflow-scrolling: touch; scrollbar-width: none; padding-bottom: 2px; margin-bottom: 10px; }
    .section-bar::-webkit-scrollbar { display: none; }
    .sec-tab { white-space: nowrap; flex: 0 0 auto; }
    .desktop-nav-row { display: none; }
    .mobile-dock {
      display: flex; align-items: center; justify-content: space-between; gap: 6px;
      position: fixed; left: 0; right: 0; bottom: 0; z-index: 30;
      background: var(--surface); border-top: 1px solid var(--border);
      padding: 8px 10px calc(8px + env(safe-area-inset-bottom, 0px));
    }
    .mobile-dock button { min-height: 42px; padding: 8px 10px; font-size: 12.5px; }
    .mobile-pal-trigger { flex: 1 1 auto; min-width: 0; background: var(--surface-2); font-variant-numeric: tabular-nums; }
    #palette-sidebar {
      display: none; position: fixed; left: 0; right: 0; bottom: 0; top: auto; z-index: 50;
      border-radius: 18px 18px 0 0; max-height: 78vh; overflow-y: auto; padding: 16px;
      border-bottom: none; box-shadow: 0 -10px 30px rgba(0,0,0,0.45);
    }
    #palette-sidebar.open { display: block; }
    .drawer-backdrop.open {
      display: block; position: fixed; inset: 0; z-index: 45; background: rgba(0,0,0,0.55);
    }
    .pal-close-btn { display: inline-flex; }
    .palette-grid { grid-template-columns: repeat(6, 1fr); max-height: 44vh; }
  }

  #print-sheet { display: none; }
  @media print {
    body, body.light { background: #ffffff !important; color: #000000 !important; }
    header, .layout, .mobile-dock, .drawer-backdrop, .font-menu { display: none !important; }
    #print-sheet { display: block !important; padding: 12px; font-size: calc(12px * var(--fs)); color: #000; }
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
    <button id="global-timer-pill" type="button" class="timer-pill" title="Click to show or hide timer"></button>
    <button id="pause-btn" type="button" title="Pause exam (Shift+P)" aria-label="Pause exam" aria-pressed="false"></button>
    <button id="scratchpad-btn" type="button" title="Toggle scratchpad">Notes</button>
    <span id="section-timer-pill" class="timer-pill" style="display:none;"></span>
    <button id="font-btn" type="button" aria-expanded="false" aria-controls="font-menu" title="Adjust text size">Aa 100%</button>
    <button id="theme-btn" type="button" class="icon-btn" title="Switch Light / Dark theme" aria-label="Switch theme"></button>
    <button id="print-btn" type="button" title="Print paper">
      <svg class="svg-ic" viewBox="0 0 24 24"><path d="M6 9V2h12v7"/><path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2"/><rect x="6" y="14" width="12" height="8"/></svg>
      <span class="hide-mobile-label">Print</span>
    </button>
    <button id="submit-btn" type="button" class="primary">Submit</button>
  </div>
</header>

<div id="font-menu" class="font-menu" role="dialog" aria-label="Text resize options"></div>

<main class="layout">
  <div>
    <div id="results-card" class="card results-banner" style="display:none;"></div>
    <div id="question-card" class="card"></div>
    <div id="scratchpad-panel" class="card scratchpad-panel">
      <div class="scratchpad-head">
        <strong>Scratchpad</strong>
        <div style="display:flex;gap:6px;">
          <button type="button" class="ghost" id="scratchpad-copy-btn">Copy</button>
          <button type="button" class="ghost" id="scratchpad-clear-btn">Clear</button>
          <button type="button" class="ghost" id="scratchpad-close-btn">Hide</button>
        </div>
      </div>
      <textarea id="scratchpad-area" class="scratchpad-area" placeholder="Rough work, formulas, or eliminations (saved locally)..."></textarea>
    </div>
  </div>
  <aside class="card" id="palette-sidebar"></aside>
</main>

<div id="drawer-backdrop" class="drawer-backdrop"></div>
<nav id="mobile-dock" class="mobile-dock" aria-label="Question navigation"></nav>

<section id="print-sheet"></section>

<script id="exam-data" type="application/json">$safeJson</script>
<script>
(function() {
  const data = JSON.parse(document.getElementById('exam-data').textContent);
  const examStorageKey = 'opened_html_exam_' + (function(str) {
    let h = 2166136261;
    for (let i = 0; i < str.length; i++) { h ^= str.charCodeAt(i); h = Math.imul(h, 16777619); }
    return (h >>> 0).toString(36);
  })(data.title + '|' + data.questions.length);

  const ICONS = {
    clock: '<svg class="svg-ic" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><polyline points="12 7 12 12 15 15"/></svg>',
    pause: '<svg class="svg-ic" viewBox="0 0 24 24"><rect x="6" y="4" width="4" height="16" rx="1"/><rect x="14" y="4" width="4" height="16" rx="1"/></svg>',
    play: '<svg class="svg-ic" viewBox="0 0 24 24"><polygon points="6 4 20 12 6 20 6 4"/></svg>',
    eyeOff: '<svg class="svg-ic" viewBox="0 0 24 24"><path d="M17.94 17.94A10.94 10.94 0 0 1 12 20c-7 0-11-8-11-8a21.8 21.8 0 0 1 5.06-5.94"/><path d="M1 1l22 22"/><path d="M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a21.8 21.8 0 0 1-2.16 3.19"/></svg>',
    flag: '<svg class="svg-ic" viewBox="0 0 24 24"><path d="M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z"/><line x1="4" y1="22" x2="4" y2="15"/></svg>',
    sun: '<svg class="svg-ic" viewBox="0 0 24 24"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M4.93 19.07l1.41-1.41M17.66 6.34l1.41-1.41"/></svg>',
    moon: '<svg class="svg-ic" viewBox="0 0 24 24"><path d="M21 12.79A9 9 0 1 1 11.21 3a7 7 0 0 0 9.79 9.79z"/></svg>',
    grid: '<svg class="svg-ic" viewBox="0 0 24 24"><rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/></svg>'
  };

  const state = {
    current: 0,
    submitted: false,
    paused: false,
    answers: {},
    questionTimes: {},
    scratchpad: '',
    scratchpadOpen: false,
    flagged: new Set(),
    visited: new Set([0]),
    timeRemaining: data.timeLimitMinutes * 60,
    sectionIndex: 0,
    sectionRemaining: data.sections.length ? (data.sections[0].timeLimitMinutes * 60) : 0,
    filter: 'ALL',
    hideTimer: false,
    fontScaleIndex: 2,
    fontMenuOpen: false,
    paletteOpen: false
  };
  const fontScales = [0.80, 0.90, 1.00, 1.15, 1.30, 1.50];
  const defaultFontScaleIndex = 2;

  // Safely restore prior browser progress if available
  try {
    const savedTheme = localStorage.getItem('opened_html_theme');
    if (savedTheme === 'light' || (!savedTheme && window.matchMedia && window.matchMedia('(prefers-color-scheme: light)').matches)) {
      document.body.classList.add('light');
    }
    const rawSaved = localStorage.getItem(examStorageKey);
    if (rawSaved) {
      const p = JSON.parse(rawSaved);
      if (p && typeof p === 'object') {
        if (typeof p.current === 'number' && p.current >= 0 && p.current < data.questions.length) state.current = p.current;
        if (p.answers && typeof p.answers === 'object') state.answers = p.answers;
        if (p.questionTimes && typeof p.questionTimes === 'object') state.questionTimes = p.questionTimes;
        if (typeof p.scratchpad === 'string') state.scratchpad = p.scratchpad;
        if (Array.isArray(p.flagged)) state.flagged = new Set(p.flagged);
        if (Array.isArray(p.visited)) state.visited = new Set(p.visited);
        if (typeof p.timeRemaining === 'number' && p.timeRemaining > 0) state.timeRemaining = p.timeRemaining;
        if (typeof p.sectionIndex === 'number' && p.sectionIndex >= 0) state.sectionIndex = p.sectionIndex;
        if (typeof p.sectionRemaining === 'number' && p.sectionRemaining > 0) state.sectionRemaining = p.sectionRemaining;
        if (typeof p.submitted === 'boolean') state.submitted = p.submitted;
        if (typeof p.paused === 'boolean' && !state.submitted) state.paused = p.paused;
        if (typeof p.fontScaleIndex === 'number' && fontScales[p.fontScaleIndex]) state.fontScaleIndex = p.fontScaleIndex;
      }
    }
  } catch (_) {}

  function saveState() {
    try {
      localStorage.setItem(examStorageKey, JSON.stringify({
        current: state.current,
        submitted: state.submitted,
        paused: state.paused,
        answers: state.answers,
        questionTimes: state.questionTimes,
        scratchpad: state.scratchpad,
        flagged: Array.from(state.flagged),
        visited: Array.from(state.visited),
        timeRemaining: state.timeRemaining,
        sectionIndex: state.sectionIndex,
        sectionRemaining: state.sectionRemaining,
        fontScaleIndex: state.fontScaleIndex
      }));
    } catch (_) {}
  }

  const titleEl = document.getElementById('exam-title');
  const subEl = document.getElementById('exam-subtitle');
  const layoutEl = document.querySelector('.layout');
  const qCard = document.getElementById('question-card');
  const palEl = document.getElementById('palette-sidebar');
  const backdropEl = document.getElementById('drawer-backdrop');
  const mobileDockEl = document.getElementById('mobile-dock');
  const resCard = document.getElementById('results-card');
  const timerPill = document.getElementById('global-timer-pill');
  const pauseBtn = document.getElementById('pause-btn');
  const scratchpadBtn = document.getElementById('scratchpad-btn');
  const scratchpadPanel = document.getElementById('scratchpad-panel');
  const scratchpadArea = document.getElementById('scratchpad-area');
  const secTimerPill = document.getElementById('section-timer-pill');
  if (scratchpadArea) {
    scratchpadArea.value = state.scratchpad || '';
    scratchpadArea.oninput = () => {
      state.scratchpad = scratchpadArea.value;
      saveState();
    };
  }
  const setScratchpadOpen = (open) => {
    state.scratchpadOpen = open;
    if (scratchpadPanel) scratchpadPanel.classList.toggle('open', open);
    if (scratchpadBtn) scratchpadBtn.className = open ? 'primary' : '';
  };
  const themeBtn = document.getElementById('theme-btn');
  const fontBtn = document.getElementById('font-btn');
  const fontMenuEl = document.getElementById('font-menu');
  const submitBtn = document.getElementById('submit-btn');

  function fmtMark(v) {
    const n = Math.round(Number(v || 0) * 100) / 100;
    if (Math.abs(n) < 0.005) return '0';
    return Math.abs(n - Math.trunc(n)) < 0.005 ? String(Math.trunc(n)) : n.toFixed(2).replace(/0$/, '').replace(/\.$/, '');
  }

  titleEl.textContent = data.title;
  subEl.textContent = [data.targetExamName || data.category, data.questions.length + ' Qs', '+' + fmtMark(data.defaultPositiveMarks) + ' / -' + fmtMark(data.defaultNegativeMarks)].filter(Boolean).join(' • ');

  function fmt(sec) {
    const s = Math.max(0, sec | 0);
    const m = Math.floor(s / 60), r = s % 60;
    return String(m).padStart(2, '0') + ':' + String(r).padStart(2, '0');
  }

  function esc(str) {
    return String(str).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');
  }

  function renderInline(escapedText) {
    const codes = [];
    let t = escapedText.replace(/`([^`\n]+)`/g, function(_, c) {
      const idx = codes.length;
      codes.push('<code class="inline-code">' + c + '</code>');
      return '\u0000C' + idx + '\u0000';
    });
    t = t.replace(/\*\*([^*\n]+)\*\*/g, '<strong>$1</strong>');
    t = t.replace(/\*([^*\n]+)\*/g, '<em>$1</em>');
    t = t.replace(/\n/g, '<br>');
    return t.replace(/\u0000C(\d+)\u0000/g, function(_, idx) { return codes[Number(idx)]; });
  }

  function renderRichText(raw) {
    const text = String(raw || '').replace(/\r\n/g, '\n');
    const segments = text.split(/```/);
    let out = '';
    for (let i = 0; i < segments.length; i++) {
      if (i % 2 === 1) {
        const body = segments[i].replace(/^[a-zA-Z0-9_-]+\n/, '');
        out += '<pre class="code-block"><code>' + esc(body.replace(/^\n+|\n+$/g, '')) + '</code></pre>';
      } else {
        const trimmed = segments[i].trim();
        if (!trimmed) continue;
        const paras = trimmed.split(/\n{2,}/);
        for (const p of paras) {
          out += '<p>' + renderInline(esc(p)) + '</p>';
        }
      }
    }
    return out || renderInline(esc(text));
  }

  function syncThemeControls() {
    const isLight = document.body.classList.contains('light');
    themeBtn.innerHTML = isLight ? ICONS.moon : ICONS.sun;
    themeBtn.title = isLight ? 'Switch to Dark theme' : 'Switch to Light theme';
    const scale = fontScales[state.fontScaleIndex] || 1;
    const pct = Math.round(scale * 100);
    document.documentElement.style.setProperty('--fs', String(scale));
    fontBtn.textContent = 'Aa ' + pct + '%';
    if (state.fontMenuOpen) renderFontMenu();
  }

  function renderFontMenu() {
    const scale = fontScales[state.fontScaleIndex] || 1;
    const pct = Math.round(scale * 100);
    let fHtml = '<div style="font-size:12px;font-weight:700;margin-bottom:8px;color:var(--muted);">Text Size</div>';
    fHtml += '<div class="font-step-row">';
    fHtml += '<button type="button" id="fs-dec" ' + (state.fontScaleIndex <= 0 ? 'disabled' : '') + '>A−</button>';
    fHtml += '<span class="font-pct-label">' + pct + '%</span>';
    fHtml += '<button type="button" id="fs-inc" ' + (state.fontScaleIndex >= fontScales.length - 1 ? 'disabled' : '') + '>A+</button>';
    fHtml += '<button type="button" class="ghost" id="fs-reset" ' + (state.fontScaleIndex === defaultFontScaleIndex ? 'disabled' : '') + '>Reset</button>';
    fHtml += '</div><div class="font-preset-grid">';
    fontScales.forEach((val, idx) => {
      const lbl = Math.round(val * 100) + '%';
      fHtml += '<button type="button" class="font-preset-btn ' + (idx === state.fontScaleIndex ? 'active' : '') + '" data-fidx="' + idx + '">' + lbl + '</button>';
    });
    fHtml += '</div>';
    fontMenuEl.innerHTML = fHtml;
    const setScaleIdx = (nextIdx) => {
      state.fontScaleIndex = Math.max(0, Math.min(fontScales.length - 1, nextIdx));
      syncThemeControls();
      saveState();
    };
    const dec = document.getElementById('fs-dec'); if (dec) dec.onclick = () => setScaleIdx(state.fontScaleIndex - 1);
    const inc = document.getElementById('fs-inc'); if (inc) inc.onclick = () => setScaleIdx(state.fontScaleIndex + 1);
    const rst = document.getElementById('fs-reset'); if (rst) rst.onclick = () => setScaleIdx(defaultFontScaleIndex);
    fontMenuEl.querySelectorAll('[data-fidx]').forEach(el => el.onclick = () => setScaleIdx(Number(el.dataset.fidx)));
  }

  function setFontMenuOpen(open) {
    state.fontMenuOpen = open;
    fontBtn.setAttribute('aria-expanded', open ? 'true' : 'false');
    if (open) {
      renderFontMenu();
      const rect = fontBtn.getBoundingClientRect();
      const menuW = Math.min(264, window.innerWidth - 16);
      const clampedLeft = Math.max(8, Math.min(window.innerWidth - menuW - 8, rect.left));
      fontMenuEl.style.top = Math.round(rect.bottom + 6) + 'px';
      fontMenuEl.style.left = Math.round(clampedLeft) + 'px';
    }
    fontMenuEl.classList.toggle('open', open);
  }

  function updateTimersUi() {
    const critical = state.timeRemaining <= 120;
    const visible = critical || !state.hideTimer;
    if (state.paused && !state.submitted) {
      timerPill.innerHTML = ICONS.pause + '<span>' + (visible ? 'Paused • ' + fmt(state.timeRemaining) : 'Paused') + '</span>';
      timerPill.className = 'timer-pill paused';
    } else {
      timerPill.innerHTML = (visible ? ICONS.clock + '<span>' + fmt(state.timeRemaining) + '</span>' : ICONS.eyeOff + '<span>Hidden</span>');
      timerPill.className = 'timer-pill' + (critical ? ' low' : (state.hideTimer ? ' muted' : ''));
    }
    if (pauseBtn) {
      if (state.submitted) {
        pauseBtn.style.display = 'none';
      } else {
        pauseBtn.style.display = '';
        pauseBtn.innerHTML = state.paused ? (ICONS.play + '<span>Resume</span>') : (ICONS.pause + '<span>Pause</span>');
        pauseBtn.className = state.paused ? 'primary' : '';
        pauseBtn.title = state.paused ? 'Resume exam (Shift+P)' : 'Pause exam (Shift+P)';
        pauseBtn.setAttribute('aria-label', state.paused ? 'Resume exam' : 'Pause exam');
        pauseBtn.setAttribute('aria-pressed', state.paused ? 'true' : 'false');
      }
    }
    secTimerPill.style.display = 'none';
    const mobileTimer = document.getElementById('mobile-timer-text');
    if (mobileTimer) {
      mobileTimer.textContent = visible ? fmt(state.timeRemaining) : 'Q' + (state.current + 1) + '/' + data.questions.length;
    }
  }

  function togglePause() {
    if (state.submitted) return;
    state.paused = !state.paused;
    if (state.paused) {
      setPaletteOpen(false);
      setFontMenuOpen(false);
    }
    render();
  }

  function setPaletteOpen(open) {
    state.paletteOpen = open;
    palEl.classList.toggle('open', open);
    backdropEl.classList.toggle('open', open);
  }

  function sectionRanges() {
    if (!data.sections.length) return [];
    const out = [];
    let start = 0;
    for (const s of data.sections) {
      const end = Math.min(data.questions.length - 1, start + s.questionCount - 1);
      const firstMatch = data.questions.findIndex(q => (q.section || '').trim().toLowerCase() === s.name.trim().toLowerCase());
      const jump = firstMatch >= 0 ? firstMatch : start;
      if (start < data.questions.length || firstMatch >= 0) out.push({ name: s.name, start, end, jump, sec: s });
      start = end + 1;
    }
    return out;
  }
  const ranges = sectionRanges();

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

  function matchesFilter(idx) {
    if (!state.submitted || state.filter === 'ALL') return true;
    const answered = (state.answers[idx] || []).length > 0;
    if (state.filter === 'WRONG') return !answered || !isCorrect(idx);
    if (state.filter === 'CORRECT') return answered && isCorrect(idx);
    if (state.filter === 'FLAGGED') return state.flagged.has(idx);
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

  function resetExamAttempt() {
    if (!confirm('Reset answers and restart this practice exam?')) return;
    state.current = 0;
    state.submitted = false;
    state.paused = false;
    state.answers = {};
    state.questionTimes = {};
    state.flagged = new Set();
    state.visited = new Set([0]);
    state.timeRemaining = data.timeLimitMinutes * 60;
    state.sectionIndex = 0;
    state.sectionRemaining = data.sections.length ? (data.sections[0].timeLimitMinutes * 60) : 0;
    state.filter = 'ALL';
    submitBtn.disabled = false;
    submitBtn.textContent = 'Submit';
    resCard.style.display = 'none';
    render();
  }

  function render() {
    if (!state.submitted && !state.paused) state.visited.add(state.current);
    syncThemeControls();
    updateTimersUi();

    if (state.submitted) {
      submitBtn.disabled = true;
      submitBtn.textContent = 'Submitted';
    }

    const q = data.questions[state.current];
    if (!q) return;
    const sel = new Set(state.answers[state.current] || []);
    const cor = new Set(q.correctIndices || []);
    const answeredCount = Object.keys(state.answers).filter(k => (state.answers[k] || []).length > 0).length;

    if (state.paused && !state.submitted) {
      setPaletteOpen(false);
      setFontMenuOpen(false);
      if (scratchpadPanel) scratchpadPanel.classList.remove('open');
      if (layoutEl) layoutEl.classList.add('paused-layout');
      palEl.style.display = 'none';
      mobileDockEl.style.display = 'none';
      const critical = state.timeRemaining <= 120;
      const visible = critical || !state.hideTimer;
      const pausedMsg = visible
        ? ('Timer paused at ' + fmt(state.timeRemaining) + '. Questions are hidden until you resume.')
        : 'Your timer is paused. Questions are hidden until you resume.';
      let pauseHtml = '<div class="pause-card">';
      pauseHtml += '<div class="pause-icon-ring">' + ICONS.pause + '</div>';
      pauseHtml += '<h2>Exam Paused</h2>';
      pauseHtml += '<p>' + esc(pausedMsg) + '</p>';
      pauseHtml += '<div class="pause-badges">';
      pauseHtml += '<span class="badge accent">Answered ' + answeredCount + ' / ' + data.questions.length + '</span>';
      if (state.flagged.size > 0) pauseHtml += '<span class="badge amber">' + state.flagged.size + ' Flagged</span>';
      pauseHtml += '</div>';
      pauseHtml += '<div class="pause-actions">';
      pauseHtml += '<button type="button" class="primary" id="resume-overlay-btn">' + ICONS.play + '<span>Resume Exam</span></button>';
      pauseHtml += '<button type="button" class="ghost" id="paused-submit-btn">Submit Exam</button>';
      pauseHtml += '</div></div>';
      qCard.innerHTML = pauseHtml;
      const resumeOverlayBtn = document.getElementById('resume-overlay-btn');
      if (resumeOverlayBtn) resumeOverlayBtn.onclick = togglePause;
      const pausedSubmitBtn = document.getElementById('paused-submit-btn');
      if (pausedSubmitBtn) pausedSubmitBtn.onclick = () => { if (confirm('Submit mock exam now?')) finishExam(); };
      updateTimersUi();
      saveState();
      return;
    }

    if (layoutEl) layoutEl.classList.remove('paused-layout');
    if (scratchpadPanel) scratchpadPanel.classList.toggle('open', state.scratchpadOpen);
    palEl.style.display = '';
    mobileDockEl.style.display = '';

    let html = '';
    if (ranges.length) {
      html += '<div class="section-bar" id="sec-bar">';
      const curSecLower = (q.section || '').trim().toLowerCase();
      ranges.forEach((r) => {
        const active = curSecLower ? (curSecLower === r.name.trim().toLowerCase()) : (state.current >= r.start && state.current <= r.end);
        html += '<button type="button" class="sec-tab ' + (active ? 'active' : '') + '" data-jump="' + r.jump + '">' + esc(r.name) + '</button>';
      });
      html += '</div>';
    }

    const cleanSection = (q.section || '').trim();
    const cleanTopic = (q.topic || '').trim();
    const isFlagged = state.flagged.has(state.current);

    html += '<div class="q-meta"><div class="q-badges">';
    html += '<span class="badge accent">Q' + (state.current + 1) + ' / ' + data.questions.length + '</span>';
    if (cleanSection) html += '<span class="badge">' + esc(cleanSection) + '</span>';
    if (cleanTopic && cleanTopic.toLowerCase() !== cleanSection.toLowerCase()) {
      html += '<span class="badge">' + esc(cleanTopic) + '</span>';
    }
    if (q.isMultiSelect) html += '<span class="badge amber">Multi-Select</span>';
    if (q.positiveMarks !== 1 || q.negativeMarks > 0) {
      html += '<span class="badge">+' + fmtMark(q.positiveMarks) + ' / -' + fmtMark(q.negativeMarks) + '</span>';
    }
    const qTimeSec = Number(state.questionTimes[state.current] || 0);
    if (state.submitted && qTimeSec > 0) {
      html += '<span class="badge">' + fmt(qTimeSec) + ' spent</span>';
    }
    html += '</div>';
    if (!state.submitted) {
      html += '<button type="button" class="warn ' + (isFlagged ? 'flagged' : '') + '" id="flag-btn">' + ICONS.flag + '<span>' + (isFlagged ? 'Flagged' : 'Flag') + '</span></button>';
    }
    html += '</div>';

    html += '<div class="q-stem">' + renderRichText(q.questionText) + '</div>';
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
      html += '<span class="opt-letter">' + letter + '</span><span class="opt-body">' + renderInline(esc(opt)) + '</span></button>';
    });
    html += '</div>';

    if (state.submitted && q.explanation) {
      html += '<div class="explanation"><strong>Explanation</strong><div style="margin-top:6px;">' + renderRichText(q.explanation) + '</div></div>';
    }

    const canPrev = state.current > 0;
    const hasNext = state.current < data.questions.length - 1;

    html += '<div class="nav-row desktop-nav-row"><div class="nav-group">';
    html += '<button type="button" id="prev-btn" ' + (!canPrev ? 'disabled' : '') + '>← Previous</button>';
    if (!state.submitted) html += '<button type="button" class="ghost" id="clear-btn" ' + (sel.size === 0 ? 'disabled' : '') + '>Clear</button>';
    html += '</div><div class="nav-group">';
    if (hasNext) {
      html += '<button type="button" class="primary" id="next-btn">Next Question →</button>';
    } else if (!state.submitted) {
      html += '<button type="button" class="primary" id="footer-submit-btn">Finish &amp; Submit</button>';
    }
    html += '</div></div>';
    qCard.innerHTML = html;

    // Auto-scroll active section tab into horizontal view on mobile
    try {
      const activeSec = qCard.querySelector('.sec-tab.active');
      if (activeSec && activeSec.scrollIntoView) activeSec.scrollIntoView({ inline: 'nearest', block: 'nearest' });
    } catch (_) {}

    // Mobile fixed bottom thumb bar
    let mHtml = '<button type="button" id="m-prev-btn" ' + (!canPrev ? 'disabled' : '') + '>← Prev</button>';
    mHtml += '<button type="button" class="mobile-pal-trigger" id="m-pal-btn">' + ICONS.grid + '<span>Q' + (state.current + 1) + '/' + data.questions.length + ' • </span><span id="mobile-timer-text">' + fmt(state.timeRemaining) + '</span></button>';
    if (!state.submitted) mHtml += '<button type="button" class="ghost" id="m-clear-btn" ' + (sel.size === 0 ? 'disabled' : '') + '>Clear</button>';
    if (hasNext) {
      mHtml += '<button type="button" class="primary" id="m-next-btn">Next →</button>';
    } else if (!state.submitted) {
      mHtml += '<button type="button" class="primary" id="m-submit-btn">Submit</button>';
    }
    mobileDockEl.innerHTML = mHtml;

    // Bind question card & mobile dock events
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
    const bindNav = (id, fn) => { const el = document.getElementById(id); if (el) el.onclick = fn; };
    bindNav('prev-btn', () => { if (canPrev) { state.current--; render(); } });
    bindNav('m-prev-btn', () => { if (canPrev) { state.current--; render(); } });
    bindNav('next-btn', () => { if (hasNext) { state.current++; render(); } });
    bindNav('m-next-btn', () => { if (hasNext) { state.current++; render(); } });
    bindNav('clear-btn', () => { delete state.answers[state.current]; render(); });
    bindNav('m-clear-btn', () => { delete state.answers[state.current]; render(); });
    bindNav('footer-submit-btn', () => { if (confirm('Submit mock exam now?')) finishExam(); });
    bindNav('m-submit-btn', () => { if (confirm('Submit mock exam now?')) finishExam(); });
    bindNav('m-pal-btn', () => setPaletteOpen(!state.paletteOpen));

    // Render Palette
    let pHtml = '<div class="pal-head"><strong>Question Palette</strong><button type="button" class="ghost pal-close-btn" id="pal-close-btn">Done</button></div>';
    pHtml += '<div class="pal-summary"><span>' + answeredCount + '/' + data.questions.length + ' answered</span><span>•</span><span>' + state.flagged.size + ' flagged</span></div>';
    pHtml += '<div class="palette-grid">';
    data.questions.forEach((_, idx) => {
      if (!matchesFilter(idx)) return;
      const curCls = idx === state.current ? ' pal-current' : '';
      pHtml += '<button type="button" class="pal-btn ' + getPaletteClass(idx) + curCls + '" data-pal="' + idx + '">' + (idx + 1) + '</button>';
    });
    pHtml += '</div>';
    pHtml += '<div class="legend">' +
      '<span class="legend-item"><span class="dot dot-ans"></span>Answered</span>' +
      '<span class="legend-item"><span class="dot dot-noans"></span>Not Answered</span>' +
      '<span class="legend-item"><span class="dot dot-mark"></span>Flagged</span>' +
      '<span class="legend-item"><span class="dot dot-ansmark"></span>Ans &amp; Flagged</span>' +
      '<span class="legend-item"><span class="dot dot-unvis"></span>Not Visited</span></div>';
    if (!state.submitted) {
      pHtml += '<div style="margin-top:14px;"><button type="button" class="primary" style="width:100%;" id="pal-submit-btn">Finish &amp; Submit Exam</button></div>';
    } else {
      pHtml += '<div style="margin-top:14px;"><button type="button" style="width:100%;" id="pal-retake-btn">Retake Practice Exam</button></div>';
    }
    palEl.innerHTML = pHtml;
    palEl.querySelectorAll('[data-pal]').forEach(el => el.onclick = () => {
      state.current = Number(el.dataset.pal);
      setPaletteOpen(false);
      render();
    });
    bindNav('pal-close-btn', () => setPaletteOpen(false));
    bindNav('pal-submit-btn', () => { setPaletteOpen(false); if (confirm('Submit mock exam now?')) finishExam(); });
    bindNav('pal-retake-btn', () => { setPaletteOpen(false); resetExamAttempt(); });

    if (state.submitted) {
      const ev = evaluate();
      resCard.style.display = 'block';
      const filterDefs = [
        ['ALL', 'All (' + data.questions.length + ')'],
        ['WRONG', 'Incorrect / Unanswered (' + (data.questions.length - ev.correct) + ')'],
        ['CORRECT', 'Correct (' + ev.correct + ')'],
        ['FLAGGED', 'Flagged (' + state.flagged.size + ')']
      ];
      let rHtml = '<div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;">';
      rHtml += '<h2 style="margin:0;font-size:18px;">Score: ' + ev.pct + '%</h2>';
      rHtml += '<div style="display:flex;gap:8px;flex-wrap:wrap;">';
      rHtml += '<button type="button" id="res-print-mistakes-btn">Print Mistakes</button>';
      rHtml += '<button type="button" id="res-retake-btn">Retake Exam</button></div></div>';
      rHtml += '<div class="metrics">' +
        '<div class="metric-box"><div class="val">' + fmtMark(ev.raw) + ' / ' + fmtMark(ev.max) + '</div><div class="lbl">Net Marks</div></div>' +
        '<div class="metric-box"><div class="val">' + ev.correct + '</div><div class="lbl">Correct</div></div>' +
        '<div class="metric-box"><div class="val">' + ev.wrong + '</div><div class="lbl">Wrong</div></div>' +
        '<div class="metric-box"><div class="val">' + (data.questions.length - ev.answered) + '</div><div class="lbl">Skipped</div></div>' +
        '</div>';
      rHtml += '<div class="filter-bar">';
      filterDefs.forEach(def => {
        rHtml += '<button type="button" class="filter-chip ' + (state.filter === def[0] ? 'active' : '') + '" data-filter="' + def[0] + '">' + def[1] + '</button>';
      });
      rHtml += '</div>';
      resCard.innerHTML = rHtml;
      resCard.querySelectorAll('[data-filter]').forEach(el => el.onclick = () => {
        state.filter = el.dataset.filter;
        const firstMatch = data.questions.findIndex((_, idx) => matchesFilter(idx));
        if (firstMatch >= 0) state.current = firstMatch;
        render();
      });
      bindNav('res-retake-btn', resetExamAttempt);
      bindNav('res-print-mistakes-btn', () => { buildPrintSheet(true); window.print(); });
    }

    updateTimersUi();
    saveState();
  }

  function finishExam() {
    if (state.submitted) return;
    state.paused = false;
    state.submitted = true;
    render();
  }

  function buildPrintSheet(mistakesOnly) {
    const items = data.questions.map((q, idx) => ({ q, idx })).filter(item => {
      if (!mistakesOnly) return true;
      const ans = state.answers[item.idx] || [];
      return ans.length === 0 || !isCorrect(item.idx);
    });
    const heading = mistakesOnly ? (data.title + ' — Mistakes & Unanswered Review') : data.title;
    let p = '<h1>' + esc(heading) + '</h1><p>' + esc(subEl.textContent) + ' • ' + items.length + ' item(s)</p><hr>';
    if (items.length === 0) {
      p += '<p>No missed or unanswered questions — great work!</p>';
    } else {
      items.forEach(({ q, idx }) => {
        p += '<div class="print-q"><strong>Q' + (idx + 1) + '.</strong> ' + renderRichText(q.questionText) + '<ul>';
        q.options.forEach((o, oi) => p += '<li>' + String.fromCharCode(65 + oi) + '. ' + renderInline(esc(o)) + '</li>');
        p += '</ul>';
        if (mistakesOnly) {
          const key = (q.correctIndices || []).map(i => String.fromCharCode(65 + i)).join(', ');
          p += '<p><strong>Correct: ' + key + '</strong></p><div>' + renderRichText(q.explanation) + '</div>';
        }
        p += '</div>';
      });
      if (!mistakesOnly) {
        p += '<div class="print-key"><h2>Answer Key &amp; Explanations</h2>';
        data.questions.forEach((q, idx) => {
          const key = (q.correctIndices || []).map(i => String.fromCharCode(65 + i)).join(', ');
          p += '<div style="margin-bottom:10px;"><strong>Q' + (idx + 1) + (q.topic ? ' (' + esc(q.topic) + ')' : '') + ': ' + key + '</strong><div>' + renderRichText(q.explanation) + '</div></div>';
        });
        p += '</div>';
      }
    }
    document.getElementById('print-sheet').innerHTML = p;
  }

  themeBtn.onclick = () => {
    document.body.classList.toggle('light');
    try { localStorage.setItem('opened_html_theme', document.body.classList.contains('light') ? 'light' : 'dark'); } catch (_) {}
    syncThemeControls();
  };
  fontBtn.onclick = (e) => {
    e.stopPropagation();
    setFontMenuOpen(!state.fontMenuOpen);
  };
  document.addEventListener('click', (e) => {
    if (state.fontMenuOpen && !fontMenuEl.contains(e.target) && e.target !== fontBtn) {
      setFontMenuOpen(false);
    }
  });
  timerPill.onclick = () => {
    if (state.timeRemaining <= 120) return;
    state.hideTimer = !state.hideTimer;
    updateTimersUi();
    if (state.paused && !state.submitted) render();
  };
  if (pauseBtn) pauseBtn.onclick = togglePause;
  if (scratchpadBtn) scratchpadBtn.onclick = () => { if (!state.paused || state.submitted) setScratchpadOpen(!state.scratchpadOpen); };
  const scCopy = document.getElementById('scratchpad-copy-btn');
  if (scCopy) scCopy.onclick = () => { try { navigator.clipboard && navigator.clipboard.writeText(state.scratchpad || ''); } catch (_) {} };
  const scClear = document.getElementById('scratchpad-clear-btn');
  if (scClear) scClear.onclick = () => { state.scratchpad = ''; if (scratchpadArea) scratchpadArea.value = ''; saveState(); };
  const scClose = document.getElementById('scratchpad-close-btn');
  if (scClose) scClose.onclick = () => setScratchpadOpen(false);
  backdropEl.onclick = () => setPaletteOpen(false);
  document.getElementById('print-btn').onclick = () => { buildPrintSheet(false); window.print(); };
  submitBtn.onclick = () => { if (confirm('Submit mock exam now?')) finishExam(); };

  document.addEventListener('keydown', (e) => {
    if (e.ctrlKey || e.metaKey || e.altKey) return;
    if (e.target && (e.target.tagName === 'TEXTAREA' || e.target.tagName === 'INPUT')) return;
    if (e.key === 'Escape' && state.fontMenuOpen) { setFontMenuOpen(false); return; }
    if (e.key === 'Escape' && state.paletteOpen) { setPaletteOpen(false); return; }
    if (e.key === '+' || e.key === '=') {
      state.fontScaleIndex = Math.min(fontScales.length - 1, state.fontScaleIndex + 1);
      syncThemeControls(); saveState(); return;
    } else if (e.key === '-' || e.key === '_') {
      state.fontScaleIndex = Math.max(0, state.fontScaleIndex - 1);
      syncThemeControls(); saveState(); return;
    } else if (e.key === '0') {
      state.fontScaleIndex = defaultFontScaleIndex;
      syncThemeControls(); saveState(); return;
    }
    if (!state.submitted && e.shiftKey && !e.ctrlKey && !e.metaKey && !e.altKey && (e.key === 'P' || e.key === 'p')) {
      e.preventDefault();
      togglePause();
      return;
    }
    if (state.paused && !state.submitted) return;
    if (e.key === 'ArrowRight' || e.key === 'n' || e.key === 'N') {
      if (state.current < data.questions.length - 1) { state.current++; render(); }
    } else if (e.key === 'ArrowLeft' || e.key === 'p' || e.key === 'P') {
      if (state.current > 0) { state.current--; render(); }
    } else if (!state.submitted && (e.key === 'f' || e.key === 'F')) {
      if (state.flagged.has(state.current)) state.flagged.delete(state.current); else state.flagged.add(state.current);
      render();
    } else if (!state.submitted && ['1','2','3','4'].includes(e.key)) {
      const oi = Number(e.key) - 1;
      const q = data.questions[state.current];
      if (q && oi < q.options.length) {
        const cur = state.answers[state.current] ? [...state.answers[state.current]] : [];
        if (q.isMultiSelect) {
          const pos = cur.indexOf(oi);
          if (pos >= 0) cur.splice(pos, 1); else cur.push(oi);
          state.answers[state.current] = cur.sort((a,b) => a - b);
        } else state.answers[state.current] = [oi];
        render();
      }
    }
  });

  setInterval(() => {
    if (state.submitted || state.paused) return;
    state.questionTimes[state.current] = Number(state.questionTimes[state.current] || 0) + 1;
    state.timeRemaining = Math.max(0, state.timeRemaining - 1);
    if (state.timeRemaining === 0) finishExam();
    else {
      updateTimersUi();
      if (state.timeRemaining % 5 === 0) saveState();
    }
  }, 1000);

  render();
})();
</script>
</body>
</html>
        """.trimIndent()
    }

    /**
     * Generates an RFC-4180 CSV deck ready for direct Anki import (Front, Back, Tags).
     */
    fun generateAnkiCsv(
        test: MockTestEntity,
        questions: List<MockTestQuestionEntity>,
        missedOnly: Boolean = false
    ): String {
        val pool = if (missedOnly) {
            questions.filter { !it.isCorrect }.sortedBy { it.questionIndex }
        } else {
            questions.sortedBy { it.questionIndex }
        }
        val sb = StringBuilder()
        sb.appendLine("Front,Back,Tags")
        val examTag = sanitizeFileBase(test.targetExamName.ifBlank { test.examCategory.name })
        pool.forEach { q ->
            val optionsBlock = q.optionsList.mapIndexed { idx, opt ->
                val letter = ('A' + idx)
                "$letter) ${formatTextForHtmlSource(opt)}"
            }.joinToString("\n")
            val front = "${formatTextForHtmlSource(q.questionText)}\n\n$optionsBlock"
            val correctLabels = q.effectiveCorrectIndices.map { idx ->
                val letter = ('A' + idx)
                val optText = q.optionsList.getOrNull(idx).orEmpty()
                "$letter) ${formatTextForHtmlSource(optText)}"
            }.joinToString("; ")
            val explanation = formatTextForHtmlSource(q.explanation)
            val back = buildString {
                append("Correct: ").append(correctLabels)
                if (explanation.isNotBlank()) {
                    append("\n\n").append(explanation)
                }
            }
            val tags = listOf("openED", examTag, sanitizeFileBase(q.topic.ifBlank { "general" }))
                .filter { it.isNotBlank() }
                .joinToString(" ")
            sb.appendLine("${escapeCsvField(front)},${escapeCsvField(back)},${escapeCsvField(tags)}")
        }
        return sb.toString()
    }

    private fun escapeCsvField(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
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
