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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class AdminDashboardData(
    val mosques: List<Mosque>,
    val suggestions: List<MosqueSuggestion>,
    val reports: List<MosqueReport>,
    val users: List<UserProfile>,
    val adminAssignments: List<MosqueAdminAssignment>,
    val auditLogs: List<AdminAuditLog>
)

class SuperAdminRepository(private val db: FirebaseFirestore) {

    private fun requireAdminUser() =
        Firebase.auth.currentUser
            ?: throw IllegalStateException("Admin authentication required.")

    suspend fun loadDashboardData(limitPerSection: Long = 50L): Result<AdminDashboardData> {
        return try {
            requireAdminUser()
            val mosquesSnap = db.collection("mosques")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(limitPerSection)
                .get()
                .await()
            val suggestionsSnap = db.collection("mosqueSuggestions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitPerSection)
                .get()
                .await()
            val reportsSnap = db.collection("mosqueReports")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitPerSection)
                .get()
                .await()
            val usersSnap = db.collection("users")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitPerSection)
                .get()
                .await()
            val adminsSnap = db.collection("mosqueAdministrators")
                .limit(limitPerSection)
                .get()
                .await()
            val logsSnap = db.collection("adminAuditLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitPerSection)
                .get()
                .await()

            Result.success(
                AdminDashboardData(
                    mosques = mosquesSnap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    suggestions = suggestionsSnap.toObjects(MosqueSuggestion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    reports = reportsSnap.toObjects(MosqueReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    users = usersSnap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    adminAssignments = adminsSnap.toObjects(MosqueAdminAssignment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    auditLogs = logsSnap.toObjects(AdminAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "adminDashboard")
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
            db.collection("mosques").document(mosque.id).update(updates).await()
            writeAuditLog(
                action = "MOSQUE_${newStatus.name}",
                targetType = "mosque",
                targetId = mosque.id,
                details = "Changed ${mosque.name} status to ${newStatus.name}. ${reason.orEmpty()}"
            )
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
            db.collection("mosques").document(mosque.id).delete().await()
            writeAuditLog(
                action = "DELETE_MOSQUE",
                targetType = "mosque",
                targetId = mosque.id,
                details = "Deleted mosque ${mosque.name} (${mosque.city})"
            )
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
            if (approve) {
                val mosqueId = "msq_${UUID.randomUUID().toString().replace("-", "").take(20)}"
                val mosquePayload = mutableMapOf<String, Any?>(
                    "name" to suggestion.name,
                    "country" to suggestion.country,
                    "countryCode" to (suggestion.countryCode ?: "XX"),
                    "province" to (suggestion.province ?: ""),
                    "city" to suggestion.city,
                    "locality" to (suggestion.locality ?: ""),
                    "address" to suggestion.address,
                    "latitude" to suggestion.latitude,
                    "longitude" to suggestion.longitude,
                    "geohash" to suggestion.geohash,
                    "imamName" to (suggestion.imamName?.takeIf { it.isNotBlank() } ?: "Community Suggestion"),
                    "publicContactNumber" to suggestion.publicContactNumber,
                    "additionalInfo" to suggestion.additionalInfo,
                    "verificationStatus" to VerificationStatus.PENDING.name,
                    "ownerUid" to admin.uid,
                    "adminUids" to emptyList<String>(),
                    "timezone" to (suggestion.timezone?.takeIf { it.isNotBlank() } ?: "UTC"),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastScheduleUpdatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>

                db.collection("mosques").document(mosqueId).set(mosquePayload).await()
                // Approve immediately after creation
                db.collection("mosques").document(mosqueId).update(
                    mapOf(
                        "verificationStatus" to VerificationStatus.VERIFIED.name,
                        "verifiedByUid" to admin.uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            db.collection("mosqueSuggestions").document(suggestion.id).update(
                mapOf(
                    "status" to if (approve) "APPROVED" else "REJECTED",
                    "reviewedByUid" to admin.uid,
                    "reviewNotes" to reviewNotes.trim().take(300)
                )
            ).await()
            writeAuditLog(
                action = if (approve) "APPROVE_SUGGESTION" else "REJECT_SUGGESTION",
                targetType = "mosqueSuggestion",
                targetId = suggestion.id,
                details = "${if (approve) "Approved" else "Rejected"} suggestion ${suggestion.name}"
            )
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
            val updatedAdmins = (mosque.adminUids + targetUser.uid).distinct().take(20)
            db.collection("mosques").document(mosque.id).update(
                mapOf(
                    "adminUids" to updatedAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val assignmentId = "adm_${mosque.id.take(12)}_${targetUser.uid.take(12)}"
            db.collection("mosqueAdministrators").document(assignmentId).set(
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
            ).await()
            if (targetUser.roleEnum != UserRole.SUPER_ADMIN) {
                db.collection("users").document(targetUser.uid).update(
                    mapOf(
                        "role" to UserRole.MOSQUE_ADMIN.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            writeAuditLog(
                action = "ASSIGN_MOSQUE_ADMIN",
                targetType = "mosque",
                targetId = mosque.id,
                details = "Assigned ${targetUser.displayName} (${targetUser.uid}) to ${mosque.name}"
            )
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
            db.collection("mosques").document(assignment.mosqueId).update(
                mapOf(
                    "adminUids" to currentAdmins.filter { it != assignment.userUid },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("mosqueAdministrators").document(assignment.id).delete().await()
            writeAuditLog(
                action = "REMOVE_MOSQUE_ADMIN",
                targetType = "mosqueAdministrator",
                targetId = assignment.id,
                details = "Removed ${assignment.userDisplayName} from ${assignment.mosqueName}"
            )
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
            if (grant) {
                db.collection("superAdmins").document(targetUser.uid).set(
                    mapOf(
                        "uid" to targetUser.uid,
                        "email" to (targetUser.email ?: "unknown@example.com"),
                        "grantedByUid" to admin.uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                db.collection("users").document(targetUser.uid).update(
                    mapOf(
                        "role" to UserRole.SUPER_ADMIN.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                db.collection("superAdmins").document(targetUser.uid).delete().await()
                db.collection("users").document(targetUser.uid).update(
                    mapOf(
                        "role" to UserRole.IMAM.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            writeAuditLog(
                action = if (grant) "GRANT_SUPER_ADMIN" else "REVOKE_SUPER_ADMIN",
                targetType = "user",
                targetId = targetUser.uid,
                details = "${if (grant) "Granted" else "Revoked"} Super-Admin for ${targetUser.displayName}"
            )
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
            db.collection("mosqueReports").document(report.id).update(
                mapOf(
                    "status" to status,
                    "reviewedByUid" to admin.uid,
                    "resolution" to resolution.trim().take(500)
                )
            ).await()
            writeAuditLog(
                action = "REPORT_$status",
                targetType = "mosqueReport",
                targetId = report.id,
                details = "Marked report on ${report.mosqueName} as $status"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "mosqueReports/${report.id}")
            Result.failure(e)
        }
    }

    private suspend fun writeAuditLog(
        action: String,
        targetType: String,
        targetId: String,
        details: String
    ) {
        val admin = Firebase.auth.currentUser ?: return
        val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        try {
            db.collection("adminAuditLogs").document(logId).set(
                mapOf(
                    "action" to action.take(80),
                    "targetType" to targetType.take(50),
                    "targetId" to targetId.take(128),
                    "actorUid" to admin.uid,
                    "actorEmail" to (admin.email ?: "superadmin").take(150),
                    "details" to details.take(1000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "adminAuditLogs/$logId")
        }
    }
}
