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
import com.keystrike.execution.DebugSession
import com.keystrike.execution.DebugSnapshot
import com.keystrike.language.ParseResult
import com.keystrike.language.parse
import com.keystrike.ui.*
import kotlinx.coroutines.launch

@Composable
fun DebuggerScreen(container: AppContainer, scriptText: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val program = remember(scriptText) { (parse(scriptText) as? ParseResult.Success)?.program }
    var snap by remember(scriptText) { mutableStateOf<DebugSnapshot?>(null) }
    val breakpoints = remember { mutableStateListOf<Int>() }
    var status by remember { mutableStateOf("Ready. Tap a line number to toggle a breakpoint.") }

    val session = remember(scriptText, program) {
        program?.let { DebugSession(it, container.recordingSink, container.settings.layout()) }
    }

    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back", color = KsAccent) }
            Spacer(Modifier.width(8.dp))
            Text("DEBUGGER", color = KsAccent, fontSize = 14.sp, fontFamily = Mono)
            Spacer(Modifier.weight(1f))
            Text("${breakpoints.size} breakpoint(s)", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
        }
        if (program == null || session == null) {
            Text("Current script has parse errors. Fix it in Studio first.", color = KsError)
            return
        }
        val current = snap

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            ActionBtn("Reset") {
                scope.launch { container.recordingSink.clear() }
                val s = DebugSession(program, container.recordingSink, container.settings.layout())
                session.setParameters(emptyMap())
                snap = null
                status = "Reset. ${s.steps.size} steps."
            }
            ActionBtn("Step", accent = true) {
                scope.launch {
                    container.recordingSink.clear()
                    val s = DebugSession(program, container.recordingSink, container.settings.layout())
                    // replay up to cursor then step
                    val cur = snap?.cursor ?: 0
                    repeat(cur) { s.step() }
                    val next = s.step()
                    snap = next
                    status = next.lastMessage
                }
            }
            ActionBtn("Continue") {
                scope.launch {
                    container.recordingSink.clear()
                    val s = DebugSession(program, container.recordingSink, container.settings.layout())
                    val cur = snap?.cursor ?: 0
                    repeat(cur) { s.step() }
                    if (breakpoints.isEmpty()) {
                        val next = s.step()
                        snap = next; status = "No breakpoints set; executed one step."
                    } else {
                        val next = s.continueTo(breakpoints.toSet())
                        snap = next; status = next.lastMessage
                    }
                }
            }
            ActionBtn("Run All") {
                scope.launch {
                    container.recordingSink.clear()
                    val s = DebugSession(program, container.recordingSink, container.settings.layout())
                    val cur = snap?.cursor ?: 0
                    repeat(cur) { s.step() }
                    var n = 0
                    var last = s.snapshot()
                    while (!s.finished && n < 5000) { last = s.step(); n++ }
                    snap = last
                    status = "Executed $n more step(s). reports=${last.reportsSent}"
                }
            }
            ActionBtn("Clear breakpoints") { breakpoints.clear(); status = "Breakpoints cleared." }
            ActionBtn("Reset cursor position") { snap = null; status = "Cursor reset." }
        }

        Spacer(Modifier.height(8.dp))
        Text(status, color = KsTextDim, fontSize = 12.sp, fontFamily = Mono)
        Spacer(Modifier.height(6.dp))

        Row(Modifier.weight(1f)) {
            // Steps list
            Column(Modifier.weight(1.2f)) {
                Text("STEPS", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
                LazyColumn(Modifier.weight(1f)) {
                    items(session.steps) { st ->
                        val isCurrent = current?.cursor == st.index
                        val hasBp = breakpoints.contains(st.line)
                        Row(
                            Modifier.fillMaxWidth()
                                .background(if (isCurrent) KsSurface2 else KsBg)
                                .clickable {
                                    if (hasBp) breakpoints.remove(st.line) else breakpoints.add(st.line)
                                }
                                .padding(vertical = 2.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (hasBp) "●" else "○", color = if (hasBp) KsAccent else KsTextDim, fontSize = 10.sp)
                            Text(" L${st.line}", color = KsTextDim, fontSize = 10.sp, fontFamily = Mono)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "  ".repeat(st.depth.coerceAtMost(6)) + st.description,
                                color = if (isCurrent) KsText else KsTextDim,
                                fontSize = 11.sp, fontFamily = Mono,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            // Variables + stack
            Column(Modifier.weight(1f)) {
                Text("VARIABLES", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
                Box(Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 180.dp).background(KsSurface).padding(6.dp).verticalScroll(rememberScrollState())) {
                    val vars = current?.variables ?: emptyMap()
                    if (vars.isEmpty()) Text("(none)", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
                    else Text(vars.entries.joinToString("\n") { "${it.key} = ${it.value}" }, color = KsText, fontSize = 11.sp, fontFamily = Mono)
                }
                Spacer(Modifier.height(8.dp))
                Text("STATE", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
                Text(
                    "cursor: ${current?.cursor ?: 0}/${session.steps.size}\n" +
                        "finished: ${current?.finished ?: false}\n" +
                        "reports: ${current?.reportsSent ?: 0}",
                    color = KsText, fontSize = 11.sp, fontFamily = Mono
                )
            }
        }
    }
}
