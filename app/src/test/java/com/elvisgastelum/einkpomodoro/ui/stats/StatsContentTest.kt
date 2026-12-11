package com.elvisgastelum.einkpomodoro.ui.stats

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.elvisgastelum.einkpomodoro.data.stats.DayStats
import com.elvisgastelum.einkpomodoro.data.stats.StatsLabel
import com.elvisgastelum.einkpomodoro.data.stats.StatsSnapshot
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EINK_PAGE_RAIL_TAG
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StatsContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 10)
    private val snapshot = StatsSnapshot(
        today = today,
        days = listOf(
            DayStats(today, 3, 75 * 60_000L),
            DayStats(today.minusDays(1), 2, 50 * 60_000L),
            DayStats(today.minusDays(2), 5, 125 * 60_000L),
            DayStats(today.minusDays(3), 0, 0L),
            DayStats(today.minusDays(4), 1, 26 * 60_000L),
            DayStats(today.minusDays(5), 4, 101 * 60_000L),
            DayStats(today.minusDays(6), 7, 177 * 60_000L),
        ),
        labels = listOf(StatsLabel(1L, "Work", false), StatsLabel(2L, "Old", true)),
    )

    private fun show(
        snap: StatsSnapshot? = snapshot,
        selected: Long? = null,
        density: Density? = null,
        onSelect: (Long?) -> Unit = {},
        onBack: () -> Unit = {},
    ) {
        rule.setContent {
            val content = @androidx.compose.runtime.Composable {
                EinkTheme { StatsContent(snap, selected, onSelect, onBack) }
            }
            if (density == null) content() else CompositionLocalProvider(LocalDensity provides density) { content() }
        }
    }

    @Test
    fun titleIsUniqueAndShowsStats() {
        show()
        rule.onAllNodesWithTag(SCREEN_TITLE_TAG).assertCountEquals(1)
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals("Stats")
    }

    @Test
    fun titleIsAHeading() {
        show()
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assert(isHeading())
    }

    @Test
    fun showsTodayTotals() {
        show()
        rule.onNodeWithText("Pomodoros: 3").assertExists()
        rule.onNodeWithText("Focus minutes: 75").assertExists()
    }

    @Test
    fun filterDefaultsToAllAndListsArchivedLabel() {
        show()
        rule.onNodeWithText("All").assertIsSelected()
        rule.onNodeWithText("Work").assertIsNotSelected()
        rule.onNodeWithText("Old (archived)").assertExists()
    }

    @Test
    fun clickingLabelSelectsIt() {
        var picked: Long? = null
        show(onSelect = { picked = it })
        rule.pageTo("Work").performClick()
        assertEquals(1L, picked)
    }

    @Test
    fun filterOptionsFormOneSelectableGroup() {
        show(selected = 1L)
        val labels = listOf("All", "Work", "Old (archived)")
        val group = rule.pageTo("All").fetchSemanticsNode().parent!!
        assertTrue(SemanticsProperties.SelectableGroup in group.config)
        labels.forEach { label ->
            val option = rule.pageTo(label).fetchSemanticsNode()
            assertEquals("\"$label\" sits in the shared group", group.id, option.parent?.id)
            assertEquals(Role.RadioButton, option.config.getOrNull(SemanticsProperties.Role))
            assertEquals(label == "Work", option.config.getOrNull(SemanticsProperties.Selected))
        }
        val members = group.children.filter { SemanticsProperties.Selected in it.config }
            .map { it.config[SemanticsProperties.Text].joinToString() }
        // Children follow placement order and rows of other pages sort last, so compare as sets.
        assertEquals(labels.size, members.size)
        assertEquals(labels.toSet(), members.toSet())
    }

    @Test
    fun tableShowsTodayDatesAndNumbers() {
        show()
        val yesterday = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()).format(today.minusDays(1))
        rule.onAllNodesWithText("Today", ignoreCase = true).assertCountEquals(2)
        rule.onNodeWithText(yesterday).assertExists()
        rule.onNodeWithText("LAST 7 DAYS").assertExists()
        rule.onNodeWithText("Day").assertExists()
        rule.onNodeWithText("Focus min").assertExists()
        rule.onNodeWithText("50").assertExists()
        rule.onNodeWithText("125").assertExists()
    }

    @Test
    fun backButtonCallsOnBack() {
        var backs = 0
        show(onBack = { backs++ })
        rule.onNodeWithText("Back to timer").performClick()
        assertEquals(1, backs)
    }

    @Test
    fun nullSnapshotShowsOnlyTitleAndBack() {
        show(snap = null)
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assertExists()
        rule.onNodeWithText("Back to timer").assertExists()
        rule.onNodeWithText("Last 7 days", ignoreCase = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "es")
    fun spanishStrings() {
        show()
        rule.onAllNodesWithText("Hoy", ignoreCase = true).assertCountEquals(2)
        rule.onNodeWithText("Todas").assertExists()
    }

    @Test
    fun pagesToLastRowAtDoubleFontScale() {
        show(density = Density(density = 1f, fontScale = 2f))
        rule.pageTo("Back to timer").assertIsDisplayed()
        rule.pageTo("177").assertIsDisplayed()
    }

    @Test
    fun railDotTapPagesWhenThereAreTwoOrMorePages() {
        show()
        rule.onNodeWithTag(EINK_PAGE_RAIL_TAG).assertExists()
        assertTrue(rule.isPlaced("Pomodoros: 3"))
        assertFalse(rule.isPlaced("All"))
        rule.onNodeWithContentDescription("Go to page 2").performClick()
        rule.waitForIdle()
        assertTrue(rule.isPlaced("All"))
        assertFalse(rule.isPlaced("Pomodoros: 3"))
        rule.onNodeWithContentDescription("Go to page 2").assertIsSelected()
    }
}
