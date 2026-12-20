package com.mathgenius.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Primary local Room database for Math Genius.
 *
 * Production instances intentionally start empty (no dummy seed data).
 * Schema JSON is exported to `app/schemas/` via KSP to support deterministic
 * future migrations across phases.
 */
@Database(
    entities = [SolutionEntity::class],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun solutionDao(): SolutionDao

    companion object {
        const val DATABASE_NAME = "math_genius.db"

        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME
            ).build()
        }
    }
}
