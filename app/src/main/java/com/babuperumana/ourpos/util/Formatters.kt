package com.babuperumana.ourpos.util

import android.net.Uri
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Formatters {
    private val priceFmt = DecimalFormat("#,##0.00")
    private val qtyFmt = DecimalFormat("#.##")
    private val dateTimeFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    private val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    fun money(amount: Double, currency: String = "₹"): String {
        val sign = if (amount < -0.005) "-" else ""
        return "$sign$currency${priceFmt.format(kotlin.math.abs(amount))}"
    }

    fun qty(q: Double): String = qtyFmt.format(q)

    fun dateTime(ms: Long): String = dateTimeFmt.format(Date(ms))

    fun date(ms: Long): String = dateFmt.format(Date(ms))

    fun parseDouble(text: String?, fallback: Double = 0.0): Double =
        text?.trim()?.toDoubleOrNull() ?: fallback

    fun buildUpiUri(upiId: String, payeeName: String, amount: Double, note: String): String {
        val builder = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", upiId.trim())
            .appendQueryParameter("pn", payeeName.ifBlank { "Store" })
            .appendQueryParameter("cu", "INR")
        if (amount > 0) {
            builder.appendQueryParameter("am", String.format(Locale.US, "%.2f", amount))
        }
        if (note.isNotBlank()) {
            builder.appendQueryParameter("tn", note)
        }
        return builder.build().toString()
    }

    fun todayRange(): Pair<Long, Long> {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_MONTH, 1)
        return start to (cal.timeInMillis - 1)
    }

    fun weekRange(): Pair<Long, Long> {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_MONTH, -6)
        return cal.timeInMillis to System.currentTimeMillis()
    }

    fun monthRange(): Pair<Long, Long> {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis to System.currentTimeMillis()
    }
}
