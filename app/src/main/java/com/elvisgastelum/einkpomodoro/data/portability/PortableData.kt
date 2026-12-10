package com.elvisgastelum.einkpomodoro.data.portability

import com.elvisgastelum.einkpomodoro.data.db.SessionPhase
import com.elvisgastelum.einkpomodoro.data.db.SessionStatus
import com.elvisgastelum.einkpomodoro.data.settings.DisplayCadence
import com.elvisgastelum.einkpomodoro.data.settings.DoubleTapAction
import com.elvisgastelum.einkpomodoro.data.settings.ThemeMode
import kotlinx.serialization.Serializable

/** Schema version written by export; import accepts only this version. */
const val PORTABLE_SCHEMA_VERSION = 1

/** Largest file import reads, in bytes. A bigger one is rejected as too large. */
const val MAX_IMPORT_BYTES = 16 * 1024 * 1024

/** Everything an export file holds. Labels are referenced by uuid, never by Room id. */
@Serializable
data class PortableData(
    val schemaVersion: Int,
    val exportedAt: Long,
    val labels: List<PortableLabel>,
    val sessions: List<PortableSession>,
    val settings: PortableSettings,
)

/** A label as written to a file. */
@Serializable
data class PortableLabel(
    val uuid: String,
    val name: String,
    val archived: Boolean,
    val createdAt: Long,
)

/** A session as written to a file; [labelUuid] is the uuid of a label in the same file, or null. */
@Serializable
data class PortableSession(
    val uuid: String,
    val phase: SessionPhase,
    val status: SessionStatus,
    val startWall: Long,
    val endWall: Long,
    val plannedMs: Long,
    val focusedMs: Long,
    val cycleIndex: Int,
    val labelUuid: String? = null,
)

/** Every setting except the onboarding flag; the last used label is a uuid, not a Room id. */
@Serializable
data class PortableSettings(
    val workMinutes: Int,
    val shortBreakMinutes: Int,
    val longBreakMinutes: Int,
    val longBreakInterval: Int,
    val displayCadence: DisplayCadence,
    val theme: ThemeMode,
    val keepScreenOn: Boolean,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val fullScreenAlertEnabled: Boolean,
    val autoStartEnabled: Boolean,
    val lastUsedLabelUuid: String? = null,
    /**
     * The stable [DoubleTapAction.key]. Null (exports made before this setting) or an unknown key
     * imports as [DoubleTapAction.DEFAULT].
     */
    val doubleTapAction: String? = null,
)
