package com.mathgenius.math.contract

import com.mathgenius.math.model.ParsedQuestion
import com.mathgenius.math.model.VerificationResult

/**
 * Independently verifies candidate answers before displaying or persisting them.
 *
 * ## Phase 2 Integration Contract
 * - Performs back-substitution for equations, numerical cross-checks for algebraic simplifications,
 *   or tolerance checks for floating-point results.
 * - Also usable in Phase 4 to cross-verify answers returned by `OnlineAIService` against
 *   deterministic offline rules.
 */
interface AnswerVerifier {
    suspend fun verify(
        parsedQuestion: ParsedQuestion,
        proposedAnswer: String
    ): VerificationResult
}
