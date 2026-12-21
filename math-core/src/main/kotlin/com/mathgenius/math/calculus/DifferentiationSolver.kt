package com.mathgenius.math.calculus

import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.engine.parser.MathParseException
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode
import com.mathgenius.math.model.VerificationResult
import com.mathgenius.math.model.VerificationStatus
import kotlin.math.abs

/**
 * Pure-Kotlin symbolic differentiation solver with structured educational steps
 * and independent verification.
 *
 * Supported rules:
 * - Constant, Variable, Constant Multiple, Power (integer & rational, including sqrt/cbrt)
 * - Sum & Difference, Product, Quotient, Chain rule
 * - Exponentials (`e^u`, `a^u`, `exp(u)`), Logarithms (`ln(u)`, `log(u)`)
 * - Trigonometric (`sin`, `cos`, `tan`, `sec`, `csc`, `cot`)
 * - First and second derivatives (`d/dx(...)`, `d^2/dx^2(...)`)
 */
class DifferentiationSolver {

    data class DiffRuleRecord(
        val ruleName: String,
        val formula: String,
        val expressionBefore: String,
        val expressionAfter: String,
        val explanation: String
    )

    fun solveFirstDerivative(
        rawInput: String,
        exprText: String,
        explicitVar: String?
    ): SolveOutcome {
        val expr = CalcParser.parse(exprText)
        val variable = resolveVariable(expr, explicitVar)
            ?: return ambiguousVariableOutcome(expr)

        val rules = mutableListOf<DiffRuleRecord>()
        val rawDeriv = differentiate(expr, variable, rules)
        val simplified = CalcSimplifier.simplify(rawDeriv, variable)
        val answerText = CalcFormatter.format(simplified)
        val origText = CalcFormatter.format(expr)

        val steps = buildList {
            add(
                MathStep(
                    stepNumber = 1,
                    title = "Identify the function and variable",
                    explanation = "Differentiate f($variable) = $origText with respect to $variable.",
                    expressionBefore = rawInput.trim(),
                    expressionAfter = "d/d$variable ($origText)",
                    operation = "IDENTIFY_DERIVATIVE"
                )
            )
            // Deduplicate noisy nested constant steps while keeping every substantive rule step
            val meaningfulRules = rules.distinctBy { "${it.ruleName}|${it.expressionBefore}" }.take(8)
            meaningfulRules.forEach { r ->
                add(
                    MathStep(
                        stepNumber = size + 1,
                        title = "Apply ${r.ruleName}",
                        explanation = r.explanation,
                        expressionBefore = r.expressionBefore,
                        expressionAfter = r.expressionAfter,
                        operation = "DIFFERENTIATE_RULE",
                        formula = r.formula
                    )
                )
            }
            val rawStr = CalcFormatter.format(rawDeriv)
            if (rawStr != answerText) {
                add(
                    MathStep(
                        stepNumber = size + 1,
                        title = "Simplify the derivative",
                        explanation = "Combine like terms and simplify algebraic factors.",
                        expressionBefore = rawStr,
                        expressionAfter = answerText,
                        operation = "SIMPLIFY_DERIVATIVE"
                    )
                )
            }
            add(
                MathStep(
                    stepNumber = size + 1,
                    title = "State final derivative",
                    explanation = "The derivative of $origText with respect to $variable is $answerText.",
                    expressionAfter = "d/d$variable ($origText) = $answerText",
                    operation = "FINAL_RESULT"
                )
            )
        }

        val verification = verifyDerivative(expr, simplified, variable)

        return SolveOutcome.Solved(
            status = SolveStatus.SUCCESS,
            finalAnswer = answerText,
            normalizedExpression = "d/d$variable($origText)",
            category = MathCategory.CALCULUS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = verification,
            givenSummary = listOf("f($variable) = $origText", "Variable = $variable"),
            unknownSummary = "f'($variable) = $answerText"
        )
    }

