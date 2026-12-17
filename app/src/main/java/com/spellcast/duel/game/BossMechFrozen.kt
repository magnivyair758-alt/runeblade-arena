package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ----------------------------------------------------------------------
// Chapter 3: the Frozen Kingdom
// ----------------------------------------------------------------------

/**
 * 13. Slow, huge, telegraphed attacks. A shield raised at the last moment (a perfect block)
 * stuns him and he takes extra damage; a shield raised too early lets half the avalanche through.
 */
class SnowGiantMech(b: BossBrain) : BossMech(b) {
    private var lastShieldAt = -10f
    override val defenseChance get() = 0.06f
    override fun cadence() = 2.9f to 3.6f
    override fun drawTime() = 1.3f
    override fun firstSpecial() = 10f
    override fun chooseAttack(): Spell? = if (v.stagger > 0f) null else Spell.FIREBALL
    override fun fire(s: Spell) {
        brain.cast(Spell.FIREBALL, BOULDER_DAMAGE, BOULDER_TRAVEL, ShotKind.BOULDER, curve = (GameRandom.nextFloat() - 0.5f) * 0.6f, mana = 20f)
    }

    override fun startSpecial(): Boolean {
        if (v.stagger > 0f) { brain.specialWithin(v.stagger + 1f); return false }
        brain.beginSpecial(BossBrain.Special.AVALANCHE, AVALANCHE_CHARGE, tr(R.string.bossmechfrozen_the_giant_lifts_a_huge_snowball_rais))
        brain.bark(listOf(tr(R.string.bossmechfrozen_i_ll_bury_you_in_snow), tr(R.string.bossmechfrozen_avalanche), tr(R.string.bossmechfrozen_ho_ho_hooo)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.cast(Spell.FIREBALL, AVALANCHE_DAMAGE, AVALANCHE_TRAVEL, ShotKind.AVALANCHE, curve = 0f, mana = 30f)
        brain.nextSpecialIn(13f + GameRandom.nextFloat() * 3f)
    }

    override fun update(dt: Float) { v.stagger = max(0f, v.stagger - dt) }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        if (spell == Spell.SHIELD) lastShieldAt = brain.fightTime
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (p.kind != ShotKind.BOULDER && p.kind != ShotKind.AVALANCHE) return
        if (outcome != Outcome.BLOCK) return
        if (brain.fightTime - lastShieldAt <= PERFECT_WINDOW) {
            v.stagger = STAGGER_TIME
            brain.delayAttack(STAGGER_TIME + 0.6f)
            brain.cue(BossBrain.Cue.STAGGER)
            brain.bark(listOf(tr(R.string.bossmechfrozen_oof_my_head), tr(R.string.bossmechfrozen_how_did_you_do_that)).random(GameRandom))
        } else if (p.kind == ShotKind.AVALANCHE) {
            // Too early: the shield cracks and half of the snow gets through.
            val through = AVALANCHE_DAMAGE * brain.damageK * EARLY_PIERCE
            engine.bossDot(Side.ME, through)
            brain.cue(BossBrain.Cue.EARLY_BLOCK, 0f, through)
        }
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float = if (v.stagger > 0f) damage * STAGGER_K else damage

    override fun reset() { lastShieldAt = -10f }

    companion object {
        const val BOULDER_DAMAGE = 20f
        const val BOULDER_TRAVEL = 2.0f
        const val AVALANCHE_CHARGE = 2.4f
        const val AVALANCHE_DAMAGE = 26f
        const val AVALANCHE_TRAVEL = 1.0f
        /** A shield raised this close to the impact is perfect. */
        const val PERFECT_WINDOW = 0.8f
        const val STAGGER_TIME = 2.5f
        const val STAGGER_K = 1.4f
        const val EARLY_PIERCE = 0.5f
    }
}

/**
 * 14. Gusts of wind push the player's spells sideways (the direction is shown first). Draw
 * upwind so the wind carries the spell into him, or use the fast lightning.
 */
class StormSpiritMech(b: BossBrain) : BossMech(b) {
    private var gustLeft = 0f
    private var dir = 0f
    override val freeAim get() = true
    override val defenseChance get() = 0.14f
    override fun cadence() = if (gustLeft > 0f) 2.4f to 3.0f else 2.8f to 3.4f
    override fun drawTime() = 0.5f
    override fun firstSpecial() = 5f
    override fun chooseAttack(): Spell = if (GameRandom.nextFloat() < 0.4f) Spell.LIGHTNING else Spell.ICE
    override fun fire(s: Spell) {
        if (s == Spell.LIGHTNING) brain.cast(Spell.LIGHTNING, 6.5f, 0.65f)
        else brain.cast(Spell.ICE, 10f, 1.4f)
    }

    override fun startSpecial(): Boolean {
        dir = if (GameRandom.nextBoolean()) 1f else -1f
        v.windComing = dir
        val text = if (dir < 0f) tr(R.string.bossmechfrozen_the_wind_blows_left_draw_on_the_righ)
        else tr(R.string.bossmechfrozen_the_wind_blows_right_draw_on_the_lef)
        brain.beginSpecial(BossBrain.Special.GUST, GUST_WARN, text)
        brain.bark(listOf(tr(R.string.bossmechfrozen_my_wind_not_yours), tr(R.string.bossmechfrozen_fly_with_the_wind), tr(R.string.bossmechfrozen_shhhh_do_you_hear_it)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        gustLeft = GUST_TIME + GameRandom.nextFloat()
        brain.nextSpecialIn(gustLeft + CALM_TIME + GameRandom.nextFloat() * 1.5f)
    }

    override fun update(dt: Float) {
        gustLeft = max(0f, gustLeft - dt)
        val target = if (gustLeft > 0f) dir else 0f
        v.wind += (target - v.wind) * min(1f, dt * 3f)
        if (brain.special != BossBrain.Special.GUST) v.windComing = 0f
        // The wind pushes the player's spells (the boss's own ride with it).
        for (p in engine.projectiles) if (p.from == Side.ME && p.targetId < 0) p.drift = v.wind * WIND_SPEED
    }

    override fun onPlayerHit(p: Projectile): Outcome? {
        if (abs(p.lane) <= HIT_HALF_WIDTH) return null
        brain.cue(BossBrain.Cue.WIND_MISS, p.lane)
        return Outcome.MISS
    }

    override fun reset() { gustLeft = 0f; dir = 0f }

    companion object {
        const val GUST_WARN = 1.4f
        const val GUST_TIME = 5.5f
        const val CALM_TIME = 3.5f
        /** Lanes per second the wind pushes a spell. */
        const val WIND_SPEED = 0.6f
        /** A spell that ends further than this from his lane misses. */
        const val HIT_HALF_WIDTH = 0.55f
    }
}

/** 15. Fast triple bites (a shield stops only one). A howl makes him frenzied; ice slows him. */
class FrostWolfMech(b: BossBrain) : BossMech(b) {
    override val defenseChance get() = 0.22f
    override fun cadence(): Pair<Float, Float> {
        val k = (if (v.frenzy > 0f) 0.6f else 1f) * (if (v.chill > 0f) 1.5f else 1f)
        return 2.8f * k to 3.4f * k
    }
    override fun drawTime() = 0.4f
    override fun firstSpecial() = 12f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) {
        val n = if (v.chill > 0f) 2 else 3
        for (i in 0 until n) brain.later(i * BITE_GAP) {
            brain.cast(Spell.FIREBALL, FANG_DAMAGE, FANG_TRAVEL, ShotKind.FANG, curve = (i - (n - 1) / 2f) * 0.6f, mana = 6f)
        }
    }

    override fun startSpecial(): Boolean {
        if (v.chill > 0f) { brain.specialWithin(v.chill + 0.5f); return false }
        brain.beginSpecial(BossBrain.Special.HOWL, 1.2f, tr(R.string.bossmechfrozen_the_wolf_howls_he_s_about_to_go_wild))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        v.frenzy = FRENZY_TIME
        brain.bark(tr(R.string.bossmechfrozen_awoooooo))
        brain.nextSpecialIn(14f + GameRandom.nextFloat() * 3f)
    }

    override fun update(dt: Float) {
        v.frenzy = max(0f, v.frenzy - dt)
        v.chill = max(0f, v.chill - dt)
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (p.has(Spell.ICE)) {
            if (v.chill <= 0f) brain.cue(BossBrain.Cue.CHILLED, p.lane)
            v.chill = CHILL_TIME
            v.frenzy = 0f
        }
        return damage
    }

    companion object {
        const val FANG_DAMAGE = 4.4f
        const val FANG_TRAVEL = 0.85f
        const val BITE_GAP = 0.2f
        const val FRENZY_TIME = 5f
        const val CHILL_TIME = 5f
    }
}

/** 16. Aims a frost orb at one of your spells: if it hits, that spell is frozen for 8 seconds. */
class IceQueenMech(b: BossBrain) : BossMech(b) {
    private val used = IntArray(Spell.entries.size)
    private val orbTargets = HashMap<Int, Spell>()
    private var aiming: Spell = Spell.FIREBALL
    override fun cadence() = 3.0f to 3.6f
    override fun firstSpecial() = 8f
    override fun chooseAttack() = Spell.ICE
    override fun fire(s: Spell) {
        if (GameRandom.nextFloat() < 0.3f) {
            for (i in 0 until 2) brain.later(i * 0.3f) { brain.cast(Spell.ICE, 4f, 1.4f, curve = (i - 0.5f) * 0.8f, mana = 8f) }
        } else brain.cast(Spell.ICE, 7f, 1.4f)
    }

    /** The spell the player relies on most (that isn't frozen already). */
    private fun pickTarget(): Spell {
        val candidates = Spell.entries.filter { it != Spell.SHIELD && !me.isSealed(it) }
        return candidates.maxByOrNull { used[it.ordinal] * 10 + (if (it == me.lastSpell) 5 else 0) }
            ?.takeIf { used[it.ordinal] > 0 } ?: Spell.FIREBALL
    }

    override fun startSpecial(): Boolean {
        aiming = pickTarget()
        brain.beginSpecial(BossBrain.Special.SEAL, SEAL_CHARGE, tr(R.string.bossmechfrozen_the_ice_queen_is_aiming_at_your_x_ra, aiming.hebrewName))
        brain.bark(listOf(tr(R.string.bossmechfrozen_this_you_won_t_need_anymore), tr(R.string.bossmechfrozen_this_spell_is_mine_now), tr(R.string.bossmechfrozen_freeze)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.cast(Spell.ICE, ORB_DAMAGE, ORB_TRAVEL, ShotKind.FROST_ORB, curve = 0f, mana = 25f)?.let { orbTargets[it.id] = aiming }
        brain.nextSpecialIn(11f + GameRandom.nextFloat() * 3f)
    }

    /** The spell the orb being charged now is aimed at (shown on screen). */
    val target: Spell get() = aiming

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) { used[spell.ordinal]++ }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        val s = orbTargets.remove(p.id) ?: return
        if (outcome != Outcome.HIT && outcome != Outcome.PIERCE) return
        engine.sealSpell(Side.ME, s, SEAL_TIME)
        brain.cue(BossBrain.Cue.SEALED, 0f, s.ordinal.toFloat())
    }

    override fun reset() { used.fill(0); orbTargets.clear() }

    companion object {
        const val SEAL_CHARGE = 1.6f
        const val ORB_DAMAGE = 4f
        const val ORB_TRAVEL = 1.5f
        const val SEAL_TIME = 8f
    }
}

/**
 * 17. Ice armor: every spell does only 30% damage, except fire and meteor. Every so often he
 * freezes himself whole again (heals) unless fire hits him during the ritual.
 */
class IceGolemMech(b: BossBrain) : BossMech(b) {
    override val defenseChance get() = 0.1f
    override fun cadence() = 3.2f to 3.9f
    override fun drawTime() = 0.8f
    override fun firstSpecial() = 12f
    override fun chooseAttack() = Spell.ICE
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, PUNCH_DAMAGE, 1.5f, ShotKind.BOULDER, mana = 20f) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.THAW, REGROW_CHARGE, tr(R.string.bossmechfrozen_the_golem_refreezes_itself_hit_it_wi))
        brain.bark(listOf(tr(R.string.bossmechfrozen_the_ice_renews), tr(R.string.bossmechfrozen_i_am_unbreakable)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        engine.healFoe(REGROW_HEAL)
        brain.nextSpecialIn(13f + GameRandom.nextFloat() * 3f)
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        val fire = p.has(Spell.FIREBALL) || p.has(Spell.METEOR)
        if (!fire) {
            brain.cue(BossBrain.Cue.ARMOR, p.lane)
            return damage * ARMOR_K
        }
        if (brain.special == BossBrain.Special.THAW) {
            brain.cancelSpecial()
            brain.nextSpecialIn(12f + GameRandom.nextFloat() * 3f)
            brain.cue(BossBrain.Cue.ARMOR_BROKEN, p.lane)
            brain.bark(tr(R.string.bossmechfrozen_no_the_fire_is_melting_me))
        }
        return damage * FIRE_K
    }

    companion object {
        const val PUNCH_DAMAGE = 15f
        const val ARMOR_K = 0.25f
        const val FIRE_K = 1f
        const val REGROW_CHARGE = 2.4f
        const val REGROW_HEAL = 30f
    }
}

/**
 * 18. Chapter 3 final, three phases. Two tentacles protect the body: spells at the body pass
 * harmlessly until both are destroyed. Then the body is exposed (frozen waves), and below a
 * third of its HP new tentacles rise and it gets faster.
 */
class KrakenMech(b: BossBrain) : BossMech(b) {
    private var stage = 1
    private var started = false
    override val phase get() = stage
    override val phaseMarkers get() = listOf(P2, P3)
    override val defenseChance get() = if (v.tentacles.any { it.alive }) 0.08f else 0.16f

    override fun cadence() = when (stage) {
        1 -> 2.9f to 3.5f
        2 -> 2.6f to 3.1f
        else -> 2.3f to 2.8f
    }
    override fun drawTime() = 0.55f
    override fun firstSpecial() = 999f
    override fun chooseAttack() = Spell.ICE

    override fun fire(s: Spell) {
        val t = v.tentacles.filter { it.alive }.randomOrNull()
        if (t != null) {
            t.raise = 1f
            brain.cast(Spell.FIREBALL, TENTACLE_DAMAGE, 1.2f, ShotKind.TENTACLE, lane = t.lane, mana = 15f)
        } else {
            brain.cast(Spell.FIREBALL, if (stage == 3) 9f else 8.5f, 1.3f, ShotKind.FROST_ORB)
        }
    }

    override fun aimLanes(): List<Float> = v.tentacles.filter { it.alive }.map { it.lane } + 0f

    private fun tentacleAt(lane: Float) = v.tentacles.firstOrNull { it.alive && abs(it.lane - lane) < 0.5f }

    private fun grow(each: Float) {
        v.tentacles.clear()
        for (l in listOf(-1f, 1f)) v.tentacles.add(Tentacle(l, foe.maxHp * each))
        brain.cue(BossBrain.Cue.TENTACLES_RISE)
    }

    override fun update(dt: Float) {
        if (!started) { started = true; grow(TENTACLE_HP_1) }
        for (t in v.tentacles) {
            t.appear = min(1f, t.appear + dt * 1.5f)
            t.hitFlash = max(0f, t.hitFlash - dt * 3f)
            t.raise = max(0f, t.raise - dt * 1.5f)
            if (!t.alive) t.pop = min(1f, t.pop + dt * 1.2f)
        }
        v.tentacles.removeAll { !it.alive && it.pop >= 1f }
        val guarded = v.tentacles.any { it.alive }
        // While the body is guarded only the tentacles can lose HP for it (burns don't count).
        if (guarded) {
            val floor = v.tentacles.filter { it.alive }.sumOf { it.hp.toDouble() }.toFloat() + bodyFloor()
            if (foe.hp < floor) foe.hp = floor
        }
        if (stage == 1 && !guarded) {
            stage = 2
            brain.cancelSpecial()
            brain.cue(BossBrain.Cue.PHASE, 0f, 2f)
            brain.bark(tr(R.string.bossmechfrozen_my_tentacles_now_meet_the_heart_of_t))
            brain.warn(tr(R.string.bossmechfrozen_the_body_is_exposed_attack_it_watch), 2.5f)
            brain.nextSpecialIn(5f)
        } else if (stage == 2 && hpFrac < P3) {
            stage = 3
            brain.cancelSpecial()
            grow(TENTACLE_HP_3)
            brain.cue(BossBrain.Cue.PHASE, 0f, 3f)
            brain.bark(tr(R.string.bossmechfrozen_from_the_depths_of_the_ice_rise_agai))
            brain.warn(tr(R.string.bossmechfrozen_new_tentacles_destroy_them_before_th), 2.5f)
            brain.nextSpecialIn(8f)
        }
    }

    /** The HP the body keeps while tentacles guard it. */
    private fun bodyFloor() = foe.maxHp * (if (stage == 1) P2 else P3 - TENTACLE_HP_3 * 2f)

    override fun startSpecial(): Boolean {
        if (stage == 1) return false
        brain.beginSpecial(BossBrain.Special.SLAM, 2f, tr(R.string.bossmechfrozen_the_kraken_raises_a_frozen_wave_rais))
        brain.bark(listOf(tr(R.string.bossmechfrozen_drown_in_ice), tr(R.string.bossmechfrozen_the_frozen_sea_is_coming_for_you)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.cast(Spell.FIREBALL, WAVE_DAMAGE, 0.9f, ShotKind.AVALANCHE, curve = 0f, mana = 30f)
        brain.nextSpecialIn(if (stage == 3) 10f else 12f + GameRandom.nextFloat() * 2f)
    }

    override fun onPlayerHit(p: Projectile): Outcome? {
        if (tentacleAt(p.lane) != null) return null
        if (v.tentacles.any { it.alive }) {
            brain.cue(BossBrain.Cue.BODY_IMMUNE)
            return Outcome.MISS
        }
        return null
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        val t = tentacleAt(p.lane) ?: return damage
        val dealt = min(damage, t.hp)
        t.hp -= damage
        t.hitFlash = 1f
        if (!t.alive) {
            t.hp = 0f
            brain.cue(BossBrain.Cue.TENTACLE_DOWN, t.lane)
            brain.bark(listOf(tr(R.string.bossmechfrozen_one_tentacle_down_i_have_more), tr(R.string.bossmechfrozen_arrrrr)).random(GameRandom))
        } else brain.cue(BossBrain.Cue.TENTACLE_HIT, t.lane, dealt)
        return dealt
    }

    override fun reset() { stage = 1; started = false; v.tentacles.clear() }

    companion object {
        const val P2 = 0.66f
        const val P3 = 0.33f
        /** Each of the two first tentacles holds this share of the Kraken's HP (2 x 0.17 = phase 1). */
        const val TENTACLE_HP_1 = 0.17f
        const val TENTACLE_HP_3 = 0.1f
        const val TENTACLE_DAMAGE = 7f
        const val WAVE_DAMAGE = 18f
    }
}
