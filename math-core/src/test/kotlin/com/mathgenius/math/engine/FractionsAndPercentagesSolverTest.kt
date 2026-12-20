package com.mathgenius.math.engine

import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.VerificationStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FractionsAndPercentagesSolverTest {

    private val solver = OfflineMathematicsSolver()

    private suspend fun solveOk(expr: String): SolveOutcome.Solved {
        val outcome = solver.solve(MathProblemRequest(expr))
        assertTrue("Expected Solved for '$expr' but got $outcome", outcome is SolveOutcome.Solved)
        return outcome as SolveOutcome.Solved
    }

    @Test
    fun requiredFractionArithmeticAndDivisionWorkExactly() = runTest {
        val f1 = solveOk("1/2+1/3")
        assertEquals("5/6", f1.finalAnswer)
        assertEquals(MathCategory.FRACTIONS, f1.category)
        assertEquals(VerificationStatus.VERIFIED, f1.verification.status)

        assertEquals("1/2", solveOk("3/4-1/4").finalAnswer)
        assertEquals("1/2", solveOk("2/3*3/4").finalAnswer)

        val fDiv = solveOk("1/2 divided by 1/4")
        assertEquals("2", fDiv.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, fDiv.verification.status)
    }

    @Test
    fun mixedFractionsSimplificationConversionsAndEquivalents() = runTest {
        val mixed = solveOk("1 1/2 + 2 1/4")
        assertEquals("15/4", mixed.finalAnswer)
        assertTrue(mixed.alternateForms.any { it.contains("3 3/4") })
        assertTrue(mixed.steps.any { it.operation == "CONVERT_MIXED_FRACTION" })
        assertEquals(VerificationStatus.VERIFIED, mixed.verification.status)

        val simplified = solveOk("simplify 12/18")
        assertEquals("2/3", simplified.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, simplified.verification.status)

        val decToFrac = solveOk("convert 0.75 to fraction")
        assertEquals("3/4", decToFrac.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, decToFrac.verification.status)

        val fracToDec = solveOk("convert 3/8 to decimal")
        assertEquals("0.375", fracToDec.finalAnswer)

        val equiv = solveOk("equivalent fractions of 2/3")
        assertEquals("4/6, 6/9, 8/12, 10/15", equiv.finalAnswer)
    }

    @Test
    fun percentagesIncreaseDecreaseOriginalValueAndConversions() = runTest {
        val p1 = solveOk("20% of 150")
        assertEquals("30", p1.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, p1.verification.status)

        val p2 = solveOk("10% increase of 200")
        assertEquals("220", p2.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, p2.verification.status)

        val p3 = solveOk("15% decrease of 200")
        assertEquals("170", p3.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, p3.verification.status)

        val origInc = solveOk("original value after 10% increase to 220")
        assertEquals("200", origInc.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, origInc.verification.status)

        val origDec = solveOk("original value of 170 after 15% decrease")
        assertEquals("200", origDec.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, origDec.verification.status)

        assertEquals("1/4", solveOk("convert 25% to fraction").finalAnswer)
        assertEquals("0.25", solveOk("convert 25% to decimal").finalAnswer)
        assertEquals("0.25", solveOk("25%").finalAnswer)
    }
}
