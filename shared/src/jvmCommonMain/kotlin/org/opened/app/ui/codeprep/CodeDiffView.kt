package org.opened.app.ui.codeprep

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.opened.app.core.codeprep.CodeDiffEngine
import org.opened.app.core.codeprep.DiffLineKind
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.LocalOpenEDMonoFontFamily

@Composable
fun CodeDiffView(
    userCode: String,
    referenceCode: String,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val monoFont = LocalOpenEDMonoFontFamily.current
    val diffLines = remember(userCode, referenceCode) {
        CodeDiffEngine.computeLineDiff(userCode, referenceCode)
    }

    AppCard(
        modifier = modifier.fillMaxWidth(),
        subtle = true,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
        ) {
            diffLines.forEach { line ->
                val (bg, fg, prefix) = when (line.kind) {
                    DiffLineKind.ADDED -> Triple(colors.successSoft, colors.success, "+")
                    DiffLineKind.REMOVED -> Triple(colors.dangerSoft, colors.danger, "−")
                    DiffLineKind.UNCHANGED -> Triple(Color.Transparent, colors.textMuted, " ")
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = line.oldLineNumber?.toString() ?: "",
                        fontFamily = monoFont,
                        fontSize = 11.sp,
                        color = colors.textMuted,
                        modifier = Modifier.width(28.dp)
                    )
                    Text(
                        text = line.newLineNumber?.toString() ?: "",
                        fontFamily = monoFont,
                        fontSize = 11.sp,
                        color = colors.textMuted,
                        modifier = Modifier.width(28.dp)
                    )
                    Text(
                        text = "$prefix ${line.content}",
                        fontFamily = monoFont,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        fontWeight = if (line.kind == DiffLineKind.UNCHANGED) FontWeight.Normal else FontWeight.Medium,
                        color = fg,
                        softWrap = false,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
