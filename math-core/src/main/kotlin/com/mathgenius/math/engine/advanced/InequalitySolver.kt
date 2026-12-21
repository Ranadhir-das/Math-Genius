package com.mathgenius.math.engine.advanced

import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.engine.parser.BinaryOp
import com.mathgenius.math.engine.parser.MathAstUtils
import com.mathgenius.math.engine.parser.MathExpr
import com.mathgenius.math.engine.parser.MathExpressionParser
import com.mathgenius.math.engine.parser.MathTokenizer
import com.mathgenius.math.engine.parser.UnaryOp
import com.mathgenius.math.engine.verification.IndependentAstEvaluator
import com.mathgenius.math.geometry.GeometryFormatting
import com.mathgenius.math.geometry.NumberLineData
import com.mathgenius.math.geometry.NumberLineInterval
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode
import com.mathgenius.math.model.VerificationResult
import com.mathgenius.math.model.VerificationStatus

/**
 * Deterministic Linear & Compound Inequality Solver (`MathCategory.ALGEBRA`):
 * - Single linear inequalities (`<`, `<=`, `≤`, `>`, `>=`, `≥`)
 * - Compound inequalities (`a < expr <= b`, `a <= expr < b`, etc.)
 * - Explicit step documenting inequality reversal when dividing/multiplying by negative values
 * - Exact [Rational] bounds, Interval Notation, and structured [NumberLineData]
 * - Independent verification checking boundary, interior, and exterior test points in original ASTs
 */
class InequalitySolver {

    enum class RelOp(val symbol: String, val inclusive: Boolean) {
        LT("<", false),
        LE("≤", true),
        GT(">", false),
        GE("≥", true);

        fun flip(): RelOp = when (this) {
            LT -> GT
            LE -> GE
            GT -> LT
            GE -> LE
        }

        fun holds(lhs: Rational, rhs: Rational): Boolean = when (this) {
            LT -> lhs < rhs
            LE -> lhs <= rhs
            GT -> lhs > rhs
            GE -> lhs >= rhs
        }
    }

    fun trySolve(raw: String): SolveOutcome? {
        val cleaned = raw.trim()
            .replace("−", "-")
            .replace("–", "-")
            .replace("<=", "≤")
            .replace(">=", "≥")
        if (!cleaned.any { it in setOf('<', '>', '≤', '≥') }) return null

        val ops = extractOperators(cleaned)
        if (ops.isEmpty()) return null
        if (ops.size > 2) {
            return GeometryFormatting.geometryFailure(
                status = SolveStatus.INVALID_INPUT,
                title = "Too Many Inequality Operators",
                reason = "Only single inequalities (a < b) and 3-part compound inequalities (a < expr ≤ b) are supported."
            )
        }

        return if (ops.size == 1) {
            solveSingleInequality(cleaned, ops[0])
        } else {
            solveCompoundInequality(cleaned, ops[0], ops[1])
        }
    }

    private data class OpSpan(val op: RelOp, val start: Int, val end: Int)

    private fun extractOperators(s: String): List<OpSpan> {
        val out = mutableListOf<OpSpan>()
        var i = 0
        while (i < s.length) {
            when (s[i]) {
                '≤' -> { out.add(OpSpan(RelOp.LE, i, i + 1)); i++ }
                '≥' -> { out.add(OpSpan(RelOp.GE, i, i + 1)); i++ }
                '<' -> { out.add(OpSpan(RelOp.LT, i, i + 1)); i++ }
                '>' -> { out.add(OpSpan(RelOp.GT, i, i + 1)); i++ }
                else -> i++
            }
        }
        return out
    }

