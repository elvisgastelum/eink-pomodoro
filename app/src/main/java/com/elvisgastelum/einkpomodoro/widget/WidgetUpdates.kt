package com.elvisgastelum.einkpomodoro.widget

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** How the widget is refreshed after a timer state change. */
internal object WidgetUpdates {

    /** Re-renders every placed widget; replaced in tests. */
    @VisibleForTesting
    @Volatile
    var updater: suspend (Context) -> Unit = { TimerWidget().updateAll(it) }

    /** Dispatcher the update runs on; replaced in tests. */
    @VisibleForTesting
    @Volatile
    var dispatcher: CoroutineDispatcher = Dispatchers.Default
}
