package com.pannulabs.staffvalt.ui.viewer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize

/**
 * Where the pages sit on the screen. Pages are stacked in one tall column that is laid out once
 * for the screen, then zoomed and moved as a whole.
 *
 * [startPage] and [startFraction] say what is at the top of the screen at first.
 */
class PageViewport(
    private val pages: List<IntSize>,
    private val fitWhole: Boolean,
    private var startPage: Int = 0,
    private var startFraction: Float = 0f
) {
    private data class Column(val screen: Size, val pages: List<Rect>, val height: Float)

    private var column by mutableStateOf(Column(Size.Zero, emptyList(), 0f))

    var zoom by mutableFloatStateOf(1f)
        private set

    /** The point of the zoomed column at the screen's top left corner. */
    var scroll by mutableStateOf(Offset.Zero)
        private set

    val isLaidOut: Boolean get() = column.pages.isNotEmpty()
    val maxScrollY: Float get() = maxOf(0f, column.height * zoom - column.screen.height)

    /** Fits the pages to a [screen], keeping the part of the document that was at the top there. */
    fun layOut(screen: Size, margin: Float, bottomSpace: Float, maxPageWidth: Float) {
        if (screen.width <= 0f || screen.height <= 0f) return
        if (isLaidOut) {
            val (page, fraction) = position()
            startPage = page
            startFraction = fraction
        }
        var top = margin
        val rects = pages.map { page ->
            val shape = page.width / page.height.toFloat()
            var width = minOf(screen.width - 2 * margin, maxPageWidth)
            if (fitWhole) width = minOf(screen.width, screen.height * shape)
            if (fitWhole) top = 0f
            val left = (screen.width - width) / 2
            Rect(left, top, left + width, top + width / shape).also { top = it.bottom + margin }
        }
        column = Column(screen, rects, if (fitWhole) rects.last().bottom else top + bottomSpace)
        zoom = 1f
        val start = rects[startPage.coerceIn(rects.indices)]
        val y = if (startPage == 0 && startFraction <= 0f) 0f else start.top + start.height * startFraction
        scroll = clamp(Offset(0f, y), 1f)
    }

    /** The page at the top of the screen, and how far down that page the screen starts. */
    fun position(): Pair<Int, Float> {
        if (!isLaidOut) return startPage to startFraction
        val y = scroll.y / zoom
        val page = column.pages.indexOfFirst { it.bottom > y }.takeIf { it >= 0 } ?: column.pages.lastIndex
        val rect = column.pages[page]
        return page to ((y - rect.top) / rect.height).coerceIn(0f, 1f)
    }

    /** The page being read: the one across the middle, or the first or last at either end. */
    val currentPage: Int
        get() {
            if (!isLaidOut) return startPage
            if (maxScrollY > 0f && scroll.y >= maxScrollY - 1f) return column.pages.lastIndex
            if (scroll.y <= 0f) return 0
            val middle = (scroll.y + column.screen.height / 2) / zoom
            return column.pages.indexOfFirst { it.bottom >= middle }.takeIf { it >= 0 } ?: column.pages.lastIndex
        }

    /** The page's size on the screen before zooming. */
    fun fittedSize(page: Int): Size = column.pages[page].size

    /** Where the page is on the screen now. */
    fun pageOnScreen(page: Int): Rect {
        val r = column.pages[page]
        return Rect(r.left * zoom, r.top * zoom, r.right * zoom, r.bottom * zoom).translate(-scroll)
    }

    /** The part of the page that can be seen, measured from the page's top left corner. */
    fun visiblePart(page: Int): Rect {
        val r = pageOnScreen(page)
        return r.intersect(Rect(Offset.Zero, column.screen)).translate(-r.topLeft)
    }

    /** Pages on the screen or within [extra] screen heights of it. */
    fun visiblePages(extra: Float = 0f): List<Int> {
        val top = (scroll.y - extra * column.screen.height) / zoom
        val bottom = (scroll.y + (1 + extra) * column.screen.height) / zoom
        return column.pages.indices.filter { column.pages[it].bottom > top && column.pages[it].top < bottom }
    }

    /** Moves the pages with a finger's movement. Returns false when they are already at the edge. */
    fun moveBy(finger: Offset): Boolean {
        val before = scroll
        scroll = clamp(scroll - finger, zoom)
        return scroll != before
    }

    /** Zooms while keeping what is under [focus] in place. */
    fun zoomTo(target: Float, focus: Offset) {
        val new = target.coerceIn(1f, MAX_ZOOM)
        scroll = clamp((scroll + focus) * (new / zoom) - focus, new)
        zoom = new
    }

    val center: Offset get() = Offset(column.screen.width / 2, column.screen.height / 2)

    private fun clamp(to: Offset, zoom: Float): Offset {
        fun axis(value: Float, content: Float, screen: Float) =
            if (content <= screen) (content - screen) / 2 else value.coerceIn(0f, content - screen)
        return Offset(
            axis(to.x, column.screen.width * zoom, column.screen.width),
            axis(to.y, column.height * zoom, column.screen.height)
        )
    }

    companion object {
        const val MAX_ZOOM = 6f

        /** Keeps the reading position when the phone is turned. */
        fun saver(pages: List<IntSize>, fitWhole: Boolean) = Saver<PageViewport, List<Any>>(
            save = { it.position().toList() },
            restore = { PageViewport(pages, fitWhole, it[0] as Int, it[1] as Float) }
        )
    }
}
