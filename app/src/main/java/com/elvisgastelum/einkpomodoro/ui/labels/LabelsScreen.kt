package com.elvisgastelum.einkpomodoro.ui.labels

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.navigation.PlaceholderScreen
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes

/**
 * Placeholder for the labels screen (route [Routes.LABELS]). Later tickets replace the body and
 * keep this signature and route.
 */
@Composable
fun LabelsScreen(container: AppContainer, navigate: (route: String) -> Unit) {
    PlaceholderScreen(
        title = stringResource(R.string.nav_title_labels),
        actions = listOf(stringResource(R.string.nav_back_to_timer) to { navigate(Routes.TIMER) }),
    )
}
