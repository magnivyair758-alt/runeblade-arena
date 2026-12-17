package com.spellcast.duel.fx

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Shared paints and pre-rendered sprites. */
object FxAssets {
    /**
     * Soft white radial glow as an ALPHA_8 mask: drawing it tints it with the paint color.
     * 128 px with a Gaussian-like falloff, so big glows stay smooth (no rings, no visible pixels).
     */
    val glow: Bitmap by lazy { softMask(128, 255f, 4.5f) }

    /** A softer, wider puff used for smoke. */
    val puff: Bitmap by lazy { softMask(128, 200f, 2.8f) }

    /** alpha(r) = peak * exp(-k r²) * (1 - r⁴), r = 0..1 from the center: smooth to exactly 0 at the edge. */
    private fun softMask(size: Int, peak: Float, k: Float): Bitmap {
        val n = 12
        val stops = FloatArray(n) { it / (n - 1f) }
        val alphas = IntArray(n) { i ->
            val r = stops[i]
            (peak * kotlin.math.exp(-k * r * r) * (1f - r * r * r * r)).toInt().coerceIn(0, 255)
        }
        return radialMask(size, stops, alphas)
    }

    private fun radialMask(size: Int, stops: FloatArray, alphas: IntArray): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val colors = IntArray(alphas.size) { (alphas[it] shl 24) or 0xFFFFFF }
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        p.shader = RadialGradient(size / 2f, size / 2f, size / 2f, colors, stops, Shader.TileMode.CLAMP)
        c.drawCircle(size / 2f, size / 2f, size / 2f, p)
        val alpha = bmp.extractAlpha()
        bmp.recycle()
        return alpha
    }

    fun additive(): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
}

/** Particle kinds. */
object PK {
    const val GLOW = 0     // additive soft sprite
    const val SPARK = 1    // additive streak along velocity
    const val SMOKE = 2    // normal-blend dark puff that grows
    const val FIRE = 3     // additive sprite that cools from color to color2
}

/**
 * Struct-of-arrays particle system: no allocation per particle, swap-remove on death.
 * Handles several thousand particles per frame.
 */
class ParticleSystem(private val capacity: Int = 6000) {
    private val x = FloatArray(capacity)
    private val y = FloatArray(capacity)
    private val vx = FloatArray(capacity)
    private val vy = FloatArray(capacity)
    private val life = FloatArray(capacity)
    private val maxLife = FloatArray(capacity)
    private val size0 = FloatArray(capacity)
    private val size1 = FloatArray(capacity)
    private val drag = FloatArray(capacity)
    private val grav = FloatArray(capacity)
    private val color = IntArray(capacity)
    private val color2 = IntArray(capacity)
    private val kind = ByteArray(capacity)
    var count = 0
        private set

    private val addPaint = FxAssets.additive()
    private val sparkPaint = FxAssets.additive().apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val smokePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()

    fun clear() { count = 0 }

    /**
     * Share of new particles actually made (1 = all), set from the graphics quality. When the
     * pool is nearly full it makes even fewer, so a busy moment never stalls a frame.
     */
    var density = 1f

    /** The arena's light on glowing particles (null = none). */
    fun setTint(filter: android.graphics.ColorFilter?) {
        addPaint.colorFilter = filter
        sparkPaint.colorFilter = filter
    }

    fun spawn(
        k: Int, px: Float, py: Float, pvx: Float, pvy: Float, lifeS: Float,
        s0: Float, s1: Float, c: Int, c2: Int = c, dragK: Float = 0f, gravity: Float = 0f,
    ) {
        val d = if (count > capacity * 3 / 4) density * 0.5f else density
        if (d < 1f && Random.nextFloat() > d) return
        val i = if (count < capacity) count++ else Random.nextInt(capacity) // overwrite when full
        x[i] = px; y[i] = py; vx[i] = pvx; vy[i] = pvy
        life[i] = lifeS; maxLife[i] = lifeS
        size0[i] = s0; size1[i] = s1
        color[i] = c; color2[i] = c2
        drag[i] = dragK; grav[i] = gravity
        kind[i] = k.toByte()
    }

    fun update(dt: Float) {
        var i = 0
        while (i < count) {
            life[i] -= dt
            if (life[i] <= 0f) {
                val last = --count
                if (i != last) copy(last, i)
                continue
            }
            val d = 1f - drag[i] * dt
            vx[i] *= d
            vy[i] = vy[i] * d + grav[i] * dt
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            i++
        }
    }

    private fun copy(from: Int, to: Int) {
        x[to] = x[from]; y[to] = y[from]; vx[to] = vx[from]; vy[to] = vy[from]
        life[to] = life[from]; maxLife[to] = maxLife[from]
        size0[to] = size0[from]; size1[to] = size1[from]
        color[to] = color[from]; color2[to] = color2[from]
        drag[to] = drag[from]; grav[to] = grav[from]; kind[to] = kind[from]
    }

