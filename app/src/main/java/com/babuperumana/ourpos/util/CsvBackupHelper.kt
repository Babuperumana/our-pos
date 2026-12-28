package com.babuperumana.ourpos.util

import android.content.Context
import android.net.Uri
import com.babuperumana.ourpos.data.PosDatabaseHelper
import com.babuperumana.ourpos.data.Product
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader

object CsvBackupHelper {

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun exportProductsCsv(context: Context, db: PosDatabaseHelper): File {
        val file = File(context.cacheDir, "exports/products_${System.currentTimeMillis()}.csv")
            .apply { parentFile?.mkdirs() }
        FileOutputStream(file).use { out ->
            out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())) // UTF-8 BOM for Excel
            val sb = StringBuilder()
            sb.appendLine("Name,SKU,Barcode,Category,Unit,CostPrice,SellingPrice,MRP,TaxPercent,StockQty,LowStockAlert")
            db.getProducts().forEach { p ->
                sb.appendLine(
                    listOf(
                        csvEscape(p.name),
                        csvEscape(p.sku),
                        csvEscape(p.barcode),
                        csvEscape(p.categoryName),
                        csvEscape(p.unit),
                        p.costPrice,
                        p.sellingPrice,
                        p.mrp,
                        p.taxPercent,
                        p.stockQty,
                        p.lowStockAlert
                    ).joinToString(",")
                )
            }
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
        }
        return file
    }

    fun exportSalesCsv(context: Context, db: PosDatabaseHelper): File {
        val file = File(context.cacheDir, "exports/sales_${System.currentTimeMillis()}.csv")
            .apply { parentFile?.mkdirs() }
        FileOutputStream(file).use { out ->
            out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            val sb = StringBuilder()
            sb.appendLine("InvoiceNo,Date,Customer,PaymentMode,Status,Subtotal,Discount,Tax,Total,Paid")
            db.getSales(limit = 1000).forEach { s ->
                sb.appendLine(
                    listOf(
                        csvEscape(s.invoiceNo),
                        csvEscape(Formatters.dateTime(s.createdAt)),
                        csvEscape(s.customerName),
                        csvEscape(s.paymentMode),
                        csvEscape(s.status),
                        s.subtotal,
                        s.discountAmount,
                        s.taxAmount,
                        s.totalAmount,
                        s.paidAmount
                    ).joinToString(",")
                )
            }
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
        }
        return file
    }

    fun importProductsFromCsvUri(context: Context, uri: Uri, db: PosDatabaseHelper): Int {
        var count = 0
        val categories = db.getCategories().associateBy { it.name.lowercase() }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                var isHeader = true
                reader.forEachLine { rawLine ->
                    val line = rawLine.trimStart('\uFEFF').trim()
                    if (line.isBlank()) return@forEachLine
                    if (isHeader) {
                        isHeader = false
                        if (line.lowercase().startsWith("name")) return@forEachLine
                    }
                    val cols = parseCsvLine(line)
                    if (cols.isEmpty() || cols[0].isBlank()) return@forEachLine
                    val catName = cols.getOrNull(3)?.trim().orEmpty()
                    val catId = categories[catName.lowercase()]?.id ?: 1L
                    val product = Product(
                        name = cols[0].trim(),
                        sku = cols.getOrNull(1)?.trim().orEmpty(),
                        barcode = cols.getOrNull(2)?.trim().orEmpty(),
                        categoryId = catId,
                        unit = cols.getOrNull(4)?.trim()?.ifBlank { "Pcs" } ?: "Pcs",
                        costPrice = cols.getOrNull(5)?.toDoubleOrNull() ?: 0.0,
                        sellingPrice = cols.getOrNull(6)?.toDoubleOrNull() ?: 0.0,
                        mrp = cols.getOrNull(7)?.toDoubleOrNull() ?: 0.0,
                        taxPercent = cols.getOrNull(8)?.toDoubleOrNull() ?: 0.0,
                        stockQty = cols.getOrNull(9)?.toDoubleOrNull() ?: 0.0,
                        lowStockAlert = cols.getOrNull(10)?.toDoubleOrNull() ?: 5.0
                    )
                    if (db.saveProduct(product) > 0) count++
                }
            }
        }
        return count
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    result.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        result.add(cur.toString())
        return result
    }

    fun exportDatabaseBackup(context: Context, db: PosDatabaseHelper): File {
        db.close()
        val dbFile = context.getDatabasePath(PosDatabaseHelper.DB_NAME)
        val outFile = File(context.cacheDir, "exports/OurPos_Backup_${System.currentTimeMillis()}.db")
            .apply { parentFile?.mkdirs() }
        FileInputStream(dbFile).use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        }
        return outFile
    }

    fun restoreDatabaseBackup(context: Context, uri: Uri, db: PosDatabaseHelper): Boolean {
        return try {
            db.close()
            val dbFile = context.getDatabasePath(PosDatabaseHelper.DB_NAME)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dbFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }
}
