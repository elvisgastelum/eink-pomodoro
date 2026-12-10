package com.elvisgastelum.einkpomodoro.ui.timer

import android.content.Context
import android.content.Intent
import com.elvisgastelum.einkpomodoro.service.TimerServiceIntents

/** A command the timer screen sends to the timer service. */
internal enum class TimerCommand { Start, Pause, Resume, Skip, Reset }

/** The service intent for this command; Start uses the default label. */
internal fun TimerCommand.intent(context: Context): Intent = when (this) {
    TimerCommand.Start -> TimerServiceIntents.start(context)
    TimerCommand.Pause -> TimerServiceIntents.pause(context)
    TimerCommand.Resume -> TimerServiceIntents.resume(context)
    TimerCommand.Skip -> TimerServiceIntents.skip(context)
    TimerCommand.Reset -> TimerServiceIntents.reset(context)
}
