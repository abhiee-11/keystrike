package com.keystrike.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keystrike.di.AppContainer
import com.keystrike.execution.ExecutionEvent
import com.keystrike.execution.RunState
import com.keystrike.language.ParseResult
import com.keystrike.language.parse
import com.keystrike.ui.*
import kotlinx.coroutines.launch

@Composable
fun StudioScreen(
    container: AppContainer,
    name: String,
    text: String,
    onNameChange: (String) -> Unit,
    onTextChange: (String) -> Unit,
    snackbar: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    var output by remember { mutableStateOf("Ready. Dry-run uses RecordingSink (no Bluetooth).") }
    var reportCount by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    val layoutName by container.settings.layoutName.collectAsState()

    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("STUDIO", color = KsAccent, fontSize = 12.sp, fontFamily = Mono)
            Spacer(Modifier.width(8.dp))
            Text("KEYSTRIKE", color = KsTextDim, fontSize = 12.sp, fontFamily = Mono)
            Spacer(Modifier.weight(1f))
            Text("layout:$layoutName", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text("Script name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = fieldColors(),
        )
        Spacer(Modifier.height(8.dp))

        // Editor
        Box(
            Modifier.fillMaxWidth().weight(1f)
                .background(KsSurface, shape = MaterialTheme.shapes.small)
                .padding(8.dp)
        ) {
            val scroll = rememberScrollState()
            Row(Modifier.fillMaxSize()) {
                val lines = text.lines().size.coerceAtLeast(1)
                val nums = (1..lines).joinToString("\n")
                Text(
                    nums,
                    color = KsTextDim,
                    fontFamily = Mono,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Box(Modifier.weight(1f).verticalScroll(scroll)) {
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 200.dp),
                        textStyle = TextStyle(color = KsText, fontFamily = Mono, fontSize = 13.sp, lineHeight = 18.sp),
                        cursorBrush = SolidColor(KsAccent),
                        decorationBox = { inner ->
                            if (text.isEmpty()) Text("Write KEYSTRIKE script...", color = KsTextDim, fontFamily = Mono, fontSize = 13.sp)
                            inner()
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        // Mobile code key strip
        KeyStrip(onInsert = { ins ->
            onTextChange(text + ins)
        })

        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            ActionBtn("Save", enabled = !running) {
                container.scriptStore.save(name, text)
                scope.launch { snackbar.showSnackbar("Saved '$name'") }
            }
            ActionBtn("Validate", enabled = !running) {
                val report = com.keystrike.validation.Validator.validate(text, container.settings.layout())
                output = buildString {
                    appendLine(if (report.ok) "VALIDATION: OK" else "VALIDATION: ISSUES FOUND")
                    report.issues.forEach { appendLine("[${it.severity}] ${it.line?.let { l -> "line $l: " } ?: ""}${it.message}") }
                }
            }
            ActionBtn("Run (Dry-Run)", accent = true, enabled = !running) {
                scope.launch {
                    running = true
                    container.scriptStore.snapshot(name, text)
                    output = "Running dry-run...\n"
                    container.recordingSink.clear()
                    val parsed = parse(text)
                    if (parsed is ParseResult.Failure) {
                        output = "Parse errors:\n" + parsed.errors.joinToString("\n") { it.toString() }
                        running = false
                        return@launch
                    }
                    val program = (parsed as ParseResult.Success).program
                    val engine = container.engineForDryRun()
                    val log = StringBuilder()
                    val result = engine.run(program, container.settings.layout()) { ev ->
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
                    output = (log.toString().ifBlank { "" }) +
                        "\nState: ${result.state}\nReports: ${result.reportsSent}\nWarnings: ${result.warnings.size}" +
                        (result.error?.let { "\nError: $it" } ?: "") +
                        "\n\nRecorded bytes (first 8):\n" + container.recordingSink.reports.take(8).joinToString("\n") {
                            "${it.kind} ${it.label}: ${it.bytes.joinToString(" ") { b -> (b.toInt() and 0xFF).toString(16).padStart(2,'0') }}"
                        }
                    running = false
                }
            }
            ActionBtn("Clear Output", enabled = !running) { output = ""; reportCount = 0 }
        }

        Spacer(Modifier.height(6.dp))
        Text("OUTPUT  reports:$reportCount", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 180.dp)
                .background(KsSurface2, shape = MaterialTheme.shapes.small)
                .padding(8.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(output, color = KsText, fontFamily = Mono, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun KeyStrip(onInsert: (String) -> Unit) {
    val keys = listOf(
        "TAB" to "\t", "CTRL+" to "CTRL+", "ALT+" to "ALT+", "SHIFT+" to "SHIFT+",
        "ENTER" to "\n", "ESC" to "ESC", "←" to "LEFT", "↑" to "UP", "↓" to "DOWN", "→" to "RIGHT",
        "{" to "{", "}" to "}", "(" to "(", ")" to ")", "\"" to "\"", ";" to ";", "=" to "="
    )
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        keys.forEach { (label, ins) ->
            OutlinedButton(
                onClick = { onInsert(ins) },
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
