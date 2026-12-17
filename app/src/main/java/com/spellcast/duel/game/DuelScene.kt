package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import com.spellcast.duel.audio.Haptics
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.audio.Vocal
import com.spellcast.duel.fx.AttackFx
import com.spellcast.duel.data.InputMode
import com.spellcast.duel.fx.BarArt
import com.spellcast.duel.fx.BossArt
import com.spellcast.duel.fx.BossPose
import com.spellcast.duel.fx.EffectLayer
import com.spellcast.duel.fx.FxAssets
import com.spellcast.duel.fx.MagicCircle
import com.spellcast.duel.fx.PK
import com.spellcast.duel.fx.ParticleSystem
import com.spellcast.duel.fx.RuneArt
import com.spellcast.duel.fx.Scene
import com.spellcast.duel.fx.ScreenFx
import com.spellcast.duel.fx.ArenaBackground
import com.spellcast.duel.fx.WizardArt
import com.spellcast.duel.input.CastInput
import com.spellcast.duel.input.HandTracker
import com.spellcast.duel.input.InputSource
import com.spellcast.duel.input.TwoHandPen
import com.spellcast.duel.recognition.Pt
import com.spellcast.duel.recognition.SpellRecognizer
import kotlin.math.roundToInt
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Shared camera/air-casting state for scenes that accept casting input. */
class CastingSetup(
    val hand: HandTracker?,
    var mode: InputMode,
) {
    /** Set by the UI when the camera is bound and running. */
    var airActive = false
}

/**
 * The duel arena: simulates the [DuelEngine] and renders everything with particles,
 * lightning, shockwaves, screen shake, slow motion and a glowing HUD.
 */
