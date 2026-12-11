package com.elvisgastelum.einkpomodoro.ui.stats

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.db.PomodoroDatabase
import com.elvisgastelum.einkpomodoro.data.db.SessionEntity
import com.elvisgastelum.einkpomodoro.data.db.SessionPhase
import com.elvisgastelum.einkpomodoro.data.db.SessionStatus
import com.elvisgastelum.einkpomodoro.data.stats.StatsRepository
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.ZoneProvider
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** State behavior of the stateful [StatsScreen] over a real in-memory repository. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StatsScreenStateTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = PomodoroDatabase.createInMemory(context)
    private val zone = ZoneId.of("America/Mexico_City")
    private val today = LocalDate.of(2026, 5, 20)

    private class FakeClock(var wall: Long) : Clock {
        override fun wallNow() = wall
        override fun elapsedNow() = 0L
        override fun bootCount() = Clock.UNKNOWN_BOOT_COUNT
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun at(hour: Int): Long =
        LocalDateTime.of(today, LocalTime.of(hour, 0)).atZone(zone).toInstant().toEpochMilli()

    private fun session(uuid: String, startWall: Long, labelId: Long?) =
        SessionEntity(
            uuid = uuid,
            phase = SessionPhase.WORK,
            status = SessionStatus.COMPLETED,
            startWall = startWall,
            endWall = startWall + FOCUSED_MS,
            plannedMs = FOCUSED_MS,
            focusedMs = FOCUSED_MS,
            cycleIndex = 1,
            labelId = labelId,
        )

    /** Seeds "Work" and "Gym" with one session each today; returns the Work label id. */
    private fun seed(): Long = runBlocking {
        val work = db.labelDao().insert(LabelEntity(uuid = "lw", name = "Work", createdAt = 1L))
        val gym = db.labelDao().insert(LabelEntity(uuid = "lg", name = "Gym", createdAt = 2L))
        db.sessionDao().insert(session("s1", at(9), work))
        db.sessionDao().insert(session("s2", at(10), gym))
        work
    }

    private fun show() {
        val repository = StatsRepository(db.sessionDao(), db.labelDao(), FakeClock(at(12)), ZoneProvider { zone })
        rule.setContent { EinkTheme { StatsScreen(repository) { } } }
    }

    private fun waitForText(text: String) {
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun selectingLabelFiltersWithoutLoadingState() {
        seed()
        show()
        waitForText("Pomodoros: 2")
        rule.onNodeWithText("All").assertIsSelected()

        rule.pageTo("Work").performClick()
        rule.onNodeWithText("Label", ignoreCase = true).assertExists()
        waitForText("Pomodoros: 1")
        rule.waitForIdle()

        rule.onNodeWithText("Work").assertIsSelected()
        rule.onNodeWithText("Label", ignoreCase = true).assertExists()
        rule.onAllNodesWithText("Loading…").assertCountEquals(0)
    }

    @Test
    fun deletedSelectedLabelFallsBackToAll() {
        val workId = seed()
        show()
        waitForText("Pomodoros: 2")
        rule.pageTo("Work").performClick()
        waitForText("Pomodoros: 1")

        db.openHelper.writableDatabase.execSQL("DELETE FROM labels WHERE id = ?", arrayOf<Any>(workId))
        db.invalidationTracker.refreshVersionsAsync()

        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithText("Pomodoros: 2").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("All").assertIsSelected()
    }

    private companion object {
        const val FOCUSED_MS = 25 * 60_000L
    }
}
