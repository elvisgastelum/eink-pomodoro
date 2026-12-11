package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/**
 * Bordered text button with a 48 dp minimum touch target. The label wraps and is never clipped,
 * so it stays readable at large font scales. Focus is drawn by [einkBorder].
 * When disabled, text turns gray and the outline is dotted ([EinkColors.disabled]).
 */
@Composable
fun EinkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = EinkSize.minTouchTarget, minHeight = EinkSize.minTouchTarget)
            .background(EinkTheme.colors.background)
            .einkBorder(interactionSource, enabled = enabled)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = EinkSpacing.lg, vertical = EinkSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = EinkTheme.typography.button.copy(
                color = EinkTheme.colors.contentFor(enabled),
                textAlign = TextAlign.Center,
            ),
        )
    }
}
