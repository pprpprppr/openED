package org.opened.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.CanvasAxisDark
import org.opened.app.ui.theme.CanvasGridDark
import org.opened.app.ui.theme.CanvasNodeDark
import org.opened.app.ui.theme.CanvasSurfaceDark
import org.opened.app.ui.theme.ChartSeriesAmber
import org.opened.app.ui.theme.ChartSeriesEmerald
import org.opened.app.ui.theme.ChartSeriesIndigo
import org.opened.app.ui.theme.ChartSeriesPink
import org.opened.app.ui.theme.ChartSeriesRose
import org.opened.app.ui.theme.ChartSeriesSky
import org.opened.app.ui.theme.ChartSeriesViolet
import org.opened.app.ui.theme.CodeSuccessColor
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val VECTOR_REGEX = Regex("""(?:vector:\s*)?\[\s*([-\d.]+)\s*,\s*([-\d.]+)\s*\](?:.*?(?:label:\s*|,\s*)([^,]+))?""", RegexOption.IGNORE_CASE)
private val BAR_REGEX = Regex("""(?:bar:\s*)?([^,:]+)[,:]\s*(?:value:\s*)?([-\d.]+)\s*(?:unit:\s*([a-zA-Z%]+)|([a-zA-Z%]+))?""", RegexOption.IGNORE_CASE)

private sealed class ParsedChartData {
    data class VectorPlot(val vectors: List<PlottedVector>) : ParsedChartData()
    data class BarChart(val bars: List<PlottedBar>) : ParsedChartData()
}

private data class PlottedVector(
    val x: Float,
    val y: Float,
    val label: String,
    val color: Color
)

private data class MeasuredPlottedVector(
    val vector: PlottedVector,
    val textLayout: TextLayoutResult
)

private data class PlottedBar(
    val label: String,
    val value: Float,
    val unit: String
)

