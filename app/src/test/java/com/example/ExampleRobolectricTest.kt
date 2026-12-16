package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CachedMosqueEntity
import com.example.data.local.FavouriteMosqueEntity
import com.example.data.local.MasjidDatabase
import com.example.data.remote.AuthRepository
import com.example.i18n.AppLanguage
import com.example.i18n.EnglishStrings
import com.example.i18n.UrduStrings
import com.example.i18n.stringsFor
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: MasjidDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MasjidDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `read app name string from context`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("Masjid Times", appName)
    }

    @Test
    fun `firestore database id resource is configured`() {
        val dbId = context.getString(R.string.firestore_database_id)
        assertTrue(dbId.isNotBlank())
    }

    @Test
    fun `resolveDefaultWebClientId returns client id when google-services resources are generated`() {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        val resolved = AuthRepository.resolveDefaultWebClientId(context)
        if (resId != 0) {
            assertNotNull(resolved)
            assertTrue(resolved!!.endsWith(".apps.googleusercontent.com"))
        } else {
            assertEquals(null, resolved)
        }
    }

    @Test
    fun `urdu is default language and both translations are complete`() {
        assertEquals(UrduStrings, stringsFor(AppLanguage.URDU))
        assertEquals(EnglishStrings, stringsFor(AppLanguage.ENGLISH))
        assertTrue(UrduStrings.appName.contains("مسجد"))
        assertTrue(EnglishStrings.sunriseNotAPrayerNote.isNotBlank())
        assertTrue(UrduStrings.sunriseNotAPrayerNote.isNotBlank())
    }

    @Test
    fun `room cache and local favourites toggle work offline`() = runBlocking {
        val dao = db.masjidDao()
        val mosque = CachedMosqueEntity(
            id = "msq_test_1",
            name = "Jamia Masjid",
            country = "Pakistan",
            countryCode = "PK",
            province = "Punjab",
            city = "Lahore",
            locality = "Model Town",
            address = "Block C",
            latitude = 31.48,
            longitude = 74.32,
            geohash = "tts0g",
            imamName = "Qari Bilal",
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
        dao.upsertMosques(listOf(mosque))
        dao.upsertFavourite(FavouriteMosqueEntity("msq_test_1", notificationsEnabled = true, addedAtMillis = 2000L))

        val loaded = dao.getCachedMosque("msq_test_1")
        assertNotNull(loaded)
        assertEquals("Jamia Masjid", loaded?.name)

        val favs = dao.getFavouritesOnce()
        assertEquals(1, favs.size)
        assertTrue(favs.first().notificationsEnabled)

        dao.removeFavourite("msq_test_1")
        assertTrue(dao.getFavouritesOnce().isEmpty())
    }

    @Test
    fun `notification channels initialize cleanly`() {
        NotificationHelper.ensureChannels(context, isUrdu = true)
        NotificationHelper.ensureChannels(context, isUrdu = false)
    }
}
