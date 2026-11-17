package com.hidgamepad

import android.content.Context
import android.provider.Settings

/** The one place NotchPad's real state is decided: the pref only counts if it can draw. */
fun notchPadEnabled(stored: Boolean, canDrawOverlays: Boolean): Boolean = stored && canDrawOverlays

private const val PREFS = "hid_gamepad"

/** What the user asked for, regardless of whether the system allows it right now. */
fun notchPadStored(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(NotchPadService.KEY_ON, false)

/** What the switch shows: on only when the pref is on *and* the overlay permission is held. */
fun notchPadOn(context: Context): Boolean =
    notchPadEnabled(notchPadStored(context), Settings.canDrawOverlays(context))

/**
 * Turns NotchPad on or off for real: pref first, then the service. Callers that may not have
 * the overlay permission must send the user to the system grant screen instead of calling this
 * with `on = true` — otherwise the service would start and immediately stop itself.
 */
fun setNotchPad(context: Context, on: Boolean) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putBoolean(NotchPadService.KEY_ON, on).apply()
    if (on) NotchPadService.start(context) else NotchPadService.stop(context)
    // Every state change flows through here, so the home-screen label can never be left behind.
    IslandWidgetProvider.updateAll(context)
}
