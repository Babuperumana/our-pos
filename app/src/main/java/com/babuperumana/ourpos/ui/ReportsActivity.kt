package com.babuperumana.ourpos.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.babuperumana.ourpos.OurPosApp
import com.babuperumana.ourpos.R
import com.babuperumana.ourpos.data.ReportSummary
import com.babuperumana.ourpos.databinding.ActivityReportsBinding
import com.babuperumana.ourpos.util.CsvBackupHelper
import com.babuperumana.ourpos.util.Formatters
import com.babuperumana.ourpos.util.PdfExporter

class ReportsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityReportsBinding
    private var currentSummary = ReportSummary()
    private var currentLabel = "Today"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityReportsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(R.string.reports_title)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.chipGroupPeriod.setOnCheckedStateChangeListener { _, _ -> refreshReport() }

        binding.btnExportPdf.setOnClickListener {
            val db = (application as OurPosApp).db
            val pdf = PdfExporter.exportReportPdf(
                this,
                getString(R.string.reports_title),
                currentLabel,
                currentSummary,
                db.getStoreSettings()
            )
            PdfExporter.shareFile(this, pdf, "application/pdf", getString(R.string.reports_title))
        }

        binding.btnExportCsv.setOnClickListener {
            val db = (application as OurPosApp).db
            val csv = CsvBackupHelper.exportSalesCsv(this, db)
            PdfExporter.shareFile(this, csv, "text/csv", getString(R.string.export_sales_csv))
        }

        refreshReport()
    }

    private fun refreshReport() {
        val db = (application as OurPosApp).db
        val cur = db.getStoreSettings().currencySymbol
        val (from, to) = when (binding.chipGroupPeriod.checkedChipId) {
            R.id.chip_week -> {
                currentLabel = getString(R.string.this_week)
                Formatters.weekRange()
            }
            R.id.chip_month -> {
                currentLabel = getString(R.string.this_month)
                Formatters.monthRange()
            }
            R.id.chip_all -> {
                currentLabel = getString(R.string.all_time)
                0L to System.currentTimeMillis()
            }
            else -> {
                currentLabel = getString(R.string.today)
                Formatters.todayRange()
            }
        }

        val s = db.getReportSummary(from, to)
        currentSummary = s

        binding.tvPnlSummary.text = buildString {
            appendLine("Invoices: ${s.invoiceCount}")
            appendLine("Gross Sales: ${Formatters.money(s.grossSales, cur)}")
            appendLine("Discounts: ${Formatters.money(s.totalDiscounts, cur)}")
            appendLine("Tax / GST Collected: ${Formatters.money(s.taxCollected, cur)}")
            appendLine("Sales Returns: ${Formatters.money(s.salesReturns, cur)}")
            appendLine("Cost of Goods (COGS): ${Formatters.money(s.cogs, cur)}")
            appendLine("Gross Profit: ${Formatters.money(s.grossProfit, cur)}")
            appendLine("Expenses: ${Formatters.money(s.totalExpenses, cur)}")
            appendLine("NET PROFIT / LOSS: ${Formatters.money(s.netProfit, cur)}")
            appendLine("--------------------------------")
            appendLine("Cash: ${Formatters.money(s.cashSales, cur)} | UPI: ${Formatters.money(s.upiSales, cur)}")
            appendLine("Card: ${Formatters.money(s.cardSales, cur)} | Credit: ${Formatters.money(s.creditSales, cur)}")
            appendLine("Purchases: ${Formatters.money(s.totalPurchases, cur)} | Returns: ${Formatters.money(s.purchaseReturns, cur)}")
            appendLine("Stock Value (Cost): ${Formatters.money(s.stockValuationCost, cur)}")
            appendLine("Stock Value (Selling): ${Formatters.money(s.stockValuationSell, cur)}")
            appendLine("Low Stock Items: ${s.lowStockCount}")
            appendLine("Customer Credit Due: ${Formatters.money(s.pendingCustomerCredit, cur)}")
            append("Supplier Payable Due: ${Formatters.money(s.pendingSupplierPayable, cur)}")
        }

        val topProducts = db.getProductSalesBreakdown(from, to)
        binding.tvProductBreakdown.text = if (topProducts.isEmpty()) {
            "Top Products: No sales in selected period."
        } else {
            buildString {
                appendLine("Top Selling Products:")
                topProducts.forEachIndexed { idx, row ->
                    appendLine("${idx + 1}. ${row.productName} (${Formatters.qty(row.qtySold)}) -> Rev: ${Formatters.money(row.totalRevenue, cur)} | Profit: ${Formatters.money(row.profit, cur)}")
                }
            }
        }
    }
}
