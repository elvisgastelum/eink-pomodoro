package com.elvisgastelum.einkpomodoro.data.portability

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.db.PomodoroDatabase
import com.elvisgastelum.einkpomodoro.data.db.SessionDao
import com.elvisgastelum.einkpomodoro.data.db.SessionEntity
import com.elvisgastelum.einkpomodoro.data.db.SessionPhase
import com.elvisgastelum.einkpomodoro.data.db.SessionStatus
import com.elvisgastelum.einkpomodoro.data.settings.DisplayCadence
import com.elvisgastelum.einkpomodoro.data.settings.DoubleTapAction
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.data.settings.SettingsRepository
import com.elvisgastelum.einkpomodoro.data.settings.ThemeMode
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DataPortabilityTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clock = FakeClock(wall = 9_000L)

    private val dbA = PomodoroDatabase.createInMemory(context)
    private val dbB = PomodoroDatabase.createInMemory(context)
    private val settingsA = SettingsRepository(dataStore("a.preferences_pb"))
    private val settingsB = SettingsRepository(dataStore("b.preferences_pb"))
    private val portabilityA = DataPortability(dbA.labelDao(), dbA.sessionDao(), settingsA, clock)
    private val portabilityB = DataPortability(dbB.labelDao(), dbB.sessionDao(), settingsB, clock)

    @After
    fun tearDown() {
        dbA.close()
        dbB.close()
        scope.cancel()
    }

    private fun dataStore(name: String): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, name) })

    private suspend fun labelsB() = dbB.labelDao().observeAll().first()
    private suspend fun sessionsB() = dbB.sessionDao().getInRange(Long.MIN_VALUE, Long.MAX_VALUE)

    private fun session(
        uuid: String,
        labelId: Long? = null,
        start: Long = 1_000L,
        focused: Long = 1_500L,
    ) = SessionEntity(
        uuid = uuid,
        phase = SessionPhase.WORK,
        status = SessionStatus.COMPLETED,
        startWall = start,
        endWall = start + 2_000L,
        plannedMs = 2_000L,
        focusedMs = focused,
        cycleIndex = 2,
        labelId = labelId,
    )

    private suspend fun importText(text: String): ImportResult =
        portabilityB.import(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))

    private suspend fun assertNothingWritten() {
        assertEquals(emptyList<LabelEntity>(), labelsB())
        assertEquals(emptyList<SessionEntity>(), sessionsB())
        assertEquals(Settings.DEFAULT, settingsB.settings.first())
    }

    @Test
    fun roundTripRemapsLabelIdsAndSettings() = runTest {
        val labelDaoA = dbA.labelDao()
        val deep = labelDaoA.insert(LabelEntity(uuid = "l-deep", name = "Deep work", createdAt = 10L))
        val admin = labelDaoA.insert(LabelEntity(uuid = "l-admin", name = "Admin", archived = true, createdAt = 20L))
        val reading = labelDaoA.insert(LabelEntity(uuid = "l-reading", name = "Reading", createdAt = 30L))
        dbA.sessionDao().insert(session("s1", labelId = deep, start = 1_000L))
        dbA.sessionDao().insert(session("s2", labelId = null, start = 5_000L))
        dbA.sessionDao().insert(session("s3", labelId = admin, start = 9_000L).copy(status = SessionStatus.SKIPPED))
        settingsA.setWorkMinutes(30)
        settingsA.setShortBreakMinutes(7)
        settingsA.setLongBreakMinutes(20)
        settingsA.setLongBreakInterval(3)
        settingsA.setDisplayCadence(DisplayCadence.PerSecond)
        settingsA.setTheme(ThemeMode.Dark)
        settingsA.setKeepScreenOn(true)
        settingsA.setSoundEnabled(false)
        settingsA.setVibrationEnabled(false)
        settingsA.setFullScreenAlertEnabled(false)
        settingsA.setAutoStartEnabled(true)
        settingsA.setLastUsedLabelId(reading)
        settingsA.setOnboardingDone(true)

        // B already holds an unrelated label, so Room ids differ between the two databases.
        val other = dbB.labelDao().insert(LabelEntity(uuid = "l-other", name = "Other", createdAt = 1L))

        val out = ByteArrayOutputStream()
        assertEquals(ExportResult.Exported(labelCount = 3, sessionCount = 3), portabilityA.export(out))
        val result = portabilityB.import(ByteArrayInputStream(out.toByteArray()))
        assertEquals(
            ImportResult.Imported(labelsAdded = 3, labelsMerged = 0, sessionsAdded = 3, sessionsSkipped = 0),
            result,
        )

        val labels = labelsB()
        assertEquals(setOf("l-other", "l-deep", "l-admin", "l-reading"), labels.map { it.uuid }.toSet())
        val byUuid = labels.associateBy { it.uuid }
        assertEquals(other, byUuid.getValue("l-other").id)
        assertTrue(byUuid.getValue("l-deep").id != deep)
        assertEquals(LabelEntity(byUuid.getValue("l-admin").id, "l-admin", "Admin", true, 20L), byUuid.getValue("l-admin"))
        assertEquals("Deep work", byUuid.getValue("l-deep").name)

        val sessions = sessionsB().associateBy { it.uuid }
        assertEquals(byUuid.getValue("l-deep").id, sessions.getValue("s1").labelId)
        assertEquals(null, sessions.getValue("s2").labelId)
        assertEquals(byUuid.getValue("l-admin").id, sessions.getValue("s3").labelId)
        assertEquals(SessionStatus.SKIPPED, sessions.getValue("s3").status)
        assertEquals(session("s1").copy(id = sessions.getValue("s1").id, labelId = byUuid.getValue("l-deep").id), sessions.getValue("s1"))

        val imported = settingsB.settings.first()
        val expected = settingsA.settings.first().copy(
            lastUsedLabelId = byUuid.getValue("l-reading").id,
            onboardingDone = false,
        )
        assertEquals(expected, imported)
        assertTrue(byUuid.getValue("l-reading").id != reading)
    }

    @Test
    fun importingTheSameFileTwiceAddsNothingTheSecondTime() = runTest {
        val deep = dbA.labelDao().insert(LabelEntity(uuid = "l-deep", name = "Deep work", createdAt = 10L))
        dbA.sessionDao().insert(session("s1", labelId = deep))
        val out = ByteArrayOutputStream()
        portabilityA.export(out)

        val first = portabilityB.import(ByteArrayInputStream(out.toByteArray()))
        val second = portabilityB.import(ByteArrayInputStream(out.toByteArray()))

        assertEquals(ImportResult.Imported(1, 0, 1, 0), first)
        assertEquals(ImportResult.Imported(labelsAdded = 0, labelsMerged = 0, sessionsAdded = 0, sessionsSkipped = 1), second)
        assertEquals(1, labelsB().size)
        assertEquals(1, sessionsB().size)
    }

    @Test
    fun unsupportedVersionWritesNothing() = runTest {
        assertEquals(ImportResult.UnsupportedVersion(2), importText(json(version = 2)))
        assertNothingWritten()
    }

    @Test
    fun validSampleImports() = runTest {
        assertEquals(ImportResult.Imported(1, 0, 1, 0), importText(json()))
    }

    @Test
    fun malformedInputIsInvalidAndWritesNothing() = runTest {
        val valid = json()
        val cases = mapOf(
            "not json" to "hello",
            "truncated" to valid.take(valid.length / 2),
            "array" to "[1,2,3]",
            "empty" to "",
            "missing version" to valid.replace("\"schemaVersion\":1,", ""),
            "string version" to valid.replace("\"schemaVersion\":1", "\"schemaVersion\":\"1\""),
            "missing sessions" to json(sessions = null),
            "unknown enum" to valid.replace("\"WORK\"", "\"NAP\""),
            "unknown status" to valid.replace("\"COMPLETED\"", "\"DONE\""),
            "zero planned" to valid.replace("\"plannedMs\":2000", "\"plannedMs\":0"),
            "negative focused" to valid.replace("\"focusedMs\":1500", "\"focusedMs\":-1"),
            "zero work minutes" to valid.replace("\"workMinutes\":30", "\"workMinutes\":0"),
            "unknown theme" to valid.replace("\"Dark\"", "\"Purple\""),
            "unknown label uuid" to valid.replace("\"labelUuid\":\"l1\"", "\"labelUuid\":\"nope\""),
            "unknown last used" to valid.replace("\"lastUsedLabelUuid\":\"l1\"", "\"lastUsedLabelUuid\":\"nope\""),
            "end before start" to valid.replace("\"endWall\":3000", "\"endWall\":10"),
            "negative cycle" to valid.replace("\"cycleIndex\":2", "\"cycleIndex\":-1"),
            "blank label name" to valid.replace("\"name\":\"Deep work\"", "\"name\":\"  \""),
            "blank session uuid" to valid.replace("\"uuid\":\"s1\"", "\"uuid\":\" \""),
            "duplicate session uuid" to json(sessions = "[${SESSION},${SESSION}]"),
            "duplicate label uuid" to json(labels = "[${LABEL},${LABEL}]"),
        )
        for ((name, text) in cases) {
            assertEquals("case: $name", ImportResult.Invalid, importText(text))
        }
        assertNothingWritten()
    }

    @Test
    fun invalidUtf8IsInvalid() = runTest {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00, 0x7B)
        assertEquals(ImportResult.Invalid, portabilityB.import(ByteArrayInputStream(bytes)))
        assertNothingWritten()
    }

    @Test
    fun unknownKeysAreIgnored() = runTest {
        val text = json().replace("\"labels\":", "\"extra\":{\"a\":1},\"labels\":")
        assertEquals(ImportResult.Imported(1, 0, 1, 0), importText(text))
    }

    @Test
    fun oversizedInputIsTooLargeWithoutReadingItAll() = runTest {
        val read = AtomicInteger()
        val endless = object : InputStream() {
            override fun read(): Int {
                read.incrementAndGet()
                return 'a'.code
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                read.addAndGet(len)
                b.fill('a'.code.toByte(), off, off + len)
                return len
            }
        }
        assertEquals(ImportResult.TooLarge, portabilityB.import(endless))
        assertTrue(read.get() <= MAX_IMPORT_BYTES + 64 * 1024)
        assertNothingWritten()
    }

    @Test
    fun nameConflictMergesIntoExistingLabelIncludingArchived() = runTest {
        val existing = dbB.labelDao().insert(LabelEntity(uuid = "mine", name = "Deep  Work", createdAt = 1L))
        val archived = dbB.labelDao().insert(LabelEntity(uuid = "old", name = "Admin", archived = true, createdAt = 2L))
        val labels = """[
            {"uuid":"l1","name":"deep work","archived":false,"createdAt":10},
            {"uuid":"l2","name":" ADMIN ","archived":false,"createdAt":11},
            {"uuid":"l3","name":"Fresh","archived":false,"createdAt":12},
            {"uuid":"l4","name":"fresh","archived":true,"createdAt":13}
        ]"""
        val sessions = """[
            ${sessionJson("s1", "l1")}, ${sessionJson("s2", "l2")}, ${sessionJson("s3", "l4")}
        ]"""
        val result = importText(json(labels = labels, sessions = sessions))

        assertEquals(ImportResult.Imported(labelsAdded = 1, labelsMerged = 3, sessionsAdded = 3, sessionsSkipped = 0), result)
        val all = labelsB()
        assertEquals(listOf("Deep  Work", "Admin", "Fresh"), all.map { it.name })
        val fresh = all.single { it.name == "Fresh" }
        val byUuid = sessionsB().associateBy { it.uuid }
        assertEquals(existing, byUuid.getValue("s1").labelId)
        assertEquals(archived, byUuid.getValue("s2").labelId)
        assertEquals(fresh.id, byUuid.getValue("s3").labelId)
        assertEquals(true, all.single { it.uuid == "old" }.archived)
    }

    @Test
    fun existingLabelWithSameUuidIsReusedAndNeverModified() = runTest {
        val mine = dbB.labelDao().insert(LabelEntity(uuid = "l1", name = "Renamed", createdAt = 1L))
        val result = importText(json())
        assertEquals(ImportResult.Imported(0, 0, 1, 0), result)
        assertEquals(listOf(LabelEntity(mine, "l1", "Renamed", false, 1L)), labelsB())
        assertEquals(mine, sessionsB().single().labelId)
    }

    @Test
    fun existingSessionWithSameUuidIsNotOverwritten() = runTest {
        dbB.sessionDao().insert(session("s1", focused = 42L))
        val result = importText(json())
        assertEquals(ImportResult.Imported(1, 0, 0, 1), result)
        assertEquals(42L, sessionsB().single().focusedMs)
    }

    @Test
    fun failingSettingWriteRollsBackDatabaseAndRestoresSettings() = runTest {
        val inner = dataStore("c.preferences_pb")
        val failing = FailingDataStore(inner, failOnCall = 3)
        val settingsC = SettingsRepository(failing)
        settingsC.setWorkMinutes(11)
        val before = settingsC.settings.first()
        failing.calls.set(0)
        val portability = DataPortability(dbB.labelDao(), dbB.sessionDao(), settingsC, clock)

        val result = portability.import(ByteArrayInputStream(json().toByteArray()))

        assertEquals(ImportResult.WriteFailed, result)
        assertEquals(emptyList<LabelEntity>(), labelsB())
        assertEquals(emptyList<SessionEntity>(), sessionsB())
        assertEquals(before, settingsC.settings.first())
    }

    @Test
    fun settingsAboveStepperDefaultsRoundTrip() = runTest {
        settingsA.setWorkMinutes(200)
        settingsA.setLongBreakInterval(13)
        val out = ByteArrayOutputStream()
        portabilityA.export(out)

        val result = portabilityB.import(ByteArrayInputStream(out.toByteArray()))

        assertEquals(ImportResult.Imported(0, 0, 0, 0), result)
        val imported = settingsB.settings.first()
        assertEquals(200, imported.workMinutes)
        assertEquals(13, imported.longBreakInterval)
    }

    @Test
    fun databaseFailureAfterSettingsAppliedRestoresSettingsAndDatabase() = runTest {
        settingsB.setWorkMinutes(11)
        val before = settingsB.settings.first()
        val realDao = dbB.sessionDao()
        val failingDao = object : SessionDao by realDao {
            override suspend fun runInTransaction(block: suspend () -> Unit) {
                realDao.runInTransaction {
                    block()
                    throw IllegalStateException("commit failed")
                }
            }
        }
        val portability = DataPortability(dbB.labelDao(), failingDao, settingsB, clock)

        val result = portability.import(ByteArrayInputStream(json().toByteArray()))

        assertEquals(ImportResult.WriteFailed, result)
        assertEquals(emptyList<LabelEntity>(), labelsB())
        assertEquals(emptyList<SessionEntity>(), sessionsB())
        assertEquals(before, settingsB.settings.first())
    }

    @Test
    fun exportToFailingStreamIsFailed() = runTest {
        dbA.labelDao().insert(LabelEntity(uuid = "l1", name = "A", createdAt = 1L))
        val out = object : OutputStream() {
            override fun write(b: Int) = throw IOException("disk full")
        }
        assertEquals(ExportResult.Failed, portabilityA.export(out))
    }

    @Test
    fun importFromFailingStreamIsReadFailed() = runTest {
        val input = object : InputStream() {
            override fun read(): Int = throw IOException("gone")
        }
        assertEquals(ImportResult.ReadFailed, portabilityB.import(input))
        assertNothingWritten()
    }

    @Test
    fun exportedJsonCarriesVersionAndHasNoOnboardingFlag() = runTest {
        settingsA.setOnboardingDone(true)
        val out = ByteArrayOutputStream()
        portabilityA.export(out)
        val text = out.toString(Charsets.UTF_8)
        assertTrue(text.contains("\"schemaVersion\":1"))
        assertTrue(!text.contains("onboarding"))
        assertTrue(!text.contains("lastUsedLabelId"))
    }

    @Test
    fun exportCarriesTheDoubleTapActionKey() = runTest {
        settingsA.setDoubleTapAction(DoubleTapAction.OpenStats)
        val out = ByteArrayOutputStream()
        portabilityA.export(out)
        val root = Json.parseToJsonElement(out.toString(Charsets.UTF_8)).jsonObject
        val settings = root.getValue("settings").jsonObject
        assertEquals("open_stats", settings.getValue("doubleTapAction").jsonPrimitive.content)
    }

    @Test
    fun doubleTapActionRoundTrips() = runTest {
        settingsA.setDoubleTapAction(DoubleTapAction.OpenLabels)
        val out = ByteArrayOutputStream()
        portabilityA.export(out)
        settingsB.setDoubleTapAction(DoubleTapAction.Off)

        val result = portabilityB.import(ByteArrayInputStream(out.toByteArray()))

        assertEquals(ImportResult.Imported(0, 0, 0, 0), result)
        assertEquals(DoubleTapAction.OpenLabels, settingsB.settings.first().doubleTapAction)
    }

    @Test
    fun importWithoutDoubleTapActionFieldAppliesDefault() = runTest {
        settingsB.setDoubleTapAction(DoubleTapAction.OpenStats)
        // SETTINGS is an old v1 export: it has no doubleTapAction key.
        assertTrue(!SETTINGS.contains("doubleTapAction"))

        val result = importText(json())

        assertEquals(ImportResult.Imported(1, 0, 1, 0), result)
        assertEquals(DoubleTapAction.RefreshScreen, settingsB.settings.first().doubleTapAction)
    }

    @Test
    fun importWithUnknownDoubleTapActionAppliesDefault() = runTest {
        settingsB.setDoubleTapAction(DoubleTapAction.OpenStats)
        val text = json().replace(
            "\"autoStartEnabled\":false,",
            "\"autoStartEnabled\":false,\"doubleTapAction\":\"fly_to_moon\",",
        )
        assertTrue(text.contains("fly_to_moon"))

        val result = importText(text)

        assertEquals(ImportResult.Imported(1, 0, 1, 0), result)
        assertEquals(DoubleTapAction.RefreshScreen, settingsB.settings.first().doubleTapAction)
    }

    @Test
    fun importWithNullDoubleTapActionAppliesDefault() = runTest {
        settingsB.setDoubleTapAction(DoubleTapAction.OpenStats)
        val text = json().replace("\"autoStartEnabled\":false,", "\"autoStartEnabled\":false,\"doubleTapAction\":null,")
        assertTrue(text.contains("\"doubleTapAction\":null"))

        val result = importText(text)

        assertEquals(ImportResult.Imported(1, 0, 1, 0), result)
        assertEquals(DoubleTapAction.RefreshScreen, settingsB.settings.first().doubleTapAction)
    }

    @Test
    fun failingSettingWriteRestoresDoubleTapAction() = runTest {
        val inner = dataStore("d.preferences_pb")
        // Call 8 is setKeepScreenOn, the first write after setDoubleTapAction (call 7), so the
        // failure hits once the import has already overwritten OpenSettings with RefreshScreen.
        val failing = FailingDataStore(inner, failOnCall = 8)
        val settingsD = SettingsRepository(failing)
        settingsD.setDoubleTapAction(DoubleTapAction.OpenSettings)
        val before = settingsD.settings.first()
        failing.calls.set(0)
        val portability = DataPortability(dbB.labelDao(), dbB.sessionDao(), settingsD, clock)

        val result = portability.import(ByteArrayInputStream(json().toByteArray()))

        assertEquals(ImportResult.WriteFailed, result)
        assertEquals(DoubleTapAction.OpenSettings, settingsD.settings.first().doubleTapAction)
        assertEquals(before, settingsD.settings.first())
    }

    private class FailingDataStore(
        private val inner: DataStore<Preferences>,
        private val failOnCall: Int,
    ) : DataStore<Preferences> {
        val calls = AtomicInteger()
        override val data = inner.data
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            if (calls.incrementAndGet() == failOnCall) throw IOException("write failed")
            return inner.updateData(transform)
        }
    }

    private companion object {
        const val LABEL = """{"uuid":"l1","name":"Deep work","archived":false,"createdAt":10}"""
        const val SESSION =
            """{"uuid":"s1","phase":"WORK","status":"COMPLETED","startWall":1000,"endWall":3000,""" +
                """"plannedMs":2000,"focusedMs":1500,"cycleIndex":2,"labelUuid":"l1"}"""
        const val SETTINGS =
            """{"workMinutes":30,"shortBreakMinutes":5,"longBreakMinutes":15,"longBreakInterval":4,""" +
                """"displayCadence":"PerMinute","theme":"Dark","keepScreenOn":false,"soundEnabled":true,""" +
                """"vibrationEnabled":true,"fullScreenAlertEnabled":true,"autoStartEnabled":false,""" +
                """"lastUsedLabelUuid":"l1"}"""

        fun sessionJson(uuid: String, labelUuid: String) =
            SESSION.replace("\"s1\"", "\"$uuid\"").replace("\"labelUuid\":\"l1\"", "\"labelUuid\":\"$labelUuid\"")

        fun json(
            version: Int = 1,
            labels: String = "[$LABEL]",
            sessions: String? = "[$SESSION]",
        ): String = "{\"schemaVersion\":$version,\"exportedAt\":5," +
            "\"labels\":$labels," + (if (sessions != null) "\"sessions\":$sessions," else "") +
            "\"settings\":$SETTINGS}"
    }
}
