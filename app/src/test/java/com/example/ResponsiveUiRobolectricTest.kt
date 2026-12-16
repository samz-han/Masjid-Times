package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.PendingScheduleSyncEntity
import com.example.data.local.UserPreferences
import com.example.data.remote.AdminDashboardData
import com.example.domain.model.AdminAuditLog
import com.example.domain.model.EidSession
import com.example.domain.model.JummahSession
import com.example.domain.model.Mosque
import com.example.domain.model.MosqueAdminAssignment
import com.example.domain.model.MosqueReport
import com.example.domain.model.MosqueSuggestion
import com.example.domain.model.MosqueWithSchedule
import com.example.domain.model.NextPrayerInfo
import com.example.domain.model.PrayerName
import com.example.domain.model.PrayerSchedule
import com.example.domain.model.PrayerTimePair
import com.example.domain.model.ResolvedDailySchedule
import com.example.domain.model.ScheduleType
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.domain.model.VerificationStatus
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.ui.components.MosqueCard
import com.example.ui.screens.FavouritesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImamDashboardScreen
import com.example.ui.screens.MapScreen
import com.example.ui.screens.MosqueDetailScreen
import com.example.ui.screens.RegisterMosqueScreen
import com.example.ui.screens.ScheduleEditorSection
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SuperAdminDashboardScreen
import com.example.ui.theme.MasjidTimesTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.HomeUiState
import com.example.ui.viewmodel.ImamDashboardUiState
import com.example.ui.viewmodel.MosqueDetailUiState
import com.example.ui.viewmodel.RegisterMosqueUiState
import com.example.ui.viewmodel.SuperAdminUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h960dp-xxhdpi")
class ResponsiveUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private data class ViewportSpec(
        val widthDp: Dp,
        val heightDp: Dp = 720.dp,
        val language: AppLanguage = AppLanguage.URDU,
        val fontScale: Float = 1.0f
    )

    private fun sampleMosque(
        id: String = "msq_1",
        status: VerificationStatus = VerificationStatus.VERIFIED,
        name: String = "جامع مسجد مدینہ المنورہ مرکزی لاہور پاکستان"
    ) = Mosque(
        id = id,
        name = name,
        country = "Pakistan",
        countryCode = "PK",
        province = "Punjab",
        city = "Lahore",
        locality = "Model Town",
        address = "Block C Main Boulevard Near Central Park",
        latitude = 31.4804,
        longitude = 74.3239,
        geohash = "tts0g",
        imamName = "مولانا قاری عبدالرحمٰن",
        publicContactNumber = "+923001234567",
        verificationStatus = status.name,
        ownerUid = "imam_1",
        timezone = "Asia/Karachi"
    )

    private fun sampleResolvedSchedule() = ResolvedDailySchedule(
        scheduleId = "sch_1",
        scheduleType = ScheduleType.DAILY,
        label = "Regular Daily",
        effectiveStartDate = "2026-01-01",
        effectiveEndDate = "",
        timezone = "Asia/Karachi",
        fajr = PrayerTimePair("05:00", "05:30"),
        dhuhr = PrayerTimePair("12:30", "13:30"),
        asr = PrayerTimePair("16:15", "16:45"),
        maghrib = PrayerTimePair("18:10", "18:15"),
        isha = PrayerTimePair("19:45", "20:15"),
        sunriseTime = "06:20",
        jummahSessions = listOf(
            JummahSession("Jummah 1", "12:45", "13:15", "13:45", "Urdu Bayan")
        ),
        eidSessions = listOf(
            EidSession("Eid ul-Fitr", "2026-03-31", "07:30", "Main Lawn")
        ),
        updatedAtMillis = 1_700_000_000_000L
    )

    private fun sampleItem(id: String = "msq_1") = MosqueWithSchedule(
        mosque = sampleMosque(id = id),
        resolvedSchedule = sampleResolvedSchedule(),
        nextPrayer = NextPrayerInfo(PrayerName.ASR, "16:45", 42, isTomorrow = false),
        distanceKm = 1.4,
        isFavourite = true,
        notificationsEnabled = true,
        isFromCache = false
    )

    @Composable
    private fun ResponsiveHost(spec: ViewportSpec, content: @Composable () -> Unit) {
        val strings = stringsFor(spec.language)
        val isUrdu = spec.language == AppLanguage.URDU
        val layoutDirection = if (isUrdu) LayoutDirection.Rtl else LayoutDirection.Ltr
        val baseDensity = LocalDensity.current.density
        MasjidTimesTheme(themeMode = ThemeMode.LIGHT, isUrdu = isUrdu) {
            CompositionLocalProvider(
                LocalAppStrings provides strings,
                LocalAppLanguage provides spec.language,
                LocalLayoutDirection provides layoutDirection,
                LocalDensity provides Density(density = baseDensity, fontScale = spec.fontScale)
            ) {
                Box(
                    modifier = Modifier
                        .size(spec.widthDp, spec.heightDp)
                        .testTag("viewport_root")
                ) {
                    content()
                }
            }
        }
    }

    private fun ComposeContentTestRule.assertInsideHorizontalBounds(
        tag: String,
        scrollToFirst: Boolean = false
    ) {
        val node = onNodeWithTag(tag, useUnmergedTree = true)
        if (scrollToFirst) {
            node.performScrollTo()
            waitForIdle()
        }
        node.assertIsDisplayed()
        val rootBounds = onNodeWithTag("viewport_root").fetchSemanticsNode().boundsInRoot
        val bounds = node.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected $tag left (${bounds.left}) >= root left (${rootBounds.left})",
            bounds.left >= rootBounds.left - 2f
        )
        assertTrue(
            "Expected $tag right (${bounds.right}) <= root right (${rootBounds.right})",
            bounds.right <= rootBounds.right + 2f
        )
        assertTrue(
            "Expected $tag width > 0 but was ${bounds.width}",
            bounds.width > 0f
        )
    }

    @Test
    fun mosqueCard_wrapsTo3Plus2GridOn320dpAndLargeFont360dp_andSingleRowOn393dp() {
        val item = sampleItem()
        var spec by mutableStateOf(ViewportSpec(320.dp, 640.dp, AppLanguage.URDU, 1.0f))

        composeRule.setContent {
            ResponsiveHost(spec) {
                MosqueCard(item = item, onClick = {}, onToggleFavourite = {})
            }
        }

        composeRule.assertInsideHorizontalBounds("prayer_strip_grid")
        composeRule.assertInsideHorizontalBounds("mosque_card_msq_1")

        spec = ViewportSpec(360.dp, 640.dp, AppLanguage.ENGLISH, 1.5f)
        composeRule.waitForIdle()
        composeRule.assertInsideHorizontalBounds("prayer_strip_grid")

        spec = ViewportSpec(393.dp, 640.dp, AppLanguage.ENGLISH, 1.0f)
        composeRule.waitForIdle()
        composeRule.assertInsideHorizontalBounds("prayer_strip_row")
    }

    @Test
    fun homeScreen_headerControlsAndFabFitWithoutOverflowAcrossWidthsAndRtlLtr() {
        val configs = listOf(
            ViewportSpec(320.dp, 640.dp, AppLanguage.URDU),
            ViewportSpec(360.dp, 640.dp, AppLanguage.ENGLISH),
            ViewportSpec(430.dp, 800.dp, AppLanguage.URDU),
            ViewportSpec(720.dp, 360.dp, AppLanguage.ENGLISH)
        )
        val state = HomeUiState(
            isLoading = false,
            items = listOf(sampleItem("msq_1")),
            favouritesOnly = listOf(sampleItem("msq_1")),
            locationLabel = "Model Town, Lahore Pakistan"
        )
        var spec by mutableStateOf(configs.first())
        var langClicks = 0
        var mapClicks = 0
        var fabClicks = 0

        composeRule.setContent {
            ResponsiveHost(spec) {
                HomeScreen(
                    uiState = state,
                    isOnline = true,
                    onToggleLanguage = { langClicks++ },
                    onOpenNotificationsSettings = {},
                    onSwitchToMapView = { mapClicks++ },
                    onOpenMosqueDetail = {},
                    onOpenRegisterMosque = { fabClicks++ },
                    onSearchQueryChange = {},
                    onSearchSubmit = {},
                    onExpandRadius = {},
                    onRefresh = {},
                    onToggleFavourite = {},
                    onSelectLocation = { _, _, _ -> },
                    onUseGps = {},
                    onPermissionResult = {}
                )
            }
        }

        configs.forEachIndexed { idx, nextSpec ->
            spec = nextSpec
            composeRule.waitForIdle()
            composeRule.assertInsideHorizontalBounds("location_selector_button")
            composeRule.assertInsideHorizontalBounds("home_language_toggle")
            composeRule.assertInsideHorizontalBounds("home_search_button")
            composeRule.assertInsideHorizontalBounds("home_notifications_button")
            composeRule.assertInsideHorizontalBounds("switch_to_map_chip")
            composeRule.assertInsideHorizontalBounds("fab_register_mosque")

            composeRule.onNodeWithTag("home_language_toggle").performClick()
            composeRule.onNodeWithTag("switch_to_map_chip").performClick()
            composeRule.onNodeWithTag("fab_register_mosque").performClick()
            assertTrue(langClicks == idx + 1 && mapClicks == idx + 1 && fabClicks == idx + 1)
        }
    }

    @Test
    fun mosqueDetailScreen_urduRtlNarrowAndLandscapeFitCleanly() {
        val state = MosqueDetailUiState(
            isLoading = false,
            mosque = sampleMosque(),
            resolvedSchedule = sampleResolvedSchedule(),
            nextPrayer = NextPrayerInfo(PrayerName.ASR, "16:45", 42, isTomorrow = false),
            distanceKm = 1.2,
            isFavourite = false
        )
        val configs = listOf(
            ViewportSpec(320.dp, 680.dp, AppLanguage.URDU),
            ViewportSpec(360.dp, 680.dp, AppLanguage.ENGLISH),
            ViewportSpec(720.dp, 360.dp, AppLanguage.URDU)
        )
        var spec by mutableStateOf(configs.first())

        composeRule.setContent {
            ResponsiveHost(spec) {
                MosqueDetailScreen(
                    uiState = state,
                    isOnline = true,
                    onBack = {},
                    onToggleFavourite = {},
                    onViewOnMap = {},
                    onSubmitReport = { _, _ -> },
                    onClearReportMessage = {}
                )
            }
        }

        configs.forEach { nextSpec ->
            spec = nextSpec
            composeRule.waitForIdle()
            composeRule.assertInsideHorizontalBounds("detail_back_button")
            composeRule.assertInsideHorizontalBounds("detail_fav_button")
        }
    }

    @Test
    fun favouritesScreen_fits320dpUrduRtlAndLandscape() {
        val state = HomeUiState(
            isLoading = false,
            items = listOf(sampleItem("msq_1")),
            favouritesOnly = listOf(sampleItem("msq_1"))
        )
        var spec by mutableStateOf(ViewportSpec(320.dp, 640.dp, AppLanguage.URDU))

        composeRule.setContent {
            ResponsiveHost(spec) {
                FavouritesScreen(
                    uiState = state,
                    isOnline = false,
                    onOpenMosqueDetail = {},
                    onToggleFavourite = {},
                    onToggleNotifications = { _, _ -> }
                )
            }
        }
        composeRule.assertInsideHorizontalBounds("fav_notif_switch_msq_1")

        spec = ViewportSpec(720.dp, 360.dp, AppLanguage.ENGLISH)
        composeRule.waitForIdle()
        composeRule.assertInsideHorizontalBounds("fav_notif_switch_msq_1")
    }

    @Test
    fun mapScreenFallback_fits320dpUrduRtl() {
        val hasRealKey = BuildConfig.MAPS_API_KEY.isNotBlank() &&
            BuildConfig.MAPS_API_KEY != "YOUR_GOOGLE_MAPS_API_KEY"
        if (hasRealKey) return

        val state = HomeUiState(
            isLoading = false,
            items = listOf(sampleItem("msq_1")),
            favouritesOnly = listOf(sampleItem("msq_1"))
        )
        composeRule.setContent {
            ResponsiveHost(ViewportSpec(320.dp, 640.dp, AppLanguage.URDU)) {
                MapScreen(
                    uiState = state,
                    focusMosqueId = null,
                    onSwitchToListView = {},
                    onOpenMosqueDetail = {},
                    onToggleFavourite = {},
                    onSearchArea = { _, _, _, _ -> }
                )
            }
        }
        composeRule.assertInsideHorizontalBounds("map_to_list_button")
    }

    @Test
    fun registerMosqueScreen_fits320dpUrduRtl() {
        composeRule.setContent {
            ResponsiveHost(ViewportSpec(320.dp, 640.dp, AppLanguage.URDU)) {
                RegisterMosqueScreen(
                    uiState = RegisterMosqueUiState(),
                    session = null,
                    initialLat = 31.52,
                    initialLng = 74.35,
                    onBack = {},
                    onRequireSignIn = {},
                    onDetectGps = {},
                    onSubmitAsImam = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onSubmitAsVisitor = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onResetStatus = {}
                )
            }
        }
        composeRule.assertInsideHorizontalBounds("detect_gps_button", scrollToFirst = true)
        composeRule.assertInsideHorizontalBounds("submit_mosque_button", scrollToFirst = true)
    }

    @Test
    fun settingsScreen_fitsLargeFont360dpAndSwitchesLanguage() {
        var languageSelected: AppLanguage? = null
        composeRule.setContent {
            ResponsiveHost(ViewportSpec(360.dp, 640.dp, AppLanguage.URDU, 1.5f)) {
                SettingsScreen(
                    preferences = UserPreferences(),
                    session = null,
                    onLanguageChange = { languageSelected = it },
                    onThemeChange = {},
                    onNotificationToggle = { _, _, _, _ -> },
                    onDefaultOffsetChange = {},
                    onPrayerOffsetChange = { _, _ -> },
                    onOpenRegisterMosque = {},
                    onOpenImamDashboard = {},
                    onOpenSuperAdminDashboard = {},
                    onOpenAuth = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.assertInsideHorizontalBounds("lang_urdu_chip")
        composeRule.assertInsideHorizontalBounds("lang_english_chip")
        composeRule.onNodeWithTag("lang_english_chip").performClick()
        assertTrue(languageSelected == AppLanguage.ENGLISH)
        composeRule.assertInsideHorizontalBounds("settings_imam_portal_button", scrollToFirst = true)
    }

    @Test
    fun scheduleEditorSection_fits320dpPhone() {
        composeRule.setContent {
            ResponsiveHost(ViewportSpec(320.dp, 700.dp, AppLanguage.ENGLISH)) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    ScheduleEditorSection(
                        mosque = sampleMosque(),
                        existingSchedules = listOf(
                            PrayerSchedule(
                                id = "sch_1",
                                mosqueId = "msq_1",
                                scheduleType = ScheduleType.DAILY.name,
                                effectiveStartDate = "2026-01-01",
                                sunriseTime = "06:20"
                            )
                        ),
                        isSaving = false,
                        onPublish = { _, _, _, _, _, _, _, _, _, _, _, _ -> }
                    )
                }
            }
        }
        composeRule.assertInsideHorizontalBounds("publish_schedule_button", scrollToFirst = true)
        composeRule.assertInsideHorizontalBounds("preview_schedule_button", scrollToFirst = true)
    }

    @Test
    fun imamDashboardScreen_rendersCleanlyAt320dpUrduRtl() {
        val imamState = ImamDashboardUiState(
            isLoading = false,
            myMosques = listOf(sampleMosque()),
            selectedMosque = sampleMosque(),
            pendingSyncs = listOf(
                PendingScheduleSyncEntity("p1", "msq_1", "{}", 1L, "PENDING_SYNC", 1000L)
            )
        )
        composeRule.setContent {
            ResponsiveHost(ViewportSpec(320.dp, 640.dp, AppLanguage.URDU)) {
                ImamDashboardScreen(
                    uiState = imamState,
                    session = null,
                    onBack = {},
                    onRequireSignIn = {},
                    onSignOut = {},
                    onRegisterMosque = {},
                    onRefresh = {},
                    onSelectMosque = {},
                    onPublishSchedule = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onSyncPending = {},
                    onUpdateMosqueInfo = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onResolveReport = { _, _ -> },
                    onClearMessages = {},
                    isAuthenticated = true
                )
            }
        }
        composeRule.assertInsideHorizontalBounds("sync_pending_button")
        composeRule.assertInsideHorizontalBounds("imam_register_mosque_button")
    }

    @Test
    fun superAdminDashboardScreen_rendersCleanlyAcross320dpUrduAnd720dpLandscape() {
        val adminState = SuperAdminUiState(
            isLoading = false,
            data = AdminDashboardData(
                mosques = listOf(sampleMosque(status = VerificationStatus.PENDING)),
                suggestions = listOf(
                    MosqueSuggestion("sg1", "Masjid Quba", "Pakistan", "PK", "Punjab", "Lahore", "Johar Town", "Block D")
                ),
                reports = listOf(
                    MosqueReport("rp1", "msq_1", "Jamia Masjid", "imam_1", "INCORRECT_TIME", "Asr is 16:45")
                ),
                users = listOf(
                    UserProfile("u1", "u1", "Qari Bilal", "bilal@example.com", null, UserRole.IMAM.name)
                ),
                adminAssignments = listOf(
                    MosqueAdminAssignment("asg1", "msq_1", "Jamia Masjid", "imam_1", "u1", "Qari Bilal")
                ),
                auditLogs = listOf(
                    AdminAuditLog("lg1", "APPROVE", "MOSQUE", "msq_1", "sa1", "admin@example.com", "Approved")
                )
            )
        )
        val configs = listOf(
            ViewportSpec(320.dp, 680.dp, AppLanguage.URDU),
            ViewportSpec(720.dp, 360.dp, AppLanguage.ENGLISH)
        )
        var spec by mutableStateOf(configs.first())

        composeRule.setContent {
            ResponsiveHost(spec) {
                SuperAdminDashboardScreen(
                    uiState = adminState,
                    session = null,
                    onBack = {},
                    onRefresh = {},
                    onSearchQueryChange = {},
                    onUpdateMosqueStatus = { _, _, _ -> },
                    onDeleteMosque = {},
                    onReviewSuggestion = { _, _, _ -> },
                    onAssignAdmin = { _, _ -> },
                    onRemoveAdmin = {},
                    onToggleSuperAdmin = { _, _ -> },
                    onResolveReport = { _, _, _ -> },
                    onClearMessages = {},
                    hasSuperAdminAccess = true
                )
            }
        }

        configs.forEach { nextSpec ->
            spec = nextSpec
            composeRule.waitForIdle()
            composeRule.assertInsideHorizontalBounds("admin_search_input")
            composeRule.assertInsideHorizontalBounds("admin_refresh_button")
        }
    }
}
