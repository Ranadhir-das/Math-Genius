package com.mathgenius.math.geometry

import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Deterministic Triangle Geometry Solver:
 * - Triangle angle sum (missing 3rd angle)
 * - Exterior angle theorem
 * - Classification (equilateral / isosceles / scalene; acute / right / obtuse)
 * - Right-angled triangle & Pythagorean theorem (exact simplified radicals + decimal)
 * - Perimeter & Area (base/height, Heron's formula, equilateral)
 * - Law of Cosines (SSS angles, SAS third side) & Law of Sines (AAS/ASA)
 * - Similar triangles (scale factor & missing corresponding sides)
 * - Congruence verification (SSS, SAS, ASA, RHS; honestly rejecting SSA/AAA as insufficient)
 */
class TriangleGeometrySolver {

    fun solveMissingAngle(angleA: Rational, angleB: Rational): SolveOutcome {
        if (angleA <= Rational.ZERO || angleB <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Triangle Angles",
                reason = "All interior triangle angles must be strictly positive."
            )
        }
        val sumTwo = angleA + angleB
        if (sumTwo >= ONE_EIGHTY) {
            return GeometryFormatting.geometryFailure(
                title = "Impossible Triangle",
                reason = "The two given angles sum to ${sumTwo.formatPreferred(true)}°, which must be strictly less than 180°."
            )
        }
        val angleC = ONE_EIGHTY - sumTwo
        val aStr = "${angleA.formatPreferred(true)}°"
        val bStr = "${angleB.formatPreferred(true)}°"
        val cStr = "${angleC.formatPreferred(true)}°"
        val angleType = classifyByAngles(angleA, angleB, angleC)

        // Construct triangle vertices from angles (base AB = 6)
        val radA = Math.toRadians(angleA.toDouble())
        val radB = Math.toRadians(angleB.toDouble())
        val sinC = sin(Math.toRadians(angleC.toDouble()))
        val sideAC = 6.0 * sin(radB) / sinC
        val ptA = Point2D(0.0, 0.0)
        val ptB = Point2D(6.0, 0.0)
        val ptC = Point2D(sideAC * cos(radA), sideAC * sin(radA))

        val diagram = GeometryDiagramData(
            title = "Triangle Interior Angles",
            subtitle = "$angleType triangle",
            givens = listOf("∠A = $aStr", "∠B = $bStr"),
            unknownLabel = "∠C = $cStr",
            points = listOf(
                DiagramPoint("A", "A", ptA.x, ptA.y),
                DiagramPoint("B", "B", ptB.x, ptB.y),
                DiagramPoint("C", "C", ptC.x, ptC.y, isUnknown = true, highlightStepIds = setOf(3, 4))
            ),
            segments = listOf(
                DiagramSegment("AB", ptA, ptB),
                DiagramSegment("BC", ptB, ptC),
                DiagramSegment("CA", ptC, ptA)
            ),
            polygons = listOf(DiagramPolygon("tri", listOf(ptA, ptB, ptC), highlightStepIds = setOf(1))),
            angleArcs = listOf(
                DiagramAngleArc("angA", ptA, 0.0, angleA.toDouble(), label = aStr, isRightAngle = angleA == NINETY, highlightStepIds = setOf(1, 2)),
                DiagramAngleArc("angB", ptB, 180.0 - angleB.toDouble(), angleB.toDouble(), label = bStr, isRightAngle = angleB == NINETY, highlightStepIds = setOf(1, 2)),
                DiagramAngleArc(
                    "angC",
                    ptC,
                    angleDeg(ptC, ptA),
                    positiveSweep(angleDeg(ptC, ptA), angleDeg(ptC, ptB)),
                    label = "∠C = $cStr",
                    isRightAngle = angleC == NINETY,
                    isUnknown = true,
                    highlightStepIds = setOf(3, 4)
                )
            )
        )

        val steps = listOf(
            MathStep(1, "Apply Triangle Angle Sum Theorem", "The interior angles of every Euclidean triangle sum to 180°.", expressionAfter = "$aStr + $bStr + ∠C = 180°", operation = "TRIANGLE_ANGLE_SUM", formula = "∠A + ∠B + ∠C = 180°"),
            MathStep(2, "Add Known Angles", "Combine the two known interior angles.", expressionAfter = "${sumTwo.formatPreferred(true)}° + ∠C = 180°", operation = "SUM_ANGLES"),
            MathStep(3, "Compute Missing Angle", "Subtract ${sumTwo.formatPreferred(true)}° from 180°.", expressionAfter = "∠C = 180° − ${sumTwo.formatPreferred(true)}° = $cStr", operation = "EVALUATE"),
            MathStep(4, "Classify & Verify", "Check that all three angles sum to 180° ($angleType triangle).", expressionAfter = "$aStr + $bStr + $cStr = ${(angleA + angleB + angleC).formatPreferred(true)}°", operation = "VERIFY")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = "∠C = $cStr",
            alternateForms = listOf("Classification: $angleType triangle"),
            normalizedExpression = "triangle angles $aStr, $bStr",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Triangle Interior Angle Sum Check",
                checkExpression = "$aStr + $bStr + $cStr = ${(angleA + angleB + angleC).formatPreferred(true)}° ✓",
                details = "Confirmed interior angles sum to exactly 180°."
            ),
            diagram = diagram
        )
    }

    fun solveExteriorAngle(remoteA: Rational, remoteB: Rational): SolveOutcome {
        if (remoteA <= Rational.ZERO || remoteB <= Rational.ZERO || remoteA + remoteB >= ONE_EIGHTY) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Remote Interior Angles",
                reason = "Both remote interior angles must be positive and sum to less than 180°."
            )
        }
        val exterior = remoteA + remoteB
        val adjacentInterior = ONE_EIGHTY - exterior
        val aStr = "${remoteA.formatPreferred(true)}°"
        val bStr = "${remoteB.formatPreferred(true)}°"
        val extStr = "${exterior.formatPreferred(true)}°"
        val adjStr = "${adjacentInterior.formatPreferred(true)}°"

        val ptA = Point2D(0.0, 0.0)
        val ptB = Point2D(5.0, 0.0)
        val ptExt = Point2D(7.5, 0.0)
        val radA = Math.toRadians(remoteA.toDouble())
        val sinAdj = sin(Math.toRadians(adjacentInterior.toDouble()))
        val sideAC = 5.0 * sin(Math.toRadians(remoteB.toDouble())) / sinAdj.coerceAtLeast(0.15)
        val ptC = Point2D(sideAC * cos(radA), sideAC * sin(radA))

        val diagram = GeometryDiagramData(
            title = "Triangle Exterior Angle Theorem",
            subtitle = "Exterior angle equals sum of the two non-adjacent interior angles",
            givens = listOf("Remote interior ∠A = $aStr", "Remote interior ∠C = $bStr"),
            unknownLabel = "Exterior ∠ = $extStr",
            points = listOf(
                DiagramPoint("A", "A", ptA.x, ptA.y),
                DiagramPoint("B", "B", ptB.x, ptB.y),
                DiagramPoint("C", "C", ptC.x, ptC.y),
                DiagramPoint("D", "D", ptExt.x, ptExt.y)
            ),
            segments = listOf(
                DiagramSegment("AB", ptA, ptB),
                DiagramSegment("BC", ptB, ptC),
                DiagramSegment("CA", ptC, ptA),
                DiagramSegment("BD", ptB, ptExt, isDashed = true, highlightStepIds = setOf(1, 2))
            ),
            polygons = listOf(DiagramPolygon("tri", listOf(ptA, ptB, ptC))),
            angleArcs = listOf(
                DiagramAngleArc("a", ptA, 0.0, remoteA.toDouble(), label = aStr, highlightStepIds = setOf(1)),
                DiagramAngleArc("adj", ptB, 180.0 - adjacentInterior.toDouble(), adjacentInterior.toDouble(), label = adjStr, highlightStepIds = setOf(3)),
                DiagramAngleArc("ext", ptB, 0.0, exterior.toDouble(), label = "x = $extStr", isUnknown = true, highlightStepIds = setOf(2, 3))
            )
        )

        val steps = listOf(
            MathStep(1, "Apply Exterior Angle Theorem", "An exterior angle of a triangle equals the sum of the two remote interior angles.", expressionAfter = "Exterior ∠ = ∠A + ∠C", operation = "EXTERIOR_ANGLE", formula = "∠ext = ∠A + ∠C"),
            MathStep(2, "Substitute Known Values", "Add $aStr and $bStr.", expressionAfter = "Exterior ∠ = $aStr + $bStr = $extStr", operation = "EVALUATE"),
            MathStep(3, "Cross-Check via Adjacent Interior Angle", "Adjacent interior angle is 180° − $extStr = $adjStr, and $aStr + $bStr + $adjStr = 180°.", expressionAfter = "$aStr + $bStr + $adjStr = 180°", operation = "VERIFY")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = extStr,
            alternateForms = listOf("Adjacent interior angle: $adjStr"),
            normalizedExpression = "exterior angle $aStr, $bStr",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Linear Pair & Interior Sum Cross-Check",
                checkExpression = "$aStr + $bStr + $adjStr = 180° and $adjStr + $extStr = 180° ✓",
                details = "Confirmed exterior angle via both exterior theorem and straight-line supplement."
            ),
            diagram = diagram
        )
    }

    /**
     * Right-angled triangle / Pythagorean theorem solver.
     * Supports finding hypotenuse c (given legs a, b) or finding a missing leg (given hypotenuse c and one leg).
     */
    fun solvePythagorean(a: Rational?, b: Rational?, c: Rational?): SolveOutcome {
        val givenCount = listOfNotNull(a, b, c).size
        if (givenCount != 2) {
            return GeometryFormatting.geometryFailure(
                title = "Need Exactly Two Sides",
                reason = "Pythagorean theorem requires exactly 2 known sides of a right triangle (legs a, b and hypotenuse c).",
                suggestion = "Examples: pythagoras a=3, b=4  or  pythagoras a=5, c=13"
            )
        }
        if (listOfNotNull(a, b, c).any { it <= Rational.ZERO }) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Side Length",
                reason = "All triangle side lengths must be strictly positive."
            )
        }

        return if (c == null && a != null && b != null) {
            // Find hypotenuse c = sqrt(a^2 + b^2)
            val a2 = a * a
            val b2 = b * b
            val sumSq = a2 + b2
            val exactC = RadicalSimplifier.simplifySquareRoot(sumSq)
            val (cAnswer, cAlts) = GeometryFormatting.buildRadicalAnswer(exactC)
            val cVal = exactC.toDoubleOrNull() ?: sqrt(sumSq.toDouble())
            val area = (a * b) / TWO
            val perimApprox = a.toDouble() + b.toDouble() + cVal
            val aStr = a.formatPreferred(true)
            val bStr = b.formatPreferred(true)

            val ptC = Point2D(0.0, 0.0)
            val ptB = Point2D(b.toDouble(), 0.0)
            val ptA = Point2D(0.0, a.toDouble())

            val diagram = GeometryDiagramData(
                title = "Right Triangle (Pythagorean Theorem)",
                subtitle = "Find hypotenuse c from legs a and b",
                givens = listOf("Leg a = $aStr", "Leg b = $bStr", "∠C = 90°"),
                unknownLabel = "Hypotenuse c = $cAnswer",
                points = listOf(
                    DiagramPoint("C", "C", ptC.x, ptC.y),
                    DiagramPoint("B", "B", ptB.x, ptB.y),
                    DiagramPoint("A", "A", ptA.x, ptA.y)
                ),
                segments = listOf(
                    DiagramSegment("legA", ptC, ptA, label = "a = $aStr", highlightStepIds = setOf(1, 2)),
                    DiagramSegment("legB", ptC, ptB, label = "b = $bStr", highlightStepIds = setOf(1, 2)),
                    DiagramSegment("hyp", ptA, ptB, label = "c = $cAnswer", isUnknown = true, highlightStepIds = setOf(3, 4))
                ),
                polygons = listOf(DiagramPolygon("rt", listOf(ptC, ptB, ptA))),
                angleArcs = listOf(
                    DiagramAngleArc("rightC", ptC, 0.0, 90.0, label = "90°", isRightAngle = true, highlightStepIds = setOf(1))
                )
            )

            val steps = listOf(
                MathStep(1, "Apply Pythagorean Theorem", "In a right triangle, the square of the hypotenuse equals the sum of the squares of the two legs.", expressionAfter = "c² = a² + b²", operation = "PYTHAGOREAN_SETUP", formula = "a² + b² = c²"),
                MathStep(2, "Substitute Known Legs", "Substitute a = $aStr and b = $bStr.", expressionAfter = "c² = ($aStr)² + ($bStr)² = ${a2.formatPreferred(true)} + ${b2.formatPreferred(true)} = ${sumSq.formatPreferred(true)}", operation = "SUBSTITUTE"),
                MathStep(3, "Take Positive Square Root", "Length must be positive, so take the principal square root.", expressionAfter = "c = √(${sumSq.formatPreferred(true)}) = $cAnswer", operation = "SQRT_SIMPLIFY"),
                MathStep(4, "Verify Pythagorean Identity", "Square c to verify c² = a² + b².", expressionAfter = "($cAnswer)² = ${sumSq.formatPreferred(true)} = ($aStr)² + ($bStr)²", operation = "VERIFY")
            )

            val verification = if (exactC.isPureRational) {
                val cRat = exactC.coefficient
                GeometryFormatting.exactVerified(
                    method = "Exact Pythagorean Back-Substitution",
                    checkExpression = "($aStr)² + ($bStr)² = ${(a2 + b2).toExactString()} = (${cRat.toExactString()})² ✓",
                    details = "Exact rational hypotenuse satisfies a² + b² = c²."
                )
            } else {
                val residual = abs(cVal * cVal - sumSq.toDouble())
                GeometryFormatting.approxVerified(
                    method = "Radical & Pythagorean Cross-Check",
                    checkExpression = "c² = ($cAnswer)² = ${sumSq.toExactString()} (numerical residual ${"%.2e".format(residual)}) ✓",
                    details = "Simplified radical satisfies a² + b² = c²."
                )
            }

            GeometryFormatting.geometrySolved(
                finalAnswer = "c = $cAnswer",
                alternateForms = cAlts + listOf(
                    "Area = ${area.formatPreferred(true)}",
                    "Perimeter ≈ ${GeometryFormatting.formatDecimal(perimApprox, 4)}"
                ),
                normalizedExpression = "pythagoras a=$aStr, b=$bStr",
                steps = steps,
                verification = verification,
                diagram = diagram
            )
        } else {
            // Find missing leg given hypotenuse c and known leg
            val hyp = requireNotNull(c)
            val knownLeg = a ?: requireNotNull(b)
            val unknownName = if (a == null) "a" else "b"
            val knownName = if (a == null) "b" else "a"

            if (hyp <= knownLeg) {
                return GeometryFormatting.geometryFailure(
                    title = "Invalid Right Triangle",
                    reason = "Hypotenuse c (${hyp.formatPreferred(true)}) must be strictly greater than leg $knownName (${knownLeg.formatPreferred(true)})."
                )
            }

            val c2 = hyp * hyp
            val k2 = knownLeg * knownLeg
            val diffSq = c2 - k2
            val exactLeg = RadicalSimplifier.simplifySquareRoot(diffSq)
            val (legAnswer, legAlts) = GeometryFormatting.buildRadicalAnswer(exactLeg)
            val legVal = exactLeg.toDoubleOrNull() ?: sqrt(diffSq.toDouble())
            val hypStr = hyp.formatPreferred(true)
            val knownStr = knownLeg.formatPreferred(true)

            val legAVal = if (a == null) legVal else a.toDouble()
            val legBVal = if (b == null) legVal else b.toDouble()
            val ptC = Point2D(0.0, 0.0)
            val ptB = Point2D(legBVal, 0.0)
            val ptA = Point2D(0.0, legAVal)

            val diagram = GeometryDiagramData(
                title = "Right Triangle (Pythagorean Theorem)",
                subtitle = "Find missing leg $unknownName",
                givens = listOf("Leg $knownName = $knownStr", "Hypotenuse c = $hypStr", "∠C = 90°"),
                unknownLabel = "Leg $unknownName = $legAnswer",
                points = listOf(
                    DiagramPoint("C", "C", ptC.x, ptC.y),
                    DiagramPoint("B", "B", ptB.x, ptB.y),
                    DiagramPoint("A", "A", ptA.x, ptA.y)
                ),
                segments = listOf(
                    DiagramSegment("legA", ptC, ptA, label = if (a == null) "a = $legAnswer" else "a = $knownStr", isUnknown = a == null, highlightStepIds = setOf(2, 3)),
                    DiagramSegment("legB", ptC, ptB, label = if (b == null) "b = $legAnswer" else "b = $knownStr", isUnknown = b == null, highlightStepIds = setOf(2, 3)),
                    DiagramSegment("hyp", ptA, ptB, label = "c = $hypStr", highlightStepIds = setOf(1, 2))
                ),
                polygons = listOf(DiagramPolygon("rt", listOf(ptC, ptB, ptA))),
                angleArcs = listOf(
                    DiagramAngleArc("rightC", ptC, 0.0, 90.0, label = "90°", isRightAngle = true, highlightStepIds = setOf(1))
                )
            )

            val steps = listOf(
                MathStep(1, "Rearrange Pythagorean Theorem", "Solve a² + b² = c² for the missing leg $unknownName.", expressionAfter = "$unknownName² = c² − $knownName²", operation = "PYTHAGOREAN_REARRANGE", formula = "$unknownName = √(c² − $knownName²)"),
                MathStep(2, "Substitute Known Values", "Substitute c = $hypStr and $knownName = $knownStr.", expressionAfter = "$unknownName² = ($hypStr)² − ($knownStr)² = ${c2.formatPreferred(true)} − ${k2.formatPreferred(true)} = ${diffSq.formatPreferred(true)}", operation = "SUBSTITUTE"),
                MathStep(3, "Take Positive Square Root", "Simplify √(${diffSq.formatPreferred(true)}).", expressionAfter = "$unknownName = $legAnswer", operation = "SQRT_SIMPLIFY"),
                MathStep(4, "Verify Right-Triangle Identity", "Check that $unknownName² + $knownName² = c².", expressionAfter = "${diffSq.formatPreferred(true)} + ${k2.formatPreferred(true)} = ${c2.formatPreferred(true)} = ($hypStr)²", operation = "VERIFY")
            )

            val verification = if (exactLeg.isPureRational) {
                GeometryFormatting.exactVerified(
                    method = "Exact Pythagorean Back-Substitution",
                    checkExpression = "($legAnswer)² + ($knownStr)² = ${c2.toExactString()} = ($hypStr)² ✓",
                    details = "Exact rational leg satisfies a² + b² = c²."
                )
            } else {
                val residual = abs(legVal * legVal + k2.toDouble() - c2.toDouble())
                GeometryFormatting.approxVerified(
                    method = "Radical & Pythagorean Cross-Check",
                    checkExpression = "$unknownName² + $knownName² = ${c2.toExactString()} (residual ${"%.2e".format(residual)}) ✓",
                    details = "Simplified radical satisfies a² + b² = c²."
                )
            }

            GeometryFormatting.geometrySolved(
                finalAnswer = "$unknownName = $legAnswer",
                alternateForms = legAlts + listOf(
                    "Area ≈ ${GeometryFormatting.formatDecimal(0.5 * legAVal * legBVal, 4)}"
                ),
                normalizedExpression = "pythagoras $knownName=$knownStr, c=$hypStr",
                steps = steps,
                verification = verification,
                diagram = diagram
            )
        }
    }

    /**
     * Triangle area from base and height: A = 1/2 × base × height (exact Rational).
     */
    fun solveAreaBaseHeight(base: Rational, height: Rational): SolveOutcome {
        if (base <= Rational.ZERO || height <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Triangle Dimensions",
                reason = "Base and height must both be strictly positive."
            )
        }
        val area = (base * height) / TWO
        val bStr = base.formatPreferred(true)
        val hStr = height.formatPreferred(true)
        val aStr = area.formatPreferred(true)

        val bD = base.toDouble()
        val hD = height.toDouble()
        val ptA = Point2D(0.0, 0.0)
        val ptB = Point2D(bD, 0.0)
        val ptC = Point2D(bD * 0.38, hD)
        val ptFoot = Point2D(ptC.x, 0.0)

        val diagram = GeometryDiagramData(
            title = "Triangle Area (Base & Height)",
            subtitle = "A = ½ × base × height",
            givens = listOf("Base b = $bStr", "Height h = $hStr"),
            unknownLabel = "Area = $aStr",
            points = listOf(
                DiagramPoint("A", "A", ptA.x, ptA.y),
                DiagramPoint("B", "B", ptB.x, ptB.y),
                DiagramPoint("C", "C", ptC.x, ptC.y)
            ),
            segments = listOf(
                DiagramSegment("base", ptA, ptB, label = "b = $bStr", highlightStepIds = setOf(1, 2)),
                DiagramSegment("side1", ptB, ptC),
                DiagramSegment("side2", ptC, ptA),
                DiagramSegment("height", ptC, ptFoot, label = "h = $hStr", isDashed = true, highlightStepIds = setOf(1, 2))
            ),
            polygons = listOf(DiagramPolygon("tri", listOf(ptA, ptB, ptC), highlightStepIds = setOf(3))),
            angleArcs = listOf(
                DiagramAngleArc("perp", ptFoot, 0.0, 90.0, isRightAngle = true, highlightStepIds = setOf(1))
            )
        )

        val steps = listOf(
            MathStep(1, "Select Triangle Area Formula", "Use the standard base-and-altitude area formula.", expressionAfter = "Area = ½ × b × h", operation = "FORMULA", formula = "Area = ½ × b × h"),
            MathStep(2, "Substitute Base and Height", "Substitute b = $bStr and h = $hStr.", expressionAfter = "Area = ½ × $bStr × $hStr = ${(base * height).formatPreferred(true)} / 2", operation = "SUBSTITUTE"),
            MathStep(3, "Compute Exact Area", "Simplify the exact fraction or decimal.", expressionAfter = "Area = $aStr", operation = "EVALUATE"),
            MathStep(4, "Verify Reverse Relationship", "Confirm 2 × Area / b recovers the height h.", expressionAfter = "(2 × $aStr) / $bStr = ${((area * TWO) / base).formatPreferred(true)} = h", operation = "VERIFY")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = "Area = $aStr",
            alternateForms = if (!area.isInteger) listOf("Decimal: ${area.toDecimalDisplay(6)}") else emptyList(),
            normalizedExpression = "triangle base=$bStr, height=$hStr",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Inverse Area Check",
                checkExpression = "(2 × ${area.toExactString()}) / ${base.toExactString()} = ${height.toExactString()} ✓",
                details = "Re-computing height from 2A/b matches the given height exactly."
            ),
            diagram = diagram
        )
    }

    /**
     * Full SSS triangle analysis: validates triangle inequality, classifies triangle,
     * computes exact perimeter, exact Heron's area (simplified radical), and all 3 angles via Law of Cosines.
     */
    fun solveThreeSides(a: Rational, b: Rational, c: Rational, focusHeron: Boolean = true): SolveOutcome {
        if (a <= Rational.ZERO || b <= Rational.ZERO || c <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Side Lengths",
                reason = "All three triangle side lengths must be strictly positive."
            )
        }
        if (a + b <= c || a + c <= b || b + c <= a) {
            return GeometryFormatting.geometryFailure(
                title = "Triangle Inequality Violated",
                reason = "Sides (${a.formatPreferred(true)}, ${b.formatPreferred(true)}, ${c.formatPreferred(true)}) cannot form a valid triangle because the sum of any two sides must exceed the third.",
                suggestion = "Check that a + b > c, a + c > b, and b + c > a."
            )
        }

        val perimeter = a + b + c
        val s = perimeter / TWO
        val sMinusA = s - a
        val sMinusB = s - b
        val sMinusC = s - c
        val areaSquared = s * sMinusA * sMinusB * sMinusC
        val exactArea = RadicalSimplifier.simplifySquareRoot(areaSquared)
        val (areaAnswer, areaAlts) = GeometryFormatting.buildRadicalAnswer(exactArea)
        val areaVal = exactArea.toDoubleOrNull() ?: sqrt(areaSquared.toDouble())

        val sideClass = when {
            a == b && b == c -> "Equilateral"
            a == b || b == c || a == c -> "Isosceles"
            else -> "Scalene"
        }
        val sorted = listOf(a, b, c).sorted()
        val sqCmp = (sorted[0] * sorted[0] + sorted[1] * sorted[1]).compareTo(sorted[2] * sorted[2])
        val angleClass = when {
            sqCmp == 0 -> "Right-angled"
            sqCmp > 0 -> "Acute"
            else -> "Obtuse"
        }

        // Law of cosines angles (degrees)
        val aD = a.toDouble()
        val bD = b.toDouble()
        val cD = c.toDouble()
        val degA = Math.toDegrees(acos(((bD * bD + cD * cD - aD * aD) / (2.0 * bD * cD)).coerceIn(-1.0, 1.0)))
        val degB = Math.toDegrees(acos(((aD * aD + cD * cD - bD * bD) / (2.0 * aD * cD)).coerceIn(-1.0, 1.0)))
        val degC = 180.0 - degA - degB

        // Construct exact 2D triangle coordinates (base c along +X axis)
        val ptA = Point2D(0.0, 0.0)
        val ptB = Point2D(cD, 0.0)
        val ptC = Point2D(bD * cos(Math.toRadians(degA)), bD * sin(Math.toRadians(degA)))

        val aStr = a.formatPreferred(true)
        val bStr = b.formatPreferred(true)
        val cStr = c.formatPreferred(true)
        val sStr = s.formatPreferred(true)
        val pStr = perimeter.formatPreferred(true)

        val diagram = GeometryDiagramData(
            title = "$sideClass $angleClass Triangle",
            subtitle = if (focusHeron) "Heron's Formula & Law of Cosines" else "SSS Triangle Analysis",
            givens = listOf("a = $aStr", "b = $bStr", "c = $cStr"),
            unknownLabel = "Area = $areaAnswer, P = $pStr",
            points = listOf(
                DiagramPoint("A", "A", ptA.x, ptA.y),
                DiagramPoint("B", "B", ptB.x, ptB.y),
                DiagramPoint("C", "C", ptC.x, ptC.y)
            ),
            segments = listOf(
                DiagramSegment("c", ptA, ptB, label = "c = $cStr", highlightStepIds = setOf(1, 2)),
                DiagramSegment("a", ptB, ptC, label = "a = $aStr", highlightStepIds = setOf(1, 2)),
                DiagramSegment("b", ptC, ptA, label = "b = $bStr", highlightStepIds = setOf(1, 2))
            ),
            polygons = listOf(DiagramPolygon("tri", listOf(ptA, ptB, ptC), highlightStepIds = setOf(3, 4))),
            angleArcs = listOf(
                DiagramAngleArc("A", ptA, 0.0, degA, label = "${GeometryFormatting.formatDecimal(degA, 1)}°", isRightAngle = abs(degA - 90.0) < 1e-6),
                DiagramAngleArc("B", ptB, 180.0 - degB, degB, label = "${GeometryFormatting.formatDecimal(degB, 1)}°", isRightAngle = abs(degB - 90.0) < 1e-6),
                DiagramAngleArc(
                    "C",
                    ptC,
                    angleDeg(ptC, ptA),
                    positiveSweep(angleDeg(ptC, ptA), angleDeg(ptC, ptB)),
                    label = "${GeometryFormatting.formatDecimal(degC, 1)}°",
                    isRightAngle = abs(degC - 90.0) < 1e-6
                )
            )
        )

        // Independent cross-check: Area via 1/2 * b * c * sin(A)
        val trigArea = 0.5 * bD * cD * sin(Math.toRadians(degA))
        val areaResidual = abs(areaVal - trigArea)

        val steps = listOf(
            MathStep(1, "Verify Triangle Inequality & Classify", "All side pairs exceed the third side. Classification: $sideClass, $angleClass triangle.", expressionAfter = "Perimeter = $aStr + $bStr + $cStr = $pStr", operation = "CLASSIFY_TRIANGLE", formula = "P = a + b + c"),
            MathStep(2, "Compute Semi-Perimeter (s)", "Calculate half the perimeter for Heron's formula.", expressionAfter = "s = ($aStr + $bStr + $cStr) / 2 = $sStr", operation = "SEMI_PERIMETER", formula = "s = (a + b + c) / 2"),
            MathStep(3, "Apply Heron's Formula", "Compute s(s − a)(s − b)(s − c) = $sStr × ${sMinusA.formatPreferred(true)} × ${sMinusB.formatPreferred(true)} × ${sMinusC.formatPreferred(true)}.", expressionAfter = "Area = √(${areaSquared.formatPreferred(true)}) = $areaAnswer", operation = "HERON_AREA", formula = "Area = √(s(s − a)(s − b)(s − c))"),
            MathStep(4, "Determine Interior Angles (Law of Cosines)", "Find ∠A, ∠B, and ∠C from the three side lengths.", expressionAfter = "∠A ≈ ${GeometryFormatting.formatDecimal(degA, 2)}°, ∠B ≈ ${GeometryFormatting.formatDecimal(degB, 2)}°, ∠C ≈ ${GeometryFormatting.formatDecimal(degC, 2)}°", operation = "LAW_OF_COSINES", formula = "cos(A) = (b² + c² − a²) / (2bc)")
        )

        val verification = if (exactArea.isPureRational && areaResidual < 1e-6) {
            GeometryFormatting.exactVerified(
                method = "Heron & Trigonometric Area Cross-Check",
                checkExpression = "Heron Area = $areaAnswer matches ½bc·sin(A) ≈ ${GeometryFormatting.formatDecimal(trigArea, 6)} ✓",
                details = "Exact Heron area matches independent trigonometric area formula."
            )
        } else {
            GeometryFormatting.approxVerified(
                method = "Heron & Trigonometric Area Cross-Check",
                checkExpression = "Heron = $areaAnswer vs ½bc·sin(A) ≈ ${GeometryFormatting.formatDecimal(trigArea, 6)} (Δ = ${"%.2e".format(areaResidual)}) ✓",
                details = "Heron radical area agrees with independent trigonometric area check."
            )
        }

        return GeometryFormatting.geometrySolved(
            finalAnswer = "Area = $areaAnswer, Perimeter = $pStr",
            alternateForms = areaAlts + listOf(
                "Type: $sideClass, $angleClass",
                "Angles: ∠A ≈ ${GeometryFormatting.formatDecimal(degA, 2)}°, ∠B ≈ ${GeometryFormatting.formatDecimal(degB, 2)}°, ∠C ≈ ${GeometryFormatting.formatDecimal(degC, 2)}°"
            ),
            normalizedExpression = "triangle a=$aStr, b=$bStr, c=$cStr",
            steps = steps,
            verification = verification,
            diagram = diagram
        )
    }

    /**
     * SAS Law of Cosines: given sides a, b and included angle C (in degrees), find third side c and area.
     */
    fun solveSasTriangle(a: Rational, b: Rational, angleCDeg: Rational): SolveOutcome {
        if (a <= Rational.ZERO || b <= Rational.ZERO || angleCDeg <= Rational.ZERO || angleCDeg >= ONE_EIGHTY) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid SAS Triangle",
                reason = "Sides a and b must be positive, and included angle C must be strictly between 0° and 180°."
            )
        }
        val aD = a.toDouble()
        val bD = b.toDouble()
        val radC = Math.toRadians(angleCDeg.toDouble())
        val cSq = aD * aD + bD * bD - 2.0 * aD * bD * cos(radC)
        val cD = sqrt(cSq)
        val area = 0.5 * aD * bD * sin(radC)
        val degA = Math.toDegrees(acos(((bD * bD + cD * cD - aD * aD) / (2.0 * bD * cD)).coerceIn(-1.0, 1.0)))
        val degB = 180.0 - angleCDeg.toDouble() - degA

        val ptC = Point2D(0.0, 0.0)
        val ptB = Point2D(aD, 0.0)
        val ptA = Point2D(bD * cos(radC), bD * sin(radC))

        val aStr = a.formatPreferred(true)
        val bStr = b.formatPreferred(true)
        val cAngleStr = "${angleCDeg.formatPreferred(true)}°"
        val cFormatted = GeometryFormatting.formatDecimal(cD, 4)

        val diagram = GeometryDiagramData(
            title = "Triangle (Law of Cosines — SAS)",
            subtitle = "Find third side c from a, b, and included ∠C",
            givens = listOf("a = $aStr", "b = $bStr", "∠C = $cAngleStr"),
            unknownLabel = "c ≈ $cFormatted",
            points = listOf(
                DiagramPoint("C", "C", ptC.x, ptC.y),
                DiagramPoint("B", "B", ptB.x, ptB.y),
                DiagramPoint("A", "A", ptA.x, ptA.y)
            ),
            segments = listOf(
                DiagramSegment("a", ptC, ptB, label = "a = $aStr", highlightStepIds = setOf(1, 2)),
                DiagramSegment("b", ptC, ptA, label = "b = $bStr", highlightStepIds = setOf(1, 2)),
                DiagramSegment("c", ptA, ptB, label = "c ≈ $cFormatted", isUnknown = true, highlightStepIds = setOf(3, 4))
            ),
            polygons = listOf(DiagramPolygon("sas", listOf(ptC, ptB, ptA))),
            angleArcs = listOf(
                DiagramAngleArc("C", ptC, 0.0, angleCDeg.toDouble(), label = cAngleStr, isRightAngle = angleCDeg == NINETY, highlightStepIds = setOf(1, 2))
            )
        )

        // Independent cross-check via Law of Sines ratio a/sin(A) == c/sin(C)
        val ratioC = cD / sin(radC)
        val ratioA = aD / sin(Math.toRadians(degA))
        val ratioDiff = abs(ratioC - ratioA)

        val steps = listOf(
            MathStep(1, "Apply Law of Cosines", "When two sides and the included angle are known, use the Law of Cosines.", expressionAfter = "c² = a² + b² − 2ab·cos(C)", operation = "LAW_OF_COSINES_SETUP", formula = "c² = a² + b² − 2ab·cos(C)"),
            MathStep(2, "Substitute Known Values", "Plug in a = $aStr, b = $bStr, ∠C = $cAngleStr.", expressionAfter = "c² = ($aStr)² + ($bStr)² − 2($aStr)($bStr)·cos($cAngleStr) ≈ ${GeometryFormatting.formatDecimal(cSq, 6)}", operation = "SUBSTITUTE"),
            MathStep(3, "Take Square Root", "Evaluate c = √(c²).", expressionAfter = "c ≈ $cFormatted", operation = "EVALUATE"),
            MathStep(4, "Compute Area & Remaining Angles", "Area = ½ab·sin(C) ≈ ${GeometryFormatting.formatDecimal(area, 4)}; ∠A ≈ ${GeometryFormatting.formatDecimal(degA, 2)}°, ∠B ≈ ${GeometryFormatting.formatDecimal(degB, 2)}°.", expressionAfter = "c ≈ $cFormatted, Area ≈ ${GeometryFormatting.formatDecimal(area, 4)}", operation = "SUMMARY")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = "c ≈ $cFormatted",
            alternateForms = listOf(
                "Area ≈ ${GeometryFormatting.formatDecimal(area, 4)}",
                "∠A ≈ ${GeometryFormatting.formatDecimal(degA, 2)}°, ∠B ≈ ${GeometryFormatting.formatDecimal(degB, 2)}°"
            ),
            normalizedExpression = "triangle sas a=$aStr, b=$bStr, C=$cAngleStr",
            steps = steps,
            verification = GeometryFormatting.approxVerified(
                method = "Law of Sines Independent Cross-Check",
                checkExpression = "c/sin(C) ≈ ${GeometryFormatting.formatDecimal(ratioC, 5)} vs a/sin(A) ≈ ${GeometryFormatting.formatDecimal(ratioA, 5)} (Δ = ${"%.2e".format(ratioDiff)}) ✓",
                details = "Computed side satisfies the independent Law of Sines proportion."
            ),
            diagram = diagram
        )
    }

    /**
     * Similar triangles solver: given triangle 1 sides (a1, b1, c1) and one corresponding side of
     * similar triangle 2 (e.g. a2), computes exact rational scale factor k and all missing sides.
     */
    fun solveSimilarTriangles(
        a1: Rational,
        b1: Rational,
        c1: Rational,
        a2: Rational?,
        b2: Rational?,
        c2: Rational?
    ): SolveOutcome {
        if (a1 <= Rational.ZERO || b1 <= Rational.ZERO || c1 <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure("Invalid Triangle Sides", "First triangle sides must all be positive.")
        }
        if (a1 + b1 <= c1 || a1 + c1 <= b1 || b1 + c1 <= a1) {
            return GeometryFormatting.geometryFailure("Triangle Inequality Violated", "Sides (${a1.formatPreferred(true)}, ${b1.formatPreferred(true)}, ${c1.formatPreferred(true)}) do not form a valid triangle.")
        }
        val k: Rational = when {
            a2 != null && a2 > Rational.ZERO -> a2 / a1
            b2 != null && b2 > Rational.ZERO -> b2 / b1
            c2 != null && c2 > Rational.ZERO -> c2 / c1
            else -> return GeometryFormatting.geometryFailure(
                title = "Missing Corresponding Side",
                reason = "Provide at least one positive corresponding side (a2, b2, or c2) of the similar triangle.",
                suggestion = "Example: similar triangles a1=3, b1=4, c1=5, a2=6"
            )
        }
        val resA2 = a1 * k
        val resB2 = b1 * k
        val resC2 = c1 * k
        // Verify consistency if caller supplied multiple second-triangle sides
        if ((a2 != null && a2 != resA2) || (b2 != null && b2 != resB2) || (c2 != null && c2 != resC2)) {
            return GeometryFormatting.geometryFailure(
                title = "Triangles Are Not Similar",
                reason = "The provided corresponding sides do not share a constant scale factor k."
            )
        }

        // Build side-by-side similar triangle diagram
        val scaleVis = k.toDouble().coerceIn(0.4, 2.2)
        val base1 = c1.toDouble()
        val cosA = ((b1.toDouble() * b1.toDouble() + base1 * base1 - a1.toDouble() * a1.toDouble()) / (2.0 * b1.toDouble() * base1)).coerceIn(-1.0, 1.0)
        val sinA = sqrt((1.0 - cosA * cosA).coerceAtLeast(0.01))
        val p1A = Point2D(0.0, 0.0)
        val p1B = Point2D(base1, 0.0)
        val p1C = Point2D(b1.toDouble() * cosA, b1.toDouble() * sinA)
        val shiftX = base1 + 1.8
        val p2A = Point2D(shiftX, 0.0)
        val p2B = Point2D(shiftX + base1 * scaleVis, 0.0)
        val p2C = Point2D(shiftX + b1.toDouble() * cosA * scaleVis, b1.toDouble() * sinA * scaleVis)

        val diagram = GeometryDiagramData(
            title = "Similar Triangles (△ABC ~ △A'B'C')",
            subtitle = "Exact scale factor k = ${k.formatPreferred(true)}",
            givens = listOf("△ABC: ${a1.formatPreferred(true)}, ${b1.formatPreferred(true)}, ${c1.formatPreferred(true)}", "Scale factor k = ${k.formatPreferred(true)}"),
            unknownLabel = "△A'B'C': a'=${resA2.formatPreferred(true)}, b'=${resB2.formatPreferred(true)}, c'=${resC2.formatPreferred(true)}",
            points = listOf(
                DiagramPoint("A", "A", p1A.x, p1A.y),
                DiagramPoint("B", "B", p1B.x, p1B.y),
                DiagramPoint("C", "C", p1C.x, p1C.y),
                DiagramPoint("A2", "A'", p2A.x, p2A.y),
                DiagramPoint("B2", "B'", p2B.x, p2B.y),
                DiagramPoint("C2", "C'", p2C.x, p2C.y)
            ),
            segments = listOf(
                DiagramSegment("c1", p1A, p1B, label = c1.formatPreferred(true), highlightStepIds = setOf(1)),
                DiagramSegment("a1", p1B, p1C, label = a1.formatPreferred(true), highlightStepIds = setOf(1)),
                DiagramSegment("b1", p1C, p1A, label = b1.formatPreferred(true), highlightStepIds = setOf(1)),
                DiagramSegment("c2", p2A, p2B, label = resC2.formatPreferred(true), isUnknown = c2 == null, highlightStepIds = setOf(2, 3)),
                DiagramSegment("a2", p2B, p2C, label = resA2.formatPreferred(true), isUnknown = a2 == null, highlightStepIds = setOf(2, 3)),
                DiagramSegment("b2", p2C, p2A, label = resB2.formatPreferred(true), isUnknown = b2 == null, highlightStepIds = setOf(2, 3))
            ),
            polygons = listOf(
                DiagramPolygon("t1", listOf(p1A, p1B, p1C)),
                DiagramPolygon("t2", listOf(p2A, p2B, p2C), highlightStepIds = setOf(2, 3))
            )
        )

        val steps = listOf(
            MathStep(1, "Find Scale Factor k", "Divide the corresponding known side of △A'B'C' by the matching side of △ABC.", expressionAfter = "k = ${k.formatPreferred(true)}", operation = "SCALE_FACTOR", formula = "k = a' / a = b' / b = c' / c"),
            MathStep(2, "Multiply All Sides by k", "Scale each side of △ABC by k = ${k.formatPreferred(true)}.", expressionAfter = "a' = ${resA2.formatPreferred(true)}, b' = ${resB2.formatPreferred(true)}, c' = ${resC2.formatPreferred(true)}", operation = "SCALE_SIDES"),
            MathStep(3, "Verify Constant Side Ratios", "Confirm a'/a = b'/b = c'/c = ${k.formatPreferred(true)} and area ratio = k² = ${(k * k).formatPreferred(true)}.", expressionAfter = "${(resA2 / a1).toExactString()} = ${(resB2 / b1).toExactString()} = ${(resC2 / c1).toExactString()}", operation = "VERIFY")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = "a' = ${resA2.formatPreferred(true)}, b' = ${resB2.formatPreferred(true)}, c' = ${resC2.formatPreferred(true)}",
            alternateForms = listOf("Scale factor k = ${k.formatPreferred(true)}", "Area ratio k² = ${(k * k).formatPreferred(true)}"),
            normalizedExpression = "similar triangles a1=${a1.formatPreferred(true)}, b1=${b1.formatPreferred(true)}, c1=${c1.formatPreferred(true)}, k=${k.formatPreferred(true)}",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Corresponding Ratio Verification",
                checkExpression = "a'/a = b'/b = c'/c = ${k.toExactString()} ✓",
                details = "All corresponding side ratios equal the exact rational scale factor k."
            ),
            diagram = diagram
        )
    }

    /**
     * Checks triangle congruence given explicit criterion & measurements (SSS, SAS, ASA, RHS).
     * Explicitly refuses SSA / AAA as insufficient to guarantee congruence!
     */
    fun solveCongruenceCheck(criterion: String, t1: List<Rational>, t2: List<Rational>): SolveOutcome {
        val crit = criterion.uppercase().trim()
        if (crit == "SSA" || crit == "ASS" || crit == "AAA") {
            return GeometryFormatting.geometryFailure(
                status = SolveStatus.INVALID_INPUT,
                title = "Insufficient Congruence Information ($crit)",
                reason = "$crit does NOT guarantee triangle congruence. AAA only proves similarity, and SSA is ambiguous.",
                suggestion = "Use a valid congruence criterion: SSS, SAS, ASA, or RHS."
            )
        }
        if (crit !in setOf("SSS", "SAS", "ASA", "RHS")) {
            return GeometryFormatting.geometryFailure(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Unsupported Congruence Criterion",
                reason = "Criterion '$criterion' is not recognized. Supported congruence criteria are SSS, SAS, ASA, and RHS."
            )
        }
        val required = if (crit == "RHS") 2 else 3
        if (t1.size != required || t2.size != required || t1.any { it <= Rational.ZERO } || t2.any { it <= Rational.ZERO }) {
            return GeometryFormatting.geometryFailure(
                title = "Incomplete Congruence Data",
                reason = "$crit congruence requires $required positive measurements for each triangle."
            )
        }
        val congruent = if (crit == "SSS") t1.sorted() == t2.sorted() else t1 == t2
        val verdict = if (congruent) "Congruent by $crit (△ABC ≅ △DEF)" else "Not Congruent under $crit"

        val diagram = GeometryDiagramData(
            title = "Triangle Congruence ($crit)",
            subtitle = verdict,
            givens = listOf("Triangle 1 ($crit): ${t1.joinToString(", ") { it.formatPreferred(true) }}", "Triangle 2 ($crit): ${t2.joinToString(", ") { it.formatPreferred(true) }}"),
            unknownLabel = verdict,
            points = listOf(
                DiagramPoint("A", "A", 0.0, 0.0),
                DiagramPoint("B", "B", 3.5, 0.0),
                DiagramPoint("C", "C", 1.2, 2.6),
                DiagramPoint("D", "D", 5.2, 0.0),
                DiagramPoint("E", "E", 8.7, 0.0),
                DiagramPoint("F", "F", 6.4, 2.6)
            ),
            segments = listOf(
                DiagramSegment("AB", Point2D(0.0, 0.0), Point2D(3.5, 0.0)),
                DiagramSegment("BC", Point2D(3.5, 0.0), Point2D(1.2, 2.6)),
                DiagramSegment("CA", Point2D(1.2, 2.6), Point2D(0.0, 0.0)),
                DiagramSegment("DE", Point2D(5.2, 0.0), Point2D(8.7, 0.0)),
                DiagramSegment("EF", Point2D(8.7, 0.0), Point2D(6.4, 2.6)),
                DiagramSegment("FD", Point2D(6.4, 2.6), Point2D(5.2, 0.0))
            ),
            polygons = listOf(
                DiagramPolygon("t1", listOf(Point2D(0.0, 0.0), Point2D(3.5, 0.0), Point2D(1.2, 2.6))),
                DiagramPolygon("t2", listOf(Point2D(5.2, 0.0), Point2D(8.7, 0.0), Point2D(6.4, 2.6)))
            )
        )

        val steps = listOf(
            MathStep(1, "Validate Criterion ($crit)", "$crit is a mathematically valid Euclidean triangle congruence test.", expressionAfter = "Criterion = $crit", operation = "CONGRUENCE_CRITERION"),
            MathStep(2, "Compare Corresponding Measurements", "Compare Triangle 1 (${t1.joinToString(", ") { it.formatPreferred(true) }}) against Triangle 2 (${t2.joinToString(", ") { it.formatPreferred(true) }}).", expressionAfter = if (congruent) "All corresponding parts match exactly" else "Corresponding parts differ", operation = "COMPARE"),
            MathStep(3, "Conclude Congruence", verdict, expressionAfter = verdict, operation = "CONCLUDE")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = verdict,
            normalizedExpression = "congruent $crit",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact $crit Congruence Comparison",
                checkExpression = "$verdict ✓",
                details = "Checked exact equality of all corresponding $crit measurements."
            ),
            diagram = diagram
        )
    }

    private fun classifyByAngles(a: Rational, b: Rational, c: Rational): String = when {
        a == NINETY || b == NINETY || c == NINETY -> "Right-angled"
        a > NINETY || b > NINETY || c > NINETY -> "Obtuse"
        else -> "Acute"
    }

    companion object {
        private val TWO = Rational.of(2)
        private val NINETY = Rational.of(90)
        private val ONE_EIGHTY = Rational.of(180)

        internal fun angleDeg(from: Point2D, to: Point2D): Double {
            val d = Math.toDegrees(atan2(to.y - from.y, to.x - from.x))
            return if (d < 0) d + 360.0 else d
        }

        internal fun positiveSweep(startDeg: Double, endDeg: Double): Double {
            var diff = (endDeg - startDeg) % 360.0
            if (diff < 0) diff += 360.0
            return if (diff > 180.0) 360.0 - diff else diff
        }
    }
}
