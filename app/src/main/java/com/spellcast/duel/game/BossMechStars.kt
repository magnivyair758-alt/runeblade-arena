package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ----------------------------------------------------------------------
// Chapter 9: Beyond the Stars
// ----------------------------------------------------------------------

/** 49. Sucks your mana into its hunger; a full hunger fires a star beam. Lightning scatters the hunger. */
class DevourerMech(b: BossBrain) : ExpansionMech(b) {
    /** 0..1 hunger: at 1 it fires the beam. */
    var hunger = 0.1f
        private set
    /** Seconds it stays weak after a blocked beam. */
    var weak = 0f
        private set
    private var beamId = -1
    override val defenseChance get() = 0.14f
    override fun cadence() = 2.8f to 3.4f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 9.5f, 1.4f, ShotKind.STAR) }

    override fun update(dt: Float) {
        weak = max(0f, weak - dt)
        if (engine.phase.value != Phase.FIGHT) return
        val taken = engine.drainMana(Side.ME, DRAIN * dt)
        hunger = min(1f, hunger + taken / MANA_PER_HUNGER + HUNGER_RISE * dt)
        if (hunger >= 1f && brain.special == null) {
            brain.beginSpecial(BossBrain.Special.STAR_BEAM, 1.8f, tr(R.string.bossmechstars_the_world_devourer_fires_a_star_beam))
            brain.bark(listOf(tr(R.string.bossmechstars_the_hunger_must_come_out), tr(R.string.bossmechstars_i_ve_eaten_enough_now_you)).random(GameRandom))
        }
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        beamId = brain.cast(Spell.FIREBALL, BEAM_DAMAGE, 0.8f, ShotKind.STAR, curve = 0f, mana = 0f)?.id ?: -1
        hunger = 0.15f
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        if (spell.element != Element.LIGHTNING || hunger < 0.15f) return
        hunger = max(0f, hunger - LIGHTNING_SCATTER)
        brain.cue(BossBrain.Cue.SUCCESS)
        pop(tr(R.string.bossmechstars_the_hunger_scattered), 0xFFE6F6FF.toInt())
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (weak <= 0f) return damage
        brain.cue(BossBrain.Cue.WEAK_HIT, p.lane, damage * (WEAK_K - 1f))
        return damage * WEAK_K
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (p.id != beamId || outcome != Outcome.BLOCK) return
        weak = WEAK_TIME
        brain.cue(BossBrain.Cue.DAZED)
        pop(tr(R.string.bossmechstars_the_beam_was_blocked_he_s_weak), 0xFFFFB0F0.toInt())
    }

    override fun counterSpell(): Spell? = if (hunger > 0.5f) Spell.LIGHTNING else null

    override fun reset() { super.reset(); hunger = 0.1f; weak = 0f; beamId = -1 }

    companion object {
        const val DRAIN = 1.4f
        const val MANA_PER_HUNGER = 40f
        const val HUNGER_RISE = 0.02f
        const val LIGHTNING_SCATTER = 0.3f
        const val BEAM_DAMAGE = 20f
        const val WEAK_TIME = 4f
        const val WEAK_K = 1.5f
    }
}

