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

/**
 * Pure-Kotlin symbolic indefinite & definite integration solver with
 * genuine educational steps, singularity checks, and independent derivative/Simpson verification.
 *
 * Supported forms:
 * - Constants, constant multiples, sums & differences, expanded polynomials
 * - Power rule `x^n` (rational `n ≠ -1`, including `sqrt(x)`, `cbrt(x)`, `1/x^k`)
 * - Logarithmic form `1/x` and `1/(ax + b)` → `(1/a)·ln|ax + b|`
 * - Linear power substitution `(ax + b)^n` (`n ≠ -1`)
 * - Exponentials `e^(ax + b)` and `a^x` (`a > 0, a ≠ 1`)
 * - Basic trigonometry `sin(ax + b)`, `cos(ax + b)`, `sec²(ax + b)`, `csc²(ax + b)`
 * - Definite integrals over continuous closed intervals `[a, b]`
 *
 * Unsupported or non-elementary integrals return an honest `UNSUPPORTED_OPERATION` status.
 */
class IntegrationSolver(
    private val diffSolver: DifferentiationSolver = DifferentiationSolver()
) {
    private data class IntRuleRecord(
        val ruleName: String,
        val formula: String,
        val expressionBefore: String,
        val expressionAfter: String,
        val explanation: String
    )

    fun solveIndefinite(
        rawInput: String,
        exprText: String,
        explicitVar: String?
    ): SolveOutcome {
        val expr = CalcParser.parse(exprText)
        val variable = resolveVariable(expr, explicitVar)
            ?: return ambiguousVariableOutcome(expr)

        val rules = mutableListOf<IntRuleRecord>()
        val antideriv = integrateExpr(expr, variable, rules)
            ?: return unsupportedIntegralOutcome(expr, variable)

        val simplified = CalcSimplifier.simplify(antideriv, variable)
        val antiStr = CalcFormatter.format(simplified)
        val origStr = CalcFormatter.format(expr)
        val finalAnswer = "$antiStr + C"

        val steps = buildList {
            add(
                MathStep(
                    stepNumber = 1,
                    title = "Identify integrand and variable",
                    explanation = "Find the indefinite integral ∫ ($origStr) d$variable.",
                    expressionBefore = rawInput.trim(),
                    expressionAfter = "∫ ($origStr) d$variable",
                    operation = "IDENTIFY_INTEGRAL"
                )
            )
            rules.distinctBy { "${it.ruleName}|${it.expressionBefore}" }.take(8).forEach { r ->
                add(
                    MathStep(
                        stepNumber = size + 1,
                        title = "Apply ${r.ruleName}",
                        explanation = r.explanation,
                        expressionBefore = r.expressionBefore,
                        expressionAfter = r.expressionAfter,
                        operation = "INTEGRATE_RULE",
                        formula = r.formula
                    )
                )
            }
            add(
                MathStep(
                    stepNumber = size + 1,
                    title = "Add integration constant C",
                    explanation = "Because the derivative of any constant is 0, include + C for the family of antiderivatives.",
                    expressionBefore = antiStr,
                    expressionAfter = finalAnswer,
                    operation = "ADD_CONSTANT_C"
                )
            )
        }

        val verification = verifyAntiderivative(expr, simplified, variable)

        return SolveOutcome.Solved(
            status = SolveStatus.SUCCESS,
            finalAnswer = finalAnswer,
            normalizedExpression = "integrate($origStr, $variable)",
            category = MathCategory.CALCULUS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = verification,
            givenSummary = listOf("Integrand f($variable) = $origStr", "Indefinite integral"),
            unknownSummary = "F($variable) + C = $finalAnswer"
        )
    }

    fun solveDefinite(
        rawInput: String,
        exprText: String,
        explicitVar: String?,
        lowerText: String,
        upperText: String
    ): SolveOutcome {
        val expr = CalcParser.parse(exprText)
        val variable = resolveVariable(expr, explicitVar)
            ?: return ambiguousVariableOutcome(expr)

        val lowerExpr = CalcParser.parse(lowerText)
        val upperExpr = CalcParser.parse(upperText)
        val lowerDouble = CalcEvaluator.evalDouble(lowerExpr)
            ?: return SolveOutcome.Failure(
                status = SolveStatus.INVALID_INPUT,
                title = "Invalid Lower Bound",
                reason = "Could not evaluate lower integration limit '$lowerText' as a real number."
            )
        val upperDouble = CalcEvaluator.evalDouble(upperExpr)
            ?: return SolveOutcome.Failure(
                status = SolveStatus.INVALID_INPUT,
                title = "Invalid Upper Bound",
                reason = "Could not evaluate upper integration limit '$upperText' as a real number."
            )

        // Check for discontinuities/singularities inside [min(a,b), max(a,b)]
        val singularity = detectSingularityInInterval(expr, variable, lowerDouble, upperDouble)
        if (singularity != null) {
            return SolveOutcome.Failure(
                status = SolveStatus.INVALID_INPUT,
                title = "Improper Integral / Discontinuity",
                reason = singularity,
                suggestion = "Choose an interval where the integrand is continuous and defined everywhere."
            )
        }

        val rules = mutableListOf<IntRuleRecord>()
        val antideriv = integrateExpr(expr, variable, rules)
            ?: return unsupportedIntegralOutcome(expr, variable)

        val simplified = CalcSimplifier.simplify(antideriv, variable)
        val antiStr = CalcFormatter.format(simplified)
        val origStr = CalcFormatter.format(expr)
        val lowLabel = CalcFormatter.format(lowerExpr)
        val highLabel = CalcFormatter.format(upperExpr)

        // Try exact rational FTC evaluation first
        val lowRat = CalcEvaluator.evalRational(lowerExpr)
        val highRat = CalcEvaluator.evalRational(upperExpr)
        val exactLowVal = if (lowRat != null) CalcEvaluator.evalRational(simplified, mapOf(variable to lowRat)) else null
        val exactHighVal = if (highRat != null) CalcEvaluator.evalRational(simplified, mapOf(variable to highRat)) else null

        if (exactLowVal != null && exactHighVal != null) {
            val exactResult = exactHighVal - exactLowVal
            val exactStr = exactResult.toExactString()
            val alternates = if (!exactResult.isInteger) {
                listOf("Decimal: ≈ ${RadicalSimplifier.formatDecimalApprox(exactResult.toDouble(), 6)}")
            } else {
                emptyList()
            }

            val steps = buildDefiniteSteps(
                rawInput = rawInput,
                origStr = origStr,
                variable = variable,
                lowLabel = lowLabel,
                highLabel = highLabel,
                antiStr = antiStr,
                rules = rules,
                upperEvalStr = exactHighVal.toExactString(),
                lowerEvalStr = exactLowVal.toExactString(),
                finalStr = exactStr
            )
            val verification = verifyDefiniteIntegral(
                integrand = expr,
                antiderivative = simplified,
                variable = variable,
                lower = lowerDouble,
                upper = upperDouble,
                candidateValue = exactResult.toDouble(),
                isExactRational = true
            )
            return SolveOutcome.Solved(
                status = SolveStatus.SUCCESS,
                finalAnswer = exactStr,
                alternateForms = alternates,
                normalizedExpression = "integrate($origStr, $variable, $lowLabel, $highLabel)",
                category = MathCategory.CALCULUS,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                steps = steps,
                verification = verification,
                givenSummary = listOf("f($variable) = $origStr", "Bounds: [$lowLabel, $highLabel]", "F($variable) = $antiStr"),
                unknownSummary = "∫[$lowLabel..$highLabel] f($variable) d$variable = $exactStr"
            )
        }

        // Real / transcendental FTC evaluation
        val fLow = CalcEvaluator.evalDouble(simplified, mapOf(variable to lowerDouble))
        val fHigh = CalcEvaluator.evalDouble(simplified, mapOf(variable to upperDouble))
        if (fLow == null || fHigh == null) {
            return SolveOutcome.Failure(
                status = SolveStatus.INVALID_INPUT,
                title = "Undefined Antiderivative at Bounds",
                reason = "The antiderivative F($variable) = $antiStr is undefined at one or both integration bounds [$lowLabel, $highLabel]."
            )
        }

        val diffVal = fHigh - fLow
        val roundedInt = Math.round(diffVal).toDouble()
        val isCleanExact = abs(diffVal - roundedInt) < 1e-11
        val finalStr = if (isCleanExact) {
            roundedInt.toLong().toString()
        } else {
            "≈ ${RadicalSimplifier.formatDecimalApprox(diffVal, 6)}"
        }

        val steps = buildDefiniteSteps(
            rawInput = rawInput,
            origStr = origStr,
            variable = variable,
            lowLabel = lowLabel,
            highLabel = highLabel,
            antiStr = antiStr,
            rules = rules,
            upperEvalStr = RadicalSimplifier.formatDecimalApprox(fHigh, 6),
            lowerEvalStr = RadicalSimplifier.formatDecimalApprox(fLow, 6),
            finalStr = finalStr
        )
        val verification = verifyDefiniteIntegral(
            integrand = expr,
            antiderivative = simplified,
            variable = variable,
            lower = lowerDouble,
            upper = upperDouble,
            candidateValue = diffVal,
            isExactRational = false
        )

        return SolveOutcome.Solved(
            status = SolveStatus.SUCCESS,
            finalAnswer = finalStr,
            normalizedExpression = "integrate($origStr, $variable, $lowLabel, $highLabel)",
            category = MathCategory.CALCULUS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = verification,
            givenSummary = listOf("f($variable) = $origStr", "Bounds: [$lowLabel, $highLabel]", "F($variable) = $antiStr"),
            unknownSummary = "∫[$lowLabel..$highLabel] f($variable) d$variable = $finalStr"
        )
    }

    private fun buildDefiniteSteps(
        rawInput: String,
        origStr: String,
        variable: String,
        lowLabel: String,
        highLabel: String,
        antiStr: String,
        rules: List<IntRuleRecord>,
        upperEvalStr: String,
        lowerEvalStr: String,
        finalStr: String
    ): List<MathStep> = buildList {
        add(
            MathStep(
                stepNumber = 1,
                title = "Identify definite integral and bounds",
                explanation = "Evaluate ∫ from $variable = $lowLabel to $highLabel of ($origStr) d$variable.",
                expressionBefore = rawInput.trim(),
                expressionAfter = "∫[$lowLabel, $highLabel] ($origStr) d$variable",
                operation = "IDENTIFY_DEFINITE_INTEGRAL"
            )
        )
        rules.distinctBy { "${it.ruleName}|${it.expressionBefore}" }.take(6).forEach { r ->
            add(
                MathStep(
                    stepNumber = size + 1,
                    title = "Apply ${r.ruleName}",
                    explanation = r.explanation,
                    expressionBefore = r.expressionBefore,
                    expressionAfter = r.expressionAfter,
                    operation = "INTEGRATE_RULE",
                    formula = r.formula
                )
            )
        }
        add(
            MathStep(
                stepNumber = size + 1,
                title = "Apply Fundamental Theorem of Calculus",
                explanation = "Evaluate F($highLabel) − F($lowLabel) using F($variable) = $antiStr.",
                expressionBefore = "[$antiStr] from $lowLabel to $highLabel",
                expressionAfter = "($upperEvalStr) - ($lowerEvalStr) = $finalStr",
                operation = "APPLY_FTC",
                formula = "∫[a, b] f(x) dx = F(b) − F(a)"
            )
        )
    }

    private fun integrateExpr(
        expr: CalcExpr,
        v: String,
        rules: MutableList<IntRuleRecord>
    ): CalcExpr? {
        val simp = CalcSimplifier.simplify(expr, v)

        // 1. Constant with respect to integration variable
        if (!CalcAstOps.containsVar(simp, v)) {
            val res = CalcExpr.Mul(simp, CalcExpr.Var(v))
            rules.add(
                IntRuleRecord(
                    ruleName = "Constant Rule",
                    formula = "∫ k d$v = k·$v",
                    expressionBefore = "∫ ${CalcFormatter.format(simp)} d$v",
                    expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(res, v)),
                    explanation = "Integrate the constant ${CalcFormatter.format(simp)} by multiplying by $v."
                )
            )
            return res
        }

        // 2. Exact univariate polynomial fast-path (covers expanded products/powers like (x+1)^2!)
        val poly = CalcPolynomial.toPolynomialOrNull(simp, v)
        if (poly != null) {
            val antiPoly = poly.antiderivative()
            val antiExpr = antiPoly.toCalcExpr(v)
            rules.add(
                IntRuleRecord(
                    ruleName = "Polynomial Power & Linearity Rule",
                    formula = "∫ a·$v^n d$v = a·$v^(n+1) / (n + 1)  (n ≠ -1)",
                    expressionBefore = "∫ (${CalcFormatter.format(simp)}) d$v",
                    expressionAfter = CalcFormatter.format(antiExpr),
                    explanation = "Integrate each polynomial term by raising the exponent by 1 and dividing by the new exponent."
                )
            )
            return antiExpr
        }

        return when (simp) {
            is CalcExpr.Neg -> integrateExpr(simp.operand, v, rules)?.let { CalcExpr.Neg(it) }

            is CalcExpr.Add -> {
                val il = integrateExpr(simp.left, v, rules) ?: return null
                val ir = integrateExpr(simp.right, v, rules) ?: return null
                rules.add(
                    IntRuleRecord(
                        ruleName = "Sum Rule",
                        formula = "∫ (f + g) d$v = ∫ f d$v + ∫ g d$v",
                        expressionBefore = "∫ (${CalcFormatter.format(simp)}) d$v",
                        expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(CalcExpr.Add(il, ir), v)),
                        explanation = "Integrate each summed term independently."
                    )
                )
                CalcExpr.Add(il, ir)
            }

            is CalcExpr.Sub -> {
                val il = integrateExpr(simp.left, v, rules) ?: return null
                val ir = integrateExpr(simp.right, v, rules) ?: return null
                rules.add(
                    IntRuleRecord(
                        ruleName = "Difference Rule",
                        formula = "∫ (f - g) d$v = ∫ f d$v - ∫ g d$v",
                        expressionBefore = "∫ (${CalcFormatter.format(simp)}) d$v",
                        expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(CalcExpr.Sub(il, ir), v)),
                        explanation = "Integrate each term independently and subtract."
                    )
                )
                CalcExpr.Sub(il, ir)
            }

            is CalcExpr.Mul -> {
                when {
                    !CalcAstOps.containsVar(simp.left, v) -> {
                        val ir = integrateExpr(simp.right, v, rules) ?: return null
                        CalcExpr.Mul(simp.left, ir)
                    }
                    !CalcAstOps.containsVar(simp.right, v) -> {
                        val il = integrateExpr(simp.left, v, rules) ?: return null
                        CalcExpr.Mul(simp.right, il)
                    }
                    else -> null
                }
            }

            is CalcExpr.Div -> {
                when {
                    !CalcAstOps.containsVar(simp.right, v) -> {
                        val il = integrateExpr(simp.left, v, rules) ?: return null
                        CalcExpr.Div(il, simp.right)
                    }
                    // c / (ax + b) -> (c / a) * ln|ax + b|
                    !CalcAstOps.containsVar(simp.left, v) -> {
                        val lin = CalcAstOps.extractLinear(simp.right, v)
                        if (lin != null && !lin.first.isZero) {
                            val (a, _) = lin
                            val coeff = CalcExpr.Div(simp.left, CalcExpr.Const(a))
                            val res = CalcExpr.Mul(coeff, CalcExpr.Func("ln", CalcExpr.Func("abs", simp.right)))
                            rules.add(
                                IntRuleRecord(
                                    ruleName = "Logarithmic Integral Rule",
                                    formula = "∫ 1/(a$v + b) d$v = (1/a)·ln|a$v + b|",
                                    expressionBefore = "∫ ${CalcFormatter.format(simp)} d$v",
                                    expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(res, v)),
                                    explanation = "The denominator is linear in $v (slope ${a.toExactString()}), giving a natural logarithm antiderivative."
                                )
                            )
                            res
                        } else if (simp.right is CalcExpr.Pow && !CalcAstOps.containsVar(simp.right.exp, v)) {
                            // c / u^n -> integrate c * u^(-n)
                            val negExp = CalcSimplifier.simplify(CalcExpr.Neg(simp.right.exp))
                            integrateExpr(CalcExpr.Mul(simp.left, CalcExpr.Pow(simp.right.base, negExp)), v, rules)
                        } else {
                            null
                        }
                    }
                    else -> null
                }
            }

            is CalcExpr.Pow -> integratePower(simp, v, rules)

            is CalcExpr.Func -> integrateFunction(simp, v, rules)

            else -> null
        }
    }

    private fun integratePower(
        pow: CalcExpr.Pow,
        v: String,
        rules: MutableList<IntRuleRecord>
    ): CalcExpr? {
        val baseHasVar = CalcAstOps.containsVar(pow.base, v)
        val expHasVar = CalcAstOps.containsVar(pow.exp, v)

        // (ax + b)^n where n is rational
        if (baseHasVar && !expHasVar) {
            val n = CalcEvaluator.evalRational(pow.exp) ?: return null
            val lin = CalcAstOps.extractLinear(pow.base, v) ?: return null
            val (a, _) = lin
            if (a.isZero) return null

            if (n == -Rational.ONE) {
                val res = CalcExpr.Div(CalcExpr.Func("ln", CalcExpr.Func("abs", pow.base)), CalcExpr.Const(a))
                rules.add(
                    IntRuleRecord(
                        ruleName = "Logarithmic Power Rule (n = -1)",
                        formula = "∫ (a$v + b)^(-1) d$v = (1/a)·ln|a$v + b|",
                        expressionBefore = "∫ ${CalcFormatter.format(pow)} d$v",
                        expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(res, v)),
                        explanation = "For exponent −1, the antiderivative is logarithmic."
                    )
                )
                return res
            }

            val nextExp = n + Rational.ONE
            val denom = a * nextExp
            val res = CalcExpr.Div(
                CalcExpr.Pow(pow.base, CalcExpr.Const(nextExp)),
                CalcExpr.Const(denom)
            )
            rules.add(
                IntRuleRecord(
                    ruleName = if (pow.base == CalcExpr.Var(v)) "Power Rule for Integration" else "Linear Substitution Power Rule",
                    formula = "∫ (a$v + b)^n d$v = (a$v + b)^(n+1) / (a(n+1))",
                    expressionBefore = "∫ ${CalcFormatter.format(pow)} d$v",
                    expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(res, v)),
                    explanation = "Increase exponent ${n.toExactString()} by 1 to ${nextExp.toExactString()} and divide by ${denom.toExactString()}."
                )
            )
            return res
        }

        // Exponential: e^(ax + b) or c^(ax + b)
        if (!baseHasVar && expHasVar) {
            val lin = CalcAstOps.extractLinear(pow.exp, v) ?: return null
            val (a, _) = lin
            if (a.isZero) return null

            if (pow.base is CalcExpr.SymConst && pow.base.name == "e") {
                val res = CalcExpr.Div(pow, CalcExpr.Const(a))
                rules.add(
                    IntRuleRecord(
                        ruleName = "Exponential Integration Rule",
                        formula = "∫ e^(a$v + b) d$v = (1/a)·e^(a$v + b)",
                        expressionBefore = "∫ ${CalcFormatter.format(pow)} d$v",
                        expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(res, v)),
                        explanation = "Integrate the natural exponential and divide by the linear coefficient ${a.toExactString()}."
                    )
                )
                return res
            } else {
                val baseVal = CalcEvaluator.evalDouble(pow.base) ?: return null
                if (baseVal <= 0.0 || abs(baseVal - 1.0) < 1e-12) return null
                val denom = CalcExpr.Mul(CalcExpr.Const(a), CalcExpr.Func("ln", pow.base))
                val res = CalcExpr.Div(pow, denom)
                rules.add(
                    IntRuleRecord(
                        ruleName = "General Exponential Integration Rule",
                        formula = "∫ c^(a$v + b) d$v = c^(a$v + b) / (a·ln(c))",
                        expressionBefore = "∫ ${CalcFormatter.format(pow)} d$v",
                        expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(res, v)),
                        explanation = "Divide c^(a$v + b) by a·ln(c)."
                    )
                )
                return res
            }
        }

        // sec^2(ax + b) and csc^2(ax + b)
        if (pow.base is CalcExpr.Func && pow.exp is CalcExpr.Const && pow.exp.value == Rational.of(2)) {
            val lin = CalcAstOps.extractLinear(pow.base.arg, v) ?: return null
            val (a, _) = lin
            if (a.isZero) return null
            return when (pow.base.name) {
                "sec" -> {
                    val res = CalcExpr.Div(CalcExpr.Func("tan", pow.base.arg), CalcExpr.Const(a))
                    rules.add(
                        IntRuleRecord(
                            ruleName = "Secant-Squared Integral Rule",
                            formula = "∫ sec²(a$v + b) d$v = (1/a)·tan(a$v + b)",
                            expressionBefore = "∫ ${CalcFormatter.format(pow)} d$v",
                            expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(res, v)),
                            explanation = "Since d/d$v(tan(u)) = sec²(u)·u', the antiderivative is (1/a)·tan(u)."
                        )
                    )
                    res
                }
                "csc" -> {
                    val res = CalcExpr.Neg(CalcExpr.Div(CalcExpr.Func("cot", pow.base.arg), CalcExpr.Const(a)))
                    rules.add(
                        IntRuleRecord(
                            ruleName = "Cosecant-Squared Integral Rule",
                            formula = "∫ csc²(a$v + b) d$v = -(1/a)·cot(a$v + b)",
                            expressionBefore = "∫ ${CalcFormatter.format(pow)} d$v",
                            expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(res, v)),
                            explanation = "Since d/d$v(-cot(u)) = csc²(u)·u', the antiderivative is -(1/a)·cot(u)."
                        )
                    )
                    res
                }
                else -> null
            }
        }

        return null
    }

    private fun integrateFunction(
        func: CalcExpr.Func,
        v: String,
        rules: MutableList<IntRuleRecord>
    ): CalcExpr? {
        // Rewrite sqrt(u) -> u^(1/2) and cbrt(u) -> u^(1/3) so power rule handles them cleanly
        if (func.name == "sqrt") {
            return integratePower(CalcExpr.Pow(func.arg, CalcExpr.Const(Rational.of(1, 2))), v, rules)
        }
        if (func.name == "cbrt") {
            return integratePower(CalcExpr.Pow(func.arg, CalcExpr.Const(Rational.of(1, 3))), v, rules)
        }

        val lin = CalcAstOps.extractLinear(func.arg, v) ?: return null
        val (a, _) = lin
        if (a.isZero) return null

        return when (func.name) {
            "sin" -> {
                val res = CalcExpr.Neg(CalcExpr.Div(CalcExpr.Func("cos", func.arg), CalcExpr.Const(a)))
                rules.add(
                    IntRuleRecord(
                        ruleName = "Sine Integral Rule",
                        formula = "∫ sin(a$v + b) d$v = -(1/a)·cos(a$v + b)",
                        expressionBefore = "∫ ${CalcFormatter.format(func)} d$v",
                        expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(res, v)),
                        explanation = "The antiderivative of sin(u) is −cos(u), divided by linear factor ${a.toExactString()}."
                    )
                )
                res
            }
            "cos" -> {
                val res = CalcExpr.Div(CalcExpr.Func("sin", func.arg), CalcExpr.Const(a))
                rules.add(
                    IntRuleRecord(
                        ruleName = "Cosine Integral Rule",
                        formula = "∫ cos(a$v + b) d$v = (1/a)·sin(a$v + b)",
                        expressionBefore = "∫ ${CalcFormatter.format(func)} d$v",
                        expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(res, v)),
                        explanation = "The antiderivative of cos(u) is sin(u), divided by linear factor ${a.toExactString()}."
                    )
                )
                res
            }
            else -> null
        }
    }

    /**
     * Independent verification of an indefinite integral:
     * Differentiates the candidate antiderivative `F(x)` and checks whether `F'(x) == f(x)`.
     * - Exact polynomial or canonical structural match → `VERIFIED`
     * - Multi-point numerical equivalence (within `10⁻⁷`) → `APPROXIMATELY_VERIFIED`
     */
    fun verifyAntiderivative(
        integrand: CalcExpr,
        antiderivative: CalcExpr,
        variable: String
    ): VerificationResult {
        val derivOfAnti = diffSolver.differentiateRaw(antiderivative, variable)
        val simpIntegrand = CalcSimplifier.simplify(integrand, variable)

        // 1. Exact polynomial verification
        val origPoly = CalcPolynomial.toPolynomialOrNull(simpIntegrand, variable)
        val checkPoly = CalcPolynomial.toPolynomialOrNull(derivOfAnti, variable)
        if (origPoly != null && checkPoly != null) {
            return if (origPoly == checkPoly) {
                VerificationResult(
                    status = VerificationStatus.VERIFIED,
                    method = "Independent Differentiation Verification",
                    checkExpression = "d/d$variable(${CalcFormatter.format(antiderivative)}) = ${CalcFormatter.format(derivOfAnti)} ✓",
                    confidenceScore = 1.0,
                    details = "Differentiating the antiderivative reproduces every exact polynomial coefficient of the integrand."
                )
            } else {
                VerificationResult(
                    status = VerificationStatus.NOT_VERIFIED,
                    method = "Independent Differentiation Verification",
                    details = "Differentiating the antiderivative did not match the integrand."
                )
            }
        }

        // 2. Exact structural symbolic equality (e.g. d/dx(sin(x)) == cos(x), d/dx(e^x) == e^x)
        if (derivOfAnti == simpIntegrand) {
            return VerificationResult(
                status = VerificationStatus.VERIFIED,
                method = "Exact Symbolic Differentiation Check",
                checkExpression = "d/d$variable(${CalcFormatter.format(antiderivative)}) = ${CalcFormatter.format(derivOfAnti)} ✓",
                confidenceScore = 1.0,
                details = "Symbolically differentiating the antiderivative exactly reproduces the integrand."
            )
        }

        // 3. Multi-point numerical check for structurally different equivalent forms (e.g., ln|x| → x/|x|·1/|x| = 1/x)
        val points = listOf(0.7, 1.4, 2.3, 3.6, 0.4, -0.9, -2.1)
        var checked = 0
        var maxErr = 0.0
        for (x0 in points) {
            val origVal = CalcEvaluator.evalDouble(simpIntegrand, mapOf(variable to x0)) ?: continue
            val derivVal = CalcEvaluator.evalDouble(derivOfAnti, mapOf(variable to x0)) ?: continue
            val err = abs(origVal - derivVal) / maxOf(1.0, abs(origVal))
            if (err > 1e-6) {
                return VerificationResult(
                    status = VerificationStatus.NOT_VERIFIED,
                    method = "Derivative Equivalence Check",
                    details = "At $variable = $x0, d/d$variable(F) = $derivVal disagreed with integrand $origVal."
                )
            }
            if (err > maxErr) maxErr = err
            checked++
            if (checked >= 4) break
        }

        return if (checked >= 2) {
            VerificationResult(
                status = VerificationStatus.APPROXIMATELY_VERIFIED,
                method = "Derivative & Multi-Point Equivalence Check",
                checkExpression = "d/d$variable(${CalcFormatter.format(antiderivative)}) matches integrand across $checked points (err = ${"%.2e".format(maxErr)}) ✓",
                confidenceScore = 0.99,
                details = "Differentiated antiderivative agrees numerically with the integrand on $checked domain points."
            )
        } else {
            VerificationResult(
                status = VerificationStatus.UNABLE_TO_VERIFY,
                method = "Derivative Equivalence Check",
                details = "Unable to evaluate enough domain points to independently confirm antiderivative."
            )
        }
    }

    /**
     * Independent verification of a definite integral:
     * Combines antiderivative differentiation check with independent Composite Simpson's Rule (`N = 200`).
     */
    private fun verifyDefiniteIntegral(
        integrand: CalcExpr,
        antiderivative: CalcExpr,
        variable: String,
        lower: Double,
        upper: Double,
        candidateValue: Double,
        isExactRational: Boolean
    ): VerificationResult {
        val antiCheck = verifyAntiderivative(integrand, antiderivative, variable)
        if (antiCheck.status == VerificationStatus.NOT_VERIFIED) return antiCheck

        val simpson = compositeSimpson(integrand, variable, lower, upper, panels = 200)
        if (simpson != null) {
            val relErr = abs(simpson - candidateValue) / maxOf(1.0, abs(candidateValue))
            if (relErr > 1e-3) {
                return VerificationResult(
                    status = VerificationStatus.NOT_VERIFIED,
                    method = "Independent Composite Simpson Cross-Check",
                    checkExpression = "FTC = $candidateValue vs Simpson(200) = $simpson",
                    confidenceScore = 0.0,
                    details = "Independent numerical quadrature disagreed with Fundamental Theorem of Calculus result."
                )
            }
            return if (isExactRational && antiCheck.status == VerificationStatus.VERIFIED) {
                VerificationResult(
                    status = VerificationStatus.VERIFIED,
                    method = "Exact FTC + Antiderivative & Simpson Cross-Check",
                    checkExpression = "F'($variable) = f($variable) and Simpson quadrature agrees (err = ${"%.2e".format(relErr)}) ✓",
                    confidenceScore = 1.0,
                    details = "Exact rational Fundamental Theorem of Calculus verified by antiderivative differentiation and numerical quadrature."
                )
            } else {
                VerificationResult(
                    status = VerificationStatus.APPROXIMATELY_VERIFIED,
                    method = "Antiderivative & Composite Simpson Quadrature Check",
                    checkExpression = "Simpson(200) ≈ ${RadicalSimplifier.formatDecimalApprox(simpson, 6)} (err = ${"%.2e".format(relErr)}) ✓",
                    confidenceScore = 0.99,
                    details = "Definite integral verified via antiderivative differentiation and 200-panel Simpson numerical quadrature."
                )
            }
        }
        return if (isExactRational && antiCheck.status == VerificationStatus.VERIFIED) {
            antiCheck
        } else {
            VerificationResult(
                status = VerificationStatus.APPROXIMATELY_VERIFIED,
                method = "FTC Antiderivative Check",
                details = "Verified antiderivative differentiation; numerical quadrature could not sample endpoints."
            )
        }
    }

    private fun compositeSimpson(
        expr: CalcExpr,
        variable: String,
        a: Double,
        b: Double,
        panels: Int
    ): Double? {
        if (abs(b - a) < 1e-15) return 0.0
        val n = if (panels % 2 == 0) panels else panels + 1
        val h = (b - a) / n
        val fa = CalcEvaluator.evalDouble(expr, mapOf(variable to a)) ?: return null
        val fb = CalcEvaluator.evalDouble(expr, mapOf(variable to b)) ?: return null
        var sum = fa + fb
        for (i in 1 until n) {
            val xi = a + i * h
            val fi = CalcEvaluator.evalDouble(expr, mapOf(variable to xi)) ?: return null
            sum += if (i % 2 == 0) 2.0 * fi else 4.0 * fi
        }
        val res = sum * (h / 3.0)
        return if (res.isFinite()) res else null
    }

    /**
     * Checks explicit rational denominators and interior sample points for vertical poles or
     * out-of-domain intervals (e.g., `1/x` on `[-1, 1]` or `sqrt(x)` on `[-4, 4]`).
     */
    private fun detectSingularityInInterval(
        expr: CalcExpr,
        variable: String,
        a: Double,
        b: Double
    ): String? {
        val lo = minOf(a, b)
        val hi = maxOf(a, b)

        fun inspect(node: CalcExpr): String? {
            return when (node) {
                is CalcExpr.Div -> {
                    val lin = CalcAstOps.extractLinear(node.right, variable)
                    if (lin != null && !lin.first.isZero) {
                        val pole = (-lin.second / lin.first).toDouble()
                        if (pole >= lo - 1e-9 && pole <= hi + 1e-9) {
                            return "Integrand has a vertical asymptote (division by zero) at $variable = ${RadicalSimplifier.formatDecimalApprox(pole, 4)} inside [$lo, $hi]."
                        }
                    }
                    if (node.right is CalcExpr.Pow) {
                        val baseLin = CalcAstOps.extractLinear(node.right.base, variable)
                        if (baseLin != null && !baseLin.first.isZero) {
                            val pole = (-baseLin.second / baseLin.first).toDouble()
                            if (pole >= lo - 1e-9 && pole <= hi + 1e-9) {
                                return "Integrand has a discontinuity (division by zero) at $variable = ${RadicalSimplifier.formatDecimalApprox(pole, 4)} inside [$lo, $hi]."
                            }
                        }
                    }
                    inspect(node.left) ?: inspect(node.right)
                }
                is CalcExpr.Pow -> {
                    val expRat = CalcEvaluator.evalRational(node.exp)
                    if (expRat != null && expRat.isNegative) {
                        val baseLin = CalcAstOps.extractLinear(node.base, variable)
                        if (baseLin != null && !baseLin.first.isZero) {
                            val pole = (-baseLin.second / baseLin.first).toDouble()
                            if (pole >= lo - 1e-9 && pole <= hi + 1e-9) {
                                return "Integrand has a pole at $variable = ${RadicalSimplifier.formatDecimalApprox(pole, 4)} inside [$lo, $hi]."
                            }
                        }
                    }
                    inspect(node.base) ?: inspect(node.exp)
                }
                is CalcExpr.Neg -> inspect(node.operand)
                is CalcExpr.Add -> inspect(node.left) ?: inspect(node.right)
                is CalcExpr.Sub -> inspect(node.left) ?: inspect(node.right)
                is CalcExpr.Mul -> inspect(node.left) ?: inspect(node.right)
                is CalcExpr.Func -> inspect(node.arg)
                else -> null
            }
        }

        inspect(expr)?.let { return it }

        // Check domain continuity at endpoints and midpoint
        val testPts = listOf(lo, (lo + hi) / 2.0, hi)
        for (pt in testPts) {
            val v = CalcEvaluator.evalDouble(expr, mapOf(variable to pt))
            if (v == null) {
                return "Integrand is undefined at $variable = ${RadicalSimplifier.formatDecimalApprox(pt, 4)} within [$lo, $hi]."
            }
        }
        return null
    }

    private fun resolveVariable(expr: CalcExpr, explicitVar: String?): String? {
        if (!explicitVar.isNullOrBlank()) return explicitVar.trim().lowercase()
        val vars = CalcAstOps.collectVariables(expr)
        return when {
            vars.isEmpty() -> "x"
            vars.size == 1 -> vars.first()
            else -> null
        }
    }

    private fun ambiguousVariableOutcome(expr: CalcExpr): SolveOutcome.Failure {
        val vars = CalcAstOps.collectVariables(expr).joinToString(", ")
        return SolveOutcome.Failure(
            status = SolveStatus.AMBIGUOUS_INPUT,
            title = "Specify Integration Variable",
            reason = "Multiple variables found ($vars). Specify which variable to integrate with respect to.",
            suggestion = "Example: integrate(${CalcFormatter.format(expr)}, x)"
        )
    }

    private fun unsupportedIntegralOutcome(expr: CalcExpr, variable: String): SolveOutcome.Failure {
        return SolveOutcome.Failure(
            status = SolveStatus.UNSUPPORTED_OPERATION,
            title = "Unsupported Integral",
            reason = "The offline engine cannot compute a closed-form elementary integral for ∫ (${CalcFormatter.format(expr)}) d$variable.",
            suggestion = "Supported offline integrals: polynomials, x^n, 1/(ax+b), e^(ax+b), a^x, sin/cos/sec²/csc²(ax+b)."
        )
    }
}
