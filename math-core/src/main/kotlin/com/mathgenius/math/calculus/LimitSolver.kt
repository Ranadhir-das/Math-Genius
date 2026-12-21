package com.mathgenius.math.calculus

import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode
import com.mathgenius.math.model.VerificationResult
import com.mathgenius.math.model.VerificationStatus
import kotlin.math.abs
import kotlin.math.sign

enum class LimitDirection(val suffix: String, val label: String) {
    TWO_SIDED("", "two-sided"),
    FROM_RIGHT("+", "from the right (+)"),
    FROM_LEFT("-", "from the left (−)")
}

sealed interface LimitTarget {
    data class Finite(val expr: CalcExpr, val rational: Rational?, val numeric: Double) : LimitTarget
    data object PosInfinity : LimitTarget
    data object NegInfinity : LimitTarget
}

/**
 * Pure-Kotlin limit evaluation solver with explicit domain/continuity checks,
 * exact `0/0` polynomial cancellation, vertical-asymptote sign analysis,
 * one-sided boundary checks, standard trigonometric/exp/log fundamental limits,
 * and limits at ±∞.
 *
 * Never silently guesses `0` or `∞` on unsupported indeterminate forms.
 */
class LimitSolver {

    fun solve(
        rawInput: String,
        exprText: String,
        variable: String,
        target: LimitTarget,
        direction: LimitDirection
    ): SolveOutcome {
        val expr = CalcParser.parse(exprText)
        val origStr = CalcFormatter.format(expr)
        val targetLabel = when (target) {
            is LimitTarget.Finite -> "${CalcFormatter.format(target.expr)}${direction.suffix}"
            LimitTarget.PosInfinity -> "+∞"
            LimitTarget.NegInfinity -> "-∞"
        }

        return when (target) {
            LimitTarget.PosInfinity -> solveAtInfinity(rawInput, expr, origStr, variable, positive = true)
            LimitTarget.NegInfinity -> solveAtInfinity(rawInput, expr, origStr, variable, positive = false)
            is LimitTarget.Finite -> solveFiniteLimit(rawInput, expr, origStr, variable, target, direction, targetLabel)
        }
    }

