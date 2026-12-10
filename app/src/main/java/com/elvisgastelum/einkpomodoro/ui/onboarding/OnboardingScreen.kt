package com.elvisgastelum.einkpomodoro.ui.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.navigation.PlaceholderScreen
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import java.io.IOException
import kotlinx.coroutines.launch

/**
 * Placeholder for the onboarding screen (route [Routes.ONBOARDING]). Later tickets replace the
 * body and keep this signature and route.
 */
@Composable
fun OnboardingScreen(container: AppContainer, navigate: (route: String) -> Unit) {
    val scope = rememberCoroutineScope()
    val getStarted: () -> Unit = {
        scope.launch {
            try {
                container.settingsRepository.setOnboardingDone(true)
            } catch (e: IOException) {
                // The user still reaches the timer; onboarding shows again next launch.
            }
            navigate(Routes.TIMER)
        }
    }
    PlaceholderScreen(
        title = stringResource(R.string.nav_title_onboarding),
        actions = listOf(stringResource(R.string.nav_onboarding_get_started) to getStarted),
    )
}
