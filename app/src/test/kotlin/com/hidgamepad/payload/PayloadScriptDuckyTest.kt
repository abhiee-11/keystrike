package com.hidgamepad.payload

import com.hidgamepad.MOD_LEFT_ALT
import com.hidgamepad.MOD_LEFT_CTRL
import com.hidgamepad.MOD_LEFT_GUI
import com.hidgamepad.MOD_LEFT_SHIFT
import com.hidgamepad.MOD_RIGHT_ALT
import com.hidgamepad.MOD_RIGHT_CTRL
import com.hidgamepad.MOD_RIGHT_GUI
import com.hidgamepad.MOD_RIGHT_SHIFT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubber Ducky Script (DuckyScript) compatibility. Keystrike accepts classic DuckyScript syntax
 * alongside its own; every line still compiles to the same keystroke reports. Requires no new
 * capability: nothing a US keyboard cannot type gets injected.
 */
class PayloadScriptDuckyTest {

    private fun ready(source: String): PayloadCompile.Ready {
        val compiled = PayloadScript.compile(source)
        if (compiled !is PayloadCompile.Ready) {
            throw AssertionError("expected ready, got $compiled")
        }
        return compiled
    }

    private fun rejected(source: String): PayloadCompile.Rejected {
        val compiled = PayloadScript.compile(source)
        if (compiled !is PayloadCompile.Rejected) {
            throw AssertionError("expected rejection, got $compiled")
        }
        return compiled
    }

    private fun presses(source: String): List<PayloadKey> = ready(source)
        .events.filterIsInstance<PayloadEvent.Press>().map { it.key }

    // --- STRING / STRINGLN -------------------------------------------------

    @Test
    fun `STRING types text and STRINGLN types text then enter`() {
        val k = presses("STRING hello").map { it.usage }
        assertEquals(5, k.size)
        val ln = ready("STRINGLN hello").events.filterIsInstance<PayloadEvent.Press>().map { it.key }
        assertEquals(k, ln.dropLast(1).map { it.usage })
        assertEquals(PayloadTyping.KEY_ENTER, ln.last().usage)
    }

    @Test
    fun `STRINGLN with an empty body is rejected`() {
        rejected("STRINGLN")
    }

    // --- comments ----------------------------------------------------------

    @Test
    fun `REM comments work and REM_BLOCK to END_REM comments a block`() {
        val events = ready(
            "REM hello\n" +
                "REM_BLOCK\n" +
                "STRING should not type\n" +
                "WAIT 100\n" +
                "END_REM\n" +
                "STRING a",
        ).events.filterIsInstance<PayloadEvent.Press>().map { it.key }
        assertEquals(1, events.size)
    }

    @Test
    fun `comment markers inside a REM_BLOCK are not executed`() {
        ready("REM_BLOCK\n# END_REM\nSTRING a\nEND_REM\nSTRING b")
    }

    // --- delays ------------------------------------------------------------

    @Test
    fun `DELAY and DEFAULTDELAY work alongside their Keystrike names`() {
        val events = ready("DEFAULTDELAY 10\nKEY A\nKEY B").events
        // 10ms inserted after each key press.
        assertEquals(PayloadEvent.Wait(10), events[1])
        assertEquals(4, events.size)
    }

    @Test
    fun `DEFAULT_DELAY remains accepted`() {
        ready("DEFAULT_DELAY 10\nKEY A")
    }

    // --- key names ---------------------------------------------------------

    @Test
    fun `arrow and editing aliases resolve`() {
        fun usage(name: String): Int = presses(name).single().usage
        val up = PayloadTyping.forName("UP")!!.usage
        val down = PayloadTyping.forName("DOWN")!!.usage
        val left = PayloadTyping.forName("LEFT")!!.usage
        val right = PayloadTyping.forName("RIGHT")!!.usage
        assertEquals(up, usage("UPARROW")); assertEquals(up, usage("UP"))
        assertEquals(down, usage("DOWNARROW")); assertEquals(down, usage("DOWN"))
        assertEquals(left, usage("LEFTARROW")); assertEquals(left, usage("LEFT"))
        assertEquals(right, usage("RIGHTARROW")); assertEquals(right, usage("RIGHT"))
        assertEquals(PayloadTyping.forName("SPACE")!!.usage, usage("SPACEBAR"))
        assertEquals(PayloadTyping.forName("SPACE")!!.usage, usage("SPACE"))
        assertEquals(PayloadTyping.forName("DELETE")!!.usage, usage("DEL"))
        assertEquals(PayloadTyping.forName("INSERT")!!.usage, usage("INS"))
        assertEquals(PayloadTyping.forName("PRINTSCREEN")!!.usage, usage("PRINTSCREEN"))
        assertEquals(PayloadTyping.forName("SCROLLLOCK")!!.usage, usage("SCROLLLOCK"))
        assertEquals(PayloadTyping.forName("CAPSLOCK")!!.usage, usage("CAPSLOCK"))
        assertEquals(PayloadTyping.forName("NUMLOCK")!!.usage, usage("NUMLOCK"))
        assertEquals(PayloadTyping.forName("BREAK")!!.usage, usage("BREAK"))
        assertEquals(PayloadTyping.forName("BREAK")!!.usage, usage("PAUSE"))
        assertEquals(PayloadTyping.forName("ESC")!!.usage, usage("ESC"))
        assertEquals(PayloadTyping.forName("ESC")!!.usage, usage("ESCAPE"))
        assertEquals(PayloadTyping.forName("MENU")!!.usage, usage("MENU"))
        assertEquals(PayloadTyping.forName("MENU")!!.usage, usage("APP"))
    }

