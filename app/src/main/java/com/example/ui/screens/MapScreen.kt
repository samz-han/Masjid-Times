package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.domain.model.MosqueWithSchedule
import com.example.i18n.LocalAppStrings
import com.example.ui.components.MasjidPrimaryButton
import com.example.ui.components.MasjidSecondaryButton
import com.example.ui.components.MosqueCard
import com.example.ui.components.ResponsivePairLayout
import com.example.ui.components.SegmentedViewToggle
import com.example.ui.components.VerificationBadge
import com.example.ui.components.rememberIsTightLayout
import com.example.ui.viewmodel.HomeUiState
import com.example.util.GeohashUtil
import com.example.util.MapDirectionsHelper
import com.example.util.MosqueTimeUtils
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.clustering.ClusterItem
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapsComposeExperimentalApi
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.clustering.Clustering
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch
import java.util.Locale

private data class MosqueClusterItem(
    val mosqueWithSchedule: MosqueWithSchedule,
    val snippetText: String
) : ClusterItem {
    override fun getPosition(): LatLng =
        LatLng(mosqueWithSchedule.mosque.latitude, mosqueWithSchedule.mosque.longitude)

    override fun getTitle(): String = mosqueWithSchedule.mosque.name

    override fun getSnippet(): String = snippetText

    override fun getZIndex(): Float = when {
        !mosqueWithSchedule.mosque.isGooglePlaceResult &&
            mosqueWithSchedule.mosque.verificationStatus == "VERIFIED" -> 2f
        !mosqueWithSchedule.mosque.isGooglePlaceResult -> 1f
        else -> 0f
    }
}

