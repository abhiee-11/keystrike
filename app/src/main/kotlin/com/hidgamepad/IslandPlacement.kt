package com.hidgamepad

import kotlin.math.max
import kotlin.math.min

/**
 * The camera cutout, in screen pixels. Our own type rather than `android.graphics.Rect`, so
 * placement stays a pure function that a unit test can call.
 */
data class IslandHole(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
}

/** A window position, in screen pixels. */
data class IslandPlacement(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    /** Distance from the pill's left edge to the status dot, so the dot never hides the lens. */
    val dotStart: Int,
)

data class IslandPanelPlacement(val x: Int, val y: Int, val width: Int, val height: Int)

/** The Settings preview uses real measured geometry when it exists, otherwise the live insets. */
fun previewStatusBarInset(known: Boolean, recorded: Int, measured: Int): Int =
    if (known) recorded else measured

private const val DOT_DP = 7
/** The status dot is pinned near the pill's left tip, clear of the camera lens under the cutout. */
private const val DOT_START_INSET_DP = 10
private const val MARGIN_DP = 6
private const val GAP_DP = 8
private const val PILL_HEIGHT_DP = 22
/** A camera bar can be hundreds of pixels tall; the island stays a pill, not a black banner. */
private const val MAX_PILL_HEIGHT_DP = 48
private const val MIN_PILL_WIDTH_DP = 48
private const val FALLBACK_WIDTH_DP = 72
private const val PANEL_WIDTH_FRACTION = 0.92f
private const val PANEL_HEIGHT_FRACTION = 0.38f
private const val PANEL_MIN_HEIGHT_DP = 120
private const val STATUS_BAR_GAP_DP = 8

/**
 * Anchors the collapsed pill to the cutout when the phone reports one: on the top edge it covers
 * the hole with a small margin (the dot sits beside it); on a side edge — landscape — it follows
 * the hole to that edge. Without a cutout it falls back to the top centre under the status bar.
 */
/**
 * A cutout that reaches a corner cannot host an island: centring a pill on a hole at (0,0)
 * would hang most of it off the glass. Deliberate rule — such a cutout falls back to the
 * ordinary top centre under the status bar, exactly like a phone with no cutout at all.
 */
fun islandHoleTouchesCorner(hole: IslandHole, screenWidth: Int): Boolean =
    hole.top <= 0 && (hole.left <= 0 || hole.right >= screenWidth)

fun islandPlacement(
    cutout: IslandHole?,
    screenWidth: Int,
    screenHeight: Int,
    statusBarInset: Int,
    density: Float,
): IslandPlacement {
    fun dp(value: Int): Int = (value * density).toInt()

    val dot = dp(DOT_DP)
    val startInset = dp(DOT_START_INSET_DP)
    val margin = dp(MARGIN_DP)
    val gap = dp(GAP_DP)
    val height = dp(PILL_HEIGHT_DP)
    val hole = cutout?.takeIf { it.width > 0 && it.height > 0 }

    if (hole == null || islandHoleTouchesCorner(hole, screenWidth)) {
        val width = dp(FALLBACK_WIDTH_DP)
        return IslandPlacement(
            x = ((screenWidth - width) / 2).coerceAtLeast(0),
            y = statusBarInset + dp(STATUS_BAR_GAP_DP),
            width = width,
            height = height,
            dotStart = startInset,
        )
    }

    val width = max(dp(MIN_PILL_WIDTH_DP), hole.width + margin + gap + dot + margin)
    // A top lens is wrapped the Dynamic Island way: the same pad on both sides, so the black
    // capsule is centred on the camera instead of hanging off it.
    val pad = margin + gap + dot
    val islandWidth = max(dp(MIN_PILL_WIDTH_DP), hole.width + pad * 2)
    // Slim, the way a Dynamic Island wraps a lens: the pill covers the hole, and only the
    // default height when the hole is smaller — no extra gap padding underneath.
    val tall = min(max(height, hole.height), dp(MAX_PILL_HEIGHT_DP))
    val onTopEdge = hole.top <= 0
    val onLeftEdge = hole.left <= 0
    val onRightEdge = hole.right >= screenWidth

    return when {
        onTopEdge -> IslandPlacement(
            x = (hole.centerX - islandWidth / 2).coerceIn(0, (screenWidth - islandWidth).coerceAtLeast(0)),
            y = 0,
            width = islandWidth,
            height = tall,
            dotStart = startInset,
        )
        onLeftEdge -> IslandPlacement(
            x = 0,
            y = (hole.centerY - tall / 2).coerceAtLeast(0),
            width = width,
            height = tall,
            dotStart = startInset,
        )
        onRightEdge -> IslandPlacement(
            x = (screenWidth - width).coerceAtLeast(0),
            y = (hole.centerY - tall / 2).coerceAtLeast(0),
            width = width,
            height = tall,
            dotStart = startInset,
        )
        else -> IslandPlacement(
            x = ((screenWidth - width) / 2).coerceAtLeast(0),
            y = statusBarInset + dp(STATUS_BAR_GAP_DP),
            width = width,
            height = tall,
            dotStart = startInset,
        )
    }
}

