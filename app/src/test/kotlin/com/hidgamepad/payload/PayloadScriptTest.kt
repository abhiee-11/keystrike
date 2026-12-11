package com.hidgamepad.payload

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadScriptTest {

    private fun ready(source: String): PayloadCompile.Ready {
        val result = PayloadScript.compile(source)
        assertTrue("expected the script to compile, got $result", result is PayloadCompile.Ready)
        return result as PayloadCompile.Ready
    }

    private fun rejected(source: String): PayloadCompile.Rejected {
        val result = PayloadScript.compile(source)
        assertTrue("expected the script to be rejected, got $result", result is PayloadCompile.Rejected)
        return result as PayloadCompile.Rejected
    }

    @Test
    fun `text types one key per character and reports the count`() {
        val compiled = ready("TEXT abc")
        assertEquals(3, compiled.keyCount)
        assertEquals(3, compiled.events.size)
        val first = compiled.events[0] as PayloadEvent.Press
        assertEquals(0x04, first.key.usage) // 'a'
        assertEquals(0, first.key.modifiers)
    }

    @Test
    fun `upper case letters carry shift`() {
        val compiled = ready("TEXT A")
        val key = (compiled.events.single() as PayloadEvent.Press).key
        assertEquals(0x04, key.usage)
        assertEquals(0x02, key.modifiers)
    }

    @Test
    fun `key names resolve to usages`() {
        val enter = ready("KEY ENTER").events.single() as PayloadEvent.Press
        assertEquals(PayloadTyping.KEY_ENTER, enter.key.usage)
        val f5 = ready("KEY F5").events.single() as PayloadEvent.Press
        assertEquals(0x3E, f5.key.usage)
        val arrow = ready("KEY LEFT").events.single() as PayloadEvent.Press
        assertEquals(0x50, arrow.key.usage)
        val keypad = ready("KEY KP_7").events.single() as PayloadEvent.Press
        assertEquals(0x5F, keypad.key.usage)
    }

    @Test
    fun `combo folds modifiers into one press`() {
        val compiled = ready("COMBO CTRL+SHIFT+T")
        val press = compiled.events.single() as PayloadEvent.Press
        assertEquals(0x17, press.key.usage) // 't'
        assertEquals(0x01 or 0x02, press.key.modifiers)
    }

    @Test
    fun `combo needs a modifier`() {
        assertEquals(1, rejected("COMBO T").problems.size)
    }

    @Test
    fun `keycode accepts decimal and hex and rejects reserved usages`() {
        val hex = ready("KEYCODE 0x2C").events.single() as PayloadEvent.Press
        assertEquals(0x2C, hex.key.usage)
        val decimal = ready("KEYCODE 44").events.single() as PayloadEvent.Press
        assertEquals(0x2C, decimal.key.usage)
        assertEquals(1, rejected("KEYCODE 0x01").problems.size)
        assertEquals(1, rejected("KEYCODE nope").problems.size)
    }

    @Test
    fun `keydown holds and keyup releases`() {
        val compiled = ready("KEYDOWN A\nKEYUP A")
        val down = compiled.events[0] as PayloadEvent.KeyDown
        assertEquals(0x04, down.key.usage)
        val up = compiled.events[1] as PayloadEvent.KeyUp
        assertEquals(0x04, up.key.usage)
    }

    @Test
    fun `keyup all becomes a release-all event`() {
        val compiled = ready("KEYDOWN CTRL+A\nKEYUP ALL")
        assertTrue(compiled.events[1] is PayloadEvent.ReleaseAll)
    }

    @Test
    fun `keydown with a modifier keeps it for the following presses`() {
        val compiled = ready("KEYDOWN CTRL\nKEY C\nKEYUP ALL")
        val hold = compiled.events[0] as PayloadEvent.KeyDown
        assertEquals(0x01, hold.key.modifiers)
    }

    @Test
    fun `raw accepts exactly eight bytes`() {
        val compiled = ready("RAW 02 00 04 00 00 00 00 00")
        val raw = compiled.events.single() as PayloadEvent.Raw
        assertArrayEquals(
            byteArrayOf(0x02, 0x00, 0x04, 0x00, 0x00, 0x00, 0x00, 0x00),
            raw.bytes,
        )
    }

    @Test
    fun `raw rejects the wrong size and bad hex`() {
        assertEquals(1, rejected("RAW 02 00 04").problems.size)
        assertEquals(1, rejected("RAW 02 00 04 00 00 00 00 00 00").problems.size)
        assertEquals(1, rejected("RAW 02 00 04 00 00 00 00 ZZ").problems.size)
    }

    @Test
    fun `repeat repeats the previous line`() {
        val compiled = ready("KEY A\nREPEAT 2")
        assertEquals(3, compiled.keyCount)
        assertEquals(3, compiled.events.size)
        assertTrue(compiled.events.all { it is PayloadEvent.Press })
    }

    @Test
    fun `repeat without a previous line is rejected`() {
        assertEquals(1, rejected("REPEAT 3").problems.size)
    }

    @Test
    fun `repeat is bounded`() {
        assertEquals(1, rejected("KEY A\nREPEAT 0").problems.size)
        assertEquals(1, rejected("KEY A\nREPEAT ${PayloadScript.MAX_REPEAT + 1}").problems.size)
    }

    @Test
    fun `default delay inserts a wait after every key`() {
        val compiled = ready("DEFAULT_DELAY 25\nKEY A")
        assertEquals(2, compiled.events.size)
        assertEquals(PayloadEvent.Wait(25), compiled.events[1])
    }

    @Test
    fun `default delay applies to text but not to waits`() {
        val compiled = ready("DEFAULT_DELAY 10\nTEXT ab\nWAIT 100")
        assertEquals(5, compiled.events.size) // press, 10, press, 10, wait 100
    }

    @Test
    fun `wait becomes a delay`() {
        val compiled = ready("WAIT 250")
        assertEquals(PayloadEvent.Wait(250), compiled.events.single())
    }

    @Test
    fun `comments and blank lines are ignored`() {
        val compiled = ready(
            """
            # hash comment
            // slash comment
            REM ducky comment
            rem lowercase works too
            TEXT ok
            """.trimIndent(),
        )
        assertEquals(2, compiled.keyCount)
    }

    @Test
    fun `quoted text keeps spaces and resolves escapes`() {
        val compiled = ready("TEXT \"a b\\nc\"")
        assertEquals(5, compiled.keyCount) // a, space, b, newline, c
    }

    @Test
    fun `an unsupported character rejects the whole script with its line`() {
        val result = rejected("TEXT ok\nTEXT café")
        assertEquals(1, result.problems.size)
        assertEquals(2, result.problems.single().line)
        assertTrue(
            "the message must name the character",
            result.problems.single().message.contains("é"),
        )
    }

    @Test
    fun `unknown commands and keys are reported, never guessed`() {
        val result = rejected("FLY AWAY\nKEY NOPE\nCOMBO CTRL+NOPE\nWAIT soon")
        assertEquals(4, result.problems.size)
    }

    @Test
    fun `negative and oversized waits are rejected`() {
        assertEquals(1, rejected("WAIT -5").problems.size)
        assertEquals(1, rejected("WAIT ${PayloadScript.MAX_WAIT_MS + 1}").problems.size)
    }

    @Test
    fun `an empty script is rejected instead of reporting success`() {
        val result = rejected("# nothing here")
        assertEquals(1, result.problems.size)
    }

    @Test
    fun `the shipped default script compiles`() {
        val compiled = ready(PayloadScript.DEFAULT)
        assertTrue(
            "the default writes a sentence and presses keys",
            compiled.keyCount >= 30,
        )
    }
}
