package com.lumenvid.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** PROFILE-05: every statement is scoped to one profileId. */
@Dao
interface SubscribedChannelDao {

    @Query("SELECT * FROM subscribed_channels WHERE profileId = :profileId ORDER BY addedAt DESC")
    suspend fun getAll(profileId: String): List<SubscribedChannelEntity>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM subscribed_channels WHERE profileId = :profileId AND channelId = :channelId)"
    )
    suspend fun exists(profileId: String, channelId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: SubscribedChannelEntity)

    @Query("DELETE FROM subscribed_channels WHERE profileId = :profileId AND channelId = :channelId")
    suspend fun delete(profileId: String, channelId: String)
}
