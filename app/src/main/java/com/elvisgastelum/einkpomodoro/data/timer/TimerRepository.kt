package com.elvisgastelum.einkpomodoro.data.timer

import android.database.sqlite.SQLiteConstraintException
import com.elvisgastelum.einkpomodoro.data.db.LabelDao
import com.elvisgastelum.einkpomodoro.data.db.SessionDao
import com.elvisgastelum.einkpomodoro.data.db.SessionEntity
import com.elvisgastelum.einkpomodoro.data.settings.SettingsRepository
import com.elvisgastelum.einkpomodoro.domain.timer.PomodoroStateMachine
import com.elvisgastelum.einkpomodoro.domain.timer.TimerCommand
import com.elvisgastelum.einkpomodoro.domain.timer.TimerOutcome
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Applies timer commands to the persisted [TimerState] and records finished sessions in Room.
 *
 * Every command runs under one [Mutex], so concurrent callers are serialized.
 */
class TimerRepository(
    private val stateStore: TimerStateStore,
    private val sessionDao: SessionDao,
    private val labelDao: LabelDao,
    private val settingsRepository: SettingsRepository,
    private val stateMachine: PomodoroStateMachine,
) {
    private val mutex = Mutex()

    /** The persisted timer state, re-emitted on every change. */
    val state: Flow<TimerState> = stateStore.state

    /**
     * Reduces [command] against the stored state and persists the result.
     *
     * A rejected command writes nothing. Otherwise the finished-session record (if any) is inserted
     * FIRST and the new state saved SECOND. If the process dies after the insert but before the
     * save, the stored state still holds the old session; replaying the command later yields the
     * same session uuid and `insertIgnore` drops the duplicate row. Saving first would instead
     * lose the row on such a death.
     */
    suspend fun dispatch(command: TimerCommand): TimerOutcome = mutex.withLock {
        val outcome = stateMachine.reduce(stateStore.read(), command)
        if (outcome.rejection != null) return@withLock outcome
        outcome.record?.let { insertRecord(it.toEntity()) }
        stateStore.save(outcome.state)
        outcome
    }

    /** Inserts [entity], dropping a label that no longer exists so the row is never lost. */
    private suspend fun insertRecord(entity: SessionEntity) {
        val labelId = entity.labelId
        val safe = if (labelId != null && labelDao.getById(labelId) == null) entity.copy(labelId = null) else entity
        try {
            sessionDao.insertIgnore(safe)
        } catch (e: SQLiteConstraintException) {
            // The label row can vanish between the check and the insert; keep the session without it.
            if (safe.labelId == null) throw e
            sessionDao.insertIgnore(safe.copy(labelId = null))
        }
    }

    private suspend fun currentSettings(): TimerSettings =
        settingsRepository.settings.first().toTimerSettings()

    /** Starts the next phase with the current settings; [labelId] applies to work only. */
    suspend fun start(labelId: Long? = null): TimerOutcome =
        dispatch(TimerCommand.Start(currentSettings(), labelId))

    /** Freezes the running session. */
    suspend fun pause(): TimerOutcome = dispatch(TimerCommand.Pause)

    /** Continues the paused session. */
    suspend fun resume(): TimerOutcome = dispatch(TimerCommand.Resume)

    /** Ends the session early, recording it as skipped. */
    suspend fun skip(): TimerOutcome = dispatch(TimerCommand.Skip)

    /** Asks to reset the session. */
    suspend fun requestReset(): TimerOutcome = dispatch(TimerCommand.RequestReset)

    /** Confirms a requested reset. */
    suspend fun confirmReset(): TimerOutcome = dispatch(TimerCommand.ConfirmReset)

    /** Withdraws a requested reset. */
    suspend fun cancelReset(): TimerOutcome = dispatch(TimerCommand.CancelReset)

    /** Reconciles the persisted state after process start or boot. */
    suspend fun restore(): TimerOutcome = dispatch(TimerCommand.Restore)

    /** Re-anchors the running deadline's wall end after a wall-clock change; read the corrected wall end from the returned state. */
    suspend fun rebaseWallClock(): TimerOutcome = dispatch(TimerCommand.RebaseWallClock)

    /** Handles the deadline firing; [serviceAlive] says whether an auto-started next session can run. */
    suspend fun complete(serviceAlive: Boolean): TimerOutcome =
        dispatch(TimerCommand.Complete(currentSettings(), serviceAlive))
}
