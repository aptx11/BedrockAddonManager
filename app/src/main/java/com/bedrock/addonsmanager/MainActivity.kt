package com.bedrock.addonsmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.bedrock.addonsmanager.ui.screens.CurseForgeBrowseScreen
import com.bedrock.addonsmanager.ui.screens.CurseForgeDetailScreen
import com.bedrock.addonsmanager.ui.screens.ModManagerScreen
import com.bedrock.addonsmanager.ui.screens.SettingsScreen
import com.bedrock.addonsmanager.ui.screens.WorldsScreen
import com.bedrock.addonsmanager.ui.theme.BedrockAddonManagerTheme
import com.bedrock.addonsmanager.ui.theme.LocalIsAmoledBlack
import com.bedrock.addonsmanager.ui.theme.ThemeViewModel
import com.bedrock.addonsmanager.ui.viewmodel.CurseForgeBrowseViewModel
import com.bedrock.addonsmanager.ui.viewmodel.CurseForgeDetailViewModel
import com.bedrock.addonsmanager.ui.viewmodel.MainViewModel

private object AppRoute {
    const val WORLDS = "worlds"
    const val ADDONS = "addons"
    const val CURSEFORGE = "curseforge"
    const val CURSEFORGE_DETAIL = "curseforge_detail/{contentId}"
    const val SETTINGS = "settings"

    fun curseForgeDetail(contentId: Int): String = "curseforge_detail/$contentId"
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private val themeViewModel: ThemeViewModel by viewModels()
    private val curseForgeBrowseViewModel: CurseForgeBrowseViewModel by viewModels()
    private val curseForgeDetailViewModel: CurseForgeDetailViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val themeSettings by themeViewModel.themeSettings.collectAsState()

            BedrockAddonManagerTheme(settings = themeSettings) {
                val uiState by viewModel.uiState.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }
                val navController = rememberNavController()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination
                val isAmoled = LocalIsAmoledBlack.current

                val navigateToTab: (String) -> Unit = { route ->
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }

                // Display snackbars for user actions / errors with optional Retry action
                LaunchedEffect(uiState.userMessage) {
                    val message = uiState.userMessage ?: return@LaunchedEffect
                    val retryAction = uiState.retryMessageAction
                    val result = snackbarHostState.showSnackbar(
                        message = message,
                        actionLabel = if (retryAction != null) "Retry" else null,
                        duration = if (retryAction != null) SnackbarDuration.Long else SnackbarDuration.Short
                    )
                    viewModel.clearUserMessage()
                    if (result == SnackbarResult.ActionPerformed) {
                        retryAction?.invoke()
                    }
                }

                val showBottomBar = currentDestination?.route != AppRoute.CURSEFORGE_DETAIL

                val topDestinations = remember {
                    listOf(
                        TopLevelDestination(AppRoute.WORLDS, "Worlds", Icons.Default.Public),
                        TopLevelDestination(AppRoute.ADDONS, "Addons", Icons.Default.Extension),
                        TopLevelDestination(AppRoute.CURSEFORGE, "CurseForge", Icons.Default.Cloud),
                        TopLevelDestination(AppRoute.SETTINGS, "Settings", Icons.Default.Settings)
                    )
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (showBottomBar) {
                            Column {
                                if (isAmoled) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                        thickness = 1.dp
                                    )
                                }
                                NavigationBar(
                                    containerColor = if (isAmoled) {
                                        MaterialTheme.colorScheme.surface
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    tonalElevation = if (isAmoled) 0.dp else 3.dp
                                ) {
                                    topDestinations.forEach { dest ->
                                        val selected = currentDestination?.hierarchy?.any {
                                            it.route == dest.route ||
                                                (dest.route == AppRoute.CURSEFORGE && it.route == AppRoute.CURSEFORGE_DETAIL)
                                        } == true

                                        NavigationBarItem(
                                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                                            label = {
                                                Text(
                                                    text = dest.label,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                            },
                                            selected = selected,
                                            onClick = { navigateToTab(dest.route) },
                                            alwaysShowLabel = true,
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.WORLDS,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        composable(AppRoute.WORLDS) {
                            WorldsScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                onWorldSelected = { world ->
                                    viewModel.selectWorld(world)
                                    navigateToTab(AppRoute.ADDONS)
                                },
                                onOpenSettings = { navigateToTab(AppRoute.SETTINGS) },
                                onCurseForgeClick = { navigateToTab(AppRoute.CURSEFORGE) }
                            )
                        }

                        composable(AppRoute.ADDONS) {
                            ModManagerScreen(
                                world = uiState.selectedWorld,
                                viewModel = viewModel,
                                uiState = uiState,
                                onBackToWorlds = {
                                    viewModel.selectWorld(null)
                                    navigateToTab(AppRoute.WORLDS)
                                },
                                onOpenWorld = { world ->
                                    viewModel.selectWorld(world)
                                },
                                onBrowseCurseForge = { navigateToTab(AppRoute.CURSEFORGE) },
                                onOpenSettings = { navigateToTab(AppRoute.SETTINGS) }
                            )
                        }

                        composable(AppRoute.CURSEFORGE) {
                            CurseForgeBrowseScreen(
                                viewModel = curseForgeBrowseViewModel,
                                onContentClick = { contentId ->
                                    navController.navigate(AppRoute.curseForgeDetail(contentId)) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(
                            route = AppRoute.CURSEFORGE_DETAIL,
                            arguments = listOf(navArgument("contentId") { type = NavType.IntType })
                        ) { backStackEntry ->
                            val contentId = backStackEntry.arguments?.getInt("contentId") ?: 0
                            CurseForgeDetailScreen(
                                viewModel = curseForgeDetailViewModel,
                                contentId = contentId,
                                onBack = { navController.popBackStack() },
                                onInstallComplete = { viewModel.refreshWorldsAndLocalPacks() }
                            )
                        }

                        composable(AppRoute.SETTINGS) {
                            SettingsScreen(
                                themeViewModel = themeViewModel,
                                mainViewModel = viewModel
                            )
                        }
                    }
                }
            }
        }
    }
}
