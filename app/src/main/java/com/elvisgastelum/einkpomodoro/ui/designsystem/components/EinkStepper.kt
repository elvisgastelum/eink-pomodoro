package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/**
 * Integer stepper: a wrapping [label] above a row of decrease button, current value and increase
 * button. Values are clamped to [range] (a [value] outside it is pulled in on the next step; [step]
 * must be positive and [range] must not be empty); a button is disabled once it reaches its bound.
 * The value is a polite live region so assistive tech announces changes. The buttons are plain
 * actions with no outline (see [einkButtonSurface]): keyboard focus draws the thick ring of a plain
 * [EinkButton], and each is at least the 48 dp touch target.
 * When disabled, text turns gray ([EinkColors.disabled]).
 */
@Composable
fun EinkStepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    range: IntRange = 0..Int.MAX_VALUE,
    step: Int = 1,
    enabled: Boolean = true,
    valueText: (Int) -> String = { it.toString() },
) {
    require(step > 0) { "step must be positive, was $step" }
    require(!range.isEmpty()) { "range must not be empty" }
    // Compare as Long so value +/- step can never overflow Int.
    val canDecrease = value.toLong() > range.first.toLong()
    val canIncrease = value.toLong() < range.last.toLong()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(EinkSpacing.sm)) {
        BasicText(
            text = label,
            style = EinkTheme.typography.body.copy(
                color = EinkTheme.colors.contentFor(enabled),
            ),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(EinkSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepButton(
                glyph = "−",
                description = stringResource(R.string.designsystem_stepper_decrease, label),
                enabled = enabled && canDecrease,
                onClick = {
                    val next = (value.toLong() - step)
                        .coerceIn(range.first.toLong(), range.last.toLong())
                    onValueChange(next.toInt())
                },
            )
            BasicText(
                text = valueText(value),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = EinkTheme.typography.title.copy(
                    color = EinkTheme.colors.contentFor(enabled),
                    textAlign = TextAlign.Center,
                ),
            )
            StepButton(
                glyph = "+",
                description = stringResource(R.string.designsystem_stepper_increase, label),
                enabled = enabled && canIncrease,
                onClick = {
                    val next = (value.toLong() + step)
                        .coerceIn(range.first.toLong(), range.last.toLong())
                    onValueChange(next.toInt())
                },
            )
        }
    }
}

@Composable
private fun StepButton(
    glyph: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = EinkSize.minTouchTarget, minHeight = EinkSize.minTouchTarget)
            .einkButtonSurface(EinkButtonStyle.Plain, interactionSource, enabled)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = description
            }
            .padding(horizontal = EinkSpacing.sm, vertical = EinkSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = glyph,
            style = EinkTheme.typography.title.copy(
                color = EinkTheme.colors.contentFor(enabled),
                textAlign = TextAlign.Center,
            ),
        )
    }
}
