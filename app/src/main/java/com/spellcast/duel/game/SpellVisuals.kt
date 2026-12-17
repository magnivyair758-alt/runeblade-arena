package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.fx.FxAssets
import com.spellcast.duel.fx.PK
import com.spellcast.duel.fx.ParticleSystem
import com.spellcast.duel.fx.WizardArt
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The look of the 21 expansion spells: projectiles, trails, explosions, cast moments and the
 * lasting states on a wizard (walls, cages, curses...). Every spell has its own shape and
 * motion, so it stays recognizable whatever color it is given.
 */
class SpellVisuals(private val s: DuelScene) {
    private val add = FxAssets.additive()
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val rect = RectF()
    private val path = Path()
    private val pos = FloatArray(2)
    /** Seconds left of the Time Stop overlay. */
    private var timeStop = 0f
    private var timeStopTotal = 1f

    private fun dp(v: Float) = s.dp(v)
    private fun rnd(v: Float) = (Random.nextFloat() - 0.5f) * 2f * v
    private val fx get() = s.fx
    private val ps get() = s.fx.particles

    private fun spot(side: Side, out: FloatArray) {
        if (side == Side.ME) { out[0] = s.meX; out[1] = s.meY } else { out[0] = s.foeX; out[1] = s.foeY + dp(10f) }
    }

    fun update(dt: Float) {
        timeStop = max(0f, timeStop - dt)
    }

    // ------------------------------------------------------------------
    // Cast moments
    // ------------------------------------------------------------------

    /** Sound, burst and screen moment of casting [spell] (expansion spells only). */
    fun cast(side: Side, spell: Spell, x: Float, y: Float) {
        SoundEngine.playSpell(spell)
        spot(side, pos)
        val cx = pos[0]; val cy = pos[1]
        when (spell) {
            Spell.STONE_WALL -> {
                ps.burst(cx, cy - dp(60f), 60, dp(400f), 0xFFB8875A.toInt(), dp(12f), 0.6f, PK.GLOW, 0xFF6A4A2A.toInt(), dp(900f))
                ps.smoke(cx, cy - dp(40f), 14, dp(40f), 0xFF4A3A2A.toInt(), 1.2f)
                s.screen.shake(dp(8f))
            }
            Spell.DECOY -> {
                ps.burst(cx + dp(70f), cy - dp(30f), 60, dp(300f), spell.color, dp(10f), 0.6f)
                fx.addRing(cx + dp(70f), cy - dp(30f), dp(10f), dp(110f), spell.glow, 0.5f, dp(4f))
            }
            Spell.TIME_STOP -> {
                timeStop = Spell.TIME_STOP_TIME; timeStopTotal = Spell.TIME_STOP_TIME
                s.screen.flash(0xFFFFE6A0.toInt(), 0.5f)
                fx.addText(s.w / 2f, s.h * 0.45f, tr(R.string.spellvisuals_time_stopped), spell.color, dp(44f), 1.3f, vy = 0f)
            }
            Spell.CAGE -> fx.addRing(cx, cy, dp(30f), dp(130f), spell.color, 0.5f, dp(5f))
            Spell.FAMILIAR -> {
                ps.burst(cx - dp(80f), cy - dp(70f), 80, dp(400f), spell.color, dp(10f), 0.7f)
                fx.addText(cx, cy - dp(140f), tr(R.string.spellvisuals_familiar_summoned), spell.glow, dp(24f), 1.1f, pop = false)
            }
            Spell.GRAVITY_WELL -> {
                wellPos(side, pos)
                swirlIn(pos[0], pos[1], spell.color, 140)
                s.screen.shake(dp(5f))
            }
            Spell.BLINK -> {
                ps.sparks(cx, cy - dp(30f), 50, dp(900f), 0xFFFFFFFF.toInt(), dp(2.5f), 0.4f, 0f)
                s.screen.flash(0xFFE8FFF8.toInt(), 0.2f)
            }
            Spell.BUBBLE -> fx.addRing(cx, cy - dp(20f), dp(20f), dp(110f), spell.glow, 0.5f, dp(4f))
            Spell.SANDSTORM -> repeat(120) {
                ps.spawn(PK.GLOW, cx + rnd(s.w * 0.4f), cy + rnd(dp(60f)), dp(500f) * (if (Random.nextBoolean()) 1f else -1f), -dp(60f) + rnd(dp(60f)),
                    1.0f, dp(10f), dp(3f), spell.color, 0xFF8A6A3A.toInt(), 0.8f, 0f)
            }
            Spell.NOVA -> {
                s.screen.flash(0xFFFFF4C0.toInt(), 0.6f)
                s.screen.shake(dp(8f))
                fx.addText(s.w / 2f, s.h * 0.45f, tr(R.string.spellvisuals_nova), spell.color, dp(60f), 1.2f)
            }
            Spell.BLOOD_PACT, Spell.MANA_MAGNET -> Unit // shown by their effects
            else -> Unit
        }
    }

    // ------------------------------------------------------------------
    // Projectiles
    // ------------------------------------------------------------------

