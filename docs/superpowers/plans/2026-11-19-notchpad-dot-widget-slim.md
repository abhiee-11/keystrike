# NotchPad Dot, Widget and Slimness Implementation Plan

> Update after implementation: the user later chose the dot on the pill's **left** tip. Task 1's
> right-tip values were superseded by a follow-up change using `DOT_START_INSET_DP = 10`; the spec
> reflects the final left-tip decision.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Move the island's status dot off the camera to the pill's right tip, keep the widget toggle invisible, and let the pill be thinner.

**Architecture:** The dot's x is a pure placement value in `IslandPlacement.kt`, consumed by both the overlay and the Settings preview, so it is changed there with unit tests. Pill height is likewise derived from constants and stored prefs. The widget leak is a manifest task-affinity issue, so it is a direct manifest edit verified on device.

**Tech Stack:** Kotlin, Jetpack Compose, Android overlay window, JUnit4 unit tests, adb/uiautomator device checks.

**Spec:** `docs/superpowers/specs/2026-11-19-notchpad-dot-widget-slim-design.md`

## Global Constraints
- Keep the dot colour mapping unchanged; only its position changes.
- Keep `tall = max(height, hole.height)` so the pill still covers the camera cutout.
- Never put device serials, MACs, or Bluetooth names into tracked files or logs.
- Preserve `host_type_manual`, HID logic, and the `setNotchPad` pref/service flow untouched.
- All unit tests must pass before claiming done; use TDD (failing test first) for pure logic.

## Review Focus
- A pill with no reported cutout (fallback) — dot must still be off-centre, not on the camera.
- A pill whose height is at the 16 dp floor — dot must stay inside the rounded end and not be clipped.
- Widget tap while `MainActivity` was recently in the task — toggling must not reveal the app.
- A custom pill at minimum width (48 dp) — dot must not overrun the right cap.
- Settings preview must show the same off-centre dot the overlay draws.

---

### Task 1: Pin the status dot to the right tip (TDD)

**Files:**
- Modify: `app/src/main/kotlin/com/hidgamepad/IslandPlacement.kt:29` (new constant), lines 70-122 and 324-344 (`dotStart` computations)
- Test: `app/src/test/kotlin/com/hidgamepad/IslandPlacementTest.kt`, `app/src/test/kotlin/com/hidgamepad/CornerCutoutTest.kt:53`

**Interfaces:**
- Consumes: `IslandPlacement(width, dotStart, ...)`, `DOT_DP = 7`, `MARGIN_DP = 6`, `density`
- Produces: `dotStart = width_of_that_branch - dp(DOT_DP) - dp(DOT_END_INSET_DP)` for every branch of `islandPlacement` and `islandCustomPlacement`

**Steps**

- [ ] **Step 1: Write the failing tests** in `IslandPlacementTest.kt` (density = 3f). Replace the three old dot assertions and add a minimum-width case:
```kotlin
// top punch hole: islandWidth = 186, dot = 21, end inset = 30
assertEquals("dot pinned near the right tip", 135, place.dotStart)
// no cutout fallback: width = 216
assertEquals("dot off camera centre", 165, place.dotStart)
// custom pill width 48dp: width = 144
assertEquals("dot near right tip on a narrow custom pill", 93, place.dotStart)
```
In `CornerCutoutTest.kt` change `assertEquals(97, place.dotStart)` to `assertEquals(165, place.dotStart)`.
Add `private const val DOT_END_INSET_DP = 10` expectations only through these numbers (do not import the private constant).

- [ ] **Step 2: Run the tests to confirm they fail**
Run: `.\gradlew.bat testDebugUnitTest --tests '*IslandPlacementTest' --tests '*CornerCutoutTest'`
Expected: FAIL with expected/actual mismatches on the four dot values.

- [ ] **Step 3: Implement the dot rule**
In `IslandPlacement.kt` add `private const val DOT_END_INSET_DP = 10` next to `DOT_DP`. In `islandPlacement`, compute `val endInset = dp(DOT_END_INSET_DP)`. Replace every `dotStart = ...` argument with the branch's own width minus `dot` minus `endInset`:
  - fallback branch uses `width`
  - `onTopEdge` branch uses `islandWidth`
  - `onLeftEdge`, `onRightEdge`, and final `else` branches use `width`
In `islandCustomPlacement`, use `width - dot - dp(DOT_END_INSET_DP)`. Leave all other placement fields unchanged.

- [ ] **Step 4: Run the tests to confirm they pass**
Run: `.\gradlew.bat testDebugUnitTest --tests '*IslandPlacementTest' --tests '*CornerCutoutTest'`
Expected: PASS.

- [ ] **Step 5: Commit**
```bash
git add app/src/main/kotlin/com/hidgamepad/IslandPlacement.kt app/src/test/kotlin/com/hidgamepad/IslandPlacementTest.kt app/src/test/kotlin/com/hidgamepad/CornerCutoutTest.kt
git commit -m "fix(notchpad): pin status dot to the right tip off the camera"
```

