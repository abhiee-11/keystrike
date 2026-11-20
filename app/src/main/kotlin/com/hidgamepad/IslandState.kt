package com.hidgamepad

import com.hidgamepad.HidGamepadManager.Status

/**
 * What the pill is allowed to claim. Red means "you can still fix this" (setup or Bluetooth off);
 * a phone that cannot do HID at all gets its own terminal grey phase rather than a red that never
 * ends.
 */
enum class IslandPhase { CONNECTED, SETUP_NEEDED, BLUETOOTH_OFF, UNSUPPORTED }

fun islandPhase(status: Status): IslandPhase = when (status) {
    is Status.Connected -> IslandPhase.CONNECTED
    Status.BluetoothOff -> IslandPhase.BLUETOOTH_OFF
    Status.Unsupported -> IslandPhase.UNSUPPORTED
    Status.Registered,
    Status.Unregistered,
    is Status.Connecting,
    is Status.ConnectFailed,
    is Status.ConnectTimedOut,
    -> IslandPhase.SETUP_NEEDED
}

/** The setup steps, in the order they are shown. */
enum class IslandStep { BLUETOOTH, HID, HOST }

/**
 * Only the steps that are actually missing, in order. [permissionGranted] does not change the
 * list: it changes what the HID step *does* (enable it here, or open the app for the runtime
 * grant), so the user is never told HID was enabled when it was not.
 */
fun islandSteps(status: Status, permissionGranted: Boolean): List<IslandStep> = when (status) {
    Status.BluetoothOff -> listOf(IslandStep.BLUETOOTH)
    Status.Unsupported -> emptyList()
    Status.Unregistered -> listOf(IslandStep.HID)
    Status.Registered,
    is Status.Connecting,
    is Status.ConnectFailed,
    is Status.ConnectTimedOut,
    -> listOf(IslandStep.HOST)
    is Status.Connected -> emptyList()
}

/** Eight seconds without a touch collapses the panel back to the pill. */
const val ISLAND_IDLE_COLLAPSE_MILLIS = 8_000L

fun islandCollapses(idleMillis: Long): Boolean = idleMillis >= ISLAND_IDLE_COLLAPSE_MILLIS
