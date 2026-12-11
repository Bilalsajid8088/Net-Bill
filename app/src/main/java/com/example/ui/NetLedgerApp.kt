package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.AuthScreen
import com.example.auth.signOutUser
import com.example.data.AccessDecision
import com.example.data.AuthorizedAccount
import com.example.data.BackupJsonHelper
import com.example.data.BackupPayload
import com.example.data.BillStatus
import com.example.data.BillingFormatter
import com.example.data.IspClient
import com.example.data.IspRepository
import com.example.data.MonthlyBill
import com.example.data.PaymentReceipt
import com.example.data.ProviderProfile
import com.example.data.UiState
import com.example.ui.screens.AccessRestrictedScreen
import com.example.ui.screens.AdminAccountFormSheet
import com.example.ui.screens.AdminPanelTab
import com.example.ui.screens.BillingTab
import com.example.ui.screens.CheckingAccessScreen
import com.example.ui.screens.ClientsTab
import com.example.ui.screens.DeleteAuthorizedAccountDialog
import com.example.ui.screens.PasscodeVerificationScreen
import com.example.ui.screens.ReceiptsTab
import com.example.ui.screens.SettingsTab
import com.example.ui.sheets.AdvanceMonthConfirmDialog
import com.example.ui.sheets.ClientFormSheet
import com.example.ui.sheets.CollectPaymentSheet
import com.example.ui.sheets.DeleteClientConfirmDialog
import com.example.ui.sheets.EditUnpaidBillDialog
import com.example.ui.sheets.PaymentReminderSheet
import com.example.ui.sheets.PendingRemindersQueueSheet
import com.example.ui.sheets.ReceiptDetailSheet
import com.example.ui.sheets.ResetMonthConfirmDialog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class NetLedgerTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    BILLING(R.string.nav_billing, Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong, "tab_billing"),
    CLIENTS(R.string.nav_clients, Icons.Rounded.People, Icons.Outlined.People, "tab_clients"),
    RECEIPTS(R.string.nav_receipts, Icons.Rounded.Description, Icons.Outlined.Description, "tab_receipts"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune, "tab_settings"),
    ADMIN(R.string.nav_admin, Icons.Rounded.AdminPanelSettings, Icons.Outlined.AdminPanelSettings, "tab_admin")
}

@Composable
fun NetLedgerRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AccessGateWrapper(user = user)
        }
    }
}

