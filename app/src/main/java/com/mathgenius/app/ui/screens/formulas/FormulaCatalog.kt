package com.mathgenius.app.ui.screens.formulas

import androidx.compose.runtime.Immutable
import com.mathgenius.math.model.MathCategory

@Immutable
data class FormulaEntry(
    val id: String,
    val category: MathCategory,
    val title: String,
    val formula: String,
    val note: String,
    val sampleProblem: String
)

/**
 * Curated offline reference catalog backing [FormulaLibraryScreen] and
 * [com.mathgenius.app.ui.screens.category.CategoryOverviewScreen].
 *
 * Every entry's [FormulaEntry.sampleProblem] is verified to solve deterministically offline
 * inside `:math-core` across all 8 active mathematical categories.
 */
object FormulaCatalog {

    val entries: List<FormulaEntry> = listOf(
        // Geometry
        FormulaEntry("geo_comp", MathCategory.GEOMETRY, "Complementary Angles", "α + β = 90°", "Two acute angles forming a right angle.", "complementary angle 35"),
        FormulaEntry("geo_supp", MathCategory.GEOMETRY, "Supplementary Angles", "α + β = 180°", "Two angles along a straight line.", "supplementary angle 115"),
        FormulaEntry("geo_par", MathCategory.GEOMETRY, "Parallel Lines & Transversal", "Co-interior: α + β = 180°", "Corresponding & alternate angles are equal.", "parallel co-interior 65"),
        FormulaEntry("geo_pyth", MathCategory.GEOMETRY, "Pythagorean Theorem", "a² + b² = c²", "Relates legs a, b and hypotenuse c of a right triangle.", "pythagoras a=3, b=4"),
        FormulaEntry("geo_heron", MathCategory.GEOMETRY, "Heron's Triangle Area", "A = √(s(s − a)(s − b)(s − c))", "Exact area from 3 side lengths where s = (a+b+c)/2.", "heron a=3, b=4, c=5"),
        FormulaEntry("geo_sas", MathCategory.GEOMETRY, "Law of Cosines (SAS)", "c² = a² + b² − 2ab·cos(C)", "Finds third side given two sides and included angle.", "triangle a=5, b=7, angle=60"),
        FormulaEntry("geo_poly", MathCategory.GEOMETRY, "Polygon Interior Angle Sum", "S = (n − 2) × 180°", "Regular polygon interior angle = S / n.", "polygon n=6"),
        FormulaEntry("geo_trap", MathCategory.GEOMETRY, "Trapezium Area", "A = ½(a + b)h", "Average of parallel bases multiplied by height.", "trapezium a=6, b=10, h=4"),
        FormulaEntry("geo_circle", MathCategory.GEOMETRY, "Circle Area & Circumference", "A = πr²,  C = 2πr", "Exact multiples of π plus decimal approximations.", "circle r=7"),
        FormulaEntry("geo_sector", MathCategory.GEOMETRY, "Arc Length & Sector Area", "L = (θ/360)2πr,  A = (θ/360)πr²", "Requires central angle 0° < θ ≤ 360°.", "sector r=6, angle=60"),
        FormulaEntry("geo_tangent", MathCategory.GEOMETRY, "External Tangent Length", "t = √(D² − r²)", "Tangent meets circle radius at 90°.", "tangent r=5, d=13"),
        FormulaEntry("geo_dist", MathCategory.GEOMETRY, "Coordinate Distance Formula", "d = √((x₂ − x₁)² + (y₂ − y₁)²)", "Plots points and Δx/Δy legs on coordinate grid.", "distance (1, 2) to (4, 6)"),
        FormulaEntry("geo_line", MathCategory.GEOMETRY, "Line Equation & Intersection", "y = mx + b,  m = (y₂−y₁)/(x₂−x₁)", "Exact rational slope, intercept, and intersection.", "intersection y = 2x + 1; y = -x + 7"),

        // Trigonometry
        FormulaEntry("trig_deg_rad", MathCategory.TRIGONOMETRY, "Degrees to Radians", "rad = deg × (π / 180)", "Exact rational multiple of π.", "180° to rad"),
        FormulaEntry("trig_std", MathCategory.TRIGONOMETRY, "Unit-Circle Standard Values", "sin(30°) = 1/2,  cos(45°) = √2/2", "Always specify °/deg or rad/π to avoid ambiguity.", "sin(30°)"),
        FormulaEntry("trig_pyth_id", MathCategory.TRIGONOMETRY, "Pythagorean Trig Identity", "sin²(θ) + cos²(θ) = 1", "Derives cos(θ) and tan(θ) with quadrant sign.", "trig identity sin=3/5, quadrant=1"),
        FormulaEntry("trig_eq", MathCategory.TRIGONOMETRY, "Basic Trig Equation on [0°, 360°)", "sin(x) = k  (|k| ≤ 1)", "Returns all exact/approximate roots in [0°, 360°).", "sin(x) = 1/2"),
        FormulaEntry("trig_right", MathCategory.TRIGONOMETRY, "Right-Triangle SOH-CAH-TOA", "sin = opp/hyp, cos = adj/hyp, tan = opp/adj", "Solves sides & angles with interactive diagram.", "right_trig angle=30°, hypotenuse=10"),

        // Algebra (Core + Systems + Inequalities + Logs + Matrices + Sequences)
        FormulaEntry("alg_quad", MathCategory.ALGEBRA, "Quadratic Formula", "x = (−b ± √(b² − 4ac)) / 2a", "Supports real, repeated, irrational, and complex roots.", "x^2 - 5x + 6 = 0"),
        FormulaEntry("alg_sys", MathCategory.ALGEBRA, "2-Variable Linear System", "a₁x + b₁y = c₁;  a₂x + b₂y = c₂", "Supports elimination, substitution, or matrix method.", "2x + y = 7; x - y = 2"),
        FormulaEntry("alg_ineq", MathCategory.ALGEBRA, "Linear & Compound Inequalities", "c < 0 flips < to >", "Outputs interval notation and interactive number line.", "-3x + 5 <= 14"),
        FormulaEntry("alg_comp_ineq", MathCategory.ALGEBRA, "Compound Inequality", "a ≤ mx + b < c", "Isolates x across all three bounds simultaneously.", "-3 <= 2x + 1 < 9"),
        FormulaEntry("alg_log", MathCategory.ALGEBRA, "Logarithm & Change of Base", "log_b(x) = ln(x) / ln(b)", "Exact rational powers or approximate with domain x > 0.", "log_2(8)"),
        FormulaEntry("alg_exp_eq", MathCategory.ALGEBRA, "Exponential Equation", "b^(ax + c) = k  (k > 0)", "Matches base or applies natural logarithms.", "2^x = 8"),
        FormulaEntry("alg_mat_det", MathCategory.ALGEBRA, "Matrix Determinant & 2×2 Inverse", "det([[a,b],[c,d]]) = ad − bc", "Exact rational arithmetic up to 4×4; rejects det = 0.", "inv([[4, 7], [2, 6]])"),
        FormulaEntry("alg_ap", MathCategory.ALGEBRA, "Arithmetic Sequence & Series", "a_n = a₁ + (n−1)d,  S_n = (n/2)(a₁+a_n)", "Exact rational nth term and finite series sum.", "ap_sum(3, 4, 10)"),
        FormulaEntry("alg_gp", MathCategory.ALGEBRA, "Geometric Sequence & Series", "a_n = a₁·r^(n−1),  S_n = a₁(1−r^n)/(1−r)", "Exact nth term and finite sum for r = 1 or r ≠ 1.", "gp_sum(2, 3, 5)"),

        // Statistics
        FormulaEntry("stat_mean", MathCategory.STATISTICS, "Arithmetic Mean & Median", "μ = (∑x) / n", "Exact rational mean verified by ∑(x − μ) = 0.", "mean(2, 4, 6, 8, 10)"),
        FormulaEntry("stat_var", MathCategory.STATISTICS, "Population vs Sample Variance", "σ² = ∑(x−μ)²/n,  s² = ∑(x−x̄)²/(n−1)", "Use variance(...) for population, sample_variance(...) for sample.", "sample_variance(4, 8, 6, 5, 3)"),
        FormulaEntry("stat_sd", MathCategory.STATISTICS, "Standard Deviation", "σ = √(σ²),  s = √(s²)", "Simplified exact radical + decimal approximation.", "stddev(2, 4, 4, 4, 5, 5, 7, 9)"),

        // Probability
        FormulaEntry("prob_basic", MathCategory.PROBABILITY, "Classical & Complement Probability", "P(E) = fav / total,  P(E') = 1 − P(E)", "Exact reduced fraction, decimal, and percentage.", "prob(3, 12)"),
        FormulaEntry("prob_indep", MathCategory.PROBABILITY, "Independent Events", "P(A ∩ B) = P(A) × P(B)", "Also computes union P(A ∪ B).", "independent(1/2, 1/3)"),
        FormulaEntry("prob_comb", MathCategory.PROBABILITY, "Permutations & Combinations", "P(n,r) = n!/(n−r)!,  C(n,r) = P(n,r)/r!", "Exact arbitrary-precision BigInteger computation.", "nCr(10, 3)"),

        // Calculus (Phase 7 Offline Pure-Kotlin Engine)
        FormulaEntry("calc_power_diff", MathCategory.CALCULUS, "Power Rule (Differentiation)", "d/dx(x^n) = n·x^(n−1)", "Applies to integer & rational powers, constants, and sums.", "d/dx(5x^2 + 3x - 7)"),
        FormulaEntry("calc_prod_diff", MathCategory.CALCULUS, "Product Rule", "d/dx(u·v) = u'·v + u·v'", "Differentiates products of polynomial, trig, log, and exp terms.", "d/dx(x*sin(x))"),
        FormulaEntry("calc_quot_diff", MathCategory.CALCULUS, "Quotient Rule", "d/dx(u/v) = (u'v − uv') / v²", "Differentiates rational and quotient expressions.", "d/dx((x^2 + 1)/(x - 1))"),
        FormulaEntry("calc_chain_diff", MathCategory.CALCULUS, "Chain Rule & Transcendentals", "d/dx(f(g(x))) = f'(g(x))·g'(x)", "Supports sin, cos, tan, e^u, a^u, ln(u), log(u), √u.", "d/dx(sin(3x^2))"),
        FormulaEntry("calc_indef_int", MathCategory.CALCULUS, "Indefinite Power & Sum Integral", "∫ x^n dx = x^(n+1)/(n+1) + C  (n ≠ −1)", "Always adds + C and verifies by differentiating back.", "integrate(3x^2 + 2x)"),
        FormulaEntry("calc_trig_exp_int", MathCategory.CALCULUS, "Trig, Log & Exponential Integrals", "∫ cos(x) dx = sin(x) + C,  ∫ (1/x) dx = ln|x| + C", "Supports sin/cos/sec²/csc²(ax+b), e^(ax+b), 1/(ax+b).", "integrate(cos(x))"),
        FormulaEntry("calc_def_int", MathCategory.CALCULUS, "Definite Integral (FTC)", "∫[a, b] f(x) dx = F(b) − F(a)", "Verified by antiderivative check + Simpson quadrature.", "integrate(2x, 0, 3)"),
        FormulaEntry("calc_limit_factor", MathCategory.CALCULUS, "Indeterminate 0/0 Limit", "Factor and cancel common (x − a)", "Handles 0/0 rational limits, one-sided limits, trig limits & ±∞.", "limit((x^2 - 1)/(x - 1), x -> 1)"),
        FormulaEntry("calc_limit_trig", MathCategory.CALCULUS, "Fundamental Trig Limit", "lim_{x→0} sin(kx)/(mx) = k/m", "Also supports tan(kx)/x, (1−cos(kx))/x², (e^x−1)/x.", "limit(sin(3x)/(2x), x -> 0)"),
        FormulaEntry("calc_tangent", MathCategory.CALCULUS, "Tangent Line Equation", "y − f(x₀) = f'(x₀)(x − x₀)", "Computes exact point of tangency, slope, and y = mx + b.", "tangent_line(x^2 + 2x, 3)"),
        FormulaEntry("calc_extrema", MathCategory.CALCULUS, "Critical Points & Local Extrema", "f'(c) = 0;  f''(c) > 0 Min, f''(c) < 0 Max", "Finds critical points, extrema & increasing/decreasing intervals (deg ≤ 3).", "extrema(x^3 - 3x^2 - 9x + 5)"),
        FormulaEntry("calc_rate", MathCategory.CALCULUS, "Rate of Change", "Instantaneous: f'(x₀) | Avg: (f(b)−f(a))/(b−a)", "Supports both rate_of_change(f, x₀) and avg_rate_of_change(f, a, b).", "avg_rate_of_change(x^2, 1, 4)"),

        // Arithmetic & Fractions
        FormulaEntry("arith_pct", MathCategory.ARITHMETIC, "Percentage Increase / Decrease", "New = V × (1 ± p/100)", "Exact decimal/fraction percentage engine.", "15% increase of 200"),
        FormulaEntry("frac_ops", MathCategory.FRACTIONS, "Exact Fraction Operations", "a/b + c/d = (ad + bc) / bd", "Zero floating-point drift using exact GCD reduction.", "1/2 + 1/3")
    )

    fun forCategory(category: MathCategory): List<FormulaEntry> =
        entries.filter { it.category == category }
}
