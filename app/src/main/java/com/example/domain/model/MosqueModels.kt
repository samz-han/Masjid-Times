package com.example.domain.model

import androidx.annotation.Keep
import com.example.i18n.AppStrings
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VerificationStatus {
    PENDING, VERIFIED, REJECTED, SUSPENDED;

    companion object {
        fun fromRaw(raw: String?): VerificationStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class MosqueBadgeType {
    APP_VERIFIED,
    PENDING_VERIFICATION,
    FOUND_ON_GOOGLE_MAPS,
    REJECTED,
    SUSPENDED
}

enum class ScheduleType {
    DAILY, MONTHLY, SEASONAL, CUSTOM_RANGE;

    companion object {
        fun fromRaw(raw: String?): ScheduleType =
            entries.firstOrNull { it.name == raw } ?: DAILY
    }
}

enum class PrayerName(val key: String) {
    FAJR("fajr"),
    DHUHR("dhuhr"),
    ASR("asr"),
    MAGHRIB("maghrib"),
    ISHA("isha");

    fun label(strings: AppStrings): String = when (this) {
        FAJR -> strings.fajr
        DHUHR -> strings.dhuhr
        ASR -> strings.asr
        MAGHRIB -> strings.maghrib
        ISHA -> strings.isha
    }
}

enum class ReportType {
    INCORRECT_TIME, INCORRECT_LOCATION, INCORRECT_CONTACT, DUPLICATE, FAKE, OTHER;

    companion object {
        fun fromRaw(raw: String?): ReportType =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }

    fun label(strings: AppStrings): String = when (this) {
        INCORRECT_TIME -> strings.reportTypeTime
        INCORRECT_LOCATION -> strings.reportTypeLocation
        INCORRECT_CONTACT -> strings.reportTypeContact
        DUPLICATE -> strings.reportTypeDuplicate
        FAKE -> strings.reportTypeFake
        OTHER -> strings.reportTypeOther
    }
}

enum class UserRole {
    VISITOR, IMAM, MOSQUE_ADMIN, SUPER_ADMIN;

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: VISITOR
    }
}

@Keep
@IgnoreExtraProperties
data class PrayerTimePair(
    val azan: String = "",
    val jamaat: String = ""
)

@Keep
@IgnoreExtraProperties
data class JummahSession(
    val sessionName: String = "",
    val azanTime: String = "",
    val khutbahTime: String = "",
    val jamaatTime: String = "",
    val notes: String = ""
)

@Keep
@IgnoreExtraProperties
data class EidSession(
    val eidType: String = "",
    val date: String = "",
    val time: String = "",
    val notes: String = ""
)

@Keep
@IgnoreExtraProperties
data class Mosque(
    @DocumentId val id: String = "",
    val name: String = "",
    val country: String = "",
    val countryCode: String = "",
    val province: String = "",
    val city: String = "",
    val locality: String = "",
    val address: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val geohash: String = "",
    val imamName: String = "",
    val publicContactNumber: String? = null,
    val imageUrl: String? = null,
    val additionalInfo: String? = null,
    val verificationStatus: String = VerificationStatus.PENDING.name,
    val rejectionReason: String? = null,
    val verifiedByUid: String? = null,
    val ownerUid: String = "",
    val adminUids: List<String> = emptyList(),
    val timezone: String = "UTC",
    val googlePlaceId: String? = null,
    val nameLower: String? = null,
    val cityLower: String? = null,
    @get:Exclude @set:Exclude var isGooglePlaceResult: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val lastScheduleUpdatedAt: Timestamp? = null
) {
    val statusEnum: VerificationStatus
        get() = VerificationStatus.fromRaw(verificationStatus)

    val badgeType: MosqueBadgeType
        get() = if (isGooglePlaceResult) {
            MosqueBadgeType.FOUND_ON_GOOGLE_MAPS
        } else {
            when (statusEnum) {
                VerificationStatus.VERIFIED -> MosqueBadgeType.APP_VERIFIED
                VerificationStatus.PENDING -> MosqueBadgeType.PENDING_VERIFICATION
                VerificationStatus.REJECTED -> MosqueBadgeType.REJECTED
                VerificationStatus.SUSPENDED -> MosqueBadgeType.SUSPENDED
            }
        }

    val createdAtMillis: Long
        get() = createdAt?.toDate()?.time ?: 0L

    val updatedAtMillis: Long
        get() = updatedAt?.toDate()?.time ?: 0L

    val lastScheduleUpdatedAtMillis: Long
        get() = lastScheduleUpdatedAt?.toDate()?.time ?: updatedAtMillis
}

@Keep
@IgnoreExtraProperties
data class PrayerSchedule(
    @DocumentId val id: String = "",
    val mosqueId: String = "",
    val ownerUid: String = "",
    val adminUids: List<String> = emptyList(),
    val publicVisible: Boolean = true,
    val scheduleType: String = ScheduleType.DAILY.name,
    val label: String = "",
    val effectiveStartDate: String = "",
    val effectiveEndDate: String = "",
    val timezone: String = "UTC",
    val dailyPrayerTimes: Map<String, PrayerTimePair> = emptyMap(),
    val monthlyOverrides: Map<String, Map<String, PrayerTimePair>> = emptyMap(),
    val sunriseTime: String = "",
    val jummahSessions: List<JummahSession> = emptyList(),
    val eidSessions: List<EidSession> = emptyList(),
    val createdByUid: String = "",
    val version: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val scheduleTypeEnum: ScheduleType
        get() = ScheduleType.fromRaw(scheduleType)

    val updatedAtMillis: Long
        get() = updatedAt?.toDate()?.time ?: createdAt?.toDate()?.time ?: 0L
}

@Keep
@IgnoreExtraProperties
data class MosqueSuggestion(
    @DocumentId val id: String = "",
    val name: String = "",
    val country: String = "",
    val countryCode: String? = null,
    val province: String? = null,
    val city: String = "",
    val locality: String? = null,
    val address: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val geohash: String = "",
    val imamName: String? = null,
    val publicContactNumber: String? = null,
    val additionalInfo: String? = null,
    val timezone: String? = null,
    val status: String = "PENDING",
    val submittedByUid: String? = null,
    val reviewedByUid: String? = null,
    val reviewNotes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MosqueReport(
    @DocumentId val id: String = "",
    val mosqueId: String = "",
    val mosqueName: String = "",
    val mosqueOwnerUid: String = "",
    val reportType: String = ReportType.OTHER.name,
    val description: String = "",
    val reporterUid: String? = null,
    val status: String = "OPEN",
    val reviewedByUid: String? = null,
    val resolution: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MosqueAdminAssignment(
    @DocumentId val id: String = "",
    val mosqueId: String = "",
    val mosqueName: String = "",
    val mosqueOwnerUid: String = "",
    val userUid: String = "",
    val userDisplayName: String = "",
    val assignedByUid: String = "",
    val permissions: List<String> = listOf("EDIT_SCHEDULE", "VIEW_REPORTS"),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScheduleHistoryEntry(
    @DocumentId val id: String = "",
    val mosqueId: String = "",
    val scheduleId: String = "",
    val ownerUid: String = "",
    val adminUids: List<String> = emptyList(),
    val previousSummary: String = "",
    val newSummary: String = "",
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val email: String? = null,
    val phoneNumber: String? = null,
    val role: String = UserRole.IMAM.name,
    val preferredLanguage: String = "ur",
    val accountStatus: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val roleEnum: UserRole
        get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class AdminAuditLog(
    @DocumentId val id: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class ResolvedDailySchedule(
    val scheduleId: String,
    val scheduleType: ScheduleType,
    val label: String,
    val effectiveStartDate: String,
    val effectiveEndDate: String,
    val timezone: String,
    val fajr: PrayerTimePair,
    val dhuhr: PrayerTimePair,
    val asr: PrayerTimePair,
    val maghrib: PrayerTimePair,
    val isha: PrayerTimePair,
    val sunriseTime: String,
    val jummahSessions: List<JummahSession>,
    val eidSessions: List<EidSession>,
    val updatedAtMillis: Long
) {
    fun pairFor(prayer: PrayerName): PrayerTimePair = when (prayer) {
        PrayerName.FAJR -> fajr
        PrayerName.DHUHR -> dhuhr
        PrayerName.ASR -> asr
        PrayerName.MAGHRIB -> maghrib
        PrayerName.ISHA -> isha
    }
}

data class NextPrayerInfo(
    val prayer: PrayerName,
    val jamaatTime: String,
    val minutesRemaining: Int,
    val isTomorrow: Boolean
)

data class MosqueWithSchedule(
    val mosque: Mosque,
    val resolvedSchedule: ResolvedDailySchedule?,
    val nextPrayer: NextPrayerInfo?,
    val distanceKm: Double?,
    val isFavourite: Boolean,
    val notificationsEnabled: Boolean,
    val isFromCache: Boolean
)
