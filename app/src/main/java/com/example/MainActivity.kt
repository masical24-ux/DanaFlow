package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionType
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.ThemePreferences
import com.example.data.repository.FinanceRepository
import com.example.ui.FinanceViewModel
import com.example.ui.UiState
import com.example.ui.components.DanaFlowIcons
import com.example.ui.components.FloatingAiBubbleOverlay
import com.example.ui.screens.AddEditTransactionScreen
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FinancialCalendarScreen
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.RecurringTransactionsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SavingsGoalsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.screens.WalletsScreen
import com.example.ui.theme.DanaFlowTheme
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.PureWhite
import com.example.util.ReminderNotificationHelper
import com.example.util.WhatsAppBotHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class SubScreen {
    NONE,
    GUIDE,
    SAVINGS_GOALS,
    RECURRING_TRANSACTIONS,
    AI_ASSISTANT,
    WALLETS,
    CALENDAR
}

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DASHBOARD("Dashboard", DanaFlowIcons.Dashboard, DanaFlowIcons.DashboardOutlined, "nav_dashboard"),
    TRANSACTIONS("Transaksi", DanaFlowIcons.ReceiptLong, DanaFlowIcons.ReceiptLongOutlined, "nav_transactions"),
    ADD("Tambah", Icons.Rounded.Add, Icons.Rounded.Add, "nav_add"),
    REPORTS("Laporan", DanaFlowIcons.Assessment, DanaFlowIcons.AssessmentOutlined, "nav_reports"),
    SETTINGS("Pengaturan", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : ComponentActivity() {
    private var sharedWhatsappText by mutableStateOf<String?>(null)
    private var sharedWhatsappImageUri by mutableStateOf<Uri?>(null)
    private var pendingDispatchWaAlert by mutableStateOf(false)

    private fun extractSharedText(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        if (intent.type?.startsWith("text/") != true) return null
        return intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun extractSharedImageUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_SEND) return null
        if (intent.type?.startsWith("image/") != true) return null
        return IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must execute BEFORE setContent, ViewModels, or any Firebase SDK calls
        configureAppCheck(this, intent)
        sharedWhatsappText = extractSharedText(intent)
        sharedWhatsappImageUri = extractSharedImageUri(intent)
        pendingDispatchWaAlert =
            intent?.getBooleanExtra(ReminderNotificationHelper.EXTRA_DISPATCH_WA_ALERT, false) == true
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val themePrefs = remember(context) { ThemePreferences(context.applicationContext) }
            val themeMode by themePrefs.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.LIGHT)
            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DanaFlowTheme(darkTheme = isDark) {
                AppContent(
                    themePrefs = themePrefs,
                    themeMode = themeMode,
                    sharedWhatsappText = sharedWhatsappText,
                    onConsumeSharedWhatsappText = { sharedWhatsappText = null },
                    sharedWhatsappImageUri = sharedWhatsappImageUri,
                    onConsumeSharedWhatsappImageUri = { sharedWhatsappImageUri = null },
                    pendingDispatchWaAlert = pendingDispatchWaAlert,
                    onConsumeDispatchWaAlert = { pendingDispatchWaAlert = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedText(intent)?.let { sharedWhatsappText = it }
        extractSharedImageUri(intent)?.let { sharedWhatsappImageUri = it }
        if (intent.getBooleanExtra(ReminderNotificationHelper.EXTRA_DISPATCH_WA_ALERT, false)) {
            pendingDispatchWaAlert = true
        }
    }
}

@Composable
private fun AppContent(
    themePrefs: ThemePreferences,
    themeMode: ThemeMode,
    sharedWhatsappText: String?,
    onConsumeSharedWhatsappText: () -> Unit,
    sharedWhatsappImageUri: Uri?,
    onConsumeSharedWhatsappImageUri: () -> Unit,
    pendingDispatchWaAlert: Boolean,
    onConsumeDispatchWaAlert: () -> Unit,
    auth: FirebaseAuth = Firebase.auth
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var checkingAutoSignIn by remember { mutableStateOf(auth.currentUser == null) }

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { checkingAutoSignIn = false },
                onUnauthenticated = { checkingAutoSignIn = false },
                scope = scope
            )
        } else {
            checkingAutoSignIn = false
        }
    }

    val user = currentUser
    if (user == null) {
        if (checkingAutoSignIn) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else {
            AuthScreen(
                themePrefs = themePrefs,
                onAuthSuccess = { checkingAutoSignIn = false }
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: FinanceViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        FinanceViewModel(
                            repository = FinanceRepository(db, auth),
                            themePreferences = themePrefs,
                            currentUserId = uid,
                            initialDisplayName = user.displayName.orEmpty(),
                            initialEmail = user.email.orEmpty()
                        )
                    }
                }
            )
            DanaFlowShell(
                viewModel = viewModel,
                themeMode = themeMode,
                userPhotoUrl = user.photoUrl?.toString(),
                sharedWhatsappText = sharedWhatsappText,
                onConsumeSharedWhatsappText = onConsumeSharedWhatsappText,
                sharedWhatsappImageUri = sharedWhatsappImageUri,
                onConsumeSharedWhatsappImageUri = onConsumeSharedWhatsappImageUri,
                pendingDispatchWaAlert = pendingDispatchWaAlert,
                onConsumeDispatchWaAlert = onConsumeDispatchWaAlert,
                onSignOut = {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@Composable
private fun DanaFlowShell(
    viewModel: FinanceViewModel,
    themeMode: ThemeMode,
    userPhotoUrl: String?,
    sharedWhatsappText: String?,
    onConsumeSharedWhatsappText: () -> Unit,
    sharedWhatsappImageUri: Uri?,
    onConsumeSharedWhatsappImageUri: () -> Unit,
    pendingDispatchWaAlert: Boolean,
    onConsumeDispatchWaAlert: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val financeColors = LocalFinanceColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var lastSnackbarError by remember { mutableStateOf(false) }

    var currentTab by rememberSaveable { mutableStateOf(MainTab.DASHBOARD) }
    var editingTransaction by remember { mutableStateOf<FinancialTransaction?>(null) }
    var activeSubScreen by rememberSaveable { mutableStateOf(SubScreen.NONE) }
    var aiInitialTab by rememberSaveable { mutableIntStateOf(0) }
    var addTxDateOverrideMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    val saveableStateHolder = rememberSaveableStateHolder()

    LaunchedEffect(sharedWhatsappText) {
        if (!sharedWhatsappText.isNullOrBlank()) {
            aiInitialTab = 1
            activeSubScreen = SubScreen.AI_ASSISTANT
        }
    }

    LaunchedEffect(sharedWhatsappImageUri) {
        val uri = sharedWhatsappImageUri
        if (uri != null) {
            aiInitialTab = 2
            activeSubScreen = SubScreen.AI_ASSISTANT
            viewModel.parseReceiptUriWithAi(context, uri)
            onConsumeSharedWhatsappImageUri()
        }
    }

    LaunchedEffect(pendingDispatchWaAlert) {
        if (pendingDispatchWaAlert) {
            WhatsAppBotHelper.sendToWhatsApp(
                context = context,
                message = viewModel.buildWhatsappStatusReport(),
                whatsappNumber = viewModel.whatsappNumber.value,
                onNotify = viewModel::showMessage
            )
            onConsumeDispatchWaAlert()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            lastSnackbarError = event.isError
            snackbarHostState.showSnackbar(
                message = event.message,
                duration = SnackbarDuration.Short
            )
        }
    }

    LaunchedEffect(viewModel, context) {
        viewModel.notificationSignals.collect { signal ->
            if (signal.autoExecutedTitles.isNotEmpty()) {
                ReminderNotificationHelper.notifyAutoExecuted(context, signal.autoExecutedTitles)
            }
            if (signal.dueReminders.isNotEmpty()) {
                ReminderNotificationHelper.notifyDueReminders(context, signal.dueReminders)
            }
        }
    }

    LaunchedEffect(viewModel, context) {
        viewModel.lowBalanceSignals.collect { (currentBal, threshold) ->
            ReminderNotificationHelper.notifyLowBalance(context, currentBal, threshold)
        }
    }

    if (currentTab != MainTab.DASHBOARD && editingTransaction == null && activeSubScreen == SubScreen.NONE) {
        BackHandler {
            addTxDateOverrideMillis = null
            currentTab = MainTab.DASHBOARD
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = if (lastSnackbarError) financeColors.expense else MaterialTheme.colorScheme.primary,
                        contentColor = PureWhite,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            bottomBar = {
                if (!isWideScreen && editingTransaction == null && activeSubScreen == SubScreen.NONE) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val isAdd = tab == MainTab.ADD
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (tab != MainTab.ADD) addTxDateOverrideMillis = null
                                    currentTab = tab
                                },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    if (isAdd) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(financeColors.income),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = tab.label,
                                                tint = PureWhite,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = if (selected || isAdd) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen && editingTransaction == null && activeSubScreen == SubScreen.NONE) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (tab != MainTab.ADD) addTxDateOverrideMillis = null
                                    currentTab = tab
                                },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        when {
                            activeSubScreen == SubScreen.GUIDE -> {
                                GuideScreen(
                                    onBack = { activeSubScreen = SubScreen.NONE },
                                    onCopied = { msg -> viewModel.showMessage(msg) }
                                )
                            }
                            activeSubScreen == SubScreen.SAVINGS_GOALS -> {
                                val goalsState by viewModel.savingsGoalsState.collectAsStateWithLifecycle()
                                val entriesState by viewModel.savingsEntriesState.collectAsStateWithLifecycle()
                                val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                                SavingsGoalsScreen(
                                    goals = (goalsState as? UiState.Success)?.data ?: emptyList(),
                                    entries = (entriesState as? UiState.Success)?.data ?: emptyList(),
                                    isBusy = isBusy,
                                    onBack = { activeSubScreen = SubScreen.NONE },
                                    onSaveGoal = { id, title, targetAmt, initCurr, deadline, icon, color, notes ->
                                        viewModel.saveSavingsGoal(id, title, targetAmt, initCurr, deadline, icon, color, notes)
                                    },
                                    onDeleteGoal = viewModel::deleteSavingsGoal,
                                    onRecordEntry = { goal, entryType, amount, dateMs, note ->
                                        viewModel.recordSavingsEntry(goal, entryType, amount, dateMs, note)
                                    }
                                )
                            }
                            activeSubScreen == SubScreen.RECURRING_TRANSACTIONS -> {
                                val recurringState by viewModel.recurringTransactionsState.collectAsStateWithLifecycle()
                                val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
                                val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                                RecurringTransactionsScreen(
                                    rules = (recurringState as? UiState.Success)?.data ?: emptyList(),
                                    categories = (categoriesState as? UiState.Success)?.data ?: emptyList(),
                                    isBusy = isBusy,
                                    onBack = { activeSubScreen = SubScreen.NONE },
                                    onSaveRule = { id, title, kind, type, cat, amt, method, freq, dueMs, autoCreate, reminder, active, notes ->
                                        viewModel.saveRecurringTransaction(
                                            id, title, kind, type, cat, amt, method, freq, dueMs, autoCreate, reminder, active, notes
                                        )
                                    },
                                    onToggleActive = viewModel::toggleRecurringActive,
                                    onExecuteNow = viewModel::executeRecurringNow,
                                    onDeleteRule = viewModel::deleteRecurringTransaction
                                )
                            }
                            activeSubScreen == SubScreen.AI_ASSISTANT -> {
                                val aiFinancialSnapshot by viewModel.aiFinancialSnapshot.collectAsStateWithLifecycle()
                                val smartAlerts by viewModel.smartAlerts.collectAsStateWithLifecycle()
                                val aiChatMessages by viewModel.aiChatMessages.collectAsStateWithLifecycle()
                                val aiStreamingReply by viewModel.aiStreamingReply.collectAsStateWithLifecycle()
                                val aiIsResponding by viewModel.aiIsResponding.collectAsStateWithLifecycle()
                                val aiParseBusy by viewModel.aiParseBusy.collectAsStateWithLifecycle()
                                val aiParseError by viewModel.aiParseError.collectAsStateWithLifecycle()
                                val aiPendingDraft by viewModel.aiPendingDraft.collectAsStateWithLifecycle()
                                val aiLastReceiptUri by viewModel.aiLastReceiptUri.collectAsStateWithLifecycle()
                                val pendingBotCommands by viewModel.pendingBotCommands.collectAsStateWithLifecycle()
                                val botCommandReply by viewModel.botCommandReply.collectAsStateWithLifecycle()
                                val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
                                val walletsState by viewModel.walletsState.collectAsStateWithLifecycle()
                                val whatsappNumber by viewModel.whatsappNumber.collectAsStateWithLifecycle()
                                AiAssistantScreen(
                                    snapshot = aiFinancialSnapshot,
                                    alerts = smartAlerts,
                                    chatMessages = aiChatMessages,
                                    streamingReply = aiStreamingReply,
                                    isResponding = aiIsResponding,
                                    parseBusy = aiParseBusy,
                                    parseError = aiParseError,
                                    pendingDraft = aiPendingDraft,
                                    lastReceiptUri = aiLastReceiptUri,
                                    pendingBotCommands = pendingBotCommands,
                                    botCommandReply = botCommandReply,
                                    categories = (categoriesState as? UiState.Success)?.data ?: emptyList(),
                                    wallets = (walletsState as? UiState.Success)?.data ?: emptyList(),
                                    whatsappNumber = whatsappNumber,
                                    prefillSmartInput = sharedWhatsappText,
                                    initialModeTab = aiInitialTab,
                                    isDateLocked = viewModel::isDateLocked,
                                    onConsumePrefillSmartInput = onConsumeSharedWhatsappText,
                                    onAskQuestion = viewModel::askAiAssistant,
                                    onClearChat = viewModel::clearAiChat,
                                    onProcessWhatsappOrBotCommand = viewModel::handleWhatsappOrBotCommand,
                                    onPullBotWaQueue = viewModel::pullPendingBotCommandsFromSheet,
                                    onProcessQueuedBotCommand = viewModel::processQueuedBotCommand,
                                    onDismissQueuedBotCommand = viewModel::dismissQueuedBotCommand,
                                    onClearBotCommandReply = viewModel::clearBotCommandReply,
                                    onParseReceiptUri = viewModel::parseReceiptUriWithAi,
                                    onClearParseError = viewModel::clearAiParseError,
                                    onDismissDraft = viewModel::dismissAiDraft,
                                    onCheckDuplicates = { dateMs, type, amount, catId, desc ->
                                        viewModel.findPotentialDuplicates(
                                            dateEpochMillis = dateMs,
                                            type = type,
                                            amount = amount,
                                            categoryId = catId,
                                            description = desc
                                        )
                                    },
                                    onConfirmSaveDraft = { dateMs, type, cat, desc, amt, method, walletId, notes ->
                                        viewModel.confirmAndSaveAiDraft(
                                            dateEpochMillis = dateMs,
                                            type = type,
                                            category = cat,
                                            description = desc,
                                            amount = amt,
                                            paymentMethod = method,
                                            walletId = walletId,
                                            notes = notes
                                        )
                                    },
                                    onNotify = { msg, err -> viewModel.showMessage(msg, err) },
                                    onOpenGuide = { activeSubScreen = SubScreen.GUIDE },
                                    onBack = { activeSubScreen = SubScreen.NONE }
                                )
                            }
                            activeSubScreen == SubScreen.WALLETS -> {
                                val walletStatuses by viewModel.walletStatuses.collectAsStateWithLifecycle()
                                val walletTransfersState by viewModel.walletTransfersState.collectAsStateWithLifecycle()
                                val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                                WalletsScreen(
                                    walletStatuses = walletStatuses,
                                    transfers = (walletTransfersState as? UiState.Success)?.data ?: emptyList(),
                                    isBusy = isBusy,
                                    isDateLocked = viewModel::isDateLocked,
                                    onSaveWallet = viewModel::saveWallet,
                                    onDeleteWallet = viewModel::deleteWallet,
                                    onCreateTransfer = { from, to, amount, dateMs, note ->
                                        viewModel.createWalletTransfer(
                                            fromWallet = from,
                                            toWallet = to,
                                            amount = amount,
                                            dateEpochMillis = dateMs,
                                            note = note
                                        )
                                    },
                                    onDeleteTransfer = viewModel::deleteWalletTransfer,
                                    onBack = { activeSubScreen = SubScreen.NONE }
                                )
                            }
                            activeSubScreen == SubScreen.CALENDAR -> {
                                val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
                                val walletTransfersState by viewModel.walletTransfersState.collectAsStateWithLifecycle()
                                val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
                                val monthlyClosuresState by viewModel.monthlyClosuresState.collectAsStateWithLifecycle()
                                val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
                                val incomeAllocationMap by viewModel.incomeAllocationMap.collectAsStateWithLifecycle()
                                val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                                val profile = (profileState as? UiState.Success)?.data
                                FinancialCalendarScreen(
                                    transactions = (transactionsState as? UiState.Success)?.data ?: emptyList(),
                                    transfers = (walletTransfersState as? UiState.Success)?.data ?: emptyList(),
                                    categories = (categoriesState as? UiState.Success)?.data ?: emptyList(),
                                    monthlyClosures = (monthlyClosuresState as? UiState.Success)?.data ?: emptyList(),
                                    initialBalance = profile?.initialBalance ?: 0L,
                                    incomeAllocationMap = incomeAllocationMap,
                                    isBusy = isBusy,
                                    onEditTransaction = { tx ->
                                        activeSubScreen = SubScreen.NONE
                                        editingTransaction = tx
                                    },
                                    onAddTransactionForDate = { dateMs ->
                                        addTxDateOverrideMillis = dateMs
                                        activeSubScreen = SubScreen.NONE
                                        currentTab = MainTab.ADD
                                    },
                                    onSetMonthLock = viewModel::setMonthlyClosureLock,
                                    onBack = { activeSubScreen = SubScreen.NONE }
                                )
                            }
                            editingTransaction != null -> {
                                val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
                                val incomeFundStatuses by viewModel.incomeFundStatuses.collectAsStateWithLifecycle()
                                val walletStatuses by viewModel.walletStatuses.collectAsStateWithLifecycle()
                                val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                                AddEditTransactionScreen(
                                    editingTransaction = editingTransaction,
                                    categories = (categoriesState as? UiState.Success)?.data ?: emptyList(),
                                    incomeFundStatuses = incomeFundStatuses,
                                    walletStatuses = walletStatuses,
                                    isDateLocked = viewModel::isDateLocked,
                                    onCheckDuplicates = { dateMs, type, amount, catId, desc, ignoreId ->
                                        viewModel.findPotentialDuplicates(
                                            dateEpochMillis = dateMs,
                                            type = type,
                                            amount = amount,
                                            categoryId = catId,
                                            description = desc,
                                            ignoreTransactionId = ignoreId
                                        )
                                    },
                                    isBusy = isBusy,
                                    onSave = { id, dateMs, type, cat, desc, amt, method, notes, srcId, srcLabel, walletId ->
                                        viewModel.saveTransaction(
                                            existingId = id,
                                            dateEpochMillis = dateMs,
                                            type = type,
                                            category = cat,
                                            description = desc,
                                            amount = amt,
                                            paymentMethod = method,
                                            notes = notes,
                                            sourceIncomeId = srcId,
                                            sourceIncomeLabel = srcLabel,
                                            walletId = walletId,
                                            onSuccess = { editingTransaction = null }
                                        )
                                    },
                                    onDelete = { txId ->
                                        viewModel.deleteTransaction(txId) {
                                            editingTransaction = null
                                        }
                                    },
                                    onCancel = { editingTransaction = null },
                                    onCreateCategory = { name, type ->
                                        viewModel.saveCategory(
                                            categoryId = null,
                                            name = name,
                                            type = type,
                                            iconKey = if (type == TransactionType.INCOME) "attach_money" else "shopping_bag",
                                            colorHex = if (type == TransactionType.INCOME) "#059669" else "#DC2626"
                                        )
                                    },
                                    onOpenAiSmartCapture = { tabIdx ->
                                        editingTransaction = null
                                        aiInitialTab = tabIdx
                                        activeSubScreen = SubScreen.AI_ASSISTANT
                                    }
                                )
                            }
                            else -> saveableStateHolder.SaveableStateProvider(currentTab) {
                                when (currentTab) {
                                    MainTab.DASHBOARD -> {
                                        val metrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()
                                        val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
                                        val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
                                        val incomeAllocationMap by viewModel.incomeAllocationMap.collectAsStateWithLifecycle()
                                        val savingsGoalsState by viewModel.savingsGoalsState.collectAsStateWithLifecycle()
                                        val recurringState by viewModel.recurringTransactionsState.collectAsStateWithLifecycle()
                                        val dueReminders by viewModel.dueRecurringReminders.collectAsStateWithLifecycle()
                                        val walletStatuses by viewModel.walletStatuses.collectAsStateWithLifecycle()
                                        val smartAlerts by viewModel.smartAlerts.collectAsStateWithLifecycle()
                                        val lockedMonthKeys by viewModel.lockedMonthKeys.collectAsStateWithLifecycle()
                                        val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                                        DashboardScreen(
                                            metrics = metrics,
                                            profile = (profileState as? UiState.Success)?.data,
                                            categories = (categoriesState as? UiState.Success)?.data ?: emptyList(),
                                            incomeAllocationMap = incomeAllocationMap,
                                            savingsGoals = (savingsGoalsState as? UiState.Success)?.data ?: emptyList(),
                                            recurringRules = (recurringState as? UiState.Success)?.data ?: emptyList(),
                                            dueReminders = dueReminders,
                                            walletStatuses = walletStatuses,
                                            smartAlerts = smartAlerts,
                                            lockedMonthCount = lockedMonthKeys.size,
                                            userPhotoUrl = userPhotoUrl,
                                            isBusy = isBusy,
                                            onAddTransaction = {
                                                addTxDateOverrideMillis = null
                                                currentTab = MainTab.ADD
                                            },
                                            onEditTransaction = { tx -> editingTransaction = tx },
                                            onSeeAllTransactions = { currentTab = MainTab.TRANSACTIONS },
                                            onOpenSheetsSettings = { currentTab = MainTab.SETTINGS },
                                            onQuickSync = { viewModel.pushAllToSheets() },
                                            onOpenSavingsGoals = { activeSubScreen = SubScreen.SAVINGS_GOALS },
                                            onOpenRecurringTransactions = { activeSubScreen = SubScreen.RECURRING_TRANSACTIONS },
                                            onExecuteRecurringNow = viewModel::executeRecurringNow,
                                            onOpenWallets = { activeSubScreen = SubScreen.WALLETS },
                                            onOpenCalendar = { activeSubScreen = SubScreen.CALENDAR },
                                            onSendAlertsToWhatsApp = {
                                                WhatsAppBotHelper.sendToWhatsApp(
                                                    context = context,
                                                    message = viewModel.buildWhatsappStatusReport(),
                                                    whatsappNumber = viewModel.whatsappNumber.value,
                                                    onNotify = viewModel::showMessage
                                                )
                                            }
                                        )
                                    }
                                    MainTab.TRANSACTIONS -> {
                                        val filteredTransactions by viewModel.filteredTransactions.collectAsStateWithLifecycle()
                                        val filterState by viewModel.filterState.collectAsStateWithLifecycle()
                                        val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
                                        val incomeAllocationMap by viewModel.incomeAllocationMap.collectAsStateWithLifecycle()
                                        TransactionsScreen(
                                            transactions = filteredTransactions,
                                            categories = (categoriesState as? UiState.Success)?.data ?: emptyList(),
                                            filterState = filterState,
                                            incomeAllocationMap = incomeAllocationMap,
                                            onSearchChange = viewModel::updateSearchQuery,
                                            onTypeFilterChange = viewModel::updateTypeFilter,
                                            onCategoryFilterChange = viewModel::updateCategoryFilter,
                                            onSpecificDateChange = viewModel::updateSpecificDateFilter,
                                            onMonthYearChange = viewModel::updateMonthYearFilter,
                                            onSortOrderChange = viewModel::updateSortOrder,
                                            onClearFilters = viewModel::clearFilters,
                                            onEditTransaction = { tx -> editingTransaction = tx }
                                        )
                                    }
                                    MainTab.ADD -> {
                                        val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
                                        val incomeFundStatuses by viewModel.incomeFundStatuses.collectAsStateWithLifecycle()
                                        val walletStatuses by viewModel.walletStatuses.collectAsStateWithLifecycle()
                                        val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                                        AddEditTransactionScreen(
                                            editingTransaction = null,
                                            categories = (categoriesState as? UiState.Success)?.data ?: emptyList(),
                                            incomeFundStatuses = incomeFundStatuses,
                                            walletStatuses = walletStatuses,
                                            initialDateOverrideMillis = addTxDateOverrideMillis,
                                            isDateLocked = viewModel::isDateLocked,
                                            onCheckDuplicates = { dateMs, type, amount, catId, desc, ignoreId ->
                                                viewModel.findPotentialDuplicates(
                                                    dateEpochMillis = dateMs,
                                                    type = type,
                                                    amount = amount,
                                                    categoryId = catId,
                                                    description = desc,
                                                    ignoreTransactionId = ignoreId
                                                )
                                            },
                                            isBusy = isBusy,
                                            onSave = { id, dateMs, type, cat, desc, amt, method, notes, srcId, srcLabel, walletId ->
                                                viewModel.saveTransaction(
                                                    existingId = id,
                                                    dateEpochMillis = dateMs,
                                                    type = type,
                                                    category = cat,
                                                    description = desc,
                                                    amount = amt,
                                                    paymentMethod = method,
                                                    notes = notes,
                                                    sourceIncomeId = srcId,
                                                    sourceIncomeLabel = srcLabel,
                                                    walletId = walletId,
                                                    onSuccess = {
                                                        addTxDateOverrideMillis = null
                                                        currentTab = MainTab.DASHBOARD
                                                    }
                                                )
                                            },
                                            onDelete = {},
                                            onCancel = {
                                                addTxDateOverrideMillis = null
                                                currentTab = MainTab.DASHBOARD
                                            },
                                            onCreateCategory = { name, type ->
                                                viewModel.saveCategory(
                                                    categoryId = null,
                                                    name = name,
                                                    type = type,
                                                    iconKey = if (type == TransactionType.INCOME) "attach_money" else "shopping_bag",
                                                    colorHex = if (type == TransactionType.INCOME) "#00967D" else "#D94A5A"
                                                )
                                            },
                                            onOpenAiSmartCapture = { tabIdx ->
                                                aiInitialTab = tabIdx
                                                activeSubScreen = SubScreen.AI_ASSISTANT
                                            }
                                        )
                                    }
                                    MainTab.REPORTS -> {
                                        val reportPeriod by viewModel.reportPeriod.collectAsStateWithLifecycle()
                                        val reportData by viewModel.reportData.collectAsStateWithLifecycle()
                                        val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
                                        val savingsGoalsState by viewModel.savingsGoalsState.collectAsStateWithLifecycle()
                                        val recurringState by viewModel.recurringTransactionsState.collectAsStateWithLifecycle()
                                        ReportsScreen(
                                            reportData = reportData,
                                            selectedPeriod = reportPeriod,
                                            categories = (categoriesState as? UiState.Success)?.data ?: emptyList(),
                                            savingsGoals = (savingsGoalsState as? UiState.Success)?.data ?: emptyList(),
                                            recurringRules = (recurringState as? UiState.Success)?.data ?: emptyList(),
                                            onPeriodChange = viewModel::setReportPeriod,
                                            onShiftPeriod = viewModel::shiftReportAnchor,
                                            onResetToday = viewModel::resetReportAnchorToToday,
                                            onBackToDashboard = { currentTab = MainTab.DASHBOARD },
                                            onOpenTransactionsForCategory = { catId ->
                                                if (catId.isNotBlank()) {
                                                    viewModel.updateCategoryFilter(catId)
                                                }
                                                currentTab = MainTab.TRANSACTIONS
                                            },
                                            onOpenSavingsGoals = { activeSubScreen = SubScreen.SAVINGS_GOALS },
                                            onOpenRecurringTransactions = { activeSubScreen = SubScreen.RECURRING_TRANSACTIONS },
                                            onNotify = { msg, err -> viewModel.showMessage(msg, err) }
                                        )
                                    }
                                    MainTab.SETTINGS -> {
                                        val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
                                        val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
                                        val whatsappNumber by viewModel.whatsappNumber.collectAsStateWithLifecycle()
                                        val lowBalanceThreshold by viewModel.lowBalanceThreshold.collectAsStateWithLifecycle()
                                        val walletsState by viewModel.walletsState.collectAsStateWithLifecycle()
                                        val lockedMonthKeys by viewModel.lockedMonthKeys.collectAsStateWithLifecycle()
                                        val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                                        SettingsScreen(
                                            profile = (profileState as? UiState.Success)?.data,
                                            userPhotoUrl = userPhotoUrl,
                                            categories = (categoriesState as? UiState.Success)?.data ?: emptyList(),
                                            themeMode = themeMode,
                                            whatsappNumber = whatsappNumber,
                                            lowBalanceThreshold = lowBalanceThreshold,
                                            walletCount = ((walletsState as? UiState.Success)?.data ?: emptyList()).size,
                                            lockedMonthCount = lockedMonthKeys.size,
                                            isBusy = isBusy,
                                            onUpdateUserProfile = viewModel::updateUserProfileInfo,
                                            onUpdateInitialBalance = viewModel::updateInitialBalance,
                                            onSaveWhatsappNumber = viewModel::setWhatsappNumber,
                                            onSaveLowBalanceThreshold = viewModel::setLowBalanceThreshold,
                                            onSaveSpreadsheetConfig = viewModel::saveSpreadsheetConfig,
                                            onTestConnection = viewModel::testSpreadsheetConnection,
                                            onPushAllToSheets = viewModel::pushAllToSheets,
                                            onPullFromSheets = viewModel::pullFromSheets,
                                            onSaveCategory = { id, name, type, icon, color ->
                                                viewModel.saveCategory(id, name, type, icon, color)
                                            },
                                            onDeleteCategory = viewModel::deleteCategory,
                                            onThemeModeChange = viewModel::setThemeMode,
                                            onOpenGuide = { activeSubScreen = SubScreen.GUIDE },
                                            onOpenSavingsGoals = { activeSubScreen = SubScreen.SAVINGS_GOALS },
                                            onOpenRecurringTransactions = { activeSubScreen = SubScreen.RECURRING_TRANSACTIONS },
                                            onOpenAiAssistant = {
                                                aiInitialTab = 0
                                                activeSubScreen = SubScreen.AI_ASSISTANT
                                            },
                                            onOpenWallets = { activeSubScreen = SubScreen.WALLETS },
                                            onOpenCalendar = { activeSubScreen = SubScreen.CALENDAR },
                                            onSignOut = onSignOut
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (activeSubScreen == SubScreen.NONE && editingTransaction == null && currentTab != MainTab.ADD) {
            FloatingAiBubbleOverlay(
                onOpenAiTab = { tabIdx ->
                    aiInitialTab = tabIdx
                    activeSubScreen = SubScreen.AI_ASSISTANT
                },
                onShareStatusToWhatsApp = {
                    WhatsAppBotHelper.sendToWhatsApp(
                        context = context,
                        message = viewModel.buildWhatsappStatusReport(),
                        whatsappNumber = viewModel.whatsappNumber.value,
                        onNotify = viewModel::showMessage
                    )
                },
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            )
        }
    }
}
