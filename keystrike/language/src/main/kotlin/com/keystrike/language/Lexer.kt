package com.keystrike.language

class Lexer(private val source: String) {
    private var i = 0
    private var line = 1
    private var col = 1

    fun lex(): List<Token> {
        val out = mutableListOf<Token>()
        while (true) {
            val t = next()
            out.add(t)
            if (t.kind == TokenKind.EOF) break
        }
        return out
    }

    private fun peek(): Char = if (i < source.length) source[i] else '\u0000'
    private fun peek2(): Char = if (i + 1 < source.length) source[i + 1] else '\u0000'
    private fun advance(): Char {
        val c = peek()
        i++
        if (c == '\n') { line++; col = 1 } else { col++ }
        return c
    }

    private fun next(): Token {
        skipSpaces()
        val pos = SourcePos(line, col)
        val c = peek()
        if (c == '\u0000') return Token(TokenKind.EOF, "", pos)
        if (c == '\n') { advance(); return Token(TokenKind.NEWLINE, "\\n", pos) }
        if (c == '\r') { advance(); if (peek() == '\n') advance(); return Token(TokenKind.NEWLINE, "\\n", pos) }
        if (c == '/' && peek2() == '/') {
            while (peek() != '\n' && peek() != '\u0000') advance()
            return next()
        }
        if (c == '#') {
            // treat as REM comment only when at line start context? simpler: treat as comment
            while (peek() != '\n' && peek() != '\u0000') advance()
            return next()
        }
        if (c == '"') return string(pos)
        if (c == '+') { advance(); return Token(TokenKind.PLUS, "+", pos) }
        if (c == '=') { advance(); return Token(TokenKind.EQUAL, "=", pos) }
        if (c == '-' && peek2().isDigit()) return number(pos, negative = true)
        if (c.isDigit()) return number(pos)
        if (isIdentStart(c)) return ident(pos)
        // unknown single char - emit as ident so parser can handle symbols like ; [ ]
        advance()
        return Token(TokenKind.IDENT, c.toString(), pos)
    }

    private fun skipSpaces() {
        while (peek() == ' ' || peek() == '\t') advance()
    }

    private fun string(pos: SourcePos): Token {
        advance() // opening quote
        val sb = StringBuilder()
        while (peek() != '\u0000' && peek() != '"' && peek() != '\n') {
            val c = advance()
            if (c == '\\' && peek() != '\u0000') {
                when (val n = advance()) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    else -> { sb.append('\\'); sb.append(n) }
                }
            } else sb.append(c)
        }
        if (peek() == '"') advance()
        return Token(TokenKind.STRING, sb.toString(), pos)
    }

    private fun number(pos: SourcePos, negative: Boolean = false): Token {
        val sb = StringBuilder()
        if (negative) sb.append(advance()) // '-'
        while (peek().isDigit()) sb.append(advance())
        return Token(TokenKind.NUMBER, sb.toString(), pos)
    }

    private fun ident(pos: SourcePos): Token {
        val sb = StringBuilder()
        while (isIdentPart(peek())) sb.append(advance())
        return Token(TokenKind.IDENT, sb.toString(), pos)
    }

    private fun isIdentStart(c: Char) = c.isLetter() || c == '_' || c == '$'
    private fun isIdentPart(c: Char) = c.isLetterOrDigit() || c == '_' || c == '-' || c == '.'
}
