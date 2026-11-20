package com.hidgamepad

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

/** The two-state label rendered under the notch in the widget preview. */
fun widgetStateLabel(on: Boolean): String = if (on) "On" else "Off"

/** The LED colour follows the real host connection, not the on/off toggle. */
enum class WidgetLed { GREEN, RED }

fun widgetLed(connected: Boolean): WidgetLed = if (connected) WidgetLed.GREEN else WidgetLed.RED

/**
 * The home-screen NotchPad toggle. The tap opens [NotchPadWidgetToggleActivity], which flips the
 * same [setNotchPad] the Settings switch uses — so the pref, the service and the widget can never
 * disagree for long. An activity is the tap target (not the receiver) because a widget tap may
 * always start one, whatever this ROM thinks about services from broadcasts.
 */
class IslandWidgetProvider : AppWidgetProvider() {

    companion object {
        /** Published by HidControllerService whenever the real connection state changes. */
        const val KEY_HID_CONNECTED = "hid_connected"

        private fun togglePendingIntent(context: Context): PendingIntent =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, NotchPadWidgetToggleActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        /** Re-renders every instance; called on broadcasts and after a toggle. */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, IslandWidgetProvider::class.java))
            for (id in ids) updateOne(context, manager, id)
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, id: Int) {
            val on = notchPadOn(context)
            val views = RemoteViews(context.packageName, R.layout.island_widget).apply {
                setInt(
                    R.id.widget_root,
                    "setBackgroundResource",
                    if (on) R.drawable.widget_card_on else R.drawable.widget_card_off,
                )
                setViewVisibility(R.id.widget_pill_off, if (on) View.GONE else View.VISIBLE)
                setViewVisibility(R.id.widget_pill_on, if (on) View.VISIBLE else View.GONE)
                val connected = context.getSharedPreferences("hid_gamepad", Context.MODE_PRIVATE)
                    .getBoolean(KEY_HID_CONNECTED, false)
                setImageViewResource(
                    R.id.widget_led,
                    when (widgetLed(connected)) {
                        WidgetLed.GREEN -> R.drawable.widget_led
                        WidgetLed.RED -> R.drawable.widget_led_red
                    },
                )
                setTextViewText(R.id.widget_state, widgetStateLabel(on))
                setOnClickPendingIntent(R.id.widget_root, togglePendingIntent(context))
            }
            manager.updateAppWidget(id, views)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateOne(context, manager, id)
    }
}