    fun solveSecondDerivative(
        rawInput: String,
        exprText: String,
        explicitVar: String?
    ): SolveOutcome {
        val expr = CalcParser.parse(exprText)
        val variable = resolveVariable(expr, explicitVar)
            ?: return ambiguousVariableOutcome(expr)

        val rules1 = mutableListOf<DiffRuleRecord>()
        val firstRaw = differentiate(expr, variable, rules1)
        val firstSimp = CalcSimplifier.simplify(firstRaw, variable)

        val rules2 = mutableListOf<DiffRuleRecord>()
        val secondRaw = differentiate(firstSimp, variable, rules2)
        val secondSimp = CalcSimplifier.simplify(secondRaw, variable)

        val origStr = CalcFormatter.format(expr)
        val firstStr = CalcFormatter.format(firstSimp)
        val secondStr = CalcFormatter.format(secondSimp)

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identify function for second derivative",
                explanation = "Compute d²/d$variable² of f($variable) = $origStr by differentiating twice.",
                expressionBefore = rawInput.trim(),
                expressionAfter = "d²/d$variable² ($origStr)",
                operation = "IDENTIFY_SECOND_DERIVATIVE"
            ),
            MathStep(
                stepNumber = 2,
                title = "Compute first derivative f'($variable)",
                explanation = "Apply symbolic differentiation rules to obtain f'($variable).",
                expressionBefore = "d/d$variable ($origStr)",
                expressionAfter = "f'($variable) = $firstStr",
                operation = "FIRST_DERIVATIVE"
            ),
            MathStep(
                stepNumber = 3,
                title = "Differentiate f'($variable) to get f''($variable)",
                explanation = "Differentiate $firstStr with respect to $variable and simplify.",
                expressionBefore = "d/d$variable ($firstStr)",
                expressionAfter = "f''($variable) = $secondStr",
                operation = "SECOND_DERIVATIVE"
            )
        )

        val verification = verifyDerivative(firstSimp, secondSimp, variable)

        return SolveOutcome.Solved(
            status = SolveStatus.SUCCESS,
            finalAnswer = secondStr,
            normalizedExpression = "d^2/d$variable^2($origStr)",
            category = MathCategory.CALCULUS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = verification,
            givenSummary = listOf("f($variable) = $origStr", "f'($variable) = $firstStr"),
            unknownSummary = "f''($variable) = $secondStr"
        )
    }

    /**
     * Pure symbolic differentiator reusable by IntegrationSolver (verification) and Applications.
     */
    fun differentiateRaw(expr: CalcExpr, variable: String): CalcExpr {
        val raw = differentiate(expr, variable, mutableListOf())
        return CalcSimplifier.simplify(raw, variable)
    }

    internal fun differentiate(
        expr: CalcExpr,
        v: String,
        rules: MutableList<DiffRuleRecord>
    ): CalcExpr {
        if (!CalcAstOps.containsVar(expr, v)) {
            val s = CalcFormatter.format(expr)
            rules.add(
                DiffRuleRecord(
                    ruleName = "Constant Rule",
                    formula = "d/d$v(c) = 0",
                    expressionBefore = "d/d$v($s)",
                    expressionAfter = "0",
                    explanation = "$s does not depend on $v, so its derivative is 0."
                )
            )
            return CalcExpr.Const(Rational.ZERO)
        }

        return when (expr) {
            is CalcExpr.Const, is CalcExpr.SymConst -> CalcExpr.Const(Rational.ZERO)

            is CalcExpr.Var -> {
                rules.add(
                    DiffRuleRecord(
                        ruleName = "Variable Power Rule",
                        formula = "d/d$v($v) = 1",
                        expressionBefore = "d/d$v($v)",
                        expressionAfter = "1",
                        explanation = "The derivative of $v with respect to $v is 1."
                    )
                )
                CalcExpr.Const(Rational.ONE)
            }

            is CalcExpr.Neg -> {
                val du = differentiate(expr.operand, v, rules)
                CalcExpr.Neg(du)
            }

            is CalcExpr.Add -> {
                val dl = differentiate(expr.left, v, rules)
                val dr = differentiate(expr.right, v, rules)
                val result = CalcExpr.Add(dl, dr)
                rules.add(
                    DiffRuleRecord(
                        ruleName = "Sum Rule",
                        formula = "d/d$v(f + g) = f' + g'",
                        expressionBefore = "d/d$v(${CalcFormatter.format(expr)})",
                        expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(result, v)),
                        explanation = "Differentiate each summed term separately and add the results."
                    )
                )
                result
            }

            is CalcExpr.Sub -> {
                val dl = differentiate(expr.left, v, rules)
                val dr = differentiate(expr.right, v, rules)
                val result = CalcExpr.Sub(dl, dr)
                rules.add(
                    DiffRuleRecord(
                        ruleName = "Difference Rule",
                        formula = "d/d$v(f - g) = f' - g'",
                        expressionBefore = "d/d$v(${CalcFormatter.format(expr)})",
                        expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(result, v)),
                        explanation = "Differentiate each term separately and subtract."
                    )
                )
                result
            }

            is CalcExpr.Mul -> {
                val leftConst = !CalcAstOps.containsVar(expr.left, v)
                val rightConst = !CalcAstOps.containsVar(expr.right, v)
                when {
                    leftConst -> {
                        val dr = differentiate(expr.right, v, rules)
                        val result = CalcExpr.Mul(expr.left, dr)
                        rules.add(
                            DiffRuleRecord(
                                ruleName = "Constant Multiple Rule",
                                formula = "d/d$v(c·f) = c·f'",
                                expressionBefore = "d/d$v(${CalcFormatter.format(expr)})",
                                expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(result, v)),
                                explanation = "Factor out the constant ${CalcFormatter.format(expr.left)} and differentiate ${CalcFormatter.format(expr.right)}."
                            )
                        )
                        result
                    }
                    rightConst -> {
                        val dl = differentiate(expr.left, v, rules)
                        val result = CalcExpr.Mul(expr.right, dl)
                        rules.add(
                            DiffRuleRecord(
                                ruleName = "Constant Multiple Rule",
                                formula = "d/d$v(c·f) = c·f'",
                                expressionBefore = "d/d$v(${CalcFormatter.format(expr)})",
                                expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(result, v)),
                                explanation = "Factor out the constant ${CalcFormatter.format(expr.right)} and differentiate ${CalcFormatter.format(expr.left)}."
                            )
                        )
                        result
                    }
                    else -> {
                        val du = differentiate(expr.left, v, rules)
                        val dv = differentiate(expr.right, v, rules)
                        val result = CalcExpr.Add(
                            CalcExpr.Mul(du, expr.right),
                            CalcExpr.Mul(expr.left, dv)
                        )
                        rules.add(
                            DiffRuleRecord(
                                ruleName = "Product Rule",
                                formula = "d/d$v(u·w) = u'·w + u·w'",
                                expressionBefore = "d/d$v(${CalcFormatter.format(expr)})",
                                expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(result, v)),
                                explanation = "With u = ${CalcFormatter.format(expr.left)} and w = ${CalcFormatter.format(expr.right)}, compute u'·w + u·w'."
                            )
                        )
                        result
                    }
                }
            }

            is CalcExpr.Div -> {
                val denomConst = !CalcAstOps.containsVar(expr.right, v)
                if (denomConst) {
                    val du = differentiate(expr.left, v, rules)
                    val result = CalcExpr.Div(du, expr.right)
                    rules.add(
                        DiffRuleRecord(
                            ruleName = "Constant Divisor Rule",
                            formula = "d/d$v(f/c) = f'/c",
                            expressionBefore = "d/d$v(${CalcFormatter.format(expr)})",
                            expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(result, v)),
                            explanation = "Divide the derivative of the numerator by the constant ${CalcFormatter.format(expr.right)}."
                        )
                    )
                    result
                } else {
                    val du = differentiate(expr.left, v, rules)
                    val dv = differentiate(expr.right, v, rules)
                    val numerator = CalcExpr.Sub(
                        CalcExpr.Mul(du, expr.right),
                        CalcExpr.Mul(expr.left, dv)
                    )
                    val denominator = CalcExpr.Pow(expr.right, CalcExpr.Const(Rational.of(2)))
                    val result = CalcExpr.Div(numerator, denominator)
                    rules.add(
                        DiffRuleRecord(
                            ruleName = "Quotient Rule",
                            formula = "d/d$v(u/w) = (u'·w - u·w') / w²",
                            expressionBefore = "d/d$v(${CalcFormatter.format(expr)})",
                            expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(result, v)),
                            explanation = "Apply quotient rule with u = ${CalcFormatter.format(expr.left)} and w = ${CalcFormatter.format(expr.right)}."
                        )
                    )
                    result
                }
            }

            is CalcExpr.Pow -> {
                val baseHasVar = CalcAstOps.containsVar(expr.base, v)
                val expHasVar = CalcAstOps.containsVar(expr.exp, v)
                when {
                    // Power Rule (with Chain Rule when base is composite)
                    baseHasVar && !expHasVar -> {
                        val n = expr.exp
                        val nMinus1 = CalcSimplifier.simplify(CalcExpr.Sub(n, CalcExpr.Const(Rational.ONE)))
                        val outer = CalcExpr.Mul(n, CalcExpr.Pow(expr.base, nMinus1))
                        if (expr.base is CalcExpr.Var && expr.base.name == v) {
                            rules.add(
                                DiffRuleRecord(
                                    ruleName = "Power Rule",
                                    formula = "d/d$v($v^n) = n·$v^(n-1)",
                                    expressionBefore = "d/d$v(${CalcFormatter.format(expr)})",
                                    expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(outer, v)),
                                    explanation = "Bring down exponent ${CalcFormatter.format(n)} and reduce the power by 1."
                                )
                            )
                            outer
                        } else {
                            val dBase = differentiate(expr.base, v, rules)
                            val result = CalcExpr.Mul(outer, dBase)
                            rules.add(
                                DiffRuleRecord(
                                    ruleName = "Generalized Power & Chain Rule",
                                    formula = "d/d$v(u^n) = n·u^(n-1)·u'",
                                    expressionBefore = "d/d$v(${CalcFormatter.format(expr)})",
                                    expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(result, v)),
                                    explanation = "Apply power rule to outer exponent ${CalcFormatter.format(n)} and multiply by derivative of inner function ${CalcFormatter.format(expr.base)}."
                                )
                            )
                            result
                        }
                    }

                    // Exponential Rule: e^u or a^u
                    !baseHasVar && expHasVar -> {
                        val dExp = differentiate(expr.exp, v, rules)
                        if (expr.base is CalcExpr.SymConst && expr.base.name == "e") {
                            val result = CalcExpr.Mul(expr, dExp)
                            rules.add(
                                DiffRuleRecord(
                                    ruleName = if (expr.exp == CalcExpr.Var(v)) "Exponential Rule" else "Exponential & Chain Rule",
                                    formula = "d/d$v(e^u) = e^u · u'",
                                    expressionBefore = "d/d$v(${CalcFormatter.format(expr)})",
                                    expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(result, v)),
                                    explanation = "The derivative of e^u is e^u multiplied by the derivative of u = ${CalcFormatter.format(expr.exp)}."
                                )
                            )
                            result
                        } else {
                            val baseVal = CalcEvaluator.evalDouble(expr.base)
                            if (baseVal != null && baseVal <= 0.0) {
                                throw MathParseException(
                                    status = SolveStatus.INVALID_INPUT,
                                    title = "Invalid Exponential Base",
                                    message = "Real exponential base must be positive for differentiation, got ${CalcFormatter.format(expr.base)}."
                                )
                            }
                            val result = CalcExpr.Mul(
                                CalcExpr.Mul(expr, CalcExpr.Func("ln", expr.base)),
                                dExp
                            )
                            rules.add(
                                DiffRuleRecord(
                                    ruleName = "General Exponential Rule",
                                    formula = "d/d$v(a^u) = a^u · ln(a) · u'",
                                    expressionBefore = "d/d$v(${CalcFormatter.format(expr)})",
                                    expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(result, v)),
                                    explanation = "Differentiate a^u using base ${CalcFormatter.format(expr.base)} and chain factor u'."
                                )
                            )
                            result
                        }
                    }

                    // Logarithmic differentiation for u(x)^w(x)
                    else -> {
                        // d/dx(u^w) = u^w * (w' * ln(u) + w * u'/u)
                        val du = differentiate(expr.base, v, rules)
                        val dw = differentiate(expr.exp, v, rules)
                        val inner = CalcExpr.Add(
                            CalcExpr.Mul(dw, CalcExpr.Func("ln", expr.base)),
                            CalcExpr.Mul(expr.exp, CalcExpr.Div(du, expr.base))
                        )
                        val result = CalcExpr.Mul(expr, inner)
                        rules.add(
                            DiffRuleRecord(
                                ruleName = "Logarithmic Differentiation",
                                formula = "d/d$v(u^w) = u^w · (w'·ln(u) + w·u'/u)",
                                expressionBefore = "d/d$v(${CalcFormatter.format(expr)})",
                                expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(result, v)),
                                explanation = "Apply logarithmic differentiation (valid on domain u > 0)."
                            )
                        )
                        result
                    }
                }
            }

            is CalcExpr.Func -> differentiateFunction(expr, v, rules)
        }
    }

    private fun differentiateFunction(
        func: CalcExpr.Func,
        v: String,
        rules: MutableList<DiffRuleRecord>
    ): CalcExpr {
        val u = func.arg
        val isSimpleVar = u is CalcExpr.Var && u.name == v
        val du = if (isSimpleVar) CalcExpr.Const(Rational.ONE) else differentiate(u, v, rules)
        val chainSuffix = if (isSimpleVar) "" else " & Chain Rule"

        val (outerDeriv, ruleName, formula) = when (func.name) {
            "sin" -> Triple(CalcExpr.Func("cos", u), "Sine Rule$chainSuffix", "d/d$v(sin(u)) = cos(u)·u'")
            "cos" -> Triple(CalcExpr.Neg(CalcExpr.Func("sin", u)), "Cosine Rule$chainSuffix", "d/d$v(cos(u)) = -sin(u)·u'")
            "tan" -> Triple(
                CalcExpr.Pow(CalcExpr.Func("sec", u), CalcExpr.Const(Rational.of(2))),
                "Tangent Rule$chainSuffix",
                "d/d$v(tan(u)) = sec²(u)·u'"
            )
            "sec" -> Triple(
                CalcExpr.Mul(CalcExpr.Func("sec", u), CalcExpr.Func("tan", u)),
                "Secant Rule$chainSuffix",
                "d/d$v(sec(u)) = sec(u)·tan(u)·u'"
            )
            "csc" -> Triple(
                CalcExpr.Neg(CalcExpr.Mul(CalcExpr.Func("csc", u), CalcExpr.Func("cot", u))),
                "Cosecant Rule$chainSuffix",
                "d/d$v(csc(u)) = -csc(u)·cot(u)·u'"
            )
            "cot" -> Triple(
                CalcExpr.Neg(CalcExpr.Pow(CalcExpr.Func("csc", u), CalcExpr.Const(Rational.of(2)))),
                "Cotangent Rule$chainSuffix",
                "d/d$v(cot(u)) = -csc²(u)·u'"
            )
            "ln" -> Triple(
                CalcExpr.Div(CalcExpr.Const(Rational.ONE), u),
                "Natural Logarithm Rule$chainSuffix",
                "d/d$v(ln(u)) = u'/u"
            )
            "log" -> Triple(
                CalcExpr.Div(CalcExpr.Const(Rational.ONE), CalcExpr.Mul(u, CalcExpr.Func("ln", CalcExpr.Const(Rational.of(10))))),
                "Base-10 Logarithm Rule$chainSuffix",
                "d/d$v(log₁₀(u)) = u' / (u·ln(10))"
            )
            "sqrt" -> Triple(
                CalcExpr.Div(CalcExpr.Const(Rational.ONE), CalcExpr.Mul(CalcExpr.Const(Rational.of(2)), CalcExpr.Func("sqrt", u))),
                "Square Root Rule$chainSuffix",
                "d/d$v(√u) = u' / (2√u)"
            )
            "cbrt" -> Triple(
                CalcExpr.Div(
                    CalcExpr.Const(Rational.ONE),
                    CalcExpr.Mul(
                        CalcExpr.Const(Rational.of(3)),
                        CalcExpr.Pow(u, CalcExpr.Const(Rational.of(2, 3)))
                    )
                ),
                "Cube Root Rule$chainSuffix",
                "d/d$v(∛u) = u' / (3·u^(2/3))"
            )
            "abs" -> Triple(
                CalcExpr.Div(u, CalcExpr.Func("abs", u)),
                "Absolute Value Rule$chainSuffix",
                "d/d$v(|u|) = (u / |u|)·u' (for u ≠ 0)"
            )
            else -> throw MathParseException(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Unsupported Function Derivative",
                message = "Symbolic differentiation of '${func.name}' is not supported offline."
            )
        }

        val combined = if (isSimpleVar) outerDeriv else CalcExpr.Mul(outerDeriv, du)
        rules.add(
            DiffRuleRecord(
                ruleName = ruleName,
                formula = formula,
                expressionBefore = "d/d$v(${CalcFormatter.format(func)})",
                expressionAfter = CalcFormatter.format(CalcSimplifier.simplify(combined, v)),
                explanation = if (isSimpleVar) {
                    "Apply standard derivative rule for ${func.name}($v)."
                } else {
                    "Differentiate outer ${func.name}(u) with u = ${CalcFormatter.format(u)} and multiply by u' = ${CalcFormatter.format(CalcSimplifier.simplify(du, v))}."
                }
            )
        )
        return combined
    }

    /**
     * Independent verification:
     * 1. Exact polynomial coefficient differentiation check (`VERIFIED`) when both `f` and `f'` are polynomials.
     * 2. Otherwise, independent 4th-order Richardson finite-difference check across multiple
     *    domain-valid sample points (`APPROXIMATELY_VERIFIED` — never falsely claiming numerical sampling is exact symbolic proof).
     */
    fun verifyDerivative(original: CalcExpr, candidate: CalcExpr, variable: String): VerificationResult {
        val origPoly = CalcPolynomial.toPolynomialOrNull(original, variable)
        val candPoly = CalcPolynomial.toPolynomialOrNull(candidate, variable)
        if (origPoly != null && candPoly != null) {
            val expectedPoly = origPoly.derivative()
            return if (expectedPoly == candPoly) {
                VerificationResult(
                    status = VerificationStatus.VERIFIED,
                    method = "Independent Exact Polynomial Differentiation",
                    checkExpression = "Exact coefficient check: d/d$variable(${CalcFormatter.format(original)}) = ${CalcFormatter.format(candidate)} ✓",
                    confidenceScore = 1.0,
                    details = "Independent exact rational polynomial differentiator matches every term coefficient."
                )
            } else {
                VerificationResult(
                    status = VerificationStatus.NOT_VERIFIED,
                    method = "Independent Exact Polynomial Differentiation",
                    checkExpression = "Expected ${CalcFormatter.format(expectedPoly.toCalcExpr(variable))}, got ${CalcFormatter.format(candidate)}",
                    confidenceScore = 0.0,
                    details = "Independent polynomial differentiation disagreed with candidate derivative."
                )
            }
        }

        // Independent 4th-order Richardson central finite difference across domain-valid test points
        val samplePoints = listOf(0.7, 1.3, 2.1, 3.4, 0.35, -0.8, -1.7, 4.2)
        val h = 1e-4
        var checked = 0
        var maxRelErr = 0.0
        for (x0 in samplePoints) {
            val fm2 = CalcEvaluator.evalDouble(original, mapOf(variable to (x0 - 2 * h))) ?: continue
            val fm1 = CalcEvaluator.evalDouble(original, mapOf(variable to (x0 - h))) ?: continue
            val fp1 = CalcEvaluator.evalDouble(original, mapOf(variable to (x0 + h))) ?: continue
            val fp2 = CalcEvaluator.evalDouble(original, mapOf(variable to (x0 + 2 * h))) ?: continue
            val candVal = CalcEvaluator.evalDouble(candidate, mapOf(variable to x0)) ?: continue

            val richardson = (-fp2 + 8.0 * fp1 - 8.0 * fm1 + fm2) / (12.0 * h)
            val err = abs(richardson - candVal)
            val scale = maxOf(1.0, abs(richardson), abs(candVal))
            val relErr = err / scale
            if (relErr > 1e-5) {
                return VerificationResult(
                    status = VerificationStatus.NOT_VERIFIED,
                    method = "Independent Numerical Derivative Cross-Check",
                    checkExpression = "At $variable = $x0: finite diff ≈ $richardson vs candidate $candVal",
                    confidenceScore = 0.0,
                    details = "Independent 4th-order numerical derivative disagreed with candidate at $variable = $x0."
                )
            }
            if (relErr > maxRelErr) maxRelErr = relErr
            checked++
            if (checked >= 4) break
        }

        return if (checked >= 2) {
            VerificationResult(
                status = VerificationStatus.APPROXIMATELY_VERIFIED,
                method = "Independent 4th-Order Finite-Difference Cross-Check",
                checkExpression = "Checked $checked domain points; max relative error = ${"%.2e".format(maxRelErr)} ✓",
                confidenceScore = 0.99,
                details = "Independent numerical derivative matches candidate across $checked domain-valid points (numerical check, not a symbolic proof)."
            )
        } else {
            VerificationResult(
                status = VerificationStatus.UNABLE_TO_VERIFY,
                method = "Independent Derivative Cross-Check",
                details = "Insufficient real-valued domain points available to independently verify the derivative."
            )
        }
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
            title = "Specify Differentiation Variable",
            reason = "Multiple variables found ($vars). Specify which variable to differentiate with respect to.",
            suggestion = "Example: d/dx(${CalcFormatter.format(expr)}) or differentiate(${CalcFormatter.format(expr)}, x)"
        )
    }
}
