package com.mathgenius.math.contract

import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.ParsedQuestion

/**
 * Generates human-readable, pedagogical step-by-step explanations for a solved problem.
 *
 * ## Phase 2 Integration Contract
 * - Produces ordered [MathStep] items suitable for educational display and JSON serialization
 *   into Room's `solutionStepsJson` column.
 * - Keeps explanation generation deterministic and localized-ready without requiring cloud calls.
 */
interface StepGenerator {
    suspend fun generateSteps(
        parsedQuestion: ParsedQuestion,
        finalAnswer: String
    ): List<MathStep>
}
