package org.opened.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.opened.app.ui.theme.CanvasCodeLight
import org.opened.app.ui.theme.CanvasControlsBgDark
import org.opened.app.ui.theme.CanvasEdgeLabelBgDark
import org.opened.app.ui.theme.CanvasEdgeLabelColor
import org.opened.app.ui.theme.CanvasLabelLight
import org.opened.app.ui.theme.CanvasNodeDark
import org.opened.app.ui.theme.CanvasSurfaceDark
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class DiagramNodeSpec(
    val id: String,
    val label: String
)

data class DiagramEdgeSpec(
    val fromId: String,
    val toId: String,
    val label: String? = null
)

data class ParsedDiagramGraph(
    val nodes: List<DiagramNodeSpec>,
    val edges: List<DiagramEdgeSpec>
)

private data class ParsedDiagramNode(
    val id: String,
    val label: String,
    var x: Float = 0f,
    var y: Float = 0f,
    var width: Float = 130f,
    var height: Float = 56f,
    var layer: Int = 0,
    var textLayout: TextLayoutResult? = null
) {
    val centerX: Float get() = x + width / 2f
    val centerY: Float get() = y + height / 2f
}

private data class ParsedDiagramEdge(
    val fromId: String,
    val toId: String,
    val label: String? = null,
    var textLayout: TextLayoutResult? = null
)

private data class DiagramLayoutResult(
    val nodes: List<ParsedDiagramNode>,
    val edges: List<ParsedDiagramEdge>,
    val graphWidth: Float,
    val graphHeight: Float
)

private data class NodeTokenResult(
    val id: String,
    val explicitLabel: String?,
    val nextIndex: Int
)

private data class EdgeOpResult(
    val label: String?,
    val nextIndex: Int
)

private val BR_TAG_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
private val PARTICIPANT_REGEX = Regex(
    """^(?:participant|actor)\s+([A-Za-z0-9_-]+)(?:\s+as\s+(.+))?$""",
    RegexOption.IGNORE_CASE
)
private val ER_CONNECTOR_REGEX = Regex("""^[\|\}o][\|\.\-o\{\}]+""")
private val DIRECTIVE_PREFIXES = listOf(
    "flowchart ", "flowchart\t", "graph ", "graph\t",
    "sequencediagram", "statediagram", "classdiagram", "erdiagram",
    "direction ", "subgraph ", "classdef ", "class ", "style ",
    "linkstyle ", "click ", "acctitle", "accdescr", "note ", "loop ",
    "alt ", "else ", "opt ", "par ", "and ", "activate ", "deactivate ",
    "autonumber", "title "
)
private val FIXED_ARROWS = listOf(
    "<-->", "<->", "-->>", "->>", "-.->", "-.-", "==>", "===",
    "-->", "->", "---", "--x", "-x", "--o", "-o",
    "<|--", "<|..", "*--", "o--", "..>", "..|>"
)

private fun cleanNodeLabel(raw: String): String {
    var text = raw.trim()
    if ((text.startsWith("\"") && text.endsWith("\"")) || (text.startsWith("'") && text.endsWith("'"))) {
        if (text.length >= 2) {
            text = text.substring(1, text.length - 1).trim()
        }
    }
    text = text.replace(BR_TAG_REGEX, "\n")
    text = text.replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
    return text.trim()
}

private fun skipSpaces(s: String, start: Int): Int {
    var i = start
    while (i < s.length && s[i].isWhitespace()) i++
    return i
}

private fun isDirectiveLine(trimmed: String): Boolean {
    val lower = trimmed.lowercase()
    if (lower == "end" || lower == "flowchart" || lower == "graph") return true
    if (lower.startsWith("%%")) return true
    return DIRECTIVE_PREFIXES.any { lower.startsWith(it) }
}

