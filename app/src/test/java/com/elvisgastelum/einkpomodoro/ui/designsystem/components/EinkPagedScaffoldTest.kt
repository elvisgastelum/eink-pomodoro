package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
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
class EinkPagedScaffoldTest {

    @get:Rule
    val rule = createComposeRule()

    private val state = EinkPagedState()

    @Composable
    private fun Block(tag: String, height: Dp) {
        Box(Modifier.fillMaxWidth().height(height).testTag(tag))
    }

    /**
     * Notices [count] blocks of [noticeHeight] over [rowCount] 100 dp rows, in a 320 x 400 dp scaffold,
     * with one footer row per entry of [footerHeights].
     */
    private fun show(
        count: Int,
        noticeHeight: Dp,
        footerHeights: List<Dp> = emptyList(),
        withSection: Boolean = true,
        rowCount: Int = 12,
    ) {
        rule.setContent {
            EinkTheme {
                EinkPagedScaffold(
                    modifier = Modifier.size(320.dp, 400.dp),
                    state = state,
                    notices = { repeat(count) { i -> row { Block("n$i", noticeHeight) } } },
                    footer = if (footerHeights.isEmpty()) {
                        null
                    } else {
                        { footerHeights.forEachIndexed { i, height -> row { Block("f$i", height) } } }
                    },
                ) {
                    if (withSection) {
                        section("a") { rows((0 until rowCount).toList(), key = { it }) { i -> Block("r$i", 100.dp) } }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    /** On screen means placed: rows of other pages stay composed but unplaced. */
    private fun shown(tag: String): Boolean =
        rule.onAllNodesWithTag(tag).fetchSemanticsNodes(atLeastOneRootRequired = false)
            .any { it.layoutInfo.isPlaced }

    private fun top(tag: String): Float = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top

    private fun px(dp: Dp): Float = with(rule.density) { dp.toPx() }

    private fun goTo(page: Int) {
        rule.runOnUiThread { state.goToPage(page) }
        rule.waitForIdle()
    }

    @Test
    fun noticesUpToHalfTheHeightSitFixedAboveEveryPage() {
        show(count = 2, noticeHeight = 100.dp)
        assertEquals(0f, top("n0"))
        assertEquals(px(100.dp), top("n1"))
        assertEquals(px(200.dp), top("r0"))
        goTo(1)
        assertFalse(shown("r0"))
        assertTrue(shown("n0") && shown("n1"))
    }

    @Test
    fun tallerNoticesAreEachARowAtTheStartOfTheFirstSection() {
        show(count = 3, noticeHeight = 150.dp)
        // 450 dp of notices: each is its own row, so the third one breaks onto the second page.
        assertTrue(shown("n0") && shown("n1"))
        assertFalse(shown("n2"))
        assertEquals(px(150.dp), top("n1"))
        goTo(1)
        assertFalse(shown("n0") || shown("n1"))
        assertEquals(0f, top("n2"))
        assertEquals(px(150.dp), top("r0"))
    }

    @Test
    fun tallNoticesStillShowWhenTheContentHasNoSection() {
        show(count = 1, noticeHeight = 300.dp, withSection = false)
        assertTrue(shown("n0"))
        assertEquals(0f, top("n0"))
    }

    @Test
    fun theFooterSitsUnderThePagesAndCountsAgainstTheHalf() {
        // 180 dp of notices fit in half of 400 dp, but not in half of the 350 dp the footer leaves.
        show(count = 1, noticeHeight = 180.dp, footerHeights = listOf(50.dp))
        assertEquals(px(350.dp), top("f0"))
        assertEquals(0f, top("n0"))
        goTo(1)
        assertFalse(shown("n0"))
        assertTrue(shown("f0"))
    }

    @Test
    fun fixedFooterRowsStackWithNoSpaceUpToHalfTheHeight() {
        show(count = 0, noticeHeight = 0.dp, footerHeights = listOf(120.dp, 80.dp))
        // 200 dp is exactly half of 400 dp: still fixed, on every page.
        assertEquals(px(200.dp), top("f0"))
        assertEquals(px(320.dp), top("f1"))
        goTo(1)
        assertTrue(shown("f0") && shown("f1"))
    }

    @Test
    fun aFooterOverHalfTheHeightBecomesTheLastRowsOfTheLastSection() {
        show(count = 0, noticeHeight = 0.dp, footerHeights = listOf(150.dp, 150.dp), rowCount = 2)
        // 300 dp of footer: each row joins the pages after r1, so the second one breaks onto page 2.
        assertEquals(px(100.dp), top("r1"))
        assertEquals(px(200.dp), top("f0"))
        assertFalse(shown("f1"))
        goTo(1)
        assertFalse(shown("r0") || shown("f0"))
        assertEquals(0f, top("f1"))
    }

    @Test
    fun aPagedFooterLeavesTheWholeHeightToTheNotices() {
        // The footer is decided first: paged, it leaves all 400 dp, so 180 dp of notices stay fixed.
        show(count = 1, noticeHeight = 180.dp, footerHeights = listOf(210.dp), rowCount = 1)
        assertEquals(0f, top("n0"))
        assertEquals(px(180.dp), top("r0"))
        goTo(1)
        assertTrue(shown("n0"))
        assertEquals(px(180.dp), top("f0"))
    }

    @Test
    fun aFooterThatWouldLeaveANoticeTallerThanAPageJoinsThePages() {
        // 100 dp of footer is under half of 400 dp, but fixed it would leave 300 dp pages for a
        // 350 dp notice and clip it. Paged, the notice gets a full 400 dp page.
        show(count = 1, noticeHeight = 350.dp, footerHeights = listOf(100.dp), rowCount = 1)
        assertEquals(0f, top("n0"))
        assertFalse(shown("f0"))
        goTo(1)
        assertFalse(shown("n0"))
        assertEquals(0f, top("r0"))
        assertEquals(px(100.dp), top("f0"))
    }

    @Test
    fun theNoticeIsMeasuredAtThePagedRowWidthWhenDecidingTheFooter() {
        // 300 dp tall at the full 320 dp, 360 dp at the narrower paged row width (the rail's gutter
        // is reserved). Measured at full width it would fit the 350 dp a fixed 50 dp footer leaves;
        // as a paged row it does not, so the footer pages and the notice gets the whole 400 dp.
        val fullWidth = with(rule.density) { 320.dp.roundToPx() }
        rule.setContent {
            EinkTheme {
                EinkPagedScaffold(
                    modifier = Modifier.size(320.dp, 400.dp),
                    state = state,
                    notices = {
                        row {
                            Box(
                                Modifier.testTag("n0").layout { measurable, constraints ->
                                    val height = if (constraints.maxWidth < fullWidth) 360.dp else 300.dp
                                    measurable.measure(constraints)
                                    layout(constraints.maxWidth, height.roundToPx()) {}
                                },
                            )
                        }
                    },
                    footer = { row { Block("f0", 50.dp) } },
                ) {
                    section("a") {}
                }
            }
        }
        rule.waitForIdle()
        assertEquals(0f, top("n0"))
        assertEquals(px(360.dp), rule.onNodeWithTag("n0").fetchSemanticsNode().boundsInRoot.height)
        assertFalse(shown("f0"))
        goTo(1)
        assertEquals(0f, top("f0"))
    }

    @Test
    fun aPagedFooterStillShowsWhenTheContentHasNoSection() {
        show(count = 0, noticeHeight = 0.dp, footerHeights = listOf(300.dp), withSection = false)
        assertTrue(shown("f0"))
        assertEquals(0f, top("f0"))
    }
}
