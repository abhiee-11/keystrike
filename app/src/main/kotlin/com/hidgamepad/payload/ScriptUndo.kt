package com.hidgamepad.payload

/**
 * Undo history for the script editor.
 *
 * Every edit records the text it replaced, so one undo restores the previous state - which makes
 * Clear a single press to reverse. Bounded so a long editing session cannot grow without limit;
 * the oldest states fall off first.
 */
class ScriptUndo(private val limit: Int = DEFAULT_LIMIT) {

    private val entries = ArrayDeque<String>()

    val canUndo: Boolean get() = entries.isNotEmpty()

    val size: Int get() = entries.size

    /** Record the text an edit replaced. Returns true when the stack changed. */
    fun record(previous: String): Boolean {
        if (entries.lastOrNull() == previous) return false
        entries.addLast(previous)
        while (entries.size > limit) entries.removeFirst()
        return true
    }

    /** Pop the newest state, or null when there is nothing to restore. */
    fun undo(): String? = entries.removeLastOrNull()

    fun clear() = entries.clear()

    companion object {
        const val DEFAULT_LIMIT = 100
    }
}
