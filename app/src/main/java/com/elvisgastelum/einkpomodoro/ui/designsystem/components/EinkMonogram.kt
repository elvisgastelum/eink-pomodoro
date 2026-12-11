package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

/**
 * Two-letter monogram for [label], following the rule used by the inkOS launcher.
 *
 * The label is split on whitespace and each word is reduced to its letters and digits; words that
 * end up empty are dropped.
 * - No word: an empty string.
 * - One word: its first character uppercased and its second lowercased, when present.
 * - Two or more words: the uppercased first character of each of the first two words.
 *
 * Examples: "Asana" -> "As", "CALENDAR" -> "Ca", "x" -> "X", "#focus" -> "Fo",
 * "Deep work" -> "DW", "deep   work session" -> "DW", "25 min" -> "2M", "📚 Reading" -> "Re".
 */
fun monogramLetters(label: String): String {
    val words = label.split(Regex("\\s+"))
        .map { word -> word.filter { it.isLetterOrDigit() } }
        .filter { it.isNotEmpty() }
    return when {
        words.isEmpty() -> ""
        words.size == 1 -> {
            val word = words[0]
            val first = word[0].uppercaseChar().toString()
            if (word.length > 1) first + word[1].lowercaseChar() else first
        }
        else -> "${words[0][0].uppercaseChar()}${words[1][0].uppercaseChar()}"
    }
}

/**
 * Circled monogram: a round outline holding the two [letters] of [label], as in the inkOS
 * launcher ("As" for Asana, "Ca" for Calendar). The circle is [EinkSize.monogram] wide and grows
 * with the letters at large font scales so they are never clipped or covered by the focus ring.
 *
 * Without [onClick] the monogram is decorative and hidden from screen readers: put the visible
 * label text next to it. With [onClick] it is a button with at least [EinkSize.minTouchTarget] of
 * touch area, announced as [label], and focus draws the thick [einkBorder] ring around the circle.
 * When [enabled] is false the letters turn gray, the outline is dotted and clicks are ignored.
 *
 * A decorative monogram inside a larger clickable, such as a list row, takes that clickable's
 * [interactionSource], so its ring turns thick while the row is focused.
 *
 * Example:
 * ```
 * Row(verticalAlignment = Alignment.CenterVertically) {
 *     EinkMonogram(label = "Asana", onClick = { open("Asana") })
 *     BasicText("Asana")
 * }
 * ```
 */
@Composable
fun EinkMonogram(
    label: String,
    modifier: Modifier = Modifier,
    letters: String = monogramLetters(label),
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    if (onClick == null) {
        MonogramCircle(
            letters = letters,
            enabled = enabled,
            interactionSource = source,
            modifier = modifier.clearAndSetSemantics {},
        )
    } else {
        Box(
            modifier = modifier
                .defaultMinSize(
                    minWidth = EinkSize.minTouchTarget,
                    minHeight = EinkSize.minTouchTarget,
                )
                .clickable(
                    interactionSource = source,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = label
                },
            contentAlignment = Alignment.Center,
        ) {
            MonogramCircle(
                letters = letters,
                enabled = enabled,
                interactionSource = source,
            )
        }
    }
}

/**
 * Diameter in pixels of the monogram circle for a text box of [textWidth] x [textHeight].
 *
 * It is at least [minDiameter] and wide enough that the corners of the text box stay inside the
 * focus ring of [ring] pixels drawn along the circle edge, so the ring never paints over letters.
 */
internal fun monogramDiameterPx(textWidth: Int, textHeight: Int, minDiameter: Int, ring: Int): Int =
    max(minDiameter, ceil(hypot(textWidth.toDouble(), textHeight.toDouble())).toInt() + 2 * ring)

@Composable
private fun MonogramCircle(
    letters: String,
    enabled: Boolean,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
) {
    val colors = EinkTheme.colors
    Layout(
        content = {
            BasicText(
                text = letters,
                style = EinkTheme.typography.monogram.copy(
                    color = colors.contentFor(enabled),
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        },
        modifier = modifier
            .background(colors.background, CircleShape)
            .einkBorder(interactionSource, CircleShape, enabled),
    ) { measurables, constraints ->
        val text = measurables.single().measure(Constraints())
        val side = monogramDiameterPx(
            textWidth = text.width,
            textHeight = text.height,
            minDiameter = EinkSize.monogram.roundToPx(),
            ring = EinkBorder.thick.roundToPx(),
        )
        val width = constraints.constrainWidth(side)
        val height = constraints.constrainHeight(side)
        layout(width, height) {
            text.place((width - text.width) / 2, (height - text.height) / 2)
        }
    }
}
