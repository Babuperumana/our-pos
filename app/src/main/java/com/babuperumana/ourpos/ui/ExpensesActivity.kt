package com.babuperumana.ourpos.ui

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.babuperumana.ourpos.OurPosApp
import com.babuperumana.ourpos.R
import com.babuperumana.ourpos.data.Expense
import com.babuperumana.ourpos.data.PosDatabaseHelper
import com.babuperumana.ourpos.databinding.ActivityListScreenBinding
import com.babuperumana.ourpos.databinding.ItemPartyRowBinding
import com.babuperumana.ourpos.util.Formatters

class ExpensesActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListScreenBinding
    private lateinit var adapter: ExpenseAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(R.string.shop_expenses)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.tvHeaderSummary.visibility = View.VISIBLE
        adapter = ExpenseAdapter { exp ->
            AlertDialog.Builder(this)
                .setTitle(exp.title)
                .setPositiveButton(getString(R.string.delete)) { _, _ ->
                    (application as OurPosApp).db.deleteExpense(exp.id)
                    loadExpenses()
                }
                .setNegativeButton(getString(R.string.cancel), null)
                .show()
        }
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.rvList.adapter = adapter
        binding.fabAction.setOnClickListener { showAddDialog() }
        loadExpenses()
    }

    private fun loadExpenses() {
        val db = (application as OurPosApp).db
        val cur = db.getStoreSettings().currencySymbol
        val list = db.getExpenses()
        val total = list.sumOf { it.amount }
        binding.tvHeaderSummary.text = "${getString(R.string.expenses_title)}: ${Formatters.money(total, cur)}"
        adapter.submit(list)
    }

    private fun showAddDialog() {
        val db = (application as OurPosApp).db
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val etTitle = EditText(this).apply { hint = "Expense Title *" }
        val spCat = Spinner(this).apply {
            adapter = ArrayAdapter(this@ExpensesActivity, android.R.layout.simple_spinner_dropdown_item, PosDatabaseHelper.DEFAULT_EXPENSE_CATEGORIES)
        }
        val etAmt = EditText(this).apply {
            hint = "Amount *"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        val etNote = EditText(this).apply { hint = "Note (optional)" }
        box.addView(etTitle); box.addView(spCat); box.addView(etAmt); box.addView(etNote)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.expenses_title))
            .setView(box)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                val title = etTitle.text.toString().trim()
                val amt = Formatters.parseDouble(etAmt.text.toString(), 0.0)
                if (title.isNotEmpty() && amt > 0) {
                    db.saveExpense(
                        Expense(
                            title = title,
                            category = spCat.selectedItem.toString(),
                            amount = amt,
                            note = etNote.text.toString()
                        )
                    )
                    loadExpenses()
                }
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    private inner class ExpenseAdapter(val onClick: (Expense) -> Unit) : RecyclerView.Adapter<ExpenseAdapter.VH>() {
        private var list = emptyList<Expense>()
        fun submit(items: List<Expense>) { list = items; notifyDataSetChanged() }

        inner class VH(val b: ItemPartyRowBinding) : RecyclerView.ViewHolder(b.root)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemPartyRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun getItemCount() = list.size
        override fun onBindViewHolder(holder: VH, position: Int) {
            val e = list[position]
            val cur = (application as OurPosApp).db.getStoreSettings().currencySymbol
            holder.b.tvName.text = e.title
            holder.b.tvSub.text = "${e.category} • ${Formatters.date(e.expenseDate)} ${e.note}".trim()
            holder.b.tvBalance.text = Formatters.money(e.amount, cur)
            holder.itemView.setOnClickListener { onClick(e) }
        }
    }
}
