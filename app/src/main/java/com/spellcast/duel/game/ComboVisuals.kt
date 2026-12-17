package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.fx.FxAssets
import com.spellcast.duel.fx.PK
import com.spellcast.duel.fx.ParticleSystem
import com.spellcast.duel.fx.WizardArt
import kotlin.math.roundToInt
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * The look of the expansion's combos: the moment a combo fires (both spells' colors flying in
 * and merging), its shots (echoes, fusions, ambushes, shards, the future meteor, the tsunami)
 * and its blasts. Signature combos get their own motif; generated ones are drawn from their
 * two spells, so every pair looks like a blend of the spells that made it.
 */
class ComboVisuals(private val s: DuelScene) {
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    private fun dp(v: Float) = s.dp(v)
    private fun rnd(v: Float) = (Random.nextFloat() - 0.5f) * 2f * v
    private val fx get() = s.fx
    private val ps get() = s.fx.particles
    private val w get() = s.w.toFloat()
    private val h get() = s.h.toFloat()

    private fun spot(side: Side, out: FloatArray) {
        if (side == Side.ME) { out[0] = s.meX; out[1] = s.meY } else { out[0] = s.foeX; out[1] = s.foeY + dp(10f) }
    }

    private val pos = FloatArray(2)

    // ------------------------------------------------------------------
    // The moment a combo fires
    // ------------------------------------------------------------------

    /**
     * The burst of an expansion pair combo at the title ([cx], [cy]), with the caster at
     * ([sx], [sy]) and the target at ([tx], [ty]).
     */
    fun burst(c: Combo, cx: Float, cy: Float, sx: Float, sy: Float, tx: Float, ty: Float) {
        val (x, y) = c.spells
        // The two spells fly in from both sides and merge into the combo's color.
        for ((i, sp) in listOf(x, y).withIndex()) {
            val dir = if (i == 0) -1f else 1f
            val fly = n(46)
            repeat(fly) {
                val t = it / fly.toFloat()
                val px = cx + dir * w * (0.45f + 0.1f * Random.nextFloat())
                val py = cy + rnd(dp(50f))
                ps.spawn(PK.GLOW, px, py, (cx - px) / 0.45f, (cy - py) / 0.45f, 0.45f, dp(12f) * (1f - t * 0.5f), dp(3f), sp.color, sp.glow, 0f, 0f)
            }
        }
        ps.burst(cx, cy, n(90), dp(600f), c.glow, dp(14f), 0.8f, PK.GLOW, c.color)
        if (ComboMotif.applies(c)) motif(c, cx, cy, sx, sy, tx, ty)
        ps.sparks(cx, cy, n(50), dp(1100f), ParticleSystem.lerpColor(x.glow, y.glow, 0.5f), dp(2.5f), 0.6f, 0f)
        when (c.recipe) {
            Combo.Recipe.FUSION, Combo.Recipe.STRIKE, Combo.Recipe.CHARGED, Combo.Recipe.LEECH, Combo.Recipe.COUNTER, Combo.Recipe.AMBUSH -> {
                fx.addRing(sx, sy - dp(20f), dp(20f), dp(200f), c.color, 0.5f, dp(8f))
            }
            Combo.Recipe.SHELTER, Combo.Recipe.BULWARK, Combo.Recipe.TRAP -> {
                fx.addRing(sx, sy - dp(30f), dp(80f), dp(150f), c.glow, 0.6f, dp(10f))
                fx.addRing(sx, sy - dp(30f), dp(150f), dp(90f), c.color, 0.6f, dp(5f))
            }
            Combo.Recipe.BINDING -> repeat(3) {
                val a = Random.nextFloat() * 6.283f
                fx.addRing(tx + cos(a) * dp(20f), ty + sin(a) * dp(10f), dp(140f), dp(40f), c.color, 0.7f, dp(6f))
            }
            Combo.Recipe.PURIFY, Combo.Recipe.SPRING -> rise(sx, sy + dp(30f), dp(110f), 90, c.color, c.glow)
            Combo.Recipe.SURGE -> stream(tx, ty, sx, sy, c.glow, 50)
            Combo.Recipe.SIGNATURE -> signature(c, cx, cy, sx, sy, tx, ty)
        }
    }