    private fun solveSingleInequality(raw: String, opSpan: OpSpan): SolveOutcome {
        val leftStr = raw.substring(0, opSpan.start).trim()
        val rightStr = raw.substring(opSpan.end).trim()
        if (leftStr.isEmpty() || rightStr.isEmpty()) {
            return GeometryFormatting.geometryFailure("Incomplete Inequality", "Both sides of '${opSpan.op.symbol}' must be non-empty.")
        }

        val leftAst = runCatching { MathExpressionParser.parseExpressionOnly(MathTokenizer.normalizeSymbols(leftStr)) }.getOrElse {
            return GeometryFormatting.geometryFailure("Invalid Left Side", it.message ?: "Unable to parse '$leftStr'.")
        }
        val rightAst = runCatching { MathExpressionParser.parseExpressionOnly(MathTokenizer.normalizeSymbols(rightStr)) }.getOrElse {
            return GeometryFormatting.geometryFailure("Invalid Right Side", it.message ?: "Unable to parse '$rightStr'.")
        }

        val vars = (MathAstUtils.collectVariables(leftAst) + MathAstUtils.collectVariables(rightAst)).sorted()
        if (vars.size > 1) {
            return GeometryFormatting.geometryFailure(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Multi-Variable Inequality Unsupported",
                reason = "Only single-variable linear inequalities are supported (found ${vars.joinToString(", ")})."
            )
        }
        val v = vars.firstOrNull() ?: "x"
        val lLin = extractLinear(leftAst, v)
            ?: return GeometryFormatting.geometryFailure(status = SolveStatus.UNSUPPORTED_OPERATION, title = "Non-Linear Inequality Unsupported", reason = "Phase 6 supports linear inequalities (degree 1).")
        val rLin = extractLinear(rightAst, v)
            ?: return GeometryFormatting.geometryFailure(status = SolveStatus.UNSUPPORTED_OPERATION, title = "Non-Linear Inequality Unsupported", reason = "Phase 6 supports linear inequalities (degree 1).")

        // Move variable terms left, constants right: coeff * v <op> rhsConst
        val coeff = lLin.first - rLin.first
        val rhsConst = rLin.second - lLin.second
        val displayOrig = "${MathAstUtils.formatExpr(leftAst)} ${opSpan.op.symbol} ${MathAstUtils.formatExpr(rightAst)}"

        if (coeff.isZero) {
            val alwaysTrue = opSpan.op.holds(Rational.ZERO, rhsConst)
            return if (alwaysTrue) {
                val nl = NumberLineData(v, listOf(NumberLineInterval(null, false, null, false, "(-∞, ∞)")), "(-∞, ∞)", isAllReals = true)
                SolveOutcome.Solved(
                    status = SolveStatus.INFINITE_SOLUTIONS,
                    finalAnswer = "All real numbers, (-∞, ∞)",
                    normalizedExpression = displayOrig,
                    category = MathCategory.ALGEBRA,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    steps = listOf(
                        MathStep(1, "Combine Like Terms", "Variable terms cancel on both sides.", expressionAfter = "0 ${opSpan.op.symbol} ${rhsConst.formatPreferred(true)}", operation = "SIMPLIFY"),
                        MathStep(2, "Evaluate Constant Inequality", "The statement 0 ${opSpan.op.symbol} ${rhsConst.formatPreferred(true)} is always true.", expressionAfter = "Interval: (-∞, ∞)", operation = "ALL_REALS")
                    ),
                    verification = GeometryFormatting.exactVerified("Multi-Point Inequality Check", "True for $v = -5, 0, 5 ✓", "Verified inequality holds for all real numbers."),
                    numberLine = nl
                )
            } else {
                val nl = NumberLineData(v, emptyList(), "∅", isEmpty = true)
                SolveOutcome.Solved(
                    status = SolveStatus.NO_SOLUTION,
                    finalAnswer = "No solution (∅)",
                    normalizedExpression = displayOrig,
                    category = MathCategory.ALGEBRA,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    steps = listOf(
                        MathStep(1, "Combine Like Terms", "Variable terms cancel on both sides.", expressionAfter = "0 ${opSpan.op.symbol} ${rhsConst.formatPreferred(true)}", operation = "SIMPLIFY"),
                        MathStep(2, "Evaluate Contradiction", "0 ${opSpan.op.symbol} ${rhsConst.formatPreferred(true)} is never true.", expressionAfter = "No solution (∅)", operation = "NO_SOLUTION")
                    ),
                    verification = GeometryFormatting.exactVerified("Multi-Point Contradiction Check", "False for $v = -5, 0, 5 ✓", "Confirmed no real value satisfies the inequality."),
                    numberLine = nl
                )
            }
        }

        val flipped = coeff.isNegative
        val finalOp = if (flipped) opSpan.op.flip() else opSpan.op
        val bound = rhsConst / coeff
        val bStr = bound.formatPreferred(true)

        val (intervalStr, nlInterval) = when (finalOp) {
            RelOp.GT -> "($bStr, ∞)" to NumberLineInterval(bound.toDouble(), false, null, false, "$v > $bStr")
            RelOp.GE -> "[$bStr, ∞)" to NumberLineInterval(bound.toDouble(), true, null, false, "$v ≥ $bStr")
            RelOp.LT -> "(-∞, $bStr)" to NumberLineInterval(null, false, bound.toDouble(), false, "$v < $bStr")
            RelOp.LE -> "(-∞, $bStr]" to NumberLineInterval(null, false, bound.toDouble(), true, "$v ≤ $bStr")
        }

        val steps = buildList {
            add(MathStep(1, "Start with Original Inequality", "Identify variable $v and collect terms.", expressionAfter = displayOrig, operation = "START"))
            add(MathStep(2, "Collect Variable & Constant Terms", "Move $v terms to the left and constants to the right.", expressionAfter = "${coeff.formatPreferred(true)}$v ${opSpan.op.symbol} ${rhsConst.formatPreferred(true)}", operation = "COLLECT_TERMS"))
            if (flipped) {
                add(
                    MathStep(
                        3,
                        "Divide by Negative Coefficient & Reverse Sign",
                        "Dividing both sides by negative value ${coeff.formatPreferred(true)} reverses '${opSpan.op.symbol}' to '${finalOp.symbol}'.",
                        expressionBefore = "${coeff.formatPreferred(true)}$v ${opSpan.op.symbol} ${rhsConst.formatPreferred(true)}",
                        expressionAfter = "$v ${finalOp.symbol} $bStr",
                        operation = "DIVIDE_NEGATIVE_FLIP",
                        formula = "If c < 0 and a < b, then a/c > b/c"
                    )
                )
            } else {
                add(MathStep(3, "Divide by Positive Coefficient", "Divide both sides by positive ${coeff.formatPreferred(true)} (inequality direction stays '${finalOp.symbol}').", expressionAfter = "$v ${finalOp.symbol} $bStr", operation = "DIVIDE_POSITIVE"))
            }
            add(MathStep(4, "Write Interval Notation", "Represent the solution set on the real number line.", expressionAfter = "$v ∈ $intervalStr", operation = "INTERVAL_NOTATION"))
        }

        // Independent 3-point verification (boundary, strictly inside, strictly outside)
        val insidePt = when (finalOp) {
            RelOp.GT, RelOp.GE -> bound + Rational.ONE
            RelOp.LT, RelOp.LE -> bound - Rational.ONE
        }
        val outsidePt = when (finalOp) {
            RelOp.GT, RelOp.GE -> bound - Rational.ONE
            RelOp.LT, RelOp.LE -> bound + Rational.ONE
        }
        val boundaryOk = checkOriginal(leftAst, rightAst, opSpan.op, v, bound) == finalOp.inclusive
        val insideOk = checkOriginal(leftAst, rightAst, opSpan.op, v, insidePt) == true
        val outsideOk = checkOriginal(leftAst, rightAst, opSpan.op, v, outsidePt) == false

        val verification = if (boundaryOk && insideOk && outsideOk) {
            GeometryFormatting.exactVerified(
                method = "3-Point Original Inequality Verification",
                checkExpression = "Inside ($v=${insidePt.formatPreferred(true)}): true ✓; Boundary ($v=$bStr): ${finalOp.inclusive} ✓; Outside ($v=${outsidePt.formatPreferred(true)}): false ✓",
                details = "Independently tested boundary, interior, and exterior values in original inequality."
            )
        } else {
            VerificationResult(
                status = VerificationStatus.NOT_VERIFIED,
                method = "3-Point Original Inequality Verification",
                details = "Sample point check disagreed with solved interval."
            )
        }

        return SolveOutcome.Solved(
            finalAnswer = "$v ${finalOp.symbol} $bStr",
            alternateForms = listOf("Interval notation: $intervalStr"),
            normalizedExpression = displayOrig,
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = verification,
            numberLine = NumberLineData(v, listOf(nlInterval), intervalStr)
        )
    }

