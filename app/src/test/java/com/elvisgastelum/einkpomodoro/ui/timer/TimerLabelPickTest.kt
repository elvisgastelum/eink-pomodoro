package com.elvisgastelum.einkpomodoro.ui.timer

import android.view.KeyEvent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EINK_PAGE_RAIL_TAG
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPageKeyRouter
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.LocalEinkPageKeyRouter
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.pressKeyInDialog
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimerLabelPickTest {

    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val timer = MutableStateFlow(TimerState())
    private val labels = MutableStateFlow(listOf<LabelEntity>())
    private val default = MutableStateFlow<Long?>(null)
    private val started = mutableListOf<LabelChoice>()

    private fun label(id: Long, name: String) = LabelEntity(id = id, uuid = "u$id", name = name, createdAt = id)

    private fun content(
        labelFlow: Flow<List<LabelEntity>> = labels,
        fontScale: Float? = null,
        keyRouter: EinkPageKeyRouter? = null,
    ): @androidx.compose.runtime.Composable () -> Unit = {
        EinkTheme {
            val body: @androidx.compose.runtime.Composable () -> Unit = {
                // MainActivity provides the router in the app; tests that press keys provide one too.
                CompositionLocalProvider(LocalEinkPageKeyRouter provides keyRouter) {
                    TimerScreen(
                        timerState = timer,
                        settings = flowOf(Settings()),
                        clock = FakeClock(),
                        onCommand = { },
                        refreshController = RefreshController { false },
                        activeLabels = labelFlow,
                        defaultLabelId = default,
                        onStart = { started += it },
                    )
                }
            }
            if (fontScale != null) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale), body)
            } else {
                body()
            }
        }
    }

    private fun clickStart() {
        rule.waitUntil(10_000) { rule.onAllStart().fetchSemanticsNodes().isNotEmpty() }
        rule.pageTo("Start").performClick()
        rule.waitForIdle()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllStart() =
        onAllNodes(hasText("Start") and !hasAnyAncestor(isDialog()))

    private fun inDialog(text: String) = rule.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    private fun pageInDialog(text: String) = rule.pageTo(hasText(text) and hasAnyAncestor(isDialog()))

    private fun dialogPage(): String? =
        rule.onNode(hasTestTag(EINK_PAGE_RAIL_TAG) and hasAnyAncestor(isDialog())).fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()

    /** Rows of other pages stay composed but unplaced, so placed means on the visible page. */
    private fun placedInDialog(text: String): Boolean =
        rule.onNode(hasText(text) and hasAnyAncestor(isDialog())).fetchSemanticsNode().layoutInfo.isPlaced

    @Test
    fun listsOnlyNonArchivedLabels() {
        val container = app.container
        val activeFlow = container.labelDao.observeActive()
        runBlocking {
            container.labelDao.insert(LabelEntity(uuid = "ua", name = "Active one", createdAt = 1L))
            val archived = container.labelDao.insert(LabelEntity(uuid = "ub", name = "Archived one", createdAt = 2L))
            container.labelDao.archive(archived)
        }
        rule.setContent(content(labelFlow = activeFlow))
        rule.waitForIdle()
        clickStart()
        // The labels load from the database off the compose clock, so a held Start opens the dialog
        // later: wait for the row first.
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Active one") and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty() }
        pageInDialog("Active one").assertIsDisplayed()
        inDialog("No label").assertIsDisplayed()
        rule.onNodeWithText("Archived one").assertDoesNotExistCompat()
    }

    @Test
    fun defaultsToTheLastUsedLabel() {
        labels.value = listOf(label(1, "Alpha"), label(2, "Beta"))
        default.value = 2L
        rule.setContent(content())
        clickStart()
        rule.onNodeWithText("Beta").assertIsSelected()
        rule.onNodeWithText("Alpha").assertIsNotSelected()
        inDialog("Start").performClick()
        assertEquals(listOf<LabelChoice>(LabelChoice.Chosen(2L)), started)
    }

    @Test
    fun archivedLastUsedFallsBackToNoLabel() {
        labels.value = listOf(label(1, "Alpha"))
        default.value = null
        rule.setContent(content())
        clickStart()
        rule.onNodeWithText("No label").assertIsSelected()
        inDialog("Start").performClick()
        assertEquals(listOf<LabelChoice>(LabelChoice.None), started)
    }

    @Test
    fun selectedLabelRemovedWhileOpenFallsBackToNoLabel() {
        labels.value = listOf(label(1, "Alpha"), label(2, "Beta"))
        default.value = 2L
        rule.setContent(content())
        clickStart()
        rule.onNodeWithText("Beta").assertIsSelected()
        labels.value = listOf(label(1, "Alpha"))
        rule.waitForIdle()
        rule.onNodeWithText("No label").assertIsSelected()
        inDialog("Start").performClick()
        assertEquals(listOf<LabelChoice>(LabelChoice.None), started)
    }

    @Test
    fun breakStartsImmediatelyWithTheDefaultLabel() {
        labels.value = listOf(label(1, "Alpha"))
        timer.value = TimerState(nextPhase = Phase.SHORT_BREAK)
        rule.setContent(content())
        clickStart()
        assertEquals(listOf<LabelChoice>(LabelChoice.Default), started)
        rule.onNodeWithText("No label").assertDoesNotExistCompat()
    }

    private fun pickShown() = rule.onAllNodes(hasText("No label") and hasAnyAncestor(isDialog()))
        .fetchSemanticsNodes().isNotEmpty()

    @Test
    fun startTappedBeforeTheLabelsLoadOpensThePickOnceTheyHave() {
        // Null holds the list back; setting a value releases it without blocking this thread.
        val loading = MutableStateFlow<List<LabelEntity>?>(null)
        rule.setContent(content(labelFlow = loading.filterNotNull()))
        clickStart()
        assertTrue(started.isEmpty())
        assertFalse(pickShown())
        loading.value = listOf(label(1, "Alpha"))
        rule.waitForIdle()
        pageInDialog("Alpha").assertIsDisplayed()
        assertTrue(started.isEmpty())
        inDialog("Start").performClick()
        assertEquals(listOf<LabelChoice>(LabelChoice.None), started)
    }

    @Test
    fun startTappedBeforeTheLabelsLoadStartsWithTheDefaultWhenThereAreNone() {
        val loading = MutableStateFlow<List<LabelEntity>?>(null)
        rule.setContent(content(labelFlow = loading.filterNotNull()))
        clickStart()
        assertTrue(started.isEmpty())
        loading.value = emptyList()
        rule.waitForIdle()
        assertEquals(listOf<LabelChoice>(LabelChoice.Default), started)
        assertFalse(pickShown())
    }

    @Test
    fun startHeldWhenTheScreenLeavesBeforeLoadingIsDroppedNotReplayed() {
        val loading = MutableStateFlow<List<LabelEntity>?>(null)
        val labelFlow = loading.filterNotNull()
        val screen = content(labelFlow = labelFlow)
        var shown by mutableStateOf(true)
        rule.setContent {
            // Keeps saveable state while the screen is away, so a saveable hold would be replayed and fail.
            val holder = rememberSaveableStateHolder()
            if (shown) holder.SaveableStateProvider("timer") { screen() }
        }
        clickStart()
        assertTrue(started.isEmpty())
        shown = false
        rule.waitForIdle()
        // The second visit loads its labels at once, so a replayed Start would open the pick.
        loading.value = listOf(label(1, "Alpha"))
        shown = true
        rule.waitUntil(10_000) { rule.onAllStart().fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        assertTrue(started.isEmpty())
        rule.onAllNodes(isDialog()).assertCountEquals(0)
    }

    @Test
    fun noActiveLabelsStartsImmediately() {
        rule.setContent(content())
        clickStart()
        assertEquals(listOf<LabelChoice>(LabelChoice.Default), started)
    }

    @Test
    fun dismissSendsNothing() {
        labels.value = listOf(label(1, "Alpha"))
        rule.setContent(content())
        clickStart()
        inDialog("Cancel").performClick()
        rule.waitForIdle()
        assertTrue(started.isEmpty())
        rule.onNodeWithText("No label").assertDoesNotExistCompat()
    }

    @Test
    fun dialogAndPickSurviveRecreation() {
        labels.value = listOf(label(1, "Alpha"), label(2, "Beta"))
        default.value = null
        val tester = StateRestorationTester(rule)
        tester.setContent(content())
        clickStart()
        pageInDialog("Alpha").performClick()
        rule.onNodeWithText("Alpha").assertIsSelected()
        tester.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        rule.onNodeWithText("Alpha").assertIsSelected()
        inDialog("Start").performClick()
        assertEquals(listOf<LabelChoice>(LabelChoice.Chosen(1L)), started)
    }

    @Test
    fun manyLabelsAtLargeFontKeepButtonsOnScreen() {
        labels.value = (1L..20L).map { label(it, "Label number $it") }
        rule.setContent(content(fontScale = 2f))
        clickStart()
        inDialog("Start").assertIsDisplayed()
        rule.pageTo(hasTestTag("screen_title")).assertIsDisplayed()
        rule.pageTo(hasTestTag(TIMER_DIGITS_TAG)).assertIsDisplayed()
        rule.pageTo("Skip").assertIsDisplayed()
    }

    @Test
    fun threeLineLabelFitsTheListAtLargeSystemFont() {
        // The system font scale reaches the dialog window; a LocalDensity override does not.
        RuntimeEnvironment.setFontScale(2f)
        val name = "Label number 20"
        labels.value = listOf(label(1L, name))
        rule.setContent(content())
        clickStart()
        // Measured sizes: bounds in root are clipped by the list, so a cut-off row would still fit.
        val row = pageInDialog(name).fetchSemanticsNode().size.height
        val results = mutableListOf<TextLayoutResult>()
        rule.onNode(hasText(name) and hasAnyAncestor(isDialog()), useUnmergedTree = true).fetchSemanticsNode()
            .config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        assertEquals(3, results.single().lineCount)
        val list = rule.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup) and hasAnyAncestor(isDialog()),
        ).fetchSemanticsNode().size.height
        assertTrue("row height $row must fit the list height $list", row <= list)
        inDialog("Start").assertIsDisplayed()
    }

    @Test
    fun labelListPagesInsteadOfScrolling() {
        labels.value = (1L..20L).map { label(it, "Label number $it") }
        rule.setContent(content(fontScale = 2f))
        clickStart()
        val scrollers = rule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
            useUnmergedTree = true,
        )
        assertTrue(scrollers.fetchSemanticsNodes().isEmpty())
        pageInDialog("Label number 20").performClick()
        inDialog("Start").performClick()
        assertEquals(listOf<LabelChoice>(LabelChoice.Chosen(20L)), started)
    }

    @Test
    fun volumeKeysPageTheLabelList() {
        labels.value = (1L..20L).map { label(it, "Label number $it") }
        rule.setContent(content(fontScale = 2f, keyRouter = EinkPageKeyRouter()))
        clickStart()
        val first = dialogPage()
        val match = Regex("Page 1 of (\\d+)").matchEntire(first.orEmpty())
        assertTrue("Unexpected rail description: $first", match != null)
        val n = match!!.groupValues[1].toInt()
        assertTrue(n >= 2)
        assertTrue(placedInDialog("No label"))

        assertTrue(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals("Page 2 of $n", dialogPage())
        assertFalse(placedInDialog("No label"))

        assertTrue(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_UP))
        assertEquals("Page 1 of $n", dialogPage())
        assertTrue(placedInDialog("No label"))

        // On the first page the key is still consumed, like on other screens.
        assertTrue(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_UP))
        assertEquals("Page 1 of $n", dialogPage())

        repeat(n - 1) { assertTrue(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_DOWN)) }
        assertEquals("Page $n of $n", dialogPage())
        assertTrue(placedInDialog("Label number 20"))
        assertTrue(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals("Page $n of $n", dialogPage())
    }

    @Test
    // A phone-sized screen: the default test screen caps the list so low that three rows page.
    @Config(sdk = [35], qualifiers = "w411dp-h891dp")
    fun volumeKeysChangeTheVolumeWhenTheLabelListFitsOnOnePage() {
        labels.value = listOf(label(1, "Alpha"), label(2, "Beta"))
        rule.setContent(content(keyRouter = EinkPageKeyRouter()))
        clickStart()
        // One page: the dialog shows no page rail.
        assertTrue(
            rule.onAllNodes(hasTestTag(EINK_PAGE_RAIL_TAG) and hasAnyAncestor(isDialog()))
                .fetchSemanticsNodes().isEmpty(),
        )
        assertFalse(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFalse(rule.pressKeyInDialog(KeyEvent.KEYCODE_VOLUME_UP))
        inDialog("Alpha").assertIsDisplayed()
    }

    @Test
    // A phone-sized screen, so the whole pick fits one dialog page.
    @Config(sdk = [35], qualifiers = "w411dp-h891dp")
    fun labelPickKeepsCreationOrder() {
        val container = app.container
        val activeFlow = container.labelDao.observeActive()
        runBlocking {
            container.labelDao.insert(LabelEntity(uuid = "uz", name = "Zeta", createdAt = 1L))
            container.labelDao.insert(LabelEntity(uuid = "ua", name = "Alpha", createdAt = 2L))
            container.labelDao.insert(LabelEntity(uuid = "um", name = "Mid", createdAt = 3L))
        }
        rule.setContent(content(labelFlow = activeFlow))
        rule.waitForIdle()
        clickStart()
        val names = listOf("Zeta", "Alpha", "Mid")
        rule.waitUntil(10_000) {
            names.all { rule.onAllNodes(hasText(it) and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty() }
        }
        names.forEach { assertTrue("$it is on the first dialog page", placedInDialog(it)) }
        val tops = names.map {
            rule.onNode(hasText(it) and hasAnyAncestor(isDialog())).fetchSemanticsNode().boundsInRoot.top
        }
        assertEquals("rows follow creation order, not name order", tops.sorted(), tops)
        assertEquals(3, tops.toSet().size)
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertDoesNotExistCompat() =
    this.assertDoesNotExist()
