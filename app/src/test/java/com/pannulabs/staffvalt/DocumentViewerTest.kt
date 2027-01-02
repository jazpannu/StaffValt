package com.pannulabs.staffvalt

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.test.espresso.Espresso
import com.pannulabs.staffvalt.ui.theme.StaffVaultTheme
import com.pannulabs.staffvalt.ui.viewer.DocumentPages
import com.pannulabs.staffvalt.ui.viewer.DocumentViewer
import com.pannulabs.staffvalt.ui.viewer.PhotoPages
import com.pannulabs.staffvalt.ui.viewer.ViewerState
import com.pannulabs.staffvalt.ui.viewer.decodePhoto
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h740dp")
class DocumentViewerTest {
    @get:Rule
    val compose = createComposeRule()

    private val restoration = StateRestorationTester(compose)
    private val drawn = mutableListOf<Pair<Int, IntSize>>()
    private var state by mutableStateOf<ViewerState>(ViewerState.Loading)
    private var closes = 0
    private var opensElsewhere = 0
    private val passwords = mutableListOf<String>()

    private val fourPages = object : DocumentPages {
        override val sizes = List(4) { IntSize(595, 842) }
        override val isPhoto = false
        override fun render(page: Int, pageSize: IntSize, region: IntRect): Bitmap {
            drawn += page to pageSize
            return Bitmap.createBitmap(region.width, region.height, Bitmap.Config.ARGB_8888)
        }
        override fun close() = Unit
    }

    @Before
    fun open() {
        restoration.setContent {
            StaffVaultTheme {
                DocumentViewer(
                    title = "Promotion Order",
                    state = state,
                    onClose = { closes++ },
                    onShare = {},
                    onPassword = { passwords += it },
                    onOpenElsewhere = { opensElsewhere++ },
                    renderOn = Dispatchers.Main
                )
            }
        }
    }

    private fun show(new: ViewerState) {
        state = new
        compose.waitForIdle()
    }

    @Test
    fun scrollingShowsWhichPageIsBeingRead() {
        show(ViewerState.Ready(fourPages))
        compose.onNodeWithText("Page 1 of 4").assertIsDisplayed()
        repeat(12) { compose.onNodeWithTag("document_pages").performTouchInput { swipeUp() } }
        compose.onNodeWithText("Page 4 of 4").assertIsDisplayed()
        assertEquals(setOf(0, 1, 2, 3), drawn.map { it.first }.toSet())
    }

    @Test
    fun theLastPagesAreNotDrawnUntilNeeded() {
        show(ViewerState.Ready(fourPages))
        assertTrue(drawn.none { it.first == 3 })
    }

    @Test
    fun zoomingDrawsThePageAgainSharper() {
        show(ViewerState.Ready(fourPages))
        val fitted = drawn.maxOf { it.second.width }
        compose.onNodeWithTag("document_pages").performTouchInput { doubleClick() }
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        assertTrue(drawn.maxOf { it.second.width } > fitted * 2)
    }

    @Test
    fun zoomButtonsWorkWithoutPinching() {
        show(ViewerState.Ready(fourPages))
        compose.onNodeWithContentDescription("Zoom out").assertIsNotEnabled()
        repeat(5) {
            compose.onNodeWithContentDescription("Zoom in").performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithContentDescription("Zoom in").assertIsNotEnabled()
    }

    @Test
    fun turningThePhoneKeepsThePage() {
        show(ViewerState.Ready(fourPages))
        repeat(12) { compose.onNodeWithTag("document_pages").performTouchInput { swipeUp() } }
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Page 1 of 4").assertDoesNotExist()
    }

    @Test
    fun backClosesTheViewer() {
        Espresso.pressBack()
        assertEquals(1, closes)
    }

    @Test
    fun asksForAPasswordAndSaysWhenItIsWrong() {
        show(ViewerState.NeedsPassword(wrongTries = 0))
        compose.onNodeWithTag("pdf_password_input").performTextInput("ABCD1990")
        compose.onNodeWithTag("pdf_password_button").performClick()
        assertEquals(listOf("ABCD1990"), passwords)

        show(ViewerState.NeedsPassword(wrongTries = 1))
        compose.onNodeWithText("That password didn't work. Try again.").assertIsDisplayed()

        // The rejected password is gone, so the next one isn't added to its end.
        compose.onNodeWithTag("pdf_password_input").performTextInput("WXYZ1985")
        compose.onNodeWithTag("pdf_password_button").performClick()
        assertEquals("WXYZ1985", passwords.last())
    }

    @Test
    fun aFileItCannotShowCanStillBeOpenedElsewhere() {
        show(ViewerState.Failed("This is another kind of file."))
        compose.onNodeWithText("This is another kind of file.").assertIsDisplayed()
        compose.onNodeWithTag("open_elsewhere_button").performClick()
        assertEquals(1, opensElsewhere)
    }

    @Test
    fun photosAreReadAndOtherFilesAreNot() {
        val jpeg = ByteArrayOutputStream().also {
            Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }.toByteArray()
        val photo = checkNotNull(decodePhoto(jpeg, maxSide = 200))
        assertEquals(200 to 100, photo.width to photo.height)
        val part = PhotoPages(photo).render(0, IntSize(50, 25), IntRect(10, 5, 50, 25))
        assertEquals(40 to 20, part?.let { it.width to it.height })
        assertNull(decodePhoto("a Word file".toByteArray(), 200))
    }
}
