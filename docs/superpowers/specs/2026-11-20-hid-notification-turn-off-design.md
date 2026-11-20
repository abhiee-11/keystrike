# HID controller notification: Turn off action

Small change: the persistent HID controller notification gets a "Turn off" action, matching the
NotchPad notification's existing "Turn off" button.

## Why
The HID controller notification is always present while HID is registered, but it only opens the
app. The user wants to switch the controller off directly from that notification, the same way the
pill can be switched off from the NotchPad notification.

## Goals
- Add a visible "Turn off" action to the HID controller notification.
- The action performs the same real off-path as the app switch: persist `hid_enabled=false`, release
  all inputs, stop the HID registration, stop the service and remove its notification.
- The app's HID switch and state must reflect the change when the user returns.

## Non-goals
- No change to the NotchPad notification or the widget.
- No "turn on" from this notification — there is no HID notification when HID is off.
- No change to host/profile/WASD behaviour.

## Approaches
1. **Service action PendingIntent (chosen).** `PendingIntent.getService` with
   `ACTION_TURN_OFF`, handled in `HidControllerService.onStartCommand`. Simple, foreground-safe,
   uses the service that already owns the registration and notification.
2. Broadcast receiver — rejected: extra component and manifest surface for one action.
3. Tapping the notification body toggles — rejected: the body opens the app today; changing that
   would remove app access from the notification.

## Details
- `HidControllerService`: add `ACTION_TURN_OFF`, route it in `onStartCommand` before `start()`,
  set `hid_enabled=false`, call `HidRuntime.get(this).stop()`, `stopSelf()`, return
  `START_NOT_STICKY`; add the action to `buildNotification`.
- `MainActivity.onResume`: refresh `hidEnabled = readHidEnabled()` so returning to the app does not
  restart HID from a stale cached value.
- Verify with TDD on the pure action predicate plus a real device check that tapping the action
  clears `hid_enabled`, unregisters HID, and removes the notification.
