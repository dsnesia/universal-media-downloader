package com.umd.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.umd.app.di.AppContainer
import com.umd.app.ui.downloads.DownloadsScreen
import com.umd.app.ui.home.HomeScreen
import com.umd.app.ui.library.LibraryScreen
import com.umd.app.ui.settings.SettingsScreen

enum class UmdRoute(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Home", Icons.Default.Home),
    DOWNLOADS("downloads", "Downloads", Icons.Default.Download),
    LIBRARY("library", "Library", Icons.Default.Folder),
    SETTINGS("settings", "Settings", Icons.Default.Settings)
}

@Composable
fun UmdAppRoot(container: AppContainer) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    Scaffold(
        bottomBar = {
            NavigationBar {
                UmdRoute.entries.forEach { dest ->
                    NavigationBarItem(
                        selected = currentRoute == dest.route,
                        onClick = {
                            navController.navigate(dest.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(imageVector = dest.icon, contentDescription = dest.label) },
                        label = { Text(dest.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = UmdRoute.HOME.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(UmdRoute.HOME.route) {
                HomeScreen(
                    container = container,
                    onGoToDownloads = {
                        navController.navigate(UmdRoute.DOWNLOADS.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(UmdRoute.DOWNLOADS.route) {
                DownloadsScreen(container = container)
            }
            composable(UmdRoute.LIBRARY.route) {
                LibraryScreen(container = container)
            }
            composable(UmdRoute.SETTINGS.route) {
                SettingsScreen(container = container)
            }
        }
    }
}
