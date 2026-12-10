package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/**
 * Full-width row with a title, optional supporting text and an optional [trailing] slot. Clickable
 * when [onClick] is set (and [enabled]); otherwise it is a static row whose texts are read
 * together. Text wraps and is never clipped. Focus is drawn by [einkBorder].
 * When disabled, text turns gray and the outline is dotted ([EinkColors.disabled]).
 * Content passed in the [trailing] slot is not recolored; it must handle [enabled] itself.
 */
@Composable
fun EinkListRow(
    title: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val base = modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = EinkSize.minTouchTarget)
        .background(EinkTheme.colors.background)
        .einkBorder(interactionSource, enabled = enabled)
    val interactive = if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        )
    } else {
        base.semantics(mergeDescendants = true) {}
    }
    Row(
        modifier = interactive.padding(horizontal = EinkSpacing.lg, vertical = EinkSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = EinkTheme.typography.body.copy(
                    color = EinkTheme.colors.contentFor(enabled),
                ),
            )
            if (supportingText != null) {
                BasicText(
                    text = supportingText,
                    style = EinkTheme.typography.caption.copy(
                        color = EinkTheme.colors.contentFor(enabled),
                    ),
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}
