package com.mathgenius.math.geometry

import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.number.SimplifiedRadical
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode
import com.mathgenius.math.model.VerificationResult
import com.mathgenius.math.model.VerificationStatus
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.PI
import kotlin.math.abs

/**
 * Shared exact/formatted numeric helpers for all geometry and advanced topic processors.
 */
internal object GeometryFormatting {

    fun formatDecimal(value: Double, maxDecimals: Int = 6): String {
        if (!value.isFinite()) return value.toString()
        if (abs(value) < 1e-12) return "0"
        val bd = BigDecimal.valueOf(value)
            .setScale(maxDecimals, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        return if (bd.compareTo(BigDecimal.ZERO) == 0) "0" else bd.toPlainString()
    }

    fun formatRational(r: Rational, preferDecimal: Boolean = false): String =
        r.formatPreferred(preferDecimal)

    fun formatPiMultiple(coeff: Rational): String {
        if (coeff.isZero) return "0"
        if (coeff.isOne) return "π"
        if (coeff == Rational.NEG_ONE) return "-π"
        return if (coeff.isInteger) {
            "${coeff.numerator}π"
        } else {
            "(${coeff.toExactString()})π"
        }
    }

    fun simplifyPositiveSqrt(radicand: Rational): Pair<String, Double> {
        val exact = RadicalSimplifier.simplifySquareRoot(radicand)
        val approx = kotlin.math.sqrt(radicand.toDouble())
        val exactText = exact.formatExact()
        return exactText to approx
    }

    fun buildPiAnswer(coeff: Rational, unitLabel: String = ""): Pair<String, List<String>> {
        val exactPi = formatPiMultiple(coeff)
        val approx = coeff.toDouble() * PI
        val approxText = formatDecimal(approx, 4)
        val suffix = if (unitLabel.isBlank()) "" else " $unitLabel"
        return "$exactPi$suffix" to listOf("Approximate: ≈ $approxText$suffix")
    }

    fun buildRadicalAnswer(rad: SimplifiedRadical, unitLabel: String = ""): Pair<String, List<String>> {
        val exact = rad.formatExact()
        val suffix = if (unitLabel.isBlank()) "" else " $unitLabel"
        return if (rad.isPureRational) {
            "$exact$suffix" to buildList {
                if (!rad.coefficient.isInteger) {
                    add("Decimal: ${rad.coefficient.toDecimalDisplay(6)}$suffix")
                }
            }
        } else {
            val approx = rad.toDoubleOrNull()?.let { formatDecimal(it, 6) }
            "$exact$suffix" to listOfNotNull(approx?.let { "Approximate: ≈ $it$suffix" })
        }
    }

    fun parseKeyValueParams(raw: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        val regex = Regex("""([a-zA-Z_][a-zA-Z0-9_]*)\s*=\s*([^\s,;]+)""")
        for (m in regex.findAll(raw)) {
            map[m.groupValues[1].lowercase()] = m.groupValues[2].trim()
        }
        return map
    }

    fun parseRationalParam(raw: String?): Rational? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .removeSuffix("°")
            .removeSuffix("deg")
            .removeSuffix("cm")
            .removeSuffix("m")
            .removeSuffix("mm")
            .removeSuffix("in")
            .removeSuffix("ft")
            .replace("−", "-")
            .trim()
        if (cleaned.contains('/')) {
            val parts = cleaned.split('/')
            if (parts.size == 2) {
                val n = runCatching { Rational.parseDecimal(parts[0]) }.getOrNull() ?: return null
                val d = runCatching { Rational.parseDecimal(parts[1]) }.getOrNull() ?: return null
                if (d.isZero) return null
                return n / d
            }
            return null
        }
        return runCatching { Rational.parseDecimal(cleaned) }.getOrNull()
    }

    fun parseNumberList(raw: String): List<Rational> {
        val regex = Regex("""-?\d+(?:\.\d+)?(?:/\d+)?""")
        return regex.findAll(raw.replace("−", "-")).mapNotNull { parseRationalParam(it.value) }.toList()
    }

    fun geometryFailure(
        title: String,
        reason: String,
        suggestion: String? = null,
        status: SolveStatus = SolveStatus.INVALID_INPUT
    ): SolveOutcome.Failure = SolveOutcome.Failure(
        status = status,
        title = title,
        reason = reason,
        suggestion = suggestion
    )

    fun geometrySolved(
        finalAnswer: String,
        alternateForms: List<String> = emptyList(),
        normalizedExpression: String,
        steps: List<MathStep>,
        verification: VerificationResult,
        diagram: GeometryDiagramData,
        category: MathCategory = MathCategory.GEOMETRY,
        status: SolveStatus = SolveStatus.SUCCESS
    ): SolveOutcome.Solved = SolveOutcome.Solved(
        status = status,
        finalAnswer = finalAnswer,
        alternateForms = alternateForms,
        normalizedExpression = normalizedExpression,
        category = category,
        solvingMode = SolvingMode.OFFLINE_ENGINE,
        steps = steps.mapIndexed { idx, s -> s.copy(stepNumber = idx + 1) },
        verification = verification,
        geometryDiagram = diagram,
        givenSummary = diagram.givens,
        unknownSummary = diagram.unknownLabel
    )

    fun exactVerified(method: String, checkExpression: String, details: String): VerificationResult =
        VerificationResult(
            status = VerificationStatus.VERIFIED,
            method = method,
            checkExpression = checkExpression,
            confidenceScore = 1.0,
            details = details
        )

    fun approxVerified(method: String, checkExpression: String, details: String): VerificationResult =
        VerificationResult(
            status = VerificationStatus.APPROXIMATELY_VERIFIED,
            method = method,
            checkExpression = checkExpression,
            confidenceScore = 0.99,
            details = details
        )
}
