package com.akhadir.walkrest.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RunDao {
    @Query("SELECT * FROM runs ORDER BY startedAt ASC")
    fun observeAll(): Flow<List<RunEntity>>

    @Query("SELECT * FROM runs ORDER BY startedAt ASC")
    suspend fun getAll(): List<RunEntity>

    @Insert
    suspend fun insert(run: RunEntity): Long

    @Query("DELETE FROM runs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM runs")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM runs WHERE dateKey = :dateKey AND (phase = 'walk' OR phase IS NULL)")
    fun observeTodayWalkCount(dateKey: String): Flow<Int>
}
