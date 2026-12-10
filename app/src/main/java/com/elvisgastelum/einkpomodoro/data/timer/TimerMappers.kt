package com.elvisgastelum.einkpomodoro.data.timer

import com.elvisgastelum.einkpomodoro.data.db.SessionEntity
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.SessionRecord
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.data.db.SessionPhase as DbPhase
import com.elvisgastelum.einkpomodoro.data.db.SessionStatus as DbStatus
import com.elvisgastelum.einkpomodoro.domain.timer.SessionStatus as DomainStatus

/** Converts user settings (minutes) to the millisecond snapshot the state machine reads. */
fun Settings.toTimerSettings(): TimerSettings = TimerSettings(
    workMs = workMinutes * 60_000L,
    shortBreakMs = shortBreakMinutes * 60_000L,
    longBreakMs = longBreakMinutes * 60_000L,
    longBreakEvery = longBreakInterval,
    autoStart = autoStartEnabled,
)

/** Maps a finished session to its Room row; the uuid carries over unchanged. */
internal fun SessionRecord.toEntity(): SessionEntity = SessionEntity(
    uuid = uuid,
    phase = when (phase) {
        Phase.WORK -> DbPhase.WORK
        Phase.SHORT_BREAK -> DbPhase.SHORT_BREAK
        Phase.LONG_BREAK -> DbPhase.LONG_BREAK
    },
    status = when (status) {
        DomainStatus.COMPLETED -> DbStatus.COMPLETED
        DomainStatus.SKIPPED -> DbStatus.SKIPPED
        DomainStatus.RESET -> DbStatus.RESET
        DomainStatus.MISSED -> DbStatus.MISSED
    },
    startWall = startWall,
    endWall = endWall,
    plannedMs = plannedMs,
    focusedMs = focusedMs,
    cycleIndex = cycleIndex,
    labelId = labelId,
)
