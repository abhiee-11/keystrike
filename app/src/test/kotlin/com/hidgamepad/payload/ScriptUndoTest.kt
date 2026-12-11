package com.hidgamepad.payload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptUndoTest {

    @Test
    fun `a fresh stack has nothing to undo`() {
        val undo = ScriptUndo()
        assertFalse(undo.canUndo)
        assertNull(undo.undo())
    }

    @Test
    fun `undo restores the text the edit replaced`() {
        val undo = ScriptUndo()
        undo.record("KEY A")
        assertTrue(undo.canUndo)
        assertEquals("KEY A", undo.undo())
        assertFalse(undo.canUndo)
    }

    @Test
    fun `clearing the editor is one undo away`() {
        val undo = ScriptUndo()
        undo.record("TEXT hello\nKEY ENTER")
        assertEquals("TEXT hello\nKEY ENTER", undo.undo())
    }

    @Test
    fun `oldest states fall off at the limit`() {
        val undo = ScriptUndo(limit = 3)
        for (text in listOf("a", "b", "c", "d")) undo.record(text)
        assertEquals(3, undo.size)
        assertEquals("d", undo.undo())
        assertEquals("c", undo.undo())
        assertEquals("b", undo.undo())
        assertNull(undo.undo())
    }

    @Test
    fun `recording the same text twice is ignored`() {
        val undo = ScriptUndo()
        assertTrue(undo.record("a"))
        assertFalse(undo.record("a"))
        assertEquals(1, undo.size)
    }
}
