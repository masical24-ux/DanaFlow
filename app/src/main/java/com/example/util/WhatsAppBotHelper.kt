package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.example.ai.FinancialContextSnapshot
import com.example.ui.SmartAlertsSummary
import java.net.URLEncoder
import java.util.Locale

sealed interface WhatsAppBotCommand {
    data object CheckBalance : WhatsAppBotCommand
    data object CheckProfit : WhatsAppBotCommand
    data object CheckBills : WhatsAppBotCommand
    data object CheckNotifications : WhatsAppBotCommand
    data object FullReport : WhatsAppBotCommand
    data class RecordTransaction(val transactionText: String) : WhatsAppBotCommand
}

object WhatsAppBotHelper {

    fun parseCommand(rawText: String): WhatsAppBotCommand {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return WhatsAppBotCommand.RecordTransaction("")
        val lower = trimmed.lowercase(Locale.ROOT)
        val firstToken = lower.split(Regex("\\s+")).firstOrNull().orEmpty()

        return when {
            firstToken in setOf("/saldo", "!saldo", "saldo", "cek saldo") ||
                lower == "berapa saldo saya" || lower == "saldo terkini" ->
                WhatsAppBotCommand.CheckBalance

            firstToken in setOf("/untung", "!untung", "/laba", "!laba", "untung", "laba") ||
                lower.contains("keuntungan bulan ini") ->
                WhatsAppBotCommand.CheckProfit

            firstToken in setOf("/tagihan", "!tagihan", "tagihan", "cek tagihan") ||
                lower == "daftar tagihan" ->
                WhatsAppBotCommand.CheckBills

            firstToken in setOf("/notif", "!notif", "/notifikasi", "!notifikasi", "notif", "peringatan") ->
                WhatsAppBotCommand.CheckNotifications

            firstToken in setOf("/laporan", "!laporan", "/ringkasan", "!ringkasan", "/status", "!status") ->
                WhatsAppBotCommand.FullReport

            firstToken in setOf("/catat", "!catat", "/input", "!input") -> {
                val payload = trimmed.drop(firstToken.length).trim()
                WhatsAppBotCommand.RecordTransaction(payload)
            }

            else -> WhatsAppBotCommand.RecordTransaction(trimmed)
        }
    }

    fun buildCommandReply(
        command: WhatsAppBotCommand,
        snapshot: FinancialContextSnapshot,
        alerts: SmartAlertsSummary
    ): String {
        return when (command) {
            WhatsAppBotCommand.CheckBalance -> buildBalanceMessage(snapshot, alerts)
            WhatsAppBotCommand.CheckProfit -> buildProfitMessage(snapshot)
            WhatsAppBotCommand.CheckBills -> buildBillsMessage(alerts)
            WhatsAppBotCommand.CheckNotifications -> buildAlertsMessage(snapshot, alerts)
            WhatsAppBotCommand.FullReport -> buildFullWhatsappStatusMessage(snapshot, alerts)
            is WhatsAppBotCommand.RecordTransaction -> ""
        }
    }

    fun buildBalanceMessage(
        snapshot: FinancialContextSnapshot,
        alerts: SmartAlertsSummary
    ): String = buildString {
        appendLine("*Info Saldo Terkini DanaFlow*")
        appendLine("Total Saldo: ${Formatters.formatRupiah(snapshot.totalBalance)}")
        if (snapshot.walletBalances.isNotEmpty()) {
            appendLine()
            appendLine("*Rincian Multi-Dompet:*")
            snapshot.walletBalances.forEach { (name, bal) ->
                appendLine("• $name: ${Formatters.formatRupiah(bal)}")
            }
        }
        if (alerts.isLowBalance) {
            appendLine()
            appendLine("⚠️ Peringatan: Saldo menipis (batas ${Formatters.formatRupiah(alerts.lowBalanceThreshold)}).")
        }
    }.trim()

