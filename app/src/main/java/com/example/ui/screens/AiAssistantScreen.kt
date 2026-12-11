package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ai.AiChatTurn
import com.example.ai.AiInputSource
import com.example.ai.FinancialContextSnapshot
import com.example.ai.ParsedTransactionDraft
import com.example.data.model.PaymentMethods
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.Wallet
import com.example.data.sheets.BotWaCommandRow
import com.example.ui.SmartAlertsSummary
import com.example.ui.components.DanaFlowIcons
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.PureWhite
import com.example.util.DuplicateMatchResult
import com.example.util.Formatters
import com.example.util.WhatsAppBotHelper
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private val QUICK_QUESTIONS = listOf(
    "Berapa pengeluaran saya minggu ini?",
    "Kategori apa yang paling boros?",
    "Berapa keuntungan bulan ini?",
    "Apakah kondisi keuangan saya membaik?"
)

private val QUICK_BOT_COMMANDS = listOf(
    "/saldo",
    "/untung",
    "/tagihan",
    "/notif",
    "/laporan",
    "/catat Kopi susu 28rb QRIS"
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantScreen(
    snapshot: FinancialContextSnapshot,
    alerts: SmartAlertsSummary,
    chatMessages: List<AiChatTurn>,
    streamingReply: String?,
    isResponding: Boolean,
    parseBusy: Boolean,
    parseError: String?,
    pendingDraft: ParsedTransactionDraft?,
    lastReceiptUri: Uri?,
    pendingBotCommands: List<BotWaCommandRow>,
    botCommandReply: String?,
    categories: List<TransactionCategory>,
    wallets: List<Wallet>,
    whatsappNumber: String,
    prefillSmartInput: String?,
    initialModeTab: Int = 0,
    isDateLocked: (Long) -> Boolean,
    onConsumePrefillSmartInput: () -> Unit,
    onAskQuestion: (String) -> Unit,
    onClearChat: () -> Unit,
    onProcessWhatsappOrBotCommand: (String, AiInputSource) -> Unit,
    onPullBotWaQueue: () -> Unit,
    onProcessQueuedBotCommand: (BotWaCommandRow) -> Unit,
    onDismissQueuedBotCommand: (BotWaCommandRow) -> Unit,
    onClearBotCommandReply: () -> Unit,
    onParseReceiptUri: (Context, Uri) -> Unit,
    onClearParseError: () -> Unit,
    onDismissDraft: () -> Unit,
    onCheckDuplicates: (Long, TransactionType, Long, String, String) -> List<DuplicateMatchResult>,
    onConfirmSaveDraft: (
        dateEpochMillis: Long,
        type: TransactionType,
        category: TransactionCategory,
        description: String,
        amount: Long,
        paymentMethod: String,
        walletId: String?,
        notes: String?
    ) -> Unit,
    onNotify: (String, Boolean) -> Unit,
    onOpenGuide: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val financeColors = LocalFinanceColors.current
    BackHandler { onBack() }

    var selectedTab by rememberSaveable { mutableIntStateOf(initialModeTab.coerceIn(0, 2)) }
    var chatInput by rememberSaveable { mutableStateOf("") }
    var smartTextInput by rememberSaveable { mutableStateOf("") }
    var smartInputSource by rememberSaveable { mutableStateOf(AiInputSource.WHATSAPP) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(initialModeTab) {
        selectedTab = initialModeTab.coerceIn(0, 2)
    }

    LaunchedEffect(prefillSmartInput) {
        if (!prefillSmartInput.isNullOrBlank()) {
            smartTextInput = prefillSmartInput
            smartInputSource = AiInputSource.WHATSAPP
            selectedTab = 1
            onProcessWhatsappOrBotCommand(prefillSmartInput, AiInputSource.WHATSAPP)
            onConsumePrefillSmartInput()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onParseReceiptUri(context, uri)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            onParseReceiptUri(context, uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = createTempReceiptUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            onNotify("Izin kamera diperlukan untuk memotret nota secara langsung.", true)
        }
    }

    val voiceRecognizerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                smartTextInput = spoken
                smartInputSource = AiInputSource.VOICE
                onProcessWhatsappOrBotCommand(spoken, AiInputSource.VOICE)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ai_assistant_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("ai_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                }
                Column {
                    Text(
                        text = "DanaFlow AI & Bot WA",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Analisis resmi, perintah Bot WA, nota foto & suara",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (selectedTab == 0 && chatMessages.isNotEmpty()) {
                IconButton(onClick = onClearChat) {
                    Icon(DanaFlowIcons.DeleteSweep, contentDescription = "Bersihkan Obrolan")
                }
            }
        }

        // Mode Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                leadingIcon = { Icon(DanaFlowIcons.SmartToy, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Tanya AI & WA", maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("ai_tab_chat")
            )
            FilterChip(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                leadingIcon = { Icon(DanaFlowIcons.Chat, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Bot WA & Suara", maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("ai_tab_whatsapp_voice")
            )
            FilterChip(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                leadingIcon = { Icon(DanaFlowIcons.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Scan Foto Nota", maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("ai_tab_receipt")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        when (selectedTab) {
            0 -> {
                AiChatTabContent(
                    snapshot = snapshot,
                    alerts = alerts,
                    chatMessages = chatMessages,
                    streamingReply = streamingReply,
                    isResponding = isResponding,
                    chatInput = chatInput,
                    whatsappNumber = whatsappNumber,
                    onChatInputChange = { chatInput = it },
                    onSendQuestion = { q ->
                        onAskQuestion(q)
                        chatInput = ""
                    },
                    onShareToWhatsApp = { messageText ->
                        WhatsAppBotHelper.sendToWhatsApp(context, messageText, whatsappNumber, onNotify)
                    }
                )
            }
            1 -> {
                WhatsappAndVoiceInputTab(
                    snapshot = snapshot,
                    alerts = alerts,
                    whatsappNumber = whatsappNumber,
                    smartTextInput = smartTextInput,
                    smartInputSource = smartInputSource,
                    parseBusy = parseBusy,
                    parseError = parseError,
                    pendingBotCommands = pendingBotCommands,
                    botCommandReply = botCommandReply,
                    onTextChange = {
                        smartTextInput = it
                        onClearParseError()
                    },
                    onSourceChange = { smartInputSource = it },
                    onStartVoice = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Ucapkan transaksi, contoh: Beli bensin 50 ribu pakai QRIS")
                        }
                        try {
                            voiceRecognizerLauncher.launch(intent)
                        } catch (_: ActivityNotFoundException) {
                            onNotify("Pengenalan suara tidak tersedia di perangkat ini. Anda tetap dapat mengetik teks transaksi.", true)
                        }
                    },
                    onAnalyzeOrRunCommand = { textToRun, src ->
                        smartTextInput = textToRun
                        smartInputSource = src
                        onProcessWhatsappOrBotCommand(textToRun, src)
                    },
                    onPullBotWaQueue = onPullBotWaQueue,
                    onProcessQueuedCommand = onProcessQueuedBotCommand,
                    onDismissQueuedCommand = onDismissQueuedBotCommand,
                    onClearBotReply = onClearBotCommandReply,
                    onShareToWhatsApp = { message ->
                        WhatsAppBotHelper.sendToWhatsApp(context, message, whatsappNumber, onNotify)
                    },
                    onOpenGuide = onOpenGuide
                )
            }
            else -> {
                ReceiptScanTab(
                    lastReceiptUri = lastReceiptUri,
                    parseBusy = parseBusy,
                    parseError = parseError,
                    onPickFromGallery = {
                        onClearParseError()
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onCaptureCamera = {
                        onClearParseError()
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            val uri = createTempReceiptUri(context)
                            pendingCameraUri = uri
                            cameraLauncher.launch(uri)
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    onRetryScan = {
                        val uri = lastReceiptUri
                        if (uri != null) onParseReceiptUri(context, uri)
                    }
                )
            }
        }
    }

    if (pendingDraft != null) {
        AiTransactionConfirmationDialog(
            draft = pendingDraft,
            categories = categories,
            wallets = wallets,
            isDateLocked = isDateLocked,
            onDismiss = onDismissDraft,
            onCheckDuplicates = onCheckDuplicates,
            onConfirmSave = onConfirmSaveDraft
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiChatTabContent(
    snapshot: FinancialContextSnapshot,
    alerts: SmartAlertsSummary,
    chatMessages: List<AiChatTurn>,
    streamingReply: String?,
    isResponding: Boolean,
    chatInput: String,
    whatsappNumber: String,
    onChatInputChange: (String) -> Unit,
    onSendQuestion: (String) -> Unit,
    onShareToWhatsApp: (String) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val listState = rememberLazyListState()

    val isStreaming = streamingReply != null
    val currentStreamingReply by rememberUpdatedState(streamingReply)
    val currentChatSize by rememberUpdatedState(chatMessages.size)

    LaunchedEffect(chatMessages.size, isStreaming) {
        val targetIndex = (chatMessages.size + if (isStreaming) 1 else 0).coerceAtLeast(0)
        if (targetIndex > 0) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    LaunchedEffect(isStreaming) {
        if (!isStreaming) return@LaunchedEffect
        snapshotFlow { currentStreamingReply?.length ?: 0 }
            .collectLatest { len ->
                if (len > 0) {
                    delay(180L)
                    val targetIndex = (currentChatSize + 1).coerceAtLeast(0)
                    listState.scrollToItem(targetIndex)
                }
            }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Grounding Banner
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    DanaFlowIcons.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Berbasis Data Resmi Anda",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            TextButton(
                                onClick = {
                                    val summaryMsg = WhatsAppBotHelper.buildFullWhatsappStatusMessage(snapshot, alerts)
                                    onShareToWhatsApp(summaryMsg)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("ai_send_summary_wa_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Kirim ke WA", maxLines = 1, softWrap = false)
                            }
                        }

                        Text(
                            text = "Saldo resmi ${Formatters.formatRupiah(snapshot.totalBalance)} • Laba bulan ini ${
                                Formatters.formatRupiahSigned(snapshot.monthNet, snapshot.monthNet >= 0L)
                            }. AI hanya menjelaskan angka aktual tanpa mengarang.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QUICK_QUESTIONS.forEach { q ->
                                Surface(
                                    onClick = { if (!isResponding) onSendQuestion(q) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, financeColors.cardBorder)
                                ) {
                                    Text(
                                        text = q,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (chatMessages.isEmpty() && streamingReply == null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, financeColors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Tanyakan Kondisi Keuangan Anda",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Pilih pertanyaan cepat di atas atau ketik pertanyaan apa pun tentang pemasukan, pengeluaran, perbandingan bulan lalu, atau dompet Anda. Hasil jawaban bisa langsung dikirim ke WhatsApp" +
                                    if (whatsappNumber.isNotBlank()) " ($whatsappNumber)." else ".",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(items = chatMessages, key = { it.id }) { turn ->
                AiChatBubble(
                    turn = turn,
                    onShareWhatsApp = { onShareToWhatsApp("MyFinance AI (DanaFlow)\n\n${turn.text}") }
                )
            }

            if (streamingReply != null) {
                item(key = "streaming_turn") {
                    AiChatBubble(
                        turn = AiChatTurn(
                            id = "streaming",
                            isUser = false,
                            text = streamingReply.ifBlank { "Menyusun analisis dari data resmi..." }
                        ),
                        isStreaming = true,
                        onShareWhatsApp = {}
                    )
                }
            }
        }

        // Bottom Input Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, financeColors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = chatInput,
                    onValueChange = onChatInputChange,
                    placeholder = { Text("Tanya pengeluaran, laba, kategori boros...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_chat_input"),
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp)
                )
                FilledTonalButton(
                    onClick = { onSendQuestion(chatInput) },
                    enabled = chatInput.isNotBlank() && !isResponding,
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("ai_send_question_button"),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    if (isResponding) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim")
                    }
                }
            }
        }
    }
}

@Composable
private fun AiChatBubble(
    turn: AiChatTurn,
    isStreaming: Boolean = false,
    onShareWhatsApp: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val alignEnd = turn.isUser
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (alignEnd) 18.dp else 4.dp,
                bottomEnd = if (alignEnd) 4.dp else 18.dp
            ),
            color = when {
                turn.isError -> MaterialTheme.colorScheme.errorContainer
                turn.isUser -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.surface
            },
            border = if (!turn.isUser && !turn.isError) BorderStroke(1.dp, financeColors.cardBorder) else null,
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (!turn.isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (turn.isError) "Kendala AI" else "MyFinance AI",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (turn.isError) MaterialTheme.colorScheme.onErrorContainer else financeColors.income
                        )
                        if (!turn.isError && !isStreaming) {
                            TextButton(
                                onClick = onShareWhatsApp,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Bagikan ke WhatsApp", modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("WhatsApp", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = turn.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        turn.isError -> MaterialTheme.colorScheme.onErrorContainer
                        turn.isUser -> PureWhite
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhatsappAndVoiceInputTab(
    snapshot: FinancialContextSnapshot,
    alerts: SmartAlertsSummary,
    whatsappNumber: String,
    smartTextInput: String,
    smartInputSource: AiInputSource,
    parseBusy: Boolean,
    parseError: String?,
    pendingBotCommands: List<BotWaCommandRow>,
    botCommandReply: String?,
    onTextChange: (String) -> Unit,
    onSourceChange: (AiInputSource) -> Unit,
    onStartVoice: () -> Unit,
    onAnalyzeOrRunCommand: (String, AiInputSource) -> Unit,
    onPullBotWaQueue: () -> Unit,
    onProcessQueuedCommand: (BotWaCommandRow) -> Unit,
    onDismissQueuedCommand: (BotWaCommandRow) -> Unit,
    onClearBotReply: () -> Unit,
    onShareToWhatsApp: (String) -> Unit,
    onOpenGuide: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, financeColors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Perintah Bot WhatsApp & Dikte Suara",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Kirim perintah (/catat, /saldo, /untung, /tagihan, /notif, /laporan) atau bagikan teks & foto nota langsung dari WhatsApp ke DanaFlow untuk disimpan ke aplikasi dan Google Spreadsheet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_BOT_COMMANDS.forEach { cmd ->
                        Surface(
                            onClick = { onAnalyzeOrRunCommand(cmd, AiInputSource.WHATSAPP) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = cmd,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = smartInputSource == AiInputSource.WHATSAPP,
                        onClick = { onSourceChange(AiInputSource.WHATSAPP) },
                        label = { Text("Perintah Bot WA", maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = smartInputSource == AiInputSource.VOICE,
                        onClick = { onSourceChange(AiInputSource.VOICE) },
                        label = { Text("Dikte Suara", maxLines = 1, softWrap = false) }
                    )
                }

                OutlinedTextField(
                    value = smartTextInput,
                    onValueChange = onTextChange,
                    label = { Text("Perintah Bot WA / Transaksi") },
                    placeholder = { Text("Contoh: /catat Makan siang 45rb QRIS atau /saldo") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_smart_text_input"),
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(16.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onStartVoice,
                        enabled = !parseBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("ai_voice_input_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(DanaFlowIcons.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ucapkan", maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = { onAnalyzeOrRunCommand(smartTextInput, smartInputSource) },
                        enabled = !parseBusy && smartTextInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("ai_analyze_text_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (parseBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = PureWhite, strokeWidth = 2.dp)
                        } else {
                            Icon(DanaFlowIcons.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Jalankan AI", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        if (!botCommandReply.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_bot_reply_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Balasan Resmi Bot DanaFlow",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(onClick = onClearBotReply, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Tutup", modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(
                        text = botCommandReply,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Button(
                        onClick = { onShareToWhatsApp(botCommandReply) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kirim Balasan Ini ke WhatsApp")
                    }
                }
            }
        }

        // Antrean Bot WhatsApp -> Aplikasi -> Spreadsheet & Push Status WA
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, financeColors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Sinkronisasi Bot WhatsApp & Notifikasi",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Tarik perintah yang dikirim webhook bot ke tab BotWA di Google Sheets untuk dicatat ke DanaFlow & Spreadsheet, atau kirim info saldo terkini, keuntungan, dan peringatan ke WhatsApp" +
                        if (whatsappNumber.isNotBlank()) " ($whatsappNumber)." else ".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPullBotWaQueue,
                        enabled = !parseBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ai_pull_wa_bot_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tarik Antrean Bot", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = {
                            val msg = WhatsAppBotHelper.buildFullWhatsappStatusMessage(snapshot, alerts)
                            onShareToWhatsApp(msg)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ai_send_full_status_wa_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Kirim Info ke WA", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }

                TextButton(
                    onClick = onOpenGuide,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_open_wa_bot_guide_button")
                ) {
                    Icon(DanaFlowIcons.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Lihat Cara Integrasi Bot WA Gratis", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                if (pendingBotCommands.isNotEmpty()) {
                    pendingBotCommands.forEach { cmd ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${cmd.sender} • ${cmd.receivedAt.ifBlank { "Menunggu" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = cmd.command,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onProcessQueuedCommand(cmd) },
                                        enabled = !parseBusy,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(vertical = 8.dp)
                                    ) {
                                        Text("Proses & Catat")
                                    }
                                    OutlinedButton(
                                        onClick = { onDismissQueuedCommand(cmd) },
                                        enabled = !parseBusy,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text("Abaikan")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (parseError != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = parseError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
private fun ReceiptScanTab(
    lastReceiptUri: Uri?,
    parseBusy: Boolean,
    parseError: String?,
    onPickFromGallery: () -> Unit,
    onCaptureCamera: () -> Unit,
    onRetryScan: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, financeColors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Scan Foto Nota dengan AI",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Ambil foto struk belanja atau pilih dari galeri. AI membaca tanggal, nama toko, nominal total, dan menyarankan kategori untuk Anda konfirmasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onCaptureCamera,
                        enabled = !parseBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("ai_camera_receipt_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(DanaFlowIcons.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Foto Nota", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onPickFromGallery,
                        enabled = !parseBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("ai_gallery_receipt_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(DanaFlowIcons.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Galeri", maxLines = 1, softWrap = false)
                    }
                }

                if (parseBusy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("AI sedang membaca foto nota Anda...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (lastReceiptUri != null) {
                    val context = LocalContext.current
                    val previewRequest = remember(context, lastReceiptUri) {
                        ImageRequest.Builder(context)
                            .data(lastReceiptUri)
                            .size(720)
                            .crossfade(false)
                            .build()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        AsyncImage(
                            model = previewRequest,
                            contentDescription = "Foto Nota Dipindai",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (!parseBusy) {
                        OutlinedButton(
                            onClick = onRetryScan,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(DanaFlowIcons.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Baca Ulang Foto Nota Ini")
                        }
                    }
                }
            }
        }

        if (parseError != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = parseError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AiTransactionConfirmationDialog(
    draft: ParsedTransactionDraft,
    categories: List<TransactionCategory>,
    wallets: List<Wallet>,
    isDateLocked: (Long) -> Boolean,
    onDismiss: () -> Unit,
    onCheckDuplicates: (Long, TransactionType, Long, String, String) -> List<DuplicateMatchResult>,
    onConfirmSave: (
        dateEpochMillis: Long,
        type: TransactionType,
        category: TransactionCategory,
        description: String,
        amount: Long,
        paymentMethod: String,
        walletId: String?,
        notes: String?
    ) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var type by remember(draft) { mutableStateOf(draft.type) }
    var amountText by remember(draft) { mutableStateOf(if (draft.amount > 0L) draft.amount.toString() else "") }
    var dateMillis by remember(draft) { mutableLongStateOf(draft.dateEpochMillis) }
    var selectedCategoryId by remember(draft) { mutableStateOf(draft.suggestedCategoryId) }
    var description by remember(draft) { mutableStateOf(draft.description) }
    var paymentMethod by remember(draft) { mutableStateOf(draft.paymentMethod) }
    var selectedWalletId by remember(draft) { mutableStateOf(draft.suggestedWalletId) }
    var notes by remember(draft) { mutableStateOf(draft.notes.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var duplicateMatches by remember { mutableStateOf<List<DuplicateMatchResult>>(emptyList()) }

    val filteredCategories = remember(categories, type) {
        categories.filter { it.transactionType == type }
    }
    LaunchedEffect(type, filteredCategories) {
        if (filteredCategories.isNotEmpty() && filteredCategories.none { it.id == selectedCategoryId }) {
            selectedCategoryId = filteredCategories.first().id
        }
    }

    val periodLocked = isDateLocked(dateMillis)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text("Konfirmasi Data AI", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    text = "${draft.source.labelId} • Periksa sebelum disimpan",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                ) {
                    Text(
                        text = draft.confidenceNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (periodLocked) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Bulan pada tanggal ini sudah ditutup buku (terkunci).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TransactionType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.labelId) }
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter { ch -> ch.isDigit() }.take(12)
                        validationError = null
                    },
                    label = { Text("Nominal (Rp)") },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tanggal: ${Formatters.formatDateId(dateMillis)}", style = MaterialTheme.typography.bodySmall)
                        Text("Ubah", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = {
                        description = it.take(150)
                        validationError = null
                    },
                    label = { Text("Keterangan / Toko") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Kategori", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    filteredCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(cat.name, maxLines = 1) }
                        )
                    }
                }

                if (wallets.isNotEmpty()) {
                    Text("Dompet", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        wallets.forEach { w ->
                            FilterChip(
                                selected = selectedWalletId == w.id,
                                onClick = { selectedWalletId = w.id },
                                label = { Text(w.name, maxLines = 1) }
                            )
                        }
                    }
                }

                Text("Metode Pembayaran", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PaymentMethods.defaultMethods.forEach { m ->
                        FilterChip(
                            selected = paymentMethod == m,
                            onClick = { paymentMethod = m },
                            label = { Text(m, maxLines = 1) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(500) },
                    label = { Text("Catatan") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (validationError != null) {
                    Text(validationError!!, style = MaterialTheme.typography.labelSmall, color = financeColors.expense)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !periodLocked,
                onClick = {
                    val amt = amountText.toLongOrNull() ?: 0L
                    val chosenCat = filteredCategories.firstOrNull { it.id == selectedCategoryId }
                        ?: filteredCategories.firstOrNull()
                        ?: TransactionCategory(
                            id = if (type == TransactionType.INCOME) "inc_lainnya" else "exp_lainnya",
                            name = if (type == TransactionType.INCOME) "Pendapatan lainnya" else "Pengeluaran lainnya",
                            type = type.name
                        )
                    when {
                        amt <= 0L -> validationError = "Masukkan nominal lebih dari Rp 0."
                        description.trim().isEmpty() -> validationError = "Keterangan wajib diisi."
                        else -> {
                            val dupes = onCheckDuplicates(dateMillis, type, amt, chosenCat.id, description.trim())
                            if (dupes.isNotEmpty()) {
                                duplicateMatches = dupes
                            } else {
                                onConfirmSave(
                                    dateMillis,
                                    type,
                                    chosenCat,
                                    description.trim(),
                                    amt,
                                    paymentMethod,
                                    selectedWalletId,
                                    notes.trim().takeIf { it.isNotEmpty() }
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("ai_confirm_save_button")
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Konfirmasi & Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Batal")
            }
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
                TextButton(onClick = {
                    duplicateMatches = emptyList()
                    val amt = amountText.toLongOrNull() ?: 0L
                    val chosenCat = filteredCategories.firstOrNull { it.id == selectedCategoryId }
                        ?: filteredCategories.firstOrNull()
                        ?: TransactionCategory(
                            id = if (type == TransactionType.INCOME) "inc_lainnya" else "exp_lainnya",
                            name = if (type == TransactionType.INCOME) "Pendapatan lainnya" else "Pengeluaran lainnya",
                            type = type.name
                        )
                    onConfirmSave(
                        dateMillis,
                        type,
                        chosenCat,
                        description.trim(),
                        amt,
                        paymentMethod,
                        selectedWalletId,
                        notes.trim().takeIf { it.isNotEmpty() }
                    )
                }) { Text("Simpan Tetap") }
            },
            dismissButton = {
                TextButton(onClick = { duplicateMatches = emptyList() }) { Text("Periksa Lagi") }
            }
        )
    }
}

private fun createTempReceiptUri(context: Context): Uri {
    val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
    val file = File(dir, "nota_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
