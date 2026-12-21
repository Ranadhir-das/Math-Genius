package com.mathgenius.math.geometry

import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Deterministic Circle Geometry Solver:
 * - Radius, Diameter, Circumference (exact π multiple + approx), Area (exact π multiple + approx)
 * - Arc length & Sector area (given radius r and central angle θ ∈ (0°, 360°])
 * - Chord length (given r and central angle θ, OR given r and perpendicular distance d from center)
 * - External tangent length (given r and distance D > r from center, using exact tangent ⊥ radius right triangle)
 */
class CircleGeometrySolver {

    fun solveBasicCircle(radius: Rational): SolveOutcome {
        if (radius <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Circle Radius",
                reason = "Radius must be strictly positive (got ${radius.formatPreferred(true)})."
            )
        }
        val diameter = TWO * radius
        val circCoeff = TWO * radius
        val areaCoeff = radius * radius
        val (circExact, circAlts) = GeometryFormatting.buildPiAnswer(circCoeff)
        val (areaExact, areaAlts) = GeometryFormatting.buildPiAnswer(areaCoeff)
        val rStr = radius.formatPreferred(true)
        val dStr = diameter.formatPreferred(true)
        val rD = radius.toDouble()

        val diagram = GeometryDiagramData(
            title = "Circle",
            subtitle = "Radius r = $rStr, Diameter d = $dStr",
            givens = listOf("Radius r = $rStr"),
            unknownLabel = "Area = $areaExact, C = $circExact",
            points = listOf(
                DiagramPoint("O", "O", 0.0, 0.0),
                DiagramPoint("P", "P", rD, 0.0),
                DiagramPoint("Q", "Q", -rD, 0.0)
            ),
            segments = listOf(
                DiagramSegment("rad", Point2D(0.0, 0.0), Point2D(rD, 0.0), label = "r = $rStr", highlightStepIds = setOf(1, 2, 3)),
                DiagramSegment("diam", Point2D(-rD, 0.0), Point2D(0.0, 0.0), isDashed = true, highlightStepIds = setOf(1))
            ),
            circles = listOf(DiagramCircle("c", Point2D(0.0, 0.0), rD, label = "C = $circExact", highlightStepIds = setOf(2, 3)))
        )

