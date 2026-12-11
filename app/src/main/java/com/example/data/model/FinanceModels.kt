package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

enum class TransactionType(val labelId: String) {
    INCOME("Pemasukan"),
    EXPENSE("Pengeluaran");

    companion object {
        fun fromRaw(raw: String?): TransactionType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class SyncStatus(val labelId: String) {
    SYNCED("Tersinkron"),
    PENDING("Menunggu Sync"),
    LOCAL_ONLY("Lokal/Cloud"),
    ERROR("Gagal Sync");

    companion object {
        fun fromRaw(raw: String?): SyncStatus =
            entries.firstOrNull { it.name == raw } ?: LOCAL_ONLY
    }
}

enum class SavingsEntryType(val labelId: String) {
    DEPOSIT("Setoran"),
    WITHDRAWAL("Penarikan");

    companion object {
        fun fromRaw(raw: String?): SavingsEntryType =
            entries.firstOrNull { it.name == raw } ?: DEPOSIT
    }
}

enum class RecurringFrequency(val labelId: String, val shortLabel: String) {
    DAILY("Harian", "Harian"),
    WEEKLY("Mingguan", "Mingguan"),
    MONTHLY("Bulanan", "Bulanan"),
    YEARLY("Tahunan", "Tahunan");

    companion object {
        fun fromRaw(raw: String?): RecurringFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class RecurringTemplateKind(
    val labelId: String,
    val defaultTitle: String,
    val defaultType: TransactionType,
    val defaultCategoryId: String,
    val defaultCategoryName: String,
    val defaultFrequency: RecurringFrequency
) {
    SALARY(
        labelId = "Gaji Bulanan",
        defaultTitle = "Gaji Bulanan",
        defaultType = TransactionType.INCOME,
        defaultCategoryId = "inc_gaji",
        defaultCategoryName = "Gaji",
        defaultFrequency = RecurringFrequency.MONTHLY
    ),
    UTILITY(
        labelId = "Tagihan Listrik & Internet",
        defaultTitle = "Tagihan Listrik & Internet",
        defaultType = TransactionType.EXPENSE,
        defaultCategoryId = "exp_tagihan",
        defaultCategoryName = "Tagihan",
        defaultFrequency = RecurringFrequency.MONTHLY
    ),
    INSTALLMENT(
        labelId = "Cicilan",
        defaultTitle = "Pembayaran Cicilan",
        defaultType = TransactionType.EXPENSE,
        defaultCategoryId = "exp_tagihan",
        defaultCategoryName = "Tagihan",
        defaultFrequency = RecurringFrequency.MONTHLY
    ),
    RENT(
        labelId = "Sewa Tempat",
        defaultTitle = "Sewa Tempat / Kontrakan",
        defaultType = TransactionType.EXPENSE,
        defaultCategoryId = "exp_operasional",
        defaultCategoryName = "Operasional",
        defaultFrequency = RecurringFrequency.MONTHLY
    ),
    OPERATIONAL(
        labelId = "Biaya Operasional Rutin",
        defaultTitle = "Biaya Operasional Rutin",
        defaultType = TransactionType.EXPENSE,
        defaultCategoryId = "exp_operasional",
        defaultCategoryName = "Operasional",
        defaultFrequency = RecurringFrequency.MONTHLY
    ),
    CUSTOM(
        labelId = "Kustom",
        defaultTitle = "",
        defaultType = TransactionType.EXPENSE,
        defaultCategoryId = "exp_lainnya",
        defaultCategoryName = "Pengeluaran lainnya",
        defaultFrequency = RecurringFrequency.MONTHLY
    );

    companion object {
        fun fromRaw(raw: String?): RecurringTemplateKind =
            entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

object PaymentMethods {
    val defaultMethods = listOf(
        "Cash",
        "Transfer",
        "QRIS",
        "E-Wallet",
        "Kartu Debit/Kredit",
        "Lainnya"
    )
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val email: String = "",
    val initialBalance: Long = 0L,
    val spreadsheetUrl: String? = null,
    val spreadsheetId: String? = null,
    val sheetName: String? = "Transaksi",
    val appsScriptUrl: String? = null,
    val autoSyncEnabled: Boolean = true,
    val lastSyncedAt: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    @Exclude
    fun hasAppsScript(): Boolean = !appsScriptUrl.isNullOrBlank()

    @Exclude
    fun hasSpreadsheetId(): Boolean = !spreadsheetId.isNullOrBlank()

    fun toCreateMap(): Map<String, Any> {
        val cleanUsername = username.trim().removePrefix("@").take(40)
        val raw = mutableMapOf<String, Any?>(
            "userId" to userId,
            "username" to cleanUsername,
            "displayName" to displayName.ifBlank { "Pengguna DanaFlow" }.take(100),
            "email" to email.take(150),
            "initialBalance" to initialBalance.coerceAtLeast(0L),
            "spreadsheetUrl" to spreadsheetUrl?.take(500),
            "spreadsheetId" to spreadsheetId?.take(150),
            "sheetName" to sheetName?.ifBlank { "Transaksi" }?.take(100),
            "appsScriptUrl" to appsScriptUrl?.take(500),
            "autoSyncEnabled" to autoSyncEnabled,
            "lastSyncedAt" to lastSyncedAt?.take(60),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class FinancialTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateEpochMillis: Long = 0L,
    val dateFormatted: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val categoryId: String = "",
    val categoryName: String = "",
    val description: String = "",
    val amount: Long = 0L,
    val paymentMethod: String = "Cash",
    val notes: String? = null,
    val sourceIncomeId: String? = null,
    val sourceIncomeLabel: String? = null,
    val syncStatus: String = SyncStatus.LOCAL_ONLY.name,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val transactionType: TransactionType
        get() = TransactionType.fromRaw(type)

    @get:Exclude
    val syncState: SyncStatus
        get() = SyncStatus.fromRaw(syncStatus)

    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val cleanSourceId = sourceIncomeId?.trim()?.takeIf { it.isNotEmpty() }?.take(128)
        val cleanSourceLabel = if (cleanSourceId != null) {
            sourceIncomeLabel?.trim()?.takeIf { it.isNotEmpty() }?.take(180)
        } else {
            null
        }
        val raw = mutableMapOf<String, Any?>(
            "userId" to ownerUid,
            "dateEpochMillis" to dateEpochMillis,
            "dateFormatted" to dateFormatted.take(20),
            "type" to TransactionType.fromRaw(type).name,
            "categoryId" to categoryId.ifBlank { "cat_other" }.take(128),
            "categoryName" to categoryName.ifBlank { "Lainnya" }.take(60),
            "description" to description.trim().take(150),
            "amount" to amount.coerceAtLeast(1L),
            "paymentMethod" to paymentMethod.ifBlank { "Cash" }.take(40),
            "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
            "sourceIncomeId" to cleanSourceId,
            "sourceIncomeLabel" to cleanSourceLabel,
            "syncStatus" to SyncStatus.fromRaw(syncStatus).name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    fun toUpdateMap(): Map<String, Any> {
        val cleanSourceId = sourceIncomeId?.trim()?.take(128).orEmpty()
        val cleanSourceLabel = if (cleanSourceId.isNotEmpty()) {
            sourceIncomeLabel?.trim()?.take(180).orEmpty()
        } else {
            ""
        }
        val raw = mutableMapOf<String, Any?>(
            "dateEpochMillis" to dateEpochMillis,
            "dateFormatted" to dateFormatted.take(20),
            "type" to TransactionType.fromRaw(type).name,
            "categoryId" to categoryId.ifBlank { "cat_other" }.take(128),
            "categoryName" to categoryName.ifBlank { "Lainnya" }.take(60),
            "description" to description.trim().take(150),
            "amount" to amount.coerceAtLeast(1L),
            "paymentMethod" to paymentMethod.ifBlank { "Cash" }.take(40),
            "notes" to (notes?.trim()?.take(500) ?: ""),
            "sourceIncomeId" to cleanSourceId,
            "sourceIncomeLabel" to cleanSourceLabel,
            "syncStatus" to SyncStatus.fromRaw(syncStatus).name,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class TransactionCategory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val iconKey: String = "category",
    val colorHex: String = "#10B981",
    val defaultCategory: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val transactionType: TransactionType
        get() = TransactionType.fromRaw(type)

    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "name" to name.trim().take(60),
        "type" to TransactionType.fromRaw(type).name,
        "iconKey" to iconKey.ifBlank { "category" }.take(40),
        "colorHex" to colorHex.ifBlank { "#10B981" }.take(20),
        "defaultCategory" to defaultCategory,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class SavingsGoal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val targetAmount: Long = 0L,
    val currentAmount: Long = 0L,
    val deadlineEpochMillis: Long = 0L,
    val deadlineFormatted: String = "",
    val iconKey: String = "savings",
    val colorHex: String = "#0284C7",
    val notes: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val progressFraction: Float
        get() = if (targetAmount > 0L) {
            (currentAmount.toDouble() / targetAmount.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }

    @get:Exclude
    val progressPercent: Int
        get() = if (targetAmount > 0L) {
            ((currentAmount.toDouble() / targetAmount.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else {
            0
        }

    @get:Exclude
    val remainingToTarget: Long
        get() = (targetAmount - currentAmount).coerceAtLeast(0L)

    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to ownerUid,
            "title" to title.trim().take(80),
            "targetAmount" to targetAmount.coerceAtLeast(1L),
            "currentAmount" to currentAmount.coerceAtLeast(0L),
            "deadlineEpochMillis" to deadlineEpochMillis.coerceAtLeast(1L),
            "deadlineFormatted" to deadlineFormatted.take(20),
            "iconKey" to iconKey.ifBlank { "savings" }.take(40),
            "colorHex" to colorHex.ifBlank { "#0284C7" }.take(20),
            "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "title" to title.trim().take(80),
        "targetAmount" to targetAmount.coerceAtLeast(1L),
        "currentAmount" to currentAmount.coerceAtLeast(0L),
        "deadlineEpochMillis" to deadlineEpochMillis.coerceAtLeast(1L),
        "deadlineFormatted" to deadlineFormatted.take(20),
        "iconKey" to iconKey.ifBlank { "savings" }.take(40),
        "colorHex" to colorHex.ifBlank { "#0284C7" }.take(20),
        "notes" to (notes?.trim()?.take(300) ?: ""),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class SavingsEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val goalId: String = "",
    val goalTitle: String = "",
    val entryType: String = SavingsEntryType.DEPOSIT.name,
    val amount: Long = 0L,
    val dateEpochMillis: Long = 0L,
    val dateFormatted: String = "",
    val note: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val entryTypeEnum: SavingsEntryType
        get() = SavingsEntryType.fromRaw(entryType)

    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to ownerUid,
            "goalId" to goalId.trim().take(128),
            "goalTitle" to goalTitle.trim().take(80),
            "entryType" to SavingsEntryType.fromRaw(entryType).name,
            "amount" to amount.coerceAtLeast(1L),
            "dateEpochMillis" to dateEpochMillis.coerceAtLeast(0L),
            "dateFormatted" to dateFormatted.take(20),
            "note" to note?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class RecurringTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val templateKind: String = RecurringTemplateKind.CUSTOM.name,
    val type: String = TransactionType.EXPENSE.name,
    val categoryId: String = "",
    val categoryName: String = "",
    val amount: Long = 0L,
    val paymentMethod: String = "Transfer",
    val frequency: String = RecurringFrequency.MONTHLY.name,
    val nextDueEpochMillis: Long = 0L,
    val nextDueFormatted: String = "",
    val autoCreateEnabled: Boolean = true,
    val reminderEnabled: Boolean = true,
    val active: Boolean = true,
    val lastExecutedEpochMillis: Long? = null,
    val notes: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val transactionType: TransactionType
        get() = TransactionType.fromRaw(type)

    @get:Exclude
    val templateKindEnum: RecurringTemplateKind
        get() = RecurringTemplateKind.fromRaw(templateKind)

    @get:Exclude
    val frequencyEnum: RecurringFrequency
        get() = RecurringFrequency.fromRaw(frequency)

    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to ownerUid,
            "title" to title.trim().take(120),
            "templateKind" to RecurringTemplateKind.fromRaw(templateKind).name,
            "type" to TransactionType.fromRaw(type).name,
            "categoryId" to categoryId.ifBlank { "exp_lainnya" }.take(128),
            "categoryName" to categoryName.ifBlank { "Lainnya" }.take(60),
            "amount" to amount.coerceAtLeast(1L),
            "paymentMethod" to paymentMethod.ifBlank { "Transfer" }.take(40),
            "frequency" to RecurringFrequency.fromRaw(frequency).name,
            "nextDueEpochMillis" to nextDueEpochMillis.coerceAtLeast(0L),
            "nextDueFormatted" to nextDueFormatted.take(20),
            "autoCreateEnabled" to autoCreateEnabled,
            "reminderEnabled" to reminderEnabled,
            "active" to active,
            "lastExecutedEpochMillis" to lastExecutedEpochMillis?.coerceAtLeast(0L),
            "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    fun toUpdateMap(): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "title" to title.trim().take(120),
            "templateKind" to RecurringTemplateKind.fromRaw(templateKind).name,
            "type" to TransactionType.fromRaw(type).name,
            "categoryId" to categoryId.ifBlank { "exp_lainnya" }.take(128),
            "categoryName" to categoryName.ifBlank { "Lainnya" }.take(60),
            "amount" to amount.coerceAtLeast(1L),
            "paymentMethod" to paymentMethod.ifBlank { "Transfer" }.take(40),
            "frequency" to RecurringFrequency.fromRaw(frequency).name,
            "nextDueEpochMillis" to nextDueEpochMillis.coerceAtLeast(0L),
            "nextDueFormatted" to nextDueFormatted.take(20),
            "autoCreateEnabled" to autoCreateEnabled,
            "reminderEnabled" to reminderEnabled,
            "active" to active,
            "lastExecutedEpochMillis" to lastExecutedEpochMillis?.coerceAtLeast(0L),
            "notes" to (notes?.trim()?.take(300) ?: ""),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

object DefaultCategories {
    data class SeedCategory(
        val id: String,
        val name: String,
        val type: TransactionType,
        val iconKey: String,
        val colorHex: String
    )

    val all: List<SeedCategory> = listOf(
        // Pemasukan
        SeedCategory("inc_penjualan", "Penjualan", TransactionType.INCOME, "storefront", "#059669"),
        SeedCategory("inc_gaji", "Gaji", TransactionType.INCOME, "payments", "#10B981"),
        SeedCategory("inc_usaha", "Pendapatan usaha", TransactionType.INCOME, "business", "#0D9488"),
        SeedCategory("inc_piutang", "Piutang diterima", TransactionType.INCOME, "receipt", "#0284C7"),
        SeedCategory("inc_lainnya", "Pendapatan lainnya", TransactionType.INCOME, "add_card", "#16A34A"),
        // Pengeluaran
        SeedCategory("exp_belanja", "Belanja", TransactionType.EXPENSE, "shopping_bag", "#DC2626"),
        SeedCategory("exp_operasional", "Operasional", TransactionType.EXPENSE, "settings_suggest", "#EA580C"),
        SeedCategory("exp_transportasi", "Transportasi", TransactionType.EXPENSE, "directions_car", "#2563EB"),
        SeedCategory("exp_makan", "Makan dan minum", TransactionType.EXPENSE, "restaurant", "#D97706"),
        SeedCategory("exp_tagihan", "Tagihan", TransactionType.EXPENSE, "receipt_long", "#7C3AED"),
        SeedCategory("exp_pembelian", "Pembelian barang", TransactionType.EXPENSE, "inventory_2", "#DB2777"),
        SeedCategory("exp_gaji_karyawan", "Gaji karyawan", TransactionType.EXPENSE, "groups", "#0F766E"),
        SeedCategory("exp_lainnya", "Pengeluaran lainnya", TransactionType.EXPENSE, "more_horiz", "#64748B")
    )
}
