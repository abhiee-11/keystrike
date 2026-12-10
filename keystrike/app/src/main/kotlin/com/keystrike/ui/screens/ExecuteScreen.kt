package com.keystrike.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keystrike.di.AppContainer
import com.keystrike.execution.ExecutionEvent
import com.keystrike.execution.RunState
import com.keystrike.hid.ConnectionState
import com.keystrike.language.ParseResult
import com.keystrike.language.parse
import com.keystrike.ui.*
import kotlinx.coroutines.launch

@Composable
fun ExecuteScreen(
    container: AppContainer,
    scriptName: String,
    scriptText: String,
    snackbar: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    val btState by container.bluetoothSink.state.collectAsState()
    var mode by remember { mutableStateOf("dry-run") } // dry-run | bluetooth
    var output by remember { mutableStateOf("Select mode and press Run.") }
    var running by remember { mutableStateOf(false) }
    var lastState by remember { mutableStateOf(RunState.IDLE) }
    var activeEngine by remember { mutableStateOf<com.keystrike.execution.ExecutionEngine?>(null) }
    val layoutName by container.settings.layoutName.collectAsState()
    var hostAddress by remember { mutableStateOf("") }
    var hostName by remember { mutableStateOf("Host") }

    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp).verticalScroll(rememberScrollState())) {
        Text("EXECUTE", color = KsAccent, fontSize = 12.sp, fontFamily = Mono)
        Spacer(Modifier.height(8.dp))

        Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Script: $scriptName", color = KsText, fontFamily = Mono)
                Text("Layout: $layoutName", color = KsTextDim, fontSize = 12.sp)
                Text("Lines: ${scriptText.lines().size}", color = KsTextDim, fontSize = 12.sp)
                Text(
                    "Bluetooth: " + when (val s = btState) {
                        is ConnectionState.Connected -> "Connected (${s.deviceName})"
                        is ConnectionState.Connecting -> "Connecting..."
                        is ConnectionState.Disconnected -> "Disconnected"
                        is ConnectionState.Error -> "Error: ${s.message}"
                    },
                    color = when (btState) { is ConnectionState.Connected -> KsGreen; is ConnectionState.Error -> KsError; else -> KsTextDim },
                    fontSize = 12.sp
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Text("Mode", color = KsTextDim, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == "dry-run", onClick = { mode = "dry-run" }, label = { Text("Dry-Run (safe)") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = KsSurface2, selectedLabelColor = KsAccent))
            FilterChip(selected = mode == "bluetooth", onClick = { mode = "bluetooth" }, label = { Text("Bluetooth HID") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = KsSurface2, selectedLabelColor = KsAccent))
        }
        if (mode == "bluetooth") {
            Text(
                "Bluetooth mode sends real HID reports to the connected host. Pair in system Bluetooth first, then enter host MAC address.",
                color = KsYellow, fontSize = 12.sp
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(value = hostName, onValueChange = { hostName = it }, label = { Text("Host name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(value = hostAddress, onValueChange = { hostAddress = it }, label = { Text("Host MAC (AA:BB:CC:DD:EE:FF)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
            Spacer(Modifier.height(6.dp))
            val ctx = androidx.compose.ui.platform.LocalContext.current
            var paired by remember { mutableStateOf<List<com.keystrike.hid.HostDevice>>(emptyList()) }
            var pairedMessage by remember { mutableStateOf("") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionBtn("Paired devices") {
                    paired = com.keystrike.hid.PairedDevices.list(ctx)
                    pairedMessage = when {
                        !com.keystrike.hid.PairedDevices.isBluetoothOn(ctx) -> "Bluetooth is off. Turn it on in system settings."
                        paired.isEmpty() -> "No paired devices. Pair the PC in system Bluetooth settings first."
                        else -> "${paired.size} paired device(s) - tap one to fill."
                    }
                }
                Text(pairedMessage, color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
            }
            if (paired.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    paired.forEach { d ->
                        AssistChip(
                            onClick = { hostName = d.name; hostAddress = d.address },
                            label = { Text("${d.name}  ${d.address}", fontSize = 10.sp, fontFamily = Mono) },
                            colors = AssistChipDefaults.assistChipColors(labelColor = KsTextDim)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionBtn("Connect") {
                    scope.launch {
                        val r = container.bluetoothSink.connect(com.keystrike.hid.HostDevice(hostName, hostAddress.trim()))
                        output = if (r.isSuccess) "Connect requested to $hostName ($hostAddress)" else "Connect failed: ${r.exceptionOrNull()?.message}"
                    }
                }
                ActionBtn("Disconnect") { scope.launch { container.bluetoothSink.disconnect(); output = "Disconnected." } }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionBtn("Explain", enabled = !running) {
                val parsed = parse(scriptText)
                output = when (parsed) {
                    is ParseResult.Failure -> "Parse errors:\n" + parsed.errors.joinToString("\n") { it.toString() }
                    is ParseResult.Success -> {
                        val ex = com.keystrike.execution.Explainer.explain(parsed.program)
                        buildString {
                            appendLine("PAYLOAD EXPLANATION")
                            appendLine("Estimated delay: ${ex.estimatedMs} ms")
                            appendLine("Approx HID reports: ${ex.keyReports}")
                            appendLine("---")
                            ex.lines.forEach { appendLine(it) }
                        }
                    }
                }
            }
            ActionBtn("Run", accent = true, enabled = !running) {
                scope.launch {
                    running = true
                    container.scriptStore.snapshot(scriptName, scriptText)
                    output = "Running ($mode)...\n"
                    val parsed = parse(scriptText)
                    if (parsed is ParseResult.Failure) {
                        output = "Parse errors:\n" + parsed.errors.joinToString("\n") { it.toString() }
                        running = false; lastState = RunState.ERROR; return@launch
                    }
                    val program = (parsed as ParseResult.Success).program
                    val sink = if (mode == "dry-run") container.recordingSink.also { it.clear() } else container.bluetoothSink
                    val engine = com.keystrike.execution.ExecutionEngine(sink)
                    activeEngine = engine
                    val log = StringBuilder()
                    val result = engine.run(program, container.settings.layout()) { ev ->
                        when (ev) {
                            is ExecutionEvent.InstructionStarted -> log.appendLine("[${ev.line}] ${ev.description}")
                            is ExecutionEvent.Warning -> log.appendLine("WARN: ${ev.message}")
                            is ExecutionEvent.Error -> log.appendLine("ERROR: ${ev.message}")
                            is ExecutionEvent.Finished -> log.appendLine("DONE: ${ev.reportsSent} reports in ${ev.durationMs}ms")
                            is ExecutionEvent.Cancelled -> log.appendLine("CANCELLED")
                            is ExecutionEvent.Delay -> log.appendLine("... wait ${ev.ms}ms")
                            else -> {}
                        }
                        output = log.toString()
                    }
                    lastState = result.state
                    container.history.add(container.history.entryFor(scriptName, mode, result, result.reportsSent))
                    val reportInfo = if (mode == "dry-run") "\nRecorded reports: ${container.recordingSink.reports.size}" else ""
                    output = log.toString() + "\nState: ${result.state}\nReports sent: ${result.reportsSent}" +
                        "\nWarnings: ${result.warnings.size}" + (result.error?.let { "\nError: $it" } ?: "") + reportInfo
                    running = false
                }
            }
            ActionBtn("Stop", enabled = running) {
                activeEngine?.cancel()
                scope.launch { snackbar.showSnackbar("Stop requested.") }
            }
            ActionBtn("Clear") { output = "" }
        }

        Spacer(Modifier.height(8.dp))
        Text("Status: $lastState", color = when (lastState) { RunState.DONE -> KsGreen; RunState.ERROR -> KsError; RunState.RUNNING -> KsYellow; else -> KsTextDim }, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        Text("LOG", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
        Box(Modifier.fillMaxWidth().heightIn(min = 220.dp).background(KsSurface2, shape = MaterialTheme.shapes.small).padding(8.dp)) {
            Text(output, color = KsText, fontFamily = Mono, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}
