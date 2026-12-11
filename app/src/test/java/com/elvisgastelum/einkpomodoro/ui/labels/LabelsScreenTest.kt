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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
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
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EINK_PAGE_RAIL_TAG
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.WithFontScale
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

    /**
     * Pages from the first page to the last: each label row shows whole (its Archive button inside
     * the list) on a page, and the new-label field stays displayed and focused on every page. Page
     * steps use the list's page actions, since a short rail shows only a window of dots.
     */
    private fun assertEveryLabelRowShowsWhole(names: List<String>) {
        val list = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown))
        repeat(names.size + 1) { list.performSemanticsAction(SemanticsActions.PageUp) }
        rule.waitForIdle()
        val listBottom = list.getUnclippedBoundsInRoot().bottom
        val shown = mutableSetOf<String>()
        repeat(names.size + 1) {
            for (name in names) {
                val archive = hasContentDescription(str(R.string.labels_archive_cd, name))
                if (!isPlaced(archive)) continue
                rule.onNodeWithText(name).assertIsDisplayed()
                rule.onNodeWithContentDescription(str(R.string.labels_rename_cd, name)).assertIsDisplayed()
                val archiveBottom = rule.onNode(archive).assertIsDisplayed().getUnclippedBoundsInRoot().bottom
                assertTrue("$name's row shows whole", archiveBottom <= listBottom)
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
        // The new-label field also shows "Work" until the write returns, so wait on the row's button.
        rule.waitUntil(5_000) {
            rule.onAllNodesWithContentDescription(str(R.string.labels_archive_cd, "Work"))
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
        waitForDescription(R.string.labels_rename_cd, "Work", present = true)
        rule.onNodeWithContentDescription(str(R.string.labels_rename_cd, "Work")).performClick()
        rule.onNode(hasSetTextAction() and hasContentDescription(str(R.string.labels_name)))
            .performTextReplacement("Study")
        rule.onNodeWithText(str(R.string.labels_save)).performClick()
        rule.waitForIdle()
        waitForText(R.string.labels_rename_title, present = false)
        rule.waitUntil(5_000) {
            rule.onAllNodesWithContentDescription(str(R.string.labels_archive_cd, "Study"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("Study").assertIsDisplayed()
        rule.onNodeWithText("Work").assertDoesNotExist()
        rule.onNodeWithText(str(R.string.labels_rename_title)).assertDoesNotExist()
    }

    @Test
    fun archiveMovesToArchivedAndRestoreBringsItBack() {
        seed("Work")
        show()
        waitForDescription(R.string.labels_archive_cd, "Work", present = true)
        rule.onNodeWithContentDescription(str(R.string.labels_archive_cd, "Work")).performClick()
        waitForDescription(R.string.labels_restore_cd, "Work", present = true)
        rule.onNodeWithText(str(R.string.labels_active_heading))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        goToPageOf(hasContentDescription(str(R.string.labels_restore_cd, "Work")))
        rule.onNodeWithText(str(R.string.labels_archived_heading)).assertExists()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        rule.onNodeWithContentDescription(str(R.string.labels_restore_cd, "Work")).assertExists()
        assertEquals(0, runBlocking { dao.observeActive().first().size })
        assertEquals(1, runBlocking { dao.observeAll().first().size })

        rule.onNodeWithContentDescription(str(R.string.labels_restore_cd, "Work")).performClick()
        waitForDescription(R.string.labels_restore_cd, "Work", present = false)
        rule.onNodeWithText(str(R.string.labels_archived_heading)).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.labels_archive_cd, "Work")).assertExists()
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
    fun largeFontCreateAndArchivePagesToButton() {
        show(fontScale = 2f)
        add("Work")
        rule.waitUntil(5_000) {
            rule.onAllNodesWithContentDescription(str(R.string.labels_archive_cd, "Work")).fetchSemanticsNodes().isNotEmpty()
        }
        goToPageOf(hasContentDescription(str(R.string.labels_archive_cd, "Work")))
        rule.onNodeWithContentDescription(str(R.string.labels_archive_cd, "Work"))
            .assertIsDisplayed()
            .performClick()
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
        waitForDescription(R.string.labels_archive_cd, "Alpha", present = true)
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
        waitForDescription(R.string.labels_archive_cd, "Alpha", present = true)
        assertTrue("the title sits fixed above the field", titleIsAboveField())
        newField.performClick()
        newField.performTextInput("Dr")
        // What a 6-inch phone keeps with the keyboard open (less its 24dp status bar, 48dp navigation
        // bar and ~270dp keyboard) at the narrowest common width: 380dp on a 360x720dp phone...
        height = 380.dp
        rule.waitForIdle()
        newField.assertIsFocused()
        newField.performTextInput("a")
        assertFalse("the title joins the first page below the field", titleIsAboveField())
        assertEveryLabelRowShowsWhole(names)
        // ...and 300dp on a 360x640dp phone.
        height = 300.dp
        rule.waitForIdle()
        newField.assertIsFocused()
        newField.performTextInput("ft")
        rule.onNodeWithText(str(R.string.labels_add)).assertIsDisplayed()
        assertEveryLabelRowShowsWhole(names)
        newField.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("Draft")))
    }

    @Test
    fun normalFontWithShortKeyboardHeightShowsEveryLabelRowWhole() {
        val names = listOf("Alpha", "Bravo", "Charlie")
        names.forEach { seed(it) }
        showInBox { 300.dp }
        waitForDescription(R.string.labels_archive_cd, "Alpha", present = true)
        newField.performClick()
        newField.performTextInput("Draft")
        assertFalse("the title joins the first page below the field", titleIsAboveField())
        assertEveryLabelRowShowsWhole(names)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun largeFontWriteFailureShowsBannerFromAnyPage() {
        listOf("Alpha", "Bravo", "Charlie").forEach { seed(it) }
        var height by mutableStateOf(300.dp)
        showInBox(repo(FailingDao(dao)), fontScale = 2f) { height }
        waitForDescription(R.string.labels_archive_cd, "Alpha", present = true)
        val list = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown))
        // With the keyboard open the header is already on the first page; with it closed the header
        // is fixed until the banner itself moves it there.
        for ((keyboardHeight, headerFixed) in listOf(300.dp to false, 568.dp to true)) {
            height = keyboardHeight
            rule.waitForIdle()
            assertEquals(headerFixed, titleIsAboveField())
            // A failure from the last page, then another while the banner still shows.
            repeat(2) {
                repeat(5) { list.performSemanticsAction(SemanticsActions.PageDown) }
                rule.waitForIdle()
                assertTrue(isPlaced(hasContentDescription(str(R.string.labels_archive_cd, "Charlie"))))
                add("Work")
                // The banner from the first pass is still composed off screen, so wait until the
                // jump has placed it on the page shown.
                rule.waitUntil(5_000) { isPlaced(hasText(str(R.string.labels_error_write))) }
                rule.waitForIdle()
                rule.onNodeWithText(str(R.string.labels_error_write)).assertIsDisplayed()
            }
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
            waitForDescription(R.string.labels_archive_cd, "Work", present = true)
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
        waitForDescription(R.string.labels_archive_cd, "Work", present = true)
        rule.waitForIdle()
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        rule.onNodeWithText("Work").fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
            .action?.invoke(results)
        val style = results.single().layoutInput.style
        assertEquals(EinkTypography.Default.listItem.fontSize, style.fontSize)
        assertEquals(EinkTypography.Default.listItem.lineHeight, style.lineHeight)
        assertEquals(EinkTypography.Default.listItem.fontWeight, style.fontWeight)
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
}
