package com.elvisgastelum.einkpomodoro.service

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.telephony.TelephonyManager
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.notification.NotificationChannels
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimerServiceTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var h: TimerServiceTestHarness
    private val controllers = mutableListOf<ServiceController<TimerService>>()

    private val notificationManager: NotificationManager
        get() = h.app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Before
    fun setUp() {
        h = TimerServiceTestHarness(tmp.root)
    }

    @After
    fun tearDown() {
        controllers.forEach { runCatching { it.destroy() } }
        h.close()
    }

    private fun startService(intent: Intent, startId: Int = 1): ServiceController<TimerService> {
        val controller = Robolectric.buildService(TimerService::class.java, intent)
        controllers += controller
        return controller.create().startCommand(0, startId)
    }

    private fun postedNotification(): Notification? =
        notificationManager.activeNotifications.firstOrNull { it.id == TimerService.NOTIFICATION_ID }?.notification

    private fun awaitRunningAndForeground(controller: ServiceController<TimerService>) {
        h.awaitUntil(message = "running state, alarm and foreground notification") {
            (h.storedState().session?.run is RunState.Running) &&
                h.alarms().isNotEmpty() &&
                shadowOf(controller.get()).lastForegroundNotification != null
        }
    }

    @Test
    fun startIntentStartsForegroundAndRunsTheSession() {
        val controller = startService(TimerServiceIntents.start(h.app))
        awaitRunningAndForeground(controller)

        val service = controller.get()
        val shadow = shadowOf(service)
        assertEquals(TimerService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        assertEquals(NotificationChannels.ONGOING_ID, shadow.lastForegroundNotification.channelId)
        assertFalse(shadow.isStoppedBySelf)
        val session = h.storedSession()
        assertEquals(Phase.WORK, session.phase)
        h.assertAlarmArmedAt(h.wallEndOf(session))
        assertTrue(h.engine.isServiceAlive)
    }

    @Test
    fun pauseOnRunningServiceStopsItAndKeepsThePausedNotification() {
        val controller = startService(TimerServiceIntents.start(h.app))
        awaitRunningAndForeground(controller)
        val planned = h.storedSession().plannedMs
        h.clock.advanceBy(60_000L)

        controller.withIntent(TimerServiceIntents.pause(h.app)).startCommand(0, 2)
        h.awaitUntil(message = "service to stop itself after pause") { shadowOf(controller.get()).isStoppedBySelf }

        val shadow = shadowOf(controller.get())
        assertTrue(shadow.isForegroundStopped)
        assertFalse("paused notification must be kept", shadow.notificationShouldRemoved)
        assertFalse("paused notification is detached from the service", shadow.isLastForegroundNotificationAttached)
        assertNotNull(postedNotification())
        val paused = h.storedSession().run as RunState.Paused
        assertEquals(planned - 60_000L, paused.remainingMs)
        h.assertNoAlarm()
    }

    @Test
    fun resumeOnNewServiceInstanceGoesForegroundAgain() {
        h.execute(TimerAction.Start())
        h.clock.advanceBy(60_000L)
        val remaining = (h.execute(TimerAction.Pause).after.session!!.run as RunState.Paused).remainingMs
        h.clock.advanceBy(30_000L)

        val controller = startService(TimerServiceIntents.resume(h.app))
        awaitRunningAndForeground(controller)

        val shadow = shadowOf(controller.get())
        assertEquals(TimerService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        assertEquals(NotificationChannels.ONGOING_ID, shadow.lastForegroundNotification.channelId)
        assertFalse(shadow.isStoppedBySelf)
        val session = h.storedSession()
        assertEquals(h.clock.wall + remaining, h.wallEndOf(session))
        h.assertAlarmArmedAt(h.clock.wall + remaining)
    }

    @Test
    fun rejectedCommandOnIdleTimerStillStartsForegroundThenStopsAndRemovesNotification() {
        val controller = startService(TimerServiceIntents.pause(h.app))
        h.awaitUntil(message = "service to stop itself") { shadowOf(controller.get()).isStoppedBySelf }

        val shadow = shadowOf(controller.get())
        assertEquals(TimerService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        assertTrue(shadow.isForegroundStopped)
        assertTrue("notification must be removed", shadow.notificationShouldRemoved)
        assertNull(postedNotification())
        assertNull(h.storedState().session)
        h.assertNoAlarm()
        assertTrue(h.broadcasts().isEmpty())
    }

    @Test
    fun runningNotificationButtonsAreForegroundServicePauseAndSkip() {
        val controller = startService(TimerServiceIntents.start(h.app))
        awaitRunningAndForeground(controller)

        val notification = postedNotification()!!
        assertEquals(
            listOf(TimerServiceIntents.ACTION_PAUSE, TimerServiceIntents.ACTION_SKIP),
            notification.actions.map { actionOf(it) },
        )
        notification.actions.forEach { assertTargetsTimerService(it) }
    }

    @Test
    fun pausedNotificationButtonsAreForegroundServiceResumeAndSkip() {
        val controller = startService(TimerServiceIntents.start(h.app))
        awaitRunningAndForeground(controller)
        controller.withIntent(TimerServiceIntents.pause(h.app)).startCommand(0, 2)
        h.awaitUntil(message = "service to stop itself after pause") { shadowOf(controller.get()).isStoppedBySelf }

        val notification = postedNotification()!!
        assertEquals(NotificationChannels.ONGOING_ID, notification.channelId)
        assertEquals(
            listOf(TimerServiceIntents.ACTION_RESUME, TimerServiceIntents.ACTION_SKIP),
            notification.actions.map { actionOf(it) },
        )
        notification.actions.forEach { assertTargetsTimerService(it) }
    }

    private fun actionOf(action: Notification.Action): String? = shadowOf(action.actionIntent).savedIntent.action

    private fun assertTargetsTimerService(action: Notification.Action) {
        val shadow = shadowOf(action.actionIntent)
        assertTrue("button must start a foreground service", shadow.isForegroundService)
        assertEquals(TimerService::class.java.name, shadow.savedIntent.component?.className)
    }

    @Test
    fun rejectedStartWhileRunningDoesNotPostANewForegroundNotification() {
        val controller = startService(TimerServiceIntents.start(h.app))
        awaitRunningAndForeground(controller)
        val shadow = shadowOf(controller.get())
        val first = shadow.lastForegroundNotification
        h.clearBroadcasts()
        val session = h.storedSession()

        controller.withIntent(TimerServiceIntents.start(h.app)).startCommand(0, 2)
        h.awaitQueuedCommands()
        h.settle()

        assertSame(first, shadow.lastForegroundNotification)
        assertFalse(shadow.isStoppedBySelf)
        assertEquals(session, h.storedSession())
        assertTrue(h.broadcasts().isEmpty())
        h.assertAlarmArmedAt(h.wallEndOf(session))
    }

    @Test
    fun audioAndCallBroadcastsNeitherStopNorPauseTheTimer() {
        val controller = startService(TimerServiceIntents.start(h.app))
        awaitRunningAndForeground(controller)
        val session = h.storedSession()
        h.clearBroadcasts()

        h.app.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        h.app.sendBroadcast(
            Intent(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
                .putExtra(TelephonyManager.EXTRA_STATE, TelephonyManager.EXTRA_STATE_RINGING),
        )
        h.settle()

        assertFalse(shadowOf(controller.get()).isStoppedBySelf)
        assertFalse(shadowOf(controller.get()).isForegroundStopped)
        assertEquals(session, h.storedSession())
        assertTrue(h.storedSession().run is RunState.Running)
        assertTrue(h.broadcasts().isEmpty())
        h.assertAlarmArmedAt(h.wallEndOf(session))
    }

    @Test
    fun alarmWhileServiceAliveCompletesAndAutoStartsTheNextPhase() {
        h.setAutoStart(true)
        val controller = startService(TimerServiceIntents.start(h.app))
        awaitRunningAndForeground(controller)
        val shadow = shadowOf(controller.get())
        val firstNotification = shadow.lastForegroundNotification
        val work = h.storedSession()
        h.clock.advanceBy(work.plannedMs)
        h.clearBroadcasts()

        h.deliverAlarm()
        h.awaitUntil(message = "next phase running and re-posted foreground notification") {
            h.storedState().session?.phase == Phase.SHORT_BREAK &&
                shadow.lastForegroundNotification !== firstNotification
        }

        val next = h.storedSession()
        assertTrue(next.run is RunState.Running)
        assertNotSame(firstNotification, shadow.lastForegroundNotification)
        assertEquals(TimerService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        assertFalse(shadow.isStoppedBySelf)
        h.assertAlarmArmedAt(h.wallEndOf(next))
        val ended = h.sessionEnded().single()
        assertEquals("COMPLETED", ended.getStringExtra(TimerBroadcasts.EXTRA_STATUS))
        assertEquals(work.uuid, ended.getStringExtra(TimerBroadcasts.EXTRA_SESSION_UUID))
        assertTrue(ended.getBooleanExtra(TimerBroadcasts.EXTRA_COMPLETED, false))
        assertTrue(ended.getBooleanExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, false))
    }

    @Test
    fun alarmWithNoServiceAliveCompletesToIdleWithoutAutoStart() {
        h.setAutoStart(true)
        val work = h.execute(TimerAction.Start()).after.session!!
        h.clock.advanceBy(work.plannedMs)
        h.clearBroadcasts()
        assertFalse(h.engine.isServiceAlive)

        h.deliverAlarm()
        h.awaitUntil(message = "session completed, alarm cancelled and state broadcast") {
            h.storedState().session == null && h.stateChanged().isNotEmpty() && h.alarms().isEmpty()
        }

        val state = h.storedState()
        assertEquals(Phase.SHORT_BREAK, state.nextPhase)
        h.assertNoAlarm()
        val ended = h.sessionEnded().single()
        assertEquals("COMPLETED", ended.getStringExtra(TimerBroadcasts.EXTRA_STATUS))
        assertTrue(ended.getBooleanExtra(TimerBroadcasts.EXTRA_COMPLETED, false))
        assertFalse(ended.getBooleanExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, true))
        assertEquals("IDLE", h.stateChanged().single().getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
    }

    private fun assertServiceLeftAndNotificationRemoved(controller: ServiceController<TimerService>) {
        val shadow = shadowOf(controller.get())
        assertTrue(shadow.isStoppedBySelf)
        assertTrue(shadow.isForegroundStopped)
        assertTrue("notification must be removed", shadow.notificationShouldRemoved)
        assertNull(postedNotification())
        assertFalse(h.engine.isServiceAlive)
    }

    @Test
    fun alarmWhileServiceAliveWithAutoStartOffStopsTheServiceAndGoesIdle() {
        h.setAutoStart(false)
        val controller = startService(TimerServiceIntents.start(h.app))
        awaitRunningAndForeground(controller)
        val work = h.storedSession()
        h.clock.advanceBy(work.plannedMs)
        h.clearBroadcasts()

        h.deliverAlarm()
        h.awaitUntil(message = "service to stop itself after the end") {
            shadowOf(controller.get()).isStoppedBySelf && h.stateChanged().isNotEmpty()
        }

        assertServiceLeftAndNotificationRemoved(controller)
        val state = h.storedState()
        assertNull(state.session)
        assertEquals(Phase.SHORT_BREAK, state.nextPhase)
        h.assertNoAlarm()
        val ended = h.sessionEnded().single()
        assertEquals("COMPLETED", ended.getStringExtra(TimerBroadcasts.EXTRA_STATUS))
        assertEquals(work.uuid, ended.getStringExtra(TimerBroadcasts.EXTRA_SESSION_UUID))
        assertTrue(ended.getBooleanExtra(TimerBroadcasts.EXTRA_COMPLETED, false))
        assertFalse(ended.getBooleanExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, true))
        assertEquals("IDLE", h.stateChanged().single().getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
    }

    private fun assertRunningServiceEndsWith(command: Intent, status: String, event: String) {
        val controller = startService(TimerServiceIntents.start(h.app))
        awaitRunningAndForeground(controller)
        val work = h.storedSession()
        h.clearBroadcasts()

        controller.withIntent(command).startCommand(0, 2)
        h.awaitUntil(message = "service to stop itself after $event") {
            shadowOf(controller.get()).isStoppedBySelf && h.stateChanged().isNotEmpty()
        }

        assertServiceLeftAndNotificationRemoved(controller)
        assertNull(h.storedState().session)
        h.assertNoAlarm()
        val ended = h.sessionEnded().single()
        assertEquals(status, ended.getStringExtra(TimerBroadcasts.EXTRA_STATUS))
        assertEquals(work.uuid, ended.getStringExtra(TimerBroadcasts.EXTRA_SESSION_UUID))
        assertFalse(ended.getBooleanExtra(TimerBroadcasts.EXTRA_COMPLETED, true))
        assertFalse(ended.getBooleanExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, true))
        val changed = h.stateChanged().single()
        assertEquals(event, changed.getStringExtra(TimerBroadcasts.EXTRA_EVENT))
        assertEquals("IDLE", changed.getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
    }

    @Test
    fun skipOnRunningServiceStopsItAndRecordsSkipped() =
        assertRunningServiceEndsWith(TimerServiceIntents.skip(h.app), "SKIPPED", "SKIP")

    @Test
    fun resetOnRunningServiceStopsItAndRecordsReset() =
        assertRunningServiceEndsWith(TimerServiceIntents.reset(h.app), "RESET", "RESET")

    @Test
    fun failingEngineStillStartsForegroundThenStopsAndRemovesNotification() {
        TimerEngines.override = h.newBrokenEngine()

        val controller = startService(TimerServiceIntents.start(h.app))
        h.awaitUntil(message = "service to stop itself after the failure") {
            shadowOf(controller.get()).isStoppedBySelf
        }

        val shadow = shadowOf(controller.get())
        assertEquals(TimerService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        assertServiceLeftAndNotificationRemoved(controller)
        h.assertNoAlarm()
        assertTrue(h.broadcasts().isEmpty())
    }

    @Test
    fun rebasedAlarmOnLiveServiceRepostsTheNotificationAndRearms() {
        val controller = startService(TimerServiceIntents.start(h.app))
        awaitRunningAndForeground(controller)
        val shadow = shadowOf(controller.get())
        val firstNotification = shadow.lastForegroundNotification
        val work = h.storedSession()
        val remaining = (work.run as RunState.Running).deadline.remaining(h.clock)
        h.clock.jumpWallBy(10 * 60_000L)
        h.clearBroadcasts()

        h.deliverAlarm()
        h.awaitUntil(message = "re-posted notification and state broadcast") {
            shadow.lastForegroundNotification !== firstNotification && h.stateChanged().isNotEmpty()
        }

        assertNotSame(firstNotification, shadow.lastForegroundNotification)
        assertEquals(TimerService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        assertFalse(shadow.isStoppedBySelf)
        assertTrue(h.engine.isServiceAlive)
        val stored = h.storedSession()
        assertEquals(work.uuid, stored.uuid)
        val rebasedEnd = h.clock.wall + remaining
        assertEquals(rebasedEnd, h.wallEndOf(stored))
        h.assertAlarmArmedAt(rebasedEnd)
        assertTrue(h.sessionEnded().isEmpty())
        assertEquals("SYNC", h.stateChanged().single().getStringExtra(TimerBroadcasts.EXTRA_EVENT))
    }

    /** Starts a service the way the system does after process death: a null intent. */
    private fun restartWithNullIntent(startId: Int = 1): Pair<ServiceController<TimerService>, Int> {
        val controller = Robolectric.buildService(TimerService::class.java)
        controllers += controller
        controller.create()
        val result = controller.get().onStartCommand(null, 0, startId)
        return controller to result
    }

    private fun simulateProcessDeath() {
        h.clearAlarms()
        h.clearBroadcasts()
        assertFalse(h.engine.isServiceAlive)
    }

    @Test
    fun onStartCommandReturnsStickyForNullAndNormalIntents() {
        val (_, nullResult) = restartWithNullIntent()
        assertEquals(Service.START_STICKY, nullResult)
        h.awaitQueuedCommands()

        val controller = Robolectric.buildService(TimerService::class.java).also { controllers += it }
        controller.create()
        val normal = controller.get().onStartCommand(TimerServiceIntents.pause(h.app), 0, 2)
        assertEquals(Service.START_STICKY, normal)
        h.awaitQueuedCommands()
    }

    @Test
    fun restartWithNullIntentKeepsRunningSessionRearmsAlarmAndGoesForeground() {
        val work = h.execute(TimerAction.Start()).after.session!!
        h.clock.advanceBy(60_000L)
        simulateProcessDeath()

        val (controller, _) = restartWithNullIntent()
        h.awaitUntil(message = "foreground notification and state broadcast") {
            shadowOf(controller.get()).lastForegroundNotification != null && h.stateChanged().isNotEmpty()
        }
        h.awaitQueuedCommands()

        val shadow = shadowOf(controller.get())
        assertEquals(TimerService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        assertEquals(NotificationChannels.ONGOING_ID, shadow.lastForegroundNotification.channelId)
        assertFalse(shadow.isStoppedBySelf)
        assertEquals(work, h.storedSession())
        assertTrue(h.storedSession().run is RunState.Running)
        h.assertAlarmArmedAt(h.wallEndOf(work))
        assertTrue(h.sessionEnded().isEmpty())
        assertEquals("SYNC", h.stateChanged().single().getStringExtra(TimerBroadcasts.EXTRA_EVENT))
    }

    @Test
    fun restartWithNullIntentAfterExpiredSessionInUnknownBootRecordsMissedAndStops() {
        val work = h.execute(TimerAction.Start()).after.session!!
        h.clock.advanceBy(work.plannedMs + 1_000L)
        h.clock.boots = Clock.UNKNOWN_BOOT_COUNT
        simulateProcessDeath()

        val (controller, _) = restartWithNullIntent()
        h.awaitUntil(message = "service to stop itself after the missed session") {
            shadowOf(controller.get()).isStoppedBySelf && h.stateChanged().isNotEmpty()
        }

        val shadow = shadowOf(controller.get())
        assertEquals(TimerService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        assertServiceLeftAndNotificationRemoved(controller)
        assertNull(h.storedState().session)
        h.assertNoAlarm()
        val ended = h.sessionEnded().single()
        assertEquals("MISSED", ended.getStringExtra(TimerBroadcasts.EXTRA_STATUS))
        assertEquals(work.uuid, ended.getStringExtra(TimerBroadcasts.EXTRA_SESSION_UUID))
        assertFalse(ended.getBooleanExtra(TimerBroadcasts.EXTRA_COMPLETED, true))
        assertFalse(ended.getBooleanExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, true))
        assertEquals(
            listOf(TimerBroadcasts.ACTION_SESSION_ENDED, TimerBroadcasts.ACTION_TIMER_STATE_CHANGED),
            h.broadcasts().map { it.action },
        )
        val changed = h.stateChanged().single()
        assertEquals("END", changed.getStringExtra(TimerBroadcasts.EXTRA_EVENT))
        assertEquals("IDLE", changed.getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
    }

    @Test
    fun restartWithNullIntentAfterExpiredSessionInSameBootRecordsCompletedWithoutAutoStart() {
        h.setAutoStart(true)
        val work = h.execute(TimerAction.Start()).after.session!!
        h.clock.advanceBy(work.plannedMs + 1_000L)
        simulateProcessDeath()

        val (controller, _) = restartWithNullIntent()
        h.awaitUntil(message = "service to stop itself after the completed session") {
            shadowOf(controller.get()).isStoppedBySelf && h.stateChanged().isNotEmpty()
        }

        assertServiceLeftAndNotificationRemoved(controller)
        val state = h.storedState()
        assertNull(state.session)
        assertEquals(Phase.SHORT_BREAK, state.nextPhase)
        h.assertNoAlarm()
        val ended = h.sessionEnded().single()
        assertEquals("COMPLETED", ended.getStringExtra(TimerBroadcasts.EXTRA_STATUS))
        assertEquals(work.uuid, ended.getStringExtra(TimerBroadcasts.EXTRA_SESSION_UUID))
        assertTrue(ended.getBooleanExtra(TimerBroadcasts.EXTRA_COMPLETED, false))
        assertFalse(ended.getBooleanExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, true))
        val changed = h.stateChanged().single()
        assertEquals("END", changed.getStringExtra(TimerBroadcasts.EXTRA_EVENT))
        assertEquals("IDLE", changed.getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
    }

    @Test
    fun restartWithNullIntentKeepsPausedSessionPostsPausedNotificationAndStops() {
        h.execute(TimerAction.Start())
        h.clock.advanceBy(60_000L)
        val paused = h.execute(TimerAction.Pause).after.session!!
        h.clock.advanceBy(10 * 60_000L)
        simulateProcessDeath()

        val (controller, _) = restartWithNullIntent()
        h.awaitUntil(message = "service to stop itself with the paused notification") {
            shadowOf(controller.get()).isStoppedBySelf && h.stateChanged().isNotEmpty()
        }

        val shadow = shadowOf(controller.get())
        assertTrue(shadow.isForegroundStopped)
        assertFalse("paused notification must be kept", shadow.notificationShouldRemoved)
        assertFalse("paused notification is detached from the service", shadow.isLastForegroundNotificationAttached)
        assertNotNull(postedNotification())
        assertEquals(paused, h.storedSession())
        assertTrue(h.storedSession().run is RunState.Paused)
        h.assertNoAlarm()
        assertTrue(h.sessionEnded().isEmpty())
        val changed = h.stateChanged().single()
        assertEquals("SYNC", changed.getStringExtra(TimerBroadcasts.EXTRA_EVENT))
        assertEquals("PAUSED", changed.getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
    }
}
