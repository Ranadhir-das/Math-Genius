package com.mathgenius.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.SolvingMode

/**
 * Room persistence entity representing a saved mathematics solution.
 *
 * Indexed on [createdAt] and [isBookmarked] so reverse-chronological history
 * and bookmarked queries remain fast even on low-end Android devices.
 */
@Entity(
    tableName = "solutions",
    indices = [
        Index(value = ["created_at"]),
        Index(value = ["is_bookmarked"])
    ]
)
data class SolutionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "original_question")
    val originalQuestion: String,
    @ColumnInfo(name = "normalized_expression")
    val normalizedExpression: String,
    @ColumnInfo(name = "final_answer")
    val finalAnswer: String,
    @ColumnInfo(name = "solution_steps_json")
    val solutionStepsJson: String,
    @ColumnInfo(name = "mathematics_category")
    val mathematicsCategory: String,
    @ColumnInfo(name = "solving_mode")
    val solvingMode: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "is_bookmarked")
    val isBookmarked: Boolean = false
)

fun SolutionEntity.toDomain(): SolutionRecord = SolutionRecord(
    id = id,
    originalQuestion = originalQuestion,
    normalizedExpression = normalizedExpression,
    finalAnswer = finalAnswer,
    solutionStepsJson = solutionStepsJson,
    mathematicsCategory = MathCategory.fromStorageKey(mathematicsCategory),
    solvingMode = SolvingMode.fromStorageKey(solvingMode),
    createdAt = createdAt,
    isBookmarked = isBookmarked
)

fun SolutionRecord.toEntity(): SolutionEntity = SolutionEntity(
    id = id,
    originalQuestion = originalQuestion,
    normalizedExpression = normalizedExpression,
    finalAnswer = finalAnswer,
    solutionStepsJson = solutionStepsJson,
    mathematicsCategory = mathematicsCategory.storageKey,
    solvingMode = solvingMode.storageKey,
    createdAt = createdAt,
    isBookmarked = isBookmarked
)