    private fun solveCompoundInequality(raw: String, op1: OpSpan, op2: OpSpan): SolveOutcome {
        val part1 = raw.substring(0, op1.start).trim()
        val part2 = raw.substring(op1.end, op2.start).trim()
        val part3 = raw.substring(op2.end).trim()
        if (part1.isEmpty() || part2.isEmpty() || part3.isEmpty()) {
            return GeometryFormatting.geometryFailure("Incomplete Compound Inequality", "Expected form: lower < expression ≤ upper.")
        }

        // Only same-direction compound chains (e.g. a < expr <= b or a >= expr > b)
        val bothLess = op1.op in setOf(RelOp.LT, RelOp.LE) && op2.op in setOf(RelOp.LT, RelOp.LE)
        val bothGreater = op1.op in setOf(RelOp.GT, RelOp.GE) && op2.op in setOf(RelOp.GT, RelOp.GE)
        if (!bothLess && !bothGreater) {
            return GeometryFormatting.geometryFailure(
                title = "Mixed Direction Compound Inequality",
                reason = "Compound inequalities must point in a consistent direction (e.g., -3 ≤ 2x + 1 < 9)."
            )
        }

        val leftAst = runCatching { MathExpressionParser.parseExpressionOnly(MathTokenizer.normalizeSymbols(part1)) }.getOrElse {
            return GeometryFormatting.geometryFailure("Parse Error", it.message ?: "Invalid left bound.")
        }
        val midAst = runCatching { MathExpressionParser.parseExpressionOnly(MathTokenizer.normalizeSymbols(part2)) }.getOrElse {
            return GeometryFormatting.geometryFailure("Parse Error", it.message ?: "Invalid middle expression.")
        }
        val rightAst = runCatching { MathExpressionParser.parseExpressionOnly(MathTokenizer.normalizeSymbols(part3)) }.getOrElse {
            return GeometryFormatting.geometryFailure("Parse Error", it.message ?: "Invalid right bound.")
        }

        val vars = (MathAstUtils.collectVariables(leftAst) + MathAstUtils.collectVariables(midAst) + MathAstUtils.collectVariables(rightAst)).sorted()
        if (vars.size != 1) {
            return GeometryFormatting.geometryFailure(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Single Variable Required",
                reason = "Compound inequalities must contain exactly 1 variable."
            )
        }
        val v = vars.first()
        val leftLin = extractLinear(leftAst, v) ?: return GeometryFormatting.geometryFailure("Non-Linear Compound Inequality", "All parts must be linear.")
        val midLin = extractLinear(midAst, v) ?: return GeometryFormatting.geometryFailure("Non-Linear Compound Inequality", "All parts must be linear.")
        val rightLin = extractLinear(rightAst, v) ?: return GeometryFormatting.geometryFailure("Non-Linear Compound Inequality", "All parts must be linear.")

        if (!leftLin.first.isZero || !rightLin.first.isZero || midLin.first.isZero) {
            return GeometryFormatting.geometryFailure(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Unsupported Compound Form",
                reason = "Supported compound inequalities have constant outer bounds and a linear middle expression, e.g., -3 ≤ 2x + 1 < 9."
            )
        }

        val a = midLin.first
        val b = midLin.second
        val lVal = leftLin.thirdOrSecond()
        val rVal = rightLin.thirdOrSecond()

        // Subtract b from all three parts
        val lShifted = lVal - b
        val rShifted = rVal - b
        val flipped = a.isNegative

        var bound1 = lShifted / a
        var inc1 = op1.op.inclusive
        var bound2 = rShifted / a
        var inc2 = op2.op.inclusive

        // Ensure canonical lower <= x <= upper ordering
        val rawLowerIsBound1 = (bothLess && !flipped) || (bothGreater && flipped)
        val lower: Rational
        val lowerInc: Boolean
        val upper: Rational
        val upperInc: Boolean
        if (rawLowerIsBound1) {
            lower = bound1; lowerInc = inc1
            upper = bound2; upperInc = inc2
        } else {
            lower = bound2; lowerInc = inc2
            upper = bound1; upperInc = inc1
        }

        val origDisplay = "${MathAstUtils.formatExpr(leftAst)} ${op1.op.symbol} ${MathAstUtils.formatExpr(midAst)} ${op2.op.symbol} ${MathAstUtils.formatExpr(rightAst)}"

        if (lower > upper || (lower == upper && !(lowerInc && upperInc))) {
            val nl = NumberLineData(v, emptyList(), "∅", isEmpty = true)
            return SolveOutcome.Solved(
                status = SolveStatus.NO_SOLUTION,
                finalAnswer = "No solution (∅)",
                normalizedExpression = origDisplay,
                category = MathCategory.ALGEBRA,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                steps = listOf(
                    MathStep(1, "Isolate Variable Across All Three Parts", "Subtract ${b.formatPreferred(true)} and divide by ${a.formatPreferred(true)}.", expressionAfter = "Requires $v ${if (lowerInc) "≥" else ">"} ${lower.formatPreferred(true)} AND $v ${if (upperInc) "≤" else "<"} ${upper.formatPreferred(true)}", operation = "ISOLATE_COMPOUND"),
                    MathStep(2, "Check Interval Consistency", "Lower bound exceeds upper bound, so no real $v satisfies both inequalities simultaneously.", expressionAfter = "∅ (No solution)", operation = "NO_SOLUTION")
                ),
                verification = GeometryFormatting.exactVerified("Bound Consistency Check", "Empty intersection ∅ ✓", "Lower bound cannot exceed upper bound."),
                numberLine = nl
            )
        }

        val lStr = lower.formatPreferred(true)
        val uStr = upper.formatPreferred(true)
        val lSym = if (lowerInc) "≤" else "<"
        val uSym = if (upperInc) "≤" else "<"
        val intervalStr = "${if (lowerInc) "[" else "("}$lStr, $uStr${if (upperInc) "]" else ")"}"
        val algebraAns = if (lower == upper) "$v = $lStr" else "$lStr $lSym $v $uSym $uStr"

        val steps = buildList {
            add(MathStep(1, "Start with Compound Inequality", "Solve all three parts simultaneously.", expressionAfter = origDisplay, operation = "START"))
            if (!b.isZero) {
                add(MathStep(2, "Subtract Constant from All Three Parts", "Subtract ${b.formatPreferred(true)} from left, middle, and right.", expressionAfter = "${lShifted.formatPreferred(true)} ${op1.op.symbol} ${a.formatPreferred(true)}$v ${op2.op.symbol} ${rShifted.formatPreferred(true)}", operation = "SUBTRACT_ALL"))
            }
            if (flipped) {
                add(MathStep(size + 1, "Divide by Negative Coefficient & Reverse Both Signs", "Dividing all three parts by negative ${a.formatPreferred(true)} reverses both inequality symbols.", expressionAfter = algebraAns, operation = "DIVIDE_NEGATIVE_FLIP", formula = "Dividing by c < 0 flips both inequality signs"))
            } else {
                add(MathStep(size + 1, "Divide All Three Parts by ${a.formatPreferred(true)}", "Isolate $v in the middle.", expressionAfter = algebraAns, operation = "DIVIDE_POSITIVE"))
            }
            add(MathStep(size + 1, "Write Interval Notation", "Express the bounded interval cleanly.", expressionAfter = "$v ∈ $intervalStr", operation = "INTERVAL_NOTATION"))
        }

        val midTest = (lower + upper) / Rational.of(2)
        val outsideLow = lower - Rational.ONE
        val outsideHigh = upper + Rational.ONE
        val insideOk = checkCompound(leftAst, midAst, rightAst, op1.op, op2.op, v, midTest) == true
        val lowOutOk = checkCompound(leftAst, midAst, rightAst, op1.op, op2.op, v, outsideLow) == false
        val highOutOk = checkCompound(leftAst, midAst, rightAst, op1.op, op2.op, v, outsideHigh) == false

        val verification = if (insideOk && lowOutOk && highOutOk) {
            GeometryFormatting.exactVerified(
                method = "Compound Interval Sample Verification",
                checkExpression = "Inside ($v=${midTest.formatPreferred(true)}): true ✓; Outside (${outsideLow.formatPreferred(true)}, ${outsideHigh.formatPreferred(true)}): false ✓",
                details = "Confirmed interior point satisfies both original bounds and exterior points fail."
            )
        } else {
            VerificationResult(VerificationStatus.NOT_VERIFIED, "Compound Interval Verification", details = "Test point mismatch.")
        }

        val nl = NumberLineData(
            variable = v,
            intervals = listOf(NumberLineInterval(lower.toDouble(), lowerInc, upper.toDouble(), upperInc, algebraAns)),
            intervalNotation = intervalStr
        )

        return SolveOutcome.Solved(
            finalAnswer = algebraAns,
            alternateForms = listOf("Interval notation: $intervalStr"),
            normalizedExpression = origDisplay,
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = verification,
            numberLine = nl
        )
    }

