package com.mathgenius.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.QuestionSource
import com.mathgenius.math.model.SolvingMode

/**
 * Room persistence entity representing a saved mathematics solution.
 *
 * Schema v2 adds [inputSource] (`input_source`, default `'typed'`) via non-destructive
 * [AppDatabase.MIGRATION_1_2] so typed, camera-scanned, and gallery-imported questions
 * are clearly distinguished in History and Solution Details.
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
    val isBookmarked: Boolean = false,
    @ColumnInfo(name = "input_source", defaultValue = "typed")
    val inputSource: String = QuestionSource.TYPED.storageKey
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
    isBookmarked = isBookmarked,
    inputSource = QuestionSource.fromStorageKey(inputSource)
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
    isBookmarked = isBookmarked,
    inputSource = inputSource.storageKey
)
