package com.mathgenius.app.data.repository

import com.mathgenius.app.data.local.SolutionDao
import com.mathgenius.app.data.local.toDomain
import com.mathgenius.app.data.local.toEntity
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.repository.SolutionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Offline-first Room-backed implementation of [SolutionRepository].
 */
class LocalSolutionRepository(
    private val solutionDao: SolutionDao
) : SolutionRepository {

    override fun observeAllSolutions(): Flow<List<SolutionRecord>> =
        solutionDao.observeAllSolutions().map { entities ->
            entities.map { it.toDomain() }
        }

    override fun observeRecentSolutions(limit: Int): Flow<List<SolutionRecord>> =
        solutionDao.observeRecentSolutions(limit).map { entities ->
            entities.map { it.toDomain() }
        }

    override fun observeBookmarkedSolutions(): Flow<List<SolutionRecord>> =
        solutionDao.observeBookmarkedSolutions().map { entities ->
            entities.map { it.toDomain() }
        }

    override fun observeBookmarkedSolutionsPaged(limit: Int): Flow<List<SolutionRecord>> =
        solutionDao.observeBookmarkedSolutionsPaged(limit).map { entities ->
            entities.map { it.toDomain() }
        }

    override fun observeTotalCount(): Flow<Int> = solutionDao.observeTotalCount()

    override fun observeBookmarkedCount(): Flow<Int> = solutionDao.observeBookmarkedCount()

    override fun observeSolutionById(id: Long): Flow<SolutionRecord?> =
        solutionDao.observeSolutionById(id).map { it?.toDomain() }

    override suspend fun getSolutionById(id: Long): SolutionRecord? =
        solutionDao.getSolutionById(id)?.toDomain()

    override suspend fun saveSolution(record: SolutionRecord): Long =
        solutionDao.insertSolution(record.toEntity())

    override suspend fun deleteSolution(id: Long): Boolean =
        solutionDao.deleteSolutionById(id) > 0

    override suspend fun setBookmarked(id: Long, isBookmarked: Boolean): Boolean =
        solutionDao.updateBookmarkStatus(id = id, isBookmarked = isBookmarked) > 0
}
