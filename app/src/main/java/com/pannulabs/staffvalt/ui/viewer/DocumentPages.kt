package com.pannulabs.staffvalt.ui.viewer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import java.io.Closeable

/** An open document the viewer can draw, page by page. A photo is a document with one page. */
interface DocumentPages : Closeable {
    /** Each page's width and height. Only the proportions matter. */
    val sizes: List<IntSize>

    /** A photo is fitted whole on the screen; PDF pages are fitted to its width. */
    val isPhoto: Boolean

    /**
     * Draws the part of a page inside [region], with the whole page scaled to [pageSize] pixels.
     * Returns null when the page can't be drawn. Slow: call it off the main thread.
     */
    fun render(page: Int, pageSize: IntSize, region: IntRect): Bitmap?
}

/** The PDF is protected, and the password is missing or wrong. */
class PdfPasswordException(cause: Throwable) : Exception(cause)

/** Neither a PDF nor a photo, so the viewer has no way to show it. */
class UnsupportedDocumentException : Exception()

class PhotoPages(photo: Bitmap) : DocumentPages {
    override val sizes = listOf(IntSize(photo.width, photo.height))
    override val isPhoto = true

    /** The photo, then copies each half the size of the one before, which keep small text clean. */
    private val levels = mutableListOf(photo)
    private var closed = false

    @Synchronized
    override fun render(page: Int, pageSize: IntSize, region: IntRect): Bitmap? {
        if (closed) return null
        var level = 0
        while (sizes[0].width shr (level + 1) >= pageSize.width && sizes[0].height shr (level + 1) > 0) {
            level++
            if (level == levels.size) {
                val last = levels.last()
                levels += Bitmap.createScaledBitmap(last, maxOf(1, last.width / 2), maxOf(1, last.height / 2), true)
            }
        }
        val source = levels[level]
        val out = Bitmap.createBitmap(region.width, region.height, Bitmap.Config.ARGB_8888)
        out.eraseColor(Color.WHITE)
        val matrix = Matrix().apply {
            setScale(pageSize.width / source.width.toFloat(), pageSize.height / source.height.toFloat())
            postTranslate(-region.left.toFloat(), -region.top.toFloat())
        }
        Canvas(out).drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    @Synchronized
    override fun close() {
        closed = true
        levels.clear()
    }
}
