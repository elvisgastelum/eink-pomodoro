package com.elvisgastelum.einkpomodoro.data.portability

import com.elvisgastelum.einkpomodoro.data.labels.labelNameKey
import com.elvisgastelum.einkpomodoro.data.labels.normalizeLabelName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** Result of [PortabilityCodec.decode]. */
sealed interface DecodeResult {
    /** The text is a valid file of the supported version. */
    data class Ok(val data: PortableData) : DecodeResult

    /** The file is well-formed enough to name a version this build does not read. */
    data class UnsupportedVersion(val version: Int) : DecodeResult

    /** The text is not a valid export file. */
    data object Invalid : DecodeResult
}

/** Encodes and decodes the versioned export file, validating everything before it is returned. */
object PortabilityCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    // Same caps as the settings screen steppers (ui/settings/SettingsContent.kt, private there).
    private const val MAX_WORK_MINUTES = 180
    private const val MAX_BREAK_MINUTES = 60
    private const val MAX_INTERVAL = 12

    /** Encodes [data] as JSON. */
    fun encode(data: PortableData): String = json.encodeToString(PortableData.serializer(), data)

    /** Decodes and validates [text]; see [DecodeResult]. */
    fun decode(text: String): DecodeResult {
        val root = try {
            json.parseToJsonElement(text)
        } catch (_: SerializationException) {
            return DecodeResult.Invalid
        } catch (_: IllegalArgumentException) {
            return DecodeResult.Invalid
        }
        val versionElement = (root as? JsonObject)?.get("schemaVersion")
        val primitive = versionElement as? JsonPrimitive ?: return DecodeResult.Invalid
        if (primitive.isString) return DecodeResult.Invalid
        val version = primitive.intOrNull ?: return DecodeResult.Invalid
        if (version != PORTABLE_SCHEMA_VERSION) return DecodeResult.UnsupportedVersion(version)
        val data = try {
            json.decodeFromJsonElement(PortableData.serializer(), root)
        } catch (_: SerializationException) {
            return DecodeResult.Invalid
        } catch (_: IllegalArgumentException) {
            return DecodeResult.Invalid
        }
        return if (isValid(data)) DecodeResult.Ok(data) else DecodeResult.Invalid
    }

    /** True when every value in [data] is one the app could have produced. */
    internal fun isValid(data: PortableData): Boolean {
        val labelUuids = data.labels.map { it.uuid }
        if (labelUuids.any { it.isBlank() } || labelUuids.toSet().size != labelUuids.size) return false
        if (data.labels.any { labelNameKey(it.name).isEmpty() || normalizeLabelName(it.name).isEmpty() }) return false
        if (data.labels.any { it.createdAt < 0 }) return false

        val sessionUuids = data.sessions.map { it.uuid }
        if (sessionUuids.any { it.isBlank() } || sessionUuids.toSet().size != sessionUuids.size) return false
        val known = labelUuids.toSet()
        val sessionsOk = data.sessions.all {
            it.plannedMs > 0 && it.focusedMs >= 0 && it.startWall >= 0 && it.endWall >= it.startWall &&
                it.cycleIndex >= 0 && (it.labelUuid == null || it.labelUuid in known)
        }
        if (!sessionsOk) return false

        val s = data.settings
        return s.workMinutes in 1..MAX_WORK_MINUTES &&
            s.shortBreakMinutes in 1..MAX_BREAK_MINUTES &&
            s.longBreakMinutes in 1..MAX_BREAK_MINUTES &&
            s.longBreakInterval in 1..MAX_INTERVAL &&
            (s.lastUsedLabelUuid == null || s.lastUsedLabelUuid in known)
    }
}
