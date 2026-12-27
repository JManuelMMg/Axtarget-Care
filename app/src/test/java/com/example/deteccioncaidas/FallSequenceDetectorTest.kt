package com.example.deteccioncaidas

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FallSequenceDetectorTest {
    private class Pose(val shoulderX: Float, val shoulderY: Float, val hipX: Float, val hipY: Float, val bounds: FloatArray)

    private val standing = Pose(0.5f, 0.3f, 0.5f, 0.55f, floatArrayOf(0.4f, 0.15f, 0.6f, 0.95f))
    private val leaning = Pose(0.4f, 0.5f, 0.5f, 0.65f, floatArrayOf(0.3f, 0.4f, 0.65f, 0.9f))
    private val lying = Pose(0.25f, 0.82f, 0.55f, 0.84f, floatArrayOf(0.15f, 0.72f, 0.85f, 0.92f))

    private val detector = FallSequenceDetector()
    private var now = 1_000L
    private var alerted = false

    private fun hold(pose: Pose, ms: Long) {
        val end = now + ms
        while (now < end) {
            val points = Array(33) { floatArrayOf(0f, 0f, 0f) }
            points[11] = floatArrayOf(pose.shoulderX, pose.shoulderY, 1f)
            points[12] = points[11]
            points[23] = floatArrayOf(pose.hipX, pose.hipY, 1f)
            points[24] = points[23]
            if (detector.analyze(points, pose.bounds, now).possibleFall) alerted = true
            now += 100
        }
    }

    /** Moves gradually between two poses, one intermediate frame every 100 ms. */
    private fun glide(from: Pose, to: Pose, ms: Long) {
        val frames = (ms / 100).toInt()
        for (i in 1..frames) {
            val t = i / frames.toFloat()
            fun mix(a: Float, b: Float) = a + (b - a) * t
            hold(Pose(mix(from.shoulderX, to.shoulderX), mix(from.shoulderY, to.shoulderY), mix(from.hipX, to.hipX),
                mix(from.hipY, to.hipY), FloatArray(4) { mix(from.bounds[it], to.bounds[it]) }), 100)
        }
    }

    @Test fun quickDropFromStandingThatStaysDownAlerts() {
        hold(standing, 1_500); hold(leaning, 300); hold(lying, 3_000)
        assertTrue(alerted)
    }

    @Test fun lyingDownSlowlyDoesNotAlert() {
        hold(standing, 1_500); glide(standing, lying, 3_500); hold(lying, 6_000)
        assertFalse(alerted)
    }

    @Test fun personAlreadyRestingWhenMonitoringStartsDoesNotAlert() {
        hold(lying, 8_000)
        assertFalse(alerted)
    }

    @Test fun gettingUpBeforeConfirmationDoesNotAlert() {
        hold(standing, 1_500); hold(lying, 1_000); hold(standing, 3_000)
        assertFalse(alerted)
    }

    @Test fun shortPoseLossDuringAFallStillAlerts() {
        hold(standing, 1_500)
        detector.missingPose(now); now += 500
        hold(lying, 3_000)
        assertTrue(alerted)
    }
}