@OptIn(MapsComposeExperimentalApi::class)
@Composable
fun MapScreen(
    uiState: HomeUiState,
    focusMosqueId: String?,
    onSwitchToListView: () -> Unit,
    onOpenMosqueDetail: (String) -> Unit,
    onToggleFavourite: (String) -> Unit,
    onSearchArea: (Double, Double, Double, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasMapsKey = BuildConfig.MAPS_API_KEY.isNotBlank() &&
        BuildConfig.MAPS_API_KEY != "YOUR_GOOGLE_MAPS_API_KEY"

    var selectedMosqueId by remember(focusMosqueId) {
        mutableStateOf(focusMosqueId)
    }

    val selectedItem = remember(uiState.items, selectedMosqueId) {
        selectedMosqueId?.let { id -> uiState.items.firstOrNull { it.mosque.id == id } }
            ?: uiState.items.firstOrNull()
    }

    if (!hasMapsKey) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SegmentedViewToggle(
                leftLabel = strings.listView,
                leftIcon = Icons.AutoMirrored.Filled.ViewList,
                leftSelected = false,
                onLeftClick = onSwitchToListView,
                leftModifier = Modifier.testTag("map_to_list_button"),
                rightLabel = strings.mapView,
                rightIcon = Icons.Filled.Map,
                rightSelected = true,
                onRightClick = {},
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Map, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        Text(
                            text = strings.mapsNotConfiguredTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Text(
                        text = strings.mapsNotConfiguredBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(uiState.items, key = { it.mosque.id }) { item ->
                    MosqueCard(
                        item = item,
                        onClick = { onOpenMosqueDetail(item.mosque.id) },
                        onToggleFavourite = { onToggleFavourite(item.mosque.id) }
                    )
                }
            }
        }
        return
    }

    val initialTarget = remember {
        val m = selectedItem?.mosque
        if (m != null) LatLng(m.latitude, m.longitude) else LatLng(uiState.currentLat, uiState.currentLng)
    }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(initialTarget, 13f)
    }

    LaunchedEffect(focusMosqueId) {
        val m = uiState.items.firstOrNull { it.mosque.id == focusMosqueId }?.mosque
        if (m != null) {
            selectedMosqueId = m.id
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(LatLng(m.latitude, m.longitude), 15f)
            )
        }
    }

    val clusterItems = remember(uiState.items, strings) {
        uiState.items.map { item ->
            val snippet = item.nextPrayer?.let {
                "${it.prayer.label(strings)} ${MosqueTimeUtils.formatHhMmDisplay(it.jamaatTime)}"
            } ?: strings.scheduleUnavailableTitle
            MosqueClusterItem(item, snippet)
        }
    }

    val movedFromSearchedArea by remember(uiState.lastSearchedLat, uiState.lastSearchedLng) {
        derivedStateOf {
            val target = cameraPositionState.position.target
            !cameraPositionState.isMoving &&
                GeohashUtil.distanceKm(
                    target.latitude,
                    target.longitude,
                    uiState.lastSearchedLat,
                    uiState.lastSearchedLng
                ) > 0.6
        }
    }

    fun triggerSearchThisArea() {
        val target = cameraPositionState.position.target
        val bounds = cameraPositionState.projection?.visibleRegion?.latLngBounds
        val radiusKm = if (bounds != null) {
            val diagKm = GeohashUtil.distanceKm(
                bounds.southwest.latitude,
                bounds.southwest.longitude,
                bounds.northeast.latitude,
                bounds.northeast.longitude
            )
            (diagKm * 0.5).coerceIn(2.0, 50.0)
        } else {
            5.0
        }
        onSearchArea(
            target.latitude,
            target.longitude,
            radiusKm,
            String.format(Locale.US, "%.3f, %.3f", target.latitude, target.longitude)
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTight = rememberIsTightLayout(maxWidth)

        Column(modifier = Modifier.fillMaxSize()) {
            // Dedicated top bar above the map so buttons never overlap map gestures
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isTight) {
                            SegmentedViewToggle(
                                leftLabel = strings.listView,
                                leftIcon = Icons.AutoMirrored.Filled.ViewList,
                                leftSelected = false,
                                onLeftClick = onSwitchToListView,
                                leftModifier = Modifier.testTag("map_to_list_button"),
                                rightLabel = strings.mapView,
                                rightIcon = Icons.Filled.Map,
                                rightSelected = true,
                                onRightClick = {},
                                modifier = Modifier.fillMaxWidth()
                            )
                            MasjidSecondaryButton(
                                text = strings.searchThisArea,
                                icon = Icons.Filled.MyLocation,
                                tonal = true,
                                onClick = { triggerSearchThisArea() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_map_area_top_button")
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SegmentedViewToggle(
                                    leftLabel = strings.listView,
                                    leftIcon = Icons.AutoMirrored.Filled.ViewList,
                                    leftSelected = false,
                                    onLeftClick = onSwitchToListView,
                                    leftModifier = Modifier.testTag("map_to_list_button"),
                                    rightLabel = strings.mapView,
                                    rightIcon = Icons.Filled.Map,
                                    rightSelected = true,
                                    onRightClick = {},
                                    modifier = Modifier.weight(1f)
                                )
                                MasjidSecondaryButton(
                                    text = strings.searchThisArea,
                                    icon = Icons.Filled.MyLocation,
                                    tonal = true,
                                    onClick = { triggerSearchThisArea() },
                                    modifier = Modifier.testTag("search_map_area_top_button")
                                )
                            }
                        }
                    }
                    if (uiState.isRefreshing) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                GoogleMap(
                    modifier = Modifier.fillMaxSize(),
                    cameraPositionState = cameraPositionState,
                    properties = MapProperties(isMyLocationEnabled = uiState.hasLocationPermission),
                    uiSettings = MapUiSettings(myLocationButtonEnabled = false, zoomControlsEnabled = true)
                ) {
                    Clustering(
                        items = clusterItems,
                        onClusterClick = { cluster ->
                            val builder = LatLngBounds.builder()
                            cluster.items.forEach { builder.include(it.position) }
                            scope.launch {
                                try {
                                    cameraPositionState.animate(
                                        CameraUpdateFactory.newLatLngBounds(builder.build(), 96)
                                    )
                                } catch (_: Exception) { }
                            }
                            true
                        },
                        onClusterItemClick = { clusterItem ->
                            selectedMosqueId = clusterItem.mosqueWithSchedule.mosque.id
                            false
                        }
                    )
                }

                if (movedFromSearchedArea) {
                    ElevatedButton(
                        onClick = { triggerSearchThisArea() },
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.elevatedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("search_map_area_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.searchThisArea,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                }

                selectedItem?.let { item ->
                    Card(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .padding(12.dp)
                            .align(Alignment.BottomCenter)
                            .testTag("map_selected_mosque_card"),
                        shape = RoundedCornerShape(18.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VerificationBadge(
                                    status = item.mosque.statusEnum,
                                    isGooglePlace = item.mosque.isGooglePlaceResult
                                )
                                if (item.distanceKm != null) {
                                    Text(
                                        text = String.format(Locale.US, strings.distanceAwayFormat, item.distanceKm),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                text = item.mosque.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.mosque.address.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.LocationOn,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = item.mosque.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (item.nextPrayer != null) {
                                Text(
                                    text = "${strings.nextJamaatLabel}: ${item.nextPrayer.prayer.label(strings)} — ${MosqueTimeUtils.formatHhMmDisplay(item.nextPrayer.jamaatTime)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = strings.scheduleUnavailableTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            ResponsivePairLayout(
                                first = { m ->
                                    MasjidPrimaryButton(
                                        text = strings.viewDetails,
                                        onClick = { onOpenMosqueDetail(item.mosque.id) },
                                        modifier = m.testTag("map_view_details_button")
                                    )
                                },
                                second = { m ->
                                    MasjidSecondaryButton(
                                        text = strings.getDirections,
                                        icon = Icons.Filled.Directions,
                                        tonal = true,
                                        onClick = {
                                            MapDirectionsHelper.openDirections(
                                                context = context,
                                                latitude = item.mosque.latitude,
                                                longitude = item.mosque.longitude,
                                                label = item.mosque.name
                                            )
                                        },
                                        modifier = m.testTag("map_directions_button")
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
