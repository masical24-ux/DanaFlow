package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Wallet
import com.example.data.model.WalletTransfer
import com.example.data.model.WalletType
import com.example.ui.WalletStatus
import com.example.ui.components.CategoryVisuals
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.PureWhite
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WalletsScreen(
    walletStatuses: List<WalletStatus>,
    transfers: List<WalletTransfer>,
    isBusy: Boolean,
    isDateLocked: (Long) -> Boolean,
    onSaveWallet: (id: String?, name: String, type: WalletType, initialBalance: Long, iconKey: String, colorHex: String) -> Unit,
    onDeleteWallet: (Wallet) -> Unit,
    onCreateTransfer: (from: Wallet, to: Wallet, amount: Long, dateEpochMillis: Long, note: String?) -> Unit,
    onDeleteTransfer: (WalletTransfer) -> Unit,
    onBack: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    BackHandler { onBack() }

    var showWalletDialog by remember { mutableStateOf(false) }
    var editingWallet by remember { mutableStateOf<Wallet?>(null) }
    var showTransferDialog by remember { mutableStateOf(false) }

    val totalCombinedBalance = remember(walletStatuses) {
        walletStatuses.sumOf { it.currentBalance }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wallets_screen"),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("wallets_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                    }
                    Column {
                        Text(
                            text = "Multi-Dompet",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Tunai, rekening bank, dan e-wallet terpisah",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Combined Summary Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(financeColors.navyHeaderStart, financeColors.navyHeaderEnd)
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column {
                        Text(
                            text = "Total Gabungan Semua Dompet",
                            style = MaterialTheme.typography.labelMedium,
                            color = PureWhite.copy(alpha = 0.88f)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = Formatters.formatRupiah(totalCombinedBalance),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = PureWhite
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showTransferDialog = true },
                                enabled = walletStatuses.size >= 2 && !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_transfer_dialog_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Transfer Saldo", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = {
                                    editingWallet = null
                                    showWalletDialog = true
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_wallet_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.7f))
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = PureWhite, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Tambah Dompet", color = PureWhite, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Daftar Dompet (${walletStatuses.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }

        items(items = walletStatuses, key = { it.wallet.id }) { status ->
            val wallet = status.wallet
            val accent = CategoryVisuals.parseColor(wallet.colorHex, MaterialTheme.colorScheme.primary)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wallet_card_${wallet.id}")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = CategoryVisuals.iconForKey(wallet.iconKey),
                                    contentDescription = wallet.name,
                                    tint = accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = wallet.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = wallet.walletTypeEnum.labelId,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }
                        }
                        Row {
                            IconButton(onClick = {
                                editingWallet = wallet
                                showWalletDialog = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Ubah Dompet", modifier = Modifier.size(18.dp))
                            }
                            if (!wallet.defaultWallet) {
                                IconButton(onClick = { onDeleteWallet(wallet) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Hapus Dompet",
                                        tint = financeColors.expense,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = Formatters.formatRupiah(status.currentBalance),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (status.currentBalance >= 0L) MaterialTheme.colorScheme.onSurface else financeColors.expense
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WalletStatMini(
                            label = "Awal",
                            value = Formatters.formatRupiah(wallet.initialBalance),
                            modifier = Modifier.weight(1f)
                        )
                        WalletStatMini(
                            label = "Masuk",
                            value = "+${Formatters.formatRupiah(status.totalIncome + status.transferIn)}",
                            modifier = Modifier.weight(1f)
                        )
                        WalletStatMini(
                            label = "Keluar",
                            value = "-${Formatters.formatRupiah(status.totalExpense + status.transferOut)}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Transfer History
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Riwayat Transfer Antar-Dompet (${transfers.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Memindahkan saldo tanpa memengaruhi total pemasukan atau pengeluaran.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (transfers.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Belum ada transfer antar-dompet yang dicatat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(items = transfers, key = { it.id }) { tr ->
                val locked = isDateLocked(tr.dateEpochMillis)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.SwapHoriz,
                                    contentDescription = "Transfer",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "${tr.fromWalletName} → ${tr.toWalletName}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(tr.dateFormatted)
                                        if (!tr.note.isNullOrBlank()) append(" • ${tr.note}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = Formatters.formatRupiah(tr.amount),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (locked) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = "Periode dikunci",
                                    tint = financeColors.mutedText,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                IconButton(onClick = { onDeleteTransfer(tr) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Hapus Transfer",
                                        tint = financeColors.expense,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showWalletDialog) {
        var name by remember(editingWallet) { mutableStateOf(editingWallet?.name.orEmpty()) }
        var wType by remember(editingWallet) { mutableStateOf(editingWallet?.walletTypeEnum ?: WalletType.BANK) }
        var initialText by remember(editingWallet) {
            mutableStateOf((editingWallet?.initialBalance ?: 0L).toString())
        }
        AlertDialog(
            onDismissRequest = { showWalletDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(if (editingWallet == null) "Tambah Dompet Baru" else "Ubah Dompet") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(60) },
                        label = { Text("Nama Dompet") },
                        placeholder = { Text("Contoh: BCA Usaha, GoPay, Brankas") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Jenis Dompet", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WalletType.entries.forEach { t ->
                            FilterChip(
                                selected = wType == t,
                                onClick = { wType = t },
                                label = { Text(t.labelId) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = initialText,
                        onValueChange = { initialText = it.filter { ch -> ch.isDigit() }.take(12) },
                        label = { Text("Saldo Awal (Rp)") },
                        prefix = { Text("Rp ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.trim().isNotEmpty(),
                    onClick = {
                        val initAmt = initialText.toLongOrNull() ?: 0L
                        onSaveWallet(
                            editingWallet?.id,
                            name.trim(),
                            wType,
                            initAmt,
                            wType.defaultIconKey,
                            wType.defaultColorHex
                        )
                        showWalletDialog = false
                    }
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showWalletDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showTransferDialog && walletStatuses.size >= 2) {
        val wallets = walletStatuses.map { it.wallet }
        var fromId by remember { mutableStateOf(wallets.first().id) }
        var toId by remember { mutableStateOf(wallets.getOrElse(1) { wallets.first() }.id) }
        var amountDigits by remember { mutableStateOf("") }
        var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var note by remember { mutableStateOf("") }
        var showDatePicker by remember { mutableStateOf(false) }
        var errorText by remember { mutableStateOf<String?>(null) }

        val periodLocked = isDateLocked(dateMillis)

        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Transfer Antar-Dompet") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Saldo berpindah dari dompet asal ke tujuan tanpa dihitung sebagai pemasukan atau pengeluaran.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Dari Dompet", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        wallets.forEach { w ->
                            FilterChip(
                                selected = fromId == w.id,
                                onClick = {
                                    fromId = w.id
                                    if (toId == fromId) {
                                        toId = wallets.firstOrNull { it.id != fromId }?.id ?: toId
                                    }
                                },
                                label = { Text(w.name) }
                            )
                        }
                    }
                    Text("Ke Dompet", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        wallets.filter { it.id != fromId }.forEach { w ->
                            FilterChip(
                                selected = toId == w.id,
                                onClick = { toId = w.id },
                                label = { Text(w.name) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = amountDigits,
                        onValueChange = {
                            amountDigits = it.filter { ch -> ch.isDigit() }.take(12)
                            errorText = null
                        },
                        label = { Text("Nominal Transfer (Rp)") },
                        prefix = { Text("Rp ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transfer_amount_input")
                    )
                    Surface(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, financeColors.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Tanggal: ${Formatters.formatDateId(dateMillis)}", style = MaterialTheme.typography.bodySmall)
                            Text("Ubah", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(300) },
                        label = { Text("Catatan (Opsional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (periodLocked) {
                        Text(
                            text = "Bulan pada tanggal ini sudah ditutup buku.",
                            style = MaterialTheme.typography.labelSmall,
                            color = financeColors.expense
                        )
                    }
                    if (errorText != null) {
                        Text(errorText!!, style = MaterialTheme.typography.labelSmall, color = financeColors.expense)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !periodLocked,
                    onClick = {
                        val fromW = wallets.firstOrNull { it.id == fromId }
                        val toW = wallets.firstOrNull { it.id == toId }
                        val amt = amountDigits.toLongOrNull() ?: 0L
                        when {
                            fromW == null || toW == null || fromW.id == toW.id ->
                                errorText = "Pilih dompet asal dan tujuan yang berbeda."
                            amt <= 0L ->
                                errorText = "Masukkan nominal transfer lebih dari Rp 0."
                            else -> {
                                onCreateTransfer(fromW, toW, amt, dateMillis, note.trim().takeIf { it.isNotEmpty() })
                                showTransferDialog = false
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_transfer_button")
                ) { Text("Transfer") }
            },
            dismissButton = {
                TextButton(onClick = { showTransferDialog = false }) { Text("Batal") }
            }
        )

        if (showDatePicker) {
            val state = rememberDatePickerState(
                initialSelectedDateMillis = Formatters.localMillisToUtcDatePickerMillis(dateMillis)
            )
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let {
                            dateMillis = Formatters.utcDatePickerMillisToLocalNoon(it)
                        }
                        showDatePicker = false
                    }) { Text("Pilih") }
                },
                dismissButton = {
                    TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
                }
            ) { DatePicker(state = state) }
        }
    }
}

@Composable
private fun WalletStatMini(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
