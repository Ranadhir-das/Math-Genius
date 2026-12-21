package com.mathgenius.math.geometry

import com.mathgenius.math.engine.OfflineMathematicsSolver
import com.mathgenius.math.engine.serialization.MathStepsJsonCodec
import com.mathgenius.math.engine.serialization.StoredSolutionPayload
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.VerificationStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometryEngineTest {

    private val solver = OfflineMathematicsSolver()

    @Test
    fun anglesAndLinesSolveVerifyAndRejectInvalidDomains() = runTest {
        val comp = solver.solve(MathProblemRequest("complementary angle 35")) as SolveOutcome.Solved
        assertEquals("55°", comp.finalAnswer)
        assertEquals(MathCategory.GEOMETRY, comp.category)
        assertEquals(VerificationStatus.VERIFIED, comp.verification.status)
        assertNotNull(comp.geometryDiagram)
        assertTrue(comp.geometryDiagram!!.angleArcs.size >= 2)

        val supp = solver.solve(MathProblemRequest("supplementary angle 110")) as SolveOutcome.Solved
        assertEquals("70°", supp.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, supp.verification.status)

        val vert = solver.solve(MathProblemRequest("vertical angle 65")) as SolveOutcome.Solved
        assertEquals("65°", vert.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, vert.verification.status)

        val straight = solver.solve(MathProblemRequest("straight line angles 45, 70")) as SolveOutcome.Solved
        assertEquals("65°", straight.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, straight.verification.status)

        val point = solver.solve(MathProblemRequest("point angles 90, 120, 80")) as SolveOutcome.Solved
        assertEquals("70°", point.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, point.verification.status)

        val corr = solver.solve(MathProblemRequest("parallel corresponding 62")) as SolveOutcome.Solved
        assertEquals("62°", corr.finalAnswer)

        val coInt = solver.solve(MathProblemRequest("parallel co-interior 65")) as SolveOutcome.Solved
        assertEquals("115°", coInt.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, coInt.verification.status)

        // Invalid domains
        assertTrue(solver.solve(MathProblemRequest("complementary angle 95")) is SolveOutcome.Failure)
        assertTrue(solver.solve(MathProblemRequest("supplementary angle 180")) is SolveOutcome.Failure)
        assertTrue(solver.solve(MathProblemRequest("straight line angles 100, 90")) is SolveOutcome.Failure)
        assertTrue(solver.solve(MathProblemRequest("point angles 200, 200")) is SolveOutcome.Failure)
    }

    @Test
    fun trianglesPythagorasHeronLawOfCosinesSimilarityAndCongruenceWorkAndValidate() = runTest {
        val ang = solver.solve(MathProblemRequest("triangle angles 50, 60")) as SolveOutcome.Solved
        assertEquals("∠C = 70°", ang.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, ang.verification.status)
        assertNotNull(ang.geometryDiagram)

        val ext = solver.solve(MathProblemRequest("exterior angle 40, 65")) as SolveOutcome.Solved
        assertEquals("105°", ext.finalAnswer)

        val pythHyp = solver.solve(MathProblemRequest("pythagoras a=3, b=4")) as SolveOutcome.Solved
        assertEquals("c = 5", pythHyp.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, pythHyp.verification.status)

        val pythLeg = solver.solve(MathProblemRequest("pythagoras a=5, c=13")) as SolveOutcome.Solved
        assertEquals("b = 12", pythLeg.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, pythLeg.verification.status)

        val pythRad = solver.solve(MathProblemRequest("pythagoras a=1, b=1")) as SolveOutcome.Solved
        assertEquals("c = √2", pythRad.finalAnswer)
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, pythRad.verification.status)

        val areaBH = solver.solve(MathProblemRequest("triangle base=10, height=6")) as SolveOutcome.Solved
        assertEquals("Area = 30", areaBH.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, areaBH.verification.status)

        val heron = solver.solve(MathProblemRequest("heron a=3, b=4, c=5")) as SolveOutcome.Solved
        assertEquals("Area = 6, Perimeter = 12", heron.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, heron.verification.status)

        val sas = solver.solve(MathProblemRequest("triangle a=5, b=7, angle=60")) as SolveOutcome.Solved
        assertTrue(sas.finalAnswer.contains("6.245"))
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, sas.verification.status)

        val similar = solver.solve(MathProblemRequest("similar triangles a1=3, b1=4, c1=5, a2=6")) as SolveOutcome.Solved
        assertEquals("a' = 6, b' = 8, c' = 10", similar.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, similar.verification.status)

        val congYes = solver.solve(MathProblemRequest("congruent SSS 3, 4, 5; 5, 3, 4")) as SolveOutcome.Solved
        assertTrue(congYes.finalAnswer.contains("Congruent by SSS"))

        // Reject invalid triangles & insufficient congruence criteria
        assertTrue(solver.solve(MathProblemRequest("heron a=1, b=2, c=10")) is SolveOutcome.Failure)
        assertTrue(solver.solve(MathProblemRequest("pythagoras a=10, c=6")) is SolveOutcome.Failure)
        assertTrue(solver.solve(MathProblemRequest("congruent SSA 5, 7, 30; 5, 7, 30")) is SolveOutcome.Failure)
        assertTrue(solver.solve(MathProblemRequest("congruent AAA 60, 60, 60; 60, 60, 60")) is SolveOutcome.Failure)
    }

    @Test
    fun quadrilateralsPolygonsCirclesAndCoordinateGeometryWorkWithDiagrams() = runTest {
        val sq = solver.solve(MathProblemRequest("square side=6")) as SolveOutcome.Solved
        assertEquals("Area = 36, Perimeter = 24", sq.finalAnswer)

        val rect = solver.solve(MathProblemRequest("rectangle l=8, w=5")) as SolveOutcome.Solved
        assertEquals("Area = 40, Perimeter = 26", rect.finalAnswer)

        val para = solver.solve(MathProblemRequest("parallelogram base=10, height=6, side=7")) as SolveOutcome.Solved
        assertEquals("Area = 60, Perimeter = 34", para.finalAnswer)
        assertTrue(solver.solve(MathProblemRequest("parallelogram base=10, height=8, side=5")) is SolveOutcome.Failure)

        val rh = solver.solve(MathProblemRequest("rhombus d1=6, d2=8")) as SolveOutcome.Solved
        assertEquals("Area = 24, Side = 5", rh.finalAnswer)

        val trap = solver.solve(MathProblemRequest("trapezium a=6, b=10, h=4")) as SolveOutcome.Solved
        assertEquals("Area = 32", trap.finalAnswer)

        val hex = solver.solve(MathProblemRequest("polygon n=6")) as SolveOutcome.Solved
        assertEquals("Interior sum = 720°, Each interior = 120°", hex.finalAnswer)
        assertTrue(solver.solve(MathProblemRequest("polygon n=2")) is SolveOutcome.Failure)

        val circle = solver.solve(MathProblemRequest("circle r=7")) as SolveOutcome.Solved
        assertEquals("Area = 49π, Circumference = 14π", circle.finalAnswer)
        assertTrue(circle.geometryDiagram!!.circles.size == 1)

        val sector = solver.solve(MathProblemRequest("sector r=6, angle=60")) as SolveOutcome.Solved
        assertEquals("Arc Length = 2π, Sector Area = 6π", sector.finalAnswer)
        assertTrue(sector.geometryDiagram!!.sectors.size == 1)
        assertTrue(solver.solve(MathProblemRequest("sector r=6, angle=400")) is SolveOutcome.Failure)

        val chord = solver.solve(MathProblemRequest("chord r=5, d=3")) as SolveOutcome.Solved
        assertEquals("Chord = 8", chord.finalAnswer)
        assertTrue(solver.solve(MathProblemRequest("chord r=5, d=5")) is SolveOutcome.Failure)

        val tangent = solver.solve(MathProblemRequest("tangent r=5, d=13")) as SolveOutcome.Solved
        assertEquals("Tangent = 12", tangent.finalAnswer)
        assertTrue(solver.solve(MathProblemRequest("tangent r=5, d=4")) is SolveOutcome.Failure)

        val dist = solver.solve(MathProblemRequest("distance (1, 2) to (4, 6)")) as SolveOutcome.Solved
        assertEquals("d = 5", dist.finalAnswer)
        assertNotNull(dist.geometryDiagram!!.coordinateGrid)

        val mid = solver.solve(MathProblemRequest("midpoint (1, 2) to (5, 8)")) as SolveOutcome.Solved
        assertEquals("M = (3, 5)", mid.finalAnswer)

        val slopeVert = solver.solve(MathProblemRequest("slope (2, 1) to (2, 9)")) as SolveOutcome.Solved
        assertTrue(slopeVert.finalAnswer.contains("Undefined"))

        val lineEq = solver.solve(MathProblemRequest("line (1, 3) to (3, 7)")) as SolveOutcome.Solved
        assertEquals("y = 2x + 1", lineEq.finalAnswer)

        val inter = solver.solve(MathProblemRequest("intersection y = 2x + 1; y = -x + 7")) as SolveOutcome.Solved
        assertEquals("(2, 5)", inter.finalAnswer)

        val parallelInter = solver.solve(MathProblemRequest("intersection y = 2x + 1; y = 2x + 5")) as SolveOutcome.Solved
        assertEquals(SolveStatus.NO_SOLUTION, parallelInter.status)
    }

    @Test
    fun geometryDiagramAndNumberLineRoundTripThroughJsonCodec() = runTest {
        val solved = solver.solve(MathProblemRequest("sector r=6, angle=60")) as SolveOutcome.Solved
        val json = MathStepsJsonCodec.encode(StoredSolutionPayload.fromSolved(solved))
        val decoded = MathStepsJsonCodec.decode(json)

        assertNotNull(decoded.geometryDiagram)
        assertEquals(solved.geometryDiagram!!.title, decoded.geometryDiagram!!.title)
        assertEquals(solved.geometryDiagram!!.circles.size, decoded.geometryDiagram!!.circles.size)
        assertEquals(solved.geometryDiagram!!.sectors.size, decoded.geometryDiagram!!.sectors.size)
        assertEquals(solved.geometryDiagram!!.angleArcs.size, decoded.geometryDiagram!!.angleArcs.size)
        assertEquals(solved.givenSummary, decoded.givenSummary)
        assertEquals(solved.unknownSummary, decoded.unknownSummary)
    }
}
