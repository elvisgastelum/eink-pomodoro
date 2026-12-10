package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimerLifecycleTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val clock = FakeClock()
    private var state by mutableStateOf<TimerState?>(null)
    private val settings = Settings()

    private fun running(ms: Long) = TimerState(
        session = ActiveSession(
            uuid = "u1",
            phase = Phase.WORK,
            labelId = null,
            settings = TimerSettings(),
            plannedMs = 25 * 60_000L,
            startWall = 0L,
            cycleIndex = 0,
            run = RunState.Running(Deadline.after(clock, ms)),
        ),
    )

    @Test
    fun returningToTheAppRecomputesFromStoredEndTime() {
        state = running(25 * 60_000L)
        rule.setContent {
            EinkTheme {
                Box(Modifier.width(360.dp).height(480.dp)) {
                    TimerContent(state, settings, clock, { }, { }, refreshController = RefreshController { false })
                }
            }
        }
        rule.onNodeWithTag("timer_digits").assertTextEquals("25")

        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        // Time passes while the app is stopped; the compose main clock is not advanced.
        clock.advanceBy(10 * 60_000L)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()

        rule.onNodeWithTag("timer_digits").assertTextEquals("15")
    }
}
