package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ----------------------------------------------------------------------
// Chapter 5: the Gates of Chaos
// ----------------------------------------------------------------------

/**
 * 25. The ground under you turns to lava: it heats up every second and every spell you cast
 * cools it. Stop casting and it burns you. Now and then the volcano erupts (shield!).
 */
class LavaDemonMech(b: BossBrain) : BossMech(b) {
    private var tick = BURN_TICK
    private var warned = false
    override val defenseChance get() = 0.15f
    override fun cadence() = if (hpFrac < 0.5f) 2.5f to 3.0f else 2.8f to 3.4f
    override fun firstSpecial() = 9f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 9f, 1.4f, ShotKind.LAVA) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.ERUPTION, 1.6f, tr(R.string.bossmechchaos_the_volcano_erupts_raise_a_shield))
        brain.bark(listOf(tr(R.string.bossmechchaos_the_mountain_answers_me), tr(R.string.bossmechchaos_swim_in_the_lava_wizard), tr(R.string.bossmechchaos_burning_everything_is_burning)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.cast(Spell.FIREBALL, ERUPTION_DAMAGE, 0.8f, ShotKind.LAVA, curve = 0f, mana = 30f)
        v.heat = min(1f, v.heat + 0.2f)
        brain.nextSpecialIn(12f + GameRandom.nextFloat() * 2f)
    }

    override fun update(dt: Float) {
        val rise = HEAT_RISE * (if (hpFrac < 0.5f) 1.25f else 1f)
        v.heat = min(1f, v.heat + rise * dt)
        if (v.heat > BURN_FROM) {
            tick -= dt
            if (tick <= 0f) {
                tick += BURN_TICK
                val k = (v.heat - BURN_FROM) / (1f - BURN_FROM)
                engine.bossDot(Side.ME, BURN_DPS * BURN_TICK * k * brain.damageK)
                brain.cue(BossBrain.Cue.LAVA_BURN, 0f, k)
            }
            if (!warned && v.heat > 0.6f) {
                warned = true
                brain.warn(tr(R.string.bossmechchaos_the_lava_is_rising_keep_casting_spel), 2.2f)
            }
        } else {
            tick = BURN_TICK
            if (v.heat < 0.3f) warned = false
        }
    }

    /** Every spell you cast (a shield or a heal too) cools the ground. */
    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        v.heat = max(0f, v.heat - COOL_PER_CAST)
    }

    override fun reset() { tick = BURN_TICK; warned = false; v.heat = 0f }

    companion object {
        const val HEAT_RISE = 0.1f
        const val COOL_PER_CAST = 0.4f
        const val BURN_FROM = 0.5f
        /** Burn per second at full heat. */
        const val BURN_DPS = 4f
        const val BURN_TICK = 0.5f
        const val ERUPTION_DAMAGE = 16f
    }
}

/**
 * 26. Two bosses, two HP bars: the fire twin and the frost twin. Kill one and the other has
 * 10 seconds to fall too, or the fallen one comes back with 30% of its HP.
 */
class TwinsMech(b: BossBrain) : BossMech(b) {
    val hp = FloatArray(2)
    val max = FloatArray(2)
    val flash = FloatArray(2)
    /** 0..1 a fallen twin rising again (drawn as a flash). */
    val rise = FloatArray(2)
    private val dead = BooleanArray(2)
    /** Seconds left to defeat the other twin, 0 when both stand. */
    var window = 0f
        private set
    private val targets = HashMap<Int, Int>()
    private var turn = 0
    private var shooter = 0

    fun alive(i: Int) = hp[i] > 0f
    private val both get() = alive(0) && alive(1)

    override val defenseChance get() = 0.12f
    override fun cadence() = if (both) 2.9f to 3.5f else 2.1f to 2.6f
    override fun drawTime() = if (both) 0.6f else 0.45f
    override fun firstSpecial() = 10f

    override fun chooseAttack(): Spell {
        turn++
        shooter = if (both) turn % 2 else if (alive(0)) 0 else 1
        return if (shooter == 0) Spell.FIREBALL else Spell.ICE
    }

