package com.example.data.sheets

import com.example.data.model.FinancialTransaction
import com.example.data.model.MonthlyClosure
import com.example.data.model.RecurringTransaction
import com.example.data.model.SavingsEntry
import com.example.data.model.SavingsEntryType
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.Wallet
import com.example.data.model.WalletTransfer
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class SheetTransactionRow(
    val id: String,
    val dateFormatted: String,
    val type: TransactionType,
    val categoryName: String,
    val description: String,
    val amount: Long,
    val paymentMethod: String,
    val notes: String
)

data class BotWaCommandRow(
    val id: String,
    val sender: String,
    val command: String,
    val receivedAt: String
)

data class SheetAuditLogEntry(
    val actor: String,
    val action: String,
    val targetId: String,
    val description: String,
    val timestampStr: String = Formatters.formatDateTimeId(System.currentTimeMillis())
)

data class WorkspaceSyncSnapshot(
    val transactions: List<FinancialTransaction>? = null,
    val walletBalances: List<Pair<Wallet, Long>>? = null,
    val savingsGoals: List<SavingsGoal>? = null,
    val savingsEntries: List<SavingsEntry>? = null,
    val recurringRules: List<RecurringTransaction>? = null,
    val walletTransfers: List<WalletTransfer>? = null,
    val monthlyClosures: List<MonthlyClosure>? = null,
    val categories: List<TransactionCategory>? = null,
    val auditLogs: List<SheetAuditLogEntry> = emptyList()
)

class GoogleSheetsClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun validateHttpsUrl(url: String): Boolean {
        val parsed = url.trim().toHttpUrlOrNull() ?: return false
        return parsed.scheme.equals("https", ignoreCase = true)
    }

    suspend fun testConnection(
        appsScriptUrl: String,
        spreadsheetId: String?,
        sheetName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val trimmedUrl = appsScriptUrl.trim()
            if (trimmedUrl.isNotEmpty()) {
                if (!validateHttpsUrl(trimmedUrl)) {
                    return@withContext Result.failure(IllegalArgumentException("URL Apps Script harus menggunakan HTTPS yang valid."))
                }
                val payload = JSONObject().apply {
                    put("action", "ping")
                    put("spreadsheetId", spreadsheetId?.trim().orEmpty())
                    put("sheetName", sheetName.ifBlank { "Transaksi" })
                }
                val request = Request.Builder()
                    .url(trimmedUrl)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    val trimmedBody = bodyStr.trimStart()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(Exception("HTTP ${response.code}: Gagal menghubungi Apps Script."))
                    }
                    if (trimmedBody.startsWith("<")) {
                        return@withContext Result.failure(
                            Exception("Apps Script mengembalikan halaman HTML. Pastikan akses Web App diatur ke 'Siapa saja (Anyone)'.")
                        )
                    }
                    if (!trimmedBody.startsWith("{")) {
                        return@withContext Result.failure(Exception("Respon Apps Script bukan JSON yang valid."))
                    }
                    val json = JSONObject(trimmedBody)
                    if (json.optString("status") == "ok") {
                        val title = json.optString("spreadsheetTitle", "Google Spreadsheet")
                        val count = json.optInt("rowCount", 0)
                        return@withContext Result.success("Terhubung ke \"$title\" ($count baris data)")
                    }
                    return@withContext Result.failure(Exception(json.optString("message", "Respon Apps Script tidak valid")))
                }
            }

            // Fallback: read-only check using public Google Visualization CSV endpoint if spreadsheetId provided
            val sid = spreadsheetId?.trim().orEmpty()
            if (sid.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Masukkan URL Apps Script atau Spreadsheet ID terlebih dahulu."))
            }
            val csvUrl = "https://docs.google.com/spreadsheets/d/$sid/gviz/tq?tqx=out:csv&sheet=${java.net.URLEncoder.encode(sheetName.ifBlank { "Transaksi" }, "UTF-8")}"
            val req = Request.Builder().url(csvUrl).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(Exception("Spreadsheet tidak dapat diakses (HTTP ${resp.code}). Gunakan Apps Script Web App untuk sinkronisasi penuh."))
                }
                val content = resp.body?.string().orEmpty()
                if (content.trimStart().startsWith("<")) {
                    return@withContext Result.failure(Exception("Spreadsheet bersifat privat. Pasang Apps Script Web App untuk membaca & menulis data."))
                }
                val lineCount = content.lines().count { it.isNotBlank() }.coerceAtLeast(1) - 1
                Result.success("Spreadsheet terbaca (Mode Baca-Saja, $lineCount baris). Tambahkan URL Apps Script untuk tulis otomatis.")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushTransaction(
        appsScriptUrl: String,
        spreadsheetId: String?,
        sheetName: String,
        tx: FinancialTransaction,
        auditLog: SheetAuditLogEntry? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val trimmedUrl = appsScriptUrl.trim()
            if (!validateHttpsUrl(trimmedUrl)) {
                return@withContext Result.failure(IllegalStateException("URL Apps Script belum dikonfigurasi"))
            }
            val txJson = transactionToJson(tx)
            val payload = JSONObject().apply {
                put("action", "upsert")
                put("spreadsheetId", spreadsheetId?.trim().orEmpty())
                put("sheetName", sheetName.ifBlank { "Transaksi" })
                put("transaction", txJson)
                if (auditLog != null) put("auditLog", auditLogToJson(auditLog))
            }
            executePost(trimmedUrl, payload)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(
        appsScriptUrl: String,
        spreadsheetId: String?,
        sheetName: String,
        txId: String,
        auditLog: SheetAuditLogEntry? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val trimmedUrl = appsScriptUrl.trim()
            if (!validateHttpsUrl(trimmedUrl)) {
                return@withContext Result.failure(IllegalStateException("URL Apps Script belum dikonfigurasi"))
            }
            val payload = JSONObject().apply {
                put("action", "delete")
                put("spreadsheetId", spreadsheetId?.trim().orEmpty())
                put("sheetName", sheetName.ifBlank { "Transaksi" })
                put("transactionId", txId)
                if (auditLog != null) put("auditLog", auditLogToJson(auditLog))
            }
            executePost(trimmedUrl, payload)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncAllTransactions(
        appsScriptUrl: String,
        spreadsheetId: String?,
        sheetName: String,
        transactions: List<FinancialTransaction>,
        auditLog: SheetAuditLogEntry? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val trimmedUrl = appsScriptUrl.trim()
            if (!validateHttpsUrl(trimmedUrl)) {
                return@withContext Result.failure(IllegalArgumentException("URL Apps Script Web App tidak valid atau kosong."))
            }
            val arr = JSONArray()
            transactions.forEach { arr.put(transactionToJson(it)) }
            val payload = JSONObject().apply {
                put("action", "syncAll")
                put("spreadsheetId", spreadsheetId?.trim().orEmpty())
                put("sheetName", sheetName.ifBlank { "Transaksi" })
                put("transactions", arr)
                if (auditLog != null) put("auditLog", auditLogToJson(auditLog))
            }
            val res = executePost(trimmedUrl, payload)
            if (res.isSuccess) Result.success(transactions.size) else Result.failure(res.exceptionOrNull()!!)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncWorkspace(
        appsScriptUrl: String,
        spreadsheetId: String?,
        sheetName: String,
        snapshot: WorkspaceSyncSnapshot
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val trimmedUrl = appsScriptUrl.trim()
            if (!validateHttpsUrl(trimmedUrl)) {
                return@withContext Result.failure(IllegalArgumentException("URL Apps Script Web App tidak valid atau kosong."))
            }
            val payload = buildWorkspacePayloadJson(
                spreadsheetId = spreadsheetId,
                sheetName = sheetName,
                snapshot = snapshot
            )
            val res = executePost(trimmedUrl, payload)
            if (res.isFailure) {
                val msg = res.exceptionOrNull()?.message.orEmpty()
                if (msg.contains("Action tidak dikenal", ignoreCase = true) &&
                    msg.contains("syncWorkspace", ignoreCase = true)
                ) {
                    // Fallback: older setup.gs only understands syncAll for Transaksi
                    if (snapshot.transactions != null) {
                        val txRes = syncAllTransactions(
                            appsScriptUrl = trimmedUrl,
                            spreadsheetId = spreadsheetId,
                            sheetName = sheetName,
                            transactions = snapshot.transactions
                        )
                        if (txRes.isSuccess) {
                            return@withContext Result.failure(
                                IllegalStateException(
                                    "Transaksi tersinkron, namun kode Apps Script di Spreadsheet Anda masih versi lama. Salin & deploy ulang skrip terbaru dari menu Panduan agar Dompet, Tabungan, Tagihan, Transfer, Tutup Buku, Kategori & AuditLog ikut tercatat."
                                )
                            )
                        }
                    }
                }
            }
            res
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun buildWorkspacePayloadJson(
        spreadsheetId: String?,
        sheetName: String,
        snapshot: WorkspaceSyncSnapshot
    ): JSONObject = toJsonObject(buildWorkspacePayloadMap(spreadsheetId, sheetName, snapshot))

    internal fun buildWorkspacePayloadMap(
        spreadsheetId: String?,
        sheetName: String,
        snapshot: WorkspaceSyncSnapshot
    ): Map<String, Any> {
        val map = linkedMapOf<String, Any>(
            "action" to "syncWorkspace",
            "spreadsheetId" to spreadsheetId?.trim().orEmpty(),
            "sheetName" to sheetName.ifBlank { "Transaksi" }
        )

        snapshot.transactions?.let { list ->
            map["transactions"] = list.map { transactionToMap(it) }
        }
        snapshot.walletBalances?.let { list ->
            map["wallets"] = list.map { (w, currentBalance) ->
                mapOf(
                    "id" to w.id,
                    "nama" to w.name,
                    "jenis" to w.walletTypeEnum.labelId,
                    "saldoAwal" to w.initialBalance,
                    "saldoSaatIni" to currentBalance,
                    "aktif" to "Ya",
                    "catatan" to if (w.defaultWallet) "Dompet Utama" else "Dompet Tambahan"
                )
            }
        }
        snapshot.savingsGoals?.let { list ->
            map["savingsGoals"] = list.map { g ->
                val statusLabel = if (g.currentAmount >= g.targetAmount && g.targetAmount > 0L) {
                    "Tercapai (100%)"
                } else {
                    "Berjalan (${g.progressPercent}%)"
                }
                mapOf(
                    "id" to g.id,
                    "namaTarget" to g.title,
                    "targetNominal" to g.targetAmount,
                    "terkumpul" to g.currentAmount,
                    "tenggat" to g.deadlineFormatted,
                    "status" to statusLabel,
                    "catatan" to g.notes.orEmpty()
                )
            }
        }
        snapshot.savingsEntries?.let { list ->
            map["savingsEntries"] = list.map { e ->
                mapOf(
                    "id" to e.id,
                    "tanggal" to e.dateFormatted,
                    "targetTabungan" to e.goalTitle,
                    "jenis" to SavingsEntryType.fromRaw(e.entryType).labelId,
                    "nominal" to e.amount,
                    "catatan" to e.note.orEmpty()
                )
            }
        }
        snapshot.recurringRules?.let { list ->
            map["recurringRules"] = list.map { r ->
                mapOf(
                    "id" to r.id,
                    "judul" to r.title,
                    "template" to r.templateKindEnum.labelId,
                    "jenis" to r.transactionType.labelId,
                    "kategori" to r.categoryName,
                    "nominal" to r.amount,
                    "metode" to r.paymentMethod,
                    "frekuensi" to r.frequencyEnum.labelId,
                    "jatuhTempo" to r.nextDueFormatted,
                    "autoCatat" to if (r.autoCreateEnabled) "Ya" else "Tidak",
                    "aktif" to if (r.active) "Ya" else "Nonaktif",
                    "catatan" to r.notes.orEmpty()
                )
            }
        }
        snapshot.walletTransfers?.let { list ->
            map["walletTransfers"] = list.map { t ->
                mapOf(
                    "id" to t.id,
                    "tanggal" to t.dateFormatted,
                    "dariDompet" to t.fromWalletName,
                    "keDompet" to t.toWalletName,
                    "nominal" to t.amount,
                    "catatan" to t.note.orEmpty()
                )
            }
        }
        snapshot.monthlyClosures?.let { list ->
            map["monthlyClosures"] = list.map { c ->
                mapOf(
                    "periode" to c.monthKey,
                    "labelPeriode" to c.periodLabel,
                    "statusKunci" to if (c.locked) "Terkunci" else "Dibuka",
                    "totalPemasukan" to c.totalIncomeSnapshot,
                    "totalPengeluaran" to c.totalExpenseSnapshot,
                    "saldoAkhir" to c.endingBalanceSnapshot,
                    "ditutupOleh" to c.closedByName,
                    "catatan" to c.note.orEmpty()
                )
            }
        }
        snapshot.categories?.let { list ->
            map["categories"] = list.map { k ->
                mapOf(
                    "id" to k.id,
                    "nama" to k.name,
                    "jenis" to k.transactionType.labelId,
                    "ikon" to k.iconKey,
                    "warna" to k.colorHex,
                    "aktif" to "Ya"
                )
            }
        }
        if (snapshot.auditLogs.isNotEmpty()) {
            map["auditLogs"] = snapshot.auditLogs.map { entry ->
                mapOf(
                    "waktu" to entry.timestampStr,
                    "aktor" to entry.actor,
                    "aksi" to entry.action,
                    "idData" to entry.targetId,
                    "keterangan" to entry.description
                )
            }
        }
        return map
    }

    private fun transactionToMap(tx: FinancialTransaction): Map<String, Any> = mapOf(
        "id" to tx.id,
        "tanggal" to tx.dateFormatted,
        "jenis" to tx.transactionType.labelId,
        "kategori" to tx.categoryName,
        "keterangan" to tx.description,
        "nominal" to tx.amount,
        "metodePembayaran" to tx.paymentMethod,
        "catatan" to tx.notes.orEmpty(),
        "diperbarui" to Formatters.formatDateTimeId(System.currentTimeMillis())
    )

    private fun toJsonObject(map: Map<String, Any>): JSONObject = JSONObject().apply {
        map.forEach { (k, v) ->
            when (v) {
                is Map<*, *> -> {
                    @Suppress("UNCHECKED_CAST")
                    put(k, toJsonObject(v as Map<String, Any>))
                }
                is List<*> -> {
                    val arr = JSONArray()
                    v.forEach { item ->
                        if (item is Map<*, *>) {
                            @Suppress("UNCHECKED_CAST")
                            arr.put(toJsonObject(item as Map<String, Any>))
                        } else {
                            arr.put(item)
                        }
                    }
                    put(k, arr)
                }
                else -> put(k, v)
            }
        }
    }

    suspend fun fetchTransactions(
        appsScriptUrl: String?,
        spreadsheetId: String?,
        sheetName: String
    ): Result<List<SheetTransactionRow>> = withContext(Dispatchers.IO) {
        try {
            val scriptUrl = appsScriptUrl?.trim().orEmpty()
            val sid = spreadsheetId?.trim().orEmpty()
            val targetSheet = sheetName.ifBlank { "Transaksi" }

            if (scriptUrl.isNotEmpty() && validateHttpsUrl(scriptUrl)) {
                val baseHttpUrl = scriptUrl.toHttpUrlOrNull()
                    ?: return@withContext Result.failure(IllegalArgumentException("URL Apps Script tidak valid."))
                val fullUrl = baseHttpUrl.newBuilder()
                    .addQueryParameter("spreadsheetId", sid)
                    .addQueryParameter("sheetName", targetSheet)
                    .build()
                val req = Request.Builder().url(fullUrl).get().build()
                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    val trimmedBody = bodyStr.trimStart()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(Exception("HTTP ${resp.code}: Gagal mengambil data dari Google Sheets."))
                    }
                    if (trimmedBody.startsWith("<")) {
                        return@withContext Result.failure(
                            Exception("Apps Script mengembalikan halaman HTML. Pastikan akses Web App diatur ke 'Siapa saja (Anyone)'.")
                        )
                    }
                    if (!trimmedBody.startsWith("{")) {
                        return@withContext Result.failure(Exception("Respon Google Apps Script tidak valid."))
                    }
                    val json = JSONObject(trimmedBody)
                    if (json.optString("status") != "ok") {
                        return@withContext Result.failure(Exception(json.optString("message", "Gagal membaca sheet.")))
                    }
                    val dataArr = json.optJSONArray("data") ?: JSONArray()
                    val rows = mutableListOf<SheetTransactionRow>()
                    for (i in 0 until dataArr.length()) {
                        val obj = dataArr.optJSONObject(i) ?: continue
                        val jenisRaw = obj.optString("jenis", "Pengeluaran")
                        val type = if (jenisRaw.contains("Masuk", ignoreCase = true) || jenisRaw.equals("INCOME", ignoreCase = true)) {
                            TransactionType.INCOME
                        } else {
                            TransactionType.EXPENSE
                        }
                        val nominal = obj.optLong("nominal", 0L)
                        val desc = obj.optString("keterangan", "").trim()
                        if (nominal <= 0L || desc.isEmpty()) continue
                        rows.add(
                            SheetTransactionRow(
                                id = obj.optString("id", ""),
                                dateFormatted = obj.optString("tanggal", Formatters.formatDateId(System.currentTimeMillis())),
                                type = type,
                                categoryName = obj.optString("kategori", "Lainnya").ifBlank { "Lainnya" },
                                description = desc,
                                amount = nominal,
                                paymentMethod = obj.optString("metodePembayaran", "Cash").ifBlank { "Cash" },
                                notes = obj.optString("catatan", "")
                            )
                        )
                    }
                    return@withContext Result.success(rows)
                }
            }

            if (sid.isNotBlank()) {
                val csvUrl = "https://docs.google.com/spreadsheets/d/$sid/gviz/tq?tqx=out:csv&sheet=${java.net.URLEncoder.encode(targetSheet, "UTF-8")}"
                val req = Request.Builder().url(csvUrl).get().build()
                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful || bodyStr.trimStart().startsWith("<")) {
                        return@withContext Result.failure(Exception("Sheet tidak dapat dibaca. Pastikan URL Apps Script sudah diisi."))
                    }
                    val rows = parseCsvRows(bodyStr)
                    return@withContext Result.success(rows)
                }
            }

            Result.failure(IllegalArgumentException("Harap isi URL Apps Script atau Spreadsheet ID terlebih dahulu."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchPendingBotCommands(
        appsScriptUrl: String?,
        spreadsheetId: String?
    ): Result<List<BotWaCommandRow>> = withContext(Dispatchers.IO) {
        try {
            val scriptUrl = appsScriptUrl?.trim().orEmpty()
            if (!validateHttpsUrl(scriptUrl)) {
                return@withContext Result.failure(
                    IllegalArgumentException("URL Web App Apps Script belum dikonfigurasi di Pengaturan.")
                )
            }
            val baseHttpUrl = scriptUrl.toHttpUrlOrNull()
                ?: return@withContext Result.failure(IllegalArgumentException("URL Apps Script tidak valid."))
            val fullUrl = baseHttpUrl.newBuilder()
                .addQueryParameter("action", "bot_list")
                .addQueryParameter("spreadsheetId", spreadsheetId?.trim().orEmpty())
                .build()
            val req = Request.Builder().url(fullUrl).get().build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                val trimmedBody = bodyStr.trimStart()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${resp.code}: Gagal mengambil antrean Bot WA."))
                }
                if (trimmedBody.startsWith("<")) {
                    return@withContext Result.failure(
                        Exception("Apps Script mengembalikan HTML. Pastikan kode Apps Script terbaru sudah di-deploy ulang.")
                    )
                }
                if (!trimmedBody.startsWith("{")) {
                    return@withContext Result.failure(Exception("Respon Bot WA dari Apps Script tidak valid."))
                }
                val json = JSONObject(trimmedBody)
                if (json.optString("status") != "ok") {
                    return@withContext Result.failure(Exception(json.optString("message", "Gagal membaca antrean Bot WA.")))
                }
                val arr = json.optJSONArray("data") ?: JSONArray()
                val commands = mutableListOf<BotWaCommandRow>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val cmd = obj.optString("command", "").trim()
                    if (cmd.isEmpty()) continue
                    commands.add(
                        BotWaCommandRow(
                            id = obj.optString("id", "bot_$i"),
                            sender = obj.optString("sender", "WhatsApp"),
                            command = cmd,
                            receivedAt = obj.optString("receivedAt", "")
                        )
                    )
                }
                Result.success(commands)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markBotCommandDone(
        appsScriptUrl: String,
        spreadsheetId: String?,
        commandId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val trimmedUrl = appsScriptUrl.trim()
            if (!validateHttpsUrl(trimmedUrl)) {
                return@withContext Result.failure(IllegalStateException("URL Apps Script belum dikonfigurasi"))
            }
            val payload = JSONObject().apply {
                put("action", "bot_mark_done")
                put("spreadsheetId", spreadsheetId?.trim().orEmpty())
                put("commandId", commandId)
            }
            executePost(trimmedUrl, payload)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun parseCsvRows(csv: String): List<SheetTransactionRow> {
        val lines = csv.lines().filter { it.isNotBlank() }
        if (lines.size <= 1) return emptyList()
        val result = mutableListOf<SheetTransactionRow>()
        for (i in 1 until lines.size) {
            val cols = parseCsvLine(lines[i])
            if (cols.size < 6) continue
            val id = cols.getOrNull(0).orEmpty()
            val tanggal = cols.getOrNull(1).orEmpty()
            val jenis = cols.getOrNull(2).orEmpty()
            val kategori = cols.getOrNull(3).orEmpty().ifBlank { "Lainnya" }
            val keterangan = cols.getOrNull(4).orEmpty().trim()
            val nominal = cols.getOrNull(5)?.replace(Regex("[^0-9]"), "")?.toLongOrNull() ?: 0L
            val metode = cols.getOrNull(6).orEmpty().ifBlank { "Cash" }
            val catatan = cols.getOrNull(7).orEmpty()
            if (nominal <= 0L || keterangan.isEmpty()) continue
            val type = if (jenis.contains("Masuk", ignoreCase = true) || jenis.equals("INCOME", ignoreCase = true)) {
                TransactionType.INCOME
            } else {
                TransactionType.EXPENSE
            }
            result.add(
                SheetTransactionRow(
                    id = id,
                    dateFormatted = tanggal,
                    type = type,
                    categoryName = kategori,
                    description = keterangan,
                    amount = nominal,
                    paymentMethod = metode,
                    notes = catatan
                )
            )
        }
        return result
    }

    private fun parseCsvLine(line: String): List<String> {
        val cells = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    cells.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(ch)
            }
            i++
        }
        cells.add(sb.toString())
        return cells
    }

    private fun transactionToJson(tx: FinancialTransaction): JSONObject = JSONObject().apply {
        put("id", tx.id)
        put("tanggal", tx.dateFormatted)
        put("jenis", tx.transactionType.labelId)
        put("kategori", tx.categoryName)
        put("keterangan", tx.description)
        put("nominal", tx.amount)
        put("metodePembayaran", tx.paymentMethod)
        put("catatan", tx.notes.orEmpty())
        put("diperbarui", Formatters.formatDateTimeId(System.currentTimeMillis()))
    }

    private fun auditLogToJson(entry: SheetAuditLogEntry): JSONObject = JSONObject().apply {
        put("waktu", entry.timestampStr)
        put("aktor", entry.actor)
        put("aksi", entry.action)
        put("idData", entry.targetId)
        put("keterangan", entry.description)
    }

    private fun executePost(url: String, payload: JSONObject): Result<Unit> {
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            val trimmedBody = bodyStr.trimStart()
            if (!response.isSuccessful) {
                return Result.failure(Exception("HTTP ${response.code}: Sinkronisasi ke Google Sheets gagal."))
            }
            if (trimmedBody.startsWith("<")) {
                return Result.failure(
                    Exception("Apps Script mengembalikan halaman HTML. Pastikan akses Web App diatur ke 'Siapa saja (Anyone)'.")
                )
            }
            if (trimmedBody.startsWith("{")) {
                val json = JSONObject(trimmedBody)
                if (json.optString("status") == "ok") {
                    return Result.success(Unit)
                }
                return Result.failure(Exception(json.optString("message", "Error dari Google Apps Script")))
            }
            if (trimmedBody.trim().equals("ok", ignoreCase = true)) {
                return Result.success(Unit)
            }
            return Result.failure(Exception("Respon Google Apps Script tidak dikenali atau kosong."))
        }
    }
}
