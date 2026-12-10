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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keystrike.di.AppContainer
import com.keystrike.di.ExtensionInfo
import com.keystrike.ui.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExtensionsScreen(container: AppContainer, onBack: () -> Unit, snackbar: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(container.extensions.list()) }
    var manifest by remember { mutableStateOf("") }
    var installedSnippets by remember { mutableStateOf(container.extensions.snippets()) }
    var installedLayouts by remember { mutableStateOf(container.extensions.layouts().map { it.name }) }

    fun refresh() {
        list = container.extensions.list()
        installedSnippets = container.extensions.snippets()
        installedLayouts = container.extensions.layouts().map { it.name }
    }

    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(" - ?< Back", color = KsAccent) }
            Spacer(Modifier.width(8.dp))
            Text("EXTENSIONS", color = KsAccent, fontSize = 14.sp, fontFamily = Mono)
        }
        Text(
            "Data-only packages: snippets and keyboard layouts. No code is executed.",
            color = KsTextDim, fontSize = 12.sp
        )
        Spacer(Modifier.height(6.dp))
        Text("${list.size} installed · ${installedSnippets.size} snippets · layouts: ${installedLayouts.joinToString(",").ifBlank { "none" }}",
            color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = manifest, onValueChange = { manifest = it },
            label = { Text("Paste manifest.json") }, modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp),
            colors = fieldColors()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionBtn("Install manifest", accent = true) {
                container.extensions.installFromManifest(manifest).onSuccess {
                    refresh(); manifest = ""; scope.launch { snackbar.showSnackbar("Installed '${it.name}'") }
                }.onFailure { scope.launch { snackbar.showSnackbar("Invalid manifest: ${it.message}") } }
            }
            ActionBtn("Sample") { manifest = container.extensions.sampleSnippetManifest() }
            ActionBtn("Refresh") { refresh() }
        }
        Spacer(Modifier.height(8.dp))
        if (list.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text("No extensions installed. Manifest installation creates the package folder;\ntheme/snippet payloads can be dropped into that folder.", color = KsTextDim, fontSize = 12.sp)
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list) { e: ExtensionInfo ->
                    Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${e.name}  v${e.version}", color = KsText)
                            Text("${e.type} · ${e.id}", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
                            if (e.description.isNotBlank()) Text(e.description, color = KsTextDim, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Switch(checked = e.enabled, onCheckedChange = { container.extensions.setEnabled(e.id, it); refresh() })
                                Text(if (e.enabled) "Enabled" else "Disabled", color = KsTextDim, fontSize = 12.sp)
                                TextButton(onClick = { container.extensions.remove(e.id); refresh() }) { Text("Remove", color = KsError) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TemplatesScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpen: (name: String, content: String) -> Unit,
    snackbar: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(com.keystrike.di.Templates.all.first()) }
    var name by remember { mutableStateOf(selected.id) }
    val categories = remember { com.keystrike.di.Templates.all.map { it.category }.distinct() }

    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(" - ?< Back", color = KsAccent) }
            Spacer(Modifier.width(8.dp))
            Text("NEW FROM TEMPLATE", color = KsAccent, fontSize = 14.sp, fontFamily = Mono)
        }
        Text(
            "Templates are real, validated KEYSTRIKE source. Creating one writes it into the Library.",
            color = KsTextDim, fontSize = 12.sp
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { cat ->
                item(key = "h_$cat") {
                    Text(cat.uppercase(), color = KsTextDim, fontSize = 11.sp, fontFamily = Mono,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                }
                items(com.keystrike.di.Templates.all.filter { it.category == cat }, key = { it.id }) { t ->
                    val isSel = selected.id == t.id
                    Card(
                        colors = CardDefaults.cardColors(containerColor = if (isSel) KsSurface2 else KsSurface),
                        modifier = Modifier.fillMaxWidth().clickable { 
                            selected = t
                            name = t.id
                        }
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text(t.name, color = if (isSel) KsAccent else KsText, fontSize = 13.sp)
                            Text(t.description, color = KsTextDim, fontSize = 11.sp)
                        }
                    }
                }
            }
            item(key = "preview") {
                Spacer(Modifier.height(8.dp))
                Text("PREVIEW · ${selected.name}", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 90.dp, max = 180.dp)
                        .background(KsSurface2, MaterialTheme.shapes.small).padding(8.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(selected.source, color = KsText, fontFamily = Mono, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Script name") }, singleLine = true,
                modifier = Modifier.weight(1f), colors = fieldColors()
            )
            Spacer(Modifier.width(8.dp))
            ActionBtn("Create & open", accent = true) {
                val n = name.ifBlank { selected.id }
                if (container.scriptStore.load(n) != null) {
                    scope.launch { snackbar.showSnackbar("'$n' already exists - pick another name") }
                } else {
                    container.scriptStore.save(n, selected.source)
                    scope.launch { snackbar.showSnackbar("Created '$n'") }
                    onOpen(n, selected.source)
                }
            }
        }
    }
}

@Composable
fun BackupScreen(container: AppContainer, onBack: () -> Unit, snackbar: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    var backups by remember { mutableStateOf(container.backups.listBackups()) }
    var lastResult by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(KsBg).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(" - ?< Back", color = KsAccent) }
            Spacer(Modifier.width(8.dp))
            Text("BACKUP & RESTORE", color = KsAccent, fontSize = 14.sp, fontFamily = Mono)
        }
        Text("Backups include scripts, snapshots, run history and the host list.", color = KsTextDim, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionBtn("Create backup", accent = true) {
                val f = container.backups.createBackup()
                backups = container.backups.listBackups()
                lastResult = "Created ${f.name} (${f.length() / 1024} KB)"
            }
            ActionBtn("Refresh") { backups = container.backups.listBackups() }
        }
        if (lastResult.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(lastResult, color = KsGreen, fontSize = 12.sp, fontFamily = Mono)
        }
        Spacer(Modifier.height(8.dp))
        Text("${backups.size} backup(s)", color = KsTextDim, fontSize = 11.sp, fontFamily = Mono)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(backups) { f ->
                Card(colors = CardDefaults.cardColors(containerColor = KsSurface), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.name, color = KsText, fontSize = 12.sp, fontFamily = Mono)
                            Text(
                                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(f.lastModified())) + " · ${f.length() / 1024} KB",
                                color = KsTextDim, fontSize = 11.sp
                            )
                        }
                        TextButton(onClick = {
                            container.backups.restore(f)
                                .onSuccess { scope.launch { snackbar.showSnackbar("Restored $it file(s). Reopen Library to refresh.") } }
                                .onFailure { scope.launch { snackbar.showSnackbar("Restore failed: ${it.message}") } }
                        }) { Text("Restore", color = KsAccent) }
                        TextButton(onClick = { f.delete(); backups = container.backups.listBackups() }) { Text("Delete", color = KsError) }
                    }
                }
            }
        }
    }
}
