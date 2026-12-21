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
        shortDescription = "Equations, systems, inequalities, logs & matrices",
        plannedCapabilities = listOf(
            "Linear & quadratic equations, 2-variable linear systems (substitution, elimination, matrix)",
            "Linear & compound inequalities with interval notation and number line",
            "Logarithms, exponential equations, exact matrices (up to 4×4), and AP/GP sequences & series"
        )
    ),
    GEOMETRY(
        storageKey = "geometry",
        displayName = "Geometry",
        symbolBadge = "△",
        shortDescription = "Angles, triangles, polygons, circles & coordinates",
        plannedCapabilities = listOf(
            "Angles & parallel lines, triangles (Pythagoras, Heron, Law of Cosines, similarity & congruence)",
            "Quadrilaterals, regular polygons, circles (arc, sector, chord, tangent)",
            "Coordinate geometry (distance, midpoint, slope, line equation, intersection) with interactive diagrams"
        )
    ),
    TRIGONOMETRY(
        storageKey = "trigonometry",
        displayName = "Trigonometry",
        symbolBadge = "θ",
        shortDescription = "Degrees/radians, ratios, identities & right triangles",
        plannedCapabilities = listOf(
            "Degree/radian conversions and exact unit-circle values for sin, cos, and tan",
            "Pythagorean trigonometric identity and basic trig equations on [0°, 360°)",
            "Right-triangle side and angle solvers with interactive diagrams"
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
        shortDescription = "Derivatives, integrals, limits & extrema",
        plannedCapabilities = listOf(
            "Symbolic differentiation (power, product, quotient, chain, trig, exp & log rules)",
            "Indefinite (+ C) and definite integration with independent derivative & Simpson checks",
            "Limits (direct substitution, 0/0 factoring, one-sided, trig & ±∞) plus tangent lines, critical points & rates of change"
        )
    ),
    STATISTICS(
        storageKey = "statistics",
        displayName = "Statistics",
        symbolBadge = "σ",
        shortDescription = "Mean, median, mode, range, variance & std dev",
        plannedCapabilities = listOf(
            "Exact rational mean, median, mode, and range with step-by-step sorting",
            "Population (n) and sample (n − 1) variance & standard deviation",
            "Full descriptive summary with independent zero-deviation verification"
        )
    ),
    PROBABILITY(
        storageKey = "probability",
        displayName = "Probability",
        symbolBadge = "P",
        shortDescription = "Probability, complements, independent events & nPr/nCr",
        plannedCapabilities = listOf(
            "Classical probability, complements (1 − P(A)), and independent events",
            "Exact factorials (n!), permutations nPr, and combinations nCr",
            "Exact rational/BigInteger computation verified by combinatorial identities"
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
