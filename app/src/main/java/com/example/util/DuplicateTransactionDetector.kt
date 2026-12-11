package com.example.util

import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionType

data class DuplicateMatchResult(
    val existingTransaction: FinancialTransaction,
    val reason: String
)

object DuplicateTransactionDetector {

    fun findPotentialDuplicates(
        dateEpochMillis: Long,
        type: TransactionType,
        amount: Long,
        categoryId: String,
        description: String,
        existingTransactions: List<FinancialTransaction>,
        ignoreTransactionId: String? = null
    ): List<DuplicateMatchResult> {
        if (amount <= 0L) return emptyList()
        val dayStart = Formatters.startOfDayMillis(dateEpochMillis)
        val dayEnd = Formatters.endOfDayMillis(dateEpochMillis)
        val normDesc = normalizeText(description)
        val descTokens = normDesc.split(' ').filter { it.length >= 2 }.toSet()

        return existingTransactions.mapNotNull { existing ->
            if (!ignoreTransactionId.isNullOrBlank() && existing.id == ignoreTransactionId) {
                return@mapNotNull null
            }
            if (existing.transactionType != type || existing.amount != amount) {
                return@mapNotNull null
            }
            if (existing.dateEpochMillis !in dayStart..dayEnd) {
                return@mapNotNull null
            }
            val existingDesc = normalizeText(existing.description)
            val exactDescMatch = normDesc.isNotEmpty() && existingDesc == normDesc
            val sameCategory = categoryId.isNotBlank() && existing.categoryId == categoryId
            val existingTokens = existingDesc.split(' ').filter { it.length >= 2 }.toSet()
            val tokenOverlap = if (descTokens.isNotEmpty() && existingTokens.isNotEmpty()) {
                val intersect = descTokens.intersect(existingTokens).size
                intersect.toFloat() / maxOf(descTokens.size, existingTokens.size).toFloat()
            } else {
                0f
            }

            when {
                exactDescMatch -> DuplicateMatchResult(
                    existingTransaction = existing,
                    reason = "Tanggal, jenis, nominal, dan keterangan persis sama"
                )
                sameCategory -> DuplicateMatchResult(
                    existingTransaction = existing,
                    reason = "Tanggal, kategori, dan nominal (${Formatters.formatRupiah(amount)}) sama"
                )
                tokenOverlap >= 0.6f -> DuplicateMatchResult(
                    existingTransaction = existing,
                    reason = "Kemiripan keterangan dan nominal sama di tanggal yang sama"
                )
                else -> null
            }
        }
    }

    private fun normalizeText(input: String): String {
        return input.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
