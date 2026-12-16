package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.AuthenticatedSession
import com.example.domain.model.Mosque
import com.example.domain.model.MosqueAdminAssignment
import com.example.domain.model.MosqueReport
import com.example.domain.model.MosqueSuggestion
import com.example.domain.model.UserProfile
import com.example.domain.model.VerificationStatus
import com.example.i18n.LocalAppStrings
import com.example.ui.components.MasjidDestructiveButton
import com.example.ui.components.MasjidSecondaryButton
import com.example.ui.components.rememberIsTightLayout
import com.example.ui.viewmodel.SuperAdminUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperAdminDashboardScreen(
    uiState: SuperAdminUiState,
    session: AuthenticatedSession?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onUpdateMosqueStatus: (Mosque, VerificationStatus, String?) -> Unit,
    onDeleteMosque: (Mosque) -> Unit,
    onReviewSuggestion: (MosqueSuggestion, Boolean, String) -> Unit,
    onAssignAdmin: (Mosque, UserProfile) -> Unit,
    onRemoveAdmin: (MosqueAdminAssignment) -> Unit,
    onToggleSuperAdmin: (UserProfile, Boolean) -> Unit,
    onResolveReport: (MosqueReport, String, String) -> Unit,
    onClearMessages: () -> Unit,
    onLoadMoreMosques: () -> Unit = {},
    onLoadMoreSuggestions: () -> Unit = {},
    onLoadMoreReports: () -> Unit = {},
    onLoadMoreUsersAndAssignments: () -> Unit = {},
    onLoadMoreAuditLogs: () -> Unit = {},
    hasSuperAdminAccess: Boolean = session?.isSuperAdmin == true
) {
    BackHandler { onBack() }
    val strings = LocalAppStrings.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var deleteCandidate by remember { mutableStateOf<Mosque?>(null) }
    var assignTargetUser by remember { mutableStateOf<UserProfile?>(null) }

    LaunchedEffect(uiState.statusMessage, uiState.errorMessage) {
        val msg = uiState.statusMessage ?: uiState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onClearMessages()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = strings.superAdminDashboardTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close)
                    }
                },
                actions = {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = strings.retry)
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

            if (!hasSuperAdminAccess) {
                Text(
                    text = strings.permissionDeniedError,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                )
                return@BoxWithConstraints
            }

            if (uiState.isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                return@BoxWithConstraints
            }

            val data = uiState.data
            val q = uiState.searchQuery.trim().lowercase()
            val filteredMosques = remember(data.mosques, q) {
                if (q.isBlank()) data.mosques
                else data.mosques.filter {
                    it.name.lowercase().contains(q) || it.city.lowercase().contains(q) || it.country.lowercase().contains(q)
                }
            }
            val pendingMosques = filteredMosques.filter { it.statusEnum == VerificationStatus.PENDING }
            val pendingSuggestions = data.suggestions.filter { it.status == "PENDING" }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 900.dp)
                    .align(Alignment.TopCenter)
            ) {
                val statsItems = listOf(
                    strings.totalMosquesStat to data.mosques.size.toString(),
                    strings.verifiedMosquesStat to data.mosques.count { it.statusEnum == VerificationStatus.VERIFIED }.toString(),
                    strings.pendingMosquesStat to (pendingMosques.size + pendingSuggestions.size).toString(),
                    strings.suspendedMosquesStat to data.mosques.count { it.statusEnum == VerificationStatus.SUSPENDED }.toString(),
                    strings.totalImamsStat to data.users.size.toString(),
                    strings.totalReportsStat to data.reports.count { it.status == "OPEN" }.toString()
                )
                AdminStatsGrid(
                    items = statsItems,
                    modifier = Modifier.padding(horizontal = horizontalPad, vertical = 8.dp)
                )

                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                            text = strings.searchMosquesPlaceholder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad)
                        .testTag("admin_search_input")
                )

                Spacer(Modifier.height(8.dp))
                val tabs = listOf(
                    strings.pendingApprovalsTab,
                    strings.allMosquesTab,
                    strings.usersAndAdminsTab,
                    strings.reportsTab,
                    strings.auditLogsTab
                )
                ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(title, maxLines = 1) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            items(pendingMosques, key = { "pm_${it.id}" }) { mosque ->
                                AdminMosqueCard(
                                    mosque = mosque,
                                    onApprove = { onUpdateMosqueStatus(mosque, VerificationStatus.VERIFIED, null) },
                                    onReject = { onUpdateMosqueStatus(mosque, VerificationStatus.REJECTED, "Needs clarification") },
                                    onSuspend = { onUpdateMosqueStatus(mosque, VerificationStatus.SUSPENDED, "Suspended by admin") },
                                    onReactivate = { onUpdateMosqueStatus(mosque, VerificationStatus.VERIFIED, null) },
                                    onDelete = { deleteCandidate = mosque }
                                )
                            }
                            items(pendingSuggestions, key = { "sg_${it.id}" }) { suggestion ->
                                AdminSuggestionCard(
                                    suggestion = suggestion,
                                    onApprove = { onReviewSuggestion(suggestion, true, "Verified by super-admin") },
                                    onReject = { onReviewSuggestion(suggestion, false, "Duplicate or invalid") }
                                )
                            }
                            if (data.hasMoreSuggestions || data.hasMoreMosques) {
                                item(key = "load_more_pending") {
                                    MasjidSecondaryButton(
                                        text = strings.loadMoreNearby,
                                        isLoading = uiState.isLoadingMore,
                                        onClick = {
                                            if (data.hasMoreSuggestions) onLoadMoreSuggestions()
                                            if (data.hasMoreMosques) onLoadMoreMosques()
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_load_more_pending")
                                    )
                                }
                            }
                        }
                        1 -> {
                            items(filteredMosques, key = { "am_${it.id}" }) { mosque ->
                                AdminMosqueCard(
                                    mosque = mosque,
                                    onApprove = { onUpdateMosqueStatus(mosque, VerificationStatus.VERIFIED, null) },
                                    onReject = { onUpdateMosqueStatus(mosque, VerificationStatus.REJECTED, "Rejected") },
                                    onSuspend = { onUpdateMosqueStatus(mosque, VerificationStatus.SUSPENDED, "Suspended") },
                                    onReactivate = { onUpdateMosqueStatus(mosque, VerificationStatus.VERIFIED, null) },
                                    onDelete = { deleteCandidate = mosque }
                                )
                            }
                            if (data.hasMoreMosques) {
                                item(key = "load_more_mosques") {
                                    MasjidSecondaryButton(
                                        text = strings.loadMoreNearby,
                                        isLoading = uiState.isLoadingMore,
                                        onClick = onLoadMoreMosques,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_load_more_mosques")
                                    )
                                }
                            }
                        }
                        2 -> {
                            items(data.users, key = { "usr_${it.uid}" }) { user ->
                                AdminUserCard(
                                    user = user,
                                    onOpenAssignDialog = { assignTargetUser = user },
                                    onToggleSuperAdmin = { grant -> onToggleSuperAdmin(user, grant) }
                                )
                            }
                            items(data.adminAssignments, key = { "asg_${it.id}" }) { asg ->
                                AdminAssignmentCard(
                                    assignment = asg,
                                    onRemove = { onRemoveAdmin(asg) }
                                )
                            }
                            if (data.hasMoreUsers || data.hasMoreAssignments) {
                                item(key = "load_more_users") {
                                    MasjidSecondaryButton(
                                        text = strings.loadMoreNearby,
                                        isLoading = uiState.isLoadingMore,
                                        onClick = onLoadMoreUsersAndAssignments,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_load_more_users")
                                    )
                                }
                            }
                        }
                        3 -> {
                            items(data.reports, key = { "rep_${it.id}" }) { report ->
                                AdminReportCard(
                                    report = report,
                                    onResolve = { onResolveReport(report, "RESOLVED", "Resolved by Super-Admin") },
                                    onReject = { onResolveReport(report, "REJECTED", "Not verified") }
                                )
                            }
                            if (data.hasMoreReports) {
                                item(key = "load_more_reports") {
                                    MasjidSecondaryButton(
                                        text = strings.loadMoreNearby,
                                        isLoading = uiState.isLoadingMore,
                                        onClick = onLoadMoreReports,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_load_more_reports")
                                    )
                                }
                            }
                        }
                        4 -> {
                            items(data.auditLogs, key = { "log_${it.id}" }) { log ->
                                AdminAuditLogCard(log = log)
                            }
                            if (data.hasMoreAuditLogs) {
                                item(key = "load_more_logs") {
                                    MasjidSecondaryButton(
                                        text = strings.loadMoreNearby,
                                        isLoading = uiState.isLoadingMore,
                                        onClick = onLoadMoreAuditLogs,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_load_more_logs")
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (deleteCandidate != null) {
        val m = deleteCandidate!!
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(strings.confirmDestructiveTitle) },
            text = { Text("${strings.confirmDestructiveBody}\n(${m.name})") },
            confirmButton = {
                MasjidDestructiveButton(
                    text = strings.deleteButton,
                    outlined = false,
                    onClick = {
                        deleteCandidate = null
                        onDeleteMosque(m)
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteCandidate = null },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text(strings.cancel) }
            }
        )
    }

    if (assignTargetUser != null) {
        val target = assignTargetUser!!
        AlertDialog(
            onDismissRequest = { assignTargetUser = null },
            title = { Text("${strings.assignAdminButton}: ${target.displayName}") },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(uiState.data.mosques, key = { it.id }) { mosque ->
                            MasjidSecondaryButton(
                                text = "${mosque.name} (${mosque.city})",
                                onClick = {
                                    assignTargetUser = null
                                    onAssignAdmin(mosque, target)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { assignTargetUser = null },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text(strings.close) }
            }
        )
    }
}
