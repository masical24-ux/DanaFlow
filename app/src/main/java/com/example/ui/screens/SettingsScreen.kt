package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.ThemePreferences
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.InitialBalanceDialog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.PureWhite
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    profile: UserProfile?,
    userPhotoUrl: String?,
    categories: List<TransactionCategory>,
    themeMode: ThemeMode,
    whatsappNumber: String = "",
    lowBalanceThreshold: Long = ThemePreferences.DEFAULT_LOW_BALANCE_THRESHOLD,
    walletCount: Int = 3,
    lockedMonthCount: Int = 0,
    isBusy: Boolean,
    onUpdateUserProfile: (username: String, displayName: String) -> Unit,
    onUpdateInitialBalance: (Long) -> Unit,
    onSaveWhatsappNumber: (String) -> Unit = {},
    onSaveLowBalanceThreshold: (Long) -> Unit = {},
    onSaveSpreadsheetConfig: (urlOrId: String, sheetName: String, appsScriptUrl: String, autoSync: Boolean) -> Unit,
    onTestConnection: (appsScriptUrl: String, urlOrId: String, sheetName: String) -> Unit,
    onPushAllToSheets: () -> Unit,
    onPullFromSheets: () -> Unit,
    onSaveCategory: (id: String?, name: String, type: TransactionType, iconKey: String, colorHex: String) -> Unit,
    onDeleteCategory: (id: String, name: String) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOpenGuide: () -> Unit,
    onOpenSavingsGoals: () -> Unit = {},
    onOpenRecurringTransactions: () -> Unit = {},
    onOpenAiAssistant: () -> Unit = {},
    onOpenWallets: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val financeColors = LocalFinanceColors.current

    var spreadsheetInput by remember(profile?.spreadsheetUrl, profile?.spreadsheetId) {
        mutableStateOf(profile?.spreadsheetUrl?.ifBlank { profile.spreadsheetId.orEmpty() }.orEmpty())
    }
    var sheetNameInput by remember(profile?.sheetName) {
        mutableStateOf(profile?.sheetName?.ifBlank { "Transaksi" } ?: "Transaksi")
    }
    var appsScriptInput by remember(profile?.appsScriptUrl) {
        mutableStateOf(profile?.appsScriptUrl.orEmpty())
    }
    var autoSyncEnabled by remember(profile?.autoSyncEnabled) {
        mutableStateOf(profile?.autoSyncEnabled ?: true)
    }
    var waNumberInput by remember(whatsappNumber) {
        mutableStateOf(whatsappNumber)
    }
    var thresholdDigits by remember(lowBalanceThreshold) {
        mutableStateOf(lowBalanceThreshold.toString())
    }

    var editingCategory by remember { mutableStateOf<TransactionCategory?>(null) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showCategoriesManager by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showInitialBalanceDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Pengaturan & Keamanan",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // User Account Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!userPhotoUrl.isNullOrBlank()) {
                            val context = LocalContext.current
                            val avatarRequest = remember(context, userPhotoUrl) {
                                ImageRequest.Builder(context)
                                    .data(userPhotoUrl)
                                    .size(128)
                                    .crossfade(false)
                                    .build()
                            }
                            AsyncImage(
                                model = avatarRequest,
                                contentDescription = "Foto Profil",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (profile?.displayName?.firstOrNull() ?: 'D').uppercase(),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = PureWhite
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile?.displayName?.ifBlank { "Pengguna DanaFlow" } ?: "Pengguna DanaFlow",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val usernameText = profile?.username?.takeIf { it.isNotBlank() }
                            if (usernameText != null) {
                                Text(
                                    text = "@$usernameText",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = profile?.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showEditProfileDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("edit_profile_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Username", maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = { showSignOutConfirm = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("sign_out_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = financeColors.expense),
                            border = BorderStroke(1.dp, financeColors.expense.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Keluar", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Menu Saldo Awal Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_initial_balance_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = "Saldo Awal",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Saldo Awal Rekening",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = Formatters.formatRupiah(profile?.initialBalance ?: 0L),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = financeColors.income,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = { showInitialBalanceDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("settings_initial_balance_button")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Atur", maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Shortcuts: Target Tabungan, Transaksi Berulang, Multi-Dompet, Kalender & AI
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenWallets,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("settings_wallets_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Dompet ($walletCount)", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onOpenCalendar,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("settings_calendar_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (lockedMonthCount > 0) "Tutup Buku ($lockedMonthCount)" else "Kalender Buku",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenSavingsGoals,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("settings_savings_goals_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Target Tabungan", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onOpenRecurringTransactions,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("settings_recurring_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.Autorenew, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tagihan", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // AI Assistant, WhatsApp & Notifikasi Pintar Settings Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "WhatsApp AI & Notifikasi Pintar",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Nomor WA tujuan & batas saldo menipis",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(onClick = onOpenAiAssistant) {
                            Icon(Icons.Rounded.SmartToy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Buka AI")
                        }
                    }

                    OutlinedTextField(
                        value = waNumberInput,
                        onValueChange = { waNumberInput = it.filter { ch -> ch.isDigit() || ch == '+' }.take(20) },
                        label = { Text("Nomor WhatsApp Tujuan / Pribadi") },
                        placeholder = { Text("Contoh: 6281234567890") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_whatsapp_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    OutlinedTextField(
                        value = thresholdDigits,
                        onValueChange = { thresholdDigits = it.filter { ch -> ch.isDigit() }.take(12) },
                        label = { Text("Batas Peringatan Saldo Menipis (Rp)") },
                        prefix = { Text("Rp ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        supportingText = {
                            val parsed = thresholdDigits.toLongOrNull() ?: 0L
                            Text("Notifikasi muncul jika saldo total <= ${Formatters.formatRupiah(parsed)}")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_low_balance_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSaveWhatsappNumber(waNumberInput) },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Simpan WA", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                val parsed = thresholdDigits.toLongOrNull() ?: ThemePreferences.DEFAULT_LOW_BALANCE_THRESHOLD
                                onSaveLowBalanceThreshold(parsed)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Simpan Batas", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Google Spreadsheet Integration Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.TableChart, contentDescription = null, tint = financeColors.income)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Integrasi Google Spreadsheet",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            val lastSynced = profile?.lastSyncedAt?.takeIf { it.isNotBlank() }
                            if (lastSynced != null) {
                                Text(
                                    text = "Sinkron terakhir: $lastSynced",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = financeColors.income
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = spreadsheetInput,
                        onValueChange = { spreadsheetInput = it },
                        label = { Text("URL atau Spreadsheet ID") },
                        placeholder = { Text("https://docs.google.com/spreadsheets/d/...") },
                        supportingText = {
                            val extracted = Formatters.extractSpreadsheetId(spreadsheetInput)
                            if (extracted.isNotBlank()) {
                                Text("ID terdeteksi: $extracted", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("spreadsheet_id_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    OutlinedTextField(
                        value = sheetNameInput,
                        onValueChange = { sheetNameInput = it },
                        label = { Text("Nama Tab Sheet") },
                        placeholder = { Text("Transaksi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )

                    OutlinedTextField(
                        value = appsScriptInput,
                        onValueChange = { appsScriptInput = it },
                        label = { Text("URL Web App Apps Script") },
                        placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("apps_script_url_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        ) {
                            Text(
                                text = "Sinkronisasi Otomatis Semua Data",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Catat otomatis transaksi, dompet, tabungan, tagihan, transfer, tutup buku & audit log",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoSyncEnabled,
                            onCheckedChange = { autoSyncEnabled = it }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveSpreadsheetConfig(
                                    spreadsheetInput,
                                    sheetNameInput,
                                    appsScriptInput,
                                    autoSyncEnabled
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_sheets_config_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Simpan", maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = {
                                onTestConnection(appsScriptInput, spreadsheetInput, sheetNameInput)
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("test_sheets_connection_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.WifiTethering, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Uji Koneksi", maxLines = 1, softWrap = false)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPushAllToSheets,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("push_backup_sheets_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Backup Semua", maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = onPullFromSheets,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pull_from_sheets_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tarik Data", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Category Management Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Category, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Kategori Transaksi (${categories.size})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Tambah atau ubah kategori sesuai kebutuhan",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                editingCategory = null
                                showCategoryDialog = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("add_category_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tambah", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { showCategoriesManager = !showCategoriesManager },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = if (showCategoriesManager) "Tutup" else "Kelola Daftar",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        if (showCategoriesManager) {
            items(
                items = categories,
                key = { it.id },
                contentType = { "category_row" }
            ) { cat ->
                val badgeColor = CategoryVisuals.parseColor(cat.colorHex)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = CategoryVisuals.iconForKey(cat.iconKey),
                            contentDescription = cat.name,
                            tint = badgeColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cat.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = cat.transactionType.labelId,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (cat.transactionType == TransactionType.INCOME) financeColors.income else financeColors.expense
                            )
                        }
                        IconButton(onClick = {
                            editingCategory = cat
                            showCategoryDialog = true
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Ubah Kategori", modifier = Modifier.size(18.dp))
                        }
                        if (!cat.defaultCategory) {
                            IconButton(onClick = { onDeleteCategory(cat.id, cat.name) }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Hapus Kategori",
                                    tint = financeColors.expense,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Appearance / Theme Mode with scrollable/non-wrapping chips
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Tampilan Aplikasi",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val shortLabel = when (mode) {
                                ThemeMode.SYSTEM -> "Sistem"
                                ThemeMode.LIGHT -> "Terang"
                                ThemeMode.DARK -> "Gelap"
                            }
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(shortLabel, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }
        }

        // Panduan, Template & Deployment
        item {
            Surface(
                onClick = onOpenGuide,
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_guide_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                        contentDescription = null,
                        tint = PureWhite,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Panduan Bot WA, Sheets & Apps Script",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Cara integrasi Bot WhatsApp, salin Apps Script & template kolom",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showCategoryDialog) {
        var catName by remember(editingCategory) { mutableStateOf(editingCategory?.name.orEmpty()) }
        var catType by remember(editingCategory) {
            mutableStateOf(editingCategory?.transactionType ?: TransactionType.EXPENSE)
        }
        var catIcon by remember(editingCategory) { mutableStateOf(editingCategory?.iconKey ?: "category") }
        var catColor by remember(editingCategory) { mutableStateOf(editingCategory?.colorHex ?: "#059669") }

        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text(if (editingCategory == null) "Tambah Kategori Baru" else "Ubah Kategori") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = catName,
                        onValueChange = { catName = it.take(60) },
                        label = { Text("Nama Kategori") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TransactionType.entries.forEach { t ->
                            FilterChip(
                                selected = catType == t,
                                onClick = { catType = t },
                                label = { Text(t.labelId) }
                            )
                        }
                    }
                    Text("Pilih Ikon", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CategoryVisuals.iconOptions.take(10).forEach { (key, icon) ->
                            FilterChip(
                                selected = catIcon == key,
                                onClick = { catIcon = key },
                                label = {
                                    Icon(icon, contentDescription = key, modifier = Modifier.size(16.dp))
                                }
                            )
                        }
                    }
                    Text("Pilih Warna", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CategoryVisuals.colorHexOptions.take(8).forEach { hex ->
                            val c = CategoryVisuals.parseColor(hex)
                            Surface(
                                onClick = { catColor = hex },
                                shape = CircleShape,
                                color = c,
                                border = if (catColor == hex) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
                                modifier = Modifier.size(30.dp)
                            ) {}
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = catName.trim().isNotEmpty(),
                    onClick = {
                        onSaveCategory(editingCategory?.id, catName.trim(), catType, catIcon, catColor)
                        showCategoryDialog = false
                    }
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCategoryDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Keluar dari Akun?") },
            text = { Text("Anda harus masuk kembali dengan Google untuk mengakses data keuangan Anda.") },
            confirmButton = {
                TextButton(onClick = {
                    showSignOutConfirm = false
                    onSignOut()
                }) {
                    Text("Keluar", color = financeColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showEditProfileDialog) {
        var usernameInput by remember(profile?.username) { mutableStateOf(profile?.username.orEmpty()) }
        var displayNameInput by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Ubah Profil & Username") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = { usernameInput = it.replace(" ", "").take(40) },
                        label = { Text("Username") },
                        prefix = { Text("@") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_username_input"),
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = displayNameInput,
                        onValueChange = { displayNameInput = it.take(100) },
                        label = { Text("Nama Tampilan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = usernameInput.trim().removePrefix("@").isNotEmpty(),
                    onClick = {
                        onUpdateUserProfile(usernameInput, displayNameInput)
                        showEditProfileDialog = false
                    }
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showInitialBalanceDialog) {
        InitialBalanceDialog(
            currentInitialBalance = profile?.initialBalance ?: 0L,
            onDismiss = { showInitialBalanceDialog = false },
            onSave = { amount ->
                showInitialBalanceDialog = false
                onUpdateInitialBalance(amount)
            }
        )
    }
}
