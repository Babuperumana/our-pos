package com.babuperumana.ourpos.data

data class StoreSettings(
    val storeName: String = "My Retail Store",
    val tagline: String = "Thank you for shopping with us!",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val gstin: String = "",
    val upiId: String = "",
    val upiName: String = "",
    val currencySymbol: String = "₹",
    val taxInclusive: Boolean = true,
    val receiptFooter: String = "Goods once sold cannot be exchanged without bill.",
    val printerType: String = "NONE", // NONE, ESP32_WIFI, ESP32_BLE, WIFI, BLUETOOTH, USB
    val printerAddress: String = "http://pos80.local",
    val printerPort: Int = 9100,
    val paperWidthChars: Int = 48, // 32 for 58mm, 48 for 80mm
    val rasterPrint: Boolean = true, // GS v 0 bitmap mode for Malayalam/Unicode + UPI QR
    val autoPrint: Boolean = false,
    val printUpiQr: Boolean = true,
    val appLanguage: String = "en" // en, ml
)

data class Category(
    val id: Long = 0,
    val name: String,
    val colorHex: String = "#1565C0"
)

data class Product(
    val id: Long = 0,
    val name: String,
    val sku: String = "",
    val barcode: String = "",
    val categoryId: Long = 1,
    val categoryName: String = "General",
    val categoryColor: String = "#1565C0",
    val unit: String = "Pcs",
    val costPrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val mrp: Double = 0.0,
    val taxPercent: Double = 0.0,
    val stockQty: Double = 0.0,
    val lowStockAlert: Double = 5.0,
    val imagePath: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class StockMovement(
    val id: Long = 0,
    val productId: Long,
    val productName: String,
    val changeQty: Double,
    val afterQty: Double,
    val movementType: String, // OPENING, SALE, PURCHASE, SALES_RETURN, PURCHASE_RETURN, ADJUSTMENT
    val refNote: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class Customer(
    val id: Long = 0,
    val name: String,
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val gstin: String = "",
    val creditBalance: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis()
)

data class Supplier(
    val id: Long = 0,
    val name: String,
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val gstin: String = "",
    val payableBalance: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis()
)

data class CartItem(
    val product: Product,
    var qty: Double = 1.0,
    var unitPrice: Double = product.sellingPrice,
    var discountPercent: Double = 0.0,
    var taxPercent: Double = product.taxPercent
) {
    fun grossAmount(): Double = qty * unitPrice
    fun discountAmount(): Double = grossAmount() * (discountPercent / 100.0)
    fun taxableOrNetBase(): Double = grossAmount() - discountAmount()
    fun taxAmount(taxInclusive: Boolean): Double {
        if (taxPercent <= 0.0) return 0.0
        val net = taxableOrNetBase()
        return if (taxInclusive) {
            net - (net / (1.0 + taxPercent / 100.0))
        } else {
            net * (taxPercent / 100.0)
        }
    }
    fun lineTotal(taxInclusive: Boolean): Double {
        val net = taxableOrNetBase()
        return if (taxInclusive) net else net + taxAmount(false)
    }
}

data class SaleItem(
    val id: Long = 0,
    val saleId: Long = 0,
    val productId: Long,
    val productName: String,
    val barcode: String = "",
    val unit: String = "Pcs",
    val qty: Double,
    val costPrice: Double,
    val unitPrice: Double,
    val discountPercent: Double = 0.0,
    val taxPercent: Double = 0.0,
    val lineTotal: Double
)

data class Sale(
    val id: Long = 0,
    val invoiceNo: String,
    val customerId: Long? = null,
    val customerName: String = "Walk-in",
    val subtotal: Double,
    val discountAmount: Double,
    val taxAmount: Double,
    val totalAmount: Double,
    val paidAmount: Double,
    val changeAmount: Double,
    val paymentMode: String, // CASH, UPI, CARD, CREDIT, SPLIT
    val status: String = "COMPLETED", // COMPLETED, PARKED, RETURNED
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val items: List<SaleItem> = emptyList()
)

data class PurchaseItem(
    val id: Long = 0,
    val purchaseId: Long = 0,
    val productId: Long,
    val productName: String,
    val unit: String = "Pcs",
    val qty: Double,
    val costPrice: Double,
    val lineTotal: Double
)

data class Purchase(
    val id: Long = 0,
    val billNo: String,
    val supplierId: Long? = null,
    val supplierName: String = "General Supplier",
    val totalAmount: Double,
    val paidAmount: Double,
    val paymentMode: String = "CASH",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val items: List<PurchaseItem> = emptyList()
)

data class ReturnItem(
    val id: Long = 0,
    val returnId: Long = 0,
    val productId: Long,
    val productName: String,
    val unit: String = "Pcs",
    val qty: Double,
    val unitPrice: Double,
    val costPrice: Double,
    val lineTotal: Double
)

data class ReturnRecord(
    val id: Long = 0,
    val returnNo: String,
    val returnType: String, // SALES_RETURN, PURCHASE_RETURN
    val refId: Long? = null,
    val refNo: String = "",
    val partyId: Long? = null,
    val partyName: String = "",
    val totalAmount: Double,
    val refundMode: String = "CASH",
    val reason: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val items: List<ReturnItem> = emptyList()
)

data class Expense(
    val id: Long = 0,
    val title: String,
    val category: String = "General",
    val amount: Double,
    val paymentMode: String = "CASH",
    val note: String = "",
    val expenseDate: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis()
)

data class ReportSummary(
    val invoiceCount: Int = 0,
    val grossSales: Double = 0.0,
    val totalDiscounts: Double = 0.0,
    val taxCollected: Double = 0.0,
    val salesReturns: Double = 0.0,
    val cogs: Double = 0.0,
    val grossProfit: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val netProfit: Double = 0.0,
    val cashSales: Double = 0.0,
    val upiSales: Double = 0.0,
    val cardSales: Double = 0.0,
    val creditSales: Double = 0.0,
    val totalPurchases: Double = 0.0,
    val purchaseReturns: Double = 0.0,
    val stockValuationCost: Double = 0.0,
    val stockValuationSell: Double = 0.0,
    val lowStockCount: Int = 0,
    val pendingCustomerCredit: Double = 0.0,
    val pendingSupplierPayable: Double = 0.0
)

data class ProductSalesRow(
    val productName: String,
    val qtySold: Double,
    val totalRevenue: Double,
    val totalCost: Double
) {
    val profit: Double get() = totalRevenue - totalCost
}
