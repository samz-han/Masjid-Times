package com.example.di

import android.content.Context
import com.example.R
import com.example.data.local.MasjidDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.AuthRepository
import com.example.data.remote.GooglePlacesDiscoveryDataSource
import com.example.data.remote.ImamRepository
import com.example.data.remote.MosqueRepository
import com.example.data.remote.PlacesDiscoveryDataSource
import com.example.data.remote.SuperAdminRepository
import com.example.util.LocationService
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val databaseId: String = appContext.getString(R.string.firestore_database_id)
    val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(databaseId)
    val localDatabase: MasjidDatabase = MasjidDatabase.getInstance(appContext)
    val prefsRepository: UserPreferencesRepository = UserPreferencesRepository(appContext)
    val locationService: LocationService = LocationService(appContext)
    val placesDataSource: PlacesDiscoveryDataSource = GooglePlacesDiscoveryDataSource(appContext)

    val authRepository: AuthRepository = AuthRepository(firestore)
    val mosqueRepository: MosqueRepository = MosqueRepository(firestore, localDatabase.masjidDao())
    val imamRepository: ImamRepository = ImamRepository(firestore, localDatabase.masjidDao())
    val superAdminRepository: SuperAdminRepository = SuperAdminRepository(firestore)
}
