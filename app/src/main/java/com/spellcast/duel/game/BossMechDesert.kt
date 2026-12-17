package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ----------------------------------------------------------------------
// Chapter 4: the Desert of Time
// ----------------------------------------------------------------------

/** How visible a boss shot is inside a sandstorm of strength [sand]: only close ones show. */
internal fun sandAlpha(p: Projectile, sand: Float): Float {
    if (p.from != Side.FOE || sand <= 0f) return 1f
    val near = ((p.progress - SandGuardianMech.VISIBLE_FROM) / 0.15f).coerceIn(0f, 1f)
    return 1f - sand * (1f - near)
}

/** 19. Raises sandstorms that hide his spells until they are close. */
class SandGuardianMech(b: BossBrain) : BossMech(b) {
    private var stormLeft = 0f
    override val defenseChance get() = 0.16f
    override fun cadence() = if (stormLeft > 0f) 2.3f to 2.8f else 2.6f to 3.2f
    override fun drawTime() = if (stormLeft > 0f) 0.45f else 0.6f
    override fun firstSpecial() = 6f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, if (stormLeft > 0f) 12f else 11f, 1.5f, ShotKind.SAND) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.SANDSTORM, 1.5f, tr(R.string.bossmechdesert_a_sandstorm_is_coming_his_spells_wil))
        brain.bark(listOf(tr(R.string.bossmechdesert_the_sand_sees_everything_you_nothing), tr(R.string.bossmechdesert_the_storm_is_my_home)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        stormLeft = STORM_TIME
        brain.nextSpecialIn(STORM_TIME + 5f + GameRandom.nextFloat() * 2f)
    }

    override fun update(dt: Float) {
        stormLeft = max(0f, stormLeft - dt)
        val target = if (stormLeft > 0f) 1f else 0f
        v.sand += (target - v.sand) * min(1f, dt * 2f)
    }

    override fun shotAlpha(p: Projectile) = sandAlpha(p, v.sand)

    override fun reset() { stormLeft = 0f }

    companion object {
        const val STORM_TIME = 8f
        /** Share of the flight after which a hidden spell shows. */
        const val VISIBLE_FROM = 0.62f
    }
}

/**
 * 20. Remembers your last attack spell: cast the same one again and it is thrown back at you.
 * Below half HP he remembers your last two.
 */
class MirrorDemonMech(b: BossBrain) : BossMech(b) {
    private val doomed = HashSet<Int>()
    private val recent = ArrayList<Spell>()
    private var memory = 1
    private var lastId = -1
    override fun cadence() = 2.6f to 3.2f
    override fun chooseAttack(): Spell = listOf(Spell.FIREBALL, Spell.ICE, Spell.LIGHTNING).random(GameRandom)
    override fun fire(s: Spell) = when (s) {
        Spell.LIGHTNING -> { brain.cast(s, 5.5f, 0.65f); Unit }
        Spell.ICE -> { brain.cast(s, 7.5f, 1.4f); Unit }
        else -> { brain.cast(s, 9.5f, 1.3f); Unit }
    }

    override fun update(dt: Float) {
        if (memory == 1 && hpFrac < HALF) {
            memory = 2
            v.mirrorSpells = recent.take(memory)
            brain.bark(tr(R.string.bossmechdesert_now_i_remember_two))
            brain.warn(tr(R.string.bossmechdesert_the_mirror_demon_now_remembers_your), 2.8f)
        }
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        if (p == null || !spell.isProjectile || p.id == lastId) return
        lastId = p.id // a dual cast reports both of its spells
        val cast = listOfNotNull(p.spell, p.partner)
        if (cast.any { it in v.mirrorSpells }) {
            doomed.add(p.id)
            brain.cue(BossBrain.Cue.REPEAT_REFLECT, p.lane, cast.first { it in v.mirrorSpells }.ordinal.toFloat())
        }
        for (s in cast) { recent.remove(s); recent.add(0, s) }
        v.mirrorSpells = recent.take(memory)
    }

    override fun onPlayerHit(p: Projectile): Outcome? = if (doomed.remove(p.id)) Outcome.REFLECT else null

