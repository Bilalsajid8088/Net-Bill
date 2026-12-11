package com.example.ui.sheets

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BillingFormatter
import com.example.data.ClientStatus
import com.example.data.IspClient

private data class PackagePreset(val name: String, val fee: Long)

private val defaultPackagePresets = listOf(
    PackagePreset("10 Mbps Fiber", 1500L),
    PackagePreset("20 Mbps Fiber", 2500L),
    PackagePreset("30 Mbps Pro", 3500L),
    PackagePreset("50 Mbps Ultra", 5000L),
    PackagePreset("100 Mbps Biz", 8500L)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientFormSheet(
    editingClient: IspClient?,
    activeBillingMonth: String,
    currencySymbol: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        fullName: String,
        phone: String,
        address: String,
        connectionId: String,
        packageName: String,
        monthlyFee: Long,
        dueDay: Long,
        status: ClientStatus,
        notes: String,
        createBillForCurrentMonth: Boolean
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var fullName by remember(editingClient) { mutableStateOf(editingClient?.fullName ?: "") }
    var phone by remember(editingClient) { mutableStateOf(editingClient?.phone ?: "") }
    var address by remember(editingClient) { mutableStateOf(editingClient?.address ?: "") }
    var connectionId by remember(editingClient) { mutableStateOf(editingClient?.connectionId ?: "") }
    var packageName by remember(editingClient) { mutableStateOf(editingClient?.packageName ?: "20 Mbps Fiber") }
    var monthlyFeeText by remember(editingClient) {
        mutableStateOf(editingClient?.monthlyFee?.toString() ?: "2500")
    }
    var dueDayText by remember(editingClient) {
        mutableStateOf((editingClient?.dueDay ?: 10L).toString())
    }
    var status by remember(editingClient) {
        mutableStateOf(editingClient?.clientStatus ?: ClientStatus.ACTIVE)
    }
    var notes by remember(editingClient) { mutableStateOf(editingClient?.notes ?: "") }
    var createBillNow by remember(editingClient) { mutableStateOf(editingClient == null) }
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
                text = if (editingClient == null) "Add Internet Client" else "Edit Client Details",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Configure subscriber info, internet package, and monthly fee.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = fullName,
                onValueChange = { if (it.length <= 80) fullName = it },
                label = { Text("Client Full Name *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("client_name_input")
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { if (it.length <= 30) phone = it },
                    label = { Text("Phone / WhatsApp") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("client_phone_input")
                )
                OutlinedTextField(
                    value = connectionId,
                    onValueChange = { if (it.length <= 40) connectionId = it },
                    label = { Text("User / Conn ID") },
                    placeholder = { Text("e.g. FBR-104") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("client_connection_id_input")
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = address,
                onValueChange = { if (it.length <= 140) address = it },
                label = { Text("Address / Street / Area") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("client_address_input")
            )

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Quick Package Presets",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                defaultPackagePresets.forEach { preset ->
                    SuggestionChip(
                        onClick = {
                            packageName = preset.name
                            monthlyFeeText = preset.fee.toString()
                        },
                        label = { Text(preset.name) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = packageName,
                onValueChange = { if (it.length <= 60) packageName = it },
                label = { Text("Internet Package *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("client_package_input")
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = monthlyFeeText,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }.take(7)
                        monthlyFeeText = digits
                    },
                    label = { Text("Monthly Fee ($currencySymbol) *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("client_fee_input")
                )
                OutlinedTextField(
                    value = dueDayText,
                    onValueChange = { input ->
                        dueDayText = input.filter { it.isDigit() }.take(2)
                    },
                    label = { Text("Due Day (1-31)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("client_due_day_input")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Connection Status",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ClientStatus.entries.forEach { option ->
                    FilterChip(
                        selected = status == option,
                        onClick = { status = option },
                        label = { Text(option.label) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 300) notes = it },
                label = { Text("Router / Line Notes (Optional)") },
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("client_notes_input")
            )

            if (editingClient == null && status == ClientStatus.ACTIVE) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Generate bill for ${BillingFormatter.formatMonthLabel(activeBillingMonth)}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Immediately add an unpaid invoice to this month's ledger.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = createBillNow,
                        onCheckedChange = { createBillNow = it }
                    )
                }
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
                TextButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Cancel")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val trimmedName = fullName.trim()
                        val trimmedPkg = packageName.trim()
                        val fee = monthlyFeeText.toLongOrNull()
                        val dueDay = dueDayText.toLongOrNull() ?: 10L
                        when {
                            trimmedName.isEmpty() -> validationError = "Please enter the client's name."
                            trimmedPkg.isEmpty() -> validationError = "Please enter the internet package name."
                            fee == null || fee <= 0L -> validationError = "Please enter a valid monthly fee."
                            else -> {
                                validationError = null
                                onSave(
                                    trimmedName,
                                    phone.trim(),
                                    address.trim(),
                                    connectionId.trim(),
                                    trimmedPkg,
                                    fee,
                                    dueDay.coerceIn(1L, 31L),
                                    status,
                                    notes.trim(),
                                    createBillNow
                                )
                            }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("save_client_button")
                ) {
                    Text(if (editingClient == null) "Save Client" else "Update Client")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
