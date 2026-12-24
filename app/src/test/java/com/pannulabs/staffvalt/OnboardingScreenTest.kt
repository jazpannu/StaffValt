package com.pannulabs.staffvalt

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pannulabs.staffvalt.data.drive.GoogleAccountState
import com.pannulabs.staffvalt.ui.screens.OnboardingContent
import com.pannulabs.staffvalt.ui.theme.StaffVaultTheme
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
class OnboardingScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var account by mutableStateOf(GoogleAccountState())
    private var connecting by mutableStateOf(false)
    private var error by mutableStateOf<String?>(null)
    private var connects = 0
    private var finishes = 0

    @Before
    fun openSecondStep() {
        compose.setContent {
            StaffVaultTheme {
                OnboardingContent(account, connecting, error, onConnect = { connects++ }, onFinish = { finishes++ })
            }
        }
        compose.onNodeWithText("Get started").assertIsDisplayed().performClick()
        compose.waitForIdle()
    }

    @Test
    fun secondStepConnectsGoogle() {
        compose.onNodeWithText("Connect Google Drive").assertIsDisplayed().performClick()
        assertEquals(1, connects)
        assertEquals(0, finishes)
    }

    @Test
    fun connectingCanBeSkipped() {
        compose.onNodeWithTag("onboarding_skip").assertIsDisplayed().performClick()
        assertEquals(1, finishes)
        assertEquals(0, connects)
    }

    @Test
    fun buttonIsDisabledWhileConnecting() {
        connecting = true
        compose.onNodeWithTag("onboarding_connect").assertIsNotEnabled()
    }

    @Test
    fun failureIsShownWithoutLeavingTheStep() {
        error = "Google sign-in was cancelled."
        compose.onNodeWithTag("onboarding_error").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_skip").assertIsDisplayed()
    }

    @Test
    fun connectedAccountOpensTheVault() {
        account = GoogleAccountState(isConnected = true, email = "me@example.com")
        compose.onNodeWithText("Connected as me@example.com").assertIsDisplayed()
        compose.onNodeWithText("Open my vault").performClick()
        assertEquals(1, finishes)
    }

    @Test
    fun backReturnsToTheWelcome() {
        compose.onNodeWithTag("onboarding_back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Get started").assertIsDisplayed()
    }
}
