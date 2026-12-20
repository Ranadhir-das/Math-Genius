package com.mathgenius.math.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MathExpressionBufferTest {

    @Test
    fun insertTokensAtEndAdvancesCursorAndBuildsCanonicalString() {
        var state = MathExpressionInput()
        state = MathExpressionBuffer.insert(state, MathInputToken.SQUARE_ROOT)
        state = MathExpressionBuffer.insert(state, MathInputToken.DIGIT_1)
        state = MathExpressionBuffer.insert(state, MathInputToken.DIGIT_6)
        state = MathExpressionBuffer.insert(state, MathInputToken.RIGHT_PAREN)
        state = MathExpressionBuffer.insert(state, MathInputToken.ADD)
        state = MathExpressionBuffer.insert(state, MathInputToken.DIGIT_2)
        state = MathExpressionBuffer.insert(state, MathInputToken.POWER)
        state = MathExpressionBuffer.insert(state, MathInputToken.DIGIT_3)

        assertEquals("√(16)+2^3", state.rawText)
        assertEquals(9, state.selectionStart)
        assertEquals(9, state.selectionEnd)
        assertEquals("sqrt(16)+2^3", state.canonicalExpression)
    }

    @Test
    fun insertAtMiddleCursorPreservesSurroundingCharacters() {
        val initial = MathExpressionInput(
            rawText = "12+5",
            selectionStart = 2,
            selectionEnd = 2
        )

        val updated = MathExpressionBuffer.insert(initial, MathInputToken.MULTIPLY)

        assertEquals("12×+5", updated.rawText)
        assertEquals(3, updated.selectionStart)
        assertEquals("12*+5", updated.canonicalExpression)
    }

    @Test
    fun insertOverSelectionReplacesSelectedRange() {
        val initial = MathExpressionInput(
            rawText = "10+20+30",
            selectionStart = 3,
            selectionEnd = 5
        )

        val updated = MathExpressionBuffer.insert(initial, MathInputToken.DIGIT_9)

        assertEquals("10+9+30", updated.rawText)
        assertEquals(4, updated.selectionStart)
        assertEquals(4, updated.selectionEnd)
    }

    @Test
    fun backspaceRemovesSquareRootPrefixAsSingleUnit() {
        val initial = MathExpressionInput(
            rawText = "2+√(",
            selectionStart = 4,
            selectionEnd = 4
        )

        val updated = MathExpressionBuffer.backspace(initial)

        assertEquals("2+", updated.rawText)
        assertEquals(2, updated.selectionStart)
    }

    @Test
    fun backspaceRemovesSelectedSubstringAndNoOpsAtStart() {
        val selected = MathExpressionInput(
            rawText = "8÷4",
            selectionStart = 1,
            selectionEnd = 3
        )
        val afterSelectionDelete = MathExpressionBuffer.backspace(selected)
        assertEquals("8", afterSelectionDelete.rawText)
        assertEquals(1, afterSelectionDelete.selectionStart)

        val atStart = MathExpressionInput(rawText = "8", selectionStart = 0, selectionEnd = 0)
        assertEquals(atStart, MathExpressionBuffer.backspace(atStart))
    }

    @Test
    fun cursorMovementClampsWithinBoundsAndClearResetsState() {
        var state = MathExpressionInput(rawText = "4.5", selectionStart = 3, selectionEnd = 3)
        state = MathExpressionBuffer.moveCursorLeft(state)
        assertEquals(2, state.selectionStart)

        state = MathExpressionBuffer.moveCursorRight(state)
        state = MathExpressionBuffer.moveCursorRight(state)
        assertEquals(3, state.selectionStart)

        val cleared = MathExpressionBuffer.clear()
        assertTrue(cleared.isEmpty)
        assertEquals(0, cleared.selectionStart)
    }

    @Test
    fun validationDetectsEmptyUnbalancedAndValidExpressions() {
        assertTrue(
            MathExpressionBuffer.validateForSubmission(MathExpressionInput())
                is InputValidationResult.Empty
        )
        assertTrue(
            MathExpressionBuffer.validateForSubmission(
                MathExpressionInput("√(9+4", 5, 5)
            ) is InputValidationResult.UnbalancedParentheses
        )
        assertTrue(
            MathExpressionBuffer.validateForSubmission(
                MathExpressionInput("9+4)", 4, 4)
            ) is InputValidationResult.UnbalancedParentheses
        )
        assertEquals(
            InputValidationResult.Valid,
            MathExpressionBuffer.validateForSubmission(MathExpressionInput("√(9+4)", 6, 6))
        )
    }
}
