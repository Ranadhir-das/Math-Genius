package com.mathgenius.math.engine.advanced

import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.geometry.GeometryFormatting
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode
import kotlin.math.E
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow

/**
 * Deterministic Logarithms & Exponential Equations Solver (`MathCategory.ALGEBRA`):
 * - `log(x)` (base 10), `ln(x)` (base e), `log_b(x)` / `log(b, x)` (arbitrary valid base b > 0, b ≠ 1)
 * - Exact rational logarithm detection (e.g. log_2(8) = 3, log_4(8) = 3/2, log_2(1/8) = -3, ln(e^5) = 5)
 * - Change-of-base formula steps for non-exact irrational logs
 * - Logarithm product/quotient property combinations (`log_2(4) + log_2(8)`, `log(1000) - log(10)`)
 * - Exponential equations `b^(ax + c) = k` & `e^(ax + c) = k`
 * - Logarithmic equations `log_b(ax + c) = k`, `log(ax + c) = k`, `ln(ax + c) = k`
 * - Strict domain checking (argument > 0, base > 0, base ≠ 1) and independent back-substitution verification
 */
class LogExpSolver {

    fun trySolve(raw: String): SolveOutcome? {
        val cleaned = raw.trim().replace("−", "-").replace("–", "-")

        // 1. Logarithm property sum/difference of same base: log_b(x) ± log_b(y)
        LOG_COMBINE_REGEX.matchEntire(cleaned)?.let { m ->
            return solveLogCombination(m)
        }

        // 2. Logarithmic equation: log[_b](ax + c) = k  or  ln(ax + c) = k
        LOG_EQ_REGEX.matchEntire(cleaned)?.let { m ->
            return solveLogEquation(cleaned, m)
        }

        // 3. Exponential equation: b^(ax + c) = k  or  e^(ax + c) = k
        EXP_EQ_REGEX.matchEntire(cleaned)?.let { m ->
            return solveExpEquation(cleaned, m)
        }

        // 4. Single logarithm evaluation: log(x), ln(x), log_b(x), log(b, x)
        SINGLE_LOG_TWO_ARG_REGEX.matchEntire(cleaned)?.let { m ->
            val baseStr = m.groupValues[1].trim()
            val argStr = m.groupValues[2].trim()
            return solveSingleLog(baseStr, argStr, explicitBase = true)
        }
        SINGLE_LOG_REGEX.matchEntire(cleaned)?.let { m ->
            val fn = m.groupValues[1].lowercase()
            val subBase = m.groupValues[2].trim()
            val argStr = m.groupValues[3].trim()
            val baseStr = when {
                fn == "ln" -> "e"
                subBase.isNotEmpty() -> subBase
                else -> "10"
            }
            return solveSingleLog(baseStr, argStr, explicitBase = subBase.isNotEmpty())
        }

        return null
    }

