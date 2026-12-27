package com.example.guardian_iot

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class CaregiverAlertPolicyTest {
    private val start = Instant.parse("2026-12-27T10:00:00Z").toEpochMilli()

    private fun row(id: String, classification: String, secondsAfterStart: Long, status: String = "pending") = JSONObject()
        .put("id", id).put("classification", classification).put("confirmation_status", status)
        .put("occurred_at", Instant.ofEpochMilli(start + secondsAfterStart * 1000).toString())

    private fun due(vararg rows: JSONObject, at: Long, notified: Set<String> = emptySet()) =
        CaregiverAlertPolicy.due(JSONArray(rows.toList()), notified, now = start + at * 1000, notBefore = start).map { it.id }

    @Test fun possibleFallWaitsForTheCancelWindow() =
        assertEquals(emptyList<String>(), due(row("a", "possible_fall", 0), at = 10))

    @Test fun uncancelledFallIsReportedAfterTheWindow() =
        assertEquals(listOf("a"), due(row("a", "possible_fall", 0), at = 31))

    @Test fun cancelledFallIsNeverReported() =
        assertEquals(emptyList<String>(), due(row("a", "possible_fall", 0), row("c", "cancelled", 8, "cancelled"), at = 60))

    @Test fun helpRequestIsReportedAtOnce() =
        assertEquals(listOf("m"), due(row("m", "manual", 0, "confirmed"), at = 1))

    @Test fun alreadyNotifiedAndOldEventsAreSkipped() {
        assertEquals(emptyList<String>(), due(row("a", "possible_fall", 0), at = 60, notified = setOf("a")))
        assertEquals(emptyList<String>(), due(row("old", "manual", -600, "confirmed"), at = 60))
    }

    @Test fun postgresOffsetTimestampsAreUnderstood() = assertEquals(
        listOf("p"),
        due(row("p", "manual", 0, "confirmed").put("occurred_at", "2026-12-27T10:00:05.123456+00:00"), at = 10),
    )
}
