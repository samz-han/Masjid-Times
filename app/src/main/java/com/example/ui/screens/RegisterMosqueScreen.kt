package com.example.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.data.remote.AuthenticatedSession
import com.example.i18n.LocalAppStrings
import com.example.ui.components.MasjidPrimaryButton
import com.example.ui.components.MasjidSecondaryButton
import com.example.ui.components.ResponsivePairLayout
import com.example.ui.components.SegmentedViewToggle
import com.example.ui.components.rememberIsTightLayout
import com.example.ui.viewmodel.RegisterMosqueUiState
import com.example.util.WorldCityPresets
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RegisterMosqueScreen(
    uiState: RegisterMosqueUiState,
    session: AuthenticatedSession?,
    initialLat: Double,
    initialLng: Double,
    onBack: () -> Unit,
    onRequireSignIn: () -> Unit,
    onDetectGps: () -> Unit,
    onSubmitAsImam: (
        name: String,
        country: String,
        countryCode: String,
        province: String,
        city: String,
        locality: String,
        address: String,
        latitude: Double,
        longitude: Double,
        imamName: String,
        publicContactNumber: String?,
        additionalInfo: String?,
        timezone: String
    ) -> Unit,
    onSubmitAsVisitor: (
        name: String,
        country: String,
        countryCode: String,
        province: String,
        city: String,
        locality: String,
        address: String,
        latitude: Double,
        longitude: Double,
        imamName: String?,
        publicContactNumber: String?,
        additionalInfo: String?,
        timezone: String
    ) -> Unit,
    onResetStatus: () -> Unit
) {
    BackHandler { onBack() }
    val strings = LocalAppStrings.current
    var isImamMode by remember { mutableStateOf(session != null) }

    var name by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var countryCode by remember { mutableStateOf("") }
    var province by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var locality by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var imamName by remember { mutableStateOf(session?.profile?.displayName ?: "") }
    var contact by remember { mutableStateOf("") }
    var additionalInfo by remember { mutableStateOf("") }
    var timezone by remember { mutableStateOf(uiState.detectedTimezone.ifBlank { TimeZone.getDefault().id }) }
    var latText by remember { mutableStateOf(String.format(Locale.US, "%.5f", initialLat)) }
    var lngText by remember { mutableStateOf(String.format(Locale.US, "%.5f", initialLng)) }
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        selectedPhotoUri = uri
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            onDetectGps()
        }
    }

    LaunchedEffect(uiState.detectedLat, uiState.detectedLng) {
        if (uiState.detectedLat != null && uiState.detectedLng != null) {
            latText = String.format(Locale.US, "%.5f", uiState.detectedLat)
            lngText = String.format(Locale.US, "%.5f", uiState.detectedLng)
        }
    }

    val hasMapsKey = BuildConfig.MAPS_API_KEY.isNotBlank() &&
        BuildConfig.MAPS_API_KEY != "YOUR_GOOGLE_MAPS_API_KEY"

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isImamMode) strings.registerMosqueTitle else strings.suggestMosqueTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            onResetStatus()
                            onBack()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("register_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close)
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            if (uiState.submittedId != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 580.dp)
                        .align(Alignment.Center)
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = strings.submissionSuccessTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = strings.submissionSuccessBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))
                    MasjidPrimaryButton(
                        text = strings.close,
                        onClick = {
                            onResetStatus()
                            onBack()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("submission_done_button")
                    )
                }
                return@Box
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 820.dp)
                    .align(Alignment.TopCenter)
            ) {
                val isTight = rememberIsTightLayout(maxWidth)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isTight) {
                        ResponsivePairLayout(
                            first = { m ->
                                if (isImamMode) {
                                    MasjidPrimaryButton(
                                        text = strings.imamRegistrationTab,
                                        icon = Icons.Filled.Mosque,
                                        onClick = { isImamMode = true },
                                        modifier = m.testTag("mode_imam_chip")
                                    )
                                } else {
                                    MasjidSecondaryButton(
                                        text = strings.imamRegistrationTab,
                                        icon = Icons.Filled.Mosque,
                                        onClick = { isImamMode = true },
                                        modifier = m.testTag("mode_imam_chip")
                                    )
                                }
                            },
                            second = { m ->
                                if (!isImamMode) {
                                    MasjidPrimaryButton(
                                        text = strings.visitorSuggestionTab,
                                        icon = Icons.Filled.PersonAdd,
                                        onClick = { isImamMode = false },
                                        modifier = m.testTag("mode_visitor_chip")
                                    )
                                } else {
                                    MasjidSecondaryButton(
                                        text = strings.visitorSuggestionTab,
                                        icon = Icons.Filled.PersonAdd,
                                        onClick = { isImamMode = false },
                                        modifier = m.testTag("mode_visitor_chip")
                                    )
                                }
                            }
                        )
                    } else {
                        SegmentedViewToggle(
                            leftLabel = strings.imamRegistrationTab,
                            leftIcon = Icons.Filled.Mosque,
                            leftSelected = isImamMode,
                            onLeftClick = { isImamMode = true },
                            leftModifier = Modifier.testTag("mode_imam_chip"),
                            rightLabel = strings.visitorSuggestionTab,
                            rightIcon = Icons.Filled.PersonAdd,
                            rightSelected = !isImamMode,
                            onRightClick = { isImamMode = false },
                            rightModifier = Modifier.testTag("mode_visitor_chip"),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (session == null) strings.authRequiredError
                                else if (isImamMode) strings.imamSignInRequiredHint
                                else strings.visitorNoAccountHint,
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (session == null) {
                                MasjidPrimaryButton(
                                    text = strings.signInWithGoogle,
                                    icon = Icons.AutoMirrored.Filled.Login,
                                    onClick = onRequireSignIn,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("register_sign_in_cta")
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WorldCityPresets.all.take(8).forEach { preset ->
                            AssistChip(
                                onClick = {
                                    country = preset.country
                                    countryCode = preset.countryCode
                                    city = preset.city
                                    timezone = preset.timezone
                                    latText = String.format(Locale.US, "%.5f", preset.latitude)
                                    lngText = String.format(Locale.US, "%.5f", preset.longitude)
                                },
                                label = { Text(preset.city) },
                                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; validationError = null },
                        label = { Text("${strings.mosqueNameLabel} *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mosque_name_input")
                    )

                    ResponsivePairLayout(
                        first = { m ->
                            OutlinedTextField(
                                value = country,
                                onValueChange = { country = it; validationError = null },
                                label = { Text("${strings.countryLabel} *") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                modifier = m.testTag("mosque_country_input")
                            )
                        },
                        second = { m ->
                            OutlinedTextField(
                                value = province,
                                onValueChange = { province = it },
                                label = { Text(strings.provinceStateLabel) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                modifier = m
                            )
                        }
                    )

                    ResponsivePairLayout(
                        first = { m ->
                            OutlinedTextField(
                                value = city,
                                onValueChange = { city = it; validationError = null },
                                label = { Text("${strings.cityLabel} *") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                modifier = m.testTag("mosque_city_input")
                            )
                        },
                        second = { m ->
                            OutlinedTextField(
                                value = locality,
                                onValueChange = { locality = it },
                                label = { Text(strings.townVillageLabel) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                modifier = m
                            )
                        }
                    )

                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it; validationError = null },
                        label = { Text("${strings.completeAddressLabel} *") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mosque_address_input")
                    )

                    OutlinedTextField(
                        value = imamName,
                        onValueChange = { imamName = it; validationError = null },
                        label = {
                            Text(if (isImamMode) "${strings.imamNameLabel} *" else strings.imamNameLabel)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mosque_imam_input")
                    )

                    ResponsivePairLayout(
                        first = { m ->
                            OutlinedTextField(
                                value = contact,
                                onValueChange = { contact = it },
                                label = { Text(strings.contactNumberOptionalLabel) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                                modifier = m
                            )
                        },
                        second = { m ->
                            OutlinedTextField(
                                value = timezone,
                                onValueChange = { timezone = it },
                                label = { Text("${strings.timezoneLabel} *") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                modifier = m
                            )
                        }
                    )

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(strings.adjustPinHint, style = MaterialTheme.typography.titleSmall)
                            MasjidSecondaryButton(
                                text = strings.detectGpsButton,
                                icon = Icons.Filled.MyLocation,
                                tonal = true,
                                onClick = {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                            Manifest.permission.ACCESS_FINE_LOCATION
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detect_gps_button")
                            )

                            if (hasMapsKey) {
                                val pinLat = latText.toDoubleOrNull() ?: initialLat
                                val pinLng = lngText.toDoubleOrNull() ?: initialLng
                                val cameraState = rememberCameraPositionState {
                                    position = CameraPosition.fromLatLngZoom(LatLng(pinLat, pinLng), 14f)
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                ) {
                                    GoogleMap(
                                        modifier = Modifier.fillMaxSize(),
                                        cameraPositionState = cameraState,
                                        onMapClick = { latLng ->
                                            latText = String.format(Locale.US, "%.5f", latLng.latitude)
                                            lngText = String.format(Locale.US, "%.5f", latLng.longitude)
                                        }
                                    ) {
                                        Marker(
                                            state = MarkerState(position = LatLng(pinLat, pinLng)),
                                            title = name.ifBlank { strings.appName }
                                        )
                                    }
                                }
                            }

                            ResponsivePairLayout(
                                first = { m ->
                                    OutlinedTextField(
                                        value = latText,
                                        onValueChange = { latText = it; validationError = null },
                                        label = { Text(strings.latitudeLabel) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = m
                                    )
                                },
                                second = { m ->
                                    OutlinedTextField(
                                        value = lngText,
                                        onValueChange = { lngText = it; validationError = null },
                                        label = { Text(strings.longitudeLabel) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = m
                                    )
                                }
                            )
                        }
                    }

                    MasjidSecondaryButton(
                        text = if (selectedPhotoUri != null) strings.photoSelectedLabel else strings.selectPhotoOptional,
                        icon = Icons.Filled.AddPhotoAlternate,
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("select_photo_button")
                    )

                    if (selectedPhotoUri != null) {
                        AsyncImage(
                            model = selectedPhotoUri,
                            contentDescription = strings.photoSelectedLabel,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }

                    OutlinedTextField(
                        value = additionalInfo,
                        onValueChange = { additionalInfo = it },
                        label = { Text(strings.additionalInfoLabel) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    val displayError = validationError ?: uiState.errorMessage
                    if (displayError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = displayError,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    MasjidPrimaryButton(
                        text = if (uiState.isSubmitting) strings.loading else strings.submitMosqueButton,
                        enabled = session != null,
                        isLoading = uiState.isSubmitting,
                        height = 52.dp,
                        onClick = {
                            val lat = latText.toDoubleOrNull()
                            val lng = lngText.toDoubleOrNull()
                            if (name.trim().length < 2 || country.trim().length < 2 || city.trim().length < 2 || address.trim().length < 3 ||
                                (isImamMode && imamName.trim().length < 2)
                            ) {
                                validationError = strings.validationRequiredError
                                return@MasjidPrimaryButton
                            }
                            if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                                validationError = strings.validationInvalidCoordsError
                                return@MasjidPrimaryButton
                            }
                            if (isImamMode) {
                                onSubmitAsImam(
                                    name.trim(),
                                    country.trim(),
                                    countryCode.ifBlank { country.trim().take(2).uppercase() },
                                    province.trim(),
                                    city.trim(),
                                    locality.trim(),
                                    address.trim(),
                                    lat,
                                    lng,
                                    imamName.trim(),
                                    contact.trim().takeIf { it.isNotBlank() },
                                    additionalInfo.trim().takeIf { it.isNotBlank() },
                                    timezone.trim().ifBlank { TimeZone.getDefault().id }
                                )
                            } else {
                                onSubmitAsVisitor(
                                    name.trim(),
                                    country.trim(),
                                    countryCode.ifBlank { country.trim().take(2).uppercase() },
                                    province.trim(),
                                    city.trim(),
                                    locality.trim(),
                                    address.trim(),
                                    lat,
                                    lng,
                                    imamName.trim().takeIf { it.isNotBlank() },
                                    contact.trim().takeIf { it.isNotBlank() },
                                    additionalInfo.trim().takeIf { it.isNotBlank() },
                                    timezone.trim().ifBlank { TimeZone.getDefault().id }
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("submit_mosque_button")
                    )

                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}