/** 50. Announces a prophecy: a spell to cast within a few seconds. Fulfil it and she's stunned and hurt; fail and doom strikes. */
class OracleMech(b: BossBrain) : ExpansionMech(b) {
    /** The spell the prophecy asks for, while it's open. */
    var prophecy: Spell? = null
        private set
    /** Seconds left to fulfil it. */
    var window = 0f
        private set
    private var stunned = 0f
    override val defends get() = stunned <= 0f
    override val defenseChance get() = 0.14f
    override fun cadence() = 2.6f to 3.1f
    override fun firstSpecial() = 6f
    override fun chooseAttack(): Spell? = if (stunned > 0f) null else Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 12f, 1.4f, ShotKind.VOID) }

    override fun startSpecial(): Boolean {
        if (stunned > 0f) { brain.nextSpecialIn(1f); return false }
        // Only prophesy spells the player has equipped (or an equipped spell of that element).
        val have = engine.playerSpells
        val pool = CHOICES.filter { c -> c in have || (c in ExpansionMech.BASIC && have.any { ExpansionMech.basicOf(it) == c }) }
            .ifEmpty { have.filter { !it.isUltimate } }.ifEmpty { CHOICES }
        val next = pool.filter { it != prophecy }.ifEmpty { pool }.random(GameRandom)
        prophecy = next
        brain.beginSpecial(BossBrain.Special.PROPHECY, 0.8f, null)
        brain.bark(listOf(tr(R.string.bossmechstars_i_see_x, next.hebrewName), tr(R.string.bossmechstars_the_future_is_written_listen)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        when (sp) {
            BossBrain.Special.PROPHECY -> {
                val want = prophecy ?: return
                window = WINDOW
                // The next prophecy waits until this one is fulfilled or fails.
                brain.nextSpecialIn(999f)
                brain.warn(tr(R.string.bossmechstars_the_prophecy) + ExpansionMech.spellCall(want) + tr(R.string.bossmechstars_cast_it_now), WINDOW)
            }
            BossBrain.Special.DOOM -> {
                brain.cast(Spell.FIREBALL, DOOM_DAMAGE, 0.9f, ShotKind.DOOM, curve = 0f, mana = 0f)
                brain.nextSpecialIn(9f + GameRandom.nextFloat() * 2f)
            }
            else -> Unit
        }
    }

    override fun update(dt: Float) {
        stunned = max(0f, stunned - dt)
        if (window <= 0f) return
        window -= dt
        if (window <= 0f) {
            window = 0f
            prophecy = null
            brain.cue(BossBrain.Cue.FAILED)
            brain.bark(listOf(tr(R.string.bossmechstars_the_prophecy_wasn_t_fulfilled_doom_w), tr(R.string.bossmechstars_too_bad_i_saw_this_would_happen)).random(GameRandom))
            brain.beginSpecial(BossBrain.Special.DOOM, 1.3f, tr(R.string.bossmechstars_curse_of_doom_raise_a_shield))
        }
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        val want = prophecy ?: return
        if (window <= 0f) return
        val match = spell == want || (want in ExpansionMech.BASIC && ExpansionMech.basicOf(spell) == want)
        if (!match) return
        window = 0f
        prophecy = null
        stunned = STUN_TIME
        engine.damageBoss(PROPHECY_DAMAGE)
        brain.cue(BossBrain.Cue.SUCCESS, 0f, PROPHECY_DAMAGE)
        pop(tr(R.string.bossmechstars_the_prophecy_came_true_against_her), 0xFFC8D0FF.toInt())
        brain.bark(listOf(tr(R.string.bossmechstars_no_this_wasn_t_supposed_to_happen), tr(R.string.bossmechstars_i_saw_but_i_didn_t_understand)).random(GameRandom))
        brain.nextSpecialIn(10f + GameRandom.nextFloat() * 2f)
    }

    override fun counterSpell(): Spell? = if (window > 0f) prophecy else null

    override fun reset() { super.reset(); prophecy = null; window = 0f; stunned = 0f }

    companion object {
        val CHOICES = listOf(Spell.FIREBALL, Spell.ICE, Spell.LIGHTNING, Spell.HEAL, Spell.SHIELD)
        const val WINDOW = 5f
        const val PROPHECY_DAMAGE = 12f
        const val STUN_TIME = 2.5f
        const val DOOM_DAMAGE = 18f
    }
}

/** 51. Casts the spells you just cast. Tries to swap fates with you: hit him twice quickly to stop it. */
class DoppelgangerMech(b: BossBrain) : ExpansionMech(b) {
    private val recent = ArrayList<Spell>()
    private var hits = 0
    override val defenseChance get() = 0.16f
    override fun cadence() = 2.6f to 3.2f
    override fun firstSpecial() = 10f
    override fun chooseAttack(): Spell = recent.filter { it.isProjectile && it.role == Role.ATTACK }.randomOrNull() ?: Spell.FIREBALL
    override fun fire(s: Spell) {
        val dmg = (s.damage * 0.75f).coerceIn(6f, 13f)
        brain.cast(s, dmg, s.travelTime.coerceIn(0.7f, 1.5f), ShotKind.NORMAL, mana = min(s.manaCost, 25f))
    }

    override fun startSpecial(): Boolean {
        hits = 0
        brain.beginSpecial(BossBrain.Special.SWAP, SWAP_TIME, tr(R.string.bossmechstars_the_doppelganger_tries_to_swap_fates))
        brain.bark(listOf(tr(R.string.bossmechstars_your_life_will_suit_me), tr(R.string.bossmechstars_let_s_swap)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        val stolen = STEAL * brain.damageK
        engine.bossDot(Side.ME, stolen)
        engine.healFoe(stolen)
        brain.cue(BossBrain.Cue.DRAIN, 0f, stolen)
        pop(tr(R.string.bossmechstars_the_doppelganger_stole_your_hp), 0xFFB0B0FF.toInt(), onMe = true)
        brain.nextSpecialIn(11f + GameRandom.nextFloat() * 2f)
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (brain.special == BossBrain.Special.SWAP) {
            hits++
            if (hits >= 2) {
                brain.cancelSpecial()
                brain.nextSpecialIn(11f + GameRandom.nextFloat() * 2f)
                brain.cue(BossBrain.Cue.SUCCESS, p.lane)
                pop(tr(R.string.bossmechstars_the_doppelganger_was_stopped), 0xFFE0E0FF.toInt())
                brain.bark(listOf(tr(R.string.bossmechstars_no_i_am_you), tr(R.string.bossmechstars_your_fate_stays_yours_for_now)).random(GameRandom))
            }
        }
        return damage
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        recent.add(spell)
        if (recent.size > 4) recent.removeAt(0)
    }

    override fun reset() { super.reset(); recent.clear(); hits = 0 }

    companion object {
        const val SWAP_TIME = 3f
        const val STEAL = 15f
    }
}

/** 52. Every attack echoes a moment later; aging shrinks your mana until ice freezes his clock. */
class ChronomancerMech(b: BossBrain) : ExpansionMech(b) {
    /** The player's mana pool is shrunk. */
    var aged = false
        private set
    private var baseMax = 0f
    private var frozen = 0f
    override val defends get() = frozen <= 0f
    override val defenseChance get() = 0.14f
    override fun cadence() = 3.2f to 3.8f
    override fun firstSpecial() = 9f
    override fun chooseAttack(): Spell? = if (frozen > 0f) null else Spell.FIREBALL
    override fun fire(s: Spell) {
        brain.cast(Spell.FIREBALL, 9f, 1.4f, ShotKind.TIME_ECHO)
        brain.later(ECHO_DELAY) { if (frozen <= 0f) brain.cast(Spell.FIREBALL, ECHO_DAMAGE, 1.4f, ShotKind.TIME_ECHO, mana = 0f) }
    }

    override fun startSpecial(): Boolean {
        if (aged || frozen > 0f) { brain.nextSpecialIn(3f); return false }
        brain.beginSpecial(BossBrain.Special.AGE, 1.0f, tr(R.string.bossmechstars_the_chronomancer_ages_your_time))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        aged = true
        baseMax = me.maxMana
        me.maxMana = baseMax * AGED_K
        me.mana = min(me.mana, me.maxMana)
        brain.warn(tr(R.string.bossmechstars_your_mana_pool_shrank_an_ice_shard_w), 2.5f)
        brain.bark(listOf(tr(R.string.bossmechstars_tick_tick_tick_your_time_is_running), tr(R.string.bossmechstars_how_many_years_have_passed_a_hundred)).random(GameRandom))
        brain.nextSpecialIn(12f + GameRandom.nextFloat() * 2f)
    }

    private fun restore() {
        if (!aged) return
        aged = false
        me.maxMana = baseMax
    }

    override fun update(dt: Float) { frozen = max(0f, frozen - dt) }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (!p.has(Spell.ICE) && p.spell.element != Element.ICE) return damage
        if (aged) {
            restore()
            frozen = FREEZE_TIME
            brain.cue(BossBrain.Cue.SUCCESS, p.lane)
            pop(tr(R.string.bossmechstars_the_clock_froze_the_mana_is_back), 0xFFB8F8FF.toInt())
            brain.bark(tr(R.string.bossmechstars_the_clock_stopped))
        }
        return damage
    }

    override fun counterSpell(): Spell? = if (aged) Spell.ICE else null

    override fun reset() { restore(); super.reset(); frozen = 0f }

    companion object {
        const val ECHO_DELAY = 1.5f
        const val ECHO_DAMAGE = 5.5f
        const val AGED_K = 0.6f
        const val FREEZE_TIME = 2.5f
    }
}

/** 53. Heats up until it goes supernova; ice cools it. A blocked supernova makes it collapse. */
class NewbornStarMech(b: BossBrain) : ExpansionMech(b) {
    /** 0..1 heat. */
    var heat = 0.1f
        private set
    private var novaId = -1
    override val defenseChance get() = 0.14f
    override fun cadence() = 2.8f to 3.4f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 9f * (1f + HEAT_POWER * heat), 1.3f, ShotKind.STAR) }

    override fun update(dt: Float) {
        if (engine.phase.value != Phase.FIGHT) return
        heat = min(1f, heat + HEAT_RISE * dt)
        if (heat >= 1f && brain.special == null) {
            brain.beginSpecial(BossBrain.Special.SUPERNOVA, 1.6f, tr(R.string.bossmechstars_the_star_is_about_to_explode_raise_a))
            brain.bark(listOf(tr(R.string.bossmechstars_i_m_glowing_too_much), tr(R.string.bossmechstars_behold_the_light_of_creation)).random(GameRandom))
        }
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        novaId = brain.cast(Spell.FIREBALL, NOVA_DAMAGE, 0.8f, ShotKind.STAR, curve = 0f, mana = 0f)?.id ?: -1
        heat = 0.15f
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        if (spell.element != Element.ICE && spell.element2 != Element.ICE) return
        if (heat > 0.3f) {
            brain.cue(BossBrain.Cue.SUCCESS)
            pop(tr(R.string.bossmechstars_the_star_cooled_down), 0xFFB8F8FF.toInt())
        }
        heat = max(0f, heat - ICE_COOL)
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (p.id != novaId || outcome != Outcome.BLOCK) return
        engine.damageBoss(COLLAPSE_DAMAGE)
        brain.cue(BossBrain.Cue.DAZED, 0f, COLLAPSE_DAMAGE)
        pop(tr(R.string.bossmechstars_the_star_collapsed_into_itself), 0xFFFFF0A0.toInt())
    }

    override fun counterSpell(): Spell? = if (heat > 0.65f) Spell.ICE else null

    override fun reset() { super.reset(); heat = 0.1f; novaId = -1 }

    companion object {
        const val HEAT_RISE = 0.055f
        const val HEAT_POWER = 0.4f
        const val ICE_COOL = 0.25f
        const val NOVA_DAMAGE = 22f
        const val COLLAPSE_DAMAGE = 25f
    }
}