class DuelScene(
    context: Context,
    val engine: DuelEngine,
    private val ai: FoeBrain?,
    private val casting: CastingSetup,
    private val playerLevel: Int,
    var debug: Boolean,
    private val onCastAttempt: (Spell?) -> Unit,
    private val latencyMs: () -> Int = { -1 },
) : Scene {
    internal val density = context.resources.displayMetrics.density
    val fx = EffectLayer()
    val screen = ScreenFx()
    /** The procedurally drawn arena behind the duel. */
    val arenaBg = ArenaBackground()
    /** Called (from the game thread) whenever the arena changes, e.g. to switch its ambient sound. */
    @Volatile var onArenaChanged: ((Arena) -> Unit)? = null
    var arena: Arena = Arena.TOWER
        set(v) {
            field = v
            arenaBg.arena = v
            fx.setTint(android.graphics.LightingColorFilter(v.tintMul and 0xFFFFFF, v.tintAdd and 0xFFFFFF))
            onArenaChanged?.invoke(v)
        }
    var graphics: GraphicsQuality
        get() = arenaBg.quality
        set(v) { arenaBg.quality = v }
    internal val input = CastInput { pts, src, slot -> onStroke(pts, src, slot) }
    private val handPen = TwoHandPen(input)
    private val dualCaster = DualCaster()
    private var announcedDowngrade = false
    private val governor = com.spellcast.duel.fx.QualityGovernor()
    internal var time = 0f
        private set
    internal var w = 1
        private set
    internal var h = 1
        private set

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val add = FxAssets.additive()
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = 0xFFFFFFFF.toInt()
    }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val flashPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val pos = FloatArray(2)

    // Corner rune display after each cast (two runes for a dual cast).
    private var runeSpell2: Spell? = null
    private var runeSpell: Spell? = null
    private var runeLife = 0f
    // AI / opponent speech bubble.
    private var speech: String? = null
    private var speechLife = 0f

    /** Named combos the player has already discovered, and a callback for new ones. */
    var knownCombos: MutableSet<Combo> = HashSet()

    /** A game against another phone: combo slow motion would slow only this screen, so it is skipped. */
    var online = false
    var onComboDiscovered: ((Combo) -> Unit)? = null
    /** Every named combo the player performs (for the Combo Book counts). */
    var onComboPerformed: ((Combo) -> Unit)? = null
    /** Seconds left of full-screen combo overlays. */
    private var blizzard = 0f
    private var iceAge = 0f
    private var legendary = 0f
    private var legendaryCombo: Combo? = null

    private val smokePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    // Steam cloud puffs: (x, y) in 0..1, size factor and phase.
    private val steamPuffs = Array(22) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), 0.7f + Random.nextFloat() * 0.6f, Random.nextFloat() * 6.28f) }

    /** Non-null in a campaign boss fight. */
    private val boss: BossBrain? = ai as? BossBrain
    /** Visuals of later bosses' mechanics (copies, darkness, bats...). */
    private val bossLayer: BossLayer? = boss?.let { BossLayer(this, it) }

    /** How visible the boss is (1 for every other foe); see [BossLayer.visibility]. */
    internal fun bossVisibility(): Float = if (bossLayer != null && bossLayer.drawsBoss) bossLayer.visibility() else 1f
    /** Visuals of the expansion spells (walls, cages, curses...). */
    private val spellFx = SpellVisuals(this)
    /** The three stages of every attack (charge-up, flight, impact), blocks and misses. */
    internal val attackFx = AttackFx(density, fx)
    private val comboFx = ComboVisuals(this)
    /** The equipped loadout: the only spells the recognizer listens for. */
    var activeSpells: List<Spell> = Spell.classic
        set(v) { field = v; engine.playerSpells = v }
    /** The spell hint bar: expanded shows bigger shapes with names. */
    @Volatile var hintsExpanded = false
    /** Spells the player really owns (by level or boss); null = judge by level only. */
    var ownedSpells: Set<Spell>? = null
    /** Classic spells go by [playerLevel] (boss fights lend them); the rest must be owned. */
    private fun unlocked(s: Spell): Boolean {
        val owned = ownedSpells ?: return playerLevel >= s.unlockLevel
        return s in owned || (s.isClassic && playerLevel >= s.unlockLevel)
    }
    private val pose = BossPose()
    /** What the player did this match (daily challenges). */
    val stats = MatchStats()
    /** Non-null in Survival mode (waves of enemies). */
    internal val survival: SurvivalDirector? = ai as? SurvivalDirector
    private val survivalLayer: SurvivalLayer? = survival?.let { SurvivalLayer(this, it) }
    /** Seconds of victory fireworks left (after beating a boss). */
    private var fireworks = 0f
    private var fireworkTimer = 0f
    private var lastWarning: String? = null

    init {
        arena = Arena.TOWER
        ai?.onLine = { line -> speech = line; speechLife = 3f; mutter() }
        boss?.onSpecial = { sp, released -> onBossSpecial(sp, released) }
        boss?.onCue = { c, lane, amount -> bossLayer?.onCue(c, lane, amount) }
        boss?.onAnnounce = { text, color, onMe -> bossLayer?.announce(text, color, onMe) }
    }

    fun say(line: String) { speech = line; speechLife = 3f; mutter() }

    /** Wordless muttering under a speech bubble: deep for a boss. */
    private fun mutter() = SoundEngine.vocal(Vocal.MURMUR, 0.7f, if (boss != null) 0.62f else 1.1f)

    /** A grunt from [side]: the player, a wizard foe (another voice) or a boss. */
    private fun grunt(side: Side, v: Vocal, gain: Float = 1f) {
        if (side == Side.FOE && boss != null) {
            SoundEngine.vocal(if (v == Vocal.PAIN) Vocal.BOSS_GROWL else Vocal.BOSS_ROAR, gain * 0.8f, 0.9f + Random.nextFloat() * 0.25f)
        } else SoundEngine.vocal(v, gain, if (side == Side.FOE) 1.18f else 1f)
    }

    // ------------------------------------------------------------------
    // Layout helpers
    // ------------------------------------------------------------------

    internal fun dp(v: Float) = v * density
    internal val foeX get() = w / 2f
    internal val foeY get() = h * 0.21f - (boss?.altitude ?: 0f) * h * 0.05f
    internal val foeGroundY get() = h * 0.21f + dp(78f)
    internal val meX get() = w / 2f
    internal val meY get() = h * 0.83f
    /** Horizontal distance between boss copies (lanes -1, 0, 1). */
    internal val laneW get() = w * 0.3f
    private val topPad get() = dp(30f)

    private fun target(side: Side, out: FloatArray) {
        if (side == Side.FOE) { out[0] = foeX + (boss?.realLane ?: 0f) * laneW; out[1] = foeY + dp(10f) } else { out[0] = meX; out[1] = meY }
    }

    /** Current position of a projectile on its curved path. */
    internal fun projectilePos(p: Projectile, out: FloatArray) {
        val t = p.progress
        val sx: Float; val sy: Float; val ex: Float; val ey: Float
        val lx = p.lane * laneW
        if (p.from == Side.ME) { sx = meX; sy = meY - dp(20f); ex = foeX + lx; ey = foeY + dp(10f) }
        else { sx = foeX + lx + dp(48f); sy = foeY - dp(40f); ex = meX; ey = meY }
        if (p.spell == Spell.METEOR) {
            // Meteors fall from the sky onto the target.
            val dir = if (p.curve >= 0f) 1f else -1f
            val mx0 = ex + dir * w * 0.7f
            val my0 = -h * 0.12f
            val e = t * t
            out[0] = mx0 + (ex - mx0) * e
            out[1] = my0 + (ey - my0) * e
            return
        }
        val cx = (sx + ex) / 2f + p.curve * w * 0.35f
        val cy = (sy + ey) / 2f
        val u = 1f - t
        out[0] = u * u * sx + 2 * u * t * cx + t * t * ex
        out[1] = u * u * sy + 2 * u * t * cy + t * t * ey
    }

    // ------------------------------------------------------------------
    // Input
    // ------------------------------------------------------------------

    private val airEnabled: Boolean
        get() = casting.airActive && casting.mode != InputMode.TOUCH

    override fun onTouch(event: MotionEvent): Boolean {
        input.touchEnabled = !(casting.mode == InputMode.AIR && casting.airActive)
        return input.onTouch(event)
    }

    private fun onStroke(points: List<Pt>, src: InputSource, slot: Int) {
        if (engine.phase.value != Phase.FIGHT) return
        val minSize = dp(if (src == InputSource.AIR) 50f else 40f)
        if (points.size < 3) return
        val r = SpellRecognizer.recognize(points, minSize, activeSpells, air = src == InputSource.AIR)
        val last = points.last()
        if (r.spell == null) {
            onCastAttempt(null)
            stats.onAttempt(null)
            fizzle(last.x, last.y)
            SpellRecognizer.fizzleHint(r, activeSpells)?.let { hint ->
                fx.addText(w / 2f, h * 0.6f, hint, 0xFFFFD98A.toInt(), dp(19f), 1.7f, vy = -18f, pop = false)
            }
        } else {
            onCastAttempt(r.spell)
            stats.onAttempt(r.spell)
            if (r.spell.travelTime > 0f && aimAtSkull(points, r.spell)) return
            if (r.spell.travelTime > 0f) bossLayer?.let { aimLane = it.aimLane(points) }
            // Survival: the spell goes to the enemy under the fingertip when the stroke ends.
            if (r.spell.travelTime > 0f) survivalLayer?.let { aimLane = it.aimLane(last.x) }
        }
        perform(dualCaster.stroke(r.spell, slot, input.isDrawing(1 - slot)))
    }

    /** Necromancer fights: an attack spell drawn on top of a skull smashes that skull. */
    private fun aimAtSkull(points: List<Pt>, spell: Spell): Boolean {
        if (boss == null) return false
        var cx = 0f; var cy = 0f
        for (p in points) { cx += p.x; cy += p.y }
        cx /= points.size; cy /= points.size
        var best: Projectile? = null
        var bestD = dp(SKULL_AIM_DP) * dp(SKULL_AIM_DP)
        for (p in engine.projectiles) {
            if (p.kind != ShotKind.SKULL) continue
            projectilePos(p, pos)
            val d = (pos[0] - cx) * (pos[0] - cx) + (pos[1] - cy) * (pos[1] - cy)
            if (d < bestD) { bestD = d; best = p }
        }
        val skull = best ?: return false
        val fail = engine.castLocal(spell, unlocked(spell), skull.id)
        if (fail == null) { runeSpell = spell; runeSpell2 = null; runeLife = 1.4f }
        return true
    }

    private fun perform(actions: List<DualCaster.Action>) {
        for (a in actions) when (a) {
            is DualCaster.Action.Single -> castSingle(a.spell)
            is DualCaster.Action.Dual -> castDual(a.first, a.second)
        }
    }

    /** Lane of the boss copy the last stroke was drawn over. */
    private var aimLane = 0f

    private fun castSingle(spell: Spell) {
        val fail = engine.castLocal(spell, unlocked(spell), lane = if (spell.isProjectile) aimLane else 0f)
        if (fail == null) { runeSpell = spell; runeSpell2 = null; runeLife = 1.4f }
    }

    private fun castDual(a: Spell, b: Spell) {
        val fail = engine.castDualLocal(a, b, unlocked(a), unlocked(b), aimLane)
        if (fail == null) {
            runeSpell = a; runeSpell2 = b; runeLife = 1.8f
            return
        }
        val msg = when (fail) {
            CastFail.NO_MANA -> tr(R.string.duelscene_not_enough_mana_for_a_dual_cast)
            CastFail.DUAL_COOLDOWN -> tr(R.string.duelscene_dual_cast_is_still_recharging)
            CastFail.DUAL_METEOR -> tr(R.string.duelscene_meteor_can_t_be_used_in_a_dual_cast)
            else -> null
        }
        if (msg != null) fx.addText(w / 2f, h * 0.64f, msg, 0xFFFFC26A.toInt(), dp(20f), 1.3f, vy = -30f, pop = false)
        // Fall back to casting them one after the other (which can still make a combo).
        castSingle(a)
        castSingle(b)
    }

    private fun fizzle(x: Float, y: Float) {
        attackFx.poof(x, y, 0xFF9A8FB0.toInt())
        fx.particles.smoke(x, y, 10, dp(22f), 0xFF4A4458.toInt(), 1.0f)
        fx.particles.burst(x, y, 12, dp(60f), 0xFF9A8FB0.toInt(), dp(6f), 0.5f)
        fx.addText(x, y - dp(30f), tr(R.string.trainingscene_poof), 0xFFB8A8D0.toInt(), dp(20f), 0.9f)
        SoundEngine.play(Sfx.FIZZLE, 0.8f)
        Haptics.fizzle()
    }

    // ------------------------------------------------------------------
    // Update
    // ------------------------------------------------------------------

    override fun update(dt: Float, width: Int, height: Int) {
        w = width; h = height
        screen.update(dt)
        // During a hit-stop the picture freezes for a few frames. Offline the whole fight waits;
        // in a network duel only the picture does (the engine must stay in step with the peer).
        val stopped = screen.stopped
        val gdt = dt * screen.timeScale
        val sdt = if (stopped) 0f else gdt
        val edt = if (stopped && engine.net != null) gdt else sdt
        time += sdt

        input.enabled = engine.phase.value == Phase.FIGHT && !engine.paused
        if (airEnabled) {
            input.colors[0] = CastInput.LEFT_COLOR
            input.colors[1] = CastInput.RIGHT_COLOR
            handPen.update(casting.hand?.latest?.get(), w, h)
        } else {
            val tc = CastInput.touchColors(engine.me.glow)
            input.colors[0] = tc[0]; input.colors[1] = tc[1]
            if (input.anyHandVisible) handPen.reset()
        }
        // A phone that cannot keep up gets a lighter picture for the rest of this fight.
        val q = governor.feed(dt, fpsProvider(), graphics)
        if (q != graphics) {
            graphics = q
            fx.addText(w / 2f, h * 0.7f, tr(R.string.duelscene_graphics_lowered), 0xFFB8C4FF.toInt(), dp(14f), 2.2f, vy = -10f, pop = false)
        }
        casting.hand?.let { hand ->
            hand.renderFps = fpsProvider()
            if (!announcedDowngrade && hand.downgraded.value) {
                announcedDowngrade = true
                fx.addText(w / 2f, h * 0.66f, tr(R.string.duelscene_the_device_is_busy_switching_to_trac), 0xFFB8C4FF.toInt(), dp(16f), 2.5f, vy = -10f, pop = false)
            }
        }
        if (engine.phase.value == Phase.FIGHT && !engine.paused) perform(dualCaster.update(dt, input::isDrawing))
        else dualCaster.reset()

        if (!engine.paused) {
            engine.update(edt)
            ai?.update(edt)
        }
        updateBoss(sdt)
        bossLayer?.update(sdt)
        boss?.noteVisibility(bossVisibility(), sdt)
        survivalLayer?.update(sdt)
        updateArena(sdt)
        handleEvents()
        emitProjectileTrails(sdt)
        SpellColors.current = null
        emitAmbient(sdt)
        input.update(gdt, fx)
        fx.update(sdt)
        attackFx.quality = graphics
        fx.particles.density = when (graphics) { GraphicsQuality.LOW -> 0.55f; GraphicsQuality.MEDIUM -> 0.8f; GraphicsQuality.HIGH -> 1f }
        attackFx.update(sdt)
        numbers.update(sdt)
        spellFx.update(sdt)
        if (runeLife > 0f) runeLife -= dt
        if (speechLife > 0f) speechLife -= dt
        blizzard = max(0f, blizzard - sdt)
        iceAge = max(0f, iceAge - sdt)
        legendary = max(0f, legendary - dt)
        telegraphFlash = max(0f, telegraphFlash - dt * 3f)
    }

    private fun handleEvents() {
        if (engine.events.isEmpty()) return
        val list = ArrayList(engine.events)
        engine.events.clear()
        for (e in list) stats.onEvent(e)
        // Each event is drawn in the colors of the wizard whose spell it is.
        for (e in list) SpellColors.using(eventPalette(e)) { dispatch(e) }
    }

    /** The spell colors of whoever an event belongs to. */
    private fun eventPalette(e: GameEvent): SpellPalette? = when (e) {
        is GameEvent.Cast -> pal(e.side)
        is GameEvent.Impact -> pal(e.p.from)
        is GameEvent.Effect -> e.p?.let { pal(it.from) }
        is GameEvent.SkullSmashed -> pal(e.by.from)
        else -> null
    }

    private fun pal(side: Side): SpellPalette = if (side == Side.ME) engine.me.palette else engine.foe.palette

    /** Tests listen here to every event the scene handles. */
    internal var onEventProbe: ((GameEvent) -> Unit)? = null
    /** Tests set this to draw a frame without the opponent. */
    internal var probeHideFoe = false

    private fun dispatch(e: GameEvent) {
        onEventProbe?.invoke(e)
        when (e) {
            is GameEvent.Cast -> onCast(e)
            is GameEvent.Impact -> onImpact(e)
            is GameEvent.Healed -> onHealed(e)
            is GameEvent.Rejected -> onRejected(e)
            is GameEvent.Tick -> onTick(e)
            is GameEvent.Countdown -> {
                fx.addText(w / 2f, h * 0.5f, e.n.toString(), 0xFFFFE08A.toInt(), dp(110f), 0.9f, vy = 0f)
                fx.addRing(w / 2f, h * 0.47f, dp(20f), dp(160f), 0xFFFFE08A.toInt(), 0.7f, dp(4f))
                SoundEngine.play(Sfx.TICK)
                Haptics.tick()
            }
            is GameEvent.Fight -> {
                fx.addText(w / 2f, h * 0.5f, tr(R.string.duelscene_fight), 0xFFFF8A3D.toInt(), dp(72f), 1.2f, vy = -20f)
                fx.addRing(w / 2f, h * 0.48f, dp(30f), w * 0.7f, 0xFFFF8A3D.toInt(), 0.8f, dp(8f))
                fx.particles.burst(w / 2f, h * 0.48f, 120, dp(700f), 0xFFFFB050.toInt(), dp(10f), 1f, PK.FIRE, 0xFFFF3020.toInt())
                screen.shake(dp(8f))
                SoundEngine.play(Sfx.GONG)
                ai?.say(AiLines.Moment.START, force = true)
            }
            is GameEvent.Knockout -> onKnockout(e)
            is GameEvent.SkullSmashed -> onSkullSmashed(e)
            is GameEvent.Effect -> onEffect(e)
            is GameEvent.ComboFailed -> onComboFailed(e)
        }
    }

    private fun onSkullSmashed(e: GameEvent.SkullSmashed) {
        projectilePos(e.skull, pos)
        val x = pos[0]; val y = pos[1]
        val ps = fx.particles
        ps.sparks(x, y, 70, dp(900f), 0xFFE4E0D0.toInt(), dp(3f), 0.7f, dp(900f))
        ps.burst(x, y, 80, dp(420f), 0xFF5CFF7A.toInt(), dp(12f), 0.7f)
        ps.smoke(x, y, 10, dp(26f), 0xFF1A2A1A.toInt(), 1.0f)
        hitBurst(e.by.spell, x, y, 0.5f)
        fx.addRing(x, y, dp(10f), dp(130f), 0xFF6CFF8A.toInt(), 0.45f, dp(5f))
        fx.addText(x, y - dp(50f), tr(R.string.duelscene_shattered), 0xFFB8FFC8.toInt(), dp(30f), 1.0f)
        screen.shake(dp(6f))
        Haptics.hitDealt()
    }

    /** Big telegraphs and releases of boss specials. */
    private fun onBossSpecial(sp: BossBrain.Special, released: Boolean) {
        val b = boss ?: return
        // Every big boss attack winds up with a rising charge sound and a roar, and lands with a burst.
        if (!released) {
            if (!sp.quiet) {
                SoundEngine.bossCharge(b.specialDuration)
                SoundEngine.vocal(Vocal.BOSS_ROAR, 0.85f, 0.85f + Random.nextFloat() * 0.3f)
                telegraphFlash = 1f
            } else SoundEngine.vocal(Vocal.BOSS_GROWL, 0.7f)
        } else if (!sp.quiet) {
            target(Side.ME, pos)
            attackFx.impact(pos[0], pos[1] - dp(40f), Element.ARCANE, b.boss.theme, 0.5f)
        }
        when (sp) {
            BossBrain.Special.BIG_STRIKE -> if (released) {
                // A huge bolt from the storm cloud.
                fx.addBolt(foeX, foeY - dp(110f), meX, meY, 0xFFE6F6FF.toInt(), 0.5f, dp(7f), dp(90f))
                fx.addBolt(foeX, foeY - dp(110f), meX + rnd(dp(80f)), meY, Spell.LIGHTNING.color, 0.4f, dp(3f), dp(70f))
                screen.flash(0xFFE6F6FF.toInt(), 0.7f)
                screen.shake(dp(14f))
                SoundEngine.play(Sfx.LIGHTNING)
                SoundEngine.play(Sfx.BIG_BOOM, 0.6f)
            } else {
                SoundEngine.play(Sfx.WHOOSH, 0.7f, 1.6f)
                Haptics.tick()
            }
            BossBrain.Special.MIRROR -> if (released) {
                fx.addRing(foeX, foeY, dp(20f), dp(220f), b.boss.theme, 0.6f, dp(6f))
                fx.particles.sparks(foeX, foeY, 80, dp(900f), 0xFFFFFFFF.toInt(), dp(2.5f), 0.6f, 0f)
                fx.addText(foeX, foeY + dp(165f), tr(R.string.duelscene_mirror_mode_don_t_cast), 0xFFE6E0FF.toInt(), dp(24f), 1.6f, vy = -10f)
                SoundEngine.play(Sfx.COMBO_MIRROR, 0.8f)
            } else SoundEngine.play(Sfx.SHIELD_HUM, 0.6f, 1.5f)
            BossBrain.Special.HEAL -> if (released) {
                fx.addText(foeX, foeY + dp(110f), tr(R.string.duelscene_the_necromancer_is_healing), 0xFF6CFF8A.toInt(), dp(20f), 1.4f, pop = false)
            } else SoundEngine.play(Sfx.COMBO_SANCTUARY, 0.5f, 0.6f)
            BossBrain.Special.BREATH -> if (released) {
                SoundEngine.play(Sfx.COMBO_FIRESTORM)
                screen.shake(dp(10f))
            } else {
                SoundEngine.play(Sfx.WHOOSH, 0.8f, 0.5f)
                if (b.enraged) {
                    screen.flash(0xFFFF2010.toInt(), 0.6f)
                    screen.shake(dp(20f))
                    Haptics.knockout()
                    fx.addText(w / 2f, h * 0.45f, tr(R.string.duelscene_dragon_s_fury), 0xFFFF3D1F.toInt(), dp(54f), 1.8f, vy = -20f)
                }
            }
            BossBrain.Special.DIVE -> if (!released) SoundEngine.play(Sfx.WHOOSH, 1f, 0.7f)
            BossBrain.Special.TAKEOFF -> if (!released) {
                fx.particles.smoke(foeX, foeGroundY, 30, dp(60f), 0xFF3A2A2A.toInt(), 1.6f)
                SoundEngine.play(Sfx.WHOOSH, 1f, 0.5f)
                screen.shake(dp(10f))
            }
            else -> bossLayer?.onSpecial(sp, released)
        }
    }

    private fun onCast(e: GameEvent.Cast) {
        val partner = e.partner
        if (partner != null) {
            dualBurst(e.side, e.spell, partner)
            castFx(e, e.spell)
            if (partner != e.spell) castFx(e, partner)
        } else {
            castFx(e, e.spell)
        }
        val named = e.named
        if (named != null) comboBurst(e.side, named, e.comboK, lower = partner != null)
    }

    /** "DUAL CAST!": two colored streams (one per hand) converge and merge with a flash. */
    private fun dualBurst(side: Side, a: Spell, b: Spell) {
        val cy = if (side == Side.ME) h * 0.42f else h * 0.3f
        val cx = w / 2f
        val ps = fx.particles
        for ((i, sp) in listOf(a, b).withIndex()) {
            val fromX = if (i == 0) w * 0.08f else w * 0.92f
            val col = if (side == Side.ME) input.colors[i] else sp.color
            repeat(60) {
                val sx = fromX + rnd(dp(30f))
                val sy = cy + dp(40f) + rnd(dp(60f))
                val life = 0.35f + Random.nextFloat() * 0.1f
                ps.spawn(PK.GLOW, sx, sy, (cx - sx) / life, (cy - sy) / life, life, dp(10f), dp(4f), col, col, 0f, 0f)
            }
            ps.burst(cx, cy, 70, dp(700f), sp.color, dp(14f), 0.8f)
        }
        ps.sparks(cx, cy, 90, dp(1400f), 0xFFFFFFFF.toInt(), dp(3f), 0.7f)
        fx.addRing(cx, cy, dp(20f), w * 0.6f, a.color, 0.7f, dp(8f))
        fx.addRing(cx, cy, dp(10f), w * 0.45f, b.color, 0.6f, dp(6f))
        fx.addText(cx, cy - dp(10f), "DUAL CAST!", 0xFFFFFFFF.toInt(), dp(52f), 1.6f, vy = -30f)
        fx.addText(cx, cy + dp(34f), tr(R.string.duelscreens_dual_casting), 0xFFFFE08A.toInt(), dp(26f), 1.6f, vy = -30f)
        screen.flash(ParticleSystem.lerpColor(a.color, b.color, 0.5f), 0.4f)
        screen.shake(dp(12f))
        SoundEngine.play(Sfx.DUAL_CAST)
        if (side == Side.ME) Haptics.dual()
    }

    /** Burst, ring and sound for one spell of a cast. */
    private fun castFx(e: GameEvent.Cast, spell: Spell) {
        target(e.side, pos)
        val lane = e.projectile?.lane ?: 0f
        val x = if (e.side == Side.FOE) foeX + lane * laneW + dp(56f) * 0.85f else pos[0]
        val y = if (e.side == Side.FOE) foeY - dp(60f) * 0.85f else pos[1]
        // Boss attacks of their own kind (bites, boulders, sand...) flash in the boss's colors.
        val own = e.side == Side.FOE && boss != null && e.projectile != null && e.projectile.kind != ShotKind.NORMAL
        val c = if (own) boss!!.boss.theme else spell.color
        fx.particles.burst(x, y, if (own) 20 else 40, dp(260f), c, dp(12f), 0.6f)
        fx.particles.sparks(x, y, 16, dp(500f), if (own) boss!!.boss.glow else spell.glow, dp(2.5f), 0.4f, 0f)
        fx.addRing(x, y, dp(10f), dp(90f), c, 0.4f, dp(4f))
        if (e.side == Side.ME && e.partner == null) Haptics.cast(spell)
        // The element's own layered charge-up and flight whoosh, under the spell's sound.
        val heavy = e.named != null || e.partner != null || spell == Spell.METEOR || spell == Spell.NOVA || (e.projectile?.power ?: 1f) > 1.3f
        attackFx.charge(x, y, spell.element, c, if (heavy) 1f else if (e.projectile != null) 0.55f else 0.3f)
        SoundEngine.castLayers(spell.element, if (heavy) 1f else if (e.projectile != null) 0.6f else 0.35f, travel = e.projectile != null)
        // The staff's own tip color flares at the hand (looks only); legendary gear adds a golden ring.
        if (!own) staffOf(e.side)?.let { st ->
            fx.particles.burst(x, y, 14, dp(150f), st.tip, dp(9f), 0.5f)
            fx.addRing(x, y, dp(6f), dp(54f), st.tip, 0.35f, dp(2.5f))
            if (engine.wizard(e.side).gear.topRarity == Rarity.LEGENDARY) {
                fx.addRing(x, y, dp(14f), dp(130f), Rarity.LEGENDARY.color, 0.55f, dp(3f))
                fx.particles.sparks(x, y, 18, dp(420f), Rarity.LEGENDARY.color, dp(2f), 0.45f, 0f)
            }
        }
        if (heavy && spell == e.spell) grunt(e.side, Vocal.EFFORT, 0.8f)
        when (spell) {
            Spell.FIREBALL -> SoundEngine.play(Sfx.FIRE_CAST)
            Spell.LIGHTNING -> { SoundEngine.play(Sfx.LIGHTNING, 0.8f); screen.flash(0xFFCFEFFF.toInt(), 0.25f) }
            Spell.ICE -> SoundEngine.play(Sfx.ICE, 0.8f)
            Spell.SHIELD -> {
                SoundEngine.play(Sfx.SHIELD_HUM)
                target(e.side, pos)
                fx.addRing(pos[0], pos[1], dp(30f), dp(150f), c, 0.6f, dp(6f))
            }
            Spell.VORTEX -> {
                SoundEngine.play(Sfx.VORTEX)
                target(e.side, pos)
                swirl(pos[0], pos[1], c, 80)
            }
            Spell.HEAL -> Unit // handled by Healed
            Spell.METEOR -> {
                SoundEngine.play(Sfx.WHOOSH, 1f, 0.6f)
                screen.shake(dp(6f))
                screen.flash(0xFFFF6A20.toInt(), 0.35f)
                fx.addText(w / 2f, h * 0.45f, tr(R.string.duelscene_meteor), 0xFFFF6A20.toInt(), dp(56f), 1.2f)
            }
            else -> spellFx.cast(e.side, spell, x, y)
        }
    }

    /** The big moment of a named combo: glowing name, a unique burst, sound and haptics. */
    private fun comboBurst(side: Side, c: Combo, k: Float, lower: Boolean = false) {
        if (c.isTriple) { legendaryBurst(side, c, k); return }
        val cy = (if (side == Side.ME) h * 0.6f else h * 0.4f) + if (lower) dp(30f) else 0f
        val cx = w / 2f
        val ps = fx.particles
        comboTitle(cx, cy, c, k, dp(if (k > 1f) 46f else 56f))
        fx.addRing(cx, cy - dp(16f), dp(20f), w * 0.55f, c.color, 0.8f, dp(8f))
        fx.addRing(cx, cy - dp(16f), dp(10f), w * 0.35f, c.glow, 0.6f, dp(4f))
        screen.shake(dp(9f))
        SoundEngine.playCombo(c)
        target(side, pos)
        val sx = pos[0]; val sy = pos[1]
        target(side.other, pos)
        val tx = pos[0]; val ty = pos[1]
        when (c) {
            Combo.STEAM -> {
                ps.smoke(cx, cy, 30, dp(70f), 0xFFB8C8D4.toInt(), 1.8f)
                ps.burst(cx, cy, 120, dp(500f), 0xFFE6F2FA.toInt(), dp(18f), 1.2f, PK.GLOW, 0, -dp(40f))
                screen.flash(0xFFE8F4FF.toInt(), 0.45f)
            }
            Combo.SHATTER -> {
                ps.sparks(cx, cy, 120, dp(1400f), 0xFFE6FCFF.toInt(), dp(3f), 0.7f, dp(700f))
                ps.burst(cx, cy, 70, dp(500f), c.color, dp(12f), 0.6f)
                repeat(5) {
                    val a = Random.nextFloat() * 6.283f
                    fx.addBolt(cx, cy, cx + cos(a) * dp(150f), cy + sin(a) * dp(110f), 0xFFE6FCFF.toInt(), 0.3f, dp(2f))
                }
            }
            Combo.FIRESTORM -> {
                ps.burst(cx, cy, 220, dp(800f), 0xFFFFE070.toInt(), dp(18f), 1.0f, PK.FIRE, 0xFFFF2A10.toInt(), -dp(120f))
                ps.sparks(cx, cy, 70, dp(1200f), 0xFFFFC040.toInt(), dp(3f), 0.8f)
                screen.flash(0xFFFF6A20.toInt(), 0.4f)
            }
            Combo.MIRROR -> {
                ring(cx, cy, 90, dp(40f), dp(700f), PK.SPARK, 0xFFFFFFFF.toInt(), c.color, dp(3f))
                ps.burst(cx, cy, 60, dp(300f), c.color, dp(14f), 0.8f)
            }
            Combo.SANCTUARY -> {
                rise(cx, cy + dp(60f), dp(140f), 140, c.color, c.glow)
                screen.flash(0xFFFFF0C0.toInt(), 0.35f)
            }
            Combo.FLAME_SHIELD -> {
                ps.burst(sx, sy, 160, dp(500f), 0xFFFFE070.toInt(), dp(18f), 0.9f, PK.FIRE, 0xFFFF3A10.toInt(), -dp(150f))
                fx.addRing(sx, sy, dp(40f), dp(220f), 0xFFFF7A1A.toInt(), 0.7f, dp(12f))
                screen.flash(0xFFFF8A30.toInt(), 0.3f)
            }
            Combo.FIRE_TORNADO -> {
                swirl(sx, sy, 0xFFFF7A1A.toInt(), 160)
                ps.burst(sx, sy, 120, dp(300f), 0xFFFFE070.toInt(), dp(16f), 0.8f, PK.FIRE, 0xFFFF2A10.toInt(), -dp(300f))
            }
            Combo.PHOENIX -> {
                ps.burst(sx, sy, 160, dp(700f), 0xFFFFF0A0.toInt(), dp(16f), 0.9f, PK.FIRE, 0xFFFF6A10.toInt(), -dp(200f))
                // Two flaming "wings" sweeping open.
                for (dir in listOf(-1f, 1f)) repeat(50) {
                    val t = it / 50f
                    ps.spawn(PK.FIRE, sx + dir * t * dp(160f), sy - dp(30f) - sin(t * 3.14f) * dp(50f), dir * dp(120f), -dp(60f),
                        0.7f, dp(16f), dp(3f), 0xFFFFE070.toInt(), 0xFFFF4A10.toInt(), 1f, 0f)
                }
            }
            Combo.STATIC_BARRIER -> {
                repeat(10) {
                    val a = Random.nextFloat() * 6.283f
                    fx.addBolt(sx, sy, sx + cos(a) * dp(170f), sy + sin(a) * dp(120f), 0xFFE6F6FF.toInt(), 0.35f, dp(2f))
                }
                screen.flash(0xFFCFEFFF.toInt(), 0.35f)
            }
            Combo.STORM_EYE -> {
                swirl(sx, sy, c.color, 120)
                fx.addRing(sx, sy, dp(10f), dp(240f), c.glow, 0.6f, dp(5f))
            }
            Combo.ADRENALINE -> {
                fx.addRing(sx, sy, dp(10f), w * 0.6f, c.color, 0.5f, dp(10f))
                fx.addRing(sx, sy, dp(10f), w * 0.45f, 0xFFFFFFFF.toInt(), 0.4f, dp(5f))
                ps.sparks(sx, sy, 120, dp(1300f), c.color, dp(3f), 0.5f, 0f)
                screen.flash(0xFFFFF080.toInt(), 0.3f)
            }
            Combo.FROST_ARMOR -> {
                ps.sparks(sx, sy, 100, dp(900f), 0xFFFFFFFF.toInt(), dp(3f), 0.7f, dp(400f))
                ring(sx, sy, 60, dp(60f), dp(300f), PK.GLOW, c.color, c.glow, dp(10f))
            }
            Combo.BLIZZARD -> {
                blizzard = Combo.BLIZZARD_TIME * k
                screen.flash(0xFFF0FAFF.toInt(), 0.45f)
            }
            Combo.FROZEN_HEART -> {
                rise(sx, sy + dp(30f), dp(100f), 120, c.color, 0xFFFFFFFF.toInt())
                ps.sparks(sx, sy, 60, dp(800f), 0xFFE0FFFF.toInt(), dp(2.5f), 0.6f, 0f)
            }
            Combo.METEOR_SHOWER -> {
                screen.flash(0xFFFF6A20.toInt(), 0.35f)
                ps.burst(cx, cy, 160, dp(700f), 0xFFFFE070.toInt(), dp(16f), 0.9f, PK.FIRE, 0xFFFF2A10.toInt())
            }
            Combo.THUNDER_STAR -> {
                repeat(6) { fx.addBolt(cx + rnd(w * 0.4f), 0f, tx + rnd(dp(60f)), ty, 0xFFE6F6FF.toInt(), 0.35f, dp(2.5f), dp(60f)) }
                screen.flash(0xFFE6F6FF.toInt(), 0.6f)
            }
            Combo.FORTRESS -> {
                ps.smoke(sx, sy, 30, dp(60f), 0xFF6A5A48.toInt(), 1.4f)
                ps.sparks(sx, sy, 80, dp(900f), 0xFFD8C49A.toInt(), dp(4f), 0.8f, dp(1200f))
                screen.shake(dp(20f))
            }
            Combo.COMET -> {
                ps.sparks(cx, cy, 120, dp(1200f), 0xFFE0FFFF.toInt(), dp(3f), 0.6f, 0f)
                screen.flash(0xFFCFF8FF.toInt(), 0.45f)
            }
            Combo.LIFE_DRAIN -> rise(sx, sy, dp(90f), 80, c.color, c.glow)
            Combo.BLACK_HOLE -> {
                // Everything is pulled in.
                repeat(140) {
                    val a = Random.nextFloat() * 6.283f
                    val r = dp(200f + Random.nextFloat() * 250f)
                    ps.spawn(PK.GLOW, cx + cos(a) * r, cy + sin(a) * r, -cos(a) * r / 0.6f, -sin(a) * r / 0.6f, 0.6f, dp(8f), dp(2f),
                        c.glow, c.color, 0f, 0f)
                }
                screen.flash(0xFF1A0A30.toInt(), 0.6f)
                screen.shake(dp(16f))
            }
            Combo.STARFALL -> {
                rise(sx, sy + dp(30f), dp(130f), 90, c.color, 0xFFFFFFFF.toInt())
                screen.flash(0xFFFFF4C0.toInt(), 0.4f)
            }
            else -> comboFx.burst(c, cx, cy, sx, sy, tx, ty)
        }
        spectacle(c, cx, cy)
        if (side == Side.ME) comboFeedback(c, cx, cy)
    }

    /**
     * The camera side of a combo, scaled by the graphics quality: signature combos get a short
     * slow motion, a heavy shake and a bloom; generated combos a lighter bloom.
     */
    private fun spectacle(c: Combo, x: Float, y: Float) {
        val big = c.isClassic || c.recipe == Combo.Recipe.SIGNATURE
        when (graphics) {
            GraphicsQuality.LOW -> if (big) screen.shake(dp(12f))
            GraphicsQuality.MEDIUM -> if (big) {
                screen.shake(dp(16f))
                screen.bloom(c.glow, 0.55f, x, y)
                if (!online && !c.isClassic) screen.slowMo(0.35f, 0.55f, 1f, x, y)
            } else screen.bloom(c.glow, 0.25f, x, y)
            GraphicsQuality.HIGH -> if (big) {
                screen.shake(dp(20f))
                screen.bloom(c.glow, 0.85f, x, y)
                if (!online && !c.isClassic) screen.slowMo(0.55f, 0.4f, 1.07f, x, y)
            } else screen.bloom(c.glow, 0.4f, x, y)
        }
    }

    /** A legendary triple: full-screen effect, slow motion and a huge title. */
    private fun legendaryBurst(side: Side, c: Combo, k: Float) {
        val cx = w / 2f
        val cy = h * 0.47f
        val ps = fx.particles
        legendary = 2.2f
        legendaryCombo = c
        fx.clearTexts()
        screen.slowMo(1.3f, 0.3f, if (graphics == GraphicsQuality.LOW) 1.05f else 1.12f, cx, cy)
        if (graphics != GraphicsQuality.LOW) screen.bloom(c.glow, if (graphics == GraphicsQuality.HIGH) 1.2f else 0.7f, cx, cy)
        screen.flash(c.color, 0.9f)
        screen.shake(dp(26f))
        SoundEngine.playCombo(c)
        SoundEngine.play(Sfx.GONG, 0.7f)
        fx.addText(cx, cy - dp(70f), tr(R.string.duelscene_legendary_combo), 0xFFFFD54A.toInt(), dp(30f), 2.4f, vy = -15f)
        comboTitle(cx, cy, c, k, dp(62f), life = 2.6f)
        for (i in 0 until 4) fx.addRing(cx, cy, dp(10f + i * 20f), w * (0.6f + i * 0.25f), if (i % 2 == 0) c.color else c.glow, 0.9f + i * 0.2f, dp(12f - i * 2f))
        ring(cx, cy, 200, dp(30f), dp(1400f), PK.SPARK, 0xFFFFFFFF.toInt(), c.color, dp(4f))
        for (sp in c.spells) ps.burst(cx, cy, 70, dp(1300f), sp.color, dp(12f), 1.1f)
        when (c) {
            Combo.ELEMENTAL_STORM -> repeat(8) {
                val a = it / 8f * 6.283f
                fx.addBolt(cx, cy, cx + cos(a) * w * 0.6f, cy + sin(a) * w * 0.6f, c.spells[it % 3].color, 0.5f, dp(3f), dp(40f))
            }
            Combo.DIVINE_PROTECTION -> rise(cx, h * 0.95f, w * 0.5f, 220, 0xFFFFF2A0.toInt(), 0xFFFFFFFF.toInt())
            Combo.APOCALYPSE -> {
                repeat(10) { fx.addBolt(Random.nextFloat() * w, 0f, Random.nextFloat() * w, h * (0.3f + Random.nextFloat() * 0.5f), 0xFFFFD0A0.toInt(), 0.5f, dp(3f), dp(80f)) }
                ps.burst(cx, cy, 400, dp(1500f), 0xFFFFE070.toInt(), dp(26f), 1.6f, PK.FIRE, 0xFFFF2010.toInt())
            }
            Combo.REBIRTH -> rise(cx, h * 0.95f, w * 0.5f, 220, 0xFFFFB040.toInt(), 0xFFFFF6D0.toInt())
            Combo.ICE_AGE -> ps.sparks(cx, cy, 300, dp(1800f), 0xFFE0FFFF.toInt(), dp(3f), 1.2f, 0f)
            Combo.PLASMA_STORM -> repeat(12) {
                fx.addBolt(cx, cy, Random.nextFloat() * w, Random.nextFloat() * h, if (it % 2 == 0) c.color else 0xFFFF7A1A.toInt(), 0.6f, dp(2.5f), dp(50f))
            }
            else -> comboFx.legendary(c, cx, cy)
        }
        if (side == Side.ME) comboFeedback(c, cx, cy + dp(40f))
    }

    /** The glowing Hebrew name of a combo. */
    private fun comboTitle(cx: Float, cy: Float, c: Combo, k: Float, size: Float, life: Float = 1.7f) {
        val title = c.hebrewName + (if (k > 1f) tr(R.string.duelscene_empowered) else "!")
        fx.addText(cx, cy, title, c.color, fx.fitSize(title, size, w * 0.92f), life, vy = -40f)
    }

    private fun comboFeedback(c: Combo, cx: Float, cy: Float) {
        Haptics.combo(c)
        onComboPerformed?.invoke(c)
        if (knownCombos.add(c)) {
            fx.addText(cx, cy + dp(44f), if (c.isTriple) tr(R.string.duelscene_a_secret_combo_was_revealed_in_the_c) else tr(R.string.duelscene_a_new_combo_was_revealed_in_the_comb),
                0xFFFFD54A.toInt(), dp(18f), 2.2f, vy = -20f, pop = false)
            onComboDiscovered?.invoke(c)
        }
    }

    /** Particles flying out of (or into) a circle. */
    private fun ring(cx: Float, cy: Float, n: Int, r0: Float, speed: Float, kind: Int, c1: Int, c2: Int, size: Float) {
        repeat(n) {
            val a = it / n.toFloat() * 6.283f
            fx.particles.spawn(kind, cx + cos(a) * r0, cy + sin(a) * r0, cos(a) * speed, sin(a) * speed,
                0.6f, size, dp(1f), c1, c2, 3f, 0f)
        }
    }

    /** Motes rising from a band. */
    private fun rise(cx: Float, cy: Float, spread: Float, n: Int, c1: Int, c2: Int) {
        repeat(n) {
            fx.particles.spawn(PK.GLOW, cx + rnd(spread), cy + rnd(dp(30f)), rnd(dp(20f)), -dp(200f + Random.nextFloat() * 300f),
                1.2f, dp(10f), dp(2f), c1, c2, 0.5f, 0f)
        }
    }

    /** Combo or status moments reported by the engine. */
    private fun onEffect(e: GameEvent.Effect) {
        target(e.side, pos)
        val x = pos[0]; val y = pos[1]
        val ps = fx.particles
        val onMe = e.side == Side.ME
        if (spellFx.effect(e)) return
        if (comboFx.effect(e)) return
        when (e.fx) {
            Fx.STUN -> {
                fx.addText(x, y + (if (onMe) -dp(120f) else dp(70f)), tr(R.string.duelscene_stunned), 0xFFFFE04A.toInt(), dp(30f), 1.2f)
                ps.sparks(x, y - dp(40f), 50, dp(700f), 0xFFFFF0A0.toInt(), dp(3f), 0.5f, 0f)
                SoundEngine.play(Sfx.LIGHTNING, 0.5f, 1.4f)
                if (onMe) Haptics.hitTaken(false)
            }
            Fx.FREEZE -> if (e.amount > 0f) {
                fx.addText(x, y + (if (onMe) -dp(120f) else dp(70f)), tr(R.string.duelscene_frozen), Spell.ICE.color, dp(32f), 1.2f)
                ps.sparks(x, y, 80, dp(800f), 0xFFE0FFFF.toInt(), dp(3f), 0.6f, dp(500f))
                SoundEngine.play(Sfx.ICE, 1f, 0.7f)
            } else {
                fx.addText(x, y + (if (onMe) -dp(120f) else dp(70f)), tr(R.string.duelscene_mana_slowed), Combo.FROST_ARMOR.color, dp(20f), 1.2f, pop = false)
            }
            Fx.BURN -> fx.addText(x, y + (if (onMe) -dp(120f) else dp(70f)), tr(R.string.duelscene_burning), 0xFFFF8A3D.toInt(), dp(24f), 1.0f, pop = false)
            Fx.POISON -> fx.addText(x, y + (if (onMe) -dp(120f) else dp(70f)), tr(R.string.duelscene_poisoned_heal_clears_the_poison), 0xFF9CFF5A.toInt(), dp(20f), 1.6f, pop = false)
            Fx.CLEANSE -> {
                rise(x, y, dp(70f), 60, 0xFFE0FFFF.toInt(), 0xFFFFFFFF.toInt())
                fx.addText(x, y - dp(90f), tr(R.string.duelscene_cleansed), 0xFFE0FFFF.toInt(), dp(24f), 1.0f, pop = false)
            }
            Fx.DRAIN_BROKEN -> {
                fx.addText(w / 2f, h * 0.5f, tr(R.string.duelscene_the_beam_was_cut_off_by_a_shield), Combo.LIFE_DRAIN.color, dp(22f), 1.2f, pop = false)
                SoundEngine.play(Sfx.BLOCK, 0.6f)
            }
            Fx.SWALLOWED -> e.p?.let { p ->
                projectilePos(p, pos)
                ps.burst(pos[0], pos[1], 30, dp(200f), Combo.BLACK_HOLE.color, dp(10f), 0.4f)
                fx.addText(pos[0], pos[1] - dp(30f), tr(R.string.duelscene_swallowed), Combo.BLACK_HOLE.glow, dp(20f), 0.8f, pop = false)
            }
            Fx.DESTROYED -> e.p?.let { p ->
                projectilePos(p, pos)
                ps.burst(pos[0], pos[1], 50, dp(300f), 0xFFFFE070.toInt(), dp(12f), 0.5f, PK.FIRE, 0xFFFF2A10.toInt())
                fx.addText(pos[0], pos[1] - dp(30f), tr(R.string.duelscene_destroyed), 0xFFFFB050.toInt(), dp(20f), 0.8f, pop = false)
                SoundEngine.play(Sfx.BOOM, 0.4f, 1.4f)
            }
            Fx.CHAIN_HIT -> {
                target(e.side.other, pos)
                fx.addBolt(pos[0], pos[1] - dp(20f), x + rnd(dp(40f)), y, Combo.STORM_EYE.glow, 0.3f, dp(3f), dp(60f))
                fx.addBolt(x - dp(70f), y - dp(40f), x + dp(70f), y + dp(10f), Spell.LIGHTNING.color, 0.25f, dp(2f), dp(30f))
                damageText(x, y, e.amount, "")
                SoundEngine.play(Sfx.LIGHTNING, 0.7f)
                hitFeedback(onMe, e.amount, Spell.LIGHTNING)
            }
            Fx.STARFALL -> {
                for (side in Side.entries) {
                    target(side, pos)
                    repeat(14) {
                        val sx = pos[0] + rnd(dp(140f))
                        ps.spawn(PK.SPARK, sx, pos[1] - dp(400f), 0f, dp(1200f), 0.33f, dp(4f), dp(2f), 0xFFFFFFFF.toInt(), Combo.STARFALL.color, 0f, 0f)
                    }
                }
                hitBurst(Spell.HEAL, x, y, 1f)
                damageText(x, y, e.amount, "")
                SoundEngine.play(Sfx.BOOM, 0.6f, 1.3f)
                hitFeedback(onMe, e.amount, Spell.HEAL)
            }
            Fx.REBIRTH -> {
                ps.burst(x, y, 260, dp(800f), 0xFFFFE070.toInt(), dp(20f), 1.2f, PK.FIRE, 0xFFFF6A10.toInt(), -dp(200f))
                fx.addText(x, y - dp(140f), tr(R.string.duelscene_rises_from_the_ashes), 0xFFFFB040.toInt(), dp(30f), 1.6f)
            }
            Fx.ICE_AGE -> iceAge = Combo.ICE_AGE_TIME
            Fx.BLIZZARD -> blizzard = max(blizzard, e.amount)
            Fx.BLACK_HOLE_BOOM -> {
                ps.burst(x, y, 300, dp(1100f), Combo.BLACK_HOLE.glow, dp(18f), 1.1f)
                fx.addRing(x, y, dp(10f), dp(400f), Combo.BLACK_HOLE.color, 0.8f, dp(14f))
                screen.flash(0xFF8A5CFF.toInt(), 0.6f)
                screen.shake(dp(24f))
                SoundEngine.play(Sfx.BIG_BOOM, 0.8f)
            }
            else -> Unit
        }
    }

    private fun onComboFailed(e: GameEvent.ComboFailed) {
        val msg = when (e.reason) {
            ComboFail.NO_MANA -> tr(R.string.duelscene_not_enough_mana_for_the_combo)
            ComboFail.COOLDOWN -> tr(R.string.duelscene_x_is_still_recharging, e.combo.hebrewName)
            ComboFail.REPEAT -> tr(R.string.duelscene_you_can_t_use_x_twice_in_a_row, e.combo.hebrewName)
        }
        fx.addText(w / 2f, h * 0.6f, msg, ParticleSystem.lerpColor(e.combo.color, 0xFFFFFFFF.toInt(), 0.3f), dp(19f), 1.3f, vy = -25f, pop = false)
    }

    private fun onTick(e: GameEvent.Tick) {
        numbers.add(e.side, e.kind, e.heal, e.amount)
        if (!e.heal && e.side == Side.ME && e.amount >= 0.5f) { screen.shake(dp(3f)); Haptics.hitDealt() }
    }

    /**
     * Small numbers over time (heal and damage ticks, trickle heals) are summed per side and kind
     * and shown as one number about every 0.6 s. A number is only ever shown when it rounds to 1 or more.
     */
    internal inner class NumberMerger {
        private val n = TickKind.entries.size * 2
        private val acc = Array(2) { FloatArray(n) }
        private val age = Array(2) { FloatArray(n) }

        fun add(side: Side, kind: TickKind, heal: Boolean, amount: Float) {
            if (amount <= 0f) return
            val i = kind.ordinal * 2 + if (heal) 1 else 0
            acc[side.ordinal][i] += amount
        }

        fun update(dt: Float) {
            for (s in 0 until 2) for (i in 0 until n) {
                if (acc[s][i] <= 0f) continue
                age[s][i] += dt
                if (age[s][i] < 0.6f) continue
                val value = acc[s][i].roundToInt()
                if (value >= 1) {
                    show(Side.entries[s], TickKind.entries[i / 2], i % 2 == 1, value)
                    acc[s][i] = 0f; age[s][i] = 0f
                } else if (age[s][i] > 4f) {
                    acc[s][i] = 0f; age[s][i] = 0f // a crumb that never adds up to 1
                }
            }
        }

        fun clear() { for (a in acc) a.fill(0f); for (a in age) a.fill(0f) }

        private fun show(side: Side, kind: TickKind, heal: Boolean, value: Int) {
            target(side, pos)
            val ox = rnd(dp(50f))
            if (heal) {
                val c = when (kind) {
                    TickKind.DRAIN -> Combo.LIFE_DRAIN.color
                    TickKind.DIVINE -> Combo.DIVINE_PROTECTION.color
                    TickKind.BOSS -> Spell.HEAL.color
                    else -> Combo.SANCTUARY.color
                }
                fx.addText(pos[0] + dp(50f) + ox, pos[1] - dp(40f), "+$value", c, dp(20f + min(10, value) * 0.8f), 0.9f, pop = false)
            } else {
                val c = when (kind) {
                    TickKind.PLASMA -> Combo.PLASMA_STORM.color
                    TickKind.POISON, TickKind.VENOM -> 0xFF9CFF5A.toInt()
                    TickKind.DRAIN -> Combo.LIFE_DRAIN.color
                    else -> 0xFFFF8A3D.toInt()
                }
                fx.addText(pos[0] + ox, pos[1] - dp(50f), "-$value", c, dp(22f), 0.9f, pop = false)
            }
        }
    }

    internal val numbers = NumberMerger()

    /** Glass breaking: shards with gravity, crack lines and a cold flash. */
    private fun shatterBurst(x: Float, y: Float) {
        val ps = fx.particles
        repeat(110) {
            val a = Random.nextFloat() * 6.283f
            val sp = dp(300f + Random.nextFloat() * 1100f)
            ps.spawn(PK.SPARK, x, y, cos(a) * sp, sin(a) * sp - dp(200f), 0.5f + Random.nextFloat() * 0.6f,
                dp(2f + Random.nextFloat() * 3f), dp(1f), 0xFFFFFFFF.toInt(), Combo.SHATTER.color, 1.5f, dp(1600f))
        }
        ps.burst(x, y, 60, dp(260f), Combo.SHATTER.glow, dp(16f), 0.5f)
        repeat(7) {
            val a = Random.nextFloat() * 6.283f
            val r = dp(60f + Random.nextFloat() * 90f)
            fx.addBolt(x, y, x + cos(a) * r, y + sin(a) * r, 0xFFFFFFFF.toInt(), 0.45f, dp(1.6f), dp(18f))
        }
        fx.addRing(x, y, dp(10f), dp(200f), Combo.SHATTER.color, 0.5f, dp(6f))
        fx.addText(x, y - dp(100f), tr(R.string.duelscene_shatter), Combo.SHATTER.color, dp(40f), 1.2f)
        screen.flash(0xFFDFFBFF.toInt(), 0.55f)
        screen.shake(dp(14f))
        SoundEngine.play(Sfx.COMBO_SHATTER)
    }

    private fun onHealed(e: GameEvent.Healed) {
        target(e.side, pos)
        val x = pos[0]; val y = pos[1]
        if (e.amount < 3f) {
            // A trickle (a boss regenerating bit by bit): a few motes, and the number is summed up.
            repeat(3) {
                fx.particles.spawn(PK.GLOW, x + rnd(dp(50f)), y + rnd(dp(20f)), 0f, -dp(80f), 0.8f, dp(8f), dp(2f), Spell.HEAL.color, Spell.HEAL.color, 0.5f, 0f)
            }
            numbers.add(e.side, TickKind.BOSS, true, e.amount)
            return
        }
        repeat(70) {
            val a = Random.nextFloat() * 6.283f
            val r = dp(30f + Random.nextFloat() * 60f)
            fx.particles.spawn(PK.GLOW, x + cos(a) * r, y + sin(a) * r * 0.5f, 0f, -dp(60f + Random.nextFloat() * 140f),
                0.9f + Random.nextFloat() * 0.6f, dp(8f + Random.nextFloat() * 8f), dp(2f), Spell.HEAL.color, Spell.HEAL.color, 0.5f, 0f)
        }
        fx.addRing(x, y, dp(20f), dp(120f), Spell.HEAL.color, 0.6f, dp(5f))
        fx.addText(x + dp(40f), y - dp(30f), "+${e.amount.roundToInt()}", Spell.HEAL.color, dp(30f), 1.2f)
        SoundEngine.play(Sfx.HEAL)
    }

    private fun onRejected(e: GameEvent.Rejected) {
        val msg = when (e.reason) {
            CastFail.NO_MANA -> tr(R.string.duelscene_not_enough_mana)
            CastFail.STUNNED -> tr(R.string.duelscene_you_re_stunned_you_can_t_cast)
            CastFail.COOLDOWN -> tr(R.string.duelscene_x_is_still_recharging, e.spell.hebrewName)
            CastFail.LOCKED -> tr(R.string.duelscene_x_unlocks_at_level_x, e.spell.hebrewName, e.spell.unlockLevel)
            CastFail.SEALED -> tr(R.string.duelscene_x_is_frozen_x_more_seconds, e.spell.hebrewName, engine.me.sealed.toInt() + 1)
            CastFail.NOT_FULL -> tr(R.string.duelscene_nova_needs_full_mana)
            CastFail.NOT_NOW, CastFail.DUAL_COOLDOWN, CastFail.DUAL_METEOR -> return
        }
        fx.addText(w / 2f, h * 0.68f, msg, 0xFFB8C4FF.toInt(), dp(22f), 1.2f, vy = -30f, pop = false)
        attackFx.poof(meX, meY - dp(30f), engine.me.glow)
        SoundEngine.play(Sfx.FIZZLE, 0.7f)
        Haptics.fizzle()
    }

    private fun onImpact(e: GameEvent.Impact) {
        target(e.target, pos)
        if (e.target == Side.FOE) pos[0] = foeX + e.p.lane * laneW
        val x = pos[0]; val y = pos[1]
        val spell = e.p.spell
        val onMe = e.target == Side.ME
        arenaBg.onImpact(x, y, spell.color, if (e.outcome == Outcome.MISS) 0.5f else if (e.p.combo != null) 1.6f else 1f)
        if (arena == Arena.CAVE && e.outcome != Outcome.MISS) SoundEngine.play(Sfx.CRYSTAL, 0.35f, 0.8f + Random.nextFloat() * 0.5f)
        when (e.outcome) {
            Outcome.MISS -> {
                fx.particles.burst(x, y - dp(80f), 30, dp(300f), spell.color, dp(9f), 0.5f)
                attackFx.poof(x, y - dp(80f), spell.color)
                val b = boss
                val msg = when {
                    survival != null -> null // the Survival layer says why
                    b == null || b.boss == Boss.DRAGON -> tr(R.string.duelscene_miss_only_lightning_hits_in_the_air)
                    b.visuals.vanish > 0.4f -> tr(R.string.duelscene_went_through_the_smoke)
                    e.p.lane != 0f || b.figures.isNotEmpty() -> null // the copy's own shatter shows it
                    else -> tr(R.string.duelscene_miss)
                }
                if (msg != null) fx.addText(x, y + dp(150f), msg, 0xFFFFC26A.toInt(), dp(22f), 1.4f, vy = -20f, pop = false)
                SoundEngine.play(Sfx.FIZZLE, 0.8f)
            }
            Outcome.REFLECT -> {
                attackFx.shieldHit(x, y, Spell.VORTEX.color, fromAbove = onMe, reflect = true)
                swirl(x, y, Spell.VORTEX.color, 120)
                fx.addRing(x, y, dp(20f), dp(140f), Spell.VORTEX.color, 0.5f, dp(6f))
                fx.addText(x, y - dp(70f), tr(R.string.duelscene_reflected), Spell.VORTEX.glow, dp(34f), 1.1f)
                SoundEngine.play(Sfx.REFLECT)
                screen.shake(dp(6f))
                if (!onMe) ai?.say(AiLines.Moment.BLOCKED)
            }
            Outcome.BLOCK, Outcome.PIERCE -> {
                val sc = Spell.SHIELD.color
                attackFx.shieldHit(x, y, pal(e.target).color(Spell.SHIELD), fromAbove = onMe, reflect = false)
                fx.addRing(x, y, dp(40f), dp(170f), sc, 0.45f, dp(7f))
                fx.particles.sparks(x, y - dp(20f), 60, dp(900f), Spell.SHIELD.glow, dp(3f), 0.5f)
                fx.particles.burst(x, y, 50, dp(300f), sc, dp(10f), 0.5f)
                SoundEngine.play(Sfx.BLOCK)
                if (onMe) Haptics.block()
                screen.shake(dp(5f))
                if (e.outcome == Outcome.BLOCK) {
                    fx.addText(x, y - dp(70f), tr(R.string.duelscene_blocked), Spell.SHIELD.glow, dp(32f), 1.0f)
                    if (!onMe) ai?.say(AiLines.Moment.BLOCKED)
                } else {
                    hitBurst(spell, x, y, 0.5f)
                    landHit(e, x, y, tr(R.string.duelscene_pierces))
                }
            }
            Outcome.HIT -> {
                if (e.p.kind == ShotKind.BREATH || e.p.kind == ShotKind.DIVE) {
                    hitBurst(Spell.METEOR, x, y, 0.5f)
                } else if (e.p.kind == ShotKind.BIG_STRIKE) {
                    hitBurst(Spell.LIGHTNING, x, y, 2f)
                    screen.shake(dp(24f))
                }
                if (e.shatter) shatterBurst(x, y)
                if (comboImpact(e, x, y)) {
                    landHit(e, x, y, "")
                    return
                }
                hitBurst(spell, x, y, if (e.p.dual) 1.6f else if (e.p.power > 1f) 1.3f else 1f)
                e.p.partner?.let { if (it != spell) hitBurst(it, x, y, 1.2f) }
                if (e.p.dual) {
                    fx.addRing(x, y, dp(30f), dp(260f), (e.p.partner ?: spell).color, 0.6f, dp(10f))
                    screen.shake(dp(14f))
                }
                landHit(e, x, y, "")
            }
            Outcome.WALL, Outcome.DODGE, Outcome.DECOY, Outcome.CAUGHT -> {
                spellFx.outcome(e, x, y)
                if (e.damage > 0f) {
                    landHit(e, x, y, "")
                } else if (onMe && e.outcome != Outcome.DODGE) Haptics.block()
            }
        }
    }

    /** Impacts of combo projectiles. Returns true if fully handled. */
    private fun comboImpact(e: GameEvent.Impact, x: Float, y: Float): Boolean {
        val p = e.p
        val ps = fx.particles
        comboFx.impact(p, x, y)
        if (p.kind == ShotKind.FUTURE) return true
        when (p.combo) {
            Combo.THUNDER_STAR -> repeat(8) {
                val a = Random.nextFloat() * 6.283f
                fx.addBolt(x, y, x + cos(a) * dp(200f), y + sin(a) * dp(140f), 0xFFE6F6FF.toInt(), 0.4f, dp(3f))
            }
            Combo.COMET -> ps.sparks(x, y, 120, dp(1000f), 0xFFE0FFFF.toInt(), dp(3.5f), 0.8f, dp(600f))
            else -> Unit
        }
        when (p.kind) {
            ShotKind.SHOWER -> {
                ps.burst(x + rnd(dp(60f)), y, 120, dp(600f), 0xFFFFE070.toInt(), dp(18f), 0.9f, PK.FIRE, 0xFFFF2010.toInt(), -dp(60f))
                ps.smoke(x, y, 8, dp(40f), 0xFF2A1A1A.toInt(), 1.2f)
                fx.addRing(x, y, dp(20f), dp(180f), 0xFFFF7A1A.toInt(), 0.5f, dp(8f))
                screen.shake(dp(12f))
                SoundEngine.play(Sfx.BOOM, 0.9f, 0.8f)
                return true
            }
            ShotKind.TORNADO -> {
                swirl(x, y, 0xFFFF7A1A.toInt(), 120)
                ps.burst(x, y, 140, dp(500f), 0xFFFFE070.toInt(), dp(16f), 0.9f, PK.FIRE, 0xFFFF2A10.toInt(), -dp(200f))
                SoundEngine.play(Sfx.BOOM)
                return true
            }
            ShotKind.PHOENIX -> {
                ps.burst(x, y, 200, dp(700f), 0xFFFFF0A0.toInt(), dp(18f), 1.0f, PK.FIRE, 0xFFFF6A10.toInt(), -dp(150f))
                ps.sparks(x, y, 60, dp(1100f), 0xFFFFC040.toInt(), dp(3f), 0.7f)
                fx.addRing(x, y, dp(20f), dp(220f), Combo.PHOENIX.color, 0.6f, dp(8f))
                SoundEngine.play(Sfx.BOOM)
                return true
            }
            ShotKind.BLACK_HOLE -> return true // the boom is its own effect
            ShotKind.LEGENDARY -> {
                val c = p.combo ?: Combo.APOCALYPSE
                for (sp in c.spells) hitBurst(sp, x, y, 1.2f)
                fx.addRing(x, y, dp(20f), w * 0.8f, c.color, 1f, dp(16f))
                screen.flash(c.color, 0.8f)
                screen.shake(dp(40f))
                return true
            }
            else -> return false
        }
    }

    /** Everything a landed hit does: the layered explosion, the damage number and the feedback. */
    private fun landHit(e: GameEvent.Impact, x: Float, y: Float, prefix: String) {
        val p = e.p
        val own = p.from == Side.FOE && boss != null && p.kind != ShotKind.NORMAL
        val color = when {
            own -> boss!!.boss.theme
            p.combo != null -> p.combo!!.color
            else -> pal(p.from).color(p.spell)
        }
        val st = strength(e.damage)
        attackFx.impact(x, y, p.spell.element, color, if (p.combo != null) max(st, 0.6f) else st)
        p.partner?.let { if (it.element != p.spell.element) attackFx.impact(x, y, it.element, it.color, st * 0.6f) }
        damageText(x, y, e.damage, prefix)
        hitFeedback(e.target == Side.ME, e.damage, p.spell)
    }

    /** A damage number that jumps out of the hit and bounces; big hits are bigger and golden. */
    private fun damageText(x: Float, y: Float, dmg: Float, prefix: String) {
        // Never a "-0": a hit under half a point shows no number.
        if (dmg.roundToInt() < 1) return
        val st = strength(dmg)
        val ox = (Random.nextFloat() - 0.5f) * dp(60f)
        val color = if (st >= 0.7f) 0xFFFFB03A.toInt() else 0xFFFF4A5A.toInt()
        fx.addBounceText(x + ox, y - dp(60f), "$prefix-${dmg.roundToInt()}", color, dp(30f + 26f * st), st)
    }

    /** How hard a hit is for sound, shake and haptics: 0 (a scratch) to 1 (a huge hit). */
    private fun strength(dmg: Float) = ((dmg - 4f) / 32f).coerceIn(0.1f, 1f)

    private fun hitFeedback(onMe: Boolean, dmg: Float, spell: Spell) {
        val st = strength(dmg)
        SoundEngine.impact(spell.element, st)
        if (st > 0.55f) grunt(if (onMe) Side.ME else Side.FOE, Vocal.PAIN, 0.6f + 0.4f * st)
        // Strong hits freeze the action for 50-80 ms so they land with weight.
        if (st >= 0.6f) screen.hitStop(0.05f + 0.03f * ((st - 0.6f) / 0.4f))
        if (onMe) {
            screen.shake(dp(5f + 34f * st))
            screen.flash(0xFFFF1A30.toInt(), (0.4f + 0.4f * st).coerceAtMost(0.8f))
            Haptics.hitTaken(st)
            SoundEngine.play(Sfx.HIT)
            ai?.say(AiLines.Moment.HIT_YOU)
        } else {
            screen.shake(dp(3f + 16f * st))
            Haptics.hitDealt(st)
            ai?.say(AiLines.Moment.GOT_HIT)
        }
        if (spell == Spell.ICE) {
            fx.addText(if (onMe) meX else foeX, (if (onMe) meY else foeY) + dp(40f), tr(R.string.duelscene_mana_frozen), Spell.ICE.color, dp(20f), 1.3f, pop = false)
        }
    }

    /** Big explosion, specific to each spell. [k] scales the amount. */
    private fun hitBurst(spell: Spell, x: Float, y: Float, k: Float) {
        val ps = fx.particles
        SpellColors.current?.looks?.get(spell)?.let { customBurst(spell, it, x, y, k); return }
        when (spell) {
            Spell.FIREBALL -> {
                ps.burst(x, y, (160 * k).toInt(), dp(520f), 0xFFFFE070.toInt(), dp(16f), 0.9f, PK.FIRE, 0xFFFF2A10.toInt(), -dp(80f))
                ps.sparks(x, y, (50 * k).toInt(), dp(1100f), 0xFFFFC040.toInt(), dp(3f), 0.7f)
                ps.smoke(x, y, (14 * k).toInt(), dp(36f))
                fx.addRing(x, y, dp(20f), dp(180f), 0xFFFF7A1A.toInt(), 0.5f, dp(8f))
                SoundEngine.play(Sfx.BOOM)
            }
            Spell.LIGHTNING -> {
                repeat(6) {
                    val a = Random.nextFloat() * 6.283f
                    val r = dp(80f + Random.nextFloat() * 90f)
                    fx.addBolt(x, y, x + cos(a) * r, y + sin(a) * r, Spell.LIGHTNING.color, 0.25f, dp(2.5f))
                }
                ps.sparks(x, y, (90 * k).toInt(), dp(1300f), 0xFFE6F6FF.toInt(), dp(2.5f), 0.5f)
                ps.burst(x, y, (60 * k).toInt(), dp(400f), Spell.LIGHTNING.color, dp(12f), 0.5f)
                fx.addRing(x, y, dp(10f), dp(150f), 0xFFE6F6FF.toInt(), 0.35f, dp(5f))
                screen.flash(0xFFE6F6FF.toInt(), 0.45f)
                SoundEngine.play(Sfx.LIGHTNING)
            }
            Spell.ICE -> {
                ps.sparks(x, y, (80 * k).toInt(), dp(900f), 0xFFDFFBFF.toInt(), dp(3.5f), 0.7f, dp(900f))
                ps.burst(x, y, (90 * k).toInt(), dp(350f), Spell.ICE.color, dp(11f), 0.9f)
                ps.burst(x, y, 30, dp(120f), 0xFFFFFFFF.toInt(), dp(20f), 0.5f)
                fx.addRing(x, y, dp(20f), dp(140f), Spell.ICE.color, 0.5f, dp(6f))
                SoundEngine.play(Sfx.ICE)
            }
            Spell.METEOR -> {
                ps.burst(x, y, (420 * k).toInt(), dp(1100f), 0xFFFFE070.toInt(), dp(26f), 1.4f, PK.FIRE, 0xFFFF2010.toInt(), -dp(60f))
                ps.sparks(x, y, (140 * k).toInt(), dp(1800f), 0xFFFFC040.toInt(), dp(4f), 1.0f)
                ps.smoke(x, y, (40 * k).toInt(), dp(70f), 0xFF2A1A1A.toInt(), 2.2f)
                fx.addRing(x, y, dp(30f), dp(320f), 0xFFFF7A1A.toInt(), 0.7f, dp(14f))
                fx.addRing(x, y, dp(10f), dp(500f), 0xFFFFD27A.toInt(), 1.0f, dp(8f))
                fx.addRing(x, y, dp(5f), dp(220f), 0xFFFFFFFF.toInt(), 0.4f, dp(10f))
                screen.shake(dp(45f))
                screen.flash(0xFFFFB060.toInt(), 0.8f)
                SoundEngine.play(Sfx.BIG_BOOM)
            }
            else -> if (!spellFx.hitBurst(spell, x, y, k)) {
                ps.burst(x, y, (80 * k).toInt(), dp(400f), spell.color, dp(12f), 0.7f)
                SoundEngine.play(Sfx.HIT)
            }
        }
    }

    private fun swirl(x: Float, y: Float, color: Int, n: Int) {
        repeat(n) {
            val a = Random.nextFloat() * 6.283f
            val r = dp(40f + Random.nextFloat() * 90f)
            val px = x + cos(a) * r
            val py = y + sin(a) * r * 0.6f
            // Tangential + inward velocity.
            val vx = -sin(a) * dp(380f) - cos(a) * dp(120f)
            val vy = cos(a) * dp(380f) * 0.6f - sin(a) * dp(70f)
            fx.particles.spawn(PK.GLOW, px, py, vx, vy, 0.6f + Random.nextFloat() * 0.4f, dp(9f), dp(2f), color, color, 1.5f, 0f)
        }
    }

    private fun onKnockout(e: GameEvent.Knockout) {
        target(e.loser, pos)
        screen.slowMo(1.8f, 0.25f, 1.35f, pos[0], pos[1])
        screen.flash(0xFFFFFFFF.toInt(), 1f)
        screen.shake(dp(30f))
        Haptics.knockout()
        SoundEngine.play(Sfx.BIG_BOOM)
        val ps = fx.particles
        val c = engine.wizard(e.loser.other).glow
        ps.burst(pos[0], pos[1], 400, dp(1300f), c, dp(18f), 1.6f)
        ps.sparks(pos[0], pos[1], 150, dp(2000f), 0xFFFFFFFF.toInt(), dp(3f), 1.2f)
        fx.addRing(pos[0], pos[1], dp(20f), dp(600f), c, 1.2f, dp(12f))
        fx.addText(w / 2f, h * 0.5f, tr(R.string.duelscene_knockout), 0xFFFFD54A.toInt(), dp(70f), 2.2f, vy = -15f)
        if (e.loser == Side.FOE) {
            ai?.say(AiLines.Moment.LOSE, force = true)
            SoundEngine.play(Sfx.VICTORY)
            SoundEngine.vocal(Vocal.CHEER, 0.8f)
            if (boss != null) SoundEngine.vocal(Vocal.BOSS_ROAR, 0.9f, 0.7f)
            if (boss != null) fireworks = if (boss.boss.isFinal) 600f else 3.5f
            bossLayer?.onBossDefeated()
        } else {
            ai?.say(AiLines.Moment.WIN, force = true)
            SoundEngine.play(Sfx.DEFEAT)
            if (boss != null) SoundEngine.vocal(Vocal.BOSS_LAUGH, 0.9f)
        }
    }

    private fun updateBoss(dt: Float) {
        val b = boss ?: return
        pose.charge = b.charge
        pose.charging = b.special != null
        pose.mirrored = b.mirrored > 0f
        pose.ritual = b.special == BossBrain.Special.HEAL
        pose.breath = b.special == BossBrain.Special.BREATH
        pose.enraged = b.enraged
        pose.altitude = b.altitude
        val warning = b.warning
        if (warning != null && warning != lastWarning) {
            SoundEngine.play(Sfx.TICK)
            Haptics.tick()
        }
        lastWarning = warning
        if (b.enraged && engine.phase.value == Phase.FIGHT) {
            // The arena trembles and embers fly.
            screen.shake(dp(2.5f))
            if (Random.nextFloat() < dt * 30f) {
                fx.particles.spawn(PK.FIRE, Random.nextFloat() * w, h + dp(10f), rnd(dp(40f)), -dp(200f + Random.nextFloat() * 200f),
                    2f, dp(8f), dp(2f), 0xFFFFB040.toInt(), 0xFFFF2010.toInt(), 0f, 0f)
            }
        }
        if (b.flying && Random.nextFloat() < dt * 6f) {
            fx.particles.smoke(foeX + rnd(dp(120f)), foeY + dp(60f), 1, dp(20f), 0xFF2A1A1A.toInt(), 0.8f)
        }
        if (fireworks > 0f) {
            fireworks -= dt
            fireworkTimer -= dt
            if (fireworkTimer <= 0f) {
                fireworkTimer = 0.18f + Random.nextFloat() * 0.25f
                val fx0 = w * (0.12f + Random.nextFloat() * 0.76f)
                val fy0 = h * (0.12f + Random.nextFloat() * 0.45f)
                val cols = intArrayOf(0xFFFFD54A.toInt(), 0xFFFF5A1F.toInt(), 0xFF8FD8FF.toInt(), 0xFF5CFF9A.toInt(), 0xFFE2C6FF.toInt(), 0xFFFF6AD5.toInt())
                val c = cols[Random.nextInt(cols.size)]
                repeat(80) {
                    val a = it / 80f * 6.283f
                    val sp = dp(380f + Random.nextFloat() * 120f)
                    fx.particles.spawn(PK.SPARK, fx0, fy0, cos(a) * sp, sin(a) * sp, 1.1f, dp(3f), dp(1f), 0xFFFFFFFF.toInt(), c, 2.2f, dp(260f))
                }
                fx.particles.burst(fx0, fy0, 40, dp(160f), c, dp(12f), 0.8f)
                fx.addRing(fx0, fy0, dp(6f), dp(110f), c, 0.5f, dp(3f))
                SoundEngine.play(Sfx.BOOM, 0.35f, 1.3f + Random.nextFloat() * 0.4f)
            }
        }
    }

    private fun emitProjectileTrails(dt: Float) {
        val ps = fx.particles
        for (p in engine.projectiles) {
            if ((bossLayer?.shotAlpha(p) ?: 1f) < 0.5f) continue
            if (p.from == Side.FOE && p.concealed) continue
            SpellColors.current = pal(p.from)
            projectilePos(p, pos)
            val x = pos[0]; val y = pos[1]
            attackFx.travelMotes(x, y, pal(p.from).color(p.spell), p.spell.element, dt)
            staffOf(p.from)?.let { staffTrail(it, engine.wizard(p.from).gear.topRarity == Rarity.LEGENDARY, x, y, dt) }
            val n = max(1, (dt * 240f).toInt())
            val k = if (p.dual) 1.5f else 1f
            if (p.combo?.isClassic == false && comboFx.trail(p, x, y, n)) continue
            when (p.kind) {
                ShotKind.SKULL -> {
                    if (Random.nextFloat() < 0.6f) ps.spawn(PK.GLOW, x + rnd(dp(10f)), y + rnd(dp(10f)), rnd(dp(30f)), -dp(40f), 0.6f, dp(12f), dp(2f),
                        0xFF5CFF7A.toInt(), 0xFF1A6A2A.toInt(), 1f, 0f)
                    continue
                }
                ShotKind.BREATH, ShotKind.DIVE -> { emitTrail(Spell.METEOR, x, y, n, 1f); continue }
                ShotKind.DAGGER, ShotKind.BAT, ShotKind.SHADOW, ShotKind.BOULDER, ShotKind.AVALANCHE, ShotKind.FANG, ShotKind.FROST_ORB,
                ShotKind.TENTACLE, ShotKind.SAND, ShotKind.STINGER, ShotKind.SUNBEAM -> {
                    if (bossLayer != null) bossLayer.emitTrail(p, x, y, n) else survivalLayer?.emitTrail(p, x, y, n)
                    continue
                }
                ShotKind.TORNADO -> {
                    repeat(n) {
                        val a = time * 9f + Random.nextFloat() * 6.283f
                        val hgt = Random.nextFloat()
                        val r = dp(14f + 46f * hgt)
                        ps.spawn(PK.FIRE, x + cos(a) * r, y - hgt * dp(110f) + dp(30f), -sin(a) * dp(160f), -dp(40f), 0.35f, dp(14f), dp(3f),
                            0xFFFFE070.toInt(), 0xFFFF3A10.toInt(), 1f, 0f)
                    }
                    continue
                }
                ShotKind.PHOENIX -> {
                    repeat(n) {
                        ps.spawn(PK.FIRE, x + rnd(dp(30f)), y + rnd(dp(12f)), rnd(dp(60f)), dp(40f), 0.5f, dp(14f), dp(3f),
                            0xFFFFF0A0.toInt(), 0xFFFF5A10.toInt(), 1.5f, 0f)
                    }
                    continue
                }
                ShotKind.SHOWER -> {
                    repeat(n) {
                        ps.spawn(PK.FIRE, x + rnd(dp(12f)), y + rnd(dp(12f)), rnd(dp(50f)), -dp(80f), 0.45f, dp(16f), dp(3f),
                            0xFFFFE070.toInt(), 0xFFFF2010.toInt(), 1.2f, 0f)
                    }
                    continue
                }
                ShotKind.BLACK_HOLE -> {
                    repeat(max(1, n / 2)) {
                        val a = Random.nextFloat() * 6.283f
                        val r = dp(70f + Random.nextFloat() * 60f)
                        ps.spawn(PK.GLOW, x + cos(a) * r, y + sin(a) * r, -cos(a) * r * 2.5f - sin(a) * dp(200f), -sin(a) * r * 2.5f + cos(a) * dp(200f),
                            0.35f, dp(6f), dp(1f), Combo.BLACK_HOLE.glow, Combo.BLACK_HOLE.color, 0f, 0f)
                    }
                    continue
                }
                ShotKind.LEGENDARY -> {
                    val c = p.combo ?: Combo.APOCALYPSE
                    for (sp in c.spells) emitTrail(sp, x, y, n, 1.3f)
                    ps.spawn(PK.GLOW, x + rnd(dp(30f)), y + rnd(dp(30f)), rnd(dp(100f)), rnd(dp(100f)), 0.5f, dp(16f), dp(2f), c.color, c.glow, 1f, 0f)
                    continue
                }
                else -> Unit
            }
            if (p.combo == Combo.THUNDER_STAR && Random.nextFloat() < 0.5f) ps.sparks(x, y, 3, dp(700f), 0xFFE6F6FF.toInt(), dp(2f), 0.3f, 0f)
            if (p.combo == Combo.COMET) {
                repeat(n) {
                    ps.spawn(PK.GLOW, x + rnd(dp(24f)), y + rnd(dp(24f)), rnd(dp(60f)), -dp(80f), 0.6f, dp(18f), dp(3f),
                        0xFFFFFFFF.toInt(), Spell.ICE.color, 1.2f, 0f)
                }
                continue
            }
            emitTrail(p.spell, x, y, n, k)
            p.partner?.let { if (it != p.spell) emitTrail(it, x, y, n, k) }
            if (p.reflected && Random.nextFloat() < 0.5f) {
                ps.spawn(PK.GLOW, x + rnd(dp(14f)), y + rnd(dp(14f)), rnd(dp(80f)), rnd(dp(80f)), 0.4f, dp(8f), dp(1f),
                    Spell.VORTEX.color, Spell.VORTEX.color, 1f, 0f)
            }
            if (p.dual && Random.nextFloat() < 0.8f) {
                // Two-colored sparks spiralling around a merged dual projectile.
                val a = time * 14f
                val c2 = p.partner ?: p.spell
                ps.spawn(PK.GLOW, x + cos(a) * dp(26f), y + sin(a) * dp(26f), 0f, 0f, 0.35f, dp(8f), dp(2f), p.spell.glow, p.spell.glow, 0f, 0f)
                ps.spawn(PK.GLOW, x - cos(a) * dp(26f), y - sin(a) * dp(26f), 0f, 0f, 0.35f, dp(8f), dp(2f), c2.color, c2.color, 0f, 0f)
            }
        }
    }

    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tintMatrix = android.graphics.ColorMatrix()
    private var tintColor = 0
    private var tintCached: android.graphics.ColorMatrixColorFilter? = null

    /** Maps brightness onto [c], keeping the white-hot highlights. */
    private fun tintFilter(c: Int): android.graphics.ColorMatrixColorFilter {
        val cached = tintCached
        if (cached != null && c == tintColor) return cached
        val r = ((c shr 16) and 0xFF) / 255f * 1.35f + 0.12f
        val g = ((c shr 8) and 0xFF) / 255f * 1.35f + 0.12f
        val b = (c and 0xFF) / 255f * 1.35f + 0.12f
        tintMatrix.set(floatArrayOf(
            0.299f * r, 0.587f * r, 0.114f * r, 0f, 0f,
            0.299f * g, 0.587f * g, 0.114f * g, 0f, 0f,
            0.299f * b, 0.587f * b, 0.114f * b, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ))
        return android.graphics.ColorMatrixColorFilter(tintMatrix).also { tintCached = it; tintColor = c }
    }

    /** The extra shine of a special look around a flying shot. */
    private fun lookAura(canvas: Canvas, p: Projectile, look: SpellLook) {
        projectilePos(p, pos)
        val x = pos[0]; val y = pos[1]
        when (look.effect) {
            ColorEffect.NONE -> WizardArt.glowSprite(canvas, x, y, dp(44f), p.spell.glow, 0.35f)
            ColorEffect.RAINBOW -> for (i in 0 until 6) {
                val a = time * 6f + i * 1.047f
                WizardArt.glowSprite(canvas, x + cos(a) * dp(22f), y + sin(a) * dp(22f), dp(14f), SpellColors.hsv(i * 60f + time * 200f, 0.85f, 1f), 0.8f)
            }
            ColorEffect.SHADOW -> {
                WizardArt.glowSprite(canvas, x, y, dp(60f), 0xFF0A0014.toInt(), 0.9f)
                WizardArt.glowSprite(canvas, x, y, dp(30f), 0xFFB070FF.toInt(), 0.45f + 0.2f * sin(time * 9f))
            }
            ColorEffect.GOLDEN -> {
                WizardArt.glowSprite(canvas, x, y, dp(54f), 0xFFFFC23A.toInt(), 0.5f)
                for (i in 0 until 4) {
                    val a = time * 4f + i * 1.571f
                    WizardArt.glowSprite(canvas, x + cos(a) * dp(26f), y + sin(a) * dp(26f), dp(7f), 0xFFFFF4C8.toInt(), 0.9f)
                }
            }
            ColorEffect.STARDUST -> {
                WizardArt.glowSprite(canvas, x, y, dp(46f), 0xFF6A8CFF.toInt(), 0.4f)
                for (i in 0 until 5) {
                    val a = -time * 3f + i * 1.2566f
                    val tw = 0.5f + 0.5f * sin(time * 13f + i * 2f)
                    WizardArt.glowSprite(canvas, x + cos(a) * dp(20f), y + sin(a) * dp(20f), dp(6f) + dp(5f) * tw, 0xFFFFFFFF.toInt(), 0.95f)
                }
            }
            ColorEffect.BLUE_FLAME -> {
                WizardArt.glowSprite(canvas, x, y, dp(58f), 0xFF1A4CFF.toInt(), 0.55f)
                WizardArt.glowSprite(canvas, x, y, dp(26f) * (1f + 0.15f * sin(time * 17f)), 0xFFBFF0FF.toInt(), 0.8f)
            }
            ColorEffect.AURORA -> for (i in 0 until 3) {
                val a = time * 2.2f + i * 2.094f
                val hue = 150f + 60f * i + 30f * sin(time * 1.7f + i)
                WizardArt.glowSprite(canvas, x + cos(a) * dp(18f), y + sin(a) * dp(9f), dp(30f), SpellColors.hsv(hue, 0.7f, 1f), 0.5f)
            }
        }
    }

    private fun customTrail(spell: Spell, look: SpellLook, x: Float, y: Float, n: Int, k: Float) {
        val ps = fx.particles
        val c = spell.color
        val g = spell.glow
        repeat(n) {
            val c1 = when (look.effect) {
                ColorEffect.RAINBOW -> SpellColors.hsv(Random.nextFloat() * 360f, 0.85f, 1f)
                ColorEffect.AURORA -> SpellColors.hsv(150f + Random.nextFloat() * 130f, 0.7f, 1f)
                else -> g
            }
            ps.spawn(PK.GLOW, x + rnd(dp(10f) * k), y + rnd(dp(10f) * k), rnd(dp(50f)), rnd(dp(50f)), 0.5f, dp(12f) * k, dp(2f), c1, c, 1.2f, 0f)
        }
        when (look.effect) {
            ColorEffect.SHADOW -> if (Random.nextFloat() < 0.5f) ps.smoke(x, y, 1, dp(18f) * k, 0xFF14081E.toInt(), 0.9f)
            ColorEffect.GOLDEN -> if (Random.nextFloat() < 0.6f) ps.sparks(x, y, 2, dp(260f), 0xFFFFF0A0.toInt(), dp(2f), 0.45f, dp(200f))
            ColorEffect.RAINBOW -> if (Random.nextFloat() < 0.4f) ps.sparks(x, y, 2, dp(300f), SpellColors.hsv(Random.nextFloat() * 360f, 0.7f, 1f), dp(2f), 0.4f, 0f)
            ColorEffect.STARDUST -> if (Random.nextFloat() < 0.7f)
                ps.spawn(PK.GLOW, x + rnd(dp(14f) * k), y + rnd(dp(14f) * k), rnd(dp(20f)), rnd(dp(20f)), 0.9f, dp(5f) * k, dp(1f), 0xFFFFFFFF.toInt(), 0xFF8CB4FF.toInt(), 1f, dp(10f))
            ColorEffect.BLUE_FLAME -> repeat(2) {
                ps.spawn(PK.FIRE, x + rnd(dp(8f) * k), y + rnd(dp(8f) * k), rnd(dp(50f)), rnd(dp(50f)) - dp(30f),
                    0.45f, dp(15f) * k, dp(3f), 0xFFE0FAFF.toInt(), 0xFF1A4CFF.toInt(), 1.5f, -dp(60f))
            }
            ColorEffect.AURORA -> if (Random.nextFloat() < 0.5f)
                ps.spawn(PK.GLOW, x + rnd(dp(6f)), y + rnd(dp(6f)), rnd(dp(15f)), -dp(30f) - Random.nextFloat() * dp(40f), 1.1f, dp(16f) * k, dp(6f), SpellColors.hsv(150f + Random.nextFloat() * 130f, 0.7f, 1f), 0xFF5A2AFF.toInt(), 0.9f, 0f)
            ColorEffect.NONE -> if (Random.nextFloat() < 0.25f) ps.sparks(x, y, 1, dp(300f), g, dp(2f), 0.3f, 0f)
        }
    }

    private fun customBurst(spell: Spell, look: SpellLook, x: Float, y: Float, k: Float) {
        val ps = fx.particles
        val c = spell.color
        val g = spell.glow
        ps.burst(x, y, (120 * k).toInt(), dp(520f), c, dp(14f), 0.8f)
        ps.sparks(x, y, (40 * k).toInt(), dp(1000f), g, dp(3f), 0.6f)
        fx.addRing(x, y, dp(10f), dp(120f) * k, g, 0.45f, dp(5f))
        when (look.effect) {
            ColorEffect.RAINBOW -> for (i in 0 until 6) ps.burst(x, y, (16 * k).toInt(), dp(600f), SpellColors.hsv(i * 60f, 0.85f, 1f), dp(10f), 0.8f)
            ColorEffect.SHADOW -> ps.smoke(x, y, (12 * k).toInt(), dp(34f), 0xFF14081E.toInt(), 1.2f)
            ColorEffect.GOLDEN -> ps.sparks(x, y, (60 * k).toInt(), dp(1300f), 0xFFFFF0A0.toInt(), dp(3f), 0.9f, dp(400f))
            ColorEffect.STARDUST -> repeat((40 * k).toInt()) {
                val a = Random.nextFloat() * 6.2832f; val v = dp(80f) + Random.nextFloat() * dp(380f)
                ps.spawn(PK.GLOW, x, y, cos(a) * v, sin(a) * v, 1.1f, dp(6f), dp(1f), 0xFFFFFFFF.toInt(), 0xFF8CB4FF.toInt(), 1f, dp(30f))
            }
            ColorEffect.BLUE_FLAME -> {
                repeat((50 * k).toInt()) {
                    ps.spawn(PK.FIRE, x + rnd(dp(30f)), y + rnd(dp(20f)), rnd(dp(260f)), -Random.nextFloat() * dp(380f),
                        0.7f, dp(22f) * k, dp(4f), 0xFFE0FAFF.toInt(), 0xFF1A4CFF.toInt(), 1.5f, -dp(80f))
                }
                fx.addRing(x, y, dp(10f), dp(150f) * k, 0xFF5AB4FF.toInt(), 0.5f, dp(4f))
            }
            ColorEffect.AURORA -> for (i in 0 until 5) {
                ps.burst(x, y, (14 * k).toInt(), dp(480f), SpellColors.hsv(150f + i * 30f, 0.7f, 1f), dp(12f), 1.0f)
            }
            ColorEffect.NONE -> {}
        }
    }

    private fun emitTrail(spell: Spell, x: Float, y: Float, n: Int, k: Float) {
        val ps = fx.particles
        SpellColors.current?.looks?.get(spell)?.let { customTrail(spell, it, x, y, n, k); return }
        when (spell) {
            Spell.FIREBALL -> repeat(n) {
                ps.spawn(PK.FIRE, x + rnd(dp(8f) * k), y + rnd(dp(8f) * k), rnd(dp(60f)), rnd(dp(60f)) - dp(30f),
                    0.45f, dp(16f) * k, dp(3f), 0xFFFFE070.toInt(), 0xFFFF2A10.toInt(), 1.5f, -dp(60f))
                if (Random.nextFloat() < 0.15f) ps.smoke(x, y, 1, dp(14f), 0xFF3A2A2A.toInt(), 0.8f)
            }
            Spell.ICE -> repeat(n) {
                ps.spawn(PK.GLOW, x + rnd(dp(10f) * k), y + rnd(dp(10f) * k), rnd(dp(40f)), rnd(dp(40f)),
                    0.5f, dp(7f) * k, dp(1f), Spell.ICE.color, Spell.ICE.color, 1f, dp(40f))
            }
            Spell.LIGHTNING -> {
                if (Random.nextFloat() < 0.6f) ps.sparks(x, y, 2, dp(500f), 0xFFE6F6FF.toInt(), dp(2f), 0.25f, 0f)
            }
            Spell.METEOR -> repeat(n * 2) {
                ps.spawn(PK.FIRE, x + rnd(dp(26f)), y + rnd(dp(26f)), rnd(dp(80f)), -dp(100f) + rnd(dp(60f)),
                    0.7f, dp(28f), dp(4f), 0xFFFFE070.toInt(), 0xFFFF2010.toInt(), 1.2f, -dp(40f))
                if (Random.nextFloat() < 0.25f) ps.smoke(x, y, 1, dp(30f), 0xFF2A1A1A.toInt(), 1.4f)
            }
            else -> spellFx.trail(spell, x, y, n, k)
        }
    }

    /** Background animation, its parallax and load, the volcano's rumbles and Survival's arena tour. */
    private fun updateArena(dt: Float) {
        val bg = arenaBg
        bg.camera = casting.airActive
        bg.load = fx.particles.count / 2500f
        val px = input.pointerX()
        bg.parallaxTarget = if (px != null && w > 1) (px / w - 0.5f) * 1.2f else 0f
        bg.update(dt)
        if (bg.takeRumble()) {
            screen.shake(dp(7f))
            SoundEngine.play(Sfx.RUMBLE, 0.9f)
            if (engine.phase.value == Phase.FIGHT) fx.addText(w / 2f, h * 0.6f, tr(R.string.duelscene_the_ground_shakes), 0xFFFF8A3A.toInt(), dp(20f), 1.2f, vy = -20f, pop = false)
        }
        val sv = survival
        if (sv != null && sv.wave > 0) {
            val next = Arena.forWave(sv.wave)
            if (next != arena) {
                arena = next
                fx.addText(w / 2f, h * 0.5f, tr(R.string.duelscene_new_arena_x, next.hebrewName), next.accent, dp(24f), 2.2f, vy = -12f, pop = true)
            }
        }
    }

    private fun emitAmbient(dt: Float) {
        // Mana shimmer on the shield / vortex.
        for (side in Side.entries) {
            val wz = engine.wizard(side)
            if (wz.vortex > 0f && Random.nextFloat() < dt * 40f) {
                target(side, pos); swirl(pos[0], pos[1], Spell.VORTEX.color, 2)
            }
            if (wz.firestorm > 0f) fireRain(side, dt)
            statusParticles(side, wz, dt)
            if (wz.sanctuary > 0f && Random.nextFloat() < dt * 50f) {
                target(side, pos)
                val spread = if (side == Side.ME) w * 0.35f else dp(70f)
                fx.particles.spawn(PK.GLOW, pos[0] + rnd(spread), pos[1] + dp(20f), rnd(dp(10f)), -dp(90f + Random.nextFloat() * 120f),
                    1.0f, dp(7f), dp(1.5f), Combo.SANCTUARY.color, Combo.SANCTUARY.glow, 0.3f, 0f)
            }
        }
    }

    /** Particles for burning, plasma, poison, adrenaline, divine light and the drain beam. */
    private fun statusParticles(side: Side, wz: Wizard, dt: Float) {
        target(side, pos)
        val x = pos[0]; val y = pos[1]
        val spread = if (side == Side.ME) w * 0.3f else dp(60f)
        val ps = fx.particles
        if (wz.burn > 0f && Random.nextFloat() < dt * 40f) {
            ps.spawn(PK.FIRE, x + rnd(spread), y + dp(20f), rnd(dp(20f)), -dp(120f), 0.6f, dp(14f), dp(3f), 0xFFFFE070.toInt(), 0xFFFF2A10.toInt(), 0.5f, 0f)
        }
        if (wz.plasma > 0f && Random.nextFloat() < dt * 30f) {
            ps.spawn(PK.GLOW, x + rnd(spread), y + rnd(dp(40f)), rnd(dp(60f)), -dp(80f), 0.5f, dp(12f), dp(2f), Combo.PLASMA_STORM.color, 0xFFFF7A1A.toInt(), 0.5f, 0f)
            if (Random.nextFloat() < 0.2f) fx.addBolt(x + rnd(spread), y - dp(60f), x + rnd(spread), y + dp(20f), Combo.PLASMA_STORM.glow, 0.15f, dp(1.5f), dp(20f))
        }
        if (wz.poison > 0f && Random.nextFloat() < dt * 14f) {
            ps.spawn(PK.GLOW, x + rnd(spread), y + dp(10f), rnd(dp(10f)), -dp(50f), 1f, dp(10f), dp(4f), 0xFF9CFF5A.toInt(), 0xFF2A6A1A.toInt(), 0.2f, 0f)
        }
        if (wz.adrenaline > 0f && Random.nextFloat() < dt * 40f) {
            val a = Random.nextFloat() * 6.283f
            ps.spawn(PK.SPARK, x + cos(a) * spread * 0.7f, y + sin(a) * dp(40f), 0f, -dp(300f), 0.3f, dp(3f), dp(1f), 0xFFFFFFC0.toInt(), Combo.ADRENALINE.color, 0f, 0f)
        }
        if (wz.divine > 0f && Random.nextFloat() < dt * 50f) {
            ps.spawn(PK.GLOW, x + rnd(spread), y + dp(30f), 0f, -dp(220f), 0.9f, dp(9f), dp(2f), 0xFFFFFFFF.toInt(), Combo.DIVINE_PROTECTION.color, 0.3f, 0f)
        }
        if (wz.drain > 0f) {
            // Green motes flowing from the victim to the drainer.
            target(side.other, pos)
            val fx0 = pos[0]; val fy0 = pos[1]
            repeat(max(1, (dt * 60f).toInt())) {
                val life = 0.5f
                ps.spawn(PK.GLOW, fx0 + rnd(dp(20f)), fy0 + rnd(dp(20f)), (x - fx0) / life, (y - fy0) / life, life, dp(10f), dp(4f),
                    Combo.LIFE_DRAIN.color, Combo.LIFE_DRAIN.glow, 0f, 0f)
            }
        }
    }

    /** Fire drops falling from above onto a wizard under a firestorm. */
    private fun fireRain(side: Side, dt: Float) {
        target(side, pos)
        val spread = if (side == Side.ME) w * 0.42f else dp(110f)
        val groundY = pos[1] + if (side == Side.ME) dp(10f) else dp(40f)
        val n = max(1, (dt * 90f).toInt())
        repeat(n) {
            val x = pos[0] + rnd(spread)
            val y0 = groundY - dp(260f + Random.nextFloat() * 200f)
            val vy = dp(900f + Random.nextFloat() * 300f)
            val life = (groundY - y0) / vy
            fx.particles.spawn(PK.FIRE, x, y0, dp(60f), vy, life, dp(11f), dp(6f), 0xFFFFE070.toInt(), 0xFFFF3010.toInt(), 0f, 0f)
            // A bright streak so the falling drops read clearly.
            fx.particles.spawn(PK.SPARK, x, y0, dp(60f), vy, life, dp(3f), dp(2f), 0xFFFFC850.toInt(), 0xFFFF5020.toInt(), 0f, 0f)
        }
        target(side, pos)
        if (Random.nextFloat() < dt * 8f) fx.particles.smoke(pos[0] + rnd(spread), groundY - dp(20f), 1, dp(40f), 0xFF3A1A12.toInt(), 1.4f)
        if (Random.nextFloat() < dt * 25f) {
            fx.particles.burst(pos[0] + rnd(spread), groundY, 8, dp(160f), 0xFFFFB040.toInt(), dp(9f), 0.4f, PK.FIRE, 0xFFFF2A10.toInt(), -dp(100f))
        }
    }

    private fun rnd(v: Float) = (Random.nextFloat() - 0.5f) * 2f * v

    /** The staff of a side drawn as a wizard (bosses and survival foes have none). */
    private fun staffOf(side: Side): Staff? =
        if (side == Side.ME || (boss == null && survival == null)) engine.wizard(side).gear.staff else null

    /**
     * The staff's own sparkle left along a spell's path, in the staff's tip color. Legendary gear
     * adds a golden spiral ribbon. Purely a look: gear never changes a fight.
     */
    private fun staffTrail(st: Staff, legendary: Boolean, x: Float, y: Float, dt: Float) {
        val ps = fx.particles
        val want = dt * 26f
        val n = want.toInt() + if (Random.nextFloat() < want - want.toInt()) 1 else 0
        val c = st.tip
        val lite = WizardArt.lighten(c, 0.5f)
        repeat(n) {
            val px = x + rnd(dp(12f)); val py = y + rnd(dp(12f))
            when (st.sparkle) {
                Staff.Sparkle.DOTS -> ps.spawn(PK.GLOW, px, py, rnd(dp(20f)), rnd(dp(20f)), 0.5f, dp(6f), dp(1f), c)
                Staff.Sparkle.DIAMONDS -> for (k in 0 until 4) {
                    val a = k * 1.5708f + 0.785f
                    ps.spawn(PK.SPARK, px, py, cos(a) * dp(70f), sin(a) * dp(70f), 0.22f, dp(2f), dp(0.5f), lite, c, 4f)
                }
                Staff.Sparkle.STARS -> {
                    ps.spawn(PK.GLOW, px, py, 0f, 0f, 0.45f, dp(11f), 0f, lite, c)
                    ps.spawn(PK.SPARK, px, py, 0f, -dp(80f), 0.2f, dp(1.5f), dp(0.5f), lite, c, 3f)
                    ps.spawn(PK.SPARK, px, py, dp(80f), 0f, 0.2f, dp(1.5f), dp(0.5f), lite, c, 3f)
                }
                Staff.Sparkle.WISPS -> ps.spawn(PK.GLOW, px, py, rnd(dp(15f)), -dp(45f), 0.9f, dp(10f), dp(2f), c, lite, 1.5f)
                Staff.Sparkle.SNOW -> ps.spawn(PK.GLOW, px, py, rnd(dp(25f)), dp(20f), 0.9f, dp(5f), dp(3f), 0xFFFFFFFF.toInt(), c, 1f, dp(50f))
                Staff.Sparkle.BUBBLES -> ps.spawn(PK.GLOW, px, py, rnd(dp(15f)), -dp(50f), 0.7f, dp(4f), dp(8f), lite, c, 1f)
                Staff.Sparkle.LEAVES -> ps.spawn(PK.FIRE, px, py, rnd(dp(50f)), dp(10f), 0.8f, dp(7f), dp(4f), c, 0xFF5AA83A.toInt(), 1f, dp(80f))
                Staff.Sparkle.SAND -> ps.spawn(PK.SPARK, px, py, rnd(dp(60f)), -dp(20f), 0.5f, dp(1.8f), dp(1f), c, 0xFFB8862A.toInt(), 0.5f, dp(300f))
                Staff.Sparkle.ZAPS -> {
                    val a = Random.nextFloat() * 6.283f
                    ps.spawn(PK.SPARK, px, py, cos(a) * dp(280f), sin(a) * dp(280f), 0.12f, dp(2f), dp(1f), 0xFFFFFFFF.toInt(), c, 2f)
                }
                Staff.Sparkle.EMBERS -> ps.spawn(PK.FIRE, px, py, rnd(dp(25f)), -dp(60f), 0.6f, dp(6f), dp(1f), lite, 0xFFFF3A10.toInt(), 1f)
                Staff.Sparkle.FEATHERS -> ps.spawn(PK.GLOW, px, py, rnd(dp(40f)), dp(25f), 1f, dp(8f), dp(5f), lite, c, 1f)
                Staff.Sparkle.RUNES -> {
                    ps.spawn(PK.GLOW, px, py, 0f, -dp(15f), 0.6f, dp(12f), 0f, c, lite)
                    ps.spawn(PK.SPARK, px, py, dp(40f), dp(40f), 0.25f, dp(1.5f), dp(0.5f), lite, c, 3f)
                }
            }
        }
        if (legendary) {
            // Two strands twisting around the spell: gold and the staff's tip color.
            val a = time * 14f
            ps.spawn(PK.GLOW, x + cos(a) * dp(6f), y + sin(a) * dp(18f), 0f, 0f, 0.45f, dp(8f), dp(1f), Rarity.LEGENDARY.color)
            ps.spawn(PK.GLOW, x - cos(a) * dp(6f), y - sin(a) * dp(18f), 0f, 0f, 0.45f, dp(8f), dp(1f), lite, c)
        }
    }

    // ------------------------------------------------------------------
    // Draw
    // ------------------------------------------------------------------

    override fun draw(canvas: Canvas, width: Int, height: Int) {
        w = width; h = height
        // The arena stays still so shaking never reveals bare edges.
        arenaBg.draw(canvas, w, h)
        canvas.save()
        screen.apply(canvas)

        drawSpellLight(canvas)

        // Floor circles.
        if (survival == null) MagicCircle.draw(canvas, foeX, foeGroundY, dp(90f), dp(22f), engine.foe.glow, time, 0.8f)
        MagicCircle.draw(canvas, meX, meY + dp(10f), w * 0.42f, dp(46f), engine.me.glow, -time, 0.7f)

        fx.drawUnder(canvas)
        attackFx.drawUnder(canvas)
        drawBossTelegraph(canvas)

        // Opponent.
        val foe = engine.foe
        val s = density * 0.85f
        val b = boss
        if (probeHideFoe) {
            // Tests draw the frame once without the opponent to see how much of it shows.
        } else if (survivalLayer != null) {
            survivalLayer.drawEnemies(canvas, s)
        } else if (b != null) {
            val layer = bossLayer
            if (layer != null && layer.drawsBoss) { layer.drawBoss(canvas, s, pose); layer.drawOutOfReach(canvas) }
            else BossArt.draw(canvas, b.boss, foeX, foeY, s, time, foe.hitFlash, if (foe.drawing != null) foe.drawProgress else 0f, pose, fx)
            drawBossCharge(canvas, b)
        } else {
            WizardArt.draw(canvas, foeX, foeY, s, foe.robe, foe.glow, time, foe.hitFlash, if (foe.drawing != null) foe.drawProgress else 0f, foe.gear)
        }
        SpellColors.using(pal(Side.FOE)) {
            drawDefenses(canvas, Side.FOE)
            spellFx.drawStates(canvas, Side.FOE)
        }
        // AI tell: the rune it is drawing.
        foe.drawing?.let { sp ->
            val tx = foeX - dp(120f)
            val ty = foeY - dp(10f)
            RuneArt.draw(canvas, sp, tx, ty, dp(64f), foe.palette.color(sp), dp(3f), foe.drawProgress)
            val (px, py) = RuneArt.tip(sp, tx, ty, dp(64f), foe.drawProgress)
            WizardArt.glowSprite(canvas, px, py, dp(16f), sp.glow, 0.9f)
        }

        // My focus orb.
        val me = engine.me
        val pulse = 1f + 0.1f * sin(time * 4f)
        WizardArt.glowSprite(canvas, meX, meY - dp(20f), dp(50f) * pulse, me.glow, 0.35f)
        WizardArt.glowSprite(canvas, meX, meY - dp(20f), dp(16f) * pulse, me.glow, 0.9f)
        SpellColors.using(pal(Side.ME)) {
            drawDefenses(canvas, Side.ME)
            spellFx.drawStates(canvas, Side.ME)
        }

        bossLayer?.drawUnder(canvas)
        drawProjectiles(canvas)
        fx.drawOver(canvas)
        attackFx.drawOver(canvas)
        drawComboStates(canvas)
        spellFx.drawOverlays(canvas)
        bossLayer?.drawDarkness(canvas)
        input.draw(canvas, dp(5f))
        input.drawHandCursors(canvas, density, add)
        canvas.restore()
        screen.drawBloom(canvas, w.toFloat(), h.toFloat())

        drawHud(canvas)
        screen.drawFlash(canvas, flashPaint)
    }

    /** A ring that fills while the boss charges a special attack. */
    /** A short pulse of the warning zone when a big attack starts charging. */
    private var telegraphFlash = 0f

    /**
     * The warning for a boss's big attack: a glowing zone on the floor where it will land (my side),
     * hazard rings closing in, chevrons along the path from the boss, all pulsing faster as the
     * charge fills.
     */
    private fun drawBossTelegraph(canvas: Canvas) {
        val b = boss ?: return
        val sp = b.special ?: return
        if (sp.quiet || sp == BossBrain.Special.HEAL || sp == BossBrain.Special.MIRROR) return
        val ch = b.charge
        val c = if (sp == BossBrain.Special.BIG_STRIKE) Spell.LIGHTNING.color else ParticleSystem.lerpColor(b.boss.theme, 0xFFFF2A2A.toInt(), 0.45f)
        val k = when (graphics) { GraphicsQuality.LOW -> 0.6f; GraphicsQuality.MEDIUM -> 0.8f; GraphicsQuality.HIGH -> 1f }
        val pulse = 0.5f + 0.5f * sin(time * (6f + 22f * ch))
        val zx = meX; val zy = meY + dp(10f)
        val rx = w * 0.46f; val ry = dp(70f)
        // The zone itself: a glow that fills in with the charge.
        lightRect.set(zx - rx, zy - ry, zx + rx, zy + ry)
        lightPaint.color = ParticleSystem.withAlpha(c, (0.18f + 0.32f * ch) * (0.6f + 0.4f * pulse) * k + 0.4f * telegraphFlash)
        canvas.drawBitmap(FxAssets.glow, null, lightRect, lightPaint)
        // Its edge, and hazard rings closing in on the middle.
        addStroke.strokeWidth = dp(4f)
        addStroke.color = ParticleSystem.withAlpha(c, 0.55f + 0.45f * pulse)
        canvas.drawOval(lightRect, addStroke)
        addStroke.strokeWidth = dp(2.5f)
        for (i in 0 until 3) {
            val f = 1f - ((time * (0.8f + 1.6f * ch) + i / 3f) % 1f)
            lightRect.set(zx - rx * f, zy - ry * f, zx + rx * f, zy + ry * f)
            addStroke.color = ParticleSystem.withAlpha(c, 0.7f * (1f - f) * (0.4f + 0.6f * ch))
            canvas.drawOval(lightRect, addStroke)
        }
        // The fill line: how close the attack is.
        lightRect.set(zx - rx, zy - ry, zx + rx, zy + ry)
        addStroke.strokeWidth = dp(6f)
        addStroke.color = ParticleSystem.withAlpha(WizardArt.lighten(c, 0.4f), 0.9f)
        canvas.drawArc(lightRect, 90f - 180f * ch, 360f * ch, false, addStroke)
        // Chevrons running down the path from the boss.
        if (graphics != GraphicsQuality.LOW) {
            val n = 7
            addStroke.strokeWidth = dp(4f)
            for (i in 0 until n) {
                val t = ((i + time * (1.2f + 2.5f * ch)) / n) % 1f
                val px = foeX + (zx - foeX) * t
                val py = foeY + dp(60f) + (zy - dp(80f) - foeY - dp(60f)) * t
                val sz = dp(12f + 14f * t)
                addStroke.color = ParticleSystem.withAlpha(c, (0.2f + 0.6f * ch) * sin(t * PI.toFloat()))
                canvas.drawLine(px - sz, py - sz * 0.6f, px, py, addStroke)
                canvas.drawLine(px + sz, py - sz * 0.6f, px, py, addStroke)
            }
        }
    }

    private fun drawBossCharge(canvas: Canvas, b: BossBrain) {
        val sp = b.special ?: return
        if (sp == BossBrain.Special.MIRROR || sp == BossBrain.Special.HEAL) return // drawn by the portrait
        val c = when (sp) {
            BossBrain.Special.BIG_STRIKE -> Spell.LIGHTNING.color
            else -> if (b.mech != null) b.boss.theme else 0xFFFF5A1F.toInt()
        }
        val r = dp(118f)
        rect.set(foeX - r, foeY - r, foeX + r, foeY + r)
        addStroke.strokeWidth = dp(6f)
        addStroke.color = ParticleSystem.withAlpha(c, 0.25f)
        canvas.drawCircle(foeX, foeY, r, addStroke)
        addStroke.color = ParticleSystem.withAlpha(c, 0.9f)
        canvas.drawArc(rect, -90f, 360f * b.charge, false, addStroke)
        if (b.charge > 0.6f) WizardArt.glowSprite(canvas, foeX, foeY, r * 1.4f, c, (b.charge - 0.6f) * (0.6f + 0.4f * sin(time * 30f)))
    }

    private fun drawDefenses(canvas: Canvas, side: Side) {
        val wz = engine.wizard(side)
        target(side, pos)
        if (wz.shield > 0f) {
            val a = min(1f, wz.shield / 0.4f) * (0.75f + 0.25f * sin(time * 12f))
            val c = when {
                wz.invulnerable > 0f -> Combo.FORTRESS.color
                wz.shieldMod == ShieldMod.FLAME -> Combo.FLAME_SHIELD.color
                wz.shieldMod == ShieldMod.STATIC -> Combo.STATIC_BARRIER.color
                wz.shieldMod == ShieldMod.FROST -> Combo.FROST_ARMOR.color
                wz.shieldMod == ShieldMod.BUBBLE -> Combo.BUBBLE_SHIELD.color
                else -> Spell.SHIELD.color
            }
            if (side == Side.FOE) {
                addStroke.strokeWidth = dp(10f)
                addStroke.color = ParticleSystem.withAlpha(c, 0.25f * a)
                canvas.drawCircle(foeX, foeY + dp(5f), dp(105f), addStroke)
                addStroke.strokeWidth = dp(3f)
                addStroke.color = ParticleSystem.withAlpha(WizardArt.lighten(c, 0.5f), 0.9f * a)
                canvas.drawCircle(foeX, foeY + dp(5f), dp(105f), addStroke)
                WizardArt.glowSprite(canvas, foeX, foeY, dp(120f), c, 0.15f * a)
            } else {
                // A dome across the bottom of the screen.
                rect.set(w * 0.5f - w * 0.62f, meY - dp(150f), w * 0.5f + w * 0.62f, meY + dp(150f))
                addStroke.strokeWidth = dp(16f)
                addStroke.color = ParticleSystem.withAlpha(c, 0.22f * a)
                canvas.drawArc(rect, 180f, 180f, false, addStroke)
                addStroke.strokeWidth = dp(4f)
                addStroke.color = ParticleSystem.withAlpha(WizardArt.lighten(c, 0.5f), 0.95f * a)
                canvas.drawArc(rect, 180f, 180f, false, addStroke)
                // Hex shimmer dots along the dome.
                for (i in 0 until 14) {
                    val ang = PI + PI * (i + 0.5) / 14
                    val px = rect.centerX() + cos(ang).toFloat() * rect.width() / 2f
                    val py = rect.centerY() + sin(ang).toFloat() * rect.height() / 2f
                    WizardArt.glowSprite(canvas, px, py, dp(14f), c, 0.5f * a * (0.5f + 0.5f * sin(time * 6f + i)))
                }
            }
            shieldModFx(canvas, side, wz, a)
        }
        if (wz.vortex > 0f) {
            val a = min(1f, wz.vortex / 0.3f)
            val c = Spell.VORTEX.color
            val r = if (side == Side.FOE) dp(95f) else dp(120f)
            addStroke.strokeWidth = dp(3f)
            for (k in 0 until 4) {
                addStroke.color = ParticleSystem.withAlpha(if (k % 2 == 0) c else Spell.VORTEX.glow, 0.7f * a)
                val start = (time * 400f + k * 90f) % 360f
                rect.set(pos[0] - r * (0.5f + k * 0.15f), pos[1] - r * 0.5f * (0.5f + k * 0.15f),
                    pos[0] + r * (0.5f + k * 0.15f), pos[1] + r * 0.5f * (0.5f + k * 0.15f))
                canvas.drawArc(rect, start, 200f, false, addStroke)
            }
            WizardArt.glowSprite(canvas, pos[0], pos[1], r, c, 0.25f * a)
        }
    }

    /** Extra look of combo shields: flames, crackles or frost crystals around the shield. */
    private fun shieldModFx(canvas: Canvas, side: Side, wz: Wizard, a: Float) {
        target(side, pos)
        val cx = pos[0]; val cy = pos[1]
        val r = if (side == Side.FOE) dp(105f) else w * 0.55f
        when {
            wz.invulnerable > 0f -> {
                // Fortress: a heavy stone dome with blocks.
                val ry = if (side == Side.FOE) r else dp(160f)
                rect.set(cx - r, cy - ry, cx + r, cy + ry)
                addStroke.strokeWidth = dp(22f)
                addStroke.color = ParticleSystem.withAlpha(0xFF8A7458.toInt(), 0.55f * a)
                canvas.drawArc(rect, 180f, 180f, false, addStroke)
                addStroke.strokeWidth = dp(2f)
                addStroke.color = ParticleSystem.withAlpha(0xFF3A2E20.toInt(), 0.9f * a)
                for (i in 0..10) {
                    val ang = PI + PI * i / 10
                    canvas.drawLine(cx + cos(ang).toFloat() * (r - dp(11f)), cy + sin(ang).toFloat() * (ry - dp(11f)),
                        cx + cos(ang).toFloat() * (r + dp(11f)), cy + sin(ang).toFloat() * (ry + dp(11f)), addStroke)
                }
            }
            wz.shieldMod == ShieldMod.FLAME -> if (Random.nextFloat() < 0.6f) {
                val ang = PI + Random.nextFloat() * PI
                fx.particles.spawn(PK.FIRE, cx + cos(ang).toFloat() * r, cy + sin(ang).toFloat() * (if (side == Side.FOE) r else dp(150f)),
                    0f, -dp(80f), 0.4f, dp(14f), dp(3f), 0xFFFFE070.toInt(), 0xFFFF3A10.toInt(), 0f, 0f)
            }
            wz.shieldMod == ShieldMod.STATIC -> if (Random.nextFloat() < 0.25f) {
                val a0 = PI + Random.nextFloat() * PI
                val a1 = a0 + 0.4f
                val ry = if (side == Side.FOE) r else dp(150f)
                fx.addBolt(cx + cos(a0).toFloat() * r, cy + sin(a0).toFloat() * ry, cx + cos(a1).toFloat() * r, cy + sin(a1).toFloat() * ry,
                    0xFFE6F6FF.toInt(), 0.12f, dp(2f), dp(14f))
            }
            wz.shieldMod == ShieldMod.FROST -> {
                val ry = if (side == Side.FOE) r else dp(150f)
                for (i in 0 until 9) {
                    val ang = PI + PI * (i + 0.5) / 9
                    val px = cx + cos(ang).toFloat() * r; val py = cy + sin(ang).toFloat() * ry
                    add.color = ParticleSystem.withAlpha(0xFFE0FFFF.toInt(), 0.8f * a)
                    canvas.drawRect(px - dp(4f), py - dp(9f), px + dp(4f), py + dp(9f), add)
                }
            }
        }
    }

    private val lightPaint = FxAssets.additive()
    private val lightRect = android.graphics.RectF()

    /**
     * Spells light up the arena they fly through: a wide, faint glow around each shot on the walls
     * and a pool of its color on the floor underneath (not on low quality).
     */
    private fun drawSpellLight(canvas: Canvas) {
        if (graphics == GraphicsQuality.LOW) return
        val k = if (graphics == GraphicsQuality.HIGH) 1f else 0.7f
        for (p in engine.projectiles) {
            if (p.from == Side.FOE && p.concealed) continue
            val vis = bossLayer?.shotAlpha(p) ?: 1f
            if (vis < 0.1f) continue
            projectilePos(p, pos)
            val c = pal(p.from).color(p.spell)
            val x = pos[0]; val y = pos[1]
            // The shot is closer (bigger) near the player: its light reaches further there.
            val near = ((y - foeY) / (meY - foeY).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val r = dp(120f + 90f * near)
            lightPaint.color = ParticleSystem.withAlpha(c, 0.13f * vis * k)
            lightRect.set(x - r, y - r, x + r, y + r)
            canvas.drawBitmap(FxAssets.glow, null, lightRect, lightPaint)
            // The floor pool: flattened, a little below the shot.
            val fy = y + dp(30f + 40f * near)
            val fw = r * 0.9f
            lightPaint.color = ParticleSystem.withAlpha(c, 0.18f * vis * k)
            lightRect.set(x - fw, fy - fw * 0.22f, x + fw, fy + fw * 0.22f)
            canvas.drawBitmap(FxAssets.glow, null, lightRect, lightPaint)
            // The whole arena takes on a faint tint of the shot as it passes.
            lightPaint.color = ParticleSystem.withAlpha(c, 0.05f * vis * k * (0.4f + 0.6f * near))
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), lightPaint)
        }
    }

    private fun drawProjectiles(canvas: Canvas) {
        for (p in engine.projectiles) {
            val vis = bossLayer?.shotAlpha(p) ?: 1f
            if (vis < 0.03f) continue
            if (p.from == Side.FOE && p.concealed) {
                projectilePos(p, pos)
                spellFx.drawConcealed(canvas, pos[0], pos[1])
                continue
            }
            val palette = pal(p.from)
            val look = if (p.combo?.isClassic != false) palette.looks[p.spell] else null
            projectilePos(p, pos)
            val tx = pos[0]; val ty = pos[1]
            val tk = (if (p.dual) 1.45f else 1f) * (if (p.combo != null) 1.3f else 1f)
            val tc = if (p.kind != ShotKind.NORMAL && p.from == Side.FOE && boss != null) boss.boss.theme else palette.color(p.spell)
            attackFx.travelUnder(canvas, tx, ty, tc, tk * vis, time)
            SpellColors.using(palette) {
                val save = if (look != null) {
                    // A custom color recolors the whole shot (its hand-drawn colors too).
                    projectilePos(p, pos)
                    val r = dp(170f)
                    tintPaint.colorFilter = tintFilter(palette.color(p.spell))
                    tintPaint.alpha = (vis * 255).toInt()
                    canvas.saveLayer(pos[0] - r, pos[1] - r, pos[0] + r, pos[1] + r, tintPaint)
                } else if (vis < 0.99f) canvas.saveLayerAlpha(0f, 0f, w.toFloat(), h.toFloat(), (vis * 255).toInt()) else -1
                drawProjectile(canvas, p)
                if (save >= 0) canvas.restoreToCount(save)
                if (look != null) lookAura(canvas, p, look)
            }
            if (p.kind == ShotKind.NORMAL && vis > 0.5f) attackFx.travelOver(canvas, tx, ty, tc, tk)
        }
    }

    private fun drawProjectile(canvas: Canvas, p: Projectile) {
        run {
            projectilePos(p, pos)
            val x = pos[0]; val y = pos[1]
            val hover = if (p.awaiting) 0.7f + 0.3f * sin(time * 30f) else 1f
            val k = if (p.dual) 1.45f else 1f
            if (p.dual) {
                // Merged dual projectile: a two-colored halo with counter-rotating rings.
                val c2 = (p.partner ?: p.spell).color
                WizardArt.glowSprite(canvas, x, y, dp(90f), ParticleSystem.lerpColor(p.spell.color, c2, 0.5f), 0.45f)
                addStroke.strokeWidth = dp(2.5f)
                for (i in 0 until 2) {
                    addStroke.color = ParticleSystem.withAlpha(if (i == 0) p.spell.glow else c2, 0.9f)
                    val start = (time * (if (i == 0) 420f else -420f)) % 360f
                    rect.set(x - dp(40f), y - dp(40f), x + dp(40f), y + dp(40f))
                    canvas.drawArc(rect, start, 220f, false, addStroke)
                }
            }
            when (p.kind) {
                ShotKind.SKULL -> { BossArt.skull(canvas, x, y, dp(17f), time, if (p.progress > 0.55f) 0.5f + 0.5f * sin(time * 16f) else 0f); return }
                ShotKind.DAGGER, ShotKind.BAT, ShotKind.SHADOW, ShotKind.BOULDER, ShotKind.AVALANCHE, ShotKind.FANG, ShotKind.FROST_ORB,
                ShotKind.TENTACLE, ShotKind.SAND, ShotKind.STINGER, ShotKind.SUNBEAM,
                ShotKind.LAVA, ShotKind.TWIN, ShotKind.EYE, ShotKind.SCYTHE, ShotKind.CHAOS -> {
                    if (bossLayer != null) bossLayer.drawShot(canvas, p, x, y) else survivalLayer?.drawShot(canvas, p, x, y)
                    return
                }
                ShotKind.BREATH -> { drawBreath(canvas, p, x, y); return }
                ShotKind.DIVE -> {
                    WizardArt.glowSprite(canvas, x, y, dp(150f), 0xFFFF3D1F.toInt(), 0.5f)
                    WizardArt.glowSprite(canvas, x, y, dp(50f), 0xFFFFD060.toInt(), 0.9f)
                    return
                }
                ShotKind.BIG_STRIKE -> {
                    WizardArt.glowSprite(canvas, x, y, dp(120f), Spell.LIGHTNING.color, 0.6f)
                    drawShot(canvas, p, p.spell, x, y, hover, 2.2f)
                    return
                }
                ShotKind.TORNADO -> { drawTornado(canvas, x, y); return }
                ShotKind.PHOENIX -> { drawPhoenix(canvas, p, x, y); return }
                ShotKind.SHOWER -> {
                    WizardArt.glowSprite(canvas, x, y, dp(70f), 0xFFFF4A10.toInt(), 0.6f)
                    paint.color = 0xFF2A1408.toInt()
                    canvas.drawCircle(x, y, dp(14f), paint)
                    addStroke.strokeWidth = dp(3f)
                    addStroke.color = 0xFFFF8A20.toInt()
                    canvas.drawCircle(x, y, dp(14f), addStroke)
                    return
                }
                ShotKind.BLACK_HOLE -> { drawBlackHole(canvas, x, y, 0.6f + 0.6f * p.progress); return }
                ShotKind.FUTURE -> { comboFx.drawShot(canvas, p, x, y); return }
                ShotKind.ECHO, ShotKind.FUSION, ShotKind.AMBUSH, ShotKind.SHARD -> {
                    if (comboFx.drawShot(canvas, p, x, y)) return
                    comboFx.drawHalo(canvas, p, x, y)
                    val sk = comboFx.shotScale(p)
                    drawShot(canvas, p, p.spell, x, y, hover, sk)
                    p.partner?.let { if (it != p.spell) drawShot(canvas, p, it, x, y, hover, sk * 0.75f) }
                    return
                }
                ShotKind.LEGENDARY -> {
                    val c = p.combo ?: Combo.APOCALYPSE
                    WizardArt.glowSprite(canvas, x, y, dp(150f), c.color, 0.7f)
                    WizardArt.glowSprite(canvas, x, y, dp(50f), 0xFFFFFFFF.toInt(), 1f)
                    for ((i, sp) in c.spells.withIndex()) {
                        val a = time * 8f + i * 2.094f
                        WizardArt.glowSprite(canvas, x + cos(a) * dp(46f), y + sin(a) * dp(46f), dp(30f), sp.color, 0.95f)
                    }
                    return
                }
                else -> Unit
            }
            if (p.combo == Combo.COMET) {
                val grow = 0.6f + 0.6f * p.progress
                WizardArt.glowSprite(canvas, x, y, dp(140f) * grow, Spell.ICE.color, 0.6f)
                add.color = 0xDDDFFBFF.toInt()
                canvas.drawCircle(x, y, dp(28f) * grow, add)
                WizardArt.glowSprite(canvas, x, y, dp(24f) * grow, 0xFFFFFFFF.toInt(), 1f)
                return
            }
            if (p.combo == Combo.THUNDER_STAR) {
                repeat(2) {
                    val a = Random.nextFloat() * 6.283f
                    fx.drawBolt(canvas, com.spellcast.duel.fx.LightningGen.bolt(x, y, x + cos(a) * dp(70f), y + sin(a) * dp(70f), dp(16f), false),
                        0xFFE6F6FF.toInt(), dp(2f), 0.9f)
                }
                WizardArt.glowSprite(canvas, x, y, dp(110f), Spell.LIGHTNING.color, 0.5f)
            }
            drawShot(canvas, p, p.spell, x, y, hover, k)
            p.partner?.let { if (it != p.spell) drawShot(canvas, p, it, x, y, hover, k * 0.8f) }
            if (p.reflected) {
                addStroke.strokeWidth = dp(2f)
                addStroke.color = ParticleSystem.withAlpha(Spell.VORTEX.glow, 0.8f)
                canvas.drawCircle(x, y, dp(34f + 4f * sin(time * 20f)) * k, addStroke)
            }
        }
    }

    private fun drawShot(canvas: Canvas, p: Projectile, spell: Spell, x: Float, y: Float, hover: Float, k: Float) {
        when (spell) {
            Spell.FIREBALL -> {
                WizardArt.glowSprite(canvas, x, y, dp(70f) * hover * k, 0xFFFF6A10.toInt(), 0.55f)
                WizardArt.glowSprite(canvas, x, y, dp(30f) * k, 0xFFFFD060.toInt(), 1f)
                WizardArt.glowSprite(canvas, x, y, dp(12f) * k, 0xFFFFFFFF.toInt(), 1f)
            }
            Spell.LIGHTNING -> {
                val sx = if (p.from == Side.ME) meX else foeX + dp(48f)
                val sy = if (p.from == Side.ME) meY - dp(20f) else foeY - dp(40f)
                fx.drawBolt(canvas, com.spellcast.duel.fx.LightningGen.bolt(sx, sy, x, y, dp(60f)), Spell.LIGHTNING.color, dp(2.5f) * k, 0.9f)
                WizardArt.glowSprite(canvas, x, y, dp(50f) * k, Spell.LIGHTNING.color, 0.7f)
                WizardArt.glowSprite(canvas, x, y, dp(14f) * k, 0xFFFFFFFF.toInt(), 1f)
            }
            Spell.ICE -> drawIceSpike(canvas, p, x, y, k)
            Spell.METEOR -> {
                val grow = 0.6f + 0.6f * p.progress
                WizardArt.glowSprite(canvas, x, y, dp(140f) * grow, 0xFFFF4A10.toInt(), 0.6f)
                paint.color = 0xFF2A1408.toInt()
                canvas.drawCircle(x, y, dp(30f) * grow, paint)
                addStroke.strokeWidth = dp(5f) * grow
                addStroke.color = 0xFFFF8A20.toInt()
                canvas.drawCircle(x, y, dp(30f) * grow, addStroke)
                WizardArt.glowSprite(canvas, x - dp(6f), y - dp(6f), dp(20f) * grow, 0xFFFFD27A.toInt(), 0.8f)
            }
            else -> if (!spellFx.drawShot(canvas, p, spell, x, y, k)) WizardArt.glowSprite(canvas, x, y, dp(30f) * k, spell.color, 1f)
        }
    }

    /** A spinning funnel of fire. */
    private fun drawTornado(canvas: Canvas, x: Float, y: Float) {
        WizardArt.glowSprite(canvas, x, y - dp(40f), dp(110f), 0xFFFF5A10.toInt(), 0.5f)
        addStroke.strokeWidth = dp(4f)
        for (i in 0 until 7) {
            val t = i / 6f
            val r = dp(14f + 50f * t)
            val cy = y + dp(30f) - t * dp(110f)
            rect.set(x - r, cy - r * 0.28f, x + r, cy + r * 0.28f)
            addStroke.color = ParticleSystem.withAlpha(if (i % 2 == 0) 0xFFFFB040.toInt() else 0xFFFF5A1F.toInt(), 0.85f)
            canvas.drawArc(rect, (time * 720f + i * 50f) % 360f, 250f, false, addStroke)
        }
    }

    /** A fiery bird with flapping wings. */
    private fun drawPhoenix(canvas: Canvas, p: Projectile, x: Float, y: Float) {
        val dir = if (p.from == Side.ME) -1f else 1f
        val flap = sin(time * 18f)
        WizardArt.glowSprite(canvas, x, y, dp(90f), 0xFFFF6A10.toInt(), 0.55f)
        addStroke.strokeWidth = dp(6f)
        for (side in listOf(-1f, 1f)) {
            addStroke.color = 0xFFFFB040.toInt()
            canvas.drawLine(x, y, x + side * dp(46f), y - dp(10f) - flap * dp(24f), addStroke)
            addStroke.color = 0xFFFFE070.toInt()
            canvas.drawLine(x + side * dp(46f), y - dp(10f) - flap * dp(24f), x + side * dp(70f), y + dp(4f) - flap * dp(30f), addStroke)
        }
        WizardArt.glowSprite(canvas, x, y + dir * dp(10f), dp(26f), 0xFFFFF0A0.toInt(), 1f)
        WizardArt.glowSprite(canvas, x, y - dir * dp(24f), dp(30f), 0xFFFF4A10.toInt(), 0.8f)
    }

    /** A black hole with an accretion ring and light-bending rings. */
    private fun drawBlackHole(canvas: Canvas, x: Float, y: Float, k: Float) {
        val c = Combo.BLACK_HOLE
        for (i in 0 until 3) {
            val r = dp(70f + 26f * i) * k * (1f + 0.05f * sin(time * 5f + i))
            addStroke.strokeWidth = dp(2f)
            addStroke.color = ParticleSystem.withAlpha(c.glow, 0.35f - i * 0.08f)
            canvas.drawCircle(x, y, r, addStroke)
        }
        WizardArt.glowSprite(canvas, x, y, dp(120f) * k, c.color, 0.6f)
        addStroke.strokeWidth = dp(7f) * k
        rect.set(x - dp(56f) * k, y - dp(18f) * k, x + dp(56f) * k, y + dp(18f) * k)
        addStroke.color = ParticleSystem.withAlpha(0xFFFFB0FF.toInt(), 0.9f)
        canvas.drawArc(rect, (time * 600f) % 360f, 280f, false, addStroke)
        paint.color = 0xFF000000.toInt()
        canvas.drawCircle(x, y, dp(30f) * k, paint)
        addStroke.strokeWidth = dp(2.5f)
        addStroke.color = 0xFFE2C6FF.toInt()
        canvas.drawCircle(x, y, dp(31f) * k, addStroke)
    }

    /** The dragon's fire breath: a widening cone of flame from its mouth to the front of the shot. */
    private fun drawBreath(canvas: Canvas, p: Projectile, x: Float, y: Float) {
        val sx = foeX
        val sy = foeY - dp(20f)
        val steps = 8
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val px = sx + (x - sx) * t
            val py = sy + (y - sy) * t
            val r = dp(30f + 110f * t)
            WizardArt.glowSprite(canvas, px, py, r, if (i % 2 == 0) 0xFFFF5A1F.toInt() else 0xFFFFA040.toInt(), 0.45f)
        }
        WizardArt.glowSprite(canvas, x, y, dp(90f), 0xFFFFE070.toInt(), 0.7f)
        if (Random.nextFloat() < 0.8f) {
            fx.particles.burst(x, y, 6, dp(200f), 0xFFFFE070.toInt(), dp(16f), 0.4f, PK.FIRE, 0xFFFF2A10.toInt())
        }
    }

    /** Steam clouds, mirror walls and sanctuary halos. */
    private fun drawComboStates(canvas: Canvas) {
        val me = engine.me
        val foe = engine.foe
        drawStatuses(canvas)
        // Sanctuary: golden halo pillars.
        for (side in Side.entries) {
            val wz = engine.wizard(side)
            if (wz.sanctuary <= 0f) continue
            target(side, pos)
            val a = min(1f, wz.sanctuary / 0.5f) * (0.75f + 0.25f * sin(time * 5f))
            val r = if (side == Side.ME) w * 0.4f else dp(80f)
            WizardArt.glowSprite(canvas, pos[0], pos[1] - dp(30f), r, Combo.SANCTUARY.color, 0.22f * a)
            addStroke.strokeWidth = dp(2.5f)
            addStroke.color = ParticleSystem.withAlpha(Combo.SANCTUARY.glow, 0.6f * a)
            rect.set(pos[0] - r * 0.8f, pos[1] - r * 0.18f, pos[0] + r * 0.8f, pos[1] + r * 0.18f)
            canvas.drawOval(rect, addStroke)
        }
        // Mirror walls: a faceted crystal arc with a sweeping glint, one gem per charge left.
        for (side in Side.entries) {
            val wz = engine.wizard(side)
            if (wz.mirrorCharges <= 0 || wz.mirrorTime <= 0f) continue
            val a = min(1f, wz.mirrorTime / 0.5f) * (0.8f + 0.2f * sin(time * 7f))
            val c = Combo.MIRROR.color
            val cx: Float; val cy: Float; val rx: Float; val ry: Float; val start: Float; val sweep: Float
            if (side == Side.ME) { cx = meX; cy = meY + dp(30f); rx = w * 0.72f; ry = dp(260f); start = 200f; sweep = 140f }
            else { cx = foeX; cy = foeY + dp(5f); rx = dp(125f); ry = dp(125f); start = 0f; sweep = 360f }
            rect.set(cx - rx, cy - ry, cx + rx, cy + ry)
            addStroke.strokeWidth = dp(18f)
            addStroke.color = ParticleSystem.withAlpha(c, 0.14f * a)
            canvas.drawArc(rect, start, sweep, false, addStroke)
            addStroke.strokeWidth = dp(3f)
            addStroke.color = ParticleSystem.withAlpha(Combo.MIRROR.glow, 0.85f * a)
            canvas.drawArc(rect, start, sweep, false, addStroke)
            rect.inset(dp(9f), dp(9f))
            addStroke.strokeWidth = dp(1.5f)
            addStroke.color = ParticleSystem.withAlpha(c, 0.6f * a)
            canvas.drawArc(rect, start, sweep, false, addStroke)
            // Facet lines across the band.
            val facets = if (side == Side.ME) 12 else 16
            for (i in 0..facets) {
                val ang = Math.toRadians((start + sweep * i / facets).toDouble())
                val x0 = cx + cos(ang).toFloat() * (rx - dp(9f)); val y0 = cy + sin(ang).toFloat() * (ry - dp(9f))
                val x1 = cx + cos(ang).toFloat() * (rx + dp(4f)); val y1 = cy + sin(ang).toFloat() * (ry + dp(4f))
                canvas.drawLine(x0, y0, x1, y1, addStroke)
            }
            // Glint travelling along the arc.
            val g = Math.toRadians((start + sweep * ((time * 0.7f) % 1f)).toDouble())
            WizardArt.glowSprite(canvas, cx + cos(g).toFloat() * rx, cy + sin(g).toFloat() * ry, dp(36f), 0xFFFFFFFF.toInt(), 0.7f * a)
            // Gems = charges left.
            for (i in 0 until wz.mirrorCharges) {
                val ga = Math.toRadians((start + sweep * (if (side == Side.ME) 0.5f + (i - (wz.mirrorCharges - 1) / 2f) * 0.08f else 0.75f + i * 0.06f)).toDouble())
                val gx = cx + cos(ga).toFloat() * rx; val gy = cy + sin(ga).toFloat() * ry
                WizardArt.glowSprite(canvas, gx, gy, dp(16f), c, 0.95f * a)
                add.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), a)
                canvas.drawCircle(gx, gy, dp(3.5f), add)
            }
        }
        // Steam on the opponent: a small cloud around them.
        if (foe.steam > 0f) drawSteam(canvas, foeX, foeY, dp(170f), dp(150f), min(1f, foe.steam / 0.6f) * 0.7f)
        // Steam on me: a thick cloud over the whole arena that hides incoming spells.
        if (me.steam > 0f) drawSteam(canvas, w / 2f, h * 0.45f, w * 0.75f, h * 0.36f, min(1f, me.steam / 0.6f))
    }

    /** Stun stars, ice blocks, divine halos, adrenaline auras, drain beams and full-screen weather. */
    private fun drawStatuses(canvas: Canvas) {
        for (side in Side.entries) {
            val wz = engine.wizard(side)
            target(side, pos)
            val x = pos[0]; val y = pos[1]
            val isFoe = side == Side.FOE
            if (wz.stun > 0f) {
                // Stars circling the head.
                val hy = if (isFoe) y - dp(95f) else y - dp(70f)
                val rr = if (isFoe) dp(50f) else dp(80f)
                for (i in 0 until 5) {
                    val a = time * 5f + i * 1.2566f
                    WizardArt.glowSprite(canvas, x + cos(a) * rr, hy + sin(a) * rr * 0.3f, dp(18f), 0xFFFFE04A.toInt(), 0.95f)
                }
            }
            if (wz.frozen > 0f) {
                // An ice block that cracks as it thaws.
                val a = min(1f, wz.frozen / 0.3f)
                val bw = if (isFoe) dp(110f) else w * 0.4f
                val bh = if (isFoe) dp(130f) else dp(90f)
                rect.set(x - bw, y - bh, x + bw, y + bh * 0.6f)
                add.color = ParticleSystem.withAlpha(0xFF9FE8FF.toInt(), 0.28f * a)
                canvas.drawRoundRect(rect, dp(10f), dp(10f), add)
                addStroke.strokeWidth = dp(3f)
                addStroke.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.8f * a)
                canvas.drawRoundRect(rect, dp(10f), dp(10f), addStroke)
                val cracks = ((1f - wz.frozen / Combo.COMET_FREEZE).coerceIn(0f, 1f) * 6).toInt()
                addStroke.strokeWidth = dp(1.5f)
                for (i in 0 until cracks) {
                    val cx0 = x + (i - 2.5f) * bw * 0.3f
                    canvas.drawLine(cx0, y - bh, cx0 + dp(20f) * (if (i % 2 == 0) 1f else -1f), y - bh * 0.2f, addStroke)
                }
            }
            if (wz.divine > 0f) {
                val a = min(1f, wz.divine / 0.4f)
                val r = if (isFoe) dp(120f) else w * 0.5f
                WizardArt.glowSprite(canvas, x, y - dp(20f), r * 1.3f, Combo.DIVINE_PROTECTION.color, 0.35f * a)
                addStroke.strokeWidth = dp(5f)
                addStroke.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.75f * a)
                rect.set(x - r * 0.5f, y - (if (isFoe) dp(130f) else dp(110f)) - dp(14f), x + r * 0.5f, y - (if (isFoe) dp(130f) else dp(110f)) + dp(14f))
                canvas.drawOval(rect, addStroke)
            }
            if (wz.adrenaline > 0f) {
                val a = min(1f, wz.adrenaline / 0.4f) * (0.6f + 0.4f * sin(time * 16f))
                WizardArt.glowSprite(canvas, x, y - dp(10f), if (isFoe) dp(130f) else w * 0.45f, Combo.ADRENALINE.color, 0.3f * a)
            }
            if (wz.drain > 0f) {
                target(side.other, pos)
                val vx = pos[0]; val vy = pos[1]
                val a = min(1f, wz.drain / 0.3f)
                addStroke.strokeWidth = dp(10f) * (0.8f + 0.2f * sin(time * 20f))
                addStroke.color = ParticleSystem.withAlpha(Combo.LIFE_DRAIN.color, 0.45f * a)
                canvas.drawLine(vx, vy, x, y, addStroke)
                addStroke.strokeWidth = dp(3f)
                addStroke.color = ParticleSystem.withAlpha(Combo.LIFE_DRAIN.glow, 0.9f * a)
                canvas.drawLine(vx, vy, x, y, addStroke)
            }
        }
        if (blizzard > 0f) {
            // Snow streaming across the arena.
            val a = min(1f, blizzard / 0.5f)
            add.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.8f * a)
            for (i in 0 until 70) {
                val sx = ((i * 97.3f + time * (180f + (i % 5) * 40f)) % (w + dp(40f))) - dp(20f)
                val sy = ((i * 53.7f + time * (120f + (i % 7) * 25f)) % h.toFloat())
                canvas.drawCircle(sx, sy, dp(1.5f + (i % 3)), add)
            }
            WizardArt.glowSprite(canvas, w / 2f, h / 2f, w.toFloat(), 0xFFE0F4FF.toInt(), 0.15f * a)
        }
        if (iceAge > 0f) {
            val a = min(1f, iceAge / 0.5f)
            WizardArt.glowSprite(canvas, w / 2f, foeY, w * 0.9f, 0xFFBFF8FF.toInt(), 0.35f * a)
            addStroke.strokeWidth = dp(2f)
            addStroke.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.5f * a)
            for (i in 0 until 8) {
                val ang = i / 8f * 6.283f
                canvas.drawLine(w / 2f, foeY, w / 2f + cos(ang) * w * 0.5f, foeY + sin(ang) * h * 0.25f, addStroke)
            }
        }
        val lc = legendaryCombo
        if (legendary > 0f && lc != null) {
            // Full-screen legendary glow at the edges.
            val a = min(1f, legendary / 0.6f) * (0.6f + 0.4f * sin(time * 10f))
            WizardArt.glowSprite(canvas, 0f, h / 2f, h * 0.5f, lc.color, 0.4f * a)
            WizardArt.glowSprite(canvas, w.toFloat(), h / 2f, h * 0.5f, lc.color, 0.4f * a)
            WizardArt.glowSprite(canvas, w / 2f, 0f, w * 0.8f, lc.glow, 0.3f * a)
            WizardArt.glowSprite(canvas, w / 2f, h.toFloat(), w * 0.8f, lc.glow, 0.3f * a)
        }
    }

    private fun drawSteam(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, alpha: Float) {
        if (alpha <= 0f) return
        for ((i, p) in steamPuffs.withIndex()) {
            val px = cx + (p[0] - 0.5f) * 2f * rx + sin(time * 0.6f + p[3]) * rx * 0.08f
            val py = cy + (p[1] - 0.5f) * 2f * ry + cos(time * 0.4f + p[3]) * ry * 0.06f
            val r = (rx * 0.55f) * p[2]
            smokePaint.color = ParticleSystem.withAlpha(if (i % 3 == 0) 0xFFF2F7FA.toInt() else 0xFFC4D2DC.toInt(), alpha * 0.85f)
            rect.set(px - r, py - r * 0.8f, px + r, py + r * 0.8f)
            canvas.drawBitmap(FxAssets.puff, null, rect, smokePaint)
        }
    }

    private val icePath = android.graphics.Path()
    private val eyePath = android.graphics.Path()
    private fun drawIceSpike(canvas: Canvas, p: Projectile, x: Float, y: Float, k: Float = 1f) {
        // Point the spike along its direction of travel.
        val back = FloatArray(2)
        val saved = p.t
        p.t = max(0f, p.t - 0.03f)
        projectilePos(p, back)
        p.t = saved
        val ang = atan2(y - back[1], x - back[0])
        val len = dp(46f) * k; val wid = dp(11f) * k
        val cs = cos(ang); val sn = sin(ang)
        icePath.rewind()
        icePath.moveTo(x + cs * len * 0.5f, y + sn * len * 0.5f)
        icePath.lineTo(x - sn * wid, y + cs * wid)
        icePath.lineTo(x - cs * len * 0.5f, y - sn * len * 0.5f)
        icePath.lineTo(x + sn * wid, y - cs * wid)
        icePath.close()
        WizardArt.glowSprite(canvas, x, y, dp(56f), Spell.ICE.color, 0.5f)
        add.color = 0xCCBFF8FF.toInt()
        canvas.drawPath(icePath, add)
        addStroke.strokeWidth = dp(1.5f)
        addStroke.color = 0xFFFFFFFF.toInt()
        canvas.drawPath(icePath, addStroke)
    }

    private fun drawHud(canvas: Canvas) {
        val foe = engine.foe
        val me = engine.me
        // Opponent bars (top).
        val bw = w * 0.72f
        val bx = (w - bw) / 2f
        val b = boss
        if (survivalLayer != null) {
            survivalLayer.drawHud(canvas, topPad)
        } else if (b != null) {
            drawBossBar(canvas, b, bx, bw)
        } else {
            text.textSize = dp(16f)
            text.color = 0xFFFFFFFF.toInt()
            text.setShadowLayer(dp(6f), 0f, 0f, foe.glow)
            canvas.drawText(foe.name, w / 2f, topPad + dp(14f), text)
            text.clearShadowLayer()
            BarArt.draw(canvas, bx, topPad + dp(22f), bw, dp(14f), foe.hp / foe.maxHp, foe.ghostHp / foe.maxHp,
                0xFFFF3D5A.toInt(), 0xFFFF9A6A.toInt(), time)
            BarArt.draw(canvas, bx + bw * 0.2f, topPad + dp(40f), bw * 0.6f, dp(6f), foe.mana / DuelEngine.MAX_MANA, 0f,
                0xFF3A6BFF.toInt(), 0xFF7FD8FF.toInt(), time)
        }

        // My bars (bottom).
        val by = h - dp(58f)
        BarArt.draw(canvas, bx, by, bw, dp(16f), me.hp / me.maxHp, me.ghostHp / me.maxHp,
            0xFF2BD96B.toInt(), 0xFFB6FF7A.toInt(), time)
        val manaFull = me.mana >= DuelEngine.MAX_MANA - 0.5f
        BarArt.draw(canvas, bx, by + dp(24f), bw, dp(10f), me.mana / DuelEngine.MAX_MANA, 0f,
            if (me.slow > 0f) 0xFF7AA8C8.toInt() else 0xFF3A6BFF.toInt(),
            if (manaFull) 0xFFFFE08A.toInt() else 0xFF7FD8FF.toInt(), time)
        drawComboCostPreview(canvas, bx, by + dp(24f), bw, dp(10f))
        text.textSize = dp(12f)
        text.color = 0xDDFFFFFF.toInt()
        canvas.drawText("${me.hp.toInt()} ❤   ${me.mana.toInt()} ✦", w / 2f, by - dp(6f), text)

        SpellColors.using(pal(Side.ME)) { drawSpellChips(canvas, by - dp(if (hintsExpanded) 62f else 42f)) }

        // Recognized rune in the corner.
        val rs = runeSpell
        if (runeLife > 0f && rs != null) {
            val a = min(1f, runeLife / 0.4f)
            for ((i, sp) in listOfNotNull(rs, runeSpell2).withIndex()) {
                val cx = dp(52f)
                val cy = topPad + dp(110f) + i * dp(100f)
                WizardArt.glowSprite(canvas, cx, cy, dp(56f), sp.color, 0.35f * a)
                RuneArt.draw(canvas, sp, cx, cy, dp(56f), sp.color, dp(3f), 1f, a)
                text.textSize = dp(13f)
                text.color = ParticleSystem.withAlpha(sp.glow, a)
                canvas.drawText(sp.hebrewName, cx, cy + dp(46f), text)
            }
        }

        // Speech bubble.
        val sp = speech
        if (speechLife > 0f && sp != null) {
            val a = min(1f, speechLife / 0.3f)
            text.textSize = dp(15f)
            var tw = text.measureText(sp)
            val maxW = w * 0.86f
            if (tw > maxW) { text.textSize *= maxW / tw; tw = maxW }
            val cy = foeY + dp(112f)
            rect.set(w / 2f - tw / 2f - dp(14f), cy - dp(22f), w / 2f + tw / 2f + dp(14f), cy + dp(12f))
            paint.color = ParticleSystem.withAlpha(0xE01A0E2E.toInt(), a)
            canvas.drawRoundRect(rect, dp(14f), dp(14f), paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1.5f)
            paint.color = ParticleSystem.withAlpha(foe.glow, a * 0.8f)
            canvas.drawRoundRect(rect, dp(14f), dp(14f), paint)
            paint.style = Paint.Style.FILL
            text.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), a)
            canvas.drawText(sp, w / 2f, cy - dp(1f), text)
        }

        if (b != null) drawBossWarning(canvas, b)
        if (b != null && b.enraged) {
            // Red glow around the screen edges.
            val a = 0.35f + 0.15f * sin(time * 6f)
            WizardArt.glowSprite(canvas, 0f, h / 2f, h * 0.45f, 0xFFFF1A10.toInt(), a)
            WizardArt.glowSprite(canvas, w.toFloat(), h / 2f, h * 0.45f, 0xFFFF1A10.toInt(), a)
            WizardArt.glowSprite(canvas, w / 2f, h.toFloat(), w * 0.7f, 0xFFFF1A10.toInt(), a * 0.7f)
        }

        if (me.steam > 0f) {
            text.textSize = dp(15f)
            text.color = 0xCCFFFFFF.toInt()
            canvas.drawText(tr(R.string.duelscene_steam_cloud_you_can_t_see_the_oppone), w / 2f, h * 0.7f, text)
        }

        // Input hint.
        if (engine.phase.value == Phase.FIGHT && airEnabled && !input.anyHandVisible && casting.mode == InputMode.AIR) {
            text.textSize = dp(14f)
            text.color = 0xAAFFFFFF.toInt()
            canvas.drawText(tr(R.string.duelscene_show_your_hand_to_the_camera_and_pin), w / 2f, h * 0.6f, text)
        }

        if (debug) drawDebug(canvas)
    }

    /**
     * While the combo window is open, a faint golden band shows how much of the mana bar a
     * combo would take on top of the next spell (regular +10, strong +20).
     */
    private fun drawComboCostPreview(canvas: Canvas, bx: Float, y: Float, bw: Float, bh: Float) {
        val me = engine.me
        val last = me.lastSpell ?: return
        if (engine.time - me.lastCastAt > Spell.COMBO_WINDOW || engine.phase.value != Phase.FIGHT) return
        val partners = activeSpells.filter { it != last && unlocked(it) }
        if (partners.isEmpty()) return
        val combos = partners.mapNotNull { Combo.of(last, it) }.filter { me.comboCooldowns[it.ordinal] <= 0f }
        if (combos.isEmpty()) return
        val extra = combos.minOf { it.extraMana() } * me.power.comboMana
        val maxExtra = combos.maxOf { it.extraMana() } * me.power.comboMana
        val fill = me.mana / DuelEngine.MAX_MANA
        // The bar fills from the right, so the cost comes off its left end.
        val left = bx + bw * (1f - fill)
        val pulse = 0.55f + 0.25f * sin(time * 8f)
        add.color = ParticleSystem.withAlpha(0xFFFFD54A.toInt(), 0.45f * pulse)
        canvas.drawRect(left, y, min(bx + bw, left + bw * extra / DuelEngine.MAX_MANA), y + bh, add)
        if (maxExtra > extra) {
            add.color = ParticleSystem.withAlpha(0xFFFF9A4A.toInt(), 0.25f * pulse)
            canvas.drawRect(left + bw * extra / DuelEngine.MAX_MANA, y, min(bx + bw, left + bw * maxExtra / DuelEngine.MAX_MANA), y + bh, add)
        }
        text.textSize = dp(10f)
        text.color = ParticleSystem.withAlpha(0xFFFFE08A.toInt(), 0.9f)
        canvas.drawText(tr(R.string.duelscene_combo) + (if (maxExtra > extra) "${extra.toInt()}–${maxExtra.toInt()}" else "${extra.toInt()}") + tr(R.string.duelscene_mana),
            w / 2f, y + bh + dp(12f), text)
    }

    /** Boss HP bar: name, title, HP numbers and phase markers. */
    private fun drawBossBar(canvas: Canvas, b: BossBrain, bx: Float, bw: Float) {
        if (b.boss.isMega) { drawMegaBar(canvas, b); return }
        val foe = engine.foe
        val theme = b.boss.theme
        text.textSize = dp(18f)
        text.color = 0xFFFFFFFF.toInt()
        text.setShadowLayer(dp(8f), 0f, 0f, theme)
        canvas.drawText(b.boss.hebrewName, w / 2f, topPad + dp(12f), text)
        text.clearShadowLayer()
        val y = topPad + dp(20f)
        val bh = dp(18f)
        BarArt.draw(canvas, bx, y, bw, bh, foe.hp / foe.maxHp, foe.ghostHp / foe.maxHp,
            WizardArt.darken(theme, 0.2f), WizardArt.lighten(theme, 0.35f), time)
        // Phase markers (the bar empties from left to right).
        for (m in b.phaseMarkers) {
            val mx = bx + bw * (1f - m)
            val passed = foe.hp / foe.maxHp < m
            paint.color = if (passed) 0x88FFFFFF.toInt() else 0xFFFFFFFF.toInt()
            canvas.drawRect(mx - dp(1.5f), y - dp(4f), mx + dp(1.5f), y + bh + dp(4f), paint)
            WizardArt.glowSprite(canvas, mx, y + bh / 2f, dp(14f), if (passed) 0xFF808080.toInt() else theme, 0.8f)
        }
        text.textSize = dp(11f)
        text.color = 0xEEFFFFFF.toInt()
        canvas.drawText("${foe.hp.toInt()} / ${foe.maxHp.toInt()}", w / 2f, y + bh - dp(4f), text)
        // The boss's mana (bosses follow the mana rules with a bigger pool).
        BarArt.draw(canvas, bx + bw * 0.25f, y + bh + dp(3f), bw * 0.5f, dp(4f), foe.mana / foe.maxMana, 0f,
            0xFF3A4BCF.toInt(), 0xFF8FA8FF.toInt(), time)
        if (b.boss.phases > 1) {
            text.textSize = dp(11f)
            text.color = ParticleSystem.withAlpha(theme, 0.9f)
            canvas.drawText(tr(R.string.duelscene_phase_x_of_x, b.phase, b.boss.phases), w / 2f, y + bh + dp(19f), text)
        }
    }

    /** The giant HP bar of a mega boss: wide, thick, framed, with a skull at every phase marker. */
    private fun drawMegaBar(canvas: Canvas, b: BossBrain) {
        val foe = engine.foe
        val theme = b.boss.theme
        val bw = w * 0.9f
        val bx = (w - bw) / 2f
        val pulse = 0.5f + 0.5f * sin(time * 3f)
        text.textSize = dp(19f)
        text.color = 0xFFFFFFFF.toInt()
        text.setShadowLayer(dp(10f), 0f, 0f, 0xFFFF3B3B.toInt())
        canvas.drawText(b.boss.hebrewName, w / 2f, topPad + dp(13f), text)
        text.clearShadowLayer()
        val y = topPad + dp(20f)
        val bh = dp(24f)
        // A glowing frame that throbs like a heartbeat.
        rect.set(bx - dp(4f), y - dp(4f), bx + bw + dp(4f), y + bh + dp(4f))
        paint.color = 0xE0120610.toInt()
        canvas.drawRoundRect(rect, dp(8f), dp(8f), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(2.5f)
        paint.color = ParticleSystem.withAlpha(WizardArt.lighten(theme, 0.2f), 0.55f + 0.45f * pulse)
        canvas.drawRoundRect(rect, dp(8f), dp(8f), paint)
        paint.style = Paint.Style.FILL
        BarArt.draw(canvas, bx, y, bw, bh, foe.hp / foe.maxHp, foe.ghostHp / foe.maxHp,
            0xFF8A0F1E.toInt(), WizardArt.lighten(theme, 0.3f), time)
        for (m in b.phaseMarkers) {
            val mx = bx + bw * (1f - m)
            val passed = foe.hp / foe.maxHp < m
            paint.color = if (passed) 0x66FFFFFF else 0xFFFFFFFF.toInt()
            canvas.drawRect(mx - dp(1.5f), y - dp(2f), mx + dp(1.5f), y + bh + dp(2f), paint)
            drawSkull(canvas, mx, y + bh * 0.45f, dp(8f), if (passed) 0xFF6A6470.toInt() else 0xFFF1E6D2.toInt(),
                if (passed) 0xFF2A2430.toInt() else 0xFFFF4D2E.toInt())
        }
        // The skull at the bar's start.
        drawSkull(canvas, bx - dp(2f), y + bh / 2f, dp(13f), 0xFFF1E6D2.toInt(), ParticleSystem.withAlpha(0xFFFF4D2E.toInt(), 0.6f + 0.4f * pulse))
        text.textSize = dp(12f)
        text.color = 0xF0FFFFFF.toInt()
        text.setShadowLayer(dp(3f), 0f, 0f, 0xFF000000.toInt())
        canvas.drawText("${foe.hp.toInt()} / ${foe.maxHp.toInt()}", w / 2f, y + bh - dp(7f), text)
        text.clearShadowLayer()
        BarArt.draw(canvas, bx + bw * 0.3f, y + bh + dp(5f), bw * 0.4f, dp(4f), foe.mana / foe.maxMana, 0f,
            0xFF3A4BCF.toInt(), 0xFF8FA8FF.toInt(), time)
        text.textSize = dp(11.5f)
        text.color = ParticleSystem.withAlpha(0xFFFF8A7A.toInt(), 0.95f)
        canvas.drawText(tr(R.string.duelscene_phase_x_of_x, b.phase, b.boss.phases), w / 2f, y + bh + dp(22f), text)
    }

    /** A small skull: cranium, jaw and two glowing eyes. */
    private fun drawSkull(canvas: Canvas, cx: Float, cy: Float, r: Float, bone: Int, eye: Int) {
        paint.color = bone
        canvas.drawCircle(cx, cy - r * 0.15f, r, paint)
        rect.set(cx - r * 0.62f, cy + r * 0.35f, cx + r * 0.62f, cy + r * 1.05f)
        canvas.drawRoundRect(rect, r * 0.25f, r * 0.25f, paint)
        paint.color = 0xFF120810.toInt()
        canvas.drawCircle(cx - r * 0.38f, cy, r * 0.3f, paint)
        canvas.drawCircle(cx + r * 0.38f, cy, r * 0.3f, paint)
        paint.color = eye
        canvas.drawCircle(cx - r * 0.38f, cy, r * 0.14f, paint)
        canvas.drawCircle(cx + r * 0.38f, cy, r * 0.14f, paint)
    }

    /** The big warning line for the boss's mechanic. */
    private fun drawBossWarning(canvas: Canvas, b: BossBrain) {
        val msg = b.warning ?: return
        val a = min(1f, b.warningLife / 0.3f)
        val pulse = 1f + 0.06f * sin(time * 14f)
        text.textSize = dp(21f) * pulse
        var tw = text.measureText(msg)
        val maxW = w * 0.92f
        if (tw > maxW) { text.textSize *= maxW / tw; tw = maxW }
        val cy = h * 0.47f
        rect.set(w / 2f - tw / 2f - dp(16f), cy - dp(26f), w / 2f + tw / 2f + dp(16f), cy + dp(12f))
        paint.color = ParticleSystem.withAlpha(0xD0200810.toInt(), a)
        canvas.drawRoundRect(rect, dp(12f), dp(12f), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(2f)
        paint.color = ParticleSystem.withAlpha(b.boss.theme, a)
        canvas.drawRoundRect(rect, dp(12f), dp(12f), paint)
        paint.style = Paint.Style.FILL
        text.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), a)
        text.setShadowLayer(dp(8f), 0f, 0f, b.boss.theme)
        canvas.drawText(msg, w / 2f, cy - dp(1f), text)
        text.clearShadowLayer()
    }

    private fun drawSpellChips(canvas: Canvas, y: Float) {
        val spells = activeSpells
        val big = hintsExpanded
        val gap = min(dp(if (big) 58f else 48f), w * 0.94f / spells.size)
        val r = gap * (if (big) 0.44f else 0.4f)
        val total = gap * (spells.size - 1)
        val me = engine.me
        for ((i, sp) in spells.withIndex()) {
            // Right-to-left order.
            val cx = w / 2f + total / 2f - i * gap
            val unlocked = unlocked(sp)
            val affordable = me.mana >= engine.costOf(me, sp)
            val cd = me.cooldowns[sp.id] / sp.cooldown
            paint.color = 0xB0140A24.toInt()
            canvas.drawCircle(cx, y, r, paint)
            val ready = unlocked && affordable && cd <= 0f
            if (ready && sp == Spell.METEOR) WizardArt.glowSprite(canvas, cx, y, r * 2.2f, sp.color, 0.4f + 0.3f * sin(time * 6f))
            val col = if (!unlocked) 0xFF555060.toInt() else if (ready) sp.color else ParticleSystem.lerpColor(sp.color, 0xFF303040.toInt(), 0.6f)
            RuneArt.draw(canvas, sp, cx, y, r * 1.15f, col, dp(1.6f), 1f, if (ready) 1f else 0.6f)
            if (unlocked && cd > 0f) {
                paint.color = 0x99000000.toInt()
                rect.set(cx - r, y - r, cx + r, y + r)
                canvas.drawArc(rect, -90f, 360f * cd, true, paint)
            }
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1.2f)
            paint.color = if (ready) ParticleSystem.withAlpha(sp.glow, 0.8f) else 0x44FFFFFF
            canvas.drawCircle(cx, y, r, paint)
            paint.style = Paint.Style.FILL
            if (!unlocked) {
                text.textSize = dp(10f)
                text.color = 0xCCFFFFFF.toInt()
                canvas.drawText("${sp.unlockLevel}", cx, y + dp(4f), text)
            }
            if (big) {
                text.textSize = dp(10f)
                text.color = if (unlocked) ParticleSystem.withAlpha(sp.glow, 0.95f) else 0x99FFFFFF.toInt()
                canvas.drawText(sp.hebrewName, cx, y + r + dp(12f), text)
            }
            if (me.isSealed(sp)) drawSealedChip(canvas, cx, y, r, me.sealed)
            if (boss?.visuals?.foreseen == sp) {
                // The Blind Prophet foresees this one: an eye over the chip.
                val eg = boss.boss.glow
                paint.color = 0xCC0A1A22.toInt()
                canvas.drawCircle(cx, y, r, paint)
                eyePath.rewind()
                eyePath.moveTo(cx - r * 0.85f, y)
                eyePath.quadTo(cx, y - r * 0.8f, cx + r * 0.85f, y)
                eyePath.quadTo(cx, y + r * 0.8f, cx - r * 0.85f, y)
                eyePath.close()
                addStroke.strokeWidth = dp(2f)
                addStroke.color = ParticleSystem.withAlpha(eg, 0.95f)
                canvas.drawPath(eyePath, addStroke)
                WizardArt.glowSprite(canvas, cx, y, r * 0.9f, eg, 0.9f)
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = ParticleSystem.withAlpha(eg, 0.6f + 0.3f * sin(time * 6f))
                canvas.drawCircle(cx, y, r + dp(3f), addStroke)
            }
            if (boss?.visuals?.mirrorSpells?.contains(sp) == true) {
                // The Mirror Demon will throw this one back: a cracked red ring.
                addStroke.strokeWidth = dp(2.5f)
                addStroke.color = ParticleSystem.withAlpha(0xFFFF5A3A.toInt(), 0.7f + 0.3f * sin(time * 8f))
                canvas.drawCircle(cx, y, r + dp(3f), addStroke)
                stroke.strokeWidth = dp(1.5f)
                stroke.color = 0xFFFFB0A0.toInt()
                canvas.drawLine(cx - r * 0.7f, y - r * 0.7f, cx + r * 0.7f, y + r * 0.7f, stroke)
                canvas.drawLine(cx - r * 0.7f, y + r * 0.7f, cx + r * 0.7f, y - r * 0.7f, stroke)
            }
        }
    }

    /** A spell frozen by the Ice Queen: an ice cover, a snowflake and the seconds left. */
    private fun drawSealedChip(canvas: Canvas, cx: Float, y: Float, r: Float, left: Float) {
        paint.color = 0xCC9FE8FF.toInt()
        canvas.drawCircle(cx, y, r, paint)
        stroke.strokeWidth = dp(1.6f)
        stroke.color = 0xFFFFFFFF.toInt()
        for (i in 0 until 3) {
            val a = i * 1.047f + 0.52f
            canvas.drawLine(cx - cos(a) * r * 0.75f, y - sin(a) * r * 0.75f, cx + cos(a) * r * 0.75f, y + sin(a) * r * 0.75f, stroke)
        }
        WizardArt.glowSprite(canvas, cx, y, r * 2f, 0xFF9FF4FF.toInt(), 0.5f)
        text.textSize = dp(11f)
        text.color = 0xFF0A2A4A.toInt()
        canvas.drawText("${left.toInt() + 1}", cx, y + r + dp(11f), text)
    }

    var fpsProvider: () -> Float = { 0f }

    private fun drawDebug(canvas: Canvas) {
        val lines = listOf(
            "FPS ${fpsProvider().toInt()}  particles ${fx.particles.count}",
            "latency ${latencyMs()} ms",
            "hand ${casting.hand?.status?.value ?: "-"} gpu=${casting.hand?.usingGpu ?: false} hands=${casting.hand?.maxHands ?: 0} det=${casting.hand?.detectionFps?.toInt() ?: 0}fps visible=${input.anyHandVisible}",
            "mode ${casting.mode} air=${casting.airActive}",
        )
        text.textSize = dp(11f)
        text.color = 0xFF9CFFB0.toInt()
        text.textAlign = Paint.Align.LEFT
        for ((i, l) in lines.withIndex()) canvas.drawText(l, dp(8f), h * 0.42f + i * dp(14f), text)
        text.textAlign = Paint.Align.CENTER
    }

    companion object {
        /** How close (dp) to a skull a stroke's center must be to aim at it. */
        const val SKULL_AIM_DP = 110f
    }
}
