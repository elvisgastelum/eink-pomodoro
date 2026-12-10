package com.elvisgastelum.einkpomodoro.rearm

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
import com.elvisgastelum.einkpomodoro.data.db.SessionDao
import com.elvisgastelum.einkpomodoro.data.db.SessionEntity
import com.elvisgastelum.einkpomodoro.data.settings.SettingsRepository
import com.elvisgastelum.einkpomodoro.data.timer.TimerRepository
import com.elvisgastelum.einkpomodoro.data.timer.TimerStateStore
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.PomodoroStateMachine
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.domain.timer.ZoneProvider
import com.elvisgastelum.einkpomodoro.service.TimerAction
import com.elvisgastelum.einkpomodoro.service.TimerAlarmReceiver
import com.elvisgastelum.einkpomodoro.service.TimerAlarmScheduler
import com.elvisgastelum.einkpomodoro.service.TimerBroadcaster
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import com.elvisgastelum.einkpomodoro.service.TimerEngine
import com.elvisgastelum.einkpomodoro.service.TimerEngines
import com.elvisgastelum.einkpomodoro.service.TimerService
import com.elvisgastelum.einkpomodoro.service.TimerServiceIntents
import com.elvisgastelum.einkpomodoro.service.TimerTransition
import java.io.File
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

/**
 * Builds a real [TimerEngine] and [TimerRearmer] over a temp-file DataStore, an in-memory Room
 * database and a [FakeClock], and installs them as [TimerEngines.override] and
 * [TimerRearmers.override] so [RearmReceiver] uses them. Call [close] in `@After`.
 *
 * The receiver works in coroutines, so assertions on it must go through [awaitUntil].
 */
class RearmTestFixture(tmpDir: File) {

    val app: Application = ApplicationProvider.getApplicationContext()
    val clock = FakeClock()

    private val db = PomodoroDatabase.createInMemory(app)
    private val scopes = mutableListOf<CoroutineScope>()
    private val uuidCounter = AtomicInteger()

    val sessionDao: SessionDao = db.sessionDao()

    val settings = SettingsRepository(newDataStore(tmpDir, "settings"))

    val repository = TimerRepository(
        stateStore = TimerStateStore(newDataStore(tmpDir, "timer_state")),
        sessionDao = sessionDao,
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
        TimerRearmers.override = TimerRearmer(engine, repository)
    }

    private fun newDataStore(dir: File, name: String): DataStore<Preferences> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        return PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(dir, "$name.preferences_pb") })
    }

    fun close() {
        TimerEngines.override = null
        TimerRearmers.override = null
        db.close()
        scopes.forEach { it.coroutineContext[Job]?.cancel() }
    }

    /** Runs [action] on the engine and waits for it. */
    fun execute(action: TimerAction): TimerTransition = runBlocking { engine.execute(action) }

    fun setAutoStart(enabled: Boolean) = runBlocking { settings.setAutoStartEnabled(enabled) }

    /** Delivers [action] to a new [RearmReceiver], as the system does. */
    fun receive(action: String) = RearmReceiver().onReceive(app, Intent(action))

    /** The stored timer state. */
    fun storedState(): TimerState = runBlocking { repository.state.first() }

    /** The stored session, which must exist. */
    fun storedSession(): ActiveSession = storedState().session!!

    /** Wall-clock end of the running [session]. */
    fun wallEndOf(session: ActiveSession): Long = (session.run as RunState.Running).deadline.wallEndMs

    /** Every recorded session row. */
    fun rows(): List<SessionEntity> = runBlocking { sessionDao.getInRange(0, Long.MAX_VALUE) }

    private fun alarmManagerShadow(): ShadowAlarmManager =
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

    /** Cancels every armed alarm, so a test can show that the receiver re-arms it. */
    fun clearAlarms() = alarmScheduler.cancel()

    fun assertNoAlarm() = assertTrue("armed alarms: ${alarms()}", alarms().isEmpty())

    /** The timer broadcasts sent so far, in order. */
    fun broadcasts(): List<Intent> = shadowOf(app).broadcastIntents.filter {
        it.action == TimerBroadcasts.ACTION_TIMER_STATE_CHANGED || it.action == TimerBroadcasts.ACTION_SESSION_ENDED
    }

    fun stateChanged(): List<Intent> = broadcasts().filter { it.action == TimerBroadcasts.ACTION_TIMER_STATE_CHANGED }

    fun sessionEnded(): List<Intent> = broadcasts().filter { it.action == TimerBroadcasts.ACTION_SESSION_ENDED }

    fun clearBroadcasts() = shadowOf(app).clearBroadcastIntents()

    /** Drains and returns the services started since the last call, in order. */
    fun startedServices(): List<Intent> {
        val shadow = shadowOf(app)
        val started = mutableListOf<Intent>()
        while (true) started += shadow.nextStartedService ?: break
        return started
    }

    /**
     * Waits for the service start that the receiver triggers, settles once to catch any further start, then
     * asserts exactly one start of [TimerService] with [TimerServiceIntents.ACTION_SYNC].
     */
    fun awaitSingleSyncStart() {
        val started = mutableListOf<Intent>()
        awaitUntil(message = "the timer service to start") {
            started += startedServices()
            started.isNotEmpty()
        }
        settle()
        started += startedServices()
        assertEquals("started services: $started", 1, started.size)
        val intent = started.single()
        assertEquals(TimerService::class.java.name, intent.component?.className)
        assertEquals(TimerServiceIntents.ACTION_SYNC, intent.action)
    }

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

    /** Waits for the Restore's state-changed broadcast, which every handled action sends. */
    fun awaitRestored() = awaitUntil(message = "the restore broadcast") { stateChanged().isNotEmpty() }

    /** Lets pending coroutine work run for [ms]; used to prove that nothing happens. */
    fun settle(ms: Long = 300) {
        val end = System.nanoTime() + ms * 1_000_000
        while (System.nanoTime() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }
}
