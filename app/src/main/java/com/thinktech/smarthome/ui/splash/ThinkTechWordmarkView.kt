package com.thinktech.smarthome.ui.splash

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.animation.PathInterpolator
import androidx.core.content.res.ResourcesCompat
import com.thinktech.smarthome.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Apple Keynote-grade 60/120fps Hardware-Accelerated Kinetic Typography View.
 *
 * Replaces jittery TextView layout-mutating animations with pure subpixel GPU Canvas rendering:
 *  - True optical typography split: InterDisplay Medium ("Think") + InterDisplay Bold ("Tech")
 *    and InterText Regular ("Intelligent Living") — mirroring SF Pro Display / SF Pro Text.
 *  - Per-glyph liquid spring cascade with exact native pair kerning preserved and zero requestLayout().
 *  - Subpixel floating-point tracking condensation + optical focus scale-settle per letter.
 *  - Diagonal brushed-glass specular luminance sweep clipped strictly to letterforms (SRC_ATOP).
 *  - Center-out feathered optical veil reveal for the tagline.
 */
class ThinkTechWordmarkView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class GlyphLayout(
        val charStr: String,
        val isAccent: Boolean,
        val baseX: Float,
        val centerOffsetNorm: Float, // -1.0 (far left) .. +1.0 (far right)
        val advance: Float
    )

    private data class TagGlyph(
        val charStr: String,
        val baseX: Float,
        val leftToRightNorm: Float,   // 0.0 (left) .. 1.0 (right)
        val centerOffsetNorm: Float   // -1.0 (far left) .. +1.0 (far right)
    )

    private val appleQuintOut = PathInterpolator(0.16f, 1f, 0.3f, 1f)
    private val appleEaseInOut = PathInterpolator(0.42f, 0f, 0.58f, 1f)

    private val thinkWord = "Think"
    private val techWord = "Tech"
    private val taglineText = "Intelligent Living"

    private val thinkTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.inter_display_medium) ?: Typeface.DEFAULT
    private val techTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.inter_display_bold) ?: Typeface.DEFAULT_BOLD
    private val taglineTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.inter_text_regular) ?: Typeface.DEFAULT

    // Pre-allocated paints (zero per-frame object allocations in onDraw)
    private val thinkPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = thinkTypeface
        color = Color.parseColor("#1D1D1F") // Apple Space Obsidian
        letterSpacing = -0.032f
    }

    private val techPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = techTypeface
        color = Color.parseColor("#0A59F7")
        letterSpacing = -0.032f
    }

    private val focusEchoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

    private val taglinePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = taglineTypeface
        color = Color.parseColor("#6E6E73") // Apple Secondary Titanium Ink
        letterSpacing = 0.015f
    }

    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    }

    private var techGradient: LinearGradient? = null
    private var sheenShader: LinearGradient? = null
    private val sheenMatrix = Matrix()

    private var glyphs: List<GlyphLayout> = emptyList()
    private var tagGlyphs: List<TagGlyph> = emptyList()

    private var wordmarkBaselineY = 0f
    private var wordmarkTopY = 0f
    private var wordmarkBottomY = 0f
    private var wordmarkLeftX = 0f
    private var wordmarkRightX = 0f
    private var taglineBaselineY = 0f

    /** Normalized animation progress 0.0 -> 1.0 */
    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val density = resources.displayMetrics.density
        val desiredWidth = (320f * density).toInt()
        val desiredHeight = (108f * density).toInt()
        val resolvedWidth = resolveSize(desiredWidth, widthMeasureSpec)
        val resolvedHeight = resolveSize(desiredHeight, heightMeasureSpec)
        setMeasuredDimension(resolvedWidth, resolvedHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        val density = resources.displayMetrics.density
        val metrics = resources.displayMetrics

        val wordTextSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 40f, metrics)
            .coerceAtMost(w * 0.145f)
        val tagTextSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13.8f, metrics)
            .coerceAtMost(w * 0.048f)

        thinkPaint.textSize = wordTextSize
        techPaint.textSize = wordTextSize
        taglinePaint.textSize = tagTextSize

        // Measure exact native kerning widths for "Think" and "Tech"
        val thinkWidth = thinkPaint.measureText(thinkWord)
        val techWidth = techPaint.measureText(techWord)
        val seamKernAdjust = -0.6f * density // Tight optical seam between 'k' and 'T'
        val totalWordWidth = thinkWidth + seamKernAdjust + techWidth

        val startX = (w - totalWordWidth) * 0.5f
        val fm = techPaint.fontMetrics
        val textHeight = fm.descent - fm.ascent
        wordmarkBaselineY = 18f * density - fm.ascent
        wordmarkTopY = wordmarkBaselineY + fm.ascent - 6f * density
        wordmarkBottomY = wordmarkBaselineY + fm.descent + 6f * density
        wordmarkLeftX = startX - 16f * density
        wordmarkRightX = startX + totalWordWidth + 16f * density

        val centerX = w * 0.5f
        val halfSpan = (totalWordWidth * 0.5f).coerceAtLeast(1f)

        val builtGlyphs = ArrayList<GlyphLayout>(thinkWord.length + techWord.length)

        // Preserve authentic font pair kerning by measuring cumulative prefixes
        var prevAdvance = 0f
        for (i in thinkWord.indices) {
            val nextAdvance = thinkPaint.measureText(thinkWord, 0, i + 1)
            val gx = startX + prevAdvance
            val gw = nextAdvance - prevAdvance
            val normOffset = ((gx + gw * 0.5f) - centerX) / halfSpan
            builtGlyphs.add(
                GlyphLayout(
                    charStr = thinkWord.substring(i, i + 1),
                    isAccent = false,
                    baseX = gx,
                    centerOffsetNorm = normOffset,
                    advance = gw
                )
            )
            prevAdvance = nextAdvance
        }

        val techStartX = startX + thinkWidth + seamKernAdjust
        prevAdvance = 0f
        for (i in techWord.indices) {
            val nextAdvance = techPaint.measureText(techWord, 0, i + 1)
            val gx = techStartX + prevAdvance
            val gw = nextAdvance - prevAdvance
            val normOffset = ((gx + gw * 0.5f) - centerX) / halfSpan
            builtGlyphs.add(
                GlyphLayout(
                    charStr = techWord.substring(i, i + 1),
                    isAccent = true,
                    baseX = gx,
                    centerOffsetNorm = normOffset,
                    advance = gw
                )
            )
            prevAdvance = nextAdvance
        }
        glyphs = builtGlyphs

        // Deep Apple/Harmony optical sapphire gradient across "Tech"
        techGradient = LinearGradient(
            techStartX,
            wordmarkBaselineY + fm.ascent,
            techStartX + techWidth,
            wordmarkBaselineY + fm.descent,
            intArrayOf(
                Color.parseColor("#0A59F7"),
                Color.parseColor("#1677FF"),
                Color.parseColor("#0095D9")
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        techPaint.shader = techGradient

        // Diagonal brushed-glass luminance sheen ribbon (applied strictly via SRC_ATOP)
        val sheenWidth = totalWordWidth * 0.42f
        sheenShader = LinearGradient(
            -sheenWidth,
            -textHeight * 0.45f,
            sheenWidth,
            textHeight * 0.45f,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(120, 255, 255, 255),
                Color.argb(175, 232, 245, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.44f, 0.54f, 1f),
            Shader.TileMode.CLAMP
        )
        sheenPaint.shader = sheenShader

        // Measure tagline glyphs with exact kerning for silky left-to-right optical curtain reveal
        val tagTotalWidth = taglinePaint.measureText(taglineText)
        val tagStartX = (w - tagTotalWidth) * 0.5f
        val tagSpan = tagTotalWidth.coerceAtLeast(1f)
        val tagHalfSpan = (tagTotalWidth * 0.5f).coerceAtLeast(1f)
        val tagFm = taglinePaint.fontMetrics
        taglineBaselineY = wordmarkBaselineY + fm.descent + 12f * density - tagFm.ascent

        val builtTag = ArrayList<TagGlyph>(taglineText.length)
        var prevTag = 0f
        for (i in taglineText.indices) {
            val nextTag = taglinePaint.measureText(taglineText, 0, i + 1)
            val gx = tagStartX + prevTag
            val gw = nextTag - prevTag
            val gCenter = gx + gw * 0.5f
            val ltrNorm = ((gCenter - tagStartX) / tagSpan).coerceIn(0f, 1f)
            val centerNorm = ((gCenter - centerX) / tagHalfSpan).coerceIn(-1f, 1f)
            builtTag.add(
                TagGlyph(
                    charStr = taglineText.substring(i, i + 1),
                    baseX = gx,
                    leftToRightNorm = ltrNorm,
                    centerOffsetNorm = centerNorm
                )
            )
            prevTag = nextTag
        }
        tagGlyphs = builtTag
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0 || glyphs.isEmpty()) return

        val p = progress
        val density = resources.displayMetrics.density

        // 1. Wordmark ("ThinkTech") — Per-glyph liquid spring + optical focus pull + brushed sheen
        val wordActive = p >= 0.34f
        if (wordActive) {
            val sheenT = normalized(p, 0.58f, 0.84f)
            val needsSheenLayer = sheenT > 0f && sheenT < 1f

            val layerId = if (needsSheenLayer) {
                canvas.saveLayer(
                    wordmarkLeftX,
                    wordmarkTopY - 20f * density,
                    wordmarkRightX,
                    wordmarkBottomY + 20f * density,
                    null
                )
            } else {
                -1
            }

            val riseDist = 14f * density
            val trackingSpread = 5.5f * density
            val glyphMidY = (wordmarkTopY + wordmarkBottomY) * 0.5f

            for (i in glyphs.indices) {
                val g = glyphs[i]
                val gStart = 0.35f + i * 0.017f
                val gDuration = 0.24f
                val t = normalized(p, gStart, gStart + gDuration)
                if (t <= 0f) continue

                val easedMove = appleQuintOut.getInterpolation(t)
                val springScale = evalHarmonicSpring(t, damping = 0.78f, omega = 12.5f)
                val alphaProg = appleQuintOut.getInterpolation(normalized(p, gStart, gStart + 0.14f))

                val dy = riseDist * (1f - easedMove)
                val dx = g.centerOffsetNorm * trackingSpread * (1f - easedMove)
                val scale = 0.89f + 0.11f * springScale

                val basePaint = if (g.isAccent) techPaint else thinkPaint
                val pivotX = g.baseX + dx + g.advance * 0.5f
                val pivotY = glyphMidY + dy

                // Optical focus-pull soft halo (dissolves cleanly to 0 as letter snaps into sharp focus)
                val defocus = (1f - easedMove).coerceIn(0f, 1f)
                if (defocus > 0.04f) {
                    focusEchoPaint.set(basePaint)
                    focusEchoPaint.alpha = (alphaProg * defocus * 46f).toInt().coerceIn(0, 255)
                    val spread = 1.6f * density * defocus
                    canvas.save()
                    canvas.scale(scale * (1f + 0.03f * defocus), scale * (1f + 0.03f * defocus), pivotX, pivotY)
                    canvas.drawText(g.charStr, g.baseX + dx - spread, wordmarkBaselineY + dy, focusEchoPaint)
                    canvas.drawText(g.charStr, g.baseX + dx + spread, wordmarkBaselineY + dy, focusEchoPaint)
                    canvas.restore()
                }

                // Crisp primary optical glyph
                basePaint.alpha = (alphaProg * 255f).toInt().coerceIn(0, 255)
                canvas.save()
                canvas.scale(scale, scale, pivotX, pivotY)
                canvas.drawText(g.charStr, g.baseX + dx, wordmarkBaselineY + dy, basePaint)
                canvas.restore()
            }

            // Diagonal Cupertino specular luminance sweep clipped strictly to letterforms
            if (needsSheenLayer) {
                val shader = sheenShader
                if (shader != null) {
                    val easedSheen = appleEaseInOut.getInterpolation(sheenT)
                    val travelStart = wordmarkLeftX - (wordmarkRightX - wordmarkLeftX) * 0.25f
                    val travelEnd = wordmarkRightX + (wordmarkRightX - wordmarkLeftX) * 0.25f
                    val sx = travelStart + (travelEnd - travelStart) * easedSheen
                    sheenMatrix.reset()
                    sheenMatrix.setTranslate(sx, glyphMidY)
                    shader.setLocalMatrix(sheenMatrix)
                    sheenPaint.alpha = (sin(PI * sheenT).toFloat() * 195f).toInt().coerceIn(0, 255)
                    canvas.drawRect(wordmarkLeftX, wordmarkTopY, wordmarkRightX, wordmarkBottomY, sheenPaint)
                }
                canvas.restoreToCount(layerId)
            }
        }

        // 2. Tagline ("Intelligent Living") — Silky left-to-right optical curtain + gentle float
        if (p >= 0.55f && tagGlyphs.isNotEmpty()) {
            val tagLift = 9f * density
            val tagSpread = 3.2f * density
            val globalEase = appleQuintOut.getInterpolation(normalized(p, 0.56f, 0.78f))
            val dy = tagLift * (1f - globalEase)

            for (tg in tagGlyphs) {
                // Smooth feathered left-to-right light curtain synced with wordmark sheen
                val delay = tg.leftToRightNorm * 0.075f
                val alphaT = normalized(p, 0.56f + delay, 0.73f + delay)
                if (alphaT <= 0f) continue

                val alphaEase = appleQuintOut.getInterpolation(alphaT)
                val dx = tg.centerOffsetNorm * tagSpread * (1f - globalEase)

                taglinePaint.alpha = (alphaEase * 255f).toInt().coerceIn(0, 255)
                canvas.drawText(tg.charStr, tg.baseX + dx, taglineBaselineY + dy, taglinePaint)
            }
        }
    }

    /** True underdamped harmonic oscillator spring: 1 - e^(-zeta*omega*t) * cos(omega_d * t) */
    private fun evalHarmonicSpring(t: Float, damping: Float, omega: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val decay = exp((-damping * omega * t).toDouble()).toFloat()
        val omegaD = omega * sqrt((1f - damping * damping).coerceAtLeast(0.01f))
        return 1f - decay * cos((omegaD * t).toDouble()).toFloat()
    }

    private fun normalized(p: Float, start: Float, end: Float): Float {
        if (p <= start) return 0f
        if (p >= end) return 1f
        return (p - start) / (end - start)
    }
}
