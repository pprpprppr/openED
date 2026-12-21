package org.opened.app.core.codeprep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeDiffEngineTest {

    @Test
    fun computeLineDiffHandlesAdditionsRemovalsAndUnchanged() {
        val user = "line1\noldLine\nline3"
        val ref = "line1\nnewLine\nline3\nline4"

        val diff = CodeDiffEngine.computeLineDiff(user, ref)
        assertTrue(diff.any { it.kind == DiffLineKind.UNCHANGED && it.content == "line1" })
        assertTrue(diff.any { it.kind == DiffLineKind.REMOVED && it.content == "oldLine" })
        assertTrue(diff.any { it.kind == DiffLineKind.ADDED && it.content == "newLine" })
        assertTrue(diff.any { it.kind == DiffLineKind.ADDED && it.content == "line4" })
    }

    @Test
    fun computeLineDiffIdenticalReturnsOnlyUnchanged() {
        val code = "a\nb\nc"
        val diff = CodeDiffEngine.computeLineDiff(code, code)
        assertEquals(3, diff.size)
        assertTrue(diff.all { it.kind == DiffLineKind.UNCHANGED })
    }
}
