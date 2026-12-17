package com.spellcast.duel.fx

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Procedural lightning using recursive midpoint displacement, with side branches. */
object LightningGen {
    /** Returns line segments packed as [x0,y0,x1,y1, ...] for Canvas.drawLines. */
    fun bolt(x0: Float, y0: Float, x1: Float, y1: Float, displace: Float, branches: Boolean = true): FloatArray {
        val out = ArrayList<Float>(256)
        subdivide(out, x0, y0, x1, y1, displace, 0, branches)
        return out.toFloatArray()
    }

    private fun subdivide(out: ArrayList<Float>, x0: Float, y0: Float, x1: Float, y1: Float, d: Float, depth: Int, branches: Boolean) {
        if (d < 4f || depth > 7) {
            out.add(x0); out.add(y0); out.add(x1); out.add(y1)
            return
        }
        // Midpoint displaced perpendicular to the segment.
        val mx = (x0 + x1) / 2f
        val my = (y0 + y1) / 2f
        val len = hypot(x1 - x0, y1 - y0).coerceAtLeast(1f)
        val nx = -(y1 - y0) / len
        val ny = (x1 - x0) / len
        val off = (Random.nextFloat() - 0.5f) * d
        val px = mx + nx * off
        val py = my + ny * off
        subdivide(out, x0, y0, px, py, d / 2f, depth + 1, branches)
        subdivide(out, px, py, x1, y1, d / 2f, depth + 1, branches)
        // Occasionally fork a short branch off the midpoint.
        if (branches && depth in 1..3 && Random.nextFloat() < 0.35f) {
            val ang = atan2(y1 - y0, x1 - x0) + (Random.nextFloat() - 0.5f) * 1.6f
            val bl = len * (0.3f + Random.nextFloat() * 0.3f)
            subdivide(out, px, py, px + cos(ang) * bl, py + sin(ang) * bl, d / 3f, depth + 2, false)
        }
    }
}

class Bolt(val segs: FloatArray, var life: Float, val maxLife: Float, val color: Int, val width: Float)

class Ring(val x: Float, val y: Float, val r0: Float, val r1: Float, var life: Float, val maxLife: Float, val color: Int, val width: Float)

class FloatText(
    var x: Float, var y: Float, val text: String, val color: Int, val size: Float,
    var life: Float, val maxLife: Float, val vy: Float, val pop: Boolean,
    /** Damage numbers: jump up, fall back with a bounce and wobble in size. */
    val bounce: Boolean = false,
) {
    var by = 0f
    var bvy = 0f
    var bvx = 0f
}

/**
 * All transient effects besides particles: lightning bolts, shockwave rings and floating text.
 */
class EffectLayer {
    val particles = ParticleSystem()
    private val bolts = ArrayList<Bolt>()
    private val rings = ArrayList<Ring>()
    private val texts = ArrayList<FloatText>()

    private val boltPaint = FxAssets.additive().apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val ringPaint = FxAssets.additive().apply { style = Paint.Style.STROKE }

    /** Tints particles, bolts and rings with the arena's light. */
    fun setTint(filter: android.graphics.ColorFilter?) {
        particles.setTint(filter)
        boltPaint.colorFilter = filter
        ringPaint.colorFilter = filter
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val textStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }

    fun clear() {
        particles.clear(); bolts.clear(); rings.clear(); texts.clear()
    }

    fun addBolt(x0: Float, y0: Float, x1: Float, y1: Float, color: Int, life: Float = 0.18f, width: Float = 4f, displace: Float = -1f) {
        val d = if (displace > 0f) displace else hypot(x1 - x0, y1 - y0) * 0.22f
        bolts.add(Bolt(LightningGen.bolt(x0, y0, x1, y1, d), life, life, color, width))
    }

    fun addRing(x: Float, y: Float, r0: Float, r1: Float, color: Int, life: Float = 0.5f, width: Float = 10f) {
        rings.add(Ring(x, y, r0, r1, life, life, color, width))
    }

    /** Removes floating texts (a legendary combo takes the whole screen). */
    fun clearTexts() { texts.clear() }

    /** The largest text size up to [size] at which [text] fits in [maxWidth] (with the pop scale). */
    fun fitSize(text: String, size: Float, maxWidth: Float): Float {
        textPaint.textSize = size * 1.2f
        val w = textPaint.measureText(text)
        return if (w <= maxWidth) size else size * maxWidth / w
    }

    /** Tests listen here to every floating text shown. */
    internal var onText: ((String) -> Unit)? = null

    fun addText(x: Float, y: Float, text: String, color: Int, size: Float, life: Float = 1.1f, vy: Float = -90f, pop: Boolean = true) {
        onText?.invoke(text)
        texts.add(FloatText(x, y, text, color, size, life, life, vy, pop))
    }

    /**
     * A damage number that jumps out of the hit, lands with a bounce and swells for a moment.
     * [strength] 0..1 makes it bigger and throws it higher.
     */
    fun addBounceText(x: Float, y: Float, text: String, color: Int, size: Float, strength: Float, life: Float = 1.3f) {
        val t = FloatText(x, y, text, color, size, life, life, -size * 0.6f, pop = true, bounce = true)
        t.bvy = -size * (9f + 5f * strength)
        t.bvx = (Random.nextFloat() - 0.5f) * size * 4f
        onText?.invoke(text)
        texts.add(t)
    }

