package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Post
import com.example.data.Story
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PostCard
import com.example.ui.components.StoryRingAvatar

private enum class FeedTab { FOR_YOU, FOLLOWING }

@Composable
fun HomeFeedScreen(
    currentUser: UserProfile,
    postsState: UiState<List<Post>>,
    storiesState: UiState<List<Story>>,
    followingIds: Set<String>,
    likedPostIds: Set<String>,
    unreadNotificationsCount: Int,
    onOpenNotifications: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenCreatePost: () -> Unit,
    onOpenCreateStory: () -> Unit,
    onViewStories: (authorId: String, stories: List<Story>) -> Unit,
    onOpenProfile: (userId: String) -> Unit,
    onEnsureLikeLoaded: (postId: String) -> Unit,
    onToggleFollow: (targetUserId: String, currentlyFollowing: Boolean) -> Unit,
    onToggleLike: (Post) -> Unit,
    onOpenComments: (Post) -> Unit,
    onSharePost: (Post) -> Unit,
    onOpenVideoPost: (Post) -> Unit,
    onDeletePost: (Post) -> Unit,
    onReportPost: (Post) -> Unit,
    onBlockAuthor: (authorId: String, authorUsername: String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(FeedTab.FOR_YOU) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Branded Top Header
        Surface(
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_funny_vibe_logo),
                        contentDescription = "Funny Vibe logo",
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Column {
                        Text(
                            text = "Funny Vibe",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Connect • Laugh • Discover",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.testTag("home_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationsCount > 0) {
                                    Badge {
                                        Text(unreadNotificationsCount.coerceAtMost(99).toString())
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "Notifications",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenMessages,
                        modifier = Modifier.testTag("home_messages_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = "Direct messages",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }

        val allStories = (storiesState as? UiState.Success)?.data ?: emptyList()
        val storyGroups = remember(allStories) {
            allStories.groupBy { it.authorId }
        }
        val myStories = storyGroups[currentUser.userId].orEmpty()
        val otherStoryGroups = remember(storyGroups, currentUser.userId, followingIds) {
            storyGroups.entries
                .filter { it.key != currentUser.userId }
                .sortedByDescending { it.key in followingIds }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Stories Strip
            item(key = "stories_row") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    item(key = "my_story") {
                        StoryRingAvatar(
                            label = "Your Story",
                            avatarData = currentUser.avatarData,
                            hasActiveStory = myStories.isNotEmpty(),
                            isAddTile = myStories.isEmpty(),
                            onClick = {
                                if (myStories.isNotEmpty()) {
                                    onViewStories(currentUser.userId, myStories)
                                } else {
                                    onOpenCreateStory()
                                }
                            },
                            modifier = Modifier.testTag("story_tile_self")
                        )
                    }
                    if (myStories.isNotEmpty()) {
                        item(key = "add_more_story") {
                            Surface(
                                onClick = onOpenCreateStory,
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .size(width = 62.dp, height = 66.dp)
                                    .testTag("story_add_more_button")
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Add new story",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "Add",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                    items(otherStoryGroups, key = { it.key }) { (authorId, list) ->
                        val head = list.first()
                        StoryRingAvatar(
                            label = "@${head.authorUsername}",
                            avatarData = head.authorAvatarData,
                            hasActiveStory = true,
                            onClick = { onViewStories(authorId, list) },
                            modifier = Modifier.testTag("story_tile_$authorId")
                        )
                    }
                }
            }

            // Feed Switcher Chips
            item(key = "feed_tabs") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedTab == FeedTab.FOR_YOU,
                        onClick = { selectedTab = FeedTab.FOR_YOU },
                        label = { Text("For You") },
                        leadingIcon = if (selectedTab == FeedTab.FOR_YOU) {
                            { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("feed_tab_for_you")
                    )
                    FilterChip(
                        selected = selectedTab == FeedTab.FOLLOWING,
                        onClick = { selectedTab = FeedTab.FOLLOWING },
                        label = { Text("Following (${followingIds.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("feed_tab_following")
                    )
                }
            }

            // Posts Content
            when (postsState) {
                is UiState.Loading -> {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item(key = "error") {
                        EmptyStateCard(
                            title = "Couldn't refresh feed",
                            subtitle = postsState.message
                        )
                    }
                }
                is UiState.Success -> {
                    val displayedPosts = if (selectedTab == FeedTab.FOLLOWING) {
                        postsState.data.filter { it.authorId in followingIds || it.authorId == currentUser.userId }
                    } else {
                        postsState.data
                    }

                    if (displayedPosts.isEmpty()) {
                        item(key = "empty") {
                            EmptyStateCard(
                                imageRes = R.drawable.img_empty_feed,
                                title = if (selectedTab == FeedTab.FOLLOWING)
                                    "Your Following feed is quiet"
                                else "Start the vibe today!",
                                subtitle = if (selectedTab == FeedTab.FOLLOWING)
                                    "Follow friends and creators in Discover to see their photos, posts, and videos here."
                                else "Share your first funny thought, photo, or short video with the Funny Vibe community.",
                                actionLabel = "Create Post",
                                onAction = onOpenCreatePost
                            )
                        }
                    } else {
                        items(displayedPosts, key = { it.id }) { post ->
                            LaunchedEffect(post.id) {
                                onEnsureLikeLoaded(post.id)
                            }
                            PostCard(
                                post = post,
                                currentUserId = currentUser.userId,
                                isLiked = post.id in likedPostIds,
                                isFollowingAuthor = post.authorId in followingIds,
                                onAuthorClick = { onOpenProfile(post.authorId) },
                                onFollowClick = { onToggleFollow(post.authorId, post.authorId in followingIds) },
                                onLikeClick = { onToggleLike(post) },
                                onCommentClick = { onOpenComments(post) },
                                onShareClick = { onSharePost(post) },
                                onOpenVideo = { onOpenVideoPost(post) },
                                onDeletePost = { onDeletePost(post) },
                                onReportPost = { onReportPost(post) },
                                onBlockAuthor = { onBlockAuthor(post.authorId, post.authorUsername) }
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
