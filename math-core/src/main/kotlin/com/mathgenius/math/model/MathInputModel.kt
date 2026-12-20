package com.mathgenius.math.model

/**
 * Discrete keypad tokens supported by the mathematical expression input.
 */
enum class MathInputToken(
    val displayText: String,
    val insertText: String = displayText,
    val accessibilityLabel: String = displayText
) {
    DIGIT_0("0", accessibilityLabel = "Zero"),
    DIGIT_1("1", accessibilityLabel = "One"),
    DIGIT_2("2", accessibilityLabel = "Two"),
    DIGIT_3("3", accessibilityLabel = "Three"),
    DIGIT_4("4", accessibilityLabel = "Four"),
    DIGIT_5("5", accessibilityLabel = "Five"),
    DIGIT_6("6", accessibilityLabel = "Six"),
    DIGIT_7("7", accessibilityLabel = "Seven"),
    DIGIT_8("8", accessibilityLabel = "Eight"),
    DIGIT_9("9", accessibilityLabel = "Nine"),
    DECIMAL(".", accessibilityLabel = "Decimal point"),
    ADD("+", accessibilityLabel = "Plus"),
    SUBTRACT("−", accessibilityLabel = "Minus"),
    MULTIPLY("×", accessibilityLabel = "Multiply"),
    DIVIDE("÷", accessibilityLabel = "Divide"),
    LEFT_PAREN("(", accessibilityLabel = "Open parenthesis"),
    RIGHT_PAREN(")", accessibilityLabel = "Close parenthesis"),
    POWER("^", accessibilityLabel = "Power"),
    SQUARE_ROOT("√", insertText = "√(", accessibilityLabel = "Square root"),
    CUBE_ROOT("∛", insertText = "∛(", accessibilityLabel = "Cube root"),
    VARIABLE_X("x", accessibilityLabel = "Variable x"),
    EQUALS("=", accessibilityLabel = "Equals"),
    PERCENT("%", accessibilityLabel = "Percent"),
    SQUARED("x²", insertText = "x^2", accessibilityLabel = "x squared")
}

/**
 * UI-independent mathematical input state containing the displayed expression
 * and the active cursor/selection range.
 */
