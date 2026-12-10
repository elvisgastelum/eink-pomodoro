package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/** One option of an [EinkChoiceGroup]. */
@Immutable
data class EinkChoice<out T>(val value: T, val label: String)

/**
 * Single-choice group with a variable number of options. Each option is a full-width row with a
 * 48 dp minimum touch target and a circular indicator filled when selected. A "none" or "All"
 * option is just an ordinary option the caller supplies (for example with a null value). Clicking
 * the selected option still calls [onSelect]. Focus is drawn by [einkBorder]; selection is exposed
 * through the standard selected semantics.
 * When disabled, text turns gray and the outline is dotted ([EinkColors.disabled]).
 */
@Composable
fun <T> EinkChoiceGroup(
    options: List<EinkChoice<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    enabled: Boolean = true,
) {
    Column(
        modifier = modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(EinkSpacing.xs),
    ) {
        if (label != null) {
            BasicText(
                text = label,
                modifier = Modifier.semantics { heading() },
                style = EinkTheme.typography.title.copy(
                    color = EinkTheme.colors.contentFor(enabled),
                ),
            )
        }
        options.forEachIndexed { index, option ->
            key(index) {
                val interactionSource = remember { MutableInteractionSource() }
                val isSelected = option.value == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = EinkSize.minTouchTarget)
                        .background(EinkTheme.colors.background)
                        .einkBorder(interactionSource, enabled = enabled)
                        .selectable(
                            selected = isSelected,
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onSelect(option.value) },
                        )
                        .padding(horizontal = EinkSpacing.lg, vertical = EinkSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(EinkSize.icon)
                            .border(
                                EinkBorder.thin,
                                EinkTheme.colors.borderFor(enabled),
                                CircleShape,
                            )
                            .padding(EinkSpacing.xs)
                            .background(
                                if (isSelected) {
                                    EinkTheme.colors.contentFor(enabled)
                                } else {
                                    EinkTheme.colors.background
                                },
                                CircleShape,
                            ),
                    )
                    BasicText(
                        text = option.label,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = EinkSpacing.sm),
                        style = EinkTheme.typography.body.copy(
                            color = EinkTheme.colors.contentFor(enabled),
                        ),
                    )
                }
            }
        }
    }
}