---

### Task 2: Allow a slimmer pill (TDD for pure logic)

**Files:**
- Modify: `app/src/main/kotlin/com/hidgamepad/IslandPlacement.kt:32` (`PILL_HEIGHT_DP`), line 303 (`PILL_HEIGHT_DP_RANGE`)
- Modify: `app/src/main/kotlin/com/hidgamepad/GamepadScreen.kt:1224` and `app/src/main/kotlin/com/hidgamepad/NotchPadService.kt:92` (default `34f`)
- Test: `app/src/test/kotlin/com/hidgamepad/IslandPlacementTest.kt` (lines 31, 52, 178)

**Interfaces:**
- Consumes: `PILL_HEIGHT_DP`, `PILL_HEIGHT_DP_RANGE`, `pillCustomizationFromStorage`
- Produces: default auto height `PILL_HEIGHT_DP = 22`, custom range `16..64`, stored-default `26f`

**Steps**

- [ ] **Step 1: Write the failing tests**
In `IslandPlacementTest.kt` change:
```kotlin
assertEquals("slim like a Dynamic Island: the hole, not hole plus a gap", 66, place.height)
assertEquals("the default height is slim", 66, place.height)
assertEquals(16, wild.heightDp)   // heightDp = 1f clamps to the new 16 floor
```

- [ ] **Step 2: Run the tests to confirm they fail**
Run: `.\gradlew.bat testDebugUnitTest --tests '*IslandPlacementTest'`
Expected: FAIL on the three height values.

- [ ] **Step 3: Implement the height changes**
In `IslandPlacement.kt` set `private const val PILL_HEIGHT_DP = 22` and `val PILL_HEIGHT_DP_RANGE = 16..64`. In `GamepadScreen.kt:1224` and `NotchPadService.kt:92`, change the stored default `34f` to `26f`. Do not touch `tall = max(...)` or `MAX_PILL_HEIGHT_DP`.

- [ ] **Step 4: Run the tests to confirm they pass**
Run: `.\gradlew.bat testDebugUnitTest --tests '*IslandPlacementTest'`
Expected: PASS.

- [ ] **Step 5: Commit**
```bash
git add app/src/main/kotlin/com/hidgamepad/IslandPlacement.kt app/src/main/kotlin/com/hidgamepad/GamepadScreen.kt app/src/main/kotlin/com/hidgamepad/NotchPadService.kt app/src/test/kotlin/com/hidgamepad/IslandPlacementTest.kt
git commit -m "feat(notchpad): lower the pill height floor and default"
```

---

### Task 3: Stop the widget toggle from revealing the app

**Files:**
- Modify: `app/src/main/AndroidManifest.xml:100-105`

**Interfaces:**
- Consumes: `NotchPadWidgetToggleActivity` (transparent, calls `setNotchPad`, finishes)
- Produces: activity isolated in its own task so finishing reveals the previous task, not `MainActivity`

**Steps**

- [ ] **Step 1: Edit the manifest**
Add two attributes to the `NotchPadWidgetToggleActivity` `<activity>` element:
```xml
android:taskAffinity=""
android:launchMode="singleInstance"
```
Keep `exported="false"`, `excludeFromRecents="true"`, `noHistory="true"` and the translucent theme.

- [ ] **Step 2: Rebuild and install**
Run: `.\gradlew.bat assembleDebug` then `adb install -r "app\build\outputs\apk\debug\app-debug.apk"`
Expected: BUILD SUCCESSFUL and `Success`.

- [ ] **Step 3: Verify on device**
From the home screen, read the widget label, tap it, then check focus:
Run: `adb shell uiautomator dump /sdcard/np-w.xml >$null; adb shell cat /sdcard/np-w.xml | Select-String 'NotchPad:'`; then `adb shell input tap <widget centre>`; then `adb shell dumpsys window | Select-String 'mCurrentFocus'`
Expected: label flips between `NotchPad: ON` and `NotchPad: OFF`, and `mCurrentFocus` remains the launcher (`com.zui.launcher` / `com.android.launcher3`), never `com.hidgamepad/.MainActivity`.

- [ ] **Step 4: Commit**
```bash
git add app/src/main/AndroidManifest.xml
git commit -m "fix(notchpad): isolate widget toggle in its own task"
```

---

### Task 4: Full verification

**Files:** none

**Steps**

- [ ] **Step 1: Full test and build**
Run: `.\gradlew.bat testDebugUnitTest --rerun-tasks assembleDebug lintDebug`
Expected: BUILD SUCCESSFUL, all unit tests green.

- [ ] **Step 2: Count tests and scrub secrets**
Report the test/failure/error counts from `app/build/test-results/testDebugUnitTest`. Run the secret grep for PIN/serials/MACs. Expected: 0 failures, 0 errors, no matches.

- [ ] **Step 3: Confirm clean tree**
Run: `git status --short`. Expected: empty.
