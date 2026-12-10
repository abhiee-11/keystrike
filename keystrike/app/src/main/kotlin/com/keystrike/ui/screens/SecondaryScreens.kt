package com.keystrike.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
        TextButton(onClick = onBack) { Text(" - ?< Back", color = KsAccent) }
        Spacer(Modifier.width(8.dp))
        Text(title, color = KsAccent, fontSize = 14.sp, fontFamily = Mono)
    }
}

@Composable
fun DocsScreen(onBack: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val results = com.keystrike.documentation.LanguageReference.search(q)
    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        TopBar("DOCUMENTATION", onBack)
        OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text("Search docs") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
        Text("${results.size} entry/entries", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results) { d ->
                Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            d.section.uppercase(),
                            color = KsTextDim, fontSize = 10.sp, fontFamily = Mono
                        )
                        Text(d.signature, color = KsText, fontFamily = Mono, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(d.description, color = KsTextDim, fontSize = 12.sp)
                        if (d.example.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                d.example,
                                color = KsGreen, fontFamily = Mono, fontSize = 11.sp,
                                modifier = Modifier.background(KsSurface2, MaterialTheme.shapes.small)
                                    .padding(6.dp).fillMaxWidth()
                            )
                        }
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
        Spacer(Modifier.height(4.dp))
        val ctx = androidx.compose.ui.platform.LocalContext.current
        var paired by remember { mutableStateOf<List<com.keystrike.hid.HostDevice>>(emptyList()) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ActionBtn("Paired devices") { paired = com.keystrike.hid.PairedDevices.list(ctx) }
            Text(
                if (paired.isEmpty()) "Fill name + MAC from your paired list"
                else "${paired.size} paired - tap to fill",
                color = KsTextDim, fontSize = 11.sp
            )
        }
        if (paired.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                paired.forEach { d ->
                    AssistChip(
                        onClick = { name = d.name; addr = d.address },
                        label = { Text("${d.name}  ${d.address}", fontSize = 10.sp, fontFamily = Mono) },
                        colors = AssistChipDefaults.assistChipColors(labelColor = KsTextDim)
                    )
                }
            }
        }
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
fun ConsoleScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var reports by remember { mutableStateOf(container.recordingSink.reports) }
    val fontSize by container.settings.consoleFont.collectAsState()
    val colorName by container.settings.consoleColor.collectAsState()
    val textColor = when (colorName) {
        "green" -> androidx.compose.ui.graphics.Color(0xFF7FC98F)
        "cyan" -> androidx.compose.ui.graphics.Color(0xFF66B8D6)
        "grey" -> KsTextDim
        else -> androidx.compose.ui.graphics.Color(0xFFD4A24C)
    }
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
                Text("${r.kind} ${r.label}  ${r.bytes.joinToString(" ") { b -> (b.toInt() and 0xFF).toString(16).padStart(2,'0') }}", color = textColor, fontFamily = Mono, fontSize = fontSize.sp)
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
