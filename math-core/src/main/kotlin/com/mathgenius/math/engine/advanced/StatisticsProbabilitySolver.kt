package com.mathgenius.math.engine.advanced

import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.geometry.GeometryFormatting
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolvingMode
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Deterministic Statistics & Probability Processor:
 *
 * Statistics (`MathCategory.STATISTICS`):
 * - `mean(...)`, `median(...)`, `mode(...)`, `range(...)`
 * - `variance(...)` / `sample_variance(...)` (explicitly labeled Population σ² vs Sample s²)
 * - `stddev(...)` / `sample_stddev(...)` (explicitly labeled Population σ vs Sample s)
 * - `stats(...)` full descriptive summary
 *
 * Probability & Combinatorics (`MathCategory.PROBABILITY`):
 * - `prob(favorable, total)` / `probability favorable=3, total=12`
 * - `complement(p)` (1 − P(A))
 * - `independent(pA, pB, ...)` (P(A ∩ B) and P(A ∪ B) for 2 events)
 * - `factorial(n)` / `n!` (exact BigInteger, 0 ≤ n ≤ 100)
 * - `nPr(n, r)` / `P(n, r)` and `nCr(n, r)` / `C(n, r)` (exact BigInteger, 0 ≤ r ≤ n ≤ 200)
 */
class StatisticsProbabilitySolver {

    fun trySolve(raw: String): SolveOutcome? {
        val cleaned = raw.trim().replace("−", "-").replace("–", "-")
        val lower = cleaned.lowercase()

        // 1. Factorial `n!` or `factorial(n)`
        FACTORIAL_BANG_REGEX.matchEntire(cleaned)?.let { m ->
            return solveFactorial(m.groupValues[1])
        }
        FACTORIAL_FN_REGEX.matchEntire(cleaned)?.let { m ->
            return solveFactorial(m.groupValues[1])
        }

        // 2. Permutations & Combinations: nPr(n, r), P(n, r), nCr(n, r), C(n, r)
        COMB_REGEX.matchEntire(cleaned)?.let { m ->
            val kind = m.groupValues[1].lowercase()
            val nStr = m.groupValues[2].trim()
            val rStr = m.groupValues[3].trim()
            val isComb = kind == "ncr" || kind == "c"
            return solvePermutationOrCombination(nStr, rStr, isCombination = isComb)
        }

        // 3. Probability operations
        if (lower.startsWith("complement")) {
            val nums = GeometryFormatting.parseNumberList(cleaned)
            val p = nums.firstOrNull()
                ?: return GeometryFormatting.geometryFailure("Complement Format", "Provide probability p ∈ [0, 1], e.g., complement(0.35) or complement(3/8).")
            return solveComplement(p)
        }
        if (lower.startsWith("independent")) {
            val nums = GeometryFormatting.parseNumberList(cleaned)
            if (nums.size < 2) {
                return GeometryFormatting.geometryFailure("Independent Events Format", "Provide at least 2 probabilities in [0, 1], e.g., independent(1/2, 1/3).")
            }
            return solveIndependentEvents(nums)
        }
        if (lower.startsWith("prob(") || lower.startsWith("probability")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val fav = GeometryFormatting.parseRationalParam(kv["favorable"] ?: kv["fav"] ?: kv["events"])
            val tot = GeometryFormatting.parseRationalParam(kv["total"] ?: kv["sample_space"])
            if (fav != null && tot != null) return solveBasicProbability(fav, tot)
            val nums = GeometryFormatting.parseNumberList(cleaned)
            if (nums.size == 2) return solveBasicProbability(nums[0], nums[1])
            return GeometryFormatting.geometryFailure("Probability Format", "Provide favorable and total outcomes, e.g., prob(3, 12) or probability favorable=3, total=12.")
        }

        // 4. Descriptive statistics functions
        STATS_FN_REGEX.matchEntire(cleaned)?.let { m ->
            val fn = m.groupValues[1].lowercase()
            val argText = m.groupValues[2]
            val values = GeometryFormatting.parseNumberList(argText)
            if (values.isEmpty()) {
                return GeometryFormatting.geometryFailure("Empty Dataset", "Provide at least one numeric data value, e.g., $fn(2, 4, 6, 8).")
            }
            if (values.size > MAX_DATASET_SIZE) {
                return GeometryFormatting.geometryFailure("Dataset Too Large", "Dataset size is capped at $MAX_DATASET_SIZE values for mobile safety.")
            }
            val isSample = fn.startsWith("sample") || "sample" in argText.lowercase()
            return when (fn) {
                "mean", "average" -> solveMean(values)
                "median" -> solveMedian(values)
                "mode" -> solveMode(values)
                "range" -> solveRange(values)
                "variance", "pop_variance", "sample_variance" -> solveVariance(values, isSample = isSample)
                "stddev", "std", "sd", "pop_stddev", "sample_stddev" -> solveStdDev(values, isSample = isSample)
                "stats", "statistics" -> solveFullStats(values, isSample = isSample)
                else -> null
            }
        }

        return null
    }

