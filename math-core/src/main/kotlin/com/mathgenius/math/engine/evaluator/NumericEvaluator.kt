package com.mathgenius.math.engine.evaluator

import com.mathgenius.math.engine.number.MathLimitExceededException
import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.engine.number.SimplifiedRadical
import com.mathgenius.math.engine.parser.BinaryOp
import com.mathgenius.math.engine.parser.MathAstUtils
import com.mathgenius.math.engine.parser.MathExpr
import com.mathgenius.math.engine.parser.MathParseException
import com.mathgenius.math.engine.parser.UnaryOp
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveStatus
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Exact numeric value returned by [NumericEvaluator]:
 * - [ExactRational]: exact `BigInteger` ratio
 * - [ExactRadical]: simplified surd/radical (or pure imaginary root)
 * - [LinearRadicalCombination]: exact sum of a rational and simplified radical terms (e.g. `2 + 3√2`)
 * - [ApproximateReal]: fallback high-precision real value for unsupported mixed radical combinations
 */
sealed interface NumericValue {
    data class ExactRational(val value: Rational) : NumericValue
    data class ExactRadical(val radical: SimplifiedRadical) : NumericValue
    data class ApproximateReal(val value: Double) : NumericValue

    fun asRationalOrNull(): Rational? = when (this) {
        is ExactRational -> value
        is ExactRadical -> if (radical.isPureRational) radical.coefficient else null
        is ApproximateReal -> null
    }

    fun toDoubleOrNull(): Double? = when (this) {
        is ExactRational -> value.toDouble()
        is ExactRadical -> radical.toDoubleOrNull()
        is ApproximateReal -> value
    }

    fun format(preferDecimal: Boolean): String = when (this) {
        is ExactRational -> value.formatPreferred(preferDecimal)
        is ExactRadical -> if (radical.isPureRational) {
            radical.coefficient.formatPreferred(preferDecimal)
        } else {
            radical.formatExact()
        }
        is ApproximateReal -> "≈ ${RadicalSimplifier.formatDecimalApprox(value, 6)}"
    }
}

data class NumericEvaluationResult(
    val value: NumericValue,
    val steps: List<MathStep>
)

/**
 * Evaluates numeric ASTs (Arithmetic, Fractions, Mixed Fractions, Decimals, Powers, Square/Cube Roots)
 * using exact rational and radical arithmetic while recording real operation-level steps.
 */
class NumericEvaluator {

