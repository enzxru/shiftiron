package com.shiftiron.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ExerciseEntity::class,
        ProgramEntity::class,
        SessionEntity::class,
        SettingsEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ShiftIronDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao
    abstract fun programs(): ProgramDao
    abstract fun sessions(): SessionDao
    abstract fun settings(): SettingsDao

    companion object {
        @Volatile private var instance: ShiftIronDatabase? = null

        fun get(context: Context): ShiftIronDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ShiftIronDatabase::class.java,
                    "shiftiron.db",
                ).build().also { instance = it }
            }
        }
    }
}
