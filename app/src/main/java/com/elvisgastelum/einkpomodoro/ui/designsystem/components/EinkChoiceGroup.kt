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
 * Single-choice group with a variable number of options. Each option is an [EinkChoiceOption]: a
 * full-width row with a 48 dp minimum touch target and a circular indicator filled when selected.
 * A "none" or "All" option is just an ordinary option the caller supplies (for example with a null
 * value). Clicking the selected option still calls [onSelect]. Focus is drawn by [einkBorder];
 * selection is exposed through the standard selected semantics, and the options form one
 * selectable group for accessibility services.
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
                EinkChoiceOption(
                    option = option,
                    selected = option.value == selected,
                    onSelect = onSelect,
                    enabled = enabled,
                )
            }
        }
    }
}

/**
 * One option row of a single-choice list, drawn like an [EinkChoiceGroup] option, with the radio
 * button role and the selected state. Clicking it calls [onSelect] with the option's value, even
 * when it is already selected.
 *
 * Use it on its own to page a long choice list one option per row in an [EinkPagedLayout]: put
 * `Modifier.selectableGroup()` once on that layout, so accessibility services read the rows as one
 * group of options instead of one group per row. Only the rows of a single choice list may be
 * direct selectable children of that layout; a full [EinkChoiceGroup] row is a group of its own.
 * Known limit: the group is the whole layout, so accessibility services see every row of its
 * pages, not only the options, inside that one list.
 */
@Composable
fun <T> EinkChoiceOption(
    option: EinkChoice<T>,
    selected: Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = EinkSize.minTouchTarget)
            .background(EinkTheme.colors.background)
            .einkBorder(interactionSource, enabled = enabled)
            .selectable(
                selected = selected,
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
                    if (selected) {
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
