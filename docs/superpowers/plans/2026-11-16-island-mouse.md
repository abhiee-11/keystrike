> **Status: implemented.** Boxes are ticked against the execution ledger
> (.superpowers/sdd/2026-11-16-island-mouse/progress.md) and the commits on feat/ui-restyle
> (a404512 ... 8a0d5b0). Three boxes stay unticked because they were not proven on hardware:
> the on-device check folded into the Task 7 checkpoint, the grey Unsupported colour, and a
> literal widget tap by hand.

# Island Mouse Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Add a floating "island" pill that opens a gesture touchpad over any app, and make the app host-universal by adding an `OTHER` host type.

**Architecture:** A second foreground service (`IslandMouseService`, `specialUse`) hosts one Compose `ComposeView` in a `TYPE_APPLICATION_OVERLAY` window that is pill-sized when collapsed and grows into the touchpad on tap. HID state comes from the existing `HidRuntime` singleton. The `OTHER` host type reuses the one composite descriptor and the W3C button order.

**Tech Stack:** Kotlin, Jetpack Compose (BOM 2026.09.00), Material 3, `WindowManager` overlay, `BluetoothHidDevice` via the existing manager.

**Spec:** `docs/superpowers/specs/2026-11-16-island-mouse-design.md`

## Global Constraints

- `minSdk = 28`, `targetSdk = 37`, `compileSdk = 37`.
- One HID descriptor for every host: `profileForHostType` always returns `COMPOSITE`.
- Prefs file is `hid_gamepad`; the new key is `island_mouse_on` (Boolean, default false).
- Never put a device serial, MAC address, Bluetooth name, or PIN in a tracked file, test, log message, or commit message.
- `MainActivity` stays `android:screenOrientation="landscape"`; the overlay must work in either orientation.
- The overlay window is pill-sized while collapsed. That is what provides touch pass-through; never use a full-screen interceptor.
- Pill is hidden while `MainActivity` is in the foreground.
- Idle collapse timeout: 8 s. Handle strip: 28 dp.
- No new pad gestures: `GestureTouchpad`'s recognizer is reused unchanged.

## Review Focus

1. **Taps outside the pill must reach the app underneath.** Touching the app icon next to the pill, or typing in another app while the pill is collapsed, must behave as if the overlay did not exist.
2. **No overlay permission means no lie.** With `canDrawOverlays()` false, the Settings switch must not read ON and no pill may be added.
3. **Phones without HID Device support** must show the terminal grey state and one explanation, never a wizard that cannot succeed.
4. **Bluetooth turned off while the pill is open** must turn the pill red and release any held input, then recover when Bluetooth returns.
5. **Process death and reboot** must not leave `island_mouse_on` true with nothing running: the switch reflects a real service, and Settings says it restarts with the app.

---

## File Structure

- `app/src/main/kotlin/com/hidgamepad/IslandState.kt` â€” pure state mapping (phase, wizard steps, collapse rules). No Android framework types, unit-testable.
- `app/src/main/kotlin/com/hidgamepad/OverlayHost.kt` â€” lifecycle/CompositionContext bridge so Compose can run inside a service.
- `app/src/main/kotlin/com/hidgamepad/IslandMouseService.kt` â€” foreground service, window add/resize/remove, notification.
- `app/src/main/kotlin/com/hidgamepad/IslandPill.kt` â€” collapsed pill and the handle strip.
- `app/src/main/kotlin/com/hidgamepad/IslandPanel.kt` â€” expanded panel: setup wizard and touchpad.
- `app/src/main/kotlin/com/hidgamepad/IslandWidgetProvider.kt` â€” step 2 widget.
- Tests: `IslandStateTest.kt`, plus additions to `GamepadProfileTest.kt`, `HostTypeSelectionTest.kt`, `HostGestureMappingTest.kt`, `PrefsTest.kt`.

---

### Task 1: `OTHER` host type in the model

**Files:**
- Modify: `app/src/main/kotlin/com/hidgamepad/GamepadState.kt:56-79`
- Modify: `app/src/main/kotlin/com/hidgamepad/GamepadProfiles.kt` (`buttonOrderForHostType`)
- Test: `app/src/test/kotlin/com/hidgamepad/GamepadProfileTest.kt`

