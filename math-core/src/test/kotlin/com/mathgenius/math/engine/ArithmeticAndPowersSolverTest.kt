package com.mathgenius.math.engine

import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.VerificationStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArithmeticAndPowersSolverTest {

    private val solver = OfflineMathematicsSolver()

    private suspend fun solveOk(expr: String): SolveOutcome.Solved {
        val outcome = solver.solve(MathProblemRequest(expr))
        assertTrue("Expected Solved for '$expr' but got $outcome", outcome is SolveOutcome.Solved)
        return outcome as SolveOutcome.Solved
    }

    @Test
    fun requiredArithmeticCasesProduceExactVerifiedAnswers() = runTest {
        val r1 = solveOk("2+3*4")
        assertEquals("14", r1.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, r1.verification.status)
        assertTrue(r1.steps.size >= 3)

        val r2 = solveOk("(2+3)*4")
        assertEquals("20", r2.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, r2.verification.status)

        val r3 = solveOk("10/2+5")
        assertEquals("10", r3.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, r3.verification.status)

        val r4 = solveOk("-5+8")
        assertEquals("3", r4.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, r4.verification.status)
    }

    @Test
    fun nestedParenthesesNegativeNumbersAndDecimalPrecision() = runTest {
        assertEquals("11", solveOk("((2+3)*(6-4))+1").finalAnswer)
        assertEquals("0.3", solveOk("0.1+0.2").finalAnswer)
        assertEquals("6.3", solveOk("1.5*4.2").finalAnswer)
        assertEquals("-9.25", solveOk("-12.5+3.25").finalAnswer)
        assertEquals("-15", solveOk("-(7+8)").finalAnswer)
        assertEquals("1999999999999999998", solveOk("999999999999999999*2").finalAnswer)
    }

    @Test
    fun powersNegativeExponentsAndRootsWorkAccurately() = runTest {
        assertEquals("8", solveOk("2^3").finalAnswer)
        assertEquals("5", solveOk("sqrt(25)").finalAnswer)
        assertEquals("25", solveOk("3^2+4^2").finalAnswer)

        val negPow = solveOk("2^-3")
        assertEquals("1/8", negPow.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, negPow.verification.status)
        assertTrue(negPow.steps.any { it.operation == "NEGATIVE_EXPONENT_RULE" })

        assertEquals("1", solveOk("5^0").finalAnswer)
        assertEquals("9", solveOk("(-3)^2").finalAnswer)
        assertEquals("-9", solveOk("-3^2").finalAnswer)
        assertEquals("512", solveOk("2^3^2").finalAnswer)

        // Cube roots and radical simplification
        assertEquals("3", solveOk("cbrt(27)").finalAnswer)
        assertEquals("-2", solveOk("cbrt(-8)").finalAnswer)

        val rad72 = solveOk("sqrt(72)")
        assertEquals("6√2", rad72.finalAnswer)
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, rad72.verification.status)
        assertTrue(rad72.alternateForms.any { it.contains("8.485281") })

        val likeRadicals = solveOk("sqrt(50)+sqrt(18)")
        assertEquals("8√2", likeRadicals.finalAnswer)

        val cubeRad = solveOk("cbrt(54)")
        assertEquals("3∛2", cubeRad.finalAnswer)

        val imagRoot = solveOk("sqrt(-9)")
        assertEquals("3i", imagRoot.finalAnswer)
        assertEquals(SolveStatus.SUCCESS, imagRoot.status)

        // Fractional exponents for roots
        assertEquals("4", solveOk("16^(1/2)").finalAnswer)
        assertEquals("3", solveOk("27^(1/3)").finalAnswer)
    }
}