    fun update(dt: Float) {
        particles.update(dt)
        bolts.removeAll { it.life -= dt; it.life <= 0f }
        rings.removeAll { it.life -= dt; it.life <= 0f }
        texts.removeAll {
            it.life -= dt
            it.y += it.vy * dt
            if (it.bounce) {
                // A little ball: up, down onto the hit point, a smaller bounce, then rest.
                it.bvy += it.size * 70f * dt
                it.by += it.bvy * dt
                it.x += it.bvx * dt
                it.bvx *= (1f - 3f * dt).coerceAtLeast(0f)
                if (it.by > 0f) { it.by = 0f; it.bvy = if (it.bvy > it.size * 2f) -it.bvy * 0.42f else 0f }
            }
            it.life <= 0f
        }
    }

    fun drawUnder(canvas: Canvas) {
        particles.drawSmoke(canvas)
    }

    fun drawOver(canvas: Canvas) {
        for (r in rings) {
            val t = 1f - r.life / r.maxLife
            val ease = 1f - (1f - t) * (1f - t)
            val rad = r.r0 + (r.r1 - r.r0) * ease
            val a = 1f - t
            ringPaint.color = ParticleSystem.withAlpha(r.color, a * 0.35f)
            ringPaint.strokeWidth = r.width * 3f * (1f - t * 0.5f)
            canvas.drawCircle(r.x, r.y, rad, ringPaint)
            ringPaint.color = ParticleSystem.withAlpha(r.color, a)
            ringPaint.strokeWidth = r.width * (1f - t * 0.6f)
            canvas.drawCircle(r.x, r.y, rad, ringPaint)
        }
        particles.drawGlow(canvas)
        for (b in bolts) drawBolt(canvas, b.segs, b.color, b.width, b.life / b.maxLife)
        for (t in texts) {
            val p = 1f - t.life / t.maxLife
            val age = t.maxLife - t.life
            val scale = when {
                // An elastic pop: overshoots, then settles with a wobble.
                t.bounce -> 1f + 0.55f * kotlin.math.exp(-age * 7f) * cos(age * 26f) - (if (age < 0.05f) (0.05f - age) * 10f else 0f)
                t.pop -> if (p < 0.15f) 0.6f + p / 0.15f * 0.6f else 1.2f - min(0.2f, (p - 0.15f))
                else -> 1f
            }
            val alpha = if (p > 0.7f) (1f - p) / 0.3f else 1f
            val ty = t.y + t.by
            textStroke.textSize = t.size * scale
            textStroke.strokeWidth = t.size * 0.16f
            textStroke.color = ParticleSystem.withAlpha(0xFF120818.toInt(), alpha * 0.85f)
            canvas.drawText(t.text, t.x, ty, textStroke)
            textPaint.textSize = t.size * scale
            textPaint.color = ParticleSystem.withAlpha(t.color, alpha)
            textPaint.setShadowLayer(t.size * 0.35f, 0f, 0f, ParticleSystem.withAlpha(t.color, alpha))
            canvas.drawText(t.text, t.x, ty, textPaint)
        }
    }

    /** Three passes: wide faint halo, colored body, white-hot core. */
    fun drawBolt(canvas: Canvas, segs: FloatArray, color: Int, width: Float, alpha: Float) {
        boltPaint.color = ParticleSystem.withAlpha(color, 0.18f * alpha)
        boltPaint.strokeWidth = width * 5f
        canvas.drawLines(segs, boltPaint)
        boltPaint.color = ParticleSystem.withAlpha(color, 0.65f * alpha)
        boltPaint.strokeWidth = width * 1.8f
        canvas.drawLines(segs, boltPaint)
        boltPaint.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), alpha)
        boltPaint.strokeWidth = width * 0.6f
        canvas.drawLines(segs, boltPaint)
    }
}

/** Camera-style effects: shake, flash, zoom and time scale (slow motion). */
class ScreenFx {
    private var shake = 0f
    var flashColor = 0
        private set
    private var flash = 0f
    var zoom = 1f
        private set
    private var zoomTarget = 1f
    var zoomX = 0f
    var zoomY = 0f
    var timeScale = 1f
        private set
    private var slowTimer = 0f
    /** Hit-stop: the action freezes for a few frames on a strong hit (real seconds left). */
    private var stopTimer = 0f
    val stopped: Boolean get() = stopTimer > 0f
    var offsetX = 0f
        private set
    var offsetY = 0f
        private set

    /** A soft additive glow that blooms out of a point and fades (big combo moments). */
    var bloom = 0f
        private set
    private var bloomColor = 0
    private var bloomX = 0f
    private var bloomY = 0f

