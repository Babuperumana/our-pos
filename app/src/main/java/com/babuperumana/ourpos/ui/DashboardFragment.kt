package com.babuperumana.ourpos.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.babuperumana.ourpos.OurPosApp
import com.babuperumana.ourpos.R
import com.babuperumana.ourpos.databinding.FragmentDashboardBinding
import com.babuperumana.ourpos.util.Formatters
import com.google.android.material.card.MaterialCardView

class DashboardFragment : Fragment() {
    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnQuickBill.setOnClickListener {
            (activity as? MainActivity)?.navigateToTab(R.id.nav_pos)
        }
        binding.btnQuickStock.setOnClickListener {
            (activity as? MainActivity)?.navigateToTab(R.id.nav_inventory)
        }
        binding.cardLowStock.setOnClickListener {
            (activity as? MainActivity)?.navigateToTab(R.id.nav_inventory)
        }
        binding.btnQuickPurchase.setOnClickListener {
            startActivity(Intent(requireContext(), PurchaseActivity::class.java))
        }
        binding.btnQuickReturns.setOnClickListener {
            startActivity(Intent(requireContext(), ReturnsActivity::class.java))
        }
        binding.btnQuickExpenses.setOnClickListener {
            startActivity(Intent(requireContext(), ExpensesActivity::class.java))
        }
        binding.btnQuickReports.setOnClickListener {
            startActivity(Intent(requireContext(), ReportsActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        refreshDashboard()
    }

    private fun refreshDashboard() {
        val db = (requireActivity().application as OurPosApp).db
        val settings = db.getStoreSettings()
        val cur = settings.currencySymbol
        val (start, end) = Formatters.todayRange()
        val summary = db.getReportSummary(start, end)

        binding.tvStoreTitle.text = settings.storeName
        binding.tvTodaySales.text = Formatters.money(summary.grossSales, cur)
        binding.tvTodayProfit.text = Formatters.money(summary.netProfit, cur)
        binding.tvOrdersCount.text = summary.invoiceCount.toString()
        binding.tvLowStock.text = summary.lowStockCount.toString()
        binding.tvPendingCredit.text = Formatters.money(summary.pendingCustomerCredit, cur)

        val container = binding.containerRecentBills
        container.removeAllViews()
        val recent = db.getSales(limit = 8)
        if (recent.isEmpty()) {
            val tv = TextView(requireContext()).apply {
                text = getString(R.string.no_bills_yet)
                setPadding(8, 16, 8, 16)
            }
            container.addView(tv)
            return
        }

        recent.forEach { sale ->
            val card = MaterialCardView(requireContext()).apply {
                radius = 20f
                cardElevation = 2f
                val lp = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = 16
                layoutParams = lp
                setOnClickListener {
                    startActivity(Intent(requireContext(), SalesHistoryActivity::class.java))
                }
            }
            val tv = TextView(requireContext()).apply {
                setPadding(28, 22, 28, 22)
                text = "${sale.invoiceNo}  •  ${sale.customerName}  (${sale.paymentMode})\n" +
                    "${Formatters.dateTime(sale.createdAt)}   |   ${Formatters.money(sale.totalAmount, cur)}" +
                    if (sale.status == "PARKED") "  [PARKED]" else ""
                textSize = 13f
            }
            card.addView(tv)
            container.addView(card)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
