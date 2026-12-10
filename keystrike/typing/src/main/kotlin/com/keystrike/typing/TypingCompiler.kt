package com.keystrike.typing

import com.keystrike.hid.HidReport

class TypingCompiler(private val layout: Layout = UsLayout) {

    fun compileText(text: String): TypingResult {
        val reports = mutableListOf<HidReport>()
        val diags = mutableListOf<TypingDiagnostic>()
        for (ch in text) {
            val stroke = layout.map(ch)
            if (stroke == null) {
                diags.add(TypingDiagnostic(ch, CharKind.UNSUPPORTED, "Character '$ch' (U+${ch.code.toString(16).uppercase()}) not supported by ${layout.name} layout"))
                continue
            }
            reports.add(keyReport(stroke.usage, stroke.modifiers, "type:$ch"))
            reports.add(releaseReport())
        }
        return TypingResult(reports, diags)
    }

    fun compileKey(name: String): TypingResult {
        val usage = KeyMap.usageOf(name)
            ?: return TypingResult(emptyList(), listOf(TypingDiagnostic('\u0000', CharKind.UNSUPPORTED, "Unknown key '$name'")))
        return TypingResult(listOf(keyReport(usage, 0, "key:$name"), releaseReport()), emptyList())
    }

    fun compileCombo(parts: List<String>): TypingResult {
        if (parts.isEmpty()) return TypingResult(emptyList(), listOf(TypingDiagnostic('\u0000', CharKind.UNSUPPORTED, "Empty combo")))
        var mods = 0
        var keyUsage: Int? = null
        val diags = mutableListOf<TypingDiagnostic>()
        for (p in parts) {
            val mod = KeyMap.modifierOf(p)
            if (mod != null) { mods = mods or mod; continue }
            val usage = KeyMap.usageOf(p)
            if (usage != null) { keyUsage = usage; continue }
            diags.add(TypingDiagnostic('\u0000', CharKind.UNSUPPORTED, "Unknown key/modifier '$p' in combo"))
        }
        if (keyUsage == null) {
            // modifier-only combo (e.g. CTRL) - press modifier alone
            if (mods != 0 && diags.isEmpty()) {
                return TypingResult(listOf(keyReport(0, mods, "combo:${parts.joinToString("+")}"), releaseReport()), emptyList())
            }
            if (diags.isEmpty()) diags.add(TypingDiagnostic('\u0000', CharKind.UNSUPPORTED, "Combo has no key: ${parts.joinToString("+")}"))
            return TypingResult(emptyList(), diags)
        }
        val label = "combo:${parts.joinToString("+")}"
        return TypingResult(listOf(keyReport(keyUsage, mods, label), releaseReport()), diags)
    }

    fun compileHold(name: String): TypingResult {
        val mod = KeyMap.modifierOf(name)
        if (mod != null) return TypingResult(listOf(keyReport(0, mod, "hold:$name")), emptyList())
        val usage = KeyMap.usageOf(name)
            ?: return TypingResult(emptyList(), listOf(TypingDiagnostic('\u0000', CharKind.UNSUPPORTED, "Unknown key '$name'")))
        return TypingResult(listOf(keyReport(usage, 0, "hold:$name")), emptyList())
    }

    fun compileRelease(name: String): TypingResult {
        // for P1 release means release all (full HID keyboard report is stateless per report)
        return TypingResult(listOf(releaseReport("release:$name")), emptyList())
    }
}
