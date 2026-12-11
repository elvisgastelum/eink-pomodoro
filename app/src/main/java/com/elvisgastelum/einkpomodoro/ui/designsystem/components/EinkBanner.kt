package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/**
 * Full-width bordered message banner (for example the notifications-denied notice). The message
 * wraps and is announced politely when it changes. An end-aligned [EinkButtonStyle.Plain]
 * [EinkButton] is shown only when both [actionLabel] and [onAction] are set. No shading, no motion.
 */
@Composable
fun EinkBanner(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = EinkTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .border(EinkBorder.thin, colors.border)
            .padding(EinkSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(EinkSpacing.sm),
    ) {
        BasicText(
            text = message,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = EinkTheme.typography.body.copy(color = colors.content),
        )
        if (actionLabel != null && onAction != null) {
            EinkButton(
                text = actionLabel,
                onClick = onAction,
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}
