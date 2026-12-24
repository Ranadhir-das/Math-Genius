package com.mathgenius.math.ocr

import com.mathgenius.math.engine.OfflineMathematicsSolver
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MathOcrPostProcessorTest {

    private val postProcessor = MathOcrPostProcessor()
    private val solver = OfflineMathematicsSolver()

    @Test
    fun normalizesUnicodeMathSymbolsFractionsAndNegativeNumbers() = runTest {
        val unicode = postProcessor.normalizePlainText("−5 + 8 × 2 ÷ 4")
        assertEquals("-5 + 8 × 2 ÷ 4", unicode.reconstructedExpression)
        assertTrue(unicode.isParserReady)

        val quad = postProcessor.normalizePlainText("x² − 5x + 6 = 0")
        assertEquals("x^2 - 5x + 6 = 0", quad.reconstructedExpression)
        assertTrue(quad.isParserReady)

        val unicodeFrac = postProcessor.normalizePlainText("½ + ¾")
        assertEquals("1/2 + 3/4", unicodeFrac.reconstructedExpression)
        assertTrue(unicodeFrac.isParserReady)

        val root = postProcessor.normalizePlainText("√25 + ∛27")
        assertEquals("√(25) + ∛(27)", root.reconstructedExpression)
        assertTrue(root.isParserReady)
        val solved = solver.solve(MathProblemRequest(root.reconstructedExpression)) as SolveOutcome.Solved
        assertEquals("8", solved.finalAnswer)
    }

    @Test
    fun reconstructsSuperscriptsAndSubscriptsFrom2DSymbolGeometry() = runTest {
        // Simulates ML Kit returning "x", raised smaller "2", "+", "3", "x", "=", "10"
        val symbols = listOf(
            OcrSymbol("x", OcrBox(10f, 30f, 34f, 70f), 0.96f),
            OcrSymbol("2", OcrBox(36f, 16f, 52f, 42f), 0.92f), // smaller & raised -> ^2
            OcrSymbol("+", OcrBox(64f, 36f, 84f, 64f), 0.95f),
            OcrSymbol("5", OcrBox(96f, 30f, 118f, 70f), 0.98f),
            OcrSymbol("x", OcrBox(120f, 30f, 144f, 70f), 0.95f),
            OcrSymbol("+", OcrBox(156f, 36f, 176f, 64f), 0.94f),
            OcrSymbol("6", OcrBox(188f, 30f, 210f, 70f), 0.97f),
            OcrSymbol("=", OcrBox(222f, 38f, 244f, 60f), 0.96f),
            OcrSymbol("0", OcrBox(256f, 30f, 278f, 70f), 0.97f)
        )
        val doc = OcrRawDocument(
            lines = listOf(
                OcrLine(
                    text = "x2 + 5x + 6 = 0",
                    box = OcrBox(10f, 16f, 278f, 70f),
                    confidence = 0.95f,
                    elements = listOf(OcrElement("x2+5x+6=0", OcrBox(10f, 16f, 278f, 70f), 0.95f, symbols))
                )
            ),
            imageWidth = 300,
            imageHeight = 100
        )

        val result = postProcessor.process(doc)
        assertTrue("Expected x^2 in '${result.reconstructedExpression}'", result.reconstructedExpression.contains("x^2"))
        assertTrue(result.detectedStructures.contains("Superscript exponent"))
        assertTrue(result.isParserReady)
        assertEquals(0.9555f, result.averageConfidence ?: 0f, 0.01f)

        // Subscript geometry detection
        val subSymbols = listOf(
            OcrSymbol("x", OcrBox(10f, 20f, 36f, 64f), 0.93f),
            OcrSymbol("1", OcrBox(38f, 48f, 54f, 76f), 0.91f), // smaller & lowered -> _1
            OcrSymbol("+", OcrBox(64f, 28f, 84f, 56f), 0.94f),
            OcrSymbol("3", OcrBox(96f, 20f, 118f, 64f), 0.95f)
        )
        val subDoc = OcrRawDocument(
            lines = listOf(
                OcrLine(
                    text = "x1 + 3",
                    box = OcrBox(10f, 20f, 118f, 76f),
                    elements = listOf(OcrElement("x1+3", OcrBox(10f, 20f, 118f, 76f), 0.93f, subSymbols))
                )
            ),
            imageWidth = 200,
            imageHeight = 100
        )
        val subRes = postProcessor.process(subDoc)
        assertTrue(subRes.reconstructedExpression.contains("x_1"))
        assertTrue(subRes.warnings.any { it.code == OcrWarningCode.SUBSCRIPT_DETECTED })
        assertTrue(subRes.requiresUserReview)
    }

    @Test
    fun reconstructsStackedFractionUsingHorizontalBarHintAndTextBar() = runTest {
        // Case 1: Stacked fraction with horizontal bar detected in preprocessed binary image
        val docWithBarHint = OcrRawDocument(
            lines = listOf(
                OcrLine("x + 2", OcrBox(60f, 20f, 180f, 54f), confidence = 0.92f),
                OcrLine("4", OcrBox(105f, 74f, 135f, 108f), confidence = 0.94f)
            ),
            imageWidth = 240,
            imageHeight = 140,
            horizontalBars = listOf(HorizontalBarHint(OcrBox(50f, 61f, 190f, 66f)))
        )
        val res1 = postProcessor.process(docWithBarHint)
        assertEquals("(x + 2)/4", res1.reconstructedExpression)
        assertTrue(res1.detectedStructures.contains("Stacked fraction"))
        assertTrue(res1.isParserReady)

        // Case 2: Stacked fraction where OCR emitted a dash line between numerator & denominator
        val docWithDashLine = OcrRawDocument(
            lines = listOf(
                OcrLine("15", OcrBox(80f, 10f, 140f, 44f), confidence = 0.95f),
                OcrLine("—", OcrBox(70f, 50f, 150f, 58f), confidence = 0.88f),
                OcrLine("5", OcrBox(95f, 66f, 125f, 100f), confidence = 0.96f)
            ),
            imageWidth = 220,
            imageHeight = 120
        )
        val res2 = postProcessor.process(docWithDashLine)
        assertEquals("15/5", res2.reconstructedExpression)
        val solved = solver.solve(MathProblemRequest(res2.reconstructedExpression)) as SolveOutcome.Solved
        assertEquals("3", solved.finalAnswer)
    }

    @Test
    fun flagsVisualAmbiguitiesWithoutSilentlyMutatingUncertainExpressions() {
        // 1 vs l
        val ambigOne = postProcessor.normalizePlainText("l2 + 5")
        assertEquals("l2 + 5", ambigOne.reconstructedExpression)
        assertTrue(ambigOne.requiresUserReview)
        val oneWarn = ambigOne.warnings.firstOrNull { it.code == OcrWarningCode.AMBIGUOUS_ONE_VS_L }
        assertTrue(oneWarn != null && oneWarn.suggestedReplacement == "12 + 5")

        // 0 vs O
        val ambigZero = postProcessor.normalizePlainText("2O + 5")
        assertEquals("2O + 5", ambigZero.reconstructedExpression)
        assertTrue(ambigZero.requiresUserReview)
        val zeroWarn = ambigZero.warnings.firstOrNull { it.code == OcrWarningCode.AMBIGUOUS_ZERO_VS_O }
        assertTrue(zeroWarn != null && zeroWarn.suggestedReplacement == "20 + 5")

        // x vs multiply between digits
        val ambigMult = postProcessor.normalizePlainText("3 x 4")
        assertEquals("3 x 4", ambigMult.reconstructedExpression)
        assertTrue(ambigMult.requiresUserReview)
        val multWarn = ambigMult.warnings.firstOrNull { it.code == OcrWarningCode.AMBIGUOUS_X_VS_MULTIPLY }
        assertTrue(multWarn != null && multWarn.suggestedReplacement == "3 × 4")

        // V vs square root
        val ambigRoot = postProcessor.normalizePlainText("V25 + 1")
        assertEquals("V25 + 1", ambigRoot.reconstructedExpression)
        assertTrue(ambigRoot.requiresUserReview)
        val rootWarn = ambigRoot.warnings.firstOrNull { it.code == OcrWarningCode.SUSPECTED_RADICAL }
        assertTrue(rootWarn != null && rootWarn.suggestedReplacement == "√(25) + 1")
    }

    @Test
    fun handlesMultiLineExpressionsLowConfidenceAndEmptyInputSafely() {
        val multi = postProcessor.normalizePlainText("2x + 5 = 15\n3x + 7 = 22")
        assertEquals(2, multi.candidateLines.size)
        assertTrue(multi.warnings.any { it.code == OcrWarningCode.MULTI_LINE_DETECTED })
        assertTrue(multi.requiresUserReview)

        val lowConfDoc = OcrRawDocument(
            lines = listOf(OcrLine("2 + 3", OcrBox(0f, 0f, 100f, 30f), confidence = 0.52f)),
            imageWidth = 120,
            imageHeight = 40
        )
        val lowConf = postProcessor.process(lowConfDoc)
        assertEquals(0.52f, lowConf.averageConfidence ?: 0f, 0.001f)
        assertTrue(lowConf.warnings.any { it.code == OcrWarningCode.LOW_CONFIDENCE })
        assertTrue(lowConf.requiresUserReview)

        val empty = postProcessor.process(OcrRawDocument(emptyList(), 100, 100))
        assertEquals("", empty.reconstructedExpression)
        assertNull(empty.averageConfidence)
        assertFalse(empty.isParserReady)
        assertTrue(empty.requiresUserReview)
    }

    @Test
    fun preservesElementBoundariesWithoutSplittingMultiDigitNumbers() {
        // Real ML Kit often gives narrow glyph '1' a wider horizontal gap to '5' inside element "15".
        // Post-processor must NOT inject a space inside a single OCR element.
        val elem2x = OcrElement(
            text = "2x",
            box = OcrBox(10f, 30f, 60f, 70f),
            confidence = 0.90f,
            symbols = listOf(
                OcrSymbol("2", OcrBox(10f, 30f, 34f, 70f), 0.91f),
                OcrSymbol("x", OcrBox(36f, 38f, 60f, 70f), 0.89f)
            )
        )
        val elemPlus = OcrElement("+", OcrBox(78f, 38f, 98f, 62f), 0.92f)
        val elem5 = OcrElement("5", OcrBox(116f, 30f, 140f, 70f), 0.94f)
        val elemEq = OcrElement("=", OcrBox(158f, 42f, 180f, 58f), 0.91f)
        val elem15 = OcrElement(
            text = "15",
            box = OcrBox(198f, 30f, 260f, 70f),
            confidence = 0.90f,
            symbols = listOf(
                OcrSymbol("1", OcrBox(198f, 30f, 210f, 70f), 0.88f),
                OcrSymbol("5", OcrBox(234f, 30f, 260f, 70f), 0.92f) // 24px gap > 0.35 * 40px inside same element!
            )
        )
        val doc = OcrRawDocument(
            lines = listOf(
                OcrLine(
                    text = "2x + 5 = 15",
                    box = OcrBox(10f, 30f, 260f, 70f),
                    confidence = 0.91f,
                    elements = listOf(elem2x, elemPlus, elem5, elemEq, elem15)
                )
            ),
            imageWidth = 300,
            imageHeight = 100
        )

        val result = postProcessor.process(doc)
        assertEquals("2x + 5 = 15", result.reconstructedExpression)
        assertTrue(result.isParserReady)
    }

    @Test
    fun reconstructsSquareRootVinculumScopeAndSuperscriptsFromRealDeviceGeometryAndSolves() = runTest {
        // Reproduces exact pixel measurements from a real phone camera scan of `5 − √(3² + 4²)`:
        // ML Kit read the tall √ hook as 'V' and paired it with a wide vinculum bar over `3² + 4²`.
        val elem5 = OcrElement("5", OcrBox(45f, 89f, 88f, 149f), 0.96f, listOf(OcrSymbol("5", OcrBox(45f, 89f, 88f, 149f), 0.96f)))
        val elemMinus = OcrElement("-", OcrBox(123f, 118f, 189f, 123f), 0.85f, listOf(OcrSymbol("-", OcrBox(123f, 118f, 189f, 123f), 0.85f)))
        val elemV32 = OcrElement(
            text = "V32",
            box = OcrBox(226f, 58f, 380f, 160f),
            confidence = 0.72f,
            symbols = listOf(
                OcrSymbol("V", OcrBox(226f, 58f, 289f, 160f), 0.65f),
                OcrSymbol("3", OcrBox(307f, 82f, 343f, 143f), 0.90f),
                OcrSymbol("2", OcrBox(354f, 75f, 380f, 119f), 0.88f)
            )
        )
        val elemPlus = OcrElement("+", OcrBox(415f, 90f, 472f, 144f), 0.90f, listOf(OcrSymbol("+", OcrBox(415f, 90f, 472f, 144f), 0.90f)))
        val elem42 = OcrElement(
            text = "42",
            box = OcrBox(503f, 72f, 583f, 139f),
            confidence = 0.89f,
            symbols = listOf(
                OcrSymbol("4", OcrBox(503f, 78f, 548f, 139f), 0.92f),
                OcrSymbol("2", OcrBox(554f, 72f, 583f, 115f), 0.87f)
            )
        )

        val doc = OcrRawDocument(
            lines = listOf(
                OcrLine(
                    text = "5 - V32 + 42",
                    box = OcrBox(45f, 58f, 583f, 160f),
                    confidence = 0.85f,
                    elements = listOf(elem5, elemMinus, elemV32, elemPlus, elem42)
                )
            ),
            imageWidth = 601,
            imageHeight = 224,
            // Slightly tilted vinculum bar spanning from right edge of √ hook past 4²
            horizontalBars = listOf(HorizontalBarHint(OcrBox(284f, 43f, 601f, 54f)))
        )

        val result = postProcessor.process(doc)
        assertEquals("5 - √(3^2 + 4^2)", result.reconstructedExpression)
        assertTrue(result.detectedStructures.contains("Square root vinculum"))
        assertTrue(result.detectedStructures.contains("Superscript exponent"))
        assertTrue(result.isParserReady)

        // End-to-end offline deterministic solve & verification: 5 - √(9 + 16) = 5 - 5 = 0
        val solved = solver.solve(MathProblemRequest(result.reconstructedExpression)) as SolveOutcome.Solved
        assertEquals("0", solved.finalAnswer)
        assertEquals(com.mathgenius.math.model.VerificationStatus.VERIFIED, solved.verification.status)
    }

    @Test
    fun solverHandlesTrailingEqualsUnicodeNegativePowersAndRightImplicitMultiplication() = runTest {
        val trailingEq = solver.solve(MathProblemRequest("5 - √(3² + 4²) = ?")) as SolveOutcome.Solved
        assertEquals("0", trailingEq.finalAnswer)

        val trailingPlain = solver.solve(MathProblemRequest("2 + 3 × 4 =")) as SolveOutcome.Solved
        assertEquals("14", trailingPlain.finalAnswer)

        val negSuper = solver.solve(MathProblemRequest("2⁻³")) as SolveOutcome.Solved
        assertEquals("1/8", negSuper.finalAnswer)

        val multiDigitSuper = solver.solve(MathProblemRequest("2¹⁰")) as SolveOutcome.Solved
        assertEquals("1024", multiDigitSuper.finalAnswer)

        val rightImplicit = solver.solve(MathProblemRequest("(2+3)4")) as SolveOutcome.Solved
        assertEquals("20", rightImplicit.finalAnswer)
    }
}
