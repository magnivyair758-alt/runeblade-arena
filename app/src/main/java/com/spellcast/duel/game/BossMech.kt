package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The unique mechanic of a boss after chapter 1. [BossBrain] runs the shared parts (attack
 * tells, pacing, shields, hints, lines) and asks the mechanic what to do.
 */
abstract class BossMech(val brain: BossBrain) {
    protected val engine: DuelEngine get() = brain.engine
    protected val foe: Wizard get() = brain.engine.foe
    protected val me: Wizard get() = brain.engine.me
    protected val v: BossVisuals get() = brain.visuals
    protected val hpFrac: Float get() = foe.hp / foe.maxHp

    open val phase: Int get() = 1
    open val phaseMarkers: List<Float> get() = emptyList()
    /** Whether the boss shields against the player's spells. */
    open val defends: Boolean get() = true
    open val defenseChance: Float get() = 0.18f

    /** Seconds between normal attacks. */
    open fun cadence(): Pair<Float, Float> = 3.2f to 4f
    /** How long the attack rune is drawn (the player's warning). */
    open fun drawTime(): Float = 0.6f
    open fun firstSpecial(): Float = 999f
    open fun chooseAttack(): Spell? = Spell.FIREBALL
    open fun fire(s: Spell) { brain.cast(s, 7f, 1.4f) }

    /** Starts a special with [BossBrain.beginSpecial] and returns true, or acts at once and returns false. */
    open fun startSpecial(): Boolean = false
    open fun releaseSpecial(sp: BossBrain.Special) {}
    open fun update(dt: Float) {}
    open fun reset() {}

    /**
     * Seconds the boss stays out of reach on purpose (smoke, ghost form, under water...), 0 when
     * it can be hit. Every such state must end on its own, well before [BossBrain.MAX_OUT_OF_REACH].
     */
    open val hiddenLeft: Float get() = 0f
    /** Ends any hiding at once: the safety rule in [BossBrain.forceReveal]. */
    open fun reveal() {}

    open fun onPlayerHit(p: Projectile): Outcome? = null
    open fun damageToBoss(p: Projectile, damage: Float): Float = damage
    open fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {}
    open fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {}
    open fun preventKnockout(): Boolean = false

    /** Lanes a stroke can aim at, besides the boss's copies (Kraken tentacles); null = none. */
    open fun aimLanes(): List<Float>? = null
    /** The stroke's position sets any lane (the Storm Spirit's wind needs aiming upwind). */
    open val freeAim: Boolean get() = false
    /** 0..1 how visible the boss's projectile [p] is (sandstorm). */
    open fun shotAlpha(p: Projectile): Float = 1f

    /** Objects in the side lanes the player can shoot (chapters 6-9). */
    open val laneTargets: List<MechTarget> get() = emptyList()
    /** The spell a smart player casts now, if any (balance simulation). */
    open fun counterSpell(): Spell? = null
    /** A smart player holds back attacks now (shell closed, ghost form...). */
    open fun holdFire(): Boolean = false
    /** Spells a smart player doesn't use against this boss. */
    open fun avoid(): Set<Spell> = emptySet()
    /** Where a smart player aims (a moving or gated boss), or null. */
    open fun bestLane(): Float? = null
    /** A smart player chains spells into combos now (armor that only combos pierce). */
    open fun wantsCombos(): Boolean = false

    /** A player's spell reaching a boss that is split into copies: fakes shatter. */
    protected fun hitFigures(p: Projectile): Outcome? {
        if (brain.figures.isEmpty()) return null
        val f = brain.figureAt(p.lane) ?: return Outcome.MISS
        if (f.real) return null
        f.alive = false
        brain.cue(BossBrain.Cue.ILLUSION_POP, f.lane)
        return Outcome.MISS
    }

    /** Pulses the real figure's golden shimmer every [period] seconds. */
    protected fun shimmer(period: Float, strong: Float) {
        val t = brain.fightTime % period
        for (f in brain.figures) {
            f.shimmer = if (!f.real) 0f
            else if (t < strong) sin(t / strong * Math.PI.toFloat()) else 0.12f
        }
    }

