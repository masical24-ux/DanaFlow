package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.FilterAltOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.ui.TransactionFilterState
import com.example.ui.TransactionSortOrder
import com.example.ui.TransactionTypeFilter
import com.example.ui.components.TransactionCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.util.Formatters
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    transactions: List<FinancialTransaction>,
    categories: List<TransactionCategory>,
    filterState: TransactionFilterState,
    incomeAllocationMap: Map<String, Long> = emptyMap(),
    onSearchChange: (String) -> Unit,
    onTypeFilterChange: (TransactionTypeFilter) -> Unit,
    onCategoryFilterChange: (String?) -> Unit,
    onSpecificDateChange: (Long?) -> Unit,
    onMonthYearChange: (Int?, Int?) -> Unit,
    onSortOrderChange: (TransactionSortOrder) -> Unit,
    onClearFilters: () -> Unit,
    onEditTransaction: (FinancialTransaction) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    var showDatePicker by remember { mutableStateOf(false) }
    var showMonthYearDialog by remember { mutableStateOf(false) }
    var showCategoryMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    val hasActiveExtraFilters = filterState.categoryId != null ||
        filterState.specificDateMillis != null ||
        filterState.filterMonthZeroBased != null ||
        filterState.filterYear != null ||
        filterState.typeFilter != TransactionTypeFilter.ALL ||
        filterState.searchQuery.isNotBlank()

    val totalFilteredNet = remember(transactions) {
        transactions.sumOf {
            if (it.transactionType == TransactionType.INCOME) it.amount else -it.amount
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("transactions_screen")
    ) {
        // Header & Search
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Text(
                text = "Riwayat Transaksi",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = filterState.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_transactions_input"),
                placeholder = { Text("Cari keterangan, kategori, metode...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = "Cari")
                },
                trailingIcon = {
                    if (filterState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Hapus pencarian")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Type Filter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TransactionTypeFilter.entries.forEach { tf ->
                    FilterChip(
                        selected = filterState.typeFilter == tf,
                        onClick = { onTypeFilterChange(tf) },
                        label = { Text(tf.labelId, maxLines = 1, softWrap = false) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("filter_type_${tf.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Date, Month/Year, Category, Sort Filter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Specific Date
                FilterChip(
                    selected = filterState.specificDateMillis != null,
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = {
                        Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = {
                        Text(
                            text = filterState.specificDateMillis?.let { Formatters.formatDateId(it) } ?: "Tanggal",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )

                // Month & Year
                FilterChip(
                    selected = filterState.filterMonthZeroBased != null || filterState.filterYear != null,
                    onClick = { showMonthYearDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = {
                        val label = when {
                            filterState.filterMonthZeroBased != null && filterState.filterYear != null ->
                                Formatters.formatMonthYearId(filterState.filterMonthZeroBased, filterState.filterYear)
                            filterState.filterYear != null -> "Tahun ${filterState.filterYear}"
                            else -> "Bulan/Tahun"
                        }
                        Text(label, maxLines = 1, softWrap = false)
                    }
                )

                // Category dropdown
                Box {
                    val selectedCatName = categories.firstOrNull { it.id == filterState.categoryId }?.name
                    FilterChip(
                        selected = filterState.categoryId != null,
                        onClick = { showCategoryMenu = true },
                        shape = RoundedCornerShape(14.dp),
                        leadingIcon = {
                            Icon(Icons.Rounded.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(selectedCatName ?: "Kategori", maxLines = 1, softWrap = false) }
                    )
                    DropdownMenu(
                        expanded = showCategoryMenu,
                        onDismissRequest = { showCategoryMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Semua Kategori") },
                            onClick = {
                                onCategoryFilterChange(null)
                                showCategoryMenu = false
                            }
                        )
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text("${cat.name} (${cat.transactionType.labelId})") },
                                onClick = {
                                    onCategoryFilterChange(cat.id)
                                    showCategoryMenu = false
                                }
                            )
                        }
                    }
                }

                // Sort order dropdown
                Box {
                    FilterChip(
                        selected = filterState.sortOrder != TransactionSortOrder.NEWEST,
                        onClick = { showSortMenu = true },
                        shape = RoundedCornerShape(14.dp),
                        leadingIcon = {
                            Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(filterState.sortOrder.labelId, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors()
                    )
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        TransactionSortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text(order.labelId) },
                                onClick = {
                                    onSortOrderChange(order)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }

                if (hasActiveExtraFilters) {
                    FilterChip(
                        selected = false,
                        onClick = onClearFilters,
                        shape = RoundedCornerShape(14.dp),
                        leadingIcon = {
                            Icon(Icons.Rounded.FilterAltOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Reset", maxLines = 1, softWrap = false) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Result summary bar
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${transactions.size} transaksi",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = Formatters.formatRupiahSigned(totalFilteredNet, totalFilteredNet >= 0),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (totalFilteredNet >= 0) financeColors.income else financeColors.expense,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // List
        if (transactions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Tidak Ada Transaksi Cocok",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (hasActiveExtraFilters) {
                                "Coba ubah atau reset filter pencarian Anda."
                            } else {
                                "Mulai catat transaksi keuangan Anda lewat tombol + di bawah."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = transactions,
                    key = { it.id },
                    contentType = { "transaction" }
                ) { tx ->
                    TransactionCard(
                        transaction = tx,
                        category = categoryMap[tx.categoryId],
                        allocatedUsedAmount = incomeAllocationMap[tx.id] ?: 0L,
                        onClick = { onEditTransaction(tx) }
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = Formatters.localMillisToUtcDatePickerMillis(
                filterState.specificDateMillis ?: System.currentTimeMillis()
            )
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    onSpecificDateChange(
                        pickerState.selectedDateMillis?.let {
                            Formatters.utcDatePickerMillisToLocalNoon(it)
                        }
                    )
                    showDatePicker = false
                }) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                Row {
                    if (filterState.specificDateMillis != null) {
                        TextButton(onClick = {
                            onSpecificDateChange(null)
                            showDatePicker = false
                        }) {
                            Text("Hapus")
                        }
                    }
                    TextButton(onClick = { showDatePicker = false }) {
                        Text("Batal")
                    }
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showMonthYearDialog) {
        val nowCal = Calendar.getInstance()
        var selectedYear by remember { mutableIntStateOf(filterState.filterYear ?: nowCal.get(Calendar.YEAR)) }
        var selectedMonth by remember {
            mutableIntStateOf(filterState.filterMonthZeroBased ?: nowCal.get(Calendar.MONTH))
        }
        var allMonthsInYear by remember {
            mutableStateOf(filterState.filterMonthZeroBased == null && filterState.filterYear != null)
        }
        val currentYear = nowCal.get(Calendar.YEAR)
        val years = ((currentYear - 4)..(currentYear + 1)).toList()

        AlertDialog(
            onDismissRequest = { showMonthYearDialog = false },
            title = { Text("Filter Bulan & Tahun") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Pilih Tahun", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        years.forEach { yr ->
                            FilterChip(
                                selected = selectedYear == yr,
                                onClick = { selectedYear = yr },
                                label = { Text(yr.toString()) }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = allMonthsInYear,
                            onClick = { allMonthsInYear = true }
                        )
                        Text("Sepanjang Tahun $selectedYear")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = !allMonthsInYear,
                            onClick = { allMonthsInYear = false }
                        )
                        Text("Bulan Tertentu")
                    }

                    if (!allMonthsInYear) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (rowIdx in 0 until 4) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for (colIdx in 0 until 3) {
                                        val m = rowIdx * 3 + colIdx
                                        FilterChip(
                                            selected = selectedMonth == m,
                                            onClick = { selectedMonth = m },
                                            label = { Text(Formatters.formatShortMonth(m), maxLines = 1, softWrap = false) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onMonthYearChange(if (allMonthsInYear) null else selectedMonth, selectedYear)
                    showMonthYearDialog = false
                }) {
                    Text("Terapkan")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onMonthYearChange(null, null)
                        showMonthYearDialog = false
                    }) {
                        Text("Reset")
                    }
                    TextButton(onClick = { showMonthYearDialog = false }) {
                        Text("Batal")
                    }
                }
            }
        )
    }
}
