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
import com.spellcast.duel.fx.MagicCircle
import com.spellcast.duel.fx.PK
import com.spellcast.duel.fx.ParticleSystem
import com.spellcast.duel.fx.RuneArt
import com.spellcast.duel.fx.WizardArt
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Draws Survival mode: the enemies, the target marker, their spells and the score. */
internal class SurvivalLayer(private val sc: DuelScene, private val d: SurvivalDirector) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val path = Path()
    private val rect = RectF()
    private val fx get() = sc.fx
    private val time get() = sc.time

    /** The enemy the marker sits on (eased between enemies). */
    private var markerX = Float.NaN
    private var marked: Enemy? = null

    private fun dp(x: Float) = sc.dp(x)
    private fun rnd(r: Float) = (Random.nextFloat() - 0.5f) * 2f * r
    fun x(e: Enemy) = sc.foeX + e.lane * sc.laneW
    fun y(e: Enemy) = sc.foeY + e.yOff * dp(36f)

    init {
        d.onCue = { c, e, amount, t -> onCue(c, e, amount, t) }
    }

    /** The lane of the enemy under the end of the stroke (the fingertip on release). */
    fun aimLane(px: Float): Float {
        val e = enemyNear(px) ?: return 0f
        marked = e
        return e.lane
    }

    private fun enemyNear(px: Float): Enemy? = d.living.minByOrNull { abs(x(it) - px) }

    // ------------------------------------------------------------------
    // Update
    // ------------------------------------------------------------------

    fun update(dt: Float) {
        // The marker follows where the player points; it stays on the last target otherwise.
        val px = sc.input.pointerX()
        if (px != null && d.state != SurvivalDirector.State.CHOOSING) enemyNear(px)?.let { marked = it }
        if (marked?.alive != true || marked !in d.enemies) marked = d.living.minByOrNull { abs(it.lane) }
        val m = marked
        if (m != null) markerX = if (markerX.isNaN()) x(m) else markerX + (x(m) - markerX) * min(1f, dt * 14f)
        val ps = fx.particles
        for (e in d.enemies) {
            if (!e.alive) continue
            val x = x(e); val y = y(e)
            when (e.kind) {
                EnemyKind.IMP -> if (Random.nextFloat() < dt * 10f) ps.spawn(PK.FIRE, x + rnd(dp(14f)), y + dp(10f), rnd(dp(20f)), -dp(50f), 0.5f, dp(8f), dp(2f),
                    0xFFFFC040.toInt(), 0xFFFF3010.toInt(), 1f, 0f)
                EnemyKind.HEALER -> if (Random.nextFloat() < dt * 6f) ps.spawn(PK.GLOW, x + rnd(dp(26f)), y + rnd(dp(30f)), 0f, -dp(30f), 0.9f, dp(7f), dp(2f),
                    0xFF5CFF9A.toInt(), 0xFF1E8A4A.toInt(), 1f, 0f)
                EnemyKind.WARLOCK -> if (Random.nextFloat() < dt * 8f) ps.spawn(PK.SMOKE, x + rnd(dp(20f)), y + dp(30f), rnd(dp(15f)), -dp(25f), 0.9f, dp(10f), dp(26f),
                    0xFF1A0A2A.toInt(), 0xFF1A0A2A.toInt(), 1f, 0f)
                else -> Unit
            }
            // The healer's green beam while she mends a friend.
            val t = e.healTarget
            if (e.drawing == Spell.HEAL && t != null && t.alive && Random.nextFloat() < dt * 30f) {
                val k = Random.nextFloat()
                ps.spawn(PK.GLOW, x + (x(t) - x) * k, y + (y(t) - y) * k, 0f, -dp(10f), 0.4f, dp(9f), dp(2f), 0xFFB6FFC8.toInt(), 0xFF5CFF9A.toInt(), 1f, 0f)
            }
        }
    }

    // ------------------------------------------------------------------
    // Moments
    // ------------------------------------------------------------------

    private fun onCue(c: SurvivalDirector.Cue, e: Enemy?, amount: Int, t: String?) {
        val w = sc.w.toFloat(); val h = sc.h.toFloat()
        when (c) {
            SurvivalDirector.Cue.WAVE -> {
                fx.addText(w / 2f, h * 0.44f, tr(R.string.survivallayer_wave_x, amount), 0xFFFFD27A.toInt(), dp(64f), 1.8f, vy = -10f)
                fx.addRing(w / 2f, h * 0.42f, dp(30f), w * 0.6f, 0xFFFFD27A.toInt(), 0.8f, dp(6f))
                SoundEngine.play(Sfx.GONG, 0.7f)
            }
            SurvivalDirector.Cue.NEW_KIND -> {
                if (t != null) fx.addText(w / 2f, h * 0.52f, tr(R.string.survivallayer_new_enemy_x, t), 0xFFFFB0B0.toInt(), dp(17f), 3.2f, vy = -6f, pop = false)
                if (e != null) fx.addRing(x(e), y(e), dp(20f), dp(120f), e.kind.glow, 1.2f, dp(5f))
            }
            SurvivalDirector.Cue.KILL -> if (e != null) {
                val x = x(e); val y = y(e)
                fx.particles.burst(x, y, 60, dp(420f), e.kind.glow, dp(12f), 0.8f)
                fx.particles.sparks(x, y, 30, dp(700f), 0xFFFFFFFF.toInt(), dp(2.5f), 0.5f)
                fx.particles.smoke(x, y + dp(20f), 10, dp(24f), 0xFF2A2333.toInt(), 1.0f)
                fx.addRing(x, y, dp(20f), dp(150f), e.kind.glow, 0.6f, dp(7f))
                fx.addText(x, y - dp(60f), "+$amount", 0xFFFFE08A.toInt(), dp(30f), 1.2f)
                SoundEngine.play(Sfx.BOOM, 0.8f)
                Haptics.tick()
                sc.screen.shake(dp(4f))
            }
            SurvivalDirector.Cue.IMMUNE -> if (e != null) {
                fx.particles.sparks(x(e), y(e), 30, dp(500f), 0xFFB0A89A.toInt(), dp(3f), 0.4f)
                fx.addText(sc.w / 2f, y(e) + dp(130f), tr(R.string.survivallayer_only_lightning_hurts_the_golem), 0xFF8FD8FF.toInt(), dp(19f), 1.4f, vy = -20f, pop = false)
                SoundEngine.play(Sfx.BLOCK, 0.6f)
            }
            SurvivalDirector.Cue.HEAL -> if (e != null) {
                fx.addRing(x(e), y(e), dp(20f), dp(100f), 0xFF5CFF9A.toInt(), 0.6f, dp(5f))
                fx.particles.burst(x(e), y(e), 30, dp(200f), 0xFF5CFF9A.toInt(), dp(9f), 0.7f)
                fx.addText(x(e), y(e) - dp(50f), "+$amount", 0xFF5CFF9A.toInt(), dp(22f), 1.0f)
                SoundEngine.play(Sfx.HEAL, 0.6f)
            }
            SurvivalDirector.Cue.CLEARED, SurvivalDirector.Cue.PERFECT -> {
                val perfect = c == SurvivalDirector.Cue.PERFECT
                fx.addText(w / 2f, h * 0.42f, if (perfect) tr(R.string.survivallayer_flawless) else tr(R.string.survivallayer_wave_complete), 0xFF7AFFB0.toInt(), dp(44f), 1.7f, vy = -10f)
                fx.addText(w / 2f, h * 0.49f, "+$amount", 0xFFFFE08A.toInt(), dp(30f), 1.7f, vy = -10f)
                SoundEngine.play(Sfx.VICTORY, 0.6f)
            }
            SurvivalDirector.Cue.PERK -> if (t != null) {
                val px = if (e != null) x(e) else w / 2f
                val py = if (e != null) y(e) - dp(90f) else h * 0.4f
                fx.addText(px, py, t, 0xFFFFD27A.toInt(), dp(if (e != null) 20f else 34f), 1.3f, vy = -25f, pop = e == null)
                if (e == null) {
                    fx.addRing(w / 2f, h * 0.7f, dp(30f), w * 0.7f, 0xFFFF8A3D.toInt(), 1.0f, dp(8f))
                    SoundEngine.play(Sfx.LEVEL_UP, 0.8f)
                }
            }
            SurvivalDirector.Cue.COMBO -> fx.addText(w / 2f, h * 0.36f, "${t ?: tr(R.string.survivallayer_combo)}  +$amount", 0xFFFFC26A.toInt(), dp(20f), 1.2f, vy = -30f, pop = false)
            SurvivalDirector.Cue.EVENT -> if (t != null) {
                if (e != null) {
                    fx.addText(x(e), y(e) - dp(110f), t, 0xFFFFE6B0.toInt(), dp(17f), 1.3f, vy = -22f, pop = false)
                    fx.addRing(x(e), y(e), dp(16f), dp(90f), e.kind.glow, 0.5f, dp(4f))
                    fx.particles.burst(x(e), y(e), 18, dp(180f), e.kind.glow, dp(7f), 0.5f)
                } else {
                    fx.addText(w / 2f, h * 0.62f, t, 0xFFFFB0B0.toInt(), dp(22f), 1.3f, vy = -16f, pop = false)
                }
            }
            SurvivalDirector.Cue.BOOM -> if (e != null) {
                val x = x(e); val y = y(e)
                fx.particles.burst(x, y, 80, dp(520f), 0xFFFF8A2A.toInt(), dp(14f), 0.9f)
                fx.particles.sparks(x, y, 40, dp(800f), 0xFFFFE070.toInt(), dp(3f), 0.6f)
                fx.particles.smoke(x, y, 16, dp(34f), 0xFF2A1A10.toInt(), 1.3f)
                fx.addRing(x, y, dp(20f), dp(200f), 0xFFFFA030.toInt(), 0.6f, dp(10f))
                if (t != null) fx.addText(x, y - dp(70f), t, 0xFFFF8A5A.toInt(), dp(24f), 1.1f, vy = -30f)
                SoundEngine.play(Sfx.BOOM, 1f)
                Haptics.tick()
                sc.screen.shake(dp(8f))
            }
            SurvivalDirector.Cue.MINI_BOSS -> {
                if (t != null) fx.addText(w / 2f, h * 0.53f, t, 0xFFFF7A6A.toInt(), dp(30f), 2.6f, vy = -6f)
                if (e != null) {
                    fx.addRing(x(e), y(e), dp(30f), w * 0.7f, e.kind.glow, 1.4f, dp(9f))
                    fx.particles.burst(x(e), y(e), 70, dp(400f), e.kind.glow, dp(12f), 1f)
                }
                SoundEngine.play(Sfx.GONG, 1f)
                sc.screen.shake(dp(6f))
            }
        }
    }

    // ------------------------------------------------------------------
    // Drawing
    // ------------------------------------------------------------------

    fun drawEnemies(canvas: Canvas, s0: Float) {
        val n = d.enemies.size
        val s = s0 * when { n >= 4 -> 0.74f; n == 3 -> 0.82f; else -> 0.92f }
        // A living totem links every other creature (they take less damage).
        for (tm in d.enemies) {
            if (!tm.alive || tm.kind != EnemyKind.TOTEM) continue
            for (o in d.enemies) if (o.alive && o !== tm) SurvivalArt.totemLink(canvas, x(tm), y(tm) - dp(50f) * s / s0, x(o), y(o), time + o.id, s)
        }
        for (e in d.enemies) {
            if (!e.alive && e.dying <= 0f) continue
            val x = x(e); val y = y(e)
            val ks = e.kind.size
            if (e.alive) MagicCircle.draw(canvas, x, y + dp(70f) * s / s0 * ks, dp(46f) * ks, dp(12f) * ks, e.kind.glow, time + e.id, 0.6f * e.appear)
            val a = if (e.alive) e.appear else e.dying
            val fade = a < 0.99f
            if (fade) canvas.saveLayerAlpha(x - dp(120f) * ks, y - dp(150f) * ks, x + dp(120f) * ks, y + dp(140f) * ks, (a * 255).toInt())
            val jx = if (!e.alive) rnd(dp(6f)) else 0f
            val casting = e.drawProgress
            val t = time + e.id * 0.7f
            when (e.kind) {
                EnemyKind.APPRENTICE -> WizardArt.draw(canvas, x + jx, y, s, e.kind.robe, e.kind.glow, t, e.flash, casting)
                EnemyKind.HEALER -> {
                    WizardArt.draw(canvas, x + jx, y, s, e.kind.robe, e.kind.glow, t, e.flash, casting)
                    // A halo and a cross on the hat.
                    addStroke.strokeWidth = dp(3f)
                    addStroke.color = ParticleSystem.withAlpha(0xFFB6FFC8.toInt(), 0.8f)
                    rect.set(x - dp(20f), y - dp(86f) * s / s0, x + dp(20f), y - dp(76f) * s / s0)
                    canvas.drawOval(rect, addStroke)
                    WizardArt.glowSprite(canvas, x, y - dp(40f) * s / s0, dp(70f), 0xFF5CFF9A.toInt(), 0.18f + 0.1f * sin(t * 3f))
                }
                EnemyKind.WARLOCK -> {
                    WizardArt.glowSprite(canvas, x, y, dp(150f) * s / s0, e.kind.glow, 0.22f + 0.1f * sin(t * 4f))
                    WizardArt.draw(canvas, x + jx, y, s, e.kind.robe, e.kind.glow, t, e.flash, casting)
                    SurvivalArt.horns(canvas, x + jx, y - dp(58f) * s / s0, s)
                }
                EnemyKind.IMP -> SurvivalArt.imp(canvas, x + jx, y, s, t, e.flash, casting)
                EnemyKind.GOLEM -> SurvivalArt.golem(canvas, x + jx, y, s, t, e.flash, casting)
                else -> SurvivalArt.draw(canvas, e, x + jx, y, s, t)
            }
            if (e.healed > 0f) WizardArt.glowSprite(canvas, x, y, dp(110f), 0xFF5CFF9A.toInt(), 0.5f * e.healed)
            if (fade) canvas.restore()
            if (!e.alive) continue
            // The rune it is drawing (the tell before its spell).
            e.drawing?.let { sp ->
                val c = if (sp == Spell.HEAL) Spell.HEAL.color else e.kind.glow
                val ry = y - dp(96f) * s / s0 * ks
                RuneArt.draw(canvas, sp, x, ry, dp(36f), c, dp(2.5f), e.drawProgress)
                val (px, py) = RuneArt.tip(sp, x, ry, dp(36f), e.drawProgress)
                WizardArt.glowSprite(canvas, px, py, dp(12f), c, 0.9f)
            }
            hpBar(canvas, e, x, y + dp(78f) * s / s0 * ks)
            if (e.kind == EnemyKind.BOMBER) SurvivalArt.fuseLabel(canvas, text, x, y - dp(64f) * s / s0, e.guard, sc.dp(1f))
        }
        drawMarker(canvas, s / s0)
    }

    private fun hpBar(canvas: Canvas, e: Enemy, x: Float, by: Float) {
        val bw = dp(64f)
        paint.color = 0xAA000000.toInt()
        rect.set(x - bw / 2f, by, x + bw / 2f, by + dp(7f))
        canvas.drawRoundRect(rect, dp(3.5f), dp(3.5f), paint)
        paint.color = if (e.flash > 0.5f) 0xFFFFFFFF.toInt() else 0xFFFF3D5A.toInt()
        rect.set(x + bw / 2f - bw * (e.hp / e.maxHp).coerceIn(0f, 1f), by, x + bw / 2f, by + dp(7f))
        canvas.drawRoundRect(rect, dp(3.5f), dp(3.5f), paint)
        val icon = when (e.kind) {
            EnemyKind.GOLEM -> "⚡"
            EnemyKind.HEALER -> "✚"
            EnemyKind.STORM -> "❄"
            EnemyKind.DRAKE -> "💧"
            EnemyKind.MIRROR_KNIGHT -> if (e.guard > 0f) "🛡" else null
            else -> if (e.kind.miniBoss) "👑" else null
        }
        if (icon != null) {
            text.textSize = dp(13f)
            text.color = when (e.kind) {
                EnemyKind.GOLEM -> Spell.LIGHTNING.glow
                EnemyKind.STORM -> 0xFFB8F4FF.toInt()
                EnemyKind.DRAKE -> 0xFF7AC8FF.toInt()
                EnemyKind.HEALER -> 0xFF5CFF9A.toInt()
                else -> 0xFFFFD27A.toInt()
            }
            canvas.drawText(icon, x - bw / 2f - dp(10f), by + dp(8f), text)
        }
    }

    /** Rotating brackets around the enemy the next spell goes to. */
    private fun drawMarker(canvas: Canvas, k: Float) {
        val m = marked ?: return
        if (!m.alive || markerX.isNaN() || sc.engine.phase.value != Phase.FIGHT) return
        val x = markerX
        val y = y(m)
        val r = dp(62f) * (0.7f + 0.3f * k) * (1f + 0.06f * sin(time * 6f))
        val c = 0xFFFFD27A.toInt()
        addStroke.strokeWidth = dp(3f)
        addStroke.color = ParticleSystem.withAlpha(c, 0.85f)
        rect.set(x - r, y - r, x + r, y + r)
        val rot = time * 90f
        for (i in 0 until 4) canvas.drawArc(rect, rot + i * 90f, 40f, false, addStroke)
        // A little arrow above it.
        val ay = y - r - dp(14f) + sin(time * 5f) * dp(3f)
        path.rewind()
        path.moveTo(x - dp(9f), ay - dp(10f))
        path.lineTo(x + dp(9f), ay - dp(10f))
        path.lineTo(x, ay)
        path.close()
        paint.color = c
        canvas.drawPath(path, paint)
    }

    // ------------------------------------------------------------------
    // Enemy spells
    // ------------------------------------------------------------------

    fun drawShot(canvas: Canvas, p: Projectile, x: Float, y: Float) {
        when (p.kind) {
            ShotKind.BOULDER -> {
                val r = dp(20f) * (0.7f + 0.3f * p.progress)
                WizardArt.glowSprite(canvas, x, y, r * 2.6f, 0xFF8FD8FF.toInt(), 0.3f)
                canvas.save()
                canvas.rotate(time * 260f + p.id * 40f, x, y)
                paint.color = 0xFF7A6E60.toInt()
                canvas.drawRoundRect(x - r, y - r * 0.85f, x + r, y + r * 0.85f, r * 0.4f, r * 0.4f, paint)
                paint.color = 0xFF5A5046.toInt()
                canvas.drawCircle(x + r * 0.3f, y + r * 0.2f, r * 0.35f, paint)
                canvas.restore()
            }
            ShotKind.FROST_ORB -> {
                WizardArt.glowSprite(canvas, x, y, dp(70f), 0xFF9FF4FF.toInt(), 0.55f)
                paint.color = 0xEEDFFBFF.toInt()
                canvas.drawCircle(x, y, dp(12f), paint)
                stroke.strokeWidth = dp(2f)
                stroke.color = 0xFF3A8AC0.toInt()
                for (i in 0 until 3) {
                    val a = i * 1.047f + time * 2f
                    canvas.drawLine(x - cos(a) * dp(10f), y - sin(a) * dp(10f), x + cos(a) * dp(10f), y + sin(a) * dp(10f), stroke)
                }
            }
            ShotKind.SHADOW -> {
                WizardArt.glowSprite(canvas, x, y, dp(70f), EnemyKind.WARLOCK.glow, 0.5f)
                paint.color = 0xFF07030C.toInt()
                canvas.drawCircle(x, y, dp(14f), paint)
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = ParticleSystem.withAlpha(EnemyKind.WARLOCK.glow, 0.9f)
                rect.set(x - dp(19f), y - dp(19f), x + dp(19f), y + dp(19f))
                for (i in 0 until 3) canvas.drawArc(rect, (time * 300f + i * 120f) % 360f, 70f, false, addStroke)
            }
            else -> SurvivalArt.shot(canvas, p, x, y, dp(1f), time)
        }
    }

    fun emitTrail(p: Projectile, x: Float, y: Float, n: Int) {
        val ps = fx.particles
        when (p.kind) {
            ShotKind.SHADOW -> repeat(max(1, n / 2)) {
                ps.spawn(PK.SMOKE, x + rnd(dp(10f)), y + rnd(dp(10f)), rnd(dp(30f)), -dp(20f), 0.6f, dp(12f), dp(24f), 0xFF140A20.toInt(), 0xFF140A20.toInt(), 1f, 0f)
            }
            ShotKind.BOULDER -> if (Random.nextFloat() < 0.5f) {
                ps.spawn(PK.SMOKE, x + rnd(dp(10f)), y + rnd(dp(10f)), 0f, -dp(10f), 0.5f, dp(8f), dp(18f), 0xFF8A7E6E.toInt(), 0xFF5A5046.toInt(), 1f, 0f)
            }
            ShotKind.FROST_ORB -> repeat(max(1, n / 2)) {
                ps.spawn(PK.GLOW, x + rnd(dp(14f)), y + rnd(dp(14f)), rnd(dp(30f)), -dp(20f), 0.5f, dp(7f), dp(2f), 0xFFFFFFFF.toInt(), 0xFFB8E0FF.toInt(), 1f, 0f)
            }
            ShotKind.STINGER -> if (Random.nextFloat() < 0.6f) {
                ps.spawn(PK.GLOW, x + rnd(dp(6f)), y, 0f, dp(40f), 0.5f, dp(6f), dp(2f), 0xFFB6FF5A.toInt(), 0xFF3A8A1A.toInt(), 1f, 0f)
            }
            ShotKind.FANG -> repeat(max(1, n / 2)) {
                ps.spawn(PK.FIRE, x + rnd(dp(10f)), y + rnd(dp(10f)), rnd(dp(20f)), -dp(30f), 0.5f, dp(10f), dp(3f), 0xFFB0FFD8.toInt(), 0xFF1A8A5A.toInt(), 1f, 0f)
            }
            ShotKind.LAVA -> repeat(max(1, n / 2)) {
                ps.spawn(PK.FIRE, x + rnd(dp(12f)), y + rnd(dp(12f)), rnd(dp(30f)), -dp(30f), 0.5f, dp(12f), dp(3f), 0xFFFFE070.toInt(), 0xFFFF3010.toInt(), 1f, 0f)
            }
            ShotKind.SCYTHE -> if (Random.nextFloat() < 0.5f) {
                ps.spawn(PK.GLOW, x + rnd(dp(14f)), y + rnd(dp(14f)), 0f, 0f, 0.3f, dp(6f), dp(1f), 0xFFFFFFFF.toInt(), 0xFFB8D8FF.toInt(), 1f, 0f)
            }
            else -> Unit
        }
    }

    // ------------------------------------------------------------------
    // HUD
    // ------------------------------------------------------------------

    /** Score in the middle, the wave on one side and the multiplier on the other. */
    fun drawHud(canvas: Canvas, top: Float) {
        val w = sc.w.toFloat()
        text.setShadowLayer(dp(8f), 0f, 0f, 0xFFFF8A3D.toInt())
        text.textSize = dp(30f)
        text.color = 0xFFFFE08A.toInt()
        canvas.drawText("%,d".format(d.score), w / 2f, top + dp(28f), text)
        text.clearShadowLayer()
        text.textSize = dp(17f)
        text.color = 0xFFFFFFFF.toInt()
        canvas.drawText(tr(R.string.survivallayer_wave_x, d.wave), w - dp(52f), top + dp(24f), text)
        val m = d.multiplier
        text.color = when {
            m >= 3f -> 0xFFFF5AD8.toInt()
            m >= 2f -> 0xFFFF8A3D.toInt()
            m > 1f -> 0xFFFFD27A.toInt()
            else -> 0xAAFFFFFF.toInt()
        }
        text.textSize = dp(if (m > 1f) 20f else 16f) * (1f + if (m > 1f) 0.04f * sin(time * 8f) else 0f)
        canvas.drawText("×" + "%.2f".format(m).trimEnd('0').trimEnd('.'), dp(100f), top + dp(24f), text)
        // How many enemies are still standing.
        val alive = d.living.size
        if (alive > 0) {
            text.textSize = dp(12f)
            text.color = 0xBBFFFFFF.toInt()
            canvas.drawText(tr(R.string.survivallayer_enemies_x, alive), w / 2f, top + dp(46f), text)
        }
    }
}