/**
 * 54. The final boss, five phases: it swallows ordinary spells (combos get through), darkness and
 * copies, decrees that lock your favorite spell, a pull that drags your spells back, and the end,
 * where both of you fade away.
 */
class VoidMech(b: BossBrain) : PhasedMech(b, listOf(P2, P3, P4, P5)) {
    private val recent = ArrayList<Spell>()
    private var tick = 1f
    override val defenseChance get() = if (stage == 2) 0.1f else 0.16f
    override fun cadence() = when (stage) {
        1 -> 2.8f to 3.4f
        2 -> 2.4f to 3.0f
        3 -> 2.6f to 3.2f
        4 -> 2.5f to 3.1f
        else -> 2.0f to 2.5f
    }
    override fun drawTime() = if (stage == 5) 0.45f else 0.6f
    override fun firstSpecial() = 999f
    override fun chooseAttack(): Spell = when {
        stage >= 4 && GameRandom.nextFloat() < 0.3f -> Spell.LIGHTNING
        else -> Spell.FIREBALL
    }
    override fun fire(s: Spell) {
        if (s == Spell.LIGHTNING) brain.cast(Spell.LIGHTNING, 7f, 0.7f, lane = brain.randomLane())
        else brain.cast(Spell.FIREBALL, if (stage == 5) 9.5f else 12f, 1.4f, ShotKind.VOID, lane = brain.randomLane())
    }

