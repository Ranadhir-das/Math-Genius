package com.mathgenius.math.engine

import com.mathgenius.math.engine.parser.OfflineQuestionParser
import com.mathgenius.math.engine.serialization.MathStepsJsonCodec
import com.mathgenius.math.engine.serialization.StoredSolutionPayload
import com.mathgenius.math.engine.verification.OfflineAnswerVerifier
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.VerificationResult
import com.mathgenius.math.model.VerificationStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserEdgeCasesAndVerificationTest {

    private val solver = OfflineMathematicsSolver()
    private val parser = OfflineQuestionParser()
    private val verifier = OfflineAnswerVerifier(parser)

    @Test
    fun invalidExpressionsDivisionByZeroAndMissingParenthesesFailSafely() = runTest {
        val invalidCases = listOf(
            "",
            "   ",
            "2+*3",
            "(2+3*4",
            "2+3)",
            "()",
            "sqrt()",
            "1=2=3",
            "5/0",
            "10/(4-4)",
            "0^-2",
            "2 @ 3",
            "2..5 + 1"
        )
        for (expr in invalidCases) {
            val outcome = solver.solve(MathProblemRequest(expr))
            assertTrue(
                "Expected Failure(INVALID_INPUT) for '$expr' but got $outcome",
                outcome is SolveOutcome.Failure && outcome.status == SolveStatus.INVALID_INPUT
            )
        }
    }

    @Test
    fun unsupportedOperationsReturnStructuredUnsupportedStatus() = runTest {
        val unsupportedCases = listOf(
            "integrate(e^(x^2))",
            "partial(x^2*y, x)",
            "limit(sin(1/x), x -> 0)",
            "sin(x) + cos(x) = 1",
            "x^3 - 1 = 0",
            "x + y = 5",
            "1/x + 2"
        )
        for (expr in unsupportedCases) {
            val outcome = solver.solve(MathProblemRequest(expr))
            assertTrue(
                "Expected Failure(UNSUPPORTED_OPERATION) for '$expr' but got $outcome",
                outcome is SolveOutcome.Failure && outcome.status == SolveStatus.UNSUPPORTED_OPERATION
            )
        }
    }

    @Test
    fun safetyGuardsPreventStackOverflowAndExponentOverflow() = runTest {
        val deepNested = "(".repeat(80) + "1" + ")".repeat(80)
        val deepResult = solver.solve(MathProblemRequest(deepNested))
        assertTrue(deepResult is SolveOutcome.Failure && deepResult.status == SolveStatus.INVALID_INPUT)

        val hugeExponent = solver.solve(MathProblemRequest("2^10000"))
        assertTrue(hugeExponent is SolveOutcome.Failure && hugeExponent.status == SolveStatus.INVALID_INPUT)

        val tooLong = "1+".repeat(300) + "1"
        val longResult = solver.solve(MathProblemRequest(tooLong))
        assertTrue(longResult is SolveOutcome.Failure && longResult.status == SolveStatus.INVALID_INPUT)
    }

    @Test
    fun independentVerifierRejectsIncorrectAnswers() = runTest {
        val parsedEq = parser.parse(MathProblemRequest("3x+7=22")).getOrThrow()
        val wrongEqCheck = verifier.verify(parsedEq, "x = 6")
        assertEquals(VerificationStatus.NOT_VERIFIED, wrongEqCheck.status)

        val rightEqCheck = verifier.verify(parsedEq, "x = 5")
        assertEquals(VerificationStatus.VERIFIED, rightEqCheck.status)

        val parsedArith = parser.parse(MathProblemRequest("2+3*4")).getOrThrow()
        assertEquals(VerificationStatus.NOT_VERIFIED, verifier.verify(parsedArith, "20").status)
        assertEquals(VerificationStatus.VERIFIED, verifier.verify(parsedArith, "14").status)

        val parsedAlg = parser.parse(MathProblemRequest("2(x+3)")).getOrThrow()
        assertEquals(VerificationStatus.NOT_VERIFIED, verifier.verify(parsedAlg, "2x+3").status)
        assertEquals(VerificationStatus.VERIFIED, verifier.verify(parsedAlg, "2x+6").status)
    }

    @Test
    fun stepsJsonCodecRoundTripsStructuredStepsAndVerification() {
        val payload = StoredSolutionPayload(
            status = SolveStatus.MULTIPLE_SOLUTIONS,
            alternateForms = listOf("Exact fraction: 1/2", "Decimal: 0.5"),
            verification = VerificationResult(
                status = VerificationStatus.VERIFIED,
                method = "Exact Equation Back-Substitution",
                checkExpression = "At x = 2: 0 = 0 ✓",
                details = "Verified both roots."
            ),
            steps = listOf(
                MathStep(
                    stepNumber = 1,
                    title = "Factor quadratic",
                    explanation = "Factor \"x² - 5x + 6\" over integers.",
                    expressionBefore = "x² - 5x + 6 = 0",
                    expressionAfter = "(x - 2)(x - 3) = 0",
                    operation = "FACTOR_QUADRATIC",
                    formula = "ax² + bx + c = (px + q)(rx + s)"
                )
            )
        )

        val json = MathStepsJsonCodec.encode(payload)
        val decoded = MathStepsJsonCodec.decode(json)

        assertEquals(payload.status, decoded.status)
        assertEquals(payload.alternateForms, decoded.alternateForms)
        assertEquals(payload.verification?.status, decoded.verification?.status)
        assertEquals(payload.verification?.checkExpression, decoded.verification?.checkExpression)
        assertEquals(1, decoded.steps.size)
        assertEquals(payload.steps.first(), decoded.steps.first())
    }
}
