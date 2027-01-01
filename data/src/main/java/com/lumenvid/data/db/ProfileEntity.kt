package com.lumenvid.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val pinHash: String?,
    val isActive: Boolean,
    val colorKey: String = "violet",
    val iconKey: String = "person"
)
