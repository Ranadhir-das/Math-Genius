package com.mathgenius.math.engine.parser

import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.model.SolveStatus
import java.math.BigInteger

enum class UnaryOp(val symbol: String) {
    PLUS("+"),
    NEGATE("-"),
    PERCENT("%")
}

enum class BinaryOp(val symbol: String, val displaySymbol: String) {
    ADD("+", "+"),
    SUBTRACT("-", "−"),
    MULTIPLY("*", "×"),
    DIVIDE("/", "÷"),
    POWER("^", "^")
}

/**
 * Pure-Kotlin Abstract Syntax Tree for mathematical expressions and equations.
 */
sealed interface MathExpr {
    data class NumberNode(
        val rawText: String,
        val value: Rational,
        val isDecimalLiteral: Boolean
    ) : MathExpr

    data class MixedFractionNode(
        val whole: BigInteger,
        val numerator: BigInteger,
        val denominator: BigInteger
    ) : MathExpr {
        fun toImproperRational(): Rational {
            val improperNum = whole.multiply(denominator).add(numerator)
            return Rational.of(improperNum, denominator)
        }

        fun formatDisplay(): String = "$whole $numerator/$denominator"
    }

    data class VariableNode(val name: String) : MathExpr

    data class UnaryOpNode(
        val op: UnaryOp,
        val operand: MathExpr
    ) : MathExpr

    data class BinaryOpNode(
        val op: BinaryOp,
        val left: MathExpr,
        val right: MathExpr
    ) : MathExpr

    data class FunctionCallNode(
        val name: String,
        val arguments: List<MathExpr>
    ) : MathExpr

    data class EquationNode(
        val left: MathExpr,
        val right: MathExpr
    ) : MathExpr
}

enum class AlgebraIntent {
    SIMPLIFY,
    EXPAND,
    FACTOR,
    SUBSTITUTE
}

enum class PercentageKind {
    PERCENT_OF,
    PERCENT_INCREASE,
    PERCENT_DECREASE,
    FIND_ORIGINAL_AFTER_INCREASE,
    FIND_ORIGINAL_AFTER_DECREASE,
    CONVERT_TO_FRACTION,
    CONVERT_TO_DECIMAL,
    PERCENTAGE_VALUE
}

enum class FractionIntent {
    SIMPLIFY,
    TO_DECIMAL,
    TO_FRACTION,
    EQUIVALENT_FRACTIONS
}

sealed interface ParsedCommand {
    val originalText: String
    val normalizedText: String

    data class NumericExpression(
        val expr: MathExpr,
        override val originalText: String,
        override val normalizedText: String,
        val hasDecimalLiteral: Boolean,
        val hasFractionExpression: Boolean,
        val hasMixedFraction: Boolean,
        val hasPowerOrRoot: Boolean
    ) : ParsedCommand

    data class Equation(
        val equation: MathExpr.EquationNode,
        override val originalText: String,
        override val normalizedText: String,
        val hasDecimalLiteral: Boolean
    ) : ParsedCommand

    data class Algebra(
        val intent: AlgebraIntent,
        val expr: MathExpr,
        val substitutions: Map<String, MathExpr> = emptyMap(),
        override val originalText: String,
        override val normalizedText: String,
        val hasDecimalLiteral: Boolean
    ) : ParsedCommand

    data class Percentage(
        val kind: PercentageKind,
        val percent: Rational,
        val value: Rational? = null,
        override val originalText: String,
        override val normalizedText: String
    ) : ParsedCommand

    data class FractionOperation(
        val intent: FractionIntent,
        val expr: MathExpr,
        override val originalText: String,
        override val normalizedText: String
    ) : ParsedCommand
}

class MathParseException(
    val status: SolveStatus,
    val title: String,
    override val message: String,
    val position: Int? = null,
    val suggestion: String? = null
) : RuntimeException(message)

/**
 * Helper utilities for inspecting and formatting [MathExpr] trees.
 */
object MathAstUtils {

    fun collectVariables(expr: MathExpr): Set<String> {
        val vars = sortedSetOf<String>()
        fun visit(node: MathExpr) {
            when (node) {
                is MathExpr.VariableNode -> vars.add(node.name)
                is MathExpr.UnaryOpNode -> visit(node.operand)
                is MathExpr.BinaryOpNode -> {
                    visit(node.left)
                    visit(node.right)
                }
                is MathExpr.FunctionCallNode -> node.arguments.forEach(::visit)
                is MathExpr.EquationNode -> {
                    visit(node.left)
                    visit(node.right)
                }
                is MathExpr.NumberNode, is MathExpr.MixedFractionNode -> Unit
            }
        }
        visit(expr)
        return vars
    }

    fun hasDecimalLiteral(expr: MathExpr): Boolean = when (expr) {
        is MathExpr.NumberNode -> expr.isDecimalLiteral
        is MathExpr.UnaryOpNode -> hasDecimalLiteral(expr.operand)
        is MathExpr.BinaryOpNode -> hasDecimalLiteral(expr.left) || hasDecimalLiteral(expr.right)
        is MathExpr.FunctionCallNode -> expr.arguments.any(::hasDecimalLiteral)
        is MathExpr.EquationNode -> hasDecimalLiteral(expr.left) || hasDecimalLiteral(expr.right)
        else -> false
    }