    companion object {
        fun create(b: BossBrain): BossMech? = when (b.boss) {
            Boss.SHADOW_THIEF -> ShadowThiefMech(b)
            Boss.PUPPETEER -> PuppeteerMech(b)
            Boss.ILLUSIONIST -> IllusionistMech(b)
            Boss.VAMPIRE -> VampireMech(b)
            Boss.BAT_KING -> BatKingMech(b)
            Boss.SHADOW_LORD -> ShadowLordMech(b)
            Boss.SNOW_GIANT -> SnowGiantMech(b)
            Boss.STORM_SPIRIT -> StormSpiritMech(b)
            Boss.FROST_WOLF -> FrostWolfMech(b)
            Boss.ICE_QUEEN -> IceQueenMech(b)
            Boss.ICE_GOLEM -> IceGolemMech(b)
            Boss.FROZEN_KRAKEN -> KrakenMech(b)
            Boss.SAND_GUARDIAN -> SandGuardianMech(b)
            Boss.MIRROR_DEMON -> MirrorDemonMech(b)
            Boss.TIME_WIZARD -> TimeWizardMech(b)
            Boss.MUMMY -> MummyMech(b)
            Boss.GIANT_SCORPION -> ScorpionMech(b)
            Boss.PHARAOH -> PharaohMech(b)
            Boss.LAVA_DEMON -> LavaDemonMech(b)
            Boss.TWINS -> TwinsMech(b)
            Boss.SPELL_MIMIC -> MimicMech(b)
            Boss.BLIND_PROPHET -> ProphetMech(b)
            Boss.DEATH_KNIGHT -> DeathKnightMech(b)
            Boss.CHAOS_GOD -> ChaosGodMech(b)
            Boss.DRYAD -> DryadMech(b)
            Boss.GHOST_HUNTER -> GhostHunterMech(b)
            Boss.SPIDER_QUEEN -> SpiderQueenMech(b)
            Boss.SHAMAN -> ShamanMech(b)
            Boss.ANCIENT_TREANT -> TreantMech(b)
            Boss.FOREST_SPIRIT -> ForestSpiritMech(b)
            Boss.SIREN -> SirenMech(b)
            Boss.GHOST_PIRATE -> GhostPirateMech(b)
            Boss.ELECTRIC_JELLYFISH -> JellyfishMech(b)
            Boss.CRAB_KING -> CrabKingMech(b)
            Boss.MAELSTROM -> MaelstromMech(b)
            Boss.LEVIATHAN -> LeviathanMech(b)
            Boss.ARCANE_ENGINEER -> EngineerMech(b)
            Boss.RUNE_GOLEM -> RuneGolemMech(b)
            Boss.GRIFFIN -> GriffinMech(b)
            Boss.ALCHEMIST -> AlchemistMech(b)
            Boss.GATEKEEPER -> GatekeeperMech(b)
            Boss.SKY_KING -> SkyKingMech(b)
            Boss.COSMIC_DEVOURER -> DevourerMech(b)
            Boss.VOID_ORACLE -> OracleMech(b)
            Boss.DARK_DOPPELGANGER -> DoppelgangerMech(b)
            Boss.CHRONOMANCER -> ChronomancerMech(b)
            Boss.NEWBORN_STAR -> NewbornStarMech(b)
            Boss.THE_VOID -> VoidMech(b)
            else -> if (b.boss.isMega) MegaMech(b) else null
        }
    }
}

// ----------------------------------------------------------------------
// Chapter 2: the Shadow Kingdom
// ----------------------------------------------------------------------

