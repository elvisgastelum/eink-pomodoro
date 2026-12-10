package com.elvisgastelum.einkpomodoro.ui.stats

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.navigation.PlaceholderScreen
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes

/**
 * Placeholder for the stats screen (route [Routes.STATS]). Later tickets replace the body and
 * keep this signature and route.
 */
@Composable
fun StatsScreen(container: AppContainer, navigate: (route: String) -> Unit) {
    PlaceholderScreen(
        title = stringResource(R.string.nav_title_stats),
        actions = listOf(stringResource(R.string.nav_back_to_timer) to { navigate(Routes.TIMER) }),
    )
}
