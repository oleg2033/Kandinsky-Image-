package ru.kandinsky.generator.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GenerationDao {

    @Query("SELECT * FROM generations ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<GenerationEntity>>

    @Query("SELECT * FROM generations WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): GenerationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: GenerationEntity)

    @Query("UPDATE generations SET status = :status, reason = :reason, completedAt = :completedAt WHERE id = :id")
    suspend fun markFailed(id: String, status: String = "fail", reason: String?, completedAt: Long?)

    @Query("UPDATE generations SET status = 'processing' WHERE id = :id")
    suspend fun markProcessing(id: String)

    @Query("UPDATE generations SET status = 'done', localImagePaths = :pathsJson, reason = NULL, completedAt = :completedAt WHERE id = :id")
    suspend fun markDone(id: String, pathsJson: String, completedAt: Long)

    @Query("DELETE FROM generations WHERE id = :id")
    suspend fun deleteById(id: String)
}
