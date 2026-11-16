package com.hidgamepad

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * The home-screen NotchPad toggle. The tap opens [NotchPadWidgetToggleActivity], which flips the
 * same [setNotchPad] the Settings switch uses — so the pref, the service and the widget can never
 * disagree for long. An activity is the tap target (not the receiver) because a widget tap may
 * always start one, whatever this ROM thinks about services from broadcasts.
 */
class IslandWidgetProvider : AppWidgetProvider() {

    companion object {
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
            val views = RemoteViews(context.packageName, R.layout.island_widget).apply {
                setTextViewText(
                    R.id.widget_label,
                    if (notchPadOn(context)) "NotchPad: ON" else "NotchPad: OFF",
                )
                setOnClickPendingIntent(R.id.widget_root, togglePendingIntent(context))
            }
            manager.updateAppWidget(id, views)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateOne(context, manager, id)
    }
}
