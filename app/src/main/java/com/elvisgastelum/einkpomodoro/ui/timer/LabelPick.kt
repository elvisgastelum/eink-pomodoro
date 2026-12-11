package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkChoice
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkDialog
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedLayout
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.einkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/** Pick state: the user has not chosen yet, so the default label applies. */
internal const val PICK_UNSET = Long.MIN_VALUE

/** Pick state: the user chose "No label". Label ids are positive, so this never collides. */
internal const val PICK_NONE = -1L

private val PICK_LIST_MAX_HEIGHT = 320.dp

/** Share of the screen height the label list may use, leaving room for the title and buttons. */
private const val PICK_LIST_SCREEN_SHARE = 0.25f

/** Label lines a pick option may wrap to and still fit one page of the list. */
private const val PICK_OPTION_FIT_LINES = 3

/** Share of the screen height the list never grows past to fit a wrapped option. */
private const val PICK_LIST_MAX_SCREEN_SHARE = 0.4f

/** The labels and the last-used label the pick dialog works from, loaded together. */
internal data class LabelPickData(val active: List<LabelEntity>, val defaultLabelId: Long?)

/**
 * The label selected in the pick dialog, or null for "No label". [picked] is the user's own pick
 * ([PICK_UNSET] before they chose). Anything that is not in [active] (archived, deleted) falls
 * back to none.
 */
internal fun resolveSelection(picked: Long, defaultLabelId: Long?, active: List<LabelEntity>): Long? {
    val wanted = when (picked) {
        PICK_UNSET -> defaultLabelId
        PICK_NONE -> null
        else -> picked
    }
    return wanted?.takeIf { id -> active.any { it.id == id } }
}

/** The start choice for a selection: a label, or explicitly none. */
internal fun choiceFor(selected: Long?): LabelChoice =
    if (selected == null) LabelChoice.None else LabelChoice.Chosen(selected)

/** Dialog that asks which label (or none) the next work session is for. */
@Composable
internal fun LabelPickDialog(
    data: LabelPickData,
    onStart: (LabelChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    // Saved, so a pick survives recreation while the dialog is open.
    var picked by rememberSaveable { mutableLongStateOf(PICK_UNSET) }
    val selected = resolveSelection(picked, data.defaultLabelId, data.active)
    val noLabel = stringResource(R.string.timer_label_none)
    val options = remember(data.active, noLabel) {
        listOf(EinkChoice<Long?>(null, noLabel)) + data.active.map { EinkChoice<Long?>(it.id, it.name) }
    }
    // Also capped by screen height so a short screen or a large font keeps the buttons visible.
    // It is at least as tall as an option wrapped to three lines, so a large font doesn't cut a
    // label off, but never more than 40% of the screen.
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    // Text lays out the line height in proportion to the font size; with non-linear font scaling
    // that is taller than converting the sp line height on its own.
    val body = EinkTheme.typography.body
    val bodyLine = with(LocalDensity.current) { body.fontSize.toDp() } * (body.lineHeight.value / body.fontSize.value)
    val wrappedOption = bodyLine * PICK_OPTION_FIT_LINES + EinkSpacing.sm * 2
    val maxListHeight = minOf(
        PICK_LIST_MAX_HEIGHT,
        maxOf(
            screenHeight * PICK_LIST_SCREEN_SHARE,
            minOf(wrappedOption, screenHeight * PICK_LIST_MAX_SCREEN_SHARE),
        ),
    )
    EinkDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.timer_label_pick_title),
        confirmText = stringResource(R.string.timer_start),
        onConfirm = { onStart(choiceFor(selected)) },
    ) {
        // Bounded and paged, not scrollable: the dialog content does not scroll, so many labels or
        // a large font flow onto more pages instead of pushing the buttons off screen.
        EinkPagedLayout(
            modifier = Modifier
                .fillMaxWidth()
                .height(maxListHeight)
                .selectableGroup(),
            rowSpacing = EinkSpacing.xs,
        ) {
            section("labels") {
                rows(options, key = { it.value ?: "none" }) { option ->
                    PickOption(
                        option = option,
                        isSelected = option.value == selected,
                        onSelect = { picked = it ?: PICK_NONE },
                    )
                }
            }
        }
    }
}

/** One label row of the pick list: a full-width radio row with the same look as an [EinkChoiceGroup] option. */
@Composable
private fun PickOption(
    option: EinkChoice<Long?>,
    isSelected: Boolean,
    onSelect: (Long?) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = EinkSize.minTouchTarget)
            .background(EinkTheme.colors.background)
            .einkBorder(interactionSource)
            .selectable(
                selected = isSelected,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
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
                    EinkTheme.colors.border,
                    CircleShape,
                )
                .padding(EinkSpacing.xs)
                .background(
                    if (isSelected) {
                        EinkTheme.colors.content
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
                color = EinkTheme.colors.content,
            ),
        )
    }
}
