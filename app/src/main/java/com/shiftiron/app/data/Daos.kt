package com.shiftiron.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises ORDER BY sortIndex")
    fun observe(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY sortIndex")
    suspend fun all(): List<ExerciseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ExerciseEntity>)

    @Query("DELETE FROM exercises")
    suspend fun clear()
}

@Dao
interface ProgramDao {
    @Query("SELECT * FROM programs ORDER BY sortIndex")
    fun observe(): Flow<List<ProgramEntity>>

    @Query("SELECT * FROM programs ORDER BY sortIndex")
    suspend fun all(): List<ProgramEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ProgramEntity>)

    @Query("DELETE FROM programs")
    suspend fun clear()
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    fun observe(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    suspend fun all(): List<SessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<SessionEntity>)

    @Query("DELETE FROM sessions")
    suspend fun clear()
}

@Dao
interface FuelDao {
    @Query("SELECT * FROM fuel_updates")
    fun observe(): Flow<List<FuelUpdateEntity>>

    @Query("SELECT * FROM fuel_updates WHERE date = :date LIMIT 1")
    suspend fun forDate(date: String): FuelUpdateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: FuelUpdateEntity)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = 1")
    fun observe(): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = 1")
    suspend fun get(): SettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SettingsEntity)
}
