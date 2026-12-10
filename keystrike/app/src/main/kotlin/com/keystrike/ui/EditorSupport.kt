package com.keystrike.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

val SynKeyword = Color(0xFFE0555F)
val SynCommand = Color(0xFFFF8A7A)
val SynString = Color(0xFF7FC98F)
val SynComment = Color(0xFF6A6A78)
val SynNumber = Color(0xFFD4A24C)
val SynKey = Color(0xFF66B8D6)

private val COMMANDS = setOf(
    "REM", "TEXT", "TEXTLN", "KEY", "COMBO", "HOLD", "RELEASE", "WAIT", "DELAY", "SLEEP",
    "REPEAT", "END", "PARAM", "LET", "SET", "MOUSE", "MOVE", "CLICK", "SCROLL", "ALL",
)

private val KEY_NAMES = setOf(
    "ENTER", "RETURN", "TAB", "ESC", "ESCAPE", "SPACE", "BACKSPACE", "DELETE", "INSERT",
    "HOME", "END", "PAGEUP", "PAGEDOWN", "UP", "DOWN", "LEFT", "RIGHT", "CAPSLOCK", "MENU",
    "CTRL", "CONTROL", "SHIFT", "ALT", "META", "GUI", "WIN", "CMD", "OPTION", "SUPER",
    "PRINTSCREEN", "NUMLOCK", "SCROLLLOCK", "PAUSE", "LEFT", "RIGHT", "MIDDLE", "F1", "F2",
    "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12",
)

object HighlightTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(highlight(text.text), OffsetMapping.Identity)
}

fun highlight(src: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = src.length
    var atLineStart = true
    while (i < n) {
        val c = src[i]
        if (c == '\n') { append(c); i++; atLineStart = true; continue }
        if (c == '"') {
            val end = findStringEnd(src, i + 1)
            withStyle(SpanStyle(color = SynString)) { append(src.substring(i, end)) }
            i = end; atLineStart = false; continue
        }
        if ((c == '#' ) || (c == '/' && i + 1 < n && src[i + 1] == '/')) {
            var end = i
            while (end < n && src[end] != '\n') end++
            withStyle(SpanStyle(color = SynComment)) { append(src.substring(i, end)) }
            i = end; atLineStart = false; continue
        }
        if (c.isLetter() || c == '_') {
            var end = i
            while (end < n && (src[end].isLetterOrDigit() || src[end] == '_' || src[end] == '-')) end++
            val word = src.substring(i, end)
            val upper = word.uppercase()
            when {
                upper == "REM" && atLineStart -> {
                    var e = end
                    while (e < n && src[e] != '\n') e++
                    withStyle(SpanStyle(color = SynComment)) { append(src.substring(i, e)) }
                    i = e; atLineStart = false; continue
                }
                upper in COMMANDS && atLineStart -> withStyle(SpanStyle(color = SynCommand, fontWeight = FontWeight.SemiBold)) { append(word) }
                upper in COMMANDS -> withStyle(SpanStyle(color = SynCommand)) { append(word) }
                upper in KEY_NAMES -> withStyle(SpanStyle(color = SynKey)) { append(word) }
                else -> append(word)
            }
            i = end; atLineStart = false; continue
        }
        if (c.isDigit()) {
            var end = i
            while (end < n && src[end].isDigit()) end++
            withStyle(SpanStyle(color = SynNumber)) { append(src.substring(i, end)) }
            i = end; atLineStart = false; continue
        }
        append(c); i++
        if (c != ' ' && c != '\t') atLineStart = false
    }
}

private fun findStringEnd(src: String, from: Int): Int {
    var i = from
    while (i < src.length) {
        val c = src[i]
        if (c == '\\') { i += 2; continue }
        if (c == '"') return i + 1
        if (c == '\n') return i
        i++
    }
    return src.length
}

data class Suggestion(val label: String, val insert: String, val detail: String)

object Autocomplete {
    private val base = listOf(
        Suggestion("TEXT", "TEXT \"\"", "type text"),
        Suggestion("TEXTLN", "TEXTLN \"\"", "type text + Enter"),
        Suggestion("KEY ENTER", "KEY ENTER", "press key"),
        Suggestion("COMBO CTRL+ALT+T", "COMBO CTRL+ALT+T", "key combo"),
        Suggestion("WAIT 500", "WAIT 500", "delay ms"),
        Suggestion("REPEAT 3 ... END", "REPEAT 3\n  KEY A\nEND", "loop block"),
        Suggestion("PARAM name", "PARAM name \"default\"", "runtime parameter"),
        Suggestion("LET name", "LET name \"value\"", "variable"),
        Suggestion("HOLD SHIFT", "HOLD SHIFT", "hold modifier"),
        Suggestion("RELEASE ALL", "RELEASE ALL", "release inputs"),
        Suggestion("MOUSE CLICK LEFT", "MOUSE CLICK LEFT", "mouse click"),
        Suggestion("MOUSE MOVE 10 10", "MOUSE MOVE 10 10", "mouse move"),
        Suggestion("REM", "REM ", "comment"),
    )

    fun forContext(lineText: String): List<Suggestion> {
        val prefix = lineText.trimStart().substringBefore(' ')
        if (prefix.isEmpty()) return base.take(6)
        val p = prefix.uppercase()
        return base.filter { it.label.uppercase().startsWith(p) || it.label.uppercase().contains(p) }
            .ifEmpty { base.filter { it.label.uppercase().startsWith("KEY") }.take(4) }
    }
}
