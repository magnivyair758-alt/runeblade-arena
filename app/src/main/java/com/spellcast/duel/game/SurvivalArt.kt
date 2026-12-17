package com.spellcast.duel.game

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.spellcast.duel.fx.BossArt
import com.spellcast.duel.fx.FxAssets
import com.spellcast.duel.fx.ParticleSystem
import com.spellcast.duel.fx.WizardArt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * The survival creatures of the later waves and the mini-bosses, drawn in code like the rest of
 * the game. Every figure is centered on ([x], [y]) at scale [s] (the same units as the imp and the
 * golem), [t] is its own clock, [hit] flashes it white and [cast] (0..1) is its attack wind-up.
 */
internal object SurvivalArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val add = FxAssets.additive()
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private val rect = RectF()
    private const val WHITE = 0xFFFFFFFF.toInt()
    private val TAU = (2 * PI).toFloat()

    private fun a(c: Int, k: Float) = ParticleSystem.withAlpha(c, k.coerceIn(0f, 1f))
    private fun tint(c: Int, hit: Float) = if (hit > 0.5f) WHITE else c
    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, k: Float) = WizardArt.glowSprite(c, x, y, r, color, k.coerceIn(0f, 1f))

    private fun eyes(c: Canvas, x: Float, y: Float, gap: Float, r: Float, color: Int) {
        glow(c, x - gap, y, r * 3.5f, color, 0.8f)
        glow(c, x + gap, y, r * 3.5f, color, 0.8f)
        paint.color = color
        c.drawCircle(x - gap, y, r, paint)
        c.drawCircle(x + gap, y, r, paint)
    }

    fun draw(c: Canvas, e: Enemy, x: Float, y: Float, s: Float, t: Float) {
        val hit = e.flash
        val cast = e.drawProgress
        when (e.kind) {
            EnemyKind.WISP -> wisp(c, x, y, s, t, hit, cast, e.blink)
            EnemyKind.SKELETON -> skeleton(c, x, y, s, t, hit, cast)
            EnemyKind.SLIME -> slime(c, x, y, s, t, hit, cast)
            EnemyKind.SLIMELING -> slime(c, x, y, s * 0.6f, t * 1.4f, hit, cast)
            EnemyKind.MIRROR_KNIGHT -> knight(c, x, y, s, t, hit, cast, e.guard)
            EnemyKind.FROST_WITCH -> witch(c, e, x, y, s, t, hit, cast)
            EnemyKind.BOMBER -> beetle(c, x, y, s * 0.85f, t, hit, e.guard)
            EnemyKind.TOTEM -> totem(c, x, y, s, t, hit)
            EnemyKind.NECROMANCER -> necromancer(c, e, x, y, s, t, hit, cast)
            EnemyKind.STORM -> storm(c, x, y, s, t, hit, cast)
            EnemyKind.ASSASSIN -> assassin(c, e, x, y, s, t, hit, cast)
            EnemyKind.DRAKE -> drake(c, x, y, s, t, hit, cast)
            EnemyKind.BATS -> bats(c, x, y, s, t, hit, cast)
            EnemyKind.TROLL_KING -> troll(c, x, y, s * 1.35f, t, hit, cast)
            EnemyKind.BANSHEE -> banshee(c, x, y, s * 1.3f, t, hit, cast)
            EnemyKind.BONE_DRAGON -> boneDragon(c, x, y, s * 1.35f, t, hit, cast)
            EnemyKind.DEMON_LORD -> demonLord(c, x, y, s * 1.35f, t, hit, cast)
            else -> Unit
        }
    }

    // ------------------------------------------------------------------

    /** A flickering blue flame spirit with orbiting sparks; it flares when it jumps. */
    private fun wisp(c: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, cast: Float, blink: Float) {
        val y = y0 - 10f * s + sin(t * 3.1f) * 9f * s
        val col = 0xFF7AF0FF.toInt()
        glow(c, x, y, 110f * s * (1f + blink), col, 0.35f + 0.3f * cast + 0.4f * blink)
        // A flame-shaped body, licking upward.
        path.rewind()
        path.moveTo(x - 22f * s, y + 6f * s)
        path.quadTo(x - 24f * s, y - 22f * s, x - 6f * s + sin(t * 9f) * 5f * s, y - 52f * s)
        path.quadTo(x + 2f * s, y - 30f * s, x + 8f * s + sin(t * 7f + 1f) * 6f * s, y - 44f * s)
        path.quadTo(x + 26f * s, y - 18f * s, x + 22f * s, y + 6f * s)
        path.quadTo(x, y + 30f * s, x - 22f * s, y + 6f * s)
        path.close()
        paint.shader = RadialGradient(x, y, 40f * s, tint(0xFFE8FFFF.toInt(), hit), 0x007AF0FF, Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        glow(c, x, y, 34f * s, WHITE, 0.6f)
        eyes(c, x, y - 4f * s, 7f * s, 2.6f * s, 0xFF0A2A4A.toInt())
        for (i in 0 until 4) {
            val ang = t * 2.6f + i * TAU / 4
            glow(c, x + cos(ang) * 38f * s, y + sin(ang) * 14f * s, 7f * s, col, 0.9f)
        }
    }

    /** A skeleton drawing a bone bow; the string pulls back as it aims. */
    private fun skeleton(c: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, cast: Float) {
        val y = y0 + sin(t * 2f) * 2f * s
        val bone = tint(0xFFE8E0C8.toInt(), hit)
        stroke.color = bone
        // Legs and spine.
        stroke.strokeWidth = 5f * s
        c.drawLine(x - 4f * s, y + 30f * s, x - 14f * s, y + 66f * s, stroke)
        c.drawLine(x + 4f * s, y + 30f * s, x + 14f * s, y + 66f * s, stroke)
        c.drawLine(x, y - 24f * s, x, y + 30f * s, stroke)
        // Pelvis and ribs.
        paint.color = bone
        rect.set(x - 14f * s, y + 24f * s, x + 14f * s, y + 36f * s); c.drawOval(rect, paint)
        stroke.strokeWidth = 3.2f * s
        for (i in 0 until 4) {
            val ry = y - 18f * s + i * 10f * s
            val w = (20f - i * 2.5f) * s
            rect.set(x - w, ry - 6f * s, x + w, ry + 6f * s)
            c.drawArc(rect, 200f, 140f, false, stroke)
        }
        // Arms holding the bow out to the side (toward the player, below).
        stroke.strokeWidth = 4.5f * s
        val pull = cast * 16f * s
        c.drawLine(x, y - 20f * s, x - 34f * s, y - 2f * s, stroke)
        c.drawLine(x, y - 20f * s, x - 12f * s + pull * 0.6f, y - 4f * s + pull * 0.3f, stroke)
        // The bow.
        stroke.color = tint(0xFF8A6A3A.toInt(), hit)
        stroke.strokeWidth = 4f * s
        rect.set(x - 52f * s, y - 30f * s, x - 20f * s, y + 26f * s)
        c.drawArc(rect, 100f, 160f, false, stroke)
        stroke.color = 0xFFF0E8D0.toInt()
        stroke.strokeWidth = 1.4f * s
        c.drawLine(x - 38f * s, y - 28f * s, x - 30f * s + pull, y - 2f * s, stroke)
        c.drawLine(x - 30f * s + pull, y - 2f * s, x - 38f * s, y + 24f * s, stroke)
        if (cast > 0f) {
            stroke.strokeWidth = 2.4f * s
            stroke.color = 0xFFFFE6A0.toInt()
            c.drawLine(x - 30f * s + pull, y - 2f * s, x - 62f * s + pull, y - 2f * s, stroke)
            glow(c, x - 62f * s + pull, y - 2f * s, 16f * s, 0xFFFFE6A0.toInt(), cast)
        }
        // The skull.
        paint.color = bone
        c.drawCircle(x, y - 40f * s, 16f * s, paint)
        rect.set(x - 9f * s, y - 32f * s, x + 9f * s, y - 20f * s); c.drawRoundRect(rect, 3f * s, 3f * s, paint)
        paint.color = 0xFF1A140C.toInt()
        c.drawCircle(x - 6f * s, y - 42f * s, 4.5f * s, paint)
        c.drawCircle(x + 6f * s, y - 42f * s, 4.5f * s, paint)
        glow(c, x - 6f * s, y - 42f * s, 9f * s, 0xFFFFE6A0.toInt(), 0.7f)
        glow(c, x + 6f * s, y - 42f * s, 9f * s, 0xFFFFE6A0.toInt(), 0.7f)
    }

    /** A wobbling blob of acid with bubbles rising inside and drips below. */
    private fun slime(c: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, cast: Float) {
        val y = y0 + 20f * s
        val squash = 1f + 0.08f * sin(t * 4f) + cast * 0.15f
        glow(c, x, y, 90f * s, 0xFFB6FF5A.toInt(), 0.25f + 0.3f * cast)
        path.rewind()
        val n = 18
        for (i in 0..n) {
            val ang = PI.toFloat() + i * PI.toFloat() / n
            val wob = 1f + 0.06f * sin(t * 5f + i * 1.3f)
            val px = x + cos(ang) * 44f * s * squash * wob
            val py = y + sin(ang) * 46f * s / squash * wob
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.quadTo(x + 30f * s, y + 18f * s, x, y + 16f * s)
        path.quadTo(x - 30f * s, y + 18f * s, x - 44f * s * squash, y)
        path.close()
        paint.shader = LinearGradient(x, y - 46f * s, x, y + 16f * s, tint(0xFFB6FF5A.toInt(), hit), tint(0xFF2A6A1A.toInt(), hit), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Shine and bubbles.
        paint.color = 0x66FFFFFF
        rect.set(x - 26f * s, y - 38f * s, x - 8f * s, y - 26f * s); c.drawOval(rect, paint)
        for (i in 0 until 4) {
            val k = ((t * 0.5f + i * 0.27f) % 1f)
            paint.color = a(0xFFE0FFB0.toInt(), 0.6f * (1f - k))
            c.drawCircle(x + sin(i * 2.1f) * 20f * s, y + 6f * s - k * 40f * s, (2f + i % 2 * 2f) * s, paint)
        }
        eyes(c, x, y - 16f * s, 10f * s, 3.4f * s, 0xFF0A1A06.toInt())
        // Drips.
        for (i in 0 until 2) {
            val k = ((t * 0.7f + i * 0.5f) % 1f)
            paint.color = a(0xFF8ADA3A.toInt(), 1f - k)
            c.drawCircle(x + (i * 2 - 1) * 22f * s, y + 14f * s + k * 22f * s, 3.4f * s, paint)
        }
    }

    /** An armored knight holding a round mirror shield; it shines while raised. */
    private fun knight(c: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, cast: Float, guard: Float) {
        val y = y0 + sin(t * 1.8f) * 2f * s
        val steel = tint(0xFF7A8AA8.toInt(), hit)
        val dark = tint(0xFF3A4458.toInt(), hit)
        paint.color = dark
        c.drawRoundRect(x - 20f * s, y + 30f * s, x - 6f * s, y + 66f * s, 4f * s, 4f * s, paint)
        c.drawRoundRect(x + 6f * s, y + 30f * s, x + 20f * s, y + 66f * s, 4f * s, 4f * s, paint)
        paint.shader = LinearGradient(x, y - 30f * s, x, y + 36f * s, tint(0xFFB8C8E0.toInt(), hit), steel, Shader.TileMode.CLAMP)
        c.drawRoundRect(x - 30f * s, y - 30f * s, x + 30f * s, y + 36f * s, 12f * s, 12f * s, paint)
        paint.shader = null
        // Pauldrons.
        paint.color = steel
        c.drawCircle(x - 30f * s, y - 24f * s, 12f * s, paint)
        c.drawCircle(x + 30f * s, y - 24f * s, 12f * s, paint)
        // A sword raised while it winds up.
        val lift = cast * 40f
        c.save()
        c.rotate(-30f - lift, x + 34f * s, y - 10f * s)
        paint.color = 0xFFE0E8F8.toInt()
        c.drawRect(x + 31f * s, y - 70f * s, x + 37f * s, y - 10f * s, paint)
        paint.color = 0xFFD0A040.toInt()
        c.drawRect(x + 24f * s, y - 14f * s, x + 44f * s, y - 9f * s, paint)
        c.restore()
        if (cast > 0f) glow(c, x + 50f * s, y - 50f * s, 30f * s, 0xFFE0F0FF.toInt(), cast)
        // Helmet with a glowing visor.
        paint.color = steel
        c.drawRoundRect(x - 18f * s, y - 64f * s, x + 18f * s, y - 28f * s, 9f * s, 9f * s, paint)
        paint.color = 0xFF10141E.toInt()
        c.drawRect(x - 13f * s, y - 50f * s, x + 13f * s, y - 45f * s, paint)
        glow(c, x, y - 47f * s, 18f * s, 0xFF9AD8FF.toInt(), 0.8f)
        paint.color = 0xFFC83A3A.toInt()
        path.rewind(); path.moveTo(x, y - 64f * s); path.quadTo(x + 18f * s, y - 82f * s, x + 26f * s, y - 70f * s); path.lineTo(x, y - 60f * s); path.close()
        c.drawPath(path, paint)
        // The mirror shield, in front.
        val up = guard > 0f
        val sx = x - 26f * s
        val sy = y + (if (up) -6f else 12f) * s
        val r = (if (up) 32f else 26f) * s
        paint.shader = RadialGradient(sx - r * 0.35f, sy - r * 0.35f, r * 1.4f, intArrayOf(0xFFF4F8FF.toInt(), 0xFF9AB0D0.toInt(), 0xFF4A5A7A.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(sx, sy, r, paint)
        paint.shader = null
        paint.color = 0x553A2A6A
        rect.set(sx - r * 0.8f, sy + r * 0.1f, sx + r * 0.8f, sy + r * 0.5f)
        c.drawOval(rect, paint)
        stroke.strokeWidth = 3.5f * s
        stroke.color = 0xFFD0A040.toInt()
        c.drawCircle(sx, sy, r, stroke)
        if (up) {
            glow(c, sx, sy, r * 2.4f, 0xFF9AD8FF.toInt(), 0.22f + 0.08f * sin(t * 10f))
            // A sweeping shine.
            val k = (t * 1.5f) % 1f
            addStroke.strokeWidth = 4f * s
            addStroke.color = a(WHITE, 0.8f * sin(k * PI.toFloat()))
            c.drawLine(sx - r * 0.7f + k * r * 1.4f, sy - r * 0.6f, sx - r * 0.9f + k * r * 1.4f, sy + r * 0.6f, addStroke)
        }
    }

    /** A frost witch: a wizard with an ice crown and snowflakes circling her. */
    private fun witch(c: Canvas, e: Enemy, x: Float, y: Float, s: Float, t: Float, hit: Float, cast: Float) {
        glow(c, x, y, 140f * s, 0xFFB8F4FF.toInt(), 0.18f + 0.25f * cast)
        WizardArt.draw(c, x, y, s, e.kind.robe, e.kind.glow, t, hit, cast)
        paint.color = 0xEEDFFBFF.toInt()
        for (i in -2..2) {
            val h = (18f - kotlin.math.abs(i) * 4f) * s
            val bx = x + i * 8f * s
            path.rewind(); path.moveTo(bx - 4f * s, y - 64f * s); path.lineTo(bx, y - 64f * s - h); path.lineTo(bx + 4f * s, y - 64f * s); path.close()
            c.drawPath(path, paint)
        }
        glow(c, x, y - 70f * s, 26f * s, 0xFFB8F4FF.toInt(), 0.7f)
        stroke.color = 0xFFE8FBFF.toInt()
        stroke.strokeWidth = 1.6f * s
        for (i in 0 until 5) {
            val ang = t * 1.2f + i * TAU / 5
            val fx = x + cos(ang) * 50f * s
            val fy = y - 10f * s + sin(ang) * 22f * s
            for (k in 0 until 3) {
                val r = k * PI.toFloat() / 3 + t
                c.drawLine(fx - cos(r) * 5f * s, fy - sin(r) * 5f * s, fx + cos(r) * 5f * s, fy + sin(r) * 5f * s, stroke)
            }
        }
    }

    /** A round shelled beetle with a burning fuse on its back. */
    private fun beetle(c: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, fuse: Float) {
        val y = y0 + 24f * s
        val urgent = fuse < 3f
        val shake = if (urgent) sin(t * 60f) * 2.5f * s else 0f
        glow(c, x, y, 100f * s, 0xFFFFA030.toInt(), if (urgent) 0.4f + 0.3f * sin(t * 18f) else 0.15f)
        // Legs.
        stroke.color = 0xFF2A1808.toInt()
        stroke.strokeWidth = 3.5f * s
        for (i in -1..1) for (side in intArrayOf(-1, 1)) {
            val step = sin(t * 12f + i + side) * 4f * s
            c.drawLine(x + side * 26f * s + shake, y + i * 12f * s, x + side * 46f * s, y + i * 14f * s + 10f * s + step, stroke)
        }
        // Shell.
        paint.shader = RadialGradient(x - 10f * s, y - 16f * s, 50f * s, tint(0xFFE09040.toInt(), hit), tint(0xFF6A3A10.toInt(), hit), Shader.TileMode.CLAMP)
        rect.set(x - 36f * s + shake, y - 30f * s, x + 36f * s + shake, y + 26f * s); c.drawOval(rect, paint)
        paint.shader = null
        stroke.color = 0xFF3A1E08.toInt()
        stroke.strokeWidth = 2.5f * s
        c.drawLine(x + shake, y - 30f * s, x + shake, y + 26f * s, stroke)
        paint.color = 0x55FFFFFF
        rect.set(x - 24f * s + shake, y - 24f * s, x - 8f * s + shake, y - 14f * s); c.drawOval(rect, paint)
        // Head and mandibles (facing the player, below).
        paint.color = tint(0xFF3A2010.toInt(), hit)
        c.drawCircle(x + shake, y + 30f * s, 14f * s, paint)
        stroke.strokeWidth = 3f * s
        c.drawLine(x - 6f * s + shake, y + 40f * s, x - 12f * s + shake, y + 50f * s, stroke)
        c.drawLine(x + 6f * s + shake, y + 40f * s, x + 12f * s + shake, y + 50f * s, stroke)
        eyes(c, x + shake, y + 28f * s, 6f * s, 2.4f * s, 0xFFFFD060.toInt())
        // The fuse: shorter as it burns, a spark at its tip.
        val len = (12f + 26f * (fuse / SurvivalDirector.BOMB_FUSE).coerceIn(0f, 1f)) * s
        stroke.color = 0xFF2A2A2A.toInt()
        stroke.strokeWidth = 3f * s
        path.rewind(); path.moveTo(x + shake, y - 28f * s); path.quadTo(x + 10f * s, y - 28f * s - len * 0.6f, x + 4f * s, y - 28f * s - len)
        c.drawPath(path, stroke)
        glow(c, x + 4f * s, y - 28f * s - len, (14f + 6f * sin(t * 30f)) * s, 0xFFFFE070.toInt(), 1f)
    }

    /** Three carved blocks with faces, pink eyes and small wings at the top. */
    private fun totem(c: Canvas, x: Float, y: Float, s: Float, t: Float, hit: Float) {
        val pink = 0xFFFF5AB4.toInt()
        glow(c, x, y - 10f * s, 130f * s, pink, 0.2f + 0.1f * sin(t * 2f))
        val wood = intArrayOf(0xFF7A4A28.toInt(), 0xFF6A3E20.toInt(), 0xFF5A3418.toInt())
        for (i in 0 until 3) {
            val top = y + (40f - i * 34f) * s - 30f * s
            paint.color = tint(wood[i], hit)
            c.drawRoundRect(x - 26f * s, top, x + 26f * s, top + 32f * s, 6f * s, 6f * s, paint)
            stroke.color = 0xFF2A180A.toInt()
            stroke.strokeWidth = 2f * s
            c.drawLine(x - 26f * s, top + 30f * s, x + 26f * s, top + 30f * s, stroke)
            val ey = top + 11f * s
            glow(c, x - 10f * s, ey, 12f * s, pink, 0.8f + 0.2f * sin(t * 4f + i))
            glow(c, x + 10f * s, ey, 12f * s, pink, 0.8f + 0.2f * sin(t * 4f + i))
            paint.color = 0xFF1A0A06.toInt()
            rect.set(x - 10f * s, top + 18f * s, x + 10f * s, top + 26f * s); c.drawRoundRect(rect, 3f * s, 3f * s, paint)
            paint.color = 0xFFF0E8D8.toInt()
            for (k in -1..1) c.drawRect(x + k * 6f * s - 1.5f * s, top + 18f * s, x + k * 6f * s + 1.5f * s, top + 22f * s, paint)
        }
        // Wings on the top block.
        paint.color = tint(0xFF8A2A5A.toInt(), hit)
        val flap = sin(t * 3f) * 6f * s
        for (side in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(x + side * 26f * s, y - 56f * s)
            path.lineTo(x + side * 58f * s, y - 76f * s - flap)
            path.lineTo(x + side * 50f * s, y - 56f * s)
            path.lineTo(x + side * 56f * s, y - 44f * s - flap * 0.5f)
            path.close()
            c.drawPath(path, paint)
        }
    }

    /** The pink links from a totem to the creatures it protects. */
    fun totemLink(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, t: Float, s: Float) {
        val pink = 0xFFFF5AB4.toInt()
        addStroke.strokeWidth = 3f * s
        addStroke.color = a(pink, 0.35f + 0.2f * sin(t * 5f))
        path.rewind()
        path.moveTo(x0, y0)
        path.quadTo((x0 + x1) / 2f, minOf(y0, y1) - 40f * s, x1, y1)
        c.drawPath(path, addStroke)
        val k = (t * 0.8f) % 1f
        val mx = (1 - k) * (1 - k) * x0 + 2 * (1 - k) * k * (x0 + x1) / 2f + k * k * x1
        val my = (1 - k) * (1 - k) * y0 + 2 * (1 - k) * k * (minOf(y0, y1) - 40f * s) + k * k * y1
        glow(c, mx, my, 12f * s, pink, 0.9f)
    }

    /** A necromancer: a dark wizard with a floating skull and green souls around it. */
    private fun necromancer(c: Canvas, e: Enemy, x: Float, y: Float, s: Float, t: Float, hit: Float, cast: Float) {
        val green = 0xFF8AFF6A.toInt()
        glow(c, x, y + 50f * s, 120f * s, green, 0.18f + 0.3f * cast)
        WizardArt.draw(c, x, y, s, e.kind.robe, e.kind.glow, t, hit, cast)
        BossArt.skull(c, x + 52f * s, y - 52f * s + sin(t * 2f) * 5f * s, 14f * s, t, cast)
        for (i in 0 until 3) {
            val k = ((t * 0.4f + i / 3f) % 1f)
            val sx = x + sin(t * 2f + i * 2f) * 40f * s
            val sy = y + 60f * s - k * 120f * s
            glow(c, sx, sy, (10f - 6f * k) * s, green, 0.8f * sin(k * PI.toFloat()))
        }
    }

    /** A thundercloud with a face and lightning crackling inside. */
    private fun storm(c: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, cast: Float) {
        val y = y0 - 6f * s + sin(t * 1.4f) * 5f * s
        val flash = if (sin(t * 7.3f) > 0.85f || cast > 0.6f) 1f else 0f
        glow(c, x, y, 130f * s, 0xFFB8C8FF.toInt(), 0.2f + 0.4f * flash)
        // Lightning below and inside.
        addStroke.strokeWidth = 3f * s
        addStroke.color = a(0xFFE0E6FF.toInt(), 0.5f + 0.5f * flash)
        for (b in 0 until 2) {
            path.rewind()
            var bx = x + (b * 2 - 1) * 16f * s
            var by = y + 14f * s
            path.moveTo(bx, by)
            for (k in 0 until 4) {
                bx += sin(t * 23f + k * 3f + b) * 10f * s
                by += 12f * s
                path.lineTo(bx, by)
            }
            c.drawPath(path, addStroke)
        }
        // The cloud.
        val puffs = floatArrayOf(-32f, -6f, 0f, 26f, -14f, -24f, 14f, -26f, 34f, -2f)
        for (i in 0 until puffs.size / 2) {
            val px = x + puffs[i * 2] * s + sin(t * 1.7f + i) * 3f * s
            val py = y + puffs[i * 2 + 1] * s * 0.6f
            val r = (24f + (i % 3) * 5f) * s
            paint.shader = RadialGradient(px - r * 0.3f, py - r * 0.4f, r * 1.2f, tint(0xFF9AA4C8.toInt(), hit), tint(0xFF3A4064.toInt(), hit), Shader.TileMode.CLAMP)
            c.drawCircle(px, py, r, paint)
        }
        paint.shader = null
        eyes(c, x, y - 4f * s, 11f * s, 3.6f * s, 0xFFFFFFFF.toInt())
        stroke.color = 0xFF1A1E34.toInt()
        stroke.strokeWidth = 2.5f * s
        rect.set(x - 9f * s, y + 2f * s, x + 9f * s, y + 12f * s)
        c.drawArc(rect, 200f, 140f, false, stroke)
    }

    /** A hooded assassin with red eyes and two daggers; barely seen while hidden. */
    private fun assassin(c: Canvas, e: Enemy, x: Float, y: Float, s: Float, t: Float, hit: Float, cast: Float) {
        val seen = e.seen
        if (seen < 0.6f) {
            // Only a ripple in the shadows shows where it lurks.
            addStroke.strokeWidth = 2f * s
            for (i in 0 until 2) {
                val k = ((t * 0.7f + i * 0.5f) % 1f)
                addStroke.color = a(0xFFFF3A5A.toInt(), 0.25f * (1f - k))
                rect.set(x - 40f * s * k - 10f * s, y + 60f * s - 8f * s * k, x + 40f * s * k + 10f * s, y + 66f * s + 8f * s * k)
                c.drawOval(rect, addStroke)
            }
            glow(c, x - 5f * s, y - 26f * s, 6f * s, 0xFFFF3A5A.toInt(), 0.5f + 0.3f * sin(t * 3f))
            glow(c, x + 5f * s, y - 26f * s, 6f * s, 0xFFFF3A5A.toInt(), 0.5f + 0.3f * sin(t * 3f))
        }
        if (seen <= 0.15f) return
        c.saveLayerAlpha(x - 140f * s, y - 160f * s, x + 140f * s, y + 140f * s, (seen * 255).toInt())
        WizardArt.draw(c, x, y, s, e.kind.robe, e.kind.glow, t, hit, cast)
        // Daggers crossed at the waist, lifting as it strikes.
        for (side in intArrayOf(-1, 1)) {
            c.save()
            c.rotate(side * (35f + cast * 50f), x + side * 30f * s, y + 6f * s)
            paint.color = 0xFFD8DCE8.toInt()
            path.rewind()
            path.moveTo(x + side * 30f * s - 3f * s, y + 6f * s)
            path.lineTo(x + side * 30f * s, y - 26f * s)
            path.lineTo(x + side * 30f * s + 3f * s, y + 6f * s)
            path.close()
            c.drawPath(path, paint)
            paint.color = 0xFF3A1018.toInt()
            c.drawRect(x + side * 30f * s - 2f * s, y + 6f * s, x + side * 30f * s + 2f * s, y + 16f * s, paint)
            c.restore()
        }
        if (cast > 0f) glow(c, x, y, 90f * s, 0xFFFF3A5A.toInt(), 0.4f * cast)
        c.restore()
    }

    /** A young red dragon: wings beating, a fiery glow in its throat as it inhales. */
    private fun drake(c: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, cast: Float) {
        val y = y0 + sin(t * 2.4f) * 6f * s
        val body = tint(0xFFB8361A.toInt(), hit)
        val belly = tint(0xFFF0A040.toInt(), hit)
        glow(c, x, y, 120f * s, 0xFFFF7A2A.toInt(), 0.18f + 0.4f * cast)
        // Wings.
        val flap = sin(t * 6f) * 18f * s
        paint.color = tint(0xFF7A1A10.toInt(), hit)
        for (side in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(x + side * 14f * s, y - 16f * s)
            path.lineTo(x + side * 70f * s, y - 50f * s - flap)
            path.lineTo(x + side * 64f * s, y - 10f * s - flap * 0.4f)
            path.lineTo(x + side * 48f * s, y - 16f * s)
            path.lineTo(x + side * 40f * s, y + 4f * s)
            path.close()
            c.drawPath(path, paint)
        }
        // Tail curling to the side.
        stroke.color = body
        stroke.strokeWidth = 8f * s
        path.rewind()
        path.moveTo(x, y + 26f * s)
        path.quadTo(x + 46f * s, y + 40f * s + sin(t * 3f) * 6f * s, x + 50f * s, y + 66f * s)
        c.drawPath(path, stroke)
        // Body and belly.
        paint.color = body
        rect.set(x - 24f * s, y - 22f * s, x + 24f * s, y + 34f * s); c.drawOval(rect, paint)
        paint.color = belly
        rect.set(x - 13f * s, y - 10f * s, x + 13f * s, y + 30f * s); c.drawOval(rect, paint)
        // Head on a short neck, looking down at the player.
        paint.color = body
        c.drawCircle(x, y - 36f * s, 18f * s, paint)
        rect.set(x - 11f * s, y - 30f * s, x + 11f * s, y - 10f * s); c.drawRoundRect(rect, 7f * s, 7f * s, paint)
        paint.color = 0xFF3A0A06.toInt()
        for (side in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(x + side * 8f * s, y - 50f * s)
            path.lineTo(x + side * 20f * s, y - 70f * s)
            path.lineTo(x + side * 15f * s, y - 46f * s)
            path.close()
            c.drawPath(path, paint)
        }
        eyes(c, x, y - 40f * s, 7f * s, 2.8f * s, 0xFFFFE070.toInt())
        if (cast > 0f) glow(c, x, y - 14f * s, 26f * s, 0xFFFFC040.toInt(), cast)
    }

    /** A swarm of small bats flitting around one spot. */
    private fun bats(c: Canvas, x: Float, y: Float, s: Float, t: Float, hit: Float, cast: Float) {
        glow(c, x, y, 110f * s, 0xFFFF4A6A.toInt(), 0.12f + 0.3f * cast)
        for (i in 0 until 5) {
            val ang = t * (1.4f + i * 0.13f) + i * TAU / 5
            val bx = x + cos(ang) * (26f + i * 5f) * s * (1f - 0.4f * cast)
            val by = y - 10f * s + sin(ang * 1.3f) * 22f * s
            bat(c, bx, by, s * (0.8f + (i % 2) * 0.25f), t * 14f + i, hit)
        }
    }

    private fun bat(c: Canvas, x: Float, y: Float, s: Float, phase: Float, hit: Float) {
        val flap = sin(phase) * 9f * s
        paint.color = tint(0xFF2A1020.toInt(), hit)
        for (side in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(x, y)
            path.lineTo(x + side * 14f * s, y - 8f * s - flap)
            path.lineTo(x + side * 24f * s, y - 2f * s - flap)
            path.lineTo(x + side * 18f * s, y + 2f * s)
            path.lineTo(x + side * 10f * s, y + 6f * s)
            path.close()
            c.drawPath(path, paint)
        }
        c.drawCircle(x, y + 2f * s, 6f * s, paint)
        paint.color = 0xFFFF4A6A.toInt()
        c.drawCircle(x - 2.2f * s, y + 1f * s, 1.3f * s, paint)
        c.drawCircle(x + 2.2f * s, y + 1f * s, 1.3f * s, paint)
    }

    // ------------------------------------------------------------------
    // Mini-bosses
    // ------------------------------------------------------------------

    /** A hulking green troll with tusks, a crown and a stone club. */
    private fun troll(c: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, cast: Float) {
        val y = y0 + sin(t * 1.5f) * 3f * s
        val skin = tint(0xFF5A8A3A.toInt(), hit)
        val shade = tint(0xFF3A5A22.toInt(), hit)
        glow(c, x, y, 150f * s, 0xFFB8FF6A.toInt(), 0.12f + 0.3f * cast)
        // Legs and loincloth.
        paint.color = shade
        c.drawRoundRect(x - 28f * s, y + 30f * s, x - 8f * s, y + 66f * s, 8f * s, 8f * s, paint)
        c.drawRoundRect(x + 8f * s, y + 30f * s, x + 28f * s, y + 66f * s, 8f * s, 8f * s, paint)
        paint.color = 0xFF6A4A2A.toInt()
        c.drawRect(x - 30f * s, y + 22f * s, x + 30f * s, y + 40f * s, paint)
        // Belly.
        paint.shader = RadialGradient(x - 10f * s, y - 10f * s, 60f * s, tint(0xFF7AAA4A.toInt(), hit), shade, Shader.TileMode.CLAMP)
        rect.set(x - 42f * s, y - 34f * s, x + 42f * s, y + 34f * s); c.drawOval(rect, paint)
        paint.shader = null
        // Arms; the club swings up for the slam.
        paint.color = skin
        c.drawRoundRect(x - 62f * s, y - 26f * s, x - 38f * s, y + 24f * s, 11f * s, 11f * s, paint)
        val lift = cast * 70f
        c.save()
        c.rotate(-20f - lift, x + 48f * s, y - 20f * s)
        paint.color = skin
        c.drawRoundRect(x + 38f * s, y - 26f * s, x + 60f * s, y + 20f * s, 11f * s, 11f * s, paint)
        paint.color = 0xFF6A5E50.toInt()
        c.drawRoundRect(x + 40f * s, y - 90f * s, x + 58f * s, y - 20f * s, 8f * s, 8f * s, paint)
        paint.color = 0xFF8A7E6E.toInt()
        c.drawCircle(x + 49f * s, y - 92f * s, 20f * s, paint)
        c.restore()
        // Head with tusks and a crown.
        paint.color = skin
        c.drawCircle(x, y - 50f * s, 24f * s, paint)
        paint.color = 0xFFF0E8D0.toInt()
        for (side in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(x + side * 10f * s, y - 40f * s)
            path.lineTo(x + side * 14f * s, y - 54f * s)
            path.lineTo(x + side * 16f * s, y - 40f * s)
            path.close()
            c.drawPath(path, paint)
        }
        eyes(c, x, y - 56f * s, 9f * s, 3f * s, 0xFFFFE070.toInt())
        paint.color = 0xFFE0B040.toInt()
        path.rewind()
        path.moveTo(x - 18f * s, y - 70f * s)
        path.lineTo(x - 18f * s, y - 84f * s); path.lineTo(x - 9f * s, y - 76f * s); path.lineTo(x, y - 88f * s)
        path.lineTo(x + 9f * s, y - 76f * s); path.lineTo(x + 18f * s, y - 84f * s); path.lineTo(x + 18f * s, y - 70f * s)
        path.close()
        c.drawPath(path, paint)
        glow(c, x, y - 78f * s, 10f * s, 0xFFFF3A2A.toInt(), 0.8f)
    }

    /** A ghostly queen in a flowing gown; her mouth glows as she wails. */
    private fun banshee(c: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, cast: Float) {
        val y = y0 - 10f * s + sin(t * 1.6f) * 8f * s
        val pale = 0xFFC8E0FF.toInt()
        glow(c, x, y, 160f * s, pale, 0.18f + 0.4f * cast)
        // The gown: a translucent shape that frays into wisps.
        path.rewind()
        path.moveTo(x - 16f * s, y - 30f * s)
        path.quadTo(x - 40f * s, y + 20f * s, x - 46f * s + sin(t * 3f) * 6f * s, y + 74f * s)
        for (i in 0 until 5) {
            val px = x - 46f * s + (i + 1) * 92f * s / 5f
            path.quadTo(px - 9f * s, y + 54f * s + sin(t * 4f + i) * 8f * s, px + sin(t * 3f + i) * 4f * s, y + 74f * s + sin(t * 3.4f + i * 2f) * 8f * s)
        }
        path.quadTo(x + 40f * s, y + 20f * s, x + 16f * s, y - 30f * s)
        path.close()
        paint.shader = LinearGradient(x, y - 30f * s, x, y + 80f * s, a(tint(0xFFE8F4FF.toInt(), hit), 0.9f), a(0xFF5A7AB8.toInt(), 0.1f), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Long hair streaming back.
        stroke.color = a(0xFFE0E8F8.toInt(), 0.7f)
        stroke.strokeWidth = 3f * s
        for (i in -3..3) {
            path.rewind()
            path.moveTo(x + i * 3f * s, y - 56f * s)
            path.quadTo(x + i * 12f * s + sin(t * 2f + i) * 8f * s, y - 30f * s, x + i * 16f * s + sin(t * 2.5f + i) * 10f * s, y + 4f * s)
            c.drawPath(path, stroke)
        }
        // Face.
        paint.color = tint(0xFFF0F6FF.toInt(), hit)
        rect.set(x - 14f * s, y - 62f * s, x + 14f * s, y - 30f * s); c.drawOval(rect, paint)
        paint.color = 0xFF1A2440.toInt()
        rect.set(x - 9f * s, y - 52f * s, x - 3f * s, y - 46f * s); c.drawOval(rect, paint)
        rect.set(x + 3f * s, y - 52f * s, x + 9f * s, y - 46f * s); c.drawOval(rect, paint)
        val open = 3f + cast * 7f
        rect.set(x - 4f * s, y - 42f * s, x + 4f * s, y - (42f - open) * s); c.drawOval(rect, paint)
        if (cast > 0f) {
            glow(c, x, y - 40f * s, 30f * s * (1f + cast), pale, cast)
            addStroke.strokeWidth = 2.5f * s
            for (k in 0 until 3) {
                val r = ((t * 2f + k / 3f) % 1f) * 80f * s * cast
                addStroke.color = a(pale, 0.6f * cast * (1f - r / (80f * s + 0.01f)))
                rect.set(x - r, y - 40f * s - r * 0.5f, x + r, y - 40f * s + r * 0.5f)
                c.drawOval(rect, addStroke)
            }
        }
        // A thin silver crown.
        stroke.color = 0xFFE0E8F8.toInt()
        stroke.strokeWidth = 2f * s
        for (i in -2..2) c.drawLine(x + i * 5f * s, y - 62f * s, x + i * 6f * s, y - (72f - kotlin.math.abs(i) * 3f) * s, stroke)
    }

    /** A dragon skeleton: a horned skull, a spine and bony wings, green fire in its jaws. */
    private fun boneDragon(c: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, cast: Float) {
        val y = y0 + sin(t * 1.3f) * 5f * s
        val bone = tint(0xFFE0D8C4.toInt(), hit)
        val fire = 0xFF6AFFB0.toInt()
        glow(c, x, y, 160f * s, fire, 0.12f + 0.35f * cast)
        // Bone wings: struts and a torn ghostly membrane.
        val flap = sin(t * 2.2f) * 14f * s
        for (side in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(x + side * 16f * s, y - 10f * s)
            path.lineTo(x + side * 86f * s, y - 60f * s - flap)
            path.lineTo(x + side * 78f * s, y + 10f * s - flap * 0.4f)
            path.lineTo(x + side * 56f * s, y - 4f * s)
            path.lineTo(x + side * 40f * s, y + 18f * s)
            path.close()
            paint.color = a(0xFF3A6A5A.toInt(), 0.35f)
            c.drawPath(path, paint)
            stroke.color = bone
            stroke.strokeWidth = 4f * s
            c.drawLine(x + side * 16f * s, y - 10f * s, x + side * 86f * s, y - 60f * s - flap, stroke)
            stroke.strokeWidth = 2.5f * s
            c.drawLine(x + side * 50f * s, y - 32f * s - flap * 0.5f, x + side * 78f * s, y + 10f * s - flap * 0.4f, stroke)
            c.drawLine(x + side * 40f * s, y - 24f * s - flap * 0.4f, x + side * 40f * s, y + 18f * s, stroke)
        }
        // Ribs and spine.
        stroke.color = bone
        stroke.strokeWidth = 3.5f * s
        for (i in 0 until 5) {
            val ry = y - 6f * s + i * 10f * s
            val w = (26f - i * 3f) * s
            rect.set(x - w, ry - 8f * s, x + w, ry + 8f * s)
            c.drawArc(rect, 20f, 140f, false, stroke)
        }
        stroke.strokeWidth = 5f * s
        c.drawLine(x, y - 30f * s, x, y + 50f * s, stroke)
        glow(c, x, y + 16f * s, 22f * s, fire, 0.5f + 0.2f * sin(t * 4f))
        // The skull, jaw dropping open to breathe.
        paint.color = bone
        rect.set(x - 24f * s, y - 70f * s, x + 24f * s, y - 34f * s); c.drawRoundRect(rect, 14f * s, 14f * s, paint)
        val jaw = cast * 12f * s
        rect.set(x - 18f * s, y - 36f * s + jaw, x + 18f * s, y - 24f * s + jaw); c.drawRoundRect(rect, 5f * s, 5f * s, paint)
        if (cast > 0f) glow(c, x, y - 34f * s + jaw * 0.5f, 30f * s, fire, cast)
        paint.color = 0xFF0A1410.toInt()
        c.drawCircle(x - 10f * s, y - 54f * s, 6f * s, paint)
        c.drawCircle(x + 10f * s, y - 54f * s, 6f * s, paint)
        glow(c, x - 10f * s, y - 54f * s, 12f * s, fire, 0.9f)
        glow(c, x + 10f * s, y - 54f * s, 12f * s, fire, 0.9f)
        paint.color = bone
        for (side in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(x + side * 14f * s, y - 68f * s)
            path.quadTo(x + side * 34f * s, y - 86f * s, x + side * 30f * s, y - 104f * s)
            path.quadTo(x + side * 26f * s, y - 84f * s, x + side * 6f * s, y - 66f * s)
            path.close()
            c.drawPath(path, paint)
        }
    }

    /** A towering red demon: great horns, bat wings, a crown of fire. */
    private fun demonLord(c: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, cast: Float) {
        val y = y0 + sin(t * 1.7f) * 3f * s
        val red = tint(0xFFA8201A.toInt(), hit)
        val dark = tint(0xFF5A0A0A.toInt(), hit)
        glow(c, x, y, 170f * s, 0xFFFF3A1A.toInt(), 0.2f + 0.35f * cast)
        // Wings.
        val flap = sin(t * 2.6f) * 12f * s
        paint.color = tint(0xFF3A0808.toInt(), hit)
        for (side in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(x + side * 20f * s, y - 26f * s)
            path.lineTo(x + side * 92f * s, y - 74f * s - flap)
            path.lineTo(x + side * 84f * s, y - 30f * s - flap * 0.5f)
            path.lineTo(x + side * 70f * s, y - 36f * s)
            path.lineTo(x + side * 66f * s, y)
            path.lineTo(x + side * 52f * s, y - 10f * s)
            path.lineTo(x + side * 40f * s, y + 20f * s)
            path.close()
            c.drawPath(path, paint)
        }
        // Body.
        paint.color = dark
        c.drawRoundRect(x - 26f * s, y + 30f * s, x - 8f * s, y + 66f * s, 7f * s, 7f * s, paint)
        c.drawRoundRect(x + 8f * s, y + 30f * s, x + 26f * s, y + 66f * s, 7f * s, 7f * s, paint)
        paint.shader = LinearGradient(x, y - 34f * s, x, y + 40f * s, red, dark, Shader.TileMode.CLAMP)
        rect.set(x - 36f * s, y - 34f * s, x + 36f * s, y + 40f * s); c.drawRoundRect(rect, 18f * s, 18f * s, paint)
        paint.shader = null
        // Glowing cracks on the chest.
        addStroke.strokeWidth = 2.5f * s
        addStroke.color = a(0xFFFFA030.toInt(), 0.6f + 0.3f * sin(t * 3f))
        c.drawLine(x - 12f * s, y - 16f * s, x, y + 2f * s, addStroke)
        c.drawLine(x, y + 2f * s, x + 10f * s, y - 12f * s, addStroke)
        c.drawLine(x, y + 2f * s, x - 4f * s, y + 22f * s, addStroke)
        // Arms; a fireball gathers in the raised hand.
        paint.color = red
        c.drawRoundRect(x - 56f * s, y - 26f * s, x - 34f * s, y + 22f * s, 10f * s, 10f * s, paint)
        c.drawRoundRect(x + 34f * s, y - 26f * s - cast * 26f * s, x + 56f * s, y + 22f * s - cast * 26f * s, 10f * s, 10f * s, paint)
        if (cast > 0f) {
            glow(c, x + 45f * s, y - 40f * s - cast * 26f * s, 34f * s * cast, 0xFFFFC040.toInt(), 1f)
            glow(c, x + 45f * s, y - 40f * s - cast * 26f * s, 14f * s * cast, WHITE, 1f)
        }
        // Head, horns and a crown of fire.
        paint.color = red
        c.drawCircle(x, y - 52f * s, 22f * s, paint)
        paint.color = 0xFF1A0A08.toInt()
        for (side in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(x + side * 12f * s, y - 66f * s)
            path.quadTo(x + side * 44f * s, y - 76f * s, x + side * 40f * s, y - 110f * s)
            path.quadTo(x + side * 34f * s, y - 82f * s, x + side * 4f * s, y - 70f * s)
            path.close()
            c.drawPath(path, paint)
        }
        eyes(c, x, y - 54f * s, 8f * s, 3.2f * s, 0xFFFFE070.toInt())
        for (i in -2..2) {
            val h = (16f + 6f * sin(t * 9f + i * 1.7f)) * s
            glow(c, x + i * 8f * s, y - 76f * s - h * 0.5f, h * 0.6f, if (i % 2 == 0) 0xFFFF7A1A.toInt() else 0xFFFFD050.toInt(), 0.9f)
        }
    }

    // ------------------------------------------------------------------
    // The first five, and portraits
    // ------------------------------------------------------------------

    fun horns(canvas: Canvas, x: Float, y: Float, s: Float) {
        paint.color = 0xFF2A1A3A.toInt()
        for (side in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(x + side * 8f * s, y)
            path.quadTo(x + side * 26f * s, y - 10f * s, x + side * 22f * s, y - 30f * s)
            path.quadTo(x + side * 16f * s, y - 12f * s, x + side * 2f * s, y + 4f * s)
            path.close()
            canvas.drawPath(path, paint)
        }
    }

    /** A small winged fire imp. */
    fun imp(canvas: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, casting: Float) {
        val y = y0 + sin(t * 7f) * 6f * s
        WizardArt.glowSprite(canvas, x, y, 80f * s, 0xFFFF6A20.toInt(), 0.3f + casting * 0.4f)
        // Wings.
        val flap = sin(t * 18f)
        paint.color = 0xFF5A1010.toInt()
        for (side in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(x + side * 8f * s, y - 4f * s)
            path.lineTo(x + side * 46f * s, y - (24f + 14f * flap) * s)
            path.lineTo(x + side * 38f * s, y + 2f * s)
            path.lineTo(x + side * 28f * s, y - 4f * s)
            path.lineTo(x + side * 20f * s, y + 8f * s)
            path.close()
            canvas.drawPath(path, paint)
        }
        // Body and head.
        paint.color = if (hit > 0.5f) 0xFFFFFFFF.toInt() else 0xFFC8301C.toInt()
        canvas.drawOval(x - 14f * s, y - 6f * s, x + 14f * s, y + 26f * s, paint)
        canvas.drawCircle(x, y - 16f * s, 15f * s, paint)
        // Tail.
        stroke.strokeWidth = 3f * s
        stroke.color = 0xFFC8301C.toInt()
        path.rewind()
        path.moveTo(x, y + 22f * s)
        path.quadTo(x + 26f * s, y + 36f * s + sin(t * 5f) * 6f * s, x + 20f * s, y + 48f * s)
        canvas.drawPath(path, stroke)
        // Horns and eyes.
        paint.color = 0xFF2A0A06.toInt()
        for (side in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(x + side * 6f * s, y - 28f * s)
            path.lineTo(x + side * 16f * s, y - 44f * s)
            path.lineTo(x + side * 13f * s, y - 24f * s)
            path.close()
            canvas.drawPath(path, paint)
        }
        paint.color = 0xFFFFE070.toInt()
        canvas.drawCircle(x - 5f * s, y - 17f * s, 3.2f * s, paint)
        canvas.drawCircle(x + 5f * s, y - 17f * s, 3.2f * s, paint)
        if (casting > 0f) WizardArt.glowSprite(canvas, x + 18f * s, y + 4f * s, 30f * s, 0xFFFFC040.toInt(), 0.5f + casting * 0.5f)
    }

    /** A stone golem with glowing blue runes (only lightning hurts it). */
    fun golem(canvas: Canvas, x: Float, y0: Float, s: Float, t: Float, hit: Float, casting: Float) {
        val y = y0 + sin(t * 1.6f) * 2f * s
        val rock = if (hit > 0.5f) 0xFFFFFFFF.toInt() else 0xFF6E6458.toInt()
        val dark = 0xFF4A4238.toInt()
        WizardArt.glowSprite(canvas, x, y, 120f * s, 0xFF8FD8FF.toInt(), 0.14f + casting * 0.3f)
        // Legs.
        paint.color = dark
        canvas.drawRoundRect(x - 26f * s, y + 30f * s, x - 8f * s, y + 66f * s, 6f * s, 6f * s, paint)
        canvas.drawRoundRect(x + 8f * s, y + 30f * s, x + 26f * s, y + 66f * s, 6f * s, 6f * s, paint)
        // Body.
        paint.color = rock
        canvas.drawRoundRect(x - 38f * s, y - 30f * s, x + 38f * s, y + 38f * s, 16f * s, 16f * s, paint)
        // Arms (the right one lifts while it throws).
        paint.color = dark
        val lift = casting * 30f * s
        canvas.drawRoundRect(x - 58f * s, y - 22f * s, x - 36f * s, y + 30f * s, 9f * s, 9f * s, paint)
        canvas.drawRoundRect(x + 36f * s, y - 22f * s - lift, x + 58f * s, y + 30f * s - lift, 9f * s, 9f * s, paint)
        if (casting > 0f) {
            paint.color = 0xFF8A7E6E.toInt()
            canvas.drawCircle(x + 47f * s, y - 34f * s - lift, 14f * s * casting, paint)
        }
        // Head.
        paint.color = rock
        canvas.drawRoundRect(x - 20f * s, y - 56f * s, x + 20f * s, y - 26f * s, 8f * s, 8f * s, paint)
        // Glowing eyes and rune cracks.
        val glow = 0xFF8FD8FF.toInt()
        WizardArt.glowSprite(canvas, x - 8f * s, y - 42f * s, 12f * s, glow, 1f)
        WizardArt.glowSprite(canvas, x + 8f * s, y - 42f * s, 12f * s, glow, 1f)
        addStroke.strokeWidth = 2.5f * s
        addStroke.color = ParticleSystem.withAlpha(glow, 0.6f + 0.3f * sin(t * 3f))
        path.rewind()
        path.moveTo(x - 20f * s, y - 10f * s)
        path.lineTo(x - 4f * s, y + 4f * s)
        path.lineTo(x - 14f * s, y + 20f * s)
        path.moveTo(x + 22f * s, y - 14f * s)
        path.lineTo(x + 8f * s, y + 2f * s)
        path.lineTo(x + 18f * s, y + 24f * s)
        canvas.drawPath(path, addStroke)
    }

    /** [kind] standing still, for the bestiary and the "new enemy" card. */
    fun portrait(c: Canvas, kind: EnemyKind, x: Float, y: Float, s: Float, t: Float) {
        val e = Enemy(0, kind, 0f, 1f, 0f)
        if (kind == EnemyKind.BOMBER) e.guard = SurvivalDirector.BOMB_FUSE
        when (kind) {
            EnemyKind.APPRENTICE, EnemyKind.HEALER -> WizardArt.draw(c, x, y, s, kind.robe, kind.glow, t, 0f, 0f)
            EnemyKind.WARLOCK -> {
                glow(c, x, y, 150f * s, kind.glow, 0.22f)
                WizardArt.draw(c, x, y, s, kind.robe, kind.glow, t, 0f, 0f)
                horns(c, x, y - 58f * s, s)
            }
            EnemyKind.IMP -> imp(c, x, y, s, t, 0f, 0f)
            EnemyKind.GOLEM -> golem(c, x, y, s, t, 0f, 0f)
            else -> draw(c, e, x, y, s, t)
        }
    }

    // ------------------------------------------------------------------
    // Shots
    // ------------------------------------------------------------------

    /** The shots of the new creatures. Returns false for a kind drawn elsewhere. */
    fun shot(c: Canvas, p: Projectile, x: Float, y: Float, dp: Float, t: Float): Boolean {
        when (p.kind) {
            ShotKind.DAGGER -> {
                // An arrow or a thrown dagger, pointing down its flight.
                glow(c, x, y, 34f * dp, 0xFFFFE6A0.toInt(), 0.4f)
                c.save()
                c.rotate(180f + p.curve * 10f, x, y)
                paint.color = 0xFFE8ECF4.toInt()
                path.rewind()
                path.moveTo(x, y - 18f * dp); path.lineTo(x + 4f * dp, y - 8f * dp); path.lineTo(x - 4f * dp, y - 8f * dp); path.close()
                c.drawPath(path, paint)
                stroke.color = 0xFF8A6A3A.toInt()
                stroke.strokeWidth = 2.2f * dp
                c.drawLine(x, y - 8f * dp, x, y + 16f * dp, stroke)
                stroke.color = 0xFFC83A3A.toInt()
                c.drawLine(x - 4f * dp, y + 16f * dp, x, y + 10f * dp, stroke)
                c.drawLine(x + 4f * dp, y + 16f * dp, x, y + 10f * dp, stroke)
                c.restore()
            }
            ShotKind.STINGER -> {
                // A glob of acid.
                glow(c, x, y, 50f * dp, 0xFFB6FF5A.toInt(), 0.5f)
                paint.color = 0xEE8ADA3A.toInt()
                val w = 1f + 0.15f * sin(t * 14f)
                rect.set(x - 11f * dp * w, y - 11f * dp / w, x + 11f * dp * w, y + 11f * dp / w); c.drawOval(rect, paint)
                paint.color = 0x88FFFFFF.toInt()
                c.drawCircle(x - 4f * dp, y - 4f * dp, 3f * dp, paint)
            }
            ShotKind.SCYTHE -> {
                // A spinning crescent of light from the knight's sword.
                glow(c, x, y, 60f * dp, 0xFFE0F0FF.toInt(), 0.5f)
                addStroke.strokeWidth = 4f * dp
                addStroke.color = 0xFFF0F8FF.toInt()
                rect.set(x - 18f * dp, y - 18f * dp, x + 18f * dp, y + 18f * dp)
                c.drawArc(rect, (t * 720f) % 360f, 200f, false, addStroke)
            }
            ShotKind.BAT -> {
                glow(c, x, y, 40f * dp, 0xFFFF4A6A.toInt(), 0.45f)
                bat(c, x, y, dp * 1.2f, t * 20f + p.id, 0f)
            }
            ShotKind.FANG -> {
                // Ghost fire from the bone dragon.
                glow(c, x, y, 80f * dp, 0xFF6AFFB0.toInt(), 0.55f)
                glow(c, x, y, 26f * dp, 0xFFE0FFF0.toInt(), 0.9f)
                for (i in 0 until 3) {
                    val ang = t * 8f + i * TAU / 3
                    glow(c, x + cos(ang) * 12f * dp, y + sin(ang) * 12f * dp, 10f * dp, 0xFF2AD88A.toInt(), 0.8f)
                }
            }
            ShotKind.LAVA -> {
                // The beetle's blast rolling toward the player.
                val r = (16f + 6f * sin(t * 20f)) * dp
                glow(c, x, y, r * 5f, 0xFFFF7A1A.toInt(), 0.6f)
                glow(c, x, y, r * 2f, 0xFFFFE070.toInt(), 1f)
                paint.color = 0xFF3A1A08.toInt()
                c.drawCircle(x, y, r * 0.6f, paint)
            }
            else -> return false
        }
        return true
    }

    /** Big lettered countdown above a beetle. */
    fun fuseLabel(c: Canvas, text: Paint, x: Float, y: Float, seconds: Float, dp: Float) {
        val n = max(1, kotlin.math.ceil(seconds).toInt())
        text.textSize = 18f * dp
        text.color = if (seconds < 3f) 0xFFFF5A3A.toInt() else 0xFFFFD27A.toInt()
        c.drawText("\u2066💣 $n\u2069", x, y, text)
    }
}
