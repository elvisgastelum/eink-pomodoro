package com.elvisgastelum.einkpomodoro.widget

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.glance.action.ActionModifier
import androidx.glance.appwidget.action.StartServiceIntentAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.GlanceNodeMatcher
import androidx.glance.testing.unit.MappedNode
import androidx.glance.testing.unit.hasTestTag
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.di.appContainer
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.service.TimerServiceIntents
import java.time.Instant
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimerWidgetContentTest {

    private val context: Context = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val previousZone = TimeZone.getDefault()
    private val endsAt = Instant.parse("2026-01-01T14:05:00Z").toEpochMilli()

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(previousZone)
    }

    private fun assertText(state: WidgetUiState, text: String) = runGlanceAppWidgetUnitTest {
        setContext(context)
        provideComposable { TimerWidgetContent(state) }
        onNode(hasText(text)).assertExists()
    }

    @Test
    fun runningShowsEndTimeInEnglish() =
        assertText(WidgetUiState.Running(Phase.WORK, endsAt), "Focus until 14:05")

    @Test
    fun pausedShowsRoundedUpMinutesInEnglish() =
        assertText(WidgetUiState.Paused(Phase.WORK, 11 * 60_000L + 1L), "Paused, 12 min left")

    @Test
    @Config(sdk = [35], qualifiers = "es")
    fun runningShowsEndTimeInSpanish() =
        assertText(WidgetUiState.Running(Phase.WORK, endsAt), "Enfoque hasta 14:05")

    @Test
    @Config(sdk = [35], qualifiers = "es")
    fun pausedShowsRoundedUpMinutesInSpanish() =
        assertText(WidgetUiState.Paused(Phase.WORK, 12 * 60_000L), "En pausa, quedan 12 min")

    @Test
    fun idleShowsTheNextPhase() =
        assertText(WidgetUiState.Idle(Phase.SHORT_BREAK), "Next: Short break")

    @Test
    fun idlePrimaryStartsTheServiceWithTheLastUsedLabel() = runGlanceAppWidgetUnitTest {
        setContext(context)
        provideComposable { TimerWidgetContent(WidgetUiState.Idle(Phase.WORK)) }
        val start = TimerServiceIntents.start(context)
        assertFalse(start.hasExtra(TimerServiceIntents.EXTRA_LABEL_ID))
        onNode(hasTestTag("widget_primary")).assert(hasForegroundServiceAction(start))
        onNode(hasText("Start")).assertExists()
    }

    @Test
    fun runningPrimaryPauses() = runGlanceAppWidgetUnitTest {
        setContext(context)
        provideComposable { TimerWidgetContent(WidgetUiState.Running(Phase.WORK, endsAt)) }
        onNode(hasTestTag("widget_primary"))
            .assert(hasForegroundServiceAction(TimerServiceIntents.pause(context)))
    }

    @Test
    fun pausedPrimaryResumes() = runGlanceAppWidgetUnitTest {
        setContext(context)
        provideComposable { TimerWidgetContent(WidgetUiState.Paused(Phase.WORK, 60_000L)) }
        onNode(hasTestTag("widget_primary"))
            .assert(hasForegroundServiceAction(TimerServiceIntents.resume(context)))
    }

    @Test
    fun skipButtonSkips() = runGlanceAppWidgetUnitTest {
        setContext(context)
        provideComposable { TimerWidgetContent(WidgetUiState.Running(Phase.WORK, endsAt)) }
        onNode(hasTestTag("widget_skip"))
            .assert(hasForegroundServiceAction(TimerServiceIntents.skip(context)))
    }

    @Test
    fun idleHasNoSkipButton() = runGlanceAppWidgetUnitTest {
        setContext(context)
        provideComposable { TimerWidgetContent(WidgetUiState.Idle(Phase.WORK)) }
        onNode(hasTestTag("widget_skip")).assertDoesNotExist()
        onNode(hasTestTag("widget_primary")).assertExists()
    }

    @Test
    fun pausedHasASkipButton() = runGlanceAppWidgetUnitTest {
        setContext(context)
        provideComposable { TimerWidgetContent(WidgetUiState.Paused(Phase.WORK, 60_000L)) }
        onNode(hasTestTag("widget_skip")).assertExists()
    }

    @Test
    fun rendersFromTheStoredStateWithoutAnyBroadcast() = runGlanceAppWidgetUnitTest {
        setContext(context)
        val container = (context as EinkPomodoroApp).appContainer
        runBlocking { container.timerStateStore.save(TimerState(session = pausedSession())) }
        val initial = runBlocking { WidgetFactory.stateReader(container)() }
        provideComposable { TimerWidgetFromStore(container, initial) }
        onNode(hasText("Paused, 5 min left")).assertExists()
    }

    @Test
    fun theStoreFlowFollowsStoredStateChanges() = runBlocking {
        val container = (context as EinkPomodoroApp).appContainer
        container.timerStateStore.save(TimerState())
        val seen = async(Dispatchers.Default) {
            withTimeout(5_000) {
                WidgetFactory.stateFlow(container).takeWhile { it !is WidgetUiState.Paused }.toList()
            }
        }
        delay(200)
        container.timerStateStore.save(TimerState(session = pausedSession()))
        assertEquals(listOf<WidgetUiState>(WidgetUiState.Idle(Phase.WORK)), seen.await())
    }

    private fun pausedSession() = ActiveSession(
        uuid = "u",
        phase = Phase.WORK,
        labelId = null,
        settings = TimerSettings(),
        plannedMs = 25 * 60_000L,
        startWall = endsAt,
        cycleIndex = 0,
        run = RunState.Paused(5 * 60_000L),
    )

    /**
     * Matches a click that starts [expected] through a foreground-service pending intent. The
     * library's own matcher compares intents by identity, so this compares them with filterEquals.
     */
    private fun hasForegroundServiceAction(expected: Intent): GlanceNodeMatcher<MappedNode> =
        GlanceNodeMatcher("starts foreground service $expected") { node ->
            node.value.emittable.modifier.any {
                val action = (it as? ActionModifier)?.action as? StartServiceIntentAction
                action != null && action.isForegroundService && action.intent.filterEquals(expected)
            }
        }
}
