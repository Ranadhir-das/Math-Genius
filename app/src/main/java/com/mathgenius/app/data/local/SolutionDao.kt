package com.mathgenius.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for local mathematics solution history.
 */
@Dao
interface SolutionDao {

    @Query("SELECT * FROM solutions ORDER BY created_at DESC, id DESC")
    fun observeAllSolutions(): Flow<List<SolutionEntity>>

    @Query("SELECT * FROM solutions ORDER BY created_at DESC, id DESC LIMIT :limit")
    fun observeRecentSolutions(limit: Int): Flow<List<SolutionEntity>>

    @Query("SELECT * FROM solutions WHERE is_bookmarked = 1 ORDER BY created_at DESC, id DESC")
    fun observeBookmarkedSolutions(): Flow<List<SolutionEntity>>

    @Query("SELECT * FROM solutions WHERE is_bookmarked = 1 ORDER BY created_at DESC, id DESC LIMIT :limit")
    fun observeBookmarkedSolutionsPaged(limit: Int): Flow<List<SolutionEntity>>

    @Query("SELECT COUNT(*) FROM solutions")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM solutions WHERE is_bookmarked = 1")
    fun observeBookmarkedCount(): Flow<Int>

    @Query("SELECT * FROM solutions WHERE id = :id LIMIT 1")
    fun observeSolutionById(id: Long): Flow<SolutionEntity?>

    @Query("SELECT * FROM solutions WHERE id = :id LIMIT 1")
    suspend fun getSolutionById(id: Long): SolutionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSolution(solution: SolutionEntity): Long

    @Query("DELETE FROM solutions WHERE id = :id")
    suspend fun deleteSolutionById(id: Long): Int

    @Query("UPDATE solutions SET is_bookmarked = :isBookmarked WHERE id = :id")
    suspend fun updateBookmarkStatus(id: Long, isBookmarked: Boolean): Int

    @Query("DELETE FROM solutions")
    suspend fun deleteAllSolutions(): Int
}
