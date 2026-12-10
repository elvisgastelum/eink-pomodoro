package com.elvisgastelum.einkpomodoro.data.stats

import com.elvisgastelum.einkpomodoro.data.db.SessionEntity
import com.elvisgastelum.einkpomodoro.data.db.SessionPhase
import com.elvisgastelum.einkpomodoro.data.db.SessionStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Number of local days the stats screen shows, today included. */
const val STATS_DAYS = 7

/** Totals for one local [date]: completed work sessions and focused time. */
data class DayStats(val date: LocalDate, val pomodoros: Int, val focusMs: Long)

/** Half-open wall-clock range `[fromWall, toWall)` in epoch milliseconds. */
data class StatsWindow(val fromWall: Long, val toWall: Long)

/**
 * The range covering the [STATS_DAYS] local days ending on [today], from local midnight
 * six days back to local midnight after [today]. Daylight-saving days of 23 or 25 hours are
 * handled by resolving each midnight in [zone].
 */
fun statsWindow(today: LocalDate, zone: ZoneId): StatsWindow = StatsWindow(
    fromWall = today.minusDays(STATS_DAYS - 1L).atStartOfDay(zone).toInstant().toEpochMilli(),
    toWall = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
)

/** The local date of the epoch-millisecond instant [wall] in [zone]. */
fun localDateOf(wall: Long, zone: ZoneId): LocalDate =
    Instant.ofEpochMilli(wall).atZone(zone).toLocalDate()

/**
 * Totals per local day for the [STATS_DAYS] days ending on [today], newest first and
 * zero-filled. A session belongs to the local date of its start; sessions outside those days
 * are ignored. A null [labelId] means every session, otherwise only that label's sessions.
 * Only work sessions count: completed ones are pomodoros, and completed, skipped or reset ones
 * add their focused time. Missed sessions add nothing.
 */
fun summarizeDays(
    sessions: List<SessionEntity>,
    today: LocalDate,
    zone: ZoneId,
    labelId: Long?,
): List<DayStats> {
    val dates = (0L until STATS_DAYS).map { today.minusDays(it) }
    val pomodoros = HashMap<LocalDate, Int>()
    val focus = HashMap<LocalDate, Long>()
    for (s in sessions) {
        if (s.phase != SessionPhase.WORK) continue
        if (labelId != null && s.labelId != labelId) continue
        val date = localDateOf(s.startWall, zone)
        if (date !in dates) continue
        when (s.status) {
            SessionStatus.COMPLETED -> {
                pomodoros.merge(date, 1, Int::plus)
                focus.merge(date, s.focusedMs, Long::plus)
            }
            SessionStatus.SKIPPED, SessionStatus.RESET -> focus.merge(date, s.focusedMs, Long::plus)
            SessionStatus.MISSED -> Unit
        }
    }
    return dates.map { DayStats(it, pomodoros[it] ?: 0, focus[it] ?: 0L) }
}

/** Whole minutes in [focusMs], rounded down. */
fun focusMinutes(focusMs: Long): Long = focusMs / 60_000
