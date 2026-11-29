package org.opened.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opened.app.ui.components.MarkdownNode
import org.opened.app.ui.components.parseDiagramGraph
import org.opened.app.ui.components.parseMarkdown

class DiagramParserTest {

    @Test
    fun testFlowchartNodeShapesAndQuotedNestedBrackets() {
        val code = """
            flowchart TD
                A[Start] --> B(Process Step)
                B --> C{Decision?}
                C -->|Yes| D([Stadium End])
                C -->|No| E[(Database)]
                E ==> F((Circle))
                F -.-> G{{Prepare Hex}}
                G --> H["Array[0] (init)"]
        """.trimIndent()

        val graph = parseDiagramGraph(code)
        val labelsById = graph.nodes.associate { it.id to it.label }

        assertEquals("Start", labelsById["A"])
        assertEquals("Process Step", labelsById["B"])
        assertEquals("Decision?", labelsById["C"])
        assertEquals("Stadium End", labelsById["D"])
        assertEquals("Database", labelsById["E"])
        assertEquals("Circle", labelsById["F"])
        assertEquals("Prepare Hex", labelsById["G"])
        assertEquals("Array[0] (init)", labelsById["H"])

        assertEquals(7, graph.edges.size)
        assertTrue(graph.edges.any { it.fromId == "C" && it.toId == "D" && it.label == "Yes" })
        assertTrue(graph.edges.any { it.fromId == "C" && it.toId == "E" && it.label == "No" })
    }

    @Test
    fun testArrowVariantsChainedEdgesAndAmpersandGroups() {
        val code = """
            graph LR
                A[Input] -> B[Parse] -- "valid" --> C[Transform]
                X[Left] & Y[Right] --> Z[Merge]
        """.trimIndent()

        val graph = parseDiagramGraph(code)

        assertTrue(graph.edges.any { it.fromId == "A" && it.toId == "B" && it.label == null })
        assertTrue(graph.edges.any { it.fromId == "B" && it.toId == "C" && it.label == "valid" })
        assertTrue(graph.edges.any { it.fromId == "X" && it.toId == "Z" })
        assertTrue(graph.edges.any { it.fromId == "Y" && it.toId == "Z" })
    }

    @Test
    fun testSequenceDiagramParticipantsAndMessages() {
        val code = """
            sequenceDiagram
                participant U as User Client
                actor S as Auth Server
                U->>S: POST /login
                S-->>U: 200 OK (JWT)
        """.trimIndent()

        val graph = parseDiagramGraph(code)
        val labelsById = graph.nodes.associate { it.id to it.label }

        assertEquals("User Client", labelsById["U"])
        assertEquals("Auth Server", labelsById["S"])
        assertEquals(2, graph.edges.size)
        assertTrue(graph.edges.any { it.fromId == "U" && it.toId == "S" && it.label == "POST /login" })
        assertTrue(graph.edges.any { it.fromId == "S" && it.toId == "U" && it.label == "200 OK (JWT)" })
    }

    @Test
    fun testStateDiagramInitialTerminalAndTransitions() {
        val code = """
            stateDiagram-v2
                [*] --> Idle
                Idle --> Running : start
                Running --> [*]
        """.trimIndent()

        val graph = parseDiagramGraph(code)
        assertTrue(graph.nodes.any { it.id == "Idle" })
        assertTrue(graph.nodes.any { it.id == "Running" })
        assertTrue(graph.edges.any { it.toId == "Idle" })
        assertTrue(graph.edges.any { it.fromId == "Idle" && it.toId == "Running" && it.label == "start" })
    }

    @Test
    fun testAsciiArtDiagramYieldsEmptyGraphForFallbackCard() {
        val ascii = """
            +--------+      +--------+
            | Client | ===> | Server |
            +--------+      +--------+
        """.trimIndent()

        val graph = parseDiagramGraph(ascii)
        assertTrue("Unparseable ASCII diagram should return empty nodes for fallback card", graph.nodes.isEmpty())
    }

    @Test
    fun testParseMarkdownSupportsInlineMermaidHintTildesMultiBackticksAndUnclosedFences() {
        val inlineHintMd = """
            ```mermaid flowchart TD
            A[One] --> B[Two]
            ```
        """.trimIndent()
        val inlineNodes = parseMarkdown(inlineHintMd)
        val diag1 = inlineNodes.filterIsInstance<MarkdownNode.Diagram>().single()
        assertTrue(diag1.isComplete)
        assertTrue(diag1.content.startsWith("flowchart TD"))
        assertEquals(2, parseDiagramGraph(diag1.content).nodes.size)

        val tildeMd = """
            ~~~diagram
            A[Alpha] --> B[Beta]
            ~~~
        """.trimIndent()
        val diag2 = parseMarkdown(tildeMd).filterIsInstance<MarkdownNode.Diagram>().single()
        assertTrue(diag2.isComplete)
        assertEquals(2, parseDiagramGraph(diag2.content).nodes.size)

        val fourBacktickUnclosedMd = """
            ````mermaid
            flowchart LR
            S[Start] --> E[End]
        """.trimIndent()
        val diag3 = parseMarkdown(fourBacktickUnclosedMd).filterIsInstance<MarkdownNode.Diagram>().single()
        assertFalse(diag3.isComplete)
        assertEquals(2, parseDiagramGraph(diag3.content).nodes.size)
    }
}
