package com.mathgenius.math.engine.verification

import com.mathgenius.math.contract.AnswerVerifier
import com.mathgenius.math.engine.evaluator.NumericValue
import com.mathgenius.math.engine.number.ComplexDouble
import com.mathgenius.math.engine.number.ExactQuadraticRoot
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.engine.parser.BinaryOp
import com.mathgenius.math.engine.parser.MathAstUtils
import com.mathgenius.math.engine.parser.MathExpr
import com.mathgenius.math.engine.parser.MathExpressionParser
import com.mathgenius.math.engine.parser.MathTokenizer
import com.mathgenius.math.engine.parser.OfflineQuestionParser
import com.mathgenius.math.engine.parser.ParsedCommand
import com.mathgenius.math.engine.parser.PercentageKind
import com.mathgenius.math.engine.parser.UnaryOp
import com.mathgenius.math.engine.solver.EquationSolveResult
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.ParsedQuestion
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.VerificationResult
import com.mathgenius.math.model.VerificationStatus
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Independent AST evaluator used solely for verification.
 * Completely decoupled from the step-recording solver pipelines so verification
 * catches bugs rather than trusting solver output blindly.
 */
internal object IndependentAstEvaluator {

    fun evalRational(expr: MathExpr, env: Map<String, Rational> = emptyMap()): Rational? {
        return try {
            when (expr) {
                is MathExpr.NumberNode -> expr.value
                is MathExpr.MixedFractionNode -> expr.toImproperRational()
                is MathExpr.VariableNode -> env[expr.name]
                is MathExpr.UnaryOpNode -> {
                    val v = evalRational(expr.operand, env) ?: return null
                    when (expr.op) {
                        UnaryOp.PLUS -> v
                        UnaryOp.NEGATE -> -v
                        UnaryOp.PERCENT -> v / Rational.HUNDRED
                    }
                }
                is MathExpr.BinaryOpNode -> {
                    val l = evalRational(expr.left, env) ?: return null
                    val r = evalRational(expr.right, env) ?: return null
                    when (expr.op) {
                        BinaryOp.ADD -> l + r
                        BinaryOp.SUBTRACT -> l - r
                        BinaryOp.MULTIPLY -> l * r
                        BinaryOp.DIVIDE -> if (r.isZero) null else l / r
                        BinaryOp.POWER -> {
                            if (!r.isInteger) return null
                            l.pow(r.numerator.intValueExact())
                        }
                    }
                }
                is MathExpr.FunctionCallNode -> {
                    val v = evalRational(expr.arguments.first(), env) ?: return null
                    when (expr.name) {
                        "abs" -> v.abs()
                        "sqrt" -> {
                            if (v.isNegative) return null
                            val numSq = exactIntegerSqrt(v.numerator) ?: return null
                            val denSq = exactIntegerSqrt(v.denominator) ?: return null
                            Rational.of(numSq, denSq)
                        }
                        "cbrt" -> {
                            val neg = v.isNegative
                            val absV = v.abs()
                            val numCb = exactIntegerCbrt(absV.numerator) ?: return null
                            val denCb = exactIntegerCbrt(absV.denominator) ?: return null
                            val res = Rational.of(numCb, denCb)
                            if (neg) -res else res
                        }
                        else -> null
                    }
                }
                is MathExpr.EquationNode -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun evalComplex(expr: MathExpr, env: Map<String, ComplexDouble> = emptyMap()): ComplexDouble? {
        return try {
            when (expr) {
                is MathExpr.NumberNode -> ComplexDouble.ofReal(expr.value.toDouble())
                is MathExpr.MixedFractionNode -> ComplexDouble.ofReal(expr.toImproperRational().toDouble())
                is MathExpr.VariableNode -> env[expr.name]
                is MathExpr.UnaryOpNode -> {
                    val v = evalComplex(expr.operand, env) ?: return null
                    when (expr.op) {
                        UnaryOp.PLUS -> v
                        UnaryOp.NEGATE -> -v
                        UnaryOp.PERCENT -> v / ComplexDouble.ofReal(100.0)
                    }
                }
                is MathExpr.BinaryOpNode -> {
                    val l = evalComplex(expr.left, env) ?: return null
                    val r = evalComplex(expr.right, env) ?: return null
                    when (expr.op) {
                        BinaryOp.ADD -> l + r
                        BinaryOp.SUBTRACT -> l - r
                        BinaryOp.MULTIPLY -> l * r
                        BinaryOp.DIVIDE -> if (r.magnitude() == 0.0) null else l / r
                        BinaryOp.POWER -> {
                            if (abs(r.imaginary) > 1e-12) return null
                            val rounded = Math.round(r.real).toInt()
                            if (abs(r.real - rounded) < 1e-12 && abs(rounded) <= 100) {
                                complexIntPow(l, rounded)
                            } else if (abs(l.imaginary) < 1e-12 && l.real >= 0.0) {
                                ComplexDouble.ofReal(l.real.pow(r.real))
                            } else {
                                null
                            }
                        }
                    }
                }
                is MathExpr.FunctionCallNode -> {
                    val v = evalComplex(expr.arguments.first(), env) ?: return null
                    if (abs(v.imaginary) > 1e-12) return null
                    when (expr.name) {
                        "sqrt" -> if (v.real >= 0.0) ComplexDouble.ofReal(sqrt(v.real)) else ComplexDouble(0.0, sqrt(-v.real))
                        "cbrt" -> ComplexDouble.ofReal(cbrt(v.real))
                        "abs" -> ComplexDouble.ofReal(abs(v.real))
                        else -> null
                    }
                }
                is MathExpr.EquationNode -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun complexIntPow(base: ComplexDouble, exp: Int): ComplexDouble {
        if (exp == 0) return ComplexDouble(1.0, 0.0)
        val neg = exp < 0
        var n = abs(exp)
        var acc = ComplexDouble(1.0, 0.0)
        var cur = base
        while (n > 0) {
            if (n and 1 == 1) acc *= cur
            n = n shr 1
            if (n > 0) cur *= cur
        }
        return if (neg) ComplexDouble(1.0, 0.0) / acc else acc
    }

    private fun exactIntegerSqrt(n: BigInteger): BigInteger? {
        if (n < BigInteger.ZERO) return null
        if (n == BigInteger.ZERO || n == BigInteger.ONE) return n
        var x = BigInteger.ONE.shiftLeft((n.bitLength() + 1) / 2)
        while (true) {
            val next = x.add(n.divide(x)).shiftRight(1)
            if (next >= x) {
                return if (x.multiply(x) == n) x else null
            }
            x = next
        }
    }

    private fun exactIntegerCbrt(n: BigInteger): BigInteger? {
        if (n < BigInteger.ZERO) return null
        if (n == BigInteger.ZERO || n == BigInteger.ONE) return n
        var x = BigInteger.ONE.shiftLeft((n.bitLength() + 2) / 3)
        val two = BigInteger.valueOf(2)
        val three = BigInteger.valueOf(3)
        while (true) {
            val next = two.multiply(x).add(n.divide(x.multiply(x))).divide(three)
            if (next >= x) {
                var c = x
                while (c.multiply(c).multiply(c) > n) c = c.subtract(BigInteger.ONE)
                return if (c.multiply(c).multiply(c) == n) c else null
            }
            x = next
        }
    }
}

/**
 * Independent implementation of [AnswerVerifier].
 *
 * Performs genuine mathematical cross-checks:
 * - Arithmetic & fraction recomputation
 * - Reverse/forward percentage cross-checks
 * - Back-substitution into original unsimplified linear and quadratic equations
 * - Complex & irrational root residual verification
 * - Multi-point algebraic equivalence testing for simplification, expansion, and factorization
 */
class OfflineAnswerVerifier(
    private val parser: OfflineQuestionParser = OfflineQuestionParser()
) : AnswerVerifier {

    override suspend fun verify(
        parsedQuestion: ParsedQuestion,
        proposedAnswer: String
    ): VerificationResult {
        return try {
            val detailed = parser.parseDetailed(
                MathProblemRequest(
                    rawInput = parsedQuestion.originalInput,
                    normalizedExpression = parsedQuestion.normalizedExpression
                )
            )
            when (val cmd = detailed.command) {
                is ParsedCommand.NumericExpression -> verifyNumericByProposedString(cmd.expr, proposedAnswer)
                is ParsedCommand.Equation -> verifyEquationByProposedString(cmd.equation, proposedAnswer)
                is ParsedCommand.Algebra -> verifyAlgebraExpression(cmd.expr, proposedAnswer, cmd.substitutions)
                is ParsedCommand.Percentage -> {
                    val proposedRat = parseSimpleRationalOrNull(proposedAnswer)
                    if (proposedRat != null) {
                        verifyPercentage(cmd, proposedRat)
                    } else {
                        VerificationResult(
                            status = VerificationStatus.UNABLE_TO_VERIFY,
                            method = "Percentage Re-check",
                            details = "Could not parse proposed answer '$proposedAnswer' into a rational value."
                        )
                    }
                }
                is ParsedCommand.FractionOperation -> verifyNumericByProposedString(cmd.expr, proposedAnswer)
            }
        } catch (e: Exception) {
            VerificationResult(
                status = VerificationStatus.UNABLE_TO_VERIFY,
                method = "Independent Verification",
                details = "Unable to independently verify proposed answer: ${e.message}"
            )
        }
    }

    fun verifyNumeric(expr: MathExpr, value: NumericValue): VerificationResult {
        return when (value) {
            is NumericValue.ExactRational -> {
                val independentRat = IndependentAstEvaluator.evalRational(expr)
                if (independentRat != null) {
                    if (independentRat == value.value) {
                        VerificationResult(
                            status = VerificationStatus.VERIFIED,
                            method = "Independent Exact Rational Recomputation",
                            checkExpression = "${MathAstUtils.formatExpr(expr)} = ${value.value.toExactString()} ✓",
                            confidenceScore = 1.0,
                            details = "Independently re-evaluated exact rational value matches the solver output."
                        )
                    } else {
                        VerificationResult(
                            status = VerificationStatus.NOT_VERIFIED,
                            method = "Independent Exact Rational Recomputation",
                            checkExpression = "Expected ${independentRat.toExactString()}, got ${value.value.toExactString()}",
                            confidenceScore = 0.0,
                            details = "Independent recomputation disagreed with solver output."
                        )
                    }
                } else {
                    // Expression contained intermediate irrational terms that simplified to a rational (e.g., √2 × √8 = 4)
                    val independentComplex = IndependentAstEvaluator.evalComplex(expr)
                    if (independentComplex != null && abs(independentComplex.imaginary) < TOLERANCE) {
                        val delta = abs(independentComplex.real - value.value.toDouble())
                        if (delta <= TOLERANCE * maxOf(1.0, abs(independentComplex.real))) {
                            VerificationResult(
                                status = VerificationStatus.APPROXIMATELY_VERIFIED,
                                method = "Independent Floating-Point Cross-Check",
                                checkExpression = "${MathAstUtils.formatExpr(expr)} ≈ ${value.value.toExactString()} (error < 10⁻⁹)",
                                confidenceScore = 0.99,
                                details = "Independent numerical evaluation matches within 10⁻⁹ tolerance."
                            )
                        } else {
                            VerificationResult(
                                status = VerificationStatus.NOT_VERIFIED,
                                method = "Independent Floating-Point Cross-Check",
                                details = "Numerical cross-check residual ($delta) exceeded tolerance."
                            )
                        }
                    } else {
                        VerificationResult(
                            status = VerificationStatus.UNABLE_TO_VERIFY,
                            method = "Independent Recomputation",
                            details = "Expression could not be re-evaluated independently."
                        )
                    }
                }
            }

            is NumericValue.ExactRadical -> {
                val independentComplex = IndependentAstEvaluator.evalComplex(expr)
                if (independentComplex == null) {
                    return VerificationResult(
                        status = VerificationStatus.UNABLE_TO_VERIFY,
                        method = "Radical Cross-Check",
                        details = "Independent evaluator could not evaluate the original radical expression."
                    )
                }
                val rad = value.radical
                val expectedComplex = if (rad.isImaginary) {
                    val mag = rad.coefficient.toDouble() * sqrt(rad.radicand.toDouble())
                    ComplexDouble(0.0, mag)
                } else {
                    ComplexDouble.ofReal(rad.toDoubleOrNull() ?: return VerificationResult(
                        status = VerificationStatus.UNABLE_TO_VERIFY,
                        method = "Radical Cross-Check",
                        details = "Unable to compute numerical value for radical verification."
                    ))
                }
                val diff = (independentComplex - expectedComplex).magnitude()
                val scale = maxOf(1.0, independentComplex.magnitude())
                if (diff <= TOLERANCE * scale) {
                    VerificationResult(
                        status = VerificationStatus.APPROXIMATELY_VERIFIED,
                        method = "Independent Radical & Numerical Cross-Check",
                        checkExpression = "${MathAstUtils.formatExpr(expr)} = ${rad.formatExact()} (residual < 10⁻⁹)",
                        confidenceScore = 0.99,
                        details = "Exact simplified radical agrees with independent high-precision evaluation."
                    )
                } else {
                    VerificationResult(
                        status = VerificationStatus.NOT_VERIFIED,
                        method = "Independent Radical Cross-Check",
                        details = "Radical value differed from independent evaluation by $diff."
                    )
                }
            }

            is NumericValue.ApproximateReal -> {
                val independentComplex = IndependentAstEvaluator.evalComplex(expr)
                if (independentComplex != null && abs(independentComplex.imaginary) < TOLERANCE) {
                    val diff = abs(independentComplex.real - value.value)
                    if (diff <= TOLERANCE * maxOf(1.0, abs(independentComplex.real))) {
                        VerificationResult(
                            status = VerificationStatus.APPROXIMATELY_VERIFIED,
                            method = "Independent Numerical Evaluation",
                            checkExpression = "Numerical check residual = ${"%.2e".format(diff)}",
                            confidenceScore = 0.98,
                            details = "Approximate decimal result matches independent evaluation within 10⁻⁹."
                        )
                    } else {
                        VerificationResult(
                            status = VerificationStatus.NOT_VERIFIED,
                            method = "Independent Numerical Evaluation",
                            details = "Approximate result disagreed with independent evaluation."
                        )
                    }
                } else {
                    VerificationResult(
                        status = VerificationStatus.UNABLE_TO_VERIFY,
                        method = "Independent Numerical Evaluation",
                        details = "Unable to independently confirm approximate value."
                    )
                }
            }
        }
    }

    fun verifyPercentage(command: ParsedCommand.Percentage, result: Rational): VerificationResult {
        val p = command.percent
        val rate = p / Rational.HUNDRED
        val valid: Boolean
        val checkExpr: String

        when (command.kind) {
            PercentageKind.PERCENT_OF -> {
                val v = requireNotNull(command.value)
                val expected = (p * v) / Rational.HUNDRED
                valid = result == expected
                checkExpr = "(${p.formatPreferred(true)} × ${v.formatPreferred(true)}) / 100 = ${result.formatPreferred(true)} ✓"
            }
            PercentageKind.PERCENT_INCREASE -> {
                val v = requireNotNull(command.value)
                val expected = v * (Rational.ONE + rate)
                valid = result == expected
                checkExpr = "${v.formatPreferred(true)} × (1 + ${p.formatPreferred(true)}/100) = ${result.formatPreferred(true)} ✓"
            }
            PercentageKind.PERCENT_DECREASE -> {
                val v = requireNotNull(command.value)
                val expected = v * (Rational.ONE - rate)
                valid = result == expected
                checkExpr = "${v.formatPreferred(true)} × (1 - ${p.formatPreferred(true)}/100) = ${result.formatPreferred(true)} ✓"
            }
            PercentageKind.FIND_ORIGINAL_AFTER_INCREASE -> {
                val finalVal = requireNotNull(command.value)
                val forward = result * (Rational.ONE + rate)
                valid = forward == finalVal
                checkExpr = "${result.formatPreferred(true)} × (1 + ${p.formatPreferred(true)}/100) = ${forward.formatPreferred(true)} ✓"
            }
            PercentageKind.FIND_ORIGINAL_AFTER_DECREASE -> {
                val finalVal = requireNotNull(command.value)
                val forward = result * (Rational.ONE - rate)
                valid = forward == finalVal
                checkExpr = "${result.formatPreferred(true)} × (1 - ${p.formatPreferred(true)}/100) = ${forward.formatPreferred(true)} ✓"
            }
            PercentageKind.CONVERT_TO_FRACTION,
            PercentageKind.CONVERT_TO_DECIMAL,
            PercentageKind.PERCENTAGE_VALUE -> {
                val recoveredPercent = result * Rational.HUNDRED
                valid = recoveredPercent == p
                checkExpr = "${result.toExactString()} × 100 = ${recoveredPercent.formatPreferred(true)}% ✓"
            }
        }

        return if (valid) {
            VerificationResult(
                status = VerificationStatus.VERIFIED,
                method = "Exact Percentage Cross-Check",
                checkExpression = checkExpr,
                confidenceScore = 1.0,
                details = "Independently recomputed percentage identity holds exactly."
            )
        } else {
            VerificationResult(
                status = VerificationStatus.NOT_VERIFIED,
                method = "Exact Percentage Cross-Check",
                details = "Percentage cross-check failed for result ${result.toExactString()}."
            )
        }
    }

    fun verifyEquationResult(
        equation: MathExpr.EquationNode,
        solveResult: EquationSolveResult
    ): VerificationResult {
        val v = solveResult.variableName

        // Case A: Infinite solutions (identity) — verify at 3 distinct sample points
        if (solveResult.status == SolveStatus.INFINITE_SOLUTIONS) {
            val testPoints = if (v != null) listOf(-2L, 0L, 3L) else listOf(0L)
            val allHold = testPoints.all { pt ->
                val env = if (v != null) mapOf(v to Rational.of(pt)) else emptyMap()
                val lhs = IndependentAstEvaluator.evalRational(equation.left, env)
                val rhs = IndependentAstEvaluator.evalRational(equation.right, env)
                lhs != null && rhs != null && lhs == rhs
            }
            return if (allHold) {
                VerificationResult(
                    status = VerificationStatus.VERIFIED,
                    method = "Multi-Point Identity Substitution",
                    checkExpression = if (v != null) {
                        "LHS = RHS verified at $v = -2, 0, 3 ✓"
                    } else {
                        "Both sides evaluate identically ✓"
                    },
                    confidenceScore = 1.0,
                    details = "Independent substitution confirms both sides are identically equal."
                )
            } else {
                VerificationResult(
                    status = VerificationStatus.NOT_VERIFIED,
                    method = "Multi-Point Identity Substitution",
                    details = "Identity check failed at one or more test points."
                )
            }
        }

        // Case B: No solution (contradiction) — verify non-zero constant mismatch at 3 points
        if (solveResult.status == SolveStatus.NO_SOLUTION) {
            val testPoints = if (v != null) listOf(-2L, 0L, 3L) else listOf(0L)
            val diffs = testPoints.mapNotNull { pt ->
                val env = if (v != null) mapOf(v to Rational.of(pt)) else emptyMap()
                val lhs = IndependentAstEvaluator.evalRational(equation.left, env)
                val rhs = IndependentAstEvaluator.evalRational(equation.right, env)
                if (lhs != null && rhs != null) lhs - rhs else null
            }
            return if (diffs.size == testPoints.size && diffs.all { !it.isZero && it == diffs.first() }) {
                VerificationResult(
                    status = VerificationStatus.VERIFIED,
                    method = "Contradiction Cross-Check",
                    checkExpression = "LHS - RHS = ${diffs.first().toExactString()} ≠ 0 for all tested values ✓",
                    confidenceScore = 1.0,
                    details = "Independent substitution confirms a non-zero constant contradiction."
                )
            } else {
                VerificationResult(
                    status = VerificationStatus.UNABLE_TO_VERIFY,
                    method = "Contradiction Cross-Check",
                    details = "Could not independently confirm contradiction across sample points."
                )
            }
        }

        if (v == null) {
            return VerificationResult(
                status = VerificationStatus.UNABLE_TO_VERIFY,
                method = "Equation Substitution",
                details = "No variable available for substitution."
            )
        }

        // Case C: Exact rational solutions (linear or rational-root quadratic)
        if (solveResult.rationalSolutions.isNotEmpty() &&
            (solveResult.exactRoots.isEmpty() || solveResult.exactRoots.all { it.isRational })
        ) {
            val checks = mutableListOf<String>()
            for (sol in solveResult.rationalSolutions) {
                val env = mapOf(v to sol)
                val lhs = IndependentAstEvaluator.evalRational(equation.left, env)
                val rhs = IndependentAstEvaluator.evalRational(equation.right, env)
                if (lhs == null || rhs == null) {
                    return VerificationResult(
                        status = VerificationStatus.UNABLE_TO_VERIFY,
                        method = "Equation Back-Substitution",
                        details = "Could not evaluate original equation at $v = ${sol.toExactString()}."
                    )
                }
                if (lhs != rhs) {
                    return VerificationResult(
                        status = VerificationStatus.NOT_VERIFIED,
                        method = "Equation Back-Substitution",
                        checkExpression = "At $v = ${sol.toExactString()}: LHS = ${lhs.toExactString()} ≠ RHS = ${rhs.toExactString()}",
                        confidenceScore = 0.0,
                        details = "Back-substitution failed: left and right sides do not match."
                    )
                }
                checks.add("At $v = ${sol.toExactString()}: ${lhs.toExactString()} = ${rhs.toExactString()} ✓")
            }
            return VerificationResult(
                status = VerificationStatus.VERIFIED,
                method = "Exact Equation Back-Substitution",
                checkExpression = checks.joinToString("; "),
                confidenceScore = 1.0,
                details = "Every root satisfies the original unsimplified equation exactly."
            )
        }

        // Case D: Irrational or complex quadratic roots — substitute into original AST via ComplexDouble
        if (solveResult.exactRoots.isNotEmpty()) {
            return verifyExactQuadraticRoots(equation, v, solveResult.exactRoots)
        }

        return VerificationResult(
            status = VerificationStatus.UNABLE_TO_VERIFY,
            method = "Equation Back-Substitution",
            details = "No structured root values were available to verify."
        )
    }

    private fun verifyExactQuadraticRoots(
        equation: MathExpr.EquationNode,
        variable: String,
        roots: List<ExactQuadraticRoot>
    ): VerificationResult {
        var maxResidual = 0.0
        for (root in roots) {
            val z = root.toComplexDouble()
            val env = mapOf(variable to z)
            val lhs = IndependentAstEvaluator.evalComplex(equation.left, env)
            val rhs = IndependentAstEvaluator.evalComplex(equation.right, env)
            if (lhs == null || rhs == null) {
                return VerificationResult(
                    status = VerificationStatus.UNABLE_TO_VERIFY,
                    method = "Complex/Radical Root Substitution",
                    details = "Unable to evaluate original equation at root ${root.formatExact()}."
                )
            }
            val residual = (lhs - rhs).magnitude()
            val scale = maxOf(1.0, lhs.magnitude(), rhs.magnitude())
            if (residual > TOLERANCE * scale) {
                return VerificationResult(
                    status = VerificationStatus.NOT_VERIFIED,
                    method = "Complex/Radical Root Substitution",
                    checkExpression = "Residual at $variable = ${root.formatExact()} was ${"%.2e".format(residual)}",
                    confidenceScore = 0.0,
                    details = "Root substitution residual exceeded acceptable tolerance."
                )
            }
            maxResidual = maxOf(maxResidual, residual)
        }
        val rootList = roots.joinToString(", ") { "$variable = ${it.formatExact()}" }
        val allExactGaussian = roots.all { it.isComplex && it.radicalPart.radicand == BigInteger.ONE }
        if (allExactGaussian && maxResidual < 1e-12) {
            val exactCheck = verifyExactGaussianRoots(equation, variable, roots)
            if (exactCheck) {
                return VerificationResult(
                    status = VerificationStatus.VERIFIED,
                    method = "Exact Complex Substitution",
                    checkExpression = "Verified $rootList in original equation (LHS = RHS exactly) ✓",
                    confidenceScore = 1.0,
                    details = "All complex roots satisfy the original equation exactly."
                )
            }
        }
        return VerificationResult(
            status = VerificationStatus.APPROXIMATELY_VERIFIED,
            method = "Original Equation Complex/Real Root Substitution",
            checkExpression = "Checked $rootList (max |LHS - RHS| = ${"%.2e".format(maxResidual)}) ✓",
            confidenceScore = 0.99,
            details = "All roots independently satisfy the original equation within 10⁻⁹ precision."
        )
    }

    private fun verifyExactGaussianRoots(
        equation: MathExpr.EquationNode,
        variable: String,
        roots: List<ExactQuadraticRoot>
    ): Boolean {
        data class ExactComplex(val re: Rational, val im: Rational) {
            operator fun plus(o: ExactComplex) = ExactComplex(re + o.re, im + o.im)
            operator fun minus(o: ExactComplex) = ExactComplex(re - o.re, im - o.im)
            operator fun times(o: ExactComplex) = ExactComplex(re * o.re - im * o.im, re * o.im + im * o.re)
            operator fun div(o: ExactComplex): ExactComplex? {
                val d = o.re * o.re + o.im * o.im
                if (d.isZero) return null
                return ExactComplex((re * o.re + im * o.im) / d, (im * o.re - re * o.im) / d)
            }
            fun pow(n: Int): ExactComplex? {
                if (n < 0) return null
                var acc = ExactComplex(Rational.ONE, Rational.ZERO)
                var base = this
                var e = n
                while (e > 0) {
                    if (e and 1 == 1) acc *= base
                    e = e shr 1
                    if (e > 0) base *= base
                }
                return acc
            }
        }

        fun eval(expr: MathExpr, z: ExactComplex): ExactComplex? = when (expr) {
            is MathExpr.NumberNode -> ExactComplex(expr.value, Rational.ZERO)
            is MathExpr.MixedFractionNode -> ExactComplex(expr.toImproperRational(), Rational.ZERO)
            is MathExpr.VariableNode -> if (expr.name == variable) z else null
            is MathExpr.UnaryOpNode -> {
                val v = eval(expr.operand, z) ?: return null
                when (expr.op) {
                    UnaryOp.PLUS -> v
                    UnaryOp.NEGATE -> ExactComplex(-v.re, -v.im)
                    UnaryOp.PERCENT -> ExactComplex(v.re / Rational.HUNDRED, v.im / Rational.HUNDRED)
                }
            }
            is MathExpr.BinaryOpNode -> {
                val l = eval(expr.left, z) ?: return null
                val r = eval(expr.right, z) ?: return null
                when (expr.op) {
                    BinaryOp.ADD -> l + r
                    BinaryOp.SUBTRACT -> l - r
                    BinaryOp.MULTIPLY -> l * r
                    BinaryOp.DIVIDE -> l / r
                    BinaryOp.POWER -> if (r.im.isZero && r.re.isInteger) l.pow(r.re.numerator.toInt()) else null
                }
            }
            else -> null
        }

        return roots.all { root ->
            val signedIm = if (root.plusRadical) root.radicalPart.coefficient else -root.radicalPart.coefficient
            val z = ExactComplex(root.realPart, signedIm)
            val lhs = eval(equation.left, z)
            val rhs = eval(equation.right, z)
            lhs != null && rhs != null && lhs == rhs
        }
    }

    fun verifyAlgebraExpression(
        originalExpr: MathExpr,
        candidateAnswer: String,
        substitutions: Map<String, MathExpr> = emptyMap()
    ): VerificationResult {
        return try {
            val candidateNormalized = MathTokenizer.normalizeSymbols(candidateAnswer)
            val candidateAst = MathExpressionParser.parseExpressionOnly(candidateNormalized)

            if (substitutions.isNotEmpty()) {
                val env = linkedMapOf<String, Rational>()
                for ((k, vExpr) in substitutions) {
                    env[k] = IndependentAstEvaluator.evalRational(vExpr)
                        ?: return VerificationResult(
                            status = VerificationStatus.UNABLE_TO_VERIFY,
                            method = "Substitution Cross-Check",
                            details = "Could not independently evaluate substitution value for $k."
                        )
                }
                val remaining = MathAstUtils.collectVariables(originalExpr) - env.keys
                if (remaining.isEmpty()) {
                    val expected = IndependentAstEvaluator.evalRational(originalExpr, env)
                    val candidateVal = IndependentAstEvaluator.evalRational(candidateAst)
                    if (expected != null && candidateVal != null) {
                        return if (expected == candidateVal) {
                            VerificationResult(
                                status = VerificationStatus.VERIFIED,
                                method = "Independent Substitution Evaluation",
                                checkExpression = "Direct evaluation = ${expected.toExactString()} ✓",
                                confidenceScore = 1.0,
                                details = "Independent substitution into original expression matches result."
                            )
                        } else {
                            VerificationResult(
                                status = VerificationStatus.NOT_VERIFIED,
                                method = "Independent Substitution Evaluation",
                                details = "Expected ${expected.toExactString()}, got ${candidateVal.toExactString()}."
                            )
                        }
                    }
                }
            }

            // Multi-point equivalence verification across 5 independent test points
            val vars = (MathAstUtils.collectVariables(originalExpr) + MathAstUtils.collectVariables(candidateAst)).toList()
            val sampleSets = listOf(-3L, -1L, 0L, 2L, 5L)
            var checkedPoints = 0
            for (seed in sampleSets) {
                val env = vars.mapIndexed { idx, name ->
                    name to Rational.of(seed + idx.toLong() * 2L)
                }.toMap()
                val origVal = IndependentAstEvaluator.evalRational(originalExpr, env)
                val candVal = IndependentAstEvaluator.evalRational(candidateAst, env)
                if (origVal == null || candVal == null) continue
                if (origVal != candVal) {
                    return VerificationResult(
                        status = VerificationStatus.NOT_VERIFIED,
                        method = "Multi-Point Algebraic Equivalence Check",
                        checkExpression = "Mismatch at $env: original=${origVal.toExactString()}, result=${candVal.toExactString()}",
                        confidenceScore = 0.0,
                        details = "Expressions are not algebraically equivalent."
                    )
                }
                checkedPoints++
            }

            if (checkedPoints >= 3) {
                VerificationResult(
                    status = VerificationStatus.VERIFIED,
                    method = "Multi-Point Algebraic Equivalence Check",
                    checkExpression = "Verified identical values at $checkedPoints independent test points ✓",
                    confidenceScore = 1.0,
                    details = "Original and transformed expressions evaluate identically across all sampled points."
                )
            } else {
                VerificationResult(
                    status = VerificationStatus.UNABLE_TO_VERIFY,
                    method = "Multi-Point Algebraic Equivalence Check",
                    details = "Insufficient valid evaluation points to verify algebraic equivalence."
                )
            }
        } catch (e: Exception) {
            VerificationResult(
                status = VerificationStatus.UNABLE_TO_VERIFY,
                method = "Algebraic Equivalence Check",
                details = "Unable to parse or evaluate transformed expression for verification: ${e.message}"
            )
        }
    }

    private fun verifyNumericByProposedString(expr: MathExpr, proposedAnswer: String): VerificationResult {
        val cleaned = proposedAnswer.removePrefix("≈").trim()
        val parsedProp = parseSimpleRationalOrNull(cleaned)
        if (parsedProp != null) {
            return verifyNumeric(expr, NumericValue.ExactRational(parsedProp))
        }
        val d = cleaned.toDoubleOrNull()
        if (d != null) {
            return verifyNumeric(expr, NumericValue.ApproximateReal(d))
        }
        return VerificationResult(
            status = VerificationStatus.UNABLE_TO_VERIFY,
            method = "Independent Recomputation",
            details = "Cannot parse '$proposedAnswer' for direct numeric verification."
        )
    }

    private fun verifyEquationByProposedString(equation: MathExpr.EquationNode, proposedAnswer: String): VerificationResult {
        val vars = MathAstUtils.collectVariables(equation)
        if (vars.size != 1) {
            return VerificationResult(
                status = VerificationStatus.UNABLE_TO_VERIFY,
                method = "Equation Substitution",
                details = "Direct string verification supports single-variable equations."
            )
        }
        val v = vars.first()
        val rootMatches = Regex("""$v\s*=\s*([-+]?\d+(?:\.\d+)?(?:/\d+)?)""").findAll(proposedAnswer).toList()
        if (rootMatches.isEmpty()) {
            return VerificationResult(
                status = VerificationStatus.UNABLE_TO_VERIFY,
                method = "Equation Substitution",
                details = "Could not extract numeric roots from '$proposedAnswer'."
            )
        }
        val rationals = rootMatches.mapNotNull { parseSimpleRationalOrNull(it.groupValues[1]) }
        if (rationals.size != rootMatches.size) {
            return VerificationResult(
                status = VerificationStatus.UNABLE_TO_VERIFY,
                method = "Equation Substitution",
                details = "Could not parse extracted root values as rationals."
            )
        }
        return verifyEquationResult(
            equation = equation,
            solveResult = EquationSolveResult(
                status = if (rationals.size > 1) SolveStatus.MULTIPLE_SOLUTIONS else SolveStatus.SUCCESS,
                variableName = v,
                finalAnswer = proposedAnswer,
                alternateForms = emptyList(),
                steps = emptyList(),
                rationalSolutions = rationals
            )
        )
    }

    private fun parseSimpleRationalOrNull(text: String): Rational? {
        val s = text.trim()
        if (s.isEmpty()) return null
        return try {
            if (s.contains("/")) {
                val parts = s.split("/")
                if (parts.size != 2) return null
                Rational.parseDecimal(parts[0]) / Rational.parseDecimal(parts[1])
            } else {
                Rational.parseDecimal(s)
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val TOLERANCE = 1e-9
    }
}
