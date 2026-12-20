package com.mathgenius.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mathgenius.app.data.local.AppDatabase
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.SolvingMode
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
class LocalSolutionRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: LocalSolutionRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = LocalSolutionRepository(database.solutionDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun repositoryMapsDomainFieldsAndSupportsCrudAndBookmark() = runTest {
        val input = SolutionRecord(
            originalQuestion = "2x + 4 = 10",
            normalizedExpression = "2*x+4=10",
            finalAnswer = "x = 3",
            solutionStepsJson = """[{"step":1,"text":"Subtract 4 from both sides"}]""",
            mathematicsCategory = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            createdAt = 123_456L,
            isBookmarked = false
        )

        val savedId = repository.saveSolution(input)
        val fetched = repository.getSolutionById(savedId)

        assertNotNull(fetched)
        assertEquals(savedId, fetched?.id)
        assertEquals(MathCategory.ALGEBRA, fetched?.mathematicsCategory)
        assertEquals(SolvingMode.OFFLINE_ENGINE, fetched?.solvingMode)
        assertEquals(input.solutionStepsJson, fetched?.solutionStepsJson)
        assertFalse(fetched?.isBookmarked == true)

        assertTrue(repository.setBookmarked(savedId, true))
        val observed = repository.observeSolutionById(savedId).first()
        assertTrue(observed?.isBookmarked == true)

        assertTrue(repository.deleteSolution(savedId))
        assertNull(repository.getSolutionById(savedId))
        assertFalse(repository.deleteSolution(savedId))
    }
}