    override fun fire(s: Spell) {
        val i = if (alive(shooter)) shooter else 1 - shooter
        if (!alive(i)) return
        val k = if (both) 1f else ENRAGED_K
        // The frost twin's shards bite without slowing your mana (a plain spell kind).
        if (i == 0) brain.cast(Spell.FIREBALL, 9f * k, 1.35f, lane = LANES[0])
        else brain.cast(Spell.FIREBALL, 7.5f * k, 1.4f, ShotKind.FROST_ORB, lane = LANES[1])
    }

    override fun startSpecial(): Boolean {
        if (!both) { brain.nextSpecialIn(3f); return false }
        brain.beginSpecial(BossBrain.Special.TWIN_STRIKE, 1.4f, tr(R.string.bossmechchaos_the_twins_combine_fire_and_ice_raise))
        brain.bark(listOf(tr(R.string.bossmechchaos_together), tr(R.string.bossmechchaos_fire_and_ice_as_one), tr(R.string.bossmechchaos_brother_now)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        if (both) brain.cast(Spell.FIREBALL, STRIKE_DAMAGE, 1.0f, ShotKind.TWIN, curve = 0f, mana = 30f)
        brain.nextSpecialIn(13f + GameRandom.nextFloat() * 2f)
    }

    override fun update(dt: Float) {
        for (i in 0..1) {
            flash[i] = max(0f, flash[i] - dt * 3f)
            rise[i] = max(0f, rise[i] - dt * 1.2f)
        }
        // Damage that didn't come through a spell (burns, chain lightning...) is shared.
        var diff = hp[0] + hp[1] - foe.hp
        if (diff > 0.01f) {
            val living = (0..1).filter { alive(it) }
            for ((n, i) in living.withIndex()) {
                val part = min(hp[i], diff / (living.size - n))
                hp[i] -= part
                diff -= part
            }
        }
        checkDeaths()
        if (window > 0f) {
            window = max(0f, window - dt)
            if (window <= 0f) {
                val down = (0..1).firstOrNull { !alive(it) }
                if (down != null && alive(1 - down)) revive(down)
            }
        }
    }

    private fun checkDeaths() {
        for (i in 0..1) {
            if (dead[i] || alive(i)) continue
            dead[i] = true
            hp[i] = 0f
            brain.figures.firstOrNull { it.alive && it.lane == LANES[i] }?.alive = false
            if (alive(1 - i)) {
                window = REVIVE_WINDOW
                brain.cue(BossBrain.Cue.TWIN_DOWN, LANES[i])
                brain.bark(if (i == 0) tr(R.string.bossmechchaos_brother_you_ll_pay_for_this) else tr(R.string.bossmechchaos_sister_her_ice_will_be_avenged))
                brain.warn(tr(R.string.bossmechchaos_x_fell_defeat_x_within_10_seconds_or, NAMES[i], NAMES[1 - i]), 3f)
            }
        }
    }

    private fun revive(i: Int) {
        hp[i] = max[i] * REVIVE_HP
        dead[i] = false
        rise[i] = 1f
        engine.healFoe(hp[i])
        foe.hp = hp[0] + hp[1]
        brain.figures.removeAll { it.lane == LANES[i] }
        brain.figures.add(BossFigure(LANES[i], true))
        brain.cue(BossBrain.Cue.TWIN_REVIVE, LANES[i], hp[i])
        brain.bark(listOf(tr(R.string.bossmechchaos_we_don_t_part_that_fast), tr(R.string.bossmechchaos_rise_brother), tr(R.string.bossmechchaos_both_of_us_or_neither)).random(GameRandom))
        brain.warn(tr(R.string.bossmechchaos_x_came_back_to_life_defeat_both_less, NAMES[i]), 2.8f)
    }

    /** The twin a spell in [lane] reaches. */
    private fun twinAt(lane: Float): Int? =
        (0..1).filter { alive(it) }.minByOrNull { abs(LANES[it] - lane) }?.takeIf { abs(LANES[it] - lane) < 0.6f }

    override fun onPlayerHit(p: Projectile): Outcome? {
        val i = twinAt(p.lane) ?: return Outcome.MISS
        if (targets.size > 64) targets.clear()
        targets[p.id] = i
        return null
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        val i = targets.remove(p.id)?.takeIf { alive(it) } ?: twinAt(p.lane) ?: return 0f
        val dealt = min(damage, hp[i])
        hp[i] -= dealt
        flash[i] = 1f
        return dealt
    }

    override fun reset() {
        for (i in 0..1) {
            max[i] = foe.maxHp / 2f
            hp[i] = max[i]
            dead[i] = false
            flash[i] = 0f
            rise[i] = 0f
        }
        window = 0f
        targets.clear()
        turn = 0
        brain.figures.clear()
        for (l in LANES) brain.figures.add(BossFigure(l, true).also { it.appear = 1f })
    }

    companion object {
        val LANES = floatArrayOf(-0.7f, 0.7f)
        val NAMES = arrayOf(tr(R.string.bossmechchaos_fire_twin), tr(R.string.bossmechchaos_frost_twin))
        const val REVIVE_WINDOW = 10f
        const val REVIVE_HP = 0.3f
        const val STRIKE_DAMAGE = 12f
        /** The surviving twin hits harder. */
        const val ENRAGED_K = 1.15f
    }
}

/**
 * 27. Has no spells of his own: every attack copies the last spell you cast. Fire becomes his
 * fire, a heal heals him, a shield shields him. A combo makes his copy stronger, and below half
 * HP he copies your last two spells.
 */
class MimicMech(b: BossBrain) : BossMech(b) {
    private val recent = ArrayList<Spell>()
    private var echo = false
    private var memory = 1
    override val defenseChance get() = 0.1f
    override fun cadence() = 2.6f to 3.2f
    override fun drawTime() = 0.65f
    override fun chooseAttack(): Spell = recent.firstOrNull() ?: Spell.FIREBALL

    override fun fire(s: Spell) {
        val k = if (echo) ECHO_K else 1f
        if (echo) {
            echo = false
            brain.bark(listOf(tr(R.string.bossmechchaos_i_know_combos_too), tr(R.string.bossmechchaos_thanks_for_the_lesson)).random(GameRandom))
        }
        copy(s, k)
        brain.cue(BossBrain.Cue.MIMIC_COPY, 0f, s.ordinal.toFloat())
        val second = recent.getOrNull(1)
        if (memory > 1 && second != null && second != s) brain.later(0.6f) { copy(second, 1f) }
    }

    private fun copy(s: Spell, k: Float) {
        when (s) {
            Spell.FIREBALL -> brain.cast(Spell.FIREBALL, 10f * k, 1.3f)
            Spell.ICE -> brain.cast(Spell.ICE, 6f * k, 1.4f)
            Spell.LIGHTNING -> brain.cast(Spell.LIGHTNING, 6f * k, 0.65f)
            Spell.METEOR -> brain.cast(Spell.METEOR, 18f * k, 2.0f, mana = 40f)
            Spell.SHIELD -> engine.bossDefend(Spell.SHIELD)
            Spell.VORTEX -> engine.bossDefend(Spell.VORTEX)
            Spell.HEAL -> if (foe.mana >= Spell.HEAL.manaCost) {
                foe.mana -= Spell.HEAL.manaCost
                engine.healFoe(HEAL * k)
            }
            // Expansion spells: attacks come back as weaker copies, the rest as a shield.
            else -> if (s.isProjectile && s.damage > 0f) brain.cast(s, s.damage * 0.7f * k, s.travelTime.coerceIn(0.6f, 2f), mana = s.manaCost.coerceAtMost(40f))
                else engine.bossDefend(Spell.SHIELD)
        }
    }

    override fun update(dt: Float) {
        if (memory == 1 && hpFrac < HALF) {
            memory = 2
            v.mimic = recent.take(memory)
            brain.bark(tr(R.string.bossmechchaos_now_i_copy_two))
            brain.warn(tr(R.string.bossmechchaos_the_mimic_now_copies_your_last_two_s), 2.8f)
        }
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        recent.remove(spell)
        recent.add(0, spell)
        while (recent.size > 2) recent.removeAt(recent.lastIndex)
        if (combo != null) echo = true
        v.mimic = recent.take(memory)
    }

    override fun reset() { recent.clear(); echo = false; memory = 1 }

    companion object {
        const val HALF = 0.5f
        const val HEAL = 14f
        /** A copy made right after your combo. */
        const val ECHO_K = 1.4f
    }
}

/**
 * 28. Sees the future: the attack spell you used most in your last casts is foreseen and he
 * steps aside from it. Combos and dual casts can't be foreseen.
 */
class ProphetMech(b: BossBrain) : BossMech(b) {
    private val history = ArrayDeque<Spell>()
    private val doomed = HashSet<Int>()
    private var lastId = -1
    override val defenseChance get() = 0.12f
    override fun cadence() = if (hpFrac < 0.5f) 2.7f to 3.2f else 3.0f to 3.6f
    override fun firstSpecial() = 10f
    override fun chooseAttack(): Spell = if (GameRandom.nextFloat() < 0.35f) Spell.LIGHTNING else Spell.FIREBALL
    override fun fire(s: Spell) {
        if (s == Spell.LIGHTNING) brain.cast(Spell.LIGHTNING, 6.5f, 0.65f) else brain.cast(Spell.FIREBALL, 10.5f, 1.35f)
    }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.VISION, 1.8f, tr(R.string.bossmechchaos_the_third_eye_opens_raise_a_shield))
        brain.bark(listOf(tr(R.string.bossmechchaos_i_saw_this_moment_a_thousand_years_a), tr(R.string.bossmechchaos_your_future_is_short)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.cast(Spell.FIREBALL, VISION_DAMAGE, 0.6f, ShotKind.EYE, curve = 0f, mana = 30f)
        brain.nextSpecialIn(12f + GameRandom.nextFloat() * 2f)
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        if (p == null || !spell.isProjectile || p.id == lastId) return
        lastId = p.id // a dual cast reports both of its spells
        val f = v.foreseen
        val hidden = p.dual || combo != null || p.combo != null
        if (!hidden && f != null && p.has(f)) doomed.add(p.id)
        history.addLast(spell)
        val window = if (hpFrac < 0.5f) 4 else 6
        while (history.size > window) history.removeFirst()
        v.foreseen = foresee()
    }

    /** The most used spell of the last casts (the most recent wins a tie). */
    private fun foresee(): Spell? {
        if (history.size < 3) return null
        val counts = history.groupingBy { it }.eachCount()
        val top = counts.values.max()
        return history.lastOrNull { counts[it] == top }
    }

    override fun onPlayerHit(p: Projectile): Outcome? {
        if (!doomed.remove(p.id)) return null
        brain.cue(BossBrain.Cue.FORESEEN, p.lane, p.spell.ordinal.toFloat())
        if (GameRandom.nextFloat() < 0.4f) brain.bark(listOf(tr(R.string.bossmechchaos_i_knew_it), tr(R.string.bossmechchaos_predictable), tr(R.string.bossmechchaos_i_saw_that_coming)).random(GameRandom))
        return Outcome.MISS
    }

    override fun reset() { history.clear(); doomed.clear(); lastId = -1 }

    companion object { const val VISION_DAMAGE = 13f }
}

/**
 * 29. His black armor takes only 30% of normal damage. Combos (and dual casts) hit in full,
 * and every combo cracks the armor for a few seconds so everything hits in full.
 */
class DeathKnightMech(b: BossBrain) : BossMech(b) {
    private val comboShots = HashSet<Int>()
    override val defenseChance get() = 0.12f
    override fun cadence() = if (hpFrac < 0.5f) 2.7f to 3.2f else 3.1f to 3.7f
    override fun firstSpecial() = 9f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 8f, 1.35f, ShotKind.SCYTHE) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.DEATH_STRIKE, 1.6f, tr(R.string.bossmechchaos_the_death_knight_swings_the_scythe_r))
        brain.bark(listOf(tr(R.string.bossmechchaos_death_is_never_in_a_hurry_but_it_alw), tr(R.string.bossmechchaos_kneel)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.cast(Spell.FIREBALL, STRIKE_DAMAGE, 0.75f, ShotKind.SCYTHE, curve = 0f, mana = 30f)
        brain.nextSpecialIn(11f + GameRandom.nextFloat() * 2f)
    }

    override fun update(dt: Float) { v.crack = max(0f, v.crack - dt) }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        if (combo == null) return
        if (p != null) comboShots.add(p.id)
        if (v.crack <= 0f) brain.cue(BossBrain.Cue.ARMOR_CRACKED)
        v.crack = CRACK_TIME
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        val full = v.crack > 0f || p.dual || p.combo != null || comboShots.remove(p.id) || p.kind in COMBO_KINDS
        if (full) return damage
        brain.cue(BossBrain.Cue.ARMOR_HOLDS, p.lane, damage * (1f - ARMOR_K))
        return damage * ARMOR_K
    }

