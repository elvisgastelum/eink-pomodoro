package com.elvisgastelum.einkpomodoro.data.timer

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen

/** Name of the Preferences DataStore file that holds the timer state. Settings live in a separate store. */
internal const val TIMER_STATE_DATASTORE_NAME = "timer_state"

/** The single key holding the whole [TimerState] as JSON, so every save is atomic. */
internal val TIMER_STATE_KEY = stringPreferencesKey("state_json")

/** Replaces a corrupt timer-state file with empty preferences, so the timer reads as idle. */
internal val timerStateCorruptionHandler: ReplaceFileCorruptionHandler<Preferences> =
    ReplaceFileCorruptionHandler { emptyPreferences() }

/**
 * The per-process timer-state DataStore, backed by the [TIMER_STATE_DATASTORE_NAME] file.
 * DataStore allows one instance per file per process, so only `AppContainer` builds the
 * production store from this delegate. A corrupt file is replaced with empty preferences.
 */
internal val Context.timerStateDataStore: DataStore<Preferences> by preferencesDataStore(
    name = TIMER_STATE_DATASTORE_NAME,
    corruptionHandler = timerStateCorruptionHandler,
)

/**
 * Persists the whole [TimerState] as one JSON string in a Preferences [DataStore].
 *
 * Bad data never fails a read: a missing, corrupt or unsupported value reads as the default
 * [TimerState] so the timer cannot be bricked by a bad file. An I/O failure is NOT bad data: it
 * is never turned into the default, because acting on a false idle state would overwrite the
 * real persisted session.
 *
 * @param dataStore the store to read and write the state in.
 */
class TimerStateStore(private val dataStore: DataStore<Preferences>) {

    /**
     * Current state, re-emitted on every change and never repeating an equal value.
     * A transient [IOException] while reading is retried with exponential backoff (100 ms doubling,
     * capped at 5 s) instead of emitting a false default or completing, so observers keep updating.
     */
    val state: Flow<TimerState> = dataStore.data
        .retryWhen { cause, attempt ->
            if (cause is IOException) {
                delay(minOf(100L shl minOf(attempt, 6L).toInt(), 5_000L))
                true
            } else {
                false
            }
        }
        .map { decodeTimerState(it[TIMER_STATE_KEY]) }
        .distinctUntilChanged()

    /**
     * Reads the current state once. Throws [IOException] when the store cannot be read, so callers
     * never mistake an I/O failure for an idle timer.
     */
    suspend fun read(): TimerState = decodeTimerState(dataStore.data.first()[TIMER_STATE_KEY])

    /** Writes [state] in a single atomic edit; write [IOException]s propagate to the caller. */
    suspend fun save(state: TimerState) {
        val encoded = encodeTimerState(state)
        dataStore.edit { it[TIMER_STATE_KEY] = encoded }
    }
}