@Composable
fun ChartBlockView(
    chartCode: String,
    modifier: Modifier = Modifier,
    isComplete: Boolean = true
) {
    if (!isComplete) {
        RenderingPlaceholderCard(
            message = "Rendering chart...",
            modifier = modifier
        )
        return
    }
    if (chartCode.isBlank()) return

    val textMeasurer = rememberTextMeasurer()
    val colors = AppTheme.colors
    val primaryColor = colors.primary

    val chartData = remember(chartCode) {
        runCatching {
            parseChartCode(chartCode)
        }.getOrElse {
            ParsedChartData.BarChart(emptyList())
        }
    }

    val measuredVectors = remember(chartData, textMeasurer) {
        if (chartData is ParsedChartData.VectorPlot) {
            chartData.vectors.map { vec ->
                val labelText = "${vec.label} (${vec.x.toInt().takeIf { it.toFloat() == vec.x } ?: vec.x}, ${vec.y.toInt().takeIf { it.toFloat() == vec.y } ?: vec.y})"
                val layout = textMeasurer.measure(
                    text = labelText,
                    style = TextStyle(fontSize = 11.sp, color = vec.color, fontWeight = FontWeight.Bold)
                )
                MeasuredPlottedVector(vec, layout)
            }
        } else emptyList()
    }

    val axisXLayout = remember(textMeasurer) {
        textMeasurer.measure(
            text = "X",
            style = TextStyle(fontSize = 11.sp, color = CanvasAxisDark, fontWeight = FontWeight.Bold)
        )
    }

    val axisYLayout = remember(textMeasurer) {
        textMeasurer.measure(
            text = "Y",
            style = TextStyle(fontSize = 11.sp, color = CanvasAxisDark, fontWeight = FontWeight.Bold)
        )
    }

    val reusableVectorPath = remember { Path() }

    AppCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = if (colors.isBorderless) null else primaryColor.copy(alpha = 0.3f)
    ) {
        Column(modifier = Modifier.padding(2.dp)) {
            when (chartData) {
                is ParsedChartData.VectorPlot -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ShowChart,
                            contentDescription = "Vector Plot",
                            tint = primaryColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "2D VECTOR / COORDINATE PLOT",
                            style = MaterialTheme.typography.labelSmall,
                            color = primaryColor,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(CanvasSurfaceDark)
                    ) {
                        Canvas(
                            modifier = Modifier
                                .matchParentSize()
                                .semantics {
                                    contentDescription = "2D Vector Plot showing ${chartData.vectors.size} vectors: " +
                                        chartData.vectors.joinToString(", ") { "${it.label} at (${it.x}, ${it.y})" }
                                }
                        ) {
                            if (chartData.vectors.isEmpty()) return@Canvas
                            val w = size.width
                            val h = size.height
                            val centerX = w / 2f
                            val centerY = h / 2f

                            // Find bounds
                            val maxVal = max(
                                3f,
                                chartData.vectors.maxOfOrNull { max(kotlin.math.abs(it.x), kotlin.math.abs(it.y)) } ?: 3f
                            )
                            val scale = (minOf(w, h) * 0.4f) / maxVal.coerceAtLeast(1f)

                            // Draw Grid Lines (bounded to avoid runaway allocations)
                            val gridColor = CanvasGridDark
                            val safeMaxVal = minOf(maxVal.toInt(), 30)
                            for (i in -safeMaxVal..safeMaxVal) {
                                if (i == 0) continue
                                val gx = centerX + i * scale
                                val gy = centerY - i * scale
                                drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                                drawLine(gridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                            }

                            // Draw X & Y Axes
                            val axisColor = CanvasAxisDark
                            drawLine(axisColor, Offset(16f, centerY), Offset(w - 16f, centerY), strokeWidth = 2f)
                            drawLine(axisColor, Offset(centerX, h - 16f), Offset(centerX, 16f), strokeWidth = 2f)

                            // Axis Labels (Zero allocation using pre-measured layouts)
                            drawText(
                                textLayoutResult = axisXLayout,
                                topLeft = Offset(w - 24f, centerY + 4f)
                            )
                            drawText(
                                textLayoutResult = axisYLayout,
                                topLeft = Offset(centerX + 6f, 8f)
                            )

                            // Draw Vectors
                            for (mv in measuredVectors) {
                                val vec = mv.vector
                                val targetX = centerX + vec.x * scale
                                val targetY = centerY - vec.y * scale

                                // Arrow stem
                                drawLine(
                                    color = vec.color,
                                    start = Offset(centerX, centerY),
                                    end = Offset(targetX, targetY),
                                    strokeWidth = 3f
                                )

                                // Arrowhead
                                val angle = atan2(targetY - centerY, targetX - centerX)
                                val arrowLen = 12f
                                val arrowAngle = Math.PI / 6.0
                                val p1 = Offset(
                                    (targetX - arrowLen * cos(angle - arrowAngle)).toFloat(),
                                    (targetY - arrowLen * sin(angle - arrowAngle)).toFloat()
                                )
                                val p2 = Offset(
                                    (targetX - arrowLen * cos(angle + arrowAngle)).toFloat(),
                                    (targetY - arrowLen * sin(angle + arrowAngle)).toFloat()
                                )

                                reusableVectorPath.reset()
                                reusableVectorPath.moveTo(targetX, targetY)
                                reusableVectorPath.lineTo(p1.x, p1.y)
                                reusableVectorPath.lineTo(p2.x, p2.y)
                                reusableVectorPath.close()
                                drawPath(reusableVectorPath, color = vec.color)
                                drawCircle(vec.color, radius = 3.5f, center = Offset(targetX, targetY))

                                // Vector Label (Zero allocation using pre-measured layout)
                                val textOffset = Offset(
                                    targetX + (if (vec.x >= 0) 8f else -80f),
                                    targetY + (if (vec.y >= 0) -22f else 6f)
                                )
                                drawText(
                                    textLayoutResult = mv.textLayout,
                                    topLeft = textOffset
                                )
                            }
                        }
                    }
                }

                is ParsedChartData.BarChart -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = "Benchmark Chart",
                            tint = primaryColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "PERFORMANCE / COMPARISON BENCHMARK",
                            style = MaterialTheme.typography.labelSmall,
                            color = primaryColor,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    val maxVal = max(1f, chartData.bars.maxOfOrNull { it.value } ?: 1f)

                    if (chartData.bars.isEmpty()) {
                        Text(
                            text = "No data points to display",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            chartData.bars.forEachIndexed { index, bar ->
                                val barRatio = (bar.value / maxVal.coerceAtLeast(1f)).coerceIn(0.04f, 1f)
                            val barColor = when (index % 4) {
                                0 -> ChartSeriesIndigo
                                1 -> ChartSeriesEmerald
                                2 -> ChartSeriesAmber
                                else -> ChartSeriesRose
                            }

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = bar.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "${bar.value} ${bar.unit}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = barColor
                                    )
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(14.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(colors.surfaceHover)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(barRatio)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(barColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
}

private fun parseChartCode(code: String): ParsedChartData {
    val lines = code.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val colors = listOf(
        ChartSeriesSky,
        CodeSuccessColor,
        ChartSeriesPink,
        ChartSeriesAmber,
        ChartSeriesViolet
    )

    // Check if vector plot
    val hasVector = lines.any { it.contains("vector", ignoreCase = true) || it.contains("basis", ignoreCase = true) }
    if (hasVector) {
        val vectors = mutableListOf<PlottedVector>()

        for ((idx, line) in lines.withIndex()) {
            val match = VECTOR_REGEX.find(line)
            if (match != null) {
                val x = match.groupValues[1].toFloatOrNull() ?: 0f
                val y = match.groupValues[2].toFloatOrNull() ?: 0f
                val label = match.groupValues[3].trim().ifBlank { "v${idx + 1}" }
                vectors.add(PlottedVector(x, y, label, colors[idx % colors.size]))
            }
        }
        if (vectors.isNotEmpty()) {
            return ParsedChartData.VectorPlot(vectors)
        }
    }

    // Default to comparison bar chart
    val bars = mutableListOf<PlottedBar>()

    for (line in lines) {
        if (line.startsWith("type:", ignoreCase = true)) continue
        val match = BAR_REGEX.find(line)
        if (match != null) {
            val label = match.groupValues[1].trim()
            val value = match.groupValues[2].toFloatOrNull() ?: 0f
            val unit = (match.groupValues[3].ifBlank { match.groupValues[4] }).trim()
            bars.add(PlottedBar(label, value, unit))
        }
    }

    if (bars.isEmpty()) {
        // Fallback demo bar chart if formatting was unusual
        bars.add(PlottedBar("Baseline", 100f, "pts"))
        bars.add(PlottedBar("Optimized", 18f, "pts"))
    }

    return ParsedChartData.BarChart(bars)
}
