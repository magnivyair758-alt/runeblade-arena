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

/** What a boss is doing, as far as its portrait cares. */
class BossPose(
    /** 0..1 charge of a special attack (big strike, breath, heal ritual, mirror warning...). */
    var charge: Float = 0f,
    var charging: Boolean = false,
    /** Mirror Spirit is reflecting. */
    var mirrored: Boolean = false,
    /** Necromancer heal ritual. */
    var ritual: Boolean = false,
    /** Dragon breath being drawn in. */
    var breath: Boolean = false,
    var enraged: Boolean = false,
    /** Dragon altitude 0..1. */
    var altitude: Float = 0f,
)

/** Procedural boss portraits: no image files, just paths and glow sprites. */
object BossArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val add = FxAssets.additive()
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private val rect = RectF()

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) = WizardArt.glowSprite(c, x, y, r, color, a)

    /**
     * Draws [boss] centered at (cx, cy). [s] = scale in px (about the screen density).
     * [fx] is used for crackling lightning.
     */
    fun draw(canvas: Canvas, boss: Boss, cx: Float, cy: Float, s: Float, time: Float, hitFlash: Float, casting: Float, pose: BossPose, fx: EffectLayer? = null) {
        when (boss) {
            Boss.FIRE_APPRENTICE -> fireApprentice(canvas, cx, cy, s, time, hitFlash, casting)
            Boss.ICE_WITCH -> iceWitch(canvas, cx, cy, s, time, hitFlash, casting)
            Boss.LIGHTNING_LORD -> lightningLord(canvas, cx, cy, s, time, hitFlash, casting, pose, fx)
            Boss.MIRROR_SPIRIT -> mirrorSpirit(canvas, cx, cy, s, time, hitFlash, casting, pose)
            Boss.NECROMANCER -> necromancer(canvas, cx, cy, s, time, hitFlash, casting, pose)
            Boss.DRAGON -> dragon(canvas, cx, cy, s, time, hitFlash, pose)
            else -> if (!MegaBossArt.draw(canvas, boss, cx, cy, s, time, hitFlash, casting, pose) && !ShadowBossArt.draw(canvas, boss, cx, cy, s, time, hitFlash, casting, pose) &&
                !FrozenBossArt.draw(canvas, boss, cx, cy, s, time, hitFlash, casting, pose) &&
                !DesertBossArt.draw(canvas, boss, cx, cy, s, time, hitFlash, casting, pose) &&
                !ChaosBossArt.draw(canvas, boss, cx, cy, s, time, hitFlash, casting, pose) &&
                !ExpansionBossArt.draw(canvas, boss, cx, cy, s, time, hitFlash, casting, pose)) {
                WizardArt.draw(canvas, cx, cy, s, boss.robe, boss.glow, time, hitFlash, casting)
            }
        }
    }

    /** How wide a boss is, relative to a wizard (portraits zoom out for wide ones). */
    fun widthFactor(boss: Boss): Float = when (boss) {
        Boss.DRAGON -> 360f / 210f
        Boss.BAT_KING -> 330f / 210f
        Boss.VAMPIRE, Boss.SHADOW_LORD -> 1.15f
        Boss.FROST_WOLF, Boss.GIANT_SCORPION -> 1.45f
        Boss.SNOW_GIANT, Boss.ICE_GOLEM, Boss.FROZEN_KRAKEN, Boss.MIRROR_DEMON, Boss.PHARAOH -> 1.2f
        Boss.LAVA_DEMON, Boss.DEATH_KNIGHT -> 1.25f
        Boss.TWINS -> 1.35f
        Boss.CHAOS_GOD -> 1.35f
        else -> MegaBossArt.widthFactor(boss) ?: ExpansionBossArt.widthFactor(boss) ?: 1f
    }

    /** Wizard bob, matching [WizardArt.draw]. */
    private fun bob(time: Float, s: Float) = sin(time * 2.1f) * 4f * s

    // ------------------------------------------------------------------
    // 1. Fire Apprentice: a small wizard whose hat is on fire.
    // ------------------------------------------------------------------

    private fun fireApprentice(c: Canvas, cx: Float, cy: Float, s0: Float, time: Float, hit: Float, casting: Float) {
        val s = s0 * 0.85f
        val b = Boss.FIRE_APPRENTICE
        WizardArt.draw(c, cx, cy + 10f * s0, s, b.robe, b.glow, time, hit, casting)
        val y = cy + 10f * s0 + bob(time, s)
        // The hat tip burns.
        val tx = cx + 14f * s + sin(time * 1.3f) * 5f * s
        val ty = y - 96f * s
        for (i in 0 until 4) {
            val f = sin(time * (9f + i * 3f) + i) * 0.5f + 0.5f
            glow(c, tx + (i - 1.5f) * 3f * s, ty - (6f + f * 12f) * s, (14f + f * 10f) * s, if (i % 2 == 0) 0xFFFF6A10.toInt() else 0xFFFFD060.toInt(), 0.7f)
        }
        glow(c, tx, ty - 4f * s, 8f * s, 0xFFFFFFFF.toInt(), 0.8f)
        // Soot cheeks: a couple of embers orbiting.
        for (i in 0 until 3) {
            val a = time * 2.2f + i * 2.09f
            glow(c, cx + cos(a) * 52f * s, y + 10f * s + sin(a) * 18f * s, 7f * s, 0xFFFF8A3D.toInt(), 0.8f)
        }
    }

    // ------------------------------------------------------------------
    // 2. Ice Witch: an icy crown and drifting snowflakes.
    // ------------------------------------------------------------------

    private fun iceWitch(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float) {
        val b = Boss.ICE_WITCH
        // Frost aura behind.
        glow(c, cx, cy, 150f * s, 0xFF7FE0FF.toInt(), 0.18f + 0.05f * sin(time * 2f))
        // Long flowing hair (behind the robe).
        val y = cy + bob(time, s)
        path.rewind()
        path.moveTo(cx - 16f * s, y - 30f * s)
        path.quadTo(cx - 40f * s + sin(time * 1.7f) * 6f * s, y + 10f * s, cx - 30f * s, y + 60f * s)
        path.lineTo(cx + 30f * s, y + 60f * s)
        path.quadTo(cx + 40f * s + sin(time * 1.5f) * 6f * s, y + 10f * s, cx + 16f * s, y - 30f * s)
        path.close()
        paint.shader = LinearGradient(cx, y - 30f * s, cx, y + 60f * s, 0xFFE6FAFF.toInt(), 0x003A8AC0, Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        WizardArt.draw(c, cx, cy, s, b.robe, b.glow, time, hit, casting)
        // Ice crown over the hat brim.
        val crownY = y - 40f * s
        for (i in -3..3) {
            val h = (22f - abs(i) * 4.5f) * s
            val x = cx + i * 9f * s
            path.rewind()
            path.moveTo(x - 4.5f * s, crownY)
            path.lineTo(x, crownY - h)
            path.lineTo(x + 4.5f * s, crownY)
            path.close()
            add.color = 0xCC9FF4FF.toInt()
            c.drawPath(path, add)
            addStroke.strokeWidth = 1.2f * s
            addStroke.color = 0xFFFFFFFF.toInt()
            c.drawPath(path, addStroke)
        }
        glow(c, cx, crownY - 18f * s, 18f * s, 0xFFFFFFFF.toInt(), 0.5f + 0.3f * sin(time * 5f))
        // Snowflakes circling.
        for (i in 0 until 7) {
            val a = time * 0.8f + i * 0.9f
            val r = (70f + 14f * sin(time + i)) * s
            val fx = cx + cos(a) * r
            val fy = y + sin(a) * r * 0.45f
            snowflake(c, fx, fy, 5f * s, time * 2f + i)
        }
    }

    private fun snowflake(c: Canvas, x: Float, y: Float, r: Float, rot: Float) {
        addStroke.strokeWidth = r * 0.28f
        addStroke.color = 0xEEDFFBFF.toInt()
        for (k in 0 until 3) {
            val a = rot + k * 1.047f
            c.drawLine(x - cos(a) * r, y - sin(a) * r, x + cos(a) * r, y + sin(a) * r, addStroke)
        }
        glow(c, x, y, r * 2.5f, 0xFF9FF4FF.toInt(), 0.4f)
    }

    // ------------------------------------------------------------------
    // 3. Lightning Lord: a tall wizard under his own storm cloud.
    // ------------------------------------------------------------------

    private fun lightningLord(c: Canvas, cx: Float, cy: Float, s0: Float, time: Float, hit: Float, casting: Float, pose: BossPose, fx: EffectLayer?) {
        val s = s0 * 1.08f
        val b = Boss.LIGHTNING_LORD
        val y = cy + bob(time, s)
        val charge = if (pose.charging) pose.charge else 0f
        // Storm cloud above.
        val cloudY = y - 118f * s
        glow(c, cx, cloudY, (110f + charge * 60f) * s, 0xFF8FB8FF.toInt(), 0.2f + charge * 0.5f)
        for (i in 0 until 6) {
            val ox = (i - 2.5f) * 22f * s + sin(time * 0.7f + i) * 4f * s
            val oy = cloudY + (if (i % 2 == 0) 0f else -10f * s)
            val r = (22f + (i % 3) * 5f) * s
            paint.color = ParticleSystem.lerpColor(0xFF2A3050.toInt(), 0xFF6A78A8.toInt(), charge * (0.5f + 0.5f * sin(time * 30f + i)))
            c.drawCircle(cx + ox, oy, r, paint)
        }
        // Crackles in the cloud (more as the big strike charges).
        if (fx != null && ((time * 8f).toInt() % (if (charge > 0f) 1 else 3) == 0)) {
            val n = 1 + (charge * 4f).toInt()
            for (i in 0 until n) {
                val x0 = cx + (sin(time * 13f + i * 2f)) * 50f * s
                fx.drawBolt(c, LightningGen.bolt(x0, cloudY, x0 + sin(time * 7f + i) * 30f * s, cloudY + 30f * s, 10f * s, false), 0xFFBFE6FF.toInt(), 1.5f * s, 0.8f)
            }
        }
        WizardArt.draw(c, cx, cy, s, b.robe, b.glow, time, hit, casting)
        // A crown of sparks.
        for (i in 0 until 5) {
            val a = -1.57f + (i - 2) * 0.45f
            val x = cx + cos(a) * 30f * s
            val yy = y - 40f * s + sin(a) * 18f * s
            glow(c, x, yy, (8f + 4f * sin(time * 20f + i)) * s, 0xFFE6F6FF.toInt(), 0.9f)
        }
        if (charge > 0f && fx != null) {
            // Lightning arcs from the cloud into the staff orb.
            val ox = cx + 56f * s
            val oy = y - 60f * s
            fx.drawBolt(c, LightningGen.bolt(cx, cloudY + 20f * s, ox, oy, 18f * s, false), 0xFFE6F6FF.toInt(), (1.5f + charge * 3f) * s, 0.5f + charge * 0.5f)
            glow(c, ox, oy, (40f + charge * 90f) * s, 0xFF8FD8FF.toInt(), 0.5f + charge * 0.5f)
        }
    }

    // ------------------------------------------------------------------
    // 4. Mirror Spirit: a floating crystal mask with orbiting shards.
    // ------------------------------------------------------------------

    private fun mirrorSpirit(c: Canvas, cx: Float, cy0: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val cy = cy0 + sin(time * 1.6f) * 7f * s
        val warn = if (pose.charging) pose.charge else 0f
        val bright = if (pose.mirrored) 1f else warn * (0.5f + 0.5f * sin(time * 40f))
        val glowC = 0xFFC8B4FF.toInt()
        glow(c, cx, cy, (130f + bright * 80f) * s, glowC, 0.2f + bright * 0.5f + casting * 0.2f)
        // A ghostly veil below.
        path.rewind()
        path.moveTo(cx - 34f * s, cy)
        for (i in 0..6) {
            val x = cx - 34f * s + i * (68f / 6f) * s
            val yy = cy + 80f * s + sin(time * 3f + i) * 8f * s
            path.lineTo(x, yy)
        }
        path.lineTo(cx + 34f * s, cy)
        path.close()
        paint.shader = LinearGradient(cx, cy, cx, cy + 85f * s, 0xAAB8A8E8.toInt(), 0x00B8A8E8, Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // The mask: a tall faceted diamond.
        path.rewind()
        path.moveTo(cx, cy - 58f * s)
        path.lineTo(cx + 30f * s, cy - 22f * s)
        path.lineTo(cx + 22f * s, cy + 22f * s)
        path.lineTo(cx, cy + 40f * s)
        path.lineTo(cx - 22f * s, cy + 22f * s)
        path.lineTo(cx - 30f * s, cy - 22f * s)
        path.close()
        paint.shader = LinearGradient(cx - 30f * s, cy - 58f * s, cx + 30f * s, cy + 40f * s,
            ParticleSystem.lerpColor(0xFFE6E0FF.toInt(), 0xFFFFFFFF.toInt(), bright), 0xFF5A4A8E.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        stroke.strokeWidth = 1.5f * s
        stroke.color = 0xCCFFFFFF.toInt()
        c.drawPath(path, stroke)
        // Facet lines.
        stroke.strokeWidth = 1f * s
        stroke.color = 0x66FFFFFF
        c.drawLine(cx, cy - 58f * s, cx, cy + 40f * s, stroke)
        c.drawLine(cx - 30f * s, cy - 22f * s, cx + 22f * s, cy + 22f * s, stroke)
        c.drawLine(cx + 30f * s, cy - 22f * s, cx - 22f * s, cy + 22f * s, stroke)
        // Eyes: dark slits with a glowing core.
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * 11f * s
            val ey = cy - 12f * s
            paint.color = 0xFF140A24.toInt()
            rect.set(ex - 7f * s, ey - 2.5f * s, ex + 7f * s, ey + 2.5f * s)
            c.drawOval(rect, paint)
            glow(c, ex, ey, 10f * s, if (pose.mirrored) 0xFFFFFFFF.toInt() else glowC, 0.9f)
        }
        // Orbiting shards (they spread out while mirrored).
        val spread = 1f + (if (pose.mirrored) 0.5f else warn * 0.3f)
        for (i in 0 until 8) {
            val a = time * (if (pose.mirrored) 2.4f else 1.1f) + i * 0.785f
            val r = 78f * s * spread
            val x = cx + cos(a) * r
            val y = cy + sin(a) * r * 0.55f
            val sz = (7f + (i % 3) * 2f) * s
            path.rewind()
            path.moveTo(x, y - sz * 1.6f)
            path.lineTo(x + sz * 0.7f, y)
            path.lineTo(x, y + sz * 1.6f)
            path.lineTo(x - sz * 0.7f, y)
            path.close()
            add.color = ParticleSystem.withAlpha(0xFFE6E0FF.toInt(), 0.55f + 0.45f * bright)
            c.drawPath(path, add)
            if ((i + (time * 3f).toInt()) % 4 == 0) glow(c, x, y, sz * 3f, 0xFFFFFFFF.toInt(), 0.6f)
        }
        if (pose.mirrored) {
            // A bright mirror disk in front: "don't cast now".
            addStroke.strokeWidth = 4f * s
            addStroke.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.75f + 0.25f * sin(time * 18f))
            c.drawCircle(cx, cy, 96f * s, addStroke)
            addStroke.strokeWidth = 12f * s
            addStroke.color = ParticleSystem.withAlpha(glowC, 0.3f)
            c.drawCircle(cx, cy, 96f * s, addStroke)
        }
        if (hit > 0f) glow(c, cx, cy, 120f * s, 0xFFFFFFFF.toInt(), hit * 0.8f)
    }

    // ------------------------------------------------------------------
    // 5. Necromancer: a hooded skull among green souls.
    // ------------------------------------------------------------------

    private fun necromancer(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose) {
        val b = Boss.NECROMANCER
        val y = cy + bob(time, s)
        val ritual = if (pose.ritual) pose.charge else 0f
        if (ritual > 0f) {
            // A green pillar of souls feeding him.
            glow(c, cx, y, (120f + ritual * 80f) * s, 0xFF5CFF7A.toInt(), 0.25f + ritual * 0.4f)
            addStroke.strokeWidth = 3f * s
            addStroke.color = ParticleSystem.withAlpha(0xFF6CFF8A.toInt(), 0.8f)
            rect.set(cx - 90f * s, y + 70f * s - 18f * s, cx + 90f * s, y + 70f * s + 18f * s)
            c.drawArc(rect, -90f, 360f * ritual, false, addStroke)
        }
        WizardArt.draw(c, cx, cy, s, b.robe, b.glow, time, hit, casting)
        // A skull face under the hat.
        val hx = cx
        val hy = y - 25f * s
        paint.color = 0xFFD8D4C4.toInt()
        rect.set(hx - 12f * s, hy - 13f * s, hx + 12f * s, hy + 9f * s)
        c.drawOval(rect, paint)
        rect.set(hx - 7f * s, hy + 3f * s, hx + 7f * s, hy + 14f * s)
        c.drawRoundRect(rect, 3f * s, 3f * s, paint)
        paint.color = 0xFF0A0A0E.toInt()
        c.drawCircle(hx - 5f * s, hy - 3f * s, 3.8f * s, paint)
        c.drawCircle(hx + 5f * s, hy - 3f * s, 3.8f * s, paint)
        glow(c, hx - 5f * s, hy - 3f * s, 7f * s, 0xFF6CFF8A.toInt(), 0.95f)
        glow(c, hx + 5f * s, hy - 3f * s, 7f * s, 0xFF6CFF8A.toInt(), 0.95f)
        stroke.strokeWidth = 1f * s
        stroke.color = 0xFF3A3A30.toInt()
        for (i in -2..2) c.drawLine(hx + i * 2.5f * s, hy + 8f * s, hx + i * 2.5f * s, hy + 13f * s, stroke)
        // Souls circling.
        for (i in 0 until 5) {
            val a = time * (1.4f + ritual * 3f) + i * 1.257f
            val r = (66f - ritual * 30f) * s
            val x = cx + cos(a) * r
            val yy = y + 10f * s + sin(a) * r * 0.5f
            glow(c, x, yy, 12f * s, 0xFF5CFF7A.toInt(), 0.7f)
            glow(c, x, yy, 4f * s, 0xFFFFFFFF.toInt(), 0.9f)
        }
    }

    /** A boss skull projectile: a grinning skull wrapped in green fire. */
    fun skull(c: Canvas, x: Float, y: Float, r: Float, time: Float, highlight: Float) {
        glow(c, x, y, r * 3.2f, 0xFF5CFF7A.toInt(), 0.45f + 0.15f * sin(time * 9f) + highlight * 0.4f)
        paint.color = 0xFFE4E0D0.toInt()
        rect.set(x - r, y - r, x + r, y + r * 0.7f)
        c.drawOval(rect, paint)
        rect.set(x - r * 0.6f, y + r * 0.3f, x + r * 0.6f, y + r * 1.05f)
        c.drawRoundRect(rect, r * 0.25f, r * 0.25f, paint)
        paint.color = 0xFF101014.toInt()
        c.drawCircle(x - r * 0.4f, y - r * 0.15f, r * 0.3f, paint)
        c.drawCircle(x + r * 0.4f, y - r * 0.15f, r * 0.3f, paint)
        path.rewind()
        path.moveTo(x, y + r * 0.1f)
        path.lineTo(x - r * 0.12f, y + r * 0.35f)
        path.lineTo(x + r * 0.12f, y + r * 0.35f)
        path.close()
        c.drawPath(path, paint)
        glow(c, x - r * 0.4f, y - r * 0.15f, r * 0.5f, 0xFF6CFF8A.toInt(), 1f)
        glow(c, x + r * 0.4f, y - r * 0.15f, r * 0.5f, 0xFF6CFF8A.toInt(), 1f)
        if (highlight > 0f) {
            addStroke.strokeWidth = r * 0.12f
            addStroke.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), highlight)
            c.drawCircle(x, y, r * 1.6f, addStroke)
        }
    }

    // ------------------------------------------------------------------
    // 6. The Ancient Dragon.
    // ------------------------------------------------------------------

    private fun dragon(c: Canvas, cx: Float, cy0: Float, s0: Float, time: Float, hit: Float, pose: BossPose) {
        val s = s0 * (1f - pose.altitude * 0.15f)
        val flapSpeed = if (pose.enraged) 7f else if (pose.altitude > 0.3f) 5.5f else 3.2f
        val flap = sin(time * flapSpeed)
        val cy = cy0 + flap * 4f * s
        val body = Boss.DRAGON.robe
        val fire = if (pose.enraged) 0xFFFF2A10.toInt() else 0xFFFF5A1F.toInt()
        // Heat aura.
        glow(c, cx, cy, 190f * s, fire, 0.14f + (if (pose.enraged) 0.12f + 0.06f * sin(time * 10f) else 0f))

        // Tail sweeping behind.
        path.rewind()
        path.moveTo(cx - 10f * s, cy + 40f * s)
        path.cubicTo(cx + 40f * s, cy + 90f * s, cx + 110f * s + sin(time * 1.5f) * 15f * s, cy + 70f * s,
            cx + 120f * s + sin(time * 1.5f) * 20f * s, cy + 30f * s)
        stroke.strokeWidth = 12f * s
        stroke.color = WizardArt.darken(body, 0.25f)
        c.drawPath(path, stroke)
        stroke.strokeWidth = 5f * s
        c.drawPath(path, stroke)

        // Wings.
        for (side in listOf(-1f, 1f)) wing(c, cx, cy, s, side, flap, body, pose.enraged)

        // Body.
        rect.set(cx - 48f * s, cy - 18f * s, cx + 48f * s, cy + 58f * s)
        paint.shader = LinearGradient(cx, cy - 18f * s, cx, cy + 58f * s, WizardArt.lighten(body, 0.15f), WizardArt.darken(body, 0.5f), Shader.TileMode.CLAMP)
        c.drawOval(rect, paint)
        paint.shader = null
        // Belly plates.
        paint.color = 0xFFB0703A.toInt()
        for (i in 0 until 4) {
            val py = cy + (2f + i * 12f) * s
            val pw = (22f - i * 3f) * s
            rect.set(cx - pw, py, cx + pw, py + 8f * s)
            c.drawRoundRect(rect, 4f * s, 4f * s, paint)
        }
        // Inner fire glowing through the chest.
        glow(c, cx, cy + 14f * s, (34f + (if (pose.breath) pose.charge * 40f else 0f)) * s, fire, 0.35f + (if (pose.breath) pose.charge * 0.5f else 0f))
        // Claws.
        for (side in listOf(-1f, 1f)) {
            paint.color = WizardArt.darken(body, 0.35f)
            rect.set(cx + side * 34f * s - 9f * s, cy + 44f * s, cx + side * 34f * s + 9f * s, cy + 62f * s)
            c.drawOval(rect, paint)
            stroke.strokeWidth = 2f * s
            stroke.color = 0xFFE8DCC0.toInt()
            for (k in -1..1) c.drawLine(cx + side * 34f * s + k * 5f * s, cy + 60f * s, cx + side * 34f * s + k * 6f * s, cy + 67f * s, stroke)
        }

        // Neck.
        val hx = cx + sin(time * 1.1f) * 8f * s
        val hy = cy - 58f * s + (if (pose.breath) -pose.charge * 10f * s else 0f)
        path.rewind()
        path.moveTo(cx, cy - 6f * s)
        path.quadTo(cx - 14f * s, cy - 34f * s, hx, hy + 14f * s)
        stroke.strokeWidth = 24f * s
        stroke.color = WizardArt.darken(body, 0.1f)
        c.drawPath(path, stroke)
        // Spikes down the neck.
        paint.color = 0xFF2A0808.toInt()
        for (i in 0 until 3) {
            val t = 0.25f + i * 0.25f
            val nx = cx + (hx - cx) * t - 8f * s * (1f - t)
            val ny = cy - 6f * s + (hy + 14f * s - cy + 6f * s) * t
            path.rewind()
            path.moveTo(nx - 13f * s, ny - 3f * s)
            path.lineTo(nx - 22f * s, ny - 10f * s)
            path.lineTo(nx - 11f * s, ny + 4f * s)
            path.close()
            c.drawPath(path, paint)
        }

        // Head (seen from the front, snout toward the player).
        // Horns.
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(hx + side * 12f * s, hy - 14f * s)
            path.quadTo(hx + side * 34f * s, hy - 30f * s, hx + side * 40f * s, hy - 54f * s)
            path.quadTo(hx + side * 26f * s, hy - 30f * s, hx + side * 20f * s, hy - 8f * s)
            path.close()
            paint.color = 0xFFD8C8A8.toInt()
            c.drawPath(path, paint)
        }
        path.rewind()
        path.moveTo(hx, hy - 24f * s)
        path.quadTo(hx + 28f * s, hy - 20f * s, hx + 24f * s, hy - 2f * s)
        path.quadTo(hx + 18f * s, hy + 18f * s, hx + 11f * s, hy + 34f * s)
        path.lineTo(hx - 11f * s, hy + 34f * s)
        path.quadTo(hx - 18f * s, hy + 18f * s, hx - 24f * s, hy - 2f * s)
        path.quadTo(hx - 28f * s, hy - 20f * s, hx, hy - 24f * s)
        path.close()
        paint.shader = LinearGradient(hx, hy - 24f * s, hx, hy + 34f * s, WizardArt.lighten(body, 0.2f), WizardArt.darken(body, 0.35f), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Brow ridge.
        stroke.strokeWidth = 3f * s
        stroke.color = 0xFF2A0808.toInt()
        c.drawLine(hx - 18f * s, hy - 12f * s, hx - 5f * s, hy - 6f * s, stroke)
        c.drawLine(hx + 18f * s, hy - 12f * s, hx + 5f * s, hy - 6f * s, stroke)
        // Eyes.
        val eyeC = if (pose.enraged) 0xFFFF3020.toInt() else 0xFFFFD040.toInt()
        for (side in listOf(-1f, 1f)) {
            val ex = hx + side * 12f * s
            val ey = hy - 2f * s
            glow(c, ex, ey, 14f * s, eyeC, 0.95f)
            paint.color = 0xFFFFF4C0.toInt()
            rect.set(ex - 5f * s, ey - 2.2f * s, ex + 5f * s, ey + 2.2f * s)
            c.drawOval(rect, paint)
            paint.color = 0xFF1A0404.toInt()
            rect.set(ex - 1f * s, ey - 2.2f * s, ex + 1f * s, ey + 2.2f * s)
            c.drawOval(rect, paint)
        }
        // Nostrils with smoke glow.
        glow(c, hx - 5f * s, hy + 26f * s, 6f * s, fire, 0.8f)
        glow(c, hx + 5f * s, hy + 26f * s, 6f * s, fire, 0.8f)
        // Mouth: opens and blazes while drawing breath.
        val open = if (pose.breath) pose.charge else 0.15f + 0.1f * sin(time * 2f)
        paint.color = 0xFF1A0404.toInt()
        rect.set(hx - 10f * s, hy + 30f * s, hx + 10f * s, hy + (34f + open * 16f) * s)
        c.drawOval(rect, paint)
        glow(c, hx, hy + (34f + open * 8f) * s, (10f + open * 46f) * s, fire, 0.5f + open * 0.5f)
        if (pose.breath) glow(c, hx, hy + 38f * s, (6f + open * 16f) * s, 0xFFFFFFFF.toInt(), open)

        if (hit > 0f) glow(c, cx, cy, 170f * s, 0xFFFFFFFF.toInt(), hit * 0.7f)
    }

    private fun wing(c: Canvas, cx: Float, cy: Float, s: Float, side: Float, flap: Float, body: Int, enraged: Boolean) {
        val sx = cx + side * 26f * s
        val sy = cy - 4f * s
        val tipX = cx + side * 165f * s
        val tipY = cy - (78f + flap * 42f) * s
        val elbowX = cx + side * 84f * s
        val elbowY = cy - (58f + flap * 22f) * s
        // Membrane: shoulder -> elbow -> tip, then scalloped back to the hip.
        path.rewind()
        path.moveTo(sx, sy)
        path.lineTo(elbowX, elbowY)
        path.lineTo(tipX, tipY)
        val pts = 3
        var px = tipX
        var py = tipY
        for (i in 1..pts) {
            val t = i / pts.toFloat()
            val ex = tipX + (cx + side * 34f * s - tipX) * t
            val ey = tipY + (cy + 36f * s - tipY) * t + (1f - t) * 22f * s
            val mx = (px + ex) / 2f - side * 4f * s
            val my = (py + ey) / 2f - 14f * s
            path.quadTo(mx, my, ex, ey)
            px = ex; py = ey
        }
        path.close()
        val mem = if (enraged) 0xFF7A1A10.toInt() else WizardArt.darken(body, 0.15f)
        paint.shader = LinearGradient(sx, sy, tipX, tipY, WizardArt.darken(mem, 0.35f), WizardArt.lighten(mem, 0.1f), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Wing bones (fingers) from the elbow down to the scallops.
        stroke.strokeWidth = 3f * s
        stroke.color = 0xFF2A0808.toInt()
        c.drawLine(sx, sy, elbowX, elbowY, stroke)
        c.drawLine(elbowX, elbowY, tipX, tipY, stroke)
        stroke.strokeWidth = 1.6f * s
        for (i in 1 until pts) {
            val t = i / pts.toFloat()
            val ex = tipX + (cx + side * 34f * s - tipX) * t
            val ey = tipY + (cy + 36f * s - tipY) * t + (1f - t) * 22f * s
            c.drawLine(elbowX, elbowY, ex, ey, stroke)
        }
        // Claw at the elbow.
        paint.color = 0xFFE8DCC0.toInt()
        c.drawCircle(elbowX, elbowY, 2.8f * s, paint)
    }

    /** Portrait for menus: the boss at [cx], [cy] sized to fit roughly 2 * 100 * s. */
    fun portrait(canvas: Canvas, boss: Boss, cx: Float, cy: Float, s: Float, time: Float, fx: EffectLayer? = null) {
        draw(canvas, boss, cx, cy, s, time, 0f, 0f, BossPose(), fx)
    }
}
