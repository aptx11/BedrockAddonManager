package com.bedrock.addonsmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.bedrock.addonsmanager.ui.components.AnimatedAppBackground
import com.bedrock.addonsmanager.ui.components.FloatingGlassNavBar
import com.bedrock.addonsmanager.ui.components.GlassNavItem
import com.bedrock.addonsmanager.ui.screens.CurseForgeBrowseScreen
import com.bedrock.addonsmanager.ui.screens.CurseForgeDetailScreen
import com.bedrock.addonsmanager.ui.screens.ModManagerScreen
import com.bedrock.addonsmanager.ui.screens.SettingsScreen
import com.bedrock.addonsmanager.ui.screens.WorldsScreen
import com.bedrock.addonsmanager.ui.theme.BedrockAddonManagerTheme
import com.bedrock.addonsmanager.ui.theme.LocalAlwaysShowNavBar
import com.bedrock.addonsmanager.ui.theme.LocalGlassNavBar
import com.bedrock.addonsmanager.ui.theme.LocalIsAmoledBlack
import com.bedrock.addonsmanager.ui.theme.ThemeViewModel
import com.bedrock.addonsmanager.ui.viewmodel.CurseForgeBrowseViewModel
import com.bedrock.addonsmanager.ui.viewmodel.CurseForgeDetailViewModel
import com.bedrock.addonsmanager.ui.viewmodel.MainViewModel

private sealed class AppRoute(val route: String) {
    data object Worlds : AppRoute("worlds")
    data object Addons : AppRoute("addons")
    data object CurseForge : AppRoute("curseforge")
    data object Settings : AppRoute("settings")
    data object CurseForgeDetail : AppRoute("curseforge_detail/{$ARG_CONTENT_ID}") {
        fun createRoute(contentId: Int): String = "curseforge_detail/$contentId"
    }

    companion object {
        const val ARG_CONTENT_ID = "contentId"
    }
}

private data class TopLevelDestination(
    val route: AppRoute,
    @StringRes val labelRes: Int,
    val icon: ImageVector
)

