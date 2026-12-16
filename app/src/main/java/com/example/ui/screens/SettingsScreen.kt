package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.UserPreferences
import com.example.data.remote.AuthenticatedSession
import com.example.domain.model.PrayerName
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.notifications.NotificationHelper
import com.example.ui.components.MasjidPrimaryButton
import com.example.ui.components.MasjidSecondaryButton
import com.example.ui.components.ResponsivePairLayout
import com.example.ui.components.rememberIsTightLayout
import com.example.ui.theme.ThemeMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    session: AuthenticatedSession?,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onNotificationToggle: (scheduleChange: Boolean?, nearby: Boolean?, jummah: Boolean?, jamaat: Boolean?) -> Unit,
    onDefaultOffsetChange: (Int) -> Unit,
    onPrayerOffsetChange: (PrayerName, Int) -> Unit,
    onOpenRegisterMosque: () -> Unit,
    onOpenImamDashboard: () -> Unit,
    onOpenSuperAdminDashboard: () -> Unit,
    onOpenAuth: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var hasNotifPermission by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }
    var customMinutesText by remember(preferences.defaultReminderOffsetMin) {
        mutableStateOf(preferences.defaultReminderOffsetMin.toString())
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isTight = rememberIsTightLayout(maxWidth)
        val horizontalPad = if (isTight) 12.dp else 16.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = horizontalPad, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = strings.navSettings,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )

            // Language Section
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.settingsLanguageTitle, style = MaterialTheme.typography.titleMedium)
                    }
                    ResponsivePairLayout(
                        first = { mod ->
                            FilterChip(
                                selected = preferences.language == AppLanguage.URDU,
                                onClick = { onLanguageChange(AppLanguage.URDU) },
                                label = { Text(AppLanguage.URDU.displayName) },
                                modifier = mod
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("lang_urdu_chip")
                            )
                        },
                        second = { mod ->
                            FilterChip(
                                selected = preferences.language == AppLanguage.ENGLISH,
                                onClick = { onLanguageChange(AppLanguage.ENGLISH) },
                                label = { Text(AppLanguage.ENGLISH.displayName) },
                                modifier = mod
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("lang_english_chip")
                            )
                        }
                    )
                }
            }

            // Theme Section
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.settingsThemeTitle, style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = preferences.themeMode == ThemeMode.SYSTEM,
                            onClick = { onThemeChange(ThemeMode.SYSTEM) },
                            label = { Text(strings.themeSystem) },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                        )
                        FilterChip(
                            selected = preferences.themeMode == ThemeMode.LIGHT,
                            onClick = { onThemeChange(ThemeMode.LIGHT) },
                            label = { Text(strings.themeLight) },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                        )
                        FilterChip(
                            selected = preferences.themeMode == ThemeMode.DARK,
                            onClick = { onThemeChange(ThemeMode.DARK) },
                            label = { Text(strings.themeDark) },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                        )
                    }
                }
            }

            // Notifications & Jamaat Reminders
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.settingsNotificationsTitle, style = MaterialTheme.typography.titleMedium)
                    }

                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(strings.notificationPermissionNotice, style = MaterialTheme.typography.bodySmall)
                                MasjidPrimaryButton(
                                    text = strings.enableNotificationsButton,
                                    onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("enable_notifications_button")
                                )
                            }
                        }
                    }

                    SettingSwitchRow(
                        label = strings.notifyJamaatReminders,
                        checked = preferences.jamaatRemindersEnabled,
                        onCheckedChange = { onNotificationToggle(null, null, null, it) },
                        testTag = "switch_jamaat_reminders"
                    )
                    SettingSwitchRow(
                        label = strings.notifyScheduleChanged,
                        checked = preferences.scheduleChangeAlerts,
                        onCheckedChange = { onNotificationToggle(it, null, null, null) },
                        testTag = "switch_schedule_alerts"
                    )
                    SettingSwitchRow(
                        label = strings.notifyNearbyMosques,
                        checked = preferences.nearbyMosqueAlerts,
                        onCheckedChange = { onNotificationToggle(null, it, null, null) },
                        testTag = "switch_nearby_alerts"
                    )
                    SettingSwitchRow(
                        label = strings.notifyJummahUpdates,
                        checked = preferences.jummahAlerts,
                        onCheckedChange = { onNotificationToggle(null, null, it, null) },
                        testTag = "switch_jummah_alerts"
                    )

                    HorizontalDivider()
                    Text(strings.reminderOffsetLabel, style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(5, 10, 15, 20, 30).forEach { min ->
                            FilterChip(
                                selected = preferences.defaultReminderOffsetMin == min,
                                onClick = { onDefaultOffsetChange(min) },
                                label = { Text("$min min") },
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                            )
                        }
                    }

                    if (isTight) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customMinutesText,
                                onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) customMinutesText = it },
                                label = { Text(strings.customMinutesLabel) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            MasjidSecondaryButton(
                                text = strings.applyLocation,
                                onClick = {
                                    val parsed = customMinutesText.toIntOrNull()
                                    if (parsed != null && parsed in 1..120) {
                                        onDefaultOffsetChange(parsed)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customMinutesText,
                                onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) customMinutesText = it },
                                label = { Text(strings.customMinutesLabel) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            MasjidSecondaryButton(
                                text = strings.applyLocation,
                                onClick = {
                                    val parsed = customMinutesText.toIntOrNull()
                                    if (parsed != null && parsed in 1..120) {
                                        onDefaultOffsetChange(parsed)
                                    }
                                }
                            )
                        }
                    }

                    Text(strings.perPrayerOffsetsTitle, style = MaterialTheme.typography.labelLarge)
                    PrayerName.entries.forEach { prayer ->
                        val current = preferences.offsetFor(prayer)
                        if (isTight) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(prayer.label(strings), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(5, 10, 15, 20).forEach { min ->
                                        FilterChip(
                                            selected = current == min,
                                            onClick = { onPrayerOffsetChange(prayer, min) },
                                            label = { Text("${min}m") },
                                            modifier = Modifier.defaultMinSize(minHeight = 42.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = prayer.label(strings),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(5, 10, 15, 20).forEach { min ->
                                        FilterChip(
                                            selected = current == min,
                                            onClick = { onPrayerOffsetChange(prayer, min) },
                                            label = { Text("${min}m") },
                                            modifier = Modifier.defaultMinSize(minHeight = 42.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Battery Optimization Guidance
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.BatteryAlert, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Text(strings.batteryOptimizationTitle, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(strings.batteryOptimizationBody, style = MaterialTheme.typography.bodySmall)
                    MasjidSecondaryButton(
                        text = strings.openBatterySettings,
                        onClick = { NotificationHelper.openBatteryOptimizationSettings(context) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Role Portals & Registration
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.rolePortalsTitle, style = MaterialTheme.typography.titleMedium)

                    if (session != null) {
                        Text(
                            text = "${session.profile?.displayName ?: session.user.displayName ?: ""} (${session.effectiveRole.name})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    MasjidSecondaryButton(
                        text = strings.suggestAMosqueCta,
                        onClick = onOpenRegisterMosque,
                        icon = Icons.Filled.AddBusiness,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_register_mosque_button")
                    )

                    MasjidPrimaryButton(
                        text = strings.openImamPortal,
                        onClick = onOpenImamDashboard,
                        icon = Icons.Filled.Mosque,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_imam_portal_button")
                    )

                    if (session?.isSuperAdmin == true) {
                        MasjidPrimaryButton(
                            text = strings.openSuperAdminPortal,
                            onClick = onOpenSuperAdminDashboard,
                            icon = Icons.Filled.AdminPanelSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_super_admin_portal_button")
                        )
                    }

                    if (session == null) {
                        MasjidSecondaryButton(
                            text = strings.signInWithGoogle,
                            onClick = onOpenAuth,
                            icon = Icons.Filled.AccountCircle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_sign_in_button")
                        )
                    } else {
                        MasjidSecondaryButton(
                            text = strings.signOut,
                            onClick = onSignOut,
                            icon = Icons.AutoMirrored.Filled.Logout,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_sign_out_button")
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
        )
    }
}
