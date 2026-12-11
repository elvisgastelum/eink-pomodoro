package com.elvisgastelum.einkpomodoro.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkMonogram
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedLayout
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.monogramLetters
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import kotlin.math.abs

/** Test tag of the screens panel. */
const val SCREENS_PANEL_TAG = "screens_panel"

/** Test tag of the screens panel row that opens [route]. */
fun screensPanelRowTag(route: String): String = "screens_panel_row_$route"

/** The screens the panel lists, in this order. A swipe opens the panel only on these routes. */
internal val SCREENS_PANEL_ROUTES: List<String> =
    listOf(Routes.TIMER, Routes.STATS, Routes.LABELS, Routes.SETTINGS)

/**
 * Least horizontal travel of a swipe that opens or closes the panel: two minimum touch targets
 * (96 dp), twice the vertical travel that turns a page.
 */
internal val SCREENS_PANEL_SWIPE_DISTANCE: Dp = EinkSize.minTouchTarget * 2

@StringRes
private fun titleOf(route: String): Int = when (route) {
    Routes.STATS -> R.string.nav_title_stats
    Routes.LABELS -> R.string.nav_title_labels
    Routes.SETTINGS -> R.string.nav_title_settings
    else -> R.string.nav_title_timer
}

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
 * The full-screen "GO TO" panel: one row per screen in [SCREENS_PANEL_ROUTES], each a circled
 * monogram and the screen title. The [current] screen's title is underlined and its row is
 * selected for accessibility. Tapping a row calls [onGoTo] with its route.
 *
 * It draws over the screen it was opened from with an opaque background and takes every touch
 * inside it, so nothing reaches that screen. It never consumes, so the shell's double-tap host
 * still sees taps on its empty space. Opening it clears focus, which closes a keyboard the screen
 * underneath had open. Rows page in an [EinkPagedLayout] when they do not fit; nothing scrolls or
 * animates.
 */
@Composable
internal fun ScreensPanel(
    current: String,
    onGoTo: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focusManager.clearFocus() }
    val title = stringResource(R.string.nav_panel_title)
    val locale = LocalConfiguration.current.locales[0]
    val titles = SCREENS_PANEL_ROUTES.map { stringResource(titleOf(it)) }
    val letters = uniqueMonograms(titles)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(EinkTheme.colors.background)
            .testTag(SCREENS_PANEL_TAG)
            .semantics { paneTitle = title }
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
            .padding(EinkSpacing.lg),
    ) {
        BasicText(
            text = title.uppercase(locale),
            modifier = Modifier.semantics { heading() },
            style = EinkTheme.typography.sectionHeader.copy(color = EinkTheme.colors.content),
        )
        EinkPagedLayout(
            modifier = Modifier.weight(1f).padding(top = EinkSpacing.lg),
            rowSpacing = EinkSpacing.sm,
        ) {
            section("screens") {
                rows(SCREENS_PANEL_ROUTES.indices.toList(), key = { SCREENS_PANEL_ROUTES[it] }) { index ->
                    val route = SCREENS_PANEL_ROUTES[index]
                    ScreensPanelRow(
                        route = route,
                        title = titles[index],
                        letters = letters[index],
                        current = route == current,
                        onClick = { onGoTo(route) },
                    )
                }
            }
        }
    }
}

/**
 * One panel row as wide as its content: a decorative monogram of [letters] and [title], with one
 * click target of at least [EinkSize.minTouchTarget] height. Like a plain button it has no outline:
 * focus thickens the monogram's ring. When [current], the title is underlined and the row is
 * announced as selected.
 */
@Composable
private fun ScreensPanelRow(
    route: String,
    title: String,
    letters: String,
    current: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .testTag(screensPanelRowTag(route))
            .defaultMinSize(minHeight = EinkSize.minTouchTarget)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { selected = current }
            .padding(vertical = EinkSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EinkSpacing.md),
    ) {
        EinkMonogram(label = title, letters = letters, interactionSource = interactionSource)
        BasicText(
            text = title,
            style = EinkTheme.typography.listItem.copy(
                color = EinkTheme.colors.content,
                textDecoration = if (current) TextDecoration.Underline else null,
            ),
        )
    }
}

/**
 * Sets [open] to true on a clearly horizontal right-to-left swipe and to false on a left-to-right
 * one. See [detectHorizontalSwipe] for what counts as a swipe.
 */
internal fun Modifier.screensPanelSwipe(open: MutableState<Boolean>): Modifier =
    pointerInput(open) {
        detectHorizontalSwipe(
            onRightToLeft = { open.value = true },
            onLeftToRight = { open.value = false },
        )
    }

