package com.elvisgastelum.einkpomodoro.ui.stats

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.stats.StatsRepository
import com.elvisgastelum.einkpomodoro.data.stats.StatsSnapshot
import com.elvisgastelum.einkpomodoro.data.stats.focusMinutes
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButton
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkChoice
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkChoiceOption
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedLayout
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import com.elvisgastelum.einkpomodoro.ui.navigation.openScreensAction
import java.time.format.DateTimeFormatter

/**
 * The stats screen (route [Routes.STATS]): today's totals, a label filter and a table of the
 * last seven days. A selected label that no longer exists falls back to all labels.
 *
 * @param onOpenScreens opens the screens panel; it backs the title's "Go to" accessibility action.
 *   Null offers no action.
 */
@Composable
fun StatsScreen(container: AppContainer, onOpenScreens: (() -> Unit)? = null, navigate: (route: String) -> Unit) {
    StatsScreen(remember(container) { statsRepository(container) }, onOpenScreens, navigate)
}

/**
 * Stateful body of the stats screen, driven by [repository]: keeps the selected label across
 * recreation and falls back to all labels when the selected one disappears.
 */
@Composable
internal fun StatsScreen(
    repository: StatsRepository,
    onOpenScreens: (() -> Unit)? = null,
    navigate: (route: String) -> Unit,
) {
    var labelId by rememberSaveable { mutableStateOf<Long?>(null) }
    val snapshot by remember(repository, labelId) { repository.observe(labelId) }.collectAsState(initial = null)
    val labels = snapshot?.labels
    LaunchedEffect(labels, labelId) {
        if (labels != null && labelId != null && labels.none { it.id == labelId }) labelId = null
    }
    StatsContent(
        snapshot = snapshot,
        selectedLabelId = labelId,
        onSelectLabel = { labelId = it },
        onBack = { navigate(Routes.TIMER) },
        onOpenScreens = onOpenScreens,
    )
}

/**
 * Stateless body of the stats screen. The title and the back button stay fixed on top; Today, the
 * label filter and Last 7 days are paged sections (each starts a page and flows onto extra pages),
 * so it stays usable at large font scales.
 */
@Composable
internal fun StatsContent(
    snapshot: StatsSnapshot?,
    selectedLabelId: Long?,
    onSelectLabel: (Long?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenScreens: (() -> Unit)? = null,
) {
    val content = EinkTheme.colors.content
    val typography = EinkTheme.typography
    Column(modifier = modifier.fillMaxSize().padding(EinkSpacing.lg)) {
        BasicText(
            text = stringResource(R.string.nav_title_stats),
            modifier = Modifier.testTag(SCREEN_TITLE_TAG)
                .semantics { heading() }
                .openScreensAction(stringResource(R.string.nav_panel_title), onOpenScreens),
            style = typography.headline.copy(color = content),
        )
        EinkButton(
            text = stringResource(R.string.nav_back_to_timer),
            onClick = onBack,
            modifier = Modifier.padding(top = EinkSpacing.md),
        )
        if (snapshot == null) {
            BasicText(
                text = stringResource(R.string.stats_loading),
                modifier = Modifier.padding(top = EinkSpacing.md),
                style = typography.body.copy(color = content),
            )
            return@Column
        }
        val locale = LocalConfiguration.current.locales[0]
        val todayHeading = stringResource(R.string.stats_today_heading).uppercase(locale)
        val pomodorosText = stringResource(R.string.stats_today_pomodoros, snapshot.todayStats.pomodoros)
        val focusText = stringResource(R.string.stats_today_focus, focusMinutes(snapshot.todayStats.focusMs))
        val filterHeading = stringResource(R.string.stats_filter_label).uppercase(locale)
        val allLabel = stringResource(R.string.stats_filter_all)
        val options = buildList<EinkChoice<Long?>> {
            add(EinkChoice(null, allLabel))
            snapshot.labels.forEach {
                add(EinkChoice(it.id, if (it.archived) stringResource(R.string.stats_filter_archived, it.name) else it.name))
            }
        }
        val weekHeading = stringResource(R.string.stats_week_heading).uppercase(locale)
        val columnDay = stringResource(R.string.stats_column_day)
        val columnPomodoros = stringResource(R.string.stats_column_pomodoros)
        val columnFocus = stringResource(R.string.stats_column_focus)
        val formatter = remember(locale) { DateTimeFormatter.ofPattern("EEE d MMM", locale) }
        val todayText = stringResource(R.string.stats_day_today)
        // The filter options are the only selectable rows of the pages, so the one selectable group
        // on the layout makes accessibility services read them as one set of choices.
        EinkPagedLayout(
            modifier = Modifier.weight(1f).padding(top = EinkSpacing.lg).selectableGroup(),
            rowSpacing = EinkSpacing.sm,
        ) {
            section("today") {
                row("header") { SectionHeader(todayHeading) }
                row("clock") {
                    BasicText(
                        text = snapshot.todayStats.pomodoros.toString(),
                        modifier = Modifier.clearAndSetSemantics {},
                        style = typography.clock.copy(color = content),
                    )
                }
                row("pomodoros") { BasicText(pomodorosText, style = typography.meta.copy(color = content)) }
                row("focus") { BasicText(focusText, style = typography.meta.copy(color = content)) }
            }
            section("filter") {
                row("header") { SectionHeader(filterHeading) }
                // One option per row so a long label list flows onto extra pages.
                rows(options, key = { it.value ?: "all" }) { option ->
                    EinkChoiceOption(
                        option = option,
                        selected = option.value == selectedLabelId,
                        onSelect = onSelectLabel,
                    )
                }
            }
            section("week") {
                row("header") { SectionHeader(weekHeading) }
                row("columns") {
                    // Column labels hyphenate instead of breaking mid-word in narrow columns.
                    StatsRow(columnDay, columnPomodoros, columnFocus, typography.meta.copy(color = content, hyphens = Hyphens.Auto))
                }
                rows(snapshot.days, key = { it.date }) { day ->
                    StatsRow(
                        day = if (day.date == snapshot.today) todayText else formatter.format(day.date),
                        pomodoros = day.pomodoros.toString(),
                        focus = focusMinutes(day.focusMs).toString(),
                        style = typography.listItem.copy(color = content),
                        modifier = Modifier.semantics(mergeDescendants = true) {},
                    )
                }
            }
        }
    }
}

/** Section heading in the inkOS style, exposed to accessibility as a heading. */
@Composable
private fun SectionHeader(text: String) {
    BasicText(
        text = text,
        modifier = Modifier.semantics { heading() },
        style = EinkTheme.typography.sectionHeader.copy(color = EinkTheme.colors.content),
    )
}

/** Three-cell row shared by the column header and the day rows, so the column weights live here. */
@Composable
private fun StatsRow(
    day: String,
    pomodoros: String,
    focus: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicText(text = day, modifier = Modifier.weight(1.5f), style = style)
        BasicText(
            text = pomodoros,
            modifier = Modifier.weight(1f).padding(start = EinkSpacing.sm),
            style = style.copy(textAlign = TextAlign.End),
        )
        BasicText(
            text = focus,
            modifier = Modifier.weight(1f).padding(start = EinkSpacing.sm),
            style = style.copy(textAlign = TextAlign.End),
        )
    }
}
