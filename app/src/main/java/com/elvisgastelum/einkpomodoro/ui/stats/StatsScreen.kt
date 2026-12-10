package com.elvisgastelum.einkpomodoro.ui.stats

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.stats.StatsRepository
import com.elvisgastelum.einkpomodoro.data.stats.StatsSnapshot
import com.elvisgastelum.einkpomodoro.data.stats.focusMinutes
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButton
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkChoice
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkChoiceGroup
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkTable
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import java.time.format.DateTimeFormatter

/**
 * The stats screen (route [Routes.STATS]): today's totals, a label filter and a table of the
 * last seven days. A selected label that no longer exists falls back to all labels.
 */
@Composable
fun StatsScreen(container: AppContainer, navigate: (route: String) -> Unit) {
    StatsScreen(remember(container) { statsRepository(container) }, navigate)
}

/**
 * Stateful body of the stats screen, driven by [repository]: keeps the selected label across
 * recreation and falls back to all labels when the selected one disappears.
 */
@Composable
internal fun StatsScreen(repository: StatsRepository, navigate: (route: String) -> Unit) {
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
    )
}

/** Stateless body of the stats screen; scrolls so it stays usable at large font scales. */
@Composable
internal fun StatsContent(
    snapshot: StatsSnapshot?,
    selectedLabelId: Long?,
    onSelectLabel: (Long?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = EinkTheme.colors.content
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(EinkSpacing.lg),
    ) {
        BasicText(
            text = stringResource(R.string.nav_title_stats),
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
            style = EinkTheme.typography.headline.copy(color = content),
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
                style = EinkTheme.typography.body.copy(color = content),
            )
            return@Column
        }
        BasicText(
            text = stringResource(R.string.stats_today_heading),
            modifier = Modifier.padding(top = EinkSpacing.lg),
            style = EinkTheme.typography.title.copy(color = content),
        )
        BasicText(
            text = stringResource(R.string.stats_today_pomodoros, snapshot.todayStats.pomodoros),
            modifier = Modifier.padding(top = EinkSpacing.xs),
            style = EinkTheme.typography.body.copy(color = content),
        )
        BasicText(
            text = stringResource(R.string.stats_today_focus, focusMinutes(snapshot.todayStats.focusMs)),
            modifier = Modifier.padding(top = EinkSpacing.xs),
            style = EinkTheme.typography.body.copy(color = content),
        )
        val allLabel = stringResource(R.string.stats_filter_all)
        val options = buildList<EinkChoice<Long?>> {
            add(EinkChoice(null, allLabel))
            snapshot.labels.forEach {
                add(EinkChoice(it.id, if (it.archived) stringResource(R.string.stats_filter_archived, it.name) else it.name))
            }
        }
        EinkChoiceGroup(
            options = options,
            selected = selectedLabelId,
            onSelect = onSelectLabel,
            label = stringResource(R.string.stats_filter_label),
            modifier = Modifier.padding(top = EinkSpacing.lg),
        )
        BasicText(
            text = stringResource(R.string.stats_week_heading),
            modifier = Modifier.padding(top = EinkSpacing.lg),
            style = EinkTheme.typography.title.copy(color = content),
        )
        val locale = LocalConfiguration.current.locales[0]
        val formatter = remember(locale) { DateTimeFormatter.ofPattern("EEE d MMM", locale) }
        val todayText = stringResource(R.string.stats_day_today)
        EinkTable(
            headers = listOf(
                stringResource(R.string.stats_column_day),
                stringResource(R.string.stats_column_pomodoros),
                stringResource(R.string.stats_column_focus),
            ),
            rows = snapshot.days.map { day ->
                listOf(
                    if (day.date == snapshot.today) todayText else formatter.format(day.date),
                    day.pomodoros.toString(),
                    focusMinutes(day.focusMs).toString(),
                )
            },
            modifier = Modifier.padding(top = EinkSpacing.sm),
            endAlignedColumns = setOf(1, 2),
        )
    }
}