/** 7. Throws fast daggers; each one that hits steals mana. Sometimes vanishes in smoke. */
class ShadowThiefMech(b: BossBrain) : BossMech(b) {
    override val defenseChance get() = 0.14f
    override fun cadence() = 2.8f to 3.5f
    override fun drawTime() = 0.45f
    override fun firstSpecial() = 9f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, DAGGER_DAMAGE, 1.05f, ShotKind.DAGGER, mana = 12f) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.VANISH, 1.2f, tr(R.string.bossmech_the_thief_vanishes_in_smoke_a_volley))
        brain.bark(listOf(tr(R.string.bossmech_catch_me_if_you_can), tr(R.string.bossmech_poof)).random(GameRandom))
        brain.cue(BossBrain.Cue.VANISHED)
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        for (i in 0 until 3) brain.later(i * 0.18f) {
            brain.cast(Spell.FIREBALL, DAGGER_DAMAGE * 0.8f, 1.0f, ShotKind.DAGGER, curve = (i - 1) * 0.7f, mana = 6f)
        }
        brain.nextSpecialIn(11f + GameRandom.nextFloat() * 3f)
    }

    override fun update(dt: Float) {
        val target = if (brain.special == BossBrain.Special.VANISH) 1f else 0f
        v.vanish += (target - v.vanish) * min(1f, dt * 6f)
    }

    /** Spells pass through the smoke while he is hidden. */
    override fun onPlayerHit(p: Projectile): Outcome? = if (v.vanish > 0.5f) Outcome.MISS else null

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (p.kind != ShotKind.DAGGER || (outcome != Outcome.HIT && outcome != Outcome.PIERCE)) return
        val taken = engine.drainMana(Side.ME, STEAL)
        foe.mana = min(foe.maxMana, foe.mana + taken)
        if (taken > 0f) brain.cue(BossBrain.Cue.MANA_STOLEN, 0f, taken)
    }

    override fun reset() { v.vanish = 0f }

    override val hiddenLeft: Float
        get() = if (v.vanish > 0.5f) max(0.1f, (1f - brain.charge) * brain.specialDuration + 0.3f) else 0f

    override fun reveal() {
        if (brain.special == BossBrain.Special.VANISH) brain.cancelSpecial()
        v.vanish = 0f
        brain.nextSpecialIn(11f)
    }

    companion object {
        const val DAGGER_DAMAGE = 5f
        const val STEAL = 12f
    }
}

/** 8. Pulls strings: for 3 seconds every attack spell you cast is copied back at you. */
class PuppeteerMech(b: BossBrain) : BossMech(b) {
    override fun cadence() = 2.3f to 2.9f
    override fun firstSpecial() = 7f
    override fun chooseAttack(): Spell = if (GameRandom.nextBoolean()) Spell.FIREBALL else Spell.ICE
    override fun fire(s: Spell) { brain.cast(s, if (s == Spell.ICE) 8f else 10.5f, 1.4f) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.PUPPET, 1.3f, tr(R.string.bossmech_puppet_strings_whatever_you_draw_he))
        brain.bark(listOf(tr(R.string.bossmech_let_s_see_how_you_dance), tr(R.string.bossmech_the_strings_are_ready)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        v.strings = STRINGS_TIME
        brain.warn(tr(R.string.bossmech_the_strings_are_attached_don_t_attac), STRINGS_TIME)
        brain.nextSpecialIn(STRINGS_TIME + 8f + GameRandom.nextFloat() * 3f)
    }

    override fun update(dt: Float) { v.strings = max(0f, v.strings - dt) }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        if (v.strings <= 0f || p == null || !spell.isProjectile) return
        val dmg = p.baseDamage * p.power * COPY_K
        brain.later(0.35f) { brain.cast(spell, dmg, spell.travelTime.coerceAtLeast(0.7f), mana = 0f) }
        brain.cue(BossBrain.Cue.SPELL_COPIED)
        if (GameRandom.nextFloat() < 0.5f) brain.bark(listOf(tr(R.string.bossmech_thanks_for_the_idea), tr(R.string.bossmech_same_thing_right_back_at_you), tr(R.string.bossmech_good_puppet)).random(GameRandom))
    }

    override fun reset() { v.strings = 0f }

    companion object {
        const val STRINGS_TIME = 3f
        const val COPY_K = 1f
    }
}

/** 9. Splits into three copies; only the real one (it shimmers gold) can be hurt. */
class IllusionistMech(b: BossBrain) : BossMech(b) {
    override val defenseChance get() = 0.12f
    override fun cadence() = 2.5f to 3.1f
    override fun firstSpecial() = 0.5f
    override fun chooseAttack(): Spell = if (GameRandom.nextFloat() < 0.6f) Spell.FIREBALL else Spell.ICE
    override fun fire(s: Spell) { brain.cast(s, 10f, 1.4f, lane = brain.randomLane()) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.SPLIT, 0.9f, if (brain.fightTime < 3f) null else tr(R.string.bossmech_she_splits_again))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.split(3)
        brain.bark(listOf(tr(R.string.bossmech_which_one_of_us), tr(R.string.bossmech_try_to_guess), tr(R.string.bossmech_three_times_me)).random(GameRandom))
        brain.nextSpecialIn(RESPLIT)
    }

    override fun update(dt: Float) {
        shimmer(SHIMMER_PERIOD, 0.9f)
        // Once every fake is gone she splits again soon.
        if (brain.figures.count { it.alive } <= 1 && brain.special == null && brain.figures.isNotEmpty()) brain.specialWithin(4f)
    }

    override fun onPlayerHit(p: Projectile): Outcome? = hitFigures(p)

    companion object {
        const val SHIMMER_PERIOD = 3f
        const val RESPLIT = 13f
    }
}

