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

/** Procedural portraits of chapter 3: the Frozen Kingdom. */
object FrozenBossArt {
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
            Boss.SNOW_GIANT -> snowGiant(c, cx, cy, s, time, hit, casting, pose)
            Boss.STORM_SPIRIT -> stormSpirit(c, cx, cy, s, time, hit, casting)
            Boss.FROST_WOLF -> frostWolf(c, cx, cy, s, time, hit, casting, pose)
            Boss.ICE_QUEEN -> iceQueen(c, cx, cy, s, time, hit, casting, pose)
            Boss.ICE_GOLEM -> iceGolem(c, cx, cy, s, time, hit, casting, pose)
            Boss.FROZEN_KRAKEN -> kraken(c, cx, cy, s, time, hit, casting, pose)
            else -> return false
        }
        return true
    }

    // ------------------------------------------------------------------
    // 13. Snow Giant: a huge shaggy yeti with horns and a raised boulder.
    // ------------------------------------------------------------------

    private fun snowGiant(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.SNOW_GIANT
        val cy = cy0 + sin(time * 1.2f) * 3f * s
        glow(c, cx, cy, 150f * s, b.glow, 0.18f + casting * 0.2f)
        // Legs.
        paint.color = 0xFFC8DCE8.toInt()
        rect.set(cx - 50f * s, cy + 40f * s, cx - 14f * s, cy + 92f * s); c.drawRoundRect(rect, 14f * s, 14f * s, paint)
        rect.set(cx + 14f * s, cy + 40f * s, cx + 50f * s, cy + 92f * s); c.drawRoundRect(rect, 14f * s, 14f * s, paint)
        // Body: a big furry egg.
        path.rewind()
        path.addOval(RectF(cx - 70f * s, cy - 50f * s, cx + 70f * s, cy + 70f * s), Path.Direction.CW)
        paint.shader = LinearGradient(cx, cy - 50f * s, cx, cy + 70f * s, 0xFFFFFFFF.toInt(), 0xFF9FB8CC.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Fur tufts.
        paint.color = 0xFFE8F2FA.toInt()
        for (i in 0 until 9) {
            val a = 3.6f + i * 0.28f
            c.drawCircle(cx + cos(a) * 68f * s, cy + 10f * s + sin(a) * 58f * s, 12f * s, paint)
        }
        // Arms: the right one lifts the boulder when charging.
        val lift = if (pose.charging) pose.charge else casting
        stroke.color = 0xFFD8E6F0.toInt()
        stroke.strokeWidth = 26f * s
        c.drawLine(cx - 62f * s, cy - 10f * s, cx - 86f * s, cy + 46f * s, stroke)
        val hx = cx + 92f * s
        val hy = cy + 30f * s - lift * 110f * s
        c.drawLine(cx + 62f * s, cy - 10f * s, hx, hy, stroke)
        if (lift > 0.05f) {
            val r = (18f + 22f * lift) * s
            glow(c, hx, hy - r, r * 2.4f, b.glow, 0.4f)
            paint.color = 0xFFF2FAFF.toInt()
            c.drawCircle(hx, hy - r, r, paint)
            paint.color = 0xFFC8E0F0.toInt()
            c.drawCircle(hx + r * 0.3f, hy - r * 0.7f, r * 0.55f, paint)
        }
        // Face.
        paint.color = 0xFF6A8AA4.toInt()
        rect.set(cx - 28f * s, cy - 40f * s, cx + 28f * s, cy - 2f * s)
        c.drawOval(rect, paint)
        glow(c, cx - 11f * s, cy - 26f * s, 11f * s, b.glow, 1f)
        glow(c, cx + 11f * s, cy - 26f * s, 11f * s, b.glow, 1f)
        paint.color = 0xFF1A2A3A.toInt()
        rect.set(cx - 12f * s, cy - 15f * s, cx + 12f * s, cy - 6f * s)
        c.drawRoundRect(rect, 4f * s, 4f * s, paint)
        paint.color = 0xFFFFFFFF.toInt()
        c.drawRect(cx - 8f * s, cy - 15f * s, cx - 4f * s, cy - 10f * s, paint)
        c.drawRect(cx + 4f * s, cy - 15f * s, cx + 8f * s, cy - 10f * s, paint)
        // Horns.
        paint.color = 0xFF8A9AAA.toInt()
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 26f * s, cy - 44f * s)
            path.quadTo(cx + side * 58f * s, cy - 60f * s, cx + side * 50f * s, cy - 96f * s)
            path.quadTo(cx + side * 44f * s, cy - 64f * s, cx + side * 16f * s, cy - 50f * s)
            path.close()
            c.drawPath(path, paint)
        }
        hitGlow(c, cx, cy, 170f * s, hit)
    }

    // ------------------------------------------------------------------
    // 14. Storm Spirit: a swirling cloud with a face and crackling arms.
    // ------------------------------------------------------------------

    private fun stormSpirit(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float) {
        val b = Boss.STORM_SPIRIT
        val cy = cy0 + bob(time, s) * 2f
        glow(c, cx, cy, 160f * s, b.glow, 0.2f + casting * 0.3f)
        // A funnel tail.
        for (i in 0 until 8) {
            val k = i / 7f
            val y = cy + 20f * s + k * 80f * s
            val x = cx + sin(time * 3f + k * 4f) * 16f * s * k
            paint.color = ParticleSystem.withAlpha(0xFF8AA8C0.toInt(), 0.85f - k * 0.5f)
            c.drawCircle(x, y, (40f - 30f * k) * s, paint)
        }
        // Cloud body: puffs.
        for (i in 0 until 9) {
            val a = i * 0.698f + time * 0.6f
            val r = (30f + 8f * sin(time * 2f + i)) * s
            paint.color = if (i % 2 == 0) 0xFFB8CCDC.toInt() else 0xFF9AB0C4.toInt()
            c.drawCircle(cx + cos(a) * 46f * s, cy - 14f * s + sin(a) * 30f * s, r, paint)
        }
        paint.color = 0xFFD8E6F0.toInt()
        c.drawCircle(cx, cy - 16f * s, 44f * s, paint)
        // Wind ribbons around it.
        addStroke.strokeWidth = 3f * s
        addStroke.color = ParticleSystem.withAlpha(b.glow, 0.7f)
        for (i in 0 until 3) {
            rect.set(cx - (80f + i * 14f) * s, cy - (50f + i * 8f) * s, cx + (80f + i * 14f) * s, cy + (30f + i * 8f) * s)
            c.drawArc(rect, (time * (120f + i * 40f)) % 360f, 110f, false, addStroke)
        }
        // Face: hollow eyes and an open "blowing" mouth.
        paint.color = 0xFF2A3A4A.toInt()
        c.drawCircle(cx - 14f * s, cy - 24f * s, 7f * s, paint)
        c.drawCircle(cx + 14f * s, cy - 24f * s, 7f * s, paint)
        glow(c, cx - 14f * s, cy - 24f * s, 10f * s, b.glow, 1f)
        glow(c, cx + 14f * s, cy - 24f * s, 10f * s, b.glow, 1f)
        rect.set(cx - 9f * s, cy - 8f * s, cx + 9f * s, cy + 8f * s)
        c.drawOval(rect, paint)
        // Sparks of lightning inside.
        if ((time * 3f).toInt() % 3 == 0) glow(c, cx + sin(time * 13f) * 40f * s, cy - 10f * s, 30f * s, 0xFFFFFFFF.toInt(), 0.5f)
        hitGlow(c, cx, cy, 150f * s, hit)
    }

    // ------------------------------------------------------------------
    // 15. Frost Wolf: a crouching wolf with an icy mane.
    // ------------------------------------------------------------------

    private fun frostWolf(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.FROST_WOLF
        val breathe = sin(time * 3f) * 2f * s
        val cy = cy0 + 20f * s
        glow(c, cx, cy, 150f * s, b.glow, 0.16f + casting * 0.3f)
        val fur = 0xFFB8C8DA.toInt()
        val dark = 0xFF6A7E96.toInt()
        // Tail.
        stroke.color = fur
        stroke.strokeWidth = 18f * s
        path.rewind()
        path.moveTo(cx + 70f * s, cy - 4f * s)
        path.quadTo(cx + 120f * s, cy - 30f * s + sin(time * 4f) * 10f * s, cx + 110f * s, cy - 70f * s)
        c.drawPath(path, stroke)
        // Legs.
        paint.color = dark
        for (lx in listOf(-58f, -34f, 40f, 62f)) {
            rect.set(cx + lx * s - 8f * s, cy + 10f * s, cx + lx * s + 8f * s, cy + 62f * s)
            c.drawRoundRect(rect, 6f * s, 6f * s, paint)
        }
        // Body.
        rect.set(cx - 80f * s, cy - 36f * s + breathe, cx + 84f * s, cy + 32f * s)
        paint.shader = LinearGradient(cx, cy - 36f * s, cx, cy + 32f * s, 0xFFE6F0FA.toInt(), dark, Shader.TileMode.CLAMP)
        c.drawOval(rect, paint)
        paint.shader = null
        // Ice spikes along the back.
        paint.color = 0xDDBFF4FF.toInt()
        for (i in 0 until 6) {
            val x = cx - 50f * s + i * 20f * s
            path.rewind()
            path.moveTo(x - 7f * s, cy - 30f * s + breathe)
            path.lineTo(x, cy - (52f + (i % 2) * 10f) * s + breathe)
            path.lineTo(x + 7f * s, cy - 30f * s + breathe)
            path.close()
            c.drawPath(path, paint)
        }
        // Head (looking at you, down-left).
        val hx = cx - 84f * s
        val hy = cy - 30f * s + (if (pose.charging) -pose.charge * 14f * s else 0f)
        paint.color = fur
        c.drawCircle(hx, hy, 30f * s, paint)
        path.rewind()
        path.moveTo(hx - 14f * s, hy + 4f * s)
        path.lineTo(hx - 50f * s, hy + 20f * s)
        path.lineTo(hx - 10f * s, hy + 28f * s)
        path.close()
        c.drawPath(path, paint)
        paint.color = 0xFF1A2230.toInt()
        c.drawCircle(hx - 48f * s, hy + 20f * s, 5f * s, paint)
        // Ears.
        paint.color = dark
        for (ex in listOf(-14f, 12f)) {
            path.rewind()
            path.moveTo(hx + ex * s - 9f * s, hy - 20f * s)
            path.lineTo(hx + ex * s, hy - 48f * s)
            path.lineTo(hx + ex * s + 9f * s, hy - 20f * s)
            path.close()
            c.drawPath(path, paint)
        }
        // Eyes and fangs.
        glow(c, hx - 12f * s, hy - 4f * s, 10f * s, b.glow, 1f)
        glow(c, hx + 6f * s, hy - 6f * s, 10f * s, b.glow, 1f)
        paint.color = 0xFFFFFFFF.toInt()
        for (fx in listOf(-34f, -24f)) {
            path.rewind()
            path.moveTo(hx + fx * s, hy + 20f * s)
            path.lineTo(hx + fx * s + 3f * s, hy + 32f * s)
            path.lineTo(hx + fx * s + 6f * s, hy + 21f * s)
            path.close()
            c.drawPath(path, paint)
        }
        // Frosty breath.
        glow(c, hx - 58f * s, hy + 18f * s, (16f + 6f * sin(time * 3f)) * s, 0xFFE6F6FF.toInt(), 0.5f)
        hitGlow(c, cx, cy, 170f * s, hit)
    }

    // ------------------------------------------------------------------
    // 16. Ice Queen: a wizard with an ice crown, a long cape and a frost scepter.
    // ------------------------------------------------------------------

    private fun iceQueen(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.ICE_QUEEN
        // Cape behind.
        val y = cy + bob(time, s)
        path.rewind()
        path.moveTo(cx - 22f * s, y - 20f * s)
        path.quadTo(cx - 80f * s, y + 30f * s, cx - 70f * s + sin(time * 1.5f) * 6f * s, y + 88f * s)
        path.lineTo(cx + 70f * s + sin(time * 1.5f + 1f) * 6f * s, y + 88f * s)
        path.quadTo(cx + 80f * s, y + 30f * s, cx + 22f * s, y - 20f * s)
        path.close()
        paint.shader = LinearGradient(cx, y - 20f * s, cx, y + 88f * s, 0xFF5A8AC8.toInt(), 0xFF0E1E40.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        WizardArt.draw(c, cx, cy, s, b.robe, b.glow, time, hit, casting)
        // Hide the pointy hat under a crown of ice spikes.
        paint.color = 0xFF0A1830.toInt()
        c.drawCircle(cx, y - 30f * s, 17f * s, paint)
        glow(c, cx - 5.5f * s, y - 26f * s, 9f * s, b.glow, 0.95f)
        glow(c, cx + 5.5f * s, y - 26f * s, 9f * s, b.glow, 0.95f)
        val crown = 0xEEDFFBFF.toInt()
        for (i in -3..3) {
            val x = cx + i * 7f * s
            val hgt = (15f - kotlin.math.abs(i) * 3f) * s * (1f + (if (pose.charging) 0.2f * pose.charge else 0f))
            path.rewind()
            path.moveTo(x - 4.5f * s, y - 44f * s)
            path.lineTo(x, y - 44f * s - hgt)
            path.lineTo(x + 4.5f * s, y - 44f * s)
            path.close()
            paint.color = crown
            c.drawPath(path, paint)
        }
        glow(c, cx, y - 52f * s, 22f * s, b.glow, 0.7f)
        // Long white hair.
        stroke.color = 0xFFF2FAFF.toInt()
        stroke.strokeWidth = 5f * s
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 14f * s, y - 36f * s)
            path.quadTo(cx + side * 26f * s, y - 6f * s, cx + side * 20f * s + sin(time * 2f) * 3f * s, y + 20f * s)
            c.drawPath(path, stroke)
        }
        // Snowflake orbiting the staff orb.
        val ox = cx + 56f * s
        val oy = y - 60f * s
        stroke.strokeWidth = 2f * s
        stroke.color = 0xFFFFFFFF.toInt()
        for (i in 0 until 3) {
            val a = i * 1.047f + time
            c.drawLine(ox - cos(a) * 14f * s, oy - sin(a) * 14f * s, ox + cos(a) * 14f * s, oy + sin(a) * 14f * s, stroke)
        }
    }

    // ------------------------------------------------------------------
    // 17. Ice Golem: a blocky crystal giant with a glowing core.
    // ------------------------------------------------------------------

    private fun crystal(c: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int) {
        path.rewind()
        path.moveTo(x - w * 0.5f, y - h * 0.3f)
        path.lineTo(x - w * 0.2f, y - h * 0.5f)
        path.lineTo(x + w * 0.35f, y - h * 0.45f)
        path.lineTo(x + w * 0.5f, y + h * 0.1f)
        path.lineTo(x + w * 0.25f, y + h * 0.5f)
        path.lineTo(x - w * 0.4f, y + h * 0.42f)
        path.close()
        paint.color = color
        c.drawPath(path, paint)
        stroke.strokeWidth = 2f
        stroke.color = 0xAAFFFFFF.toInt()
        c.drawPath(path, stroke)
    }

    private fun iceGolem(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.ICE_GOLEM
        val cy = cy0 + sin(time * 1.4f) * 2f * s
        glow(c, cx, cy, 150f * s, b.glow, 0.18f + casting * 0.2f)
        val ice = 0xEE7FB8D8.toInt()
        val iceDark = 0xEE4A7A9E.toInt()
        // Legs.
        crystal(c, cx - 32f * s, cy + 66f * s, 38f * s, 50f * s, iceDark)
        crystal(c, cx + 32f * s, cy + 66f * s, 38f * s, 50f * s, iceDark)
        // Torso.
        crystal(c, cx, cy + 6f * s, 120f * s, 110f * s, ice)
        // Arms (the right one punches when casting).
        val punch = casting * 30f * s
        crystal(c, cx - 76f * s, cy + 10f * s, 40f * s, 70f * s, iceDark)
        crystal(c, cx - 82f * s, cy + 56f * s, 46f * s, 40f * s, ice)
        crystal(c, cx + 76f * s, cy + 10f * s + punch * 0.3f, 40f * s, 70f * s, iceDark)
        crystal(c, cx + 84f * s - punch * 0.5f, cy + 56f * s + punch, 46f * s, 40f * s, ice)
        // Head.
        crystal(c, cx, cy - 58f * s, 54f * s, 42f * s, ice)
        glow(c, cx - 10f * s, cy - 60f * s, 9f * s, b.glow, 1f)
        glow(c, cx + 10f * s, cy - 60f * s, 9f * s, b.glow, 1f)
        // A glowing core, brighter while it re-freezes.
        val core = if (pose.charging) 0.6f + 0.4f * pose.charge else 0.55f + 0.1f * sin(time * 3f)
        glow(c, cx, cy + 4f * s, 48f * s, b.glow, core)
        glow(c, cx, cy + 4f * s, 16f * s, 0xFFFFFFFF.toInt(), core)
        // Cracks.
        stroke.strokeWidth = 1.5f * s
        stroke.color = 0x88FFFFFF.toInt()
        c.drawLine(cx - 30f * s, cy - 30f * s, cx - 10f * s, cy + 2f * s, stroke)
        c.drawLine(cx + 34f * s, cy + 26f * s, cx + 12f * s, cy + 40f * s, stroke)
        hitGlow(c, cx, cy, 160f * s, hit)
    }

    // ------------------------------------------------------------------
    // 18. Frozen Kraken: a huge head rising from the ice (its tentacles are drawn by the scene).
    // ------------------------------------------------------------------

    private fun kraken(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.FROZEN_KRAKEN
        val cy = cy0 + sin(time * 1.1f) * 4f * s
        glow(c, cx, cy, 180f * s, b.glow, 0.2f + casting * 0.2f)
        // Short tentacles curling at its base.
        stroke.color = 0xFF1A4A5A.toInt()
        for (i in 0 until 4) {
            val side = if (i < 2) -1f else 1f
            val k = (i % 2) * 22f
            stroke.strokeWidth = (16f - (i % 2) * 4f) * s
            path.rewind()
            path.moveTo(cx + side * (26f + k) * s, cy + 50f * s)
            path.quadTo(cx + side * (70f + k) * s, cy + 70f * s + sin(time * 2f + i) * 8f * s, cx + side * (60f + k) * s, cy + 96f * s)
            c.drawPath(path, stroke)
        }
        // Mantle (a tall dome).
        path.rewind()
        path.moveTo(cx - 62f * s, cy + 56f * s)
        path.quadTo(cx - 80f * s, cy - 30f * s, cx - 30f * s, cy - 92f * s)
        path.quadTo(cx, cy - 112f * s, cx + 30f * s, cy - 92f * s)
        path.quadTo(cx + 80f * s, cy - 30f * s, cx + 62f * s, cy + 56f * s)
        path.close()
        paint.shader = LinearGradient(cx, cy - 110f * s, cx, cy + 56f * s, 0xFF4A8AA0.toInt(), 0xFF0E2A3A.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Spots.
        paint.color = 0xFF6AB0C0.toInt()
        for (i in 0 until 6) c.drawCircle(cx + cos(i * 1.7f) * 34f * s, cy - 50f * s + sin(i * 2.3f) * 26f * s, (4f + i % 3 * 2f) * s, paint)
        // Ice crust on top.
        paint.color = 0xDDDFFBFF.toInt()
        for (i in -2..2) {
            path.rewind()
            path.moveTo(cx + i * 16f * s - 8f * s, cy - 96f * s + kotlin.math.abs(i) * 8f * s)
            path.lineTo(cx + i * 16f * s, cy - 120f * s + kotlin.math.abs(i) * 10f * s)
            path.lineTo(cx + i * 16f * s + 8f * s, cy - 96f * s + kotlin.math.abs(i) * 8f * s)
            path.close()
            c.drawPath(path, paint)
        }
        // Big eyes.
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * 26f * s
            val ey = cy + 4f * s
            paint.color = 0xFFE8F8F0.toInt()
            rect.set(ex - 15f * s, ey - 11f * s, ex + 15f * s, ey + 11f * s)
            c.drawOval(rect, paint)
            paint.color = 0xFF0A1418.toInt()
            rect.set(ex - 10f * s, ey - 3f * s, ex + 10f * s, ey + 3f * s)
            c.drawOval(rect, paint)
            glow(c, ex, ey, 18f * s, b.glow, 0.6f + (if (pose.charging) 0.4f * pose.charge else 0f))
        }
        hitGlow(c, cx, cy, 180f * s, hit)
    }
}
