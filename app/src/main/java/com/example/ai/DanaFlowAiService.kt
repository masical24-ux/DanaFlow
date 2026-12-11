package com.example.ai

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.core.graphics.scale
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.Wallet
import com.example.util.Formatters
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

private const val TAG = "DanaFlowAiService"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class AiInputSource(val labelId: String) {
    WHATSAPP("Pesan WhatsApp"),
    VOICE("Input Suara"),
    RECEIPT_PHOTO("Scan Foto Nota")
}

data class AiChatTurn(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isError: Boolean = false
)

data class FinancialContextSnapshot(
    val userName: String,
    val totalBalance: Long,
    val initialBalance: Long,
    val todayIncome: Long,
    val todayExpense: Long,
    val weekPeriodLabel: String,
    val weekIncome: Long,
    val weekExpense: Long,
    val monthPeriodLabel: String,
    val monthIncome: Long,
    val monthExpense: Long,
    val monthNet: Long,
    val prevMonthPeriodLabel: String,
    val prevMonthIncome: Long,
    val prevMonthExpense: Long,
    val prevMonthNet: Long,
    val topExpenseCategoryName: String?,
    val topExpenseCategoryAmount: Long,
    val topExpensePrevMonthAmount: Long,
    val topExpenseChangePercent: Int?,
    val categoryExpenseBreakdown: List<Pair<String, Long>>,
    val walletBalances: List<Pair<String, Long>>,
    val dueBillsSummary: List<String>,
    val savingsSummary: List<String>,
    val recentTransactionsSummary: List<String>
) {
    fun toOfficialPromptBlock(): String {
        val sb = StringBuilder()
        sb.appendLine("=== DATA KEUANGAN RESMI BACKEND DANAFLOW (SUMBER KEBENARAN TUNGGAL) ===")
        sb.appendLine("Nama pengguna: ${userName.ifBlank { "Pengguna" }}")
        sb.appendLine("Total saldo saat ini: ${Formatters.formatRupiah(totalBalance)} (Saldo awal tercatat: ${Formatters.formatRupiah(initialBalance)})")
        sb.appendLine("Hari ini -> Pemasukan: ${Formatters.formatRupiah(todayIncome)}, Pengeluaran: ${Formatters.formatRupiah(todayExpense)}, Selisih: ${Formatters.formatRupiahSigned(todayIncome - todayExpense, todayIncome >= todayExpense)}")
        sb.appendLine("Minggu ini ($weekPeriodLabel) -> Pemasukan: ${Formatters.formatRupiah(weekIncome)}, Pengeluaran: ${Formatters.formatRupiah(weekExpense)}, Selisih: ${Formatters.formatRupiahSigned(weekIncome - weekExpense, weekIncome >= weekExpense)}")
        sb.appendLine("Bulan ini ($monthPeriodLabel) -> Pemasukan: ${Formatters.formatRupiah(monthIncome)}, Pengeluaran: ${Formatters.formatRupiah(monthExpense)}, Keuntungan/Selisih bersih: ${Formatters.formatRupiahSigned(monthNet, monthNet >= 0L)}")
        sb.appendLine("Bulan sebelumnya ($prevMonthPeriodLabel) -> Pemasukan: ${Formatters.formatRupiah(prevMonthIncome)}, Pengeluaran: ${Formatters.formatRupiah(prevMonthExpense)}, Selisih bersih: ${Formatters.formatRupiahSigned(prevMonthNet, prevMonthNet >= 0L)}")

        val monthNetDelta = monthNet - prevMonthNet
        val conditionStatus = when {
            monthIncome == 0L && monthExpense == 0L && prevMonthIncome == 0L && prevMonthExpense == 0L -> "Belum ada data cukup"
            monthNet > prevMonthNet -> "MEMBAIK sebesar ${Formatters.formatRupiah(monthNetDelta)} dibanding bulan lalu"
            monthNet < prevMonthNet -> "MENURUN sebesar ${Formatters.formatRupiah(kotlin.math.abs(monthNetDelta))} dibanding bulan lalu"
            else -> "STABIL dibanding bulan lalu"
        }
        sb.appendLine("Evaluasi kondisi keuangan bulan ini vs bulan lalu: $conditionStatus")

        if (topExpenseCategoryName != null) {
            val changeInfo = when {
                topExpenseChangePercent != null && topExpenseChangePercent > 0 ->
                    "meningkat $topExpenseChangePercent% dibanding bulan lalu (${Formatters.formatRupiah(topExpensePrevMonthAmount)})"
                topExpenseChangePercent != null && topExpenseChangePercent < 0 ->
                    "menurun ${kotlin.math.abs(topExpenseChangePercent)}% dibanding bulan lalu (${Formatters.formatRupiah(topExpensePrevMonthAmount)})"
                topExpenseChangePercent == 0 ->
                    "sama dengan bulan lalu (${Formatters.formatRupiah(topExpensePrevMonthAmount)})"
                else -> "belum ada pengeluaran di kategori ini bulan lalu"
            }
            sb.appendLine("Kategori pengeluaran terbesar bulan ini: $topExpenseCategoryName sebesar ${Formatters.formatRupiah(topExpenseCategoryAmount)} ($changeInfo)")
        } else {
            sb.appendLine("Kategori pengeluaran terbesar bulan ini: belum ada pengeluaran bulan ini")
        }

        if (categoryExpenseBreakdown.isNotEmpty()) {
            sb.appendLine("Rincian pengeluaran bulan ini per kategori:")
            categoryExpenseBreakdown.forEach { (name, amt) ->
                sb.appendLine("- $name: ${Formatters.formatRupiah(amt)}")
            }
        }
        if (walletBalances.isNotEmpty()) {
            sb.appendLine("Saldo masing-masing dompet:")
            walletBalances.forEach { (wName, wBal) ->
                sb.appendLine("- $wName: ${Formatters.formatRupiah(wBal)}")
            }
        }
        if (dueBillsSummary.isNotEmpty()) {
            sb.appendLine("Tagihan / transaksi berulang mendekati jatuh tempo:")
            dueBillsSummary.forEach { sb.appendLine("- $it") }
        }
        if (savingsSummary.isNotEmpty()) {
            sb.appendLine("Ringkasan target tabungan:")
            savingsSummary.forEach { sb.appendLine("- $it") }
        }
        if (recentTransactionsSummary.isNotEmpty()) {
            sb.appendLine("Transaksi terbaru:")
            recentTransactionsSummary.forEach { sb.appendLine("- $it") }
        }
        sb.appendLine("=== AKHIR DATA RESMI ===")
        return sb.toString()
    }
}

