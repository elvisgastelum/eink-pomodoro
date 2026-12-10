package com.elvisgastelum.einkpomodoro.service

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState

/**
 * Arms the session-end alarm with [AlarmManager.setAlarmClock] at the deadline's wall end, which
 * fires [TimerAlarmReceiver] even in doze. There is one alarm; arming again replaces it.
 *
 * @param context any context; its application context is kept.
 */
class TimerAlarmScheduler(context: Context) {

    private val context: Context = context.applicationContext ?: context

    private val alarmManager: AlarmManager = this.context.getSystemService(AlarmManager::class.java)

    /** Arms the alarm at the running session's wall end, or cancels it when nothing is running. */
    fun sync(state: TimerState) {
        val run = state.session?.run
        if (run is RunState.Running) schedule(run.deadline.wallEndMs) else cancel()
    }

    /**
     * Arms the alarm at [wallEndMs], replacing any armed one. A time in the past fires at once.
     * USE_EXACT_ALARM is granted at install; should exact alarms still be refused, an inexact
     * doze-allowed alarm is armed instead so the session still ends.
     */
    // Lint only knows SCHEDULE_EXACT_ALARM; the manifest declares USE_EXACT_ALARM, which covers setAlarmClock.
    @SuppressLint("MissingPermission")
    fun schedule(wallEndMs: Long) {
        val operation = operation()
        try {
            val info = AlarmManager.AlarmClockInfo(wallEndMs, TimerServiceIntents.openAppPendingIntent(context))
            alarmManager.setAlarmClock(info, operation)
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, wallEndMs, operation)
        }
    }

    /** Cancels the alarm. */
    fun cancel() {
        alarmManager.cancel(operation())
    }

    private fun operation(): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, TimerAlarmReceiver::class.java).setAction(TimerAlarmReceiver.ACTION_ALARM),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val REQUEST_CODE = 0
    }
}
