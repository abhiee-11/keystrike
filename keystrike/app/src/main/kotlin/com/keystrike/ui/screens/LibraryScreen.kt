package com.keystrike.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keystrike.di.AppContainer
import com.keystrike.ui.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun LibraryScreen(
    container: AppContainer,
    onOpen: (name: String, content: String) -> Unit,
    snackbar: SnackbarHostState,
) {
    val scripts by container.scriptStore.scripts.collectAsState()
    val scope = rememberCoroutineScope()
    var newName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<String?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var showImport by remember { mutableStateOf(false) }
    var duckyText by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }

    val entries = remember(scripts) {
        scripts.map { com.keystrike.library.ScriptQuery.Entry(it.name, it.content, it.modified) }
    }
    val visibleNames = remember(entries, query) {
        com.keystrike.library.ScriptQuery.search(entries, query, inContent = true).map { it.name }.toSet()
    }
    val visible = scripts.filter { it.name in visibleNames }

    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        Text("LIBRARY", color = KsAccent, fontSize = 12.sp, fontFamily = Mono)
        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("New script name") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = fieldColors(),
            )
            ActionBtn("Create", accent = true) {
                val raw = newName.ifBlank { "script_${System.currentTimeMillis() % 100000}" }
                val problem = com.keystrike.projects.ProjectNaming.validate(raw)
                if (problem != null) {
                    scope.launch { snackbar.showSnackbar(problem) }
                } else {
                    val n = com.keystrike.projects.ProjectNaming.unique(raw, scripts.map { it.name })
                    container.scriptStore.save(n, "REM $n\nTEXT \"Hello\"\n")
                    newName = ""
                    scope.launch { snackbar.showSnackbar("Created '$n'") }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionBtn(if (showImport) "Hide Ducky Import" else "Import DuckyScript") { showImport = !showImport }
            ActionBtn("Export All") {
                val dir = container.scriptStore.exportAll()
                scope.launch { snackbar.showSnackbar("Exported to ${dir.absolutePath}") }
            }
        }
        if (showImport) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = duckyText, onValueChange = { duckyText = it }, label = { Text("Paste DuckyScript here") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp), colors = fieldColors())
            Spacer(Modifier.height(6.dp))
            ActionBtn("Convert + Save", accent = true) {
                val res = com.keystrike.validation.DuckyImport.convert(duckyText)
                val n = "imported_${System.currentTimeMillis() % 100000}"
                container.scriptStore.save(n, res.output)
                scope.launch { snackbar.showSnackbar("Imported as '$n' (${res.warnings.size} warnings)") }
                duckyText = ""
                showImport = false
            }
        }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            label = { Text("Search name or content") }, singleLine = true,
            leadingIcon = { Text("?", color = KsTextDim) },
            trailingIcon = {
                if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("clear", color = KsTextDim, fontSize = 11.sp) }
            },
            modifier = Modifier.fillMaxWidth(), colors = fieldColors(),
        )

        Spacer(Modifier.height(12.dp))
        Text(
            if (query.isBlank()) "${scripts.size} script(s)"
            else "${visible.size} of ${scripts.size} script(s)",
            color = KsTextDim, fontSize = 11.sp, fontFamily = Mono
        )
        Spacer(Modifier.height(6.dp))

        if (visible.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    if (scripts.isEmpty()) "No scripts yet. Create one or save from Studio."
                    else "No script matches \"$query\".",
                    color = KsTextDim
                )
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it.name }) { s ->
                    Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).clickable { onOpen(s.name, s.content) }) {
                                    Text(s.name, color = KsText, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(s.modified)) +
                                            " · ${s.content.lines().size} lines",
                                        color = KsTextDim, fontSize = 11.sp
                                    )
                                }
                                TextButton(onClick = { onOpen(s.name, s.content) }) { Text("Open", color = KsAccent) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = {
                                    container.scriptStore.save(s.name + "_copy", s.content)
                                    scope.launch { snackbar.showSnackbar("Duplicated") }
                                }) { Text("Duplicate", color = KsTextDim, fontSize = 12.sp) }
                                TextButton(onClick = { renameTarget = s.name; renameValue = s.name }) {
                                    Text("Rename", color = KsTextDim, fontSize = 12.sp)
                                }
                                TextButton(onClick = {
                                    container.scriptStore.delete(s.name)
                                    scope.launch { snackbar.showSnackbar("Deleted '${s.name}'") }
                                }) { Text("Delete", color = KsError, fontSize = 12.sp) }
                            }
                            if (renameTarget == s.name) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = renameValue, onValueChange = { renameValue = it },
                                        singleLine = true, modifier = Modifier.weight(1f), colors = fieldColors(),
                                        label = { Text("New name") }
                                    )
                                    ActionBtn("OK") {
                                        container.scriptStore.rename(s.name, renameValue)
                                        renameTarget = null
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
