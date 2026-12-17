package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.spellcast.duel.audio.Haptics
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.fx.BossArt
import com.spellcast.duel.fx.BossPose
import com.spellcast.duel.fx.ChaosBossArt
import com.spellcast.duel.fx.FxAssets
import com.spellcast.duel.fx.PK
import com.spellcast.duel.fx.ParticleSystem
import com.spellcast.duel.fx.RuneArt
import com.spellcast.duel.fx.WizardArt
import com.spellcast.duel.recognition.Pt
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Draws the mechanics of the bosses after chapter 1 on top of the duel scene: boss copies,
 * darkness, puppet strings, bats, shadow hands, their projectiles and their one-off moments.
 */
internal class BossLayer(private val sc: DuelScene, private val b: BossBrain) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val add = FxAssets.additive()
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val cut = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val path = Path()
    private val rect = RectF()
    private val pos = FloatArray(2)
    private var fireWeakCooldown = 0f
    private var armorCooldown = 0f
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD }
    /** Seconds since the God of Chaos fell (-1 = not yet): the cinematic finish. */
    private var defeatT = -1f
    /** The mechanics of chapters 6-9. */
    private val ext = ExpansionBossLayer(sc, b)

    private val fx get() = sc.fx
    private val v get() = b.visuals
    private val time get() = sc.time
    private fun dp(x: Float) = sc.dp(x)
    private fun rnd(r: Float) = (Random.nextFloat() - 0.5f) * 2f * r
    private fun laneX(lane: Float) = sc.foeX + lane * sc.laneW

    /** Later bosses are drawn here (copies, vanishing...). */
    val drawsBoss: Boolean get() = b.mech != null

    // ------------------------------------------------------------------
    // Aiming
    // ------------------------------------------------------------------

    /** The lane of the boss copy a stroke was drawn over (0 when the boss is alone). */
    fun aimLane(points: List<Pt>): Float {
        if (points.isEmpty()) return 0f
        var cx = 0f
        for (p in points) cx += p.x
        cx /= points.size
        val m = b.mech
        if (m?.freeAim == true) {
            // Any lane: drawing to the side aims to the side (against the wind).
            val l = ((cx - sc.foeX) / sc.laneW).coerceIn(-1.5f, 1.5f)
            return if (abs(l) < 0.2f) 0f else l
        }
        val lanes = b.figures.filter { it.alive }.map { it.lane }.ifEmpty { m?.aimLanes() ?: return 0f }
        return lanes.minByOrNull { abs(laneX(it) - cx) } ?: 0f
    }

    /** How visible a projectile is (hidden in a sandstorm until it is close). */
    fun shotAlpha(p: Projectile): Float = b.mech?.shotAlpha(p) ?: 1f

    // ------------------------------------------------------------------
    // Update
    // ------------------------------------------------------------------

    fun update(dt: Float) {
        fireWeakCooldown -= dt
        if (sc.engine.phase.value == Phase.COUNTDOWN) defeatT = -1f
        val ps = fx.particles
        // The real copy sparkles when it shimmers.
        for (f in b.figures) if (f.real && f.alive && f.shimmer > 0.3f && Random.nextFloat() < dt * 40f * f.shimmer) {
            ps.spawn(PK.SPARK, laneX(f.lane) + rnd(dp(60f)), sc.foeY + rnd(dp(80f)), rnd(dp(40f)), -dp(60f), 0.5f, dp(3f), dp(1f),
                0xFFFFE08A.toInt(), 0xFFFFD54A.toInt(), 1f, 0f)
        }
        if (v.vanish > 0.2f && Random.nextFloat() < dt * 30f) {
            ps.smoke(sc.foeX + rnd(dp(60f)), sc.foeY + rnd(dp(60f)), 1, dp(30f), 0xFF2A1A3A.toInt(), 0.9f)
        }
        if (v.strings > 0f && Random.nextFloat() < dt * 20f) {
            ps.spawn(PK.GLOW, sc.meX + rnd(dp(70f)), sc.meY - dp(20f) + rnd(dp(30f)), 0f, -dp(40f), 0.6f, dp(8f), dp(2f),
                b.boss.theme, b.boss.glow, 1f, 0f)
        }
        if (v.darkness > 0.5f && Random.nextFloat() < dt * 10f) {
            ps.smoke(Random.nextFloat() * sc.w, sc.h * (0.2f + Random.nextFloat() * 0.6f), 1, dp(50f), 0xFF100818.toInt(), 2f)
        }
        updateDesertAndIce(dt)
        updateChaos(dt)
        ext.update(dt)
    }

    /** A short mechanic text over the boss or the player. */
    fun announce(text: String, color: Int, onMe: Boolean) = ext.announce(text, color, onMe)

    private fun updateChaos(dt: Float) {
        armorCooldown -= dt
        val ps = fx.particles
        val w = sc.w.toFloat()
        val h = sc.h.toFloat()
        // Lava ground: embers rising around the player, more as it heats up.
        if (v.heat > 0.05f && Random.nextFloat() < dt * 50f * v.heat) {
            ps.spawn(PK.FIRE, Random.nextFloat() * w, h + dp(10f), rnd(dp(30f)), -dp(120f + Random.nextFloat() * 180f) * (0.5f + v.heat),
                1.2f, dp(7f), dp(2f), 0xFFFFC040.toInt(), 0xFFFF3010.toInt(), 0f, 0f)
        }
        // The Death Knight's cracked armor leaks green light.
        if (v.crack > 0f && Random.nextFloat() < dt * 30f) {
            ps.spawn(PK.GLOW, sc.foeX + rnd(dp(40f)), sc.foeY + rnd(dp(60f)), rnd(dp(30f)), -dp(40f), 0.6f, dp(8f), dp(2f), 0xFFB8FFD8.toInt(), b.boss.glow, 1f, 0f)
        }
        // The cinematic finish: light bursting out of the God of Chaos.
        if (defeatT >= 0f) {
            val before = defeatT
            defeatT += dt
            if (Random.nextFloat() < dt * 40f) {
                val a = Random.nextFloat() * 6.283f
                val sp = dp(600f + Random.nextFloat() * 900f)
                val cols = intArrayOf(0xFFFF5A1F.toInt(), 0xFFB46CFF.toInt(), 0xFF4FD8E8.toInt(), 0xFFFFD040.toInt(), 0xFFFFFFFF.toInt())
                ps.spawn(PK.SPARK, sc.foeX, sc.foeY, cos(a) * sp, sin(a) * sp, 1.2f, dp(4f), dp(1f), 0xFFFFFFFF.toInt(), cols[Random.nextInt(cols.size)], 1f, 0f)
            }
            if (defeatT < 2.6f) sc.screen.shake(dp(2f + defeatT * 3f))
            if (before < 2.6f && defeatT >= 2.6f) {
                sc.screen.flash(0xFFFFFFFF.toInt(), 1f)
                sc.screen.shake(dp(40f))
                fx.addRing(sc.foeX, sc.foeY, dp(30f), w * 1.4f, 0xFFFFFFFF.toInt(), 1.4f, dp(18f))
                ps.burst(sc.foeX, sc.foeY, 500, dp(1600f), b.boss.glow, dp(20f), 2f)
                fx.addText(w / 2f, h * 0.36f, tr(R.string.bosslayer_chaos_is_defeated), 0xFFFFD54A.toInt(), dp(64f), 3f, vy = -8f)
                SoundEngine.play(Sfx.BIG_BOOM, 1f, 0.5f)
                Haptics.knockout()
            }
            if (before < 3.8f && defeatT >= 3.8f) {
                fx.addText(w / 2f, h * 0.5f, tr(R.string.bosslayer_the_world_is_saved), 0xFFFFFFFF.toInt(), dp(44f), 2.5f, vy = -6f)
                SoundEngine.play(Sfx.VICTORY, 1f, 0.8f)
            }
        }
    }

    private fun updateDesertAndIce(dt: Float) {
        val ps = fx.particles
        val w = sc.w.toFloat()
        val h = sc.h.toFloat()
        // Snow carried by the wind.
        val wind = v.wind
        if (abs(wind) > 0.1f) repeat((dt * 120f * abs(wind)).toInt() + 1) {
            val x = if (wind > 0f) -dp(20f) else w + dp(20f)
            ps.spawn(PK.GLOW, x, h * (0.1f + Random.nextFloat() * 0.8f), wind * dp(900f + Random.nextFloat() * 500f), rnd(dp(60f)),
                1.6f, dp(5f + Random.nextFloat() * 4f), dp(3f), 0xFFE6F6FF.toInt(), 0xFFB8E0FF.toInt(), 0f, dp(20f))
        }
        // Sand.
        if (v.sand > 0.2f && Random.nextFloat() < dt * 40f * v.sand) {
            ps.spawn(PK.SMOKE, -dp(40f), h * (0.15f + Random.nextFloat() * 0.75f), dp(500f + Random.nextFloat() * 300f), rnd(dp(40f)),
                1.8f, dp(40f), dp(90f), 0xFFB08A4A.toInt(), 0xFF8A6A3A.toInt(), 0f, 0f)
        }
        if (v.sand > 0.2f && Random.nextFloat() < dt * 60f * v.sand) {
            ps.spawn(PK.SPARK, -dp(10f), h * Random.nextFloat(), dp(900f), rnd(dp(80f)), 1.2f, dp(2f), dp(1f), 0xFFE8C880.toInt(), 0xFFE8C880.toInt(), 0f, 0f)
        }
        // Stunned giant: dizzy stars.
        if (v.stagger > 0f && Random.nextFloat() < dt * 10f) {
            ps.spawn(PK.SPARK, sc.foeX + rnd(dp(50f)), sc.foeY - dp(110f), rnd(dp(40f)), -dp(30f), 0.6f, dp(4f), dp(1f), 0xFFFFE08A.toInt(), 0xFFFFE08A.toInt(), 0f, 0f)
        }
        // Chilled boss: frost mist.
        if (v.chill > 0f && Random.nextFloat() < dt * 15f) {
            ps.spawn(PK.GLOW, sc.foeX + rnd(dp(60f)), sc.foeY + rnd(dp(70f)), 0f, dp(20f), 0.8f, dp(10f), dp(2f), 0xFFB8F4FF.toInt(), 0xFF7FE0FF.toInt(), 0f, 0f)
        }
        // Poisoned player: green bubbles.
        if (sc.engine.me.poison > 0f && Random.nextFloat() < dt * 12f) {
            ps.spawn(PK.GLOW, sc.meX + rnd(dp(60f)), sc.meY - dp(10f) + rnd(dp(20f)), rnd(dp(10f)), -dp(50f), 0.9f, dp(7f), dp(2f), 0xFF9AFF4A.toInt(), 0xFF3A8A1A.toInt(), 0f, 0f)
        }
        // Slowed time: falling sand grains around the player.
        if (v.timeSlow > 0.3f && Random.nextFloat() < dt * 30f) {
            ps.spawn(PK.SPARK, sc.meX + rnd(w * 0.4f), sc.meY - h * 0.35f, 0f, dp(120f), 1.4f, dp(2.5f), dp(1f), 0xFFFFD27A.toInt(), 0xFFFFD27A.toInt(), 0f, 0f)
        }
    }

    // ------------------------------------------------------------------
    // The boss and its copies
    // ------------------------------------------------------------------

    /** How visible the boss is right now, 0 (gone) .. 1, the most visible figure counted. */
    fun visibility(): Float {
        (b.mech as? TwinsMech)?.let { m ->
            return (0..1).maxOf { i ->
                val f = b.figures.firstOrNull { it.lane == TwinsMech.LANES[i] }
                if (m.alive(i)) (f?.appear ?: 1f) else 1f - (f?.pop ?: 1f)
            }
        }
        if (b.figures.isEmpty()) return 1f - v.vanish * 0.9f
        return b.figures.maxOf { it.appear * (1f - it.pop) }
    }

    private var hideTotal = 0f

    /**
     * While the boss is out of reach on purpose: a pale ring around it that empties as the time
     * runs out, so the player sees both that spells won't land and when they will again.
     */
    fun drawOutOfReach(canvas: Canvas) {
        val left = b.hiddenLeft
        if (left <= 0f || sc.engine.phase.value != Phase.FIGHT) { hideTotal = 0f; return }
        hideTotal = max(hideTotal, left)
        val k = (left / hideTotal).coerceIn(0f, 1f)
        val x = sc.foeX + (b.figures.firstOrNull { it.real }?.lane ?: 0f) * sc.laneW
        val y = sc.foeY - dp(6f)
        val r = dp(84f)
        addStroke.strokeWidth = dp(5f)
        addStroke.color = ParticleSystem.withAlpha(0xFF9FD8FF.toInt(), 0.16f + 0.08f * sin(time * 5f))
        canvas.drawCircle(x, y, r, addStroke)
        addStroke.strokeWidth = dp(3f)
        addStroke.color = ParticleSystem.withAlpha(0xFFE6F6FF.toInt(), 0.8f)
        rect.set(x - r, y - r, x + r, y + r)
        canvas.drawArc(rect, -90f, 360f * k, false, addStroke)
    }

    fun drawBoss(canvas: Canvas, s: Float, pose: BossPose) {
        val foe = sc.engine.foe
        val casting = if (foe.drawing != null) foe.drawProgress else 0f
        (b.mech as? TwinsMech)?.let { drawTwins(canvas, s, it, casting); return }
        if (defeatT >= 0f && b.boss == Boss.CHAOS_GOD) { drawChaosDefeat(canvas, s, pose); return }
        if (b.figures.isEmpty()) {
            drawBehindBoss(canvas)
            val alpha = 1f - v.vanish * 0.9f
            if (alpha < 0.99f) canvas.saveLayerAlpha(0f, 0f, sc.w.toFloat(), sc.h.toFloat(), (alpha * 255).toInt())
            val sway = if (v.stagger > 0f) sin(time * 9f) * dp(6f) else 0f
            BossArt.draw(canvas, b.boss, sc.foeX + sway, sc.foeY, s, time, foe.hitFlash, casting, pose, fx)
            if (alpha < 0.99f) canvas.restore()
            drawGrabHands(canvas)
            drawTentacles(canvas)
            drawOnBoss(canvas)
            ext.drawOnBoss(canvas)
            return
        }
        for ((i, f) in b.figures.withIndex()) {
            val x = laneX(f.lane)
            val a = f.appear * (1f - f.pop)
            if (a <= 0.02f) continue
            if (f.shimmer > 0.05f) {
                WizardArt.glowSprite(canvas, x, sc.foeY, dp(130f), 0xFFFFD54A.toInt(), 0.45f * f.shimmer)
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = ParticleSystem.withAlpha(0xFFFFE08A.toInt(), 0.8f * f.shimmer)
                canvas.drawCircle(x, sc.foeY, dp(92f) + f.shimmer * dp(8f), addStroke)
            }
            val restore = a < 0.99f
            if (restore) canvas.saveLayerAlpha(0f, 0f, sc.w.toFloat(), sc.h.toFloat(), (a * 255).toInt())
            val jitter = if (!f.alive) rnd(dp(8f)) else 0f
            BossArt.draw(canvas, b.boss, x + jitter, sc.foeY, s * 0.82f, time + i * 1.7f, if (f.real) foe.hitFlash else 0f, casting, pose, fx)
            if (restore) canvas.restore()
        }
    }

    /** The Twins, each in its lane with its own HP bar; a countdown over the survivor. */
    private fun drawTwins(canvas: Canvas, s: Float, m: TwinsMech, casting: Float) {
        for (i in 0..1) {
            val x = laneX(TwinsMech.LANES[i])
            val f = b.figures.firstOrNull { it.lane == TwinsMech.LANES[i] }
            val a = if (m.alive(i)) (f?.appear ?: 1f) else 1f - (f?.pop ?: 1f)
            if (a <= 0.02f) continue
            val restore = a < 0.99f
            if (restore) canvas.saveLayerAlpha(0f, 0f, sc.w.toFloat(), sc.h.toFloat(), (a * 255).toInt())
            val jitter = if (!m.alive(i)) rnd(dp(8f)) else 0f
            val mine = if (m.alive(i) && ((sc.engine.foe.drawing == Spell.FIREBALL) == (i == 0))) casting else 0f
            ChaosBossArt.twin(canvas, x + jitter, sc.foeY, s * 0.82f, time + i * 1.3f, m.flash[i], mine, fire = i == 0)
            if (restore) canvas.restore()
            if (m.rise[i] > 0f) WizardArt.glowSprite(canvas, x, sc.foeY, dp(220f), 0xFFFFFFFF.toInt(), 0.6f * m.rise[i])
            if (!m.alive(i)) continue
            // HP bar at the twin's feet.
            val bw = dp(84f)
            val by = sc.foeY + dp(80f)
            paint.color = 0xAA000000.toInt()
            rect.set(x - bw / 2f, by, x + bw / 2f, by + dp(8f))
            canvas.drawRoundRect(rect, dp(4f), dp(4f), paint)
            paint.color = if (i == 0) ChaosBossArt.FIRE_TWIN_GLOW else ChaosBossArt.ICE_TWIN_GLOW
            rect.set(x + bw / 2f - bw * (m.hp[i] / m.max[i]).coerceIn(0f, 1f), by, x + bw / 2f, by + dp(8f))
            canvas.drawRoundRect(rect, dp(4f), dp(4f), paint)
            if (m.window > 0f) {
                // The survivor has a few seconds left before its twin rises.
                val k = m.window / TwinsMech.REVIVE_WINDOW
                addStroke.strokeWidth = dp(4f)
                addStroke.color = ParticleSystem.withAlpha(0xFFFF4A4A.toInt(), 0.9f)
                // Beside the survivor, toward the middle of the arena.
                val tx = x - TwinsMech.LANES[i] * dp(90f)
                val ty = sc.foeY - dp(30f)
                paint.color = 0xAA000000.toInt()
                canvas.drawCircle(tx, ty, dp(22f), paint)
                rect.set(tx - dp(22f), ty - dp(22f), tx + dp(22f), ty + dp(22f))
                canvas.drawArc(rect, -90f, 360f * k, false, addStroke)
                text.textSize = dp(22f)
                text.color = 0xFFFFE0E0.toInt()
                canvas.drawText("${m.window.toInt() + 1}", tx, ty + dp(8f), text)
            }
        }
    }

    /** The God of Chaos breaking apart in light. */
    private fun drawChaosDefeat(canvas: Canvas, s: Float, pose: BossPose) {
        val t = defeatT
        val x = sc.foeX
        val y = sc.foeY
        val fade = (1f - (t - 2.6f) / 0.6f).coerceIn(0f, 1f)
        if (fade > 0f) {
            if (fade < 0.99f) canvas.saveLayerAlpha(0f, 0f, sc.w.toFloat(), sc.h.toFloat(), (fade * 255).toInt())
            BossArt.draw(canvas, b.boss, x + rnd(dp(3f + t * 3f)), y, s, time, min(1f, t / 2.6f), 0f, pose, fx)
            if (fade < 0.99f) canvas.restore()
        }
        // Beams of light through the cracks.
        val n = 12
        val grow = min(1f, t / 2.6f)
        for (i in 0 until n) {
            val a = i * 6.283f / n + t * 0.4f
            val len = sc.h * (0.2f + 0.9f * grow) * (0.6f + 0.4f * sin(i * 2.3f))
            addStroke.strokeWidth = dp(10f + 16f * grow)
            addStroke.color = ParticleSystem.withAlpha(0xFFFFE6A0.toInt(), 0.25f * grow * (if (t > 2.6f) fade else 1f))
            canvas.drawLine(x, y, x + cos(a) * len, y + sin(a) * len, addStroke)
            addStroke.strokeWidth = dp(3f)
            addStroke.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.7f * grow * (if (t > 2.6f) fade else 1f))
            canvas.drawLine(x, y, x + cos(a) * len, y + sin(a) * len, addStroke)
        }
        WizardArt.glowSprite(canvas, x, y, dp(120f + 500f * grow), 0xFFFFFFFF.toInt(), 0.5f * grow * fade + 0.15f)
    }

    /** Shadow Lord: claws rising toward the player's spells while the grab charges. */
    private fun drawGrabHands(canvas: Canvas) {
        val g = v.grab
        if (g <= 0f) return
        for (side in listOf(-1f, 1f)) {
            val bx = sc.foeX + side * dp(70f)
            val by = sc.foeY + dp(40f)
            val tx = sc.foeX + side * dp(110f)
            val ty = sc.foeY + dp(40f) + g * sc.h * 0.25f
            stroke.strokeWidth = dp(14f)
            stroke.color = ParticleSystem.withAlpha(0xFF0A0412.toInt(), 0.9f)
            path.rewind()
            path.moveTo(bx, by)
            path.quadTo(bx + side * dp(60f), (by + ty) / 2f, tx, ty)
            canvas.drawPath(path, stroke)
            addStroke.strokeWidth = dp(3f)
            addStroke.color = ParticleSystem.withAlpha(b.boss.glow, 0.5f + 0.4f * g)
            canvas.drawPath(path, addStroke)
            // Fingers.
            for (k in -2..2) {
                val a = 1.57f + k * 0.35f + sin(time * 6f + k) * 0.1f
                val len = dp(28f) * (0.6f + g * 0.6f)
                stroke.strokeWidth = dp(5f)
                canvas.drawLine(tx, ty, tx + cos(a) * len, ty + sin(a) * len, stroke)
                WizardArt.glowSprite(canvas, tx + cos(a) * len, ty + sin(a) * len, dp(8f), b.boss.glow, 0.7f * g)
            }
        }
    }


    // ------------------------------------------------------------------
    // Chapters 3-4
    // ------------------------------------------------------------------

    /** The Time Wizard's clock (spinning back while he rewinds). */
    private fun drawBehindBoss(canvas: Canvas) {
        if (b.boss != Boss.TIME_WIZARD) return
        val rewinding = b.special == BossBrain.Special.REWIND
        val r = dp(118f)
        val x = sc.foeX
        val y = sc.foeY - dp(10f)
        val a = if (rewinding) 0.35f + 0.5f * b.charge else 0.22f
        WizardArt.glowSprite(canvas, x, y, r * 2.2f, b.boss.glow, a * 0.6f)
        addStroke.strokeWidth = dp(3f)
        addStroke.color = ParticleSystem.withAlpha(b.boss.glow, a + 0.2f)
        canvas.drawCircle(x, y, r, addStroke)
        for (i in 0 until 12) {
            val ang = i * 0.5236f
            val r0 = if (i % 3 == 0) r * 0.82f else r * 0.9f
            canvas.drawLine(x + cos(ang) * r0, y + sin(ang) * r0, x + cos(ang) * r, y + sin(ang) * r, addStroke)
        }
        // The hands run backwards during the ritual.
        val spin = if (rewinding) -time * 9f else time * 0.2f
        addStroke.strokeWidth = dp(4f)
        canvas.drawLine(x, y, x + cos(spin) * r * 0.75f, y + sin(spin) * r * 0.75f, addStroke)
        addStroke.strokeWidth = dp(2.5f)
        canvas.drawLine(x, y, x + cos(spin * 12f) * r * 0.92f, y + sin(spin * 12f) * r * 0.92f, addStroke)
        if (v.chill > 0f) {
            // Frozen clock.
            add.color = ParticleSystem.withAlpha(0xFF9FF4FF.toInt(), 0.25f)
            canvas.drawCircle(x, y, r, add)
        }
    }

    /** Effects drawn over a lone boss: dizzy stars, frost, the Mirror Demon's memory, the Mummy's rebirth. */
    private fun drawOnBoss(canvas: Canvas) {
        val x = sc.foeX
        val y = sc.foeY
        if (v.stagger > 0f) {
            for (i in 0 until 4) {
                val a = time * 4f + i * 1.571f
                val sx = x + cos(a) * dp(46f)
                val sy = y - dp(120f) + sin(a) * dp(12f)
                star(canvas, sx, sy, dp(9f), 0xFFFFE08A.toInt())
            }
        }
        if (v.chill > 0f) {
            WizardArt.glowSprite(canvas, x, y, dp(170f), 0xFF9FF4FF.toInt(), 0.25f + 0.1f * sin(time * 5f))
        }
        if (v.frenzy > 0f) {
            WizardArt.glowSprite(canvas, x, y, dp(190f), 0xFFFF3A3A.toInt(), 0.22f + 0.12f * sin(time * 14f))
        }
        val mem = v.mirrorSpells
        if (mem.isNotEmpty()) {
            // The spells he will throw back, held in floating mirror shards.
            for ((i, sp) in mem.withIndex()) {
                val mx = x + (if (i == 0) 1f else -1f) * dp(118f)
                val my = y - dp(70f) + sin(time * 2f + i) * dp(5f)
                paint.color = 0xCC2A1018.toInt()
                rect.set(mx - dp(32f), my - dp(40f), mx + dp(32f), my + dp(40f))
                canvas.drawOval(rect, paint)
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = ParticleSystem.withAlpha(b.boss.glow, 0.9f)
                canvas.drawOval(rect, addStroke)
                RuneArt.draw(canvas, sp, mx, my, dp(44f), sp.color, dp(2.5f))
            }
        }
        if (v.revived) WizardArt.glowSprite(canvas, x, y, dp(200f), 0xFF7AFF9A.toInt(), 0.16f + 0.08f * sin(time * 3f))
        if (v.tentacles.any { it.alive }) {
            // The tentacles shield the body: an ice dome.
            add.color = ParticleSystem.withAlpha(0xFF9FF4FF.toInt(), 0.1f)
            canvas.drawCircle(x, y, dp(110f), add)
            addStroke.strokeWidth = dp(3f)
            addStroke.color = ParticleSystem.withAlpha(0xFFB8F8FF.toInt(), 0.45f + 0.15f * sin(time * 3f))
            canvas.drawCircle(x, y, dp(110f), addStroke)
        }
        val copies = v.mimic
        if (copies.isNotEmpty()) {
            // The spells he will copy next, held in floating masks.
            for ((i, sp) in copies.withIndex()) {
                val mx = x + (if (i == 0) -1f else 1f) * dp(120f)
                val my = y - dp(60f) + sin(time * 2f + i) * dp(5f)
                WizardArt.glowSprite(canvas, mx, my, dp(90f), sp.color, 0.35f)
                paint.color = 0xDDE8E6F0.toInt()
                rect.set(mx - dp(30f), my - dp(36f), mx + dp(30f), my + dp(34f))
                canvas.drawOval(rect, paint)
                RuneArt.draw(canvas, sp, mx, my, dp(40f), sp.color, dp(3f))
            }
        }
        val seen = v.foreseen
        if (seen != null) {
            // The spell he foresees, inside a great eye.
            val ex = x - dp(124f)
            val ey = y - dp(40f)
            WizardArt.glowSprite(canvas, ex, ey, dp(110f), b.boss.glow, 0.35f + 0.1f * sin(time * 3f))
            path.rewind()
            path.moveTo(ex - dp(44f), ey)
            path.quadTo(ex, ey - dp(36f), ex + dp(44f), ey)
            path.quadTo(ex, ey + dp(36f), ex - dp(44f), ey)
            path.close()
            paint.color = 0xEE0A1A22.toInt()
            canvas.drawPath(path, paint)
            addStroke.strokeWidth = dp(2.5f)
            addStroke.color = ParticleSystem.withAlpha(b.boss.glow, 0.9f)
            canvas.drawPath(path, addStroke)
            RuneArt.draw(canvas, seen, ex, ey, dp(36f), seen.color, dp(2.5f))
        }
        if (b.boss == Boss.DEATH_KNIGHT) {
            if (v.crack > 0f) {
                // Glowing cracks across the armor.
                val k = min(1f, v.crack)
                addStroke.strokeWidth = dp(3f)
                addStroke.color = ParticleSystem.withAlpha(0xFFB8FFD8.toInt(), 0.9f * k)
                val pts = floatArrayOf(-20f, -20f, -6f, 0f, -16f, 24f, 4f, 50f, 18f, -16f, 8f, 10f, 22f, 36f)
                path.rewind()
                path.moveTo(x + dp(pts[0]), y + dp(pts[1]))
                for (i in 1 until 4) path.lineTo(x + dp(pts[i * 2]), y + dp(pts[i * 2 + 1]))
                path.moveTo(x + dp(pts[8]), y + dp(pts[9]))
                for (i in 5 until 7) path.lineTo(x + dp(pts[i * 2]), y + dp(pts[i * 2 + 1]))
                canvas.drawPath(path, addStroke)
                WizardArt.glowSprite(canvas, x, y, dp(180f), b.boss.glow, 0.25f * k)
            } else {
                // Intact armor: a faint dark sheen.
                addStroke.strokeWidth = dp(2f)
                addStroke.color = ParticleSystem.withAlpha(0xFF8A8AA0.toInt(), 0.25f + 0.1f * sin(time * 2f))
                canvas.drawCircle(x, y + dp(10f), dp(96f), addStroke)
            }
        }
        val queen = b.mech as? IceQueenMech
        if (queen != null && b.special == BossBrain.Special.SEAL) {
            // The spell she is aiming at, in frost.
            val rx = x - dp(130f)
            val ry = y - dp(30f)
            WizardArt.glowSprite(canvas, rx, ry, dp(90f), 0xFF9FF4FF.toInt(), 0.4f + 0.4f * b.charge)
            RuneArt.draw(canvas, queen.target, rx, ry, dp(56f), 0xFFE6FAFF.toInt(), dp(3f))
        }
    }

    private fun star(canvas: Canvas, x: Float, y: Float, r: Float, color: Int) {
        path.rewind()
        for (i in 0 until 10) {
            val a = -1.571f + i * 0.6283f
            val rr = if (i % 2 == 0) r else r * 0.45f
            if (i == 0) path.moveTo(x + cos(a) * rr, y + sin(a) * rr) else path.lineTo(x + cos(a) * rr, y + sin(a) * rr)
        }
        path.close()
        paint.color = color
        canvas.drawPath(path, paint)
        WizardArt.glowSprite(canvas, x, y, r * 2.5f, color, 0.5f)
    }

    /** The Kraken's tentacles rising from the ice at their lanes, with their HP bars. */
    private fun drawTentacles(canvas: Canvas) {
        if (v.tentacles.isEmpty()) return
        val base = sc.foeGroundY + dp(10f)
        for (t in v.tentacles) {
            val a = t.appear * (1f - t.pop)
            if (a <= 0.02f) continue
            val x = laneX(t.lane)
            val height = dp(130f) * a * (1f + t.raise * 0.2f)
            val sway = sin(time * 2f + t.lane * 2f) * dp(16f)
            val sx = x
            val ex = x + sway - t.lane * t.raise * dp(30f)
            val ey = base - height
            val segs = 14
            var tipX = ex
            var tipY = ey
            for (i in segs downTo 0) {
                val k = i / segs.toFloat()
                val px = sx + (ex - sx) * k + sin(k * 3.2f + time * 2.5f + t.lane) * dp(14f) * k + t.lane * k * k * dp(-40f)
                val py = base + (ey - base) * k
                val r = dp(24f) * (1f - k * 0.8f)
                if (i == segs) { tipX = px; tipY = py }
                paint.color = ParticleSystem.lerpColor(0xFF1A4A5A.toInt(), 0xFFFFFFFF.toInt(), t.hitFlash * 0.7f)
                canvas.drawCircle(px, py, r, paint)
                if (i % 2 == 0 && k < 0.85f) {
                    paint.color = 0xFF8AD8E0.toInt()
                    canvas.drawCircle(px - r * 0.45f, py, r * 0.28f, paint)
                }
            }
            // Ice crust on the tip and a glow.
            WizardArt.glowSprite(canvas, tipX, tipY, dp(40f), b.boss.glow, 0.5f)
            if (t.alive) {
                val bw = dp(70f)
                val by = base + dp(20f)
                paint.color = 0xAA000000.toInt()
                rect.set(x - bw / 2f, by, x + bw / 2f, by + dp(7f))
                canvas.drawRoundRect(rect, dp(3f), dp(3f), paint)
                paint.color = b.boss.glow
                rect.set(x + bw / 2f - bw * (t.hp / t.maxHp), by, x + bw / 2f, by + dp(7f))
                canvas.drawRoundRect(rect, dp(3f), dp(3f), paint)
            }
        }
    }

    /** Wind arrows, sand haze and the slowed-time tint (drawn over the arena). */
    private fun drawWeather(canvas: Canvas) {
        val w = sc.w.toFloat()
        val h = sc.h.toFloat()
        val dir = if (v.windComing != 0f) v.windComing else if (abs(v.wind) > 0.15f) v.wind else 0f
        if (dir != 0f) {
            val strong = abs(v.wind) > 0.5f
            val a = if (strong) 0.75f else 0.45f + 0.35f * sin(time * 10f)
            val sgn = if (dir > 0f) 1f else -1f
            for (row in 0 until 3) {
                val y = h * (0.3f + row * 0.12f)
                val off = ((time * 0.8f + row * 0.33f) % 1f) * w * 0.3f * sgn
                val x = w / 2f + off
                addStroke.strokeWidth = dp(5f)
                addStroke.color = ParticleSystem.withAlpha(0xFFE6F6FF.toInt(), a)
                canvas.drawLine(x - sgn * dp(70f), y, x + sgn * dp(70f), y, addStroke)
                canvas.drawLine(x + sgn * dp(70f), y, x + sgn * dp(44f), y - dp(20f), addStroke)
                canvas.drawLine(x + sgn * dp(70f), y, x + sgn * dp(44f), y + dp(20f), addStroke)
            }
        }
        if (v.sand > 0.02f) {
            paint.color = ParticleSystem.withAlpha(0xFF8A6430.toInt(), 0.38f * v.sand)
            canvas.drawRect(0f, 0f, w, h, paint)
        }
        if (v.heat > 0.02f) drawLava(canvas, w, h)
        if (v.timeSlow > 0.02f) {
            // Sepia veil and an hourglass over the player.
            paint.color = ParticleSystem.withAlpha(0xFF6A4A18.toInt(), 0.3f * v.timeSlow)
            canvas.drawRect(0f, sc.meY - h * 0.45f, w, h, paint)
            hourglass(canvas, sc.meX + dp(110f), sc.meY - dp(80f), dp(26f), v.timeSlow)
        }
    }

    /** The lava rising under the player; it glows red once it burns. */
    private fun drawLava(canvas: Canvas, w: Float, h: Float) {
        val heat = v.heat
        val top = h - h * (0.04f + 0.16f * heat)
        path.rewind()
        path.moveTo(0f, h)
        var x = 0f
        val step = w / 24f
        while (x <= w + step) {
            path.lineTo(x, top + sin(x / dp(40f) + time * 2.5f) * dp(6f) + sin(x / dp(17f) - time * 4f) * dp(3f))
            x += step
        }
        path.lineTo(w, h)
        path.close()
        val burning = heat > LavaDemonMech.BURN_FROM
        paint.shader = android.graphics.LinearGradient(0f, top, 0f, h,
            ParticleSystem.withAlpha(if (burning) 0xFFFFA020.toInt() else 0xFFFF6A10.toInt(), 0.55f + 0.3f * heat),
            ParticleSystem.withAlpha(0xFF8A1A04.toInt(), 0.85f), android.graphics.Shader.TileMode.CLAMP)
        canvas.drawPath(path, paint)
        paint.shader = null
        addStroke.strokeWidth = dp(3f)
        addStroke.color = ParticleSystem.withAlpha(0xFFFFE070.toInt(), 0.5f + 0.4f * heat)
        canvas.drawPath(path, addStroke)
        if (burning) {
            paint.color = ParticleSystem.withAlpha(0xFFFF3010.toInt(), 0.12f * (0.6f + 0.4f * sin(time * 8f)))
            canvas.drawRect(0f, 0f, w, h, paint)
        }
        // A heat gauge beside the player.
        val gx = sc.meX - dp(130f)
        val gy = sc.meY - dp(60f)
        val gh = dp(80f)
        paint.color = 0xAA000000.toInt()
        rect.set(gx - dp(6f), gy, gx + dp(6f), gy + gh)
        canvas.drawRoundRect(rect, dp(6f), dp(6f), paint)
        paint.color = ParticleSystem.lerpColor(0xFFFFC040.toInt(), 0xFFFF2010.toInt(), heat)
        rect.set(gx - dp(4f), gy + gh * (1f - heat), gx + dp(4f), gy + gh - dp(2f))
        canvas.drawRoundRect(rect, dp(4f), dp(4f), paint)
        stroke.strokeWidth = dp(1.5f)
        stroke.color = 0xFFFFFFFF.toInt()
        val mark = gy + gh * (1f - LavaDemonMech.BURN_FROM)
        canvas.drawLine(gx - dp(9f), mark, gx + dp(9f), mark, stroke)
        WizardArt.glowSprite(canvas, gx, gy + gh * (1f - heat), dp(26f), 0xFFFF6A10.toInt(), 0.6f)
    }

    private fun hourglass(canvas: Canvas, x: Float, y: Float, r: Float, a: Float) {
        val c = ParticleSystem.withAlpha(0xFFFFD27A.toInt(), a)
        stroke.strokeWidth = dp(3f)
        stroke.color = c
        path.rewind()
        path.moveTo(x - r, y - r * 1.4f); path.lineTo(x + r, y - r * 1.4f); path.lineTo(x - r, y + r * 1.4f); path.lineTo(x + r, y + r * 1.4f); path.close()
        canvas.drawPath(path, stroke)
        val fall = (time * 0.4f) % 1f
        paint.color = c
        path.rewind()
        path.moveTo(x - r * (1f - fall) * 0.8f, y - r * 1.2f * (1f - fall)); path.lineTo(x + r * (1f - fall) * 0.8f, y - r * 1.2f * (1f - fall)); path.lineTo(x, y); path.close()
        canvas.drawPath(path, paint)
        path.rewind()
        path.moveTo(x - r * fall * 0.8f, y + r * 1.3f); path.lineTo(x + r * fall * 0.8f, y + r * 1.3f); path.lineTo(x, y + r * 1.3f - r * fall); path.close()
        canvas.drawPath(path, paint)
        WizardArt.glowSprite(canvas, x, y, r * 3f, 0xFFFFD27A.toInt(), 0.3f * a)
    }

    // ------------------------------------------------------------------
    // Mechanic overlays
    // ------------------------------------------------------------------

    fun drawUnder(canvas: Canvas) {
        drawStrings(canvas)
        drawLatchedBats(canvas)
        ext.drawUnder(canvas)
    }

    /** Puppeteer: strings from his hands to the player, and a copy of your stroke at his side. */
    private fun drawStrings(canvas: Canvas) {
        val charging = b.special == BossBrain.Special.PUPPET
        val k = if (v.strings > 0f) 1f else if (charging) b.charge else 0f
        if (k <= 0f) return
        val c = b.boss.theme
        for (i in 0 until 4) {
            val sx = sc.foeX + (i - 1.5f) * dp(26f)
            val sy = sc.foeY - dp(70f)
            val ex = sc.meX + (i - 1.5f) * dp(60f)
            val ey = sc.meY - dp(30f)
            val my = sc.foeY + (sc.meY - sc.foeY) * k
            path.rewind()
            path.moveTo(sx, sy)
            path.quadTo((sx + ex) / 2f + sin(time * 3f + i) * dp(30f), (sy + my) / 2f + dp(40f), sx + (ex - sx) * k, sy + (ey - sy) * k)
            addStroke.strokeWidth = dp(1.6f)
            addStroke.color = ParticleSystem.withAlpha(c, 0.85f)
            canvas.drawPath(path, addStroke)
            addStroke.strokeWidth = dp(5f)
            addStroke.color = ParticleSystem.withAlpha(c, 0.18f)
            canvas.drawPath(path, addStroke)
        }
        if (v.strings > 0f) {
            // The puppeteer mirrors what you draw, in purple, next to him.
            add.color = ParticleSystem.withAlpha(c, 0.85f)
            sc.input.forEachTrailPoint(2) { x, y, _ ->
                val mx = sc.foeX + (x - sc.w / 2f) * 0.45f
                val my = sc.foeY + dp(40f) - (y - sc.h * 0.6f) * 0.35f
                canvas.drawCircle(mx, my, dp(3f), add)
            }
        }
    }

    /** Bats circling the player and draining them. */
    private fun drawLatchedBats(canvas: Canvas) {
        val n = v.bats
        for (i in 0 until n) {
            val a = time * 2.4f + i * (6.283f / max(1, n))
            val x = sc.meX + cos(a) * dp(90f)
            val y = sc.meY - dp(20f) + sin(a) * dp(34f)
            bat(canvas, x, y, dp(13f), time * 18f + i, 0xFF1A1420.toInt())
        }
    }

    /** Shadow Lord's darkness: only the player's trail, orb and spells give light. */
    fun drawDarkness(canvas: Canvas) {
        drawWeather(canvas)
        if (defeatT in 2.2f..4.5f) {
            val k = if (defeatT < 2.6f) (defeatT - 2.2f) / 0.4f else 1f - (defeatT - 2.6f) / 1.9f
            paint.color = ParticleSystem.withAlpha(0xFFFFF6E0.toInt(), 0.85f * k.coerceIn(0f, 1f))
            canvas.drawRect(0f, 0f, sc.w.toFloat(), sc.h.toFloat(), paint)
        }
        val d = v.darkness
        if (d <= 0.02f) return
        val w = sc.w.toFloat()
        val h = sc.h.toFloat()
        canvas.saveLayer(0f, 0f, w, h, null)
        paint.color = ParticleSystem.withAlpha(0xFF030108.toInt(), 0.94f * d)
        canvas.drawRect(0f, 0f, w, h, paint)
        fun light(x: Float, y: Float, r: Float, a: Float) {
            cut.alpha = (255 * a.coerceIn(0f, 1f)).toInt()
            rect.set(x - r, y - r, x + r, y + r)
            canvas.drawBitmap(FxAssets.glow, null, rect, cut)
        }
        light(sc.meX, sc.meY - dp(20f), dp(150f), 1f)
        sc.input.forEachTrailPoint(3) { x, y, live -> light(x, y, dp(if (live) 90f else 60f), if (live) 1f else 0.6f) }
        for (p in sc.engine.projectiles) {
            sc.projectilePos(p, pos)
            if (p.from == Side.ME) light(pos[0], pos[1], dp(80f), 0.9f)
            else light(pos[0], pos[1], dp(30f) + dp(40f) * p.progress, 0.25f + 0.5f * p.progress) // faint until close
        }
        canvas.restore()
        // His eyes burn through the dark.
        for (side in listOf(-1f, 1f)) {
            WizardArt.glowSprite(canvas, sc.foeX + side * dp(9f), sc.foeY - dp(24f), dp(16f), b.boss.glow, 0.9f * d)
        }
    }

    // ------------------------------------------------------------------
    // Projectiles
    // ------------------------------------------------------------------

    fun drawShot(canvas: Canvas, p: Projectile, x: Float, y: Float) {
        when (p.kind) {
            ShotKind.DAGGER -> {
                WizardArt.glowSprite(canvas, x, y, dp(46f), b.boss.glow, 0.55f)
                canvas.save()
                canvas.rotate(time * 900f + p.id * 37f, x, y)
                path.rewind()
                path.moveTo(x, y - dp(20f))
                path.lineTo(x + dp(5f), y + dp(4f))
                path.lineTo(x - dp(5f), y + dp(4f))
                path.close()
                paint.color = 0xFFE6E0F0.toInt()
                canvas.drawPath(path, paint)
                paint.color = 0xFF3A2050.toInt()
                canvas.drawRect(x - dp(8f), y + dp(4f), x + dp(8f), y + dp(7f), paint)
                canvas.drawRect(x - dp(2f), y + dp(7f), x + dp(2f), y + dp(15f), paint)
                canvas.restore()
            }
            ShotKind.BAT -> bat(canvas, x, y, dp(15f), time * 20f + p.id, 0xFF20161E.toInt())
            ShotKind.BOULDER -> if (b.boss == Boss.ICE_GOLEM) iceChunk(canvas, x, y, dp(22f), p.id) else snowball(canvas, x, y, dp(24f) * (0.7f + 0.3f * p.progress))
            ShotKind.AVALANCHE -> {
                val g = 0.6f + 0.6f * p.progress
                WizardArt.glowSprite(canvas, x, y, dp(170f) * g, b.boss.glow, 0.45f)
                for (i in 0 until 5) {
                    val a = i * 1.256f + time * 2f
                    snowball(canvas, x + cos(a) * dp(22f) * g, y + sin(a) * dp(14f) * g, dp(22f) * g)
                }
                snowball(canvas, x, y, dp(30f) * g)
            }
            ShotKind.FANG -> {
                WizardArt.glowSprite(canvas, x, y, dp(46f), b.boss.glow, 0.55f)
                addStroke.strokeWidth = dp(3.5f)
                addStroke.color = 0xFFFFFFFF.toInt()
                for (k in -1..1) {
                    rect.set(x - dp(18f) + k * dp(8f), y - dp(20f), x + dp(18f) + k * dp(8f), y + dp(20f))
                    canvas.drawArc(rect, 200f, 80f, false, addStroke)
                }
            }
            ShotKind.FROST_ORB -> {
                WizardArt.glowSprite(canvas, x, y, dp(90f), 0xFF9FF4FF.toInt(), 0.6f)
                paint.color = 0xEEDFFBFF.toInt()
                canvas.drawCircle(x, y, dp(16f), paint)
                stroke.strokeWidth = dp(2f)
                stroke.color = 0xFF3A8AC0.toInt()
                for (i in 0 until 3) {
                    val a = i * 1.047f + time * 2f
                    canvas.drawLine(x - cos(a) * dp(13f), y - sin(a) * dp(13f), x + cos(a) * dp(13f), y + sin(a) * dp(13f), stroke)
                }
            }
            ShotKind.TENTACLE -> {
                // The tentacle lashes out from its base toward you.
                val bx = laneX(p.lane)
                val by = sc.foeGroundY - dp(60f)
                stroke.strokeWidth = dp(18f) * (1f - p.progress * 0.4f)
                stroke.color = 0xFF1A4A5A.toInt()
                path.rewind()
                path.moveTo(bx, by)
                path.quadTo((bx + x) / 2f + sin(time * 6f) * dp(30f), (by + y) / 2f, x, y)
                canvas.drawPath(path, stroke)
                addStroke.strokeWidth = dp(3f)
                addStroke.color = ParticleSystem.withAlpha(b.boss.glow, 0.6f)
                canvas.drawPath(path, addStroke)
                WizardArt.glowSprite(canvas, x, y, dp(40f), b.boss.glow, 0.7f)
            }
            ShotKind.SAND -> if ((b.mech as? MummyMech)?.isWrap(p) == true) bandage(canvas, x, y) else {
                WizardArt.glowSprite(canvas, x, y, dp(60f), 0xFFE8B860.toInt(), 0.5f)
                paint.color = 0xFFB08A4A.toInt()
                canvas.drawCircle(x, y, dp(13f), paint)
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = ParticleSystem.withAlpha(0xFFFFE6A0.toInt(), 0.8f)
                for (i in 0 until 3) {
                    rect.set(x - dp(19f), y - dp(19f), x + dp(19f), y + dp(19f))
                    canvas.drawArc(rect, (time * 400f + i * 120f) % 360f, 80f, false, addStroke)
                }
            }
            ShotKind.STINGER -> {
                WizardArt.glowSprite(canvas, x, y, dp(60f), 0xFF9AFF4A.toInt(), 0.6f)
                path.rewind()
                path.moveTo(x, y + dp(18f))
                path.lineTo(x - dp(8f), y - dp(10f))
                path.quadTo(x, y - dp(18f), x + dp(8f), y - dp(10f))
                path.close()
                paint.color = 0xFF2A1A0A.toInt()
                canvas.drawPath(path, paint)
                WizardArt.glowSprite(canvas, x, y + dp(16f), dp(14f), 0xFF9AFF4A.toInt(), 1f)
            }
            ShotKind.SUNBEAM -> {
                val sx = sc.foeX
                val sy = sc.foeY - dp(60f)
                addStroke.strokeWidth = dp(26f)
                addStroke.color = ParticleSystem.withAlpha(0xFFFFB020.toInt(), 0.45f)
                canvas.drawLine(sx, sy, x, y, addStroke)
                addStroke.strokeWidth = dp(9f)
                addStroke.color = ParticleSystem.withAlpha(0xFFFFF0B0.toInt(), 0.95f)
                canvas.drawLine(sx, sy, x, y, addStroke)
                WizardArt.glowSprite(canvas, x, y, dp(90f), 0xFFFFD040.toInt(), 0.9f)
            }
            ShotKind.LAVA -> {
                val big = p.baseDamage > 12f
                val r = dp(if (big) 26f else 15f) * (0.8f + 0.2f * p.progress)
                WizardArt.glowSprite(canvas, x, y, r * 4.5f, 0xFFFF5A10.toInt(), 0.55f)
                paint.color = 0xFF2A0C04.toInt()
                canvas.drawCircle(x, y, r, paint)
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = 0xFFFFA030.toInt()
                for (i in 0 until 3) {
                    val a = i * 2.1f + p.id
                    canvas.drawLine(x + cos(a) * r * 0.2f, y + sin(a) * r * 0.2f, x + cos(a + 0.5f) * r * 0.9f, y + sin(a + 0.5f) * r * 0.9f, addStroke)
                }
                WizardArt.glowSprite(canvas, x, y, r * 1.6f, 0xFFFFD040.toInt(), 0.6f)
            }
            ShotKind.TWIN -> {
                // A fire orb and a frost orb spiraling around each other.
                WizardArt.glowSprite(canvas, x, y, dp(130f), 0xFFFFB0E0.toInt(), 0.45f)
                for (i in 0..1) {
                    val a = time * 10f + i * 3.14f
                    val ox = x + cos(a) * dp(16f)
                    val oy = y + sin(a) * dp(10f)
                    val col = if (i == 0) ChaosBossArt.FIRE_TWIN_GLOW else ChaosBossArt.ICE_TWIN_GLOW
                    WizardArt.glowSprite(canvas, ox, oy, dp(50f), col, 0.9f)
                    paint.color = WizardArt.lighten(col, 0.5f)
                    canvas.drawCircle(ox, oy, dp(9f), paint)
                }
            }
            ShotKind.EYE -> {
                val sx = sc.foeX
                val sy = sc.foeY - dp(60f)
                addStroke.strokeWidth = dp(20f)
                addStroke.color = ParticleSystem.withAlpha(b.boss.glow, 0.35f)
                canvas.drawLine(sx, sy, x, y, addStroke)
                addStroke.strokeWidth = dp(6f)
                addStroke.color = ParticleSystem.withAlpha(0xFFE6FFFF.toInt(), 0.9f)
                canvas.drawLine(sx, sy, x, y, addStroke)
                WizardArt.glowSprite(canvas, x, y, dp(80f), b.boss.glow, 0.9f)
                paint.color = 0xFFFFFFFF.toInt()
                rect.set(x - dp(16f), y - dp(8f), x + dp(16f), y + dp(8f))
                canvas.drawOval(rect, paint)
                paint.color = 0xFF1A3A4A.toInt()
                canvas.drawCircle(x, y, dp(5f), paint)
            }
            ShotKind.SCYTHE -> {
                val big = p.baseDamage > 14f
                val r = dp(if (big) 34f else 22f)
                WizardArt.glowSprite(canvas, x, y, r * 3f, b.boss.glow, 0.45f)
                canvas.save()
                canvas.rotate(time * (if (big) 600f else 800f) + p.id * 47f, x, y)
                path.rewind()
                path.moveTo(x + r, y)
                path.quadTo(x, y - r * 1.2f, x - r, y)
                path.quadTo(x, y - r * 0.5f, x + r, y)
                path.close()
                paint.color = 0xFFDCE4EC.toInt()
                canvas.drawPath(path, paint)
                addStroke.strokeWidth = dp(2f)
                addStroke.color = ParticleSystem.withAlpha(b.boss.glow, 0.9f)
                canvas.drawPath(path, addStroke)
                canvas.restore()
            }
            ShotKind.CHAOS -> {
                val cols = intArrayOf(0xFFFF5A1F.toInt(), 0xFFB46CFF.toInt(), 0xFF4FD8E8.toInt(), 0xFFFFD040.toInt())
                WizardArt.glowSprite(canvas, x, y, dp(80f), b.boss.glow, 0.5f)
                for (i in 0 until 4) {
                    val a = time * 8f + i * 1.571f
                    WizardArt.glowSprite(canvas, x + cos(a) * dp(11f), y + sin(a) * dp(11f), dp(26f), cols[i], 0.9f)
                }
                paint.color = 0xFF14020A.toInt()
                canvas.drawCircle(x, y, dp(8f), paint)
            }
            ShotKind.SHADOW -> {
                WizardArt.glowSprite(canvas, x, y, dp(70f), b.boss.glow, 0.5f)
                paint.color = 0xFF07030C.toInt()
                canvas.drawCircle(x, y, dp(15f), paint)
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = ParticleSystem.withAlpha(b.boss.glow, 0.9f)
                for (i in 0 until 3) {
                    val st = (time * 300f + i * 120f) % 360f
                    rect.set(x - dp(20f), y - dp(20f), x + dp(20f), y + dp(20f))
                    canvas.drawArc(rect, st, 70f, false, addStroke)
                }
            }
            else -> ext.drawShot(canvas, p, x, y)
        }
    }

    fun emitTrail(p: Projectile, x: Float, y: Float, n: Int) {
        val ps = fx.particles
        when (p.kind) {
            ShotKind.DAGGER -> if (Random.nextFloat() < 0.7f) ps.spawn(PK.GLOW, x, y, rnd(dp(20f)), -dp(30f), 0.3f, dp(8f), dp(1f), b.boss.glow, b.boss.theme, 1f, 0f)
            ShotKind.SHADOW -> repeat(max(1, n / 2)) {
                ps.spawn(PK.SMOKE, x + rnd(dp(10f)), y + rnd(dp(10f)), rnd(dp(30f)), -dp(20f), 0.6f, dp(12f), dp(26f), 0xFF140A20.toInt(), 0xFF140A20.toInt(), 1f, 0f)
            }
            ShotKind.BOULDER, ShotKind.AVALANCHE, ShotKind.FROST_ORB -> repeat(max(1, n / 2)) {
                ps.spawn(PK.GLOW, x + rnd(dp(20f)), y + rnd(dp(20f)), rnd(dp(40f)), -dp(20f), 0.5f, dp(8f), dp(2f), 0xFFFFFFFF.toInt(), 0xFFB8E0FF.toInt(), 1f, 0f)
            }
            ShotKind.SAND -> if (Random.nextFloat() < 0.6f) {
                ps.spawn(PK.SMOKE, x + rnd(dp(8f)), y + rnd(dp(8f)), rnd(dp(20f)), -dp(15f), 0.5f, dp(8f), dp(18f), 0xFFB08A4A.toInt(), 0xFF8A6A3A.toInt(), 1f, 0f)
            }
            ShotKind.STINGER -> if (Random.nextFloat() < 0.6f) {
                ps.spawn(PK.GLOW, x, y, rnd(dp(15f)), dp(40f), 0.5f, dp(6f), dp(2f), 0xFF9AFF4A.toInt(), 0xFF3A8A1A.toInt(), 0f, dp(200f))
            }
            ShotKind.SUNBEAM -> ps.sparks(x, y, 2, dp(300f), 0xFFFFE08A.toInt(), dp(3f), 0.4f, 0f)
            ShotKind.LAVA -> repeat(max(1, n / 2)) {
                ps.spawn(PK.FIRE, x + rnd(dp(8f)), y + rnd(dp(8f)), rnd(dp(30f)), -dp(30f), 0.5f, dp(10f), dp(3f), 0xFFFFC040.toInt(), 0xFFFF3010.toInt(), 0f, 0f)
            }
            ShotKind.TWIN -> if (Random.nextFloat() < 0.8f) {
                val c = if (Random.nextBoolean()) ChaosBossArt.FIRE_TWIN_GLOW else ChaosBossArt.ICE_TWIN_GLOW
                ps.spawn(PK.GLOW, x + rnd(dp(14f)), y + rnd(dp(14f)), rnd(dp(30f)), -dp(20f), 0.5f, dp(9f), dp(2f), c, c, 1f, 0f)
            }
            ShotKind.EYE -> ps.sparks(x, y, 2, dp(300f), b.boss.glow, dp(3f), 0.4f, 0f)
            ShotKind.SCYTHE -> if (Random.nextFloat() < 0.7f) {
                ps.spawn(PK.SMOKE, x + rnd(dp(10f)), y + rnd(dp(10f)), rnd(dp(20f)), -dp(15f), 0.5f, dp(10f), dp(22f), 0xFF0E1A14.toInt(), 0xFF0E1A14.toInt(), 1f, 0f)
            }
            ShotKind.CHAOS -> if (Random.nextFloat() < 0.8f) {
                ps.spawn(PK.GLOW, x + rnd(dp(10f)), y + rnd(dp(10f)), rnd(dp(30f)), -dp(20f), 0.5f, dp(8f), dp(2f), b.boss.glow, 0xFFB46CFF.toInt(), 1f, 0f)
            }
            else -> ext.emitTrail(p, x, y, n)
        }
    }

    private fun snowball(canvas: Canvas, x: Float, y: Float, r: Float) {
        WizardArt.glowSprite(canvas, x, y, r * 2.6f, 0xFFB8E0FF.toInt(), 0.35f)
        paint.color = 0xFFF2FAFF.toInt()
        canvas.drawCircle(x, y, r, paint)
        paint.color = 0xFFC8E0F0.toInt()
        canvas.drawCircle(x + r * 0.25f, y + r * 0.25f, r * 0.6f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(x - r * 0.35f, y - r * 0.35f, r * 0.3f, paint)
    }

    private fun iceChunk(canvas: Canvas, x: Float, y: Float, r: Float, seed: Int) {
        WizardArt.glowSprite(canvas, x, y, r * 3f, b.boss.glow, 0.45f)
        canvas.save()
        canvas.rotate(time * 200f + seed * 40f, x, y)
        path.rewind()
        for (i in 0 until 7) {
            val a = i * 0.8976f
            val rr = r * (0.7f + 0.3f * ((seed * 7 + i * 13) % 5) / 4f)
            if (i == 0) path.moveTo(x + cos(a) * rr, y + sin(a) * rr) else path.lineTo(x + cos(a) * rr, y + sin(a) * rr)
        }
        path.close()
        paint.color = 0xEE9FD8F0.toInt()
        canvas.drawPath(path, paint)
        stroke.strokeWidth = dp(2f)
        stroke.color = 0xFFFFFFFF.toInt()
        canvas.drawPath(path, stroke)
        canvas.restore()
    }

    /** The Mummy's cursed bandage, fluttering. */
    private fun bandage(canvas: Canvas, x: Float, y: Float) {
        WizardArt.glowSprite(canvas, x, y, dp(60f), 0xFF7AFF9A.toInt(), 0.4f)
        stroke.strokeWidth = dp(9f)
        stroke.color = 0xFFE8DCC0.toInt()
        path.rewind()
        path.moveTo(x - dp(34f), y)
        for (i in 1..6) path.lineTo(x - dp(34f) + i * dp(11f), y + sin(time * 14f + i) * dp(9f))
        canvas.drawPath(path, stroke)
        stroke.strokeWidth = dp(1.5f)
        stroke.color = 0xFF8A7A5A.toInt()
        canvas.drawPath(path, stroke)
    }

    /** A bat silhouette with flapping wings and red eyes. */
    private fun bat(canvas: Canvas, x: Float, y: Float, r: Float, phase: Float, body: Int) {
        val flap = sin(phase)
        paint.color = body
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(x, y)
            path.quadTo(x + side * r * 1.2f, y - r * (0.9f + flap * 0.8f), x + side * r * 2.2f, y - r * flap * 0.6f)
            path.quadTo(x + side * r * 1.6f, y + r * 0.1f, x + side * r * 1.3f, y + r * 0.5f)
            path.quadTo(x + side * r * 0.9f, y + r * 0.1f, x, y + r * 0.4f)
            path.close()
            canvas.drawPath(path, paint)
        }
        canvas.drawCircle(x, y, r * 0.55f, paint)
        WizardArt.glowSprite(canvas, x - r * 0.2f, y - r * 0.1f, r * 0.4f, 0xFFFF3030.toInt(), 0.95f)
        WizardArt.glowSprite(canvas, x + r * 0.2f, y - r * 0.1f, r * 0.4f, 0xFFFF3030.toInt(), 0.95f)
    }

    // ------------------------------------------------------------------
    // Moments
    // ------------------------------------------------------------------

    fun onSpecial(sp: BossBrain.Special, released: Boolean) {
        val c = b.boss.theme
        when (sp) {
            BossBrain.Special.VANISH -> if (!released) {
                fx.particles.smoke(sc.foeX, sc.foeY, 26, dp(50f), 0xFF2A1A3A.toInt(), 1.2f)
                SoundEngine.play(Sfx.WHOOSH, 0.8f, 1.4f)
            } else SoundEngine.play(Sfx.WHOOSH, 0.9f, 1.8f)
            BossBrain.Special.PUPPET -> if (!released) {
                SoundEngine.play(Sfx.SHIELD_HUM, 0.6f, 0.7f)
            } else {
                sc.screen.flash(c, 0.35f)
                fx.addText(sc.w / 2f, sc.h * 0.62f, tr(R.string.bosslayer_the_strings_are_attached), c, dp(30f), 1.4f, vy = -10f)
                SoundEngine.play(Sfx.COMBO_MIRROR, 0.8f, 0.8f)
                Haptics.tick()
            }
            BossBrain.Special.SPLIT -> if (released) {
                fx.addRing(sc.foeX, sc.foeY, dp(20f), sc.w * 0.5f, c, 0.6f, dp(6f))
                fx.particles.sparks(sc.foeX, sc.foeY, 60, dp(900f), 0xFFFFFFFF.toInt(), dp(2.5f), 0.6f, 0f)
                SoundEngine.play(Sfx.COMBO_MIRROR, 0.7f, 1.3f)
            }
            BossBrain.Special.BITE -> if (!released) {
                SoundEngine.play(Sfx.WHOOSH, 0.7f, 0.6f)
                Haptics.tick()
            } else SoundEngine.play(Sfx.FIRE_CAST, 0.9f, 0.6f)
            BossBrain.Special.SWARM -> if (!released) {
                SoundEngine.play(Sfx.WHOOSH, 0.9f, 2f)
            } else {
                fx.particles.smoke(sc.foeX, sc.foeY, 16, dp(40f), 0xFF1A1420.toInt(), 1f)
                SoundEngine.play(Sfx.WHOOSH, 1f, 1.7f)
            }
            BossBrain.Special.GRAB -> if (!released) {
                SoundEngine.play(Sfx.VORTEX, 0.7f, 0.6f)
            } else {
                sc.screen.shake(dp(10f))
                SoundEngine.play(Sfx.VORTEX, 1f, 0.8f)
            }
            BossBrain.Special.AVALANCHE, BossBrain.Special.SLAM -> if (!released) {
                SoundEngine.play(Sfx.GONG, 0.6f, 0.5f)
                sc.screen.shake(dp(6f))
            } else {
                sc.screen.shake(dp(14f))
                SoundEngine.play(Sfx.BIG_BOOM, 0.7f, 0.6f)
            }
            BossBrain.Special.GUST -> SoundEngine.play(Sfx.WHOOSH, if (released) 1f else 0.6f, 0.6f)
            BossBrain.Special.HOWL -> if (released) {
                fx.addText(sc.foeX, sc.foeY - dp(140f), tr(R.string.bosslayer_awoooo), 0xFFFF6A6A.toInt(), dp(34f), 1.2f)
                sc.screen.shake(dp(8f))
                SoundEngine.play(Sfx.GONG, 0.8f, 1.6f)
            }
            BossBrain.Special.SEAL -> if (!released) SoundEngine.play(Sfx.ICE, 0.7f, 0.6f) else SoundEngine.play(Sfx.ICE, 1f, 0.8f)
            BossBrain.Special.THAW -> if (!released) {
                SoundEngine.play(Sfx.ICE, 0.6f, 0.5f)
            } else {
                fx.addRing(sc.foeX, sc.foeY, dp(20f), dp(160f), 0xFF9FF4FF.toInt(), 0.6f, dp(8f))
                fx.addText(sc.foeX, sc.foeY + dp(120f), tr(R.string.bosslayer_the_golem_refroze), 0xFFB8F8FF.toInt(), dp(24f), 1.2f)
                SoundEngine.play(Sfx.HEAL, 0.7f, 0.6f)
            }
            BossBrain.Special.SANDSTORM -> SoundEngine.play(Sfx.WHOOSH, 1f, 0.5f)
            BossBrain.Special.REWIND -> if (!released) SoundEngine.play(Sfx.TICK, 1f, 0.6f)
            BossBrain.Special.WRAP, BossBrain.Special.STING -> if (!released) Haptics.tick() else SoundEngine.play(Sfx.WHOOSH, 0.8f, 1.3f)
            BossBrain.Special.SUNBEAM -> if (!released) {
                SoundEngine.play(Sfx.SHIELD_HUM, 0.7f, 1.4f)
            } else {
                sc.screen.flash(0xFFFFD040.toInt(), 0.5f)
                SoundEngine.play(Sfx.LIGHTNING, 1f, 0.6f)
            }
            BossBrain.Special.TIME_SLOW -> if (!released) SoundEngine.play(Sfx.TICK, 1f, 0.4f)
            BossBrain.Special.ERUPTION -> if (!released) {
                sc.screen.shake(dp(8f))
                SoundEngine.play(Sfx.GONG, 0.7f, 0.4f)
            } else {
                sc.screen.shake(dp(16f))
                sc.screen.flash(0xFFFF5A10.toInt(), 0.4f)
                fx.particles.burst(sc.foeX, sc.foeY + dp(60f), 80, dp(900f), 0xFFFFA030.toInt(), dp(14f), 0.8f, PK.FIRE, 0xFFFF2A10.toInt(), -dp(300f))
                SoundEngine.play(Sfx.BIG_BOOM, 0.9f, 0.7f)
            }
            BossBrain.Special.TWIN_STRIKE -> if (!released) SoundEngine.play(Sfx.SHIELD_HUM, 0.7f, 1.2f) else {
                fx.addRing(sc.foeX, sc.foeY, dp(20f), dp(200f), b.boss.theme, 0.5f, dp(6f))
                SoundEngine.play(Sfx.COMBO_SHATTER, 0.9f, 0.8f)
            }
            BossBrain.Special.VISION -> if (!released) SoundEngine.play(Sfx.SHIELD_HUM, 0.7f, 0.8f) else {
                sc.screen.flash(b.boss.glow, 0.4f)
                SoundEngine.play(Sfx.LIGHTNING, 0.9f, 0.7f)
            }
            BossBrain.Special.DEATH_STRIKE -> if (!released) {
                SoundEngine.play(Sfx.WHOOSH, 0.7f, 0.5f)
                Haptics.tick()
            } else SoundEngine.play(Sfx.WHOOSH, 1f, 0.8f)
            else -> ext.onSpecial(sp, released)
        }
    }

    fun onCue(c: BossBrain.Cue, lane: Float, amount: Float) {
        val ps = fx.particles
        val theme = b.boss.theme
        when (c) {
            BossBrain.Cue.MANA_STOLEN -> {
                fx.addText(sc.meX, sc.meY - dp(90f), tr(R.string.bosslayer_x_mana_stolen, amount.toInt()), 0xFFB46CFF.toInt(), dp(22f), 1.2f)
                stream(sc.meX, sc.meY - dp(20f), sc.foeX, sc.foeY, 0xFF7FA8FF.toInt(), 30)
                SoundEngine.play(Sfx.VORTEX, 0.6f, 1.5f)
            }
            BossBrain.Cue.ILLUSION_POP -> {
                val x = laneX(lane)
                ps.sparks(x, sc.foeY, 70, dp(900f), 0xFFE6E0FF.toInt(), dp(3f), 0.7f, dp(500f))
                fx.addRing(x, sc.foeY, dp(20f), dp(140f), theme, 0.5f, dp(5f))
                fx.addText(x, sc.foeY + dp(110f), tr(R.string.bosslayer_illusion), 0xFFE6E0FF.toInt(), dp(26f), 1.0f)
                SoundEngine.play(Sfx.REFLECT, 0.8f, 1.5f)
            }
            BossBrain.Cue.SPELL_COPIED -> {
                fx.addRing(sc.foeX, sc.foeY, dp(20f), dp(150f), theme, 0.5f, dp(5f))
                fx.addText(sc.foeX, sc.foeY + dp(120f), tr(R.string.bosslayer_copied), theme, dp(24f), 1.0f)
                SoundEngine.play(Sfx.COMBO_MIRROR, 0.6f, 1.2f)
            }
            BossBrain.Cue.BATS_CLEARED -> {
                ps.burst(sc.meX, sc.meY - dp(20f), 80, dp(700f), 0xFFFFE6A0.toInt(), dp(12f), 0.6f)
                ps.smoke(sc.meX, sc.meY - dp(20f), 14, dp(30f), 0xFF1A1420.toInt(), 1f)
                fx.addText(sc.meX, sc.meY - dp(100f), tr(R.string.bosslayer_the_bats_fled), 0xFFFFE08A.toInt(), dp(26f), 1.2f)
                SoundEngine.play(Sfx.WHOOSH, 1f, 1.6f)
            }
            BossBrain.Cue.BAT_LATCHED -> {
                fx.addText(sc.meX, sc.meY - dp(80f), tr(R.string.bosslayer_a_bat_clings_on), 0xFFFF8A8A.toInt(), dp(18f), 0.9f)
                Haptics.hitTaken(false)
            }
            BossBrain.Cue.SPELLS_GRABBED -> {
                sc.screen.flash(theme, 0.4f)
                fx.addText(sc.w / 2f, sc.h * 0.55f, tr(R.string.bosslayer_the_shadow_hands_snatched_x_spells, amount.toInt()), theme, dp(26f), 1.5f, vy = -10f)
                SoundEngine.play(Sfx.REFLECT, 1f, 0.7f)
            }
            BossBrain.Cue.PHASE -> {
                sc.screen.flash(theme, 0.7f)
                sc.screen.shake(dp(16f))
                fx.addRing(sc.foeX, sc.foeY, dp(30f), sc.w * 0.8f, theme, 0.9f, dp(10f))
                fx.addText(sc.w / 2f, sc.h * 0.42f, tr(R.string.bosslayer_phase_x, amount.toInt()), theme, dp(60f), 1.6f, vy = -15f)
                SoundEngine.play(Sfx.BIG_BOOM, 0.8f, 0.8f)
                Haptics.knockout()
            }
            BossBrain.Cue.FIRE_WEAK -> if (fireWeakCooldown <= 0f) {
                fireWeakCooldown = 2f
                fx.addText(laneX(lane), sc.foeY + dp(130f), tr(R.string.bosslayer_weak_to_fire), 0xFFFF9A3A.toInt(), dp(22f), 1.0f)
            }
            BossBrain.Cue.LIFESTEAL -> {
                stream(sc.meX, sc.meY - dp(20f), sc.foeX, sc.foeY, 0xFFFF2A4A.toInt(), 24)
                fx.addText(sc.foeX + dp(70f), sc.foeY, "⁦+${amount.toInt()}⁩", 0xFFFF5A6A.toInt(), dp(22f), 1.0f)
            }
            BossBrain.Cue.SPLIT -> ps.smoke(sc.foeX, sc.foeY, 10, dp(40f), 0xFF2A1A3A.toInt(), 0.8f)
            BossBrain.Cue.VANISHED -> Unit
            BossBrain.Cue.STAGGER -> {
                sc.screen.flash(0xFFFFFFFF.toInt(), 0.4f)
                fx.addText(sc.w / 2f, sc.h * 0.5f, tr(R.string.bosslayer_perfect_block_the_giant_is_stunned), 0xFFFFE08A.toInt(), dp(30f), 1.6f, vy = -12f)
                ps.sparks(sc.meX, sc.meY - dp(40f), 60, dp(900f), 0xFFE6F6FF.toInt(), dp(3f), 0.6f, dp(400f))
                SoundEngine.play(Sfx.BLOCK, 1f, 0.7f)
                Haptics.tick()
            }
            BossBrain.Cue.EARLY_BLOCK -> {
                fx.addText(sc.meX, sc.meY - dp(110f), tr(R.string.bosslayer_the_shield_cracked_too_early), 0xFFB8E0FF.toInt(), dp(22f), 1.3f)
                ps.sparks(sc.meX, sc.meY - dp(30f), 30, dp(600f), 0xFFB8E0FF.toInt(), dp(2.5f), 0.5f, dp(500f))
            }
            BossBrain.Cue.WIND_MISS -> {
                val x = laneX(lane)
                fx.addText(x.coerceIn(dp(80f), sc.w - dp(80f)), sc.foeY + dp(60f), tr(R.string.bosslayer_the_wind_pushed_it_aside), 0xFFE6F6FF.toInt(), dp(22f), 1.0f)
            }
            BossBrain.Cue.CHILLED -> {
                fx.addText(sc.foeX, sc.foeY + dp(120f), tr(R.string.bosslayer_chilled_he_s_slowed), 0xFF9FF4FF.toInt(), dp(24f), 1.2f)
                fx.addRing(sc.foeX, sc.foeY, dp(20f), dp(150f), 0xFF9FF4FF.toInt(), 0.5f, dp(6f))
                SoundEngine.play(Sfx.ICE, 0.8f, 0.7f)
            }
            BossBrain.Cue.SEALED -> {
                val sp = Spell.entries[amount.toInt()]
                sc.screen.flash(0xFF9FF4FF.toInt(), 0.5f)
                fx.addText(sc.w / 2f, sc.h * 0.6f, tr(R.string.bosslayer_your_x_is_frozen_for_8_seconds, sp.hebrewName), 0xFFB8F8FF.toInt(), dp(26f), 1.8f, vy = -10f)
                ps.burst(sc.meX, sc.meY - dp(20f), 50, dp(500f), 0xFFDFFBFF.toInt(), dp(10f), 0.8f)
                SoundEngine.play(Sfx.COMBO_SHATTER, 0.8f, 0.7f)
            }
            BossBrain.Cue.ARMOR -> if (fireWeakCooldown <= 0f) {
                fireWeakCooldown = 1.6f
                fx.addText(laneX(lane), sc.foeY + dp(130f), tr(R.string.bosslayer_ice_armor_only_fire_hurts), 0xFFB8E0FF.toInt(), dp(20f), 1.0f)
            }
            BossBrain.Cue.ARMOR_BROKEN -> {
                fx.addText(sc.foeX, sc.foeY + dp(120f), tr(R.string.bosslayer_the_fire_broke_the_ritual), 0xFFFF9A3A.toInt(), dp(26f), 1.3f)
                ps.burst(sc.foeX, sc.foeY, 60, dp(700f), 0xFFFFB040.toInt(), dp(14f), 0.6f)
                SoundEngine.play(Sfx.COMBO_SHATTER, 1f, 0.9f)
            }
            BossBrain.Cue.TENTACLE_HIT -> Unit
            BossBrain.Cue.TENTACLE_DOWN -> {
                val x = laneX(lane)
                ps.sparks(x, sc.foeGroundY - dp(80f), 80, dp(900f), 0xFFDFFBFF.toInt(), dp(3f), 0.7f, dp(500f))
                ps.smoke(x, sc.foeGroundY - dp(60f), 14, dp(40f), 0xFF8AB8C8.toInt(), 1f)
                fx.addText(x, sc.foeGroundY - dp(120f), tr(R.string.bosslayer_tentacle_destroyed), b.boss.glow, dp(26f), 1.3f)
                sc.screen.shake(dp(10f))
                SoundEngine.play(Sfx.BIG_BOOM, 0.7f, 1.1f)
            }
            BossBrain.Cue.BODY_IMMUNE -> if (fireWeakCooldown <= 0f) {
                fireWeakCooldown = 1.6f
                fx.addText(sc.foeX, sc.foeY + dp(130f), tr(R.string.bosslayer_the_body_is_protected_hit_the_tentac), 0xFFB8F8FF.toInt(), dp(20f), 1.2f)
                fx.addRing(sc.foeX, sc.foeY, dp(80f), dp(130f), 0xFFB8F8FF.toInt(), 0.4f, dp(5f))
                SoundEngine.play(Sfx.BLOCK, 0.6f, 1.3f)
            }
            BossBrain.Cue.TENTACLES_RISE -> {
                sc.screen.shake(dp(12f))
                SoundEngine.play(Sfx.GONG, 0.7f, 0.5f)
            }
            BossBrain.Cue.REPEAT_REFLECT -> {
                val sp = Spell.entries[amount.toInt()]
                fx.addText(sc.w / 2f, sc.h * 0.62f, tr(R.string.bosslayer_x_twice_in_a_row_it_will_come_back_t, sp.hebrewName), 0xFFFF8A5A.toInt(), dp(22f), 1.4f, vy = -20f)
            }
            BossBrain.Cue.REWIND -> {
                sc.screen.flash(theme, 0.4f)
                fx.addText(sc.foeX, sc.foeY + dp(120f), tr(R.string.bosslayer_time_went_back_x, amount.toInt()), theme, dp(26f), 1.5f)
                fx.addRing(sc.foeX, sc.foeY, sc.w * 0.6f, dp(20f), theme, 0.6f, dp(8f))
                SoundEngine.play(Sfx.REFLECT, 1f, 0.5f)
            }
            BossBrain.Cue.REWIND_BROKEN -> {
                fx.addText(sc.foeX, sc.foeY + dp(120f), tr(R.string.bosslayer_the_clock_froze), 0xFF9FF4FF.toInt(), dp(28f), 1.4f)
                ps.burst(sc.foeX, sc.foeY, 50, dp(600f), 0xFFDFFBFF.toInt(), dp(10f), 0.7f)
                SoundEngine.play(Sfx.COMBO_SHATTER, 1f, 1f)
            }
            BossBrain.Cue.REVIVE -> {
                sc.screen.flash(0xFF7AFF9A.toInt(), 0.7f)
                sc.screen.shake(dp(16f))
                fx.addRing(sc.foeX, sc.foeY, dp(30f), sc.w * 0.8f, 0xFF7AFF9A.toInt(), 0.9f, dp(10f))
                fx.addText(sc.w / 2f, sc.h * 0.42f, tr(R.string.bosslayer_back_to_life), 0xFF7AFF9A.toInt(), dp(52f), 1.8f, vy = -15f)
                ps.smoke(sc.foeX, sc.foeY, 30, dp(50f), 0xFF5A6A3A.toInt(), 1.4f)
                SoundEngine.play(Sfx.GONG, 1f, 0.4f)
                Haptics.knockout()
            }
            BossBrain.Cue.POISONED -> {
                fx.addText(sc.meX, sc.meY - dp(100f), tr(R.string.bosslayer_poisoned_x_per_second_heal_to_recove, amount.toInt().coerceAtLeast(1)), 0xFF9AFF4A.toInt(), dp(20f), 1.6f)
                ps.burst(sc.meX, sc.meY - dp(20f), 40, dp(400f), 0xFF9AFF4A.toInt(), dp(10f), 0.8f)
            }
            BossBrain.Cue.TIME_SLOWED -> {
                sc.screen.flash(0xFFFFD27A.toInt(), 0.4f)
                fx.addText(sc.w / 2f, sc.h * 0.58f, tr(R.string.bosslayer_your_time_is_slowed), 0xFFFFD27A.toInt(), dp(32f), 1.6f, vy = -10f)
                SoundEngine.play(Sfx.GONG, 0.8f, 0.6f)
            }
            BossBrain.Cue.TIME_FREED -> if (amount > 0f) {
                fx.addText(sc.w / 2f, sc.h * 0.58f, tr(R.string.bosslayer_you_broke_the_time_spell), 0xFF9FF4FF.toInt(), dp(28f), 1.4f, vy = -10f)
                SoundEngine.play(Sfx.COMBO_SHATTER, 1f, 1.2f)
            }
            BossBrain.Cue.LAVA_BURN -> {
                ps.burst(sc.meX + rnd(dp(80f)), sc.meY + dp(10f), 10, dp(250f), 0xFFFFA030.toInt(), dp(10f), 0.5f, PK.FIRE, 0xFFFF2A10.toInt(), -dp(200f))
                if (fireWeakCooldown <= 0f) {
                    fireWeakCooldown = 2.5f
                    fx.addText(sc.meX, sc.meY - dp(100f), tr(R.string.bosslayer_the_lava_burns_cast_a_spell), 0xFFFF8A3A.toInt(), dp(22f), 1.2f)
                }
            }
            BossBrain.Cue.TWIN_DOWN -> {
                val x = laneX(lane)
                sc.screen.shake(dp(12f))
                ps.sparks(x, sc.foeY, 90, dp(1000f), 0xFFFFFFFF.toInt(), dp(3f), 0.8f, dp(500f))
                fx.addText(x, sc.foeY + dp(110f), tr(R.string.bosslayer_down), 0xFFFFE08A.toInt(), dp(30f), 1.3f)
                SoundEngine.play(Sfx.BIG_BOOM, 0.7f, 1.2f)
            }
            BossBrain.Cue.TWIN_REVIVE -> {
                val x = laneX(lane)
                sc.screen.flash(theme, 0.5f)
                fx.addRing(x, sc.foeY, dp(20f), dp(220f), theme, 0.7f, dp(8f))
                fx.addText(sc.w / 2f, sc.h * 0.42f, tr(R.string.bosslayer_the_twin_came_back_to_life), theme, dp(40f), 1.6f, vy = -12f)
                SoundEngine.play(Sfx.GONG, 1f, 0.6f)
            }
            BossBrain.Cue.FORESEEN -> {
                val x = laneX(lane)
                fx.addText(x, sc.foeY + dp(120f), tr(R.string.bosslayer_foreseen), b.boss.glow, dp(24f), 1.0f)
                fx.addRing(x, sc.foeY, dp(40f), dp(130f), b.boss.glow, 0.4f, dp(4f))
                SoundEngine.play(Sfx.WHOOSH, 0.6f, 1.5f)
            }
            BossBrain.Cue.ARMOR_CRACKED -> {
                sc.screen.shake(dp(8f))
                ps.sparks(sc.foeX, sc.foeY, 60, dp(800f), 0xFFB8FFD8.toInt(), dp(3f), 0.6f, dp(400f))
                fx.addText(sc.foeX, sc.foeY + dp(120f), tr(R.string.bosslayer_the_armor_cracked), 0xFFB8FFD8.toInt(), dp(28f), 1.3f)
                SoundEngine.play(Sfx.COMBO_SHATTER, 1f, 0.7f)
            }
            BossBrain.Cue.ARMOR_HOLDS -> if (armorCooldown <= 0f) {
                armorCooldown = 1.8f
                fx.addText(laneX(lane), sc.foeY + dp(130f), tr(R.string.bosslayer_the_armor_absorbs_you_need_a_combo), 0xFFB8B8C8.toInt(), dp(20f), 1.1f)
                SoundEngine.play(Sfx.BLOCK, 0.5f, 0.7f)
            }
            BossBrain.Cue.MIMIC_COPY -> {
                val sp = Spell.entries[amount.toInt()]
                fx.addText(sc.foeX, sc.foeY + dp(120f), tr(R.string.bosslayer_copied_x, sp.hebrewName), sp.color, dp(22f), 1.0f)
                fx.addRing(sc.foeX, sc.foeY, dp(20f), dp(150f), sp.color, 0.4f, dp(4f))
            }
            BossBrain.Cue.AIR_MISS -> if (fireWeakCooldown <= 0f) {
                fireWeakCooldown = 1.6f
                fx.addText(sc.foeX, sc.foeY + dp(100f), tr(R.string.bosslayer_in_the_air_only_lightning_hurts), Spell.LIGHTNING.color, dp(22f), 1.1f)
            }
            BossBrain.Cue.SIGNATURE -> {
                // The boss's named attack: a ring of its color, a burst of sparks and a jolt.
                fx.addRing(sc.foeX, sc.foeY, dp(30f), dp(220f), theme, 0.55f, dp(7f))
                ps.sparks(sc.foeX, sc.foeY, 50, dp(700f), WizardArt.lighten(theme, 0.4f), dp(3f), 0.6f, dp(300f))
                sc.screen.shake(dp(5f))
                SoundEngine.play(Sfx.WHOOSH, 0.9f, 0.8f + 0.04f * amount)
            }
            else -> ext.onCue(c, lane, amount)
        }
    }

    /** Particles flowing from (x0, y0) to (x1, y1) (stolen mana, drained blood). */
    private fun stream(x0: Float, y0: Float, x1: Float, y1: Float, color: Int, n: Int) {
        val ang = atan2(y1 - y0, x1 - x0)
        repeat(n) {
            val sp = dp(500f + Random.nextFloat() * 400f)
            val a = ang + rnd(0.25f)
            fx.particles.spawn(PK.GLOW, x0 + rnd(dp(20f)), y0 + rnd(dp(20f)), cos(a) * sp, sin(a) * sp, 0.9f, dp(10f), dp(3f), color, color, 0.3f, 0f)
        }
    }

    fun onBossDefeated() {
        if (b.boss == Boss.CHAOS_GOD) defeatT = 0f
        v.darkness = 0f
        v.heat = 0f
        v.timeSlow = 0f
        v.darkness = min(v.darkness, 0.5f)
        v.bats = 0
        v.strings = 0f
    }
}
