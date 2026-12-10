package com.keystrike.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateListOf

data class EditorTab(
    val id: Long,
    var name: String,
    var text: String,
    var dirty: Boolean = false,
)

class EditorTabsState {
    val tabs: SnapshotStateList<EditorTab> = mutableStateListOf()
    var activeId by mutableLongStateOf(-1L)
    private var nextId = 1L

    fun active(): EditorTab? = tabs.firstOrNull { it.id == activeId }

    fun open(name: String, content: String, reuseIfOpen: Boolean = true): EditorTab {
        if (reuseIfOpen) {
            val existing = tabs.firstOrNull { it.name == name }
            if (existing != null) { activeId = existing.id; return existing }
        }
        val t = EditorTab(nextId++, name, content)
        tabs.add(t)
        activeId = t.id
        return t
    }

    fun newTab() = open("untitled${if (tabs.any { it.name.startsWith("untitled") }) "_${nextId}" else ""}", "")

    fun select(id: Long) { activeId = id }

    fun close(id: Long) {
        val idx = tabs.indexOfFirst { it.id == id }
        if (idx < 0) return
        tabs.removeAt(idx)
        if (activeId == id) activeId = tabs.getOrNull(idx)?.id ?: tabs.lastOrNull()?.id ?: -1L
    }

    fun updateText(text: String) {
        active()?.let { it.text = text; it.dirty = true }
    }

    fun updateName(name: String) {
        active()?.let { it.name = name; it.dirty = true }
    }

    fun markSaved() { active()?.dirty = false }
}
