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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FeedAndMessagingRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")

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

    // Merge public posts + current user's own posts (covers private accounts cleanly)
    fun observeVisiblePosts(): Flow<List<Post>> = flow {
        val uid = requireUserId()
        val publicFlow = db.collection("posts")
            .whereEqualTo("authorPrivate", false)
            .limit(80)
            .snapshots()
            .map { it.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .logFirestoreErrors(uid, OperationType.LIST, "posts[public]")

        val ownFlow = db.collection("posts")
            .whereEqualTo("authorId", uid)
            .limit(50)
            .snapshots()
            .map { it.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .logFirestoreErrors(uid, OperationType.LIST, "posts[own]")

        emitAll(
            combine(publicFlow, ownFlow) { pub, own ->
                (pub + own).distinctBy { it.id }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
        )
    }

    // Merge active 24h public stories + current user's own stories
    fun observeActiveStories(): Flow<List<Story>> = flow {
        val uid = requireUserId()
        val publicFlow = db.collection("stories")
            .whereEqualTo("authorPrivate", false)
            .limit(60)
            .snapshots()
            .map { it.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .logFirestoreErrors(uid, OperationType.LIST, "stories[public]")

        val ownFlow = db.collection("stories")
            .whereEqualTo("authorId", uid)
            .limit(30)
            .snapshots()
            .map { it.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .logFirestoreErrors(uid, OperationType.LIST, "stories[own]")

        emitAll(
            combine(publicFlow, ownFlow) { pub, own ->
                val now = System.currentTimeMillis()
                (pub + own).distinctBy { it.id }
                    .filter { it.isActive(now) }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
        )
    }

    fun observeComments(postId: String): Flow<List<Comment>> = flow {
        val uid = requireUserId()
        val path = "posts/$postId/comments"
        emitAll(
            db.collection("posts").document(postId).collection("comments")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Comment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observePostLikedByMe(postId: String): Flow<Boolean> = flow {
        val uid = requireUserId()
        val path = "posts/$postId/likes/$uid"
        emitAll(
            db.collection("posts").document(postId).collection("likes").document(uid)
                .snapshots()
                .map { it.exists() }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeConversations(): Flow<List<Conversation>> = flow {
        val uid = requireUserId()
        val path = "conversations"
        emitAll(
            db.collection("conversations")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId)
                .collection("messages")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeNotifications(): Flow<List<AppNotification>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/notifications"
        emitAll(
            db.collection("users").document(uid).collection("notifications")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun createPost(
        author: UserProfile,
        mediaType: PostMediaType,
        caption: String,
        mediaData: String = "",
        localVideoUri: String = "",
        videoDurationSec: Long = 0L,
        tagsRaw: String = ""
    ): Result<Unit> {
        var docPath = "posts"
        return try {
            val uid = requireUserId()
            val safeCaption = caption.trim().take(1000)
            require(safeCaption.isNotEmpty() || mediaData.isNotEmpty() || localVideoUri.isNotEmpty()) {
                "Add text, a photo, or a video to share your vibe."
            }
            val parsedTags = tagsRaw.split(Regex("[\\s,]+"))
                .map { it.removePrefix("#").trim().lowercase() }
                .filter { it.isNotEmpty() && it.length <= 24 }
                .distinct()
                .take(10)

            val postRef = db.collection("posts").document()
            val userRef = db.collection("users").document(uid)
            docPath = postRef.path

            val batch = db.batch()
            val payload = mapOf(
                "authorId" to uid,
                "authorUsername" to author.username,
                "authorDisplayName" to author.displayName,
                "authorAvatarData" to author.avatarData.take(150_000),
                "authorPrivate" to author.privateAccount,
                "mediaType" to mediaType.name,
                "caption" to safeCaption,
                "mediaData" to mediaData.take(650_000),
                "localVideoUri" to localVideoUri.take(600),
                "videoDurationSec" to videoDurationSec.coerceIn(0L, 600L),
                "tags" to parsedTags,
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "sharesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(postRef, payload)
            batch.update(
                userRef,
                mapOf(
                    "postsCount" to author.postsCount.coerceAtLeast(0L) + 1L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePost(post: Post, currentUser: UserProfile): Result<Unit> {
        var docPath = "posts/${post.id}"
        return try {
            val uid = requireUserId()
            require(post.authorId == uid) { "You can only delete your own posts." }
            val batch = db.batch()
            batch.delete(db.collection("posts").document(post.id))
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "postsCount" to (currentUser.postsCount - 1L).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleLike(post: Post, currentUser: UserProfile): Result<Boolean> {
        var docPath = "posts/${post.id}/likes"
        return try {
            val uid = requireUserId()
            val postRef = db.collection("posts").document(post.id)
            val likeRef = postRef.collection("likes").document(uid)
            docPath = likeRef.path

            val existing = likeRef.get().await()
            val freshPost = postRef.get().await()
            val currentLikes = (freshPost.getLong("likesCount") ?: 0L).coerceAtLeast(0L)

            val batch = db.batch()
            if (existing.exists()) {
                batch.delete(likeRef)
                batch.update(
                    postRef,
                    mapOf(
                        "likesCount" to (currentLikes - 1L).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
                Result.success(false)
            } else {
                batch.set(
                    likeRef,
                    mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())
                )
                batch.update(
                    postRef,
                    mapOf(
                        "likesCount" to currentLikes + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (post.authorId != uid) {
                    val notifRef = db.collection("users").document(post.authorId)
                        .collection("notifications").document()
                    batch.set(
                        notifRef,
                        mapOf(
                            "recipientId" to post.authorId,
                            "actorId" to uid,
                            "actorUsername" to currentUser.username,
                            "actorAvatarData" to currentUser.avatarData.take(150_000),
                            "type" to NotificationType.LIKE.name,
                            "previewText" to "liked your vibe",
                            "targetId" to post.id,
                            "readFlag" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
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

    suspend fun incrementShareCount(postId: String): Result<Unit> {
        val docPath = "posts/$postId"
        return try {
            requireUserId()
            val postRef = db.collection("posts").document(postId)
            val snap = postRef.get().await()
            if (!snap.exists()) return Result.success(Unit)
            val shares = (snap.getLong("sharesCount") ?: 0L).coerceAtLeast(0L)
            postRef.update(
                mapOf(
                    "sharesCount" to shares + 1L,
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

    suspend fun addComment(post: Post, author: UserProfile, rawText: String): Result<Unit> {
        var docPath = "posts/${post.id}/comments"
        return try {
            val uid = requireUserId()
            val text = rawText.trim().take(500)
            require(text.isNotEmpty()) { "Comment cannot be empty." }
            val postRef = db.collection("posts").document(post.id)
            val commentRef = postRef.collection("comments").document()
            docPath = commentRef.path

            val snap = postRef.get().await()
            val count = (snap.getLong("commentsCount") ?: 0L).coerceAtLeast(0L)

            val batch = db.batch()
            batch.set(
                commentRef,
                mapOf(
                    "postId" to post.id,
                    "authorId" to uid,
                    "authorUsername" to author.username,
                    "authorAvatarData" to author.avatarData.take(150_000),
                    "text" to text,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                postRef,
                mapOf(
                    "commentsCount" to count + 1L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (post.authorId != uid) {
                val notifRef = db.collection("users").document(post.authorId)
                    .collection("notifications").document()
                batch.set(
                    notifRef,
                    mapOf(
                        "recipientId" to post.authorId,
                        "actorId" to uid,
                        "actorUsername" to author.username,
                        "actorAvatarData" to author.avatarData.take(150_000),
                        "type" to NotificationType.COMMENT.name,
                        "previewText" to text.take(120),
                        "targetId" to post.id,
                        "readFlag" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createStory(
        author: UserProfile,
        mediaType: PostMediaType,
        caption: String,
        mediaData: String = "",
        localVideoUri: String = "",
        accentColorHex: String = "#7C3AED"
    ): Result<Unit> {
        var docPath = "stories"
        return try {
            val uid = requireUserId()
            val safeCaption = caption.trim().take(200)
            require(safeCaption.isNotEmpty() || mediaData.isNotEmpty() || localVideoUri.isNotEmpty()) {
                "Add a photo, video, or caption for your story."
            }
            val storyRef = db.collection("stories").document()
            docPath = storyRef.path
            val expiresAtMs = System.currentTimeMillis() + 86_400_000L // 24 hours
            storyRef.set(
                mapOf(
                    "authorId" to uid,
                    "authorUsername" to author.username,
                    "authorAvatarData" to author.avatarData.take(150_000),
                    "authorPrivate" to author.privateAccount,
                    "mediaType" to mediaType.name,
                    "caption" to safeCaption,
                    "mediaData" to mediaData.take(650_000),
                    "localVideoUri" to localVideoUri.take(600),
                    "accentColorHex" to accentColorHex.take(12),
                    "expiresAtMs" to expiresAtMs,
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

    suspend fun deleteStory(storyId: String): Result<Unit> {
        val docPath = "stories/$storyId"
        return try {
            requireUserId()
            db.collection("stories").document(storyId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun conversationIdFor(uidA: String, uidB: String): String {
        val sorted = listOf(uidA, uidB).sorted()
        return "${sorted[0]}_${sorted[1]}"
    }

    suspend fun getOrCreateConversation(
        me: UserProfile,
        other: UserProfile
    ): Result<String> {
        val convId = conversationIdFor(me.userId, other.userId)
        val docPath = "conversations/$convId"
        return try {
            val uid = requireUserId()
            require(other.userId != uid) { "Cannot message yourself." }
            val convRef = db.collection("conversations").document(convId)
            val snap = convRef.get().await()
            if (!snap.exists()) {
                val pair = listOf(me, other).sortedBy { it.userId }
                val u1 = pair[0]
                val u2 = pair[1]
                convRef.set(
                    mapOf(
                        "participantUids" to listOf(u1.userId, u2.userId),
                        "userOneId" to u1.userId,
                        "userOneName" to u1.displayName,
                        "userOneUsername" to u1.username,
                        "userOneAvatar" to u1.avatarData.take(150_000),
                        "userTwoId" to u2.userId,
                        "userTwoName" to u2.displayName,
                        "userTwoUsername" to u2.username,
                        "userTwoAvatar" to u2.avatarData.take(150_000),
                        "lastMessageText" to "",
                        "lastMessageSenderId" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        conversationId: String,
        participantUids: List<String>,
        me: UserProfile,
        recipientId: String,
        rawText: String
    ): Result<Unit> {
        var docPath = "conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            val text = rawText.trim().take(1000)
            require(text.isNotEmpty()) { "Message cannot be empty." }
            val convRef = db.collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document()
            docPath = msgRef.path

            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "conversationId" to conversationId,
                    "senderId" to uid,
                    "participantUids" to participantUids,
                    "text" to text,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                convRef,
                mapOf(
                    "lastMessageText" to text.take(500),
                    "lastMessageSenderId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (recipientId.isNotBlank() && recipientId != uid) {
                val notifRef = db.collection("users").document(recipientId)
                    .collection("notifications").document()
                batch.set(
                    notifRef,
                    mapOf(
                        "recipientId" to recipientId,
                        "actorId" to uid,
                        "actorUsername" to me.username,
                        "actorAvatarData" to me.avatarData.take(150_000),
                        "type" to NotificationType.MESSAGE.name,
                        "previewText" to text.take(120),
                        "targetId" to conversationId,
                        "readFlag" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(notifications: List<AppNotification>): Result<Unit> {
        val docPath = "users/notifications"
        return try {
            val uid = requireUserId()
            val unread = notifications.filter { !it.readFlag }
            if (unread.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            unread.take(40).forEach { item ->
                val ref = db.collection("users").document(uid)
                    .collection("notifications").document(item.id)
                batch.update(ref, mapOf("readFlag" to true))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val docPath = "users/notifications/$notificationId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid)
                .collection("notifications").document(notificationId)
                .update(mapOf("readFlag" to true))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
