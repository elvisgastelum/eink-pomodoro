package com.elvisgastelum.einkpomodoro.notification

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import java.util.Date
import kotlin.math.ceil

/**
 * Builds the ongoing timer notification.
 *
 * The notification is event-only: no chronometer and no timers tick it. The caller rebuilds and
 * re-posts it only on state events (start, pause, resume, skip). Running shows the end time, so it
 * stays correct without updates; Paused shows the minutes left.
 *
 * @param context any context; its application context is kept.
 * @param smallIcon status bar icon.
 */
class OngoingNotificationBuilder(
    context: Context,
    @DrawableRes private val smallIcon: Int = android.R.drawable.ic_lock_idle_alarm,
) {

    private val context: Context = context.applicationContext ?: context

    /** Builds the notification for [state], wiring its buttons from [actions]. */
    fun build(
        state: OngoingNotificationState,
        actions: OngoingNotificationActions,
        contentIntent: PendingIntent? = null,
    ): Notification {
        val text = when (state) {
            is OngoingNotificationState.Running -> context.getString(
                R.string.notification_until,
                DateFormat.getTimeFormat(context).format(Date(state.endsAtWallMs)),
            )
            is OngoingNotificationState.Paused -> context.getString(
                R.string.notification_paused,
                minutesUp(state.remainingMs),
            )
        }
        val toggle = when (state) {
            is OngoingNotificationState.Running ->
                action(R.string.notification_action_pause, actions.pause)
            is OngoingNotificationState.Paused ->
                action(R.string.notification_action_resume, actions.resume)
        }
        return Notification.Builder(context, NotificationChannels.ONGOING_ID)
            .setSmallIcon(smallIcon)
            .setContentTitle(context.getString(phaseName(state.phase)))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setUsesChronometer(false)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)
            .addAction(toggle)
            .addAction(action(R.string.notification_action_skip, actions.skip))
            .build()
    }

    private fun action(titleRes: Int, intent: PendingIntent): Notification.Action =
        Notification.Action.Builder(null as Icon?, context.getString(titleRes), intent).build()

    private fun phaseName(phase: Phase): Int = when (phase) {
        Phase.WORK -> R.string.notification_phase_work
        Phase.SHORT_BREAK -> R.string.notification_phase_short_break
        Phase.LONG_BREAK -> R.string.notification_phase_long_break
    }

    private fun minutesUp(remainingMs: Long): Int =
        ceil(remainingMs.coerceAtLeast(0L) / 60_000.0).toInt()
}
