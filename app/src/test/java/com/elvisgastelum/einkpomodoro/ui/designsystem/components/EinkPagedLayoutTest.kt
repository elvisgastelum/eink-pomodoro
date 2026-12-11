package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import android.view.KeyEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.down
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class EinkPagedLayoutTest {

    @get:Rule
    val rule = createComposeRule()

    private val layoutTag = "paged"

    /** A fixed-height row identified by [tag]. */
    private fun EinkPageSectionScope.fixedRows(prefix: String, count: Int, height: Dp = 100.dp) {
        rows((0 until count).toList(), key = { it }) { i ->
            Box(Modifier.fillMaxWidth().height(height).testTag("$prefix$i")) {
                BasicText("$prefix$i", style = EinkTheme.typography.body)
            }
        }
    }

    /**
     * A row counts as on screen when its node is placed. Rows of other pages stay composed but
     * unplaced; this helper is used for every on-screen assertion.
     */
    private fun shown(tag: String): Boolean =
        rule.onAllNodesWithTag(tag).fetchSemanticsNodes(atLeastOneRootRequired = false)
            .any { it.layoutInfo.isPlaced }

    private fun boundsOf(tag: String): Rect =
        rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun setThreePages(
        state: EinkPagedState,
        router: EinkPageKeyRouter? = null,
        rowCount: Int = 12,
    ) {
        rule.setContent {
            EinkTheme {
                CompositionLocalProvider(LocalEinkPageKeyRouter provides router) {
                    EinkPagedLayout(
                        modifier = Modifier.size(320.dp, 480.dp).testTag(layoutTag),
                        state = state,
                    ) {
                        section("a") { fixedRows("r", rowCount) }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun goTo(state: EinkPagedState, page: Int) {
        rule.runOnUiThread { state.goToPage(page) }
        rule.waitForIdle()
    }

    @Test
    fun singlePageHidesTheRail() {
        val state = EinkPagedState()
        setThreePages(state, rowCount = 3)
        assertEquals(0, rule.onAllNodesWithTag(EINK_PAGE_RAIL_TAG).fetchSemanticsNodes().size)
        assertEquals(1, state.pageCount)
        (0 until 3).forEach { assertTrue(shown("r$it")) }
    }

    @Test
    fun overflowBreaksAtRowBoundariesAtFontScale2() {
        val state = EinkPagedState()
        rule.setContent {
            EinkTheme {
                WithFontScale(2f) {
                    EinkPagedLayout(Modifier.size(320.dp, 480.dp).testTag(layoutTag), state) {
                        section("a") {
                            rows((0 until 20).toList(), key = { it }) { i ->
                                BasicText("a$i", Modifier.testTag("a$i"), style = EinkTheme.typography.body)
                            }
                        }
                        section("b") {
                            rows((0 until 3).toList(), key = { it }) { i ->
                                BasicText("b$i", Modifier.testTag("b$i"), style = EinkTheme.typography.body)
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertTrue(state.pageCount >= 3)
        val order = (0 until 20).map { "a$it" } + (0 until 3).map { "b$it" }
        val layout = boundsOf(layoutTag)
        val seenOn = mutableMapOf<String, MutableList<Int>>()
        for (page in 0 until state.pageCount) {
            goTo(state, page)
            val onPage = order.filter { shown(it) }
            onPage.forEach { tag ->
                val b = boundsOf(tag)
                assertTrue("$tag top", b.top >= layout.top)
                assertTrue("$tag bottom", b.bottom <= layout.bottom)
                seenOn.getOrPut(tag) { mutableListOf() }.add(page)
            }
            if (onPage.contains("b0")) {
                assertEquals(layout.top, boundsOf("b0").top, 0.5f)
                assertFalse(onPage.contains("a19"))
            }
        }
        assertEquals(order, order.filter { seenOn[it]?.size == 1 })
        val pages = order.map { seenOn.getValue(it).single() }
        assertEquals(pages.sorted(), pages)
    }

    @Test
    fun railShowsOnTwoOrMorePagesWith48dpDots() {
        val state = EinkPagedState()
        setThreePages(state)
        assertEquals(3, state.pageCount)
        rule.onNodeWithTag(EINK_PAGE_RAIL_TAG).assertExists()
        (1..3).forEach {
            rule.onNodeWithContentDescription("Go to page $it")
                .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        }
        assertEquals(
            0,
            rule.onAllNodesWithContentDescription4("Go to page 4"),
        )
        val rail = boundsOf(EINK_PAGE_RAIL_TAG)
        (0 until 4).forEach { assertTrue(rail.left >= boundsOf("r$it").right) }
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithContentDescription4(
        text: String,
    ): Int = onAllNodes(
        SemanticsMatcher("cd=$text") {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true
        },
    ).fetchSemanticsNodes(atLeastOneRootRequired = false).size

    @Test
    fun tappingADotJumpsToThatPage() {
        val state = EinkPagedState()
        setThreePages(state)
        rule.onNodeWithContentDescription("Go to page 3").performClick()
        rule.waitForIdle()
        assertEquals(2, state.currentPage)
        assertTrue(shown("r8"))
        assertFalse(shown("r0"))
        rule.onNodeWithContentDescription("Go to page 3").assertIsSelected()
        rule.onNodeWithContentDescription("Go to page 1").assertIsNotSelected()
    }

    @Test
    fun swipeUpShowsTheNextPageAndSwipeDownThePrevious() {
        val state = EinkPagedState()
        setThreePages(state)
        rule.onNodeWithTag(layoutTag).performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertEquals(1, state.currentPage)
        rule.onNodeWithTag(layoutTag).performTouchInput { swipeDown() }
        rule.waitForIdle()
        assertEquals(0, state.currentPage)
        rule.onNodeWithTag(layoutTag).performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(0f, -10.dp.toPx()))
            up()
        }
        rule.waitForIdle()
        assertEquals(0, state.currentPage)
    }

    @Test
    fun pageChangesAreInstant() {
        val state = EinkPagedState()
        setThreePages(state)
        rule.mainClock.autoAdvance = false
        rule.onNodeWithContentDescription("Go to page 2").performClick()
        rule.mainClock.advanceTimeByFrame()
        assertTrue(shown("r4"))
        assertFalse(shown("r0"))
    }

    @Test
    fun announcesPageXOfYToAccessibility() {
        val state = EinkPagedState()
        setThreePages(state)
        val rail = rule.onNodeWithTag(EINK_PAGE_RAIL_TAG)
        assertEquals(
            LiveRegionMode.Polite,
            rail.fetchSemanticsNode().config.getOrNull(SemanticsProperties.LiveRegion),
        )
        assertEquals("Page 1 of 3", railDescription())
        rule.runOnUiThread { state.nextPage() }
        rule.waitForIdle()
        assertEquals("Page 2 of 3", railDescription())
    }

    private fun railDescription(): String? =
        rule.onNodeWithTag(EINK_PAGE_RAIL_TAG).fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()

    @Test
    @Config(sdk = [35], qualifiers = "es")
    fun announcesPageXOfYInSpanish() {
        val state = EinkPagedState()
        setThreePages(state)
        goTo(state, 1)
        assertEquals("Página 2 de 3", railDescription())
        rule.onNodeWithContentDescription("Ir a la página 1").assertExists()
    }

    @Test
    fun volumeKeysRouteToTheLayoutOnScreen() {
        val router = EinkPageKeyRouter()
        val state = EinkPagedState()
        var hosted by mutableStateOf(true)
        rule.setContent {
            EinkTheme {
                CompositionLocalProvider(LocalEinkPageKeyRouter provides router) {
                    if (hosted) {
                        EinkPagedLayout(Modifier.size(320.dp, 480.dp), state) {
                            section("a") { fixedRows("r", 12) }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        var result = false
        rule.runOnUiThread {
            result = router.onKeyDown(
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN),
            )
        }
        assertTrue(result)
        rule.waitForIdle()
        assertTrue(shown("r4"))
        rule.runOnUiThread { result = router.onKeyUp(KeyEvent.KEYCODE_VOLUME_DOWN) }
        assertTrue(result)
        rule.runOnUiThread {
            result = router.onKeyDown(
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP),
            )
            router.onKeyUp(KeyEvent.KEYCODE_VOLUME_UP)
        }
        assertTrue(result)
        rule.waitForIdle()
        assertEquals(0, state.currentPage)
        assertTrue(shown("r0"))

        hosted = false
        rule.waitForIdle()
        rule.runOnUiThread {
            result = router.onKeyDown(
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN),
            )
        }
        assertFalse(result)
    }

    @Test
    fun volumeKeysAreNotConsumedForASinglePage() {
        val router = EinkPageKeyRouter()
        setThreePages(EinkPagedState(), router = router, rowCount = 3)
        var result = true
        rule.runOnUiThread {
            result = router.onKeyDown(
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN),
            )
        }
        assertFalse(result)
    }

    @Test
    fun shrinkingHeightRepaginatesAndKeepsTheFirstRowVisible() {
        val state = EinkPagedState()
        var height by mutableStateOf(480.dp)
        rule.setContent {
            EinkTheme {
                EinkPagedLayout(Modifier.size(320.dp, height).testTag(layoutTag), state) {
                    section("a") { fixedRows("r", 12) }
                }
            }
        }
        rule.waitForIdle()
        goTo(state, 2)
        val firstRow = (0 until 12).first { shown("r$it") }
        val pagesBefore = state.pageCount
        height = 240.dp
        rule.waitForIdle()
        assertTrue(state.pageCount > pagesBefore)
        assertTrue(shown("r$firstRow"))
    }

    @Test
    fun aFocusedRowStaysOnScreenWhenTheHeightShrinks() {
        val state = EinkPagedState()
        var height by mutableStateOf(480.dp)
        rule.setContent {
            EinkTheme {
                KeyboardInputMode {
                    EinkPagedLayout(Modifier.size(320.dp, height).testTag(layoutTag), state) {
                        section("a") {
                            rows((0 until 12).toList(), key = { it }) { i ->
                                val focusable = if (i == 10) Modifier.focusable() else Modifier
                                Box(
                                    Modifier.fillMaxWidth().height(100.dp).testTag("r$i").then(focusable),
                                ) { BasicText("r$i", style = EinkTheme.typography.body) }
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        goTo(state, 2)
        rule.onNodeWithTag("r10").focus(rule)
        height = 240.dp
        rule.waitForIdle()
        assertTrue(state.pageCount > 3)
        assertFalse(shown("r8") && shown("r10"))
        assertTrue(shown("r10"))
    }

    @Test
    fun rowsAreRightAlignedAndTheRailSitsOnTheLeftInRtl() {
        val state = EinkPagedState()
        rule.setContent {
            EinkTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    EinkPagedLayout(Modifier.size(320.dp, 480.dp).testTag(layoutTag), state) {
                        section("a") {
                            rows((0 until 12).toList(), key = { it }) { i ->
                                Box(Modifier.size(50.dp, 100.dp).testTag("r$i"))
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertEquals(3, state.pageCount)
        val layout = boundsOf(layoutTag)
        assertEquals(layout.right, boundsOf("r0").right, 0.5f)
        assertEquals(layout.left, boundsOf(EINK_PAGE_RAIL_TAG).left, 0.5f)
    }

    @Test
    fun tappingAClickableRowFiresItsClickAndKeepsThePage() {
        val state = EinkPagedState()
        var clicks by mutableStateOf(0)
        rule.setContent {
            EinkTheme {
                EinkPagedLayout(Modifier.size(320.dp, 480.dp).testTag(layoutTag), state) {
                    section("a") {
                        rows((0 until 12).toList(), key = { it }) { i ->
                            Box(
                                Modifier.fillMaxWidth().height(100.dp).testTag("r$i")
                                    .clickable { clicks++ },
                            ) { BasicText("r$i", style = EinkTheme.typography.body) }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("r1").performClick()
        rule.waitForIdle()
        assertEquals(1, clicks)
        assertEquals(0, state.currentPage)
    }

    @Test
    fun draggingFromADotTurnsOnePageInTheDragDirection() {
        val state = EinkPagedState()
        setThreePages(state)
        rule.onNodeWithContentDescription("Go to page 3").performTouchInput {
            down(center)
            moveBy(Offset(0f, -200.dp.toPx()))
            up()
        }
        rule.waitForIdle()
        assertEquals(1, state.currentPage)
    }

    @Test
    fun pageUpAndPageDownAccessibilityActions() {
        val state = EinkPagedState()
        setThreePages(state)
        val node = rule.onNodeWithTag(layoutTag)
        node.performSemanticsAction(SemanticsActions.PageDown)
        rule.waitForIdle()
        assertEquals(1, state.currentPage)
        node.performSemanticsAction(SemanticsActions.PageUp)
        rule.waitForIdle()
        assertEquals(0, state.currentPage)
    }

    @Test
    fun singlePageExposesNoPageActions() {
        setThreePages(EinkPagedState(), rowCount = 2)
        val config = rule.onNodeWithTag(layoutTag).fetchSemanticsNode().config
        assertEquals(null, config.getOrNull(SemanticsActions.PageDown))
        assertEquals(null, config.getOrNull(SemanticsActions.PageUp))
    }

    @Test
    fun callerKeysNeverCollideWithDefaultKeys() {
        val state = EinkPagedState()
        rule.setContent {
            EinkTheme {
                EinkPagedLayout(Modifier.size(320.dp, 480.dp).testTag(layoutTag), state) {
                    section {
                        row {
                            Box(Modifier.fillMaxWidth().height(100.dp).testTag("header")) {
                                BasicText("header", style = EinkTheme.typography.body)
                            }
                        }
                        rows(listOf(1, 2), key = { it }) { i ->
                            Box(Modifier.fillMaxWidth().height(100.dp).testTag("k$i")) {
                                BasicText("k$i", style = EinkTheme.typography.body)
                            }
                        }
                        row {
                            Box(Modifier.fillMaxWidth().height(100.dp).testTag("footer")) {
                                BasicText("footer", style = EinkTheme.typography.body)
                            }
                        }
                    }
                    section(key = 0) {
                        row {
                            Box(Modifier.fillMaxWidth().height(100.dp).testTag("second")) {
                                BasicText("second", style = EinkTheme.typography.body)
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val tags = listOf("header", "k1", "k2", "footer", "second")
        val seen = mutableSetOf<String>()
        for (page in 0 until state.pageCount) {
            goTo(state, page)
            tags.filter { shown(it) }.forEach { seen += it }
        }
        assertEquals(tags.toSet(), seen)
    }

    @Test
    fun pageTurnsDoNotRecomposeRows() {
        val state = EinkPagedState()
        val recompositions = IntArray(12)
        rule.setContent {
            EinkTheme {
                EinkPagedLayout(Modifier.size(320.dp, 480.dp).testTag(layoutTag), state) {
                    section("a") {
                        rows((0 until 12).toList(), key = { it }) { i ->
                            SideEffect { recompositions[i]++ }
                            Box(Modifier.fillMaxWidth().height(100.dp).testTag("r$i")) {
                                BasicText("r$i", style = EinkTheme.typography.body)
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertEquals(3, state.pageCount)
        val settled = recompositions.toList()
        goTo(state, 1)
        goTo(state, 2)
        goTo(state, 0)
        assertEquals(settled, recompositions.toList())
    }

    @Test
    fun zeroHeightRowsOnThePageArePlaced() {
        val state = EinkPagedState()
        rule.setContent {
            EinkTheme {
                EinkPagedLayout(Modifier.size(320.dp, 480.dp).testTag(layoutTag), state) {
                    section("a") {
                        (0 until 6).forEach { i ->
                            row(key = i) { Box(Modifier.fillMaxWidth().height(100.dp).testTag("r$i")) }
                        }
                        row(key = "zero") { Box(Modifier.size(0.dp).testTag("zero")) }
                        (6 until 8).forEach { i ->
                            row(key = i) { Box(Modifier.fillMaxWidth().height(100.dp).testTag("r$i")) }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        goTo(state, 1)
        assertTrue(shown("zero"))
        assertFalse(shown("r0"))
        val layout = boundsOf(layoutTag)
        assertEquals(layout.top, boundsOf("r4").top, 0.5f)
        assertEquals(boundsOf("r4").bottom, boundsOf("r5").top, 0.5f)
        assertEquals(boundsOf("r5").bottom, boundsOf("r6").top, 0.5f)
        assertEquals(boundsOf("r6").bottom, boundsOf("r7").top, 0.5f)
    }

    @Test
    fun requiresABoundedHeight() {
        try {
            rule.setContent {
                EinkTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        EinkPagedLayout { section("a") { fixedRows("r", 2) } }
                    }
                }
            }
            rule.waitForIdle()
            fail("expected IllegalStateException")
        } catch (e: IllegalStateException) {
            assertTrue(generateSequence<Throwable>(e) { it.cause }.any {
                it.message?.contains("Modifier.weight(1f)") == true
            })
        }
    }

    // Loose height (MVP-75): a dialog can wrap a paged layout that fits one page.

    /** Shows [rowCount] 100 dp rows 10 dp apart under a loose height of at most 400 dp. */
    private fun setUnderLooseHeight(state: EinkPagedState, rowCount: Int) {
        rule.setContent {
            EinkTheme {
                // A Box hands its child a zero minimum height.
                Box {
                    EinkPagedLayout(
                        modifier = Modifier.width(320.dp).heightIn(max = 400.dp).testTag(layoutTag),
                        state = state,
                        rowSpacing = 10.dp,
                    ) {
                        section("a") { fixedRows("r", rowCount) }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun onePageUnderALooseHeightIsOnlyAsTallAsItsRows() {
        val state = EinkPagedState()
        setUnderLooseHeight(state, rowCount = 3)
        assertEquals(1, state.pageCount)
        rule.onNodeWithTag(layoutTag).assertHeightIsEqualTo(320.dp)
    }

    @Test
    fun twoOrMorePagesUnderALooseHeightTakeTheWholeHeight() {
        val state = EinkPagedState()
        setUnderLooseHeight(state, rowCount = 12)
        assertTrue(state.pageCount >= 2)
        rule.onNodeWithTag(layoutTag).assertHeightIsEqualTo(400.dp)
    }

    @Test
    fun onePageUnderAFixedHeightStillTakesTheWholeHeight() {
        val state = EinkPagedState()
        rule.setContent {
            EinkTheme {
                Box {
                    EinkPagedLayout(Modifier.size(320.dp, 400.dp).testTag(layoutTag), state) {
                        section("a") { fixedRows("r", 2) }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertEquals(1, state.pageCount)
        rule.onNodeWithTag(layoutTag).assertHeightIsEqualTo(400.dp)
    }
}
