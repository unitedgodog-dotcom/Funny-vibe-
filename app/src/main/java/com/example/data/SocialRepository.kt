package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SocialRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")

    fun normalizeUsername(raw: String): String =
        raw.trim().lowercase().replace(Regex("[^a-z0-9_.]"), "")

    fun isValidUsername(username: String): Boolean =
        username.length in 3..24 && username.matches(Regex("^[a-z0-9_.]+$"))

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operation: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operation, path)
        }
        throw error
    }

    fun observeCurrentUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid).snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observePrivateSettings(): Flow<PrivateAccountSettings?> = flow {
        val uid = requireUserId()
        val path = "users/$uid/private/account"
        emitAll(
            db.collection("users").document(uid).collection("private").document("account")
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(PrivateAccountSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeAllUsers(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection("users")
                .whereGreaterThanOrEqualTo("followersCount", 0L)
                .limit(60)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.followersCount }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeFollowingIds(): Flow<Set<String>> = flow {
        val uid = requireUserId()
        val path = "follows"
        emitAll(
            db.collection("follows").whereEqualTo("followerId", uid).snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { it.getString("targetId") }.toSet()
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeBlockedUsers(): Flow<List<BlockedUser>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/blocked"
        emitAll(
            db.collection("users").document(uid).collection("blocked").snapshots()
                .map { snap ->
                    snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun isUsernameAvailable(rawUsername: String): Result<Boolean> {
        val username = normalizeUsername(rawUsername)
        if (!isValidUsername(username)) return Result.success(false)
        val path = "usernames/$username"
        return try {
            val uid = requireUserId()
            val snap = db.collection("usernames").document(username).get().await()
            Result.success(!snap.exists() || snap.getString("userId") == uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createInitialProfile(
        rawUsername: String,
        displayName: String,
        bio: String,
        avatarData: String,
        ageGroup: AgeGroup,
        privateAccount: Boolean,
        email: String,
        themeModeName: String
    ): Result<Unit> {
        val username = normalizeUsername(rawUsername)
        var docPath = "users"
        return try {
            val uid = requireUserId()
            require(isValidUsername(username)) { "Username must be 3-24 chars (a-z, 0-9, _, .)." }
            val safeName = displayName.trim().take(40)
            require(safeName.isNotEmpty()) { "Display name is required." }
            val safeBio = bio.trim().take(180)
            val safeAvatar = avatarData.take(150_000)

            // Reserve username atomically
            val claimRef = db.collection("usernames").document(username)
            val existingClaim = claimRef.get().await()
            if (existingClaim.exists() && existingClaim.getString("userId") != uid) {
                return Result.failure(IllegalArgumentException("That username is already taken."))
            }

            // Younger users are private by default
            val effectivePrivate = if (ageGroup == AgeGroup.UNDER_18) true else privateAccount

            val batch = db.batch()
            docPath = "users/$uid"
            val userRef = db.collection("users").document(uid)
            val privateRef = userRef.collection("private").document("account")

            if (!existingClaim.exists()) {
                batch.set(
                    claimRef,
                    mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())
                )
            }

            val profilePayload = mapOf(
                "userId" to uid,
                "username" to username,
                "displayName" to safeName,
                "bio" to safeBio,
                "avatarData" to safeAvatar,
                "privateAccount" to effectivePrivate,
                "followersCount" to 0L,
                "followingCount" to 0L,
                "postsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(userRef, profilePayload)

            val privatePayload = mapOf(
                "userId" to uid,
                "email" to email.take(160),
                "ageGroup" to ageGroup.name,
                "themeMode" to themeModeName.takeIf { it in setOf("SYSTEM", "LIGHT", "DARK") }.orEmpty().ifEmpty { "SYSTEM" },
                "notificationsEnabled" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(privateRef, privatePayload)

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        currentProfile: UserProfile,
        rawUsername: String,
        displayName: String,
        bio: String,
        avatarData: String
    ): Result<Unit> {
        var docPath = "users/${currentProfile.userId}"
        return try {
            val uid = requireUserId()
            val newUsername = normalizeUsername(rawUsername)
            require(isValidUsername(newUsername)) { "Username must be 3-24 chars (a-z, 0-9, _, .)." }
            val safeName = displayName.trim().take(40)
            require(safeName.isNotEmpty()) { "Display name is required." }
            val safeBio = bio.trim().take(180)
            val safeAvatar = avatarData.take(150_000)

            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            val batch = db.batch()

            if (newUsername != currentProfile.username) {
                val newClaimRef = db.collection("usernames").document(newUsername)
                val existingClaim = newClaimRef.get().await()
                if (existingClaim.exists() && existingClaim.getString("userId") != uid) {
                    return Result.failure(IllegalArgumentException("That username is already taken."))
                }
                if (!existingClaim.exists()) {
                    batch.set(newClaimRef, mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp()))
                }
                if (currentProfile.username.isNotBlank()) {
                    batch.delete(db.collection("usernames").document(currentProfile.username))
                }
            }

            batch.update(
                userRef,
                mapOf(
                    "username" to newUsername,
                    "displayName" to safeName,
                    "bio" to safeBio,
                    "avatarData" to safeAvatar,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setPrivateAccount(privateAccount: Boolean): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            userRef.update(
                mapOf(
                    "privateAccount" to privateAccount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePrivateSettings(
        themeModeName: String? = null,
        notificationsEnabled: Boolean? = null
    ): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("private").document("account")
            docPath = ref.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (themeModeName != null && themeModeName in setOf("SYSTEM", "LIGHT", "DARK")) {
                updates["themeMode"] = themeModeName
            }
            if (notificationsEnabled != null) {
                updates["notificationsEnabled"] = notificationsEnabled
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFollow(
        currentUser: UserProfile,
        targetUserId: String,
        isCurrentlyFollowing: Boolean
    ): Result<Boolean> {
        var docPath = "follows"
        return try {
            val uid = requireUserId()
            require(targetUserId.isNotBlank() && targetUserId != uid) { "Cannot follow yourself." }
            val followId = "${uid}_${targetUserId}"
            val followRef = db.collection("follows").document(followId)
            val meRef = db.collection("users").document(uid)
            val targetRef = db.collection("users").document(targetUserId)
            docPath = followRef.path

            val targetSnap = targetRef.get().await()
            val targetFollowers = (targetSnap.getLong("followersCount") ?: 0L).coerceAtLeast(0L)
            val myFollowing = currentUser.followingCount.coerceAtLeast(0L)

            val batch = db.batch()
            if (isCurrentlyFollowing) {
                batch.delete(followRef)
                batch.update(meRef, mapOf("followingCount" to (myFollowing - 1L).coerceAtLeast(0L), "updatedAt" to FieldValue.serverTimestamp()))
                if (targetSnap.exists()) {
                    batch.update(targetRef, mapOf("followersCount" to (targetFollowers - 1L).coerceAtLeast(0L), "updatedAt" to FieldValue.serverTimestamp()))
                }
                batch.commit().await()
                Result.success(false)
            } else {
                batch.set(
                    followRef,
                    mapOf(
                        "followerId" to uid,
                        "targetId" to targetUserId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(meRef, mapOf("followingCount" to myFollowing + 1L, "updatedAt" to FieldValue.serverTimestamp()))
                if (targetSnap.exists()) {
                    batch.update(targetRef, mapOf("followersCount" to targetFollowers + 1L, "updatedAt" to FieldValue.serverTimestamp()))
                }
                val notifRef = targetRef.collection("notifications").document()
                batch.set(
                    notifRef,
                    mapOf(
                        "recipientId" to targetUserId,
                        "actorId" to uid,
                        "actorUsername" to currentUser.username,
                        "actorAvatarData" to currentUser.avatarData.take(150_000),
                        "type" to NotificationType.FOLLOW.name,
                        "previewText" to "started following you",
                        "targetId" to uid,
                        "readFlag" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun blockUser(targetUserId: String, targetUsername: String): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            require(targetUserId.isNotBlank() && targetUserId != uid) { "Invalid user to block." }
            val ref = db.collection("users").document(uid).collection("blocked").document(targetUserId)
            docPath = ref.path
            ref.set(
                mapOf(
                    "blockedUserId" to targetUserId,
                    "blockedUsername" to targetUsername.take(24),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUserId: String): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("blocked").document(targetUserId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitReport(
        targetType: ReportTargetType,
        targetId: String,
        targetOwnerId: String,
        reason: String,
        details: String
    ): Result<Unit> {
        var docPath = "reports"
        return try {
            val uid = requireUserId()
            val safeReason = reason.trim().take(200)
            require(safeReason.isNotEmpty()) { "Please choose a reason for reporting." }
            val ref = db.collection("reports").document()
            docPath = ref.path
            ref.set(
                mapOf(
                    "reporterId" to uid,
                    "targetType" to targetType.name,
                    "targetId" to targetId.take(128),
                    "targetOwnerId" to targetOwnerId.take(128),
                    "reason" to safeReason,
                    "details" to details.trim().take(500),
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }
}
