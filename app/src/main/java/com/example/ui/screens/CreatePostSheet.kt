package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.dp
import com.example.data.MediaUtils
import com.example.data.PostMediaType
import com.example.ui.components.MediaImage
import com.example.ui.theme.VibePurple
import kotlinx.coroutines.launch

enum class CreateDestination { POST, STORY }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePostSheet(
    initialDestination: CreateDestination = CreateDestination.POST,
    initialMediaType: PostMediaType = PostMediaType.TEXT,
    onDismiss: () -> Unit,
    onPublishPost: (
        mediaType: PostMediaType,
        caption: String,
        mediaData: String,
        localVideoUri: String,
        videoDurationSec: Long,
        tagsRaw: String,
        onFinished: () -> Unit
    ) -> Unit,
    onPublishStory: (
        mediaType: PostMediaType,
        caption: String,
        mediaData: String,
        localVideoUri: String,
        accentColorHex: String,
        onFinished: () -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var destination by remember { mutableStateOf(initialDestination) }
    var mediaType by remember { mutableStateOf(initialMediaType) }
    var caption by remember { mutableStateOf("") }
    var tagsRaw by remember { mutableStateOf("") }
    var mediaData by remember { mutableStateOf("") }
    var localVideoUri by remember { mutableStateOf("") }
    var videoDurationSec by remember { mutableLongStateOf(0L) }
    var accentHex by remember { mutableStateOf("#7C3AED") }
    var isProcessing by remember { mutableStateOf(false) }
    var isPublishing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val storyPalette = remember { listOf("#7C3AED", "#5B21B6", "#D946EF", "#E11D48", "#0EA5E9", "#10B981") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessing = true
                errorMsg = null
                MediaUtils.compressImageToDataUri(context, uri)
                    .onSuccess {
                        mediaData = it
                        localVideoUri = ""
                        videoDurationSec = 0L
                        mediaType = PostMediaType.PHOTO
                    }
                    .onFailure { errorMsg = it.localizedMessage ?: "Couldn't load photo." }
                isProcessing = false
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessing = true
                errorMsg = null
                MediaUtils.processSelectedVideo(context, uri)
                    .onSuccess { processed ->
                        mediaData = processed.thumbnailDataUri
                        localVideoUri = processed.persistedUri
                        videoDurationSec = processed.durationSec
                        mediaType = PostMediaType.VIDEO
                    }
                    .onFailure { errorMsg = it.localizedMessage ?: "Couldn't load video." }
                isProcessing = false
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (destination == CreateDestination.POST) "Create Post" else "New 24h Story",
                    style = MaterialTheme.typography.headlineMedium
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close composer")
                }
            }

            // Post vs Story toggle
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = destination == CreateDestination.POST,
                    onClick = { destination = CreateDestination.POST },
                    label = { Text("Feed / Video Post") },
                    modifier = Modifier.testTag("create_mode_post")
                )
                FilterChip(
                    selected = destination == CreateDestination.STORY,
                    onClick = { destination = CreateDestination.STORY },
                    label = { Text("24h Story") },
                    leadingIcon = {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("create_mode_story")
                )
            }

            // Media type selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        mediaType = PostMediaType.TEXT
                        mediaData = ""
                        localVideoUri = ""
                        videoDurationSec = 0L
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("create_pick_text")
                ) {
                    Icon(Icons.Rounded.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Text")
                }
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("create_pick_photo")
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Photo")
                }
                OutlinedButton(
                    onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("create_pick_video")
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Video")
                }
            }

            if (isProcessing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text("Preparing media...", style = MaterialTheme.typography.bodySmall)
                }
            }

            // Preview of selected photo or video
            if (mediaData.isNotBlank() || localVideoUri.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF14111D))
                ) {
                    if (mediaData.isNotBlank()) {
                        MediaImage(
                            mediaData = mediaData,
                            contentDescription = "Selected media preview",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (mediaType == PostMediaType.VIDEO) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xCC0D0B14),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "Video selected${if (videoDurationSec > 0) " • ${videoDurationSec}s" else ""} (local playback; enable Firebase Storage for cross-device streaming)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            mediaData = ""
                            localVideoUri = ""
                            videoDurationSec = 0L
                            mediaType = PostMediaType.TEXT
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Surface(shape = CircleShape, color = Color(0xBB000000)) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Remove media",
                                tint = Color.White,
                                modifier = Modifier.padding(6.dp).size(16.dp)
                            )
                        }
                    }
                }
            }

            // Story accent colors when posting a text story
            if (destination == CreateDestination.STORY && mediaType == PostMediaType.TEXT) {
                Text("Story Card Color", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    storyPalette.forEach { hex ->
                        val color = Color(android.graphics.Color.parseColor(hex))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (accentHex == hex) 3.dp else 1.dp,
                                    color = if (accentHex == hex) MaterialTheme.colorScheme.onBackground else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { accentHex = hex }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = caption,
                onValueChange = {
                    val maxLen = if (destination == CreateDestination.STORY) 200 else 1000
                    caption = it.take(maxLen)
                },
                label = { Text(if (destination == CreateDestination.STORY) "Story caption" else "Share something funny or inspiring...") },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_caption_input")
            )

            if (destination == CreateDestination.POST) {
                OutlinedTextField(
                    value = tagsRaw,
                    onValueChange = { tagsRaw = it.take(120) },
                    label = { Text("Tags (optional)") },
                    placeholder = { Text("comedy, weekend, viral") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_tags_input")
                )
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    if (caption.isBlank() && mediaData.isBlank() && localVideoUri.isBlank()) {
                        errorMsg = "Write something or attach a photo/video first."
                        return@Button
                    }
                    errorMsg = null
                    isPublishing = true
                    if (destination == CreateDestination.POST) {
                        onPublishPost(mediaType, caption, mediaData, localVideoUri, videoDurationSec, tagsRaw) {
                            isPublishing = false
                            onDismiss()
                        }
                    } else {
                        onPublishStory(mediaType, caption, mediaData, localVideoUri, accentHex) {
                            isPublishing = false
                            onDismiss()
                        }
                    }
                },
                enabled = !isProcessing && !isPublishing,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VibePurple, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("create_publish_button")
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text(
                        text = if (destination == CreateDestination.POST) "Publish Post" else "Share 24h Story",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}
