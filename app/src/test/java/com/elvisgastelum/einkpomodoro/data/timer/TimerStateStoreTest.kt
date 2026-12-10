package com.elvisgastelum.einkpomodoro.data.timer

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.CycleCounter
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.emitAll
import org.junit.Assert.assertThrows
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimerStateStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.newDataStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tmp.root, "timer_state.preferences_pb") },
        )

    private val settings = TimerSettings(
        workMs = 50 * 60_000L,
        shortBreakMs = 7 * 60_000L,
        longBreakMs = 20 * 60_000L,
        longBreakEvery = 3,
        autoStart = true,
    )

    private fun session(run: RunState, resetRequested: Boolean = false) = ActiveSession(
        uuid = "session-1",
        phase = Phase.WORK,
        labelId = 7L,
        settings = settings,
        plannedMs = settings.workMs,
        startWall = 1_700_000_000_000L,
        cycleIndex = 2,
        run = run,
        resetRequested = resetRequested,
    )

    private fun state(session: ActiveSession?) = TimerState(
        nextPhase = Phase.LONG_BREAK,
        counter = CycleCounter(epochDay = 19_700L, completedWork = 2),
        lastLabelId = 7L,
        session = session,
    )

    private suspend fun DataStore<Preferences>.putRaw(json: String) {
        edit { it[TIMER_STATE_KEY] = json }
    }

    @Test
    fun defaultWhenEmpty() = runTest {
        assertEquals(TimerState(), TimerStateStore(newDataStore()).read())
    }

    @Test
    fun roundTripsIdleState() = runTest {
        val store = TimerStateStore(newDataStore())
        val idle = state(null)
        store.save(idle)
        assertEquals(idle, store.read())
    }

    @Test
    fun roundTripsRunningState() = runTest {
        val store = TimerStateStore(newDataStore())
        val running = state(
            session(RunState.Running(Deadline(bootCount = 4, elapsedEndMs = 9_000L, wallEndMs = 1_700_003_000_000L, durationMs = 3_000_000L))),
        )
        store.save(running)
        assertEquals(running, store.read())
    }

    @Test
    fun roundTripsPausedStateWithResetRequested() = runTest {
        val store = TimerStateStore(newDataStore())
        val paused = state(session(RunState.Paused(remainingMs = 1_234_567L), resetRequested = true))
        store.save(paused)
        assertEquals(paused, store.read())
    }

    @Test
    fun garbageJsonDecodesToDefault() = runTest {
        val ds = newDataStore()
        ds.putRaw("{not json at all")
        assertEquals(TimerState(), TimerStateStore(ds).read())
    }

    @Test
    fun unsupportedVersionDecodesToDefault() = runTest {
        val ds = newDataStore()
        ds.putRaw("""{"version":99,"nextPhase":"WORK","counterEpochDay":0,"counterCompletedWork":0}""")
        assertEquals(TimerState(), TimerStateStore(ds).read())
    }

    @Test
    fun invalidSettingsDecodeToDefault() = runTest {
        val ds = newDataStore()
        ds.putRaw(
            """{"version":1,"nextPhase":"WORK","counterEpochDay":1,"counterCompletedWork":0,
            "session":{"uuid":"u","phase":"WORK","settingsWorkMs":0,"settingsShortBreakMs":1,
            "settingsLongBreakMs":1,"settingsLongBreakEvery":4,"settingsAutoStart":false,
            "plannedMs":1,"startWall":1,"cycleIndex":0,"resetRequested":false,"status":"PAUSED",
            "pausedRemainingMs":1}}""",
        )
        assertEquals(TimerState(), TimerStateStore(ds).read())
    }

    @Test
    fun unknownEnumNameDecodesToDefault() = runTest {
        val ds = newDataStore()
        ds.putRaw("""{"version":1,"nextPhase":"NAP","counterEpochDay":0,"counterCompletedWork":0}""")
        assertEquals(TimerState(), TimerStateStore(ds).read())
    }

    @Test
    fun savingAfterCorruptReadWorks() = runTest {
        val ds = newDataStore()
        ds.putRaw("garbage")
        val store = TimerStateStore(ds)
        assertEquals(TimerState(), store.read())
        val paused = state(session(RunState.Paused(10_000L)))
        store.save(paused)
        assertEquals(paused, store.read())
    }

    /** A store whose [data] throws [IOException] on its first collection, then delegates. */
    private class FlakyDataStore(private val delegate: DataStore<Preferences>) : DataStore<Preferences> {
        var failures = 1
        override val data: Flow<Preferences> = flow {
            if (failures > 0) {
                failures--
                throw IOException("transient")
            }
            emitAll(delegate.data)
        }

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            delegate.updateData(transform)
    }

    @Test
    fun stateRetriesTransientIoErrorAndEmitsPersistedState() = runTest {
        val real = newDataStore()
        val persisted = state(session(RunState.Paused(10_000L)))
        TimerStateStore(real).save(persisted)
        val store = TimerStateStore(FlakyDataStore(real))
        assertEquals(persisted, store.state.first())
    }

    @Test
    fun readThrowsOnIoErrorInsteadOfDefault() = runTest {
        val real = newDataStore()
        TimerStateStore(real).save(state(session(RunState.Paused(10_000L))))
        val store = TimerStateStore(FlakyDataStore(real))
        assertThrows(IOException::class.java) { runBlocking { store.read() } }
    }

    @Test
    fun corruptFileIsReplacedByProductionHandler() = runTest {
        File(tmp.root, "timer_state.preferences_pb").writeBytes(byteArrayOf(1, 2, 3, 99, -1, -2, 42))
        val ds = PreferenceDataStoreFactory.create(
            corruptionHandler = timerStateCorruptionHandler,
            scope = backgroundScope,
            produceFile = { File(tmp.root, "timer_state.preferences_pb") },
        )
        val store = TimerStateStore(ds)
        assertEquals(TimerState(), store.state.first())
        val paused = state(session(RunState.Paused(10_000L)))
        store.save(paused)
        assertEquals(paused, store.read())
    }
}
