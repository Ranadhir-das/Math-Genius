package com.mathgenius.app.domain.contract

import com.mathgenius.math.model.MathCategory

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
 * Optional online AI tutoring and complex-problem fallback contract (Phase 4).
 *
 * ## Architectural Isolation Rule
 * This contract is strictly separate from `:math-core`'s offline
 * [com.mathgenius.math.contract.MathematicsSolver]. The offline mathematics engine
 * never depends on [OnlineAIService] or network availability.
 *
 * ## Phase 1 Boundary
 * No cloud SDK, API keys, network permissions, or fake AI responses exist in Phase 1.
 */
interface OnlineAIService {
    suspend fun isAvailable(): Boolean
    suspend fun requestSolution(request: OnlineAiRequest): OnlineAiOutcome
}
