package com.umd.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistHistoryDao {
    @Query("SELECT * FROM playlist_history ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PlaylistHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: PlaylistHistoryEntity)

    @Query("SELECT * FROM playlist_history WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PlaylistHistoryEntity?

    @Query("DELETE FROM playlist_history WHERE id = :id")
    suspend fun deleteById(id: String)
}
