package com.example.guardian_iot

import kotlin.math.cos
import kotlin.math.sin

/** A circular orbit of radius 1 seen at an angle. Positive [Point.depth] is nearer than the core. */
internal object OrbitGeometry {
    data class Point(val x: Float, val y: Float, val depth: Float)

    fun project(angle: Float, tilt: Float, roll: Float): Point {
        val x = cos(angle)
        val y = sin(angle) * tilt
        return Point(x * cos(roll) - y * sin(roll), x * sin(roll) + y * cos(roll), sin(angle))
    }
}
