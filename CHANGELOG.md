# Changelog

Versioning is `versionName` (marketing) and `versionCode` (the number Android compares when
installing an update). Both live in `app/build.gradle.kts`.

## 1.2 — versionCode 3

NotchPad, the floating pill and gesture touchpad, becomes worth using on a phone that is not the
one it was built on.

### Added

- **NotchPad** — a black pill anchored to the camera cutout, with a status dot: green means a host
  is connected, amber means setup is needed, red means Bluetooth is off, grey means this phone
  cannot present a HID device at all.
- **Settings → NotchPad** — its own page (switch, explanation, position controls), instead of a
  stray switch on the Settings list.
- **Live preview** — the NotchPad page draws the real screen and cutout with the pill on it, and
  updates while the position sliders move.
- **Battery guidance** — one plain sentence and a button that opens this app's battery setting, for
  phones whose battery manager stops background services.
- **Home-screen widget** — one tap toggles NotchPad; the tap opens a transparent activity so the
  service starts from a foreground context on every ROM.

### Fixed

- The overlay crashed on attach with `ViewTreeLifecycleOwner not found`: the lifecycle owners were
  installed on the inner `ComposeView` while Compose resolves its recomposer from the window root.
- **The pill never reached the camera hole.** The window asked for `y=0` but the window manager
  fitted it below the status bar, so the pill sat at the status bar's lower edge. The overlay now
  carries `FLAG_LAYOUT_IN_SCREEN` and draws on the cutout.
- **The custom position could not cover the cutout either** — its drop was measured from below the
  status bar. It is now measured from the top of the screen, so drop 0 sits on the camera.
- **A corner cutout** used to place a pill half off the glass. It now falls back to top centre
  under the status bar, deliberately, as a tested rule.
- **The pill could park on the gesture bar** at maximum drop. It is clamped against the real
  navigation-bar inset.
- **The pill's tap target was 34 dp.** The window now guarantees 48 dp while the pill keeps its
  drawn height, and the extra band grows downward so the anchor never moves.
- **Android 9 never saw the cutout**, because only WindowMetrics and Display.getCutout() were read.
  The view's WindowInsets is now a cutout source too, which is the only one that exists on API 28.
- **Settings leaked drags to the touchpad underneath.** A drag on the empty margin beside the sheet
  moved the host cursor; the sheet now swallows input the way the report panel already did.
- Host Bluetooth names were written to logcat in every build. Release builds now log the word
  "host"; debug builds keep the name.

### Changed

- One composite HID descriptor for every host; Windows button order is applied to the report, not
  to the descriptor, so changing host type no longer needs a re-pair.
- A generic "Other HID device" host type, and a fresh install defaults to it instead of Windows.
  A manual host choice is never overwritten by an unknown Bluetooth name.
- Release builds compile an empty ntfy topic, so a distributed APK cannot be used to read or spam
  problem reports.
- The manifest declares `android.hardware.bluetooth` as required and the touchscreen as optional,
  so Play filtering is intentional.

### Known issues

See the "Known limits" and "Known issues" sections of `README.md`. In short: HID support depends on
the phone's Bluetooth stack (some vendors ship it broken), battery managers can kill the service,
the pill is portrait only, and the tablet-to-PC HID pairing remains unresolved.

## 1.1 — versionCode 2

- Composite HID profile for every host, plus the generic OTHER host type.
- Report-a-problem page, WASD page, pad glow, touchpad gestures.

## 1.0 — versionCode 1

- First working controller: Bluetooth HID gamepad, mouse and keyboard modes.