    private fun signature(c: Combo, cx: Float, cy: Float, sx: Float, sy: Float, tx: Float, ty: Float) {
        when (c) {
            Combo.ECLIPSE -> {
                fx.addRing(cx, cy, dp(160f), dp(20f), 0xFF000000.toInt(), 0.8f, dp(40f))
                fx.addRing(cx, cy, dp(60f), dp(260f), Spell.LIGHT_BEAM.glow, 0.7f, dp(6f))
                s.screen.flash(0xFF120818.toInt(), 0.7f)
            }
            Combo.FUTURE_METEOR -> clock(tx, ty - dp(140f), c.color)
            Combo.FOREST_FIRE -> {
                ps.burst(tx, ty + dp(30f), 200, dp(500f), 0xFFFFE070.toInt(), dp(16f), 1.1f, PK.FIRE, 0xFFFF2A10.toInt(), -dp(220f))
                ps.burst(tx, ty + dp(40f), 60, dp(300f), Spell.THORNS.color, dp(10f), 0.8f)
            }
            Combo.GAS_BLAST -> ps.smoke(tx, ty, 18, dp(50f), 0xFF6A8A2A.toInt(), 1.0f)
            Combo.ERUPTION, Combo.VOLCANO -> {
                s.screen.shake(dp(22f))
                ps.smoke(tx, ty + dp(40f), 30, dp(70f), 0xFF2A1A1A.toInt(), 1.6f)
                ps.burst(tx, ty + dp(50f), 160, dp(700f), 0xFFFFB050.toInt(), dp(16f), 1.0f, PK.FIRE, 0xFFFF2A10.toInt(), dp(600f))
            }
            Combo.HOLY_LIGHT, Combo.DAWN -> {
                rise(sx, sy + dp(40f), dp(150f), 150, 0xFFFFF4B0.toInt(), 0xFFFFFFFF.toInt())
                for (i in 0 until 8) {
                    val a = i / 8f * 6.283f
                    fx.addBolt(sx, sy - dp(30f), sx + cos(a) * dp(200f), sy - dp(30f) + sin(a) * dp(200f), 0xFFFFF4B0.toInt(), 0.5f, dp(4f), dp(2f))
                }
                s.screen.flash(0xFFFFF8D0.toInt(), 0.45f)
            }
            Combo.DARK_PACT, Combo.ETERNAL_NIGHT -> {
                stream(sx, sy, tx, ty, 0xFFD81E3A.toInt(), 60)
                s.screen.flash(0xFF2A0818.toInt(), 0.5f)
            }
            Combo.MANA_STORM -> {
                stream(tx, ty, sx, sy, 0xFF7FA8FF.toInt(), 60)
                repeat(4) { fx.addBolt(tx + rnd(dp(90f)), ty - dp(80f), tx + rnd(dp(40f)), ty, 0xFFB8D0FF.toInt(), 0.35f, dp(2.5f)) }
            }
            Combo.DECOY_ARMY, Combo.TRICKSTER -> for (dx in listOf(-1f, 1f, 0f)) {
                ps.burst(sx + dx * dp(110f), sy - dp(20f), 40, dp(200f), Spell.DECOY.color, dp(14f), 0.8f)
                fx.addRing(sx + dx * dp(110f), sy - dp(20f), dp(10f), dp(70f), Spell.DECOY.glow, 0.5f, dp(4f))
            }
            Combo.SPIRIT_STORM, Combo.SPIRIT_HOST -> ring(sx, sy - dp(40f), 70, c.color, c.glow)
            Combo.EVENT_HORIZON, Combo.STAR_COLLAPSE -> {
                repeat(140) {
                    val a = Random.nextFloat() * 6.283f
                    val r = dp(200f + Random.nextFloat() * 220f)
                    ps.spawn(PK.GLOW, sx + cos(a) * r, sy - dp(120f) + sin(a) * r, -cos(a) * r / 0.6f, -sin(a) * r / 0.6f, 0.6f, dp(8f), dp(2f),
                        c.glow, c.color, 0f, 0f)
                }
                clock(sx, sy - dp(120f), Spell.TIME_STOP.color)
                s.screen.flash(0xFF1A0A30.toInt(), 0.5f)
            }
            Combo.GLASS_STORM -> ps.sparks(cx, cy, 120, dp(1200f), 0xFFFFF0D0.toInt(), dp(2.5f), 0.8f, dp(300f))
            Combo.CRYSTAL_PRISON -> {
                for (i in 0 until 6) {
                    val a = i / 6f * 6.283f
                    fx.addBolt(tx + cos(a) * dp(90f), ty + sin(a) * dp(60f), tx, ty - dp(80f), Spell.ICE.glow, 0.6f, dp(3f), dp(2f))
                }
                ps.sparks(tx, ty, 80, dp(800f), 0xFFE0FFFF.toInt(), dp(3f), 0.6f, dp(400f))
            }
            Combo.BUBBLE_SHIELD -> fx.addRing(sx, sy - dp(30f), dp(40f), dp(150f), Spell.BUBBLE.glow, 0.8f, dp(6f))
            Combo.SUPERNOVA -> {
                s.screen.flash(0xFFFFFFFF.toInt(), 0.9f)
                fx.addRing(cx, cy, dp(20f), w, 0xFFFF6A8A.toInt(), 1.0f, dp(18f))
            }
            Combo.CURSED_EARTH -> ps.burst(tx, ty + dp(40f), 120, dp(400f), Spell.CURSE.color, dp(14f), 1.0f, PK.GLOW, 0xFF2A0A3A.toInt(), -dp(100f))
            Combo.TIME_LOOP -> clock(sx, sy - dp(100f), Spell.TIME_STOP.color)
            Combo.PRISM -> for (i in 0 until 7) {
                val a = -2.4f + i * 0.27f
                fx.addBolt(cx, cy, cx + cos(a) * w * 0.7f, cy + sin(a) * w * 0.7f, RAINBOW[i], 0.6f, dp(4f), dp(2f))
            }
            Combo.ANCIENT_FOREST, Combo.PLAGUE -> ps.burst(tx, ty + dp(40f), 160, dp(500f), c.color, dp(16f), 1.2f, PK.GLOW, c.glow, -dp(80f))
            else -> Unit
        }
        // The Blink family is an ambush: a flicker on both flanks.
    }

