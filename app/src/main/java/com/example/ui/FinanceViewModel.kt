package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiChatTurn
import com.example.ai.AiInputSource
import com.example.ai.DanaFlowAiService
import com.example.ai.FinancialContextSnapshot
import com.example.ai.ParsedTransactionDraft
import com.example.data.model.FinancialTransaction
import com.example.data.model.MonthlyClosure
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringTemplateKind
import com.example.data.model.RecurringTransaction
import com.example.data.model.SavingsEntry
import com.example.data.model.SavingsEntryType
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.data.model.WalletTransfer
import com.example.data.model.WalletType
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.ThemePreferences
import com.example.data.repository.FinanceRepository
import com.example.data.sheets.BotWaCommandRow
import com.example.data.sheets.SheetAuditLogEntry
import com.example.data.sheets.WorkspaceSyncSnapshot
import com.example.export.ReportData
import com.example.export.ReportPeriod
import com.example.util.DuplicateMatchResult
import com.example.util.DuplicateTransactionDetector
import com.example.util.Formatters
import com.example.util.WhatsAppBotCommand
import com.example.util.WhatsAppBotHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import java.util.UUID

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class TransactionTypeFilter(val labelId: String) {
    ALL("Semua"),
    INCOME("Pemasukan"),
    EXPENSE("Pengeluaran")
}

enum class TransactionSortOrder(val labelId: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama"),
    HIGHEST("Nominal Terbesar"),
    LOWEST("Nominal Terkecil")
}

data class TransactionFilterState(
    val searchQuery: String = "",
    val typeFilter: TransactionTypeFilter = TransactionTypeFilter.ALL,
    val categoryId: String? = null,
    val specificDateMillis: Long? = null,
    val filterMonthZeroBased: Int? = null,
    val filterYear: Int? = null,
    val sortOrder: TransactionSortOrder = TransactionSortOrder.NEWEST
)

data class SnackbarEvent(
    val message: String,
    val isError: Boolean = false
)

