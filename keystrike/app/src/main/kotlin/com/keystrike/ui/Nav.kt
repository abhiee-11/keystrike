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

enum class SubScreen { None, Docs, Hosts, Snapshots, Debugger, Console, Inspector }

@Composable
fun KeystrikeRoot(container: AppContainer) {
    var tab by remember { mutableStateOf(Tab.Studio) }
    var sub by remember { mutableStateOf(SubScreen.None) }
    var editorName by remember { mutableStateOf("untitled") }
    var editorText by remember { mutableStateOf(DEFAULT_SCRIPT) }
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
            when {
                sub == SubScreen.Docs -> DocsScreen(onBack = { sub = SubScreen.None })
                sub == SubScreen.Hosts -> HostsScreen(container, onBack = { sub = SubScreen.None }, snackbar = snackbar)
                sub == SubScreen.Snapshots -> SnapshotsScreen(container, onBack = { sub = SubScreen.None }, onOpen = { n, c -> editorName = n; editorText = c; sub = SubScreen.None; tab = Tab.Studio })
                sub == SubScreen.Debugger -> DebuggerScreen(container, scriptText = editorText, onBack = { sub = SubScreen.None })
                sub == SubScreen.Console -> ConsoleScreen(container, onBack = { sub = SubScreen.None })
                sub == SubScreen.Inspector -> InspectorScreen(container, onBack = { sub = SubScreen.None })
                tab == Tab.Studio -> StudioScreen(
                    container = container,
                    name = editorName,
                    text = editorText,
                    onNameChange = { editorName = it },
                    onTextChange = { editorText = it },
                    snackbar = snackbar,
                )
                tab == Tab.Library -> LibraryScreen(
                    container = container,
                    onOpen = { name, content ->
                        editorName = name
                        editorText = content
                        tab = Tab.Studio
                    },
                    snackbar = snackbar,
                )
                tab == Tab.Execute -> ExecuteScreen(
                    container = container,
                    scriptName = editorName,
                    scriptText = editorText,
                    snackbar = snackbar,
                )
                tab == Tab.Settings -> SettingsScreen(container = container, snackbar = snackbar, onOpen = { sub = it })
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