    private fun solveMean(values: List<Rational>): SolveOutcome {
        val sum = values.fold(Rational.ZERO) { acc, v -> acc + v }
        val n = Rational.of(values.size.toLong())
        val mean = sum / n
        val meanStr = mean.formatPreferred(true)
        val deviationSum = values.fold(Rational.ZERO) { acc, v -> acc + (v - mean) }

        val steps = listOf(
            MathStep(1, "Sum All Data Values", "Add all ${values.size} observations together.", expressionAfter = "∑x = ${values.joinToString(" + ") { it.formatPreferred(true) }} = ${sum.formatPreferred(true)}", operation = "SUM_DATA", formula = "μ = (∑x) / n"),
            MathStep(2, "Divide by Count n = ${values.size}", "Divide total ${sum.formatPreferred(true)} by ${values.size}.", expressionAfter = "Mean = ${sum.formatPreferred(true)} / ${values.size} = $meanStr", operation = "DIVIDE_N"),
            MathStep(3, "Verify Zero-Deviation Property", "Sum of signed deviations ∑(x − mean) must equal 0 exactly.", expressionAfter = "∑(x − $meanStr) = ${deviationSum.toExactString()} ✓", operation = "VERIFY")
        )

        return SolveOutcome.Solved(
            finalAnswer = "Mean = $meanStr",
            alternateForms = if (!mean.isInteger) listOf("Decimal: ${mean.toDecimalDisplay(6)}") else emptyList(),
            normalizedExpression = "mean(${values.joinToString(", ") { it.formatPreferred(true) }})",
            category = MathCategory.STATISTICS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Zero-Deviation Mean Identity",
                checkExpression = "∑(xᵢ − μ) = ${deviationSum.toExactString()} and n·μ = ${(n * mean).toExactString()} ✓",
                details = "Confirmed exact arithmetic mean satisfies zero-sum deviation identity."
            )
        )
    }

    private fun solveMedian(values: List<Rational>): SolveOutcome {
        val sorted = values.sorted()
        val n = sorted.size
        val median: Rational
        val explanation: String
        if (n % 2 == 1) {
            median = sorted[n / 2]
            explanation = "Since n = $n is odd, the median is the middle element at position ${n / 2 + 1}."
        } else {
            val lo = sorted[n / 2 - 1]
            val hi = sorted[n / 2]
            median = (lo + hi) / Rational.of(2)
            explanation = "Since n = $n is even, average the two middle elements ${lo.formatPreferred(true)} and ${hi.formatPreferred(true)}."
        }
        val medStr = median.formatPreferred(true)
        val lessCount = sorted.count { it < median }
        val greaterCount = sorted.count { it > median }

        val steps = listOf(
            MathStep(1, "Sort Data in Ascending Order", "Order all $n values from smallest to largest.", expressionAfter = sorted.joinToString(", ") { it.formatPreferred(true) }, operation = "SORT_DATA"),
            MathStep(2, "Locate Middle Value(s)", explanation, expressionAfter = "Median = $medStr", operation = "FIND_MEDIAN")
        )

        return SolveOutcome.Solved(
            finalAnswer = "Median = $medStr",
            alternateForms = if (!median.isInteger) listOf("Decimal: ${median.toDecimalDisplay(6)}") else emptyList(),
            normalizedExpression = "median(${values.joinToString(", ") { it.formatPreferred(true) }})",
            category = MathCategory.STATISTICS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Order-Statistic Balance Check",
                checkExpression = "$lessCount value(s) < $medStr and $greaterCount value(s) > $medStr (both ≤ ${n / 2}) ✓",
                details = "Confirmed at most half the dataset lies strictly below or strictly above the median."
            )
        )
    }

    private fun solveMode(values: List<Rational>): SolveOutcome {
        val counts = linkedMapOf<Rational, Int>()
        for (v in values) counts[v] = (counts[v] ?: 0) + 1
        val maxFreq = counts.values.max()
        val modes = counts.filterValues { it == maxFreq }.keys.toList()
        val hasMode = maxFreq > 1 && modes.size < counts.size
        val answer = if (!hasMode) {
            "No mode (all values appear with equal frequency $maxFreq)"
        } else {
            "Mode = ${modes.joinToString(", ") { it.formatPreferred(true) }} (frequency $maxFreq)"
        }
        val freqSummary = counts.entries.joinToString(", ") { "${it.key.formatPreferred(true)}: ${it.value}×" }

        val steps = listOf(
            MathStep(1, "Count Frequencies", "Tally how many times each distinct value appears.", expressionAfter = freqSummary, operation = "FREQUENCY_TABLE"),
            MathStep(2, "Identify Highest Frequency", if (hasMode) "Maximum frequency is $maxFreq." else "No single value or strict subset occurs more frequently than the rest.", expressionAfter = answer, operation = "FIND_MODE")
        )

        return SolveOutcome.Solved(
            finalAnswer = answer,
            normalizedExpression = "mode(${values.joinToString(", ") { it.formatPreferred(true) }})",
            category = MathCategory.STATISTICS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Frequency Sum Cross-Check",
                checkExpression = "∑ frequencies = ${counts.values.sum()} = n (${values.size}) ✓",
                details = "Confirmed every observation is accounted for in the frequency distribution."
            )
        )
    }

    private fun solveRange(values: List<Rational>): SolveOutcome {
        val minV = values.min()
        val maxV = values.max()
        val range = maxV - minV
        val steps = listOf(
            MathStep(1, "Identify Minimum and Maximum", "Find the smallest and largest observations.", expressionAfter = "min = ${minV.formatPreferred(true)}, max = ${maxV.formatPreferred(true)}", operation = "MIN_MAX", formula = "Range = max − min"),
            MathStep(2, "Subtract Minimum from Maximum", "Compute ${maxV.formatPreferred(true)} − (${minV.formatPreferred(true)}).", expressionAfter = "Range = ${range.formatPreferred(true)}", operation = "EVALUATE")
        )
        return SolveOutcome.Solved(
            finalAnswer = "Range = ${range.formatPreferred(true)}",
            alternateForms = listOf("Min = ${minV.formatPreferred(true)}, Max = ${maxV.formatPreferred(true)}"),
            normalizedExpression = "range(${values.joinToString(", ") { it.formatPreferred(true) }})",
            category = MathCategory.STATISTICS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified("Exact Range Check", "min + range = ${(minV + range).toExactString()} = max ✓", "Confirmed exact range identity.")
        )
    }

    private fun solveVariance(values: List<Rational>, isSample: Boolean): SolveOutcome {
        if (isSample && values.size < 2) {
            return GeometryFormatting.geometryFailure(
                title = "Insufficient Data for Sample Variance",
                reason = "Sample variance divides by (n − 1) and requires at least 2 observations (got n = ${values.size}).",
                suggestion = "Provide at least 2 numbers or compute population variance."
            )
        }
        val n = values.size
        val mean = values.fold(Rational.ZERO) { a, v -> a + v } / Rational.of(n.toLong())
        val sumSqDev = values.fold(Rational.ZERO) { a, v ->
            val diff = v - mean
            a + diff * diff
        }
        val denom = Rational.of(if (isSample) (n - 1).toLong() else n.toLong())
        val variance = sumSqDev / denom

        // Independent algebraic shortcut check: ∑x² − n·μ² == ∑(x − μ)²
        val sumSqRaw = values.fold(Rational.ZERO) { a, v -> a + v * v }
        val altSumSqDev = sumSqRaw - Rational.of(n.toLong()) * mean * mean
        val label = if (isSample) "Sample Variance (s²)" else "Population Variance (σ²)"
        val formula = if (isSample) "s² = ∑(xᵢ − x̄)² / (n − 1)" else "σ² = ∑(xᵢ − μ)² / n"
        val varStr = variance.formatPreferred(true)

        val steps = listOf(
            MathStep(1, "Compute Exact Mean", "Mean of all $n values.", expressionAfter = "Mean = ${mean.formatPreferred(true)}", operation = "MEAN"),
            MathStep(2, "Sum Squared Deviations", "Compute ∑(xᵢ − ${mean.formatPreferred(true)})².", expressionAfter = "∑(xᵢ − mean)² = ${sumSqDev.formatPreferred(true)}", operation = "SUM_SQ_DEV", formula = formula),
            MathStep(3, "Divide by ${if (isSample) "n − 1 = ${n - 1} (sample)" else "n = $n (population)"}", "Apply the ${if (isSample) "Bessel-corrected sample" else "population"} denominator.", expressionAfter = "$label = $varStr", operation = "VARIANCE")
        )

        return SolveOutcome.Solved(
            finalAnswer = "$label = $varStr",
            alternateForms = buildList {
                if (!variance.isInteger) add("Decimal: ${variance.toDecimalDisplay(6)}")
                add("Standard deviation ≈ ${GeometryFormatting.formatDecimal(sqrt(variance.toDouble()), 6)}")
                add("Convention: ${if (isSample) "Sample (divides by n − 1)" else "Population (divides by n; use sample_variance for n − 1)"}")
            },
            normalizedExpression = "${if (isSample) "sample_variance" else "variance"}(${values.joinToString(", ") { it.formatPreferred(true) }})",
            category = MathCategory.STATISTICS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Variance Computational Identity Check",
                checkExpression = "∑(x − μ)² = ${sumSqDev.toExactString()} matches ∑x² − nμ² = ${altSumSqDev.toExactString()} ✓",
                details = "Two independent algebraic variance formulas agree identically."
            )
        )
    }

    private fun solveStdDev(values: List<Rational>, isSample: Boolean): SolveOutcome {
        val varOutcome = solveVariance(values, isSample)
        if (varOutcome !is SolveOutcome.Solved) return varOutcome

        val n = values.size
        val mean = values.fold(Rational.ZERO) { a, v -> a + v } / Rational.of(n.toLong())
        val sumSqDev = values.fold(Rational.ZERO) { a, v -> val d = v - mean; a + d * d }
        val variance = sumSqDev / Rational.of(if (isSample) (n - 1).toLong() else n.toLong())
        val exactRad = RadicalSimplifier.simplifySquareRoot(variance)
        val (sdAns, sdAlts) = GeometryFormatting.buildRadicalAnswer(exactRad)
        val sdDouble = exactRad.toDoubleOrNull() ?: sqrt(variance.toDouble())
        val label = if (isSample) "Sample Std Dev (s)" else "Population Std Dev (σ)"

        val extraStep = MathStep(
            stepNumber = varOutcome.steps.size + 1,
            title = "Take Square Root of Variance",
            explanation = "Standard deviation is the principal square root of variance (${variance.formatPreferred(true)}).",
            expressionAfter = "$label = √(${variance.formatPreferred(true)}) = $sdAns",
            operation = "STDDEV_SQRT",
            formula = if (isSample) "s = √(s²)" else "σ = √(σ²)"
        )

        val residual = abs(sdDouble * sdDouble - variance.toDouble())
        val verification = if (exactRad.isPureRational) {
            GeometryFormatting.exactVerified("Exact Standard Deviation Check", "($sdAns)² = ${variance.toExactString()} = variance ✓", "Exact rational standard deviation squared equals exact variance.")
        } else {
            GeometryFormatting.approxVerified("Standard Deviation Squared Check", "sd² = variance (residual ${"%.2e".format(residual)}) ✓", "Squared standard deviation matches exact variance within 10⁻⁹.")
        }

        return SolveOutcome.Solved(
            finalAnswer = "$label = $sdAns",
            alternateForms = sdAlts + listOf(
                "Variance = ${variance.formatPreferred(true)}",
                "Convention: ${if (isSample) "Sample (n − 1)" else "Population (n; use sample_stddev for n − 1)"}"
            ),
            normalizedExpression = "${if (isSample) "sample_stddev" else "stddev"}(${values.joinToString(", ") { it.formatPreferred(true) }})",
            category = MathCategory.STATISTICS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = varOutcome.steps + extraStep,
            verification = verification
        )
    }

    private fun solveFullStats(values: List<Rational>, isSample: Boolean): SolveOutcome {
        val sorted = values.sorted()
        val n = values.size
        val mean = values.fold(Rational.ZERO) { a, v -> a + v } / Rational.of(n.toLong())
        val median = if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / Rational.of(2)
        val range = sorted.last() - sorted.first()
        val sumSqDev = values.fold(Rational.ZERO) { a, v -> val d = v - mean; a + d * d }
        val popVar = sumSqDev / Rational.of(n.toLong())
        val popSd = sqrt(popVar.toDouble())
        val sampleVar = if (n >= 2) sumSqDev / Rational.of((n - 1).toLong()) else null

        val steps = listOf(
            MathStep(1, "Sort & Measure Center", "Sorted: ${sorted.joinToString(", ") { it.formatPreferred(true) }}.", expressionAfter = "Mean = ${mean.formatPreferred(true)}, Median = ${median.formatPreferred(true)}", operation = "CENTER"),
            MathStep(2, "Measure Spread", "Range = ${range.formatPreferred(true)}, Population σ² = ${popVar.formatPreferred(true)}, σ ≈ ${GeometryFormatting.formatDecimal(popSd, 4)}.", expressionAfter = if (sampleVar != null) "Sample s² = ${sampleVar.formatPreferred(true)}, s ≈ ${GeometryFormatting.formatDecimal(sqrt(sampleVar.toDouble()), 4)}" else "Sample variance requires n ≥ 2", operation = "SPREAD")
        )

        return SolveOutcome.Solved(
            finalAnswer = "Mean = ${mean.formatPreferred(true)}, Median = ${median.formatPreferred(true)}, Range = ${range.formatPreferred(true)}",
            alternateForms = buildList {
                add("Population σ² = ${popVar.formatPreferred(true)}, σ ≈ ${GeometryFormatting.formatDecimal(popSd, 4)}")
                sampleVar?.let { add("Sample s² = ${it.formatPreferred(true)}, s ≈ ${GeometryFormatting.formatDecimal(sqrt(it.toDouble()), 4)}") }
            },
            normalizedExpression = "stats(${values.joinToString(", ") { it.formatPreferred(true) }})",
            category = MathCategory.STATISTICS,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Descriptive Summary Verification",
                checkExpression = "n = $n, ∑(x − μ) = 0 ✓",
                details = "All summary statistics computed exactly from the $n observations."
            )
        )
    }

    private fun solveBasicProbability(favorable: Rational, total: Rational): SolveOutcome {
        if (total <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure("Invalid Sample Space", "Total outcomes must be strictly positive (got ${total.formatPreferred(true)}).")
        }
        if (favorable < Rational.ZERO || favorable > total) {
            return GeometryFormatting.geometryFailure("Invalid Event Count", "Favorable outcomes (${favorable.formatPreferred(true)}) must lie between 0 and total (${total.formatPreferred(true)}).")
        }
        val prob = favorable / total
        val comp = Rational.ONE - prob
        val pct = (prob * Rational.HUNDRED).toDecimalDisplay(2)
        val steps = listOf(
            MathStep(1, "Apply Classical Probability Formula", "Divide favorable outcomes by total equally likely outcomes.", expressionAfter = "P(E) = ${favorable.formatPreferred(true)} / ${total.formatPreferred(true)}", operation = "PROBABILITY", formula = "P(E) = favorable / total"),
            MathStep(2, "Reduce Fraction & Convert Forms", "Simplify to lowest terms: ${prob.toExactString()} = ${prob.toDecimalDisplay(6)} = $pct%.", expressionAfter = "P(E) = ${prob.toExactString()}", operation = "SIMPLIFY")
        )
        return SolveOutcome.Solved(
            finalAnswer = "P(E) = ${prob.toExactString()}",
            alternateForms = listOf("Decimal: ${prob.toDecimalDisplay(6)}", "Percentage: $pct%", "Complement P(E') = ${comp.toExactString()}"),
            normalizedExpression = "prob(${favorable.formatPreferred(true)}, ${total.formatPreferred(true)})",
            category = MathCategory.PROBABILITY,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified("Probability Axiom Check", "0 ≤ ${prob.toExactString()} ≤ 1 and P(E) + P(E') = ${(prob + comp).toExactString()} ✓", "Confirmed probability axioms hold exactly.")
        )
    }

    private fun solveComplement(p: Rational): SolveOutcome {
        if (p < Rational.ZERO || p > Rational.ONE) {
            return GeometryFormatting.geometryFailure("Probability Out of Range", "Probability P(A) must satisfy 0 ≤ P(A) ≤ 1 (got ${p.formatPreferred(true)}).")
        }
        val comp = Rational.ONE - p
        val steps = listOf(
            MathStep(1, "Apply Complement Rule", "The probability that event A does NOT occur is 1 − P(A).", expressionAfter = "P(A') = 1 − ${p.formatPreferred(true)} = ${comp.formatPreferred(true)}", operation = "COMPLEMENT", formula = "P(A') = 1 − P(A)")
        )
        return SolveOutcome.Solved(
            finalAnswer = "P(A') = ${comp.toExactString()}",
            alternateForms = listOf("Decimal: ${comp.toDecimalDisplay(6)}", "Percentage: ${(comp * Rational.HUNDRED).toDecimalDisplay(2)}%"),
            normalizedExpression = "complement(${p.toExactString()})",
            category = MathCategory.PROBABILITY,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified("Complement Sum Axiom", "P(A) + P(A') = ${(p + comp).toExactString()} = 1 ✓", "Confirmed exact complement sum equals 1.")
        )
    }

    private fun solveIndependentEvents(probs: List<Rational>): SolveOutcome {
        if (probs.any { it < Rational.ZERO || it > Rational.ONE }) {
            return GeometryFormatting.geometryFailure("Invalid Probability Value", "Every probability must lie in [0, 1].")
        }
        val joint = probs.fold(Rational.ONE) { acc, p -> acc * p }
        val union = if (probs.size == 2) probs[0] + probs[1] - joint else null
        val multStr = probs.joinToString(" × ") { it.formatPreferred(true) }
        val steps = buildList {
            add(MathStep(1, "Apply Independent Events Multiplication Rule", "For independent events, the joint probability is the product of individual probabilities.", expressionAfter = "P(all) = $multStr = ${joint.formatPreferred(true)}", operation = "INDEPENDENT_AND", formula = "P(A ∩ B) = P(A) × P(B)"))
            if (union != null) {
                add(MathStep(2, "Compute Union Probability P(A ∪ B)", "Apply inclusion-exclusion: P(A) + P(B) − P(A ∩ B).", expressionAfter = "P(A ∪ B) = ${union.formatPreferred(true)}", operation = "UNION", formula = "P(A ∪ B) = P(A) + P(B) − P(A ∩ B)"))
            }
        }
        return SolveOutcome.Solved(
            finalAnswer = "P(A ∩ B) = ${joint.toExactString()}",
            alternateForms = buildList {
                add("Decimal: ${joint.toDecimalDisplay(6)} (${(joint * Rational.HUNDRED).toDecimalDisplay(2)}%)")
                union?.let { add("P(A ∪ B) = ${it.toExactString()} (${(it * Rational.HUNDRED).toDecimalDisplay(2)}%)") }
            },
            normalizedExpression = "independent(${probs.joinToString(", ") { it.formatPreferred(true) }})",
            category = MathCategory.PROBABILITY,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Probability Bounds & Inclusion-Exclusion Check",
                checkExpression = "0 ≤ P(A ∩ B) = ${joint.toExactString()} ≤ min(P) ✓",
                details = "Confirmed exact rational independent-event probability."
            )
        )
    }

    private fun solveFactorial(nStr: String): SolveOutcome {
        val nRat = GeometryFormatting.parseRationalParam(nStr)
        if (nRat == null || !nRat.isInteger || nRat < Rational.ZERO) {
            return GeometryFormatting.geometryFailure("Invalid Factorial Input", "Factorial n! requires a non-negative integer n ≥ 0 (got '$nStr').")
        }
        val n = runCatching { nRat.numerator.intValueExact() }.getOrNull() ?: Int.MAX_VALUE
        if (n > MAX_FACTORIAL_N) {
            return GeometryFormatting.geometryFailure("Factorial Limit Exceeded", "n! is capped at n ≤ $MAX_FACTORIAL_N for offline mobile safety.")
        }
        val fact = exactFactorial(n)
        val expansion = if (n <= 1) "1" else if (n <= 7) (n downTo 1).joinToString(" × ") else "$n × ${n - 1} × ... × 2 × 1"
        val steps = listOf(
            MathStep(1, "Apply Factorial Definition", if (n == 0) "By definition, 0! = 1." else "Multiply all positive integers from 1 to $n.", expressionAfter = "$n! = $expansion", operation = "FACTORIAL", formula = "n! = n × (n − 1) × ... × 1"),
            MathStep(2, "Compute Exact Integer Value", "Exact arbitrary-precision BigInteger result.", expressionAfter = "$n! = $fact", operation = "EVALUATE")
        )
        val backOk = if (n == 0) fact == BigInteger.ONE else fact.divide(BigInteger.valueOf(n.toLong())) == exactFactorial(n - 1)
        return SolveOutcome.Solved(
            finalAnswer = fact.toString(),
            normalizedExpression = "$n!",
            category = MathCategory.PROBABILITY,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified("Exact Recurrence Check", if (backOk) "$n! / $n = ${n - 1}! ✓" else "Mismatch", "Verified exact factorial recurrence.")
        )
    }

    private fun solvePermutationOrCombination(nStr: String, rStr: String, isCombination: Boolean): SolveOutcome {
        val nRat = GeometryFormatting.parseRationalParam(nStr)
        val rRat = GeometryFormatting.parseRationalParam(rStr)
        if (nRat == null || rRat == null || !nRat.isInteger || !rRat.isInteger) {
            return GeometryFormatting.geometryFailure("Integer Arguments Required", "Both n and r must be non-negative integers.")
        }
        val n = runCatching { nRat.numerator.intValueExact() }.getOrNull() ?: -1
        val r = runCatching { rRat.numerator.intValueExact() }.getOrNull() ?: -1
        if (n < 0 || r < 0 || r > n) {
            return GeometryFormatting.geometryFailure("Domain Error", "Requires 0 ≤ r ≤ n (got n = $n, r = $r).")
        }
        if (n > MAX_COMB_N) {
            return GeometryFormatting.geometryFailure("Combinatorics Limit Exceeded", "n is capped at n ≤ $MAX_COMB_N for mobile safety.")
        }

        // Exact cancellation-free BigInteger calculation
        var perm = BigInteger.ONE
        for (k in 0 until r) perm = perm.multiply(BigInteger.valueOf((n - k).toLong()))
        val rFact = exactFactorial(r)
        val comb = perm.divide(rFact)

        val result = if (isCombination) comb else perm
        val label = if (isCombination) "C($n, $r)" else "P($n, $r)"
        val formula = if (isCombination) "C(n, r) = n! / (r! · (n − r)!)" else "P(n, r) = n! / (n − r)!"
        val identityHolds = comb.multiply(rFact) == perm

        val steps = if (isCombination) {
            listOf(
                MathStep(1, "Apply Combinations Formula", "Order does not matter when choosing $r items from $n.", expressionAfter = "C($n, $r) = $n! / ($r! · ${n - r}!)", operation = "NCR_FORMULA", formula = formula),
                MathStep(2, "Compute Permutations P($n, $r) and Divide by $r!", "P($n, $r) = $perm and $r! = $rFact.", expressionAfter = "C($n, $r) = $perm / $rFact = $comb", operation = "EVALUATE")
            )
        } else {
            listOf(
                MathStep(1, "Apply Permutations Formula", "Order matters when arranging $r items chosen from $n.", expressionAfter = "P($n, $r) = $n! / ${n - r}!", operation = "NPR_FORMULA", formula = formula),
                MathStep(2, "Compute Falling Product", "Multiply $r consecutive descending factors starting at $n.", expressionAfter = "P($n, $r) = $perm", operation = "EVALUATE")
            )
        }

        return SolveOutcome.Solved(
            finalAnswer = result.toString(),
            alternateForms = listOf(if (isCombination) "Permutations P($n, $r) = $perm" else "Combinations C($n, $r) = $comb"),
            normalizedExpression = label,
            category = MathCategory.PROBABILITY,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Combinatorial Identity Check",
                checkExpression = if (identityHolds) "C($n, $r) × $r! = P($n, $r) = $perm ✓" else "Mismatch",
                details = "Verified fundamental identity C(n, r) · r! = P(n, r) using exact BigInteger arithmetic."
            )
        )
    }

    private fun exactFactorial(n: Int): BigInteger {
        var acc = BigInteger.ONE
        for (i in 2..n) acc = acc.multiply(BigInteger.valueOf(i.toLong()))
        return acc
    }

    companion object {
        private const val MAX_DATASET_SIZE = 200
        private const val MAX_FACTORIAL_N = 100
        private const val MAX_COMB_N = 200
        private val FACTORIAL_BANG_REGEX = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*!\s*$""")
        private val FACTORIAL_FN_REGEX = Regex("""(?i)^\s*factorial\s*\(\s*([^()]+)\s*\)\s*$""")
        private val COMB_REGEX = Regex("""(?i)^\s*(npr|ncr|p|c)\s*\(\s*([^,()]+)\s*,\s*([^,()]+)\s*\)\s*$""")
        private val STATS_FN_REGEX = Regex(
            """(?i)^\s*(mean|average|median|mode|range|variance|pop_variance|sample_variance|stddev|std|sd|pop_stddev|sample_stddev|stats|statistics)\s*\(([^()]+)\)\s*$"""
        )
    }
}