    /** Extra moment of an expansion triple (on top of the legendary burst everyone gets). */
    fun legendary(c: Combo, cx: Float, cy: Float) {
        target(Side.ME, pos)
        val sx = pos[0]; val sy = pos[1]
        target(Side.FOE, pos)
        signature(c, cx, cy, sx, sy, pos[0], pos[1])
    }

    private fun target(side: Side, out: FloatArray) = spot(side, out)

    /** How many particles the motifs use at the current graphics quality. */
    private val q: Float
        get() = when (s.graphics) {
            GraphicsQuality.LOW -> 0.4f
            GraphicsQuality.MEDIUM -> 0.7f
            GraphicsQuality.HIGH -> 1f
        }

    private fun n(v: Int) = max(2, (v * q).toInt())

    /**
     * The generated combo's own motif ([ComboMotif]), drawn at the title ([cx], [cy]) or between
     * the caster ([sx], [sy]) and the target ([tx], [ty]).
     */
    fun motif(c: Combo, cx: Float, cy: Float, sx: Float, sy: Float, tx: Float, ty: Float) {
        val m = ComboMotif.of(c) ?: return
        val (x0, y0) = c.spells
        val x = if (m.swap) y0 else x0
        val y = if (m.swap) x0 else y0
        val a = x.color
        val b = y.glow
        val mid = ParticleSystem.lerpColor(a, b, 0.5f)
        val dir = if (m.clockwise) 1f else -1f
        val k = m.kind
        val arms = m.arms
        when (m.shape) {
            ComboMotif.Shape.SPIRAL -> for (arm in 0 until arms) {
                val per = n(16)
                for (i in 0 until per) {
                    val t = i / per.toFloat()
                    val ang = arm / arms.toFloat() * 6.283f + dir * t * 3.2f
                    val r = dp(14f) + t * dp(150f)
                    // Tangential plus outward velocity, so the arms keep turning as they grow.
                    val vx = cos(ang) * dp(140f) - dir * sin(ang) * dp(220f)
                    val vy = sin(ang) * dp(140f) + dir * cos(ang) * dp(220f)
                    ps.spawn(k, cx + cos(ang) * r, cy + sin(ang) * r * 0.8f, vx, vy, 0.45f + t * 0.4f, dp(11f) * (1f - t * 0.5f), dp(2f),
                        ParticleSystem.lerpColor(a, b, t), b, 1.2f, 0f)
                }
            }
            ComboMotif.Shape.STAR -> {
                val step = if (arms >= 5) 2 else 1
                val rr = dp(140f)
                for (i in 0 until arms) {
                    val ang = -1.571f + i / arms.toFloat() * 6.283f
                    val j = (i + step) % arms
                    val ang2 = -1.571f + j / arms.toFloat() * 6.283f
                    fx.addBolt(cx + cos(ang) * rr, cy + sin(ang) * rr, cx + cos(ang2) * rr, cy + sin(ang2) * rr, mid, 0.5f, dp(3f), dp(6f))
                    repeat(n(14)) {
                        val sp = dp(250f + Random.nextFloat() * 650f)
                        ps.spawn(k, cx, cy, cos(ang) * sp, sin(ang) * sp, 0.5f, dp(8f), dp(1.5f), a, b, 2.4f, 0f)
                    }
                }
            }
            ComboMotif.Shape.PETALS -> {
                val total = n(150)
                val half = arms / 2f
                for (i in 0 until total) {
                    val th = i / total.toFloat() * 6.283f
                    val r = dp(170f) * kotlin.math.abs(cos(half * th))
                    // Spawned at the center, each lands on its petal as it stops.
                    ps.spawn(k, cx, cy, cos(th) * r * 2.4f, sin(th) * r * 2.4f, 0.75f, dp(9f), dp(2f),
                        if (i % 2 == 0) a else b, mid, 2.4f, 0f)
                }
            }
            ComboMotif.Shape.HELIX -> {
                val per = n(40)
                val dx = tx - sx
                val dy = ty - sy
                val len = kotlin.math.hypot(dx, dy).coerceAtLeast(1f)
                val nx = -dy / len
                val ny = dx / len
                for (strand in 0 until 2) {
                    val sign = if (strand == 0) 1f else -1f
                    for (i in 0 until per) {
                        val t = i / per.toFloat()
                        val off = sign * sin(t * arms * 3.1416f) * dp(38f)
                        val px = sx + dx * t + nx * off
                        val py = sy + dy * t + ny * off
                        ps.spawn(k, px, py, dx * 0.15f + rnd(dp(20f)), dy * 0.15f + rnd(dp(20f)), 0.25f + t * 0.55f, dp(10f), dp(2f),
                            if (strand == 0) a else b, mid, 1f, 0f)
                    }
                }
            }
            ComboMotif.Shape.LATTICE -> for (ringI in 1..3) {
                val cnt = arms * ringI
                val r = dp(42f) * ringI
                val col = if (ringI % 2 == 1) a else b
                fx.addRing(cx, cy, r * 0.6f, r * 1.4f, col, 0.35f + ringI * 0.12f, dp(3f))
                for (i in 0 until cnt) {
                    val ang = i / cnt.toFloat() * 6.283f + dir * ringI * 0.3f
                    val px = cx + cos(ang) * r
                    val py = cy + sin(ang) * r * 0.8f
                    ps.spawn(k, px, py, cos(ang) * dp(90f), sin(ang) * dp(90f), 0.5f + ringI * 0.1f, dp(10f), dp(2f), col, mid, 1.5f, 0f)
                }
            }
            ComboMotif.Shape.COMETS -> for (i in 0 until arms) {
                val base = i / arms.toFloat() * 6.283f
                val tail = n(14)
                for (j in 0 until tail) {
                    val t = j / tail.toFloat()
                    val ang = base + dir * t * 1.6f
                    val r = dp(30f) + t * dp(170f)
                    val vx = cos(ang) * dp(260f)
                    val vy = sin(ang) * dp(260f)
                    // The head (last) lives longest and is biggest; the tail fades first.
                    ps.spawn(k, cx + cos(ang) * r, cy + sin(ang) * r * 0.8f, vx, vy, 0.2f + t * 0.6f, dp(4f + 12f * t), dp(2f),
                        if (j == tail - 1) 0xFFFFFFFF.toInt() else a, b, 1.6f, 0f)
                }
            }
            ComboMotif.Shape.FOUNTAIN -> repeat(n(110)) {
                val spread = (Random.nextFloat() - 0.5f) * (0.4f + arms * 0.1f)
                val sp = dp(500f + Random.nextFloat() * 400f)
                ps.spawn(k, sx + rnd(dp(16f)), sy - dp(10f), kotlin.math.sin(spread) * sp, -kotlin.math.cos(spread) * sp, 1.0f, dp(10f), dp(2f),
                    if (Random.nextBoolean()) a else b, mid, 0.6f, dp(900f))
            }
            ComboMotif.Shape.CROWN -> for (i in 0 until arms + 2) {
                val ang = i / (arms + 2f) * 6.283f
                val px = sx + cos(ang) * dp(110f)
                val py = sy + sin(ang) * dp(34f)
                repeat(n(12)) {
                    ps.spawn(k, px + rnd(dp(5f)), py, rnd(dp(10f)), -dp(180f + Random.nextFloat() * 260f), 0.7f, dp(9f), dp(2f),
                        if (i % 2 == 0) a else b, mid, 0.8f, 0f)
                }
            }
        }
        if (m.echo) {
            fx.addRing(cx, cy, dp(10f), dp(190f), b, 0.55f, dp(5f))
            fx.addRing(cx, cy, dp(10f), dp(120f), a, 0.75f, dp(3f))
        }
    }

