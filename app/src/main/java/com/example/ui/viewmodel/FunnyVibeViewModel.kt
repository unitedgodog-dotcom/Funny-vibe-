package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppNotification
import com.example.data.BlockedUser
import com.example.data.ChatMessage
import com.example.data.Comment
import com.example.data.Conversation
import com.example.data.FeedAndMessagingRepository
import com.example.data.Post
import com.example.data.PostMediaType
import com.example.data.PrivateAccountSettings
import com.example.data.ReportTargetType
import com.example.data.SocialRepository
import com.example.data.Story
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.friendlyFirestoreMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class FunnyVibeViewModel(
    val currentUserId: String,
    val socialRepository: SocialRepository,
    val feedRepository: FeedAndMessagingRepository
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _likedPostIds = MutableStateFlow<Set<String>>(emptySet())
    val likedPostIds: StateFlow<Set<String>> = _likedPostIds.asStateFlow()

    private val _activeCommentPostId = MutableStateFlow<String?>(null)
    private val _activeConversationId = MutableStateFlow<String?>(null)

    private fun <T> Flow<T>.toUiState(fallback: String, initial: UiState<T> = UiState.Loading): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(friendlyFirestoreMessage(rootError, fallback)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = initial
            )

    val currentUserProfileState: StateFlow<UiState<UserProfile?>> =
        socialRepository.observeCurrentUserProfile()
            .toUiState("Failed to load your profile.")

    val privateSettingsState: StateFlow<UiState<PrivateAccountSettings?>> =
        socialRepository.observePrivateSettings()
            .toUiState("Failed to load account settings.")

    val allUsersState: StateFlow<UiState<List<UserProfile>>> =
        socialRepository.observeAllUsers()
            .toUiState("Failed to load people.")

    val followingIdsState: StateFlow<Set<String>> =
        socialRepository.observeFollowingIds()
            .catch { error ->
                val fs = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fs == null && error is CancellationException) throw error
                emit(emptySet())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val blockedUsersState: StateFlow<List<BlockedUser>> =
        socialRepository.observeBlockedUsers()
            .catch { error ->
                val fs = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fs == null && error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val visiblePostsState: StateFlow<UiState<List<Post>>> =
        combine(
            feedRepository.observeVisiblePosts(),
            blockedUsersState
        ) { posts, blocked ->
            val blockedIds = blocked.map { it.blockedUserId }.toSet()
            posts.filter { it.authorId !in blockedIds }
        }.toUiState("Failed to load feed posts.")

    val activeStoriesState: StateFlow<UiState<List<Story>>> =
        combine(
            feedRepository.observeActiveStories(),
            blockedUsersState
        ) { stories, blocked ->
            val blockedIds = blocked.map { it.blockedUserId }.toSet()
            stories.filter { it.authorId !in blockedIds }
        }.toUiState("Failed to load stories.")

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        combine(
            feedRepository.observeConversations(),
            blockedUsersState
        ) { list, blocked ->
            val blockedIds = blocked.map { it.blockedUserId }.toSet()
            list.filter { it.otherUserId(currentUserId) !in blockedIds }
        }.toUiState("Failed to load conversations.")

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        feedRepository.observeNotifications()
            .toUiState("Failed to load notifications.")

    val activeCommentsState: StateFlow<UiState<List<Comment>>> =
        _activeCommentPostId.flatMapLatest { postId ->
            if (postId.isNullOrBlank()) flowOf(emptyList())
            else feedRepository.observeComments(postId)
        }.toUiState("Failed to load comments.")

    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> =
        _activeConversationId.flatMapLatest { convId ->
            if (convId.isNullOrBlank()) flowOf(emptyList())
            else feedRepository.observeMessages(convId)
        }.toUiState("Failed to load messages.")

    fun openComments(postId: String?) {
        _activeCommentPostId.value = postId
    }

    fun openConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
    }

    fun ensureLikeStateLoaded(postId: String) {
        viewModelScope.launch {
            feedRepository.observePostLikedByMe(postId)
                .catch { error ->
                    val fs = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fs == null && error is CancellationException) throw error
                }
                .collect { liked ->
                    _likedPostIds.value = if (liked) _likedPostIds.value + postId
                    else _likedPostIds.value - postId
                }
        }
    }

    fun toggleLike(post: Post, me: UserProfile) {
        viewModelScope.launch {
            feedRepository.toggleLike(post, me)
                .onSuccess { nowLiked ->
                    _likedPostIds.value = if (nowLiked) _likedPostIds.value + post.id
                    else _likedPostIds.value - post.id
                }
                .onFailure { emitError(it, "Couldn't update like.") }
        }
    }

    fun recordShare(postId: String) {
        viewModelScope.launch {
            feedRepository.incrementShareCount(postId)
        }
    }

    fun addComment(post: Post, me: UserProfile, text: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            feedRepository.addComment(post, me, text)
                .onSuccess { onSuccess() }
                .onFailure { emitError(it, "Couldn't post comment.") }
        }
    }

    fun createPost(
        me: UserProfile,
        mediaType: PostMediaType,
        caption: String,
        mediaData: String,
        localVideoUri: String,
        videoDurationSec: Long,
        tagsRaw: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            feedRepository.createPost(me, mediaType, caption, mediaData, localVideoUri, videoDurationSec, tagsRaw)
                .onSuccess {
                    _events.tryEmit("Posted to Funny Vibe!")
                    onDone()
                }
                .onFailure { emitError(it, "Couldn't publish post.") }
        }
    }

    fun deletePost(post: Post, me: UserProfile) {
        viewModelScope.launch {
            feedRepository.deletePost(post, me)
                .onSuccess { _events.tryEmit("Post deleted.") }
                .onFailure { emitError(it, "Couldn't delete post.") }
        }
    }

    fun createStory(
        me: UserProfile,
        mediaType: PostMediaType,
        caption: String,
        mediaData: String,
        localVideoUri: String,
        accentColorHex: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            feedRepository.createStory(me, mediaType, caption, mediaData, localVideoUri, accentColorHex)
                .onSuccess {
                    _events.tryEmit("Story shared for 24 hours!")
                    onDone()
                }
                .onFailure { emitError(it, "Couldn't share story.") }
        }
    }

    fun deleteStory(storyId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            feedRepository.deleteStory(storyId)
                .onSuccess {
                    _events.tryEmit("Story removed.")
                    onDone()
                }
                .onFailure { emitError(it, "Couldn't delete story.") }
        }
    }

    fun toggleFollow(me: UserProfile, targetUserId: String, isCurrentlyFollowing: Boolean) {
        viewModelScope.launch {
            socialRepository.toggleFollow(me, targetUserId, isCurrentlyFollowing)
                .onSuccess { nowFollowing ->
                    _events.tryEmit(if (nowFollowing) "Following creator" else "Unfollowed")
                }
                .onFailure { emitError(it, "Couldn't update follow status.") }
        }
    }

    fun startConversation(me: UserProfile, other: UserProfile, onOpened: (String) -> Unit) {
        viewModelScope.launch {
            feedRepository.getOrCreateConversation(me, other)
                .onSuccess { convId ->
                    _activeConversationId.value = convId
                    onOpened(convId)
                }
                .onFailure { emitError(it, "Couldn't start chat.") }
        }
    }

    fun sendMessage(
        conversation: Conversation,
        me: UserProfile,
        text: String,
        onSent: () -> Unit = {}
    ) {
        viewModelScope.launch {
            feedRepository.sendMessage(
                conversationId = conversation.id,
                participantUids = conversation.participantUids,
                me = me,
                recipientId = conversation.otherUserId(me.userId),
                rawText = text
            ).onSuccess {
                onSent()
            }.onFailure { emitError(it, "Couldn't send message.") }
        }
    }

    fun markAllNotificationsRead(notifications: List<AppNotification>) {
        viewModelScope.launch {
            feedRepository.markAllNotificationsRead(notifications)
                .onSuccess { _events.tryEmit("All caught up!") }
                .onFailure { emitError(it, "Couldn't update notifications.") }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            feedRepository.markNotificationRead(id)
        }
    }

    fun updateProfile(
        current: UserProfile,
        username: String,
        displayName: String,
        bio: String,
        avatarData: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            socialRepository.updateProfile(current, username, displayName, bio, avatarData)
                .onSuccess {
                    _events.tryEmit("Profile updated.")
                    onDone()
                }
                .onFailure { emitError(it, "Couldn't update profile.") }
        }
    }

    fun setPrivateAccount(privateAccount: Boolean) {
        viewModelScope.launch {
            socialRepository.setPrivateAccount(privateAccount)
                .onSuccess {
                    _events.tryEmit(if (privateAccount) "Account is now Private" else "Account is now Public")
                }
                .onFailure { emitError(it, "Couldn't update privacy.") }
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            socialRepository.updatePrivateSettings(notificationsEnabled = enabled)
                .onFailure { emitError(it, "Couldn't update setting.") }
        }
    }

    fun syncThemePreference(themeModeName: String) {
        viewModelScope.launch {
            socialRepository.updatePrivateSettings(themeModeName = themeModeName)
        }
    }

    fun blockUser(targetUserId: String, targetUsername: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            socialRepository.blockUser(targetUserId, targetUsername)
                .onSuccess {
                    _events.tryEmit("Blocked @$targetUsername")
                    onDone()
                }
                .onFailure { emitError(it, "Couldn't block user.") }
        }
    }

    fun unblockUser(targetUserId: String) {
        viewModelScope.launch {
            socialRepository.unblockUser(targetUserId)
                .onSuccess { _events.tryEmit("User unblocked.") }
                .onFailure { emitError(it, "Couldn't unblock user.") }
        }
    }

    fun submitReport(
        targetType: ReportTargetType,
        targetId: String,
        targetOwnerId: String,
        reason: String,
        details: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            socialRepository.submitReport(targetType, targetId, targetOwnerId, reason, details)
                .onSuccess {
                    _events.tryEmit("Report sent for safety review. Thank you.")
                    onDone()
                }
                .onFailure { emitError(it, "Couldn't submit report.") }
        }
    }

    private fun emitError(err: Throwable, fallback: String) {
        _events.tryEmit(friendlyFirestoreMessage(err, fallback))
    }
}
