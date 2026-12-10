package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.navigation.PlaceholderScreen
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes

/**
 * Placeholder for the timer screen (route [Routes.TIMER]). Later tickets replace the body and
 * keep this signature and route.
 */
@Composable
fun TimerScreen(container: AppContainer, navigate: (route: String) -> Unit) {
    PlaceholderScreen(
        title = stringResource(R.string.nav_title_timer),
        actions = listOf(
            stringResource(R.string.nav_open_settings) to { navigate(Routes.SETTINGS) },
            stringResource(R.string.nav_open_labels) to { navigate(Routes.LABELS) },
            stringResource(R.string.nav_open_stats) to { navigate(Routes.STATS) },
        ),
    )
}