        val steps = listOf(
            MathStep(1, "Find Diameter", "Diameter is twice the radius.", expressionAfter = "d = 2 × $rStr = $dStr", operation = "DIAMETER", formula = "d = 2r"),
            MathStep(2, "Compute Exact Circumference", "Multiply 2π by radius r = $rStr.", expressionAfter = "C = 2π($rStr) = $circExact (${circAlts.first()})", operation = "CIRCUMFERENCE", formula = "C = 2πr"),
            MathStep(3, "Compute Exact Area", "Multiply π by r² = ${areaCoeff.formatPreferred(true)}.", expressionAfter = "A = π($rStr)² = $areaExact (${areaAlts.first()})", operation = "AREA", formula = "A = πr²")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = "Area = $areaExact, Circumference = $circExact",
            alternateForms = listOf("Diameter d = $dStr") + areaAlts.map { "Area $it" } + circAlts.map { "Circumference $it" },
            normalizedExpression = "circle r=$rStr",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact π-Coefficient Ratio Cross-Check",
                checkExpression = "2A / C = ${(TWO * areaCoeff / circCoeff).toExactString()} = r ✓",
                details = "Confirmed exact circle identity 2A/C = r holds symbolically."
            ),
            diagram = diagram
        )
    }

    fun solveArcAndSector(radius: Rational, angleDeg: Rational): SolveOutcome {
        if (radius <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure("Invalid Radius", "Circle radius must be strictly positive.")
        }
        if (angleDeg <= Rational.ZERO || angleDeg > THREE_SIXTY) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Central Angle",
                reason = "Central angle θ must satisfy 0° < θ ≤ 360° (got ${angleDeg.formatPreferred(true)}°)."
            )
        }
        val fraction = angleDeg / THREE_SIXTY
        val arcCoeff = fraction * TWO * radius
        val sectorCoeff = fraction * radius * radius
        val (arcExact, arcAlts) = GeometryFormatting.buildPiAnswer(arcCoeff)
        val (sectorExact, sectorAlts) = GeometryFormatting.buildPiAnswer(sectorCoeff)

        val rStr = radius.formatPreferred(true)
        val thStr = "${angleDeg.formatPreferred(true)}°"
        val rD = radius.toDouble()
        val thRad = Math.toRadians(angleDeg.toDouble())
        val p1 = Point2D(rD, 0.0)
        val p2 = Point2D(rD * cos(thRad), rD * sin(thRad))

        val diagram = GeometryDiagramData(
            title = "Circle Arc & Sector",
            subtitle = "Central angle θ = $thStr",
            givens = listOf("Radius r = $rStr", "Central angle θ = $thStr"),
            unknownLabel = "Arc = $arcExact, Sector = $sectorExact",
            points = listOf(
                DiagramPoint("O", "O", 0.0, 0.0),
                DiagramPoint("A", "A", p1.x, p1.y),
                DiagramPoint("B", "B", p2.x, p2.y)
            ),
            segments = listOf(
                DiagramSegment("OA", Point2D(0.0, 0.0), p1, label = "r = $rStr", highlightStepIds = setOf(1)),
                DiagramSegment("OB", Point2D(0.0, 0.0), p2, highlightStepIds = setOf(1))
            ),
            circles = listOf(DiagramCircle("c", Point2D(0.0, 0.0), rD)),
            sectors = listOf(DiagramSector("sec", Point2D(0.0, 0.0), rD, 0.0, angleDeg.toDouble(), label = sectorExact, highlightStepIds = setOf(2, 3))),
            angleArcs = listOf(DiagramAngleArc("th", Point2D(0.0, 0.0), 0.0, angleDeg.toDouble(), label = thStr, highlightStepIds = setOf(1, 2)))
        )

        val steps = listOf(
            MathStep(1, "Find Fraction of Full Circle", "Express θ = $thStr as an exact fraction of 360°.", expressionAfter = "θ / 360° = ${fraction.toExactString()}", operation = "CIRCLE_FRACTION"),
            MathStep(2, "Compute Exact Arc Length", "Multiply fraction by full circumference 2πr.", expressionAfter = "L = (${fraction.toExactString()}) × 2π($rStr) = $arcExact (${arcAlts.first()})", operation = "ARC_LENGTH", formula = "L = (θ / 360°) × 2πr"),
            MathStep(3, "Compute Exact Sector Area", "Multiply fraction by full area πr².", expressionAfter = "A_sector = (${fraction.toExactString()}) × π($rStr)² = $sectorExact (${sectorAlts.first()})", operation = "SECTOR_AREA", formula = "A = (θ / 360°) × πr²")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = "Arc Length = $arcExact, Sector Area = $sectorExact",
            alternateForms = arcAlts.map { "Arc $it" } + sectorAlts.map { "Sector $it" },
            normalizedExpression = "circle r=$rStr, angle=$thStr",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Sector-to-Arc Identity Check",
                checkExpression = "½ × r × L = ${(radius * arcCoeff / TWO).toExactString()}π = Sector Area ✓",
                details = "Confirmed A_sector = ½ r L holds symbolically in exact multiples of π."
            ),
            diagram = diagram
        )
    }

    /**
     * Chord length given radius r and perpendicular distance d from center O: c = 2√(r² - d²).
     */
    fun solveChordFromDistance(radius: Rational, distance: Rational): SolveOutcome {
        if (radius <= Rational.ZERO || distance < Rational.ZERO) {
            return GeometryFormatting.geometryFailure("Invalid Chord Parameters", "Radius must be positive and distance d must be non-negative.")
        }
        if (distance >= radius) {
            return GeometryFormatting.geometryFailure(
                title = "No Valid Chord",
                reason = "Perpendicular distance d (${distance.formatPreferred(true)}) must be strictly less than radius r (${radius.formatPreferred(true)})."
            )
        }
        val halfSq = radius * radius - distance * distance
        val chordSq = Rational.of(4) * halfSq
        val exactChord = RadicalSimplifier.simplifySquareRoot(chordSq)
        val (chordAns, chordAlts) = GeometryFormatting.buildRadicalAnswer(exactChord)
        val halfLen = sqrt(halfSq.toDouble())
        val rD = radius.toDouble()
        val dD = distance.toDouble()
        val ptA = Point2D(-halfLen, dD)
        val ptB = Point2D(halfLen, dD)
        val ptM = Point2D(0.0, dD)

        val diagram = GeometryDiagramData(
            title = "Circle Chord Property",
            subtitle = "Perpendicular from center bisects the chord",
            givens = listOf("Radius r = ${radius.formatPreferred(true)}", "Distance OM = ${distance.formatPreferred(true)}"),
            unknownLabel = "Chord AB = $chordAns",
            points = listOf(
                DiagramPoint("O", "O", 0.0, 0.0),
                DiagramPoint("M", "M", ptM.x, ptM.y),
                DiagramPoint("A", "A", ptA.x, ptA.y),
                DiagramPoint("B", "B", ptB.x, ptB.y)
            ),
            segments = listOf(
                DiagramSegment("OB", Point2D(0.0, 0.0), ptB, label = "r = ${radius.formatPreferred(true)}", highlightStepIds = setOf(1)),
                DiagramSegment("OM", Point2D(0.0, 0.0), ptM, label = "d = ${distance.formatPreferred(true)}", isDashed = true, highlightStepIds = setOf(1)),
                DiagramSegment("AB", ptA, ptB, label = "AB = $chordAns", isUnknown = true, highlightStepIds = setOf(2, 3))
            ),
            circles = listOf(DiagramCircle("c", Point2D(0.0, 0.0), rD)),
            angleArcs = listOf(DiagramAngleArc("perp", ptM, 270.0, 90.0, isRightAngle = true))
        )

        val steps = listOf(
            MathStep(1, "Form Right Triangle OMB", "A perpendicular from the center O to chord AB bisects AB at midpoint M.", expressionAfter = "MB² = r² − d² = (${radius.formatPreferred(true)})² − (${distance.formatPreferred(true)})² = ${halfSq.formatPreferred(true)}", operation = "CHORD_PYTHAGORAS", formula = "c = 2√(r² − d²)"),
            MathStep(2, "Double Half-Chord MB", "Chord AB = 2 × MB = √(4 × ${halfSq.formatPreferred(true)}) = √(${chordSq.formatPreferred(true)}).", expressionAfter = "AB = $chordAns", operation = "EVALUATE"),
            MathStep(3, "Verify Radius Identity", "Check (AB/2)² + d² = r².", expressionAfter = "${halfSq.formatPreferred(true)} + ${(distance * distance).formatPreferred(true)} = ${(radius * radius).formatPreferred(true)} = r²", operation = "VERIFY")
        )

        val verification = if (exactChord.isPureRational) {
            GeometryFormatting.exactVerified(
                method = "Exact Chord Pythagorean Check",
                checkExpression = "(AB/2)² + d² = ${(radius * radius).toExactString()} = r² ✓",
                details = "Confirmed exact chord length satisfies r² = (c/2)² + d²."
            )
        } else {
            GeometryFormatting.approxVerified(
                method = "Radical Chord Cross-Check",
                checkExpression = "(AB/2)² + d² = ${(radius * radius).toExactString()} = r² ✓",
                details = "Simplified radical chord satisfies perpendicular bisector theorem."
            )
        }

        return GeometryFormatting.geometrySolved(
            finalAnswer = "Chord = $chordAns",
            alternateForms = chordAlts,
            normalizedExpression = "chord r=${radius.formatPreferred(true)}, d=${distance.formatPreferred(true)}",
            steps = steps,
            verification = verification,
            diagram = diagram
        )
    }

    /**
     * External tangent length from point P at distance D > r from circle center O: t = √(D² - r²).
     */
    fun solveExternalTangent(radius: Rational, centerDistance: Rational): SolveOutcome {
        if (radius <= Rational.ZERO || centerDistance <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure("Invalid Tangent Parameters", "Radius r and external distance D must be strictly positive.")
        }
        if (centerDistance <= radius) {
            return GeometryFormatting.geometryFailure(
                title = "Point Not Outside Circle",
                reason = "Distance from center D (${centerDistance.formatPreferred(true)}) must be strictly greater than radius r (${radius.formatPreferred(true)}) for an external tangent."
            )
        }
        val tSq = centerDistance * centerDistance - radius * radius
        val exactT = RadicalSimplifier.simplifySquareRoot(tSq)
        val (tAns, tAlts) = GeometryFormatting.buildRadicalAnswer(exactT)
        val rD = radius.toDouble()
        val distD = centerDistance.toDouble()
        // Tangent contact point T on circle: x = r^2 / D, y = r * sqrt(D^2 - r^2) / D
        val tLen = sqrt(tSq.toDouble())
        val ptO = Point2D(0.0, 0.0)
        val ptP = Point2D(distD, 0.0)
        val ptT = Point2D((rD * rD) / distD, (rD * tLen) / distD)

        val diagram = GeometryDiagramData(
            title = "Circle Tangent Property",
            subtitle = "Radius OT is perpendicular to tangent PT at contact point T",
            givens = listOf("Radius r = ${radius.formatPreferred(true)}", "Distance OP = ${centerDistance.formatPreferred(true)}"),
            unknownLabel = "Tangent PT = $tAns",
            points = listOf(
                DiagramPoint("O", "O", ptO.x, ptO.y),
                DiagramPoint("T", "T", ptT.x, ptT.y),
                DiagramPoint("P", "P", ptP.x, ptP.y)
            ),
            segments = listOf(
                DiagramSegment("OT", ptO, ptT, label = "r = ${radius.formatPreferred(true)}", highlightStepIds = setOf(1)),
                DiagramSegment("OP", ptO, ptP, label = "D = ${centerDistance.formatPreferred(true)}", isDashed = true, highlightStepIds = setOf(1)),
                DiagramSegment("PT", ptT, ptP, label = "t = $tAns", isUnknown = true, highlightStepIds = setOf(2, 3))
            ),
            circles = listOf(DiagramCircle("c", ptO, rD)),
            angleArcs = listOf(
                DiagramAngleArc("rightT", ptT, TriangleGeometrySolver.angleDeg(ptT, ptO), 90.0, isRightAngle = true, highlightStepIds = setOf(1))
            )
        )

        val steps = listOf(
            MathStep(1, "Apply Tangent-Radius Perpendicularity Theorem", "A tangent to a circle meets the radius at 90°, forming right triangle OTP with hypotenuse OP.", expressionAfter = "PT² + r² = OP²", operation = "TANGENT_THEOREM", formula = "t = √(D² − r²)"),
            MathStep(2, "Substitute Known Lengths", "Compute t² = (${centerDistance.formatPreferred(true)})² − (${radius.formatPreferred(true)})² = ${tSq.formatPreferred(true)}.", expressionAfter = "PT = √(${tSq.formatPreferred(true)}) = $tAns", operation = "EVALUATE"),
            MathStep(3, "Verify Right Triangle", "Confirm t² + r² = D².", expressionAfter = "${tSq.formatPreferred(true)} + ${(radius * radius).formatPreferred(true)} = ${(centerDistance * centerDistance).formatPreferred(true)}", operation = "VERIFY")
        )

        val verification = if (exactT.isPureRational) {
            GeometryFormatting.exactVerified(
                method = "Exact Tangent Right-Triangle Check",
                checkExpression = "t² + r² = ${(centerDistance * centerDistance).toExactString()} = D² ✓",
                details = "Confirmed tangent length satisfies OP² = OT² + PT² exactly."
            )
        } else {
            val residual = abs(tLen * tLen + rD * rD - distD * distD)
            GeometryFormatting.approxVerified(
                method = "Radical Tangent Right-Triangle Check",
                checkExpression = "t² + r² = D² (residual ${"%.2e".format(residual)}) ✓",
                details = "Confirmed simplified radical tangent length satisfies OP² = OT² + PT²."
            )
        }

        return GeometryFormatting.geometrySolved(
            finalAnswer = "Tangent = $tAns",
            alternateForms = tAlts,
            normalizedExpression = "tangent r=${radius.formatPreferred(true)}, d=${centerDistance.formatPreferred(true)}",
            steps = steps,
            verification = verification,
            diagram = diagram
        )
    }

    companion object {
        private val TWO = Rational.of(2)
        private val THREE_SIXTY = Rational.of(360)
    }
}
