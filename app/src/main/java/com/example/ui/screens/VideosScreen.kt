package com.example.ui.screens

import android.net.Uri
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.Post
import com.example.data.PostMediaType
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatCompactCount
import com.example.ui.theme.VibePurple
import com.example.ui.theme.VibeRose
import com.example.ui.theme.VideoStageBg

@Composable
fun VideosScreen(
    currentUser: UserProfile,
    postsState: UiState<List<Post>>,
    followingIds: Set<String>,
    likedPostIds: Set<String>,
    initialFocusPostId: String? = null,
    onUploadVideo: () -> Unit,
    onEnsureLikeLoaded: (String) -> Unit,
    onToggleLike: (Post) -> Unit,
    onOpenComments: (Post) -> Unit,
    onSharePost: (Post) -> Unit,
    onToggleFollow: (String, Boolean) -> Unit,
    onOpenProfile: (String) -> Unit,
    onReportPost: (Post) -> Unit
) {
    val allPosts = (postsState as? UiState.Success)?.data ?: emptyList()
    val videos = remember(allPosts) {
        allPosts.filter { it.parsedMediaType == PostMediaType.VIDEO }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VideoStageBg)
    ) {
        if (videos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    imageRes = R.drawable.img_empty_videos,
                    title = "No short videos yet",
                    subtitle = "Upload your first funny clip to launch the vertical video feed!",
                    actionLabel = "Upload Video",
                    onAction = onUploadVideo,
                    darkStyle = true
                )
            }
        } else {
            val initialPage = remember(videos, initialFocusPostId) {
                videos.indexOfFirst { it.id == initialFocusPostId }.coerceAtLeast(0)
            }
            val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { videos.size })

            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val videoPost = videos[page]
                val isCurrentPage = pagerState.currentPage == page
                LaunchedEffect(videoPost.id) {
                    onEnsureLikeLoaded(videoPost.id)
                }
                VideoReelPage(
                    post = videoPost,
                    isActivePage = isCurrentPage,
                    currentUserId = currentUser.userId,
                    isLiked = videoPost.id in likedPostIds,
                    isFollowing = videoPost.authorId in followingIds,
                    onToggleLike = { onToggleLike(videoPost) },
                    onOpenComments = { onOpenComments(videoPost) },
                    onShare = { onSharePost(videoPost) },
                    onToggleFollow = { onToggleFollow(videoPost.authorId, videoPost.authorId in followingIds) },
                    onOpenProfile = { onOpenProfile(videoPost.authorId) },
                    onReport = { onReportPost(videoPost) }
                )
            }
        }

        // Top Overlay Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = Color(0xFFC4B5FD)
                )
                Text(
                    text = "Vibe Reels",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
            }
            Surface(
                onClick = onUploadVideo,
                shape = RoundedCornerShape(50),
                color = VibePurple,
                modifier = Modifier.testTag("videos_upload_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Upload short video",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Upload",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoReelPage(
    post: Post,
    isActivePage: Boolean,
    currentUserId: String,
    isLiked: Boolean,
    isFollowing: Boolean,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onShare: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenProfile: () -> Unit,
    onReport: () -> Unit
) {
    var isPlaying by remember(post.id) { mutableStateOf(true) }
    var videoFailed by remember(post.id) { mutableStateOf(false) }
    var videoViewRef by remember(post.id) { mutableStateOf<VideoView?>(null) }

    val canTryPlayLocal = post.localVideoUri.isNotBlank() && !videoFailed

    LaunchedEffect(isActivePage, isPlaying, videoViewRef) {
        val vv = videoViewRef ?: return@LaunchedEffect
        try {
            if (isActivePage && isPlaying) vv.start() else vv.pause()
        } catch (_: Exception) {
        }
    }

    DisposableEffect(post.id) {
        onDispose {
            try {
                videoViewRef?.stopPlayback()
            } catch (_: Exception) {
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                isPlaying = !isPlaying
            }
    ) {
        // Video Thumbnail Backdrop
        if (post.mediaData.isNotBlank()) {
            MediaImage(
                mediaData = post.mediaData,
                contentDescription = post.caption.ifBlank { "Video preview" },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF1E1338), Color(0xFF09070F)))
                    )
            )
        }

        // Native Video Playback Surface
        if (canTryPlayLocal) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.parse(post.localVideoUri))
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            if (isActivePage && isPlaying) start()
                        }
                        setOnErrorListener { _, _, _ ->
                            videoFailed = true
                            true
                        }
                        videoViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Paused Indicator Overlay
        AnimatedVisibility(
            visible = !isPlaying || !canTryPlayLocal,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0x880D0B14),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Playing" else "Paused — tap to play",
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
        }

        // Bottom Readability Gradient
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD07050C)))
                )
        )

        // Right Action Rail
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onToggleLike,
                    modifier = Modifier.testTag("reel_like_${post.id}")
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Like video",
                        tint = if (isLiked) VibeRose else Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = formatCompactCount(post.likesCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onOpenComments,
                    modifier = Modifier.testTag("reel_comment_${post.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "Comment on video",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = formatCompactCount(post.commentsCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("reel_share_${post.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Share video",
                        tint = Color.White,
                        modifier = Modifier.size(27.dp)
                    )
                }
                Text(
                    text = formatCompactCount(post.sharesCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }

            if (post.authorId != currentUserId) {
                IconButton(onClick = onReport) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = "Report video",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Left Creator Metadata & Caption
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(start = 16.dp, bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = onOpenProfile)
                ) {
                    UserAvatar(
                        avatarData = post.authorAvatarData,
                        name = post.authorDisplayName.ifBlank { post.authorUsername },
                        size = 40.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "@${post.authorUsername}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }

                if (post.authorId != currentUserId) {
                    Button(
                        onClick = onToggleFollow,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isFollowing) Color(0x55FFFFFF) else VibePurple,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("reel_follow_${post.id}")
                    ) {
                        Text(
                            text = if (isFollowing) "Following" else "Follow",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            if (post.caption.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = post.caption,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (post.tags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = post.tags.joinToString(" ") { "#$it" },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFD8B4FE),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (videoFailed && post.localVideoUri.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xAA0D0B14)
                ) {
                    Text(
                        text = "Preview thumbnail shown — full streaming requires Firebase Storage",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFDDD6FE),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
