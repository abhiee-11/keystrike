package com.hidgamepad

import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity

/**
 * The widget's tap target. The plan's open question was whether a widget receiver may start a
 * foreground service in the background; this removes the question — a widget tap may always
 * start an activity, and an activity that is in the foreground may always start the service.
 * It flips the same [setNotchPad] the Settings switch uses, renders nothing, and finishes
 * immediately, so the user sees at most a frame of transparency.
 */
class NotchPadWidgetToggleActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when {
            notchPadOn(this) -> setNotchPad(this, false)
            Settings.canDrawOverlays(this) -> setNotchPad(this, true)
            // No overlay permission: nothing honest to switch on from a widget. The label keeps
            // reading OFF; the grant screen lives in the app.
        }
        // setNotchPad already refreshes the widget; a second update here would be redundant.
        finish()
    }
}
