package com.lumenvid.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * PROFILE-05: per-profile saved videos. CASCADE FK guarantees no orphaned rows
 * when a profile is deleted; the (profileId, videoId) unique index prevents
 * double-saving and the profileId index keeps per-profile queries fast.
 */
@Entity(
    tableName = "favorite_videos",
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
        Index(value = ["profileId", "videoId"], unique = true)
    ]
)
data class FavoriteVideoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: String,
    val videoId: String,
    val channelId: String?,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String,
    val durationSeconds: Long = 0L,
    val addedAt: Long
)
