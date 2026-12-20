package com.mathgenius.math.engine.solver

import com.mathgenius.math.engine.formatter.SolutionFormatter
import com.mathgenius.math.engine.number.ExactQuadraticRoot
import com.mathgenius.math.engine.number.Polynomial
import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.engine.number.SimplifiedRadical
import com.mathgenius.math.engine.parser.MathAstUtils
import com.mathgenius.math.engine.parser.MathParseException
import com.mathgenius.math.engine.parser.ParsedCommand
import com.mathgenius.math.engine.symbolic.SymbolicAlgebraProcessor
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveStatus
import java.math.BigInteger

data class EquationSolveResult(
    val status: SolveStatus,
    val variableName: String?,
    val finalAnswer: String,
    val alternateForms: List<String>,
    val steps: List<MathStep>,
    val rationalSolutions: List<Rational> = emptyList(),
    val exactRoots: List<ExactQuadraticRoot> = emptyList(),
    val structuredRoots: List<String> = emptyList()
)

/**
 * Deterministic offline equation solver supporting:
 * - Constant numeric identities / contradictions (`5 = 5`, `3 = 4`)
 * - One-variable linear equations (parentheses, variables on both sides, rational/decimal
 *   coefficients, no solution, infinitely many solutions)
 * - One-variable quadratic equations (factorization, completing the square when clean monic,
 *   quadratic formula, discriminant analysis, two real roots, repeated root, complex roots)
 */
