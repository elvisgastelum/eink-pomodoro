package com.elvisgastelum.einkpomodoro.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * Intents that drive [TimerService]. Send each one with [Context.startForegroundService], or wrap
 * it with [pendingIntent] for notifications and widgets.
 *
 * Every start, even a rejected command or one that ends with the service stopping, calls
 * `startForeground` before the service stops, so any of these may be started as a foreground service.
 */
object TimerServiceIntents {

    /** Starts the next phase from idle. Optional [EXTRA_LABEL_ID]; without it work uses the last-used label. */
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

    /**
     * [ACTION_START] intent; [labelId] null uses the last-used label. A labeled start carries an
     * intent identifier per label, so its pending intent never replaces another label's or the
     * label-less one.
     */
    fun start(context: Context, labelId: Long? = null): Intent =
        intent(context, ACTION_START).also {
            if (labelId != null) it.putExtra(EXTRA_LABEL_ID, labelId).setIdentifier("label:$labelId")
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
            if (intent.hasExtra(EXTRA_LABEL_ID)) intent.getLongExtra(EXTRA_LABEL_ID, 0L) else null,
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