@Composable
private fun AccessGateWrapper(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val gateViewModel: AccessGateViewModel = viewModel(
        key = "gate_${user.uid}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AccessGateViewModel(
                    repository = IspRepository(db),
                    currentUserId = user.uid,
                    userEmail = user.email,
                    isEmailVerified = user.isEmailVerified
                )
            }
        }
    )

    val decision by gateViewModel.accessDecision.collectAsStateWithLifecycle()
    val passcodeUnlocked by gateViewModel.passcodeUnlocked.collectAsStateWithLifecycle()
    val passcodeError by gateViewModel.passcodeError.collectAsStateWithLifecycle()

    when (val current = decision) {
        AccessDecision.Checking -> CheckingAccessScreen()

        is AccessDecision.Denied -> AccessRestrictedScreen(
            email = current.email,
            onSignOut = { signOutUser(credentialManager, scope) }
        )

        is AccessDecision.Error -> AccessRestrictedScreen(
            email = user.email ?: "Unknown email",
            message = current.message,
            onSignOut = { signOutUser(credentialManager, scope) }
        )

        is AccessDecision.Authorized -> {
            val requiredPasscode = current.account?.accessCode?.trim().orEmpty()
            if (!current.isAdmin && requiredPasscode.isNotEmpty() && !passcodeUnlocked) {
                PasscodeVerificationScreen(
                    email = user.email ?: current.account?.email.orEmpty(),
                    accountName = current.account?.displayName ?: (user.displayName ?: "Operator"),
                    errorText = passcodeError,
                    onVerifyPasscode = { entered ->
                        gateViewModel.verifyPasscode(entered, requiredPasscode)
                    },
                    onSignOut = { signOutUser(credentialManager, scope) }
                )
            } else {
                NetLedgerMainScreen(
                    currentUserId = user.uid,
                    userEmail = user.email,
                    userDisplayName = user.displayName,
                    isAdmin = current.isAdmin
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NetLedgerMainScreen(
    currentUserId: String,
    userEmail: String?,
    userDisplayName: String?,
    isAdmin: Boolean
) {
    val viewModel: NetLedgerViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                NetLedgerViewModel(IspRepository(db), currentUserId, userEmail)
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val clientsState by viewModel.clientsState.collectAsStateWithLifecycle()
    val billsState by viewModel.billsState.collectAsStateWithLifecycle()
    val receiptsState by viewModel.receiptsState.collectAsStateWithLifecycle()
    val authorizedAccountsState by viewModel.authorizedAccountsState.collectAsStateWithLifecycle()
    val summary by viewModel.monthlySummary.collectAsStateWithLifecycle()
    val filteredBills by viewModel.filteredBills.collectAsStateWithLifecycle()
    val filteredClients by viewModel.filteredClients.collectAsStateWithLifecycle()
    val filteredReceipts by viewModel.filteredReceipts.collectAsStateWithLifecycle()
    val filteredAuthorizedAccounts by viewModel.filteredAuthorizedAccounts.collectAsStateWithLifecycle()

    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val billSearch by viewModel.billSearchQuery.collectAsStateWithLifecycle()
    val billFilter by viewModel.billFilter.collectAsStateWithLifecycle()
    val clientSearch by viewModel.clientSearchQuery.collectAsStateWithLifecycle()
    val clientFilter by viewModel.clientFilter.collectAsStateWithLifecycle()
    val receiptSearch by viewModel.receiptSearchQuery.collectAsStateWithLifecycle()
    val adminSearch by viewModel.adminSearchQuery.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data ?: ProviderProfile(
        userId = currentUserId,
        activeBillingMonth = selectedMonth
    )
    val allClients = (clientsState as? UiState.Success)?.data ?: emptyList()
    val allBills = (billsState as? UiState.Success)?.data ?: emptyList()
    val allReceipts = (receiptsState as? UiState.Success)?.data ?: emptyList()
    val pendingBillsForSelectedMonth = remember(allBills, selectedMonth) {
        allBills.filter { it.billingMonth == selectedMonth && it.billStatus != BillStatus.PAID }
    }

    val visibleTabs = remember(isAdmin) {
        if (isAdmin) NetLedgerTab.entries else NetLedgerTab.entries.filter { it != NetLedgerTab.ADMIN }
    }

    var activeTab by remember { mutableStateOf(NetLedgerTab.BILLING) }
    var showClientForm by remember { mutableStateOf(false) }
    var editingClient by remember { mutableStateOf<IspClient?>(null) }
    var deletingClient by remember { mutableStateOf<IspClient?>(null) }
    var collectingBill by remember { mutableStateOf<MonthlyBill?>(null) }
    var remindingBill by remember { mutableStateOf<MonthlyBill?>(null) }
    var showPendingRemindersQueue by remember { mutableStateOf(false) }
    var editingUnpaidBill by remember { mutableStateOf<MonthlyBill?>(null) }
    var activeReceipt by remember { mutableStateOf<PaymentReceipt?>(null) }
    var showResetMonthDialog by remember { mutableStateOf(false) }
    var showNextMonthDialog by remember { mutableStateOf(false) }
    var showAdminAccountForm by remember { mutableStateOf(false) }
    var editingAuthorizedAccount by remember { mutableStateOf<AuthorizedAccount?>(null) }
    var deletingAuthorizedAccount by remember { mutableStateOf<AuthorizedAccount?>(null) }
    var pendingBackupImport by remember { mutableStateOf<BackupPayload?>(null) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val jsonText = viewModel.buildBackupJson()
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                            writer.write(jsonText)
                        } ?: error("Unable to open destination file.")
                    }
                }
                writeResult.onSuccess {
                    viewModel.showMessage("JSON backup exported (${allClients.size} clients, ${allBills.size} bills)")
                }.onFailure { err ->
                    viewModel.showMessage("Export failed: ${err.localizedMessage ?: "Unknown error"}")
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                            reader.readText()
                        } ?: error("Unable to read selected file.")
                    }
                }
                readResult.onSuccess { text ->
                    BackupJsonHelper.parseFromJson(text)
                        .onSuccess { payload ->
                            pendingBackupImport = payload
                        }
                        .onFailure { err ->
                            viewModel.showMessage(err.localizedMessage ?: "Invalid JSON backup file.")
                        }
                }.onFailure { err ->
                    viewModel.showMessage("Import failed: ${err.localizedMessage ?: "Could not open file"}")
                }
            }
        }
    }

    LaunchedEffect(isAdmin, activeTab) {
        if (!isAdmin && activeTab == NetLedgerTab.ADMIN) {
            activeTab = NetLedgerTab.BILLING
        }
    }

    BackHandler(enabled = activeTab != NetLedgerTab.BILLING) {
        activeTab = NetLedgerTab.BILLING
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = profile.businessName.ifBlank { stringResource(R.string.app_name) },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar {
                        visibleTabs.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (activeTab == NetLedgerTab.BILLING || activeTab == NetLedgerTab.CLIENTS) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            editingClient = null
                            showClientForm = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("add_client_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null
                        )
                        Text(
                            text = stringResource(R.string.add_client),
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        visibleTabs.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                        when (activeTab) {
                            NetLedgerTab.BILLING -> BillingTab(
                                summary = summary,
                                billsState = billsState,
                                filteredBills = filteredBills,
                                receipts = allReceipts,
                                currencySymbol = profile.currencySymbol,
                                searchQuery = billSearch,
                                selectedFilter = billFilter,
                                isBusy = isBusy,
                                onShiftMonth = { viewModel.shiftSelectedMonth(it) },
                                onSearchChange = { viewModel.updateBillSearch(it) },
                                onFilterChange = { viewModel.updateBillFilter(it) },
                                onGenerateBills = { viewModel.generateBillsForSelectedMonth() },
                                onOpenResetMonth = { showResetMonthDialog = true },
                                onOpenNextMonth = { showNextMonthDialog = true },
                                onCollectPayment = { collectingBill = it },
                                onRemindBill = { remindingBill = it },
                                onOpenPendingRemindersQueue = { showPendingRemindersQueue = true },
                                onEditUnpaidBill = { editingUnpaidBill = it },
                                onResetBill = { viewModel.resetBillToUnpaid(it) },
                                onDeleteBill = { viewModel.deleteBill(it) },
                                onViewReceiptForBill = { bill, existingReceipt ->
                                    activeReceipt = existingReceipt ?: PaymentReceipt(
                                        id = bill.id,
                                        userId = bill.userId,
                                        billId = bill.id,
                                        clientId = bill.clientId,
                                        clientName = bill.clientName,
                                        clientPhone = bill.clientPhone,
                                        connectionId = bill.connectionId,
                                        packageName = bill.packageName,
                                        billingMonth = bill.billingMonth,
                                        receiptNumber = bill.receiptNumber.ifBlank { "RCP-${bill.billingMonth.replace("-", "")}" },
                                        amountPaid = bill.amountPaid,
                                        billTotal = bill.amountDue,
                                        remainingBalance = bill.remainingAmount,
                                        paymentMethod = bill.paymentMethod.ifBlank { "Cash" },
                                        paidDateLabel = bill.paidDateLabel.ifBlank { BillingFormatter.todayDateLabel() },
                                        notes = bill.notes
                                    )
                                },
                                onAddClient = {
                                    editingClient = null
                                    showClientForm = true
                                }
                            )

                            NetLedgerTab.CLIENTS -> ClientsTab(
                                clientsState = clientsState,
                                filteredClients = filteredClients,
                                currencySymbol = profile.currencySymbol,
                                searchQuery = clientSearch,
                                selectedFilter = clientFilter,
                                onSearchChange = { viewModel.updateClientSearch(it) },
                                onFilterChange = { viewModel.updateClientFilter(it) },
                                onAddClient = {
                                    editingClient = null
                                    showClientForm = true
                                },
                                onEditClient = {
                                    editingClient = it
                                    showClientForm = true
                                },
                                onDeleteClient = { deletingClient = it }
                            )

                            NetLedgerTab.RECEIPTS -> ReceiptsTab(
                                receiptsState = receiptsState,
                                filteredReceipts = filteredReceipts,
                                currencySymbol = profile.currencySymbol,
                                searchQuery = receiptSearch,
                                onSearchChange = { viewModel.updateReceiptSearch(it) },
                                onOpenReceipt = { activeReceipt = it },
                                onDeleteReceipt = { viewModel.deleteReceipt(it) }
                            )

                            NetLedgerTab.SETTINGS -> SettingsTab(
                                profile = profile,
                                userEmail = userEmail,
                                userDisplayName = userDisplayName,
                                isBusy = isBusy,
                                onSaveSettings = { name, phone, currency, footer ->
                                    viewModel.updateProviderSettings(name, phone, currency, footer)
                                },
                                onExportJson = {
                                    exportJsonLauncher.launch(BackupJsonHelper.defaultBackupFilename())
                                },
                                onImportJson = {
                                    importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                onSignOut = {
                                    signOutUser(credentialManager, scope)
                                }
                            )

                            NetLedgerTab.ADMIN -> if (isAdmin) {
                                AdminPanelTab(
                                    accountsState = authorizedAccountsState,
                                    filteredAccounts = filteredAuthorizedAccounts,
                                    searchQuery = adminSearch,
                                    isBusy = isBusy,
                                    onSearchChange = { viewModel.updateAdminSearch(it) },
                                    onCreateAccount = {
                                        editingAuthorizedAccount = null
                                        showAdminAccountForm = true
                                    },
                                    onEditAccount = {
                                        editingAuthorizedAccount = it
                                        showAdminAccountForm = true
                                    },
                                    onToggleActive = { account, active ->
                                        viewModel.toggleAuthorizedAccountActive(account, active)
                                    },
                                    onDeleteAccount = { deletingAuthorizedAccount = it }
                                )
                            } else {
                                Box(modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClientForm) {
        ClientFormSheet(
            editingClient = editingClient,
            activeBillingMonth = selectedMonth,
            currencySymbol = profile.currencySymbol,
            isBusy = isBusy,
            onDismiss = {
                showClientForm = false
                editingClient = null
            },
            onSave = { name, phone, address, connId, pkg, fee, dueDay, status, notes, createBill ->
                viewModel.saveClient(
                    editingClientId = editingClient?.id,
                    fullName = name,
                    phone = phone,
                    address = address,
                    connectionId = connId,
                    packageName = pkg,
                    monthlyFee = fee,
                    dueDay = dueDay,
                    status = status,
                    notes = notes,
                    createBillForSelectedMonth = createBill
                ) { success ->
                    if (success) {
                        showClientForm = false
                        editingClient = null
                    }
                }
            }
        )
    }

    collectingBill?.let { bill ->
        CollectPaymentSheet(
            bill = bill,
            currencySymbol = profile.currencySymbol,
            isBusy = isBusy,
            onDismiss = { collectingBill = null },
            onConfirmPayment = { amount, method, notes ->
                viewModel.collectPayment(bill, amount, method, notes) { issuedReceipt ->
                    collectingBill = null
                    activeReceipt = issuedReceipt
                }
            }
        )
    }

    activeReceipt?.let { receipt ->
        ReceiptDetailSheet(
            receipt = receipt,
            profile = profile,
            onDismiss = { activeReceipt = null },
            onCopied = {
                activeReceipt = null
                scope.launch {
                    snackbarHostState.showSnackbar("Receipt copied to clipboard")
                }
            }
        )
    }

    editingUnpaidBill?.let { bill ->
        EditUnpaidBillDialog(
            bill = bill,
            currencySymbol = profile.currencySymbol,
            isBusy = isBusy,
            onDismiss = { editingUnpaidBill = null },
            onSave = { newAmount, notes ->
                viewModel.updateUnpaidBillAmount(bill, newAmount, notes) { success ->
                    if (success) editingUnpaidBill = null
                }
            }
        )
    }

    if (showResetMonthDialog) {
        ResetMonthConfirmDialog(
            billingMonth = selectedMonth,
            paidOrPartialCount = summary.paidCount + summary.partialCount,
            onDismiss = { showResetMonthDialog = false },
            onConfirmReset = {
                showResetMonthDialog = false
                viewModel.resetSelectedMonthBills()
            }
        )
    }

    if (showNextMonthDialog) {
        AdvanceMonthConfirmDialog(
            currentMonth = selectedMonth,
            activeClientCount = summary.activeClients,
            onDismiss = { showNextMonthDialog = false },
            onConfirmAdvance = {
                showNextMonthDialog = false
                viewModel.advanceToNextMonthAndGenerateBills()
            }
        )
    }

    deletingClient?.let { client ->
        DeleteClientConfirmDialog(
            client = client,
            onDismiss = { deletingClient = null },
            onConfirmDelete = {
                val target = client
                deletingClient = null
                viewModel.deleteClient(target)
            }
        )
    }

    if (isAdmin && showAdminAccountForm) {
        AdminAccountFormSheet(
            editingAccount = editingAuthorizedAccount,
            isBusy = isBusy,
            onDismiss = {
                showAdminAccountForm = false
                editingAuthorizedAccount = null
            },
            onSave = { email, displayName, accessCode, active, notes ->
                val isEdit = editingAuthorizedAccount != null
                viewModel.saveAuthorizedAccount(
                    email = email,
                    displayName = displayName,
                    accessCode = accessCode,
                    active = active,
                    notes = notes,
                    isEdit = isEdit
                ) { success ->
                    if (success) {
                        showAdminAccountForm = false
                        editingAuthorizedAccount = null
                    }
                }
            }
        )
    }

    if (isAdmin) {
        deletingAuthorizedAccount?.let { account ->
            DeleteAuthorizedAccountDialog(
                account = account,
                onDismiss = { deletingAuthorizedAccount = null },
                onConfirmDelete = {
                    val target = account
                    deletingAuthorizedAccount = null
                    viewModel.deleteAuthorizedAccount(target)
                }
            )
        }
    }

    if (showPendingRemindersQueue) {
        PendingRemindersQueueSheet(
            pendingBills = pendingBillsForSelectedMonth,
            currencySymbol = profile.currencySymbol,
            billingMonth = selectedMonth,
            onSelectBill = { bill ->
                showPendingRemindersQueue = false
                remindingBill = bill
            },
            onDismiss = { showPendingRemindersQueue = false }
        )
    }

    remindingBill?.let { bill ->
        val fallbackPhone = allClients.firstOrNull { it.id == bill.clientId }?.phone.orEmpty()
        PaymentReminderSheet(
            bill = bill,
            fallbackPhone = fallbackPhone,
            profile = profile,
            onDismiss = { remindingBill = null },
            onCopied = {
                scope.launch {
                    snackbarHostState.showSnackbar("Reminder copied to clipboard")
                }
            }
        )
    }

    pendingBackupImport?.let { payload ->
        AlertDialog(
            onDismissRequest = { if (!isBusy) pendingBackupImport = null },
            title = { Text("Import JSON Backup?") },
            text = {
                Text(
                    "Found ${payload.clients.size} client(s), ${payload.bills.size} bill(s), and ${payload.receipts.size} receipt(s). Existing records will be kept and missing or updated client records will be restored to your cloud account."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.importBackupPayload(payload) { success ->
                            if (success) pendingBackupImport = null
                        }
                    },
                    enabled = !isBusy
                ) {
                    Text(if (isBusy) "Restoring..." else "Restore Now")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingBackupImport = null },
                    enabled = !isBusy
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
