package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class EinkDialogTest {
    @get:Rule
    val rule = createComposeRule()

    private fun show(
        onConfirm: () -> Unit = {},
        onDismiss: () -> Unit = {},
        dismissText: String? = null,
    ) {
        rule.setContent {
            EinkTheme {
                if (dismissText != null) {
                    EinkDialog(
                        onDismissRequest = {},
                        title = "Reset timer",
                        confirmText = "Reset",
                        onConfirm = onConfirm,
                        dismissText = dismissText,
                        onDismiss = onDismiss,
                    )
                } else {
                    EinkDialog(
                        onDismissRequest = onDismiss,
                        title = "Reset timer",
                        confirmText = "Reset",
                        onConfirm = onConfirm,
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    private val isHeading = SemanticsMatcher("is heading") {
        it.config.getOrNull(SemanticsProperties.Heading) != null
    }

    private fun hasButtonRole(text: String) = hasText(text) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    private fun dialogView(): View =
        (rule.onNode(isDialog()).fetchSemanticsNode().root as ViewRootForTest).view

    @Test
    fun showsDialogWithHeadingTitleAndBothButtons() {
        show()
        rule.onNode(isDialog()).assertExists()
        rule.onNodeWithText("Reset timer").assertIsDisplayed().assert(isHeading)
        rule.onNode(hasButtonRole("Reset")).assertExists()
        rule.onNode(hasButtonRole("Cancel")).assertExists()
    }

    @Test
    fun confirmAndDismissInvokeTheirCallbacks() {
        var confirmed = 0
        var dismissed = 0
        show(onConfirm = { confirmed++ }, onDismiss = { dismissed++ }, dismissText = "No")
        rule.onNode(hasButtonRole("Reset")).performClick()
        assertEquals(1, confirmed)
        assertEquals(0, dismissed)
        rule.onNode(hasButtonRole("No")).performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun dialogWindowHasNoWindowAnimation() {
        show()
        var parent: Any? = dialogView()
        while (parent != null && parent !is DialogWindowProvider) parent = (parent as View).parent
        val window = (parent as? DialogWindowProvider)?.window
        assertNotNull(window)
        assertEquals(0, window!!.attributes.windowAnimations)
    }

    @Test
    fun dialogSurfaceDrawsAtLeastTwoDpBorder() {
        show()
        val node = rule.onNode(
            SemanticsMatcher("has pane title") {
                it.config.getOrNull(SemanticsProperties.PaneTitle) == "Reset timer"
            },
        ).fetchSemanticsNode()
        val view = dialogView()
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val bounds = node.boundsInRoot
        val inset = rule.density.density.toInt()
        val midX = ((bounds.left + bounds.right) / 2).toInt()
        val midY = ((bounds.top + bounds.bottom) / 2).toInt()
        val expected = androidx.compose.ui.graphics.Color.Black.toArgb()
        assertTrue(bounds.width > 0f)
        assertEquals(expected, bitmap.getPixel(midX, bounds.top.toInt() + inset))
        assertEquals(expected, bitmap.getPixel(midX, bounds.bottom.toInt() - 1 - inset))
        assertEquals(expected, bitmap.getPixel(bounds.left.toInt() + inset, midY))
        assertEquals(expected, bitmap.getPixel(bounds.right.toInt() - 1 - inset, midY))
        // A thin border: three dp in is already the surface background, so a 4 dp border fails.
        val inner = (3 * rule.density.density).toInt()
        val background = EinkColors.Light.background.toArgb()
        assertEquals(background, bitmap.getPixel(midX, bounds.top.toInt() + inner))
        assertEquals(background, bitmap.getPixel(midX, bounds.bottom.toInt() - 1 - inner))
        assertEquals(background, bitmap.getPixel(bounds.left.toInt() + inner, midY))
        assertEquals(background, bitmap.getPixel(bounds.right.toInt() - 1 - inner, midY))
    }

    @Test
    fun defaultDismissTextIsCancelInEnglish() {
        show()
        rule.onNode(hasButtonRole("Cancel")).assertExists()
    }

    /** Shows an action dialog titled [title]; with a [router], the volume keys page its body. */
    private fun showActions(
        onDismissRequest: () -> Unit,
        actions: List<EinkDialogAction>,
        title: String = "Work",
        router: EinkPageKeyRouter? = null,
    ) {
        rule.setContent {
            EinkTheme {
                CompositionLocalProvider(LocalEinkPageKeyRouter provides router) {
                    EinkActionDialog(onDismissRequest = onDismissRequest, title = title, actions = actions)
                }
            }
        }
        rule.waitForIdle()
    }

    /** The page rail's description in the open dialog, such as "Page 1 of 3". */
    private fun dialogPage(): String? =
        rule.onNode(hasTestTag(EINK_PAGE_RAIL_TAG) and hasAnyAncestor(isDialog())).fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()

    /** The unclipped bottom of [node] in px; bounds in root are already clipped by the window. */
    private fun bottomOf(node: SemanticsNode): Float = node.positionInRoot.y + node.size.height

    @Test
    fun actionDialogOffersEachActionAsAButtonAndCancelInsteadOfConfirm() {
        var renamed = 0
        var archived = 0
        var dismissed = 0
        showActions(
            onDismissRequest = { dismissed++ },
            actions = listOf(
                EinkDialogAction("Rename", contentDescription = "Rename Work") { renamed++ },
                EinkDialogAction("Archive") { archived++ },
            ),
        )
        rule.onNode(isDialog()).assertExists()
        rule.onNodeWithText("Work").assertIsDisplayed().assert(isHeading)
        val rename = rule.onNode(hasContentDescription("Rename Work") and hasButtonRole("Rename"))
        rename.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        rule.onNode(hasButtonRole("Archive")).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        rule.onNode(hasButtonRole("Cancel")).assertIsDisplayed()
        // Only the dismiss button: no confirm button besides the actions.
        assertEquals(3, rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).fetchSemanticsNodes().size)

        rename.performClick()
        rule.onNode(hasButtonRole("Archive")).performClick()
        assertEquals(1, renamed)
        assertEquals(1, archived)
        assertEquals(0, dismissed)
        rule.onNode(hasButtonRole("Cancel")).performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun actionDialogWindowHasNoWindowAnimation() {
        showActions(onDismissRequest = {}, actions = listOf(EinkDialogAction("Restore") {}))
        var parent: Any? = dialogView()
        while (parent != null && parent !is DialogWindowProvider) parent = (parent as View).parent
        val window = (parent as? DialogWindowProvider)?.window
        assertNotNull(window)
        assertEquals(0, window!!.attributes.windowAnimations)
    }

    @Test
    fun actionDialogTakesACustomDismissText() {
        rule.setContent {
            EinkTheme {
                EinkActionDialog(
                    onDismissRequest = {},
                    title = "Work",
                    actions = listOf(EinkDialogAction("Restore") {}),
                    dismissText = "Close",
                )
            }
        }
        rule.onNode(hasButtonRole("Close")).assertExists()
        assertTrue(rule.onAllNodesWithText("Cancel").fetchSemanticsNodes().isEmpty())
    }

    private fun EinkPageSectionScope.fixedRows(prefix: String, count: Int) {
        rows((0 until count).toList(), key = { it }) { i ->
            Box(Modifier.fillMaxWidth().height(100.dp).testTag("$prefix$i")) {
                BasicText("$prefix$i", style = EinkTheme.typography.body)
            }
        }
    }

    /** Shows a paged screen and, while [open] holds, a dialog with a paged list or plain text. */
    private fun showScreenAndDialog(
        router: EinkPageKeyRouter,
        screenState: EinkPagedState,
        listState: EinkPagedState,
        open: MutableState<Boolean>,
        pagedList: Boolean,
    ) {
        rule.setContent {
            EinkTheme {
                CompositionLocalProvider(LocalEinkPageKeyRouter provides router) {
                    EinkPagedLayout(Modifier.size(320.dp, 480.dp), screenState) {
                        section("s") { fixedRows("s", 12) }
                    }
                    if (open.value) {
                        EinkDialog(
                            onDismissRequest = { open.value = false },
                            title = "Pick",
                            confirmText = "OK",
                            onConfirm = {},
                        ) {
                            if (pagedList) {
                                EinkPagedLayout(Modifier.fillMaxWidth().height(300.dp), listState) {
                                    section("d") { fixedRows("d", 12) }
                                }
                            } else {
                                BasicText("Body")
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun volumeKeysPageTheDialogListAndNeverTheScreenBehind() {
        val router = EinkPageKeyRouter()
        val screenState = EinkPagedState()
        val listState = EinkPagedState()
        val open = mutableStateOf(true)
        showScreenAndDialog(router, screenState, listState, open, pagedList = true)
        assertTrue(listState.pageCount >= 2)
        assertTrue(screenState.pageCount >= 2)

        assertTrue(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(1, listState.currentPage)
        assertEquals(0, screenState.currentPage)

        assertTrue(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_UP))
        assertEquals(0, listState.currentPage)
        assertEquals(0, screenState.currentPage)

        open.value = false
        rule.waitForIdle()
        rule.onNode(isDialog()).assertDoesNotExist()
        // Closing the dialog gives the keys back to the screen, as MainActivity forwards them.
        var consumed = false
        rule.runOnUiThread {
            consumed = router.onKeyDown(
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN),
            )
            router.onKeyUp(KeyEvent.KEYCODE_VOLUME_DOWN)
        }
        rule.waitForIdle()
        assertTrue(consumed)
        assertEquals(1, screenState.currentPage)
    }

    @Test
    fun volumeKeysStillChangeTheVolumeInADialogWithoutAPagedList() {
        val router = EinkPageKeyRouter()
        val screenState = EinkPagedState()
        showScreenAndDialog(router, screenState, EinkPagedState(), mutableStateOf(true), pagedList = false)
        // Not consumed means the dialog window changes the volume, as before.
        assertFalse(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFalse(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_UP))
        assertEquals(0, screenState.currentPage)
    }

    @Test
    fun otherKeysStillReachTheDialogWithAPagedList() {
        val open = mutableStateOf(true)
        showScreenAndDialog(EinkPageKeyRouter(), EinkPagedState(), EinkPagedState(), open, pagedList = true)
        // Escape dismisses the dialog as before: the page keys listener passes every other key on.
        assertTrue(rule.pressKeyInDialog(KeyEvent.KEYCODE_ESCAPE))
        assertFalse(open.value)
        rule.onNode(isDialog()).assertDoesNotExist()
    }

    // Button restyle (MVP-68)

    @Test
    fun dialogConfirmLooksMainAndDismissLooksPlain() {
        show()
        assertMainButtonLook(rule, rule.onNode(hasButtonRole("Reset")), EinkColors.Light)
        assertPlainButtonLook(rule, rule.onNode(hasButtonRole("Cancel")), EinkColors.Light)
    }

    @Test
    fun dialogButtonsFollowTheirText() {
        show()
        listOf("Reset", "Cancel").forEach {
            assertWidthFollowsText(rule, rule.onNode(hasButtonRole(it)))
        }
    }

    @Test
    fun actionDialogDismissLooksPlain() {
        showActions(onDismissRequest = {}, actions = listOf(EinkDialogAction("Rename") {}))
        assertPlainButtonLook(rule, rule.onNode(hasButtonRole("Cancel")), EinkColors.Light)
    }

    // Label dialog buttons and paging (MVP-75)

    @Test
    fun actionDialogActionsArePlainButtonsThatFollowTheirText() {
        showActions(
            onDismissRequest = {},
            actions = listOf(
                EinkDialogAction("Rename", contentDescription = "Rename Work") {},
                EinkDialogAction("Archive", contentDescription = "Archive Work") {},
            ),
        )
        listOf("Rename", "Archive").forEach {
            val action = rule.onNode(hasButtonRole(it))
            action.assertHeightIsAtLeast(48.dp)
            assertPlainButtonLook(rule, action, EinkColors.Light)
            assertWidthFollowsText(rule, action)
        }
    }

    @Test
    fun actionDialogThatFitsIsOnlyAsTallAsItsContent() {
        showActions(
            onDismissRequest = {},
            actions = listOf(EinkDialogAction("Rename") {}, EinkDialogAction("Archive") {}),
        )
        assertTrue(rule.onAllNodes(hasTestTag(EINK_PAGE_RAIL_TAG)).fetchSemanticsNodes().isEmpty())
        val surface = rule.onNode(
            SemanticsMatcher("has pane title") {
                it.config.getOrNull(SemanticsProperties.PaneTitle) == "Work"
            },
        ).fetchSemanticsNode()
        val archive = rule.onNode(hasButtonRole("Archive")).fetchSemanticsNode()
        val cancel = rule.onNode(hasButtonRole("Cancel")).fetchSemanticsNode()
        // Cancel follows the last action one gap down, so the pages end at the last action instead
        // of stretching to the window height, and the surface ends one padding under Cancel.
        val gap = with(rule.density) { EinkSpacing.lg.toPx() }
        val padding = with(rule.density) { EinkSpacing.xl.toPx() }
        assertEquals(bottomOf(archive) + gap, cancel.positionInRoot.y, 1f)
        assertEquals(bottomOf(cancel) + padding, bottomOf(surface), 1f)
    }

    @Test
    fun longTitleAtLargeFontPagesTheActionsWithTheVolumeKeys() {
        // The system font scale reaches the dialog window; a LocalDensity override does not.
        RuntimeEnvironment.setFontScale(2f)
        var archived = 0
        showActions(
            onDismissRequest = {},
            title = LONG_TITLE,
            router = EinkPageKeyRouter(),
            actions = listOf(
                EinkDialogAction("Rename", contentDescription = "Rename $LONG_TITLE") {},
                EinkDialogAction("Archive", contentDescription = "Archive $LONG_TITLE") { archived++ },
            ),
        )
        val first = dialogPage()
        val count = Regex("Page 1 of (\\d+)").matchEntire(first.orEmpty())?.groupValues?.get(1)?.toInt()
        assertTrue("The dialog body must page, rail: $first", count != null && count >= 2)
        val title = rule.onNode(hasText(LONG_TITLE) and hasAnyAncestor(isDialog())).assert(isHeading)
        assertTrue("The title opens the first page", title.fetchSemanticsNode().layoutInfo.isPlaced)

        val windowBottom = dialogView().height.toFloat()
        val pages = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown) and hasAnyAncestor(isDialog()))
        val pagesBottom = bottomOf(pages.fetchSemanticsNode())
        assertTrue("The pages end inside the window", pagesBottom <= windowBottom)
        val cancel = rule.onNode(hasButtonRole("Cancel"))
        val seen = mutableSetOf<String>()
        for (page in 1..count!!) {
            assertEquals("Page $page of $count", dialogPage())
            // Cancel stays whole under the pages, inside the window, on every page.
            cancel.assertIsDisplayed()
            assertTrue("Cancel shows whole on page $page", bottomOf(cancel.fetchSemanticsNode()) <= windowBottom)
            for (action in listOf("Rename", "Archive")) {
                val node = rule.onNode(hasButtonRole(action)).fetchSemanticsNode()
                if (!node.layoutInfo.isPlaced) continue
                assertTrue("$action shows whole on page $page", bottomOf(node) <= pagesBottom)
                seen += action
            }
            if (page < count) assertTrue(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_DOWN))
        }
        assertEquals(setOf("Rename", "Archive"), seen)

        // An action reached by paging keeps its screen reader label and still runs.
        rule.onNode(hasContentDescription("Archive $LONG_TITLE") and hasButtonRole("Archive"))
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, archived)
        assertTrue(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_UP))
        assertEquals("Page ${count - 1} of $count", dialogPage())
    }

    @Test
    fun volumeKeysStillChangeTheVolumeInAnActionDialogThatFits() {
        showActions(onDismissRequest = {}, router = EinkPageKeyRouter(), actions = listOf(EinkDialogAction("Rename") {}))
        // Not consumed means the dialog window changes the volume, as before.
        assertFalse(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFalse(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_UP))
    }

    private companion object {
        /** A label name long enough to fill more than a page of the dialog at 2x font. */
        const val LONG_TITLE = "Quarterly planning and review with the whole product team"
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "es")
class EinkDialogSpanishTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun defaultDismissTextIsCancelarInSpanish() {
        rule.setContent {
            EinkTheme {
                EinkDialog(
                    onDismissRequest = {},
                    title = "Titulo",
                    confirmText = "Si",
                    onConfirm = {},
                )
            }
        }
        rule.onNodeWithText("Cancelar").assertExists()
    }
}
