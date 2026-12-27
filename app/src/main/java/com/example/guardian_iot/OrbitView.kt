package com.example.guardian_iot

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.provider.Settings
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Decorative "circle of care": satellites orbit a shield and pass behind it (occlusion).
 * Everything behind the core is painted first, then the core, then what is in front.
 * Stays still when the system has animations turned off, and only runs while on screen.
 */
internal class OrbitView(context: Context, private val dark: Boolean) : View(context) {
    var active: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shield = Path()
    private var glow: RadialGradient? = null
    private var phase = 0f
    private val turn = ValueAnimator.ofFloat(0f, (2 * PI).toFloat()).apply {
        duration = 9_000
        interpolator = LinearInterpolator()
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }

    private val accent = Color.parseColor(if (dark) "#8FA9FF" else "#FFFFFF")
    private val safe = Color.parseColor(if (dark) "#5BD38D" else "#8CF0B5")
    private val core = Color.parseColor(if (dark) "#15181F" else "#FFFFFF")
    private val emblem = Color.parseColor(if (dark) "#8FA9FF" else "#0047AB")

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        val motion = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        if (isVisible && motion) { if (!turn.isStarted) turn.start() } else turn.cancel()
    }

    override fun onDetachedFromWindow() {
        turn.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val radius = min(w, h) * 0.5f
        if (radius > 0f) glow = RadialGradient(w / 2f, h / 2f, radius, withAlpha(accent, 70), withAlpha(accent, 0), Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val reach = min(width, height) * 0.46f
        paint.style = Paint.Style.FILL
        paint.shader = glow
        canvas.drawCircle(cx, cy, reach, paint)
        paint.shader = null

        drawOrbits(canvas, cx, cy, reach, front = false)
        drawCore(canvas, cx, cy, reach * 0.42f)
        drawOrbits(canvas, cx, cy, reach, front = true)
    }

    private fun drawOrbits(canvas: Canvas, cx: Float, cy: Float, reach: Float, front: Boolean) {
        ORBITS.forEachIndexed { index, orbit ->
            val radius = reach * orbit.scale
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = reach * 0.018f
            paint.color = withAlpha(accent, if (front) 150 else 60)
            var previous = OrbitGeometry.project(0f, orbit.tilt, orbit.roll)
            for (step in 1..SEGMENTS) {
                val next = OrbitGeometry.project((2 * PI * step / SEGMENTS).toFloat(), orbit.tilt, orbit.roll)
                if ((previous.depth + next.depth >= 0f) == front) {
                    canvas.drawLine(cx + previous.x * radius, cy + previous.y * radius,
                        cx + next.x * radius, cy + next.y * radius, paint)
                }
                previous = next
            }
            val dot = OrbitGeometry.project(phase * orbit.speed + index * 2.1f, orbit.tilt, orbit.roll)
            if ((dot.depth >= 0f) == front) {
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(if (active) safe else accent, (185 + 70 * dot.depth).toInt())
                canvas.drawCircle(cx + dot.x * radius, cy + dot.y * radius, reach * (0.085f + 0.035f * dot.depth), paint)
            }
        }
    }

    private fun drawCore(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val breathe = if (active) 1f + 0.035f * sin(phase * 3f) else 1f
        val r = radius * breathe
        paint.style = Paint.Style.FILL
        paint.color = core
        canvas.drawCircle(cx, cy, r, paint)
        val s = r * 0.58f
        shield.reset()
        shield.moveTo(cx, cy - s)
        shield.lineTo(cx + s * 0.85f, cy - s * 0.55f)
        shield.quadTo(cx + s * 0.85f, cy + s * 0.6f, cx, cy + s)
        shield.quadTo(cx - s * 0.85f, cy + s * 0.6f, cx - s * 0.85f, cy - s * 0.55f)
        shield.close()
        paint.color = if (active) emblem else withAlpha(emblem, 110)
        canvas.drawPath(shield, paint)
    }

    private fun withAlpha(color: Int, alpha: Int) = Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private class Orbit(val scale: Float, val tilt: Float, val roll: Float, val speed: Float)

    private companion object {
        const val SEGMENTS = 72
        // Whole-number speeds keep the loop seamless when the phase wraps.
        val ORBITS = listOf(
            Orbit(1.00f, 0.34f, -0.45f, 1f),
            Orbit(0.86f, 0.42f, 0.55f, -2f),
            Orbit(0.70f, 0.24f, 0.05f, 3f),
        )
    }
}
