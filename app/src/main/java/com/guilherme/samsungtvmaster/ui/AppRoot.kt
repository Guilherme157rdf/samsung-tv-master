package com.guilherme.samsungtvmaster.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.guilherme.samsungtvmaster.ui.screens.AppsScreen
import com.guilherme.samsungtvmaster.ui.screens.CompatScreen
import com.guilherme.samsungtvmaster.ui.screens.ControlScreen
import com.guilherme.samsungtvmaster.ui.screens.DevicesScreen
import com.guilherme.samsungtvmaster.ui.screens.DiagnosticsScreen
import com.guilherme.samsungtvmaster.ui.screens.HomeScreen
import com.guilherme.samsungtvmaster.ui.screens.MediaScreen
import com.guilherme.samsungtvmaster.ui.screens.MoreScreen
import com.guilherme.samsungtvmaster.ui.screens.SettingsScreen

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Início", Icons.Rounded.Home),
    Tab("control", "Controle", Icons.Rounded.SettingsRemote),
    Tab("media", "Mídia", Icons.Rounded.PlayArrow),
    Tab("devices", "Dispositivos", Icons.Rounded.Tv),
    Tab("more", "Mais", Icons.Rounded.MoreHoriz)
)

@Composable
fun AppRoot(vm: MainViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "home"

    LaunchedEffect(state.toast?.id) {
        val toast = state.toast ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(toast.text)
        vm.consumeToast(toast.id)
    }

    val navigate: (String) -> Unit = { route ->
        navController.navigate(route) { launchSingleTop = true }
    }
    val goBack: () -> Unit = { navController.popBackStack() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (tabs.any { it.route == currentRoute }) {
                NavigationBar {
                    for (tab in tabs) {
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(padding)
        ) {
            composable("home") { HomeScreen(state, vm, navigate) }
            composable("control") { ControlScreen(state, vm) }
            composable("media") { MediaScreen(state, vm) }
            composable("devices") { DevicesScreen(state, vm) }
            composable("more") { MoreScreen(navigate) }
            composable("compat") { CompatScreen(goBack) }
            composable("apps") { AppsScreen(state, vm, goBack) }
            composable("diagnostics") { DiagnosticsScreen(state, vm, goBack) }
            composable("settings") { SettingsScreen(state, vm, goBack) }
        }
    }
}