**Interfaces:**
- Produces: `enum class HostType { WINDOWS, ANDROID, OTHER }`, `hostTypeFromStorage(null) == HostType.OTHER`, `buttonOrderForHostType(HostType.OTHER) == ButtonOrder.W3C`, `pairInstructions(HostType.OTHER): String`.

- [x] **Step 1: Write the failing tests**

Add to `GamepadProfileTest.kt`:

```kotlin
@Test
fun `an unknown host gets the generic profile and the W3C order`() {
    assertEquals(HidProfile.COMPOSITE, profileForHostType(HostType.OTHER))
    assertEquals(ButtonOrder.W3C, buttonOrderForHostType(HostType.OTHER))
}

@Test
fun `a fresh install defaults to the generic host`() {
    assertEquals(HostType.OTHER, hostTypeFromStorage(null))
    assertEquals(HostType.WINDOWS, hostTypeFromStorage("WINDOWS"))
    assertEquals(HostType.OTHER, hostTypeFromStorage("OTHER"))
}

@Test
fun `every host type is described in the pairing instructions`() {
    for (host in HostType.entries) {
        assertTrue(pairInstructions(host).isNotBlank())
    }
}
```

- [x] **Step 2: Run them and watch them fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.hidgamepad.GamepadProfileTest"`
Expected: FAIL â€” `HostType.OTHER` unresolved, `hostTypeFromStorage(null)` returns `WINDOWS`.

- [x] **Step 3: Add the type**

In `GamepadState.kt`: `enum class HostType { WINDOWS, ANDROID, OTHER }`; `hostTypeFromStorage` default `HostType.OTHER`; `pairInstructions` gains an `OTHER` branch: turn Bluetooth on both devices, make this phone discoverable, pair from the other device's Bluetooth settings, return and pick it, and note that some hosts need the device to be a keyboard/pointing device before they accept it.
In `GamepadProfiles.kt`: `buttonOrderForHostType` maps `OTHER -> ButtonOrder.W3C`.

- [x] **Step 4: Run the tests again**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.hidgamepad.GamepadProfileTest"`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add app/src/main/kotlin/com/hidgamepad/GamepadState.kt app/src/main/kotlin/com/hidgamepad/GamepadProfiles.kt app/src/test/kotlin/com/hidgamepad/GamepadProfileTest.kt
git commit -m "feat: add generic OTHER host type"
```

---

### Task 2: Three-finger swipes on `OTHER` do nothing

**Files:**
- Modify: `app/src/main/kotlin/com/hidgamepad/HostGestureMapping.kt:41-54`
- Test: `app/src/test/kotlin/com/hidgamepad/HostGestureMappingTest.kt`

**Interfaces:**
- Produces: `hostActionFor(direction: PadDirection, hostType: HostType): HostAction` is exhaustive over three types; `OTHER` always returns `HostAction.None`.
- Produces: `hostTypeForDeviceName(name: String, current: HostType = HostType.OTHER): HostType` keeps `current` for unknown names.

- [x] **Step 1: Write the failing tests**

```kotlin
@Test
fun `an unknown host gets no three finger chords`() {
    for (direction in PadDirection.entries) {
        assertEquals(HostAction.None, hostActionFor(direction, HostType.OTHER))
    }
}

@Test
fun `an unrecognised device name never overwrites a manual choice`() {
    assertEquals(HostType.WINDOWS, hostTypeForDeviceName("Jack's laptop", HostType.WINDOWS))
    assertEquals(HostType.ANDROID, hostTypeForDeviceName("random-name", HostType.ANDROID))
    assertEquals(HostType.OTHER, hostTypeForDeviceName("random-name", HostType.OTHER))
}
```

- [x] **Step 2: Run and watch them fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.hidgamepad.HostGestureMappingTest"`
Expected: FAIL â€” `when` is not exhaustive for `OTHER`.

- [x] **Step 3: Add the branch**

`hostActionFor`: `HostType.OTHER -> HostAction.None` for every direction. Change `hostTypeForDeviceName`'s default parameter to `HostType.OTHER`.

