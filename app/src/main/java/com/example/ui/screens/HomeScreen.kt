package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.LocationPickerDialog
import com.example.ui.components.MasjidPrimaryButton
import com.example.ui.components.MasjidSecondaryButton
import com.example.ui.components.MosqueCard
import com.example.ui.components.OfflineCacheBanner
import com.example.ui.components.ResponsivePairLayout
import com.example.ui.components.SegmentedViewToggle
import com.example.ui.components.rememberIsTightLayout
import com.example.ui.viewmodel.HomeUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    isOnline: Boolean,
    onToggleLanguage: () -> Unit,
    onOpenNotificationsSettings: () -> Unit,
    onSwitchToMapView: () -> Unit,
    onOpenMosqueDetail: (String) -> Unit,
    onOpenRegisterMosque: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onExpandRadius: () -> Unit,
    onRefresh: () -> Unit,
    onToggleFavourite: (String) -> Unit,
    onSelectLocation: (Double, Double, String) -> Unit,
    onUseGps: () -> Unit,
    onPermissionResult: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    var showSearchBar by remember { mutableStateOf(false) }
    var showFavouritesOnly by remember { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        onPermissionResult(granted)
        if (!granted) {
            showLocationDialog = true
        }
    }

    val displayedList = if (showFavouritesOnly) uiState.favouritesOnly else uiState.items

    Box(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .align(Alignment.TopCenter)
        ) {
            val isTight = rememberIsTightLayout(maxWidth)
            val isWide = maxWidth >= 560.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // Confirmed Two-Row Header with Segmented List/Map Toggle
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Row 1: Logo + Title + Location Pill | Language + Search + Notifications
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.masjid_launcher_icon),
                                    contentDescription = strings.appName,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.appName,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        onClick = { showLocationDialog = true },
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.testTag("location_selector_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.LocationOn,
                                                contentDescription = strings.currentLocationLabel,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = uiState.locationLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = onToggleLanguage,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 44.dp, minHeight = 48.dp)
                                        .testTag("home_language_toggle")
                                ) {
                                    Text(
                                        text = if (language == AppLanguage.URDU) "EN" else "اردو",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = { showSearchBar = !showSearchBar },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("home_search_button")
                                ) {
                                    Icon(
                                        imageVector = if (showSearchBar) Icons.Filled.Close else Icons.Filled.Search,
                                        contentDescription = strings.searchMosquesPlaceholder
                                    )
                                }
                                IconButton(
                                    onClick = onOpenNotificationsSettings,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("home_notifications_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Notifications,
                                        contentDescription = strings.settingsNotificationsTitle
                                    )
                                }
                            }
                        }

                        if (showSearchBar) {
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = { Text(strings.searchMosquesPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                trailingIcon = {
                                    IconButton(
                                        onClick = onSearchSubmit,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.Search, contentDescription = strings.searchMosquesPlaceholder)
                                    }
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_search_input")
                            )
                        }

                        // Row 2: Segmented List/Map toggle + Nearby/Favourites filter chips
                        if (isWide) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = !showFavouritesOnly,
                                        onClick = { showFavouritesOnly = false },
                                        label = { Text(strings.nearbyTab, maxLines = 1) },
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 44.dp)
                                            .testTag("nearby_tab_chip")
                                    )
                                    FilterChip(
                                        selected = showFavouritesOnly,
                                        onClick = { showFavouritesOnly = true },
                                        label = { Text("${strings.favouritesTab} (${uiState.favouritesOnly.size})", maxLines = 1) },
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 44.dp)
                                            .testTag("favourites_tab_chip")
                                    )
                                }
                                SegmentedViewToggle(
                                    leftLabel = strings.listView,
                                    leftIcon = Icons.AutoMirrored.Filled.ViewList,
                                    leftSelected = true,
                                    onLeftClick = {},
                                    rightLabel = strings.mapView,
                                    rightIcon = Icons.Filled.Map,
                                    rightSelected = false,
                                    onRightClick = onSwitchToMapView,
                                    rightModifier = Modifier.testTag("switch_to_map_chip"),
                                    modifier = Modifier.widthIn(min = 210.dp, max = 260.dp)
                                )
                            }
                        } else {
                            SegmentedViewToggle(
                                leftLabel = strings.listView,
                                leftIcon = Icons.AutoMirrored.Filled.ViewList,
                                leftSelected = true,
                                onLeftClick = {},
                                rightLabel = strings.mapView,
                                rightIcon = Icons.Filled.Map,
                                rightSelected = false,
                                onRightClick = onSwitchToMapView,
                                rightModifier = Modifier.testTag("switch_to_map_chip"),
                                modifier = Modifier.fillMaxWidth()
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = !showFavouritesOnly,
                                    onClick = { showFavouritesOnly = false },
                                    label = { Text(strings.nearbyTab, maxLines = 1) },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("nearby_tab_chip")
                                )
                                FilterChip(
                                    selected = showFavouritesOnly,
                                    onClick = { showFavouritesOnly = true },
                                    label = { Text("${strings.favouritesTab} (${uiState.favouritesOnly.size})", maxLines = 1) },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("favourites_tab_chip")
                                )
                            }
                        }
                    }
                    if (uiState.isRefreshing) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_refresh_indicator")
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        OfflineCacheBanner(
                            isOnline = isOnline,
                            isFromCache = uiState.isFromCache,
                            lastSyncedMillis = uiState.lastSyncedMillis
                        )
                    }

                    if (!uiState.hasLocationPermission) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = strings.locationPermissionTitle,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = strings.locationPermissionRationale,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    MasjidPrimaryButton(
                                        text = strings.grantPermission,
                                        icon = Icons.Filled.LocationOn,
                                        onClick = {
                                            locationLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                                    Manifest.permission.ACCESS_FINE_LOCATION
                                                )
                                            )
                                        },
                                        modifier = (if (isTight) Modifier.fillMaxWidth() else Modifier)
                                            .testTag("grant_location_button")
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.placesWarningMessage != null || uiState.errorMessage != null) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_partial_error_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = uiState.errorMessage ?: strings.placesUnavailableNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = onRefresh,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text(strings.retry, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.isLoading && displayedList.isEmpty()) {
                        items(3) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(112.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    } else if (displayedList.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_masjid_hero),
                                        contentDescription = strings.appName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                                                )
                                            )
                                    )
                                    Text(
                                        text = if (showFavouritesOnly) strings.noFavouritesTitle else strings.noMosquesFoundTitle,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(16.dp)
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = if (showFavouritesOnly) strings.noFavouritesBody else strings.noMosquesFoundBody,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(14.dp))
                                ResponsivePairLayout(
                                    first = { m ->
                                        MasjidSecondaryButton(
                                            text = strings.retry,
                                            icon = Icons.Filled.Refresh,
                                            onClick = onRefresh,
                                            modifier = m
                                        )
                                    },
                                    second = { m ->
                                        MasjidPrimaryButton(
                                            text = strings.suggestAMosqueCta,
                                            icon = Icons.Filled.AddBusiness,
                                            onClick = onOpenRegisterMosque,
                                            modifier = m.testTag("empty_suggest_mosque_button")
                                        )
                                    }
                                )
                                Spacer(Modifier.height(84.dp))
                            }
                        }
                    } else {
                        items(displayedList, key = { it.mosque.id }) { item ->
                            MosqueCard(
                                item = item,
                                onClick = { onOpenMosqueDetail(item.mosque.id) },
                                onToggleFavourite = { onToggleFavourite(item.mosque.id) }
                            )
                        }

                        if (!showFavouritesOnly && uiState.canExpandRadius) {
                            item {
                                MasjidSecondaryButton(
                                    text = if (uiState.searchRadiusKm < 40.0) strings.loadMoreNearby else strings.loadMoreWorldwide,
                                    onClick = onExpandRadius,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("expand_worldwide_button")
                                )
                            }
                        }

                        item {
                            Spacer(Modifier.height(88.dp))
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onOpenRegisterMosque,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .minimumInteractiveComponentSize()
                .testTag("fab_register_mosque")
        ) {
            Icon(Icons.Filled.AddBusiness, contentDescription = strings.suggestAMosqueCta)
        }
    }

    if (showLocationDialog) {
        LocationPickerDialog(
            currentLat = uiState.currentLat,
            currentLng = uiState.currentLng,
            onDismiss = { showLocationDialog = false },
            onUseGps = {
                if (uiState.hasLocationPermission) {
                    onUseGps()
                } else {
                    locationLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        )
                    )
                }
            },
            onSelectLocation = onSelectLocation
        )
    }
}
