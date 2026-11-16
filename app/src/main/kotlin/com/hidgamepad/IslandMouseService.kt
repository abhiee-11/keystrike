package com.hidgamepad

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color.Companion.Black
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp

/**
 * Hosts the floating island: one [ComposeView] added to [WindowManager] as a
 * `TYPE_APPLICATION_OVERLAY` window. The window is pill-sized while collapsed, which is what
 * lets every touch outside it reach the app underneath — there is no full-screen interceptor.
 */
class IslandMouseService : Service() {

    companion object {
        private const val TAG = "HidGamepad"
        private const val CHANNEL_ID = "island_mouse"
        private const val NOTIFICATION_ID = 8

        const val ACTION_SHOW = "com.hidgamepad.action.ISLAND_SHOW"
        const val ACTION_HIDE = "com.hidgamepad.action.ISLAND_HIDE"
        const val ACTION_TURN_OFF = "com.hidgamepad.action.ISLAND_TURN_OFF"

        private const val PREFS = "hid_gamepad"
        const val KEY_ON = "island_mouse_on"

        fun start(context: Context) {
            val intent = Intent(context, IslandMouseService::class.java).setAction(ACTION_SHOW)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, IslandMouseService::class.java))
        }
    }

    private var view: ComposeView? = null
    private var owner: OverlayLifecycleOwner? = null
    private lateinit var windowManager: WindowManager

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TURN_OFF -> {
                setOverlayPref(false)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_HIDE -> hideOverlay()
            else -> showOverlay()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }

    private fun showOverlay() {
        if (view != null) return
        if (!Settings.canDrawOverlays(this)) {
            // Without the permission there is nothing honest to show, and a service that stays
            // alive pretending otherwise would leave the Settings switch lying.
            Log.w(TAG, "island: overlay permission missing — stopping")
            setOverlayPref(false)
            stopSelf()
            return
        }
        val lifecycleOwner = OverlayLifecycleOwner()
        val composeView = ComposeView(this).apply {
            installOverlayOwner(lifecycleOwner)
            setContent { CollapsedPill() }
        }
        windowManager.addView(composeView, pillLayoutParams())
        owner = lifecycleOwner
        view = composeView
    }

    private fun hideOverlay() = removeOverlay()

    private fun removeOverlay() {
        view?.let { existing ->
            runCatching { windowManager.removeView(existing) }
                .onFailure { Log.w(TAG, "island: view was already detached", it) }
        }
        view = null
        owner?.dispose()
        owner = null
    }

    private fun pillLayoutParams(): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            dp(104),
            dp(34),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = statusBarHeight() + dp(8)
        }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun setOverlayPref(on: Boolean) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Island Mouse",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps the floating touchpad pill on screen"
                setShowBadge(false)
                lightColor = Color.BLACK
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val turnOff = PendingIntent.getService(
            this,
            1,
            Intent(this, IslandMouseService::class.java).setAction(ACTION_TURN_OFF),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle("Island Mouse is on")
            .setContentText("Tap the pill to open the touchpad")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Turn off", turnOff).build())
            .build()
    }
}

/** Task 6 placeholder: a plain black pill. Task 7 replaces this with state colours. */
@androidx.compose.runtime.Composable
private fun CollapsedPill() {
    Box(
        Modifier
            .fillMaxSize()
            .background(Black, RoundedCornerShape(percent = 50)),
    )
}
