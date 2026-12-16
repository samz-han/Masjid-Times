package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.di.AppContainer
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FavouritesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImamDashboardScreen
import com.example.ui.screens.MapScreen
import com.example.ui.screens.MosqueDetailScreen
import com.example.ui.screens.RegisterMosqueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SuperAdminDashboardScreen
import com.example.ui.theme.MasjidTimesTheme
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.ImamDashboardViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.MosqueDetailViewModel
import com.example.ui.viewmodel.RegisterMosqueViewModel
import com.example.ui.viewmodel.SuperAdminViewModel

private data class TopLevelDestination(
    val route: String,
    val icon: ImageVector,
    val label: String,
    val testTag: String
)

@Composable
fun MasjidTimesApp(
    container: AppContainer,
    initialMosqueId: String? = null
) {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val appScope = rememberCoroutineScope()

    val mainViewModel: MainViewModel = viewModel(
        factory = simpleFactory {
            MainViewModel(
                appContext = container.appContext,
                prefsRepo = container.prefsRepository,
                authRepository = container.authRepository,
                mosqueRepository = container.mosqueRepository,
                dao = container.localDatabase.masjidDao()
            )
        }
    )

    val homeViewModel: HomeViewModel = viewModel(
        factory = simpleFactory {
            HomeViewModel(
                appContext = container.appContext,
                mosqueRepository = container.mosqueRepository,
                prefsRepo = container.prefsRepository,
                locationService = container.locationService,
                placesDataSource = container.placesDataSource
            )
        }
    )

    val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
    val session by mainViewModel.session.collectAsStateWithLifecycle()
    val isOnline by mainViewModel.isOnline.collectAsStateWithLifecycle()
    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()

    val isUrdu = preferences.language == AppLanguage.URDU
    val strings = stringsFor(preferences.language)
    val layoutDir = if (isUrdu) LayoutDirection.Rtl else LayoutDirection.Ltr

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    LaunchedEffect(Unit) {
        container.authRepository.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = appScope,
            onAuthSuccess = { mainViewModel.refreshSession() },
            onUnauthenticated = { }
        )
        mainViewModel.syncNotificationTokenRemote()
    }

    LaunchedEffect(initialMosqueId) {
        if (!initialMosqueId.isNullOrBlank()) {
            navController.navigate("detail/$initialMosqueId") {
                launchSingleTop = true
            }
        }
    }

    val topDestinations = listOf(
        TopLevelDestination("home", Icons.Filled.Home, strings.navHome, "nav_home"),
        TopLevelDestination("map", Icons.Filled.Map, strings.navMap, "nav_map"),
        TopLevelDestination("favourites", Icons.Filled.Star, strings.navFavourites, "nav_favourites"),
        TopLevelDestination("settings", Icons.Filled.Settings, strings.navSettings, "nav_settings")
    )

    val isMapRoute = currentRoute?.startsWith("map") == true
    val isTopLevelRoute = currentRoute == "home" ||
        isMapRoute ||
        currentRoute == "favourites" ||
        currentRoute == "settings"

    MasjidTimesTheme(
        themeMode = preferences.themeMode,
        isUrdu = isUrdu
    ) {
        CompositionLocalProvider(
            LocalAppStrings provides strings,
            LocalAppLanguage provides preferences.language,
            LocalLayoutDirection provides layoutDir
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        if (isTopLevelRoute && !useNavigationRail) {
                            NavigationBar {
                                topDestinations.forEach { dest ->
                                    val selected = if (dest.route == "map") {
                                        isMapRoute
                                    } else {
                                        currentRoute == dest.route
                                    }
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(dest.route) {
                                                popUpTo("home") { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = { Icon(dest.icon, contentDescription = dest.label) },
                                        label = {
                                            Text(
                                                text = dest.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    ) {
                        if (isTopLevelRoute && useNavigationRail) {
                            NavigationRail {
                                topDestinations.forEach { dest ->
                                    val selected = if (dest.route == "map") {
                                        isMapRoute
                                    } else {
                                        currentRoute == dest.route
                                    }
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(dest.route) {
                                                popUpTo("home") { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = { Icon(dest.icon, contentDescription = dest.label) },
                                        label = {
                                            Text(
                                                text = dest.label,
                                                maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = "home",
                            modifier = Modifier.weight(1f)
                        ) {
                            composable("home") {
                                HomeScreen(
                                    uiState = homeState,
                                    isOnline = isOnline,
                                    onToggleLanguage = {
                                        val next = if (preferences.language == AppLanguage.URDU) {
                                            AppLanguage.ENGLISH
                                        } else {
                                            AppLanguage.URDU
                                        }
                                        mainViewModel.setLanguage(next)
                                    },
                                    onOpenNotificationsSettings = {
                                        navController.navigate("settings") { launchSingleTop = true }
                                    },
                                    onSwitchToMapView = {
                                        navController.navigate("map") { launchSingleTop = true }
                                    },
                                    onOpenMosqueDetail = { id ->
                                        navController.navigate("detail/$id")
                                    },
                                    onOpenRegisterMosque = {
                                        navController.navigate("register")
                                    },
                                    onSearchQueryChange = homeViewModel::updateSearchQuery,
                                    onSearchSubmit = homeViewModel::executeSearch,
                                    onExpandRadius = homeViewModel::expandSearchWorldwide,
                                    onRefresh = { homeViewModel.refreshNearby(minPrecision = 5) },
                                    onToggleFavourite = homeViewModel::toggleFavourite,
                                    onSelectLocation = homeViewModel::selectManualLocation,
                                    onUseGps = homeViewModel::useCurrentGpsLocation,
                                    onPermissionResult = homeViewModel::onPermissionResult
                                )
                            }

                            composable(
                                route = "map?focusId={focusId}",
                                arguments = listOf(navArgument("focusId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                })
                            ) { backStackEntry ->
                                val focusId = backStackEntry.arguments?.getString("focusId")
                                MapScreen(
                                    uiState = homeState,
                                    focusMosqueId = focusId,
                                    onSwitchToListView = {
                                        navController.navigate("home") {
                                            popUpTo("home") { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenMosqueDetail = { id ->
                                        navController.navigate("detail/$id")
                                    },
                                    onToggleFavourite = homeViewModel::toggleFavourite,
                                    onSearchArea = { lat, lng, radiusKm, label ->
                                        homeViewModel.searchMapArea(
                                            lat = lat,
                                            lng = lng,
                                            radiusKm = radiusKm,
                                            label = label
                                        )
                                    }
                                )
                            }

                            composable("favourites") {
                                FavouritesScreen(
                                    uiState = homeState,
                                    isOnline = isOnline,
                                    onOpenMosqueDetail = { id -> navController.navigate("detail/$id") },
                                    onToggleFavourite = homeViewModel::toggleFavourite,
                                    onToggleNotifications = homeViewModel::setFavouriteNotifications
                                )
                            }

                            composable("settings") {
                                SettingsScreen(
                                    preferences = preferences,
                                    session = session,
                                    onLanguageChange = mainViewModel::setLanguage,
                                    onThemeChange = mainViewModel::setThemeMode,
                                    onNotificationToggle = mainViewModel::setNotificationToggles,
                                    onDefaultOffsetChange = mainViewModel::setDefaultReminderOffset,
                                    onPrayerOffsetChange = mainViewModel::setPrayerReminderOffset,
                                    onOpenRegisterMosque = { navController.navigate("register") },
                                    onOpenImamDashboard = {
                                        if (session == null) navController.navigate("auth")
                                        else navController.navigate("imam")
                                    },
                                    onOpenSuperAdminDashboard = { navController.navigate("admin") },
                                    onOpenAuth = { navController.navigate("auth") },
                                    onSignOut = { mainViewModel.signOut(credentialManager) }
                                )
                            }

                            composable(
                                route = "detail/{mosqueId}",
                                arguments = listOf(navArgument("mosqueId") { type = NavType.StringType })
                            ) { backStackEntry ->
                                val mosqueId = backStackEntry.arguments?.getString("mosqueId").orEmpty()
                                val detailVm: MosqueDetailViewModel = viewModel(
                                    key = "detail_$mosqueId",
                                    factory = simpleFactory {
                                        MosqueDetailViewModel(
                                            appContext = container.appContext,
                                            mosqueId = mosqueId,
                                            userLat = homeState.currentLat,
                                            userLng = homeState.currentLng,
                                            mosqueRepository = container.mosqueRepository
                                        )
                                    }
                                )
                                val detailState by detailVm.uiState.collectAsStateWithLifecycle()
                                MosqueDetailScreen(
                                    uiState = detailState,
                                    isOnline = isOnline,
                                    onBack = { navController.popBackStack() },
                                    onToggleFavourite = detailVm::toggleFavourite,
                                    onViewOnMap = { id ->
                                        navController.navigate("map?focusId=$id") { launchSingleTop = true }
                                    },
                                    onSubmitReport = detailVm::submitReport,
                                    onClearReportMessage = detailVm::clearReportMessage,
                                    onOpenRegisterMosque = {
                                        navController.navigate("register") { launchSingleTop = true }
                                    },
                                    isSignedIn = session != null,
                                    onRequireSignIn = { navController.navigate("auth") }
                                )
                            }

                            composable("auth") {
                                AuthScreen(
                                    authRepository = container.authRepository,
                                    credentialManager = credentialManager,
                                    onBack = { navController.popBackStack() },
                                    onSignedIn = {
                                        mainViewModel.refreshSession()
                                        navController.popBackStack()
                                    }
                                )
                            }

                            composable("register") {
                                val regVm: RegisterMosqueViewModel = viewModel(
                                    factory = simpleFactory {
                                        RegisterMosqueViewModel(
                                            mosqueRepository = container.mosqueRepository,
                                            imamRepository = container.imamRepository,
                                            locationService = container.locationService
                                        )
                                    }
                                )
                                val regState by regVm.uiState.collectAsStateWithLifecycle()
                                RegisterMosqueScreen(
                                    uiState = regState,
                                    session = session,
                                    initialLat = homeState.currentLat,
                                    initialLng = homeState.currentLng,
                                    onBack = { navController.popBackStack() },
                                    onRequireSignIn = { navController.navigate("auth") },
                                    onDetectGps = regVm::detectGps,
                                    onSubmitAsImam = regVm::submitAsImam,
                                    onSubmitAsVisitor = regVm::submitAsVisitorSuggestion,
                                    onResetStatus = regVm::resetStatus
                                )
                            }

                            composable("imam") {
                                val uid = session?.user?.uid ?: "guest"
                                key(uid) {
                                    val imamVm: ImamDashboardViewModel = viewModel(
                                        key = "imam_$uid",
                                        factory = simpleFactory {
                                            ImamDashboardViewModel(
                                                appContext = container.appContext,
                                                imamRepository = container.imamRepository,
                                                dao = container.localDatabase.masjidDao()
                                            )
                                        }
                                    )
                                    val imamState by imamVm.uiState.collectAsStateWithLifecycle()
                                    ImamDashboardScreen(
                                        uiState = imamState,
                                        session = session,
                                        onBack = { navController.popBackStack() },
                                        onRequireSignIn = { navController.navigate("auth") },
                                        onSignOut = {
                                            mainViewModel.signOut(credentialManager)
                                            navController.popBackStack()
                                        },
                                        onRegisterMosque = { navController.navigate("register") },
                                        onRefresh = imamVm::loadDashboard,
                                        onSelectMosque = imamVm::selectMosque,
                                        onPublishSchedule = imamVm::publishSchedule,
                                        onSyncPending = imamVm::syncPendingEdits,
                                        onUpdateMosqueInfo = imamVm::updateMosqueInfo,
                                        onResolveReport = imamVm::resolveReport,
                                        onClearMessages = imamVm::clearMessages,
                                        onLoadMoreReports = imamVm::loadMoreReports,
                                        onLoadMoreHistory = imamVm::loadMoreHistory
                                    )
                                }
                            }

                            composable("admin") {
                                val uid = session?.user?.uid ?: "guest"
                                key(uid) {
                                    val adminVm: SuperAdminViewModel = viewModel(
                                        key = "admin_$uid",
                                        factory = simpleFactory {
                                            SuperAdminViewModel(
                                                superAdminRepository = container.superAdminRepository
                                            )
                                        }
                                    )
                                    val adminState by adminVm.uiState.collectAsStateWithLifecycle()
                                    SuperAdminDashboardScreen(
                                        uiState = adminState,
                                        session = session,
                                        onBack = { navController.popBackStack() },
                                        onRefresh = adminVm::loadAll,
                                        onSearchQueryChange = adminVm::setSearchQuery,
                                        onUpdateMosqueStatus = adminVm::updateMosqueStatus,
                                        onDeleteMosque = adminVm::deleteMosque,
                                        onReviewSuggestion = adminVm::reviewSuggestion,
                                        onAssignAdmin = adminVm::assignAdmin,
                                        onRemoveAdmin = adminVm::removeAdmin,
                                        onToggleSuperAdmin = adminVm::toggleSuperAdmin,
                                        onResolveReport = adminVm::resolveReport,
                                        onClearMessages = adminVm::clearMessages,
                                        onLoadMoreMosques = adminVm::loadMoreMosques,
                                        onLoadMoreSuggestions = adminVm::loadMoreSuggestions,
                                        onLoadMoreReports = adminVm::loadMoreReports,
                                        onLoadMoreUsersAndAssignments = adminVm::loadMoreUsersAndAssignments,
                                        onLoadMoreAuditLogs = adminVm::loadMoreAuditLogs
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun <T : ViewModel> simpleFactory(creator: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
    }
