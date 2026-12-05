package com.kdeloach.homelibrary.scan

import android.content.Context
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * Launches Google's code scanner UI (provided by Play services, so no camera
 * permission is needed) and reports the outcome to [onResult].
 */
fun startBarcodeScan(context: Context, onResult: (ScanResult) -> Unit) {
    val options = GmsBarcodeScannerOptions.Builder()
        .enableAutoZoom()
        .build()

    GmsBarcodeScanning.getClient(context, options)
        .startScan()
        .addOnSuccessListener { barcode -> onResult(barcode.toScanResult()) }
        .addOnCanceledListener { onResult(ScanResult.Cancelled) }
        .addOnFailureListener { e -> onResult(ScanResult.Failure(describeError(e))) }
}

private fun describeError(e: Exception): String =
    if (e is MlKitException && e.errorCode == MlKitException.UNAVAILABLE) {
        "The scanner isn't ready yet. Google Play services may still be downloading it; " +
            "check your connection and try again in a moment."
    } else {
        e.localizedMessage ?: "Scanning failed for an unknown reason."
    }
