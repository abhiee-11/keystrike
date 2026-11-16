package com.hidgamepad

import kotlin.math.max

/**
 * The camera cutout, in screen pixels. Our own type rather than `android.graphics.Rect`, so
 * placement stays a pure function that a unit test can call.
 */
data class IslandHole(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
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

private const val DOT_DP = 7
private const val MARGIN_DP = 6
private const val GAP_DP = 8
private const val PILL_HEIGHT_DP = 34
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
fun islandPlacement(
    cutout: IslandHole?,
    screenWidth: Int,
    screenHeight: Int,
    statusBarInset: Int,
    density: Float,
): IslandPlacement {
    fun dp(value: Int): Int = (value * density).toInt()

    val dot = dp(DOT_DP)
    val margin = dp(MARGIN_DP)
    val gap = dp(GAP_DP)
    val height = dp(PILL_HEIGHT_DP)
    val hole = cutout?.takeIf { it.width > 0 && it.height > 0 }

    if (hole == null) {
        val width = dp(FALLBACK_WIDTH_DP)
        return IslandPlacement(
            x = ((screenWidth - width) / 2).coerceAtLeast(0),
            y = statusBarInset + dp(STATUS_BAR_GAP_DP),
            width = width,
            height = height,
            dotStart = (width - dot) / 2,
        )
    }

    val width = max(dp(MIN_PILL_WIDTH_DP), hole.width + margin + gap + dot + margin)
    val tall = max(height, hole.height + dp(STATUS_BAR_GAP_DP))
    val onTopEdge = hole.top <= 0 && hole.height < screenHeight / 3
    val onLeftEdge = hole.left <= 0
    val onRightEdge = hole.right >= screenWidth

    return when {
        onTopEdge -> IslandPlacement(
            x = (hole.left - margin).coerceAtLeast(0),
            y = 0,
            width = width,
            height = tall,
            dotStart = margin + hole.width + gap,
        )
        onLeftEdge -> IslandPlacement(
            x = 0,
            y = (hole.centerY - tall / 2).coerceAtLeast(0),
            width = width,
            height = tall,
            dotStart = margin + hole.width + gap,
        )
        onRightEdge -> IslandPlacement(
            x = (screenWidth - width).coerceAtLeast(0),
            y = (hole.centerY - tall / 2).coerceAtLeast(0),
            width = width,
            height = tall,
            dotStart = margin + hole.width + gap,
        )
        else -> IslandPlacement(
            x = ((screenWidth - width) / 2).coerceAtLeast(0),
            y = statusBarInset + dp(STATUS_BAR_GAP_DP),
            width = width,
            height = tall,
            dotStart = (width - dot) / 2,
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
