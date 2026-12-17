package com.spellcast.duel.fx

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.spellcast.duel.game.Boss
import kotlin.math.cos
import kotlin.math.sin

/** Procedural portraits of chapter 5: the Gates of Chaos. */
object ChaosBossArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val add = FxAssets.additive()
    private val path = Path()
    private val rect = RectF()

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) = WizardArt.glowSprite(c, x, y, r, color, a)
    private fun bob(time: Float, s: Float) = sin(time * 2.1f) * 4f * s
    private fun hitGlow(c: Canvas, x: Float, y: Float, r: Float, hit: Float) { if (hit > 0f) glow(c, x, y, r, 0xFFFFFFFF.toInt(), hit * 0.8f) }

    const val FIRE_TWIN_ROBE = 0xFF8A1A10.toInt()
    const val FIRE_TWIN_GLOW = 0xFFFF8A2A.toInt()
    const val ICE_TWIN_ROBE = 0xFF1A3A7A.toInt()
    const val ICE_TWIN_GLOW = 0xFF9FF4FF.toInt()

    fun draw(c: Canvas, boss: Boss, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose): Boolean {
        when (boss) {
            Boss.LAVA_DEMON -> lavaDemon(c, cx, cy, s, time, hit, casting)
            Boss.TWINS -> {
                // Both twins side by side (portraits and the intro); in the fight each is drawn alone.
                twin(c, cx - 52f * s, cy + 6f * s, s * 0.78f, time, hit, casting, fire = true)
                twin(c, cx + 52f * s, cy + 6f * s, s * 0.78f, time + 1.3f, hit, casting, fire = false)
            }
            Boss.SPELL_MIMIC -> mimic(c, cx, cy, s, time, hit, casting)
            Boss.BLIND_PROPHET -> prophet(c, cx, cy, s, time, hit, casting)
            Boss.DEATH_KNIGHT -> deathKnight(c, cx, cy, s, time, hit, casting, pose)
            Boss.CHAOS_GOD -> chaosGod(c, cx, cy, s, time, hit, casting, pose)
            else -> return false
        }
        return true
    }

    // ------------------------------------------------------------------
    // 25. Lava Demon: a hulking body of black rock with molten cracks and horns.
    // ------------------------------------------------------------------

    private fun lavaDemon(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float) {
        val b = Boss.LAVA_DEMON
        val cy = cy0 + bob(time, s) * 0.5f
        val pulse = 0.75f + 0.25f * sin(time * 3f)
        glow(c, cx, cy + 20f * s, 190f * s, b.glow, 0.25f + casting * 0.25f)
        // Magma pool.
        paint.color = 0xFFB8300A.toInt()
        rect.set(cx - 90f * s, cy + 70f * s, cx + 90f * s, cy + 92f * s)
        c.drawOval(rect, paint)
        glow(c, cx, cy + 80f * s, 110f * s, 0xFFFFA030.toInt(), 0.5f * pulse)
        // Arms (big rock fists).
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 34f * s, cy - 20f * s)
            path.quadTo(cx + side * 78f * s, cy - 6f * s, cx + side * 72f * s, cy + 40f * s)
            path.lineTo(cx + side * 52f * s, cy + 44f * s)
            path.quadTo(cx + side * 50f * s, cy + 8f * s, cx + side * 26f * s, cy + 4f * s)
            path.close()
            paint.color = 0xFF2A1410.toInt()
            c.drawPath(path, paint)
            paint.color = 0xFF1A0C08.toInt()
            c.drawCircle(cx + side * 64f * s, cy + 48f * s, 17f * s, paint)
            glow(c, cx + side * 64f * s, cy + 48f * s, 30f * s, b.glow, 0.5f * pulse + casting * 0.4f)
        }
        // Body.
        path.rewind()
        path.moveTo(cx - 40f * s, cy - 30f * s)
        path.quadTo(cx, cy - 46f * s, cx + 40f * s, cy - 30f * s)
        path.quadTo(cx + 52f * s, cy + 30f * s, cx + 36f * s, cy + 78f * s)
        path.lineTo(cx - 36f * s, cy + 78f * s)
        path.quadTo(cx - 52f * s, cy + 30f * s, cx - 40f * s, cy - 30f * s)
        path.close()
        paint.shader = LinearGradient(cx, cy - 40f * s, cx, cy + 80f * s, 0xFF3A1A12.toInt(), 0xFF120604.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Molten cracks.
        addStroke.strokeWidth = 3f * s
        addStroke.color = ParticleSystem.withAlpha(0xFFFF8A20.toInt(), 0.9f * pulse)
        val cracks = arrayOf(
            floatArrayOf(-20f, -20f, -8f, 4f, -18f, 30f, -6f, 60f),
            floatArrayOf(18f, -18f, 10f, 10f, 24f, 34f, 14f, 66f),
            floatArrayOf(-2f, 20f, 6f, 44f),
        )
        for (cr in cracks) {
            path.rewind()
            path.moveTo(cx + cr[0] * s, cy + cr[1] * s)
            var i = 2
            while (i < cr.size) { path.lineTo(cx + cr[i] * s, cy + cr[i + 1] * s); i += 2 }
            c.drawPath(path, addStroke)
        }
        glow(c, cx, cy + 14f * s, 60f * s, 0xFFFF6A10.toInt(), 0.5f * pulse)
        // Head with horns.
        paint.color = 0xFF2A1410.toInt()
        c.drawCircle(cx, cy - 46f * s, 22f * s, paint)
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 14f * s, cy - 60f * s)
            path.quadTo(cx + side * 40f * s, cy - 76f * s, cx + side * 36f * s, cy - 104f * s)
            path.quadTo(cx + side * 30f * s, cy - 80f * s, cx + side * 6f * s, cy - 64f * s)
            path.close()
            paint.color = 0xFF1A0C08.toInt()
            c.drawPath(path, paint)
            glow(c, cx + side * 36f * s, cy - 102f * s, 14f * s, b.glow, 0.7f)
        }
        // Burning eyes and mouth.
        glow(c, cx - 8f * s, cy - 50f * s, 12f * s, 0xFFFFE070.toInt(), 1f)
        glow(c, cx + 8f * s, cy - 50f * s, 12f * s, 0xFFFFE070.toInt(), 1f)
        addStroke.strokeWidth = 2.5f * s
        addStroke.color = ParticleSystem.withAlpha(0xFFFFA030.toInt(), 0.9f)
        rect.set(cx - 10f * s, cy - 44f * s, cx + 10f * s, cy - 32f * s)
        c.drawArc(rect, 20f, 140f, false, addStroke)
        // Flames on the head.
        for (i in -2..2) {
            val fh = (18f + 8f * sin(time * 9f + i * 1.7f)) * s
            path.rewind()
            path.moveTo(cx + i * 7f * s - 5f * s, cy - 62f * s)
            path.quadTo(cx + i * 7f * s, cy - 62f * s - fh * 1.4f, cx + i * 7f * s + 5f * s, cy - 62f * s)
            path.close()
            add.color = ParticleSystem.withAlpha(if (i % 2 == 0) 0xFFFF8A20.toInt() else 0xFFFFD040.toInt(), 0.9f)
            c.drawPath(path, add)
        }
        hitGlow(c, cx, cy, 120f * s, hit)
    }

    // ------------------------------------------------------------------
    // 26. The Twins: a fire twin with flaming hair and a frost twin with an ice crown.
    // ------------------------------------------------------------------

    fun twin(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float, fire: Boolean) {
        val robe = if (fire) FIRE_TWIN_ROBE else ICE_TWIN_ROBE
        val g = if (fire) FIRE_TWIN_GLOW else ICE_TWIN_GLOW
        WizardArt.draw(c, cx, cy0, s, robe, g, time, hit, casting)
        val cy = cy0 + bob(time, s)
        if (fire) {
            // Flames rising from the hat.
            for (i in -2..2) {
                val fh = (16f + 7f * sin(time * 10f + i * 1.3f)) * s
                val bx = cx + i * 8f * s
                path.rewind()
                path.moveTo(bx - 6f * s, cy - 40f * s)
                path.quadTo(bx + 2f * s, cy - 44f * s - fh * 1.6f, bx + 6f * s, cy - 40f * s)
                path.close()
                add.color = ParticleSystem.withAlpha(if (i % 2 == 0) 0xFFFF6A10.toInt() else 0xFFFFC040.toInt(), 0.8f)
                c.drawPath(path, add)
            }
            glow(c, cx + 50f * s, cy + 10f * s, 34f * s, 0xFFFF6A10.toInt(), 0.7f + casting * 0.3f)
        } else {
            // Ice crown over the brim.
            paint.color = 0xEEDFFBFF.toInt()
            for (i in -2..2) {
                val h = (14f - kotlin.math.abs(i) * 3f) * s
                path.rewind()
                path.moveTo(cx + i * 9f * s - 5f * s, cy - 40f * s)
                path.lineTo(cx + i * 9f * s, cy - 40f * s - h)
                path.lineTo(cx + i * 9f * s + 5f * s, cy - 40f * s)
                path.close()
                c.drawPath(path, paint)
            }
            glow(c, cx, cy - 46f * s, 30f * s, 0xFF9FF4FF.toInt(), 0.5f)
            glow(c, cx + 50f * s, cy + 10f * s, 34f * s, 0xFF9FF4FF.toInt(), 0.7f + casting * 0.3f)
        }
    }

    // ------------------------------------------------------------------
    // 27. Mimic: a hooded figure with a blank white mask that shifts colors, masks orbiting it.
    // ------------------------------------------------------------------

    private fun mimic(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float) {
        val b = Boss.SPELL_MIMIC
        val shift = ParticleSystem.lerpColor(0xFFFF7A1A.toInt(), 0xFF8FD8FF.toInt(), 0.5f + 0.5f * sin(time * 1.7f))
        WizardArt.draw(c, cx, cy0, s, b.robe, shift, time, hit, casting)
        val cy = cy0 + bob(time, s)
        // The blank mask over the face.
        paint.color = 0xFFF2F0F8.toInt()
        rect.set(cx - 13f * s, cy - 42f * s, cx + 13f * s, cy - 12f * s)
        c.drawOval(rect, paint)
        paint.color = 0xFF14121C.toInt()
        rect.set(cx - 9f * s, cy - 32f * s, cx - 3f * s, cy - 27f * s)
        c.drawOval(rect, paint)
        rect.set(cx + 3f * s, cy - 32f * s, cx + 9f * s, cy - 27f * s)
        c.drawOval(rect, paint)
        glow(c, cx - 6f * s, cy - 29.5f * s, 8f * s, shift, 0.9f)
        glow(c, cx + 6f * s, cy - 29.5f * s, 8f * s, shift, 0.9f)
        stroke.strokeWidth = 1.5f * s
        stroke.color = 0xFF14121C.toInt()
        rect.set(cx - 6f * s, cy - 24f * s, cx + 6f * s, cy - 16f * s)
        c.drawArc(rect, 200f, 140f, false, stroke)
        // Three small masks orbiting: comedy, tragedy, blank.
        for (i in 0 until 3) {
            val a = time * 1.1f + i * 2.094f
            val mx = cx + cos(a) * 74f * s
            val my = cy - 6f * s + sin(a) * 26f * s
            val front = sin(a) > 0f
            val r = (if (front) 11f else 8f) * s
            glow(c, mx, my, r * 3f, shift, 0.35f)
            paint.color = if (front) 0xFFE8E6F0.toInt() else 0xFF8A889A.toInt()
            rect.set(mx - r, my - r * 1.2f, mx + r, my + r * 1.1f)
            c.drawOval(rect, paint)
            paint.color = 0xFF14121C.toInt()
            c.drawCircle(mx - r * 0.38f, my - r * 0.25f, r * 0.18f, paint)
            c.drawCircle(mx + r * 0.38f, my - r * 0.25f, r * 0.18f, paint)
            stroke.strokeWidth = 1.2f * s
            rect.set(mx - r * 0.45f, my + r * 0.05f, mx + r * 0.45f, my + r * 0.6f)
            c.drawArc(rect, if (i == 1) 200f else 20f, 140f, false, stroke)
        }
    }

    // ------------------------------------------------------------------
    // 28. Blind Prophet: an old seer in pale robes with a blindfold and a burning third eye.
    // ------------------------------------------------------------------

    private fun prophet(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float) {
        val b = Boss.BLIND_PROPHET
        val cy = cy0 + bob(time, s)
        // Floating runes in a ring behind him.
        addStroke.strokeWidth = 2f * s
        addStroke.color = ParticleSystem.withAlpha(b.glow, 0.45f)
        c.drawCircle(cx, cy - 20f * s, 86f * s, addStroke)
        for (i in 0 until 8) {
            val a = time * 0.4f + i * 0.785f
            val rx = cx + cos(a) * 86f * s
            val ry = cy - 20f * s + sin(a) * 86f * s
            glow(c, rx, ry, 12f * s, b.glow, 0.8f)
        }
        // Robe (no hat): a hooded seer.
        path.rewind()
        path.moveTo(cx - 22f * s, cy - 20f * s)
        path.lineTo(cx + 22f * s, cy - 20f * s)
        path.quadTo(cx + 38f * s, cy + 30f * s, cx + 46f * s, cy + 78f * s)
        path.quadTo(cx, cy + 86f * s, cx - 46f * s, cy + 78f * s)
        path.quadTo(cx - 38f * s, cy + 30f * s, cx - 22f * s, cy - 20f * s)
        path.close()
        paint.shader = LinearGradient(cx, cy - 20f * s, cx, cy + 80f * s, 0xFFF0E8D0.toInt(), 0xFF8A826A.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Hood and face.
        paint.color = 0xFFC8C0A8.toInt()
        c.drawCircle(cx, cy - 34f * s, 24f * s, paint)
        paint.color = 0xFF6A5A48.toInt()
        c.drawCircle(cx, cy - 30f * s, 16f * s, paint)
        // Long white beard.
        paint.color = 0xFFF4F4F4.toInt()
        path.rewind()
        path.moveTo(cx - 12f * s, cy - 24f * s)
        path.quadTo(cx, cy - 18f * s, cx + 12f * s, cy - 24f * s)
        path.quadTo(cx + 8f * s, cy + 10f * s, cx, cy + 22f * s)
        path.quadTo(cx - 8f * s, cy + 10f * s, cx - 12f * s, cy - 24f * s)
        path.close()
        c.drawPath(path, paint)
        // Blindfold.
        paint.color = 0xFF2A2A3A.toInt()
        c.drawRect(cx - 17f * s, cy - 36f * s, cx + 17f * s, cy - 29f * s, paint)
        // Third eye.
        val open = 0.6f + 0.4f * sin(time * 1.5f) + casting * 0.4f
        glow(c, cx, cy - 48f * s, 34f * s, b.glow, 0.6f * open)
        paint.color = 0xFFFFFFFF.toInt()
        rect.set(cx - 9f * s, cy - 48f * s - 4f * s * open, cx + 9f * s, cy - 48f * s + 4f * s * open)
        c.drawOval(rect, paint)
        paint.color = b.glow
        c.drawCircle(cx, cy - 48f * s, 3f * s * open, paint)
        // Staff with an eye-orb.
        stroke.color = 0xFF6A5030.toInt()
        stroke.strokeWidth = 4f * s
        c.drawLine(cx + 46f * s, cy + 80f * s, cx + 52f * s, cy - 60f * s, stroke)
        glow(c, cx + 52f * s, cy - 68f * s, 36f * s, b.glow, 0.7f + casting * 0.3f)
        paint.color = 0xFFEFFFFF.toInt()
        c.drawCircle(cx + 52f * s, cy - 68f * s, 9f * s, paint)
        paint.color = 0xFF1A3A4A.toInt()
        c.drawCircle(cx + 52f * s + sin(time) * 2f * s, cy - 68f * s, 4f * s, paint)
        hitGlow(c, cx, cy, 110f * s, hit)
    }

    // ------------------------------------------------------------------
    // 29. Death Knight: black plate armor, a horned helm with green eyes, a cape and a scythe.
    // ------------------------------------------------------------------

    private fun deathKnight(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.DEATH_KNIGHT
        val cy = cy0 + bob(time, s) * 0.5f
        glow(c, cx, cy, 150f * s, b.glow, 0.14f + casting * 0.25f)
        // Tattered cape.
        path.rewind()
        path.moveTo(cx - 30f * s, cy - 30f * s)
        path.lineTo(cx + 30f * s, cy - 30f * s)
        path.lineTo(cx + 56f * s, cy + 84f * s)
        for (i in 0..6) {
            val x = cx + 56f * s - i * 18.6f * s
            val y = cy + 84f * s + (if (i % 2 == 0) 0f else 12f * s) + sin(time * 3f + i) * 3f * s
            path.lineTo(x, y)
        }
        path.close()
        paint.color = 0xFF14080E.toInt()
        c.drawPath(path, paint)
        // Armored body.
        path.rewind()
        path.moveTo(cx - 28f * s, cy - 26f * s)
        path.lineTo(cx + 28f * s, cy - 26f * s)
        path.lineTo(cx + 34f * s, cy + 30f * s)
        path.lineTo(cx + 24f * s, cy + 76f * s)
        path.lineTo(cx - 24f * s, cy + 76f * s)
        path.lineTo(cx - 34f * s, cy + 30f * s)
        path.close()
        paint.shader = LinearGradient(cx, cy - 26f * s, cx, cy + 76f * s, 0xFF4A4A56.toInt(), 0xFF101016.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        stroke.strokeWidth = 1.5f * s
        stroke.color = 0xFF6A6A7A.toInt()
        c.drawLine(cx, cy - 22f * s, cx, cy + 70f * s, stroke)
        c.drawLine(cx - 30f * s, cy + 22f * s, cx + 30f * s, cy + 22f * s, stroke)
        // A green rune on the chest.
        glow(c, cx, cy + 4f * s, 30f * s, b.glow, 0.6f + 0.2f * sin(time * 4f))
        // Pauldrons.
        for (side in listOf(-1f, 1f)) {
            paint.color = 0xFF2A2A34.toInt()
            rect.set(cx + side * 22f * s - 18f * s, cy - 36f * s, cx + side * 22f * s + 18f * s, cy - 14f * s)
            c.drawOval(rect, paint)
            paint.color = 0xFF8A8A9A.toInt()
            path.rewind()
            path.moveTo(cx + side * 30f * s, cy - 34f * s)
            path.lineTo(cx + side * 44f * s, cy - 52f * s)
            path.lineTo(cx + side * 38f * s, cy - 30f * s)
            path.close()
            c.drawPath(path, paint)
        }
        // Helm with horns and a T visor.
        paint.color = 0xFF22222A.toInt()
        rect.set(cx - 16f * s, cy - 66f * s, cx + 16f * s, cy - 28f * s)
        c.drawRoundRect(rect, 10f * s, 10f * s, paint)
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 12f * s, cy - 58f * s)
            path.quadTo(cx + side * 34f * s, cy - 66f * s, cx + side * 32f * s, cy - 92f * s)
            path.quadTo(cx + side * 24f * s, cy - 70f * s, cx + side * 10f * s, cy - 50f * s)
            path.close()
            paint.color = 0xFFB8B0A0.toInt()
            c.drawPath(path, paint)
        }
        paint.color = 0xFF050506.toInt()
        c.drawRect(cx - 12f * s, cy - 52f * s, cx + 12f * s, cy - 47f * s, paint)
        c.drawRect(cx - 2.5f * s, cy - 52f * s, cx + 2.5f * s, cy - 34f * s, paint)
        glow(c, cx - 6f * s, cy - 49.5f * s, 10f * s, b.glow, 1f)
        glow(c, cx + 6f * s, cy - 49.5f * s, 10f * s, b.glow, 1f)
        // Scythe (raised while charging).
        val raise = if (pose.charging) pose.charge else 0f
        val ang = -1.2f - raise * 0.8f
        val hx = cx + 46f * s
        val hy = cy + 40f * s
        val tx = hx + cos(ang) * 150f * s
        val ty = hy + sin(ang) * 150f * s
        stroke.color = 0xFF2A1A14.toInt()
        stroke.strokeWidth = 5f * s
        c.drawLine(hx, hy, tx, ty, stroke)
        path.rewind()
        path.moveTo(tx, ty)
        path.quadTo(tx - 50f * s, ty - 18f * s, tx - 82f * s, ty + 26f * s)
        path.quadTo(tx - 44f * s, ty + 2f * s, tx, ty + 10f * s)
        path.close()
        paint.color = 0xFFCED4DC.toInt()
        c.drawPath(path, paint)
        addStroke.strokeWidth = 2f * s
        addStroke.color = ParticleSystem.withAlpha(b.glow, 0.6f + raise * 0.4f)
        c.drawPath(path, addStroke)
        hitGlow(c, cx, cy, 120f * s, hit)
    }

    // ------------------------------------------------------------------
    // 30. God of Chaos: a towering cosmic figure with dragon wings, a shadow crown, a sun halo,
    //     tentacles below and one great eye. Rises with [BossPose.altitude].
    // ------------------------------------------------------------------

    private fun chaosGod(c: Canvas, cx: Float, cy1: Float, s0: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.CHAOS_GOD
        // Huge, but he must fit under the HP bar even in flight.
        val s = s0 * 0.8f
        val cy = cy1 + 14f * s + bob(time, s) - pose.altitude * 30f * s
        val pulse = 0.7f + 0.3f * sin(time * 2.5f)
        // Sun halo.
        glow(c, cx, cy - 30f * s, 230f * s, 0xFFFFC83A.toInt(), 0.12f + casting * 0.15f)
        addStroke.strokeWidth = 3f * s
        addStroke.color = ParticleSystem.withAlpha(0xFFFFD040.toInt(), 0.5f)
        c.drawCircle(cx, cy - 30f * s, 92f * s, addStroke)
        for (i in 0 until 16) {
            val a = time * 0.3f + i * 0.3927f
            val r0 = 96f * s
            val r1 = (if (i % 2 == 0) 116f else 106f) * s
            c.drawLine(cx + cos(a) * r0, cy - 30f * s + sin(a) * r0, cx + cos(a) * r1, cy - 30f * s + sin(a) * r1, addStroke)
        }
        // Dragon wings.
        val flap = sin(time * (if (pose.altitude > 0.3f) 6f else 2f)) * 14f * s
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 24f * s, cy - 20f * s)
            path.lineTo(cx + side * 150f * s, cy - 90f * s - flap)
            path.lineTo(cx + side * 132f * s, cy - 40f * s - flap * 0.5f)
            path.lineTo(cx + side * 160f * s, cy - 10f * s)
            path.lineTo(cx + side * 120f * s, cy + 6f * s)
            path.lineTo(cx + side * 130f * s, cy + 40f * s)
            path.lineTo(cx + side * 34f * s, cy + 20f * s)
            path.close()
            paint.color = 0xFF3A0A14.toInt()
            c.drawPath(path, paint)
            addStroke.strokeWidth = 2f * s
            addStroke.color = ParticleSystem.withAlpha(0xFFFF3D1F.toInt(), 0.55f)
            c.drawPath(path, addStroke)
        }
        // Tentacles curling below.
        for (i in 0 until 4) {
            val side = if (i % 2 == 0) -1f else 1f
            val off = (if (i < 2) 18f else 36f) * s
            val sx = cx + side * off
            val sy = cy + 70f * s
            stroke.strokeWidth = (10f - i) * s
            stroke.color = 0xFF14404A.toInt()
            path.rewind()
            path.moveTo(sx, sy)
            path.quadTo(sx + side * 30f * s + sin(time * 2f + i) * 14f * s, sy + 34f * s, sx + side * (50f + i * 10f) * s, sy + (20f + sin(time * 2.4f + i) * 12f) * s)
            c.drawPath(path, stroke)
        }
        // Body: a dark robe swirling with nebula colors.
        path.rewind()
        path.moveTo(cx - 30f * s, cy - 30f * s)
        path.lineTo(cx + 30f * s, cy - 30f * s)
        path.quadTo(cx + 48f * s, cy + 30f * s, cx + 40f * s, cy + 80f * s)
        path.quadTo(cx, cy + 90f * s, cx - 40f * s, cy + 80f * s)
        path.quadTo(cx - 48f * s, cy + 30f * s, cx - 30f * s, cy - 30f * s)
        path.close()
        paint.shader = LinearGradient(cx, cy - 30f * s, cx, cy + 86f * s, 0xFF4A0A2A.toInt(), 0xFF0A0214.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Swirling stars in the robe.
        for (i in 0 until 7) {
            val a = time * 0.8f + i * 0.9f
            glow(c, cx + cos(a) * 22f * s, cy + 30f * s + sin(a * 1.3f) * 30f * s, 9f * s,
                if (i % 3 == 0) 0xFF8FD8FF.toInt() else if (i % 3 == 1) 0xFFB46CFF.toInt() else 0xFFFFD040.toInt(), 0.8f)
        }
        // Head with a shadow crown.
        paint.color = 0xFF0A0410.toInt()
        c.drawCircle(cx, cy - 42f * s, 22f * s, paint)
        paint.color = 0xFF2A0A3A.toInt()
        for (i in -3..3) {
            val h = (26f - kotlin.math.abs(i) * 5f + sin(time * 3f + i) * 2f) * s
            path.rewind()
            path.moveTo(cx + i * 7f * s - 4f * s, cy - 58f * s)
            path.lineTo(cx + i * 7f * s, cy - 58f * s - h)
            path.lineTo(cx + i * 7f * s + 4f * s, cy - 58f * s)
            path.close()
            c.drawPath(path, paint)
            glow(c, cx + i * 7f * s, cy - 58f * s - h, 7f * s, 0xFFB46CFF.toInt(), 0.7f)
        }
        // The great eye.
        val open = 0.7f + 0.3f * pulse + casting * 0.3f
        glow(c, cx, cy - 42f * s, 50f * s, b.glow, 0.7f * open)
        paint.color = 0xFFFFE6F0.toInt()
        rect.set(cx - 14f * s, cy - 42f * s - 8f * s * open, cx + 14f * s, cy - 42f * s + 8f * s * open)
        c.drawOval(rect, paint)
        paint.color = b.glow
        c.drawCircle(cx + sin(time * 0.7f) * 4f * s, cy - 42f * s, 6f * s * open, paint)
        paint.color = 0xFF0A0004.toInt()
        c.drawCircle(cx + sin(time * 0.7f) * 4f * s, cy - 42f * s, 2.5f * s * open, paint)
        // Orbs of the four powers in his hands.
        val orbs = intArrayOf(0xFFFF5A1F.toInt(), 0xFFB46CFF.toInt(), 0xFF4FD8E8.toInt(), 0xFFFFD040.toInt())
        for ((i, col) in orbs.withIndex()) {
            val a = time * 1.4f + i * 1.571f
            val ox = cx + cos(a) * 64f * s
            val oy = cy + 24f * s + sin(a) * 16f * s
            glow(c, ox, oy, 26f * s, col, 0.8f)
            paint.color = WizardArt.lighten(col, 0.4f)
            c.drawCircle(ox, oy, 5f * s, paint)
        }
        hitGlow(c, cx, cy, 140f * s, hit)
    }
}
