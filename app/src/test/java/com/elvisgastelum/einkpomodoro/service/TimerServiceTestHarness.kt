package com.elvisgastelum.einkpomodoro.service

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.data.db.PomodoroDatabase
import com.elvisgastelum.einkpomodoro.data.settings.SettingsRepository
import com.elvisgastelum.einkpomodoro.data.timer.TimerRepository
import com.elvisgastelum.einkpomodoro.data.timer.TimerStateStore
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.PomodoroStateMachine
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.domain.timer.ZoneProvider
import java.io.File
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

/**
 * Builds a real [TimerEngine] over a temp-file DataStore, an in-memory Room database and a
 * [FakeClock], and installs it as [TimerEngines.override] so [TimerService] and
 * [TimerAlarmReceiver] use it. Call [close] in `@After`.
 *
 * The service and the receiver work in coroutines (repository IO on background threads, effects on
 * the main dispatcher), so assertions on them must go through [awaitUntil].
 */
class TimerServiceTestHarness(tmpDir: File) {

    val app: Application = ApplicationProvider.getApplicationContext()
    val clock = FakeClock()

    private val db = PomodoroDatabase.createInMemory(app)
    private val scopes = mutableListOf<CoroutineScope>()
    private val uuidCounter = AtomicInteger()

    val settings = SettingsRepository(newDataStore(tmpDir, "settings"))

    val repository = TimerRepository(
        stateStore = TimerStateStore(newDataStore(tmpDir, "timer_state")),
        sessionDao = db.sessionDao(),
        labelDao = db.labelDao(),
        settingsRepository = settings,
        stateMachine = PomodoroStateMachine(
            clock,
            ZoneProvider { ZoneId.of("UTC") },
            newUuid = { "uuid-${uuidCounter.incrementAndGet()}" },
        ),
    )

    val alarmScheduler = TimerAlarmScheduler(app)

    val engine = TimerEngine(repository, clock, alarmScheduler, TimerBroadcaster(app, clock))

    init {
        TimerEngines.override = engine
    }

    /**
     * An engine whose timer state store fails every read with an [IllegalStateException]; it is not
     * installed as [TimerEngines.override]. (An [java.io.IOException] would not do: the store retries
     * those forever instead of failing the read.)
     */
    fun newBrokenEngine(): TimerEngine {
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IllegalStateException("simulated store failure") }

            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                throw IllegalStateException("simulated store failure")
        }
        val brokenRepository = TimerRepository(
            stateStore = TimerStateStore(broken),
            sessionDao = db.sessionDao(),
            labelDao = db.labelDao(),
            settingsRepository = settings,
            stateMachine = PomodoroStateMachine(clock, ZoneProvider { ZoneId.of("UTC") }),
        )
        return TimerEngine(brokenRepository, clock, alarmScheduler, TimerBroadcaster(app, clock))
    }

    private fun newDataStore(dir: File, name: String): DataStore<Preferences> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        return PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(dir, "$name.preferences_pb") })
    }

    fun close() {
        TimerEngines.override = null
        db.close()
        scopes.forEach { it.coroutineContext[Job]?.cancel() }
    }

    /** Runs [action] on the engine and waits for it. */
    fun execute(action: TimerAction): TimerTransition = runBlocking { engine.execute(action) }

    /**
     * Waits until every command already queued on the engine has finished, render included, with a
     * barrier that has no side effects. It runs on a helper thread because the live service renders
     * on the main looper, which [awaitUntil] keeps idling.
     */
    fun awaitQueuedCommands() {
        val done = java.util.concurrent.atomic.AtomicBoolean(false)
        val worker = Thread { runBlocking { engine.awaitIdle() }; done.set(true) }
        worker.start()
        awaitUntil(message = "queued engine commands to finish") { done.get() }
    }

    fun setAutoStart(enabled: Boolean) = runBlocking { settings.setAutoStartEnabled(enabled) }

    /** The stored timer state. */
    fun storedState(): TimerState = runBlocking { repository.state.first() }

    /** The stored session, which must exist. */
    fun storedSession(): ActiveSession = storedState().session!!

    /** Wall-clock end of the running [session]. */
    fun wallEndOf(session: ActiveSession): Long = (session.run as RunState.Running).deadline.wallEndMs

    fun alarmManagerShadow(): ShadowAlarmManager =
        shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager)

    /** The armed alarms. */
    fun alarms(): List<ShadowAlarmManager.ScheduledAlarm> = alarmManagerShadow().scheduledAlarms

    /** Asserts exactly one alarm-clock alarm, at [wallEndMs], that broadcasts to [TimerAlarmReceiver]. */
    fun assertAlarmArmedAt(wallEndMs: Long) {
        val armed = alarms()
        assertEquals("armed alarms: $armed", 1, armed.size)
        val alarm = armed.single()
        assertNotNull("alarm must be set with setAlarmClock", alarm.alarmClockInfo)
        assertEquals(wallEndMs, alarm.triggerAtMs)
        assertEquals(wallEndMs, alarm.alarmClockInfo!!.triggerTime)
        val operation = shadowOf(alarm.operation!!)
        assertTrue("alarm operation must be a broadcast", operation.isBroadcastIntent)
        val intent = operation.savedIntent
        assertEquals(TimerAlarmReceiver::class.java.name, intent.component?.className)
        assertEquals(TimerAlarmReceiver.ACTION_ALARM, intent.action)
    }

    /** Cancels every armed alarm, so a test can show that a restart re-arms it (as after a force-stop). */
    fun clearAlarms() = alarmScheduler.cancel()

    fun assertNoAlarm() = assertTrue("armed alarms: ${alarms()}", alarms().isEmpty())

    /** Sends the armed alarm's operation, as AlarmManager does when it fires. */
    fun deliverAlarm() {
        val alarm = alarms().single()
        alarm.operation!!.send()
    }

    /** The timer broadcasts sent so far, in order. */
    fun broadcasts(): List<Intent> = shadowOf(app).broadcastIntents.filter {
        it.action == TimerBroadcasts.ACTION_TIMER_STATE_CHANGED || it.action == TimerBroadcasts.ACTION_SESSION_ENDED
    }

    fun stateChanged(): List<Intent> = broadcasts().filter { it.action == TimerBroadcasts.ACTION_TIMER_STATE_CHANGED }

    fun sessionEnded(): List<Intent> = broadcasts().filter { it.action == TimerBroadcasts.ACTION_SESSION_ENDED }

    fun clearBroadcasts() = shadowOf(app).clearBroadcastIntents()

    /** Asserts the broadcast is explicit to this app's package. */
    fun assertOwnPackage(intent: Intent) = assertEquals(app.packageName, intent.`package`)

    /** Idles the main looper until [condition] holds, else fails after [timeoutMs]. */
    fun awaitUntil(timeoutMs: Long = 5000, message: String = "condition", condition: () -> Boolean) {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            if (System.nanoTime() > deadline) throw AssertionError("Timed out after ${timeoutMs}ms waiting for $message")
            Thread.sleep(5)
        }
    }

    /** Lets pending coroutine work run for [ms]; used to prove that nothing happens. */
    fun settle(ms: Long = 300) {
        val end = System.nanoTime() + ms * 1_000_000
        while (System.nanoTime() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }
}
