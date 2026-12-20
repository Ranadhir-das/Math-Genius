package com.mathgenius.math.engine.solver

import com.mathgenius.math.engine.evaluator.NumericEvaluator
import com.mathgenius.math.engine.formatter.SolutionFormatter
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.engine.parser.BinaryOp
import com.mathgenius.math.engine.parser.FractionIntent
import com.mathgenius.math.engine.parser.MathAstUtils
import com.mathgenius.math.engine.parser.MathExpr
import com.mathgenius.math.engine.parser.MathParseException
import com.mathgenius.math.engine.parser.ParsedCommand
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveStatus
import java.math.BigInteger

data class FractionOperationResult(
    val finalAnswer: String,
    val exactRational: Rational,
    val alternateForms: List<String>,
    val steps: List<MathStep>
)

/**
 * Handles explicit fraction operations: simplification with GCD steps,
 * decimal ↔ fraction conversions, and equivalent fractions.
 */
class FractionOperationSolver(
    private val numericEvaluator: NumericEvaluator = NumericEvaluator()
) {
    fun solve(command: ParsedCommand.FractionOperation): FractionOperationResult {
        val evaluated = numericEvaluator.evaluate(
            expr = command.expr,
            originalDisplay = MathAstUtils.formatExpr(command.expr),
            preferDecimal = false
        )
        val rational = evaluated.value.asRationalOrNull()
            ?: throw MathParseException(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Not a Rational Value",
                message = "Fraction conversion requires an exact rational number."
            )

        val steps = mutableListOf<MathStep>()

        return when (command.intent) {
            FractionIntent.SIMPLIFY -> {
                val (answer, alts) = SolutionFormatter.formatRationalAnswer(rational, preferDecimal = false)
                if (command.expr is MathExpr.BinaryOpNode &&
                    command.expr.op == BinaryOp.DIVIDE &&
                    command.expr.left is MathExpr.NumberNode &&
                    command.expr.right is MathExpr.NumberNode
                ) {
                    val rawNum = command.expr.left.value.numerator
                    val rawDen = command.expr.right.value.numerator
                    val gcd = rawNum.abs().gcd(rawDen.abs())
                    steps.add(
                        MathStep(
                            stepNumber = 1,
                            title = "Original fraction",
                            explanation = "Start with the fraction $rawNum/$rawDen.",
                            expressionAfter = "$rawNum/$rawDen",
                            operation = "START"
                        )
                    )
                    steps.add(
                        MathStep(
                            stepNumber = 2,
                            title = "Find greatest common divisor (GCD)",
                            explanation = "Compute GCD(|$rawNum|, |$rawDen|) = $gcd.",
                            expressionBefore = "$rawNum/$rawDen",
                            expressionAfter = "GCD = $gcd",
                            operation = "COMPUTE_GCD"
                        )
                    )
                    steps.add(
                        MathStep(
                            stepNumber = 3,
                            title = "Divide numerator and denominator by GCD",
                            explanation = if (gcd == BigInteger.ONE) {
                                "Since GCD is 1, the fraction is already in lowest terms."
                            } else {
                                "Divide both $rawNum and $rawDen by $gcd."
                            },
                            expressionBefore = "($rawNum ÷ $gcd) / ($rawDen ÷ $gcd)",
                            expressionAfter = answer,
                            operation = "SIMPLIFY_FRACTION"
                        )
                    )
                    FractionOperationResult(answer, rational, alts, steps)
                } else {
                    FractionOperationResult(answer, rational, alts, evaluated.steps)
                }
            }

            FractionIntent.TO_FRACTION -> {
                val exactFraction = rational.toExactString()
                val rawDisplay = MathAstUtils.formatExpr(command.expr)
                steps.add(
                    MathStep(
                        stepNumber = 1,
                        title = "Start with decimal value",
                        explanation = "Convert $rawDisplay into an exact fraction.",
                        expressionAfter = rawDisplay,
                        operation = "START"
                    )
                )
                val bd = rational.toExactBigDecimalOrNull()
                if (bd != null && bd.scale() > 0) {
                    val powerOfTen = BigInteger.TEN.pow(bd.scale())
                    val unscaled = bd.unscaledValue()
                    val gcd = unscaled.abs().gcd(powerOfTen)
                    steps.add(
                        MathStep(
                            stepNumber = 2,
                            title = "Write over a power of 10",
                            explanation = "Move the decimal point ${bd.scale()} place(s) to form a fraction over $powerOfTen.",
                            expressionBefore = rawDisplay,
                            expressionAfter = "$unscaled/$powerOfTen",
                            operation = "DECIMAL_TO_UNREDUCED_FRACTION"
                        )
                    )
                    steps.add(
                        MathStep(
                            stepNumber = 3,
                            title = "Reduce to lowest terms",
                            explanation = "Divide numerator and denominator by GCD($gcd).",
                            expressionBefore = "$unscaled/$powerOfTen",
                            expressionAfter = exactFraction,
                            operation = "SIMPLIFY_FRACTION"
                        )
                    )
                } else {
                    steps.add(
                        MathStep(
                            stepNumber = 2,
                            title = "Write exact fraction",
                            explanation = "Express the exact rational form.",
                            expressionBefore = rawDisplay,
                            expressionAfter = exactFraction,
                            operation = "SIMPLIFY_FRACTION"
                        )
                    )
                }
                val alts = listOfNotNull(rational.toMixedFractionStringOrNull()?.let { "Mixed fraction: $it" })
                FractionOperationResult(exactFraction, rational, alts, steps)
            }

            FractionIntent.TO_DECIMAL -> {
                val exactDec = rational.toExactBigDecimalOrNull()
                val decimalAnswer = if (exactDec != null && exactDec.scale() <= 10) {
                    exactDec.toPlainString()
                } else {
                    "≈ ${rational.toDecimalDisplay(6)}"
                }
                steps.add(
                    MathStep(
                        stepNumber = 1,
                        title = "Start with fraction",
                        explanation = "Convert ${rational.toExactString()} to decimal form by dividing numerator by denominator.",
                        expressionAfter = rational.toExactString(),
                        operation = "START"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 2,
                        title = "Perform division",
                        explanation = "Divide ${rational.numerator} by ${rational.denominator}.",
                        expressionBefore = "${rational.numerator} ÷ ${rational.denominator}",
                        expressionAfter = decimalAnswer,
                        operation = "FRACTION_TO_DECIMAL"
                    )
                )
                val alts = listOf("Exact fraction: ${rational.toExactString()}")
                FractionOperationResult(decimalAnswer, rational, alts, steps)
            }

            FractionIntent.EQUIVALENT_FRACTIONS -> {
                val base = rational.toExactString()
                val multiples = listOf(2L, 3L, 4L, 5L).map { factor ->
                    val n = rational.numerator.multiply(BigInteger.valueOf(factor))
                    val d = rational.denominator.multiply(BigInteger.valueOf(factor))
                    "$n/$d"
                }
                val answer = multiples.joinToString(", ")
                steps.add(
                    MathStep(
                        stepNumber = 1,
                        title = "Start with lowest-terms fraction",
                        explanation = "Use the reduced fraction $base.",
                        expressionAfter = base,
                        operation = "START",
                        formula = "a/b = (a×k) / (b×k) for k ≠ 0"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 2,
                        title = "Multiply numerator and denominator by whole numbers",
                        explanation = "Scale both numerator and denominator by 2, 3, 4, and 5.",
                        expressionBefore = base,
                        expressionAfter = answer,
                        operation = "EQUIVALENT_FRACTIONS"
                    )
                )
                FractionOperationResult(
                    finalAnswer = answer,
                    exactRational = rational,
                    alternateForms = listOf("Lowest terms: $base"),
                    steps = steps
                )
            }
        }
    }
}
