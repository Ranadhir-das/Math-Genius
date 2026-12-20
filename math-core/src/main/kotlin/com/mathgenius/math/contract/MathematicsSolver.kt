package com.mathgenius.math.contract

import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome

/**
 * Primary offline mathematics solving contract.
 *
 * ## Phase 2 Integration Contract
 * - Implemented purely inside the offline math engine (no network, no Compose, no Android Context).
 * - Orchestrates [QuestionParser], symbolic/numeric evaluation, [StepGenerator], and [AnswerVerifier].
 * - Remains strictly independent of `OnlineAIService` so offline solving always works deterministically
 *   on 3GB/4GB Android devices without internet access.
 *
 * ## Phase 1 Boundary
 * No fake solver implementation is provided in Phase 1.
 */
interface MathematicsSolver {
    /**
     * Categories currently supported by the concrete solver implementation.
     */
    val supportedCategories: Set<MathCategory>

    /**
     * Evaluates a parsed or raw mathematical problem request offline.
     */
    suspend fun solve(request: MathProblemRequest): SolveOutcome
}
