package com.example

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Dashboard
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
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
import com.example.ui.screens.AddEditTransactionScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.RecurringTransactionsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SavingsGoalsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.theme.DanaFlowTheme
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.PureWhite
import com.example.util.ReminderNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class SubScreen {
    NONE,
    GUIDE,
    SAVINGS_GOALS,
    RECURRING_TRANSACTIONS
}

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DASHBOARD("Dashboard", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    TRANSACTIONS("Transaksi", Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong, "nav_transactions"),
    ADD("Tambah", Icons.Rounded.Add, Icons.Rounded.Add, "nav_add"),
    REPORTS("Laporan", Icons.Rounded.Assessment, Icons.Outlined.Assessment, "nav_reports"),
    SETTINGS("Pengaturan", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                AppContent(themePrefs = themePrefs, themeMode = themeMode)
            }
        }
    }
}

@Composable
private fun AppContent(
    themePrefs: ThemePreferences,
    themeMode: ThemeMode,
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
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val financeColors = LocalFinanceColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var lastSnackbarError by remember { mutableStateOf(false) }

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
    val savingsGoalsState by viewModel.savingsGoalsState.collectAsStateWithLifecycle()
    val savingsEntriesState by viewModel.savingsEntriesState.collectAsStateWithLifecycle()
    val recurringState by viewModel.recurringTransactionsState.collectAsStateWithLifecycle()
    val dueReminders by viewModel.dueRecurringReminders.collectAsStateWithLifecycle()
    val incomeAllocationMap by viewModel.incomeAllocationMap.collectAsStateWithLifecycle()
    val incomeFundStatuses by viewModel.incomeFundStatuses.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val categories = (categoriesState as? UiState.Success)?.data ?: emptyList()
    val savingsGoals = (savingsGoalsState as? UiState.Success)?.data ?: emptyList()
    val savingsEntries = (savingsEntriesState as? UiState.Success)?.data ?: emptyList()
    val recurringRules = (recurringState as? UiState.Success)?.data ?: emptyList()

    var currentTab by rememberSaveable { mutableStateOf(MainTab.DASHBOARD) }
    var editingTransaction by remember { mutableStateOf<FinancialTransaction?>(null) }
    var activeSubScreen by rememberSaveable { mutableStateOf(SubScreen.NONE) }
    val saveableStateHolder = rememberSaveableStateHolder()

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

    if (currentTab != MainTab.DASHBOARD && editingTransaction == null && activeSubScreen == SubScreen.NONE) {
        BackHandler { currentTab = MainTab.DASHBOARD }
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
                                onClick = { currentTab = tab },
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
                                onClick = { currentTab = tab },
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
                                SavingsGoalsScreen(
                                    goals = savingsGoals,
                                    entries = savingsEntries,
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
                                RecurringTransactionsScreen(
                                    rules = recurringRules,
                                    categories = categories,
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
                            editingTransaction != null -> {
                                AddEditTransactionScreen(
                                    editingTransaction = editingTransaction,
                                    categories = categories,
                                    incomeFundStatuses = incomeFundStatuses,
                                    isBusy = isBusy,
                                    onSave = { id, dateMs, type, cat, desc, amt, method, notes, srcId, srcLabel ->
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
                                    }
                                )
                            }
                            else -> saveableStateHolder.SaveableStateProvider(currentTab) {
                                when (currentTab) {
                                    MainTab.DASHBOARD -> {
                                        val metrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()
                                        DashboardScreen(
                                            metrics = metrics,
                                            profile = profile,
                                            categories = categories,
                                            incomeAllocationMap = incomeAllocationMap,
                                            savingsGoals = savingsGoals,
                                            recurringRules = recurringRules,
                                            dueReminders = dueReminders,
                                            userPhotoUrl = userPhotoUrl,
                                            isBusy = isBusy,
                                            onAddTransaction = { currentTab = MainTab.ADD },
                                            onEditTransaction = { tx -> editingTransaction = tx },
                                            onSeeAllTransactions = { currentTab = MainTab.TRANSACTIONS },
                                            onOpenSheetsSettings = { currentTab = MainTab.SETTINGS },
                                            onQuickSync = { viewModel.pushAllToSheets() },
                                            onUpdateInitialBalance = viewModel::updateInitialBalance,
                                            onOpenSavingsGoals = { activeSubScreen = SubScreen.SAVINGS_GOALS },
                                            onOpenRecurringTransactions = { activeSubScreen = SubScreen.RECURRING_TRANSACTIONS },
                                            onExecuteRecurringNow = viewModel::executeRecurringNow
                                        )
                                    }
                                    MainTab.TRANSACTIONS -> {
                                        val filteredTransactions by viewModel.filteredTransactions.collectAsStateWithLifecycle()
                                        val filterState by viewModel.filterState.collectAsStateWithLifecycle()
                                        TransactionsScreen(
                                            transactions = filteredTransactions,
                                            categories = categories,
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
                                    MainTab.ADD -> AddEditTransactionScreen(
                                        editingTransaction = null,
                                        categories = categories,
                                        incomeFundStatuses = incomeFundStatuses,
                                        isBusy = isBusy,
                                        onSave = { id, dateMs, type, cat, desc, amt, method, notes, srcId, srcLabel ->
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
                                                onSuccess = { currentTab = MainTab.DASHBOARD }
                                            )
                                        },
                                        onDelete = {},
                                        onCancel = { currentTab = MainTab.DASHBOARD },
                                        onCreateCategory = { name, type ->
                                            viewModel.saveCategory(
                                                categoryId = null,
                                                name = name,
                                                type = type,
                                                iconKey = if (type == TransactionType.INCOME) "attach_money" else "shopping_bag",
                                                colorHex = if (type == TransactionType.INCOME) "#00967D" else "#D94A5A"
                                            )
                                        }
                                    )
                                    MainTab.REPORTS -> {
                                        val reportPeriod by viewModel.reportPeriod.collectAsStateWithLifecycle()
                                        val reportData by viewModel.reportData.collectAsStateWithLifecycle()
                                        ReportsScreen(
                                            reportData = reportData,
                                            selectedPeriod = reportPeriod,
                                            categories = categories,
                                            savingsGoals = savingsGoals,
                                            recurringRules = recurringRules,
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
                                    MainTab.SETTINGS -> SettingsScreen(
                                        profile = profile,
                                        userPhotoUrl = userPhotoUrl,
                                        categories = categories,
                                        themeMode = themeMode,
                                        isBusy = isBusy,
                                        onUpdateUserProfile = viewModel::updateUserProfileInfo,
                                        onUpdateInitialBalance = viewModel::updateInitialBalance,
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
}