class EquationSolver(
    private val algebraProcessor: SymbolicAlgebraProcessor = SymbolicAlgebraProcessor()
) {

    fun solve(command: ParsedCommand.Equation): EquationSolveResult {
        val originalDisplay = MathAstUtils.formatExpr(command.equation)
        val leftPoly = algebraProcessor.toPolynomial(command.equation.left)
        val rightPoly = algebraProcessor.toPolynomial(command.equation.right)

        val allVars = (leftPoly.variables + rightPoly.variables).toSortedSet()
        if (allVars.size > 1) {
            throw MathParseException(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Multi-Variable Equations Not Supported Yet",
                message = "Found multiple variables (${allVars.joinToString(", ")}). Phase 2 supports single-variable linear and quadratic equations.",
                suggestion = "Use a single variable (such as x) or substitute known variable values first."
            )
        }

        if (allVars.isEmpty()) {
            return solveConstantEquation(leftPoly, rightPoly, originalDisplay, command.hasDecimalLiteral)
        }

        val v = allVars.first()
        val diff = leftPoly - rightPoly
        val degree = maxOf(leftPoly.totalDegree, rightPoly.totalDegree, diff.totalDegree)

        return when {
            diff.totalDegree <= 1 && degree <= 1 -> solveLinearEquation(
                variable = v,
                leftPoly = leftPoly,
                rightPoly = rightPoly,
                originalDisplay = originalDisplay,
                hasExpansion = MathAstUtils.hasExplicitParenthesizedProductOrPower(command.equation),
                preferDecimal = command.hasDecimalLiteral
            )
            diff.totalDegree <= 1 && degree == 2 -> {
                // Quadratic terms cancel out on both sides (e.g., x^2 + 2x = x^2 + 6)
                solveLinearEquation(
                    variable = v,
                    leftPoly = leftPoly,
                    rightPoly = rightPoly,
                    originalDisplay = originalDisplay,
                    hasExpansion = true,
                    preferDecimal = command.hasDecimalLiteral
                )
            }
            diff.totalDegree == 2 -> solveQuadraticEquation(
                variable = v,
                leftPoly = leftPoly,
                rightPoly = rightPoly,
                diff = diff,
                originalDisplay = originalDisplay,
                preferDecimal = command.hasDecimalLiteral
            )
            else -> throw MathParseException(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Higher-Degree Equation Not Supported",
                message = "Equations of degree ${diff.totalDegree} are not supported in Phase 2. Linear (degree 1) and quadratic (degree 2) equations are supported."
            )
        }
    }

    private fun solveConstantEquation(
        left: Polynomial,
        right: Polynomial,
        originalDisplay: String,
        preferDecimal: Boolean
    ): EquationSolveResult {
        val lVal = left.constantTerm()
        val rVal = right.constantTerm()
        val lStr = lVal.formatPreferred(preferDecimal)
        val rStr = rVal.formatPreferred(preferDecimal)
        val steps = mutableListOf(
            MathStep(
                stepNumber = 1,
                title = "Original equation",
                explanation = "Start with the original equation.",
                expressionAfter = originalDisplay,
                operation = "START"
            ),
            MathStep(
                stepNumber = 2,
                title = "Evaluate both sides",
                explanation = "Simplify the left-hand side ($lStr) and right-hand side ($rStr).",
                expressionBefore = originalDisplay,
                expressionAfter = "$lStr = $rStr",
                operation = "SIMPLIFY_SIDES"
            )
        )
        return if (lVal == rVal) {
            EquationSolveResult(
                status = SolveStatus.INFINITE_SOLUTIONS,
                variableName = null,
                finalAnswer = "Identity (always true: $lStr = $rStr)",
                alternateForms = emptyList(),
                steps = steps
            )
        } else {
            EquationSolveResult(
                status = SolveStatus.NO_SOLUTION,
                variableName = null,
                finalAnswer = "No solution ($lStr ≠ $rStr)",
                alternateForms = emptyList(),
                steps = steps
            )
        }
    }

    private fun solveLinearEquation(
        variable: String,
        leftPoly: Polynomial,
        rightPoly: Polynomial,
        originalDisplay: String,
        hasExpansion: Boolean,
        preferDecimal: Boolean
    ): EquationSolveResult {
        val steps = mutableListOf<MathStep>()
        steps.add(
            MathStep(
                stepNumber = 1,
                title = "Original equation",
                explanation = "Start with the original equation.",
                expressionAfter = originalDisplay,
                operation = "START"
            )
        )

        val simplifiedLeft = leftPoly.format(preferDecimal)
        val simplifiedRight = rightPoly.format(preferDecimal)
        val simplifiedEq = "$simplifiedLeft = $simplifiedRight"
        if (hasExpansion || simplifiedEq.replace(" ", "") != originalDisplay.replace(" ", "")) {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = if (hasExpansion) "Expand and simplify both sides" else "Simplify both sides",
                    explanation = if (hasExpansion) {
                        "Expand parentheses and combine like terms on each side."
                    } else {
                        "Combine like terms on each side of the equation."
                    },
                    expressionBefore = originalDisplay,
                    expressionAfter = simplifiedEq,
                    operation = "SIMPLIFY_SIDES"
                )
            )
        }

        // Cancel matching quadratic terms if both sides had identical x^2 terms
        val leftX2 = leftPoly.coefficientOf(variable, 2)
        val rightX2 = rightPoly.coefficientOf(variable, 2)
        if (!leftX2.isZero && leftX2 == rightX2) {
            val reducedL = leftPoly - Polynomial.variable(variable, leftX2, 2)
            val reducedR = rightPoly - Polynomial.variable(variable, rightX2, 2)
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Cancel equal quadratic terms",
                    explanation = "Subtract ${Polynomial.variable(variable, leftX2, 2).format(preferDecimal)} from both sides.",
                    expressionBefore = simplifiedEq,
                    expressionAfter = "${reducedL.format(preferDecimal)} = ${reducedR.format(preferDecimal)}",
                    operation = "CANCEL_QUADRATIC_TERMS"
                )
            )
        }

        val aLeft = leftPoly.coefficientOf(variable, 1)
        val bLeft = leftPoly.constantTerm()
        val aRight = rightPoly.coefficientOf(variable, 1)
        val bRight = rightPoly.constantTerm()

        var curA = aLeft
        var curBLeft = bLeft
        var curBRight = bRight

        // Move variable terms from RHS to LHS if present
        if (!aRight.isZero) {
            val movedTerm = Polynomial.variable(variable, aRight.abs(), 1).format(preferDecimal)
            val actionVerb = if (aRight.isPositive) "Subtract $movedTerm from" else "Add $movedTerm to"
            val beforeEq = steps.last().expressionAfter
            curA = aLeft - aRight
            val newLeft = Polynomial.variable(variable, curA, 1) + Polynomial.constant(curBLeft)
            val newRight = Polynomial.constant(curBRight)
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Collect variable terms on one side",
                    explanation = "$actionVerb both sides.",
                    expressionBefore = beforeEq,
                    expressionAfter = "${newLeft.format(preferDecimal)} = ${newRight.format(preferDecimal)}",
                    operation = "COLLECT_VARIABLES"
                )
            )
        }

        // Move constant term from LHS to RHS if present
        if (!curBLeft.isZero) {
            val absConst = curBLeft.abs().formatPreferred(preferDecimal)
            val actionVerb = if (curBLeft.isPositive) "Subtract $absConst from" else "Add $absConst to"
            val beforeEq = steps.last().expressionAfter
            val opSign = if (curBLeft.isPositive) "-" else "+"
            val rhsUncombined = "${curBRight.formatPreferred(preferDecimal)} $opSign $absConst"
            val lhsTerm = Polynomial.variable(variable, curA, 1).format(preferDecimal)
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Isolate the variable term",
                    explanation = "$actionVerb both sides.",
                    expressionBefore = beforeEq,
                    expressionAfter = "$lhsTerm = $rhsUncombined",
                    operation = if (curBLeft.isPositive) "SUBTRACT_BOTH_SIDES" else "ADD_BOTH_SIDES"
                )
            )
            curBRight -= curBLeft
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Simplify right-hand side",
                    explanation = "Combine the constants on the right-hand side.",
                    expressionBefore = "$lhsTerm = $rhsUncombined",
                    expressionAfter = "$lhsTerm = ${curBRight.formatPreferred(preferDecimal)}",
                    operation = "SIMPLIFY_RHS"
                )
            )
        }

        // Handle degenerate cases: 0 = 0 or 0 = c
        if (curA.isZero) {
            return if (curBRight.isZero) {
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Identity detected",
                        explanation = "Both sides simplify to 0 = 0, which is true for every real value of $variable.",
                        expressionBefore = steps.last().expressionAfter,
                        expressionAfter = "0 = 0 (all real numbers)",
                        operation = "INFINITE_SOLUTIONS"
                    )
                )
                EquationSolveResult(
                    status = SolveStatus.INFINITE_SOLUTIONS,
                    variableName = variable,
                    finalAnswer = "Infinitely many solutions (all real numbers)",
                    alternateForms = emptyList(),
                    steps = steps
                )
            } else {
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Contradiction detected",
                        explanation = "0 = ${curBRight.formatPreferred(preferDecimal)} is impossible, so no value of $variable satisfies the equation.",
                        expressionBefore = steps.last().expressionAfter,
                        expressionAfter = "0 ≠ ${curBRight.formatPreferred(preferDecimal)}",
                        operation = "NO_SOLUTION"
                    )
                )
                EquationSolveResult(
                    status = SolveStatus.NO_SOLUTION,
                    variableName = variable,
                    finalAnswer = "No solution",
                    alternateForms = emptyList(),
                    steps = steps
                )
            }
        }

        val solution = curBRight / curA
        val (formattedSol, alts) = SolutionFormatter.formatRationalAnswer(solution, preferDecimal)

        if (curA != Rational.ONE) {
            val beforeEq = steps.last().expressionAfter
            val coeffStr = curA.formatPreferred(preferDecimal)
            val rhsStr = curBRight.formatPreferred(preferDecimal)
            val divisionExpr = if (curA.isInteger) {
                "$variable = $rhsStr/$coeffStr"
            } else {
                "$variable = ($rhsStr) ÷ ($coeffStr)"
            }
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Divide by coefficient of $variable",
                    explanation = "Divide both sides by $coeffStr.",
                    expressionBefore = beforeEq,
                    expressionAfter = divisionExpr,
                    operation = "DIVIDE_BOTH_SIDES"
                )
            )
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Simplify result",
                    explanation = "Simplify the right-hand side to obtain the exact value of $variable.",
                    expressionBefore = divisionExpr,
                    expressionAfter = "$variable = $formattedSol",
                    operation = "FINAL_RESULT"
                )
            )
        } else {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Solution obtained",
                    explanation = "The variable $variable is already isolated.",
                    expressionBefore = steps.last().expressionAfter,
                    expressionAfter = "$variable = $formattedSol",
                    operation = "FINAL_RESULT"
                )
            )
        }

        return EquationSolveResult(
            status = SolveStatus.SUCCESS,
            variableName = variable,
            finalAnswer = "$variable = $formattedSol",
            alternateForms = alts,
            steps = steps,
            rationalSolutions = listOf(solution),
            structuredRoots = listOf("$variable = $formattedSol")
        )
    }

    private fun solveQuadraticEquation(
        variable: String,
        leftPoly: Polynomial,
        rightPoly: Polynomial,
        diff: Polynomial,
        originalDisplay: String,
        preferDecimal: Boolean
    ): EquationSolveResult {
        val steps = mutableListOf<MathStep>()
        steps.add(
            MathStep(
                stepNumber = 1,
                title = "Original quadratic equation",
                explanation = "Start with the original equation.",
                expressionAfter = originalDisplay,
                operation = "START"
            )
        )

        // Normalize so leading coefficient a > 0 for readable standard form
        val rawA = diff.coefficientOf(variable, 2)
        val standardPoly = if (rawA.isNegative) -diff else diff
        val standardStr = "${standardPoly.format(preferDecimal)} = 0"

        if (!rightPoly.isZero || rawA.isNegative || standardStr.replace(" ", "") != originalDisplay.replace(" ", "")) {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Write in standard quadratic form",
                    explanation = "Move all terms to one side so the equation is in the form a${variable}² + b$variable + c = 0.",
                    expressionBefore = originalDisplay,
                    expressionAfter = standardStr,
                    operation = "STANDARD_FORM",
                    formula = "a${variable}² + b$variable + c = 0"
                )
            )
        }

        val a = standardPoly.coefficientOf(variable, 2)
        val b = standardPoly.coefficientOf(variable, 1)
        val c = standardPoly.constantTerm()

        val aStr = a.formatPreferred(preferDecimal)
        val bStr = b.formatPreferred(preferDecimal)
        val cStr = c.formatPreferred(preferDecimal)

        steps.add(
            MathStep(
                stepNumber = steps.size + 1,
                title = "Identify quadratic coefficients",
                explanation = "Read a, b, and c from standard form.",
                expressionBefore = standardStr,
                expressionAfter = "a = $aStr,  b = $bStr,  c = $cStr",
                operation = "IDENTIFY_COEFFICIENTS"
            )
        )

        // Compute exact discriminant Δ = b² - 4ac
        val discriminant = b.pow(2) - (Rational.of(4) * a * c)
        val discStr = discriminant.formatPreferred(preferDecimal)
        val discInterpretation = when {
            discriminant.isPositive -> "Since Δ > 0, there are two distinct real roots."
            discriminant.isZero -> "Since Δ = 0, there is one repeated real root."
            else -> "Since Δ < 0, there are no real roots (two complex conjugate roots)."
        }

        steps.add(
            MathStep(
                stepNumber = steps.size + 1,
                title = "Calculate the discriminant",
                explanation = "Compute Δ = ($bStr)² - 4($aStr)($cStr) = $discStr. $discInterpretation",
                expressionBefore = "Δ = b² - 4ac",
                expressionAfter = "Δ = $discStr",
                operation = "DISCRIMINANT",
                formula = "Δ = b² - 4ac"
            )
        )

        // Compute exact roots via rational + simplified radical arithmetic:
        // x = (-b ± √Δ) / (2a) = (-b / 2a) ± (1 / 2a) √Δ
        val twoA = Rational.of(2) * a
        val realPart = (-b) / twoA
        val rawSqrtDisc = RadicalSimplifier.simplifySquareRoot(discriminant)
        val scaledRadical = rawSqrtDisc.copy(coefficient = rawSqrtDisc.coefficient / twoA)

        // Case 1: Δ = 0 (Repeated real root)
        if (discriminant.isZero) {
            val root = ExactQuadraticRoot(realPart, SimplifiedRadical(Rational.ZERO, BigInteger.ONE), plusRadical = true)
            val rootRat = requireNotNull(root.toRationalOrNull())
            val (formattedRoot, alts) = SolutionFormatter.formatRationalAnswer(rootRat, preferDecimal)

            // Also show factorization if integer-factorable (e.g., (x - 2)² = 0)
            algebraProcessor.factorUnivariateQuadratic(standardPoly, variable)?.let { qf ->
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Factor perfect-square trinomial",
                        explanation = "Rewrite the quadratic as a squared linear factor.",
                        expressionBefore = standardStr,
                        expressionAfter = "${qf.factoredForm} = 0",
                        operation = "FACTOR_QUADRATIC"
                    )
                )
            }

            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Solve for the repeated root",
                    explanation = "Apply $variable = -b / (2a) = -($bStr) / (2 × $aStr).",
                    expressionBefore = "$variable = -($bStr) / ${twoA.formatPreferred(preferDecimal)}",
                    expressionAfter = "$variable = $formattedRoot",
                    operation = "REPEATED_ROOT",
                    formula = "$variable = -b / (2a)"
                )
            )

            return EquationSolveResult(
                status = SolveStatus.SUCCESS,
                variableName = variable,
                finalAnswer = "$variable = $formattedRoot (repeated root)",
                alternateForms = alts,
                steps = steps,
                rationalSolutions = listOf(rootRat),
                exactRoots = listOf(root),
                structuredRoots = listOf("$variable = $formattedRoot")
            )
        }

        val rootPlus = ExactQuadraticRoot(realPart, scaledRadical, plusRadical = true)
        val rootMinus = ExactQuadraticRoot(realPart, scaledRadical, plusRadical = false)

        // Case 2: Δ > 0 (Two distinct real roots)
        if (discriminant.isPositive) {
            val rationalRoots = listOfNotNull(rootMinus.toRationalOrNull(), rootPlus.toRationalOrNull()).sorted()
            val factorization = algebraProcessor.factorUnivariateQuadratic(standardPoly, variable)

            if (factorization != null && rationalRoots.size == 2) {
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Factor the quadratic",
                        explanation = "Since the discriminant ($discStr) is a perfect square, factor over the rationals.",
                        expressionBefore = standardStr,
                        expressionAfter = "${factorization.factoredForm} = 0",
                        operation = "FACTOR_QUADRATIC"
                    )
                )
                val r1Str = rationalRoots[0].formatPreferred(preferDecimal)
                val r2Str = rationalRoots[1].formatPreferred(preferDecimal)
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Apply Zero Product Property",
                        explanation = "Set each linear factor equal to zero and solve for $variable.",
                        expressionBefore = "${factorization.factoredForm} = 0",
                        expressionAfter = "$variable = $r1Str  or  $variable = $r2Str",
                        operation = "ZERO_PRODUCT_PROPERTY"
                    )
                )
                val alternates = mutableListOf<String>()
                rationalRoots.forEachIndexed { idx, r ->
                    if (!r.isInteger && !preferDecimal) {
                        alternates.add("${variable}${idx + 1} ≈ ${r.toDecimalDisplay(6)}")
                    }
                }
                return EquationSolveResult(
                    status = SolveStatus.MULTIPLE_SOLUTIONS,
                    variableName = variable,
                    finalAnswer = "$variable = $r1Str, $variable = $r2Str",
                    alternateForms = alternates,
                    steps = steps,
                    rationalSolutions = rationalRoots,
                    exactRoots = listOf(rootMinus, rootPlus),
                    structuredRoots = listOf("$variable = $r1Str", "$variable = $r2Str")
                )
            }

            // Completing the square when monic with integer even b (pedagogically clean!), else Quadratic Formula
            if (a == Rational.ONE && b.isInteger && b.numerator.mod(BigInteger.valueOf(2)) == BigInteger.ZERO) {
                val halfB = b / Rational.of(2)
                val rhsVal = halfB.pow(2) - c
                val shiftSign = if (halfB.isNegative) "-" else "+"
                val absHalfB = halfB.abs().formatPreferred(preferDecimal)
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Complete the square",
                        explanation = "Move c to the right side and add (b/2)² = ${halfB.pow(2).formatPreferred(preferDecimal)} to both sides.",
                        expressionBefore = standardStr,
                        expressionAfter = "($variable $shiftSign $absHalfB)² = ${rhsVal.formatPreferred(preferDecimal)}",
                        operation = "COMPLETE_THE_SQUARE",
                        formula = "${variable}² + b$variable + (b/2)² = ($variable + b/2)²"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Take square root of both sides",
                        explanation = "Take ±√ of both sides and isolate $variable.",
                        expressionBefore = "($variable $shiftSign $absHalfB)² = ${rhsVal.formatPreferred(preferDecimal)}",
                        expressionAfter = "$variable = ${rootMinus.formatExact()}  or  $variable = ${rootPlus.formatExact()}",
                        operation = "SOLVE_RADICAL_ROOTS"
                    )
                )
            } else {
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Apply the quadratic formula",
                        explanation = "Substitute a = $aStr, b = $bStr, and Δ = $discStr into the quadratic formula.",
                        expressionBefore = "$variable = (-b ± √Δ) / (2a)",
                        expressionAfter = "$variable = (${(-b).formatPreferred(preferDecimal)} ± √($discStr)) / ${twoA.formatPreferred(preferDecimal)}",
                        operation = "QUADRATIC_FORMULA",
                        formula = "$variable = (-b ± √(b² - 4ac)) / (2a)"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Simplify exact roots",
                        explanation = "Simplify the radical and reduce fractions.",
                        expressionBefore = "$variable = (${(-b).formatPreferred(preferDecimal)} ± ${rawSqrtDisc.formatExact()}) / ${twoA.formatPreferred(preferDecimal)}",
                        expressionAfter = "$variable = ${rootMinus.formatExact()}  or  $variable = ${rootPlus.formatExact()}",
                        operation = "SIMPLIFY_ROOTS"
                    )
                )
            }

            val r1Exact = rootMinus.formatExact()
            val r2Exact = rootPlus.formatExact()
            val alts = listOf(
                "$variable₁ ≈ ${RadicalSimplifier.formatDecimalApprox(rootMinus.toComplexDouble().real, 6)}",
                "$variable₂ ≈ ${RadicalSimplifier.formatDecimalApprox(rootPlus.toComplexDouble().real, 6)}"
            )
            return EquationSolveResult(
                status = SolveStatus.MULTIPLE_SOLUTIONS,
                variableName = variable,
                finalAnswer = "$variable = $r1Exact, $variable = $r2Exact",
                alternateForms = alts,
                steps = steps,
                exactRoots = listOf(rootMinus, rootPlus),
                structuredRoots = listOf("$variable = $r1Exact", "$variable = $r2Exact")
            )
        }

        // Case 3: Δ < 0 (No real roots; two complex conjugate roots)
        steps.add(
            MathStep(
                stepNumber = steps.size + 1,
                title = "Apply quadratic formula for complex roots",
                explanation = "Because Δ = $discStr < 0, there are no real solutions. Express √($discStr) using the imaginary unit i = √(-1).",
                expressionBefore = "$variable = (-b ± √Δ) / (2a)",
                expressionAfter = "$variable = (${(-b).formatPreferred(preferDecimal)} ± ${rawSqrtDisc.formatExact()}) / ${twoA.formatPreferred(preferDecimal)}",
                operation = "QUADRATIC_COMPLEX_ROOTS",
                formula = "$variable = (-b ± i√|Δ|) / (2a)"
            )
        )

        val rPlusExact = rootPlus.formatExact()
        val rMinusExact = rootMinus.formatExact()
        steps.add(
            MathStep(
                stepNumber = steps.size + 1,
                title = "Simplify complex conjugate roots",
                explanation = "Divide real and imaginary parts by ${twoA.formatPreferred(preferDecimal)}.",
                expressionBefore = steps.last().expressionAfter,
                expressionAfter = "$variable = $rPlusExact  or  $variable = $rMinusExact",
                operation = "SIMPLIFY_COMPLEX_ROOTS"
            )
        )

        return EquationSolveResult(
            status = SolveStatus.MULTIPLE_SOLUTIONS,
            variableName = variable,
            finalAnswer = "No real roots; complex roots: $variable = $rPlusExact, $variable = $rMinusExact",
            alternateForms = listOf("Discriminant Δ = $discStr < 0 (no real solutions)"),
            steps = steps,
            exactRoots = listOf(rootPlus, rootMinus),
            structuredRoots = listOf("$variable = $rPlusExact", "$variable = $rMinusExact")
        )
    }
}
