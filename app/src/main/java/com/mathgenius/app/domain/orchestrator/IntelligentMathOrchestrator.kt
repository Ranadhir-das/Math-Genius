package com.mathgenius.app.domain.orchestrator

import com.mathgenius.app.data.network.BackendReachabilityManager
import com.mathgenius.app.domain.contract.ConnectivityMonitor
import com.mathgenius.app.domain.contract.ConnectivityStatus
import com.mathgenius.app.domain.contract.EducationalExplanationResult
import com.mathgenius.app.domain.contract.ExplainSolutionRequest
import com.mathgenius.app.domain.contract.InterpretOcrRequest
import com.mathgenius.app.domain.contract.OcrInterpretationResult
import com.mathgenius.app.domain.contract.OnlineAiResult
import com.mathgenius.app.domain.model.AppAvailabilitySnapshot
import com.mathgenius.app.domain.model.BackendReachabilityState
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.model.SolvingModePreference
import com.mathgenius.app.domain.repository.AiTutorRepository
import com.mathgenius.app.domain.repository.LocalVerificationOutcome
import com.mathgenius.app.domain.repository.PreferencesRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.app.domain.repository.VerifiedQuestionUnderstanding
import com.mathgenius.app.domain.repository.VerifiedWordProblem
import com.mathgenius.math.contract.MathematicsSolver
import com.mathgenius.math.engine.serialization.MathStepsJsonCodec
import com.mathgenius.math.engine.serialization.StoredSolutionPayload
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.QuestionSource
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Result returned for typed expressions submitted from SolverScreen.
 */
sealed interface OrchestratedSolverOutcome {
    data class SolvedLocally(
        val solved: SolveOutcome.Solved,
        val savedSolutionId: Long?,
        val fallbackNotice: String? = null
    ) : OrchestratedSolverOutcome

    data class SolvedHybrid(
        val solved: SolveOutcome.Solved,
        val savedSolutionId: Long?,
        val aiExplanation: String,
        val interpretedExpression: String
    ) : OrchestratedSolverOutcome

    data class UnsupportedOfflineRequiresOnline(
        val status: SolveStatus,
        val title: String,
        val message: String,
        val suggestion: String? = null
    ) : OrchestratedSolverOutcome

    data class LocalFailure(
        val status: SolveStatus,
        val title: String,
        val message: String,
        val suggestion: String? = null
    ) : OrchestratedSolverOutcome
}

/**
 * Result returned for natural-language questions and word problems submitted on AskAiScreen.
 */
sealed interface AskAiOrchestratedOutcome {
    data class QuestionUnderstood(
        val verified: VerifiedQuestionUnderstanding
    ) : AskAiOrchestratedOutcome

    data class WordProblemInterpreted(
        val verified: VerifiedWordProblem
    ) : AskAiOrchestratedOutcome

    data class SolvedLocallyFallback(
        val solved: SolveOutcome.Solved,
        val savedSolutionId: Long?,
        val fallbackNotice: String
    ) : AskAiOrchestratedOutcome

    data class UnsupportedOfflineRequiresOnline(
        val title: String,
        val message: String,
        val canRetryOnline: Boolean
    ) : AskAiOrchestratedOutcome

    data class OnlineError(
        val title: String,
        val message: String,
        val canRetry: Boolean
    ) : AskAiOrchestratedOutcome
}

/**
 * Intelligent Phase 5 orchestration layer selecting between local `:math-core` solving,
 * online AI interpretation + local `:math-core` verification, and automatic fallback.
 *
 * Critical guarantees:
 * 1. In [SolvingModePreference.OFFLINE_ONLY], NEVER calls the backend or triggers health probes.
 * 2. Every supported calculation is computed and independently verified by `:math-core`.
 * 3. When online requests fail or backend is unavailable, supported questions fall back cleanly
 *    to `:math-core` while unsupported questions display an honest "Online assistance required"
 *    message — never fabricated or falsely verified.
 * 4. Persists at most ONE Room history entry per user submission (no duplicate records on fallback).
 */
