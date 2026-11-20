# NotchPad Widget Visual Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give the home-screen NotchPad widget the supplied notch-style look while keeping the existing single-source toggle logic.

**Architecture:** The widget remains a non-exported `AppWidgetProvider` that renders from `notchPadOn(context)` and toggles through `NotchPadWidgetToggleActivity`. Only resources and `RemoteViews` setup change. A tiny pure label helper gives the change a TDD gate.

**Tech Stack:** Kotlin, Android XML widgets / RemoteViews, drawable shapes, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-20-notch-widget-visual-redesign-design.md`

## Global Constraints
- State authority stays `hid_gamepad` / `island_mouse_on` via `notchPadOn()` / `setNotchPad()`.
- Widget tap must stay on the invisible isolated `NotchPadWidgetToggleActivity`; no foreground-service action from the receiver.
- Receiver stays `exported=false`; manifest unchanged.
- No new prefs, no HID/pill/notification behaviour changes.
- All unit tests pass; lint and assemble clean.

## Review Focus
- Widget off/on preview shows the correct card, notch pill and label.
- Tapping anywhere on the widget flips state without revealing the app (already verified behaviour must not regress).
- Widget state follows a toggle made in Settings or by the notification (refresh path unchanged).
- 2x2 size hint works while older launchers ignore `targetCellWidth/Height`.
- No duplicate pref or service action introduced.

---

### Task 1: Adopt the notch visuals (TDD for the label helper)

**Files:**
- Create: `app/src/test/kotlin/com/hidgamepad/WidgetLabelTest.kt`
- Create: `app/src/main/res/drawable/widget_card_on.xml`, `widget_card_off.xml`, `widget_pill_on.xml`, `widget_pill_off.xml`, `widget_led.xml`
- Create: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/res/layout/island_widget.xml`, `app/src/main/res/xml/island_widget_info.xml`, `app/src/main/kotlin/com/hidgamepad/IslandWidgetProvider.kt`
- Modify: `docs/superpowers/specs/2026-11-20-notch-widget-visual-redesign-design.md` only if a decision changes

**Interfaces:**
- Consumes: `notchPadOn(context)`, `NotchPadWidgetToggleActivity`, `IslandWidgetProvider.updateAll(context)`.
- Produces: `widgetStateLabel(on: Boolean): String`; resource IDs `widget_root`, `widget_pill_off`, `widget_pill_on`, `widget_state`.

**Steps**

- [ ] **Step 1: Write the failing test** in `WidgetLabelTest.kt`:
```kotlin
@Test fun `widget state label matches on and off`() {
    assertEquals("On", widgetStateLabel(true))
    assertEquals("Off", widgetStateLabel(false))
}
```

- [ ] **Step 2: Run it to confirm it fails**
Run: `.\gradlew.bat testDebugUnitTest --tests '*WidgetLabelTest'`
Expected: FAIL, unresolved `widgetStateLabel`.

- [ ] **Step 3: Add the pure helper**
In `IslandWidgetProvider.kt` add top-level `fun widgetStateLabel(on: Boolean): String = if (on) "On" else "Off"`.

- [ ] **Step 4: Add the resources**
Drawables: card off `#F0141416`, card on `#185FA5`, radius 28dp; pill off 22dp black oval; pill on 80dp black rounded rect radius 11dp; LED 8dp oval `#7BC043`.
Layout: 2x2 dark card root `@+id/widget_root`, notch `FrameLayout` at top centre with `@+id/widget_pill_off` and `@+id/widget_pill_on` (LED ImageView inside, initially `gone`), bottom `TextView` title from `@string/widget_title` and `@+id/widget_state` from `@string/widget_off`.
Info: `minWidth=110dp`, `minHeight=110dp`, `targetCellWidth=2`, `targetCellHeight=2`, `previewLayout=@layout/island_widget`, `description=@string/widget_description`, `resizeMode=none`.
Strings: `widget_title`, `widget_on`, `widget_off`, `widget_description`.

- [ ] **Step 5: Wire the provider**
In `updateOne`, replace the single label call with: background resource on `widget_root` (`widget_card_on/off`), visibility of `widget_pill_off`/`widget_pill_on`, and `setTextViewText(R.id.widget_state, widgetStateLabel(on))`. Keep the existing `setOnClickPendingIntent(R.id.widget_root, togglePendingIntent(context))` unchanged.

- [ ] **Step 6: Run the test to confirm it passes**
Run: `.\gradlew.bat testDebugUnitTest --tests '*WidgetLabelTest'`
Expected: PASS.

- [ ] **Step 7: Commit**
```bash
git add app/src/main/res app/src/main/kotlin/com/hidgamepad/IslandWidgetProvider.kt app/src/test/kotlin/com/hidgamepad/WidgetLabelTest.kt docs/superpowers/specs/2026-11-20-notch-widget-visual-redesign-design.md docs/superpowers/plans/2026-11-20-notch-widget-visual-redesign.md
git commit -m "feat(widget): adopt notch-style widget visuals"
```

---

### Task 2: Full verification

**Steps**

- [ ] **Step 1:** Run `.\gradlew.bat testDebugUnitTest --rerun-tasks assembleDebug lintDebug`; expected BUILD SUCCESSFUL, all tests green.
- [ ] **Step 2:** Install on the connected phone and confirm the widget preview shows the new card/notch and that a tap still flips state without surfacing MainActivity. If the phone is locked/unavailable, record the check as deferred.
