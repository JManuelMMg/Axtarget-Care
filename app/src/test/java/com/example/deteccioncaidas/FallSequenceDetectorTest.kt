package com.example.deteccioncaidas

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FallSequenceDetectorTest {
    private class Pose(val points: Array<FloatArray>, val bounds: FloatArray)

    private fun pose(shoulderX: Float, shoulderY: Float, hipX: Float, hipY: Float, bounds: FloatArray): Pose {
        val points = Array(33) { floatArrayOf(0f, 0f, 0f) }
        points[11] = floatArrayOf(shoulderX, shoulderY, 1f); points[12] = floatArrayOf(shoulderX, shoulderY, 1f)
        points[23] = floatArrayOf(hipX, hipY, 1f); points[24] = floatArrayOf(hipX, hipY, 1f)
        return Pose(points, bounds)
    }

    private val standing = pose(0.5f, 0.3f, 0.5f, 0.55f, floatArrayOf(0.4f, 0.15f, 0.6f, 0.95f))
    private val lying = pose(0.25f, 0.8f, 0.6f, 0.82f, floatArrayOf(0.1f, 0.7f, 0.9f, 0.9f))

    private var now = 1_000L

    /** Feeds one pose every 100 ms and reports whether any frame raised an alert. */
    private fun FallSequenceDetector.hold(pose: Pose, millis: Long): Boolean {
        var alerted = false
        repeat((millis / 100).toInt()) {
            now += 100
            if (analyze(pose.points, pose.bounds, now).possibleFall) alerted = true
        }
        return alerted
    }

    @Test fun quickDropAlertsAfterTwoSeconds() {
        val detector = FallSequenceDetector()
        assertFalse(detector.hold(standing, 1_000))
        assertFalse(detector.hold(lying, 1_800))
        assertTrue(detector.hold(lying, 600))
    }

    @Test fun lyingDownSlowlyWaitsLonger() {
        val detector = FallSequenceDetector()
        detector.hold(standing, 1_000)
        now += 2_000 // the slow part of lying down
        assertFalse(detector.hold(lying, 14_000))
        assertTrue(detector.hold(lying, 2_000))
    }

    @Test fun restZoneIgnoresSlowLyingButNotAQuickDrop() {
        val detector = FallSequenceDetector().apply { restZoneInView = true }
        detector.hold(standing, 1_000)
        now += 3_000
        assertFalse(detector.hold(lying, 60_000))
        detector.hold(standing, 2_500)
        assertTrue(detector.hold(lying, 2_500))
    }

    @Test fun personAlreadyOnTheFloorStillAlerts() {
        assertTrue(FallSequenceDetector().hold(lying, 16_000))
    }
}
