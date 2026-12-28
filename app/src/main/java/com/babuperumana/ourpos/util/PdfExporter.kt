package com.babuperumana.ourpos.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.babuperumana.ourpos.data.ReportSummary
import com.babuperumana.ourpos.data.Sale
import com.babuperumana.ourpos.data.StoreSettings
import java.io.File
import java.io.FileOutputStream

object PdfExporter {

    fun exportInvoicePdf(context: Context, sale: Sale, settings: StoreSettings): File {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val c: Canvas = page.canvas

        val titlePaint = Paint().apply {
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            color = Color.BLACK
        }
        val boldPaint = Paint().apply {
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            color = Color.BLACK
        }
        val textPaint = Paint().apply {
            textSize = 11f
            color = Color.DKGRAY
        }
        val rightPaint = Paint(textPaint).apply { textAlign = Paint.Align.RIGHT }
        val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 1f }

        var y = 50f
        c.drawText(settings.storeName, 40f, y, titlePaint)
        y += 18f
        if (settings.address.isNotBlank()) {
            c.drawText(settings.address, 40f, y, textPaint); y += 15f
        }
        if (settings.phone.isNotBlank()) {
            c.drawText("Phone: ${settings.phone}", 40f, y, textPaint); y += 15f
        }
        if (settings.gstin.isNotBlank()) {
            c.drawText("GSTIN: ${settings.gstin}", 40f, y, textPaint); y += 15f
        }

        y += 8f
        c.drawLine(40f, y, 555f, y, linePaint)
        y += 20f

        c.drawText("INVOICE: ${sale.invoiceNo}", 40f, y, boldPaint)
        c.drawText(Formatters.dateTime(sale.createdAt), 555f, y, rightPaint)
        y += 16f
        c.drawText("Customer: ${sale.customerName}", 40f, y, textPaint)
        c.drawText("Payment: ${sale.paymentMode}", 555f, y, rightPaint)
        y += 18f
        c.drawLine(40f, y, 555f, y, linePaint)
        y += 18f

