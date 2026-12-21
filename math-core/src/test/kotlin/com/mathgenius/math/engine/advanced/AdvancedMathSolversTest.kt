package com.mathgenius.math.engine.advanced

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

class AdvancedMathSolversTest {

    private val solver = OfflineMathematicsSolver()

    @Test
    fun trigonometryCoversExactValuesConversionsIdentitiesEquationsAndAmbiguityGuard() = runTest {
        val toRad = solver.solve(MathProblemRequest("180° to rad")) as SolveOutcome.Solved
        assertEquals("π rad", toRad.finalAnswer)
        assertEquals(MathCategory.TRIGONOMETRY, toRad.category)
        assertEquals(VerificationStatus.VERIFIED, toRad.verification.status)

        val toDeg = solver.solve(MathProblemRequest("pi/3 rad to deg")) as SolveOutcome.Solved
        assertEquals("60°", toDeg.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, toDeg.verification.status)

        val sin30 = solver.solve(MathProblemRequest("sin(30°)")) as SolveOutcome.Solved
        assertEquals("1/2", sin30.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, sin30.verification.status)

        val cosPi4 = solver.solve(MathProblemRequest("cos(pi/4)")) as SolveOutcome.Solved
        assertEquals("√2/2", cosPi4.finalAnswer)

        val tan45 = solver.solve(MathProblemRequest("tan(45°)")) as SolveOutcome.Solved
        assertEquals("1", tan45.finalAnswer)

        // Undefined tangent at 90°
        val tan90 = solver.solve(MathProblemRequest("tan(90°)"))
        assertTrue(tan90 is SolveOutcome.Failure && tan90.status == SolveStatus.INVALID_INPUT)

        // Ambiguous bare sin(30) without °/deg/rad must NOT be silently guessed!
        val ambig = solver.solve(MathProblemRequest("sin(30)"))
        assertTrue(ambig is SolveOutcome.Failure && ambig.status == SolveStatus.AMBIGUOUS_INPUT)

        // Non-standard angle explicitly marked approximate
        val sin25 = solver.solve(MathProblemRequest("sin(25°)")) as SolveOutcome.Solved
        assertTrue(sin25.finalAnswer.startsWith("≈"))
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, sin25.verification.status)

        // Pythagorean trig identity & ratio recovery
        val id = solver.solve(MathProblemRequest("sin^2(x) + cos^2(x)")) as SolveOutcome.Solved
        assertEquals("1", id.finalAnswer)

        val idQ2 = solver.solve(MathProblemRequest("trig identity sin=3/5, quadrant=2")) as SolveOutcome.Solved
        assertEquals("cos(θ) = -4/5, tan(θ) = -3/4", idQ2.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, idQ2.verification.status)

        // Basic trig equations & out-of-range check
        val eq = solver.solve(MathProblemRequest("sin(x) = 1/2")) as SolveOutcome.Solved
        assertEquals(SolveStatus.MULTIPLE_SOLUTIONS, eq.status)
        assertTrue(eq.finalAnswer.contains("30°") && eq.finalAnswer.contains("150°"))
        assertEquals(VerificationStatus.VERIFIED, eq.verification.status)

        val impossible = solver.solve(MathProblemRequest("sin(x) = 2")) as SolveOutcome.Solved
        assertEquals(SolveStatus.NO_SOLUTION, impossible.status)