/** 10. Heals from every hit on you; fire burns him badly. */
class VampireMech(b: BossBrain) : BossMech(b) {
    override fun cadence() = 3.0f to 3.8f
    override fun firstSpecial() = 10f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 10.5f, 1.3f, ShotKind.SHADOW) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.BITE, 1.4f, tr(R.string.bossmech_the_vampire_gets_ready_to_bite_raise))
        brain.bark(listOf(tr(R.string.bossmech_time_to_bite), tr(R.string.bossmech_just_one_drop)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.cast(Spell.FIREBALL, BITE_DAMAGE, 0.7f, ShotKind.SHADOW, curve = 0f, mana = 25f)
        brain.nextSpecialIn(12f + GameRandom.nextFloat() * 3f)
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (!p.has(Spell.FIREBALL)) return damage
        brain.cue(BossBrain.Cue.FIRE_WEAK, p.lane, damage * (FIRE_K - 1f))
        return damage * FIRE_K
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (damage <= 0f) return
        val heal = damage * LIFESTEAL
        engine.healFoe(heal)
        brain.cue(BossBrain.Cue.LIFESTEAL, 0f, heal)
    }

    companion object {
        const val FIRE_K = 1.6f
        const val LIFESTEAL = 0.8f
        const val BITE_DAMAGE = 13f
    }
}

/** 11. Sends bat swarms that latch on and drain you until Lightning or Vortex scares them off. */
class BatKingMech(b: BossBrain) : BossMech(b) {
    private var tick = 1f
    override fun cadence() = 3.2f to 4.0f
    override fun firstSpecial() = 6f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 8.5f, 1.4f) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.SWARM, 1.2f, tr(R.string.bossmech_a_swarm_of_bats_lightning_or_a_vorte))
        brain.bark(listOf(tr(R.string.bossmech_my_children_dinner_time), tr(R.string.bossmech_fly_my_dears)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        val n = if (hpFrac < 0.5f) 5 else 4
        for (i in 0 until n) brain.later(i * 0.25f) {
            brain.cast(Spell.FIREBALL, BAT_DAMAGE, 2.2f + GameRandom.nextFloat() * 0.6f, ShotKind.BAT,
                curve = (GameRandom.nextFloat() - 0.5f) * 2f, mana = 5f)
        }
        brain.nextSpecialIn(12f + GameRandom.nextFloat() * 3f)
    }

    override fun update(dt: Float) {
        if (v.bats <= 0) { tick = 1f; return }
        tick -= dt
        if (tick <= 0f) {
            tick += 1f
            engine.bossDot(Side.ME, BAT_DPS * v.bats)
        }
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (p.kind != ShotKind.BAT || outcome != Outcome.HIT) return
        v.bats = min(MAX_BATS, v.bats + 1)
        brain.cue(BossBrain.Cue.BAT_LATCHED)
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        if (spell != Spell.LIGHTNING && spell != Spell.VORTEX) return
        val flying = engine.projectiles.filter { it.kind == ShotKind.BAT && it.from == Side.FOE }
        flying.forEach { engine.removeProjectile(it) }
        val n = v.bats + flying.size
        v.bats = 0
        if (n > 0) brain.cue(BossBrain.Cue.BATS_CLEARED, 0f, n.toFloat())
    }

    override fun reset() { v.bats = 0; tick = 1f }

    companion object {
        const val BAT_DAMAGE = 1f
        const val BAT_DPS = 1f
        const val MAX_BATS = 6
    }
}

/**
 * 12. Chapter 2 final, three phases: darkness (only your trail gives light), a split into
 * three attacking copies, then shadow hands that grab your spells in mid-air.
 */
