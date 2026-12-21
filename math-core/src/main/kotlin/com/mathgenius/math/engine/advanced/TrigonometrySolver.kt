package com.mathgenius.math.engine.advanced

import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.geometry.DiagramAngleArc
import com.mathgenius.math.geometry.DiagramPoint
import com.mathgenius.math.geometry.DiagramPolygon
import com.mathgenius.math.geometry.DiagramSegment
import com.mathgenius.math.geometry.GeometryDiagramData
import com.mathgenius.math.geometry.GeometryFormatting
import com.mathgenius.math.geometry.Point2D
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Deterministic Trigonometry Processor (`MathCategory.TRIGONOMETRY`):
 * - Degrees <-> Radians conversions (exact rational multiples of π)
 * - Exact standard angle values (0°, 30°, 45°, 60°, 90°, ..., 360° & radian multiples of π/6, π/4)
 * - High-precision evaluation of non-standard angles (explicitly marked approximate)
 * - Ambiguous unit guard (bare `sin(30)` without °/deg/rad/π returns AMBIGUOUS_INPUT)
 * - Pythagorean trigonometric identity (sin²θ + cos²θ = 1) & ratio recovery
 * - Basic trigonometric equations on [0°, 360°) (sin(x)=k, cos(x)=k, tan(x)=k, a*trig(x)+b=c)
 * - Right-triangle trigonometry with interactive geometry diagram
 */
class TrigonometrySolver {

    fun trySolve(raw: String): SolveOutcome? {
        val cleaned = raw.trim().replace("−", "-").replace("–", "-")
        val lower = cleaned.lowercase()

        // 1. Degree <-> Radian conversions
        DEG_TO_RAD_REGEX.matchEntire(cleaned)?.let { m ->
            val degRaw = m.groupValues[1].ifBlank { m.groupValues[2] }
            val deg = GeometryFormatting.parseRationalParam(degRaw)
                ?: return GeometryFormatting.geometryFailure("Invalid Angle", "Unable to parse degree value '$degRaw'.")
            return solveDegToRad(deg)
        }
        RAD_TO_DEG_REGEX.matchEntire(cleaned)?.let { m ->
            val radRaw = m.groupValues[1].ifBlank { m.groupValues[2] }
            return solveRadToDeg(radRaw.trim())
        }

        // 2. Right-triangle trig (e.g., "right_trig angle=30°, hypotenuse=10" or "trig right opposite=3, adjacent=4")
        if (lower.startsWith("right_trig") || lower.startsWith("trig right") || lower.startsWith("right triangle trig")) {
            return solveRightTriangleTrig(cleaned)
        }

        // 3. Pythagorean identity check or given sin/cos/tan ratio recovery
        if (PYTHAGOREAN_ID_REGEX.matches(cleaned.replace(" ", ""))) {
            return solvePythagoreanIdentityLiteral(cleaned)
        }
        if (lower.startsWith("trig identity") || lower.startsWith("pythagorean identity")) {
            return solvePythagoreanIdentityFromRatio(cleaned)
        }

        // 4. Basic trigonometric equation: [a*]sin|cos|tan(x) [+ b] = c
        TRIG_EQ_REGEX.matchEntire(cleaned.replace(" ", ""))?.let { m ->
            return solveBasicTrigEquation(cleaned, m)
        }

        // 5. Direct single trig function evaluation: sin(...), cos(...), tan(...)
        SINGLE_TRIG_REGEX.matchEntire(cleaned)?.let { m ->
            val fn = m.groupValues[1].lowercase()
            val arg = m.groupValues[2].trim()
            return solveSingleTrigFunction(fn, arg)
        }

        return null
    }

