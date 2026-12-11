package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AuthorizedAccount
import com.example.data.BackupJsonHelper
import com.example.data.BackupPayload
import com.example.data.BillStatus
import com.example.data.BillingFormatter
import com.example.data.ClientStatus
import com.example.data.IspClient
import com.example.data.IspRepository
import com.example.data.MonthlyBill
import com.example.data.PaymentReceipt
import com.example.data.ProviderProfile
import com.example.data.UiState
import com.example.data.friendlyFirestoreMessage
import com.example.data.isAdminEmail
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

enum class BillFilterOption(val label: String) {
    ALL("All"),
    UNPAID("Unpaid"),
    PARTIAL("Partial"),
    PAID("Paid")
}

enum class ClientFilterOption(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    SUSPENDED("Suspended"),
    DISCONNECTED("Disconnected")
}

data class MonthlySummary(
    val billingMonth: String = BillingFormatter.currentYearMonth(),
    val totalClients: Int = 0,
    val activeClients: Int = 0,
    val totalBilled: Long = 0L,
    val totalCollected: Long = 0L,
    val totalPending: Long = 0L,
    val paidCount: Int = 0,
    val partialCount: Int = 0,
    val unpaidCount: Int = 0
) {
    val collectionProgress: Float
        get() = if (totalBilled <= 0L) 0f else (totalCollected.toFloat() / totalBilled.toFloat()).coerceIn(0f, 1f)
}

