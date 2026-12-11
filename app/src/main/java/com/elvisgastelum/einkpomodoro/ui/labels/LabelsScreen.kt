package com.elvisgastelum.einkpomodoro.ui.labels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes

/**
 * Labels screen (route [Routes.LABELS]): create, rename, archive and restore labels.
 *
 * @param onOpenScreens opens the screens panel; it backs the title's "Go to" accessibility action.
 *   Null offers no action.
 */
@Composable
fun LabelsScreen(container: AppContainer, onOpenScreens: (() -> Unit)? = null, navigate: (route: String) -> Unit) {
    LabelsContent(
        repository = remember(container) { labelRepository(container) },
        navigate = navigate,
        onOpenScreens = onOpenScreens,
    )
}
