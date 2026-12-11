package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkThemeMode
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
class EinkChoiceGroupTest {

    @get:Rule
    val rule = createComposeRule()

    private val groupTag = "group"
    private val colors = EinkColors.Light
    private val options = listOf<EinkChoice<Long?>>(
        EinkChoice<Long?>(null, "All"),
        EinkChoice<Long?>(1L, "Work"),
        EinkChoice<Long?>(2L, "Study"),
    )
    private val radioButton = SemanticsMatcher("role is RadioButton") {
        it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton
    }

    private fun setGroup(
        items: List<EinkChoice<Long?>> = options,
        selected: Long? = null,
        label: String? = "Label",
        enabled: Boolean = true,
        onSelect: (Long?) -> Unit = {},
    ) {
        rule.setContent {
            EinkTheme {
                KeyboardInputMode {
                    EinkChoiceGroup(
                        options = items,
                        selected = selected,
                        onSelect = onSelect,
                        modifier = Modifier.testTag(groupTag),
                        label = label,
                        enabled = enabled,
                    )
                }
            }
        }
    }

    @Test
    fun optionsExposeRadioRoleLabelAndSelectedState() {
        setGroup(selected = 1L)
        options.forEach { rule.onNodeWithText(it.label).assert(radioButton) }
        rule.onNodeWithText("All").assertIsNotSelected()
        rule.onNodeWithText("Work").assertIsSelected()
        rule.onNodeWithText("Study").assertIsNotSelected()
    }

    @Test
    fun nullOptionCanBeSelected() {
        setGroup(selected = null)
        rule.onNodeWithText("All").assertIsSelected()
        rule.onNodeWithText("Work").assertIsNotSelected()
    }

    @Test
    fun exposesSelectableGroupAndHeadingSemantics() {
        setGroup()
        rule.onNodeWithTag(groupTag).assert(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup),
        )
        rule.onNodeWithText("Label").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test
    fun optionsBelongToTheOneGroup() {
        setGroup(selected = 2L)
        val group = rule.onNodeWithTag(groupTag).fetchSemanticsNode()
        options.forEach { option ->
            assertEquals(group.id, rule.onNodeWithText(option.label).fetchSemanticsNode().parent?.id)
        }
        val members = group.children.filter { SemanticsProperties.Selected in it.config }
        assertEquals(options.map { it.label }, members.map { it.config[SemanticsProperties.Text].joinToString() })
        assertEquals(listOf(false, false, true), members.map { it.config[SemanticsProperties.Selected] })
    }

    @Test
    fun separateOptionRowsJoinTheSelectableGroupOfTheirContainer() {
        val selections = mutableListOf<Long?>()
        rule.setContent {
            EinkTheme {
                Column(Modifier.testTag(groupTag).selectableGroup()) {
                    options.forEach { option ->
                        EinkChoiceOption(option, selected = option.value == 1L, onSelect = { selections += it })
                    }
                }
            }
        }
        val group = rule.onNodeWithTag(groupTag).fetchSemanticsNode()
        options.forEach { option ->
            val node = rule.onNodeWithText(option.label)
            node.assert(radioButton)
            assertEquals(group.id, node.fetchSemanticsNode().parent?.id)
        }
        rule.onNodeWithText("Work").assertIsSelected()
        rule.onNodeWithText("All").assertIsNotSelected()
        rule.onNodeWithText("Study").performClick()
        assertEquals(listOf<Long?>(2L), selections)
    }

    @Test
    fun clickReportsOptionValue() {
        val selections = mutableListOf<Long?>()
        setGroup(selected = 1L, onSelect = { selections += it })
        rule.onNodeWithText("Study").performClick()
        rule.onNodeWithText("All").performClick()
        assertEquals(listOf<Long?>(2L, null), selections)
    }

    @Test
    fun clickingSelectedOptionStillReports() {
        val selections = mutableListOf<Long?>()
        setGroup(selected = 1L, onSelect = { selections += it })
        rule.onNodeWithText("Work").performClick()
        assertEquals(listOf<Long?>(1L), selections)
    }

    @Test
    fun rendersVariableNumberOfOptions() {
        val many: List<EinkChoice<Long?>> = (1L..8L).map { EinkChoice<Long?>(it, "Label $it") }
        setGroup(items = many, selected = 3L)
        rule.onAllNodes(radioButton).assertCountEquals(8)
    }

    @Test
    fun emptyListRendersNoOptions() {
        setGroup(items = emptyList())
        rule.onAllNodes(radioButton).assertCountEquals(0)
        rule.onNodeWithText("Label").assertExists()
    }

    @Test
    fun disabledOptionsIgnoreClicks() {
        val selections = mutableListOf<Long?>()
        setGroup(enabled = false, onSelect = { selections += it })
        options.forEach { rule.onNodeWithText(it.label).assertIsNotEnabled() }
        rule.onNodeWithText("Study").performClick()
        assertTrue(selections.isEmpty())
    }

    @Test
    fun meetsMinimumTouchTarget() {
        setGroup(items = listOf(EinkChoice<Long?>(1L, "A")))
        rule.onNodeWithText("A").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun focusedOptionDrawsThickBorder() {
        setGroup()
        rule.onNodeWithText("Work").focus(rule)
        rule.onNodeWithText("Work").assertIsFocused()
        assertTrue(ringIsNode(rule, rule.onNodeWithText("Work"), 3.dp, colors.border))
        assertTrue(ringIsNode(rule, rule.onNodeWithText("Study"), 1.dp, colors.border))
        assertTrue(ringIsNode(rule, rule.onNodeWithText("Study"), 3.dp, colors.background))
    }

    @Test
    fun darkThemeUnfocusedRingUsesDarkBorder() {
        rule.setContent {
            EinkTheme(EinkThemeMode.Dark) {
                EinkChoiceGroup<Long?>(options, null, {})
            }
        }
        assertTrue(ringIsNode(rule, rule.onNodeWithText("Work"), 1.dp, EinkColors.Dark.border))
    }

    @Test
    fun largeFontScaleWrapsWithoutOverflow() {
        val longLabel = "Show only sessions tagged with a very long label name"
        rule.setContent {
            EinkTheme {
                WithFontScale(2f) {
                    Box(Modifier.width(240.dp)) {
                        EinkChoiceGroup<Long?>(listOf(EinkChoice(1L, longLabel)), 1L, {})
                    }
                }
            }
        }
        val node = rule.onNodeWithText(longLabel)
        node.assert(hasText(longLabel))
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action?.invoke(results)
        val layout = results.single()
        assertFalse("text must not overflow", layout.hasVisualOverflow)
        assertTrue("text must wrap", layout.lineCount > 1)
        assertTrue(node.fetchSemanticsNode().size.height >= layout.size.height)
    }

    @Test
    fun disabledShowsGrayTextAndDottedOutline() {
        var selections = 0
        setGroup(selected = 1L, enabled = false, onSelect = { selections++ })
        options.forEach { option ->
            val node = rule.onNodeWithText(option.label)
            node.assertIsNotEnabled()
            node.performClick()
            assertDisabledLook(rule, node, colors)
        }
        assertEquals("A disabled group must not call onSelect", 0, selections)
        // The pixel check covers the group outline; each option label is checked above.
        val pixels = nodePixels(rule, rule.onNodeWithTag(groupTag))
        assertTrue(
            "No pixel of a disabled control may use the content color",
            pixels.none { it == colors.content.toArgb() },
        )
    }
}
