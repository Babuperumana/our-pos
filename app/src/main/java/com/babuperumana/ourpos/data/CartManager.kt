package com.babuperumana.ourpos.data

object CartManager {
    val items = mutableListOf<CartItem>()
    var editingParkedSaleId: Long? = null
    var selectedCustomer: Customer? = null
    var invoiceDiscountPercent: Double = 0.0

    fun addProduct(product: Product) {
        val existing = items.find { it.product.id == product.id }
        if (existing != null) {
            existing.qty += 1.0
        } else {
            items.add(CartItem(product = product, qty = 1.0))
        }
    }

    fun clear() {
        items.clear()
        editingParkedSaleId = null
        selectedCustomer = null
        invoiceDiscountPercent = 0.0
    }

    fun loadFromSale(sale: Sale, db: PosDatabaseHelper) {
        clear()
        editingParkedSaleId = if (sale.status == "PARKED") sale.id else null
        selectedCustomer = sale.customerId?.let { cid -> db.getCustomers().find { it.id == cid } }
        sale.items.forEach { si ->
            val p = db.getProductById(si.productId) ?: Product(
                id = si.productId,
                name = si.productName,
                barcode = si.barcode,
                unit = si.unit,
                costPrice = si.costPrice,
                sellingPrice = si.unitPrice,
                taxPercent = si.taxPercent
            )
            items.add(
                CartItem(
                    product = p,
                    qty = si.qty,
                    unitPrice = si.unitPrice,
                    discountPercent = si.discountPercent,
                    taxPercent = si.taxPercent
                )
            )
        }
    }

    fun subtotal(): Double = items.sumOf { it.grossAmount() - it.discountAmount() }

    fun invoiceDiscountAmount(): Double = subtotal() * (invoiceDiscountPercent / 100.0)

    fun taxAmount(taxInclusive: Boolean): Double {
        val factor = 1.0 - (invoiceDiscountPercent / 100.0)
        return items.sumOf { it.taxAmount(taxInclusive) * factor }
    }

    fun grandTotal(taxInclusive: Boolean): Double {
        val factor = 1.0 - (invoiceDiscountPercent / 100.0)
        return items.sumOf { it.lineTotal(taxInclusive) * factor }
    }

    fun totalQty(): Double = items.sumOf { it.qty }
}
