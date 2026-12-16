package com.example.data.remote

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class AuthenticatedSession(
    val user: FirebaseUser,
    val profile: UserProfile?,
    val effectiveRole: UserRole,
    val isSuperAdmin: Boolean
)

class AuthRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    fun observeAuthUser(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        if (auth.currentUser != null) {
            onAuthSuccess()
            return
        }
        val clientId = resolveDefaultWebClientId(context)
        if (clientId == null) {
            onUnauthenticated()
            return
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        scope.launch {
            try {
                val cred = credentialManager.getCredential(context, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    ensureUserProfile(preferredLanguage = "ur")
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    suspend fun signInInteractive(
        activityContext: Context,
        credentialManager: CredentialManager,
        preferredLanguage: String
    ): Result<Unit> {
        val clientId = resolveDefaultWebClientId(activityContext)
            ?: return Result.failure(IllegalStateException("Google Sign-In configuration missing: default_web_client_id not found"))
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        return try {
            val activity = activityContext as? Activity
                ?: return Result.failure(IllegalStateException("Activity context required for Google Sign-In"))
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                ensureUserProfile(preferredLanguage = preferredLanguage)
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Unexpected credential type"))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In cancelled or dismissed: ${e.message}", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    suspend fun signOut(credentialManager: CredentialManager) {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                auth.signOut()
            }
        }
    }

    suspend fun ensureUserProfile(preferredLanguage: String): Result<UserProfile> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("User not authenticated"))
        val path = "users/${user.uid}"
        return try {
            val docRef = db.collection("users").document(user.uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) {
                    return Result.success(existing)
                }
            }
            val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "Masjid Imam"
            val payload = mutableMapOf<String, Any>(
                "uid" to user.uid,
                "displayName" to displayName.take(100),
                "role" to UserRole.IMAM.name,
                "preferredLanguage" to if (preferredLanguage == "en") "en" else "ur",
                "accountStatus" to "ACTIVE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            user.email?.takeIf { it.isNotBlank() }?.let { payload["email"] = it.take(150) }
            user.phoneNumber?.takeIf { it.isNotBlank() }?.let { payload["phoneNumber"] = it.take(30) }
            docRef.set(payload).await()
            val createdSnap = docRef.get().await()
            val created = createdSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(uid = user.uid, displayName = displayName, email = user.email, role = UserRole.IMAM.name)
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOwnProfile(
        displayName: String,
        phoneNumber: String?,
        preferredLanguage: String
    ): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("User not authenticated"))
        val path = "users/${user.uid}"
        return try {
            val updates = mutableMapOf<String, Any>(
                "displayName" to displayName.trim().take(100),
                "preferredLanguage" to if (preferredLanguage == "en") "en" else "ur",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!phoneNumber.isNullOrBlank()) {
                updates["phoneNumber"] = phoneNumber.trim().take(30)
            }
            db.collection("users").document(user.uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun loadAuthenticatedSession(user: FirebaseUser): AuthenticatedSession {
        val profile = try {
            val snap = db.collection("users").document(user.uid).get().await()
            snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/${user.uid}")
            null
        }

        val isSuperAdminDoc = try {
            db.collection("superAdmins").document(user.uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }

        val isBootstrappedAdmin = user.email == BOOTSTRAPPED_ADMIN_EMAIL && user.isEmailVerified
        val isSuperAdmin = isBootstrappedAdmin || isSuperAdminDoc
        val effectiveRole = when {
            isSuperAdmin -> UserRole.SUPER_ADMIN
            profile != null -> profile.roleEnum
            else -> UserRole.IMAM
        }
        return AuthenticatedSession(
            user = user,
            profile = profile,
            effectiveRole = effectiveRole,
            isSuperAdmin = isSuperAdmin
        )
    }

    companion object {
        const val BOOTSTRAPPED_ADMIN_EMAIL = "ssmkhan03@gmail.com"

        @SuppressLint("DiscouragedApi")
        fun resolveDefaultWebClientId(context: Context): String? {
            val resId = context.resources.getIdentifier(
                "default_web_client_id",
                "string",
                context.packageName
            )
            if (resId == 0) return null
            return runCatching { context.getString(resId).trim() }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
        }
    }
}