private fun findClosingShapeDelimiter(s: String, contentStart: Int, closeSeq: String): Int {
    var i = contentStart
    var quoteChar: Char? = null
    var braceDepth = 0
    var bracketDepth = 0
    var parenDepth = 0

    while (i < s.length) {
        val ch = s[i]
        if (quoteChar != null) {
            if (ch == '\\' && i + 1 < s.length) {
                i += 2
                continue
            }
            if (ch == quoteChar) {
                quoteChar = null
            }
            i++
            continue
        }

        if (ch == '"' || ch == '\'') {
            quoteChar = ch
            i++
            continue
        }

        if (braceDepth == 0 && bracketDepth == 0 && parenDepth == 0 && s.startsWith(closeSeq, i)) {
            return i
        }

        when (ch) {
            '{' -> braceDepth++
            '}' -> if (braceDepth > 0) braceDepth--
            '[' -> bracketDepth++
            ']' -> if (bracketDepth > 0) bracketDepth--
            '(' -> parenDepth++
            ')' -> if (parenDepth > 0) parenDepth--
        }
        i++
    }
    return -1
}

private fun parseNodeToken(line: String, start: Int, isSourceContext: Boolean): NodeTokenResult? {
    var i = skipSpaces(line, start)
    if (i >= line.length) return null

    // State diagram terminal node [*]
    if (line.startsWith("[*]", i)) {
        return if (isSourceContext) {
            NodeTokenResult("__state_start__", "Start", i + 3)
        } else {
            NodeTokenResult("__state_end__", "End", i + 3)
        }
    }

    // Quoted standalone node name: "My Component"
    if (line[i] == '"') {
        val endQuote = line.indexOf('"', i + 1)
        if (endQuote > i + 1) {
            val text = line.substring(i + 1, endQuote).trim()
            if (text.isNotEmpty()) {
                return NodeTokenResult(text, text, endQuote + 1)
            }
        }
        return null
    }

    // Standard identifier: letters, digits, underscore, or internal single hyphen/dot
    val idStart = i
    while (i < line.length) {
        val ch = line[i]
        val isSingleHyphenInId = ch == '-' && i + 1 < line.length &&
            (line[i + 1].isLetterOrDigit() || line[i + 1] == '_')
        val isDotInId = ch == '.' && i + 1 < line.length && line[i + 1].isLetterOrDigit()
        if (ch.isLetterOrDigit() || ch == '_' || isSingleHyphenInId || isDotInId) {
            i++
        } else {
            break
        }
    }
    if (i == idStart) return null
    val id = line.substring(idStart, i)

    // Optional shape label immediately after ID (or after optional spaces when shape opener follows)
    val shapePos = skipSpaces(line, i)
    val shapePairs = listOf(
        "([" to "])",
        "[(" to ")]",
        "((" to "))",
        "[[" to "]]",
        "{{" to "}}",
        "[/" to "/]",
        "[\\" to "\\]",
        ">" to "]",
        "[" to "]",
        "(" to ")",
        "{" to "}"
    )
    for ((openSeq, closeSeq) in shapePairs) {
        if (line.startsWith(openSeq, shapePos)) {
            val contentStart = shapePos + openSeq.length
            val closeIdx = findClosingShapeDelimiter(line, contentStart, closeSeq)
            if (closeIdx >= contentStart) {
                val label = line.substring(contentStart, closeIdx)
                return NodeTokenResult(id, label, closeIdx + closeSeq.length)
            }
        }
    }

    return NodeTokenResult(id, null, i)
}

private fun parseNodeGroup(line: String, start: Int, isSourceContext: Boolean): Pair<List<NodeTokenResult>, Int>? {
    val first = parseNodeToken(line, start, isSourceContext) ?: return null
    val tokens = mutableListOf(first)
    var pos = first.nextIndex
    while (true) {
        val next = skipSpaces(line, pos)
        if (next < line.length && line[next] == '&') {
            val another = parseNodeToken(line, next + 1, isSourceContext) ?: break
            tokens.add(another)
            pos = another.nextIndex
        } else {
            break
        }
    }
    return tokens to pos
}

