package com.elvisgastelum.einkpomodoro.ui.labels

import android.content.Context
import android.database.sqlite.SQLiteException
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.db.LabelDao
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.db.PomodoroDatabase
import com.elvisgastelum.einkpomodoro.data.labels.LabelRepository
import com.elvisgastelum.einkpomodoro.data.labels.LabelWriteResult
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EINK_LETTER_RAIL_TAG
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EINK_PAGE_RAIL_TAG
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.WithFontScale
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertMainButtonLook
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertPlainButtonLook
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertWidthFollowsText
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.topEdgePixels
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTypography
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LabelsScreenTest {

    // The v2 rule runs composition coroutines on a StandardTestDispatcher, so a label write that
    // resumes after a Room call is dispatched back to the main thread instead of running, and
    // recomposing, on Room's executor (see roomCallsFromCompositionResumeOnTheMainThread).
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = PomodoroDatabase.createInMemory(context)
    private val dao = db.labelDao()
    private val clock = FakeClock()
    private var counter = 0
    private val routes = mutableListOf<String>()

    @After
    fun tearDown() {
        // Dispose the composition first so its label collector stops querying, then let any
        // in-flight Room query finish before closing the in-memory database.
        rule.activityRule.scenario.moveToState(Lifecycle.State.DESTROYED)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        runBlocking { dao.getById(-1L) }
        db.close()
    }

    private fun repo(labelDao: LabelDao = dao) = LabelRepository(labelDao, clock) { "uuid-${++counter}" }

    private fun show(repository: LabelRepository = repo(), fontScale: Float? = null) {
        rule.setContent {
            EinkTheme {
                if (fontScale != null) {
                    WithFontScale(fontScale) { LabelsContent(repository, navigate = { routes += it }) }
                } else {
                    LabelsContent(repository, navigate = { routes += it })
                }
            }
        }
        rule.waitForIdle()
    }

    /** Shows the screen in a 320dp-wide box of [height] at [fontScale], as on a small phone. */
    private fun showInBox(repository: LabelRepository = repo(), fontScale: Float = 1f, height: () -> Dp) {
        rule.setContent {
            EinkTheme {
                Box(Modifier.size(320.dp, height())) {
                    WithFontScale(fontScale) { LabelsContent(repository, navigate = { routes += it }) }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun str(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    private val newField get() = rule.onNode(hasSetTextAction())

    private fun add(name: String) {
        newField.performTextInput(name)
        rule.onNodeWithText(str(R.string.labels_add)).performClick()
        rule.waitForIdle()
    }

    private fun seed(name: String) = runBlocking { repo().create(name) }

    private fun waitForText(id: Int, present: Boolean) = rule.waitUntil(5_000) {
        rule.onAllNodesWithText(str(id)).fetchSemanticsNodes().isNotEmpty() == present
    }

    private fun waitForDescription(id: Int, name: String, present: Boolean) = rule.waitUntil(5_000) {
        rule.onAllNodesWithContentDescription(str(id, name)).fetchSemanticsNodes().isNotEmpty() == present
    }

    private fun waitForNode(matcher: SemanticsMatcher) = rule.waitUntil(5_000) {
        rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    private fun isPlaced(matcher: SemanticsMatcher): Boolean =
        rule.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false)
            .any { it.layoutInfo.isPlaced }

    /** Taps the rail dots in order until a node matching [matcher] is placed on the current page. */
    private fun goToPageOf(matcher: SemanticsMatcher) {
        rule.waitUntil(5_000) {
            rule.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        var page = 1
        while (!isPlaced(matcher)) {
            val dot = hasContentDescription(str(R.string.designsystem_paged_go_to_page, page))
            if (rule.onAllNodes(dot).fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()) {
                fail("No page holds the node matching: ${matcher.description}")
            }
            rule.onNode(dot).performClick()
            rule.waitForIdle()
            page++
        }
    }

    private fun titleIsAboveField(): Boolean =
        rule.onNodeWithTag("screen_title").getUnclippedBoundsInRoot().top < newField.getUnclippedBoundsInRoot().top

    /** The single clickable row of the label [name]; tapping it opens the label's actions. */
    private fun rowOf(name: String) = hasContentDescription(str(R.string.labels_actions_cd, name))

    private fun inDialog(matcher: SemanticsMatcher) = matcher and hasAnyAncestor(isDialog())

    private fun openActions(name: String) {
        waitForNode(rowOf(name))
        goToPageOf(rowOf(name))
        rule.onNode(rowOf(name)).performClick()
        rule.waitForIdle()
    }

    private fun runAction(name: String, actionCd: Int) {
        openActions(name)
        rule.onNode(inDialog(hasContentDescription(str(actionCd, name)))).performClick()
        rule.waitForIdle()
    }

    /** The open dialog's window height in px. */
    private fun dialogWindowHeight(): Int =
        (rule.onNode(isDialog()).fetchSemanticsNode().root as ViewRootForTest).view.height

    /**
     * Pages the open dialog's body with its page down action until the node matching [matcher] is
     * placed, and asserts it shows whole inside the dialog window. Bounds in root are already
     * clipped by the window, so the node's unclipped bottom is compared.
     */
    private fun pageDialogTo(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        val target = inDialog(matcher)
        var steps = 0
        while (!isPlaced(target)) {
            check(steps++ < 10) { "No page of the dialog holds: ${matcher.description}" }
            rule.onNode(inDialog(SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown)))
                .performSemanticsAction(SemanticsActions.PageDown)
            rule.waitForIdle()
        }
        val node = rule.onNode(target).assertIsDisplayed()
        val semantics = node.fetchSemanticsNode()
        assertTrue(
            "${matcher.description} shows whole in the dialog window",
            semantics.positionInRoot.y + semantics.size.height <= dialogWindowHeight(),
        )
        return node
    }

    private fun dialogCount() = rule.onAllNodes(isDialog()).fetchSemanticsNodes(atLeastOneRootRequired = false).size

    private fun waitForNoDialog() = rule.waitUntil(5_000) { dialogCount() == 0 }

    private fun textLayoutOf(name: String): androidx.compose.ui.text.TextLayoutResult {
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        rule.onNode(hasText(name), useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    /**
     * Pages from the first page to the last: each label row shows whole (the row itself inside
     * the list) on a page, and the new-label field stays displayed and focused on every page. Page
     * steps use the list's page actions, since a short rail shows only a window of dots.
     */
    private fun assertEveryLabelRowShowsWhole(names: List<String>) {
        val list = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown))
        repeat(names.size + 1) { list.performSemanticsAction(SemanticsActions.PageUp) }
        rule.waitForIdle()
        val listBounds = list.getUnclippedBoundsInRoot()
        val shown = mutableSetOf<String>()
        repeat(names.size + 1) {
            for (name in names) {
                val row = rowOf(name)
                if (!isPlaced(row)) continue
                val bounds = rule.onNode(row).assertIsDisplayed().getUnclippedBoundsInRoot()
                assertTrue("$name's row shows whole", bounds.top >= listBounds.top && bounds.bottom <= listBounds.bottom)
                shown += name
            }
            newField.assertIsDisplayed().assertIsFocused()
            list.performSemanticsAction(SemanticsActions.PageDown)
            rule.waitForIdle()
        }
        assertEquals(names.toSet(), shown)
    }

    private fun errorIs(text: String) = SemanticsMatcher("error is '$text'") {
        SemanticsProperties.Error in it.config && it.config[SemanticsProperties.Error] == text
    }

    @Test
    fun createShowsRowAndClearsField() {
        show()
        add("Work")
        // The new-label field also shows "Work" until the write returns, so wait on the row.
        rule.waitUntil(5_000) {
            rule.onAllNodesWithContentDescription(str(R.string.labels_actions_cd, "Work"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitUntil(5_000) { newField.fetchSemanticsNode().config[SemanticsProperties.EditableText].text.isEmpty() }
        rule.onNodeWithText("Work").assertIsDisplayed()
        newField.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        assertEquals(listOf("Work"), runBlocking { dao.observeAll().first().map { it.name } })
    }

    @Test
    fun emptySubmitShowsErrorAndInsertsNothing() {
        show()
        rule.onNodeWithText(str(R.string.labels_add)).performClick()
        rule.waitForIdle()
        waitForNode(errorIs(str(R.string.labels_error_empty)))
        rule.onNode(errorIs(str(R.string.labels_error_empty))).assertExists()
        assertEquals(0, runBlocking { dao.observeAll().first().size })
    }

    @Test
    fun duplicateNameShowsError() {
        seed("Work")
        show()
        add("work")
        waitForNode(errorIs(str(R.string.labels_error_duplicate, "Work")))
        rule.onNode(errorIs(str(R.string.labels_error_duplicate, "Work"))).assertExists()
        assertEquals(1, runBlocking { dao.observeAll().first().size })
    }

    @Test
    fun duplicateOfArchivedNameShowsArchivedError() {
        val id = (seed("Work") as LabelWriteResult.Saved).id
        runBlocking { repo().archive(id) }
        show()
        add("work")
        waitForNode(errorIs(str(R.string.labels_error_duplicate_archived, "Work")))
        rule.onNode(errorIs(str(R.string.labels_error_duplicate_archived, "Work"))).assertExists()
        assertEquals(1, runBlocking { dao.observeAll().first().size })
    }

    @Test
    fun renameViaDialogChangesRow() {
        seed("Work")
        show()
        runAction("Work", R.string.labels_rename_cd)
        rule.onNode(hasSetTextAction() and hasContentDescription(str(R.string.labels_name)))
            .performTextReplacement("Study")
        rule.onNodeWithText(str(R.string.labels_save)).performClick()
        rule.waitForIdle()
        waitForText(R.string.labels_rename_title, present = false)
        waitForNode(rowOf("Study"))
        waitForNoDialog()
        rule.onNodeWithText("Study").assertIsDisplayed()
        rule.onNodeWithText("Work").assertDoesNotExist()
        rule.onNodeWithText(str(R.string.labels_rename_title)).assertDoesNotExist()
        assertTrue(rule.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun archiveMovesToArchivedAndRestoreBringsItBack() {
        seed("Work")
        show()
        runAction("Work", R.string.labels_archive_cd)
        waitForText(R.string.labels_archived_heading, present = true)
        rule.onNodeWithText(str(R.string.labels_active_heading))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        goToPageOf(rowOf("Work"))
        rule.onNodeWithText(str(R.string.labels_archived_heading)).assertExists()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        rule.onNode(rowOf("Work")).assertExists()
        assertEquals(0, runBlocking { dao.observeActive().first().size })
        assertEquals(1, runBlocking { dao.observeAll().first().size })

        // The archived row has no inline Restore button; Restore lives in the actions dialog.
        assertEquals(0, rule.onAllNodes(hasText(str(R.string.labels_restore))).fetchSemanticsNodes().size)
        openActions("Work")
        rule.onNode(inDialog(hasText("Work") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)))
            .assertExists()
        rule.onNode(inDialog(hasContentDescription(str(R.string.labels_restore_cd, "Work")))).assertExists()
        assertEquals(
            0,
            rule.onAllNodes(inDialog(hasContentDescription(str(R.string.labels_archive_cd, "Work"))))
                .fetchSemanticsNodes().size,
        )
        assertEquals(
            0,
            rule.onAllNodes(inDialog(hasContentDescription(str(R.string.labels_rename_cd, "Work"))))
                .fetchSemanticsNodes().size,
        )
        rule.onNode(inDialog(hasContentDescription(str(R.string.labels_restore_cd, "Work")))).performClick()
        rule.waitForIdle()
        waitForText(R.string.labels_archived_heading, present = false)
        rule.onNodeWithText(str(R.string.labels_archived_heading)).assertDoesNotExist()
        assertEquals(1, runBlocking { dao.observeActive().first().size })
        waitForNode(rowOf("Work"))
        waitForNoDialog()
        rule.onNode(rowOf("Work")).assertExists()
        assertEquals(0, dialogCount())
    }

    @Test
    fun longLabelNameAtLargeSystemFontKeepsEveryActionReachable() {
        // The system font scale reaches the dialog window; a LocalDensity override does not.
        RuntimeEnvironment.setFontScale(2f)
        val name = "Quarterly planning and review with the whole product team"
        seed(name)
        show()
        openActions(name)
        assertTrue(
            "the actions dialog pages at 2x font",
            rule.onAllNodes(inDialog(hasTestTag(EINK_PAGE_RAIL_TAG))).fetchSemanticsNodes().isNotEmpty(),
        )
        pageDialogTo(hasContentDescription(str(R.string.labels_rename_cd, name)))
        pageDialogTo(hasText(str(R.string.designsystem_dialog_dismiss)))
        pageDialogTo(hasContentDescription(str(R.string.labels_archive_cd, name))).performClick()
        rule.waitForIdle()
        waitForText(R.string.labels_archived_heading, present = true)
        waitForNoDialog()

        openActions(name)
        pageDialogTo(hasText(str(R.string.designsystem_dialog_dismiss)))
        pageDialogTo(hasContentDescription(str(R.string.labels_restore_cd, name))).performClick()
        rule.waitForIdle()
        waitForText(R.string.labels_archived_heading, present = false)
        assertEquals(1, runBlocking { dao.observeActive().first().size })
    }

    @Test
    fun roomCallsFromCompositionResumeOnTheMainThread() {
        // The screen's writes run in rememberCoroutineScope and resume after a Room call. Resuming on
        // Room's executor let a frame dispose the rename dialog off the main thread, which failed
        // renameViaDialogChangesRow with "Method removeObserver must be called on the main thread".
        val resumedOnMain = CompletableDeferred<Boolean>()
        rule.setContent {
            LaunchedEffect(Unit) {
                dao.getById(-1L)
                resumedOnMain.complete(Looper.myLooper() == Looper.getMainLooper())
            }
        }
        rule.waitUntil(5_000) { resumedOnMain.isCompleted }
        assertTrue("the coroutine resumed off the main thread", runBlocking { resumedOnMain.await() })
    }

    @Test
    fun backButtonNavigatesToTimerAndTitleIsTagged() {
        show()
        rule.onNodeWithTag("screen_title").assertTextEquals(str(R.string.nav_title_labels))
        rule.onNodeWithText(str(R.string.nav_back_to_timer)).performClick()
        assertEquals(listOf(Routes.TIMER), routes)
    }

    @Test
    fun writeFailureShowsBannerAndDismissHidesIt() {
        show(repo(FailingDao(dao)))
        add("Work")
        waitForText(R.string.labels_error_write, present = true)
        rule.onNodeWithText(str(R.string.labels_error_write)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.labels_dismiss)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(str(R.string.labels_error_write)).assertDoesNotExist()
    }

    @Test
    fun emptyStateShownWithoutLabels() {
        show()
        waitForText(R.string.labels_empty, present = true)
        rule.onNodeWithText(str(R.string.labels_empty)).assertIsDisplayed()
    }

    @Test
    fun largeFontCreateAndArchivePagesToRow() {
        show(fontScale = 2f)
        add("Work")
        waitForNode(rowOf("Work"))
        goToPageOf(rowOf("Work"))
        rule.onNode(rowOf("Work")).assertIsDisplayed()
        rule.onNode(rowOf("Work")).performClick()
        rule.waitForIdle()
        rule.onNode(inDialog(hasContentDescription(str(R.string.labels_archive_cd, "Work")))).performClick()
        rule.waitForIdle()
        waitForText(R.string.labels_archived_heading, present = true)
        assertEquals(0, runBlocking { dao.observeActive().first().size })
    }

    @Test
    @Config(qualifiers = "es")
    fun spanishStringsRender() {
        show()
        waitForText(R.string.labels_empty, present = true)
        rule.onNodeWithText("Agregar").assertIsDisplayed()
        rule.onNodeWithText("Aún no hay etiquetas. Agrega una para clasificar tus sesiones de trabajo.")
            .assertIsDisplayed()
    }

    @Test
    fun listPagesWhenItHasTwoOrMorePages() {
        val names = listOf("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot")
        names.forEach { seed(it) }
        show()
        waitForDescription(R.string.labels_actions_cd, "Alpha", present = true)
        rule.waitForIdle()
        rule.onNodeWithTag(EINK_PAGE_RAIL_TAG).assertExists()
        val before = names.filter { isPlaced(hasText(it)) }
        assertTrue("Alpha is placed", "Alpha" in before)
        assertTrue("not all names are placed", before.size < names.size)
        val dot2 = rule.onNodeWithContentDescription(str(R.string.designsystem_paged_go_to_page, 2))
        dot2.performClick()
        rule.waitForIdle()
        assertFalse(isPlaced(hasText("Alpha")))
        assertTrue(names.any { it !in before && isPlaced(hasText(it)) })
        dot2.assertIsSelected()
    }

    @Test
    fun newLabelFieldStaysDisplayedWhenHeightShrinks() {
        seed("Alpha")
        seed("Bravo")
        seed("Charlie")
        var height by mutableStateOf(470.dp)
        rule.setContent {
            EinkTheme {
                Box(Modifier.size(320.dp, height)) {
                    LabelsContent(repo(), navigate = { routes += it })
                }
            }
        }
        rule.waitForIdle()
        newField.performClick()
        newField.performTextInput("Draft")
        // Models the on-screen keyboard: imePadding() shrinks the screen on a device, and Robolectric
        // shows no IME, so shrinking the available height stands in for it.
        height = 260.dp
        rule.waitForIdle()
        newField.assertIsDisplayed().assertIsFocused()
        newField.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("Draft")))
        rule.onNodeWithText(str(R.string.labels_add)).assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun largeFontWithKeyboardKeepsFieldFocusedAndShowsEveryLabelRowWhole() {
        val names = listOf("Alpha", "Bravo", "Charlie")
        names.forEach { seed(it) }
        // A 360x640dp phone with the keyboard closed keeps 568dp (less its 24dp status bar and 48dp
        // navigation bar).
        var height by mutableStateOf(568.dp)
        showInBox(fontScale = 2f) { height }
        waitForDescription(R.string.labels_actions_cd, "Alpha", present = true)
        assertTrue("the title sits fixed above the field", titleIsAboveField())
        newField.performClick()
        newField.performTextInput("Dr")
        // What a 6-inch phone keeps with the keyboard open (less its 24dp status bar, 48dp navigation
        // bar and ~270dp keyboard) at the narrowest common width: 380dp on a 360x720dp phone...
        height = 380.dp
        rule.waitForIdle()
        newField.assertIsFocused()
        newField.performTextInput("a")
        assertTrue("a label row still fits below the field, so the title stays fixed", titleIsAboveField())
        assertEveryLabelRowShowsWhole(names)
        // ...and 300dp on a 360x640dp phone.
        height = 300.dp
        rule.waitForIdle()
        newField.assertIsFocused()
        newField.performTextInput("ft")
        rule.onNodeWithText(str(R.string.labels_add)).assertIsDisplayed()
        assertFalse("the title joins the first page below the field", titleIsAboveField())
        assertEveryLabelRowShowsWhole(names)
        newField.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("Draft")))
    }

    @Test
    fun normalFontWithShortKeyboardHeightShowsEveryLabelRowWhole() {
        val names = listOf("Alpha", "Bravo", "Charlie")
        names.forEach { seed(it) }
        showInBox { 300.dp }
        waitForDescription(R.string.labels_actions_cd, "Alpha", present = true)
        newField.performClick()
        newField.performTextInput("Draft")
        assertTrue("a label row still fits below the field, so the title stays fixed", titleIsAboveField())
        assertEveryLabelRowShowsWhole(names)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun largeFontWriteFailureShowsBannerFromAnyPage() {
        // Enough labels to page in both header states.
        val names = listOf("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot")
        names.forEach { seed(it) }
        var height by mutableStateOf(300.dp)
        showInBox(repo(FailingDao(dao)), fontScale = 2f) { height }
        waitForDescription(R.string.labels_actions_cd, "Alpha", present = true)
        val list = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown))
        // With the keyboard open the header is already on the first page; with it closed the header
        // is fixed until the banner itself moves it there.
        for ((keyboardHeight, headerFixed) in listOf(300.dp to false, 568.dp to true)) {
            height = keyboardHeight
            rule.waitForIdle()
            assertEquals(headerFixed, titleIsAboveField())
            // A failure from the last page, then another while the banner still shows.
            repeat(2) {
                repeat(names.size + 2) { list.performSemanticsAction(SemanticsActions.PageDown) }
                rule.waitForIdle()
                assertTrue(isPlaced(rowOf("Foxtrot")))
                add("Work")
                // The banner from the first pass is still composed off screen, so wait until the
                // jump has placed it on the page shown.
                rule.waitUntil(5_000) { isPlaced(hasText(str(R.string.labels_error_write))) }
                rule.waitForIdle()
                rule.onNodeWithText(str(R.string.labels_error_write)).assertIsDisplayed()
            }
            // At 2x the banner message alone nearly fills a 300dp page, so Dismiss may sit below it
            // while the keyboard is open; closing the keyboard brings it into view.
            height = 568.dp
            rule.waitForIdle()
            rule.onNodeWithText(str(R.string.labels_dismiss)).assertIsDisplayed().performClick()
            waitForText(R.string.labels_error_write, present = false)
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun normalFontKeepsTitleAndBannerFixedAboveField() {
        // A 360x640dp phone with the keyboard closed.
        showInBox(repo(FailingDao(dao))) { 568.dp }
        assertTrue("the title sits fixed above the field", titleIsAboveField())
        add("Work")
        waitForText(R.string.labels_error_write, present = true)
        assertTrue("the title sits fixed above the field", titleIsAboveField())
        assertTrue(
            "the banner sits fixed above the field",
            rule.onNodeWithText(str(R.string.labels_error_write)).getUnclippedBoundsInRoot().top <
                newField.getUnclippedBoundsInRoot().top,
        )
    }

    @Test
    fun addIsDisabledWhileAWriteIsInFlight() {
        val gate = CompletableDeferred<Unit>()
        try {
            show(repo(GatedDao(dao, gate)))
            add("Work")
            rule.onNodeWithText(str(R.string.labels_add)).assertIsNotEnabled()
            gate.complete(Unit)
            waitForDescription(R.string.labels_actions_cd, "Work", present = true)
            rule.waitForIdle()
            rule.onNodeWithText(str(R.string.labels_add)).assertIsEnabled()
        } finally {
            gate.complete(Unit)
        }
    }

    @Test
    fun labelRowsUseLargeListItemText() {
        seed("Work")
        show()
        waitForDescription(R.string.labels_actions_cd, "Work", present = true)
        rule.waitForIdle()
        // The merged row node also carries the text, so read the layout from the unmerged tree.
        val style = textLayoutOf("Work").layoutInput.style
        assertEquals(EinkTypography.Default.listItem.fontSize, style.fontSize)
        assertEquals(EinkTypography.Default.listItem.lineHeight, style.lineHeight)
        assertEquals(EinkTypography.Default.listItem.fontWeight, style.fontWeight)
    }

    @Test
    fun activeLabelRowShowsOnlyMonogramAndNameAndOpensItsActions() {
        seed("Work")
        show()
        waitForNode(rowOf("Work"))
        assertTrue(rule.onAllNodesWithText(str(R.string.labels_rename)).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText(str(R.string.labels_archive)).fetchSemanticsNodes().isEmpty())
        rule.onNode(rowOf("Work"))
            .assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(hasClickAction())
            // The monogram is decorative, so the name is the row's only text.
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(AnnotatedString("Work"))))
        rule.onNode(rowOf("Work")).performClick()
        rule.waitForIdle()

        assertTrue("an actions dialog opens", dialogCount() > 0)
        rule.onNode(inDialog(hasText("Work") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)))
            .assertExists()
        for (cd in listOf(R.string.labels_rename_cd, R.string.labels_archive_cd)) {
            rule.onNode(inDialog(hasContentDescription(str(cd, "Work"))))
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        }
        rule.onNode(inDialog(hasText(str(R.string.designsystem_dialog_dismiss)))).assertExists()
        rule.onNode(inDialog(hasText(str(R.string.designsystem_dialog_dismiss)))).performClick()
        rule.waitForIdle()
        waitForNoDialog()
        assertEquals(1, runBlocking { dao.observeActive().first().size })
        assertEquals("Work", runBlocking { dao.observeActive().first().single().name })
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun longLabelNameWrapsInsteadOfTruncating() {
        val name = "Quarterly planning and review with the whole product team"
        seed(name)
        // A 360x640dp phone with the keyboard closed.
        showInBox { 568.dp }
        waitForNode(rowOf(name))
        val layout = textLayoutOf(name)
        assertTrue("the name wraps onto more lines", layout.lineCount > 1)
        assertFalse("the name is not truncated", layout.hasVisualOverflow)
        rule.onNode(rowOf(name)).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun archiveFailureFromTheDialogShowsTheBanner() {
        seed("Work")
        show(repo(ArchiveFailingDao(dao)))
        runAction("Work", R.string.labels_archive_cd)
        waitForText(R.string.labels_error_write, present = true)
        rule.onNodeWithText(str(R.string.labels_error_write)).assertIsDisplayed()
        waitForNoDialog()
        rule.onNode(rowOf("Work")).assertExists()
        assertEquals(1, runBlocking { dao.observeActive().first().size })
    }

    @Test
    @Config(qualifiers = "es")
    fun spanishRowDescribesItsActions() {
        seed("Trabajo")
        show()
        val row = hasContentDescription("Trabajo, abrir acciones")
        waitForNode(row)
        rule.onNode(row).performClick()
        rule.waitForIdle()
        rule.onNode(inDialog(hasText("Renombrar"))).assertExists()
        rule.onNode(inDialog(hasText("Archivar"))).assertExists()
        rule.onNode(inDialog(hasText("Cancelar"))).assertExists()
    }

    @Test
    fun archiveTappedWhileAnotherWriteRunsKeepsTheDialogOpen() {
        seed("Work")
        val gate = CompletableDeferred<Unit>()
        try {
            show(repo(GatedDao(dao, gate)))
            waitForNode(rowOf("Work"))
            // The new label's insert waits on the gate, so the screen is busy with that write.
            add("Draft")
            runAction("Work", R.string.labels_archive_cd)
            val archive = inDialog(hasContentDescription(str(R.string.labels_archive_cd, "Work")))
            rule.onNode(archive).assertIsDisplayed()
            // Nothing was archived: Work is still the one active label.
            assertEquals(listOf("Work"), runBlocking { dao.observeActive().first().map { it.name } })

            gate.complete(Unit)
            waitForNode(rowOf("Draft"))
            rule.waitForIdle()
            rule.onNode(archive).performClick()
            waitForNoDialog()
            waitForText(R.string.labels_archived_heading, present = true)
            assertEquals(listOf("Draft"), runBlocking { dao.observeActive().first().map { it.name } })
        } finally {
            gate.complete(Unit)
        }
    }

    @Test
    fun actionsDialogShowsTheLabelAsItIsOnceAWriteLands() {
        seed("Work")
        val gate = CompletableDeferred<Unit>()
        try {
            show(repo(ArchiveGatedDao(dao, gate)))
            runAction("Work", R.string.labels_archive_cd)
            waitForNoDialog()
            // Opened again while the archive still waits, the label is active.
            openActions("Work")
            rule.onNode(inDialog(hasContentDescription(str(R.string.labels_archive_cd, "Work")))).assertExists()
            gate.complete(Unit)
            waitForNode(inDialog(hasContentDescription(str(R.string.labels_restore_cd, "Work"))))
            assertTrue(
                rule.onAllNodes(inDialog(hasContentDescription(str(R.string.labels_archive_cd, "Work"))))
                    .fetchSemanticsNodes().isEmpty(),
            )
        } finally {
            gate.complete(Unit)
        }
    }

    private class ArchiveGatedDao(delegate: LabelDao, private val gate: CompletableDeferred<Unit>) :
        LabelDao by delegate {
        private val inner = delegate
        override suspend fun archive(id: Long): Int {
            gate.await()
            return inner.archive(id)
        }
    }

    private class GatedDao(delegate: LabelDao, private val gate: CompletableDeferred<Unit>) :
        LabelDao by delegate {
        private val inner = delegate
        override suspend fun insert(label: LabelEntity): Long {
            gate.await()
            return inner.insert(label)
        }
    }

    private class FailingDao(delegate: LabelDao) : LabelDao by delegate {
        override suspend fun insert(label: LabelEntity): Long = throw SQLiteException("insert failed")
    }

    private class ArchiveFailingDao(delegate: LabelDao) : LabelDao by delegate {
        override suspend fun archive(id: Long): Int = throw SQLiteException("archive failed")
    }

    @Test
    fun addLooksMainAndBackLooksPlain() {
        show()
        goToPageOf(hasText(str(R.string.labels_add)))
        assertMainButtonLook(rule, rule.onNodeWithText(str(R.string.labels_add)), EinkColors.Light)
        goToPageOf(hasText(str(R.string.nav_back_to_timer)))
        assertPlainButtonLook(rule, rule.onNodeWithText(str(R.string.nav_back_to_timer)), EinkColors.Light)
    }

    @Test
    fun addFollowsItsText() {
        show()
        goToPageOf(hasText(str(R.string.labels_add)))
        assertWidthFollowsText(rule, rule.onNodeWithText(str(R.string.labels_add)))
    }

    @Test
    fun addFillTurnsGrayWhileAWriteIsInFlight() {
        val gate = CompletableDeferred<Unit>()
        try {
            show(repo(GatedDao(dao, gate)))
            add("Work")
            goToPageOf(hasText(str(R.string.labels_add)))
            val addButton = rule.onNodeWithText(str(R.string.labels_add))
            addButton.assertIsNotEnabled()
            val edge = topEdgePixels(rule, addButton, 1.dp)
            assertTrue(
                "A disabled main button must be filled with the disabled gray",
                edge.all { it == EinkColors.Light.disabled.toArgb() },
            )
        } finally {
            gate.complete(Unit)
        }
    }

    /**
     * The order in which the rows of [names] appear in the list: from the first page, each page's
     * placed rows top to bottom, using the list's page actions (a single page has none).
     */
    private fun listedOrder(names: List<String>): List<String> {
        val pager = SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown)
        fun pages() = rule.onAllNodes(pager).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        if (pages()) {
            repeat(names.size + 1) { rule.onNode(pager).performSemanticsAction(SemanticsActions.PageUp) }
            rule.waitForIdle()
        }
        val order = mutableListOf<String>()
        repeat(names.size + 1) {
            val onPage = names.filter { isPlaced(rowOf(it)) }
                .sortedBy { rule.onNode(rowOf(it)).fetchSemanticsNode().boundsInRoot.top }
            order += onPage.filter { it !in order }
            if (!pages()) return order
            rule.onNode(pager).performSemanticsAction(SemanticsActions.PageDown)
            rule.waitForIdle()
        }
        return order
    }

    private fun seedLetterLabels() {
        listOf(
            "Delta", "alpha", "Bravo", "Echo", "Hotel", "harbor", "Foxtrot", "Avocado", "Dune", "Ember", "25 min",
        ).forEach { seed(it) }
        val zulu = (seed("Zulu") as LabelWriteResult.Saved).id
        runBlocking { dao.archive(zulu) }
    }

    private fun letterCd(letter: String) = str(R.string.labels_letter_cd, letter)

    private fun letterNode(letter: String) = hasContentDescription(letterCd(letter))

    private fun hasLetter(letter: String) =
        rule.onAllNodes(letterNode(letter)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

    private fun showLetterLabels() {
        seedLetterLabels()
        show()
        waitForDescription(R.string.labels_actions_cd, "alpha", present = true)
        waitForNode(hasTestTag(EINK_LETTER_RAIL_TAG))
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun labelsAreListedAToZIgnoringCase() {
        listOf("banana", "Cherry", "apple", "Date").forEach { seed(it) }
        val zulu = (seed("zulu") as LabelWriteResult.Saved).id
        val mike = (seed("Mike") as LabelWriteResult.Saved).id
        runBlocking {
            dao.archive(zulu)
            dao.archive(mike)
        }
        show()
        waitForNode(rowOf("apple"))
        val names = listOf("banana", "Cherry", "apple", "Date", "zulu", "Mike")
        assertEquals(listOf("apple", "banana", "Cherry", "Date", "Mike", "zulu"), listedOrder(names))
        assertEquals(names, runBlocking { dao.observeAll().first().map { it.name } })
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun letterRailShowsOnlyLettersThatActiveLabelsStartWith() {
        showLetterLabels()
        for (letter in listOf("A", "B", "D", "E", "F", "H")) {
            assertTrue("letter $letter shows", hasLetter(letter))
        }
        rule.onNode(hasContentDescription(str(R.string.labels_letter_other_cd))).assertExists()
        for (letter in listOf("C", "G", "Z")) {
            assertFalse("letter $letter is absent", hasLetter(letter))
        }
        val letterRail = rule.onNodeWithTag(EINK_LETTER_RAIL_TAG).fetchSemanticsNode().boundsInRoot
        val pageRail = rule.onNodeWithTag(EINK_PAGE_RAIL_TAG).fetchSemanticsNode().boundsInRoot
        assertEquals(pageRail.left, letterRail.right, 1f)
        assertTrue(
            "the rails overlap vertically",
            letterRail.top < pageRail.bottom && pageRail.top < letterRail.bottom,
        )
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun tappingALetterShowsThePageWithItsFirstLabelInstantly() {
        showLetterLabels()
        assertTrue(isPlaced(rowOf("alpha")))
        rule.mainClock.autoAdvance = false
        try {
            rule.onNode(letterNode("H")).performClick()
            rule.mainClock.advanceTimeByFrame()
            assertTrue("harbor shows after one frame", isPlaced(rowOf("harbor")))
            assertFalse("alpha is off the page", isPlaced(rowOf("alpha")))
            rule.onNode(letterNode("A")).performClick()
            rule.mainClock.advanceTimeByFrame()
            assertTrue("alpha shows after one frame", isPlaced(rowOf("alpha")))
            assertFalse("harbor is off the page", isPlaced(rowOf("harbor")))
        } finally {
            rule.mainClock.autoAdvance = true
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "es-w320dp-h640dp")
    fun lettersAreReadableInSpanish() {
        showLetterLabels()
        rule.onNode(hasContentDescription("Ir a las etiquetas que empiezan con A"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        rule.onNode(hasContentDescription("Ir a las etiquetas que empiezan con otro carácter")).assertExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun letterRailHidesWhileTheListFitsOnOnePage() {
        seed("Alpha")
        seed("Bravo")
        show()
        waitForNode(rowOf("Alpha"))
        waitForNode(rowOf("Bravo"))
        rule.onAllNodes(hasTestTag(EINK_LETTER_RAIL_TAG)).assertCountEquals(0)
        rule.onAllNodes(hasTestTag(EINK_PAGE_RAIL_TAG)).assertCountEquals(0)
    }
}
