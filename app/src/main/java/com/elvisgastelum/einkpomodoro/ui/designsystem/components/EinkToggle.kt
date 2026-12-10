package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/**
 * Labeled switch with a 48 dp minimum touch target. The whole row toggles; the square indicator is
 * filled when checked. The label wraps and is never clipped. Focus is drawn by [einkBorder].
 * When disabled, text turns gray and the outline is dotted ([EinkColors.disabled]).
 */
@Composable
fun EinkToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val stateText = stringResource(
        if (checked) R.string.designsystem_toggle_on else R.string.designsystem_toggle_off,
    )
    Row(
        modifier = modifier
            .defaultMinSize(minWidth = EinkSize.minTouchTarget, minHeight = EinkSize.minTouchTarget)
            .background(EinkTheme.colors.background)
            .einkBorder(interactionSource, enabled = enabled)
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics { stateDescription = stateText }
            .padding(horizontal = EinkSpacing.lg, vertical = EinkSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = label,
            modifier = Modifier.weight(1f),
            style = EinkTheme.typography.body.copy(
                color = EinkTheme.colors.contentFor(enabled),
            ),
        )
        Box(
            modifier = Modifier
                .padding(start = EinkSpacing.sm)
                .size(EinkSize.icon)
                .background(
                    if (checked) {
                        EinkTheme.colors.contentFor(enabled)
                    } else {
                        EinkTheme.colors.background
                    },
                )
                .border(EinkBorder.thin, EinkTheme.colors.borderFor(enabled)),
        )
    }
}
