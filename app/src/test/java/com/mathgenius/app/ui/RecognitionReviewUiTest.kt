package com.mathgenius.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mathgenius.app.domain.contract.RecognizedQuestion
import com.mathgenius.app.ui.designsystem.theme.MathGeniusTheme
import com.mathgenius.app.ui.screens.scanner.RecognitionReviewContent
import com.mathgenius.app.ui.viewmodel.SolverFeedback
import com.mathgenius.math.engine.OfflineMathematicsSolver
import com.mathgenius.math.model.MathExpressionBuffer
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.ocr.MathOcrPostProcessor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class RecognitionReviewUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun recognitionReviewShowsWarningAppliesSuggestionAndSolvesWithPhase2Engine() {
        val postProcessor = MathOcrPostProcessor()
        val solver = OfflineMathematicsSolver()
        val ocrResult = postProcessor.normalizePlainText("l2 + 8")
        val recognized = RecognizedQuestion(
            extractedText = "l2 + 8",
            normalizedCandidate = ocrResult.reconstructedExpression,
            confidence = 0.72f,
            ocrResult = ocrResult,
            processingTimeMs = 42L
        )
        var lastSolvedExpression = ""

        composeRule.setContent {
            var editable by remember {
                val initial = ocrResult.reconstructedExpression
                mutableStateOf(
                    MathExpressionBuffer.syncFromExternalEdit(initial, initial.length, initial.length)
                )
            }
            var feedback by remember { mutableStateOf<SolverFeedback>(SolverFeedback.None) }

            MathGeniusTheme {
                RecognitionReviewContent(
                    capturedImage = null,
                    recognizedQuestion = recognized,
                    editableExpression = editable,
                    useSystemKeyboard = false,
                    hapticFeedbackEnabled = false,
                    solveFeedback = feedback,
                    onSelectCandidateLine = { line ->
                        editable = MathExpressionBuffer.syncFromExternalEdit(line, line.length, line.length)
                    },
                    onApplySuggestion = { suggestion ->
                        editable = MathExpressionBuffer.syncFromExternalEdit(
                            suggestion,
                            suggestion.length,
                            suggestion.length
                        )
                    },
                    onTokenClick = { token -> editable = MathExpressionBuffer.insert(editable, token) },
                    onExpressionValueChange = { text, start, end ->
                        editable = MathExpressionBuffer.syncFromExternalEdit(text, start, end)
                    },
                    onBackspace = { editable = MathExpressionBuffer.backspace(editable) },
                    onClearExpression = { editable = MathExpressionBuffer.clear() },
                    onMoveCursorLeft = { editable = MathExpressionBuffer.moveCursorLeft(editable) },
                    onMoveCursorRight = { editable = MathExpressionBuffer.moveCursorRight(editable) },
                    onToggleKeyboardMode = {},
                    onRecrop = {},
                    onRotateAndReRecognize = {},
                    onRetake = {},
                    onConfirmAndSolve = {
                        lastSolvedExpression = editable.rawText
                        val outcome = runBlocking {
                            solver.solve(
                                MathProblemRequest(
                                    rawInput = editable.rawText,
                                    normalizedExpression = editable.canonicalExpression
                                )
                            )
                        }
                        if (outcome is SolveOutcome.Solved) {
                            feedback = SolverFeedback.SolvedResult(outcome = outcome, savedSolutionId = 1L)
                        }
                    },
                    onDismissSolveFeedback = { feedback = SolverFeedback.None },
                    onOpenSolutionDetails = {}
                )
            }
        }

        // Ambiguity warning & suggestion chip must appear (never silently solved!)
        composeRule.onNodeWithText("Apply suggestion: 12 + 8").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Confirm & Continue to Solve").performScrollTo().assertIsDisplayed()

        // Apply suggestion and tap Solve
        composeRule.onNodeWithText("Apply suggestion: 12 + 8").performScrollTo().performClick()
        composeRule.onNodeWithText("Confirm & Continue to Solve").performScrollTo().performClick()

        assertEquals("12 + 8", lastSolvedExpression)
        composeRule.onNodeWithText("20").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Verified").performScrollTo().assertIsDisplayed()
    }
}
