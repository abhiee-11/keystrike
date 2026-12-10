package com.keystrike.storage

/**
 * Minimal tab-separated record codec used by every on-disk store in KEYSTRIKE.
 * Fields are escaped so that tabs, newlines and backslashes survive a round trip.
 */
object Tsv {

    fun escape(value: String): String {
        val out = StringBuilder(value.length + 8)
        for (c in value) {
            when (c) {
                '\\' -> out.append("\\\\")
                '\t' -> out.append("\\t")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                else -> out.append(c)
            }
        }
        return out.toString()
    }

    fun unescape(value: String): String {
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    'r' -> out.append('\r')
                    '\\' -> out.append('\\')
                    else -> { out.append(c); out.append(value[i + 1]) }
                }
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    fun encode(fields: List<String>): String = fields.joinToString("\t") { escape(it) }

    fun encode(vararg fields: String): String = encode(fields.toList())

    fun decode(line: String): List<String> = line.split('\t').map { unescape(it) }

    /** Splits a document into non-empty rows. */
    fun decodeAll(text: String): List<List<String>> =
        text.lineSequence().filter { it.isNotBlank() }.map { decode(it) }.toList()
}