    override fun reset() { doomed.clear(); recent.clear(); memory = 1; lastId = -1 }

    companion object { const val HALF = 0.5f }
}

/**
 * 21. Turns back time: after a 2.6 s ritual his HP returns to what it was 5 seconds before.
 * An ice spike that hits him freezes his clock and stops it.
 */
class TimeWizardMech(b: BossBrain) : BossMech(b) {
    /** (fight time, hp) samples of the last seconds. */
    private val history = ArrayDeque<Pair<Float, Float>>()
    private var sampleIn = 0f
    override val defenseChance get() = 0.15f
    override fun cadence() = 2.2f to 2.8f
    override fun firstSpecial() = 9f
    override fun chooseAttack(): Spell = if (GameRandom.nextFloat() < 0.4f) Spell.LIGHTNING else Spell.FIREBALL
    override fun fire(s: Spell) {
        if (s == Spell.LIGHTNING) brain.cast(Spell.LIGHTNING, 7f, 0.65f) else brain.cast(Spell.FIREBALL, 11f, 1.3f)
    }

    override fun update(dt: Float) {
        v.chill = max(0f, v.chill - dt)
        sampleIn -= dt
        if (sampleIn <= 0f) {
            sampleIn = 0.2f
            history.addLast(brain.fightTime to foe.hp)
            while (history.size > 2 && history.first().first < brain.fightTime - 9f) history.removeFirst()
        }
    }

    /** His HP [seconds] ago. */
    fun hpAgo(seconds: Float): Float =
        history.lastOrNull { it.first <= brain.fightTime - seconds }?.second ?: history.firstOrNull()?.second ?: foe.hp

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.REWIND, REWIND_CHARGE, tr(R.string.bossmechdesert_the_time_wizard_turns_the_clock_back))
        brain.bark(listOf(tr(R.string.bossmechdesert_tick_tock_backward), tr(R.string.bossmechdesert_what_happened_never_happened), tr(R.string.bossmechdesert_time_is_my_toy)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.nextSpecialIn(10f + GameRandom.nextFloat() * 3f)
        if (v.chill > 0f) { brain.cue(BossBrain.Cue.REWIND_BROKEN); return }
        val back = hpAgo(REWIND_SECONDS) - foe.hp
        if (back > 0.5f) {
            engine.healFoe(back)
            brain.cue(BossBrain.Cue.REWIND, 0f, back)
        }
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (!p.has(Spell.ICE)) return damage
        v.chill = CHILL_TIME
        if (brain.special == BossBrain.Special.REWIND) {
            brain.cancelSpecial()
            brain.nextSpecialIn(11f + GameRandom.nextFloat() * 3f)
            brain.cue(BossBrain.Cue.REWIND_BROKEN, p.lane)
            brain.bark(tr(R.string.bossmechdesert_the_clock_froze))
        }
        return damage
    }

    override fun reset() { history.clear(); sampleIn = 0f }

    companion object {
        const val REWIND_CHARGE = 2.6f
        const val REWIND_SECONDS = 5f
        /** An ice hit this recent also stops a rewind that is about to finish. */
        const val CHILL_TIME = 2f
    }
}

/** 22. Throws stunning bandages, and rises again once at 30% HP, faster and angrier. */
class MummyMech(b: BossBrain) : BossMech(b) {
    private val wraps = HashSet<Int>()
    override val phase get() = if (v.revived) 2 else 1