    fun evaluate(
        expr: MathExpr,
        originalDisplay: String,
        preferDecimal: Boolean
    ): NumericEvaluationResult {
        val steps = mutableListOf<MathStep>()
        steps.add(
            MathStep(
                stepNumber = 1,
                title = "Original expression",
                explanation = "Start with the given expression.",
                expressionBefore = null,
                expressionAfter = originalDisplay,
                operation = "START"
            )
        )

        val value = evalNode(expr, steps, preferDecimal)
        val finalFormatted = value.format(preferDecimal)

        if (steps.size == 1 || steps.last().expressionAfter != finalFormatted) {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Final simplified value",
                    explanation = "Write the final exact result.",
                    expressionBefore = steps.last().expressionAfter,
                    expressionAfter = finalFormatted,
                    operation = "FINAL_RESULT"
                )
            )
        }

        val renumbered = steps.mapIndexed { idx, step -> step.copy(stepNumber = idx + 1) }
        return NumericEvaluationResult(value = value, steps = renumbered)
    }

    /**
     * Independent pure numeric evaluator (no step mutation) used internally and by the verifier.
     */
    fun evaluateDoubleOnly(expr: MathExpr): Double {
        return when (expr) {
            is MathExpr.NumberNode -> expr.value.toDouble()
            is MathExpr.MixedFractionNode -> expr.toImproperRational().toDouble()
            is MathExpr.VariableNode -> throw IllegalStateException("Variable '${expr.name}' cannot be numerically evaluated.")
            is MathExpr.UnaryOpNode -> when (expr.op) {
                UnaryOp.PLUS -> evaluateDoubleOnly(expr.operand)
                UnaryOp.NEGATE -> -evaluateDoubleOnly(expr.operand)
                UnaryOp.PERCENT -> evaluateDoubleOnly(expr.operand) / 100.0
            }
            is MathExpr.BinaryOpNode -> {
                val l = evaluateDoubleOnly(expr.left)
                val r = evaluateDoubleOnly(expr.right)
                when (expr.op) {
                    BinaryOp.ADD -> l + r
                    BinaryOp.SUBTRACT -> l - r
                    BinaryOp.MULTIPLY -> l * r
                    BinaryOp.DIVIDE -> {
                        if (r == 0.0) throw ArithmeticException("Division by zero is undefined.")
                        l / r
                    }
                    BinaryOp.POWER -> {
                        if (l == 0.0 && r <= 0.0) throw ArithmeticException("Invalid power with base 0.")
                        l.pow(r)
                    }
                }
            }
            is MathExpr.FunctionCallNode -> {
                val arg = evaluateDoubleOnly(expr.arguments.first())
                when (expr.name) {
                    "sqrt" -> {
                        if (arg < 0.0) throw ArithmeticException("Negative square root in real check.")
                        sqrt(arg)
                    }
                    "cbrt" -> cbrt(arg)
                    "abs" -> abs(arg)
                    else -> throw UnsupportedOperationException("Unsupported function '${expr.name}'.")
                }
            }
            is MathExpr.EquationNode -> throw IllegalStateException("Equations cannot be directly evaluated as scalars.")
        }
    }

    private fun evalNode(
        node: MathExpr,
        steps: MutableList<MathStep>,
        preferDecimal: Boolean
    ): NumericValue {
        return when (node) {
            is MathExpr.NumberNode -> NumericValue.ExactRational(node.value)

            is MathExpr.MixedFractionNode -> {
                val improper = node.toImproperRational()
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Convert mixed fraction",
                        explanation = "Convert ${node.formatDisplay()} to an improper fraction: (${node.whole} × ${node.denominator} + ${node.numerator}) / ${node.denominator}.",
                        expressionBefore = node.formatDisplay(),
                        expressionAfter = improper.toExactString(),
                        operation = "CONVERT_MIXED_FRACTION",
                        formula = "a b/c = (a×c + b) / c"
                    )
                )
                NumericValue.ExactRational(improper)
            }

            is MathExpr.VariableNode -> throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Unexpected Variable",
                message = "Variable '${node.name}' appeared in a numeric expression."
            )

            is MathExpr.UnaryOpNode -> {
                val operandVal = evalNode(node.operand, steps, preferDecimal)
                when (node.op) {
                    UnaryOp.PLUS -> operandVal
                    UnaryOp.NEGATE -> negateValue(operandVal)
                    UnaryOp.PERCENT -> {
                        val r = operandVal.asRationalOrNull()
                        if (r != null) {
                            val converted = r / Rational.HUNDRED
                            steps.add(
                                MathStep(
                                    stepNumber = steps.size + 1,
                                    title = "Convert percentage",
                                    explanation = "Divide ${r.formatPreferred(true)} by 100 to convert percentage to a number.",
                                    expressionBefore = "${r.formatPreferred(true)}%",
                                    expressionAfter = converted.formatPreferred(preferDecimal),
                                    operation = "PERCENT_TO_NUMBER",
                                    formula = "p% = p / 100"
                                )
                            )
                            NumericValue.ExactRational(converted)
                        } else {
                            val d = operandVal.toDoubleOrNull()
                                ?: throw MathParseException(
                                    status = SolveStatus.UNSUPPORTED_OPERATION,
                                    title = "Unsupported Percentage",
                                    message = "Cannot apply '%' to an imaginary value."
                                )
                            NumericValue.ApproximateReal(d / 100.0)
                        }
                    }
                }
            }

            is MathExpr.FunctionCallNode -> evalFunction(node, steps, preferDecimal)

            is MathExpr.BinaryOpNode -> evalBinary(node, steps, preferDecimal)

            is MathExpr.EquationNode -> throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Unexpected Equation",
                message = "Use the equation solver for equations containing '='."
            )
        }
    }

    private fun evalFunction(
        node: MathExpr.FunctionCallNode,
        steps: MutableList<MathStep>,
        preferDecimal: Boolean
    ): NumericValue {
        val argVal = evalNode(node.arguments.first(), steps, preferDecimal)
        return when (node.name) {
            "sqrt" -> {
                val r = argVal.asRationalOrNull()
                if (r != null) {
                    val simplified = RadicalSimplifier.simplifySquareRoot(r)
                    val before = "√(${r.formatPreferred(preferDecimal)})"
                    val after = simplified.formatExact()
                    val explanation = when {
                        simplified.isImaginary ->
                            "Take the square root of a negative number using i = √(-1): $before = $after."
                        simplified.isPureRational ->
                            "Evaluate the exact square root: $before = $after."
                        else ->
                            "Factor out the largest perfect square from ${r.toExactString()} to simplify the radical: $before = $after."
                    }
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = if (simplified.isPureRational) "Evaluate square root" else "Simplify square root",
                            explanation = explanation,
                            expressionBefore = before,
                            expressionAfter = after,
                            operation = "SQUARE_ROOT",
                            formula = if (!simplified.isPureRational && !simplified.isImaginary) "√(a² × b) = a√b" else null
                        )
                    )
                    if (simplified.isPureRational) {
                        NumericValue.ExactRational(simplified.coefficient)
                    } else {
                        NumericValue.ExactRadical(simplified)
                    }
                } else {
                    val d = argVal.toDoubleOrNull()
                        ?: throw MathParseException(
                            status = SolveStatus.UNSUPPORTED_OPERATION,
                            title = "Unsupported Nested Imaginary Root",
                            message = "Taking the square root of a complex number is not supported in Phase 2."
                        )
                    if (d < 0.0) {
                        throw MathParseException(
                            status = SolveStatus.UNSUPPORTED_OPERATION,
                            title = "Unsupported Radical",
                            message = "Square root of a negative irrational expression is not supported in Phase 2."
                        )
                    }
                    val approx = sqrt(d)
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Approximate square root",
                            explanation = "Compute the square root numerically.",
                            expressionBefore = "√(${argVal.format(true)})",
                            expressionAfter = "≈ ${RadicalSimplifier.formatDecimalApprox(approx, 6)}",
                            operation = "SQUARE_ROOT_APPROX"
                        )
                    )
                    NumericValue.ApproximateReal(approx)
                }
            }

            "cbrt" -> {
                val r = argVal.asRationalOrNull()
                if (r != null) {
                    val simplified = RadicalSimplifier.simplifyCubeRoot(r)
                    val before = "∛(${r.formatPreferred(preferDecimal)})"
                    val after = simplified.formatExact()
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = if (simplified.isPureRational) "Evaluate cube root" else "Simplify cube root",
                            explanation = if (simplified.isPureRational) {
                                "Evaluate the exact cube root: $before = $after."
                            } else {
                                "Factor out the largest perfect cube to simplify: $before = $after."
                            },
                            expressionBefore = before,
                            expressionAfter = after,
                            operation = "CUBE_ROOT",
                            formula = if (!simplified.isPureRational) "∛(a³ × b) = a∛b" else null
                        )
                    )
                    if (simplified.isPureRational) {
                        NumericValue.ExactRational(simplified.coefficient)
                    } else {
                        NumericValue.ExactRadical(simplified)
                    }
                } else {
                    val d = argVal.toDoubleOrNull()
                        ?: throw MathParseException(
                            status = SolveStatus.UNSUPPORTED_OPERATION,
                            title = "Unsupported Complex Cube Root",
                            message = "Cube root of a complex value is not supported in Phase 2."
                        )
                    val approx = cbrt(d)
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Approximate cube root",
                            explanation = "Compute the cube root numerically.",
                            expressionBefore = "∛(${argVal.format(true)})",
                            expressionAfter = "≈ ${RadicalSimplifier.formatDecimalApprox(approx, 6)}",
                            operation = "CUBE_ROOT_APPROX"
                        )
                    )
                    NumericValue.ApproximateReal(approx)
                }
            }

            "abs" -> {
                val r = argVal.asRationalOrNull()
                if (r != null) {
                    val absVal = r.abs()
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Evaluate absolute value",
                            explanation = "Take the non-negative magnitude of ${r.formatPreferred(preferDecimal)}.",
                            expressionBefore = "|${r.formatPreferred(preferDecimal)}|",
                            expressionAfter = absVal.formatPreferred(preferDecimal),
                            operation = "ABS"
                        )
                    )
                    NumericValue.ExactRational(absVal)
                } else {
                    val d = argVal.toDoubleOrNull()
                        ?: throw MathParseException(
                            status = SolveStatus.UNSUPPORTED_OPERATION,
                            title = "Unsupported Operation",
                            message = "Absolute value of complex expressions is not supported in Phase 2."
                        )
                    NumericValue.ApproximateReal(abs(d))
                }
            }

            else -> throw MathParseException(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Unsupported Function",
                message = "Function '${node.name}' is not supported in Phase 2."
            )
        }
    }

    private fun evalBinary(
        node: MathExpr.BinaryOpNode,
        steps: MutableList<MathStep>,
        preferDecimal: Boolean
    ): NumericValue {
        // Recognize exact integer fraction literal `a/b` directly without emitting redundant division step
        if (node.op == BinaryOp.DIVIDE &&
            node.left is MathExpr.NumberNode && !node.left.isDecimalLiteral &&
            node.right is MathExpr.NumberNode && !node.right.isDecimalLiteral
        ) {
            val num = node.left.value.numerator
            val den = node.right.value.numerator
            if (den == BigInteger.ZERO) {
                throw MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Division by Zero",
                    message = "Division by zero (${node.left.rawText}/0) is mathematically undefined."
                )
            }
            val reduced = Rational.of(num, den)
            val gcd = num.abs().gcd(den.abs())
            // Only emit a simplification step if it wasn't already reduced (or divides cleanly to an integer)
            if (gcd > BigInteger.ONE || den < BigInteger.ZERO) {
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = if (reduced.isInteger) "Divide" else "Simplify fraction",
                        explanation = if (reduced.isInteger) {
                            "Divide ${node.left.rawText} by ${node.right.rawText}."
                        } else {
                            "Divide numerator and denominator of ${node.left.rawText}/${node.right.rawText} by GCD($gcd)."
                        },
                        expressionBefore = "${node.left.rawText}/${node.right.rawText}",
                        expressionAfter = reduced.formatPreferred(preferDecimal),
                        operation = if (reduced.isInteger) "DIVIDE" else "SIMPLIFY_FRACTION"
                    )
                )
            }
            return NumericValue.ExactRational(reduced)
        }

        val leftVal = evalNode(node.left, steps, preferDecimal)
        val rightVal = evalNode(node.right, steps, preferDecimal)

        val lRat = leftVal.asRationalOrNull()
        val rRat = rightVal.asRationalOrNull()

        if (lRat != null && rRat != null) {
            return evalRationalBinary(node.op, lRat, rRat, steps, preferDecimal)
        }

        // Exact radical arithmetic when operands involve simplified radicals
        if (leftVal is NumericValue.ExactRadical || rightVal is NumericValue.ExactRadical) {
            evalRadicalBinary(node.op, leftVal, rightVal, steps, preferDecimal)?.let { return it }
        }

        // Fallback real approximation for mixed irrational expressions (e.g. √2 + √3)
        val lDouble = leftVal.toDoubleOrNull()
        val rDouble = rightVal.toDoubleOrNull()
        if (lDouble == null || rDouble == null) {
            throw MathParseException(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Unsupported Complex Arithmetic",
                message = "General complex number arithmetic expressions are outside Phase 2 scope (complex roots are supported in quadratic equations)."
            )
        }

        val combined = when (node.op) {
            BinaryOp.ADD -> lDouble + rDouble
            BinaryOp.SUBTRACT -> lDouble - rDouble
            BinaryOp.MULTIPLY -> lDouble * rDouble
            BinaryOp.DIVIDE -> {
                if (rDouble == 0.0) {
                    throw MathParseException(
                        status = SolveStatus.INVALID_INPUT,
                        title = "Division by Zero",
                        message = "Division by zero is undefined."
                    )
                }
                lDouble / rDouble
            }
            BinaryOp.POWER -> lDouble.pow(rDouble)
        }
        if (!combined.isFinite()) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Numeric Overflow",
                message = "The calculation resulted in a value too large or undefined."
            )
        }
        val before = "${leftVal.format(preferDecimal)} ${node.op.displaySymbol} ${rightVal.format(preferDecimal)}"
        val after = "≈ ${RadicalSimplifier.formatDecimalApprox(combined, 6)}"
        steps.add(
            MathStep(
                stepNumber = steps.size + 1,
                title = "Combine numerical values",
                explanation = "Evaluate $before numerically.",
                expressionBefore = before,
                expressionAfter = after,
                operation = "${node.op.name}_APPROX"
            )
        )
        return NumericValue.ApproximateReal(combined)
    }

    private fun evalRationalBinary(
        op: BinaryOp,
        left: Rational,
        right: Rational,
        steps: MutableList<MathStep>,
        preferDecimal: Boolean
    ): NumericValue {
        val leftStr = left.formatPreferred(preferDecimal)
        val rightStr = right.formatPreferred(preferDecimal)

        return when (op) {
            BinaryOp.ADD -> {
                val result = left + right
                val isFractionOp = (!left.isInteger || !right.isInteger) && !preferDecimal
                if (isFractionOp) {
                    val lcm = lcm(left.denominator, right.denominator)
                    val lScaled = left.numerator.multiply(lcm.divide(left.denominator))
                    val rScaled = right.numerator.multiply(lcm.divide(right.denominator))
                    if (left.denominator != right.denominator) {
                        steps.add(
                            MathStep(
                                stepNumber = steps.size + 1,
                                title = "Find common denominator",
                                explanation = "Rewrite $leftStr and $rightStr with least common denominator $lcm.",
                                expressionBefore = "$leftStr + $rightStr",
                                expressionAfter = "$lScaled/$lcm + $rScaled/$lcm",
                                operation = "COMMON_DENOMINATOR",
                                formula = "a/b + c/d = (ad + bc) / bd"
                            )
                        )
                    }
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Add fractions",
                            explanation = "Add the numerators ($lScaled + $rScaled = ${lScaled.add(rScaled)}) and simplify.",
                            expressionBefore = "$lScaled/$lcm + $rScaled/$lcm",
                            expressionAfter = result.formatPreferred(false),
                            operation = "ADD_FRACTIONS"
                        )
                    )
                } else {
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Add",
                            explanation = "Add $leftStr and $rightStr.",
                            expressionBefore = "$leftStr + $rightStr",
                            expressionAfter = result.formatPreferred(preferDecimal),
                            operation = "ADD"
                        )
                    )
                }
                NumericValue.ExactRational(result)
            }

            BinaryOp.SUBTRACT -> {
                val result = left - right
                val isFractionOp = (!left.isInteger || !right.isInteger) && !preferDecimal
                if (isFractionOp) {
                    val lcm = lcm(left.denominator, right.denominator)
                    val lScaled = left.numerator.multiply(lcm.divide(left.denominator))
                    val rScaled = right.numerator.multiply(lcm.divide(right.denominator))
                    if (left.denominator != right.denominator) {
                        steps.add(
                            MathStep(
                                stepNumber = steps.size + 1,
                                title = "Find common denominator",
                                explanation = "Rewrite $leftStr and $rightStr with least common denominator $lcm.",
                                expressionBefore = "$leftStr - $rightStr",
                                expressionAfter = "$lScaled/$lcm - $rScaled/$lcm",
                                operation = "COMMON_DENOMINATOR",
                                formula = "a/b - c/d = (ad - bc) / bd"
                            )
                        )
                    }
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Subtract fractions",
                            explanation = "Subtract the numerators ($lScaled - $rScaled = ${lScaled.subtract(rScaled)}) and simplify.",
                            expressionBefore = "$lScaled/$lcm - $rScaled/$lcm",
                            expressionAfter = result.formatPreferred(false),
                            operation = "SUBTRACT_FRACTIONS"
                        )
                    )
                } else {
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Subtract",
                            explanation = "Subtract $rightStr from $leftStr.",
                            expressionBefore = "$leftStr - $rightStr",
                            expressionAfter = result.formatPreferred(preferDecimal),
                            operation = "SUBTRACT"
                        )
                    )
                }
                NumericValue.ExactRational(result)
            }

            BinaryOp.MULTIPLY -> {
                val result = left * right
                val isFractionOp = (!left.isInteger || !right.isInteger) && !preferDecimal
                if (isFractionOp) {
                    val rawNum = left.numerator.multiply(right.numerator)
                    val rawDen = left.denominator.multiply(right.denominator)
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Multiply fractions",
                            explanation = "Multiply numerators ($rawNum) and denominators ($rawDen), then simplify to lowest terms.",
                            expressionBefore = "$leftStr × $rightStr",
                            expressionAfter = result.formatPreferred(false),
                            operation = "MULTIPLY_FRACTIONS",
                            formula = "(a/b) × (c/d) = (a×c) / (b×d)"
                        )
                    )
                } else {
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Multiply",
                            explanation = "Multiply $leftStr by $rightStr.",
                            expressionBefore = "$leftStr × $rightStr",
                            expressionAfter = result.formatPreferred(preferDecimal),
                            operation = "MULTIPLY"
                        )
                    )
                }
                NumericValue.ExactRational(result)
            }

            BinaryOp.DIVIDE -> {
                if (right.isZero) {
                    throw MathParseException(
                        status = SolveStatus.INVALID_INPUT,
                        title = "Division by Zero",
                        message = "Cannot divide $leftStr by zero."
                    )
                }
                val result = left / right
                val isFractionOp = (!left.isInteger || !right.isInteger) && !preferDecimal
                if (isFractionOp) {
                    val reciprocal = right.reciprocal()
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Multiply by reciprocal",
                            explanation = "Dividing by $rightStr is equivalent to multiplying by its reciprocal ${reciprocal.toExactString()}.",
                            expressionBefore = "($leftStr) ÷ ($rightStr)",
                            expressionAfter = "($leftStr) × (${reciprocal.toExactString()})",
                            operation = "DIVIDE_FRACTIONS_RECIPROCAL",
                            formula = "(a/b) ÷ (c/d) = (a/b) × (d/c)"
                        )
                    )
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Simplify product",
                            explanation = "Multiply and reduce the resulting fraction to lowest terms.",
                            expressionBefore = "($leftStr) × (${reciprocal.toExactString()})",
                            expressionAfter = result.formatPreferred(false),
                            operation = "SIMPLIFY_FRACTION"
                        )
                    )
                } else {
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Divide",
                            explanation = "Divide $leftStr by $rightStr.",
                            expressionBefore = "$leftStr ÷ $rightStr",
                            expressionAfter = result.formatPreferred(preferDecimal),
                            operation = "DIVIDE"
                        )
                    )
                }
                NumericValue.ExactRational(result)
            }

            BinaryOp.POWER -> evalRationalPower(left, right, steps, preferDecimal)
        }
    }

    private fun evalRationalPower(
        base: Rational,
        exponent: Rational,
        steps: MutableList<MathStep>,
        preferDecimal: Boolean
    ): NumericValue {
        val baseStr = base.formatPreferred(preferDecimal)
        val expStr = exponent.formatPreferred(preferDecimal)

        if (exponent.isInteger) {
            val expInt = try {
                exponent.numerator.intValueExact()
            } catch (e: ArithmeticException) {
                throw MathLimitExceededException("Exponent $expStr exceeds offline computation limits.")
            }
            if (expInt == 0 && base.isZero) {
                throw MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Indeterminate Form",
                    message = "0^0 is indeterminate."
                )
            }
            if (expInt < 0 && base.isZero) {
                throw MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Division by Zero",
                    message = "0 raised to a negative power ($expInt) involves division by zero."
                )
            }
            val result = base.pow(expInt)
            if (expInt < 0) {
                val posExp = -expInt
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Apply negative exponent rule",
                        explanation = "Rewrite negative power $baseStr^($expInt) as the reciprocal with a positive exponent.",
                        expressionBefore = "$baseStr^($expInt)",
                        expressionAfter = "1 / ($baseStr)^$posExp",
                        operation = "NEGATIVE_EXPONENT_RULE",
                        formula = "a^(-n) = 1 / a^n"
                    )
                )
            }
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Evaluate power",
                    explanation = if (expInt == 0) {
                        "Any non-zero number raised to the power 0 equals 1."
                    } else {
                        "Compute $baseStr raised to the power $expStr."
                    },
                    expressionBefore = "$baseStr^$expStr",
                    expressionAfter = result.formatPreferred(preferDecimal),
                    operation = "POWER",
                    formula = if (expInt == 0) "a^0 = 1 (a ≠ 0)" else null
                )
            )
            return NumericValue.ExactRational(result)
        }

        // Exact rational roots for exponent = 1/2 or 1/3 (or -1/2, -1/3)
        if (exponent.denominator == BigInteger.valueOf(2) && exponent.numerator.abs() == BigInteger.ONE) {
            val radical = RadicalSimplifier.simplifySquareRoot(if (exponent.isNegative) base.reciprocal() else base)
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Convert fractional exponent to square root",
                    explanation = "A power of 1/2 represents a square root.",
                    expressionBefore = "$baseStr^($expStr)",
                    expressionAfter = radical.formatExact(),
                    operation = "FRACTIONAL_EXPONENT_SQRT",
                    formula = "a^(1/2) = √a"
                )
            )
            return if (radical.isPureRational) {
                NumericValue.ExactRational(radical.coefficient)
            } else {
                NumericValue.ExactRadical(radical)
            }
        }

        if (exponent.denominator == BigInteger.valueOf(3) && exponent.numerator.abs() == BigInteger.ONE) {
            val radical = RadicalSimplifier.simplifyCubeRoot(if (exponent.isNegative) base.reciprocal() else base)
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Convert fractional exponent to cube root",
                    explanation = "A power of 1/3 represents a cube root.",
                    expressionBefore = "$baseStr^($expStr)",
                    expressionAfter = radical.formatExact(),
                    operation = "FRACTIONAL_EXPONENT_CBRT",
                    formula = "a^(1/3) = ∛a"
                )
            )
            return if (radical.isPureRational) {
                NumericValue.ExactRational(radical.coefficient)
            } else {
                NumericValue.ExactRadical(radical)
            }
        }

        // General real fractional/decimal exponent fallback
        val bDouble = base.toDouble()
        val eDouble = exponent.toDouble()
        if (bDouble < 0.0) {
            throw MathParseException(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Unsupported Fractional Power",
                message = "Raising a negative base to fractional exponent $expStr produces a complex value outside Phase 2 scope."
            )
        }
        val approx = bDouble.pow(eDouble)
        if (!approx.isFinite()) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Numeric Overflow",
                message = "Power result exceeds safe numerical range."
            )
        }
        steps.add(
            MathStep(
                stepNumber = steps.size + 1,
                title = "Evaluate fractional power",
                explanation = "Compute $baseStr^($expStr) numerically.",
                expressionBefore = "$baseStr^($expStr)",
                expressionAfter = "≈ ${RadicalSimplifier.formatDecimalApprox(approx, 6)}",
                operation = "POWER_APPROX"
            )
        )
        return NumericValue.ApproximateReal(approx)
    }

    private fun evalRadicalBinary(
        op: BinaryOp,
        left: NumericValue,
        right: NumericValue,
        steps: MutableList<MathStep>,
        preferDecimal: Boolean
    ): NumericValue? {
        val lRad = when (left) {
            is NumericValue.ExactRadical -> left.radical
            is NumericValue.ExactRational -> SimplifiedRadical(left.value, BigInteger.ONE, 2)
            else -> return null
        }
        val rRad = when (right) {
            is NumericValue.ExactRadical -> right.radical
            is NumericValue.ExactRational -> SimplifiedRadical(right.value, BigInteger.ONE, 2)
            else -> return null
        }

        if (lRad.isImaginary || rRad.isImaginary) return null

        return when (op) {
            BinaryOp.ADD, BinaryOp.SUBTRACT -> {
                if (lRad.rootIndex == rRad.rootIndex && lRad.radicand == rRad.radicand) {
                    val newCoeff = if (op == BinaryOp.ADD) {
                        lRad.coefficient + rRad.coefficient
                    } else {
                        lRad.coefficient - rRad.coefficient
                    }
                    val combined = lRad.copy(coefficient = newCoeff)
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Combine like radicals",
                            explanation = "Combine coefficients of like radical terms.",
                            expressionBefore = "${lRad.formatExact()} ${op.displaySymbol} ${rRad.formatExact()}",
                            expressionAfter = combined.formatExact(),
                            operation = "COMBINE_LIKE_RADICALS"
                        )
                    )
                    if (combined.isPureRational || combined.isZero) {
                        NumericValue.ExactRational(if (combined.isZero) Rational.ZERO else combined.coefficient)
                    } else {
                        NumericValue.ExactRadical(combined)
                    }
                } else {
                    null
                }
            }

            BinaryOp.MULTIPLY -> {
                if (lRad.radicand == BigInteger.ONE || rRad.radicand == BigInteger.ONE || lRad.rootIndex == rRad.rootIndex) {
                    val index = if (lRad.radicand != BigInteger.ONE) lRad.rootIndex else rRad.rootIndex
                    val combinedCoeff = lRad.coefficient * rRad.coefficient
                    val combinedRadicand = lRad.radicand.multiply(rRad.radicand)
                    val simplified = if (index == 2) {
                        val (out, inside) = RadicalSimplifier.extractRootFactors(combinedRadicand, 2)
                        SimplifiedRadical(combinedCoeff * Rational.of(out), inside, 2)
                    } else {
                        val (out, inside) = RadicalSimplifier.extractRootFactors(combinedRadicand, 3)
                        SimplifiedRadical(combinedCoeff * Rational.of(out), inside, 3)
                    }
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Multiply radicals",
                            explanation = "Multiply coefficients and radicands, then simplify.",
                            expressionBefore = "${lRad.formatExact()} × ${rRad.formatExact()}",
                            expressionAfter = simplified.formatExact(),
                            operation = "MULTIPLY_RADICALS",
                            formula = if (index == 2) "√a × √b = √(a×b)" else "∛a × ∛b = ∛(a×b)"
                        )
                    )
                    if (simplified.isPureRational) {
                        NumericValue.ExactRational(simplified.coefficient)
                    } else {
                        NumericValue.ExactRadical(simplified)
                    }
                } else {
                    null
                }
            }

            BinaryOp.DIVIDE -> {
                if (rRad.isZero) {
                    throw MathParseException(
                        status = SolveStatus.INVALID_INPUT,
                        title = "Division by Zero",
                        message = "Cannot divide by zero."
                    )
                }
                if (rRad.radicand == BigInteger.ONE) {
                    val simplified = lRad.copy(coefficient = lRad.coefficient / rRad.coefficient)
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Divide radical by rational",
                            explanation = "Divide the radical coefficient by ${rRad.coefficient.formatPreferred(preferDecimal)}.",
                            expressionBefore = "(${lRad.formatExact()}) ÷ ${rRad.formatExact()}",
                            expressionAfter = simplified.formatExact(),
                            operation = "DIVIDE_RADICAL"
                        )
                    )
                    NumericValue.ExactRadical(simplified)
                } else if (lRad.rootIndex == 2 && rRad.rootIndex == 2) {
                    // Rationalize denominator: (c1√a) / (c2√b) = (c1 / (c2*b)) * √(a*b)
                    val productRadicand = lRad.radicand.multiply(rRad.radicand)
                    val (out, inside) = RadicalSimplifier.extractRootFactors(productRadicand, 2)
                    val newCoeff = (lRad.coefficient / (rRad.coefficient * Rational.of(rRad.radicand))) * Rational.of(out)
                    val simplified = SimplifiedRadical(newCoeff, inside, 2)
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Divide and rationalize radicals",
                            explanation = "Multiply numerator and denominator by √${rRad.radicand} to rationalize the denominator.",
                            expressionBefore = "(${lRad.formatExact()}) ÷ (${rRad.formatExact()})",
                            expressionAfter = simplified.formatExact(),
                            operation = "RATIONALIZE_RADICAL"
                        )
                    )
                    if (simplified.isPureRational) {
                        NumericValue.ExactRational(simplified.coefficient)
                    } else {
                        NumericValue.ExactRadical(simplified)
                    }
                } else {
                    null
                }
            }

            BinaryOp.POWER -> {
                val expRat = right.asRationalOrNull() ?: return null
                if (!expRat.isInteger) return null
                val expInt = expRat.numerator.intValueExact()
                if (lRad.rootIndex == 2 && expInt % 2 == 0) {
                    val halfExp = expInt / 2
                    val result = lRad.coefficient.pow(expInt) * Rational.of(lRad.radicand).pow(halfExp)
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Raise radical to even power",
                            explanation = "Apply (√a)^2 = a to simplify (${lRad.formatExact()})^$expInt.",
                            expressionBefore = "(${lRad.formatExact()})^$expInt",
                            expressionAfter = result.formatPreferred(preferDecimal),
                            operation = "POWER_RADICAL"
                        )
                    )
                    NumericValue.ExactRational(result)
                } else {
                    null
                }
            }
        }
    }

    private fun negateValue(value: NumericValue): NumericValue = when (value) {
        is NumericValue.ExactRational -> NumericValue.ExactRational(-value.value)
        is NumericValue.ExactRadical -> NumericValue.ExactRadical(
            value.radical.copy(coefficient = -value.radical.coefficient)
        )
        is NumericValue.ApproximateReal -> NumericValue.ApproximateReal(-value.value)
    }

    private fun lcm(a: BigInteger, b: BigInteger): BigInteger {
        if (a == BigInteger.ZERO || b == BigInteger.ZERO) return BigInteger.ZERO
        return a.divide(a.gcd(b)).multiply(b).abs()
    }
}
