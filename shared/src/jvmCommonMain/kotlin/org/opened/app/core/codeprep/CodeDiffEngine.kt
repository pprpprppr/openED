package org.opened.app.core.codeprep

enum class DiffLineKind {
    UNCHANGED,
    REMOVED,
    ADDED
}

data class DiffLine(
    val kind: DiffLineKind,
    val content: String,
    val oldLineNumber: Int? = null,
    val newLineNumber: Int? = null
)

object CodeDiffEngine {
    private const val MAX_LCS_CELLS = 250_000

    fun computeLineDiff(userCode: String, referenceCode: String): List<DiffLine> {
        val oldLines = userCode.replace("\r\n", "\n").lines()
        val newLines = referenceCode.replace("\r\n", "\n").lines()
        if (oldLines == newLines) {
            return oldLines.mapIndexed { idx, line ->
                DiffLine(DiffLineKind.UNCHANGED, line, oldLineNumber = idx + 1, newLineNumber = idx + 1)
            }
        }

        val m = oldLines.size
        val n = newLines.size
        if (m.toLong() * n.toLong() > MAX_LCS_CELLS.toLong()) {
            // Fast linear fallback for very large files
            val out = mutableListOf<DiffLine>()
            val maxLen = maxOf(m, n)
            for (i in 0 until maxLen) {
                val oldLine = oldLines.getOrNull(i)
                val newLine = newLines.getOrNull(i)
                if (oldLine == newLine && oldLine != null) {
                    out.add(DiffLine(DiffLineKind.UNCHANGED, oldLine, i + 1, i + 1))
                } else {
                    if (oldLine != null) out.add(DiffLine(DiffLineKind.REMOVED, oldLine, oldLineNumber = i + 1))
                    if (newLine != null) out.add(DiffLine(DiffLineKind.ADDED, newLine, newLineNumber = i + 1))
                }
            }
            return out
        }

        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (oldLines[i] == newLines[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val result = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            if (oldLines[i] == newLines[j]) {
                result.add(DiffLine(DiffLineKind.UNCHANGED, oldLines[i], i + 1, j + 1))
                i++
                j++
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                result.add(DiffLine(DiffLineKind.REMOVED, oldLines[i], oldLineNumber = i + 1))
                i++
            } else {
                result.add(DiffLine(DiffLineKind.ADDED, newLines[j], newLineNumber = j + 1))
                j++
            }
        }
        while (i < m) {
            result.add(DiffLine(DiffLineKind.REMOVED, oldLines[i], oldLineNumber = i + 1))
            i++
        }
        while (j < n) {
            result.add(DiffLine(DiffLineKind.ADDED, newLines[j], newLineNumber = j + 1))
            j++
        }
        return result
    }
}