    override fun reset() { comboShots.clear() }

    companion object {
        const val ARMOR_K = 0.35f
        const val CRACK_TIME = 4f
        const val STRIKE_DAMAGE = 16f
        val COMBO_KINDS = setOf(ShotKind.TORNADO, ShotKind.PHOENIX, ShotKind.SHOWER, ShotKind.BLACK_HOLE, ShotKind.LEGENDARY)
    }
}

/**
 * 30. The ultimate final, four phases, each the power of an earlier chapter's final:
 *  1. the Dragon's flight (only lightning hits him in the air) and fire breath;
 *  2. the Shadow Lord's darkness and split into three;
 *  3. the Kraken's tentacles guarding his body;
 *  4. the Pharaoh's sunbeams and slowed time (an ice hit breaks it), faster and angrier.
 */
class ChaosGodMech(b: BossBrain) : BossMech(b) {
    private var stage = 1
    private var air = false
    /** Dragon phase: what comes next (breath -> takeoff -> dive -> breath...). */
    private var move = Move.BREATH
    private var slowLeft = 0f
    private var nextIsSlow = true
    private var regrow = 0f

    private enum class Move { BREATH, TAKEOFF, DIVE }

    override val phase get() = stage
    override val phaseMarkers get() = listOf(P2, P3, P4)
    override val defenseChance get() = when (stage) {
        2 -> 0.1f
        3 -> if (v.tentacles.any { it.alive }) 0.06f else 0.15f
        else -> 0.15f
    }

