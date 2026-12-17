package com.spellcast.duel.fx

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.spellcast.duel.game.Boss
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The nine mega bosses: giants about a third bigger than any other boss, each with a glowing
 * aura, a slowly turning rune ring and its own body. All procedural, like the other bosses.
 */
object MegaBossArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = Path()

    /** How far below a normal boss's center a mega boss stands. */
    const val DROP = 52f
    /** How much bigger than a normal boss a mega boss is drawn. */
    const val SCALE = 1.2f

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) = WizardArt.glowSprite(c, x, y, r, color, a)
    private fun lighten(c: Int, t: Float) = WizardArt.lighten(c, t)
    private fun darken(c: Int, t: Float) = WizardArt.darken(c, t)
    private fun a(c: Int, k: Float) = ParticleSystem.withAlpha(c, k.coerceIn(0f, 1f))

    fun draw(c: Canvas, boss: Boss, cx: Float, cy: Float, s0: Float, time: Float, hit: Float, casting: Float, pose: BossPose): Boolean {
        if (!boss.isMega) return false
        val s = s0 * SCALE
        // Lower than a normal boss, so the giant's head stays under the HP bar.
        val y = cy + DROP * s0 + sin(time * 1.3f) * 5f * s
        val ch = if (pose.charging) pose.charge else 0f
        aura(c, cx, y, s, boss.glow, time, casting + ch)
        when (boss) {
            Boss.MEGA_TITAN -> titan(c, cx, y, s, time, casting, ch)
            Boss.MEGA_NIGHT -> night(c, cx, y, s, time, casting, ch)
            Boss.MEGA_WINTER -> winter(c, cx, y, s, time, casting, ch)
            Boss.MEGA_SPHINX -> sphinx(c, cx, y, s, time, casting, ch)
            Boss.MEGA_HEART -> heart(c, cx, y, s, time, casting, ch)
            Boss.MEGA_WORLD_TREE -> worldTree(c, cx, y, s, time, casting, ch)
            Boss.MEGA_SERPENT -> serpent(c, cx, y, s, time, casting, ch)
            Boss.MEGA_COLOSSUS -> colossus(c, cx, y, s, time, casting, ch)
            Boss.MEGA_TWILIGHT -> twilight(c, cx, y, s, time, casting, ch)
            else -> return false
        }
        if (pose.enraged) glow(c, cx, y, 170f * s, 0xFFFF3030.toInt(), 0.18f + 0.1f * sin(time * 9f))
        if (hit > 0f) glow(c, cx, y, 170f * s, 0xFFFFFFFF.toInt(), hit * 0.8f)
        return true
    }

    fun widthFactor(boss: Boss): Float? = if (boss.isMega) 1.9f else null

    // ------------------------------------------------------------------
    // Shared pieces
    // ------------------------------------------------------------------

    /** A big soft aura and a ring of runes turning behind the giant. */
    private fun aura(c: Canvas, cx: Float, y: Float, s: Float, color: Int, time: Float, power: Float) {
        glow(c, cx, y, 230f * s, color, 0.16f + 0.05f * sin(time * 2f) + power * 0.18f)
        val r = 120f * s
        addStroke.strokeWidth = 2.5f * s
        addStroke.color = a(color, 0.28f + power * 0.3f)
        c.drawCircle(cx, y - 10f * s, r, addStroke)
        for (i in 0 until 12) {
            val ang = time * 0.35f + i * (2 * PI.toFloat() / 12)
            val x = cx + cos(ang) * r
            val yy = y - 10f * s + sin(ang) * r
            addStroke.strokeWidth = 2f * s
            c.drawLine(x - 4f * s, yy - 5f * s, x + 4f * s, yy + 5f * s, addStroke)
            c.drawLine(x - 4f * s, yy + 5f * s, x + 4f * s, yy - 5f * s, addStroke)
        }
    }

    /** A massive torso from the shoulders down past the ground. */
    private fun torso(c: Canvas, cx: Float, y: Float, s: Float, top: Int, bottom: Int, width: Float = 1f) {
        path.rewind()
        path.moveTo(cx - 70f * s * width, y - 30f * s)
        path.quadTo(cx, y - 52f * s, cx + 70f * s * width, y - 30f * s)
        path.quadTo(cx + 86f * s * width, y + 40f * s, cx + 64f * s * width, y + 110f * s)
        path.lineTo(cx - 64f * s * width, y + 110f * s)
        path.quadTo(cx - 86f * s * width, y + 40f * s, cx - 70f * s * width, y - 30f * s)
        path.close()
        paint.shader = LinearGradient(cx, y - 50f * s, cx, y + 110f * s, top, bottom, Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
    }

    /** Two glowing eyes. */
    private fun eyes(c: Canvas, x: Float, y: Float, gap: Float, r: Float, color: Int, k: Float = 1f) {
        paint.color = 0xFF050208.toInt()
        c.drawCircle(x - gap, y, r * 0.8f, paint)
        c.drawCircle(x + gap, y, r * 0.8f, paint)
        glow(c, x - gap, y, r * 2.4f, color, 0.95f * k)
        glow(c, x + gap, y, r * 2.4f, color, 0.95f * k)
    }

    private fun spike(c: Canvas, x: Float, y: Float, w: Float, h: Float, rot: Float, color: Int) {
        c.save()
        c.rotate(rot, x, y)
        path.rewind()
        path.moveTo(x - w / 2f, y)
        path.lineTo(x, y - h)
        path.lineTo(x + w / 2f, y)
        path.close()
        paint.color = color
        c.drawPath(path, paint)
        c.restore()
    }

    private fun arm(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, w: Float, color: Int) {
        stroke.strokeWidth = w
        stroke.color = color
        c.drawLine(x0, y0, x1, y1, stroke)
    }

    // ------------------------------------------------------------------
    // 1. The Elemental Titan: magma rock, three element orbs, a crown of flame.
    // ------------------------------------------------------------------

    private fun titan(c: Canvas, cx: Float, y: Float, s: Float, time: Float, casting: Float, ch: Float) {
        torso(c, cx, y, s, 0xFF6A2A14.toInt(), 0xFF1A0804.toInt(), 1.1f)
        // Lava cracks.
        addStroke.strokeWidth = 3f * s
        addStroke.color = a(0xFFFF8A2A.toInt(), 0.7f + 0.3f * sin(time * 4f))
        for (i in -2..2) c.drawLine(cx + i * 22f * s, y - 20f * s, cx + i * 28f * s + 8f * s, y + 90f * s, addStroke)
        // Arms: ice on the left, lightning on the right.
        arm(c, cx - 70f * s, y - 20f * s, cx - 112f * s, y + 40f * s - casting * 30f * s, 26f * s, 0xFF3A6A8A.toInt())
        arm(c, cx + 70f * s, y - 20f * s, cx + 112f * s, y + 40f * s - casting * 30f * s, 26f * s, 0xFF4A3A7A.toInt())
        for (i in 0 until 3) spike(c, cx - 80f * s - i * 12f * s, y - 26f * s, 10f * s, 26f * s, -20f - i * 10f, 0xFFBFF4FF.toInt())
        glow(c, cx + 112f * s, y + 40f * s, 30f * s, 0xFF9FD8FF.toInt(), 0.6f + 0.4f * sin(time * 20f))
        // Head: a rock skull.
        paint.color = 0xFF4A2010.toInt()
        c.drawRoundRect(cx - 34f * s, y - 104f * s, cx + 34f * s, y - 44f * s, 16f * s, 16f * s, paint)
        eyes(c, cx, y - 76f * s, 13f * s, 6f * s, 0xFFFFC060.toInt())
        // A crown of flame.
        for (i in -3..3) {
            val h = (26f + 10f * sin(time * 6f + i)) * s
            glow(c, cx + i * 10f * s, y - 108f * s - h / 2f, 12f * s, 0xFFFF7A1A.toInt(), 0.8f)
            spike(c, cx + i * 10f * s, y - 102f * s, 9f * s, h, 0f, 0xFFFFA040.toInt())
        }
        // The three orbs.
        val colors = intArrayOf(0xFFFF5A1F.toInt(), 0xFF8FE8FF.toInt(), 0xFFFFE060.toInt())
        for (i in 0 until 3) {
            val ang = time * 0.9f + i * 2.094f
            glow(c, cx + cos(ang) * 130f * s, y - 20f * s + sin(ang) * 40f * s, (22f + ch * 14f) * s, colors[i], 0.9f)
        }
    }

    // ------------------------------------------------------------------
    // 2. The Mother of Night: a hooded giant with bat wings and a black crescent.
    // ------------------------------------------------------------------

    private fun night(c: Canvas, cx: Float, y: Float, s: Float, time: Float, casting: Float, ch: Float) {
        // Wings.
        val flap = sin(time * 1.6f) * 10f
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 40f * s, y - 30f * s)
            path.quadTo(cx + side * 150f * s, y - (120f + flap) * s, cx + side * 210f * s, y - 40f * s)
            for (k in 0 until 4) {
                val x0 = cx + side * (210f - k * 40f) * s
                path.quadTo(x0 - side * 20f * s, y - 10f * s, x0 - side * 40f * s, y + 10f * s)
            }
            path.lineTo(cx + side * 40f * s, y + 20f * s)
            path.close()
            paint.color = 0xFF1A0A2E.toInt()
            c.drawPath(path, paint)
        }
        torso(c, cx, y, s, 0xFF2A1450.toInt(), 0xFF05020C.toInt(), 0.9f)
        // Hood.
        path.rewind()
        path.moveTo(cx - 46f * s, y - 40f * s)
        path.quadTo(cx - 54f * s, y - 118f * s, cx, y - 128f * s)
        path.quadTo(cx + 54f * s, y - 118f * s, cx + 46f * s, y - 40f * s)
        path.close()
        paint.color = 0xFF1E0E3A.toInt()
        c.drawPath(path, paint)
        paint.color = 0xFF020104.toInt()
        c.drawOval(cx - 28f * s, y - 104f * s, cx + 28f * s, y - 52f * s, paint)
        eyes(c, cx, y - 80f * s, 11f * s, 5f * s, 0xFFC08CFF.toInt())
        // Many small eyes in the dark.
        for (i in 0 until 6) {
            val ex = cx + cos(i * 1.7f) * 18f * s
            val ey = y - 64f * s + sin(i * 2.3f) * 6f * s
            glow(c, ex, ey, 4f * s, 0xFFE0B0FF.toInt(), 0.5f + 0.4f * sin(time * 3f + i))
        }
        // A black crescent moon above.
        glow(c, cx, y - 150f * s, 40f * s, 0xFFC08CFF.toInt(), 0.4f + ch * 0.4f)
        paint.color = 0xFFD8C8FF.toInt()
        c.drawCircle(cx, y - 150f * s, 20f * s, paint)
        paint.color = 0xFF0A0418.toInt()
        c.drawCircle(cx + 8f * s, y - 154f * s, 18f * s, paint)
        if (casting > 0f) glow(c, cx, y + 10f * s, 60f * s, 0xFFA05CFF.toInt(), casting * 0.6f)
    }

    // ------------------------------------------------------------------
    // 3. Eternal Winter: a colossus of ice crystals with a beard of icicles.
    // ------------------------------------------------------------------

    private fun winter(c: Canvas, cx: Float, y: Float, s: Float, time: Float, casting: Float, ch: Float) {
        torso(c, cx, y, s, 0xFF8FD8F0.toInt(), 0xFF0C2A48.toInt(), 1.15f)
        // Crystal plates.
        for (i in -3..3) spike(c, cx + i * 20f * s, y + 20f * s + abs(i) * 6f * s, 18f * s, 50f * s, i * 6f, a(0xFFDFFBFF.toInt(), 0.55f))
        // Shoulder crystals.
        for (side in listOf(-1f, 1f)) for (k in 0 until 3)
            spike(c, cx + side * (64f + k * 12f) * s, y - 30f * s, 14f * s, (40f - k * 8f) * s, side * (25f + k * 15f), 0xFFBFF4FF.toInt())
        arm(c, cx - 76f * s, y - 16f * s, cx - 118f * s, y + 54f * s - casting * 36f * s, 28f * s, 0xFF5AA8D0.toInt())
        arm(c, cx + 76f * s, y - 16f * s, cx + 118f * s, y + 54f * s - casting * 36f * s, 28f * s, 0xFF5AA8D0.toInt())
        // Head and icicle beard.
        paint.color = 0xFF6AB8E0.toInt()
        c.drawRoundRect(cx - 32f * s, y - 108f * s, cx + 32f * s, y - 50f * s, 12f * s, 12f * s, paint)
        for (i in -3..3) spike(c, cx + i * 8f * s, y - 52f * s, 8f * s, -(26f - abs(i) * 4f) * s, 0f, 0xFFE8FCFF.toInt())
        eyes(c, cx, y - 84f * s, 12f * s, 5f * s, 0xFFB8F4FF.toInt())
        // Crown of ice spikes.
        for (i in -4..4) spike(c, cx + i * 8f * s, y - 106f * s, 8f * s, (24f + (4 - abs(i)) * 6f) * s, i * 5f, 0xFFDFFBFF.toInt())
        glow(c, cx, y - 130f * s, 50f * s, 0xFF9FF4FF.toInt(), 0.3f + ch * 0.5f)
    }

    // ------------------------------------------------------------------
    // 4. The Sphinx of Time: a golden lion body, a pharaoh's headdress, an hourglass.
    // ------------------------------------------------------------------

    private fun sphinx(c: Canvas, cx: Float, y: Float, s: Float, time: Float, casting: Float, ch: Float) {
        // Lion body lying down.
        paint.shader = LinearGradient(cx, y - 10f * s, cx, y + 100f * s, 0xFFE0A850.toInt(), 0xFF5A3810.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(cx - 150f * s, y + 10f * s, cx + 150f * s, y + 100f * s, 46f * s, 46f * s, paint)
        paint.shader = null
        // Paws.
        paint.color = 0xFFC89040.toInt()
        c.drawRoundRect(cx - 120f * s, y + 70f * s, cx - 40f * s, y + 108f * s, 18f * s, 18f * s, paint)
        c.drawRoundRect(cx + 40f * s, y + 70f * s, cx + 120f * s, y + 108f * s, 18f * s, 18f * s, paint)
        // Chest and headdress.
        torso(c, cx, y, s, 0xFFE8B860.toInt(), 0xFF8A5A20.toInt(), 0.7f)
        path.rewind()
        path.moveTo(cx - 60f * s, y - 30f * s)
        path.lineTo(cx - 40f * s, y - 120f * s)
        path.lineTo(cx + 40f * s, y - 120f * s)
        path.lineTo(cx + 60f * s, y - 30f * s)
        path.close()
        paint.shader = LinearGradient(cx - 60f * s, 0f, cx + 60f * s, 0f, intArrayOf(0xFF1A3A8A.toInt(), 0xFFFFD060.toInt(), 0xFF1A3A8A.toInt(), 0xFFFFD060.toInt(), 0xFF1A3A8A.toInt()), null, Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Face.
        paint.color = 0xFFD8A050.toInt()
        c.drawRoundRect(cx - 24f * s, y - 106f * s, cx + 24f * s, y - 50f * s, 14f * s, 14f * s, paint)
        eyes(c, cx, y - 84f * s, 10f * s, 4.5f * s, 0xFFFFE08A.toInt())
        paint.color = 0xFF2A1A08.toInt()
        c.drawRect(cx - 4f * s, y - 56f * s, cx + 4f * s, y - 40f * s, paint) // the beard
        // The hourglass, turning.
        val hx = cx
        val hy = y - 160f * s
        c.save()
        c.rotate(sin(time * 0.8f) * 20f + ch * 180f, hx, hy)
        stroke.strokeWidth = 3f * s
        stroke.color = 0xFFFFE08A.toInt()
        path.rewind()
        path.moveTo(hx - 16f * s, hy - 22f * s); path.lineTo(hx + 16f * s, hy - 22f * s); path.lineTo(hx - 16f * s, hy + 22f * s)
        path.lineTo(hx + 16f * s, hy + 22f * s); path.close()
        c.drawPath(path, stroke)
        c.restore()
        glow(c, hx, hy, 34f * s, 0xFFFFC85A.toInt(), 0.5f + casting * 0.4f)
    }

    // ------------------------------------------------------------------
    // 5. The Heart of Chaos: a pulsing heart in a cage of ribs, with horns.
    // ------------------------------------------------------------------

    private fun heart(c: Canvas, cx: Float, y: Float, s: Float, time: Float, casting: Float, ch: Float) {
        val beat = 1f + 0.08f * maxOf(0f, sin(time * 5f)).let { it * it * it } + ch * 0.1f
        torso(c, cx, y, s, 0xFF4A0A20.toInt(), 0xFF100206.toInt(), 1f)
        // The heart.
        val r = 44f * s * beat
        val hy = y + 10f * s
        paint.shader = RadialGradient(cx, hy, r * 1.4f, intArrayOf(0xFFFF8AB0.toInt(), 0xFFC0103A.toInt(), 0xFF3A0010.toInt()), null, Shader.TileMode.CLAMP)
        path.rewind()
        path.moveTo(cx, hy + r)
        path.cubicTo(cx - r * 1.6f, hy - r * 0.2f, cx - r * 0.7f, hy - r * 1.3f, cx, hy - r * 0.5f)
        path.cubicTo(cx + r * 0.7f, hy - r * 1.3f, cx + r * 1.6f, hy - r * 0.2f, cx, hy + r)
        c.drawPath(path, paint)
        paint.shader = null
        glow(c, cx, hy, r * 2.2f, 0xFFFF2A6A.toInt(), 0.35f * beat)
        // Ribs.
        stroke.strokeWidth = 7f * s
        stroke.color = 0xFF2A1018.toInt()
        for (i in 0 until 4) {
            val yy = hy - 40f * s + i * 24f * s
            c.drawArc(cx - 80f * s, yy - 30f * s, cx + 80f * s, yy + 30f * s, 200f, 140f, false, stroke)
        }
        // Head with long horns.
        paint.color = 0xFF2A0610.toInt()
        c.drawCircle(cx, y - 78f * s, 30f * s, paint)
        eyes(c, cx, y - 80f * s, 11f * s, 5f * s, 0xFFFF6A9A.toInt())
        stroke.strokeWidth = 9f * s
        stroke.color = 0xFF4A1020.toInt()
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 22f * s, y - 100f * s)
            path.quadTo(cx + side * 70f * s, y - 150f * s, cx + side * 40f * s, y - 190f * s)
            c.drawPath(path, stroke)
        }
        // Chaos sparks.
        for (i in 0 until 5) {
            val ang = time * 1.7f + i * 1.25f
            glow(c, cx + cos(ang) * 110f * s, y - 20f * s + sin(ang * 1.3f) * 60f * s, 10f * s, 0xFFFF6A9A.toInt(), 0.7f)
        }
        if (casting > 0f) glow(c, cx, hy, 90f * s, 0xFFFF2A6A.toInt(), casting * 0.5f)
    }

    // ------------------------------------------------------------------
    // 6. The Corrupted World Tree: a trunk with a face, poisoned branches and roots.
    // ------------------------------------------------------------------

    private fun worldTree(c: Canvas, cx: Float, y: Float, s: Float, time: Float, casting: Float, ch: Float) {
        // Roots.
        stroke.color = 0xFF2A1A0E.toInt()
        for (i in -3..3) {
            stroke.strokeWidth = (14f - abs(i) * 2f) * s
            path.rewind()
            path.moveTo(cx + i * 14f * s, y + 80f * s)
            path.quadTo(cx + i * 40f * s, y + 100f * s, cx + i * 60f * s, y + 116f * s)
            c.drawPath(path, stroke)
        }
        // Trunk.
        paint.shader = LinearGradient(cx - 50f * s, 0f, cx + 50f * s, 0f, 0xFF2A1A0E.toInt(), 0xFF5A3A20.toInt(), Shader.TileMode.MIRROR)
        c.drawRoundRect(cx - 52f * s, y - 110f * s, cx + 52f * s, y + 100f * s, 24f * s, 24f * s, paint)
        paint.shader = null
        // Branches with corrupted leaves.
        stroke.strokeWidth = 12f * s
        stroke.color = 0xFF3A2614.toInt()
        val sway = sin(time * 0.9f) * 6f * s
        for (side in listOf(-1f, 1f)) for (k in 0 until 2) {
            val bx = cx + side * (120f + k * 30f) * s + sway
            val by = y - (130f - k * 50f) * s
            c.drawLine(cx + side * 30f * s, y - (90f - k * 40f) * s, bx, by, stroke)
            for (j in 0 until 5) glow(c, bx + cos(j * 1.3f) * 26f * s, by + sin(j * 1.9f) * 18f * s, 22f * s, if ((j + k) % 2 == 0) 0xFF9A4AFF.toInt() else 0xFF5CE08A.toInt(), 0.55f)
        }
        // The face in the bark.
        paint.color = 0xFF120A04.toInt()
        c.drawOval(cx - 30f * s, y - 70f * s, cx - 8f * s, y - 52f * s, paint)
        c.drawOval(cx + 8f * s, y - 70f * s, cx + 30f * s, y - 52f * s, paint)
        glow(c, cx - 19f * s, y - 61f * s, 11f * s, 0xFF9AFF8A.toInt(), 0.9f)
        glow(c, cx + 19f * s, y - 61f * s, 11f * s, 0xFF9AFF8A.toInt(), 0.9f)
        paint.color = 0xFF0A0602.toInt()
        c.drawOval(cx - 20f * s, y - 36f * s, cx + 20f * s, y - 10f * s + casting * 12f * s, paint)
        glow(c, cx, y - 24f * s, 30f * s, 0xFF6AFF4A.toInt(), 0.3f + ch * 0.6f)
    }

    // ------------------------------------------------------------------
    // 7. The Abyss Serpent: coils rising out of dark water, a finned head.
    // ------------------------------------------------------------------

    private fun serpent(c: Canvas, cx: Float, y: Float, s: Float, time: Float, casting: Float, ch: Float) {
        // Coils behind.
        stroke.color = 0xFF0E3A5A.toInt()
        for (i in 0 until 3) {
            val x = cx + (i - 1) * 90f * s
            stroke.strokeWidth = 34f * s
            c.drawArc(x - 44f * s, y + 30f * s - 40f * s, x + 44f * s, y + 30f * s + 40f * s, 180f, 180f, false, stroke)
        }
        // The neck.
        path.rewind()
        val t = sin(time * 1.2f) * 12f * s
        path.moveTo(cx - 34f * s, y + 100f * s)
        path.cubicTo(cx - 60f * s + t, y + 20f * s, cx + 40f * s - t, y - 30f * s, cx - 10f * s, y - 70f * s)
        path.lineTo(cx + 30f * s, y - 60f * s)
        path.cubicTo(cx + 80f * s - t, y - 20f * s, cx - 20f * s + t, y + 30f * s, cx + 34f * s, y + 100f * s)
        path.close()
        paint.shader = LinearGradient(cx - 40f * s, 0f, cx + 40f * s, 0f, 0xFF1A6A9A.toInt(), 0xFF06203A.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Belly scales.
        addStroke.strokeWidth = 2f * s
        addStroke.color = a(0xFF8AD8FF.toInt(), 0.5f)
        for (i in 0 until 6) c.drawLine(cx - 14f * s, y + 80f * s - i * 24f * s, cx + 14f * s, y + 80f * s - i * 24f * s, addStroke)
        // Head with fins.
        paint.color = 0xFF145A8A.toInt()
        c.drawOval(cx - 40f * s, y - 120f * s, cx + 52f * s, y - 56f * s, paint)
        for (side in listOf(-1f, 1f)) spike(c, cx + side * 40f * s, y - 96f * s, 20f * s, 46f * s, side * 60f, 0xFF3AA8FF.toInt())
        spike(c, cx + 6f * s, y - 118f * s, 18f * s, 34f * s, 0f, 0xFF3AA8FF.toInt())
        eyes(c, cx + 6f * s, y - 92f * s, 16f * s, 5f * s, 0xFF8AFFE8.toInt())
        // Jaws open when casting.
        paint.color = 0xFF020A14.toInt()
        c.drawOval(cx - 10f * s, y - 74f * s, cx + 30f * s, y - 62f * s + casting * 14f * s, paint)
        // Water line.
        paint.shader = LinearGradient(cx, y + 90f * s, cx, y + 130f * s, 0x6630A0E0, 0x00102030, Shader.TileMode.CLAMP)
        c.drawRect(cx - 200f * s, y + 90f * s, cx + 200f * s, y + 130f * s, paint)
        paint.shader = null
        glow(c, cx + 10f * s, y - 70f * s, 40f * s, 0xFF3AA8FF.toInt(), ch * 0.7f)
    }

    // ------------------------------------------------------------------
    // 8. The Sky Colossus: a machine giant with a visor eye and turning gears.
    // ------------------------------------------------------------------

    private fun colossus(c: Canvas, cx: Float, y: Float, s: Float, time: Float, casting: Float, ch: Float) {
        torso(c, cx, y, s, 0xFFB8B0D0.toInt(), 0xFF2A2440.toInt(), 1.1f)
        // Rune plates.
        addStroke.strokeWidth = 2.5f * s
        addStroke.color = a(0xFFFFE08A.toInt(), 0.6f + 0.3f * sin(time * 3f))
        for (i in -1..1) c.drawRect(cx + i * 36f * s - 12f * s, y + 6f * s, cx + i * 36f * s + 12f * s, y + 40f * s, addStroke)
        // Shoulder gears.
        for (side in listOf(-1f, 1f)) gear(c, cx + side * 84f * s, y - 30f * s, 30f * s, time * 40f * side, 0xFF8A7A50.toInt())
        arm(c, cx - 84f * s, y - 10f * s, cx - 120f * s, y + 60f * s - casting * 40f * s, 24f * s, 0xFF6A6080.toInt())
        arm(c, cx + 84f * s, y - 10f * s, cx + 120f * s, y + 60f * s - casting * 40f * s, 24f * s, 0xFF6A6080.toInt())
        // Square head and the visor.
        paint.color = 0xFF8A84A8.toInt()
        c.drawRect(cx - 34f * s, y - 110f * s, cx + 34f * s, y - 48f * s, paint)
        paint.color = 0xFF0A0814.toInt()
        c.drawRect(cx - 28f * s, y - 86f * s, cx + 28f * s, y - 72f * s, paint)
        val scan = sin(time * 2f) * 20f * s
        glow(c, cx + scan, y - 79f * s, 14f * s, 0xFFFFF0B0.toInt(), 1f)
        // Antenna.
        stroke.strokeWidth = 3f * s
        stroke.color = 0xFFB8B0D0.toInt()
        c.drawLine(cx, y - 110f * s, cx, y - 140f * s, stroke)
        glow(c, cx, y - 142f * s, 14f * s + ch * 20f * s, 0xFFFFE08A.toInt(), 0.9f)
    }

    private fun gear(c: Canvas, x: Float, y: Float, r: Float, deg: Float, color: Int) {
        c.save()
        c.rotate(deg, x, y)
        paint.color = color
        for (i in 0 until 8) {
            c.save()
            c.rotate(i * 45f, x, y)
            c.drawRect(x - r * 0.18f, y - r * 1.2f, x + r * 0.18f, y - r * 0.8f, paint)
            c.restore()
        }
        c.drawCircle(x, y, r, paint)
        paint.color = darken(color, 0.5f)
        c.drawCircle(x, y, r * 0.35f, paint)
        c.restore()
    }

    // ------------------------------------------------------------------
    // 9. The Last Twilight: a figure of sunset and void with a crown of dying stars.
    // ------------------------------------------------------------------

    private fun twilight(c: Canvas, cx: Float, y: Float, s: Float, time: Float, casting: Float, ch: Float) {
        // An eclipsed halo.
        glow(c, cx, y - 90f * s, 120f * s, 0xFFFF9A4A.toInt(), 0.25f)
        paint.color = 0xFF0A0418.toInt()
        c.drawCircle(cx, y - 90f * s, 70f * s, paint)
        addStroke.strokeWidth = 4f * s
        addStroke.color = a(0xFFFFB070.toInt(), 0.8f)
        c.drawArc(cx - 72f * s, y - 162f * s, cx + 72f * s, y - 18f * s, 200f + time * 10f, 140f, false, addStroke)
        // Body from sunset to void.
        torso(c, cx, y, s, 0xFFB06040.toInt(), 0xFF06020E.toInt(), 0.95f)
        // Flowing sleeves.
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 60f * s, y - 30f * s)
            path.quadTo(cx + side * 140f * s, y + (10f - casting * 40f) * s, cx + side * 120f * s, y + 90f * s)
            path.lineTo(cx + side * 70f * s, y + 60f * s)
            path.close()
            paint.color = 0xFF3A1A4A.toInt()
            c.drawPath(path, paint)
        }
        // A faceless head.
        paint.color = 0xFF020106.toInt()
        c.drawOval(cx - 26f * s, y - 112f * s, cx + 26f * s, y - 54f * s, paint)
        eyes(c, cx, y - 84f * s, 10f * s, 4f * s, 0xFFE0C8FF.toInt())
        // The crown of dying stars.
        for (i in 0 until 7) {
            val ang = PI.toFloat() * (0.15f + 0.7f * i / 6f)
            val x = cx - cos(ang) * 46f * s
            val yy = y - 100f * s - sin(ang) * 46f * s
            val flicker = 0.5f + 0.5f * sin(time * 4f + i * 1.7f)
            glow(c, x, yy, (8f + 6f * flicker) * s, if (i % 2 == 0) 0xFFFFE0A0.toInt() else 0xFFB08CFF.toInt(), 0.5f + 0.5f * flicker)
        }
        glow(c, cx, y, 80f * s, 0xFFB08CFF.toInt(), ch * 0.6f)
    }
}