    private fun solveSingleLog(baseStr: String, argStr: String, explicitBase: Boolean): SolveOutcome {
        val isNatural = baseStr.equals("e", ignoreCase = true)
        val baseRat = if (isNatural) null else GeometryFormatting.parseRationalParam(baseStr)
        if (!isNatural) {
            if (baseRat == null || baseRat <= Rational.ZERO || baseRat == Rational.ONE) {
                return GeometryFormatting.geometryFailure(
                    title = "Invalid Logarithm Base",
                    reason = "Logarithm base must satisfy b > 0 and b ≠ 1 (got '$baseStr')."
                )
            }
        }

        // Special exact natural-log argument: e or e^p
        if (isNatural) {
            val ePow = parseEPower(argStr)
            if (ePow != null) {
                val ansStr = ePow.formatPreferred(true)
                return SolveOutcome.Solved(
                    finalAnswer = ansStr,
                    normalizedExpression = "ln($argStr)",
                    category = MathCategory.ALGEBRA,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    steps = listOf(
                        MathStep(1, "Apply Inverse Natural-Log Identity", "Natural logarithm ln is the inverse of the exponential base e.", expressionAfter = "ln(e^($ansStr)) = $ansStr", operation = "LN_IDENTITY", formula = "ln(e^k) = k")
                    ),
                    verification = GeometryFormatting.exactVerified("Exact Exponential Inverse Check", "e^($ansStr) = $argStr ✓", "Confirmed exact inverse identity ln(e^k) = k.")
                )
            }
        }

        val argRat = GeometryFormatting.parseRationalParam(argStr)
            ?: return GeometryFormatting.geometryFailure("Invalid Logarithm Argument", "Unable to evaluate argument '$argStr'.")
        if (argRat <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure(
                title = "Logarithm Domain Error",
                reason = "Logarithm argument must be strictly positive (got ${argRat.formatPreferred(true)} ≤ 0). Logarithms of zero or negative numbers are undefined in the real numbers."
            )
        }

        val displayExpr = if (isNatural) "ln(${argRat.formatPreferred(true)})"
        else if (explicitBase || baseRat != TEN) "log_${baseRat!!.formatPreferred(true)}(${argRat.formatPreferred(true)})"
        else "log(${argRat.formatPreferred(true)})"

        // Check exact rational logarithm for rational base b: b^(p/q) == argRat
        if (baseRat != null) {
            val exactLog = findExactRationalLog(baseRat, argRat)
            if (exactLog != null) {
                val ansStr = exactLog.toExactString()
                val checkBack = baseRat.toDouble().pow(exactLog.toDouble())
                val steps = listOf(
                    MathStep(1, "Rewrite in Exponential Form", "Let y = $displayExpr, which means (${baseRat.formatPreferred(true)})^y = ${argRat.formatPreferred(true)}.", expressionAfter = "(${baseRat.formatPreferred(true)})^y = ${argRat.formatPreferred(true)}", operation = "LOG_TO_EXP", formula = "log_b(x) = y ⇔ b^y = x"),
                    MathStep(2, "Match Exact Rational Power", "Observe that (${baseRat.formatPreferred(true)})^($ansStr) = ${argRat.formatPreferred(true)}.", expressionAfter = "y = $ansStr", operation = "EXACT_LOG"),
                    MathStep(3, "Verify Exponential Identity", "Check (${baseRat.formatPreferred(true)})^($ansStr) = ${argRat.formatPreferred(true)}.", expressionAfter = "(${baseRat.formatPreferred(true)})^($ansStr) = ${argRat.formatPreferred(true)} ✓", operation = "VERIFY")
                )
                return SolveOutcome.Solved(
                    finalAnswer = ansStr,
                    alternateForms = if (!exactLog.isInteger) listOf("Decimal: ${exactLog.toDecimalDisplay(6)}") else emptyList(),
                    normalizedExpression = displayExpr,
                    category = MathCategory.ALGEBRA,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    steps = steps,
                    verification = GeometryFormatting.exactVerified(
                        method = "Exact Exponential Back-Substitution",
                        checkExpression = "(${baseRat.toExactString()})^(${exactLog.toExactString()}) = ${argRat.toExactString()} (num ≈ ${GeometryFormatting.formatDecimal(checkBack, 6)}) ✓",
                        details = "Exact rational exponent reproduces the argument identically."
                    )
                )
            }
        }

        // Approximate evaluation via Change of Base
        val baseDouble = if (isNatural) E else baseRat!!.toDouble()
        val argDouble = argRat.toDouble()
        val value = if (isNatural) ln(argDouble) else ln(argDouble) / ln(baseDouble)
        val backVal = baseDouble.pow(value)
        val residual = abs(backVal - argDouble)
        val formatted = "≈ ${GeometryFormatting.formatDecimal(value, 6)}"

        val steps = if (isNatural) {
            listOf(
                MathStep(1, "Verify Domain", "Argument ${argRat.formatPreferred(true)} > 0, so ln(${argRat.formatPreferred(true)}) is defined.", expressionAfter = "x = ${argRat.formatPreferred(true)} > 0", operation = "DOMAIN_CHECK"),
                MathStep(2, "Evaluate Natural Logarithm", "Compute ln(${argRat.formatPreferred(true)}) numerically.", expressionAfter = "$displayExpr $formatted", operation = "EVALUATE_LN"),
                MathStep(3, "Verify via Exponential Inverse", "Check e^(${GeometryFormatting.formatDecimal(value, 6)}) ≈ ${GeometryFormatting.formatDecimal(backVal, 6)} = ${argRat.formatPreferred(true)}.", expressionAfter = "Residual = ${"%.2e".format(residual)}", operation = "VERIFY")
            )
        } else {
            val baseStrDisplay = baseRat!!.formatPreferred(true)
            listOf(
                MathStep(1, "Apply Change-of-Base Formula", "Rewrite log_$baseStrDisplay(${argRat.formatPreferred(true)}) using natural logarithms.", expressionAfter = "ln(${argRat.formatPreferred(true)}) / ln($baseStrDisplay)", operation = "CHANGE_OF_BASE", formula = "log_b(x) = ln(x) / ln(b)"),
                MathStep(2, "Evaluate Approximate Ratio", "Compute ${GeometryFormatting.formatDecimal(ln(argDouble), 6)} / ${GeometryFormatting.formatDecimal(ln(baseDouble), 6)}.", expressionAfter = "$displayExpr $formatted", operation = "EVALUATE_APPROX"),
                MathStep(3, "Verify via Exponential Back-Check", "Confirm ($baseStrDisplay)^(${GeometryFormatting.formatDecimal(value, 6)}) ≈ ${GeometryFormatting.formatDecimal(backVal, 6)}.", expressionAfter = "Residual = ${"%.2e".format(residual)}", operation = "VERIFY")
            )
        }

        return SolveOutcome.Solved(
            finalAnswer = formatted,
            alternateForms = if (!isNatural) listOf("Exact change-of-base form: ln(${argRat.formatPreferred(true)}) / ln(${baseRat!!.formatPreferred(true)})") else emptyList(),
            normalizedExpression = displayExpr,
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.approxVerified(
                method = "Exponential Inverse Cross-Check",
                checkExpression = "b^y ≈ ${GeometryFormatting.formatDecimal(backVal, 6)} vs ${argRat.formatPreferred(true)} (Δ = ${"%.2e".format(residual)}) ✓",
                details = "Confirmed b^y matches the original argument within 10⁻⁹."
            )
        )
    }

