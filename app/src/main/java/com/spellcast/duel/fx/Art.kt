package com.spellcast.duel.fx

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.spellcast.duel.game.Spell
import com.spellcast.duel.recognition.SpellTemplates
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Dark fantasy sky with nebula and twinkling stars, or a magical tint over the camera feed. */
class SkyBackground {
    private val starX = FloatArray(140) { Random.nextFloat() }
    private val starY = FloatArray(140) { Random.nextFloat() }
    private val starS = FloatArray(140) { 0.5f + Random.nextFloat() * 1.6f }
    private val starP = FloatArray(140) { Random.nextFloat() * 6.28f }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val add = FxAssets.additive()
    private var cachedH = 0
    private var cachedCam = false
    private var sky: Shader? = null
    private val rect = RectF()

    fun draw(canvas: Canvas, w: Int, h: Int, time: Float, camera: Boolean, density: Float) {
        if (sky == null || cachedH != h || cachedCam != camera) {
            cachedH = h
            cachedCam = camera
            sky = if (camera) LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(0xD8100524.toInt(), 0x8C1A0A3A.toInt(), 0x80120A2E.toInt(), 0xE0080312.toInt()),
                floatArrayOf(0f, 0.35f, 0.7f, 1f), Shader.TileMode.CLAMP
            ) else LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(0xFF0B0420.toInt(), 0xFF1A0838.toInt(), 0xFF120626.toInt(), 0xFF05020C.toInt()),
                floatArrayOf(0f, 0.4f, 0.75f, 1f), Shader.TileMode.CLAMP
            )
        }
        paint.shader = sky
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        // Nebula blobs.
        nebula(canvas, w * 0.25f + sin(time * 0.07f) * w * 0.05f, h * 0.3f, w * 0.7f, 0xFF4A1A8C.toInt(), if (camera) 0.10f else 0.22f)
        nebula(canvas, w * 0.8f, h * 0.55f + cos(time * 0.05f) * h * 0.03f, w * 0.6f, 0xFF0E4A7A.toInt(), if (camera) 0.08f else 0.18f)
        if (camera) return
        for (i in starX.indices) {
            val tw = 0.5f + 0.5f * sin(time * (1.2f + starS[i]) + starP[i])
            add.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.2f + 0.6f * tw)
            canvas.drawCircle(starX[i] * w, starY[i] * h * 0.8f, starS[i] * density * 0.8f, add)
        }
    }

    private fun nebula(canvas: Canvas, x: Float, y: Float, r: Float, color: Int, alpha: Float) {
        add.color = ParticleSystem.withAlpha(color, alpha)
        rect.set(x - r, y - r, x + r, y + r)
        canvas.drawBitmap(FxAssets.glow, null, rect, add)
    }
}

