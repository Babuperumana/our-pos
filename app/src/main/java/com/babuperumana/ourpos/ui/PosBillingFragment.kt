package com.babuperumana.ourpos.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.babuperumana.ourpos.OurPosApp
import com.babuperumana.ourpos.R
import com.babuperumana.ourpos.data.CartItem
import com.babuperumana.ourpos.data.CartManager
import com.babuperumana.ourpos.data.Product
import com.babuperumana.ourpos.data.Sale
import com.babuperumana.ourpos.data.SaleItem
import com.babuperumana.ourpos.databinding.DialogCheckoutBinding
import com.babuperumana.ourpos.databinding.FragmentPosBillingBinding
import com.babuperumana.ourpos.databinding.ItemCartRowBinding
import com.babuperumana.ourpos.databinding.ItemProductPosBinding
import com.babuperumana.ourpos.util.BarcodeHelper
import com.babuperumana.ourpos.util.EscPosPrinter
import com.babuperumana.ourpos.util.Formatters
import com.babuperumana.ourpos.util.PdfExporter
import com.babuperumana.ourpos.util.QrGenerator
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import kotlin.concurrent.thread

class PosBillingFragment : Fragment() {
    private var _binding: FragmentPosBillingBinding? = null
    private val binding get() = _binding!!
    private var selectedCategoryId: Long? = null
    private lateinit var adapter: PosProductAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPosBillingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val db = (requireActivity().application as OurPosApp).db
        adapter = PosProductAdapter(
            onTap = { product ->
                CartManager.addProduct(product)
                refreshCartBar()
                adapter.notifyDataSetChanged()
            }
        )
        binding.rvProducts.layoutManager = GridLayoutManager(requireContext(), 2)
        binding.rvProducts.adapter = adapter

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = loadProducts()
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        // Support USB/Bluetooth HID barcode scanners sending Enter
        binding.etSearch.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                val code = binding.etSearch.text.toString().trim()
                val match = db.findProductByBarcode(code)
                if (match != null) {
                    CartManager.addProduct(match)
                    binding.etSearch.setText("")
                    refreshCartBar()
                    adapter.notifyDataSetChanged()
                    return@setOnKeyListener true
                }
            }
            false
        }

        binding.btnScan.setOnClickListener {
            BarcodeHelper.scan(
                requireContext(),
                onResult = { code ->
                    val found = db.findProductByBarcode(code)
                    if (found != null) {
                        CartManager.addProduct(found)
                        refreshCartBar()
                        adapter.notifyDataSetChanged()
                    } else {
                        binding.etSearch.setText(code)
                        Toast.makeText(requireContext(), "No product for: $code", Toast.LENGTH_SHORT).show()
                    }
                },
                onError = { msg ->
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
                }
            )
        }

        binding.btnParked.setOnClickListener {
            startActivity(Intent(requireContext(), SalesHistoryActivity::class.java).putExtra("parked_only", true))
        }

        binding.barCart.setOnClickListener {
            if (CartManager.items.isEmpty()) {
                Toast.makeText(requireContext(), getString(R.string.cart_empty), Toast.LENGTH_SHORT).show()
            } else {
                openCheckoutSheet()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        loadCategories()
        loadProducts()
        refreshCartBar()
    }

    private fun loadCategories() {
        val db = (requireActivity().application as OurPosApp).db
        val group = binding.chipGroupCategories
        group.removeAllViews()

        val allChip = Chip(requireContext()).apply {
            text = getString(R.string.all_categories)
            isCheckable = true
            isChecked = selectedCategoryId == null
            setOnClickListener {
                selectedCategoryId = null
                loadProducts()
            }
        }
        group.addView(allChip)

        db.getCategories().forEach { cat ->
            val chip = Chip(requireContext()).apply {
                text = cat.name
                isCheckable = true
                isChecked = selectedCategoryId == cat.id
                setOnClickListener {
                    selectedCategoryId = cat.id
                    loadProducts()
                }
            }
            group.addView(chip)
        }
    }

    private fun loadProducts() {
        val db = (requireActivity().application as OurPosApp).db
        val query = binding.etSearch.text?.toString().orEmpty()
        adapter.submit(db.getProducts(query = query, categoryId = selectedCategoryId))
    }

    private fun refreshCartBar() {
        val db = (requireActivity().application as OurPosApp).db
        val settings = db.getStoreSettings()
        if (CartManager.items.isEmpty()) {
            binding.tvCartCount.text = getString(R.string.cart_empty)
            binding.tvCartTotal.text = Formatters.money(0.0, settings.currencySymbol)
        } else {
            val qtyStr = Formatters.qty(CartManager.totalQty())
            binding.tvCartCount.text = "$qtyStr ${getString(R.string.items_label)}"
            binding.tvCartTotal.text = Formatters.money(
                CartManager.grandTotal(settings.taxInclusive),
                settings.currencySymbol
            )
        }
    }

    private fun openCheckoutSheet() {
        val db = (requireActivity().application as OurPosApp).db
        val settings = db.getStoreSettings()
        val cur = settings.currencySymbol
        val sheet = BottomSheetDialog(requireContext())
        val dBinding = DialogCheckoutBinding.inflate(layoutInflater)
        sheet.setContentView(dBinding.root)

        dBinding.etDiscountPct.setText(Formatters.qty(CartManager.invoiceDiscountPercent))
        dBinding.btnPickCustomer.text = CartManager.selectedCustomer?.name ?: getString(R.string.walk_in_customer)

        fun renderCartAndTotals() {
            dBinding.containerCartItems.removeAllViews()
            CartManager.items.toList().forEach { item ->
                val row = ItemCartRowBinding.inflate(layoutInflater, dBinding.containerCartItems, false)
                row.tvItemName.text = item.product.name
                row.tvItemMeta.text = "${Formatters.money(item.unitPrice, cur)} / ${item.product.unit}"
                row.tvQty.text = Formatters.qty(item.qty)
                row.tvLineTotal.text = Formatters.money(item.lineTotal(settings.taxInclusive), cur)
                row.btnPlus.setOnClickListener {
                    item.qty += 1.0
                    renderCartAndTotals()
                    refreshCartBar()
                    adapter.notifyDataSetChanged()
                }
                row.btnMinus.setOnClickListener {
                    item.qty -= 1.0
                    if (item.qty <= 0.001) CartManager.items.remove(item)
                    if (CartManager.items.isEmpty()) {
                        sheet.dismiss()
                    } else {
                        renderCartAndTotals()
                    }
                    refreshCartBar()
                    adapter.notifyDataSetChanged()
                }
                dBinding.containerCartItems.addView(row.root)
            }

            val sub = CartManager.subtotal()
            val disc = CartManager.invoiceDiscountAmount()
            val tax = CartManager.taxAmount(settings.taxInclusive)
            val total = CartManager.grandTotal(settings.taxInclusive)

            dBinding.tvTotalsBreakdown.text = buildString {
                appendLine("${getString(R.string.subtotal)}: ${Formatters.money(sub, cur)}")
                if (disc > 0.005) appendLine("${getString(R.string.discount)}: -${Formatters.money(disc, cur)}")
                if (tax > 0.005) appendLine("${getString(R.string.tax_gst)}: ${Formatters.money(tax, cur)}")
                append("${getString(R.string.grand_total)}: ${Formatters.money(total, cur)}")
            }

            val mode = when (dBinding.chipGroupPayment.checkedChipId) {
                R.id.chip_upi -> "UPI"
                R.id.chip_card -> "CARD"
                R.id.chip_credit -> "CREDIT"
                else -> "CASH"
            }

            if (mode == "CREDIT") {
                dBinding.etPaidAmount.setText("0")
            } else if (dBinding.etPaidAmount.text.isNullOrBlank() || mode == "UPI" || mode == "CARD") {
                dBinding.etPaidAmount.setText(String.format("%.2f", total))
            }

            val paid = Formatters.parseDouble(dBinding.etPaidAmount.text?.toString(), total)
            val change = (paid - total).coerceAtLeast(0.0)
            dBinding.tvChangeDue.text = "${getString(R.string.change_due)}: ${Formatters.money(change, cur)}"

            if (mode == "UPI") {
                dBinding.layoutUpiQr.visibility = View.VISIBLE
                if (settings.upiId.isNotBlank()) {
                    val uri = Formatters.buildUpiUri(
                        settings.upiId,
                        settings.upiName.ifBlank { settings.storeName },
                        total,
                        "POS Bill"
                    )
                    dBinding.ivUpiQr.setImageBitmap(QrGenerator.generateQrBitmap(uri, 420))
                    dBinding.tvUpiHint.text = "${getString(R.string.scan_upi_qr)} (${settings.upiId})"
                } else {
                    dBinding.ivUpiQr.setImageDrawable(null)
                    dBinding.tvUpiHint.text = getString(R.string.set_upi_hint)
                }
            } else {
                dBinding.layoutUpiQr.visibility = View.GONE
            }
        }

        dBinding.etDiscountPct.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                CartManager.invoiceDiscountPercent = Formatters.parseDouble(s?.toString(), 0.0).coerceIn(0.0, 100.0)
                renderCartAndTotals()
                refreshCartBar()
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        dBinding.etPaidAmount.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                val total = CartManager.grandTotal(settings.taxInclusive)
                val paid = Formatters.parseDouble(s?.toString(), 0.0)
                dBinding.tvChangeDue.text = "${getString(R.string.change_due)}: ${Formatters.money((paid - total).coerceAtLeast(0.0), cur)}"
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        dBinding.chipGroupPayment.setOnCheckedStateChangeListener { _, _ -> renderCartAndTotals() }

        dBinding.btnPickCustomer.setOnClickListener {
            val customers = db.getCustomers()
            val names = arrayOf(getString(R.string.walk_in_customer)) + customers.map { "${it.name} (${it.phone})" }.toTypedArray()
            AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.select_customer))
                .setItems(names) { _, which ->
                    CartManager.selectedCustomer = if (which == 0) null else customers[which - 1]
                    dBinding.btnPickCustomer.text = CartManager.selectedCustomer?.name ?: getString(R.string.walk_in_customer)
                }
                .show()
        }

        fun buildSale(status: String): Sale {
            val mode = when (dBinding.chipGroupPayment.checkedChipId) {
                R.id.chip_upi -> "UPI"
                R.id.chip_card -> "CARD"
                R.id.chip_credit -> "CREDIT"
                else -> "CASH"
            }
            val total = CartManager.grandTotal(settings.taxInclusive)
            val paid = if (status == "PARKED") 0.0 else Formatters.parseDouble(dBinding.etPaidAmount.text?.toString(), total)
            val change = (paid - total).coerceAtLeast(0.0)
            val saleItems = CartManager.items.map { ci ->
                SaleItem(
                    productId = ci.product.id,
                    productName = ci.product.name,
                    barcode = ci.product.barcode,
                    unit = ci.product.unit,
                    qty = ci.qty,
                    costPrice = ci.product.costPrice,
                    unitPrice = ci.unitPrice,
                    discountPercent = ci.discountPercent,
                    taxPercent = ci.taxPercent,
                    lineTotal = ci.lineTotal(settings.taxInclusive)
                )
            }
            return Sale(
                id = CartManager.editingParkedSaleId ?: 0L,
                invoiceNo = "",
                customerId = CartManager.selectedCustomer?.id,
                customerName = CartManager.selectedCustomer?.name ?: getString(R.string.walk_in_customer),
                subtotal = CartManager.subtotal(),
                discountAmount = CartManager.invoiceDiscountAmount(),
                taxAmount = CartManager.taxAmount(settings.taxInclusive),
                totalAmount = total,
                paidAmount = paid.coerceAtMost(total),
                changeAmount = change,
                paymentMode = mode,
                status = status,
                items = saleItems
            )
        }

        dBinding.btnParkBill.setOnClickListener {
            db.saveSale(buildSale("PARKED"))
            CartManager.clear()
            sheet.dismiss()
            refreshCartBar()
            adapter.notifyDataSetChanged()
            Toast.makeText(requireContext(), getString(R.string.park_bill), Toast.LENGTH_SHORT).show()
        }

        dBinding.btnCompleteSale.setOnClickListener {
            val mode = when (dBinding.chipGroupPayment.checkedChipId) {
                R.id.chip_credit -> "CREDIT"
                else -> "PAID"
            }
            if (mode == "CREDIT" && CartManager.selectedCustomer == null) {
                Toast.makeText(requireContext(), getString(R.string.select_customer), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val saved = db.saveSale(buildSale("COMPLETED"))
            CartManager.clear()
            sheet.dismiss()
            loadProducts()
            refreshCartBar()

            if (settings.autoPrint && settings.printerType != "NONE") {
                thread {
                    EscPosPrinter.printBytes(
                        requireContext(),
                        settings,
                        EscPosPrinter.buildSaleReceiptBytes(saved, settings)
                    )
                }
            }
            showSaleDoneDialog(saved)
        }

        renderCartAndTotals()
        sheet.show()
    }

    private fun showSaleDoneDialog(sale: Sale) {
        val db = (requireActivity().application as OurPosApp).db
        val settings = db.getStoreSettings()
        val options = arrayOf(
            getString(R.string.print_receipt),
            getString(R.string.share_pdf),
            getString(R.string.share_whatsapp),
            getString(R.string.open_cash_drawer)
        )
        AlertDialog.Builder(requireContext())
            .setTitle("${getString(R.string.bill_completed)} • ${sale.invoiceNo}")
            .setItems(options) { _, idx ->
                when (idx) {
                    0 -> thread {
                        val res = EscPosPrinter.printBytes(
                            requireContext(),
                            settings,
                            EscPosPrinter.buildSaleReceiptBytes(sale, settings)
                        )
                        requireActivity().runOnUiThread {
                            val msg = if (res.isSuccess) "Printed!" else (res.exceptionOrNull()?.message ?: "Print failed")
                            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                    1 -> {
                        val pdf = PdfExporter.exportInvoicePdf(requireContext(), sale, settings)
                        PdfExporter.shareFile(requireContext(), pdf, "application/pdf", sale.invoiceNo)
                    }
                    2 -> PdfExporter.shareText(
                        requireContext(),
                        PdfExporter.buildTextReceipt(sale, settings),
                        sale.invoiceNo
                    )
                    3 -> thread {
                        val res = EscPosPrinter.openCashDrawer(requireContext(), settings)
                        requireActivity().runOnUiThread {
                            val msg = if (res.isSuccess) "Cash drawer opened" else (res.exceptionOrNull()?.message ?: "Failed")
                            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .setPositiveButton(getString(R.string.done), null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private inner class PosProductAdapter(
        private val onTap: (Product) -> Unit
    ) : RecyclerView.Adapter<PosProductAdapter.VH>() {
        private var list: List<Product> = emptyList()

        fun submit(items: List<Product>) {
            list = items
            notifyDataSetChanged()
        }

        inner class VH(val b: ItemProductPosBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            return VH(ItemProductPosBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        }

        override fun getItemCount() = list.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val p = list[position]
            val cur = (requireActivity().application as OurPosApp).db.getStoreSettings().currencySymbol
            holder.b.tvName.text = p.name
            holder.b.tvCategory.text = p.categoryName
            holder.b.tvPrice.text = Formatters.money(p.sellingPrice, cur)
            holder.b.tvStock.text = "${Formatters.qty(p.stockQty)} ${p.unit}"
            try {
                holder.b.viewCatDot.setBackgroundColor(Color.parseColor(p.categoryColor))
            } catch (_: Exception) {
                holder.b.viewCatDot.setBackgroundColor(Color.GRAY)
            }
            val inCart = CartManager.items.find { it.product.id == p.id }?.qty ?: 0.0
            if (inCart > 0) {
                holder.b.tvQtyBadge.visibility = View.VISIBLE
                holder.b.tvQtyBadge.text = Formatters.qty(inCart)
            } else {
                holder.b.tvQtyBadge.visibility = View.GONE
            }
            holder.itemView.setOnClickListener { onTap(p) }
        }
    }
}
