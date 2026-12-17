package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ----------------------------------------------------------------------
// Chapter 8: the Sky City
// ----------------------------------------------------------------------

/** 43. Builds turrets in the side lanes that keep shooting at you until they're destroyed. */
class EngineerMech(b: BossBrain) : ExpansionMech(b) {
    override val defenseChance get() = 0.15f
    override fun cadence() = 3.0f to 3.6f
    override fun firstSpecial() = 6f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 9f, 1.4f, ShotKind.GEAR) }

    override fun startSpecial(): Boolean {
        if (aliveTargets >= 2) { brain.nextSpecialIn(4f); return false }
        brain.beginSpecial(BossBrain.Special.BUILD, 1.4f, tr(R.string.bossmechsky_the_engineer_builds_a_turret_destroy))
        brain.bark(listOf(tr(R.string.bossmechsky_a_few_bolts_a_little_magic), tr(R.string.bossmechsky_my_machine_will_do_the_work)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        spawnTarget(MechTarget.Kind.TURRET, TURRET_HP)?.age = -1f
        brain.nextSpecialIn(10f + GameRandom.nextFloat() * 2f)
    }

    override fun update(dt: Float) {
        updateTargets(dt)
        if (engine.phase.value != Phase.FIGHT) return
        for (t in targets) if (t.alive && t.age >= TURRET_RELOAD) {
            t.age = 0f
            brain.cast(Spell.FIREBALL, TURRET_DAMAGE, 1.3f, ShotKind.GEAR, curve = -t.lane * 0.6f, lane = t.lane, mana = 0f)
        }
    }

    override fun onPlayerHit(p: Projectile): Outcome? = hitTarget(p, if (p.has(Spell.LIGHTNING)) 1.4f else 1f)

    override fun onTargetDown(t: MechTarget) {
        pop(tr(R.string.bossmechsky_the_turret_collapsed), 0xFFFFD070.toInt())
        brain.bark(listOf(tr(R.string.bossmechsky_hey_that_took_me_an_hour), tr(R.string.bossmechsky_spare_parts_i_need_spare_parts)).random(GameRandom))
    }

    companion object {
        const val TURRET_HP = 18f
        const val TURRET_DAMAGE = 4f
        const val TURRET_RELOAD = 3.5f
    }
}

/** 44. Three runes on his chest: hit him with each lit rune's spell in order to break his core. */
class RuneGolemMech(b: BossBrain) : ExpansionMech(b) {
    /** No equipped spell has a basic element: any attack lights the rune. */
    private var anyRune = false
    /** The rune sequence (basic attacks the player has equipped). */
    var runes: List<Spell> = newRunes()
        private set
    /** How many runes are lit (solved) so far. */
    var step = 0
        private set
    /** Seconds he is stunned after his core broke. */
    var stagger = 0f
        private set
    override val defends get() = stagger <= 0f
    override val defenseChance get() = 0.12f
    override fun cadence() = 3.0f to 3.6f
    override fun drawTime() = 0.7f
    override fun firstSpecial() = 12f
    override fun chooseAttack(): Spell? = if (stagger > 0f) null else Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 10f, 1.4f, ShotKind.RUNE) }

    private fun newRunes(): List<Spell> {
        val have = engine.playerSpells
        val pool = ExpansionMech.BASIC.filter { e -> have.any { ExpansionMech.basicOf(it) == e } }
        anyRune = pool.isEmpty()
        val choices = pool.ifEmpty { ExpansionMech.BASIC }
        val out = ArrayList<Spell>()
        while (out.size < 3) {
            val s = choices.random(GameRandom)
            if (choices.size == 1 || out.lastOrNull() != s) out.add(s)
        }
        return out
    }

    override fun startSpecial(): Boolean {
        if (stagger > 0f) { brain.nextSpecialIn(2f); return false }
        brain.beginSpecial(BossBrain.Special.RUNE_SLAM, 1.5f, tr(R.string.bossmechsky_the_golem_raises_its_rune_fists_rais))
        brain.bark(listOf(tr(R.string.bossmechsky_the_runes_are_furious), tr(R.string.bossmechsky_smash)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        brain.cast(Spell.FIREBALL, SLAM_DAMAGE, 0.8f, ShotKind.RUNE, curve = 0f, mana = 22f)
        brain.nextSpecialIn(12f + GameRandom.nextFloat() * 2f)
    }

    override fun update(dt: Float) { stagger = max(0f, stagger - dt) }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (stagger > 0f) {
            brain.cue(BossBrain.Cue.WEAK_HIT, p.lane, damage * (STAGGER_K - 1f))
            return damage * STAGGER_K
        }
        val e = ExpansionMech.basicOf(p) ?: (if (anyRune) runes[step] else null)
        if (e == null) return damage * OTHER_K
        if (e != runes[step]) {
            if (step > 0) {
                step = 0
                brain.cue(BossBrain.Cue.FAILED, p.lane)
                pop(tr(R.string.bossmechsky_wrong_rune_the_runes_went_dark), 0xFFFF8A8A.toInt())
            } else brain.cue(BossBrain.Cue.RESISTED, p.lane, damage * WRONG_K)
            return damage * WRONG_K
        }
        step++
        if (step < runes.size) {
            brain.cue(BossBrain.Cue.SUCCESS, p.lane, step.toFloat())
            return damage * RIGHT_K
        }
        // All three: the core breaks.
        step = 0
        runes = newRunes()
        stagger = STAGGER_TIME
        brain.cancelSpecial()
        brain.cue(BossBrain.Cue.DAZED)
        pop(tr(R.string.bossmechsky_the_core_broke), 0xFF9AF0FF.toInt())
        brain.bark(listOf(tr(R.string.bossmechsky_the_core_is_cracked), tr(R.string.bossmechsky_impossible_the_right_order)).random(GameRandom))
        return damage * RIGHT_K + CORE_DAMAGE
    }

    override fun counterSpell(): Spell = runes[step]

    override fun reset() { super.reset(); runes = newRunes(); step = 0; stagger = 0f }

    companion object {
        const val RIGHT_K = 1.2f
        const val WRONG_K = 0.35f
        const val OTHER_K = 0.5f
        const val CORE_DAMAGE = 26f
        const val STAGGER_TIME = 3f
        const val STAGGER_K = 1.4f
        const val SLAM_DAMAGE = 15f
    }
}

