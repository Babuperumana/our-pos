package com.babuperumana.ourpos.ui

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.babuperumana.ourpos.OurPosApp
import com.babuperumana.ourpos.R
import com.babuperumana.ourpos.data.ReturnItem
import com.babuperumana.ourpos.data.ReturnRecord
import com.babuperumana.ourpos.databinding.ActivityListScreenBinding
import com.babuperumana.ourpos.databinding.ItemPartyRowBinding
import com.babuperumana.ourpos.util.Formatters

class ReturnsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListScreenBinding
    private lateinit var adapter: ReturnsAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(R.string.sales_purchase_returns)
        binding.toolbar.setNavigationOnClickListener { finish() }

        adapter = ReturnsAdapter()
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.rvList.adapter = adapter

        binding.fabAction.setOnClickListener { chooseReturnType() }
        loadReturns()
    }

    private fun loadReturns() {
        val db = (application as OurPosApp).db
        adapter.submit(db.getReturns())
    }

    private fun chooseReturnType() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.returns_title))
            .setItems(arrayOf("Sales Return (Customer)", "Purchase Return (Supplier)")) { _, idx ->
                if (idx == 0) startSalesReturn() else startPurchaseReturn()
            }
            .show()
    }

    private fun startSalesReturn() {
        val db = (application as OurPosApp).db
        val sales = db.getSales(statusFilter = "COMPLETED", limit = 50)
        if (sales.isEmpty()) {
            Toast.makeText(this, "No completed sales found", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = sales.map { "${it.invoiceNo} • ${it.customerName} (${Formatters.money(it.totalAmount)})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Select Sale Invoice")
            .setItems(labels) { _, sIdx ->
                val sale = sales[sIdx]
                if (sale.items.isEmpty()) return@setItems
                val itemLabels = sale.items.map { "${it.productName} (Qty ${Formatters.qty(it.qty)})" }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("Select Item to Return")
                    .setItems(itemLabels) { _, iIdx ->
                        val si = sale.items[iIdx]
                        val etQty = EditText(this).apply {
                            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                            setText(Formatters.qty(si.qty))
                        }
                        AlertDialog.Builder(this)
                            .setTitle("Return Qty: ${si.productName}")
                            .setView(etQty)
                            .setPositiveButton(getString(R.string.save)) { _, _ ->
                                val q = Formatters.parseDouble(etQty.text.toString(), 0.0).coerceAtMost(si.qty)
                                if (q > 0) {
                                    val total = q * si.unitPrice
                                    db.saveReturn(
                                        ReturnRecord(
                                            returnNo = "",
                                            returnType = "SALES_RETURN",
                                            refId = sale.id,
                                            refNo = sale.invoiceNo,
                                            partyId = sale.customerId,
                                            partyName = sale.customerName,
                                            totalAmount = total,
                                            refundMode = if (sale.paymentMode == "CREDIT") "CREDIT_ADJUST" else "CASH",
                                            items = listOf(
                                                ReturnItem(
                                                    productId = si.productId,
                                                    productName = si.productName,
                                                    unit = si.unit,
                                                    qty = q,
                                                    unitPrice = si.unitPrice,
                                                    costPrice = si.costPrice,
                                                    lineTotal = total
                                                )
                                            )
                                        )
                                    )
                                    Toast.makeText(this, "Sales return recorded & stock restored", Toast.LENGTH_SHORT).show()
                                    loadReturns()
                                }
                            }
                            .setNegativeButton(getString(R.string.cancel), null)
                            .show()
                    }
                    .show()
            }
            .show()
    }

    private fun startPurchaseReturn() {
        val db = (application as OurPosApp).db
        val purchases = db.getPurchases(50)
        if (purchases.isEmpty()) {
            Toast.makeText(this, "No purchases found", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = purchases.map { "${it.billNo} • ${it.supplierName} (${Formatters.money(it.totalAmount)})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Select Purchase Bill")
            .setItems(labels) { _, pIdx ->
                val pur = purchases[pIdx]
                if (pur.items.isEmpty()) return@setItems
                val itemLabels = pur.items.map { "${it.productName} (Qty ${Formatters.qty(it.qty)})" }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("Select Item to Return")
                    .setItems(itemLabels) { _, iIdx ->
                        val pi = pur.items[iIdx]
                        val etQty = EditText(this).apply {
                            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                            setText(Formatters.qty(pi.qty))
                        }
                        AlertDialog.Builder(this)
                            .setTitle("Return Qty: ${pi.productName}")
                            .setView(etQty)
                            .setPositiveButton(getString(R.string.save)) { _, _ ->
                                val q = Formatters.parseDouble(etQty.text.toString(), 0.0).coerceAtMost(pi.qty)
                                if (q > 0) {
                                    val total = q * pi.costPrice
                                    db.saveReturn(
                                        ReturnRecord(
                                            returnNo = "",
                                            returnType = "PURCHASE_RETURN",
                                            refId = pur.id,
                                            refNo = pur.billNo,
                                            partyId = pur.supplierId,
                                            partyName = pur.supplierName,
                                            totalAmount = total,
                                            refundMode = if (pur.paymentMode == "CREDIT") "CREDIT_ADJUST" else "CASH",
                                            items = listOf(
                                                ReturnItem(
                                                    productId = pi.productId,
                                                    productName = pi.productName,
                                                    unit = pi.unit,
                                                    qty = q,
                                                    unitPrice = pi.costPrice,
                                                    costPrice = pi.costPrice,
                                                    lineTotal = total
                                                )
                                            )
                                        )
                                    )
                                    Toast.makeText(this, "Purchase return recorded & stock updated", Toast.LENGTH_SHORT).show()
                                    loadReturns()
                                }
                            }
                            .setNegativeButton(getString(R.string.cancel), null)
                            .show()
                    }
                    .show()
            }
            .show()
    }

    private inner class ReturnsAdapter : RecyclerView.Adapter<ReturnsAdapter.VH>() {
        private var list = emptyList<ReturnRecord>()
        fun submit(items: List<ReturnRecord>) { list = items; notifyDataSetChanged() }

        inner class VH(val b: ItemPartyRowBinding) : RecyclerView.ViewHolder(b.root)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemPartyRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun getItemCount() = list.size
        override fun onBindViewHolder(holder: VH, position: Int) {
            val r = list[position]
            val cur = (application as OurPosApp).db.getStoreSettings().currencySymbol
            holder.b.tvName.text = "${r.returnNo} • ${r.returnType.replace('_', ' ')}"
            holder.b.tvSub.text = "${r.partyName} (Ref: ${r.refNo}) • ${Formatters.dateTime(r.createdAt)}"
            holder.b.tvBalance.text = Formatters.money(r.totalAmount, cur)
        }
    }
}
