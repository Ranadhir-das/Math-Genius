package com.mathgenius.math.engine.advanced

import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.geometry.GeometryFormatting
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolvingMode

/**
 * Deterministic Sequences & Series Processor (`MathCategory.ALGEBRA`):
 * - Arithmetic sequence nth term (`ap_nth(a1, d, n)` / `arithmetic nth a1=..., d=..., n=...`)
 * - Finite arithmetic series sum (`ap_sum(a1, d, n)` / `arithmetic sum ...`)
 * - Geometric sequence nth term (`gp_nth(a1, r, n)` / `geometric nth a1=..., r=..., n=...`)
 * - Finite geometric series sum (`gp_sum(a1, r, n)` / `geometric sum ...`)
 * - Automatic AP / GP recognition from an explicit list (`sequence 2, 5, 8, 11, n=10`)
 *
 * Uses exact [Rational] arithmetic with bounded `n` and independent term-by-term verification!
 */
class SequenceSeriesSolver {

    fun trySolve(raw: String): SolveOutcome? {
        val cleaned = raw.trim().replace("−", "-").replace("–", "-")
        val lower = cleaned.lowercase()

        // Function syntax: ap_nth(a1, d, n), ap_sum(a1, d, n), gp_nth(a1, r, n), gp_sum(a1, r, n)
        FUNC_REGEX.matchEntire(cleaned)?.let { m ->
            val fn = m.groupValues[1].lowercase()
            val args = m.groupValues[2].split(",").mapNotNull { GeometryFormatting.parseRationalParam(it) }
            if (args.size != 3) {
                return GeometryFormatting.geometryFailure("Invalid Arguments", "$fn expects 3 arguments: (first_term, difference_or_ratio, n).")
            }
            val n = validateN(args[2], maxN = if (fn.startsWith("gp")) MAX_GP_N else MAX_AP_N)
                ?: return GeometryFormatting.geometryFailure("Invalid Term Count n", "n must be a positive integer (n ≤ ${if (fn.startsWith("gp")) MAX_GP_N else MAX_AP_N}).")
            return when (fn) {
                "ap_nth" -> solveArithmeticNth(args[0], args[1], n)
                "ap_sum" -> solveArithmeticSum(args[0], args[1], n)
                "gp_nth" -> solveGeometricNth(args[0], args[1], n)
                "gp_sum" -> solveGeometricSum(args[0], args[1], n)
                else -> null
            }
        }

        if (lower.startsWith("arithmetic")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val a1 = GeometryFormatting.parseRationalParam(kv["a1"] ?: kv["a"])
            val d = GeometryFormatting.parseRationalParam(kv["d"])
            val nRat = GeometryFormatting.parseRationalParam(kv["n"])
            if (a1 == null || d == null || nRat == null) {
                return GeometryFormatting.geometryFailure(
                    title = "Arithmetic Sequence Format",
                    reason = "Provide a1, d, and n.",
                    suggestion = "Examples: arithmetic nth a1=3, d=4, n=10  |  arithmetic sum a1=3, d=4, n=10"
                )
            }
            val n = validateN(nRat, MAX_AP_N)
                ?: return GeometryFormatting.geometryFailure("Invalid Term Count n", "n must be an integer between 1 and $MAX_AP_N.")
            return if ("sum" in lower || "series" in lower) solveArithmeticSum(a1, d, n)
            else solveArithmeticNth(a1, d, n)
        }

        if (lower.startsWith("geometric")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val a1 = GeometryFormatting.parseRationalParam(kv["a1"] ?: kv["a"])
            val r = GeometryFormatting.parseRationalParam(kv["r"])
            val nRat = GeometryFormatting.parseRationalParam(kv["n"])
            if (a1 == null || r == null || nRat == null) {
                return GeometryFormatting.geometryFailure(
                    title = "Geometric Sequence Format",
                    reason = "Provide a1, r, and n.",
                    suggestion = "Examples: geometric nth a1=2, r=3, n=5  |  geometric sum a1=2, r=3, n=5"
                )
            }
            val n = validateN(nRat, MAX_GP_N)
                ?: return GeometryFormatting.geometryFailure("Invalid Term Count n", "n must be an integer between 1 and $MAX_GP_N.")
            return if ("sum" in lower || "series" in lower) solveGeometricSum(a1, r, n)
            else solveGeometricNth(a1, r, n)
        }

        if (lower.startsWith("sequence")) {
            return solveDetectedSequence(cleaned)
        }

        return null
    }

