package com.example.data.remote

import com.example.domain.model.AdminAuditLog
import com.example.domain.model.Mosque
import com.example.domain.model.MosqueAdminAssignment
import com.example.domain.model.MosqueReport
import com.example.domain.model.MosqueSuggestion
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.domain.model.VerificationStatus
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class AdminDashboardData(
    val mosques: List<Mosque> = emptyList(),
    val suggestions: List<MosqueSuggestion> = emptyList(),
    val reports: List<MosqueReport> = emptyList(),
    val users: List<UserProfile> = emptyList(),
    val adminAssignments: List<MosqueAdminAssignment> = emptyList(),
    val auditLogs: List<AdminAuditLog> = emptyList(),
    val mosquesCursor: DocumentSnapshot? = null,
    val hasMoreMosques: Boolean = false,
    val suggestionsCursor: DocumentSnapshot? = null,
    val hasMoreSuggestions: Boolean = false,
    val reportsCursor: DocumentSnapshot? = null,
    val hasMoreReports: Boolean = false,
    val usersCursor: DocumentSnapshot? = null,
    val hasMoreUsers: Boolean = false,
    val assignmentsCursor: DocumentSnapshot? = null,
    val hasMoreAssignments: Boolean = false,
    val auditLogsCursor: DocumentSnapshot? = null,
    val hasMoreAuditLogs: Boolean = false
)

class SuperAdminRepository(private val db: FirebaseFirestore) {

    private fun requireAdminUser() =
        Firebase.auth.currentUser
            ?: throw IllegalStateException("Admin authentication required.")

