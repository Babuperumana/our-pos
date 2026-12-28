package com.babuperumana.ourpos.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.babuperumana.ourpos.databinding.FragmentMoreBinding

class MoreFragment : Fragment() {
    private var _binding: FragmentMoreBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentMoreBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnSalesHistory.setOnClickListener {
            startActivity(Intent(requireContext(), SalesHistoryActivity::class.java))
        }
        binding.btnPurchases.setOnClickListener {
            startActivity(Intent(requireContext(), PurchaseActivity::class.java))
        }
        binding.btnReturns.setOnClickListener {
            startActivity(Intent(requireContext(), ReturnsActivity::class.java))
        }
        binding.btnExpenses.setOnClickListener {
            startActivity(Intent(requireContext(), ExpensesActivity::class.java))
        }
        binding.btnReports.setOnClickListener {
            startActivity(Intent(requireContext(), ReportsActivity::class.java))
        }
        binding.btnSettings.setOnClickListener {
            startActivity(Intent(requireContext(), SettingsActivity::class.java))
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
