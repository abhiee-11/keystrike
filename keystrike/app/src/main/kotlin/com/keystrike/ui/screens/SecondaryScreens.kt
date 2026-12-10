package com.keystrike.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keystrike.di.AppContainer
import com.keystrike.execution.ExecutionEngine
import com.keystrike.execution.ExecutionEvent
import com.keystrike.execution.RunState
import com.keystrike.hid.ConnectionState
import com.keystrike.language.ParseResult
import com.keystrike.language.parse
import com.keystrike.ui.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun TopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("← Back", color = KsAccent) }
        Spacer(Modifier.width(8.dp))
        Text(title, color = KsAccent, fontSize = 14.sp, fontFamily = Mono)
    }
}

@Composable
fun DocsScreen(onBack: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val docs = listOf(
        "TEXT \"hello\"" to "Types text using the selected keyboard layout. Unsupported chars produce warnings.",
        "TEXTLN \"hello\"" to "Types text then presses Enter.",
        "KEY ENTER" to "Presses and releases a named key (ENTER, TAB, ESC, F1..F12, arrows, etc).",
        "COMBO CTRL+ALT+T" to "Presses modifiers + key together, then releases.",
        "HOLD SHIFT / RELEASE ALL" to "Holds a key/modifier. RELEASE ALL releases everything.",
        "WAIT 500" to "Pauses execution for N milliseconds.",
        "REPEAT 3 ... END" to "Repeats a block N times.",
        "PARAM name default" to "Declares a runtime parameter (default used when not provided).",
        "LET name value" to "Sets a variable for simple substitution.",
        "MOUSE MOVE dx dy" to "Moves mouse by relative HID units (-127..127).",
        "MOUSE CLICK LEFT" to "Clicks LEFT/RIGHT/MIDDLE mouse button.",
        "MOUSE SCROLL n" to "Scrolls mouse wheel.",
        "REM comment" to "Comment line. # and // are also comments.",
        "Dry-run" to "Runs real parser/compiler/execution against RecordingSink; no Bluetooth output.",
        "Layouts" to "US/UK/DE/FR map chars to HID scancodes. Unsupported chars are reported, never silently substituted.",
        "Safety" to "Emergency stop cancels execution and releases held inputs. No auto-run on app reopen."
    )
    val filtered = docs.filter { q.isBlank() || it.first.contains(q, true) || it.second.contains(q, true) }
    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        TopBar("DOCUMENTATION", onBack)
        OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text("Search docs") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered) { (k, v) ->
                Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(k, color = KsText, fontFamily = Mono, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(v, color = KsTextDim, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun HostsScreen(container: AppContainer, onBack: () -> Unit, snackbar: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var addr by remember { mutableStateOf("") }
    val hosts by container.hostStore.hosts.collectAsState()
    val btState by container.bluetoothSink.state.collectAsState()

    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        TopBar("HOST REGISTRY", onBack)
        Text("Status: " + when (val s = btState) { is ConnectionState.Connected -> "Connected ${s.deviceName}"; is ConnectionState.Connecting -> "Connecting"; is ConnectionState.Error -> s.message; ConnectionState.Disconnected -> "Disconnected" }, color = KsTextDim, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Host name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(value = addr, onValueChange = { addr = it }, label = { Text("MAC address") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionBtn("Save host") { if (addr.isNotBlank()) { container.hostStore.add(name.ifBlank { "Host" }, addr.trim()); name = ""; addr = "" } }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(hosts) { h ->
                Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(h.name, color = KsText, fontWeight = FontWeight.SemiBold)
                        Text(h.address, color = KsTextDim, fontSize = 12.sp, fontFamily = Mono)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { scope.launch {
                                val r = container.bluetoothSink.connect(com.keystrike.hid.HostDevice(h.name, h.address))
                                snackbar.showSnackbar(if (r.isSuccess) "Connecting to ${h.name}" else "Failed: ${r.exceptionOrNull()?.message}")
                            } }) { Text("Connect", color = KsAccent) }
                            TextButton(onClick = { container.hostStore.remove(h.address) }) { Text("Remove", color = KsError) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SnapshotsScreen(container: AppContainer, onBack: () -> Unit, onOpen: (String, String) -> Unit) {
    var snaps by remember { mutableStateOf(container.scriptStore.listSnapshots()) }
    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        TopBar("SNAPSHOTS", onBack)
        ActionBtn("Refresh") { snaps = container.scriptStore.listSnapshots() }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(snaps) { f ->
                Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(f.name, color = KsText, fontFamily = Mono, fontSize = 12.sp)
                        Text(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(f.lastModified())), color = KsTextDim, fontSize = 11.sp)
                        Row {
                            TextButton(onClick = { onOpen(f.nameWithoutExtension, f.readText()) }) { Text("Open", color = KsAccent) }
                            TextButton(onClick = { f.delete(); snaps = container.scriptStore.listSnapshots() }) { Text("Delete", color = KsError) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DebuggerScreen(container: AppContainer, scriptText: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var log by remember { mutableStateOf("Parse a script then Step/Run.") }
    var idx by remember { mutableIntStateOf(0) }
    val program = remember(scriptText) { (parse(scriptText) as? ParseResult.Success)?.program }
    val stmts = program?.statements ?: emptyList()

    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        TopBar("DEBUGGER", onBack)
        if (program == null) {
            Text("Parse error in current script. Fix it in Studio.", color = KsError)
            return
        }
        Text("${stmts.size} statement(s) · cursor=$idx", color = KsTextDim, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionBtn("Step") {
                if (idx >= stmts.size) { log = "End of script."; return@ActionBtn }
                val s = stmts[idx]
                val one = com.keystrike.language.Program(listOf(s))
                scope.launch {
                    container.recordingSink.clear()
                    val engine = ExecutionEngine(container.recordingSink)
                    val r = engine.run(one, container.settings.layout())
                    log = "Step ${idx + 1}/${stmts.size}: ${s::class.simpleName} @line ${s.pos.line}\nState=${r.state} reports=${r.reportsSent}\n${r.error ?: ""}"
                    idx++
                }
            }
            ActionBtn("Run to End", accent = true) {
                scope.launch {
                    container.recordingSink.clear()
                    val engine = ExecutionEngine(container.recordingSink)
                    val sb = StringBuilder()
                    val r = engine.run(program, container.settings.layout()) { ev ->
                        if (ev is ExecutionEvent.InstructionStarted) sb.appendLine("[${ev.line}] ${ev.description}")
                        if (ev is ExecutionEvent.Error) sb.appendLine("ERR: ${ev.message}")
                    }
                    log = sb.toString() + "\nState=${r.state} reports=${r.reportsSent} warnings=${r.warnings.size}\n${r.error ?: ""}"
                    idx = stmts.size
                }
            }
            ActionBtn("Reset") { idx = 0; log = "Reset." }
        }
        Spacer(Modifier.height(8.dp))
        Text("Current statements:", color = KsTextDim, fontSize = 11.sp)
        LazyColumn(Modifier.weight(1f)) {
            items(stmts.mapIndexed { i, s -> i to s }) { (i, s) ->
                val marker = if (i == idx) ">>" else "  "
                Text("$marker ${i + 1}. ${s::class.simpleName} line=${s.pos.line}", color = if (i == idx) KsAccent else KsText, fontFamily = Mono, fontSize = 12.sp)
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 100.dp).background(KsSurface2).padding(8.dp)) {
            Text(log, color = KsText, fontFamily = Mono, fontSize = 12.sp)
        }
    }
}

@Composable
fun ConsoleScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var reports by remember { mutableStateOf(container.recordingSink.reports) }
    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        TopBar("CONSOLE / REPORT LOG", onBack)
        Text("Last recorded reports: ${reports.size}", color = KsTextDim, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionBtn("Refresh") { reports = container.recordingSink.reports }
            ActionBtn("Clear recording") { scope.launch { container.recordingSink.clear(); reports = emptyList() } }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(reports.takeLast(200)) { r ->
                Text("${r.kind} ${r.label}  ${r.bytes.joinToString(" ") { b -> (b.toInt() and 0xFF).toString(16).padStart(2,'0') }}", color = KsText, fontFamily = Mono, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun InspectorScreen(container: AppContainer, onBack: () -> Unit) {
    val reports = container.recordingSink.reports
    var selected by remember { mutableIntStateOf(-1) }
    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        TopBar("KEYSTROKE INSPECTOR", onBack)
        Text("Inspect recorded HID reports from last dry-run.", color = KsTextDim, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(reports.mapIndexed { i, r -> i to r }) { (i, r) ->
                Card(colors = CardDefaults.cardColors(containerColor = if (i == selected) KsSurface2 else KsSurface), modifier = Modifier.fillMaxWidth().clickable { selected = i }) {
                    Column(Modifier.padding(8.dp)) {
                        Text("#$i ${r.kind} ${r.label}", color = if (i == selected) KsAccent else KsText, fontFamily = Mono, fontSize = 12.sp)
                        Text(r.bytes.joinToString(" ") { b -> (b.toInt() and 0xFF).toString(16).padStart(2,'0') }, color = KsTextDim, fontFamily = Mono, fontSize = 11.sp)
                        if (i == selected && r.kind == com.keystrike.hid.ReportKind.KEYBOARD && r.bytes.size >= 8) {
                            val mods = r.bytes[0].toInt() and 0xFF
                            val keys = r.bytes.drop(2).filter { it.toInt() != 0 }.map { (it.toInt() and 0xFF).toString(16) }
                            Text("mods=0x${mods.toString(16)} keys=$keys", color = KsGreen, fontSize = 11.sp, fontFamily = Mono)
                        }
                    }
                }
            }
        }
    }
}
