package com.lumenvid.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** PROFILE-05: every statement is scoped to one profileId. */
@Dao
interface WatchHistoryDao {

    @Query(
        "SELECT * FROM watch_history WHERE profileId = :profileId ORDER BY watchedAt DESC LIMIT 100"
    )
    suspend fun getRecent(profileId: String): List<WatchHistoryEntity>

    /** REPLACE upserts on (profileId, videoId): re-watching refreshes position + time. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE profileId = :profileId")
    suspend fun clear(profileId: String)
}