private const val TAB_FADE_IN_MS = 220
private const val TAB_FADE_OUT_MS = 160
private const val DETAIL_SLIDE_MS = 280

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private val themeViewModel: ThemeViewModel by viewModels()
    private val curseForgeBrowseViewModel: CurseForgeBrowseViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val themeSettings by themeViewModel.themeSettings.collectAsStateWithLifecycle()

            BedrockAddonManagerTheme(settings = themeSettings) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }
                val navController = rememberNavController()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination
                val isAmoled = LocalIsAmoledBlack.current
                val useGlassNavBar = LocalGlassNavBar.current
                val alwaysShowNavBar = LocalAlwaysShowNavBar.current
                val retryLabel = stringResource(R.string.action_retry)

                var isNavBarCompact by remember { mutableStateOf(false) }

                // Expand the nav bar whenever the user toggles "Always show navigation bar" on or switches tabs.
                LaunchedEffect(alwaysShowNavBar, currentDestination?.route) {
                    if (alwaysShowNavBar) {
                        isNavBarCompact = false
                    } else {
                        isNavBarCompact = false
                    }
                }

                // Detect scroll direction across any screen to shrink/expand the navigation bar smoothly.
                val navBarScrollConnection = remember(alwaysShowNavBar) {
                    object : NestedScrollConnection {
                        private var accumulated = 0f
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (alwaysShowNavBar) return Offset.Zero
                            if (source == NestedScrollSource.UserInput) {
                                accumulated += available.y
                                if (accumulated < -40f) {
                                    isNavBarCompact = true
                                    accumulated = 0f
                                } else if (accumulated > 32f) {
                                    isNavBarCompact = false
                                    accumulated = 0f
                                }
                            }
                            return Offset.Zero
                        }
                    }
                }

                val navigateToTab: (AppRoute) -> Unit = { destination ->
                    navController.navigate(destination.route) {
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
                        actionLabel = if (retryAction != null) retryLabel else null,
                        duration = if (retryAction != null) SnackbarDuration.Long else SnackbarDuration.Short
                    )
                    viewModel.clearUserMessage()
                    if (result == SnackbarResult.ActionPerformed) {
                        retryAction?.invoke()
                    }
                }

                val showBottomBar = currentDestination?.route != AppRoute.CurseForgeDetail.route

                val topDestinations = remember {
                    listOf(
                        TopLevelDestination(AppRoute.Worlds, R.string.nav_worlds, Icons.Default.Public),
                        TopLevelDestination(AppRoute.Addons, R.string.nav_addons, Icons.Default.Extension),
                        TopLevelDestination(AppRoute.CurseForge, R.string.nav_curseforge, Icons.Default.Cloud),
                        TopLevelDestination(AppRoute.Settings, R.string.nav_settings, Icons.Default.Settings)
                    )
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedAppBackground()

                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        AnimatedVisibility(
                            visible = showBottomBar,
                            enter = if (useGlassNavBar) {
                                slideInVertically(
                                    initialOffsetY = { it / 2 },
                                    animationSpec = tween(DETAIL_SLIDE_MS)
                                ) + fadeIn(animationSpec = tween(TAB_FADE_IN_MS))
                            } else {
                                expandVertically(
                                    animationSpec = tween(DETAIL_SLIDE_MS),
                                    expandFrom = Alignment.Top
                                ) + fadeIn(animationSpec = tween(TAB_FADE_IN_MS))
                            },
                            exit = if (useGlassNavBar) {
                                slideOutVertically(
                                    targetOffsetY = { it / 2 },
                                    animationSpec = tween(DETAIL_SLIDE_MS)
                                ) + fadeOut(animationSpec = tween(TAB_FADE_OUT_MS))
                            } else {
                                shrinkVertically(
                                    animationSpec = tween(DETAIL_SLIDE_MS),
                                    shrinkTowards = Alignment.Top
                                ) + fadeOut(animationSpec = tween(TAB_FADE_OUT_MS))
                            }
                        ) {
                            if (useGlassNavBar) {
                                val glassItems = topDestinations.map { dest ->
                                    val label = stringResource(dest.labelRes)
                                    val selected = currentDestination?.hierarchy?.any {
                                        it.route == dest.route.route ||
                                            (dest.route == AppRoute.CurseForge && it.route == AppRoute.CurseForgeDetail.route)
                                    } == true
                                    GlassNavItem(
                                        id = dest.route.route,
                                        label = label,
                                        icon = dest.icon,
                                        selected = selected,
                                        onClick = { navigateToTab(dest.route) }
                                    )
                                }
                                FloatingGlassNavBar(
                                    items = glassItems,
                                    isCompact = !alwaysShowNavBar && isNavBarCompact
                                )
                            } else {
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
                                        tonalElevation = if (isAmoled) 0.dp else 2.dp
                                    ) {
                                        topDestinations.forEach { dest ->
                                            val label = stringResource(dest.labelRes)
                                            val selected = currentDestination?.hierarchy?.any {
                                                it.route == dest.route.route ||
                                                    (dest.route == AppRoute.CurseForge && it.route == AppRoute.CurseForgeDetail.route)
                                            } == true

                                            NavigationBarItem(
                                                icon = { Icon(dest.icon, contentDescription = label) },
                                                label = {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                        maxLines = 1
                                                    )
                                                },
                                                selected = selected,
                                                onClick = { navigateToTab(dest.route) },
                                                alwaysShowLabel = alwaysShowNavBar || !isNavBarCompact,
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
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Worlds.route,
                        enterTransition = {
                            fadeIn(animationSpec = tween(TAB_FADE_IN_MS)) +
                                scaleIn(initialScale = 0.96f, animationSpec = tween(TAB_FADE_IN_MS))
                        },
                        exitTransition = {
                            fadeOut(animationSpec = tween(TAB_FADE_OUT_MS))
                        },
                        popEnterTransition = {
                            fadeIn(animationSpec = tween(TAB_FADE_IN_MS)) +
                                scaleIn(initialScale = 0.96f, animationSpec = tween(TAB_FADE_IN_MS))
                        },
                        popExitTransition = {
                            fadeOut(animationSpec = tween(TAB_FADE_OUT_MS))
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(navBarScrollConnection)
                            .padding(
                                top = innerPadding.calculateTopPadding(),
                                bottom = if (useGlassNavBar && showBottomBar) 0.dp else innerPadding.calculateBottomPadding()
                            )
                            .imePadding()
                    ) {
                        composable(AppRoute.Worlds.route) {
                            WorldsScreen(
                                viewModel = viewModel,
                                worldsCount = uiState.worlds.size,
                                isLoadingWorlds = uiState.isLoadingWorlds,
                                isImporting = uiState.isImporting,
                                isRootGranted = uiState.isRootGranted,
                                storageAccess = uiState.storageAccess,
                                currentBasePath = uiState.currentBasePath,
                                worldSortOrder = uiState.worldSortOrder,
                                onWorldSelected = { world ->
                                    viewModel.selectWorld(world)
                                    navigateToTab(AppRoute.Addons)
                                },
                                onOpenSettings = { navigateToTab(AppRoute.Settings) },
                                onCurseForgeClick = { navigateToTab(AppRoute.CurseForge) }
                            )
                        }

                        composable(AppRoute.Addons.route) {
                            ModManagerScreen(
                                world = uiState.selectedWorld,
                                viewModel = viewModel,
                                isLoadingMods = uiState.isLoadingMods,
                                isSaving = uiState.isSaving,
                                isImporting = uiState.isImporting,
                                storageAccess = uiState.storageAccess,
                                resourcePackCount = uiState.resourcePacks.size,
                                behaviorPackCount = uiState.behaviorPacks.size,
                                skinPackCount = uiState.skinPacks.size,
                                worldCount = uiState.worlds.size,
                                totalPackCount = uiState.totalPackCount,
                                activeCountTotal = uiState.activeCountTotal,
                                selectedPackKeys = uiState.selectedPackKeys,
                                sortOrder = uiState.sortOrder,
                                packTypeFilter = uiState.packTypeFilter,
                                onBackToWorlds = {
                                    viewModel.selectWorld(null)
                                    navigateToTab(AppRoute.Worlds)
                                },
                                onOpenWorld = { world ->
                                    viewModel.selectWorld(world)
                                },
                                onBrowseCurseForge = { navigateToTab(AppRoute.CurseForge) },
                                onOpenSettings = { navigateToTab(AppRoute.Settings) }
                            )
                        }

                        composable(AppRoute.CurseForge.route) {
                            CurseForgeBrowseScreen(
                                viewModel = curseForgeBrowseViewModel,
                                onContentClick = { contentId ->
                                    navController.navigate(AppRoute.CurseForgeDetail.createRoute(contentId)) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(
                            route = AppRoute.CurseForgeDetail.route,
                            arguments = listOf(navArgument(AppRoute.ARG_CONTENT_ID) { type = NavType.IntType }),
                            enterTransition = {
                                slideInHorizontally(
                                    initialOffsetX = { fullWidth -> fullWidth / 4 },
                                    animationSpec = tween(DETAIL_SLIDE_MS)
                                ) + fadeIn(animationSpec = tween(DETAIL_SLIDE_MS))
                            },
                            exitTransition = {
                                slideOutHorizontally(
                                    targetOffsetX = { fullWidth -> fullWidth / 4 },
                                    animationSpec = tween(DETAIL_SLIDE_MS)
                                ) + fadeOut(animationSpec = tween(TAB_FADE_OUT_MS))
                            },
                            popEnterTransition = {
                                fadeIn(animationSpec = tween(TAB_FADE_IN_MS))
                            },
                            popExitTransition = {
                                slideOutHorizontally(
                                    targetOffsetX = { fullWidth -> fullWidth / 3 },
                                    animationSpec = tween(DETAIL_SLIDE_MS)
                                ) + fadeOut(animationSpec = tween(DETAIL_SLIDE_MS))
                            }
                        ) { backStackEntry ->
                            val contentId = backStackEntry.arguments?.getInt(AppRoute.ARG_CONTENT_ID) ?: 0
                            // Scoped to this NavBackStackEntry so it is cleared when leaving detail screen
                            val detailViewModel: CurseForgeDetailViewModel = viewModel(
                                viewModelStoreOwner = backStackEntry
                            )
                            CurseForgeDetailScreen(
                                viewModel = detailViewModel,
                                contentId = contentId,
                                onBack = { navController.popBackStack() },
                                onInstallComplete = { viewModel.refreshWorldsAndLocalPacks(forceRefresh = true) }
                            )
                        }

                        composable(AppRoute.Settings.route) {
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
}
