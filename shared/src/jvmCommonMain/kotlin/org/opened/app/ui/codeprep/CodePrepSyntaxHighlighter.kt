package org.opened.app.ui.codeprep

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import org.opened.app.core.codeprep.CodePrepCatalog
import org.opened.app.ui.theme.CodeCommentColor
import org.opened.app.ui.theme.CodeKeywordColor
import org.opened.app.ui.theme.CodeNumberColor
import org.opened.app.ui.theme.CodeStringColor
import org.opened.app.ui.theme.CodeTypeColor

/**
 * Character-preserving multi-language syntax highlighter for the Code Playground editor.
 * Preserves exact string length so OffsetMapping.Identity stays 1:1 with cursor/selection positions.
 */
object CodePrepSyntaxHighlighter {

    private val defaultTextColor = Color(0xFFE6EDF3)
    private val punctuationColor = Color(0xFFC9D1D9)
    private val yamlKeyColor = Color(0xFF7EE787)
    private val todoBgColor = Color(0x3DF59E0B)
    private val todoFgColor = Color(0xFFFBBF24)

    private val generalKeywords = setOf(
        "fun", "val", "var", "class", "interface", "object", "return", "if", "else", "elif",
        "for", "while", "do", "when", "in", "is", "as", "import", "package", "try", "catch",
        "finally", "throw", "null", "None", "True", "False", "true", "false", "this", "super",
        "def", "async", "await", "fn", "let", "mut", "pub", "struct", "enum", "impl", "match",
        "const", "static", "void", "int", "char", "float", "double", "bool", "except", "with",
        "yield", "lambda", "pass", "from", "global", "function", "typeof", "instanceof", "new",
        "switch", "case", "default", "break", "continue", "trait", "type", "where", "func",
        "defer", "go", "select", "chan", "range", "export", "implements", "extends",
        // Terraform / HCL
        "resource", "data", "variable", "output", "locals", "provider", "module", "terraform",
        "dynamic", "for_each", "count", "depends_on", "lifecycle", "backend", "required_providers",
        // Dockerfile
        "FROM", "RUN", "CMD", "LABEL", "EXPOSE", "ENV", "ADD", "COPY", "ENTRYPOINT", "VOLUME",
        "USER", "WORKDIR", "ARG", "HEALTHCHECK", "SHELL",
        // Bash
        "fi", "then", "done", "esac", "local", "echo", "exit", "set", "grep", "awk", "sed",
        // SQL
        "select", "from", "where", "insert", "into", "values", "update", "set", "delete",
        "join", "inner", "left", "right", "on", "group", "by", "order", "having", "limit",
        "create", "table", "drop", "alter", "primary", "key", "distinct", "union", "as", "with",
        "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE",
        "JOIN", "INNER", "LEFT", "RIGHT", "ON", "GROUP", "BY", "ORDER", "HAVING", "LIMIT",
        "CREATE", "TABLE", "DROP", "ALTER", "PRIMARY", "KEY", "DISTINCT", "UNION", "AS", "WITH",
        "COUNT", "SUM", "AVG", "MAX", "MIN", "COALESCE", "OVER", "PARTITION", "CASE", "WHEN", "THEN", "ELSE", "END"
    )

    private val types = setOf(
        "Int", "Long", "Float", "Double", "Boolean", "String", "List", "Map", "Set",
        "Flow", "Result", "Unit", "Any", "Array", "Vec", "Option", "Some", "Ok", "Err", "Promise",
        "Deployment", "Service", "Ingress", "ConfigMap", "Secret", "Pod", "CronJob",
        "StatefulSet", "HorizontalPodAutoscaler", "NetworkPolicy", "Role", "RoleBinding",
        "apiVersion", "kind", "metadata", "spec", "string", "number", "bool", "list", "map", "object", "any"
    )

    fun visualTransformation(language: String): VisualTransformation {
        val normalized = CodePrepCatalog.normalizeLanguageId(language)
        return VisualTransformation { text ->
            TransformedText(highlight(text.text, normalized), OffsetMapping.Identity)
        }
    }

