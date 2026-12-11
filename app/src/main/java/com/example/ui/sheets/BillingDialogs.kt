package com.example.ui.sheets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BillingFormatter
import com.example.data.IspClient
import com.example.data.MonthlyBill

@Composable
fun EditUnpaidBillDialog(
    bill: MonthlyBill,
    currencySymbol: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (newAmount: Long, notes: String) -> Unit
) {
    var amountText by remember(bill.id) { mutableStateOf(bill.amountDue.toString()) }
    var notes by remember(bill.id) { mutableStateOf(bill.notes) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust Monthly Bill") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${bill.clientName} • ${BillingFormatter.formatMonthLabel(bill.billingMonth)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() }.take(7) },
                    label = { Text("Amount Due ($currencySymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 300) notes = it },
                    label = { Text("Billing Notes (e.g. Arrears / Discount)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorText ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toLongOrNull()
                    if (amt == null || amt < 0L) {
                        errorText = "Enter a valid amount."
                    } else {
                        onSave(amt, notes.trim())
                    }
                },
                enabled = !isBusy
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ResetMonthConfirmDialog(
    billingMonth: String,
    paidOrPartialCount: Int,
    onDismiss: () -> Unit,
    onConfirmReset: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reset Monthly Bills?") },
        text = {
            Text(
                "This will reset $paidOrPartialCount paid or partial bill(s) in ${
                    BillingFormatter.formatMonthLabel(billingMonth)
                } back to Unpaid (0 collected) so you can start collections fresh. Past issued receipts remain saved in your Receipts tab."
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmReset,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Reset to Unpaid")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun AdvanceMonthConfirmDialog(
    currentMonth: String,
    activeClientCount: Int,
    onDismiss: () -> Unit,
    onConfirmAdvance: () -> Unit
) {
    val nextMonth = BillingFormatter.shiftMonth(currentMonth, 1)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start Next Billing Cycle?") },
        text = {
            Text(
                "Switch active cycle from ${BillingFormatter.formatMonthLabel(currentMonth)} to ${
                    BillingFormatter.formatMonthLabel(nextMonth)
                } and automatically generate unpaid monthly bills for $activeClientCount active client(s)?"
            )
        },
        confirmButton = {
            Button(onClick = onConfirmAdvance) {
                Text("Start ${BillingFormatter.formatMonthLabel(nextMonth)}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun DeleteClientConfirmDialog(
    client: IspClient,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove Client?") },
        text = {
            Text("Delete ${client.fullName} (${client.packageName}) from your subscriber directory? Existing receipts will remain archived.")
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Remove")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
