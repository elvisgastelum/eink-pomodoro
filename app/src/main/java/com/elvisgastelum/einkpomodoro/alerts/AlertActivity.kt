package com.elvisgastelum.einkpomodoro.alerts

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButton
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButtonStyle
import com.elvisgastelum.einkpomodoro.ui.designsystem.layout.SafeAreaInsets
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/** Test tag of the alert's content area, inside the system bars and display cutout. */
const val ALERT_SAFE_AREA_TAG = "alert_safe_area"

/**
 * Full-screen alert shown when a session ends. It runs outside the app shell, so it pads its own
 * content by [SafeAreaInsets], as the shell does, while its background fills the whole window when
 * the system draws it edge to edge.
 */
class AlertActivity : ComponentActivity() {

    private var phase by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        phase = intent.getStringExtra(TimerBroadcasts.EXTRA_PHASE)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        setContent {
            EinkTheme {
                val isFocus = phase == Phase.WORK.name
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(EinkTheme.colors.background)
                        .windowInsetsPadding(SafeAreaInsets)
                        .testTag(ALERT_SAFE_AREA_TAG)
                        .padding(EinkSpacing.xl),
                    verticalArrangement = Arrangement.spacedBy(EinkSpacing.lg, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BasicText(
                        text = stringResource(
                            if (isFocus) R.string.alert_title_focus else R.string.alert_title_break,
                        ),
                        style = EinkTheme.typography.headline.copy(
                            color = EinkTheme.colors.content,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    BasicText(
                        text = stringResource(R.string.alert_body),
                        style = EinkTheme.typography.body.copy(
                            color = EinkTheme.colors.content,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    EinkButton(
                        text = stringResource(R.string.alert_dismiss),
                        onClick = ::dismiss,
                        style = EinkButtonStyle.Main,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        phase = intent.getStringExtra(TimerBroadcasts.EXTRA_PHASE)
    }

    private fun dismiss() {
        SessionEndNotifier(this).cancel()
        finish()
    }
}
