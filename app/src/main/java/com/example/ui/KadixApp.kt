package com.example.ui

import android.app.Application
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ai.KadixAiRepository
import com.example.core.LocalAppPreferences
import com.example.core.PreferencesRepository
import com.example.core.authStateFlow
import com.example.core.signOut
import com.example.data.model.AppThemeMode
import com.example.data.model.UiState
import com.example.data.repository.KadixFirestoreRepository
import com.example.ui.components.KadixBottomBar
import com.example.ui.components.KadixDrawerContent
import com.example.ui.components.KadixTopBar
import com.example.ui.components.primaryBottomNavItems
import com.example.ui.navigation.KadixRoute
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageAnalysisScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StoreScreen
import com.example.ui.screens.VoiceScreen
import com.example.ui.theme.KadixAiTheme
import com.example.viewmodel.AppPreferencesViewModel
import com.example.viewmodel.KadixWorkspaceViewModel
import com.example.voice.VoiceAssistantController
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class StartupStage {
    SPLASH,
    ONBOARDING,
    AUTH,
    WORKSPACE
}

@Composable
fun KadixApp() {
    val context = LocalContext.current
    val prefsViewModel: AppPreferencesViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                AppPreferencesViewModel(PreferencesRepository(app))
            }
        }
    )

    val preferences by prefsViewModel.preferences.collectAsStateWithLifecycle()
    val currentUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(
        initialValue = Firebase.auth.currentUser
    )

    var stage by rememberSaveable { mutableStateOf(StartupStage.SPLASH) }
    var guestMode by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(currentUser) {
        if (currentUser != null && stage != StartupStage.SPLASH) {
            guestMode = false
            stage = StartupStage.WORKSPACE
        }
    }

    val darkTheme = when (preferences.themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    KadixAiTheme(darkTheme = darkTheme) {
        when (stage) {
            StartupStage.SPLASH -> {
                SplashScreen(
                    onboardingCompleted = preferences.onboardingCompleted,
                    onNavigateOnboarding = { stage = StartupStage.ONBOARDING },
                    onNavigateAuth = {
                        stage = if (currentUser != null) StartupStage.WORKSPACE else StartupStage.AUTH
                    },
                    onNavigateHome = { stage = StartupStage.WORKSPACE }
                )
            }

            StartupStage.ONBOARDING -> {
                OnboardingScreen(
                    onFinished = {
                        prefsViewModel.setOnboardingCompleted(true)
                        stage = if (currentUser != null) StartupStage.WORKSPACE else StartupStage.AUTH
                    }
                )
            }

            StartupStage.AUTH -> {
                AuthScreen(
                    onAuthSuccess = {
                        guestMode = false
                        stage = StartupStage.WORKSPACE
                    },
                    onContinueAsGuest = {
                        guestMode = true
                        stage = StartupStage.WORKSPACE
                    }
                )
            }

            StartupStage.WORKSPACE -> {
                val uid = currentUser?.uid
                key(uid ?: "guest") {
                    WorkspaceShell(
                        currentUser = currentUser,
                        preferences = preferences,
                        prefsViewModel = prefsViewModel,
                        onRequireSignIn = {
                            guestMode = false
                            stage = StartupStage.AUTH
                        },
                        onSignedOut = {
                            guestMode = false
                            stage = StartupStage.AUTH
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkspaceShell(
    currentUser: FirebaseUser?,
    preferences: LocalAppPreferences,
    prefsViewModel: AppPreferencesViewModel,
    onRequireSignIn: () -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uid = currentUser?.uid

    val workspaceViewModel: KadixWorkspaceViewModel = viewModel(
        key = uid ?: "guest",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val firestoreRepo = if (uid != null) {
                    val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                    KadixFirestoreRepository(db)
                } else {
                    null
                }
                KadixWorkspaceViewModel(
                    currentUserId = uid,
                    currentUser = currentUser,
                    firestoreRepository = firestoreRepo,
                    aiRepository = KadixAiRepository(),
                    preferencesRepository = PreferencesRepository(app)
                )
            }
        }
    )

    val voiceController = remember(context) { VoiceAssistantController(context) }
    DisposableEffect(voiceController) {
        onDispose { voiceController.destroy() }
    }
    LaunchedEffect(preferences.speechRate) {
        voiceController.setSpeechRate(preferences.speechRate)
    }

    val voiceUiState by voiceController.state.collectAsStateWithLifecycle()
    val chatUiState by workspaceViewModel.chatUiState.collectAsStateWithLifecycle()
    val messagesState by workspaceViewModel.messagesState.collectAsStateWithLifecycle()
    val chatsState by workspaceViewModel.chatsState.collectAsStateWithLifecycle()
    val memoriesState by workspaceViewModel.memoriesState.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var showClearChatConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(chatUiState.statusBanner) {
        val msg = chatUiState.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            workspaceViewModel.clearStatusBanner()
        }
    }

    fun navigateTopLevel(route: String) {
        scope.launch { drawerState.close() }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateSubScreen(route: String) {
        scope.launch { drawerState.close() }
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    fun sendPromptAndOpenChat(prompt: String) {
        workspaceViewModel.sendMessage(prompt) { msgId, replyText ->
            voiceController.speak(msgId, replyText)
        }
        if (currentRoute != KadixRoute.CHAT) {
            navigateSubScreen(KadixRoute.CHAT)
        }
    }

    val topLevelRoutes = setOf(
        KadixRoute.HOME,
        KadixRoute.EXPLORE,
        KadixRoute.MEMORY,
        KadixRoute.HISTORY,
        KadixRoute.STORE
    )
    val isSubScreen = currentRoute != null && currentRoute !in topLevelRoutes

    val topBarTitle = when (currentRoute) {
        KadixRoute.HOME -> "KADIX AI"
        KadixRoute.CHAT -> "AI Chat"
        KadixRoute.VOICE -> "Voice Studio"
        KadixRoute.VISION -> "Image Analysis"
        KadixRoute.EXPLORE -> "Explore"
        KadixRoute.MEMORY -> "Saved Memory"
        KadixRoute.HISTORY -> "Chat History"
        KadixRoute.STORE -> "KADIX Store"
        KadixRoute.PROFILE -> "Profile"
        KadixRoute.SETTINGS -> "Settings"
        else -> "KADIX AI"
    }

    val topBarSubtitle = when (currentRoute) {
        KadixRoute.HOME -> "Your Intelligence. Your Workspace."
        KadixRoute.CHAT -> "Gemini Intelligence • English & বাংলা"
        else -> null
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            KadixDrawerContent(
                currentRoute = currentRoute,
                currentUser = currentUser,
                onNavigate = { route ->
                    if (route in topLevelRoutes) navigateTopLevel(route) else navigateSubScreen(route)
                },
                onNewChat = {
                    workspaceViewModel.startNewChat()
                    navigateSubScreen(KadixRoute.CHAT)
                }
            )
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 840.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    KadixTopBar(
                        title = topBarTitle,
                        subtitle = topBarSubtitle,
                        showBack = isSubScreen,
                        onBackClick = { navController.popBackStack() },
                        onMenuClick = { scope.launch { drawerState.open() } },
                        onProfileClick = { navigateSubScreen(KadixRoute.PROFILE) },
                        currentUser = currentUser,
                        actions = {
                            if (currentRoute == KadixRoute.CHAT) {
                                IconButton(
                                    onClick = { workspaceViewModel.startNewChat() }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddComment,
                                        contentDescription = "New conversation"
                                    )
                                }
                                IconButton(
                                    onClick = { showClearChatConfirm = true }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Clear conversation"
                                    )
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!useRail && !isSubScreen) {
                        KadixBottomBar(
                            currentRoute = currentRoute,
                            onNavigate = ::navigateTopLevel
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            primaryBottomNavItems.forEach { item ->
                                val selected = currentRoute == item.route ||
                                    (item.route == KadixRoute.HOME && currentRoute == KadixRoute.CHAT)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(item.route) },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        NavHost(
                            navController = navController,
                            startDestination = KadixRoute.HOME
                        ) {
                            composable(KadixRoute.HOME) {
                                HomeScreen(
                                    currentUser = currentUser,
                                    chatsState = chatsState,
                                    onSendPrompt = { prompt ->
                                        workspaceViewModel.startNewChat()
                                        sendPromptAndOpenChat(prompt)
                                    },
                                    onNewChat = {
                                        workspaceViewModel.startNewChat()
                                        navigateSubScreen(KadixRoute.CHAT)
                                    },
                                    onOpenVoice = { navigateSubScreen(KadixRoute.VOICE) },
                                    onOpenVision = { navigateSubScreen(KadixRoute.VISION) },
                                    onOpenChatSession = { chatId ->
                                        workspaceViewModel.openChat(chatId)
                                        navigateSubScreen(KadixRoute.CHAT)
                                    },
                                    onOpenHistory = { navigateTopLevel(KadixRoute.HISTORY) },
                                    onOpenStore = { navigateTopLevel(KadixRoute.STORE) },
                                    onRequireSignIn = onRequireSignIn
                                )
                            }

                            composable(KadixRoute.CHAT) {
                                ChatScreen(
                                    messagesState = messagesState,
                                    chatUiState = chatUiState,
                                    voiceUiState = voiceUiState,
                                    isAuthenticated = uid != null,
                                    onSendMessage = { prompt ->
                                        sendPromptAndOpenChat(prompt)
                                    },
                                    onStopGeneration = workspaceViewModel::stopGeneration,
                                    onRegenerateLast = {
                                        workspaceViewModel.regenerateLastResponse { msgId, reply ->
                                            voiceController.speak(msgId, reply)
                                        }
                                    },
                                    onRetryLast = workspaceViewModel::retryLastRequest,
                                    onAttachImage = workspaceViewModel::attachImage,
                                    onRemoveAttachedImage = workspaceViewModel::removeAttachedImage,
                                    onStartVoiceInput = {
                                        voiceController.clearTranscript()
                                        voiceController.startListening { }
                                    },
                                    onStopVoiceInput = voiceController::stopListening,
                                    onSpeakMessage = voiceController::speak,
                                    onSaveMemory = workspaceViewModel::saveMemory,
                                    onApproveMemorySuggestion = workspaceViewModel::approveMemorySuggestion,
                                    onDismissMemorySuggestion = workspaceViewModel::dismissMemorySuggestion,
                                    onClearError = {
                                        workspaceViewModel.clearError()
                                        voiceController.clearError()
                                    }
                                )
                            }

                            composable(KadixRoute.VOICE) {
                                VoiceScreen(
                                    voiceUiState = voiceUiState,
                                    messagesState = messagesState,
                                    speechRate = preferences.speechRate,
                                    onSelectLocale = voiceController::setVoiceLocale,
                                    onStartListening = {
                                        voiceController.clearTranscript()
                                        voiceController.startListening { }
                                    },
                                    onStopListening = voiceController::stopListening,
                                    onSpeakText = voiceController::speak,
                                    onStopSpeaking = voiceController::stopSpeaking,
                                    onSpeechRateChange = { rate ->
                                        prefsViewModel.setSpeechRate(rate)
                                        voiceController.setSpeechRate(rate)
                                    },
                                    onSendVoicePrompt = { spokenText ->
                                        sendPromptAndOpenChat(spokenText)
                                    }
                                )
                            }

                            composable(KadixRoute.VISION) {
                                ImageAnalysisScreen(
                                    attachedImage = chatUiState.attachedImage,
                                    onAttachImage = workspaceViewModel::attachImage,
                                    onRemoveImage = workspaceViewModel::removeAttachedImage,
                                    onAnalyzeInChat = { prompt ->
                                        workspaceViewModel.startNewChat()
                                        sendPromptAndOpenChat(prompt)
                                    }
                                )
                            }

                            composable(KadixRoute.EXPLORE) {
                                ExploreScreen(
                                    onLaunchPrompt = { prompt ->
                                        workspaceViewModel.startNewChat()
                                        sendPromptAndOpenChat(prompt)
                                    }
                                )
                            }

                            composable(KadixRoute.MEMORY) {
                                MemoryScreen(
                                    isAuthenticated = uid != null,
                                    memoriesState = memoriesState,
                                    memoryConsentEnabled = preferences.memoryConsentEnabled,
                                    onToggleMemoryConsent = { enabled ->
                                        prefsViewModel.setMemoryConsentEnabled(enabled)
                                        workspaceViewModel.syncCloudPreferences(
                                            preferences.preferredLanguage,
                                            preferences.responseStyle,
                                            enabled
                                        )
                                    },
                                    onAddMemory = workspaceViewModel::saveMemory,
                                    onUpdateMemory = workspaceViewModel::updateMemory,
                                    onDeleteMemory = workspaceViewModel::deleteMemory,
                                    onClearAllMemories = workspaceViewModel::clearAllMemories,
                                    onRequireSignIn = {}
                                )
                            }

                            composable(KadixRoute.HISTORY) {
                                HistoryScreen(
                                    isAuthenticated = uid != null,
                                    chatsState = chatsState,
                                    onOpenChat = { chatId ->
                                        workspaceViewModel.openChat(chatId)
                                        navigateSubScreen(KadixRoute.CHAT)
                                    },
                                    onRenameChat = workspaceViewModel::renameChat,
                                    onTogglePinChat = workspaceViewModel::togglePinChat,
                                    onDeleteChat = workspaceViewModel::deleteChat,
                                    onClearAllChats = workspaceViewModel::clearAllChats,
                                    onRequireSignIn = {}
                                )
                            }

                            composable(KadixRoute.STORE) {
                                StoreScreen()
                            }

                            composable(KadixRoute.PROFILE) {
                                val chatCount = (chatsState as? UiState.Success)?.data?.size ?: 0
                                val memoryCount = (memoriesState as? UiState.Success)?.data?.size ?: 0
                                ProfileScreen(
                                    currentUser = currentUser,
                                    chatCount = chatCount,
                                    memoryCount = memoryCount,
                                    preferences = preferences,
                                    onOpenMemory = { navigateTopLevel(KadixRoute.MEMORY) },
                                    onOpenHistory = { navigateTopLevel(KadixRoute.HISTORY) },
                                    onOpenSettings = { navigateSubScreen(KadixRoute.SETTINGS) },
                                    onSignInClick = onRequireSignIn,
                                    onSignOutClick = {
                                        voiceController.stopSpeaking()
                                        signOut(credentialManager, scope) {
                                            onSignedOut()
                                        }
                                    }
                                )
                            }

                            composable(KadixRoute.SETTINGS) {
                                SettingsScreen(
                                    isAuthenticated = uid != null,
                                    preferences = preferences,
                                    voiceLocale = voiceUiState.selectedLocale,
                                    onThemeModeChange = prefsViewModel::setThemeMode,
                                    onLanguageChange = { lang ->
                                        prefsViewModel.setPreferredLanguage(lang)
                                        workspaceViewModel.syncCloudPreferences(
                                            lang,
                                            preferences.responseStyle,
                                            preferences.memoryConsentEnabled
                                        )
                                    },
                                    onResponseStyleChange = { style ->
                                        prefsViewModel.setResponseStyle(style)
                                        workspaceViewModel.syncCloudPreferences(
                                            preferences.preferredLanguage,
                                            style,
                                            preferences.memoryConsentEnabled
                                        )
                                    },
                                    onVoiceLocaleChange = voiceController::setVoiceLocale,
                                    onVoiceAutoSpeakChange = prefsViewModel::setVoiceAutoSpeak,
                                    onSpeechRateChange = { rate ->
                                        prefsViewModel.setSpeechRate(rate)
                                        voiceController.setSpeechRate(rate)
                                    },
                                    onMemoryConsentChange = { enabled ->
                                        prefsViewModel.setMemoryConsentEnabled(enabled)
                                        workspaceViewModel.syncCloudPreferences(
                                            preferences.preferredLanguage,
                                            preferences.responseStyle,
                                            enabled
                                        )
                                    },
                                    onOpenMemory = { navigateTopLevel(KadixRoute.MEMORY) },
                                    onOpenHistory = { navigateTopLevel(KadixRoute.HISTORY) },
                                    onClearAllMemories = workspaceViewModel::clearAllMemories,
                                    onClearAllChats = workspaceViewModel::clearAllChats,
                                    onSignInClick = onRequireSignIn,
                                    onSignOutClick = {
                                        voiceController.stopSpeaking()
                                        signOut(credentialManager, scope) {
                                            onSignedOut()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearChatConfirm) {
        AlertDialog(
            onDismissRequest = { showClearChatConfirm = false },
            title = { Text("Clear Conversation?") },
            text = { Text("This deletes the current conversation and starts a fresh chat.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearChatConfirm = false
                        workspaceViewModel.clearActiveConversation()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
