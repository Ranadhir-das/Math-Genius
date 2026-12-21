package com.mathgenius.math.calculus

import com.mathgenius.math.engine.OfflineMathematicsSolver
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.VerificationStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculusEngineTest {

    private val solver = OfflineMathematicsSolver()
    private val diffSolver = DifferentiationSolver()

    private suspend fun solveOk(input: String): SolveOutcome.Solved {
        val outcome = solver.solve(MathProblemRequest(input))
        assertTrue("Expected Solved for '$input' but got $outcome", outcome is SolveOutcome.Solved)
        val solved = outcome as SolveOutcome.Solved
        assertEquals("Expected CALCULUS category for '$input'", MathCategory.CALCULUS, solved.category)
        assertTrue("Expected non-empty steps for '$input'", solved.steps.isNotEmpty())
        return solved
    }

    @Test
    fun differentiationCoversPowerSumProductQuotientChainTrigExpLogAndSecondDerivative() = runTest {
        // Core prompt examples
        val d1 = solveOk("d/dx(x^3)")
        assertEquals("3x^2", d1.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, d1.verification.status)

        val d2 = solveOk("d/dx(5x^2 + 3x - 7)")
        assertEquals("10x + 3", d2.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, d2.verification.status)

        val d3 = solveOk("d/dx(sin(x))")
        assertEquals("cos(x)", d3.finalAnswer)
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, d3.verification.status)

        val d4 = solveOk("d/dx(x*sin(x))")
        assertEquals("sin(x) + x*cos(x)", d4.finalAnswer)
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, d4.verification.status)

        val d5 = solveOk("d/dx(ln(x))")
        assertEquals("1/x", d5.finalAnswer)
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, d5.verification.status)

        // Constant, variable & alternate syntaxes
        assertEquals("0", solveOk("d/dx(42)").finalAnswer)
        assertEquals("1", solveOk("d/dx(x)").finalAnswer)
        assertEquals("2x + 3", solveOk("differentiate(x^2 + 3x)").finalAnswer)
        assertEquals("3t^2", solveOk("diff(t^3, t)").finalAnswer)

        // Quotient rule, Chain rule, Exponential, Log base 10, Trig, Square root
        val quot = solveOk("d/dx((x^2 + 1)/(x - 1))")
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, quot.verification.status)
        assertTrue(quot.steps.any { it.title.contains("Quotient Rule") })

        val chain = solveOk("d/dx(sin(3x^2))")
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, chain.verification.status)
        assertTrue(chain.steps.any { it.title.contains("Chain Rule") })

        val expRule = solveOk("d/dx(e^(2x))")
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, expRule.verification.status)

        val genExp = solveOk("d/dx(2^x)")
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, genExp.verification.status)

        val tanRule = solveOk("d/dx(tan(x))")
        assertEquals("sec(x)^2", tanRule.finalAnswer)
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, tanRule.verification.status)

        val sqrtRule = solveOk("d/dx(sqrt(x))")
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, sqrtRule.verification.status)

        // Second derivative
        val d2nd = solveOk("d^2/dx^2(x^4)")
        assertEquals("12x^2", d2nd.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, d2nd.verification.status)

        // Independent verifier MUST reject a deliberately wrong derivative
        val wrongPolyCheck = diffSolver.verifyDerivative(
            original = CalcParser.parse("x^3"),
            candidate = CalcParser.parse("2x^2"),
            variable = "x"
        )
        assertEquals(VerificationStatus.NOT_VERIFIED, wrongPolyCheck.status)

        val wrongTrigCheck = diffSolver.verifyDerivative(
            original = CalcParser.parse("sin(x)"),
            candidate = CalcParser.parse("-cos(x)"),
            variable = "x"
        )
        assertEquals(VerificationStatus.NOT_VERIFIED, wrongTrigCheck.status)
    }

    @Test
    fun integrationCoversIndefiniteDefiniteConstantsDomainChecksAndUnsupported() = runTest {
        // Core prompt examples
        val i1 = solveOk("integrate(x^2)")
        assertEquals("x^3/3 + C", i1.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, i1.verification.status)

        val i2 = solveOk("integrate(3x^2 + 2x)")
        assertEquals("x^3 + x^2 + C", i2.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, i2.verification.status)

        val i3 = solveOk("integrate(cos(x))")
        assertEquals("sin(x) + C", i3.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, i3.verification.status)

        val i4 = solveOk("integrate(2x, 0, 3)")
        assertEquals("9", i4.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, i4.verification.status)

        // Constant, trig, exponential, logarithmic forms & Unicode ∫ syntax
        assertEquals("5x + C", solveOk("integrate(5)").finalAnswer)
        assertEquals("-cos(x) + C", solveOk("integrate(sin(x))").finalAnswer)

        val logInt = solveOk("integrate(1/x)")
        assertEquals("ln|x| + C", logInt.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, logInt.verification.status)

        val linLog = solveOk("integrate(1/(2x + 3))")
        assertTrue(linLog.finalAnswer.contains("ln|2x + 3|") && linLog.finalAnswer.endsWith("+ C"))
        assertNotEquals(VerificationStatus.NOT_VERIFIED, linLog.verification.status)

        val expInt = solveOk("integrate(e^(3x))")
        assertTrue(expInt.finalAnswer.endsWith("+ C"))
        assertNotEquals(VerificationStatus.NOT_VERIFIED, expInt.verification.status)

        val unicodeInt = solveOk("∫(x^2) dx")
        assertEquals("x^3/3 + C", unicodeInt.finalAnswer)

        // Definite polynomial with fractional result & definite trig integral
        val defFrac = solveOk("integrate(x^2, 0, 2)")
        assertEquals("8/3", defFrac.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, defFrac.verification.status)

        val defSin = solveOk("integrate(sin(x), 0, pi)")
        assertEquals("2", defSin.finalAnswer)
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, defSin.verification.status)

        // Improper definite integral with interior pole MUST fail safely
        val improper = solver.solve(MathProblemRequest("integrate(1/x, -1, 1)"))
        assertTrue("Expected INVALID_INPUT for improper integral, got $improper",
            improper is SolveOutcome.Failure && improper.status == SolveStatus.INVALID_INPUT)

        // Non-elementary / unsupported integrals MUST return UNSUPPORTED_OPERATION
        val unsupported1 = solver.solve(MathProblemRequest("integrate(e^(x^2))"))
        assertTrue(unsupported1 is SolveOutcome.Failure && unsupported1.status == SolveStatus.UNSUPPORTED_OPERATION)

        val unsupported2 = solver.solve(MathProblemRequest("integrate(sin(x)/x)"))
        assertTrue(unsupported2 is SolveOutcome.Failure && unsupported2.status == SolveStatus.UNSUPPORTED_OPERATION)
    }

    @Test
    fun limitsCoverDirectFactoringOneSidedAsymptotesTrigInfinityAndUnsupported() = runTest {
        // Core prompt example (0/0 rational factor cancellation)
        val l1 = solveOk("limit((x^2 - 1)/(x - 1), x -> 1)")
        assertEquals("2", l1.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, l1.verification.status)

        // Higher-degree 0/0 factoring
        val lCube = solveOk("limit((x^3 - 8)/(x - 2), x -> 2)")
        assertEquals("12", lCube.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, lCube.verification.status)

        // Direct substitution (polynomial & rational with nonzero denominator)
        assertEquals("9", solveOk("limit(3x^2 - 2x + 1, x -> 2)").finalAnswer)
        assertEquals("3/4", solveOk("limit((2x + 1)/(x + 3), x -> 1)").finalAnswer)

        // One-sided & vertical asymptotes
        assertEquals("+∞", solveOk("limit(1/x, x -> 0+)").finalAnswer)
        assertEquals("-∞", solveOk("limit(1/x, x -> 0-)").finalAnswer)
        assertEquals("+∞", solveOk("limit(1/x^2, x -> 0)").finalAnswer)

        val dneAsymptote = solveOk("limit(1/x, x -> 0)")
        assertEquals(SolveStatus.NO_SOLUTION, dneAsymptote.status)
        assertTrue(dneAsymptote.finalAnswer.contains("Does Not Exist"))

        // One-sided domain boundaries & absolute-value jump
        assertEquals("0", solveOk("limit(sqrt(x), x -> 0+)").finalAnswer)
        assertEquals(SolveStatus.NO_SOLUTION, solveOk("limit(sqrt(x), x -> 0-)").status)
        assertEquals("-∞", solveOk("limit(ln(x), x -> 0+)").finalAnswer)
        assertEquals("1", solveOk("limit(|x|/x, x -> 0+)").finalAnswer)
        assertEquals("-1", solveOk("limit(|x|/x, x -> 0-)").finalAnswer)
        assertEquals(SolveStatus.NO_SOLUTION, solveOk("limit(|x|/x, x -> 0)").status)

        // Fundamental trig, exp & log limits at 0
        assertEquals("1", solveOk("lim(sin(x)/x, x -> 0)").finalAnswer)
        assertEquals("3/2", solveOk("limit(sin(3x)/(2x), x -> 0)").finalAnswer)
        assertEquals("2", solveOk("limit(tan(2x)/x, x -> 0)").finalAnswer)
        assertEquals("1/2", solveOk("limit((1 - cos(x))/x^2, x -> 0)").finalAnswer)
        assertEquals("0", solveOk("limit((1 - cos(x))/x, x -> 0)").finalAnswer)
        assertEquals("1", solveOk("limit((e^x - 1)/x, x -> 0)").finalAnswer)
        assertEquals("1", solveOk("limit(ln(1 + x)/x, x -> 0)").finalAnswer)

        // Limits at ±∞
        assertEquals("3", solveOk("limit((3x^2 + 1)/(x^2 - 5), x -> inf)").finalAnswer)
        assertEquals("0", solveOk("limit((x + 1)/(x^2 + 1), x -> inf)").finalAnswer)
        assertEquals("-∞", solveOk("limit(x^3, x -> -inf)").finalAnswer)

        // Oscillating / unsupported indeterminate MUST NOT silently guess 0 or ∞
        val osc = solver.solve(MathProblemRequest("limit(sin(1/x), x -> 0)"))
        assertTrue("Expected UNSUPPORTED_OPERATION for sin(1/x), got $osc",
            osc is SolveOutcome.Failure && osc.status == SolveStatus.UNSUPPORTED_OPERATION)
    }

    @Test
    fun applicationsCoverTangentLineExtremaMonotonicityAndRatesOfChange() = runTest {
        // Tangent line at x = 3 for f(x) = x^2 + 2x -> (3, 15), slope 8, y = 8x - 9
        val tan = solveOk("tangent_line(x^2 + 2x, 3)")
        assertEquals("y = 8x - 9", tan.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, tan.verification.status)

        // Critical points, local max/min, and increasing/decreasing intervals for cubic
        val ext = solveOk("extrema(x^3 - 3x^2 - 9x + 5)")
        assertEquals(VerificationStatus.VERIFIED, ext.verification.status)
        assertTrue("Expected Local Maximum at x = -1 in '${ext.finalAnswer}'",
            ext.finalAnswer.contains("x = -1") && ext.finalAnswer.contains("Local Maximum"))
        assertTrue("Expected Local Minimum at x = 3 in '${ext.finalAnswer}'",
            ext.finalAnswer.contains("x = 3") && ext.finalAnswer.contains("Local Minimum"))
        assertTrue(ext.alternateForms.any { it.contains("Increasing: (-∞, -1) ∪ (3, ∞)") })
        assertTrue(ext.alternateForms.any { it.contains("Decreasing: (-1, 3)") })

        // Inflection point fallback when f''(0) = 0
        val infl = solveOk("critical_points(x^3)")
        assertTrue("Expected Inflection Point in '${infl.finalAnswer}'", infl.finalAnswer.contains("Inflection Point"))

        // Instantaneous & average rate of change
        val inst = solveOk("rate_of_change(x^2 + 3x, 4)")
        assertEquals("11", inst.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, inst.verification.status)

        val avg = solveOk("avg_rate_of_change(x^2, 1, 4)")
        assertEquals("5", avg.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, avg.verification.status)

        // Zero-width interval rejected safely
        val zeroWidth = solver.solve(MathProblemRequest("avg_rate_of_change(x^2, 2, 2)"))
        assertTrue(zeroWidth is SolveOutcome.Failure && zeroWidth.status == SolveStatus.INVALID_INPUT)

        // Degree > 3 rejected honestly
        val deg4 = solver.solve(MathProblemRequest("extrema(x^4 - 2x^2)"))
        assertTrue(deg4 is SolveOutcome.Failure && deg4.status == SolveStatus.UNSUPPORTED_OPERATION)
    }

    @Test
    fun safetyGuardsAmbiguityPartialRejectionAndThroughputBoundsHold() = runTest {
        // Partial derivatives honestly unsupported
        val p1 = solver.solve(MathProblemRequest("∂/∂x(x^2 * y)"))
        assertTrue(p1 is SolveOutcome.Failure && p1.status == SolveStatus.UNSUPPORTED_OPERATION)
        val p2 = solver.solve(MathProblemRequest("partial(x^2 * y, x)"))
        assertTrue(p2 is SolveOutcome.Failure && p2.status == SolveStatus.UNSUPPORTED_OPERATION)

        // Multi-variable without specifying variable -> AMBIGUOUS_INPUT
        val amb = solver.solve(MathProblemRequest("differentiate(x^2 + y^2)"))
        assertTrue(amb is SolveOutcome.Failure && amb.status == SolveStatus.AMBIGUOUS_INPUT)

        // Missing limit target -> INVALID_INPUT
        val noTarget = solver.solve(MathProblemRequest("limit(x)"))
        assertTrue(noTarget is SolveOutcome.Failure && noTarget.status == SolveStatus.INVALID_INPUT)

        // Deep nesting & oversized input fail gracefully without StackOverflowError
        val deep = "d/dx(" + "(".repeat(60) + "x" + ")".repeat(60) + ")"
        val deepRes = solver.solve(MathProblemRequest(deep))
        assertTrue(deepRes is SolveOutcome.Failure && deepRes.status == SolveStatus.INVALID_INPUT)

        val tooLong = "d/dx(" + "x+".repeat(260) + "x)"
        val longRes = solver.solve(MathProblemRequest(tooLong))
        assertTrue(longRes is SolveOutcome.Failure && longRes.status == SolveStatus.INVALID_INPUT)

        // Performance smoke benchmark: 50 mixed calculus evaluations complete quickly (< 2s)
        val workload = listOf(
            "d/dx(5x^2 + 3x - 7)",
            "d/dx(x*sin(x))",
            "integrate(3x^2 + 2x)",
            "integrate(2x, 0, 3)",
            "limit((x^2 - 1)/(x - 1), x -> 1)",
            "tangent_line(x^2 + 2x, 3)",
            "extrema(x^3 - 3x^2 - 9x + 5)"
        )
        val startMs = System.currentTimeMillis()
        repeat(50) { i ->
            val out = solver.solve(MathProblemRequest(workload[i % workload.size]))
            assertTrue(out is SolveOutcome.Solved)
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        assertTrue("50 calculus solves should finish well under 2000ms, took ${elapsedMs}ms", elapsedMs < 2000L)
    }
}