    fun hasMixedFraction(expr: MathExpr): Boolean = when (expr) {
        is MathExpr.MixedFractionNode -> true
        is MathExpr.UnaryOpNode -> hasMixedFraction(expr.operand)
        is MathExpr.BinaryOpNode -> hasMixedFraction(expr.left) || hasMixedFraction(expr.right)
        is MathExpr.FunctionCallNode -> expr.arguments.any(::hasMixedFraction)
        is MathExpr.EquationNode -> hasMixedFraction(expr.left) || hasMixedFraction(expr.right)
        else -> false
    }

    fun hasDivision(expr: MathExpr): Boolean = when (expr) {
        is MathExpr.MixedFractionNode -> true
        is MathExpr.BinaryOpNode -> expr.op == BinaryOp.DIVIDE || hasDivision(expr.left) || hasDivision(expr.right)
        is MathExpr.UnaryOpNode -> hasDivision(expr.operand)
        is MathExpr.FunctionCallNode -> expr.arguments.any(::hasDivision)
        is MathExpr.EquationNode -> hasDivision(expr.left) || hasDivision(expr.right)
        else -> false
    }

    fun hasPowerOrRoot(expr: MathExpr): Boolean = when (expr) {
        is MathExpr.BinaryOpNode -> expr.op == BinaryOp.POWER || hasPowerOrRoot(expr.left) || hasPowerOrRoot(expr.right)
        is MathExpr.FunctionCallNode -> expr.name in setOf("sqrt", "cbrt") || expr.arguments.any(::hasPowerOrRoot)
        is MathExpr.UnaryOpNode -> hasPowerOrRoot(expr.operand)
        is MathExpr.EquationNode -> hasPowerOrRoot(expr.left) || hasPowerOrRoot(expr.right)
        else -> false
    }

    fun hasExplicitParenthesizedProductOrPower(expr: MathExpr): Boolean = when (expr) {
        is MathExpr.BinaryOpNode -> {
            val isExpandableProduct = expr.op == BinaryOp.MULTIPLY &&
                (containsAddOrSub(expr.left) || containsAddOrSub(expr.right))
            val isExpandablePower = expr.op == BinaryOp.POWER && containsAddOrSub(expr.left)
            isExpandableProduct || isExpandablePower ||
                hasExplicitParenthesizedProductOrPower(expr.left) ||
                hasExplicitParenthesizedProductOrPower(expr.right)
        }
        is MathExpr.UnaryOpNode -> hasExplicitParenthesizedProductOrPower(expr.operand)
        is MathExpr.FunctionCallNode -> expr.arguments.any(::hasExplicitParenthesizedProductOrPower)
        is MathExpr.EquationNode ->
            hasExplicitParenthesizedProductOrPower(expr.left) ||
                hasExplicitParenthesizedProductOrPower(expr.right)
        else -> false
    }

    private fun containsAddOrSub(expr: MathExpr): Boolean = when (expr) {
        is MathExpr.BinaryOpNode -> expr.op == BinaryOp.ADD || expr.op == BinaryOp.SUBTRACT
        else -> false
    }

    fun formatExpr(expr: MathExpr, parentPrecedence: Int = 0): String = when (expr) {
        is MathExpr.NumberNode -> expr.rawText
        is MathExpr.MixedFractionNode -> expr.formatDisplay()
        is MathExpr.VariableNode -> expr.name
        is MathExpr.UnaryOpNode -> when (expr.op) {
            UnaryOp.NEGATE -> {
                val inner = formatExpr(expr.operand, 3)
                if (expr.operand is MathExpr.BinaryOpNode &&
                    (expr.operand.op == BinaryOp.ADD || expr.operand.op == BinaryOp.SUBTRACT)
                ) {
                    "-($inner)"
                } else {
                    "-$inner"
                }
            }
            UnaryOp.PLUS -> "+${formatExpr(expr.operand, 3)}"
            UnaryOp.PERCENT -> "${formatExpr(expr.operand, 4)}%"
        }
        is MathExpr.BinaryOpNode -> {
            val prec = when (expr.op) {
                BinaryOp.ADD, BinaryOp.SUBTRACT -> 1
                BinaryOp.MULTIPLY, BinaryOp.DIVIDE -> 2
                BinaryOp.POWER -> 4
            }
            val leftStr = formatExpr(expr.left, prec)
            val rightPrec = when (expr.op) {
                BinaryOp.SUBTRACT, BinaryOp.DIVIDE -> prec + 1
                BinaryOp.POWER -> prec
                else -> prec
            }
            val rightStr = formatExpr(expr.right, rightPrec)
            val combined = when (expr.op) {
                BinaryOp.POWER -> "$leftStr^$rightStr"
                BinaryOp.DIVIDE -> "$leftStr/$rightStr"
                BinaryOp.MULTIPLY -> {
                    // Use clean compact notation for coefficient * variable (e.g. 3x)
                    if (expr.left is MathExpr.NumberNode && expr.right is MathExpr.VariableNode) {
                        "$leftStr$rightStr"
                    } else {
                        "$leftStr × $rightStr"
                    }
                }
                BinaryOp.ADD -> "$leftStr + $rightStr"
                BinaryOp.SUBTRACT -> "$leftStr - $rightStr"
            }
            if (prec < parentPrecedence) "($combined)" else combined
        }
        is MathExpr.FunctionCallNode -> {
            val args = expr.arguments.joinToString(", ") { formatExpr(it, 0) }
            when (expr.name) {
                "sqrt" -> "√($args)"
                "cbrt" -> "∛($args)"
                else -> "${expr.name}($args)"
            }
        }
        is MathExpr.EquationNode -> "${formatExpr(expr.left, 0)} = ${formatExpr(expr.right, 0)}"
    }
}
