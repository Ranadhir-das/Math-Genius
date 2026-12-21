package com.mathgenius.app.domain.repository

import com.mathgenius.app.domain.model.SolutionRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Local-first repository contract for storing and observing solved mathematics history.
 *
 * Windowed/paged queries and count observers have default fallbacks so existing fakes
 * stay binary-compatible while Room implementations avoid loading large histories into RAM.
 */
interface SolutionRepository {
    fun observeAllSolutions(): Flow<List<SolutionRecord>>
    fun observeRecentSolutions(limit: Int = 5): Flow<List<SolutionRecord>>
    fun observeBookmarkedSolutions(): Flow<List<SolutionRecord>>
    fun observeBookmarkedSolutionsPaged(limit: Int): Flow<List<SolutionRecord>> =
        observeBookmarkedSolutions().map { it.take(limit) }
    fun observeTotalCount(): Flow<Int> = observeAllSolutions().map { it.size }
    fun observeBookmarkedCount(): Flow<Int> = observeBookmarkedSolutions().map { it.size }
    fun observeSolutionById(id: Long): Flow<SolutionRecord?>
    suspend fun getSolutionById(id: Long): SolutionRecord?
    suspend fun saveSolution(record: SolutionRecord): Long
    suspend fun deleteSolution(id: Long): Boolean
    suspend fun setBookmarked(id: Long, isBookmarked: Boolean): Boolean
}
