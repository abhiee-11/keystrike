# NotchPad gesture scope: keep only three gestures

Short change to the floating touchpad's gesture recognizer and its on-screen help text.

## What the user asked
Remove pinch-to-zoom. Keep only:
- double-tap → right click
- two-finger tap → left click
- two-finger drag → scroll

## What stays (my call, stated)
One-finger movement is the basic pointer, not a gesture, so it stays. Single-finger tap no longer
clicks; the double-tap supplies right click and the two-finger tap supplies left click.

## What is removed
- Pinch/zoom action emission.
- Double-tap-then-drag hold.
- Three-finger tap and three-finger swipe actions.
- The corresponding help text lines. The legacy `Zoom`/`Host` action types and bridge branches are
  left untouched because they are outside the requested field and have no producer now.

## Non-goals
- No changes to HID descriptors, host profiles, WASD, pill placement, widget or notifications.
- No device verification (phone unavailable); correctness rests on unit tests and build/lint.

## Verification
Rewrite the pure recognizer tests to pin the three surviving gestures and absence of the removed
ones, then run the full suite, assemble and lint.
