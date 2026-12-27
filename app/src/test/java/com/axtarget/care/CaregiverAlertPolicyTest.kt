package com.axtarget.care

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class CaregiverAlertPolicyTest {
    private val now = Instant.parse("2026-12-27T12:00:00Z").toEpochMilli()

    private fun event(id: String, classification: String, status: String, at: String = "2026-12-27T11:59:00+00:00") =
        JSONObject().put("id", id).put("classification", classification).put("confirmation_status", status).put("occurred_at", at)

    private fun ids(events: List<JSONObject>, followups: Map<String, JSONObject?> = emptyMap(), seen: Set<String> = emptySet()) =
        CaregiverAlertPolicy.newAlerts(events, followups, seen, now).map { it.optString("id") }

    @Test fun notifiesPendingFallsAndHelpRequestsOnce() {
        val events = listOf(event("fall", "possible_fall", "pending"), event("help", "manual", "confirmed"))
        assertEquals(listOf("fall", "help"), ids(events))
        assertEquals(emptyList<String>(), ids(events, seen = setOf("fall", "help")))
    }

    @Test fun ignoresCancelledOldAndAttendedEvents() {
        val events = listOf(
            event("cancelled", "possible_fall", "cancelled"),
            event("old", "possible_fall", "pending", "2026-12-26T11:00:00+00:00"),
            event("attended", "possible_fall", "pending"),
            event("attendedHelp", "manual", "confirmed"),
        )
        val followups = mapOf("attended" to JSONObject().put("status", "attended"),
            "attendedHelp" to JSONObject().put("status", "attended"))
        assertEquals(emptyList<String>(), ids(events, followups))
    }
}
