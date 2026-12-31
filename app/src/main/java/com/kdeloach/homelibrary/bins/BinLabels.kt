package com.kdeloach.homelibrary.bins

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.text.TextPaint
import android.text.TextUtils
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.kdeloach.homelibrary.data.Bin
import com.kdeloach.homelibrary.debug.DebugLog
import java.io.FileOutputStream

/** A QR code for [text], [size] pixels square, black on white with a small quiet zone. */
fun qrBitmap(text: String, size: Int): Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val pixels = IntArray(size * size) { i -> if (matrix.get(i % size, i / size)) Color.BLACK else Color.WHITE }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

private const val COLUMNS = 3
private const val ROWS = 4

/** Opens the system print dialog with a label per bin: its QR code with its name under it, 12 to a page. */
fun printBinLabels(context: Context, bins: List<Bin>) {
    val labels = bins.filter { it.code != null }
    if (labels.isEmpty()) return
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    val attributes = PrintAttributes.Builder()
        .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
        .setMinMargins(PrintAttributes.Margins(500, 500, 500, 500))
        .build()
    printManager.print("Bin labels", BinLabelsAdapter(context.applicationContext, labels), attributes)
}

private class BinLabelsAdapter(private val context: Context, private val bins: List<Bin>) : PrintDocumentAdapter() {
    private var attributes: PrintAttributes? = null
    private val pageCount = (bins.size + COLUMNS * ROWS - 1) / (COLUMNS * ROWS)

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal.isCanceled) return callback.onLayoutCancelled()
        attributes = newAttributes
        val info = PrintDocumentInfo.Builder("bin-labels.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pageCount)
            .build()
        callback.onLayoutFinished(info, newAttributes != oldAttributes)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal,
        callback: WriteResultCallback,
    ) {
        val pdf = PrintedPdfDocument(context, attributes ?: return callback.onWriteFailed("No page size"))
        try {
            val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 11f
                textAlign = Paint.Align.CENTER
            }
            for (pageIndex in 0 until pageCount) {
                if (cancellationSignal.isCanceled) return callback.onWriteCancelled()
                val page = pdf.startPage(pageIndex)
                val area = page.info.contentRect
                val cellWidth = area.width() / COLUMNS.toFloat()
                val cellHeight = area.height() / ROWS.toFloat()
                val textRoom = namePaint.textSize * 2
                val qrSize = minOf(cellWidth * 0.8f, cellHeight - textRoom - 8f)
                bins.drop(pageIndex * COLUMNS * ROWS).take(COLUMNS * ROWS).forEachIndexed { i, bin ->
                    val left = area.left + (i % COLUMNS) * cellWidth
                    val top = area.top + (i / COLUMNS) * cellHeight
                    val qrLeft = left + (cellWidth - qrSize) / 2
                    // Drawn at 4x for a sharp print; the canvas is in points (1/72 inch).
                    val qr = qrBitmap(bin.code!!, (qrSize * 4).toInt())
                    page.canvas.drawBitmap(qr, null, RectF(qrLeft, top, qrLeft + qrSize, top + qrSize), null)
                    qr.recycle()
                    val name = TextUtils.ellipsize(bin.label, namePaint, cellWidth - 8f, TextUtils.TruncateAt.END)
                    page.canvas.drawText(name, 0, name.length, left + cellWidth / 2, top + qrSize + namePaint.textSize + 2f, namePaint)
                }
                pdf.finishPage(page)
            }
            FileOutputStream(destination.fileDescriptor).use { pdf.writeTo(it) }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            DebugLog.e("Couldn't print bin labels", e)
            callback.onWriteFailed(e.localizedMessage)
        } finally {
            pdf.close()
        }
    }
}