    fun highlight(code: String, language: String): AnnotatedString {
        val normalized = CodePrepCatalog.normalizeLanguageId(language)
        val isYaml = normalized == "yaml" || normalized == "kubernetes"
        return buildAnnotatedString {
            val lines = code.split('\n')
            lines.forEachIndexed { lineIndex, line ->
                val hasTodo = line.contains("TODO", ignoreCase = true) ||
                    line.contains("FIXME", ignoreCase = true) ||
                    line.contains("___")

                if (isYaml) {
                    appendHighlightedYamlLine(line, hasTodo)
                } else {
                    appendHighlightedCodeLine(line, normalized, hasTodo)
                }

                if (lineIndex < lines.lastIndex) {
                    append('\n')
                }
            }
        }
    }

    private fun AnnotatedString.Builder.appendHighlightedYamlLine(line: String, highlightTodo: Boolean) {
        val trimmed = line.trimStart()
        val indentLen = line.length - trimmed.length
        if (indentLen > 0) append(line.substring(0, indentLen))

        if (trimmed.startsWith("#")) {
            val style = if (highlightTodo) {
                SpanStyle(color = todoFgColor, background = todoBgColor, fontWeight = FontWeight.SemiBold)
            } else {
                SpanStyle(color = CodeCommentColor)
            }
            pushStyle(style)
            append(trimmed)
            pop()
            return
        }

        var idx = 0
        if (trimmed.startsWith("- ")) {
            pushStyle(SpanStyle(color = CodeKeywordColor, fontWeight = FontWeight.Bold))
            append("- ")
            pop()
            idx = 2
        }

        val colonPos = findYamlColon(trimmed, idx)
        if (colonPos > idx) {
            pushStyle(SpanStyle(color = yamlKeyColor, fontWeight = FontWeight.Medium))
            append(trimmed.substring(idx, colonPos))
            pop()
            pushStyle(SpanStyle(color = punctuationColor))
            append(":")
            pop()
            appendHighlightedValueTokens(trimmed.substring(colonPos + 1), highlightTodo)
        } else {
            appendHighlightedValueTokens(trimmed.substring(idx), highlightTodo)
        }
    }

    private fun AnnotatedString.Builder.appendHighlightedValueTokens(segment: String, highlightTodo: Boolean) {
        var i = 0
        while (i < segment.length) {
            val c = segment[i]
            if (c == '#' && (i == 0 || segment[i - 1] == ' ')) {
                val style = if (highlightTodo) {
                    SpanStyle(color = todoFgColor, background = todoBgColor, fontWeight = FontWeight.SemiBold)
                } else {
                    SpanStyle(color = CodeCommentColor)
                }
                pushStyle(style)
                append(segment.substring(i))
                pop()
                return
            }
            if (c == '"' || c == '\'') {
                val q = c
                val start = i++
                while (i < segment.length && segment[i] != q) {
                    if (segment[i] == '\\' && i + 1 < segment.length) i++
                    i++
                }
                if (i < segment.length) i++
                pushStyle(SpanStyle(color = CodeStringColor))
                append(segment.substring(start, i))
                pop()
                continue
            }
            if (c == '_' && segment.startsWith("___", i)) {
                val start = i
                while (i < segment.length && segment[i] == '_') i++
                pushStyle(SpanStyle(color = todoFgColor, background = todoBgColor, fontWeight = FontWeight.Bold))
                append(segment.substring(start, i))
                pop()
                continue
            }
            if (c.isDigit()) {
                val start = i
                while (i < segment.length && (segment[i].isDigit() || segment[i] == '.')) i++
                pushStyle(SpanStyle(color = CodeNumberColor))
                append(segment.substring(start, i))
                pop()
                continue
            }
            if (c.isLetter() || c == '_') {
                val start = i
                while (i < segment.length && (segment[i].isLetterOrDigit() || segment[i] == '_' || segment[i] == '-')) i++
                val word = segment.substring(start, i)
                val color = when {
                    word == "TODO" || word == "FIXME" -> todoFgColor
                    word in setOf("true", "false", "null") -> CodeKeywordColor
                    word in types -> CodeTypeColor
                    else -> defaultTextColor
                }
                pushStyle(SpanStyle(color = color))
                append(word)
                pop()
                continue
            }
            pushStyle(SpanStyle(color = punctuationColor))
            append(c)
            pop()
            i++
        }
    }

