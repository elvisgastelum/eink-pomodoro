package com.elvisgastelum.einkpomodoro.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Access to [SessionEntity] rows. Date ranges are half-open on `startWall`:
 * `fromWall` is inclusive, `toWall` is exclusive. Results are ordered by start, then id.
 */
@Dao
interface SessionDao {
    /** Inserts a session; throws on a duplicate uuid. Returns the new row id. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(session: SessionEntity): Long

    /** Inserts a session for idempotent import; returns -1 when a row with the same uuid exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(session: SessionEntity): Long

    /** Returns the session with [uuid], or null. */
    @Query("SELECT * FROM sessions WHERE uuid = :uuid")
    suspend fun findByUuid(uuid: String): SessionEntity?

    /** Returns sessions with `fromWall <= startWall < toWall`. */
    @Query("SELECT * FROM sessions WHERE startWall >= :fromWall AND startWall < :toWall ORDER BY startWall ASC, id ASC")
    suspend fun getInRange(fromWall: Long, toWall: Long): List<SessionEntity>

    /** Observes sessions with `fromWall <= startWall < toWall`. */
    @Query("SELECT * FROM sessions WHERE startWall >= :fromWall AND startWall < :toWall ORDER BY startWall ASC, id ASC")
    fun observeInRange(fromWall: Long, toWall: Long): Flow<List<SessionEntity>>

    /** Like [getInRange] for one label; a null [labelId] selects unlabeled sessions. */
    @Query(
        "SELECT * FROM sessions WHERE startWall >= :fromWall AND startWall < :toWall " +
            "AND labelId IS :labelId ORDER BY startWall ASC, id ASC",
    )
    suspend fun getInRangeForLabel(fromWall: Long, toWall: Long, labelId: Long?): List<SessionEntity>

    /** Like [observeInRange] for one label; a null [labelId] selects unlabeled sessions. */
    @Query(
        "SELECT * FROM sessions WHERE startWall >= :fromWall AND startWall < :toWall " +
            "AND labelId IS :labelId ORDER BY startWall ASC, id ASC",
    )
    fun observeInRangeForLabel(fromWall: Long, toWall: Long, labelId: Long?): Flow<List<SessionEntity>>

    /** Returns every session, oldest start first. */
    @Query("SELECT * FROM sessions ORDER BY startWall ASC, id ASC")
    suspend fun getAll(): List<SessionEntity>

    /** Runs [block] in one database transaction: all its writes commit together or, if it throws, none do. */
    @Transaction
    suspend fun runInTransaction(block: suspend () -> Unit) {
        block()
    }
}
