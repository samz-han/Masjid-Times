package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.AuthenticatedSession
import com.example.domain.model.EidSession
import com.example.domain.model.JummahSession
import com.example.domain.model.Mosque
import com.example.domain.model.PrayerTimePair
import com.example.domain.model.ScheduleType
import com.example.i18n.LocalAppStrings
import com.example.ui.components.MasjidPrimaryButton
import com.example.ui.components.MasjidSecondaryButton
import com.example.ui.components.VerificationBadge
import com.example.ui.components.rememberIsTightLayout
import com.example.ui.viewmodel.ImamDashboardUiState
import com.example.util.MosqueTimeUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImamDashboardScreen(
    uiState: ImamDashboardUiState,
    session: AuthenticatedSession?,
    onBack: () -> Unit,
    onRequireSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onRegisterMosque: () -> Unit,
    onRefresh: () -> Unit,
    onSelectMosque: (Mosque) -> Unit,
    onPublishSchedule: (
        scheduleId: String?,
        scheduleType: ScheduleType,
        label: String,
        effectiveStartDate: String,
        effectiveEndDate: String,
        dailyPrayerTimes: Map<String, PrayerTimePair>,
        monthlyOverrides: Map<String, Map<String, PrayerTimePair>>,
        sunriseTime: String,
        jummahSessions: List<JummahSession>,
        eidSessions: List<EidSession>,
        previousSummary: String,
        baseVersion: Long
    ) -> Unit,
    onSyncPending: () -> Unit,
    onUpdateMosqueInfo: (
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
    onResolveReport: (String, String) -> Unit,
    onClearMessages: () -> Unit,
    onLoadMoreReports: () -> Unit = {},
    onLoadMoreHistory: () -> Unit = {},
    isAuthenticated: Boolean = session != null
) {
    BackHandler { onBack() }
    val strings = LocalAppStrings.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(uiState.statusMessage, uiState.errorMessage) {
        val msg = uiState.statusMessage ?: uiState.errorMessage ?: return@LaunchedEffect
        val text = when (msg) {
            "PUBLISHED", "SYNCED", "INFO_UPDATED" -> "${strings.saveChanges} ✓"
            else -> msg
        }
        snackbarHostState.showSnackbar(text)
        onClearMessages()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = strings.imamDashboardTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("imam_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close)
                    }
                },
                actions = {
                    if (isAuthenticated) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("imam_refresh_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = strings.retry)
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("imam_signout_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = strings.signOut)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isTight = rememberIsTightLayout(maxWidth)
            val horizontalPad = if (isTight) 12.dp else 16.dp

            if (!isAuthenticated) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = horizontalPad, vertical = 24.dp)
                        .navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = strings.authRequiredError,
                                style = MaterialTheme.typography.titleMedium
                            )
                            MasjidPrimaryButton(
                                text = strings.signInWithGoogle,
                                onClick = onRequireSignIn,
                                icon = Icons.AutoMirrored.Filled.Login,
                                height = 52.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("imam_login_cta")
                            )
                        }
                    }
                }
                return@BoxWithConstraints
            }

            if (uiState.isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                return@BoxWithConstraints
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 820.dp)
                    .align(Alignment.TopCenter)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = horizontalPad, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (uiState.pendingSyncs.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isTight) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.CloudSync, contentDescription = null)
                                    Text(
                                        text = "${strings.pendingOfflineSyncLabel} (${uiState.pendingSyncs.size})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                MasjidPrimaryButton(
                                    text = strings.syncNowButton,
                                    onClick = onSyncPending,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sync_pending_button")
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.CloudSync, contentDescription = null)
                                    Text(
                                        text = "${strings.pendingOfflineSyncLabel} (${uiState.pendingSyncs.size})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                MasjidPrimaryButton(
                                    text = strings.syncNowButton,
                                    onClick = onSyncPending,
                                    modifier = Modifier.testTag("sync_pending_button")
                                )
                            }
                        }
                    }
                }

                if (isTight) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(strings.myMosquesTitle, style = MaterialTheme.typography.titleLarge)
                        MasjidSecondaryButton(
                            text = strings.registerMosqueTitle,
                            onClick = onRegisterMosque,
                            icon = Icons.Filled.AddBusiness,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("imam_register_mosque_button")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.myMosquesTitle,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        MasjidSecondaryButton(
                            text = strings.registerMosqueTitle,
                            onClick = onRegisterMosque,
                            icon = Icons.Filled.AddBusiness,
                            modifier = Modifier.testTag("imam_register_mosque_button")
                        )
                    }
                }

                if (uiState.myMosques.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(strings.noMosquesFoundTitle, style = MaterialTheme.typography.titleMedium)
                            Text(strings.imamSignInRequiredHint, style = MaterialTheme.typography.bodySmall)
                            MasjidPrimaryButton(
                                text = strings.registerMosqueTitle,
                                onClick = onRegisterMosque,
                                icon = Icons.Filled.AddBusiness,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        uiState.myMosques.forEach { mosque ->
                            FilterChip(
                                selected = uiState.selectedMosque?.id == mosque.id,
                                onClick = { onSelectMosque(mosque) },
                                label = {
                                    Text(
                                        text = mosque.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                            )
                        }
                    }

                    val selectedMosque = uiState.selectedMosque ?: uiState.myMosques.first()
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = selectedMosque.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                VerificationBadge(status = selectedMosque.statusEnum)
                            }
                            Text(
                                text = "${selectedMosque.city}, ${selectedMosque.country}  •  ${selectedMosque.timezone}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${strings.lastSavedLabel}: ${MosqueTimeUtils.formatTimestamp(selectedMosque.lastScheduleUpdatedAtMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val tabTitles = listOf(
                        strings.editPrayerTimes,
                        strings.updateMosqueInfo,
                        "${strings.viewReports} (${uiState.reports.size})"
                    )
                    ScrollableTabRow(
                        selectedTabIndex = selectedTab,
                        edgePadding = 8.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        tabTitles.forEachIndexed { idx, title ->
                            Tab(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                text = { Text(title, maxLines = 1) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }

                    when (selectedTab) {
                        0 -> {
                            ScheduleEditorSection(
                                mosque = selectedMosque,
                                existingSchedules = uiState.schedules,
                                isSaving = uiState.isSaving,
                                onPublish = onPublishSchedule
                            )
                            if (uiState.history.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text(strings.auditLogsTab, style = MaterialTheme.typography.titleMedium)
                                uiState.history.take(10).forEach { entry ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(entry.newSummary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${entry.previousSummary} • ${MosqueTimeUtils.formatTimestamp(entry.updatedAt?.toDate()?.time)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (uiState.hasMoreHistory) {
                                    MasjidSecondaryButton(
                                        text = strings.loadMoreNearby,
                                        isLoading = uiState.isLoadingMoreHistory,
                                        onClick = onLoadMoreHistory,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("imam_load_more_history")
                                    )
                                }
                            }
                        }
                        1 -> {
                            ImamMosqueInfoEditor(
                                mosque = selectedMosque,
                                isSaving = uiState.isSaving,
                                onSaveInfo = onUpdateMosqueInfo
                            )
                        }
                        2 -> {
                            if (uiState.reports.isEmpty()) {
                                Text(strings.noMosquesFoundTitle, style = MaterialTheme.typography.bodyMedium)
                            } else {
                                uiState.reports.forEach { report ->
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = report.mosqueName,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(report.status, style = MaterialTheme.typography.labelSmall)
                                            }
                                            Text(report.reportType, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                            Text(report.description, style = MaterialTheme.typography.bodySmall)
                                            if (report.status == "OPEN") {
                                                MasjidPrimaryButton(
                                                    text = strings.resolveButton,
                                                    onClick = { onResolveReport(report.id, "Updated by Imam") },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("imam_resolve_report_${report.id}")
                                                )
                                            }
                                        }
                                    }
                                }
                                if (uiState.hasMoreReports) {
                                    MasjidSecondaryButton(
                                        text = strings.loadMoreNearby,
                                        isLoading = uiState.isLoadingMoreReports,
                                        onClick = onLoadMoreReports,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("imam_load_more_reports")
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
