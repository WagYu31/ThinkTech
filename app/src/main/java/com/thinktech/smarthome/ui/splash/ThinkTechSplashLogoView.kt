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
 *  - 0.02..0.27 : Laser-sharp PathMeasure wireframe house draw with subtle luminous tip
 *  - 0.14..0.54 : Sculpted ceramic squircle materializes with underdamped harmonic spring physics,
 *                 house fills with deep optical sapphire gradient, T cutout carves cleanly
 *  - 0.38..0.64 : Cyan wireless dot pops with spring momentum + dual arcs sweep outward via PathMeasure
 *  - 0.38..0.72 : Signature diagonal glass specular sheen glides smoothly inside the ceramic emblem
 */
class ThinkTechSplashLogoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val appleEaseOut = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private val appleEaseInOut = PathInterpolator(0.42f, 0f, 0.58f, 1f)

    // Pre-allocated paints (zero per-frame allocations in onDraw)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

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

        // Sculpted Apple ceramic squircle ~116dp centered cleanly inside stage
        squircleSize = minOf(w * 0.68f, h * 0.72f, 116f * density)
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

        // Realistic soft GPU contact + ambient shadow beneath ceramic squircle
        shadowPaint.shader = RadialGradient(
            centerX,
            centerY + squircleSize * 0.08f,
            squircleSize * 0.66f,
            intArrayOf(
                Color.argb(30, 10, 28, 66),
                Color.argb(10, 10, 28, 66),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.56f, 1f),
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

        // 1. Sculpted Apple Ceramic Squircle Housing with true underdamped harmonic spring physics
        val sqT = normalized(p, 0.14f, 0.52f)
        val sqSpring = if (sqT <= 0f) 0f else evalHarmonicSpring(sqT, damping = 0.68f, omega = 11.5f)
        val sqAlpha = evalEase(p, 0.14f, 0.30f, appleEaseOut)

        if (sqAlpha > 0.001f) {
            val sqScale = 0.76f + 0.24f * sqSpring

            // Soft GPU studio shadow beneath squircle
            shadowPaint.alpha = (sqAlpha * 255f).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.scale(sqScale, sqScale, centerX, centerY)
            canvas.drawCircle(centerX, centerY + squircleSize * 0.08f, squircleSize * 0.66f, shadowPaint)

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

        // 2c. Cyan wireless origin dot with harmonic pop (settles rock-solid, no blinking)
        val dotT = normalized(p, 0.34f, 0.54f)
        if (dotT > 0f) {
            val dotScale = evalHarmonicSpring(dotT, damping = 0.58f, omega = 14f).coerceAtLeast(0f)
            dotPaint.alpha = (evalEase(p, 0.34f, 0.40f, appleEaseOut) * 255f).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.scale(dotScale, dotScale, 50f, 16f)
            canvas.drawCircle(50f, 16f, 3.55f, dotPaint)
            canvas.restore()
        }

        // 2d. Inner wireless arc sweep via PathMeasure
        val arc1Prog = evalEase(p, 0.39f, 0.52f, appleEaseOut)
        if (arc1Prog > 0.001f) {
            arc1SegPath.reset()
            arc1Measure.getSegment(0f, arc1Measure.length * arc1Prog, arc1SegPath, true)
            arc1Paint.alpha = (arc1Prog.coerceAtMost(1f) * 255f).toInt().coerceIn(0, 255)
            canvas.drawPath(arc1SegPath, arc1Paint)
        }

        // 2e. Outer wireless arc sweep via PathMeasure
        val arc2Prog = evalEase(p, 0.45f, 0.58f, appleEaseOut)
        if (arc2Prog > 0.001f) {
            arc2SegPath.reset()
            arc2Measure.getSegment(0f, arc2Measure.length * arc2Prog, arc2SegPath, true)
            arc2Paint.alpha = (arc2Prog.coerceAtMost(1f) * 255f).toInt().coerceIn(0, 255)
            canvas.drawPath(arc2SegPath, arc2Paint)
        }

        canvas.restore()

        // 3. Signature Apple Diagonal Optical Specular Glass Sheen sweeping across the ceramic emblem
        //    and seamlessly handing off light momentum to the ThinkTech wordmark sheen (0.58..0.84)
        drawGlassSheen(canvas, p, start = 0.36f, end = 0.66f, intensity = 0.82f, sqScale = 0.76f + 0.24f * sqSpring)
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
