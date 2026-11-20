package com.hidgamepad

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The HID notification's Turn off action must be recognised only by its exact action string. */
class HidNotificationActionTest {

    @Test
    fun `only the HID turn-off action is recognised`() {
        assertFalse(isHidTurnOffAction(null))
        assertFalse(isHidTurnOffAction(""))
        assertFalse(isHidTurnOffAction("com.hidgamepad.action.OTHER"))
        assertTrue(isHidTurnOffAction("com.hidgamepad.action.HID_TURN_OFF"))
    }
}
