package com.elvisgastelum.einkpomodoro.di

import android.content.Context
import com.elvisgastelum.einkpomodoro.data.db.LabelDao
import com.elvisgastelum.einkpomodoro.data.db.PomodoroDatabase
import com.elvisgastelum.einkpomodoro.data.db.SessionDao
import com.elvisgastelum.einkpomodoro.data.settings.SettingsRepository
import com.elvisgastelum.einkpomodoro.data.timer.TimerRepository
import com.elvisgastelum.einkpomodoro.data.timer.TimerStateStore
import com.elvisgastelum.einkpomodoro.data.timer.timerStateDataStore
import com.elvisgastelum.einkpomodoro.domain.clock.AndroidClock
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.PomodoroStateMachine
import com.elvisgastelum.einkpomodoro.domain.timer.ZoneProvider

/**
 * Manual dependency container: the base pieces every feature builds on.
 *
 * This container is final. Later stories never edit `di/` or `EinkPomodoroApp.kt`; they build
 * their own collaborators with factory functions in their own package from these base pieces, e.g.
 * `fun timerNotifier(container: AppContainer) = TimerNotifier(container.applicationContext, container.timerRepository)`.
 *
 * It owns the only DataStore and Room instances in the process. There is no Hilt or Dagger.
 * Heavy pieces are lazy so `Application.onCreate` does no I/O.
 *
 * @param context any context; its application context is kept.
 */
class AppContainer(context: Context) {

    /** The application context. */
    val applicationContext: Context = context.applicationContext

    private val database: PomodoroDatabase by lazy { PomodoroDatabase.create(applicationContext) }

    /** Label queries and writes. */
    val labelDao: LabelDao by lazy { database.labelDao() }

    /** Session queries and writes. */
    val sessionDao: SessionDao by lazy { database.sessionDao() }

    /** User settings. */
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(applicationContext) }

    /** Wall, elapsed and boot-count time source. */
    val clock: Clock = AndroidClock(applicationContext.contentResolver)

    /** Persisted timer state over the process-wide timer-state DataStore. */
    val timerStateStore: TimerStateStore by lazy { TimerStateStore(applicationContext.timerStateDataStore) }

    private val zoneProvider: ZoneProvider = ZoneProvider.SYSTEM

    private val stateMachine: PomodoroStateMachine by lazy { PomodoroStateMachine(clock, zoneProvider) }

    /** The timer: commands in, persisted state and session rows out. */
    val timerRepository: TimerRepository by lazy {
        TimerRepository(timerStateStore, sessionDao, labelDao, settingsRepository, stateMachine)
    }
}
