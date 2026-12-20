package com.mathgenius.math.engine.symbolic

import com.mathgenius.math.engine.evaluator.NumericEvaluator
import com.mathgenius.math.engine.formatter.SolutionFormatter
import com.mathgenius.math.engine.number.MonomialKey
import com.mathgenius.math.engine.number.Polynomial
import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.engine.parser.AlgebraIntent
import com.mathgenius.math.engine.parser.BinaryOp
import com.mathgenius.math.engine.parser.MathAstUtils
import com.mathgenius.math.engine.parser.MathExpr
import com.mathgenius.math.engine.parser.MathParseException
import com.mathgenius.math.engine.parser.ParsedCommand
import com.mathgenius.math.engine.parser.UnaryOp
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveStatus
import java.math.BigInteger

data class AlgebraSolveResult(
    val finalAnswer: String,
    val resultingPolynomial: Polynomial?,
    val evaluatedRational: Rational?,
    val alternateForms: List<String>,
    val steps: List<MathStep>
)

data class QuadraticFactorization(
    val leadingGcf: Rational,
    val factoredForm: String,
    val p: BigInteger,
    val q: BigInteger,
    val r: BigInteger,
    val s: BigInteger
)

/**
 * Exact symbolic polynomial processor over [Rational] coefficients.
 *
 * Supports:
 * - Converting AST expressions into canonical [Polynomial]s
 * - Like-term simplification
 * - Expansion of products and positive integer powers
 * - Basic factorization (GCF, difference of squares, rational-root quadratics)
 * - Exact algebraic substitution
 */
