package com.lumenvid.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Phase 6 (PROFILE-05): timestamped study memos. Every row belongs to exactly
 * one profile (CASCADE FK + index, same contract as the other content tables).
 * mediaKey is "yt:<videoId>" or "local:<uriHash>"; folder is a free-form tag.
 */
@Entity(
    tableName = "study_memos",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("profileId"),
        Index(value = ["profileId", "mediaKey"])
    ]
)
data class StudyMemoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: String,
    val mediaKey: String,
    val timestampMs: Long,
    val content: String,
    val folder: String,
    val createdAt: Long,
    val updatedAt: Long
)
