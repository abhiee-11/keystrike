package com.keystrike.language

data class SourcePos(val line: Int, val col: Int) {
    override fun toString(): String = "$line:$col"
}

enum class TokenKind {
    IDENT, STRING, NUMBER,
    PLUS, EQUAL,
    NEWLINE, EOF
}

data class Token(val kind: TokenKind, val text: String, val pos: SourcePos)
