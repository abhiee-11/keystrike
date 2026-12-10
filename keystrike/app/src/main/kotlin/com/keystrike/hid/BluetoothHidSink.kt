package com.keystrike.hid

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors

/**
 * Real Bluetooth HID sink (keyboard + mouse). Requires BLUETOOTH_CONNECT/ADVERTISE on API 31+.
 * This is the Android-backed implementation of HidSink; dry-run uses RecordingSink.
 */
class BluetoothHidSink(private val context: Context) : HidSink {
    private val tag = "KeystrikeHid"
    private val executor = Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val adapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    @Volatile private var hidDevice: BluetoothHidDevice? = null
    @Volatile private var host: BluetoothDevice? = null
    @Volatile private var appRegistered = false

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            appRegistered = registered
            Log.i(tag, "app registered=$registered")
            if (registered) {
                val target = host
                if (target != null) connectToDevice(target)
            } else {
                _state.value = ConnectionState.Disconnected
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            if (device == null) return
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    host = device
                    _state.value = ConnectionState.Connected(device.name ?: device.address)
                    Log.i(tag, "connected to ${device.address}")
                }
                BluetoothProfile.STATE_CONNECTING -> _state.value = ConnectionState.Connecting
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (host?.address == device.address) _state.value = ConnectionState.Disconnected
                    Log.i(tag, "disconnected ${device.address}")
                }
            }
        }
    }

    override suspend fun connect(device: HostDevice): Result<Unit> {
        val a = adapter ?: return Result.failure(IllegalStateException("Bluetooth not supported"))
        if (!a.isEnabled) return Result.failure(IllegalStateException("Bluetooth is off"))
        val target = try { a.getRemoteDevice(device.address) } catch (e: Exception) {
            return Result.failure(e)
        }
        host = target
        _state.value = ConnectionState.Connecting
        return try {
            ensureRegistered()
            connectToDevice(target)
            Result.success(Unit)
        } catch (e: SecurityException) {
            _state.value = ConnectionState.Error("Bluetooth permission denied")
            Result.failure(e)
        } catch (e: Exception) {
            _state.value = ConnectionState.Error(e.message ?: "Connect failed")
            Result.failure(e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun ensureRegistered() {
        if (hidDevice != null && appRegistered) return
        val a = adapter ?: throw IllegalStateException("No adapter")
        if (hidDevice == null) {
            val latch = java.util.concurrent.CountDownLatch(1)
            val listener = object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
                    hidDevice = proxy as? BluetoothHidDevice
                    latch.countDown()
                }
                override fun onServiceDisconnected(profile: Int) { hidDevice = null }
            }
            val ok = a.getProfileProxy(context, listener, BluetoothProfile.HID_DEVICE)
            if (!ok) throw IllegalStateException("HID Device profile not supported on this device")
            latch.await(3, java.util.concurrent.TimeUnit.SECONDS)
        }
        val d = hidDevice ?: throw IllegalStateException("HID proxy unavailable")
        if (!appRegistered) {
            val sdp = BluetoothHidDeviceAppSdpSettings(
                "KEYSTRIKE",
                "KEYSTRIKE HID Keyboard",
                "Cloudflare",
                BluetoothHidDevice.SUBCLASS1_COMBO,
                descriptor(),
            )
            val registered = if (Build.VERSION.SDK_INT >= 33) {
                d.registerApp(sdp, null, null, executor, callback)
            } else {
                @Suppress("DEPRECATION")
                d.registerApp(sdp, null, null, executor, callback)
            }
            Log.i(tag, "registerApp returned=$registered")
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectToDevice(device: BluetoothDevice) {
        val d = hidDevice ?: return
        try { d.connect(device) } catch (e: Exception) { Log.w(tag, "connect failed", e) }
    }

    @SuppressLint("MissingPermission")
    override suspend fun send(report: HidReport): Result<Unit> {
        val d = hidDevice ?: return Result.failure(IllegalStateException("HID not ready"))
        val h = host ?: return Result.failure(IllegalStateException("No host connected"))
        val id = when (report.kind) {
            ReportKind.KEYBOARD -> 1
            ReportKind.MOUSE -> 2
            ReportKind.CONSUMER -> return Result.failure(
                IllegalStateException("Consumer-control reports are not exposed by this HID descriptor")
            )
        }
        return try {
            val ok = d.sendReport(h, id, report.bytes)
            if (ok) Result.success(Unit) else Result.failure(IllegalStateException("sendReport returned false"))
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun releaseAll() {
        val d = hidDevice ?: return
        val h = host ?: return
        try {
            d.sendReport(h, 1, ByteArray(8)) // keyboard all up
            d.sendReport(h, 2, byteArrayOf(0, 0, 0, 0)) // mouse all up
        } catch (_: Exception) {}
    }

    @SuppressLint("MissingPermission")
    override suspend fun disconnect() {
        val d = hidDevice
        val h = host
        if (d != null && h != null) try { d.disconnect(h) } catch (_: Exception) {}
        host = null
        _state.value = ConnectionState.Disconnected
    }

    companion object {
        fun descriptor(): ByteArray = byteArrayOf(
            0x05.toByte(), 0x01.toByte(), // Usage Page (Generic Desktop)
            0x09.toByte(), 0x06.toByte(), // Usage (Keyboard)
            0xA1.toByte(), 0x01.toByte(), // Collection (Application)
            0x85.toByte(), 0x01.toByte(), // Report ID (1)
            0x05.toByte(), 0x07.toByte(), // Usage Page (Key Codes)
            0x19.toByte(), 0xE0.toByte(), // Usage Minimum (224)
            0x29.toByte(), 0xE7.toByte(), // Usage Maximum (231)
            0x15.toByte(), 0x00.toByte(), // Logical Minimum (0)
            0x25.toByte(), 0x01.toByte(), // Logical Maximum (1)
            0x75.toByte(), 0x01.toByte(), // Report Size (1)
            0x95.toByte(), 0x08.toByte(), // Report Count (8)
            0x81.toByte(), 0x02.toByte(), // Input (Data, Variable, Absolute) - Modifier
            0x95.toByte(), 0x01.toByte(), // Report Count (1)
            0x75.toByte(), 0x08.toByte(), // Report Size (8)
            0x81.toByte(), 0x01.toByte(), // Input (Constant) - Reserved
            0x95.toByte(), 0x06.toByte(), // Report Count (6)
            0x75.toByte(), 0x08.toByte(), // Report Size (8)
            0x15.toByte(), 0x00.toByte(), // Logical Minimum (0)
            0x25.toByte(), 0x65.toByte(), // Logical Maximum (101)
            0x05.toByte(), 0x07.toByte(), // Usage Page (Key Codes)
            0x19.toByte(), 0x00.toByte(), // Usage Minimum (0)
            0x29.toByte(), 0x65.toByte(), // Usage Maximum (101)
            0x81.toByte(), 0x00.toByte(), // Input (Data, Array)
            0xC0.toByte(),               // End Collection

            0x05.toByte(), 0x01.toByte(), // Usage Page (Generic Desktop)
            0x09.toByte(), 0x02.toByte(), // Usage (Mouse)
            0xA1.toByte(), 0x01.toByte(), // Collection (Application)
            0x85.toByte(), 0x02.toByte(), // Report ID (2)
            0x09.toByte(), 0x01.toByte(), // Usage (Pointer)
            0xA1.toByte(), 0x00.toByte(), // Collection (Physical)
            0x05.toByte(), 0x09.toByte(), // Usage Page (Buttons)
            0x19.toByte(), 0x01.toByte(), // Usage Minimum (1)
            0x29.toByte(), 0x03.toByte(), // Usage Maximum (3)
            0x15.toByte(), 0x00.toByte(), // Logical Minimum (0)
            0x25.toByte(), 0x01.toByte(), // Logical Maximum (1)
            0x95.toByte(), 0x03.toByte(), // Report Count (3)
            0x75.toByte(), 0x01.toByte(), // Report Size (1)
            0x81.toByte(), 0x02.toByte(), // Input (Data, Variable, Absolute)
            0x95.toByte(), 0x01.toByte(), // Report Count (1)
            0x75.toByte(), 0x05.toByte(), // Report Size (5)
            0x81.toByte(), 0x01.toByte(), // Input (Constant)
            0x05.toByte(), 0x01.toByte(), // Usage Page (Generic Desktop)
            0x09.toByte(), 0x30.toByte(), // Usage (X)
            0x09.toByte(), 0x31.toByte(), // Usage (Y)
            0x09.toByte(), 0x38.toByte(), // Usage (Wheel)
            0x15.toByte(), 0x81.toByte(), // Logical Minimum (-127)
            0x25.toByte(), 0x7F.toByte(), // Logical Maximum (127)
            0x75.toByte(), 0x08.toByte(), // Report Size (8)
            0x95.toByte(), 0x03.toByte(), // Report Count (3)
            0x81.toByte(), 0x06.toByte(), // Input (Data, Variable, Relative)
            0xC0.toByte(),               // End Collection
            0xC0.toByte(),               // End Collection
        )
    }
}