class FinanceViewModel(
    private val repository: FinanceRepository,
    private val themePreferences: ThemePreferences,
    private val currentUserId: String,
    private val initialDisplayName: String,
    private val initialEmail: String,
    private val aiService: DanaFlowAiService = DanaFlowAiService()
) : ViewModel() {

    private val recurringMutex = Mutex()
    private val executedDueGuard = mutableSetOf<String>()
    private var lastNotifiedDueKey: String = ""
    private var lastLowBalanceNotifiedKey: String = ""

    private val _events = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SnackbarEvent> = _events.asSharedFlow()

    private val _notificationSignals = MutableSharedFlow<RecurringNotificationSignal>(extraBufferCapacity = 4)
    val notificationSignals: SharedFlow<RecurringNotificationSignal> = _notificationSignals.asSharedFlow()

    private val _lowBalanceSignals = MutableSharedFlow<Pair<Long, Long>>(extraBufferCapacity = 4)
    val lowBalanceSignals: SharedFlow<Pair<Long, Long>> = _lowBalanceSignals.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _filterState = MutableStateFlow(TransactionFilterState())
    val filterState: StateFlow<TransactionFilterState> = _filterState.asStateFlow()

    private val _reportPeriod = MutableStateFlow(ReportPeriod.MONTHLY)
    val reportPeriod: StateFlow<ReportPeriod> = _reportPeriod.asStateFlow()

    private val _reportAnchorMillis = MutableStateFlow(System.currentTimeMillis())
    val reportAnchorMillis: StateFlow<Long> = _reportAnchorMillis.asStateFlow()

    // AI Assistant & Smart Extraction states
    private val _aiChatMessages = MutableStateFlow<List<AiChatTurn>>(emptyList())
    val aiChatMessages: StateFlow<List<AiChatTurn>> = _aiChatMessages.asStateFlow()

    private val _aiStreamingReply = MutableStateFlow<String?>(null)
    val aiStreamingReply: StateFlow<String?> = _aiStreamingReply.asStateFlow()

    private val _aiIsResponding = MutableStateFlow(false)
    val aiIsResponding: StateFlow<Boolean> = _aiIsResponding.asStateFlow()

    private val _aiParseBusy = MutableStateFlow(false)
    val aiParseBusy: StateFlow<Boolean> = _aiParseBusy.asStateFlow()

    private val _aiParseError = MutableStateFlow<String?>(null)
    val aiParseError: StateFlow<String?> = _aiParseError.asStateFlow()

    private val _aiPendingDraft = MutableStateFlow<ParsedTransactionDraft?>(null)
    val aiPendingDraft: StateFlow<ParsedTransactionDraft?> = _aiPendingDraft.asStateFlow()

    private val _aiLastReceiptUri = MutableStateFlow<Uri?>(null)
    val aiLastReceiptUri: StateFlow<Uri?> = _aiLastReceiptUri.asStateFlow()

    private val _pendingBotCommands = MutableStateFlow<List<BotWaCommandRow>>(emptyList())
    val pendingBotCommands: StateFlow<List<BotWaCommandRow>> = _pendingBotCommands.asStateFlow()

    private val _botCommandReply = MutableStateFlow<String?>(null)
    val botCommandReply: StateFlow<String?> = _botCommandReply.asStateFlow()

    private var activeBotCommandId: String? = null
    private val workspaceSyncMutex = Mutex()
    private val pendingAuditLogs = mutableListOf<SheetAuditLogEntry>()
    private var pendingSyncAllTabs = false
    private var pendingSyncWallets = false
    private var pendingSyncSavings = false
    private var pendingSyncRecurring = false
    private var pendingSyncTransfers = false
    private var pendingSyncClosures = false
    private var pendingSyncCategories = false
    private var workspaceSyncJob: kotlinx.coroutines.Job? = null

    val themeMode: StateFlow<ThemeMode> = themePreferences.themeMode
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ThemeMode.LIGHT
        )

    val whatsappNumber: StateFlow<String> = themePreferences.whatsappNumber
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ""
        )

    val lowBalanceThreshold: StateFlow<Long> = themePreferences.lowBalanceThreshold
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ThemePreferences.DEFAULT_LOW_BALANCE_THRESHOLD
        )

    private fun <T> Flow<T>.asFirestoreUiState(errorLabel: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, errorLabel, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: errorLabel))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).asFirestoreUiState("Gagal memuat profil")

    val transactionsState: StateFlow<UiState<List<FinancialTransaction>>> =
        repository.observeTransactions(currentUserId).asFirestoreUiState("Gagal memuat transaksi")

    val categoriesState: StateFlow<UiState<List<TransactionCategory>>> =
        repository.observeCategories(currentUserId).asFirestoreUiState("Gagal memuat kategori")

    val savingsGoalsState: StateFlow<UiState<List<SavingsGoal>>> =
        repository.observeSavingsGoals(currentUserId).asFirestoreUiState("Gagal memuat target tabungan")

    val savingsEntriesState: StateFlow<UiState<List<SavingsEntry>>> =
        repository.observeSavingsEntries(currentUserId).asFirestoreUiState("Gagal memuat riwayat tabungan")

    val recurringTransactionsState: StateFlow<UiState<List<RecurringTransaction>>> =
        repository.observeRecurringTransactions(currentUserId).asFirestoreUiState("Gagal memuat transaksi berulang")

    val walletsState: StateFlow<UiState<List<Wallet>>> =
        repository.observeWallets(currentUserId).asFirestoreUiState("Gagal memuat dompet")

    val walletTransfersState: StateFlow<UiState<List<WalletTransfer>>> =
        repository.observeWalletTransfers(currentUserId).asFirestoreUiState("Gagal memuat transfer dompet")

    val monthlyClosuresState: StateFlow<UiState<List<MonthlyClosure>>> =
        repository.observeMonthlyClosures(currentUserId).asFirestoreUiState("Gagal memuat tutup buku")

    val lockedMonthKeys: StateFlow<Set<String>> = monthlyClosuresState
        .map { state ->
            val list = (state as? UiState.Success)?.data ?: emptyList()
            list.filter { it.locked }.map { it.monthKey }.toSet()
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptySet()
        )

    val walletStatuses: StateFlow<List<WalletStatus>> = combine(
        walletsState,
        transactionsState,
        walletTransfersState
    ) { wState, txState, trState ->
        val wallets = (wState as? UiState.Success)?.data ?: emptyList()
        val txs = (txState as? UiState.Success)?.data ?: emptyList()
        val transfers = (trState as? UiState.Success)?.data ?: emptyList()
        FinanceComputations.computeWalletStatuses(wallets, txs, transfers)
    }.distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val incomeAllocationMap: StateFlow<Map<String, Long>> = transactionsState
        .map { state ->
            val txs = (state as? UiState.Success)?.data ?: emptyList()
            FinanceComputations.computeIncomeAllocationMap(txs)
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyMap()
        )

    val incomeFundStatuses: StateFlow<List<IncomeFundStatus>> = combine(
        transactionsState,
        incomeAllocationMap
    ) { state, allocMap ->
        val txs = (state as? UiState.Success)?.data ?: emptyList()
        FinanceComputations.computeIncomeFundStatuses(txs, allocMap)
    }.distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val dueRecurringReminders: StateFlow<List<RecurringTransaction>> = recurringTransactionsState
        .map { state ->
            val rules = (state as? UiState.Success)?.data ?: emptyList()
            val now = System.currentTimeMillis()
            rules.filter { rule ->
                rule.active && rule.reminderEnabled && Formatters.daysUntil(rule.nextDueEpochMillis, now) <= 3
            }.sortedBy { it.nextDueEpochMillis }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val dashboardMetrics: StateFlow<DashboardMetrics> = combine(
        transactionsState,
        userProfileState
    ) { txState, profileState ->
        val list = (txState as? UiState.Success)?.data ?: emptyList()
        val initialBal = (profileState as? UiState.Success)?.data?.initialBalance ?: 0L
        FinanceComputations.computeDashboardMetrics(list, initialBal)
    }.distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = DashboardMetrics(
                initialBalance = 0L,
                totalBalance = 0L,
                monthIncome = 0L,
                monthExpense = 0L,
                monthNetDifference = 0L,
                monthlySeries = emptyList(),
                recentTransactions = emptyList(),
                pendingSyncCount = 0
            )
        )

    val smartAlerts: StateFlow<SmartAlertsSummary> = combine(
        dashboardMetrics,
        walletStatuses,
        dueRecurringReminders,
        lowBalanceThreshold,
        transactionsState
    ) { metrics, wallets, due, threshold, txState ->
        val hasLoadedTxs = txState is UiState.Success
        val isLow = hasLoadedTxs && threshold > 0L && metrics.totalBalance <= threshold
        val negWallets = wallets.filter { it.currentBalance < 0L }
        SmartAlertsSummary(
            isLowBalance = isLow,
            currentTotalBalance = metrics.totalBalance,
            lowBalanceThreshold = threshold,
            negativeWallets = negWallets,
            dueReminders = due
        )
    }.distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = SmartAlertsSummary()
        )

    val aiFinancialSnapshot: StateFlow<FinancialContextSnapshot> = combine(
        userProfileState,
        transactionsState,
        walletStatuses,
        dueRecurringReminders,
        savingsGoalsState
    ) { profState, txState, wStatuses, due, goals ->
        val profile = (profState as? UiState.Success)?.data
        val txs = (txState as? UiState.Success)?.data ?: emptyList()
        val goalList = (goals as? UiState.Success)?.data ?: emptyList()
        FinanceComputations.buildFinancialContextSnapshot(
            userName = profile?.displayName?.ifBlank { initialDisplayName } ?: initialDisplayName,
            transactions = txs,
            initialBalance = profile?.initialBalance ?: 0L,
            walletStatuses = wStatuses,
            dueReminders = due,
            savingsGoals = goalList
        )
    }.distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = FinanceComputations.buildFinancialContextSnapshot(
                userName = initialDisplayName,
                transactions = emptyList(),
                initialBalance = 0L,
                walletStatuses = emptyList(),
                dueReminders = emptyList(),
                savingsGoals = emptyList()
            )
        )

    val filteredTransactions: StateFlow<List<FinancialTransaction>> = combine(
        transactionsState,
        _filterState
    ) { txState, filter ->
        val all = (txState as? UiState.Success)?.data ?: emptyList()
        FinanceComputations.applyFilters(all, filter)
    }.distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val reportData: StateFlow<ReportData> = combine(
        transactionsState,
        categoriesState,
        userProfileState,
        _reportPeriod,
        _reportAnchorMillis
    ) { txState, catState, profileState, period, anchor ->
        val all = (txState as? UiState.Success)?.data ?: emptyList()
        val cats = (catState as? UiState.Success)?.data ?: emptyList()
        val initialBal = (profileState as? UiState.Success)?.data?.initialBalance ?: 0L
        FinanceComputations.buildReportData(all, cats, initialBal, period, anchor)
    }.distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = FinanceComputations.buildReportData(
                emptyList(), emptyList(), 0L, ReportPeriod.MONTHLY, System.currentTimeMillis()
            )
        )

    init {
        viewModelScope.launch {
            val pendingUsername = themePreferences.consumePendingUsername()
            repository.ensureUserInitialized(
                userId = currentUserId,
                displayName = initialDisplayName,
                email = initialEmail,
                pendingUsername = pendingUsername
            )
        }
        viewModelScope.launch {
            recurringTransactionsState.collect { state ->
                val rules = (state as? UiState.Success)?.data ?: return@collect
                if (rules.isNotEmpty()) {
                    processDueRecurringRules(rules)
                }
            }
        }
        viewModelScope.launch {
            smartAlerts.collect { alert ->
                if (alert.isLowBalance) {
                    val key = "${alert.currentTotalBalance}_${alert.lowBalanceThreshold}"
                    if (key != lastLowBalanceNotifiedKey) {
                        lastLowBalanceNotifiedKey = key
                        _lowBalanceSignals.tryEmit(alert.currentTotalBalance to alert.lowBalanceThreshold)
                    }
                } else {
                    lastLowBalanceNotifiedKey = ""
                }
            }
        }
    }

    fun isDateLocked(epochMillis: Long): Boolean {
        return Formatters.monthKey(epochMillis) in lockedMonthKeys.value
    }

    fun findPotentialDuplicates(
        dateEpochMillis: Long,
        type: TransactionType,
        amount: Long,
        categoryId: String,
        description: String,
        ignoreTransactionId: String? = null
    ): List<DuplicateMatchResult> {
        val txs = (transactionsState.value as? UiState.Success)?.data ?: emptyList()
        return DuplicateTransactionDetector.findPotentialDuplicates(
            dateEpochMillis = dateEpochMillis,
            type = type,
            amount = amount,
            categoryId = categoryId,
            description = description,
            existingTransactions = txs,
            ignoreTransactionId = ignoreTransactionId
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { themePreferences.setThemeMode(mode) }
    }

    fun setWhatsappNumber(number: String) {
        viewModelScope.launch {
            themePreferences.setWhatsappNumber(number)
            _events.tryEmit(SnackbarEvent("Nomor WhatsApp asisten diperbarui"))
        }
    }

    fun setLowBalanceThreshold(amount: Long) {
        viewModelScope.launch {
            themePreferences.setLowBalanceThreshold(amount)
            _events.tryEmit(SnackbarEvent("Batas peringatan saldo menipis diatur ke ${Formatters.formatRupiah(amount)}"))
        }
    }

    fun updateUserProfileInfo(username: String, displayName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateUserProfileInfo(currentUserId, username, displayName)
            _isBusy.value = false
            res.fold(
                onSuccess = { _events.tryEmit(SnackbarEvent("Profil & username berhasil diperbarui")) },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal memperbarui profil", isError = true)) }
            )
        }
    }

    fun updateInitialBalance(amount: Long) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateInitialBalance(currentUserId, amount)
            _isBusy.value = false
            res.fold(
                onSuccess = { _events.tryEmit(SnackbarEvent("Saldo awal diperbarui menjadi ${Formatters.formatRupiah(amount)}")) },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal memperbarui saldo awal", isError = true)) }
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _filterState.update { it.copy(searchQuery = query) }
    }

    fun updateTypeFilter(filter: TransactionTypeFilter) {
        _filterState.update { it.copy(typeFilter = filter) }
    }

    fun updateCategoryFilter(categoryId: String?) {
        _filterState.update { it.copy(categoryId = categoryId) }
    }

    fun updateSpecificDateFilter(dateMillis: Long?) {
        _filterState.update {
            it.copy(
                specificDateMillis = dateMillis,
                filterMonthZeroBased = if (dateMillis != null) null else it.filterMonthZeroBased,
                filterYear = if (dateMillis != null) null else it.filterYear
            )
        }
    }

    fun updateMonthYearFilter(monthZeroBased: Int?, year: Int?) {
        _filterState.update {
            it.copy(
                filterMonthZeroBased = monthZeroBased,
                filterYear = year,
                specificDateMillis = if (monthZeroBased != null || year != null) null else it.specificDateMillis
            )
        }
    }

    fun updateSortOrder(order: TransactionSortOrder) {
        _filterState.update { it.copy(sortOrder = order) }
    }

    fun clearFilters() {
        _filterState.value = TransactionFilterState()
    }

    fun setReportPeriod(period: ReportPeriod) {
        _reportPeriod.value = period
    }

    fun shiftReportAnchor(delta: Int) {
        val cal = Calendar.getInstance().apply { timeInMillis = _reportAnchorMillis.value }
        when (_reportPeriod.value) {
            ReportPeriod.DAILY -> cal.add(Calendar.DAY_OF_YEAR, delta)
            ReportPeriod.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, delta)
            ReportPeriod.MONTHLY -> cal.add(Calendar.MONTH, delta)
            ReportPeriod.YEARLY -> cal.add(Calendar.YEAR, delta)
        }
        _reportAnchorMillis.value = cal.timeInMillis
    }

    fun resetReportAnchorToToday() {
        _reportAnchorMillis.value = System.currentTimeMillis()
    }

    private fun resolveTargetWallet(walletId: String?, paymentMethod: String): Pair<String?, String?> {
        val wallets = (walletsState.value as? UiState.Success)?.data ?: emptyList()
        if (wallets.isEmpty()) return null to null
        val explicit = walletId?.trim()?.takeIf { it.isNotEmpty() }?.let { id -> wallets.firstOrNull { it.id == id } }
        val chosen = explicit ?: FinanceComputations.resolveWalletForTransaction(
            FinancialTransaction(paymentMethod = paymentMethod),
            wallets
        )
        return chosen?.id to chosen?.name
    }

    fun saveTransaction(
        existingId: String?,
        dateEpochMillis: Long,
        type: TransactionType,
        category: TransactionCategory,
        description: String,
        amount: Long,
        paymentMethod: String,
        notes: String?,
        sourceIncomeId: String? = null,
        sourceIncomeLabel: String? = null,
        walletId: String? = null,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            if (isDateLocked(dateEpochMillis)) {
                val cal = Calendar.getInstance().apply { timeInMillis = dateEpochMillis }
                val label = Formatters.formatMonthYearId(cal.get(Calendar.MONTH), cal.get(Calendar.YEAR))
                _events.tryEmit(
                    SnackbarEvent(
                        "Periode $label sudah ditutup buku. Buka kunci di Kalender Keuangan terlebih dahulu.",
                        isError = true
                    )
                )
                return@launch
            }
            if (!existingId.isNullOrBlank()) {
                val existingTx = (transactionsState.value as? UiState.Success)?.data?.firstOrNull { it.id == existingId }
                if (existingTx != null && isDateLocked(existingTx.dateEpochMillis)) {
                    val cal = Calendar.getInstance().apply { timeInMillis = existingTx.dateEpochMillis }
                    val label = Formatters.formatMonthYearId(cal.get(Calendar.MONTH), cal.get(Calendar.YEAR))
                    _events.tryEmit(
                        SnackbarEvent(
                            "Transaksi asli berada di periode $label yang sudah ditutup buku.",
                            isError = true
                        )
                    )
                    return@launch
                }
            }

            _isBusy.value = true
            val profile = (userProfileState.value as? UiState.Success)?.data
            val effectiveSourceId = if (type == TransactionType.EXPENSE) {
                sourceIncomeId?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
            val effectiveSourceLabel = if (effectiveSourceId != null) {
                sourceIncomeLabel?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
            val (resolvedWalletId, resolvedWalletName) = resolveTargetWallet(walletId, paymentMethod)
            val tx = FinancialTransaction(
                id = existingId.orEmpty(),
                userId = currentUserId,
                dateEpochMillis = dateEpochMillis,
                dateFormatted = Formatters.formatDateId(dateEpochMillis),
                type = type.name,
                categoryId = category.id,
                categoryName = category.name,
                description = description.trim(),
                amount = amount,
                paymentMethod = paymentMethod,
                notes = notes?.trim()?.takeIf { it.isNotEmpty() },
                sourceIncomeId = effectiveSourceId,
                sourceIncomeLabel = effectiveSourceLabel,
                walletId = resolvedWalletId,
                walletName = resolvedWalletName
            )
            val result = repository.saveTransaction(
                userId = currentUserId,
                transaction = tx,
                isEdit = !existingId.isNullOrBlank(),
                profile = profile
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { outcome ->
                    _events.tryEmit(SnackbarEvent(outcome.message, isError = false))
                    triggerAutoWorkspaceSync(syncWallets = true)
                    onSuccess()
                },
                onFailure = { err ->
                    _events.tryEmit(
                        SnackbarEvent(err.localizedMessage ?: "Gagal menyimpan transaksi", isError = true)
                    )
                }
            )
        }
    }

    fun deleteTransaction(transactionId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val existingTx = (transactionsState.value as? UiState.Success)?.data?.firstOrNull { it.id == transactionId }
            if (existingTx != null && isDateLocked(existingTx.dateEpochMillis)) {
                val cal = Calendar.getInstance().apply { timeInMillis = existingTx.dateEpochMillis }
                val label = Formatters.formatMonthYearId(cal.get(Calendar.MONTH), cal.get(Calendar.YEAR))
                _events.tryEmit(
                    SnackbarEvent(
                        "Transaksi pada periode $label tidak dapat dihapus karena buku sudah dikunci.",
                        isError = true
                    )
                )
                return@launch
            }
            _isBusy.value = true
            val profile = (userProfileState.value as? UiState.Success)?.data
            val result = repository.deleteTransaction(currentUserId, transactionId, profile)
            _isBusy.value = false
            result.fold(
                onSuccess = { msg ->
                    _events.tryEmit(SnackbarEvent(msg, isError = false))
                    triggerAutoWorkspaceSync(syncWallets = true)
                    onSuccess()
                },
                onFailure = { err ->
                    _events.tryEmit(
                        SnackbarEvent(err.localizedMessage ?: "Gagal menghapus transaksi", isError = true)
                    )
                }
            )
        }
    }

    fun saveCategory(
        categoryId: String?,
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveCategory(currentUserId, categoryId, name, type, iconKey, colorHex)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("Kategori \"$name\" berhasil disimpan"))
                    triggerAutoWorkspaceSync(
                        syncCategories = true,
                        auditAction = if (categoryId.isNullOrBlank()) "TAMBAH_KATEGORI" else "UBAH_KATEGORI",
                        auditTargetId = categoryId ?: name,
                        auditDescription = "Kategori ${type.labelId}: $name"
                    )
                    onSuccess()
                },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menyimpan kategori", isError = true))
                }
            )
        }
    }

    fun deleteCategory(categoryId: String, categoryName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteCategory(currentUserId, categoryId)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("Kategori \"$categoryName\" dihapus"))
                    triggerAutoWorkspaceSync(
                        syncCategories = true,
                        auditAction = "HAPUS_KATEGORI",
                        auditTargetId = categoryId,
                        auditDescription = "Menghapus kategori $categoryName"
                    )
                },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menghapus kategori", isError = true)) }
            )
        }
    }

    fun saveSpreadsheetConfig(
        spreadsheetUrlOrId: String,
        sheetName: String,
        appsScriptUrl: String,
        autoSyncEnabled: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateSpreadsheetConfig(
                userId = currentUserId,
                spreadsheetUrlOrId = spreadsheetUrlOrId,
                sheetName = sheetName,
                appsScriptUrl = appsScriptUrl,
                autoSyncEnabled = autoSyncEnabled
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { _events.tryEmit(SnackbarEvent("Pengaturan Google Spreadsheet disimpan")) },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menyimpan pengaturan", isError = true)) }
            )
        }
    }

    fun testSpreadsheetConnection(appsScriptUrl: String, spreadsheetUrlOrId: String, sheetName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.testSpreadsheetConnection(appsScriptUrl, spreadsheetUrlOrId, sheetName)
            _isBusy.value = false
            result.fold(
                onSuccess = { msg -> _events.tryEmit(SnackbarEvent(msg, isError = false)) },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Koneksi gagal", isError = true)) }
            )
        }
    }

    fun pushAllToSheets() {
        viewModelScope.launch {
            _isBusy.value = true
            val list = (transactionsState.value as? UiState.Success)?.data ?: emptyList()
            val profile = (userProfileState.value as? UiState.Success)?.data
            val fullSnapshot = buildWorkspaceSnapshot(
                includeAllTabs = true,
                transactions = list,
                auditLogs = listOf(
                    SheetAuditLogEntry(
                        actor = currentActorName(profile),
                        action = "BACKUP_SEMUA_DATA",
                        targetId = profile?.spreadsheetId.orEmpty().ifBlank { "spreadsheet" },
                        description = "Sinkron penuh ${list.size} transaksi beserta Dompet, Tabungan, Tagihan, Transfer, Tutup Buku & Kategori"
                    )
                )
            )
            val result = repository.pushAllToSheets(
                userId = currentUserId,
                transactions = list,
                profile = profile,
                workspaceSnapshot = fullSnapshot
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { count ->
                    _events.tryEmit(
                        SnackbarEvent("Semua data ($count transaksi, dompet, tabungan, tagihan, transfer & tutup buku) berhasil dicatat ke Spreadsheet")
                    )
                },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal backup ke Sheets", isError = true))
                }
            )
        }
    }

    fun pullFromSheets() {
        viewModelScope.launch {
            _isBusy.value = true
            val existing = (transactionsState.value as? UiState.Success)?.data ?: emptyList()
            val cats = (categoriesState.value as? UiState.Success)?.data ?: emptyList()
            val profile = (userProfileState.value as? UiState.Success)?.data
            val result = repository.pullFromSheets(currentUserId, existing, cats, profile)
            _isBusy.value = false
            result.fold(
                onSuccess = { imported ->
                    val msg = if (imported > 0) {
                        triggerAutoWorkspaceSync(
                            syncWallets = true,
                            auditAction = "IMPOR_SHEETS",
                            auditTargetId = profile?.sheetName ?: "Transaksi",
                            auditDescription = "Mengimpor $imported transaksi dari Google Spreadsheet"
                        )
                        "Berhasil mengimpor $imported transaksi baru dari Google Spreadsheet"
                    } else {
                        "Semua transaksi dari Google Spreadsheet sudah tersinkron"
                    }
                    _events.tryEmit(SnackbarEvent(msg))
                },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal membaca Sheets", isError = true)) }
            )
        }
    }

    fun showMessage(message: String, isError: Boolean = false) {
        _events.tryEmit(SnackbarEvent(message, isError))
    }

    // --- Savings Goals ---
    fun saveSavingsGoal(
        goalId: String?,
        title: String,
        targetAmount: Long,
        initialCurrentAmount: Long,
        deadlineEpochMillis: Long,
        iconKey: String,
        colorHex: String,
        notes: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveSavingsGoal(
                userId = currentUserId,
                goalId = goalId,
                title = title,
                targetAmount = targetAmount,
                initialCurrentAmount = initialCurrentAmount,
                deadlineEpochMillis = deadlineEpochMillis,
                iconKey = iconKey,
                colorHex = colorHex,
                notes = notes
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("Target tabungan \"$title\" disimpan"))
                    triggerAutoWorkspaceSync(
                        syncSavings = true,
                        auditAction = if (goalId.isNullOrBlank()) "TAMBAH_TARGET_TABUNGAN" else "UBAH_TARGET_TABUNGAN",
                        auditTargetId = goalId ?: title,
                        auditDescription = "Target $title sebesar ${Formatters.formatRupiah(targetAmount)}"
                    )
                    onSuccess()
                },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menyimpan target", isError = true)) }
            )
        }
    }

    fun deleteSavingsGoal(goalId: String, title: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteSavingsGoal(currentUserId, goalId)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("Target \"$title\" dihapus"))
                    triggerAutoWorkspaceSync(
                        syncSavings = true,
                        auditAction = "HAPUS_TARGET_TABUNGAN",
                        auditTargetId = goalId,
                        auditDescription = "Menghapus target tabungan $title"
                    )
                },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menghapus target", isError = true)) }
            )
        }
    }

    fun recordSavingsEntry(
        goal: SavingsGoal,
        entryType: SavingsEntryType,
        amount: Long,
        dateEpochMillis: Long,
        note: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.recordSavingsEntry(
                userId = currentUserId,
                goal = goal,
                entryType = entryType,
                amount = amount,
                dateEpochMillis = dateEpochMillis,
                note = note
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    val label = if (entryType == SavingsEntryType.DEPOSIT) "Setoran" else "Penarikan"
                    _events.tryEmit(SnackbarEvent("$label ${Formatters.formatRupiah(amount)} untuk ${goal.title} berhasil dicatat"))
                    triggerAutoWorkspaceSync(
                        syncSavings = true,
                        auditAction = if (entryType == SavingsEntryType.DEPOSIT) "SETOR_TABUNGAN" else "TARIK_TABUNGAN",
                        auditTargetId = goal.id,
                        auditDescription = "$label ${Formatters.formatRupiah(amount)} untuk ${goal.title}"
                    )
                    onSuccess()
                },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal mencatat mutasi tabungan", isError = true)) }
            )
        }
    }

    // --- Recurring Transactions ---
    fun saveRecurringTransaction(
        existingId: String?,
        title: String,
        templateKind: RecurringTemplateKind,
        type: TransactionType,
        category: TransactionCategory,
        amount: Long,
        paymentMethod: String,
        frequency: RecurringFrequency,
        nextDueEpochMillis: Long,
        autoCreateEnabled: Boolean,
        reminderEnabled: Boolean,
        active: Boolean,
        notes: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveRecurringTransaction(
                userId = currentUserId,
                existingId = existingId,
                title = title,
                templateKind = templateKind,
                type = type,
                category = category,
                amount = amount,
                paymentMethod = paymentMethod,
                frequency = frequency,
                nextDueEpochMillis = nextDueEpochMillis,
                autoCreateEnabled = autoCreateEnabled,
                reminderEnabled = reminderEnabled,
                active = active,
                notes = notes
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("Jadwal \"$title\" disimpan"))
                    triggerAutoWorkspaceSync(
                        syncRecurring = true,
                        auditAction = if (existingId.isNullOrBlank()) "TAMBAH_TAGIHAN" else "UBAH_TAGIHAN",
                        auditTargetId = existingId ?: title,
                        auditDescription = "${templateKind.labelId}: $title (${Formatters.formatRupiah(amount)} / ${frequency.labelId})"
                    )
                    onSuccess()
                },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menyimpan jadwal", isError = true)) }
            )
        }
    }

    fun toggleRecurringActive(ruleId: String, active: Boolean) {
        viewModelScope.launch {
            repository.toggleRecurringActive(currentUserId, ruleId, active)
                .onSuccess {
                    triggerAutoWorkspaceSync(
                        syncRecurring = true,
                        auditAction = if (active) "AKTIFKAN_TAGIHAN" else "NONAKTIFKAN_TAGIHAN",
                        auditTargetId = ruleId,
                        auditDescription = "Status tagihan diubah menjadi ${if (active) "Aktif" else "Nonaktif"}"
                    )
                }
                .onFailure { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal mengubah status jadwal", isError = true))
                }
        }
    }

    fun deleteRecurringTransaction(ruleId: String, title: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteRecurringTransaction(currentUserId, ruleId)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("Jadwal \"$title\" dihapus"))
                    triggerAutoWorkspaceSync(
                        syncRecurring = true,
                        auditAction = "HAPUS_TAGIHAN",
                        auditTargetId = ruleId,
                        auditDescription = "Menghapus jadwal tagihan $title"
                    )
                },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menghapus jadwal", isError = true)) }
            )
        }
    }

    fun executeRecurringNow(rule: RecurringTransaction) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val txDate = if (rule.nextDueEpochMillis <= now) rule.nextDueEpochMillis else now
            if (isDateLocked(txDate)) {
                _events.tryEmit(SnackbarEvent("Bulan transaksi terjadwal sudah ditutup buku.", isError = true))
                return@launch
            }
            _isBusy.value = true
            val profile = (userProfileState.value as? UiState.Success)?.data
            val res = repository.executeRecurringTransaction(currentUserId, rule, profile)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("\"${rule.title}\" dicatat & jadwal diperbarui"))
                    triggerAutoWorkspaceSync(
                        syncWallets = true,
                        syncRecurring = true,
                        auditAction = "EKSEKUSI_TAGIHAN",
                        auditTargetId = rule.id,
                        auditDescription = "Mencatat tagihan ${rule.title} (${Formatters.formatRupiah(rule.amount)})"
                    )
                },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal mencatat jadwal", isError = true)) }
            )
        }
    }

    private suspend fun processDueRecurringRules(rules: List<RecurringTransaction>) {
        recurringMutex.withLock {
            val now = System.currentTimeMillis()
            val endToday = Formatters.endOfDayMillis(now)
            val profile = (userProfileState.value as? UiState.Success)?.data
            val autoExecutedTitles = mutableListOf<String>()

            for (rule in rules) {
                val guardKey = "${rule.id}_${rule.nextDueEpochMillis}"
                val targetDate = if (rule.nextDueEpochMillis <= now) rule.nextDueEpochMillis else now
                if (rule.active && rule.autoCreateEnabled && rule.nextDueEpochMillis <= endToday &&
                    guardKey !in executedDueGuard && !isDateLocked(targetDate)
                ) {
                    executedDueGuard.add(guardKey)
                    val outcome = repository.executeRecurringTransaction(currentUserId, rule, profile)
                    if (outcome.isSuccess) {
                        autoExecutedTitles.add(rule.title)
                    } else {
                        executedDueGuard.remove(guardKey)
                    }
                }
            }

            if (autoExecutedTitles.isNotEmpty()) {
                _events.tryEmit(SnackbarEvent("${autoExecutedTitles.size} transaksi berulang otomatis dicatat"))
            }

            val upcomingOrDue = rules.filter { rule ->
                rule.active && rule.reminderEnabled && Formatters.daysUntil(rule.nextDueEpochMillis, now) <= 3
            }.sortedBy { it.nextDueEpochMillis }

            val dueKey = upcomingOrDue.joinToString("|") { "${it.id}:${it.nextDueEpochMillis}" }
            if (autoExecutedTitles.isNotEmpty() || (upcomingOrDue.isNotEmpty() && dueKey != lastNotifiedDueKey)) {
                if (dueKey.isNotEmpty()) {
                    lastNotifiedDueKey = dueKey
                }
                _notificationSignals.tryEmit(
                    RecurringNotificationSignal(
                        dueReminders = upcomingOrDue,
                        autoExecutedTitles = autoExecutedTitles
                    )
                )
            }
        }
    }

    // --- Multi-Dompet & Transfer Antar-Dompet ---
    fun saveWallet(
        walletId: String?,
        name: String,
        walletType: WalletType,
        initialBalance: Long,
        iconKey: String,
        colorHex: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveWallet(
                userId = currentUserId,
                walletId = walletId,
                name = name,
                walletType = walletType,
                initialBalance = initialBalance,
                iconKey = iconKey,
                colorHex = colorHex
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("Dompet \"$name\" disimpan"))
                    triggerAutoWorkspaceSync(
                        syncWallets = true,
                        auditAction = if (walletId.isNullOrBlank()) "TAMBAH_DOMPET" else "UBAH_DOMPET",
                        auditTargetId = walletId ?: name,
                        auditDescription = "Dompet $name (${walletType.labelId}) saldo awal ${Formatters.formatRupiah(initialBalance)}"
                    )
                },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menyimpan dompet", isError = true)) }
            )
        }
    }

    fun deleteWallet(wallet: Wallet) {
        if (wallet.defaultWallet) {
            _events.tryEmit(SnackbarEvent("Dompet utama bawaan tidak dapat dihapus.", isError = true))
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteWallet(currentUserId, wallet.id)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("Dompet \"${wallet.name}\" dihapus"))
                    triggerAutoWorkspaceSync(
                        syncWallets = true,
                        auditAction = "HAPUS_DOMPET",
                        auditTargetId = wallet.id,
                        auditDescription = "Menghapus dompet ${wallet.name}"
                    )
                },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menghapus dompet", isError = true)) }
            )
        }
    }

    fun createWalletTransfer(
        fromWallet: Wallet,
        toWallet: Wallet,
        amount: Long,
        dateEpochMillis: Long,
        note: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            if (isDateLocked(dateEpochMillis)) {
                val cal = Calendar.getInstance().apply { timeInMillis = dateEpochMillis }
                val label = Formatters.formatMonthYearId(cal.get(Calendar.MONTH), cal.get(Calendar.YEAR))
                _events.tryEmit(SnackbarEvent("Periode $label sudah ditutup buku.", isError = true))
                return@launch
            }
            _isBusy.value = true
            val res = repository.createWalletTransfer(
                userId = currentUserId,
                fromWallet = fromWallet,
                toWallet = toWallet,
                amount = amount,
                dateEpochMillis = dateEpochMillis,
                note = note
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _events.tryEmit(
                        SnackbarEvent(
                            "Transfer ${Formatters.formatRupiah(amount)} dari ${fromWallet.name} ke ${toWallet.name} dicatat"
                        )
                    )
                    triggerAutoWorkspaceSync(
                        syncWallets = true,
                        syncTransfers = true,
                        auditAction = "TRANSFER_DOMPET",
                        auditTargetId = "${fromWallet.id}->${toWallet.id}",
                        auditDescription = "Transfer ${Formatters.formatRupiah(amount)} dari ${fromWallet.name} ke ${toWallet.name}"
                    )
                    onSuccess()
                },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal mencatat transfer", isError = true)) }
            )
        }
    }

    fun deleteWalletTransfer(transfer: WalletTransfer) {
        viewModelScope.launch {
            if (isDateLocked(transfer.dateEpochMillis)) {
                _events.tryEmit(SnackbarEvent("Transfer berada di periode bulan yang sudah ditutup buku.", isError = true))
                return@launch
            }
            _isBusy.value = true
            val res = repository.deleteWalletTransfer(currentUserId, transfer.id)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("Riwayat transfer dihapus"))
                    triggerAutoWorkspaceSync(
                        syncWallets = true,
                        syncTransfers = true,
                        auditAction = "HAPUS_TRANSFER_DOMPET",
                        auditTargetId = transfer.id,
                        auditDescription = "Menghapus transfer ${Formatters.formatRupiah(transfer.amount)}"
                    )
                },
                onFailure = { err -> _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menghapus transfer", isError = true)) }
            )
        }
    }

    // --- Tutup Buku Bulanan ---
    fun setMonthlyClosureLock(
        year: Int,
        monthZeroBased: Int,
        locked: Boolean,
        note: String?
    ) {
        viewModelScope.launch {
            val txs = (transactionsState.value as? UiState.Success)?.data ?: emptyList()
            val profile = (userProfileState.value as? UiState.Success)?.data
            val summary = FinanceComputations.computeMonthBookSummary(
                transactions = txs,
                initialBalance = profile?.initialBalance ?: 0L,
                year = year,
                monthZeroBased = monthZeroBased
            )
            _isBusy.value = true
            val res = repository.setMonthlyClosureLock(
                userId = currentUserId,
                monthKey = summary.monthKey,
                periodLabel = summary.periodLabel,
                locked = locked,
                totalIncomeSnapshot = summary.totalIncome,
                totalExpenseSnapshot = summary.totalExpense,
                endingBalanceSnapshot = summary.endingBalance,
                closedByName = profile?.displayName?.ifBlank { initialDisplayName } ?: initialDisplayName,
                note = note
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    val actionMsg = if (locked) {
                        "Buku periode ${summary.periodLabel} berhasil ditutup & dikunci."
                    } else {
                        "Kunci periode ${summary.periodLabel} dibuka kembali dengan otorisasi."
                    }
                    _events.tryEmit(SnackbarEvent(actionMsg))
                    triggerAutoWorkspaceSync(
                        syncClosures = true,
                        auditAction = if (locked) "TUTUP_BUKU" else "BUKA_TUTUP_BUKU",
                        auditTargetId = summary.monthKey,
                        auditDescription = "${summary.periodLabel} • Saldo Akhir ${Formatters.formatRupiah(summary.endingBalance)}"
                    )
                },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal memperbarui status tutup buku", isError = true))
                }
            )
        }
    }

    // --- AI Financial Assistant & Smart Capture ---
    fun askAiAssistant(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _aiIsResponding.value) return

        val userTurn = AiChatTurn(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = trimmed
        )
        val historySnapshot = _aiChatMessages.value
        _aiChatMessages.update { it + userTurn }
        _aiIsResponding.value = true
        _aiStreamingReply.value = ""

        viewModelScope.launch {
            try {
                val snapshot = aiFinancialSnapshot.value
                var latestText = ""
                aiService.streamAssistantReply(
                    question = trimmed,
                    history = historySnapshot,
                    snapshot = snapshot
                ).collect { accumulated ->
                    latestText = accumulated
                    _aiStreamingReply.value = accumulated
                }

                if (latestText.isNotBlank()) {
                    _aiChatMessages.update {
                        it + AiChatTurn(
                            id = UUID.randomUUID().toString(),
                            isUser = false,
                            text = latestText
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI assistant timed out", e)
                _aiChatMessages.update {
                    it + AiChatTurn(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = "Permintaan AI melebihi batas waktu. Periksa koneksi internet dan coba lagi.",
                        isError = true
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI assistant request failed", e)
                _aiChatMessages.update {
                    it + AiChatTurn(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = e.localizedMessage ?: "Asisten AI gagal memproses pertanyaan.",
                        isError = true
                    )
                }
            } finally {
                _aiStreamingReply.value = null
                _aiIsResponding.value = false
            }
        }
    }

    fun clearAiChat() {
        _aiChatMessages.value = emptyList()
        _aiStreamingReply.value = null
    }

    fun clearAiParseError() {
        _aiParseError.value = null
    }

    fun dismissAiDraft() {
        _aiPendingDraft.value = null
        activeBotCommandId = null
    }

    fun clearBotCommandReply() {
        _botCommandReply.value = null
    }

    fun buildWhatsappStatusReport(onlyAlertsIfAny: Boolean = false): String {
        val snapshot = aiFinancialSnapshot.value
        val alerts = smartAlerts.value
        return if (onlyAlertsIfAny) {
            WhatsAppBotHelper.buildAlertsMessage(snapshot, alerts)
        } else {
            WhatsAppBotHelper.buildFullWhatsappStatusMessage(snapshot, alerts)
        }
    }

    fun handleWhatsappOrBotCommand(rawText: String, source: AiInputSource) {
        val clean = rawText.trim()
        if (clean.isEmpty()) {
            _aiParseError.value = "Masukkan perintah Bot WhatsApp atau pesan transaksi terlebih dahulu."
            return
        }
        _aiParseError.value = null
        when (val cmd = WhatsAppBotHelper.parseCommand(clean)) {
            is WhatsAppBotCommand.RecordTransaction -> {
                _botCommandReply.value = null
                if (cmd.transactionText.isBlank()) {
                    _aiParseError.value = "Tambahkan keterangan dan nominal setelah perintah /catat, misalnya: /catat Makan siang 35rb QRIS."
                    return
                }
                parseTextInputWithAi(cmd.transactionText, source)
            }
            else -> {
                val reply = WhatsAppBotHelper.buildCommandReply(
                    command = cmd,
                    snapshot = aiFinancialSnapshot.value,
                    alerts = smartAlerts.value
                )
                _botCommandReply.value = reply
                val cmdId = activeBotCommandId
                if (!cmdId.isNullOrBlank()) {
                    activeBotCommandId = null
                    val profile = (userProfileState.value as? UiState.Success)?.data
                    viewModelScope.launch {
                        repository.markBotCommandDone(profile, cmdId)
                        _pendingBotCommands.update { list -> list.filterNot { it.id == cmdId } }
                    }
                }
            }
        }
    }

    fun pullPendingBotCommandsFromSheet() {
        if (_aiParseBusy.value) return
        val profile = (userProfileState.value as? UiState.Success)?.data
        _aiParseBusy.value = true
        _aiParseError.value = null
        viewModelScope.launch {
            val res = repository.fetchPendingBotCommands(profile)
            _aiParseBusy.value = false
            res.fold(
                onSuccess = { list ->
                    _pendingBotCommands.value = list
                    val msg = if (list.isEmpty()) {
                        "Tidak ada antrean perintah Bot WA baru di Spreadsheet."
                    } else {
                        "Ditemukan ${list.size} perintah Bot WA menunggu konfirmasi."
                    }
                    _events.tryEmit(SnackbarEvent(msg))
                },
                onFailure = { err ->
                    _aiParseError.value = err.localizedMessage ?: "Gagal mengambil antrean Bot WA."
                    _events.tryEmit(SnackbarEvent(_aiParseError.value.orEmpty(), isError = true))
                }
            )
        }
    }

    fun processQueuedBotCommand(cmd: BotWaCommandRow) {
        activeBotCommandId = cmd.id
        handleWhatsappOrBotCommand(cmd.command, AiInputSource.WHATSAPP)
    }

    fun dismissQueuedBotCommand(cmd: BotWaCommandRow) {
        val profile = (userProfileState.value as? UiState.Success)?.data
        viewModelScope.launch {
            repository.markBotCommandDone(profile, cmd.id)
            _pendingBotCommands.update { list -> list.filterNot { it.id == cmd.id } }
            _events.tryEmit(SnackbarEvent("Perintah Bot WA ditandai selesai."))
        }
    }

    fun parseTextInputWithAi(rawText: String, source: AiInputSource) {
        val clean = rawText.trim()
        if (clean.isEmpty()) {
            _aiParseError.value = "Masukkan teks pesan atau ucapan terlebih dahulu."
            return
        }
        if (_aiParseBusy.value) return

        val cats = (categoriesState.value as? UiState.Success)?.data ?: emptyList()
        val wallets = (walletsState.value as? UiState.Success)?.data ?: emptyList()

        _aiParseBusy.value = true
        _aiParseError.value = null
        viewModelScope.launch {
            try {
                val draft = aiService.parseTransactionFromText(
                    rawText = clean,
                    source = source,
                    categories = cats,
                    wallets = wallets
                )
                _aiPendingDraft.value = draft
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI text parsing timed out", e)
                _aiParseError.value = "Analisis AI melebihi batas waktu. Silakan coba lagi."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI text parsing failed", e)
                _aiParseError.value = e.localizedMessage ?: "Gagal memproses teks dengan AI."
            } finally {
                _aiParseBusy.value = false
            }
        }
    }

    fun parseReceiptUriWithAi(context: Context, uri: Uri) {
        _aiLastReceiptUri.value = uri
        if (_aiParseBusy.value) return
        val cats = (categoriesState.value as? UiState.Success)?.data ?: emptyList()
        val wallets = (walletsState.value as? UiState.Success)?.data ?: emptyList()

        _aiParseBusy.value = true
        _aiParseError.value = null
        viewModelScope.launch {
            try {
                val bitmap = DanaFlowAiService.decodeAndScaleReceiptBitmap(context, uri)
                val draft = aiService.parseReceiptImage(
                    bitmap = bitmap,
                    categories = cats,
                    wallets = wallets
                )
                _aiPendingDraft.value = draft
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI receipt scan timed out", e)
                _aiParseError.value = "Pemindaian nota melebihi batas waktu. Pastikan foto jelas dan coba lagi."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI receipt scan failed", e)
                _aiParseError.value = e.localizedMessage ?: "Gagal membaca foto nota dengan AI."
            } finally {
                _aiParseBusy.value = false
            }
        }
    }

    fun confirmAndSaveAiDraft(
        dateEpochMillis: Long,
        type: TransactionType,
        category: TransactionCategory,
        description: String,
        amount: Long,
        paymentMethod: String,
        walletId: String?,
        notes: String?,
        onSuccess: () -> Unit = {}
    ) {
        saveTransaction(
            existingId = null,
            dateEpochMillis = dateEpochMillis,
            type = type,
            category = category,
            description = description,
            amount = amount,
            paymentMethod = paymentMethod,
            notes = notes,
            sourceIncomeId = null,
            sourceIncomeLabel = null,
            walletId = walletId,
            onSuccess = {
                _aiPendingDraft.value = null
                val cmdId = activeBotCommandId
                activeBotCommandId = null
                if (!cmdId.isNullOrBlank()) {
                    val profile = (userProfileState.value as? UiState.Success)?.data
                    viewModelScope.launch {
                        repository.markBotCommandDone(profile, cmdId)
                        _pendingBotCommands.update { list -> list.filterNot { it.id == cmdId } }
                    }
                }
                onSuccess()
            }
        )
    }

    private fun currentActorName(profile: UserProfile?): String =
        profile?.displayName?.ifBlank { profile.email }?.ifBlank { initialDisplayName } ?: initialDisplayName

    private fun buildWorkspaceSnapshot(
        includeAllTabs: Boolean = false,
        transactions: List<FinancialTransaction>? = null,
        syncWallets: Boolean = false,
        syncSavings: Boolean = false,
        syncRecurring: Boolean = false,
        syncTransfers: Boolean = false,
        syncClosures: Boolean = false,
        syncCategories: Boolean = false,
        auditLogs: List<SheetAuditLogEntry> = emptyList()
    ): WorkspaceSyncSnapshot {
        val txs = if (includeAllTabs) {
            transactions ?: (transactionsState.value as? UiState.Success)?.data ?: emptyList()
        } else {
            transactions
        }
        val wallets = if (includeAllTabs || syncWallets) {
            walletStatuses.value.map { it.wallet to it.currentBalance }
        } else {
            null
        }
        val savingsGoals = if (includeAllTabs || syncSavings) {
            (savingsGoalsState.value as? UiState.Success)?.data ?: emptyList()
        } else {
            null
        }
        val savingsEntries = if (includeAllTabs || syncSavings) {
            (savingsEntriesState.value as? UiState.Success)?.data ?: emptyList()
        } else {
            null
        }
        val recurringRules = if (includeAllTabs || syncRecurring) {
            (recurringTransactionsState.value as? UiState.Success)?.data ?: emptyList()
        } else {
            null
        }
        val transfers = if (includeAllTabs || syncTransfers) {
            (walletTransfersState.value as? UiState.Success)?.data ?: emptyList()
        } else {
            null
        }
        val closures = if (includeAllTabs || syncClosures) {
            (monthlyClosuresState.value as? UiState.Success)?.data ?: emptyList()
        } else {
            null
        }
        val categories = if (includeAllTabs || syncCategories) {
            (categoriesState.value as? UiState.Success)?.data ?: emptyList()
        } else {
            null
        }
        return WorkspaceSyncSnapshot(
            transactions = txs,
            walletBalances = wallets,
            savingsGoals = savingsGoals,
            savingsEntries = savingsEntries,
            recurringRules = recurringRules,
            walletTransfers = transfers,
            monthlyClosures = closures,
            categories = categories,
            auditLogs = auditLogs
        )
    }

    private fun triggerAutoWorkspaceSync(
        syncAllTabs: Boolean = false,
        syncWallets: Boolean = false,
        syncSavings: Boolean = false,
        syncRecurring: Boolean = false,
        syncTransfers: Boolean = false,
        syncClosures: Boolean = false,
        syncCategories: Boolean = false,
        auditAction: String? = null,
        auditTargetId: String = "",
        auditDescription: String = ""
    ) {
        val profile = (userProfileState.value as? UiState.Success)?.data ?: return
        if (!profile.hasAppsScript() || !profile.autoSyncEnabled) return

        viewModelScope.launch {
            workspaceSyncMutex.withLock {
                if (syncAllTabs) pendingSyncAllTabs = true
                if (syncWallets) pendingSyncWallets = true
                if (syncSavings) pendingSyncSavings = true
                if (syncRecurring) pendingSyncRecurring = true
                if (syncTransfers) pendingSyncTransfers = true
                if (syncClosures) pendingSyncClosures = true
                if (syncCategories) pendingSyncCategories = true
                if (!auditAction.isNullOrBlank()) {
                    pendingAuditLogs.add(
                        SheetAuditLogEntry(
                            actor = currentActorName(profile),
                            action = auditAction,
                            targetId = auditTargetId,
                            description = auditDescription
                        )
                    )
                }
                if (workspaceSyncJob?.isActive == true) return@withLock
                workspaceSyncJob = viewModelScope.launch {
                    kotlinx.coroutines.delay(450L)
                    while (true) {
                        val snapshotToPush: WorkspaceSyncSnapshot?
                        val latestProfile = (userProfileState.value as? UiState.Success)?.data
                        workspaceSyncMutex.withLock {
                            if (latestProfile == null || !latestProfile.hasAppsScript() || !latestProfile.autoSyncEnabled) {
                                pendingAuditLogs.clear()
                                pendingSyncAllTabs = false
                                pendingSyncWallets = false
                                pendingSyncSavings = false
                                pendingSyncRecurring = false
                                pendingSyncTransfers = false
                                pendingSyncClosures = false
                                pendingSyncCategories = false
                                return@launch
                            }
                            val hasWork = pendingSyncAllTabs || pendingSyncWallets || pendingSyncSavings ||
                                pendingSyncRecurring || pendingSyncTransfers || pendingSyncClosures ||
                                pendingSyncCategories || pendingAuditLogs.isNotEmpty()
                            if (!hasWork) return@launch

                            snapshotToPush = buildWorkspaceSnapshot(
                                includeAllTabs = pendingSyncAllTabs,
                                syncWallets = pendingSyncWallets,
                                syncSavings = pendingSyncSavings,
                                syncRecurring = pendingSyncRecurring,
                                syncTransfers = pendingSyncTransfers,
                                syncClosures = pendingSyncClosures,
                                syncCategories = pendingSyncCategories,
                                auditLogs = pendingAuditLogs.toList()
                            )
                            pendingAuditLogs.clear()
                            pendingSyncAllTabs = false
                            pendingSyncWallets = false
                            pendingSyncSavings = false
                            pendingSyncRecurring = false
                            pendingSyncTransfers = false
                            pendingSyncClosures = false
                            pendingSyncCategories = false
                        }
                        if (snapshotToPush != null) {
                            repository.syncWorkspaceToSheets(latestProfile, snapshotToPush)
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "FinanceVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