    override fun cadence(): Pair<Float, Float> = when (stage) {
        1 -> if (air) 2.6f to 3.1f else 2.9f to 3.5f
        2 -> 2.2f to 2.7f
        3 -> 2.5f to 3.0f
        else -> if (slowLeft > 0f) 2.0f to 2.4f else 2.3f to 2.8f
    }
    override fun drawTime() = if (stage == 4) 0.45f else 0.55f
    override fun firstSpecial() = 6f
    override fun chooseAttack() = Spell.FIREBALL

    override fun fire(s: Spell) {
        when (stage) {
            1 -> brain.cast(Spell.FIREBALL, 9f, if (air) 1.1f else 1.3f, ShotKind.CHAOS)
            2 -> brain.cast(Spell.FIREBALL, 10f, 1.35f, ShotKind.SHADOW, lane = brain.randomLane())
            3 -> {
                val t = v.tentacles.filter { it.alive }.randomOrNull()
                if (t != null) {
                    t.raise = 1f
                    brain.cast(Spell.FIREBALL, KrakenMech.TENTACLE_DAMAGE, 1.2f, ShotKind.TENTACLE, lane = t.lane, mana = 15f)
                } else brain.cast(Spell.FIREBALL, 10f, 1.3f, ShotKind.CHAOS)
            }
            else -> brain.cast(Spell.FIREBALL, 10.5f, 1.3f, ShotKind.CHAOS)
        }
    }

