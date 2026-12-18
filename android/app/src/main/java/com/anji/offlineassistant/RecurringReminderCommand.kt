package com.anji.offlineassistant

/** Parser for fixed-interval recurring reminders; scheduling remains local and AlarmManager-backed. */
data class RecurringReminderCommand(val task: String, val intervalMs: Long, val label: String) {
    companion object {
        fun parse(raw: String): RecurringReminderCommand? {
            val match = Regex(
                """^(?:remind me )?every\s+(?:(\d+)\s*)?(minutes?|mins?|hours?|hrs?|days?|weeks?)\s+(?:to\s+)?(.+)$""",
                RegexOption.IGNORE_CASE
            ).find(TenglishCommandNormalizer.normalize(raw).trim()) ?: return null
            val amount = match.groupValues[1].ifBlank { "1" }.toLongOrNull() ?: return null
            val unit = match.groupValues[2].lowercase()
            val task = match.groupValues[3].trim().take(240)
            if (task.isBlank() || amount <= 0L) return null
            val multiplier = when {
                unit.startsWith("min") -> 60_000L
                unit.startsWith("h") -> 3_600_000L
                unit.startsWith("d") -> 86_400_000L
                else -> 604_800_000L
            }
            val interval = runCatching { Math.multiplyExact(amount, multiplier) }.getOrNull() ?: return null
            if (interval !in ReminderStore.MIN_REPEAT_INTERVAL_MS..ReminderStore.MAX_REPEAT_INTERVAL_MS) return null
            val canonical = if (amount == 1L) unit.removeSuffix("s") else unit
            return RecurringReminderCommand(task, interval, "$amount $canonical")
        }

        fun labelFor(intervalMs: Long): String {
            val units = listOf("week" to 604_800_000L, "day" to 86_400_000L, "hour" to 3_600_000L, "minute" to 60_000L)
            val (name, size) = units.firstOrNull { intervalMs % it.second == 0L } ?: return "$intervalMs milliseconds"
            val count = intervalMs / size
            return "$count $name" + if (count == 1L) "" else "s"
        }
    }
}
