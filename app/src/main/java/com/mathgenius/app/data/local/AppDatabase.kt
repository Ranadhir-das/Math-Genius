package com.mathgenius.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Primary local Room database for Math Genius.
 *
 * Production instances intentionally start empty (no dummy seed data).
 * Schema JSON is exported to `app/schemas/` via KSP for deterministic migrations.
 */
@Database(
    entities = [SolutionEntity::class],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun solutionDao(): SolutionDao

    companion object {
        const val DATABASE_NAME = "math_genius.db"

        /**
         * Non-destructive migration from Phase 1/2 schema (v1) to Phase 3 schema (v2):
         * adds `input_source` with default `'typed'` so existing history records remain intact.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE solutions ADD COLUMN input_source TEXT NOT NULL DEFAULT 'typed'"
                )
            }
        }

        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}