    override fun aimLanes(): List<Float>? = if (stage == 3) v.tentacles.filter { it.alive }.map { it.lane } + 0f else null

    private fun tentacleAt(lane: Float) = v.tentacles.firstOrNull { it.alive && abs(it.lane - lane) < 0.5f }

    override fun update(dt: Float) {
        // Flight (phase 1).
        val altTarget = if (air) 1f else 0f
        brain.altitude += (altTarget - brain.altitude) * min(1f, dt * (if (air) 2f else 5f))
        if (brain.special == BossBrain.Special.TAKEOFF) brain.altitude = max(brain.altitude, brain.charge)
        if (brain.special == BossBrain.Special.DIVE) brain.altitude = min(brain.altitude, 1f - brain.charge * 0.6f)
        // Darkness (phase 2).
        val dark = if (stage == 2) 0.85f else 0f
        v.darkness += (dark - v.darkness) * min(1f, dt * 1.5f)
        if (stage == 2) {
            shimmer(2.6f, 0.9f)
            if (brain.figures.count { it.alive } <= 1 && brain.special == null && brain.figures.isNotEmpty()) brain.specialWithin(3f)
        }
        // Tentacles (phase 3).
        for (t in v.tentacles) {
            t.appear = min(1f, t.appear + dt * 1.5f)
            t.hitFlash = max(0f, t.hitFlash - dt * 3f)
            t.raise = max(0f, t.raise - dt * 1.5f)
            if (!t.alive) t.pop = min(1f, t.pop + dt * 1.2f)
        }
        v.tentacles.removeAll { !it.alive && it.pop >= 1f }
        val guarded = v.tentacles.any { it.alive }
        if (stage == 3 && guarded) {
            val floor = v.tentacles.filter { it.alive }.sumOf { it.hp.toDouble() }.toFloat() + bodyFloor
            if (foe.hp < floor) foe.hp = floor
        }
        if (stage == 3 && !guarded && regrow > 0f) {
            regrow -= dt
            if (regrow <= 0f) grow(TENTACLE_HP_AGAIN)
        }
        // Slowed time (phase 4).
        if (slowLeft > 0f) {
            slowLeft = max(0f, slowLeft - dt)
            me.slow = max(me.slow, min(slowLeft, 0.2f))
            for (p in engine.projectiles) if (p.from == Side.ME) p.slowFor = max(p.slowFor, 0.1f)
            if (slowLeft <= 0f) brain.cue(BossBrain.Cue.TIME_FREED)
        }
        v.timeSlow += ((if (slowLeft > 0f) 1f else 0f) - v.timeSlow) * min(1f, dt * 4f)
        nextStage()
    }