        c.drawText("Item", 40f, y, boldPaint)
        c.drawText("Qty", 340f, y, boldPaint)
        c.drawText("Rate", 420f, y, boldPaint)
        c.drawText("Amount", 555f, y, Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT })
        y += 10f
        c.drawLine(40f, y, 555f, y, linePaint)
        y += 18f

        val cur = settings.currencySymbol
        sale.items.forEach { item ->
            if (y > 760f) return@forEach
            c.drawText(item.productName.take(36), 40f, y, textPaint)
            c.drawText("${Formatters.qty(item.qty)} ${item.unit}", 340f, y, textPaint)
            c.drawText(Formatters.money(item.unitPrice, cur), 420f, y, textPaint)
            c.drawText(Formatters.money(item.lineTotal, cur), 555f, y, rightPaint)
            y += 18f
        }

        y += 8f
        c.drawLine(40f, y, 555f, y, linePaint)
        y += 20f
        c.drawText("Subtotal", 380f, y, textPaint)
        c.drawText(Formatters.money(sale.subtotal, cur), 555f, y, rightPaint)
        y += 16f
        if (sale.discountAmount > 0.005) {
            c.drawText("Discount", 380f, y, textPaint)
            c.drawText("-${Formatters.money(sale.discountAmount, cur)}", 555f, y, rightPaint)
            y += 16f
        }
        if (sale.taxAmount > 0.005) {
            c.drawText("Tax / GST", 380f, y, textPaint)
            c.drawText(Formatters.money(sale.taxAmount, cur), 555f, y, rightPaint)
            y += 16f
        }
        c.drawText("GRAND TOTAL", 380f, y, boldPaint)
        c.drawText(Formatters.money(sale.totalAmount, cur), 555f, y, Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT })

        if (settings.upiId.isNotBlank() && sale.totalAmount > 0) {
            val uri = Formatters.buildUpiUri(settings.upiId, settings.upiName.ifBlank { settings.storeName }, sale.totalAmount, sale.invoiceNo)
            QrGenerator.generateQrBitmap(uri, 140)?.let { qr ->
                c.drawBitmap(qr, 40f, y - 20f, null)
                c.drawText("Scan to Pay: ${settings.upiId}", 40f, y + 135f, textPaint)
            }
        }

        doc.finishPage(page)
        val outFile = File(context.cacheDir, "exports/${sale.invoiceNo}.pdf").apply { parentFile?.mkdirs() }
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun exportReportPdf(context: Context, title: String, period: String, summary: ReportSummary, settings: StoreSettings): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val c = page.canvas
        val h1 = Paint().apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK }
        val bold = Paint().apply { textSize = 13f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK }
        val txt = Paint().apply { textSize = 12f; color = Color.DKGRAY }
        val right = Paint(txt).apply { textAlign = Paint.Align.RIGHT }
        val cur = settings.currencySymbol

        var y = 50f
        c.drawText("${settings.storeName} - $title", 40f, y, h1); y += 20f
        c.drawText("Period: $period", 40f, y, txt); y += 30f

        val rows = listOf(
            "Total Invoices" to summary.invoiceCount.toString(),
            "Gross Sales" to Formatters.money(summary.grossSales, cur),
            "Discounts Given" to Formatters.money(summary.totalDiscounts, cur),
            "Tax Collected" to Formatters.money(summary.taxCollected, cur),
            "Sales Returns" to Formatters.money(summary.salesReturns, cur),
            "Cost of Goods Sold (COGS)" to Formatters.money(summary.cogs, cur),
            "Gross Profit" to Formatters.money(summary.grossProfit, cur),
            "Total Expenses" to Formatters.money(summary.totalExpenses, cur),
            "NET PROFIT / LOSS" to Formatters.money(summary.netProfit, cur),
            "Cash Sales" to Formatters.money(summary.cashSales, cur),
            "UPI Sales" to Formatters.money(summary.upiSales, cur),
            "Card Sales" to Formatters.money(summary.cardSales, cur),
            "Credit Sales" to Formatters.money(summary.creditSales, cur),
            "Total Purchases" to Formatters.money(summary.totalPurchases, cur),
            "Stock Value (Cost)" to Formatters.money(summary.stockValuationCost, cur),
            "Stock Value (Selling)" to Formatters.money(summary.stockValuationSell, cur)
        )
        rows.forEachIndexed { idx, (k, v) ->
            val p = if (k.contains("NET PROFIT")) bold else txt
            val rp = if (k.contains("NET PROFIT")) Paint(bold).apply { textAlign = Paint.Align.RIGHT } else right
            c.drawText(k, 40f, y, p)
            c.drawText(v, 540f, y, rp)
            y += if (idx == 8) 28f else 22f
        }

        doc.finishPage(page)
        val outFile = File(context.cacheDir, "exports/Report_${System.currentTimeMillis()}.pdf").apply { parentFile?.mkdirs() }
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun buildTextReceipt(sale: Sale, settings: StoreSettings): String {
        val cur = settings.currencySymbol
        return buildString {
            appendLine("*${settings.storeName}*")
            if (settings.phone.isNotBlank()) appendLine("Ph: ${settings.phone}")
            appendLine("Bill: ${sale.invoiceNo} | ${Formatters.dateTime(sale.createdAt)}")
            appendLine("Customer: ${sale.customerName} (${sale.paymentMode})")
            appendLine("----------------------")
            sale.items.forEach {
                appendLine("${it.productName} x${Formatters.qty(it.qty)} ${it.unit} = ${Formatters.money(it.lineTotal, cur)}")
            }
            appendLine("----------------------")
            if (sale.discountAmount > 0.005) appendLine("Discount: -${Formatters.money(sale.discountAmount, cur)}")
            if (sale.taxAmount > 0.005) appendLine("Tax: ${Formatters.money(sale.taxAmount, cur)}")
            appendLine("*Total: ${Formatters.money(sale.totalAmount, cur)}*")
            if (settings.upiId.isNotBlank()) {
                appendLine("UPI: ${settings.upiId}")
            }
            if (settings.receiptFooter.isNotBlank()) appendLine(settings.receiptFooter)
        }
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun shareText(context: Context, text: String, chooserTitle: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