    suspend fun loadDashboardData(limitPerSection: Long = 15L): Result<AdminDashboardData> {
        return try {
            requireAdminUser()
            coroutineScope {
                val mosquesDef = async {
                    db.collection("mosques")
                        .orderBy("updatedAt", Query.Direction.DESCENDING)
                        .limit(limitPerSection)
                        .get()
                        .await()
                }
                val suggestionsDef = async {
                    db.collection("mosqueSuggestions")
                        .orderBy("createdAt", Query.Direction.DESCENDING)
                        .limit(limitPerSection)
                        .get()
                        .await()
                }
                val reportsDef = async {
                    db.collection("mosqueReports")
                        .orderBy("createdAt", Query.Direction.DESCENDING)
                        .limit(limitPerSection)
                        .get()
                        .await()
                }
                val usersDef = async {
                    db.collection("users")
                        .orderBy("createdAt", Query.Direction.DESCENDING)
                        .limit(limitPerSection)
                        .get()
                        .await()
                }
                val adminsDef = async {
                    db.collection("mosqueAdministrators")
                        .orderBy("createdAt", Query.Direction.DESCENDING)
                        .limit(limitPerSection)
                        .get()
                        .await()
                }
                val logsDef = async {
                    db.collection("adminAuditLogs")
                        .orderBy("createdAt", Query.Direction.DESCENDING)
                        .limit(limitPerSection)
                        .get()
                        .await()
                }

                val mosquesSnap = mosquesDef.await()
                val suggestionsSnap = suggestionsDef.await()
                val reportsSnap = reportsDef.await()
                val usersSnap = usersDef.await()
                val adminsSnap = adminsDef.await()
                val logsSnap = logsDef.await()

                Result.success(
                    AdminDashboardData(
                        mosques = mosquesSnap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                        suggestions = suggestionsSnap.toObjects(MosqueSuggestion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                        reports = reportsSnap.toObjects(MosqueReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                        users = usersSnap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                        adminAssignments = adminsSnap.toObjects(MosqueAdminAssignment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                        auditLogs = logsSnap.toObjects(AdminAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                        mosquesCursor = mosquesSnap.documents.lastOrNull(),
                        hasMoreMosques = mosquesSnap.size().toLong() >= limitPerSection,
                        suggestionsCursor = suggestionsSnap.documents.lastOrNull(),
                        hasMoreSuggestions = suggestionsSnap.size().toLong() >= limitPerSection,
                        reportsCursor = reportsSnap.documents.lastOrNull(),
                        hasMoreReports = reportsSnap.size().toLong() >= limitPerSection,
                        usersCursor = usersSnap.documents.lastOrNull(),
                        hasMoreUsers = usersSnap.size().toLong() >= limitPerSection,
                        assignmentsCursor = adminsSnap.documents.lastOrNull(),
                        hasMoreAssignments = adminsSnap.size().toLong() >= limitPerSection,
                        auditLogsCursor = logsSnap.documents.lastOrNull(),
                        hasMoreAuditLogs = logsSnap.size().toLong() >= limitPerSection
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "adminDashboard")
            Result.failure(e)
        }
    }

    suspend fun loadMoreMosques(
        cursor: DocumentSnapshot,
        pageSize: Long = 15L
    ): Result<PagedListResult<Mosque>> = loadMoreCollection("mosques", "updatedAt", cursor, pageSize)

    suspend fun loadMoreSuggestions(
        cursor: DocumentSnapshot,
        pageSize: Long = 15L
    ): Result<PagedListResult<MosqueSuggestion>> = loadMoreCollection("mosqueSuggestions", "createdAt", cursor, pageSize)

    suspend fun loadMoreReports(
        cursor: DocumentSnapshot,
        pageSize: Long = 15L
    ): Result<PagedListResult<MosqueReport>> = loadMoreCollection("mosqueReports", "createdAt", cursor, pageSize)

    suspend fun loadMoreUsers(
        cursor: DocumentSnapshot,
        pageSize: Long = 15L
    ): Result<PagedListResult<UserProfile>> = loadMoreCollection("users", "createdAt", cursor, pageSize)

    suspend fun loadMoreAdminAssignments(
        cursor: DocumentSnapshot,
        pageSize: Long = 15L
    ): Result<PagedListResult<MosqueAdminAssignment>> = loadMoreCollection("mosqueAdministrators", "createdAt", cursor, pageSize)

    suspend fun loadMoreAuditLogs(
        cursor: DocumentSnapshot,
        pageSize: Long = 15L
    ): Result<PagedListResult<AdminAuditLog>> = loadMoreCollection("adminAuditLogs", "createdAt", cursor, pageSize)

    private suspend inline fun <reified T> loadMoreCollection(
        collection: String,
        orderField: String,
        cursor: DocumentSnapshot,
        pageSize: Long
    ): Result<PagedListResult<T>> {
        return try {
            requireAdminUser()
            val snap = db.collection(collection)
                .orderBy(orderField, Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(pageSize)
                .get()
                .await()
            val items = snap.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(
                PagedListResult(
                    items = items,
                    nextCursor = snap.documents.lastOrNull(),
                    hasMore = snap.size().toLong() >= pageSize
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, collection)
            Result.failure(e)
        }
    }

    suspend fun updateMosqueStatus(
        mosque: Mosque,
        newStatus: VerificationStatus,
        reason: String? = null
    ): Result<Unit> {
        val admin = try {
            requireAdminUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "mosques/${mosque.id}"
        return try {
            val updates = mutableMapOf<String, Any>(
                "verificationStatus" to newStatus.name,
                "verifiedByUid" to admin.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!reason.isNullOrBlank()) {
                updates["rejectionReason"] = reason.trim().take(300)
            }
            val batch = db.batch()
            batch.update(db.collection("mosques").document(mosque.id), updates)
            appendAuditLogToBatch(
                batch = batch,
                action = "MOSQUE_${newStatus.name}",
                targetType = "mosque",
                targetId = mosque.id,
                details = "Changed ${mosque.name} status to ${newStatus.name}. ${reason.orEmpty()}"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMosque(mosque: Mosque): Result<Unit> {
        return try {
            requireAdminUser()
            val batch = db.batch()
            batch.delete(db.collection("mosques").document(mosque.id))
            appendAuditLogToBatch(
                batch = batch,
                action = "DELETE_MOSQUE",
                targetType = "mosque",
                targetId = mosque.id,
                details = "Deleted mosque ${mosque.name} (${mosque.city})"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "mosques/${mosque.id}")
            Result.failure(e)
        }
    }

    suspend fun reviewSuggestion(
        suggestion: MosqueSuggestion,
        approve: Boolean,
        reviewNotes: String = ""
    ): Result<Unit> {
        val admin = try {
            requireAdminUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val batch = db.batch()
            if (approve) {
                val mosqueId = "msq_${UUID.randomUUID().toString().replace("-", "").take(20)}"
                val mosquePayload = mutableMapOf<String, Any?>(
                    "name" to suggestion.name,
                    "nameLower" to suggestion.name.trim().lowercase(),
                    "country" to suggestion.country,
                    "countryCode" to (suggestion.countryCode ?: "XX"),
                    "province" to (suggestion.province ?: ""),
                    "city" to suggestion.city,
                    "cityLower" to suggestion.city.trim().lowercase(),
                    "locality" to (suggestion.locality ?: ""),
                    "address" to suggestion.address,
                    "latitude" to suggestion.latitude,
                    "longitude" to suggestion.longitude,
                    "geohash" to suggestion.geohash,
                    "imamName" to (suggestion.imamName?.takeIf { it.isNotBlank() } ?: "Community Suggestion"),
                    "publicContactNumber" to suggestion.publicContactNumber,
                    "additionalInfo" to suggestion.additionalInfo,
                    "verificationStatus" to VerificationStatus.VERIFIED.name,
                    "verifiedByUid" to admin.uid,
                    "ownerUid" to admin.uid,
                    "adminUids" to emptyList<String>(),
                    "timezone" to (suggestion.timezone?.takeIf { it.isNotBlank() } ?: "UTC"),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastScheduleUpdatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>

                batch.set(db.collection("mosques").document(mosqueId), mosquePayload)
            }
            batch.update(
                db.collection("mosqueSuggestions").document(suggestion.id),
                mapOf(
                    "status" to if (approve) "APPROVED" else "REJECTED",
                    "reviewedByUid" to admin.uid,
                    "reviewNotes" to reviewNotes.trim().take(300)
                )
            )
            appendAuditLogToBatch(
                batch = batch,
                action = if (approve) "APPROVE_SUGGESTION" else "REJECT_SUGGESTION",
                targetType = "mosqueSuggestion",
                targetId = suggestion.id,
                details = "${if (approve) "Approved" else "Rejected"} suggestion ${suggestion.name}"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "mosqueSuggestions/${suggestion.id}")
            Result.failure(e)
        }
    }

    suspend fun assignMosqueAdministrator(mosque: Mosque, targetUser: UserProfile): Result<Unit> {
        val admin = try {
            requireAdminUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val batch = db.batch()
            val updatedAdmins = (mosque.adminUids + targetUser.uid).distinct().take(20)
            batch.update(
                db.collection("mosques").document(mosque.id),
                mapOf(
                    "adminUids" to updatedAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val assignmentId = "adm_${mosque.id.take(12)}_${targetUser.uid.take(12)}"
            batch.set(
                db.collection("mosqueAdministrators").document(assignmentId),
                mapOf(
                    "mosqueId" to mosque.id,
                    "mosqueName" to mosque.name.take(140),
                    "mosqueOwnerUid" to mosque.ownerUid,
                    "userUid" to targetUser.uid,
                    "userDisplayName" to targetUser.displayName.take(100),
                    "assignedByUid" to admin.uid,
                    "permissions" to listOf("EDIT_SCHEDULE", "VIEW_REPORTS"),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (targetUser.roleEnum != UserRole.SUPER_ADMIN) {
                batch.update(
                    db.collection("users").document(targetUser.uid),
                    mapOf(
                        "role" to UserRole.MOSQUE_ADMIN.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            appendAuditLogToBatch(
                batch = batch,
                action = "ASSIGN_MOSQUE_ADMIN",
                targetType = "mosque",
                targetId = mosque.id,
                details = "Assigned ${targetUser.displayName} (${targetUser.uid}) to ${mosque.name}"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "mosqueAdministrators")
            Result.failure(e)
        }
    }

    suspend fun removeMosqueAdministrator(assignment: MosqueAdminAssignment): Result<Unit> {
        return try {
            requireAdminUser()
            val mosqueSnap = db.collection("mosques").document(assignment.mosqueId).get().await()
            val currentAdmins = (mosqueSnap.get("adminUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
            val batch = db.batch()
            batch.update(
                db.collection("mosques").document(assignment.mosqueId),
                mapOf(
                    "adminUids" to currentAdmins.filter { it != assignment.userUid },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.delete(db.collection("mosqueAdministrators").document(assignment.id))
            appendAuditLogToBatch(
                batch = batch,
                action = "REMOVE_MOSQUE_ADMIN",
                targetType = "mosqueAdministrator",
                targetId = assignment.id,
                details = "Removed ${assignment.userDisplayName} from ${assignment.mosqueName}"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "mosqueAdministrators/${assignment.id}")
            Result.failure(e)
        }
    }

    suspend fun grantOrRevokeSuperAdmin(targetUser: UserProfile, grant: Boolean): Result<Unit> {
        val admin = try {
            requireAdminUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val batch = db.batch()
            if (grant) {
                batch.set(
                    db.collection("superAdmins").document(targetUser.uid),
                    mapOf(
                        "uid" to targetUser.uid,
                        "email" to (targetUser.email ?: "unknown@example.com"),
                        "grantedByUid" to admin.uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("users").document(targetUser.uid),
                    mapOf(
                        "role" to UserRole.SUPER_ADMIN.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.delete(db.collection("superAdmins").document(targetUser.uid))
                batch.update(
                    db.collection("users").document(targetUser.uid),
                    mapOf(
                        "role" to UserRole.IMAM.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            appendAuditLogToBatch(
                batch = batch,
                action = if (grant) "GRANT_SUPER_ADMIN" else "REVOKE_SUPER_ADMIN",
                targetType = "user",
                targetId = targetUser.uid,
                details = "${if (grant) "Granted" else "Revoked"} Super-Admin for ${targetUser.displayName}"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "superAdmins/${targetUser.uid}")
            Result.failure(e)
        }
    }

    suspend fun resolveReport(report: MosqueReport, status: String, resolution: String): Result<Unit> {
        val admin = try {
            requireAdminUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("mosqueReports").document(report.id),
                mapOf(
                    "status" to status,
                    "reviewedByUid" to admin.uid,
                    "resolution" to resolution.trim().take(500)
                )
            )
            appendAuditLogToBatch(
                batch = batch,
                action = "REPORT_$status",
                targetType = "mosqueReport",
                targetId = report.id,
                details = "Marked report on ${report.mosqueName} as $status"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "mosqueReports/${report.id}")
            Result.failure(e)
        }
    }

    private fun appendAuditLogToBatch(
        batch: WriteBatch,
        action: String,
        targetType: String,
        targetId: String,
        details: String
    ) {
        val admin = Firebase.auth.currentUser ?: return
        val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        batch.set(
            db.collection("adminAuditLogs").document(logId),
            mapOf(
                "action" to action.take(80),
                "targetType" to targetType.take(50),
                "targetId" to targetId.take(128),
                "actorUid" to admin.uid,
                "actorEmail" to (admin.email ?: "superadmin").take(150),
                "details" to details.take(1000),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
    }
}
