package com.elvisgastelum.einkpomodoro.data.labels

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.data.db.LabelDao
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.db.PomodoroDatabase
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LabelRepositoryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = PomodoroDatabase.createInMemory(context)
    private val dao = db.labelDao()
    private val clock = FakeClock(wall = 5_000L)
    private var counter = 0
    private val repository = LabelRepository(dao, clock) { "uuid-${++counter}" }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun rows() = dao.observeAll().first()

    @Test
    fun createTrimsCollapsesAndStoresUuidAndCreatedAt() = runTest {
        val result = repository.create("  Deep \t  work  ")
        val id = (result as LabelWriteResult.Saved).id
        assertEquals(
            listOf(LabelEntity(id = id, uuid = "uuid-1", name = "Deep work", archived = false, createdAt = 5_000L)),
            rows(),
        )
    }

    @Test
    fun createEmptyAndWhitespaceOnlyAreRejected() = runTest {
        assertEquals(LabelWriteResult.EmptyName, repository.create(""))
        assertEquals(LabelWriteResult.EmptyName, repository.create("  \t "))
        assertEquals(emptyList<LabelEntity>(), rows())
    }

    @Test
    fun createDuplicateIgnoringCaseAndWhitespaceIsRejected() = runTest {
        repository.create("Work")
        assertEquals(LabelWriteResult.DuplicateName("Work", archived = false), repository.create("  wORK "))
        assertEquals(listOf("Work"), rows().map { it.name })
    }

    @Test
    fun createWithArchivedLabelNameReportsArchived() = runTest {
        val id = (repository.create("Work") as LabelWriteResult.Saved).id
        repository.archive(id)
        assertEquals(LabelWriteResult.DuplicateName("Work", archived = true), repository.create("work"))
        assertEquals(1, rows().size)
    }

    @Test
    fun renameKeepsIdUuidCreatedAtAndArchived() = runTest {
        val id = (repository.create("Old") as LabelWriteResult.Saved).id
        repository.archive(id)
        clock.advanceBy(1_000L)
        assertEquals(LabelWriteResult.Saved(id), repository.rename(id, " New  name "))
        assertEquals(
            listOf(LabelEntity(id = id, uuid = "uuid-1", name = "New name", archived = true, createdAt = 5_000L)),
            rows(),
        )
    }

    @Test
    fun renameToOwnNameWithDifferentCaseIsSaved() = runTest {
        val id = (repository.create("work") as LabelWriteResult.Saved).id
        assertEquals(LabelWriteResult.Saved(id), repository.rename(id, "WORK"))
        assertEquals(listOf("WORK"), rows().map { it.name })
    }

    @Test
    fun renameToAnotherLabelsNameIsDuplicateAndRowUnchanged() = runTest {
        repository.create("Work")
        val id = (repository.create("Play") as LabelWriteResult.Saved).id
        val before = rows()
        assertEquals(LabelWriteResult.DuplicateName("Work", archived = false), repository.rename(id, "work"))
        assertEquals(before, rows())
    }

    @Test
    fun renameEmptyIsRejected() = runTest {
        val id = (repository.create("Work") as LabelWriteResult.Saved).id
        assertEquals(LabelWriteResult.EmptyName, repository.rename(id, "   "))
        assertEquals(listOf("Work"), rows().map { it.name })
    }

    @Test
    fun renameAndArchiveUnknownIdAreNotFound() = runTest {
        assertEquals(LabelWriteResult.NotFound, repository.rename(99L, "X"))
        assertEquals(LabelWriteResult.NotFound, repository.archive(99L))
        assertEquals(emptyList<LabelEntity>(), rows())
    }

    @Test
    fun archiveHidesFromActiveKeepsInAllAndRestoreBringsBack() = runTest {
        val id = (repository.create("Work") as LabelWriteResult.Saved).id
        assertEquals(LabelWriteResult.Saved(id), repository.archive(id))
        assertEquals(emptyList<LabelEntity>(), dao.observeActive().first())
        assertEquals(listOf(true), rows().map { it.archived })
        assertEquals(LabelWriteResult.Saved(id), repository.restore(id))
        assertEquals(listOf(id), dao.observeActive().first().map { it.id })
        assertEquals(listOf(false), rows().map { it.archived })
    }

    @Test
    fun concurrentCreatesOfSameNameSaveExactlyOne() = runTest {
        val a = async { repository.create("Work") }
        val b = async { repository.create("Work") }
        val results = listOf(a.await(), b.await())
        assertEquals(1, results.count { it is LabelWriteResult.Saved })
        assertEquals(1, results.count { it is LabelWriteResult.DuplicateName })
        assertEquals(1, rows().size)
    }

    @Test
    fun databaseFailureIsWriteFailed() = runTest {
        val id = (repository.create("Work") as LabelWriteResult.Saved).id
        val failing = LabelRepository(ThrowingLabelDao(dao), clock) { "uuid-x" }
        assertEquals(LabelWriteResult.WriteFailed, failing.create("Other"))
        assertEquals(LabelWriteResult.WriteFailed, failing.rename(id, "Renamed"))
        assertEquals(LabelWriteResult.WriteFailed, failing.archive(id))
        assertEquals(listOf("Work"), rows().map { it.name })
        assertEquals(listOf(false), rows().map { it.archived })
    }

    @Test
    fun databaseFailureOnRestoreIsWriteFailed() = runTest {
        val id = (repository.create("Work") as LabelWriteResult.Saved).id
        repository.archive(id)
        val failing = LabelRepository(ThrowingLabelDao(dao), clock) { "uuid-x" }
        assertEquals(LabelWriteResult.WriteFailed, failing.restore(id))
        assertEquals(listOf(true), rows().map { it.archived })
    }
}

/** Delegates reads to [delegate] and throws [SQLiteException] from every write used by labels. */
internal class ThrowingLabelDao(private val delegate: LabelDao) : LabelDao by delegate {
    override suspend fun insert(label: LabelEntity): Long = throw SQLiteException("insert failed")

    override suspend fun update(label: LabelEntity): Int = throw SQLiteException("update failed")

    override suspend fun archive(id: Long): Int = throw SQLiteException("archive failed")

    override suspend fun unarchive(id: Long): Int = throw SQLiteException("unarchive failed")
}
