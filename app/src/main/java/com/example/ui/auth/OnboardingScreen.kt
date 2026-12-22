package com.example.ui.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AgeGroup
import com.example.data.MediaUtils
import com.example.data.SocialRepository
import com.example.data.friendlyFirestoreMessage
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VibeEmerald
import com.example.ui.theme.VibePurple
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    defaultDisplayName: String,
    email: String,
    themeMode: ThemeMode,
    socialRepository: SocialRepository,
    onSignOut: () -> Unit,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayName by remember { mutableStateOf(defaultDisplayName.take(40)) }
    var username by remember {
        mutableStateOf(
            socialRepository.normalizeUsername(
                defaultDisplayName.ifBlank { email.substringBefore('@') }
            ).take(20)
        )
    }
    var bio by remember { mutableStateOf("") }
    var avatarData by remember { mutableStateOf("") }
    var ageGroup by remember { mutableStateOf(AgeGroup.ADULT_18_PLUS) }
    var privateAccount by remember { mutableStateOf(false) }

    var isSubmitting by remember { mutableStateOf(false) }
    var isCompressing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val avatarBitmap = remember(avatarData) {
        if (avatarData.isNotBlank()) MediaUtils.decodeDataUri(avatarData)?.asImageBitmap() else null
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isCompressing = true
                errorMessage = null
                MediaUtils.compressImageToDataUri(
                    context = context,
                    uri = uri,
                    maxDimension = 320,
                    maxBase64Length = 120_000
                ).onSuccess { dataUri ->
                    avatarData = dataUri
                }.onFailure { err ->
                    errorMessage = err.localizedMessage ?: "Couldn't process photo."
                }
                isCompressing = false
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Create your vibe",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("onboarding_sign_out_button")
                ) {
                    Text("Sign out")
                }
            }

            Text(
                text = "Choose your unique handle, avatar, and privacy preference.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Profile Picture Picker
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .border(3.dp, VibePurple, CircleShape)
                    .clickable(enabled = !isCompressing) {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    .testTag("onboarding_avatar_picker"),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isCompressing -> CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    avatarBitmap != null -> Image(
                        bitmap = avatarBitmap,
                        contentDescription = "Selected profile picture",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.AddAPhoto,
                            contentDescription = "Upload profile picture",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Add photo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(40) },
                label = { Text("Display Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_display_name_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { username = socialRepository.normalizeUsername(it).take(24) },
                label = { Text("Username") },
                prefix = { Text("@") },
                supportingText = {
                    val valid = socialRepository.isValidUsername(username)
                    Text(
                        text = if (valid) "Looks great! 3–24 lowercase letters, numbers, _, ."
                        else "Use 3–24 lowercase letters, numbers, _ or .",
                        color = if (valid) VibeEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (socialRepository.isValidUsername(username)) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Valid username format",
                            tint = VibeEmerald
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_username_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(180) },
                label = { Text("Bio (optional)") },
                placeholder = { Text("Tell people what makes you laugh...") },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_bio_input")
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Youth Safety Age Group Picker
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Safety & Privacy",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = ageGroup == AgeGroup.ADULT_18_PLUS,
                            onClick = { ageGroup = AgeGroup.ADULT_18_PLUS },
                            label = { Text("18+ Adult") },
                            modifier = Modifier.testTag("age_group_adult_chip")
                        )
                        FilterChip(
                            selected = ageGroup == AgeGroup.UNDER_18,
                            onClick = {
                                ageGroup = AgeGroup.UNDER_18
                                privateAccount = true
                            },
                            label = { Text("Under 18") },
                            modifier = Modifier.testTag("age_group_minor_chip")
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (privateAccount || ageGroup == AgeGroup.UNDER_18)
                                    Icons.Rounded.Lock else Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Private Account",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (ageGroup == AgeGroup.UNDER_18)
                                        "Enabled by default for younger users."
                                    else "Only you can see your posts & stories.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = privateAccount || ageGroup == AgeGroup.UNDER_18,
                            enabled = ageGroup != AgeGroup.UNDER_18,
                            onCheckedChange = { privateAccount = it },
                            modifier = Modifier.testTag("onboarding_private_switch")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            AnimatedVisibility(visible = errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = {
                    val cleanUsername = socialRepository.normalizeUsername(username)
                    if (!socialRepository.isValidUsername(cleanUsername)) {
                        errorMessage = "Please enter a valid username (3–24 characters)."
                        return@Button
                    }
                    if (displayName.isBlank()) {
                        errorMessage = "Please enter your display name."
                        return@Button
                    }
                    scope.launch {
                        isSubmitting = true
                        errorMessage = null
                        socialRepository.createInitialProfile(
                            rawUsername = cleanUsername,
                            displayName = displayName,
                            bio = bio,
                            avatarData = avatarData,
                            ageGroup = ageGroup,
                            privateAccount = privateAccount,
                            email = email,
                            themeModeName = themeMode.name
                        ).onSuccess {
                            onComplete()
                        }.onFailure { err ->
                            errorMessage = friendlyFirestoreMessage(err, "Couldn't save your profile.")
                        }
                        isSubmitting = false
                    }
                },
                enabled = !isSubmitting && !isCompressing,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VibePurple, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_continue_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = "Enter Funny Vibe",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
