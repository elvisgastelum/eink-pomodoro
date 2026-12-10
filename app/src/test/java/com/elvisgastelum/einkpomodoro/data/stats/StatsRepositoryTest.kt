package com.elvisgastelum.einkpomodoro.data.stats

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.db.PomodoroDatabase
import com.elvisgastelum.einkpomodoro.data.db.SessionEntity
import com.elvisgastelum.einkpomodoro.data.db.SessionPhase
import com.elvisgastelum.einkpomodoro.data.db.SessionStatus
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.ZoneProvider
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StatsRepositoryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = PomodoroDatabase.createInMemory(context)
    private val sessions = db.sessionDao()
    private val labels = db.labelDao()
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

    private fun at(date: LocalDate, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(date, java.time.LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    private fun repo(clock: Clock, tickMs: Long = 60_000L, dispatcher: kotlinx.coroutines.CoroutineDispatcher) =
        StatsRepository(sessions, labels, clock, { zone }, dispatcher, tickMs)

    private fun session(uuid: String, startWall: Long, labelId: Long? = null, focusedMs: Long = 60_000L) =
        SessionEntity(
            uuid = uuid,
            phase = SessionPhase.WORK,
            status = SessionStatus.COMPLETED,
            startWall = startWall,
            endWall = startWall + focusedMs,
            plannedMs = focusedMs,
            focusedMs = focusedMs,
            cycleIndex = 1,
            labelId = labelId,
        )

    @Test
    fun observeAllCountsTodayAndIncludesArchivedAndUnlabeled() = runTest {
        val a = labels.insert(LabelEntity(uuid = "la", name = "Alpha", createdAt = 1L))
        val old = labels.insert(LabelEntity(uuid = "lo", name = "Old", archived = true, createdAt = 2L))
        sessions.insert(session("s1", at(today, 9), labelId = a))
        sessions.insert(session("s2", at(today, 10), labelId = old))
        sessions.insert(session("s3", at(today, 11)))
        sessions.insert(session("s4", at(today.minusDays(1), 11), labelId = a))

        val snap = repo(FakeClock(at(today, 12)), dispatcher = UnconfinedTestDispatcher(testScheduler))
            .observe(null).first()

        assertEquals(today, snap.today)
        assertEquals(7, snap.days.size)
        assertEquals(3, snap.todayStats.pomodoros)
        assertEquals(180_000L, snap.todayStats.focusMs)
        assertEquals(1, snap.days[1].pomodoros)
    }

    @Test
    fun observeByLabelFiltersSessions() = runTest {
        val a = labels.insert(LabelEntity(uuid = "la", name = "Alpha", createdAt = 1L))
        sessions.insert(session("s1", at(today, 9), labelId = a))
        sessions.insert(session("s3", at(today, 11)))

        val snap = repo(FakeClock(at(today, 12)), dispatcher = UnconfinedTestDispatcher(testScheduler))
            .observe(a).first()

        assertEquals(1, snap.todayStats.pomodoros)
    }

    @Test
    fun labelsListActiveFirstThenArchivedEachByNameIgnoringCase() = runTest {
        labels.insert(LabelEntity(uuid = "1", name = "zeta", createdAt = 1L))
        labels.insert(LabelEntity(uuid = "2", name = "Beta", archived = true, createdAt = 2L))
        labels.insert(LabelEntity(uuid = "3", name = "alpha", createdAt = 3L))
        labels.insert(LabelEntity(uuid = "4", name = "Aardvark", archived = true, createdAt = 4L))

        val snap = repo(FakeClock(at(today, 12)), dispatcher = UnconfinedTestDispatcher(testScheduler))
            .observe(null).first()

        assertEquals(listOf("alpha", "zeta", "Aardvark", "Beta"), snap.labels.map { it.name })
        assertEquals(listOf(false, false, true, true), snap.labels.map { it.archived })
    }

    @Test
    fun observeTodayEmitsNextDateAfterLocalMidnight() = runTest {
        val clock = FakeClock(at(today, 23, 59))
        val repository = repo(clock, tickMs = 1_000L, dispatcher = StandardTestDispatcher(testScheduler))

        val emitted = async { repository.observeToday().take(2).toList() }
        testScheduler.runCurrent()
        clock.wall = at(today.plusDays(1), 0, 1)
        testScheduler.advanceTimeBy(1_500L)
        testScheduler.runCurrent()

        assertEquals(listOf(today, today.plusDays(1)), emitted.await())
    }
}
