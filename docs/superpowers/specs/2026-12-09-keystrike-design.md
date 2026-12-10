# KEYSTRIKE — Design (v1, approved to build)

Date: 2026-12-09
Status: Approved by user ("A, start to make it")
Scope: Full product per MAXIMUM-CAPABILITY spec; built in phases, vertical-slice first.

## 1. Product

KEYSTRIKE is a standalone Android app (`com.keystrike`) — a portrait-first Bluetooth HID payload IDE. It is not a mode of HidGamepad. The existing HidGamepad Bluetooth HID implementation is reused by extraction into a shared-style `:hid` module (same proven descriptor/report IDs), not by UI coupling.

## 2. Architecture (non-negotiable)

- UI never sends HID reports directly. UI -> ViewModel -> ExecutionEngine -> HidSink.
- Parser independent of UI. Interpreter independent of Bluetooth. Typing compiler independently testable.
- All input goes through `HidSink`. Two impls: `BluetoothHidSink` (real) and `RecordingSink` (tests/dry-run). Same interface.
- Debugger inspects real interpreter state. Terminal shows real execution events.
- Manual constructor injection, one composition root (`AppContainer`). No Hilt.

## 3. Modules (all present from Phase 1; spine implemented first)

`:app` (nav/theme/DI root), `:editor`, `:language`, `:typing`, `:execution`, `:hid`, `:hid-testing`, `:debugger`, `:console`, `:library`, `:compatibility`, `:host-registry`, `:validation`, `:projects`, `:extensions`, `:storage`, `:documentation`.

Spine first: `:language`, `:typing`, `:hid`, `:hid-testing`, `:execution`, `:app` (shell), `:storage` (minimal).

## 4. Core contracts (spine)

```kotlin
interface HidSink {
  val state: StateFlow<ConnectionState>
  suspend fun connect(device: HostDevice): Result<Unit>
  suspend fun send(report: HidReport): Result<Unit>
  suspend fun releaseAll()
  suspend fun disconnect()
}
data class HidReport(val id: Int, val bytes: ByteArray, val meta: ReportMeta)
enum class ReportKind { KEYBOARD, MOUSE, CONSUMER }
```

Language pipeline: `source -> Lexer -> Parser -> Ast -> Compiler(type/validate) -> ExecutionPlan -> Interpreter -> HidSink`.
Typing pipeline: `String -> CharAnalysis -> LayoutMap -> OsStrategy -> List<Keystroke> -> List<HidReport>`.

## 5. KEYSTRIKE language v1 (real grammar)

Commands: `REM`, `TEXT <string|ident>`, `TEXTLN`, `KEY <name>`, `COMBO <mod+...+key>`, `HOLD <key>`, `RELEASE [key|ALL]`, `WAIT <ms>`, `REPEAT <n> ... END`, `PARAM <name> [default]`, `LET <name>=<expr>`, `IF/ELSE/END`, `FUNC/END/CALL`, `MOUSE MOVE/CLICK/SCROLL`. 
Values: string literals, ints, bools, identifiers. Comments: `REM` / `#` / `//`.
Errors carry source line/col. Resource limits: max steps, max duration, max repeat depth.

## 6. Typing fidelity

`Layout` maps char -> (usage, modifiers) or unsupported. Layouts shipped: US, UK, DE, FR (table-driven). `OsStrategy` (WIN/MAC/LINUX/UNIVERSAL) selects fallback for unmapped chars: report unsupported + diagnostic (never silent wrong char). Char classification: DIRECT | OS_FALLBACK | UNSUPPORTED | HOST_DEPENDENT.

## 7. Execution

`ExecutionEngine` runs plan stepwise with states IDLE/RUNNING/PAUSED/STEPPING/ERROR/DONE/CANCELLED. Controls: run/pause/resume/stop/step/restart. Emits `ExecutionEvent` stream (instruction started/done, report sent, warning, error, state). Dry-run = real pipeline + `RecordingSink`. Emergency stop releases all inputs. Snapshot saved before each run.

## 8. UI (portrait-first, dark crimson)

Bottom nav: Studio | Library | Execute | Settings. Theme: #0A0A0C bg, #141418 surface, #C1121F accent, #E6E6E6 text, subtle borders. 
Studio: editor (line numbers, highlight, tabs minimal) + mobile code-key strip + run/validate actions. 
Library: projects/scripts list, create/rename/delete/duplicate, import/export .keystrike. 
Execute: host/status, param form, explainer summary, run/pause/stop, live log tail. 
Settings: theme/layout/host profile/debug toggles.

## 9. Storage

Room: projects, scripts, snapshots, hosts, runs, settings metadata. DataStore: prefs/theme/recent. Files: script bodies + exports in app-scoped storage. Autosave + crash recovery.

## 10. Testing

JVM tests: lexer/parser, typing compiler (per-layout golden), interpreter, RecordingSink report golden, execution engine state machine, validator. Instrumented: Room DAOs, basic nav launch. Bluetooth leg verified by host self-test on device.

## 11. Phased delivery (build order)

P1 (this slice): Gradle skeleton all modules, theme+nav shell, HidSink+RecordingSink+Bluetooth adapter, language v1 parser+interpreter, typing US+layout model, execution engine, Studio minimal editor+run-to-recording, Library minimal (create/open/save), tests green.
P2: full language (vars/func/if/loops/mouse), layouts UK/DE/FR, param forms, explainer, snapshots, validator, import/export .keystrike.
P3: pro editor (highlight/autocomplete/fold/find/tabs/key strip), project manager/templates, console panel, dry-run UI, report inspector.
P4: debugger breakpoints/step/vars, host registry, layout lab, flow visualizer, execution history/engagement log.
P5: DuckyScript import, extensions (local zip manifest), backup/restore, diagnostics, tablet polish, queue.

## 12. Risks / explicit limits

- Real HID delivery only verifiable on physical phone+paired host (host self-test covers this).
- Non-US chars depend on host layout/OS; engine reports fidelity class, never lies.
- No fake success, no silent char substitution, no background re-exec after restart.
- Extensions run with declared permissions; no arbitrary code exec in v1.

## 13. Done-for-P1

- `./gradlew :keystrike:app:test` (or module tests) passes.
- App launches to 4-tab shell.
- User can type a KEYSTRIKE script, run dry-run, see recorded HID reports + log.
- Real Bluetooth sink wired behind same interface (device-verified later).
