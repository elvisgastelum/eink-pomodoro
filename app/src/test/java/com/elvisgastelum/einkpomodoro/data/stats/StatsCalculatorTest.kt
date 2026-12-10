package com.elvisgastelum.einkpomodoro.data.stats

import com.elvisgastelum.einkpomodoro.data.db.SessionEntity
import com.elvisgastelum.einkpomodoro.data.db.SessionPhase
import com.elvisgastelum.einkpomodoro.data.db.SessionStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsCalculatorTest {

    private val mexico = ZoneId.of("America/Mexico_City")
    private val newYork = ZoneId.of("America/New_York")
    private val today = LocalDate.of(2026, 5, 20)

    private fun wall(date: LocalDate, hour: Int, minute: Int, zone: ZoneId = mexico): Long =
        LocalDateTime.of(date, java.time.LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    private fun session(
        startWall: Long,
        phase: SessionPhase = SessionPhase.WORK,
        status: SessionStatus = SessionStatus.COMPLETED,
        focusedMs: Long = 25 * 60_000L,
        labelId: Long? = null,
    ) = SessionEntity(
        uuid = "u$startWall-$phase-$status-$labelId",
        phase = phase,
        status = status,
        startWall = startWall,
        endWall = startWall + focusedMs,
        plannedMs = 25 * 60_000L,
        focusedMs = focusedMs,
        cycleIndex = 1,
        labelId = labelId,
    )

    private fun summarize(sessions: List<SessionEntity>, labelId: Long? = null) =
        summarizeDays(sessions, today, mexico, labelId)

    @Test
    fun countsOnlyCompletedWorkSessions() {
        val t = wall(today, 9, 0)
        val result = summarize(
            listOf(
                session(t, status = SessionStatus.COMPLETED),
                session(t + 1, status = SessionStatus.SKIPPED),
                session(t + 2, status = SessionStatus.RESET),
                session(t + 3, status = SessionStatus.MISSED),
                session(t + 4, phase = SessionPhase.SHORT_BREAK),
                session(t + 5, phase = SessionPhase.LONG_BREAK),
            ),
        )
        assertEquals(1, result.first().pomodoros)
    }

    @Test
    fun focusIncludesPartialSkippedAndResetWork() {
        val t = wall(today, 9, 0)
        val result = summarize(
            listOf(
                session(t, status = SessionStatus.COMPLETED, focusedMs = 1_000L),
                session(t + 1, status = SessionStatus.SKIPPED, focusedMs = 200L),
                session(t + 2, status = SessionStatus.RESET, focusedMs = 30L),
            ),
        )
        assertEquals(1_230L, result.first().focusMs)
    }

    @Test
    fun missedWorkContributesNoFocus() {
        val t = wall(today, 9, 0)
        val result = summarize(listOf(session(t, status = SessionStatus.MISSED, focusedMs = 900_000L)))
        assertEquals(0L, result.first().focusMs)
        assertEquals(0, result.first().pomodoros)
    }

    @Test
    fun breaksAreExcludedFromFocus() {
        val t = wall(today, 9, 0)
        val result = summarize(
            listOf(
                session(t, phase = SessionPhase.SHORT_BREAK, focusedMs = 5_000L),
                session(t + 1, phase = SessionPhase.LONG_BREAK, focusedMs = 7_000L),
            ),
        )
        assertEquals(0L, result.first().focusMs)
    }

    @Test
    fun sessionsBelongToTheLocalDateOfTheirStart() {
        val late = wall(today, 23, 30)
        val early = wall(today.plusDays(1), 0, 10)
        val result = summarizeDays(listOf(session(late), session(early)), today.plusDays(1), mexico, null)
        assertEquals(today.plusDays(1), result[0].date)
        assertEquals(1, result[0].pomodoros)
        assertEquals(today, result[1].date)
        assertEquals(1, result[1].pomodoros)
    }

    @Test
    fun utcNextDayButLocalSameDayGoesToLocalDay() {
        // 2026-05-20 20:00 in Mexico City (UTC-6) is 2026-05-21 02:00 UTC.
        val t = wall(today, 20, 0)
        assertEquals(LocalDate.of(2026, 5, 21), localDateOf(t, ZoneId.of("UTC")))
        assertEquals(today, localDateOf(t, mexico))
        val result = summarize(listOf(session(t)))
        assertEquals(1, result.first().pomodoros)
    }

    @Test
    fun returnsSevenZeroFilledDaysNewestFirst() {
        val result = summarize(emptyList())
        assertEquals(STATS_DAYS, result.size)
        assertEquals((0L..6L).map { today.minusDays(it) }, result.map { it.date })
        assertEquals(true, result.all { it.pomodoros == 0 && it.focusMs == 0L })
    }

    @Test
    fun sessionsOutsideTheSevenDatesAreIgnored() {
        val result = summarize(
            listOf(
                session(wall(today.minusDays(7), 12, 0)),
                session(wall(today.minusDays(6), 12, 0)),
                session(wall(today.plusDays(1), 0, 5)),
            ),
        )
        assertEquals(1, result.sumOf { it.pomodoros })
        assertEquals(1, result.last().pomodoros)
    }

    @Test
    fun labelFilterNullIsAllAndIdIsOnlyThatLabel() {
        val t = wall(today, 9, 0)
        val sessions = listOf(
            session(t, labelId = null),
            session(t + 1, labelId = 1L),
            session(t + 2, labelId = 2L),
        )
        assertEquals(3, summarize(sessions, null).first().pomodoros)
        assertEquals(1, summarize(sessions, 1L).first().pomodoros)
        assertEquals(1, summarize(sessions, 2L).first().pomodoros)
        assertEquals(0, summarize(sessions, 3L).first().pomodoros)
    }

    @Test
    fun statsWindowBoundsAreLocalMidnights() {
        val w = statsWindow(today, mexico)
        assertEquals(today.minusDays(6).atStartOfDay(mexico).toInstant().toEpochMilli(), w.fromWall)
        assertEquals(today.plusDays(1).atStartOfDay(mexico).toInstant().toEpochMilli(), w.toWall)
    }

    @Test
    fun statsWindowAcrossSpringForwardIsOneHourShort() {
        val w = statsWindow(LocalDate.of(2026, 3, 8), newYork)
        assertEquals(7 * 24 * 3_600_000L - 3_600_000L, w.toWall - w.fromWall)
    }

    @Test
    fun focusMinutesFloors() {
        assertEquals(0L, focusMinutes(59_999L))
        assertEquals(1L, focusMinutes(60_000L))
        assertEquals(1L, focusMinutes(119_999L))
    }
}
