package com.keystrike.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keystrike.di.AppContainer
import com.keystrike.typing.Layouts
import com.keystrike.ui.*
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(container: AppContainer, snackbar: SnackbarHostState, onOpen: (com.keystrike.ui.SubScreen) -> Unit = {}) {
    val layoutName by container.settings.layoutName.collectAsState()
    val defaultDelay by container.settings.defaultDelay.collectAsState()
    val scope = rememberCoroutineScope()
    var delayText by remember(defaultDelay) { mutableStateOf(defaultDelay.toString()) }

    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp).verticalScroll(rememberScrollState())) {
        Text("SETTINGS", color = KsAccent, fontSize = 12.sp, fontFamily = Mono)
        Spacer(Modifier.height(12.dp))

        Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Keyboard layout", color = KsText)
                Text("Used by the typing compiler to map characters to HID scancodes.", color = KsTextDim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Layouts.all.forEach { l ->
                        FilterChip(
                            selected = layoutName == l.name,
                            onClick = { container.settings.setLayout(l.name); scope.launch { snackbar.showSnackbar("Layout: ${l.name}") } },
                            label = { Text(l.name) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = KsSurface2, selectedLabelColor = KsAccent)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Default delay (ms)", color = KsText)
                OutlinedTextField(
                    value = delayText,
                    onValueChange = { delayText = it.filter { c -> c.isDigit() } },
                    singleLine = true,
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                ActionBtn("Save delay") {
                    val v = delayText.toIntOrNull() ?: 50
                    container.settings.setDefaultDelay(v.coerceIn(0, 60000))
                    scope.launch { snackbar.showSnackbar("Saved default delay: ${v.coerceIn(0,60000)}ms") }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("About KEYSTRIKE", color = KsText)
                Text("Version 1.0.0 (P1 vertical slice)", color = KsTextDim, fontSize = 12.sp)
                Text("Bluetooth HID payload IDE. Dry-run uses real parser/compiler/execution + RecordingSink.", color = KsTextDim, fontSize = 12.sp)
                Text("Bluetooth execution requires a paired host and HID-capable device.", color = KsTextDim, fontSize = 12.sp)
                Text("Safety: no silent char substitution, no background re-exec, emergency stop releases inputs.", color = KsTextDim, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(10.dp))
        Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Workspaces", color = KsText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ActionBtn("Docs") { onOpen(com.keystrike.ui.SubScreen.Docs) }; ActionBtn("Hosts") { onOpen(com.keystrike.ui.SubScreen.Hosts) } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ActionBtn("Snapshots") { onOpen(com.keystrike.ui.SubScreen.Snapshots) }; ActionBtn("Debugger") { onOpen(com.keystrike.ui.SubScreen.Debugger) } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ActionBtn("Console") { onOpen(com.keystrike.ui.SubScreen.Console) }; ActionBtn("Inspector") { onOpen(com.keystrike.ui.SubScreen.Inspector) } }
            }
        }

        Spacer(Modifier.height(10.dp))
        Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Supported KEYSTRIKE commands (v1)", color = KsText)
                Text("REM/#/ //  comments\nTEXT \"...\"  type text\nTEXTLN \"...\"  type + enter\nKEY ENTER   key press\nCOMBO CTRL+ALT+T  combo\nHOLD SHIFT / RELEASE ALL\nWAIT 500  delay ms\nREPEAT 3 ... END\nPARAM name default\nLET name value\nMOUSE MOVE/CLICK/SCROLL", color = KsTextDim, fontSize = 12.sp, fontFamily = Mono)
            }
        }
    }
}
