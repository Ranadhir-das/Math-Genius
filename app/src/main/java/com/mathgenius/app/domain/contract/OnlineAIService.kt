package com.mathgenius.app.domain.contract

import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.VerificationStatus

/**
 * Educational AI tutoring modes supported by `/api/v1/ai/explain-solution/`.
 */
enum class AiExplanationType(
    val apiCode: String,
    val label: String
) {
    EXPLAIN_STEP("EXPLAIN_STEP", "Explain This Step"),
    SIMPLER_LANGUAGE("SIMPLER_LANGUAGE", "Simpler Language"),
    WHY_FORMULA("WHY_FORMULA", "Why This Formula?"),
    ANOTHER_EXAMPLE("ANOTHER_EXAMPLE", "Another Example"),
    EXPLAIN_MISTAKE("EXPLAIN_MISTAKE", "Explain My Mistake"),
    GIVE_HINT("GIVE_HINT", "Give Me a Hint")
}

data class AiGivenValue(
    val name: String,
    val value: String
)

data class AiBackendHealth(
    val status: String,
    val service: String,
    val version: String,
    val apiVersion: String,
    val aiProvider: String,
    val aiModel: String,
    val aiConfigured: Boolean
)

data class UnderstandQuestionRequest(
    val question: String,
    val languageCode: String = "en",
    val categoryHint: MathCategory? = null
)

data class QuestionUnderstandingResult(
    val requestId: String,
    val recognizedQuestion: String,
    val mathematicalIntent: String,
    val structuredExpression: String?,
    val variables: List<String>,
    val givenValues: List<AiGivenValue>,
    val requiredOutput: String,
    val ambiguities: List<String>,
    val proposedSolutionStrategy: String,
    val explanation: String,
    val confidence: Float?,
    val requiresHumanConfirmation: Boolean,
    val localVerificationPossible: Boolean,
    val unsupportedReason: String?,
    val providerTag: String,
    val latencyMs: Int,
    val estimatedCostUsd: String
)

data class WordProblemRequest(
    val problemText: String,
    val languageCode: String = "en"
)

data class WordProblemInterpretationResult(
    val requestId: String,
    val recognizedQuestion: String,
    val mathematicalIntent: String,
    val givenValues: List<AiGivenValue>,
    val unknownVariables: List<String>,
    val formulatedExpression: String?,
    val stepPlan: List<String>,
    val explanation: String,
    val ambiguities: List<String>,
    val confidence: Float?,
    val requiresHumanConfirmation: Boolean,
    val localVerificationPossible: Boolean,
    val unsupportedReason: String?,
    val providerTag: String,
    val latencyMs: Int,
    val estimatedCostUsd: String
)

data class ExplainSolutionRequest(
    val question: String,
    val normalizedExpression: String,
    val finalAnswer: String,
    val verificationStatus: VerificationStatus,
    val steps: List<MathStep>,
    val requestType: AiExplanationType,
    val targetStepNumber: Int? = null,
    val studentAttempt: String? = null,
    val languageCode: String = "en"
)

data class EducationalExplanationResult(
    val requestId: String,
    val requestType: AiExplanationType,
    val title: String,
    val explanation: String,
    val keyTakeaway: String,
    val followUpHint: String?,
    val workedExample: String?,
    val verificationDisclaimer: String,
    val deterministicAuthorityPreserved: Boolean,
    val providerTag: String,
    val latencyMs: Int,
    val estimatedCostUsd: String
)

/**
 * Text-only OCR interpretation request.
 * Privacy invariant: NEVER contains raw camera images or binary image data.
 */
data class InterpretOcrRequest(
    val recognizedText: String,
    val candidateLines: List<String> = emptyList(),
    val ocrWarnings: List<String> = emptyList(),
    val languageCode: String = "en"
)

data class OcrInterpretationResult(
    val requestId: String,
    val originalOcrText: String,
    val interpretedQuestion: String,
    val mathematicalIntent: String,
    val proposedExpression: String?,
    val alternatives: List<String>,
    val detectedAmbiguities: List<String>,
    val explanation: String,
    val confidence: Float?,
    val requiresHumanConfirmation: Boolean,
    val localVerificationPossible: Boolean,
    val unsupportedReason: String?,
    val providerTag: String,
    val latencyMs: Int,
    val estimatedCostUsd: String
)

/**
 * Structured outcome returned by [OnlineAIService] so UI never parses free-form error strings.
 */
sealed interface OnlineAiResult<out T> {
    data class Success<T>(val data: T) : OnlineAiResult<T>
    data class NotConfigured(val message: String) : OnlineAiResult<Nothing>
    data class NetworkError(val message: String) : OnlineAiResult<Nothing>
    data class Timeout(val message: String) : OnlineAiResult<Nothing>
    data class RateLimited(val message: String, val retryAfterSeconds: Int? = null) : OnlineAiResult<Nothing>
    data class ServerError(
        val errorCode: String,
        val message: String,
        val httpCode: Int
    ) : OnlineAiResult<Nothing>
    data class InvalidResponse(val message: String) : OnlineAiResult<Nothing>
    data class Cancelled(val message: String = "AI request cancelled.") : OnlineAiResult<Nothing>
}

// Phase 1 compatibility aliases preserved cleanly
data class OnlineAiRequest(
    val question: String,
    val normalizedExpression: String,
    val categoryHint: MathCategory? = null,
    val languageCode: String = "en",
    val offlineAttemptSummary: String? = null
)

data class OnlineAiResponse(
    val finalAnswer: String,
    val explanation: String,
    val stepsJson: String,
    val providerTag: String
)

sealed interface OnlineAiOutcome {
    data class NotConfigured(val message: String) : OnlineAiOutcome
    data class Success(val response: OnlineAiResponse) : OnlineAiOutcome
    data class OfflineBlocked(val message: String) : OnlineAiOutcome
    data class Error(val message: String) : OnlineAiOutcome
}

/**
 * Optional online AI intelligence contract (Phase 4).
 *
 * ## Architectural Isolation Rule
 * Strictly separate from `:math-core`'s offline [com.mathgenius.math.contract.MathematicsSolver].
 * All API credentials remain exclusively on the Django backend; Android holds zero LLM keys.
 * All supported calculations and verification remain exclusively on-device in `:math-core`.
 */
interface OnlineAIService {
    suspend fun isAvailable(): Boolean
    suspend fun checkHealth(): OnlineAiResult<AiBackendHealth>
    suspend fun understandQuestion(
        request: UnderstandQuestionRequest
    ): OnlineAiResult<QuestionUnderstandingResult>
    suspend fun interpretWordProblem(
        request: WordProblemRequest
    ): OnlineAiResult<WordProblemInterpretationResult>
    suspend fun explainSolution(
        request: ExplainSolutionRequest
    ): OnlineAiResult<EducationalExplanationResult>
    suspend fun interpretOcr(
        request: InterpretOcrRequest
    ): OnlineAiResult<OcrInterpretationResult>

    suspend fun requestSolution(request: OnlineAiRequest): OnlineAiOutcome =
        OnlineAiOutcome.NotConfigured(
            "Use understandQuestion, interpretWordProblem, or explainSolution with local math-core verification."
        )
}
