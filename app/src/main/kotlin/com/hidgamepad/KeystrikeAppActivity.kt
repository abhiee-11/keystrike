package com.hidgamepad

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hidgamepad.payload.PayloadScript

/**
 * Keystrike-only app: a Bluetooth HID keyboard script runner.
 *
 * No gamepad, no mouse, no controller screens - just the script editor, host connection, and
 * the HID on/off switch. It reuses the same HID stack as the full controller app but ships as
 * its own installable app (different applicationId).
 */
class KeystrikeAppActivity : ComponentActivity() {

    private lateinit var manager: HidGamepadManager
    private var permissionsGranted by mutableStateOf(false)
    private var hidEnabled by mutableStateOf(true)

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            val granted = BLUETOOTH_PERMISSIONS.all { grants[it] == true }
            permissionsGranted = granted
            if (granted) ensureHidService()
        }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
                if (state == BluetoothAdapter.STATE_ON) ensureHidService()
            }
        }
    }
    private var receiverRegistered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        manager = HidRuntime.get(this)

        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        hidEnabled = prefs.getBoolean(KEY_HID_ENABLED, true)
        permissionsGranted = hasRequiredPermissions()

        val missing = BLUETOOTH_PERMISSIONS.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }.toTypedArray()
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing)
        } else {
            ensureHidService()
        }

        setContent {
            PayloadScreen(
                manager = manager,
                initialScript = prefs.getString(KEY_SCRIPT, null) ?: PayloadScript.DEFAULT,
                initialDryRun = prefs.getBoolean(KEY_DRY_RUN, false),
                initialLogBytes = prefs.getBoolean(KEY_LOG_BYTES, false),
                onScriptChange = { prefs.edit().putString(KEY_SCRIPT, it).apply() },
                onDryRunChange = { prefs.edit().putBoolean(KEY_DRY_RUN, it).apply() },
                onLogBytesChange = { prefs.edit().putBoolean(KEY_LOG_BYTES, it).apply() },
                onClose = { finish() },
                hidEnabled = hidEnabled,
                onHidEnabledChange = { updateHidEnabled(it) },
            )
        }
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            registerReceiver(bluetoothReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
            receiverRegistered = true
        }
    }

    override fun onStop() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(bluetoothReceiver) }
            receiverRegistered = false
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        val granted = hasRequiredPermissions()
        permissionsGranted = granted
        if (!shouldRunHidService(hidEnabled, granted)) {
            manager.stop()
        } else {
            ensureHidService()
        }
    }

    override fun onDestroy() {
        runCatching { HidRuntime.manager?.updateKeyboard(KeyboardState()) }
        super.onDestroy()
    }

    private fun hasRequiredPermissions(): Boolean = BLUETOOTH_PERMISSIONS.all {
        checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureHidService() {
        hidEnabled = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_HID_ENABLED, true)
        if (!shouldRunHidService(hidEnabled, permissionsGranted)) {
            Log.i(TAG, "Keystrike: HID off or no permission - not starting")
            return
        }
        val intent = Intent(this, HidControllerService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        manager.start()
    }

    private fun updateHidEnabled(enabled: Boolean) {
        if (hidEnabled == enabled) return
        hidEnabled = enabled
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_HID_ENABLED, enabled).apply()
        if (enabled) {
            if (permissionsGranted) ensureHidService()
        } else {
            manager.releaseAllInputs()
            manager.stop()
            stopService(Intent(this, HidControllerService::class.java))
        }
    }

    private companion object {
        const val TAG = "Keystrike"
        const val PREFS = "payload"
        const val KEY_SCRIPT = "script"
        const val KEY_DRY_RUN = "dry_run"
        const val KEY_LOG_BYTES = "log_bytes"
        const val KEY_HID_ENABLED = "hid_enabled"

        val BLUETOOTH_PERMISSIONS: Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
            } else {
                arrayOf(Manifest.permission.BLUETOOTH, Manifest.permission.BLUETOOTH_ADMIN)
            }
    }
}
