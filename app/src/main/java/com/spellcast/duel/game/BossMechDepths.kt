package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ----------------------------------------------------------------------
// Chapter 7: the Depths of the Sea
// ----------------------------------------------------------------------

/** 37. Her song puts your mana to sleep; lightning that hits her breaks the song. */
class SirenMech(b: BossBrain) : ExpansionMech(b) {
    /** Seconds left of the song. */
    var song = 0f
        private set
    override val defenseChance get() = 0.15f
    override fun cadence() = 2.7f to 3.3f
    override fun firstSpecial() = 7f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 10.4f, 1.5f, ShotKind.NOTE, curve = (GameRandom.nextFloat() - 0.5f) * 2f) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.SONG, 1.0f, tr(R.string.bossmechdepths_the_siren_starts_to_sing_lightning_w))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        song = SONG_TIME
        brain.bark(listOf(tr(R.string.bossmechdepths_la_la_laaa), tr(R.string.bossmechdepths_listen_just_listen)).random(GameRandom))
        brain.warn(tr(R.string.bossmechdepths_the_song_lulls_your_mana_to_sleep), 2f)
        brain.nextSpecialIn(SONG_TIME + 8f + GameRandom.nextFloat() * 2f)
    }

    override fun update(dt: Float) {
        if (song <= 0f) return
        song = max(0f, song - dt)
        // The song eats most of the player's regeneration.
        engine.drainMana(Side.ME, me.manaRegen * SONG_DRAIN * dt)
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (song > 0f && (p.has(Spell.LIGHTNING) || p.spell.element == Element.LIGHTNING)) {
            song = 0f
            brain.cue(BossBrain.Cue.SUCCESS, p.lane)
            pop(tr(R.string.bossmechdepths_the_song_was_cut_off), 0xFFE6F6FF.toInt())
            brain.bark(listOf(tr(R.string.bossmechdepths_aaah_my_voice), tr(R.string.bossmechdepths_how_dare_you_interrupt)).random(GameRandom))
        }
        return damage
    }

    override fun counterSpell(): Spell? = if (song > 0f) Spell.LIGHTNING else null

    override fun reset() { super.reset(); song = 0f }

    companion object {
        const val SONG_TIME = 6f
        const val SONG_DRAIN = 0.9f
    }
}

/** 38. Turns into a ghost now and then: spells pass through him, but healing light burns him. */
class GhostPirateMech(b: BossBrain) : ExpansionMech(b) {
    /** Seconds left in ghost form. */
    var ghost = 0f
        private set
    private var specials = 0
    override val defends get() = ghost <= 0f
    override val defenseChance get() = 0.14f
    override fun cadence() = 2.9f to 3.5f
    override fun firstSpecial() = 8f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 12f, 1.4f, ShotKind.CANNON) }

    override fun startSpecial(): Boolean {
        specials++
        if (specials % 3 == 0) {
            brain.beginSpecial(BossBrain.Special.BROADSIDE, 1.6f, tr(R.string.bossmechdepths_the_big_cannon_is_aimed_at_you_raise))
            brain.bark(listOf(tr(R.string.bossmechdepths_fire_all_cannons), tr(R.string.bossmechdepths_yo_ho_ho)).random(GameRandom))
        } else {
            brain.beginSpecial(BossBrain.Special.GHOST, 0.8f, tr(R.string.bossmechdepths_the_pirate_turns_into_a_ghost_only_h))
        }
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        if (sp == BossBrain.Special.BROADSIDE) {
            brain.cast(Spell.FIREBALL, BROADSIDE_DAMAGE, 0.9f, ShotKind.CANNON, curve = 0f, mana = 25f)
        } else {
            ghost = GHOST_TIME
            brain.bark(listOf(tr(R.string.bossmechdepths_your_spells_go_right_through_me_land), tr(R.string.bossmechdepths_you_can_t_hit_a_ghost)).random(GameRandom))
        }
        brain.nextSpecialIn(7f + GameRandom.nextFloat() * 2f)
    }

    override fun update(dt: Float) { ghost = max(0f, ghost - dt) }

    override fun onPlayerHit(p: Projectile): Outcome? {
        if (ghost <= 0f) return null
        brain.cue(BossBrain.Cue.ABSORBED, p.lane)
        return Outcome.MISS
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        if (ghost <= 0f || (spell != Spell.HEAL && spell != Spell.LIGHT_BEAM && spell != Spell.BUBBLE)) return
        val dmg = HOLY_DAMAGE * (if (spell == Spell.LIGHT_BEAM) 1.3f else 1f)
        engine.damageBoss(dmg)
        brain.cue(BossBrain.Cue.WEAK_HIT, 0f, dmg)
        pop(tr(R.string.bossmechdepths_the_light_burns_the_ghost), 0xFFFFF0A0.toInt())
        brain.bark(listOf(tr(R.string.bossmechdepths_arrrgh_the_light), tr(R.string.bossmechdepths_it_burns)).random(GameRandom))
    }

    override fun holdFire() = ghost > 0f
    override fun counterSpell(): Spell? = if (ghost > 0f) Spell.HEAL else null

    override fun reset() { super.reset(); ghost = 0f; specials = 0 }
    override val hiddenLeft: Float get() = ghost
    override fun reveal() { ghost = 0f }

    companion object {
        const val GHOST_TIME = 5.5f
        const val HOLY_DAMAGE = 10f
        const val BROADSIDE_DAMAGE = 16f
    }
}

