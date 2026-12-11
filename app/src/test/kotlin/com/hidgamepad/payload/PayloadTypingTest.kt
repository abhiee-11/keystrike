package com.hidgamepad.payload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadTypingTest {

    @Test
    fun `letters and digits use the us layout`() {
        assertEquals(PayloadKey(0x04), PayloadTyping.forChar('a'))
        assertEquals(PayloadKey(0x1D), PayloadTyping.forChar('z'))
        assertEquals(PayloadKey(0x1E), PayloadTyping.forChar('1'))
        assertEquals(PayloadKey(0x27), PayloadTyping.forChar('0'))
    }

    @Test
    fun `upper case and shifted symbols carry shift`() {
        assertEquals(PayloadKey(0x04, 0x02), PayloadTyping.forChar('A'))
        assertEquals(PayloadKey(0x38, 0x02), PayloadTyping.forChar('?'))
        assertEquals(PayloadKey(0x1E, 0x02), PayloadTyping.forChar('!'))
    }

    @Test
    fun `control keys map to enter tab and space`() {
        assertEquals(PayloadTyping.KEY_ENTER, PayloadTyping.forChar('\n')?.usage)
        assertEquals(PayloadTyping.KEY_TAB, PayloadTyping.forChar('\t')?.usage)
        assertEquals(PayloadTyping.KEY_SPACE, PayloadTyping.forChar(' ')?.usage)
    }

    @Test
    fun `characters outside the layout are refused, not approximated`() {
        assertNull(PayloadTyping.forChar('é'))
        assertNull(PayloadTyping.forChar('₹'))
        assertNull(PayloadTyping.forChar('\uD83D'))
    }

    @Test
    fun `named keys are case insensitive`() {
        assertEquals(PayloadTyping.KEY_ENTER, PayloadTyping.forName("enter")?.usage)
        assertEquals(0x3A, PayloadTyping.forName("F1")?.usage)
        assertEquals(0x4C, PayloadTyping.forName("delete")?.usage)
        assertNull(PayloadTyping.forName("NOPE"))
    }

    @Test
    fun `modifier names include the usual aliases`() {
        assertEquals(0x01, PayloadTyping.modifierForName("ctrl"))
        assertEquals(0x01, PayloadTyping.modifierForName("CONTROL"))
        assertEquals(0x08, PayloadTyping.modifierForName("win"))
        assertEquals(0x08, PayloadTyping.modifierForName("cmd"))
        assertNull(PayloadTyping.modifierForName("HYPER"))
    }

    @Test
    fun `right side modifiers have names too`() {
        assertEquals(0x10, PayloadTyping.modifierForName("RCTRL"))
        assertEquals(0x20, PayloadTyping.modifierForName("RSHIFT"))
        assertEquals(0x40, PayloadTyping.modifierForName("RALT"))
        assertEquals(0x80, PayloadTyping.modifierForName("RWIN"))
        assertEquals(0x01, PayloadTyping.modifierForName("LCTRL"))
    }

    @Test
    fun `the whole keyboard page is addressable by name`() {
        assertEquals(0x73, PayloadTyping.forName("F24")?.usage)
        assertEquals(0x68, PayloadTyping.forName("F13")?.usage)
        assertEquals(0x60, PayloadTyping.forName("KP_8")?.usage)
        assertEquals(0x58, PayloadTyping.forName("KP_ENTER")?.usage)
        assertEquals(0x65, PayloadTyping.forName("MENU")?.usage)
        assertEquals(0x7F, PayloadTyping.forName("MUTE")?.usage)
        assertEquals(0x87, PayloadTyping.forName("INT1")?.usage)
        assertEquals(0x90, PayloadTyping.forName("LANG1")?.usage)
        assertEquals(0x85, PayloadTyping.forName("KP_COMMA")?.usage)
    }

    @Test
    fun `only usages 0x04 to 0xff are valid`() {
        assertTrue(PayloadTyping.isValidUsage(0x04))
        assertTrue(PayloadTyping.isValidUsage(0xFF))
        assertFalse(PayloadTyping.isValidUsage(0))
        assertFalse(PayloadTyping.isValidUsage(0x03))
        assertFalse(PayloadTyping.isValidUsage(0x100))
    }
}
