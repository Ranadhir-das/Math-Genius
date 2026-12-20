package com.mathgenius.math.model

/**
 * Core mathematical domains supported by Math Genius.
 *
 * Kept pure Kotlin (no Android or Compose dependencies) so both the future
 * offline mathematics engine (Phase 2) and persistence/UI layers share a
 * single canonical taxonomy.
 */
enum class MathCategory(
    val storageKey: String,
    val displayName: String,
    val symbolBadge: String,
    val shortDescription: String,
    val plannedCapabilities: List<String>
) {
    ARITHMETIC(
        storageKey = "arithmetic",
        displayName = "Arithmetic",
        symbolBadge = "÷",
        shortDescription = "Order of operations, integers & decimals",
        plannedCapabilities = listOf(
            "PEMDAS / BODMAS multi-step expression evaluation",
            "Powers, square roots, percentages, and absolute values",
            "Prime factorization, GCD, and LCM breakdowns"
        )
    ),
    ALGEBRA(
        storageKey = "algebra",
        displayName = "Algebra",
        symbolBadge = "x",
        shortDescription = "Linear, quadratic & symbolic equations",
        plannedCapabilities = listOf(
            "Linear equations and inequalities with step explanations",
            "Quadratic factoring and quadratic formula solutions",
            "Polynomial expansion, simplification, and systems of equations"
        )
    ),
    GEOMETRY(
        storageKey = "geometry",
        displayName = "Geometry",
        symbolBadge = "△",
        shortDescription = "Triangles, circles, area & 3D volumes",
        plannedCapabilities = listOf(
            "Perimeter, area, surface area, and volume calculations",
            "Pythagorean theorem and right-triangle solvers",
            "Coordinate distance, midpoint, and slope formulas"
        )
    ),
    TRIGONOMETRY(
        storageKey = "trigonometry",
        displayName = "Trigonometry",
        symbolBadge = "θ",
        shortDescription = "Ratios, identities & unit-circle angles",
        plannedCapabilities = listOf(
            "Degree and radian conversions with exact values",
            "Sine, cosine, tangent evaluations and inverse functions",
            "Law of Sines and Law of Cosines step-by-step solutions"
        )
    ),
    FRACTIONS(
        storageKey = "fractions",
        displayName = "Fractions",
        symbolBadge = "¾",
        shortDescription = "Simplification, mixed numbers & ratios",
        plannedCapabilities = listOf(
            "Exact fraction addition, subtraction, multiplication, and division",
            "Lowest-term reduction with common denominator walkthroughs",
            "Mixed-number, improper fraction, and decimal conversions"
        )
    ),
    CALCULUS(
        storageKey = "calculus",
        displayName = "Calculus",
        symbolBadge = "∫",
        shortDescription = "Limits, derivatives & basic integrals",
        plannedCapabilities = listOf(
            "Symbolic differentiation using power, product, quotient, and chain rules",
            "Definite and indefinite polynomial integration",
            "Basic limit evaluation and critical point analysis"
        )
    ),
    STATISTICS(
        storageKey = "statistics",
        displayName = "Statistics",
        symbolBadge = "σ",
        shortDescription = "Mean, median, variance & standard deviation",
        plannedCapabilities = listOf(
            "Descriptive statistics: mean, median, mode, range, and quartiles",
            "Population and sample variance with standard deviation steps",
            "Z-score calculation and linear regression summaries"
        )
    ),
    PROBABILITY(
        storageKey = "probability",
        displayName = "Probability",
        symbolBadge = "P",
        shortDescription = "Combinatorics, permutations & odds",
        plannedCapabilities = listOf(
            "Factorials, permutations (nPr), and combinations (nCr)",
            "Independent, mutually exclusive, and conditional probability",
            "Expected value and basic binomial probability distributions"
        )
    );

    companion object {
        fun fromStorageKey(key: String?): MathCategory {
            if (key.isNullOrBlank()) return ARITHMETIC
            return entries.firstOrNull {
                it.storageKey.equals(key, ignoreCase = true) ||
                    it.name.equals(key, ignoreCase = true)
            } ?: ARITHMETIC
        }
    }
}
