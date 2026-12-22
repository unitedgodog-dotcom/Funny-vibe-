package com.example.ui.screens

import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.PostMediaType
import com.example.data.Story
import com.example.ui.components.MediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatRelativeTime
import kotlinx.coroutines.delay

@Composable
fun StoryViewerScreen(
    stories: List<Story>,
    currentUserId: String,
    onClose: () -> Unit,
    onDeleteStory: (String) -> Unit,
    onReportStory: (Story) -> Unit
) {
    BackHandler(onBack = onClose)

    if (stories.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var currentIndex by remember(stories) { mutableIntStateOf(0) }
    val safeIndex = currentIndex.coerceIn(0, stories.lastIndex)
    val story = stories[safeIndex]
    var progressStarted by remember(story.id) { mutableStateOf(false) }

    val progress by animateFloatAsState(
        targetValue = if (progressStarted) 1f else 0f,
        animationSpec = tween(durationMillis = 6000, easing = LinearEasing),
        label = "story_progress"
    )

    LaunchedEffect(story.id) {
        progressStarted = false
        delay(40L)
        progressStarted = true
        delay(6000L)
        if (safeIndex < stories.lastIndex) {
            currentIndex = safeIndex + 1
        } else {
            onClose()
        }
    }

    val accentColor = remember(story.accentColorHex) {
        try {
            Color(android.graphics.Color.parseColor(story.accentColorHex.ifBlank { "#7C3AED" }))
        } catch (_: Exception) {
            Color(0xFF7C3AED)
        }
    }

    val hoursLeft = remember(story.expiresAtMs) {
        ((story.expiresAtMs - System.currentTimeMillis()) / 3_600_000L).coerceAtLeast(1L)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D0B14))
    ) {
        // Story Media Layer
        when (story.parsedMediaType) {
            PostMediaType.PHOTO -> {
                if (story.mediaData.isNotBlank()) {
                    MediaImage(
                        mediaData = story.mediaData,
                        contentDescription = story.caption.ifBlank { "Story photo" },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            PostMediaType.VIDEO -> {
                if (story.mediaData.isNotBlank()) {
                    MediaImage(
                        mediaData = story.mediaData,
                        contentDescription = story.caption.ifBlank { "Story video preview" },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (story.localVideoUri.isNotBlank()) {
                    var failed by remember(story.id) { mutableStateOf(false) }
                    if (!failed) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoURI(Uri.parse(story.localVideoUri))
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = true
                                        start()
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        failed = true
                                        true
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
            PostMediaType.TEXT -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(accentColor, Color(0xFF1A102B))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = story.caption,
                        style = MaterialTheme.typography.displayMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                }
            }
        }

        // Tap Left / Right Zones for Previous / Next Story
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (safeIndex > 0) currentIndex = safeIndex - 1
                    }
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (safeIndex < stories.lastIndex) currentIndex = safeIndex + 1 else onClose()
                    }
            )
        }

        // Top Scrim + Progress + Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent)))
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                stories.forEachIndexed { idx, _ ->
                    val fillFraction = when {
                        idx < safeIndex -> 1f
                        idx == safeIndex -> progress
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.3f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fillFraction)
                                .background(Color.White)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(
                    avatarData = story.authorAvatarData,
                    name = story.authorUsername,
                    size = 38.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "@${story.authorUsername}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = "${formatRelativeTime(story.createdAt)} • expires in ${hoursLeft}h",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                if (story.authorId == currentUserId) {
                    IconButton(
                        onClick = { onDeleteStory(story.id) },
                        modifier = Modifier.testTag("story_delete_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete story", tint = Color.White)
                    }
                } else {
                    IconButton(onClick = { onReportStory(story) }) {
                        Icon(Icons.Rounded.Flag, contentDescription = "Report story", tint = Color.White)
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("story_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close story", tint = Color.White)
                }
            }
        }

        // Caption Footer for Photo/Video stories
        if (story.parsedMediaType != PostMediaType.TEXT && story.caption.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0x990D0B14),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 28.dp)
            ) {
                Text(
                    text = story.caption,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}
