package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PaymentMethods
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringTemplateKind
import com.example.data.model.RecurringTransaction
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.util.Formatters
import com.example.util.ReminderNotificationHelper

private val PRESET_TEMPLATES = listOf(
    RecurringTemplateKind.SALARY,
    RecurringTemplateKind.UTILITY,
    RecurringTemplateKind.INSTALLMENT,
    RecurringTemplateKind.RENT,
    RecurringTemplateKind.OPERATIONAL
)

@Composable
fun RecurringTransactionsScreen(
    rules: List<RecurringTransaction>,
    categories: List<TransactionCategory>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSaveRule: (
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
        notes: String?
    ) -> Unit,
    onToggleActive: (ruleId: String, active: Boolean) -> Unit,
    onExecuteNow: (RecurringTransaction) -> Unit,
    onDeleteRule: (ruleId: String, title: String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val financeColors = LocalFinanceColors.current

    var hasNotificationPermission by remember {
        mutableStateOf(ReminderNotificationHelper.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    var showEditorDialog by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<RecurringTransaction?>(null) }
    var presetKindForNew by remember { mutableStateOf(RecurringTemplateKind.CUSTOM) }
    var deleteConfirmRule by remember { mutableStateOf<RecurringTransaction?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("recurring_transactions_screen"),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("recurring_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                    Column {
                        Text(
                            text = "Transaksi Berulang",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Pengingat & pencatatan otomatis terjadwal",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Button(
                    onClick = {
                        editingRule = null
                        presetKindForNew = RecurringTemplateKind.CUSTOM
                        showEditorDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_recurring_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Jadwal", maxLines = 1, softWrap = false)
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = financeColors.warningContainer.copy(alpha = 0.75f),
                    border = BorderStroke(1.dp, financeColors.warning.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = "Izin Notifikasi",
                                tint = financeColors.warning
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Aktifkan izin notifikasi agar pengingat tagihan muncul otomatis.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(onClick = {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }) {
                            Text("Izinkan")
                        }
                    }
                }
            }
        }

        // Quick Template Presets
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Template Cepat",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PRESET_TEMPLATES.forEach { preset ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                editingRule = null
                                presetKindForNew = preset
                                showEditorDialog = true
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            label = { Text(preset.labelId, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("recurring_preset_${preset.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (rules.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Autorenew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Belum Ada Jadwal Berulang",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Pilih template di atas (Gaji bulanan, Listrik & Internet, Cicilan, Sewa tempat, Operasional rutin) untuk memulai.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(rules, key = { it.id }, contentType = { "recurring_rule" }) { rule ->
                val isIncome = rule.transactionType == TransactionType.INCOME
                val accent = if (isIncome) financeColors.income else financeColors.expense
                val daysLeft = Formatters.daysUntil(rule.nextDueEpochMillis)
                val dueLabel = when {
                    !rule.active -> "Dijeda"
                    daysLeft < 0 -> "Jatuh tempo ${-daysLeft} hari lalu"
                    daysLeft == 0 -> "Jatuh tempo hari ini"
                    else -> "H-$daysLeft • ${rule.nextDueFormatted}"
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurring_card_${rule.id}")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Autorenew,
                                        contentDescription = rule.title,
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = rule.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${rule.frequencyEnum.labelId} • ${rule.categoryName} • ${rule.paymentMethod}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Switch(
                                checked = rule.active,
                                onCheckedChange = { onToggleActive(rule.id, it) }
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Formatters.formatRupiahSigned(rule.amount, isIncome),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = accent
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (rule.active && daysLeft <= 3) {
                                    financeColors.warningContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            ) {
                                Text(
                                    text = dueLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (rule.active && daysLeft <= 3) {
                                        financeColors.warning
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = buildString {
                                    append(if (rule.autoCreateEnabled) "Auto catat: Aktif" else "Auto catat: Manual")
                                    append(" • ")
                                    append(if (rule.reminderEnabled) "Pengingat: Aktif" else "Tanpa pengingat")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = financeColors.mutedText,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                IconButton(
                                    onClick = { onExecuteNow(rule) },
                                    enabled = !isBusy
                                ) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = "Catat Sekarang",
                                        tint = financeColors.income
                                    )
                                }
                                IconButton(onClick = {
                                    editingRule = rule
                                    showEditorDialog = true
                                }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Ubah Jadwal", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deleteConfirmRule = rule }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Hapus Jadwal",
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

        item { Spacer(modifier = Modifier.height(18.dp)) }
    }

    if (showEditorDialog) {
        RecurringRuleEditorDialog(
            editingRule = editingRule,
            initialPreset = presetKindForNew,
            categories = categories,
            onDismiss = { showEditorDialog = false },
            onSave = { title, kind, type, cat, amt, method, freq, dueMs, autoCreate, reminder, notes ->
                if (reminder && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onSaveRule(
                    editingRule?.id,
                    title,
                    kind,
                    type,
                    cat,
                    amt,
                    method,
                    freq,
                    dueMs,
                    autoCreate,
                    reminder,
                    editingRule?.active ?: true,
                    notes
                )
                showEditorDialog = false
            }
        )
    }

    deleteConfirmRule?.let { rule ->
        AlertDialog(
            onDismissRequest = { deleteConfirmRule = null },
            title = { Text("Hapus Jadwal Berulang?") },
            text = { Text("Jadwal \"${rule.title}\" akan dihentikan dan dihapus.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteRule(rule.id, rule.title)
                    deleteConfirmRule = null
                }) {
                    Text("Hapus", color = financeColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmRule = null }) { Text("Batal") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RecurringRuleEditorDialog(
    editingRule: RecurringTransaction?,
    initialPreset: RecurringTemplateKind,
    categories: List<TransactionCategory>,
    onDismiss: () -> Unit,
    onSave: (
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
        notes: String?
    ) -> Unit
) {
    val activeKind = editingRule?.templateKindEnum ?: initialPreset
    var title by remember(editingRule, initialPreset) {
        mutableStateOf(editingRule?.title ?: activeKind.defaultTitle)
    }
    var txType by remember(editingRule, initialPreset) {
        mutableStateOf(editingRule?.transactionType ?: activeKind.defaultType)
    }
    var selectedCatId by remember(editingRule, initialPreset) {
        mutableStateOf(editingRule?.categoryId ?: activeKind.defaultCategoryId)
    }
    var amountDigits by remember(editingRule) {
        mutableStateOf(editingRule?.amount?.toString().orEmpty())
    }
    var paymentMethod by remember(editingRule) {
        mutableStateOf(editingRule?.paymentMethod ?: "Transfer")
    }
    var frequency by remember(editingRule, initialPreset) {
        mutableStateOf(editingRule?.frequencyEnum ?: activeKind.defaultFrequency)
    }
    var nextDueMillis by remember(editingRule) {
        mutableLongStateOf(editingRule?.nextDueEpochMillis ?: System.currentTimeMillis())
    }
    var autoCreateEnabled by remember(editingRule) {
        mutableStateOf(editingRule?.autoCreateEnabled ?: true)
    }
    var reminderEnabled by remember(editingRule) {
        mutableStateOf(editingRule?.reminderEnabled ?: true)
    }
    var notes by remember(editingRule) {
        mutableStateOf(editingRule?.notes.orEmpty())
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val matchingCategories = remember(categories, txType) {
        categories.filter { it.transactionType == txType }
    }
    val chosenCategory = matchingCategories.firstOrNull { it.id == selectedCatId }
        ?: matchingCategories.firstOrNull()
        ?: TransactionCategory(
            id = activeKind.defaultCategoryId,
            name = activeKind.defaultCategoryName,
            type = txType.name
        )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(if (editingRule == null) "Jadwal Transaksi Berulang" else "Ubah Jadwal Berulang") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text("Nama Jadwal") },
                    placeholder = { Text("Gaji bulanan, Tagihan internet, Cicilan...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurring_title_input"),
                    shape = RoundedCornerShape(14.dp)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TransactionType.entries.forEach { t ->
                        FilterChip(
                            selected = txType == t,
                            onClick = { txType = t },
                            label = { Text(t.labelId, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                OutlinedTextField(
                    value = amountDigits,
                    onValueChange = { amountDigits = it.filter { ch -> ch.isDigit() }.take(12) },
                    label = { Text("Nominal (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurring_amount_input"),
                    shape = RoundedCornerShape(14.dp)
                )

                Text("Frekuensi", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RecurringFrequency.entries.forEach { f ->
                        FilterChip(
                            selected = frequency == f,
                            onClick = { frequency = f },
                            label = { Text(f.labelId, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                Text("Kategori & Metode", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    matchingCategories.forEach { cat ->
                        FilterChip(
                            selected = chosenCategory.id == cat.id,
                            onClick = { selectedCatId = cat.id },
                            label = { Text(cat.name, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PaymentMethods.defaultMethods.take(4).forEach { m ->
                        FilterChip(
                            selected = paymentMethod == m,
                            onClick = { paymentMethod = m },
                            label = { Text(m, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                Surface(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Jatuh tempo: ${Formatters.formatDateId(nextDueMillis)}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Ubah", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Catat transaksi otomatis", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = autoCreateEnabled, onCheckedChange = { autoCreateEnabled = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Kirim pengingat jatuh tempo", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(300) },
                    label = { Text("Catatan (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
            }
        },
        confirmButton = {
            val parsedAmt = amountDigits.toLongOrNull() ?: 0L
            TextButton(
                enabled = title.trim().isNotEmpty() && parsedAmt > 0L,
                onClick = {
                    onSave(
                        title.trim(),
                        activeKind,
                        txType,
                        chosenCategory,
                        parsedAmt,
                        paymentMethod,
                        frequency,
                        nextDueMillis,
                        autoCreateEnabled,
                        reminderEnabled,
                        notes.trim().takeIf { it.isNotEmpty() }
                    )
                }
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = Formatters.localMillisToUtcDatePickerMillis(nextDueMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        nextDueMillis = Formatters.utcDatePickerMillisToLocalNoon(it)
                    }
                    showDatePicker = false
                }) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}
