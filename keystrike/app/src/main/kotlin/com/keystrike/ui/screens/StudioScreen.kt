package com.keystrike.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keystrike.di.AppContainer
import com.keystrike.execution.ExecutionEvent
import com.keystrike.language.ParseResult
import com.keystrike.language.parse
import com.keystrike.ui.*
import kotlinx.coroutines.launch

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    container: AppContainer,
    tabs: EditorTabsState,
    snackbar: SnackbarHostState,
    onOpenDebugger: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val tab = tabs.active()
    var field by remember(tab?.id) { mutableStateOf(TextFieldValue(tab?.text ?: "")) }
    var output by remember { mutableStateOf("Ready. Dry-run uses RecordingSink (no Bluetooth).") }
    var reportCount by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    var showPalette by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    val layoutName by container.settings.layoutName.collectAsState()
    val text = field.text

    LaunchedEffect(tab?.id) { field = TextFieldValue(tab?.text ?: "") }

    if (tab == null) {
        Box(Modifier.fillMaxSize().background(KsBg), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No open script.", color = KsTextDim)
                Spacer(Modifier.height(10.dp))
                ActionBtn("New tab", accent = true) { tabs.newTab() }
                Spacer(Modifier.height(6.dp))
                Text("Saved scripts stay in the Library.", color = KsTextDim, fontSize = 11.sp)
            }
        }
        return
    }

    fun setText(newValue: TextFieldValue) {
        field = newValue
        tabs.updateText(newValue.text)
    }

    fun dryRun() {
        scope.launch {
            running = true
            container.scriptStore.snapshot(tab.name, text)
            try {
                container.recordingSink.clear()
                val parsed = parse(text)
                if (parsed is ParseResult.Failure) {
                    output = "Parse errors:\n" + parsed.errors.joinToString("\n") { it.toString() }
                    return@launch
                }
                val log = StringBuilder()
                val engine = container.engineForDryRun()
                val result = engine.run((parsed as ParseResult.Success).program, container.settings.layout()) { ev ->
                    when (ev) {
                        is ExecutionEvent.InstructionStarted -> log.appendLine("[${ev.line}] ${ev.description}")
                        is ExecutionEvent.Warning -> log.appendLine("WARN: ${ev.message}")
                        is ExecutionEvent.Error -> log.appendLine("ERROR: ${ev.message}")
                        is ExecutionEvent.Finished -> log.appendLine("DONE: ${ev.reportsSent} reports in ${ev.durationMs}ms")
                        is ExecutionEvent.Cancelled -> log.appendLine("CANCELLED")
                        else -> {}
                    }
                    output = log.toString()
                }
                reportCount = container.recordingSink.reports.size
                container.history.add(container.history.entryFor(tab.name, "dry-run", result, container.recordingSink.reports.size))
                output = buildString {
                    appendLine(log)
                    appendLine("State: ${result.state}  ${com.keystrike.console.Reports.summary(container.recordingSink.reports)}  Warnings: ${result.warnings.size}")
                    result.error?.let { appendLine("Error: $it") }
                    appendLine()
                    appendLine("Recorded bytes:")
                    container.recordingSink.reports.take(12).forEach {
                        appendLine(com.keystrike.console.Reports.line(it))
                    }
                }
            } finally {
                running = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(KsBg).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("STUDIO", color = KsAccent, fontSize = 12.sp, fontFamily = Mono)
            Spacer(Modifier.width(8.dp))
            Text("${tabs.tabs.size} tab(s)", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showPalette = true }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text("⌘ Palette", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
            }
        }

        // Tab strip
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            tabs.tabs.forEach { t ->
                val selected = t.id == tab.id
                Surface(
                    color = if (selected) KsSurface2 else KsSurface,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp)) {
                        TextButton(onClick = { tabs.select(t.id) }, contentPadding = PaddingValues(0.dp)) {
                            Text(
                                (if (t.dirty) "● " else "") + t.name,
                                color = if (selected) KsText else KsTextDim,
                                fontSize = 11.sp, fontFamily = Mono
                            )
                        }
                        IconButton(onClick = { tabs.close(t.id) }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = KsTextDim, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }
            TextButton(onClick = { tabs.newTab() }) { Text("+", color = KsAccent, fontSize = 16.sp) }
        }

        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = tab.name,
                onValueChange = { tabs.updateName(it) },
                label = { Text("Name") }, singleLine = true,
                modifier = Modifier.weight(1f), colors = fieldColors(),
            )
            Spacer(Modifier.width(8.dp))
            Text("layout:$layoutName", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
        }

        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth().weight(1f)
                .background(KsSurface, shape = MaterialTheme.shapes.small)
                .padding(8.dp)
        ) {
            Row(Modifier.fillMaxSize()) {
                val lineCount = text.lines().size.coerceAtLeast(1)
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        (1..lineCount).joinToString("\n"),
                        color = KsTextDim, fontFamily = Mono, fontSize = 13.sp, lineHeight = 18.sp,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
                BasicTextField(
                    value = field,
                    onValueChange = { setText(it) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
                    textStyle = TextStyle(color = KsText, fontFamily = Mono, fontSize = 13.sp, lineHeight = 18.sp),
                    cursorBrush = SolidColor(KsAccent),
                    visualTransformation = HighlightTransformation,
                    decorationBox = { inner ->
                        if (text.isEmpty()) Text("Write KEYSTRIKE script…", color = KsTextDim, fontFamily = Mono, fontSize = 13.sp)
                        inner()
                    }
                )
            }
        }

        // Autocomplete for current line
        val currentLine = text.lineSequence().lastOrNull() ?: ""
        val suggestions = Autocomplete.forContext(currentLine)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            suggestions.take(6).forEach { s ->
                AssistChip(
                    onClick = {
                        val sel = field.selection
                        val start = sel.start
                        val before = text.substring(0, start)
                        val lineStart = before.lastIndexOf('\n') + 1
                        val newText = text.substring(0, lineStart) + s.insert + text.substring(start)
                        setText(TextFieldValue(newText, androidx.compose.ui.text.TextRange(lineStart + s.insert.length)))
                    },
                    label = { Text(s.label, fontSize = 10.sp, fontFamily = Mono) },
                    colors = AssistChipDefaults.assistChipColors(labelColor = KsTextDim)
                )
            }
        }

        if (showFind) {
            Column(Modifier.fillMaxWidth().background(KsSurface2, MaterialTheme.shapes.small).padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = findQuery, onValueChange = { findQuery = it }, label = { Text("Find") }, singleLine = true, modifier = Modifier.weight(1f), colors = fieldColors())
                    Spacer(Modifier.width(6.dp))
                    OutlinedTextField(value = replaceQuery, onValueChange = { replaceQuery = it }, label = { Text("Replace") }, singleLine = true, modifier = Modifier.weight(1f), colors = fieldColors())
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val matches = com.keystrike.editor.TextEdits.indicesOf(text, findQuery).size
                    Text("$matches match(es)", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
                    ActionBtn("Next") {
                        if (findQuery.isEmpty()) return@ActionBtn
                        val from = field.selection.end.coerceAtMost(text.length)
                        val hit = com.keystrike.editor.TextEdits.findNext(text, findQuery, from) ?: return@ActionBtn
                        val start = hit.caret - findQuery.length
                        field = field.copy(selection = androidx.compose.ui.text.TextRange(start, hit.caret))
                    }
                    ActionBtn("Replace All") {
                        if (findQuery.isNotEmpty()) {
                            val r = com.keystrike.editor.TextEdits.replaceAll(text, findQuery, replaceQuery)
                            setText(TextFieldValue(r.text, androidx.compose.ui.text.TextRange(r.caret)))
                        }
                    }
                    ActionBtn("Close") { showFind = false }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        KeyStrip(onCommand = { cmd ->
            val sel = field.selection
            val newText = text.substring(0, sel.start) + cmd + text.substring(sel.end)
            setText(TextFieldValue(newText, androidx.compose.ui.text.TextRange(sel.start + cmd.length)))
        })

        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            ActionBtn("Save", enabled = !running) {
                container.scriptStore.save(tab.name, text)
                tabs.markSaved()
                scope.launch { snackbar.showSnackbar("Saved '${tab.name}'") }
            }
            ActionBtn("Validate", enabled = !running) {
                val report = com.keystrike.validation.Validator.validate(text, container.settings.layout(), container.settings.osProfile.value)
                output = buildString {
                    appendLine(if (report.ok) "VALIDATION: OK" else "VALIDATION: ISSUES")
                    report.issues.forEach { appendLine("[${it.severity}] ${it.line?.let { l -> "line $l: " } ?: ""}${it.message}") }
                }
            }
            ActionBtn("Find", enabled = !running) { showFind = !showFind }
            ActionBtn("Run (Dry-Run)", accent = true, enabled = !running) {
                dryRun()
            }
            ActionBtn("Debug", enabled = !running) { onOpenDebugger() }
        }

        Spacer(Modifier.height(6.dp))
        Text("OUTPUT  reports:$reportCount", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 72.dp, max = 150.dp)
                .background(KsSurface2, shape = MaterialTheme.shapes.small)
                .padding(8.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(output, color = KsText, fontFamily = Mono, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }

    if (showPalette) {
        ModalBottomSheet(onDismissRequest = { showPalette = false }, containerColor = KsSurface) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("COMMAND PALETTE", color = KsAccent, fontFamily = Mono, fontSize = 12.sp)
                paletteAction("Save script") { container.scriptStore.save(tab.name, text); tabs.markSaved(); showPalette = false }
                paletteAction("Run dry-run") { showPalette = false; dryRun() }
                paletteAction("Toggle comment on line") {
                    val r = com.keystrike.editor.TextEdits.toggleComment(text, field.selection.start)
                    setText(TextFieldValue(r.text, androidx.compose.ui.text.TextRange(r.caret)))
                    showPalette = false
                }
                paletteAction("Format: trim trailing spaces") {
                    val r = com.keystrike.editor.TextEdits.trimTrailingWhitespace(text)
                    setText(TextFieldValue(r.text, androidx.compose.ui.text.TextRange(r.caret)))
                    showPalette = false
                }
                paletteAction("Indent line") {
                    val r = com.keystrike.editor.TextEdits.indentBlock(text, field.selection.start)
                    setText(TextFieldValue(r.text, androidx.compose.ui.text.TextRange(r.caret)))
                    showPalette = false
                }
                paletteAction("Insert snippet: wait + enter") {
                    setText(TextFieldValue(text + "\nWAIT 500\nKEY ENTER\n"))
                    showPalette = false
                }
                container.extensions.snippets().forEach { sn ->
                    paletteAction("Snippet: ${sn.title}") {
                        setText(TextFieldValue(text + "\n" + sn.body + "\n"))
                        showPalette = false
                    }
                }
                paletteAction("Open Debugger") { showPalette = false; onOpenDebugger() }
                paletteAction("New tab") { tabs.newTab(); showPalette = false }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun paletteAction(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = KsText, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun KeyStrip(onCommand: (String) -> Unit) {
    val keys = listOf(
        "TAB" to "\t", "CTRL+" to "CTRL+", "ALT+" to "ALT+", "SHIFT+" to "SHIFT+",
        "ENTER" to "\n", "ESC" to "\nKEY ESC\n", "←" to "LEFT", "↑" to "UP", "↓" to "DOWN", "→" to "RIGHT",
        "{" to "{", "}" to "}", "(" to "(", ")" to ")", "\"" to "\"", ";" to ";", "=" to "=", "#" to "# "
    )
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        keys.forEach { (label, ins) ->
            OutlinedButton(
                onClick = { onCommand(ins) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(32.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = KsTextDim)
            ) { Text(label, fontSize = 11.sp, fontFamily = Mono) }
        }
    }
}

@Composable
fun ActionBtn(text: String, accent: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (accent) KsAccent else KsSurface2,
            contentColor = if (accent) MaterialTheme.colorScheme.onPrimary else KsText,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) { Text(text, fontSize = 12.sp) }
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = KsAccent,
    unfocusedBorderColor = KsBorder,
    focusedTextColor = KsText,
    unfocusedTextColor = KsText,
    cursorColor = KsAccent,
    focusedLabelColor = KsAccent,
    unfocusedLabelColor = KsTextDim,
    focusedContainerColor = KsSurface,
    unfocusedContainerColor = KsSurface,
)
