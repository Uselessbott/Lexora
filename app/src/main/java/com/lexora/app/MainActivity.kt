package com.lexora.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lexora.app.data.local.datastore.LexoraPrefs
import com.lexora.app.ui.navigation.Dest
import com.lexora.app.ui.navigation.bottomDestinations
import com.lexora.app.ui.screens.home.HomeScreen
import com.lexora.app.ui.screens.library.LibraryScreen
import com.lexora.app.ui.screens.progress.ProgressScreen
import com.lexora.app.ui.screens.settings.SettingsScreen
import com.lexora.app.ui.theme.LexoraTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as LexoraApplication

        setContent {
            val prefs by app.preferences.flow.collectAsStateWithLifecycle(initialValue = LexoraPrefs())
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route

            LexoraTheme(themeMode = prefs.themeMode) {
                val c = LexoraTheme.colors
                Scaffold(
                    containerColor = c.background,
                    bottomBar = {
                        NavigationBar(
                            containerColor = c.surface,
                            tonalElevation = 0.dp
                        ) {
                            bottomDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = c.accent,
                                        selectedTextColor = c.accent,
                                        indicatorColor = c.accentSoft,
                                        unselectedIconColor = c.textSecondary,
                                        unselectedTextColor = c.textSecondary
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = Dest.Home.route,
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        composable(Dest.Home.route) { HomeScreen(app = app) }
                        composable(Dest.Library.route) { LibraryScreen(app = app) }
                        composable(Dest.Progress.route) { ProgressScreen(app = app) }
                        composable(Dest.Settings.route) { SettingsScreen(app = app) }
                    }
                }
            }
        }
    }
}
