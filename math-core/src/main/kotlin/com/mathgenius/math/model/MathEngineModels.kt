package com.mathgenius.math.model

import com.mathgenius.math.geometry.GeometryDiagramData
import com.mathgenius.math.geometry.NumberLineData

/**
 * Input contract passed from the UI or OCR pipeline into the offline mathematics engine.
 */
data class MathProblemRequest(
    val rawInput: String,
    val normalizedExpression: String = rawInput,
    val categoryHint: MathCategory? = null
)

/**
 * Structured representation produced by [com.mathgenius.math.contract.QuestionParser]
 * before symbolic or numeric solving begins.
 */
data class ParsedQuestion(
    val originalInput: String,
    val normalizedExpression: String,
    val detectedCategory: MathCategory,
    val tokens: List<String>,
    val metadata: Map<String, String> = emptyMap()
)

/**
 * Individual pedagogical step associated with a concrete mathematical operation.
 */
data class MathStep(
    val stepNumber: Int,
    val title: String,
    val explanation: String,
    val expressionBefore: String? = null,
    val expressionAfter: String,
    val operation: String = "TRANSFORM",
    val formula: String? = null
) {
    /** Convenience alias for the primary expression displayed at this step. */
    val expression: String get() = expressionAfter
}

/**
 * Independent verification status returned by [com.mathgenius.math.contract.AnswerVerifier].
 *
 * Answers are never marked [VERIFIED] merely because the solver produced them.
 */
enum class VerificationStatus(val displayLabel: String) {
    VERIFIED("Verified"),
    APPROXIMATELY_VERIFIED("Approximately Verified"),
    NOT_VERIFIED("Not Verified"),
    UNABLE_TO_VERIFY("Unable to Verify")
}

data class VerificationResult(
    val status: VerificationStatus,
    val method: String = "Independent Check",
    val checkExpression: String? = null,
    val confidenceScore: Double? = null,
    val details: String
)

/**
 * Structured result statuses exposed to the UI without parsing free-form error text.
 */
enum class SolveStatus(val displayLabel: String) {
    SUCCESS("Solved"),
    INVALID_INPUT("Invalid Input"),
    UNSUPPORTED_OPERATION("Unsupported Operation"),
    NO_SOLUTION("No Solution"),
    INFINITE_SOLUTIONS("Infinite Solutions"),
    MULTIPLE_SOLUTIONS("Multiple Solutions"),
    AMBIGUOUS_INPUT("Ambiguous Input"),
    INTERNAL_ERROR("Internal Error")
}

/**
 * Sealed outcome returned by [com.mathgenius.math.contract.MathematicsSolver].
 */
sealed interface SolveOutcome {
    val status: SolveStatus

    data class Solved(
        override val status: SolveStatus = SolveStatus.SUCCESS,
        val finalAnswer: String,
        val alternateForms: List<String> = emptyList(),
        val normalizedExpression: String,
        val category: MathCategory,
        val solvingMode: SolvingMode,
        val steps: List<MathStep>,
        val verification: VerificationResult,
        val structuredRoots: List<String> = emptyList(),
        val geometryDiagram: GeometryDiagramData? = null,
        val numberLine: NumberLineData? = null,
        val givenSummary: List<String> = emptyList(),
        val unknownSummary: String? = null
    ) : SolveOutcome

    data class Failure(
        override val status: SolveStatus,
        val title: String,
        val reason: String,
        val position: Int? = null,
        val suggestion: String? = null
    ) : SolveOutcome

    data class EngineUnavailable(
        val phaseLabel: String,
        val message: String,
        val capturedExpression: String
    ) : SolveOutcome {
        override val status: SolveStatus = SolveStatus.UNSUPPORTED_OPERATION
    }
}
