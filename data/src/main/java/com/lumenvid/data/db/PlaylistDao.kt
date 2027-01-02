package com.lumenvid.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** PROFILE-05: every statement is scoped to one profileId. */
@Dao
interface PlaylistDao {

    @Query("SELECT * FROM playlists WHERE profileId = :profileId ORDER BY createdAt DESC")
    suspend fun getAll(profileId: String): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :playlistId AND profileId = :profileId")
    suspend fun getById(profileId: String, playlistId: Long): PlaylistEntity?

    /** @return the new row id. */
    @Insert
    suspend fun insert(entity: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :playlistId AND profileId = :profileId")
    suspend fun rename(profileId: String, playlistId: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId AND profileId = :profileId")
    suspend fun delete(profileId: String, playlistId: Long)

    // ---- items ----

    @Query(
        "SELECT * FROM playlist_items WHERE profileId = :profileId AND playlistId = :playlistId " +
            "ORDER BY position ASC, addedAt ASC"
    )
    suspend fun getItems(profileId: String, playlistId: Long): List<PlaylistItemEntity>

    @Query(
        "SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_items " +
            "WHERE playlistId = :playlistId AND profileId = :profileId"
    )
    suspend fun nextPosition(profileId: String, playlistId: Long): Int

    /** IGNORE on the (playlistId, videoId) unique index: duplicates are a no-op. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertItem(entity: PlaylistItemEntity)

    @Query(
        "DELETE FROM playlist_items WHERE id = :itemId AND profileId = :profileId AND playlistId = :playlistId"
    )
    suspend fun deleteItem(profileId: String, playlistId: Long, itemId: Long)

    @Query(
        "SELECT EXISTS(SELECT 1 FROM playlists WHERE id = :playlistId AND profileId = :profileId)"
    )
    suspend fun playlistExists(profileId: String, playlistId: Long): Boolean
}