data class ParsedTransactionDraft(
    val source: AiInputSource,
    val rawInputSummary: String,
    val type: TransactionType,
    val amount: Long,
    val dateEpochMillis: Long,
    val merchantOrSource: String,
    val description: String,
    val suggestedCategoryId: String,
    val suggestedCategoryName: String,
    val paymentMethod: String,
    val suggestedWalletId: String?,
    val suggestedWalletName: String?,
    val notes: String?,
    val confidenceNote: String
)

class DanaFlowAiService {

    private val assistantSystemInstruction: Content by lazy {
        content {
            text(
                """
                Anda adalah DanaFlow AI (Asisten Keuangan Digital resmi aplikasi DanaFlow / MyFinance AI).
                ATURAN MUTLAK:
                1. Gunakan HANYA angka resmi yang tertulis pada blok DATA KEUANGAN RESMI BACKEND DANAFLOW.
                2. DILARANG KERAS menebak, mengira-ngira, menghitung ulang dengan asumsi, atau mengarang angka nominal, persentase, saldo, maupun transaksi yang tidak ada di data resmi.
                3. Jika data untuk pertanyaan belum ada (misal Rp 0 atau kosong), sampaikan apa adanya dengan jujur bahwa catatannya belum ada.
                4. Jawab dalam Bahasa Indonesia yang jelas, profesional, ramah, ringkas, dan siap dibagikan ke WhatsApp (hindari tabel markdown rumit).
                5. Jika relevan dengan pertanyaan, jelaskan angka resmi dengan jelas (contoh: "Berdasarkan catatan bulan ini, pengeluaran terbesar Anda adalah Belanja sebesar Rp 2.500.000. Pengeluaran kategori tersebut meningkat 15% dibandingkan bulan sebelumnya.").
                """.trimIndent()
            )
        }
    }