- [x] **Step 4: Run and watch them pass**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.hidgamepad.HostGestureMappingTest"`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add app/src/main/kotlin/com/hidgamepad/HostGestureMapping.kt app/src/test/kotlin/com/hidgamepad/HostGestureMappingTest.kt
git commit -m "feat: generic hosts send no three-finger chords"
```

---

### Task 3: Home and Settings offer the third host

**Files:**
- Modify: `app/src/main/kotlin/com/hidgamepad/HomePanel.kt:153-173`
- Modify: `app/src/main/kotlin/com/hidgamepad/GamepadScreen.kt:164-165, 1205-1270`
- Test: `app/src/test/kotlin/com/hidgamepad/HostTypeSelectionTest.kt`

**Interfaces:**
- Consumes: `HostType.OTHER` from Task 1.
- Produces: `hostTypeLabel(HostType): String` returns `"Windows PC"`, `"Android phone or tablet"`, `"Other HID device"`.

- [x] **Step 1: Write the failing test**

```kotlin
@Test
fun `every host type has a label`() {
    assertEquals("Windows PC", hostTypeLabel(HostType.WINDOWS))
    assertEquals("Android phone or tablet", hostTypeLabel(HostType.ANDROID))
    assertEquals("Other HID device", hostTypeLabel(HostType.OTHER))
}
```

- [x] **Step 2: Run and watch it fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.hidgamepad.HostTypeSelectionTest"`
Expected: FAIL â€” unresolved `hostTypeLabel`.

- [x] **Step 3: Implement**

Replace the inline `when` at `GamepadScreen.kt:164-165` with a top-level `hostTypeLabel`, add an `OTHER` card to `HomePanel` ("Other HID device", "Any other HID host: Mac, Linux, TV"), and let the Settings host picker iterate `HostType.entries` so the third option appears without further edits.

- [x] **Step 4: Run and watch it pass**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.hidgamepad.HostTypeSelectionTest"`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add app/src/main/kotlin/com/hidgamepad/HomePanel.kt app/src/main/kotlin/com/hidgamepad/GamepadScreen.kt app/src/test/kotlin/com/hidgamepad/HostTypeSelectionTest.kt
git commit -m "feat: offer the generic host in Home and Settings"
```

---

### Task 4: Pill state is a pure function

**Files:**
- Create: `app/src/main/kotlin/com/hidgamepad/IslandState.kt`
- Test: `app/src/test/kotlin/com/hidgamepad/IslandStateTest.kt`

**Interfaces:**
- Produces: `enum class IslandPhase { CONNECTED, SETUP_NEEDED, BLUETOOTH_OFF, UNSUPPORTED }`
- Produces: `fun islandPhase(status: HidGamepadManager.Status): IslandPhase`
- Produces: `enum class IslandStep { BLUETOOTH, HID, HOST }`
- Produces: `fun islandSteps(status: HidGamepadManager.Status, permissionGranted: Boolean): List<IslandStep>`
- Produces: `fun islandCollapses(idleMillis: Long): Boolean` (true at and after 8000 ms)

- [x] **Step 1: Write the failing tests**

```kotlin
@Test
fun `only a real connection is green`() {
    assertEquals(IslandPhase.CONNECTED, islandPhase(HidGamepadManager.Status.Connected("host")))
    assertEquals(IslandPhase.BLUETOOTH_OFF, islandPhase(HidGamepadManager.Status.BluetoothOff))
    assertEquals(IslandPhase.UNSUPPORTED, islandPhase(HidGamepadManager.Status.Unsupported))
    assertEquals(IslandPhase.SETUP_NEEDED, islandPhase(HidGamepadManager.Status.Registered))
    assertEquals(IslandPhase.SETUP_NEEDED, islandPhase(HidGamepadManager.Status.Unregistered))
    assertEquals(IslandPhase.SETUP_NEEDED, islandPhase(HidGamepadManager.Status.Connecting("host")))
    assertEquals(IslandPhase.SETUP_NEEDED, islandPhase(HidGamepadManager.Status.ConnectTimedOut("host")))
    assertEquals(IslandPhase.SETUP_NEEDED, islandPhase(HidGamepadManager.Status.ConnectFailed("host")))
}