    /** True for the stunning bandage (drawn differently). */
    fun isWrap(p: Projectile) = p.id in wraps
    override val defenseChance get() = 0.12f
    override fun cadence() = if (v.revived) 2.4f to 2.9f else 3.0f to 3.6f
    override fun drawTime() = if (v.revived) 0.5f else 0.7f
    override fun firstSpecial() = 9f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, if (v.revived) 12f else 10f, 1.4f, ShotKind.SAND) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.WRAP, 1.3f, tr(R.string.bossmechdesert_the_mummy_throws_cursed_bandages_rai))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.cast(Spell.FIREBALL, 5f, 1.1f, ShotKind.SAND, curve = 0f, mana = 15f)?.let { wraps.add(it.id) }
        brain.nextSpecialIn(12f + GameRandom.nextFloat() * 3f)
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (!wraps.remove(p.id) || outcome != Outcome.HIT) return
        engine.bossStun(Side.ME, WRAP_STUN)
    }

    override fun preventKnockout(): Boolean {
        if (v.revived) return false
        v.revived = true
        foe.hp = foe.maxHp * REVIVE_HP
        brain.cancelSpecial()
        brain.delayAttack(2.2f)
        brain.specialWithin(5f)
        brain.cue(BossBrain.Cue.REVIVE)
        brain.bark(tr(R.string.bossmechdesert_a_thousand_years_in_a_tomb_and_you_t))
        brain.warn(tr(R.string.bossmechdesert_the_mummy_came_back_to_life_a_little), 2.5f)
        return true
    }

    override fun reset() { wraps.clear() }

    companion object {
        const val REVIVE_HP = 0.3f
        const val WRAP_STUN = 1.2f
    }
}

/** 23. Its stinger poisons you, and the poison keeps hurting (and grows) until you heal. */
class ScorpionMech(b: BossBrain) : BossMech(b) {
    override val defenseChance get() = 0.18f
    override fun cadence() = 2.7f to 3.3f
    override fun drawTime() = 0.5f
    override fun firstSpecial() = 7f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 8f, 1.2f, ShotKind.FANG, lane = 0f, mana = 15f) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.STING, 1.2f, tr(R.string.bossmechdesert_the_stinger_rises_raise_a_shield))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.cast(Spell.FIREBALL, STING_DAMAGE, 0.9f, ShotKind.STINGER, curve = 0f, mana = 20f)
        brain.nextSpecialIn(9f + GameRandom.nextFloat() * 2f)
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (p.kind != ShotKind.STINGER || (outcome != Outcome.HIT && outcome != Outcome.PIERCE)) return
        poisonPlayer(engine, brain)
    }

    companion object {
        const val STING_DAMAGE = 5f
        const val POISON_START = 2f
        const val POISON_STEP = 1f
        const val POISON_MAX = 4f

        /** Poisons the player, or makes the poison stronger. Healing cures it. */
        fun poisonPlayer(engine: DuelEngine, brain: BossBrain) {
            val me = engine.me
            val dps = if (me.poison > 0f) min(POISON_MAX, me.poisonDps + POISON_STEP) else POISON_START
            engine.poison(Side.ME, dps * brain.damageK)
            brain.cue(BossBrain.Cue.POISONED, 0f, dps)
        }
    }
}

/**
 * 24. Chapter 4 final, three phases: the sun (beams to shield), the curse of the sands (a
 * sandstorm hides his spells and his scarab stings poison you), then he slows your time: your
 * mana and spells crawl until an ice spike breaks the spell.
 */
class PharaohMech(b: BossBrain) : BossMech(b) {
    private var stage = 1
    private var slowLeft = 0f
    private var nextIsSlow = true
    override val phase get() = stage
    override val phaseMarkers get() = listOf(P2, P3)
    override val defenseChance get() = 0.15f

