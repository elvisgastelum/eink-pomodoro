package com.elvisgastelum.einkpomodoro.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButton
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/** Test tag of the title node of every placeholder screen. */
internal const val SCREEN_TITLE_TAG = "screen_title"

/** A titled column with one button per action; the body of every placeholder screen. */
@Composable
internal fun PlaceholderScreen(title: String, actions: List<Pair<String, () -> Unit>>) {
    Column(modifier = Modifier.padding(EinkSpacing.lg)) {
        BasicText(
            text = title,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
            style = EinkTheme.typography.headline.copy(color = EinkTheme.colors.content),
        )
        actions.forEach { (text, onClick) ->
            EinkButton(text = text, onClick = onClick, modifier = Modifier.padding(top = EinkSpacing.md))
        }
    }
}