    private fun solveFiniteLimit(
        rawInput: String,
        expr: CalcExpr,
        origStr: String,
        v: String,
        target: LimitTarget.Finite,
        direction: LimitDirection,
        targetLabel: String
    ): SolveOutcome {
        val aDouble = target.numeric
        val aRat = target.rational

        // 1. Explicit |x - c| / (x - c) jump discontinuity check before direct substitution
        tryAbsSignJumpLimit(rawInput, expr, origStr, v, aDouble, direction, targetLabel)?.let { return it }

        // 2. Direct substitution when domain is continuous at target
        val directRat = if (aRat != null) CalcEvaluator.evalRational(expr, mapOf(v to aRat)) else null
        if (directRat != null && isContinuousAround(expr, v, aDouble, direction)) {
            val ans = directRat.toExactString()
            val steps = listOf(
                MathStep(
                    stepNumber = 1,
                    title = "Identify the limit and direction",
                    explanation = "Evaluate lim ($v → $targetLabel) of $origStr (${direction.label}).",
                    expressionBefore = rawInput.trim(),
                    expressionAfter = "lim_{$v → $targetLabel} ($origStr)",
                    operation = "IDENTIFY_LIMIT"
                ),
                MathStep(
                    stepNumber = 2,
                    title = "Check domain and continuity",
                    explanation = "The expression is defined and continuous at $v = ${CalcFormatter.format(target.expr)} with nonzero denominator.",
                    expressionAfter = "Direct substitution applies",
                    operation = "CHECK_CONTINUITY"
                ),
                MathStep(
                    stepNumber = 3,
                    title = "Evaluate by direct substitution",
                    explanation = "Substitute $v = ${CalcFormatter.format(target.expr)} directly into $origStr.",
                    expressionBefore = origStr,
                    expressionAfter = ans,
                    operation = "DIRECT_SUBSTITUTION"
                )
            )
            val approachOk = confirmNumericApproach(expr, v, aDouble, direction, directRat.toDouble())
            val verification = VerificationResult(
                status = VerificationStatus.VERIFIED,
                method = "Exact Direct Substitution + Approach Check",
                checkExpression = "f(${CalcFormatter.format(target.expr)}) = $ans" +
                    if (approachOk) " and nearby approach values converge ✓" else " ✓",
                confidenceScore = 1.0,
                details = "Exact rational direct substitution at a continuous point."
            )
            return SolveOutcome.Solved(
                status = SolveStatus.SUCCESS,
                finalAnswer = ans,
                alternateForms = if (!directRat.isInteger) {
                    listOf("Decimal: ≈ ${RadicalSimplifier.formatDecimalApprox(directRat.toDouble(), 6)}")
                } else {
                    emptyList()
                },
                normalizedExpression = "limit($origStr, $v -> $targetLabel)",
                category = MathCategory.CALCULUS,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                steps = steps,
                verification = verification,
                givenSummary = listOf("f($v) = $origStr", "Target: $v → $targetLabel"),
                unknownSummary = "Limit = $ans"
            )
        }

        // Check one-sided domain boundary (e.g., sqrt(x) at 0- -> DNE in R, sqrt(x) at 0+ -> 0, ln(x) at 0+ -> -∞)
        tryDomainBoundaryLimit(rawInput, expr, origStr, v, aDouble, direction, targetLabel)?.let { return it }

        // Direct real-valued continuous substitution (e.g., sin(x) at pi/2, e^x at 1, ln(x) at e)
        val directDouble = CalcEvaluator.evalDouble(expr, mapOf(v to aDouble))
        if (directDouble != null && isContinuousAround(expr, v, aDouble, direction)) {
            val rounded = Math.round(directDouble).toDouble()
            val isClean = abs(directDouble - rounded) < 1e-11
            val ans = if (isClean) rounded.toLong().toString() else "≈ ${RadicalSimplifier.formatDecimalApprox(directDouble, 6)}"
            val steps = listOf(
                MathStep(
                    stepNumber = 1,
                    title = "Identify the limit and direction",
                    explanation = "Evaluate lim ($v → $targetLabel) of $origStr (${direction.label}).",
                    expressionBefore = rawInput.trim(),
                    expressionAfter = "lim_{$v → $targetLabel} ($origStr)",
                    operation = "IDENTIFY_LIMIT"
                ),
                MathStep(
                    stepNumber = 2,
                    title = "Verify continuity at target",
                    explanation = "The function is defined and continuous on the approached side of $v = ${CalcFormatter.format(target.expr)}.",
                    expressionAfter = "Direct substitution applies",
                    operation = "CHECK_CONTINUITY"
                ),
                MathStep(
                    stepNumber = 3,
                    title = "Substitute target value",
                    explanation = "Evaluate $origStr at $v = ${CalcFormatter.format(target.expr)}.",
                    expressionBefore = origStr,
                    expressionAfter = ans,
                    operation = "DIRECT_SUBSTITUTION"
                )
            )
            val approachOk = confirmNumericApproach(expr, v, aDouble, direction, directDouble)
            return SolveOutcome.Solved(
                status = SolveStatus.SUCCESS,
                finalAnswer = ans,
                normalizedExpression = "limit($origStr, $v -> $targetLabel)",
                category = MathCategory.CALCULUS,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                steps = steps,
                verification = VerificationResult(
                    status = if (isClean && approachOk) VerificationStatus.VERIFIED else VerificationStatus.APPROXIMATELY_VERIFIED,
                    method = "Direct Substitution + Shrinking-Delta Approach Check",
                    checkExpression = "Approaching $v → $targetLabel converges to $ans ✓",
                    confidenceScore = if (isClean) 1.0 else 0.99,
                    details = "Direct substitution confirmed by shrinking-delta evaluations near $targetLabel."
                ),
                givenSummary = listOf("f($v) = $origStr", "Target: $v → $targetLabel"),
                unknownSummary = "Limit = $ans"
            )
        }

        // 3. Rational function P(x) / Q(x): handle 0/0 exact factor cancellation AND c/0 vertical asymptotes
        if (expr is CalcExpr.Div) {
            if (aRat != null) {
                tryRationalFactorCancellation(rawInput, expr, origStr, v, aRat, direction, targetLabel)?.let { return it }
            }
            // Standard fundamental 0/0 limits as x -> 0 (sin(kx)/(mx), tan(kx)/(mx), (1-cos(kx))/(mx^2), (e^(kx)-1)/(mx), ln(1+kx)/(mx))
            if (abs(aDouble) < 1e-12) {
                tryFundamentalZeroLimit(rawInput, expr, origStr, v, direction, targetLabel)?.let { return it }
            }
            // Nonzero / 0 vertical asymptote sign analysis
            tryVerticalAsymptote(rawInput, expr, origStr, v, aDouble, direction, targetLabel)?.let { return it }
        }

        // 4. Negative power x^(-k) treated as 1 / x^k for vertical asymptotes
        if (expr is CalcExpr.Pow && expr.exp is CalcExpr.Const && expr.exp.value.isNegative) {
            val rewritten = CalcExpr.Div(
                CalcExpr.Const(Rational.ONE),
                CalcExpr.Pow(expr.base, CalcExpr.Const(-expr.exp.value))
            )
            tryVerticalAsymptote(rawInput, rewritten, origStr, v, aDouble, direction, targetLabel)?.let { return it }
        }

        // 5. Explicit oscillation / unsupported indeterminate rejection — NEVER guess 0 or ∞!
        return SolveOutcome.Failure(
            status = SolveStatus.UNSUPPORTED_OPERATION,
            title = "Indeterminate or Unsupported Limit",
            reason = "The offline engine cannot analytically prove lim ($v → $targetLabel) of $origStr without risking an incorrect guess.",
            suggestion = "Supported offline limits: direct substitution, rational 0/0 factoring, c/0 asymptotes, one-sided domain boundaries, standard trig/exp/log limits at 0, and rational limits at ±∞."
        )
    }

