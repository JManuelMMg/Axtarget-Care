package com.example.guardian_iot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class OrbitGeometryTest {
    private val quarter = (PI / 2).toFloat()

    @Test fun nearestPointOfTheOrbitIsInFrontAndBelowTheCenter() {
        val point = OrbitGeometry.project(angle = quarter, tilt = 0.4f, roll = 0f)
        assertTrue(point.depth > 0f)
        assertEquals(0f, point.x, 1e-4f)
        assertEquals(0.4f, point.y, 1e-4f)
    }

    @Test fun farthestPointIsBehindSoTheCoreOccludesIt() {
        val point = OrbitGeometry.project(angle = 3 * quarter, tilt = 0.4f, roll = 0f)
        assertTrue(point.depth < 0f)
    }

    @Test fun rollRotatesTheOrbitOnScreenWithoutChangingDepth() {
        val flat = OrbitGeometry.project(angle = 0f, tilt = 0.4f, roll = 0f)
        val rolled = OrbitGeometry.project(angle = 0f, tilt = 0.4f, roll = quarter)
        assertEquals(flat.depth, rolled.depth, 1e-4f)
        assertEquals(1f, rolled.y, 1e-4f)
    }
}