/** 45. Screeches, then snatches the next spell you cast out of the air and heals; then dives at you. */
class GriffinMech(b: BossBrain) : ExpansionMech(b) {
    /** Seconds it is hunting your next spell. */
    var hunting = 0f
        private set
    override val defenseChance get() = 0.14f
    override fun cadence() = 2.6f to 3.2f
    override fun drawTime() = 0.5f
    override fun firstSpecial() = 8f
    override fun chooseAttack(): Spell? = if (hunting > 0f) null else Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 8.5f, 1.05f, ShotKind.FEATHER, curve = (GameRandom.nextFloat() - 0.5f) * 1.4f) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.SCREECH, 1.0f, tr(R.string.bossmechsky_the_griffin_is_hunting_your_next_spe))
        brain.bark(tr(R.string.bossmechsky_kreeeeeaaaa))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        when (sp) {
            BossBrain.Special.SCREECH -> { hunting = HUNT_TIME; brain.nextSpecialIn(HUNT_TIME + 7f + GameRandom.nextFloat() * 2f) }
            BossBrain.Special.DIVE -> brain.cast(Spell.FIREBALL, DIVE_DAMAGE, 0.7f, ShotKind.FEATHER, curve = 0f, mana = 15f)
            else -> Unit
        }
    }

    override fun update(dt: Float) {
        if (hunting <= 0f) return
        hunting -= dt
        if (hunting <= 0f) { hunting = 0f; dive() }
    }

    private fun dive() {
        if (brain.special == null) brain.beginSpecial(BossBrain.Special.DIVE, 1.1f, tr(R.string.bossmechsky_the_griffin_dives_at_you_shield))
    }

    override fun onPlayerHit(p: Projectile): Outcome? {
        if (hunting <= 0f || p.kind == ShotKind.LEGENDARY) return null
        hunting = 0f
        val heal = min(SNATCH_HEAL, p.baseDamage * p.power)
        engine.healFoe(heal)
        brain.cue(BossBrain.Cue.SNATCHED, p.lane, heal)
        pop(tr(R.string.bossmechsky_snatched), 0xFFFFE0A0.toInt())
        brain.bark(listOf(tr(R.string.bossmechsky_tasty), tr(R.string.bossmechsky_kreea_more)).random(GameRandom))
        brain.later(0.6f) { dive() }
        return Outcome.MISS
    }

    /** Bait: a cheap spell while it hunts. */
    override fun counterSpell(): Spell? = if (hunting > 0f) Spell.ICE else null

    override fun reset() { super.reset(); hunting = 0f }

    companion object {
        const val HUNT_TIME = 6f
        const val SNATCH_HEAL = 8f
        const val DIVE_DAMAGE = 12f
    }
}

