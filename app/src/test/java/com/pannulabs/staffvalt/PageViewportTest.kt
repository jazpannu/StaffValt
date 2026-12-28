package com.pannulabs.staffvalt

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import com.pannulabs.staffvalt.ui.viewer.PageViewport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageViewportTest {
    private val screen = Size(1000f, 2000f)

    private fun pdf(pages: Int = 5, startPage: Int = 0, startFraction: Float = 0f) =
        PageViewport(List(pages) { IntSize(600, 900) }, fitWhole = false, startPage, startFraction)
            .apply { layOut(screen, margin = 0f, bottomSpace = 0f, maxPageWidth = 5000f) }

    @Test
    fun pagesFillTheWidthAndStackDownwards() {
        val view = pdf()
        assertEquals(Size(1000f, 1500f), view.fittedSize(0))
        assertEquals(1500f, view.pageOnScreen(1).top, 0.1f)
        assertEquals(listOf(0, 1), view.visiblePages())
        assertEquals(5 * 1500f - 2000f, view.maxScrollY, 0.1f)
    }

    @Test
    fun scrollingStopsAtBothEnds() {
        val view = pdf()
        assertFalse(view.moveBy(Offset(50f, 50f)))
        assertTrue(view.moveBy(Offset(0f, -99_999f)))
        assertEquals(view.maxScrollY, view.scroll.y, 0.1f)
        assertEquals(4, view.currentPage)
        assertFalse(view.moveBy(Offset(0f, -10f)))
    }

    @Test
    fun zoomKeepsThePointUnderTheFingersInPlace() {
        val view = pdf()
        view.moveBy(Offset(0f, -1000f))
        val finger = Offset(400f, 900f)
        val before = (view.scroll + finger) / view.zoom
        view.zoomTo(3f, finger)
        val after = (view.scroll + finger) / view.zoom
        assertEquals(before.x, after.x, 0.1f)
        assertEquals(before.y, after.y, 0.1f)
    }

    @Test
    fun zoomStaysWithinLimits() {
        val view = pdf()
        view.zoomTo(100f, view.center)
        assertEquals(PageViewport.MAX_ZOOM, view.zoom, 0f)
        view.zoomTo(0.1f, view.center)
        assertEquals(1f, view.zoom, 0f)
        assertEquals(0f, view.scroll.x, 0.1f)
    }

    @Test
    fun aShortDocumentIsCentred() {
        val view = pdf(pages = 1)
        assertEquals(250f, view.pageOnScreen(0).top, 0.1f)
        assertEquals(0, view.currentPage)
    }

    @Test
    fun aPhotoIsFittedWhole() {
        val tall = PageViewport(listOf(IntSize(100, 1000)), fitWhole = true)
        tall.layOut(screen, margin = 20f, bottomSpace = 100f, maxPageWidth = 5000f)
        assertEquals(Size(200f, 2000f), tall.fittedSize(0))
        assertEquals(400f, tall.pageOnScreen(0).left, 0.1f)
        assertEquals(0f, tall.maxScrollY, 0.1f)
    }

    @Test
    fun turningThePhoneKeepsThePlace() {
        val view = pdf()
        view.moveBy(Offset(0f, -(2 * 1500f + 750f)))
        val (page, fraction) = view.position()
        assertEquals(2, page)
        assertEquals(0.5f, fraction, 0.01f)

        val turned = PageViewport(List(5) { IntSize(600, 900) }, false, page, fraction)
        turned.layOut(Size(2000f, 1000f), margin = 0f, bottomSpace = 0f, maxPageWidth = 5000f)
        assertEquals(page, turned.position().first)
        assertEquals(fraction, turned.position().second, 0.01f)
    }
}
