package com.keystrike.language

sealed interface Stmt { val pos: SourcePos }

data class Program(val statements: List<Stmt>)

data class RemStmt(val text: String, override val pos: SourcePos) : Stmt
data class TextStmt(val value: String, override val pos: SourcePos) : Stmt
data class TextLnStmt(val value: String, override val pos: SourcePos) : Stmt
data class KeyStmt(val key: String, override val pos: SourcePos) : Stmt
data class ComboStmt(val parts: List<String>, override val pos: SourcePos) : Stmt {
    val modifiers: List<String> get() = parts.dropLast(1)
    val key: String get() = parts.last()
}
data class HoldStmt(val key: String, override val pos: SourcePos) : Stmt
data class ReleaseStmt(val target: String, override val pos: SourcePos) : Stmt // "ALL" or key name
data class WaitStmt(val ms: Long, override val pos: SourcePos) : Stmt
data class RepeatStmt(val count: Int, val body: List<Stmt>, override val pos: SourcePos) : Stmt
data class ParamStmt(val name: String, val defaultValue: String?, override val pos: SourcePos) : Stmt
data class LetStmt(val name: String, val value: String, override val pos: SourcePos) : Stmt
data class MouseMoveStmt(val x: Int, val y: Int, override val pos: SourcePos) : Stmt
data class MouseClickStmt(val button: String, override val pos: SourcePos) : Stmt
data class MouseScrollStmt(val amount: Int, override val pos: SourcePos) : Stmt
