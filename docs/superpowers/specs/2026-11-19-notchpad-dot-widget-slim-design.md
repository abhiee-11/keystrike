# NotchPad: off-centre dot, invisible widget toggle, slimmer pill

Three small fixes to the collapsed island and its home-screen toggle.

## Why
- The coloured status dot is placed 8 dp past the reported cutout rectangle. On phones where that
  rectangle is wider than the visible lens, the dot lands on camera glass and disappears. The user
  asked for the dot to sit off-centre, on solid black.
- Tapping the widget brings `MainActivity` up behind the transparent toggle activity, so the app
  visibly opens on every on/off tap. The toggle must stay invisible.
- The resting pill cannot go below 24 dp and is floored by the camera-hole height, so it never reads
  as slim as an iPhone Dynamic Island.

## Goals
- Dot pinned toward the pill's right tip, with fixed clearance from the camera, never under the lens.
- Widget tap toggles state with no visible app activity.
- Pill can be thinner, default thinner, while still covering the camera.

## Non-goals / anti-goals
- Do not control any physical phone LED — only the dot we draw.
- Do not let a thinner pill expose the camera cutout (keep the hole-height floor).
- Do not change dot colour semantics, HID logic, or the toggle's pref/service flow.

## Approaches
1. **Pin dot by right inset (chosen).** Compute `dotStart` as `pill width - dot - right inset`
   instead of `pad + hole.width + gap`. One rule for every cutout branch, independent of the hole
   rectangle. Simple, testable, works when no cutout is reported.
2. Push dot further past the hole — rejected: still tied to a rectangle that can be wrong, and
   would need an ever-growing gap on wide/bar cutouts.
3. Detect the visible lens via camera APIs — rejected: overkill, fragile, needs permissions.

Widget: give `NotchPadWidgetToggleActivity` its own task (`taskAffinity=""` + `singleInstance`) in the
manifest so finishing it returns to the previous task instead of revealing `MainActivity`.

Slim: lower `PILL_HEIGHT_DP_RANGE` to `16..64`, default pref `34f -> 26f`, and `PILL_HEIGHT_DP 24 -> 22`;
keep `tall = max(height, hole.height)` so the camera stays covered.

## Details left to the implementer
- Update the pure-logic placement tests for the new `dotStart` rule (TDD: red then green).
- Reconfirm on device that a widget tap no longer surfaces `MainActivity` (UI hierarchy / focus).
- Do not claim slimness on the tablet if it has no cutout — the floor only binds on cutout devices.
