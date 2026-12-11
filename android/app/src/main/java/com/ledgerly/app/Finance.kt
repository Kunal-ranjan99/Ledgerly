package com.ledgerly.app

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

fun JSONObject.s(key: String, fallback: String = ""): String = if (isNull(key)) fallback else optString(key, fallback)
fun JSONObject.n(key: String): Long = optLong(key, 0)
fun JSONObject.obj(key: String): JSONObject = optJSONObject(key) ?: JSONObject()
fun JSONObject.rows(key: String): List<JSONObject> = optJSONArray(key)?.objects() ?: emptyList()
fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
fun today(): String = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()
fun title(value: String): String = value.replace('_', ' ').split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
fun rupees(paise: Long): String = NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply { maximumFractionDigits = 2; minimumFractionDigits = 0 }.format(BigDecimal.valueOf(paise, 2))
fun shortMoney(paise: Long): String {
    val value = BigDecimal.valueOf(paise, 2)
    val divisor = when { value.abs() >= BigDecimal("10000000") -> BigDecimal("10000000"); value.abs() >= BigDecimal("100000") -> BigDecimal("100000"); else -> return rupees(paise) }
    return "₹${value.divide(divisor, 2, RoundingMode.HALF_UP)} ${if(divisor == BigDecimal("10000000")) "Cr" else "L"}"
}
fun moneyInput(value: String, allowZero: Boolean = false): Long {
    require(Regex("\\d+(\\.\\d{1,2})?").matches(value.trim())) { "Use a positive amount with at most two decimal places." }
    val result = try { BigDecimal(value.trim()).movePointRight(2).longValueExact() } catch(_: ArithmeticException) { throw IllegalArgumentException("Amount is too large.") }
    require(result in (if(allowZero) 0L else 1L)..100_000_000_000_000L) { "Enter an amount within the supported range." }
    return result
}
fun dateInput(value: String, future: Boolean = false): String {
    val parsed = try { LocalDate.parse(value) } catch(_: Exception) { throw IllegalArgumentException("Choose a valid date.") }
    require(parsed.toString() == value) { "Choose a valid date." }
    require(future || value <= today()) { "Financial entries cannot be in the future." }
    return value
}
val entryKinds = linkedMapOf("receipt" to "Customer receipt", "invoice" to "Income / invoice", "advance" to "Customer advance", "apply_advance" to "Apply advance", "expense" to "Paid expense", "bill" to "Supplier bill", "pay_bill" to "Pay supplier", "drawdown" to "New borrowing", "repayment" to "Loan repayment", "transfer" to "Account transfer", "capital" to "Owner contribution", "withdrawal" to "Owner withdrawal", "opening_cash" to "Opening cash", "opening_loan" to "Opening loan", "opening_receivable" to "Opening customer dues", "opening_payable" to "Opening supplier dues")
val incomingKinds = setOf("receipt", "advance", "drawdown", "capital", "opening_cash")
val outgoingKinds = setOf("expense", "pay_bill", "repayment", "withdrawal")
