package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BlockedUser
import com.example.data.Post
import com.example.data.PostMediaType
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatCompactCount

private enum class DiscoverFilter(val label: String) {
    POPULAR("Popular"),
    PEOPLE("People"),
    POSTS("Posts"),
    VIDEOS("Videos")
}

@Composable
fun SearchDiscoverScreen(
    currentUser: UserProfile,
    allUsersState: UiState<List<UserProfile>>,
    postsState: UiState<List<Post>>,
    blockedUsers: List<BlockedUser>,
    followingIds: Set<String>,
    onOpenProfile: (String) -> Unit,
    onToggleFollow: (String, Boolean) -> Unit,
    onOpenVideoPost: (Post) -> Unit,
    onOpenComments: (Post) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(DiscoverFilter.POPULAR) }

    val blockedIds = remember(blockedUsers) { blockedUsers.map { it.blockedUserId }.toSet() }
    val allUsers = remember(allUsersState, blockedIds) {
        ((allUsersState as? UiState.Success)?.data ?: emptyList())
            .filter { it.userId !in blockedIds }
    }
    val allPosts = (postsState as? UiState.Success)?.data ?: emptyList()

    val q = query.trim().lowercase().removePrefix("@")

    val matchedUsers = remember(allUsers, q, currentUser.userId) {
        allUsers.filter {
            q.isEmpty() ||
                it.username.lowercase().contains(q) ||
                it.displayName.lowercase().contains(q) ||
                it.bio.lowercase().contains(q)
        }.sortedByDescending { if (it.userId == currentUser.userId) -1L else it.followersCount }
    }

    val matchedPosts = remember(allPosts, q, activeFilter) {
        val base = allPosts.filter { post ->
            q.isEmpty() ||
                post.caption.lowercase().contains(q) ||
                post.authorUsername.lowercase().contains(q) ||
                post.tags.any { it.lowercase().contains(q) }
        }
        when (activeFilter) {
            DiscoverFilter.VIDEOS -> base.filter { it.parsedMediaType == PostMediaType.VIDEO }
                .sortedByDescending { it.likesCount + it.commentsCount }
            DiscoverFilter.POPULAR -> base.sortedByDescending { it.likesCount * 2 + it.commentsCount + it.sharesCount }
            else -> base
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = "Discover",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(60) },
                placeholder = { Text("Search people, @usernames, posts, #tags") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("discover_search_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                DiscoverFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("discover_chip_${filter.name.lowercase()}")
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (activeFilter == DiscoverFilter.PEOPLE || (activeFilter == DiscoverFilter.POPULAR && q.isNotEmpty())) {
                if (matchedUsers.isNotEmpty()) {
                    item(key = "people_header") {
                        Text(
                            text = "People",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    items(matchedUsers, key = { "u_${it.userId}" }) { user ->
                        val isMe = user.userId == currentUser.userId
                        val isFollowing = user.userId in followingIds
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenProfile(user.userId) }
                                .testTag("discover_user_${user.userId}"),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(
                                    avatarData = user.avatarData,
                                    name = user.displayName,
                                    size = 46.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "@${user.username} • ${formatCompactCount(user.followersCount)} followers",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!isMe) {
                                    TextButton(onClick = { onToggleFollow(user.userId, isFollowing) }) {
                                        Text(
                                            text = if (isFollowing) "Following" else "Follow",
                                            color = if (isFollowing) MaterialTheme.colorScheme.onSurfaceVariant
                                            else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (activeFilter != DiscoverFilter.PEOPLE) {
                if (matchedPosts.isEmpty()) {
                    item(key = "no_posts") {
                        EmptyStateCard(
                            title = if (q.isEmpty()) "Nothing trending yet" else "No results found",
                            subtitle = if (q.isEmpty()) "Publish photos or short videos to appear in Popular discovery!"
                            else "Try searching a different keyword, username, or tag."
                        )
                    }
                } else {
                    item(key = "content_header") {
                        Text(
                            text = if (activeFilter == DiscoverFilter.VIDEOS) "Short Videos"
                            else if (activeFilter == DiscoverFilter.POPULAR) "Popular on Funny Vibe"
                            else "Posts",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    items(matchedPosts.chunked(2), key = { row -> row.joinToString("_") { it.id } }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { post ->
                                DiscoverGridTile(
                                    post = post,
                                    onClick = {
                                        if (post.parsedMediaType == PostMediaType.VIDEO) onOpenVideoPost(post)
                                        else onOpenComments(post)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else if (matchedUsers.isEmpty()) {
                item(key = "no_people") {
                    EmptyStateCard(
                        title = "No matching creators",
                        subtitle = "Try another name or @username."
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }
}

@Composable
private fun DiscoverGridTile(
    post: Post,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .aspectRatio(0.88f)
            .clickable(onClick = onClick)
            .testTag("discover_post_${post.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (post.mediaData.isNotBlank()) {
                MediaImage(
                    mediaData = post.mediaData,
                    contentDescription = post.caption,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x550D0B14))
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = post.caption,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (post.parsedMediaType == PostMediaType.VIDEO) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xBB0D0B14),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Short video",
                        tint = Color.White,
                        modifier = Modifier.padding(4.dp).size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "@${post.authorUsername}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (post.mediaData.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = if (post.mediaData.isNotBlank()) Color.White else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = formatCompactCount(post.likesCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (post.mediaData.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
