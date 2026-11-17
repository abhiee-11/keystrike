# NotchPad — design

Date: 2026-11-16
Status: implemented (shipped as NotchPad; the `Island*` identifiers below are the original names)

## Intent

Turn the phone into a touchpad that floats above every app, so the PC can be
driven without opening the controller. A small black pill at the top of the
screen (Dynamic Island shape) carries the HID state; tapping it opens a
buttonless touchpad; swiping up or going idle collapses it back to the pill.
While collapsed, only the pill takes touches — everything else reaches the app
underneath.

Second, remove the two-host hardcoding so the app works with any HID host.

## Goals

- A pill that floats over other apps and reports HID state honestly by colour.
- A three-step setup flow inside the pill when something is missing.
- A gesture-only touchpad in the overlay that reuses the existing recognizer.
- Touches outside the pill reach the app underneath, always.
- Enable/disable from Settings and from a notification action.
- A third `OTHER` host type: the default for any host the app cannot identify.

## Non-goals

- No drawing over the status bar, the lock screen, or the notification shade.
- No new gesture vocabulary: the overlay uses the touchpad gestures that
  already exist, not a second set.
- No per-app profiles, no macros, no on-screen keyboard in the overlay.
- The home-screen widget is **step 2**: planned now, built after the overlay and
  the `OTHER` host type land. It is not part of the overlay build itself.

## Anti-goals

- An overlay that swallows taps meant for the app underneath is a failure even
  if the pill looks right.
- A pill that shows green while the PC is dead is a failure. Green means
  `Connected` and nothing else.
- Battery drain from a permanently animating overlay is a failure.

## Constraints (verified in this codebase)

- `minSdk = 28`, `targetSdk = 37`, Compose BOM 2026.09.00, Material 3.
- Floating over other apps needs `SYSTEM_ALERT_WINDOW` (`Settings.canDrawOverlays`),
  granted in system settings, not a runtime permission dialog.
- `TYPE_APPLICATION_OVERLAY` sits below the status bar and cannot cover it.
- `HidGamepadManager` is reachable from any context via `HidRuntime.get(context)`,
  and its state is already `StateFlow` (`status`, `capsLockLed`, `pairedProfile`).
- `GestureTouchpad` is Compose, backed by the Compose-free
  `TouchpadGestureRecognizer` + `TouchpadGestureBridge`.
- `MainActivity` is locked to landscape; the overlay must work in both orientations.

## Approaches

1. **Overlay service hosting a Compose window** (chosen). A second foreground
   service adds a `ComposeView` to `WindowManager` as `TYPE_APPLICATION_OVERLAY`,
   resizing the window between pill and pad. Reuses `GestureTouchpad` verbatim.
   Costs: a lifecycle bridge (~60 lines) and a second notification.
2. **Plain custom `View` with Canvas drawing.** No lifecycle bridge, but the
   pill, the wizard and the pad all become hand-drawn and hand-animated, and
   `GestureTouchpad` cannot be reused. Rejected: more code, worse visuals.
3. **Notification/QSTile only, no overlay.** Cheapest, no permission, but it is
   not an island and cannot pass touches through. Rejected.

## Design

### Host model (universal)

- `HostType` becomes `WINDOWS, ANDROID, OTHER`.
- `buttonOrderForHostType`: `WINDOWS -> W3C`, `ANDROID -> POSITIONAL`,
  `OTHER -> W3C` (the safe desktop convention).
- `profileForHostType`: `COMPOSITE` for all three — unchanged, one descriptor.
- `hostTypeFromStorage(null)` defaults to `OTHER`. `hostTypeForDeviceName` keeps
  the user's `current` type when it cannot classify a name (see Resolved 6), so a
  manual choice is never overwritten by an unknown host.
- Home keeps the manual choice, now three cards; Settings keeps its host picker.
- Labels and pairing instructions gain an `OTHER` case ("Other HID device").

### Overlay service

`IslandMouseService : Service`, foreground, `specialUse` type with a manifest
subtype property. It:- Reads `island_mouse_on` from the same `hid_gamepad` prefs.
- Adds one `ComposeView` to `WindowManager` with
  `TYPE_APPLICATION_OVERLAY | FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL`. The
  window is **pill-sized while collapsed** — that, not a flag, is what lets
  touches outside it reach the app underneath.
- Resizes the same window when expanded (`updateViewLayout`), never adds a second.
- Stops itself and removes the view when the pref turns off or the task is gone.

Compose in a service needs `LifecycleOwner` + `ViewModelStoreOwner` +
`SavedStateRegistryOwner` + `CompositionContext`; a small `OverlayLifecycleOwner`
provides them. It is disposed in `onDestroy`.

### Pill

- Collapsed: 104 × 34 dp, top-centre, 8 dp below the status bar.
- Colour is a pure function of `Status` (unit-testable):
  `Connected -> green`, `BluetoothOff -> red`, everything else -> amber.
- Tap opens the panel. Expanded it is the touchpad, ~92 % width × 38 % height.
- Swipe up collapses. Idle for 8 s with no touch collapses. Both collapse paths
  release every held input through the existing `releaseAllInputs()`.
- Only the animating states tick; no clock runs when collapsed and idle.

### Setup wizard

Shown inside the expanded panel when not `Connected`, in this order, skipping
steps already satisfied:

1. Bluetooth off -> "Turn on Bluetooth" (`ACTION_REQUEST_ENABLE`).
2. Not registered -> "Enable HID" (the same `HidRuntime.get()` path the app uses).
3. Registered but no host -> bonded-device list, tap to `connect()`.

The list is lenient: plausible hosts first, every bonded device as fallback, so
nothing the user paired can vanish.

### Touchpad

`GestureTouchpad` with its existing callbacks wired to `HidRuntime.get(context)`:
`onMouseState`, `onKeyboardState`, `onConsumerState`, `onReleaseAllInputs`.
Glow stays off by default in the overlay: it is decoration on a floating panel.

### Toggle surface

- Settings: "Island Mouse" switch with a permission line; if
  `canDrawOverlays()` is false, the switch opens the system grant screen and
  stays off until granted.
- Notification: one action on the Island Mouse notification ("Turn off").
  Accepted cost: while both HID and Island Mouse run, the user sees two
  notifications.
- Service type is `specialUse`, not `connectedDevice`. A sideloaded app does not
  have to justify the type to a store, and the pill must be able to run with HID
  off (where `connectedDevice` would be a false claim). `connectedDevice` would
  fit a Bluetooth-first service better; it is not required and is not used.

### Widget (step 2, planned now)

`IslandWidgetProvider` toggles the same `island_mouse_on` pref and asks
`IslandMouseService` to start or stop. Open question to test on the phone, not
to assume: whether an `AppWidgetProvider.onUpdate` tap may start a `specialUse`
foreground service while the app is in the background. A widget tap is user
interaction, so it should be exempt, but Android has tightened background-start
rules repeatedly and this must be proven on the target device before the widget
ships. If it is blocked, the fallback is a `PendingIntent` into a transparent
trampoline activity that starts the service and finishes immediately.

### Files

- new: `IslandMouseService.kt`, `IslandPill.kt`, `IslandPanel.kt`,
  `OverlayHost.kt` (lifecycle bridge), `IslandState.kt` (colour + copy),
  `IslandMouseTest.kt`
- changed: `AndroidManifest.xml`, `GamepadState.kt` (HostType), `GamepadProfiles.kt`,
  `HostGestureMapping.kt`, `HomePanel.kt`, `GamepadScreen.kt` (labels, settings
  section), `MainActivity.kt` (toggle + permission), `GamepadProfileTest.kt`,
  `HostTypeSelectionTest.kt`

## Decisions made here

- Compose overlay, not a hand-drawn View.
- Pill-sized window for pass-through; no full-screen touch interceptor.
- `OTHER` uses the W3C button order.
- A separate `IslandMouseService` rather than folding the overlay into
  `HidControllerService`, because the pill must exist while HID is off.
- Widget deferred to step 2.

## Resolved after review

Each of these was an open question; the resolution is a builder call, recorded
so it can be argued with rather than rediscovered.

1. **Pill lifetime vs our own app.** The pill is hidden while `MainActivity` is
   in the foreground and shown again on pause. The controller app already has
   that surface, and a pill floating over its own top bar would collide with
   the status text and the Devices/Settings controls. "Task is gone" therefore
   means the process is gone, not "a different app came forward"; the service
   is `stopWithTask=false` so switching apps does not kill it.
2. **Missing `BLUETOOTH_CONNECT` during setup.** Only an `Activity` can raise
   the runtime request, and `HidControllerService` is what actually holds
   registration across app exit. So the wizard does not register HID itself:
   - if the permission is granted and the service is running, step 2 is a real
     "Enable HID" that flips `hid_enabled` and starts `HidControllerService`;
   - if the permission is missing, step 2 becomes "Finish setup in the app" and
     opens `MainActivity`, where the existing request flow runs.
   Either way the wizard never lies about having enabled HID.
3. **Collapse target.** A dedicated 28 dp handle strip along the top of the
   expanded panel, not the pad body. A one-finger drag on the pad is already
   `Move` in `TouchpadGestureRecognizer`, so collapsing from the pad would make
   it impossible to move the cursor upward. The strip is chrome, not a new pad
   gesture, so the non-goal holds.
4. **Phones that cannot do HID at all** (`Status.Unsupported`). A terminal
   state: the pill turns muted grey, tapping shows one explanatory line, and no
   wizard step is offered. Amber specifically means "actionable", and an
   unactionable phone is not that.
5. **Three-finger swipes on `OTHER`.** `None`. No chord is correct across
   macOS, Linux, TVs and consoles; firing a Windows chord at an unknown host is
   a wrong keystroke, which is worse than a no-op. Users who want chords pick
   Windows or Android manually.
6. **Auto-detection vs the manual choice.** `hostTypeForDeviceName` falls back
   to the user's `current` type, as its contract already says. `OTHER` is the
   default only when nothing was ever stored. Connecting to "Jack's laptop"
   must not silently overwrite a manual Windows selection.
7. **Reboot.** No boot receiver: `targetSdk 37` restricts starting a
   `specialUse` foreground service from `BOOT_COMPLETED`, and a receiver that
   cannot start the service is worse than none. `island_mouse_on` stays
   persisted and the service starts whenever the app is opened; the Settings
   copy says so.

## Left to the builder

- Exact pill/panel dimensions and the collapse animation.
- Whether the 8 s idle timeout is right (tunable constant).
- The notification channel's naming and priority.