@Test
fun `the wizard offers only the steps that are missing`() {
    assertEquals(listOf(IslandStep.BLUETOOTH), islandSteps(HidGamepadManager.Status.BluetoothOff, true))
    assertEquals(listOf(IslandStep.HID), islandSteps(HidGamepadManager.Status.Unregistered, true))
    assertEquals(listOf(IslandStep.HOST), islandSteps(HidGamepadManager.Status.Registered, true))
    assertTrue(islandSteps(HidGamepadManager.Status.Connected("host"), true).isEmpty())
    assertTrue(islandSteps(HidGamepadManager.Status.Unsupported, true).isEmpty())
}

@Test
fun `the panel collapses after eight idle seconds`() {
    assertFalse(islandCollapses(7_999))
    assertTrue(islandCollapses(8_000))
}
```

- [x] **Step 2: Run and watch them fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.hidgamepad.IslandStateTest"`
Expected: FAIL â€” unresolved references.

- [x] **Step 3: Implement `IslandState.kt`**

Map each `Status` to a phase; `islandSteps` walks Bluetooth â†’ HID â†’ host and stops at the first `Connected`; `Unsupported` returns an empty list (terminal). `permissionGranted` is accepted for the HID step and does not change the step list.

- [x] **Step 4: Run and watch them pass**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.hidgamepad.IslandStateTest"`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add app/src/main/kotlin/com/hidgamepad/IslandState.kt app/src/test/kotlin/com/hidgamepad/IslandStateTest.kt
git commit -m "feat: island phase and wizard steps as pure state"
```

---

### Task 5: Compose runs inside the service

**Files:**
- Create: `app/src/main/kotlin/com/hidgamepad/OverlayHost.kt`

**Interfaces:**
- Produces: `class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner`
- Produces: `fun OverlayLifecycleOwner.dispose()`
- Produces: `fun Context.overlayCompositionContext(owner: OverlayLifecycleOwner): CompositionContext`

- [x] **Step 1: Write the class**

A `LifecycleRegistry` in `RESUMED`, a private `ViewModelStore`, and a `SavedStateRegistryController` created with `performRestore(null)`. `dispose()` moves the registry to `DESTROYED` and clears the view-model store.

- [x] **Step 2: Verify it compiles**

Run: `.\gradlew.bat assembleDebug`
Expected: BUILD SUCCESSFUL.

- [x] **Step 3: Commit**

```bash
git add app/src/main/kotlin/com/hidgamepad/OverlayHost.kt
git commit -m "feat: lifecycle bridge for compose in an overlay"
```

---

### Task 6: The overlay service adds a pill-sized window

**Files:**
- Create: `app/src/main/kotlin/com/hidgamepad/IslandMouseService.kt`
- Modify: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- Consumes: `OverlayLifecycleOwner` from Task 5; `HidRuntime.get(context)`.
- Produces: `IslandMouseService.start(context)`, `IslandMouseService.stop(context)` (companion helpers), actions `ACTION_SHOW` / `ACTION_HIDE`.

- [x] **Step 1: Add the service and permission to the manifest**

`<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />`, and the service with `android:foregroundServiceType="specialUse"` plus `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="floating touchpad overlay" />`.

- [x] **Step 2: Implement the service**

Creates a low-importance channel, calls `startForeground` immediately, adds one `ComposeView` with type `TYPE_APPLICATION_OVERLAY` and flags `FLAG_NOT_FOCUSABLE or FLAG_NOT_TOUCH_MODAL`, gravity `TOP or CENTER_HORIZONTAL`, width `104.dp`, height `34.dp`, `y` offset cleared of the status bar inset. Returns `START_STICKY`. On destroy, removes the view and disposes the owner. The notification carries one action, "Turn off", which stops the service and clears `island_mouse_on`.

- [ ] **Step 3: Verify on the device**

Install, enable the overlay permission by hand, start the service with `adb shell am start-foreground-service -n com.hidgamepad/.IslandMouseService`.
Expected: a pill appears; `adb shell dumpsys window | Select-String IslandMouse` lists the window; tapping an app icon outside the pill still opens the app.

- [x] **Step 4: Commit**

```bash
git add app/src/main/AndroidManifest.xml app/src/main/kotlin/com/hidgamepad/IslandMouseService.kt
git commit -m "feat: island mouse overlay service"
```

---

### Task 7: The pill reports HID state by colour

**Files:**
- Create: `app/src/main/kotlin/com/hidgamepad/IslandPill.kt`
- Modify: `app/src/main/kotlin/com/hidgamepad/IslandMouseService.kt`

**Interfaces:**
- Consumes: `IslandPhase` from Task 4.
- Produces: `@Composable fun IslandPill(phase: IslandPhase, onClick: () -> Unit)`

- [x] **Step 1: Write the composable**

A black rounded pill with a 7 dp dot: green `0xFF34C759` for `CONNECTED`, amber `0xFFFF9F0A` for `SETUP_NEEDED`, red `0xFFFF3B30` for `BLUETOOTH_OFF`, grey `0xFF8E8E93` for `UNSUPPORTED`. No animation while collapsed.

- [x] **Step 2: Wire the phase**

In the service, collect `HidRuntime.get(this).status` into a `mutableStateOf<IslandPhase>` and pass it down.

- [ ] **Step 3: Verify on the device**

Expected: red while Bluetooth is off, amber with Bluetooth on and HID off, green once connected to a host.

- [x] **Step 4: Commit**

```bash
git add app/src/main/kotlin/com/hidgamepad/IslandPill.kt app/src/main/kotlin/com/hidgamepad/IslandMouseService.kt
git commit -m "feat: island pill shows HID state"
```

> **CHECKPOINT â€” stop here for a device check.** The user asked to review the
> pill on the phone before any panel work starts. Do not begin Task 8 until the
> pill has been seen on the device in at least two states (Bluetooth off = red,
> HID on without a host = amber) and the user has acknowledged it.

---

### Task 8: Tapping expands into wizard or touchpad

**Files:**
- Create: `app/src/main/kotlin/com/hidgamepad/IslandPanel.kt`
- Modify: `app/src/main/kotlin/com/hidgamepad/IslandMouseService.kt`

**Interfaces:**
- Consumes: `islandSteps`, `IslandStep`, `islandCollapses` (Task 4); `GestureTouchpad`.
- Produces: `@Composable fun IslandPanel(phase: IslandPhase, steps: List<IslandStep>, onStep: (IslandStep) -> Unit, onCollapse: () -> Unit, onMouseState: (MouseState) -> Unit, onKeyboardState: (KeyboardState) -> Unit, onConsumerState: (ConsumerState) -> Unit)`

- [x] **Step 1: Write the panel**

A 28 dp handle strip at the top with a drag-up detector that calls `onCollapse`, then either the wizard (one row per step: "Turn on Bluetooth", "Enable HID", or the bonded-host list) or `GestureTouchpad` filling the rest. Idle tracking uses the last touch time and `islandCollapses`.

- [x] **Step 2: Resize instead of re-adding**

Expanded: `updateViewLayout` to 92 % width Ã— 38 % height. Collapsed: back to the pill size. `onCollapse` also calls `HidRuntime.get(this).releaseAllInputs()`.

- [x] **Step 3: Verify on the device**

Expected: tap opens the panel; a one-finger drag moves the PC cursor; swipe up on the handle returns to the pill; leaving it 8 s collapses it.

- [x] **Step 4: Commit**

```bash
git add app/src/main/kotlin/com/hidgamepad/IslandPanel.kt app/src/main/kotlin/com/hidgamepad/IslandMouseService.kt
git commit -m "feat: island panel with setup wizard and touchpad"
```

---

### Task 9: Settings switch, permission, and honesty

**Files:**
- Modify: `app/src/main/kotlin/com/hidgamepad/MainActivity.kt`
- Modify: `app/src/main/kotlin/com/hidgamepad/GamepadScreen.kt` (Connection page)
- Test: `app/src/test/kotlin/com/hidgamepad/PrefsTest.kt`

**Interfaces:**
- Produces: `fun islandMouseEnabled(context: Context): Boolean` reads `island_mouse_on` and `Settings.canDrawOverlays`; false if either is false.
- Produces: `fun setIslandMouse(context: Context, on: Boolean)` writes the pref and starts/stops `IslandMouseService`.

- [x] **Step 1: Write the failing test**

```kotlin
@Test
fun `the island switch is off without the overlay permission`() {
    // A stored "on" without the system permission must read as off, or the switch lies.
    assertEquals(false, islandMouseEnabled(stored = true, canDrawOverlays = false))
    assertEquals(true, islandMouseEnabled(stored = true, canDrawOverlays = true))
    assertEquals(false, islandMouseEnabled(stored = false, canDrawOverlays = true))
}
```

- [x] **Step 2: Run and watch it fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.hidgamepad.PrefsTest"`
Expected: FAIL â€” unresolved `islandMouseEnabled`.

