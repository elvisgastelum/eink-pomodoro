package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
class EinkLetterRailTest {

    @get:Rule
    val rule = createComposeRule()

    private val layoutTag = "paged"

    // letterWindow

    @Test
    fun allLettersWhenTheyFit() {
        assertEquals(listOf(0, 1, 2, 3), letterWindow(intArrayOf(0, 0, 1, 2), 1, 10))
    }

    @Test
    fun keepsTheLettersAroundTheCurrentPage() {
        assertEquals(listOf(2, 3, 5), letterWindow(intArrayOf(0, 0, 0, 1, 1, 2, 3, 3), 1, 3))
    }

    @Test
    fun fillsOutwardOnBothSides() {
        assertEquals(listOf(2, 3, 4, 5, 6), letterWindow(intArrayOf(0, 1, 2, 3, 4, 5, 6, 7), 4, 5))
    }

    @Test
    fun atTheFirstPage() {
        assertEquals(listOf(0, 1, 2), letterWindow(intArrayOf(0, 1, 2, 3, 4, 5), 0, 3))
    }

    @Test
    fun atTheLastPage() {
        assertEquals(listOf(3, 4, 5), letterWindow(intArrayOf(0, 1, 2, 3, 4, 5), 5, 3))
    }

    @Test
    fun aPageWithoutLettersAfterThemShowsTheLastOnes() {
        assertEquals(listOf(1, 2, 3), letterWindow(intArrayOf(0, 0, 1, 1), 3, 3))
    }

    @Test
    fun noRoomShowsNoLetters() {
        assertTrue(letterWindow(intArrayOf(0, 1, 2), 1, 0).isEmpty())
    }

    @Test
    fun everyPageReachesTheLettersBeforeAndAfterIt() {
        val pages = intArrayOf(0, 0, 0, 1, 2, 2, 2, 2, 3, 4, 5, 5)
        for (currentPage in 0..5) {
            val window = letterWindow(pages, currentPage, 3)
            assertEquals("size on page $currentPage", 3, window.size)
            assertEquals("order on page $currentPage", window.sorted().distinct(), window)
            if (pages.any { it > currentPage }) {
                assertTrue("after, page $currentPage", window.any { pages[it] > currentPage })
            }
            if (pages.any { it < currentPage }) {
                assertTrue("before, page $currentPage", window.any { pages[it] < currentPage })
            }
        }
    }

    // EinkPagedLayout with letters

    private fun EinkPageSectionScope.fixedRows(prefix: String, count: Int, height: Dp = 100.dp) {
        rows((0 until count).toList(), key = { it }) { i ->
            Box(Modifier.fillMaxWidth().height(height).testTag("$prefix$i")) {
                BasicText("$prefix$i", style = EinkTheme.typography.body)
            }
        }
    }

    private fun entry(text: String, row: Any) =
        EinkLetterRailEntry(text = text, contentDescription = "Letter $text", section = "a", row = row)

    private val defaultLetters = listOf(entry("A", 0), entry("C", 5), entry("F", 9))