private fun parsePipeEdgeLabel(line: String, start: Int): Pair<String?, Int> {
    val i = skipSpaces(line, start)
    if (i >= line.length || line[i] != '|') return null to start
    var end = i + 1
    var inQuote = false
    while (end < line.length) {
        val ch = line[end]
        if (ch == '"') inQuote = !inQuote
        else if (ch == '|' && !inQuote) {
            val lbl = cleanNodeLabel(line.substring(i + 1, end)).ifBlank { null }
            return lbl to (end + 1)
        }
        end++
    }
    return null to start
}

private fun parseInlineLabeledArrow(line: String, start: Int): EdgeOpResult? {
    val candidates = listOf(
        Triple("--", "-->", false),
        Triple("--", "->", false),
        Triple("-.", ".->", true),
        Triple("==", "==>", true)
    )
    for ((openTok, closeTok, allowEmptyMiddle) in candidates) {
        if (!line.startsWith(openTok, start)) continue
        val afterOpen = start + openTok.length
        if (!allowEmptyMiddle && afterOpen < line.length && line[afterOpen] in listOf('>', '-', 'x', 'o')) {
            continue
        }
        val closeIdx = line.indexOf(closeTok, afterOpen)
        if (closeIdx > afterOpen) {
            val middle = cleanNodeLabel(line.substring(afterOpen, closeIdx))
            if (middle.isNotEmpty() && !middle.contains("-->") && !middle.contains("->")) {
                return EdgeOpResult(middle.ifBlank { null }, closeIdx + closeTok.length)
            }
        }
    }
    return null
}

private fun parseEdgeOperator(line: String, start: Int): EdgeOpResult? {
    val i = skipSpaces(line, start)
    if (i >= line.length) return null

    parseInlineLabeledArrow(line, i)?.let { return it }

    for (arrow in FIXED_ARROWS) {
        if (line.startsWith(arrow, i)) {
            val (pipeLabel, afterPipe) = parsePipeEdgeLabel(line, i + arrow.length)
            return EdgeOpResult(pipeLabel, afterPipe)
        }
    }

    val erMatch = ER_CONNECTOR_REGEX.find(line.substring(i))
    if (erMatch != null) {
        val afterArrow = i + erMatch.value.length
        val (pipeLabel, afterPipe) = parsePipeEdgeLabel(line, afterArrow)
        return EdgeOpResult(pipeLabel, afterPipe)
    }

    return null
}

fun parseDiagramGraph(code: String): ParsedDiagramGraph {
    val nodesMap = linkedMapOf<String, DiagramNodeSpec>()
    val edges = mutableListOf<DiagramEdgeSpec>()

    fun registerNode(token: NodeTokenResult) {
        val cleanedExplicit = token.explicitLabel?.let { cleanNodeLabel(it) }?.ifBlank { null }
        val existing = nodesMap[token.id]
        if (existing == null) {
            nodesMap[token.id] = DiagramNodeSpec(token.id, cleanedExplicit ?: token.id)
        } else if (cleanedExplicit != null) {
            nodesMap[token.id] = existing.copy(label = cleanedExplicit)
        }
    }

    for (rawLine in code.lines()) {
        val trimmed = rawLine.trim().trimEnd(';').trim()
        if (trimmed.isEmpty()) continue

        val participantMatch = PARTICIPANT_REGEX.matchEntire(trimmed)
        if (participantMatch != null) {
            val id = participantMatch.groupValues[1]
            val alias = participantMatch.groupValues[2].trim().let { cleanNodeLabel(it) }.ifBlank { id }
            nodesMap[id] = DiagramNodeSpec(id, alias)
            continue
        }

        if (isDirectiveLine(trimmed)) continue

        val firstGroup = parseNodeGroup(trimmed, 0, isSourceContext = true) ?: continue
        var sourceTokens = firstGroup.first
        var cursor = firstGroup.second
        val firstArrow = parseEdgeOperator(trimmed, cursor)

        if (firstArrow == null) {
            // Standalone node declaration (e.g. A[Label])
            sourceTokens.forEach { tok ->
                if (tok.explicitLabel != null) {
                    registerNode(tok)
                }
            }
            continue
        }

        var currentArrow: EdgeOpResult? = firstArrow
        while (currentArrow != null) {
            val targetGroup = parseNodeGroup(trimmed, currentArrow.nextIndex, isSourceContext = false) ?: break
            val targetTokens = targetGroup.first
            cursor = targetGroup.second
            val nextArrow = parseEdgeOperator(trimmed, cursor)

            var edgeLabel = currentArrow.label
            if (nextArrow == null && edgeLabel == null) {
                val tailPos = skipSpaces(trimmed, cursor)
                if (tailPos < trimmed.length && trimmed[tailPos] == ':') {
                    edgeLabel = cleanNodeLabel(trimmed.substring(tailPos + 1)).ifBlank { null }
                }
            }

            sourceTokens.forEach(::registerNode)
            targetTokens.forEach(::registerNode)
            for (src in sourceTokens) {
                for (dst in targetTokens) {
                    edges.add(DiagramEdgeSpec(src.id, dst.id, edgeLabel))
                }
            }

            sourceTokens = targetTokens
            currentArrow = nextArrow
        }
    }

    return ParsedDiagramGraph(nodesMap.values.toList(), edges)
}

