package com.kdeloach.homelibrary.scan

import com.google.mlkit.vision.barcode.common.Barcode

/** Outcome of a single barcode scan attempt. */
sealed interface ScanResult {
    data class Success(val rawValue: String, val format: String, val valueType: String) : ScanResult
    data class Failure(val message: String) : ScanResult
    data object Cancelled : ScanResult
}

fun Barcode.toScanResult(): ScanResult {
    val value = rawValue
        ?: return ScanResult.Failure("Barcode was detected but contained no readable value.")
    return ScanResult.Success(
        rawValue = value,
        format = formatName(format),
        valueType = valueTypeName(valueType),
    )
}

fun formatName(format: Int): String = when (format) {
    Barcode.FORMAT_EAN_13 -> "EAN-13"
    Barcode.FORMAT_EAN_8 -> "EAN-8"
    Barcode.FORMAT_UPC_A -> "UPC-A"
    Barcode.FORMAT_UPC_E -> "UPC-E"
    Barcode.FORMAT_CODE_128 -> "Code 128"
    Barcode.FORMAT_CODE_39 -> "Code 39"
    Barcode.FORMAT_CODE_93 -> "Code 93"
    Barcode.FORMAT_CODABAR -> "Codabar"
    Barcode.FORMAT_ITF -> "ITF"
    Barcode.FORMAT_QR_CODE -> "QR code"
    Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
    Barcode.FORMAT_PDF417 -> "PDF417"
    Barcode.FORMAT_AZTEC -> "Aztec"
    else -> "Unknown ($format)"
}

fun valueTypeName(type: Int): String = when (type) {
    Barcode.TYPE_ISBN -> "ISBN"
    Barcode.TYPE_PRODUCT -> "Product"
    Barcode.TYPE_TEXT -> "Text"
    Barcode.TYPE_URL -> "URL"
    Barcode.TYPE_WIFI -> "Wi-Fi"
    Barcode.TYPE_CONTACT_INFO -> "Contact"
    Barcode.TYPE_EMAIL -> "Email"
    Barcode.TYPE_PHONE -> "Phone"
    Barcode.TYPE_SMS -> "SMS"
    Barcode.TYPE_GEO -> "Location"
    Barcode.TYPE_CALENDAR_EVENT -> "Calendar event"
    Barcode.TYPE_DRIVER_LICENSE -> "Driver license"
    else -> "Other"
}
