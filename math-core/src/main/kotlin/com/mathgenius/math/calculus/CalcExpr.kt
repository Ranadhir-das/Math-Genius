package com.mathgenius.math.calculus

import com.mathgenius.math.engine.number.MathLimitExceededException
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.engine.parser.MathParseException
import com.mathgenius.math.model.SolveStatus
import java.math.BigInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Pure-Kotlin symbolic Abstract Syntax Tree tailored for offline Calculus operations
 * (Differentiation, Integration, Limits, and Derivative Applications).
 *
 * Strictly bounded in input length, parser recursion depth, and AST node count so
 * pathological expressions cannot exhaust memory on 3GB/4GB RAM Android phones.
 */
sealed interface CalcExpr {
    data class Const(val value: Rational) : CalcExpr
    data class SymConst(val name: String) : CalcExpr // "e", "pi"
    data class Var(val name: String) : CalcExpr
    data class Neg(val operand: CalcExpr) : CalcExpr
    data class Add(val left: CalcExpr, val right: CalcExpr) : CalcExpr
    data class Sub(val left: CalcExpr, val right: CalcExpr) : CalcExpr
    data class Mul(val left: CalcExpr, val right: CalcExpr) : CalcExpr
    data class Div(val left: CalcExpr, val right: CalcExpr) : CalcExpr
    data class Pow(val base: CalcExpr, val exp: CalcExpr) : CalcExpr
    data class Func(val name: String, val arg: CalcExpr) : CalcExpr
}

object CalcLimits {
    const val MAX_INPUT_LENGTH = 500
    const val MAX_TOKENS = 240
    const val MAX_RECURSION_DEPTH = 48
    const val MAX_AST_NODES = 256
    const val MAX_POLY_DEGREE = 12
    const val MAX_EXP_ABS = 20

    val SUPPORTED_FUNCTIONS = setOf(
        "sin", "cos", "tan", "sec", "csc", "cot",
        "ln", "log", "exp", "sqrt", "cbrt", "abs"
    )
}

internal enum class CalcTokType {
    NUMBER, IDENT, PLUS, MINUS, STAR, SLASH, CARET, LPAREN, RPAREN, PIPE, EOF
}

internal data class CalcToken(val type: CalcTokType, val text: String, val pos: Int)

/**
 * Recursive-descent parser for symbolic calculus expressions.
 * Handles Unicode math symbols, `|expr|` absolute value bars, implicit multiplication,
 * `e`/`pi` symbolic constants, and elementary calculus functions.
 */
object CalcParser {

