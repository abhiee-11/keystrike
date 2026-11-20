# Widget LED follows the real HID connection

The home-screen widget's LED currently stays green whenever NotchPad is On. Make it reflect the
actual host connection: **green when a host is connected, red otherwise**, matching the pill's
connected / action-needed colours.

## Approach
- `HidControllerService` observes the process-wide `HidRuntime.status` flow, writes a boolean
  `hid_connected` pref on change, and refreshes all widget instances. This works even when the app
  UI is closed, because the service is already the owner of the HID registration.
- `IslandWidgetProvider` reads that pref and sets the LED image resource; it keeps its single
  `island_mouse_on` state source and the isolated activity trampoline for taps.
- A pure `widgetLed(connected)` helper plus unit test make the colour rule explicit.

## Non-goals
- No change to the pill's own colour mapping, HID logic, or the widget's toggle behaviour.
- The widget still only reflects state; it never starts a foreground service from the receiver.
