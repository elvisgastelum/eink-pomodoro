package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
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
class EinkTableTest {

    @get:Rule
    val rule = createComposeRule()

    private val tag = "table"
    private val headers = listOf("Day", "Sessions", "Minutes")
    private val rows = listOf(
        listOf("Mon", "3", "75"),
        listOf("Tue", "4", "100"),
        listOf("Wed", "5", "125"),
    )

    private fun setTable(
        mode: EinkThemeMode = EinkThemeMode.Light,
        endAligned: Set<Int> = emptySet(),
    ) {
        rule.setContent {
            EinkTheme(mode = mode) {
                EinkTable(headers, rows, Modifier.testTag(tag), endAligned)
            }
        }
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.single()
    }

    @Test
    fun exposesCollectionInfo() {
        setTable()
        val info = rule.onNodeWithTag(tag).fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.CollectionInfo)
        assertNotNull(info)
        assertEquals(rows.size + 1, info!!.rowCount)
        assertEquals(headers.size, info.columnCount)
    }

    @Test
    fun headerCellsAreHeadingsWithItemInfo() {
        setTable()
        headers.forEachIndexed { c, header ->
            val config = rule.onNodeWithText(header).fetchSemanticsNode().config
            assertTrue(config.contains(SemanticsProperties.Heading))
            val item = config[SemanticsProperties.CollectionItemInfo]
            assertEquals(0, item.rowIndex)
            assertEquals(c, item.columnIndex)
        }
    }

    @Test
    fun bodyCellsHaveItemInfoAndNoHeading() {
        setTable()
        val config = rule.onNodeWithText("100").fetchSemanticsNode().config
        assertFalse(config.contains(SemanticsProperties.Heading))
        val item = config[SemanticsProperties.CollectionItemInfo]
        assertEquals(2, item.rowIndex)
        assertEquals(2, item.columnIndex)
        val tue = rule.onNodeWithText("4").fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.CollectionItemInfo)
        assertEquals(2, tue!!.rowIndex)
        assertEquals(1, tue.columnIndex)
    }

    @Test
    fun allCellTextsAreDisplayed() {
        setTable()
        (headers + rows.flatten()).forEach { rule.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    fun mismatchedRowLengthThrows() {
        assertThrows(IllegalArgumentException::class.java) {
            rule.setContent {
                EinkTheme {
                    EinkTable(listOf("A", "B"), listOf(listOf("1", "2"), listOf("3")))
                }
            }
        }
    }

    private fun assertNoShading(mode: EinkThemeMode, colors: EinkColors) {
        setTable(mode)
        val (bitmap, _) = renderBitmap(rule, tag)
        rows.forEach { row ->
            val bounds = rule.onNodeWithText(row[0]).fetchSemanticsNode().boundsInRoot
            val pixel = bitmap.getPixel(bounds.left.toInt() + 2, bounds.top.toInt() + 2)
            assertEquals(colors.background.toArgb(), pixel)
        }
    }

    @Test
    fun hasNoRowShadingInLightTheme() = assertNoShading(EinkThemeMode.Light, EinkColors.Light)

    @Test
    fun hasNoRowShadingInDarkTheme() = assertNoShading(EinkThemeMode.Dark, EinkColors.Dark)

    @Test
    fun bodyRowsMeetMinimumTouchTarget() {
        setTable()
        val tops = rows.map {
            rule.onNodeWithText(it[0]).fetchSemanticsNode().boundsInRoot.top
        }
        val minPx = 48 * rule.density.density
        tops.zipWithNext().forEach { (a, b) ->
            assertTrue("row pitch ${b - a} < $minPx", b - a >= minPx - 0.5f)
        }
    }

    @Test
    fun largeFontScaleWrapsWithoutOverflow() {
        val long = "A very long description of a focus session"
        rule.setContent {
            EinkTheme {
                WithFontScale(2f) {
                    Box(Modifier.width(200.dp)) {
                        EinkTable(listOf("Name", "Count"), listOf(listOf(long, "7")), Modifier.testTag(tag))
                    }
                }
            }
        }
        val layout = layoutOf(long)
        assertFalse("text must not overflow", layout.hasVisualOverflow)
        val cell = rule.onNode(hasText(long)).fetchSemanticsNode().boundsInRoot
        val table = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        assertTrue("cell must contain the text", cell.height >= layout.size.height)
        assertTrue("row must contain the cell", table.top <= cell.top && cell.bottom <= table.bottom)
        assertTrue("table must contain the text", table.height >= layout.size.height)
    }

    @Test
    fun endAlignedColumnsAlignTextToEnd() {
        setTable(endAligned = setOf(1, 2))
        assertEquals(TextAlign.End, layoutOf("100").layoutInput.style.textAlign)
        assertEquals(TextAlign.End, layoutOf("Sessions").layoutInput.style.textAlign)
        assertEquals(TextAlign.Start, layoutOf("Tue").layoutInput.style.textAlign)
        assertEquals(TextAlign.Start, layoutOf("Day").layoutInput.style.textAlign)
    }
}
