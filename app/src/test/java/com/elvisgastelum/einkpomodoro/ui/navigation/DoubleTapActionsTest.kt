package com.elvisgastelum.einkpomodoro.ui.navigation

import com.elvisgastelum.einkpomodoro.data.settings.DoubleTapAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DoubleTapActionsTest {

    private val navigated = mutableListOf<String>()
    private var refreshes = 0
    private val shortcuts = TimerShortcuts()

    private fun handler(action: DoubleTapAction, route: String) =
        doubleTapHandler(action, route, { navigated += it }, { refreshes++ }, shortcuts)

    @Test
    fun offDoesNothingOnTheTimer() {
        assertNull(handler(DoubleTapAction.Off, Routes.TIMER))
    }

    @Test
    fun refreshScreenRefreshesOnTheTimer() {
        handler(DoubleTapAction.RefreshScreen, Routes.TIMER)!!.invoke()
        assertEquals(1, refreshes)
        assertEquals(emptyList<String>(), navigated)
        assertNull(shortcuts.pending)
    }

    @Test
    fun startPauseOpensTheTimerAndRequestsStartPause() {
        handler(DoubleTapAction.StartPauseTimer, Routes.TIMER)!!.invoke()
        assertEquals(listOf(Routes.TIMER), navigated)
        assertEquals(TimerShortcut.StartPause, shortcuts.pending)
        assertEquals(0, refreshes)
    }

    @Test
    fun skipOpensTheTimerAndRequestsSkip() {
        handler(DoubleTapAction.SkipToNextSession, Routes.TIMER)!!.invoke()
        assertEquals(listOf(Routes.TIMER), navigated)
        assertEquals(TimerShortcut.Skip, shortcuts.pending)
        assertEquals(0, refreshes)
    }

    @Test
    fun openActionsNavigateToTheirScreens() {
        handler(DoubleTapAction.OpenStats, Routes.TIMER)!!.invoke()
        handler(DoubleTapAction.OpenLabels, Routes.TIMER)!!.invoke()
        handler(DoubleTapAction.OpenSettings, Routes.TIMER)!!.invoke()
        assertEquals(listOf(Routes.STATS, Routes.LABELS, Routes.SETTINGS), navigated)
        assertEquals(0, refreshes)
        assertNull(shortcuts.pending)
    }

    @Test
    fun onboardingOnlyAllowsRefresh() {
        handler(DoubleTapAction.RefreshScreen, Routes.ONBOARDING)!!.invoke()
        assertEquals(1, refreshes)
        DoubleTapAction.entries.filter { it != DoubleTapAction.RefreshScreen }.forEach {
            assertNull(it.name, handler(it, Routes.ONBOARDING))
        }
        assertEquals(emptyList<String>(), navigated)
        assertNull(shortcuts.pending)
    }

    @Test
    fun startPauseFromStatsNavigatesToTimer() {
        val handler = handler(DoubleTapAction.StartPauseTimer, Routes.STATS)
        assertNotNull(handler)
        handler!!.invoke()
        assertEquals(listOf(Routes.TIMER), navigated)
        assertEquals(TimerShortcut.StartPause, shortcuts.pending)
    }
}
