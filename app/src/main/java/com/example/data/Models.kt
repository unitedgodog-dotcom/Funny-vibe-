package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class PostMediaType {
    TEXT, PHOTO, VIDEO;

    companion object {
        fun fromRaw(raw: String?): PostMediaType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class AgeGroup {
    UNDER_18, ADULT_18_PLUS;

    companion object {
        fun fromRaw(raw: String?): AgeGroup =
            entries.firstOrNull { it.name == raw } ?: ADULT_18_PLUS
    }
}

enum class NotificationType {
    FOLLOW, LIKE, COMMENT, MESSAGE;

    companion object {
        fun fromRaw(raw: String?): NotificationType =
            entries.firstOrNull { it.name == raw } ?: LIKE
    }
}

enum class ReportTargetType {
    USER, POST, COMMENT, MESSAGE, STORY
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarData: String = "",
    val privateAccount: Boolean = false,
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val postsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateAccountSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val ageGroup: String = AgeGroup.ADULT_18_PLUS.name,
    val themeMode: String = "SYSTEM",
    val notificationsEnabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FollowEdge(
    @DocumentId val id: String = "",
    val followerId: String = "",
    val targetId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Post(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorDisplayName: String = "",
    val authorAvatarData: String = "",
    val authorPrivate: Boolean = false,
    val mediaType: String = PostMediaType.TEXT.name,
    val caption: String = "",
    val mediaData: String = "",
    val localVideoUri: String = "",
    val videoDurationSec: Long = 0L,
    val tags: List<String> = emptyList(),
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val sharesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedMediaType: PostMediaType
        get() = PostMediaType.fromRaw(mediaType)
}

@Keep
@IgnoreExtraProperties
data class Comment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorAvatarData: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Story(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorAvatarData: String = "",
    val authorPrivate: Boolean = false,
    val mediaType: String = PostMediaType.TEXT.name,
    val caption: String = "",
    val mediaData: String = "",
    val localVideoUri: String = "",
    val accentColorHex: String = "#7C3AED",
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedMediaType: PostMediaType
        get() = PostMediaType.fromRaw(mediaType)

    fun isActive(nowMs: Long = System.currentTimeMillis()): Boolean = expiresAtMs > nowMs
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val userOneId: String = "",
    val userOneName: String = "",
    val userOneUsername: String = "",
    val userOneAvatar: String = "",
    val userTwoId: String = "",
    val userTwoName: String = "",
    val userTwoUsername: String = "",
    val userTwoAvatar: String = "",
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun otherUserId(currentUid: String): String =
        if (userOneId == currentUid) userTwoId else userOneId

    fun otherDisplayName(currentUid: String): String =
        if (userOneId == currentUid) userTwoName else userOneName

    fun otherUsername(currentUid: String): String =
        if (userOneId == currentUid) userTwoUsername else userOneUsername

    fun otherAvatarData(currentUid: String): String =
        if (userOneId == currentUid) userTwoAvatar else userOneAvatar
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val participantUids: List<String> = emptyList(),
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val actorId: String = "",
    val actorUsername: String = "",
    val actorAvatarData: String = "",
    val type: String = NotificationType.LIKE.name,
    val previewText: String = "",
    val targetId: String = "",
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedType: NotificationType
        get() = NotificationType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val blockedUserId: String = "",
    val blockedUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SafetyReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetType: String = ReportTargetType.POST.name,
    val targetId: String = "",
    val targetOwnerId: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null
)
