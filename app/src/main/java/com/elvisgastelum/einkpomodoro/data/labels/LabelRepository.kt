package com.elvisgastelum.einkpomodoro.data.labels

import android.database.sqlite.SQLiteException
import com.elvisgastelum.einkpomodoro.data.db.LabelDao
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Outcome of a label write. */
sealed interface LabelWriteResult {
    /** The write was applied. [id] is the label's row id. */
    data class Saved(val id: Long) : LabelWriteResult

    /** The name was empty after trimming. Nothing was written. */
    data object EmptyName : LabelWriteResult

    /**
     * Another label already uses the name (ignoring case and surrounding or repeated whitespace).
     * [archived] is true when that label is archived. Nothing was written.
     */
    data class DuplicateName(val existingName: String, val archived: Boolean) : LabelWriteResult

    /** The label no longer exists. Nothing was written. */
    data object NotFound : LabelWriteResult

    /** The database rejected the write. Nothing was written. */
    data object WriteFailed : LabelWriteResult
}

/**
 * Creates, renames, archives and restores labels. Names are unique across all labels, archived
 * ones included, so a stats row never shows two labels with the same name. The database does not
 * enforce this, so every write runs its check and its write under one lock.
 */
class LabelRepository(
    private val labelDao: LabelDao,
    private val clock: Clock,
    private val newUuid: () -> String = { UUID.randomUUID().toString() },
) {
    /** Observes every label, archived included, oldest first. */
    fun observeAll(): Flow<List<LabelEntity>> = labelDao.observeAll()

    /** Creates an active label named [name] (normalized) with a new uuid. */
    suspend fun create(name: String): LabelWriteResult = writeLock.withLock {
        val normalized = normalizeLabelName(name)
        if (normalized.isEmpty()) return@withLock LabelWriteResult.EmptyName
        guardWrite {
            duplicateOf(normalized, exceptId = null)?.let { return@guardWrite it }
            val id = labelDao.insert(
                LabelEntity(uuid = newUuid(), name = normalized, createdAt = clock.wallNow()),
            )
            LabelWriteResult.Saved(id)
        }
    }

    /** Renames label [id] to [name] (normalized), keeping its uuid, state and creation time. */
    suspend fun rename(id: Long, name: String): LabelWriteResult = writeLock.withLock {
        val normalized = normalizeLabelName(name)
        if (normalized.isEmpty()) return@withLock LabelWriteResult.EmptyName
        guardWrite {
            val current = labelDao.getById(id) ?: return@guardWrite LabelWriteResult.NotFound
            duplicateOf(normalized, exceptId = id)?.let { return@guardWrite it }
            if (current.name == normalized) return@guardWrite LabelWriteResult.Saved(id)
            if (labelDao.update(current.copy(name = normalized)) == 0) {
                LabelWriteResult.NotFound
            } else {
                LabelWriteResult.Saved(id)
            }
        }
    }

    /** Archives label [id]: pickers stop offering it, while its sessions keep pointing at it. */
    suspend fun archive(id: Long): LabelWriteResult = writeLock.withLock {
        guardWrite {
            if (labelDao.archive(id) == 0) LabelWriteResult.NotFound else LabelWriteResult.Saved(id)
        }
    }

    /** Makes archived label [id] active again. */
    suspend fun restore(id: Long): LabelWriteResult = writeLock.withLock {
        guardWrite {
            if (labelDao.unarchive(id) == 0) LabelWriteResult.NotFound else LabelWriteResult.Saved(id)
        }
    }

    private suspend fun duplicateOf(normalized: String, exceptId: Long?): LabelWriteResult? {
        val key = labelNameKey(normalized)
        val match = labelDao.observeAll().first().firstOrNull {
            it.id != exceptId && labelNameKey(it.name) == key
        } ?: return null
        return LabelWriteResult.DuplicateName(match.name, match.archived)
    }

    private suspend fun guardWrite(block: suspend () -> LabelWriteResult): LabelWriteResult =
        try {
            block()
        } catch (e: SQLiteException) {
            LabelWriteResult.WriteFailed
        }

    private companion object {
        /** Shared by all instances so a recreated screen's repository still serializes with an in-flight write. */
        val writeLock = labelWriteLock
    }
}

private val labelWriteLock = Mutex()

/**
 * Runs [block] under the lock every label write takes, so a bulk write (the importer) cannot
 * interleave with a create or rename between its duplicate check and its insert.
 */
internal suspend fun <T> withLabelWriteLock(block: suspend () -> T): T = labelWriteLock.withLock { block() }

/** The key two label names must differ by to coexist: normalized, then lowercased. */
internal fun labelNameKey(name: String): String = normalizeLabelName(name).lowercase(Locale.ROOT)

/** Trims [name] and collapses every run of whitespace inside it to one space. */
fun normalizeLabelName(name: String): String = name.trim().replace(WHITESPACE_RUN, " ")

private val WHITESPACE_RUN = Regex("\\s+")
