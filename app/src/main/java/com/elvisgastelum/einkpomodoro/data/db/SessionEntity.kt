package com.elvisgastelum.einkpomodoro.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** One recorded session. [uuid] is unique and identifies the record across imports. */
@Entity(
    tableName = "sessions",
    foreignKeys = [
        ForeignKey(
            entity = LabelEntity::class,
            parentColumns = ["id"],
            childColumns = ["labelId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index(value = ["uuid"], unique = true), Index("labelId"), Index("startWall")],
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val phase: SessionPhase,
    val status: SessionStatus,
    /** Start time in wall-clock epoch milliseconds. */
    val startWall: Long,
    /** End time in wall-clock epoch milliseconds. */
    val endWall: Long,
    val plannedMs: Long,
    val focusedMs: Long,
    val cycleIndex: Int,
    val labelId: Long? = null,
)