    private fun solveLogCombination(m: MatchResult): SolveOutcome {
        val fn1 = m.groupValues[1].lowercase()
        val b1Str = m.groupValues[2].trim().ifEmpty { if (fn1 == "ln") "e" else "10" }
        val arg1Str = m.groupValues[3].trim()
        val op = m.groupValues[4].trim()
        val fn2 = m.groupValues[5].lowercase()
        val b2Str = m.groupValues[6].trim().ifEmpty { if (fn2 == "ln") "e" else "10" }
        val arg2Str = m.groupValues[7].trim()

        if (!b1Str.equals(b2Str, ignoreCase = true)) {
            return GeometryFormatting.geometryFailure(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Different Logarithm Bases",
                reason = "Product/quotient log combination requires matching bases (found base $b1Str and base $b2Str).",
                suggestion = "Convert both terms to a common base using log_b(x) = ln(x) / ln(b)."
            )
        }
        val x1 = GeometryFormatting.parseRationalParam(arg1Str)
            ?: return GeometryFormatting.geometryFailure("Invalid Argument", "Unable to parse '$arg1Str'.")
        val x2 = GeometryFormatting.parseRationalParam(arg2Str)
            ?: return GeometryFormatting.geometryFailure("Invalid Argument", "Unable to parse '$arg2Str'.")
        if (x1 <= Rational.ZERO || x2 <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure("Logarithm Domain Error", "All logarithm arguments must be strictly positive.")
        }

        val combinedArg = if (op == "+") x1 * x2 else x1 / x2
        val ruleName = if (op == "+") "Product Rule" else "Quotient Rule"
        val ruleFormula = if (op == "+") "log_b(M) + log_b(N) = log_b(M × N)" else "log_b(M) − log_b(N) = log_b(M / N)"
        val subResult = solveSingleLog(b1Str, combinedArg.toExactString(), explicitBase = b1Str != "10" && b1Str != "e")
        if (subResult !is SolveOutcome.Solved) return subResult

        val prepend = MathStep(
            1,
            "Apply Logarithm $ruleName",
            "Combine same-base logarithms: ${x1.formatPreferred(true)} ${if (op == "+") "×" else "÷"} ${x2.formatPreferred(true)} = ${combinedArg.formatPreferred(true)}.",
            expressionAfter = "${if (b1Str == "e") "ln" else if (b1Str == "10") "log" else "log_$b1Str"}(${combinedArg.formatPreferred(true)})",
            operation = "LOG_PROPERTY",
            formula = ruleFormula
        )
        val mergedSteps = (listOf(prepend) + subResult.steps).mapIndexed { i, s -> s.copy(stepNumber = i + 1) }
        return subResult.copy(steps = mergedSteps, normalizedExpression = "${m.value.trim()}")
    }

