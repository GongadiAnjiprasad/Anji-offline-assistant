package com.anji.offlineassistant

import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Local-time daily recurrence. java.time resolves daylight-saving gaps and overlaps by zone rules. */
data class WallClockRecurringReminder(val task: String, val minuteOfDay: Int, val label: String) {
    companion object {
        fun parse(raw: String): WallClockRecurringReminder? {
            val match = Regex(
                """^(?:remind me )?every day at (\d{1,2})(?::(\d{2}))?\s*(am|pm)?\s+(?:to\s+)?(.+)$""",
                RegexOption.IGNORE_CASE
            ).find(TenglishCommandNormalizer.normalize(raw).trim()) ?: return null
            val hourRaw = match.groupValues[1].toIntOrNull() ?: return null
            val minute = match.groupValues[2].ifBlank { "0" }.toIntOrNull() ?: return null
            val meridiem = match.groupValues[3].lowercase(Locale.ROOT)
            val hour = when {
                meridiem == "am" && hourRaw in 1..12 -> hourRaw % 12
                meridiem == "pm" && hourRaw in 1..12 -> hourRaw % 12 + 12
                meridiem.isNotEmpty() -> return null
                hourRaw in 0..23 -> hourRaw
                else -> return null
            }
            val task = match.groupValues[4].trim().take(240)
            if (minute !in 0..59 || task.isBlank()) return null
            val minuteOfDay = hour * 60 + minute
            return WallClockRecurringReminder(task, minuteOfDay, label(minuteOfDay))
        }

        fun nextOccurrence(minuteOfDay: Int, afterEpochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
            require(minuteOfDay in 0..1439)
            val now = Instant.ofEpochMilli(afterEpochMs).atZone(zone)
            val time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
            var candidate = ZonedDateTime.of(now.toLocalDate(), time, zone)
            if (!candidate.toInstant().isAfter(now.toInstant())) {
                candidate = ZonedDateTime.of(now.toLocalDate().plusDays(1), time, zone)
            }
            return candidate.toInstant().toEpochMilli()
        }

        fun label(minuteOfDay: Int): String {
            require(minuteOfDay in 0..1439)
            return LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
                .format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
        }
    }
}
