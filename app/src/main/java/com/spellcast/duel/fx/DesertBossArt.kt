package com.spellcast.duel.fx

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.spellcast.duel.game.Boss
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Procedural portraits of chapter 4: the Desert of Time. */
object DesertBossArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private val rect = RectF()

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) = WizardArt.glowSprite(c, x, y, r, color, a)
    private fun bob(time: Float, s: Float) = sin(time * 2.1f) * 4f * s
    private fun hitGlow(c: Canvas, x: Float, y: Float, r: Float, hit: Float) { if (hit > 0f) glow(c, x, y, r, 0xFFFFFFFF.toInt(), hit * 0.8f) }

    fun draw(c: Canvas, boss: Boss, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose): Boolean {
        when (boss) {
            Boss.SAND_GUARDIAN -> sandGuardian(c, cx, cy, s, time, hit, casting)
            Boss.MIRROR_DEMON -> mirrorDemon(c, cx, cy, s, time, hit, casting, pose)
            Boss.TIME_WIZARD -> timeWizard(c, cx, cy, s, time, hit, casting)
            Boss.MUMMY -> mummy(c, cx, cy, s, time, hit, casting)
            Boss.GIANT_SCORPION -> scorpion(c, cx, cy, s, time, hit, casting, pose)
            Boss.PHARAOH -> pharaoh(c, cx, cy, s, time, hit, casting, pose)
            else -> return false
        }
        return true
    }

    // ------------------------------------------------------------------
    // 19. Sand Guardian: a jackal-headed warden in golden armor with a spear.
    // ------------------------------------------------------------------

    private fun sandGuardian(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float) {
        val b = Boss.SAND_GUARDIAN
        // Swirling sand around the feet.
        addStroke.strokeWidth = 4f * s
        addStroke.color = ParticleSystem.withAlpha(0xFFE8C880.toInt(), 0.5f)
        for (i in 0 until 3) {
            rect.set(cx - (70f + i * 12f) * s, cy + (60f + i * 4f) * s, cx + (70f + i * 12f) * s, cy + (86f + i * 6f) * s)
            c.drawArc(rect, (time * (160f + i * 50f)) % 360f, 140f, false, addStroke)
        }
        WizardArt.draw(c, cx, cy, s, b.robe, b.glow, time, hit, casting)
        val y = cy + bob(time, s)
        // Jackal head over the hat: a dark head with tall ears and a snout.
        paint.color = 0xFF1A140C.toInt()
        c.drawCircle(cx, y - 32f * s, 19f * s, paint)
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 6f * s, y - 46f * s)
            path.lineTo(cx + side * 18f * s, y - 88f * s)
            path.lineTo(cx + side * 22f * s, y - 40f * s)
            path.close()
            c.drawPath(path, paint)
        }
        path.rewind()
        path.moveTo(cx - 10f * s, y - 30f * s)
        path.lineTo(cx - 40f * s, y - 20f * s)
        path.lineTo(cx - 8f * s, y - 16f * s)
        path.close()
        c.drawPath(path, paint)
        glow(c, cx - 4f * s, y - 36f * s, 9f * s, b.glow, 1f)
        glow(c, cx + 8f * s, y - 36f * s, 9f * s, b.glow, 1f)
        // Golden collar.
        paint.color = 0xFFE8B040.toInt()
        rect.set(cx - 26f * s, y - 18f * s, cx + 26f * s, y - 6f * s)
        c.drawRoundRect(rect, 6f * s, 6f * s, paint)
        paint.color = 0xFF2A5AA8.toInt()
        for (i in -2..2) c.drawRect(cx + i * 9f * s - 2f * s, y - 17f * s, cx + i * 9f * s + 2f * s, y - 7f * s, paint)
        // Spear in the left hand.
        stroke.color = 0xFF8A6A3A.toInt()
        stroke.strokeWidth = 4f * s
        c.drawLine(cx - 56f * s, y + 80f * s, cx - 60f * s, y - 80f * s, stroke)
        paint.color = 0xFFE8C060.toInt()
        path.rewind()
        path.moveTo(cx - 60f * s, y - 104f * s)
        path.lineTo(cx - 68f * s, y - 80f * s)
        path.lineTo(cx - 52f * s, y - 80f * s)
        path.close()
        c.drawPath(path, paint)
    }

    // ------------------------------------------------------------------
    // 20. Mirror Demon: a horned red demon holding a great hand mirror.
    // ------------------------------------------------------------------

    private fun mirrorDemon(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.MIRROR_DEMON
        val cy = cy0 + bob(time, s)
        glow(c, cx, cy, 140f * s, b.glow, 0.18f + casting * 0.2f)
        // Bat-like wings.
        paint.color = 0xFF3A1010.toInt()
        for (side in listOf(-1f, 1f)) {
            val flap = sin(time * 2.5f) * 8f * s
            path.rewind()
            path.moveTo(cx + side * 20f * s, cy - 20f * s)
            path.lineTo(cx + side * 100f * s, cy - 70f * s - flap)
            path.lineTo(cx + side * 90f * s, cy - 20f * s)
            path.lineTo(cx + side * 110f * s, cy + 10f * s + flap)
            path.lineTo(cx + side * 30f * s, cy + 20f * s)
            path.close()
            c.drawPath(path, paint)
        }
        // Body.
        path.rewind()
        path.moveTo(cx - 24f * s, cy - 18f * s)
        path.lineTo(cx + 24f * s, cy - 18f * s)
        path.quadTo(cx + 40f * s, cy + 40f * s, cx + 34f * s, cy + 80f * s)
        path.lineTo(cx - 34f * s, cy + 80f * s)
        path.quadTo(cx - 40f * s, cy + 40f * s, cx - 24f * s, cy - 18f * s)
        path.close()
        paint.shader = LinearGradient(cx, cy - 20f * s, cx, cy + 80f * s, 0xFFA03A2A.toInt(), 0xFF2A0808.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Head and horns.
        paint.color = 0xFF8A2A1A.toInt()
        c.drawCircle(cx, cy - 32f * s, 19f * s, paint)
        paint.color = 0xFF2A1A14.toInt()
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 10f * s, cy - 46f * s)
            path.quadTo(cx + side * 34f * s, cy - 60f * s, cx + side * 28f * s, cy - 86f * s)
            path.quadTo(cx + side * 24f * s, cy - 58f * s, cx + side * 4f * s, cy - 48f * s)
            path.close()
            c.drawPath(path, paint)
        }
        glow(c, cx - 7f * s, cy - 34f * s, 9f * s, b.glow, 1f)
        glow(c, cx + 7f * s, cy - 34f * s, 9f * s, b.glow, 1f)
        // Grin.
        stroke.color = 0xFFFFE0A0.toInt()
        stroke.strokeWidth = 2f * s
        rect.set(cx - 9f * s, cy - 30f * s, cx + 9f * s, cy - 18f * s)
        c.drawArc(rect, 20f, 140f, false, stroke)
        // The great mirror in his right hand.
        val mx = cx + 62f * s
        val my = cy + 6f * s
        stroke.color = 0xFF8A6A2A.toInt()
        stroke.strokeWidth = 6f * s
        c.drawLine(cx + 26f * s, cy + 10f * s, mx, my + 30f * s, stroke)
        paint.color = 0xFFD8A040.toInt()
        rect.set(mx - 26f * s, my - 38f * s, mx + 26f * s, my + 34f * s)
        c.drawOval(rect, paint)
        rect.set(mx - 21f * s, my - 33f * s, mx + 21f * s, my + 29f * s)
        paint.shader = LinearGradient(mx - 20f * s, my - 30f * s, mx + 20f * s, my + 30f * s, 0xFFE6F0FF.toInt(), 0xFF6A7A9A.toInt(), Shader.TileMode.CLAMP)
        c.drawOval(rect, paint)
        paint.shader = null
        val shine = (time * 0.7f) % 1f
        glow(c, mx - 20f * s + shine * 40f * s, my - 10f * s, 16f * s, 0xFFFFFFFF.toInt(), 0.6f)
        if (pose.charging || casting > 0f) glow(c, mx, my, 60f * s, b.glow, 0.5f)
        hitGlow(c, cx, cy, 150f * s, hit)
    }

    // ------------------------------------------------------------------
    // 21. Time Wizard: an old wizard with a long beard and an hourglass staff.
    // ------------------------------------------------------------------

    private fun timeWizard(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float) {
        val b = Boss.TIME_WIZARD
        WizardArt.draw(c, cx, cy, s, b.robe, b.glow, time, hit, casting)
        val y = cy + bob(time, s)
        // Long white beard.
        path.rewind()
        path.moveTo(cx - 13f * s, y - 20f * s)
        path.quadTo(cx - 16f * s, y + 14f * s, cx + sin(time * 1.6f) * 3f * s, y + 40f * s)
        path.quadTo(cx + 16f * s, y + 14f * s, cx + 13f * s, y - 20f * s)
        path.close()
        paint.color = 0xFFE8E8F0.toInt()
        c.drawPath(path, paint)
        // Stars on the hat.
        for (i in 0 until 3) glow(c, cx - 6f * s + i * 8f * s, y - 70f * s + i * 10f * s, 6f * s, 0xFFFFE08A.toInt(), 0.9f)
        // An hourglass replaces the orb of the staff.
        val ox = cx + 56f * s
        val oy = y - 60f * s
        val r = 13f * s
        stroke.color = 0xFFD8B860.toInt()
        stroke.strokeWidth = 3f * s
        c.drawLine(ox - r, oy - r * 1.4f, ox + r, oy - r * 1.4f, stroke)
        c.drawLine(ox - r, oy + r * 1.4f, ox + r, oy + r * 1.4f, stroke)
        path.rewind()
        path.moveTo(ox - r * 0.8f, oy - r * 1.3f); path.lineTo(ox + r * 0.8f, oy - r * 1.3f); path.lineTo(ox, oy)
        path.lineTo(ox + r * 0.8f, oy + r * 1.3f); path.lineTo(ox - r * 0.8f, oy + r * 1.3f); path.lineTo(ox, oy); path.close()
        paint.color = 0x88E6F0FF.toInt()
        c.drawPath(path, paint)
        val fall = (time * 0.3f) % 1f
        paint.color = 0xFFFFD27A.toInt()
        c.drawCircle(ox, oy + r * (1.3f - fall * 0.6f), r * 0.35f * fall + 1f, paint)
    }

    // ------------------------------------------------------------------
    // 22. Mummy: a hunched, bandaged king with green eyes.
    // ------------------------------------------------------------------

    private fun mummy(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float) {
        val b = Boss.MUMMY
        val cy = cy0 + sin(time * 1.3f) * 3f * s
        glow(c, cx, cy, 130f * s, b.glow, 0.14f + casting * 0.25f)
        val wrap = 0xFFD8CCAA.toInt()
        val shade = 0xFF9A8A64.toInt()
        // Legs and body.
        rect.set(cx - 30f * s, cy + 30f * s, cx - 8f * s, cy + 88f * s); paint.color = shade; c.drawRoundRect(rect, 8f * s, 8f * s, paint)
        rect.set(cx + 8f * s, cy + 30f * s, cx + 30f * s, cy + 88f * s); c.drawRoundRect(rect, 8f * s, 8f * s, paint)
        rect.set(cx - 36f * s, cy - 22f * s, cx + 36f * s, cy + 50f * s)
        paint.color = wrap
        c.drawRoundRect(rect, 18f * s, 18f * s, paint)
        // Bandage stripes.
        stroke.color = shade
        stroke.strokeWidth = 2f * s
        for (i in 0 until 7) {
            val yy = cy - 16f * s + i * 10f * s
            c.drawLine(cx - 34f * s, yy + (i % 2) * 4f * s, cx + 34f * s, yy - (i % 2) * 4f * s, stroke)
        }
        // Arms reaching forward (zombie style).
        stroke.color = wrap
        stroke.strokeWidth = 14f * s
        val reach = sin(time * 1.5f) * 6f * s + casting * 14f * s
        c.drawLine(cx - 32f * s, cy - 10f * s, cx - 70f * s - reach, cy + 6f * s, stroke)
        c.drawLine(cx + 32f * s, cy - 10f * s, cx + 70f * s + reach, cy + 2f * s, stroke)
        // A loose bandage end fluttering.
        stroke.strokeWidth = 5f * s
        path.rewind()
        path.moveTo(cx + 70f * s + reach, cy + 2f * s)
        path.quadTo(cx + 90f * s, cy + 20f * s + sin(time * 5f) * 10f * s, cx + 104f * s, cy + 40f * s)
        c.drawPath(path, stroke)
        // Head with a golden headdress.
        paint.color = wrap
        c.drawCircle(cx, cy - 38f * s, 20f * s, paint)
        stroke.color = shade
        stroke.strokeWidth = 2f * s
        c.drawLine(cx - 19f * s, cy - 44f * s, cx + 19f * s, cy - 40f * s, stroke)
        c.drawLine(cx - 18f * s, cy - 30f * s, cx + 18f * s, cy - 34f * s, stroke)
        paint.color = 0xFF1A1408.toInt()
        rect.set(cx - 15f * s, cy - 42f * s, cx + 15f * s, cy - 32f * s)
        c.drawRoundRect(rect, 4f * s, 4f * s, paint)
        glow(c, cx - 6f * s, cy - 37f * s, 9f * s, b.glow, 1f)
        glow(c, cx + 6f * s, cy - 37f * s, 9f * s, b.glow, 1f)
        paint.color = 0xFFE8B040.toInt()
        rect.set(cx - 22f * s, cy - 62f * s, cx + 22f * s, cy - 52f * s)
        c.drawRoundRect(rect, 3f * s, 3f * s, paint)
        hitGlow(c, cx, cy, 140f * s, hit)
    }

    // ------------------------------------------------------------------
    // 23. Giant Scorpion: armored body, two claws and a raised stinger.
    // ------------------------------------------------------------------

    private fun scorpion(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.GIANT_SCORPION
        val cy = cy0 + 30f * s
        glow(c, cx, cy, 160f * s, b.glow, 0.12f + casting * 0.2f)
        val shell = 0xFF6A4A22.toInt()
        val shellDark = 0xFF3A2610.toInt()
        // Legs.
        stroke.color = shellDark
        stroke.strokeWidth = 6f * s
        for (i in 0 until 4) for (side in listOf(-1f, 1f)) {
            val x0 = cx + side * (20f + i * 12f) * s
            val step = sin(time * 6f + i + side) * 4f * s
            c.drawLine(x0, cy + 10f * s, x0 + side * 34f * s, cy + 24f * s + step, stroke)
            c.drawLine(x0 + side * 34f * s, cy + 24f * s + step, x0 + side * 46f * s, cy + 50f * s, stroke)
        }
        // Tail: segments arching over the back, the stinger rises while charging.
        val raise = if (pose.charging) pose.charge else 0f
        var px = cx + 10f * s
        var py = cy - 10f * s
        for (i in 0 until 6) {
            val a = -1.2f - i * 0.38f - raise * 0.2f + sin(time * 2f) * 0.05f
            val nx = px + cos(a) * 22f * s
            val ny = py + sin(a) * 22f * s
            paint.color = if (i % 2 == 0) shell else shellDark
            c.drawCircle(nx, ny, (14f - i) * s, paint)
            px = nx; py = ny
        }
        path.rewind()
        path.moveTo(px - 8f * s, py)
        path.quadTo(px - 20f * s, py + 20f * s, px - 6f * s, py + 30f * s)
        path.lineTo(px + 4f * s, py + 4f * s)
        path.close()
        paint.color = 0xFF1A1008.toInt()
        c.drawPath(path, paint)
        glow(c, px - 6f * s, py + 28f * s, (12f + raise * 10f) * s, b.glow, 0.9f)
        // Body.
        rect.set(cx - 56f * s, cy - 24f * s, cx + 56f * s, cy + 26f * s)
        paint.shader = LinearGradient(cx, cy - 24f * s, cx, cy + 26f * s, 0xFF9A7040.toInt(), shellDark, Shader.TileMode.CLAMP)
        c.drawOval(rect, paint)
        paint.shader = null
        stroke.color = shellDark
        stroke.strokeWidth = 2f * s
        for (i in -2..2) c.drawLine(cx + i * 18f * s, cy - 22f * s, cx + i * 18f * s, cy + 22f * s, stroke)
        // Claws.
        val snap = (if (casting > 0f) casting else abs(sin(time * 1.5f))) * 0.4f
        for (side in listOf(-1f, 1f)) {
            val ax = cx + side * 50f * s
            val hx = cx + side * 96f * s
            val hy = cy + 8f * s
            stroke.color = shell
            stroke.strokeWidth = 10f * s
            c.drawLine(ax, cy, hx, hy, stroke)
            paint.color = shell
            c.drawCircle(hx, hy, 15f * s, paint)
            for (k in listOf(-1f, 1f)) {
                path.rewind()
                path.moveTo(hx, hy)
                val a = side * (if (side > 0) 0f else 3.14f) + k * (0.35f + snap)
                path.lineTo(hx + cos(a) * 30f * s, hy + sin(a) * 30f * s - k * 4f * s)
                path.lineTo(hx + cos(a + k * 0.3f) * 18f * s, hy + sin(a + k * 0.3f) * 18f * s)
                path.close()
                c.drawPath(path, paint)
            }
        }
        // Eyes.
        glow(c, cx - 8f * s, cy - 14f * s, 8f * s, b.glow, 1f)
        glow(c, cx + 8f * s, cy - 14f * s, 8f * s, b.glow, 1f)
        hitGlow(c, cx, cy, 170f * s, hit)
    }

    // ------------------------------------------------------------------
    // 24. Pharaoh: a king with a striped headdress, a crook and a sun disc behind him.
    // ------------------------------------------------------------------

    private fun pharaoh(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.PHARAOH
        val y = cy + bob(time, s)
        // The sun disc.
        val sun = 0.4f + (if (pose.charging) 0.5f * pose.charge else 0.1f * sin(time * 2f))
        glow(c, cx, y - 40f * s, 150f * s, 0xFFFFB020.toInt(), sun * 0.6f)
        addStroke.strokeWidth = 4f * s
        addStroke.color = ParticleSystem.withAlpha(0xFFFFD040.toInt(), sun)
        c.drawCircle(cx, y - 40f * s, 78f * s, addStroke)
        for (i in 0 until 12) {
            val a = i * 0.5236f + time * 0.2f
            c.drawLine(cx + cos(a) * 84f * s, y - 40f * s + sin(a) * 84f * s, cx + cos(a) * 98f * s, y - 40f * s + sin(a) * 98f * s, addStroke)
        }
        WizardArt.draw(c, cx, cy, s, b.robe, b.glow, time, hit, casting)
        // Nemes headdress: gold and blue stripes covering the hat.
        path.rewind()
        path.moveTo(cx - 22f * s, y - 52f * s)
        path.quadTo(cx, y - 66f * s, cx + 22f * s, y - 52f * s)
        path.lineTo(cx + 30f * s, y - 4f * s)
        path.lineTo(cx + 16f * s, y - 4f * s)
        path.lineTo(cx + 14f * s, y - 26f * s)
        path.lineTo(cx - 14f * s, y - 26f * s)
        path.lineTo(cx - 16f * s, y - 4f * s)
        path.lineTo(cx - 30f * s, y - 4f * s)
        path.close()
        paint.color = 0xFFE8B040.toInt()
        c.drawPath(path, paint)
        c.save()
        c.clipPath(path)
        paint.color = 0xFF2A4AA8.toInt()
        for (i in 0 until 8) c.drawRect(cx - 40f * s, y - 60f * s + i * 8f * s, cx + 40f * s, y - 56f * s + i * 8f * s, paint)
        c.restore()
        // Face.
        paint.color = 0xFF2A1A0A.toInt()
        c.drawCircle(cx, y - 34f * s, 12f * s, paint)
        glow(c, cx - 5f * s, y - 35f * s, 8f * s, b.glow, 1f)
        glow(c, cx + 5f * s, y - 35f * s, 8f * s, b.glow, 1f)
        // Cobra on the brow.
        glow(c, cx, y - 56f * s, 10f * s, 0xFFFFE08A.toInt(), 0.9f)
        // Crook in the left hand.
        stroke.color = 0xFFE8B040.toInt()
        stroke.strokeWidth = 5f * s
        c.drawLine(cx - 50f * s, y + 60f * s, cx - 52f * s, y - 40f * s, stroke)
        rect.set(cx - 70f * s, y - 62f * s, cx - 34f * s, y - 26f * s)
        c.drawArc(rect, 180f, 200f, false, stroke)
    }
}
