package com.keystrike.language

class Parser(private val tokens: List<Token>) {
    private var i = 0
    private val errors = mutableListOf<ParseError>()

    fun parse(): ParseResult {
        val stmts = mutableListOf<Stmt>()
        while (!at(TokenKind.EOF)) {
            if (at(TokenKind.NEWLINE)) { i++; continue }
            val stmt = statement()
            if (stmt != null) stmts.add(stmt) else recoverLine()
        }
        return if (errors.isEmpty()) ParseResult.Success(Program(stmts))
        else ParseResult.Failure(errors.toList())
    }

    private fun statement(): Stmt? {
        val t = peek()
        if (t.kind != TokenKind.IDENT) {
            err("Expected command, got '${t.text}'", t.pos); return null
        }
        val kw = t.text.uppercase()
        return when (kw) {
            "REM" -> rem()
            "TEXT" -> text(false)
            "TEXTLN" -> text(true)
            "KEY" -> key()
            "COMBO" -> combo()
            "HOLD" -> hold()
            "RELEASE" -> release()
            "WAIT", "DELAY", "SLEEP" -> waitStmt()
            "REPEAT" -> repeat()
            "PARAM" -> param()
            "LET", "SET" -> letStmt()
            "MOUSE" -> mouse()
            "END" -> { err("Unexpected END", t.pos); null }
            else -> { err("Unknown command '${t.text}'", t.pos); null }
        }
    }

    private fun rem(): Stmt {
        val start = eat().pos
        val sb = StringBuilder()
        while (!at(TokenKind.NEWLINE) && !at(TokenKind.EOF)) {
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(eat().text)
        }
        return RemStmt(sb.toString(), start)
    }

    private fun text(ln: Boolean): Stmt? {
        val start = eat().pos
        val v = readValue() ?: run { err("TEXT expects a string or value", start); return null }
        return if (ln) TextLnStmt(v, start) else TextStmt(v, start)
    }

    private fun key(): Stmt? {
        val start = eat().pos
        val name = readName() ?: run { err("KEY expects a key name", start); return null }
        return KeyStmt(name.uppercase(), start)
    }

    private fun combo(): Stmt? {
        val start = eat().pos
        val parts = mutableListOf<String>()
        val first = readName() ?: run { err("COMBO expects key names like CTRL+ALT+T", start); return null }
        parts.add(first.uppercase())
        while (at(TokenKind.PLUS)) {
            eat()
            val next = readName() ?: run { err("COMBO expects key name after '+'", peek().pos); return null }
            parts.add(next.uppercase())
        }
        if (parts.size < 2) { err("COMBO needs at least modifier+key", start); return null }
        return ComboStmt(parts, start)
    }

    private fun hold(): Stmt? {
        val start = eat().pos
        val name = readName() ?: run { err("HOLD expects a key name", start); return null }
        return HoldStmt(name.uppercase(), start)
    }

    private fun release(): Stmt {
        val start = eat().pos
        val name = if (at(TokenKind.NEWLINE) || at(TokenKind.EOF)) "ALL" else (readName() ?: "ALL")
        return ReleaseStmt(name.uppercase(), start)
    }

    private fun waitStmt(): Stmt? {
        val start = eat().pos
        val n = expectNumber("WAIT expects milliseconds") ?: return null
        if (n < 0) { err("WAIT must be >= 0", start); return null }
        return WaitStmt(n, start)
    }

    private fun repeat(): Stmt? {
        val start = eat().pos
        val n = expectNumber("REPEAT expects a count")?.toInt() ?: return null
        if (n < 0) { err("REPEAT count must be >= 0", start); return null }
        consumeLineEnd()
        val body = mutableListOf<Stmt>()
        while (!at(TokenKind.EOF)) {
            if (at(TokenKind.NEWLINE)) { i++; continue }
            if (at(TokenKind.IDENT) && peek().text.equals("END", true)) { eat(); break }
            val s = statement()
            if (s != null) body.add(s) else recoverLine()
        }
        return RepeatStmt(n, body, start)
    }

    private fun param(): Stmt? {
        val start = eat().pos
        val name = readName() ?: run { err("PARAM expects a name", start); return null }
        val def = if (!at(TokenKind.NEWLINE) && !at(TokenKind.EOF)) readValue() else null
        return ParamStmt(name, def, start)
    }

    private fun letStmt(): Stmt? {
        val start = eat().pos
        val name = readName() ?: run { err("LET expects a variable name", start); return null }
        if (at(TokenKind.EQUAL)) eat()
        val value = readValue() ?: run { err("LET expects a value", start); return null }
        return LetStmt(name, value, start)
    }

    private fun mouse(): Stmt? {
        val start = eat().pos
        val action = readName()?.uppercase() ?: run { err("MOUSE expects action (MOVE/CLICK/SCROLL)", start); return null }
        return when (action) {
            "MOVE" -> {
                val x = expectNumber("MOUSE MOVE expects x")?.toInt() ?: return null
                val y = expectNumber("MOUSE MOVE expects y")?.toInt() ?: return null
                MouseMoveStmt(x, y, start)
            }
            "CLICK" -> {
                val btn = readName()?.uppercase() ?: "LEFT"
                MouseClickStmt(btn, start)
            }
            "SCROLL" -> {
                val amt = expectNumber("MOUSE SCROLL expects amount")?.toInt() ?: return null
                MouseScrollStmt(amt, start)
            }
            else -> { err("Unknown MOUSE action '$action'", start); null }
        }
    }

    private fun readValue(): String? {
        val t = peek()
        return when (t.kind) {
            TokenKind.STRING -> { eat().text }
            TokenKind.NUMBER -> { eat().text }
            TokenKind.IDENT -> { eat().text }
            else -> null
        }
    }

    private fun readName(): String? {
        val t = peek()
        return when (t.kind) {
            TokenKind.IDENT -> eat().text
            TokenKind.NUMBER -> eat().text // allow key names like F1
            else -> null
        }
    }

    private fun expectNumber(msg: String): Long? {
        val t = peek()
        if (t.kind != TokenKind.NUMBER) { err(msg, t.pos); return null }
        return eat().text.toLongOrNull() ?: run { err(msg, t.pos); null }
    }

    private fun consumeLineEnd() {
        while (at(TokenKind.NEWLINE)) i++
    }

    private fun recoverLine() {
        while (!at(TokenKind.NEWLINE) && !at(TokenKind.EOF)) i++
        if (at(TokenKind.NEWLINE)) i++
    }

    private fun at(kind: TokenKind) = peek().kind == kind
    private fun peek(): Token = tokens.getOrElse(i) { tokens.last() }
    private fun eat(): Token = peek().also { if (i < tokens.size) i++ }
    private fun err(msg: String, pos: SourcePos) { errors.add(ParseError(msg, pos)) }
}

fun parse(source: String): ParseResult = Parser(Lexer(source).lex()).parse()
