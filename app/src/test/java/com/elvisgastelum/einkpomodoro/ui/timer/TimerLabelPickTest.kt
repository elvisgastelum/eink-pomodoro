package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
    ): @androidx.compose.runtime.Composable () -> Unit = {
        EinkTheme {
            val body: @androidx.compose.runtime.Composable () -> Unit = {
                TimerScreen(
                    timerState = timer,
                    settings = flowOf(Settings()),
                    clock = FakeClock(),
                    onCommand = { },
                    navigate = { },
                    refreshController = RefreshController { false },
                    activeLabels = labelFlow,
                    defaultLabelId = default,
                    onStart = { started += it },
                )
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
        // The labels load from the database after the dialog opens, so wait for the row first.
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

    @Test
    fun loadingLabelsStartsImmediatelyWithTheDefaultLabel() {
        rule.setContent(content(labelFlow = kotlinx.coroutines.flow.emptyFlow()))
        clickStart()
        assertEquals(listOf<LabelChoice>(LabelChoice.Default), started)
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
        rule.pageTo("Settings").assertIsDisplayed()
        rule.pageTo("Labels").assertIsDisplayed()
        rule.pageTo("Stats").assertIsDisplayed()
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
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertDoesNotExistCompat() =
    this.assertDoesNotExist()