class SymbolicAlgebraProcessor(
    private val numericEvaluator: NumericEvaluator = NumericEvaluator()
) {

    fun toPolynomial(expr: MathExpr): Polynomial {
        return when (expr) {
            is MathExpr.NumberNode -> Polynomial.constant(expr.value)
            is MathExpr.MixedFractionNode -> Polynomial.constant(expr.toImproperRational())
            is MathExpr.VariableNode -> Polynomial.variable(expr.name)
            is MathExpr.UnaryOpNode -> when (expr.op) {
                UnaryOp.PLUS -> toPolynomial(expr.operand)
                UnaryOp.NEGATE -> -toPolynomial(expr.operand)
                UnaryOp.PERCENT -> toPolynomial(expr.operand) / Rational.HUNDRED
            }
            is MathExpr.BinaryOpNode -> {
                val left = toPolynomial(expr.left)
                val right = toPolynomial(expr.right)
                when (expr.op) {
                    BinaryOp.ADD -> left + right
                    BinaryOp.SUBTRACT -> left - right
                    BinaryOp.MULTIPLY -> left * right
                    BinaryOp.DIVIDE -> {
                        val scalar = right.constantValueOrNull()
                        if (scalar != null) {
                            if (scalar.isZero) {
                                throw MathParseException(
                                    status = SolveStatus.INVALID_INPUT,
                                    title = "Division by Zero",
                                    message = "Cannot divide an algebraic expression by zero."
                                )
                            }
                            left / scalar
                        } else if (right.terms.size == 1) {
                            // Exact monomial division (quotient exponent rule: a^m / a^n = a^(m-n))
                            divideByMonomialOrThrow(left, right)
                        } else {
                            throw MathParseException(
                                status = SolveStatus.UNSUPPORTED_OPERATION,
                                title = "Rational Algebraic Functions Not Supported Yet",
                                message = "Dividing by a multi-term variable expression is not supported in Phase 2.",
                                suggestion = "Rewrite with numeric denominators (e.g., (1/2)x + 3) or monomials (e.g., x^5 / x^2)."
                            )
                        }
                    }
                    BinaryOp.POWER -> {
                        val expScalar = right.constantValueOrNull()
                            ?: throw MathParseException(
                                status = SolveStatus.UNSUPPORTED_OPERATION,
                                title = "Variable Exponents Not Supported Yet",
                                message = "Exponents containing variables are outside Phase 2 polynomial algebra."
                            )
                        if (!expScalar.isInteger) {
                            throw MathParseException(
                                status = SolveStatus.UNSUPPORTED_OPERATION,
                                title = "Fractional Variable Power Not Supported",
                                message = "Only non-negative integer powers of variable expressions are supported in Phase 2."
                            )
                        }
                        val expInt = expScalar.numerator.intValueExact()
                        if (left.isConstant) {
                            Polynomial.constant(left.constantTerm().pow(expInt))
                        } else {
                            if (expInt < 0) {
                                throw MathParseException(
                                    status = SolveStatus.UNSUPPORTED_OPERATION,
                                    title = "Negative Variable Exponent Not Supported",
                                    message = "Negative exponents on variables (e.g., x^-2) are not supported in Phase 2 polynomial algebra."
                                )
                            }
                            left.pow(expInt)
                        }
                    }
                }
            }
            is MathExpr.FunctionCallNode -> {
                if (MathAstUtils.collectVariables(expr).isNotEmpty()) {
                    throw MathParseException(
                        status = SolveStatus.UNSUPPORTED_OPERATION,
                        title = "Radicals with Variables Not Supported Yet",
                        message = "Algebraic expressions with variables inside '${expr.name}()' are outside Phase 2 scope."
                    )
                }
                val eval = numericEvaluator.evaluate(expr, MathAstUtils.formatExpr(expr), preferDecimal = false)
                val rat = eval.value.asRationalOrNull()
                    ?: throw MathParseException(
                        status = SolveStatus.UNSUPPORTED_OPERATION,
                        title = "Irrational Coefficient in Symbolic Algebra",
                        message = "Symbolic polynomial operations currently require exact rational coefficients."
                    )
                Polynomial.constant(rat)
            }
            is MathExpr.EquationNode -> throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Unexpected Equation",
                message = "Use the equation solver for expressions containing '='."
            )
        }
    }

    fun process(command: ParsedCommand.Algebra): AlgebraSolveResult {
        return when (command.intent) {
            AlgebraIntent.SUBSTITUTE -> processSubstitution(command)
            AlgebraIntent.EXPAND -> processExpand(command)
            AlgebraIntent.FACTOR -> processFactor(command)
            AlgebraIntent.SIMPLIFY -> processSimplify(command)
        }
    }

    private fun processSimplify(command: ParsedCommand.Algebra): AlgebraSolveResult {
        val originalDisplay = MathAstUtils.formatExpr(command.expr)
        val poly = toPolynomial(command.expr)
        val formatted = poly.format(command.hasDecimalLiteral)
        val steps = mutableListOf<MathStep>()

        steps.add(
            MathStep(
                stepNumber = 1,
                title = "Original algebraic expression",
                explanation = "Start with the given expression.",
                expressionAfter = originalDisplay,
                operation = "START"
            )
        )

        if (MathAstUtils.hasExplicitParenthesizedProductOrPower(command.expr)) {
            steps.add(
                MathStep(
                    stepNumber = 2,
                    title = "Expand brackets",
                    explanation = "Apply the distributive property to remove parentheses.",
                    expressionBefore = originalDisplay,
                    expressionAfter = formatted,
                    operation = "EXPAND",
                    formula = "a(b + c) = ab + ac"
                )
            )
        }

        steps.add(
            MathStep(
                stepNumber = steps.size + 1,
                title = "Combine like terms",
                explanation = if (poly.isConstant) {
                    "All variable terms cancel out, leaving a constant value."
                } else {
                    "Group terms with matching variable powers and combine their coefficients."
                },
                expressionBefore = originalDisplay,
                expressionAfter = formatted,
                operation = "COMBINE_LIKE_TERMS"
            )
        )

        // Offer factored form as an alternate representation if cleanly factorable
        val alternates = mutableListOf<String>()
        tryFactorPolynomial(poly)?.let { (factored, _) ->
            if (factored != formatted) {
                alternates.add("Factored form: $factored")
            }
        }

        val renumbered = steps.mapIndexed { idx, s -> s.copy(stepNumber = idx + 1) }
        return AlgebraSolveResult(
            finalAnswer = formatted,
            resultingPolynomial = poly,
            evaluatedRational = poly.constantValueOrNull(),
            alternateForms = alternates,
            steps = renumbered
        )
    }

    private fun processExpand(command: ParsedCommand.Algebra): AlgebraSolveResult {
        val originalDisplay = MathAstUtils.formatExpr(command.expr)
        val poly = toPolynomial(command.expr)
        val expanded = poly.format(command.hasDecimalLiteral)
        val steps = mutableListOf<MathStep>()

        steps.add(
            MathStep(
                stepNumber = 1,
                title = "Original expression",
                explanation = "Start with the expression to expand.",
                expressionAfter = originalDisplay,
                operation = "START"
            )
        )
        steps.add(
            MathStep(
                stepNumber = 2,
                title = "Apply distributive property",
                explanation = "Multiply every term inside the parentheses and expand any powers.",
                expressionBefore = originalDisplay,
                expressionAfter = expanded,
                operation = "EXPAND",
                formula = "(a + b)(c + d) = ac + ad + bc + bd"
            )
        )
        steps.add(
            MathStep(
                stepNumber = 3,
                title = "Combine like terms",
                explanation = "Write the expanded polynomial in standard descending degree order.",
                expressionBefore = originalDisplay,
                expressionAfter = expanded,
                operation = "COMBINE_LIKE_TERMS"
            )
        )

        return AlgebraSolveResult(
            finalAnswer = expanded,
            resultingPolynomial = poly,
            evaluatedRational = poly.constantValueOrNull(),
            alternateForms = emptyList(),
            steps = steps
        )
    }

    private fun processFactor(command: ParsedCommand.Algebra): AlgebraSolveResult {
        val originalDisplay = MathAstUtils.formatExpr(command.expr)
        val poly = toPolynomial(command.expr)
        val standardForm = poly.format(false)
        val steps = mutableListOf<MathStep>()

        steps.add(
            MathStep(
                stepNumber = 1,
                title = "Standard polynomial form",
                explanation = "Write the expression in standard descending degree order.",
                expressionBefore = originalDisplay,
                expressionAfter = standardForm,
                operation = "START"
            )
        )

        val factoredResult = tryFactorPolynomial(poly)
        if (factoredResult != null) {
            val (factoredString, factorSteps) = factoredResult
            factorSteps.forEach { step ->
                steps.add(step.copy(stepNumber = steps.size + 1))
            }
            return AlgebraSolveResult(
                finalAnswer = factoredString,
                resultingPolynomial = poly,
                evaluatedRational = null,
                alternateForms = listOf("Expanded form: $standardForm"),
                steps = steps
            )
        }

        steps.add(
            MathStep(
                stepNumber = 2,
                title = "Irreducible over rational factors",
                explanation = "No non-trivial common factor or integer/rational quadratic factorization exists.",
                expressionBefore = standardForm,
                expressionAfter = standardForm,
                operation = "IRREDUCIBLE"
            )
        )
        return AlgebraSolveResult(
            finalAnswer = standardForm,
            resultingPolynomial = poly,
            evaluatedRational = poly.constantValueOrNull(),
            alternateForms = listOf("Already irreducible over the rationals"),
            steps = steps
        )
    }

    private fun processSubstitution(command: ParsedCommand.Algebra): AlgebraSolveResult {
        val originalDisplay = MathAstUtils.formatExpr(command.expr)
        val poly = toPolynomial(command.expr)
        val evaluatedAssignments = linkedMapOf<String, Rational>()
        for ((varName, valExpr) in command.substitutions) {
            val eval = numericEvaluator.evaluate(valExpr, MathAstUtils.formatExpr(valExpr), command.hasDecimalLiteral)
            val rat = eval.value.asRationalOrNull()
                ?: throw MathParseException(
                    status = SolveStatus.UNSUPPORTED_OPERATION,
                    title = "Non-Rational Substitution Value",
                    message = "Substitution values must evaluate to exact rational numbers."
                )
            evaluatedAssignments[varName] = rat
        }

        val steps = mutableListOf<MathStep>()
        val assignmentLabel = evaluatedAssignments.entries.joinToString(", ") { (k, v) ->
            "$k = ${v.formatPreferred(command.hasDecimalLiteral)}"
        }

        steps.add(
            MathStep(
                stepNumber = 1,
                title = "Original expression and values",
                explanation = "Substitute $assignmentLabel into $originalDisplay.",
                expressionAfter = "$originalDisplay  ($assignmentLabel)",
                operation = "START"
            )
        )

        val substitutedDisplay = formatSubstituted(command.expr, evaluatedAssignments, command.hasDecimalLiteral)
        steps.add(
            MathStep(
                stepNumber = 2,
                title = "Substitute variable values",
                explanation = "Replace each variable with its assigned value.",
                expressionBefore = originalDisplay,
                expressionAfter = substitutedDisplay,
                operation = "SUBSTITUTE"
            )
        )

        val remainingVars = poly.variables - evaluatedAssignments.keys
        return if (remainingVars.isEmpty()) {
            val result = poly.evaluate(evaluatedAssignments)
            val (answer, alts) = SolutionFormatter.formatRationalAnswer(result, command.hasDecimalLiteral)
            steps.add(
                MathStep(
                    stepNumber = 3,
                    title = "Evaluate arithmetic result",
                    explanation = "Simplify the substituted expression using order of operations.",
                    expressionBefore = substitutedDisplay,
                    expressionAfter = answer,
                    operation = "EVALUATE"
                )
            )
            AlgebraSolveResult(
                finalAnswer = answer,
                resultingPolynomial = Polynomial.constant(result),
                evaluatedRational = result,
                alternateForms = alts,
                steps = steps
            )
        } else {
            // Partial substitution
            val partialTerms = linkedMapOf<MonomialKey, Rational>()
            for ((key, coeff) in poly.terms) {
                var nextCoeff = coeff
                val keptPowers = sortedMapOf<String, Int>()
                for ((varName, exp) in key.powers) {
                    val assigned = evaluatedAssignments[varName]
                    if (assigned != null) {
                        nextCoeff *= assigned.pow(exp)
                    } else {
                        keptPowers[varName] = exp
                    }
                }
                if (!nextCoeff.isZero) {
                    val newKey = MonomialKey(keptPowers)
                    partialTerms[newKey] = (partialTerms[newKey] ?: Rational.ZERO) + nextCoeff
                }
            }
            val reducedPoly = Polynomial.ofTerms(partialTerms)
            val answer = reducedPoly.format(command.hasDecimalLiteral)
            steps.add(
                MathStep(
                    stepNumber = 3,
                    title = "Simplify partially substituted expression",
                    explanation = "Combine coefficients after substituting the provided variables.",
                    expressionBefore = substitutedDisplay,
                    expressionAfter = answer,
                    operation = "SIMPLIFY"
                )
            )
            AlgebraSolveResult(
                finalAnswer = answer,
                resultingPolynomial = reducedPoly,
                evaluatedRational = reducedPoly.constantValueOrNull(),
                alternateForms = emptyList(),
                steps = steps
            )
        }
    }

    /**
     * Attempts basic factorization for:
     * 1. Univariate integer/rational quadratics (`ax² + bx + c = k(px + q)(rx + s)`)
     * 2. Difference of squares (`a²x² - b² = (ax - b)(ax + b)`)
     * 3. Common numerical and variable GCF extraction (`6x + 9 = 3(2x + 3)`, `x² + 4x = x(x + 4)`)
     */
    fun tryFactorPolynomial(poly: Polynomial): Pair<String, List<MathStep>>? {
        if (poly.isZero || poly.isConstant) return null
        val vars = poly.variables
        if (vars.size != 1) return tryFactorCommonGcf(poly)

        val v = vars.first()
        val degree = poly.totalDegree

        if (degree == 2) {
            factorUnivariateQuadratic(poly, v)?.let { qf ->
                val steps = listOf(
                    MathStep(
                        stepNumber = 0,
                        title = "Factor quadratic expression",
                        explanation = "Find linear factors whose product equals ${poly.format()}.",
                        expressionBefore = poly.format(),
                        expressionAfter = qf.factoredForm,
                        operation = "FACTOR_QUADRATIC",
                        formula = "ax² + bx + c = (px + q)(rx + s)"
                    )
                )
                return qf.factoredForm to steps
            }
        }

        return tryFactorCommonGcf(poly)
    }

    /**
     * Factors a univariate quadratic `a*v^2 + b*v + c` over the rationals if `b^2 - 4ac` is a perfect square.
     */
    fun factorUnivariateQuadratic(poly: Polynomial, v: String): QuadraticFactorization? {
        val a = poly.coefficientOf(v, 2)
        val b = poly.coefficientOf(v, 1)
        val c = poly.constantTerm()
        if (a.isZero) return null

        // Clear denominators so we work with integer coefficients A*v^2 + B*v + C
        val commonDen = lcm(lcm(a.denominator, b.denominator), c.denominator)
        val intA = (a * Rational.of(commonDen)).numerator
        val intB = (b * Rational.of(commonDen)).numerator
        val intC = (c * Rational.of(commonDen)).numerator

        var gcf = intA.abs().gcd(intB.abs()).gcd(intC.abs())
        if (intA < BigInteger.ZERO) gcf = gcf.negate()
        val primA = intA.divide(gcf)
        val primB = intB.divide(gcf)
        val primC = intC.divide(gcf)
        val leadingScale = Rational.of(gcf, commonDen)

        // Special case: c == 0 -> x(ax + b)
        if (primC == BigInteger.ZERO) {
            val inner = formatLinearFactor(primA, primB, v)
            val prefix = formatLeadingPrefix(leadingScale)
            val factored = "$prefix$v($inner)"
            return QuadraticFactorization(leadingScale, factored, BigInteger.ONE, BigInteger.ZERO, primA, primB)
        }

        // Discriminant must be a non-negative perfect square for rational factorization
        val disc = primB.multiply(primB).subtract(BigInteger.valueOf(4).multiply(primA).multiply(primC))
        if (disc < BigInteger.ZERO) return null
        val sqrtDisc = RadicalSimplifier.integerSqrt(disc)
        if (sqrtDisc.multiply(sqrtDisc) != disc) return null

        // Rational roots: r1 = (-B + sqrtD) / (2A), r2 = (-B - sqrtD) / (2A)
        val twoA = BigInteger.valueOf(2).multiply(primA)
        val root1 = Rational.of(primB.negate().add(sqrtDisc), twoA)
        val root2 = Rational.of(primB.negate().subtract(sqrtDisc), twoA)

        // Each root = -q/p corresponds to primitive factor (p*v + q) with p > 0
        val p = root1.denominator
        val q = root1.numerator.negate()
        val r = root2.denominator
        val s = root2.numerator.negate()

        val f1 = formatLinearFactor(p, q, v)
        val f2 = formatLinearFactor(r, s, v)
        val prefix = formatLeadingPrefix(leadingScale)
        val factored = if (f1 == f2) {
            "$prefix($f1)²"
        } else {
            "$prefix($f1)($f2)"
        }
        return QuadraticFactorization(leadingScale, factored, p, q, r, s)
    }

    private fun tryFactorCommonGcf(poly: Polynomial): Pair<String, List<MathStep>>? {
        if (poly.terms.size < 2) return null
        // All coefficients must be integers for clean GCF factoring
        if (poly.terms.values.any { !it.isInteger }) return null

        val numericGcd = poly.terms.values
            .map { it.numerator.abs() }
            .reduce { acc, v -> acc.gcd(v) }

        // Common variable powers present in every term
        val firstVars = poly.terms.keys.first().powers.keys
        val commonVarPowers = sortedMapOf<String, Int>()
        for (varName in firstVars) {
            val minExp = poly.terms.keys.minOfOrNull { it.powers[varName] ?: 0 } ?: 0
            if (minExp > 0) commonVarPowers[varName] = minExp
        }

        if (numericGcd == BigInteger.ONE && commonVarPowers.isEmpty()) return null

        val reducedTerms = linkedMapOf<MonomialKey, Rational>()
        for ((key, coeff) in poly.terms) {
            val newPowers = sortedMapOf<String, Int>()
            for ((varName, exp) in key.powers) {
                val rem = exp - (commonVarPowers[varName] ?: 0)
                if (rem > 0) newPowers[varName] = rem
            }
            reducedTerms[MonomialKey(newPowers)] = Rational.of(coeff.numerator.divide(numericGcd))
        }

        val innerPoly = Polynomial.ofTerms(reducedTerms)
        val gcfMonomial = MonomialKey(commonVarPowers).format()
        val gcfLabel = when {
            numericGcd == BigInteger.ONE -> gcfMonomial
            gcfMonomial.isEmpty() -> numericGcd.toString()
            else -> "$numericGcd$gcfMonomial"
        }
        val factored = "$gcfLabel(${innerPoly.format()})"
        val step = MathStep(
            stepNumber = 0,
            title = "Factor out greatest common factor (GCF)",
            explanation = "Extract the common factor $gcfLabel from every term.",
            expressionBefore = poly.format(),
            expressionAfter = factored,
            operation = "FACTOR_GCF",
            formula = "ab + ac = a(b + c)"
        )
        return factored to listOf(step)
    }

    private fun formatLinearFactor(p: BigInteger, q: BigInteger, v: String): String {
        val pv = if (p == BigInteger.ONE) v else "${p}$v"
        return when {
            q == BigInteger.ZERO -> pv
            q > BigInteger.ZERO -> "$pv + $q"
            else -> "$pv - ${q.abs()}"
        }
    }

    private fun formatLeadingPrefix(scale: Rational): String = when {
        scale == Rational.ONE -> ""
        scale == Rational.NEG_ONE -> "-"
        scale.isInteger -> scale.numerator.toString()
        else -> "(${scale.toExactString()})"
    }

    private fun formatSubstituted(
        expr: MathExpr,
        assignments: Map<String, Rational>,
        preferDecimal: Boolean
    ): String = when (expr) {
        is MathExpr.VariableNode -> {
            val v = assignments[expr.name]
            if (v != null) "(${v.formatPreferred(preferDecimal)})" else expr.name
        }
        is MathExpr.NumberNode -> expr.rawText
        is MathExpr.MixedFractionNode -> expr.formatDisplay()
        is MathExpr.UnaryOpNode -> when (expr.op) {
            UnaryOp.NEGATE -> "-${formatSubstituted(expr.operand, assignments, preferDecimal)}"
            UnaryOp.PLUS -> "+${formatSubstituted(expr.operand, assignments, preferDecimal)}"
            UnaryOp.PERCENT -> "${formatSubstituted(expr.operand, assignments, preferDecimal)}%"
        }
        is MathExpr.BinaryOpNode -> {
            val l = formatSubstituted(expr.left, assignments, preferDecimal)
            val r = formatSubstituted(expr.right, assignments, preferDecimal)
            when (expr.op) {
                BinaryOp.POWER -> "$l^$r"
                BinaryOp.DIVIDE -> "$l/$r"
                BinaryOp.MULTIPLY -> "$l × $r"
                BinaryOp.ADD -> "$l + $r"
                BinaryOp.SUBTRACT -> "$l - $r"
            }
        }
        is MathExpr.FunctionCallNode ->
            "${expr.name}(${expr.arguments.joinToString(", ") { formatSubstituted(it, assignments, preferDecimal) }})"
        is MathExpr.EquationNode ->
            "${formatSubstituted(expr.left, assignments, preferDecimal)} = ${formatSubstituted(expr.right, assignments, preferDecimal)}"
    }

    private fun divideByMonomialOrThrow(dividend: Polynomial, divisor: Polynomial): Polynomial {
        val (divKey, divCoeff) = divisor.terms.entries.first()
        if (divCoeff.isZero) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Division by Zero",
                message = "Cannot divide an algebraic expression by zero."
            )
        }
        val resultTerms = linkedMapOf<MonomialKey, Rational>()
        for ((termKey, termCoeff) in dividend.terms) {
            val newPowers = sortedMapOf<String, Int>()
            newPowers.putAll(termKey.powers)
            for ((varName, divExp) in divKey.powers) {
                val curExp = newPowers[varName] ?: 0
                if (curExp < divExp) {
                    throw MathParseException(
                        status = SolveStatus.UNSUPPORTED_OPERATION,
                        title = "Rational Algebraic Functions Not Supported Yet",
                        message = "Division leaves negative variable exponent for '$varName', which is outside Phase 2 polynomial algebra."
                    )
                }
                val rem = curExp - divExp
                if (rem > 0) newPowers[varName] = rem else newPowers.remove(varName)
            }
            val nextKey = MonomialKey(newPowers)
            val nextCoeff = termCoeff / divCoeff
            if (!nextCoeff.isZero) {
                resultTerms[nextKey] = (resultTerms[nextKey] ?: Rational.ZERO) + nextCoeff
            }
        }
        return Polynomial.ofTerms(resultTerms)
    }

    private fun lcm(a: BigInteger, b: BigInteger): BigInteger {
        if (a == BigInteger.ZERO || b == BigInteger.ZERO) return BigInteger.ONE
        return a.divide(a.gcd(b)).multiply(b).abs()
    }
}
