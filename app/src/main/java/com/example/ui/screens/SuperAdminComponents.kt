package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AdminAuditLog
import com.example.domain.model.Mosque
import com.example.domain.model.MosqueAdminAssignment
import com.example.domain.model.MosqueReport
import com.example.domain.model.MosqueSuggestion
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.domain.model.VerificationStatus
import com.example.i18n.LocalAppStrings
import com.example.ui.components.MasjidDestructiveButton
import com.example.ui.components.MasjidPrimaryButton
import com.example.ui.components.MasjidSecondaryButton
import com.example.ui.components.ResponsivePairLayout
import com.example.ui.components.VerificationBadge
import com.example.ui.components.rememberIsTightLayout
import com.example.util.MosqueTimeUtils

@Composable
internal fun AdminStatsGrid(
    items: List<Pair<String, String>>,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 600.dp) 3 else 2
        val rows = items.chunked(columns)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { (label, value) ->
                        StatChip(
                            label = label,
                            value = value,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun AdminMosqueCard(
    mosque: Mosque,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onSuspend: () -> Unit,
    onReactivate: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mosque.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${mosque.city}, ${mosque.country} • ${mosque.imamName}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                VerificationBadge(status = mosque.statusEnum)
            }

            when (mosque.statusEnum) {
                VerificationStatus.PENDING -> {
                    ResponsivePairLayout(
                        first = { mod ->
                            MasjidPrimaryButton(
                                text = strings.approveButton,
                                onClick = onApprove,
                                modifier = mod
                            )
                        },
                        second = { mod ->
                            MasjidSecondaryButton(
                                text = strings.rejectButton,
                                onClick = onReject,
                                modifier = mod
                            )
                        }
                    )
                    MasjidDestructiveButton(
                        text = strings.deleteButton,
                        onClick = onDelete,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                VerificationStatus.VERIFIED -> {
                    ResponsivePairLayout(
                        first = { mod ->
                            MasjidSecondaryButton(
                                text = strings.suspendButton,
                                onClick = onSuspend,
                                modifier = mod
                            )
                        },
                        second = { mod ->
                            MasjidDestructiveButton(
                                text = strings.deleteButton,
                                onClick = onDelete,
                                modifier = mod
                            )
                        }
                    )
                }
                VerificationStatus.SUSPENDED, VerificationStatus.REJECTED -> {
                    ResponsivePairLayout(
                        first = { mod ->
                            MasjidPrimaryButton(
                                text = strings.reactivateButton,
                                onClick = onReactivate,
                                modifier = mod
                            )
                        },
                        second = { mod ->
                            MasjidDestructiveButton(
                                text = strings.deleteButton,
                                onClick = onDelete,
                                modifier = mod
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun AdminSuggestionCard(
    suggestion: MosqueSuggestion,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val strings = LocalAppStrings.current
    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "${strings.visitorSuggestionTab}: ${suggestion.name}",
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${suggestion.city}, ${suggestion.country} — ${suggestion.address}",
                style = MaterialTheme.typography.bodySmall
            )
            ResponsivePairLayout(
                first = { mod ->
                    MasjidPrimaryButton(
                        text = strings.approveButton,
                        onClick = onApprove,
                        modifier = mod
                    )
                },
                second = { mod ->
                    MasjidSecondaryButton(
                        text = strings.rejectButton,
                        onClick = onReject,
                        modifier = mod
                    )
                }
            )
        }
    }
}

@Composable
internal fun AdminUserCard(
    user: UserProfile,
    onOpenAssignDialog: () -> Unit,
    onToggleSuperAdmin: (Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = user.displayName,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = user.role,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (!user.email.isNullOrBlank()) {
                Text(
                    text = user.email,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ResponsivePairLayout(
                first = { mod ->
                    MasjidSecondaryButton(
                        text = strings.assignAdminButton,
                        onClick = onOpenAssignDialog,
                        modifier = mod
                    )
                },
                second = { mod ->
                    if (user.roleEnum != UserRole.SUPER_ADMIN) {
                        MasjidPrimaryButton(
                            text = strings.grantSuperAdminButton,
                            onClick = { onToggleSuperAdmin(true) },
                            modifier = mod
                        )
                    } else {
                        MasjidDestructiveButton(
                            text = strings.revokeAccessButton,
                            onClick = { onToggleSuperAdmin(false) },
                            modifier = mod
                        )
                    }
                }
            )
        }
    }
}

@Composable
internal fun AdminAssignmentCard(
    assignment: MosqueAdminAssignment,
    onRemove: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.padding(12.dp)) {
            val isTight = rememberIsTightLayout(maxWidth)
            if (isTight) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${assignment.userDisplayName} → ${assignment.mosqueName}", fontWeight = FontWeight.SemiBold)
                    Text(assignment.permissions.joinToString(", "), style = MaterialTheme.typography.labelSmall)
                    MasjidDestructiveButton(
                        text = strings.revokeAccessButton,
                        onClick = onRemove,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${assignment.userDisplayName} → ${assignment.mosqueName}", fontWeight = FontWeight.SemiBold)
                        Text(assignment.permissions.joinToString(", "), style = MaterialTheme.typography.labelSmall)
                    }
                    MasjidDestructiveButton(
                        text = strings.revokeAccessButton,
                        onClick = onRemove
                    )
                }
            }
        }
    }
}

@Composable
internal fun AdminReportCard(
    report: MosqueReport,
    onResolve: () -> Unit,
    onReject: () -> Unit
) {
    val strings = LocalAppStrings.current
    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                ResponsivePairLayout(
                    first = { mod ->
                        MasjidPrimaryButton(
                            text = strings.resolveButton,
                            onClick = onResolve,
                            modifier = mod
                        )
                    },
                    second = { mod ->
                        MasjidSecondaryButton(
                            text = strings.rejectButton,
                            onClick = onReject,
                            modifier = mod
                        )
                    }
                )
            }
        }
    }
}

@Composable
internal fun AdminAuditLogCard(log: AdminAuditLog) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${log.action} (${log.targetType})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            Text(log.details, style = MaterialTheme.typography.bodySmall)
            Text(
                "${log.actorEmail} • ${MosqueTimeUtils.formatTimestamp(log.createdAt?.toDate()?.time)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
