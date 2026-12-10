package com.elvisgastelum.einkpomodoro.widget

import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/*
 * Collaborators of this package are built here from the AppContainer base pieces, because di/ is
 * final and never edited by later stories.
 */

internal object WidgetFactory {

    /**
     * Reads the stored timer state and maps it for the widget. An unreadable store renders as an
     * idle timer with default settings, so the widget never crashes on a read failure.
     */
    fun stateReader(container: AppContainer): suspend () -> WidgetUiState = {
        val state = try {
            container.timerStateStore.read()
        } catch (_: IOException) {
            TimerState()
        }
        WidgetUiState.from(state, container.clock)
    }

    /**
     * The stored timer state mapped for the widget, re-emitted on every change so a live widget
     * session stays current. An I/O failure falls back to an idle timer instead of crashing.
     */
    fun stateFlow(container: AppContainer): Flow<WidgetUiState> = container.timerStateStore.state
        .map { WidgetUiState.from(it, container.clock) }
        .catch { cause ->
            if (cause !is IOException) throw cause
            emit(WidgetUiState.from(TimerState(), container.clock))
        }
}