/**
 * The expanded panel: wide, but always starting below the status bar, so it never covers the
 * clock or the cutout it grew out of.
 */
fun islandPanelPlacement(
    screenWidth: Int,
    screenHeight: Int,
    statusBarInset: Int,
    density: Float,
): IslandPanelPlacement {
    val width = (screenWidth * PANEL_WIDTH_FRACTION).toInt()
    val height = max(
        (screenHeight * PANEL_HEIGHT_FRACTION).toInt(),
        (PANEL_MIN_HEIGHT_DP * density).toInt(),
    )
    return IslandPanelPlacement(
        x = (screenWidth - width) / 2,
        y = statusBarInset + (STATUS_BAR_GAP_DP * density).toInt(),
        width = width,
        height = height,
    )
}

/**
 * The pill is never shown in landscape — on any device. The decision is the real window shape
 * (the metrics the service actually draws against), never an app's requested orientation and
 * never the phone's natural orientation, so a wide tablet and a rotated phone behave alike.
 * A square screen counts as portrait: there is no landscape to collide with.
 */
fun islandVisibleOn(screenWidth: Int, screenHeight: Int): Boolean = screenWidth <= screenHeight

/**
 * The last real screen the pill was drawn on. The service writes it, the Settings preview reads
 * it, so the preview is the service's own geometry rather than a guess. Same process, plain
 * writes — no binder, no permission.
 */
object NotchPadGeometry {
    @Volatile var screenWidth: Int = 0
    @Volatile var screenHeight: Int = 0
    @Volatile var statusBarInset: Int = 0
    /** Height of the navigation bar / gesture area at the bottom, so the pill can avoid it. */
    @Volatile var navBarInset: Int = 0
    @Volatile var density: Float = 0f
    @Volatile var hole: IslandHole? = null

    /**
     * True when the recorded screen was portrait — the only shape the pill is drawn in. The
     * controller app itself is landscape, so a record taken while it is in front says nothing
     * about where the pill sits, and the preview must not trust its cutout.
     */
    @Volatile var portrait: Boolean = false

    /** True once a portrait screen has been recorded this process. */
    val known: Boolean get() = portrait && screenWidth > 0 && screenHeight > 0

    fun record(
        screenWidth: Int,
        screenHeight: Int,
        statusBarInset: Int,
        density: Float,
        hole: IslandHole?,
    ) {
        this.screenWidth = screenWidth
        this.screenHeight = screenHeight
        this.statusBarInset = statusBarInset
        this.density = density
        this.hole = hole
        this.portrait = islandVisibleOn(screenWidth, screenHeight)
    }
}

/**
 * The cutout to anchor the pill to, from whichever source could report it: WindowMetrics on
 * Android 11+, the default display on Android 10, and — on every version we support, including
 * Android 9 — the attached view's WindowInsets. The biggest hole wins, so an older or staler
 * source cannot shrink or replace the real one. Null means no source had a cutout, which keeps
 * the deliberate "top centre under the status bar" fallback.
 */
fun bestCutoutHole(vararg holes: IslandHole?): IslandHole? =
    holes.filterNotNull().maxByOrNull { it.width * it.height }

/**
 * The smallest tap target Android's own guidelines allow. The pill is drawn smaller than this,
 * so the overlay window grows by the difference — downward only, never upward: the pill's top
 * edge must not move off the camera it is anchored to.
 */
const val MIN_TOUCH_DP = 48

/** The overlay window height: the pill, or one 48 dp target, whichever is taller. */
fun touchWindowHeight(pillHeightPx: Int, density: Float): Int =
    max(pillHeightPx, (MIN_TOUCH_DP * density).toInt())

/** Where the pill's top edge sits inside the window: always the top, so nothing shifts. */
fun touchWindowTop(pillHeightPx: Int, windowHeightPx: Int): Int = 0

/** The invisible band under the pill that makes up the rest of the target. */
fun touchWindowBottomBand(pillHeightPx: Int, windowHeightPx: Int): Int =
    (windowHeightPx - pillHeightPx).coerceAtLeast(0)

