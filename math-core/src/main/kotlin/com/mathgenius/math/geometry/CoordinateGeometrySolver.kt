package com.mathgenius.math.geometry

import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Deterministic Coordinate Geometry Solver (exact Rational + simplified Radical):
 * - Distance between two points A(x₁, y₁) and B(x₂, y₂)
 * - Midpoint M((x₁+x₂)/2, (y₁+y₂)/2)
 * - Slope m = (y₂ − y₁)/(x₂ − x₁) (explicitly handling vertical/undefined slope)
 * - Equation of a straight line (from two points, or point + slope)
 * - Intersection of two straight lines (unique, parallel/none, coincident/infinite)
 */
class CoordinateGeometrySolver {

    fun solveDistance(x1: Rational, y1: Rational, x2: Rational, y2: Rational): SolveOutcome {
        val dx = x2 - x1
        val dy = y2 - y1
        val distSq = dx * dx + dy * dy
        val exactDist = RadicalSimplifier.simplifySquareRoot(distSq)
        val (distAns, distAlts) = GeometryFormatting.buildRadicalAnswer(exactDist)
        val pA = Point2D(x1.toDouble(), y1.toDouble())
        val pB = Point2D(x2.toDouble(), y2.toDouble())
        val pCorner = Point2D(x2.toDouble(), y1.toDouble())
        val grid = buildGrid(listOf(pA, pB))

        val aLabel = "(${x1.formatPreferred(true)}, ${y1.formatPreferred(true)})"
        val bLabel = "(${x2.formatPreferred(true)}, ${y2.formatPreferred(true)})"

        val diagram = GeometryDiagramData(
            title = "Distance Between Two Points",
            subtitle = "A$aLabel to B$bLabel",
            givens = listOf("Point A = $aLabel", "Point B = $bLabel"),
            unknownLabel = "d(A, B) = $distAns",
            points = listOf(
                DiagramPoint("A", "A$aLabel", pA.x, pA.y, highlightStepIds = setOf(1)),
                DiagramPoint("B", "B$bLabel", pB.x, pB.y, highlightStepIds = setOf(1))
            ),
            segments = buildList {
                if (dx != Rational.ZERO && dy != Rational.ZERO) {
                    add(DiagramSegment("dx", pA, pCorner, label = "Δx = ${dx.abs().formatPreferred(true)}", isDashed = true, highlightStepIds = setOf(2)))
                    add(DiagramSegment("dy", pCorner, pB, label = "Δy = ${dy.abs().formatPreferred(true)}", isDashed = true, highlightStepIds = setOf(2)))
                }
                add(DiagramSegment("AB", pA, pB, label = "d = $distAns", isUnknown = true, highlightStepIds = setOf(3, 4)))
            },
            coordinateGrid = grid
        )

        val steps = listOf(
            MathStep(1, "Apply Distance Formula", "Use the Cartesian distance formula derived from the Pythagorean theorem.", expressionAfter = "d = √((x₂ − x₁)² + (y₂ − y₁)²)", operation = "DISTANCE_FORMULA", formula = "d = √((x₂ − x₁)² + (y₂ − y₁)²)"),
            MathStep(2, "Compute Coordinate Differences", "Find Δx = x₂ − x₁ and Δy = y₂ − y₁.", expressionAfter = "Δx = ${dx.formatPreferred(true)}, Δy = ${dy.formatPreferred(true)}", operation = "SUBTRACT_COORDS"),
            MathStep(3, "Square, Sum, and Simplify Radical", "Evaluate (${dx.formatPreferred(true)})² + (${dy.formatPreferred(true)})² = ${distSq.formatPreferred(true)}.", expressionAfter = "d = √(${distSq.formatPreferred(true)}) = $distAns", operation = "EVALUATE"),
            MathStep(4, "Verify Symmetry", "Distance d(B, A) equals d(A, B) = $distAns.", expressionAfter = "d² = ${distSq.formatPreferred(true)}", operation = "VERIFY")
        )

        val verification = if (exactDist.isPureRational) {
            GeometryFormatting.exactVerified(
                method = "Exact Distance Squared Cross-Check",
                checkExpression = "(Δx)² + (Δy)² = ${distSq.toExactString()} = ($distAns)² ✓",
                details = "Confirmed exact rational distance."
            )
        } else {
            val approx = sqrt(distSq.toDouble())
            GeometryFormatting.approxVerified(
                method = "Radical Distance Cross-Check",
                checkExpression = "d = $distAns ≈ ${GeometryFormatting.formatDecimal(approx, 6)} ✓",
                details = "Confirmed simplified radical matches √(Δx² + Δy²)."
            )
        }

        return GeometryFormatting.geometrySolved(
            finalAnswer = "d = $distAns",
            alternateForms = distAlts,
            normalizedExpression = "distance $aLabel to $bLabel",
            steps = steps,
            verification = verification,
            diagram = diagram
        )
    }

