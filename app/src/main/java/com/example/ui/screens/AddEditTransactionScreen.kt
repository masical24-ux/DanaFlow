package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FinancialTransaction
import com.example.data.model.PaymentMethods
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.ui.IncomeFundStatus
import com.example.ui.WalletStatus
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.DanaFlowIcons
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.PureWhite
import com.example.util.DuplicateMatchResult
import com.example.util.Formatters

private val AMOUNT_PRESETS = listOf(
    "25rb" to 25_000L,
    "50rb" to 50_000L,
    "100rb" to 100_000L,
    "250rb" to 250_000L,
    "500rb" to 500_000L,
    "1jt" to 1_000_000L
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditTransactionScreen(
    editingTransaction: FinancialTransaction?,
    categories: List<TransactionCategory>,
    incomeFundStatuses: List<IncomeFundStatus> = emptyList(),
    walletStatuses: List<WalletStatus> = emptyList(),
    initialDateOverrideMillis: Long? = null,
    isDateLocked: (Long) -> Boolean = { false },
    onCheckDuplicates: (
        dateEpochMillis: Long,
        type: TransactionType,
        amount: Long,
        categoryId: String,
        description: String,
        ignoreTransactionId: String?
    ) -> List<DuplicateMatchResult> = { _, _, _, _, _, _ -> emptyList() },
    isBusy: Boolean,
    onSave: (
        existingId: String?,
        dateEpochMillis: Long,
        type: TransactionType,
        category: TransactionCategory,
        description: String,
        amount: Long,
        paymentMethod: String,
        notes: String?,
        sourceIncomeId: String?,
        sourceIncomeLabel: String?,
        walletId: String?
    ) -> Unit,
    onDelete: (String) -> Unit,
    onCancel: () -> Unit,
    onCreateCategory: (name: String, type: TransactionType) -> Unit,
    onOpenAiSmartCapture: (tabIndex: Int) -> Unit = {}
) {
    val financeColors = LocalFinanceColors.current
    val isEditMode = editingTransaction != null

    var selectedType by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.transactionType ?: TransactionType.EXPENSE)
    }
    var dateEpochMillis by remember(editingTransaction, initialDateOverrideMillis) {
        mutableLongStateOf(
            editingTransaction?.dateEpochMillis
                ?: initialDateOverrideMillis
                ?: System.currentTimeMillis()
        )
    }
    var selectedCategoryId by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.categoryId.orEmpty())
    }
    var description by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.description.orEmpty())
    }
    var amountDigits by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.amount?.toString().orEmpty())
    }
    var paymentMethod by remember(editingTransaction) {
        val raw = editingTransaction?.paymentMethod ?: "Cash"
        mutableStateOf(if (raw in PaymentMethods.defaultMethods) raw else "Lainnya")
    }
    var selectedWalletId by remember(editingTransaction) {
        mutableStateOf(
            editingTransaction?.walletId?.takeIf { it.isNotBlank() }
                ?: walletStatuses.firstOrNull()?.wallet?.id
        )
    }
    LaunchedEffect(walletStatuses) {
        if (selectedWalletId.isNullOrBlank() && walletStatuses.isNotEmpty()) {
            selectedWalletId = walletStatuses.first().wallet.id
        }
    }
    var customPaymentMethod by remember(editingTransaction) {
        val raw = editingTransaction?.paymentMethod.orEmpty()
        mutableStateOf(if (raw.isNotBlank() && raw !in PaymentMethods.defaultMethods) raw else "")
    }
    var notes by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.notes.orEmpty())
    }
    var selectedSourceIncomeId by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.sourceIncomeId?.takeIf { it.isNotBlank() })
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showQuickAddCategory by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var duplicateMatches by remember { mutableStateOf<List<DuplicateMatchResult>>(emptyList()) }

    val selectedMonthLocked = isDateLocked(dateEpochMillis)
    val originalMonthLocked = editingTransaction != null && isDateLocked(editingTransaction.dateEpochMillis)
    val anyLockBlocked = selectedMonthLocked || originalMonthLocked

    val availableIncomeSources = remember(incomeFundStatuses, editingTransaction) {
        incomeFundStatuses.map { status ->
            val refundOwnAmount = if (
                editingTransaction != null &&
                editingTransaction.transactionType == TransactionType.EXPENSE &&
                editingTransaction.sourceIncomeId == status.incomeTransaction.id
            ) {
                editingTransaction.amount
            } else {
                0L
            }
            val effectiveRemaining = (status.remainingAmount + refundOwnAmount).coerceAtMost(status.incomeTransaction.amount)
            status.copy(remainingAmount = effectiveRemaining)
        }
    }

    val filteredCategories = remember(categories, selectedType) {
        categories.filter { it.transactionType == selectedType }
    }

    LaunchedEffect(selectedType, filteredCategories) {
        if (filteredCategories.isNotEmpty() && filteredCategories.none { it.id == selectedCategoryId }) {
            selectedCategoryId = filteredCategories.first().id
        }
    }

    if (isEditMode) {
        BackHandler(enabled = true) { onCancel() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("add_edit_transaction_screen")
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (isEditMode) {
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                }
                Column {
                    Text(
                        text = if (isEditMode) "Edit Transaksi" else "Catat Transaksi",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Tersimpan ke cloud & Google Sheets",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (!isEditMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onOpenAiSmartCapture(2) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_shortcut_scan_nota"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(DanaFlowIcons.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan Nota AI", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { onOpenAiSmartCapture(1) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_shortcut_wa_voice"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(DanaFlowIcons.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("WA / Suara AI", maxLines = 1, softWrap = false)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (anyLockBlocked) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Periode bulan ini sudah ditutup buku. Buka kunci di Kalender Keuangan untuk menyimpan atau mengubah.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Segmented Transaction Type Toggle
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TypeToggleButton(
                    label = "Pemasukan",
                    icon = DanaFlowIcons.ArrowDownward,
                    selected = selectedType == TransactionType.INCOME,
                    activeColor = financeColors.income,
                    onClick = { selectedType = TransactionType.INCOME },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("type_income_button")
                )
                TypeToggleButton(
                    label = "Pengeluaran",
                    icon = DanaFlowIcons.ArrowUpward,
                    selected = selectedType == TransactionType.EXPENSE,
                    activeColor = financeColors.expense,
                    onClick = { selectedType = TransactionType.EXPENSE },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("type_expense_button")
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Amount Input Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "Nominal Uang (Rupiah)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = amountDigits,
                    onValueChange = { input ->
                        val cleaned = input.filter { it.isDigit() }.take(12)
                        amountDigits = cleaned
                        validationError = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("amount_input"),
                    prefix = {
                        Text(
                            text = "Rp ",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (selectedType == TransactionType.INCOME) financeColors.income else financeColors.expense
                        )
                    },
                    placeholder = { Text("0") },
                    supportingText = {
                        val parsed = amountDigits.toLongOrNull() ?: 0L
                        if (parsed > 0L) {
                            Text(
                                text = "Terformat: ${Formatters.formatRupiah(parsed)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selectedType == TransactionType.INCOME) financeColors.income else financeColors.expense
                            )
                        }
                    },
                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AMOUNT_PRESETS.forEach { (label, preset) ->
                        FilterChip(
                            selected = amountDigits.toLongOrNull() == preset,
                            onClick = { amountDigits = preset.toString() },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (selectedType == TransactionType.EXPENSE) {
            val selectedSource = availableIncomeSources.firstOrNull { it.incomeTransaction.id == selectedSourceIncomeId }
            val parsedAmount = amountDigits.toLongOrNull() ?: 0L
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_funding_source_section")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = DanaFlowIcons.AccountBalanceWallet,
                            contentDescription = "Sumber Dana Pemasukan",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pakai Dana dari Pemasukan",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Dana pemasukan yang dipilih akan otomatis berkurang",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "source_income_general") {
                            Surface(
                                onClick = { selectedSourceIncomeId = null },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selectedSourceIncomeId == null) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                border = BorderStroke(
                                    width = if (selectedSourceIncomeId == null) 1.5.dp else 1.dp,
                                    color = if (selectedSourceIncomeId == null) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        financeColors.cardBorder
                                    }
                                ),
                                modifier = Modifier.testTag("source_income_general")
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Text(
                                        text = "Saldo Umum",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Semua saldo tersedia",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        items(
                            items = availableIncomeSources,
                            key = { it.incomeTransaction.id },
                            contentType = { "income_source" }
                        ) { src ->
                            val isSelected = selectedSourceIncomeId == src.incomeTransaction.id
                            Surface(
                                onClick = { selectedSourceIncomeId = src.incomeTransaction.id },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    financeColors.incomeContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) financeColors.income else financeColors.cardBorder
                                ),
                                modifier = Modifier.testTag("source_income_${src.incomeTransaction.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .width(178.dp)
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = src.incomeTransaction.description.ifBlank { src.incomeTransaction.categoryName },
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${src.incomeTransaction.categoryName} • ${src.incomeTransaction.dateFormatted}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Sisa: ${Formatters.formatRupiah(src.remainingAmount)}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (src.remainingAmount > 0L) financeColors.income else financeColors.warning,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    if (selectedSource != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val afterDeduction = (selectedSource.remainingAmount - parsedAmount)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (afterDeduction >= 0L) {
                                financeColors.incomeContainer.copy(alpha = 0.6f)
                            } else {
                                financeColors.warningContainer.copy(alpha = 0.7f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (afterDeduction >= 0L) {
                                    "Sisa dana \"${selectedSource.incomeTransaction.description}\" setelah dipakai: ${Formatters.formatRupiah(afterDeduction)}"
                                } else {
                                    "Melebihi sisa dana sumber ini sebesar ${Formatters.formatRupiah(-afterDeduction)} (sisa diambil dari saldo umum)"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }

        // Date Picker Button
        Surface(
            onClick = { showDatePicker = true },
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("date_picker_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = DanaFlowIcons.CalendarToday,
                        contentDescription = "Tanggal Transaksi",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Tanggal Transaksi",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = Formatters.formatDateId(dateEpochMillis),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Text(
                    text = "Ubah",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Category Selection
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Kategori ${selectedType.labelId}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { showQuickAddCategory = true }) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Tambah", maxLines = 1, softWrap = false)
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filteredCategories.forEach { cat ->
                val isSelected = cat.id == selectedCategoryId
                val badgeColor = CategoryVisuals.parseColor(cat.colorHex)
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedCategoryId = cat.id },
                    leadingIcon = {
                        Icon(
                            imageVector = CategoryVisuals.iconForKey(cat.iconKey),
                            contentDescription = cat.name,
                            tint = if (isSelected) PureWhite else badgeColor,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(cat.name) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = PureWhite
                    ),
                    modifier = Modifier.testTag("category_chip_${cat.id}")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Description
        OutlinedTextField(
            value = description,
            onValueChange = {
                description = it.take(150)
                validationError = null
            },
            label = { Text("Keterangan / Deskripsi") },
            placeholder = { Text("Contoh: Penjualan produk A, Belanja bahan baku...") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("description_input"),
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (walletStatuses.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Dompet / Akun Saldo",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                walletStatuses.forEach { ws ->
                    FilterChip(
                        selected = selectedWalletId == ws.wallet.id,
                        onClick = { selectedWalletId = ws.wallet.id },
                        label = {
                            Text(
                                "${ws.wallet.name} (${Formatters.formatRupiah(ws.currentBalance)})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("wallet_chip_${ws.wallet.id}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Payment Method
        Text(
            text = "Metode Pembayaran",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PaymentMethods.defaultMethods.forEach { method ->
                FilterChip(
                    selected = paymentMethod == method,
                    onClick = { paymentMethod = method },
                    label = { Text(method) },
                    modifier = Modifier.testTag("payment_chip_$method")
                )
            }
        }

        if (paymentMethod == "Lainnya") {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = customPaymentMethod,
                onValueChange = { customPaymentMethod = it.take(40) },
                label = { Text("Sebutkan Metode Pembayaran") },
                placeholder = { Text("Contoh: Giro, Cek, PayLater...") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Additional Notes
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it.take(500) },
            label = { Text("Catatan Tambahan (Opsional)") },
            placeholder = { Text("Nomor invoice, nama pelanggan, atau catatan lain...") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("notes_input"),
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(14.dp)
        )

        if (validationError != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = validationError!!,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Primary Save Button (thumb friendly)
        Button(
            onClick = {
                val parsedAmount = amountDigits.toLongOrNull() ?: 0L
                val chosenCategory = filteredCategories.firstOrNull { it.id == selectedCategoryId }
                    ?: filteredCategories.firstOrNull()
                    ?: TransactionCategory(
                        id = if (selectedType == TransactionType.INCOME) "inc_lainnya" else "exp_lainnya",
                        name = if (selectedType == TransactionType.INCOME) "Pendapatan lainnya" else "Pengeluaran lainnya",
                        type = selectedType.name
                    )

                when {
                    parsedAmount <= 0L -> validationError = "Masukkan nominal uang yang valid (lebih dari Rp 0)."
                    description.trim().isEmpty() -> validationError = "Keterangan atau deskripsi transaksi wajib diisi."
                    else -> {
                        val finalMethod = if (paymentMethod == "Lainnya" && customPaymentMethod.isNotBlank()) {
                            customPaymentMethod.trim()
                        } else {
                            paymentMethod
                        }
                        val chosenSource = if (selectedType == TransactionType.EXPENSE && selectedSourceIncomeId != null) {
                            availableIncomeSources.firstOrNull { it.incomeTransaction.id == selectedSourceIncomeId }
                        } else {
                            null
                        }
                        val matches = onCheckDuplicates(
                            dateEpochMillis,
                            selectedType,
                            parsedAmount,
                            chosenCategory.id,
                            description.trim(),
                            editingTransaction?.id
                        )
                        if (matches.isNotEmpty()) {
                            duplicateMatches = matches
                        } else {
                            onSave(
                                editingTransaction?.id,
                                dateEpochMillis,
                                selectedType,
                                chosenCategory,
                                description.trim(),
                                parsedAmount,
                                finalMethod,
                                notes.trim().takeIf { it.isNotEmpty() },
                                chosenSource?.incomeTransaction?.id,
                                chosenSource?.incomeTransaction?.description?.ifBlank { chosenSource.incomeTransaction.categoryName },
                                selectedWalletId
                            )
                        }
                    }
                }
            },
            enabled = !isBusy && !anyLockBlocked,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .testTag("save_transaction_button"),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (selectedType == TransactionType.INCOME) financeColors.income else MaterialTheme.colorScheme.primary,
                contentColor = PureWhite
            )
        ) {
            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = PureWhite, strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Menyimpan...", maxLines = 1, softWrap = false)
            } else {
                Icon(Icons.Rounded.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isEditMode) "Simpan Perubahan" else "Simpan Transaksi",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    if (isEditMode) {
                        onCancel()
                    } else {
                        amountDigits = ""
                        description = ""
                        notes = ""
                        validationError = null
                        onCancel()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("cancel_transaction_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEditMode) "Batal" else "Batalkan",
                    maxLines = 1,
                    softWrap = false
                )
            }

            if (editingTransaction != null) {
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    enabled = !isBusy && !originalMonthLocked,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("delete_transaction_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = financeColors.expense
                    ),
                    border = BorderStroke(1.dp, financeColors.expense.copy(alpha = 0.7f))
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Hapus",
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = Formatters.localMillisToUtcDatePickerMillis(dateEpochMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { utcMillis ->
                        dateEpochMillis = Formatters.utcDatePickerMillisToLocalNoon(utcMillis)
                    }
                    showDatePicker = false
                }) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Batal")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDeleteConfirm && editingTransaction != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Transaksi?") },
            text = {
                Text(
                    "Transaksi \"${editingTransaction.description}\" (${Formatters.formatRupiah(editingTransaction.amount)}) akan dihapus dari akun dan Google Spreadsheet Anda."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(editingTransaction.id)
                    }
                ) {
                    Text("Hapus", color = financeColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showQuickAddCategory) {
        var newCatName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showQuickAddCategory = false },
            title = { Text("Tambah Kategori ${selectedType.labelId}") },
            text = {
                OutlinedTextField(
                    value = newCatName,
                    onValueChange = { newCatName = it.take(60) },
                    label = { Text("Nama Kategori") },
                    placeholder = { Text("Contoh: Bonus, Pajak, Internet...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newCatName.trim().isNotEmpty(),
                    onClick = {
                        onCreateCategory(newCatName.trim(), selectedType)
                        showQuickAddCategory = false
                    }
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickAddCategory = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (duplicateMatches.isNotEmpty()) {
        val firstMatch = duplicateMatches.first()
        AlertDialog(
            onDismissRequest = { duplicateMatches = emptyList() },
            icon = { Icon(DanaFlowIcons.WarningAmber, contentDescription = null, tint = financeColors.warning) },
            title = { Text("Terdeteksi Transaksi Ganda") },
            text = {
                Text(
                    "${firstMatch.reason}: \"${firstMatch.existingTransaction.description}\" (${Formatters.formatRupiah(firstMatch.existingTransaction.amount)}) pada ${firstMatch.existingTransaction.dateFormatted}. Tetap simpan transaksi ini?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        duplicateMatches = emptyList()
                        val parsedAmount = amountDigits.toLongOrNull() ?: 0L
                        val chosenCategory = filteredCategories.firstOrNull { it.id == selectedCategoryId }
                            ?: filteredCategories.firstOrNull()
                            ?: TransactionCategory(
                                id = if (selectedType == TransactionType.INCOME) "inc_lainnya" else "exp_lainnya",
                                name = if (selectedType == TransactionType.INCOME) "Pendapatan lainnya" else "Pengeluaran lainnya",
                                type = selectedType.name
                            )
                        val finalMethod = if (paymentMethod == "Lainnya" && customPaymentMethod.isNotBlank()) {
                            customPaymentMethod.trim()
                        } else {
                            paymentMethod
                        }
                        val chosenSource = if (selectedType == TransactionType.EXPENSE && selectedSourceIncomeId != null) {
                            availableIncomeSources.firstOrNull { it.incomeTransaction.id == selectedSourceIncomeId }
                        } else {
                            null
                        }
                        onSave(
                            editingTransaction?.id,
                            dateEpochMillis,
                            selectedType,
                            chosenCategory,
                            description.trim(),
                            parsedAmount,
                            finalMethod,
                            notes.trim().takeIf { it.isNotEmpty() },
                            chosenSource?.incomeTransaction?.id,
                            chosenSource?.incomeTransaction?.description?.ifBlank { chosenSource.incomeTransaction.categoryName },
                            selectedWalletId
                        )
                    },
                    modifier = Modifier.testTag("duplicate_force_save_button")
                ) {
                    Text("Simpan Tetap")
                }
            },
            dismissButton = {
                TextButton(onClick = { duplicateMatches = emptyList() }) {
                    Text("Periksa Lagi")
                }
            }
        )
    }
}

@Composable
private fun TypeToggleButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) activeColor else androidx.compose.ui.graphics.Color.Transparent,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) PureWhite else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) PureWhite else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
