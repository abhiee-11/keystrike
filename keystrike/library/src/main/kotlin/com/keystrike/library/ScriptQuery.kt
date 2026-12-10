package com.keystrike.library

/** Query and ordering for the script library. Pure functions over name/content. */
object ScriptQuery {

    data class Entry(val name: String, val content: String, val modified: Long)

    fun search(entries: List<Entry>, query: String, inContent: Boolean = false): List<Entry> {
        val q = query.trim()
        if (q.isEmpty()) return entries
        return entries.filter {
            it.name.contains(q, true) || (inContent && it.content.contains(q, true))
        }
    }

    fun sortByName(entries: List<Entry>): List<Entry> = entries.sortedBy { it.name.lowercase() }
    fun sortByModified(entries: List<Entry>): List<Entry> = entries.sortedByDescending { it.modified }

    fun stats(entry: Entry): Stats = Stats(
        lines = if (entry.content.isEmpty()) 0 else entry.content.count { it == '\n' } + 1,
        characters = entry.content.length,
        commands = entry.content.lineSequence()
            .map { it.trim().substringBefore(' ') }
            .count { it.isNotEmpty() && !it.startsWith("REM", true) && !it.startsWith("#") },
    )

    data class Stats(val lines: Int, val characters: Int, val commands: Int)

    /** Group by first-letter bucket, useful for a sectioned list. */
    fun bucket(entries: List<Entry>): Map<Char, List<Entry>> =
        entries.groupBy { it.name.firstOrNull()?.uppercaseChar() ?: '#' }
            .toSortedMap()
}
