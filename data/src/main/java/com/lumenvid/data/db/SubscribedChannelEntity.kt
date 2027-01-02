package com.lumenvid.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * PROFILE-05: per-profile local channel subscriptions (official-API metadata
 * only; subscriptions are stored locally, never synced anywhere).
 */
@Entity(
    tableName = "subscribed_channels",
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
        Index(value = ["profileId", "channelId"], unique = true)
    ]
)
data class SubscribedChannelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: String,
    val channelId: String,
    val title: String,
    val thumbnailUrl: String,
    val addedAt: Long
)
