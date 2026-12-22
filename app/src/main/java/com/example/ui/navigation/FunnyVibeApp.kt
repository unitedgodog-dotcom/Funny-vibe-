package com.example.ui.navigation

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.NotificationType
import com.example.data.Post
import com.example.data.PostMediaType
import com.example.data.ReportTargetType
import com.example.data.Story
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.CommentsBottomSheet
import com.example.ui.components.ReportDialog
import com.example.ui.screens.ChatThreadScreen
import com.example.ui.screens.CreateDestination
import com.example.ui.screens.CreatePostSheet
import com.example.ui.screens.HomeFeedScreen
import com.example.ui.screens.MessagesListScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchDiscoverScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StoryViewerScreen
import com.example.ui.screens.VideosScreen
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VibePurple
import com.example.ui.viewmodel.FunnyVibeViewModel

enum class MainTab(val label: String) {
    HOME("Home"),
    DISCOVER("Discover"),
    VIDEOS("Videos"),
    CHAT("Chat"),
    PROFILE("Profile")
}

private sealed interface OverlayRoute {
    data object None : OverlayRoute
    data object Notifications : OverlayRoute
    data object Settings : OverlayRoute
    data class OtherProfile(val userId: String) : OverlayRoute
    data class ChatThread(val conversationId: String) : OverlayRoute
    data class StoryView(val stories: List<Story>) : OverlayRoute
}

private data class PendingReport(
    val type: ReportTargetType,
    val targetId: String,
    val ownerId: String
)