    private fun AnnotatedString.Builder.appendHighlightedCodeLine(
        line: String,
        language: String,
        highlightTodo: Boolean
    ) {
        val trimmed = line.trimStart()
        val isLineComment = trimmed.startsWith("#") ||
            trimmed.startsWith("//") ||
            (language == "sql" && trimmed.startsWith("--"))
        if (isLineComment) {
            val indentLen = line.length - trimmed.length
            if (indentLen > 0) append(line.substring(0, indentLen))
            val style = if (highlightTodo) {
                SpanStyle(color = todoFgColor, background = todoBgColor, fontWeight = FontWeight.SemiBold)
            } else {
                SpanStyle(color = CodeCommentColor)
            }
            pushStyle(style)
            append(trimmed)
            pop()
            return
        }

        var i = 0
        while (i < line.length) {
            val c = line[i]
            val next = line.getOrNull(i + 1)

            if ((c == '/' && next == '/') || c == '#' || (language == "sql" && c == '-' && next == '-')) {
                val tail = line.substring(i)
                val style = if (tail.contains("TODO", ignoreCase = true) || tail.contains("FIXME", ignoreCase = true)) {
                    SpanStyle(color = todoFgColor, background = todoBgColor, fontWeight = FontWeight.SemiBold)
                } else {
                    SpanStyle(color = CodeCommentColor)
                }
                pushStyle(style)
                append(tail)
                pop()
                return
            }

            if (c == '"' || c == '\'' || c == '`') {
                val q = c
                val start = i++
                while (i < line.length && line[i] != q) {
                    if (line[i] == '\\' && i + 1 < line.length) i++
                    i++
                }
                if (i < line.length) i++
                pushStyle(SpanStyle(color = CodeStringColor))
                append(line.substring(start, i))
                pop()
                continue
            }

            if (c == '_' && line.startsWith("___", i)) {
                val start = i
                while (i < line.length && line[i] == '_') i++
                pushStyle(SpanStyle(color = todoFgColor, background = todoBgColor, fontWeight = FontWeight.Bold))
                append(line.substring(start, i))
                pop()
                continue
            }

            if (c.isLetter() || c == '_') {
                val start = i
                while (i < line.length && (line[i].isLetterOrDigit() || line[i] == '_')) i++
                val word = line.substring(start, i)
                when {
                    word == "TODO" || word == "FIXME" -> {
                        pushStyle(SpanStyle(color = todoFgColor, background = todoBgColor, fontWeight = FontWeight.Bold))
                        append(word)
                        pop()
                    }
                    word in generalKeywords -> {
                        pushStyle(SpanStyle(color = CodeKeywordColor, fontWeight = FontWeight.SemiBold))
                        append(word)
                        pop()
                    }
                    word in types -> {
                        pushStyle(SpanStyle(color = CodeTypeColor))
                        append(word)
                        pop()
                    }
                    else -> {
                        pushStyle(SpanStyle(color = defaultTextColor))
                        append(word)
                        pop()
                    }
                }
                continue
            }

            if (c.isDigit()) {
                val start = i
                while (i < line.length && (line[i].isDigit() || line[i] == '.' || line[i] == 'x' || line[i] == 'L' || line[i] == 'f')) {
                    i++
                }
                pushStyle(SpanStyle(color = CodeNumberColor))
                append(line.substring(start, i))
                pop()
                continue
            }

            pushStyle(SpanStyle(color = punctuationColor))
            append(c)
            pop()
            i++
        }
    }

    private fun findYamlColon(line: String, startFrom: Int): Int {
        var inSingle = false
        var inDouble = false
        for (i in startFrom until line.length) {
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
}
