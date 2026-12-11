package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.FinancialTransaction
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringTemplateKind
import com.example.data.model.RecurringTransaction
import com.example.data.model.SavingsEntry
import com.example.data.model.SavingsEntryType
import com.example.data.model.SavingsGoal
import com.example.data.model.SyncStatus
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.ThemePreferences
import com.example.data.repository.FinanceRepository
import com.example.export.CategoryBreakdown
import com.example.export.ReportBarPoint
import com.example.export.ReportData
import com.example.export.ReportPeriod
import com.example.util.Formatters
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class MonthlyCashflowPoint(
    val label: String,
    val year: Int,
    val monthZeroBased: Int,
    val income: Long,
    val expense: Long,
    val cumulativeBalance: Long
)

data class IncomeFundStatus(
    val incomeTransaction: FinancialTransaction,
    val allocatedUsed: Long,
    val remainingAmount: Long
)

data class RecurringNotificationSignal(
    val dueReminders: List<RecurringTransaction>,
    val autoExecutedTitles: List<String>
)

data class DashboardMetrics(
    val initialBalance: Long,
    val totalBalance: Long,
    val monthIncome: Long,
    val monthExpense: Long,
    val monthNetDifference: Long,
    val todayIncome: Long = 0L,
    val todayExpense: Long = 0L,
    val monthTransactionCount: Int = 0,
    val topExpenseCategoryName: String? = null,
    val topExpenseCategoryAmount: Long = 0L,
    val savingsRatePercent: Int = 0,
    val monthlySeries: List<MonthlyCashflowPoint>,
    val recentTransactions: List<FinancialTransaction>,
    val pendingSyncCount: Int
)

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
    private val initialEmail: String
) : ViewModel() {

    private val recurringMutex = Mutex()
    private val executedDueGuard = mutableSetOf<String>()
    private var lastNotifiedDueKey: String = ""

    private val _events = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SnackbarEvent> = _events.asSharedFlow()

    private val _notificationSignals = MutableSharedFlow<RecurringNotificationSignal>(extraBufferCapacity = 4)
    val notificationSignals: SharedFlow<RecurringNotificationSignal> = _notificationSignals.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _filterState = MutableStateFlow(TransactionFilterState())
    val filterState: StateFlow<TransactionFilterState> = _filterState.asStateFlow()

    private val _reportPeriod = MutableStateFlow(ReportPeriod.MONTHLY)
    val reportPeriod: StateFlow<ReportPeriod> = _reportPeriod.asStateFlow()

    private val _reportAnchorMillis = MutableStateFlow(System.currentTimeMillis())
    val reportAnchorMillis: StateFlow<Long> = _reportAnchorMillis.asStateFlow()

    val themeMode: StateFlow<ThemeMode> = themePreferences.themeMode
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ThemeMode.LIGHT
        )

    val userProfileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing profile", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat profil"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val transactionsState: StateFlow<UiState<List<FinancialTransaction>>> = repository.observeTransactions(currentUserId)
        .map<List<FinancialTransaction>, UiState<List<FinancialTransaction>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing transactions", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat transaksi"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val categoriesState: StateFlow<UiState<List<TransactionCategory>>> = repository.observeCategories(currentUserId)
        .map<List<TransactionCategory>, UiState<List<TransactionCategory>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing categories", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat kategori"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val savingsGoalsState: StateFlow<UiState<List<SavingsGoal>>> = repository.observeSavingsGoals(currentUserId)
        .map<List<SavingsGoal>, UiState<List<SavingsGoal>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing savings goals", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat target tabungan"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val savingsEntriesState: StateFlow<UiState<List<SavingsEntry>>> = repository.observeSavingsEntries(currentUserId)
        .map<List<SavingsEntry>, UiState<List<SavingsEntry>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing savings entries", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat riwayat tabungan"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val recurringTransactionsState: StateFlow<UiState<List<RecurringTransaction>>> =
        repository.observeRecurringTransactions(currentUserId)
            .map<List<RecurringTransaction>, UiState<List<RecurringTransaction>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing recurring rules", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat transaksi berulang"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val incomeAllocationMap: StateFlow<Map<String, Long>> = transactionsState
        .map { state ->
            val txs = (state as? UiState.Success)?.data ?: emptyList()
            computeIncomeAllocationMap(txs)
        }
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
        computeIncomeFundStatuses(txs, allocMap)
    }.flowOn(Dispatchers.Default)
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
        computeDashboardMetrics(list, initialBal)
    }.flowOn(Dispatchers.Default)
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

    val filteredTransactions: StateFlow<List<FinancialTransaction>> = combine(
        transactionsState,
        _filterState
    ) { txState, filter ->
        val all = (txState as? UiState.Success)?.data ?: emptyList()
        applyFilters(all, filter)
    }.flowOn(Dispatchers.Default)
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
        buildReportData(all, cats, initialBal, period, anchor)
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = buildReportData(emptyList(), emptyList(), 0L, ReportPeriod.MONTHLY, System.currentTimeMillis())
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
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themePreferences.setThemeMode(mode)
        }
    }

    fun updateUserProfileInfo(username: String, displayName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateUserProfileInfo(currentUserId, username, displayName)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("Profil & username berhasil diperbarui"))
                },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal memperbarui profil", isError = true))
                }
            )
        }
    }

    fun updateInitialBalance(amount: Long) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateInitialBalance(currentUserId, amount)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("Saldo awal diperbarui menjadi ${Formatters.formatRupiah(amount)}"))
                },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal memperbarui saldo awal", isError = true))
                }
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
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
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
                sourceIncomeLabel = effectiveSourceLabel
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
            _isBusy.value = true
            val profile = (userProfileState.value as? UiState.Success)?.data
            val result = repository.deleteTransaction(currentUserId, transactionId, profile)
            _isBusy.value = false
            result.fold(
                onSuccess = { msg ->
                    _events.tryEmit(SnackbarEvent(msg, isError = false))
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
                    onSuccess()
                },
                onFailure = { err ->
                    _events.tryEmit(
                        SnackbarEvent(err.localizedMessage ?: "Gagal menyimpan kategori", isError = true)
                    )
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
                },
                onFailure = { err ->
                    _events.tryEmit(
                        SnackbarEvent(err.localizedMessage ?: "Gagal menghapus kategori", isError = true)
                    )
                }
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
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("Pengaturan Google Spreadsheet disimpan"))
                },
                onFailure = { err ->
                    _events.tryEmit(
                        SnackbarEvent(err.localizedMessage ?: "Gagal menyimpan pengaturan", isError = true)
                    )
                }
            )
        }
    }

    fun testSpreadsheetConnection(
        appsScriptUrl: String,
        spreadsheetUrlOrId: String,
        sheetName: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.testSpreadsheetConnection(appsScriptUrl, spreadsheetUrlOrId, sheetName)
            _isBusy.value = false
            result.fold(
                onSuccess = { msg -> _events.tryEmit(SnackbarEvent(msg, isError = false)) },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Koneksi gagal", isError = true))
                }
            )
        }
    }

    fun pushAllToSheets() {
        viewModelScope.launch {
            _isBusy.value = true
            val list = (transactionsState.value as? UiState.Success)?.data ?: emptyList()
            val profile = (userProfileState.value as? UiState.Success)?.data
            val result = repository.pushAllToSheets(currentUserId, list, profile)
            _isBusy.value = false
            result.fold(
                onSuccess = { count ->
                    _events.tryEmit(SnackbarEvent("Berhasil mencadangkan $count transaksi ke Google Spreadsheet"))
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
                        "Berhasil mengimpor $imported transaksi baru dari Google Spreadsheet"
                    } else {
                        "Semua transaksi dari Google Spreadsheet sudah tersinkron"
                    }
                    _events.tryEmit(SnackbarEvent(msg))
                },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal membaca Sheets", isError = true))
                }
            )
        }
    }

    fun showMessage(message: String, isError: Boolean = false) {
        _events.tryEmit(SnackbarEvent(message, isError))
    }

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
                    onSuccess()
                },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menyimpan target", isError = true))
                }
            )
        }
    }

    fun deleteSavingsGoal(goalId: String, title: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteSavingsGoal(currentUserId, goalId)
            _isBusy.value = false
            res.fold(
                onSuccess = { _events.tryEmit(SnackbarEvent("Target \"$title\" dihapus")) },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menghapus target", isError = true))
                }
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
                    onSuccess()
                },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal mencatat mutasi tabungan", isError = true))
                }
            )
        }
    }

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
                    onSuccess()
                },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menyimpan jadwal", isError = true))
                }
            )
        }
    }

    fun toggleRecurringActive(ruleId: String, active: Boolean) {
        viewModelScope.launch {
            val res = repository.toggleRecurringActive(currentUserId, ruleId, active)
            res.onFailure { err ->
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
                onSuccess = { _events.tryEmit(SnackbarEvent("Jadwal \"$title\" dihapus")) },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal menghapus jadwal", isError = true))
                }
            )
        }
    }

    fun executeRecurringNow(rule: RecurringTransaction) {
        viewModelScope.launch {
            _isBusy.value = true
            val profile = (userProfileState.value as? UiState.Success)?.data
            val res = repository.executeRecurringTransaction(currentUserId, rule, profile)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _events.tryEmit(SnackbarEvent("\"${rule.title}\" dicatat & jadwal diperbarui"))
                },
                onFailure = { err ->
                    _events.tryEmit(SnackbarEvent(err.localizedMessage ?: "Gagal mencatat jadwal", isError = true))
                }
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
                if (rule.active && rule.autoCreateEnabled && rule.nextDueEpochMillis <= endToday && guardKey !in executedDueGuard) {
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
                _events.tryEmit(
                    SnackbarEvent("${autoExecutedTitles.size} transaksi berulang otomatis dicatat")
                )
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

    internal fun computeDashboardMetrics(
        transactions: List<FinancialTransaction>,
        initialBalance: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): DashboardMetrics {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val curYear = nowCal.get(Calendar.YEAR)
        val curMonth = nowCal.get(Calendar.MONTH)
        val todayStart = Formatters.startOfDayMillis(nowMillis)
        val todayEnd = Formatters.endOfDayMillis(nowMillis)

        // Precompute last 6 months metadata & end-of-month boundaries once
        val bucketYears = IntArray(6)
        val bucketMonths = IntArray(6)
        val bucketLabels = Array(6) { "" }
        val bucketEndMillis = LongArray(6)
        val bucketIncome = LongArray(6)
        val bucketExpense = LongArray(6)
        val bucketCumDelta = LongArray(6)

        val helperCal = Calendar.getInstance()
        for (i in 0 until 6) {
            val offset = 5 - i
            helperCal.timeInMillis = nowMillis
            helperCal.set(Calendar.DAY_OF_MONTH, 1)
            helperCal.add(Calendar.MONTH, -offset)
            val y = helperCal.get(Calendar.YEAR)
            val m = helperCal.get(Calendar.MONTH)
            bucketYears[i] = y
            bucketMonths[i] = m
            bucketLabels[i] = Formatters.formatShortMonth(m)

            helperCal.clear()
            helperCal.set(Calendar.DAY_OF_MONTH, 1)
            helperCal.set(Calendar.YEAR, y)
            helperCal.set(Calendar.MONTH, m)
            helperCal.set(Calendar.DAY_OF_MONTH, helperCal.getActualMaximum(Calendar.DAY_OF_MONTH))
            helperCal.set(Calendar.HOUR_OF_DAY, 23)
            helperCal.set(Calendar.MINUTE, 59)
            helperCal.set(Calendar.SECOND, 59)
            helperCal.set(Calendar.MILLISECOND, 999)
            bucketEndMillis[i] = helperCal.timeInMillis
        }

        var totalIncomeAll = 0L
        var totalExpenseAll = 0L
        var monthIncome = 0L
        var monthExpense = 0L
        var todayIncome = 0L
        var todayExpense = 0L
        var monthTxCount = 0
        var pendingCount = 0
        val expenseByCategory = linkedMapOf<String, Long>()

        // Single O(N) pass over all transactions
        for (tx in transactions) {
            val isIncome = tx.transactionType == TransactionType.INCOME
            val amt = tx.amount
            val signedAmt = if (isIncome) amt else -amt
            if (isIncome) totalIncomeAll += amt else totalExpenseAll += amt

            if (tx.syncState == SyncStatus.PENDING || tx.syncState == SyncStatus.ERROR) {
                pendingCount++
            }

            val ts = tx.dateEpochMillis
            if (ts in todayStart..todayEnd) {
                if (isIncome) todayIncome += amt else todayExpense += amt
            }

            helperCal.timeInMillis = ts
            val txYear = helperCal.get(Calendar.YEAR)
            val txMonth = helperCal.get(Calendar.MONTH)

            if (txYear == curYear && txMonth == curMonth) {
                monthTxCount++
                if (isIncome) {
                    monthIncome += amt
                } else {
                    monthExpense += amt
                    val catName = tx.categoryName.ifBlank { "Lainnya" }
                    expenseByCategory[catName] = (expenseByCategory[catName] ?: 0L) + amt
                }
            }

            for (b in 0 until 6) {
                if (txYear == bucketYears[b] && txMonth == bucketMonths[b]) {
                    if (isIncome) bucketIncome[b] += amt else bucketExpense[b] += amt
                }
                if (ts <= bucketEndMillis[b]) {
                    bucketCumDelta[b] += signedAmt
                }
            }
        }

        val monthlySeries = List(6) { b ->
            MonthlyCashflowPoint(
                label = bucketLabels[b],
                year = bucketYears[b],
                monthZeroBased = bucketMonths[b],
                income = bucketIncome[b],
                expense = bucketExpense[b],
                cumulativeBalance = initialBalance + bucketCumDelta[b]
            )
        }

        val topExpense = expenseByCategory.maxByOrNull { it.value }
        val monthNet = monthIncome - monthExpense
        val savingsRate = if (monthIncome > 0L) {
            ((monthNet.toDouble() / monthIncome.toDouble()) * 100.0).toInt().coerceIn(-999, 100)
        } else {
            0
        }

        return DashboardMetrics(
            initialBalance = initialBalance,
            totalBalance = initialBalance + totalIncomeAll - totalExpenseAll,
            monthIncome = monthIncome,
            monthExpense = monthExpense,
            monthNetDifference = monthNet,
            todayIncome = todayIncome,
            todayExpense = todayExpense,
            monthTransactionCount = monthTxCount,
            topExpenseCategoryName = topExpense?.key,
            topExpenseCategoryAmount = topExpense?.value ?: 0L,
            savingsRatePercent = savingsRate,
            monthlySeries = monthlySeries,
            recentTransactions = transactions.take(5),
            pendingSyncCount = pendingCount
        )
    }

    private fun applyFilters(
        all: List<FinancialTransaction>,
        filter: TransactionFilterState
    ): List<FinancialTransaction> {
        val q = filter.searchQuery.trim().lowercase()
        val cal = Calendar.getInstance()

        val filtered = all.filter { tx ->
            val matchesQuery = q.isEmpty() ||
                tx.description.lowercase().contains(q) ||
                tx.categoryName.lowercase().contains(q) ||
                tx.paymentMethod.lowercase().contains(q) ||
                (tx.notes?.lowercase()?.contains(q) == true)

            val matchesType = when (filter.typeFilter) {
                TransactionTypeFilter.ALL -> true
                TransactionTypeFilter.INCOME -> tx.transactionType == TransactionType.INCOME
                TransactionTypeFilter.EXPENSE -> tx.transactionType == TransactionType.EXPENSE
            }

            val matchesCategory = filter.categoryId == null || tx.categoryId == filter.categoryId

            val matchesDate = if (filter.specificDateMillis != null) {
                val start = Formatters.startOfDayMillis(filter.specificDateMillis)
                val end = Formatters.endOfDayMillis(filter.specificDateMillis)
                tx.dateEpochMillis in start..end
            } else {
                true
            }

            val matchesMonthYear = if (filter.filterMonthZeroBased != null || filter.filterYear != null) {
                cal.timeInMillis = tx.dateEpochMillis
                val mOk = filter.filterMonthZeroBased == null || cal.get(Calendar.MONTH) == filter.filterMonthZeroBased
                val yOk = filter.filterYear == null || cal.get(Calendar.YEAR) == filter.filterYear
                mOk && yOk
            } else {
                true
            }

            matchesQuery && matchesType && matchesCategory && matchesDate && matchesMonthYear
        }

        return when (filter.sortOrder) {
            TransactionSortOrder.NEWEST -> filtered.sortedByDescending { it.dateEpochMillis }
            TransactionSortOrder.OLDEST -> filtered.sortedBy { it.dateEpochMillis }
            TransactionSortOrder.HIGHEST -> filtered.sortedByDescending { it.amount }
            TransactionSortOrder.LOWEST -> filtered.sortedBy { it.amount }
        }
    }

    internal fun computeIncomeAllocationMap(
        transactions: List<FinancialTransaction>
    ): Map<String, Long> {
        val map = linkedMapOf<String, Long>()
        for (tx in transactions) {
            if (tx.transactionType == TransactionType.EXPENSE) {
                val srcId = tx.sourceIncomeId?.trim()
                if (!srcId.isNullOrEmpty()) {
                    map[srcId] = (map[srcId] ?: 0L) + tx.amount
                }
            }
        }
        return map
    }

    internal fun computeIncomeFundStatuses(
        transactions: List<FinancialTransaction>,
        allocationMap: Map<String, Long> = computeIncomeAllocationMap(transactions)
    ): List<IncomeFundStatus> {
        return transactions
            .filter { it.transactionType == TransactionType.INCOME }
            .sortedByDescending { it.dateEpochMillis }
            .map { incomeTx ->
                val used = allocationMap[incomeTx.id] ?: 0L
                IncomeFundStatus(
                    incomeTransaction = incomeTx,
                    allocatedUsed = used,
                    remainingAmount = (incomeTx.amount - used).coerceAtLeast(0L)
                )
            }
    }

    private fun buildReportData(
        all: List<FinancialTransaction>,
        categories: List<TransactionCategory>,
        initialBalance: Long,
        period: ReportPeriod,
        anchorMillis: Long
    ): ReportData {
        val (startMillis, endMillis, periodTitle) = periodBounds(period, anchorMillis)

        // Previous period bounds for smart category comparison insight
        val prevCal = Calendar.getInstance().apply { timeInMillis = anchorMillis }
        when (period) {
            ReportPeriod.DAILY -> prevCal.add(Calendar.DAY_OF_YEAR, -1)
            ReportPeriod.WEEKLY -> prevCal.add(Calendar.WEEK_OF_YEAR, -1)
            ReportPeriod.MONTHLY -> prevCal.add(Calendar.MONTH, -1)
            ReportPeriod.YEARLY -> prevCal.add(Calendar.YEAR, -1)
        }
        val (prevStartMillis, prevEndMillis, _) = periodBounds(period, prevCal.timeInMillis)

        val periodTxs = all.filter { it.dateEpochMillis in startMillis..endMillis }
            .sortedByDescending { it.dateEpochMillis }
        val prevPeriodTxs = all.filter { it.dateEpochMillis in prevStartMillis..prevEndMillis }

        var totalInc = 0L
        var totalExp = 0L
        periodTxs.forEach {
            if (it.transactionType == TransactionType.INCOME) totalInc += it.amount else totalExp += it.amount
        }

        var prevInc = 0L
        var prevExp = 0L
        prevPeriodTxs.forEach {
            if (it.transactionType == TransactionType.INCOME) prevInc += it.amount else prevExp += it.amount
        }

        var endingBalance = initialBalance
        all.filter { it.dateEpochMillis <= endMillis }.forEach {
            if (it.transactionType == TransactionType.INCOME) endingBalance += it.amount else endingBalance -= it.amount
        }

        val catMap = categories.associateBy { it.id }
        val incomeBreakdown = buildBreakdown(periodTxs, catMap, TransactionType.INCOME, totalInc)
        val expenseBreakdown = buildBreakdown(periodTxs, catMap, TransactionType.EXPENSE, totalExp)
        val chartBars = buildPeriodChartBars(periodTxs, period, startMillis)

        val netDiff = totalInc - totalExp
        val savingsRatePct = if (totalInc > 0L) {
            ((netDiff.toDouble() / totalInc.toDouble()) * 100.0).toInt().coerceIn(-999, 100)
        } else {
            0
        }

        val topExp = expenseBreakdown.firstOrNull()
        val prevTopCatSum = if (topExp != null) {
            prevPeriodTxs
                .filter { it.transactionType == TransactionType.EXPENSE && it.categoryName == topExp.categoryName }
                .sumOf { it.amount }
        } else {
            0L
        }
        val topCatChangePct = if (topExp != null && prevTopCatSum > 0L) {
            (((topExp.totalAmount - prevTopCatSum).toDouble() / prevTopCatSum.toDouble()) * 100.0).toInt()
        } else {
            null
        }

        return ReportData(
            periodTitle = periodTitle,
            periodType = period,
            transactions = periodTxs,
            totalIncome = totalInc,
            totalExpense = totalExp,
            netDifference = netDiff,
            initialBalance = initialBalance,
            endingBalance = endingBalance,
            incomeBreakdown = incomeBreakdown,
            expenseBreakdown = expenseBreakdown,
            chartBars = chartBars,
            previousPeriodIncome = prevInc,
            previousPeriodExpense = prevExp,
            savingsRatePercent = savingsRatePct,
            topCategoryHighlightName = topExp?.categoryName,
            topCategoryHighlightAmount = topExp?.totalAmount ?: 0L,
            topCategoryChangePercent = topCatChangePct
        )
    }

    private fun periodBounds(period: ReportPeriod, anchorMillis: Long): Triple<Long, Long, String> {
        val cal = Calendar.getInstance().apply { timeInMillis = anchorMillis }
        return when (period) {
            ReportPeriod.DAILY -> {
                Triple(
                    Formatters.startOfDayMillis(anchorMillis),
                    Formatters.endOfDayMillis(anchorMillis),
                    Formatters.formatDateId(anchorMillis)
                )
            }
            ReportPeriod.WEEKLY -> {
                val wCal = Calendar.getInstance().apply {
                    timeInMillis = anchorMillis
                    firstDayOfWeek = Calendar.MONDAY
                    set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                }
                val start = Formatters.startOfDayMillis(wCal.timeInMillis)
                wCal.add(Calendar.DAY_OF_YEAR, 6)
                val end = Formatters.endOfDayMillis(wCal.timeInMillis)
                Triple(start, end, "${Formatters.formatDateId(start)} - ${Formatters.formatDateId(end)}")
            }
            ReportPeriod.MONTHLY -> {
                val m = cal.get(Calendar.MONTH)
                val y = cal.get(Calendar.YEAR)
                val mCal = Calendar.getInstance().apply {
                    clear()
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m)
                }
                val start = Formatters.startOfDayMillis(mCal.timeInMillis)
                mCal.set(Calendar.DAY_OF_MONTH, mCal.getActualMaximum(Calendar.DAY_OF_MONTH))
                val end = Formatters.endOfDayMillis(mCal.timeInMillis)
                Triple(start, end, Formatters.formatMonthYearId(m, y))
            }
            ReportPeriod.YEARLY -> {
                val y = cal.get(Calendar.YEAR)
                val yCal = Calendar.getInstance().apply {
                    clear()
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, Calendar.JANUARY)
                }
                val start = Formatters.startOfDayMillis(yCal.timeInMillis)
                yCal.set(Calendar.MONTH, Calendar.DECEMBER)
                yCal.set(Calendar.DAY_OF_MONTH, 31)
                val end = Formatters.endOfDayMillis(yCal.timeInMillis)
                Triple(start, end, "Tahun $y")
            }
        }
    }

    private fun buildPeriodChartBars(
        periodTxs: List<FinancialTransaction>,
        period: ReportPeriod,
        startMillis: Long
    ): List<ReportBarPoint> {
        val cal = Calendar.getInstance()
        return when (period) {
            ReportPeriod.DAILY -> {
                val labels = listOf("00-06", "06-12", "12-18", "18-24")
                val inc = LongArray(4)
                val exp = LongArray(4)
                for (tx in periodTxs) {
                    cal.timeInMillis = tx.dateEpochMillis
                    val bucket = (cal.get(Calendar.HOUR_OF_DAY) / 6).coerceIn(0, 3)
                    if (tx.transactionType == TransactionType.INCOME) inc[bucket] += tx.amount else exp[bucket] += tx.amount
                }
                List(4) { i -> ReportBarPoint(labels[i], inc[i], exp[i]) }
            }
            ReportPeriod.WEEKLY -> {
                val dayLabels = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
                val inc = LongArray(7)
                val exp = LongArray(7)
                for (tx in periodTxs) {
                    val idx = Formatters.daysUntil(tx.dateEpochMillis, startMillis).coerceIn(0, 6)
                    if (tx.transactionType == TransactionType.INCOME) inc[idx] += tx.amount else exp[idx] += tx.amount
                }
                List(7) { i -> ReportBarPoint(dayLabels[i], inc[i], exp[i]) }
            }
            ReportPeriod.MONTHLY -> {
                val labels = listOf("1-5", "6-10", "11-15", "16-20", "21-25", "26+")
                val inc = LongArray(6)
                val exp = LongArray(6)
                for (tx in periodTxs) {
                    cal.timeInMillis = tx.dateEpochMillis
                    val dom = cal.get(Calendar.DAY_OF_MONTH)
                    val bucket = ((dom - 1) / 5).coerceIn(0, 5)
                    if (tx.transactionType == TransactionType.INCOME) inc[bucket] += tx.amount else exp[bucket] += tx.amount
                }
                List(6) { i -> ReportBarPoint(labels[i], inc[i], exp[i]) }
            }
            ReportPeriod.YEARLY -> {
                val inc = LongArray(12)
                val exp = LongArray(12)
                for (tx in periodTxs) {
                    cal.timeInMillis = tx.dateEpochMillis
                    val m = cal.get(Calendar.MONTH).coerceIn(0, 11)
                    if (tx.transactionType == TransactionType.INCOME) inc[m] += tx.amount else exp[m] += tx.amount
                }
                List(12) { m -> ReportBarPoint(Formatters.formatShortMonth(m), inc[m], exp[m]) }
            }
        }
    }

    private fun buildBreakdown(
        txs: List<FinancialTransaction>,
        categoryMap: Map<String, TransactionCategory>,
        type: TransactionType,
        totalOfType: Long
    ): List<CategoryBreakdown> {
        val grouped = txs.filter { it.transactionType == type }.groupBy { it.categoryName }
        return grouped.map { (catName, list) ->
            val sum = list.sumOf { it.amount }
            val pct = if (totalOfType > 0L) (sum.toFloat() / totalOfType.toFloat()) else 0f
            val firstCatId = list.firstOrNull()?.categoryId.orEmpty()
            val catColorHex = categoryMap[firstCatId]?.colorHex.orEmpty()
            CategoryBreakdown(
                categoryName = catName,
                type = type,
                totalAmount = sum,
                count = list.size,
                percentage = pct,
                categoryId = firstCatId,
                colorHex = catColorHex
            )
        }.sortedByDescending { it.totalAmount }
    }

    private companion object {
        const val TAG = "FinanceVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
