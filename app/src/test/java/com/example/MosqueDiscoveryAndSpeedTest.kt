package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CachedMosqueEntity
import com.example.data.local.MasjidDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.MosqueRepository
import com.example.data.remote.PlacesDiscoveryDataSource
import com.example.data.remote.PlacesSearchResult
import com.example.domain.model.Mosque
import com.example.domain.model.MosqueBadgeType
import com.example.domain.model.MosqueWithSchedule
import com.example.domain.model.VerificationStatus
import com.example.i18n.AppLanguage
import com.example.i18n.EnglishStrings
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.ui.components.MosqueCard
import com.example.ui.screens.MosqueDetailScreen
import com.example.ui.theme.MasjidTimesTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.MosqueDetailUiState
import com.example.util.LocationService
import com.example.util.MosqueMerger
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class MosqueDiscoveryAndSpeedTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MasjidDatabase
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setProjectId("test-project")
                    .setApplicationId("1:123:android:abc")
                    .setApiKey("test-api-key")
                    .build()
            )
        }
        db = Room.inMemoryDatabaseBuilder(context, MasjidDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `merger deduplicates by googlePlaceId and coordinate proximity while preserving firebase priority`() {
        val verifiedFb = Mosque(
            id = "fb_1",
            name = "Jamia Masjid Al-Noor",
            latitude = 31.5204,
            longitude = 74.3587,
            verificationStatus = VerificationStatus.VERIFIED.name,
            googlePlaceId = "place_123"
        )
        val pendingFb = Mosque(
            id = "fb_2",
            name = "Masjid Umar",
            latitude = 31.5250,
            longitude = 74.3610,
            verificationStatus = VerificationStatus.PENDING.name
        )

        val places = listOf(
            // Duplicate by exact googlePlaceId
            Mosque(
                id = "gplace_place_123",
                name = "Al Noor Mosque",
                latitude = 31.5209,
                longitude = 74.3590,
                googlePlaceId = "place_123",
                isGooglePlaceResult = true
            ),
            // Duplicate by close coordinates (< 90m) + name similarity
            Mosque(
                id = "gplace_place_456",
                name = "Masjid Umar Farooq",
                latitude = 31.5253,
                longitude = 74.3612,
                googlePlaceId = "place_456",
                isGooglePlaceResult = true
            ),
            // Distinct discovered mosque
            Mosque(
                id = "gplace_place_789",
                name = "Masjid Bilal",
                latitude = 31.5220,
                longitude = 74.3595,
                googlePlaceId = "place_789",
                isGooglePlaceResult = true
            )
        )

        val merged = MosqueMerger.mergeAndDeduplicate(
            firebaseMosques = listOf(verifiedFb, pendingFb),
            googlePlaces = places,
            centerLat = 31.5204,
            centerLng = 74.3587
        )

        assertEquals(3, merged.size)
        assertEquals(MosqueBadgeType.APP_VERIFIED, merged.first { it.id == "fb_1" }.badgeType)
        assertEquals(MosqueBadgeType.PENDING_VERIFICATION, merged.first { it.id == "fb_2" }.badgeType)
        val placeItem = merged.first { it.id == "gplace_place_789" }
        assertEquals(MosqueBadgeType.FOUND_ON_GOOGLE_MAPS, placeItem.badgeType)
        assertTrue(placeItem.isGooglePlaceResult)
    }

    @Test
    fun `room cache renders immediately at startup without waiting for places or network`() = runTest(testDispatcher) {
        val dao = db.masjidDao()
        dao.upsertMosques(
            listOf(
                CachedMosqueEntity(
                    id = "fb_cached_1",
                    name = "Cached Jamia Masjid",
                    country = "Pakistan",
                    countryCode = "PK",
                    province = "Punjab",
                    city = "Lahore",
                    locality = "Gulberg",
                    address = "Main Blvd",
                    latitude = 31.5204,
                    longitude = 74.3587,
                    geohash = "tts0g",
                    imamName = "Qari Sahib",
                    publicContactNumber = null,
                    imageUrl = null,
                    additionalInfo = null,
                    verificationStatus = "VERIFIED",
                    ownerUid = "imam_1",
                    adminUidsJson = "[]",
                    timezone = "Asia/Karachi",
                    createdAtMillis = 1000L,
                    updatedAtMillis = 1000L,
                    lastScheduleUpdatedAtMillis = 1000L,
                    cachedAtMillis = 1000L
                )
            )
        )

        val slowFailingPlaces = object : PlacesDiscoveryDataSource {
            var textSearchCalls = 0
            override fun isConfigured(): Boolean = true
            override suspend fun searchNearbyMosques(
                latitude: Double,
                longitude: Double,
                radiusMeters: Double,
                maxResults: Int
            ): Result<PlacesSearchResult> {
                delay(2000L)
                return Result.failure(IllegalStateException("Places offline"))
            }

            override suspend fun searchMosquesByText(
                query: String,
                latitude: Double,
                longitude: Double,
                radiusMeters: Double,
                maxResults: Int
            ): Result<PlacesSearchResult> {
                textSearchCalls++
                return Result.success(PlacesSearchResult(emptyList()))
            }
        }

        val repo = MosqueRepository(FirebaseFirestore.getInstance(), dao)
        val vm = HomeViewModel(
            appContext = context,
            mosqueRepository = repo,
            prefsRepo = UserPreferencesRepository(context),
            locationService = LocationService(context),
            placesDataSource = slowFailingPlaces,
            autoInitialize = false
        )

        vm.initializeStartup()
        // Wait for real IO (DataStore + Room) without advancing virtual time past slow Places delay (2000ms)
        for (i in 0 until 100) {
            testDispatcher.scheduler.runCurrent()
            if (vm.uiState.value.items.isNotEmpty()) break
            Thread.sleep(15)
        }

        val immediate = vm.uiState.value
        assertFalse(immediate.isLoading)
        assertEquals(1, immediate.items.size)
        assertEquals("Cached Jamia Masjid", immediate.items.first().mosque.name)

        // Rapid search typing should debounce and cancel intermediate queries
        vm.updateSearchQuery("Ca")
        advanceTimeBy(100L)
        vm.updateSearchQuery("Cac")
        advanceTimeBy(100L)
        vm.updateSearchQuery("Cached")
        // Instant local filter already matches without waiting for network debounce
        assertEquals(1, vm.uiState.value.items.size)
        assertEquals(0, slowFailingPlaces.textSearchCalls)

        advanceUntilIdle()
        // Only the final debounced query executes once
        assertEquals(1, slowFailingPlaces.textSearchCalls)
        // Google Places failure does not wipe cached Firebase mosques and does not persist to Room
        assertTrue(dao.getAllCachedMosquesOnce().none { it.id.startsWith("gplace_") })
    }

    @Test
    fun `google places mosque with unavailable schedule renders cleanly on card and detail screen`() {
        val gPlaceMosque = Mosque(
            id = "gplace_abc",
            name = "Masjid Al-Madinah",
            address = "123 Crescent Road, Lahore",
            latitude = 31.5204,
            longitude = 74.3587,
            googlePlaceId = "abc",
            isGooglePlaceResult = true
        )
        val item = MosqueWithSchedule(
            mosque = gPlaceMosque,
            resolvedSchedule = null,
            nextPrayer = null,
            distanceKm = 0.8,
            isFavourite = false,
            notificationsEnabled = false,
            isFromCache = false
        )

        composeRule.setContent {
            MasjidTimesTheme(themeMode = ThemeMode.LIGHT, isUrdu = false) {
                CompositionLocalProvider(
                    LocalAppStrings provides EnglishStrings,
                    LocalAppLanguage provides AppLanguage.ENGLISH,
                    LocalLayoutDirection provides LayoutDirection.Ltr
                ) {
                    Box(modifier = Modifier.size(390.dp, 800.dp).testTag("root")) {
                        MosqueCard(item = item, onClick = {}, onToggleFavourite = {})
                    }
                }
            }
        }

        composeRule.onNodeWithTag("verification_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(EnglishStrings.googleMapsBadge, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("mosque_schedule_unavailable_gplace_abc", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("directions_button_gplace_abc", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `detail screen displays unavailable schedule card and google maps banner cleanly`() {
        val gPlaceMosque = Mosque(
            id = "gplace_xyz",
            name = "Masjid Ayesha",
            address = "45 Park Lane, London",
            latitude = 51.5072,
            longitude = -0.1276,
            googlePlaceId = "xyz",
            isGooglePlaceResult = true
        )
        val detailState = MosqueDetailUiState(
            isLoading = false,
            isRefreshing = false,
            mosque = gPlaceMosque,
            resolvedSchedule = null,
            nextPrayer = null,
            distanceKm = 1.1
        )

        composeRule.setContent {
            val urdu = stringsFor(AppLanguage.URDU)
            MasjidTimesTheme(themeMode = ThemeMode.LIGHT, isUrdu = true) {
                CompositionLocalProvider(
                    LocalAppStrings provides urdu,
                    LocalAppLanguage provides AppLanguage.URDU,
                    LocalLayoutDirection provides LayoutDirection.Rtl
                ) {
                    Box(modifier = Modifier.size(360.dp, 760.dp)) {
                        MosqueDetailScreen(
                            uiState = detailState,
                            isOnline = true,
                            onBack = {},
                            onToggleFavourite = {},
                            onViewOnMap = {},
                            onSubmitReport = { _, _ -> },
                            onClearReportMessage = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("google_maps_place_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("schedule_unavailable_card").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_directions_button").assertIsDisplayed()
    }
}
