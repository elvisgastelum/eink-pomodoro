package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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

    /** Notices [count] blocks of [noticeHeight] over twelve 100 dp rows, in a 320 x 400 dp scaffold. */
    private fun show(
        count: Int,
        noticeHeight: Dp,
        footerHeight: Dp? = null,
        withSection: Boolean = true,
    ) {
        rule.setContent {
            EinkTheme {
                EinkPagedScaffold(
                    modifier = Modifier.size(320.dp, 400.dp),
                    state = state,
                    notices = { repeat(count) { i -> row { Block("n$i", noticeHeight) } } },
                    footer = footerHeight?.let { height -> { Block("footer", height) } },
                ) {
                    if (withSection) {
                        section("a") { rows((0 until 12).toList(), key = { it }) { i -> Block("r$i", 100.dp) } }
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
        show(count = 1, noticeHeight = 180.dp, footerHeight = 50.dp)
        assertEquals(px(350.dp), top("footer"))
        assertEquals(0f, top("n0"))
        goTo(1)
        assertFalse(shown("n0"))
        assertTrue(shown("footer"))
    }
}