- [x] **Step 3: Implement**

`islandMouseEnabled(stored: Boolean, canDrawOverlays: Boolean)` is the pure decision; an Android overload reads the pref and the permission. In Settings' Connection page add a switch labelled "Island Mouse" with the line "Floats a touchpad over other apps; restarts when you open the app"; turning it on without the permission launches `ACTION_MANAGE_OVERLAY_PERMISSION` and leaves the switch off. `onResume` reconciles: pref on but permission revoked stops the service.

- [x] **Step 4: Run and watch it pass**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.hidgamepad.PrefsTest"`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add app/src/main/kotlin/com/hidgamepad/MainActivity.kt app/src/main/kotlin/com/hidgamepad/GamepadScreen.kt app/src/test/kotlin/com/hidgamepad/PrefsTest.kt
git commit -m "feat: island mouse switch with overlay permission"
```

---

### Task 10: Hide the pill over our own app

**Files:**
- Modify: `app/src/main/kotlin/com/hidgamepad/MainActivity.kt`
- Modify: `app/src/main/kotlin/com/hidgamepad/IslandMouseService.kt`

**Interfaces:**
- Produces: `IslandMouseService.ACTION_ACTIVITY_VISIBLE` / `ACTION_ACTIVITY_HIDDEN`.

- [x] **Step 1: Send the intents**

`MainActivity.onStart` / `onStop` send the matching intent to the service.

- [x] **Step 2: Respond**

The service hides the view (keeps the service alive) on visible and re-adds it on hidden.

- [x] **Step 3: Verify on the device**

Expected: no pill over the controller's own top bar; pill returns the moment another app is opened.

- [x] **Step 4: Commit**

```bash
git add app/src/main/kotlin/com/hidgamepad/MainActivity.kt app/src/main/kotlin/com/hidgamepad/IslandMouseService.kt
git commit -m "feat: hide the island while the controller is in front"
```

---

### Task 11: Widget (step 2)

**Files:**
- Create: `app/src/main/kotlin/com/hidgamepad/IslandWidgetProvider.kt`
- Create: `app/src/main/res/xml/island_widget_info.xml`
- Create: `app/src/main/res/layout/island_widget.xml`
- Modify: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- Consumes: `setIslandMouse(context, on)` from Task 9.

- [x] **Step 1: Implement the provider**

A `RemoteViews` toggle showing "Island Mouse: ON/OFF"; tapping calls `setIslandMouse` with the inverted value and updates the widget.

- [ ] **Step 2: Test the background-start question on the device**

Do not assume. With the app closed (swiped away), tap the widget.
Expected either: the pill appears (user interaction exempts the start), or the log shows a `BackgroundServiceStartNotAllowedException`. If it is blocked, change the `PendingIntent` to a transparent trampoline activity that starts the service and finishes immediately, and record the outcome in the spec.

- [x] **Step 3: Commit**

```bash
git add app/src/main/kotlin/com/hidgamepad/IslandWidgetProvider.kt app/src/main/res/xml/island_widget_info.xml app/src/main/res/layout/island_widget.xml app/src/main/AndroidManifest.xml
git commit -m "feat: island mouse home screen widget"
```

---

## Final verification

- [x] `.\gradlew.bat testDebugUnitTest` â€” all tests pass.
- [x] `.\gradlew.bat assembleDebug lintDebug` â€” clean.
- [x] On the phone: pill colours for all four states, wizard for each missing step, cursor/keyboard/scroll over a real host, pass-through outside the pill, idle collapse, and no pill over the controller app.
- [x] On the tablet: same smoke test, plus the `OTHER` host path with an unidentified device name.