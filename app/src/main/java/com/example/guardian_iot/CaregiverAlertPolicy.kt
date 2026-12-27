package com.example.guardian_iot

import org.json.JSONArray
import java.time.OffsetDateTime

internal data class SharedAlert(val id: String, val occurredAtMillis: Long, val manual: Boolean)

/** Which shared events deserve a notification on the caregiver phone. */
internal object CaregiverAlertPolicy {
    /** The protected person has 20 s to cancel; the extra margin covers the upload of that cancel. */
    const val CANCEL_WINDOW_MS = 30_000L

    fun due(events: JSONArray, notified: Set<String>, now: Long, notBefore: Long): List<SharedAlert> {
        val rows = (0 until events.length()).mapNotNull { events.optJSONObject(it) }
        val cancels = rows.filter { it.optString("classification") == "cancelled" }
            .mapNotNull { millis(it.optString("occurred_at")) }
        return rows.mapNotNull { row ->
            val id = row.optString("id")
            val at = millis(row.optString("occurred_at")) ?: return@mapNotNull null
            val manual = row.optString("classification") == "manual"
            val fall = row.optString("classification") in setOf("possible_fall", "fall")
            val dismissed = row.optString("confirmation_status") in setOf("cancelled", "false_alarm")
            if (id.isBlank() || id in notified || at < notBefore || dismissed || !(manual || fall)) return@mapNotNull null
            if (fall && (now - at < CANCEL_WINDOW_MS || cancels.any { it - at in 0L..CANCEL_WINDOW_MS })) return@mapNotNull null
            SharedAlert(id, at, manual)
        }
    }

    private fun millis(value: String): Long? = runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull()
}
