package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class BackupPayload(
    val profile: ProviderProfile?,
    val clients: List<IspClient>,
    val bills: List<MonthlyBill>,
    val receipts: List<PaymentReceipt>
)

object BackupJsonHelper {

    private val validIdRegex = Regex("^[a-zA-Z0-9_\\-]+$")
    private val validMonthRegex = Regex("^20[0-9]{2}-(0[1-9]|1[0-2])$")

    fun defaultBackupFilename(): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "fly_eagle_net_backup_$dateStr.json"
    }

    fun exportToJson(
        profile: ProviderProfile,
        clients: List<IspClient>,
        bills: List<MonthlyBill>,
        receipts: List<PaymentReceipt>
    ): String {
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        val root = JSONObject().apply {
            put("app", "Fly Eagle Net")
            put("schemaVersion", 1)
            put("exportedAt", isoFormatter.format(Date()))
            put(
                "profile",
                JSONObject().apply {
                    put("businessName", profile.businessName)
                    put("supportPhone", profile.supportPhone)
                    put("currencySymbol", profile.currencySymbol)
                    put("activeBillingMonth", profile.activeBillingMonth)
                    put("receiptFooterNote", profile.receiptFooterNote)
                }
            )
            put(
                "clients",
                JSONArray().apply {
                    clients.forEach { c ->
                        put(
                            JSONObject().apply {
                                put("id", c.id)
                                put("fullName", c.fullName)
                                put("phone", c.phone)
                                put("address", c.address)
                                put("connectionId", c.connectionId)
                                put("packageName", c.packageName)
                                put("monthlyFee", c.monthlyFee)
                                put("dueDay", c.dueDay)
                                put("status", c.status)
                                put("notes", c.notes)
                            }
                        )
                    }
                }
            )
            put(
                "bills",
                JSONArray().apply {
                    bills.forEach { b ->
                        put(
                            JSONObject().apply {
                                put("id", b.id)
                                put("clientId", b.clientId)
                                put("clientName", b.clientName)
                                put("clientPhone", b.clientPhone)
                                put("connectionId", b.connectionId)
                                put("packageName", b.packageName)
                                put("billingMonth", b.billingMonth)
                                put("amountDue", b.amountDue)
                                put("amountPaid", b.amountPaid)
                                put("status", b.status)
                                put("receiptNumber", b.receiptNumber)
                                put("paymentMethod", b.paymentMethod)
                                put("paidDateLabel", b.paidDateLabel)
                                put("notes", b.notes)
                            }
                        )
                    }
                }
            )
            put(
                "receipts",
                JSONArray().apply {
                    receipts.forEach { r ->
                        put(
                            JSONObject().apply {
                                put("id", r.id)
                                put("billId", r.billId)
                                put("clientId", r.clientId)
                                put("clientName", r.clientName)
                                put("clientPhone", r.clientPhone)
                                put("connectionId", r.connectionId)
                                put("packageName", r.packageName)
                                put("billingMonth", r.billingMonth)
                                put("receiptNumber", r.receiptNumber)
                                put("amountPaid", r.amountPaid)
                                put("billTotal", r.billTotal)
                                put("remainingBalance", r.remainingBalance)
                                put("paymentMethod", r.paymentMethod)
                                put("paidDateLabel", r.paidDateLabel)
                                put("notes", r.notes)
                            }
                        )
                    }
                }
            )
        }
        return root.toString(2)
    }

    fun parseFromJson(jsonText: String): Result<BackupPayload> = runCatching {
        val trimmed = jsonText.trim()
        require(trimmed.isNotEmpty()) { "Selected file is empty." }
        val root = JSONObject(trimmed)
        require(
            root.has("clients") || root.has("bills") || root.has("receipts") || root.has("profile")
        ) {
            "This JSON file is not a valid Fly Eagle Net backup."
        }

        val profileObj = root.optJSONObject("profile")
        val profile = if (profileObj != null) {
            val rawMonth = profileObj.optString("activeBillingMonth", "").trim()
            val safeMonth = if (validMonthRegex.matches(rawMonth)) rawMonth else BillingFormatter.currentYearMonth()
            ProviderProfile(
                businessName = profileObj.optString("businessName", "Fly Eagle Net").trim().take(80).ifBlank { "Fly Eagle Net" },
                supportPhone = profileObj.optString("supportPhone", "").trim().take(30),
                currencySymbol = profileObj.optString("currencySymbol", "Rs.").trim().take(10).ifBlank { "Rs." },
                activeBillingMonth = safeMonth,
                receiptFooterNote = profileObj.optString("receiptFooterNote", "").trim().take(160)
            )
        } else null

        val clients = mutableListOf<IspClient>()
        val clientsArr = root.optJSONArray("clients") ?: JSONArray()
        for (i in 0 until clientsArr.length()) {
            val obj = clientsArr.optJSONObject(i) ?: continue
            val name = obj.optString("fullName", "").trim().take(80)
            val pkg = obj.optString("packageName", "").trim().take(60)
            if (name.isEmpty() || pkg.isEmpty()) continue
            val id = sanitizeId(obj.optString("id", ""))
            clients += IspClient(
                id = id,
                fullName = name,
                phone = obj.optString("phone", "").trim().take(30),
                address = obj.optString("address", "").trim().take(140),
                connectionId = obj.optString("connectionId", "").trim().take(40),
                packageName = pkg,
                monthlyFee = obj.optLong("monthlyFee", 0L).coerceIn(0L, 10_000_000L),
                dueDay = obj.optLong("dueDay", 10L).coerceIn(1L, 31L),
                status = ClientStatus.fromRaw(obj.optString("status", ClientStatus.ACTIVE.name)).name,
                notes = obj.optString("notes", "").trim().take(300)
            )
        }

        val bills = mutableListOf<MonthlyBill>()
        val billsArr = root.optJSONArray("bills") ?: JSONArray()
        for (i in 0 until billsArr.length()) {
            val obj = billsArr.optJSONObject(i) ?: continue
            val clientId = obj.optString("clientId", "").trim()
            val clientName = obj.optString("clientName", "").trim().take(80)
            val pkg = obj.optString("packageName", "").trim().take(60)
            val month = obj.optString("billingMonth", "").trim()
            if (!isSafeId(clientId) || clientName.isEmpty() || pkg.isEmpty() || !validMonthRegex.matches(month)) continue

            val amountDue = obj.optLong("amountDue", 0L).coerceIn(0L, 10_000_000L)
            val rawPaid = obj.optLong("amountPaid", 0L).coerceIn(0L, amountDue)
            val resolvedStatus = when {
                rawPaid <= 0L -> BillStatus.UNPAID
                rawPaid >= amountDue -> BillStatus.PAID
                else -> BillStatus.PARTIAL
            }
            val safePaid = when (resolvedStatus) {
                BillStatus.UNPAID -> 0L
                BillStatus.PAID -> amountDue
                BillStatus.PARTIAL -> rawPaid
            }
            bills += MonthlyBill(
                id = sanitizeId(obj.optString("id", "")),
                clientId = clientId,
                clientName = clientName,
                clientPhone = obj.optString("clientPhone", "").trim().take(30),
                connectionId = obj.optString("connectionId", "").trim().take(40),
                packageName = pkg,
                billingMonth = month,
                amountDue = amountDue,
                amountPaid = safePaid,
                status = resolvedStatus.name,
                receiptNumber = obj.optString("receiptNumber", "").trim().take(40),
                paymentMethod = obj.optString("paymentMethod", "").trim().take(30),
                paidDateLabel = obj.optString("paidDateLabel", "").trim().take(30),
                notes = obj.optString("notes", "").trim().take(300)
            )
        }

        val receipts = mutableListOf<PaymentReceipt>()
        val receiptsArr = root.optJSONArray("receipts") ?: JSONArray()
        for (i in 0 until receiptsArr.length()) {
            val obj = receiptsArr.optJSONObject(i) ?: continue
            val billId = obj.optString("billId", "").trim()
            val clientId = obj.optString("clientId", "").trim()
            val clientName = obj.optString("clientName", "").trim().take(80)
            val pkg = obj.optString("packageName", "").trim().take(60)
            val month = obj.optString("billingMonth", "").trim()
            val amountPaid = obj.optLong("amountPaid", 0L).coerceIn(0L, 10_000_000L)
            if (!isSafeId(billId) || !isSafeId(clientId) || clientName.isEmpty() || pkg.isEmpty() ||
                !validMonthRegex.matches(month) || amountPaid <= 0L
            ) continue

            receipts += PaymentReceipt(
                id = sanitizeId(obj.optString("id", "")),
                billId = billId,
                clientId = clientId,
                clientName = clientName,
                clientPhone = obj.optString("clientPhone", "").trim().take(30),
                connectionId = obj.optString("connectionId", "").trim().take(40),
                packageName = pkg,
                billingMonth = month,
                receiptNumber = obj.optString("receiptNumber", "").trim().take(40).ifBlank { "RCP-${month.replace("-", "")}" },
                amountPaid = amountPaid,
                billTotal = obj.optLong("billTotal", amountPaid).coerceIn(0L, 10_000_000L),
                remainingBalance = obj.optLong("remainingBalance", 0L).coerceIn(0L, 10_000_000L),
                paymentMethod = obj.optString("paymentMethod", "Cash").trim().take(30).ifBlank { "Cash" },
                paidDateLabel = obj.optString("paidDateLabel", "").trim().take(30).ifBlank { BillingFormatter.todayDateLabel() },
                notes = obj.optString("notes", "").trim().take(200)
            )
        }

        BackupPayload(
            profile = profile,
            clients = clients,
            bills = bills,
            receipts = receipts
        )
    }

    private fun isSafeId(raw: String): Boolean =
        raw.length in 1..128 && validIdRegex.matches(raw)

    private fun sanitizeId(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return cleaned.ifBlank { UUID.randomUUID().toString() }
    }
}
