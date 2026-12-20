package com.mathgenius.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseInstrumentedTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: SolutionDao

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = database.solutionDao()
    }

    @After
    fun closeDb() {
        database.close()
    }

    @Test
    fun insertBookmarkAndDeleteOnAndroidSqlite() = runBlocking {
        assertTrue(dao.observeAllSolutions().first().isEmpty())

        val id = dao.insertSolution(
            SolutionEntity(
                originalQuestion = "3^2 + 4^2",
                normalizedExpression = "3^2+4^2",
                finalAnswer = "25",
                solutionStepsJson = "[]",
                mathematicsCategory = "arithmetic",
                solvingMode = "offline_engine",
                createdAt = System.currentTimeMillis(),
                isBookmarked = false
            )
        )

        assertEquals(1, dao.updateBookmarkStatus(id, true))
        assertTrue(dao.getSolutionById(id)?.isBookmarked == true)

        assertEquals(1, dao.deleteSolutionById(id))
        assertNull(dao.getSolutionById(id))
    }
}
