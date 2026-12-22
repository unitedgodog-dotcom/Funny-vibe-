package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MediaUtils
import com.example.data.Post
import com.example.data.PostMediaType
import com.example.data.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatCompactCount
import com.example.ui.theme.VibePurple
import kotlinx.coroutines.launch

private enum class ProfileMediaTab(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos")
}

@Composable
fun ProfileScreen(
    profile: UserProfile,
    isCurrentUser: Boolean,
    isFollowing: Boolean,
    userPosts: List<Post>,
    onBack: (() -> Unit)? = null,
    onOpenSettings: () -> Unit,
    onEditProfile: (username: String, displayName: String, bio: String, avatarData: String, onDone: () -> Unit) -> Unit,
    onToggleFollow: () -> Unit,
    onMessageUser: () -> Unit,
    onBlockUser: () -> Unit,
    onReportUser: () -> Unit,
    onOpenVideoPost: (Post) -> Unit,
    onOpenComments: (Post) -> Unit,
    onOpenCreatePost: () -> Unit
) {
    if (onBack != null) BackHandler(onBack = onBack)

    var selectedTab by remember { mutableStateOf(ProfileMediaTab.ALL) }
    var showEditDialog by remember { mutableStateOf(false) }

    val filteredPosts = remember(userPosts, selectedTab) {
        when (selectedTab) {
            ProfileMediaTab.ALL -> userPosts
            ProfileMediaTab.PHOTOS -> userPosts.filter { it.parsedMediaType == PostMediaType.PHOTO }
            ProfileMediaTab.VIDEOS -> userPosts.filter { it.parsedMediaType == PostMediaType.VIDEO }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "top_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("profile_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                    Text(
                        text = "@${profile.username}",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (profile.privateAccount) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Private account",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (isCurrentUser) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("profile_settings_button")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Account settings")
                    }
                } else {
                    Row {
                        IconButton(onClick = onReportUser, modifier = Modifier.testTag("profile_report_button")) {
                            Icon(Icons.Rounded.Flag, contentDescription = "Report user")
                        }
                        IconButton(onClick = onBlockUser, modifier = Modifier.testTag("profile_block_button")) {
                            Icon(Icons.Rounded.Block, contentDescription = "Block user")
                        }
                    }
                }
            }
        }

        item(key = "header_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    UserAvatar(
                        avatarData = profile.avatarData,
                        name = profile.displayName.ifBlank { profile.username },
                        size = 86.dp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = profile.displayName.ifBlank { "@${profile.username}" },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (profile.bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = profile.bio,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ProfileStatColumn("Posts", userPosts.size.toLong().coerceAtLeast(profile.postsCount))
                        ProfileStatColumn("Followers", profile.followersCount)
                        ProfileStatColumn("Following", profile.followingCount)
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    if (isCurrentUser) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showEditDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_edit_button")
                            ) {
                                Text("Edit Profile")
                            }
                            Button(
                                onClick = onOpenCreatePost,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = VibePurple, contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_new_post_button")
                            ) {
                                Text("Share Vibe")
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onToggleFollow,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isFollowing) MaterialTheme.colorScheme.surfaceContainerHigh else VibePurple,
                                    contentColor = if (isFollowing) MaterialTheme.colorScheme.onSurface else Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_follow_button")
                            ) {
                                Text(if (isFollowing) "Following" else "Follow")
                            }
                            OutlinedButton(
                                onClick = onMessageUser,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_message_button")
                            ) {
                                Text("Message")
                            }
                        }
                    }
                }
            }
        }

        item(key = "tabs") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfileMediaTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("profile_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

        if (filteredPosts.isEmpty()) {
            item(key = "empty") {
                EmptyStateCard(
                    title = if (isCurrentUser) "No ${selectedTab.label.lowercase()} yet"
                    else "No posts visible",
                    subtitle = if (isCurrentUser) "Share a photo, short video, or funny thought to build your profile."
                    else if (profile.privateAccount) "This account is private."
                    else "This creator hasn't posted yet.",
                    actionLabel = if (isCurrentUser) "Create Post" else null,
                    onAction = if (isCurrentUser) onOpenCreatePost else null
                )
            }
        } else {
            items(filteredPosts.chunked(3), key = { row -> row.joinToString("_") { it.id } }) { rowPosts ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowPosts.forEach { post ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clickable {
                                    if (post.parsedMediaType == PostMediaType.VIDEO) onOpenVideoPost(post)
                                    else onOpenComments(post)
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (post.mediaData.isNotBlank()) {
                                    MediaImage(
                                        mediaData = post.mediaData,
                                        contentDescription = post.caption,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                            .padding(8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = post.caption,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (post.parsedMediaType == PostMediaType.VIDEO) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Video",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    repeat(3 - rowPosts.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(84.dp)) }
    }

    if (showEditDialog) {
        EditProfileDialog(
            profile = profile,
            onDismiss = { showEditDialog = false },
            onSave = { newUsername, newDisplayName, newBio, newAvatar ->
                onEditProfile(newUsername, newDisplayName, newBio, newAvatar) {
                    showEditDialog = false
                }
            }
        )
    }
}

@Composable
private fun ProfileStatColumn(label: String, value: Long) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = formatCompactCount(value),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EditProfileDialog(
    profile: UserProfile,
    onDismiss: () -> Unit,
    onSave: (username: String, displayName: String, bio: String, avatarData: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var username by remember { mutableStateOf(profile.username) }
    var displayName by remember { mutableStateOf(profile.displayName) }
    var bio by remember { mutableStateOf(profile.bio) }
    var avatarData by remember { mutableStateOf(profile.avatarData) }
    var isCompressing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isCompressing = true
                MediaUtils.compressImageToDataUri(context, uri, maxDimension = 320, maxBase64Length = 120_000)
                    .onSuccess { avatarData = it }
                isCompressing = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Profile") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isCompressing) {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isCompressing) CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    else {
                        UserAvatar(avatarData = avatarData, name = displayName, size = 76.dp)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(VibePurple),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.AddAPhoto,
                                contentDescription = "Change avatar",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(40) },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.trim().lowercase().take(24) },
                    label = { Text("Username") },
                    prefix = { Text("@") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(180) },
                    label = { Text("Bio") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(username, displayName, bio, avatarData) },
                enabled = !isCompressing && displayName.isNotBlank() && username.length >= 3,
                modifier = Modifier.testTag("edit_profile_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