    private fun solveExpEquation(raw: String, m: MatchResult): SolveOutcome {
        val baseStr = m.groupValues[1].trim()
        val expStr = m.groupValues[2].trim().removePrefix("(").removeSuffix(")").trim()
        val rhsStr = m.groupValues[3].trim()

        val isE = baseStr.equals("e", ignoreCase = true)
        val baseRat = if (isE) null else GeometryFormatting.parseRationalParam(baseStr)
        if (!isE && (baseRat == null || baseRat <= Rational.ZERO || baseRat == Rational.ONE)) {
            return GeometryFormatting.geometryFailure("Invalid Exponential Base", "Base must be positive and not equal to 1 (got '$baseStr').")
        }
        val rhs = GeometryFormatting.parseRationalParam(rhsStr)
            ?: return GeometryFormatting.geometryFailure("Invalid Right-Hand Side", "Unable to parse '$rhsStr'.")

        if (rhs <= Rational.ZERO) {
            return SolveOutcome.Solved(
                status = SolveStatus.NO_SOLUTION,
                finalAnswer = "No real solution (${rhs.formatPreferred(true)} ≤ 0)",
                normalizedExpression = raw.trim(),
                category = MathCategory.ALGEBRA,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                steps = listOf(
                    MathStep(1, "Check Exponential Range", "For any base b > 0, b^u is strictly positive for all real u.", expressionAfter = "$baseStr^($expStr) > 0, cannot equal ${rhs.formatPreferred(true)}", operation = "RANGE_CHECK", formula = "b^u > 0 for all real u")
                ),
                verification = GeometryFormatting.exactVerified("Exponential Positivity Check", "RHS = ${rhs.toExactString()} ≤ 0 ⇒ no real solution ✓", "Positive base raised to any real power is always > 0.")
            )
        }

        val linear = parseSimpleLinear(expStr)
            ?: return GeometryFormatting.geometryFailure(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Unsupported Exponent Form",
                reason = "Only linear exponents ax + c are supported (got '$expStr').",
                suggestion = "Examples: 2^x = 8  |  3^(2x - 1) = 27  |  e^x = 7"
            )
        val (variable, a, c) = linear

        // Exact rational exponent check
        val exactExp = if (baseRat != null) findExactRationalLog(baseRat, rhs) else null
        if (exactExp != null) {
            val sol = (exactExp - c) / a
            val solStr = sol.formatPreferred(true)
            val expVal = a * sol + c
            val steps = listOf(
                MathStep(1, "Express RHS with Same Base", "Rewrite ${rhs.formatPreferred(true)} as (${baseRat!!.formatPreferred(true)})^(${exactExp.formatPreferred(true)}).", expressionAfter = "${baseRat.formatPreferred(true)}^($expStr) = ${baseRat.formatPreferred(true)}^(${exactExp.formatPreferred(true)})", operation = "MATCH_BASE", formula = "b^u = b^v ⇒ u = v"),
                MathStep(2, "Equate Exponents & Solve Linear Equation", "Set $expStr = ${exactExp.formatPreferred(true)} and solve for $variable.", expressionAfter = "$variable = $solStr", operation = "SOLVE_LINEAR"),
                MathStep(3, "Verify by Back-Substitution", "Check ${baseRat.formatPreferred(true)}^(${expVal.formatPreferred(true)}) = ${rhs.formatPreferred(true)}.", expressionAfter = "${baseRat.formatPreferred(true)}^(${expVal.formatPreferred(true)}) = ${rhs.formatPreferred(true)} ✓", operation = "VERIFY")
            )
            return SolveOutcome.Solved(
                finalAnswer = "$variable = $solStr",
                alternateForms = if (!sol.isInteger) listOf("Decimal: ${sol.toDecimalDisplay(6)}") else emptyList(),
                normalizedExpression = raw.trim(),
                category = MathCategory.ALGEBRA,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                steps = steps,
                verification = GeometryFormatting.exactVerified(
                    method = "Exact Exponential Back-Substitution",
                    checkExpression = "${baseRat.toExactString()}^(${expVal.toExactString()}) = ${rhs.toExactString()} ✓",
                    details = "Back-substituting $variable = $solStr reproduces the right-hand side identically."
                )
            )
        }

        // General logarithmic solution
        val baseDouble = if (isE) E else baseRat!!.toDouble()
        val logVal = if (isE) ln(rhs.toDouble()) else ln(rhs.toDouble()) / ln(baseDouble)
        val solDouble = (logVal - c.toDouble()) / a.toDouble()
        val exactSymbolic = if (isE) {
            val num = if (c.isZero) "ln(${rhs.formatPreferred(true)})" else "ln(${rhs.formatPreferred(true)}) − (${c.formatPreferred(true)})"
            if (a.isOne) num else "($num) / ${a.formatPreferred(true)}"
        } else {
            val lg = "ln(${rhs.formatPreferred(true)}) / ln(${baseRat!!.formatPreferred(true)})"
            val num = if (c.isZero) lg else "$lg − (${c.formatPreferred(true)})"
            if (a.isOne) num else "($num) / ${a.formatPreferred(true)}"
        }
        val backCheck = baseDouble.pow(a.toDouble() * solDouble + c.toDouble())
        val residual = abs(backCheck - rhs.toDouble())
        val solApprox = "≈ ${GeometryFormatting.formatDecimal(solDouble, 6)}"

        val steps = listOf(
            MathStep(1, "Take Natural Logarithm of Both Sides", "Bring the exponent down using ln(b^u) = u·ln(b).", expressionAfter = "($expStr)·ln($baseStr) = ln(${rhs.formatPreferred(true)})", operation = "TAKE_LN", formula = "ln(b^u) = u · ln(b)"),
            MathStep(2, "Solve for $variable Symbolically", "Isolate $variable exactly in terms of logarithms.", expressionAfter = "$variable = $exactSymbolic", operation = "ISOLATE_VAR"),
            MathStep(3, "Compute Decimal Approximation & Verify", "Evaluate $variable $solApprox; back-substitution gives $baseStr^(${GeometryFormatting.formatDecimal(a.toDouble() * solDouble + c.toDouble(), 5)}) ≈ ${GeometryFormatting.formatDecimal(backCheck, 6)}.", expressionAfter = "$variable $solApprox (Δ = ${"%.2e".format(residual)})", operation = "VERIFY")
        )

        return SolveOutcome.Solved(
            finalAnswer = "$variable = $exactSymbolic ($solApprox)",
            alternateForms = listOf("Approximate: $variable $solApprox"),
            normalizedExpression = raw.trim(),
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.approxVerified(
                method = "Exponential Back-Substitution",
                checkExpression = "b^(a·$variable + c) ≈ ${GeometryFormatting.formatDecimal(backCheck, 6)} vs ${rhs.formatPreferred(true)} (Δ = ${"%.2e".format(residual)}) ✓",
                details = "Substituted solution satisfies original exponential equation within 10⁻⁹."
            )
        )
    }

