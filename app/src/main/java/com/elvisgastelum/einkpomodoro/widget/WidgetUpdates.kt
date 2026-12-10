package com.elvisgastelum.einkpomodoro.widget

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.glance.appwidget.updateAll

/** How the widget is refreshed after a timer state change. */
internal object WidgetUpdates {

    /** Re-renders every placed widget; replaced in tests. */
    @VisibleForTesting
    @Volatile
    var updater: suspend (Context) -> Unit = { TimerWidget().updateAll(it) }
}
