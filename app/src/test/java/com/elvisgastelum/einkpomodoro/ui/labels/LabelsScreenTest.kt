package com.elvisgastelum.einkpomodoro.ui.labels

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.db.LabelDao
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.db.PomodoroDatabase
import com.elvisgastelum.einkpomodoro.data.labels.LabelRepository
import com.elvisgastelum.einkpomodoro.data.labels.LabelWriteResult
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.WithFontScale
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import android.os.Looper
import androidx.lifecycle.Lifecycle
import org.junit.After
import org.robolectric.Shadows
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LabelsScreenTest {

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
        rule.onNodeWithContentDescription(str(R.string.labels_archive_cd, "Work")).performClick()
        waitForDescription(R.string.labels_restore_cd, "Work", present = true)
        rule.onNodeWithText(str(R.string.labels_active_heading))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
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
    fun largeFontCreateAndArchiveScrollsToButton() {
        show(fontScale = 2f)
        add("Work")
        rule.waitUntil(5_000) {
            rule.onAllNodesWithContentDescription(str(R.string.labels_archive_cd, "Work")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription(str(R.string.labels_archive_cd, "Work"))
            .performScrollTo()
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

    private class FailingDao(delegate: LabelDao) : LabelDao by delegate {
        override suspend fun insert(label: LabelEntity): Long = throw SQLiteException("insert failed")
    }
}
