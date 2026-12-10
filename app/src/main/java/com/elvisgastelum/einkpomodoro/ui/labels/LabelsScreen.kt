package com.elvisgastelum.einkpomodoro.ui.labels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes

/** Labels screen (route [Routes.LABELS]): create, rename, archive and restore labels. */
@Composable
fun LabelsScreen(container: AppContainer, navigate: (route: String) -> Unit) {
    LabelsContent(repository = remember(container) { labelRepository(container) }, navigate = navigate)
}
