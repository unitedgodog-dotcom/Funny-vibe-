package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.FeedAndMessagingRepository
import com.example.data.SocialRepository
import com.example.data.ThemePreferences
import com.example.data.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.OnboardingScreen
import com.example.ui.auth.signOut
import com.example.ui.components.EmptyStateCard
import com.example.ui.navigation.FunnyVibeApp
import com.example.ui.theme.FunnyVibeTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.FunnyVibeViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FunnyVibeRoot()
        }
    }
}

@Composable
private fun FunnyVibeRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themePreferences = remember(context) { ThemePreferences(context.applicationContext) }
    val themeMode by themePreferences.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val onChangeTheme: (ThemeMode) -> Unit = { mode ->
        scope.launch { themePreferences.setThemeMode(mode) }
    }

    FunnyVibeTheme(themeMode = themeMode) {
        val signedInUser = currentUser
        if (signedInUser == null) {
            AuthScreen(
                themeMode = themeMode,
                onToggleTheme = {
                    val next = if (themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
                    onChangeTheme(next)
                },
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                }
            )
        } else {
            val uid = signedInUser.uid
            key(uid) {
                val appContext = context.applicationContext
                val db = remember(appContext) {
                    FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
                }
                val socialRepo = remember(db) { SocialRepository(db) }
                val feedRepo = remember(db) { FeedAndMessagingRepository(db) }
                val credentialManager = remember(context) { CredentialManager.create(context) }

                val viewModel: FunnyVibeViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            FunnyVibeViewModel(
                                currentUserId = uid,
                                socialRepository = socialRepo,
                                feedRepository = feedRepo
                            )
                        }
                    }
                )

                val profileState by viewModel.currentUserProfileState.collectAsStateWithLifecycle()

                val performSignOut: () -> Unit = {
                    signOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = { currentUser = null }
                    )
                }

                when (val state = profileState) {
                    is UiState.Loading -> Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    is UiState.Error -> Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            EmptyStateCard(
                                title = "Unable to connect",
                                subtitle = state.message,
                                actionLabel = "Sign Out",
                                onAction = performSignOut
                            )
                        }
                    }

                    is UiState.Success -> {
                        val profile = state.data
                        if (profile == null) {
                            OnboardingScreen(
                                defaultDisplayName = signedInUser.displayName.orEmpty(),
                                email = signedInUser.email.orEmpty(),
                                themeMode = themeMode,
                                socialRepository = socialRepo,
                                onSignOut = performSignOut,
                                onComplete = { /* real-time snapshot automatically opens FunnyVibeApp */ }
                            )
                        } else {
                            FunnyVibeApp(
                                viewModel = viewModel,
                                currentUser = profile,
                                themeMode = themeMode,
                                onChangeTheme = onChangeTheme,
                                onSignOut = performSignOut
                            )
                        }
                    }
                }
            }
        }
    }
}
