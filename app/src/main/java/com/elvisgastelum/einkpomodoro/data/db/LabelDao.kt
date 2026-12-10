package com.elvisgastelum.einkpomodoro.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Access to [LabelEntity] rows. */
@Dao
interface LabelDao {
    /** Inserts a label; throws on a duplicate uuid. Returns the new row id. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(label: LabelEntity): Long

    /** Inserts a label for idempotent import; returns -1 when a row with the same uuid exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(label: LabelEntity): Long

    /** Updates a label by id; returns the number of rows changed. */
    @Update
    suspend fun update(label: LabelEntity): Int

    /** Marks a label archived; returns the number of rows changed. */
    @Query("UPDATE labels SET archived = 1 WHERE id = :id")
    suspend fun archive(id: Long): Int

    /** Marks a label active again; returns the number of rows changed. */
    @Query("UPDATE labels SET archived = 0 WHERE id = :id")
    suspend fun unarchive(id: Long): Int

    /** Observes all labels, including archived ones, oldest first. */
    @Query("SELECT * FROM labels ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<LabelEntity>>

    /** Observes non-archived labels, oldest first. */
    @Query("SELECT * FROM labels WHERE archived = 0 ORDER BY createdAt ASC, id ASC")
    fun observeActive(): Flow<List<LabelEntity>>

    /** Returns the label with [id], or null. */
    @Query("SELECT * FROM labels WHERE id = :id")
    suspend fun getById(id: Long): LabelEntity?

    /** Returns the label with [uuid], or null. */
    @Query("SELECT * FROM labels WHERE uuid = :uuid")
    suspend fun findByUuid(uuid: String): LabelEntity?

    /** Returns all labels, archived included, oldest first. */
    @Query("SELECT * FROM labels ORDER BY createdAt ASC, id ASC")
    suspend fun getAll(): List<LabelEntity>
}
