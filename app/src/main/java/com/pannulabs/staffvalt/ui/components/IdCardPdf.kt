package com.pannulabs.staffvalt.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Puts the front and back of an ID card (Aadhaar, PAN, voter ID…) on one A4 page, front on top,
 * the way offices ask for a photocopy. The PDF is written to this app's cache; the caller encrypts
 * it into the vault and then deletes it.
 */
object IdCardPdf {
    private const val PAGE_W = 595 // A4 in PDF points
    private const val PAGE_H = 842
    private const val MARGIN = 48f
    private const val GAP = 36f
    private const val MAX_SIDE_PX = 1800

    suspend fun combine(context: Context, sides: List<Uri>): File = withContext(Dispatchers.IO) {
        require(sides.isNotEmpty()) { "Nothing was scanned" }
        val bitmaps = sides.take(2).map { decode(context, it) ?: error("Could not read a scanned side") }
        val doc = PdfDocument()
        try {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            val slotH = (PAGE_H - 2 * MARGIN - GAP) / 2
            val slotW = PAGE_W - 2 * MARGIN
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            bitmaps.forEachIndexed { i, bmp ->
                val top = MARGIN + i * (slotH + GAP)
                drawFitted(canvas, bmp, RectF(MARGIN, top, MARGIN + slotW, top + slotH), paint)
            }
            doc.finishPage(page)
            val dir = File(context.cacheDir, "scans").apply { mkdirs() }
            val out = File(dir, "id_card_${System.currentTimeMillis()}.pdf")
            out.outputStream().use { doc.writeTo(it) }
            out
        } finally {
            doc.close()
            bitmaps.forEach { it.recycle() }
        }
    }

    private fun drawFitted(canvas: Canvas, bmp: Bitmap, slot: RectF, paint: Paint) {
        val scale = minOf(slot.width() / bmp.width, slot.height() / bmp.height)
        val w = bmp.width * scale
        val h = bmp.height * scale
        val left = slot.left + (slot.width() - w) / 2
        val top = slot.top + (slot.height() - h) / 2
        canvas.drawBitmap(bmp, null, RectF(left, top, left + w, top + h), paint)
    }

    private fun decode(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE_PX) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }
}
