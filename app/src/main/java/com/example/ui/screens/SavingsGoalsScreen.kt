package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.SavingsEntry
import com.example.data.model.SavingsEntryType
import com.example.data.model.SavingsGoal
import com.example.ui.components.CategoryVisuals
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.PureWhite
import com.example.util.Formatters

@Composable
fun SavingsGoalsScreen(
    goals: List<SavingsGoal>,
    entries: List<SavingsEntry>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSaveGoal: (
        goalId: String?,
        title: String,
        targetAmount: Long,
        initialCurrentAmount: Long,
        deadlineEpochMillis: Long,
        iconKey: String,
        colorHex: String,
        notes: String?
    ) -> Unit,
    onDeleteGoal: (goalId: String, title: String) -> Unit,
    onRecordEntry: (
        goal: SavingsGoal,
        entryType: SavingsEntryType,
        amount: Long,
        dateEpochMillis: Long,
        note: String?
    ) -> Unit
) {
    BackHandler { onBack() }

    val financeColors = LocalFinanceColors.current
    var showGoalDialog by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var activeEntryRequest by remember { mutableStateOf<Pair<SavingsGoal, SavingsEntryType>?>(null) }
    var deleteConfirmGoal by remember { mutableStateOf<SavingsGoal?>(null) }

    val totalSaved = remember(goals) { goals.sumOf { it.currentAmount } }
    val totalTarget = remember(goals) { goals.sumOf { it.targetAmount } }
    val overallPercent = if (totalTarget > 0L) {
        ((totalSaved.toDouble() / totalTarget.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    } else {
        0
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("savings_goals_screen"),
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
                        modifier = Modifier.testTag("savings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                    Column {
                        Text(
                            text = "Target Tabungan",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Setoran, penarikan & tenggat waktu",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Button(
                    onClick = {
                        editingGoal = null
                        showGoalDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_savings_goal_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Target", maxLines = 1, softWrap = false)
                }
            }
        }

        // Summary Header Card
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
                                listOf(
                                    financeColors.navyHeaderStart,
                                    financeColors.navyHeaderEnd,
                                    Emerald500.copy(alpha = 0.90f)
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Total Tabungan Terkumpul",
                                style = MaterialTheme.typography.labelLarge,
                                color = PureWhite.copy(alpha = 0.9f)
                            )
                            Surface(
                                shape = CircleShape,
                                color = PureWhite.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = "$overallPercent% tercapai",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = PureWhite,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = Formatters.formatRupiah(totalSaved),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = PureWhite
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Dari total target ${Formatters.formatRupiah(totalTarget)} (${goals.size} target)",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        if (goals.isEmpty()) {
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
                            imageVector = Icons.Rounded.Savings,
                            contentDescription = null,
                            tint = financeColors.income,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Belum Ada Target Tabungan",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Buat target seperti Dana Darurat, Modal Usaha, atau Liburan dan pantau persentase pencapaiannya.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(goals, key = { it.id }, contentType = { "savings_goal" }) { goal ->
                SavingsGoalCard(
                    goal = goal,
                    isBusy = isBusy,
                    onDeposit = { activeEntryRequest = goal to SavingsEntryType.DEPOSIT },
                    onWithdraw = { activeEntryRequest = goal to SavingsEntryType.WITHDRAWAL },
                    onEdit = {
                        editingGoal = goal
                        showGoalDialog = true
                    },
                    onDelete = { deleteConfirmGoal = goal }
                )
            }
        }

        if (entries.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Riwayat Setoran & Penarikan",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(entries.take(25), key = { it.id }, contentType = { "savings_entry" }) { entry ->
                val isDeposit = entry.entryTypeEnum == SavingsEntryType.DEPOSIT
                val tint = if (isDeposit) financeColors.income else financeColors.expense
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tint.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isDeposit) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                                contentDescription = entry.entryTypeEnum.labelId,
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${entry.entryTypeEnum.labelId} • ${entry.goalTitle}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (!entry.note.isNullOrBlank()) "${entry.dateFormatted} • ${entry.note}" else entry.dateFormatted,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = Formatters.formatRupiahSigned(entry.amount, isDeposit),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = tint,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(18.dp)) }
    }

    if (showGoalDialog) {
        SavingsGoalEditorDialog(
            editingGoal = editingGoal,
            onDismiss = { showGoalDialog = false },
            onSave = { title, targetAmt, initialCurrAmt, deadlineMs, colorHex, notes ->
                onSaveGoal(
                    editingGoal?.id,
                    title,
                    targetAmt,
                    if (editingGoal != null) editingGoal!!.currentAmount else initialCurrAmt,
                    deadlineMs,
                    "savings",
                    colorHex,
                    notes
                )
                showGoalDialog = false
            }
        )
    }

    activeEntryRequest?.let { (goal, type) ->
        SavingsEntryDialog(
            goal = goal,
            entryType = type,
            onDismiss = { activeEntryRequest = null },
            onSubmit = { amount, note ->
                onRecordEntry(goal, type, amount, System.currentTimeMillis(), note)
                activeEntryRequest = null
            }
        )
    }

    deleteConfirmGoal?.let { goal ->
        AlertDialog(
            onDismissRequest = { deleteConfirmGoal = null },
            title = { Text("Hapus Target Tabungan?") },
            text = { Text("Target \"${goal.title}\" akan dihapus dari daftar Anda.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteGoal(goal.id, goal.title)
                    deleteConfirmGoal = null
                }) {
                    Text("Hapus", color = financeColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmGoal = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun SavingsGoalCard(
    goal: SavingsGoal,
    isBusy: Boolean,
    onDeposit: () -> Unit,
    onWithdraw: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val accent = remember(goal.colorHex) { CategoryVisuals.parseColor(goal.colorHex, financeColors.income) }
    val daysLeft = remember(goal.deadlineEpochMillis) { Formatters.daysUntil(goal.deadlineEpochMillis) }
    val deadlineText = when {
        goal.currentAmount >= goal.targetAmount -> "Target tercapai!"
        daysLeft < 0 -> "Lewat tenggat ${-daysLeft} hari (${goal.deadlineFormatted})"
        daysLeft == 0 -> "Tenggat hari ini (${goal.deadlineFormatted})"
        else -> "H-$daysLeft • ${goal.deadlineFormatted}"
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, financeColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("savings_goal_card_${goal.id}")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Flag,
                            contentDescription = goal.title,
                            tint = accent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = goal.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = deadlineText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (daysLeft < 0 && goal.currentAmount < goal.targetAmount) {
                                financeColors.expense
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = accent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${goal.progressPercent}%",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Ubah Target", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Hapus Target",
                            tint = financeColors.expense,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { goal.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(CircleShape),
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Terkumpul",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatRupiah(goal.currentAmount),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = accent
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Target (${Formatters.formatRupiah(goal.remainingToTarget)} lagi)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatRupiah(goal.targetAmount),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onDeposit,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("deposit_goal_${goal.id}"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = financeColors.income,
                        contentColor = PureWhite
                    )
                ) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Setor", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onWithdraw,
                    enabled = !isBusy && goal.currentAmount > 0L,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("withdraw_goal_${goal.id}"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = financeColors.expense),
                    border = BorderStroke(1.dp, financeColors.expense.copy(alpha = 0.55f))
                ) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tarik", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavingsGoalEditorDialog(
    editingGoal: SavingsGoal?,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        targetAmount: Long,
        initialCurrentAmount: Long,
        deadlineEpochMillis: Long,
        colorHex: String,
        notes: String?
    ) -> Unit
) {
    var title by remember(editingGoal) { mutableStateOf(editingGoal?.title.orEmpty()) }
    var targetDigits by remember(editingGoal) { mutableStateOf(editingGoal?.targetAmount?.toString().orEmpty()) }
    var initialDigits by remember(editingGoal) { mutableStateOf(editingGoal?.currentAmount?.toString() ?: "0") }
    var deadlineMillis by remember(editingGoal) {
        mutableLongStateOf(
            editingGoal?.deadlineEpochMillis ?: (System.currentTimeMillis() + 90L * 86_400_000L)
        )
    }
    var notes by remember(editingGoal) { mutableStateOf(editingGoal?.notes.orEmpty()) }
    var selectedColor by remember(editingGoal) { mutableStateOf(editingGoal?.colorHex ?: "#0284C7") }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(if (editingGoal == null) "Buat Target Tabungan" else "Ubah Target Tabungan") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text("Nama Target") },
                    placeholder = { Text("Contoh: Dana Darurat, DP Rumah...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_title_input"),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = targetDigits,
                    onValueChange = { targetDigits = it.filter { ch -> ch.isDigit() }.take(12) },
                    label = { Text("Nominal Target (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_target_input"),
                    shape = RoundedCornerShape(14.dp)
                )
                if (editingGoal == null) {
                    OutlinedTextField(
                        value = initialDigits,
                        onValueChange = { initialDigits = it.filter { ch -> ch.isDigit() }.take(12) },
                        label = { Text("Saldo Awal Tabungan (Opsional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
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
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Tenggat: ${Formatters.formatDateId(deadlineMillis)}", style = MaterialTheme.typography.bodyMedium)
                        }
                        Text("Ubah", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryVisuals.colorHexOptions.take(6).forEach { hex ->
                        Surface(
                            onClick = { selectedColor = hex },
                            shape = CircleShape,
                            color = CategoryVisuals.parseColor(hex),
                            border = if (selectedColor == hex) BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface) else null,
                            modifier = Modifier.size(28.dp)
                        ) {}
                    }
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
            val parsedTarget = targetDigits.toLongOrNull() ?: 0L
            TextButton(
                enabled = title.trim().isNotEmpty() && parsedTarget > 0L,
                onClick = {
                    onSave(
                        title.trim(),
                        parsedTarget,
                        initialDigits.toLongOrNull() ?: 0L,
                        deadlineMillis,
                        selectedColor,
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
            initialSelectedDateMillis = Formatters.localMillisToUtcDatePickerMillis(deadlineMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        deadlineMillis = Formatters.utcDatePickerMillisToLocalNoon(it)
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

@Composable
private fun SavingsEntryDialog(
    goal: SavingsGoal,
    entryType: SavingsEntryType,
    onDismiss: () -> Unit,
    onSubmit: (amount: Long, note: String?) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var amountDigits by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val isDeposit = entryType == SavingsEntryType.DEPOSIT
    val parsedAmount = amountDigits.toLongOrNull() ?: 0L
    val exceedsBalance = !isDeposit && parsedAmount > goal.currentAmount

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text("${entryType.labelId} • ${goal.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Saldo tabungan saat ini: ${Formatters.formatRupiah(goal.currentAmount)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountDigits,
                    onValueChange = { amountDigits = it.filter { ch -> ch.isDigit() }.take(12) },
                    label = { Text("Nominal (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = exceedsBalance,
                    supportingText = {
                        if (exceedsBalance) {
                            Text("Melebihi saldo tabungan tersedia", color = financeColors.expense)
                        } else if (parsedAmount > 0L) {
                            Text(Formatters.formatRupiah(parsedAmount))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("savings_entry_amount_input"),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("Catatan (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsedAmount > 0L && !exceedsBalance,
                onClick = { onSubmit(parsedAmount, note.trim().takeIf { it.isNotEmpty() }) }
            ) {
                Text(if (isDeposit) "Setor" else "Tarik")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
