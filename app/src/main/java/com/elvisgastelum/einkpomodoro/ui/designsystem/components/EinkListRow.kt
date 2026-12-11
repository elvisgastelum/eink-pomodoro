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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/** How an [EinkListRow] looks. */
enum class EinkListRowStyle {
    /**
     * The default boxed row: the [einkBorder] outline, thin at rest, thick on focus and dotted gray
     * when disabled.
     */
    Outlined,

    /**
     * An action row with no outline, at rest or disabled. A clickable plain row ends with a › so it
     * still reads as tappable, and keyboard focus draws the thick ring of a plain [EinkButton].
     */
    Plain,
}

/**
 * Full-width row with a title, optional supporting text and an optional [trailing] slot. Clickable
 * when [onClick] is set (and [enabled]); otherwise it is a static row whose texts are read
 * together. Text wraps and is never clipped. [style] picks an [EinkListRowStyle.Outlined] box (the
 * default) or an [EinkListRowStyle.Plain] action row; focus is always visible.
 * When disabled, text turns gray ([EinkColors.disabled]) and an outlined row's outline is dotted.
 * Content passed in the [trailing] slot is not recolored; it must handle [enabled] itself. It takes
 * the place of a plain row's ›.
 */
@Composable
fun EinkListRow(
    title: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    style: EinkListRowStyle = EinkListRowStyle.Outlined,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val surface = when (style) {
        EinkListRowStyle.Outlined -> Modifier
            .background(EinkTheme.colors.background)
            .einkBorder(interactionSource, enabled = enabled)
        EinkListRowStyle.Plain ->
            Modifier.einkButtonSurface(EinkButtonStyle.Plain, interactionSource, enabled)
    }
    val base = modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = EinkSize.minTouchTarget)
        .then(surface)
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
    val end = trailing ?: if (style == EinkListRowStyle.Plain && onClick != null) {
        { ActionMarker(enabled) }
    } else {
        null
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
        if (end != null) {
            end()
        }
    }
}

/** The › at the end of a clickable plain row. Decorative: hidden from assistive tech. */
@Composable
private fun ActionMarker(enabled: Boolean) {
    BasicText(
        text = "›",
        modifier = Modifier
            .padding(start = EinkSpacing.md)
            .clearAndSetSemantics {},
        style = EinkTheme.typography.title.copy(color = EinkTheme.colors.contentFor(enabled)),
    )
}