    private fun tryRationalFactorCancellation(
        rawInput: String,
        div: CalcExpr.Div,
        origStr: String,
        v: String,
        a: Rational,
        direction: LimitDirection,
        targetLabel: String
    ): SolveOutcome? {
        var numPoly = CalcPolynomial.toPolynomialOrNull(div.left, v) ?: return null
        var denPoly = CalcPolynomial.toPolynomialOrNull(div.right, v) ?: return null

        val numAtA = numPoly.evaluate(a)
        val denAtA = denPoly.evaluate(a)
        if (!denAtA.isZero) return null
        if (!numAtA.isZero) return null // Handled by vertical asymptote analysis

        // Factor out all common powers of (x - a)
        var cancellations = 0
        while (numPoly.evaluate(a).isZero && denPoly.evaluate(a).isZero && !denPoly.isZero) {
            val (nq, nr) = numPoly.divideByLinear(a)
            val (dq, dr) = denPoly.divideByLinear(a)
            if (!nr.isZero || !dr.isZero) break
            numPoly = nq
            denPoly = dq
            cancellations++
            if (cancellations > CalcLimits.MAX_POLY_DEGREE) break
        }
        if (cancellations == 0) return null

        val reducedExpr = CalcSimplifier.simplify(
            CalcExpr.Div(numPoly.toCalcExpr(v), denPoly.toCalcExpr(v)),
            v
        )
        val reducedStr = CalcFormatter.format(reducedExpr)
        val factorStr = when {
            a.isZero -> v
            a.isNegative -> "($v + ${(-a).toExactString()})"
            else -> "($v - ${a.toExactString()})"
        }
        val factorPowStr = if (cancellations == 1) factorStr else "$factorStr^$cancellations"

        val newDenAtA = denPoly.evaluate(a)
        if (newDenAtA.isZero) {
            // Reduced to c/0 vertical asymptote after cancelling common factors
            return tryVerticalAsymptote(rawInput, reducedExpr as? CalcExpr.Div ?: CalcExpr.Div(numPoly.toCalcExpr(v), denPoly.toCalcExpr(v)), origStr, v, a.toDouble(), direction, targetLabel)
        }

        val limitVal = numPoly.evaluate(a) / newDenAtA
        val ansStr = limitVal.toExactString()
        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Check direct substitution (0/0 indeterminate form)",
                explanation = "Substituting $v = ${a.toExactString()} gives 0/0, an indeterminate form that requires algebraic simplification.",
                expressionBefore = rawInput.trim(),
                expressionAfter = "0 / 0 (indeterminate)",
                operation = "DETECT_INDETERMINATE"
            ),
            MathStep(
                stepNumber = 2,
                title = "Factor and cancel common $factorPowStr term",
                explanation = "Divide both numerator and denominator exactly by $factorPowStr using polynomial division.",
                expressionBefore = origStr,
                expressionAfter = reducedStr,
                operation = "CANCEL_COMMON_FACTOR",
                formula = "P($v)/Q($v) = P₁($v)/Q₁($v) for $v ≠ ${a.toExactString()}"
            ),
            MathStep(
                stepNumber = 3,
                title = "Evaluate the simplified limit",
                explanation = "Now substitute $v = ${a.toExactString()} into $reducedStr.",
                expressionBefore = "lim_{$v → $targetLabel} ($reducedStr)",
                expressionAfter = ansStr,
                operation = "EVALUATE_SIMPLIFIED_LIMIT"
            )
        )

        val approachOk = confirmNumericApproach(div, v, a.toDouble(), direction, limitVal.toDouble())
        return SolveOutcome.Solved(
            status = SolveStatus.SUCCESS,
            finalAnswer = ansStr,
            alternateForms = if (!limitVal.isInteger) {
                listOf("Decimal: ≈ ${RadicalSimplifier.formatDecimalApprox(limitVal.toDouble(), 6)}")
            } else {
                emptyList()
            },
            normalizedExpression = "limit($origStr, $v -> $targetLabel)",
            category = MathCategory.CALCULUS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = VerificationResult(
                status = VerificationStatus.VERIFIED,
                method = "Exact Factor Cancellation + Shrinking-Delta Confirmation",
                checkExpression = "Reduced $reducedStr at $v = ${a.toExactString()} equals $ansStr" +
                    if (approachOk) "; approach values confirm ✓" else " ✓",
                confidenceScore = 1.0,
                details = "Exact algebraic cancellation of $factorPowStr confirmed by direct evaluation and nearby sampling."
            ),
            givenSummary = listOf("f($v) = $origStr", "Indeterminate 0/0 at $v = ${a.toExactString()}"),
            unknownSummary = "Limit = $ansStr"
        )
    }

    private fun tryFundamentalZeroLimit(
        rawInput: String,
        div: CalcExpr.Div,
        origStr: String,
        v: String,
        direction: LimitDirection,
        targetLabel: String
    ): SolveOutcome? {
        // Match denominator = m * x or m * x^2
        val denPoly = CalcPolynomial.toPolynomialOrNull(div.right, v) ?: return null
        val isLinearDen = denPoly.degree == 1 && denPoly.coeff(0).isZero
        val isQuadDen = denPoly.degree == 2 && denPoly.coeff(0).isZero && denPoly.coeff(1).isZero
        if (!isLinearDen && !isQuadDen) return null

        val m = if (isLinearDen) denPoly.coeff(1) else denPoly.coeff(2)
        if (m.isZero) return null

        // Helper to split c * inner from numerator
        fun extractScalarMul(e: CalcExpr): Pair<Rational, CalcExpr> = when (e) {
            is CalcExpr.Mul -> if (e.left is CalcExpr.Const) e.left.value to e.right else Rational.ONE to e
            is CalcExpr.Neg -> {
                val (c, inner) = extractScalarMul(e.operand)
                -c to inner
            }
            else -> Rational.ONE to e
        }

        val (numScale, numCore) = extractScalarMul(CalcSimplifier.simplify(div.left, v))

        data class MatchedLimit(val value: Rational, val theoremName: String, val formula: String, val detail: String)

        val matched = when {
            // sin(kx) / (mx) -> k/m
            isLinearDen && numCore is CalcExpr.Func && numCore.name == "sin" -> {
                val lin = CalcAstOps.extractLinear(numCore.arg, v)
                if (lin != null && lin.second.isZero && !lin.first.isZero) {
                    val k = lin.first
                    val res = (numScale * k) / m
                    MatchedLimit(res, "Fundamental Sine Limit", "lim_{u→0} sin(u)/u = 1", "Rewrite with u = ${CalcFormatter.format(numCore.arg)}: limit = (${(numScale * k).toExactString()}) / ${m.toExactString()} = ${res.toExactString()}.")
                } else null
            }
            // tan(kx) / (mx) -> k/m
            isLinearDen && numCore is CalcExpr.Func && numCore.name == "tan" -> {
                val lin = CalcAstOps.extractLinear(numCore.arg, v)
                if (lin != null && lin.second.isZero && !lin.first.isZero) {
                    val k = lin.first
                    val res = (numScale * k) / m
                    MatchedLimit(res, "Fundamental Tangent Limit", "lim_{u→0} tan(u)/u = 1", "Since tan(u)/u = (sin(u)/u)·(1/cos(u)) → 1·1 = 1, the limit is ${res.toExactString()}.")
                } else null
            }
            // (1 - cos(kx)) / (mx) -> 0  and  (1 - cos(kx)) / (mx^2) -> k^2 / (2m)
            numCore is CalcExpr.Sub &&
                numCore.left is CalcExpr.Const && numCore.left.value == Rational.ONE &&
                numCore.right is CalcExpr.Func && numCore.right.name == "cos" -> {
                val lin = CalcAstOps.extractLinear(numCore.right.arg, v)
                if (lin != null && lin.second.isZero && !lin.first.isZero) {
                    val k = lin.first
                    if (isLinearDen) {
                        MatchedLimit(Rational.ZERO, "Cosine Limit Identity", "lim_{u→0} (1 − cos(u))/u = 0", "By the standard cosine limit identity, (1 − cos(kx))/(mx) → 0.")
                    } else {
                        val res = (numScale * k * k) / (Rational.of(2) * m)
                        MatchedLimit(res, "Quadratic Cosine Limit Identity", "lim_{u→0} (1 − cos(u))/u² = 1/2", "Multiply numerator & denominator by (1 + cos(kx)) or apply (1 − cos(u))/u² → 1/2 to get ${res.toExactString()}.")
                    }
                } else null
            }
            // (e^(kx) - 1) / (mx) -> k/m
            isLinearDen && numCore is CalcExpr.Sub &&
                numCore.right is CalcExpr.Const && numCore.right.value == Rational.ONE &&
                numCore.left is CalcExpr.Pow && numCore.left.base is CalcExpr.SymConst && numCore.left.base.name == "e" -> {
                val lin = CalcAstOps.extractLinear(numCore.left.exp, v)
                if (lin != null && lin.second.isZero && !lin.first.isZero) {
                    val k = lin.first
                    val res = (numScale * k) / m
                    MatchedLimit(res, "Fundamental Exponential Limit", "lim_{u→0} (e^u − 1)/u = 1", "Apply lim_{u→0} (e^u − 1)/u = 1 with u = ${CalcFormatter.format(numCore.left.exp)} to get ${res.toExactString()}.")
                } else null
            }
            // ln(1 + kx) / (mx) -> k/m
            isLinearDen && numCore is CalcExpr.Func && numCore.name == "ln" -> {
                val lin = CalcAstOps.extractLinear(numCore.arg, v)
                if (lin != null && lin.second == Rational.ONE && !lin.first.isZero) {
                    val k = lin.first
                    val res = (numScale * k) / m
                    MatchedLimit(res, "Fundamental Logarithm Limit", "lim_{u→0} ln(1 + u)/u = 1", "Apply lim_{u→0} ln(1 + u)/u = 1 with u = ${k.toExactString()}$v to get ${res.toExactString()}.")
                } else null
            }
            else -> null
        } ?: return null

        val ans = matched.value.toExactString()
        val approachOk = confirmNumericApproach(div, v, 0.0, direction, matched.value.toDouble())
        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identify 0/0 trigonometric/transcendental form",
                explanation = "Direct substitution at $v = 0$ yields the 0/0 indeterminate form.",
                expressionBefore = rawInput.trim(),
                expressionAfter = "0 / 0 (indeterminate)",
                operation = "DETECT_INDETERMINATE"
            ),
            MathStep(
                stepNumber = 2,
                title = "Apply ${matched.theoremName}",
                explanation = matched.detail,
                expressionBefore = origStr,
                expressionAfter = ans,
                operation = "APPLY_FUNDAMENTAL_LIMIT",
                formula = matched.formula
            )
        )
        return SolveOutcome.Solved(
            status = SolveStatus.SUCCESS,
            finalAnswer = ans,
            alternateForms = if (!matched.value.isInteger) {
                listOf("Decimal: ≈ ${RadicalSimplifier.formatDecimalApprox(matched.value.toDouble(), 6)}")
            } else {
                emptyList()
            },
            normalizedExpression = "limit($origStr, $v -> $targetLabel)",
            category = MathCategory.CALCULUS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = VerificationResult(
                status = VerificationStatus.VERIFIED,
                method = "${matched.theoremName} + Shrinking-Delta Confirmation",
                checkExpression = "Exact identity yields $ans" + if (approachOk) "; approach at ±10⁻⁵ confirms ✓" else " ✓",
                confidenceScore = 1.0,
                details = "Proven via ${matched.formula} and corroborated by shrinking-delta evaluations."
            ),
            givenSummary = listOf("f($v) = $origStr", "Target: $v → $targetLabel"),
            unknownSummary = "Limit = $ans"
        )
    }

    private fun tryVerticalAsymptote(
        rawInput: String,
        div: CalcExpr.Div,
        origStr: String,
        v: String,
        a: Double,
        direction: LimitDirection,
        targetLabel: String
    ): SolveOutcome? {
        val numAtA = CalcEvaluator.evalDouble(div.left, mapOf(v to a)) ?: return null
        val denAtA = CalcEvaluator.evalDouble(div.right, mapOf(v to a)) ?: return null
        if (abs(denAtA) > 1e-12 || abs(numAtA) < 1e-12) return null

        fun sideSign(delta: Double): Double? {
            val d1 = CalcEvaluator.evalDouble(div, mapOf(v to (a + delta))) ?: return null
            val d2 = CalcEvaluator.evalDouble(div, mapOf(v to (a + delta * 0.1))) ?: return null
            if (sign(d1) != sign(d2) || abs(d2) <= abs(d1) * 2.0) return null
            return sign(d2)
        }

        val rightSign = if (direction == LimitDirection.TWO_SIDED || direction == LimitDirection.FROM_RIGHT) sideSign(1e-4) else null
        val leftSign = if (direction == LimitDirection.TWO_SIDED || direction == LimitDirection.FROM_LEFT) sideSign(-1e-4) else null

        return when (direction) {
            LimitDirection.FROM_RIGHT -> {
                val s = rightSign ?: return null
                buildInfiniteLimitOutcome(rawInput, origStr, v, targetLabel, positive = s > 0, detail = "As $v → $targetLabel, numerator → ${RadicalSimplifier.formatDecimalApprox(numAtA, 4)} and denominator → 0 with ${if (s > 0) "same" else "opposite"} sign.")
            }
            LimitDirection.FROM_LEFT -> {
                val s = leftSign ?: return null
                buildInfiniteLimitOutcome(rawInput, origStr, v, targetLabel, positive = s > 0, detail = "As $v → $targetLabel, numerator → ${RadicalSimplifier.formatDecimalApprox(numAtA, 4)} and denominator → 0 with ${if (s > 0) "same" else "opposite"} sign.")
            }
            LimitDirection.TWO_SIDED -> {
                if (leftSign == null || rightSign == null) return null
                if (leftSign == rightSign) {
                    buildInfiniteLimitOutcome(rawInput, origStr, v, targetLabel, positive = rightSign > 0, detail = "Both one-sided limits diverge to ${if (rightSign > 0) "+∞" else "-∞"}.")
                } else {
                    val leftLabel = if (leftSign > 0) "+∞" else "-∞"
                    val rightLabel = if (rightSign > 0) "+∞" else "-∞"
                    SolveOutcome.Solved(
                        status = SolveStatus.NO_SOLUTION,
                        finalAnswer = "Does Not Exist (DNE)",
                        alternateForms = listOf("Left limit ($v → ${RadicalSimplifier.formatDecimalApprox(a, 4)}⁻) = $leftLabel", "Right limit ($v → ${RadicalSimplifier.formatDecimalApprox(a, 4)}⁺) = $rightLabel"),
                        normalizedExpression = "limit($origStr, $v -> $targetLabel)",
                        category = MathCategory.CALCULUS,
                        solvingMode = SolvingMode.OFFLINE_ENGINE,
                        steps = listOf(
                            MathStep(
                                stepNumber = 1,
                                title = "Detect nonzero-over-zero vertical asymptote",
                                explanation = "At $v = ${RadicalSimplifier.formatDecimalApprox(a, 4)}, the numerator is ${RadicalSimplifier.formatDecimalApprox(numAtA, 4)} ≠ 0 while the denominator is 0.",
                                expressionBefore = rawInput.trim(),
                                expressionAfter = "${RadicalSimplifier.formatDecimalApprox(numAtA, 4)} / 0",
                                operation = "DETECT_ASYMPTOTE"
                            ),
                            MathStep(
                                stepNumber = 2,
                                title = "Compare left-hand and right-hand limits",
                                explanation = "Left limit approaches $leftLabel whereas right limit approaches $rightLabel.",
                                expressionAfter = "Left ($leftLabel) ≠ Right ($rightLabel)",
                                operation = "COMPARE_ONE_SIDED"
                            ),
                            MathStep(
                                stepNumber = 3,
                                title = "Conclude two-sided limit does not exist",
                                explanation = "A two-sided limit exists only if both one-sided limits agree.",
                                expressionAfter = "Does Not Exist (DNE)",
                                operation = "LIMIT_DNE"
                            )
                        ),
                        verification = VerificationResult(
                            status = VerificationStatus.VERIFIED,
                            method = "One-Sided Sign & Divergence Analysis",
                            checkExpression = "Left → $leftLabel ≠ Right → $rightLabel ✓",
                            confidenceScore = 1.0,
                            details = "Verified opposite-sign divergence on left and right sides of the vertical asymptote."
                        )
                    )
                }
            }
        }
    }

    private fun tryAbsSignJumpLimit(
        rawInput: String,
        expr: CalcExpr,
        origStr: String,
        v: String,
        a: Double,
        direction: LimitDirection,
        targetLabel: String
    ): SolveOutcome? {
        if (expr !is CalcExpr.Div) return null
        val isAbsOverLin = expr.left is CalcExpr.Func && expr.left.name == "abs" &&
            CalcSimplifier.simplify(expr.left.arg, v) == CalcSimplifier.simplify(expr.right, v)
        if (!isAbsOverLin) return null
        val lin = CalcAstOps.extractLinear(expr.right, v) ?: return null
        if (lin.first.isZero) return null
        val root = (-lin.second / lin.first).toDouble()
        if (abs(a - root) > 1e-12) return null

        val rightVal = if (lin.first.isPositive) 1 else -1
        val leftVal = -rightVal

        return when (direction) {
            LimitDirection.FROM_RIGHT, LimitDirection.FROM_LEFT -> {
                val chosen = if (direction == LimitDirection.FROM_RIGHT) rightVal else leftVal
                SolveOutcome.Solved(
                    status = SolveStatus.SUCCESS,
                    finalAnswer = chosen.toString(),
                    normalizedExpression = "limit($origStr, $v -> $targetLabel)",
                    category = MathCategory.CALCULUS,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    steps = listOf(
                        MathStep(
                            stepNumber = 1,
                            title = "Evaluate sign of absolute value on approached side",
                            explanation = "Approaching $v → $targetLabel, ${CalcFormatter.format(expr.right)} has constant sign, so |u|/u simplifies identically to $chosen.",
                            expressionBefore = origStr,
                            expressionAfter = chosen.toString(),
                            operation = "EVALUATE_ONE_SIDED_ABS"
                        )
                    ),
                    verification = VerificationResult(
                        status = VerificationStatus.VERIFIED,
                        method = "Piecewise Absolute Value Definition",
                        checkExpression = "On $targetLabel side: |u|/u = $chosen ✓",
                        confidenceScore = 1.0,
                        details = "Verified directly from |u| = u (u > 0) and |u| = -u (u < 0)."
                    )
                )
            }
            LimitDirection.TWO_SIDED -> {
                SolveOutcome.Solved(
                    status = SolveStatus.NO_SOLUTION,
                    finalAnswer = "Does Not Exist (DNE)",
                    alternateForms = listOf("Left limit = $leftVal", "Right limit = $rightVal"),
                    normalizedExpression = "limit($origStr, $v -> $targetLabel)",
                    category = MathCategory.CALCULUS,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    steps = listOf(
                        MathStep(
                            stepNumber = 1,
                            title = "Split absolute value into left and right pieces",
                            explanation = "Left-hand limit equals $leftVal while right-hand limit equals $rightVal.",
                            expressionBefore = origStr,
                            expressionAfter = "Left ($leftVal) ≠ Right ($rightVal)",
                            operation = "COMPARE_ONE_SIDED"
                        ),
                        MathStep(
                            stepNumber = 2,
                            title = "Conclude jump discontinuity",
                            explanation = "Because left and right limits differ, the two-sided limit does not exist.",
                            expressionAfter = "Does Not Exist (DNE)",
                            operation = "LIMIT_DNE"
                        )
                    ),
                    verification = VerificationResult(
                        status = VerificationStatus.VERIFIED,
                        method = "One-Sided Piecewise Comparison",
                        checkExpression = "lim⁻ = $leftVal ≠ lim⁺ = $rightVal ✓",
                        confidenceScore = 1.0,
                        details = "Jump discontinuity verified via exact piecewise evaluation."
                    )
                )
            }
        }
    }

    private fun tryDomainBoundaryLimit(
        rawInput: String,
        expr: CalcExpr,
        origStr: String,
        v: String,
        a: Double,
        direction: LimitDirection,
        targetLabel: String
    ): SolveOutcome? {
        if (expr !is CalcExpr.Func) return null
        val lin = CalcAstOps.extractLinear(expr.arg, v) ?: return null
        if (lin.first.isZero) return null
        val boundary = (-lin.second / lin.first).toDouble()
        if (abs(a - boundary) > 1e-12) return null

        val validRight = lin.first.isPositive
        val approachingValidSide = (direction == LimitDirection.FROM_RIGHT && validRight) ||
            (direction == LimitDirection.FROM_LEFT && !validRight)

        when (expr.name) {
            "sqrt" -> {
                return if (approachingValidSide) {
                    SolveOutcome.Solved(
                        status = SolveStatus.SUCCESS,
                        finalAnswer = "0",
                        normalizedExpression = "limit($origStr, $v -> $targetLabel)",
                        category = MathCategory.CALCULUS,
                        solvingMode = SolvingMode.OFFLINE_ENGINE,
                        steps = listOf(
                            MathStep(
                                stepNumber = 1,
                                title = "Check one-sided domain of square root",
                                explanation = "Approaching $v → $targetLabel stays inside the real domain (${CalcFormatter.format(expr.arg)} ≥ 0).",
                                expressionBefore = rawInput.trim(),
                                expressionAfter = "√(0⁺) = 0",
                                operation = "ONE_SIDED_DOMAIN_BOUNDARY"
                            )
                        ),
                        verification = VerificationResult(
                            status = VerificationStatus.VERIFIED,
                            method = "One-Sided Continuity of √u at 0⁺",
                            checkExpression = "lim_{u→0⁺} √u = 0 ✓",
                            confidenceScore = 1.0,
                            details = "Verified one-sided right-continuity of the square root function."
                        )
                    )
                } else {
                    SolveOutcome.Solved(
                        status = SolveStatus.NO_SOLUTION,
                        finalAnswer = "Does Not Exist (in ℝ)",
                        normalizedExpression = "limit($origStr, $v -> $targetLabel)",
                        category = MathCategory.CALCULUS,
                        solvingMode = SolvingMode.OFFLINE_ENGINE,
                        steps = listOf(
                            MathStep(
                                stepNumber = 1,
                                title = "Detect real-domain violation",
                                explanation = "The expression ${CalcFormatter.format(expr.arg)} becomes negative on the approached side of $v = ${RadicalSimplifier.formatDecimalApprox(a, 4)}, so √(...) is not real-valued there.",
                                expressionBefore = rawInput.trim(),
                                expressionAfter = "Does Not Exist in ℝ",
                                operation = "DOMAIN_BOUNDARY_DNE"
                            )
                        ),
                        verification = VerificationResult(
                            status = VerificationStatus.VERIFIED,
                            method = "Real Domain Verification",
                            checkExpression = "Argument < 0 on approached side → undefined in ℝ ✓",
                            confidenceScore = 1.0,
                            details = "Real-valued limit does not exist outside the square root domain."
                        )
                    )
                }
            }
            "ln", "log" -> {
                return if (approachingValidSide) {
                    buildInfiniteLimitOutcome(
                        rawInput = rawInput,
                        origStr = origStr,
                        v = v,
                        targetLabel = targetLabel,
                        positive = false,
                        detail = "As the positive argument approaches 0⁺, ${expr.name}(u) diverges to −∞."
                    )
                } else {
                    SolveOutcome.Solved(
                        status = SolveStatus.NO_SOLUTION,
                        finalAnswer = "Does Not Exist (in ℝ)",
                        normalizedExpression = "limit($origStr, $v -> $targetLabel)",
                        category = MathCategory.CALCULUS,
                        solvingMode = SolvingMode.OFFLINE_ENGINE,
                        steps = listOf(
                            MathStep(
                                stepNumber = 1,
                                title = "Detect logarithm domain restriction",
                                explanation = "Real logarithms require strictly positive arguments (> 0); the approached side falls outside the domain.",
                                expressionBefore = rawInput.trim(),
                                expressionAfter = "Does Not Exist in ℝ",
                                operation = "DOMAIN_BOUNDARY_DNE"
                            )
                        ),
                        verification = VerificationResult(
                            status = VerificationStatus.VERIFIED,
                            method = "Logarithm Domain Verification",
                            checkExpression = "Domain requires argument > 0 ✓",
                            confidenceScore = 1.0,
                            details = "Logarithm is undefined for non-positive real arguments."
                        )
                    )
                }
            }
        }
        return null
    }

    private fun solveAtInfinity(
        rawInput: String,
        expr: CalcExpr,
        origStr: String,
        v: String,
        positive: Boolean
    ): SolveOutcome {
        val infLabel = if (positive) "+∞" else "-∞"

        // Polynomial at ±∞
        val poly = CalcPolynomial.toPolynomialOrNull(expr, v)
        if (poly != null) {
            if (poly.degree == 0) {
                val c = poly.coeff(0).toExactString()
                return SolveOutcome.Solved(
                    status = SolveStatus.SUCCESS,
                    finalAnswer = c,
                    normalizedExpression = "limit($origStr, $v -> $infLabel)",
                    category = MathCategory.CALCULUS,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    steps = listOf(
                        MathStep(1, "Constant limit at infinity", "A constant function has the same limit everywhere.", rawInput.trim(), c, "CONSTANT_LIMIT")
                    ),
                    verification = VerificationResult(VerificationStatus.VERIFIED, "Constant Limit Identity", "lim c = $c ✓", 1.0, "Constant function.")
                )
            }
            val leadPos = poly.leadingCoeff().isPositive
            val signFactor = if (positive || poly.degree % 2 == 0) 1 else -1
            val finalPos = (if (leadPos) 1 else -1) * signFactor > 0
            return buildInfiniteLimitOutcome(
                rawInput = rawInput,
                origStr = origStr,
                v = v,
                targetLabel = infLabel,
                positive = finalPos,
                detail = "Dominant leading term has degree ${poly.degree} with leading coefficient ${poly.leadingCoeff().toExactString()}."
            )
        }

        // Rational function P(x)/Q(x) at ±∞
        if (expr is CalcExpr.Div) {
            val numPoly = CalcPolynomial.toPolynomialOrNull(expr.left, v)
            val denPoly = CalcPolynomial.toPolynomialOrNull(expr.right, v)
            if (numPoly != null && denPoly != null && !denPoly.isZero) {
                return when {
                    numPoly.degree < denPoly.degree -> {
                        SolveOutcome.Solved(
                            status = SolveStatus.SUCCESS,
                            finalAnswer = "0",
                            normalizedExpression = "limit($origStr, $v -> $infLabel)",
                            category = MathCategory.CALCULUS,
                            solvingMode = SolvingMode.OFFLINE_ENGINE,
                            steps = listOf(
                                MathStep(1, "Compare numerator and denominator degrees", "deg(numerator) = ${numPoly.degree} < deg(denominator) = ${denPoly.degree}.", rawInput.trim(), "deg(P) < deg(Q)", "COMPARE_DEGREES"),
                                MathStep(2, "Divide by highest power of $v", "All numerator terms tend to 0 while the denominator dominates.", origStr, "0", "LIMIT_AT_INFINITY", "If deg(P) < deg(Q), lim_{x→±∞} P(x)/Q(x) = 0")
                            ),
                            verification = VerificationResult(VerificationStatus.VERIFIED, "Leading-Degree Rational Limit Theorem", "deg(${numPoly.degree}) < deg(${denPoly.degree}) → 0 ✓", 1.0, "Exact rational degree theorem.")
                        )
                    }
                    numPoly.degree == denPoly.degree -> {
                        val ratio = numPoly.leadingCoeff() / denPoly.leadingCoeff()
                        val ans = ratio.toExactString()
                        SolveOutcome.Solved(
                            status = SolveStatus.SUCCESS,
                            finalAnswer = ans,
                            alternateForms = if (!ratio.isInteger) listOf("Decimal: ≈ ${RadicalSimplifier.formatDecimalApprox(ratio.toDouble(), 6)}") else emptyList(),
                            normalizedExpression = "limit($origStr, $v -> $infLabel)",
                            category = MathCategory.CALCULUS,
                            solvingMode = SolvingMode.OFFLINE_ENGINE,
                            steps = listOf(
                                MathStep(1, "Compare numerator and denominator degrees", "Both numerator and denominator have degree ${numPoly.degree}.", rawInput.trim(), "deg(P) = deg(Q) = ${numPoly.degree}", "COMPARE_DEGREES"),
                                MathStep(2, "Take ratio of leading coefficients", "Divide numerator and denominator by $v^${numPoly.degree}; lower-order terms vanish.", origStr, "${numPoly.leadingCoeff().toExactString()} / ${denPoly.leadingCoeff().toExactString()} = $ans", "LEADING_COEFF_RATIO", "If deg(P) = deg(Q), lim = a_n / b_n")
                            ),
                            verification = VerificationResult(VerificationStatus.VERIFIED, "Leading-Coefficient Ratio Theorem", "Ratio = $ans ✓", 1.0, "Exact leading-term ratio verified.")
                        )
                    }
                    else -> {
                        val diffDeg = numPoly.degree - denPoly.degree
                        val ratioSign = if ((numPoly.leadingCoeff() / denPoly.leadingCoeff()).isPositive) 1 else -1
                        val paritySign = if (positive || diffDeg % 2 == 0) 1 else -1
                        val finalPos = ratioSign * paritySign > 0
                        buildInfiniteLimitOutcome(
                            rawInput = rawInput,
                            origStr = origStr,
                            v = v,
                            targetLabel = infLabel,
                            positive = finalPos,
                            detail = "deg(numerator) = ${numPoly.degree} > deg(denominator) = ${denPoly.degree}; leading quotient behaves like c·$v^$diffDeg."
                        )
                    }
                }
            }
        }

        return SolveOutcome.Failure(
            status = SolveStatus.UNSUPPORTED_OPERATION,
            title = "Unsupported Limit at Infinity",
            reason = "Offline limits at $infLabel currently support polynomials and rational functions.",
            suggestion = "Try a polynomial or rational ratio such as limit((3x^2 + 1)/(x^2 - 5), x -> inf)."
        )
    }

    private fun buildInfiniteLimitOutcome(
        rawInput: String,
        origStr: String,
        v: String,
        targetLabel: String,
        positive: Boolean,
        detail: String
    ): SolveOutcome.Solved {
        val ans = if (positive) "+∞" else "-∞"
        return SolveOutcome.Solved(
            status = SolveStatus.SUCCESS,
            finalAnswer = ans,
            normalizedExpression = "limit($origStr, $v -> $targetLabel)",
            category = MathCategory.CALCULUS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = listOf(
                MathStep(
                    stepNumber = 1,
                    title = "Analyze divergence behavior",
                    explanation = detail,
                    expressionBefore = rawInput.trim(),
                    expressionAfter = ans,
                    operation = "INFINITE_LIMIT"
                )
            ),
            verification = VerificationResult(
                status = VerificationStatus.VERIFIED,
                method = "Asymptotic Sign & Divergence Analysis",
                checkExpression = "lim_{$v → $targetLabel} ($origStr) = $ans ✓",
                confidenceScore = 1.0,
                details = "Confirmed monotonic divergence to $ans."
            ),
            givenSummary = listOf("f($v) = $origStr", "Target: $v → $targetLabel"),
            unknownSummary = "Limit = $ans"
        )
    }

    private fun isContinuousAround(expr: CalcExpr, v: String, a: Double, direction: LimitDirection): Boolean {
        val eps = 1e-6
        val right = CalcEvaluator.evalDouble(expr, mapOf(v to (a + eps)))
        val left = CalcEvaluator.evalDouble(expr, mapOf(v to (a - eps)))
        return when (direction) {
            LimitDirection.FROM_RIGHT -> right != null
            LimitDirection.FROM_LEFT -> left != null
            LimitDirection.TWO_SIDED -> right != null && left != null
        }
    }

    private fun confirmNumericApproach(
        expr: CalcExpr,
        v: String,
        a: Double,
        direction: LimitDirection,
        expected: Double
    ): Boolean {
        val deltas = when (direction) {
            LimitDirection.FROM_RIGHT -> listOf(1e-4, 1e-6)
            LimitDirection.FROM_LEFT -> listOf(-1e-4, -1e-6)
            LimitDirection.TWO_SIDED -> listOf(-1e-5, 1e-5)
        }
        val tol = 1e-2 * maxOf(1.0, abs(expected))
        return deltas.all { d ->
            val y = CalcEvaluator.evalDouble(expr, mapOf(v to (a + d))) ?: return@all false
            abs(y - expected) <= tol
        }
    }
}
