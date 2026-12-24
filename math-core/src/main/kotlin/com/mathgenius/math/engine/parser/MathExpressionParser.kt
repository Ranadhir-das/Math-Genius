package com.mathgenius.math.engine.parser

import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.model.SolveStatus
import java.math.BigInteger

/**
 * Recursive-descent mathematical expression and equation parser.
 *
 * Precedence (lowest to highest):
 * 1. Equality (`=`) — top-level only
 * 2. Additive (`+`, `-`) — left-associative
 * 3. Multiplicative (`*`, `/`, unambiguous implicit multiplication) — left-associative
 * 4. Unary (`+`, `-`) — binds looser than exponentiation so `-3^2 = -(3^2)` and `-x^2 = -(x^2)`
 * 5. Exponentiation (`^`) — right-associative, right operand accepts unary sign (`2^-3`)
 * 6. Postfix (`%`)
 * 7. Primary (Number, MixedFraction, Variable, FunctionCall, Parenthesized expression)
 */
class MathExpressionParser(
    private val tokens: List<MathToken>
) {
    private var cursor: Int = 0
    private var depth: Int = 0

    fun parseTopLevel(): MathExpr {
        val left = parseAdditive()
        if (peek().type == TokenType.EQUALS) {
            advance()
            val right = parseAdditive()
            if (peek().type == TokenType.EQUALS) {
                throw MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Multiple Equals Signs",
                    message = "An equation can only contain a single '=' sign.",
                    position = peek().position
                )
            }
            expectEnd()
            return MathExpr.EquationNode(left, right)
        }
        expectEnd()
        return left
    }

    fun parseExpressionOnly(): MathExpr {
        val expr = parseAdditive()
        expectEnd()
        return expr
    }

    private fun expectEnd() {
        val token = peek()
        if (token.type != TokenType.EOF) {
            val reason = when (token.type) {
                TokenType.RPAREN -> "Unexpected closing parenthesis ')' with no matching '('."
                TokenType.EQUALS -> "Unexpected '=' sign inside expression."
                else -> "Unexpected token '${token.text}' at position ${token.position + 1}."
            }
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Syntax Error",
                message = reason,
                position = token.position
            )
        }
    }

    private fun parseAdditive(): MathExpr {
        var left = parseMultiplicative()
        while (peek().type == TokenType.PLUS || peek().type == TokenType.MINUS) {
            val opToken = advance()
            val op = if (opToken.type == TokenType.PLUS) BinaryOp.ADD else BinaryOp.SUBTRACT
            val right = parseMultiplicative()
            left = MathExpr.BinaryOpNode(op, left, right)
        }
        return left
    }

    private fun parseMultiplicative(): MathExpr {
        var left = parseUnary()
        while (true) {
            when (peek().type) {
                TokenType.STAR -> {
                    advance()
                    val right = parseUnary()
                    left = MathExpr.BinaryOpNode(BinaryOp.MULTIPLY, left, right)
                }
                TokenType.SLASH -> {
                    advance()
                    val right = parseUnary()
                    left = MathExpr.BinaryOpNode(BinaryOp.DIVIDE, left, right)
                }
                else -> {
                    if (canStartImplicitMultiplication(left, peek())) {
                        val right = parsePower()
                        left = MathExpr.BinaryOpNode(BinaryOp.MULTIPLY, left, right)
                    } else {
                        break
                    }
                }
            }
        }
        return left
    }

    /**
     * Allows unambiguous implicit multiplication:
     * - `3x`, `2(x+3)`, `(x+1)(x+2)`, `(2+3)4`, `x(x+1)`, `2sqrt(25)`, `2x^2`
     * Rejects ambiguous/invalid juxtaposed numbers (`2 3`) as a syntax error.
     */
    private fun canStartImplicitMultiplication(left: MathExpr, next: MathToken): Boolean {
        if (left is MathExpr.EquationNode) return false
        if (next.type == TokenType.LPAREN || next.type == TokenType.IDENTIFIER) return true
        // Allow `(2+3)4` or `sqrt(9)2` where previous token was ')', while still rejecting `2 3`
        val prevWasRparen = cursor > 0 && tokens[cursor - 1].type == TokenType.RPAREN
        return prevWasRparen && next.type == TokenType.NUMBER
    }

    private fun parseUnary(): MathExpr {
        return when (peek().type) {
            TokenType.MINUS -> {
                advance()
                val operand = parseUnary()
                MathExpr.UnaryOpNode(UnaryOp.NEGATE, operand)
            }
            TokenType.PLUS -> {
                advance()
                val operand = parseUnary()
                MathExpr.UnaryOpNode(UnaryOp.PLUS, operand)
            }
            else -> parsePower()
        }
    }

    private fun parsePower(): MathExpr {
        val base = parsePostfix()
        if (peek().type == TokenType.CARET) {
            advance()
            // Right-associative and allows unary sign in exponent (e.g., 2^-3, 2^3^2)
            val exponent = parseUnary()
            return MathExpr.BinaryOpNode(BinaryOp.POWER, base, exponent)
        }
        return base
    }

    private fun parsePostfix(): MathExpr {
        var expr = parsePrimary()
        while (peek().type == TokenType.PERCENT) {
            advance()
            expr = MathExpr.UnaryOpNode(UnaryOp.PERCENT, expr)
        }
        return expr
    }

    private fun parsePrimary(): MathExpr {
        enterDepth()
        try {
            val token = peek()
            return when (token.type) {
                TokenType.NUMBER -> {
                    advance()
                    val rational = try {
                        Rational.parseDecimal(token.text)
                    } catch (e: Exception) {
                        throw MathParseException(
                            status = SolveStatus.INVALID_INPUT,
                            title = "Invalid Number",
                            message = "Could not parse number '${token.text}'.",
                            position = token.position
                        )
                    }
                    MathExpr.NumberNode(
                        rawText = token.text,
                        value = rational,
                        isDecimalLiteral = token.text.contains('.')
                    )
                }

                TokenType.MIXED_FRACTION -> {
                    advance()
                    val parts = token.text.split(' ')
                    val whole = BigInteger(parts[0])
                    val fracParts = parts[1].split('/')
                    val num = BigInteger(fracParts[0])
                    val den = BigInteger(fracParts[1])
                    if (den == BigInteger.ZERO) {
                        throw MathParseException(
                            status = SolveStatus.INVALID_INPUT,
                            title = "Division by Zero",
                            message = "Fraction denominator cannot be zero in '${token.text}'.",
                            position = token.position
                        )
                    }
                    MathExpr.MixedFractionNode(whole, num, den)
                }

                TokenType.IDENTIFIER -> {
                    advance()
                    if (token.text in MathTokenizer.SUPPORTED_FUNCTIONS) {
                        if (peek().type != TokenType.LPAREN) {
                            throw MathParseException(
                                status = SolveStatus.INVALID_INPUT,
                                title = "Missing Parentheses",
                                message = "Function '${token.text}' requires parentheses, e.g. ${token.text}(25).",
                                position = peek().position,
                                suggestion = "Wrap the argument in parentheses: ${token.text}(...)"
                            )
                        }
                        advance() // consume '('
                        if (peek().type == TokenType.RPAREN) {
                            throw MathParseException(
                                status = SolveStatus.INVALID_INPUT,
                                title = "Empty Function Argument",
                                message = "Function '${token.text}()' requires an expression inside the parentheses.",
                                position = peek().position
                            )
                        }
                        val args = mutableListOf(parseAdditive())
                        while (peek().type == TokenType.COMMA) {
                            advance()
                            args.add(parseAdditive())
                        }
                        if (peek().type != TokenType.RPAREN) {
                            throw MathParseException(
                                status = SolveStatus.INVALID_INPUT,
                                title = "Missing Closing Parenthesis",
                                message = "Expected ')' after argument to '${token.text}'.",
                                position = peek().position
                            )
                        }
                        advance() // consume ')'
                        if (args.size != 1) {
                            throw MathParseException(
                                status = SolveStatus.INVALID_INPUT,
                                title = "Invalid Argument Count",
                                message = "Function '${token.text}' expects exactly 1 argument, but got ${args.size}.",
                                position = token.position
                            )
                        }
                        MathExpr.FunctionCallNode(token.text, args)
                    } else {
                        MathExpr.VariableNode(token.text)
                    }
                }

                TokenType.LPAREN -> {
                    val openPos = token.position
                    advance()
                    if (peek().type == TokenType.RPAREN) {
                        throw MathParseException(
                            status = SolveStatus.INVALID_INPUT,
                            title = "Empty Parentheses",
                            message = "Parentheses '()' cannot be empty.",
                            position = openPos
                        )
                    }
                    val inner = parseAdditive()
                    if (peek().type != TokenType.RPAREN) {
                        throw MathParseException(
                            status = SolveStatus.INVALID_INPUT,
                            title = "Missing Closing Parenthesis",
                            message = "Opening '(' at position ${openPos + 1} has no matching ')'.",
                            position = peek().position,
                            suggestion = "Add a closing ')' to balance the expression."
                        )
                    }
                    advance()
                    inner
                }

                TokenType.EOF -> throw MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Incomplete Expression",
                    message = "Expression ended unexpectedly. Expected a number, variable, or '('.",
                    position = token.position
                )

                else -> throw MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Unexpected Operator",
                    message = "Unexpected '${token.text}' at position ${token.position + 1}.",
                    position = token.position,
                    suggestion = "Check for consecutive or misplaced operators."
                )
            }
        } finally {
            depth--
        }
    }

    private fun enterDepth() {
        depth++
        if (depth > MAX_RECURSION_DEPTH) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Expression Nested Too Deeply",
                message = "Parentheses or operations exceed maximum nesting depth of $MAX_RECURSION_DEPTH.",
                position = peek().position
            )
        }
    }

    private fun peek(): MathToken = tokens[cursor]

    private fun advance(): MathToken = tokens[cursor++]

    companion object {
        const val MAX_RECURSION_DEPTH = 64

        fun parse(normalizedInput: String): MathExpr {
            val tokens = MathTokenizer.tokenize(normalizedInput)
            return MathExpressionParser(tokens).parseTopLevel()
        }

        fun parseExpressionOnly(normalizedInput: String): MathExpr {
            val tokens = MathTokenizer.tokenize(normalizedInput)
            return MathExpressionParser(tokens).parseExpressionOnly()
        }
    }
}
