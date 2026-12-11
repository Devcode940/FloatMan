package com.example

import com.example.notes.RichSpan
import com.example.notes.RichStyle
import com.example.notes.RichTextEditorLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RichTextDocumentTest {

    @Test
    fun toggleStyleOnSelection_addsAndRemovesSpanCleanly() {
        val text = "Hello FloatMaster"
        // Apply BOLD to "FloatMaster" (6..17)
        val withBold = RichTextEditorLogic.toggleStyleOnSelection(
            spans = emptyList(),
            start = 6,
            end = 17,
            style = RichStyle.BOLD,
            textLength = text.length
        )
        assertEquals(listOf(RichSpan(6, 17, RichStyle.BOLD)), withBold)

        // Remove BOLD from "Float" (6..11), leaving "Master" (11..17) bold
        val splitBold = RichTextEditorLogic.toggleStyleOnSelection(
            spans = withBold,
            start = 6,
            end = 11,
            style = RichStyle.BOLD,
            textLength = text.length
        )
        assertEquals(listOf(RichSpan(11, 17, RichStyle.BOLD)), splitBold)
    }

    @Test
    fun applyTextEdit_shiftsAndExtendsSpansCorrectly() {
        val initialSpans = listOf(RichSpan(6, 11, RichStyle.ITALIC))
        // Insert "New " at start: "Hello World" -> "New Hello World"
        val afterInsertBefore = RichTextEditorLogic.applyTextEdit(
            oldText = "Hello World",
            newText = "New Hello World",
            oldSpans = initialSpans,
            activeStyles = emptySet()
        )
        assertEquals(listOf(RichSpan(10, 15, RichStyle.ITALIC)), afterInsertBefore)

        // Type "!" with UNDERLINE active at index 3
        val afterInsertWithActive = RichTextEditorLogic.applyTextEdit(
            oldText = "New Hello World",
            newText = "New! Hello World",
            oldSpans = afterInsertBefore,
            activeStyles = setOf(RichStyle.UNDERLINE)
        )
        assertTrue(afterInsertWithActive.contains(RichSpan(3, 4, RichStyle.UNDERLINE)))
        assertTrue(afterInsertWithActive.contains(RichSpan(11, 16, RichStyle.ITALIC)))
    }

    @Test
    fun toggleLinePrefix_cyclesChecklistAndBullets() {
        val (bulleted, cursor1) = RichTextEditorLogic.toggleLinePrefix("Buy milk", 3, "• ")
        assertEquals("• Buy milk", bulleted)
        assertEquals(5, cursor1)

        val (checked, _) = RichTextEditorLogic.toggleLinePrefix("☐ Task one", 2, "☐ ")
        assertEquals("☑ Task one", checked)

        val (cleared, _) = RichTextEditorLogic.toggleLinePrefix("☑ Task one", 2, "☐ ")
        assertEquals("Task one", cleared)
    }
}