    override fun onPhase(n: Int) {
        when (n) {
            2 -> {
                brain.bark(tr(R.string.bossmechstars_light_there_s_no_such_thing_only_dar))
                brain.warn(tr(R.string.bossmechstars_phase_2_darkness_and_three_figures_a), 2.5f)
                brain.split(3)
                brain.nextSpecialIn(13f)
            }
            3 -> {
                brain.figures.clear()
                brain.bark(tr(R.string.bossmechstars_your_spells_they_re_mine_now))
                brain.warn(tr(R.string.bossmechstars_phase_3_the_void_locks_your_favorite), 2.5f)
                brain.nextSpecialIn(3f)
            }
            4 -> {
                brain.bark(tr(R.string.bossmechstars_everything_falls_inward_everything_r))
                brain.warn(tr(R.string.bossmechstars_phase_4_the_void_pulls_spells_don_t), 2.5f)
                brain.nextSpecialIn(4f)
            }
            else -> {
                brain.bark(tr(R.string.bossmechstars_this_is_the_end_for_both_of_us))
                brain.warn(tr(R.string.bossmechstars_final_phase_you_re_both_melting_atta), 3f)
                brain.nextSpecialIn(999f)
            }
        }
    }

    override fun startSpecial(): Boolean = when (stage) {
        2 -> { brain.beginSpecial(BossBrain.Special.SPLIT, 0.9f, tr(R.string.bossmechstars_the_void_splits_again)); true }
        3 -> {
            val fav = recent.filter { it.isProjectile }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            if (fav == null) { brain.nextSpecialIn(3f); false } else {
                lockedSpell = fav
                brain.beginSpecial(BossBrain.Special.DECREE, 1.0f, tr(R.string.bossmechstars_the_void_swallows_your_x, fav.hebrewName))
                true
            }
        }
        4 -> {
            brain.beginSpecial(BossBrain.Special.VOID_PULL, PULL_CHARGE, tr(R.string.bossmechstars_the_void_pulls_the_spells_back_stop))
            brain.bark(listOf(tr(R.string.bossmechstars_come_to_me), tr(R.string.bossmechstars_nothing_escapes_the_void)).random(GameRandom))
            true
        }
        else -> false
    }

