package com.pannulabs.staffvalt.ui.viewer

import android.graphics.Bitmap
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.tween
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DOUBLE_TAP_ZOOM = 2.5f

/** A page drawn at its fitted size keeps under this many pixels, however long the page is. */
private const val MAX_PAGE_PIXELS = 8_000_000f

/** A sharp picture of the part of a page on screen. [part] is in fractions of the page. */
private class Detail(val page: Int, val part: Rect, val image: ImageBitmap)

/**
 * The document's pages in one scrolling column. Pinch, double tap or the buttons zoom; the part
 * on screen is then drawn again at that zoom, so small print stays sharp.
 */
@Composable
fun PagesView(
    title: String,
    pages: DocumentPages,
    viewport: PageViewport,
    modifier: Modifier = Modifier,
    renderOn: CoroutineDispatcher = Dispatchers.IO
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val decay = rememberSplineBasedDecay<Offset>()
    val bottomInset = WindowInsets.navigationBars.getBottom(density)
    var screen by remember { mutableStateOf(IntSize.Zero) }
    var motion by remember { mutableStateOf<Job?>(null) }
    // A page that can't be drawn is kept as null, so it isn't tried again.
    val images = remember(pages) { mutableStateMapOf<Int, ImageBitmap?>() }
    var details by remember(pages) { mutableStateOf(emptyList<Detail>()) }

    LaunchedEffect(viewport, screen, bottomInset) {
        images.clear()
        details = emptyList()
        with(density) {
            // The space at the end lets the last lines scroll clear of the zoom buttons.
            viewport.layOut(screen.toSize(), 10.dp.toPx(), bottomInset + 72.dp.toPx(), 840.dp.toPx())
        }
        snapshotFlow {
            val wanted = viewport.visiblePages() + viewport.visiblePages(extra = 1f)
            wanted.toSet() to wanted.firstOrNull { it !in images }
        }.collect { (wanted, next) ->
            images.keys.filter { it !in wanted }.forEach { images.remove(it) }
            if (next != null) {
                val size = viewport.fittedSize(next)
                val shrink = minOf(1f, sqrt(MAX_PAGE_PIXELS / (size.width * size.height)))
                val pixels = IntSize((size.width * shrink).atLeastOne(), (size.height * shrink).atLeastOne())
                images[next] = pages.renderSafely(renderOn, next, pixels, IntRect(IntOffset.Zero, pixels))
            }
        }
    }

    LaunchedEffect(viewport, screen) {
        snapshotFlow { viewport.zoom to viewport.scroll }.collectLatest { (zoom, _) ->
            if (zoom <= 1.01f) {
                details = emptyList()
                return@collectLatest
            }
            delay(120) // Waits for the fingers to rest; until then the fitted page is stretched.
            details = viewport.visiblePages().mapNotNull { page ->
                val rect = viewport.pageOnScreen(page)
                val part = viewport.visiblePart(page)
                val size = IntSize(rect.width.atLeastOne(), rect.height.atLeastOne())
                val region = IntRect(
                    part.left.toInt(), part.top.toInt(),
                    minOf(size.width, part.right.toInt() + 1), minOf(size.height, part.bottom.toInt() + 1)
                )
                if (region.width <= 0 || region.height <= 0) return@mapNotNull null
                val image = pages.renderSafely(renderOn, page, size, region) ?: return@mapNotNull null
                val (w, h) = size.toSize()
                Detail(page, Rect(region.left / w, region.top / h, region.right / w, region.bottom / h), image)
            }
        }
    }

    fun animateZoom(target: Float, focus: Offset) {
        motion?.cancel()
        motion = scope.launch {
            animate(viewport.zoom, target.coerceIn(1f, PageViewport.MAX_ZOOM), animationSpec = tween(220)) { value, _ ->
                viewport.zoomTo(value, focus)
            }
        }
    }

    val currentPage by remember(viewport) { derivedStateOf { viewport.currentPage + 1 } }
    val description = if (pages.sizes.size > 1) "$title, page $currentPage of ${pages.sizes.size}" else title
    val textMeasurer = rememberTextMeasurer()
    val failedStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.DarkGray)

    Box(modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .onSizeChanged { screen = it }
                .testTag("document_pages")
                .semantics {
                    contentDescription = description
                    verticalScrollAxisRange = ScrollAxisRange({ viewport.scroll.y }, { viewport.maxScrollY })
                    scrollBy { x, y -> viewport.moveBy(Offset(-x, -y)) }
                }
                .pointerInput(viewport) {
                    detectTapGestures(onDoubleTap = { at ->
                        animateZoom(if (viewport.zoom > 1.1f) 1f else DOUBLE_TAP_ZOOM, at)
                    })
                }
                .pointerInput(viewport) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        motion?.cancel()
                        val tracker = VelocityTracker()
                        var moved = Offset.Zero
                        var dragging = false
                        do {
                            val event = awaitPointerEvent()
                            val pan = event.calculatePan()
                            val pinch = event.calculateZoom()
                            moved += pan
                            tracker.addPosition(event.changes.first().uptimeMillis, moved)
                            if (!dragging) {
                                dragging = moved.getDistance() > viewConfiguration.touchSlop || abs(pinch - 1f) > 0.01f
                            }
                            if (dragging) {
                                val focus = event.calculateCentroid(useCurrent = false)
                                if (pinch != 1f && focus != Offset.Unspecified) viewport.zoomTo(viewport.zoom * pinch, focus)
                                viewport.moveBy(pan)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        if (dragging) {
                            val velocity = tracker.calculateVelocity()
                            motion = scope.launch {
                                var last = Offset.Zero
                                AnimationState(Offset.VectorConverter, Offset.Zero, Offset(velocity.x, velocity.y))
                                    .animateDecay(decay) {
                                        if (!viewport.moveBy(value - last)) cancelAnimation()
                                        last = value
                                    }
                            }
                        }
                    }
                }
        ) {
            viewport.visiblePages().forEach { page ->
                val rect = viewport.pageOnScreen(page)
                drawRect(Color.White, rect.topLeft, rect.size)
                images[page]?.let { drawPart(it, rect) }
                details.filter { it.page == page }.forEach { detail ->
                    drawPart(
                        detail.image,
                        Rect(
                            rect.left + detail.part.left * rect.width, rect.top + detail.part.top * rect.height,
                            rect.left + detail.part.right * rect.width, rect.top + detail.part.bottom * rect.height
                        )
                    )
                }
                if (page in images && images[page] == null) {
                    val text = textMeasurer.measure("This page can't be shown", failedStyle)
                    drawText(text, topLeft = rect.center - Offset(text.size.width / 2f, text.size.height / 2f))
                }
            }
        }

        // For anyone who can't pinch, or is holding the phone in one hand.
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            shadowElevation = 4.dp,
            modifier = Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)
        ) {
            Row {
                val zoomedIn by remember(viewport) { derivedStateOf { viewport.zoom > 1.01f } }
                val canZoomIn by remember(viewport) { derivedStateOf { viewport.zoom < PageViewport.MAX_ZOOM - 0.01f } }
                IconButton(onClick = { animateZoom(viewport.zoom / 1.6f, viewport.center) }, enabled = zoomedIn) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out")
                }
                IconButton(onClick = { animateZoom(viewport.zoom * 1.6f, viewport.center) }, enabled = canZoomIn) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in")
                }
            }
        }
    }
}

private fun Float.atLeastOne() = maxOf(1, roundToInt())

private suspend fun DocumentPages.renderSafely(
    on: CoroutineDispatcher, page: Int, size: IntSize, region: IntRect
): ImageBitmap? = withContext(on) {
    val bitmap: Bitmap? = try {
        render(page, size, region)
    } catch (e: OutOfMemoryError) {
        null
    }
    bitmap?.asImageBitmap()
}

private fun DrawScope.drawPart(image: ImageBitmap, to: Rect) {
    // Rounded edge by edge, so the sharp part lines up with the page underneath.
    val topLeft = IntOffset(to.left.roundToInt(), to.top.roundToInt())
    val size = IntSize(to.right.roundToInt() - topLeft.x, to.bottom.roundToInt() - topLeft.y)
    drawImage(image, dstOffset = topLeft, dstSize = size, filterQuality = FilterQuality.Medium)
}