    override fun cadence(): Pair<Float, Float> {
        val k = if (slowLeft > 0f) 0.85f else 1f
        return when (stage) {
            1 -> 2.9f * k to 3.5f * k
            2 -> 2.8f * k to 3.3f * k
            else -> 2.6f * k to 3.1f * k
        }
    }
    override fun drawTime() = if (stage == 2) 0.45f else 0.6f
    override fun firstSpecial() = 8f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 9.5f, 1.4f, ShotKind.SAND) }

    override fun update(dt: Float) {
        // In phase 2 the sandstorm comes and goes (6 s on, 5 s off).
        val sandTarget = if (stage == 2 && brain.fightTime % 11f < 6f) 1f else 0f
        v.sand += (sandTarget - v.sand) * min(1f, dt * 1.5f)
        if (slowLeft > 0f) {
            slowLeft = max(0f, slowLeft - dt)
            me.slow = max(me.slow, min(slowLeft, 0.2f))
            for (p in engine.projectiles) if (p.from == Side.ME) p.slowFor = max(p.slowFor, 0.1f)
            if (slowLeft <= 0f) brain.cue(BossBrain.Cue.TIME_FREED)
        }
        v.timeSlow += ((if (slowLeft > 0f) 1f else 0f) - v.timeSlow) * min(1f, dt * 4f)
        if (stage == 1 && hpFrac < P2) {
            stage = 2
            brain.cancelSpecial()
            brain.cue(BossBrain.Cue.PHASE, 0f, 2f)
            brain.bark(tr(R.string.bossmechdesert_the_curse_of_the_sands_will_swallow))
            brain.warn(tr(R.string.bossmechdesert_curse_of_the_sands_sandstorms_and_po), 2.8f)
            brain.nextSpecialIn(5f)
        } else if (stage == 2 && hpFrac < P3) {
            stage = 3
            brain.cancelSpecial()
            brain.cue(BossBrain.Cue.PHASE, 0f, 3f)
            brain.bark(tr(R.string.bossmechdesert_time_itself_bows_to_the_pharaoh))
            brain.warn(tr(R.string.bossmechdesert_the_pharaoh_controls_time_when_your), 2.8f)
            nextIsSlow = true
            brain.nextSpecialIn(3f)
        }
    }

    override fun startSpecial(): Boolean {
        when {
            stage == 2 -> brain.beginSpecial(BossBrain.Special.STING, 1.2f, tr(R.string.bossmechdesert_a_golden_scorpion_leaps_raise_a_shie))
            stage == 3 && nextIsSlow -> {
                brain.beginSpecial(BossBrain.Special.TIME_SLOW, 1.6f, tr(R.string.bossmechdesert_the_pharaoh_stops_your_time_an_ice_s))
                brain.bark(listOf(tr(R.string.bossmechdesert_your_time_is_mine), tr(R.string.bossmechdesert_slow_slower)).random(GameRandom))
            }
            else -> {
                brain.beginSpecial(BossBrain.Special.SUNBEAM, 2f, tr(R.string.bossmechdesert_the_pharaoh_summons_the_sunbeam_rais))
                brain.bark(listOf(tr(R.string.bossmechdesert_ra_give_me_your_light), tr(R.string.bossmechdesert_the_sun_answers_me)).random(GameRandom))
            }
        }
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        when (sp) {
            BossBrain.Special.STING -> {
                brain.cast(Spell.FIREBALL, ScorpionMech.STING_DAMAGE, 0.9f, ShotKind.STINGER, curve = 0f, mana = 20f)
                brain.nextSpecialIn(9f + GameRandom.nextFloat() * 2f)
            }
            BossBrain.Special.TIME_SLOW -> {
                slowLeft = SLOW_TIME
                nextIsSlow = false
                brain.cue(BossBrain.Cue.TIME_SLOWED)
                brain.nextSpecialIn(SLOW_TIME + 4f)
            }
            else -> {
                brain.cast(Spell.FIREBALL, SUNBEAM_DAMAGE, 0.5f, ShotKind.SUNBEAM, curve = 0f, mana = 30f)
                nextIsSlow = true
                brain.nextSpecialIn(if (stage == 3) 6f else 11f + GameRandom.nextFloat() * 2f)
            }
        }
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (p.kind == ShotKind.STINGER && (outcome == Outcome.HIT || outcome == Outcome.PIERCE)) ScorpionMech.poisonPlayer(engine, brain)
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (slowLeft > 0f && p.has(Spell.ICE)) {
            slowLeft = 0f
            me.slow = 0f
            brain.cue(BossBrain.Cue.TIME_FREED, p.lane, 1f)
            brain.bark(tr(R.string.bossmechdesert_no_the_sand_flows_again))
        }
        return damage
    }

    override fun shotAlpha(p: Projectile) = sandAlpha(p, v.sand)

    override fun reset() { stage = 1; slowLeft = 0f; nextIsSlow = true }

    companion object {
        const val P2 = 0.66f
        const val P3 = 0.33f
        const val SUNBEAM_DAMAGE = 18f
        const val SLOW_TIME = 5f
    }
}