/** 39. Stinging bolts stun you; lightning only charges her up (heals her). Shield her pulses. */
class JellyfishMech(b: BossBrain) : ExpansionMech(b) {
    override val defenseChance get() = 0.15f
    override fun cadence() = 2.8f to 3.4f
    override fun firstSpecial() = 10f
    override fun chooseAttack() = Spell.LIGHTNING
    override fun fire(s: Spell) { brain.cast(Spell.LIGHTNING, 7f, 1.2f, ShotKind.JOLT, curve = (GameRandom.nextFloat() - 0.5f) * 1.6f) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.PULSE, 1.4f, tr(R.string.bossmechdepths_the_jellyfish_pulses_raise_a_shield))
        brain.bark(listOf(tr(R.string.bossmechdepths_zzzzap), tr(R.string.bossmechdepths_feel_the_current)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.cast(Spell.LIGHTNING, PULSE_DAMAGE, 0.7f, ShotKind.JOLT, curve = 0f, mana = 22f)
        brain.nextSpecialIn(11f + GameRandom.nextFloat() * 2f)
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (!p.has(Spell.LIGHTNING) && p.spell.element != Element.LIGHTNING) return damage
        val heal = damage * ABSORB
        engine.healFoe(heal)
        brain.cue(BossBrain.Cue.ABSORBED, p.lane, heal)
        pop(tr(R.string.bossmechdepths_lightning_charges_her), 0xFFE08AFF.toInt())
        return 0f
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (p.kind != ShotKind.JOLT || outcome != Outcome.HIT) return
        engine.bossStun(Side.ME, STUN)
    }

    override fun avoid(): Set<Spell> = setOf(Spell.LIGHTNING)

    companion object {
        const val PULSE_DAMAGE = 13f
        const val STUN = 0.9f
        const val ABSORB = 0.6f
    }
}

/** 40. His shell shrugs off spells unless it's open: right when he attacks, or cracked by a blocked claw smash. */
class CrabKingMech(b: BossBrain) : ExpansionMech(b) {
    private var openT = 0f
    /** Seconds the shell stays cracked after a blocked smash. */
    var cracked = 0f
        private set
    /** The shell is open (spells hit fully). */
    val open: Boolean get() = cracked > 0f || openT > 0f || foe.drawing != null || brain.special == BossBrain.Special.CLAW_SMASH
    override val defenseChance get() = 0.08f
    override fun cadence() = 2.8f to 3.3f
    override fun drawTime() = 0.75f
    override fun firstSpecial() = 10f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) {
        brain.cast(Spell.FIREBALL, 9.5f, 1.4f, ShotKind.TIDE)
        openT = OPEN_AFTER
    }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.CLAW_SMASH, 1.5f, tr(R.string.bossmechdepths_pincer_strike_block_it_with_a_shield))
        brain.bark(listOf(tr(R.string.bossmechdepths_my_pincer_will_crush_you), tr(R.string.bossmechdepths_crack)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.cast(Spell.FIREBALL, SMASH_DAMAGE, 0.8f, ShotKind.CLAW, curve = 0f, mana = 20f)
        openT = OPEN_AFTER
        brain.nextSpecialIn(11f + GameRandom.nextFloat() * 2f)
    }

    override fun update(dt: Float) {
        openT = max(0f, openT - dt)
        cracked = max(0f, cracked - dt)
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float = when {
        cracked > 0f -> { brain.cue(BossBrain.Cue.WEAK_HIT, p.lane, damage * (CRACK_K - 1f)); damage * CRACK_K }
        open -> damage
        else -> { brain.cue(BossBrain.Cue.RESISTED, p.lane, damage * SHELL_K); damage * SHELL_K }
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (p.kind != ShotKind.CLAW || outcome != Outcome.BLOCK) return
        cracked = CRACK_TIME
        brain.cue(BossBrain.Cue.DAZED)
        pop(tr(R.string.bossmechdepths_the_armor_cracked_attack), 0xFFFFC0A0.toInt())
        brain.bark(listOf(tr(R.string.bossmechdepths_my_shell), tr(R.string.bossmechdepths_no_not_now)).random(GameRandom))
    }

    override fun holdFire() = !open

    override fun reset() { super.reset(); openT = 0f; cracked = 0f }

    companion object {
        const val OPEN_AFTER = 1.6f
        const val CRACK_TIME = 4f
        const val SHELL_K = 0.25f
        const val CRACK_K = 1.3f
        const val SMASH_DAMAGE = 15f
    }
}

/** 41. The tide keeps rising: it weakens your spells and strengthens hers. Ice freezes it; at the top she swallows your spells. */
class MaelstromMech(b: BossBrain) : ExpansionMech(b) {
    /** 0..1 tide level. */
    var tide = 0.2f
        private set
    private var warned = false
    override val defenseChance get() = 0.14f
    override fun cadence() = 2.8f to 3.4f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 8f * (1f + TIDE_POWER * tide), 1.4f, ShotKind.TIDE, curve = (GameRandom.nextFloat() - 0.5f) * 2.2f) }

    override fun update(dt: Float) {
        tide = min(1f, tide + TIDE_RISE * dt * (if (hpFrac < 0.5f) 1.2f else 1f))
        if (!warned && tide > 0.6f) {
            warned = true
            brain.warn(tr(R.string.bossmechdepths_the_tide_is_rising_an_ice_shard_will), 2.2f)
        }
        if (tide < 0.4f) warned = false
        if (tide >= 1f && brain.special == null) {
            brain.beginSpecial(BossBrain.Special.WHIRL, 1.2f, tr(R.string.bossmechdepths_the_maelstrom_sucks_in_your_spells))
            brain.bark(listOf(tr(R.string.bossmechdepths_everything_is_swallowed), tr(R.string.bossmechdepths_swirrrrl)).random(GameRandom))
        }
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        val mine = engine.projectiles.filter { it.from == Side.ME && it.targetId < 0 && it.kind != ShotKind.LEGENDARY }
        var n = 0
        for (p in mine) if (engine.stealProjectile(p, 1.1f) != null) n++
        if (n > 0) brain.cue(BossBrain.Cue.SPELLS_GRABBED, 0f, n.toFloat())
        brain.cast(Spell.FIREBALL, WHIRL_DAMAGE, 1.0f, ShotKind.TIDE, curve = 0f, mana = 15f)
        tide = 0.5f
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        val k = 1f - TIDE_SHIELD * tide
        if (tide > 0.5f) brain.cue(BossBrain.Cue.RESISTED, p.lane, damage * k)
        return damage * k
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        if (spell.element != Element.ICE && spell.element2 != Element.ICE) return
        val before = tide
        tide = max(0f, tide - ICE_FREEZE)
        if (before > 0.3f) {
            brain.cue(BossBrain.Cue.SUCCESS)
            pop(tr(R.string.bossmechdepths_the_tide_froze), 0xFFB8F8FF.toInt())
        }
    }

    override fun counterSpell(): Spell? = if (tide > 0.5f) Spell.ICE else null

    override fun reset() { super.reset(); tide = 0.2f; warned = false }

    companion object {
        const val TIDE_RISE = 0.055f
        const val TIDE_POWER = 0.6f
        const val TIDE_SHIELD = 0.5f
        const val ICE_FREEZE = 0.4f
        const val WHIRL_DAMAGE = 10f
    }
}

