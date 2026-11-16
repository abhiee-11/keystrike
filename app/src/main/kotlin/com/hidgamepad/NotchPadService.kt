package com.hidgamepad

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.DisplayCutout
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView

/**
 * Hosts the floating NotchPad: one [ComposeView] added to [WindowManager] as a
 * `TYPE_APPLICATION_OVERLAY` window. The window is pill-sized while collapsed — anchored to the
 * camera cutout — which is what lets every touch outside it reach the app underneath. There is
 * no full-screen interceptor anywhere in this class.
 */
class NotchPadService : Service() {

    companion object {
        private const val TAG = "HidGamepad"
        private const val CHANNEL_ID = "notchpad"
        private const val NOTIFICATION_ID = 8

        const val ACTION_SHOW = "com.hidgamepad.action.NOTCHPAD_SHOW"
        const val ACTION_HIDE = "com.hidgamepad.action.NOTCHPAD_HIDE"
        const val ACTION_TURN_OFF = "com.hidgamepad.action.NOTCHPAD_TURN_OFF"

        private const val PREFS = "hid_gamepad"
        const val KEY_ON = "island_mouse_on"

        fun start(context: Context) {
            val intent = Intent(context, NotchPadService::class.java).setAction(ACTION_SHOW)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, NotchPadService::class.java))
        }
    }

    private var view: ComposeView? = null
    private var owner: OverlayLifecycleOwner? = null
    private lateinit var windowManager: WindowManager

    /** The cutout we anchor to, and the status-bar inset used for the expanded panel. */
    private var hole: IslandHole? = null
    private var statusBarInset = 0

    /** The geometry Compose draws against; updated whenever insets or rotation change. */
    private val placement = mutableStateOf(IslandPlacement(0, 0, 0, 0, 0))

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        statusBarInset = statusBarHeight()
        hole = cutoutHole(currentCutout())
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
            ACTION_HIDE -> removeOverlay()
            else -> showOverlay()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Rotation moves the cutout to another edge; re-derive it rather than trusting the old.
        statusBarInset = statusBarHeight()
        hole = cutoutHole(currentCutout()) ?: hole
        applyPlacement()
    }

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }

    private fun showOverlay() {
        if (view != null) return
        if (!Settings.canDrawOverlays(this)) {
            // Without the permission there is nothing honest to show, and a service that stays
            // alive pretending otherwise would leave the Settings switch lying.
            Log.w(TAG, "notchpad: overlay permission missing — stopping")
            setOverlayPref(false)
            stopSelf()
            return
        }
        val lifecycleOwner = OverlayLifecycleOwner()
        val status = HidRuntime.get(applicationContext).status
        val composeView = ComposeView(this).apply {
            installOverlayOwner(lifecycleOwner)
            setOnApplyWindowInsetsListener { _, insets ->
                // The insets callback is the authority on the cutout: it knows the rotation the
                // window actually has, not the one we guessed at construction time.
                statusBarInset = statusBarFrom(insets)
                cutoutHole(cutoutFrom(insets))?.let { hole = it }
                applyPlacement()
                insets
            }
            setContent {
                val current by status.collectAsState()
                val place = placement.value
                IslandPill(
                    phase = islandPhase(current),
                    dotStart = place.dotStart,
                    onClick = {},
                )
            }
        }
        windowManager.addView(composeView, windowParams())
        owner = lifecycleOwner
        view = composeView
        composeView.requestApplyInsets()
    }

    private fun removeOverlay() {
        view?.let { existing ->
            runCatching { windowManager.removeView(existing) }
                .onFailure { Log.w(TAG, "notchpad: view was already detached", it) }
        }
        view = null
        owner?.dispose()
        owner = null
    }

    private fun applyPlacement() {
        val existing = view ?: return
        runCatching { windowManager.updateViewLayout(existing, windowParams()) }
            .onFailure { Log.w(TAG, "notchpad: could not reposition the window", it) }
    }

    private fun windowParams(): WindowManager.LayoutParams {
        val place = islandPlacement(
            cutout = hole,
            screenWidth = screenWidth(),
            screenHeight = screenHeight(),
            statusBarInset = statusBarInset,
            density = resources.displayMetrics.density,
        )
        placement.value = place
        return WindowManager.LayoutParams(
            place.width,
            place.height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = place.x
            y = place.y
            // Allowed to draw into the cutout area, so the pill can sit on the camera hole
            // instead of being shoved below it by the window manager.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun screenWidth(): Int = screenSize().x

    private fun screenHeight(): Int = screenSize().y

    private fun screenSize(): Point {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            return Point(bounds.width(), bounds.height())
        }
        val point = Point()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealSize(point)
        return point
    }

    private fun currentCutout(): DisplayCutout? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            windowManager.currentWindowMetrics.windowInsets.displayCutout
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
            @Suppress("DEPRECATION") windowManager.defaultDisplay.cutout
        else -> null
    }

    private fun cutoutHole(cutout: DisplayCutout?): IslandHole? =
        cutout?.boundingRects?.maxByOrNull { it.width() * it.height() }?.let {
            IslandHole(it.left, it.top, it.right, it.bottom)
        }

    @Suppress("DEPRECATION")
    private fun cutoutFrom(insets: WindowInsets): DisplayCutout? = insets.displayCutout

    private fun statusBarFrom(insets: WindowInsets): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            insets.getInsets(WindowInsets.Type.statusBars()).top
        } else {
            @Suppress("DEPRECATION") insets.systemWindowInsetTop
        }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else 0
    }

    private fun setOverlayPref(on: Boolean) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "NotchPad",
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
            Intent(this, NotchPadService::class.java).setAction(ACTION_TURN_OFF),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle("NotchPad is on")
            .setContentText("Tap the pill to open the touchpad")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Turn off", turnOff).build())
            .build()
    }
}