    private var bodyFloor = 0f

    private fun grow(each: Float) {
        v.tentacles.clear()
        for (l in listOf(-1f, 1f)) v.tentacles.add(Tentacle(l, foe.maxHp * each))
        bodyFloor = max(foe.maxHp * P4, foe.hp - foe.maxHp * each * 2f)
        regrow = 0f
        brain.cue(BossBrain.Cue.TENTACLES_RISE)
    }

    private fun nextStage() {
        val newStage = when {
            stage == 1 && hpFrac < P2 -> 2
            stage == 2 && hpFrac < P3 -> 3
            stage == 3 && hpFrac < P4 -> 4
            else -> return
        }
        stage = newStage
        brain.cancelSpecial()
        brain.cue(BossBrain.Cue.PHASE, 0f, stage.toFloat())
        when (stage) {
            2 -> {
                air = false
                brain.bark(tr(R.string.bossmechchaos_light_there_s_no_light_here_there_s))
                brain.warn(tr(R.string.bossmechchaos_phase_2_darkness_of_the_shadows_draw), 2.8f)
                brain.split(3)
                brain.nextSpecialIn(14f)
            }
            3 -> {
                brain.figures.clear()
                brain.bark(tr(R.string.bossmechchaos_from_the_depths_rise_my_tentacles))
                brain.warn(tr(R.string.bossmechchaos_phase_3_the_tentacles_of_the_depths), 2.8f)
                grow(TENTACLE_HP)
                brain.nextSpecialIn(8f)
            }
            else -> {
                v.tentacles.clear()
                brain.bark(tr(R.string.bossmechchaos_enough_time_itself_will_bow_to_chaos))
                brain.warn(tr(R.string.bossmechchaos_final_phase_your_time_will_be_slowed), 2.8f)
                nextIsSlow = true
                brain.nextSpecialIn(3f)
            }
        }
    }

