package com.keystrike.validation

data class ImportResult(val output: String, val warnings: List<String>)

object DuckyImport {
    /**
     * Converts a DuckyScript (v1-ish) payload to KEYSTRIKE script.
     * Unsupported lines are preserved as REM comments with a warning.
     */
    fun convert(source: String): ImportResult {
        val out = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        out += "REM Converted from DuckyScript by KEYSTRIKE"
        source.lines().forEachIndexed { idx, raw ->
            val line = raw.trimEnd()
            val trimmed = line.trim()
            if (trimmed.isEmpty()) { out += ""; return@forEachIndexed }
            val parts = trimmed.split(Regex("\\s+"), limit = 2)
            val cmd = parts[0].uppercase()
            val arg = parts.getOrElse(1) { "" }
            when (cmd) {
                "REM" -> out += "REM $arg"
                "DELAY" -> out += "WAIT ${arg.ifBlank { "1000" }}"
                "STRING" -> out += "TEXT ${quote(arg)}"
                "STRINGLN" -> out += "TEXTLN ${quote(arg)}"
                "ENTER", "RETURN" -> out += "KEY ENTER"
                "TAB" -> out += "KEY TAB"
                "ESCAPE", "ESC" -> out += "KEY ESC"
                "BACKSPACE" -> out += "KEY BACKSPACE"
                "UP", "DOWN", "LEFT", "RIGHT" -> out += "KEY $cmd"
                "DELETE" -> out += "KEY DELETE"
                "SPACE" -> out += "KEY SPACE"
                "GUI", "WINDOWS", "META", "COMMAND" -> {
                    if (arg.isBlank()) out += "KEY META" else out += "COMBO META+${arg.uppercase()}"
                }
                "CTRL", "CONTROL" -> {
                    if (arg.isBlank()) out += "KEY CTRL" else out += "COMBO ${combo("CTRL", arg)}"
                }
                "ALT" -> {
                    if (arg.isBlank()) out += "KEY ALT" else out += "COMBO ${combo("ALT", arg)}"
                }
                "SHIFT" -> {
                    if (arg.isBlank()) out += "KEY SHIFT" else out += "COMBO ${combo("SHIFT", arg)}"
                }
                "CTRL-ALT", "CTRL-SHIFT", "ALT-SHIFT", "COMMAND-OPTION", "CTRL-ALT-SHIFT" -> {
                    val mods = cmd.replace("COMMAND", "META").replace("OPTION", "ALT").split("-")
                    val all = (mods + arg.split(Regex("\\s+")).filter { it.isNotBlank() }).joinToString("+")
                    out += "COMBO $all"
                }
                "MENU", "APP" -> out += "KEY MENU"
                "CAPSLOCK" -> out += "KEY CAPSLOCK"
                "PRINTSCREEN" -> out += "KEY PRINTSCREEN"
                "INSERT" -> out += "KEY INSERT"
                "HOME" -> out += "KEY HOME"
                "END" -> out += "KEY END"
                "PAGEUP" -> out += "KEY PAGEUP"
                "PAGEDOWN" -> out += "KEY PAGEDOWN"
                "F1","F2","F3","F4","F5","F6","F7","F8","F9","F10","F11","F12" -> out += "KEY $cmd"
                else -> {
                    val msg = "Line ${idx + 1}: unsupported DuckyScript command '$cmd' preserved as comment"
                    warnings += msg
                    out += "REM TODO $msg"
                    out += "REM $trimmed"
                }
            }
        }
        return ImportResult(out.joinToString("\n"), warnings)
    }

    private fun quote(s: String): String = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    private fun combo(first: String, rest: String): String {
        val parts = rest.split(Regex("\\s+")).filter { it.isNotBlank() }.map { it.uppercase() }
        return (listOf(first) + parts).joinToString("+")
    }
}
