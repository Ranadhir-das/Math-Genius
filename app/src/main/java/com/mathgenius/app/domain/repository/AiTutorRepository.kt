package com.mathgenius.app.domain.repository

import com.mathgenius.app.domain.contract.AiBackendHealth
import com.mathgenius.app.domain.contract.EducationalExplanationResult
import com.mathgenius.app.domain.contract.ExplainSolutionRequest
import com.mathgenius.app.domain.contract.InterpretOcrRequest
import com.mathgenius.app.domain.contract.OcrInterpretationResult
import com.mathgenius.app.domain.contract.OnlineAIService
import com.mathgenius.app.domain.contract.OnlineAiResult
import com.mathgenius.app.domain.contract.QuestionUnderstandingResult
import com.mathgenius.app.domain.contract.UnderstandQuestionRequest
import com.mathgenius.app.domain.contract.WordProblemInterpretationResult
import com.mathgenius.app.domain.contract.WordProblemRequest
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.math.contract.MathematicsSolver
import com.mathgenius.math.engine.serialization.MathStepsJsonCodec
import com.mathgenius.math.engine.serialization.StoredSolutionPayload
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.QuestionSource
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode
import com.mathgenius.math.model.VerificationResult
import com.mathgenius.math.model.VerificationStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Deterministic verification result produced exclusively by `:math-core`'s offline solver.
 *
 * Guarantees that an LLM response can NEVER forge a green [VerificationStatus.VERIFIED] badge
 * or override deterministic mathematics calculations.
 */
sealed interface LocalVerificationOutcome {
    data class DeterministicSolved(
        val expressionUsed: String,
        val solved: SolveOutcome.Solved,
        val savedSolutionId: Long? = null
    ) : LocalVerificationOutcome

    data class NotLocallyVerified(
        val expressionAttempted: String?,
        val status: SolveStatus,
        val verification: VerificationResult,
        val reason: String
    ) : LocalVerificationOutcome
}

data class VerifiedQuestionUnderstanding(
    val aiUnderstanding: QuestionUnderstandingResult,
    val localVerification: LocalVerificationOutcome
)

data class VerifiedWordProblem(
    val aiInterpretation: WordProblemInterpretationResult,
    val localVerification: LocalVerificationOutcome
)

/**
 * Coordinates the Phase 4 online AI backend with the authoritative Phase 2 `:math-core`
 * deterministic engine and Room history.
 *
 * Critical Safety Firewall:
 * 1. LLM interprets natural-language questions, word problems, and OCR text.
 * 2. Every candidate expression is validated and solved ONLY by `:math-core` (`mathematicsSolver`).
 * 3. `AnswerVerifier` independently verifies the result; LLM prose never produces `VERIFIED`.
 * 4. If `:math-core` does not support the operation or rejects an invalid LLM expression,
 *    the result is explicitly marked `UNABLE_TO_VERIFY` / `NOT_VERIFIED`.
 */
