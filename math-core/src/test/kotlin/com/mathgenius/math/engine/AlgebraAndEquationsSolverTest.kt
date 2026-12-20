package com.mathgenius.math.engine

import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.VerificationStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlgebraAndEquationsSolverTest {

    private val solver = OfflineMathematicsSolver()

    private suspend fun solveOk(expr: String): SolveOutcome.Solved {
        val outcome = solver.solve(MathProblemRequest(expr))
        assertTrue("Expected Solved for '$expr' but got $outcome", outcome is SolveOutcome.Solved)
        return outcome as SolveOutcome.Solved
    }

    @Test
    fun algebraicSimplificationExpansionFactorizationAndSubstitution() = runTest {
        val simp = solveOk("3x + 5x - 2 + 7")
        assertEquals("8x + 5", simp.finalAnswer)
        assertEquals(MathCategory.ALGEBRA, simp.category)
        assertEquals(VerificationStatus.VERIFIED, simp.verification.status)

        val ratCoeff = solveOk("(1/2)x + (3/4)x")
        assertEquals("(5/4)x", ratCoeff.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, ratCoeff.verification.status)

        val exp1 = solveOk("2(x+3)")
        assertEquals("2x + 6", exp1.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, exp1.verification.status)

        val exp2 = solveOk("(x+2)(x+3)")
        assertEquals("x² + 5x + 6", exp2.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, exp2.verification.status)

        val fac1 = solveOk("factor x^2 - 5x + 6")
        assertTrue(fac1.finalAnswer == "(x - 2)(x - 3)" || fac1.finalAnswer == "(x - 3)(x - 2)")
        assertEquals(VerificationStatus.VERIFIED, fac1.verification.status)

        val fac2 = solveOk("factor x^2 - 9")
        assertTrue(fac2.finalAnswer == "(x - 3)(x + 3)" || fac2.finalAnswer == "(x + 3)(x - 3)")
        assertEquals(VerificationStatus.VERIFIED, fac2.verification.status)

        val fac3 = solveOk("factor 6x + 9")
        assertEquals("3(2x + 3)", fac3.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, fac3.verification.status)

        val sub1 = solveOk("2x + 3, x = 5")
        assertEquals("13", sub1.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, sub1.verification.status)

        val sub2 = solveOk("evaluate 3x^2 - 2x + 1 for x = 2")
        assertEquals("9", sub2.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, sub2.verification.status)

        // Exponent rules on monomials: product, power-of-power, quotient
        assertEquals("x^5", solveOk("x^2 * x^3").finalAnswer)
        assertEquals("x^6", solveOk("(x^2)^3").finalAnswer)
        assertEquals("3x²", solveOk("(6x^3)/(2x)").finalAnswer)
    }

    @Test
    fun linearEquationsCoverStandardParenthesesFractionsDecimalsNoSolutionAndInfinite() = runTest {
        val l1 = solveOk("2x+5=15")
        assertEquals(SolveStatus.SUCCESS, l1.status)
        assertEquals("x = 5", l1.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, l1.verification.status)

        val l2 = solveOk("3x+7=22")
        assertEquals(SolveStatus.SUCCESS, l2.status)
        assertEquals("x = 5", l2.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, l2.verification.status)
        assertTrue(l2.steps.size >= 4)
        assertTrue(l2.steps.any { it.operation == "SUBTRACT_BOTH_SIDES" })
        assertTrue(l2.steps.any { it.operation == "DIVIDE_BOTH_SIDES" })

        val lParen = solveOk("2(x+3)=4x-2")
        assertEquals("x = 4", lParen.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, lParen.verification.status)

        val lFrac = solveOk("(1/2)x+3=7")
        assertEquals("x = 8", lFrac.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, lFrac.verification.status)

        val lDec = solveOk("0.5x+1.5=4")
        assertEquals("x = 5", lDec.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, lDec.verification.status)

        val infinite = solveOk("2x+4=2x+4")
        assertEquals(SolveStatus.INFINITE_SOLUTIONS, infinite.status)
        assertEquals(VerificationStatus.VERIFIED, infinite.verification.status)

        val noSol = solveOk("2x+4=2x+5")
        assertEquals(SolveStatus.NO_SOLUTION, noSol.status)
        assertEquals(VerificationStatus.VERIFIED, noSol.verification.status)
    }

    @Test
    fun quadraticEquationsCoverTwoRealRepeatedIrrationalAndComplexRoots() = runTest {
        val q1 = solveOk("x²-5x+6=0")
        assertEquals(SolveStatus.MULTIPLE_SOLUTIONS, q1.status)
        assertEquals("x = 2, x = 3", q1.finalAnswer)
        assertEquals(listOf("x = 2", "x = 3"), q1.structuredRoots)
        assertEquals(VerificationStatus.VERIFIED, q1.verification.status)

        val qRepeated = solveOk("x²-4x+4=0")
        assertEquals(SolveStatus.SUCCESS, qRepeated.status)
        assertTrue(qRepeated.finalAnswer.contains("x = 2"))
        assertTrue(qRepeated.finalAnswer.contains("repeated", ignoreCase = true))
        assertEquals(VerificationStatus.VERIFIED, qRepeated.verification.status)

        val qComplex = solveOk("x²+1=0")
        assertEquals(SolveStatus.MULTIPLE_SOLUTIONS, qComplex.status)
        assertTrue(qComplex.finalAnswer.contains("No real roots", ignoreCase = true))
        assertTrue(qComplex.finalAnswer.contains("i"))
        assertEquals(VerificationStatus.VERIFIED, qComplex.verification.status)

        val qComplex2 = solveOk("x^2 + 2x + 5 = 0")
        assertEquals(SolveStatus.MULTIPLE_SOLUTIONS, qComplex2.status)
        assertTrue(qComplex2.finalAnswer.contains("-1 + 2i") && qComplex2.finalAnswer.contains("-1 - 2i"))
        assertEquals(VerificationStatus.VERIFIED, qComplex2.verification.status)

        val qIrrational = solveOk("x^2 - 2x - 1 = 0")
        assertEquals(SolveStatus.MULTIPLE_SOLUTIONS, qIrrational.status)
        assertTrue(qIrrational.finalAnswer.contains("√2"))
        assertTrue(qIrrational.steps.any { it.operation == "COMPLETE_THE_SQUARE" })
        assertEquals(VerificationStatus.APPROXIMATELY_VERIFIED, qIrrational.verification.status)

        val qNonMonic = solveOk("2x^2 + 5x - 3 = 0")
        assertEquals(SolveStatus.MULTIPLE_SOLUTIONS, qNonMonic.status)
        assertEquals("x = -3, x = 1/2", qNonMonic.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, qNonMonic.verification.status)
    }
}
