# HID Notification Turn Off Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a "Turn off" action to the persistent HID controller notification that performs the same real off-path as the app's HID switch.

**Architecture:** A service PendingIntent carries `ACTION_TURN_OFF` to `HidControllerService`, which persists the off state, stops the HID runtime, and removes itself/its notification. MainActivity refreshes its cached HID state on resume so returning to the app cannot restart HID from a stale value.

**Tech Stack:** Kotlin, Android foreground service, Notification.Action, PendingIntent, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-20-hid-notification-turn-off-design.md`

## Global Constraints
- Off must persist `hid_enabled=false`, release all inputs, unregister HID, stop the service, and remove the notification.
- Do not change the NotchPad notification, widget, host/profile, WASD, or HID descriptor behaviour.
- No device serials, MACs, Bluetooth names or the PIN in tracked files or logs.
- All unit tests must pass.

## Review Focus
- Tapping "Turn off" while HID is registered — notification disappears and HID no longer appears registered.
- Reopening the app after the notification turn-off — app switch reads OFF and does not restart HID.
- Tapping the notification body — still opens the app.
- Notification shown before registration completes — action still turns HID off.
- Turning HID off from the notification while NotchPad is on — NotchPad behaviour unchanged.

---

### Task 1: Notification action and off-path (TDD for the pure predicate)

**Files:**
- Modify: `app/src/main/kotlin/com/hidgamepad/HidControllerService.kt:39-51` (constants/predicate), `:115-119` (`onStartCommand`), `:157-174` (`buildNotification`)
- Modify: `app/src/main/kotlin/com/hidgamepad/MainActivity.kt:345-360` (`onResume`)
- Test: `app/src/test/kotlin/com/hidgamepad/HidNotificationActionTest.kt`

**Interfaces:**
- Consumes: `HidRuntime.get(context).stop()`, `foregroundCopy(registered)`, `readHidEnabled()`.
- Produces: `HidControllerService.ACTION_TURN_OFF`, `isHidTurnOffAction(action: String?): Boolean`, and a notification with a "Turn off" action.

**Steps**

- [ ] **Step 1: Write the failing test** in `HidNotificationActionTest.kt`:
```kotlin
@Test fun `only the HID turn-off action is recognised`() {
    assertFalse(isHidTurnOffAction(null))
    assertFalse(isHidTurnOffAction(""))
    assertFalse(isHidTurnOffAction("com.hidgamepad.action.OTHER"))
    assertTrue(isHidTurnOffAction("com.hidgamepad.action.HID_TURN_OFF"))
}
```

- [ ] **Step 2: Run the test to confirm it fails**
Run: `.\gradlew.bat testDebugUnitTest --tests '*HidNotificationActionTest'`
Expected: FAIL, symbol not defined.

- [ ] **Step 3: Implement the predicate and action constant**
In `HidControllerService.kt` add `const val ACTION_TURN_OFF = "com.hidgamepad.action.HID_TURN_OFF"` and
`fun isHidTurnOffAction(action: String?): Boolean = action == ACTION_TURN_OFF`.

- [ ] **Step 4: Implement the off-path and notification action**
In `onStartCommand`, before `HidRuntime.get(this).start()`, if `isHidTurnOffAction(intent?.action)`:
persist `hid_enabled=false` in `getSharedPreferences("hid_gamepad", MODE_PRIVATE)`, call
`HidRuntime.get(this).stop()`, `stopSelf()`, and return `START_NOT_STICKY`.
In `buildNotification`, add `.addAction(Notification.Action.Builder(null, "Turn off",
PendingIntent.getService(this, 2, Intent(this, HidControllerService::class.java).setAction(ACTION_TURN_OFF),
FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE).build()))`.

- [ ] **Step 5: Refresh the activity's cached HID state**
In `MainActivity.onResume`, after `super.onResume()`, set `hidEnabled = readHidEnabled()` before the
`shouldRunHidService` check.

- [ ] **Step 6: Run the test to confirm it passes**
Run: `.\gradlew.bat testDebugUnitTest --tests '*HidNotificationActionTest'`
Expected: PASS.

- [ ] **Step 7: Commit**
```bash
git add app/src/main/kotlin/com/hidgamepad/HidControllerService.kt app/src/main/kotlin/com/hidgamepad/MainActivity.kt app/src/test/kotlin/com/hidgamepad/HidNotificationActionTest.kt docs/superpowers/specs/2026-11-20-hid-notification-turn-off-design.md docs/superpowers/plans/2026-11-20-hid-notification-turn-off.md
git commit -m "feat(hid): add Turn off action to the HID controller notification"
```

---

### Task 2: Full verification

**Steps**

- [ ] **Step 1: Full build and tests**
Run: `.\gradlew.bat testDebugUnitTest --rerun-tasks assembleDebug lintDebug`
Expected: BUILD SUCCESSFUL; all tests green.

- [ ] **Step 2: Device check**
Install and, with HID on, open the notification shade, tap "Turn off". Expected: `hid_enabled=false`,
notification removed, no HID device registered. Reopen the app and confirm the switch reads OFF.
If no device is attached, record the check as deferred and say so in the final report.
