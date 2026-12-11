package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/** Test tag of the letter rail; the rail exists only while [EinkPagedLayout] shows it. */
const val EINK_LETTER_RAIL_TAG = "eink_letter_rail"

/** Width of the letter rail, just inside the page rail: one 48 dp touch target. */
internal val EinkLetterRailWidth: Dp = EinkSize.minTouchTarget

/**
 * Fewest letters that must fit the height for the letter rail to show, unless there are fewer
 * letters than that. Three leave room for the letters before and after the current page plus one.
 */
internal const val EINK_LETTER_RAIL_MIN_LETTERS = 3

/**
 * One letter of the letter rail of [EinkPagedLayout]. The rail shows [text] (one letter, say "A")
 * and screen readers say [contentDescription] instead. A tap shows, instantly, the page holding
 * the row keyed [row] in the section keyed [section]: usually the first row starting with [text].
 */
@Immutable
data class EinkLetterRailEntry(
    val text: String,
    val contentDescription: String,
    val section: Any,
    val row: Any,
)

/**
 * Vertical letter rail of [EinkPagedLayout], just inside its page rail: one 48 dp button per entry
 * of [letters], showing its letter in the button type. Tapping one calls [onLetterSelected] with its
 * index in [letters]. Focus is drawn as a thick circle border; there is no ripple and no animation.
 */
@Composable
internal fun EinkLetterRail(
    letters: List<EinkLetterRailEntry>,
    onLetterSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.testTag(EINK_LETTER_RAIL_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEachIndexed { index, letter ->
            // Keyed by its row, so focus stays with the letter when the window of letters shifts.
            key(letter.section, letter.row) {
                EinkLetterButton(letter = letter, onClick = { onLetterSelected(index) })
            }
        }
    }
}

@Composable
private fun EinkLetterButton(letter: EinkLetterRailEntry, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val colors = EinkTheme.colors
    Box(
        modifier = Modifier
            .size(EinkSize.minTouchTarget)
            .then(
                if (focused) Modifier.border(EinkBorder.thick, colors.border, CircleShape) else Modifier,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            // The visible letter alone is too terse for a screen reader; the description replaces it.
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = letter.contentDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = letter.text,
            style = EinkTheme.typography.button.copy(color = colors.content, textAlign = TextAlign.Center),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
        )
    }
}

/**
 * Which letters fit on the letter rail, as indices into [letterPages], the page of each letter in
 * order (pages never decrease). All letters when they fit in [maxLetters]; otherwise [maxLetters]
 * of them, kept in order: first the last letter before [currentPage] and the first letter after it,
 * so tapping the rail's ends reaches every letter, then the letters on the current page, then
 * letters further out on both sides.
 */
internal fun letterWindow(letterPages: IntArray, currentPage: Int, maxLetters: Int): List<Int> {
    val count = letterPages.size
    val room = maxLetters.coerceAtLeast(0)
    if (count <= room) return List(count) { it }
    val firstOnPage = letterPages.indexOfFirst { it >= currentPage }.let { if (it < 0) count else it }
    val firstAfter = letterPages.indexOfFirst { it > currentPage }.let { if (it < 0) count else it }
    val lastBefore = firstOnPage - 1
    val chosen = BooleanArray(count)
    var taken = 0
    fun take(index: Int) {
        if (index in 0 until count && !chosen[index] && taken < room) {
            chosen[index] = true
            taken++
        }
    }
    take(firstAfter)
    take(lastBefore)
    for (index in firstOnPage until firstAfter) take(index)
    var step = 1
    while (taken < room) {
        take(firstAfter + step)
        take(lastBefore - step)
        step++
    }
    return (0 until count).filter { chosen[it] }
}