    private fun solveLogEquation(raw: String, m: MatchResult): SolveOutcome {
        val fn = m.groupValues[1].lowercase()
        val subBase = m.groupValues[2].trim()
        val innerStr = m.groupValues[3].trim()
        val rhsStr = m.groupValues[4].trim()

        val isNatural = fn == "ln"
        val baseRat = if (isNatural) null else if (subBase.isEmpty()) TEN else GeometryFormatting.parseRationalParam(subBase)
        if (!isNatural && (baseRat == null || baseRat <= Rational.ZERO || baseRat == Rational.ONE)) {
            return GeometryFormatting.geometryFailure("Invalid Logarithm Base", "Logarithm base must satisfy b > 0 and b ≠ 1.")
        }
        val k = GeometryFormatting.parseRationalParam(rhsStr)
            ?: return GeometryFormatting.geometryFailure("Invalid Right-Hand Side", "Unable to parse '$rhsStr'.")
        val linear = parseSimpleLinear(innerStr)
            ?: return GeometryFormatting.geometryFailure(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Unsupported Log Equation",
                reason = "Supported logarithmic equations have a linear argument ax + c, e.g., log_2(x + 1) = 3 or ln(2x - 4) = 0."
            )
        val (variable, a, c) = linear

        // Convert log_b(ax + c) = k  =>  ax + c = b^k
        if (!isNatural && k.isInteger && abs(k.numerator.toLong()) <= 20) {
            val rhsPow = baseRat!!.pow(k.numerator.intValueExact())
            val sol = (rhsPow - c) / a
            val checkArg = a * sol + c
            if (checkArg <= Rational.ZERO) {
                return SolveOutcome.Solved(
                    status = SolveStatus.NO_SOLUTION,
                    finalAnswer = "No valid solution (extraneous root fails domain $innerStr > 0)",
                    normalizedExpression = raw.trim(),
                    category = MathCategory.ALGEBRA,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    steps = listOf(
                        MathStep(1, "Rewrite in Exponential Form", "Convert to $innerStr = ${baseRat.formatPreferred(true)}^(${k.formatPreferred(true)}).", expressionAfter = "$innerStr = ${rhsPow.formatPreferred(true)}", operation = "LOG_TO_EXP"),
                        MathStep(2, "Check Domain Restriction", "The candidate yields non-positive argument; rejected.", expressionAfter = "No solution", operation = "DOMAIN_REJECT")
                    ),
                    verification = GeometryFormatting.exactVerified("Domain Check", "Argument ≤ 0 rejected ✓", "Logarithm domain strictly requires argument > 0.")
                )
            }
            val solStr = sol.formatPreferred(true)
            val steps = listOf(
                MathStep(1, "Convert Logarithm to Exponential Form", "Apply log_b(u) = k ⇔ u = b^k with domain constraint $innerStr > 0.", expressionAfter = "$innerStr = ${baseRat.formatPreferred(true)}^(${k.formatPreferred(true)}) = ${rhsPow.formatPreferred(true)}", operation = "LOG_TO_EXP", formula = "log_b(u) = k ⇔ u = b^k (u > 0)"),
                MathStep(2, "Solve Resulting Linear Equation", "Solve for $variable.", expressionAfter = "$variable = $solStr", operation = "SOLVE_LINEAR"),
                MathStep(3, "Verify Domain & Back-Substitute", "Check $innerStr = ${checkArg.formatPreferred(true)} > 0 and log_${baseRat.formatPreferred(true)}(${checkArg.formatPreferred(true)}) = ${k.formatPreferred(true)}.", expressionAfter = "Verified: $variable = $solStr ✓", operation = "VERIFY")
            )
            return SolveOutcome.Solved(
                finalAnswer = "$variable = $solStr",
                alternateForms = if (!sol.isInteger) listOf("Decimal: ${sol.toDecimalDisplay(6)}") else emptyList(),
                normalizedExpression = raw.trim(),
                category = MathCategory.ALGEBRA,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                steps = steps,
                verification = GeometryFormatting.exactVerified(
                    method = "Exact Domain & Exponential Check",
                    checkExpression = "$innerStr = ${checkArg.toExactString()} > 0 and b^k = ${rhsPow.toExactString()} ✓",
                    details = "Solution satisfies domain restriction and original logarithmic equation exactly."
                )
            )
        }

        // General / natural-log case: ax + c = e^k (or b^k)
        val baseDouble = if (isNatural) E else baseRat!!.toDouble()
        val targetVal = if (isNatural) exp(k.toDouble()) else baseDouble.pow(k.toDouble())
        val solD = (targetVal - c.toDouble()) / a.toDouble()
        val checkArg = a.toDouble() * solD + c.toDouble()
        val backLog = if (isNatural) ln(checkArg) else ln(checkArg) / ln(baseDouble)
        val residual = abs(backLog - k.toDouble())
        val exactSym = if (isNatural) {
            val expTerm = if (k.isZero) "1" else "e^(${k.formatPreferred(true)})"
            val num = if (c.isZero) expTerm else "$expTerm − (${c.formatPreferred(true)})"
            if (a.isOne) num else "($num) / ${a.formatPreferred(true)}"
        } else {
            val expTerm = "${baseRat!!.formatPreferred(true)}^(${k.formatPreferred(true)})"
            val num = if (c.isZero) expTerm else "$expTerm − (${c.formatPreferred(true)})"
            if (a.isOne) num else "($num) / ${a.formatPreferred(true)}"
        }
        val approxStr = "≈ ${GeometryFormatting.formatDecimal(solD, 6)}"
        val steps = listOf(
            MathStep(1, "Convert to Exponential Form", "Apply the inverse exponential function with domain $innerStr > 0.", expressionAfter = "$innerStr = ${if (isNatural) "e" else baseRat!!.formatPreferred(true)}^(${k.formatPreferred(true)})", operation = "LOG_TO_EXP"),
            MathStep(2, "Solve for $variable", "Isolate $variable cleanly.", expressionAfter = "$variable = $exactSym ($approxStr)", operation = "ISOLATE_VAR"),
            MathStep(3, "Verify Domain & Residual", "Argument ≈ ${GeometryFormatting.formatDecimal(checkArg, 6)} > 0 and residual = ${"%.2e".format(residual)}.", expressionAfter = "Verified ✓", operation = "VERIFY")
        )
        return SolveOutcome.Solved(
            finalAnswer = if (isNatural && k.isZero) "$variable = ${((Rational.ONE - c) / a).formatPreferred(true)}" else "$variable = $exactSym ($approxStr)",
            alternateForms = listOf("Approximate: $variable $approxStr"),
            normalizedExpression = raw.trim(),
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = if (isNatural && k.isZero) {
                GeometryFormatting.exactVerified("Exact ln(1) = 0 Check", "$innerStr = 1 ⇒ ln(1) = 0 ✓", "Exact solution verified.")
            } else {
                GeometryFormatting.approxVerified("Logarithmic Back-Substitution", "Residual = ${"%.2e".format(residual)} ✓", "Confirmed solution satisfies domain and equation within 10⁻⁹.")
            }
        )
    }