/** Procedural wizard: pointy hat, robe, glowing eyes and a staff with a glowing orb. */
object WizardArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val add = FxAssets.additive()
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val rect = RectF()

    /** [s] = scale in px (roughly density). The figure is about 180*s tall around (cx, cy). */
    fun draw(
        canvas: Canvas, cx: Float, cy0: Float, s: Float, robe: Int, glow: Int, time: Float, hitFlash: Float, casting: Float,
        gear: com.spellcast.duel.game.Gear = com.spellcast.duel.game.Gear.DEFAULT,
    ) {
        val bob = sin(time * 2.1f)
        val cy = cy0 + bob * 4f * s
        // A soft contact shadow on the floor: it shrinks a little as the wizard floats up.
        shadow.color = ParticleSystem.withAlpha(0xFF000000.toInt(), 0.42f - bob * 0.06f)
        val sw = (54f - bob * 4f) * s
        rect.set(cx - sw, cy0 + 50f * s, cx + sw, cy0 + 64f * s)
        canvas.drawBitmap(FxAssets.glow, null, rect, shadow)
        // Aura, and a full matching set's own aura behind it.
        gear.fullSet?.let { GearArt.setAura(canvas, it, cx, cy, cy0, s, time) }
        glowSprite(canvas, cx, cy, 110f * s, glow, 0.16f + 0.08f * sin(time * 3f) + casting * 0.2f)
        GearArt.legendary(canvas, gear, cx, cy, s, glow, time, front = false)

        // Cape, robe body and belt.
        GearArt.back(canvas, gear.robe, cx, cy, s, robe, glow, time)
        GearArt.robe(canvas, gear.robe, cx, cy, s, robe, glow, time)

        // Sleeve reaching to the staff.
        path.rewind()
        path.moveTo(cx + 14f * s, cy - 12f * s)
        path.quadTo(cx + 40f * s, cy - 2f * s, cx + 50f * s, cy + 12f * s)
        path.lineTo(cx + 42f * s, cy + 22f * s)
        path.quadTo(cx + 30f * s, cy + 8f * s, cx + 12f * s, cy + 6f * s)
        path.close()
        paint.color = darken(robe, 0.15f)
        canvas.drawPath(path, paint)

        // Head shadow and glowing eyes.
        paint.color = 0xFF0A0610.toInt()
        canvas.drawCircle(cx, cy - 26f * s, 15f * s, paint)
        val eye = ParticleSystem.withAlpha(glow, 0.95f)
        glowSprite(canvas, cx - 5.5f * s, cy - 26f * s, 9f * s, glow, 0.9f)
        glowSprite(canvas, cx + 5.5f * s, cy - 26f * s, 9f * s, glow, 0.9f)
        add.color = eye
        canvas.drawCircle(cx - 5.5f * s, cy - 26f * s, 2f * s, add)
        canvas.drawCircle(cx + 5.5f * s, cy - 26f * s, 2f * s, add)

        GearArt.hat(canvas, gear.hat, cx, cy, s, robe, glow, time)
        GearArt.staff(canvas, gear.staff, cx, cy, s, glow, time, casting)

        GearArt.legendary(canvas, gear, cx, cy, s, glow, time, front = true)

        // Casting lights the robe from the front: the glow color creeps over the chest.
        if (casting > 0f) glowSprite(canvas, cx, cy + 6f * s, 46f * s, glow, casting * 0.28f)

        if (hitFlash > 0f) glowSprite(canvas, cx, cy + 10f * s, 140f * s, 0xFFFFFFFF.toInt(), hitFlash * 0.8f)
    }

    fun glowSprite(canvas: Canvas, x: Float, y: Float, r: Float, color: Int, alpha: Float) {
        add.color = ParticleSystem.withAlpha(color, alpha.coerceIn(0f, 1f))
        rect.set(x - r, y - r, x + r, y + r)
        canvas.drawBitmap(FxAssets.glow, null, rect, add)
    }

    fun lighten(c: Int, t: Float) = ParticleSystem.lerpColor(c, 0xFFFFFFFF.toInt(), t)
    fun darken(c: Int, t: Float) = ParticleSystem.lerpColor(c, 0xFF000000.toInt(), t)
}

/** Draws spell runes (their canonical shapes) as glowing strokes. */
object RuneArt {
    private val glow = GlowStroke()
    private val xs = FloatArray(256)
    private val ys = FloatArray(256)
    private val cache = HashMap<Spell, List<com.spellcast.duel.recognition.Pt>>()

    private fun dense(spell: Spell): List<com.spellcast.duel.recognition.Pt> = cache.getOrPut(spell) {
        com.spellcast.duel.recognition.DollarRecognizer.resample(SpellTemplates.canonical(spell), 96)
    }

    /** [progress] 0..1 draws only the beginning of the shape (used for demos and AI tells). */
    fun draw(canvas: Canvas, spell: Spell, cx: Float, cy: Float, size: Float, color: Int, width: Float, progress: Float = 1f, alpha: Float = 1f) {
        val pts = dense(spell)
        val n = (pts.size * progress.coerceIn(0f, 1f)).toInt().coerceAtMost(pts.size)
        if (n < 2) return
        for (i in 0 until n) {
            xs[i] = cx + (pts[i].x - 0.5f) * size
            ys[i] = cy + (pts[i].y - 0.5f) * size
        }
        glow.draw(canvas, xs, ys, n, color, width, alpha)
    }

    /** Position of the pen tip at [progress] along the shape. */
    fun tip(spell: Spell, cx: Float, cy: Float, size: Float, progress: Float): Pair<Float, Float> {
        val pts = dense(spell)
        val i = ((pts.size - 1) * progress.coerceIn(0f, 1f)).toInt()
        return (cx + (pts[i].x - 0.5f) * size) to (cy + (pts[i].y - 0.5f) * size)
    }
}

