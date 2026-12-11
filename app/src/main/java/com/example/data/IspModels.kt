package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val ADMIN_EMAIL = "drbilalsajidbhutta@gmail.com"

fun isAdminEmail(email: String?): Boolean =
    email?.trim()?.lowercase() == ADMIN_EMAIL

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AccessDecision {
    data object Checking : AccessDecision
    data class Authorized(
        val account: AuthorizedAccount?,
        val isAdmin: Boolean
    ) : AccessDecision
    data class Denied(val email: String) : AccessDecision
    data class Error(val message: String) : AccessDecision
}

@Keep
@IgnoreExtraProperties
data class AuthorizedAccount(
    @DocumentId val id: String = "",
    val email: String = "",
    val displayName: String = "",
    val accessCode: String = "",
    val active: Boolean = true,
    val notes: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class ClientStatus(val label: String) {
    ACTIVE("Active"),
    SUSPENDED("Suspended"),
    DISCONNECTED("Disconnected");

    companion object {
        fun fromRaw(raw: String): ClientStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class BillStatus(val label: String) {
    UNPAID("Unpaid"),
    PARTIAL("Partial"),
    PAID("Paid");

    companion object {
        fun fromRaw(raw: String): BillStatus =
            entries.firstOrNull { it.name == raw } ?: UNPAID
    }
}

@Keep
@IgnoreExtraProperties
data class ProviderProfile(
    val userId: String = "",
    val businessName: String = "Fly Eagle Net",
    val supportPhone: String = "",
    val currencySymbol: String = "Rs.",
    val activeBillingMonth: String = "",
    val receiptFooterNote: String = "Thank you for your timely payment.",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IspClient(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val phone: String = "",
    val address: String = "",
    val connectionId: String = "",
    val packageName: String = "",
    val monthlyFee: Long = 0L,
    val dueDay: Long = 10L,
    val status: String = ClientStatus.ACTIVE.name,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val clientStatus: ClientStatus
        get() = ClientStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class MonthlyBill(
    @DocumentId val id: String = "",
    val userId: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val clientPhone: String = "",
    val connectionId: String = "",
    val packageName: String = "",
    val billingMonth: String = "",
    val amountDue: Long = 0L,
    val amountPaid: Long = 0L,
    val status: String = BillStatus.UNPAID.name,
    val receiptNumber: String = "",
    val paymentMethod: String = "",
    val paidDateLabel: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val billStatus: BillStatus
        get() = BillStatus.fromRaw(status)

    val remainingAmount: Long
        get() = (amountDue - amountPaid).coerceAtLeast(0L)
}

@Keep
@IgnoreExtraProperties
data class PaymentReceipt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val billId: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val clientPhone: String = "",
    val connectionId: String = "",
    val packageName: String = "",
    val billingMonth: String = "",
    val receiptNumber: String = "",
    val amountPaid: Long = 0L,
    val billTotal: Long = 0L,
    val remainingBalance: Long = 0L,
    val paymentMethod: String = "Cash",
    val paidDateLabel: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object BillingFormatter {
    private val monthNames = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    fun currentYearMonth(): String {
        val cal = java.util.Calendar.getInstance()
        val year = cal.get(java.util.Calendar.YEAR).coerceIn(2020, 2099)
        val month = cal.get(java.util.Calendar.MONTH) + 1
        return String.format(java.util.Locale.US, "%04d-%02d", year, month)
    }

    fun todayDateLabel(): String {
        val cal = java.util.Calendar.getInstance()
        val day = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val monthIdx = cal.get(java.util.Calendar.MONTH).coerceIn(0, 11)
        val year = cal.get(java.util.Calendar.YEAR)
        return "$day ${monthNames[monthIdx]} $year"
    }

    fun formatMonthLabel(yearMonth: String): String {
        val parts = yearMonth.split("-")
        if (parts.size != 2) return yearMonth
        val year = parts[0]
        val monthNum = parts[1].toIntOrNull() ?: return yearMonth
        val name = monthNames.getOrNull(monthNum - 1) ?: return yearMonth
        return "$name $year"
    }

    fun shiftMonth(yearMonth: String, deltaMonths: Int): String {
        val parts = yearMonth.split("-")
        val baseYear = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val baseMonth = parts.getOrNull(1)?.toIntOrNull() ?: 12
        val total = (baseYear * 12 + (baseMonth - 1)) + deltaMonths
        val newYear = (total / 12).coerceIn(2020, 2099)
        val newMonth = (total % 12) + 1
        return String.format(java.util.Locale.US, "%04d-%02d", newYear, newMonth)
    }

    fun formatCurrency(symbol: String, amount: Long): String {
        val formatted = java.text.NumberFormat.getNumberInstance(java.util.Locale.US).format(amount)
        return "$symbol $formatted"
    }

    fun buildReceiptShareText(
        receipt: PaymentReceipt,
        businessName: String,
        supportPhone: String,
        currencySymbol: String,
        footerNote: String
    ): String {
        return buildString {
            appendLine("*$businessName*")
            appendLine("INTERNET BILL RECEIPT")
            appendLine("------------------------------")
            appendLine("Receipt #: ${receipt.receiptNumber}")
            appendLine("Date: ${receipt.paidDateLabel}")
            appendLine("Billing Month: ${formatMonthLabel(receipt.billingMonth)}")
            appendLine("------------------------------")
            appendLine("Client: ${receipt.clientName}")
            if (receipt.connectionId.isNotBlank()) {
                appendLine("Connection ID: ${receipt.connectionId}")
            }
            appendLine("Package: ${receipt.packageName}")
            appendLine("------------------------------")
            appendLine("Bill Total: ${formatCurrency(currencySymbol, receipt.billTotal)}")
            appendLine("Amount Paid: ${formatCurrency(currencySymbol, receipt.amountPaid)}")
            appendLine("Remaining Due: ${formatCurrency(currencySymbol, receipt.remainingBalance)}")
            appendLine("Method: ${receipt.paymentMethod}")
            appendLine("Status: ${if (receipt.remainingBalance == 0L) "PAID IN FULL" else "PARTIAL PAYMENT"}")
            if (receipt.notes.isNotBlank()) {
                appendLine("Notes: ${receipt.notes}")
            }
            if (supportPhone.isNotBlank()) {
                appendLine("Support: $supportPhone")
            }
            if (footerNote.isNotBlank()) {
                appendLine("------------------------------")
                appendLine(footerNote)
            }
        }.trim()
    }

    fun formatWhatsAppPhone(rawPhone: String): String {
        val digitsOnly = rawPhone.trim().filter { it.isDigit() }
        if (digitsOnly.isEmpty()) return ""
        return when {
            digitsOnly.startsWith("00") && digitsOnly.length > 4 -> digitsOnly.drop(2)
            digitsOnly.startsWith("0") && digitsOnly.length in 10..11 -> "92" + digitsOnly.drop(1)
            else -> digitsOnly
        }
    }

    fun buildPaymentReminderText(
        bill: MonthlyBill,
        businessName: String,
        supportPhone: String,
        currencySymbol: String,
        language: ReminderLanguage
    ): String {
        val company = businessName.ifBlank { "Fly Eagle Net" }
        val monthLabel = formatMonthLabel(bill.billingMonth)
        val amountFormatted = formatCurrency(currencySymbol, bill.remainingAmount)
        val pkgLine = buildString {
            append(bill.packageName)
            if (bill.connectionId.isNotBlank()) {
                append(" (ID: ${bill.connectionId})")
            }
        }

        return when (language) {
            ReminderLanguage.ROMAN_URDU -> buildString {
                appendLine("Assalam-o-Alaikum *${bill.clientName}*,")
                appendLine("*$company* ki taraf se bill yaad-dehani (Reminder):")
                appendLine("Aap ka *$monthLabel* ka internet bill *$amountFormatted* pending hai.")
                appendLine("Package: $pkgLine")
                if (bill.amountPaid > 0L) {
                    appendLine("Total Bill: ${formatCurrency(currencySymbol, bill.amountDue)} | Paid: ${formatCurrency(currencySymbol, bill.amountPaid)}")
                }
                appendLine("Baraye meherbani apna monthly bill jald ada kar dein taake internet service bina rukawat chalti rahe. Shukriya!")
                if (supportPhone.isNotBlank()) {
                    appendLine("Helpline: $supportPhone")
                }
            }.trim()

            ReminderLanguage.URDU -> buildString {
                appendLine("السلام علیکم *${bill.clientName}*،")
                appendLine("*$company* کی جانب سے ماہانہ انٹرنیٹ بل کی یاد دہانی:")
                appendLine("آپ کا *$monthLabel* کا انٹرنیٹ بل مبلغ *$amountFormatted* واجب الادا ہے۔")
                appendLine("پیکج: $pkgLine")
                if (bill.amountPaid > 0L) {
                    appendLine("کل بل: ${formatCurrency(currencySymbol, bill.amountDue)} | ادا شدہ: ${formatCurrency(currencySymbol, bill.amountPaid)}")
                }
                appendLine("براہِ کرم اپنا بل جلد ادا کر دیں تاکہ آپ کی انٹرنیٹ سروس بلا تعطل جاری رہے۔ شکریہ!")
                if (supportPhone.isNotBlank()) {
                    appendLine("ہیلپ لائن: $supportPhone")
                }
            }.trim()

            ReminderLanguage.ENGLISH -> buildString {
                appendLine("Hello *${bill.clientName}*,")
                appendLine("Payment reminder from *$company*:")
                appendLine("Your internet bill for *$monthLabel* (*$amountFormatted*) is currently pending.")
                appendLine("Package: $pkgLine")
                if (bill.amountPaid > 0L) {
                    appendLine("Total Bill: ${formatCurrency(currencySymbol, bill.amountDue)} | Paid: ${formatCurrency(currencySymbol, bill.amountPaid)}")
                }
                appendLine("Kindly clear your dues at your earliest convenience for uninterrupted service. Thank you!")
                if (supportPhone.isNotBlank()) {
                    appendLine("Support: $supportPhone")
                }
            }.trim()
        }
    }
}

enum class ReminderLanguage(val label: String) {
    ROMAN_URDU("Roman Urdu"),
    URDU("اردو"),
    ENGLISH("English")
}
