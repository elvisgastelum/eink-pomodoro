package com.elvisgastelum.einkpomodoro.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Room database for labels and session records.
 *
 * This package and `app/schemas/` are a frozen contract: any schema change requires a version
 * bump and a migration.
 */
@Database(
    entities = [LabelEntity::class, SessionEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class PomodoroDatabase : RoomDatabase() {
    abstract fun labelDao(): LabelDao

    abstract fun sessionDao(): SessionDao

    companion object {
        const val NAME = "eink_pomodoro.db"

        /** Single production entry point for the DI container; call once per process. */
        fun create(context: Context): PomodoroDatabase =
            Room.databaseBuilder(context.applicationContext, PomodoroDatabase::class.java, NAME).build()

        /** In-memory database for tests. */
        fun createInMemory(context: Context): PomodoroDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, PomodoroDatabase::class.java).build()
    }
}
