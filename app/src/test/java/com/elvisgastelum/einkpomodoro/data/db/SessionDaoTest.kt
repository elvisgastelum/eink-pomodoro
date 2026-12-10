package com.elvisgastelum.einkpomodoro.data.db

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionDaoTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = PomodoroDatabase.createInMemory(context)
    private val sessions = db.sessionDao()
    private val labels = db.labelDao()

    @After
    fun tearDown() {
        db.close()
    }

    private fun session(
        uuid: String,
        startWall: Long = 1_000L,
        phase: SessionPhase = SessionPhase.WORK,
        status: SessionStatus = SessionStatus.COMPLETED,
        labelId: Long? = null,
    ) = SessionEntity(
        uuid = uuid,
        phase = phase,
        status = status,
        startWall = startWall,
        endWall = startWall + 500L,
        plannedMs = 1_500_000L,
        focusedMs = 1_400_000L,
        cycleIndex = 3,
        labelId = labelId,
    )

    @Test
    fun insertRoundTripsEveryFieldAndEnumValue() = runTest {
        var n = 0L
        for (phase in SessionPhase.entries) {
            for (status in SessionStatus.entries) {
                n++
                val s = session("u$n", startWall = n * 10, phase = phase, status = status)
                val id = sessions.insert(s)
                assertEquals(s.copy(id = id), sessions.findByUuid("u$n"))
            }
        }
        assertEquals(12, sessions.getInRange(0L, 10_000L).size)
    }

    @Test
    fun insertRoundTripsLabelAndCycleIndex() = runTest {
        val labelId = labels.insert(LabelEntity(uuid = "l1", name = "A", createdAt = 1L))
        val id = sessions.insert(session("u1", labelId = labelId))
        val read = sessions.findByUuid("u1")!!
        assertEquals(id, read.id)
        assertEquals(labelId, read.labelId)
        assertEquals(3, read.cycleIndex)
        assertEquals(1_500_000L, read.plannedMs)
        assertEquals(1_400_000L, read.focusedMs)
        assertEquals(1_500L, read.endWall)
    }

    @Test
    fun dateRangeIsHalfOpenAndOrderedByStart() = runTest {
        sessions.insert(session("late", startWall = 150L))
        sessions.insert(session("at-to", startWall = 200L))
        sessions.insert(session("before", startWall = 99L))
        sessions.insert(session("at-from", startWall = 100L))

        val expected = listOf("at-from", "late")
        assertEquals(expected, sessions.getInRange(100L, 200L).map { it.uuid })
        assertEquals(expected, sessions.observeInRange(100L, 200L).first().map { it.uuid })
    }

    @Test
    fun labelFilterSelectsOnlyThatLabelAndNullSelectsUnlabeled() = runTest {
        val a = labels.insert(LabelEntity(uuid = "la", name = "A", createdAt = 1L))
        val b = labels.insert(LabelEntity(uuid = "lb", name = "B", createdAt = 2L))
        sessions.insert(session("a1", startWall = 100L, labelId = a))
        sessions.insert(session("b1", startWall = 110L, labelId = b))
        sessions.insert(session("n1", startWall = 120L))
        sessions.insert(session("a-out", startWall = 500L, labelId = a))

        assertEquals(listOf("a1"), sessions.getInRangeForLabel(0L, 200L, a).map { it.uuid })
        assertEquals(listOf("a1"), sessions.observeInRangeForLabel(0L, 200L, a).first().map { it.uuid })
        assertEquals(listOf("n1"), sessions.getInRangeForLabel(0L, 200L, null).map { it.uuid })
        assertEquals(listOf("n1"), sessions.observeInRangeForLabel(0L, 200L, null).first().map { it.uuid })
    }

    @Test
    fun findByUuidUnknownIsNull() = runTest {
        sessions.insert(session("u1"))
        assertEquals("u1", sessions.findByUuid("u1")!!.uuid)
        assertNull(sessions.findByUuid("missing"))
    }

    @Test
    fun insertIgnoreDuplicateUuidReturnsMinusOneAndKeepsOriginal() = runTest {
        val id = sessions.insertIgnore(session("u1", status = SessionStatus.COMPLETED))
        assertEquals(true, id > 0)
        assertEquals(-1L, sessions.insertIgnore(session("u1", status = SessionStatus.SKIPPED)))
        assertEquals(SessionStatus.COMPLETED, sessions.findByUuid("u1")!!.status)
        assertEquals(1, sessions.getInRange(0L, 10_000L).size)
    }

    @Test
    fun archivingLabelKeepsSessionsQueryableByLabelId() = runTest {
        val a = labels.insert(LabelEntity(uuid = "la", name = "A", createdAt = 1L))
        sessions.insert(session("a1", labelId = a))
        labels.archive(a)
        assertEquals(listOf("a1"), sessions.getInRangeForLabel(0L, 10_000L, a).map { it.uuid })
    }
}
