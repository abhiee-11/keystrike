package com.hidgamepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import androidx.compose.ui.graphics.Color

/**
 * The pill is only allowed to claim what is true: green means a host is actually connected,
 * amber means the user can still fix something, and grey means this phone cannot do it at all.
 */
class IslandStateTest {

    @Test
    fun `only a real connection is green`() {
        assertEquals(IslandPhase.CONNECTED, islandPhase(HidGamepadManager.Status.Connected("host")))
        assertEquals(IslandPhase.BLUETOOTH_OFF, islandPhase(HidGamepadManager.Status.BluetoothOff))
        assertEquals(IslandPhase.UNSUPPORTED, islandPhase(HidGamepadManager.Status.Unsupported))
        assertEquals(IslandPhase.SETUP_NEEDED, islandPhase(HidGamepadManager.Status.Registered))
        assertEquals(IslandPhase.SETUP_NEEDED, islandPhase(HidGamepadManager.Status.Unregistered))
        assertEquals(IslandPhase.SETUP_NEEDED, islandPhase(HidGamepadManager.Status.Connecting("host")))
        assertEquals(IslandPhase.SETUP_NEEDED, islandPhase(HidGamepadManager.Status.ConnectTimedOut("host")))
        assertEquals(IslandPhase.SETUP_NEEDED, islandPhase(HidGamepadManager.Status.ConnectFailed("host")))
    }

    @Test
    fun `the wizard offers only the steps that are missing`() {
        assertEquals(listOf(IslandStep.BLUETOOTH), islandSteps(HidGamepadManager.Status.BluetoothOff, true))
        assertEquals(listOf(IslandStep.HID), islandSteps(HidGamepadManager.Status.Unregistered, true))
        assertEquals(listOf(IslandStep.HOST), islandSteps(HidGamepadManager.Status.Registered, true))
        assertTrue(islandSteps(HidGamepadManager.Status.Connected("host"), true).isEmpty())
        assertTrue(islandSteps(HidGamepadManager.Status.Unsupported, true).isEmpty())
    }

    @Test
    fun `the panel collapses after eight idle seconds`() {
        assertFalse(islandCollapses(7_999))
        assertTrue(islandCollapses(8_000))
    }

    @Test
    fun `the pill dot is green only for a connection and red only for bluetooth off`() {
        assertEquals(Color(0xFF34C759), islandDotColor(IslandPhase.CONNECTED))
        assertEquals(Color(0xFFFF9F0A), islandDotColor(IslandPhase.SETUP_NEEDED))
        assertEquals(Color(0xFFFF3B30), islandDotColor(IslandPhase.BLUETOOTH_OFF))
        assertEquals(Color(0xFF8E8E93), islandDotColor(IslandPhase.UNSUPPORTED))
    }
}