    fun buildProfitMessage(snapshot: FinancialContextSnapshot): String = buildString {
        appendLine("*Info Keuntungan Bulan Ini (${snapshot.monthPeriodLabel})*")
        appendLine("Pemasukan: ${Formatters.formatRupiah(snapshot.monthIncome)}")
        appendLine("Pengeluaran: ${Formatters.formatRupiah(snapshot.monthExpense)}")
        appendLine(
            "Keuntungan / Selisih: ${
                Formatters.formatRupiahSigned(snapshot.monthNet, snapshot.monthNet >= 0L)
            }"
        )
        snapshot.topExpenseCategoryName?.let { top ->
            appendLine("Pos terbesar: $top (${Formatters.formatRupiah(snapshot.topExpenseCategoryAmount)})")
        }
    }.trim()

    fun buildBillsMessage(alerts: SmartAlertsSummary): String = buildString {
        appendLine("*Notifikasi Tagihan DanaFlow*")
        if (alerts.dueReminders.isEmpty()) {
            appendLine("Tidak ada tagihan jatuh tempo dalam 3 hari ke depan.")
        } else {
            alerts.dueReminders.forEach { bill ->
                val days = Formatters.daysUntil(bill.nextDueEpochMillis)
                val dueInfo = when {
                    days < 0 -> "Terlambat ${-days} hari"
                    days == 0 -> "Jatuh tempo hari ini"
                    else -> "H-$days"
                }
                appendLine("• ${bill.title}: ${Formatters.formatRupiah(bill.amount)} ($dueInfo • ${bill.nextDueFormatted})")
            }
        }
    }.trim()

    fun buildAlertsMessage(
        snapshot: FinancialContextSnapshot,
        alerts: SmartAlertsSummary
    ): String = buildString {
        appendLine("*Notifikasi & Status DanaFlow*")
        appendLine("Saldo Terkini: ${Formatters.formatRupiah(snapshot.totalBalance)}")
        appendLine(
            "Keuntungan ${snapshot.monthPeriodLabel}: ${
                Formatters.formatRupiahSigned(snapshot.monthNet, snapshot.monthNet >= 0L)
            }"
        )
        if (!alerts.hasAnyAlert) {
            appendLine("Kondisi aman: Tidak ada saldo menipis atau tagihan mendesak.")
        } else {
            appendLine()
            if (alerts.isLowBalance) {
                appendLine("⚠️ *Saldo Menipis*: <= ${Formatters.formatRupiah(alerts.lowBalanceThreshold)}")
            }
            if (alerts.negativeWallets.isNotEmpty()) {
                val names = alerts.negativeWallets.joinToString(", ") {
                    "${it.wallet.name} (${Formatters.formatRupiah(it.currentBalance)})"
                }
                appendLine("⚠️ *Dompet Defisit*: $names")
            }
            if (alerts.dueReminders.isNotEmpty()) {
                appendLine("🔔 *Tagihan Jatuh Tempo (${alerts.dueReminders.size}):*")
                alerts.dueReminders.take(5).forEach { bill ->
                    appendLine("• ${bill.title} — ${Formatters.formatRupiah(bill.amount)} (${bill.nextDueFormatted})")
                }
            }
        }
    }.trim()

    fun buildFullWhatsappStatusMessage(
        snapshot: FinancialContextSnapshot,
        alerts: SmartAlertsSummary
    ): String = buildString {
        appendLine("*Laporan Resmi DanaFlow*")
        appendLine("Periode: ${snapshot.monthPeriodLabel}")
        appendLine("Saldo Terkini: ${Formatters.formatRupiah(snapshot.totalBalance)}")
        appendLine("Pemasukan: ${Formatters.formatRupiah(snapshot.monthIncome)}")
        appendLine("Pengeluaran: ${Formatters.formatRupiah(snapshot.monthExpense)}")
        appendLine(
            "Keuntungan/Selisih: ${
                Formatters.formatRupiahSigned(snapshot.monthNet, snapshot.monthNet >= 0L)
            }"
        )
        if (snapshot.walletBalances.isNotEmpty()) {
            appendLine()
            appendLine("*Dompet:*")
            snapshot.walletBalances.forEach { (wName, wBal) ->
                appendLine("• $wName: ${Formatters.formatRupiah(wBal)}")
            }
        }
        snapshot.topExpenseCategoryName?.let { top ->
            appendLine()
            appendLine("Pengeluaran Terbesar: $top (${Formatters.formatRupiah(snapshot.topExpenseCategoryAmount)})")
        }
        if (alerts.hasAnyAlert) {
            appendLine()
            appendLine("*Notifikasi Penting:*")
            if (alerts.isLowBalance) {
                appendLine("⚠️ Saldo menipis (batas ${Formatters.formatRupiah(alerts.lowBalanceThreshold)})")
            }
            if (alerts.negativeWallets.isNotEmpty()) {
                appendLine("⚠️ Dompet defisit: ${alerts.negativeWallets.joinToString(", ") { it.wallet.name }}")
            }
            alerts.dueReminders.take(3).forEach { bill ->
                appendLine("🔔 Tagihan: ${bill.title} ${Formatters.formatRupiah(bill.amount)} (${bill.nextDueFormatted})")
            }
        }
    }.trim()

    fun normalizeWaNumber(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.startsWith("0") -> "62" + digits.drop(1)
            else -> digits
        }
    }

    fun sendToWhatsApp(
        context: Context,
        message: String,
        whatsappNumber: String,
        onNotify: (String, Boolean) -> Unit
    ) {
        val cleanNumber = normalizeWaNumber(whatsappNumber)
        if (cleanNumber.length >= 8) {
            val encoded = URLEncoder.encode(message, "UTF-8")
            val uri = "https://wa.me/$cleanNumber?text=$encoded".toUri()
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                return
            } catch (_: ActivityNotFoundException) {
                // Fall back to WhatsApp share intent below
            }
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage("com.whatsapp")
        }
        try {
            context.startActivity(sendIntent)
        } catch (_: ActivityNotFoundException) {
            try {
                val generic = Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, message)
                    },
                    "Kirim Info Keuangan DanaFlow"
                )
                context.startActivity(generic)
            } catch (_: Exception) {
                onNotify("Tidak dapat membuka aplikasi WhatsApp di perangkat ini.", true)
            }
        }
    }
}
