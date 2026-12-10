package com.elvisgastelum.einkpomodoro.data.portability

import com.elvisgastelum.einkpomodoro.data.db.LabelDao
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.db.SessionDao
import com.elvisgastelum.einkpomodoro.data.db.SessionEntity
import com.elvisgastelum.einkpomodoro.data.labels.labelNameKey
import com.elvisgastelum.einkpomodoro.data.labels.normalizeLabelName
import com.elvisgastelum.einkpomodoro.data.labels.withLabelWriteLock
import com.elvisgastelum.einkpomodoro.data.settings.DoubleTapAction
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.data.settings.SettingsRepository
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Outcome of [DataPortability.export]. */
sealed interface ExportResult {
    /** The file was written and flushed. */
    data class Exported(val labelCount: Int, val sessionCount: Int) : ExportResult

    /** Reading the data or writing the stream failed. */
    data object Failed : ExportResult
}

/** Outcome of [DataPortability.import]. */
sealed interface ImportResult {
    /**
     * The file was merged. [labelsMerged] labels matched an existing label by name and reused it;
     * [sessionsSkipped] sessions already existed by uuid and were left untouched.
     */
    data class Imported(
        val labelsAdded: Int,
        val labelsMerged: Int,
        val sessionsAdded: Int,
        val sessionsSkipped: Int,
    ) : ImportResult

    /** The file declares a schema version this build does not read. Nothing was written. */
    data class UnsupportedVersion(val version: Int) : ImportResult

    /** The file is not a valid export. Nothing was written. */
    data object Invalid : ImportResult

    /** The file is larger than [MAX_IMPORT_BYTES]. Nothing was written. */
    data object TooLarge : ImportResult

    /** The file could not be read. Nothing was written. */
    data object ReadFailed : ImportResult

    /** The database or settings write failed. Nothing was committed. */
    data object WriteFailed : ImportResult
}

/**
 * Exports labels, sessions and settings to a versioned JSON stream and merges such a stream back.
 * Import only adds: existing labels, sessions and ids are never modified or deleted.
 */
