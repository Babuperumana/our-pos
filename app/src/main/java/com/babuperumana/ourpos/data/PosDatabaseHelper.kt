package com.babuperumana.ourpos.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PosDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        const val DB_NAME = "litepos.db"
        const val DB_VERSION = 1

        val DEFAULT_UNITS = listOf("Pcs", "Kg", "g", "Ltr", "ml", "Box", "Pack", "Dozen", "Mtr")
        val DEFAULT_EXPENSE_CATEGORIES = listOf(
            "Rent", "Electricity", "Salary", "Transport", "Packaging", "Maintenance", "Other"
        )
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE store_settings (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                store_name TEXT NOT NULL,
                tagline TEXT NOT NULL,
                phone TEXT NOT NULL,
                email TEXT NOT NULL,
                address TEXT NOT NULL,
                gstin TEXT NOT NULL,
                upi_id TEXT NOT NULL,
                upi_name TEXT NOT NULL,
                currency_symbol TEXT NOT NULL,
                tax_inclusive INTEGER NOT NULL DEFAULT 1,
                receipt_footer TEXT NOT NULL,
                printer_type TEXT NOT NULL,
                printer_address TEXT NOT NULL,
                printer_port INTEGER NOT NULL DEFAULT 9100,
                paper_width_chars INTEGER NOT NULL DEFAULT 48,
                raster_print INTEGER NOT NULL DEFAULT 1,
                auto_print INTEGER NOT NULL DEFAULT 0,
                print_upi_qr INTEGER NOT NULL DEFAULT 1,
                app_language TEXT NOT NULL DEFAULT 'en'
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE categories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL UNIQUE,
                color_hex TEXT NOT NULL DEFAULT '#1565C0'
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE products (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                sku TEXT NOT NULL DEFAULT '',
                barcode TEXT NOT NULL DEFAULT '',
                category_id INTEGER NOT NULL DEFAULT 1,
                unit TEXT NOT NULL DEFAULT 'Pcs',
                cost_price REAL NOT NULL DEFAULT 0,
                selling_price REAL NOT NULL DEFAULT 0,
                mrp REAL NOT NULL DEFAULT 0,
                tax_percent REAL NOT NULL DEFAULT 0,
                stock_qty REAL NOT NULL DEFAULT 0,
                low_stock_alert REAL NOT NULL DEFAULT 5,
                image_path TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_products_barcode ON products(barcode)")
        db.execSQL("CREATE INDEX idx_products_name ON products(name)")

        db.execSQL(
            """
            CREATE TABLE stock_movements (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                product_id INTEGER NOT NULL,
                product_name TEXT NOT NULL,
                change_qty REAL NOT NULL,
                after_qty REAL NOT NULL,
                movement_type TEXT NOT NULL,
                ref_note TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_stock_product ON stock_movements(product_id)")

        db.execSQL(
            """
            CREATE TABLE customers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                phone TEXT NOT NULL DEFAULT '',
                email TEXT NOT NULL DEFAULT '',
                address TEXT NOT NULL DEFAULT '',
                gstin TEXT NOT NULL DEFAULT '',
                credit_balance REAL NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE suppliers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                phone TEXT NOT NULL DEFAULT '',
                email TEXT NOT NULL DEFAULT '',
                address TEXT NOT NULL DEFAULT '',
                gstin TEXT NOT NULL DEFAULT '',
                payable_balance REAL NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE sales (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                invoice_no TEXT NOT NULL UNIQUE,
                customer_id INTEGER,
                customer_name TEXT NOT NULL DEFAULT 'Walk-in',
                subtotal REAL NOT NULL DEFAULT 0,
                discount_amount REAL NOT NULL DEFAULT 0,
                tax_amount REAL NOT NULL DEFAULT 0,
                total_amount REAL NOT NULL DEFAULT 0,
                paid_amount REAL NOT NULL DEFAULT 0,
                change_amount REAL NOT NULL DEFAULT 0,
                payment_mode TEXT NOT NULL DEFAULT 'CASH',
                status TEXT NOT NULL DEFAULT 'COMPLETED',
                note TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_sales_created ON sales(created_at)")
        db.execSQL("CREATE INDEX idx_sales_status ON sales(status)")

        db.execSQL(
            """
            CREATE TABLE sale_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                sale_id INTEGER NOT NULL,
                product_id INTEGER NOT NULL,
                product_name TEXT NOT NULL,
                barcode TEXT NOT NULL DEFAULT '',
                unit TEXT NOT NULL DEFAULT 'Pcs',
                qty REAL NOT NULL,
                cost_price REAL NOT NULL DEFAULT 0,
                unit_price REAL NOT NULL,
                discount_percent REAL NOT NULL DEFAULT 0,
                tax_percent REAL NOT NULL DEFAULT 0,
                line_total REAL NOT NULL,
                FOREIGN KEY(sale_id) REFERENCES sales(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE purchases (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                bill_no TEXT NOT NULL UNIQUE,
                supplier_id INTEGER,
                supplier_name TEXT NOT NULL DEFAULT 'General Supplier',
                total_amount REAL NOT NULL DEFAULT 0,
                paid_amount REAL NOT NULL DEFAULT 0,
                payment_mode TEXT NOT NULL DEFAULT 'CASH',
                note TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE purchase_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                purchase_id INTEGER NOT NULL,
                product_id INTEGER NOT NULL,
                product_name TEXT NOT NULL,
                unit TEXT NOT NULL DEFAULT 'Pcs',
                qty REAL NOT NULL,
                cost_price REAL NOT NULL,
                line_total REAL NOT NULL,
                FOREIGN KEY(purchase_id) REFERENCES purchases(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE returns (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                return_no TEXT NOT NULL UNIQUE,
                return_type TEXT NOT NULL,
                ref_id INTEGER,
                ref_no TEXT NOT NULL DEFAULT '',
                party_id INTEGER,
                party_name TEXT NOT NULL DEFAULT '',
                total_amount REAL NOT NULL DEFAULT 0,
                refund_mode TEXT NOT NULL DEFAULT 'CASH',
                reason TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE return_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                return_id INTEGER NOT NULL,
                product_id INTEGER NOT NULL,
                product_name TEXT NOT NULL,
                unit TEXT NOT NULL DEFAULT 'Pcs',
                qty REAL NOT NULL,
                unit_price REAL NOT NULL,
                cost_price REAL NOT NULL DEFAULT 0,
                line_total REAL NOT NULL,
                FOREIGN KEY(return_id) REFERENCES returns(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE expenses (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                category TEXT NOT NULL DEFAULT 'General',
                amount REAL NOT NULL,
                payment_mode TEXT NOT NULL DEFAULT 'CASH',
                note TEXT NOT NULL DEFAULT '',
                expense_date INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        seedDefaults(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future migrations
    }

    private fun seedDefaults(db: SQLiteDatabase) {
        val s = StoreSettings()
        db.insert("store_settings", null, settingsToContentValues(s).apply { put("id", 1) })

        val defaultCategories = listOf(
            "General" to "#1565C0",
            "Groceries" to "#2E7D32",
            "Beverages" to "#00838F",
            "Snacks" to "#EF6C00",
            "Personal Care" to "#6A1B9A",
            "Stationery" to "#455A64"
        )
        defaultCategories.forEach { (name, color) ->
            db.insert("categories", null, ContentValues().apply {
                put("name", name)
                put("color_hex", color)
            })
        }
    }

    // region Store Settings
    fun getStoreSettings(): StoreSettings {
        readableDatabase.rawQuery("SELECT * FROM store_settings WHERE id = 1", null).use { c ->
            if (c.moveToFirst()) {
                return StoreSettings(
                    storeName = c.str("store_name"),
                    tagline = c.str("tagline"),
                    phone = c.str("phone"),
                    email = c.str("email"),
                    address = c.str("address"),
                    gstin = c.str("gstin"),
                    upiId = c.str("upi_id"),
                    upiName = c.str("upi_name"),
                    currencySymbol = c.str("currency_symbol", "₹"),
                    taxInclusive = c.int("tax_inclusive") == 1,
                    receiptFooter = c.str("receipt_footer"),
                    printerType = c.str("printer_type", "NONE"),
                    printerAddress = c.str("printer_address"),
                    printerPort = c.int("printer_port", 9100),
                    paperWidthChars = c.int("paper_width_chars", 48),
                    rasterPrint = c.int("raster_print", 1) == 1,
                    autoPrint = c.int("auto_print") == 1,
                    printUpiQr = c.int("print_upi_qr") == 1,
                    appLanguage = c.str("app_language", "en")
                )
            }
        }
        return StoreSettings()
    }

    fun saveStoreSettings(s: StoreSettings) {
        writableDatabase.update(
            "store_settings",
            settingsToContentValues(s),
            "id = 1",
            null
        )
    }

    private fun settingsToContentValues(s: StoreSettings) = ContentValues().apply {
        put("store_name", s.storeName)
        put("tagline", s.tagline)
        put("phone", s.phone)
        put("email", s.email)
        put("address", s.address)
        put("gstin", s.gstin)
        put("upi_id", s.upiId)
        put("upi_name", s.upiName)
        put("currency_symbol", s.currencySymbol)
        put("tax_inclusive", if (s.taxInclusive) 1 else 0)
        put("receipt_footer", s.receiptFooter)
        put("printer_type", s.printerType)
        put("printer_address", s.printerAddress)
        put("printer_port", s.printerPort)
        put("paper_width_chars", s.paperWidthChars)
        put("raster_print", if (s.rasterPrint) 1 else 0)
        put("auto_print", if (s.autoPrint) 1 else 0)
        put("print_upi_qr", if (s.printUpiQr) 1 else 0)
        put("app_language", s.appLanguage)
    }
    // endregion

    // region Categories
    fun getCategories(): List<Category> {
        val list = mutableListOf<Category>()
        readableDatabase.rawQuery("SELECT id, name, color_hex FROM categories ORDER BY id ASC", null).use { c ->
            while (c.moveToNext()) {
                list.add(Category(c.long("id"), c.str("name"), c.str("color_hex", "#1565C0")))
            }
        }
        return list
    }

    fun saveCategory(category: Category): Long {
        val cv = ContentValues().apply {
            put("name", category.name.trim())
            put("color_hex", category.colorHex)
        }
        return if (category.id == 0L) {
            writableDatabase.insertWithOnConflict("categories", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        } else {
            writableDatabase.update("categories", cv, "id = ?", arrayOf(category.id.toString()))
            category.id
        }
    }

    fun deleteCategory(id: Long): Boolean {
        if (id == 1L) return false
        val db = writableDatabase
        db.beginTransaction()
        return try {
            db.execSQL("UPDATE products SET category_id = 1 WHERE category_id = ?", arrayOf(id))
            val rows = db.delete("categories", "id = ?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
            rows > 0
        } finally {
            db.endTransaction()
        }
    }
    // endregion

    // region Products & Stock
    fun getProducts(
        query: String = "",
        categoryId: Long? = null,
        lowStockOnly: Boolean = false
    ): List<Product> {
        val args = mutableListOf<String>()
        val where = StringBuilder("WHERE 1=1")
        if (query.isNotBlank()) {
            where.append(" AND (p.name LIKE ? OR p.barcode LIKE ? OR p.sku LIKE ?)")
            val like = "%${query.trim()}%"
            args.add(like); args.add(like); args.add(like)
        }
        if (categoryId != null && categoryId > 0) {
            where.append(" AND p.category_id = ?")
            args.add(categoryId.toString())
        }
        if (lowStockOnly) {
            where.append(" AND p.stock_qty <= p.low_stock_alert")
        }

        val sql = """
            SELECT p.*, COALESCE(c.name, 'General') AS cat_name, COALESCE(c.color_hex, '#1565C0') AS cat_color
            FROM products p
            LEFT JOIN categories c ON p.category_id = c.id
            $where
            ORDER BY p.name COLLATE NOCASE ASC
        """.trimIndent()

        val list = mutableListOf<Product>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) list.add(cursorToProduct(c))
        }
        return list
    }

    fun getProductById(id: Long): Product? {
        val sql = """
            SELECT p.*, COALESCE(c.name, 'General') AS cat_name, COALESCE(c.color_hex, '#1565C0') AS cat_color
            FROM products p
            LEFT JOIN categories c ON p.category_id = c.id
            WHERE p.id = ?
        """.trimIndent()
        readableDatabase.rawQuery(sql, arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) return cursorToProduct(c)
        }
        return null
    }

    fun findProductByBarcode(barcode: String): Product? {
        if (barcode.isBlank()) return null
        val sql = """
            SELECT p.*, COALESCE(c.name, 'General') AS cat_name, COALESCE(c.color_hex, '#1565C0') AS cat_color
            FROM products p
            LEFT JOIN categories c ON p.category_id = c.id
            WHERE p.barcode = ? OR p.sku = ?
            LIMIT 1
        """.trimIndent()
        val trimmed = barcode.trim()
        readableDatabase.rawQuery(sql, arrayOf(trimmed, trimmed)).use { c ->
            if (c.moveToFirst()) return cursorToProduct(c)
        }
        return null
    }

    fun saveProduct(product: Product): Long {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("name", product.name.trim())
            put("sku", product.sku.trim())
            put("barcode", product.barcode.trim())
            put("category_id", product.categoryId)
            put("unit", product.unit)
            put("cost_price", product.costPrice)
            put("selling_price", product.sellingPrice)
            put("mrp", if (product.mrp > 0) product.mrp else product.sellingPrice)
            put("tax_percent", product.taxPercent)
            put("stock_qty", product.stockQty)
            put("low_stock_alert", product.lowStockAlert)
            put("image_path", product.imagePath)
        }
        return if (product.id == 0L) {
            cv.put("created_at", System.currentTimeMillis())
            db.beginTransaction()
            try {
                val id = db.insert("products", null, cv)
                if (id > 0 && product.stockQty != 0.0) {
                    insertStockMovement(db, id, product.name.trim(), product.stockQty, product.stockQty, "OPENING", "Initial stock")
                }
                db.setTransactionSuccessful()
                id
            } finally {
                db.endTransaction()
            }
        } else {
            val existing = getProductById(product.id)
            db.beginTransaction()
            try {
                db.update("products", cv, "id = ?", arrayOf(product.id.toString()))
                if (existing != null && existing.stockQty != product.stockQty) {
                    val delta = product.stockQty - existing.stockQty
                    insertStockMovement(db, product.id, product.name.trim(), delta, product.stockQty, "ADJUSTMENT", "Manual edit")
                }
                db.setTransactionSuccessful()
                product.id
            } finally {
                db.endTransaction()
            }
        }
    }

    fun deleteProduct(id: Long) {
        writableDatabase.delete("products", "id = ?", arrayOf(id.toString()))
    }

    fun adjustStock(productId: Long, deltaQty: Double, reason: String) {
        if (deltaQty == 0.0) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            var name = ""
            var currentQty = 0.0
            db.rawQuery("SELECT name, stock_qty FROM products WHERE id = ?", arrayOf(productId.toString())).use { c ->
                if (c.moveToFirst()) {
                    name = c.str("name")
                    currentQty = c.dbl("stock_qty")
                } else return
            }
            val newQty = (currentQty + deltaQty).coerceAtLeast(0.0)
            db.execSQL("UPDATE products SET stock_qty = ? WHERE id = ?", arrayOf(newQty, productId))
            insertStockMovement(db, productId, name, newQty - currentQty, newQty, "ADJUSTMENT", reason)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getStockMovements(productId: Long? = null, limit: Int = 100): List<StockMovement> {
        val args = mutableListOf<String>()
        val where = if (productId != null) {
            args.add(productId.toString())
            "WHERE product_id = ?"
        } else ""
        val sql = "SELECT * FROM stock_movements $where ORDER BY created_at DESC LIMIT $limit"
        val list = mutableListOf<StockMovement>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                list.add(
                    StockMovement(
                        id = c.long("id"),
                        productId = c.long("product_id"),
                        productName = c.str("product_name"),
                        changeQty = c.dbl("change_qty"),
                        afterQty = c.dbl("after_qty"),
                        movementType = c.str("movement_type"),
                        refNote = c.str("ref_note"),
                        createdAt = c.long("created_at")
                    )
                )
            }
        }
        return list
    }

    private fun insertStockMovement(
        db: SQLiteDatabase,
        productId: Long,
        productName: String,
        changeQty: Double,
        afterQty: Double,
        type: String,
        refNote: String
    ) {
        db.insert("stock_movements", null, ContentValues().apply {
            put("product_id", productId)
            put("product_name", productName)
            put("change_qty", changeQty)
            put("after_qty", afterQty)
            put("movement_type", type)
            put("ref_note", refNote)
            put("created_at", System.currentTimeMillis())
        })
    }

    private fun updateProductStockInTx(
        db: SQLiteDatabase,
        productId: Long,
        productName: String,
        deltaQty: Double,
        movementType: String,
        refNote: String
    ) {
        var current = 0.0
        var exists = false
        db.rawQuery("SELECT stock_qty FROM products WHERE id = ?", arrayOf(productId.toString())).use { c ->
            if (c.moveToFirst()) {
                exists = true
                current = c.dbl("stock_qty")
            }
        }
        if (!exists) return
        val after = (current + deltaQty).coerceAtLeast(0.0)
        db.execSQL("UPDATE products SET stock_qty = ? WHERE id = ?", arrayOf(after, productId))
        insertStockMovement(db, productId, productName, deltaQty, after, movementType, refNote)
    }

    private fun cursorToProduct(c: Cursor) = Product(
        id = c.long("id"),
        name = c.str("name"),
        sku = c.str("sku"),
        barcode = c.str("barcode"),
        categoryId = c.long("category_id"),
        categoryName = c.str("cat_name", "General"),
        categoryColor = c.str("cat_color", "#1565C0"),
        unit = c.str("unit", "Pcs"),
        costPrice = c.dbl("cost_price"),
        sellingPrice = c.dbl("selling_price"),
        mrp = c.dbl("mrp"),
        taxPercent = c.dbl("tax_percent"),
        stockQty = c.dbl("stock_qty"),
        lowStockAlert = c.dbl("low_stock_alert"),
        imagePath = c.str("image_path"),
        createdAt = c.long("created_at")
    )
    // endregion

    // region Customers & Suppliers
    fun getCustomers(query: String = ""): List<Customer> {
        val args = if (query.isNotBlank()) arrayOf("%${query.trim()}%", "%${query.trim()}%") else emptyArray()
        val where = if (query.isNotBlank()) "WHERE name LIKE ? OR phone LIKE ?" else ""
        val list = mutableListOf<Customer>()
        readableDatabase.rawQuery("SELECT * FROM customers $where ORDER BY name COLLATE NOCASE ASC", args).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Customer(
                        id = c.long("id"),
                        name = c.str("name"),
                        phone = c.str("phone"),
                        email = c.str("email"),
                        address = c.str("address"),
                        gstin = c.str("gstin"),
                        creditBalance = c.dbl("credit_balance"),
                        createdAt = c.long("created_at")
                    )
                )
            }
        }
        return list
    }

    fun saveCustomer(customer: Customer): Long {
        val cv = ContentValues().apply {
            put("name", customer.name.trim())
            put("phone", customer.phone.trim())
            put("email", customer.email.trim())
            put("address", customer.address.trim())
            put("gstin", customer.gstin.trim())
            put("credit_balance", customer.creditBalance)
        }
        return if (customer.id == 0L) {
            cv.put("created_at", System.currentTimeMillis())
            writableDatabase.insert("customers", null, cv)
        } else {
            writableDatabase.update("customers", cv, "id = ?", arrayOf(customer.id.toString()))
            customer.id
        }
    }

    fun deleteCustomer(id: Long) {
        writableDatabase.delete("customers", "id = ?", arrayOf(id.toString()))
    }

    fun recordCustomerCreditPayment(customerId: Long, amount: Double) {
        if (amount <= 0) return
        writableDatabase.execSQL(
            "UPDATE customers SET credit_balance = MAX(0, credit_balance - ?) WHERE id = ?",
            arrayOf(amount, customerId)
        )
    }

    fun getSuppliers(query: String = ""): List<Supplier> {
        val args = if (query.isNotBlank()) arrayOf("%${query.trim()}%", "%${query.trim()}%") else emptyArray()
        val where = if (query.isNotBlank()) "WHERE name LIKE ? OR phone LIKE ?" else ""
        val list = mutableListOf<Supplier>()
        readableDatabase.rawQuery("SELECT * FROM suppliers $where ORDER BY name COLLATE NOCASE ASC", args).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Supplier(
                        id = c.long("id"),
                        name = c.str("name"),
                        phone = c.str("phone"),
                        email = c.str("email"),
                        address = c.str("address"),
                        gstin = c.str("gstin"),
                        payableBalance = c.dbl("payable_balance"),
                        createdAt = c.long("created_at")
                    )
                )
            }
        }
        return list
    }

    fun saveSupplier(supplier: Supplier): Long {
        val cv = ContentValues().apply {
            put("name", supplier.name.trim())
            put("phone", supplier.phone.trim())
            put("email", supplier.email.trim())
            put("address", supplier.address.trim())
            put("gstin", supplier.gstin.trim())
            put("payable_balance", supplier.payableBalance)
        }
        return if (supplier.id == 0L) {
            cv.put("created_at", System.currentTimeMillis())
            writableDatabase.insert("suppliers", null, cv)
        } else {
            writableDatabase.update("suppliers", cv, "id = ?", arrayOf(supplier.id.toString()))
            supplier.id
        }
    }

    fun deleteSupplier(id: Long) {
        writableDatabase.delete("suppliers", "id = ?", arrayOf(id.toString()))
    }

    fun recordSupplierPayment(supplierId: Long, amount: Double) {
        if (amount <= 0) return
        writableDatabase.execSQL(
            "UPDATE suppliers SET payable_balance = MAX(0, payable_balance - ?) WHERE id = ?",
            arrayOf(amount, supplierId)
        )
    }
    // endregion

    // region Sales & Parked Bills
    fun nextDocumentNo(prefix: String, table: String): String {
        val datePart = SimpleDateFormat("yyMMdd", Locale.US).format(Date())
        var count = 0
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $table", null).use { c ->
            if (c.moveToFirst()) count = c.getInt(0)
        }
        return "$prefix-$datePart-${String.format(Locale.US, "%04d", count + 1)}"
    }

    fun saveSale(sale: Sale): Sale {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val invoiceNo = sale.invoiceNo.ifBlank { nextDocumentNo("INV", "sales") }
            val cv = ContentValues().apply {
                put("invoice_no", invoiceNo)
                if (sale.customerId != null) put("customer_id", sale.customerId) else putNull("customer_id")
                put("customer_name", sale.customerName.ifBlank { "Walk-in" })
                put("subtotal", sale.subtotal)
                put("discount_amount", sale.discountAmount)
                put("tax_amount", sale.taxAmount)
                put("total_amount", sale.totalAmount)
                put("paid_amount", sale.paidAmount)
                put("change_amount", sale.changeAmount)
                put("payment_mode", sale.paymentMode)
                put("status", sale.status)
                put("note", sale.note)
                put("created_at", sale.createdAt)
            }
            val saleId = if (sale.id == 0L) {
                db.insert("sales", null, cv)
            } else {
                db.update("sales", cv, "id = ?", arrayOf(sale.id.toString()))
                db.delete("sale_items", "sale_id = ?", arrayOf(sale.id.toString()))
                sale.id
            }

            sale.items.forEach { item ->
                db.insert("sale_items", null, ContentValues().apply {
                    put("sale_id", saleId)
                    put("product_id", item.productId)
                    put("product_name", item.productName)
                    put("barcode", item.barcode)
                    put("unit", item.unit)
                    put("qty", item.qty)
                    put("cost_price", item.costPrice)
                    put("unit_price", item.unitPrice)
                    put("discount_percent", item.discountPercent)
                    put("tax_percent", item.taxPercent)
                    put("line_total", item.lineTotal)
                })
                if (sale.status == "COMPLETED" && item.productId > 0) {
                    updateProductStockInTx(db, item.productId, item.productName, -item.qty, "SALE", invoiceNo)
                }
            }

            if (sale.status == "COMPLETED" && sale.customerId != null) {
                val due = (sale.totalAmount - sale.paidAmount).coerceAtLeast(0.0)
                if (due > 0.001) {
                    db.execSQL(
                        "UPDATE customers SET credit_balance = credit_balance + ? WHERE id = ?",
                        arrayOf(due, sale.customerId)
                    )
                }
            }

            db.setTransactionSuccessful()
            return sale.copy(id = saleId, invoiceNo = invoiceNo)
        } finally {
            db.endTransaction()
        }
    }

    fun getSales(statusFilter: String? = null, limit: Int = 150): List<Sale> {
        val args = mutableListOf<String>()
        val where = if (statusFilter != null) {
            args.add(statusFilter)
            "WHERE status = ?"
        } else ""
        val list = mutableListOf<Sale>()
        readableDatabase.rawQuery("SELECT * FROM sales $where ORDER BY created_at DESC LIMIT $limit", args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                val id = c.long("id")
                list.add(
                    Sale(
                        id = id,
                        invoiceNo = c.str("invoice_no"),
                        customerId = if (c.isNull(c.getColumnIndexOrThrow("customer_id"))) null else c.long("customer_id"),
                        customerName = c.str("customer_name", "Walk-in"),
                        subtotal = c.dbl("subtotal"),
                        discountAmount = c.dbl("discount_amount"),
                        taxAmount = c.dbl("tax_amount"),
                        totalAmount = c.dbl("total_amount"),
                        paidAmount = c.dbl("paid_amount"),
                        changeAmount = c.dbl("change_amount"),
                        paymentMode = c.str("payment_mode", "CASH"),
                        status = c.str("status", "COMPLETED"),
                        note = c.str("note"),
                        createdAt = c.long("created_at"),
                        items = getSaleItems(id)
                    )
                )
            }
        }
        return list
    }

    fun getSaleById(saleId: Long): Sale? {
        readableDatabase.rawQuery("SELECT * FROM sales WHERE id = ?", arrayOf(saleId.toString())).use { c ->
            if (c.moveToFirst()) {
                return Sale(
                    id = saleId,
                    invoiceNo = c.str("invoice_no"),
                    customerId = if (c.isNull(c.getColumnIndexOrThrow("customer_id"))) null else c.long("customer_id"),
                    customerName = c.str("customer_name", "Walk-in"),
                    subtotal = c.dbl("subtotal"),
                    discountAmount = c.dbl("discount_amount"),
                    taxAmount = c.dbl("tax_amount"),
                    totalAmount = c.dbl("total_amount"),
                    paidAmount = c.dbl("paid_amount"),
                    changeAmount = c.dbl("change_amount"),
                    paymentMode = c.str("payment_mode", "CASH"),
                    status = c.str("status", "COMPLETED"),
                    note = c.str("note"),
                    createdAt = c.long("created_at"),
                    items = getSaleItems(saleId)
                )
            }
        }
        return null
    }

    fun deleteParkedSale(saleId: Long) {
        writableDatabase.delete("sales", "id = ? AND status = 'PARKED'", arrayOf(saleId.toString()))
    }

    private fun getSaleItems(saleId: Long): List<SaleItem> {
        val list = mutableListOf<SaleItem>()
        readableDatabase.rawQuery("SELECT * FROM sale_items WHERE sale_id = ?", arrayOf(saleId.toString())).use { c ->
            while (c.moveToNext()) {
                list.add(
                    SaleItem(
                        id = c.long("id"),
                        saleId = saleId,
                        productId = c.long("product_id"),
                        productName = c.str("product_name"),
                        barcode = c.str("barcode"),
                        unit = c.str("unit", "Pcs"),
                        qty = c.dbl("qty"),
                        costPrice = c.dbl("cost_price"),
                        unitPrice = c.dbl("unit_price"),
                        discountPercent = c.dbl("discount_percent"),
                        taxPercent = c.dbl("tax_percent"),
                        lineTotal = c.dbl("line_total")
                    )
                )
            }
        }
        return list
    }
    // endregion

    // region Purchases
    fun savePurchase(purchase: Purchase): Purchase {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val billNo = purchase.billNo.ifBlank { nextDocumentNo("PUR", "purchases") }
            val purchaseId = db.insert("purchases", null, ContentValues().apply {
                put("bill_no", billNo)
                if (purchase.supplierId != null) put("supplier_id", purchase.supplierId) else putNull("supplier_id")
                put("supplier_name", purchase.supplierName.ifBlank { "General Supplier" })
                put("total_amount", purchase.totalAmount)
                put("paid_amount", purchase.paidAmount)
                put("payment_mode", purchase.paymentMode)
                put("note", purchase.note)
                put("created_at", purchase.createdAt)
            })

            purchase.items.forEach { item ->
                db.insert("purchase_items", null, ContentValues().apply {
                    put("purchase_id", purchaseId)
                    put("product_id", item.productId)
                    put("product_name", item.productName)
                    put("unit", item.unit)
                    put("qty", item.qty)
                    put("cost_price", item.costPrice)
                    put("line_total", item.lineTotal)
                })
                if (item.productId > 0) {
                    db.execSQL("UPDATE products SET cost_price = ? WHERE id = ?", arrayOf(item.costPrice, item.productId))
                    updateProductStockInTx(db, item.productId, item.productName, item.qty, "PURCHASE", billNo)
                }
            }

            if (purchase.supplierId != null) {
                val due = (purchase.totalAmount - purchase.paidAmount).coerceAtLeast(0.0)
                if (due > 0.001) {
                    db.execSQL(
                        "UPDATE suppliers SET payable_balance = payable_balance + ? WHERE id = ?",
                        arrayOf(due, purchase.supplierId)
                    )
                }
            }
            db.setTransactionSuccessful()
            return purchase.copy(id = purchaseId, billNo = billNo)
        } finally {
            db.endTransaction()
        }
    }

    fun getPurchases(limit: Int = 100): List<Purchase> {
        val list = mutableListOf<Purchase>()
        readableDatabase.rawQuery("SELECT * FROM purchases ORDER BY created_at DESC LIMIT $limit", null).use { c ->
            while (c.moveToNext()) {
                val id = c.long("id")
                list.add(
                    Purchase(
                        id = id,
                        billNo = c.str("bill_no"),
                        supplierId = if (c.isNull(c.getColumnIndexOrThrow("supplier_id"))) null else c.long("supplier_id"),
                        supplierName = c.str("supplier_name"),
                        totalAmount = c.dbl("total_amount"),
                        paidAmount = c.dbl("paid_amount"),
                        paymentMode = c.str("payment_mode"),
                        note = c.str("note"),
                        createdAt = c.long("created_at"),
                        items = getPurchaseItems(id)
                    )
                )
            }
        }
        return list
    }

    private fun getPurchaseItems(purchaseId: Long): List<PurchaseItem> {
        val list = mutableListOf<PurchaseItem>()
        readableDatabase.rawQuery("SELECT * FROM purchase_items WHERE purchase_id = ?", arrayOf(purchaseId.toString())).use { c ->
            while (c.moveToNext()) {
                list.add(
                    PurchaseItem(
                        id = c.long("id"),
                        purchaseId = purchaseId,
                        productId = c.long("product_id"),
                        productName = c.str("product_name"),
                        unit = c.str("unit", "Pcs"),
                        qty = c.dbl("qty"),
                        costPrice = c.dbl("cost_price"),
                        lineTotal = c.dbl("line_total")
                    )
                )
            }
        }
        return list
    }
    // endregion

    // region Returns
    fun saveReturn(record: ReturnRecord): ReturnRecord {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val prefix = if (record.returnType == "SALES_RETURN") "SRT" else "PRT"
            val returnNo = record.returnNo.ifBlank { nextDocumentNo(prefix, "returns") }
            val returnId = db.insert("returns", null, ContentValues().apply {
                put("return_no", returnNo)
                put("return_type", record.returnType)
                if (record.refId != null) put("ref_id", record.refId) else putNull("ref_id")
                put("ref_no", record.refNo)
                if (record.partyId != null) put("party_id", record.partyId) else putNull("party_id")
                put("party_name", record.partyName)
                put("total_amount", record.totalAmount)
                put("refund_mode", record.refundMode)
                put("reason", record.reason)
                put("created_at", record.createdAt)
            })

            record.items.forEach { item ->
                db.insert("return_items", null, ContentValues().apply {
                    put("return_id", returnId)
                    put("product_id", item.productId)
                    put("product_name", item.productName)
                    put("unit", item.unit)
                    put("qty", item.qty)
                    put("unit_price", item.unitPrice)
                    put("cost_price", item.costPrice)
                    put("line_total", item.lineTotal)
                })
                if (item.productId > 0) {
                    val delta = if (record.returnType == "SALES_RETURN") item.qty else -item.qty
                    updateProductStockInTx(db, item.productId, item.productName, delta, record.returnType, returnNo)
                }
            }

            if (record.returnType == "SALES_RETURN" && record.partyId != null && record.refundMode == "CREDIT_ADJUST") {
                db.execSQL(
                    "UPDATE customers SET credit_balance = MAX(0, credit_balance - ?) WHERE id = ?",
                    arrayOf(record.totalAmount, record.partyId)
                )
            } else if (record.returnType == "PURCHASE_RETURN" && record.partyId != null && record.refundMode == "CREDIT_ADJUST") {
                db.execSQL(
                    "UPDATE suppliers SET payable_balance = MAX(0, payable_balance - ?) WHERE id = ?",
                    arrayOf(record.totalAmount, record.partyId)
                )
            }

            db.setTransactionSuccessful()
            return record.copy(id = returnId, returnNo = returnNo)
        } finally {
            db.endTransaction()
        }
    }

    fun getReturns(limit: Int = 100): List<ReturnRecord> {
        val list = mutableListOf<ReturnRecord>()
        readableDatabase.rawQuery("SELECT * FROM returns ORDER BY created_at DESC LIMIT $limit", null).use { c ->
            while (c.moveToNext()) {
                val id = c.long("id")
                list.add(
                    ReturnRecord(
                        id = id,
                        returnNo = c.str("return_no"),
                        returnType = c.str("return_type"),
                        refId = if (c.isNull(c.getColumnIndexOrThrow("ref_id"))) null else c.long("ref_id"),
                        refNo = c.str("ref_no"),
                        partyId = if (c.isNull(c.getColumnIndexOrThrow("party_id"))) null else c.long("party_id"),
                        partyName = c.str("party_name"),
                        totalAmount = c.dbl("total_amount"),
                        refundMode = c.str("refund_mode"),
                        reason = c.str("reason"),
                        createdAt = c.long("created_at"),
                        items = getReturnItems(id)
                    )
                )
            }
        }
        return list
    }

    private fun getReturnItems(returnId: Long): List<ReturnItem> {
        val list = mutableListOf<ReturnItem>()
        readableDatabase.rawQuery("SELECT * FROM return_items WHERE return_id = ?", arrayOf(returnId.toString())).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ReturnItem(
                        id = c.long("id"),
                        returnId = returnId,
                        productId = c.long("product_id"),
                        productName = c.str("product_name"),
                        unit = c.str("unit", "Pcs"),
                        qty = c.dbl("qty"),
                        unitPrice = c.dbl("unit_price"),
                        costPrice = c.dbl("cost_price"),
                        lineTotal = c.dbl("line_total")
                    )
                )
            }
        }
        return list
    }
    // endregion

    // region Expenses
    fun saveExpense(expense: Expense): Long {
        val cv = ContentValues().apply {
            put("title", expense.title.trim())
            put("category", expense.category)
            put("amount", expense.amount)
            put("payment_mode", expense.paymentMode)
            put("note", expense.note.trim())
            put("expense_date", expense.expenseDate)
            put("created_at", expense.createdAt)
        }
        return writableDatabase.insert("expenses", null, cv)
    }

    fun getExpenses(fromMs: Long = 0L, toMs: Long = Long.MAX_VALUE): List<Expense> {
        val list = mutableListOf<Expense>()
        readableDatabase.rawQuery(
            "SELECT * FROM expenses WHERE expense_date BETWEEN ? AND ? ORDER BY expense_date DESC",
            arrayOf(fromMs.toString(), toMs.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Expense(
                        id = c.long("id"),
                        title = c.str("title"),
                        category = c.str("category"),
                        amount = c.dbl("amount"),
                        paymentMode = c.str("payment_mode"),
                        note = c.str("note"),
                        expenseDate = c.long("expense_date"),
                        createdAt = c.long("created_at")
                    )
                )
            }
        }
        return list
    }

    fun deleteExpense(id: Long) {
        writableDatabase.delete("expenses", "id = ?", arrayOf(id.toString()))
    }
    // endregion

    // region Reports & Analytics
    fun getReportSummary(fromMs: Long, toMs: Long): ReportSummary {
        val db = readableDatabase
        var invoiceCount = 0
        var grossSales = 0.0
        var discounts = 0.0
        var taxCollected = 0.0
        var cashSales = 0.0
        var upiSales = 0.0
        var cardSales = 0.0
        var creditSales = 0.0

        db.rawQuery(
            """
            SELECT COUNT(*), COALESCE(SUM(total_amount),0), COALESCE(SUM(discount_amount),0),
                   COALESCE(SUM(tax_amount),0),
                   COALESCE(SUM(CASE WHEN payment_mode='CASH' THEN total_amount ELSE 0 END),0),
                   COALESCE(SUM(CASE WHEN payment_mode='UPI' THEN total_amount ELSE 0 END),0),
                   COALESCE(SUM(CASE WHEN payment_mode='CARD' THEN total_amount ELSE 0 END),0),
                   COALESCE(SUM(CASE WHEN payment_mode='CREDIT' THEN total_amount ELSE 0 END),0)
            FROM sales
            WHERE status='COMPLETED' AND created_at BETWEEN ? AND ?
            """.trimIndent(),
            arrayOf(fromMs.toString(), toMs.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                invoiceCount = c.getInt(0)
                grossSales = c.getDouble(1)
                discounts = c.getDouble(2)
                taxCollected = c.getDouble(3)
                cashSales = c.getDouble(4)
                upiSales = c.getDouble(5)
                cardSales = c.getDouble(6)
                creditSales = c.getDouble(7)
            }
        }

        var cogs = 0.0
        db.rawQuery(
            """
            SELECT COALESCE(SUM(si.qty * si.cost_price), 0)
            FROM sale_items si
            INNER JOIN sales s ON si.sale_id = s.id
            WHERE s.status='COMPLETED' AND s.created_at BETWEEN ? AND ?
            """.trimIndent(),
            arrayOf(fromMs.toString(), toMs.toString())
        ).use { c ->
            if (c.moveToFirst()) cogs = c.getDouble(0)
        }

        var salesReturns = 0.0
        var returnedCogs = 0.0
        db.rawQuery(
            "SELECT COALESCE(SUM(total_amount), 0) FROM returns WHERE return_type='SALES_RETURN' AND created_at BETWEEN ? AND ?",
            arrayOf(fromMs.toString(), toMs.toString())
        ).use { c -> if (c.moveToFirst()) salesReturns = c.getDouble(0) }

        db.rawQuery(
            """
            SELECT COALESCE(SUM(ri.qty * ri.cost_price), 0)
            FROM return_items ri
            INNER JOIN returns r ON ri.return_id = r.id
            WHERE r.return_type='SALES_RETURN' AND r.created_at BETWEEN ? AND ?
            """.trimIndent(),
            arrayOf(fromMs.toString(), toMs.toString())
        ).use { c -> if (c.moveToFirst()) returnedCogs = c.getDouble(0) }

        var purchaseReturns = 0.0
        db.rawQuery(
            "SELECT COALESCE(SUM(total_amount), 0) FROM returns WHERE return_type='PURCHASE_RETURN' AND created_at BETWEEN ? AND ?",
            arrayOf(fromMs.toString(), toMs.toString())
        ).use { c -> if (c.moveToFirst()) purchaseReturns = c.getDouble(0) }

        var totalPurchases = 0.0
        db.rawQuery(
            "SELECT COALESCE(SUM(total_amount), 0) FROM purchases WHERE created_at BETWEEN ? AND ?",
            arrayOf(fromMs.toString(), toMs.toString())
        ).use { c -> if (c.moveToFirst()) totalPurchases = c.getDouble(0) }

        var totalExpenses = 0.0
        db.rawQuery(
            "SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE expense_date BETWEEN ? AND ?",
            arrayOf(fromMs.toString(), toMs.toString())
        ).use { c -> if (c.moveToFirst()) totalExpenses = c.getDouble(0) }

        var stockCost = 0.0
        var stockSell = 0.0
        var lowStock = 0
        db.rawQuery(
            """
            SELECT COALESCE(SUM(stock_qty * cost_price), 0),
                   COALESCE(SUM(stock_qty * selling_price), 0),
                   COALESCE(SUM(CASE WHEN stock_qty <= low_stock_alert THEN 1 ELSE 0 END), 0)
            FROM products
            """.trimIndent(),
            null
        ).use { c ->
            if (c.moveToFirst()) {
                stockCost = c.getDouble(0)
                stockSell = c.getDouble(1)
                lowStock = c.getInt(2)
            }
        }

        var customerCredit = 0.0
        db.rawQuery("SELECT COALESCE(SUM(credit_balance), 0) FROM customers", null).use { c ->
            if (c.moveToFirst()) customerCredit = c.getDouble(0)
        }

        var supplierPayable = 0.0
        db.rawQuery("SELECT COALESCE(SUM(payable_balance), 0) FROM suppliers", null).use { c ->
            if (c.moveToFirst()) supplierPayable = c.getDouble(0)
        }

        val netCogs = (cogs - returnedCogs).coerceAtLeast(0.0)
        val netSales = grossSales - salesReturns
        val grossProfit = netSales - netCogs
        val netProfit = grossProfit - totalExpenses

        return ReportSummary(
            invoiceCount = invoiceCount,
            grossSales = grossSales,
            totalDiscounts = discounts,
            taxCollected = taxCollected,
            salesReturns = salesReturns,
            cogs = netCogs,
            grossProfit = grossProfit,
            totalExpenses = totalExpenses,
            netProfit = netProfit,
            cashSales = cashSales,
            upiSales = upiSales,
            cardSales = cardSales,
            creditSales = creditSales,
            totalPurchases = totalPurchases,
            purchaseReturns = purchaseReturns,
            stockValuationCost = stockCost,
            stockValuationSell = stockSell,
            lowStockCount = lowStock,
            pendingCustomerCredit = customerCredit,
            pendingSupplierPayable = supplierPayable
        )
    }

    fun getProductSalesBreakdown(fromMs: Long, toMs: Long): List<ProductSalesRow> {
        val list = mutableListOf<ProductSalesRow>()
        readableDatabase.rawQuery(
            """
            SELECT si.product_name,
                   SUM(si.qty) AS total_qty,
                   SUM(si.line_total) AS total_rev,
                   SUM(si.qty * si.cost_price) AS total_cost
            FROM sale_items si
            INNER JOIN sales s ON si.sale_id = s.id
            WHERE s.status='COMPLETED' AND s.created_at BETWEEN ? AND ?
            GROUP BY si.product_name
            ORDER BY total_rev DESC
            LIMIT 50
            """.trimIndent(),
            arrayOf(fromMs.toString(), toMs.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ProductSalesRow(
                        productName = c.getString(0) ?: "",
                        qtySold = c.getDouble(1),
                        totalRevenue = c.getDouble(2),
                        totalCost = c.getDouble(3)
                    )
                )
            }
        }
        return list
    }
    // endregion

    private fun Cursor.str(col: String, fallback: String = ""): String {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getString(idx) else fallback
    }

    private fun Cursor.long(col: String, fallback: Long = 0L): Long {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else fallback
    }

    private fun Cursor.int(col: String, fallback: Int = 0): Int {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else fallback
    }

    private fun Cursor.dbl(col: String, fallback: Double = 0.0): Double {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getDouble(idx) else fallback
    }
}
