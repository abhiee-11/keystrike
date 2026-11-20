package com.hidgamepad

import android.bluetooth.BluetoothProfile
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HidGamepadManagerTest {

    @Test
    fun `the gamepad only profile registers with the gamepad subclass`() {
        // A dedicated gamepad must announce itself as one, or a host may still treat the
        // device as a generic HID peripheral.
        assertEquals(2, subclassFor(HidProfile.GAMEPAD_ONLY).toInt())
    }

    @Test
    fun `the composite profile registers with the unspecified subclass`() {
        // SUBCLASS1_NONE lets the descriptor speak for itself: Android's InputReader then
        // reads each collection separately instead of collapsing them under GAMEPAD.
        assertEquals(0, subclassFor(HidProfile.COMPOSITE).toInt())
    }

    @Test
    fun `the composite profile uses the composite descriptor`() {
        assertEquals(COMBINED_HID_DESCRIPTOR, descriptorFor(HidProfile.COMPOSITE))
    }

    @Test
    fun `the gamepad only profile uses its own descriptor`() {
        assertEquals(GAMEPAD_ONLY_DESCRIPTOR, descriptorFor(HidProfile.GAMEPAD_ONLY))
    }

    @Test
    fun `the composite profile keeps the nine byte report`() {
        assertEquals(9, reportFor(HidProfile.COMPOSITE, ButtonOrder.POSITIONAL, GamepadState()).size)
    }

    @Test
    fun `the gamepad only profile uses the thirteen byte report`() {
        assertEquals(13, reportFor(HidProfile.GAMEPAD_ONLY, ButtonOrder.W3C, GamepadState()).size)
    }

    @Test
    fun `accepted registration waits for the status callback`() {
        assertEquals(RegisterRetryDecision.WaitForStatusCallback, registerRetryDecision(true))
    }

    @Test
    fun `rejected registration takes the same retry path as a thrown failure`() {
        assertEquals(RegisterRetryDecision.ScheduleRetry, registerRetryDecision(false))
    }

    @Test
    fun `an unavailable HID profile stops instead of retrying forever`() {
        assertEquals(HidProfileProxyDecision.AwaitServiceCallback, hidProfileProxyDecision(true))
        assertEquals(HidProfileProxyDecision.Unsupported, hidProfileProxyDecision(false))
    }

    @Test
    fun `host replacement needs neutral only for a different live host`() {
        assertTrue(hostReplacementNeedsNeutral("AA:00", "BB:00"))
        assertFalse(hostReplacementNeedsNeutral("AA:00", "AA:00"))
        assertFalse(hostReplacementNeedsNeutral(null, "AA:00"))
    }

    @Test
    fun `reports are deliverable only in the CONNECTED state`() {
        assertTrue(hostConnectionUsable(BluetoothProfile.STATE_CONNECTED))
        assertFalse(hostConnectionUsable(BluetoothProfile.STATE_CONNECTING))
        assertFalse(hostConnectionUsable(BluetoothProfile.STATE_DISCONNECTED))
        assertFalse(hostConnectionUsable(BluetoothProfile.STATE_DISCONNECTING))
        assertFalse(hostConnectionUsable(-1))
    }

    @Test
    fun `a plugged device is adopted only when registration and connection agree`() {
        assertTrue(shouldAdoptPluggedDevice(true, BluetoothProfile.STATE_CONNECTED))
        assertFalse(shouldAdoptPluggedDevice(false, BluetoothProfile.STATE_CONNECTED))
        assertFalse(shouldAdoptPluggedDevice(true, BluetoothProfile.STATE_CONNECTING))
        assertFalse(shouldAdoptPluggedDevice(true, BluetoothProfile.STATE_DISCONNECTED))
    }

    @Test
    fun `a fresh install has the HID switch on`() {
        // Nothing stored yet: the controller has always started on launch, and it still should.
        assertTrue(hidEnabledFromStorage(null))
        assertTrue(hidEnabledFromStorage(true))
    }

    @Test
    fun `a stored off survives a restart`() {
        // The whole point of persisting the switch: a phone left off must not come back on.
        assertFalse(hidEnabledFromStorage(false))
    }

    @Test
    fun `the HID service runs only when enabled and permitted`() {
        assertTrue(shouldRunHidService(enabled = true, permissionsGranted = true))
        assertFalse(shouldRunHidService(enabled = false, permissionsGranted = true))
        assertFalse(shouldRunHidService(enabled = true, permissionsGranted = false))
        assertFalse(shouldRunHidService(enabled = false, permissionsGranted = false))
    }

    @Test
    fun `Bluetooth can only be enabled directly before Android 12`() {
        assertTrue(canEnableBluetoothDirectly(Build.VERSION_CODES.P))
        assertTrue(canEnableBluetoothDirectly(Build.VERSION_CODES.R))
        assertFalse(canEnableBluetoothDirectly(Build.VERSION_CODES.S))
        assertFalse(canEnableBluetoothDirectly(Build.VERSION_CODES.UPSIDE_DOWN_CAKE))
    }

    @Test
    fun `a background Bluetooth event cannot restart HID from a stale cached switch`() {
        // After the notification turns HID off, the persisted pref is false even if a
        // backgrounded activity still holds a cached true. Storage must win.
        assertFalse(resolveHidEnabled(cached = true, stored = false))
        assertTrue(resolveHidEnabled(cached = false, stored = true))
        assertFalse(resolveHidEnabled(cached = false, stored = false))
        assertTrue(resolveHidEnabled(cached = true, stored = true))
    }

    @Test
    fun `the fallback notification does not claim the controller is registered`() {
        val (title, text) = foregroundCopy(registered = false)
        assertFalse("title '$title' claims active", title.contains("active", ignoreCase = true))
        assertFalse("text '$text' claims registered", text.contains("registered", ignoreCase = true))
        val ready = foregroundCopy(registered = true)
        assertTrue(ready.first.contains("active", ignoreCase = true))
        assertTrue(ready.second.contains("registered", ignoreCase = true))
    }

    @Test
    fun `host labels in logs never contain a name or an address in release builds`() {
        assertEquals("host", hostLogLabel("Pixel 8", "aa:bb:cc:dd:ee:ff", debug = false))
        assertEquals("Pixel 8", hostLogLabel("Pixel 8", "aa:bb:cc:dd:ee:ff", debug = true))
        assertEquals("unnamed-host", hostLogLabel(null, "aa:bb:cc:dd:ee:ff", debug = true))
    }

    @Test
    fun `an accepted registration with no callback is retried once it stalls`() {
        assertTrue(shouldRetryStalledRegistration(accepted = true, appRegistered = false, registerInFlight = true))
        assertFalse(shouldRetryStalledRegistration(accepted = true, appRegistered = true, registerInFlight = true))
        assertFalse(shouldRetryStalledRegistration(accepted = false, appRegistered = false, registerInFlight = false))
    }

    @Test
    fun `a callback from an older proxy is ignored`() {
        assertTrue(shouldIgnoreProxyCallback(currentGeneration = 2, callbackGeneration = 1))
        assertFalse(shouldIgnoreProxyCallback(currentGeneration = 2, callbackGeneration = 2))
    }

    @Test
    fun `a stopped manager never self-heals its HID proxy`() {
        // stop() closes the proxy, which fires onServiceDisconnected; without this guard the
        // 3 s self-heal re-registers the HID device and the master switch turns itself back on.
        assertFalse(shouldSelfHealProxy(stopped = true, bluetoothEnabled = true))
        assertFalse(shouldSelfHealProxy(stopped = true, bluetoothEnabled = false))
        assertTrue(shouldSelfHealProxy(stopped = false, bluetoothEnabled = true))
        assertFalse(shouldSelfHealProxy(stopped = false, bluetoothEnabled = false))
    }
}
