package com.babuperumana.ourpos.ui

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.babuperumana.ourpos.OurPosApp
import com.babuperumana.ourpos.R
import com.babuperumana.ourpos.data.Purchase
import com.babuperumana.ourpos.data.PurchaseItem
import com.babuperumana.ourpos.databinding.ActivityListScreenBinding
import com.babuperumana.ourpos.databinding.ItemPartyRowBinding
import com.babuperumana.ourpos.util.Formatters
import com.google.android.material.button.MaterialButton

class PurchaseActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListScreenBinding
    private lateinit var adapter: PurchaseAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(R.string.purchases_refill)
        binding.toolbar.setNavigationOnClickListener { finish() }

        adapter = PurchaseAdapter()
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.rvList.adapter = adapter

        binding.fabAction.setOnClickListener { showNewPurchaseDialog() }
        loadPurchases()
    }

    private fun loadPurchases() {
        val db = (application as OurPosApp).db
        adapter.submit(db.getPurchases())
    }

    private fun showNewPurchaseDialog() {
        val db = (application as OurPosApp).db
        val suppliers = db.getSuppliers()
        val products = db.getProducts()
        if (products.isEmpty()) {
            Toast.makeText(this, "Add products in Stock first", Toast.LENGTH_SHORT).show()
            return
        }
        val cur = db.getStoreSettings().currencySymbol
        val items = mutableListOf<PurchaseItem>()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 12)
        }
        val spSupplier = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@PurchaseActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("General Supplier") + suppliers.map { it.name }
            )
        }
        val spMode = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@PurchaseActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("CASH", "UPI", "BANK", "CREDIT")
            )
        }
        val tvLines = TextView(this).apply { setPadding(0, 16, 0, 16) }
        val etPaid = EditText(this).apply {
            hint = "Paid Amount"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }

        fun refreshLines() {
            val total = items.sumOf { it.lineTotal }
            tvLines.text = if (items.isEmpty()) "No items added yet" else buildString {
                items.forEach { appendLine("${it.productName}: ${Formatters.qty(it.qty)} x ${Formatters.money(it.costPrice, cur)} = ${Formatters.money(it.lineTotal, cur)}") }
                append("Total: ${Formatters.money(total, cur)}")
            }
            etPaid.setText(String.format("%.2f", total))
        }

        val btnAddLine = MaterialButton(this).apply {
            text = "+ Add Stock Item"
            setOnClickListener {
                val pNames = products.map { "${it.name} (${Formatters.qty(it.stockQty)} ${it.unit})" }.toTypedArray()
                AlertDialog.Builder(this@PurchaseActivity)
                    .setTitle("Select Product")
                    .setItems(pNames) { _, idx ->
                        val p = products[idx]
                        val box = LinearLayout(this@PurchaseActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(40, 16, 40, 8)
                        }
                        val etQty = EditText(this@PurchaseActivity).apply {
                            hint = "Quantity (${p.unit})"
                            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                            setText("1")
                        }
                        val etCost = EditText(this@PurchaseActivity).apply {
                            hint = "Unit Cost Price"
                            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                            setText(p.costPrice.toString())
                        }
                        box.addView(etQty); box.addView(etCost)
                        AlertDialog.Builder(this@PurchaseActivity)
                            .setTitle(p.name)
                            .setView(box)
                            .setPositiveButton(getString(R.string.save)) { _, _ ->
                                val q = Formatters.parseDouble(etQty.text.toString(), 0.0)
                                val c = Formatters.parseDouble(etCost.text.toString(), 0.0)
                                if (q > 0) {
                                    items.add(PurchaseItem(productId = p.id, productName = p.name, unit = p.unit, qty = q, costPrice = c, lineTotal = q * c))
                                    refreshLines()
                                }
                            }
                            .setNegativeButton(getString(R.string.cancel), null)
                            .show()
                    }
                    .show()
            }
        }

        container.addView(spSupplier)
        container.addView(btnAddLine)
        container.addView(tvLines)
        container.addView(spMode)
        container.addView(etPaid)
        refreshLines()

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.new_purchase))
            .setView(container)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                if (items.isEmpty()) return@setPositiveButton
                val supIdx = spSupplier.selectedItemPosition
                val sup = if (supIdx > 0) suppliers[supIdx - 1] else null
                val total = items.sumOf { it.lineTotal }
                val mode = spMode.selectedItem.toString()
                val paid = if (mode == "CREDIT") 0.0 else Formatters.parseDouble(etPaid.text.toString(), total)
                db.savePurchase(
                    Purchase(
                        billNo = "",
                        supplierId = sup?.id,
                        supplierName = sup?.name ?: "General Supplier",
                        totalAmount = total,
                        paidAmount = paid.coerceAtMost(total),
                        paymentMode = mode,
                        items = items
                    )
                )
                Toast.makeText(this, "Purchase saved & stock updated!", Toast.LENGTH_SHORT).show()
                loadPurchases()
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    private inner class PurchaseAdapter : RecyclerView.Adapter<PurchaseAdapter.VH>() {
        private var list = emptyList<Purchase>()
        fun submit(items: List<Purchase>) { list = items; notifyDataSetChanged() }

        inner class VH(val b: ItemPartyRowBinding) : RecyclerView.ViewHolder(b.root)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemPartyRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun getItemCount() = list.size
        override fun onBindViewHolder(holder: VH, position: Int) {
            val p = list[position]
            val cur = (application as OurPosApp).db.getStoreSettings().currencySymbol
            holder.b.tvName.text = "${p.billNo} • ${p.supplierName}"
            holder.b.tvSub.text = "${p.items.size} items • ${p.paymentMode} • ${Formatters.dateTime(p.createdAt)}"
            holder.b.tvBalance.text = Formatters.money(p.totalAmount, cur)
        }
    }
}
