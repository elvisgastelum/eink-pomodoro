package com.elvisgastelum.einkpomodoro.alerts

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPageKeyRouter
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedRailWidth
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedScaffold
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.LocalEinkPageKeyRouter
import com.elvisgastelum.einkpomodoro.ui.designsystem.layout.SafeAreaInsets
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/** Test tag of the alert's content area, inside the system bars and display cutout. */
const val ALERT_SAFE_AREA_TAG = "alert_safe_area"

/**
 * Full-screen alert shown when a session ends. It runs outside the app shell, so it pads its own
 * content by [SafeAreaInsets], as the shell does, while its background fills the whole window when
 * the system draws it edge to edge.
 *
 * Like every other screen it pages instead of scrolling: the title and the body are rows of an
 * [EinkPagedScaffold], with the page rail once they need two or more pages (a large font on a small
 * screen), and the volume keys turn the pages. Dismiss is the scaffold's footer, so it sits fixed
 * under the pages, on screen on every page. Back dismisses the same way Dismiss does.
 */
class AlertActivity : ComponentActivity() {

    /** Routes the volume keys to the alert's pages. */
    internal val pageKeyRouter = EinkPageKeyRouter()

    private var phase by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        phase = intent.getStringExtra(TimerBroadcasts.EXTRA_PHASE)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        onBackPressedDispatcher.addCallback(this) { dismiss() }
        setContent {
            CompositionLocalProvider(LocalEinkPageKeyRouter provides pageKeyRouter) {
                EinkTheme { AlertContent() }
            }
        }
    }

    @Composable
    private fun AlertContent() {
        val isFocus = phase == Phase.WORK.name
        val centered = Modifier.fillMaxWidth()
        EinkPagedScaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(EinkTheme.colors.background)
                .windowInsetsPadding(SafeAreaInsets)
                .testTag(ALERT_SAFE_AREA_TAG)
                .padding(EinkSpacing.xl),
            rowSpacing = EinkSpacing.lg,
            notices = {},
            footer = {
                row("dismiss") {
                    // The pages keep the rail's gutter on every page, so Dismiss leaves it too and
                    // centers under the text.
                    Box(
                        centered.padding(top = EinkSpacing.lg, end = EinkPagedRailWidth),
                        contentAlignment = Alignment.Center,
                    ) {
                        EinkButton(
                            text = stringResource(R.string.alert_dismiss),
                            onClick = ::dismiss,
                            style = EinkButtonStyle.Main,
                        )
                    }
                }
            },
        ) {
            section("alert") {
                row("title") {
                    BasicText(
                        text = stringResource(
                            if (isFocus) R.string.alert_title_focus else R.string.alert_title_break,
                        ),
                        modifier = centered,
                        style = EinkTheme.typography.headline.copy(
                            color = EinkTheme.colors.content,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
                row("body") {
                    BasicText(
                        text = stringResource(R.string.alert_body),
                        modifier = centered,
                        style = EinkTheme.typography.body.copy(
                            color = EinkTheme.colors.content,
                            textAlign = TextAlign.Center,
                        ),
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

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        pageKeyRouter.onKeyDown(keyCode, event) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        pageKeyRouter.onKeyUp(keyCode) || super.onKeyUp(keyCode, event)

    /** Clears the session-end notification and closes the alert; Dismiss and Back both end here. */
    private fun dismiss() {
        SessionEndNotifier(this).cancel()
        finish()
    }
}
