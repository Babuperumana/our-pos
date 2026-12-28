package com.babuperumana.ourpos.ui

import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.babuperumana.ourpos.OurPosApp
import com.babuperumana.ourpos.R
import com.babuperumana.ourpos.data.Customer
import com.babuperumana.ourpos.data.Supplier
import com.babuperumana.ourpos.databinding.DialogPartyBinding
import com.babuperumana.ourpos.databinding.FragmentPartiesBinding
import com.babuperumana.ourpos.databinding.ItemPartyRowBinding
import com.babuperumana.ourpos.util.Formatters
import com.google.android.material.tabs.TabLayout

class PartiesFragment : Fragment() {
    private var _binding: FragmentPartiesBinding? = null
    private val binding get() = _binding!!
    private var isCustomerTab = true
    private lateinit var adapter: PartyAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPartiesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = PartyAdapter { row ->
            if (isCustomerTab) showCustomerOptions(row.customer!!) else showSupplierOptions(row.supplier!!)
        }
        binding.rvParties.layoutManager = LinearLayoutManager(requireContext())
        binding.rvParties.adapter = adapter

        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                isCustomerTab = tab.position == 0
                loadParties()
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = loadParties()
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        binding.fabAddParty.setOnClickListener {
            if (isCustomerTab) showCustomerDialog(null) else showSupplierDialog(null)
        }
    }

    override fun onResume() {
        super.onResume()
        loadParties()
    }

    private fun loadParties() {
        val db = (requireActivity().application as OurPosApp).db
        val q = binding.etSearch.text?.toString().orEmpty()
        val rows = if (isCustomerTab) {
            db.getCustomers(q).map { PartyRow(it.name, "${it.phone} ${it.address}".trim(), it.creditBalance, customer = it) }
        } else {
            db.getSuppliers(q).map { PartyRow(it.name, "${it.phone} ${it.address}".trim(), it.payableBalance, supplier = it) }
        }
        adapter.submit(rows)
    }

    private fun showCustomerOptions(c: Customer) {
        val db = (requireActivity().application as OurPosApp).db
        val opts = arrayOf(getString(R.string.receive_payment), "Edit", getString(R.string.delete))
        AlertDialog.Builder(requireContext())
            .setTitle(c.name)
            .setItems(opts) { _, idx ->
                when (idx) {
                    0 -> promptAmount(getString(R.string.receive_payment), c.creditBalance) { amt ->
                        db.recordCustomerCreditPayment(c.id, amt)
                        loadParties()
                    }
                    1 -> showCustomerDialog(c)
                    2 -> { db.deleteCustomer(c.id); loadParties() }
                }
            }
            .show()
    }

    private fun showSupplierOptions(s: Supplier) {
        val db = (requireActivity().application as OurPosApp).db
        val opts = arrayOf(getString(R.string.pay_supplier), "Edit", getString(R.string.delete))
        AlertDialog.Builder(requireContext())
            .setTitle(s.name)
            .setItems(opts) { _, idx ->
                when (idx) {
                    0 -> promptAmount(getString(R.string.pay_supplier), s.payableBalance) { amt ->
                        db.recordSupplierPayment(s.id, amt)
                        loadParties()
                    }
                    1 -> showSupplierDialog(s)
                    2 -> { db.deleteSupplier(s.id); loadParties() }
                }
            }
            .show()
    }

    private fun promptAmount(title: String, defaultAmt: Double, onSave: (Double) -> Unit) {
        val et = EditText(requireContext()).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(if (defaultAmt > 0) String.format("%.2f", defaultAmt) else "")
        }
        AlertDialog.Builder(requireContext())
            .setTitle(title)
            .setView(et)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                val amt = Formatters.parseDouble(et.text.toString(), 0.0)
                if (amt > 0) onSave(amt)
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    private fun showCustomerDialog(existing: Customer?) {
        val db = (requireActivity().application as OurPosApp).db
        val d = DialogPartyBinding.inflate(layoutInflater)
        existing?.let {
            d.etName.setText(it.name)
            d.etPhone.setText(it.phone)
            d.etEmail.setText(it.email)
            d.etAddress.setText(it.address)
            d.etGstin.setText(it.gstin)
        }
        AlertDialog.Builder(requireContext())
            .setTitle(if (existing == null) getString(R.string.add_customer) else existing.name)
            .setView(d.root)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                val name = d.etName.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    Toast.makeText(requireContext(), getString(R.string.name_required), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                db.saveCustomer(
                    Customer(
                        id = existing?.id ?: 0L,
                        name = name,
                        phone = d.etPhone.text?.toString().orEmpty(),
                        email = d.etEmail.text?.toString().orEmpty(),
                        address = d.etAddress.text?.toString().orEmpty(),
                        gstin = d.etGstin.text?.toString().orEmpty(),
                        creditBalance = existing?.creditBalance ?: 0.0
                    )
                )
                loadParties()
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    private fun showSupplierDialog(existing: Supplier?) {
        val db = (requireActivity().application as OurPosApp).db
        val d = DialogPartyBinding.inflate(layoutInflater)
        existing?.let {
            d.etName.setText(it.name)
            d.etPhone.setText(it.phone)
            d.etEmail.setText(it.email)
            d.etAddress.setText(it.address)
            d.etGstin.setText(it.gstin)
        }
        AlertDialog.Builder(requireContext())
            .setTitle(if (existing == null) getString(R.string.add_supplier) else existing.name)
            .setView(d.root)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                val name = d.etName.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    Toast.makeText(requireContext(), getString(R.string.name_required), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                db.saveSupplier(
                    Supplier(
                        id = existing?.id ?: 0L,
                        name = name,
                        phone = d.etPhone.text?.toString().orEmpty(),
                        email = d.etEmail.text?.toString().orEmpty(),
                        address = d.etAddress.text?.toString().orEmpty(),
                        gstin = d.etGstin.text?.toString().orEmpty(),
                        payableBalance = existing?.payableBalance ?: 0.0
                    )
                )
                loadParties()
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private data class PartyRow(
        val name: String,
        val sub: String,
        val balance: Double,
        val customer: Customer? = null,
        val supplier: Supplier? = null
    )

    private inner class PartyAdapter(
        private val onClick: (PartyRow) -> Unit
    ) : RecyclerView.Adapter<PartyAdapter.VH>() {
        private var list = emptyList<PartyRow>()
        fun submit(items: List<PartyRow>) { list = items; notifyDataSetChanged() }

        inner class VH(val b: ItemPartyRowBinding) : RecyclerView.ViewHolder(b.root)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemPartyRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun getItemCount() = list.size
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            val cur = (requireActivity().application as OurPosApp).db.getStoreSettings().currencySymbol
            holder.b.tvName.text = item.name
            holder.b.tvSub.text = item.sub.ifBlank { "-" }
            holder.b.tvBalance.text = Formatters.money(item.balance, cur)
            holder.b.tvBalance.setTextColor(
                ContextCompat.getColor(
                    requireContext(),
                    if (item.balance > 0.01) R.color.warning else R.color.success
                )
            )
            holder.itemView.setOnClickListener { onClick(item) }
        }
    }
}