    fun normalize(raw: String): String {
        var s = raw.trim()
            .replace('×', '*')
            .replace('·', '*')
            .replace('∙', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .replace('–', '-')
            .replace('—', '-')
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("⁴", "^4")
            .replace("⁵", "^5")
            .replace("⁶", "^6")
            .replace("⁷", "^7")
            .replace("⁸", "^8")
            .replace("⁹", "^9")
            .replace("⁰", "^0")
            .replace("¹", "^1")
            .replace("π", "pi")
            .replace("√(", "sqrt(")
            .replace("∛(", "cbrt(")
        s = Regex("""√\s*([a-zA-Z]|\d+(?:\.\d+)?)""").replace(s) { "sqrt(${it.groupValues[1]})" }
        s = Regex("""∛\s*([a-zA-Z]|\d+(?:\.\d+)?)""").replace(s) { "cbrt(${it.groupValues[1]})" }
        // Convert simple non-nested |...| into abs(...)
        s = convertAbsoluteValueBars(s)
        return s.trim()
    }

    private fun convertAbsoluteValueBars(input: String): String {
        if (!input.contains('|')) return input
        val sb = StringBuilder(input.length + 8)
        var open = false
        for (ch in input) {
            if (ch == '|') {
                if (!open) {
                    sb.append("abs(")
                    open = true
                } else {
                    sb.append(')')
                    open = false
                }
            } else {
                sb.append(ch)
            }
        }
        if (open) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Unmatched Absolute Value Bar",
                message = "Found an opening '|' without a matching closing '|'."
            )
        }
        return sb.toString()
    }

    fun parse(rawInput: String): CalcExpr {
        val normalized = normalize(rawInput)
        if (normalized.isBlank()) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Empty Calculus Expression",
                message = "Please supply a mathematical function or expression."
            )
        }
        if (normalized.length > CalcLimits.MAX_INPUT_LENGTH) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Expression Too Long",
                message = "Input exceeds the offline safety limit of ${CalcLimits.MAX_INPUT_LENGTH} characters."
            )
        }
        val tokens = tokenize(normalized)
        return ParserState(tokens).parseAll()
    }

    private fun tokenize(input: String): List<CalcToken> {
        val out = mutableListOf<CalcToken>()
        var i = 0
        val n = input.length
        while (i < n) {
            val ch = input[i]
            if (ch.isWhitespace()) {
                i++
                continue
            }
            if (out.size >= CalcLimits.MAX_TOKENS) {
                throw MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Expression Too Complex",
                    message = "Expression exceeds the offline calculus token limit (${CalcLimits.MAX_TOKENS}).",
                    position = i
                )
            }
            if (ch.isDigit() || ch == '.') {
                val start = i
                var dots = 0
                while (i < n && (input[i].isDigit() || input[i] == '.')) {
                    if (input[i] == '.') dots++
                    i++
                }
                val txt = input.substring(start, i)
                if (dots > 1 || txt == ".") {
                    throw MathParseException(
                        status = SolveStatus.INVALID_INPUT,
                        title = "Invalid Number",
                        message = "Malformed numeric literal '$txt'.",
                        position = start
                    )
                }
                out.add(CalcToken(CalcTokType.NUMBER, txt, start))
                continue
            }
            if (ch.isLetter()) {
                val start = i
                while (i < n && input[i].isLetter()) i++
                val word = input.substring(start, i).lowercase()
                when {
                    word in CalcLimits.SUPPORTED_FUNCTIONS || word == "pi" || word.length == 1 ->
                        out.add(CalcToken(CalcTokType.IDENT, word, start))
                    // Support compact juxtaposition like `xsin(x)` or `ex` only when unambiguous:
                    // Check if word ends with a supported function name (e.g. "xsin" -> "x", "sin")
                    else -> {
                        val matchedFunc = CalcLimits.SUPPORTED_FUNCTIONS
                            .sortedByDescending { it.length }
                            .firstOrNull { word.endsWith(it) && word.length > it.length }
                        if (matchedFunc != null) {
                            val prefix = word.dropLast(matchedFunc.length)
                            if (prefix.length <= 2 && prefix.all { it.isLetter() }) {
                                for (k in prefix.indices) {
                                    out.add(CalcToken(CalcTokType.IDENT, prefix[k].toString(), start + k))
                                }
                                out.add(CalcToken(CalcTokType.IDENT, matchedFunc, start + prefix.length))
                            } else {
                                throw MathParseException(
                                    status = SolveStatus.UNSUPPORTED_OPERATION,
                                    title = "Unrecognized Function",
                                    message = "Unrecognized calculus term '$word'.",
                                    position = start
                                )
                            }
                        } else if (word.length <= 3 && word.all { it in setOf('x', 'y', 'z', 't', 'u', 'e') }) {
                            for (k in word.indices) {
                                out.add(CalcToken(CalcTokType.IDENT, word[k].toString(), start + k))
                            }
                        } else {
                            throw MathParseException(
                                status = SolveStatus.UNSUPPORTED_OPERATION,
                                title = "Unrecognized Function",
                                message = "Function or identifier '$word' is not supported by the offline calculus engine.",
                                position = start,
                                suggestion = "Supported functions: sin, cos, tan, sec, csc, cot, ln, log, exp, sqrt, cbrt, abs."
                            )
                        }
                    }
                }
                continue
            }
            when (ch) {
                '+' -> out.add(CalcToken(CalcTokType.PLUS, "+", i++))
                '-' -> out.add(CalcToken(CalcTokType.MINUS, "-", i++))
                '*' -> out.add(CalcToken(CalcTokType.STAR, "*", i++))
                '/' -> out.add(CalcToken(CalcTokType.SLASH, "/", i++))
                '^' -> out.add(CalcToken(CalcTokType.CARET, "^", i++))
                '(' -> out.add(CalcToken(CalcTokType.LPAREN, "(", i++))
                ')' -> out.add(CalcToken(CalcTokType.RPAREN, ")", i++))
                else -> throw MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Unexpected Character",
                    message = "Unexpected symbol '$ch' at position ${i + 1} in calculus expression.",
                    position = i
                )
            }
        }
        out.add(CalcToken(CalcTokType.EOF, "", n))
        return out
    }

    private class ParserState(private val tokens: List<CalcToken>) {
        private var idx = 0
        private var depth = 0
        private var nodes = 0

        fun parseAll(): CalcExpr {
            val expr = parseAddSub()
            if (peek().type != CalcTokType.EOF) {
                throw MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Syntax Error",
                    message = "Unexpected token '${peek().text}' at position ${peek().pos + 1}.",
                    position = peek().pos
                )
            }
            return expr
        }

        private fun trackNode(): Unit {
            nodes++
            if (nodes > CalcLimits.MAX_AST_NODES) {
                throw MathLimitExceededException(
                    "Calculus expression exceeds safe complexity limit (${CalcLimits.MAX_AST_NODES} nodes)."
                )
            }
        }

        private fun parseAddSub(): CalcExpr {
            var left = parseMulDiv()
            while (peek().type == CalcTokType.PLUS || peek().type == CalcTokType.MINUS) {
                val op = advance().type
                val right = parseMulDiv()
                trackNode()
                left = if (op == CalcTokType.PLUS) CalcExpr.Add(left, right) else CalcExpr.Sub(left, right)
            }
            return left
        }

        private fun parseMulDiv(): CalcExpr {
            var left = parseUnary()
            while (true) {
                when (peek().type) {
                    CalcTokType.STAR -> {
                        advance()
                        val right = parseUnary()
                        trackNode()
                        left = CalcExpr.Mul(left, right)
                    }
                    CalcTokType.SLASH -> {
                        advance()
                        val right = parseUnary()
                        trackNode()
                        left = CalcExpr.Div(left, right)
                    }
                    CalcTokType.LPAREN, CalcTokType.IDENT -> {
                        // Implicit multiplication: 3x, 2sin(x), x(x+1), (x+1)(x-1), 2e^x
                        val right = parsePower()
                        trackNode()
                        left = CalcExpr.Mul(left, right)
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseUnary(): CalcExpr = when (peek().type) {
            CalcTokType.MINUS -> {
                advance()
                val inner = parseUnary()
                trackNode()
                CalcExpr.Neg(inner)
            }
            CalcTokType.PLUS -> {
                advance()
                parseUnary()
            }
            else -> parsePower()
        }

        private fun parsePower(): CalcExpr {
            val base = parsePrimary()
            if (peek().type == CalcTokType.CARET) {
                advance()
                val exp = parseUnary()
                trackNode()
                return CalcExpr.Pow(base, exp)
            }
            return base
        }

        private fun parsePrimary(): CalcExpr {
            depth++
            if (depth > CalcLimits.MAX_RECURSION_DEPTH) {
                throw MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Expression Nested Too Deeply",
                    message = "Parentheses/functions exceed safe nesting depth of ${CalcLimits.MAX_RECURSION_DEPTH}."
                )
            }
            try {
                val tok = peek()
                return when (tok.type) {
                    CalcTokType.NUMBER -> {
                        advance()
                        trackNode()
                        CalcExpr.Const(Rational.parseDecimal(tok.text))
                    }
                    CalcTokType.IDENT -> {
                        advance()
                        val name = tok.text
                        if (name in CalcLimits.SUPPORTED_FUNCTIONS) {
                            // Support `sin^2(x)` / `sec^2(x)` notation cleanly!
                            var funcPower: CalcExpr? = null
                            if (peek().type == CalcTokType.CARET) {
                                advance()
                                funcPower = parsePrimary()
                            }
                            if (peek().type != CalcTokType.LPAREN) {
                                throw MathParseException(
                                    status = SolveStatus.INVALID_INPUT,
                                    title = "Missing Parentheses",
                                    message = "Function '$name' requires parentheses, e.g. $name(x).",
                                    position = peek().pos
                                )
                            }
                            advance() // '('
                            if (peek().type == CalcTokType.RPAREN) {
                                throw MathParseException(
                                    status = SolveStatus.INVALID_INPUT,
                                    title = "Empty Function Argument",
                                    message = "Function '$name()' cannot have empty parentheses."
                                )
                            }
                            val arg = parseAddSub()
                            if (peek().type != CalcTokType.RPAREN) {
                                throw MathParseException(
                                    status = SolveStatus.INVALID_INPUT,
                                    title = "Missing Closing Parenthesis",
                                    message = "Expected ')' after argument to '$name'."
                                )
                            }
                            advance() // ')'
                            trackNode()
                            val call = if (name == "exp") {
                                CalcExpr.Pow(CalcExpr.SymConst("e"), arg)
                            } else {
                                CalcExpr.Func(name, arg)
                            }
                            if (funcPower != null) {
                                trackNode()
                                CalcExpr.Pow(call, funcPower)
                            } else {
                                call
                            }
                        } else if (name == "e" || name == "pi") {
                            trackNode()
                            CalcExpr.SymConst(name)
                        } else {
                            trackNode()
                            CalcExpr.Var(name)
                        }
                    }
                    CalcTokType.LPAREN -> {
                        advance()
                        if (peek().type == CalcTokType.RPAREN) {
                            throw MathParseException(
                                status = SolveStatus.INVALID_INPUT,
                                title = "Empty Parentheses",
                                message = "Parentheses '()' cannot be empty."
                            )
                        }
                        val inner = parseAddSub()
                        if (peek().type != CalcTokType.RPAREN) {
                            throw MathParseException(
                                status = SolveStatus.INVALID_INPUT,
                                title = "Missing Closing Parenthesis",
                                message = "Unbalanced '(' in calculus expression."
                            )
                        }
                        advance()
                        inner
                    }
                    else -> throw MathParseException(
                        status = SolveStatus.INVALID_INPUT,
                        title = "Syntax Error",
                        message = "Expected number, variable, function, or '(' near '${tok.text}'.",
                        position = tok.pos
                    )
                }
            } finally {
                depth--
            }
        }

        private fun peek(): CalcToken = tokens[idx]
        private fun advance(): CalcToken = tokens[idx++]
    }
}

/**
 * Expression inspection, substitution, and exact univariate polynomial utilities.
 */
object CalcAstOps {

    fun collectVariables(expr: CalcExpr): Set<String> {
        val out = sortedSetOf<String>()
        fun visit(node: CalcExpr) {
            when (node) {
                is CalcExpr.Var -> out.add(node.name)
                is CalcExpr.Neg -> visit(node.operand)
                is CalcExpr.Add -> { visit(node.left); visit(node.right) }
                is CalcExpr.Sub -> { visit(node.left); visit(node.right) }
                is CalcExpr.Mul -> { visit(node.left); visit(node.right) }
                is CalcExpr.Div -> { visit(node.left); visit(node.right) }
                is CalcExpr.Pow -> { visit(node.base); visit(node.exp) }
                is CalcExpr.Func -> visit(node.arg)
                is CalcExpr.Const, is CalcExpr.SymConst -> Unit
            }
        }
        visit(expr)
        return out
    }

    fun containsVar(expr: CalcExpr, variable: String): Boolean = when (expr) {
        is CalcExpr.Var -> expr.name == variable
        is CalcExpr.Neg -> containsVar(expr.operand, variable)
        is CalcExpr.Add -> containsVar(expr.left, variable) || containsVar(expr.right, variable)
        is CalcExpr.Sub -> containsVar(expr.left, variable) || containsVar(expr.right, variable)
        is CalcExpr.Mul -> containsVar(expr.left, variable) || containsVar(expr.right, variable)
        is CalcExpr.Div -> containsVar(expr.left, variable) || containsVar(expr.right, variable)
        is CalcExpr.Pow -> containsVar(expr.base, variable) || containsVar(expr.exp, variable)
        is CalcExpr.Func -> containsVar(expr.arg, variable)
        is CalcExpr.Const, is CalcExpr.SymConst -> false
    }

    fun nodeCount(expr: CalcExpr): Int = when (expr) {
        is CalcExpr.Const, is CalcExpr.SymConst, is CalcExpr.Var -> 1
        is CalcExpr.Neg -> 1 + nodeCount(expr.operand)
        is CalcExpr.Func -> 1 + nodeCount(expr.arg)
        is CalcExpr.Add -> 1 + nodeCount(expr.left) + nodeCount(expr.right)
        is CalcExpr.Sub -> 1 + nodeCount(expr.left) + nodeCount(expr.right)
        is CalcExpr.Mul -> 1 + nodeCount(expr.left) + nodeCount(expr.right)
        is CalcExpr.Div -> 1 + nodeCount(expr.left) + nodeCount(expr.right)
        is CalcExpr.Pow -> 1 + nodeCount(expr.base) + nodeCount(expr.exp)
    }

    fun substitute(expr: CalcExpr, variable: String, replacement: CalcExpr): CalcExpr = when (expr) {
        is CalcExpr.Var -> if (expr.name == variable) replacement else expr
        is CalcExpr.Neg -> CalcExpr.Neg(substitute(expr.operand, variable, replacement))
        is CalcExpr.Add -> CalcExpr.Add(substitute(expr.left, variable, replacement), substitute(expr.right, variable, replacement))
        is CalcExpr.Sub -> CalcExpr.Sub(substitute(expr.left, variable, replacement), substitute(expr.right, variable, replacement))
        is CalcExpr.Mul -> CalcExpr.Mul(substitute(expr.left, variable, replacement), substitute(expr.right, variable, replacement))
        is CalcExpr.Div -> CalcExpr.Div(substitute(expr.left, variable, replacement), substitute(expr.right, variable, replacement))
        is CalcExpr.Pow -> CalcExpr.Pow(substitute(expr.base, variable, replacement), substitute(expr.exp, variable, replacement))
        is CalcExpr.Func -> CalcExpr.Func(expr.name, substitute(expr.arg, variable, replacement))
        is CalcExpr.Const, is CalcExpr.SymConst -> expr
    }

    /**
     * Extracts linear form `a * variable + b` with exact rational coefficients when applicable.
     */
    fun extractLinear(expr: CalcExpr, variable: String): Pair<Rational, Rational>? {
        val poly = CalcPolynomial.toPolynomialOrNull(expr, variable) ?: return null
        if (poly.degree > 1) return null
        val a = poly.coeff(1)
        val b = poly.coeff(0)
        return a to b
    }
}

/**
 * Exact univariate polynomial over [Rational] used for canonical simplification,
 * independent derivative/integral verification, exact `(x - a)` factor cancellation
 * in `0/0` limits, limits at infinity, and exact critical-point analysis.
 */
data class CalcPolynomial(val coeffs: Map<Int, Rational>) {

    val degree: Int get() = coeffs.keys.maxOrNull() ?: 0
    val isZero: Boolean get() = coeffs.isEmpty()
    fun coeff(power: Int): Rational = coeffs[power] ?: Rational.ZERO
    fun leadingCoeff(): Rational = if (isZero) Rational.ZERO else coeff(degree)

    fun evaluate(x: Rational): Rational {
        var acc = Rational.ZERO
        for ((p, c) in coeffs) {
            acc += if (p == 0) c else c * x.pow(p)
        }
        return acc
    }

    fun derivative(): CalcPolynomial {
        val out = mutableMapOf<Int, Rational>()
        for ((p, c) in coeffs) {
            if (p >= 1) {
                val next = c * Rational.of(p.toLong())
                if (!next.isZero) out[p - 1] = next
            }
        }
        return CalcPolynomial(out)
    }

    fun antiderivative(): CalcPolynomial {
        val out = mutableMapOf<Int, Rational>()
        for ((p, c) in coeffs) {
            val next = c / Rational.of((p + 1).toLong())
            if (!next.isZero) out[p + 1] = next
        }
        return CalcPolynomial(out)
    }

    operator fun plus(other: CalcPolynomial): CalcPolynomial {
        val out = coeffs.toMutableMap()
        for ((p, c) in other.coeffs) {
            val sum = (out[p] ?: Rational.ZERO) + c
            if (sum.isZero) out.remove(p) else out[p] = sum
        }
        return CalcPolynomial(out)
    }

    operator fun minus(other: CalcPolynomial): CalcPolynomial = this + (-other)

    operator fun unaryMinus(): CalcPolynomial =
        CalcPolynomial(coeffs.mapValues { -it.value })

    operator fun times(other: CalcPolynomial): CalcPolynomial {
        if (isZero || other.isZero) return ZERO
        if (degree + other.degree > CalcLimits.MAX_POLY_DEGREE) {
            throw MathLimitExceededException(
                "Polynomial degree exceeds safe offline limit (${CalcLimits.MAX_POLY_DEGREE})."
            )
        }
        val out = mutableMapOf<Int, Rational>()
        for ((p1, c1) in coeffs) {
            for ((p2, c2) in other.coeffs) {
                val p = p1 + p2
                val sum = (out[p] ?: Rational.ZERO) + (c1 * c2)
                if (sum.isZero) out.remove(p) else out[p] = sum
            }
        }
        return CalcPolynomial(out)
    }

    fun scale(scalar: Rational): CalcPolynomial {
        if (scalar.isZero) return ZERO
        return CalcPolynomial(coeffs.mapValues { it.value * scalar })
    }

    /**
     * Exact synthetic division by `(x - root)`. Returns `(quotient, remainder)`.
     */
    fun divideByLinear(root: Rational): Pair<CalcPolynomial, Rational> {
        if (isZero) return ZERO to Rational.ZERO
        if (degree == 0) return ZERO to coeff(0)
        val q = mutableMapOf<Int, Rational>()
        var carry = Rational.ZERO
        for (p in degree downTo 1) {
            val cur = coeff(p) + carry
            if (!cur.isZero) q[p - 1] = cur
            carry = cur * root
        }
        val remainder = coeff(0) + carry
        return CalcPolynomial(q) to remainder
    }

    fun toCalcExpr(variable: String): CalcExpr {
        if (isZero) return CalcExpr.Const(Rational.ZERO)
        val powers = coeffs.keys.sortedDescending()
        var acc: CalcExpr? = null
        for (p in powers) {
            val c = coeffs.getValue(p)
            val absC = c.abs()
            val term: CalcExpr = when (p) {
                0 -> CalcExpr.Const(absC)
                1 -> if (absC == Rational.ONE) {
                    CalcExpr.Var(variable)
                } else {
                    buildRationalTerm(absC, CalcExpr.Var(variable))
                }
                else -> {
                    val vPow = CalcExpr.Pow(CalcExpr.Var(variable), CalcExpr.Const(Rational.of(p.toLong())))
                    if (absC == Rational.ONE) vPow else buildRationalTerm(absC, vPow)
                }
            }
            acc = if (acc == null) {
                if (c.isNegative) CalcExpr.Neg(term) else term
            } else {
                if (c.isNegative) CalcExpr.Sub(acc, term) else CalcExpr.Add(acc, term)
            }
        }
        return acc ?: CalcExpr.Const(Rational.ZERO)
    }

    companion object {
        val ZERO = CalcPolynomial(emptyMap())

        fun constant(c: Rational): CalcPolynomial =
            if (c.isZero) ZERO else CalcPolynomial(mapOf(0 to c))

        private fun buildRationalTerm(coeff: Rational, baseExpr: CalcExpr): CalcExpr {
            if (coeff.isInteger) {
                return CalcExpr.Mul(CalcExpr.Const(coeff), baseExpr)
            }
            val numExpr = if (coeff.numerator == BigInteger.ONE) {
                baseExpr
            } else {
                CalcExpr.Mul(CalcExpr.Const(Rational.of(coeff.numerator)), baseExpr)
            }
            return CalcExpr.Div(numExpr, CalcExpr.Const(Rational.of(coeff.denominator)))
        }

        fun toPolynomialOrNull(expr: CalcExpr, variable: String): CalcPolynomial? {
            return try {
                when (expr) {
                    is CalcExpr.Const -> constant(expr.value)
                    is CalcExpr.SymConst -> null
                    is CalcExpr.Var -> if (expr.name == variable) CalcPolynomial(mapOf(1 to Rational.ONE)) else null
                    is CalcExpr.Neg -> toPolynomialOrNull(expr.operand, variable)?.unaryMinus()
                    is CalcExpr.Add -> {
                        val l = toPolynomialOrNull(expr.left, variable) ?: return null
                        val r = toPolynomialOrNull(expr.right, variable) ?: return null
                        l + r
                    }
                    is CalcExpr.Sub -> {
                        val l = toPolynomialOrNull(expr.left, variable) ?: return null
                        val r = toPolynomialOrNull(expr.right, variable) ?: return null
                        l - r
                    }
                    is CalcExpr.Mul -> {
                        val l = toPolynomialOrNull(expr.left, variable) ?: return null
                        val r = toPolynomialOrNull(expr.right, variable) ?: return null
                        l * r
                    }
                    is CalcExpr.Div -> {
                        val l = toPolynomialOrNull(expr.left, variable) ?: return null
                        val r = toPolynomialOrNull(expr.right, variable) ?: return null
                        if (r.degree != 0 || r.isZero) return null
                        l.scale(Rational.ONE / r.coeff(0))
                    }
                    is CalcExpr.Pow -> {
                        val base = toPolynomialOrNull(expr.base, variable) ?: return null
                        val expRat = CalcEvaluator.evalRational(expr.exp) ?: return null
                        if (!expRat.isInteger) return null
                        val e = expRat.numerator.intValueExact()
                        if (e < 0 || e > CalcLimits.MAX_POLY_DEGREE) return null
                        if (e == 0) return constant(Rational.ONE)
                        var acc = constant(Rational.ONE)
                        repeat(e) { acc *= base }
                        acc
                    }
                    is CalcExpr.Func -> null
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}

/**
 * Exact [Rational] and domain-checked [Double] evaluator for [CalcExpr].
 */
object CalcEvaluator {

    fun evalRational(expr: CalcExpr, env: Map<String, Rational> = emptyMap()): Rational? {
        return try {
            when (expr) {
                is CalcExpr.Const -> expr.value
                is CalcExpr.SymConst -> null
                is CalcExpr.Var -> env[expr.name]
                is CalcExpr.Neg -> evalRational(expr.operand, env)?.unaryMinus()
                is CalcExpr.Add -> {
                    val l = evalRational(expr.left, env) ?: return null
                    val r = evalRational(expr.right, env) ?: return null
                    l + r
                }
                is CalcExpr.Sub -> {
                    val l = evalRational(expr.left, env) ?: return null
                    val r = evalRational(expr.right, env) ?: return null
                    l - r
                }
                is CalcExpr.Mul -> {
                    val l = evalRational(expr.left, env) ?: return null
                    val r = evalRational(expr.right, env) ?: return null
                    l * r
                }
                is CalcExpr.Div -> {
                    val l = evalRational(expr.left, env) ?: return null
                    val r = evalRational(expr.right, env) ?: return null
                    if (r.isZero) null else l / r
                }
                is CalcExpr.Pow -> {
                    val b = evalRational(expr.base, env) ?: return null
                    val e = evalRational(expr.exp, env) ?: return null
                    if (!e.isInteger) return null
                    val ei = e.numerator.intValueExact()
                    if (abs(ei) > CalcLimits.MAX_EXP_ABS) return null
                    if (b.isZero && ei <= 0) return null
                    b.pow(ei)
                }
                is CalcExpr.Func -> {
                    val v = evalRational(expr.arg, env) ?: return null
                    when (expr.name) {
                        "abs" -> v.abs()
                        else -> null
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun evalDouble(expr: CalcExpr, env: Map<String, Double> = emptyMap()): Double? {
        val result: Double = when (expr) {
            is CalcExpr.Const -> expr.value.toDouble()
            is CalcExpr.SymConst -> when (expr.name) {
                "e" -> kotlin.math.E
                "pi" -> PI
                else -> return null
            }
            is CalcExpr.Var -> env[expr.name] ?: return null
            is CalcExpr.Neg -> -(evalDouble(expr.operand, env) ?: return null)
            is CalcExpr.Add -> (evalDouble(expr.left, env) ?: return null) + (evalDouble(expr.right, env) ?: return null)
            is CalcExpr.Sub -> (evalDouble(expr.left, env) ?: return null) - (evalDouble(expr.right, env) ?: return null)
            is CalcExpr.Mul -> (evalDouble(expr.left, env) ?: return null) * (evalDouble(expr.right, env) ?: return null)
            is CalcExpr.Div -> {
                val l = evalDouble(expr.left, env) ?: return null
                val r = evalDouble(expr.right, env) ?: return null
                if (abs(r) < 1e-15) return null
                l / r
            }
            is CalcExpr.Pow -> {
                val b = evalDouble(expr.base, env) ?: return null
                val e = evalDouble(expr.exp, env) ?: return null
                if (abs(b) < 1e-15 && e <= 0.0) return null
                if (b < 0.0) {
                    val rounded = Math.round(e).toDouble()
                    if (abs(e - rounded) < 1e-12) {
                        b.pow(rounded)
                    } else {
                        return null
                    }
                } else {
                    b.pow(e)
                }
            }
            is CalcExpr.Func -> {
                val v = evalDouble(expr.arg, env) ?: return null
                when (expr.name) {
                    "sin" -> sin(v)
                    "cos" -> cos(v)
                    "tan" -> {
                        val c = cos(v)
                        if (abs(c) < 1e-12) return null else tan(v)
                    }
                    "sec" -> {
                        val c = cos(v)
                        if (abs(c) < 1e-12) return null else 1.0 / c
                    }
                    "csc" -> {
                        val s = sin(v)
                        if (abs(s) < 1e-12) return null else 1.0 / s
                    }
                    "cot" -> {
                        val s = sin(v)
                        if (abs(s) < 1e-12) return null else cos(v) / s
                    }
                    "ln" -> if (v <= 0.0) return null else ln(v)
                    "log" -> if (v <= 0.0) return null else log10(v)
                    "exp" -> exp(v)
                    "sqrt" -> if (v < 0.0) return null else sqrt(v)
                    "cbrt" -> cbrt(v)
                    "abs" -> abs(v)
                    else -> return null
                }
            }
        }
        return if (result.isFinite()) result else null
    }
}

/**
 * Canonical algebraic simplifier for symbolic calculus results.
 * Bounded to a fixed number of passes to guarantee fast, predictable execution.
 */
object CalcSimplifier {

    fun simplify(expr: CalcExpr, primaryVar: String? = null): CalcExpr {
        // Fast exact canonical path for pure univariate polynomials
        if (primaryVar != null) {
            val poly = CalcPolynomial.toPolynomialOrNull(expr, primaryVar)
            if (poly != null) return poly.toCalcExpr(primaryVar)
        }
        var cur = expr
        repeat(8) {
            val next = simplifyOnce(cur)
            if (next == cur) return next
            cur = next
        }
        return cur
    }

    private fun simplifyOnce(expr: CalcExpr): CalcExpr = when (expr) {
        is CalcExpr.Const, is CalcExpr.SymConst, is CalcExpr.Var -> expr

        is CalcExpr.Neg -> {
            val inner = simplifyOnce(expr.operand)
            when (inner) {
                is CalcExpr.Const -> CalcExpr.Const(-inner.value)
                is CalcExpr.Neg -> inner.operand
                is CalcExpr.Mul -> when (val l = inner.left) {
                    is CalcExpr.Const -> simplifyOnce(CalcExpr.Mul(CalcExpr.Const(-l.value), inner.right))
                    else -> CalcExpr.Neg(inner)
                }
                is CalcExpr.Div -> when (val l = inner.left) {
                    is CalcExpr.Const -> simplifyOnce(CalcExpr.Div(CalcExpr.Const(-l.value), inner.right))
                    else -> CalcExpr.Neg(inner)
                }
                else -> CalcExpr.Neg(inner)
            }
        }

        is CalcExpr.Add -> {
            val l = simplifyOnce(expr.left)
            val r = simplifyOnce(expr.right)
            when {
                l is CalcExpr.Const && l.value.isZero -> r
                r is CalcExpr.Const && r.value.isZero -> l
                l is CalcExpr.Const && r is CalcExpr.Const -> CalcExpr.Const(l.value + r.value)
                r is CalcExpr.Const && r.value.isNegative -> CalcExpr.Sub(l, CalcExpr.Const(-r.value))
                r is CalcExpr.Neg -> CalcExpr.Sub(l, r.operand)
                l == r -> simplifyOnce(CalcExpr.Mul(CalcExpr.Const(Rational.of(2)), l))
                else -> combineLikeAddTerms(l, r) ?: CalcExpr.Add(l, r)
            }
        }

        is CalcExpr.Sub -> {
            val l = simplifyOnce(expr.left)
            val r = simplifyOnce(expr.right)
            when {
                r is CalcExpr.Const && r.value.isZero -> l
                l is CalcExpr.Const && l.value.isZero -> simplifyOnce(CalcExpr.Neg(r))
                l is CalcExpr.Const && r is CalcExpr.Const -> CalcExpr.Const(l.value - r.value)
                r is CalcExpr.Const && r.value.isNegative -> CalcExpr.Add(l, CalcExpr.Const(-r.value))
                r is CalcExpr.Neg -> CalcExpr.Add(l, r.operand)
                l == r -> CalcExpr.Const(Rational.ZERO)
                else -> CalcExpr.Sub(l, r)
            }
        }

        is CalcExpr.Mul -> {
            val l = simplifyOnce(expr.left)
            val r = simplifyOnce(expr.right)
            when {
                (l is CalcExpr.Const && l.value.isZero) || (r is CalcExpr.Const && r.value.isZero) ->
                    CalcExpr.Const(Rational.ZERO)
                l is CalcExpr.Const && l.value == Rational.ONE -> r
                r is CalcExpr.Const && r.value == Rational.ONE -> l
                l is CalcExpr.Const && l.value == -Rational.ONE -> simplifyOnce(CalcExpr.Neg(r))
                r is CalcExpr.Const && r.value == -Rational.ONE -> simplifyOnce(CalcExpr.Neg(l))
                l is CalcExpr.Const && r is CalcExpr.Const -> CalcExpr.Const(l.value * r.value)
                r is CalcExpr.Const && l !is CalcExpr.Const -> simplifyOnce(CalcExpr.Mul(r, l))
                l is CalcExpr.Neg && r is CalcExpr.Neg -> simplifyOnce(CalcExpr.Mul(l.operand, r.operand))
                l is CalcExpr.Neg -> simplifyOnce(CalcExpr.Neg(CalcExpr.Mul(l.operand, r)))
                r is CalcExpr.Neg -> simplifyOnce(CalcExpr.Neg(CalcExpr.Mul(l, r.operand)))
                // Pull rational constant: c1 * (c2 * u) -> (c1*c2) * u
                l is CalcExpr.Const && r is CalcExpr.Mul && r.left is CalcExpr.Const ->
                    simplifyOnce(CalcExpr.Mul(CalcExpr.Const(l.value * r.left.value), r.right))
                // Rational fraction coefficient: (p/q) * u -> (p * u) / q when q > 1
                l is CalcExpr.Const && !l.value.isInteger -> {
                    val num = CalcExpr.Const(Rational.of(l.value.numerator))
                    val den = CalcExpr.Const(Rational.of(l.value.denominator))
                    simplifyOnce(CalcExpr.Div(CalcExpr.Mul(num, r), den))
                }
                // c * (u / d) -> (c * u) / d
                l is CalcExpr.Const && r is CalcExpr.Div ->
                    simplifyOnce(CalcExpr.Div(CalcExpr.Mul(l, r.left), r.right))
                // (u / d1) * (v / d2) -> (u * v) / (d1 * d2)
                l is CalcExpr.Div && r is CalcExpr.Div ->
                    simplifyOnce(CalcExpr.Div(CalcExpr.Mul(l.left, r.left), CalcExpr.Mul(l.right, r.right)))
                // (u / d) * v -> (u * v) / d when v is simple
                l is CalcExpr.Div && r !is CalcExpr.Div ->
                    simplifyOnce(CalcExpr.Div(CalcExpr.Mul(l.left, r), l.right))
                // u * (v / d) -> (u * v) / d
                l !is CalcExpr.Div && r is CalcExpr.Div ->
                    simplifyOnce(CalcExpr.Div(CalcExpr.Mul(l, r.left), r.right))
                // x * x -> x^2
                l == r -> simplifyOnce(CalcExpr.Pow(l, CalcExpr.Const(Rational.of(2))))
                // x^a * x^b -> x^(a+b)
                l is CalcExpr.Pow && r is CalcExpr.Pow && l.base == r.base ->
                    simplifyOnce(CalcExpr.Pow(l.base, CalcExpr.Add(l.exp, r.exp)))
                l is CalcExpr.Pow && l.base == r ->
                    simplifyOnce(CalcExpr.Pow(l.base, CalcExpr.Add(l.exp, CalcExpr.Const(Rational.ONE))))
                r is CalcExpr.Pow && r.base == l ->
                    simplifyOnce(CalcExpr.Pow(r.base, CalcExpr.Add(r.exp, CalcExpr.Const(Rational.ONE))))
                else -> CalcExpr.Mul(l, r)
            }
        }

        is CalcExpr.Div -> {
            val l = simplifyOnce(expr.left)
            val r = simplifyOnce(expr.right)
            when {
                l is CalcExpr.Const && l.value.isZero -> CalcExpr.Const(Rational.ZERO)
                r is CalcExpr.Const && r.value == Rational.ONE -> l
                r is CalcExpr.Const && r.value == -Rational.ONE -> simplifyOnce(CalcExpr.Neg(l))
                l is CalcExpr.Const && r is CalcExpr.Const && !r.value.isZero ->
                    CalcExpr.Const(l.value / r.value)
                l == r -> CalcExpr.Const(Rational.ONE)
                l is CalcExpr.Neg && r is CalcExpr.Neg -> simplifyOnce(CalcExpr.Div(l.operand, r.operand))
                l is CalcExpr.Neg -> simplifyOnce(CalcExpr.Neg(CalcExpr.Div(l.operand, r)))
                r is CalcExpr.Neg -> simplifyOnce(CalcExpr.Neg(CalcExpr.Div(l, r.operand)))
                // (c1 * u) / c2 -> reduce c1/c2
                l is CalcExpr.Mul && l.left is CalcExpr.Const && r is CalcExpr.Const && !r.value.isZero -> {
                    val ratio = l.left.value / r.value
                    if (ratio.isInteger) {
                        simplifyOnce(CalcExpr.Mul(CalcExpr.Const(ratio), l.right))
                    } else {
                        val num = simplifyOnce(CalcExpr.Mul(CalcExpr.Const(Rational.of(ratio.numerator)), l.right))
                        CalcExpr.Div(num, CalcExpr.Const(Rational.of(ratio.denominator)))
                    }
                }
                // (u / c1) / c2 -> u / (c1 * c2)
                l is CalcExpr.Div && l.right is CalcExpr.Const && r is CalcExpr.Const ->
                    simplifyOnce(CalcExpr.Div(l.left, CalcExpr.Const(l.right.value * r.value)))
                // c * x^n / x^m cancellation for simple monomials
                l is CalcExpr.Pow && r is CalcExpr.Pow && l.base == r.base &&
                    l.exp is CalcExpr.Const && r.exp is CalcExpr.Const ->
                    simplifyOnce(CalcExpr.Pow(l.base, CalcExpr.Const(l.exp.value - r.exp.value)))
                l is CalcExpr.Pow && l.base == r && l.exp is CalcExpr.Const ->
                    simplifyOnce(CalcExpr.Pow(l.base, CalcExpr.Const(l.exp.value - Rational.ONE)))
                r is CalcExpr.Pow && r.base == l && r.exp is CalcExpr.Const ->
                    simplifyOnce(CalcExpr.Pow(l, CalcExpr.Const(Rational.ONE - r.exp.value)))
                else -> CalcExpr.Div(l, r)
            }
        }

        is CalcExpr.Pow -> {
            val b = simplifyOnce(expr.base)
            val e = simplifyOnce(expr.exp)
            when {
                e is CalcExpr.Const && e.value.isZero -> CalcExpr.Const(Rational.ONE)
                e is CalcExpr.Const && e.value == Rational.ONE -> b
                b is CalcExpr.Const && b.value == Rational.ONE -> CalcExpr.Const(Rational.ONE)
                b is CalcExpr.Const && b.value.isZero && e is CalcExpr.Const && e.value.isPositive ->
                    CalcExpr.Const(Rational.ZERO)
                b is CalcExpr.Const && e is CalcExpr.Const && e.value.isInteger &&
                    abs(e.value.numerator.toInt()) <= CalcLimits.MAX_EXP_ABS &&
                    !(b.value.isZero && !e.value.isPositive) ->
                    CalcExpr.Const(b.value.pow(e.value.numerator.intValueExact()))
                e is CalcExpr.Const && e.value.isNegative ->
                    simplifyOnce(CalcExpr.Div(CalcExpr.Const(Rational.ONE), CalcExpr.Pow(b, CalcExpr.Const(-e.value))))
                // |u|^2 = u^2 over the reals (also cleanly simplifies d/dx(ln|x|) = x/|x|^2 -> 1/x)
                b is CalcExpr.Func && b.name == "abs" && e is CalcExpr.Const && e.value == Rational.of(2) ->
                    simplifyOnce(CalcExpr.Pow(b.arg, CalcExpr.Const(Rational.of(2))))
                b is CalcExpr.Pow && b.exp is CalcExpr.Const && e is CalcExpr.Const ->
                    simplifyOnce(CalcExpr.Pow(b.base, CalcExpr.Const(b.exp.value * e.value)))
                else -> CalcExpr.Pow(b, e)
            }
        }

        is CalcExpr.Func -> {
            val a = simplifyOnce(expr.arg)
            when (expr.name) {
                "ln" -> when {
                    a is CalcExpr.Const && a.value == Rational.ONE -> CalcExpr.Const(Rational.ZERO)
                    a is CalcExpr.SymConst && a.name == "e" -> CalcExpr.Const(Rational.ONE)
                    a is CalcExpr.Pow && a.base is CalcExpr.SymConst && a.base.name == "e" -> a.exp
                    else -> CalcExpr.Func("ln", a)
                }
                "exp" -> CalcExpr.Pow(CalcExpr.SymConst("e"), a)
                else -> CalcExpr.Func(expr.name, a)
            }
        }
    }

    private fun combineLikeAddTerms(l: CalcExpr, r: CalcExpr): CalcExpr? {
        val (cl, bl) = splitScalar(l)
        val (cr, br) = splitScalar(r)
        if (bl == br) {
            return simplifyOnce(CalcExpr.Mul(CalcExpr.Const(cl + cr), bl))
        }
        return null
    }

    private fun splitScalar(expr: CalcExpr): Pair<Rational, CalcExpr> = when (expr) {
        is CalcExpr.Mul -> if (expr.left is CalcExpr.Const) expr.left.value to expr.right else Rational.ONE to expr
        is CalcExpr.Neg -> {
            val (c, b) = splitScalar(expr.operand)
            -c to b
        }
        else -> Rational.ONE to expr
    }
}

/**
 * Clean textbook notation formatter for [CalcExpr].
 */
object CalcFormatter {

    fun format(expr: CalcExpr, parentPrec: Int = 0): String = when (expr) {
        is CalcExpr.Const -> {
            val s = expr.value.toExactString()
            if (!expr.value.isInteger && parentPrec >= 3) "($s)" else s
        }
        is CalcExpr.SymConst -> if (expr.name == "pi") "π" else expr.name
        is CalcExpr.Var -> expr.name
        is CalcExpr.Neg -> {
            val inner = format(expr.operand, 3)
            val s = if (expr.operand is CalcExpr.Add || expr.operand is CalcExpr.Sub) "-($inner)" else "-$inner"
            if (parentPrec > 3) "($s)" else s
        }
        is CalcExpr.Add -> {
            val s = "${format(expr.left, 1)} + ${format(expr.right, 1)}"
            if (parentPrec > 1) "($s)" else s
        }
        is CalcExpr.Sub -> {
            val s = "${format(expr.left, 1)} - ${format(expr.right, 2)}"
            if (parentPrec > 1) "($s)" else s
        }
        is CalcExpr.Mul -> {
            val l = format(expr.left, 2)
            val r = format(expr.right, 2)
            val compact = expr.left is CalcExpr.Const && expr.left.value.isInteger &&
                (expr.right is CalcExpr.Var ||
                    expr.right is CalcExpr.SymConst ||
                    (expr.right is CalcExpr.Pow && (expr.right.base is CalcExpr.Var || expr.right.base is CalcExpr.SymConst)))
            val s = if (compact) "$l$r" else "$l*$r"
            if (parentPrec > 2) "($s)" else s
        }
        is CalcExpr.Div -> {
            val l = format(expr.left, 2)
            val rPrec = if (expr.right is CalcExpr.Mul || expr.right is CalcExpr.Div) 3 else 2
            val r = format(expr.right, rPrec)
            val s = "$l/$r"
            if (parentPrec > 2) "($s)" else s
        }
        is CalcExpr.Pow -> {
            // Render x^(1/2) cleanly as sqrt(x) when appropriate, else base^exp
            if (expr.exp is CalcExpr.Const && expr.exp.value == Rational.of(1, 2)) {
                "sqrt(${format(expr.base, 0)})"
            } else {
                val baseNeedsParen = expr.base is CalcExpr.Add || expr.base is CalcExpr.Sub ||
                    expr.base is CalcExpr.Mul || expr.base is CalcExpr.Div ||
                    expr.base is CalcExpr.Neg || expr.base is CalcExpr.Pow ||
                    (expr.base is CalcExpr.Const && (!expr.base.value.isInteger || expr.base.value.isNegative))
                val bStr = if (baseNeedsParen) "(${format(expr.base, 0)})" else format(expr.base, 4)
                val expNeedsParen = expr.exp !is CalcExpr.Var && expr.exp !is CalcExpr.SymConst &&
                    !(expr.exp is CalcExpr.Const && expr.exp.value.isInteger && !expr.exp.value.isNegative)
                val eStr = if (expNeedsParen) "(${format(expr.exp, 0)})" else format(expr.exp, 4)
                val s = "$bStr^$eStr"
                if (parentPrec > 4) "($s)" else s
            }
        }
        is CalcExpr.Func -> when {
            expr.name == "ln" && expr.arg is CalcExpr.Func && expr.arg.name == "abs" ->
                "ln|${format(expr.arg.arg, 0)}|"
            else -> "${expr.name}(${format(expr.arg, 0)})"
        }
    }
}
