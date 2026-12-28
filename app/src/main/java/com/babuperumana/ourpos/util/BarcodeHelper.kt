package com.babuperumana.ourpos.util

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

object BarcodeHelper {
    fun scan(
        context: Context,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val options = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                .enableAutoZoom()
                .build()
            GmsBarcodeScanning.getClient(context, options)
                .startScan()
                .addOnSuccessListener { barcode ->
                    val raw = barcode.rawValue?.trim().orEmpty()
                    if (raw.isNotEmpty()) onResult(raw)
                }
                .addOnFailureListener { e ->
                    onError(e.localizedMessage ?: "Scanner unavailable")
                }
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Scanner unavailable")
        }
    }
}