    /** Draws one expansion projectile; returns false for spells it doesn't know. */
    fun drawShot(canvas: Canvas, p: Projectile, spell: Spell, x: Float, y: Float, k: Float): Boolean {
        val t = s.time
        when (spell) {
            Spell.EARTHQUAKE -> {
                // A rolling ground wave: a cracked rock ridge with dust.
                WizardArt.glowSprite(canvas, x, y, dp(70f) * k, spell.color, 0.45f)
                paint.color = 0xFF4A3420.toInt()
                for (i in 0 until 5) {
                    val a = t * 6f + i * 1.26f
                    val r = dp(18f) * k
                    val px = x + cos(a) * r; val py = y + sin(a) * r * 0.5f
                    canvas.save(); canvas.rotate(a * 40f, px, py)
                    canvas.drawRect(px - dp(7f) * k, py - dp(6f) * k, px + dp(7f) * k, py + dp(6f) * k, paint)
                    canvas.restore()
                }
                stroke.strokeWidth = dp(2f)
                stroke.color = 0xFFFFB050.toInt()
                canvas.drawLine(x - dp(22f) * k, y, x - dp(6f) * k, y - dp(6f) * k, stroke)
                canvas.drawLine(x - dp(6f) * k, y - dp(6f) * k, x + dp(20f) * k, y + dp(4f) * k, stroke)
            }
            Spell.POISON_CLOUD -> {
                for (i in 0 until 6) {
                    val a = t * 2.2f + i * 1.05f
                    val r = dp(16f + 6f * sin(t * 3f + i)) * k
                    WizardArt.glowSprite(canvas, x + cos(a) * r, y + sin(a) * r * 0.7f, dp(26f) * k, if (i % 2 == 0) spell.color else 0xFF3A8A2A.toInt(), 0.6f)
                }
                WizardArt.glowSprite(canvas, x, y, dp(18f) * k, spell.glow, 0.8f)
            }
            Spell.SHADOW_BOLT -> {
                WizardArt.glowSprite(canvas, x, y, dp(60f) * k, spell.color, 0.6f)
                paint.color = 0xFF14081E.toInt()
                canvas.drawCircle(x, y, dp(11f) * k, paint)
                addStroke.strokeWidth = dp(2f)
                addStroke.color = ParticleSystem.withAlpha(spell.glow, 0.9f)
                canvas.drawCircle(x, y, dp(11f) * k, addStroke)
                // A dark arrowhead pointing at the target.
                val dir = if (p.from == Side.ME) -1f else 1f
                path.rewind()
                path.moveTo(x, y + dir * dp(26f) * k)
                path.lineTo(x - dp(9f) * k, y + dir * dp(8f) * k)
                path.lineTo(x + dp(9f) * k, y + dir * dp(8f) * k)
                path.close()
                paint.color = 0xFF3A1A5A.toInt()
                canvas.drawPath(path, paint)
            }
            Spell.LIGHT_BEAM -> {
                val sx = if (p.from == Side.ME) s.meX else s.foeX
                val sy = if (p.from == Side.ME) s.meY - dp(20f) else s.foeY
                addStroke.strokeWidth = dp(22f) * k
                addStroke.color = ParticleSystem.withAlpha(spell.color, 0.35f)
                canvas.drawLine(sx, sy, x, y, addStroke)
                addStroke.strokeWidth = dp(6f) * k
                addStroke.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.95f)
                canvas.drawLine(sx, sy, x, y, addStroke)
                WizardArt.glowSprite(canvas, x, y, dp(60f) * k, spell.color, 0.9f)
            }
            Spell.THORNS -> {
                // A spiky green bramble ball.
                WizardArt.glowSprite(canvas, x, y, dp(46f) * k, spell.color, 0.45f)
                stroke.strokeWidth = dp(2.5f) * k
                stroke.color = 0xFF2E7A2A.toInt()
                for (i in 0 until 8) {
                    val a = t * 3f + i * (PI / 4).toFloat()
                    canvas.drawLine(x + cos(a) * dp(6f) * k, y + sin(a) * dp(6f) * k, x + cos(a) * dp(20f) * k, y + sin(a) * dp(20f) * k, stroke)
                }
                paint.color = 0xFF3E9A36.toInt()
                canvas.drawCircle(x, y, dp(9f) * k, paint)
            }
            Spell.LAVA_BURST -> {
                val grow = 0.8f + 0.4f * p.progress
                WizardArt.glowSprite(canvas, x, y, dp(100f) * grow * k, 0xFFFF3A10.toInt(), 0.6f)
                paint.color = 0xFF3A160A.toInt()
                canvas.drawCircle(x, y, dp(24f) * grow * k, paint)
                stroke.strokeWidth = dp(2.5f)
                stroke.color = 0xFFFFA030.toInt()
                for (i in 0 until 4) {
                    val a = i * 1.57f + t
                    canvas.drawLine(x, y, x + cos(a) * dp(20f) * grow * k, y + sin(a) * dp(20f) * grow * k, stroke)
                }
                WizardArt.glowSprite(canvas, x, y, dp(14f) * grow * k, 0xFFFFD060.toInt(), 0.9f)
            }
            Spell.CURSE -> {
                WizardArt.glowSprite(canvas, x, y, dp(56f) * k, spell.color, 0.55f)
                // A ring of three orbiting runes around a dark eye.
                for (i in 0 until 3) {
                    val a = t * 5f + i * 2.094f
                    WizardArt.glowSprite(canvas, x + cos(a) * dp(20f) * k, y + sin(a) * dp(20f) * k, dp(12f) * k, spell.glow, 0.9f)
                }
                paint.color = 0xFF1A0624.toInt()
                canvas.drawOval(x - dp(10f) * k, y - dp(6f) * k, x + dp(10f) * k, y + dp(6f) * k, paint)
                paint.color = spell.glow
                canvas.drawCircle(x, y, dp(3f) * k, paint)
            }
            Spell.NOVA -> {
                val grow = 0.6f + 0.8f * p.progress
                WizardArt.glowSprite(canvas, x, y, dp(150f) * grow * k, spell.color, 0.6f)
                addStroke.strokeWidth = dp(3f)
                for (i in 0 until 12) {
                    val a = t * 1.5f + i * (PI / 6).toFloat()
                    val r = dp(if (i % 2 == 0) 60f else 38f) * grow * k
                    addStroke.color = ParticleSystem.withAlpha(if (i % 2 == 0) 0xFFFFFFFF.toInt() else spell.color, 0.85f)
                    canvas.drawLine(x, y, x + cos(a) * r, y + sin(a) * r, addStroke)
                }
                WizardArt.glowSprite(canvas, x, y, dp(30f) * grow * k, 0xFFFFFFFF.toInt(), 1f)
            }
            Spell.FAMILIAR -> {
                WizardArt.glowSprite(canvas, x, y, dp(30f) * k, spell.color, 0.8f)
                WizardArt.glowSprite(canvas, x, y, dp(10f) * k, 0xFFFFFFFF.toInt(), 1f)
            }
            else -> return false
        }
        return true
    }

    /** Particles behind an expansion projectile; returns false for spells it doesn't know. */
    fun trail(spell: Spell, x: Float, y: Float, n: Int, k: Float): Boolean {
        when (spell) {
            Spell.EARTHQUAKE -> repeat(n) {
                if (Random.nextFloat() < 0.5f) ps.spawn(PK.SMOKE, x + rnd(dp(20f)), y + rnd(dp(10f)), rnd(dp(40f)), -dp(30f), 0.7f, dp(10f), dp(26f), 0xFF5A4630.toInt(), 0xFF5A4630.toInt(), 1f, 0f)
                else ps.spawn(PK.SPARK, x + rnd(dp(14f)), y, rnd(dp(160f)), -dp(200f), 0.4f, dp(3f), dp(1f), 0xFFFFC080.toInt(), 0xFF8A5A2A.toInt(), 1f, dp(900f))
            }
            Spell.POISON_CLOUD -> repeat(max(1, n / 2)) {
                ps.spawn(PK.GLOW, x + rnd(dp(18f) * k), y + rnd(dp(18f) * k), rnd(dp(30f)), rnd(dp(30f)), 0.9f, dp(16f) * k, dp(6f), 0xFF8CE04A.toInt(), 0xFF2A6A1A.toInt(), 0.8f, 0f)
            }
            Spell.SHADOW_BOLT -> repeat(n) {
                ps.spawn(PK.SMOKE, x + rnd(dp(8f)), y + rnd(dp(8f)), rnd(dp(20f)), rnd(dp(20f)), 0.5f, dp(8f) * k, dp(18f) * k, 0xFF1A0A2A.toInt(), 0xFF1A0A2A.toInt(), 1f, 0f)
            }
            Spell.LIGHT_BEAM -> if (Random.nextFloat() < 0.6f) ps.sparks(x, y, 3, dp(400f), 0xFFFFFFFF.toInt(), dp(2f), 0.25f, 0f)
            Spell.THORNS -> if (Random.nextFloat() < 0.5f) {
                ps.spawn(PK.GLOW, x + rnd(dp(10f)), y + rnd(dp(10f)), rnd(dp(30f)), dp(40f), 0.6f, dp(6f), dp(2f), 0xFF7BE05A.toInt(), 0xFF2E7A2A.toInt(), 0.5f, dp(200f))
            }
            Spell.LAVA_BURST -> repeat(n) {
                ps.spawn(PK.FIRE, x + rnd(dp(18f) * k), y + rnd(dp(18f) * k), rnd(dp(50f)), -dp(60f), 0.6f, dp(20f) * k, dp(4f), 0xFFFFB040.toInt(), 0xFFFF2A0A.toInt(), 1.2f, -dp(30f))
                if (Random.nextFloat() < 0.2f) ps.smoke(x, y, 1, dp(24f), 0xFF2A140A.toInt(), 1.2f)
                if (Random.nextFloat() < 0.15f) ps.spawn(PK.GLOW, x, y, rnd(dp(120f)), -dp(150f), 0.8f, dp(6f), dp(3f), 0xFFFF6A10.toInt(), 0xFF3A160A.toInt(), 0.2f, dp(900f))
            }
            Spell.CURSE -> if (Random.nextFloat() < 0.6f) {
                ps.spawn(PK.GLOW, x + rnd(dp(12f)), y + rnd(dp(12f)), 0f, dp(30f), 0.7f, dp(10f), dp(2f), 0xFF9A2AC8.toInt(), 0xFF2A0A3A.toInt(), 0.5f, 0f)
            }
            Spell.NOVA -> repeat(n) {
                ps.spawn(PK.GLOW, x + rnd(dp(24f)), y + rnd(dp(24f)), rnd(dp(80f)), rnd(dp(80f)), 0.6f, dp(14f), dp(3f), 0xFFFFFFFF.toInt(), 0xFFFFD27A.toInt(), 1f, 0f)
            }
            Spell.FAMILIAR -> if (Random.nextFloat() < 0.6f) {
                ps.spawn(PK.GLOW, x + rnd(dp(6f)), y + rnd(dp(6f)), 0f, 0f, 0.35f, dp(8f), dp(2f), 0xFF6CE0FF.toInt(), 0xFF6CE0FF.toInt(), 0f, 0f)
            }
            else -> return false
        }
        return true
    }

    /** The explosion of an expansion attack; returns false for spells it doesn't know. */
    fun hitBurst(spell: Spell, x: Float, y: Float, k: Float): Boolean {
        when (spell) {
            Spell.EARTHQUAKE -> {
                ps.burst(x, y, (90 * k).toInt(), dp(500f), 0xFFB8875A.toInt(), dp(14f), 0.7f, PK.GLOW, 0xFF4A3420.toInt(), dp(1200f))
                ps.smoke(x, y, (16 * k).toInt(), dp(40f), 0xFF5A4630.toInt(), 1.3f)
                repeat(5) { val a = Random.nextFloat() * 6.283f; fx.addBolt(x, y, x + cos(a) * dp(120f), y + sin(a) * dp(40f), 0xFFFFB050.toInt(), 0.35f, dp(2.5f), dp(14f)) }
                s.screen.shake(dp(22f))
            }
            Spell.POISON_CLOUD -> {
                ps.burst(x, y, (90 * k).toInt(), dp(260f), 0xFF8CE04A.toInt(), dp(18f), 1.2f, PK.GLOW, 0xFF2A6A1A.toInt())
                ps.smoke(x, y, 10, dp(40f), 0xFF2A4A1A.toInt(), 1.5f)
            }
            Spell.SHADOW_BOLT -> {
                ps.burst(x, y, (90 * k).toInt(), dp(400f), 0xFF8A5CC8.toInt(), dp(14f), 0.7f)
                ps.smoke(x, y, 14, dp(36f), 0xFF14081E.toInt(), 1.1f)
                fx.addRing(x, y, dp(10f), dp(150f), 0xFF5A2A8A.toInt(), 0.5f, dp(8f))
            }
            Spell.LIGHT_BEAM -> {
                ps.sparks(x, y, (80 * k).toInt(), dp(1200f), 0xFFFFFFFF.toInt(), dp(2.5f), 0.4f)
                fx.addRing(x, y, dp(10f), dp(170f), 0xFFFFF0A0.toInt(), 0.4f, dp(6f))
                s.screen.flash(0xFFFFF8D0.toInt(), 0.5f)
            }
            Spell.THORNS -> {
                repeat(10) {
                    val a = Random.nextFloat() * 6.283f
                    fx.addBolt(x, y + dp(20f), x + cos(a) * dp(90f), y + dp(20f) + sin(a) * dp(40f), 0xFF3E9A36.toInt(), 0.6f, dp(3f), dp(10f))
                }
                ps.burst(x, y, 50, dp(300f), 0xFF7BE05A.toInt(), dp(10f), 0.6f)
            }
            Spell.LAVA_BURST -> {
                ps.burst(x, y, (260 * k).toInt(), dp(800f), 0xFFFFB040.toInt(), dp(22f), 1.2f, PK.FIRE, 0xFFFF2010.toInt(), -dp(40f))
                ps.burst(x, y, 40, dp(500f), 0xFFFF6A10.toInt(), dp(8f), 1.2f, PK.GLOW, 0xFF3A160A.toInt(), dp(1400f))
                ps.smoke(x, y, 24, dp(60f), 0xFF2A140A.toInt(), 1.8f)
                fx.addRing(x, y, dp(20f), dp(260f), 0xFFFF4A1A.toInt(), 0.6f, dp(12f))
                s.screen.shake(dp(30f))
                s.screen.flash(0xFFFF7030.toInt(), 0.6f)
            }
            Spell.CURSE -> {
                ps.burst(x, y, 70, dp(300f), 0xFF9A2AC8.toInt(), dp(12f), 0.8f)
                fx.addRing(x, y, dp(60f), dp(10f), 0xFFE08AFF.toInt(), 0.6f, dp(5f))
            }
            Spell.NOVA -> {
                ps.burst(x, y, (420 * k).toInt(), dp(1300f), 0xFFFFFFFF.toInt(), dp(24f), 1.4f, PK.GLOW, 0xFFFFD27A.toInt())
                ps.sparks(x, y, 160, dp(2000f), 0xFFFFF4C0.toInt(), dp(4f), 1.0f, 0f)
                fx.addRing(x, y, dp(30f), s.w * 0.9f, 0xFFFFF4C0.toInt(), 0.9f, dp(16f))
                fx.addRing(x, y, dp(10f), s.w * 0.5f, 0xFFFFFFFF.toInt(), 0.6f, dp(8f))
                s.screen.shake(dp(45f))
                s.screen.flash(0xFFFFFFFF.toInt(), 0.9f)
            }
            Spell.FAMILIAR -> ps.burst(x, y, 24, dp(220f), 0xFF6CE0FF.toInt(), dp(8f), 0.4f)
            else -> return false
        }
        SoundEngine.playImpact(spell)
        return true
    }

    // ------------------------------------------------------------------
    // Lasting states
    // ------------------------------------------------------------------

    /** Where a Gravity Well opens: between the caster and the enemy, near the caster. */
    private fun wellPos(side: Side, out: FloatArray) {
        out[0] = s.w / 2f
        out[1] = if (side == Side.ME) s.meY - (s.meY - s.foeY) * 0.3f else s.foeY + (s.meY - s.foeY) * 0.3f
    }

    private fun swirlIn(x: Float, y: Float, c: Int, n: Int) {
        repeat(n) {
            val a = Random.nextFloat() * 6.283f
            val r = dp(60f + Random.nextFloat() * 90f)
            val life = 0.6f
            ps.spawn(PK.GLOW, x + cos(a) * r, y + sin(a) * r * 0.5f, -cos(a) * r / life - sin(a) * dp(200f), -sin(a) * r * 0.5f / life + cos(a) * dp(100f),
                life, dp(8f), dp(2f), c, c, 0f, 0f)
        }
    }

    /** Walls, cages, decoys, bubbles, roots, curses and familiars on a wizard. */
    fun drawStates(canvas: Canvas, side: Side) {
        val wz = s.engine.wizard(side)
        spot(side, pos)
        val x = pos[0]; val y = pos[1]
        val me = side == Side.ME
        val t = s.time
        val wide = if (me) s.w * 0.38f else dp(95f)
        if (wz.gravity > 0f) {
            wellPos(side, pos)
            val a = min(1f, wz.gravity / 0.3f)
            val c = Spell.GRAVITY_WELL.color
            addStroke.strokeWidth = dp(3f)
            for (k in 0 until 5) {
                val r = dp(20f + k * 14f)
                rect.set(pos[0] - r, pos[1] - r * 0.45f, pos[0] + r, pos[1] + r * 0.45f)
                addStroke.color = ParticleSystem.withAlpha(if (k % 2 == 0) c else Spell.GRAVITY_WELL.glow, 0.7f * a)
                canvas.drawArc(rect, (t * (300f + k * 60f)) % 360f, 220f, false, addStroke)
            }
            paint.color = ParticleSystem.withAlpha(0xFF0A0418.toInt(), 0.9f * a)
            canvas.drawOval(pos[0] - dp(16f), pos[1] - dp(7f), pos[0] + dp(16f), pos[1] + dp(7f), paint)
            if (Random.nextFloat() < 0.5f) swirlIn(pos[0], pos[1], c, 2)
        }
        if (wz.wall > 0f && wz.wallCharges > 0) {
            // Rows of stone blocks in front of the wizard; cracks show lost charges.
            val a = min(1f, wz.wall / 0.3f)
            val wy = if (me) y - dp(120f) else y + dp(62f)
            val half = if (me) s.w * 0.42f else dp(90f)
            val bh = dp(if (me) 16f else 12f)
            val rows = 3
            for (r in 0 until rows) {
                val by = wy - r * bh
                val bw = bh * 2.2f
                var bx = s.w / 2f - half + (if (r % 2 == 1) bw / 2f else 0f) - (if (me) 0f else s.w / 2f - x)
                val end = x + half
                while (bx < end) {
                    val shade = if ((bx / bw).toInt() % 2 == 0) 0xFF8A6A48.toInt() else 0xFF7A5C3E.toInt()
                    paint.color = ParticleSystem.withAlpha(shade, a)
                    canvas.drawRect(bx + dp(1f), by - bh + dp(1f), min(end, bx + bw) - dp(1f), by - dp(1f), paint)
                    bx += bw
                }
            }
            if (wz.wallCharges < Spell.WALL_CHARGES) {
                stroke.strokeWidth = dp(2f)
                stroke.color = ParticleSystem.withAlpha(0xFF2A1A0A.toInt(), a)
                canvas.drawLine(x - dp(30f), wy - bh * 3, x + dp(10f), wy - bh, stroke)
                canvas.drawLine(x + dp(10f), wy - bh, x - dp(6f), wy, stroke)
            }
        }
        if (wz.decoy > 0f) {
            val a = min(1f, wz.decoy / 0.3f) * (0.55f + 0.15f * sin(t * 5f))
            val dx = x + (if (me) dp(90f) else dp(80f))
            val dy = y - (if (me) dp(50f) else dp(0f))
            WizardArt.glowSprite(canvas, dx, dy, dp(70f), Spell.DECOY.color, 0.35f * a)
            paint.color = ParticleSystem.withAlpha(Spell.DECOY.color, 0.35f * a)
            canvas.drawOval(dx - dp(22f), dy - dp(50f), dx + dp(22f), dy + dp(40f), paint)
            canvas.drawCircle(dx, dy - dp(62f), dp(14f), paint)
        }
        if (wz.blink > 0f) {
            addStroke.strokeWidth = dp(2f)
            addStroke.color = ParticleSystem.withAlpha(Spell.BLINK.glow, 0.8f * min(1f, wz.blink / 0.3f))
            for (i in 0 until 3) canvas.drawCircle(x, y - dp(20f), dp(40f + i * 18f) + dp(6f) * sin(t * 20f + i), addStroke)
        }
        if (wz.cage > 0f || wz.caged != null) {
            val held = wz.caged
            val c = Spell.CAGE.color
            val cy = if (me) y - dp(150f) else y + dp(70f)
            val r = dp(if (me) 46f else 34f)
            stroke.strokeWidth = dp(3f)
            stroke.color = ParticleSystem.withAlpha(c, if (held != null) 1f else 0.5f + 0.3f * sin(t * 8f))
            rect.set(x - r, cy - r * 1.3f, x + r, cy + r * 0.3f)
            canvas.drawArc(rect, 180f, 180f, false, stroke)
            for (i in 0..4) {
                val bx = x - r + i * r / 2f
                val top = cy - r * 0.5f - (r * 0.75f) * sin((i / 4f) * PI.toFloat())
                canvas.drawLine(bx, top, bx, cy + r * 0.3f, stroke)
            }
            canvas.drawLine(x - r, cy + r * 0.3f, x + r, cy + r * 0.3f, stroke)
            if (held != null) {
                WizardArt.glowSprite(canvas, x, cy - r * 0.3f, r * 0.9f, held.spell.color, 0.6f + 0.3f * sin(t * 10f))
                fx.particles.let { if (Random.nextFloat() < 0.2f) it.sparks(x, cy - r * 0.3f, 2, dp(200f), held.spell.glow, dp(1.5f), 0.3f, 0f) }
            }
        }
        if (wz.guard > 0f) {
            val a = min(1f, wz.guard / 0.4f)
            val r = if (me) dp(70f) else dp(70f)
            val by = y - dp(30f)
            add.color = ParticleSystem.withAlpha(Spell.BUBBLE.color, 0.12f * a)
            canvas.drawCircle(x, by, r, add)
            addStroke.strokeWidth = dp(2f)
            addStroke.color = ParticleSystem.withAlpha(Spell.BUBBLE.glow, 0.7f * a)
            canvas.drawCircle(x, by, r, addStroke)
            WizardArt.glowSprite(canvas, x - r * 0.4f, by - r * 0.45f, dp(14f), 0xFFFFFFFF.toInt(), 0.7f * a)
        }
        if (wz.rooted > 0f) {
            stroke.strokeWidth = dp(3f)
            stroke.color = 0xFF2E7A2A.toInt()
            val gy = if (me) y + dp(14f) else y + dp(70f)
            for (i in 0 until 6) {
                val bx = x - wide + i * wide * 2f / 5f
                val hgt = dp(26f + 10f * sin(t * 2f + i))
                canvas.drawLine(bx, gy, bx + dp(8f) * sin(t + i), gy - hgt, stroke)
                canvas.drawLine(bx + dp(4f) * sin(t + i), gy - hgt * 0.5f, bx + dp(12f), gy - hgt * 0.7f, stroke)
            }
        }
        if (wz.cursed > 0f) {
            val sy = if (me) y - dp(170f) else y - dp(110f)
            addStroke.strokeWidth = dp(2.5f)
            addStroke.color = ParticleSystem.withAlpha(Spell.CURSE.color, 0.85f)
            canvas.save(); canvas.rotate(t * 60f, x, sy)
            path.rewind()
            for (i in 0..5) {
                val a = -PI / 2 + i * 4 * PI / 5
                val px = x + (dp(18f) * cos(a)).toFloat(); val py = sy + (dp(18f) * sin(a)).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            canvas.drawPath(path, addStroke)
            canvas.restore()
            WizardArt.glowSprite(canvas, x, sy, dp(30f), Spell.CURSE.color, 0.4f)
        }
        if (wz.venom > 0f && Random.nextFloat() < 0.3f) {
            ps.spawn(PK.GLOW, x + rnd(wide), y + dp(10f), rnd(dp(10f)), -dp(60f), 0.9f, dp(10f), dp(4f), 0xFF8CE04A.toInt(), 0xFF2A6A1A.toInt(), 0.2f, 0f)
        }
        if (wz.familiar > 0f) {
            // A little winged spirit hovering beside its summoner.
            val fx0 = x + (if (me) -dp(110f) else -dp(90f))
            val fy0 = y - (if (me) dp(90f) else dp(10f)) + dp(8f) * sin(t * 4f)
            WizardArt.glowSprite(canvas, fx0, fy0, dp(40f), Spell.FAMILIAR.color, 0.5f)
            paint.color = 0xFFE0FAFF.toInt()
            canvas.drawCircle(fx0, fy0, dp(8f), paint)
            addStroke.strokeWidth = dp(2f)
            addStroke.color = ParticleSystem.withAlpha(Spell.FAMILIAR.color, 0.9f)
            val flap = dp(10f) * (0.6f + 0.4f * sin(t * 18f))
            canvas.drawLine(fx0 - dp(6f), fy0, fx0 - dp(18f), fy0 - flap, addStroke)
            canvas.drawLine(fx0 + dp(6f), fy0, fx0 + dp(18f), fy0 - flap, addStroke)
        }
        if (wz.sandstorm > 0f && Random.nextFloat() < 0.6f) {
            ps.spawn(PK.GLOW, x + rnd(wide), y - dp(40f) + rnd(dp(60f)), dp(300f) * (if (Random.nextBoolean()) 1f else -1f), 0f,
                0.6f, dp(8f), dp(3f), Spell.SANDSTORM.color, 0xFF8A6A3A.toInt(), 0.5f, 0f)
        }
    }

    /** Screen-wide moments: the frozen clock of Time Stop. */
    fun drawOverlays(canvas: Canvas) {
        if (timeStop > 0f) {
            val a = min(1f, timeStop / 0.3f) * min(1f, (timeStopTotal - timeStop + 0.05f) / 0.15f)
            add.color = ParticleSystem.withAlpha(0xFFFFD27A.toInt(), 0.08f * a)
            canvas.drawRect(0f, 0f, s.w.toFloat(), s.h.toFloat(), add)
            val cx = s.w / 2f; val cy = s.h * 0.5f; val r = min(s.w, s.h) * 0.3f
            addStroke.strokeWidth = dp(3f)
            addStroke.color = ParticleSystem.withAlpha(0xFFFFE6A0.toInt(), 0.5f * a)
            canvas.drawCircle(cx, cy, r, addStroke)
            for (i in 0 until 12) {
                val ang = i * PI / 6
                canvas.drawLine(cx + (cos(ang) * r * 0.88f).toFloat(), cy + (sin(ang) * r * 0.88f).toFloat(), cx + (cos(ang) * r).toFloat(), cy + (sin(ang) * r).toFloat(), addStroke)
            }
            addStroke.strokeWidth = dp(5f)
            canvas.drawLine(cx, cy, cx, cy - r * 0.7f, addStroke)
            canvas.drawLine(cx, cy, cx + r * 0.45f, cy, addStroke)
        }
    }

    // ------------------------------------------------------------------
    // Outcomes and effects
    // ------------------------------------------------------------------

    /** Impacts with an expansion outcome (wall, dodge, decoy, cage). */
    fun outcome(e: GameEvent.Impact, x: Float, y: Float) {
        val onMe = e.target == Side.ME
        when (e.outcome) {
            Outcome.WALL -> {
                ps.burst(x, y - dp(60f), 60, dp(400f), 0xFFB8875A.toInt(), dp(12f), 0.6f, PK.GLOW, 0xFF4A3420.toInt(), dp(1200f))
                ps.smoke(x, y - dp(60f), 10, dp(30f), 0xFF5A4630.toInt(), 1f)
                if (e.damage > 0f) {
                    fx.addText(x, y - dp(90f), tr(R.string.spellvisuals_the_wall_was_smashed), 0xFFE8D0A8.toInt(), dp(28f), 1.2f)
                    s.screen.shake(dp(16f))
                } else fx.addText(x, y - dp(90f), tr(R.string.spellvisuals_stopped_by_the_wall), 0xFFE8D0A8.toInt(), dp(28f), 1.0f)
                SoundEngine.playSpell(Spell.STONE_WALL, 0.7f, 1.3f)
            }
            Outcome.DODGE -> {
                ps.sparks(x, y, 40, dp(900f), 0xFFFFFFFF.toInt(), dp(2f), 0.35f, 0f)
                fx.addText(x, y - dp(80f), tr(R.string.spellvisuals_dodged), Spell.BLINK.glow, dp(30f), 1.0f)
                SoundEngine.playSpell(Spell.BLINK, 0.7f)
            }
            Outcome.DECOY -> {
                val dx = x + dp(80f)
                ps.burst(dx, y - dp(30f), 90, dp(500f), Spell.DECOY.color, dp(12f), 0.7f)
                fx.addRing(dx, y - dp(30f), dp(10f), dp(150f), Spell.DECOY.glow, 0.5f, dp(6f))
                fx.addText(dx, y - dp(100f), tr(R.string.spellvisuals_the_decoy_absorbed_it), Spell.DECOY.glow, dp(28f), 1.1f)
                SoundEngine.playSpell(Spell.DECOY, 0.8f, 1.4f)
            }
            Outcome.CAUGHT -> {
                fx.addRing(x, y - dp(40f), dp(60f), dp(10f), Spell.CAGE.color, 0.4f, dp(5f))
                fx.addText(x, y - dp(110f), if (onMe) tr(R.string.spellvisuals_trapped_cast_cage_again_to_throw_it) else tr(R.string.spellvisuals_caught_in_the_cage), Spell.CAGE.glow, dp(if (onMe) 20f else 26f), 1.4f, pop = !onMe)
                SoundEngine.playSpell(Spell.CAGE, 0.8f)
            }
            else -> Unit
        }
    }

    /** Status moments of the expansion spells. Returns false for effects it doesn't handle. */
    fun effect(e: GameEvent.Effect): Boolean {
        spot(e.side, pos)
        val x = pos[0]; val y = pos[1]
        val onMe = e.side == Side.ME
        val ty = y + (if (onMe) -dp(120f) else dp(70f))
        when (e.fx) {
            Fx.ROOT -> fx.addText(x, ty, tr(R.string.spellvisuals_roots_casting_is_slow), Spell.THORNS.glow, dp(22f), 1.4f, pop = false)
            Fx.CURSE -> fx.addText(x, ty, tr(R.string.spellvisuals_curse_20_damage), Spell.CURSE.glow, dp(24f), 1.4f)
            Fx.VENOM -> fx.addText(x, ty, tr(R.string.spellvisuals_poisoned), Spell.POISON_CLOUD.glow, dp(24f), 1.1f, pop = false)
            Fx.GUARDED -> {
                fx.addRing(x, y - dp(30f), dp(70f), dp(140f), Spell.BUBBLE.glow, 0.5f, dp(4f))
                fx.addText(x, ty, tr(R.string.spellvisuals_the_bubble_protected_you), Spell.BUBBLE.glow, dp(24f), 1.2f)
                SoundEngine.playSpell(Spell.BUBBLE, 0.7f, 1.3f)
            }
            Fx.MANA_STOLEN -> {
                spot(e.side.other, pos)
                val tx = pos[0]; val tyy = pos[1]
                repeat(80) {
                    val life = 0.55f + Random.nextFloat() * 0.2f
                    val sx = x + rnd(dp(50f)); val sy = y + rnd(dp(30f))
                    ps.spawn(PK.GLOW, sx, sy, (tx - sx) / life, (tyy - sy) / life, life, dp(9f), dp(3f), Spell.MANA_MAGNET.glow, 0xFF3A4BCF.toInt(), 0f, 0f)
                }
                if (e.amount >= 1f) fx.addText(x, ty, tr(R.string.spellvisuals_x_mana, e.amount.toInt()), 0xFF8FA8FF.toInt(), dp(24f), 1.2f)
            }
            Fx.TIME_STOP -> Unit // the cast shows it
            Fx.CRUSHED -> e.p?.let { p ->
                s.projectilePos(p, pos)
                ps.burst(pos[0], pos[1], 40, dp(250f), Spell.GRAVITY_WELL.glow, dp(10f), 0.4f)
                fx.addText(pos[0], pos[1] - dp(30f), tr(R.string.spellvisuals_crushed), Spell.GRAVITY_WELL.glow, dp(20f), 0.8f, pop = false)
            }
            Fx.PACT -> {
                ps.burst(x, y - dp(20f), 90, dp(400f), Spell.BLOOD_PACT.color, dp(12f), 0.8f, PK.GLOW, 0xFF3A0A10.toInt())
                fx.addText(x, ty, tr(R.string.spellvisuals_x_x_mana, e.amount.toInt(), Spell.PACT_MANA.toInt()), Spell.BLOOD_PACT.glow, dp(22f), 1.3f, pop = false)
                if (onMe) s.screen.flash(0xFF8A0A1A.toInt(), 0.35f)
            }
            Fx.CAGE_EMPTY -> fx.addText(x, ty, tr(R.string.spellvisuals_the_trapped_spell_faded), Spell.CAGE.glow, dp(18f), 1.0f, pop = false)
            else -> return false
        }
        return true
    }

    /** Hidden enemy projectiles under a Sandstorm: only a faint swirl of sand shows. */
    fun drawConcealed(canvas: Canvas, x: Float, y: Float) {
        WizardArt.glowSprite(canvas, x, y, dp(40f), Spell.SANDSTORM.color, 0.18f)
        if (Random.nextFloat() < 0.3f) ps.spawn(PK.GLOW, x + rnd(dp(30f)), y + rnd(dp(30f)), rnd(dp(60f)), rnd(dp(30f)), 0.5f, dp(6f), dp(2f),
            Spell.SANDSTORM.color, 0xFF8A6A3A.toInt(), 0.5f, 0f)
    }

    @Suppress("unused")
    private fun angle(x0: Float, y0: Float, x1: Float, y1: Float) = atan2(y1 - y0, x1 - x0)
}
