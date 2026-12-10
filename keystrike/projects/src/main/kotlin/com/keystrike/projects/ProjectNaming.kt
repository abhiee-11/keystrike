package com.keystrike.projects

/** Rules for script/project names. Shared by Library, Studio and Templates. */
object ProjectNaming {

    private val illegal = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|', '\n', '\r', '\t')
    private const val MAX = 64

    /** Makes any user string safe to use as a file name. Never throws. */
    fun sanitize(raw: String): String {
        var out = raw.trim().map { if (it in illegal) '_' else it }.joinToString("")
        out = out.replace(Regex("\\s+"), " ").trim('.', ' ')
        if (out.isEmpty()) out = "untitled"
        if (out.length > MAX) out = out.take(MAX).trim()
        return out
    }

    /** Returns null when valid, otherwise a human-readable reason. */
    fun validate(raw: String): String? {
        val name = raw.trim()
        return when {
            name.isEmpty() -> "Name cannot be empty."
            name.length > MAX -> "Name is longer than $MAX characters."
            name.any { it in illegal } -> "Name contains a character that cannot be stored: ${name.filter { it in illegal }.toSet().joinToString(" ")}"
            name == "." || name == ".." -> "Name cannot be '.' or '..'."
            name.startsWith(".") -> "Names starting with '.' are reserved."
            else -> null
        }
    }

    /** Appends a numeric suffix until the name is unused. */
    fun unique(base: String, existing: Collection<String>): String {
        val clean = sanitize(base)
        val taken = existing.map { it.lowercase() }.toHashSet()
        if (clean.lowercase() !in taken) return clean
        var n = 2
        while ("${clean}_$n".lowercase() in taken) n++
        return "${clean}_$n"
    }

    /** "my_script.ks" -> "my_script". */
    fun displayName(fileName: String): String =
        fileName.substringBeforeLast('.', fileName)
}
