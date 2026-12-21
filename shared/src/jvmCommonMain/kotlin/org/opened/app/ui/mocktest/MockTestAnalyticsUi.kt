package org.opened.app.ui.mocktest

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Timer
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
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.theme.AppTheme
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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    AppCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(spacing.lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "PACING & GUESS DETECTION",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    letterSpacing = 0.8.sp
                )
            }

            if (summary.trackedQuestionsCount == 0) {
                Text(
                    text = "Per-question timing starts accumulating cleanly on live timed attempts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnalyticsMiniStat(
                        label = "Avg / Question",
                        value = "${summary.avgSecondsPerQuestion}s",
                        color = colors.primary,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsMiniStat(
                        label = "Avg Correct",
                        value = if (summary.avgSecondsCorrect > 0) "${summary.avgSecondsCorrect}s" else "--",
                        color = colors.success,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsMiniStat(
                        label = "Avg Wrong",
                        value = if (summary.avgSecondsIncorrect > 0) "${summary.avgSecondsIncorrect}s" else "--",
                        color = if (summary.avgSecondsIncorrect in 1..MockTestAnalyticsEngine.FAST_GUESS_THRESHOLD_SECONDS) {
                            colors.warning
                        } else {
                            colors.danger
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
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.textMuted
                    )
                }

                if (summary.fastGuessCount > 0) {
                    AppCard(
                        containerColor = colors.warningSoft,
                        borderColor = if (colors.isBorderless) null else colors.warning.copy(alpha = 0.4f),
                        contentPadding = PaddingValues(spacing.md),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                        tint = colors.warning,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${summary.fastGuessCount} Fast Guess${if (summary.fastGuessCount > 1) "es" else ""} Detected (wrong in <=${MockTestAnalyticsEngine.FAST_GUESS_THRESHOLD_SECONDS}s)",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = colors.warning
                                    )
                                }
                                if (onFilterGuesses != null) {
                                    AppButton(
                                        text = "Review Guesses",
                                        onClick = onFilterGuesses,
                                        compactHeight = true
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                summary.guessInsights.take(8).forEach { insight ->
                                    Surface(
                                        shape = MaterialTheme.shapes.extraSmall,
                                        color = colors.surface
                                    ) {
                                        Text(
                                            text = "Q${insight.questionIndex + 1} • ${insight.timeSpentSeconds}s (${insight.topic})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = colors.textPrimary,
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

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val latest = points.last()
    val delta = if (points.size >= 2) latest.scorePercentage - points.first().scorePercentage else 0
    val primaryColor = colors.primary
    val successColor = colors.success
    val warningColor = colors.warning
    val dangerColor = colors.danger
    val surfaceColor = colors.surface
    val gridColor = colors.border.copy(alpha = 0.65f)
    val sdf = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }

    AppCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(spacing.lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                        letterSpacing = 0.8.sp
                    )
                }

                if (points.size >= 2) {
                    val deltaColor = if (delta >= 0) successColor else dangerColor
                    val deltaBg = if (delta >= 0) colors.successSoft else colors.dangerSoft
                    AppBadge(
                        text = if (delta >= 0) "+$delta% overall" else "$delta% overall",
                        color = deltaColor,
                        containerColor = deltaBg
                    )
                }
            }

            if (points.size == 1) {
                LinearProgressIndicator(
                    progress = { (latest.scorePercentage / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = primaryColor,
                    trackColor = colors.surfaceHover
                )
                Text(
                    text = "Latest score: ${latest.scorePercentage}% (${sdf.format(Date(latest.completedAt))}). Complete another mock exam to chart progression.",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.textMuted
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
                            colors = listOf(primaryColor.copy(alpha = 0.26f), primaryColor.copy(alpha = 0.02f))
                        )
                    )
                    drawPath(
                        path = strokePath,
                        color = primaryColor,
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    coords.forEach { (pos, pt) ->
                        val dotColor = when {
                            pt.scorePercentage >= 70 -> successColor
                            pt.scorePercentage >= 50 -> warningColor
                            else -> dangerColor
                        }
                        drawCircle(color = surfaceColor, radius = 8f, center = pos)
                        drawCircle(color = dotColor, radius = 5.5f, center = pos)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val displayed = remember(points) { points.takeLast(4) }
                    displayed.forEach { pt ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${pt.scorePercentage}%",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = sdf.format(Date(pt.completedAt)),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    AppCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(spacing.lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Insights,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "TOPIC ACCURACY OVER TIME",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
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
                            color = colors.textPrimary,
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
                                val dColor = if (d >= 0) colors.success else colors.danger
                                Text(
                                    text = if (d >= 0) "+$d%" else "$d%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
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
                                        tint = colors.warning,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "${trend.totalGuesses}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = colors.warning,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Text(
                                text = "${trend.latestAccuracyPercent}% (${trend.totalQuestionsAttempted} Qs)",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                    }

                    if (trend.points.size >= 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            trend.points.takeLast(8).forEach { pt ->
                                val barFraction = (pt.accuracyPercent / 100f).coerceIn(0.12f, 1f)
                                val barColor = when {
                                    pt.accuracyPercent >= 70 -> colors.success
                                    pt.accuracyPercent >= 50 -> colors.warning
                                    else -> colors.danger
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
                            color = if (trend.latestAccuracyPercent >= 70) colors.success else colors.primary,
                            trackColor = colors.surfaceHover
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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var expanded by remember { mutableStateOf(false) }

    AppCard(
        modifier = modifier.fillMaxWidth(),
        subtle = true,
        contentPadding = PaddingValues(spacing.md)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Exam Analytics & Score Trend",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        val pacePart = if (avgSecondsPerQuestion > 0) "${avgSecondsPerQuestion}s/Q pace" else "Score history"
                        val guessPart = if (totalFastGuesses > 0) " • $totalFastGuesses fast guesses" else ""
                        val attemptWord = if (scoreTrend.size == 1) "attempt" else "attempts"
                        Text(
                            text = "${scoreTrend.size} completed $attemptWord • $pacePart$guessPart",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.textMuted
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse analytics" else "Expand analytics",
                    tint = colors.textMuted
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!colors.isBorderless) {
                        HorizontalDivider(color = colors.border)
                    }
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
    val colors = AppTheme.colors
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = colors.surfaceSubtle
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
