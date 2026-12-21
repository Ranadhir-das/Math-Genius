package com.mathgenius.math.geometry

import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.model.SolveOutcome

/**
 * Pure-Kotlin dispatcher routing structured geometry commands to the dedicated
 * geometry topic solvers ([AnglesAndLinesSolver], [TriangleGeometrySolver],
 * [PolygonGeometrySolver], [CircleGeometrySolver], [CoordinateGeometrySolver]).
 */
class GeometryEngine(
    private val anglesSolver: AnglesAndLinesSolver = AnglesAndLinesSolver(),
    private val triangleSolver: TriangleGeometrySolver = TriangleGeometrySolver(),
    private val polygonSolver: PolygonGeometrySolver = PolygonGeometrySolver(),
    private val circleSolver: CircleGeometrySolver = CircleGeometrySolver(),
    private val coordinateSolver: CoordinateGeometrySolver = CoordinateGeometrySolver()
) {

    /**
     * Returns a [SolveOutcome] if [raw] matches a recognized geometry problem syntax,
     * or `null` if the input does not belong to the geometry processor.
     */
    fun trySolve(raw: String): SolveOutcome? {
        val cleaned = raw.trim().replace("−", "-").replace("–", "-")
        val lower = cleaned.lowercase()

        // 1. Angles & lines
        if (lower.startsWith("complementary")) {
            val nums = GeometryFormatting.parseNumberList(cleaned)
            val angle = nums.firstOrNull()
                ?: return GeometryFormatting.geometryFailure("Missing Angle", "Provide a known acute angle, e.g., complementary angle 35.")
            return anglesSolver.solveComplementary(cleaned, angle)
        }
        if (lower.startsWith("supplementary")) {
            val nums = GeometryFormatting.parseNumberList(cleaned)
            val angle = nums.firstOrNull()
                ?: return GeometryFormatting.geometryFailure("Missing Angle", "Provide an angle between 0° and 180°, e.g., supplementary angle 110.")
            return anglesSolver.solveSupplementary(cleaned, angle)
        }
        if (lower.startsWith("vertical") || lower.startsWith("vertically opposite")) {
            val nums = GeometryFormatting.parseNumberList(cleaned)
            val angle = nums.firstOrNull()
                ?: return GeometryFormatting.geometryFailure("Missing Angle", "Provide an intersecting angle, e.g., vertical angle 65.")
            return anglesSolver.solveVerticallyOpposite(angle)
        }
        if (lower.startsWith("straight line") || lower.startsWith("line angles")) {
            return anglesSolver.solveAnglesOnStraightLine(GeometryFormatting.parseNumberList(cleaned))
        }
        if (lower.startsWith("point angles") || lower.startsWith("angles around point") || lower.startsWith("around point")) {
            return anglesSolver.solveAnglesAroundPoint(GeometryFormatting.parseNumberList(cleaned))
        }
        if (lower.startsWith("parallel ") || lower.startsWith("parallel:") || lower.startsWith("parallel-")) {
            val nums = GeometryFormatting.parseNumberList(cleaned)
            val angle = nums.firstOrNull()
                ?: return GeometryFormatting.geometryFailure("Missing Transversal Angle", "Example: parallel co-interior 65 or parallel corresponding 62")
            val relation = when {
                "co-interior" in lower || "cointerior" in lower || "same-side" in lower || "same side" in lower || "consecutive" in lower ->
                    AnglesAndLinesSolver.ParallelRelation.CO_INTERIOR
                "alternate exterior" in lower -> AnglesAndLinesSolver.ParallelRelation.ALTERNATE_EXTERIOR
                "alternate" in lower -> AnglesAndLinesSolver.ParallelRelation.ALTERNATE_INTERIOR
                else -> AnglesAndLinesSolver.ParallelRelation.CORRESPONDING
            }
            return anglesSolver.solveParallelLines(angle, relation)
        }

        // 2. Triangles
        if (lower.startsWith("pythagoras") || lower.startsWith("pythagorean")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val a = GeometryFormatting.parseRationalParam(kv["a"])
            val b = GeometryFormatting.parseRationalParam(kv["b"])
            val c = GeometryFormatting.parseRationalParam(kv["c"] ?: kv["hyp"] ?: kv["hypotenuse"])
            if (kv.isNotEmpty()) return triangleSolver.solvePythagorean(a, b, c)
            val nums = GeometryFormatting.parseNumberList(cleaned)
            return if (nums.size == 2) triangleSolver.solvePythagorean(nums[0], nums[1], null)
            else GeometryFormatting.geometryFailure("Pythagoras Format", "Provide 2 sides, e.g., pythagoras a=3, b=4 or pythagoras a=5, c=13.")
        }
        if (lower.startsWith("exterior angle")) {
            val nums = GeometryFormatting.parseNumberList(cleaned)
            if (nums.size != 2) {
                return GeometryFormatting.geometryFailure("Need Two Remote Angles", "Provide 2 remote interior angles, e.g., exterior angle 40, 65.")
            }
            return triangleSolver.solveExteriorAngle(nums[0], nums[1])
        }
        if (lower.startsWith("heron")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val nums = if (kv.isNotEmpty()) {
                listOfNotNull(
                    GeometryFormatting.parseRationalParam(kv["a"]),
                    GeometryFormatting.parseRationalParam(kv["b"]),
                    GeometryFormatting.parseRationalParam(kv["c"])
                )
            } else {
                GeometryFormatting.parseNumberList(cleaned)
            }
            if (nums.size != 3) {
                return GeometryFormatting.geometryFailure("Heron's Formula Format", "Provide all 3 triangle sides, e.g., heron a=3, b=4, c=5.")
            }
            return triangleSolver.solveThreeSides(nums[0], nums[1], nums[2], focusHeron = true)
        }
        if (lower.startsWith("similar triangle")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val a1 = GeometryFormatting.parseRationalParam(kv["a1"] ?: kv["a"])
            val b1 = GeometryFormatting.parseRationalParam(kv["b1"] ?: kv["b"])
            val c1 = GeometryFormatting.parseRationalParam(kv["c1"] ?: kv["c"])
            val a2 = GeometryFormatting.parseRationalParam(kv["a2"])
            val b2 = GeometryFormatting.parseRationalParam(kv["b2"])
            val c2 = GeometryFormatting.parseRationalParam(kv["c2"])
            if (a1 == null || b1 == null || c1 == null) {
                return GeometryFormatting.geometryFailure("Similar Triangles Format", "Example: similar triangles a1=3, b1=4, c1=5, a2=6")
            }
            return triangleSolver.solveSimilarTriangles(a1, b1, c1, a2, b2, c2)
        }
        if (lower.startsWith("congruen")) {
            val critMatch = Regex("""(?i)\b(SSS|SAS|ASA|RHS|SSA|ASS|AAA)\b""").find(cleaned)
            val crit = critMatch?.groupValues?.get(1) ?: "SSS"
            val parts = cleaned.split(";", "|")
            if (parts.size == 2) {
                return triangleSolver.solveCongruenceCheck(
                    crit,
                    GeometryFormatting.parseNumberList(parts[0]),
                    GeometryFormatting.parseNumberList(parts[1])
                )
            }
            return triangleSolver.solveCongruenceCheck(crit, emptyList(), emptyList())
        }
        if (lower.startsWith("triangle")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            if ("angles" in lower || kv.containsKey("anglea") || kv.containsKey("a1")) {
                val nums = GeometryFormatting.parseNumberList(cleaned)
                if (nums.size == 2) return triangleSolver.solveMissingAngle(nums[0], nums[1])
                return GeometryFormatting.geometryFailure("Triangle Angle Sum", "Provide 2 known angles, e.g., triangle angles 50, 60.")
            }
            val base = GeometryFormatting.parseRationalParam(kv["base"])
            val height = GeometryFormatting.parseRationalParam(kv["height"] ?: kv["h"])
            if (base != null && height != null) {
                return triangleSolver.solveAreaBaseHeight(base, height)
            }
            val a = GeometryFormatting.parseRationalParam(kv["a"])
            val b = GeometryFormatting.parseRationalParam(kv["b"])
            val c = GeometryFormatting.parseRationalParam(kv["c"])
            val angC = GeometryFormatting.parseRationalParam(kv["angle"] ?: kv["anglec"] ?: kv["gamma"])
            if (a != null && b != null && angC != null) {
                return triangleSolver.solveSasTriangle(a, b, angC)
            }
            if (a != null && b != null && c != null) {
                return triangleSolver.solveThreeSides(a, b, c, focusHeron = true)
            }
            val side = GeometryFormatting.parseRationalParam(kv["side"] ?: kv["s"])
            if (side != null && "equilateral" in lower) {
                return triangleSolver.solveThreeSides(side, side, side, focusHeron = true)
            }
            if ("right" in lower && (a != null || b != null || c != null)) {
                return triangleSolver.solvePythagorean(a, b, c)
            }
            return GeometryFormatting.geometryFailure(
                title = "Incomplete Triangle Specification",
                reason = "Specify known measurements explicitly.",
                suggestion = "Examples: triangle a=3, b=4, c=5  |  triangle base=10, height=6  |  triangle angles 50, 60  |  triangle a=5, b=7, angle=60"
            )
        }

        // 3. Quadrilaterals & Polygons
        if (lower.startsWith("square")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val s = GeometryFormatting.parseRationalParam(kv["s"] ?: kv["side"]) ?: GeometryFormatting.parseNumberList(cleaned).firstOrNull()
                ?: return GeometryFormatting.geometryFailure("Square Format", "Provide side length, e.g., square side=6.")
            return polygonSolver.solveSquare(s)
        }
        if (lower.startsWith("rectangle")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val l = GeometryFormatting.parseRationalParam(kv["l"] ?: kv["length"])
            val w = GeometryFormatting.parseRationalParam(kv["w"] ?: kv["width"])
            if (l != null && w != null) return polygonSolver.solveRectangle(l, w)
            val nums = GeometryFormatting.parseNumberList(cleaned)
            if (nums.size == 2) return polygonSolver.solveRectangle(nums[0], nums[1])
            return GeometryFormatting.geometryFailure("Rectangle Format", "Provide length and width, e.g., rectangle l=8, w=5.")
        }
        if (lower.startsWith("parallelogram")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val b = GeometryFormatting.parseRationalParam(kv["b"] ?: kv["base"])
            val h = GeometryFormatting.parseRationalParam(kv["h"] ?: kv["height"])
            val s = GeometryFormatting.parseRationalParam(kv["s"] ?: kv["side"])
            if (b != null && h != null) return polygonSolver.solveParallelogram(b, h, s)
            val nums = GeometryFormatting.parseNumberList(cleaned)
            if (nums.size >= 2) return polygonSolver.solveParallelogram(nums[0], nums[1], nums.getOrNull(2))
            return GeometryFormatting.geometryFailure("Parallelogram Format", "Example: parallelogram base=10, height=6, side=7")
        }
        if (lower.startsWith("rhombus")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val d1 = GeometryFormatting.parseRationalParam(kv["d1"])
            val d2 = GeometryFormatting.parseRationalParam(kv["d2"])
            if (d1 != null && d2 != null) return polygonSolver.solveRhombus(d1, d2)
            val nums = GeometryFormatting.parseNumberList(cleaned)
            if (nums.size == 2) return polygonSolver.solveRhombus(nums[0], nums[1])
            return GeometryFormatting.geometryFailure("Rhombus Format", "Provide both diagonals, e.g., rhombus d1=6, d2=8.")
        }
        if (lower.startsWith("trapezium") || lower.startsWith("trapezoid")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val a = GeometryFormatting.parseRationalParam(kv["a"])
            val b = GeometryFormatting.parseRationalParam(kv["b"])
            val h = GeometryFormatting.parseRationalParam(kv["h"] ?: kv["height"])
            val c = GeometryFormatting.parseRationalParam(kv["c"])
            val d = GeometryFormatting.parseRationalParam(kv["d"])
            if (a != null && b != null && h != null) return polygonSolver.solveTrapezium(a, b, h, c, d)
            val nums = GeometryFormatting.parseNumberList(cleaned)
            if (nums.size >= 3) return polygonSolver.solveTrapezium(nums[0], nums[1], nums[2], nums.getOrNull(3), nums.getOrNull(4))
            return GeometryFormatting.geometryFailure("Trapezium Format", "Example: trapezium a=6, b=10, h=4")
        }
        if (lower.startsWith("regular polygon") || lower.startsWith("polygon")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val nRat = GeometryFormatting.parseRationalParam(kv["n"] ?: kv["sides"]) ?: GeometryFormatting.parseNumberList(cleaned).firstOrNull()
            if (nRat == null || !nRat.isInteger) {
                return GeometryFormatting.geometryFailure("Polygon Format", "Provide an integer number of sides n ≥ 3, e.g., polygon n=6 or regular polygon n=6, s=4.")
            }
            val n = nRat.numerator.toInt()
            val side = GeometryFormatting.parseRationalParam(kv["s"] ?: kv["side"])
            return if (side != null) polygonSolver.solveRegularPolygonArea(n, side)
            else polygonSolver.solvePolygonAngles(n, regular = true)
        }

        // 4. Circles
        if (lower.startsWith("chord")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val r = GeometryFormatting.parseRationalParam(kv["r"] ?: kv["radius"])
            val d = GeometryFormatting.parseRationalParam(kv["d"] ?: kv["distance"])
            if (r != null && d != null) return circleSolver.solveChordFromDistance(r, d)
            return GeometryFormatting.geometryFailure("Chord Format", "Provide radius r and center distance d, e.g., chord r=5, d=3.")
        }
        if (lower.startsWith("tangent")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val r = GeometryFormatting.parseRationalParam(kv["r"] ?: kv["radius"])
            val d = GeometryFormatting.parseRationalParam(kv["d"] ?: kv["distance"] ?: kv["op"])
            if (r != null && d != null) return circleSolver.solveExternalTangent(r, d)
            return GeometryFormatting.geometryFailure("Tangent Format", "Provide radius r and external center distance d, e.g., tangent r=5, d=13.")
        }
        if (lower.startsWith("circle") || lower.startsWith("sector") || lower.startsWith("arc")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val r = GeometryFormatting.parseRationalParam(kv["r"] ?: kv["radius"])
                ?: GeometryFormatting.parseRationalParam(kv["d"] ?: kv["diameter"])?.let { it / Rational.of(2) }
                ?: GeometryFormatting.parseNumberList(cleaned).firstOrNull()
                ?: return GeometryFormatting.geometryFailure("Circle Format", "Provide radius r (and optional angle), e.g., circle r=7 or sector r=6, angle=60.")
            val angle = GeometryFormatting.parseRationalParam(kv["angle"] ?: kv["theta"] ?: kv["arc_angle"])
                ?: if ((lower.startsWith("sector") || lower.startsWith("arc")) && kv.isEmpty()) GeometryFormatting.parseNumberList(cleaned).getOrNull(1) else null
            return if (angle != null) circleSolver.solveArcAndSector(r, angle)
            else circleSolver.solveBasicCircle(r)
        }

        // 5. Coordinate Geometry
        if (lower.startsWith("distance")) {
            val pts = extractTwoPoints(cleaned)
                ?: return GeometryFormatting.geometryFailure("Distance Format", "Provide two points, e.g., distance (1, 2) to (4, 6).")
            return coordinateSolver.solveDistance(pts[0], pts[1], pts[2], pts[3])
        }
        if (lower.startsWith("midpoint")) {
            val pts = extractTwoPoints(cleaned)
                ?: return GeometryFormatting.geometryFailure("Midpoint Format", "Provide two points, e.g., midpoint (1, 2) to (5, 8).")
            return coordinateSolver.solveMidpoint(pts[0], pts[1], pts[2], pts[3])
        }
        if (lower.startsWith("slope")) {
            val pts = extractTwoPoints(cleaned)
                ?: return GeometryFormatting.geometryFailure("Slope Format", "Provide two points, e.g., slope (1, 2) to (4, 8).")
            return coordinateSolver.solveSlopeAndLine(pts[0], pts[1], pts[2], pts[3], slopeOnly = true)
        }
        if (lower.startsWith("line ") || lower.startsWith("line:")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val m = GeometryFormatting.parseRationalParam(kv["m"] ?: kv["slope"])
            val singlePt = extractSinglePoint(cleaned)
            if (m != null && singlePt != null) {
                return coordinateSolver.solveLinePointSlope(singlePt.first, singlePt.second, m)
            }
            val pts = extractTwoPoints(cleaned)
                ?: return GeometryFormatting.geometryFailure("Line Equation Format", "Provide two points e.g. line (1, 2) to (3, 6), or point & slope e.g. line (2, 3), m=4.")
            return coordinateSolver.solveSlopeAndLine(pts[0], pts[1], pts[2], pts[3], slopeOnly = false)
        }
        if (lower.startsWith("intersection")) {
            val kv = GeometryFormatting.parseKeyValueParams(cleaned)
            val m1 = GeometryFormatting.parseRationalParam(kv["m1"])
            val b1 = GeometryFormatting.parseRationalParam(kv["b1"])
            val m2 = GeometryFormatting.parseRationalParam(kv["m2"])
            val b2 = GeometryFormatting.parseRationalParam(kv["b2"])
            if (m1 != null && b1 != null && m2 != null && b2 != null) {
                return coordinateSolver.solveLineIntersection(m1, b1, m2, b2)
            }
            val lines = parseTwoSlopeInterceptLines(cleaned.removePrefix("intersection").removePrefix(":").trim())
            if (lines != null) {
                return coordinateSolver.solveLineIntersection(lines[0], lines[1], lines[2], lines[3])
            }
            return GeometryFormatting.geometryFailure(
                title = "Line Intersection Format",
                reason = "Provide two lines in slope-intercept form or explicit parameters.",
                suggestion = "Example: intersection y = 2x + 1; y = -x + 7  or  intersection m1=2, b1=1, m2=-1, b2=7"
            )
        }

        return null
    }

    private fun extractTwoPoints(raw: String): List<Rational>? {
        val matches = POINT_REGEX.findAll(raw).toList()
        if (matches.size == 2) {
            val x1 = GeometryFormatting.parseRationalParam(matches[0].groupValues[1]) ?: return null
            val y1 = GeometryFormatting.parseRationalParam(matches[0].groupValues[2]) ?: return null
            val x2 = GeometryFormatting.parseRationalParam(matches[1].groupValues[1]) ?: return null
            val y2 = GeometryFormatting.parseRationalParam(matches[1].groupValues[2]) ?: return null
            return listOf(x1, y1, x2, y2)
        }
        return null
    }

    private fun extractSinglePoint(raw: String): Pair<Rational, Rational>? {
        val match = POINT_REGEX.find(raw) ?: return null
        val x = GeometryFormatting.parseRationalParam(match.groupValues[1]) ?: return null
        val y = GeometryFormatting.parseRationalParam(match.groupValues[2]) ?: return null
        return x to y
    }

    private fun parseTwoSlopeInterceptLines(body: String): List<Rational>? {
        val parts = body.split(";", "\n", " and ").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size != 2) return null
        val l1 = parseSlopeIntercept(parts[0]) ?: return null
        val l2 = parseSlopeIntercept(parts[1]) ?: return null
        return listOf(l1.first, l1.second, l2.first, l2.second)
    }

    private fun parseSlopeIntercept(raw: String): Pair<Rational, Rational>? {
        val s = raw.replace(" ", "").lowercase()
        if (!s.startsWith("y=")) return null
        val rhs = s.removePrefix("y=")
        val xIdx = rhs.indexOf('x')
        if (xIdx < 0) {
            val b = GeometryFormatting.parseRationalParam(rhs) ?: return null
            return Rational.ZERO to b
        }
        val mPart = rhs.substring(0, xIdx)
        val m = when (mPart) {
            "", "+" -> Rational.ONE
            "-" -> Rational.NEG_ONE
            else -> GeometryFormatting.parseRationalParam(mPart) ?: return null
        }
        val rest = rhs.substring(xIdx + 1)
        val b = if (rest.isEmpty()) Rational.ZERO
        else GeometryFormatting.parseRationalParam(rest.removePrefix("+")) ?: return null
        return m to b
    }

    companion object {
        private val POINT_REGEX = Regex("""\(\s*(-?\d+(?:\.\d+)?(?:/\d+)?)\s*,\s*(-?\d+(?:\.\d+)?(?:/\d+)?)\s*\)""")
    }
}
