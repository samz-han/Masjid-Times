package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.PrayerName
import com.example.domain.model.ReportType
import com.example.domain.model.VerificationStatus
import com.example.i18n.LocalAppStrings
import com.example.ui.components.MasjidPrimaryButton
import com.example.ui.components.MasjidSecondaryButton
import com.example.ui.components.OfflineCacheBanner
import com.example.ui.components.ResponsivePairLayout
import com.example.ui.components.VerificationBadge
import com.example.ui.components.rememberIsTightLayout
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.UnverifiedAmber
import com.example.ui.theme.UnverifiedBgLight
import com.example.ui.viewmodel.MosqueDetailUiState
import com.example.util.MapDirectionsHelper
import com.example.util.MosqueTimeUtils
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MosqueDetailScreen(
    uiState: MosqueDetailUiState,
    isOnline: Boolean,
    onBack: () -> Unit,
    onToggleFavourite: () -> Unit,
    onViewOnMap: (String) -> Unit,
    onSubmitReport: (ReportType, String) -> Unit,
    onClearReportMessage: () -> Unit,
    onOpenRegisterMosque: () -> Unit = {},
    isSignedIn: Boolean = true,
    onRequireSignIn: () -> Unit = {}
) {
    BackHandler { onBack() }
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showReportDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.reportMessage) {
        val msg = uiState.reportMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            if (msg == "OK") strings.reportSubmittedSuccess else msg
        )
        onClearReportMessage()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiState.mosque?.name ?: strings.appName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("detail_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close)
                    }
                },
                actions = {
                    val mosque = uiState.mosque
                    if (mosque != null && mosque.isGooglePlaceResult) {
                        IconButton(
                            onClick = {
                                MapDirectionsHelper.openDirections(
                                    context = context,
                                    latitude = mosque.latitude,
                                    longitude = mosque.longitude,
                                    label = mosque.name
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_top_directions_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Directions,
                                contentDescription = strings.getDirections,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onToggleFavourite,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_fav_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isFavourite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = if (uiState.isFavourite) strings.removeFromFavourites else strings.addToFavourites,
                                tint = if (uiState.isFavourite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else if (uiState.mosque == null) {
                Text(
                    text = uiState.errorMessage ?: strings.noMosquesFoundTitle,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                val mosque = uiState.mosque
                val schedule = uiState.resolvedSchedule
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
                            .navigationBarsPadding()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (uiState.isRefreshing) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        if (!mosque.isGooglePlaceResult) {
                            OfflineCacheBanner(
                                isOnline = isOnline,
                                isFromCache = !isOnline,
                                lastSyncedMillis = mosque.lastScheduleUpdatedAtMillis
                            )
                        }

                        if (!mosque.imageUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = mosque.imageUrl,
                                contentDescription = mosque.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_masjid_placeholder),
                                contentDescription = mosque.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(175.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                        }

                        if (mosque.isGooglePlaceResult) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("google_maps_place_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Map,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = strings.googleMapsPlaceBanner,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        } else if (mosque.statusEnum != VerificationStatus.VERIFIED) {
                            Surface(
                                color = UnverifiedBgLight,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("unverified_warning_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = UnverifiedAmber)
                                    Text(
                                        text = strings.unverifiedWarningBanner,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = UnverifiedAmber,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Core Mosque Header Info
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    VerificationBadge(
                                        status = mosque.statusEnum,
                                        isGooglePlace = mosque.isGooglePlaceResult
                                    )
                                    if (uiState.distanceKm != null) {
                                        Text(
                                            text = String.format(Locale.US, strings.distanceAwayFormat, uiState.distanceKm),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Text(mosque.name, style = MaterialTheme.typography.headlineSmall)
                                val fullAddress = if (mosque.isGooglePlaceResult && mosque.address.isNotBlank()) {
                                    mosque.address
                                } else {
                                    listOf(mosque.address, mosque.locality, mosque.city, mosque.province, mosque.country)
                                        .filter { it.isNotBlank() }
                                        .joinToString(", ")
                                }
                                if (fullAddress.isNotBlank()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                                        Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.padding(top = 2.dp).size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                        Text(
                                            text = fullAddress,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                                if (mosque.imamName.isNotBlank()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                        Text(
                                            text = "${strings.imamNameLabel}: ${mosque.imamName}",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                                if (!mosque.publicContactNumber.isNullOrBlank()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                        Text(mosque.publicContactNumber, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                if (!mosque.isGooglePlaceResult) {
                                    Text(
                                        text = "${strings.mosqueTimezoneLabel}: ${mosque.timezone}  •  ${strings.lastUpdatedLabel}: ${MosqueTimeUtils.formatTimestamp(mosque.lastScheduleUpdatedAtMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Timetable
                        if (schedule != null) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.testTag("prayer_timetable_card")
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "${strings.todaysScheduleTitle} (${schedule.label})",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "${schedule.effectiveStartDate} → ${schedule.effectiveEndDate}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    // Table Header
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                            .padding(horizontal = 10.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = strings.prayerColumn,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1.05f)
                                        )
                                        Text(
                                            text = strings.azanColumn,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = strings.jamaatColumn,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    PrayerName.entries.forEach { prayer ->
                                        val pair = schedule.pairFor(prayer)
                                        val isNext = uiState.nextPrayer?.prayer == prayer
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (isNext) MaterialTheme.colorScheme.primaryContainer
                                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                                )
                                                .padding(horizontal = 10.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1.05f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = prayer.label(strings),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = if (isNext) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (isNext && !isTight) {
                                                    Icon(
                                                        Icons.Filled.AccessTime,
                                                        contentDescription = strings.nextJamaatLabel,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = MosqueTimeUtils.formatHhMmDisplay(pair.azan),
                                                fontFamily = JetBrainsMonoFamily,
                                                style = if (isTight) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = MosqueTimeUtils.formatHhMmDisplay(pair.jamaat),
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                style = if (isTight) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }

                                    // Separate Sunrise Informational Card
                                    if (schedule.sunriseTime.isNotBlank()) {
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                        Surface(
                                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("sunrise_info_card")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(
                                                        Icons.Filled.WbSunny,
                                                        contentDescription = strings.sunriseInfoLabel,
                                                        tint = MaterialTheme.colorScheme.tertiary
                                                    )
                                                    Column {
                                                        Text(
                                                            text = strings.sunriseInfoLabel,
                                                            style = MaterialTheme.typography.labelLarge
                                                        )
                                                        Text(
                                                            text = strings.sunriseNotAPrayerNote,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = MosqueTimeUtils.formatHhMmDisplay(schedule.sunriseTime),
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.titleMedium
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (schedule.jummahSessions.isNotEmpty()) {
                                Card(shape = RoundedCornerShape(18.dp)) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(strings.jummahTimingsTitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                        schedule.jummahSessions.forEach { session ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(session.sessionName.ifBlank { strings.jummahTimingsTitle }, fontWeight = FontWeight.Bold)
                                                    Text(
                                                        text = "${strings.azanColumn}: ${MosqueTimeUtils.formatHhMmDisplay(session.azanTime)}  •  ${strings.khutbahLabel}: ${MosqueTimeUtils.formatHhMmDisplay(session.khutbahTime)}  •  ${strings.jamaatColumn}: ${MosqueTimeUtils.formatHhMmDisplay(session.jamaatTime)}",
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                    if (session.notes.isNotBlank()) {
                                                        Text(session.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (schedule.eidSessions.isNotEmpty()) {
                                Card(shape = RoundedCornerShape(18.dp)) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(strings.eidTimingsTitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                        schedule.eidSessions.forEach { eid ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text("${eid.eidType} — ${eid.date}", fontWeight = FontWeight.Bold)
                                                    Text("${strings.jamaatColumn}: ${MosqueTimeUtils.formatHhMmDisplay(eid.time)}", style = MaterialTheme.typography.bodySmall)
                                                    if (eid.notes.isNotBlank()) {
                                                        Text(eid.notes, style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("schedule_unavailable_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Schedule,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = strings.scheduleUnavailableTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = strings.scheduleUnavailableBody,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    MasjidSecondaryButton(
                                        text = strings.suggestAMosqueCta,
                                        icon = Icons.Filled.AddBusiness,
                                        tonal = true,
                                        onClick = onOpenRegisterMosque,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("detail_suggest_mosque_button")
                                    )
                                }
                            }
                        }

                        // Responsive Action Buttons: Get Directions + View on Map
                        ResponsivePairLayout(
                            first = { m ->
                                MasjidPrimaryButton(
                                    text = strings.getDirections,
                                    icon = Icons.Filled.Directions,
                                    onClick = {
                                        MapDirectionsHelper.openDirections(
                                            context = context,
                                            latitude = mosque.latitude,
                                            longitude = mosque.longitude,
                                            label = mosque.name
                                        )
                                    },
                                    modifier = m.testTag("detail_directions_button")
                                )
                            },
                            second = { m ->
                                MasjidSecondaryButton(
                                    text = strings.viewOnMap,
                                    icon = Icons.Filled.Map,
                                    onClick = { onViewOnMap(mosque.id) },
                                    modifier = m.testTag("detail_view_map_button")
                                )
                            }
                        )

                        if (!mosque.isGooglePlaceResult) {
                            MasjidSecondaryButton(
                                text = if (uiState.isFavourite) strings.removeFromFavourites else strings.addToFavourites,
                                icon = if (uiState.isFavourite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                tonal = true,
                                onClick = onToggleFavourite,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_toggle_fav_action")
                            )

                            if (!mosque.publicContactNumber.isNullOrBlank()) {
                                ResponsivePairLayout(
                                    first = { m ->
                                        MasjidSecondaryButton(
                                            text = strings.contactMosque,
                                            icon = Icons.Filled.Call,
                                            tonal = true,
                                            onClick = {
                                                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${mosque.publicContactNumber}"))
                                                context.startActivity(dial)
                                            },
                                            modifier = m.testTag("detail_contact_button")
                                        )
                                    },
                                    second = { m ->
                                        MasjidSecondaryButton(
                                            text = strings.reportIncorrectInfo,
                                            icon = Icons.Filled.Flag,
                                            onClick = {
                                                if (isSignedIn) showReportDialog = true else onRequireSignIn()
                                            },
                                            modifier = m.testTag("detail_report_button")
                                        )
                                    }
                                )
                            } else {
                                MasjidSecondaryButton(
                                    text = strings.reportIncorrectInfo,
                                    icon = Icons.Filled.Flag,
                                    onClick = {
                                        if (isSignedIn) showReportDialog = true else onRequireSignIn()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("detail_report_button")
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        ReportMosqueDialog(
            isSubmitting = uiState.isSubmittingReport,
            onDismiss = { showReportDialog = false },
            onSubmit = { type, desc ->
                onSubmitReport(type, desc)
                showReportDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportMosqueDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (ReportType, String) -> Unit
) {
    val strings = LocalAppStrings.current
    var selectedType by remember { mutableStateOf(ReportType.INCORRECT_TIME) }
    var description by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.reportDialogTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReportType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.label(strings)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; error = null },
                    label = { Text(strings.reportDescriptionHint) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_description_input")
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            MasjidPrimaryButton(
                text = strings.submitReport,
                isLoading = isSubmitting,
                onClick = {
                    if (description.trim().length < 3) {
                        error = strings.validationRequiredError
                    } else {
                        onSubmit(selectedType, description.trim())
                    }
                },
                modifier = Modifier.testTag("submit_report_button")
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(strings.cancel)
            }
        }
    )
}
