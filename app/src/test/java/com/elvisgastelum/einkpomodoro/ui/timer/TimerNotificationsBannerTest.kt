package com.elvisgastelum.einkpomodoro.ui.timer

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.permissions.AppPermission
import com.elvisgastelum.einkpomodoro.permissions.PermissionState
import com.elvisgastelum.einkpomodoro.permissions.PermissionStatus
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.WithFontScale
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private class FakeNotificationStatus(initial: PermissionState) : PermissionStatus {
    val mutableStates = MutableStateFlow(AppPermission.entries.associateWith { initial })
    var refreshCount = 0

    override val states: StateFlow<Map<AppPermission, PermissionState>> = mutableStates
    override fun state(permission: AppPermission) = mutableStates.value.getValue(permission)
    override fun refresh() {
        refreshCount++
    }
    override fun settingsIntent(permission: AppPermission) = Intent("test.OPEN_${permission.name}")
    override fun isApplicable(permission: AppPermission) = true
}

private class TestLifecycleOwner : LifecycleOwner {
    private val registry = LifecycleRegistry.createUnsafe(this)
    override val lifecycle: Lifecycle get() = registry
    fun moveTo(state: Lifecycle.State) {
        registry.currentState = state
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimerNotificationsBannerTest {

    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val clock = FakeClock()
    private val timer = MutableStateFlow(TimerState())
    private val commands = mutableListOf<TimerCommand>()
    private val started = mutableListOf<LabelChoice>()

    private fun show(
        status: PermissionStatus?,
        fontScale: Float? = null,
        box: Pair<Dp, Dp>? = null,
        owner: LifecycleOwner? = null,
    ) {
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides (owner ?: LocalLifecycleOwner.current)) {
                EinkTheme {
                    val screen = @Composable {
                        TimerScreen(
                            timerState = timer,
                            settings = flowOf(Settings()),
                            clock = clock,
                            onCommand = { commands += it },
                            refreshController = RefreshController { false },
                            onStart = { started += it },
                            permissionStatus = status,
                        )
                    }
                    val sized = @Composable {
                        if (box != null) {
                            Box(Modifier.requiredSize(box.first, box.second)) { screen() }
                        } else {
                            screen()
                        }
                    }
                    if (fontScale != null) WithFontScale(fontScale, sized) else sized()
                }
            }
        }
        rule.waitForIdle()
    }

    private fun running(remainingMs: Long = 25 * 60_000L) = TimerState(
        session = ActiveSession(
            uuid = "u1",
            phase = Phase.WORK,
            labelId = null,
            settings = TimerSettings(),
            plannedMs = 25 * 60_000L,
            startWall = 0L,
            cycleIndex = 0,
            run = RunState.Running(Deadline.after(clock, remainingMs)),
        ),
    )