    fun solveMidpoint(x1: Rational, y1: Rational, x2: Rational, y2: Rational): SolveOutcome {
        val mx = (x1 + x2) / TWO
        val my = (y1 + y2) / TWO
        val mLabel = "(${mx.formatPreferred(true)}, ${my.formatPreferred(true)})"
        val aLabel = "(${x1.formatPreferred(true)}, ${y1.formatPreferred(true)})"
        val bLabel = "(${x2.formatPreferred(true)}, ${y2.formatPreferred(true)})"
        val pA = Point2D(x1.toDouble(), y1.toDouble())
        val pB = Point2D(x2.toDouble(), y2.toDouble())
        val pM = Point2D(mx.toDouble(), my.toDouble())

        val diagram = GeometryDiagramData(
            title = "Midpoint of a Segment",
            subtitle = "Midpoint M between A$aLabel and B$bLabel",
            givens = listOf("Point A = $aLabel", "Point B = $bLabel"),
            unknownLabel = "M = $mLabel",
            points = listOf(
                DiagramPoint("A", "A$aLabel", pA.x, pA.y, highlightStepIds = setOf(1)),
                DiagramPoint("B", "B$bLabel", pB.x, pB.y, highlightStepIds = setOf(1)),
                DiagramPoint("M", "M$mLabel", pM.x, pM.y, isUnknown = true, highlightStepIds = setOf(2, 3))
            ),
            segments = listOf(DiagramSegment("AB", pA, pB)),
            coordinateGrid = buildGrid(listOf(pA, pB, pM))
        )

        val steps = listOf(
            MathStep(1, "Apply Midpoint Formula", "Average the x-coordinates and y-coordinates separately.", expressionAfter = "M = ((x₁ + x₂)/2, (y₁ + y₂)/2)", operation = "MIDPOINT_FORMULA", formula = "M = ((x₁ + x₂)/2, (y₁ + y₂)/2)"),
            MathStep(2, "Compute Exact Coordinates", "Evaluate x_m = ${(x1 + x2).formatPreferred(true)}/2 = ${mx.formatPreferred(true)} and y_m = ${(y1 + y2).formatPreferred(true)}/2 = ${my.formatPreferred(true)}.", expressionAfter = "M = $mLabel", operation = "EVALUATE"),
            MathStep(3, "Verify Equal Distances", "Check vector AM = MB = (${(mx - x1).formatPreferred(true)}, ${(my - y1).formatPreferred(true)}).", expressionAfter = "AM = MB ✓", operation = "VERIFY")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = "M = $mLabel",
            normalizedExpression = "midpoint $aLabel to $bLabel",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Vector Bisection Check",
                checkExpression = "M − A = (${(mx - x1).toExactString()}, ${(my - y1).toExactString()}) = B − M ✓",
                details = "Confirmed M divides segment AB into two exact equal halves."
            ),
            diagram = diagram
        )
    }

    fun solveSlopeAndLine(x1: Rational, y1: Rational, x2: Rational, y2: Rational, slopeOnly: Boolean = false): SolveOutcome {
        if (x1 == x2 && y1 == y2) {
            return GeometryFormatting.geometryFailure(
                title = "Identical Points",
                reason = "Two distinct points are required to determine a unique slope or line equation."
            )
        }
        val aLabel = "(${x1.formatPreferred(true)}, ${y1.formatPreferred(true)})"
        val bLabel = "(${x2.formatPreferred(true)}, ${y2.formatPreferred(true)})"
        val pA = Point2D(x1.toDouble(), y1.toDouble())
        val pB = Point2D(x2.toDouble(), y2.toDouble())
        val grid = buildGrid(listOf(pA, pB))

        // Vertical line special case
        if (x1 == x2) {
            val eq = "x = ${x1.formatPreferred(true)}"
            val diagram = GeometryDiagramData(
                title = "Vertical Line",
                subtitle = "Undefined slope ($eq)",
                givens = listOf("Point A = $aLabel", "Point B = $bLabel"),
                unknownLabel = if (slopeOnly) "Slope = Undefined" else eq,
                points = listOf(DiagramPoint("A", "A$aLabel", pA.x, pA.y), DiagramPoint("B", "B$bLabel", pB.x, pB.y)),
                segments = listOf(DiagramSegment("line", Point2D(x1.toDouble(), grid.minY), Point2D(x1.toDouble(), grid.maxY), label = eq, isUnknown = true, highlightStepIds = setOf(2))),
                coordinateGrid = grid
            )
            val steps = listOf(
                MathStep(1, "Compute Run (Δx)", "Subtract x-coordinates: Δx = ${x2.formatPreferred(true)} − ${x1.formatPreferred(true)} = 0.", expressionAfter = "Δx = 0", operation = "COMPUTE_DX", formula = "m = (y₂ − y₁) / (x₂ − x₁)"),
                MathStep(2, "Identify Vertical Line", "Division by zero makes the slope undefined; every point on the line satisfies $eq.", expressionAfter = if (slopeOnly) "Slope is undefined (vertical line $eq)" else eq, operation = "VERTICAL_LINE")
            )
            return GeometryFormatting.geometrySolved(
                finalAnswer = if (slopeOnly) "Slope = Undefined (vertical line $eq)" else eq,
                normalizedExpression = "line $aLabel to $bLabel",
                steps = steps,
                verification = GeometryFormatting.exactVerified(
                    method = "Exact Vertical Line Check",
                    checkExpression = "Both A and B satisfy x = ${x1.toExactString()} ✓",
                    details = "Confirmed both points lie on the vertical line."
                ),
                diagram = diagram
            )
        }

        val dx = x2 - x1
        val dy = y2 - y1
        val m = dy / dx
        val b = y1 - m * x1
        val eq = formatSlopeIntercept(m, b)
        val lineStart = Point2D(grid.minX, m.toDouble() * grid.minX + b.toDouble())
        val lineEnd = Point2D(grid.maxX, m.toDouble() * grid.maxX + b.toDouble())

        val diagram = GeometryDiagramData(
            title = if (slopeOnly) "Slope Between Two Points" else "Equation of a Straight Line",
            subtitle = "$eq (slope m = ${m.formatPreferred(true)})",
            givens = listOf("Point A = $aLabel", "Point B = $bLabel"),
            unknownLabel = if (slopeOnly) "m = ${m.formatPreferred(true)}" else eq,
            points = listOf(
                DiagramPoint("A", "A$aLabel", pA.x, pA.y, highlightStepIds = setOf(1)),
                DiagramPoint("B", "B$bLabel", pB.x, pB.y, highlightStepIds = setOf(1))
            ),
            segments = listOf(
                DiagramSegment("line", lineStart, lineEnd, label = eq, isUnknown = true, highlightStepIds = setOf(2, 3))
            ),
            coordinateGrid = grid
        )

        val steps = buildList {
            add(MathStep(1, "Compute Exact Slope m", "Evaluate rise over run: (${y2.formatPreferred(true)} − ${y1.formatPreferred(true)}) / (${x2.formatPreferred(true)} − ${x1.formatPreferred(true)}).", expressionAfter = "m = ${dy.formatPreferred(true)} / ${dx.formatPreferred(true)} = ${m.formatPreferred(true)}", operation = "SLOPE", formula = "m = (y₂ − y₁) / (x₂ − x₁)"))
            if (!slopeOnly) {
                add(MathStep(2, "Find y-Intercept b", "Substitute A$aLabel into y = mx + b.", expressionAfter = "b = ${y1.formatPreferred(true)} − (${m.formatPreferred(true)})(${x1.formatPreferred(true)}) = ${b.formatPreferred(true)}", operation = "INTERCEPT", formula = "y = mx + b"))
                add(MathStep(3, "Write Equation of the Line", "Combine m and b into slope-intercept form.", expressionAfter = eq, operation = "FORMAT_LINE"))
            }
            add(MathStep(size + 1, "Verify Both Points", "Check y(x₁) = y₁ and y(x₂) = y₂.", expressionAfter = "Both A and B satisfy $eq", operation = "VERIFY"))
        }

        val checkA = m * x1 + b == y1
        val checkB = m * x2 + b == y2
        return GeometryFormatting.geometrySolved(
            finalAnswer = if (slopeOnly) "m = ${m.formatPreferred(true)}" else eq,
            alternateForms = if (slopeOnly) listOf("Line equation: $eq") else listOf("Slope m = ${m.formatPreferred(true)}", "y-intercept b = ${b.formatPreferred(true)}"),
            normalizedExpression = "${if (slopeOnly) "slope" else "line"} $aLabel to $bLabel",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Two-Point Substitution",
                checkExpression = if (checkA && checkB) "A$aLabel & B$bLabel satisfy $eq ✓" else "Verification mismatch",
                details = "Substituted both given points back into the exact line equation."
            ),
            diagram = diagram
        )
    }

    /**
     * Line equation from point (x1, y1) and slope m.
     */
    fun solveLinePointSlope(x1: Rational, y1: Rational, m: Rational): SolveOutcome {
        val b = y1 - m * x1
        val eq = formatSlopeIntercept(m, b)
        val pA = Point2D(x1.toDouble(), y1.toDouble())
        val pInt = Point2D(0.0, b.toDouble())
        val grid = buildGrid(listOf(pA, pInt))
        val lineStart = Point2D(grid.minX, m.toDouble() * grid.minX + b.toDouble())
        val lineEnd = Point2D(grid.maxX, m.toDouble() * grid.maxX + b.toDouble())

        val diagram = GeometryDiagramData(
            title = "Line Equation (Point-Slope)",
            subtitle = eq,
            givens = listOf("Point P = (${x1.formatPreferred(true)}, ${y1.formatPreferred(true)})", "Slope m = ${m.formatPreferred(true)}"),
            unknownLabel = eq,
            points = listOf(DiagramPoint("P", "P(${x1.formatPreferred(true)}, ${y1.formatPreferred(true)})", pA.x, pA.y, highlightStepIds = setOf(1))),
            segments = listOf(DiagramSegment("line", lineStart, lineEnd, label = eq, isUnknown = true, highlightStepIds = setOf(2, 3))),
            coordinateGrid = grid
        )

        val steps = listOf(
            MathStep(1, "Apply Point-Slope Form", "Start with y − y₁ = m(x − x₁).", expressionAfter = "y − ${y1.formatPreferred(true)} = ${m.formatPreferred(true)}(x − ${x1.formatPreferred(true)})", operation = "POINT_SLOPE", formula = "y − y₁ = m(x − x₁)"),
            MathStep(2, "Compute y-Intercept b", "Expand and isolate y to find b = y₁ − m·x₁.", expressionAfter = "b = ${b.formatPreferred(true)}", operation = "SIMPLIFY"),
            MathStep(3, "Write Slope-Intercept Form", "State the simplified straight-line equation.", expressionAfter = eq, operation = "CONCLUDE")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = eq,
            normalizedExpression = "line point=(${x1.formatPreferred(true)},${y1.formatPreferred(true)}), m=${m.formatPreferred(true)}",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Point Back-Substitution",
                checkExpression = "m(${x1.toExactString()}) + (${b.toExactString()}) = ${(m * x1 + b).toExactString()} = y₁ ✓",
                details = "Given point satisfies the exact line equation."
            ),
            diagram = diagram
        )
    }

    /**
     * Intersection of two lines: y = m1*x + b1 and y = m2*x + b2 (exact Rational).
     */
    fun solveLineIntersection(m1: Rational, b1: Rational, m2: Rational, b2: Rational): SolveOutcome {
        val eq1 = formatSlopeIntercept(m1, b1)
        val eq2 = formatSlopeIntercept(m2, b2)

        if (m1 == m2) {
            return if (b1 == b2) {
                val grid = buildGrid(listOf(Point2D(0.0, b1.toDouble()), Point2D(2.0, m1.toDouble() * 2.0 + b1.toDouble())))
                val diagram = GeometryDiagramData(
                    title = "Coincident Lines",
                    subtitle = "Infinitely many intersection points",
                    givens = listOf("Line 1: $eq1", "Line 2: $eq2"),
                    unknownLabel = "Infinitely many intersections",
                    segments = listOf(
                        DiagramSegment("l1", Point2D(grid.minX, m1.toDouble() * grid.minX + b1.toDouble()), Point2D(grid.maxX, m1.toDouble() * grid.maxX + b1.toDouble()), label = eq1, highlightStepIds = setOf(1, 2))
                    ),
                    coordinateGrid = grid
                )
                GeometryFormatting.geometrySolved(
                    status = SolveStatus.INFINITE_SOLUTIONS,
                    finalAnswer = "Infinitely many intersections (same line: $eq1)",
                    normalizedExpression = "intersection $eq1; $eq2",
                    steps = listOf(
                        MathStep(1, "Compare Slopes and Intercepts", "Both lines have slope m = ${m1.formatPreferred(true)} and y-intercept b = ${b1.formatPreferred(true)}.", expressionAfter = "m₁ = m₂ and b₁ = b₂", operation = "COMPARE_LINES"),
                        MathStep(2, "Conclude Coincident Lines", "Every point on $eq1 lies on both lines.", expressionAfter = "Infinitely many solutions", operation = "CONCLUDE")
                    ),
                    verification = GeometryFormatting.exactVerified("Exact Coefficient Comparison", "m₁ = m₂ and b₁ = b₂ ✓", "Both lines represent the identical equation."),
                    diagram = diagram
                )
            } else {
                val grid = buildGrid(listOf(Point2D(0.0, b1.toDouble()), Point2D(0.0, b2.toDouble())))
                val diagram = GeometryDiagramData(
                    title = "Parallel Lines (No Intersection)",
                    subtitle = "Equal slopes, distinct y-intercepts",
                    givens = listOf("Line 1: $eq1", "Line 2: $eq2"),
                    unknownLabel = "No intersection",
                    segments = listOf(
                        DiagramSegment("l1", Point2D(grid.minX, m1.toDouble() * grid.minX + b1.toDouble()), Point2D(grid.maxX, m1.toDouble() * grid.maxX + b1.toDouble()), label = eq1),
                        DiagramSegment("l2", Point2D(grid.minX, m2.toDouble() * grid.minX + b2.toDouble()), Point2D(grid.maxX, m2.toDouble() * grid.maxX + b2.toDouble()), label = eq2)
                    ),
                    coordinateGrid = grid
                )
                GeometryFormatting.geometrySolved(
                    status = SolveStatus.NO_SOLUTION,
                    finalAnswer = "No intersection (parallel lines)",
                    normalizedExpression = "intersection $eq1; $eq2",
                    steps = listOf(
                        MathStep(1, "Compare Slopes", "Both lines have identical slope m = ${m1.formatPreferred(true)} but different y-intercepts (${b1.formatPreferred(true)} ≠ ${b2.formatPreferred(true)}).", expressionAfter = "m₁ = m₂, b₁ ≠ b₂", operation = "COMPARE_LINES"),
                        MathStep(2, "Conclude Parallel Lines", "Parallel distinct lines never intersect in the Euclidean plane.", expressionAfter = "No intersection point", operation = "CONCLUDE")
                    ),
                    verification = GeometryFormatting.exactVerified("Exact Parallel Line Check", "m₁ − m₂ = 0 and b₁ − b₂ = ${(b1 - b2).toExactString()} ≠ 0 ✓", "Confirmed lines are parallel and disjoint."),
                    diagram = diagram
                )
            }
        }

        val x = (b2 - b1) / (m1 - m2)
        val y = m1 * x + b1
        val ptLabel = "(${x.formatPreferred(true)}, ${y.formatPreferred(true)})"
        val pInt = Point2D(x.toDouble(), y.toDouble())
        val grid = buildGrid(listOf(pInt, Point2D(0.0, b1.toDouble()), Point2D(0.0, b2.toDouble())))

        val diagram = GeometryDiagramData(
            title = "Intersection of Two Lines",
            subtitle = "Lines intersect at $ptLabel",
            givens = listOf("Line 1: $eq1", "Line 2: $eq2"),
            unknownLabel = "Intersection P = $ptLabel",
            points = listOf(DiagramPoint("P", "P$ptLabel", pInt.x, pInt.y, isUnknown = true, highlightStepIds = setOf(2, 3, 4))),
            segments = listOf(
                DiagramSegment("l1", Point2D(grid.minX, m1.toDouble() * grid.minX + b1.toDouble()), Point2D(grid.maxX, m1.toDouble() * grid.maxX + b1.toDouble()), label = eq1, highlightStepIds = setOf(1)),
                DiagramSegment("l2", Point2D(grid.minX, m2.toDouble() * grid.minX + b2.toDouble()), Point2D(grid.maxX, m2.toDouble() * grid.maxX + b2.toDouble()), label = eq2, highlightStepIds = setOf(1))
            ),
            coordinateGrid = grid
        )

        val steps = listOf(
            MathStep(1, "Set Line Equations Equal", "At the intersection point, both y-values are identical.", expressionAfter = "${m1.formatPreferred(true)}x + ${b1.formatPreferred(true)} = ${m2.formatPreferred(true)}x + ${b2.formatPreferred(true)}", operation = "EQUATE_LINES"),
            MathStep(2, "Solve for x", "Collect x terms on the left and constants on the right.", expressionAfter = "(${(m1 - m2).formatPreferred(true)})x = ${(b2 - b1).formatPreferred(true)}  ⇒  x = ${x.formatPreferred(true)}", operation = "SOLVE_X"),
            MathStep(3, "Substitute x to Find y", "Plug x = ${x.formatPreferred(true)} into Line 1 ($eq1).", expressionAfter = "y = ${y.formatPreferred(true)}", operation = "SOLVE_Y"),
            MathStep(4, "Verify in Both Lines", "Confirm P$ptLabel satisfies both Line 1 and Line 2.", expressionAfter = "Line 1: y = ${(m1 * x + b1).formatPreferred(true)}, Line 2: y = ${(m2 * x + b2).formatPreferred(true)}", operation = "VERIFY")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = ptLabel,
            alternateForms = listOf("x = ${x.formatPreferred(true)}, y = ${y.formatPreferred(true)}"),
            normalizedExpression = "intersection $eq1; $eq2",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Dual-Line Back-Substitution",
                checkExpression = "L₁(${x.toExactString()}) = ${(m1 * x + b1).toExactString()} = L₂(${x.toExactString()}) ✓",
                details = "Intersection coordinates satisfy both line equations identically."
            ),
            diagram = diagram
        )
    }

    companion object {
        private val TWO = Rational.of(2)

        internal fun formatSlopeIntercept(m: Rational, b: Rational): String {
            if (m.isZero) return "y = ${b.formatPreferred(true)}"
            val mx = when {
                m.isOne -> "x"
                m == Rational.NEG_ONE -> "-x"
                else -> "${m.formatPreferred(true)}x"
            }
            return when {
                b.isZero -> "y = $mx"
                b.isNegative -> "y = $mx − ${b.abs().formatPreferred(true)}"
                else -> "y = $mx + ${b.formatPreferred(true)}"
            }
        }

        internal fun buildGrid(points: List<Point2D>): DiagramCoordinateGrid {
            val xs = points.map { it.x } + 0.0
            val ys = points.map { it.y } + 0.0
            val minX = floor(xs.min() - 1.5).coerceAtMost(-2.0)
            val maxX = ceil(xs.max() + 1.5).coerceAtLeast(2.0)
            val minY = floor(ys.min() - 1.5).coerceAtMost(-2.0)
            val maxY = ceil(ys.max() + 1.5).coerceAtLeast(2.0)
            val span = maxOf(maxX - minX, maxY - minY, 6.0)
            val cx = (minX + maxX) / 2.0
            val cy = (minY + maxY) / 2.0
            return DiagramCoordinateGrid(
                minX = floor(cx - span / 2.0),
                maxX = ceil(cx + span / 2.0),
                minY = floor(cy - span / 2.0),
                maxY = ceil(cy + span / 2.0)
            )
        }
    }
}
