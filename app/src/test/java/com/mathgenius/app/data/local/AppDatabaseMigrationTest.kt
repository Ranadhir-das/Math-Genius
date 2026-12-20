package com.mathgenius.app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mathgenius.math.model.QuestionSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies non-destructive Room schema migration from v1 (Phase 1/2) to v2 (Phase 3),
 * ensuring legacy saved solutions remain intact with `input_source = 'typed'` and new
 * camera/gallery sources persist accurately.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDatabaseMigrationTest {

    @Test
    fun migration1To2PreservesExistingRowsAndDefaultsInputSourceToTyped() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v1_to_v2.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // 1. Create an authentic Phase 1/2 Room v1 SQLite database manually
        val v1Db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        v1Db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `solutions` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `original_question` TEXT NOT NULL,
                `normalized_expression` TEXT NOT NULL,
                `final_answer` TEXT NOT NULL,
                `solution_steps_json` TEXT NOT NULL,
                `mathematics_category` TEXT NOT NULL,
                `solving_mode` TEXT NOT NULL,
                `created_at` INTEGER NOT NULL,
                `is_bookmarked` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        v1Db.execSQL("CREATE INDEX IF NOT EXISTS `index_solutions_created_at` ON `solutions` (`created_at`)")
        v1Db.execSQL("CREATE INDEX IF NOT EXISTS `index_solutions_is_bookmarked` ON `solutions` (`is_bookmarked`)")
        v1Db.execSQL(
            """
            INSERT INTO solutions (
                original_question, normalized_expression, final_answer,
                solution_steps_json, mathematics_category, solving_mode,
                created_at, is_bookmarked
            ) VALUES (
                '3x+7=22', '3x+7=22', 'x = 5', '[]', 'algebra', 'offline_engine', 1000, 1
            )
            """.trimIndent()
        )
        v1Db.version = 1
        v1Db.close()

        // 2. Open with Room v2 + MIGRATION_1_2 and validate migrated data & new source writes
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = migratedDb.solutionDao()
            val allAfterMigration = dao.observeAllSolutions().first()
            assertEquals(1, allAfterMigration.size)
            val legacy = allAfterMigration.first().toDomain()
            assertEquals("3x+7=22", legacy.originalQuestion)
            assertEquals("x = 5", legacy.finalAnswer)
            assertEquals(QuestionSource.TYPED, legacy.inputSource)

            // Insert camera-scanned and gallery-imported records under schema v2
            val camId = dao.insertSolution(
                SolutionEntity(
                    originalQuestion = "x^2 - 5x + 6 = 0",
                    normalizedExpression = "x^2-5x+6=0",
                    finalAnswer = "x = 2, x = 3",
                    solutionStepsJson = "[]",
                    mathematicsCategory = "algebra",
                    solvingMode = "offline_engine",
                    createdAt = 2000L,
                    isBookmarked = false,
                    inputSource = QuestionSource.CAMERA_SCAN.storageKey
                )
            )
            val galId = dao.insertSolution(
                SolutionEntity(
                    originalQuestion = "20% of 150",
                    normalizedExpression = "20% of 150",
                    finalAnswer = "30",
                    solutionStepsJson = "[]",
                    mathematicsCategory = "arithmetic",
                    solvingMode = "offline_engine",
                    createdAt = 3000L,
                    isBookmarked = false,
                    inputSource = QuestionSource.GALLERY_IMPORT.storageKey
                )
            )

            assertEquals(QuestionSource.CAMERA_SCAN, dao.getSolutionById(camId)?.toDomain()?.inputSource)
            assertEquals(QuestionSource.GALLERY_IMPORT, dao.getSolutionById(galId)?.toDomain()?.inputSource)
            assertNotNull(dao.getSolutionById(legacy.id))
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