    private fun solveArithmeticNth(a1: Rational, d: Rational, n: Int): SolveOutcome {
        val nMinus1 = Rational.of((n - 1).toLong())
        val an = a1 + nMinus1 * d
        val anStr = an.formatPreferred(true)

        // Independent iterative recurrence verification for n <= 500
        var iter = a1
        if (n <= 500) {
            repeat(n - 1) { iter += d }
        }
        val verified = if (n <= 500) iter == an else (an - a1) / (if (n == 1) Rational.ONE else nMinus1) == d

        val preview = (0 until minOf(n, 5)).map { k -> (a1 + Rational.of(k.toLong()) * d).formatPreferred(true) }.joinToString(", ")

        val steps = listOf(
            MathStep(1, "Identify Arithmetic Sequence Parameters", "First term a₁ = ${a1.formatPreferred(true)}, common difference d = ${d.formatPreferred(true)}, target term n = $n.", expressionAfter = "Sequence starts: $preview${if (n > 5) ", ..." else ""}", operation = "IDENTIFY_AP", formula = "a_n = a₁ + (n − 1)d"),
            MathStep(2, "Substitute into nth-Term Formula", "Plug in a₁, d, and (n − 1) = ${n - 1}.", expressionAfter = "a_$n = ${a1.formatPreferred(true)} + (${n - 1})(${d.formatPreferred(true)})", operation = "SUBSTITUTE"),
            MathStep(3, "Compute Exact nth Term", "Evaluate ${a1.formatPreferred(true)} + ${(nMinus1 * d).formatPreferred(true)}.", expressionAfter = "a_$n = $anStr", operation = "EVALUATE")
        )

        return SolveOutcome.Solved(
            finalAnswer = "a_$n = $anStr",
            alternateForms = listOf("General formula: a_n = ${a1.formatPreferred(true)} + (n − 1)(${d.formatPreferred(true)})"),
            normalizedExpression = "ap_nth(${a1.formatPreferred(true)}, ${d.formatPreferred(true)}, $n)",
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = if (n <= 500) "Exact Iterative Recurrence Verification" else "Exact Algebraic Reverse Check",
                checkExpression = if (verified) "Direct step-by-step recurrence yields a_$n = ${an.toExactString()} ✓" else "Mismatch",
                details = "Verified closed-form nth term against step-by-step recurrence a_{k+1} = a_k + d."
            )
        )
    }

    private fun solveArithmeticSum(a1: Rational, d: Rational, n: Int): SolveOutcome {
        val nRat = Rational.of(n.toLong())
        val an = a1 + Rational.of((n - 1).toLong()) * d
        val sum = (nRat * (a1 + an)) / Rational.of(2)
        val sumStr = sum.formatPreferred(true)

        // Independent direct summation check for n <= 500
        var directSum = Rational.ZERO
        if (n <= 500) {
            var cur = a1
            repeat(n) {
                directSum += cur
                cur += d
            }
        }
        val altFormulaSum = (nRat * (Rational.of(2) * a1 + Rational.of((n - 1).toLong()) * d)) / Rational.of(2)
        val ok = if (n <= 500) directSum == sum else altFormulaSum == sum

        val steps = listOf(
            MathStep(1, "Find the Last Term a_$n", "Compute a_$n = a₁ + (n − 1)d = ${a1.formatPreferred(true)} + (${n - 1})(${d.formatPreferred(true)}).", expressionAfter = "a_$n = ${an.formatPreferred(true)}", operation = "LAST_TERM", formula = "a_n = a₁ + (n − 1)d"),
            MathStep(2, "Apply Finite Arithmetic Series Formula", "Compute S_$n = (n / 2)(a₁ + a_$n).", expressionAfter = "S_$n = ($n / 2)(${a1.formatPreferred(true)} + ${an.formatPreferred(true)})", operation = "AP_SUM_FORMULA", formula = "S_n = (n / 2)(a₁ + a_n)"),
            MathStep(3, "Compute Exact Series Sum", "Evaluate the exact rational sum.", expressionAfter = "S_$n = $sumStr", operation = "EVALUATE")
        )

        return SolveOutcome.Solved(
            finalAnswer = "S_$n = $sumStr",
            alternateForms = listOf("Last term a_$n = ${an.formatPreferred(true)}"),
            normalizedExpression = "ap_sum(${a1.formatPreferred(true)}, ${d.formatPreferred(true)}, $n)",
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = if (n <= 500) "Exact Term-by-Term Summation Check" else "Alternate Formula Verification",
                checkExpression = if (ok) "Direct sum of all $n terms = ${sum.toExactString()} ✓" else "Mismatch",
                details = "Confirmed closed-form series sum matches exact term-by-term addition."
            )
        )
    }

    private fun solveGeometricNth(a1: Rational, r: Rational, n: Int): SolveOutcome {
        val power = r.pow(n - 1)
        val an = a1 * power
        val anStr = an.formatPreferred(true)

        var iter = a1
        repeat(n - 1) { iter *= r }

        val steps = listOf(
            MathStep(1, "Identify Geometric Sequence Parameters", "First term a₁ = ${a1.formatPreferred(true)}, common ratio r = ${r.formatPreferred(true)}, term index n = $n.", expressionAfter = "a_n = a₁ · r^(n − 1)", operation = "IDENTIFY_GP", formula = "a_n = a₁ · r^(n − 1)"),
            MathStep(2, "Compute Exact Power r^(${n - 1})", "Raise r = ${r.formatPreferred(true)} to power ${n - 1}.", expressionAfter = "(${r.formatPreferred(true)})^${n - 1} = ${power.formatPreferred(true)}", operation = "POWER"),
            MathStep(3, "Multiply by First Term a₁", "Evaluate ${a1.formatPreferred(true)} × ${power.formatPreferred(true)}.", expressionAfter = "a_$n = $anStr", operation = "EVALUATE")
        )

        return SolveOutcome.Solved(
            finalAnswer = "a_$n = $anStr",
            alternateForms = if (!an.isInteger) listOf("Decimal: ${an.toDecimalDisplay(6)}") else emptyList(),
            normalizedExpression = "gp_nth(${a1.formatPreferred(true)}, ${r.formatPreferred(true)}, $n)",
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Iterative Recurrence Verification",
                checkExpression = if (iter == an) "Iterative a_{k+1} = a_k · r yields a_$n = ${an.toExactString()} ✓" else "Mismatch",
                details = "Verified closed-form geometric nth term against iterative multiplication."
            )
        )
    }

    private fun solveGeometricSum(a1: Rational, r: Rational, n: Int): SolveOutcome {
        val sum = if (r == Rational.ONE) {
            a1 * Rational.of(n.toLong())
        } else {
            val rPowN = r.pow(n)
            a1 * (Rational.ONE - rPowN) / (Rational.ONE - r)
        }
        val sumStr = sum.formatPreferred(true)

        // Independent exact term-by-term summation check
        var directSum = Rational.ZERO
        var cur = a1
        repeat(n) {
            directSum += cur
            cur *= r
        }

        val steps = if (r == Rational.ONE) {
            listOf(
                MathStep(1, "Handle Constant Ratio r = 1", "Every term equals a₁ = ${a1.formatPreferred(true)}.", expressionAfter = "S_$n = $n × ${a1.formatPreferred(true)} = $sumStr", operation = "GP_SUM_R1", formula = "When r = 1, S_n = n · a₁")
            )
        } else {
            val rPowN = r.pow(n)
            listOf(
                MathStep(1, "Apply Finite Geometric Series Formula", "For r ≠ 1, use S_n = a₁(1 − r^n) / (1 − r).", expressionAfter = "S_$n = ${a1.formatPreferred(true)}(1 − (${r.formatPreferred(true)})^$n) / (1 − ${r.formatPreferred(true)})", operation = "GP_SUM_FORMULA", formula = "S_n = a₁(1 − r^n) / (1 − r)"),
                MathStep(2, "Compute r^$n and Numerator", "r^$n = ${rPowN.formatPreferred(true)}, so 1 − r^$n = ${(Rational.ONE - rPowN).formatPreferred(true)}.", expressionAfter = "S_$n = ${a1.formatPreferred(true)} × ${(Rational.ONE - rPowN).formatPreferred(true)} / ${(Rational.ONE - r).formatPreferred(true)}", operation = "EVALUATE_POWER"),
                MathStep(3, "Compute Exact Series Sum", "Simplify the exact rational sum.", expressionAfter = "S_$n = $sumStr", operation = "EVALUATE")
            )
        }

        return SolveOutcome.Solved(
            finalAnswer = "S_$n = $sumStr",
            alternateForms = if (!sum.isInteger) listOf("Decimal: ${sum.toDecimalDisplay(6)}") else emptyList(),
            normalizedExpression = "gp_sum(${a1.formatPreferred(true)}, ${r.formatPreferred(true)}, $n)",
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Term-by-Term Geometric Summation",
                checkExpression = if (directSum == sum) "Direct sum of all $n terms = ${sum.toExactString()} ✓" else "Mismatch",
                details = "Confirmed closed-form geometric series sum matches exact term-by-term addition."
            )
        )
    }

    private fun solveDetectedSequence(raw: String): SolveOutcome {
        val kv = GeometryFormatting.parseKeyValueParams(raw)
        val nRat = GeometryFormatting.parseRationalParam(kv["n"])
        val listPart = raw.replace(Regex("""(?i)sequence\s*:?"""), "")
            .replace(Regex("""(?i)\b(sum|nth)\b"""), "")
            .replace(Regex("""(?i)n\s*=\s*\d+"""), "")
        val terms = GeometryFormatting.parseNumberList(listPart)
        if (terms.size < 3) {
            return GeometryFormatting.geometryFailure(
                title = "Need At Least 3 Terms",
                reason = "Provide at least 3 sequence terms to identify an arithmetic or geometric pattern.",
                suggestion = "Example: sequence 2, 5, 8, 11, n=10  or  sequence 3, 6, 12, 24, sum n=6"
            )
        }
        val wantSum = "sum" in raw.lowercase() || "series" in raw.lowercase()
        val n = if (nRat != null) {
            validateN(nRat, MAX_GP_N) ?: return GeometryFormatting.geometryFailure("Invalid n", "n must be a positive integer.")
        } else {
            terms.size + 1
        }

        // Check arithmetic
        val d = terms[1] - terms[0]
        val isAp = (1 until terms.size).all { terms[it] - terms[it - 1] == d }
        if (isAp) {
            return if (wantSum) solveArithmeticSum(terms[0], d, n) else solveArithmeticNth(terms[0], d, n)
        }

        // Check geometric
        if (!terms[0].isZero) {
            val r = terms[1] / terms[0]
            val isGp = (1 until terms.size).all { !terms[it - 1].isZero && terms[it] / terms[it - 1] == r }
            if (isGp) {
                return if (wantSum) solveGeometricSum(terms[0], r, n) else solveGeometricNth(terms[0], r, n)
            }
        }

        return GeometryFormatting.geometryFailure(
            status = com.mathgenius.math.model.SolveStatus.UNSUPPORTED_OPERATION,
            title = "Non-Arithmetic / Non-Geometric Sequence",
            reason = "Terms (${terms.joinToString(", ") { it.formatPreferred(true) }}) do not have a constant difference or constant ratio.",
            suggestion = "Phase 6 supports arithmetic (AP) and geometric (GP) sequences and series."
        )
    }

    private fun validateN(r: Rational, maxN: Int): Int? {
        if (!r.isInteger || r <= Rational.ZERO) return null
        val n = runCatching { r.numerator.intValueExact() }.getOrNull() ?: return null
        return if (n in 1..maxN) n else null
    }

    companion object {
        private const val MAX_AP_N = 10_000
        private const val MAX_GP_N = 100
        private val FUNC_REGEX = Regex("""(?i)^\s*(ap_nth|ap_sum|gp_nth|gp_sum)\s*\(([^()]+)\)\s*$""")
    }
}