    private fun setLetters(
        state: EinkPagedState = EinkPagedState(),
        letters: List<EinkLetterRailEntry> = defaultLetters,
        height: Dp = 480.dp,
        rowCount: Int = 12,
        rowHeight: Dp = 100.dp,
        wrap: @Composable (@Composable () -> Unit) -> Unit = { it() },
    ) {
        rule.setContent {
            EinkTheme {
                wrap {
                    EinkPagedLayout(
                        modifier = Modifier.size(320.dp, height).testTag(layoutTag),
                        state = state,
                        letters = letters,
                    ) {
                        section("a") { fixedRows("r", rowCount, rowHeight) }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun shown(tag: String): Boolean =
        rule.onAllNodesWithTag(tag).fetchSemanticsNodes(atLeastOneRootRequired = false)
            .any { it.layoutInfo.isPlaced }

    private fun boundsOf(tag: String): Rect =
        rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun count(tag: String): Int =
        rule.onAllNodesWithTag(tag).fetchSemanticsNodes(atLeastOneRootRequired = false).size

    @Test
    fun lettersShowJustInsideThePageRailAs48dpButtons() {
        setLetters()
        assertEquals(1, count(EINK_PAGE_RAIL_TAG))
        assertEquals(1, count(EINK_LETTER_RAIL_TAG))
        listOf("A", "C", "F").forEach {
            rule.onNodeWithContentDescription("Letter $it").assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        }
        val pageRail = boundsOf(EINK_PAGE_RAIL_TAG)
        val letterRail = boundsOf(EINK_LETTER_RAIL_TAG)
        assertEquals(pageRail.left, letterRail.right, 1f)
        rule.onNodeWithTag(EINK_LETTER_RAIL_TAG).assertWidthIsEqualTo(48.dp)
        val placed = (0 until 12).filter { shown("r$it") }
        assertTrue(placed.isNotEmpty())
        placed.forEach { assertTrue("r$it right", boundsOf("r$it").right <= letterRail.left + 1f) }
        rule.onNodeWithTag("r0").assertWidthIsEqualTo(320.dp - 48.dp - 48.dp)
    }

    @Test
    fun tappingALetterJumpsInstantlyToThePageOfItsRow() {
        val state = EinkPagedState()
        setLetters(state)
        rule.mainClock.autoAdvance = false
        rule.onNodeWithContentDescription("Letter C").performClick()
        rule.mainClock.advanceTimeByFrame()
        assertTrue(shown("r5"))
        assertFalse(shown("r0"))
        assertEquals(1, state.currentPage)
        rule.onNodeWithContentDescription("Letter F").performClick()
        rule.mainClock.advanceTimeByFrame()
        assertTrue(shown("r9"))
        assertFalse(shown("r5"))
        assertEquals(2, state.currentPage)
        rule.onNodeWithContentDescription("Letter A").performClick()
        rule.mainClock.advanceTimeByFrame()
        assertTrue(shown("r0"))
        assertFalse(shown("r9"))
        assertEquals(0, state.currentPage)
    }

    @Test
    fun lettersAreButtonsThatScreenReadersReadByTheirDescription() {
        setLetters()
        val config = rule.onNodeWithContentDescription("Letter A").fetchSemanticsNode().config
        assertEquals(Role.Button, config.getOrNull(SemanticsProperties.Role))
        assertNotNull(config.getOrNull(SemanticsActions.OnClick))
        rule.onAllNodesWithText("A").assertCountEquals(0)
    }

    @Test
    fun aSinglePageShowsNoLettersAndRowsKeepTheirWidth() {
        setLetters(rowCount = 3)
        assertEquals(0, count(EINK_LETTER_RAIL_TAG))
        assertEquals(0, count(EINK_PAGE_RAIL_TAG))
        rule.onNodeWithTag("r0").assertWidthIsEqualTo(272.dp)
    }

    @Test
    fun lettersHideWhenFewerThanThreeFitAndRowsKeepTheirWidth() {
        setLetters(height = 140.dp, rowHeight = 50.dp)
        assertEquals(1, count(EINK_PAGE_RAIL_TAG))
        assertEquals(0, count(EINK_LETTER_RAIL_TAG))
        rule.onNodeWithTag("r0").assertWidthIsEqualTo(272.dp)
    }

    @Test
    fun twoLettersShowWhenBothFit() {
        setLetters(letters = listOf(entry("A", 0), entry("F", 9)), height = 140.dp, rowHeight = 50.dp)
        assertEquals(1, count(EINK_LETTER_RAIL_TAG))
        rule.onNodeWithContentDescription("Letter A").assertExists()
        rule.onNodeWithContentDescription("Letter F").assertExists()
        rule.onNodeWithTag(EINK_LETTER_RAIL_TAG).onChildren().assertCountEquals(2)
    }

    /** A row 100 dp tall at 250 dp wide or more and 300 dp tall when narrower, measured and intrinsic. */
    @Composable
    private fun WidthSensitiveRow(modifier: Modifier) {
        Layout(
            modifier = modifier,
            measurePolicy = object : MeasurePolicy {
                private fun IntrinsicMeasureScope.heightAt(width: Int): Int =
                    if (width >= 250.dp.roundToPx()) 100.dp.roundToPx() else 300.dp.roundToPx()

                override fun MeasureScope.measure(
                    measurables: List<Measurable>,
                    constraints: Constraints,
                ): MeasureResult {
                    val width = constraints.maxWidth
                    val height = if (width >= 250.dp.roundToPx()) 100.dp.roundToPx() else 300.dp.roundToPx()
                    return layout(width, height) {}
                }

                override fun IntrinsicMeasureScope.minIntrinsicWidth(
                    measurables: List<IntrinsicMeasurable>,
                    height: Int,
                ) = 0

                override fun IntrinsicMeasureScope.maxIntrinsicWidth(
                    measurables: List<IntrinsicMeasurable>,
                    height: Int,
                ) = 0

                override fun IntrinsicMeasureScope.minIntrinsicHeight(
                    measurables: List<IntrinsicMeasurable>,
                    width: Int,
                ) = heightAt(width)

                override fun IntrinsicMeasureScope.maxIntrinsicHeight(
                    measurables: List<IntrinsicMeasurable>,
                    width: Int,
                ) = heightAt(width)
            },
        )
    }

    private fun setTallRowLayout(height: Dp) {
        rule.setContent {
            EinkTheme {
                EinkPagedLayout(
                    modifier = Modifier.size(320.dp, height).testTag(layoutTag),
                    letters = listOf(entry("A", 0), entry("C", 5)),
                ) {
                    section("a") {
                        row(0) { WidthSensitiveRow(Modifier.testTag("tall")) }
                        rows((1..8).toList(), key = { it }) { i ->
                            Box(Modifier.fillMaxWidth().height(100.dp).testTag("r$i"))
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun lettersHideRatherThanCutARowThatFitsBesideTheDots() {
        setTallRowLayout(height = 240.dp)
        assertEquals(1, count(EINK_PAGE_RAIL_TAG))
        assertEquals(0, count(EINK_LETTER_RAIL_TAG))
        rule.onNodeWithTag("tall").assertHeightIsEqualTo(100.dp)
    }

    @Test
    fun lettersShowWhenTheNarrowRowStillFitsAPage() {
        setTallRowLayout(height = 400.dp)
        assertEquals(1, count(EINK_PAGE_RAIL_TAG))
        assertEquals(1, count(EINK_LETTER_RAIL_TAG))
        rule.onNodeWithTag("tall").assertHeightIsEqualTo(300.dp)
    }

    @Test
    fun lettersWhoseRowDoesNotExistAreLeftOut() {
        setLetters(letters = listOf(entry("A", 0), entry("X", 99), entry("F", 9)))
        rule.onAllNodesWithContentDescription("Letter X").assertCountEquals(0)
        rule.onNodeWithContentDescription("Letter A").assertExists()
        rule.onNodeWithContentDescription("Letter F").assertExists()
        rule.onNodeWithTag(EINK_LETTER_RAIL_TAG).onChildren().assertCountEquals(2)
    }

    @Test
    fun manyLettersShowAWindowThatFitsTheHeight() {
        setLetters(letters = (0 until 12).map { entry("L$it", it) })
        // The test window caps the 480 dp layout (320x470 dp), so derive what fits from its real height.
        val fitting = (boundsOf(layoutTag).height / boundsOf(EINK_LETTER_RAIL_TAG).width).toInt()
        assertTrue(fitting in 1 until 12)
        rule.onNodeWithTag(EINK_LETTER_RAIL_TAG).onChildren().assertCountEquals(fitting)
        rule.onNodeWithContentDescription("Letter L4").assertExists()
        rule.onNodeWithContentDescription("Letter L0").assertExists()
    }

    /** A 100 dp row that calls [onIntrinsicHeight] whenever its intrinsic height is asked. */
    @Composable
    private fun CountingRow(modifier: Modifier, onIntrinsicHeight: () -> Unit) {
        Layout(
            modifier = modifier,
            measurePolicy = object : MeasurePolicy {
                override fun MeasureScope.measure(
                    measurables: List<Measurable>,
                    constraints: Constraints,
                ): MeasureResult = layout(constraints.maxWidth, 100.dp.roundToPx()) {}

                override fun IntrinsicMeasureScope.minIntrinsicWidth(
                    measurables: List<IntrinsicMeasurable>,
                    height: Int,
                ) = 0

                override fun IntrinsicMeasureScope.maxIntrinsicWidth(
                    measurables: List<IntrinsicMeasurable>,
                    height: Int,
                ) = 0

                override fun IntrinsicMeasureScope.minIntrinsicHeight(
                    measurables: List<IntrinsicMeasurable>,
                    width: Int,
                ): Int {
                    onIntrinsicHeight()
                    return 100.dp.roundToPx()
                }

                override fun IntrinsicMeasureScope.maxIntrinsicHeight(
                    measurables: List<IntrinsicMeasurable>,
                    width: Int,
                ): Int {
                    onIntrinsicHeight()
                    return 100.dp.roundToPx()
                }
            },
        )
    }

    @Test
    fun pageTurnsReuseTheLetterDecisionAndANewHeightDecidesAgain() {
        // A val holder, not a captured var: the content lambda stays the same instance, so the layout
        // does not recompose when the height changes and only the height can trigger a new decision.
        val intrinsicCalls = AtomicInteger()
        // Counts compositions of the content, which rebuild the rows: none may happen on a new height.
        val contentRuns = AtomicInteger()
        var height by mutableStateOf(400.dp)
        rule.setContent {
            EinkTheme {
                // The size sits on a parent, so a new height reaches the layout only as new
                // constraints, as when the keyboard opens, and the layout itself does not recompose.
                Box(Modifier.size(320.dp, height)) {
                    EinkPagedLayout(
                        modifier = Modifier.fillMaxSize().testTag(layoutTag),
                        letters = defaultLetters,
                    ) {
                        contentRuns.incrementAndGet()
                        section("a") {
                            rows((0 until 12).toList(), key = { it }) { i ->
                                CountingRow(Modifier.testTag("r$i")) { intrinsicCalls.incrementAndGet() }
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val decided = intrinsicCalls.get()
        assertTrue(decided > 0)
        assertEquals(1, count(EINK_LETTER_RAIL_TAG))
        rule.onNodeWithContentDescription("Go to page 2").performClick()
        rule.waitForIdle()
        assertTrue(shown("r4"))
        rule.onNodeWithContentDescription("Letter F").performClick()
        rule.waitForIdle()
        assertTrue(shown("r9"))
        assertEquals("page turns ask no row for its intrinsic height", decided, intrinsicCalls.get())
        val composedRows = contentRuns.get()
        // Still four 100 dp rows per page: the page count stays 3, so nothing recomposes the layout
        // (it reads the page count while composing) and only the new height asks again.
        height = 450.dp
        rule.waitForIdle()
        assertEquals("the layout did not recompose, so only the height key changed", composedRows, contentRuns.get())
        assertTrue("a new height decides again", intrinsicCalls.get() > decided)
        assertEquals(1, count(EINK_LETTER_RAIL_TAG))
    }

    @Test
    fun focusStaysWithItsLetterWhenTheWindowShifts() {
        val state = EinkPagedState()
        // Keyboard input mode: in touch mode a clickable takes no focus.
        setLetters(
            state = state,
            letters = (0 until 12).map { entry("L$it", it) },
            wrap = { content -> KeyboardInputMode(content) },
        )
        val letter = rule.onNodeWithContentDescription("Letter L5")
        letter.focus(rule)
        letter.assertIsFocused()
        val topBefore = letter.fetchSemanticsNode().boundsInRoot.top
        // The last page's window starts further down the alphabet, so L5 moves up the rail.
        rule.runOnUiThread { state.goToPage(2) }
        rule.waitForIdle()
        assertNotEquals(topBefore, letter.fetchSemanticsNode().boundsInRoot.top)
        letter.assertIsFocused()
    }

    @Test
    fun theLetterRailSitsJustRightOfThePageRailInRtl() {
        setLetters(
            wrap = { content ->
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { content() }
            },
        )
        val layout = boundsOf(layoutTag)
        val pageRail = boundsOf(EINK_PAGE_RAIL_TAG)
        val letterRail = boundsOf(EINK_LETTER_RAIL_TAG)
        assertEquals(layout.left, pageRail.left, 1f)
        assertEquals(pageRail.right, letterRail.left, 1f)
    }
}