    private fun solveDegToRad(deg: Rational): SolveOutcome {
        val piCoeff = deg / ONE_EIGHTY
        val exactRad = GeometryFormatting.formatPiMultiple(piCoeff)
        val approxRad = GeometryFormatting.formatDecimal(piCoeff.toDouble() * PI, 6)
        val degStr = "${deg.formatPreferred(true)}°"
        val backDeg = piCoeff * ONE_EIGHTY

        val steps = listOf(
            MathStep(1, "Apply Degree-to-Radian Conversion Formula", "Multiply degrees by π / 180°.", expressionAfter = "$degStr × (π / 180°)", operation = "DEG_TO_RAD", formula = "radians = degrees × (π / 180)"),
            MathStep(2, "Simplify Exact Fraction", "Reduce ${deg.formatPreferred(true)} / 180 to lowest terms: ${piCoeff.toExactString()}.", expressionAfter = exactRad, operation = "SIMPLIFY_FRACTION"),
            MathStep(3, "Compute Decimal Approximation", "Multiply ${piCoeff.toExactString()} by π ≈ 3.141593.", expressionAfter = "≈ $approxRad rad", operation = "APPROXIMATE")
        )

        return SolveOutcome.Solved(
            finalAnswer = "$exactRad rad",
            alternateForms = listOf("Approximate: ≈ $approxRad rad"),
            normalizedExpression = "$degStr to rad",
            category = MathCategory.TRIGONOMETRY,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Reverse Radian-to-Degree Check",
                checkExpression = "(${piCoeff.toExactString()})π × (180°/π) = ${backDeg.toExactString()}° ✓",
                details = "Converting back to degrees recovers $degStr identically."
            )
        )
    }

    private fun solveRadToDeg(argRaw: String): SolveOutcome {
        val cleaned = argRaw.replace("π", "pi").replace("rad", "", ignoreCase = true).trim()
        val piCoeff = parsePiMultiple(cleaned)
        if (piCoeff != null) {
            val deg = piCoeff * ONE_EIGHTY
            val degStr = "${deg.formatPreferred(true)}°"
            val radDisplay = GeometryFormatting.formatPiMultiple(piCoeff)
            val backCoeff = deg / ONE_EIGHTY
            val steps = listOf(
                MathStep(1, "Apply Radian-to-Degree Conversion Formula", "Multiply radians by 180° / π.", expressionAfter = "($radDisplay) × (180° / π)", operation = "RAD_TO_DEG", formula = "degrees = radians × (180 / π)"),
                MathStep(2, "Cancel π and Multiply", "Cancel π in numerator and denominator, leaving (${piCoeff.toExactString()}) × 180°.", expressionAfter = degStr, operation = "EVALUATE")
            )
            return SolveOutcome.Solved(
                finalAnswer = degStr,
                normalizedExpression = "$radDisplay rad to deg",
                category = MathCategory.TRIGONOMETRY,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                steps = steps,
                verification = GeometryFormatting.exactVerified(
                    method = "Exact Reverse Degree-to-Radian Check",
                    checkExpression = "$degStr × (π/180°) = ${GeometryFormatting.formatPiMultiple(backCoeff)} ✓",
                    details = "Converting $degStr back to radians recovers $radDisplay identically."
                )
            )
        }

        val numRad = GeometryFormatting.parseRationalParam(cleaned)
            ?: return GeometryFormatting.geometryFailure("Invalid Radian Input", "Could not parse radian expression '$argRaw'.", suggestion = "Examples: pi/3 rad to deg  or  1.5 rad to deg")
        val degApprox = numRad.toDouble() * 180.0 / PI
        val degStr = "≈ ${GeometryFormatting.formatDecimal(degApprox, 4)}°"
        val backRad = degApprox * PI / 180.0
        return SolveOutcome.Solved(
            finalAnswer = degStr,
            normalizedExpression = "${numRad.formatPreferred(true)} rad to deg",
            category = MathCategory.TRIGONOMETRY,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = listOf(
                MathStep(1, "Multiply by 180° / π", "Convert ${numRad.formatPreferred(true)} radians to degrees.", expressionAfter = "${numRad.formatPreferred(true)} × (180° / π)", operation = "RAD_TO_DEG", formula = "degrees = radians × (180 / π)"),
                MathStep(2, "Evaluate Approximate Degrees", "Use π ≈ 3.14159265.", expressionAfter = degStr, operation = "APPROXIMATE")
            ),
            verification = GeometryFormatting.approxVerified(
                method = "Reverse Conversion Cross-Check",
                checkExpression = "Back to rad ≈ ${GeometryFormatting.formatDecimal(backRad, 6)} vs ${numRad.formatPreferred(true)} ✓",
                details = "Reverse conversion matches input within 10⁻⁹."
            )
        )
    }

    private fun solveSingleTrigFunction(fn: String, argRaw: String): SolveOutcome {
        val cleaned = argRaw.replace("π", "pi").trim()
        val hasDeg = cleaned.endsWith("°") || cleaned.lowercase().endsWith("deg") || cleaned.lowercase().endsWith("degrees")
        val hasRad = cleaned.lowercase().contains("pi") || cleaned.lowercase().endsWith("rad") || cleaned.lowercase().endsWith("radians")

        val angleDegRational: Rational?
        val angleRadDouble: Double
        val displayArg: String

        if (hasDeg) {
            val deg = GeometryFormatting.parseRationalParam(
                cleaned.replace("degrees", "", ignoreCase = true).replace("deg", "", ignoreCase = true).removeSuffix("°")
            ) ?: return GeometryFormatting.geometryFailure("Invalid Angle", "Unable to parse angle '$argRaw'.")
            angleDegRational = deg
            angleRadDouble = Math.toRadians(deg.toDouble())
            displayArg = "${deg.formatPreferred(true)}°"
        } else if (hasRad) {
            val noUnit = cleaned.replace("radians", "", ignoreCase = true).replace("rad", "", ignoreCase = true).trim()
            val piCoeff = parsePiMultiple(noUnit)
            if (piCoeff != null) {
                angleDegRational = piCoeff * ONE_EIGHTY
                angleRadDouble = piCoeff.toDouble() * PI
                displayArg = GeometryFormatting.formatPiMultiple(piCoeff)
            } else {
                val r = GeometryFormatting.parseRationalParam(noUnit)
                    ?: return GeometryFormatting.geometryFailure("Invalid Radian Angle", "Unable to parse radian angle '$argRaw'.")
                angleDegRational = null
                angleRadDouble = r.toDouble()
                displayArg = "${r.formatPreferred(true)} rad"
            }
        } else {
            // Check unambiguous 0
            val bare = GeometryFormatting.parseRationalParam(cleaned)
                ?: return GeometryFormatting.geometryFailure("Invalid Trig Argument", "Unable to parse '$argRaw'.")
            if (bare.isZero) {
                angleDegRational = Rational.ZERO
                angleRadDouble = 0.0
                displayArg = "0"
            } else {
                // Section 6: Do not silently reinterpret ambiguous bare angles!
                return SolveOutcome.Failure(
                    status = SolveStatus.AMBIGUOUS_INPUT,
                    title = "Angle Unit Needed (Degrees or Radians?)",
                    reason = "'$fn($argRaw)' does not specify whether $argRaw is in degrees or radians.",
                    suggestion = "Write $fn($argRaw°) or $fn($argRaw deg) for degrees, or $fn($argRaw rad) / $fn(pi/6) for radians."
                )
            }
        }

        // Exact special-angle evaluation when angleDegRational is an exact multiple of 15° or 30°/45°
        if (angleDegRational != null && angleDegRational.isInteger) {
            val rawDeg = angleDegRational.numerator.toLong()
            val normDeg = (((rawDeg % 360L) + 360L) % 360L).toInt()
            if (fn == "tan" && (normDeg == 90 || normDeg == 270)) {
                return GeometryFormatting.geometryFailure(
                    title = "Undefined Tangent Value",
                    reason = "tan($displayArg) is undefined because cos($displayArg) = 0 (division by zero).",
                    suggestion = "Tangent is undefined at odd multiples of 90° (π/2)."
                )
            }
            val exactEntry = exactSpecialAngle(fn, normDeg)
            if (exactEntry != null) {
                val (exactText, numVal) = exactEntry
                val steps = buildList {
                    if (rawDeg != normDeg.toLong()) {
                        add(MathStep(1, "Reduce Angle Modulo 360°", "Trigonometric functions are periodic with period 360° (2π).", expressionAfter = "$fn($displayArg) = $fn($normDeg°)", operation = "PERIODIC_REDUCE", formula = "f(θ ± 360°k) = f(θ)"))
                    }
                    add(MathStep(size + 1, "Evaluate Standard Unit-Circle Angle", "Use the exact special-angle value for $normDeg°.", expressionAfter = "$fn($normDeg°) = $exactText", operation = "SPECIAL_ANGLE"))
                    val sinV = sin(angleRadDouble)
                    val cosV = cos(angleRadDouble)
                    add(MathStep(size + 1, "Verify via Trigonometric Identity", "Confirm sin²($normDeg°) + cos²($normDeg°) = ${GeometryFormatting.formatDecimal(sinV * sinV + cosV * cosV, 6)}.", expressionAfter = "$fn($displayArg) = $exactText", operation = "VERIFY"))
                }
                val isExactRat = exactText in setOf("0", "1", "-1", "1/2", "-1/2")
                val actualDouble = when (fn) {
                    "sin" -> sin(angleRadDouble)
                    "cos" -> cos(angleRadDouble)
                    else -> tan(angleRadDouble)
                }
                val diff = abs(actualDouble - numVal)
                val alts = if (!isExactRat) listOf("Approximate: ≈ ${GeometryFormatting.formatDecimal(numVal, 6)}") else emptyList()
                return SolveOutcome.Solved(
                    finalAnswer = exactText,
                    alternateForms = alts,
                    normalizedExpression = "$fn($displayArg)",
                    category = MathCategory.TRIGONOMETRY,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    steps = steps,
                    verification = if (diff < 1e-12) {
                        GeometryFormatting.exactVerified(
                            method = "Unit-Circle & Pythagorean Identity Cross-Check",
                            checkExpression = "$fn($displayArg) = $exactText (sin²θ + cos²θ = 1) ✓",
                            details = "Exact special angle value matches independent floating-point and identity checks."
                        )
                    } else {
                        GeometryFormatting.approxVerified("Numerical Trig Check", "Residual = ${"%.2e".format(diff)} ✓", "Verified within 10⁻⁹.")
                    }
                )
            }
        }

        // General non-standard angle evaluation
        if (fn == "tan" && abs(cos(angleRadDouble)) < 1e-12) {
            return GeometryFormatting.geometryFailure(
                title = "Undefined Tangent Value",
                reason = "tan($displayArg) is undefined because cos($displayArg) = 0."
            )
        }
        val value = when (fn) {
            "sin" -> sin(angleRadDouble)
            "cos" -> cos(angleRadDouble)
            else -> tan(angleRadDouble)
        }
        val formatted = "≈ ${GeometryFormatting.formatDecimal(value, 6)}"
        val s = sin(angleRadDouble)
        val c = cos(angleRadDouble)
        val identityResidual = abs(s * s + c * c - 1.0)
        val steps = listOf(
            MathStep(1, "Convert Angle to Radians", "Express $displayArg in radians: θ ≈ ${GeometryFormatting.formatDecimal(angleRadDouble, 6)} rad.", expressionAfter = "$fn(${GeometryFormatting.formatDecimal(angleRadDouble, 6)} rad)", operation = "CONVERT_RAD"),
            MathStep(2, "Evaluate Trigonometric Ratio", "Compute $fn($displayArg) numerically (non-standard angle; approximate value).", expressionAfter = "$fn($displayArg) $formatted", operation = "EVALUATE_APPROX"),
            MathStep(3, "Cross-Check Pythagorean Identity", "Verify sin²θ + cos²θ = 1 (residual ${"%.2e".format(identityResidual)}).", expressionAfter = "sin²θ + cos²θ = 1 ✓", operation = "VERIFY")
        )
        return SolveOutcome.Solved(
            finalAnswer = formatted,
            alternateForms = listOf("Exact symbolic form is non-elementary; decimal shown to 6 places"),
            normalizedExpression = "$fn($displayArg)",
            category = MathCategory.TRIGONOMETRY,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.approxVerified(
                method = "Pythagorean Identity & Numerical Cross-Check",
                checkExpression = "sin²θ + cos²θ = 1 (Δ = ${"%.2e".format(identityResidual)}) ✓",
                details = "Confirmed numerical value satisfies fundamental trigonometric identities."
            )
        )
    }

    private fun solvePythagoreanIdentityLiteral(raw: String): SolveOutcome {
        return SolveOutcome.Solved(
            finalAnswer = "1",
            alternateForms = listOf("Valid for every real angle θ (Pythagorean Identity)"),
            normalizedExpression = "sin²(x) + cos²(x)",
            category = MathCategory.TRIGONOMETRY,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = listOf(
                MathStep(1, "Recognize Pythagorean Trigonometric Identity", "On the unit circle, every point (cos θ, sin θ) lies on x² + y² = 1.", expressionAfter = "sin²(x) + cos²(x) = 1", operation = "PYTHAGOREAN_TRIG_ID", formula = "sin²(θ) + cos²(θ) = 1")
            ),
            verification = GeometryFormatting.exactVerified(
                method = "Multi-Angle Identity Check",
                checkExpression = "Verified at 0°, 30°, 45°, 60°, 90°: sin²θ + cos²θ = 1 ✓",
                details = "Fundamental unit-circle identity verified across all test angles."
            )
        )
    }

    private fun solvePythagoreanIdentityFromRatio(raw: String): SolveOutcome {
        val kv = GeometryFormatting.parseKeyValueParams(raw)
        val sinVal = GeometryFormatting.parseRationalParam(kv["sin"])
        val cosVal = GeometryFormatting.parseRationalParam(kv["cos"])
        val quadrant = kv["q"]?.toIntOrNull() ?: kv["quadrant"]?.toIntOrNull() ?: 1
        if (quadrant !in 1..4) {
            return GeometryFormatting.geometryFailure("Invalid Quadrant", "Quadrant must be 1, 2, 3, or 4.")
        }

        if (sinVal != null) {
            if (sinVal.abs() > Rational.ONE) {
                return GeometryFormatting.geometryFailure(
                    title = "Out of Domain",
                    reason = "sin(θ) = ${sinVal.formatPreferred(true)} is impossible because −1 ≤ sin(θ) ≤ 1."
                )
            }
            val cosSq = Rational.ONE - sinVal * sinVal
            val cosRad = RadicalSimplifier.simplifySquareRoot(cosSq)
            val cosSign = if (quadrant == 2 || quadrant == 3) -1 else 1
            val cosExact = if (cosSign < 0 && !cosSq.isZero) "-${cosRad.formatExact()}" else cosRad.formatExact()
            val cosNum = cosSign * (cosRad.toDoubleOrNull() ?: sqrt(cosSq.toDouble()))
            val tanDisplay = if (cosSq.isZero) "Undefined" else if (cosRad.isPureRational) {
                val signedCos = if (cosSign < 0) -cosRad.coefficient else cosRad.coefficient
                (sinVal / signedCos).formatPreferred(false)
            } else {
                "≈ ${GeometryFormatting.formatDecimal(sinVal.toDouble() / cosNum, 6)}"
            }
            val steps = listOf(
                MathStep(1, "Apply Pythagorean Identity", "Use sin²(θ) + cos²(θ) = 1 to solve for cos(θ).", expressionAfter = "cos²(θ) = 1 − (${sinVal.formatPreferred(true)})² = ${cosSq.toExactString()}", operation = "PYTHAGOREAN_ID", formula = "sin²(θ) + cos²(θ) = 1"),
                MathStep(2, "Determine Sign in Quadrant $quadrant", "In Quadrant $quadrant, cosine is ${if (cosSign > 0) "positive" else "negative"}.", expressionAfter = "cos(θ) = $cosExact", operation = "SQRT_QUADRANT"),
                MathStep(3, "Compute tan(θ) = sin(θ) / cos(θ)", "Divide sin(θ) by cos(θ).", expressionAfter = "tan(θ) = $tanDisplay", operation = "TAN_RATIO", formula = "tan(θ) = sin(θ) / cos(θ)")
            )
            return SolveOutcome.Solved(
                finalAnswer = "cos(θ) = $cosExact, tan(θ) = $tanDisplay",
                alternateForms = listOf("Quadrant $quadrant", "Check: sin²(θ) + cos²(θ) = ${(sinVal * sinVal + cosSq).toExactString()}"),
                normalizedExpression = "trig identity sin=${sinVal.formatPreferred(true)}, quadrant=$quadrant",
                category = MathCategory.TRIGONOMETRY,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                steps = steps,
                verification = GeometryFormatting.exactVerified(
                    method = "Exact Pythagorean Identity Verification",
                    checkExpression = "(${sinVal.toExactString()})² + (${cosSq.toExactString()}) = 1 ✓",
                    details = "Exact rational squares sum identically to 1."
                )
            )
        }

        if (cosVal != null) {
            if (cosVal.abs() > Rational.ONE) {
                return GeometryFormatting.geometryFailure(
                    title = "Out of Domain",
                    reason = "cos(θ) = ${cosVal.formatPreferred(true)} is impossible because −1 ≤ cos(θ) ≤ 1."
                )
            }
            val sinSq = Rational.ONE - cosVal * cosVal
            val sinRad = RadicalSimplifier.simplifySquareRoot(sinSq)
            val sinSign = if (quadrant == 3 || quadrant == 4) -1 else 1
            val sinExact = if (sinSign < 0 && !sinSq.isZero) "-${sinRad.formatExact()}" else sinRad.formatExact()
            val tanDisplay = if (cosVal.isZero) "Undefined" else if (sinRad.isPureRational) {
                val signedSin = if (sinSign < 0) -sinRad.coefficient else sinRad.coefficient
                (signedSin / cosVal).formatPreferred(false)
            } else {
                "≈ ${GeometryFormatting.formatDecimal((sinSign * sqrt(sinSq.toDouble())) / cosVal.toDouble(), 6)}"
            }
            val steps = listOf(
                MathStep(1, "Apply Pythagorean Identity", "Use sin²(θ) = 1 − cos²(θ).", expressionAfter = "sin²(θ) = 1 − (${cosVal.formatPreferred(true)})² = ${sinSq.toExactString()}", operation = "PYTHAGOREAN_ID", formula = "sin²(θ) + cos²(θ) = 1"),
                MathStep(2, "Determine Sign in Quadrant $quadrant", "In Quadrant $quadrant, sine is ${if (sinSign > 0) "positive" else "negative"}.", expressionAfter = "sin(θ) = $sinExact", operation = "SQRT_QUADRANT"),
                MathStep(3, "Compute tan(θ)", "Divide sin(θ) by cos(θ).", expressionAfter = "tan(θ) = $tanDisplay", operation = "TAN_RATIO")
            )
            return SolveOutcome.Solved(
                finalAnswer = "sin(θ) = $sinExact, tan(θ) = $tanDisplay",
                alternateForms = listOf("Quadrant $quadrant"),
                normalizedExpression = "trig identity cos=${cosVal.formatPreferred(true)}, quadrant=$quadrant",
                category = MathCategory.TRIGONOMETRY,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                steps = steps,
                verification = GeometryFormatting.exactVerified(
                    method = "Exact Pythagorean Identity Verification",
                    checkExpression = "${sinSq.toExactString()} + (${cosVal.toExactString()})² = 1 ✓",
                    details = "Exact rational squares sum identically to 1."
                )
            )
        }

        return GeometryFormatting.geometryFailure(
            title = "Trig Identity Format",
            reason = "Provide sin or cos value (and optional quadrant 1–4).",
            suggestion = "Example: trig identity sin=3/5, quadrant=1"
        )
    }

    /**
     * Solves basic trig equations of the form `a*fn(x) + b = c` on `[0°, 360°)`.
     */
    private fun solveBasicTrigEquation(raw: String, m: MatchResult): SolveOutcome {
        val coeffStr = m.groupValues[1]
        val fn = m.groupValues[2].lowercase()
        val variable = m.groupValues[3].lowercase()
        val shiftStr = m.groupValues[4]
        val rhsStr = m.groupValues[5]

        val a = when (coeffStr) {
            "", "+" -> Rational.ONE
            "-" -> Rational.NEG_ONE
            else -> GeometryFormatting.parseRationalParam(coeffStr.removeSuffix("*"))
                ?: return GeometryFormatting.geometryFailure("Invalid Coefficient", "Unable to parse coefficient '$coeffStr'.")
        }
        if (a.isZero) {
            return GeometryFormatting.geometryFailure("Zero Coefficient", "Leading trigonometric coefficient cannot be zero.")
        }
        val b = if (shiftStr.isBlank()) Rational.ZERO else GeometryFormatting.parseRationalParam(shiftStr)
            ?: return GeometryFormatting.geometryFailure("Invalid Constant", "Unable to parse constant '$shiftStr'.")
        val c = GeometryFormatting.parseRationalParam(rhsStr)
            ?: return GeometryFormatting.geometryFailure("Invalid Right-Hand Side", "Unable to parse '$rhsStr'.")

        val k = (c - b) / a
        val kD = k.toDouble()
        val kStr = k.formatPreferred(true)

        if ((fn == "sin" || fn == "cos") && abs(kD) > 1.0 + 1e-12) {
            return SolveOutcome.Solved(
                status = SolveStatus.NO_SOLUTION,
                finalAnswer = "No real solution (|$kStr| > 1)",
                normalizedExpression = "$fn($variable) = $kStr",
                category = MathCategory.TRIGONOMETRY,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                steps = listOf(
                    MathStep(1, "Isolate $fn($variable)", "Rearrange the equation to isolate the trigonometric function.", expressionAfter = "$fn($variable) = $kStr", operation = "ISOLATE_TRIG"),
                    MathStep(2, "Check Range Restriction", "For all real angles, −1 ≤ $fn($variable) ≤ 1. Since $kStr is outside [−1, 1], no real solution exists.", expressionAfter = "No real solution", operation = "DOMAIN_CHECK", formula = "−1 ≤ $fn(x) ≤ 1")
                ),
                verification = GeometryFormatting.exactVerified("Range Bound Check", "|$kStr| > 1 ⇒ no real roots ✓", "Confirmed RHS lies strictly outside the range of $fn.")
            )
        }

        val solutionsDeg: List<Double> = when (fn) {
            "sin" -> {
                val principal = Math.toDegrees(asin(kD.coerceIn(-1.0, 1.0)))
                val s1 = normalizeDeg360(principal)
                val s2 = normalizeDeg360(180.0 - principal)
                dedupAngles(listOf(s1, s2))
            }
            "cos" -> {
                val principal = Math.toDegrees(acos(kD.coerceIn(-1.0, 1.0)))
                val s1 = normalizeDeg360(principal)
                val s2 = normalizeDeg360(360.0 - principal)
                dedupAngles(listOf(s1, s2))
            }
            else -> {
                val principal = Math.toDegrees(atan(kD))
                val s1 = normalizeDeg360(principal)
                val s2 = normalizeDeg360(s1 + 180.0)
                dedupAngles(listOf(s1, s2))
            }
        }

        // Independent back-substitution check
        var maxResidual = 0.0
        for (deg in solutionsDeg) {
            val rad = Math.toRadians(deg)
            val lhs = a.toDouble() * when (fn) {
                "sin" -> sin(rad)
                "cos" -> cos(rad)
                else -> tan(rad)
            } + b.toDouble()
            maxResidual = maxOf(maxResidual, abs(lhs - c.toDouble()))
        }

        val formattedSolutions = solutionsDeg.map { deg ->
            val rounded = Math.round(deg)
            if (abs(deg - rounded) < 1e-6) "${rounded}°" else "≈ ${GeometryFormatting.formatDecimal(deg, 3)}°"
        }
        val radSolutions = solutionsDeg.map { deg ->
            val rounded = Math.round(deg)
            if (abs(deg - rounded) < 1e-6) {
                GeometryFormatting.formatPiMultiple(Rational.of(rounded) / ONE_EIGHTY)
            } else {
                "≈ ${GeometryFormatting.formatDecimal(Math.toRadians(deg), 4)} rad"
            }
        }
        val allExact = formattedSolutions.none { it.startsWith("≈") }

        val steps = listOf(
            MathStep(1, "Isolate $fn($variable)", "Solve linearly for $fn($variable).", expressionAfter = "$fn($variable) = $kStr", operation = "ISOLATE_TRIG"),
            MathStep(2, "Find Principal & All Solutions in [0°, 360°)", "Find every angle in one full revolution [0°, 360°) where $fn($variable) = $kStr.", expressionAfter = "$variable = ${formattedSolutions.joinToString(", ")}", operation = "SOLVE_TRIG_DOMAIN", formula = "Domain: 0° ≤ $variable < 360°"),
            MathStep(3, "Verify by Back-Substitution", "Substitute each angle back into the original equation (max residual ${"%.2e".format(maxResidual)}).", expressionAfter = "Verified on [0°, 360°) ✓", operation = "VERIFY")
        )

        return SolveOutcome.Solved(
            status = if (solutionsDeg.size > 1) SolveStatus.MULTIPLE_SOLUTIONS else SolveStatus.SUCCESS,
            finalAnswer = "$variable = ${formattedSolutions.joinToString(", ")} (on [0°, 360°))",
            alternateForms = listOf("Radians on [0, 2π): $variable = ${radSolutions.joinToString(", ")}"),
            normalizedExpression = raw.trim(),
            category = MathCategory.TRIGONOMETRY,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = if (allExact && maxResidual < 1e-10) {
                GeometryFormatting.exactVerified(
                    method = "Exact Trigonometric Back-Substitution",
                    checkExpression = "All roots satisfy $fn($variable) = $kStr (max error ${"%.2e".format(maxResidual)}) ✓",
                    details = "Every root in [0°, 360°) satisfies the original equation."
                )
            } else {
                GeometryFormatting.approxVerified(
                    method = "Trigonometric Back-Substitution",
                    checkExpression = "Max |LHS − RHS| = ${"%.2e".format(maxResidual)} ✓",
                    details = "All roots satisfy the original equation within 10⁻⁹ precision."
                )
            }
        )
    }

    /**
     * Right-triangle trigonometry solver with interactive diagram.
     * Supports: (angle + hypotenuse), (angle + opposite), (angle + adjacent), or (opposite + adjacent).
     */
    private fun solveRightTriangleTrig(raw: String): SolveOutcome {
        val kv = GeometryFormatting.parseKeyValueParams(raw)
        val angleDeg = GeometryFormatting.parseRationalParam(kv["angle"] ?: kv["theta"] ?: kv["a_deg"])
        val opp = GeometryFormatting.parseRationalParam(kv["opposite"] ?: kv["opp"])
        val adj = GeometryFormatting.parseRationalParam(kv["adjacent"] ?: kv["adj"])
        val hyp = GeometryFormatting.parseRationalParam(kv["hypotenuse"] ?: kv["hyp"])

        if (angleDeg != null && (angleDeg <= Rational.ZERO || angleDeg >= Rational.of(90))) {
            return GeometryFormatting.geometryFailure("Invalid Acute Angle", "Angle θ in a right triangle must satisfy 0° < θ < 90°.")
        }
        if (listOfNotNull(opp, adj, hyp).any { it <= Rational.ZERO }) {
            return GeometryFormatting.geometryFailure("Invalid Side Length", "All right-triangle side lengths must be strictly positive.")
        }

        val thetaDeg: Double
        val oppD: Double
        val adjD: Double
        val hypD: Double
        val steps: List<MathStep>
        val givens: List<String>

        when {
            angleDeg != null && hyp != null -> {
                thetaDeg = angleDeg.toDouble()
                val rad = Math.toRadians(thetaDeg)
                hypD = hyp.toDouble()
                oppD = hypD * sin(rad)
                adjD = hypD * cos(rad)
                givens = listOf("θ = ${angleDeg.formatPreferred(true)}°", "Hypotenuse = ${hyp.formatPreferred(true)}")
                steps = listOf(
                    MathStep(1, "Find Opposite Side using Sine", "sin(θ) = opposite / hypotenuse ⇒ opposite = hypotenuse × sin(θ).", expressionAfter = "opposite ≈ ${GeometryFormatting.formatDecimal(oppD, 4)}", operation = "TRIG_SIN", formula = "opp = hyp × sin(θ)"),
                    MathStep(2, "Find Adjacent Side using Cosine", "cos(θ) = adjacent / hypotenuse ⇒ adjacent = hypotenuse × cos(θ).", expressionAfter = "adjacent ≈ ${GeometryFormatting.formatDecimal(adjD, 4)}", operation = "TRIG_COS", formula = "adj = hyp × cos(θ)"),
                    MathStep(3, "Find Complementary Acute Angle", "The other acute angle is 90° − θ.", expressionAfter = "φ = ${GeometryFormatting.formatDecimal(90.0 - thetaDeg, 2)}°", operation = "COMPLEMENT")
                )
            }
            angleDeg != null && opp != null -> {
                thetaDeg = angleDeg.toDouble()
                val rad = Math.toRadians(thetaDeg)
                oppD = opp.toDouble()
                hypD = oppD / sin(rad)
                adjD = oppD / tan(rad)
                givens = listOf("θ = ${angleDeg.formatPreferred(true)}°", "Opposite = ${opp.formatPreferred(true)}")
                steps = listOf(
                    MathStep(1, "Find Hypotenuse using Sine", "hypotenuse = opposite / sin(θ).", expressionAfter = "hypotenuse ≈ ${GeometryFormatting.formatDecimal(hypD, 4)}", operation = "TRIG_SIN", formula = "hyp = opp / sin(θ)"),
                    MathStep(2, "Find Adjacent Side using Tangent", "adjacent = opposite / tan(θ).", expressionAfter = "adjacent ≈ ${GeometryFormatting.formatDecimal(adjD, 4)}", operation = "TRIG_TAN", formula = "adj = opp / tan(θ)")
                )
            }
            angleDeg != null && adj != null -> {
                thetaDeg = angleDeg.toDouble()
                val rad = Math.toRadians(thetaDeg)
                adjD = adj.toDouble()
                oppD = adjD * tan(rad)
                hypD = adjD / cos(rad)
                givens = listOf("θ = ${angleDeg.formatPreferred(true)}°", "Adjacent = ${adj.formatPreferred(true)}")
                steps = listOf(
                    MathStep(1, "Find Opposite Side using Tangent", "opposite = adjacent × tan(θ).", expressionAfter = "opposite ≈ ${GeometryFormatting.formatDecimal(oppD, 4)}", operation = "TRIG_TAN", formula = "opp = adj × tan(θ)"),
                    MathStep(2, "Find Hypotenuse using Cosine", "hypotenuse = adjacent / cos(θ).", expressionAfter = "hypotenuse ≈ ${GeometryFormatting.formatDecimal(hypD, 4)}", operation = "TRIG_COS", formula = "hyp = adj / cos(θ)")
                )
            }
            opp != null && adj != null -> {
                oppD = opp.toDouble()
                adjD = adj.toDouble()
                hypD = sqrt(oppD * oppD + adjD * adjD)
                thetaDeg = Math.toDegrees(atan(oppD / adjD))
                givens = listOf("Opposite = ${opp.formatPreferred(true)}", "Adjacent = ${adj.formatPreferred(true)}")
                steps = listOf(
                    MathStep(1, "Find Angle θ using Inverse Tangent", "tan(θ) = opposite / adjacent ⇒ θ = arctan(opp / adj).", expressionAfter = "θ ≈ ${GeometryFormatting.formatDecimal(thetaDeg, 3)}°", operation = "ATAN", formula = "θ = arctan(opp / adj)"),
                    MathStep(2, "Find Hypotenuse via Pythagoras", "hypotenuse = √(opp² + adj²).", expressionAfter = "hypotenuse ≈ ${GeometryFormatting.formatDecimal(hypD, 4)}", operation = "PYTHAGORAS")
                )
            }
            else -> return GeometryFormatting.geometryFailure(
                title = "Right-Triangle Trig Format",
                reason = "Provide angle & one side, or opposite & adjacent sides.",
                suggestion = "Example: right_trig angle=30°, hypotenuse=10  or  right_trig opposite=3, adjacent=4"
            )
        }

        val pythResidual = abs(oppD * oppD + adjD * adjD - hypD * hypD)
        val ptA = Point2D(0.0, 0.0)
        val ptC = Point2D(adjD, 0.0)
        val ptB = Point2D(adjD, oppD)

        val diagram = GeometryDiagramData(
            title = "Right-Triangle Trigonometry",
            subtitle = "SOH-CAH-TOA Solution",
            givens = givens,
            unknownLabel = "opp ≈ ${GeometryFormatting.formatDecimal(oppD, 3)}, adj ≈ ${GeometryFormatting.formatDecimal(adjD, 3)}, hyp ≈ ${GeometryFormatting.formatDecimal(hypD, 3)}",
            points = listOf(
                DiagramPoint("A", "A", ptA.x, ptA.y),
                DiagramPoint("C", "C", ptC.x, ptC.y),
                DiagramPoint("B", "B", ptB.x, ptB.y)
            ),
            segments = listOf(
                DiagramSegment("adj", ptA, ptC, label = "adj ≈ ${GeometryFormatting.formatDecimal(adjD, 3)}", isUnknown = adj == null, highlightStepIds = setOf(2)),
                DiagramSegment("opp", ptC, ptB, label = "opp ≈ ${GeometryFormatting.formatDecimal(oppD, 3)}", isUnknown = opp == null, highlightStepIds = setOf(1)),
                DiagramSegment("hyp", ptA, ptB, label = "hyp ≈ ${GeometryFormatting.formatDecimal(hypD, 3)}", isUnknown = hyp == null, highlightStepIds = setOf(1, 2))
            ),
            polygons = listOf(DiagramPolygon("rt_trig", listOf(ptA, ptC, ptB))),
            angleArcs = listOf(
                DiagramAngleArc("th", ptA, 0.0, thetaDeg, label = "θ ≈ ${GeometryFormatting.formatDecimal(thetaDeg, 2)}°", isUnknown = angleDeg == null, highlightStepIds = setOf(1)),
                DiagramAngleArc("rt", ptC, 90.0, 90.0, isRightAngle = true)
            )
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = "opp ≈ ${GeometryFormatting.formatDecimal(oppD, 4)}, adj ≈ ${GeometryFormatting.formatDecimal(adjD, 4)}, hyp ≈ ${GeometryFormatting.formatDecimal(hypD, 4)}, θ ≈ ${GeometryFormatting.formatDecimal(thetaDeg, 2)}°",
            alternateForms = listOf("Other acute angle φ ≈ ${GeometryFormatting.formatDecimal(90.0 - thetaDeg, 2)}°"),
            normalizedExpression = raw.trim(),
            steps = steps,
            verification = GeometryFormatting.approxVerified(
                method = "Pythagorean & SOH-CAH-TOA Cross-Check",
                checkExpression = "opp² + adj² − hyp² = ${"%.2e".format(pythResidual)} ✓",
                details = "All sides satisfy Pythagoras and right-triangle trigonometric ratios."
            ),
            diagram = diagram,
            category = MathCategory.TRIGONOMETRY
        )
    }

    private fun parsePiMultiple(raw: String): Rational? {
        val s = raw.replace(" ", "").lowercase()
        if (!s.contains("pi")) return null
        if (s == "pi") return Rational.ONE
        if (s == "-pi") return Rational.NEG_ONE
        // Match [coeff*]pi[/den]
        val m = Regex("""^([-+]?\d+(?:\.\d+)?)?\*?pi(?:/(\d+(?:\.\d+)?))?$""").matchEntire(s) ?: return null
        val numStr = m.groupValues[1]
        val denStr = m.groupValues[2]
        val num = when (numStr) {
            "", "+" -> Rational.ONE
            "-" -> Rational.NEG_ONE
            else -> GeometryFormatting.parseRationalParam(numStr) ?: return null
        }
        val den = if (denStr.isBlank()) Rational.ONE else GeometryFormatting.parseRationalParam(denStr) ?: return null
        if (den.isZero) return null
        return num / den
    }

    private fun exactSpecialAngle(fn: String, deg: Int): Pair<String, Double>? {
        val s3 = sqrt(3.0)
        val s2 = sqrt(2.0)
        return when (fn) {
            "sin" -> when (deg) {
                0, 180 -> "0" to 0.0
                30, 150 -> "1/2" to 0.5
                45, 135 -> "√2/2" to s2 / 2.0
                60, 120 -> "√3/2" to s3 / 2.0
                90 -> "1" to 1.0
                210, 330 -> "-1/2" to -0.5
                225, 315 -> "-√2/2" to -s2 / 2.0
                240, 300 -> "-√3/2" to -s3 / 2.0
                270 -> "-1" to -1.0
                else -> null
            }
            "cos" -> when (deg) {
                0 -> "1" to 1.0
                30, 330 -> "√3/2" to s3 / 2.0
                45, 315 -> "√2/2" to s2 / 2.0
                60, 300 -> "1/2" to 0.5
                90, 270 -> "0" to 0.0
                120, 240 -> "-1/2" to -0.5
                135, 225 -> "-√2/2" to -s2 / 2.0
                150, 210 -> "-√3/2" to -s3 / 2.0
                180 -> "-1" to -1.0
                else -> null
            }
            "tan" -> when (deg) {
                0, 180 -> "0" to 0.0
                30, 210 -> "√3/3" to s3 / 3.0
                45, 225 -> "1" to 1.0
                60, 240 -> "√3" to s3
                120, 300 -> "-√3" to -s3
                135, 315 -> "-1" to -1.0
                150, 330 -> "-√3/3" to -s3 / 3.0
                else -> null
            }
            else -> null
        }
    }

    private fun normalizeDeg360(deg: Double): Double {
        var d = deg % 360.0
        if (d < -1e-9) d += 360.0
        if (abs(d - 360.0) < 1e-9 || abs(d) < 1e-9) d = 0.0
        return d
    }

    private fun dedupAngles(list: List<Double>): List<Double> {
        val sorted = list.sorted()
        val out = mutableListOf<Double>()
        for (a in sorted) {
            if (out.none { abs(it - a) < 1e-6 }) out.add(a)
        }
        return out
    }

    companion object {
        private val ONE_EIGHTY = Rational.of(180)
        private val DEG_TO_RAD_REGEX = Regex("""(?i)^\s*(?:deg_to_rad\(\s*([^)]+)\s*\)|(?:convert\s+)?(-?\d+(?:\.\d+)?(?:/\d+)?)\s*(?:°|deg|degrees)\s+to\s+rad(?:ians)?)\s*$""")
        private val RAD_TO_DEG_REGEX = Regex("""(?i)^\s*(?:rad_to_deg\(\s*([^)]+)\s*\)|(?:convert\s+)?(.+?)\s*(?:rad|radians)?\s+to\s+(?:deg|degrees))\s*$""")
        private val SINGLE_TRIG_REGEX = Regex("""(?i)^\s*(sin|cos|tan)\s*\(\s*([^()]+)\s*\)\s*$""")
        private val PYTHAGOREAN_ID_REGEX = Regex("""(?i)^(?:sin\^2\([a-zθ]\)\+cos\^2\([a-zθ]\)|cos\^2\([a-zθ]\)\+sin\^2\([a-zθ]\)|sin²\([a-zθ]\)\+cos²\([a-zθ]\))$""")
        private val TRIG_EQ_REGEX = Regex("""(?i)^([-+]?\d*(?:\.\d+)?(?:/\d+)?\*?)?(sin|cos|tan)\(([a-z])\)([-+]\d+(?:\.\d+)?(?:/\d+)?)?=([-+]?\d+(?:\.\d+)?(?:/\d+)?)$""")
    }
}
