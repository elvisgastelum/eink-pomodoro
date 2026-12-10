package com.elvisgastelum.einkpomodoro.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.semantics
import androidx.glance.semantics.testTag
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.di.appContainer
import com.elvisgastelum.einkpomodoro.service.TimerServiceIntents

private val Black = ColorProvider(Color.Black)
private val White = ColorProvider(Color.White)
private val BorderWidth = 2.dp
private val ButtonSize = 48.dp
private val ButtonWidth = 96.dp

/**
 * The home-screen timer widget: a black and white status line with a primary button (start, pause
 * or resume) and a skip button. It always renders from the stored state, so a new widget, a reboot
 * or an `APPWIDGET_UPDATE` shows the right thing without any broadcast.
 */
class TimerWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = context.appContainer
        val initial = WidgetFactory.stateReader(container)()
        provideContent { TimerWidgetFromStore(container, initial) }
    }
}

/** Renders [initial], then follows the store: updateAll on a live session never re-runs provideGlance. */
@Composable
internal fun TimerWidgetFromStore(container: AppContainer, initial: WidgetUiState) {
    val flow = remember { WidgetFactory.stateFlow(container) }
    val state by flow.collectAsState(initial)
    TimerWidgetContent(state)
}

@Composable
internal fun TimerWidgetContent(state: WidgetUiState) {
    val context = LocalContext.current
    val (primaryLabel, primaryIntent) = when (state) {
        is WidgetUiState.Idle -> R.string.widget_action_start to TimerServiceIntents.start(context)
        is WidgetUiState.Running -> R.string.widget_action_pause to TimerServiceIntents.pause(context)
        is WidgetUiState.Paused -> R.string.widget_action_resume to TimerServiceIntents.resume(context)
    }
    // A black box padded by 2 dp around a white one draws a 2 dp black border.
    Box(modifier = GlanceModifier.fillMaxSize().background(Black).padding(BorderWidth)) {
        Column(
            modifier = GlanceModifier.fillMaxSize().background(White).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = statusText(context, state),
                modifier = GlanceModifier.semantics { testTag = "widget_status" },
                style = TextStyle(color = Black, fontSize = 16.sp, fontWeight = FontWeight.Bold),
            )
            Row(
                modifier = GlanceModifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WidgetButton(
                    label = context.getString(primaryLabel),
                    tag = "widget_primary",
                    modifier = GlanceModifier.clickable(actionStartService(primaryIntent, isForegroundService = true)),
                )
                if (state !is WidgetUiState.Idle) {
                    Box(modifier = GlanceModifier.width(8.dp)) {}
                    WidgetButton(
                        label = context.getString(R.string.widget_action_skip),
                        tag = "widget_skip",
                        modifier = GlanceModifier.clickable(
                            actionStartService(TimerServiceIntents.skip(context), isForegroundService = true),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetButton(label: String, tag: String, modifier: GlanceModifier) {
    Box(
        modifier = modifier
            .semantics { testTag = tag }
            .width(ButtonWidth)
            .height(ButtonSize)
            .background(Black)
            .padding(BorderWidth),
    ) {
        Box(
            modifier = GlanceModifier.fillMaxSize().background(White),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = TextStyle(color = Black, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            )
        }
    }
}
