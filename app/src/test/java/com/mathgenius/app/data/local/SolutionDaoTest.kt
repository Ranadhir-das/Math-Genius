package com.mathgenius.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SolutionDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: SolutionDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.solutionDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun freshDatabaseStartsEmptyWithoutDummyRecords() = runTest {
        val all = dao.observeAllSolutions().first()
        assertTrue(all.isEmpty())
    }

    @Test
    fun insertAndObserveReturnsReverseChronologicalOrderAndRespectsLimit() = runTest {
        val olderId = dao.insertSolution(
            sampleEntity(question = "2 + 2", createdAt = 1_000L)
        )
        val newerId = dao.insertSolution(
            sampleEntity(question = "3 × 4", createdAt = 2_000L)
        )
        val newestId = dao.insertSolution(
            sampleEntity(question = "√(81)", createdAt = 3_000L)
        )

        val all = dao.observeAllSolutions().first()
        assertEquals(listOf(newestId, newerId, olderId), all.map { it.id })

        val recentTwo = dao.observeRecentSolutions(limit = 2).first()
        assertEquals(listOf(newestId, newerId), recentTwo.map { it.id })
    }

    @Test
    fun getByIdBookmarkAndDeleteWorkDeterministically() = runTest {
        val id = dao.insertSolution(
            sampleEntity(question = "5^2", createdAt = 5_000L, isBookmarked = false)
        )

        val loaded = dao.getSolutionById(id)
        assertNotNull(loaded)
        assertEquals("5^2", loaded?.originalQuestion)
        assertFalse(loaded?.isBookmarked == true)

        val updatedRows = dao.updateBookmarkStatus(id = id, isBookmarked = true)
        assertEquals(1, updatedRows)
        val bookmarked = dao.observeBookmarkedSolutions().first()
        assertEquals(1, bookmarked.size)
        assertEquals(id, bookmarked.first().id)

        dao.updateBookmarkStatus(id = id, isBookmarked = false)
        assertTrue(dao.observeBookmarkedSolutions().first().isEmpty())

        val deletedRows = dao.deleteSolutionById(id)
        assertEquals(1, deletedRows)
        assertNull(dao.getSolutionById(id))
    }

    private fun sampleEntity(
        question: String,
        createdAt: Long,
        isBookmarked: Boolean = false
    ) = SolutionEntity(
        originalQuestion = question,
        normalizedExpression = question,
        finalAnswer = "recorded-in-test",
        solutionStepsJson = "[]",
        mathematicsCategory = "arithmetic",
        solvingMode = "offline_engine",
        createdAt = createdAt,
        isBookmarked = isBookmarked
    )
}