    private var lockedSpell: Spell? = null

    override fun releaseSpecial(sp: BossBrain.Special) {
        when (sp) {
            BossBrain.Special.SPLIT -> { brain.split(3); brain.nextSpecialIn(13f) }
            BossBrain.Special.DECREE -> {
                lockedSpell?.let { engine.sealSpell(Side.ME, it, LOCK_TIME); brain.cue(BossBrain.Cue.SEALED) }
                recent.clear()
                brain.nextSpecialIn(LOCK_TIME + 4f)
            }
            BossBrain.Special.VOID_PULL -> {
                val mine = engine.projectiles.filter { it.from == Side.ME && it.targetId < 0 && it.progress > 0.2f && it.kind != ShotKind.LEGENDARY }
                var n = 0
                for (p in mine) if (engine.stealProjectile(p, 1.0f) != null) n++
                if (n > 0) brain.cue(BossBrain.Cue.SPELLS_GRABBED, 0f, n.toFloat())
                brain.nextSpecialIn(7f + GameRandom.nextFloat() * 2f)
            }
            else -> Unit
        }
    }

    override fun update(dt: Float) {
        val dark = if (stage == 2) 1f else 0f
        v.darkness += (dark - v.darkness) * min(1f, dt * 1.5f)
        if (stage == 2) {
            shimmer(2.6f, 0.9f)
            if (brain.figures.count { it.alive } <= 1 && brain.special == null && brain.figures.isNotEmpty()) brain.specialWithin(3f)
        }
        if (stage == 3 && engine.phase.value == Phase.FIGHT) engine.drainMana(Side.ME, DRAIN * dt)
        if (stage == 5) {
            tick -= dt
            if (tick <= 0f) {
                tick += 1f
                engine.bossDot(Side.ME, FADE_ME * brain.damageK)
                engine.damageBoss(FADE_VOID)
            }
        }
        checkPhase()
    }

    override fun onPlayerHit(p: Projectile): Outcome? = if (stage == 2) hitFigures(p) else null

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (stage != 1 || p.combo != null || p.dual || p.kind == ShotKind.LEGENDARY) return damage
        brain.cue(BossBrain.Cue.RESISTED, p.lane, damage * SWALLOW_K)
        return damage * SWALLOW_K
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        recent.add(spell)
        if (recent.size > 6) recent.removeAt(0)
    }

    override fun holdFire() = brain.special == BossBrain.Special.VOID_PULL

    override fun preventKnockout(): Boolean = false

    override fun reset() {
        super.reset()
        recent.clear(); tick = 1f; lockedSpell = null
        v.darkness = 0f
    }

    companion object {
        const val P2 = 0.8f
        const val P3 = 0.6f
        const val P4 = 0.4f
        const val P5 = 0.2f
        const val SWALLOW_K = 0.45f
        const val LOCK_TIME = 6f
        const val DRAIN = 1f
        const val PULL_CHARGE = 1.6f
        const val FADE_ME = 1f
        const val FADE_VOID = 3f
    }
}
