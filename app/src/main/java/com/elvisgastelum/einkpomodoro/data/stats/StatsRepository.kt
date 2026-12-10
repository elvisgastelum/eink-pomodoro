package com.elvisgastelum.einkpomodoro.data.stats

import com.elvisgastelum.einkpomodoro.data.db.LabelDao
import com.elvisgastelum.einkpomodoro.data.db.SessionDao
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.ZoneProvider
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/** A label as the stats screen lists it, archived ones included. */
data class StatsLabel(val id: Long, val name: String, val archived: Boolean)

/** Everything the stats screen shows: [days] newest first, and every label. */
data class StatsSnapshot(val today: LocalDate, val days: List<DayStats>, val labels: List<StatsLabel>) {

    /** The entry for [today]. */
    val todayStats: DayStats get() = days.first()
}

/**
 * Live stats for the last [STATS_DAYS] local days. The date is re-read every [tickMs] on
 * [tickDispatcher] so the window rolls over at local midnight while a screen is open.
 */
class StatsRepository(
    private val sessionDao: SessionDao,
    private val labelDao: LabelDao,
    private val clock: Clock,
    private val zoneProvider: ZoneProvider,
    private val tickDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val tickMs: Long = 60_000,
) {

    /** The current local date. */
    fun today(): LocalDate =
        Instant.ofEpochMilli(clock.wallNow()).atZone(zoneProvider.zone()).toLocalDate()

    /** Emits the local date now and again whenever it changes. */
    fun observeToday(): Flow<LocalDate> = flow {
        while (true) {
            emit(today())
            delay(tickMs)
        }
    }.distinctUntilChanged().flowOn(tickDispatcher)

    /** Live snapshot for [labelId] (null means all labels). */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(labelId: Long?): Flow<StatsSnapshot> = observeToday().flatMapLatest { today ->
        val zone = zoneProvider.zone()
        val window = statsWindow(today, zone)
        combine(sessionDao.observeInRange(window.fromWall, window.toWall), labelDao.observeAll()) { sessions, labels ->
            StatsSnapshot(
                today = today,
                days = summarizeDays(sessions, today, zone, labelId),
                labels = labels
                    .sortedWith(compareBy({ it.archived }, { it.name.lowercase() }))
                    .map { StatsLabel(it.id, it.name, it.archived) },
            )
        }
    }
}