    private val parsedTransactionSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "type" to Schema.enumeration(
                    values = listOf("INCOME", "EXPENSE"),
                    description = "INCOME untuk pemasukan/uang masuk, EXPENSE untuk pengeluaran/belanja/bayar"
                ),
                "amount" to Schema.integer(
                    description = "Nominal uang dalam Rupiah sebagai bilangan bulat positif (misal 45000). Jika tidak ditemukan isi 0."
                ),
                "dateIso" to Schema.string(
                    description = "Tanggal transaksi format YYYY-MM-DD jika terlihat/disebutkan, atau string kosong jika tidak disebut."
                ),
                "merchantOrSource" to Schema.string(
                    description = "Nama toko, merchant, pelanggan, atau sumber dana"
                ),
                "description" to Schema.string(
                    description = "Keterangan transaksi singkat dan rapi dalam Bahasa Indonesia (maksimal 80 karakter)"
                ),
                "categoryName" to Schema.string(
                    description = "Nama kategori yang paling tepat dari daftar kategori yang tersedia"
                ),
                "paymentMethod" to Schema.enumeration(
                    values = listOf("Cash", "Transfer", "QRIS", "E-Wallet", "Kartu Debit/Kredit", "Lainnya"),
                    description = "Metode pembayaran"
                ),
                "walletName" to Schema.string(
                    description = "Nama dompet yang paling cocok dari daftar dompet yang diberikan"
                ),
                "notes" to Schema.string(
                    description = "Catatan tambahan ringkas (seperti nama toko/item belanja jika dari nota)"
                ),
                "confidenceNote" to Schema.string(
                    description = "Catatan singkat bagi pengguna mengenai hasil pembacaan AI sebelum konfirmasi"
                )
            ),
            optionalProperties = listOf("dateIso", "merchantOrSource", "walletName", "notes")
        )
    }

    private fun createAssistantModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
                maxOutputTokens = 2048
            },
            systemInstruction = assistantSystemInstruction
        )

    private fun createParserModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = parsedTransactionSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    """
                    Anda adalah parser transaksi keuangan Bahasa Indonesia untuk aplikasi DanaFlow.
                    Tugas Anda mengekstrak data transaksi terstruktur dari pesan WhatsApp, dikte suara, atau foto nota belanja.
                    Perhatikan format angka Indonesia seperti '50rb'/'50k' = 50000, '1,5jt'/'1.5 juta' = 1500000, 'Rp 125.000' = 125000.
                    Pilih categoryName dan walletName yang PALING COCOK dari daftar yang disediakan dalam prompt.
                    Jika tanggal tidak disebutkan atau tidak terbaca jelas, kosongkan dateIso.
                    Jangan pernah mengarang nominal yang tidak ada.
                    """.trimIndent()
                )
            }
        )

    private val primaryAssistantModel by lazy {
        createAssistantModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW)
    }

    private val fallbackAssistantModel by lazy {
        createAssistantModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL)
    }

    private val primaryParserModel by lazy {
        createParserModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW)
    }

    private val fallbackParserModel by lazy {
        createParserModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL_NAME) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL_NAME) hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamAssistantReply(
        question: String,
        history: List<AiChatTurn>,
        snapshot: FinancialContextSnapshot
    ): Flow<String> = flow {
        val chatHistory = history
            .filter { !it.isError && it.text.isNotBlank() }
            .takeLast(8)
            .map { turn ->
                content(role = if (turn.isUser) "user" else "model") {
                    text(turn.text)
                }
            }

        val groundedPrompt = buildString {
            appendLine(snapshot.toOfficialPromptBlock())
            appendLine()
            appendLine("Pertanyaan pengguna:")
            appendLine(question.trim())
        }

        val finalAnswer = runWithFallback(
            primary = primaryAssistantModel,
            fallback = fallbackAssistantModel
        ) { model ->
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(groundedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        if (finalAnswer.isBlank()) {
            throw IllegalStateException("Asisten AI tidak mengembalikan jawaban. Silakan coba lagi.")
        }
    }

    suspend fun parseTransactionFromText(
        rawText: String,
        source: AiInputSource,
        categories: List<TransactionCategory>,
        wallets: List<Wallet>
    ): ParsedTransactionDraft {
        val prompt = buildExtractionPrompt(
            sourceDescription = if (source == AiInputSource.WHATSAPP) {
                "Pesan chat WhatsApp berikut:\n\"\"\"\n${rawText.trim()}\n\"\"\""
            } else {
                "Transkrip ucapan suara pengguna berikut:\n\"\"\"\n${rawText.trim()}\n\"\"\""
            },
            categories = categories,
            wallets = wallets
        )

        val jsonText = runWithFallback(
            primary = primaryParserModel,
            fallback = fallbackParserModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI gagal mengekstrak data transaksi.")
        }
        return parseDraftJson(
            jsonString = jsonText,
            source = source,
            rawSummary = rawText.trim().take(180),
            categories = categories,
            wallets = wallets
        )
    }

    suspend fun parseReceiptImage(
        bitmap: Bitmap,
        categories: List<TransactionCategory>,
        wallets: List<Wallet>
    ): ParsedTransactionDraft {
        val scaledBitmap = scaleBitmapForAi(bitmap, maxDim = 1280)
        val promptText = buildExtractionPrompt(
            sourceDescription = "Foto nota / struk belanja terlampir. Baca tanggal transaksi, nama toko/merchant, total nominal akhir yang dibayar, metode pembayaran, dan sarankan kategori transaksi yang sesuai.",
            categories = categories,
            wallets = wallets
        )
        val inputContent = content {
            image(scaledBitmap)
            text(promptText)
        }

        val jsonText = runWithFallback(
            primary = primaryParserModel,
            fallback = fallbackParserModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI gagal membaca gambar nota.")
        }
        return parseDraftJson(
            jsonString = jsonText,
            source = AiInputSource.RECEIPT_PHOTO,
            rawSummary = "Scan Foto Nota",
            categories = categories,
            wallets = wallets
        )
    }

    private fun buildExtractionPrompt(
        sourceDescription: String,
        categories: List<TransactionCategory>,
        wallets: List<Wallet>
    ): String {
        val todayIso = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
        val incCats = categories.filter { it.transactionType == TransactionType.INCOME }.joinToString(", ") { it.name }
        val expCats = categories.filter { it.transactionType == TransactionType.EXPENSE }.joinToString(", ") { it.name }
        val walletNames = wallets.joinToString(", ") { "${it.name} (${it.walletTypeEnum.labelId})" }

        return buildString {
            appendLine("Tanggal hari ini: $todayIso")
            appendLine(sourceDescription)
            appendLine()
            appendLine("Daftar kategori Pemasukan: $incCats")
            appendLine("Daftar kategori Pengeluaran: $expCats")
            appendLine("Daftar dompet pengguna: $walletNames")
            appendLine("Kembalikan JSON sesuai skema. Pastikan categoryName cocok persis dengan salah satu kategori di atas jika memungkinkan.")
        }
    }

    private fun parseDraftJson(
        jsonString: String,
        source: AiInputSource,
        rawSummary: String,
        categories: List<TransactionCategory>,
        wallets: List<Wallet>
    ): ParsedTransactionDraft {
        val json = JSONObject(jsonString)
        val type = TransactionType.fromRaw(json.optString("type", "EXPENSE").uppercase(Locale.US))
        val amount = json.optLong("amount", 0L).coerceIn(0L, 1_000_000_000_000L)
        val rawDate = json.optString("dateIso", "").trim()
        val parsedDateMillis = if (rawDate.isNotEmpty()) {
            Formatters.parseDateIdToEpoch(rawDate) ?: System.currentTimeMillis()
        } else {
            System.currentTimeMillis()
        }
        val merchant = json.optString("merchantOrSource", "").trim()
        val rawDesc = json.optString("description", "").trim()
        val finalDesc = when {
            rawDesc.isNotEmpty() -> rawDesc.take(150)
            merchant.isNotEmpty() -> merchant.take(150)
            else -> if (type == TransactionType.INCOME) "Pemasukan (${source.labelId})" else "Pengeluaran (${source.labelId})"
        }
        val rawCatName = json.optString("categoryName", "").trim()
        val candidates = categories.filter { it.transactionType == type }
        val matchedCategory = candidates.firstOrNull { it.name.equals(rawCatName, ignoreCase = true) }
            ?: candidates.firstOrNull {
                rawCatName.isNotBlank() &&
                    (it.name.contains(rawCatName, ignoreCase = true) || rawCatName.contains(it.name, ignoreCase = true))
            }
            ?: candidates.lastOrNull()
            ?: TransactionCategory(
                id = if (type == TransactionType.INCOME) "inc_lainnya" else "exp_lainnya",
                name = if (type == TransactionType.INCOME) "Pendapatan lainnya" else "Pengeluaran lainnya",
                type = type.name
            )

        val paymentMethod = json.optString("paymentMethod", "Cash").ifBlank { "Cash" }.take(40)
        val rawWalletName = json.optString("walletName", "").trim()
        val matchedWallet = wallets.firstOrNull { it.name.equals(rawWalletName, ignoreCase = true) }
            ?: wallets.firstOrNull {
                rawWalletName.isNotBlank() &&
                    (it.name.contains(rawWalletName, ignoreCase = true) || rawWalletName.contains(it.name, ignoreCase = true))
            }
            ?: defaultWalletForMethod(paymentMethod, wallets)

        val rawNotes = json.optString("notes", "").trim()
        val combinedNotes = buildString {
            if (merchant.isNotEmpty() && !finalDesc.contains(merchant, ignoreCase = true)) {
                append("Toko/Sumber: $merchant")
            }
            if (rawNotes.isNotEmpty()) {
                if (isNotEmpty()) append(" • ")
                append(rawNotes)
            }
        }.trim().take(500).takeIf { it.isNotEmpty() }

        val confidenceNote = json.optString("confidenceNote", "").trim().ifBlank {
            "Periksa nominal, tanggal, kategori, dan dompet sebelum menyimpan."
        }

        return ParsedTransactionDraft(
            source = source,
            rawInputSummary = rawSummary,
            type = type,
            amount = amount,
            dateEpochMillis = parsedDateMillis,
            merchantOrSource = merchant,
            description = finalDesc,
            suggestedCategoryId = matchedCategory.id,
            suggestedCategoryName = matchedCategory.name,
            paymentMethod = paymentMethod,
            suggestedWalletId = matchedWallet?.id,
            suggestedWalletName = matchedWallet?.name,
            notes = combinedNotes,
            confidenceNote = confidenceNote
        )
    }

    private fun defaultWalletForMethod(paymentMethod: String, wallets: List<Wallet>): Wallet? {
        if (wallets.isEmpty()) return null
        val lower = paymentMethod.lowercase()
        val preferredId = when {
            "cash" in lower || "tunai" in lower -> "wallet_cash"
            "qris" in lower || "e-wallet" in lower || "ewallet" in lower -> "wallet_ewallet"
            else -> "wallet_bank"
        }
        return wallets.firstOrNull { it.id == preferredId } ?: wallets.first()
    }

    companion object {
        fun scaleBitmapForAi(bitmap: Bitmap, maxDim: Int = 1024): Bitmap {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= maxDim && h <= maxDim) return bitmap
            val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
            val targetW = (w * scale).toInt().coerceAtLeast(1)
            val targetH = (h * scale).toInt().coerceAtLeast(1)
            return bitmap.scale(targetW, targetH)
        }

        @SuppressLint("ExifInterface")
        suspend fun decodeAndScaleReceiptBitmap(context: Context, uri: Uri): Bitmap =
            withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                var sampleSize = 1
                val maxEdge = maxOf(bounds.outWidth, bounds.outHeight)
                while (maxEdge / sampleSize > 1600) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: throw IllegalStateException("Gagal membaca file gambar nota.")

                val rotation = try {
                    resolver.openInputStream(uri)?.use { stream ->
                        when (android.media.ExifInterface(stream).getAttributeInt(
                            android.media.ExifInterface.TAG_ORIENTATION,
                            android.media.ExifInterface.ORIENTATION_NORMAL
                        )) {
                            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                            else -> 0f
                        }
                    } ?: 0f
                } catch (_: Exception) {
                    0f
                }

                val oriented = if (rotation != 0f) {
                    val matrix = Matrix().apply { postRotate(rotation) }
                    val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    if (rotated !== decoded) decoded.recycle()
                    rotated
                } else {
                    decoded
                }
                val scaled = scaleBitmapForAi(oriented, maxDim = 1024)
                if (scaled !== oriented) oriented.recycle()
                scaled
            }
    }
}