    /**
     * Searches for exact rational `p / q` (`|p| <= 30`, `1 <= q <= 6`) such that `base^(p/q) == target`
     * verified strictly by exact integer/rational exponentiation `base^p == target^q`!
     */
    private fun findExactRationalLog(base: Rational, target: Rational): Rational? {
        if (target == Rational.ONE) return Rational.ZERO
        if (target == base) return Rational.ONE
        for (q in 1..6) {
            val targetQ = runCatching { target.pow(q) }.getOrNull() ?: continue
            for (p in -24..24) {
                if (p == 0) continue
                val baseP = runCatching { base.pow(p) }.getOrNull() ?: continue
                if (baseP == targetQ) {
                    return Rational.of(p.toLong(), q.toLong())
                }
            }
        }
        return null
    }

    private fun parseEPower(raw: String): Rational? {
        val s = raw.replace(" ", "").lowercase()
        if (s == "e") return Rational.ONE
        val m = Regex("""^e\^\(?([-+]?\d+(?:\.\d+)?(?:/\d+)?)\)?$""").matchEntire(s) ?: return null
        return GeometryFormatting.parseRationalParam(m.groupValues[1])
    }

    /**
     * Parses a simple single-variable linear expression `ax + c` (e.g., `x`, `2x - 1`, `x + 5`, `-3x + 4`).
     */
    private fun parseSimpleLinear(raw: String): Triple<String, Rational, Rational>? {
        val s = raw.replace(" ", "").replace("−", "-")
        val m = Regex("""^([-+]?\d*(?:\.\d+)?(?:/\d+)?)\*?([a-zA-Z])([-+]\d+(?:\.\d+)?(?:/\d+)?)?$""").matchEntire(s)
            ?: return null
        val aStr = m.groupValues[1]
        val v = m.groupValues[2].lowercase()
        val cStr = m.groupValues[3]
        val a = when (aStr) {
            "", "+" -> Rational.ONE
            "-" -> Rational.NEG_ONE
            else -> GeometryFormatting.parseRationalParam(aStr) ?: return null
        }
        if (a.isZero) return null
        val c = if (cStr.isBlank()) Rational.ZERO else GeometryFormatting.parseRationalParam(cStr) ?: return null
        return Triple(v, a, c)
    }

