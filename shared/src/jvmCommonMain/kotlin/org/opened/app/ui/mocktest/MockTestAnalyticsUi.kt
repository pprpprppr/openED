package org.opened.app.ui.mocktest

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.opened.app.core.analytics.MockTestAnalyticsEngine
import org.opened.app.core.analytics.QuestionTimingSummary
import org.opened.app.core.analytics.ScoreTrendPoint
import org.opened.app.core.analytics.TopicAccuracyTrend
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionTimingAndGuessCard(
    summary: QuestionTimingSummary,
    modifier: Modifier = Modifier,
    onFilterGuesses: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "PACING & GUESS DETECTION",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.8.sp
                )
            }

            if (summary.trackedQuestionsCount == 0) {
                Text(
                    text = "Per-question timing starts accumulating cleanly on live timed attempts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnalyticsMiniStat(
                        label = "Avg / Question",
                        value = "${summary.avgSecondsPerQuestion}s",
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsMiniStat(
                        label = "Avg Correct",
                        value = if (summary.avgSecondsCorrect > 0) "${summary.avgSecondsCorrect}s" else "--",
                        color = Color(0xFF16A34A),
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsMiniStat(
                        label = "Avg Wrong",
                        value = if (summary.avgSecondsIncorrect > 0) "${summary.avgSecondsIncorrect}s" else "--",
                        color = if (summary.avgSecondsIncorrect in 1..MockTestAnalyticsEngine.FAST_GUESS_THRESHOLD_SECONDS) {
                            Color(0xFFD97706)
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                val extremes = buildList {
                    summary.fastestCorrectIndex?.let { add("Fastest Right: Q${it + 1} (${summary.fastestCorrectSeconds}s)") }
                    summary.slowestQuestionIndex?.let { add("Slowest: Q${it + 1} (${summary.slowestSeconds}s)") }
                }
                if (extremes.isNotEmpty()) {
                    Text(
                        text = extremes.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (summary.fastGuessCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bolt,
                                        contentDescription = null,
                                        tint = Color(0xFFD97706),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${summary.fastGuessCount} Fast Guess${if (summary.fastGuessCount > 1) "es" else ""} Detected (wrong in <=${MockTestAnalyticsEngine.FAST_GUESS_THRESHOLD_SECONDS}s)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFD97706)
                                    )
                                }
                                if (onFilterGuesses != null) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFD97706),
                                        modifier = Modifier.clickable { onFilterGuesses() }
                                    ) {
                                        Text(
                                            text = "Review Guesses",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                summary.guessInsights.take(8).forEach { insight ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Text(
                                            text = "Q${insight.questionIndex + 1} • ${insight.timeSpentSeconds}s (${insight.topic})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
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

@Composable
fun ScoreTrendChartCard(
    points: List<ScoreTrendPoint>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return

    val latest = points.last()
    val delta = if (points.size >= 2) latest.scorePercentage - points.first().scorePercentage else 0
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val sdf = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "SCORE TREND (${points.size} ATTEMPT${if (points.size > 1) "S" else ""})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                        letterSpacing = 0.8.sp
                    )
                }

                if (points.size >= 2) {
                    val deltaColor = if (delta >= 0) Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = deltaColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = if (delta >= 0) "+$delta% overall" else "$delta% overall",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = deltaColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (points.size == 1) {
                LinearProgressIndicator(
                    progress = { (latest.scorePercentage / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = primaryColor
                )
                Text(
                    text = "Latest score: ${latest.scorePercentage}% (${sdf.format(Date(latest.completedAt))}). Complete another mock exam to chart progression.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val visiblePoints = remember(points) { points.takeLast(12) }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp)
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    val padLeft = 10f
                    val padRight = 10f
                    val padTop = 10f
                    val padBottom = 10f
                    val chartW = (size.width - padLeft - padRight).coerceAtLeast(10f)
                    val chartH = (size.height - padTop - padBottom).coerceAtLeast(10f)

                    // Horizontal 25%, 50%, 75%, 100% grid lines
                    listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { pctFrac ->
                        val y = padTop + chartH * (1f - pctFrac)
                        drawLine(
                            color = gridColor,
                            start = Offset(padLeft, y),
                            end = Offset(padLeft + chartW, y),
                            strokeWidth = 1.2f
                        )
                    }

                    val stepX = if (visiblePoints.size > 1) chartW / (visiblePoints.size - 1) else 0f
                    val coords = visiblePoints.mapIndexed { idx, pt ->
                        val x = padLeft + idx * stepX
                        val normY = (pt.scorePercentage / 100f).coerceIn(0f, 1f)
                        val y = padTop + chartH * (1f - normY)
                        Offset(x, y) to pt
                    }

                    val strokePath = Path()
                    val fillPath = Path()
                    coords.forEachIndexed { idx, (pos, _) ->
                        if (idx == 0) {
                            strokePath.moveTo(pos.x, pos.y)
                            fillPath.moveTo(pos.x, padTop + chartH)
                            fillPath.lineTo(pos.x, pos.y)
                        } else {
                            strokePath.lineTo(pos.x, pos.y)
                            fillPath.lineTo(pos.x, pos.y)
                        }
                    }
                    fillPath.lineTo(coords.last().first.x, padTop + chartH)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(primaryColor.copy(alpha = 0.28f), primaryColor.copy(alpha = 0.02f))
                        )
                    )
                    drawPath(
                        path = strokePath,
                        color = primaryColor,
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    coords.forEach { (pos, pt) ->
                        val dotColor = when {
                            pt.scorePercentage >= 70 -> Color(0xFF16A34A)
                            pt.scorePercentage >= 50 -> Color(0xFFD97706)
                            else -> Color(0xFFDC2626)
                        }
                        drawCircle(color = Color.White, radius = 8f, center = pos)
                        drawCircle(color = dotColor, radius = 5.5f, center = pos)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val displayed = points.takeLast(4)
                    displayed.forEach { pt ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${pt.scorePercentage}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = sdf.format(Date(pt.completedAt)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TopicAccuracyOverTimeCard(
    trends: List<TopicAccuracyTrend>,
    modifier: Modifier = Modifier
) {
    if (trends.isEmpty()) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Insights,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "TOPIC ACCURACY OVER TIME",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.8.sp
                )
            }

            trends.take(8).forEach { trend ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = trend.topic,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (trend.points.size >= 2) {
                                val d = trend.deltaPercent
                                val dColor = if (d >= 0) Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                                Text(
                                    text = if (d >= 0) "+$d%" else "$d%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = dColor
                                )
                            }
                            if (trend.totalGuesses > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bolt,
                                        contentDescription = "Fast guesses",
                                        tint = Color(0xFFD97706),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "${trend.totalGuesses}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFD97706),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Text(
                                text = "${trend.latestAccuracyPercent}% (${trend.totalQuestionsAttempted} Qs)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Mini sparkline bars showing chronological attempts for this topic
                    if (trend.points.size >= 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            trend.points.takeLast(8).forEach { pt ->
                                val barFraction = (pt.accuracyPercent / 100f).coerceIn(0.12f, 1f)
                                val barColor = when {
                                    pt.accuracyPercent >= 70 -> Color(0xFF16A34A)
                                    pt.accuracyPercent >= 50 -> Color(0xFFD97706)
                                    else -> Color(0xFFDC2626)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height((16f * barFraction).dp)
                                        .background(barColor.copy(alpha = 0.78f), RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    } else {
                        LinearProgressIndicator(
                            progress = { (trend.latestAccuracyPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp),
                            color = if (trend.latestAccuracyPercent >= 70) Color(0xFF16A34A) else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExamHubAnalyticsSection(
    scoreTrend: List<ScoreTrendPoint>,
    topicTrends: List<TopicAccuracyTrend>,
    totalFastGuesses: Int,
    avgSecondsPerQuestion: Int,
    modifier: Modifier = Modifier
) {
    if (scoreTrend.isEmpty() && topicTrends.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Insights,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Exam Analytics & Score Trend",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        val pacePart = if (avgSecondsPerQuestion > 0) "${avgSecondsPerQuestion}s/Q pace" else "Score history"
                        val guessPart = if (totalFastGuesses > 0) " • $totalFastGuesses fast guesses" else ""
                        Text(
                            text = "${scoreTrend.size} completed attempt(s) • $pacePart$guessPart",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    ScoreTrendChartCard(points = scoreTrend)
                    TopicAccuracyOverTimeCard(trends = topicTrends)
                }
            }
        }
    }
}

@Composable
private fun AnalyticsMiniStat(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