/**
 * Toggles [open] when the Menu key is released: a keyboard and D-pad way to open and close the
 * panel, since the swipe needs a touch screen. Compose sends a key to the focused node and then to
 * its ancestors, so it reaches this once focus is anywhere inside; the Menu key's down and up are
 * both consumed. With nothing focused the key reaches the Activity instead, whose
 * [ScreensPanelKeyRouter] handles it and Ctrl+G, the binding for keyboards without a Menu key.
 */
internal fun Modifier.screensPanelMenuKey(open: MutableState<Boolean>): Modifier =
    onKeyEvent { event ->
        if (event.key != Key.Menu) return@onKeyEvent false
        if (event.type == KeyEventType.KeyUp) open.value = !open.value
        true
    }

/**
 * Adds the accessibility action [label], the panel's title ("Go to"), that calls [onOpenScreens], or
 * nothing when [onOpenScreens] is null. TalkBack can't perform the swipe that opens the panel, so
 * every screen in [SCREENS_PANEL_ROUTES] puts this action on its title; paged Settings also puts it
 * on each section heading, since each section starts a page.
 */
internal fun Modifier.openScreensAction(label: String, onOpenScreens: (() -> Unit)?): Modifier =
    if (onOpenScreens == null) {
        this
    } else {
        semantics { customActions = listOf(CustomAccessibilityAction(label) { onOpenScreens(); true }) }
    }

/**
 * Calls [onRightToLeft] or [onLeftToRight] when one finger lifts after a clearly horizontal swipe:
 * its horizontal travel is at least [SCREENS_PANEL_SWIPE_DISTANCE] and more than twice its vertical
 * travel.
 *
 * The swipe is claimed once the finger has moved past the touch slop with that 2:1 slant (see
 * [awaitHorizontalClaim]); until then children such as a paged layout or a scrolling text field
 * may take the drag, and taps reach their controls. Once it is claimed, every later change is
 * consumed in the [PointerEventPass.Initial] pass, before any child, so a paged layout cancels its
 * drag and never turns the page, and a control under the finger never clicks. A touch the system
 * cancels does nothing.
 */
internal suspend fun PointerInputScope.detectHorizontalSwipe(
    onRightToLeft: () -> Unit,
    onLeftToRight: () -> Unit,
) {
    val distance = SCREENS_PANEL_SWIPE_DISTANCE.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (!awaitHorizontalClaim(down)) return@awaitEachGesture
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            // Nothing runs before this pass, so a lift that is already consumed is the synthetic
            // lift of a cancelled touch.
            val cancelled = !change.pressed && change.isConsumed
            event.changes.forEach { it.consume() }
            if (!change.pressed) {
                val travel = change.position - down.position
                if (!cancelled && abs(travel.x) >= distance && isClearlyHorizontal(travel)) {
                    if (travel.x < 0) onRightToLeft() else onLeftToRight()
                }
                return@awaitEachGesture
            }
        }
    }
}

/**
 * Follows [down] and returns true, after consuming the change, once it has moved past the touch
 * slop clearly horizontally; false when it lifts first, a child consumed a move, or a second finger
 * went down. A consumed down alone (a control under the finger) does not count.
 *
 * Each move is first checked in the [PointerEventPass.Initial] pass, before any child. When it is
 * already clearly horizontal and has also moved the touch slop vertically, a vertical paged layout
 * would take it in this same event (its slop check looks only at vertical travel), so it is claimed
 * there, ahead of it; this is the fast flick whose first move jumps past both slops. Otherwise it is
 * checked again in the default [PointerEventPass.Main] pass, after the children, so a child that
 * claims the drag first keeps it.
 */
private suspend fun AwaitPointerEventScope.awaitHorizontalClaim(down: PointerInputChange): Boolean {
    val slop = viewConfiguration.touchSlop
    while (true) {
        val initial = awaitPointerEvent(PointerEventPass.Initial)
        if (initial.changes.count { it.pressed } > 1) return false
        val change = initial.changes.firstOrNull { it.id == down.id } ?: return false
        if (!change.pressed || change.isConsumed) return false
        val travel = change.position - down.position
        val horizontal = abs(travel.x) > slop && isClearlyHorizontal(travel)
        if (horizontal && abs(travel.y) >= slop) {
            change.consume()
            return true
        }
        val main = awaitPointerEvent(PointerEventPass.Main)
        val afterChildren = main.changes.firstOrNull { it.id == down.id } ?: return false
        if (afterChildren.isConsumed) return false
        if (horizontal) {
            afterChildren.consume()
            return true
        }
    }
}

/** True when [travel] is more than twice as long horizontally as vertically. */
private fun isClearlyHorizontal(travel: Offset): Boolean = abs(travel.x) > 2 * abs(travel.y)