class NetLedgerViewModel(
    private val repository: IspRepository,
    private val currentUserId: String,
    userEmail: String? = null
) : ViewModel() {

    val isAdmin: Boolean = isAdminEmail(userEmail)

    private val defaultMonth = BillingFormatter.currentYearMonth()

    private val _selectedMonth = MutableStateFlow(defaultMonth)
    val selectedMonth: StateFlow<String> = _selectedMonth.asStateFlow()

    private val _billSearchQuery = MutableStateFlow("")
    val billSearchQuery: StateFlow<String> = _billSearchQuery.asStateFlow()

    private val _billFilter = MutableStateFlow(BillFilterOption.ALL)
    val billFilter: StateFlow<BillFilterOption> = _billFilter.asStateFlow()

    private val _clientSearchQuery = MutableStateFlow("")
    val clientSearchQuery: StateFlow<String> = _clientSearchQuery.asStateFlow()

    private val _clientFilter = MutableStateFlow(ClientFilterOption.ALL)
    val clientFilter: StateFlow<ClientFilterOption> = _clientFilter.asStateFlow()

    private val _receiptSearchQuery = MutableStateFlow("")
    val receiptSearchQuery: StateFlow<String> = _receiptSearchQuery.asStateFlow()

    private val _adminSearchQuery = MutableStateFlow("")
    val adminSearchQuery: StateFlow<String> = _adminSearchQuery.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var hasSyncedInitialMonth = false

    val profileState: StateFlow<UiState<ProviderProfile>> = repository.observeProfile(currentUserId)
        .map<ProviderProfile?, UiState<ProviderProfile>> { profile ->
            val resolved = profile ?: ProviderProfile(
                userId = currentUserId,
                activeBillingMonth = defaultMonth
            )
            if (!hasSyncedInitialMonth && resolved.activeBillingMonth.isNotBlank()) {
                hasSyncedInitialMonth = true
                _selectedMonth.value = resolved.activeBillingMonth
            }
            UiState.Success(resolved)
        }
        .unwrapFirestoreErrors("Failed to load provider profile")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val clientsState: StateFlow<UiState<List<IspClient>>> = repository.observeClients(currentUserId)
        .map<List<IspClient>, UiState<List<IspClient>>> { UiState.Success(it) }
        .unwrapFirestoreErrors("Failed to load clients")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val billsState: StateFlow<UiState<List<MonthlyBill>>> = repository.observeBills(currentUserId)
        .map<List<MonthlyBill>, UiState<List<MonthlyBill>>> { UiState.Success(it) }
        .unwrapFirestoreErrors("Failed to load monthly bills")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val receiptsState: StateFlow<UiState<List<PaymentReceipt>>> = repository.observeReceipts(currentUserId)
        .map<List<PaymentReceipt>, UiState<List<PaymentReceipt>>> { UiState.Success(it) }
        .unwrapFirestoreErrors("Failed to load receipts")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val authorizedAccountsState: StateFlow<UiState<List<AuthorizedAccount>>> = if (isAdmin) {
        repository.observeAllAuthorizedAccounts()
            .map<List<AuthorizedAccount>, UiState<List<AuthorizedAccount>>> { UiState.Success(it) }
            .unwrapFirestoreErrors("Failed to load approved accounts")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
    } else {
        flowOf<UiState<List<AuthorizedAccount>>>(UiState.Success(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))
    }

    val monthlySummary: StateFlow<MonthlySummary> = combine(
        clientsState,
        billsState,
        selectedMonth
    ) { clientsUi, billsUi, month ->
        val clients = (clientsUi as? UiState.Success)?.data ?: emptyList()
        val monthBills = ((billsUi as? UiState.Success)?.data ?: emptyList())
            .filter { it.billingMonth == month }
        MonthlySummary(
            billingMonth = month,
            totalClients = clients.size,
            activeClients = clients.count { it.clientStatus == ClientStatus.ACTIVE },
            totalBilled = monthBills.sumOf { it.amountDue },
            totalCollected = monthBills.sumOf { it.amountPaid },
            totalPending = monthBills.sumOf { it.remainingAmount },
            paidCount = monthBills.count { it.billStatus == BillStatus.PAID },
            partialCount = monthBills.count { it.billStatus == BillStatus.PARTIAL },
            unpaidCount = monthBills.count { it.billStatus == BillStatus.UNPAID }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), MonthlySummary(defaultMonth))

    val filteredBills: StateFlow<List<MonthlyBill>> = combine(
        billsState,
        selectedMonth,
        billSearchQuery,
        billFilter
    ) { billsUi, month, query, filter ->
        val all = (billsUi as? UiState.Success)?.data ?: emptyList()
        val q = query.trim().lowercase()
        all.filter { bill ->
            bill.billingMonth == month &&
                (filter == BillFilterOption.ALL || bill.status == filter.name) &&
                (q.isEmpty() ||
                    bill.clientName.lowercase().contains(q) ||
                    bill.connectionId.lowercase().contains(q) ||
                    bill.packageName.lowercase().contains(q) ||
                    bill.receiptNumber.lowercase().contains(q))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val filteredClients: StateFlow<List<IspClient>> = combine(
        clientsState,
        clientSearchQuery,
        clientFilter
    ) { clientsUi, query, filter ->
        val all = (clientsUi as? UiState.Success)?.data ?: emptyList()
        val q = query.trim().lowercase()
        all.filter { client ->
            (filter == ClientFilterOption.ALL || client.status == filter.name) &&
                (q.isEmpty() ||
                    client.fullName.lowercase().contains(q) ||
                    client.phone.lowercase().contains(q) ||
                    client.connectionId.lowercase().contains(q) ||
                    client.packageName.lowercase().contains(q) ||
                    client.address.lowercase().contains(q))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val filteredReceipts: StateFlow<List<PaymentReceipt>> = combine(
        receiptsState,
        receiptSearchQuery
    ) { receiptsUi, query ->
        val all = (receiptsUi as? UiState.Success)?.data ?: emptyList()
        val q = query.trim().lowercase()
        all.filter { r ->
            q.isEmpty() ||
                r.clientName.lowercase().contains(q) ||
                r.receiptNumber.lowercase().contains(q) ||
                r.connectionId.lowercase().contains(q) ||
                r.paymentMethod.lowercase().contains(q) ||
                r.billingMonth.lowercase().contains(q)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val filteredAuthorizedAccounts: StateFlow<List<AuthorizedAccount>> = combine(
        authorizedAccountsState,
        adminSearchQuery
    ) { accountsUi, query ->
        val all = (accountsUi as? UiState.Success)?.data ?: emptyList()
        val q = query.trim().lowercase()
        all.filter { acc ->
            q.isEmpty() ||
                acc.email.lowercase().contains(q) ||
                acc.displayName.lowercase().contains(q) ||
                acc.notes.lowercase().contains(q)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    init {
        viewModelScope.launch {
            repository.ensureProfileInitialized(defaultMonth)
        }
    }

    private fun <T> Flow<UiState<T>>.unwrapFirestoreErrors(fallbackMsg: String): Flow<UiState<T>> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, fallbackMsg, rootError)
            emit(UiState.Error(friendlyFirestoreMessage(rootError, fallbackMsg)))
        }

    fun selectMonth(month: String) {
        _selectedMonth.value = month
    }

    fun shiftSelectedMonth(delta: Int) {
        _selectedMonth.value = BillingFormatter.shiftMonth(_selectedMonth.value, delta)
    }

    fun updateBillSearch(query: String) {
        _billSearchQuery.value = query
    }

    fun updateBillFilter(filter: BillFilterOption) {
        _billFilter.value = filter
    }

    fun updateClientSearch(query: String) {
        _clientSearchQuery.value = query
    }

    fun updateClientFilter(filter: ClientFilterOption) {
        _clientFilter.value = filter
    }

    fun updateReceiptSearch(query: String) {
        _receiptSearchQuery.value = query
    }

    fun updateAdminSearch(query: String) {
        _adminSearchQuery.value = query
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun buildBackupJson(): String {
        val profile = (profileState.value as? UiState.Success)?.data
            ?: ProviderProfile(userId = currentUserId, activeBillingMonth = _selectedMonth.value)
        val clients = (clientsState.value as? UiState.Success)?.data ?: emptyList()
        val bills = (billsState.value as? UiState.Success)?.data ?: emptyList()
        val receipts = (receiptsState.value as? UiState.Success)?.data ?: emptyList()
        return BackupJsonHelper.exportToJson(profile, clients, bills, receipts)
    }

    fun importBackupPayload(payload: BackupPayload, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.importBackupPayload(payload)
            _isBusy.value = false
            result.onSuccess { stats ->
                _snackbarMessage.value = "Restored ${stats.clientsCount} clients, ${stats.billsCount} bills, ${stats.receiptsCount} receipts"
                onComplete(true)
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to import backup")
                onComplete(false)
            }
        }
    }

    fun saveClient(
        editingClientId: String?,
        fullName: String,
        phone: String,
        address: String,
        connectionId: String,
        packageName: String,
        monthlyFee: Long,
        dueDay: Long,
        status: ClientStatus,
        notes: String,
        createBillForSelectedMonth: Boolean,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = if (editingClientId == null) {
                repository.addClient(
                    fullName = fullName,
                    phone = phone,
                    address = address,
                    connectionId = connectionId,
                    packageName = packageName,
                    monthlyFee = monthlyFee,
                    dueDay = dueDay,
                    status = status,
                    notes = notes,
                    activeBillingMonth = _selectedMonth.value,
                    createBillForCurrentMonth = createBillForSelectedMonth
                )
            } else {
                repository.updateClient(
                    clientId = editingClientId,
                    fullName = fullName,
                    phone = phone,
                    address = address,
                    connectionId = connectionId,
                    packageName = packageName,
                    monthlyFee = monthlyFee,
                    dueDay = dueDay,
                    status = status,
                    notes = notes
                )
            }
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = if (editingClientId == null) {
                    "Client added successfully"
                } else {
                    "Client details updated"
                }
                onComplete(true)
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to save client")
                onComplete(false)
            }
        }
    }

    fun deleteClient(client: IspClient) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteClient(client.id)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Removed ${client.fullName}"
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to delete client")
            }
        }
    }

    fun generateBillsForSelectedMonth() {
        viewModelScope.launch {
            val clients = (clientsState.value as? UiState.Success)?.data ?: emptyList()
            val bills = (billsState.value as? UiState.Success)?.data ?: emptyList()
            val month = _selectedMonth.value
            _isBusy.value = true
            val result = repository.generateMonthlyBills(month, clients, bills)
            _isBusy.value = false
            result.onSuccess { count ->
                _snackbarMessage.value = if (count == 0) {
                    "All active clients already have bills for ${BillingFormatter.formatMonthLabel(month)}"
                } else {
                    "Generated $count bill${if (count == 1) "" else "s"} for ${BillingFormatter.formatMonthLabel(month)}"
                }
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to generate bills")
            }
        }
    }

    fun collectPayment(
        bill: MonthlyBill,
        amount: Long,
        paymentMethod: String,
        notes: String,
        onReceiptIssued: (PaymentReceipt) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.collectPayment(bill, amount, paymentMethod, notes)
            _isBusy.value = false
            result.onSuccess { receipt ->
                _snackbarMessage.value = "Receipt ${receipt.receiptNumber} issued"
                onReceiptIssued(receipt)
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Payment failed")
            }
        }
    }

    fun updateUnpaidBillAmount(
        bill: MonthlyBill,
        newAmountDue: Long,
        notes: String,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateUnpaidBillAmount(bill, newAmountDue, notes)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Updated bill for ${bill.clientName}"
                onComplete(true)
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to update bill")
                onComplete(false)
            }
        }
    }

    fun resetBillToUnpaid(bill: MonthlyBill) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.resetBillToUnpaid(bill)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Reset ${bill.clientName}'s bill to Unpaid"
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to reset bill")
            }
        }
    }

    fun resetSelectedMonthBills() {
        viewModelScope.launch {
            val month = _selectedMonth.value
            val monthBills = ((billsState.value as? UiState.Success)?.data ?: emptyList())
                .filter { it.billingMonth == month }
            _isBusy.value = true
            val result = repository.resetMonthBillsToUnpaid(monthBills)
            _isBusy.value = false
            result.onSuccess { count ->
                _snackbarMessage.value = if (count == 0) {
                    "All bills in ${BillingFormatter.formatMonthLabel(month)} are already Unpaid"
                } else {
                    "Reset $count bill${if (count == 1) "" else "s"} to Unpaid"
                }
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to reset month bills")
            }
        }
    }

    fun advanceToNextMonthAndGenerateBills() {
        viewModelScope.launch {
            val nextMonth = BillingFormatter.shiftMonth(_selectedMonth.value, 1)
            val profile = (profileState.value as? UiState.Success)?.data
                ?: ProviderProfile(userId = currentUserId, activeBillingMonth = _selectedMonth.value)
            val clients = (clientsState.value as? UiState.Success)?.data ?: emptyList()
            val bills = (billsState.value as? UiState.Success)?.data ?: emptyList()

            _isBusy.value = true
            val profRes = repository.updateProfile(
                businessName = profile.businessName,
                supportPhone = profile.supportPhone,
                currencySymbol = profile.currencySymbol,
                activeBillingMonth = nextMonth,
                receiptFooterNote = profile.receiptFooterNote
            )
            if (profRes.isSuccess) {
                _selectedMonth.value = nextMonth
                val genRes = repository.generateMonthlyBills(nextMonth, clients, bills)
                _isBusy.value = false
                genRes.onSuccess { count ->
                    _snackbarMessage.value = "Started ${BillingFormatter.formatMonthLabel(nextMonth)} ($count bills created)"
                }.onFailure { err ->
                    _snackbarMessage.value = friendlyFirestoreMessage(err, "Switched month, but bill generation failed")
                }
            } else {
                _isBusy.value = false
                _snackbarMessage.value = "Could not advance billing month"
            }
        }
    }

    fun deleteBill(bill: MonthlyBill) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteBill(bill.id)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Deleted bill for ${bill.clientName}"
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to delete bill")
            }
        }
    }

    fun deleteReceipt(receipt: PaymentReceipt) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteReceipt(receipt.id)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Deleted receipt ${receipt.receiptNumber}"
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to delete receipt")
            }
        }
    }

    fun updateProviderSettings(
        businessName: String,
        supportPhone: String,
        currencySymbol: String,
        receiptFooterNote: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateProfile(
                businessName = businessName,
                supportPhone = supportPhone,
                currencySymbol = currencySymbol,
                activeBillingMonth = _selectedMonth.value,
                receiptFooterNote = receiptFooterNote
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "ISP settings saved"
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to save settings")
            }
        }
    }

    fun saveAuthorizedAccount(
        email: String,
        displayName: String,
        accessCode: String,
        active: Boolean,
        notes: String,
        isEdit: Boolean,
        onComplete: (Boolean) -> Unit
    ) {
        if (!isAdmin) {
            onComplete(false)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveAuthorizedAccount(
                email = email,
                displayName = displayName,
                accessCode = accessCode,
                active = active,
                notes = notes,
                isEdit = isEdit
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = if (isEdit) {
                    "Updated approved account $email"
                } else {
                    "Approved account created for $email"
                }
                onComplete(true)
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to save account")
                onComplete(false)
            }
        }
    }

    fun toggleAuthorizedAccountActive(account: AuthorizedAccount, active: Boolean) {
        if (!isAdmin) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.toggleAuthorizedAccountActive(account.email, active)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = if (active) {
                    "Enabled ${account.email}"
                } else {
                    "Blocked ${account.email}"
                }
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to update status")
            }
        }
    }

    fun deleteAuthorizedAccount(account: AuthorizedAccount) {
        if (!isAdmin) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteAuthorizedAccount(account.email)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Removed ${account.email} from approved accounts"
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Failed to remove account")
            }
        }
    }

    private companion object {
        const val TAG = "NetLedgerVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