/** 46. Red potions burn, green poison, blue steal mana (heal cleanses them). Hit him while he drinks to smash the bottle. */
class AlchemistMech(b: BossBrain) : ExpansionMech(b) {
    private var drinkDamage = 0f
    override val defenseChance get() = 0.15f
    override fun cadence() = 2.6f to 3.1f
    override fun firstSpecial() = 10f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) {
        val p = brain.cast(Spell.FIREBALL, 11f, 1.5f, ShotKind.POTION, curve = (GameRandom.nextFloat() - 0.5f) * 1.6f) ?: return
        p.tag = GameRandom.nextInt(3)
    }

    override fun startSpecial(): Boolean {
        drinkDamage = 0f
        brain.beginSpecial(BossBrain.Special.ELIXIR, DRINK_TIME, tr(R.string.bossmechsky_the_alchemist_drinks_a_healing_potio))
        brain.bark(listOf(tr(R.string.bossmechsky_cheers), tr(R.string.bossmechsky_just_a_little_sip)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        engine.healFoe(ELIXIR_HEAL)
        brain.cue(BossBrain.Cue.LIFESTEAL, 0f, ELIXIR_HEAL)
        brain.bark(tr(R.string.bossmechsky_ahh_much_better))
        brain.nextSpecialIn(12f + GameRandom.nextFloat() * 2f)
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (brain.special != BossBrain.Special.ELIXIR) return damage
        drinkDamage += damage
        if (drinkDamage < SHATTER_AT) return damage
        brain.cancelSpecial()
        brain.nextSpecialIn(12f + GameRandom.nextFloat() * 2f)
        brain.cue(BossBrain.Cue.SUCCESS, p.lane)
        pop(tr(R.string.bossmechsky_the_bottle_shattered), 0xFF9AFF6A.toInt())
        brain.bark(listOf(tr(R.string.bossmechsky_my_potion_ow_that_stings), tr(R.string.bossmechsky_no_i_worked_on_that_for_a_year)).random(GameRandom))
        return damage + SHATTER_DAMAGE
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        if (p.kind != ShotKind.POTION || outcome != Outcome.HIT) return
        when (p.tag) {
            0 -> { engine.bossBurn(Side.ME, BURN_DPS, BURN_TIME); pop(tr(R.string.bossmechsky_red_potion_burning), 0xFFFF6A3A.toInt(), onMe = true) }
            1 -> { engine.poison(Side.ME, POISON_DPS); pop(tr(R.string.bossmechsky_green_potion_poisoned), 0xFF9AFF6A.toInt(), onMe = true) }
            else -> {
                val taken = engine.drainMana(Side.ME, MANA_STEAL)
                if (taken > 0f) brain.cue(BossBrain.Cue.MANA_STOLEN, 0f, taken)
            }
        }
    }

    override fun counterSpell(): Spell? = if (me.poison > 0f || me.burn > 0f) Spell.HEAL else null

    companion object {
        const val DRINK_TIME = 2.4f
        const val ELIXIR_HEAL = 35f
        const val SHATTER_AT = 6f
        const val SHATTER_DAMAGE = 10f
        const val BURN_DPS = 2.5f
        const val BURN_TIME = 3f
        const val POISON_DPS = 1.5f
        const val MANA_STEAL = 15f
    }
}

/** 47. Stands between two gates; only the open one lets spells through. The gates swap. */
class GatekeeperMech(b: BossBrain) : ExpansionMech(b) {
    /** -1 = the left gate is open, 1 = the right one. */
    var openSide = if (GameRandom.nextBoolean()) 1f else -1f
        private set
    override val freeAim get() = true
    override val defenseChance get() = 0.12f
    override fun cadence() = 2.6f to 3.1f
    override fun firstSpecial() = 7f
    override fun chooseAttack() = Spell.FIREBALL
    override fun fire(s: Spell) { brain.cast(Spell.FIREBALL, 11.5f, 1.4f, ShotKind.KEY, lane = openSide) }

    override fun startSpecial(): Boolean {
        brain.beginSpecial(BossBrain.Special.GATE, 1.0f, tr(R.string.bossmechsky_the_gates_switch_move_to_the) + (if (openSide > 0f) tr(R.string.bossmechsky_left_side) else tr(R.string.bossmechsky_right_side)))
        brain.bark(listOf(tr(R.string.bossmechsky_click_clack), tr(R.string.bossmechsky_this_door_or_maybe_that_one)).random(GameRandom))
        return true
    }

    override fun releaseSpecial(sp: BossBrain.Special) {
        openSide = -openSide
        brain.cue(BossBrain.Cue.PHASE, openSide, 0f)
        brain.nextSpecialIn(6f + GameRandom.nextFloat() * 2.5f)
    }

    override fun onPlayerHit(p: Projectile): Outcome? {
        if (p.kind == ShotKind.LEGENDARY || p.lane * openSide > 0.3f) return null
        brain.cue(BossBrain.Cue.RESISTED, p.lane, 0f)
        pop(tr(R.string.bossmechsky_the_gate_is_closed), 0xFFD8C080.toInt())
        return Outcome.MISS
    }

    override fun bestLane(): Float = openSide

    override fun reset() { super.reset(); openSide = if (GameRandom.nextBoolean()) 1f else -1f }
}

/**
 * 48. Chapter 8 final, three phases: crown jewels in the side lanes shield him; the city falls
 * apart (debris); then royal decrees that lock your favorite spell.
 */
class SkyKingMech(b: BossBrain) : PhasedMech(b, listOf(P2, P3)) {
    private val recent = ArrayList<Spell>()
    private var started = false
    /** The spell the last decree locked. */
    var decreed: Spell? = null
        private set
    override val defenseChance get() = 0.15f
    override fun cadence() = when (stage) {
        1 -> 2.8f to 3.4f
        2 -> 2.4f to 3.0f
        else -> 2.3f to 2.8f
    }
    override fun firstSpecial() = 999f
    override fun chooseAttack(): Spell = if (stage == 3 && GameRandom.nextFloat() < 0.35f) Spell.LIGHTNING else Spell.FIREBALL
    override fun fire(s: Spell) {
        if (s == Spell.LIGHTNING) brain.cast(Spell.LIGHTNING, 6.5f, 0.7f)
        else brain.cast(Spell.FIREBALL, 10.5f, 1.4f, ShotKind.KEY)
    }

    override fun onPhase(n: Int) {
        targets.forEach { it.hp = 0f }
        if (n == 2) {
            brain.bark(tr(R.string.bossmechsky_if_i_fall_the_city_falls_with_me))
            brain.warn(tr(R.string.bossmechsky_the_city_is_falling_apart_watch_out), 2.5f)
            brain.nextSpecialIn(4f)
        } else {
            brain.bark(tr(R.string.bossmechsky_by_the_king_s_decree_you_may_not_cas))
            brain.warn(tr(R.string.bossmechsky_final_phase_royal_decrees), 2.5f)
            brain.nextSpecialIn(3f)
        }
    }

    override fun startSpecial(): Boolean = when (stage) {
        2 -> { brain.beginSpecial(BossBrain.Special.DEBRIS, 1.5f, tr(R.string.bossmechsky_a_block_of_stone_falls_from_the_city)); true }
        3 -> {
            val fav = favorite()
            if (fav == null) { brain.nextSpecialIn(3f); false } else {
                decreed = fav
                brain.beginSpecial(BossBrain.Special.DECREE, 1.0f, tr(R.string.bossmechsky_royal_decree_casting_x_is_forbidden, fav.hebrewName))
                true
            }
        }
        else -> false
    }

    private fun favorite(): Spell? = recent.filter { it.isProjectile }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    override fun releaseSpecial(sp: BossBrain.Special) {
        when (sp) {
            BossBrain.Special.DEBRIS -> {
                brain.cast(Spell.FIREBALL, DEBRIS_DAMAGE, 0.9f, ShotKind.DEBRIS, curve = 0f, mana = 22f)
                brain.nextSpecialIn(9f + GameRandom.nextFloat() * 2f)
            }
            BossBrain.Special.DECREE -> {
                decreed?.let { engine.sealSpell(Side.ME, it, DECREE_TIME); brain.cue(BossBrain.Cue.SEALED) }
                recent.clear()
                brain.nextSpecialIn(DECREE_TIME + 5f + GameRandom.nextFloat() * 2f)
            }
            else -> Unit
        }
    }

    override fun update(dt: Float) {
        updateTargets(dt)
        if (!started && engine.phase.value == Phase.FIGHT) {
            started = true
            spawnTarget(MechTarget.Kind.JEWEL, JEWEL_HP)
            spawnTarget(MechTarget.Kind.JEWEL, JEWEL_HP)
            brain.later(1.3f) { brain.warn(tr(R.string.bossmechsky_the_crown_stones_protect_the_king_sm), 2.5f) }
        }
        checkPhase()
    }

    override fun onPlayerHit(p: Projectile): Outcome? = if (stage == 1) hitTarget(p) else null

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (stage != 1 || aliveTargets == 0) return damage
        brain.cue(BossBrain.Cue.RESISTED, p.lane, damage * GUARDED_K)
        return damage * GUARDED_K
    }

    override fun onTargetDown(t: MechTarget) {
        pop(tr(R.string.bossmechsky_a_crown_stone_shattered), 0xFFFFE070.toInt())
        if (aliveTargets == 0) {
            brain.warn(tr(R.string.bossmechsky_the_crown_broke_the_king_is_vulnerab), 2f)
            brain.bark(tr(R.string.bossmechsky_my_crown_beyond_repair))
        }
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        recent.add(spell)
        if (recent.size > 6) recent.removeAt(0)
    }

    override fun reset() { super.reset(); recent.clear(); started = false; decreed = null }

    companion object {
        const val P2 = 0.66f
        const val P3 = 0.33f
        const val JEWEL_HP = 22f
        const val GUARDED_K = 0.3f
        const val DEBRIS_DAMAGE = 15f
        const val DECREE_TIME = 6f
    }
}