data class MathExpressionInput(
    val rawText: String = "",
    val selectionStart: Int = 0,
    val selectionEnd: Int = 0
) {
    init {
        require(selectionStart in 0..rawText.length) {
            "selectionStart ($selectionStart) out of bounds for length ${rawText.length}"
        }
        require(selectionEnd in 0..rawText.length) {
            "selectionEnd ($selectionEnd) out of bounds for length ${rawText.length}"
        }
    }

    val isEmpty: Boolean get() = rawText.isEmpty()
    val isBlank: Boolean get() = rawText.isBlank()
    val hasSelection: Boolean get() = selectionStart != selectionEnd
    val minSelection: Int get() = minOf(selectionStart, selectionEnd)
    val maxSelection: Int get() = maxOf(selectionStart, selectionEnd)

    /**
     * Converts visual mathematical typography into an ASCII-friendly canonical
     * expression string suitable for the offline lexer and parser.
     */
    val canonicalExpression: String
        get() = rawText
            .replace("×", "*")
            .replace("·", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("–", "-")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("√(", "sqrt(")
            .replace("√", "sqrt")
            .replace("∛(", "cbrt(")
            .replace("∛", "cbrt")
            .trim()
}

/**
 * Lightweight pre-submission structural feedback for input validation.
 */
sealed interface InputValidationResult {
    data object Valid : InputValidationResult
    data class Empty(val message: String) : InputValidationResult
    data class UnbalancedParentheses(val message: String) : InputValidationResult
}

/**
 * Pure-Kotlin cursor-aware mathematical expression editor.
 */
object MathExpressionBuffer {

    fun insert(
        state: MathExpressionInput,
        token: MathInputToken
    ): MathExpressionInput = insertText(state, token.insertText)

    fun insertText(
        state: MathExpressionInput,
        textToInsert: String
    ): MathExpressionInput {
        if (textToInsert.isEmpty()) return state
        val start = state.minSelection
        val end = state.maxSelection
        val updated = buildString(state.rawText.length - (end - start) + textToInsert.length) {
            append(state.rawText, 0, start)
            append(textToInsert)
            append(state.rawText, end, state.rawText.length)
        }
        val nextCursor = start + textToInsert.length
        return MathExpressionInput(
            rawText = updated,
            selectionStart = nextCursor,
            selectionEnd = nextCursor
        )
    }

    /**
     * Deletes the active selection if non-empty; otherwise deletes immediately
     * before the cursor, treating `√(` and `∛(` prefixes as single editable units.
     */
    fun backspace(state: MathExpressionInput): MathExpressionInput {
        if (state.rawText.isEmpty()) return state

        if (state.hasSelection) {
            val start = state.minSelection
            val end = state.maxSelection
            val updated = state.rawText.removeRange(start, end)
            return MathExpressionInput(
                rawText = updated,
                selectionStart = start,
                selectionEnd = start
            )
        }

        val cursor = state.selectionStart
        if (cursor == 0) return state

        val deleteCount = if (
            cursor >= 2 &&
            (state.rawText.substring(cursor - 2, cursor) == "√(" ||
                state.rawText.substring(cursor - 2, cursor) == "∛(")
        ) {
            2
        } else {
            1
        }
        val deleteFrom = cursor - deleteCount
        val updated = state.rawText.removeRange(deleteFrom, cursor)
        return MathExpressionInput(
            rawText = updated,
            selectionStart = deleteFrom,
            selectionEnd = deleteFrom
        )
    }

    fun clear(): MathExpressionInput = MathExpressionInput()

    fun moveCursor(
        state: MathExpressionInput,
        start: Int,
        end: Int = start
    ): MathExpressionInput {
        val maxIndex = state.rawText.length
        return state.copy(
            selectionStart = start.coerceIn(0, maxIndex),
            selectionEnd = end.coerceIn(0, maxIndex)
        )
    }

    fun moveCursorLeft(state: MathExpressionInput): MathExpressionInput {
        val target = if (state.hasSelection) {
            state.minSelection
        } else {
            (state.selectionStart - 1).coerceAtLeast(0)
        }
        return state.copy(selectionStart = target, selectionEnd = target)
    }

    fun moveCursorRight(state: MathExpressionInput): MathExpressionInput {
        val target = if (state.hasSelection) {
            state.maxSelection
        } else {
            (state.selectionEnd + 1).coerceAtMost(state.rawText.length)
        }
        return state.copy(selectionStart = target, selectionEnd = target)
    }

    fun syncFromExternalEdit(
        text: String,
        selectionStart: Int,
        selectionEnd: Int
    ): MathExpressionInput {
        val clampedStart = selectionStart.coerceIn(0, text.length)
        val clampedEnd = selectionEnd.coerceIn(0, text.length)
        return MathExpressionInput(
            rawText = text,
            selectionStart = clampedStart,
            selectionEnd = clampedEnd
        )
    }

    fun validateForSubmission(state: MathExpressionInput): InputValidationResult {
        if (state.isBlank) {
            return InputValidationResult.Empty("Enter a mathematical expression or equation to solve.")
        }
        var openCount = 0
        for (ch in state.rawText) {
            when (ch) {
                '(' -> openCount++
                ')' -> {
                    openCount--
                    if (openCount < 0) {
                        return InputValidationResult.UnbalancedParentheses(
                            "There is an extra closing parenthesis ')' in your expression."
                        )
                    }
                }
            }
        }
        if (openCount > 0) {
            val plural = if (openCount == 1) "parenthesis" else "parentheses"
            return InputValidationResult.UnbalancedParentheses(
                "Add $openCount closing $plural ')' to balance your expression."
            )
        }
        return InputValidationResult.Valid
    }
}