    // ------------------------------------------------------------------
    // Shots
    // ------------------------------------------------------------------

    /** Halo drawn under an expansion combo shot (the spell itself is drawn on top). */
    fun drawHalo(canvas: Canvas, p: Projectile, x: Float, y: Float) {
        val c = p.combo ?: return
        val t = s.time
        when (p.kind) {
            ShotKind.FUSION -> {
                val c2 = (p.partner ?: p.spell).color
                WizardArt.glowSprite(canvas, x, y, dp(80f), ParticleSystem.lerpColor(p.spell.color, c2, 0.5f), 0.5f)
                addStroke.strokeWidth = dp(2.5f)
                for (i in 0 until 2) {
                    val a = t * (if (i == 0) 9f else -9f)
                    addStroke.color = ParticleSystem.withAlpha(if (i == 0) p.spell.glow else c2, 0.9f)
                    canvas.drawCircle(x + cos(a) * dp(26f), y + sin(a) * dp(26f), dp(9f), addStroke)
                }
            }
            ShotKind.AMBUSH -> {
                // Afterimages along the way it came.
                for (i in 1..3) WizardArt.glowSprite(canvas, x - p.curve * dp(14f) * i, y + (if (p.from == Side.ME) dp(16f) else -dp(16f)) * i,
                    dp(36f), c.color, 0.35f / i)
                WizardArt.glowSprite(canvas, x, y, dp(60f), Spell.BLINK.glow, 0.4f)
            }
            ShotKind.ECHO -> {
                addStroke.strokeWidth = dp(2f)
                addStroke.color = ParticleSystem.withAlpha(c.glow, 0.7f)
                canvas.drawCircle(x, y, dp(22f + 6f * sin(t * 14f)), addStroke)
                WizardArt.glowSprite(canvas, x, y, dp(50f), c.color, 0.35f)
            }
            ShotKind.SHARD -> WizardArt.glowSprite(canvas, x, y, dp(34f), c.color, 0.5f)
            else -> Unit
        }
    }

