package com.lumenvid.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

data class ColorPreset(val key: String, val color: Color)

data class IconPreset(val key: String, val icon: ImageVector)

object ProfileUiPresets {

    val colorPresets = listOf(
        ColorPreset("violet", Color(0xFF6750A4)),
        ColorPreset("blue", Color(0xFF1565C0)),
        ColorPreset("green", Color(0xFF2E7D32)),
        ColorPreset("orange", Color(0xFFEF6C00)),
        ColorPreset("pink", Color(0xFFAD1457)),
        ColorPreset("teal", Color(0xFF00695C))
    )

    val iconPresets = listOf(
        IconPreset("person", Icons.Filled.Person),
        IconPreset("home", Icons.Filled.Home),
        IconPreset("star", Icons.Filled.Star),
        IconPreset("search", Icons.Filled.Search),
        IconPreset("play", Icons.Filled.PlayArrow),
        IconPreset("favorite", Icons.Filled.Favorite),
        IconPreset("settings", Icons.Filled.Settings)
    )

    fun colorFor(colorKey: String): Color =
        colorPresets.firstOrNull { it.key == colorKey }?.color ?: colorPresets.first().color

    fun iconFor(iconKey: String): ImageVector =
        iconPresets.firstOrNull { it.key == iconKey }?.icon ?: iconPresets.first().icon
}
