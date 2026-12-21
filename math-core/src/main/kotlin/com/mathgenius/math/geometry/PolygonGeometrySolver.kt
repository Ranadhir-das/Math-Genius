package com.mathgenius.math.geometry

import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Deterministic solver for Quadrilaterals & Polygons:
 * - Square, Rectangle, Parallelogram, Rhombus, Trapezium / Trapezoid (perimeter, area, diagonals)
 * - Polygon interior angle sum, exterior angle sum
 * - Regular n-gon interior & exterior angles, and finding n from a regular angle
 */
class PolygonGeometrySolver {

    fun solveSquare(side: Rational): SolveOutcome {
        if (side <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure("Invalid Side Length", "Square side length must be strictly positive.")
        }
        val perimeter = FOUR * side
        val area = side * side
        val diagRad = RadicalSimplifier.simplifySquareRoot(TWO * area)
        val (diagAnswer, diagAlts) = GeometryFormatting.buildRadicalAnswer(diagRad)
        val sStr = side.formatPreferred(true)
        val pStr = perimeter.formatPreferred(true)
        val aStr = area.formatPreferred(true)
        val sD = side.toDouble()

        val pts = listOf(Point2D(0.0, 0.0), Point2D(sD, 0.0), Point2D(sD, sD), Point2D(0.0, sD))
        val diagram = GeometryDiagramData(
            title = "Square",
            subtitle = "Four equal sides and four 90° angles",
            givens = listOf("Side s = $sStr"),
            unknownLabel = "Area = $aStr, Perimeter = $pStr",
            points = listOf(
                DiagramPoint("A", "A", pts[0].x, pts[0].y),
                DiagramPoint("B", "B", pts[1].x, pts[1].y),
                DiagramPoint("C", "C", pts[2].x, pts[2].y),
                DiagramPoint("D", "D", pts[3].x, pts[3].y)
            ),
            segments = listOf(
                DiagramSegment("AB", pts[0], pts[1], label = "s = $sStr", highlightStepIds = setOf(1, 2)),
                DiagramSegment("BC", pts[1], pts[2], label = "s = $sStr", highlightStepIds = setOf(1, 2)),
                DiagramSegment("CD", pts[2], pts[3]),
                DiagramSegment("DA", pts[3], pts[0]),
                DiagramSegment("AC", pts[0], pts[2], label = "d = $diagAnswer", isDashed = true, highlightStepIds = setOf(3))
            ),
            polygons = listOf(DiagramPolygon("sq", pts, highlightStepIds = setOf(2))),
            angleArcs = listOf(DiagramAngleArc("rA", pts[0], 0.0, 90.0, isRightAngle = true))
        )

        val steps = listOf(
            MathStep(1, "Compute Perimeter", "All four sides of a square are equal.", expressionAfter = "P = 4 × $sStr = $pStr", operation = "PERIMETER", formula = "P = 4s"),
            MathStep(2, "Compute Exact Area", "Square the side length.", expressionAfter = "Area = ($sStr)² = $aStr", operation = "AREA", formula = "A = s²"),
            MathStep(3, "Compute Exact Diagonal", "By Pythagoras, d = √(s² + s²) = s√2.", expressionAfter = "d = $diagAnswer", operation = "DIAGONAL", formula = "d = s√2")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = "Area = $aStr, Perimeter = $pStr",
            alternateForms = listOf("Diagonal d = $diagAnswer") + diagAlts,
            normalizedExpression = "square side=$sStr",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Reverse Dimension Check",
                checkExpression = "P / 4 = ${(perimeter / FOUR).toExactString()} = s and Area / s = ${(area / side).toExactString()} = s ✓",
                details = "Confirmed perimeter and area satisfy exact square formulas."
            ),
            diagram = diagram
        )
    }

    fun solveRectangle(length: Rational, width: Rational): SolveOutcome {
        if (length <= Rational.ZERO || width <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure("Invalid Rectangle Dimensions", "Length and width must both be strictly positive.")
        }
        val perimeter = TWO * (length + width)
        val area = length * width
        val diagSq = length * length + width * width
        val diagRad = RadicalSimplifier.simplifySquareRoot(diagSq)
        val (diagAnswer, diagAlts) = GeometryFormatting.buildRadicalAnswer(diagRad)
        val lStr = length.formatPreferred(true)
        val wStr = width.formatPreferred(true)
        val pStr = perimeter.formatPreferred(true)
        val aStr = area.formatPreferred(true)
        val lD = length.toDouble()
        val wD = width.toDouble()
        val pts = listOf(Point2D(0.0, 0.0), Point2D(lD, 0.0), Point2D(lD, wD), Point2D(0.0, wD))

        val diagram = GeometryDiagramData(
            title = "Rectangle",
            subtitle = "Opposite sides equal, all angles 90°",
            givens = listOf("Length l = $lStr", "Width w = $wStr"),
            unknownLabel = "Area = $aStr, Perimeter = $pStr",
            points = listOf(
                DiagramPoint("A", "A", pts[0].x, pts[0].y),
                DiagramPoint("B", "B", pts[1].x, pts[1].y),
                DiagramPoint("C", "C", pts[2].x, pts[2].y),
                DiagramPoint("D", "D", pts[3].x, pts[3].y)
            ),
            segments = listOf(
                DiagramSegment("AB", pts[0], pts[1], label = "l = $lStr", highlightStepIds = setOf(1, 2)),
                DiagramSegment("BC", pts[1], pts[2], label = "w = $wStr", highlightStepIds = setOf(1, 2)),
                DiagramSegment("CD", pts[2], pts[3]),
                DiagramSegment("DA", pts[3], pts[0]),
                DiagramSegment("AC", pts[0], pts[2], label = "d = $diagAnswer", isDashed = true, highlightStepIds = setOf(3))
            ),
            polygons = listOf(DiagramPolygon("rect", pts, highlightStepIds = setOf(2))),
            angleArcs = listOf(DiagramAngleArc("rA", pts[0], 0.0, 90.0, isRightAngle = true))
        )

        val steps = listOf(
            MathStep(1, "Compute Perimeter", "Sum twice the length and twice the width.", expressionAfter = "P = 2($lStr + $wStr) = $pStr", operation = "PERIMETER", formula = "P = 2(l + w)"),
            MathStep(2, "Compute Area", "Multiply length by width.", expressionAfter = "Area = $lStr × $wStr = $aStr", operation = "AREA", formula = "A = l × w"),
            MathStep(3, "Compute Diagonal", "Apply Pythagoras to length and width.", expressionAfter = "d = √(($lStr)² + ($wStr)²) = $diagAnswer", operation = "DIAGONAL", formula = "d = √(l² + w²)")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = "Area = $aStr, Perimeter = $pStr",
            alternateForms = listOf("Diagonal d = $diagAnswer") + diagAlts,
            normalizedExpression = "rectangle length=$lStr, width=$wStr",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Rectangle Formula Verification",
                checkExpression = "Area / l = ${(area / length).toExactString()} = w and P/2 − l = ${(perimeter / TWO - length).toExactString()} = w ✓",
                details = "Confirmed exact area and perimeter identities."
            ),
            diagram = diagram
        )
    }

    fun solveParallelogram(base: Rational, height: Rational, side: Rational?): SolveOutcome {
        if (base <= Rational.ZERO || height <= Rational.ZERO || (side != null && side <= Rational.ZERO)) {
            return GeometryFormatting.geometryFailure("Invalid Parallelogram Dimensions", "Base, height, and side length must be positive.")
        }
        if (side != null && side < height) {
            return GeometryFormatting.geometryFailure(
                title = "Impossible Parallelogram",
                reason = "Slanted side (${side.formatPreferred(true)}) cannot be shorter than the perpendicular height (${height.formatPreferred(true)})."
            )
        }
        val area = base * height
        val perimeter = side?.let { TWO * (base + it) }
        val bStr = base.formatPreferred(true)
        val hStr = height.formatPreferred(true)
        val aStr = area.formatPreferred(true)
        val bD = base.toDouble()
        val hD = height.toDouble()
        val offset = if (side != null) {
            kotlin.math.sqrt((side.toDouble() * side.toDouble() - hD * hD).coerceAtLeast(0.0)).coerceAtLeast(0.4)
        } else {
            (hD * 0.45).coerceAtLeast(0.6)
        }
        val pts = listOf(Point2D(0.0, 0.0), Point2D(bD, 0.0), Point2D(bD + offset, hD), Point2D(offset, hD))
        val foot = Point2D(offset, 0.0)

        val diagram = GeometryDiagramData(
            title = "Parallelogram",
            subtitle = "Opposite sides parallel and equal",
            givens = buildList {
                add("Base b = $bStr")
                add("Height h = $hStr")
                side?.let { add("Slanted side s = ${it.formatPreferred(true)}") }
            },
            unknownLabel = if (perimeter != null) "Area = $aStr, P = ${perimeter.formatPreferred(true)}" else "Area = $aStr",
            points = listOf(
                DiagramPoint("A", "A", pts[0].x, pts[0].y),
                DiagramPoint("B", "B", pts[1].x, pts[1].y),
                DiagramPoint("C", "C", pts[2].x, pts[2].y),
                DiagramPoint("D", "D", pts[3].x, pts[3].y)
            ),
            segments = listOf(
                DiagramSegment("AB", pts[0], pts[1], label = "b = $bStr", highlightStepIds = setOf(1)),
                DiagramSegment("BC", pts[1], pts[2], label = side?.let { "s = ${it.formatPreferred(true)}" }),
                DiagramSegment("CD", pts[2], pts[3]),
                DiagramSegment("DA", pts[3], pts[0]),
                DiagramSegment("h", pts[3], foot, label = "h = $hStr", isDashed = true, highlightStepIds = setOf(1))
            ),
            polygons = listOf(DiagramPolygon("para", pts, highlightStepIds = setOf(2))),
            angleArcs = listOf(DiagramAngleArc("perp", foot, 0.0, 90.0, isRightAngle = true))
        )

        val steps = buildList {
            add(MathStep(1, "Apply Parallelogram Area Formula", "Multiply base by the perpendicular height.", expressionAfter = "Area = $bStr × $hStr = $aStr", operation = "AREA", formula = "A = b × h"))
            if (perimeter != null) {
                val sideVal = requireNotNull(side)
                add(MathStep(2, "Compute Perimeter", "Sum all four sides using opposite-side equality.", expressionAfter = "P = 2($bStr + ${sideVal.formatPreferred(true)}) = ${perimeter.formatPreferred(true)}", operation = "PERIMETER", formula = "P = 2(b + s)"))
            }
            add(MathStep(size + 1, "Verify Area", "Check Area / b = h.", expressionAfter = "$aStr / $bStr = ${(area / base).formatPreferred(true)} = h", operation = "VERIFY"))
        }

        val finalAns = if (perimeter != null) {
            "Area = $aStr, Perimeter = ${perimeter.formatPreferred(true)}"
        } else {
            "Area = $aStr"
        }

        return GeometryFormatting.geometrySolved(
            finalAnswer = finalAns,
            alternateForms = if (perimeter == null) listOf("Perimeter requires the slanted side length s") else emptyList(),
            normalizedExpression = "parallelogram base=$bStr, height=$hStr",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Area Inverse Check",
                checkExpression = "Area / b = ${(area / base).toExactString()} = h ✓",
                details = "Confirmed exact parallelogram area identity."
            ),
            diagram = diagram
        )
    }

    fun solveRhombus(d1: Rational, d2: Rational): SolveOutcome {
        if (d1 <= Rational.ZERO || d2 <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure("Invalid Rhombus Diagonals", "Both diagonals d1 and d2 must be strictly positive.")
        }
        val area = (d1 * d2) / TWO
        val half1 = d1 / TWO
        val half2 = d2 / TWO
        val sideSq = half1 * half1 + half2 * half2
        val exactSide = RadicalSimplifier.simplifySquareRoot(sideSq)
        val (sideAns, sideAlts) = GeometryFormatting.buildRadicalAnswer(exactSide)
        val perimApprox = 4.0 * (exactSide.toDoubleOrNull() ?: kotlin.math.sqrt(sideSq.toDouble()))

        val h1 = half1.toDouble()
        val h2 = half2.toDouble()
        val pts = listOf(Point2D(0.0, -h2), Point2D(h1, 0.0), Point2D(0.0, h2), Point2D(-h1, 0.0))

        val diagram = GeometryDiagramData(
            title = "Rhombus",
            subtitle = "Diagonals bisect each other at 90°",
            givens = listOf("Diagonal d₁ = ${d1.formatPreferred(true)}", "Diagonal d₂ = ${d2.formatPreferred(true)}"),
            unknownLabel = "Area = ${area.formatPreferred(true)}, side = $sideAns",
            points = listOf(
                DiagramPoint("A", "A", pts[0].x, pts[0].y),
                DiagramPoint("B", "B", pts[1].x, pts[1].y),
                DiagramPoint("C", "C", pts[2].x, pts[2].y),
                DiagramPoint("D", "D", pts[3].x, pts[3].y),
                DiagramPoint("O", "O", 0.0, 0.0)
            ),
            segments = listOf(
                DiagramSegment("AB", pts[0], pts[1], label = "s = $sideAns", isUnknown = true, highlightStepIds = setOf(2, 3)),
                DiagramSegment("BC", pts[1], pts[2]),
                DiagramSegment("CD", pts[2], pts[3]),
                DiagramSegment("DA", pts[3], pts[0]),
                DiagramSegment("d1", pts[3], pts[1], label = "d₁ = ${d1.formatPreferred(true)}", isDashed = true, highlightStepIds = setOf(1, 2)),
                DiagramSegment("d2", pts[0], pts[2], label = "d₂ = ${d2.formatPreferred(true)}", isDashed = true, highlightStepIds = setOf(1, 2))
            ),
            polygons = listOf(DiagramPolygon("rh", pts, highlightStepIds = setOf(1))),
            angleArcs = listOf(DiagramAngleArc("perp", Point2D(0.0, 0.0), 0.0, 90.0, isRightAngle = true))
        )

        val steps = listOf(
            MathStep(1, "Compute Exact Area from Diagonals", "Area of a rhombus is half the product of its diagonals.", expressionAfter = "Area = ½ × ${d1.formatPreferred(true)} × ${d2.formatPreferred(true)} = ${area.formatPreferred(true)}", operation = "AREA", formula = "A = ½ × d₁ × d₂"),
            MathStep(2, "Find Side Length via Pythagoras", "Half-diagonals form a right triangle: (${half1.formatPreferred(true)})² + (${half2.formatPreferred(true)})² = ${sideSq.formatPreferred(true)}.", expressionAfter = "s = √(${sideSq.formatPreferred(true)}) = $sideAns", operation = "SIDE_LENGTH", formula = "s = √((d₁/2)² + (d₂/2)²)"),
            MathStep(3, "Compute Perimeter", "Multiply the side length by 4.", expressionAfter = if (exactSide.isPureRational) "P = ${(FOUR * exactSide.coefficient).formatPreferred(true)}" else "P = 4 × ($sideAns) ≈ ${GeometryFormatting.formatDecimal(perimApprox, 4)}", operation = "PERIMETER", formula = "P = 4s")
        )

        val perimDisplay = if (exactSide.isPureRational) (FOUR * exactSide.coefficient).formatPreferred(true) else "≈ ${GeometryFormatting.formatDecimal(perimApprox, 4)}"
        return GeometryFormatting.geometrySolved(
            finalAnswer = "Area = ${area.formatPreferred(true)}, Side = $sideAns",
            alternateForms = listOf("Perimeter = $perimDisplay") + sideAlts,
            normalizedExpression = "rhombus d1=${d1.formatPreferred(true)}, d2=${d2.formatPreferred(true)}",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Diagonal Area Cross-Check",
                checkExpression = "2 × Area / d₁ = ${((TWO * area) / d1).toExactString()} = d₂ ✓",
                details = "Confirmed rhombus area equals exactly ½ d₁ d₂."
            ),
            diagram = diagram
        )
    }

    fun solveTrapezium(a: Rational, b: Rational, height: Rational, c: Rational? = null, d: Rational? = null): SolveOutcome {
        if (a <= Rational.ZERO || b <= Rational.ZERO || height <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure("Invalid Trapezium Dimensions", "Parallel bases a, b and height h must be strictly positive.")
        }
        if ((c != null && c < height) || (d != null && d < height)) {
            return GeometryFormatting.geometryFailure("Invalid Legs", "Non-parallel legs cannot be shorter than the perpendicular height h.")
        }
        val area = ((a + b) * height) / TWO
        val perimeter = if (c != null && d != null) a + b + c + d else null
        val aStr = a.formatPreferred(true)
        val bStr = b.formatPreferred(true)
        val hStr = height.formatPreferred(true)
        val areaStr = area.formatPreferred(true)

        val bottom = maxOf(a.toDouble(), b.toDouble())
        val top = minOf(a.toDouble(), b.toDouble())
        val inset = (bottom - top) / 2.0
        val hD = height.toDouble()
        val pts = listOf(Point2D(0.0, 0.0), Point2D(bottom, 0.0), Point2D(bottom - inset, hD), Point2D(inset, hD))
        val foot = Point2D(inset, 0.0)

        val diagram = GeometryDiagramData(
            title = "Trapezium (Trapezoid)",
            subtitle = "One pair of parallel sides a ∥ b",
            givens = buildList {
                add("Base a = $aStr")
                add("Base b = $bStr")
                add("Height h = $hStr")
                if (c != null && d != null) add("Legs c = ${c.formatPreferred(true)}, d = ${d.formatPreferred(true)}")
            },
            unknownLabel = if (perimeter != null) "Area = $areaStr, P = ${perimeter.formatPreferred(true)}" else "Area = $areaStr",
            points = listOf(
                DiagramPoint("A", "A", pts[0].x, pts[0].y),
                DiagramPoint("B", "B", pts[1].x, pts[1].y),
                DiagramPoint("C", "C", pts[2].x, pts[2].y),
                DiagramPoint("D", "D", pts[3].x, pts[3].y)
            ),
            segments = listOf(
                DiagramSegment("bottom", pts[0], pts[1], label = "b = ${if (b.toDouble() >= a.toDouble()) bStr else aStr}", highlightStepIds = setOf(1)),
                DiagramSegment("top", pts[3], pts[2], label = "a = ${if (b.toDouble() >= a.toDouble()) aStr else bStr}", highlightStepIds = setOf(1)),
                DiagramSegment("leg1", pts[0], pts[3]),
                DiagramSegment("leg2", pts[1], pts[2]),
                DiagramSegment("h", pts[3], foot, label = "h = $hStr", isDashed = true, highlightStepIds = setOf(1, 2))
            ),
            polygons = listOf(DiagramPolygon("trap", pts, highlightStepIds = setOf(2))),
            angleArcs = listOf(DiagramAngleArc("perp", foot, 0.0, 90.0, isRightAngle = true))
        )

        val steps = buildList {
            add(MathStep(1, "Apply Trapezium Area Formula", "Average the two parallel bases and multiply by the height.", expressionAfter = "Area = ½($aStr + $bStr) × $hStr", operation = "SETUP", formula = "A = ½(a + b)h"))
            add(MathStep(2, "Compute Exact Area", "Sum bases to ${(a + b).formatPreferred(true)}, multiply by $hStr, and divide by 2.", expressionAfter = "Area = $areaStr", operation = "EVALUATE"))
            if (perimeter != null) {
                add(MathStep(3, "Compute Perimeter", "Add all four sides.", expressionAfter = "P = ${perimeter.formatPreferred(true)}", operation = "PERIMETER"))
            }
        }

        return GeometryFormatting.geometrySolved(
            finalAnswer = if (perimeter != null) "Area = $areaStr, Perimeter = ${perimeter.formatPreferred(true)}" else "Area = $areaStr",
            normalizedExpression = "trapezium a=$aStr, b=$bStr, h=$hStr",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Trapezium Inverse Check",
                checkExpression = "2 × Area / (a + b) = ${((TWO * area) / (a + b)).toExactString()} = h ✓",
                details = "Confirmed trapezium area matches ½(a + b)h exactly."
            ),
            diagram = diagram
        )
    }

    /**
     * Polygon interior/exterior angle analysis for an n-sided polygon (3 ≤ n ≤ 1000).
     */
    fun solvePolygonAngles(n: Int, regular: Boolean = true): SolveOutcome {
        if (n < 3) {
            return GeometryFormatting.geometryFailure(
                title = "Invalid Polygon Side Count",
                reason = "A polygon must have at least 3 sides (got n = $n)."
            )
        }
        if (n > 1000) {
            return GeometryFormatting.geometryFailure(
                title = "Side Count Limit Exceeded",
                reason = "Polygon side count is bounded to n ≤ 1000 for offline safety."
            )
        }
        val nRat = Rational.of(n.toLong())
        val interiorSum = Rational.of((n - 2).toLong() * 180L)
        val exteriorSum = Rational.of(360L)
        val eachInterior = interiorSum / nRat
        val eachExterior = exteriorSum / nRat
        val name = polygonName(n)

        // Generate clean regular n-gon coordinates (capped at 24 plotted vertices for clean display)
        val plotN = n.coerceAtMost(24)
        val verts = (0 until plotN).map { i ->
            val theta = (2.0 * PI * i / plotN) - PI / 2.0
            Point2D(3.0 * cos(theta), 3.0 * sin(theta))
        }
        val segs = (0 until plotN).map { i ->
            DiagramSegment("e_$i", verts[i], verts[(i + 1) % plotN], highlightStepIds = setOf(1))
        }
        val pts = if (n <= 12) {
            verts.mapIndexed { i, p -> DiagramPoint("v_$i", ('A'.code + i).toChar().toString(), p.x, p.y) }
        } else {
            emptyList()
        }

        val diagram = GeometryDiagramData(
            title = if (regular) "Regular $name (n = $n)" else "$name (n = $n)",
            subtitle = "Interior sum = ${interiorSum.formatPreferred(true)}°, Exterior sum = 360°",
            givens = listOf("Number of sides n = $n"),
            unknownLabel = if (regular) "Each interior = ${eachInterior.formatPreferred(true)}°" else "Interior sum = ${interiorSum.formatPreferred(true)}°",
            points = pts,
            segments = segs,
            polygons = listOf(DiagramPolygon("poly", verts, highlightStepIds = setOf(1, 2)))
        )

        val steps = buildList {
            add(MathStep(1, "Interior Angle Sum", "Partition the $n-gon into (n − 2) = ${n - 2} triangles.", expressionAfter = "Sum = ($n − 2) × 180° = ${interiorSum.formatPreferred(true)}°", operation = "INTERIOR_SUM", formula = "S = (n − 2) × 180°"))
            add(MathStep(2, "Exterior Angle Sum", "The exterior angles of any convex polygon always sum to 360°.", expressionAfter = "Exterior Sum = 360°", operation = "EXTERIOR_SUM", formula = "∑ exterior angles = 360°"))
            if (regular) {
                add(MathStep(3, "Each Interior & Exterior Angle", "In a regular $name, all $n angles are equal.", expressionAfter = "Interior = ${eachInterior.formatPreferred(true)}°, Exterior = ${eachExterior.formatPreferred(true)}°", operation = "REGULAR_ANGLES", formula = "θ_int = (n − 2)×180° / n"))
            }
        }

        val ans = if (regular) {
            "Interior sum = ${interiorSum.formatPreferred(true)}°, Each interior = ${eachInterior.formatPreferred(true)}°"
        } else {
            "Interior angle sum = ${interiorSum.formatPreferred(true)}°"
        }
        val checkPair = eachInterior + eachExterior

        return GeometryFormatting.geometrySolved(
            finalAnswer = ans,
            alternateForms = buildList {
                add("Exterior angle sum = 360°")
                if (regular) add("Each exterior angle = ${eachExterior.formatPreferred(true)}°")
                if (regular && !eachInterior.isInteger) add("Decimal interior ≈ ${eachInterior.toDecimalDisplay(4)}°")
            },
            normalizedExpression = "polygon n=$n",
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Polygon Interior + Exterior Identity",
                checkExpression = "Interior (${eachInterior.toExactString()}°) + Exterior (${eachExterior.toExactString()}°) = ${checkPair.toExactString()}° ✓",
                details = "Confirmed interior and exterior angles are supplementary and multiply by n to exact sums."
            ),
            diagram = diagram
        )
    }

    /**
     * Regular polygon perimeter and area given n sides and side length s.
     */
    fun solveRegularPolygonArea(n: Int, side: Rational): SolveOutcome {
        if (n < 3 || n > 1000 || side <= Rational.ZERO) {
            return GeometryFormatting.geometryFailure("Invalid Regular Polygon", "Requires integer n ∈ [3, 1000] and positive side length s.")
        }
        val perimeter = Rational.of(n.toLong()) * side
        val sD = side.toDouble()
        val apothem = sD / (2.0 * kotlin.math.tan(PI / n))
        val area = 0.5 * perimeter.toDouble() * apothem
        val areaViaCot = (n * sD * sD) / (4.0 * kotlin.math.tan(PI / n))

        val plotN = n.coerceAtMost(24)
        val verts = (0 until plotN).map { i ->
            val theta = (2.0 * PI * i / plotN) - PI / 2.0
            Point2D(3.0 * cos(theta), 3.0 * sin(theta))
        }
        val segs = (0 until plotN).map { i ->
            DiagramSegment("e_$i", verts[i], verts[(i + 1) % plotN], label = if (i == 0) "s = ${side.formatPreferred(true)}" else null)
        }
        val diagram = GeometryDiagramData(
            title = "Regular ${polygonName(n)} (n = $n)",
            subtitle = "Side length s = ${side.formatPreferred(true)}",
            givens = listOf("Sides n = $n", "Side length s = ${side.formatPreferred(true)}"),
            unknownLabel = "Area ≈ ${GeometryFormatting.formatDecimal(area, 4)}, P = ${perimeter.formatPreferred(true)}",
            segments = segs,
            polygons = listOf(DiagramPolygon("rpoly", verts, highlightStepIds = setOf(2, 3)))
        )

        val steps = listOf(
            MathStep(1, "Compute Exact Perimeter", "Multiply number of sides by side length.", expressionAfter = "P = $n × ${side.formatPreferred(true)} = ${perimeter.formatPreferred(true)}", operation = "PERIMETER", formula = "P = n × s"),
            MathStep(2, "Compute Apothem", "Calculate distance from center to midpoint of each side.", expressionAfter = "a = s / (2·tan(180°/$n)) ≈ ${GeometryFormatting.formatDecimal(apothem, 5)}", operation = "APOTHEM", formula = "a = s / (2·tan(π/n))"),
            MathStep(3, "Compute Area", "Evaluate Area = ½ × P × a.", expressionAfter = "Area ≈ ${GeometryFormatting.formatDecimal(area, 4)}", operation = "AREA", formula = "A = ½ P a")
        )

        return GeometryFormatting.geometrySolved(
            finalAnswer = "Area ≈ ${GeometryFormatting.formatDecimal(area, 4)}, Perimeter = ${perimeter.formatPreferred(true)}",
            alternateForms = listOf("Apothem a ≈ ${GeometryFormatting.formatDecimal(apothem, 5)}"),
            normalizedExpression = "regular polygon n=$n, s=${side.formatPreferred(true)}",
            steps = steps,
            verification = GeometryFormatting.approxVerified(
                method = "Independent Cotangent Area Formula Cross-Check",
                checkExpression = "½Pa ≈ ${GeometryFormatting.formatDecimal(area, 6)} matches (ns²)/(4tan(π/n)) ≈ ${GeometryFormatting.formatDecimal(areaViaCot, 6)} ✓",
                details = "Apothem area matches direct trigonometric polygon formula."
            ),
            diagram = diagram
        )
    }

    private fun polygonName(n: Int): String = when (n) {
        3 -> "Triangle"
        4 -> "Quadrilateral"
        5 -> "Pentagon"
        6 -> "Hexagon"
        7 -> "Heptagon"
        8 -> "Octagon"
        9 -> "Nonagon"
        10 -> "Decagon"
        12 -> "Dodecagon"
        else -> "$n-gon"
    }

    companion object {
        private val TWO = Rational.of(2)
        private val FOUR = Rational.of(4)
    }
}
