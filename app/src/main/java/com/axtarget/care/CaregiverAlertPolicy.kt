package com.axtarget.care

import org.json.JSONObject
import java.time.OffsetDateTime

/** Which shared events deserve a notification on the caregiver's phone. */
internal object CaregiverAlertPolicy {
    private const val MAX_AGE_MS = 6 * 60 * 60 * 1000L

    fun newAlerts(
        events: List<JSONObject>,
        followups: Map<String, JSONObject?>,
        seen: Set<String>,
        nowMs: Long,
    ): List<JSONObject> = events.filter { event ->
        val id = event.optString("id")
        val at = runCatching { OffsetDateTime.parse(event.optString("occurred_at")).toInstant().toEpochMilli() }.getOrNull()
        id.isNotBlank() && id !in seen && at != null && nowMs - at <= MAX_AGE_MS && needsAttention(event, followups)
    }

    private fun needsAttention(event: JSONObject, followups: Map<String, JSONObject?>): Boolean {
        // A help request is confirmed by the person who asked, so it is not "pending".
        val help = event.optString("classification") == "manual" && event.optString("confirmation_status") == "confirmed"
        if (help) return followups[event.optString("id")] == null
        return AlertFollowupPolicy.isPendingSharedAlert(event, followups)
    }

    fun title(event: JSONObject, person: String): String =
        if (event.optString("classification") == "manual") "$person pidió ayuda" else "$person: posible caída"
}