    @Test
    fun deniedShowsTheBanner() {
        show(FakeNotificationStatus(PermissionState.DENIED))
        rule.onNodeWithTag("timer_notifications_banner").assertIsDisplayed()
        rule.onNodeWithText("Notifications are off: no alert when a session ends.")
            .assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun bannerStaysVisibleOnEveryPage() {
        // In its last minute the home has one more row. In a 320 x 464 dp box the banner and its
        // gap (152 dp) take at most half of the 344 dp the padding and the 88 dp footer leave, so
        // it sits fixed above the pages; the 192 dp pages can't hold the title, the clock, "Last
        // minute" and the meta line, so the home takes two pages.
        timer.value = running(remainingMs = 30_000L)
        show(FakeNotificationStatus(PermissionState.DENIED), box = 320.dp to 464.dp)
        val pager = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown))
        pager.assertExists()
        pager.performSemanticsAction(SemanticsActions.PageDown)
        rule.waitForIdle()
        assertFalse(rule.onNodeWithTag(SCREEN_TITLE_TAG).fetchSemanticsNode().layoutInfo.isPlaced)
        rule.onNodeWithTag("timer_notifications_banner").assertIsDisplayed()
        // The controls are the fixed footer, under the pages on every page.
        listOf("Reset", "Pause", "Skip").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        rule.pageTo(hasTestTag(SCREEN_TITLE_TAG)).assertIsDisplayed()
        rule.onNodeWithTag("timer_notifications_banner").assertIsDisplayed()
        listOf("Reset", "Pause", "Skip").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun bannerJoinsThePagesWhenItWouldCrowdThem() {
        // At 2x the banner and its gap (390 dp) fit a whole 508 dp page, but not the 333 dp a fixed
        // footer (175 dp) would leave, so the controls page too rather than clip it.
        show(FakeNotificationStatus(PermissionState.DENIED), fontScale = 2f, box = 320.dp to 540.dp)
        rule.onNodeWithTag("timer_notifications_banner").assertIsDisplayed()
        // The controls are not fixed below the banner's page: they joined the pages.
        listOf("Reset", "Start", "Skip").forEach {
            assertFalse("$it is fixed", rule.onNodeWithText(it).fetchSemanticsNode().layoutInfo.isPlaced)
        }
        // Its page holds all of it, the button included: boundsInRoot is clipped by the pages, so a
        // clipped button ends there before its own unclipped bottom.
        val button = rule.onNodeWithText("Open settings").assertIsDisplayed().fetchSemanticsNode()
        val buttonBottom = button.positionInRoot.y + button.size.height
        assertEquals(
            "the button ends at $buttonBottom but is clipped at ${button.boundsInRoot.bottom}",
            buttonBottom,
            button.boundsInRoot.bottom,
            0.5f,
        )
        rule.pageTo(hasTestTag(TIMER_DIGITS_TAG)).assertIsDisplayed()
        assertFalse(rule.onNodeWithTag("timer_notifications_banner").fetchSemanticsNode().layoutInfo.isPlaced)
        listOf("Reset", "Start", "Skip").forEach {
            rule.pageTo(it).assertIsDisplayed()
        }
        rule.pageTo(hasTestTag("timer_notifications_banner")).assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun bannerFitsOnePageAtDoubleFont() {
        // At 2x on the default 320 x 470 dp window the pages are 438 dp tall and the banner with its
        // gap is 390 dp, so its page holds all of it. The footer still joins the pages, and paging
        // still reaches every row after the banner.
        show(FakeNotificationStatus(PermissionState.DENIED), fontScale = 2f, box = 320.dp to 470.dp)
        assertBannerFitsItsPage("Open settings")
        listOf("Reset", "Start", "Skip").forEach {
            assertFalse("$it is fixed", rule.onNodeWithText(it).fetchSemanticsNode().layoutInfo.isPlaced)
        }
        rule.pageTo(hasTestTag(TIMER_DIGITS_TAG)).assertIsDisplayed()
        assertFalse(rule.onNodeWithTag("timer_notifications_banner").fetchSemanticsNode().layoutInfo.isPlaced)
        listOf("Reset", "Start", "Skip").forEach {
            rule.pageTo(it).assertIsDisplayed()
        }
        rule.pageTo(hasTestTag("timer_notifications_banner")).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "es")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun bannerFitsOnePageAtDoubleFontInSpanish() {
        show(FakeNotificationStatus(PermissionState.DENIED), fontScale = 2f, box = 320.dp to 470.dp)
        rule.onNodeWithText("Notificaciones desactivadas: sin aviso al terminar.").assertIsDisplayed()
        assertBannerFitsItsPage("Abrir ajustes")
    }

    /**
     * The banner and its [action] button end on the banner's page. Compares each node's unclipped
     * bottom (position plus size) with the page's, because bounds in root are already clipped by
     * the page and so could never show a cut-off button.
     */
    private fun assertBannerFitsItsPage(action: String) {
        val page = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown)).fetchSemanticsNode()
        val pageBottom = page.positionInRoot.y + page.size.height
        val banner = rule.onNodeWithTag("timer_notifications_banner").assertIsDisplayed().fetchSemanticsNode()
        val button = rule.onNodeWithText(action).assertIsDisplayed().fetchSemanticsNode()
        listOf("the banner" to banner, action to button).forEach { (name, node) ->
            val bottom = node.positionInRoot.y + node.size.height
            assertTrue("$name ends at $bottom, past the page bottom $pageBottom", bottom <= pageBottom + 0.5f)
        }
    }

    @Test
    fun grantedOrUnknownShowsNoBanner() {
        show(FakeNotificationStatus(PermissionState.GRANTED))
        rule.onNodeWithTag("timer_notifications_banner").assertDoesNotExist()
    }

    @Test
    fun noStatusShowsNoBanner() {
        show(null)
        rule.onNodeWithTag("timer_notifications_banner").assertDoesNotExist()
    }

    @Test
    fun timerStillStartsPausesAndEndsWithTheBanner() {
        show(FakeNotificationStatus(PermissionState.DENIED))
        rule.onNodeWithTag("timer_notifications_banner").assertIsDisplayed()

        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Start")).fetchSemanticsNodes().isNotEmpty() }
        rule.pageTo("Start").performClick()
        rule.waitForIdle()
        assertEquals(listOf<LabelChoice>(LabelChoice.Default), started)

        timer.value = running()
        rule.waitForIdle()
        rule.pageTo("Pause").performClick()
        assertEquals(listOf(TimerCommand.Pause), commands)

        timer.value = TimerState()
        rule.waitForIdle()
        rule.pageTo("Start").assertIsDisplayed()
        rule.onNodeWithTag("timer_notifications_banner").assertIsDisplayed()
    }

    @Test
    fun actionOpensTheNotificationSettings() {
        show(FakeNotificationStatus(PermissionState.DENIED))
        rule.onNodeWithText("Open settings").performClick()
        val intent = shadowOf(app).nextStartedActivity
        assertEquals("test.OPEN_NOTIFICATIONS", intent?.action)
    }

    @Test
    fun refreshesPermissionsOncePerResume() {
        // The scaffold composes the notices more than once; the refresh must not run in each copy.
        val status = FakeNotificationStatus(PermissionState.DENIED)
        val owner = TestLifecycleOwner().also { it.moveTo(Lifecycle.State.RESUMED) }
        show(status, owner = owner)
        rule.onNodeWithTag("timer_notifications_banner").assertIsDisplayed()
        assertEquals(1, status.refreshCount)

        rule.runOnIdle {
            owner.moveTo(Lifecycle.State.STARTED)
            owner.moveTo(Lifecycle.State.RESUMED)
        }
        rule.waitForIdle()
        assertEquals(2, status.refreshCount)
    }

    @Test
    fun refreshesOnResumeWhileGrantedAndShowsTheBannerOnceDenied() {
        // Returning from system settings can turn notifications off; the banner then appears.
        val status = FakeNotificationStatus(PermissionState.GRANTED)
        val owner = TestLifecycleOwner().also { it.moveTo(Lifecycle.State.RESUMED) }
        show(status, owner = owner)
        rule.onNodeWithTag("timer_notifications_banner").assertDoesNotExist()
        assertEquals(1, status.refreshCount)

        status.mutableStates.value = AppPermission.entries.associateWith { PermissionState.DENIED }
        rule.waitForIdle()
        rule.onNodeWithTag("timer_notifications_banner").assertIsDisplayed()
    }
}
