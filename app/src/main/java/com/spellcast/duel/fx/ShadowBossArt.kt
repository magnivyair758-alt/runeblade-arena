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

/** Procedural portraits of chapter 2: the Shadow Kingdom. */
object ShadowBossArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val add = FxAssets.additive()
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private val rect = RectF()

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) = WizardArt.glowSprite(c, x, y, r, color, a)
    private fun bob(time: Float, s: Float) = sin(time * 2.1f) * 4f * s

    fun draw(c: Canvas, boss: Boss, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose): Boolean {
        when (boss) {
            Boss.SHADOW_THIEF -> thief(c, cx, cy, s, time, hit, casting)
            Boss.PUPPETEER -> puppeteer(c, cx, cy, s, time, hit, casting, pose)
            Boss.ILLUSIONIST -> illusionist(c, cx, cy, s, time, hit, casting)
            Boss.VAMPIRE -> vampire(c, cx, cy, s, time, hit, casting, pose)
            Boss.BAT_KING -> batKing(c, cx, cy, s, time, hit, casting, pose)
            Boss.SHADOW_LORD -> shadowLord(c, cx, cy, s, time, hit, casting, pose)
            else -> return false
        }
        return true
    }

    // ------------------------------------------------------------------
    // 7. Shadow Thief: a masked wizard with spinning daggers in purple smoke.
    // ------------------------------------------------------------------

    private fun thief(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float) {
        val b = Boss.SHADOW_THIEF
        // Smoke wisps behind.
        for (i in 0 until 5) {
            val a = time * 0.9f + i * 1.25f
            glow(c, cx + cos(a) * 55f * s, cy + 40f * s + sin(a * 1.3f) * 20f * s, 40f * s, 0xFF4A2A6A.toInt(), 0.35f)
        }
        WizardArt.draw(c, cx, cy, s, b.robe, b.glow, time, hit, casting)
        val y = cy + bob(time, s)
        // A scarf over the lower face.
        path.rewind()
        path.moveTo(cx - 17f * s, y - 22f * s)
        path.quadTo(cx, y - 16f * s, cx + 17f * s, y - 22f * s)
        path.lineTo(cx + 15f * s, y - 10f * s)
        path.quadTo(cx, y - 4f * s, cx - 15f * s, y - 10f * s)
        path.close()
        paint.color = 0xFF3A2456.toInt()
        c.drawPath(path, paint)
        // The scarf's tail flutters.
        path.rewind()
        path.moveTo(cx - 14f * s, y - 14f * s)
        path.quadTo(cx - 40f * s, y - 10f * s + sin(time * 6f) * 6f * s, cx - 58f * s, y - 2f * s + sin(time * 5f) * 10f * s)
        stroke.strokeWidth = 6f * s
        stroke.color = 0xFF3A2456.toInt()
        c.drawPath(path, stroke)
        // A dark mask band across the eyes.
        paint.color = 0xFF120A1C.toInt()
        rect.set(cx - 18f * s, y - 31f * s, cx + 18f * s, y - 22f * s)
        c.drawRoundRect(rect, 4f * s, 4f * s, paint)
        glow(c, cx - 6f * s, y - 26.5f * s, 8f * s, b.glow, 0.95f)
        glow(c, cx + 6f * s, y - 26.5f * s, 8f * s, b.glow, 0.95f)
        // Two daggers orbiting him.
        for (i in 0 until 2) {
            val a = time * 2.6f + i * 3.14f
            val dx = cx + cos(a) * 62f * s
            val dy = y + 12f * s + sin(a) * 22f * s
            c.save()
            c.rotate(a * 57.3f + 90f, dx, dy)
            path.rewind()
            path.moveTo(dx, dy - 16f * s)
            path.lineTo(dx + 4f * s, dy + 3f * s)
            path.lineTo(dx - 4f * s, dy + 3f * s)
            path.close()
            paint.color = 0xFFE6E0F0.toInt()
            c.drawPath(path, paint)
            paint.color = 0xFF3A2050.toInt()
            c.drawRect(dx - 6f * s, dy + 3f * s, dx + 6f * s, dy + 5.5f * s, paint)
            c.restore()
            glow(c, dx, dy, 14f * s, b.glow, 0.5f)
        }
    }

    // ------------------------------------------------------------------
    // 8. Puppeteer: a wizard holding a control bar with a dangling puppet.
    // ------------------------------------------------------------------

    private fun puppeteer(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.PUPPETEER
        WizardArt.draw(c, cx, cy, s, b.robe, b.glow, time, hit, casting)
        val y = cy + bob(time, s)
        // A curled moustache.
        stroke.strokeWidth = 2.5f * s
        stroke.color = 0xFF1A0A14.toInt()
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx, y - 18f * s)
            path.quadTo(cx + side * 10f * s, y - 20f * s, cx + side * 16f * s, y - 14f * s)
            path.quadTo(cx + side * 19f * s, y - 10f * s, cx + side * 15f * s, y - 9f * s)
            c.drawPath(path, stroke)
        }
        // The control bar, swinging, above his left hand.
        val swing = sin(time * 1.7f) * 0.25f + (if (pose.charging) pose.charge * 0.3f * sin(time * 12f) else 0f)
        val hx = cx - 70f * s
        val hy = y - 58f * s
        c.save()
        c.rotate(swing * 57.3f, hx, hy)
        paint.color = 0xFF8A5A2A.toInt()
        c.drawRect(hx - 30f * s, hy - 3f * s, hx + 30f * s, hy + 3f * s, paint)
        c.drawRect(hx - 3f * s, hy - 18f * s, hx + 3f * s, hy + 18f * s, paint)
        c.restore()
        // The marionette below.
        val px = hx + sin(time * 1.7f + 0.6f) * 14f * s
        val py = hy + 92f * s
        addStroke.strokeWidth = 1.2f * s
        addStroke.color = ParticleSystem.withAlpha(b.glow, 0.8f)
        for (k in -1..1) c.drawLine(hx + k * 26f * s * cos(swing), hy + k * 26f * s * sin(swing), px + k * 9f * s, py - 28f * s, addStroke)
        WizardArt.draw(c, px, py, s * 0.3f, 0xFF3A6A8A.toInt(), 0xFFFFFFFF.toInt(), time * 1.6f, 0f, 0f)
        // A sleeve reaching up to the bar.
        stroke.strokeWidth = 9f * s
        stroke.color = WizardArt.darken(b.robe, 0.15f)
        c.drawLine(cx - 16f * s, y - 10f * s, hx + 4f * s, hy + 8f * s, stroke)
    }

    // ------------------------------------------------------------------
    // 9. Illusionist: a starry cape and a golden masquerade mask.
    // ------------------------------------------------------------------

    private fun illusionist(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float) {
        val b = Boss.ILLUSIONIST
        val y = cy + bob(time, s)
        // Starry cape behind.
        path.rewind()
        path.moveTo(cx - 18f * s, y - 16f * s)
        path.quadTo(cx - 70f * s, y + 20f * s, cx - 62f * s + sin(time * 1.4f) * 6f * s, y + 80f * s)
        path.lineTo(cx + 62f * s + sin(time * 1.2f) * 6f * s, y + 80f * s)
        path.quadTo(cx + 70f * s, y + 20f * s, cx + 18f * s, y - 16f * s)
        path.close()
        paint.shader = LinearGradient(cx, y - 16f * s, cx, y + 80f * s, 0xFF2A1A5A.toInt(), 0xFF0A0624.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        for (i in 0 until 9) {
            val sx = cx + ((i * 37) % 100 - 50) * 1.1f * s
            val sy = y + ((i * 53) % 80) * s
            val tw = 0.5f + 0.5f * sin(time * 3f + i)
            glow(c, sx, sy, 6f * s, 0xFFFFE08A.toInt(), 0.4f + 0.5f * tw)
        }
        WizardArt.draw(c, cx, cy, s, b.robe, b.glow, time, hit, casting)
        // Masquerade mask.
        path.rewind()
        path.moveTo(cx - 20f * s, y - 30f * s)
        path.quadTo(cx - 10f * s, y - 36f * s, cx, y - 28f * s)
        path.quadTo(cx + 10f * s, y - 36f * s, cx + 20f * s, y - 30f * s)
        path.quadTo(cx + 16f * s, y - 19f * s, cx + 6f * s, y - 21f * s)
        path.quadTo(cx, y - 25f * s, cx - 6f * s, y - 21f * s)
        path.quadTo(cx - 16f * s, y - 19f * s, cx - 20f * s, y - 30f * s)
        path.close()
        paint.color = 0xFFE8B83A.toInt()
        c.drawPath(path, paint)
        stroke.strokeWidth = 1f * s
        stroke.color = 0xFFFFF0B0.toInt()
        c.drawPath(path, stroke)
        glow(c, cx - 9f * s, y - 27f * s, 7f * s, 0xFFB46CFF.toInt(), 1f)
        glow(c, cx + 9f * s, y - 27f * s, 7f * s, 0xFFB46CFF.toInt(), 1f)
        // Playing-card sparkles circling.
        for (i in 0 until 4) {
            val a = time * 1.3f + i * 1.57f
            val x = cx + cos(a) * 70f * s
            val yy = y + 10f * s + sin(a) * 26f * s
            c.save()
            c.rotate(a * 40f, x, yy)
            paint.color = 0xFFF4EEE0.toInt()
            rect.set(x - 6f * s, yy - 9f * s, x + 6f * s, yy + 9f * s)
            c.drawRoundRect(rect, 2f * s, 2f * s, paint)
            paint.color = if (i % 2 == 0) 0xFFD02040.toInt() else 0xFF201A30.toInt()
            c.drawCircle(x, yy, 3f * s, paint)
            c.restore()
        }
    }

    // ------------------------------------------------------------------
    // 10. Vampire: a pale lord in a high-collared cape.
    // ------------------------------------------------------------------

    private fun vampire(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.VAMPIRE
        val y = cy + bob(time, s)
        val spread = 0.2f + (if (pose.charging) pose.charge * 0.8f else 0f) + casting * 0.2f
        glow(c, cx, y, 130f * s, 0xFFE0203A.toInt(), 0.16f + spread * 0.2f)
        // Cape: spreads like wings while he charges a bite.
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 14f * s, y - 30f * s)
            path.quadTo(cx + side * (60f + spread * 50f) * s, y - (20f + spread * 30f) * s, cx + side * (70f + spread * 40f) * s, y + 80f * s)
            for (k in 0 until 3) {
                val x0 = cx + side * (70f + spread * 40f - (k + 1) * (60f + spread * 40f) / 3f) * s
                path.quadTo(x0 + side * 12f * s, y + 66f * s, x0, y + 82f * s)
            }
            path.lineTo(cx, y - 10f * s)
            path.close()
            paint.shader = LinearGradient(cx, y - 30f * s, cx + side * 80f * s, y + 80f * s, 0xFF1A0408.toInt(), 0xFF0A0204.toInt(), Shader.TileMode.CLAMP)
            c.drawPath(path, paint)
            paint.shader = null
            // Red lining.
            addStroke.strokeWidth = 2f * s
            addStroke.color = 0x99E0203A.toInt()
            c.drawPath(path, addStroke)
        }
        // Body.
        path.rewind()
        path.moveTo(cx - 16f * s, y - 14f * s)
        path.lineTo(cx + 16f * s, y - 14f * s)
        path.lineTo(cx + 26f * s, y + 78f * s)
        path.lineTo(cx - 26f * s, y + 78f * s)
        path.close()
        paint.color = 0xFF14080C.toInt()
        c.drawPath(path, paint)
        // White shirt and a red gem.
        path.rewind()
        path.moveTo(cx - 7f * s, y - 12f * s)
        path.lineTo(cx + 7f * s, y - 12f * s)
        path.lineTo(cx, y + 18f * s)
        path.close()
        paint.color = 0xFFE8E0E0.toInt()
        c.drawPath(path, paint)
        glow(c, cx, y - 6f * s, 7f * s, 0xFFFF2A4A.toInt(), 1f)
        // High collar.
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 10f * s, y - 16f * s)
            path.lineTo(cx + side * 34f * s, y - 52f * s)
            path.lineTo(cx + side * 22f * s, y - 14f * s)
            path.close()
            paint.color = 0xFF7A0A1A.toInt()
            c.drawPath(path, paint)
        }
        // Pale face with a widow's peak.
        paint.color = 0xFFE6DCDC.toInt()
        rect.set(cx - 13f * s, y - 50f * s, cx + 13f * s, y - 16f * s)
        c.drawOval(rect, paint)
        path.rewind()
        path.moveTo(cx - 14f * s, y - 38f * s)
        path.quadTo(cx - 14f * s, y - 54f * s, cx, y - 54f * s)
        path.quadTo(cx + 14f * s, y - 54f * s, cx + 14f * s, y - 38f * s)
        path.lineTo(cx + 6f * s, y - 46f * s)
        path.lineTo(cx, y - 40f * s)
        path.lineTo(cx - 6f * s, y - 46f * s)
        path.close()
        paint.color = 0xFF0A0606.toInt()
        c.drawPath(path, paint)
        // Red eyes and fangs.
        glow(c, cx - 5f * s, y - 35f * s, 7f * s, 0xFFFF2020.toInt(), 1f)
        glow(c, cx + 5f * s, y - 35f * s, 7f * s, 0xFFFF2020.toInt(), 1f)
        paint.color = 0xFF3A0A0A.toInt()
        rect.set(cx - 5f * s, y - 25f * s, cx + 5f * s, y - 21f * s)
        c.drawOval(rect, paint)
        paint.color = 0xFFFFFFFF.toInt()
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 3f * s, y - 24f * s)
            path.lineTo(cx + side * 4.5f * s, y - 24f * s)
            path.lineTo(cx + side * 3.6f * s, y - 19f * s)
            path.close()
            c.drawPath(path, paint)
        }
        if (hit > 0f) glow(c, cx, y, 120f * s, 0xFFFFFFFF.toInt(), hit * 0.8f)
    }

    // ------------------------------------------------------------------
    // 11. Bat King: a giant crowned bat.
    // ------------------------------------------------------------------

    private fun batKing(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val flap = sin(time * (if (pose.charging) 9f else 4f))
        val cy = cy0 + flap * 5f * s
        val body = 0xFF2A1E2E.toInt()
        glow(c, cx, cy, 150f * s, 0xFFB05A7A.toInt(), 0.14f + casting * 0.2f)
        for (side in listOf(-1f, 1f)) {
            val tipX = cx + side * 150f * s
            val tipY = cy - (40f + flap * 40f) * s
            path.rewind()
            path.moveTo(cx + side * 18f * s, cy - 14f * s)
            path.lineTo(cx + side * 70f * s, cy - (50f + flap * 22f) * s)
            path.lineTo(tipX, tipY)
            // Scalloped lower edge.
            var px = tipX
            var py = tipY
            for (k in 1..4) {
                val t = k / 4f
                val ex = tipX + (cx + side * 22f * s - tipX) * t
                val ey = tipY + (cy + 34f * s - tipY) * t + (1f - t) * 30f * s
                path.quadTo((px + ex) / 2f - side * 4f * s, (py + ey) / 2f - 16f * s, ex, ey)
                px = ex; py = ey
            }
            path.close()
            paint.shader = LinearGradient(cx, cy, tipX, tipY, 0xFF1A1220.toInt(), 0xFF4A2E46.toInt(), Shader.TileMode.CLAMP)
            c.drawPath(path, paint)
            paint.shader = null
            stroke.strokeWidth = 2.4f * s
            stroke.color = 0xFF120A12.toInt()
            val ex = cx + side * 70f * s
            val ey = cy - (50f + flap * 22f) * s
            c.drawLine(cx + side * 18f * s, cy - 14f * s, ex, ey, stroke)
            c.drawLine(ex, ey, tipX, tipY, stroke)
            for (k in 1 until 4) {
                val t = k / 4f
                c.drawLine(ex, ey, tipX + (cx + side * 22f * s - tipX) * t, tipY + (cy + 34f * s - tipY) * t + (1f - t) * 30f * s, stroke)
            }
        }
        // Body and head.
        rect.set(cx - 30f * s, cy - 24f * s, cx + 30f * s, cy + 50f * s)
        paint.shader = LinearGradient(cx, cy - 24f * s, cx, cy + 50f * s, WizardArt.lighten(body, 0.15f), WizardArt.darken(body, 0.5f), Shader.TileMode.CLAMP)
        c.drawOval(rect, paint)
        paint.shader = null
        val hy = cy - 32f * s
        paint.color = WizardArt.lighten(body, 0.05f)
        c.drawCircle(cx, hy, 22f * s, paint)
        // Ears.
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 8f * s, hy - 16f * s)
            path.lineTo(cx + side * 24f * s, hy - 44f * s)
            path.lineTo(cx + side * 20f * s, hy - 8f * s)
            path.close()
            paint.color = body
            c.drawPath(path, paint)
        }
        // Crown.
        path.rewind()
        path.moveTo(cx - 15f * s, hy - 18f * s)
        for (k in 0..4) {
            val x = cx - 15f * s + k * 7.5f * s
            path.lineTo(x, hy - (if (k % 2 == 0) 34f else 26f) * s)
            path.lineTo(x + 3.75f * s, hy - 22f * s)
        }
        path.lineTo(cx + 15f * s, hy - 18f * s)
        path.close()
        paint.color = 0xFFE8B83A.toInt()
        c.drawPath(path, paint)
        glow(c, cx, hy - 26f * s, 8f * s, 0xFFFF3A5A.toInt(), 0.9f)
        // Eyes and fangs.
        glow(c, cx - 8f * s, hy - 2f * s, 9f * s, 0xFFFF3030.toInt(), 1f)
        glow(c, cx + 8f * s, hy - 2f * s, 9f * s, 0xFFFF3030.toInt(), 1f)
        paint.color = 0xFFFFFFFF.toInt()
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 4f * s, hy + 9f * s)
            path.lineTo(cx + side * 8f * s, hy + 9f * s)
            path.lineTo(cx + side * 6f * s, hy + 16f * s)
            path.close()
            c.drawPath(path, paint)
        }
        if (hit > 0f) glow(c, cx, cy, 150f * s, 0xFFFFFFFF.toInt(), hit * 0.7f)
    }

    // ------------------------------------------------------------------
    // 12. Shadow Lord: a towering hooded shadow with a crown of dark spikes.
    // ------------------------------------------------------------------

    private fun shadowLord(c: Canvas, cx: Float, cy0: Float, s0: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val s = s0 * 1.1f
        val cy = cy0 + sin(time * 1.5f) * 5f * s
        val glowC = Boss.SHADOW_LORD.glow
        glow(c, cx, cy, 170f * s, glowC, 0.16f + casting * 0.2f + (if (pose.charging) pose.charge * 0.3f else 0f))
        // Smoke tendrils.
        for (i in 0 until 6) {
            val a = -0.4f + i * 0.75f + sin(time * 0.8f + i) * 0.2f
            path.rewind()
            path.moveTo(cx, cy + 30f * s)
            path.quadTo(cx + cos(a) * 70f * s, cy + 30f * s + sin(a) * 40f * s + sin(time * 2f + i) * 10f * s,
                cx + cos(a) * 120f * s, cy + 50f * s + sin(a) * 60f * s)
            stroke.strokeWidth = (10f - i % 3 * 2f) * s
            stroke.color = 0xCC0A0612.toInt()
            c.drawPath(path, stroke)
        }
        // Cloak with a ragged hem.
        path.rewind()
        path.moveTo(cx - 22f * s, cy - 40f * s)
        path.quadTo(cx - 60f * s, cy + 10f * s, cx - 64f * s, cy + 86f * s)
        for (k in 0..7) {
            val x = cx - 64f * s + (k + 0.5f) * 16f * s
            val yy = cy + 86f * s + (if (k % 2 == 0) 14f else -2f) * s + sin(time * 3f + k) * 5f * s
            path.lineTo(x, yy)
        }
        path.lineTo(cx + 64f * s, cy + 86f * s)
        path.quadTo(cx + 60f * s, cy + 10f * s, cx + 22f * s, cy - 40f * s)
        path.close()
        paint.shader = LinearGradient(cx, cy - 40f * s, cx, cy + 100f * s, 0xFF1A0E2A.toInt(), 0xFF020104.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        addStroke.strokeWidth = 1.5f * s
        addStroke.color = ParticleSystem.withAlpha(glowC, 0.35f)
        c.drawPath(path, addStroke)
        // Hood: a void with two eyes.
        path.rewind()
        path.moveTo(cx - 26f * s, cy - 30f * s)
        path.quadTo(cx - 30f * s, cy - 78f * s, cx, cy - 86f * s)
        path.quadTo(cx + 30f * s, cy - 78f * s, cx + 26f * s, cy - 30f * s)
        path.quadTo(cx, cy - 22f * s, cx - 26f * s, cy - 30f * s)
        path.close()
        paint.color = 0xFF120A1E.toInt()
        c.drawPath(path, paint)
        paint.color = 0xFF000000.toInt()
        rect.set(cx - 17f * s, cy - 66f * s, cx + 17f * s, cy - 32f * s)
        c.drawOval(rect, paint)
        val eye = 0.8f + 0.2f * sin(time * 4f)
        glow(c, cx - 7f * s, cy - 50f * s, 11f * s, glowC, eye)
        glow(c, cx + 7f * s, cy - 50f * s, 11f * s, glowC, eye)
        add.color = 0xFFFFFFFF.toInt()
        c.drawCircle(cx - 7f * s, cy - 50f * s, 1.6f * s, add)
        c.drawCircle(cx + 7f * s, cy - 50f * s, 1.6f * s, add)
        // Crown of dark spikes.
        for (k in -3..3) {
            val h = (26f - abs(k) * 5f) * s
            val x = cx + k * 8f * s
            val by = cy - 80f * s + abs(k) * 2f * s
            path.rewind()
            path.moveTo(x - 4f * s, by)
            path.lineTo(x, by - h)
            path.lineTo(x + 4f * s, by)
            path.close()
            paint.color = 0xFF08040E.toInt()
            c.drawPath(path, paint)
            addStroke.strokeWidth = 1f * s
            addStroke.color = ParticleSystem.withAlpha(glowC, 0.7f)
            c.drawPath(path, addStroke)
        }
        glow(c, cx, cy - 100f * s, 16f * s, glowC, 0.6f + 0.3f * sin(time * 3f))
        // Hands of shadow at the sides, glowing as he casts.
        for (side in listOf(-1f, 1f)) {
            val hx = cx + side * 48f * s
            val hy = cy + 8f * s + sin(time * 2f + side) * 4f * s
            glow(c, hx, hy, (16f + casting * 20f) * s, glowC, 0.6f + casting * 0.4f)
        }
        if (hit > 0f) glow(c, cx, cy, 150f * s, 0xFFFFFFFF.toInt(), hit * 0.7f)
    }
}
