# NotchPad home-screen widget: notch-style visual redesign

Short design for adopting the supplied `notchpad-widget.zip` look into the existing NotchPad widget.

## What the zip provides
A 2x2 widget preview with a dark rounded card, a small notch/pill at the top (off: tiny dot-shaped
capsule; on: wider capsule with a red LED dot), and "NotchPad / On|Off" text at the bottom. It
supplies an XML layout, five drawables, widget info, strings, a provider and a service snippet.

## Why we cannot copy it verbatim
- Its provider keeps a second state source (`notchpad_prefs` / `notch_enabled`). NotchPad already
  has one authority: `hid_gamepad` / `island_mouse_on`, read through `notchPadOn()` and changed only
  by `setNotchPad()`. Two sources would drift.
- Its tap uses `PendingIntent.getForegroundService` to a service action. Android 12+ blocks
  background foreground-service starts, so the existing transparent activity trampoline
  (`NotchPadWidgetToggleActivity`, isolated task) must stay.
- Its receiver is `exported=true`; ours is deliberately `false`.

## Chosen approach
Keep all existing widget logic, swap only the visuals:
- Replace `res/layout/island_widget.xml` with the supplied notch-style layout, adapted to our IDs
  and string resources.
- Add the supplied drawables under our own names, adapting the LED to our current dot semantics
  (green connected / red action needed / grey unsupported) if state colours are available in the
  RemoteViews; otherwise use a single red LED as supplied.
- Keep `IslandWidgetProvider` toggling through `NotchPadWidgetToggleActivity` and rendering from
  `notchPadOn(context)`.
- Update `island_widget_info.xml` to the 2x2 size hint (`targetCellWidth/Height` on 31+,
  `minWidth/minHeight` fallback) while keeping `updatePeriodMillis=0` and no resize.
- Keep the receiver `exported=false` and the manifest untouched.

## Non-goals
- No new prefs, no service action, no change to pill/HID/notification behaviour.
- No physical LED or camera-notch behaviour; this is only the home-screen widget preview.

## Verification
Build/lint/full unit suite, then install and confirm the widget preview shows the new card and a
tap still flips state without surfacing the app.
