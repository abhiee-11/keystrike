package com.keystrike.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.keystrike.di.AppContainer
import com.keystrike.ui.screens.*

enum class Tab(val label: String, val icon: ImageVector) {
    Studio("Studio", Icons.Filled.Code),
    Library("Library", Icons.Filled.Folder),
    Execute("Execute", Icons.Filled.PlayArrow),
    Settings("Settings", Icons.Filled.Settings),
}

enum class SubScreen {
    None, Docs, Hosts, Snapshots, Debugger, Console, Inspector, History, Queue, Extensions, Backup, Templates,
}

@Composable
fun KeystrikeRoot(container: AppContainer) {
    var tab by remember { mutableStateOf(Tab.Studio) }
    var sub by remember { mutableStateOf(SubScreen.None) }
    val tabs = remember { EditorTabsState().apply { open("untitled", DEFAULT_SCRIPT) } }
    val active = tabs.active()
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        containerColor = KsBg,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = KsSurface, tonalElevation = 0.dp) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t && sub == SubScreen.None,
                        onClick = { tab = t; sub = SubScreen.None },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = KsAccent,
                            selectedTextColor = KsAccent,
                            indicatorColor = KsSurface2,
                            unselectedIconColor = KsTextDim,
                            unselectedTextColor = KsTextDim,
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (sub) {
                SubScreen.Docs -> DocsScreen(onBack = { sub = SubScreen.None })
                SubScreen.Hosts -> HostsScreen(container, onBack = { sub = SubScreen.None }, snackbar = snackbar)
                SubScreen.Snapshots -> SnapshotsScreen(
                    container, onBack = { sub = SubScreen.None },
                    onOpen = { n, c -> tabs.open(n, c); sub = SubScreen.None; tab = Tab.Studio }
                )
                SubScreen.Debugger -> DebuggerScreen(
                    container, scriptText = active?.text ?: "",
                    onBack = { sub = SubScreen.None }
                )
                SubScreen.Console -> ConsoleScreen(container, onBack = { sub = SubScreen.None })
                SubScreen.Inspector -> InspectorScreen(container, onBack = { sub = SubScreen.None })
                SubScreen.History -> HistoryScreen(container, onBack = { sub = SubScreen.None }, snackbar = snackbar)
                SubScreen.Queue -> QueueScreen(container, scriptName = active?.name ?: "", onBack = { sub = SubScreen.None }, snackbar = snackbar)
                SubScreen.Extensions -> ExtensionsScreen(container, onBack = { sub = SubScreen.None }, snackbar = snackbar)
                SubScreen.Backup -> BackupScreen(container, onBack = { sub = SubScreen.None }, snackbar = snackbar)
                SubScreen.Templates -> TemplatesScreen(
                    container, onBack = { sub = SubScreen.None },
                    onOpen = { n, c -> tabs.open(n, c); sub = SubScreen.None; tab = Tab.Studio },
                    snackbar = snackbar,
                )
                SubScreen.None -> when (tab) {
                    Tab.Studio -> StudioScreen(
                        container = container,
                        tabs = tabs,
                        snackbar = snackbar,
                        onOpenDebugger = { sub = SubScreen.Debugger },
                    )
                    Tab.Library -> LibraryScreen(
                        container = container,
                        onOpen = { name, content ->
                            tabs.open(name, content, reuseIfOpen = false)
                            tab = Tab.Studio
                        },
                        snackbar = snackbar,
                    )
                    Tab.Execute -> ExecuteScreen(
                        container = container,
                        scriptName = active?.name ?: "untitled",
                        scriptText = active?.text ?: "",
                        snackbar = snackbar,
                    )
                    Tab.Settings -> SettingsScreen(
                        container = container,
                        snackbar = snackbar,
                        onOpen = { sub = it },
                    )
                }
            }
        }
    }
}

const val DEFAULT_SCRIPT = """REM KEYSTRIKE demo
REM Types a greeting then presses Enter
TEXT "Hello from KEYSTRIKE"
WAIT 200
KEY ENTER
"""
