package com.axtarget.care

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Decorative orbit with depth: each ring is split so its far half and far dots are hidden behind
 * the central disc and its near half passes in front. Still when system animations are off.
 */
class OrbitView(context: Context, private val dark: Boolean) : View(context) {
    private class Orbit(val radius: Float, val flatten: Float, val tilt: Float, val speed: Float, val phase: Float, val color: Int)

    /** Faster and brighter while monitoring or a link is active. */
    var active = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val disc = if (dark) Color.rgb(31, 35, 43) else Color.WHITE
    private val core = if (dark) Color.rgb(143, 169, 255) else Color.rgb(16, 69, 173)
    private val orbits = listOf(
        Orbit(1.00f, 0.30f, -16f, 1f, 0f, if (dark) Color.rgb(143, 169, 255) else Color.WHITE),
        Orbit(0.78f, 0.44f, 24f, -1f, 2.1f, if (dark) Color.rgb(91, 211, 141) else Color.rgb(190, 242, 214)),
        Orbit(0.56f, 0.62f, -48f, 2f, 4.2f, if (dark) Color.rgb(255, 201, 77) else Color.rgb(255, 224, 150)),
    )
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private var progress = 0.12f
    private var lastFraction = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 9_000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = it.animatedFraction
            progress = (progress + ((now - lastFraction + 1f) % 1f) * if (active) 1f else 0.35f) % 1f
            lastFraction = now
            invalidate()
        }
    }

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimation()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) updateAnimation() else animator.cancel()
    }

    private fun updateAnimation() {
        val allowed = animationsEnabled()
        if (allowed && isAttachedToWindow && !animator.isStarted) animator.start()
    }

    private fun animationsEnabled(): Boolean =
        android.os.Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val reach = min(width / 2f, height * 1.1f) * 0.92f
        val core = min(height * 0.27f, reach * 0.3f)
        if (reach <= 0f) return
        drawOrbits(canvas, cx, cy, reach, far = true)
        drawCore(canvas, cx, cy, core)
        drawOrbits(canvas, cx, cy, reach, far = false)
    }

    private fun drawOrbits(canvas: Canvas, cx: Float, cy: Float, reach: Float, far: Boolean) {
        val dp = resources.displayMetrics.density
        for (orbit in orbits) {
            val rx = reach * orbit.radius
            val ry = rx * orbit.flatten
            canvas.save()
            canvas.rotate(orbit.tilt, cx, cy)
            oval.set(cx - rx, cy - ry, cx + rx, cy + ry)
            line.strokeWidth = (if (far) 1f else 1.6f) * dp
            line.color = withAlpha(orbit.color, if (far) 60 else 130)
            // Angles 180..360 are the upper (far) half of the ellipse.
            canvas.drawArc(oval, if (far) 180f else 0f, 180f, false, line)
            for (trail in 5 downTo 0) {
                val angle = (progress * orbit.speed * 2 * PI + orbit.phase - trail * 0.11 * if (orbit.speed > 0) 1 else -1)
                val depth = sin(angle).toFloat()
                if ((depth < 0f) != far) continue
                val size = (3.6f + 1.8f * depth) * dp * (1f - trail * 0.13f)
                val alpha = ((170 + 85 * depth) * (1f - trail * 0.17f)).toInt().coerceIn(0, 255)
                fill.color = withAlpha(orbit.color, alpha)
                canvas.drawCircle(cx + rx * cos(angle).toFloat(), cy + ry * depth, size, fill)
            }
            canvas.restore()
        }
    }

    private fun drawCore(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val beat = (sin(progress * 2 * PI * 6).toFloat() + 1f) / 2f
        val halo = radius * (1.5f + if (active) 0.25f * beat else 0f)
        glow.shader = RadialGradient(cx, cy, halo, withAlpha(Color.WHITE, if (dark) 40 else 90), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, halo, glow)
        fill.color = disc
        canvas.drawCircle(cx, cy, radius, fill)
        // Heartbeat trace.
        line.color = core
        line.strokeWidth = radius * 0.11f
        line.strokeCap = Paint.Cap.ROUND
        val x = floatArrayOf(-0.68f, -0.34f, -0.18f, 0f, 0.18f, 0.34f, 0.68f)
        val y = floatArrayOf(0f, 0f, -0.22f, 0.44f, -0.46f, 0f, 0f)
        for (i in 0 until x.size - 1) {
            canvas.drawLine(cx + x[i] * radius, cy + y[i] * radius, cx + x[i + 1] * radius, cy + y[i + 1] * radius, line)
        }
        line.strokeCap = Paint.Cap.BUTT
    }

    private fun withAlpha(color: Int, alpha: Int) = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
}
