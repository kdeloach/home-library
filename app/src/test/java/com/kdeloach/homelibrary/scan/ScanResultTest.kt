package com.kdeloach.homelibrary.scan

import com.google.mlkit.vision.barcode.common.Barcode
import org.junit.Assert.assertEquals
import org.junit.Test

class ScanResultTest {
    @Test
    fun formatName_mapsCommonMediaFormats() {
        assertEquals("EAN-13", formatName(Barcode.FORMAT_EAN_13))
        assertEquals("UPC-A", formatName(Barcode.FORMAT_UPC_A))
        assertEquals("QR code", formatName(Barcode.FORMAT_QR_CODE))
    }

    @Test
    fun formatName_reportsUnknownFormats() {
        assertEquals("Unknown (-42)", formatName(-42))
    }

    @Test
    fun valueTypeName_mapsIsbnAndFallsBack() {
        assertEquals("ISBN", valueTypeName(Barcode.TYPE_ISBN))
        assertEquals("Other", valueTypeName(-1))
    }
}