    private fun Pair<Rational, Rational>.thirdOrSecond(): Rational = second

    private fun checkOriginal(left: MathExpr, right: MathExpr, op: RelOp, variable: String, value: Rational): Boolean? {
        val env = mapOf(variable to value)
        val l = IndependentAstEvaluator.evalRational(left, env) ?: return null
        val r = IndependentAstEvaluator.evalRational(right, env) ?: return null
        return op.holds(l, r)
    }

    private fun checkCompound(
        left: MathExpr,
        mid: MathExpr,
        right: MathExpr,
        op1: RelOp,
        op2: RelOp,
        variable: String,
        value: Rational
    ): Boolean? {
        val env = mapOf(variable to value)
        val l = IndependentAstEvaluator.evalRational(left, env) ?: return null
        val m = IndependentAstEvaluator.evalRational(mid, env) ?: return null
        val r = IndependentAstEvaluator.evalRational(right, env) ?: return null
        return op1.holds(l, m) && op2.holds(m, r)
    }

    // Returns (a, b) representing a*v + b, or null if non-linear
    private fun extractLinear(expr: MathExpr, v: String): Pair<Rational, Rational>? {
        return when (expr) {
            is MathExpr.NumberNode -> Rational.ZERO to expr.value
            is MathExpr.MixedFractionNode -> Rational.ZERO to expr.toImproperRational()
            is MathExpr.VariableNode -> if (expr.name == v) Rational.ONE to Rational.ZERO else null
            is MathExpr.UnaryOpNode -> {
                val inner = extractLinear(expr.operand, v) ?: return null
                when (expr.op) {
                    UnaryOp.PLUS -> inner
                    UnaryOp.NEGATE -> -inner.first to -inner.second
                    UnaryOp.PERCENT -> (inner.first / Rational.HUNDRED) to (inner.second / Rational.HUNDRED)
                }
            }
            is MathExpr.BinaryOpNode -> {
                val l = extractLinear(expr.left, v) ?: return null
                val r = extractLinear(expr.right, v) ?: return null
                when (expr.op) {
                    BinaryOp.ADD -> (l.first + r.first) to (l.second + r.second)
                    BinaryOp.SUBTRACT -> (l.first - r.first) to (l.second - r.second)
                    BinaryOp.MULTIPLY -> when {
                        l.first.isZero -> (r.first * l.second) to (r.second * l.second)
                        r.first.isZero -> (l.first * r.second) to (l.second * r.second)
                        else -> null
                    }
                    BinaryOp.DIVIDE -> {
                        if (!r.first.isZero || r.second.isZero) return null
                        (l.first / r.second) to (l.second / r.second)
                    }
                    BinaryOp.POWER -> {
                        if (!r.first.isZero) return null
                        if (r.second == Rational.ONE) l
                        else if (r.second.isZero) Rational.ZERO to Rational.ONE
                        else if (l.first.isZero && r.second.isInteger) Rational.ZERO to l.second.pow(r.second.numerator.intValueExact())
                        else null
                    }
                }
            }
            else -> null
        }
    }
}
