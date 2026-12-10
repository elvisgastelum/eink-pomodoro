package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkMonogram
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.einkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.monogramLetters
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/**
 * Two-letter monograms for [labels], unique within the list (compared case-insensitively) and in
 * the same order.
 *
 * Each label starts with [monogramLetters]. When an earlier label already took those letters, the
 * label's uppercased first letter is paired with the first later letter of the label (lowercase,
 * letters only, scanned in order) that makes the pair unique. If no letter does, the plain
 * [monogramLetters] are kept.
 */
internal fun uniqueMonograms(labels: List<String>): List<String> {
    val taken = mutableSetOf<String>()
    return labels.map { label ->
        val plain = monogramLetters(label)
        var pick = plain
        if (plain.lowercase() in taken) {
            val letters = label.filter { it.isLetter() }
            if (letters.isNotEmpty()) {
                val first = letters[0].uppercaseChar()
                val alternative = letters.drop(1)
                    .map { "$first${it.lowercaseChar()}" }
                    .firstOrNull { it.lowercase() !in taken }
                if (alternative != null) pick = alternative
            }
        }
        taken += pick.lowercase()
        pick
    }
}

/**
 * One home menu row: a decorative monogram of [letters] and [text], with one click target over the
 * whole row (a button of at least [EinkSize.minTouchTarget] height). The monogram has no click of
 * its own, so the row consumes every tap on it and the double-tap host ignores them.
 */
@Composable
internal fun HomeMenuRow(
    text: String,
    letters: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = EinkSize.minTouchTarget)
            .einkBorder(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = EinkSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EinkSpacing.md),
    ) {
        EinkMonogram(label = text, letters = letters)
        BasicText(
            text = text,
            modifier = Modifier.weight(1f),
            style = EinkTheme.typography.listItem.copy(color = EinkTheme.colors.content),
        )
    }
}
