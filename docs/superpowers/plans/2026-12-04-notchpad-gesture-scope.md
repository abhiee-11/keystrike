# NotchPad Gesture Scope Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reduce the floating touchpad to three gestures: double-tap right click, two-finger tap left click, two-finger scroll, with one-finger pointer movement retained.

**Architecture:** All behaviour lives in the pure `TouchpadGestureRecognizer`; the HID bridge and the rest of the app are untouched. Tests pin the new mapping and the absence of zoom/three-finger actions.

**Tech Stack:** Kotlin, JUnit4, Jetpack Compose (help text only).

**Spec:** `docs/superpowers/specs/2026-12-04-notchpad-gesture-scope-design.md`

## Global Constraints
- Only gesture recognizer, its tests and on-screen gesture help text change.
- No HID descriptor, host/profile, WASD, pill, widget or notification changes.
- No device available; verification is unit tests + build + lint.

## Review Focus
- Double tap within 300 ms emits exactly one right click.
- Single tap emits nothing; a late second tap is not a double tap.
- Two-finger tap emits left click; two-finger drag scrolls without clicking.
- Pinch movement emits no zoom actions; three fingers emit no actions.
- Help text matches the surviving gestures.

---

### Task 1: Rewrite the recognizer tests (TDD)

**Files:** `app/src/test/kotlin/com/hidgamepad/TouchpadGestureTest.kt`, `TouchpadGesturePipelineTest.kt`

**Steps**
- [ ] Replace single-tap expectations with `emptyList()`.
- [ ] Add double-tap → `PadAction.Click(2)` and late-second-tap → no click.
- [ ] Change two-finger tap expectations from `Click(2)` to `Click(1)`.
- [ ] Replace zoom tests with no-action pinch tests; replace three-finger action tests with no-action tests; replace drag-hold tests with `tick`/`reset` emitting nothing.
- [ ] Update pipeline test: two-finger tap → `0x01`, one-finger tap → no press, double tap → `0x02`.
- [ ] Run the named tests; expect FAIL because the recognizer still emits old actions.

### Task 2: Change the recognizer and help text

**Files:** `app/src/main/kotlin/com/hidgamepad/TouchpadGestures.kt`, `GamepadScreen.kt`

**Steps**
- [ ] Remove pinch, drag-hold and three-finger action emission; remove `tick`/`reset` output.
- [ ] On one-finger tap lift: emit `Click(2)` if it is a second tap inside `DOUBLE_TAP_WINDOW_MS`, otherwise remember the tap and emit nothing.
- [ ] On two-finger tap lift: emit `Click(1)`.
- [ ] Keep one-finger pointer movement and two-finger scroll unchanged.
- [ ] Replace the help strings with "double-tap = right click · 2-finger tap = left click · 2-finger drag = scroll".
- [ ] Run the tests from Task 1; expect PASS.

### Task 3: Verify and commit

- [ ] Full `testDebugUnitTest --rerun-tasks assembleDebug lintDebug`.
- [ ] Commit with the design and plan docs.
