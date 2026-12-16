package com.example.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.EidSession
import com.example.domain.model.JummahSession
import com.example.domain.model.Mosque
import com.example.domain.model.PrayerName
import com.example.domain.model.PrayerSchedule
import com.example.domain.model.PrayerTimePair
import com.example.domain.model.ScheduleType
import com.example.i18n.LocalAppStrings
import com.example.ui.components.MasjidPrimaryButton
import com.example.ui.components.MasjidSecondaryButton
import com.example.ui.components.ResponsivePairLayout
import com.example.ui.components.rememberIsTightLayout
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.MosqueTimeUtils
import java.util.Locale

@Composable
fun TimePickerButtonRow(
    label: String,
    timeHhMm: String,
    onTimePicked: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mins = MosqueTimeUtils.parseHhMmToMinutes(timeHhMm) ?: (12 * 60)
    OutlinedButton(
        onClick = {
            TimePickerDialog(
                context,
                { _, h, m ->
                    onTimePicked(String.format(Locale.US, "%02d:%02d", h, m))
                },
                mins / 60,
                mins % 60,
                false
            ).show()
        },
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.AccessTime,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "$label: ${MosqueTimeUtils.formatHhMmDisplay(timeHhMm)}",
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleEditorSection(
    mosque: Mosque,
    existingSchedules: List<PrayerSchedule>,
    isSaving: Boolean,
    onPublish: (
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
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val today = MosqueTimeUtils.todayDateInTimezone(mosque.timezone)
    val initialSchedule = existingSchedules.firstOrNull()

    var editingScheduleId by remember(initialSchedule?.id) { mutableStateOf(initialSchedule?.id) }
    var baseVersion by remember(initialSchedule?.id) { mutableStateOf(initialSchedule?.version ?: 0L) }
    var scheduleType by remember(initialSchedule?.id) {
        mutableStateOf(initialSchedule?.scheduleTypeEnum ?: ScheduleType.DAILY)
    }
    var label by remember(initialSchedule?.id) {
        mutableStateOf(initialSchedule?.label?.ifBlank { "Daily Timetable" } ?: "Daily Timetable")
    }
    var startDate by remember(initialSchedule?.id) {
        mutableStateOf(initialSchedule?.effectiveStartDate?.ifBlank { today } ?: today)
    }
    var endDate by remember(initialSchedule?.id) {
        mutableStateOf(initialSchedule?.effectiveEndDate?.ifBlank { today } ?: today)
    }
    var sunriseTime by remember(initialSchedule?.id) {
        mutableStateOf(initialSchedule?.sunriseTime?.ifBlank { "05:30" } ?: "05:30")
    }

    val dailyMap = remember(initialSchedule?.id) {
        mutableStateMapOf(
            "fajr" to (initialSchedule?.dailyPrayerTimes?.get("fajr") ?: PrayerTimePair("04:45", "05:15")),
            "dhuhr" to (initialSchedule?.dailyPrayerTimes?.get("dhuhr") ?: PrayerTimePair("12:30", "13:15")),
            "asr" to (initialSchedule?.dailyPrayerTimes?.get("asr") ?: PrayerTimePair("16:15", "16:45")),
            "maghrib" to (initialSchedule?.dailyPrayerTimes?.get("maghrib") ?: PrayerTimePair("18:45", "18:50")),
            "isha" to (initialSchedule?.dailyPrayerTimes?.get("isha") ?: PrayerTimePair("20:10", "20:30"))
        )
    }

    var selectedDayOfMonth by remember { mutableStateOf("01") }
    val monthlyOverrides = remember(initialSchedule?.id) {
        mutableStateMapOf<String, Map<String, PrayerTimePair>>().apply {
            initialSchedule?.monthlyOverrides?.forEach { (k, v) -> put(k, v) }
        }
    }

    var jummahList by remember(initialSchedule?.id) {
        mutableStateOf(
            initialSchedule?.jummahSessions?.ifEmpty {
                listOf(JummahSession("Jummah 1", "12:30", "13:00", "13:30", ""))
            } ?: listOf(JummahSession("Jummah 1", "12:30", "13:00", "13:30", ""))
        )
    }
    var eidList by remember(initialSchedule?.id) {
        mutableStateOf(initialSchedule?.eidSessions ?: emptyList())
    }

    var showCopyDialog by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var showConfirmPublish by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isTight = rememberIsTightLayout(maxWidth)

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (isTight) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.editPrayerTimes, style = MaterialTheme.typography.titleLarge)
                    MasjidSecondaryButton(
                        text = strings.copyPreviousSchedule,
                        icon = Icons.Filled.ContentCopy,
                        onClick = { showCopyDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("copy_previous_schedule_button")
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.editPrayerTimes,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    MasjidSecondaryButton(
                        text = strings.copyPreviousSchedule,
                        icon = Icons.Filled.ContentCopy,
                        onClick = { showCopyDialog = true },
                        modifier = Modifier.testTag("copy_previous_schedule_button")
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ScheduleType.entries.forEach { type ->
                    val typeLabel = when (type) {
                        ScheduleType.DAILY -> strings.scheduleTypeDaily
                        ScheduleType.MONTHLY -> strings.scheduleTypeMonthly
                        ScheduleType.SEASONAL -> strings.scheduleTypeSeasonal
                        ScheduleType.CUSTOM_RANGE -> strings.scheduleTypeCustom
                    }
                    FilterChip(
                        selected = scheduleType == type,
                        onClick = { scheduleType = type },
                        label = { Text(typeLabel) },
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    )
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it; validationError = null },
                label = { Text(strings.scheduleLabelField) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            ResponsivePairLayout(
                first = { m ->
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = { startDate = it; validationError = null },
                        label = { Text(strings.startDateField) },
                        singleLine = true,
                        modifier = m
                    )
                },
                second = { m ->
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it; validationError = null },
                        label = { Text(strings.endDateField) },
                        singleLine = true,
                        modifier = m
                    )
                }
            )

            if (scheduleType == ScheduleType.MONTHLY) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.monthlyTimetable, style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = selectedDayOfMonth,
                            onValueChange = {
                                if (it.length <= 2 && it.all(Char::isDigit)) selectedDayOfMonth = it
                            },
                            label = { Text(strings.dayOfMonthField) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        MasjidSecondaryButton(
                            text = "${strings.saveChanges} ($selectedDayOfMonth)",
                            onClick = {
                                val padded = selectedDayOfMonth.padStart(2, '0')
                                monthlyOverrides[padded] = dailyMap.toMap()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (monthlyOverrides.isNotEmpty()) {
                            Text(
                                text = "Overrides: ${monthlyOverrides.keys.sorted().joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            // Daily 5 Prayers Azan + Jamaat Time Pickers (paired >=360dp, stacked <360dp)
            PrayerName.entries.forEach { prayer ->
                val current = dailyMap[prayer.key] ?: PrayerTimePair("05:00", "05:15")
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(prayer.label(strings), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        ResponsivePairLayout(
                            spacing = 8.dp,
                            first = { m ->
                                TimePickerButtonRow(
                                    label = strings.azanColumn,
                                    timeHhMm = current.azan,
                                    onTimePicked = { newAzan ->
                                        dailyMap[prayer.key] = current.copy(azan = newAzan)
                                    },
                                    modifier = m.testTag("picker_${prayer.key}_azan")
                                )
                            },
                            second = { m ->
                                TimePickerButtonRow(
                                    label = strings.jamaatColumn,
                                    timeHhMm = current.jamaat,
                                    onTimePicked = { newJamaat ->
                                        dailyMap[prayer.key] = current.copy(jamaat = newJamaat)
                                    },
                                    modifier = m.testTag("picker_${prayer.key}_jamaat")
                                )
                            }
                        )
                    }
                }
            }

            // Sunrise informational picker
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(strings.sunriseNotAPrayerNote, style = MaterialTheme.typography.labelSmall)
                    TimePickerButtonRow(
                        label = strings.sunriseInfoLabel,
                        timeHhMm = sunriseTime,
                        onTimePicked = { sunriseTime = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Jummah Sessions (paired Azan+Khutbah >=360dp, full-width Jamaat; never 3 cramped buttons)
            HorizontalDivider()
            if (isTight) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.jummahTimingsTitle, style = MaterialTheme.typography.titleMedium)
                    MasjidSecondaryButton(
                        text = strings.addJummahSession,
                        icon = Icons.Filled.Add,
                        onClick = {
                            jummahList = jummahList + JummahSession(
                                sessionName = "Jummah ${jummahList.size + 1}",
                                azanTime = "13:00",
                                khutbahTime = "13:15",
                                jamaatTime = "13:45"
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.jummahTimingsTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    MasjidSecondaryButton(
                        text = strings.addJummahSession,
                        icon = Icons.Filled.Add,
                        onClick = {
                            jummahList = jummahList + JummahSession(
                                sessionName = "Jummah ${jummahList.size + 1}",
                                azanTime = "13:00",
                                khutbahTime = "13:15",
                                jamaatTime = "13:45"
                            )
                        }
                    )
                }
            }

            jummahList.forEachIndexed { idx, session ->
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = session.sessionName,
                                onValueChange = { newName ->
                                    jummahList = jummahList.toMutableList().also { it[idx] = session.copy(sessionName = newName) }
                                },
                                label = { Text(strings.scheduleLabelField) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { jummahList = jummahList.toMutableList().also { it.removeAt(idx) } },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = strings.deleteButton, tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        ResponsivePairLayout(
                            spacing = 8.dp,
                            first = { m ->
                                TimePickerButtonRow(
                                    label = strings.azanColumn,
                                    timeHhMm = session.azanTime,
                                    onTimePicked = { t ->
                                        jummahList = jummahList.toMutableList().also { it[idx] = session.copy(azanTime = t) }
                                    },
                                    modifier = m
                                )
                            },
                            second = { m ->
                                TimePickerButtonRow(
                                    label = strings.khutbahLabel,
                                    timeHhMm = session.khutbahTime,
                                    onTimePicked = { t ->
                                        jummahList = jummahList.toMutableList().also { it[idx] = session.copy(khutbahTime = t) }
                                    },
                                    modifier = m
                                )
                            }
                        )
                        TimePickerButtonRow(
                            label = strings.jamaatColumn,
                            timeHhMm = session.jamaatTime,
                            onTimePicked = { t ->
                                jummahList = jummahList.toMutableList().also { it[idx] = session.copy(jamaatTime = t) }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Eid Sessions
            HorizontalDivider()
            if (isTight) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.eidTimingsTitle, style = MaterialTheme.typography.titleMedium)
                    MasjidSecondaryButton(
                        text = strings.addEidSession,
                        icon = Icons.Filled.Add,
                        onClick = { eidList = eidList + EidSession("Eid ul-Fitr", today, "07:30", "") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.eidTimingsTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    MasjidSecondaryButton(
                        text = strings.addEidSession,
                        icon = Icons.Filled.Add,
                        onClick = { eidList = eidList + EidSession("Eid ul-Fitr", today, "07:30", "") }
                    )
                }
            }

            eidList.forEachIndexed { idx, eid ->
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = eid.eidType,
                                onValueChange = { v -> eidList = eidList.toMutableList().also { it[idx] = eid.copy(eidType = v) } },
                                label = { Text(strings.eidTypeLabel) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { eidList = eidList.toMutableList().also { it.removeAt(idx) } },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = strings.deleteButton, tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        ResponsivePairLayout(
                            spacing = 8.dp,
                            first = { m ->
                                OutlinedTextField(
                                    value = eid.date,
                                    onValueChange = { v -> eidList = eidList.toMutableList().also { it[idx] = eid.copy(date = v) } },
                                    label = { Text(strings.dateLabel) },
                                    singleLine = true,
                                    modifier = m
                                )
                            },
                            second = { m ->
                                TimePickerButtonRow(
                                    label = strings.timeLabel,
                                    timeHhMm = eid.time,
                                    onTimePicked = { t -> eidList = eidList.toMutableList().also { it[idx] = eid.copy(time = t) } },
                                    modifier = m
                                )
                            }
                        )
                    }
                }
            }

            if (validationError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        validationError!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Bottom Preview + Publish actions: stacked <360dp, paired >=360dp
            ResponsivePairLayout(
                first = { m ->
                    MasjidSecondaryButton(
                        text = strings.previewSchedule,
                        icon = Icons.Filled.Visibility,
                        onClick = { showPreviewDialog = true },
                        modifier = m.testTag("preview_schedule_button")
                    )
                },
                second = { m ->
                    MasjidPrimaryButton(
                        text = if (isSaving) strings.loading else strings.publishSchedule,
                        isLoading = isSaving,
                        onClick = {
                            if (label.isBlank() || !MosqueTimeUtils.isValidIsoDate(startDate) || !MosqueTimeUtils.isValidIsoDate(endDate)) {
                                validationError = strings.validationRequiredError
                                return@MasjidPrimaryButton
                            }
                            showConfirmPublish = true
                        },
                        modifier = m.testTag("publish_schedule_button")
                    )
                }
            )
        }
    }

    if (showCopyDialog) {
        AlertDialog(
            onDismissRequest = { showCopyDialog = false },
            title = { Text(strings.copyPreviousSchedule) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (existingSchedules.isEmpty()) {
                        Text(strings.noMosquesFoundTitle)
                    } else {
                        existingSchedules.forEach { prev ->
                            MasjidSecondaryButton(
                                text = "${prev.label} (${prev.scheduleType})",
                                onClick = {
                                    scheduleType = prev.scheduleTypeEnum
                                    label = "${prev.label} (Copy)"
                                    sunriseTime = prev.sunriseTime.ifBlank { sunriseTime }
                                    prev.dailyPrayerTimes.forEach { (k, v) -> dailyMap[k] = v }
                                    jummahList = prev.jummahSessions
                                    eidList = prev.eidSessions
                                    editingScheduleId = null
                                    baseVersion = 0L
                                    showCopyDialog = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showCopyDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text(strings.close) }
            }
        )
    }

    if (showPreviewDialog) {
        AlertDialog(
            onDismissRequest = { showPreviewDialog = false },
            title = { Text("${strings.previewSchedule}: $label") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("${strings.effectiveDatesLabel}: $startDate → $endDate", style = MaterialTheme.typography.labelMedium)
                    PrayerName.entries.forEach { prayer ->
                        val pair = dailyMap[prayer.key] ?: PrayerTimePair()
                        Text(
                            "${prayer.label(strings)} — ${strings.azanColumn}: ${MosqueTimeUtils.formatHhMmDisplay(pair.azan)}, ${strings.jamaatColumn}: ${MosqueTimeUtils.formatHhMmDisplay(pair.jamaat)}",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text("${strings.sunriseInfoLabel}: ${MosqueTimeUtils.formatHhMmDisplay(sunriseTime)}")
                }
            },
            confirmButton = {
                MasjidPrimaryButton(
                    text = strings.publishSchedule,
                    onClick = {
                        showPreviewDialog = false
                        showConfirmPublish = true
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showPreviewDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text(strings.close) }
            }
        )
    }

    if (showConfirmPublish) {
        AlertDialog(
            onDismissRequest = { showConfirmPublish = false },
            title = { Text(strings.confirmPublishTitle) },
            text = { Text(strings.confirmPublishMessage) },
            confirmButton = {
                MasjidPrimaryButton(
                    text = strings.confirm,
                    onClick = {
                        showConfirmPublish = false
                        onPublish(
                            editingScheduleId,
                            scheduleType,
                            label.trim(),
                            startDate.trim(),
                            endDate.trim(),
                            dailyMap.toMap(),
                            monthlyOverrides.toMap(),
                            sunriseTime,
                            jummahList,
                            eidList,
                            initialSchedule?.label ?: "New schedule",
                            baseVersion
                        )
                    },
                    modifier = Modifier.testTag("confirm_publish_button")
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmPublish = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
fun ImamMosqueInfoEditor(
    mosque: Mosque,
    isSaving: Boolean,
    onSaveInfo: (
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
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    var name by remember(mosque.id) { mutableStateOf(mosque.name) }
    var country by remember(mosque.id) { mutableStateOf(mosque.country) }
    var province by remember(mosque.id) { mutableStateOf(mosque.province) }
    var city by remember(mosque.id) { mutableStateOf(mosque.city) }
    var locality by remember(mosque.id) { mutableStateOf(mosque.locality) }
    var address by remember(mosque.id) { mutableStateOf(mosque.address) }
    var imamName by remember(mosque.id) { mutableStateOf(mosque.imamName) }
    var contact by remember(mosque.id) { mutableStateOf(mosque.publicContactNumber.orEmpty()) }
    var info by remember(mosque.id) { mutableStateOf(mosque.additionalInfo.orEmpty()) }
    var timezone by remember(mosque.id) { mutableStateOf(mosque.timezone) }
    var latText by remember(mosque.id) { mutableStateOf(mosque.latitude.toString()) }
    var lngText by remember(mosque.id) { mutableStateOf(mosque.longitude.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.imePadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(strings.updateMosqueInfo, style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.mosqueNameLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())

        ResponsivePairLayout(
            first = { m -> OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text(strings.countryLabel) }, singleLine = true, modifier = m) },
            second = { m -> OutlinedTextField(value = province, onValueChange = { province = it }, label = { Text(strings.provinceStateLabel) }, singleLine = true, modifier = m) }
        )

        ResponsivePairLayout(
            first = { m -> OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text(strings.cityLabel) }, singleLine = true, modifier = m) },
            second = { m -> OutlinedTextField(value = locality, onValueChange = { locality = it }, label = { Text(strings.townVillageLabel) }, singleLine = true, modifier = m) }
        )

        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(strings.completeAddressLabel) }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = imamName, onValueChange = { imamName = it }, label = { Text(strings.imamNameLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())

        ResponsivePairLayout(
            first = { m ->
                OutlinedTextField(
                    value = contact,
                    onValueChange = { contact = it },
                    label = { Text(strings.contactNumberOptionalLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = m
                )
            },
            second = { m ->
                OutlinedTextField(value = timezone, onValueChange = { timezone = it }, label = { Text(strings.timezoneLabel) }, singleLine = true, modifier = m)
            }
        )

        ResponsivePairLayout(
            first = { m ->
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it },
                    label = { Text(strings.latitudeLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = m
                )
            },
            second = { m ->
                OutlinedTextField(
                    value = lngText,
                    onValueChange = { lngText = it },
                    label = { Text(strings.longitudeLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = m
                )
            }
        )

        OutlinedTextField(value = info, onValueChange = { info = it }, label = { Text(strings.additionalInfoLabel) }, minLines = 2, modifier = Modifier.fillMaxWidth())
        if (error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        MasjidPrimaryButton(
            text = if (isSaving) strings.loading else strings.saveChanges,
            isLoading = isSaving,
            onClick = {
                val lat = latText.toDoubleOrNull()
                val lng = lngText.toDoubleOrNull()
                if (name.isBlank() || city.isBlank() || address.isBlank() || lat == null || lng == null) {
                    error = strings.validationRequiredError
                } else {
                    onSaveInfo(
                        name.trim(),
                        country.trim(),
                        mosque.countryCode.ifBlank { "XX" },
                        province.trim(),
                        city.trim(),
                        locality.trim(),
                        address.trim(),
                        lat,
                        lng,
                        imamName.trim(),
                        contact.trim().takeIf { it.isNotBlank() },
                        info.trim().takeIf { it.isNotBlank() },
                        timezone.trim()
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("save_mosque_info_button")
        )
    }
}
