package com.lumenvid.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** PROFILE-05: every statement is scoped to one profileId. */
@Dao
interface FavoriteVideoDao {

    @Query("SELECT * FROM favorite_videos WHERE profileId = :profileId ORDER BY addedAt DESC")
    suspend fun getAll(profileId: String): List<FavoriteVideoEntity>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM favorite_videos WHERE profileId = :profileId AND videoId = :videoId)"
    )
    suspend fun exists(profileId: String, videoId: String): Boolean

    /** REPLACE on the (profileId, videoId) unique index re-bookmarks in place. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: FavoriteVideoEntity)

    @Query("DELETE FROM favorite_videos WHERE profileId = :profileId AND videoId = :videoId")
    suspend fun delete(profileId: String, videoId: String)
}
