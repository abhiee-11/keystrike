# KEYSTRIKE

Standalone Android Bluetooth HID payload IDE (`com.keystrike`).

## What is implemented (P1 vertical slice + core tools)

- 4-tab portrait UI: **Studio / Library / Execute / Settings** (dark crimson theme).
- KEYSTRIKE language v1: `REM`, `TEXT`, `TEXTLN`, `KEY`, `COMBO`, `HOLD`, `RELEASE`, `WAIT`, `REPEAT/END`, `PARAM`, `LET`, `MOUSE MOVE/CLICK/SCROLL`.
- Real parser/compiler/interpreter pipeline (UI never sends HID directly).
- Typing compiler with US/UK/DE/FR layouts; unsupported chars reported (never silently substituted).
- `HidSink` abstraction with `RecordingSink` (dry-run/tests) and `BluetoothHidSink` (Android Bluetooth HID).
- Execution engine: run/stop, events, warnings/errors, releaseAll on cancel/error.
- Studio: editor, line numbers, mobile key strip, save/validate/run dry-run, output + recorded report bytes.
- Library: create/open/rename/duplicate/delete scripts, DuckyScript import + convert, export all.
- Execute: explain payload, dry-run or Bluetooth mode, connect/disconnect host, live log.
- Settings/workspaces: layout selection, Docs, Host registry, Snapshots, Debugger (step/run), Console, Keystroke inspector.
- Auto snapshot before run.

## Build

```powershell
cd keystrike
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug
.\gradlew.bat test
```

APK: `keystrike/app/build/outputs/apk/debug/app-debug.apk`

## Verification status

- JVM tests green: parser, typing compiler, recording sink, execution engine, validator, Ducky import.
- Android debug APK assembles.
- **Bluetooth HID delivery requires device verification** (pair phone to a host, connect from Execute/Hosts, run in Bluetooth mode). Dry-run is fully verifiable on-machine.

## Safety

- No silent character substitution.
- No background re-execution after app restart.
- Stop/cancel releases held inputs (best effort).
- Real execution requires explicit user action.
