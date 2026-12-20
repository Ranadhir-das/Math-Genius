package com.mathgenius.app.domain.model

import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.QuestionSource
import com.mathgenius.math.model.SolvingMode

/**
 * Domain model representing a persisted mathematics solution in local history.
 */
data class SolutionRecord(
    val id: Long = 0L,
    val originalQuestion: String,
    val normalizedExpression: String,
    val finalAnswer: String,
    val solutionStepsJson: String,
    val mathematicsCategory: MathCategory,
    val solvingMode: SolvingMode,
    val createdAt: Long,
    val isBookmarked: Boolean = false,
    val inputSource: QuestionSource = QuestionSource.TYPED
)
