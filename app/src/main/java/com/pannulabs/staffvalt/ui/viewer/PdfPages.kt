package com.pannulabs.staffvalt.ui.viewer

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.PdfRendererPreV
import android.graphics.pdf.RenderParams
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.ext.SdkExtensions
import androidx.annotation.RequiresApi
import androidx.annotation.RequiresExtension
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import java.io.Closeable

/** A PDF drawn by Android's own PDF engine. Only one page can be open at a time, hence the locks. */
class PdfPages private constructor(private val pdf: PdfEngine) : DocumentPages {
    override val isPhoto = false

    // A damaged page gets A4 proportions, so the rest of the document can still be read.
    override val sizes: List<IntSize> = List(pdf.pageCount) { page ->
        try {
            pdf.size(page).takeIf { it.width > 0 && it.height > 0 } ?: A4
        } catch (e: Exception) {
            A4
        }
    }
    private var closed = false

    @Synchronized
    override fun render(page: Int, pageSize: IntSize, region: IntRect): Bitmap? {
        if (closed) return null
        val bitmap = Bitmap.createBitmap(region.width, region.height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        return try {
            pdf.render(page, bitmap) { width, height ->
                Matrix().apply {
                    setScale(pageSize.width / width.toFloat(), pageSize.height / height.toFloat())
                    postTranslate(-region.left.toFloat(), -region.top.toFloat())
                }
            }
            bitmap
        } catch (e: Exception) {
            null
        }
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        pdf.close()
    }

    companion object {
        private val A4 = IntSize(595, 842)

        /** Android 15 can open protected PDFs, and so can Android 11 and later once Play has updated them. */
        val canUsePasswords: Boolean
            get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM || hasUpdatedEngine

        private val hasUpdatedEngine: Boolean
            get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13

        /**
         * Opens [file] and takes it over: it is closed with the document, or here if opening fails.
         * Throws [PdfPasswordException] when the PDF needs a password, or a different one.
         */
        fun open(file: ParcelFileDescriptor, password: String?): PdfPages {
            try {
                val engine = when {
                    password == null -> PlatformPdf(PdfRenderer(file))
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
                        PlatformPdf(ProtectedPdf.open(file, password))
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13 -> UpdatedPdf(file, password)
                    else -> throw SecurityException("This Android version can't open protected PDFs")
                }
                return PdfPages(engine)
            } catch (e: SecurityException) {
                file.close()
                throw PdfPasswordException(e)
            } catch (e: Exception) {
                file.close()
                throw e
            }
        }
    }
}

private interface PdfEngine : Closeable {
    val pageCount: Int
    fun size(page: Int): IntSize
    fun render(page: Int, into: Bitmap, matrixFor: (width: Int, height: Int) -> Matrix)
}

private class PlatformPdf(private val renderer: PdfRenderer) : PdfEngine {
    override val pageCount get() = renderer.pageCount

    override fun size(page: Int) = renderer.openPage(page).use { IntSize(it.width, it.height) }

    override fun render(page: Int, into: Bitmap, matrixFor: (Int, Int) -> Matrix) =
        renderer.openPage(page).use {
            it.render(into, null, matrixFor(it.width, it.height), PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }

    override fun close() = renderer.close()
}

// Kept apart so that older Android versions never load a class that names the newer ones.
@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private object ProtectedPdf {
    fun open(file: ParcelFileDescriptor, password: String) =
        PdfRenderer(file, LoadParams.Builder().setPassword(password).build())
}

/** The same engine as Android 15's, which Play system updates bring to Android 11 to 14. */
@RequiresExtension(extension = Build.VERSION_CODES.S, version = 13)
private class UpdatedPdf(file: ParcelFileDescriptor, password: String) : PdfEngine {
    private val renderer = PdfRendererPreV(file, LoadParams.Builder().setPassword(password).build())
    private val display = RenderParams.Builder(RenderParams.RENDER_MODE_FOR_DISPLAY).build()

    override val pageCount get() = renderer.pageCount

    override fun size(page: Int) = renderer.openPage(page).use { IntSize(it.width, it.height) }

    override fun render(page: Int, into: Bitmap, matrixFor: (Int, Int) -> Matrix) =
        renderer.openPage(page).use { it.render(into, null, matrixFor(it.width, it.height), display) }

    override fun close() = renderer.close()
}
