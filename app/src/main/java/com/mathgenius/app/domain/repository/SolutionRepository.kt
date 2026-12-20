package com.mathgenius.app.domain.repository

import com.mathgenius.app.domain.model.SolutionRecord
import kotlinx.coroutines.flow.Flow

/**
 * Local-first repository contract for storing and observing solved mathematics history.
 */
interface SolutionRepository {
    fun observeAllSolutions(): Flow<List<SolutionRecord>>
    fun observeRecentSolutions(limit: Int = 5): Flow<List<SolutionRecord>>
    fun observeBookmarkedSolutions(): Flow<List<SolutionRecord>>
    fun observeSolutionById(id: Long): Flow<SolutionRecord?>
    suspend fun getSolutionById(id: Long): SolutionRecord?
    suspend fun saveSolution(record: SolutionRecord): Long
    suspend fun deleteSolution(id: Long): Boolean
    suspend fun setBookmarked(id: Long, isBookmarked: Boolean): Boolean
}
