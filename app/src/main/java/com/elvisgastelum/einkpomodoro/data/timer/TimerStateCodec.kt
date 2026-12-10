package com.elvisgastelum.einkpomodoro.data.timer

import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.CycleCounter
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Current on-disk schema version; any other version decodes to the default state. */
internal const val TIMER_STATE_VERSION = 1

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** Whether a persisted session was counting down or frozen. */
@Serializable
internal enum class RunStatusDto { RUNNING, PAUSED }

/** Persisted shape of an [ActiveSession], flattened; domain types stay unannotated. */
@Serializable
internal data class ActiveSessionDto(
    val uuid: String,
    val phase: Phase,
    val labelId: Long? = null,
    val settingsWorkMs: Long,
    val settingsShortBreakMs: Long,
    val settingsLongBreakMs: Long,
    val settingsLongBreakEvery: Int,
    val settingsAutoStart: Boolean,
    val plannedMs: Long,
    val startWall: Long,
    val cycleIndex: Int,
    val resetRequested: Boolean = false,
    val status: RunStatusDto,
    // Running only.
    val wallEndMs: Long? = null,
    val elapsedEndMs: Long? = null,
    val bootCount: Int? = null,
    val durationMs: Long? = null,
    // Paused only.
    val pausedRemainingMs: Long? = null,
)

/** Persisted shape of a whole [TimerState]. */
@Serializable
internal data class TimerStateDto(
    val version: Int = TIMER_STATE_VERSION,
    val nextPhase: Phase = Phase.WORK,
    val counterEpochDay: Long = 0L,
    val counterCompletedWork: Int = 0,
    val lastLabelId: Long? = null,
    val session: ActiveSessionDto? = null,
)

/** Encodes [state] as a versioned JSON string. */
internal fun encodeTimerState(state: TimerState): String =
    json.encodeToString(TimerStateDto.serializer(), state.toDto())

/**
 * Decodes a string written by [encodeTimerState]. Any failure (malformed JSON, unknown enum name,
 * unsupported version, values rejected by domain invariants) yields the default [TimerState], so a
 * corrupt file never bricks the timer.
 */
internal fun decodeTimerState(raw: String?): TimerState {
    if (raw == null) return TimerState()
    return try {
        val dto = json.decodeFromString(TimerStateDto.serializer(), raw)
        if (dto.version != TIMER_STATE_VERSION) TimerState() else dto.toDomain()
    } catch (_: Exception) {
        TimerState()
    }
}

private fun TimerState.toDto() = TimerStateDto(
    nextPhase = nextPhase,
    counterEpochDay = counter.epochDay,
    counterCompletedWork = counter.completedWork,
    lastLabelId = lastLabelId,
    session = session?.toDto(),
)

private fun ActiveSession.toDto(): ActiveSessionDto {
    val running = run as? RunState.Running
    val paused = run as? RunState.Paused
    return ActiveSessionDto(
        uuid = uuid,
        phase = phase,
        labelId = labelId,
        settingsWorkMs = settings.workMs,
        settingsShortBreakMs = settings.shortBreakMs,
        settingsLongBreakMs = settings.longBreakMs,
        settingsLongBreakEvery = settings.longBreakEvery,
        settingsAutoStart = settings.autoStart,
        plannedMs = plannedMs,
        startWall = startWall,
        cycleIndex = cycleIndex,
        resetRequested = resetRequested,
        status = if (running != null) RunStatusDto.RUNNING else RunStatusDto.PAUSED,
        wallEndMs = running?.deadline?.wallEndMs,
        elapsedEndMs = running?.deadline?.elapsedEndMs,
        bootCount = running?.deadline?.bootCount,
        durationMs = running?.deadline?.durationMs,
        pausedRemainingMs = paused?.remainingMs,
    )
}

private fun TimerStateDto.toDomain() = TimerState(
    nextPhase = nextPhase,
    counter = CycleCounter(epochDay = counterEpochDay, completedWork = counterCompletedWork),
    lastLabelId = lastLabelId,
    session = session?.toDomain(),
)

private fun ActiveSessionDto.toDomain(): ActiveSession {
    val run = when (status) {
        RunStatusDto.RUNNING -> RunState.Running(
            Deadline(
                bootCount = requireNotNull(bootCount) { "bootCount missing" },
                elapsedEndMs = requireNotNull(elapsedEndMs) { "elapsedEndMs missing" },
                wallEndMs = requireNotNull(wallEndMs) { "wallEndMs missing" },
                durationMs = requireNotNull(durationMs) { "durationMs missing" },
            ),
        )
        RunStatusDto.PAUSED -> RunState.Paused(requireNotNull(pausedRemainingMs) { "pausedRemainingMs missing" })
    }
    return ActiveSession(
        uuid = uuid,
        phase = phase,
        labelId = labelId,
        settings = TimerSettings(
            workMs = settingsWorkMs,
            shortBreakMs = settingsShortBreakMs,
            longBreakMs = settingsLongBreakMs,
            longBreakEvery = settingsLongBreakEvery,
            autoStart = settingsAutoStart,
        ),
        plannedMs = plannedMs,
        startWall = startWall,
        cycleIndex = cycleIndex,
        run = run,
        resetRequested = resetRequested,
    )
}
