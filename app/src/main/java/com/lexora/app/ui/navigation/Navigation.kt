package com.lexora.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Dest(val route: String, val label: String, val icon: ImageVector) {
    data object Home : Dest("home", "Home", Icons.Outlined.Home)
    data object Library : Dest("library", "Library", Icons.Outlined.AutoStories)
    data object Progress : Dest("progress", "Progress", Icons.Outlined.ShowChart)
    data object Settings : Dest("settings", "Settings", Icons.Outlined.Settings)
}

val bottomDestinations = listOf(Dest.Home, Dest.Library, Dest.Progress, Dest.Settings)
