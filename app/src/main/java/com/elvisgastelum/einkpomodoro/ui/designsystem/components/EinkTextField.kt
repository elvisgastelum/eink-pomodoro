package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/**
 * Single-line text field used to create and rename labels. The [label] sits above the field and
 * [errorMessage], when not null, below it; both wrap and are never clipped. The caller supplies the
 * full error string. The field is at least 48 dp tall and its focus is drawn by [einkBorder].
 *
 * The cursor does not blink: [EinkTheme] turns off the Foundation cursor blink, and this component
 * adds no animation. [modifier] applies to the outer column; the editable node carries the label as
 * its content description and the error text as its error semantics.
 *
 * The editable field node is the single accessible node: it carries the label and the error for
 * accessibility, so the visible label and error texts clear their own semantics and TalkBack does
 * not read them a second time. The value is single line and scrolls horizontally when it is longer
 * than the field.
 * When disabled, text turns gray and the outline is dotted ([EinkColors.disabled]).
 */
@Composable
fun EinkTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
    enabled: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val colors = EinkTheme.colors
    Column(modifier = modifier) {
        BasicText(
            text = label,
            modifier = Modifier
                .clearAndSetSemantics {}
                .padding(bottom = EinkSpacing.xs),
            style = EinkTheme.typography.caption.copy(color = colors.contentFor(enabled)),
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = EinkSize.minTouchTarget)
                .background(colors.background)
                .einkBorder(interactionSource, enabled = enabled)
                .semantics {
                    contentDescription = label
                    if (errorMessage != null) error(errorMessage)
                },
            enabled = enabled,
            textStyle = EinkTheme.typography.body.copy(color = colors.contentFor(enabled)),
            keyboardOptions = KeyboardOptions(imeAction = imeAction),
            keyboardActions = if (onImeAction != null) {
                KeyboardActions(onAny = { onImeAction() })
            } else {
                KeyboardActions.Default
            },
            singleLine = true,
            interactionSource = interactionSource,
            cursorBrush = SolidColor(colors.contentFor(enabled)),
            decorationBox = { innerTextField ->
                Column(
                    modifier = Modifier.padding(
                        horizontal = EinkSpacing.lg,
                        vertical = EinkSpacing.sm,
                    ),
                ) {
                    innerTextField()
                }
            },
        )
        if (errorMessage != null) {
            BasicText(
                text = errorMessage,
                modifier = Modifier
                    .clearAndSetSemantics {}
                    .padding(top = EinkSpacing.xs),
                style = EinkTheme.typography.caption.copy(color = colors.contentFor(enabled)),
            )
        }
    }
}
