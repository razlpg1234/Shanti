package com.example.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.configureAppCheck
import com.example.data.AppLanguage
import com.example.data.ShantiRepository
import com.example.data.shantiStrings
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MainAppShell
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.theme.ShantiTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Initialize Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge system bar handling
        enableEdgeToEdge()

        setContent {
            ShantiRootApp()
        }
    }
}

@Composable
private fun ShantiRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var guestLanguage by remember { mutableStateOf(AppLanguage.BN) }
    var checkedSilentAuth by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (!checkedSilentAuth && currentUser == null) {
            checkedSilentAuth = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
            )
        }
    }

    if (currentUser == null) {
        ShantiTheme(isBangla = guestLanguage == AppLanguage.BN) {
            AuthScreen(
                language = guestLanguage,
                onToggleLanguage = {
                    guestLanguage = if (guestLanguage == AppLanguage.BN) AppLanguage.EN else AppLanguage.BN
                },
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            )
        }
    } else {
        val user = currentUser!!
        val uid = user.uid
        val appContext = context.applicationContext

        key(uid) {
            val shantiViewModel: ShantiViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        ShantiViewModel(
                            uid = uid,
                            userEmail = user.email.orEmpty(),
                            initialDisplayName = user.displayName.orEmpty(),
                            repository = ShantiRepository(appContext),
                        )
                    }
                },
            )
            val language by shantiViewModel.language.collectAsStateWithLifecycle()
            val profileState by shantiViewModel.profileState.collectAsStateWithLifecycle()
            val isBusy by shantiViewModel.isBusy.collectAsStateWithLifecycle()
            val usernameCheckState by shantiViewModel.usernameCheckState.collectAsStateWithLifecycle()

            val handleSignOut: () -> Unit = {
                performSignOut(
                    credentialManager = credentialManager,
                    scope = scope,
                    onComplete = { currentUser = null },
                )
            }

            ShantiTheme(isBangla = language == AppLanguage.BN) {
                when (val state = profileState) {
                    is ProfileGateState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = shantiStrings(language).loadingLabel,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    is ProfileGateState.NeedsOnboarding -> {
                        ProfileSetupScreen(
                            initialName = shantiViewModel.getInitialName(),
                            email = shantiViewModel.getEmail(),
                            language = language,
                            isBusy = isBusy,
                            usernameCheckState = usernameCheckState,
                            onToggleLanguage = shantiViewModel::toggleLanguage,
                            onCheckUsername = shantiViewModel::checkUsername,
                            onComplete = shantiViewModel::completeOnboarding,
                            onSignOut = handleSignOut,
                        )
                    }
                    is ProfileGateState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = state.message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Button(onClick = handleSignOut) {
                                    Text(shantiStrings(language).signOutBtn)
                                }
                            }
                        }
                    }
                    is ProfileGateState.Ready -> {
                        MainAppShell(
                            profile = state.profile,
                            viewModel = shantiViewModel,
                            onSignOut = handleSignOut,
                        )
                    }
                }
            }
        }
    }
}
