package com.elvisgastelum.einkpomodoro.data.db

import androidx.room.TypeConverter

/** Room converters storing each enum as its `name` TEXT, pinning the persisted format. */
class Converters {
    @TypeConverter
    fun phaseToString(phase: SessionPhase): String = phase.name

    @TypeConverter
    fun stringToPhase(value: String): SessionPhase = SessionPhase.valueOf(value)

    @TypeConverter
    fun statusToString(status: SessionStatus): String = status.name

    @TypeConverter
    fun stringToStatus(value: String): SessionStatus = SessionStatus.valueOf(value)
}
