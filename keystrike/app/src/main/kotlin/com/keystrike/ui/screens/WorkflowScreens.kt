package com.keystrike.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keystrike.di.AppContainer
import com.keystrike.execution.ExecutionEngine
import com.keystrike.execution.RunState
import com.keystrike.language.ParseResult
import com.keystrike.language.parse
import com.keystrike.ui.*
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(container: AppContainer, onBack: () -> Unit, snackbar: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    val entries by container.history.entries.collectAsState()
    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back", color = KsAccent) }
            Spacer(Modifier.width(8.dp))
            Text("EXECUTION HISTORY", color = KsAccent, fontSize = 14.sp, fontFamily = Mono)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionBtn("Export") {
                val f = container.history.export()
                scope.launch { snackbar.showSnackbar("Exported ${f.absolutePath}") }
            }
            ActionBtn("Clear") { container.history.clear() }
            Text("${entries.size} run(s)", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
        }
        Spacer(Modifier.height(8.dp))
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No runs recorded yet.", color = KsTextDim)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(entries.take(300)) { e ->
                    Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text(e.display(), color = KsText, fontSize = 12.sp, fontFamily = Mono)
                            Text("script: ${e.script}  warnings: ${e.warnings}", color = KsTextDim, fontSize = 11.sp)
                            e.error?.let { Text("error: $it", color = KsError, fontSize = 11.sp) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QueueScreen(
    container: AppContainer,
    scriptName: String,
    onBack: () -> Unit,
    snackbar: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    val items by container.queue.items.collectAsState()
    var stopOnError by remember { mutableStateOf(true) }
    var confirmBetween by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var pendingIndex by remember { mutableIntStateOf(-1) }
    var results by remember { mutableStateOf(listOf<Pair<String, String>>()) }

    suspend fun runOne(name: String): String {
        val script = container.scriptStore.load(name)?.content
            ?: return "missing"
        val parsed = parse(script)
        if (parsed is ParseResult.Failure) return "parse error"
        container.recordingSink.clear()
        val engine = ExecutionEngine(container.recordingSink)
        val result = engine.run((parsed as ParseResult.Success).program, container.settings.layout())
        container.history.add(container.history.entryFor(name, "queue", result, container.recordingSink.reports.size))
        return "${result.state} (${result.reportsSent} reports)"
    }

    fun runFrom(start: Int) {
        scope.launch {
            running = true
            var i = start
            while (i < items.size) {
                val name = items[i]
                val status = runOne(name)
                results = results + (name to status)
                if (status.startsWith("ERROR") && stopOnError) break
                if (status == "missing" || status == "parse error") { if (stopOnError) break }
                i++
                if (confirmBetween && i < items.size) { pendingIndex = i; running = false; return@launch }
                pendingIndex = -1
            }
            running = false
        }
    }

    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back", color = KsAccent) }
            Spacer(Modifier.width(8.dp))
            Text("RUN QUEUE", color = KsAccent, fontSize = 14.sp, fontFamily = Mono)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ActionBtn("Add current: $scriptName") {
                if (scriptName.isNotBlank()) { container.queue.add(scriptName); scope.launch { snackbar.showSnackbar("Queued '$scriptName'") } }
            }
            ActionBtn("Clear") { container.queue.clear(); results = emptyList() }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = stopOnError, onCheckedChange = { stopOnError = it })
            Text("Stop on error", color = KsTextDim, fontSize = 12.sp)
            Spacer(Modifier.width(12.dp))
            Checkbox(checked = confirmBetween, onCheckedChange = { confirmBetween = it })
            Text("Confirm between stages", color = KsTextDim, fontSize = 12.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionBtn("Run queue", accent = true, enabled = !running && items.isNotEmpty()) { results = emptyList(); runFrom(0) }
            if (pendingIndex >= 0) {
                ActionBtn("Continue stage ${pendingIndex + 1}", enabled = !running) { runFrom(pendingIndex) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("${items.size} item(s)", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
        LazyColumn(Modifier.weight(1f)) {
            items(items.mapIndexed { i, n -> i to n }) { (i, n) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}.", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
                    Spacer(Modifier.width(6.dp))
                    Text(n, color = KsText, fontSize = 12.sp, fontFamily = Mono, modifier = Modifier.weight(1f))
                    TextButton(onClick = { container.queue.move(i, -1) }) { Text("↑", color = KsTextDim) }
                    TextButton(onClick = { container.queue.move(i, 1) }) { Text("↓", color = KsTextDim) }
                    TextButton(onClick = { container.queue.remove(n) }) { Text("✕", color = KsError) }
                }
            }
        }
        if (results.isNotEmpty()) {
            Text("RESULTS", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
            Box(Modifier.fillMaxWidth().heightIn(max = 140.dp).background(KsSurface2).padding(8.dp).verticalScroll(rememberScrollState())) {
                Text(results.joinToString("\n") { "${it.first}: ${it.second}" }, color = KsText, fontSize = 11.sp, fontFamily = Mono)
            }
        }
    }
}