    /** Scale of the spell drawn on top of a combo shot. */
    fun shotScale(p: Projectile): Float = when (p.kind) {
        ShotKind.FUSION -> 1.25f
        ShotKind.SHARD -> 0.5f
        ShotKind.ECHO -> 0.6f
        ShotKind.AMBUSH -> 0.85f
        else -> 1f
    }

    /** Shots drawn entirely here (true), or false to draw the spell on top of [drawHalo]. */
    fun drawShot(canvas: Canvas, p: Projectile, x: Float, y: Float): Boolean {
        val t = s.time
        when (p.kind) {
            ShotKind.FUTURE -> {
                // A meteor wrapped in turning clock hands, falling fast.
                WizardArt.glowSprite(canvas, x, y, dp(130f), 0xFFFFC85A.toInt(), 0.55f)
                paint.color = 0xFF2A1408.toInt()
                canvas.drawCircle(x, y, dp(24f), paint)
                addStroke.strokeWidth = dp(3f)
                addStroke.color = 0xFFFFE0A0.toInt()
                canvas.drawCircle(x, y, dp(34f), addStroke)
                for (i in 0 until 2) {
                    val a = t * (if (i == 0) 6f else 1.2f)
                    val r = dp(if (i == 0) 30f else 22f)
                    canvas.drawLine(x, y, x + cos(a) * r, y + sin(a) * r, addStroke)
                }
                return true
            }
            ShotKind.SHARD -> if (!p.spell.isProjectile) {
                // Glass: a spinning bright sliver.
                canvas.save()
                canvas.rotate(t * 720f + p.id * 37f, x, y)
                paint.color = 0xDDFFF4E0.toInt()
                path.reset()
                path.moveTo(x, y - dp(12f)); path.lineTo(x + dp(5f), y); path.lineTo(x, y + dp(12f)); path.lineTo(x - dp(5f), y); path.close()
                canvas.drawPath(path, paint)
                canvas.restore()
                WizardArt.glowSprite(canvas, x, y, dp(20f), 0xFFFFE0B0.toInt(), 0.7f)
                return true
            }
            else -> Unit
        }
        return false
    }