/** A rotating magic circle on the floor (drawn as an ellipse for perspective). */
object MagicCircle {
    private val paint = FxAssets.additive().apply { style = Paint.Style.STROKE }
    private val rect = RectF()

    fun draw(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, color: Int, time: Float, alpha: Float) {
        paint.strokeWidth = rx * 0.025f
        paint.color = ParticleSystem.withAlpha(color, 0.5f * alpha)
        rect.set(cx - rx, cy - ry, cx + rx, cy + ry)
        canvas.drawOval(rect, paint)
        rect.set(cx - rx * 0.8f, cy - ry * 0.8f, cx + rx * 0.8f, cy + ry * 0.8f)
        paint.color = ParticleSystem.withAlpha(color, 0.3f * alpha)
        canvas.drawOval(rect, paint)
        // Rotating rune ticks between the rings.
        paint.color = ParticleSystem.withAlpha(color, 0.65f * alpha)
        val n = 12
        for (i in 0 until n) {
            val a = time * 0.4f + i * (2 * PI / n).toFloat()
            val x0 = cx + cos(a) * rx * 0.82f
            val y0 = cy + sin(a) * ry * 0.82f
            val x1 = cx + cos(a + 0.12f) * rx * 0.97f
            val y1 = cy + sin(a + 0.12f) * ry * 0.97f
            canvas.drawLine(x0, y0, x1, y1, paint)
        }
        // Inner star.
        paint.color = ParticleSystem.withAlpha(color, 0.25f * alpha)
        for (k in 0 until 5) {
            val a0 = -time * 0.3f + k * (4 * PI / 5).toFloat()
            val a1 = a0 + (4 * PI / 5).toFloat()
            canvas.drawLine(cx + cos(a0) * rx * 0.75f, cy + sin(a0) * ry * 0.75f, cx + cos(a1) * rx * 0.75f, cy + sin(a1) * ry * 0.75f, paint)
        }
    }
}

/** Glowing HP / mana bars. */
object BarArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val add = FxAssets.additive()
    private val rect = RectF()

    fun draw(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, frac: Float, ghost: Float, c1: Int, c2: Int, time: Float, rtl: Boolean = true) {
        val r = h / 2f
        rect.set(x, y, x + w, y + h)
        paint.shader = null
        paint.color = 0xAA0A0614.toInt()
        canvas.drawRoundRect(rect, r, r, paint)
        // Ghost (recent damage) segment.
        val f = frac.coerceIn(0f, 1f)
        val g = ghost.coerceIn(0f, 1f)
        if (g > f) {
            paint.color = 0xCCFFFFFF.toInt()
            if (rtl) rect.set(x + w * (1f - g), y, x + w, y + h) else rect.set(x, y, x + w * g, y + h)
            canvas.drawRoundRect(rect, r, r, paint)
        }
        if (f > 0f) {
            if (rtl) rect.set(x + w * (1f - f), y, x + w, y + h) else rect.set(x, y, x + w * f, y + h)
            paint.shader = LinearGradient(rect.left, y, rect.right, y, c1, c2, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect, r, r, paint)
            paint.shader = null
            // Soft glow halo around the fill (stretched radial sprite).
            add.color = ParticleSystem.withAlpha(c2, 0.30f + 0.10f * sin(time * 4f))
            rect.inset(-h * 1.2f, -h * 1.6f)
            canvas.drawBitmap(FxAssets.glow, null, rect, add)
            // Shine.
            paint.color = 0x40FFFFFF
            if (rtl) rect.set(x + w * (1f - f) + r, y + h * 0.15f, x + w - r, y + h * 0.42f)
            else rect.set(x + r, y + h * 0.15f, x + w * f - r, y + h * 0.42f)
            if (rect.width() > 0f) canvas.drawRoundRect(rect, r, r, paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = 0x66FFFFFF
        rect.set(x, y, x + w, y + h)
        canvas.drawRoundRect(rect, r, r, paint)
        paint.style = Paint.Style.FILL
    }
}
