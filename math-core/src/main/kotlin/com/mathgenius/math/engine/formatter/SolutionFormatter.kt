package com.mathgenius.math.engine.formatter

import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.engine.number.SimplifiedRadical

/**
 * Formats exact numeric and radical results along with helpful alternate forms
 * (e.g., mixed fractions and decimal equivalents).
 */
object SolutionFormatter {

    fun formatRationalAnswer(
        value: Rational,
        preferDecimal: Boolean
    ): Pair<String, List<String>> {
        val primary = value.formatPreferred(preferDecimal)
        val alternates = mutableListOf<String>()

        if (!value.isInteger) {
            if (preferDecimal) {
                val exactFrac = value.toExactString()
                if (exactFrac != primary) alternates.add("Exact fraction: $exactFrac")
            } else {
                val exactDec = value.toExactBigDecimalOrNull()
                if (exactDec != null && exactDec.scale() <= 10) {
                    val decStr = exactDec.toPlainString()
                    if (decStr != primary) alternates.add("Decimal: $decStr")
                } else {
                    alternates.add("Decimal: ≈ ${value.toDecimalDisplay(6)}")
                }
            }
            value.toMixedFractionStringOrNull()?.let { mixed ->
                alternates.add("Mixed fraction: $mixed")
            }
        }
        return primary to alternates
    }

    fun formatRadicalAnswer(
        radical: SimplifiedRadical,
        preferDecimal: Boolean
    ): Pair<String, List<String>> {
        if (radical.isPureRational) {
            return formatRationalAnswer(radical.coefficient, preferDecimal)
        }
        val exact = radical.formatExact()
        val alternates = mutableListOf<String>()
        val approx = radical.toDoubleOrNull()
        if (approx != null) {
            alternates.add("Decimal: ≈ ${RadicalSimplifier.formatDecimalApprox(approx, 6)}")
        }
        return exact to alternates
    }
}
