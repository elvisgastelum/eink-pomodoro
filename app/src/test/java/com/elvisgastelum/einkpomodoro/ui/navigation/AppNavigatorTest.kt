package com.elvisgastelum.einkpomodoro.ui.navigation

import com.elvisgastelum.einkpomodoro.data.settings.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AppNavigatorTest {

    @Test
    fun navigatePushesANewRoute() {
        val navigator = AppNavigator(listOf(Routes.TIMER))
        navigator.navigate(Routes.SETTINGS)
        assertEquals(listOf(Routes.TIMER, Routes.SETTINGS), navigator.backStack)
        assertEquals(Routes.SETTINGS, navigator.current)
        assertTrue(navigator.canGoBack)
    }

    @Test
    fun navigateToAnExistingRoutePopsToIt() {
        val navigator = AppNavigator(listOf(Routes.TIMER, Routes.SETTINGS, Routes.LABELS))
        navigator.navigate(Routes.SETTINGS)
        assertEquals(listOf(Routes.TIMER, Routes.SETTINGS), navigator.backStack)
    }

    @Test
    fun navigateToTimerResetsTheStack() {
        val navigator = AppNavigator(listOf(Routes.TIMER, Routes.SETTINGS, Routes.STATS))
        navigator.navigate(Routes.TIMER)
        assertEquals(listOf(Routes.TIMER), navigator.backStack)
        assertFalse(navigator.canGoBack)
    }

    @Test
    fun navigateToTimerFromOnboardingDropsOnboarding() {
        val navigator = AppNavigator(listOf(Routes.ONBOARDING))
        navigator.navigate(Routes.TIMER)
        assertEquals(listOf(Routes.TIMER), navigator.backStack)
    }

    @Test
    fun backPopsAndReturnsTrue() {
        val navigator = AppNavigator(listOf(Routes.TIMER, Routes.STATS))
        assertTrue(navigator.back())
        assertEquals(Routes.TIMER, navigator.current)
    }

    @Test
    fun backAtTheRootReturnsFalse() {
        val navigator = AppNavigator(listOf(Routes.TIMER))
        assertFalse(navigator.back())
        assertEquals(listOf(Routes.TIMER), navigator.backStack)
    }

    @Test
    fun unknownRouteThrows() {
        val navigator = AppNavigator(listOf(Routes.TIMER))
        try {
            navigator.navigate("nowhere")
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertEquals(listOf(Routes.TIMER), navigator.backStack)
        }
    }

    @Test
    fun invalidInitialStackThrows() {
        try {
            AppNavigator(emptyList())
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
        }
        try {
            AppNavigator(listOf("nowhere"))
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
        }
    }

    @Test
    fun startRouteDependsOnOnboarding() {
        assertEquals(Routes.TIMER, startRouteFor(Settings(onboardingDone = true)))
        assertEquals(Routes.ONBOARDING, startRouteFor(Settings(onboardingDone = false)))
    }
}
