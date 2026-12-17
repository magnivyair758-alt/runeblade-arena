package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.spellcast.duel.audio.Haptics
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.fx.FxAssets
import com.spellcast.duel.fx.PK
import com.spellcast.duel.fx.ParticleSystem
import com.spellcast.duel.fx.RuneArt
import com.spellcast.duel.fx.WizardArt
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Draws the mechanics of the bosses of chapters 6-9: side-lane targets, masks, runes, gates,
 * meters (tide, heat, hunger), marks and webs on the player, their projectiles and moments.
 */
internal class ExpansionBossLayer(private val sc: DuelScene, private val b: BossBrain) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val add = FxAssets.additive()
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD }
    private val path = Path()
    private val rect = RectF()
    private var resistCooldown = 0f

    private val fx get() = sc.fx
    private val v get() = b.visuals
    private val m get() = b.mech
    private val time get() = sc.time
    private val theme get() = b.boss.theme
    private val glow get() = b.boss.glow
    private fun dp(x: Float) = sc.dp(x)
    private fun rnd(r: Float) = (Random.nextFloat() - 0.5f) * 2f * r
    private fun laneX(lane: Float) = sc.foeX + lane * sc.laneW
    private fun a(c: Int, k: Float) = ParticleSystem.withAlpha(c, k.coerceIn(0f, 1f))

    // ------------------------------------------------------------------
    // Update
    // ------------------------------------------------------------------

    fun update(dt: Float) {
        resistCooldown -= dt
        val ps = fx.particles
        // Ghost form and diving hide the boss.
        val hide = when (val mm = m) {
            is GhostPirateMech -> if (mm.ghost > 0f) 0.6f else 0f
            is LeviathanMech -> if (mm.submerged > 0f) 0.95f else 0f
            is MegaMech -> if (mm.submergedLeft > 0f) 0.8f else 0f
            else -> return updateParticles(dt)
        }
        v.vanish += (hide - v.vanish) * min(1f, dt * 5f)
        if (hide > 0.9f && Random.nextFloat() < dt * 20f) {
            ps.spawn(PK.GLOW, sc.foeX + rnd(dp(120f)), sc.foeY + dp(70f) + rnd(dp(10f)), rnd(dp(30f)), -dp(30f), 0.8f, dp(10f), dp(2f),
                0xFF9AE8FF.toInt(), 0xFF3AA8FF.toInt(), 1f, 0f)
        }
        updateParticles(dt)
    }

    private fun updateParticles(dt: Float) {
        val ps = fx.particles
        when (val mm = m) {
            is SirenMech -> if (mm.song > 0f && Random.nextFloat() < dt * 8f) {
                fx.addText(sc.foeX + rnd(dp(110f)), sc.foeY - dp(40f) + rnd(dp(40f)), if (Random.nextBoolean()) "♪" else "♫", glow, dp(26f), 1.4f, vy = dp(60f), pop = false)
            }
            is SpiderQueenMech -> if (mm.spiders > 0 && Random.nextFloat() < dt * 6f * mm.spiders) {
                ps.spawn(PK.GLOW, sc.meX + rnd(dp(80f)), sc.meY - dp(10f) + rnd(dp(30f)), rnd(dp(20f)), rnd(dp(20f)), 0.3f, dp(6f), dp(2f),
                    0xFFC07AFF.toInt(), 0xFF402060.toInt(), 1f, 0f)
            }
            is NewbornStarMech -> if (Random.nextFloat() < dt * 30f * mm.heat) {
                val an = Random.nextFloat() * 6.283f
                ps.spawn(PK.SPARK, sc.foeX + cos(an) * dp(60f), sc.foeY + sin(an) * dp(60f), cos(an) * dp(200f), sin(an) * dp(200f), 0.4f,
                    dp(3f), dp(1f), 0xFFFFF0A0.toInt(), 0xFFFFA030.toInt(), 1f, 0f)
            }
            is DevourerMech -> if (Random.nextFloat() < dt * 14f) {
                // Mana streaming from the player into the maw.
                val t = Random.nextFloat()
                ps.spawn(PK.GLOW, sc.meX + rnd(dp(40f)), sc.meY - dp(30f), (sc.foeX - sc.meX) * 0.9f, (sc.foeY - sc.meY) * 0.9f, 1f + t * 0.2f,
                    dp(7f), dp(2f), 0xFF7FA8FF.toInt(), glow, 0.2f, 0f)
            }
            is TreantMech -> if (mm.season == TreantMech.Season.AUTUMN && Random.nextFloat() < dt * 10f) {
                ps.spawn(PK.GLOW, Random.nextFloat() * sc.w, sc.h * 0.05f, rnd(dp(40f)), dp(80f), 3f, dp(7f), dp(5f), 0xFFFF8A3A.toInt(), 0xFFB04A10.toInt(), 0.2f, dp(20f))
            } else if (mm.season == TreantMech.Season.WINTER && Random.nextFloat() < dt * 14f) {
                ps.spawn(PK.GLOW, Random.nextFloat() * sc.w, sc.h * 0.05f, rnd(dp(30f)), dp(70f), 4f, dp(5f), dp(4f), 0xFFFFFFFF.toInt(), 0xFFCFF4FF.toInt(), 0.2f, dp(10f))
            } else if (mm.season == TreantMech.Season.SPRING && Random.nextFloat() < dt * 6f) {
                ps.spawn(PK.GLOW, sc.foeX + rnd(dp(100f)), sc.foeY + dp(60f), rnd(dp(20f)), -dp(50f), 1.2f, dp(8f), dp(3f), 0xFFFFB0D0.toInt(), 0xFF9AFF7A.toInt(), 1f, 0f)
            }
            else -> Unit
        }
        for (t in m?.laneTargets.orEmpty()) if (t.alive && t.kind == MechTarget.Kind.FLOWER && Random.nextFloat() < dt * 3f) {
            // Healing motes floating from a flower to the boss.
            val x = laneX(t.lane)
            ps.spawn(PK.GLOW, x, sc.foeY + dp(40f), (sc.foeX - x) * 1.2f, -dp(30f), 0.8f, dp(8f), dp(3f), 0xFF9AFF7A.toInt(), 0xFF5CE08A.toInt(), 0.5f, 0f)
        }
    }

    // ------------------------------------------------------------------
    // Over the boss
    // ------------------------------------------------------------------

    fun drawOnBoss(canvas: Canvas) {
        val x = sc.foeX
        val y = sc.foeY
        when (val mm = m) {
            is ShamanMech -> {
                // The mask he wears, floating over his head.
                val c = mm.mask.color
                val my = y - dp(130f) + sin(time * 2f) * dp(4f)
                WizardArt.glowSprite(canvas, x, my, dp(70f), c, 0.45f)
                mask(canvas, x, my, dp(26f), c)
                RuneArt.draw(canvas, mm.weakness(), x + dp(78f), my, dp(30f), mm.weakness().color, dp(2.5f), alpha = 0.9f)
                text.textSize = dp(11f)
                text.color = 0xFFFFFFFF.toInt()
                canvas.drawText(tr(R.string.expansionbosslayer_weakness), x + dp(78f), my + dp(30f), text)
            }
            is RuneGolemMech -> {
                for ((i, s) in mm.runes.withIndex()) {
                    val rx = x + (i - 1) * dp(40f)
                    val ry = y + dp(10f)
                    val lit = i < mm.step
                    val next = i == mm.step
                    paint.color = if (lit) 0xFF1A3A4A.toInt() else 0xFF22222C.toInt()
                    rect.set(rx - dp(16f), ry - dp(16f), rx + dp(16f), ry + dp(16f))
                    canvas.drawRoundRect(rect, dp(5f), dp(5f), paint)
                    val k = if (lit) 1f else if (next) 0.55f + 0.45f * sin(time * 6f) else 0.25f
                    if (lit || next) WizardArt.glowSprite(canvas, rx, ry, dp(36f), s.color, 0.5f * k)
                    RuneArt.draw(canvas, s, rx, ry, dp(22f), s.color, dp(2f), alpha = k)
                }
                if (mm.stagger > 0f) WizardArt.glowSprite(canvas, x, y, dp(180f), 0xFF9AF0FF.toInt(), 0.3f)
            }
            is CrabKingMech -> {
                if (!mm.open) {
                    addStroke.strokeWidth = dp(4f)
                    addStroke.color = a(0xFFFF9A6A.toInt(), 0.35f + 0.1f * sin(time * 3f))
                    rect.set(x - dp(105f), y - dp(70f), x + dp(105f), y + dp(90f))
                    canvas.drawArc(rect, 180f, 180f, false, addStroke)
                } else if (mm.cracked > 0f) {
                    addStroke.strokeWidth = dp(3f)
                    addStroke.color = a(0xFFFFE0C0.toInt(), 0.9f)
                    path.rewind()
                    path.moveTo(x - dp(40f), y - dp(30f)); path.lineTo(x - dp(10f), y); path.lineTo(x - dp(25f), y + dp(30f))
                    path.moveTo(x + dp(30f), y - dp(20f)); path.lineTo(x + dp(12f), y + dp(14f))
                    canvas.drawPath(path, addStroke)
                }
            }
            is OracleMech -> mm.prophecy?.let { s ->
                if (mm.window <= 0f && b.special != BossBrain.Special.PROPHECY) return@let
                val ex = x
                val ey = y - dp(150f)
                WizardArt.glowSprite(canvas, ex, ey, dp(90f), glow, 0.45f)
                paint.color = 0xEE0A0A22.toInt()
                canvas.drawCircle(ex, ey, dp(34f), paint)
                RuneArt.draw(canvas, s, ex, ey, dp(38f), s.color, dp(3f))
                if (mm.window > 0f) {
                    addStroke.strokeWidth = dp(4f)
                    addStroke.color = a(glow, 0.95f)
                    rect.set(ex - dp(40f), ey - dp(40f), ex + dp(40f), ey + dp(40f))
                    canvas.drawArc(rect, -90f, 360f * mm.window / OracleMech.WINDOW, false, addStroke)
                }
            }
            is ChronomancerMech -> {
                // A great clock face behind him.
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = a(glow, 0.35f)
                canvas.drawCircle(x, y - dp(10f), dp(118f), addStroke)
                for (i in 0 until 12) {
                    val an = i * 0.5236f
                    canvas.drawLine(x + cos(an) * dp(108f), y - dp(10f) + sin(an) * dp(108f), x + cos(an) * dp(118f), y - dp(10f) + sin(an) * dp(118f), addStroke)
                }
                addStroke.strokeWidth = dp(4f)
                val hand = time * (if (mm.aged) 3f else 0.8f)
                canvas.drawLine(x, y - dp(10f), x + cos(hand) * dp(100f), y - dp(10f) + sin(hand) * dp(100f), addStroke)
            }
            is DoppelgangerMech -> if (b.special == BossBrain.Special.SWAP) {
                // Chains of fate reaching for the player.
                val k = b.charge
                addStroke.strokeWidth = dp(3f)
                addStroke.color = a(glow, 0.8f)
                for (i in 0 until 2) {
                    val ox = (i * 2 - 1) * dp(30f)
                    canvas.drawLine(x + ox, y + dp(40f), x + ox + (sc.meX - x) * k, y + dp(40f) + (sc.meY - y - dp(60f)) * k, addStroke)
                }
            }
            else -> Unit
        }
        drawMeter(canvas)
    }

    /** A small meter under the boss for tide, heat, hunger and seasons. */
    private fun drawMeter(canvas: Canvas) {
        val (label, value, color) = when (val mm = m) {
            is MaelstromMech -> Triple(tr(R.string.combo_tide), mm.tide, 0xFF3AA8FF.toInt())
            is NewbornStarMech -> Triple(tr(R.string.expansionbosslayer_heat), mm.heat, 0xFFFFC040.toInt())
            is DevourerMech -> Triple(tr(R.string.combo_hunger), mm.hunger, 0xFFE060D0.toInt())
            is TreantMech -> Triple(mm.season.hebrew, 1f - mm.seasonT, mm.season.color)
            is SpiderQueenMech -> if (mm.web > 0f) Triple(tr(R.string.combo_net), mm.web / SpiderQueenMech.WEB_TIME, 0xFFE0D0FF.toInt()) else return
            else -> return
        }
        val w = dp(150f)
        val cx = sc.foeX
        val y = sc.foeY + dp(118f)
        paint.color = 0xAA06040C.toInt()
        rect.set(cx - w / 2f - dp(4f), y - dp(6f), cx + w / 2f + dp(4f), y + dp(6f))
        canvas.drawRoundRect(rect, dp(6f), dp(6f), paint)
        val danger = value > 0.75f && m !is TreantMech
        paint.color = if (danger && sin(time * 12f) > 0f) 0xFFFF5A5A.toInt() else color
        // Fills from the right (RTL).
        rect.set(cx + w / 2f - w * value.coerceIn(0f, 1f), y - dp(4f), cx + w / 2f, y + dp(4f))
        canvas.drawRoundRect(rect, dp(4f), dp(4f), paint)
        text.textSize = dp(13f)
        text.color = color
        canvas.drawText(label, cx, y + dp(22f), text)
    }

    private fun mask(canvas: Canvas, x: Float, y: Float, r: Float, c: Int) {
        path.rewind()
        path.moveTo(x - r, y - r * 0.7f)
        path.quadTo(x, y - r * 1.2f, x + r, y - r * 0.7f)
        path.quadTo(x + r * 1.05f, y + r * 0.5f, x, y + r * 1.1f)
        path.quadTo(x - r * 1.05f, y + r * 0.5f, x - r, y - r * 0.7f)
        path.close()
        paint.color = ParticleSystem.lerpColor(c, 0xFF2A1A10.toInt(), 0.45f)
        canvas.drawPath(path, paint)
        stroke.strokeWidth = dp(2f)
        stroke.color = c
        canvas.drawPath(path, stroke)
        paint.color = 0xFF0A0604.toInt()
        canvas.drawOval(x - r * 0.62f, y - r * 0.35f, x - r * 0.18f, y - r * 0.02f, paint)
        canvas.drawOval(x + r * 0.18f, y - r * 0.35f, x + r * 0.62f, y - r * 0.02f, paint)
        WizardArt.glowSprite(canvas, x - r * 0.4f, y - r * 0.18f, r * 0.4f, c, 0.9f)
        WizardArt.glowSprite(canvas, x + r * 0.4f, y - r * 0.18f, r * 0.4f, c, 0.9f)
        stroke.strokeWidth = dp(2.5f)
        canvas.drawLine(x - r * 0.3f, y + r * 0.55f, x + r * 0.3f, y + r * 0.55f, stroke)
    }

    // ------------------------------------------------------------------
    // Under the projectiles: targets, gates, marks and webs on the player
    // ------------------------------------------------------------------

    fun drawUnder(canvas: Canvas) {
        val mm = m ?: return
        (mm as? GatekeeperMech)?.let { drawGates(canvas, it) }
        for (t in mm.laneTargets) drawTarget(canvas, t)
        when (mm) {
            is GhostHunterMech -> for (i in 0 until mm.marks) {
                val mx = sc.meX + (i - (mm.marks - 1) / 2f) * dp(34f)
                val my = sc.meY - dp(95f)
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = a(glow, 0.9f)
                canvas.drawCircle(mx, my, dp(11f), addStroke)
                canvas.drawLine(mx - dp(16f), my, mx + dp(16f), my, addStroke)
                canvas.drawLine(mx, my - dp(16f), mx, my + dp(16f), addStroke)
            }
            is SpiderQueenMech -> if (mm.web > 0f) {
                val k = min(1f, mm.web)
                stroke.strokeWidth = dp(1.4f)
                stroke.color = a(0xFFF0E8FF.toInt(), 0.55f * k)
                val cx = sc.meX
                val cy = sc.meY - dp(20f)
                for (i in 0 until 8) {
                    val an = i * 0.785f
                    canvas.drawLine(cx, cy, cx + cos(an) * dp(110f), cy + sin(an) * dp(70f), stroke)
                }
                for (r in 1..3) {
                    path.rewind()
                    for (i in 0..8) {
                        val an = i * 0.785f
                        val px = cx + cos(an) * dp(36f) * r
                        val py = cy + sin(an) * dp(23f) * r
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    canvas.drawPath(path, stroke)
                }
            }
            is ChronomancerMech -> if (mm.aged) {
                text.textSize = dp(15f)
                text.color = glow
                canvas.drawText(tr(R.string.expansionbosslayer_mana_shrinking), sc.meX, sc.meY - dp(100f), text)
            }
            is GriffinMech -> if (mm.hunting > 0f) {
                // Its eye on your next spell.
                val k = 0.6f + 0.4f * sin(time * 8f)
                addStroke.strokeWidth = dp(3f)
                addStroke.color = a(glow, k)
                canvas.drawCircle(sc.meX, sc.meY - dp(40f), dp(60f), addStroke)
                text.textSize = dp(15f)
                text.color = glow
                canvas.drawText(tr(R.string.expansionbosslayer_the_griffin_is_hunting), sc.meX, sc.meY - dp(110f), text)
            }
            is SirenMech -> if (mm.song > 0f) {
                text.textSize = dp(15f)
                text.color = glow
                canvas.drawText(tr(R.string.expansionbosslayer_your_mana_is_falling_asleep), sc.meX, sc.meY - dp(100f), text)
            }
            else -> Unit
        }
    }

    private fun drawGates(canvas: Canvas, g: GatekeeperMech) {
        for (side in listOf(-1f, 1f)) {
            val x = laneX(side)
            val y = sc.foeY
            val open = side == g.openSide
            val k = if (b.special == BossBrain.Special.GATE) b.charge else 0f
            val gw = dp(70f)
            val gh = dp(150f)
            // Stone frame.
            paint.color = 0xFF3A3448.toInt()
            rect.set(x - gw / 2f - dp(10f), y - gh / 2f - dp(16f), x + gw / 2f + dp(10f), y + gh / 2f)
            canvas.drawRoundRect(rect, dp(30f), dp(30f), paint)
            if (open) {
                WizardArt.glowSprite(canvas, x, y, dp(120f), 0xFFFFE6A0.toInt(), 0.55f - 0.3f * k)
                paint.color = a(0xFF2A2040.toInt(), 0.6f)
                rect.set(x - gw / 2f, y - gh / 2f, x + gw / 2f, y + gh / 2f)
                canvas.drawRoundRect(rect, dp(26f), dp(26f), paint)
                text.textSize = dp(13f)
                text.color = 0xFFFFE6A0.toInt()
                canvas.drawText(tr(R.string.spellcolors_open), x, y + gh / 2f + dp(18f), text)
            } else {
                paint.color = 0xFF14101C.toInt()
                rect.set(x - gw / 2f, y - gh / 2f, x + gw / 2f, y + gh / 2f)
                canvas.drawRoundRect(rect, dp(26f), dp(26f), paint)
                stroke.strokeWidth = dp(5f)
                stroke.color = 0xFF8A7A50.toInt()
                for (i in -1..1) canvas.drawLine(x + i * dp(18f), y - gh / 2f + dp(6f), x + i * dp(18f), y + gh / 2f, stroke)
                if (k > 0f) WizardArt.glowSprite(canvas, x, y, dp(100f), 0xFFFFE6A0.toInt(), 0.4f * k)
            }
        }
    }

    private fun drawTarget(canvas: Canvas, t: MechTarget) {
        val x = laneX(t.lane)
        val y = sc.foeY + dp(30f)
        val s = t.appear * (1f - t.pop) * (1f + 0.08f * t.hitFlash)
        if (s <= 0.02f) return
        val r = dp(30f) * s
        when (t.kind) {
            MechTarget.Kind.FLOWER -> {
                WizardArt.glowSprite(canvas, x, y, dp(80f) * s, 0xFF9AFF7A.toInt(), 0.35f + 0.1f * sin(time * 3f))
                stroke.strokeWidth = dp(5f) * s
                stroke.color = 0xFF2E8A3A.toInt()
                canvas.drawLine(x, y, x, y + dp(50f) * s, stroke)
                for (i in 0 until 6) {
                    val an = i * 1.047f + time * 0.6f
                    paint.color = if (i % 2 == 0) 0xFFFF9AD0.toInt() else 0xFFFFC0E0.toInt()
                    canvas.drawCircle(x + cos(an) * r * 0.6f, y + sin(an) * r * 0.6f, r * 0.45f, paint)
                }
                paint.color = 0xFFFFE070.toInt()
                canvas.drawCircle(x, y, r * 0.35f, paint)
            }
            MechTarget.Kind.EGG -> {
                val hatch = (t.age / SpiderQueenMech.HATCH).coerceIn(0f, 1f)
                val wob = sin(time * (4f + 14f * hatch)) * dp(3f) * hatch
                WizardArt.glowSprite(canvas, x, y, dp(70f) * s, 0xFFC07AFF.toInt(), 0.2f + 0.4f * hatch)
                paint.color = 0xFFE8E0F0.toInt()
                rect.set(x - r * 0.75f + wob, y - r, x + r * 0.75f + wob, y + r)
                canvas.drawOval(rect, paint)
                stroke.strokeWidth = dp(1.5f)
                stroke.color = 0xFF8A6AA8.toInt()
                for (i in 0 until 4) canvas.drawLine(x - r * 0.6f + wob, y - r * 0.6f + i * r * 0.4f, x + r * 0.6f + wob, y - r * 0.4f + i * r * 0.4f, stroke)
            }
            MechTarget.Kind.TURRET -> {
                val reload = (t.age / EngineerMech.TURRET_RELOAD).coerceIn(0f, 1f)
                paint.color = 0xFF5A4A30.toInt()
                rect.set(x - r, y - r * 0.2f, x + r, y + r)
                canvas.drawRoundRect(rect, dp(6f), dp(6f), paint)
                paint.color = 0xFF8A7448.toInt()
                canvas.drawCircle(x, y - r * 0.2f, r * 0.6f, paint)
                stroke.strokeWidth = dp(8f) * s
                stroke.color = 0xFF3A3020.toInt()
                canvas.drawLine(x, y - r * 0.2f, x - t.lane * r * 0.3f, y + r * 1.1f, stroke)
                WizardArt.glowSprite(canvas, x, y - r * 0.2f, dp(30f) + dp(30f) * reload, 0xFFFFD070.toInt(), 0.3f + 0.6f * reload)
            }
            MechTarget.Kind.JEWEL -> {
                WizardArt.glowSprite(canvas, x, y, dp(90f) * s, 0xFFFFE070.toInt(), 0.4f + 0.15f * sin(time * 4f))
                path.rewind()
                path.moveTo(x, y - r * 1.2f); path.lineTo(x + r * 0.8f, y); path.lineTo(x, y + r * 1.2f); path.lineTo(x - r * 0.8f, y); path.close()
                paint.color = 0xFFE0A020.toInt()
                canvas.drawPath(path, paint)
                paint.color = 0xFFFFF0B0.toInt()
                path.rewind()
                path.moveTo(x, y - r * 1.2f); path.lineTo(x + r * 0.35f, y); path.lineTo(x, y + r * 0.4f); path.lineTo(x - r * 0.35f, y); path.close()
                canvas.drawPath(path, paint)
                // A beam to the king.
                addStroke.strokeWidth = dp(2f)
                addStroke.color = a(0xFFFFE070.toInt(), 0.4f)
                canvas.drawLine(x, y, sc.foeX, sc.foeY, addStroke)
            }
            MechTarget.Kind.WISP -> {
                val bob = sin(time * 3f + t.lane) * dp(8f)
                WizardArt.glowSprite(canvas, x, y + bob, dp(70f) * s, 0xFFA0FFD8.toInt(), 0.6f)
                WizardArt.glowSprite(canvas, x, y + bob, dp(24f) * s, 0xFFFFFFFF.toInt(), 0.9f)
                paint.color = 0xFF0E3A2A.toInt()
                canvas.drawCircle(x - r * 0.2f, y + bob - r * 0.1f, r * 0.08f, paint)
                canvas.drawCircle(x + r * 0.2f, y + bob - r * 0.1f, r * 0.08f, paint)
            }
        }
        if (t.hitFlash > 0f) WizardArt.glowSprite(canvas, x, y, dp(70f), 0xFFFFFFFF.toInt(), 0.6f * t.hitFlash)
        if (t.alive) {
            // Its HP.
            val w = dp(56f)
            paint.color = 0xAA06040C.toInt()
            rect.set(x - w / 2f, y - dp(52f), x + w / 2f, y - dp(46f))
            canvas.drawRect(rect, paint)
            paint.color = theme
            rect.set(x + w / 2f - w * t.hp / t.maxHp, y - dp(52f), x + w / 2f, y - dp(46f))
            canvas.drawRect(rect, paint)
        }
    }

    // ------------------------------------------------------------------
    // Projectiles
    // ------------------------------------------------------------------

    /** Draws a boss projectile of chapters 6-9; false for kinds it doesn't know. */
    fun drawShot(canvas: Canvas, p: Projectile, x: Float, y: Float): Boolean {
        val spin = time * 6f + p.id
        when (p.kind) {
            ShotKind.THORN -> {
                WizardArt.glowSprite(canvas, x, y, dp(50f), 0xFF9AFF7A.toInt(), 0.5f)
                spike(canvas, x, y, dp(22f), 0xFF3A8A2A.toInt(), 0xFFB8FF9A.toInt())
            }
            ShotKind.ARROW -> {
                WizardArt.glowSprite(canvas, x, y, dp(46f), glow, 0.5f)
                stroke.strokeWidth = dp(3f)
                stroke.color = 0xFFD8D0B0.toInt()
                canvas.drawLine(x, y - dp(26f), x, y + dp(10f), stroke)
                spike(canvas, x, y + dp(10f), dp(10f), 0xFFE0E8F0.toInt(), 0xFFFFFFFF.toInt())
                stroke.color = glow
                canvas.drawLine(x - dp(6f), y - dp(30f), x, y - dp(22f), stroke)
                canvas.drawLine(x + dp(6f), y - dp(30f), x, y - dp(22f), stroke)
            }
            ShotKind.WEB -> {
                WizardArt.glowSprite(canvas, x, y, dp(56f), 0xFFE0D0FF.toInt(), 0.45f)
                stroke.strokeWidth = dp(1.5f)
                stroke.color = 0xFFF4F0FF.toInt()
                for (i in 0 until 6) {
                    val an = i * 1.047f + spin * 0.2f
                    canvas.drawLine(x, y, x + cos(an) * dp(20f), y + sin(an) * dp(20f), stroke)
                }
                canvas.drawCircle(x, y, dp(8f), stroke)
                canvas.drawCircle(x, y, dp(15f), stroke)
            }
            ShotKind.SPIRIT -> {
                WizardArt.glowSprite(canvas, x, y, dp(70f), glow, 0.55f)
                WizardArt.glowSprite(canvas, x, y, dp(22f), 0xFFFFFFFF.toInt(), 0.9f)
                paint.color = 0xFF0A2A20.toInt()
                canvas.drawCircle(x - dp(5f), y - dp(2f), dp(2.5f), paint)
                canvas.drawCircle(x + dp(5f), y - dp(2f), dp(2.5f), paint)
            }
            ShotKind.LEAF -> {
                canvas.save()
                canvas.rotate(spin * 40f, x, y)
                path.rewind()
                path.moveTo(x, y - dp(14f)); path.quadTo(x + dp(10f), y, x, y + dp(14f)); path.quadTo(x - dp(10f), y, x, y - dp(14f))
                paint.color = 0xFFE07A2A.toInt()
                canvas.drawPath(path, paint)
                canvas.restore()
            }
            ShotKind.SEED -> {
                WizardArt.glowSprite(canvas, x, y, dp(60f), 0xFF9AE070.toInt(), 0.45f)
                paint.color = 0xFF6A4A20.toInt()
                rect.set(x - dp(10f), y - dp(15f), x + dp(10f), y + dp(15f))
                canvas.drawOval(rect, paint)
                WizardArt.glowSprite(canvas, x, y - dp(6f), dp(12f), 0xFFB8FF9A.toInt(), 0.9f)
            }
            ShotKind.NOTE -> {
                WizardArt.glowSprite(canvas, x, y, dp(56f), glow, 0.5f)
                text.textSize = dp(34f)
                text.color = 0xFFE8FAFF.toInt()
                canvas.drawText(if (p.id % 2 == 0) "♪" else "♫", x, y + dp(12f), text)
            }
            ShotKind.CANNON -> {
                WizardArt.glowSprite(canvas, x, y, dp(56f), glow, 0.4f)
                paint.color = 0xFF14181C.toInt()
                canvas.drawCircle(x, y, dp(14f), paint)
                WizardArt.glowSprite(canvas, x - dp(4f), y - dp(4f), dp(8f), 0xFFFFFFFF.toInt(), 0.5f)
            }
            ShotKind.JOLT -> {
                WizardArt.glowSprite(canvas, x, y, dp(60f), glow, 0.6f)
                addStroke.strokeWidth = dp(2f)
                addStroke.color = a(0xFFF0D0FF.toInt(), 0.95f)
                for (i in 0 until 4) {
                    val an = spin + i * 1.571f
                    canvas.drawLine(x, y, x + cos(an) * dp(16f) + rnd(dp(4f)), y + sin(an) * dp(16f) + rnd(dp(4f)), addStroke)
                }
            }
            ShotKind.CLAW -> {
                WizardArt.glowSprite(canvas, x, y, dp(80f), theme, 0.5f)
                paint.color = 0xFFC0402A.toInt()
                path.rewind()
                path.moveTo(x - dp(18f), y - dp(14f)); path.quadTo(x - dp(22f), y + dp(16f), x, y + dp(18f))
                path.quadTo(x + dp(22f), y + dp(16f), x + dp(18f), y - dp(14f)); path.lineTo(x + dp(6f), y + dp(4f)); path.lineTo(x - dp(6f), y + dp(4f)); path.close()
                canvas.drawPath(path, paint)
            }
            ShotKind.TIDE -> {
                val g = if (p.baseDamage > 14f) 1.6f else 1f
                WizardArt.glowSprite(canvas, x, y, dp(64f) * g, 0xFF3AA8FF.toInt(), 0.55f)
                paint.color = a(0xFF1A6ACC.toInt(), 0.85f)
                canvas.drawCircle(x, y, dp(14f) * g, paint)
                WizardArt.glowSprite(canvas, x - dp(4f), y - dp(5f), dp(10f) * g, 0xFFFFFFFF.toInt(), 0.7f)
            }
            ShotKind.GEAR -> {
                WizardArt.glowSprite(canvas, x, y, dp(46f), 0xFFFFD070.toInt(), 0.4f)
                gear(canvas, x, y, dp(13f), spin * 60f)
            }
            ShotKind.RUNE -> {
                WizardArt.glowSprite(canvas, x, y, dp(60f), glow, 0.5f)
                paint.color = 0xFF3A3A4A.toInt()
                rect.set(x - dp(14f), y - dp(14f), x + dp(14f), y + dp(14f))
                canvas.drawRoundRect(rect, dp(4f), dp(4f), paint)
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = a(glow, 0.95f)
                canvas.drawLine(x - dp(6f), y - dp(8f), x + dp(6f), y + dp(8f), addStroke)
                canvas.drawLine(x + dp(6f), y - dp(8f), x - dp(2f), y, addStroke)
            }
            ShotKind.FEATHER -> {
                canvas.save()
                canvas.rotate(sin(spin) * 25f, x, y)
                WizardArt.glowSprite(canvas, x, y, dp(46f), glow, 0.4f)
                path.rewind()
                path.moveTo(x, y + dp(20f)); path.quadTo(x + dp(12f), y, x, y - dp(20f)); path.quadTo(x - dp(12f), y, x, y + dp(20f))
                paint.color = 0xFFF0E0C0.toInt()
                canvas.drawPath(path, paint)
                stroke.strokeWidth = dp(1.5f)
                stroke.color = 0xFF8A6A40.toInt()
                canvas.drawLine(x, y + dp(22f), x, y - dp(18f), stroke)
                canvas.restore()
            }
            ShotKind.POTION -> {
                val c = when (p.tag) { 0 -> 0xFFFF4A2A.toInt(); 1 -> 0xFF6AFF4A.toInt(); else -> 0xFF4A8AFF.toInt() }
                canvas.save()
                canvas.rotate(spin * 50f, x, y)
                WizardArt.glowSprite(canvas, x, y, dp(52f), c, 0.55f)
                paint.color = a(c, 0.9f)
                canvas.drawCircle(x, y + dp(4f), dp(11f), paint)
                paint.color = 0xFFD8E8F0.toInt()
                canvas.drawRect(x - dp(4f), y - dp(14f), x + dp(4f), y - dp(5f), paint)
                paint.color = 0xFF8A5A30.toInt()
                canvas.drawRect(x - dp(5f), y - dp(17f), x + dp(5f), y - dp(13f), paint)
                canvas.restore()
            }
            ShotKind.KEY -> {
                canvas.save()
                canvas.rotate(spin * 30f, x, y)
                WizardArt.glowSprite(canvas, x, y, dp(50f), 0xFFFFE6A0.toInt(), 0.5f)
                stroke.strokeWidth = dp(4f)
                stroke.color = 0xFFE0B040.toInt()
                canvas.drawCircle(x, y - dp(9f), dp(7f), stroke)
                canvas.drawLine(x, y - dp(2f), x, y + dp(16f), stroke)
                canvas.drawLine(x, y + dp(10f), x + dp(6f), y + dp(10f), stroke)
                canvas.drawLine(x, y + dp(15f), x + dp(6f), y + dp(15f), stroke)
                canvas.restore()
            }
            ShotKind.DEBRIS -> {
                canvas.save()
                canvas.rotate(spin * 20f, x, y)
                WizardArt.glowSprite(canvas, x, y, dp(80f), 0xFFFFD050.toInt(), 0.35f)
                paint.color = 0xFF8A8070.toInt()
                path.rewind()
                path.moveTo(x - dp(24f), y - dp(8f)); path.lineTo(x - dp(6f), y - dp(22f)); path.lineTo(x + dp(20f), y - dp(14f))
                path.lineTo(x + dp(24f), y + dp(10f)); path.lineTo(x + dp(2f), y + dp(22f)); path.lineTo(x - dp(18f), y + dp(14f)); path.close()
                canvas.drawPath(path, paint)
                paint.color = 0xFFE0C060.toInt()
                canvas.drawRect(x - dp(10f), y - dp(4f), x + dp(8f), y, paint)
                canvas.restore()
            }
            ShotKind.STAR -> {
                val g = if (p.baseDamage > 15f) 1.8f else 1f
                WizardArt.glowSprite(canvas, x, y, dp(70f) * g, glow, 0.6f)
                star(canvas, x, y, dp(16f) * g, spin * 0.4f, 0xFFFFF4C0.toInt())
            }
            ShotKind.VOID -> {
                WizardArt.glowSprite(canvas, x, y, dp(70f), glow, 0.5f)
                paint.color = 0xFF030108.toInt()
                canvas.drawCircle(x, y, dp(14f), paint)
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = a(glow, 0.9f)
                rect.set(x - dp(20f), y - dp(8f), x + dp(20f), y + dp(8f))
                canvas.save()
                canvas.rotate(spin * 30f, x, y)
                canvas.drawOval(rect, addStroke)
                canvas.restore()
            }
            ShotKind.DOOM -> {
                WizardArt.glowSprite(canvas, x, y, dp(110f), 0xFF6A2AC8.toInt(), 0.55f)
                paint.color = 0xFF0A0418.toInt()
                canvas.drawCircle(x, y, dp(20f), paint)
                WizardArt.glowSprite(canvas, x - dp(7f), y - dp(3f), dp(9f), 0xFFE08AFF.toInt(), 1f)
                WizardArt.glowSprite(canvas, x + dp(7f), y - dp(3f), dp(9f), 0xFFE08AFF.toInt(), 1f)
            }
            ShotKind.TIME_ECHO -> {
                val echo = p.baseDamage < 7f
                WizardArt.glowSprite(canvas, x, y, dp(56f), glow, if (echo) 0.3f else 0.55f)
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = a(0xFFFFE6A0.toInt(), if (echo) 0.5f else 0.95f)
                canvas.drawCircle(x, y, dp(14f), addStroke)
                canvas.drawLine(x, y, x + cos(spin) * dp(10f), y + sin(spin) * dp(10f), addStroke)
                canvas.drawLine(x, y, x + cos(spin * 0.1f) * dp(7f), y + sin(spin * 0.1f) * dp(7f), addStroke)
            }
            else -> return false
        }
        return true
    }

    private fun spike(canvas: Canvas, x: Float, y: Float, r: Float, c: Int, tip: Int) {
        path.rewind()
        path.moveTo(x, y + r)
        path.lineTo(x + r * 0.4f, y - r * 0.6f)
        path.lineTo(x - r * 0.4f, y - r * 0.6f)
        path.close()
        paint.color = c
        canvas.drawPath(path, paint)
        WizardArt.glowSprite(canvas, x, y + r * 0.8f, r * 0.5f, tip, 0.9f)
    }

    private fun gear(canvas: Canvas, x: Float, y: Float, r: Float, deg: Float) {
        canvas.save()
        canvas.rotate(deg, x, y)
        paint.color = 0xFFB89A50.toInt()
        for (i in 0 until 8) {
            canvas.save()
            canvas.rotate(i * 45f, x, y)
            canvas.drawRect(x - r * 0.22f, y - r * 1.3f, x + r * 0.22f, y - r * 0.8f, paint)
            canvas.restore()
        }
        canvas.drawCircle(x, y, r, paint)
        paint.color = 0xFF3A3020.toInt()
        canvas.drawCircle(x, y, r * 0.4f, paint)
        canvas.restore()
    }

    private fun star(canvas: Canvas, x: Float, y: Float, r: Float, rot: Float, color: Int) {
        path.rewind()
        for (i in 0 until 10) {
            val an = rot - 1.571f + i * 0.6283f
            val rr = if (i % 2 == 0) r else r * 0.45f
            if (i == 0) path.moveTo(x + cos(an) * rr, y + sin(an) * rr) else path.lineTo(x + cos(an) * rr, y + sin(an) * rr)
        }
        path.close()
        paint.color = color
        canvas.drawPath(path, paint)
    }

    fun emitTrail(p: Projectile, x: Float, y: Float, n: Int): Boolean {
        val ps = fx.particles
        val c = when (p.kind) {
            ShotKind.THORN, ShotKind.SEED -> 0xFF9AFF7A.toInt()
            ShotKind.ARROW, ShotKind.SPIRIT, ShotKind.JOLT, ShotKind.RUNE, ShotKind.FEATHER, ShotKind.STAR, ShotKind.VOID, ShotKind.TIME_ECHO -> glow
            ShotKind.WEB -> 0xFFE0D0FF.toInt()
            ShotKind.LEAF -> 0xFFFF8A3A.toInt()
            ShotKind.NOTE -> 0xFF8AE8FF.toInt()
            ShotKind.CANNON -> 0xFF606870.toInt()
            ShotKind.CLAW -> theme
            ShotKind.TIDE -> 0xFF5AC8FF.toInt()
            ShotKind.GEAR, ShotKind.KEY, ShotKind.DEBRIS -> 0xFFFFD070.toInt()
            ShotKind.POTION -> when (p.tag) { 0 -> 0xFFFF4A2A.toInt(); 1 -> 0xFF6AFF4A.toInt(); else -> 0xFF4A8AFF.toInt() }
            ShotKind.DOOM -> 0xFF9A4AFF.toInt()
            else -> return false
        }
        if (p.kind == ShotKind.CANNON || p.kind == ShotKind.DEBRIS) {
            if (Random.nextFloat() < 0.6f) ps.spawn(PK.SMOKE, x + rnd(dp(8f)), y + rnd(dp(8f)), rnd(dp(20f)), -dp(15f), 0.5f, dp(8f), dp(18f), 0xFF3A3A40.toInt(), 0xFF3A3A40.toInt(), 1f, 0f)
        } else repeat(max(1, n / 2)) {
            ps.spawn(PK.GLOW, x + rnd(dp(10f)), y + rnd(dp(10f)), rnd(dp(30f)), -dp(20f), 0.45f, dp(8f), dp(2f), c, c, 1f, 0f)
        }
        return true
    }

    // ------------------------------------------------------------------
    // Moments
    // ------------------------------------------------------------------

    fun announce(msg: String, color: Int, onMe: Boolean) {
        val x = if (onMe) sc.meX else sc.foeX
        val y = if (onMe) sc.meY - dp(130f) else sc.foeY + dp(150f)
        fx.addText(x, y, msg, color, fx.fitSize(msg, dp(24f), sc.w * 0.9f), 1.3f, vy = -dp(25f))
    }

    fun onSpecial(sp: BossBrain.Special, released: Boolean) {
        val ps = fx.particles
        when (sp) {
            BossBrain.Special.BLOOM, BossBrain.Special.BROOD, BossBrain.Special.BUILD ->
                if (released) SoundEngine.play(Sfx.CRYSTAL, 0.8f, 1.2f) else SoundEngine.play(Sfx.SHIELD_HUM, 0.5f, 1.3f)
            BossBrain.Special.HUNT, BossBrain.Special.DEEP_BITE, BossBrain.Special.DOOM -> if (!released) {
                SoundEngine.play(Sfx.SHIELD_HUM, 0.7f, 0.7f); Haptics.tick()
            } else SoundEngine.play(Sfx.WHOOSH, 1f, 1.2f)
            BossBrain.Special.MASK, BossBrain.Special.GATE -> if (released) {
                fx.addRing(sc.foeX, sc.foeY, dp(20f), dp(160f), theme, 0.5f, dp(6f))
                SoundEngine.play(Sfx.GONG, 0.6f, 1.4f)
            }
            BossBrain.Special.SOUL_STORM, BossBrain.Special.PULSE, BossBrain.Special.RUNE_SLAM, BossBrain.Special.CLAW_SMASH,
            BossBrain.Special.BROADSIDE, BossBrain.Special.DEBRIS -> if (!released) {
                SoundEngine.play(Sfx.GONG, 0.6f, 0.7f)
                sc.screen.shake(dp(5f))
            } else {
                sc.screen.shake(dp(12f))
                SoundEngine.play(Sfx.BIG_BOOM, 0.7f, 0.9f)
            }
            BossBrain.Special.SONG -> if (released) SoundEngine.play(Sfx.SHIELD_HUM, 0.9f, 1.8f)
            BossBrain.Special.GHOST, BossBrain.Special.SUBMERGE -> if (released) {
                ps.smoke(sc.foeX, sc.foeY, 18, dp(50f), if (sp == BossBrain.Special.GHOST) 0xFF2A4A44.toInt() else 0xFF0A3A6A.toInt(), 1.2f)
                SoundEngine.play(Sfx.WHOOSH, 0.9f, 0.6f)
            }
            BossBrain.Special.WHIRL, BossBrain.Special.VOID_PULL -> if (!released) SoundEngine.play(Sfx.VORTEX, 0.8f, 0.6f) else {
                sc.screen.shake(dp(10f))
                SoundEngine.play(Sfx.VORTEX, 1f, 0.8f)
            }
            BossBrain.Special.TIDAL -> if (!released) SoundEngine.play(Sfx.RUMBLE, 0.8f, 0.8f) else {
                sc.screen.shake(dp(14f))
                SoundEngine.play(Sfx.BIG_BOOM, 0.8f, 0.7f)
            }
            BossBrain.Special.SCREECH -> if (released) {
                fx.addText(sc.foeX, sc.foeY - dp(140f), tr(R.string.expansionbosslayer_kreeeaa), glow, dp(34f), 1.1f)
                sc.screen.shake(dp(6f))
                SoundEngine.play(Sfx.WHOOSH, 1f, 2.2f)
            }
            BossBrain.Special.ELIXIR -> if (!released) SoundEngine.play(Sfx.HEAL, 0.6f, 0.6f) else SoundEngine.play(Sfx.HEAL, 0.9f, 1f)
            BossBrain.Special.DECREE -> if (released) {
                sc.screen.flash(glow, 0.35f)
                SoundEngine.play(Sfx.GONG, 0.9f, 0.8f)
            }
            BossBrain.Special.STAR_BEAM, BossBrain.Special.SUPERNOVA -> if (!released) SoundEngine.play(Sfx.SHIELD_HUM, 0.8f, 0.5f) else {
                sc.screen.flash(if (sp == BossBrain.Special.SUPERNOVA) 0xFFFFF0A0.toInt() else glow, 0.6f)
                sc.screen.shake(dp(14f))
                SoundEngine.play(Sfx.LIGHTNING, 1f, 0.5f)
            }
            BossBrain.Special.PROPHECY -> if (released) {
                sc.screen.flash(glow, 0.3f)
                SoundEngine.play(Sfx.GONG, 0.8f, 1.6f)
            }
            BossBrain.Special.SWAP, BossBrain.Special.AGE -> if (!released) SoundEngine.play(Sfx.TICK, 1f, 0.5f) else SoundEngine.play(Sfx.VORTEX, 0.8f, 1.4f)
            else -> Unit
        }
    }

    fun onCue(c: BossBrain.Cue, lane: Float, amount: Float) {
        val ps = fx.particles
        when (c) {
            BossBrain.Cue.TARGET_SPAWN -> {
                val x = laneX(lane)
                fx.addRing(x, sc.foeY + dp(30f), dp(10f), dp(90f), theme, 0.5f, dp(5f))
                ps.sparks(x, sc.foeY + dp(30f), 30, dp(500f), glow, dp(2.5f), 0.5f, 0f)
            }
            BossBrain.Cue.TARGET_HIT -> {
                val x = laneX(lane)
                ps.sparks(x, sc.foeY + dp(30f), 14, dp(400f), 0xFFFFFFFF.toInt(), dp(2.5f), 0.4f, dp(300f))
                if (amount.roundToInt() >= 1) fx.addText(x, sc.foeY - dp(30f), ExpansionMech.ltr("-${amount.roundToInt()}"), 0xFFFFE08A.toInt(), dp(20f), 0.8f)
                SoundEngine.play(Sfx.HIT, 0.5f, 1.4f)
            }
            BossBrain.Cue.TARGET_DOWN -> {
                val x = laneX(lane)
                ps.burst(x, sc.foeY + dp(30f), 50, dp(700f), glow, dp(12f), 0.7f)
                fx.addRing(x, sc.foeY + dp(30f), dp(10f), dp(120f), 0xFFFFFFFF.toInt(), 0.5f, dp(6f))
                SoundEngine.play(Sfx.COMBO_SHATTER, 0.7f, 1.3f)
                Haptics.tick()
            }
            BossBrain.Cue.WEAK_HIT -> {
                fx.addText(laneX(lane), sc.foeY + dp(110f), tr(R.string.expansionbosslayer_strong_hit), 0xFFFFE08A.toInt(), dp(22f), 0.9f)
                ps.sparks(laneX(lane), sc.foeY, 30, dp(700f), 0xFFFFE08A.toInt(), dp(3f), 0.5f, 0f)
            }
            BossBrain.Cue.RESISTED -> if (resistCooldown <= 0f) {
                resistCooldown = 1.4f
                fx.addText(laneX(lane), sc.foeY + dp(110f), tr(R.string.expansionbosslayer_immune), 0xFFB0B0C0.toInt(), dp(22f), 0.9f)
                SoundEngine.play(Sfx.BLOCK, 0.5f, 1.3f)
            }
            BossBrain.Cue.CLEANSED -> {
                ps.burst(sc.meX, sc.meY - dp(30f), 40, dp(500f), 0xFF9AFFB0.toInt(), dp(10f), 0.6f)
                SoundEngine.play(Sfx.HEAL, 0.7f, 1.5f)
            }
            BossBrain.Cue.ABSORBED -> if (resistCooldown <= 0f) {
                resistCooldown = 1.2f
                fx.addText(laneX(lane), sc.foeY + dp(110f), if (amount.roundToInt() >= 1) ExpansionMech.ltr("+${amount.roundToInt()}") + tr(R.string.expansionbosslayer_swallowed) else tr(R.string.expansionbosslayer_went_right_through), glow, dp(22f), 0.9f)
                SoundEngine.play(Sfx.FIZZLE, 0.6f, 1.2f)
            }
            BossBrain.Cue.SNATCHED -> {
                ps.burst(laneX(lane), sc.foeY + dp(40f), 30, dp(500f), glow, dp(10f), 0.5f)
                SoundEngine.play(Sfx.WHOOSH, 1f, 1.6f)
            }
            BossBrain.Cue.SUBMERGED -> {
                fx.addRing(sc.foeX, sc.foeY + dp(70f), dp(20f), dp(200f), 0xFF5AC8FF.toInt(), 0.8f, dp(6f))
                SoundEngine.play(Sfx.WHOOSH, 0.8f, 0.5f)
            }
            BossBrain.Cue.SURFACED -> {
                ps.burst(sc.foeX, sc.foeY + dp(60f), 70, dp(900f), 0xFF8AE8FF.toInt(), dp(12f), 0.8f, PK.GLOW, 0xFF1A6ACC.toInt(), dp(600f))
                sc.screen.shake(dp(10f))
                SoundEngine.play(Sfx.BIG_BOOM, 0.6f, 1.1f)
            }
            BossBrain.Cue.DAZED -> {
                sc.screen.flash(0xFFFFFFFF.toInt(), 0.3f)
                fx.addRing(sc.foeX, sc.foeY, dp(30f), dp(220f), 0xFFFFE08A.toInt(), 0.6f, dp(8f))
                SoundEngine.play(Sfx.COMBO_SHATTER, 0.9f, 0.8f)
                Haptics.tick()
            }
            BossBrain.Cue.SUCCESS -> {
                fx.addRing(laneX(lane), sc.foeY, dp(20f), dp(150f), 0xFFFFFFFF.toInt(), 0.5f, dp(5f))
                SoundEngine.play(Sfx.CRYSTAL, 0.9f, 1.4f)
            }
            BossBrain.Cue.FAILED -> {
                sc.screen.shake(dp(6f))
                SoundEngine.play(Sfx.FIZZLE, 0.9f, 0.7f)
            }
            BossBrain.Cue.DRAIN -> {
                ps.burst(sc.meX, sc.meY - dp(30f), 30, dp(400f), 0xFFFF4A6A.toInt(), dp(10f), 0.6f)
                SoundEngine.play(Sfx.VORTEX, 0.7f, 1.3f)
            }
            else -> Unit
        }
    }
}