/** A rectangle in preview-canvas coordinates (floats: the preview is scaled, not pixel-exact). */
data class IslandPreviewRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** Where the phone, its lens and the pill land on the preview canvas. */
data class IslandPreview(
    val screen: IslandPreviewRect,
    val pill: IslandPreviewRect,
    val dot: IslandPreviewRect,
    val hole: IslandPreviewRect?,
)

/**
 * Maps the real screen onto a preview canvas, aspect ratio preserved, and reports where the
 * pill, its status dot and the lens would be. Pure: the Settings preview and its test call the
 * same geometry the overlay uses, so what the user sees is what the service draws.
 */
fun islandPreview(
    screenWidth: Int,
    screenHeight: Int,
    hole: IslandHole?,
    statusBarInset: Int,
    navBarInset: Int = 0,
    density: Float,
    custom: PillCustomization?,
    canvasWidth: Float,
    canvasHeight: Float,
): IslandPreview {
    val place = if (custom != null) {
        islandCustomPlacement(custom, screenWidth, screenHeight, navBarInset, density)
    } else {
        islandPlacement(hole, screenWidth, screenHeight, statusBarInset, density)
    }
    val scale = minOf(canvasWidth / screenWidth, canvasHeight / screenHeight)
    val offsetX = (canvasWidth - screenWidth * scale) / 2f
    val offsetY = (canvasHeight - screenHeight * scale) / 2f

    fun rect(left: Int, top: Int, width: Int, height: Int) = IslandPreviewRect(
        left = offsetX + left * scale,
        top = offsetY + top * scale,
        right = offsetX + (left + width) * scale,
        bottom = offsetY + (top + height) * scale,
    )

    val dot = (DOT_DP * density).toInt()
    return IslandPreview(
        screen = rect(0, 0, screenWidth, screenHeight),
        pill = rect(place.x, place.y, place.width, place.height),
        dot = rect(place.x + place.dotStart, place.y + (place.height - dot) / 2, dot, dot),
        hole = hole?.let { rect(it.left, it.top, it.width, it.height) },
    )
}

/** Where along the top edge a user-customised pill rests. */
enum class IslandAnchor(val label: String) {
    LEFT("Left"), CENTER("Centre"), RIGHT("Right"),
}

/**
 * The user's chosen resting spot for the pill, in dp so it survives density changes. All values
 * are clamped on read ([pillCustomizationFromStorage]); this type itself is already in range.
 */
data class PillCustomization(
    val anchor: IslandAnchor,
    val widthDp: Int,
    val heightDp: Int,
    /** How far below the status bar the pill rests. */
    val offsetYDp: Int,
)

/** The ranges a custom pill is clamped into: big enough to tap, small enough to be polite. */
val PILL_WIDTH_DP_RANGE = 48..160
val PILL_HEIGHT_DP_RANGE = 16..64
val PILL_OFFSET_DP_RANGE = 0..200

fun pillCustomizationFromStorage(
    anchor: String?,
    widthDp: Float,
    heightDp: Float,
    offsetYDp: Float,
): PillCustomization = PillCustomization(
    anchor = IslandAnchor.entries.firstOrNull { it.name == anchor } ?: IslandAnchor.CENTER,
    widthDp = widthDp.toInt().coerceIn(PILL_WIDTH_DP_RANGE),
    heightDp = heightDp.toInt().coerceIn(PILL_HEIGHT_DP_RANGE),
    offsetYDp = offsetYDp.toInt().coerceIn(PILL_OFFSET_DP_RANGE),
)

/**
 * The custom resting spot: anchored left / centre / right and dropped `offsetYDp` from the very
 * top of the screen. Zero means the pill covers the camera cutout — the spot exists so the user
 * can choose, including choosing the cutout. It cannot leave the screen and it stops above the
 * navigation bar: at the maximum drop the pill would otherwise sit on the gesture handle.
 */
fun islandCustomPlacement(
    custom: PillCustomization,
    screenWidth: Int,
    screenHeight: Int,
    navBarInset: Int = 0,
    density: Float,
): IslandPlacement {
    fun dp(value: Int): Int = (value * density).toInt()

    val dot = dp(DOT_DP)
    val width = dp(custom.widthDp)
    val height = dp(custom.heightDp)
    val x = when (custom.anchor) {
        IslandAnchor.LEFT -> 0
        IslandAnchor.CENTER -> (screenWidth - width) / 2
        IslandAnchor.RIGHT -> screenWidth - width
    }.coerceIn(0, (screenWidth - width).coerceAtLeast(0))
    val lowestAllowed = (screenHeight - navBarInset - height).coerceAtLeast(0)
    val y = dp(custom.offsetYDp).coerceIn(0, lowestAllowed)
    return IslandPlacement(
        x = x,
        y = y,
        width = width,
        height = height,
        dotStart = dp(DOT_START_INSET_DP),
    )
}
