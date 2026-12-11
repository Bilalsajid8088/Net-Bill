package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BillStatus
import com.example.data.BillingFormatter
import com.example.data.MonthlyBill
import com.example.data.PaymentReceipt
import com.example.data.UiState
import com.example.ui.BillFilterOption
import com.example.ui.MonthlySummary
import com.example.ui.components.BillStatusBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SearchInputBar
import com.example.ui.theme.HeroCyanGlow
import com.example.ui.theme.HeroNavyDeep

@Composable
fun BillingTab(
    summary: MonthlySummary,
    billsState: UiState<List<MonthlyBill>>,
    filteredBills: List<MonthlyBill>,
    receipts: List<PaymentReceipt>,
    currencySymbol: String,
    searchQuery: String,
    selectedFilter: BillFilterOption,
    isBusy: Boolean,
    onShiftMonth: (Int) -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (BillFilterOption) -> Unit,
    onGenerateBills: () -> Unit,
    onOpenResetMonth: () -> Unit,
    onOpenNextMonth: () -> Unit,
    onCollectPayment: (MonthlyBill) -> Unit,
    onRemindBill: (MonthlyBill) -> Unit,
    onOpenPendingRemindersQueue: () -> Unit,
    onEditUnpaidBill: (MonthlyBill) -> Unit,
    onResetBill: (MonthlyBill) -> Unit,
    onDeleteBill: (MonthlyBill) -> Unit,
    onViewReceiptForBill: (MonthlyBill, PaymentReceipt?) -> Unit,
    onAddClient: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MonthlyHeroSummaryCard(
                summary = summary,
                currencySymbol = currencySymbol,
                onPrevMonth = { onShiftMonth(-1) },
                onNextMonth = { onShiftMonth(1) }
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onGenerateBills,
                    enabled = !isBusy,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("generate_bills_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesomeMotion,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.generate_bills))
                }
                OutlinedButton(
                    onClick = onOpenNextMonth,
                    enabled = !isBusy,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("next_month_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.next_month))
                }
                OutlinedButton(
                    onClick = onOpenResetMonth,
                    enabled = !isBusy && (summary.paidCount + summary.partialCount) > 0,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reset_cycle_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.reset_cycle))
                }
                val pendingTotal = summary.unpaidCount + summary.partialCount
                FilledTonalButton(
                    onClick = onOpenPendingRemindersQueue,
                    enabled = !isBusy && pendingTotal > 0,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("yaddahani_queue_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Yaddahani ($pendingTotal)")
                }
            }
        }

        item {
            SearchInputBar(
                query = searchQuery,
                onQueryChange = onSearchChange,
                placeholder = "Search client, connection ID, or receipt #"
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BillFilterOption.entries.forEach { option ->
                    val countSuffix = when (option) {
                        BillFilterOption.ALL -> " (${summary.paidCount + summary.partialCount + summary.unpaidCount})"
                        BillFilterOption.UNPAID -> " (${summary.unpaidCount})"
                        BillFilterOption.PARTIAL -> " (${summary.partialCount})"
                        BillFilterOption.PAID -> " (${summary.paidCount})"
                    }
                    FilterChip(
                        selected = selectedFilter == option,
                        onClick = { onFilterChange(option) },
                        label = { Text("${option.label}$countSuffix") },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }
        }

        when (billsState) {
            UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            is UiState.Error -> {
                item {
                    EmptyStatePanel(
                        title = "Unable to Load Bills",
                        subtitle = billsState.message,
                        showIllustration = false
                    )
                }
            }

            is UiState.Success -> {
                if (filteredBills.isEmpty()) {
                    item {
                        if (summary.totalClients == 0) {
                            EmptyStatePanel(
                                title = stringResource(R.string.empty_clients_title),
                                subtitle = stringResource(R.string.empty_clients_subtitle),
                                actionLabel = stringResource(R.string.add_client),
                                onActionClick = onAddClient
                            )
                        } else {
                            EmptyStatePanel(
                                title = stringResource(R.string.empty_bills_title),
                                subtitle = if (searchQuery.isNotBlank() || selectedFilter != BillFilterOption.ALL) {
                                    "No bills match your current search or status filter."
                                } else {
                                    stringResource(R.string.empty_bills_subtitle)
                                },
                                actionLabel = if (searchQuery.isBlank() && selectedFilter == BillFilterOption.ALL) {
                                    stringResource(R.string.generate_bills)
                                } else null,
                                onActionClick = if (searchQuery.isBlank() && selectedFilter == BillFilterOption.ALL) {
                                    onGenerateBills
                                } else null
                            )
                        }
                    }
                } else {
                    items(filteredBills, key = { it.id }) { bill ->
                        val matchingReceipt = remember(bill.id, bill.receiptNumber, receipts) {
                            receipts.firstOrNull { it.billId == bill.id && it.receiptNumber == bill.receiptNumber }
                                ?: receipts.firstOrNull { it.billId == bill.id }
                        }
                        MonthlyBillCard(
                            bill = bill,
                            currencySymbol = currencySymbol,
                            onCollect = { onCollectPayment(bill) },
                            onRemind = { onRemindBill(bill) },
                            onViewReceipt = { onViewReceiptForBill(bill, matchingReceipt) },
                            onEditUnpaid = { onEditUnpaidBill(bill) },
                            onResetBill = { onResetBill(bill) },
                            onDeleteBill = { onDeleteBill(bill) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyHeroSummaryCard(
    summary: MonthlySummary,
    currencySymbol: String,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = HeroNavyDeep),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_isp_hero_banner_1796894187847),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                HeroNavyDeep.copy(alpha = 0.72f),
                                HeroNavyDeep.copy(alpha = 0.94f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onPrevMonth,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Previous month",
                                tint = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "BILLING CYCLE",
                                style = MaterialTheme.typography.labelSmall,
                                color = HeroCyanGlow
                            )
                            Text(
                                text = BillingFormatter.formatMonthLabel(summary.billingMonth),
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        IconButton(
                            onClick = onNextMonth,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Next month",
                                tint = Color.White
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "${summary.activeClients} Active",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "COLLECTED",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Text(
                            text = BillingFormatter.formatCurrency(currencySymbol, summary.totalCollected),
                            style = MaterialTheme.typography.headlineMedium,
                            color = HeroCyanGlow
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "PENDING DUES",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Text(
                            text = BillingFormatter.formatCurrency(currencySymbol, summary.totalPending),
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { summary.collectionProgress },
                    color = HeroCyanGlow,
                    trackColor = Color.White.copy(alpha = 0.18f),
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${(summary.collectionProgress * 100).toInt()}% of ${
                            BillingFormatter.formatCurrency(currencySymbol, summary.totalBilled)
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Text(
                        text = "${summary.paidCount} Paid • ${summary.unpaidCount + summary.partialCount} Due",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlyBillCard(
    bill: MonthlyBill,
    currencySymbol: String,
    onCollect: () -> Unit,
    onRemind: () -> Unit,
    onViewReceipt: () -> Unit,
    onEditUnpaid: () -> Unit,
    onResetBill: () -> Unit,
    onDeleteBill: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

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
                        text = bill.clientName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(bill.packageName)
                            if (bill.connectionId.isNotBlank()) {
                                append(" • ")
                                append(bill.connectionId)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                BillStatusBadge(status = bill.billStatus)
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Bill options for ${bill.clientName}"
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        if (bill.billStatus == BillStatus.UNPAID) {
                            DropdownMenuItem(
                                text = { Text("Adjust Amount / Notes") },
                                onClick = {
                                    menuExpanded = false
                                    onEditUnpaid()
                                }
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("Reset to Unpaid") },
                                onClick = {
                                    menuExpanded = false
                                    onResetBill()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete Bill", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuExpanded = false
                                onDeleteBill()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = when (bill.billStatus) {
                        BillStatus.PAID -> "Paid ${BillingFormatter.formatCurrency(currencySymbol, bill.amountPaid)}"
                        BillStatus.PARTIAL -> "Balance ${BillingFormatter.formatCurrency(currencySymbol, bill.remainingAmount)} of ${
                            BillingFormatter.formatCurrency(currencySymbol, bill.amountDue)
                        }"
                        BillStatus.UNPAID -> "Due ${BillingFormatter.formatCurrency(currencySymbol, bill.amountDue)}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (bill.receiptNumber.isNotBlank()) {
                    Text(
                        text = "${bill.receiptNumber} • ${bill.paymentMethod} • ${bill.paidDateLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (bill.notes.isNotBlank()) {
                    Text(
                        text = bill.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    if (bill.billStatus != BillStatus.UNPAID) {
                        OutlinedButton(
                            onClick = onViewReceipt,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("view_receipt_${bill.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.view_receipt))
                        }
                    }
                    if (bill.billStatus != BillStatus.PAID) {
                        OutlinedButton(
                            onClick = onRemind,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("remind_bill_${bill.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.send_reminder))
                        }
                        Button(
                            onClick = onCollect,
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("collect_bill_${bill.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Payments,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.collect_payment))
                        }
                    }
                }
            }
        }
    }
}