    /** Trail particles of combo shots. Returns true if fully handled. */
    fun trail(p: Projectile, x: Float, y: Float, n: Int): Boolean {
        val c = p.combo ?: return false
        when (p.kind) {
            ShotKind.FUTURE -> {
                repeat(n) {
                    ps.spawn(PK.FIRE, x + rnd(dp(14f)), y + rnd(dp(14f)), rnd(dp(60f)), -dp(120f), 0.4f, dp(16f), dp(3f),
                        0xFFFFE070.toInt(), 0xFFFF6A10.toInt(), 1.2f, 0f)
                }
                return true
            }
            ShotKind.SHARD -> if (!p.spell.isProjectile) {
                if (Random.nextFloat() < 0.5f) ps.spawn(PK.SPARK, x, y, rnd(dp(40f)), rnd(dp(40f)), 0.25f, dp(2f), dp(1f), 0xFFFFF4E0.toInt(), c.color, 0f, 0f)
                return true
            }
            else -> Unit
        }
        if (Random.nextFloat() < 0.7f) {
            val col = if (p.kind == ShotKind.FUSION && Random.nextBoolean()) (p.partner ?: p.spell).color else c.color
            ps.spawn(PK.GLOW, x + rnd(dp(10f)), y + rnd(dp(10f)), rnd(dp(60f)), rnd(dp(60f)), 0.4f, dp(9f), dp(1f), col, c.glow, 1f, 0f)
        }
        return false
    }

    /** Extra burst when an expansion combo shot lands (the spell's own burst follows). */
    fun impact(p: Projectile, x: Float, y: Float) {
        val c = p.combo ?: return
        if (c.isClassic) return
        when (p.kind) {
            ShotKind.FUTURE -> {
                ps.burst(x, y, 260, dp(900f), 0xFFFFE070.toInt(), dp(22f), 1.2f, PK.FIRE, 0xFFFF2010.toInt(), -dp(60f))
                clock(x, y, 0xFFFFC85A.toInt())
                s.screen.shake(dp(26f))
                SoundEngine.play(Sfx.BIG_BOOM, 0.8f)
            }
            ShotKind.AMBUSH -> {
                fx.addText(x, y - dp(110f), tr(R.string.combovisuals_ambush), Spell.BLINK.glow, dp(26f), 1.0f)
                fx.addRing(x, y, dp(20f), dp(160f), c.color, 0.5f, dp(6f))
            }
            else -> fx.addRing(x, y, dp(16f), dp(130f), c.color, 0.45f, dp(5f))
        }
    }

    // ------------------------------------------------------------------
    // Effects
    // ------------------------------------------------------------------

