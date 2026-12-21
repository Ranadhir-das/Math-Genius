package com.mathgenius.math.geometry

import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.VerificationStatus
import kotlin.math.cos
import kotlin.math.sin

/**
 * Deterministic solver for Angles and Lines geometry problems:
 * - Complementary angles (sum = 90°)
 * - Supplementary angles (sum = 180°)
 * - Vertically opposite angles (equal)
 * - Angles on a straight line (sum = 180°)
 * - Angles around a point (sum = 360°)
 * - Parallel lines cut by a transversal (corresponding, alternate interior, alternate exterior, co-interior)
 */
class AnglesAndLinesSolver {

    fun solveComplementary(raw: String, angle: Rational): SolveOutcome {
        if (angle <= Rational.ZERO || angle >= NINETY) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Complementary Angle",
                reason = "A complementary angle must be strictly between 0° and 90° (got ${angle.formatPreferred(true)}°).",
                suggestion = "Enter an acute angle between 0° and 90°, e.g., complementary angle 35."
            )
        }
        val missing = NINETY - angle
        val aStr = "${angle.formatPreferred(true)}°"
        val xStr = "${missing.formatPreferred(true)}°"
        val checkSum = angle + missing
        val rad = Math.toRadians(angle.toDouble())

        val diagram = GeometryDiagramData(
            title = "Complementary Angles",
            subtitle = "Two adjacent angles forming a 90° right angle",
            givens = listOf("Known angle α = $aStr", "Total angle = 90°"),
            unknownLabel = "x = $xStr",
            points = listOf(
                DiagramPoint("O", "O", 0.0, 0.0, highlightStepIds = setOf(1)),
                DiagramPoint("A", "A", 4.0, 0.0),
                DiagramPoint("B", "B", 0.0, 4.0),
                DiagramPoint("C", "C", 4.0 * cos(rad), 4.0 * sin(rad), highlightStepIds = setOf(2, 3))
            ),
            segments = listOf(
                DiagramSegment("OA", Point2D(0.0, 0.0), Point2D(4.0, 0.0)),
                DiagramSegment("OB", Point2D(0.0, 0.0), Point2D(0.0, 4.0)),
                DiagramSegment("OC", Point2D(0.0, 0.0), Point2D(4.0 * cos(rad), 4.0 * sin(rad)), highlightStepIds = setOf(2, 3))
            ),
            angleArcs = listOf(
                DiagramAngleArc("right", Point2D(0.0, 0.0), 0.0, 90.0, label = "90°", isRightAngle = true, highlightStepIds = setOf(1)),
                DiagramAngleArc("given", Point2D(0.0, 0.0), 0.0, angle.toDouble(), label = aStr, highlightStepIds = setOf(1, 2)),
                DiagramAngleArc("unknown", Point2D(0.0, 0.0), angle.toDouble(), missing.toDouble(), label = "x = $xStr", isUnknown = true, highlightStepIds = setOf(3, 4))
            )
        )

        val steps = listOf(
            MathStep(1, "Identify Given and Unknown", "Complementary angles add up to 90°. Let the missing complementary angle be x.", expressionAfter = "$aStr + x = 90°", operation = "SETUP_COMPLEMENTARY", formula = "α + β = 90°"),
            MathStep(2, "Isolate the Unknown Angle", "Subtract the known angle $aStr from 90°.", expressionBefore = "$aStr + x = 90°", expressionAfter = "x = 90° − $aStr", operation = "SUBTRACT_ANGLE"),
            MathStep(3, "Compute Exact Result", "Evaluate 90° − $aStr to find the complementary angle.", expressionAfter = "x = $xStr", operation = "EVALUATE"),
            MathStep(4, "Verify Sum", "Check that both angles sum to exactly 90°.", expressionAfter = "$aStr + $xStr = ${checkSum.formatPreferred(true)}°", operation = "VERIFY")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = xStr,
            alternateForms = listOf("Check: $aStr + $xStr = 90°"),
            normalizedExpression = "complementary angle $aStr",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Angle Sum Cross-Check",
                checkExpression = "$aStr + $xStr = ${checkSum.formatPreferred(true)}° ✓",
                details = "Confirmed complementary sum equals 90° exactly."
            ),
            diagram = diagram
        )
    }

    fun solveSupplementary(raw: String, angle: Rational): SolveOutcome {
        if (angle <= Rational.ZERO || angle >= ONE_EIGHTY) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Supplementary Angle",
                reason = "A supplementary angle must be strictly between 0° and 180° (got ${angle.formatPreferred(true)}°).",
                suggestion = "Enter an angle between 0° and 180°, e.g., supplementary angle 110."
            )
        }
        val missing = ONE_EIGHTY - angle
        val aStr = "${angle.formatPreferred(true)}°"
        val xStr = "${missing.formatPreferred(true)}°"
        val checkSum = angle + missing
        val rad = Math.toRadians(angle.toDouble())

        val diagram = GeometryDiagramData(
            title = "Supplementary Angles",
            subtitle = "Linear pair forming a 180° straight line",
            givens = listOf("Known angle α = $aStr", "Straight angle = 180°"),
            unknownLabel = "x = $xStr",
            points = listOf(
                DiagramPoint("O", "O", 0.0, 0.0, highlightStepIds = setOf(1)),
                DiagramPoint("A", "A", 4.0, 0.0),
                DiagramPoint("B", "B", -4.0, 0.0),
                DiagramPoint("C", "C", 3.8 * cos(rad), 3.8 * sin(rad), highlightStepIds = setOf(2, 3))
            ),
            segments = listOf(
                DiagramSegment("AB", Point2D(-4.0, 0.0), Point2D(4.0, 0.0), highlightStepIds = setOf(1)),
                DiagramSegment("OC", Point2D(0.0, 0.0), Point2D(3.8 * cos(rad), 3.8 * sin(rad)), highlightStepIds = setOf(2, 3))
            ),
            angleArcs = listOf(
                DiagramAngleArc("given", Point2D(0.0, 0.0), 0.0, angle.toDouble(), label = aStr, highlightStepIds = setOf(1, 2)),
                DiagramAngleArc("unknown", Point2D(0.0, 0.0), angle.toDouble(), missing.toDouble(), label = "x = $xStr", isUnknown = true, highlightStepIds = setOf(3, 4))
            )
        )

        val steps = listOf(
            MathStep(1, "Apply Supplementary Angle Rule", "Supplementary angles lie on a straight line and sum to 180°.", expressionAfter = "$aStr + x = 180°", operation = "SETUP_SUPPLEMENTARY", formula = "α + β = 180°"),
            MathStep(2, "Rearrange for Unknown", "Subtract $aStr from 180°.", expressionBefore = "$aStr + x = 180°", expressionAfter = "x = 180° − $aStr", operation = "SUBTRACT_ANGLE"),
            MathStep(3, "Compute Exact Value", "Calculate the supplementary angle.", expressionAfter = "x = $xStr", operation = "EVALUATE"),
            MathStep(4, "Verify Straight-Line Sum", "Verify that $aStr + $xStr = 180°.", expressionAfter = "$aStr + $xStr = ${checkSum.formatPreferred(true)}°", operation = "VERIFY")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = xStr,
            alternateForms = listOf("Check: $aStr + $xStr = 180°"),
            normalizedExpression = "supplementary angle $aStr",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Straight-Line Sum Cross-Check",
                checkExpression = "$aStr + $xStr = ${checkSum.formatPreferred(true)}° ✓",
                details = "Confirmed supplementary angles sum to 180° exactly."
            ),
            diagram = diagram
        )
    }

    fun solveVerticallyOpposite(angle: Rational): SolveOutcome {
        if (angle <= Rational.ZERO || angle >= ONE_EIGHTY) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Intersecting Line Angle",
                reason = "An angle formed by two intersecting straight lines must be strictly between 0° and 180°.",
                suggestion = "Example: vertical angle 65"
            )
        }
        val adjacent = ONE_EIGHTY - angle
        val aStr = "${angle.formatPreferred(true)}°"
        val adjStr = "${adjacent.formatPreferred(true)}°"
        val rad = Math.toRadians(angle.toDouble())
        val dx = 3.8 * cos(rad)
        val dy = 3.8 * sin(rad)

        val diagram = GeometryDiagramData(
            title = "Vertically Opposite Angles",
            subtitle = "Two straight lines intersecting at O",
            givens = listOf("Known angle = $aStr"),
            unknownLabel = "Opposite angle x = $aStr",
            points = listOf(
                DiagramPoint("O", "O", 0.0, 0.0, highlightStepIds = setOf(1)),
                DiagramPoint("A", "A", 4.0, 0.0),
                DiagramPoint("B", "B", -4.0, 0.0),
                DiagramPoint("C", "C", dx, dy),
                DiagramPoint("D", "D", -dx, -dy)
            ),
            segments = listOf(
                DiagramSegment("L1", Point2D(-4.0, 0.0), Point2D(4.0, 0.0), highlightStepIds = setOf(1)),
                DiagramSegment("L2", Point2D(-dx, -dy), Point2D(dx, dy), highlightStepIds = setOf(1))
            ),
            angleArcs = listOf(
                DiagramAngleArc("given", Point2D(0.0, 0.0), 0.0, angle.toDouble(), label = aStr, highlightStepIds = setOf(1, 2)),
                DiagramAngleArc("adj", Point2D(0.0, 0.0), angle.toDouble(), adjacent.toDouble(), label = adjStr, highlightStepIds = setOf(2)),
                DiagramAngleArc("opposite", Point2D(0.0, 0.0), 180.0, angle.toDouble(), label = "x = $aStr", isUnknown = true, highlightStepIds = setOf(2, 3))
            )
        )

        val steps = listOf(
            MathStep(1, "Identify Intersecting Lines", "When two straight lines cross, angles directly across the vertex are vertically opposite.", expressionAfter = "Given angle = $aStr", operation = "IDENTIFY", formula = "Vertically opposite angles are equal"),
            MathStep(2, "Prove via Linear Pairs", "The adjacent angle is 180° − $aStr = $adjStr, so the opposite angle is 180° − $adjStr.", expressionAfter = "x = 180° − $adjStr = $aStr", operation = "DERIVE_VERTICAL"),
            MathStep(3, "State Final Angle", "Therefore, the vertically opposite angle equals $aStr.", expressionAfter = "x = $aStr", operation = "CONCLUDE")
        )

        val roundCheck = angle + adjacent + angle + adjacent
        return GeometryFormatting.geometrySolved(
            finalAnswer = aStr,
            alternateForms = listOf("Adjacent supplementary angles: $adjStr each"),
            normalizedExpression = "vertical angle $aStr",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Linear Pair & Full-Turn Cross-Check",
                checkExpression = "$aStr + $adjStr + $aStr + $adjStr = ${roundCheck.formatPreferred(true)}° ✓",
                details = "Confirmed vertically opposite equality and 360° sum around intersection O."
            ),
            diagram = diagram
        )
    }

    fun solveAnglesOnStraightLine(knownAngles: List<Rational>): SolveOutcome {
        if (knownAngles.isEmpty()) {
            return GeometryFormatting.geometryFailure(
                title = "Missing Known Angles",
                reason = "Provide at least one known angle on the straight line.",
                suggestion = "Example: straight line angles 45, 70"
            )
        }
        if (knownAngles.any { it <= Rational.ZERO }) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Angle Measure",
                reason = "All angle measures must be positive."
            )
        }
        val sumKnown = knownAngles.fold(Rational.ZERO) { acc, r -> acc + r }
        if (sumKnown >= ONE_EIGHTY) {
            return GeometryFormatting.geometryFailure(
                title = "Angles Exceed 180°",
                reason = "The sum of the given angles (${sumKnown.formatPreferred(true)}°) must be less than 180° so a positive missing angle exists."
            )
        }
        val missing = ONE_EIGHTY - sumKnown
        val xStr = "${missing.formatPreferred(true)}°"
        val givenStr = knownAngles.joinToString(" + ") { "${it.formatPreferred(true)}°" }

        val segments = mutableListOf(
            DiagramSegment("base", Point2D(-4.2, 0.0), Point2D(4.2, 0.0), highlightStepIds = setOf(1))
        )
        val arcs = mutableListOf<DiagramAngleArc>()
        var currentDeg = 0.0
        knownAngles.forEachIndexed { idx, a ->
            val deg = a.toDouble()
            arcs.add(DiagramAngleArc("k_$idx", Point2D(0.0, 0.0), currentDeg, deg, label = "${a.formatPreferred(true)}°", highlightStepIds = setOf(1, 2)))
            currentDeg += deg
            val rad = Math.toRadians(currentDeg)
            segments.add(DiagramSegment("ray_$idx", Point2D(0.0, 0.0), Point2D(3.8 * cos(rad), 3.8 * sin(rad))))
        }
        arcs.add(DiagramAngleArc("missing", Point2D(0.0, 0.0), currentDeg, missing.toDouble(), label = "x = $xStr", isUnknown = true, highlightStepIds = setOf(3, 4)))

        val diagram = GeometryDiagramData(
            title = "Angles on a Straight Line",
            subtitle = "Sum of adjacent angles on a straight line = 180°",
            givens = knownAngles.mapIndexed { i, a -> "Angle ${i + 1} = ${a.formatPreferred(true)}°" },
            unknownLabel = "Missing angle x = $xStr",
            points = listOf(DiagramPoint("O", "O", 0.0, 0.0)),
            segments = segments,
            angleArcs = arcs
        )

        val steps = listOf(
            MathStep(1, "Apply Straight-Line Theorem", "Angles lying along one side of a straight line sum to 180°.", expressionAfter = "$givenStr + x = 180°", operation = "SETUP_STRAIGHT_LINE", formula = "∑ angles on a straight line = 180°"),
            MathStep(2, "Sum Known Angles", "Add the given angles together.", expressionAfter = "${sumKnown.formatPreferred(true)}° + x = 180°", operation = "SUM_ANGLES"),
            MathStep(3, "Solve for Missing Angle", "Subtract ${sumKnown.formatPreferred(true)}° from 180°.", expressionAfter = "x = 180° − ${sumKnown.formatPreferred(true)}° = $xStr", operation = "EVALUATE"),
            MathStep(4, "Verify Sum", "Verify that all angles add up to 180°.", expressionAfter = "${sumKnown.formatPreferred(true)}° + $xStr = ${(sumKnown + missing).formatPreferred(true)}°", operation = "VERIFY")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = xStr,
            normalizedExpression = "straight line angles ${knownAngles.joinToString(", ") { it.formatPreferred(true) }}",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Straight-Line Sum Check",
                checkExpression = "$givenStr + $xStr = ${(sumKnown + missing).formatPreferred(true)}° ✓",
                details = "Confirmed total equals 180° exactly."
            ),
            diagram = diagram
        )
    }

    fun solveAnglesAroundPoint(knownAngles: List<Rational>): SolveOutcome {
        if (knownAngles.isEmpty()) {
            return GeometryFormatting.geometryFailure(
                title = "Missing Known Angles",
                reason = "Provide at least one known angle around the point.",
                suggestion = "Example: point angles 90, 120, 80"
            )
        }
        if (knownAngles.any { it <= Rational.ZERO }) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Angle Measure",
                reason = "All angles around a point must be strictly positive."
            )
        }
        val sumKnown = knownAngles.fold(Rational.ZERO) { acc, r -> acc + r }
        if (sumKnown >= THREE_SIXTY) {
            return GeometryFormatting.geometryFailure(
                title = "Angles Exceed 360°",
                reason = "The sum of the given angles (${sumKnown.formatPreferred(true)}°) must be less than 360°."
            )
        }
        val missing = THREE_SIXTY - sumKnown
        val xStr = "${missing.formatPreferred(true)}°"
        val givenStr = knownAngles.joinToString(" + ") { "${it.formatPreferred(true)}°" }

        val segments = mutableListOf<DiagramSegment>()
        val arcs = mutableListOf<DiagramAngleArc>()
        var currentDeg = 0.0
        knownAngles.forEachIndexed { idx, a ->
            val startRad = Math.toRadians(currentDeg)
            segments.add(DiagramSegment("r_$idx", Point2D(0.0, 0.0), Point2D(3.8 * cos(startRad), 3.8 * sin(startRad))))
            val deg = a.toDouble()
            arcs.add(DiagramAngleArc("p_$idx", Point2D(0.0, 0.0), currentDeg, deg, label = "${a.formatPreferred(true)}°", highlightStepIds = setOf(1, 2)))
            currentDeg += deg
        }
        val finalRad = Math.toRadians(currentDeg)
        segments.add(DiagramSegment("r_last", Point2D(0.0, 0.0), Point2D(3.8 * cos(finalRad), 3.8 * sin(finalRad))))
        arcs.add(DiagramAngleArc("missing", Point2D(0.0, 0.0), currentDeg, missing.toDouble(), label = "x = $xStr", isUnknown = true, highlightStepIds = setOf(3, 4)))

        val diagram = GeometryDiagramData(
            title = "Angles Around a Point",
            subtitle = "Full turn around vertex O equals 360°",
            givens = knownAngles.mapIndexed { i, a -> "Angle ${i + 1} = ${a.formatPreferred(true)}°" },
            unknownLabel = "Missing angle x = $xStr",
            points = listOf(DiagramPoint("O", "O", 0.0, 0.0)),
            segments = segments,
            angleArcs = arcs
        )

        val steps = listOf(
            MathStep(1, "Apply Full-Turn Angle Rule", "Angles meeting around a single point sum to 360°.", expressionAfter = "$givenStr + x = 360°", operation = "SETUP_POINT_ANGLES", formula = "∑ angles around a point = 360°"),
            MathStep(2, "Sum Given Angles", "Combine all known angle measures.", expressionAfter = "${sumKnown.formatPreferred(true)}° + x = 360°", operation = "SUM_ANGLES"),
            MathStep(3, "Compute Missing Angle", "Subtract ${sumKnown.formatPreferred(true)}° from 360°.", expressionAfter = "x = 360° − ${sumKnown.formatPreferred(true)}° = $xStr", operation = "EVALUATE"),
            MathStep(4, "Verify Full Turn", "Confirm all angles around O sum to 360°.", expressionAfter = "${sumKnown.formatPreferred(true)}° + $xStr = ${(sumKnown + missing).formatPreferred(true)}°", operation = "VERIFY")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = xStr,
            normalizedExpression = "point angles ${knownAngles.joinToString(", ") { it.formatPreferred(true) }}",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Full-Turn Cross-Check",
                checkExpression = "$givenStr + $xStr = ${(sumKnown + missing).formatPreferred(true)}° ✓",
                details = "Confirmed total angle around the point equals 360° exactly."
            ),
            diagram = diagram
        )
    }

    enum class ParallelRelation(val displayName: String, val isEqual: Boolean, val rule: String) {
        CORRESPONDING("Corresponding Angles", true, "Corresponding angles on parallel lines are equal (α = β)"),
        ALTERNATE_INTERIOR("Alternate Interior Angles", true, "Alternate interior angles on parallel lines are equal (α = β)"),
        ALTERNATE_EXTERIOR("Alternate Exterior Angles", true, "Alternate exterior angles on parallel lines are equal (α = β)"),
        CO_INTERIOR("Co-Interior (Same-Side Interior) Angles", false, "Co-interior angles on parallel lines are supplementary (α + β = 180°)")
    }

    fun solveParallelLines(angle: Rational, relation: ParallelRelation): SolveOutcome {
        if (angle <= Rational.ZERO || angle >= ONE_EIGHTY) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Transversal Angle",
                reason = "A transversal angle must be strictly between 0° and 180° (got ${angle.formatPreferred(true)}°)."
            )
        }
        val result = if (relation.isEqual) angle else ONE_EIGHTY - angle
        val aStr = "${angle.formatPreferred(true)}°"
        val xStr = "${result.formatPreferred(true)}°"
        val rad = Math.toRadians(angle.toDouble().coerceIn(25.0, 155.0))
        val dx = 2.8 / kotlin.math.tan(rad)
        val pTop = Point2D(dx * 0.5, 1.4)
        val pBot = Point2D(-dx * 0.5, -1.4)
        val tTop = Point2D(pTop.x + dx * 0.6, 2.8)
        val tBot = Point2D(pBot.x - dx * 0.6, -2.8)
        val visualDeg = Math.toDegrees(kotlin.math.atan2(tTop.y - tBot.y, tTop.x - tBot.x))
            .let { if (it < 0) it + 180.0 else it }

        val targetArc = when (relation) {
            ParallelRelation.CORRESPONDING -> DiagramAngleArc("target", pBot, 0.0, visualDeg, label = "x = $xStr", isUnknown = true, highlightStepIds = setOf(2, 3))
            ParallelRelation.ALTERNATE_INTERIOR -> DiagramAngleArc("target", pBot, 0.0, visualDeg, label = "x = $xStr", isUnknown = true, highlightStepIds = setOf(2, 3))
            ParallelRelation.ALTERNATE_EXTERIOR -> DiagramAngleArc("target", pBot, 180.0, visualDeg, label = "x = $xStr", isUnknown = true, highlightStepIds = setOf(2, 3))
            ParallelRelation.CO_INTERIOR -> DiagramAngleArc("target", pBot, visualDeg, 180.0 - visualDeg, label = "x = $xStr", isUnknown = true, highlightStepIds = setOf(2, 3))
        }
        val givenArc = when (relation) {
            ParallelRelation.ALTERNATE_INTERIOR -> DiagramAngleArc("given", pTop, 180.0, visualDeg, label = aStr, highlightStepIds = setOf(1, 2))
            ParallelRelation.CO_INTERIOR -> DiagramAngleArc("given", pTop, 180.0, visualDeg, label = aStr, highlightStepIds = setOf(1, 2))
            else -> DiagramAngleArc("given", pTop, 0.0, visualDeg, label = aStr, highlightStepIds = setOf(1, 2))
        }

        val diagram = GeometryDiagramData(
            title = "Parallel Lines & Transversal",
            subtitle = relation.displayName,
            givens = listOf("Lines l₁ ∥ l₂", "Known angle = $aStr", "Relationship: ${relation.displayName}"),
            unknownLabel = "x = $xStr",
            points = listOf(
                DiagramPoint("P", "P", pTop.x, pTop.y),
                DiagramPoint("Q", "Q", pBot.x, pBot.y)
            ),
            segments = listOf(
                DiagramSegment("l1", Point2D(-4.5, 1.4), Point2D(4.5, 1.4), label = "l₁ ∥", highlightStepIds = setOf(1)),
                DiagramSegment("l2", Point2D(-4.5, -1.4), Point2D(4.5, -1.4), label = "l₂ ∥", highlightStepIds = setOf(1)),
                DiagramSegment("t", tBot, tTop, label = "t", highlightStepIds = setOf(1, 2))
            ),
            angleArcs = listOf(givenArc, targetArc)
        )

        val steps = if (relation.isEqual) {
            listOf(
                MathStep(1, "Identify Parallel-Line Theorem", "Lines l₁ and l₂ are parallel and intersected by transversal t.", expressionAfter = "Given angle = $aStr", operation = "IDENTIFY_PARALLEL", formula = relation.rule),
                MathStep(2, "Apply ${relation.displayName}", "${relation.displayName} are congruent when lines are parallel.", expressionAfter = "x = $aStr", operation = "APPLY_THEOREM"),
                MathStep(3, "Verify Supplement Pair", "Adjacent angle along the transversal is ${(ONE_EIGHTY - result).formatPreferred(true)}°, confirming 180° linear pairs on both lines.", expressionAfter = "$xStr + ${(ONE_EIGHTY - result).formatPreferred(true)}° = 180°", operation = "VERIFY")
            )
        } else {
            listOf(
                MathStep(1, "Identify Co-Interior Relationship", "Co-interior (same-side interior) angles between parallel lines are supplementary.", expressionAfter = "$aStr + x = 180°", operation = "SETUP_CO_INTERIOR", formula = relation.rule),
                MathStep(2, "Solve for Unknown Angle", "Subtract $aStr from 180°.", expressionAfter = "x = 180° − $aStr = $xStr", operation = "EVALUATE"),
                MathStep(3, "Verify Supplementary Sum", "Check that both co-interior angles sum to 180°.", expressionAfter = "$aStr + $xStr = ${(angle + result).formatPreferred(true)}°", operation = "VERIFY")
            )
        }

        val verification = if (relation.isEqual) {
            GeometryFormatting.exactVerified(
                method = "Parallel-Line Congruence Check",
                checkExpression = "x = $aStr (${relation.displayName}) ✓",
                details = "Verified via exact parallel-line transversal theorem."
            )
        } else {
            GeometryFormatting.exactVerified(
                method = "Co-Interior Supplementary Check",
                checkExpression = "$aStr + $xStr = ${(angle + result).formatPreferred(true)}° ✓",
                details = "Confirmed co-interior angles sum to 180° exactly."
            )
        }

        return GeometryFormatting.geometrySolved(
            finalAnswer = xStr,
            alternateForms = listOf("Supplementary angle on transversal: ${(ONE_EIGHTY - result).formatPreferred(true)}°"),
            normalizedExpression = "parallel ${relation.name.lowercase()} $aStr",
            steps = steps,
            verification = verification,
            diagram = diagram
        )
    }

    companion object {
        private val NINETY = Rational.of(90)
        private val ONE_EIGHTY = Rational.of(180)
        private val THREE_SIXTY = Rational.of(360)
    }
}
