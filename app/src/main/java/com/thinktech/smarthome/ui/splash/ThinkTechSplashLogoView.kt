package com.thinktech.smarthome.ui.splash

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.PathInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Apple-caliber 60/120fps Hardware-Accelerated Motion Emblem for ThinkTech Smart Home.
 *
 * Choreography (normalized progress 0.0 -> 1.0):
 *  - 0.00..0.28 : Porcelain studio spotlight bloom + laser-sharp PathMeasure wireframe house draw
 *  - 0.20..0.52 : Sculpted ceramic squircle materializes with real underdamped harmonic spring physics,
 *                 house fills with deep optical sapphire gradient, T cutout carves cleanly
 *  - 0.36..0.74 : Signature diagonal glass specular sheen glides smoothly across the ceramic emblem
 *  - 0.38..0.68 : Cyan wireless dot pops with spring momentum + dual arcs sweep outward via PathMeasure
 *  - 0.44..0.96 : Two feather-light concentric optical sonar rings expand & dissolve into porcelain
 *  - 0.68..0.92 : Staggered luminous wave shimmer across the wireless signal arcs
 */
class ThinkTechSplashLogoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val appleEaseOut = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private val appleEaseInOut = PathInterpolator(0.42f, 0f, 0.58f, 1f)

    // Pre-allocated paints (zero per-frame allocations in onDraw)
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sonarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private val squircleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val squircleRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val traceStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0A59F7")
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val traceTipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#5CB3FF")
        style = Paint.Style.FILL
    }
    private val houseFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FAFCFF")
        style = Paint.Style.FILL
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00A8D8")
        style = Paint.Style.FILL
    }
    private val arc1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00A8D8")
        style = Paint.Style.STROKE
        strokeWidth = 3.6f
        strokeCap = Paint.Cap.ROUND
    }
    private val arc2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00A8D8")
        style = Paint.Style.STROKE
        strokeWidth = 3.6f
        strokeCap = Paint.Cap.ROUND
    }

    // Exact official ThinkTech SVG geometry in viewBox 0..68 x 0..62
    private val housePath = Path().apply {
        moveTo(30f, 8.4f)
        lineTo(31.3f, 9f)
        lineTo(53f, 28f)
        quadTo(54f, 29f, 54f, 30.5f)
        lineTo(54f, 50f)
        arcTo(RectF(42f, 44f, 54f, 56f), 0f, 90f, false)
        lineTo(12f, 56f)
        arcTo(RectF(6f, 44f, 18f, 56f), 90f, 90f, false)
        lineTo(6f, 30.5f)
        quadTo(6f, 29f, 7f, 28f)
        lineTo(28.7f, 9f)
        quadTo(30f, 7.9f, 30f, 8.4f)
        close()
    }
    private val houseMeasure = PathMeasure(housePath, true)
    private val houseTotalLen = houseMeasure.length
    private val traceSegmentPath = Path()
    private val traceTipPos = FloatArray(2)

    private val tBarRect = RectF(19f, 28.5f, 41f, 36f)
    private val tStemRect = RectF(26.25f, 28.5f, 33.75f, 48f)

    private val arc1Path = Path().apply {
        addArc(RectF(42f, 8f, 58f, 24f), -90f, 90f)
    }
    private val arc2Path = Path().apply {
        addArc(RectF(35.5f, 1.5f, 64.5f, 30.5f), -90f, 90f)
    }
    private val arc1Measure = PathMeasure(arc1Path, false)
    private val arc2Measure = PathMeasure(arc2Path, false)
    private val arc1SegPath = Path()
    private val arc2SegPath = Path()

    // Cached geometry & shaders rebuilt only on size change
    private val squircleRect = RectF()
    private val squircleClipPath = Path()
    private var squircleRadius = 0f
    private var emblemScale = 1f
    private var emblemOffsetX = 0f
    private var emblemOffsetY = 0f
    private var centerX = 0f
    private var centerY = 0f
    private var squircleSize = 0f

    private var sheenShader: LinearGradient? = null
    private val sheenMatrix = Matrix()

    /** Normalized animation progress 0.0 -> 1.0 */
    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    /** Backwards-compatible 0..100 timeline alias */
    var timelinePercent: Float
        get() = progress * 100f
        set(value) {
            progress = (value / 100f).coerceIn(0f, 1f)
        }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        val density = resources.displayMetrics.density
        centerX = w * 0.5f
        centerY = h * 0.5f

        // Sculpted Apple ceramic squircle ~116dp centered inside the unclipped sonar canvas
        squircleSize = minOf(w * 0.44f, h * 0.48f, 116f * density)
        squircleRadius = squircleSize * 0.275f
        val half = squircleSize * 0.5f
        squircleRect.set(centerX - half, centerY - half, centerX + half, centerY + half)
        squircleClipPath.reset()
        squircleClipPath.addRoundRect(squircleRect, squircleRadius, squircleRadius, Path.Direction.CW)

        // Optical logo scale inside the ceramic squircle
        val innerLogoTarget = squircleSize * 0.62f
        emblemScale = minOf(innerLogoTarget / 68f, innerLogoTarget / 62f)
        emblemOffsetX = centerX - 34f * emblemScale + 2.2f * density
        emblemOffsetY = centerY - 31f * emblemScale

        // Studio porcelain spotlight halo
        haloPaint.shader = RadialGradient(
            centerX,
            centerY,
            minOf(w, h) * 0.50f,
            intArrayOf(
                Color.argb(38, 10, 89, 247),
                Color.argb(14, 0, 168, 216),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        // Realistic soft GPU contact + ambient shadow beneath ceramic squircle
        shadowPaint.shader = RadialGradient(
            centerX,
            centerY + squircleSize * 0.10f,
            squircleSize * 0.72f,
            intArrayOf(
                Color.argb(34, 10, 28, 66),
                Color.argb(12, 10, 28, 66),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )

        // Porcelain-to-glacier ceramic housing surface
        squircleFillPaint.shader = LinearGradient(
            squircleRect.left,
            squircleRect.top,
            squircleRect.right,
            squircleRect.bottom,
            intArrayOf(
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#F8FBFF")
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )

        // Top-to-bottom specular ceramic rim
        squircleRimPaint.strokeWidth = 1.0f * density
        squircleRimPaint.shader = LinearGradient(
            0f,
            squircleRect.top,
            0f,
            squircleRect.bottom,
            intArrayOf(
                Color.argb(255, 255, 255, 255),
                Color.argb(190, 224, 232, 245),
                Color.argb(165, 210, 220, 236)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        // Deep HarmonyOS Sapphire optical house fill
        houseFillPaint.shader = LinearGradient(
            30f,
            8f,
            30f,
            56f,
            intArrayOf(
                Color.parseColor("#1A6EFF"),
                Color.parseColor("#0A59F7"),
                Color.parseColor("#0647D4")
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        // Diagonal specular glass sheen ribbon
        val sheenSpan = squircleSize * 0.55f
        sheenShader = LinearGradient(
            -sheenSpan,
            -sheenSpan * 0.45f,
            sheenSpan,
            sheenSpan * 0.45f,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(150, 255, 255, 255),
                Color.argb(205, 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.42f, 0.54f, 1f),
            Shader.TileMode.CLAMP
        )
        sheenPaint.shader = sheenShader
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        val p = progress
        val density = resources.displayMetrics.density

        // 1. Studio porcelain spotlight halo bloom
        val haloEase = evalEase(p, 0.00f, 0.30f, appleEaseOut)
        if (haloEase > 0.001f) {
            val haloScale = 0.72f + 0.28f * haloEase
            haloPaint.alpha = (haloEase * 255f).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.scale(haloScale, haloScale, centerX, centerY)
            canvas.drawCircle(centerX, centerY, minOf(width, height) * 0.50f, haloPaint)
            canvas.restore()
        }

        // 2. Two feather-light expanding concentric optical sonar ripples
        drawSonarRipple(canvas, p, start = 0.44f, end = 0.88f, color = Color.rgb(0, 168, 216), maxAlpha = 68, strokeDp = 1.4f * density)
        drawSonarRipple(canvas, p, start = 0.56f, end = 0.96f, color = Color.rgb(10, 89, 247), maxAlpha = 46, strokeDp = 1.1f * density)

        // 3. Sculpted Apple Ceramic Squircle Housing with true underdamped harmonic spring physics
        val sqT = normalized(p, 0.14f, 0.52f)
        val sqSpring = if (sqT <= 0f) 0f else evalHarmonicSpring(sqT, damping = 0.68f, omega = 11.5f)
        val sqAlpha = evalEase(p, 0.14f, 0.30f, appleEaseOut)

        if (sqAlpha > 0.001f) {
            val sqScale = 0.76f + 0.24f * sqSpring

            // Soft GPU studio shadow beneath squircle
            shadowPaint.alpha = (sqAlpha * 255f).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.scale(sqScale, sqScale, centerX, centerY)
            canvas.drawCircle(centerX, centerY + squircleSize * 0.10f, squircleSize * 0.72f, shadowPaint)

            // Ceramic squircle fill + specular rim
            squircleFillPaint.alpha = (sqAlpha * 255f).toInt().coerceIn(0, 255)
            squircleRimPaint.alpha = (sqAlpha * 255f).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(squircleRect, squircleRadius, squircleRadius, squircleFillPaint)
            canvas.drawRoundRect(squircleRect, squircleRadius, squircleRadius, squircleRimPaint)
            canvas.restore()
        }

        // 4. Official ThinkTech House + T Cutout + Wireless Signal inside emblem coordinate space
        val emblemSpringT = normalized(p, 0.18f, 0.56f)
        val emblemScaleFactor = if (p < 0.18f) {
            0.94f + 0.06f * evalEase(p, 0.02f, 0.18f, appleEaseOut)
        } else {
            0.94f + 0.06f * evalHarmonicSpring(emblemSpringT, damping = 0.70f, omega = 11f)
        }

        canvas.save()
        canvas.scale(emblemScaleFactor, emblemScaleFactor, centerX, centerY)
        canvas.translate(emblemOffsetX, emblemOffsetY)
        canvas.scale(emblemScale, emblemScale)

        // 4a. Laser-precision wireframe stroke trace (0.02 -> 0.28), gracefully fades as solid fills in
        val traceProgress = evalEase(p, 0.02f, 0.27f, appleEaseOut)
        val fillOpacity = evalEase(p, 0.21f, 0.38f, appleEaseInOut)
        val traceFadeOut = 1f - evalEase(p, 0.30f, 0.42f, appleEaseOut)

        if (traceProgress > 0.001f && traceFadeOut > 0.001f) {
            traceSegmentPath.reset()
            val stopDist = houseTotalLen * traceProgress
            houseMeasure.getSegment(0f, stopDist, traceSegmentPath, true)
            traceStrokePaint.alpha = (traceFadeOut * 255f).toInt().coerceIn(0, 255)
            canvas.drawPath(traceSegmentPath, traceStrokePaint)

            // Luminous sapphire tip dot gliding along the traced outline
            if (traceProgress < 0.98f) {
                houseMeasure.getPosTan(stopDist, traceTipPos, null)
                traceTipPaint.alpha = (traceFadeOut * 210f).toInt().coerceIn(0, 255)
                canvas.drawCircle(traceTipPos[0], traceTipPos[1], 2.5f, traceTipPaint)
            }
        }

        // 4b. Liquid optical sapphire house fill + crisp negative-space T cutout
        if (fillOpacity > 0.001f) {
            houseFillPaint.alpha = (fillOpacity * 255f).toInt().coerceIn(0, 255)
            canvas.drawPath(housePath, houseFillPaint)

            // T horizontal bar & vertical stem carve cleanly with spring momentum
            val tBarT = normalized(p, 0.28f, 0.50f)
            if (tBarT > 0f) {
                val tBarScale = evalHarmonicSpring(tBarT, damping = 0.72f, omega = 12f).coerceAtLeast(0f)
                cutoutPaint.alpha = (evalEase(p, 0.28f, 0.36f, appleEaseOut) * 255f).toInt().coerceIn(0, 255)
                canvas.save()
                canvas.scale(tBarScale, 1f, 30f, 32.25f)
                canvas.drawRoundRect(tBarRect, 3.75f, 3.75f, cutoutPaint)
                canvas.restore()
            }

            val tStemT = normalized(p, 0.32f, 0.54f)
            if (tStemT > 0f) {
                val tStemScale = evalHarmonicSpring(tStemT, damping = 0.72f, omega = 12f).coerceAtLeast(0f)
                cutoutPaint.alpha = (evalEase(p, 0.32f, 0.40f, appleEaseOut) * 255f).toInt().coerceIn(0, 255)
                canvas.save()
                canvas.scale(1f, tStemScale, 30f, 28.5f)
                canvas.drawRoundRect(tStemRect, 3.75f, 3.75f, cutoutPaint)
                canvas.restore()
            }
        }

        // 4c. Cyan wireless origin dot with harmonic pop + staggered wave shimmer
        val dotT = normalized(p, 0.38f, 0.58f)
        if (dotT > 0f) {
            val dotScale = evalHarmonicSpring(dotT, damping = 0.58f, omega = 14f).coerceAtLeast(0f)
            val pulse = evalSignalWave(p, delay = 0f)
            dotPaint.alpha = (evalEase(p, 0.38f, 0.44f, appleEaseOut) * pulse * 255f).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.scale(dotScale, dotScale, 50f, 16f)
            canvas.drawCircle(50f, 16f, 3.55f, dotPaint)
            canvas.restore()
        }

        // 4d. Inner wireless arc sweep via PathMeasure
        val arc1Prog = evalEase(p, 0.43f, 0.56f, appleEaseOut)
        if (arc1Prog > 0.001f) {
            arc1SegPath.reset()
            arc1Measure.getSegment(0f, arc1Measure.length * arc1Prog, arc1SegPath, true)
            val pulse = evalSignalWave(p, delay = 0.04f)
            arc1Paint.alpha = (arc1Prog.coerceAtMost(1f) * pulse * 255f).toInt().coerceIn(0, 255)
            canvas.drawPath(arc1SegPath, arc1Paint)
        }

        // 4e. Outer wireless arc sweep via PathMeasure
        val arc2Prog = evalEase(p, 0.49f, 0.64f, appleEaseOut)
        if (arc2Prog > 0.001f) {
            arc2SegPath.reset()
            arc2Measure.getSegment(0f, arc2Measure.length * arc2Prog, arc2SegPath, true)
            val pulse = evalSignalWave(p, delay = 0.08f)
            arc2Paint.alpha = (arc2Prog.coerceAtMost(1f) * pulse * 255f).toInt().coerceIn(0, 255)
            canvas.drawPath(arc2SegPath, arc2Paint)
        }

        canvas.restore()

        // 5. Signature Apple Diagonal Optical Specular Glass Sheen sweeping across the ceramic emblem
        drawGlassSheen(canvas, p, start = 0.38f, end = 0.72f, intensity = 0.82f, sqScale = 0.76f + 0.24f * sqSpring)
    }

    private fun drawSonarRipple(
        canvas: Canvas,
        p: Float,
        start: Float,
        end: Float,
        color: Int,
        maxAlpha: Int,
        strokeDp: Float
    ) {
        val t = normalized(p, start, end)
        if (t <= 0f || t >= 1f) return
        val eased = appleEaseOut.getInterpolation(t)
        val safeEdge = minOf(centerX, centerY, width - centerX, height - centerY) - strokeDp * 2f
        val startRadius = squircleSize * 0.48f
        val maxRadius = minOf(squircleSize * 1.04f, safeEdge).coerceAtLeast(startRadius + 1f)
        val radius = startRadius + (maxRadius - startRadius) * eased
        val fade = sin(PI * t).toFloat() * (1f - t * 0.35f)
        sonarPaint.color = color
        sonarPaint.strokeWidth = strokeDp * (1.1f - 0.5f * eased)
        sonarPaint.alpha = (maxAlpha * fade).toInt().coerceIn(0, 255)
        canvas.drawCircle(centerX, centerY, radius, sonarPaint)
    }

    private fun drawGlassSheen(
        canvas: Canvas,
        p: Float,
        start: Float,
        end: Float,
        intensity: Float,
        sqScale: Float
    ) {
        val shader = sheenShader ?: return
        val t = normalized(p, start, end)
        if (t <= 0f || t >= 1f) return
        val eased = appleEaseInOut.getInterpolation(t)
        val travel = squircleSize * 2.1f
        val tx = (centerX - travel * 0.5f) + travel * eased
        val ty = (centerY - travel * 0.35f) + travel * 0.35f * eased

        sheenMatrix.reset()
        sheenMatrix.setTranslate(tx, ty)
        shader.setLocalMatrix(sheenMatrix)
        sheenPaint.alpha = (sin(PI * t).toFloat() * intensity * 255f).toInt().coerceIn(0, 255)

        canvas.save()
        canvas.scale(sqScale, sqScale, centerX, centerY)
        canvas.clipPath(squircleClipPath)
        canvas.drawRect(squircleRect, sheenPaint)
        canvas.restore()
    }

    /** True underdamped harmonic oscillator spring: 1 - e^(-zeta*omega*t) * cos(omega_d * t) */
    private fun evalHarmonicSpring(t: Float, damping: Float, omega: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val decay = exp((-damping * omega * t).toDouble()).toFloat()
        val omegaD = omega * kotlin.math.sqrt((1f - damping * damping).coerceAtLeast(0.01f))
        return 1f - decay * cos((omegaD * t).toDouble()).toFloat()
    }

    /** Graceful staggered signal wave dip-and-brighten at 0.68..0.90 */
    private fun evalSignalWave(p: Float, delay: Float): Float {
        val t = normalized(p - delay, 0.68f, 0.88f)
        if (t <= 0f || t >= 1f) return 1f
        return 1f - 0.52f * sin(PI * t).toFloat()
    }

    private fun normalized(p: Float, start: Float, end: Float): Float {
        if (p <= start) return 0f
        if (p >= end) return 1f
        return (p - start) / (end - start)
    }

    private fun evalEase(p: Float, start: Float, end: Float, interpolator: PathInterpolator): Float {
        val n = normalized(p, start, end)
        if (n <= 0f) return 0f
        if (n >= 1f) return 1f
        return interpolator.getInterpolation(n)
    }
}