/**
 * 42. Chapter 7 final, three phases: dives out of reach and bursts up with a bite; a tidal wave
 * that leaves him dazed when blocked; then both, faster.
 */
class LeviathanMech(b: BossBrain) : PhasedMech(b, listOf(P2, P3)) {
    /** Seconds left under the water (can't be hit). */
    var submerged = 0f
        private set
    /** Seconds he is dazed after a blocked wave (takes more damage). */
    var dazed = 0f
        private set
    private var flip = false
    private var waveId = -1
    override val defends get() = submerged <= 0f
    override val defenseChance get() = 0.14f
    override fun cadence() = when (stage) {
        1 -> 2.9f to 3.5f
        2 -> 2.6f to 3.2f
        else -> 2.3f to 2.8f
    }
    override fun firstSpecial() = 7f
    override fun chooseAttack(): Spell? = if (submerged > 0f) null else Spell.FIREBALL
    override fun fire(s: Spell) {
        brain.cast(Spell.FIREBALL, 10f, 1.4f, ShotKind.TIDE)
        if (stage == 3) brain.later(0.35f) { brain.cast(Spell.FIREBALL, 4f, 1.3f, ShotKind.TIDE, mana = 6f) }
    }

    override fun onPhase(n: Int) {
        submerged = 0f
        if (n == 2) {
            brain.bark(tr(R.string.bossmechdepths_the_sea_itself_will_rise_against_you))
            brain.warn(tr(R.string.bossmechdepths_phase_2_giant_waves_block_them), 2.5f)
            brain.nextSpecialIn(4f)
        } else {
            brain.bark(tr(R.string.bossmechdepths_enough_the_depths_will_swallow_you))
            brain.warn(tr(R.string.bossmechdepths_final_phase_dives_and_waves), 2.5f)
            brain.nextSpecialIn(4f)
        }
    }

