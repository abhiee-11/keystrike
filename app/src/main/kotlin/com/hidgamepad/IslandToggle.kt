package com.hidgamepad

import android.content.Context
import android.provider.Settings

/** The one place the island's real state is decided: the pref only counts if it can draw. */
fun islandMouseEnabled(stored: Boolean, canDrawOverlays: Boolean): Boolean = stored && canDrawOverlays

private const val PREFS = "hid_gamepad"

/** What the user asked for, regardless of whether the system allows it right now. */
fun islandMouseStored(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(IslandMouseService.KEY_ON, false)

/** What the switch shows: on only when the pref is on *and* the overlay permission is held. */
fun islandMouseOn(context: Context): Boolean =
    islandMouseEnabled(islandMouseStored(context), Settings.canDrawOverlays(context))

/**
 * Turns the island on or off for real: pref first, then the service. Callers that may not have
 * the overlay permission must send the user to the system grant screen instead of calling this
 * with `on = true` — otherwise the service would start and immediately stop itself.
 */
fun setIslandMouse(context: Context, on: Boolean) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putBoolean(IslandMouseService.KEY_ON, on).apply()
    if (on) IslandMouseService.start(context) else IslandMouseService.stop(context)
}