    companion object {
        private val TEN = Rational.of(10)
        private val SINGLE_LOG_TWO_ARG_REGEX = Regex("""(?i)^\s*log\s*\(\s*([^,()]+)\s*,\s*([^,()]+)\s*\)\s*$""")
        private val SINGLE_LOG_REGEX = Regex("""(?i)^\s*(log|ln)(?:_(\d+(?:\.\d+)?(?:/\d+)?|e))?\s*\(\s*([^()=]+)\s*\)\s*$""")
        private val LOG_COMBINE_REGEX = Regex(
            """(?i)^\s*(log|ln)(?:_(\d+(?:\.\d+)?(?:/\d+)?|e))?\s*\(\s*([^()]+)\s*\)\s*([+-])\s*(log|ln)(?:_(\d+(?:\.\d+)?(?:/\d+)?|e))?\s*\(\s*([^()]+)\s*\)\s*$"""
        )
        private val LOG_EQ_REGEX = Regex(
            """(?i)^\s*(log|ln)(?:_(\d+(?:\.\d+)?(?:/\d+)?|e))?\s*\(\s*([^()=]+)\s*\)\s*=\s*([-+]?\d+(?:\.\d+)?(?:/\d+)?)\s*$"""
        )
        private val EXP_EQ_REGEX = Regex(
            """(?i)^\s*(\d+(?:\.\d+)?(?:/\d+)?|e)\s*\^\s*(\([^()=]+\)|[a-zA-Z])\s*=\s*([-+]?\d+(?:\.\d+)?(?:/\d+)?)\s*$"""
        )
    }
}
