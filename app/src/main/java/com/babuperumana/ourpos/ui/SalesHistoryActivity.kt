package com.babuperumana.ourpos.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.babuperumana.ourpos.OurPosApp
import com.babuperumana.ourpos.R
import com.babuperumana.ourpos.data.CartManager
import com.babuperumana.ourpos.data.Sale
import com.babuperumana.ourpos.databinding.ActivityListScreenBinding
import com.babuperumana.ourpos.databinding.ItemPartyRowBinding
import com.babuperumana.ourpos.util.EscPosPrinter
import com.babuperumana.ourpos.util.Formatters
import com.babuperumana.ourpos.util.PdfExporter
import kotlin.concurrent.thread

class SalesHistoryActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListScreenBinding
    private lateinit var adapter: SalesAdapter
    private var parkedOnly = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        parkedOnly = intent.getBooleanExtra("parked_only", false)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(R.string.sales_history)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.fabAction.visibility = View.GONE
        binding.tvHeaderSummary.visibility = View.VISIBLE
        binding.tvHeaderSummary.setOnClickListener {
            parkedOnly = !parkedOnly
            loadSales()
        }

        adapter = SalesAdapter { sale -> showSaleActions(sale) }
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.rvList.adapter = adapter
        loadSales()
    }

    private fun loadSales() {
        val db = (application as OurPosApp).db
        val list = db.getSales(statusFilter = if (parkedOnly) "PARKED" else null)
        binding.tvHeaderSummary.text = if (parkedOnly) {
            "Showing Parked Bills (${list.size}) — Tap to show All"
        } else {
            "Showing All Bills (${list.size}) — Tap to filter Parked"
        }
        adapter.submit(list)
    }

    private fun showSaleActions(sale: Sale) {
        val db = (application as OurPosApp).db
        val settings = db.getStoreSettings()
        if (sale.status == "PARKED") {
            val opts = arrayOf("Resume in Billing", getString(R.string.delete))
            AlertDialog.Builder(this)
                .setTitle("${sale.invoiceNo} (Parked)")
                .setItems(opts) { _, idx ->
                    if (idx == 0) {
                        CartManager.loadFromSale(sale, db)
                        Toast.makeText(this, "Loaded into Billing Cart", Toast.LENGTH_SHORT).show()
                        finish()
                    } else {
                        db.deleteParkedSale(sale.id)
                        loadSales()
                    }
                }
                .show()
            return
        }

        val opts = arrayOf(
            getString(R.string.print_receipt),
            getString(R.string.share_pdf),
            getString(R.string.share_whatsapp),
            getString(R.string.open_cash_drawer)
        )
        AlertDialog.Builder(this)
            .setTitle("${sale.invoiceNo} • ${Formatters.money(sale.totalAmount, settings.currencySymbol)}")
            .setItems(opts) { _, idx ->
                when (idx) {
                    0 -> thread {
                        val res = EscPosPrinter.printBytes(this, settings, EscPosPrinter.buildSaleReceiptBytes(sale, settings))
                        runOnUiThread {
                            Toast.makeText(this, if (res.isSuccess) "Printed!" else (res.exceptionOrNull()?.message ?: "Error"), Toast.LENGTH_SHORT).show()
                        }
                    }
                    1 -> {
                        val pdf = PdfExporter.exportInvoicePdf(this, sale, settings)
                        PdfExporter.shareFile(this, pdf, "application/pdf", sale.invoiceNo)
                    }
                    2 -> PdfExporter.shareText(this, PdfExporter.buildTextReceipt(sale, settings), sale.invoiceNo)
                    3 -> thread {
                        val res = EscPosPrinter.openCashDrawer(this, settings)
                        runOnUiThread {
                            Toast.makeText(this, if (res.isSuccess) "Drawer opened" else (res.exceptionOrNull()?.message ?: "Error"), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .show()
    }

    private inner class SalesAdapter(val onClick: (Sale) -> Unit) : RecyclerView.Adapter<SalesAdapter.VH>() {
        private var list = emptyList<Sale>()
        fun submit(items: List<Sale>) { list = items; notifyDataSetChanged() }

        inner class VH(val b: ItemPartyRowBinding) : RecyclerView.ViewHolder(b.root)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemPartyRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun getItemCount() = list.size
        override fun onBindViewHolder(holder: VH, position: Int) {
            val s = list[position]
            val cur = (application as OurPosApp).db.getStoreSettings().currencySymbol
            holder.b.tvName.text = "${s.invoiceNo}  ${if (s.status == "PARKED") "[PARKED]" else ""}"
            holder.b.tvSub.text = "${s.customerName} • ${s.paymentMode} • ${Formatters.dateTime(s.createdAt)}"
            holder.b.tvBalance.text = Formatters.money(s.totalAmount, cur)
            holder.itemView.setOnClickListener { onClick(s) }
        }
    }
}
