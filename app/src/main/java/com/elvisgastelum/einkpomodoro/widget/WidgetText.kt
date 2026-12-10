package com.elvisgastelum.einkpomodoro.widget

import android.content.Context
import android.text.format.DateFormat
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import java.util.Date
import kotlin.math.ceil

/** The localized status line of the widget for [state]. */
fun statusText(context: Context, state: WidgetUiState): String = when (state) {
    is WidgetUiState.Running -> context.getString(
        R.string.widget_status_running,
        phaseName(context, state.phase),
        DateFormat.getTimeFormat(context).format(Date(state.endsAtWallMs)),
    )
    is WidgetUiState.Paused -> context.getString(
        R.string.widget_status_paused,
        ceil(state.remainingMs / 60_000.0).toInt(),
    )
    is WidgetUiState.Idle -> context.getString(R.string.widget_status_idle, phaseName(context, state.nextPhase))
}

private fun phaseName(context: Context, phase: Phase): String = context.getString(
    when (phase) {
        Phase.WORK -> R.string.notification_phase_work
        Phase.SHORT_BREAK -> R.string.notification_phase_short_break
        Phase.LONG_BREAK -> R.string.notification_phase_long_break
    },
)