class IntelligentMathOrchestrator(
    private val preferencesRepository: PreferencesRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    private val reachabilityManager: BackendReachabilityManager,
    private val mathematicsSolver: MathematicsSolver,
    private val aiTutorRepository: AiTutorRepository,
    private val solutionRepository: SolutionRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {

    val availability: StateFlow<AppAvailabilitySnapshot> = reachabilityManager.availability

    private val saveMutex = Mutex()
    private var lastSavedSignature: String? = null
    private var lastSavedTimestampMs: Long = 0L

    /**
     * Solves a typed question from SolverScreen according to the user's [SolvingModePreference]
     * and live connectivity/backend reachability.
     */
    suspend fun solveFromSolver(
        rawInput: String,
        canonicalExpression: String,
        categoryHint: MathCategory?
    ): OrchestratedSolverOutcome {
        val prefs = preferencesRepository.userPreferences.first()
        val mode = prefs.solvingModePreference
        val trimmed = rawInput.trim()

        // 1. OFFLINE_ONLY: never touch the network under any circumstance
        if (mode == SolvingModePreference.OFFLINE_ONLY) {
            return solveStrictlyLocally(
                rawInput = trimmed,
                canonicalExpression = canonicalExpression,
                categoryHint = categoryHint,
                fallbackNotice = null,
                modeWhenUnsupported = SolvingModePreference.OFFLINE_ONLY
            )
        }

        // 2. ONLINE_PREFERRED: try cloud AI first if device is online & backend reachable,
        //    then verify via :math-core; fall back locally on any network/AI error.
        if (mode == SolvingModePreference.ONLINE_PREFERRED) {
            val connectivity = connectivityMonitor.currentStatus()
            if (connectivity != ConnectivityStatus.OFFLINE) {
                val reach = reachabilityManager.ensureReachable(forceRefresh = false)
                if (reach is BackendReachabilityState.Reachable) {
                    when (
                        val aiRes = aiTutorRepository.understandAndVerifyQuestion(
                            question = trimmed,
                            categoryHint = categoryHint,
                            saveIfVerified = false
                        )
                    ) {
                        is OnlineAiResult.Success -> {
                            when (val local = aiRes.data.localVerification) {
                                is LocalVerificationOutcome.DeterministicSolved -> {
                                    val savedId = saveUniqueSolution(
                                        originalQuestion = trimmed,
                                        solved = local.solved,
                                        solvingMode = SolvingMode.HYBRID,
                                        source = QuestionSource.TYPED
                                    )
                                    return OrchestratedSolverOutcome.SolvedHybrid(
                                        solved = local.solved,
                                        savedSolutionId = savedId,
                                        aiExplanation = aiRes.data.aiUnderstanding.explanation,
                                        interpretedExpression = local.expressionUsed
                                    )
                                }
                                is LocalVerificationOutcome.NotLocallyVerified -> {
                                    // Try original expression directly in :math-core in case LLM garbled it
                                    val directFallback = tryLocalSolveOnly(trimmed, canonicalExpression, categoryHint)
                                    if (directFallback is SolveOutcome.Solved) {
                                        val savedId = saveUniqueSolution(
                                            originalQuestion = trimmed,
                                            solved = directFallback,
                                            solvingMode = SolvingMode.OFFLINE_ENGINE,
                                            source = QuestionSource.TYPED
                                        )
                                        return OrchestratedSolverOutcome.SolvedLocally(
                                            solved = directFallback,
                                            savedSolutionId = savedId,
                                            fallbackNotice = "Verified directly with the local math engine."
                                        )
                                    }
                                    return OrchestratedSolverOutcome.UnsupportedOfflineRequiresOnline(
                                        status = local.status,
                                        title = "Not Locally Verifiable",
                                        message = local.reason,
                                        suggestion = aiRes.data.aiUnderstanding.explanation.takeIf { it.isNotBlank() }
                                    )
                                }
                            }
                        }
                        else -> {
                            reachabilityManager.reportRuntimeFailure(aiRes)
                            return solveStrictlyLocally(
                                rawInput = trimmed,
                                canonicalExpression = canonicalExpression,
                                categoryHint = categoryHint,
                                fallbackNotice = "AI backend unavailable — solved and verified locally instead.",
                                modeWhenUnsupported = mode
                            )
                        }
                    }
                }
            }
            // Device offline or backend unreachable in Online Preferred -> fall back locally
            val notice = if (connectivity == ConnectivityStatus.OFFLINE) {
                "Device is offline — solved locally using Math Genius's offline engine."
            } else {
                "AI backend unavailable — solved locally using Math Genius's offline engine."
            }
            return solveStrictlyLocally(
                rawInput = trimmed,
                canonicalExpression = canonicalExpression,
                categoryHint = categoryHint,
                fallbackNotice = notice,
                modeWhenUnsupported = mode
            )
        }

        // 3. AUTOMATIC (Default):
        //    Fast-path deterministic local solve for supported math; if local fails due to
        //    natural-language or unsupported input, seamlessly escalate to online AI when reachable.
        val localOutcome = tryLocalSolveOnly(trimmed, canonicalExpression, categoryHint)
        if (localOutcome is SolveOutcome.Solved) {
            val savedId = saveUniqueSolution(
                originalQuestion = trimmed,
                solved = localOutcome,
                solvingMode = localOutcome.solvingMode,
                source = QuestionSource.TYPED
            )
            return OrchestratedSolverOutcome.SolvedLocally(
                solved = localOutcome,
                savedSolutionId = savedId
            )
        }

        val shouldTryOnlineAssist = looksLikeNaturalLanguageOrUnsupported(trimmed, localOutcome)
        if (shouldTryOnlineAssist && connectivityMonitor.currentStatus() != ConnectivityStatus.OFFLINE) {
            val reach = reachabilityManager.ensureReachable(forceRefresh = false)
            if (reach is BackendReachabilityState.Reachable) {
                when (
                    val aiRes = aiTutorRepository.understandAndVerifyQuestion(
                        question = trimmed,
                        categoryHint = categoryHint,
                        saveIfVerified = false
                    )
                ) {
                    is OnlineAiResult.Success -> {
                        val local = aiRes.data.localVerification
                        if (local is LocalVerificationOutcome.DeterministicSolved) {
                            val savedId = saveUniqueSolution(
                                originalQuestion = trimmed,
                                solved = local.solved,
                                solvingMode = SolvingMode.HYBRID,
                                source = QuestionSource.TYPED
                            )
                            return OrchestratedSolverOutcome.SolvedHybrid(
                                solved = local.solved,
                                savedSolutionId = savedId,
                                aiExplanation = aiRes.data.aiUnderstanding.explanation,
                                interpretedExpression = local.expressionUsed
                            )
                        }
                    }
                    else -> reachabilityManager.reportRuntimeFailure(aiRes)
                }
            }
        }

        return mapLocalFailureToOutcome(localOutcome, mode, shouldTryOnlineAssist)
    }

    /**
     * Handles natural-language questions and word problems from AskAiScreen with full
     * mode enforcement, backend reachability caching, and automatic offline fallback.
     */
    suspend fun processAskAiQuestion(
        questionText: String,
        isWordProblem: Boolean
    ): AskAiOrchestratedOutcome {
        val trimmed = questionText.trim()
        val prefs = preferencesRepository.userPreferences.first()
        val mode = prefs.solvingModePreference

        // 1. OFFLINE_ONLY: strictly zero backend calls; attempt local solve if supported
        if (mode == SolvingModePreference.OFFLINE_ONLY) {
            val local = tryLocalSolveOnly(trimmed, trimmed, null)
            if (local is SolveOutcome.Solved) {
                val savedId = saveUniqueSolution(
                    originalQuestion = trimmed,
                    solved = local,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    source = QuestionSource.TYPED
                )
                return AskAiOrchestratedOutcome.SolvedLocallyFallback(
                    solved = local,
                    savedSolutionId = savedId,
                    fallbackNotice = "Offline Only mode — solved and verified locally without contacting the backend."
                )
            }
            return AskAiOrchestratedOutcome.UnsupportedOfflineRequiresOnline(
                title = "Offline Only Mode Active",
                message = "Unsupported offline question — Online assistance required. Switch Solving Mode from Offline Only to Automatic or Online Preferred in Settings.",
                canRetryOnline = false
            )
        }

        // 2. Check device connectivity & cached backend reachability (no repeated storm calls!)
        val connectivity = connectivityMonitor.currentStatus()
        if (connectivity == ConnectivityStatus.OFFLINE) {
            return attemptLocalFallbackForAskAi(
                questionText = trimmed,
                fallbackNotice = "You are offline — solved and verified locally instead.",
                offlineUnsupportedTitle = "Unsupported Offline Question",
                offlineUnsupportedMessage = "Unsupported offline question — Online assistance required. Reconnect to the internet or enter a supported arithmetic, fraction, percentage, or algebra expression.",
                canRetryOnline = true
            )
        }

        val reach = reachabilityManager.ensureReachable(
            forceRefresh = false
        )

        val canCallBackend = when (reach) {
            is BackendReachabilityState.Reachable -> true
            is BackendReachabilityState.Unreachable -> false
            is BackendReachabilityState.AiProviderUnconfigured -> false
            BackendReachabilityState.OfflineDevice,
            BackendReachabilityState.OfflineOnlyMode,
            BackendReachabilityState.Checking -> false
        }

        if (!canCallBackend) {
            val reason = when (reach) {
                is BackendReachabilityState.AiProviderUnconfigured ->
                    "Online AI provider is not configured on the backend server."
                is BackendReachabilityState.Unreachable -> reach.reason
                else -> "Online AI backend is currently unavailable."
            }
            return attemptLocalFallbackForAskAi(
                questionText = trimmed,
                fallbackNotice = "AI unavailable ($reason) — solved and verified locally instead.",
                offlineUnsupportedTitle = "AI Unavailable — Online Assistance Required",
                offlineUnsupportedMessage = "$reason Unsupported offline question — Online assistance required.",
                canRetryOnline = true
            )
        }

        // 3. Call cloud AI + local deterministic verification firewall
        return try {
            if (isWordProblem) {
                when (
                    val res = aiTutorRepository.interpretAndVerifyWordProblem(
                        problemText = trimmed,
                        saveIfVerified = false
                    )
                ) {
                    is OnlineAiResult.Success -> {
                        val updated = persistIfLocallyVerifiedAndConfirmed(
                            originalQuestion = trimmed,
                            requiresConfirmation = res.data.aiInterpretation.requiresHumanConfirmation,
                            verification = res.data.localVerification
                        )
                        AskAiOrchestratedOutcome.WordProblemInterpreted(
                            res.data.copy(localVerification = updated)
                        )
                    }
                    else -> handleOnlineFailureWithLocalFallback(trimmed, res)
                }
            } else {
                when (
                    val res = aiTutorRepository.understandAndVerifyQuestion(
                        question = trimmed,
                        saveIfVerified = false
                    )
                ) {
                    is OnlineAiResult.Success -> {
                        val updated = persistIfLocallyVerifiedAndConfirmed(
                            originalQuestion = trimmed,
                            requiresConfirmation = res.data.aiUnderstanding.requiresHumanConfirmation,
                            verification = res.data.localVerification
                        )
                        AskAiOrchestratedOutcome.QuestionUnderstood(
                            res.data.copy(localVerification = updated)
                        )
                    }
                    else -> handleOnlineFailureWithLocalFallback(trimmed, res)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        }
    }

    /**
     * Runs a user-confirmed or edited expression through `:math-core` locally with duplicate-save protection.
     */
    suspend fun verifyConfirmedExpressionLocally(
        originalQuestion: String,
        confirmedExpression: String
    ): LocalVerificationOutcome {
        val local = aiTutorRepository.verifyConfirmedExpressionLocally(
            originalQuestion = originalQuestion,
            confirmedExpression = confirmedExpression,
            saveToHistory = false
        )
        return if (local is LocalVerificationOutcome.DeterministicSolved) {
            val savedId = saveUniqueSolution(
                originalQuestion = originalQuestion,
                solved = local.solved,
                solvingMode = SolvingMode.HYBRID,
                source = QuestionSource.TYPED
            )
            local.copy(savedSolutionId = savedId)
        } else {
            local
        }
    }

    /**
     * Gatekeeps educational AI explanations (Solution Details & Give Hint) by solving mode
     * and live connectivity/reachability.
     */
    suspend fun requestAiExplanation(
        request: ExplainSolutionRequest
    ): OnlineAiResult<EducationalExplanationResult> {
        val gateError = checkAiCallPermitted(
            featureLabel = "AI explanations"
        )
        if (gateError != null) return gateError

        val result = aiTutorRepository.requestExplanation(request)
        if (result !is OnlineAiResult.Success && result !is OnlineAiResult.Cancelled) {
            reachabilityManager.reportRuntimeFailure(result)
        }
        return result
    }

    /**
     * Gatekeeps text-only AI OCR interpretation (Phase 3 Scanner Review) by solving mode
     * and live connectivity/reachability. Never uploads camera images.
     */
    suspend fun requestAiOcrInterpretation(
        request: InterpretOcrRequest
    ): OnlineAiResult<OcrInterpretationResult> {
        val gateError = checkAiCallPermitted(
            featureLabel = "AI OCR interpretation"
        )
        if (gateError != null) return gateError

        val result = aiTutorRepository.interpretOcrText(request)
        if (result !is OnlineAiResult.Success && result !is OnlineAiResult.Cancelled) {
            reachabilityManager.reportRuntimeFailure(result)
        }
        return result
    }

    suspend fun refreshBackendHealth(force: Boolean = true): BackendReachabilityState =
        reachabilityManager.refreshHealth(force = force)

    private suspend fun checkAiCallPermitted(featureLabel: String): OnlineAiResult<Nothing>? {
        val mode = preferencesRepository.userPreferences.first().solvingModePreference
        if (mode == SolvingModePreference.OFFLINE_ONLY) {
            return OnlineAiResult.NotConfigured(
                "Offline Only mode is active. Switch to Automatic or Online Preferred in Settings to use $featureLabel."
            )
        }
        if (connectivityMonitor.currentStatus() == ConnectivityStatus.OFFLINE) {
            return OnlineAiResult.NetworkError(
                "You are currently offline — $featureLabel require an internet connection. Local solving and steps remain available."
            )
        }
        return when (val reach = reachabilityManager.ensureReachable(forceRefresh = false)) {
            is BackendReachabilityState.Reachable -> null
            is BackendReachabilityState.AiProviderUnconfigured -> OnlineAiResult.NotConfigured(
                "Backend is online, but the AI provider key is not configured. Local solving remains available."
            )
            is BackendReachabilityState.Unreachable -> OnlineAiResult.NetworkError(
                "${reach.reason} Local solving remains available."
            )
            BackendReachabilityState.OfflineOnlyMode -> OnlineAiResult.NotConfigured(
                "Offline Only mode is active."
            )
            BackendReachabilityState.OfflineDevice,
            BackendReachabilityState.Checking -> OnlineAiResult.NetworkError(
                "$featureLabel are unavailable right now. Local solving remains available."
            )
        }
    }

    private suspend fun handleOnlineFailureWithLocalFallback(
        questionText: String,
        failure: OnlineAiResult<*>
    ): AskAiOrchestratedOutcome {
        reachabilityManager.reportRuntimeFailure(failure)

        val reasonText = when (failure) {
            is OnlineAiResult.Timeout -> failure.message
            is OnlineAiResult.RateLimited -> failure.message
            is OnlineAiResult.NetworkError -> failure.message
            is OnlineAiResult.NotConfigured -> failure.message
            is OnlineAiResult.ServerError -> failure.message
            is OnlineAiResult.InvalidResponse -> failure.message
            is OnlineAiResult.Cancelled -> return AskAiOrchestratedOutcome.OnlineError(
                title = "Request Cancelled",
                message = failure.message,
                canRetry = true
            )
            is OnlineAiResult.Success -> ""
        }

        // Attempt deterministic local fallback so supported questions STILL get solved & verified!
        val local = tryLocalSolveOnly(questionText, questionText, null)
        if (local is SolveOutcome.Solved) {
            val savedId = saveUniqueSolution(
                originalQuestion = questionText,
                solved = local,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                source = QuestionSource.TYPED
            )
            return AskAiOrchestratedOutcome.SolvedLocallyFallback(
                solved = local,
                savedSolutionId = savedId,
                fallbackNotice = "Online AI unavailable ($reasonText) — solved and verified locally instead."
            )
        }

        val (title, canRetry) = when (failure) {
            is OnlineAiResult.Timeout -> "Request Timed Out" to true
            is OnlineAiResult.RateLimited -> "Rate Limit Reached" to true
            is OnlineAiResult.NetworkError -> "Backend Unreachable" to true
            is OnlineAiResult.NotConfigured -> "AI Backend Not Configured" to false
            is OnlineAiResult.ServerError -> "Backend Error (${failure.errorCode})" to true
            is OnlineAiResult.InvalidResponse -> "Unexpected AI Response" to true
            else -> "AI Unavailable" to true
        }
        return AskAiOrchestratedOutcome.OnlineError(
            title = title,
            message = "$reasonText This question cannot be solved locally while offline.",
            canRetry = canRetry
        )
    }

    private suspend fun attemptLocalFallbackForAskAi(
        questionText: String,
        fallbackNotice: String,
        offlineUnsupportedTitle: String,
        offlineUnsupportedMessage: String,
        canRetryOnline: Boolean
    ): AskAiOrchestratedOutcome {
        val local = tryLocalSolveOnly(questionText, questionText, null)
        if (local is SolveOutcome.Solved) {
            val savedId = saveUniqueSolution(
                originalQuestion = questionText,
                solved = local,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                source = QuestionSource.TYPED
            )
            return AskAiOrchestratedOutcome.SolvedLocallyFallback(
                solved = local,
                savedSolutionId = savedId,
                fallbackNotice = fallbackNotice
            )
        }
        return AskAiOrchestratedOutcome.UnsupportedOfflineRequiresOnline(
            title = offlineUnsupportedTitle,
            message = offlineUnsupportedMessage,
            canRetryOnline = canRetryOnline
        )
    }

    private suspend fun persistIfLocallyVerifiedAndConfirmed(
        originalQuestion: String,
        requiresConfirmation: Boolean,
        verification: LocalVerificationOutcome
    ): LocalVerificationOutcome {
        if (!requiresConfirmation && verification is LocalVerificationOutcome.DeterministicSolved) {
            val savedId = saveUniqueSolution(
                originalQuestion = originalQuestion,
                solved = verification.solved,
                solvingMode = SolvingMode.HYBRID,
                source = QuestionSource.TYPED
            )
            return verification.copy(savedSolutionId = savedId)
        }
        return verification
    }

    private suspend fun solveStrictlyLocally(
        rawInput: String,
        canonicalExpression: String,
        categoryHint: MathCategory?,
        fallbackNotice: String?,
        modeWhenUnsupported: SolvingModePreference
    ): OrchestratedSolverOutcome {
        val outcome = tryLocalSolveOnly(rawInput, canonicalExpression, categoryHint)
        return when (outcome) {
            is SolveOutcome.Solved -> {
                val savedId = saveUniqueSolution(
                    originalQuestion = rawInput,
                    solved = outcome,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    source = QuestionSource.TYPED
                )
                OrchestratedSolverOutcome.SolvedLocally(
                    solved = outcome,
                    savedSolutionId = savedId,
                    fallbackNotice = fallbackNotice
                )
            }
            else -> mapLocalFailureToOutcome(
                outcome = outcome,
                mode = modeWhenUnsupported,
                isOnlineAssistanceCandidate = looksLikeNaturalLanguageOrUnsupported(rawInput, outcome)
            )
        }
    }

    private fun mapLocalFailureToOutcome(
        outcome: SolveOutcome,
        mode: SolvingModePreference,
        isOnlineAssistanceCandidate: Boolean
    ): OrchestratedSolverOutcome {
        val (status, title, reason, suggestion) = when (outcome) {
            is SolveOutcome.Failure -> Quad(outcome.status, outcome.title, outcome.reason, outcome.suggestion)
            is SolveOutcome.EngineUnavailable -> Quad(outcome.status, outcome.phaseLabel, outcome.message, null)
            is SolveOutcome.Solved -> Quad(SolveStatus.SUCCESS, "Solved", "", null)
        }

        if (isOnlineAssistanceCandidate) {
            val offlineGuidance = if (mode == SolvingModePreference.OFFLINE_ONLY) {
                "Offline Only mode is enabled. Switch to Automatic or Online Preferred in Settings for online AI assistance."
            } else {
                "Unsupported offline question — Online assistance required. Connect to the backend or try Ask AI when online."
            }
            return OrchestratedSolverOutcome.UnsupportedOfflineRequiresOnline(
                status = status,
                title = "Online Assistance Required",
                message = "$reason $offlineGuidance".trim(),
                suggestion = suggestion
            )
        }

        return OrchestratedSolverOutcome.LocalFailure(
            status = status,
            title = title,
            message = reason,
            suggestion = suggestion
        )
    }

    private suspend fun tryLocalSolveOnly(
        rawInput: String,
        canonicalExpression: String,
        categoryHint: MathCategory?
    ): SolveOutcome = withContext(computeDispatcher) {
        mathematicsSolver.solve(
            MathProblemRequest(
                rawInput = rawInput,
                normalizedExpression = canonicalExpression,
                categoryHint = categoryHint
            )
        )
    }

    private fun looksLikeNaturalLanguageOrUnsupported(input: String, outcome: SolveOutcome): Boolean {
        if (outcome is SolveOutcome.EngineUnavailable) return true
        if (outcome is SolveOutcome.Failure && outcome.status == SolveStatus.UNSUPPORTED_OPERATION) return true
        // Multi-word sentence containing prose words (e.g., "What is 20 percent of 500?" or a word problem)
        val wordCount = input.split(Regex("""\s+""")).count { token ->
            token.length >= 3 && token.all { it.isLetter() }
        }
        return wordCount >= 3
    }

    /**
     * Persists a verified solution while preventing accidental duplicate Room rows
     * from rapid double-taps or online-to-offline fallback retries.
     */
    private suspend fun saveUniqueSolution(
        originalQuestion: String,
        solved: SolveOutcome.Solved,
        solvingMode: SolvingMode,
        source: QuestionSource
    ): Long? = saveMutex.withLock {
        val now = clockMs()
        val signature = "${originalQuestion.trim().lowercase()}|${solved.normalizedExpression}|${solved.finalAnswer}"
        if (signature == lastSavedSignature && (now - lastSavedTimestampMs) < DUPLICATE_SAVE_WINDOW_MS) {
            return@withLock withContext(ioDispatcher) {
                solutionRepository.observeRecentSolutions(1).first().firstOrNull()?.id
            }
        }
        return@withLock withContext(ioDispatcher) {
            try {
                val encoded = MathStepsJsonCodec.encode(
                    StoredSolutionPayload(
                        status = solved.status,
                        alternateForms = solved.alternateForms,
                        verification = solved.verification,
                        steps = solved.steps
                    )
                )
                val id = solutionRepository.saveSolution(
                    SolutionRecord(
                        originalQuestion = originalQuestion.trim().ifBlank { solved.normalizedExpression },
                        normalizedExpression = solved.normalizedExpression,
                        finalAnswer = solved.finalAnswer,
                        solutionStepsJson = encoded,
                        mathematicsCategory = solved.category,
                        solvingMode = solvingMode,
                        createdAt = now,
                        isBookmarked = false,
                        inputSource = source
                    )
                )
                lastSavedSignature = signature
                lastSavedTimestampMs = now
                id
            } catch (_: Exception) {
                null
            }
        }
    }

    private data class Quad(
        val status: SolveStatus,
        val title: String,
        val reason: String,
        val suggestion: String?
    )

    companion object {
        private const val DUPLICATE_SAVE_WINDOW_MS = 2_000L
    }
}
