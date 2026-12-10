package com.elvisgastelum.einkpomodoro.data.portability

import com.elvisgastelum.einkpomodoro.data.labels.labelNameKey
import com.elvisgastelum.einkpomodoro.data.labels.normalizeLabelName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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

/** Reads only the version, so a file of another version never builds a full tree. */
@Serializable
private class VersionProbe(val schemaVersion: JsonPrimitive)

/** Encodes and decodes the versioned export file, validating everything before it is returned. */
object PortabilityCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    /** Encodes [data] as JSON. */
    fun encode(data: PortableData): String = json.encodeToString(PortableData.serializer(), data)

    /** Decodes and validates [text]; see [DecodeResult]. */
    fun decode(text: String): DecodeResult {
        val primitive = try {
            json.decodeFromString(VersionProbe.serializer(), text).schemaVersion
        } catch (_: SerializationException) {
            return DecodeResult.Invalid
        } catch (_: IllegalArgumentException) {
            return DecodeResult.Invalid
        }
        if (primitive.isString) return DecodeResult.Invalid
        val version = primitive.intOrNull ?: return DecodeResult.Invalid
        if (version != PORTABLE_SCHEMA_VERSION) return DecodeResult.UnsupportedVersion(version)
        val data = try {
            json.decodeFromString(PortableData.serializer(), text)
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
        // Only positive, like SettingsRepository: the steppers keep larger stored values.
        return s.workMinutes > 0 && s.shortBreakMinutes > 0 && s.longBreakMinutes > 0 && s.longBreakInterval > 0 &&
            (s.lastUsedLabelUuid == null || s.lastUsedLabelUuid in known)
    }
}