    override fun startSpecial(): Boolean {
        when (stage) {
            1 -> when (move) {
                Move.BREATH -> {
                    brain.beginSpecial(BossBrain.Special.BREATH, 1.5f, tr(R.string.bossmechchaos_the_god_of_chaos_breathes_in_fire_ra))
                    brain.bark(listOf(tr(R.string.bossmechchaos_the_dragon_s_fire_mine_now), tr(R.string.bossmechchaos_burn)).random(GameRandom))
                }
                Move.TAKEOFF -> {
                    brain.beginSpecial(BossBrain.Special.TAKEOFF, 1.3f, tr(R.string.bossmechchaos_he_takes_off_in_the_air_only_lightni))
                    brain.bark(tr(R.string.bossmechchaos_the_sky_is_mine_too))
                }
                Move.DIVE -> brain.beginSpecial(BossBrain.Special.DIVE, 1.4f, tr(R.string.bossmechchaos_he_s_diving_raise_a_shield))
            }
            2 -> brain.beginSpecial(BossBrain.Special.SPLIT, 0.9f, tr(R.string.bossmechchaos_the_shadows_split_again))
            3 -> {
                brain.beginSpecial(BossBrain.Special.SLAM, 2f, tr(R.string.bossmechchaos_a_wave_of_chaos_raise_a_shield))
                brain.bark(listOf(tr(R.string.bossmechchaos_drown), tr(R.string.bossmechchaos_the_depths_are_calling_you)).random(GameRandom))
            }
            else -> if (nextIsSlow) {
                brain.beginSpecial(BossBrain.Special.TIME_SLOW, 1.6f, tr(R.string.bossmechchaos_the_god_of_chaos_stops_your_time_an))
                brain.bark(listOf(tr(R.string.bossmechchaos_stop), tr(R.string.bossmechchaos_your_time_is_up)).random(GameRandom))
            } else {
                brain.beginSpecial(BossBrain.Special.SUNBEAM, 1.8f, tr(R.string.bossmechchaos_a_beam_of_light_and_chaos_raise_a_sh))
                brain.bark(listOf(tr(R.string.bossmechchaos_the_sun_the_moon_and_the_stars_they), tr(R.string.bossmechchaos_vanish_in_the_light)).random(GameRandom))
            }
        }
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        when (sp) {
            BossBrain.Special.BREATH -> {
                brain.cast(Spell.FIREBALL, BREATH_DAMAGE, 0.6f, ShotKind.BREATH, curve = 0f, mana = 30f)
                move = Move.TAKEOFF
                brain.nextSpecialIn(4f + GameRandom.nextFloat())
            }
            BossBrain.Special.TAKEOFF -> {
                air = true
                move = Move.DIVE
                brain.nextSpecialIn(6f + GameRandom.nextFloat() * 1.5f)
            }
            BossBrain.Special.DIVE -> {
                brain.cast(Spell.FIREBALL, DIVE_DAMAGE, 0.8f, ShotKind.DIVE, curve = 0f, mana = 25f)
                air = false
                move = Move.BREATH
                brain.later(0.8f) { if (stage == 1) brain.warn(tr(R.string.bossmechchaos_he_s_on_the_ground_attack_now), 2f) }
                brain.nextSpecialIn(5f + GameRandom.nextFloat())
            }
            BossBrain.Special.SPLIT -> { brain.split(3); brain.nextSpecialIn(14f) }
            BossBrain.Special.SLAM -> {
                brain.cast(Spell.FIREBALL, WAVE_DAMAGE, 0.9f, ShotKind.AVALANCHE, curve = 0f, mana = 30f)
                brain.nextSpecialIn(11f + GameRandom.nextFloat() * 2f)
            }
            BossBrain.Special.TIME_SLOW -> {
                slowLeft = SLOW_TIME
                nextIsSlow = false
                brain.cue(BossBrain.Cue.TIME_SLOWED)
                brain.nextSpecialIn(SLOW_TIME + 3.5f)
            }
            BossBrain.Special.SUNBEAM -> {
                brain.cast(Spell.FIREBALL, SUNBEAM_DAMAGE, 0.5f, ShotKind.SUNBEAM, curve = 0f, mana = 30f)
                nextIsSlow = true
                brain.nextSpecialIn(6f)
            }
            else -> Unit
        }
    }