    fun shake(amount: Float) { shake = maxOf(shake, amount) }
    /** Freezes the action for [seconds] (about 0.05-0.08 s) so a strong hit lands with weight. */
    fun hitStop(seconds: Float) { stopTimer = maxOf(stopTimer, seconds.coerceAtMost(0.1f)) }
    fun bloom(color: Int, strength: Float, x: Float, y: Float) {
        if (strength < bloom) return
        bloom = strength; bloomColor = color; bloomX = x; bloomY = y
    }
    fun flash(color: Int, strength: Float = 1f) { flashColor = color; flash = maxOf(flash, strength) }
    fun slowMo(seconds: Float, scale: Float, zoomTo: Float, x: Float, y: Float) {
        slowTimer = seconds; timeScale = scale; zoomTarget = zoomTo; zoomX = x; zoomY = y
    }

    fun reset() {
        bloom = 0f
        stopTimer = 0f
        shake = 0f; flash = 0f; zoom = 1f; zoomTarget = 1f; timeScale = 1f; slowTimer = 0f; offsetX = 0f; offsetY = 0f
    }

    /** [dt] is real (unscaled) time. */
    fun update(dt: Float) {
        if (stopTimer > 0f) stopTimer -= dt
        shake = (shake - dt * shake * 6f - dt * 4f).coerceAtLeast(0f)
        offsetX = (Random.nextFloat() - 0.5f) * 2f * shake
        offsetY = (Random.nextFloat() - 0.5f) * 2f * shake
        flash = (flash - dt * 3.5f).coerceAtLeast(0f)
        bloom = (bloom - dt * 1.4f).coerceAtLeast(0f)
        if (slowTimer > 0f) {
            slowTimer -= dt
            if (slowTimer <= 0f) { timeScale = 1f; zoomTarget = 1f }
        }
        zoom += (zoomTarget - zoom) * min(1f, dt * 5f)
    }

    fun apply(canvas: Canvas) {
        canvas.translate(offsetX, offsetY)
        if (zoom != 1f) canvas.scale(zoom, zoom, zoomX, zoomY)
    }

    private val bloomPaint = FxAssets.additive().apply { isDither = true }

    /**
     * Draws the [bloom] glow over a [w] x [h] screen in three passes, like a real bloom: a wide,
     * faint color haze, a mid glow and a small white-hot core. Together they fall off smoothly.
     */
    fun drawBloom(canvas: Canvas, w: Float, h: Float) {
        if (bloom <= 0f) return
        val a = bloom.coerceAtMost(1f)
        val r = maxOf(w, h) * (0.45f + (1f - a) * 0.4f)
        bloomPass(canvas, w, h, r * 1.25f, ParticleSystem.withAlpha(bloomColor, a * 0.22f), ParticleSystem.withAlpha(bloomColor, a * 0.12f))
        bloomPass(canvas, w, h, r * 0.6f, ParticleSystem.withAlpha(bloomColor, a * 0.4f), ParticleSystem.withAlpha(bloomColor, a * 0.18f))
        bloomPass(canvas, w, h, r * 0.22f, ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), a * 0.5f), ParticleSystem.withAlpha(bloomColor, a * 0.25f))
        bloomPaint.shader = null
    }

    private fun bloomPass(canvas: Canvas, w: Float, h: Float, r: Float, center: Int, mid: Int) {
        bloomPaint.shader = android.graphics.RadialGradient(
            bloomX, bloomY, r, intArrayOf(center, mid, 0), floatArrayOf(0f, 0.4f, 1f), android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawRect(maxOf(0f, bloomX - r), maxOf(0f, bloomY - r), minOf(w, bloomX + r), minOf(h, bloomY + r), bloomPaint)
    }

    fun drawFlash(canvas: Canvas, paint: Paint) {
        if (flash <= 0f) return
        paint.color = ParticleSystem.withAlpha(flashColor, flash.coerceAtMost(1f) * 0.38f)
        canvas.drawPaint(paint)
    }
}

/** Draws a glowing polyline (used for casting trails and rune icons). */
class GlowStroke {
    private val path = Path()
    private val paint = FxAssets.additive().apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun draw(canvas: Canvas, xs: FloatArray, ys: FloatArray, n: Int, color: Int, width: Float, alpha: Float = 1f) {
        if (n < 2) return
        path.rewind()
        path.moveTo(xs[0], ys[0])
        for (i in 1 until n) {
            // Quadratic smoothing through midpoints.
            val mx = (xs[i - 1] + xs[i]) / 2f
            val my = (ys[i - 1] + ys[i]) / 2f
            path.quadTo(xs[i - 1], ys[i - 1], mx, my)
        }
        path.lineTo(xs[n - 1], ys[n - 1])
        paint.color = ParticleSystem.withAlpha(color, 0.15f * alpha)
        paint.strokeWidth = width * 4.5f
        canvas.drawPath(path, paint)
        paint.color = ParticleSystem.withAlpha(color, 0.45f * alpha)
        paint.strokeWidth = width * 2.2f
        canvas.drawPath(path, paint)
        paint.color = ParticleSystem.withAlpha(color, 0.95f * alpha)
        paint.strokeWidth = width
        canvas.drawPath(path, paint)
        paint.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.9f * alpha)
        paint.strokeWidth = width * 0.35f
        canvas.drawPath(path, paint)
    }
}
