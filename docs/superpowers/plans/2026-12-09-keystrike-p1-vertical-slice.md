# KEYSTRIKE P1 Vertical Slice Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship a compiling KEYSTRIKE Android app (separate project under `keystrike/`) with a real language/typing/execution spine, RecordingSink dry-run, Bluetooth HidSink adapter, 4-tab UI, and JVM tests green.

**Architecture:** Multi-module Gradle (Kotlin, Compose, Room/DataStore). `:language` parses KEYSTRIKE v1 into AST/plan; `:typing` maps text/keys to HID reports via layout models; `:execution` runs plans against `HidSink`; `:hid-testing` records reports; `:hid` wraps Android Bluetooth HID; `:app` wires UI. Manual DI via `AppContainer`.

**Tech Stack:** Kotlin, AGP 8.x, Jetpack Compose Material 3, Coroutines/Flow, Room (KSP), DataStore, JUnit4.

**Spec:** `docs/superpowers/specs/2026-12-09-keystrike-design.md`

## Global Constraints

- Package/app: `com.keystrike` (standalone; do not touch HidGamepad `com.hidgamepad`).
- minSdk 28, target/compileSdk 35, Java/Kotlin 17 (stable toolchain on this machine).
- UI never sends HID directly; all input goes through `HidSink`.
- Parser independent of UI/Android; interpreter independent of Bluetooth.
- RecordingSink and BluetoothHidSink implement same `HidSink`.
- Dry-run uses real parser/compiler/execution pipeline + RecordingSink.
- Never silently substitute unsupported chars; report unsupported.
- No fake success/placeholder actions; every visible action wired or honestly disabled with reason.
- Portrait-first dark crimson theme (#0A0A0C bg, #141418 surface, #C1121F accent).

## Review Focus

- Unsupported char in TEXT (e.g. `é` on US layout) -> reported as UNSUPPORTED diagnostic, no wrong report emitted.
- Execution stop mid-script -> releases held keys via `releaseAll()` and emits CANCELLED.
- Empty/whitespace script -> validation error, no HID traffic.
- Unknown command/key name -> parse/compile error with line number.
- Bluetooth not connected on real run -> clear error state, no crash.

---

### Task 1: Gradle skeleton + modules

**Files:**
- Create: `keystrike/settings.gradle.kts`, `keystrike/build.gradle.kts`, `keystrike/gradle.properties`, `keystrike/app/build.gradle.kts`, `keystrike/app/src/main/AndroidManifest.xml`
- Create module build files: `keystrike/language/build.gradle.kts`, `keystrike/typing/build.gradle.kts`, `keystrike/hid/build.gradle.kts`, `keystrike/hid-testing/build.gradle.kts`, `keystrike/execution/build.gradle.kts`, `keystrike/storage/build.gradle.kts`, `keystrike/console/build.gradle.kts`, `keystrike/validation/build.gradle.kts`
- Copy wrapper: `keystrike/gradlew`, `keystrike/gradlew.bat`, `keystrike/gradle/wrapper/*`

**Interfaces:**
- Produces: `:app` depends on all modules; JVM modules (`language,typing,execution,hid-testing,validation,console`) are pure Kotlin/JVM; `hid,storage,app` are Android.

- [ ] **Step 1:** Create settings/build files declaring modules and versions (AGP 8.7.3, Kotlin 2.0.21, compose plugin, KSP).
- [ ] **Step 2:** Copy Gradle wrapper from root.
- [ ] **Step 3:** Run `.\gradlew.bat projects` in `keystrike/` — Expected: BUILD SUCCESSFUL listing modules.
- [ ] **Step 4:** Commit skeleton.

### Task 2: HID contract + RecordingSink

**Files:**
- Create: `keystrike/hid/src/main/kotlin/com/keystrike/hid/HidSink.kt`
- Create: `keystrike/hid/src/main/kotlin/com/keystrike/hid/Models.kt`
- Create: `keystrike/hid-testing/src/main/kotlin/com/keystrike/hidtesting/RecordingSink.kt`
- Test: `keystrike/hid-testing/src/test/kotlin/com/keystrike/hidtesting/RecordingSinkTest.kt`

**Interfaces:**
- Produces: `interface HidSink { val state: StateFlow<ConnectionState>; suspend fun connect(device: HostDevice): Result<Unit>; suspend fun send(report: HidReport): Result<Unit>; suspend fun releaseAll(); suspend fun disconnect() }`
- Produces: `data class HidReport(val kind: ReportKind, val bytes: ByteArray, val label: String = "")`, `enum class ReportKind{KEYBOARD,MOUSE,CONSUMER}`, `sealed interface ConnectionState{data object Disconnected; data object Connecting; data class Connected(val name:String); data class Error(val message:String)}`.

- [ ] **Step 1:** Write failing test: send 2 reports + releaseAll records them in order; state defaults Disconnected.
- [ ] **Step 2:** Run `.\gradlew.bat :hid-testing:test` — FAIL (missing classes).
- [ ] **Step 3:** Implement Models.kt, HidSink.kt, RecordingSink.kt (in-memory list, mutex, state MutableStateFlow).
- [ ] **Step 4:** Run test — PASS.
- [ ] **Step 5:** Commit.

### Task 3: Language v1 (lexer/parser/AST)

**Files:**
- Create: `keystrike/language/src/main/kotlin/com/keystrike/language/Token.kt`
- Create: `keystrike/language/src/main/kotlin/com/keystrike/language/Lexer.kt`
- Create: `keystrike/language/src/main/kotlin/com/keystrike/language/Ast.kt`
- Create: `keystrike/language/src/main/kotlin/com/keystrike/language/Parser.kt`
- Create: `keystrike/language/src/main/kotlin/com/keystrike/language/ParseResult.kt`
- Test: `keystrike/language/src/test/kotlin/com/keystrike/language/ParserTest.kt`

**Interfaces:**
- Produces: `fun parse(source: String): ParseResult` returning `ParseResult.Success(program)` or `ParseResult.Failure(errors)`; `data class SourcePos(line:Int,col:Int)`.
- Produces AST: `Program(statements)`, statements `TextStmt(value, pos)`, `KeyStmt(key, pos)`, `ComboStmt(mods, key, pos)`, `WaitStmt(ms, pos)`, `ReleaseStmt(target,pos)`, `RemStmt(text,pos)`, `RepeatStmt(count, body,pos)`, `ParamStmt(name,default,pos)`.
- Consumes: nothing.

- [ ] **Step 1:** Write failing tests: parses `REM hi`, `TEXT "Hello"`, `WAIT 500`, `KEY ENTER`, `COMBO CTRL+ALT+T`, `REPEAT 2 / KEY A / END`; unknown command returns error with line.
- [ ] **Step 2:** Run `:language:test` — FAIL.
- [ ] **Step 3:** Implement lexer (line-aware, string literals, identifiers, ints, plus) + recursive-descent parser.
- [ ] **Step 4:** Run test — PASS.
- [ ] **Step 5:** Commit.

### Task 4: Typing compiler (US layout) + key map

**Files:**
- Create: `keystrike/typing/src/main/kotlin/com/keystrike/typing/KeyMap.kt`
- Create: `keystrike/typing/src/main/kotlin/com/keystrike/typing/Layout.kt`
- Create: `keystrike/typing/src/main/kotlin/com/keystrike/typing/TypingCompiler.kt`
- Create: `keystrike/typing/src/main/kotlin/com/keystrike/typing/TypingResult.kt`
- Test: `keystrike/typing/src/test/kotlin/com/keystrike/typing/TypingCompilerTest.kt`

**Interfaces:**
- Produces: `fun compileText(text:String, layout:Layout=UsLayout): TypingResult` -> `TypingResult(reports: List<HidReport>, diagnostics: List<TypingDiagnostic>)`.
- Produces: `fun keyReport(usage:Int, mods:Int): HidReport` (keyboard report id 1, 8 bytes: mods,res,6 keys), `fun releaseReport(): HidReport`.
- Produces: `object UsLayout : Layout` mapping ASCII chars to (usage,mod); `TypingDiagnostic(pos?, char, kind: DIRECT|UNSUPPORTED|OS_FALLBACK)`.
- Consumes: `HidReport/ReportKind` from `:hid`.

- [ ] **Step 1:** Write failing tests: `"Hi"` produces 4 reports (shift+H, release, h, release) with correct bytes; unsupported char `é` yields diagnostic UNSUPPORTED and no wrong key report; `keyReport` builds [mods,0,usage,0,0,0,0,0].
- [ ] **Step 2:** Run `:typing:test` — FAIL.
- [ ] **Step 3:** Implement key usage table (A-Z,0-9,punct,ENTER/TAB/ESC/BSPACE/arrows/F1-12), UsLayout, compiler.
- [ ] **Step 4:** Run test — PASS.
- [ ] **Step 5:** Commit.

### Task 5: Execution engine

**Files:**
- Create: `keystrike/execution/src/main/kotlin/com/keystrike/execution/ExecutionEngine.kt`
- Create: `keystrike/execution/src/main/kotlin/com/keystrike/execution/ExecutionState.kt`
- Test: `keystrike/execution/src/test/kotlin/com/keystrike/execution/ExecutionEngineTest.kt`

**Interfaces:**
- Produces: `class ExecutionEngine(private val sink: HidSink, private val clock: Clock = SystemClock)` with `val events: StateFlow<ExecutionEvent>`, `val state: StateFlow<RunState>`.
- Produces: `suspend fun run(program: Program, layout: Layout = UsLayout, params: Map<String,String> = emptyMap()): RunResult`; `fun cancel()`; `fun pause()/resume()` (P1 basic).
- Produces: `sealed interface ExecutionEvent { InstructionStarted(line,desc); ReportSent(report); Warning(msg); Error(msg,line); Finished; Cancelled }`, `enum class RunState{IDLE,RUNNING,PAUSED,DONE,ERROR,CANCELLED}`.
- Consumes: AST from `:language`, compiler from `:typing`, `HidSink` from `:hid`.

- [ ] **Step 1:** Write failing tests: runs `TEXT "A"` + `KEY ENTER` into RecordingSink -> reports recorded, state DONE; cancel sets CANCELLED and calls releaseAll; unsupported char emits Warning and no bad report; WAIT uses injected clock (fake delay).
- [ ] **Step 2:** Run `:execution:test` — FAIL.
- [ ] **Step 3:** Implement engine (step loop over statements, compile TEXT/KEY/COMBO via typing, delay via clock, cancel flag, releaseAll on cancel/error).
- [ ] **Step 4:** Run test — PASS.
- [ ] **Step 5:** Commit.

### Task 6: Android app shell (theme + 4-tab nav + wiring)

**Files:**
- Create: `keystrike/app/src/main/kotlin/com/keystrike/App.kt`, `MainActivity.kt`, `ui/Theme.kt`, `ui/Nav.kt`
- Create: `keystrike/app/src/main/kotlin/com/keystrike/ui/screens/StudioScreen.kt`, `LibraryScreen.kt`, `ExecuteScreen.kt`, `SettingsScreen.kt`
- Create: `keystrike/app/src/main/kotlin/com/keystrike/di/AppContainer.kt`
- Create: `keystrike/app/src/main/res/values/strings.xml`, `themes.xml`

**Interfaces:**
- Produces: launchable app with bottom nav (Studio/Library/Execute/Settings), dark crimson theme.
- Consumes: `ExecutionEngine`, `RecordingSink` from modules.

- [ ] **Step 1:** Implement theme/colors and Material3 dark scheme.
- [ ] **Step 2:** Implement AppContainer holding RecordingSink + ExecutionEngine.
- [ ] **Step 3:** Implement Nav + 4 screens (real content: Studio has text editor field + Run Dry-Run button + report/log output; others show real functional minimal state, no fake data).
- [ ] **Step 4:** Run `.\gradlew.bat :app:assembleDebug` — BUILD SUCCESSFUL.
- [ ] **Step 5:** Commit.

### Task 7: Studio dry-run wired end-to-end

**Files:**
- Modify: `keystrike/app/src/main/kotlin/com/keystrike/ui/screens/StudioScreen.kt`
- Modify: `keystrike/app/src/main/kotlin/com/keystrike/di/AppContainer.kt`
- Test: `keystrike/execution/src/test/kotlin/com/keystrike/execution/ExecutionEngineTest.kt` (golden)

**Interfaces:**
- Produces: typing script in Studio and tapping "Run (Dry-Run)" parses+executes into RecordingSink and shows report count + event log; errors shown inline.

- [ ] **Step 1:** Add golden test: sample script -> expected report count/bytes.
- [ ] **Step 2:** Wire StudioScreen to engine + recording sink via ViewModel/state holder.
- [ ] **Step 3:** Run `.\gradlew.bat test` — PASS.
- [ ] **Step 4:** Run `.\gradlew.bat :app:assembleDebug` — PASS.
- [ ] **Step 5:** Commit.

### Task 8: Bluetooth HidSink adapter (real backend, device-verified)

**Files:**
- Create: `keystrike/hid/src/main/kotlin/com/keystrike/hid/BluetoothHidSink.kt`
- Create: `keystrike/hid/src/main/AndroidManifest.xml`
- Reference: `app/src/main/kotlin/com/hidgamepad/HidGamepadManager.kt` (port descriptor+report logic)

**Interfaces:**
- Produces: `class BluetoothHidSink(context: Context) : HidSink` using BluetoothHIDDevice app sdp (keyboard+mouse descriptors from HidGamepad), sends HID reports, tracks connection state.
- Consumes: Android Bluetooth HIDP APIs.

- [ ] **Step 1:** Port minimal keyboard/mouse descriptor + connect/send/release/disconnect from HidGamepadManager into BluetoothHidSink (no UI).
- [ ] **Step 2:** Compile `:hid` — PASS.
- [ ] **Step 3:** Commit (device verification noted as manual).

## Execution handoff

Plan saved. User already approved approach A and asked to start. Proceeding with native execution in this session (no subagent review needed per instruction to move fast), verifying with tests/build after each task. I'll keep the vertical slice honest: Bluetooth leg compiles, dry-run path fully tested.