@Composable
fun FunnyVibeApp(
    viewModel: FunnyVibeViewModel,
    currentUser: UserProfile,
    themeMode: ThemeMode,
    onChangeTheme: (ThemeMode) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val postsState by viewModel.visiblePostsState.collectAsStateWithLifecycle()
    val storiesState by viewModel.activeStoriesState.collectAsStateWithLifecycle()
    val usersState by viewModel.allUsersState.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIdsState.collectAsStateWithLifecycle()
    val likedPostIds by viewModel.likedPostIds.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val privateSettingsState by viewModel.privateSettingsState.collectAsStateWithLifecycle()
    val commentsState by viewModel.activeCommentsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(MainTab.HOME) }
    var overlay by remember { mutableStateOf<OverlayRoute>(OverlayRoute.None) }
    var focusVideoId by remember { mutableStateOf<String?>(null) }

    var showCreateSheet by remember { mutableStateOf(false) }
    var createDestination by remember { mutableStateOf(CreateDestination.POST) }
    var createMediaType by remember { mutableStateOf(PostMediaType.TEXT) }

    var commentPost by remember { mutableStateOf<Post?>(null) }
    var pendingReport by remember { mutableStateOf<PendingReport?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val notifications = (notificationsState as? UiState.Success)?.data ?: emptyList()
    val unreadCount = remember(notifications) { notifications.count { !it.readFlag } }
    val allPosts = (postsState as? UiState.Success)?.data ?: emptyList()
    val allUsers = (usersState as? UiState.Success)?.data ?: emptyList()
    val conversations = (conversationsState as? UiState.Success)?.data ?: emptyList()
    val privateSettings = (privateSettingsState as? UiState.Success)?.data

    fun sharePost(post: Post) {
        val text = buildString {
            append("@${post.authorUsername} on Funny Vibe")
            if (post.caption.isNotBlank()) append(":\n\"${post.caption}\"")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share Vibe"))
        viewModel.recordShare(post.id)
    }

    // Fullscreen Story Viewer sits over everything
    if (overlay is OverlayRoute.StoryView) {
        val storyList = (overlay as OverlayRoute.StoryView).stories
        StoryViewerScreen(
            stories = storyList,
            currentUserId = currentUser.userId,
            onClose = { overlay = OverlayRoute.None },
            onDeleteStory = { id ->
                viewModel.deleteStory(id) {
                    val remaining = storyList.filterNot { it.id == id }
                    overlay = if (remaining.isEmpty()) OverlayRoute.None else OverlayRoute.StoryView(remaining)
                }
            },
            onReportStory = { story ->
                overlay = OverlayRoute.None
                pendingReport = PendingReport(ReportTargetType.STORY, story.id, story.authorId)
            }
        )
        return
    }

    val showChrome = overlay == OverlayRoute.None

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (showChrome && selectedTab == MainTab.HOME) {
                    FloatingActionButton(
                        onClick = {
                            createDestination = CreateDestination.POST
                            createMediaType = PostMediaType.TEXT
                            showCreateSheet = true
                        },
                        containerColor = VibePurple,
                        contentColor = Color.White,
                        modifier = Modifier.testTag("home_create_fab")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create post or story")
                    }
                }
            },
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        containerColor = if (selectedTab == MainTab.VIDEOS) Color(0xFF0E0B18)
                        else MaterialTheme.colorScheme.surface
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            val icon = tabIcon(tab, selected)
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    selectedTab = tab
                                    if (tab != MainTab.VIDEOS) focusVideoId = null
                                },
                                icon = { Icon(icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    selectedTab = tab
                                    if (tab != MainTab.VIDEOS) focusVideoId = null
                                },
                                icon = { Icon(tabIcon(tab, selected), contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentWidthModifier = if (selectedTab == MainTab.VIDEOS && overlay == OverlayRoute.None) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxSize()
                            .widthIn(max = 680.dp)
                    }

                    Box(modifier = contentWidthModifier) {
                        when (val route = overlay) {
                            is OverlayRoute.Notifications -> {
                                NotificationsScreen(
                                    notificationsState = notificationsState,
                                    onBack = { overlay = OverlayRoute.None },
                                    onMarkAllRead = { viewModel.markAllNotificationsRead(it) },
                                    onNotificationClick = { notif ->
                                        if (!notif.readFlag) viewModel.markNotificationRead(notif.id)
                                        when (notif.parsedType) {
                                            NotificationType.FOLLOW -> {
                                                overlay = OverlayRoute.OtherProfile(notif.actorId)
                                            }
                                            NotificationType.MESSAGE -> {
                                                if (notif.targetId.isNotBlank()) {
                                                    viewModel.openConversation(notif.targetId)
                                                    overlay = OverlayRoute.ChatThread(notif.targetId)
                                                }
                                            }
                                            NotificationType.LIKE, NotificationType.COMMENT -> {
                                                val targetPost = allPosts.firstOrNull { it.id == notif.targetId }
                                                if (targetPost != null) {
                                                    commentPost = targetPost
                                                    viewModel.openComments(targetPost.id)
                                                }
                                                overlay = OverlayRoute.None
                                                selectedTab = MainTab.HOME
                                            }
                                        }
                                    }
                                )
                            }

                            is OverlayRoute.Settings -> {
                                SettingsScreen(
                                    profile = currentUser,
                                    privateSettings = privateSettings,
                                    themeMode = themeMode,
                                    blockedUsers = blockedUsers,
                                    onBack = { overlay = OverlayRoute.None },
                                    onChangeTheme = { mode ->
                                        onChangeTheme(mode)
                                        viewModel.syncThemePreference(mode.name)
                                    },
                                    onTogglePrivateAccount = { viewModel.setPrivateAccount(it) },
                                    onToggleNotifications = { viewModel.setNotificationsEnabled(it) },
                                    onUnblockUser = { viewModel.unblockUser(it) },
                                    onSignOut = onSignOut
                                )
                            }

                            is OverlayRoute.OtherProfile -> {
                                val target = allUsers.firstOrNull { it.userId == route.userId }
                                if (target == null) {
                                    overlay = OverlayRoute.None
                                } else {
                                    val targetPosts = allPosts.filter { it.authorId == target.userId }
                                    ProfileScreen(
                                        profile = target,
                                        isCurrentUser = target.userId == currentUser.userId,
                                        isFollowing = target.userId in followingIds,
                                        userPosts = targetPosts,
                                        onBack = { overlay = OverlayRoute.None },
                                        onOpenSettings = { overlay = OverlayRoute.Settings },
                                        onEditProfile = { u, d, b, a, done ->
                                            viewModel.updateProfile(currentUser, u, d, b, a, done)
                                        },
                                        onToggleFollow = {
                                            viewModel.toggleFollow(currentUser, target.userId, target.userId in followingIds)
                                        },
                                        onMessageUser = {
                                            viewModel.startConversation(currentUser, target) { convId ->
                                                overlay = OverlayRoute.ChatThread(convId)
                                            }
                                        },
                                        onBlockUser = {
                                            viewModel.blockUser(target.userId, target.username) {
                                                overlay = OverlayRoute.None
                                            }
                                        },
                                        onReportUser = {
                                            pendingReport = PendingReport(ReportTargetType.USER, target.userId, target.userId)
                                        },
                                        onOpenVideoPost = { post ->
                                            focusVideoId = post.id
                                            overlay = OverlayRoute.None
                                            selectedTab = MainTab.VIDEOS
                                        },
                                        onOpenComments = { post ->
                                            commentPost = post
                                            viewModel.openComments(post.id)
                                        },
                                        onOpenCreatePost = {
                                            createDestination = CreateDestination.POST
                                            showCreateSheet = true
                                        }
                                    )
                                }
                            }

                            is OverlayRoute.ChatThread -> {
                                val conv = conversations.firstOrNull { it.id == route.conversationId }
                                if (conv != null) {
                                    LaunchedEffect(conv.id) { viewModel.openConversation(conv.id) }
                                    ChatThreadScreen(
                                        currentUser = currentUser,
                                        conversation = conv,
                                        messagesState = messagesState,
                                        onBack = {
                                            viewModel.openConversation(null)
                                            overlay = OverlayRoute.None
                                            selectedTab = MainTab.CHAT
                                        },
                                        onSendMessage = { text ->
                                            viewModel.sendMessage(conv, currentUser, text)
                                        },
                                        onBlockOther = { otherId, otherUsername ->
                                            viewModel.blockUser(otherId, otherUsername) {
                                                viewModel.openConversation(null)
                                                overlay = OverlayRoute.None
                                                selectedTab = MainTab.CHAT
                                            }
                                        },
                                        onReportOther = { otherId ->
                                            pendingReport = PendingReport(ReportTargetType.USER, otherId, otherId)
                                        }
                                    )
                                } else {
                                    overlay = OverlayRoute.None
                                    selectedTab = MainTab.CHAT
                                }
                            }

                            is OverlayRoute.StoryView -> Unit

                            is OverlayRoute.None -> {
                                when (selectedTab) {
                                    MainTab.HOME -> HomeFeedScreen(
                                        currentUser = currentUser,
                                        postsState = postsState,
                                        storiesState = storiesState,
                                        followingIds = followingIds,
                                        likedPostIds = likedPostIds,
                                        unreadNotificationsCount = unreadCount,
                                        onOpenNotifications = { overlay = OverlayRoute.Notifications },
                                        onOpenMessages = { selectedTab = MainTab.CHAT },
                                        onOpenCreatePost = {
                                            createDestination = CreateDestination.POST
                                            createMediaType = PostMediaType.TEXT
                                            showCreateSheet = true
                                        },
                                        onOpenCreateStory = {
                                            createDestination = CreateDestination.STORY
                                            createMediaType = PostMediaType.TEXT
                                            showCreateSheet = true
                                        },
                                        onViewStories = { _, list ->
                                            overlay = OverlayRoute.StoryView(list)
                                        },
                                        onOpenProfile = { uid ->
                                            if (uid == currentUser.userId) selectedTab = MainTab.PROFILE
                                            else overlay = OverlayRoute.OtherProfile(uid)
                                        },
                                        onEnsureLikeLoaded = { viewModel.ensureLikeStateLoaded(it) },
                                        onToggleFollow = { tid, following ->
                                            viewModel.toggleFollow(currentUser, tid, following)
                                        },
                                        onToggleLike = { viewModel.toggleLike(it, currentUser) },
                                        onOpenComments = { post ->
                                            commentPost = post
                                            viewModel.openComments(post.id)
                                        },
                                        onSharePost = { sharePost(it) },
                                        onOpenVideoPost = { post ->
                                            focusVideoId = post.id
                                            selectedTab = MainTab.VIDEOS
                                        },
                                        onDeletePost = { viewModel.deletePost(it, currentUser) },
                                        onReportPost = { post ->
                                            pendingReport = PendingReport(ReportTargetType.POST, post.id, post.authorId)
                                        },
                                        onBlockAuthor = { aid, username ->
                                            viewModel.blockUser(aid, username)
                                        }
                                    )

                                    MainTab.DISCOVER -> SearchDiscoverScreen(
                                        currentUser = currentUser,
                                        allUsersState = usersState,
                                        postsState = postsState,
                                        blockedUsers = blockedUsers,
                                        followingIds = followingIds,
                                        onOpenProfile = { uid ->
                                            if (uid == currentUser.userId) selectedTab = MainTab.PROFILE
                                            else overlay = OverlayRoute.OtherProfile(uid)
                                        },
                                        onToggleFollow = { tid, following ->
                                            viewModel.toggleFollow(currentUser, tid, following)
                                        },
                                        onOpenVideoPost = { post ->
                                            focusVideoId = post.id
                                            selectedTab = MainTab.VIDEOS
                                        },
                                        onOpenComments = { post ->
                                            commentPost = post
                                            viewModel.openComments(post.id)
                                        }
                                    )

                                    MainTab.VIDEOS -> VideosScreen(
                                        currentUser = currentUser,
                                        postsState = postsState,
                                        followingIds = followingIds,
                                        likedPostIds = likedPostIds,
                                        initialFocusPostId = focusVideoId,
                                        onUploadVideo = {
                                            createDestination = CreateDestination.POST
                                            createMediaType = PostMediaType.VIDEO
                                            showCreateSheet = true
                                        },
                                        onEnsureLikeLoaded = { viewModel.ensureLikeStateLoaded(it) },
                                        onToggleLike = { viewModel.toggleLike(it, currentUser) },
                                        onOpenComments = { post ->
                                            commentPost = post
                                            viewModel.openComments(post.id)
                                        },
                                        onSharePost = { sharePost(it) },
                                        onToggleFollow = { tid, following ->
                                            viewModel.toggleFollow(currentUser, tid, following)
                                        },
                                        onOpenProfile = { uid ->
                                            if (uid == currentUser.userId) selectedTab = MainTab.PROFILE
                                            else overlay = OverlayRoute.OtherProfile(uid)
                                        },
                                        onReportPost = { post ->
                                            pendingReport = PendingReport(ReportTargetType.POST, post.id, post.authorId)
                                        }
                                    )

                                    MainTab.CHAT -> MessagesListScreen(
                                        currentUser = currentUser,
                                        conversationsState = conversationsState,
                                        allUsersState = usersState,
                                        onOpenConversation = { conv ->
                                            viewModel.openConversation(conv.id)
                                            overlay = OverlayRoute.ChatThread(conv.id)
                                        },
                                        onStartChatWithUser = { user ->
                                            viewModel.startConversation(currentUser, user) { convId ->
                                                overlay = OverlayRoute.ChatThread(convId)
                                            }
                                        }
                                    )

                                    MainTab.PROFILE -> ProfileScreen(
                                        profile = currentUser,
                                        isCurrentUser = true,
                                        isFollowing = false,
                                        userPosts = allPosts.filter { it.authorId == currentUser.userId },
                                        onOpenSettings = { overlay = OverlayRoute.Settings },
                                        onEditProfile = { u, d, b, a, done ->
                                            viewModel.updateProfile(currentUser, u, d, b, a, done)
                                        },
                                        onToggleFollow = {},
                                        onMessageUser = {},
                                        onBlockUser = {},
                                        onReportUser = {},
                                        onOpenVideoPost = { post ->
                                            focusVideoId = post.id
                                            selectedTab = MainTab.VIDEOS
                                        },
                                        onOpenComments = { post ->
                                            commentPost = post
                                            viewModel.openComments(post.id)
                                        },
                                        onOpenCreatePost = {
                                            createDestination = CreateDestination.POST
                                            createMediaType = PostMediaType.TEXT
                                            showCreateSheet = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create Post / Story Modal Sheet
    if (showCreateSheet) {
        CreatePostSheet(
            initialDestination = createDestination,
            initialMediaType = createMediaType,
            onDismiss = { showCreateSheet = false },
            onPublishPost = { mediaType, caption, mediaData, localVideoUri, duration, tagsRaw, done ->
                viewModel.createPost(currentUser, mediaType, caption, mediaData, localVideoUri, duration, tagsRaw, done)
            },
            onPublishStory = { mediaType, caption, mediaData, localVideoUri, accentHex, done ->
                viewModel.createStory(currentUser, mediaType, caption, mediaData, localVideoUri, accentHex, done)
            }
        )
    }

    // Comments Bottom Sheet
    commentPost?.let { post ->
        val comments = (commentsState as? UiState.Success)?.data ?: emptyList()
        CommentsBottomSheet(
            comments = comments,
            isLoading = commentsState is UiState.Loading,
            onDismiss = {
                commentPost = null
                viewModel.openComments(null)
            },
            onSendComment = { text ->
                viewModel.addComment(post, currentUser, text)
            }
        )
    }

    // Safety Report Dialog
    pendingReport?.let { req ->
        ReportDialog(
            targetType = req.type,
            onDismiss = { pendingReport = null },
            onSubmit = { reason, details ->
                viewModel.submitReport(req.type, req.targetId, req.ownerId, reason, details) {
                    pendingReport = null
                }
            }
        )
    }
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    MainTab.DISCOVER -> if (selected) Icons.Rounded.Search else Icons.Outlined.Search
    MainTab.VIDEOS -> if (selected) Icons.Rounded.SmartDisplay else Icons.Outlined.SmartDisplay
    MainTab.CHAT -> if (selected) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubbleOutline
    MainTab.PROFILE -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
}