    override fun onPlayerHit(p: Projectile): Outcome? {
        when (stage) {
            1 -> if (brain.flying && !p.has(Spell.LIGHTNING) && p.kind != ShotKind.LEGENDARY) {
                brain.cue(BossBrain.Cue.AIR_MISS, p.lane)
                return Outcome.MISS
            }
            2 -> return hitFigures(p)
            3 -> {
                if (tentacleAt(p.lane) != null) return null
                if (v.tentacles.any { it.alive }) {
                    brain.cue(BossBrain.Cue.BODY_IMMUNE)
                    return Outcome.MISS
                }
            }
        }
        return null
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (slowLeft > 0f && p.has(Spell.ICE)) {
            slowLeft = 0f
            me.slow = 0f
            brain.cue(BossBrain.Cue.TIME_FREED, p.lane, 1f)
            brain.bark(tr(R.string.bossmechchaos_the_ice_breaks_time))
        }
        if (stage != 3) return damage
        val t = tentacleAt(p.lane) ?: return damage
        val dealt = min(damage, t.hp)
        t.hp -= damage
        t.hitFlash = 1f
        if (!t.alive) {
            t.hp = 0f
            brain.cue(BossBrain.Cue.TENTACLE_DOWN, t.lane)
            if (v.tentacles.none { it.alive }) {
                brain.warn(tr(R.string.bossmechchaos_the_body_is_exposed_attack), 2f)
                regrow = REGROW_TIME
            }
        } else brain.cue(BossBrain.Cue.TENTACLE_HIT, t.lane, dealt)
        return dealt
    }

    override fun reveal() {
        if (!air) return
        if (brain.special == BossBrain.Special.TAKEOFF || brain.special == BossBrain.Special.DIVE) brain.cancelSpecial()
        air = false
        move = Move.BREATH
        brain.altitude = 0f
        brain.nextSpecialIn(5f)
    }

    override fun reset() {
        stage = 1; air = false; move = Move.BREATH; slowLeft = 0f; nextIsSlow = true; regrow = 0f; bodyFloor = 0f
        brain.altitude = 0f
        v.tentacles.clear()
        // The cinematic finish takes longer than a normal knockout.
        engine.koSeconds = 5.5f
    }

    companion object {
        const val P2 = 0.75f
        const val P3 = 0.5f
        const val P4 = 0.25f
        const val TENTACLE_HP = 0.07f
        const val TENTACLE_HP_AGAIN = 0.035f
        const val REGROW_TIME = 12f
        const val BREATH_DAMAGE = 15f
        const val DIVE_DAMAGE = 16f
        const val WAVE_DAMAGE = 16f
        const val SUNBEAM_DAMAGE = 16f
        const val SLOW_TIME = 5f
    }
}
