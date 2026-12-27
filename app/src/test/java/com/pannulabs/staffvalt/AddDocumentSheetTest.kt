package com.pannulabs.staffvalt

import android.app.Application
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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import com.pannulabs.staffvalt.ui.components.AddDocumentSheet
import com.pannulabs.staffvalt.ui.theme.StaffVaultTheme
import com.pannulabs.staffvalt.ui.viewmodel.AddPreset
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Real text sizes, so "is displayed" means what it says.
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h740dp")
class AddDocumentSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val restoration = StateRestorationTester(compose)

    private var saving by mutableStateOf(false)
    private var error by mutableStateOf<String?>(null)
    private var closes = 0
    private val saved = mutableListOf<String>()

    @Before
    fun open() {
        restoration.setContent {
            StaffVaultTheme {
                AddDocumentSheet(
                    preset = AddPreset(),
                    onDismiss = { closes++ },
                    onSave = { title, _, _, _, _, _, _, _, _, _, _, _ -> saved += title },
                    onDiscardScan = {},
                    isGoogleConnected = false,
                    isSaving = saving,
                    error = error
                )
            }
        }
    }

    private fun close() {
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()
    }

    private fun pressBack() {
        Espresso.pressBack()
        compose.waitForIdle()
    }

    @Test
    fun saveIsInViewWithoutScrolling() {
        compose.onNodeWithTag("save_document_button").assertIsDisplayed().performClick()
        assertEquals(listOf("First Appointment Letter"), saved)
    }

    @Test
    fun emptyFormClosesStraightAway() {
        close()
        assertEquals(1, closes)
    }

    @Test
    fun typedDetailsAreNotLostWithoutAsking() {
        compose.onNodeWithTag("doc_title_input").performScrollTo().performTextInput("My order")
        close()
        assertEquals(0, closes)
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("My order").assertExists()

        close()
        compose.onNodeWithText("Discard").performClick()
        assertEquals(1, closes)
    }

    @Test
    fun backAsksBeforeDiscarding() {
        compose.onNodeWithTag("doc_title_input").performScrollTo().performTextInput("My order")
        pressBack()
        assertEquals(0, closes)
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("My order").assertExists()
    }

    @Test
    fun backClosesAnEmptyForm() {
        pressBack()
        assertEquals(1, closes)
    }

    @Test
    fun typedDetailsSurviveTurningThePhone() {
        compose.onNodeWithTag("doc_title_input").performScrollTo().performTextInput("My order")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("My order").assertExists()
    }

    @Test
    fun cannotSaveTwiceOrCloseWhileSaving() {
        saving = true
        compose.onNodeWithTag("save_document_button").assertIsNotEnabled()
        close()
        assertEquals(0, closes)
    }

    @Test
    fun failedSaveIsExplainedNextToTheButton() {
        error = "Could not save the document: disk full"
        compose.onNodeWithText("Could not save the document: disk full").assertIsDisplayed()
    }
}
