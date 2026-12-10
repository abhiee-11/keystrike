# KEYSTRIKE

Standalone Android Bluetooth HID payload IDE (`com.keystrike`).

## What is implemented

**Language and execution spine (pure-JVM modules, unit tested)**
- KEYSTRIKE language v1: `REM`/`#`/`//`, `TEXT`, `TEXTLN`, `KEY`, `COMBO`, `HOLD`, `RELEASE`, `WAIT`/`DELAY`/`SLEEP`, `REPEAT/END`, `PARAM`, `LET`/`SET`, `MOUSE MOVE/CLICK/SCROLL`.
- Real pipeline: lexer → parser → AST → typing compiler → interpreter → `HidSink`. The UI never builds HID bytes.
- US/UK/DE/FR character maps plus extension-supplied layouts; unsupported characters are reported with line numbers, never silently substituted.
- Execution engine with pause/resume/cancel, step limits, event stream, and `releaseAll` on cancel or error.
- Debug session with breakpoints, single-stepping, `REPEAT` expansion, loop iteration/depth metadata and variable inspection.
- Validation: syntax + static checks (missing `END`, bad key names, out-of-range mouse deltas, empty loops) and host-OS advice.
- DuckyScript import/conversion.

**App**
- 4 bottom tabs: **Studio / Library / Execute / Settings**, dark crimson theme, portrait.
- Studio: syntax highlighting, multi-tab editing, autocomplete chips, find/replace, key strip, command palette (comment toggle, indent, trim, snippets), validate, save, dry-run, recorded report bytes.
- Library: search by name or content, create (validated names), open, duplicate, rename, delete, DuckyScript import, export all.
- Execute: byte explainer, dry-run or Bluetooth mode, host connect/disconnect, emergency stop.
- Workspaces: Templates, Docs, Host registry, Snapshots, Debugger (breakpoints/steps/variables), Console (font + colour), Keystroke inspector, Run history, Run queue, Extensions, Backup/Restore.
- Settings: keyboard layout, target OS profile (with per-OS modifier translation), default delay, console appearance.
- Persistence: files for scripts/snapshots, TSV for history, SharedPreferences for settings and hosts; zip backup that restores all of it.
- Data-only extensions: manifest validation, snippet injection into the command palette, JSON keyboard layouts.

## Module layout

```
:language       lexer, parser, AST          (JVM + tests)
:typing         layouts, text→HID compiler  (JVM + tests)
:hid            HidSink contract, models    (JVM + tests)
:hid-testing    RecordingSink               (JVM + tests)
:execution      interpreter, debug session  (JVM + tests)
:validation     validator, Ducky import     (JVM + tests)
:compatibility  OS profiles and advice      (JVM + tests)
:storage        TSV codec                   (JVM + tests)
:host-registry  saved hosts + codec         (JVM + tests)
:console        HID report formatting       (JVM + tests)
:projects       script naming rules         (JVM + tests)
:editor         text/caret operations       (JVM + tests)
:debugger       step flattening             (JVM + tests)
:extensions     manifest + snippet rules    (JVM + tests)
:library        script search/statistics    (JVM + tests)
:documentation  language reference data     (JVM + tests)
:app            Compose UI, stores, Bluetooth HID sink
```

## Build

```powershell
cd keystrike
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat test
.\gradlew.bat :app:assembleDebug
```

APK: `keystrike/app/build/outputs/apk/debug/app-debug.apk`

## Verification status

- 18 JVM test suites (96 tests) pass via `.\gradlew.bat test`, covering parser (including negative mouse deltas), typing compiler, recording sink, interpreter, debug stepping, validator, OS advice, TSV/host codecs, text edits, naming, search, report formatting, manifest rules, the language reference, and every built-in template (each one must parse, validate and compile).
- Android debug APK assembles.
- **Not verified on hardware:** actual Bluetooth HID delivery needs a phone paired to a host. Pair the host, enter its MAC in Execute or Hosts, connect, then run in Bluetooth mode. Dry-run exercises the identical pipeline and is verifiable without a device.

## Known limits

- No automatic Bluetooth discovery: the host MAC is entered manually (Android's discovery API cannot reliably resolve paired HID hosts for this profile).
- Storage is file/TSV based, not Room.
- No code folding, no release signing, no instrumentation tests yet.
- Extensions are data-only by design (no code execution).

## Safety

- No silent character substitution.
- No background re-execution after app restart.
- Stop/cancel releases held inputs.
- Real execution requires explicit user action.