@Composable
fun DiagramBlockView(
    diagramCode: String,
    modifier: Modifier = Modifier,
    isComplete: Boolean = true
) {
    if (!isComplete) {
        RenderingPlaceholderCard(
            message = "Rendering diagram...",
            modifier = modifier
        )
        return
    }

    if (diagramCode.isBlank()) {
        return
    }

    val textMeasurer = rememberTextMeasurer()
    val primaryColor = MaterialTheme.colorScheme.primary
    val edgeColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)

    val labelStyle = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = CanvasLabelLight
    )

    val parsedData = remember(diagramCode, textMeasurer) {
        runCatching {
            layoutDiagram(diagramCode, textMeasurer, labelStyle)
        }.getOrElse {
            DiagramLayoutResult(emptyList(), emptyList(), 0f, 0f)
        }
    }

    val nodes = parsedData.nodes
    val edges = parsedData.edges
    val graphWidth = parsedData.graphWidth
    val graphHeight = parsedData.graphHeight

    if (nodes.isEmpty()) {
        DiagramFallbackCard(
            diagramCode = diagramCode,
            primaryColor = primaryColor,
            modifier = modifier
        )
        return
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, primaryColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AccountTree,
                        contentDescription = "Architecture Diagram",
                        tint = primaryColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "CONCEPT ARCHITECTURE",
                        style = MaterialTheme.typography.labelSmall,
                        color = primaryColor,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Canvas Area with interactive controls and gesture isolation
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clipToBounds()
                    .background(CanvasSurfaceDark)
            ) {
                val density = LocalDensity.current
                val canvasWidth = with(density) { maxWidth.toPx() }
                val canvasHeight = with(density) { maxHeight.toPx() }

                val autoScale = remember(parsedData, canvasWidth, canvasHeight) {
                    if (graphWidth > 0f && graphHeight > 0f && canvasWidth > 0f && canvasHeight > 0f) {
                        minOf(canvasWidth / graphWidth, canvasHeight / graphHeight, 1.0f).coerceIn(0.4f, 1.0f)
                    } else {
                        1.0f
                    }
                }

                val defaultPanOffset = remember(parsedData, canvasWidth, autoScale) {
                    val panX = ((canvasWidth - graphWidth * autoScale) / 2f).coerceAtLeast(0f)
                    Offset(panX, 16f)
                }

                var zoomScale by remember(diagramCode, autoScale) { mutableFloatStateOf(autoScale) }
                var panOffset by remember(diagramCode, defaultPanOffset) { mutableStateOf(defaultPanOffset) }
                val nodeMap = remember(nodes) { nodes.associateBy { it.id } }
                val arrowPath = remember { Path() }

                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .pointerInput(diagramCode) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var isPinchingOrPanning = false
                                do {
                                    val event = awaitPointerEvent()
                                    val canceled = event.changes.any { it.isConsumed }
                                    if (!canceled) {
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        val isMultiTouch = event.changes.size > 1

                                        if (isMultiTouch || zoomChange != 1f) {
                                            isPinchingOrPanning = true
                                        } else if (!isPinchingOrPanning && event.changes.size == 1) {
                                            if (abs(panChange.x) > abs(panChange.y) * 1.5f && abs(panChange.x) > 6f) {
                                                isPinchingOrPanning = true
                                            }
                                        }

                                        if (isPinchingOrPanning) {
                                            zoomScale = (zoomScale * zoomChange).coerceIn(0.35f, 3.5f)
                                            panOffset += panChange
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                ) {
                    Canvas(
                        modifier = Modifier
                            .matchParentSize()
                            .clipToBounds()
                            .semantics {
                                contentDescription = "Concept diagram showing ${nodes.size} components: " +
                                    nodes.joinToString(", ") { it.label }
                            }
                    ) {
                        if (nodes.isEmpty()) return@Canvas

                        withTransform({
                            translate(panOffset.x, panOffset.y)
                            scale(zoomScale, zoomScale, pivot = Offset.Zero)
                        }) {
                            // Draw lightweight coordinate dot grid in world space (bounded to avoid runaway loops)
                            val dotSpacing = 48f
                            val maxGridW = minOf(graphWidth, 2400f)
                            val maxGridH = minOf(graphHeight, 2400f)
                            var gx = 0f
                            while (gx <= maxGridW) {
                                var gy = 0f
                                while (gy <= maxGridH) {
                                    drawCircle(gridColor, radius = 1.2f, center = Offset(gx, gy))
                                    gy += dotSpacing
                                }
                                gx += dotSpacing
                            }

                            // Draw Edges with Arrows
                            for (edge in edges) {
                                val fromNode = nodeMap[edge.fromId] ?: continue
                                val toNode = nodeMap[edge.toId] ?: continue
                                if (fromNode.id == toNode.id) continue

                                val fromCenter = Offset(fromNode.centerX, fromNode.centerY)
                                val toCenter = Offset(toNode.centerX, toNode.centerY)

                                val angle = atan2(toCenter.y - fromCenter.y, toCenter.x - fromCenter.x)
                                val absCos = abs(cos(angle))
                                val absSin = abs(sin(angle))
                                val halfW = toNode.width / 2f + 4f
                                val halfH = toNode.height / 2f + 4f
                                val distToBorder = minOf(
                                    if (absCos > 1e-4f) halfW / absCos else Float.MAX_VALUE,
                                    if (absSin > 1e-4f) halfH / absSin else Float.MAX_VALUE
                                )
                                val arrowTarget = Offset(
                                    toCenter.x - cos(angle) * distToBorder,
                                    toCenter.y - sin(angle) * distToBorder
                                )

                                drawLine(
                                    color = edgeColor,
                                    start = fromCenter,
                                    end = arrowTarget,
                                    strokeWidth = 2.5f
                                )

                                val arrowLen = 10f
                                val arrowAngle = Math.PI / 6.0
                                val p1 = Offset(
                                    (arrowTarget.x - arrowLen * cos(angle - arrowAngle)).toFloat(),
                                    (arrowTarget.y - arrowLen * sin(angle - arrowAngle)).toFloat()
                                )
                                val p2 = Offset(
                                    (arrowTarget.x - arrowLen * cos(angle + arrowAngle)).toFloat(),
                                    (arrowTarget.y - arrowLen * sin(angle + arrowAngle)).toFloat()
                                )

                                arrowPath.reset()
                                arrowPath.moveTo(arrowTarget.x, arrowTarget.y)
                                arrowPath.lineTo(p1.x, p1.y)
                                arrowPath.lineTo(p2.x, p2.y)
                                arrowPath.close()
                                drawPath(arrowPath, color = edgeColor)

                                edge.textLayout?.let { labelResult ->
                                    val midX = (fromCenter.x + arrowTarget.x) / 2f
                                    val midY = (fromCenter.y + arrowTarget.y) / 2f
                                    drawRoundRect(
                                        color = CanvasEdgeLabelBgDark,
                                        topLeft = Offset(midX - labelResult.size.width / 2f - 4f, midY - labelResult.size.height / 2f - 2f),
                                        size = Size(labelResult.size.width + 8f, labelResult.size.height + 4f),
                                        cornerRadius = CornerRadius(4f, 4f)
                                    )
                                    drawText(
                                        textLayoutResult = labelResult,
                                        topLeft = Offset(midX - labelResult.size.width / 2f, midY - labelResult.size.height / 2f)
                                    )
                                }
                            }

                            // Draw Nodes
                            for (node in nodes) {
                                val topLeft = Offset(node.x, node.y)
                                val nodeSize = Size(node.width, node.height)

                                drawRoundRect(
                                    color = CanvasNodeDark,
                                    topLeft = topLeft,
                                    size = nodeSize,
                                    cornerRadius = CornerRadius(10f, 10f)
                                )

                                drawRoundRect(
                                    color = primaryColor.copy(alpha = 0.85f),
                                    topLeft = topLeft,
                                    size = nodeSize,
                                    cornerRadius = CornerRadius(10f, 10f),
                                    style = Stroke(width = 2f)
                                )

                                // Draw measured & stored TextLayoutResult centered inside box
                                node.textLayout?.let { layout ->
                                    val textX = node.centerX - layout.size.width / 2f
                                    val textY = node.centerY - layout.size.height / 2f
                                    drawText(
                                        textLayoutResult = layout,
                                        topLeft = Offset(textX, textY)
                                    )
                                }
                            }
                        }
                    }

                    // Top-right pill buttons for +, -, and Reset
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = CanvasControlsBgDark,
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { zoomScale = (zoomScale / 1.25f).coerceAtLeast(0.35f) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Zoom Out", tint = Color.White, modifier = Modifier.size(16.dp))
                            }

                            TextButton(
                                onClick = {
                                    zoomScale = autoScale
                                    panOffset = defaultPanOffset
                                },
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("Reset", style = MaterialTheme.typography.labelSmall, color = primaryColor, fontWeight = FontWeight.Bold)
                            }

                            IconButton(
                                onClick = { zoomScale = (zoomScale * 1.25f).coerceAtMost(3.5f) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Zoom In", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagramFallbackCard(
    diagramCode: String,
    primaryColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, primaryColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.AccountTree,
                    contentDescription = "Diagram",
                    tint = primaryColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "CONCEPT DIAGRAM",
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryColor,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(CanvasSurfaceDark)
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = diagramCode.trim(),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = CanvasCodeLight
                )
            }
        }
    }
}

private fun layoutDiagram(
    code: String,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle
): DiagramLayoutResult = runCatching {
    val parsed = parseDiagramGraph(code)
    if (parsed.nodes.isEmpty()) return@runCatching DiagramLayoutResult(emptyList(), emptyList(), 0f, 0f)

    val nodes = parsed.nodes.map { ParsedDiagramNode(it.id, it.label) }
    val edges = parsed.edges.map { ParsedDiagramEdge(it.fromId, it.toId, it.label) }

    // 1. Clean labels and measure every node's label text with Constraints(maxWidth = 340)
    for (node in nodes) {
        val cleanLabel = cleanNodeLabel(node.label)
        val textLayout = textMeasurer.measure(
            text = AnnotatedString(cleanLabel),
            style = labelStyle,
            constraints = Constraints(maxWidth = 340)
        )
        node.textLayout = textLayout
        node.width = (textLayout.size.width + 44f).coerceAtLeast(130f)
        node.height = (textLayout.size.height + 36f).coerceAtLeast(56f)
    }

    // Pre-measure all edge labels ahead of time to eliminate Skia JNI allocations in Canvas onDraw
    val edgeLabelStyle = TextStyle(fontSize = 11.sp, color = CanvasEdgeLabelColor, fontWeight = FontWeight.SemiBold)
    for (edge in edges) {
        if (!edge.label.isNullOrBlank()) {
            val cleanEdgeLabel = cleanNodeLabel(edge.label)
            edge.textLayout = textMeasurer.measure(
                text = AnnotatedString(cleanEdgeLabel),
                style = edgeLabelStyle,
                constraints = Constraints(maxWidth = 220)
            )
        }
    }

    // 2. Compute node layers (BFS across all components, including cyclic components)
    val inDegree = mutableMapOf<String, Int>()
    nodes.forEach { inDegree[it.id] = 0 }
    edges.forEach { edge ->
        if (edge.fromId != edge.toId) {
            inDegree[edge.toId] = (inDegree[edge.toId] ?: 0) + 1
        }
    }

    val nodeLayers = mutableMapOf<String, Int>()
    val queue = ArrayDeque<Pair<String, Int>>()

    fun runBfsFromQueue() {
        while (queue.isNotEmpty()) {
            val (currId, layer) = queue.removeFirst()
            if (nodeLayers.containsKey(currId)) continue
            nodeLayers[currId] = layer

            for (edge in edges) {
                if (edge.fromId == currId && !nodeLayers.containsKey(edge.toId)) {
                    queue.add(Pair(edge.toId, layer + 1))
                }
            }
        }
    }

    inDegree.forEach { (id, deg) ->
        if (deg == 0) queue.add(Pair(id, 0))
    }
    runBfsFromQueue()

    // Ensure disconnected cyclic components also receive topological layering
    for (node in nodes) {
        if (!nodeLayers.containsKey(node.id)) {
            queue.add(Pair(node.id, 0))
            runBfsFromQueue()
        }
    }

    nodes.forEach { node ->
        node.layer = nodeLayers[node.id] ?: 0
    }

    // 3. Strict hierarchical layout with sibling spacing
    val levelsMap = nodes.groupBy { it.layer }.toSortedMap()

    levelsMap.forEach { (layer: Int, levelNodes: List<ParsedDiagramNode>) ->
        val maxBoxHeightInLevel = levelNodes.maxOfOrNull { it.height } ?: 56f
        val levelY = layer * (maxBoxHeightInLevel + 90f)

        var prevCenterX = 0f
        var prevBoxWidth = 0f
        val centerXs = mutableListOf<Float>()

        levelNodes.forEachIndexed { idx, node ->
            val currCenterX = if (idx == 0) {
                0f
            } else {
                prevCenterX + (prevBoxWidth / 2f) + (node.width / 2f) + 64f
            }
            centerXs.add(currCenterX)
            prevCenterX = currCenterX
            prevBoxWidth = node.width
        }

        val firstNode = levelNodes.firstOrNull()
        val lastNode = levelNodes.lastOrNull()
        val levelLeft = (centerXs.firstOrNull() ?: 0f) - (firstNode?.width ?: 0f) / 2f
        val levelRight = (centerXs.lastOrNull() ?: 0f) + (lastNode?.width ?: 0f) / 2f
        val levelWidth = (levelRight - levelLeft).coerceAtLeast(1f)
        val shiftX = -levelLeft - (levelWidth / 2f)

        levelNodes.forEachIndexed { idx, node ->
            val cx = centerXs[idx] + shiftX
            node.x = cx - node.width / 2f
            node.y = levelY
        }
    }

    // 4. Normalize coordinates so all nodes sit strictly in positive space (x >= 48f, y >= 48f)
    val minX = nodes.minOf { it.x }
    val minY = nodes.minOf { it.y }
    val shiftNormX = -minX + 48f
    val shiftNormY = -minY + 48f
    nodes.forEach { node ->
        node.x += shiftNormX
        node.y += shiftNormY
    }

    val maxX = nodes.maxOf { it.x + it.width }
    val maxY = nodes.maxOf { it.y + it.height }
    val graphWidth = maxX + 48f
    val graphHeight = maxY + 48f

    DiagramLayoutResult(nodes, edges, graphWidth, graphHeight)
}.getOrElse { DiagramLayoutResult(emptyList(), emptyList(), 0f, 0f) }
