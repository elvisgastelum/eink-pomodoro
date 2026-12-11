package com.elvisgastelum.einkpomodoro.data.db

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LabelDaoTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = PomodoroDatabase.createInMemory(context)
    private val dao = db.labelDao()

    @After
    fun tearDown() {
        db.close()
    }

    private fun label(uuid: String, name: String = "Deep work", createdAt: Long = 1_000L) =
        LabelEntity(uuid = uuid, name = name, createdAt = createdAt)

    @Test
    fun insertThenGetByIdRoundTripsAllFields() = runTest {
        val id = dao.insert(label("u1", "Reading", 1_234L))
        assertEquals(LabelEntity(id = id, uuid = "u1", name = "Reading", archived = false, createdAt = 1_234L), dao.getById(id))
        assertEquals(listOf(id), dao.observeAll().first().map { it.id })
    }

    @Test
    fun updateChangesName() = runTest {
        val id = dao.insert(label("u1", "Old"))
        val updated = dao.update(dao.getById(id)!!.copy(name = "New"))
        assertEquals(1, updated)
        assertEquals("New", dao.getById(id)!!.name)
        assertEquals(1, dao.observeAll().first().size)
    }

    @Test
    fun archiveHidesFromActiveButKeepsInAllAndUnarchiveRestores() = runTest {
        val id = dao.insert(label("u1"))
        val other = dao.insert(label("u2", createdAt = 2_000L))

        assertEquals(1, dao.archive(id))
        assertEquals(true, dao.getById(id)!!.archived)
        assertEquals(listOf(other), dao.observeActive().first().map { it.id })
        assertEquals(listOf(id, other), dao.observeAll().first().map { it.id })

        assertEquals(1, dao.unarchive(id))
        assertEquals(false, dao.getById(id)!!.archived)
        assertEquals(listOf(id, other), dao.observeActive().first().map { it.id })
    }

    @Test
    fun getByIdUnknownIsNull() = runTest {
        assertNull(dao.getById(999L))
    }

    @Test
    fun findByUuid() = runTest {
        val id = dao.insert(label("u1"))
        assertEquals(id, dao.findByUuid("u1")!!.id)
        assertNull(dao.findByUuid("missing"))
    }

    @Test
    fun insertIgnoreDuplicateUuidReturnsMinusOneAndKeepsOriginal() = runTest {
        val id = dao.insertIgnore(label("u1", "Original"))
        assertEquals(true, id > 0)
        assertEquals(-1L, dao.insertIgnore(label("u1", "Other")))
        assertEquals("Original", dao.findByUuid("u1")!!.name)
        assertEquals(1, dao.observeAll().first().size)
    }

    @Test
    fun plainInsertDuplicateUuidThrows() = runTest {
        dao.insert(label("u1"))
        assertThrows(SQLiteConstraintException::class.java) {
            kotlinx.coroutines.runBlocking { dao.insert(label("u1", "Dup")) }
        }
        assertEquals(1, dao.observeAll().first().size)
    }

    @Test
    fun observeAllAndObserveActiveKeepCreationOrderNotNameOrder() = runTest {
        dao.insert(label("u1", "Zeta", 1_000L))
        dao.insert(label("u2", "alpha", 2_000L))
        dao.insert(label("u3", "Mid", 3_000L))
        assertEquals(listOf("Zeta", "alpha", "Mid"), dao.observeAll().first().map { it.name })
        assertEquals(listOf("Zeta", "alpha", "Mid"), dao.observeActive().first().map { it.name })
    }
}