class AiTutorRepository(
    private val onlineAiService: OnlineAIService?,
    private val mathematicsSolver: MathematicsSolver,
    private val solutionRepository: SolutionRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    suspend fun checkHealth(): OnlineAiResult<AiBackendHealth> {
        val service = onlineAiService ?: return OnlineAiResult.NotConfigured(
            "Online AI service is not configured."
        )
        return service.checkHealth()
    }

    suspend fun understandAndVerifyQuestion(
        question: String,
        categoryHint: MathCategory? = null,
        languageCode: String = "en",
        saveIfVerified: Boolean = true
    ): OnlineAiResult<VerifiedQuestionUnderstanding> {
        val service = onlineAiService ?: return OnlineAiResult.NotConfigured(
            "Online AI service is not configured."
        )
        return when (
            val aiRes = service.understandQuestion(
                UnderstandQuestionRequest(
                    question = question,
                    languageCode = languageCode,
                    categoryHint = categoryHint
                )
            )
        ) {
            is OnlineAiResult.Success -> {
                val verification = verifyLocally(
                    originalQuestion = question,
                    candidateExpression = aiRes.data.structuredExpression,
                    backendReportsLocallyVerifiable = aiRes.data.localVerificationPossible,
                    unsupportedReason = aiRes.data.unsupportedReason,
                    saveToHistory = saveIfVerified && !aiRes.data.requiresHumanConfirmation
                )
                OnlineAiResult.Success(
                    VerifiedQuestionUnderstanding(
                        aiUnderstanding = aiRes.data,
                        localVerification = verification
                    )
                )
            }
            is OnlineAiResult.NotConfigured -> aiRes
            is OnlineAiResult.NetworkError -> aiRes
            is OnlineAiResult.Timeout -> aiRes
            is OnlineAiResult.RateLimited -> aiRes
            is OnlineAiResult.ServerError -> aiRes
            is OnlineAiResult.InvalidResponse -> aiRes
            is OnlineAiResult.Cancelled -> aiRes
        }
    }

    suspend fun interpretAndVerifyWordProblem(
        problemText: String,
        languageCode: String = "en",
        saveIfVerified: Boolean = true
    ): OnlineAiResult<VerifiedWordProblem> {
        val service = onlineAiService ?: return OnlineAiResult.NotConfigured(
            "Online AI service is not configured."
        )
        return when (
            val aiRes = service.interpretWordProblem(
                WordProblemRequest(problemText = problemText, languageCode = languageCode)
            )
        ) {
            is OnlineAiResult.Success -> {
                val verification = verifyLocally(
                    originalQuestion = problemText,
                    candidateExpression = aiRes.data.formulatedExpression,
                    backendReportsLocallyVerifiable = aiRes.data.localVerificationPossible,
                    unsupportedReason = aiRes.data.unsupportedReason,
                    saveToHistory = saveIfVerified && !aiRes.data.requiresHumanConfirmation
                )
                OnlineAiResult.Success(
                    VerifiedWordProblem(
                        aiInterpretation = aiRes.data,
                        localVerification = verification
                    )
                )
            }
            is OnlineAiResult.NotConfigured -> aiRes
            is OnlineAiResult.NetworkError -> aiRes
            is OnlineAiResult.Timeout -> aiRes
            is OnlineAiResult.RateLimited -> aiRes
            is OnlineAiResult.ServerError -> aiRes
            is OnlineAiResult.InvalidResponse -> aiRes
            is OnlineAiResult.Cancelled -> aiRes
        }
    }

    /**
     * Runs a user-confirmed or edited expression through `:math-core` locally and persists
     * the verified result to Room tagged as [SolvingMode.HYBRID].
     */
    suspend fun verifyConfirmedExpressionLocally(
        originalQuestion: String,
        confirmedExpression: String,
        saveToHistory: Boolean = true
    ): LocalVerificationOutcome = verifyLocally(
        originalQuestion = originalQuestion,
        candidateExpression = confirmedExpression,
        backendReportsLocallyVerifiable = true,
        unsupportedReason = null,
        saveToHistory = saveToHistory
    )

    suspend fun requestExplanation(
        request: ExplainSolutionRequest
    ): OnlineAiResult<EducationalExplanationResult> {
        val service = onlineAiService ?: return OnlineAiResult.NotConfigured(
            "Online AI service is not configured."
        )
        return service.explainSolution(request)
    }

    suspend fun interpretOcrText(
        request: InterpretOcrRequest
    ): OnlineAiResult<OcrInterpretationResult> {
        val service = onlineAiService ?: return OnlineAiResult.NotConfigured(
            "Online AI service is not configured."
        )
        return service.interpretOcr(request)
    }

    private suspend fun verifyLocally(
        originalQuestion: String,
        candidateExpression: String?,
        backendReportsLocallyVerifiable: Boolean,
        unsupportedReason: String?,
        saveToHistory: Boolean
    ): LocalVerificationOutcome {
        val expr = candidateExpression?.trim().orEmpty()
        if (expr.isEmpty()) {
            return LocalVerificationOutcome.NotLocallyVerified(
                expressionAttempted = null,
                status = SolveStatus.UNSUPPORTED_OPERATION,
                verification = VerificationResult(
                    status = VerificationStatus.UNABLE_TO_VERIFY,
                    method = "Local Verification Gate",
                    details = "No deterministic expression could be formulated for local calculation."
                ),
                reason = unsupportedReason
                    ?: "AI did not produce a solvable mathematical expression for the offline engine."
            )
        }

        if (!backendReportsLocallyVerifiable && !unsupportedReason.isNullOrBlank()) {
            // Still double-check with math-core only if safe; otherwise report unsupported honestly
            return LocalVerificationOutcome.NotLocallyVerified(
                expressionAttempted = expr,
                status = SolveStatus.UNSUPPORTED_OPERATION,
                verification = VerificationResult(
                    status = VerificationStatus.UNABLE_TO_VERIFY,
                    method = "Deterministic Scope Guard",
                    details = unsupportedReason
                ),
                reason = unsupportedReason
            )
        }

        val outcome = withContext(computeDispatcher) {
            mathematicsSolver.solve(MathProblemRequest(rawInput = expr))
        }

        return when (outcome) {
            is SolveOutcome.Solved -> {
                val savedId = if (saveToHistory) {
                    persistHybridSolution(originalQuestion = originalQuestion, solved = outcome)
                } else {
                    null
                }
                LocalVerificationOutcome.DeterministicSolved(
                    expressionUsed = expr,
                    solved = outcome,
                    savedSolutionId = savedId
                )
            }
            is SolveOutcome.Failure -> {
                LocalVerificationOutcome.NotLocallyVerified(
                    expressionAttempted = expr,
                    status = outcome.status,
                    verification = VerificationResult(
                        status = if (outcome.status == SolveStatus.INVALID_INPUT) {
                            VerificationStatus.NOT_VERIFIED
                        } else {
                            VerificationStatus.UNABLE_TO_VERIFY
                        },
                        method = "Offline Math-Core Rejection",
                        details = outcome.reason
                    ),
                    reason = outcome.reason
                )
            }
            is SolveOutcome.EngineUnavailable -> {
                LocalVerificationOutcome.NotLocallyVerified(
                    expressionAttempted = expr,
                    status = SolveStatus.INTERNAL_ERROR,
                    verification = VerificationResult(
                        status = VerificationStatus.UNABLE_TO_VERIFY,
                        method = "Offline Engine Check",
                        details = outcome.message
                    ),
                    reason = outcome.message
                )
            }
        }
    }

    private suspend fun persistHybridSolution(
        originalQuestion: String,
        solved: SolveOutcome.Solved
    ): Long = withContext(ioDispatcher) {
        val stepsJson = MathStepsJsonCodec.encode(
            StoredSolutionPayload(
                status = solved.status,
                alternateForms = solved.alternateForms,
                verification = solved.verification,
                steps = solved.steps
            )
        )
        solutionRepository.saveSolution(
            SolutionRecord(
                originalQuestion = originalQuestion.trim().ifBlank { solved.normalizedExpression },
                normalizedExpression = solved.normalizedExpression,
                finalAnswer = solved.finalAnswer,
                solutionStepsJson = stepsJson,
                mathematicsCategory = solved.category,
                solvingMode = SolvingMode.HYBRID,
                inputSource = QuestionSource.TYPED,
                createdAt = System.currentTimeMillis(),
                isBookmarked = false
            )
        )
    }
}
