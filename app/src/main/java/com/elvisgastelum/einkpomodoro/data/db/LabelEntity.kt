package com.elvisgastelum.einkpomodoro.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A user-defined label for sessions. [uuid] is unique and identifies the label across imports. */
@Entity(tableName = "labels", indices = [Index(value = ["uuid"], unique = true)])
data class LabelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val name: String,
    val archived: Boolean = false,
    /** Creation time in epoch milliseconds. */
    val createdAt: Long,
)