    /** Effects added by the expansion combos. Returns true if handled. */
    fun effect(e: GameEvent.Effect): Boolean {
        spot(e.side, pos)
        val x = pos[0]; val y = pos[1]
        val onMe = e.side == Side.ME
        when (e.fx) {
            Fx.COMBO_BLAST -> {
                val c = e.combo
                val col = c?.color ?: 0xFFFFFFFF.toInt()
                val glow = c?.glow ?: col
                ps.burst(x, y, 160, dp(700f), glow, dp(16f), 0.9f, PK.GLOW, col)
                fx.addRing(x, y, dp(20f), dp(220f), col, 0.6f, dp(10f))
                if (c == Combo.ECLIPSE || c == Combo.DARK_PACT || c == Combo.ETERNAL_NIGHT) ps.smoke(x, y, 14, dp(50f), 0xFF1A0A2A.toInt(), 1.2f)
                if (e.amount.roundToInt() >= 1) fx.addText(x + rnd(dp(30f)), y - dp(60f), "-${e.amount.roundToInt()}", 0xFFFF4A5A.toInt(), dp(38f), 1.2f)
                s.screen.shake(dp(if (onMe) 14f else 8f))
                if (onMe) s.screen.flash(0xFFFF1A30.toInt(), 0.45f)
                SoundEngine.play(Sfx.BOOM, 0.8f, 0.9f)
            }
            Fx.MANA_GAIN -> {
                fx.addText(x, y + (if (onMe) -dp(150f) else dp(90f)), tr(R.string.combovisuals_x_mana, e.amount.toInt()), 0xFF7FA8FF.toInt(), dp(22f), 1.2f, pop = false)
                rise(x, y, dp(60f), 40, 0xFF7FA8FF.toInt(), 0xFFE0E8FF.toInt())
            }
            Fx.TIME_LOOP -> {
                clock(x, y - dp(60f), Spell.TIME_STOP.color)
                fx.addText(x, y + (if (onMe) -dp(160f) else dp(90f)), tr(R.string.combovisuals_all_spells_ready), Spell.TIME_STOP.glow, dp(24f), 1.4f)
            }
            else -> return false
        }
        return true
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private fun rise(cx: Float, cy: Float, spread: Float, n: Int, c1: Int, c2: Int) {
        repeat(n) {
            ps.spawn(PK.GLOW, cx + rnd(spread), cy + rnd(dp(20f)), rnd(dp(30f)), -dp(120f + Random.nextFloat() * 160f), 0.9f,
                dp(10f), dp(2f), c1, c2, 0.5f, 0f)
        }
    }

    private fun ring(cx: Float, cy: Float, n: Int, c1: Int, c2: Int) {
        repeat(n) {
            val a = it / n.toFloat() * 6.283f
            ps.spawn(PK.GLOW, cx, cy, cos(a) * dp(500f), sin(a) * dp(500f), 0.6f, dp(10f), dp(2f), c1, c2, 2f, 0f)
        }
    }

    /** Particles flowing from one point to another. */
    private fun stream(x0: Float, y0: Float, x1: Float, y1: Float, c: Int, n: Int) {
        repeat(n) {
            val t = Random.nextFloat() * 0.3f
            val px = x0 + rnd(dp(30f)); val py = y0 + rnd(dp(30f))
            ps.spawn(PK.GLOW, px, py, (x1 - px) / (0.6f + t), (y1 - py) / (0.6f + t), 0.6f + t, dp(9f), dp(3f), c, 0xFFFFFFFF.toInt(), 0f, 0f)
        }
    }

    /** A glowing clock face (time combos). */
    private fun clock(x: Float, y: Float, c: Int) {
        fx.addRing(x, y, dp(60f), dp(70f), c, 0.9f, dp(4f))
        fx.addRing(x, y, dp(20f), dp(160f), c, 0.7f, dp(3f))
        for (i in 0 until 12) {
            val a = i / 12f * 6.283f
            ps.spawn(PK.SPARK, x + cos(a) * dp(62f), y + sin(a) * dp(62f), cos(a) * dp(60f), sin(a) * dp(60f), 0.8f, dp(3f), dp(1f), c, 0xFFFFFFFF.toInt(), 1f, 0f)
        }
    }

    companion object {
        private val RAINBOW = intArrayOf(
            0xFFFF4A4A.toInt(), 0xFFFF9A3A.toInt(), 0xFFFFE04A.toInt(), 0xFF5CFF7A.toInt(),
            0xFF4AC8FF.toInt(), 0xFF6A6AFF.toInt(), 0xFFC86AFF.toInt(),
        )
    }
}
