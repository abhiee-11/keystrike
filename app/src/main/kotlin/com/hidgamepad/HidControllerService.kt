package com.hidgamepad

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Notification copy follows the real registration state. The fallback notification shown
 * before the registration callback must not claim the controller is active and registered.
 */
fun foregroundCopy(registered: Boolean): Pair<String, String> = if (registered) {
    "HID Controller active" to "Bluetooth HID controller is registered"
} else {
    "HID Controller starting" to "Waiting for the Bluetooth controller"
}

/** The action carried by the notification's Turn off button. */
const val ACTION_TURN_OFF = "com.hidgamepad.action.HID_TURN_OFF"

/** Only the exact Turn off action may stop HID from the notification. */
fun isHidTurnOffAction(action: String?): Boolean = action == ACTION_TURN_OFF

/**
 * Keeps the HID registration alive across activity backgrounding.
 *
 * Android documents that a HID Device app can be unregistered when it leaves the foreground.
 * Running this foreground service (type connectedDevice) is therefore part of the controller
 * contract, not a convenience wrapper. The service holds the same HidGamepadManager instance
 * the activity uses.
 */
class HidControllerService : Service() {

    private companion object {
        const val TAG = "HidGamepad"
        const val CHANNEL_ID = "hid_controller"
        const val NOTIFICATION_ID = 7

        /**
         * The platform kills a service that was started with startForegroundService if it does
         * not call startForeground within ~5 s. This fallback fires just before that deadline
         * if the registration callback has not arrived; its copy says "starting", not "active",
         * and it is replaced as soon as the real registration state is known.
         */
        const val FOREGROUND_FALLBACK_MS = 4_000L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var foregroundShown = false

    private val foregroundFallback = Runnable {
        showForeground(HidRuntime.get(this@HidControllerService).isRegistered)
    }

    /**
     * The activity receiver only exists while the UI exists. Without this service-level
     * receiver, turning Bluetooth off and back on while the app is closed leaves the HID
     * manager sitting in BluetoothOff with nothing to wake it.
     */
    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
            Log.i(TAG, "service: adapter state changed to $state")
            if (state == BluetoothAdapter.STATE_ON) {
                Log.i(TAG, "service: Bluetooth is on — restarting HID registration")
                HidRuntime.get(this@HidControllerService).start()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "service: onCreate — starting HID runtime")
        val runtime = HidRuntime.get(this)
        runtime.onRegistrationChanged = { registered ->
            showForeground(registered)
        }
        runtime.onHidDeviceUnsupported = {
            Log.w(TAG, "service: Bluetooth HID Device is unsupported; stopping service")
            stopSelf()
        }
        // The widget's LED must follow the real host connection even when the app UI is closed.
        // The service already owns the registration, so it is the right place to publish changes.
        widgetScope.launch {
            runtime.status
                .map { it is HidGamepadManager.Status.Connected }
                .distinctUntilChanged()
                .collect { connected ->
                    getSharedPreferences("hid_gamepad", MODE_PRIVATE).edit()
                        .putBoolean(IslandWidgetProvider.KEY_HID_CONNECTED, connected).apply()
                    IslandWidgetProvider.updateAll(this@HidControllerService)
                }
        }
        runtime.start()
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(bluetoothStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(bluetoothStateReceiver, filter)
        }
        createNotificationChannel()
        // Show the accurate notification immediately when registration is already up; otherwise
        // the timed fallback shows neutral "starting" copy until the callback arrives.
        if (runtime.isRegistered) showForeground(registered = true)
        mainHandler.postDelayed(foregroundFallback, FOREGROUND_FALLBACK_MS)
    }

    private fun showForeground(registered: Boolean) {
        mainHandler.removeCallbacks(foregroundFallback)
        val notification = buildNotification(registered)
        if (foregroundShown) {
            // The timed fallback may have shown the neutral copy before the callback arrived.
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
            return
        }
        foregroundShown = true
        Log.i(TAG, "service: showing the persistent notification (registered=$registered)")
        startForeground(NOTIFICATION_ID, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "service: onStartCommand")
        if (isHidTurnOffAction(intent?.action)) {
            Log.i(TAG, "service: notification Turn off — stopping HID")
            getSharedPreferences("hid_gamepad", MODE_PRIVATE)
                .edit().putBoolean("hid_enabled", false).apply()
            HidRuntime.get(this).stop()
            stopSelf()
            return START_NOT_STICKY
        }
        HidRuntime.get(this).start()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        Log.i(TAG, "service: onDestroy — unregistering HID runtime")
        mainHandler.removeCallbacks(foregroundFallback)
        widgetScope.cancel()
        getSharedPreferences("hid_gamepad", MODE_PRIVATE).edit()
            .putBoolean(IslandWidgetProvider.KEY_HID_CONNECTED, false).apply()
        IslandWidgetProvider.updateAll(this)
        HidRuntime.get(this).onRegistrationChanged = null
        HidRuntime.get(this).onHidDeviceUnsupported = null
        try {
            unregisterReceiver(bluetoothStateReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was never registered (create failed early); nothing to release.
        }
        if (foregroundShown) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foregroundShown = false
        }
        HidRuntime.stop()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "HID controller",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps the Bluetooth HID controller registered"
                setShowBadge(false)
                lightColor = Color.BLUE
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(registered: Boolean): Notification {
        val pendingIntent = Intent(this, MainActivity::class.java).let {
            android.app.PendingIntent.getActivity(
                this,
                0,
                it,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val turnOff = android.app.PendingIntent.getService(
            this,
            2,
            Intent(this, HidControllerService::class.java).setAction(ACTION_TURN_OFF),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val (title, text) = foregroundCopy(registered)
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .addAction(Notification.Action.Builder(null, "Turn off", turnOff).build())
            .build()
    }
}

/** Process-wide holder for the single HidGamepadManager instance. */
object HidRuntime {
    @Volatile
    var manager: HidGamepadManager? = null
        private set

    fun get(context: Context): HidGamepadManager {
        val existing = manager
        if (existing != null) return existing
        synchronized(this) {
            val again = manager
            if (again != null) return again
            val created = HidGamepadManager(context.applicationContext)
            manager = created
            return created
        }
    }

    /**
     * Stops the manager but keeps the instance alive.
     *
     * The activity's Compose UI collects [HidGamepadManager.status] and
     * [HidGamepadManager.pairedProfile]; discarding the instance would leave the UI bound to a
     * dead manager's flows after an off→on cycle. The manager is fully restartable, so the
     * same instance is reused when HID is switched back on.
     */
    fun stop() {
        synchronized(this) {
            manager?.stop()
        }
    }
}