class ShadowLordMech(b: BossBrain) : BossMech(b) {
    private var stage = 1
    override val phase get() = stage
    override val phaseMarkers get() = listOf(P2, P3)
    override val defenseChance get() = if (stage == 2) 0.1f else 0.18f

    override fun cadence() = when (stage) {
        1 -> 2.7f to 3.3f
        2 -> 2.0f to 2.5f
        else -> 2.3f to 2.9f
    }
    override fun drawTime() = if (stage == 1) 0.7f else 0.5f
    override fun firstSpecial() = 999f
    override fun chooseAttack(): Spell = if (stage == 3 && GameRandom.nextFloat() < 0.3f) Spell.LIGHTNING else Spell.FIREBALL
    override fun fire(s: Spell) {
        if (s == Spell.LIGHTNING) brain.cast(Spell.LIGHTNING, 6f, 0.7f, lane = brain.randomLane())
        else brain.cast(Spell.FIREBALL, 11.5f, 1.4f, ShotKind.SHADOW, lane = brain.randomLane())
    }

    override fun update(dt: Float) {
        val dark = if (stage == 1) 1f else 0f
        v.darkness += (dark - v.darkness) * min(1f, dt * 1.5f)
        v.grab = if (brain.special == BossBrain.Special.GRAB) brain.charge else 0f
        if (stage == 2) {
            shimmer(2.6f, 0.9f)
            if (brain.figures.count { it.alive } <= 1 && brain.special == null && brain.figures.isNotEmpty()) brain.specialWithin(3f)
        }
        if (stage == 1 && hpFrac < P2) {
            stage = 2
            brain.cancelSpecial()
            brain.cue(BossBrain.Cue.PHASE, 0f, 2f)
            brain.bark(tr(R.string.bossmech_if_you_can_see_me_you_ll_see_three))
            brain.warn(tr(R.string.bossmech_the_shadow_lord_splits_draw_above_th), 2.5f)
            brain.split(3)
            brain.nextSpecialIn(14f)
        } else if (stage == 2 && hpFrac < P3) {
            stage = 3
            brain.cancelSpecial()
            brain.figures.clear()
            brain.cue(BossBrain.Cue.PHASE, 0f, 3f)
            brain.bark(tr(R.string.bossmech_enough_the_shadows_will_snatch_every))
            brain.warn(tr(R.string.bossmech_final_phase_shadow_hands_snatch_spel), 2.5f)
            brain.nextSpecialIn(4f)
        }
    }

    override fun startSpecial(): Boolean = when (stage) {
        2 -> { brain.beginSpecial(BossBrain.Special.SPLIT, 0.9f, tr(R.string.bossmechchaos_the_shadows_split_again)); true }
        3 -> {
            brain.beginSpecial(BossBrain.Special.GRAB, GRAB_CHARGE, tr(R.string.bossmech_the_shadow_hands_get_ready_to_snatch))
            brain.bark(listOf(tr(R.string.bossmech_send_me_more_light_i_ll_send_it_back), tr(R.string.bossmech_my_hands_are_hungry)).random(GameRandom))
            true
        }
        else -> false
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        when (sp) {
            BossBrain.Special.SPLIT -> { brain.split(3); brain.nextSpecialIn(14f) }
            BossBrain.Special.GRAB -> {
                val mine = engine.projectiles.filter { it.from == Side.ME && it.targetId < 0 && it.progress > 0.25f && it.kind != ShotKind.LEGENDARY }
                var n = 0
                for (p in mine) if (engine.stealProjectile(p, 1.0f) != null) n++
                if (n > 0) brain.cue(BossBrain.Cue.SPELLS_GRABBED, 0f, n.toFloat())
                // The hands linger for a moment: spells cast right after are grabbed too.
                brain.nextSpecialIn(7f + GameRandom.nextFloat() * 2f)
            }
            else -> Unit
        }
    }

    override fun onPlayerHit(p: Projectile): Outcome? = if (stage == 2) hitFigures(p) else null

    override fun reset() { stage = 1; v.darkness = 0f; v.grab = 0f }

    companion object {
        const val P2 = 0.66f
        const val P3 = 0.33f
        const val GRAB_CHARGE = 2f
    }
}
