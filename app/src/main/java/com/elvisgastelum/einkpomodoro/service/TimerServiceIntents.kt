package com.elvisgastelum.einkpomodoro.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice

/**
 * Intents that drive [TimerService]. Send each one with [Context.startForegroundService], or wrap
 * it with [pendingIntent] for notifications and widgets.
 *
 * Every start, even a rejected command or one that ends with the service stopping, calls
 * `startForeground` before the service stops, so any of these may be started as a foreground service.
 */
object TimerServiceIntents {

    /** Starts the next phase from idle. Optional [EXTRA_LABEL_ID] or [EXTRA_NO_LABEL]; without either work uses the default (last-used) label. */
    const val ACTION_START = "com.elvisgastelum.einkpomodoro.action.TIMER_START"

    /** Pauses the running session; the service stops and keeps the paused notification. */
    const val ACTION_PAUSE = "com.elvisgastelum.einkpomodoro.action.TIMER_PAUSE"

    /** Resumes the paused session and restarts the service in the foreground. */
    const val ACTION_RESUME = "com.elvisgastelum.einkpomodoro.action.TIMER_RESUME"

    /** Skips the session, recording it as skipped; the service stops. */
    const val ACTION_SKIP = "com.elvisgastelum.einkpomodoro.action.TIMER_SKIP"

    /** Resets the session, recording it as reset; the UI confirms before sending it. The service stops. */
    const val ACTION_RESET = "com.elvisgastelum.einkpomodoro.action.TIMER_RESET"

    /**
     * Applies no command: re-arms or cancels the alarm, re-posts the notification and broadcasts a
     * [TimerEvent.SYNC] state change from the stored state. Send it after changing the stored state
     * from outside the service (for example after `TimerRepository.restore()` or `rebaseWallClock()`).
     */
    const val ACTION_SYNC = "com.elvisgastelum.einkpomodoro.action.TIMER_SYNC"

    /** Long: the label id for [ACTION_START]; work only. */
    const val EXTRA_LABEL_ID = "com.elvisgastelum.einkpomodoro.extra.LABEL_ID"

    /** Boolean: true for an explicit "no label" [ACTION_START]; work only. */
    const val EXTRA_NO_LABEL = "com.elvisgastelum.einkpomodoro.extra.NO_LABEL"

    /**
     * [ACTION_START] intent. [LabelChoice.Default] carries no extras and uses the default label;
     * [LabelChoice.None] carries [EXTRA_NO_LABEL]; [LabelChoice.Chosen] carries [EXTRA_LABEL_ID]. Each
     * explicit choice has its own intent identifier, so its pending intent never replaces another's.
     */
    fun start(context: Context, label: LabelChoice = LabelChoice.Default): Intent =
        intent(context, ACTION_START).also {
            when (label) {
                is LabelChoice.Chosen -> it.putExtra(EXTRA_LABEL_ID, label.labelId).setIdentifier("label:${label.labelId}")
                LabelChoice.None -> it.putExtra(EXTRA_NO_LABEL, true).setIdentifier("label:none")
                LabelChoice.Default -> Unit
            }
        }

    /** [ACTION_PAUSE] intent. */
    fun pause(context: Context): Intent = intent(context, ACTION_PAUSE)

    /** [ACTION_RESUME] intent. */
    fun resume(context: Context): Intent = intent(context, ACTION_RESUME)

    /** [ACTION_SKIP] intent. */
    fun skip(context: Context): Intent = intent(context, ACTION_SKIP)

    /** [ACTION_RESET] intent. */
    fun reset(context: Context): Intent = intent(context, ACTION_RESET)

    /** [ACTION_SYNC] intent. */
    fun sync(context: Context): Intent = intent(context, ACTION_SYNC)

    /**
     * Wraps [intent] (one of the intents above) with [PendingIntent.getForegroundService]. Each
     * action has its own request code, and each labeled start its own identifier, so the pending
     * intents never replace each other.
     */
    fun pendingIntent(context: Context, intent: Intent): PendingIntent =
        PendingIntent.getForegroundService(
            context,
            requestCode(intent.action),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Maps a received intent to its action; null for a null intent or an unknown action. */
    internal fun actionOf(intent: Intent?): TimerAction? = when (intent?.action) {
        ACTION_START -> TimerAction.Start(
            when {
                intent.hasExtra(EXTRA_LABEL_ID) -> LabelChoice.Chosen(intent.getLongExtra(EXTRA_LABEL_ID, 0L))
                intent.getBooleanExtra(EXTRA_NO_LABEL, false) -> LabelChoice.None
                else -> LabelChoice.Default
            },
        )
        ACTION_PAUSE -> TimerAction.Pause
        ACTION_RESUME -> TimerAction.Resume
        ACTION_SKIP -> TimerAction.Skip
        ACTION_RESET -> TimerAction.Reset
        ACTION_SYNC -> TimerAction.Sync
        else -> null
    }

    /** Opens the app's launcher activity; null when the app has none. */
    internal fun openAppPendingIntent(context: Context): PendingIntent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

    private fun intent(context: Context, action: String): Intent =
        Intent(context, TimerService::class.java).setAction(action)

    private fun requestCode(action: String?): Int = when (action) {
        ACTION_START -> 1
        ACTION_PAUSE -> 2
        ACTION_RESUME -> 3
        ACTION_SKIP -> 4
        ACTION_RESET -> 5
        ACTION_SYNC -> 6
        else -> 0
    }
}
