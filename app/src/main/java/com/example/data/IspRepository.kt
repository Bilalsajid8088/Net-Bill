package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

data class ImportBackupStats(
    val clientsCount: Int,
    val billsCount: Int,
    val receiptsCount: Int
)

class IspRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun clientsCol(uid: String) = userDoc(uid).collection("clients")
    private fun billsCol(uid: String) = userDoc(uid).collection("bills")
    private fun receiptsCol(uid: String) = userDoc(uid).collection("receipts")
    private fun authorizedAccountsCol() = db.collection("authorized_accounts")

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        opType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, opType, path)
        }
        throw error
    }

    fun observeProfile(userId: String): Flow<ProviderProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        ProviderProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeClients(userId: String): Flow<List<IspClient>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/clients"
        emitAll(
            clientsCol(uid).snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        IspClient::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.fullName.lowercase() }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeBills(userId: String): Flow<List<MonthlyBill>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/bills"
        emitAll(
            billsCol(uid).snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MonthlyBill::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<MonthlyBill> {
                            when (it.billStatus) {
                                BillStatus.UNPAID -> 0
                                BillStatus.PARTIAL -> 1
                                BillStatus.PAID -> 2
                            }
                        }.thenBy { it.clientName.lowercase() }
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeReceipts(userId: String): Flow<List<PaymentReceipt>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/receipts"
        emitAll(
            receiptsCol(uid).snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PaymentReceipt::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMyAuthorization(email: String): Flow<AuthorizedAccount?> = flow {
        val uid = requireUserId()
        val normalized = email.trim().lowercase()
        require(normalized.isNotBlank()) { "Signed-in email missing." }
        val path = "authorized_accounts/$normalized"
        emitAll(
            authorizedAccountsCol().document(normalized).snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        AuthorizedAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeAllAuthorizedAccounts(): Flow<List<AuthorizedAccount>> = flow {
        val uid = requireUserId()
        check(isAdminEmail(auth.currentUser?.email)) { "Admin access required." }
        val path = "authorized_accounts"
        emitAll(
            authorizedAccountsCol().snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AuthorizedAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.displayName.lowercase() }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun saveAuthorizedAccount(
        email: String,
        displayName: String,
        accessCode: String,
        active: Boolean,
        notes: String,
        isEdit: Boolean
    ): Result<Unit> {
        var path = "authorized_accounts"
        return try {
            val uid = requireUserId()
            check(isAdminEmail(auth.currentUser?.email)) { "Only the admin can manage accounts." }
            val normalizedEmail = email.trim().lowercase()
            require(EMAIL_REGEX.matches(normalizedEmail) && normalizedEmail.length in 3..120) {
                "Enter a valid email address."
            }
            val cleanName = displayName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Account name is required." }
            val cleanCode = accessCode.trim().take(30)
            require(cleanCode.length >= 4) { "Activation passcode must be at least 4 characters." }
            val cleanNotes = notes.trim().take(200)

            val docRef = authorizedAccountsCol().document(normalizedEmail)
            path = docRef.path
            if (isEdit) {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "accessCode" to cleanCode,
                        "active" to active,
                        "notes" to cleanNotes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "email" to normalizedEmail,
                        "displayName" to cleanName,
                        "accessCode" to cleanCode,
                        "active" to active,
                        "notes" to cleanNotes,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isEdit) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleAuthorizedAccountActive(email: String, active: Boolean): Result<Unit> {
        var path = "authorized_accounts"
        return try {
            requireUserId()
            check(isAdminEmail(auth.currentUser?.email)) { "Only the admin can manage accounts." }
            val normalizedEmail = email.trim().lowercase()
            val docRef = authorizedAccountsCol().document(normalizedEmail)
            path = docRef.path
            docRef.update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAuthorizedAccount(email: String): Result<Unit> {
        var path = "authorized_accounts"
        return try {
            requireUserId()
            check(isAdminEmail(auth.currentUser?.email)) { "Only the admin can delete accounts." }
            val normalizedEmail = email.trim().lowercase()
            val docRef = authorizedAccountsCol().document(normalizedEmail)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun ensureProfileInitialized(defaultMonth: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val docRef = userDoc(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "businessName" to "Fly Eagle Net",
                    "supportPhone" to "",
                    "currencySymbol" to "Rs.",
                    "activeBillingMonth" to defaultMonth,
                    "receiptFooterNote" to "Thank you for your timely payment. Keep this receipt for your records.",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else if (snapshot.getString("businessName") == "NetLedger Fiber ISP") {
                docRef.update(
                    mapOf(
                        "businessName" to "Fly Eagle Net",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        businessName: String,
        supportPhone: String,
        currencySymbol: String,
        activeBillingMonth: String,
        receiptFooterNote: String
    ): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val cleanName = businessName.trim().take(80).ifBlank { "Fly Eagle Net" }
            val cleanPhone = supportPhone.trim().take(30)
            val cleanCurrency = currencySymbol.trim().take(10).ifBlank { "Rs." }
            val cleanMonth = activeBillingMonth.trim().take(7)
            val cleanFooter = receiptFooterNote.trim().take(160)

            val docRef = userDoc(uid)
            val exists = docRef.get().await().exists()
            if (!exists) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "businessName" to cleanName,
                        "supportPhone" to cleanPhone,
                        "currencySymbol" to cleanCurrency,
                        "activeBillingMonth" to cleanMonth,
                        "receiptFooterNote" to cleanFooter,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "businessName" to cleanName,
                        "supportPhone" to cleanPhone,
                        "currencySymbol" to cleanCurrency,
                        "activeBillingMonth" to cleanMonth,
                        "receiptFooterNote" to cleanFooter,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addClient(
        fullName: String,
        phone: String,
        address: String,
        connectionId: String,
        packageName: String,
        monthlyFee: Long,
        dueDay: Long,
        status: ClientStatus,
        notes: String,
        activeBillingMonth: String,
        createBillForCurrentMonth: Boolean
    ): Result<Unit> {
        var path = "users/unauthenticated/clients"
        return try {
            val uid = requireUserId()
            val cleanName = fullName.trim().take(80)
            val cleanPackage = packageName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Client name is required" }
            require(cleanPackage.isNotEmpty()) { "Package name is required" }
            require(monthlyFee in 0L..10_000_000L) { "Monthly fee out of range" }
            val safeDueDay = dueDay.coerceIn(1L, 31L)
            val cleanPhone = phone.trim().take(30)
            val cleanAddress = address.trim().take(140)
            val cleanConnId = connectionId.trim().take(40)
            val cleanNotes = notes.trim().take(300)

            val clientRef = clientsCol(uid).document()
            path = clientRef.path
            val batch = db.batch()
            batch.set(
                clientRef,
                mapOf(
                    "userId" to uid,
                    "fullName" to cleanName,
                    "phone" to cleanPhone,
                    "address" to cleanAddress,
                    "connectionId" to cleanConnId,
                    "packageName" to cleanPackage,
                    "monthlyFee" to monthlyFee,
                    "dueDay" to safeDueDay,
                    "status" to status.name,
                    "notes" to cleanNotes,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (createBillForCurrentMonth && status == ClientStatus.ACTIVE) {
                val billId = "${activeBillingMonth}_${clientRef.id}"
                val billRef = billsCol(uid).document(billId)
                batch.set(
                    billRef,
                    mapOf(
                        "userId" to uid,
                        "clientId" to clientRef.id,
                        "clientName" to cleanName,
                        "clientPhone" to cleanPhone,
                        "connectionId" to cleanConnId,
                        "packageName" to cleanPackage,
                        "billingMonth" to activeBillingMonth,
                        "amountDue" to monthlyFee,
                        "amountPaid" to 0L,
                        "status" to BillStatus.UNPAID.name,
                        "receiptNumber" to "",
                        "paymentMethod" to "",
                        "paidDateLabel" to "",
                        "notes" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateClient(
        clientId: String,
        fullName: String,
        phone: String,
        address: String,
        connectionId: String,
        packageName: String,
        monthlyFee: Long,
        dueDay: Long,
        status: ClientStatus,
        notes: String
    ): Result<Unit> {
        var path = "users/unauthenticated/clients/$clientId"
        return try {
            val uid = requireUserId()
            require(clientId.isNotBlank()) { "Client ID is required" }
            val cleanName = fullName.trim().take(80)
            val cleanPackage = packageName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Client name is required" }
            require(cleanPackage.isNotEmpty()) { "Package name is required" }
            require(monthlyFee in 0L..10_000_000L) { "Monthly fee out of range" }

            val clientRef = clientsCol(uid).document(clientId)
            path = clientRef.path
            clientRef.update(
                mapOf(
                    "fullName" to cleanName,
                    "phone" to phone.trim().take(30),
                    "address" to address.trim().take(140),
                    "connectionId" to connectionId.trim().take(40),
                    "packageName" to cleanPackage,
                    "monthlyFee" to monthlyFee,
                    "dueDay" to dueDay.coerceIn(1L, 31L),
                    "status" to status.name,
                    "notes" to notes.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteClient(clientId: String): Result<Unit> {
        var path = "users/unauthenticated/clients/$clientId"
        return try {
            val uid = requireUserId()
            require(clientId.isNotBlank()) { "Client ID is required" }
            val clientRef = clientsCol(uid).document(clientId)
            path = clientRef.path
            clientRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun generateMonthlyBills(
        billingMonth: String,
        activeClients: List<IspClient>,
        existingBills: List<MonthlyBill>
    ): Result<Int> {
        var path = "users/unauthenticated/bills"
        return try {
            val uid = requireUserId()
            path = "users/$uid/bills"
            val existingClientIds = existingBills
                .filter { it.billingMonth == billingMonth }
                .map { it.clientId }
                .toSet()

            val clientsToBill = activeClients.filter {
                it.clientStatus == ClientStatus.ACTIVE && it.id !in existingClientIds
            }
            if (clientsToBill.isEmpty()) return Result.success(0)

            var createdCount = 0
            for (chunk in clientsToBill.chunked(400)) {
                val batch = db.batch()
                for (client in chunk) {
                    val billId = "${billingMonth}_${client.id}"
                    val billRef = billsCol(uid).document(billId)
                    batch.set(
                        billRef,
                        mapOf(
                            "userId" to uid,
                            "clientId" to client.id,
                            "clientName" to client.fullName.take(80),
                            "clientPhone" to client.phone.take(30),
                            "connectionId" to client.connectionId.take(40),
                            "packageName" to client.packageName.take(60),
                            "billingMonth" to billingMonth,
                            "amountDue" to client.monthlyFee.coerceIn(0L, 10_000_000L),
                            "amountPaid" to 0L,
                            "status" to BillStatus.UNPAID.name,
                            "receiptNumber" to "",
                            "paymentMethod" to "",
                            "paidDateLabel" to "",
                            "notes" to "",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    createdCount++
                }
                batch.commit().await()
            }
            Result.success(createdCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUnpaidBillAmount(
        bill: MonthlyBill,
        newAmountDue: Long,
        notes: String
    ): Result<Unit> {
        var path = "users/unauthenticated/bills/${bill.id}"
        return try {
            val uid = requireUserId()
            require(bill.id.isNotBlank()) { "Bill ID missing" }
            require(bill.billStatus == BillStatus.UNPAID) { "Only unpaid bills can be edited" }
            require(newAmountDue in 0L..10_000_000L) { "Amount out of range" }
            val billRef = billsCol(uid).document(bill.id)
            path = billRef.path
            billRef.update(
                mapOf(
                    "amountDue" to newAmountDue,
                    "notes" to notes.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun collectPayment(
        bill: MonthlyBill,
        paymentAmount: Long,
        paymentMethod: String,
        notes: String
    ): Result<PaymentReceipt> {
        var path = "users/unauthenticated/bills/${bill.id}"
        return try {
            val uid = requireUserId()
            require(bill.id.isNotBlank()) { "Bill ID missing" }
            require(bill.billStatus != BillStatus.PAID) { "Bill is already paid in full" }
            val maxCollectable = bill.remainingAmount
            require(paymentAmount in 1L..maxCollectable) {
                "Payment must be between 1 and $maxCollectable"
            }

            val cleanMethod = paymentMethod.trim().take(30).ifBlank { "Cash" }
            val cleanNotes = notes.trim().take(200)
            val newAmountPaid = bill.amountPaid + paymentAmount
            val newStatus = if (newAmountPaid >= bill.amountDue) BillStatus.PAID else BillStatus.PARTIAL
            val remaining = (bill.amountDue - newAmountPaid).coerceAtLeast(0L)
            val dateLabel = BillingFormatter.todayDateLabel()
            val monthCompact = bill.billingMonth.replace("-", "")
            val shortRand = UUID.randomUUID().toString().take(4).uppercase()
            val receiptNumber = "RCP-$monthCompact-$shortRand"

            val billRef = billsCol(uid).document(bill.id)
            val receiptRef = receiptsCol(uid).document()
            path = billRef.path

            val batch = db.batch()
            batch.update(
                billRef,
                mapOf(
                    "amountPaid" to newAmountPaid,
                    "status" to newStatus.name,
                    "receiptNumber" to receiptNumber,
                    "paymentMethod" to cleanMethod,
                    "paidDateLabel" to dateLabel,
                    "notes" to cleanNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                receiptRef,
                mapOf(
                    "userId" to uid,
                    "billId" to bill.id,
                    "clientId" to bill.clientId,
                    "clientName" to bill.clientName.take(80),
                    "clientPhone" to bill.clientPhone.take(30),
                    "connectionId" to bill.connectionId.take(40),
                    "packageName" to bill.packageName.take(60),
                    "billingMonth" to bill.billingMonth,
                    "receiptNumber" to receiptNumber,
                    "amountPaid" to paymentAmount,
                    "billTotal" to bill.amountDue,
                    "remainingBalance" to remaining,
                    "paymentMethod" to cleanMethod,
                    "paidDateLabel" to dateLabel,
                    "notes" to cleanNotes,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                PaymentReceipt(
                    id = receiptRef.id,
                    userId = uid,
                    billId = bill.id,
                    clientId = bill.clientId,
                    clientName = bill.clientName,
                    clientPhone = bill.clientPhone,
                    connectionId = bill.connectionId,
                    packageName = bill.packageName,
                    billingMonth = bill.billingMonth,
                    receiptNumber = receiptNumber,
                    amountPaid = paymentAmount,
                    billTotal = bill.amountDue,
                    remainingBalance = remaining,
                    paymentMethod = cleanMethod,
                    paidDateLabel = dateLabel,
                    notes = cleanNotes
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun resetBillToUnpaid(bill: MonthlyBill): Result<Unit> {
        var path = "users/unauthenticated/bills/${bill.id}"
        return try {
            val uid = requireUserId()
            require(bill.id.isNotBlank()) { "Bill ID missing" }
            if (bill.billStatus == BillStatus.UNPAID) return Result.success(Unit)
            val billRef = billsCol(uid).document(bill.id)
            path = billRef.path
            billRef.update(
                mapOf(
                    "amountPaid" to 0L,
                    "status" to BillStatus.UNPAID.name,
                    "receiptNumber" to "",
                    "paymentMethod" to "",
                    "paidDateLabel" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resetMonthBillsToUnpaid(billsForMonth: List<MonthlyBill>): Result<Int> {
        var path = "users/unauthenticated/bills"
        return try {
            val uid = requireUserId()
            path = "users/$uid/bills"
            val nonUnpaid = billsForMonth.filter { it.billStatus != BillStatus.UNPAID }
            if (nonUnpaid.isEmpty()) return Result.success(0)

            var count = 0
            for (chunk in nonUnpaid.chunked(400)) {
                val batch = db.batch()
                for (bill in chunk) {
                    batch.update(
                        billsCol(uid).document(bill.id),
                        mapOf(
                            "amountPaid" to 0L,
                            "status" to BillStatus.UNPAID.name,
                            "receiptNumber" to "",
                            "paymentMethod" to "",
                            "paidDateLabel" to "",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    count++
                }
                batch.commit().await()
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBill(billId: String): Result<Unit> {
        var path = "users/unauthenticated/bills/$billId"
        return try {
            val uid = requireUserId()
            require(billId.isNotBlank()) { "Bill ID missing" }
            val billRef = billsCol(uid).document(billId)
            path = billRef.path
            billRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReceipt(receiptId: String): Result<Unit> {
        var path = "users/unauthenticated/receipts/$receiptId"
        return try {
            val uid = requireUserId()
            require(receiptId.isNotBlank()) { "Receipt ID missing" }
            val receiptRef = receiptsCol(uid).document(receiptId)
            path = receiptRef.path
            receiptRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun importBackupPayload(payload: BackupPayload): Result<ImportBackupStats> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"

            payload.profile?.let { prof ->
                updateProfile(
                    businessName = prof.businessName,
                    supportPhone = prof.supportPhone,
                    currencySymbol = prof.currencySymbol,
                    activeBillingMonth = prof.activeBillingMonth,
                    receiptFooterNote = prof.receiptFooterNote
                ).getOrThrow()
            }

            val existingClientIds = clientsCol(uid).get().await().documents.map { it.id }.toSet()
            val existingBillIds = billsCol(uid).get().await().documents.map { it.id }.toSet()
            val existingReceiptIds = receiptsCol(uid).get().await().documents.map { it.id }.toSet()

            var importedClients = 0
            val validClientIds = existingClientIds.toMutableSet()
            if (payload.clients.isNotEmpty()) {
                path = "users/$uid/clients"
                for (chunk in payload.clients.chunked(400)) {
                    val batch = db.batch()
                    for (client in chunk) {
                        val ref = clientsCol(uid).document(client.id)
                        if (client.id in existingClientIds) {
                            batch.update(
                                ref,
                                mapOf(
                                    "fullName" to client.fullName.take(80),
                                    "phone" to client.phone.take(30),
                                    "address" to client.address.take(140),
                                    "connectionId" to client.connectionId.take(40),
                                    "packageName" to client.packageName.take(60),
                                    "monthlyFee" to client.monthlyFee.coerceIn(0L, 10_000_000L),
                                    "dueDay" to client.dueDay.coerceIn(1L, 31L),
                                    "status" to client.status,
                                    "notes" to client.notes.take(300),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            batch.set(
                                ref,
                                mapOf(
                                    "userId" to uid,
                                    "fullName" to client.fullName.take(80),
                                    "phone" to client.phone.take(30),
                                    "address" to client.address.take(140),
                                    "connectionId" to client.connectionId.take(40),
                                    "packageName" to client.packageName.take(60),
                                    "monthlyFee" to client.monthlyFee.coerceIn(0L, 10_000_000L),
                                    "dueDay" to client.dueDay.coerceIn(1L, 31L),
                                    "status" to client.status,
                                    "notes" to client.notes.take(300),
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        validClientIds += client.id
                        importedClients++
                    }
                    batch.commit().await()
                }
            }

            var importedBills = 0
            val validBillIds = existingBillIds.toMutableSet()
            val newBills = payload.bills.filter { it.id !in existingBillIds && it.clientId in validClientIds }
            if (newBills.isNotEmpty()) {
                path = "users/$uid/bills"
                for (chunk in newBills.chunked(400)) {
                    val batch = db.batch()
                    for (bill in chunk) {
                        val ref = billsCol(uid).document(bill.id)
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "clientId" to bill.clientId,
                                "clientName" to bill.clientName.take(80),
                                "clientPhone" to bill.clientPhone.take(30),
                                "connectionId" to bill.connectionId.take(40),
                                "packageName" to bill.packageName.take(60),
                                "billingMonth" to bill.billingMonth,
                                "amountDue" to bill.amountDue.coerceIn(0L, 10_000_000L),
                                "amountPaid" to bill.amountPaid.coerceIn(0L, bill.amountDue.coerceIn(0L, 10_000_000L)),
                                "status" to bill.status,
                                "receiptNumber" to bill.receiptNumber.take(40),
                                "paymentMethod" to bill.paymentMethod.take(30),
                                "paidDateLabel" to bill.paidDateLabel.take(30),
                                "notes" to bill.notes.take(300),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        validBillIds += bill.id
                        importedBills++
                    }
                    batch.commit().await()
                }
            }

            var importedReceipts = 0
            val newReceipts = payload.receipts.filter {
                it.id !in existingReceiptIds && it.billId in validBillIds && it.clientId in validClientIds
            }
            if (newReceipts.isNotEmpty()) {
                path = "users/$uid/receipts"
                for (chunk in newReceipts.chunked(400)) {
                    val batch = db.batch()
                    for (receipt in chunk) {
                        val ref = receiptsCol(uid).document(receipt.id)
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "billId" to receipt.billId,
                                "clientId" to receipt.clientId,
                                "clientName" to receipt.clientName.take(80),
                                "clientPhone" to receipt.clientPhone.take(30),
                                "connectionId" to receipt.connectionId.take(40),
                                "packageName" to receipt.packageName.take(60),
                                "billingMonth" to receipt.billingMonth,
                                "receiptNumber" to receipt.receiptNumber.take(40),
                                "amountPaid" to receipt.amountPaid.coerceIn(1L, 10_000_000L),
                                "billTotal" to receipt.billTotal.coerceIn(0L, 10_000_000L),
                                "remainingBalance" to receipt.remainingBalance.coerceIn(0L, 10_000_000L),
                                "paymentMethod" to receipt.paymentMethod.take(30),
                                "paidDateLabel" to receipt.paidDateLabel.take(30),
                                "notes" to receipt.notes.take(200),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        importedReceipts++
                    }
                    batch.commit().await()
                }
            }

            Result.success(
                ImportBackupStats(
                    clientsCount = importedClients,
                    billsCount = importedBills,
                    receiptsCount = importedReceipts
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private companion object {
        val EMAIL_REGEX = Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$")
    }
}