    override fun startSpecial(): Boolean {
        val dive = when (stage) {
            1 -> true
            2 -> false
            else -> { flip = !flip; flip }
        }
        if (dive) {
            brain.beginSpecial(BossBrain.Special.SUBMERGE, 0.8f, tr(R.string.bossmechdepths_the_leviathan_dives_into_the_deep))
        } else {
            brain.beginSpecial(BossBrain.Special.TIDAL, 1.7f, tr(R.string.bossmechdepths_a_giant_wave_is_coming_raise_a_shiel))
            brain.bark(listOf(tr(R.string.bossmechdepths_the_wave_will_bury_you), tr(R.string.bossmechdepths_rrrrooooaaar)).random(GameRandom))
        }
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        when (sp) {
            BossBrain.Special.SUBMERGE -> {
                submerged = DIVE_TIME
                brain.cue(BossBrain.Cue.SUBMERGED)
                brain.nextSpecialIn(DIVE_TIME + 9f + GameRandom.nextFloat() * 2f)
            }
            BossBrain.Special.DEEP_BITE -> {
                brain.cast(Spell.FIREBALL, BITE_DAMAGE, 0.6f, ShotKind.CLAW, curve = 0f, mana = 15f)
            }
            BossBrain.Special.TIDAL -> {
                waveId = brain.cast(Spell.FIREBALL, WAVE_DAMAGE, 1.0f, ShotKind.TIDE, curve = 0f, mana = 25f)?.id ?: -1
                brain.nextSpecialIn(if (stage == 3) 7f else 10f + GameRandom.nextFloat() * 2f)
            }
            else -> Unit
        }
    }

    override fun update(dt: Float) {
        dazed = max(0f, dazed - dt)
        if (submerged > 0f) {
            submerged -= dt
            if (submerged <= 0f) {
                submerged = 0f
                brain.cue(BossBrain.Cue.SURFACED)
                brain.beginSpecial(BossBrain.Special.DEEP_BITE, 1.2f, tr(R.string.bossmechdepths_the_leviathan_rises_beneath_you_shie))
            }
            return
        }
        checkPhase()
    }

    override fun onPlayerHit(p: Projectile): Outcome? {
        if (submerged <= 0f) return null
        brain.cue(BossBrain.Cue.ABSORBED, p.lane)
        return Outcome.MISS
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (dazed <= 0f) return damage
        brain.cue(BossBrain.Cue.WEAK_HIT, p.lane, damage * (DAZE_K - 1f))
        return damage * DAZE_K
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (p.id == waveId && outcome == Outcome.BLOCK) {
            dazed = DAZE_TIME
            brain.cue(BossBrain.Cue.DAZED)
            pop(tr(R.string.bossmechdepths_the_leviathan_is_stunned_attack), 0xFFB8F0FF.toInt())
        }
    }

    override fun holdFire() = submerged > 0f

    override fun reset() { super.reset(); submerged = 0f; dazed = 0f; flip = false }
    override val hiddenLeft: Float get() = submerged
    /** Surfaces on the next update (with its bite, as when the dive ends on its own). */
    override fun reveal() { if (submerged > 0f) submerged = 0.001f }

    companion object {
        const val P2 = 0.66f
        const val P3 = 0.33f
        const val DIVE_TIME = 3.0f
        const val BITE_DAMAGE = 12f
        const val WAVE_DAMAGE = 15f
        const val DAZE_TIME = 3.5f
        const val DAZE_K = 1.5f
    }
}