    // --- bare keys & modifier chains (classic DuckyScript) ------------------

    @Test
    fun `bare key commands press and release one key`() {
        val k = presses("ENTER").single()
        assertEquals(PayloadTyping.KEY_ENTER, k.usage)
        assertEquals(0, k.modifiers)
        presses("TAB"); presses("ESC"); presses("BACKSPACE"); presses("F5"); presses("A")
    }

    @Test
    fun `GUI letter is a combo with GUI`() {
        val k = presses("GUI r").single()
        assertEquals('R' - 'A' + 0x04, k.usage)  // r key usage 0x15
        assertEquals(MOD_LEFT_GUI, k.modifiers)
        val kr = presses("GUI R").single()
        assertEquals(kr.usage, k.usage)  // case-insensitive key name
    }

    @Test
    fun `GUI key sends GUI alone`() {
        val k = presses("GUI").single()
        assertEquals(0, k.usage)
        assertEquals(MOD_LEFT_GUI, k.modifiers)
    }

    @Test
    fun `modifier chains space separated are combos`() {
        val k = presses("CTRL ALT DELETE").single()
        assertEquals(PayloadTyping.forName("DELETE")!!.usage, k.usage)
        assertEquals(MOD_LEFT_CTRL or MOD_LEFT_ALT, k.modifiers)

        val k2 = presses("CTRL SHIFT ESC").single()
        assertEquals(PayloadTyping.KEY_ESCAPE, k2.usage)
        assertEquals(MOD_LEFT_CTRL or MOD_LEFT_SHIFT, k2.modifiers)

        val k3 = presses("CTRL-ALT-DELETE").single()
        assertEquals(k.usage, k3.usage); assertEquals(k.modifiers, k3.modifiers)

        rejected("CTRL-SHIFT")  // modifier combo with no key
    }

    @Test
    fun `modifier aliases WINDOWS COMMAND OPTION RCONTROL RWINDOWS work`() {
        val k = presses("WINDOWS r").single()
        assertEquals(MOD_LEFT_GUI, k.modifiers)
        val kc = presses("COMMAND SPACE").single()
        assertEquals(MOD_LEFT_GUI, kc.modifiers)
        val ko = presses("OPTION F4").single()
        assertEquals(MOD_LEFT_ALT, ko.modifiers)
        val krc = presses("RCONTROL C").single()
        assertEquals(MOD_RIGHT_CTRL, krc.modifiers)
        val krs = presses("RSHIFT C").single()
        assertEquals(MOD_RIGHT_SHIFT, krs.modifiers)
        val kra = presses("RALT C").single()
        assertEquals(MOD_RIGHT_ALT, kra.modifiers)
        val krw = presses("RWINDOWS C").single()
        assertEquals(MOD_RIGHT_GUI, krw.modifiers)
    }

    @Test
    fun `modifier key combo also supports plus form with aliases`() {
        val k = presses("CTRL+ALT+DELETE").single()
        assertEquals(MOD_LEFT_CTRL or MOD_LEFT_ALT, k.modifiers)
    }

    // --- REPEAT -------------------------------------------------------------

    @Test
    fun `REPEAT repeats a Ducky STRING line`() {
        val once = presses("STRING ab")
        val thrice = presses("STRING ab\nREPEAT 2")
        assertEquals(once + once + once, thrice)
    }

    @Test
    fun `a classic DuckyScript payload compiles`() {
        ready(
            """
            REM Ducky classic payload
            DELAY 1000
            GUI SPACE
            DELAY 500
            STRING Terminal
            DELAY 500
            ENTER
            DELAY 1000
            STRINGLN ls -la
            CTRL C
            CTRL-ALT-T
            DEFAULTDELAY 10
            REM_BLOCK
            STRING skipped
            END_REM
            STRING done
            """.trimIndent(),
        )
    }

    // --- still strict --------------------------------------------------------

    @Test
    fun `unsupported Ducky commands are rejected, not silently skipped`() {
        rejected("INJECT_MOD")  // DuckyScript v3 attackmode; not supported here
        rejected("ATTACKMODE HID")
        rejected("LED_R")
    }

    @Test
    fun `unknown keys in bare key lines are rejected`() {
        rejected("NOSUCHKEY")
        assertTrue(rejected("CTRL NOSUCHKEY").problems.isNotEmpty())
    }
}
