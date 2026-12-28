package com.babuperumana.ourpos.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.ContextCompat
import com.babuperumana.ourpos.data.Sale
import com.babuperumana.ourpos.data.SaleItem
import com.babuperumana.ourpos.data.StoreSettings
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object EscPosPrinter {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val BLE_NUS_SERVICE: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
    private val BLE_NUS_RX: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
    private const val DEFAULT_BLE_NAME = "POS-80-Wireless"
    private const val ACTION_USB_PERMISSION = "com.babuperumana.ourpos.USB_PERMISSION"
    private val CMD_DRAWER_1 = byteArrayOf(0x1B, 0x70, 0x00, 0x40, 0x50)

    data class Esp32Status(
        val usbConnected: Boolean,
        val usbProduct: String,
        val usbVid: String,
        val usbPid: String,
        val ip: String,
        val bleName: String,
        val paperWidth: Int,
        val jobsPrinted: Int
    )

    fun hasBluetoothPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun hasBleScanPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedPrinters(context: Context): List<Pair<String, String>> {
        if (!hasBluetoothPermission(context)) return emptyList()
        val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = mgr?.adapter ?: return emptyList()
        return adapter.bondedDevices.orEmpty().map {
            (it.name ?: "Bluetooth Device") to it.address
        }
    }

    fun getUsbPrinters(context: Context): List<UsbDevice> {
        val usbMgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
        return usbMgr.deviceList.values.toList()
    }

    fun normalizeBaseUrl(rawAddress: String): String {
        val trimmed = rawAddress.trim().ifBlank { "http://pos80.local" }
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed.trimEnd('/')
        } else {
            "http://${trimmed.trimEnd('/')}"
        }
    }

    fun fetchEsp32Status(baseUrl: String): Result<Esp32Status> {
        return try {
            val url = URL("${normalizeBaseUrl(baseUrl)}/api/status")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                requestMethod = "GET"
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                return Result.failure(IllegalStateException("HTTP $code: $body"))
            }
            val json = JSONObject(body)
            Result.success(
                Esp32Status(
                    usbConnected = json.optBoolean("usbConnected", false),
                    usbProduct = json.optString("usbProduct", "USB Printer"),
                    usbVid = json.optString("usbVid", ""),
                    usbPid = json.optString("usbPid", ""),
                    ip = json.optString("ip", ""),
                    bleName = json.optString("bleName", DEFAULT_BLE_NAME),
                    paperWidth = json.optInt("paperWidth", 560),
                    jobsPrinted = json.optInt("jobsPrinted", 0)
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openCashDrawer(context: Context, settings: StoreSettings): Result<Unit> {
        return if (settings.printerType == "ESP32_WIFI") {
            try {
                val url = URL("${normalizeBaseUrl(settings.printerAddress)}/api/drawer?drawer=1")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    requestMethod = "POST"
                }
                val code = conn.responseCode
                conn.disconnect()
                if (code in 200..299) Result.success(Unit)
                else Result.failure(IllegalStateException("Drawer HTTP $code"))
            } catch (e: Exception) {
                Result.failure(e)
            }
        } else {
            printBytes(context, settings, CMD_DRAWER_1)
        }
    }

    fun buildSaleReceiptBytes(sale: Sale, settings: StoreSettings): ByteArray {
        val useRaster = settings.rasterPrint ||
            settings.printerType == "ESP32_WIFI" ||
            settings.printerType == "ESP32_BLE"
        return if (useRaster) {
            buildRasterReceiptBytes(sale, settings)
        } else {
            buildAsciiReceiptBytes(sale, settings)
        }
    }

    private sealed class RasterBlock(val height: Int) {
        class TextBlock(val layout: StaticLayout) : RasterBlock(layout.height + 6)
        class RowBlock(val left: String, val right: String, val paint: TextPaint) :
            RasterBlock((paint.fontMetrics.bottom - paint.fontMetrics.top + 8).toInt())
        class DividerBlock : RasterBlock(14)
        class QrBlock(val bmp: Bitmap, val label: String) : RasterBlock(bmp.height + 36)
    }

    /**
     * Renders Malayalam + English + UPI QR cleanly onto an Android Canvas and converts
     * it into ZJ-80 / POS-80 compatible GS v 0 monochrome raster bands (560 dots for 80mm, 384 for 58mm).
     */
    fun buildRasterReceiptBytes(sale: Sale, settings: StoreSettings): ByteArray {
        val dotWidth = if (settings.paperWidthChars >= 42) 560 else 384
        val pad = 12f
        val contentW = (dotWidth - pad * 2).toInt()
        val cur = settings.currencySymbol

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (dotWidth >= 500) 34f else 26f
            typeface = Typeface.DEFAULT_BOLD
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (dotWidth >= 500) 24f else 20f
            typeface = Typeface.DEFAULT_BOLD
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (dotWidth >= 500) 22f else 18f
            typeface = Typeface.DEFAULT
        }
        val smallPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (dotWidth >= 500) 20f else 16f
            typeface = Typeface.DEFAULT
        }

        val blocks = mutableListOf<RasterBlock>()
        fun addText(txt: String, paint: TextPaint, center: Boolean = false) {
            if (txt.isBlank()) return
            val layout = StaticLayout.Builder.obtain(txt, 0, txt.length, paint, contentW)
                .setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
                .build()
            blocks.add(RasterBlock.TextBlock(layout))
        }

        addText(settings.storeName, titlePaint, center = true)
        addText(settings.tagline, smallPaint, center = true)
        addText(settings.address, smallPaint, center = true)
        if (settings.phone.isNotBlank()) addText("Ph: ${settings.phone}", smallPaint, center = true)
        if (settings.gstin.isNotBlank()) addText("GSTIN: ${settings.gstin}", smallPaint, center = true)
        blocks.add(RasterBlock.DividerBlock())

        blocks.add(RasterBlock.RowBlock("Bill: ${sale.invoiceNo}", Formatters.date(sale.createdAt), smallPaint))
        blocks.add(RasterBlock.RowBlock("Cust: ${sale.customerName}", sale.paymentMode, smallPaint))
        blocks.add(RasterBlock.DividerBlock())

        sale.items.forEach { item ->
            addText(item.productName, boldPaint, center = false)
            val left = "${Formatters.qty(item.qty)} ${item.unit} x ${Formatters.money(item.unitPrice, cur)}"
            val right = Formatters.money(item.lineTotal, cur)
            blocks.add(RasterBlock.RowBlock(left, right, textPaint))
        }

        blocks.add(RasterBlock.DividerBlock())
        blocks.add(RasterBlock.RowBlock("Subtotal", Formatters.money(sale.subtotal, cur), textPaint))
        if (sale.discountAmount > 0.005) {
            blocks.add(RasterBlock.RowBlock("Discount", "-${Formatters.money(sale.discountAmount, cur)}", textPaint))
        }
        if (sale.taxAmount > 0.005) {
            blocks.add(RasterBlock.RowBlock("Tax / GST", Formatters.money(sale.taxAmount, cur), textPaint))
        }
        blocks.add(RasterBlock.RowBlock("TOTAL", Formatters.money(sale.totalAmount, cur), boldPaint))
        blocks.add(RasterBlock.RowBlock("Paid (${sale.paymentMode})", Formatters.money(sale.paidAmount, cur), textPaint))
        if (sale.changeAmount > 0.005) {
            blocks.add(RasterBlock.RowBlock("Change", Formatters.money(sale.changeAmount, cur), textPaint))
        }
        blocks.add(RasterBlock.DividerBlock())

        if (settings.printUpiQr && settings.upiId.isNotBlank() && sale.totalAmount > 0) {
            val upiUri = Formatters.buildUpiUri(
                settings.upiId,
                settings.upiName.ifBlank { settings.storeName },
                sale.totalAmount,
                sale.invoiceNo
            )
            QrGenerator.generateQrBitmap(upiUri, if (dotWidth >= 500) 220 else 180)?.let { qr ->
                blocks.add(RasterBlock.QrBlock(qr, "Scan & Pay: ${settings.upiId}"))
            }
        }

        addText(settings.receiptFooter, smallPaint, center = true)
        addText("Our Pos", smallPaint, center = true)

        val totalHeight = (blocks.sumOf { it.height } + 36).coerceAtLeast(64)
        val bmp = Bitmap.createBitmap(dotWidth, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val linePaint = Paint().apply { color = Color.BLACK; strokeWidth = 2f }

        var y = 12f
        blocks.forEach { block ->
            when (block) {
                is RasterBlock.TextBlock -> {
                    canvas.save()
                    canvas.translate(pad, y)
                    block.layout.draw(canvas)
                    canvas.restore()
                }
                is RasterBlock.RowBlock -> {
                    val baseY = y - block.paint.fontMetrics.top
                    canvas.drawText(block.left, pad, baseY, block.paint)
                    val rw = block.paint.measureText(block.right)
                    canvas.drawText(block.right, (dotWidth - pad - rw).coerceAtLeast(pad), baseY, block.paint)
                }
                is RasterBlock.DividerBlock -> {
                    canvas.drawLine(pad, y + 6f, dotWidth - pad, y + 6f, linePaint)
                }
                is RasterBlock.QrBlock -> {
                    val qx = (dotWidth - block.bmp.width) / 2f
                    canvas.drawBitmap(block.bmp, qx, y, null)
                    val lw = smallPaint.measureText(block.label)
                    canvas.drawText(
                        block.label,
                        ((dotWidth - lw) / 2f).coerceAtLeast(pad),
                        y + block.bmp.height + 22f,
                        smallPaint
                    )
                }
            }
            y += block.height
        }

        return bitmapToEscPosRaster(bmp)
    }

    /**
     * Converts monochrome bitmap to ESC/POS GS v 0 bands matching Babuperumana/esp32-pos80-thermal-printer.
     */
    fun bitmapToEscPosRaster(bmp: Bitmap): ByteArray {
        val width = bmp.width
        val height = bmp.height
        val widthBytes = (width + 7) / 8
        val pixels = IntArray(width * height)
        bmp.getPixels(pixels, 0, width, 0, 0, width, height)

        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40)) // ESC @ Init

        val bandHeight = 128
        var y0 = 0
        while (y0 < height) {
            val rows = minOf(bandHeight, height - y0)
            out.write(
                byteArrayOf(
                    0x1D, 0x76, 0x30, 0x00,
                    (widthBytes and 0xFF).toByte(),
                    ((widthBytes shr 8) and 0xFF).toByte(),
                    (rows and 0xFF).toByte(),
                    ((rows shr 8) and 0xFF).toByte()
                )
            )
            for (r in 0 until rows) {
                val y = y0 + r
                val rowOffset = y * width
                for (xb in 0 until widthBytes) {
                    var b = 0
                    for (bit in 0 until 8) {
                        val x = xb * 8 + bit
                        if (x < width) {
                            val c = pixels[rowOffset + x]
                            val red = (c shr 16) and 0xFF
                            val green = (c shr 8) and 0xFF
                            val blue = c and 0xFF
                            val lum = red * 0.299 + green * 0.587 + blue * 0.114
                            if (lum < 165.0) {
                                b = b or (0x80 shr bit)
                            }
                        }
                    }
                    out.write(b)
                }
            }
            y0 += bandHeight
        }

        // Feed 120 dots + ZJ-80 / POS-80 Cut (GS V 1)
        out.write(byteArrayOf(0x1B, 0x4A, 120))
        out.write(byteArrayOf(0x1D, 0x56, 0x01))
        return out.toByteArray()
    }

    private fun buildAsciiReceiptBytes(sale: Sale, settings: StoreSettings): ByteArray {
        val width = if (settings.paperWidthChars >= 42) 48 else 32
        val cur = if (settings.currencySymbol == "₹") "Rs." else settings.currencySymbol
        val out = ByteArrayOutputStream()

        fun writeCmd(vararg bytes: Int) {
            bytes.forEach { out.write(it) }
        }
        fun writeLine(text: String = "") {
            out.write((text + "\n").toByteArray(Charsets.US_ASCII))
        }
        fun divider(ch: Char = '-') {
            writeLine(ch.toString().repeat(width))
        }
        fun leftRight(left: String, right: String) {
            val l = left.take((width - right.length - 1).coerceAtLeast(4))
            val spaces = (width - l.length - right.length).coerceAtLeast(1)
            writeLine(l + " ".repeat(spaces) + right)
        }

        writeCmd(0x1B, 0x40)
        writeCmd(0x1B, 0x61, 0x01)
        writeCmd(0x1B, 0x45, 0x01)
        writeCmd(0x1D, 0x21, 0x11)
        writeLine(settings.storeName.take(width / 2))
        writeCmd(0x1D, 0x21, 0x00)
        writeCmd(0x1B, 0x45, 0x00)

        if (settings.tagline.isNotBlank()) writeLine(settings.tagline.take(width))
        if (settings.address.isNotBlank()) writeLine(settings.address.take(width))
        if (settings.phone.isNotBlank()) writeLine("Ph: ${settings.phone}")
        if (settings.gstin.isNotBlank()) writeLine("GSTIN: ${settings.gstin}")

        divider('=')
        writeCmd(0x1B, 0x61, 0x00)
        leftRight("Bill: ${sale.invoiceNo}", Formatters.date(sale.createdAt))
        leftRight("Cust: ${sale.customerName.take(14)}", sale.paymentMode)
        divider('-')

        sale.items.forEach { item ->
            writeLine(item.productName.take(width))
            val qtyPrice = " ${Formatters.qty(item.qty)} ${item.unit} x ${String.format("%.2f", item.unitPrice)}"
            val amt = String.format("%.2f", item.lineTotal)
            leftRight(qtyPrice, amt)
        }

        divider('-')
        leftRight("Subtotal:", "$cur ${String.format("%.2f", sale.subtotal)}")
        if (sale.discountAmount > 0.005) {
            leftRight("Discount:", "-$cur ${String.format("%.2f", sale.discountAmount)}")
        }
        if (sale.taxAmount > 0.005) {
            leftRight("Tax/GST:", "$cur ${String.format("%.2f", sale.taxAmount)}")
        }
        writeCmd(0x1B, 0x45, 0x01)
        leftRight("TOTAL:", "$cur ${String.format("%.2f", sale.totalAmount)}")
        writeCmd(0x1B, 0x45, 0x00)
        leftRight("Paid (${sale.paymentMode}):", "$cur ${String.format("%.2f", sale.paidAmount)}")
        if (sale.changeAmount > 0.005) {
            leftRight("Change:", "$cur ${String.format("%.2f", sale.changeAmount)}")
        }
        divider('=')

        if (settings.printUpiQr && settings.upiId.isNotBlank() && sale.totalAmount > 0) {
            val upiUri = Formatters.buildUpiUri(
                settings.upiId,
                settings.upiName.ifBlank { settings.storeName },
                sale.totalAmount,
                sale.invoiceNo
            )
            writeCmd(0x1B, 0x61, 0x01)
            writeLine("Scan & Pay via UPI")
            writeNativeEscPosQr(out, upiUri)
            writeLine(settings.upiId)
        }

        writeCmd(0x1B, 0x61, 0x01)
        if (settings.receiptFooter.isNotBlank()) writeLine(settings.receiptFooter)
        writeLine("Powered by Our Pos")
        writeLine("")
        writeLine("")
        writeCmd(0x1B, 0x4A, 120)
        writeCmd(0x1D, 0x56, 0x01)
        return out.toByteArray()
    }

    fun buildTestBytes(settings: StoreSettings): ByteArray {
        val sale = Sale(
            invoiceNo = "TEST-0001",
            customerName = "Test Customer",
            subtotal = 100.0,
            discountAmount = 0.0,
            taxAmount = 0.0,
            totalAmount = 100.0,
            paidAmount = 100.0,
            changeAmount = 0.0,
            paymentMode = "CASH",
            items = listOf(
                SaleItem(
                    productId = 0,
                    productName = "Sample Item / മാതൃക ഉൽപ്പന്നം",
                    qty = 2.0,
                    costPrice = 35.0,
                    unitPrice = 50.0,
                    lineTotal = 100.0
                )
            )
        )
        return buildSaleReceiptBytes(sale, settings)
    }

    private fun writeNativeEscPosQr(out: ByteArrayOutputStream, data: String) {
        val bytes = data.toByteArray(Charsets.UTF_8)
        val len = bytes.size + 3
        val pL = len and 0xFF
        val pH = (len shr 8) and 0xFF
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x04, 0x00, 0x31, 0x41, 0x32, 0x00))
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x43, 0x06))
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x45, 0x31))
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, pL.toByte(), pH.toByte(), 0x31, 0x50, 0x30))
        out.write(bytes)
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x51, 0x30))
        out.write("\n".toByteArray())
    }

    fun printBytes(context: Context, settings: StoreSettings, payload: ByteArray): Result<Unit> {
        return when (settings.printerType) {
            "ESP32_WIFI" -> printEsp32Http(settings.printerAddress, payload)
            "ESP32_BLE" -> printEsp32Ble(context, settings.printerAddress, payload)
            "BLUETOOTH" -> printBluetooth(context, settings.printerAddress, payload)
            "WIFI" -> printWifi(settings.printerAddress, settings.printerPort, payload)
            "USB" -> printUsb(context, payload)
            else -> Result.failure(IllegalStateException("Printer not configured"))
        }
    }

    private fun printEsp32Http(baseAddress: String, payload: ByteArray): Result<Unit> {
        return try {
            val url = URL("${normalizeBaseUrl(baseAddress)}/api/print?raw=1")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 10000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/octet-stream")
                setFixedLengthStreamingMode(payload.size)
            }
            conn.outputStream.use { it.write(payload); it.flush() }
            val code = conn.responseCode
            val msg = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            conn.disconnect()
            if (code in 200..299) Result.success(Unit)
            else Result.failure(IllegalStateException("ESP32 Error ($code): $msg"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun printEsp32Ble(context: Context, targetAddressOrName: String, payload: ByteArray): Result<Unit> {
        if (!hasBleScanPermission(context)) {
            return Result.failure(SecurityException("Bluetooth & Location permissions required for BLE"))
        }
        val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter = mgr?.adapter
            ?: return Result.failure(IllegalStateException("Bluetooth unavailable"))
        if (!adapter.isEnabled) return Result.failure(IllegalStateException("Enable Bluetooth first"))

        var device: BluetoothDevice? = null
        val target = targetAddressOrName.trim().ifBlank { DEFAULT_BLE_NAME }
        if (BluetoothAdapter.checkBluetoothAddress(target)) {
            device = adapter.getRemoteDevice(target)
        }

        if (device == null) {
            val scanLatch = CountDownLatch(1)
            val scanner = adapter.bluetoothLeScanner
                ?: return Result.failure(IllegalStateException("BLE scanner unavailable"))
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val name = result.device?.name.orEmpty()
                    if (name.equals(target, ignoreCase = true) ||
                        name.equals(DEFAULT_BLE_NAME, ignoreCase = true)
                    ) {
                        device = result.device
                        scanLatch.countDown()
                    }
                }
            }
            val filter = ScanFilter.Builder().setDeviceName(target).build()
            val scanSettings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
            try {
                scanner.startScan(listOf(filter), scanSettings, callback)
            } catch (_: Exception) {
                scanner.startScan(callback)
            }
            scanLatch.await(6, TimeUnit.SECONDS)
            try {
                scanner.stopScan(callback)
            } catch (_: Exception) {}
        }

        val targetDevice = device
            ?: return Result.failure(IllegalStateException("BLE printer '$target' not found"))

        val doneLatch = CountDownLatch(1)
        var error: Throwable? = null
        var negotiatedChunk = 20

        val gattCallback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    gatt.requestMtu(247)
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    doneLatch.countDown()
                }
            }

            override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS && mtu > 23) {
                    negotiatedChunk = (mtu - 3).coerceAtMost(240)
                }
                gatt.discoverServices()
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                val rxChar = gatt.getService(BLE_NUS_SERVICE)?.getCharacteristic(BLE_NUS_RX)
                if (rxChar == null) {
                    error = IllegalStateException("NUS Print characteristic not found on BLE device")
                    gatt.disconnect()
                    return
                }
                Thread {
                    try {
                        var offset = 0
                        while (offset < payload.size) {
                            val len = minOf(negotiatedChunk, payload.size - offset)
                            val chunk = payload.copyOfRange(offset, offset + len)
                            writeCharacteristicCompat(gatt, rxChar, chunk)
                            offset += len
                            Thread.sleep(15)
                        }
                    } catch (t: Throwable) {
                        error = t
                    } finally {
                        Thread.sleep(150)
                        gatt.disconnect()
                    }
                }.start()
            }
        }

        val gatt = targetDevice.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        val finished = doneLatch.await(25, TimeUnit.SECONDS)
        try {
            gatt.close()
        } catch (_: Exception) {}

        if (!finished) return Result.failure(IllegalStateException("BLE print timed out"))
        return error?.let { Result.failure(it) } ?: Result.success(Unit)
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun writeCharacteristicCompat(
        gatt: BluetoothGatt,
        ch: BluetoothGattCharacteristic,
        data: ByteArray
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(ch, data, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
        } else {
            ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            ch.value = data
            gatt.writeCharacteristic(ch)
        }
    }

    @SuppressLint("MissingPermission")
    private fun printBluetooth(context: Context, mac: String, payload: ByteArray): Result<Unit> {
        if (!hasBluetoothPermission(context)) {
            return Result.failure(SecurityException("Bluetooth permission required"))
        }
        if (mac.isBlank()) return Result.failure(IllegalArgumentException("No Bluetooth printer selected"))
        return try {
            val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            val device = mgr.adapter.getRemoteDevice(mac)
            device.createRfcommSocketToServiceRecord(SPP_UUID).use { socket ->
                socket.connect()
                socket.outputStream.write(payload)
                socket.outputStream.flush()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun printWifi(host: String, port: Int, payload: ByteArray): Result<Unit> {
        val cleanHost = host.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
        if (cleanHost.isBlank()) return Result.failure(IllegalArgumentException("Printer IP / host required"))
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(cleanHost, port), 4000)
                socket.getOutputStream().write(payload)
                socket.getOutputStream().flush()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun printUsb(context: Context, payload: ByteArray): Result<Unit> {
        val usbMgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: return Result.failure(IllegalStateException("USB unavailable"))
        val device = usbMgr.deviceList.values.firstOrNull()
            ?: return Result.failure(IllegalStateException("No USB printer connected"))
        if (!usbMgr.hasPermission(device)) {
            val pi = PendingIntent.getBroadcast(
                context,
                0,
                Intent(ACTION_USB_PERMISSION),
                PendingIntent.FLAG_IMMUTABLE
            )
            usbMgr.requestPermission(device, pi)
            return Result.failure(IllegalStateException("Grant USB permission and try again"))
        }
        return try {
            val intf = device.getInterface(0)
            val outEndpoint = (0 until intf.endpointCount)
                .map { intf.getEndpoint(it) }
                .firstOrNull { it.direction == UsbConstants.USB_DIR_OUT }
                ?: return Result.failure(IllegalStateException("No USB OUT endpoint"))

            val conn = usbMgr.openDevice(device)
                ?: return Result.failure(IllegalStateException("Cannot open USB device"))
            conn.claimInterface(intf, true)
            val chunkSize = 1024
            var offset = 0
            while (offset < payload.size) {
                val len = minOf(chunkSize, payload.size - offset)
                val slice = payload.copyOfRange(offset, offset + len)
                conn.bulkTransfer(outEndpoint, slice, len, 3000)
                offset += len
            }
            conn.releaseInterface(intf)
            conn.close()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
