package com.keystrike.editor

import org.junit.Assert.*
import org.junit.Test

class TextEditsTest {

    @Test fun lineDetectionUsesCaretNotColumnZero() {
        val text = "first\nsecond"
        assertEquals(6, TextEdits.lineStart(text, 8))
        assertEquals(12, TextEdits.lineEnd(text, 8))
        assertEquals("second", TextEdits.currentLine(text, 8))
    }

    @Test fun togglesCommentOnAndOff() {
        val src = "KEY A"
        val on = TextEdits.toggleComment(src, 0)
        assertEquals("REM KEY A", on.text)
        val off = TextEdits.toggleComment(on.text, on.caret)
        assertEquals("KEY A", off.text)
    }

    @Test fun togglePreservesIndent() {
        val src = "  TEXT \"hi\""
        assertEquals("  REM TEXT \"hi\"", TextEdits.toggleComment(src, 4).text)
    }

    @Test fun trimsTrailingWhitespaceOnly() {
        val r = TextEdits.trimTrailingWhitespace("a   \n  b\t\nc")
        assertEquals("a\n  b\nc", r.text)
    }

    @Test fun findNextMovesCaretPastMatchAndWraps() {
        val text = "KEY A\nKEY B"
        val hit = TextEdits.findNext(text, "KEY", 6)!!
        assertEquals(9, hit.caret)
        val wrapped = TextEdits.findNext(text, "KEY", 20)!!
        assertEquals(3, wrapped.caret)
        assertNull(TextEdits.findNext(text, "MISSING", 0))
    }

    @Test fun indicesOfFindsAllNonOverlapping() {
        assertEquals(listOf(0, 2, 4), TextEdits.indicesOf("aXaXa", "a"))
        assertTrue(TextEdits.indicesOf("abc", "").isEmpty())
    }

    @Test fun indentAffectsOnlyTouchedLines() {
        val r = TextEdits.indentBlock("a\n\nb", 0)
        assertEquals("  a\n\nb", r.text)
    }

    @Test fun insertPlacesCaretAfterSnippet() {
        val r = TextEdits.insert("ab", 1, "XY")
        assertEquals("aXYb", r.text)
        assertEquals(3, r.caret)
    }

    @Test fun lineCountMatchesGutter() {
        assertEquals(3, TextEdits.lineCount("a\nb\nc"))
        assertEquals(4, TextEdits.lineCount("a\nb\nc\n"))
        assertEquals(1, TextEdits.lineCount(""))
    }

    @Test fun lineNumberIsOneBased() {
        assertEquals(1, TextEdits.lineNumberAt("a\nb", 0))
        assertEquals(2, TextEdits.lineNumberAt("a\nb", 2))
    }
}
