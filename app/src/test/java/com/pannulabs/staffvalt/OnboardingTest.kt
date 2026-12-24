package com.pannulabs.staffvalt

import com.pannulabs.staffvalt.data.local.Onboarding
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingTest {
    @Test
    fun freshInstallNeedsOnboarding() = assertTrue(Onboarding.isNeeded(null, 100, 100))

    @Test
    fun existingUserWhoUpdatesSkipsOnboarding() = assertFalse(Onboarding.isNeeded(null, 100, 200))

    @Test
    fun finishedOnboardingStaysFinished() = assertFalse(Onboarding.isNeeded(false, 100, 100))

    @Test
    fun updateHalfwayThroughKeepsOnboarding() = assertTrue(Onboarding.isNeeded(true, 100, 200))
}
