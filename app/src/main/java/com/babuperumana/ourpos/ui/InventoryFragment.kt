package com.babuperumana.ourpos.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.babuperumana.ourpos.OurPosApp
import com.babuperumana.ourpos.R
import com.babuperumana.ourpos.data.Category
import com.babuperumana.ourpos.data.PosDatabaseHelper
import com.babuperumana.ourpos.data.Product
import com.babuperumana.ourpos.databinding.DialogProductBinding
import com.babuperumana.ourpos.databinding.FragmentInventoryBinding
import com.babuperumana.ourpos.databinding.ItemInventoryRowBinding
import com.babuperumana.ourpos.util.BarcodeHelper
import com.babuperumana.ourpos.util.CsvBackupHelper
import com.babuperumana.ourpos.util.Formatters
import com.babuperumana.ourpos.util.PdfExporter
import java.io.File
import java.io.FileOutputStream

class InventoryFragment : Fragment() {
    private var _binding: FragmentInventoryBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: InventoryAdapter
    private var pendingImagePath: String = ""
    private var previewImageView: ImageView? = null

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            saveCompressedImage(uri)?.let { path ->
                pendingImagePath = path
                previewImageView?.setImageBitmap(BitmapFactory.decodeFile(path))
            }
        }
    }

    private val importCsvLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val db = (requireActivity().application as OurPosApp).db
            val count = CsvBackupHelper.importProductsFromCsvUri(requireContext(), uri, db)
            Toast.makeText(requireContext(), "Imported $count products", Toast.LENGTH_SHORT).show()
            loadProducts()
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentInventoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = InventoryAdapter { product -> showProductOptions(product) }
        binding.rvInventory.layoutManager = LinearLayoutManager(requireContext())
        binding.rvInventory.adapter = adapter

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = loadProducts()
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        binding.chipLowStock.setOnCheckedChangeListener { _, _ -> loadProducts() }

        binding.btnScan.setOnClickListener {
            BarcodeHelper.scan(
                requireContext(),
                onResult = { code -> binding.etSearch.setText(code) },
                onError = { msg -> Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show() }
            )
        }

        binding.fabAddProduct.setOnClickListener { showProductDialog(null) }
        binding.btnCategories.setOnClickListener { showCategoriesDialog() }
        binding.btnStockHistory.setOnClickListener { showStockHistoryDialog(null) }
        binding.btnImportCsv.setOnClickListener {
            importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
        }
        binding.btnExportCsv.setOnClickListener {
            val db = (requireActivity().application as OurPosApp).db
            val csv = CsvBackupHelper.exportProductsCsv(requireContext(), db)
            PdfExporter.shareFile(requireContext(), csv, "text/csv", getString(R.string.export_csv))
        }
    }

    override fun onResume() {
        super.onResume()
        loadProducts()
    }

    private fun loadProducts() {
        val db = (requireActivity().application as OurPosApp).db
        val q = binding.etSearch.text?.toString().orEmpty()
        val lowOnly = binding.chipLowStock.isChecked
        adapter.submit(db.getProducts(query = q, lowStockOnly = lowOnly))
    }

    private fun showProductOptions(product: Product) {
        val opts = arrayOf(
            "Edit Product",
            getString(R.string.adjust_stock),
            getString(R.string.stock_history),
            getString(R.string.delete)
        )
        AlertDialog.Builder(requireContext())
            .setTitle(product.name)
            .setItems(opts) { _, idx ->
                when (idx) {
                    0 -> showProductDialog(product)
                    1 -> showAdjustStockDialog(product)
                    2 -> showStockHistoryDialog(product.id)
                    3 -> {
                        (requireActivity().application as OurPosApp).db.deleteProduct(product.id)
                        loadProducts()
                    }
                }
            }
            .show()
    }

    private fun showAdjustStockDialog(product: Product) {
        val db = (requireActivity().application as OurPosApp).db
        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val etDelta = EditText(requireContext()).apply {
            hint = "Qty (+10 to add, -2 to remove)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_SIGNED or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        val etReason = EditText(requireContext()).apply {
            hint = "Reason (e.g. Damaged / Audit)"
        }
        layout.addView(etDelta)
        layout.addView(etReason)

        AlertDialog.Builder(requireContext())
            .setTitle("${getString(R.string.adjust_stock)}: ${product.name}")
            .setView(layout)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                val delta = Formatters.parseDouble(etDelta.text.toString(), 0.0)
                if (delta != 0.0) {
                    db.adjustStock(product.id, delta, etReason.text.toString().ifBlank { "Manual adjustment" })
                    loadProducts()
                }
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    private fun showStockHistoryDialog(productId: Long?) {
        val db = (requireActivity().application as OurPosApp).db
        val items = db.getStockMovements(productId, 80)
        val lines = if (items.isEmpty()) {
            arrayOf("No stock movements recorded yet.")
        } else {
            items.map { m ->
                val sign = if (m.changeQty >= 0) "+" else ""
                "${m.productName} | $sign${Formatters.qty(m.changeQty)} -> ${Formatters.qty(m.afterQty)} (${m.movementType})\n${Formatters.dateTime(m.createdAt)} ${m.refNote}"
            }.toTypedArray()
        }
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.stock_history))
            .setItems(lines, null)
            .setPositiveButton(getString(R.string.done), null)
            .show()
    }

    private fun showCategoriesDialog() {
        val db = (requireActivity().application as OurPosApp).db
        val cats = db.getCategories()
        val names = cats.map { "${it.name} (${it.colorHex})" }.toTypedArray()
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.manage_categories))
            .setItems(names) { _, idx ->
                val cat = cats[idx]
                if (cat.id != 1L) {
                    AlertDialog.Builder(requireContext())
                        .setTitle(cat.name)
                        .setPositiveButton(getString(R.string.delete)) { _, _ ->
                            db.deleteCategory(cat.id)
                            loadProducts()
                        }
                        .setNegativeButton(getString(R.string.cancel), null)
                        .show()
                }
            }
            .setPositiveButton("Add Category") { _, _ ->
                val et = EditText(requireContext()).apply { hint = "Category Name" }
                val palette = listOf("#1565C0", "#2E7D32", "#EF6C00", "#6A1B9A", "#00838F", "#C62828")
                AlertDialog.Builder(requireContext())
                    .setTitle("New Category")
                    .setView(et)
                    .setPositiveButton(getString(R.string.save)) { _, _ ->
                        val name = et.text.toString().trim()
                        if (name.isNotEmpty()) {
                            db.saveCategory(Category(name = name, colorHex = palette[cats.size % palette.size]))
                        }
                    }
                    .setNegativeButton(getString(R.string.cancel), null)
                    .show()
            }
            .setNegativeButton(getString(R.string.done), null)
            .show()
    }

    private fun showProductDialog(existing: Product?) {
        val db = (requireActivity().application as OurPosApp).db
        val dBinding = DialogProductBinding.inflate(layoutInflater)
        pendingImagePath = existing?.imagePath.orEmpty()
        previewImageView = dBinding.ivProductPreview

        if (pendingImagePath.isNotEmpty() && File(pendingImagePath).exists()) {
            dBinding.ivProductPreview.setImageBitmap(BitmapFactory.decodeFile(pendingImagePath))
        }

        val categories = db.getCategories()
        dBinding.spCategory.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            categories.map { it.name }
        )
        dBinding.spUnit.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            PosDatabaseHelper.DEFAULT_UNITS
        )

        if (existing != null) {
            dBinding.etName.setText(existing.name)
            dBinding.etBarcode.setText(existing.barcode)
            dBinding.etSku.setText(existing.sku)
            dBinding.etCost.setText(existing.costPrice.toString())
            dBinding.etSell.setText(existing.sellingPrice.toString())
            dBinding.etMrp.setText(existing.mrp.toString())
            dBinding.etTax.setText(existing.taxPercent.toString())
            dBinding.etStock.setText(existing.stockQty.toString())
            dBinding.etLowStock.setText(existing.lowStockAlert.toString())
            val catIdx = categories.indexOfFirst { it.id == existing.categoryId }.coerceAtLeast(0)
            dBinding.spCategory.setSelection(catIdx)
            val unitIdx = PosDatabaseHelper.DEFAULT_UNITS.indexOf(existing.unit).coerceAtLeast(0)
            dBinding.spUnit.setSelection(unitIdx)
        } else {
            dBinding.etLowStock.setText("5")
        }

        dBinding.btnPickImage.setOnClickListener { pickImageLauncher.launch("image/*") }
        dBinding.btnScanBarcode.setOnClickListener {
            BarcodeHelper.scan(
                requireContext(),
                onResult = { code -> dBinding.etBarcode.setText(code) },
                onError = { msg -> Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show() }
            )
        }

        AlertDialog.Builder(requireContext())
            .setTitle(if (existing == null) getString(R.string.add_product) else existing.name)
            .setView(dBinding.root)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                val name = dBinding.etName.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    Toast.makeText(requireContext(), getString(R.string.product_name), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val cat = categories.getOrNull(dBinding.spCategory.selectedItemPosition)
                val unit = PosDatabaseHelper.DEFAULT_UNITS.getOrElse(dBinding.spUnit.selectedItemPosition) { "Pcs" }
                val product = Product(
                    id = existing?.id ?: 0L,
                    name = name,
                    sku = dBinding.etSku.text?.toString().orEmpty(),
                    barcode = dBinding.etBarcode.text?.toString().orEmpty(),
                    categoryId = cat?.id ?: 1L,
                    unit = unit,
                    costPrice = Formatters.parseDouble(dBinding.etCost.text?.toString()),
                    sellingPrice = Formatters.parseDouble(dBinding.etSell.text?.toString()),
                    mrp = Formatters.parseDouble(dBinding.etMrp.text?.toString()),
                    taxPercent = Formatters.parseDouble(dBinding.etTax.text?.toString()),
                    stockQty = Formatters.parseDouble(dBinding.etStock.text?.toString()),
                    lowStockAlert = Formatters.parseDouble(dBinding.etLowStock.text?.toString(), 5.0),
                    imagePath = pendingImagePath
                )
                db.saveProduct(product)
                loadProducts()
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    private fun saveCompressedImage(uri: Uri): String? {
        return try {
            requireContext().contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return null
                val scaled = Bitmap.createScaledBitmap(bmp, 256, 256, true)
                val dir = File(requireContext().filesDir, "images").apply { mkdirs() }
                val outFile = File(dir, "prod_${System.currentTimeMillis()}.jpg")
                FileOutputStream(outFile).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
                }
                outFile.absolutePath
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        previewImageView = null
        _binding = null
    }

    private inner class InventoryAdapter(
        private val onClick: (Product) -> Unit
    ) : RecyclerView.Adapter<InventoryAdapter.VH>() {
        private var list: List<Product> = emptyList()

        fun submit(items: List<Product>) {
            list = items
            notifyDataSetChanged()
        }

        inner class VH(val b: ItemInventoryRowBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            return VH(ItemInventoryRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        }

        override fun getItemCount() = list.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val p = list[position]
            val cur = (requireActivity().application as OurPosApp).db.getStoreSettings().currencySymbol
            holder.b.tvName.text = p.name
            holder.b.tvMeta.text = "${p.categoryName} • ${p.barcode.ifBlank { p.sku.ifBlank { p.unit } }}"
            holder.b.tvPrice.text = Formatters.money(p.sellingPrice, cur)
            holder.b.tvStock.text = "${Formatters.qty(p.stockQty)} ${p.unit}"
            val isLow = p.stockQty <= p.lowStockAlert
            holder.b.tvStock.setTextColor(
                ContextCompat.getColor(
                    requireContext(),
                    if (isLow) R.color.danger else R.color.success
                )
            )
            if (p.imagePath.isNotEmpty() && File(p.imagePath).exists()) {
                holder.b.ivThumb.setImageBitmap(BitmapFactory.decodeFile(p.imagePath))
            } else {
                holder.b.ivThumb.setImageDrawable(null)
                try {
                    holder.b.ivThumb.setBackgroundColor(Color.parseColor(p.categoryColor))
                } catch (_: Exception) {
                    holder.b.ivThumb.setBackgroundColor(Color.DKGRAY)
                }
            }
            holder.itemView.setOnClickListener { onClick(p) }
        }
    }
}
