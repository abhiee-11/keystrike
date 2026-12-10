package com.keystrike.editor

/**
 * Cursor-relative text operations used by the editor command palette.
 * Each function takes the document and the caret offset and returns the new
 * document plus the caret offset to restore.
 */
object TextEdits {

    data class Result(val text: String, val caret: Int)

    fun lineStart(text: String, caret: Int): Int =
        text.lastIndexOf('\n', (caret - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }

    fun lineEnd(text: String, caret: Int): Int {
        val i = text.indexOf('\n', caret)
        return if (i < 0) text.length else i
    }

    /** Number of gutter lines: a trailing newline shows one final empty line. */
    fun lineCount(text: String): Int = if (text.isEmpty()) 1 else text.count { it == '\n' } + 1

    fun lineNumberAt(text: String, caret: Int): Int {
        val upTo = caret.coerceIn(0, text.length)
        return text.substring(0, upTo).count { it == '\n' } + 1
    }

    fun currentLine(text: String, caret: Int): String =
        text.substring(lineStart(text, caret), lineEnd(text, caret))

    /** Adds or removes "REM " on every line touched by the caret. */
    fun toggleComment(text: String, caret: Int): Result {
        val start = lineStart(text, caret)
        val end = lineEnd(text, caret)
        val line = text.substring(start, end)
        val indent = line.takeWhile { it == ' ' || it == '\t' }
        val body = line.substring(indent.length)
        val commented = body.startsWith("REM ") || body.startsWith("#") || body.startsWith("//")
        val newLine = if (commented) {
            when {
                body.startsWith("REM ") -> indent + body.removePrefix("REM ")
                body.startsWith("//") -> indent + body.removePrefix("//").removePrefix(" ")
                else -> indent + body.removePrefix("#").removePrefix(" ")
            }
        } else indent + "REM " + body
        val newText = text.substring(0, start) + newLine + text.substring(end)
        return Result(newText, start + newLine.length)
    }

    fun trimTrailingWhitespace(text: String): Result {
        val cleaned = text.split('\n').joinToString("\n") { it.trimEnd() }
        return Result(cleaned, cleaned.length)
    }

    fun replaceAll(text: String, find: String, replace: String): Result {
        if (find.isEmpty()) return Result(text, text.length)
        val replaced = text.replace(find, replace)
        return Result(replaced, replaced.length)
    }

    fun indicesOf(text: String, find: String): List<Int> {
        if (find.isEmpty()) return emptyList()
        val out = mutableListOf<Int>()
        var i = text.indexOf(find)
        while (i >= 0) {
            out += i
            i = text.indexOf(find, i + find.length)
        }
        return out
    }

    /** Next match at or after the caret, wrapping to the top. */
    fun findNext(text: String, find: String, caret: Int): Result? {
        if (find.isEmpty()) return null
        val from = caret.coerceIn(0, text.length)
        var idx = text.indexOf(find, from)
        if (idx < 0) idx = text.indexOf(find)
        if (idx < 0) return null
        return Result(text, idx + find.length)
    }

    /** Indents every non-blank line by two spaces. */
    fun indentBlock(text: String, caret: Int): Result {
        val start = lineStart(text, caret)
        val end = lineEnd(text, caret)
        val block = text.substring(start, end)
        val indented = block.split('\n').joinToString("\n") { if (it.isBlank()) it else "  $it" }
        val newText = text.substring(0, start) + indented + text.substring(end)
        return Result(newText, start + indented.length)
    }

    /** Inserts text at the caret and places the caret after it. */
    fun insert(text: String, caret: Int, snippet: String): Result {
        val at = caret.coerceIn(0, text.length)
        val newText = text.substring(0, at) + snippet + text.substring(at)
        return Result(newText, at + snippet.length)
    }
}
