package com.mathgenius.math.engine.solver

import com.mathgenius.math.engine.formatter.SolutionFormatter
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.engine.parser.MathParseException
import com.mathgenius.math.engine.parser.ParsedCommand
import com.mathgenius.math.engine.parser.PercentageKind
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveStatus

data class PercentageSolveResult(
    val finalAnswer: String,
    val exactRational: Rational,
    val alternateForms: List<String>,
    val steps: List<MathStep>
)

/**
 * Deterministic exact rational solver for all Phase 2 percentage problems:
 * - Percentage of a value (`20% of 150`)
 * - Percentage increase (`10% increase of 200`)
 * - Percentage decrease (`15% decrease of 200`)
 * - Finding original value before a percentage increase or decrease
 * - Converting percentages to exact fractions and decimals
 */
class PercentageSolver {

    fun solve(command: ParsedCommand.Percentage): PercentageSolveResult {
        val p = command.percent
        val pStr = p.formatPreferred(true)
        val fractionRate = p / Rational.HUNDRED
        val steps = mutableListOf<MathStep>()

        return when (command.kind) {
            PercentageKind.PERCENT_OF -> {
                val base = requireNotNull(command.value)
                val baseStr = base.formatPreferred(true)
                val result = fractionRate * base
                val (answer, alternates) = SolutionFormatter.formatRationalAnswer(result, preferDecimal = true)

                steps.add(
                    MathStep(
                        stepNumber = 1,
                        title = "Identify percentage problem",
                        explanation = "Calculate $pStr% of $baseStr.",
                        expressionAfter = "$pStr% of $baseStr",
                        operation = "START",
                        formula = "P% of V = (P / 100) × V"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 2,
                        title = "Convert percentage to fraction/decimal",
                        explanation = "Divide $pStr by 100.",
                        expressionBefore = "$pStr%",
                        expressionAfter = "${fractionRate.formatPreferred(true)} (exact: ${fractionRate.toExactString()})",
                        operation = "PERCENT_TO_RATE"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 3,
                        title = "Multiply by the base value",
                        explanation = "Multiply ${fractionRate.formatPreferred(true)} by $baseStr.",
                        expressionBefore = "${fractionRate.formatPreferred(true)} × $baseStr",
                        expressionAfter = answer,
                        operation = "MULTIPLY"
                    )
                )
                PercentageSolveResult(answer, result, alternates, steps)
            }

            PercentageKind.PERCENT_INCREASE -> {
                val base = requireNotNull(command.value)
                val baseStr = base.formatPreferred(true)
                val delta = fractionRate * base
                val finalVal = base + delta
                val (answer, alternates) = SolutionFormatter.formatRationalAnswer(finalVal, preferDecimal = true)

                steps.add(
                    MathStep(
                        stepNumber = 1,
                        title = "Identify percentage increase",
                        explanation = "Increase $baseStr by $pStr%.",
                        expressionAfter = "$baseStr + $pStr% of $baseStr",
                        operation = "START",
                        formula = "New = Original × (1 + P/100)"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 2,
                        title = "Calculate the increase amount",
                        explanation = "Find $pStr% of $baseStr: (${pStr}/100) × $baseStr = ${delta.formatPreferred(true)}.",
                        expressionBefore = "($pStr / 100) × $baseStr",
                        expressionAfter = delta.formatPreferred(true),
                        operation = "PERCENT_DELTA"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 3,
                        title = "Add increase to original value",
                        explanation = "Add ${delta.formatPreferred(true)} to $baseStr.",
                        expressionBefore = "$baseStr + ${delta.formatPreferred(true)}",
                        expressionAfter = answer,
                        operation = "ADD"
                    )
                )
                PercentageSolveResult(answer, finalVal, alternates, steps)
            }

            PercentageKind.PERCENT_DECREASE -> {
                val base = requireNotNull(command.value)
                val baseStr = base.formatPreferred(true)
                val delta = fractionRate * base
                val finalVal = base - delta
                val (answer, alternates) = SolutionFormatter.formatRationalAnswer(finalVal, preferDecimal = true)

                steps.add(
                    MathStep(
                        stepNumber = 1,
                        title = "Identify percentage decrease",
                        explanation = "Decrease $baseStr by $pStr%.",
                        expressionAfter = "$baseStr - $pStr% of $baseStr",
                        operation = "START",
                        formula = "New = Original × (1 - P/100)"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 2,
                        title = "Calculate the decrease amount",
                        explanation = "Find $pStr% of $baseStr: ($pStr/100) × $baseStr = ${delta.formatPreferred(true)}.",
                        expressionBefore = "($pStr / 100) × $baseStr",
                        expressionAfter = delta.formatPreferred(true),
                        operation = "PERCENT_DELTA"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 3,
                        title = "Subtract decrease from original value",
                        explanation = "Subtract ${delta.formatPreferred(true)} from $baseStr.",
                        expressionBefore = "$baseStr - ${delta.formatPreferred(true)}",
                        expressionAfter = answer,
                        operation = "SUBTRACT"
                    )
                )
                PercentageSolveResult(answer, finalVal, alternates, steps)
            }

            PercentageKind.FIND_ORIGINAL_AFTER_INCREASE -> {
                val finalVal = requireNotNull(command.value)
                val multiplier = Rational.ONE + fractionRate
                if (multiplier.isZero) {
                    throw MathParseException(
                        status = SolveStatus.INVALID_INPUT,
                        title = "Undefined Original Value",
                        message = "Cannot recover original value when multiplier (1 + $pStr%) equals 0."
                    )
                }
                val original = finalVal / multiplier
                val (answer, alternates) = SolutionFormatter.formatRationalAnswer(original, preferDecimal = true)

                steps.add(
                    MathStep(
                        stepNumber = 1,
                        title = "Set up reverse percentage equation",
                        explanation = "After a $pStr% increase, the final value is ${finalVal.formatPreferred(true)}.",
                        expressionAfter = "Original × (1 + $pStr/100) = ${finalVal.formatPreferred(true)}",
                        operation = "START",
                        formula = "Original = Final / (1 + P/100)"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 2,
                        title = "Compute growth multiplier",
                        explanation = "Add 1 and $pStr/100.",
                        expressionBefore = "1 + ${fractionRate.formatPreferred(true)}",
                        expressionAfter = multiplier.formatPreferred(true),
                        operation = "COMPUTE_MULTIPLIER"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 3,
                        title = "Divide by multiplier",
                        explanation = "Divide ${finalVal.formatPreferred(true)} by ${multiplier.formatPreferred(true)}.",
                        expressionBefore = "${finalVal.formatPreferred(true)} ÷ ${multiplier.formatPreferred(true)}",
                        expressionAfter = answer,
                        operation = "DIVIDE"
                    )
                )
                PercentageSolveResult(answer, original, alternates, steps)
            }

            PercentageKind.FIND_ORIGINAL_AFTER_DECREASE -> {
                val finalVal = requireNotNull(command.value)
                val multiplier = Rational.ONE - fractionRate
                if (multiplier.isZero) {
                    throw MathParseException(
                        status = SolveStatus.INVALID_INPUT,
                        title = "Undefined Original Value",
                        message = "After a 100% decrease the final value is 0, so the original value cannot be uniquely determined."
                    )
                }
                val original = finalVal / multiplier
                val (answer, alternates) = SolutionFormatter.formatRationalAnswer(original, preferDecimal = true)

                steps.add(
                    MathStep(
                        stepNumber = 1,
                        title = "Set up reverse percentage equation",
                        explanation = "After a $pStr% decrease, the final value is ${finalVal.formatPreferred(true)}.",
                        expressionAfter = "Original × (1 - $pStr/100) = ${finalVal.formatPreferred(true)}",
                        operation = "START",
                        formula = "Original = Final / (1 - P/100)"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 2,
                        title = "Compute remaining multiplier",
                        explanation = "Subtract $pStr/100 from 1.",
                        expressionBefore = "1 - ${fractionRate.formatPreferred(true)}",
                        expressionAfter = multiplier.formatPreferred(true),
                        operation = "COMPUTE_MULTIPLIER"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 3,
                        title = "Divide by multiplier",
                        explanation = "Divide ${finalVal.formatPreferred(true)} by ${multiplier.formatPreferred(true)}.",
                        expressionBefore = "${finalVal.formatPreferred(true)} ÷ ${multiplier.formatPreferred(true)}",
                        expressionAfter = answer,
                        operation = "DIVIDE"
                    )
                )
                PercentageSolveResult(answer, original, alternates, steps)
            }

            PercentageKind.CONVERT_TO_FRACTION -> {
                val exactFraction = fractionRate.toExactString()
                val decDisplay = fractionRate.formatPreferred(true)
                steps.add(
                    MathStep(
                        stepNumber = 1,
                        title = "Write percentage over 100",
                        explanation = "A percentage represents parts per hundred.",
                        expressionBefore = "$pStr%",
                        expressionAfter = "$pStr / 100",
                        operation = "PERCENT_TO_FRACTION",
                        formula = "p% = p / 100"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 2,
                        title = "Reduce fraction to lowest terms",
                        explanation = "Simplify $pStr / 100 to its exact lowest-terms fraction.",
                        expressionBefore = "$pStr / 100",
                        expressionAfter = exactFraction,
                        operation = "SIMPLIFY_FRACTION"
                    )
                )
                val alts = if (decDisplay != exactFraction) listOf("Decimal: $decDisplay") else emptyList()
                PercentageSolveResult(exactFraction, fractionRate, alts, steps)
            }

            PercentageKind.CONVERT_TO_DECIMAL, PercentageKind.PERCENTAGE_VALUE -> {
                val decimalAnswer = fractionRate.formatPreferred(true)
                val exactFraction = fractionRate.toExactString()
                steps.add(
                    MathStep(
                        stepNumber = 1,
                        title = "Divide percentage by 100",
                        explanation = "Convert $pStr% by dividing by 100.",
                        expressionBefore = "$pStr%",
                        expressionAfter = "$pStr / 100",
                        operation = "PERCENT_TO_DECIMAL",
                        formula = "p% = p / 100"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 2,
                        title = "Simplify result",
                        explanation = "Write the simplified decimal and exact fraction equivalents.",
                        expressionBefore = "$pStr / 100",
                        expressionAfter = decimalAnswer,
                        operation = "SIMPLIFY"
                    )
                )
                val alts = if (exactFraction != decimalAnswer) listOf("Exact fraction: $exactFraction") else emptyList()
                PercentageSolveResult(decimalAnswer, fractionRate, alts, steps)
            }
        }
    }
}