class DataPortability(
    private val labelDao: LabelDao,
    private val sessionDao: SessionDao,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Writes everything to [output] as UTF-8 JSON and flushes it. The caller closes [output]. */
    suspend fun export(output: OutputStream): ExportResult = withContext(ioDispatcher) {
        try {
            var snapshot: Triple<List<LabelEntity>, List<SessionEntity>, Settings>? = null
            sessionDao.runInTransaction {
                snapshot = Triple(labelDao.getAll(), sessionDao.getAll(), settingsRepository.settings.first())
            }
            val (labels, sessions, settings) = snapshot ?: return@withContext ExportResult.Failed
            val data = toPortable(labels, sessions, settings)
            output.write(PortabilityCodec.encode(data).toByteArray(Charsets.UTF_8))
            output.flush()
            ExportResult.Exported(labels.size, sessions.size)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            ExportResult.Failed
        } catch (_: RuntimeException) {
            ExportResult.Failed
        }
    }

    /** Reads [input] (not closed here), validates it fully, then merges it in one transaction. */
    suspend fun import(input: InputStream): ImportResult {
        val text = when (val read = readBounded(input)) {
            is Read.Text -> read.text
            Read.TooLarge -> return ImportResult.TooLarge
            Read.Failed -> return ImportResult.ReadFailed
            Read.BadEncoding -> return ImportResult.Invalid
        }
        val data = when (val decoded = PortabilityCodec.decode(text)) {
            is DecodeResult.Ok -> decoded.data
            is DecodeResult.UnsupportedVersion -> return ImportResult.UnsupportedVersion(decoded.version)
            DecodeResult.Invalid -> return ImportResult.Invalid
        }
        return try {
            // Leaving the screen must not cancel the write midway.
            withContext(NonCancellable + ioDispatcher) {
                withLabelWriteLock {
                    // Settings live outside Room, so a failed commit must put them back by hand.
                    val snapshot = settingsRepository.settings.first()
                    try {
                        var result: ImportResult.Imported? = null
                        sessionDao.runInTransaction { result = merge(data) }
                        result ?: ImportResult.WriteFailed
                    } catch (e: Throwable) {
                        try {
                            restoreSettings(snapshot)
                        } catch (_: Exception) {
                            // Nothing more can be done; the original failure is the one to report.
                        }
                        throw e
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ImportResult.WriteFailed
        }
    }

    private sealed interface Read {
        data class Text(val text: String) : Read
        data object TooLarge : Read
        data object Failed : Read
        data object BadEncoding : Read
    }

    private suspend fun readBounded(input: InputStream): Read = withContext(ioDispatcher) {
        try {
            val buffer = ByteArray(READ_CHUNK)
            val bytes = ByteArrayOutputStream()
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                bytes.write(buffer, 0, n)
                if (bytes.size() > MAX_IMPORT_BYTES) return@withContext Read.TooLarge
            }
            try {
                val decoder = Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                Read.Text(decoder.decode(ByteBuffer.wrap(bytes.toByteArray())).toString())
            } catch (_: CharacterCodingException) {
                Read.BadEncoding
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            Read.Failed
        } catch (_: RuntimeException) {
            Read.Failed
        }
    }

    private fun toPortable(
        labels: List<LabelEntity>,
        sessions: List<SessionEntity>,
        settings: Settings,
    ): PortableData {
        val uuidById = labels.associate { it.id to it.uuid }
        return PortableData(
            schemaVersion = PORTABLE_SCHEMA_VERSION,
            exportedAt = clock.wallNow(),
            labels = labels.map { PortableLabel(it.uuid, it.name, it.archived, it.createdAt) },
            sessions = sessions.map {
                PortableSession(
                    uuid = it.uuid,
                    phase = it.phase,
                    status = it.status,
                    startWall = it.startWall,
                    endWall = it.endWall,
                    plannedMs = it.plannedMs,
                    focusedMs = it.focusedMs,
                    cycleIndex = it.cycleIndex,
                    labelUuid = it.labelId?.let(uuidById::get),
                )
            },
            settings = PortableSettings(
                workMinutes = settings.workMinutes,
                shortBreakMinutes = settings.shortBreakMinutes,
                longBreakMinutes = settings.longBreakMinutes,
                longBreakInterval = settings.longBreakInterval,
                displayCadence = settings.displayCadence,
                theme = settings.theme,
                keepScreenOn = settings.keepScreenOn,
                soundEnabled = settings.soundEnabled,
                vibrationEnabled = settings.vibrationEnabled,
                fullScreenAlertEnabled = settings.fullScreenAlertEnabled,
                autoStartEnabled = settings.autoStartEnabled,
                lastUsedLabelUuid = settings.lastUsedLabelId?.let(uuidById::get),
                doubleTapAction = settings.doubleTapAction.key,
            ),
        )
    }

    /** Runs inside the transaction; any throw rolls the database back. */
    private suspend fun merge(data: PortableData): ImportResult.Imported {
        val idByUuid = HashMap<String, Long>()
        val idByName = HashMap<String, Long>()
        for (existing in labelDao.getAll()) {
            idByName.putIfAbsent(labelNameKey(existing.name), existing.id)
        }
        var labelsAdded = 0
        var labelsMerged = 0
        for (label in data.labels) {
            val sameUuid = labelDao.findByUuid(label.uuid)
            if (sameUuid != null) {
                idByUuid[label.uuid] = sameUuid.id
                continue
            }
            val key = labelNameKey(label.name)
            val sameName = idByName[key]
            if (sameName != null) {
                idByUuid[label.uuid] = sameName
                labelsMerged++
                continue
            }
            val id = labelDao.insert(
                LabelEntity(
                    uuid = label.uuid,
                    name = normalizeLabelName(label.name),
                    archived = label.archived,
                    createdAt = label.createdAt,
                ),
            )
            idByUuid[label.uuid] = id
            idByName[key] = id
            labelsAdded++
        }

        var sessionsAdded = 0
        var sessionsSkipped = 0
        for (s in data.sessions) {
            if (sessionDao.findByUuid(s.uuid) != null) {
                sessionsSkipped++
                continue
            }
            sessionDao.insert(
                SessionEntity(
                    uuid = s.uuid,
                    phase = s.phase,
                    status = s.status,
                    startWall = s.startWall,
                    endWall = s.endWall,
                    plannedMs = s.plannedMs,
                    focusedMs = s.focusedMs,
                    cycleIndex = s.cycleIndex,
                    labelId = s.labelUuid?.let(idByUuid::get),
                ),
            )
            sessionsAdded++
        }

        applySettings(data.settings, lastUsedLabelId = data.settings.lastUsedLabelUuid?.let(idByUuid::get))
        return ImportResult.Imported(labelsAdded, labelsMerged, sessionsAdded, sessionsSkipped)
    }

    private suspend fun applySettings(s: PortableSettings, lastUsedLabelId: Long?) {
        settingsRepository.setWorkMinutes(s.workMinutes)
        settingsRepository.setShortBreakMinutes(s.shortBreakMinutes)
        settingsRepository.setLongBreakMinutes(s.longBreakMinutes)
        settingsRepository.setLongBreakInterval(s.longBreakInterval)
        settingsRepository.setDisplayCadence(s.displayCadence)
        settingsRepository.setTheme(s.theme)
        settingsRepository.setDoubleTapAction(DoubleTapAction.fromKey(s.doubleTapAction))
        settingsRepository.setKeepScreenOn(s.keepScreenOn)
        settingsRepository.setSoundEnabled(s.soundEnabled)
        settingsRepository.setVibrationEnabled(s.vibrationEnabled)
        settingsRepository.setFullScreenAlertEnabled(s.fullScreenAlertEnabled)
        settingsRepository.setAutoStartEnabled(s.autoStartEnabled)
        settingsRepository.setLastUsedLabelId(lastUsedLabelId)
    }

    private suspend fun restoreSettings(s: Settings) {
        settingsRepository.setWorkMinutes(s.workMinutes)
        settingsRepository.setShortBreakMinutes(s.shortBreakMinutes)
        settingsRepository.setLongBreakMinutes(s.longBreakMinutes)
        settingsRepository.setLongBreakInterval(s.longBreakInterval)
        settingsRepository.setDisplayCadence(s.displayCadence)
        settingsRepository.setTheme(s.theme)
        settingsRepository.setDoubleTapAction(s.doubleTapAction)
        settingsRepository.setKeepScreenOn(s.keepScreenOn)
        settingsRepository.setSoundEnabled(s.soundEnabled)
        settingsRepository.setVibrationEnabled(s.vibrationEnabled)
        settingsRepository.setFullScreenAlertEnabled(s.fullScreenAlertEnabled)
        settingsRepository.setAutoStartEnabled(s.autoStartEnabled)
        settingsRepository.setLastUsedLabelId(s.lastUsedLabelId)
    }

    private companion object {
        const val READ_CHUNK = 8 * 1024
    }
}
