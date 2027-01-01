package com.lumenvid.domain.model

import java.util.UUID

data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val pinHash: String? = null,
    val isActive: Boolean = false,
    val colorKey: String = "violet",
    val iconKey: String = "person"
)
