package com.hidgamepad

import android.bluetooth.BluetoothDevice

/**
 * Bonded devices filtered to plausible HID hosts (Computer/Phone major classes), falling back to
 * the full list when none match.
 *
 * Shared by the controller's Devices sheet and the Payload host picker so both offer the same
 * hosts: a bonded headset or speaker cannot be a HID host, and listing it just invites a failed
 * connect.
 */
internal fun plausibleHosts(devices: List<BluetoothDevice>): List<BluetoothDevice> {
    val plausible = devices.filter { device ->
        try {
            val majorClass = device.bluetoothClass?.majorDeviceClass
            majorClass == android.bluetooth.BluetoothClass.Device.Major.COMPUTER ||
                majorClass == android.bluetooth.BluetoothClass.Device.Major.PHONE
        } catch (_: SecurityException) {
            true // If we cannot read the class, include it rather than hide a host.
        }
    }
    return plausible.ifEmpty { devices }
}
