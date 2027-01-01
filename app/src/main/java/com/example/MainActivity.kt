package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.ShinaAiEngine
import com.example.auth.signOutUser
import com.example.data.DarkModeChoice
import com.example.data.LocalPrefsRepository
import com.example.data.ShinaModelChoice
import com.example.data.ShinaRepository
import com.example.data.UiState
import com.example.firebase.configureAppCheck
import com.example.github.GitHubService
import com.example.ui.ShinaViewModel
import com.example.ui.screens.AgentScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CoderScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ToolsHubScreen
import com.example.ui.theme.ShinaAITheme
import com.example.voice.ShinaListeningService
import com.example.voice.ShinaVoiceManager
import com.example.voice.VoiceStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // MUST run before setContent, ViewModels, or any Firebase operation.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            ShinaRootApp()
        }
    }
}

private enum class ShinaTab(
    val routeTag: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("nav_home", R.string.nav_home, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    CHAT("nav_chat", R.string.nav_chat, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    AGENT("nav_agent", R.string.nav_agent, Icons.Rounded.RocketLaunch, Icons.Outlined.RocketLaunch),
    CODER("nav_coder", R.string.nav_coder, Icons.Rounded.Code, Icons.Outlined.Code),
    TOOLS("nav_tools", R.string.nav_more, Icons.Rounded.Tune, Icons.Outlined.Tune)
}

@Composable
private fun ShinaRootApp() {
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        ShinaAITheme(darkTheme = true) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
    } else {
        key(user.uid) {
            AuthenticatedShinaApp(user = user)
        }
    }
}

@Composable
private fun AuthenticatedShinaApp(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ShinaViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                ShinaViewModel(
                    repository = ShinaRepository(db),
                    aiEngine = ShinaAiEngine(),
                    localPrefs = LocalPrefsRepository(app),
                    gitHubService = GitHubService(),
                    currentUserId = user.uid,
                    initialDisplayName = user.displayName ?: "کاربر شینا",
                    initialEmail = user.email,
                    initialPhotoUrl = user.photoUrl?.toString()
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val profile = (profileState as? UiState.Success)?.data
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val activeModelId by viewModel.activeModelUsed.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val suggestedMemory by viewModel.suggestedMemory.collectAsStateWithLifecycle()
    val agentTasksState by viewModel.agentTasksState.collectAsStateWithLifecycle()
    val agentBusy by viewModel.agentBusy.collectAsStateWithLifecycle()
    val codeProjectsState by viewModel.codeProjectsState.collectAsStateWithLifecycle()
    val coderBusy by viewModel.coderBusy.collectAsStateWithLifecycle()
    val zipReport by viewModel.zipAnalysisReport.collectAsStateWithLifecycle()
    val usageLogsState by viewModel.usageLogsState.collectAsStateWithLifecycle()
    val githubToken by viewModel.githubToken.collectAsStateWithLifecycle()
    val githubState by viewModel.githubState.collectAsStateWithLifecycle()
    val backendUrl by viewModel.backendUrl.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val serviceRunning by ShinaListeningService.isRunning.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by rememberSaveable { mutableStateOf(ShinaTab.HOME) }
    var toolsInitialTab by rememberSaveable { mutableIntStateOf(0) }

    var pendingSpeakTrigger by remember { mutableStateOf<String?>(null) }

    // Voice Manager bound to authenticated lifecycle
    val voiceManager = remember(user.uid) {
        ShinaVoiceManager(
            context = context,
            onFinalTranscript = { text ->
                viewModel.sendChatMessage(text = text, voiceInput = true) { reply ->
                    pendingSpeakTrigger = reply
                }
            },
            onWakeWordDetected = { cmd ->
                viewModel.sendChatMessage(text = cmd, voiceInput = true) { reply ->
                    pendingSpeakTrigger = reply
                }
            }
        )
    }

    LaunchedEffect(pendingSpeakTrigger) {
        pendingSpeakTrigger?.let { reply ->
            voiceManager.speak(reply)
            pendingSpeakTrigger = null
        }
    }

    DisposableEffect(voiceManager) {
        onDispose { voiceManager.release() }
    }

    val voiceStatus by voiceManager.status.collectAsStateWithLifecycle()
    val audioLevel by voiceManager.audioLevel.collectAsStateWithLifecycle()
    val partialTranscript by voiceManager.partialText.collectAsStateWithLifecycle()
    val voiceError by voiceManager.lastError.collectAsStateWithLifecycle()

    LaunchedEffect(profile?.voiceSpeed, profile?.voicePitch) {
        profile?.let { voiceManager.updateVoiceTuning(it.voiceSpeed, it.voicePitch) }
    }

    LaunchedEffect(isGenerating) {
        if (isGenerating && voiceStatus == VoiceStatus.LISTENING) {
            voiceManager.setProcessing()
        } else if (!isGenerating && voiceStatus == VoiceStatus.PROCESSING) {
            voiceManager.setReady()
        }
    }

    LaunchedEffect(bannerMessage) {
        bannerMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBanner()
        }
    }

    // Runtime Permission Launchers
    var pendingServiceStart by remember { mutableStateOf(false) }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingServiceStart) {
                pendingServiceStart = false
                ShinaListeningService.start(context)
                voiceManager.startListening(continuous = true)
                viewModel.toggleWakeWord(true)
            } else {
                voiceManager.startListening(continuous = false)
            }
        } else {
            pendingServiceStart = false
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Proceed with mic check for foreground service even if notifications denied (system handles fallback)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            ShinaListeningService.start(context)
            voiceManager.startListening(continuous = true)
            viewModel.toggleWakeWord(true)
        } else {
            pendingServiceStart = true
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val handleMicClick: () -> Unit = {
        when (voiceStatus) {
            VoiceStatus.LISTENING, VoiceStatus.RECONNECTING -> voiceManager.stopListening()
            VoiceStatus.SPEAKING -> voiceManager.stopSpeaking()
            else -> {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    voiceManager.startListening(continuous = false)
                } else {
                    pendingServiceStart = false
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    val handleToggleWakeService: (Boolean) -> Unit = { enable ->
        if (!enable) {
            voiceManager.stopListening()
            ShinaListeningService.stop(context)
            viewModel.toggleWakeWord(false)
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                ShinaListeningService.start(context)
                voiceManager.startListening(continuous = true)
                viewModel.toggleWakeWord(true)
            } else {
                pendingServiceStart = true
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val useDark = when (DarkModeChoice.fromRaw(profile?.darkMode)) {
        DarkModeChoice.DARK -> true
        DarkModeChoice.LIGHT -> false
        DarkModeChoice.SYSTEM -> isSystemInDarkTheme()
    }

    ShinaAITheme(darkTheme = useDark) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 700.dp
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!isExpanded) {
                        NavigationBar {
                            ShinaTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag(tab.routeTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    if (isExpanded) {
                        NavigationRail {
                            ShinaTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag(tab.routeTag)
                                )
                            }
                        }
                    }

                    val memoryList = (memoriesState as? UiState.Success)?.data.orEmpty()
                    val usageLogs = (usageLogsState as? UiState.Success)?.data.orEmpty()

                    when (activeTab) {
                        ShinaTab.HOME -> HomeScreen(
                            displayName = profile?.displayName ?: user.displayName ?: "دوست من",
                            activeModelId = activeModelId,
                            selectedModelChoice = ShinaModelChoice.fromRaw(profile?.preferredModel),
                            voiceStatus = voiceStatus,
                            audioLevel = audioLevel,
                            partialTranscript = partialTranscript,
                            voiceError = voiceError,
                            continuousServiceRunning = serviceRunning,
                            isGenerating = isGenerating,
                            memoryCount = memoryList.size,
                            onMicClick = handleMicClick,
                            onStopSpeakingClick = { voiceManager.stopSpeaking() },
                            onToggleContinuousService = handleToggleWakeService,
                            onSendPrompt = { txt ->
                                activeTab = ShinaTab.CHAT
                                viewModel.sendChatMessage(txt, voiceInput = false)
                            },
                            onSelectModel = { viewModel.updateModelChoice(it) },
                            onOpenChat = { activeTab = ShinaTab.CHAT },
                            onOpenAgent = { activeTab = ShinaTab.AGENT },
                            onOpenCoder = { activeTab = ShinaTab.CODER },
                            onOpenMemory = {
                                toolsInitialTab = 0
                                activeTab = ShinaTab.TOOLS
                            },
                            modifier = Modifier.weight(1f)
                        )
                        ShinaTab.CHAT -> ChatScreen(
                            conversationsState = conversationsState,
                            activeConversationId = activeConversationId,
                            messagesState = messagesState,
                            streamingReply = streamingReply,
                            isGenerating = isGenerating,
                            activeModelId = activeModelId,
                            voiceStatus = voiceStatus,
                            suggestedMemory = suggestedMemory,
                            onSendMessage = { txt ->
                                viewModel.sendChatMessage(txt, voiceInput = false)
                            },
                            onStopGeneration = { viewModel.stopGeneration() },
                            onMicClick = handleMicClick,
                            onSpeakText = { txt -> voiceManager.speak(txt) },
                            onSelectConversation = { viewModel.selectConversation(it) },
                            onNewConversation = { viewModel.startNewConversation() },
                            onDeleteConversation = { viewModel.deleteConversation(it) },
                            onApproveMemory = { viewModel.approveSuggestedMemory() },
                            onDismissMemory = { viewModel.dismissSuggestedMemory() },
                            modifier = Modifier.weight(1f)
                        )
                        ShinaTab.AGENT -> AgentScreen(
                            tasksState = agentTasksState,
                            agentBusy = agentBusy,
                            onPlanGoal = { viewModel.planAgentTask(it) },
                            onExecuteTask = { viewModel.executeAgentTask(it) },
                            onCancelTask = { viewModel.cancelRunningAgent(it) },
                            onDeleteTask = { viewModel.deleteAgentTask(it) },
                            modifier = Modifier.weight(1f)
                        )
                        ShinaTab.CODER -> CoderScreen(
                            projectsState = codeProjectsState,
                            coderBusy = coderBusy,
                            zipReport = zipReport,
                            onGenerateCode = { name, lang, prompt, existing ->
                                viewModel.generateAndSaveCode(name, lang, prompt, existing)
                            },
                            onAnalyzeZip = { viewModel.analyzeZipProject(it) },
                            onClearZipReport = { viewModel.clearZipReport() },
                            onDeleteProject = { viewModel.deleteCodeProject(it) },
                            modifier = Modifier.weight(1f)
                        )
                        ShinaTab.TOOLS -> ToolsHubScreen(
                            initialTab = toolsInitialTab,
                            profile = profile,
                            memoriesState = memoriesState,
                            usageLogs = usageLogs,
                            githubToken = githubToken,
                            githubState = githubState,
                            backendUrl = backendUrl,
                            onToggleMemory = { viewModel.toggleMemoryEnabled(it) },
                            onAddMemory = { c, t, body, p -> viewModel.addMemory(c, t, body, p) },
                            onUpdateMemory = { id, c, t, body, p -> viewModel.updateMemory(id, c, t, body, p) },
                            onDeleteMemory = { viewModel.deleteMemory(it) },
                            onSaveGithubToken = { viewModel.saveGithubToken(it) },
                            onRefreshRepos = { viewModel.loadGithubRepos() },
                            onOpenRepo = { viewModel.openGithubRepo(it) },
                            onSwitchBranch = { viewModel.switchGithubBranch(it) },
                            onOpenEntry = { viewModel.openGithubEntry(it) },
                            onNavigateUp = { viewModel.navigateGithubUp() },
                            onCommitFile = { p, c, m -> viewModel.commitGithubFile(p, c, m) },
                            onCreateBranch = { viewModel.createGithubBranch(it) },
                            onCreatePr = { t, b, h, base -> viewModel.createGithubPr(t, b, h, base) },
                            onSelectModel = { viewModel.updateModelChoice(it) },
                            onVoiceTuningChanged = { s, p -> viewModel.updateVoiceTuning(s, p) },
                            onDarkModeChanged = { viewModel.updateDarkMode(it) },
                            onSaveBackendUrl = { viewModel.saveBackendUrl(it) },
                            onSignOut = {
                                voiceManager.stopListening()
                                voiceManager.stopSpeaking()
                                ShinaListeningService.stop(context)
                                signOutUser(credentialManager, scope)
                            },
                            onDeleteAllData = {
                                viewModel.deleteAllDataAndSignOut {
                                    voiceManager.stopListening()
                                    ShinaListeningService.stop(context)
                                    signOutUser(credentialManager, scope)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
