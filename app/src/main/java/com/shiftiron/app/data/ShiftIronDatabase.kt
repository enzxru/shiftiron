package com.shiftiron.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ExerciseEntity::class,
        ProgramEntity::class,
        SessionEntity::class,
        SettingsEntity::class,
        FuelUpdateEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class ShiftIronDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao
    abstract fun programs(): ProgramDao
    abstract fun sessions(): SessionDao
    abstract fun settings(): SettingsDao
    abstract fun fuel(): FuelDao

    companion object {
        @Volatile private var instance: ShiftIronDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fuel_updates` (
                        `date` TEXT NOT NULL,
                        `caloriesConsumed` INTEGER NOT NULL,
                        `calorieCeiling` INTEGER NOT NULL,
                        `proteinG` INTEGER NOT NULL,
                        `carbsG` INTEGER NOT NULL,
                        `fatG` INTEGER NOT NULL,
                        `fatHardCapG` INTEGER NOT NULL,
                        `stepsToday` INTEGER NOT NULL,
                        `updatedAtEpoch` INTEGER NOT NULL,
                        `source` TEXT NOT NULL,
                        PRIMARY KEY(`date`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `shiftSource` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun get(context: Context): ShiftIronDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ShiftIronDatabase::class.java,
                    "shiftiron.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { instance = it }
            }
        }
    }
}
