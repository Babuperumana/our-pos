package com.babuperumana.ourpos.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.babuperumana.ourpos.OurPosApp
import com.babuperumana.ourpos.R
import com.babuperumana.ourpos.data.StoreSettings
import com.babuperumana.ourpos.databinding.ActivitySettingsBinding
import com.babuperumana.ourpos.util.CsvBackupHelper
import com.babuperumana.ourpos.util.EscPosPrinter
import com.babuperumana.ourpos.util.PdfExporter
import kotlin.concurrent.thread

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding

    private val printerTypeKeys = listOf("NONE", "ESP32_WIFI", "ESP32_BLE", "WIFI", "BLUETOOTH", "USB")
    private val printerTypeLabels = listOf(
        "None",
        "ESP32-POS80 Wi-Fi (http://pos80.local)",
        "ESP32-POS80 BLE (POS-80-Wireless)",
        "Wi-Fi / LAN RAW (Port 9100)",
        "Bluetooth Classic (SPP)",
        "USB OTG Thermal Printer"
    )
    private val paperLabels = listOf("80mm (560 dots / 48 chars)", "58mm (384 dots / 32 chars)")
    private val langKeys = listOf("en", "ml")
    private val langLabels = listOf("English", "മലയാളം (Malayalam)")

    private val btPermLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        pickBluetoothPrinter()
    }

    private val restoreLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val db = (application as OurPosApp).db
            val ok = CsvBackupHelper.restoreDatabaseBackup(this, uri, db)
            Toast.makeText(
                this,
                if (ok) "Backup restored! Restart app if needed." else "Restore failed",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(R.string.store_printer_settings)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.spPrinterType.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, printerTypeLabels)
        binding.spPaperWidth.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, paperLabels)
        binding.spLanguage.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, langLabels)

        loadSettings()

        binding.spPrinterType.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, pos: Int, id: Long) {
                val key = printerTypeKeys[pos]
                val curAddr = binding.etPrinterAddress.text?.toString().orEmpty()
                if (key == "ESP32_WIFI" && curAddr.isBlank()) {
                    binding.etPrinterAddress.setText("http://pos80.local")
                } else if (key == "ESP32_BLE" && (curAddr.isBlank() || curAddr.startsWith("http"))) {
                    binding.etPrinterAddress.setText("POS-80-Wireless")
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        binding.btnPickBt.setOnClickListener {
            if (!EscPosPrinter.hasBluetoothPermission(this)) {
                val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
                } else {
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                }
                btPermLauncher.launch(perms)
            } else {
                pickBluetoothPrinter()
            }
        }

        binding.btnEsp32Status.setOnClickListener {
            val addr = binding.etPrinterAddress.text?.toString().orEmpty()
            thread {
                val res = EscPosPrinter.fetchEsp32Status(addr)
                runOnUiThread {
                    if (res.isSuccess) {
                        val st = res.getOrThrow()
                        AlertDialog.Builder(this)
                            .setTitle("ESP32-POS80 Status")
                            .setMessage(
                                "USB Printer: ${if (st.usbConnected) "Online (${st.usbProduct})" else "Disconnected"}\n" +
                                    "VID:PID: ${st.usbVid}:${st.usbPid}\n" +
                                    "IP: ${st.ip}\n" +
                                    "BLE Name: ${st.bleName}\n" +
                                    "Paper Dots: ${st.paperWidth}\n" +
                                    "Jobs Printed: ${st.jobsPrinted}"
                            )
                            .setPositiveButton(getString(R.string.done), null)
                            .show()
                    } else {
                        Toast.makeText(this, res.exceptionOrNull()?.message ?: "Status failed", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        binding.btnCashDrawer.setOnClickListener {
            val s = collectSettings()
            thread {
                val res = EscPosPrinter.openCashDrawer(this, s)
                runOnUiThread {
                    Toast.makeText(
                        this,
                        if (res.isSuccess) "Cash drawer triggered!" else (res.exceptionOrNull()?.message ?: "Failed"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        binding.btnTestPrint.setOnClickListener {
            val s = collectSettings()
            if (s.printerType == "ESP32_BLE" && !EscPosPrinter.hasBleScanPermission(this)) {
                val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
                } else {
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                }
                btPermLauncher.launch(perms)
                return@setOnClickListener
            }
            thread {
                val res = EscPosPrinter.printBytes(this, s, EscPosPrinter.buildTestBytes(s))
                runOnUiThread {
                    Toast.makeText(
                        this,
                        if (res.isSuccess) "Test print sent!" else (res.exceptionOrNull()?.message ?: "Print failed"),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        binding.btnSaveSettings.setOnClickListener {
            val db = (application as OurPosApp).db
            val oldLang = db.getStoreSettings().appLanguage
            val updated = collectSettings()
            db.saveStoreSettings(updated)
            Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show()
            if (oldLang != updated.appLanguage) {
                AppCompatDelegate.setApplicationLocales(
                    LocaleListCompat.forLanguageTags(updated.appLanguage)
                )
            }
        }

        binding.btnBackupDb.setOnClickListener {
            val db = (application as OurPosApp).db
            val file = CsvBackupHelper.exportDatabaseBackup(this, db)
            PdfExporter.shareFile(this, file, "application/octet-stream", getString(R.string.backup_db))
        }

        binding.btnRestoreDb.setOnClickListener {
            restoreLauncher.launch(arrayOf("*/*"))
        }
    }

    private fun pickBluetoothPrinter() {
        val paired = EscPosPrinter.getPairedPrinters(this)
        if (paired.isEmpty()) {
            Toast.makeText(this, "No paired Bluetooth devices found", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = paired.map { "${it.first} (${it.second})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.pick_bt_printer))
            .setItems(labels) { _, idx ->
                binding.etPrinterAddress.setText(paired[idx].second)
            }
            .show()
    }

    private fun loadSettings() {
        val s = (application as OurPosApp).db.getStoreSettings()
        binding.etStoreName.setText(s.storeName)
        binding.etTagline.setText(s.tagline)
        binding.etPhone.setText(s.phone)
        binding.etAddress.setText(s.address)
        binding.etGstin.setText(s.gstin)
        binding.etUpiId.setText(s.upiId)
        binding.etUpiName.setText(s.upiName)
        binding.etCurrency.setText(s.currencySymbol)
        binding.etFooter.setText(s.receiptFooter)
        binding.swTaxInclusive.isChecked = s.taxInclusive

        binding.spPrinterType.setSelection(printerTypeKeys.indexOf(s.printerType).coerceAtLeast(0))
        binding.etPrinterAddress.setText(s.printerAddress)
        binding.etPrinterPort.setText(s.printerPort.toString())
        binding.spPaperWidth.setSelection(if (s.paperWidthChars >= 42) 0 else 1)
        binding.swRasterPrint.isChecked = s.rasterPrint
        binding.swAutoPrint.isChecked = s.autoPrint
        binding.swPrintUpiQr.isChecked = s.printUpiQr
        binding.spLanguage.setSelection(langKeys.indexOf(s.appLanguage).coerceAtLeast(0))
    }

    private fun collectSettings(): StoreSettings {
        val old = (application as OurPosApp).db.getStoreSettings()
        val pType = printerTypeKeys[binding.spPrinterType.selectedItemPosition]
        val paperChars = if (binding.spPaperWidth.selectedItemPosition == 0) 48 else 32
        val lang = langKeys[binding.spLanguage.selectedItemPosition]
        return old.copy(
            storeName = binding.etStoreName.text?.toString()?.ifBlank { "My Retail Store" } ?: "My Retail Store",
            tagline = binding.etTagline.text?.toString().orEmpty(),
            phone = binding.etPhone.text?.toString().orEmpty(),
            address = binding.etAddress.text?.toString().orEmpty(),
            gstin = binding.etGstin.text?.toString().orEmpty(),
            upiId = binding.etUpiId.text?.toString().orEmpty(),
            upiName = binding.etUpiName.text?.toString().orEmpty(),
            currencySymbol = binding.etCurrency.text?.toString()?.ifBlank { "₹" } ?: "₹",
            receiptFooter = binding.etFooter.text?.toString().orEmpty(),
            taxInclusive = binding.swTaxInclusive.isChecked,
            printerType = pType,
            printerAddress = binding.etPrinterAddress.text?.toString().orEmpty(),
            printerPort = binding.etPrinterPort.text?.toString()?.toIntOrNull() ?: 9100,
            paperWidthChars = paperChars,
            rasterPrint = binding.swRasterPrint.isChecked,
            autoPrint = binding.swAutoPrint.isChecked,
            printUpiQr = binding.swPrintUpiQr.isChecked,
            appLanguage = lang
        )
    }
}
