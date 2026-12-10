package com.elvisgastelum.einkpomodoro.data.timer

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.db.PomodoroDatabase
import com.elvisgastelum.einkpomodoro.data.db.SessionDao
import com.elvisgastelum.einkpomodoro.data.db.SessionEntity
import com.elvisgastelum.einkpomodoro.data.db.SessionPhase
import com.elvisgastelum.einkpomodoro.data.settings.SettingsRepository
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice
import com.elvisgastelum.einkpomodoro.domain.timer.PomodoroStateMachine
import com.elvisgastelum.einkpomodoro.domain.timer.Rejection
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.domain.timer.ZoneProvider
import java.io.File
import java.io.IOException
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.elvisgastelum.einkpomodoro.data.db.SessionStatus as DbStatus
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.SessionStatus

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimerRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = PomodoroDatabase.createInMemory(context)
    private val clock = FakeClock()
    private val uuidCounter = AtomicInteger()
    private val scopes = mutableListOf<CoroutineScope>()

    private lateinit var settingsRepository: SettingsRepository

    private fun newScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }

    private fun newDataStore(scope: CoroutineScope, name: String = "timer_state"): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "$name.preferences_pb") })

    private fun newRepository(
        dataStore: DataStore<Preferences>,
        sessionDao: SessionDao = db.sessionDao(),
    ) = TimerRepository(
        stateStore = TimerStateStore(dataStore),
        sessionDao = sessionDao,
        labelDao = db.labelDao(),
        settingsRepository = settingsRepository,
        stateMachine = PomodoroStateMachine(
            clock,
            ZoneProvider { ZoneId.of("UTC") },
            newUuid = { "uuid-${uuidCounter.incrementAndGet()}" },
        ),
    )

    @Before
    fun setUp() {
        settingsRepository = SettingsRepository(
            newDataStore(newScope(), name = "settings"),
        )
    }

    @After
    fun tearDown() {
        scopes.forEach { it.coroutineContext[Job]?.cancel() }
        db.close()
    }

    private suspend fun rows() = db.sessionDao().getInRange(0L, Long.MAX_VALUE)

    @Test
    fun startPersistsStateAndWritesNoRow() = runTest {
        val repo = newRepository(newDataStore(newScope()))
        val outcome = repo.start()
        assertTrue(outcome.accepted)
        assertEquals(outcome.state, repo.state.first())
        assertTrue(rows().isEmpty())
    }

    @Test
    fun completeAfterEndWritesOneCompletedRow() = runTest {
        db.labelDao().insert(LabelEntity(id = 3, uuid = "l", name = "Deep", createdAt = 1L))
        val repo = newRepository(newDataStore(newScope()))
        val started = repo.start(LabelChoice.Chosen(3L))
        val session = started.state.session!!
        clock.advanceBy(session.plannedMs)
        val done = repo.complete(serviceAlive = false)
        assertTrue(done.accepted)
        val row = rows().single()
        assertEquals(session.uuid, row.uuid)
        assertEquals(SessionPhase.WORK, row.phase)
        assertEquals(DbStatus.COMPLETED, row.status)
        assertEquals(session.plannedMs, row.plannedMs)
        assertEquals(session.plannedMs, row.focusedMs)
        assertEquals(session.cycleIndex, row.cycleIndex)
        assertEquals(3L, row.labelId)
        assertEquals(session.startWall, row.startWall)
    }

    @Test
    fun stateSurvivesProcessDeathAndCompletesOnce() = runTest {
        val scopeA = newScope()
        val repoA = newRepository(newDataStore(scopeA))
        repoA.start()
        clock.advanceBy(10 * 60_000L)
        repoA.pause()
        val before = repoA.state.first()
        scopeA.coroutineContext[Job]!!.cancelAndJoin()

        val repoB = newRepository(newDataStore(newScope()))
        assertEquals(before, repoB.state.first())
        repoB.resume()
        clock.advanceBy(16 * 60_000L)
        assertTrue(repoB.complete(serviceAlive = false).accepted)
        assertEquals(1, rows().size)
    }

    @Test
    fun restoreAfterRebootPastEndWritesOneMissedRow() = runTest {
        val scopeA = newScope()
        val repoA = newRepository(newDataStore(scopeA))
        repoA.start()
        scopeA.coroutineContext[Job]!!.cancelAndJoin()

        clock.reboot(offMs = 26 * 60_000L)
        val repoB = newRepository(newDataStore(newScope()))
        assertTrue(repoB.restore().accepted)
        val row = rows().single()
        assertEquals(DbStatus.MISSED, row.status)
    }

    private class FlakyDataStore(private val delegate: DataStore<Preferences>) : DataStore<Preferences> {
        @Volatile var failNext = false
        override val data = delegate.data
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            if (failNext) {
                failNext = false
                throw IOException("simulated death before save")
            }
            return delegate.updateData(transform)
        }
    }

    @Test
    fun failedSaveAfterInsertReplaysWithoutDuplicateRow() = runTest {
        val flaky = FlakyDataStore(newDataStore(newScope()))
        val repo = newRepository(flaky)
        repo.start()
        flaky.failNext = true
        assertThrows(IOException::class.java) { runBlockingDispatch { repo.skip() } }
        assertEquals(1, rows().size)

        val retried = repo.skip()
        assertTrue(retried.accepted)
        assertEquals(1, rows().size)
        assertNull(repo.state.first().session)
    }

    private fun <T> runBlockingDispatch(block: suspend () -> T): T =
        kotlinx.coroutines.runBlocking { block() }

    @Test
    fun concurrentSkipsProduceExactlyOneRow() = runTest {
        val repo = newRepository(newDataStore(newScope()))
        repo.start()
        val outcomes = (1..20).map { async(Dispatchers.Default) { repo.skip() } }.awaitAll()
        assertEquals(1, outcomes.count { it.accepted })
        assertEquals(19, outcomes.count { it.rejection == Rejection.NO_SESSION })
        val row = rows().single()
        assertEquals(DbStatus.SKIPPED, row.status)
    }

    @Test
    fun missingLabelRowIsStoredWithNullLabel() = runTest {
        val repo = newRepository(newDataStore(newScope()))
        repo.start(LabelChoice.Chosen(99L))
        repo.skip()
        val row = rows().single()
        assertNull(row.labelId)
    }

    @Test
    fun existingLabelIsKept() = runTest {
        val id = db.labelDao().insert(LabelEntity(uuid = "l", name = "Deep", createdAt = 1L))
        val repo = newRepository(newDataStore(newScope()))
        repo.start(LabelChoice.Chosen(id))
        repo.skip()
        assertEquals(id, rows().single().labelId)
    }

    @Test
    fun labelVanishingBeforeInsertRetriesWithNullLabel() = runTest {
        val id = db.labelDao().insert(LabelEntity(uuid = "l", name = "Deep", createdAt = 1L))
        val real = db.sessionDao()
        val failing = object : SessionDao by real {
            var thrown = false
            override suspend fun insertIgnore(session: SessionEntity): Long {
                if (!thrown && session.labelId != null) {
                    thrown = true
                    throw SQLiteConstraintException("FOREIGN KEY constraint failed")
                }
                return real.insertIgnore(session)
            }
        }
        val repo = newRepository(newDataStore(newScope()), sessionDao = failing)
        repo.start(LabelChoice.Chosen(id))
        assertTrue(repo.skip().accepted)
        val row = rows().single()
        assertNull(row.labelId)
    }

    private suspend fun label(name: String, archived: Boolean = false): Long =
        db.labelDao().insert(LabelEntity(uuid = name, name = name, archived = archived, createdAt = 1L))

    @Test
    fun chosenStartPersistsLastUsedLabel() = runTest {
        val id = label("Deep")
        val repo = newRepository(newDataStore(newScope()))
        repo.start(LabelChoice.Chosen(id))
        assertEquals(id, settingsRepository.settings.first().lastUsedLabelId)
    }

    @Test
    fun defaultStartUsesPersistedLastUsedLabel() = runTest {
        val id = label("Deep")
        settingsRepository.setLastUsedLabelId(id)
        val repo = newRepository(newDataStore(newScope()))
        assertEquals(id, repo.start().state.session!!.labelId)
    }

    @Test
    fun noneStartRecordsNoLabelAndKeepsLastUsedLabel() = runTest {
        val id = label("Deep")
        settingsRepository.setLastUsedLabelId(id)
        val repo = newRepository(newDataStore(newScope()))
        val outcome = repo.start(LabelChoice.None)
        assertNull(outcome.state.session!!.labelId)
        assertEquals(id, settingsRepository.settings.first().lastUsedLabelId)
        repo.skip()
        assertNull(rows().single().labelId)
    }

    @Test
    fun archivedLastUsedLabelFallsBackToNoLabel() = runTest {
        val id = label("Old", archived = true)
        settingsRepository.setLastUsedLabelId(id)
        val repo = newRepository(newDataStore(newScope()))
        assertNull(repo.defaultLabelId.first())
        assertNull(repo.start().state.session!!.labelId)
    }

    @Test
    fun deletedLastUsedLabelFallsBackToNoLabel() = runTest {
        settingsRepository.setLastUsedLabelId(404L)
        val repo = newRepository(newDataStore(newScope()))
        assertNull(repo.defaultLabelId.first())
        assertNull(repo.start().state.session!!.labelId)
    }

    @Test
    fun defaultLabelIdFlowEmitsActiveLastUsedLabel() = runTest {
        val id = label("Deep")
        settingsRepository.setLastUsedLabelId(id)
        val repo = newRepository(newDataStore(newScope()))
        assertEquals(id, repo.defaultLabelId.first())
    }

    @Test
    fun legacyStoredLastLabelIsUsedWhenSettingUnset() = runTest {
        val id = label("Deep")
        val store = newDataStore(newScope())
        TimerStateStore(store).save(TimerState(lastLabelId = id))
        val repo = newRepository(store)
        assertEquals(id, repo.defaultLabelId.first())
        assertEquals(id, repo.start().state.session!!.labelId)
    }

    @Test
    fun autoStartAfterBreakUsesDefaultLabelAndDropsArchivedOne() = runTest {
        val id = label("Deep")
        settingsRepository.setAutoStartEnabled(true)
        val repo = newRepository(newDataStore(newScope()))
        repo.start(LabelChoice.Chosen(id))
        clock.advanceBy(repo.state.first().session!!.plannedMs)
        repo.complete(serviceAlive = true) // work done, short break auto-starts
        clock.advanceBy(repo.state.first().session!!.plannedMs)
        val next = repo.complete(serviceAlive = true) // break done, work auto-starts
        assertEquals(id, next.state.session!!.labelId)

        db.labelDao().update(db.labelDao().getById(id)!!.copy(archived = true))
        clock.advanceBy(repo.state.first().session!!.plannedMs)
        repo.complete(serviceAlive = true)
        clock.advanceBy(repo.state.first().session!!.plannedMs)
        val after = repo.complete(serviceAlive = true)
        assertNull(after.state.session!!.labelId)
    }

    @Test
    fun rejectedStartDoesNotChangeLastUsedLabel() = runTest {
        val a = label("A")
        val b = label("B")
        val repo = newRepository(newDataStore(newScope()))
        repo.start(LabelChoice.Chosen(a))
        assertEquals(Rejection.NOT_IDLE, repo.start(LabelChoice.Chosen(b)).rejection)
        assertEquals(a, settingsRepository.settings.first().lastUsedLabelId)
    }

    @Test
    fun breakStartIgnoresChosenLabelAndKeepsLastUsedLabel() = runTest {
        val a = label("A")
        val b = label("B")
        val repo = newRepository(newDataStore(newScope()))
        repo.start(LabelChoice.Chosen(a))
        clock.advanceBy(repo.state.first().session!!.plannedMs)
        repo.complete(serviceAlive = false) // work done, the short break is next but not started
        val outcome = repo.start(LabelChoice.Chosen(b))
        assertTrue(outcome.accepted)
        assertEquals(Phase.SHORT_BREAK, outcome.state.session!!.phase)
        assertNull(outcome.state.session.labelId)
        assertEquals(a, settingsRepository.settings.first().lastUsedLabelId)
    }

    @Test
    fun rejectedCommandWritesNothing() = runTest {
        val repo = newRepository(newDataStore(newScope()))
        val outcome = repo.pause()
        assertEquals(Rejection.NO_SESSION, outcome.rejection)
        assertEquals(TimerState(), repo.state.first())
        assertTrue(rows().isEmpty())
    }

    @Test
    fun startUsesSettingsSnapshot() = runTest {
        settingsRepository.setWorkMinutes(50)
        val repo = newRepository(newDataStore(newScope()))
        val outcome = repo.start()
        assertEquals(3_000_000L, outcome.state.session!!.plannedMs)
        assertEquals(TimerSettings(workMs = 3_000_000L), outcome.state.session!!.settings)
        repo.skip()
        val row = rows().single()
        assertEquals(3_000_000L, row.plannedMs)
        assertEquals(Phase.WORK.name, row.phase.name)
        assertEquals(SessionStatus.SKIPPED.name, row.status.name)
    }

    @Test
    fun ioErrorOnStateReadFailsCommandAndKeepsPersistedSession() = runTest {
        val real = newDataStore(newScope())
        val seed = newRepository(real)
        seed.start()
        val before = seed.state.first()
        assertTrue(before.session != null)

        for (act in listOf<suspend (TimerRepository) -> Unit>({ it.restore() }, { it.start() })) {
            val flaky = FailOnceDataStore(real)
            val repo = newRepository(flaky)
            assertThrows(IOException::class.java) { runBlocking { act(repo) } }
            assertEquals(before, TimerStateStore(real).read())
            assertTrue(rows().isEmpty())
        }
    }

    /** Throws [IOException] on the first collection of [data], then delegates. */
    private class FailOnceDataStore(private val delegate: DataStore<Preferences>) : DataStore<Preferences> {
        private val failed = java.util.concurrent.atomic.AtomicBoolean(false)
        override val data: Flow<Preferences> = flow {
            if (failed.compareAndSet(false, true)) throw IOException("transient")
            emitAll(delegate.data)
        }

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            delegate.updateData(transform)
    }

    @Test
    fun rebaseWallClockPersistsCorrectedWallEnd() = runTest {
        val scopeA = newScope()
        val repoA = newRepository(newDataStore(scopeA))
        repoA.start()
        clock.advanceBy(5 * 60_000L)
        clock.jumpWallBy(3_600_000L)
        val outcome = repoA.rebaseWallClock()
        assertTrue(outcome.accepted)
        val expectedWallEnd = clock.wall + 20 * 60_000L
        val returned = (outcome.state.session!!.run as RunState.Running).deadline
        assertEquals(expectedWallEnd, returned.wallEndMs)
        scopeA.coroutineContext[Job]!!.cancelAndJoin()

        val repoB = newRepository(newDataStore(newScope()))
        val stored = repoB.state.first()
        assertEquals(outcome.state, stored)
        assertEquals(expectedWallEnd, (stored.session!!.run as RunState.Running).deadline.wallEndMs)
        assertTrue(rows().isEmpty())
    }

    @Test
    fun rebaseWallClockWhenPausedPersistsUnchangedState() = runTest {
        val repo = newRepository(newDataStore(newScope()))
        repo.start()
        clock.advanceBy(5 * 60_000L)
        val paused = repo.pause().state
        clock.jumpWallBy(-3_600_000L)
        val outcome = repo.rebaseWallClock()
        assertTrue(outcome.accepted)
        assertEquals(paused, outcome.state)
        assertEquals(paused, repo.state.first())
    }
}
