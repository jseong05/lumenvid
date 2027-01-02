package com.lumenvid.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

/** PROFILE-05: every statement is scoped to one profileId. */
@Dao
interface StudyMemoDao {

    @Query(
        "SELECT * FROM study_memos WHERE profileId = :profileId " +
            "ORDER BY createdAt DESC LIMIT 200"
    )
    suspend fun getAll(profileId: String): List<StudyMemoEntity>

    @Query(
        "SELECT * FROM study_memos WHERE profileId = :profileId AND mediaKey = :mediaKey " +
            "ORDER BY timestampMs ASC"
    )
    suspend fun getByMedia(profileId: String, mediaKey: String): List<StudyMemoEntity>

    @Insert
    suspend fun insert(entity: StudyMemoEntity): Long

    @Query(
        "UPDATE study_memos SET content = :content, folder = :folder, updatedAt = :updatedAt " +
            "WHERE profileId = :profileId AND id = :memoId"
    )
    suspend fun updateContent(
        profileId: String,
        memoId: Long,
        content: String,
        folder: String,
        updatedAt: Long
    )

    @Query("DELETE FROM study_memos WHERE profileId = :profileId AND id = :memoId")
    suspend fun delete(profileId: String, memoId: Long)
}
