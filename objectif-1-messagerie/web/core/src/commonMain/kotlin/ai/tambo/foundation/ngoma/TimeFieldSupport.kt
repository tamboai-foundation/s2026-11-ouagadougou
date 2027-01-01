package ai.tambo.foundation.ngoma

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

internal fun timeFieldToMs(value: Any?): Long = when (value) {
    null -> 0L
    is Long -> value
    is Double -> value.toLong()
    is Int -> value.toLong()
    is Instant -> value.toEpochMilliseconds()
    is LocalDateTime -> value.toInstant(TimeZone.UTC).toEpochMilliseconds()
    else -> {
        val raw = value.toString().trim()
        if (raw.isEmpty() || raw == "null") 0L
        else raw.toLongOrNull()
            ?: raw.toDoubleOrNull()?.toLong()
            ?: runCatching { Instant.parse(raw).toEpochMilliseconds() }.getOrElse { 0L }
    }
}

internal fun msToLocalDateTime(epochMs: Long): LocalDateTime =
    Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.UTC)