        // Right-triangle trig with diagram
        val rt = solver.solve(MathProblemRequest("right_trig angle=30°, hypotenuse=10")) as SolveOutcome.Solved
        assertTrue(rt.finalAnswer.contains("opp ≈ 5"))
        assertNotNull(rt.geometryDiagram)
    }

    @Test
    fun linearSystemsSupportEliminationSubstitutionMatrixAndDegenerateCases() = runTest {
        val elim = solver.solve(MathProblemRequest("2x + y = 7; x - y = 2")) as SolveOutcome.Solved
        assertEquals("x = 3, y = 1", elim.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, elim.verification.status)
        assertNotNull(elim.geometryDiagram)

        val subst = solver.solve(MathProblemRequest("system by substitution: 3x + 2y = 12; x - y = 1")) as SolveOutcome.Solved
        assertEquals("x = 14/5, y = 9/5", subst.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, subst.verification.status)

        val matMethod = solver.solve(MathProblemRequest("system by matrix: 2x + y = 7; x - y = 2")) as SolveOutcome.Solved
        assertEquals("x = 3, y = 1", matMethod.finalAnswer)

        val parallel = solver.solve(MathProblemRequest("x + y = 3; x + y = 5")) as SolveOutcome.Solved
        assertEquals(SolveStatus.NO_SOLUTION, parallel.status)

        val dependent = solver.solve(MathProblemRequest("x + y = 3; 2x + 2y = 6")) as SolveOutcome.Solved
        assertEquals(SolveStatus.INFINITE_SOLUTIONS, dependent.status)

        // Non-linear system rejected cleanly
        val nonLinear = solver.solve(MathProblemRequest("x^2 + y = 5; x + y = 2"))
        assertTrue(nonLinear is SolveOutcome.Failure && nonLinear.status == SolveStatus.UNSUPPORTED_OPERATION)
    }

    @Test
    fun inequalitiesHandleNegativeSignFlipCompoundIntervalsAndNumberLineSerialization() = runTest {
        val simple = solver.solve(MathProblemRequest("2x + 3 > 7")) as SolveOutcome.Solved
        assertEquals("x > 2", simple.finalAnswer)
        assertTrue(simple.alternateForms.any { it.contains("(2, ∞)") })
        assertEquals(VerificationStatus.VERIFIED, simple.verification.status)
        assertNotNull(simple.numberLine)

        // Dividing by negative coefficient MUST flip ≤ to ≥ and document why!
        val negFlip = solver.solve(MathProblemRequest("-3x + 5 <= 14")) as SolveOutcome.Solved
        assertEquals("x ≥ -3", negFlip.finalAnswer)
        assertTrue(negFlip.alternateForms.any { it.contains("[-3, ∞)") })
        assertTrue(negFlip.steps.any { it.operation == "DIVIDE_NEGATIVE_FLIP" })
        assertEquals(VerificationStatus.VERIFIED, negFlip.verification.status)

        // Compound inequality
        val comp = solver.solve(MathProblemRequest("-3 <= 2x + 1 < 9")) as SolveOutcome.Solved
        assertEquals("-2 ≤ x < 4", comp.finalAnswer)
        assertEquals("[-2, 4)", comp.numberLine!!.intervalNotation)
        assertEquals(VerificationStatus.VERIFIED, comp.verification.status)

        // Compound inequality with negative middle coefficient
        val compFlip = solver.solve(MathProblemRequest("1 < -2x + 5 <= 9")) as SolveOutcome.Solved
        assertEquals("-2 ≤ x < 2", compFlip.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, compFlip.verification.status)

        // NumberLine JSON round-trip
        val json = MathStepsJsonCodec.encode(StoredSolutionPayload.fromSolved(comp))
        val decoded = MathStepsJsonCodec.decode(json)
        assertNotNull(decoded.numberLine)
        assertEquals("[-2, 4)", decoded.numberLine!!.intervalNotation)

        // Degenerate all-reals and contradiction
        val allReals = solver.solve(MathProblemRequest("x + 2 > x")) as SolveOutcome.Solved
        assertEquals(SolveStatus.INFINITE_SOLUTIONS, allReals.status)
        val noSol = solver.solve(MathProblemRequest("x + 2 < x")) as SolveOutcome.Solved
        assertEquals(SolveStatus.NO_SOLUTION, noSol.status)
    }

    @Test
    fun logarithmsAndExponentialEquationsHandleExactApproxPropertiesAndDomains() = runTest {
        val log100 = solver.solve(MathProblemRequest("log(100)")) as SolveOutcome.Solved
        assertEquals("2", log100.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, log100.verification.status)

        val log28 = solver.solve(MathProblemRequest("log_2(8)")) as SolveOutcome.Solved
        assertEquals("3", log28.finalAnswer)

        val logFrac = solver.solve(MathProblemRequest("log_4(8)")) as SolveOutcome.Solved
        assertEquals("3/2", logFrac.finalAnswer)

        val lnE5 = solver.solve(MathProblemRequest("ln(e^5)")) as SolveOutcome.Solved
        assertEquals("5", lnE5.finalAnswer)

        val approxLog = solver.solve(MathProblemRequest("log_2(5)")) as SolveOutcome.Solved
        assertTrue(approxLog.finalAnswer.startsWith("≈ 2.3219"))
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, approxLog.verification.status)

        val prodRule = solver.solve(MathProblemRequest("log_2(4) + log_2(8)")) as SolveOutcome.Solved
        assertEquals("5", prodRule.finalAnswer)

        val quotRule = solver.solve(MathProblemRequest("log(1000) - log(10)")) as SolveOutcome.Solved
        assertEquals("2", quotRule.finalAnswer)

        val expEq = solver.solve(MathProblemRequest("3^(2x - 1) = 27")) as SolveOutcome.Solved
        assertEquals("x = 2", expEq.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, expEq.verification.status)

        val expNoSol = solver.solve(MathProblemRequest("2^x = -4")) as SolveOutcome.Solved
        assertEquals(SolveStatus.NO_SOLUTION, expNoSol.status)

        val logEq = solver.solve(MathProblemRequest("log_2(x + 1) = 3")) as SolveOutcome.Solved
        assertEquals("x = 7", logEq.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, logEq.verification.status)

        // Domain errors
        assertTrue(solver.solve(MathProblemRequest("log(0)")) is SolveOutcome.Failure)
        assertTrue(solver.solve(MathProblemRequest("log(-5)")) is SolveOutcome.Failure)
        assertTrue(solver.solve(MathProblemRequest("log_1(10)")) is SolveOutcome.Failure)
        assertTrue(solver.solve(MathProblemRequest("log(-2, 8)")) is SolveOutcome.Failure)
    }

    @Test
    fun matricesSequencesSeriesAndStatisticsProbabilityWorkAndVerify() = runTest {
        // Matrices
        val mAdd = solver.solve(MathProblemRequest("[[1, 2], [3, 4]] + [[5, 6], [7, 8]]")) as SolveOutcome.Solved
        assertEquals("[[6, 8], [10, 12]]", mAdd.finalAnswer)

        val mScalar = solver.solve(MathProblemRequest("3 * [[1, 2], [3, 4]]")) as SolveOutcome.Solved
        assertEquals("[[3, 6], [9, 12]]", mScalar.finalAnswer)

        val mMul = solver.solve(MathProblemRequest("[[1, 2], [3, 4]] * [[2, 0], [1, 2]]")) as SolveOutcome.Solved
        assertEquals("[[4, 4], [10, 8]]", mMul.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, mMul.verification.status)

        val det3 = solver.solve(MathProblemRequest("det([[1, 2, 3], [0, 1, 4], [5, 6, 0]])")) as SolveOutcome.Solved
        assertEquals("1", det3.finalAnswer)

        val inv = solver.solve(MathProblemRequest("inv([[4, 7], [2, 6]])")) as SolveOutcome.Solved
        assertEquals("[[3/5, -7/10], [-1/5, 2/5]]", inv.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, inv.verification.status)

        val matSolve = solver.solve(MathProblemRequest("matrix_solve [[2, 1], [1, -1]] [7, 2]")) as SolveOutcome.Solved
        assertEquals("x = 3, y = 1", matSolve.finalAnswer)

        // Singular matrix & dimension mismatch
        assertTrue(solver.solve(MathProblemRequest("inv([[1, 2], [2, 4]])")) is SolveOutcome.Failure)
        assertTrue(solver.solve(MathProblemRequest("[[1, 2]] + [[1], [2]]")) is SolveOutcome.Failure)

        // Sequences & Series
        val apNth = solver.solve(MathProblemRequest("ap_nth(3, 4, 10)")) as SolveOutcome.Solved
        assertEquals("a_10 = 39", apNth.finalAnswer)

        val apSum = solver.solve(MathProblemRequest("ap_sum(3, 4, 10)")) as SolveOutcome.Solved
        assertEquals("S_10 = 210", apSum.finalAnswer)

        val gpNth = solver.solve(MathProblemRequest("gp_nth(2, 3, 5)")) as SolveOutcome.Solved
        assertEquals("a_5 = 162", gpNth.finalAnswer)

        val gpSum = solver.solve(MathProblemRequest("gp_sum(2, 3, 5)")) as SolveOutcome.Solved
        assertEquals("S_5 = 242", gpSum.finalAnswer)

        val gpSumR1 = solver.solve(MathProblemRequest("gp_sum(5, 1, 4)")) as SolveOutcome.Solved
        assertEquals("S_4 = 20", gpSumR1.finalAnswer)

        val autoSeq = solver.solve(MathProblemRequest("sequence 2, 5, 8, 11, n=10")) as SolveOutcome.Solved
        assertEquals("a_10 = 29", autoSeq.finalAnswer)
        assertTrue(solver.solve(MathProblemRequest("sequence 1, 2, 4, 7")) is SolveOutcome.Failure)

        // Statistics
        val mean = solver.solve(MathProblemRequest("mean(2, 4, 6, 8)")) as SolveOutcome.Solved
        assertEquals("Mean = 5", mean.finalAnswer)
        assertEquals(MathCategory.STATISTICS, mean.category)

        val medEven = solver.solve(MathProblemRequest("median(9, 1, 5, 3)")) as SolveOutcome.Solved
        assertEquals("Median = 4", medEven.finalAnswer)

        val mode = solver.solve(MathProblemRequest("mode(2, 3, 3, 5)")) as SolveOutcome.Solved
        assertTrue(mode.finalAnswer.contains("3"))

        val popVar = solver.solve(MathProblemRequest("variance(2, 4, 4, 4, 5, 5, 7, 9)")) as SolveOutcome.Solved
        assertEquals("Population Variance (σ²) = 4", popVar.finalAnswer)

        val popSd = solver.solve(MathProblemRequest("stddev(2, 4, 4, 4, 5, 5, 7, 9)")) as SolveOutcome.Solved
        assertEquals("Population Std Dev (σ) = 2", popSd.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, popSd.verification.status)

        val sampleVar = solver.solve(MathProblemRequest("sample_variance(4, 8, 6, 5, 3)")) as SolveOutcome.Solved
        assertEquals("Sample Variance (s²) = 3.7", sampleVar.finalAnswer)
        assertTrue(solver.solve(MathProblemRequest("sample_variance(5)")) is SolveOutcome.Failure)

        // Probability & Combinatorics
        val prob = solver.solve(MathProblemRequest("prob(3, 12)")) as SolveOutcome.Solved
        assertEquals("P(E) = 1/4", prob.finalAnswer)
        assertEquals(MathCategory.PROBABILITY, prob.category)

        val comp = solver.solve(MathProblemRequest("complement(3/8)")) as SolveOutcome.Solved
        assertEquals("P(A') = 5/8", comp.finalAnswer)

        val indep = solver.solve(MathProblemRequest("independent(1/2, 1/3)")) as SolveOutcome.Solved
        assertEquals("P(A ∩ B) = 1/6", indep.finalAnswer)

        val fact = solver.solve(MathProblemRequest("5!")) as SolveOutcome.Solved
        assertEquals("120", fact.finalAnswer)

        val npr = solver.solve(MathProblemRequest("nPr(5, 2)")) as SolveOutcome.Solved
        assertEquals("20", npr.finalAnswer)

        val ncr = solver.solve(MathProblemRequest("nCr(10, 3)")) as SolveOutcome.Solved
        assertEquals("120", ncr.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, ncr.verification.status)

        // Invalid probability & combinatorics domains
        assertTrue(solver.solve(MathProblemRequest("prob(15, 12)")) is SolveOutcome.Failure)
        assertTrue(solver.solve(MathProblemRequest("complement(1.5)")) is SolveOutcome.Failure)
        assertTrue(solver.solve(MathProblemRequest("nCr(3, 5)")) is SolveOutcome.Failure)
    }
}
