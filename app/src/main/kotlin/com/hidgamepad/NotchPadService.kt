package com.hidgamepad

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
        const val ACTION_ACTIVITY_VISIBLE = "com.hidgamepad.action.NOTCHPAD_ACTIVITY_VISIBLE"
        const val ACTION_ACTIVITY_HIDDEN = "com.hidgamepad.action.NOTCHPAD_ACTIVITY_HIDDEN"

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

    private var view: android.view.View? = null
    private var owner: OverlayLifecycleOwner? = null
    private lateinit var windowManager: WindowManager

    /** The cutout we anchor to, and the status-bar inset used for the expanded panel. */
    private var hole: IslandHole? = null
    private var statusBarInset = 0

    /** The geometry Compose draws against; updated whenever insets or rotation change. */
    private val placement = mutableStateOf(IslandPlacement(0, 0, 0, 0, 0))

    /** Collapsed pill or expanded panel. The window changes size; it is never re-added. */
    private val expanded = mutableStateOf(false)

    /** The controller activity is in front: the pill hides (service stays alive). */
    private var activityVisible = false

    /** The user's custom resting spot, when they have asked for one; null = anchor to the cutout. */
    private val pillCustom = mutableStateOf<PillCustomization?>(null)

    /** Live pickup of the customization prefs, so dragging a slider moves the pill immediately. */
    private val prefsListener =
        android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> reloadPillCustom() }

    private fun reloadPillCustom() {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        pillCustom.value = if (prefs.getBoolean("pill_custom_on", false)) {
            pillCustomizationFromStorage(
                anchor = prefs.getString("pill_anchor", null),
                widthDp = readFloatPref(prefs, "pill_width_dp", 72f),
                heightDp = readFloatPref(prefs, "pill_height_dp", 26f),
                offsetYDp = readFloatPref(prefs, "pill_offset_y_dp", 0f),
            )
        } else {
            null
        }
        applyPlacement()
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        statusBarInset = statusBarHeight()
        hole = cutoutHole(currentCutout())
        // Record even while the pill is hidden over our own app: the Settings preview needs the
        // real screen from the moment the service starts, not only once the pill is drawn.
        NotchPadGeometry.record(
            screenWidth = screenWidth(),
            screenHeight = screenHeight(),
            statusBarInset = statusBarInset,
            density = resources.displayMetrics.density,
            hole = hole,
        )
        reloadPillCustom()
        getSharedPreferences(PREFS, MODE_PRIVATE).registerOnSharedPreferenceChangeListener(prefsListener)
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
            ACTION_ACTIVITY_VISIBLE -> {
                activityVisible = true
                collapse()
                removeOverlay()
            }
            ACTION_ACTIVITY_HIDDEN -> {
                activityVisible = false
                showOverlay()
            }
            else -> showOverlay()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Rotation moves the cutout to another edge — or turns the screen landscape, where the
        // pill must vanish. Re-derive everything rather than trusting the old.
        statusBarInset = statusBarHeight()
        hole = cutoutHole(currentCutout()) ?: hole
        syncOverlay()
    }

    override fun onDestroy() {
        getSharedPreferences(PREFS, MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefsListener)
        removeOverlay()
        super.onDestroy()
    }

    /** The system detaches our window when the overlay permission is revoked. Clear the stale
     *  handles then; otherwise a later re-grant sees `view != null` and never draws the pill. */
    private val detachListener = object : android.view.View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: android.view.View) = Unit
        override fun onViewDetachedFromWindow(v: android.view.View) {
            if (view !== v) return
            view = null
            owner?.dispose()
            owner = null
        }
    }

    private fun showOverlay() {
        if (view?.isAttachedToWindow == true || activityVisible) return
        if (view != null) {
            // A detached view from a revoked permission is not reusable; drop it before adding.
            owner?.dispose()
            owner = null
            view = null
        }
        if (!islandVisibleOn(screenWidth(), screenHeight())) return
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
        // FLAG_WATCH_OUTSIDE_TOUCH (set in windowParams) delivers ACTION_OUTSIDE here when a
        // touch lands outside the window: an expanded panel collapses on it, and the touch
        // itself still reaches the app underneath. Compose never sees ACTION_OUTSIDE, so the
        // wrapper catches it before dispatch.
        val composeView = object : android.widget.FrameLayout(this) {
            override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
                if (event.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE && expanded.value) {
                    collapse()
                }
                return super.dispatchTouchEvent(event)
            }
        }.apply {
            addOnAttachStateChangeListener(detachListener)
            // The owners must be on the window root (this wrapper), not the inner ComposeView:
            // Compose resolves its window recomposer from the root of the attached view tree.
            installOverlayOwner(lifecycleOwner)
            addView(ComposeView(this@NotchPadService).apply {
            setOnApplyWindowInsetsListener { _, insets ->
                // The insets callback is the authority on the cutout: it knows the rotation the
                // window actually has, not the one we guessed at construction time. It is also
                // the only source that exists on Android 9, where neither WindowMetrics nor
                // Display.getCutout() can report a hole.
                statusBarInset = statusBarFrom(insets)
                bestCutoutHole(cutoutHole(cutoutFrom(insets)), hole)?.let { hole = it }
                syncOverlay()
                insets
            }
            setContent {
                val current by status.collectAsState()
                val isExpanded by expanded
                if (isExpanded) {
                    IslandPanel(
                        status = current,
                        permissionGranted = Settings.canDrawOverlays(this@NotchPadService),
                        onStep = { step -> runStep(step) },
                        onCollapse = { collapse() },
                        onConnect = { device -> runCatching { HidRuntime.get(applicationContext).connect(device) } },
                        bondedDevices = { HidRuntime.get(applicationContext).bondedDevices() },
                        onMouseState = { state -> HidRuntime.get(applicationContext).sendMouse(state) },
                        onKeyboardState = { state -> HidRuntime.get(applicationContext).updateKeyboard(state) },
                        onConsumerState = { state -> HidRuntime.get(applicationContext).sendConsumer(state) },
                        onReleaseAllInputs = { HidRuntime.get(applicationContext).releaseAllInputs() },
                        onOpenApp = { openApp() },
                    )
                } else {
                    val place = placement.value
                    IslandPill(
                        phase = islandPhase(current),
                        dotStart = place.dotStart,
                        pillHeight = place.height,
                        onClick = { expand() },
                    )
                }
            }
            })
        }
        windowManager.addView(composeView, windowParams())
        owner = lifecycleOwner
        view = composeView
        composeView.requestApplyInsets()
    }

    private fun removeOverlay() {
        val existing = view ?: return
        val oldOwner = owner
        // Clear the fields first so the detach listener sees a different view and does not
        // dispose the owner twice while we remove it ourselves.
        view = null
        owner = null
        runCatching { windowManager.removeView(existing) }
            .onFailure { Log.w(TAG, "notchpad: view was already detached", it) }
        oldOwner?.dispose()
    }

    /** Tap on the pill: the same window grows into the panel — it is never re-added. */
    private fun expand() {
        if (!expanded.value) {
            expanded.value = true
            applyPlacement()
        }
    }

    /** Handle swipe or eight idle seconds: back to the pill, and let go of everything held. */
    private fun collapse() {
        if (expanded.value) {
            expanded.value = false
            HidRuntime.get(applicationContext).releaseAllInputs()
            applyPlacement()
        }
    }

    /** One wizard row tapped. Each step does the real thing or hands over to the app. */
    private fun runStep(step: IslandStep) {
        when (step) {
            IslandStep.BLUETOOTH -> turnBluetoothOn()
            IslandStep.HID -> enableHidFromPanel()
            IslandStep.HOST -> openApp()
        }
    }

    /**
     * The wizard never fakes enabling. Up to Android 11 the adapter can be asked directly; from
     * Android 12 BLUETOOTH_ADMIN is no longer granted and `enable()` is a no-op, so the user is
     * sent to system Bluetooth settings instead — never left on a step that cannot work.
     */
    private fun turnBluetoothOn() {
        if (!canEnableBluetoothDirectly(Build.VERSION.SDK_INT)) {
            openBluetoothSettings()
            return
        }
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_ADMIN) != PackageManager.PERMISSION_GRANTED) {
            openBluetoothSettings()
            return
        }
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) {
            openApp()
        } else {
            @Suppress("DEPRECATION")
            runCatching { adapter.enable() }.onFailure { openBluetoothSettings() }
        }
    }

    private fun openBluetoothSettings() {
        val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(packageManager) == null) {
            openApp()
            return
        }
        runCatching { startActivity(intent) }.onFailure { openApp() }
    }

    /**
     * The panel's "Enable HID" tap is consent for the master switch too — the user asked for
     * HID from the touchpad. Without the Bluetooth grants there is nothing honest to do here,
     * so the app (which owns the permission flow) takes over.
     */
    private fun enableHidFromPanel() {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Manifest.permission.BLUETOOTH_CONNECT.let {
                checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
            }
        } else {
            true
        }
        if (!granted) {
            openApp()
            return
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("hid_enabled", true).apply()
        startForegroundService(Intent(this, HidControllerService::class.java))
        HidRuntime.get(applicationContext).start()
    }

    private fun openApp() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun applyPlacement() {
        val existing = view?.takeIf { it.isAttachedToWindow } ?: return
        runCatching { windowManager.updateViewLayout(existing, windowParams()) }
            .onFailure { Log.w(TAG, "notchpad: could not reposition the window", it) }
    }

    /**
     * One authority for whether the overlay view exists: portrait shows it, landscape removes
     * it — a removed view intercepts no touches, unlike a transparent one — and the controller
     * activity in front hides it. The service and its notification stay up through all of it,
     * so returning to portrait brings the pill back with no restart.
     */
    private fun syncOverlay() {
        val attached = view?.isAttachedToWindow == true
        if (!islandVisibleOn(screenWidth(), screenHeight())) {
            if (attached) {
                collapse()
                removeOverlay()
            }
            return
        }
        if (!attached && !activityVisible) {
            showOverlay()
        } else {
            applyPlacement()
        }
    }

    private fun windowParams(): WindowManager.LayoutParams {
        val commonFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            // Delivers ACTION_OUTSIDE to the wrapper view: an expanded panel collapses when a
            // touch lands outside it, while the touch still reaches the app underneath.
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            // Without this the window manager fits the window below the status bar (dumpsys:
            // fitTypes=STATUS_BARS), so a pill asked to sit at y=0 actually lands under the
            // cutout instead of on it. It is what lets the pill cover the camera hole.
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        val cutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (expanded.value) {
            // The panel shares its geometry with the Settings preview and its unit tests: one
            // authority for size and the status-bar gap. Touches outside still pass through —
            // FLAG_NOT_TOUCH_MODAL, never a full-screen interceptor.
            val panel = islandPanelPlacement(
                screenWidth = screenWidth(),
                screenHeight = screenHeight(),
                statusBarInset = statusBarInset,
                density = resources.displayMetrics.density,
            )
            return WindowManager.LayoutParams(
                panel.width,
                panel.height,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                commonFlags,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = panel.x
                y = panel.y
                layoutInDisplayCutoutMode = cutoutMode
            }
        }
        val custom = pillCustom.value
        val navBarInset = navigationBarInset()
        // The Settings preview draws from these values, so it shows the geometry this service
        // actually uses — real screen, real cutout, real status bar.
        NotchPadGeometry.record(
            screenWidth = screenWidth(),
            screenHeight = screenHeight(),
            statusBarInset = statusBarInset,
            density = resources.displayMetrics.density,
            hole = hole,
        )
        NotchPadGeometry.navBarInset = navBarInset
        val place = if (custom != null) {
            islandCustomPlacement(
                custom = custom,
                screenWidth = screenWidth(),
                screenHeight = screenHeight(),
                navBarInset = navBarInset,
                density = resources.displayMetrics.density,
            )
        } else {
            islandPlacement(
                cutout = hole,
                screenWidth = screenWidth(),
                screenHeight = screenHeight(),
                statusBarInset = statusBarInset,
                density = resources.displayMetrics.density,
            )
        }
        placement.value = place
        // The window is the touch target, so it grows to 48 dp while the pill keeps its own
        // height. The growth is downward only: the pill's top edge must stay on the cutout.
        val density = resources.displayMetrics.density
        return WindowManager.LayoutParams(
            place.width,
            touchWindowHeight(place.height, density),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            commonFlags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = place.x
            y = place.y
            // Allowed to draw into the cutout area, so the pill can sit on the camera hole
            // instead of being shoved below it by the window manager.
            layoutInDisplayCutoutMode = cutoutMode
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

    /**
     * The height the pill must stay above: the gesture handle or the three-button bar. On
     * Android 11+ this asks the window manager; older versions only expose the dimension.
     */
    private fun navigationBarInset(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return windowManager.currentWindowMetrics.windowInsets
                .getInsets(WindowInsets.Type.navigationBars()).bottom
        }
        val id = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else 0
    }

    private fun setOverlayPref(on: Boolean) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
        // The service can turn itself off (permission revoked, "Turn off" notification), so the
        // widget must be refreshed here too, not only from the Settings switch.
        IslandWidgetProvider.updateAll(this)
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
