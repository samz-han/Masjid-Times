package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.MosqueWithSchedule
import com.example.domain.model.PrayerName
import com.example.domain.model.ResolvedDailySchedule
import com.example.domain.model.VerificationStatus
import com.example.i18n.AppStrings
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.ErrorBgDark
import com.example.ui.theme.ErrorBgLight
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.UnverifiedAmber
import com.example.ui.theme.UnverifiedBgDark
import com.example.ui.theme.UnverifiedBgLight
import com.example.ui.theme.VerifiedBgDark
import com.example.ui.theme.VerifiedBgLight
import com.example.ui.theme.VerifiedGreen
import androidx.compose.ui.platform.LocalContext
import com.example.util.MapDirectionsHelper
import com.example.util.MosqueTimeUtils
import com.example.util.WorldCityPresets
import java.util.Locale

@Composable
fun VerificationBadge(
    status: VerificationStatus,
    modifier: Modifier = Modifier,
    isGooglePlace: Boolean = false
) {
    val strings = LocalAppStrings.current
    val dark = isSystemInDarkTheme()
    val (bg, fg, label, icon) = if (isGooglePlace) {
        Quad(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            strings.googleMapsBadge,
            Icons.Filled.Map
        )
    } else {
        when (status) {
            VerificationStatus.VERIFIED -> Quad(
                if (dark) VerifiedBgDark else VerifiedBgLight,
                if (dark) MaterialTheme.colorScheme.primary else VerifiedGreen,
                strings.verifiedBadge,
                Icons.Filled.Verified
            )
            VerificationStatus.PENDING -> Quad(
                if (dark) UnverifiedBgDark else UnverifiedBgLight,
                UnverifiedAmber,
                strings.unverifiedBadge,
                Icons.Filled.Schedule
            )
            VerificationStatus.REJECTED -> Quad(
                if (dark) ErrorBgDark else ErrorBgLight,
                ErrorCrimson,
                strings.rejectedBadge,
                Icons.Filled.Warning
            )
            VerificationStatus.SUSPENDED -> Quad(
                if (dark) ErrorBgDark else ErrorBgLight,
                ErrorCrimson,
                strings.suspendedBadge,
                Icons.Filled.Warning
            )
        }
    }

    Surface(
        modifier = modifier.testTag("verification_badge"),
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun OfflineCacheBanner(
    isOnline: Boolean,
    isFromCache: Boolean,
    lastSyncedMillis: Long,
    modifier: Modifier = Modifier
) {
    if (isOnline && !isFromCache) return
    val strings = LocalAppStrings.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("offline_banner"),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CloudOff,
                contentDescription = strings.offlineBannerTitle,
                tint = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.offlineBannerTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                val ts = MosqueTimeUtils.formatTimestamp(lastSyncedMillis)
                Text(
                    text = "${strings.offlineBannerSubtitle} (${strings.lastUpdatedLabel}: $ts)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MosqueCard(
    item: MosqueWithSchedule,
    onClick: () -> Unit,
    onToggleFavourite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val mosque = item.mosque
    val fontScale = LocalDensity.current.fontScale

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("mosque_card_${mosque.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useGrid = maxWidth < 360.dp || fontScale >= 1.3f

            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        FlowRow(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VerificationBadge(
                                status = mosque.statusEnum,
                                isGooglePlace = mosque.isGooglePlaceResult
                            )
                            if (item.distanceKm != null) {
                                Text(
                                    text = String.format(Locale.US, strings.distanceAwayFormat, item.distanceKm),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = mosque.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        val displayLocation = if (mosque.isGooglePlaceResult && mosque.address.isNotBlank()) {
                            mosque.address
                        } else {
                            listOf(mosque.locality, mosque.city, mosque.country)
                                .filter { it.isNotBlank() }
                                .joinToString(", ")
                                .ifBlank { mosque.address }
                        }
                        if (displayLocation.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(14.dp)
                                )
                                Text(
                                    text = displayLocation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (!mosque.isGooglePlaceResult) {
                        IconButton(
                            onClick = onToggleFavourite,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("fav_button_${mosque.id}")
                        ) {
                            Icon(
                                imageVector = if (item.isFavourite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = if (item.isFavourite) strings.removeFromFavourites else strings.addToFavourites,
                                tint = if (item.isFavourite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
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
                                .testTag("directions_button_${mosque.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Directions,
                                contentDescription = strings.getDirections,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (item.nextPrayer != null) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccessTime,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${strings.nextJamaatLabel}: ${item.nextPrayer.prayer.label(strings)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Text(
                                text = MosqueTimeUtils.formatHhMmDisplay(item.nextPrayer.jamaatTime),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (item.resolvedSchedule != null) {
                    Spacer(Modifier.height(10.dp))
                    PrayerSummaryStrip(
                        resolvedSchedule = item.resolvedSchedule,
                        nextPrayer = item.nextPrayer?.prayer,
                        strings = strings,
                        useThreePlusTwoGrid = useGrid
                    )
                } else {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mosque_schedule_unavailable_${mosque.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = strings.scheduleUnavailableTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (!mosque.isGooglePlaceResult) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${strings.lastUpdatedLabel}: ${MosqueTimeUtils.formatTimestamp(mosque.lastScheduleUpdatedAtMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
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
                                .testTag("directions_button_${mosque.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Directions,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = strings.getDirections,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerSummaryStrip(
    resolvedSchedule: ResolvedDailySchedule,
    nextPrayer: PrayerName?,
    strings: AppStrings,
    useThreePlusTwoGrid: Boolean
) {
    if (useThreePlusTwoGrid) {
        val topRow = listOf(PrayerName.FAJR, PrayerName.DHUHR, PrayerName.ASR)
        val bottomRow = listOf(PrayerName.MAGHRIB, PrayerName.ISHA)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("prayer_strip_grid"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                topRow.forEach { prayer ->
                    PrayerChipCell(
                        prayer = prayer,
                        jamaat = resolvedSchedule.pairFor(prayer).jamaat,
                        isNext = nextPrayer == prayer,
                        strings = strings,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                bottomRow.forEach { prayer ->
                    PrayerChipCell(
                        prayer = prayer,
                        jamaat = resolvedSchedule.pairFor(prayer).jamaat,
                        isNext = nextPrayer == prayer,
                        strings = strings,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("prayer_strip_row"),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PrayerName.entries.forEach { prayer ->
                PrayerChipCell(
                    prayer = prayer,
                    jamaat = resolvedSchedule.pairFor(prayer).jamaat,
                    isNext = nextPrayer == prayer,
                    strings = strings,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PrayerChipCell(
    prayer: PrayerName,
    jamaat: String,
    isNext: Boolean,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isNext) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            )
            .padding(vertical = 6.dp, horizontal = 4.dp)
    ) {
        Text(
            text = prayer.label(strings),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = if (jamaat.isBlank()) "--" else jamaat,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = if (isNext) FontWeight.Bold else FontWeight.Medium,
            style = MaterialTheme.typography.labelMedium,
            color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocationPickerDialog(
    currentLat: Double,
    currentLng: Double,
    onDismiss: () -> Unit,
    onUseGps: () -> Unit,
    onSelectLocation: (Double, Double, String) -> Unit
) {
    val strings = LocalAppStrings.current
    var latText by remember { mutableStateOf(String.format(Locale.US, "%.4f", currentLat)) }
    var lngText by remember { mutableStateOf(String.format(Locale.US, "%.4f", currentLng)) }
    var coordError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.chooseLocation) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MasjidPrimaryButton(
                    text = strings.useCurrentGps,
                    icon = Icons.Filled.MyLocation,
                    onClick = {
                        onUseGps()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("use_gps_button")
                )

                HorizontalDivider()
                Text(strings.manualCitySelection, style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WorldCityPresets.all.forEach { preset ->
                        AssistChip(
                            onClick = {
                                onSelectLocation(preset.latitude, preset.longitude, "${preset.city}, ${preset.country}")
                                onDismiss()
                            },
                            label = { Text("${preset.city}, ${preset.countryCode}") },
                            modifier = Modifier.heightIn(min = 44.dp)
                        )
                    }
                }

                HorizontalDivider()
                Text(strings.enterCoordinates, style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it; coordError = null },
                    label = { Text(strings.latitudeLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lngText,
                    onValueChange = { lngText = it; coordError = null },
                    label = { Text(strings.longitudeLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (coordError != null) {
                    Text(
                        text = coordError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            MasjidSecondaryButton(
                text = strings.applyLocation,
                onClick = {
                    val lat = latText.toDoubleOrNull()
                    val lng = lngText.toDoubleOrNull()
                    if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                        coordError = strings.validationInvalidCoordsError
                    } else {
                        onSelectLocation(lat, lng, String.format(Locale.US, "%.3f, %.3f", lat, lng))
                        onDismiss()
                    }
                }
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
