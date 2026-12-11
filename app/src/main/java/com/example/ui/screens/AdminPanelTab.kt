package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ADMIN_EMAIL
import com.example.data.AuthorizedAccount
import com.example.data.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SearchInputBar
import com.example.ui.theme.HeroCyanGlow
import com.example.ui.theme.HeroNavyDeep
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PaidEmeraldBg
import com.example.ui.theme.UnpaidCoral
import com.example.ui.theme.UnpaidCoralBg

@Composable
fun AdminPanelTab(
    accountsState: UiState<List<AuthorizedAccount>>,
    filteredAccounts: List<AuthorizedAccount>,
    searchQuery: String,
    isBusy: Boolean,
    onSearchChange: (String) -> Unit,
    onCreateAccount: () -> Unit,
    onEditAccount: (AuthorizedAccount) -> Unit,
    onToggleActive: (AuthorizedAccount, Boolean) -> Unit,
    onDeleteAccount: (AuthorizedAccount) -> Unit
) {
    val allAccounts = (accountsState as? UiState.Success)?.data ?: emptyList()
    val activeCount = allAccounts.count { it.active }
    val disabledCount = allAccounts.size - activeCount

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = HeroNavyDeep),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(HeroCyanGlow.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = HeroCyanGlow,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Admin Access Control",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = null,
                                        tint = HeroCyanGlow,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = ADMIN_EMAIL,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9EEFFD),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        AdminStatPill("APPROVED", allAccounts.size.toString())
                        AdminStatPill("ACTIVE", activeCount.toString())
                        AdminStatPill("DISABLED", disabledCount.toString())
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = onCreateAccount,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HeroCyanGlow,
                            contentColor = HeroNavyDeep
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("admin_create_account_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.admin_create_account),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item {
            SearchInputBar(
                query = searchQuery,
                onQueryChange = onSearchChange,
                placeholder = "Search approved email or account name"
            )
        }

        when (accountsState) {
            UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            is UiState.Error -> {
                item {
                    EmptyStatePanel(
                        title = "Admin Load Error",
                        subtitle = accountsState.message,
                        showIllustration = false
                    )
                }
            }

            is UiState.Success -> {
                if (filteredAccounts.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            title = "No Approved Accounts Yet",
                            subtitle = if (searchQuery.isNotBlank()) {
                                "No accounts match your search."
                            } else {
                                "Only accounts you create here (plus your admin email) can use the app. Tap Create Account to approve an email and passcode."
                            },
                            actionLabel = if (searchQuery.isBlank()) stringResource(R.string.admin_create_account) else null,
                            onActionClick = if (searchQuery.isBlank()) onCreateAccount else null,
                            showIllustration = false
                        )
                    }
                } else {
                    items(filteredAccounts, key = { it.id }) { account ->
                        AuthorizedAccountCard(
                            account = account,
                            isBusy = isBusy,
                            onToggleActive = { active -> onToggleActive(account, active) },
                            onEdit = { onEditAccount(account) },
                            onDelete = { onDeleteAccount(account) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStatPill(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.1f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun AuthorizedAccountCard(
    account: AuthorizedAccount,
    isBusy: Boolean,
    onToggleActive: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var revealCode by remember(account.id) { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = account.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (account.active) PaidEmeraldBg else UnpaidCoralBg
                ) {
                    Text(
                        text = if (account.active) "ACTIVE" else "LOCKED",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (account.active) PaidEmerald else UnpaidCoral,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            if (account.accessCode.isNotBlank() || account.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                if (account.accessCode.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (revealCode) "Passcode: ${account.accessCode}" else "Passcode: ••••••",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(
                            onClick = { revealCode = !revealCode },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (revealCode) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (revealCode) "Hide passcode" else "Show passcode",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                if (account.notes.isNotBlank()) {
                    Text(
                        text = account.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = account.active,
                        onCheckedChange = onToggleActive,
                        enabled = !isBusy
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (account.active) "Allowed" else "Blocked",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(
                        onClick = onEdit,
                        enabled = !isBusy,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit ${account.email}"
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        enabled = !isBusy,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete ${account.email}",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAccountFormSheet(
    editingAccount: AuthorizedAccount?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        email: String,
        displayName: String,
        accessCode: String,
        active: Boolean,
        notes: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var email by remember(editingAccount) { mutableStateOf(editingAccount?.email ?: "") }
    var displayName by remember(editingAccount) { mutableStateOf(editingAccount?.displayName ?: "") }
    var accessCode by remember(editingAccount) { mutableStateOf(editingAccount?.accessCode ?: "") }
    var active by remember(editingAccount) { mutableStateOf(editingAccount?.active ?: true) }
    var notes by remember(editingAccount) { mutableStateOf(editingAccount?.notes ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = if (editingAccount == null) "Create Approved Account" else "Edit Approved Account",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Only emails approved here can sign in and sync their Fly Eagle Net data across devices.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { if (it.length <= 120) email = it },
                label = { Text("Google Email Address *") },
                placeholder = { Text("operator@gmail.com") },
                enabled = editingAccount == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_account_email_input")
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = { if (it.length <= 80) displayName = it },
                label = { Text("Account / Operator Name *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_account_name_input")
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = accessCode,
                onValueChange = { if (it.length <= 30) accessCode = it },
                label = { Text("Activation Passcode / PIN *") },
                placeholder = { Text("Minimum 4 characters (e.g. 4821)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_account_code_input")
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 200) notes = it },
                label = { Text("Admin Notes (Optional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Account Active",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Disable anytime to block access without deleting.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = active, onCheckedChange = { active = it })
            }

            if (validationError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = validationError ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss, enabled = !isBusy) {
                    Text("Cancel")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val normalized = email.trim().lowercase()
                        val trimmedName = displayName.trim()
                        val trimmedCode = accessCode.trim()
                        val emailOk = Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$")
                            .matches(normalized)
                        when {
                            !emailOk -> validationError = "Enter a valid email address."
                            normalized == ADMIN_EMAIL ->
                                validationError = "Admin email already has full access."
                            trimmedName.isEmpty() ->
                                validationError = "Enter a name for this account."
                            trimmedCode.length < 4 ->
                                validationError = "Enter an Activation Passcode of at least 4 characters."
                            else -> {
                                validationError = null
                                onSave(normalized, trimmedName, trimmedCode, active, notes.trim())
                            }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_save_account_button")
                ) {
                    Text(if (editingAccount == null) "Approve Account" else "Save Changes")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun DeleteAuthorizedAccountDialog(
    account: AuthorizedAccount,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete Approved Account?") },
        text = {
            Text("Remove ${account.displayName} (${account.email}) from approved access? They will immediately be locked out of Fly Eagle Net.")
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
