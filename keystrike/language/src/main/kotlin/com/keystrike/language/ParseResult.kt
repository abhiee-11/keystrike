package com.keystrike.language

data class ParseError(val message: String, val pos: SourcePos) {
    override fun toString(): String = "Line ${pos.line}:${pos.col}: $message"
}

sealed interface ParseResult {
    data class Success(val program: Program) : ParseResult
    data class Failure(val errors: List<ParseError>) : ParseResult
}
