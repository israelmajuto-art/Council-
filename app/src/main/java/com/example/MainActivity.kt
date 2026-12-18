package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.CouncilAiEngine
import com.example.data.AdminRepository
import com.example.data.CouncilRepository
import com.example.data.UiState
import com.example.i18n.stringsFor
import com.example.security.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.screens.*
import com.example.ui.theme.LusukaTheme
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.CouncilViewModel
import com.example.voice.CouncilVoiceManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            LusukaTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppNavigationRoot()
                }
            }
        }
    }
}

@Composable
fun AppNavigationRoot(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var preAuthLanguage by remember { mutableStateOf("sw") }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            language = preAuthLanguage,
            onToggleLanguage = { preAuthLanguage = it },
            onAuthSuccess = {}
        )
    } else {
        key(user.uid) {
            AuthenticatedLusukaApp(
                currentUser = user,
                initialLanguage = preAuthLanguage
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedLusukaApp(
    currentUser: FirebaseUser,
    initialLanguage: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val councilViewModel: CouncilViewModel = viewModel(
        key = currentUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                CouncilViewModel(
                    repository = CouncilRepository(db, Firebase.auth),
                    aiEngine = CouncilAiEngine(),
                    currentUserId = currentUser.uid
                )
            }
        }
    )

    val voiceManager = remember(currentUser.uid) { CouncilVoiceManager(context) }
    DisposableEffect(voiceManager) {
        onDispose { voiceManager.release() }
    }

    LaunchedEffect(currentUser.uid) {
        councilViewModel.initializeSession(currentUser)
    }

    val accountState by councilViewModel.accountState.collectAsStateWithLifecycle()
    val discussionsState by councilViewModel.discussionsState.collectAsStateWithLifecycle()
    val activeMessages by councilViewModel.activeMessages.collectAsStateWithLifecycle()
    val activeDiscussionId by councilViewModel.activeDiscussionId.collectAsStateWithLifecycle()
    val transactions by councilViewModel.transactions.collectAsStateWithLifecycle()
    val notifications by councilViewModel.notifications.collectAsStateWithLifecycle()
    val announcements by councilViewModel.announcements.collectAsStateWithLifecycle()
    val settings by councilViewModel.systemSettings.collectAsStateWithLifecycle()
    val isAdmin by councilViewModel.isAdmin.collectAsStateWithLifecycle()

    val isCouncilRunning by councilViewModel.isCouncilRunning.collectAsStateWithLifecycle()
    val isTranscribingVoice by councilViewModel.isTranscribingVoice.collectAsStateWithLifecycle()
    val streamingRole by councilViewModel.streamingRole.collectAsStateWithLifecycle()
    val streamingText by councilViewModel.streamingText.collectAsStateWithLifecycle()
    val liveStage by councilViewModel.liveStage.collectAsStateWithLifecycle()
    val statusBanner by councilViewModel.statusBanner.collectAsStateWithLifecycle()
    val voucherStatus by councilViewModel.voucherStatus.collectAsStateWithLifecycle()

    val account = (accountState as? UiState.Success)?.data
    val language = account?.preferredLanguage ?: initialLanguage
    val strings = stringsFor(language)

    LaunchedEffect(language) {
        voiceManager.setLanguage(language)
    }

    val discussions = (discussionsState as? UiState.Success)?.data.orEmpty()
    val activeDiscussion = discussions.firstOrNull { it.id == activeDiscussionId }
    val unreadCount = notifications.count { !it.read }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "home"

    val navItems = listOf(
        Triple("home", strings.navHome, Icons.Default.Home),
        Triple("council", strings.navCouncil, Icons.Default.Groups),
        Triple("history", strings.navHistory, Icons.Default.History),
        Triple("credits", strings.navCredits, Icons.Default.Toll),
        Triple("voucher", strings.navVoucher, Icons.Default.ConfirmationNumber)
    )

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo("home") { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                ) {
                    navItems.forEach { (route, label, icon) ->
                        NavigationRailItem(
                            selected = currentRoute == route,
                            onClick = { navigateTo(route) },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                    NavigationRailItem(
                        selected = currentRoute == "notifications",
                        onClick = { navigateTo("notifications") },
                        icon = { Icon(Icons.Default.Notifications, contentDescription = strings.navNotifications) },
                        label = { Text(strings.navNotifications, maxLines = 1) }
                    )
                    NavigationRailItem(
                        selected = currentRoute == "profile",
                        onClick = { navigateTo("profile") },
                        icon = { Icon(Icons.Default.Person, contentDescription = strings.navProfile) },
                        label = { Text(strings.navProfile, maxLines = 1) }
                    )
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                strings.brandTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        },
                        actions = {
                            IconButton(
                                onClick = { navigateTo("notifications") },
                                modifier = Modifier.testTag("topbar_notifications_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unreadCount > 0) {
                                            Badge { Text("$unreadCount") }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Notifications, contentDescription = strings.navNotifications)
                                }
                            }
                            IconButton(
                                onClick = { navigateTo("profile") },
                                modifier = Modifier.testTag("topbar_profile_button")
                            ) {
                                Icon(Icons.Default.Person, contentDescription = strings.navProfile)
                            }
                            if (isAdmin) {
                                TextButton(
                                    onClick = { navigateTo("admin") },
                                    modifier = Modifier.testTag("topbar_admin_button")
                                ) {
                                    Text(strings.adminBadge, color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            navItems.forEach { (route, label, icon) ->
                                NavigationBarItem(
                                    selected = currentRoute == route,
                                    onClick = { navigateTo(route) },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = "home",
                        modifier = Modifier
                            .widthIn(max = 820.dp)
                            .fillMaxSize()
                    ) {
                        composable("home") {
                            HomeScreen(
                                account = account,
                                recentDiscussions = discussions,
                                settings = settings,
                                unreadNotificationsCount = unreadCount,
                                language = language,
                                onOpenCouncil = { navigateTo("council") },
                                onOpenCredits = { navigateTo("credits") },
                                onOpenVoucher = { navigateTo("voucher") },
                                onOpenNotifications = { navigateTo("notifications") },
                                onOpenProfile = { navigateTo("profile") },
                                onOpenDiscussion = { disc ->
                                    councilViewModel.selectDiscussion(disc.id)
                                    navigateTo("council")
                                }
                            )
                        }

                        composable("council") {
                            LiveCouncilScreen(
                                availableCredits = account?.balance ?: 0L,
                                activeDiscussion = activeDiscussion,
                                messages = activeMessages,
                                settings = settings,
                                isRunning = isCouncilRunning,
                                isTranscribingVoice = isTranscribingVoice,
                                streamingRole = streamingRole,
                                streamingText = streamingText,
                                liveStage = liveStage,
                                statusBanner = statusBanner,
                                language = language,
                                voiceManager = voiceManager,
                                onStartTextSession = { topic, instructions, complexity ->
                                    councilViewModel.startCouncilSession(
                                        topic = topic,
                                        instructions = instructions,
                                        complexity = complexity,
                                        inputMode = "text",
                                        language = language
                                    )
                                },
                                onSubmitVoiceNote = { bytes, complexity ->
                                    councilViewModel.submitVoiceNoteBytes(
                                        audioBytes = bytes,
                                        complexity = complexity,
                                        language = language
                                    )
                                },
                                onStartLiveVoiceSession = { spoken, complexity ->
                                    councilViewModel.startCouncilSession(
                                        topic = spoken,
                                        instructions = null,
                                        complexity = complexity,
                                        inputMode = "live_voice",
                                        language = language,
                                        onNewContributionAudio = { role, text ->
                                            voiceManager.speakSingle(role, text)
                                        }
                                    )
                                },
                                onSendFollowUp = { q ->
                                    councilViewModel.askFollowUp(q, language) { role, reply ->
                                        voiceManager.speakSingle(role, reply)
                                    }
                                },
                                onDismissBanner = { councilViewModel.clearStatusBanner() }
                            )
                        }

                        composable("history") {
                            DiscussionHistoryScreen(
                                discussions = discussions,
                                language = language,
                                onOpenDiscussion = { disc ->
                                    councilViewModel.selectDiscussion(disc.id)
                                    navigateTo("council")
                                },
                                onToggleSave = { id, saved -> councilViewModel.toggleSaveDiscussion(id, saved) }
                            )
                        }

                        composable("credits") {
                            CreditsScreen(
                                account = account,
                                transactions = transactions,
                                language = language,
                                onNavigateToVoucher = { navigateTo("voucher") }
                            )
                        }

                        composable("voucher") {
                            RedeemVoucherScreen(
                                currentBalance = account?.balance ?: 0L,
                                voucherStatus = voucherStatus,
                                language = language,
                                onRedeem = { code ->
                                    councilViewModel.redeemVoucher(account?.username ?: "user", code, language)
                                },
                                onClearStatus = { councilViewModel.clearVoucherStatus() }
                            )
                        }

                        composable("notifications") {
                            NotificationsScreen(
                                announcements = announcements,
                                personalNotifications = notifications,
                                language = language,
                                onMarkNotificationRead = { councilViewModel.markNotificationRead(it) }
                            )
                        }

                        composable("profile") {
                            ProfileScreen(
                                account = account,
                                isAdmin = isAdmin,
                                language = language,
                                onChangeLanguage = { councilViewModel.setLanguage(it) },
                                onOpenAdminDashboard = { navigateTo("admin") },
                                onSignOut = {
                                    voiceManager.stopSpeech()
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }

                        composable("admin") {
                            if (isAdmin) {
                                val adminViewModel: AdminViewModel = viewModel(
                                    key = "admin_${currentUser.uid}",
                                    factory = viewModelFactory {
                                        initializer {
                                            val app = checkNotNull(this[APPLICATION_KEY])
                                            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                                            AdminViewModel(AdminRepository(db, Firebase.auth))
                                        }
                                    }
                                )
                                val adminUsersState by adminViewModel.usersState.collectAsStateWithLifecycle()
                                val vouchers by adminViewModel.vouchersState.collectAsStateWithLifecycle()
                                val auditLogs by adminViewModel.auditLogsState.collectAsStateWithLifecycle()
                                val selectedUserDetail by adminViewModel.selectedUserDetail.collectAsStateWithLifecycle()
                                val adminFeedback by adminViewModel.adminFeedback.collectAsStateWithLifecycle()

                                BackHandler(enabled = selectedUserDetail == null) {
                                    navigateTo("home")
                                }

                                AdminDashboardScreen(
                                    usersState = adminUsersState,
                                    vouchers = vouchers,
                                    auditLogs = auditLogs,
                                    settings = settings,
                                    selectedUserDetail = selectedUserDetail,
                                    feedbackMessage = adminFeedback,
                                    onClearFeedback = { adminViewModel.clearFeedback() },
                                    onSelectUser = { adminViewModel.openUserDetail(it) },
                                    onCloseUserDetail = { adminViewModel.closeUserDetail() },
                                    onAdjustCredits = { uid, delta, reason -> adminViewModel.adjustCredits(uid, delta, reason) },
                                    onSetUserStatus = { uid, status, reason -> adminViewModel.setUserStatus(uid, status, reason) },
                                    onSendPersonalNotification = { uid, cat, title, body -> adminViewModel.sendPersonalNotification(uid, cat, title, body) },
                                    onGenerateVouchers = { custom, cr, max, count, exp, batch ->
                                        adminViewModel.generateVouchers(custom, cr, max, count, exp, batch)
                                    },
                                    onToggleVoucherActive = { code, active -> adminViewModel.toggleVoucherActive(code, active) },
                                    onSendGlobalAnnouncement = { cat, title, body -> adminViewModel.sendGlobalAnnouncement(cat, title, body) },
                                    onSaveSettings = { adminViewModel.saveSystemSettings(it) }
                                )
                            } else {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Unauthorized")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