    /** Smoke uses normal blending and is drawn first, under the glowing stuff. */
    fun drawSmoke(canvas: Canvas) {
        val sprite = FxAssets.puff
        for (i in 0 until count) {
            if (kind[i].toInt() != PK.SMOKE) continue
            val t = 1f - life[i] / maxLife[i]
            val s = size0[i] + (size1[i] - size0[i]) * t
            val a = (1f - t) * (1f - t)
            smokePaint.color = withAlpha(color[i], a)
            rect.set(x[i] - s, y[i] - s, x[i] + s, y[i] + s)
            canvas.drawBitmap(sprite, null, rect, smokePaint)
        }
    }

    fun drawGlow(canvas: Canvas) {
        val sprite = FxAssets.glow
        for (i in 0 until count) {
            val k = kind[i].toInt()
            if (k == PK.SMOKE) continue
            val t = 1f - life[i] / maxLife[i]
            val s = size0[i] + (size1[i] - size0[i]) * t
            val fade = 1f - t
            when (k) {
                PK.SPARK -> {
                    sparkPaint.color = withAlpha(color[i], fade)
                    sparkPaint.strokeWidth = s
                    val len = 0.045f
                    canvas.drawLine(x[i], y[i], x[i] - vx[i] * len, y[i] - vy[i] * len, sparkPaint)
                }
                PK.FIRE -> {
                    addPaint.color = withAlpha(lerpColor(color[i], color2[i], t), fade)
                    rect.set(x[i] - s, y[i] - s, x[i] + s, y[i] + s)
                    canvas.drawBitmap(sprite, null, rect, addPaint)
                }
                else -> {
                    addPaint.color = withAlpha(color[i], fade)
                    rect.set(x[i] - s, y[i] - s, x[i] + s, y[i] + s)
                    canvas.drawBitmap(sprite, null, rect, addPaint)
                }
            }
        }
    }

    // ---------- emitters ----------

    fun burst(
        px: Float, py: Float, n: Int, speed: Float, c: Int, size: Float = 14f, lifeS: Float = 0.7f,
        k: Int = PK.GLOW, c2: Int = c, gravity: Float = 0f, dragK: Float = 2.2f,
    ) {
        repeat(n) {
            val a = Random.nextFloat() * TWO_PI
            val sp = speed * (0.25f + Random.nextFloat() * 0.75f)
            spawn(
                k, px, py, cos(a) * sp, sin(a) * sp, lifeS * (0.5f + Random.nextFloat() * 0.6f),
                size * (0.6f + Random.nextFloat() * 0.6f), size * 0.15f, c, c2, dragK, gravity
            )
        }
    }

    fun sparks(px: Float, py: Float, n: Int, speed: Float, c: Int, width: Float = 3f, lifeS: Float = 0.5f, gravity: Float = 600f) {
        repeat(n) {
            val a = Random.nextFloat() * TWO_PI
            val sp = speed * (0.35f + Random.nextFloat() * 0.65f)
            spawn(PK.SPARK, px, py, cos(a) * sp, sin(a) * sp, lifeS * (0.5f + Random.nextFloat() * 0.7f), width, width * 0.3f, c, c, 1.5f, gravity)
        }
    }

    fun smoke(px: Float, py: Float, n: Int, size: Float, c: Int = 0xFF2A2333.toInt(), lifeS: Float = 1.2f) {
        repeat(n) {
            val a = Random.nextFloat() * TWO_PI
            val sp = 30f + Random.nextFloat() * 70f
            spawn(PK.SMOKE, px, py, cos(a) * sp, sin(a) * sp - 30f, lifeS * (0.6f + Random.nextFloat() * 0.6f), size * 0.5f, size * (1.2f + Random.nextFloat()), c, c, 1.2f, -20f)
        }
    }

    companion object {
        const val TWO_PI = (Math.PI * 2).toFloat()

        fun withAlpha(c: Int, a: Float): Int {
            val base = (c ushr 24) and 0xFF
            val na = (base * a.coerceIn(0f, 1f)).toInt()
            return (na shl 24) or (c and 0xFFFFFF)
        }

        fun lerpColor(a: Int, b: Int, t: Float): Int {
            val ar = (a shr 16) and 0xFF; val ag = (a shr 8) and 0xFF; val ab = a and 0xFF; val aa = (a ushr 24)
            val br = (b shr 16) and 0xFF; val bg = (b shr 8) and 0xFF; val bb = b and 0xFF; val ba = (b ushr 24)
            val r = (ar + (br - ar) * t).toInt(); val g = (ag + (bg - ag) * t).toInt()
            val bl = (ab + (bb - ab) * t).toInt(); val al = (aa + (ba - aa) * t).toInt()
            return (al shl 24) or (r shl 16) or (g shl 8) or bl
        }
    }
}
