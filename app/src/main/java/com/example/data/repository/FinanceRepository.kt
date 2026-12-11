package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.DefaultCategories
import com.example.data.model.DefaultWallets
import com.example.data.model.FinancialTransaction
import com.example.data.model.MonthlyClosure
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringTemplateKind
import com.example.data.model.RecurringTransaction
import com.example.data.model.SavingsEntry
import com.example.data.model.SavingsEntryType
import com.example.data.model.SavingsGoal
import com.example.data.model.SyncStatus
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.data.model.WalletTransfer
import com.example.data.model.WalletType
import com.example.data.sheets.BotWaCommandRow
import com.example.data.sheets.GoogleSheetsClient
import com.example.data.sheets.SheetAuditLogEntry
import com.example.data.sheets.WorkspaceSyncSnapshot
import com.example.util.Formatters
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

data class SaveTransactionOutcome(
    val transactionId: String,
    val syncedToSheets: Boolean,
    val offlineQueued: Boolean,
    val message: String
)

class FinanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val sheetsClient: GoogleSheetsClient = GoogleSheetsClient()
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akses profil pengguna tidak cocok." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
                .flowOn(Dispatchers.Default)
        )
    }

    fun observeTransactions(userId: String): Flow<List<FinancialTransaction>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akses transaksi pengguna tidak cocok." }
        val path = "users/$uid/transactions"
        emitAll(
            db.collection("users").document(uid).collection("transactions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FinancialTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.dateEpochMillis }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
                .flowOn(Dispatchers.Default)
        )
    }

    fun observeCategories(userId: String): Flow<List<TransactionCategory>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akses kategori pengguna tidak cocok." }
        val path = "users/$uid/categories"
        emitAll(
            db.collection("users").document(uid).collection("categories")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TransactionCategory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy({ it.type }, { !it.defaultCategory }, { it.name }))
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
                .flowOn(Dispatchers.Default)
        )
    }

    fun observeSavingsGoals(userId: String): Flow<List<SavingsGoal>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akses target tabungan pengguna tidak cocok." }
        val path = "users/$uid/savings_goals"
        emitAll(
            db.collection("users").document(uid).collection("savings_goals")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavingsGoal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.deadlineEpochMillis }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
                .flowOn(Dispatchers.Default)
        )
    }

    fun observeSavingsEntries(userId: String): Flow<List<SavingsEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akses riwayat tabungan pengguna tidak cocok." }
        val path = "users/$uid/savings_entries"
        emitAll(
            db.collection("users").document(uid).collection("savings_entries")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavingsEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.dateEpochMillis }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
                .flowOn(Dispatchers.Default)
        )
    }

    fun observeRecurringTransactions(userId: String): Flow<List<RecurringTransaction>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akses transaksi berulang pengguna tidak cocok." }
        val path = "users/$uid/recurring_transactions"
        emitAll(
            db.collection("users").document(uid).collection("recurring_transactions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RecurringTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.nextDueEpochMillis }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
                .flowOn(Dispatchers.Default)
        )
    }

    fun observeWallets(userId: String): Flow<List<Wallet>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akses dompet pengguna tidak cocok." }
        val path = "users/$uid/wallets"
        emitAll(
            db.collection("users").document(uid).collection("wallets")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Wallet::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy({ !it.defaultWallet }, { it.walletType }, { it.name }))
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
                .flowOn(Dispatchers.Default)
        )
    }

    fun observeWalletTransfers(userId: String): Flow<List<WalletTransfer>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akses transfer dompet pengguna tidak cocok." }
        val path = "users/$uid/wallet_transfers"
        emitAll(
            db.collection("users").document(uid).collection("wallet_transfers")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WalletTransfer::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.dateEpochMillis }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
                .flowOn(Dispatchers.Default)
        )
    }

    fun observeMonthlyClosures(userId: String): Flow<List<MonthlyClosure>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akses tutup buku pengguna tidak cocok." }
        val path = "users/$uid/monthly_closures"
        emitAll(
            db.collection("users").document(uid).collection("monthly_closures")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MonthlyClosure::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.monthKey }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
                .flowOn(Dispatchers.Default)
        )
    }

    suspend fun ensureUserInitialized(
        userId: String,
        displayName: String,
        email: String,
        pendingUsername: String? = null
    ): Result<Unit> {
        val profilePath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "UID tidak sesuai." }
            val userRef = db.collection("users").document(uid)
            val existingProfile = withTimeout(5000L) { userRef.get().await() }
            val derivedUsername = pendingUsername?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }
                ?: email.substringBefore("@").replace(Regex("[^a-zA-Z0-9_.]"), "").take(30)
                    .ifBlank { displayName.lowercase().replace(Regex("[^a-z0-9]"), "").take(24) }
                    .ifBlank { "pengguna" }

            if (!existingProfile.exists()) {
                val newProfile = UserProfile(
                    userId = uid,
                    username = derivedUsername.take(40),
                    displayName = displayName.ifBlank { "Pengguna DanaFlow" },
                    email = email,
                    initialBalance = 0L,
                    sheetName = "Transaksi",
                    autoSyncEnabled = true
                )
                withTimeout(5000L) { userRef.set(newProfile.toCreateMap()).await() }
            } else {
                val currentUsername = existingProfile.getString("username").orEmpty()
                val targetUsername = when {
                    !pendingUsername.isNullOrBlank() -> pendingUsername.trim().removePrefix("@").take(40)
                    currentUsername.isBlank() -> derivedUsername.take(40)
                    else -> null
                }
                if (targetUsername != null && targetUsername != currentUsername) {
                    withTimeout(4000L) {
                        userRef.update(
                            mapOf(
                                "username" to targetUsername,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            val categoriesRef = userRef.collection("categories")
            val existingCats = withTimeout(5000L) { categoriesRef.limit(1).get().await() }
            if (existingCats.isEmpty) {
                val batch = db.batch()
                DefaultCategories.all.forEach { seed ->
                    val docRef = categoriesRef.document(seed.id)
                    val category = TransactionCategory(
                        userId = uid,
                        name = seed.name,
                        type = seed.type.name,
                        iconKey = seed.iconKey,
                        colorHex = seed.colorHex,
                        defaultCategory = true
                    )
                    batch.set(docRef, category.toCreateMap(uid))
                }
                withTimeout(5000L) { batch.commit().await() }
            }

            val walletsRef = userRef.collection("wallets")
            val existingWallets = withTimeout(5000L) { walletsRef.limit(1).get().await() }
            if (existingWallets.isEmpty) {
                val legacyInitial = (existingProfile.getLong("initialBalance") ?: 0L).coerceAtLeast(0L)
                val walletBatch = db.batch()
                DefaultWallets.all.forEach { seed ->
                    val wRef = walletsRef.document(seed.id)
                    val wallet = Wallet(
                        userId = uid,
                        name = seed.name,
                        walletType = seed.walletType.name,
                        initialBalance = if (seed.id == "wallet_cash") legacyInitial else 0L,
                        iconKey = seed.iconKey,
                        colorHex = seed.colorHex,
                        defaultWallet = true
                    )
                    walletBatch.set(wRef, wallet.toCreateMap(uid))
                }
                withTimeout(5000L) { walletBatch.commit().await() }
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, profilePath)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfileInfo(
        userId: String,
        username: String,
        displayName: String
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanUsername = username.trim().removePrefix("@").replace(" ", "").take(40)
            val cleanDisplay = displayName.trim().ifBlank { "Pengguna DanaFlow" }.take(100)
            if (cleanUsername.isEmpty()) {
                return Result.failure(IllegalArgumentException("Username tidak boleh kosong."))
            }
            withTimeout(4000L) {
                db.collection("users").document(uid).update(
                    mapOf(
                        "username" to cleanUsername,
                        "displayName" to cleanDisplay,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateInitialBalance(
        userId: String,
        initialBalance: Long
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            if (initialBalance < 0L || initialBalance > 1_000_000_000_000L) {
                return Result.failure(IllegalArgumentException("Saldo awal harus antara Rp 0 hingga Rp 1.000.000.000.000."))
            }
            val walletsSnap = withTimeout(4000L) {
                db.collection("users").document(uid).collection("wallets").get().await()
            }
            val batch = db.batch()
            if (!walletsSnap.isEmpty) {
                val allWallets = walletsSnap.toObjects(Wallet::class.java)
                val cashWallet = allWallets.firstOrNull { it.id == "wallet_cash" } ?: allWallets.first()
                val otherInitialSum = allWallets.filter { it.id != cashWallet.id }.sumOf { it.initialBalance }
                val newCashInitial = (initialBalance - otherInitialSum).coerceAtLeast(0L)
                val effectiveTotalInitial = otherInitialSum + newCashInitial
                batch.update(
                    db.collection("users").document(uid).collection("wallets").document(cashWallet.id),
                    mapOf(
                        "initialBalance" to newCashInitial,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("users").document(uid),
                    mapOf(
                        "initialBalance" to effectiveTotalInitial,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    db.collection("users").document(uid),
                    mapOf(
                        "initialBalance" to initialBalance,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            withTimeout(4500L) { batch.commit().await() }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveTransaction(
        userId: String,
        transaction: FinancialTransaction,
        isEdit: Boolean,
        profile: UserProfile?
    ): Result<SaveTransactionOutcome> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid != userId) {
            return Result.failure(IllegalStateException("Sesi pengguna berubah."))
        }
        val cleanDesc = transaction.description.trim()
        if (cleanDesc.isEmpty() || cleanDesc.length > 150) {
            return Result.failure(IllegalArgumentException("Keterangan transaksi harus 1–150 karakter."))
        }
        if (transaction.amount <= 0L || transaction.amount > 1_000_000_000_000L) {
            return Result.failure(IllegalArgumentException("Nominal transaksi harus lebih dari Rp 0."))
        }

        val colRef = db.collection("users").document(uid).collection("transactions")
        val docRef = if (isEdit && transaction.id.isNotBlank()) {
            colRef.document(transaction.id)
        } else {
            colRef.document()
        }
        val txId = docRef.id
        val hasAppsScript = profile?.hasAppsScript() == true && profile.autoSyncEnabled
        val initialStatus = if (hasAppsScript) SyncStatus.PENDING.name else SyncStatus.LOCAL_ONLY.name

        val preparedTx = transaction.copy(
            id = txId,
            userId = uid,
            dateFormatted = Formatters.formatDateId(transaction.dateEpochMillis),
            syncStatus = initialStatus
        )

        var offlineQueued = false
        try {
            withTimeout(4000L) {
                if (isEdit) {
                    docRef.update(preparedTx.toUpdateMap()).await()
                } else {
                    docRef.set(preparedTx.toCreateMap(uid)).await()
                }
            }
        } catch (_: TimeoutCancellationException) {
            offlineQueued = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isEdit) OperationType.UPDATE else OperationType.CREATE, docRef.path)
            return Result.failure(e)
        }

        // Attempt automatic Google Sheets sync if Apps Script URL is configured
        if (hasAppsScript) {
            val scriptUrl = profile.appsScriptUrl.orEmpty()
            val sheetName = profile.sheetName?.ifBlank { "Transaksi" } ?: "Transaksi"
            val actor = profile.displayName.ifBlank { profile.email.ifBlank { uid } }
            val audit = SheetAuditLogEntry(
                actor = actor,
                action = if (isEdit) "UBAH_TRANSAKSI" else "TAMBAH_TRANSAKSI",
                targetId = txId,
                description = "${preparedTx.transactionType.labelId} • ${preparedTx.categoryName}: ${preparedTx.description} (${Formatters.formatRupiah(preparedTx.amount)})"
            )
            val syncResult = sheetsClient.pushTransaction(
                appsScriptUrl = scriptUrl,
                spreadsheetId = profile.spreadsheetId,
                sheetName = sheetName,
                tx = preparedTx,
                auditLog = audit
            )
            return if (syncResult.isSuccess) {
                val nowStr = Formatters.formatDateTimeId(System.currentTimeMillis())
                try {
                    withTimeout(3000L) {
                        docRef.update(
                            mapOf(
                                "syncStatus" to SyncStatus.SYNCED.name,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        db.collection("users").document(uid).update(
                            mapOf(
                                "lastSyncedAt" to nowStr,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } catch (_: Exception) {
                    // Best-effort status update
                }
                Result.success(
                    SaveTransactionOutcome(
                        transactionId = txId,
                        syncedToSheets = true,
                        offlineQueued = offlineQueued,
                        message = "Transaksi disimpan & tersinkronisasi ke Google Spreadsheet"
                    )
                )
            } else {
                try {
                    withTimeout(2500L) {
                        docRef.update(
                            mapOf(
                                "syncStatus" to SyncStatus.ERROR.name,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } catch (_: Exception) {
                }
                val errMsg = syncResult.exceptionOrNull()?.localizedMessage ?: "Gagal terhubung"
                Result.success(
                    SaveTransactionOutcome(
                        transactionId = txId,
                        syncedToSheets = false,
                        offlineQueued = true,
                        message = "Tersimpan di aplikasi, namun gagal sinkron ke Google Sheets ($errMsg)"
                    )
                )
            }
        }

        val msg = if (offlineQueued) {
            "Tersimpan di perangkat (offline). Akan otomatis sinkron saat online."
        } else {
            "Transaksi berhasil disimpan ke akun Anda."
        }
        return Result.success(
            SaveTransactionOutcome(
                transactionId = txId,
                syncedToSheets = false,
                offlineQueued = offlineQueued,
                message = msg
            )
        )
    }

    suspend fun deleteTransaction(
        userId: String,
        transactionId: String,
        profile: UserProfile?
    ): Result<String> {
        val docPath = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(transactionId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("transactions").document(transactionId)
            try {
                withTimeout(4000L) { docRef.delete().await() }
            } catch (_: TimeoutCancellationException) {
                // Queued offline delete
            }

            if (profile?.hasAppsScript() == true && profile.autoSyncEnabled) {
                val actor = profile.displayName.ifBlank { profile.email.ifBlank { uid } }
                val res = sheetsClient.deleteTransaction(
                    appsScriptUrl = profile.appsScriptUrl.orEmpty(),
                    spreadsheetId = profile.spreadsheetId,
                    sheetName = profile.sheetName?.ifBlank { "Transaksi" } ?: "Transaksi",
                    txId = transactionId,
                    auditLog = SheetAuditLogEntry(
                        actor = actor,
                        action = "HAPUS_TRANSAKSI",
                        targetId = transactionId,
                        description = "Menghapus transaksi dari DanaFlow"
                    )
                )
                if (res.isSuccess) {
                    Result.success("Transaksi dihapus & diperbarui di Google Spreadsheet")
                } else {
                    Result.success("Transaksi dihapus dari aplikasi (sinkronisasi Sheets tertunda)")
                }
            } else {
                Result.success("Transaksi berhasil dihapus")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCategory(
        userId: String,
        categoryId: String?,
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.length > 60) {
            return Result.failure(IllegalArgumentException("Nama kategori harus 1–60 karakter."))
        }
        val colRef = db.collection("users").document(uid).collection("categories")
        val docRef = if (!categoryId.isNullOrBlank()) colRef.document(categoryId) else colRef.document()
        return try {
            withTimeout(4000L) {
                if (!categoryId.isNullOrBlank()) {
                    docRef.update(
                        mapOf(
                            "name" to cleanName,
                            "type" to type.name,
                            "iconKey" to iconKey.ifBlank { "category" }.take(40),
                            "colorHex" to colorHex.ifBlank { "#10B981" }.take(20),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    val cat = TransactionCategory(
                        userId = uid,
                        name = cleanName,
                        type = type.name,
                        iconKey = iconKey.ifBlank { "category" }.take(40),
                        colorHex = colorHex.ifBlank { "#10B981" }.take(20),
                        defaultCategory = false
                    )
                    docRef.set(cat.toCreateMap(uid)).await()
                }
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (categoryId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(userId: String, categoryId: String): Result<Unit> {
        val docPath = "users/$userId/categories/$categoryId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            withTimeout(4000L) {
                db.collection("users").document(uid).collection("categories").document(categoryId).delete().await()
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSpreadsheetConfig(
        userId: String,
        spreadsheetUrlOrId: String,
        sheetName: String,
        appsScriptUrl: String,
        autoSyncEnabled: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val trimmedInput = spreadsheetUrlOrId.trim()
            val extractedId = Formatters.extractSpreadsheetId(trimmedInput)
            val cleanSheetName = sheetName.trim().ifBlank { "Transaksi" }.take(100)
            val cleanScriptUrl = appsScriptUrl.trim().take(500)

            val updates = mapOf(
                "spreadsheetUrl" to trimmedInput.take(500),
                "spreadsheetId" to extractedId.take(150),
                "sheetName" to cleanSheetName,
                "appsScriptUrl" to cleanScriptUrl,
                "autoSyncEnabled" to autoSyncEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            withTimeout(4000L) {
                db.collection("users").document(uid).update(updates).await()
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun testSpreadsheetConnection(
        appsScriptUrl: String,
        spreadsheetUrlOrId: String,
        sheetName: String
    ): Result<String> {
        val sid = Formatters.extractSpreadsheetId(spreadsheetUrlOrId)
        return sheetsClient.testConnection(
            appsScriptUrl = appsScriptUrl,
            spreadsheetId = sid,
            sheetName = sheetName.ifBlank { "Transaksi" }
        )
    }

    suspend fun syncWorkspaceToSheets(
        profile: UserProfile?,
        snapshot: WorkspaceSyncSnapshot
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val scriptUrl = profile?.appsScriptUrl?.trim().orEmpty()
        if (scriptUrl.isEmpty() || profile?.hasAppsScript() != true) {
            return Result.success(Unit)
        }
        val sheetName = profile.sheetName?.ifBlank { "Transaksi" } ?: "Transaksi"
        val res = sheetsClient.syncWorkspace(
            appsScriptUrl = scriptUrl,
            spreadsheetId = profile.spreadsheetId,
            sheetName = sheetName,
            snapshot = snapshot
        )
        if (res.isSuccess) {
            val nowStr = Formatters.formatDateTimeId(System.currentTimeMillis())
            try {
                withTimeout(3000L) {
                    db.collection("users").document(uid).update(
                        mapOf(
                            "lastSyncedAt" to nowStr,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } catch (_: Exception) {
            }
        }
        return res
    }

    suspend fun pushAllToSheets(
        userId: String,
        transactions: List<FinancialTransaction>,
        profile: UserProfile?,
        workspaceSnapshot: WorkspaceSyncSnapshot? = null
    ): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid != userId) return Result.failure(IllegalStateException("Sesi pengguna berubah."))
        val scriptUrl = profile?.appsScriptUrl?.trim().orEmpty()
        if (scriptUrl.isEmpty()) {
            return Result.failure(IllegalArgumentException("Isi URL Web App Google Apps Script di Pengaturan terlebih dahulu."))
        }
        val sheetName = profile?.sheetName?.ifBlank { "Transaksi" } ?: "Transaksi"
        val fullRes: Result<Int> = if (workspaceSnapshot != null) {
            val syncRes = sheetsClient.syncWorkspace(
                appsScriptUrl = scriptUrl,
                spreadsheetId = profile?.spreadsheetId,
                sheetName = sheetName,
                snapshot = workspaceSnapshot
            )
            if (syncRes.isSuccess) Result.success(transactions.size) else Result.failure(syncRes.exceptionOrNull()!!)
        } else {
            sheetsClient.syncAllTransactions(
                appsScriptUrl = scriptUrl,
                spreadsheetId = profile?.spreadsheetId,
                sheetName = sheetName,
                transactions = transactions
            )
        }
        if (fullRes.isSuccess) {
            val nowStr = Formatters.formatDateTimeId(System.currentTimeMillis())
            try {
                val batch = db.batch()
                val txCol = db.collection("users").document(uid).collection("transactions")
                transactions.filter { it.syncStatus != SyncStatus.SYNCED.name }.forEach { tx ->
                    batch.update(
                        txCol.document(tx.id),
                        mapOf(
                            "syncStatus" to SyncStatus.SYNCED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.update(
                    db.collection("users").document(uid),
                    mapOf(
                        "lastSyncedAt" to nowStr,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                withTimeout(5000L) { batch.commit().await() }
            } catch (_: Exception) {
            }
        }
        return fullRes
    }

    suspend fun pullFromSheets(
        userId: String,
        existingTransactions: List<FinancialTransaction>,
        categories: List<TransactionCategory>,
        profile: UserProfile?
    ): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val sheetName = profile?.sheetName?.ifBlank { "Transaksi" } ?: "Transaksi"
        val fetchRes = sheetsClient.fetchTransactions(
            appsScriptUrl = profile?.appsScriptUrl,
            spreadsheetId = profile?.spreadsheetId,
            sheetName = sheetName
        )
        if (fetchRes.isFailure) {
            return Result.failure(fetchRes.exceptionOrNull()!!)
        }
        val rows = fetchRes.getOrDefault(emptyList())
        if (rows.isEmpty()) return Result.success(0)

        val existingIds = existingTransactions.map { it.id }.toSet()
        val txCol = db.collection("users").document(uid).collection("transactions")
        var importedCount = 0

        try {
            val chunks = rows.chunked(400)
            for (chunk in chunks) {
                val batch = db.batch()
                var opsInBatch = 0
                for (row in chunk) {
                    val safeDocId = row.id.trim().takeIf {
                        it.isNotEmpty() && it.length <= 128 && it.matches(Regex("^[a-zA-Z0-9_\\-]+$"))
                    }
                    if (safeDocId != null && safeDocId in existingIds) {
                        continue
                    }
                    val docRef = if (safeDocId != null) txCol.document(safeDocId) else txCol.document()
                    val epoch = Formatters.parseDateIdToEpoch(row.dateFormatted) ?: System.currentTimeMillis()
                    val matchedCat = categories.firstOrNull {
                        it.name.equals(row.categoryName, ignoreCase = true) && it.type == row.type.name
                    }
                    val tx = FinancialTransaction(
                        userId = uid,
                        dateEpochMillis = epoch,
                        dateFormatted = Formatters.formatDateId(epoch),
                        type = row.type.name,
                        categoryId = matchedCat?.id ?: if (row.type == TransactionType.INCOME) "inc_lainnya" else "exp_lainnya",
                        categoryName = row.categoryName,
                        description = row.description.take(150),
                        amount = row.amount.coerceAtLeast(1L),
                        paymentMethod = row.paymentMethod.take(40),
                        notes = row.notes.takeIf { it.isNotBlank() }?.take(500),
                        syncStatus = SyncStatus.SYNCED.name
                    )
                    batch.set(docRef, tx.toCreateMap(uid))
                    opsInBatch++
                    importedCount++
                }
                if (opsInBatch > 0) {
                    withTimeout(5000L) { batch.commit().await() }
                }
            }
            val nowStr = Formatters.formatDateTimeId(System.currentTimeMillis())
            withTimeout(3000L) {
                db.collection("users").document(uid).update(
                    mapOf(
                        "lastSyncedAt" to nowStr,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            return Result.success(importedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/transactions")
            return Result.failure(e)
        }
    }

    suspend fun fetchPendingBotCommands(profile: UserProfile?): Result<List<BotWaCommandRow>> {
        return sheetsClient.fetchPendingBotCommands(
            appsScriptUrl = profile?.appsScriptUrl,
            spreadsheetId = profile?.spreadsheetId
        )
    }

    suspend fun markBotCommandDone(profile: UserProfile?, commandId: String): Result<Unit> {
        val cleanId = commandId.trim()
        if (cleanId.isEmpty() || profile?.hasAppsScript() != true) {
            return Result.success(Unit)
        }
        return sheetsClient.markBotCommandDone(
            appsScriptUrl = profile.appsScriptUrl.orEmpty(),
            spreadsheetId = profile.spreadsheetId,
            commandId = cleanId
        )
    }

    suspend fun saveSavingsGoal(
        userId: String,
        goalId: String?,
        title: String,
        targetAmount: Long,
        initialCurrentAmount: Long,
        deadlineEpochMillis: Long,
        iconKey: String,
        colorHex: String,
        notes: String?
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid != userId) return Result.failure(IllegalStateException("Sesi pengguna berubah."))
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty() || cleanTitle.length > 80) {
            return Result.failure(IllegalArgumentException("Nama target tabungan harus 1–80 karakter."))
        }
        if (targetAmount <= 0L || targetAmount > 1_000_000_000_000L) {
            return Result.failure(IllegalArgumentException("Nominal target harus lebih dari Rp 0."))
        }
        val safeDeadline = deadlineEpochMillis.coerceAtLeast(System.currentTimeMillis())
        val colRef = db.collection("users").document(uid).collection("savings_goals")
        val docRef = if (!goalId.isNullOrBlank()) colRef.document(goalId) else colRef.document()
        val isEdit = !goalId.isNullOrBlank()
        val goal = SavingsGoal(
            id = docRef.id,
            userId = uid,
            title = cleanTitle,
            targetAmount = targetAmount,
            currentAmount = initialCurrentAmount.coerceAtLeast(0L),
            deadlineEpochMillis = safeDeadline,
            deadlineFormatted = Formatters.formatDateId(safeDeadline),
            iconKey = iconKey.ifBlank { "savings" }.take(40),
            colorHex = colorHex.ifBlank { "#0284C7" }.take(20),
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
        )
        return try {
            withTimeout(4000L) {
                if (isEdit) {
                    docRef.update(goal.toUpdateMap()).await()
                } else {
                    docRef.set(goal.toCreateMap(uid)).await()
                }
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isEdit) OperationType.UPDATE else OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteSavingsGoal(userId: String, goalId: String): Result<Unit> {
        val docPath = "users/$userId/savings_goals/$goalId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            withTimeout(4000L) {
                db.collection("users").document(uid).collection("savings_goals").document(goalId).delete().await()
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordSavingsEntry(
        userId: String,
        goal: SavingsGoal,
        entryType: SavingsEntryType,
        amount: Long,
        dateEpochMillis: Long,
        note: String?
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid != userId) return Result.failure(IllegalStateException("Sesi pengguna berubah."))
        if (amount <= 0L || amount > 1_000_000_000_000L) {
            return Result.failure(IllegalArgumentException("Nominal harus lebih dari Rp 0."))
        }
        if (entryType == SavingsEntryType.WITHDRAWAL && amount > goal.currentAmount) {
            return Result.failure(
                IllegalArgumentException("Nominal penarikan melebihi saldo tabungan (${Formatters.formatRupiah(goal.currentAmount)}).")
            )
        }
        val newCurrent = if (entryType == SavingsEntryType.DEPOSIT) {
            (goal.currentAmount + amount).coerceAtMost(1_000_000_000_000L)
        } else {
            (goal.currentAmount - amount).coerceAtLeast(0L)
        }

        val goalRef = db.collection("users").document(uid).collection("savings_goals").document(goal.id)
        val entryRef = db.collection("users").document(uid).collection("savings_entries").document()
        val entry = SavingsEntry(
            userId = uid,
            goalId = goal.id,
            goalTitle = goal.title.take(80),
            entryType = entryType.name,
            amount = amount,
            dateEpochMillis = dateEpochMillis,
            dateFormatted = Formatters.formatDateId(dateEpochMillis),
            note = note?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
        )
        return try {
            val batch = db.batch()
            batch.update(
                goalRef,
                mapOf(
                    "currentAmount" to newCurrent,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(entryRef, entry.toCreateMap(uid))
            withTimeout(4500L) { batch.commit().await() }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/savings_entries")
            Result.failure(e)
        }
    }

    suspend fun saveRecurringTransaction(
        userId: String,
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
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid != userId) return Result.failure(IllegalStateException("Sesi pengguna berubah."))
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty() || cleanTitle.length > 120) {
            return Result.failure(IllegalArgumentException("Judul jadwal harus 1–120 karakter."))
        }
        if (amount <= 0L || amount > 1_000_000_000_000L) {
            return Result.failure(IllegalArgumentException("Nominal harus lebih dari Rp 0."))
        }

        val colRef = db.collection("users").document(uid).collection("recurring_transactions")
        val docRef = if (!existingId.isNullOrBlank()) colRef.document(existingId) else colRef.document()
        val isEdit = !existingId.isNullOrBlank()
        val rule = RecurringTransaction(
            id = docRef.id,
            userId = uid,
            title = cleanTitle,
            templateKind = templateKind.name,
            type = type.name,
            categoryId = category.id,
            categoryName = category.name,
            amount = amount,
            paymentMethod = paymentMethod.ifBlank { "Transfer" },
            frequency = frequency.name,
            nextDueEpochMillis = nextDueEpochMillis.coerceAtLeast(0L),
            nextDueFormatted = Formatters.formatDateId(nextDueEpochMillis),
            autoCreateEnabled = autoCreateEnabled,
            reminderEnabled = reminderEnabled,
            active = active,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
        )
        return try {
            withTimeout(4000L) {
                if (isEdit) {
                    docRef.update(rule.toUpdateMap()).await()
                } else {
                    docRef.set(rule.toCreateMap(uid)).await()
                }
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isEdit) OperationType.UPDATE else OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleRecurringActive(userId: String, ruleId: String, active: Boolean): Result<Unit> {
        val docPath = "users/$userId/recurring_transactions/$ruleId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            withTimeout(4000L) {
                db.collection("users").document(uid).collection("recurring_transactions").document(ruleId)
                    .update(
                        mapOf(
                            "active" to active,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRecurringTransaction(userId: String, ruleId: String): Result<Unit> {
        val docPath = "users/$userId/recurring_transactions/$ruleId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            withTimeout(4000L) {
                db.collection("users").document(uid).collection("recurring_transactions").document(ruleId)
                    .delete().await()
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun executeRecurringTransaction(
        userId: String,
        rule: RecurringTransaction,
        profile: UserProfile?
    ): Result<SaveTransactionOutcome> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid != userId) return Result.failure(IllegalStateException("Sesi pengguna berubah."))

        val now = System.currentTimeMillis()
        val txDate = if (rule.nextDueEpochMillis <= now) rule.nextDueEpochMillis else now
        val tx = FinancialTransaction(
            userId = uid,
            dateEpochMillis = txDate,
            dateFormatted = Formatters.formatDateId(txDate),
            type = rule.type,
            categoryId = rule.categoryId,
            categoryName = rule.categoryName,
            description = "${rule.title} (Otomatis)".take(150),
            amount = rule.amount,
            paymentMethod = rule.paymentMethod,
            notes = rule.notes?.takeIf { it.isNotBlank() } ?: "Transaksi terjadwal (${rule.frequencyEnum.labelId})"
        )

        val saveOutcome = saveTransaction(
            userId = uid,
            transaction = tx,
            isEdit = false,
            profile = profile
        )
        if (saveOutcome.isFailure) {
            return saveOutcome
        }

        // Advance nextDueEpochMillis cleanly beyond today
        var nextDue = Formatters.advanceRecurringDueMillis(rule.nextDueEpochMillis, rule.frequencyEnum)
        val endToday = Formatters.endOfDayMillis(now)
        var guard = 0
        while (nextDue <= endToday && guard < 12) {
            nextDue = Formatters.advanceRecurringDueMillis(nextDue, rule.frequencyEnum)
            guard++
        }
        val recRef = db.collection("users").document(uid).collection("recurring_transactions").document(rule.id)
        try {
            withTimeout(4000L) {
                recRef.update(
                    mapOf(
                        "nextDueEpochMillis" to nextDue,
                        "nextDueFormatted" to Formatters.formatDateId(nextDue),
                        "lastExecutedEpochMillis" to txDate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (_: Exception) {
            // Best-effort schedule advance
        }
        return saveOutcome
    }

    suspend fun saveWallet(
        userId: String,
        walletId: String?,
        name: String,
        walletType: WalletType,
        initialBalance: Long,
        iconKey: String,
        colorHex: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid != userId) return Result.failure(IllegalStateException("Sesi pengguna berubah."))
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.length > 60) {
            return Result.failure(IllegalArgumentException("Nama dompet harus 1–60 karakter."))
        }
        if (initialBalance < 0L || initialBalance > 1_000_000_000_000L) {
            return Result.failure(IllegalArgumentException("Saldo awal dompet tidak valid."))
        }
        val colRef = db.collection("users").document(uid).collection("wallets")
        val cleanId = walletId?.trim()?.takeIf { it.isNotEmpty() }
        val isEdit = cleanId != null
        val docRef = if (cleanId != null) colRef.document(cleanId) else colRef.document()
        val wallet = Wallet(
            id = docRef.id,
            userId = uid,
            name = cleanName,
            walletType = walletType.name,
            initialBalance = initialBalance,
            iconKey = iconKey.ifBlank { walletType.defaultIconKey }.take(40),
            colorHex = colorHex.ifBlank { walletType.defaultColorHex }.take(20),
            defaultWallet = false
        )
        return try {
            withTimeout(4000L) {
                if (isEdit) {
                    docRef.update(wallet.toUpdateMap()).await()
                } else {
                    docRef.set(wallet.toCreateMap(uid)).await()
                }
            }
            syncTotalInitialBalanceFromWallets(uid)
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isEdit) OperationType.UPDATE else OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteWallet(userId: String, walletId: String): Result<Unit> {
        val docPath = "users/$userId/wallets/$walletId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            withTimeout(4000L) {
                db.collection("users").document(uid).collection("wallets").document(walletId).delete().await()
            }
            syncTotalInitialBalanceFromWallets(uid)
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun syncTotalInitialBalanceFromWallets(uid: String) {
        try {
            val snap = withTimeout(3000L) {
                db.collection("users").document(uid).collection("wallets").get().await()
            }
            val totalInit = snap.toObjects(Wallet::class.java).sumOf { it.initialBalance }
                .coerceIn(0L, 1_000_000_000_000L)
            withTimeout(3000L) {
                db.collection("users").document(uid).update(
                    mapOf(
                        "initialBalance" to totalInit,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (_: Exception) {
            // Best effort sync
        }
    }

    suspend fun createWalletTransfer(
        userId: String,
        fromWallet: Wallet,
        toWallet: Wallet,
        amount: Long,
        dateEpochMillis: Long,
        note: String?
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid != userId) return Result.failure(IllegalStateException("Sesi pengguna berubah."))
        if (fromWallet.id == toWallet.id) {
            return Result.failure(IllegalArgumentException("Dompet asal dan tujuan tidak boleh sama."))
        }
        if (amount <= 0L || amount > 1_000_000_000_000L) {
            return Result.failure(IllegalArgumentException("Nominal transfer harus lebih dari Rp 0."))
        }
        val docRef = db.collection("users").document(uid).collection("wallet_transfers").document()
        val transfer = WalletTransfer(
            id = docRef.id,
            userId = uid,
            fromWalletId = fromWallet.id,
            fromWalletName = fromWallet.name.take(60),
            toWalletId = toWallet.id,
            toWalletName = toWallet.name.take(60),
            amount = amount,
            dateEpochMillis = dateEpochMillis,
            dateFormatted = Formatters.formatDateId(dateEpochMillis),
            note = note?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
        )
        return try {
            withTimeout(4000L) { docRef.set(transfer.toCreateMap(uid)).await() }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteWalletTransfer(userId: String, transferId: String): Result<Unit> {
        val docPath = "users/$userId/wallet_transfers/$transferId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            withTimeout(4000L) {
                db.collection("users").document(uid).collection("wallet_transfers").document(transferId)
                    .delete().await()
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setMonthlyClosureLock(
        userId: String,
        monthKey: String,
        periodLabel: String,
        locked: Boolean,
        totalIncomeSnapshot: Long,
        totalExpenseSnapshot: Long,
        endingBalanceSnapshot: Long,
        closedByName: String,
        note: String?
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid != userId) return Result.failure(IllegalStateException("Sesi pengguna berubah."))
        if (!monthKey.matches(Regex("^[0-9]{4}-[0-9]{2}$"))) {
            return Result.failure(IllegalArgumentException("Format periode bulan tidak valid."))
        }
        val docRef = db.collection("users").document(uid).collection("monthly_closures").document(monthKey)
        val closure = MonthlyClosure(
            id = monthKey,
            userId = uid,
            monthKey = monthKey,
            periodLabel = periodLabel,
            locked = locked,
            totalIncomeSnapshot = totalIncomeSnapshot,
            totalExpenseSnapshot = totalExpenseSnapshot,
            endingBalanceSnapshot = endingBalanceSnapshot,
            closedAtEpochMillis = System.currentTimeMillis(),
            closedByName = closedByName.ifBlank { "Pengguna DanaFlow" },
            note = note?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
        )
        return try {
            val existing = withTimeout(4000L) { docRef.get().await() }
            withTimeout(4000L) {
                if (existing.exists()) {
                    docRef.update(closure.toUpdateMap()).await()
                } else {
                    docRef.set(closure.toCreateMap(uid)).await()
                }
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }
}
