package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The abilities of the mega bosses. Every mega boss combines six or more of them (with its own
 * names and look) over its phases; each one comes with a warning that says how to answer it.
 */
enum class MegaAbility(
    /** Charged with a telegraph (a ring fills) rather than starting at once. */
    val charged: Boolean,
) {
    /** A fan of shots: shield. */
    BARRAGE(true),
    /** A long charge, then one huge strike: shield. */
    BEAM(true),
    /** Heavy shots falling one after the other: shield. */
    METEORS(true),
    /** Minions in the side lanes heal the boss and shoot: draw a spell over them. */
    SUMMON(true),
    /** A healing ritual: hit the boss hard enough to break it. */
    RITUAL(true),
    /** Darkness: the boss takes less damage until a lightning bolt lights the arena. */
    DARKNESS(false),
    /** A gale pushes the player's spells: draw upwind, or use the fast lightning. */
    GALE(true),
    /** Three copies: aim at the shimmering one. */
    SPLIT(true),
    /** Armor: only combos get through in full. */
    ARMOR(false),
    /** A draining shot: shield, or lose mana (the boss heals). */
    DRAIN(true),
    /** The player's time slows down until an ice spike hits the boss. */
    TIME_SLOW(false),
    /** Poisoned shots: heal to cure it. */
    POISON(true),
    /** A mirror: spells that land now come back. Don't cast. */
    MIRROR(true),
    /** Seals the spell the player uses most for a while: vary. */
    SEAL(true),
    /** A prophecy: cast the asked spell in time (the boss is stunned), or take a doom blast. */
    PROPHECY(true),
    /** Every attack comes again a moment later. */
    ECHO(false),
    /** A storm that hides the boss's spells until they are close. */
    SANDSTORM(false),
    /** The boss dives out of reach, then comes back with a huge wave: save mana for a shield. */
    SUBMERGE(false),
}

/** One phase of a mega boss. */
class MegaPhase(
    val abilities: List<MegaAbility>,
    /** The rune the boss draws for its normal attack, and how the attack looks (it does plain damage). */
    val spell: Spell,
    val shot: ShotKind,
    val damage: Float,
    /** The boss takes little damage from this basic attack (and more from its opposite). */
    val stance: Spell? = null,
    /** The last phase: faster and harder hitting. */
    val enraged: Boolean = false,
)

/** Who a mega boss is: its phases, the names of its abilities and its phase lines. */
class MegaSpec(
    val boss: Boss,
    val phaseList: List<MegaPhase>,
    /** Hebrew name of each ability (shown in the warning and in the bestiary). */
    val names: Map<MegaAbility, String>,
    /** Said when each phase after the first starts. */
    val phaseLines: List<String>,
    /** Shown when each phase after the first starts. */
    val phaseWarnings: List<String>,
    /** What its minions look like. */
    val minion: MechTarget.Kind = MechTarget.Kind.WISP,
    /** How its meteors look. */
    val meteor: ShotKind = ShotKind.DEBRIS,
    /** Scales all its attacks (balance). */
    val power: Float = 1f,
) {
    val phases: Int get() = phaseList.size
    /** HP fractions where the phases change. */
    val markers: List<Float> get() = (1 until phases).map { 1f - it.toFloat() / phases }
    val abilities: Set<MegaAbility> get() = phaseList.flatMap { it.abilities }.toSet()
    fun name(a: MegaAbility): String = names[a] ?: a.name

    init {
        require(phaseLines.size == phases - 1 && phaseWarnings.size == phases - 1) { "${boss.name}: one line per phase change" }
    }

    companion object {
        fun of(b: Boss): MegaSpec = MegaSpecs.all.getValue(b)
    }
}

/**
 * A mega boss: 4-5 phases, each with its own attacks and abilities, a short invulnerable shift
 * between phases (the cinematic moment) and an enraged last phase.
 */
class MegaMech(b: BossBrain) : PhasedMech(b, MegaSpec.of(b.boss).markers) {
    val spec = MegaSpec.of(b.boss)
    private val ph: MegaPhase get() = spec.phaseList[(stage - 1).coerceIn(0, spec.phases - 1)]

    /** The ability being charged or in effect, for the scene and the warning names. */
    var current: MegaAbility? = null
        private set
    /** Seconds left of each lasting ability. */
    var darkLeft = 0f
        private set
    var galeLeft = 0f
        private set
    var armorLeft = 0f
        private set
    var slowLeft = 0f
        private set
    var mirrorLeft = 0f
        private set
    var echoLeft = 0f
        private set
    var sandLeft = 0f
        private set
    var submergedLeft = 0f
        private set
    var splitLeft = 0f
        private set
    /** Seconds of the invulnerable shift between phases. */
    var shift = 0f
        private set
    /** Seconds the boss is stunned (a broken ritual, a fulfilled prophecy). */
    var stunned = 0f
        private set
    var prophecy: Spell? = null
        private set
    var prophecyLeft = 0f
        private set

    private var galeDir = 1f
    private var ritualFrom = 0f
    private var lastAbility: MegaAbility? = null
    private val drainShots = HashSet<Int>()
    private val poisonShots = HashSet<Int>()
    private val used = IntArray(Spell.ID_SLOTS)
    private var minionShot = 0f
    private var cueCooldown = 0f
    private var summonedAt = -999f

    override val defends get() = stunned <= 0f && submergedLeft <= 0f && shift <= 0f
    override val defenseChance get() = if (armorLeft > 0f) 0.05f else 0.12f
    override val freeAim get() = galeLeft > 0f
    private val enraged get() = ph.enraged

    override fun cadence(): Pair<Float, Float> {
        val k = if (enraged) 0.85f else 1f
        return 3.0f * k to 3.8f * k
    }
    override fun drawTime() = if (enraged) 0.45f else 0.55f
    override fun firstSpecial() = 6f
    override fun chooseAttack(): Spell? =
        if (stunned > 0f || submergedLeft > 0f || shift > 0f) null else ph.spell

    private val dmgK get() = (if (enraged) 1.15f else 1f) * DAMAGE_K * spec.power

    override fun fire(s: Spell) {
        val lane = brain.randomLane()
        brain.cast(Spell.FIREBALL, ph.damage * dmgK, 1.35f, ph.shot, lane = lane)
        if (echoLeft > 0f) brain.later(ECHO_DELAY) {
            brain.cast(Spell.FIREBALL, ph.damage * 0.6f * dmgK, 1.2f, ShotKind.TIME_ECHO, lane = lane, mana = 0f)
        }
    }

    // ------------------------------------------------------------------
    // Abilities
    // ------------------------------------------------------------------

    override fun startSpecial(): Boolean {
        if (stunned > 0f || shift > 0f || submergedLeft > 0f || prophecyLeft > 0f) { brain.nextSpecialIn(1f); return false }
        val a = pick() ?: run { brain.nextSpecialIn(3f); return false }
        lastAbility = a
        current = a
        val n = spec.name(a)
        when (a) {
            MegaAbility.BARRAGE -> brain.beginSpecial(BossBrain.Special.SOUL_STORM, 1.5f, tr(R.string.megamech_x_raise_a_shield, n))
            MegaAbility.BEAM -> brain.beginSpecial(BossBrain.Special.STAR_BEAM, BEAM_CHARGE, tr(R.string.megamech_x_is_charging_raise_a_shield, n))
            MegaAbility.METEORS -> brain.beginSpecial(BossBrain.Special.DEBRIS, 1.6f, tr(R.string.megamech_x_raise_a_shield_2, n))
            MegaAbility.SUMMON -> brain.beginSpecial(BossBrain.Special.BUILD, 1.1f, tr(R.string.megamech_x_draw_a_spell_above_a_servant_to_de, n))
            MegaAbility.RITUAL -> {
                ritualFrom = foe.hp
                brain.beginSpecial(BossBrain.Special.ELIXIR, RITUAL_TIME, tr(R.string.megamech_x_hit_hard_to_break_the_ritual, n))
            }
            MegaAbility.GALE -> {
                galeDir = if (GameRandom.nextBoolean()) 1f else -1f
                v.windComing = galeDir
                val side = if (galeDir < 0f) tr(R.string.megamech_draw_on_the_right_side) else tr(R.string.megamech_draw_on_the_left_side)
                brain.beginSpecial(BossBrain.Special.GUST, 1.4f, tr(R.string.megamech_x_x_or_use_fast_lightning, n, side))
            }
            MegaAbility.SPLIT -> brain.beginSpecial(BossBrain.Special.SPLIT, 0.9f, tr(R.string.megamech_x_aim_at_the_shimmering_figure, n))
            MegaAbility.DRAIN -> brain.beginSpecial(BossBrain.Special.PULSE, 2.0f, tr(R.string.megamech_x_raise_a_shield_or_your_mana_will_b, n))
            MegaAbility.POISON -> brain.beginSpecial(BossBrain.Special.STING, 1.3f, tr(R.string.megamech_x_poisoned_heal_yourself, n))
            MegaAbility.MIRROR -> brain.beginSpecial(BossBrain.Special.DECREE, 1.1f, tr(R.string.megamech_x_don_t_cast_everything_will_come_ba, n))
            MegaAbility.SEAL -> brain.beginSpecial(BossBrain.Special.SEAL, 1.2f, tr(R.string.megamech_x_your_favorite_spell_will_be_sealed, n))
            MegaAbility.PROPHECY -> {
                val have = engine.playerSpells
                val pool = ExpansionMech.BASIC.filter { c -> have.any { it == c || ExpansionMech.basicOf(it) == c } }.ifEmpty { ExpansionMech.BASIC }
                prophecy = pool.filter { it != prophecy }.ifEmpty { pool }.random(GameRandom)
                brain.beginSpecial(BossBrain.Special.PROPHECY, 0.8f, null)
            }
            MegaAbility.DARKNESS -> {
                darkLeft = DARK_TIME
                brain.warn(tr(R.string.megamech_x_lightning_zigzag_will_light_up_the, n), 2.6f)
                brain.nextSpecialIn(DARK_TIME * 0.6f + gap())
            }
            MegaAbility.ARMOR -> {
                armorLeft = ARMOR_TIME
                brain.cue(BossBrain.Cue.ARMOR)
                brain.warn(tr(R.string.megamech_x_only_a_combo_gets_through_the_armo, n), 2.6f)
                brain.nextSpecialIn(ARMOR_TIME + gap())
            }
            MegaAbility.TIME_SLOW -> {
                slowLeft = SLOW_TIME
                brain.cue(BossBrain.Cue.TIME_SLOWED)
                brain.warn(tr(R.string.megamech_x_your_time_is_slowed_an_ice_shard_v, n), 2.8f)
                brain.nextSpecialIn(SLOW_TIME + gap())
            }
            MegaAbility.ECHO -> {
                echoLeft = ECHO_TIME
                brain.warn(tr(R.string.megamech_x_every_attack_will_come_back_twice, n), 2.4f)
                brain.nextSpecialIn(ECHO_TIME * 0.7f + gap())
            }
            MegaAbility.SANDSTORM -> {
                sandLeft = SAND_TIME
                brain.warn(tr(R.string.megamech_x_his_spells_are_hidden_raise_a_shie, n), 2.6f)
                brain.nextSpecialIn(SAND_TIME + gap())
            }
            MegaAbility.SUBMERGE -> {
                submergedLeft = SUBMERGE_TIME
                brain.cue(BossBrain.Cue.SUBMERGED)
                brain.warn(tr(R.string.megamech_x_save_mana_he_ll_come_back_with_a_g, n), 2.6f)
                brain.nextSpecialIn(999f)
            }
        }
        say(a)
        return a.charged
    }

    /** The next ability: the phase's list, never the same twice in a row, never one already running. */
    private fun pick(): MegaAbility? {
        val options = ph.abilities.filter { a ->
            a != lastAbility && when (a) {
                MegaAbility.SUMMON -> aliveTargets == 0 && brain.figures.isEmpty() && brain.fightTime - summonedAt > SUMMON_EVERY
                MegaAbility.DARKNESS -> darkLeft <= 0f
                MegaAbility.GALE -> galeLeft <= 0f
                MegaAbility.SPLIT -> brain.figures.isEmpty() && aliveTargets == 0
                MegaAbility.ARMOR -> armorLeft <= 0f
                MegaAbility.TIME_SLOW -> slowLeft <= 0f
                MegaAbility.ECHO -> echoLeft <= 0f
                MegaAbility.SANDSTORM -> sandLeft <= 0f
                MegaAbility.RITUAL -> foe.hp < foe.maxHp * 0.9f
                else -> true
            }
        }
        return options.ifEmpty { ph.abilities.filter { it.charged && it != MegaAbility.SUMMON && it != MegaAbility.SPLIT } }.randomOrNull(GameRandom)
    }

    private fun gap() = (if (enraged) 6f else 7.5f) + GameRandom.nextFloat() * 3f

    override fun releaseSpecial(sp: BossBrain.Special) {
        val a = current
        when (sp) {
            BossBrain.Special.SOUL_STORM -> {
                val n = if (enraged) 7 else 5
                for (i in 0 until n) brain.later(i * 0.22f) {
                    val curve = (i - (n - 1) / 2f) * 0.35f
                    brain.cast(Spell.FIREBALL, BARRAGE_DAMAGE * dmgK, 1.3f, ph.shot, curve = curve, mana = 0f)
                }
            }
            BossBrain.Special.STAR_BEAM -> brain.cast(Spell.LIGHTNING, BEAM_DAMAGE * dmgK, 0.5f, ShotKind.BIG_STRIKE, curve = 0f, mana = 0f)
            BossBrain.Special.DEBRIS -> for (i in 0 until 3) brain.later(i * 0.45f) {
                brain.cast(Spell.FIREBALL, METEOR_DAMAGE * dmgK, 1.1f, spec.meteor, curve = (GameRandom.nextFloat() - 0.5f) * 1.4f, mana = 0f)
            }
            BossBrain.Special.BUILD -> {
                repeat(2) { spawnTarget(spec.minion, foe.maxHp * MINION_HP) }
                summonedAt = brain.fightTime
                minionShot = MINION_SHOT_EVERY
            }
            BossBrain.Special.ELIXIR -> {
                engine.healFoe(foe.maxHp * RITUAL_HEAL)
                pop(tr(R.string.megamech_the_ritual_is_complete), spec.boss.glow)
            }
            BossBrain.Special.GUST -> galeLeft = GALE_TIME
            BossBrain.Special.SPLIT -> { brain.split(3); splitLeft = SPLIT_TIME }
            BossBrain.Special.PULSE -> brain.cast(Spell.LIGHTNING, DRAIN_DAMAGE * dmgK, 0.8f, ShotKind.VOID, curve = 0f, mana = 0f)?.let { drainShots.add(it.id) }
            BossBrain.Special.STING -> for (i in 0 until 3) brain.later(i * 0.3f) {
                brain.cast(Spell.FIREBALL, POISON_HIT * dmgK, 1.3f, ShotKind.STINGER, curve = (i - 1) * 0.6f, mana = 0f)?.let { poisonShots.add(it.id) }
            }
            BossBrain.Special.DECREE -> mirrorLeft = MIRROR_TIME
            BossBrain.Special.SEAL -> {
                val target = engine.playerSpells.filter { it.role == Role.ATTACK }.maxByOrNull { used[it.id] * 10 + (if (it == me.lastSpell) 5 else 0) }
                    ?: Spell.FIREBALL
                engine.sealSpell(Side.ME, target, SEAL_TIME)
                brain.cue(BossBrain.Cue.SEALED)
                brain.warn(target.hebrewName + tr(R.string.megamech_is_sealed_use_other_spells), 2.4f)
            }
            BossBrain.Special.PROPHECY -> {
                val want = prophecy ?: return
                prophecyLeft = PROPHECY_WINDOW
                brain.nextSpecialIn(999f)
                brain.warn(tr(R.string.bossmechstars_the_prophecy) + ExpansionMech.spellCall(want) + tr(R.string.bossmechstars_cast_it_now), PROPHECY_WINDOW)
                return
            }
            BossBrain.Special.DOOM -> brain.cast(Spell.FIREBALL, DOOM_DAMAGE * dmgK, 0.9f, ShotKind.DOOM, curve = 0f, mana = 0f)
            BossBrain.Special.TIDAL -> {
                brain.cast(Spell.FIREBALL, WAVE_DAMAGE * dmgK, 0.7f, ShotKind.TIDE, curve = 0f, mana = 0f)
                brain.cue(BossBrain.Cue.SURFACED)
            }
            else -> Unit
        }
        if (a == current) current = null
        brain.nextSpecialIn(gap())
    }

    private fun say(a: MegaAbility) {
        if (GameRandom.nextFloat() < 0.5f) brain.say(AiLines.Moment.HIT_YOU)
        if (a == MegaAbility.BEAM || a == MegaAbility.RITUAL) brain.say(AiLines.Moment.START, force = false)
    }

    // ------------------------------------------------------------------
    // Update
    // ------------------------------------------------------------------

    override fun update(dt: Float) {
        updateTargets(dt)
        cueCooldown = max(0f, cueCooldown - dt)
        shift = max(0f, shift - dt)
        stunned = max(0f, stunned - dt)
        armorLeft = max(0f, armorLeft - dt)
        mirrorLeft = max(0f, mirrorLeft - dt)
        echoLeft = max(0f, echoLeft - dt)
        darkLeft = max(0f, darkLeft - dt)
        sandLeft = max(0f, sandLeft - dt)
        if (current != null && brain.special == null && !isLasting(current!!)) current = null

        // Darkness and sand.
        v.darkness += ((if (darkLeft > 0f) 0.85f else 0f) - v.darkness) * min(1f, dt * 1.5f)
        v.sand += ((if (sandLeft > 0f) 0.9f else 0f) - v.sand) * min(1f, dt * 1.5f)

        // The gale pushes the player's spells.
        galeLeft = max(0f, galeLeft - dt)
        v.wind += ((if (galeLeft > 0f) galeDir else 0f) - v.wind) * min(1f, dt * 3f)
        if (brain.special != BossBrain.Special.GUST) v.windComing = 0f
        if (galeLeft > 0f || abs(v.wind) > 0.05f) {
            for (p in engine.projectiles) if (p.from == Side.ME && p.targetId < 0) p.drift = v.wind * StormSpiritMech.WIND_SPEED
        }

        // Slowed time.
        if (slowLeft > 0f) {
            slowLeft = max(0f, slowLeft - dt)
            me.slow = max(me.slow, min(slowLeft, 0.2f))
            for (p in engine.projectiles) if (p.from == Side.ME) p.slowFor = max(p.slowFor, 0.1f)
            if (slowLeft <= 0f) brain.cue(BossBrain.Cue.TIME_FREED)
        }
        v.timeSlow += ((if (slowLeft > 0f) 1f else 0f) - v.timeSlow) * min(1f, dt * 4f)

        // Copies.
        if (brain.figures.isNotEmpty()) {
            splitLeft = max(0f, splitLeft - dt)
            shimmer(2.4f, 0.9f)
            if (splitLeft <= 0f || brain.figures.count { it.alive } <= 1) brain.figures.clear()
        }

        // A ritual breaks when the boss takes enough damage.
        if (brain.special == BossBrain.Special.ELIXIR && foe.hp < ritualFrom - foe.maxHp * RITUAL_BREAK) {
            brain.cancelSpecial()
            current = null
            stunned = STUN_TIME
            brain.cue(BossBrain.Cue.SUCCESS)
            brain.warn(tr(R.string.megamech_you_broke_the_ritual_he_s_stunned_at), 2f)
            brain.nextSpecialIn(STUN_TIME + gap())
        }

        // Minions heal the boss and shoot (they come back a while after the last one falls).
        if (aliveTargets > 0) summonedAt = brain.fightTime
        if (aliveTargets > 0) {
            engine.healFoe(MINION_HEAL * aliveTargets * dt)
            minionShot -= dt
            if (minionShot <= 0f) {
                minionShot = MINION_SHOT_EVERY
                for (t in targets.filter { it.alive }) brain.cast(Spell.FIREBALL, MINION_DAMAGE * dmgK, 1.6f, ShotKind.SPIRIT, lane = t.lane, mana = 0f)
            }
        }

        // The prophecy runs out: doom.
        if (prophecyLeft > 0f) {
            prophecyLeft -= dt
            if (prophecyLeft <= 0f) {
                prophecyLeft = 0f
                prophecy = null
                brain.cue(BossBrain.Cue.FAILED)
                current = MegaAbility.PROPHECY
                brain.beginSpecial(BossBrain.Special.DOOM, 1.3f, tr(R.string.megamech_the_prophecy_wasn_t_fulfilled_raise))
            }
        }

        // Out of reach, then back with a wave.
        if (submergedLeft > 0f) {
            submergedLeft -= dt
            if (submergedLeft <= 0f) {
                submergedLeft = 0f
                current = MegaAbility.SUBMERGE
                brain.beginSpecial(BossBrain.Special.TIDAL, 1.4f, tr(R.string.megamech_giant_wave_raise_a_shield))
            }
        }

        checkPhase()
    }

    private fun isLasting(a: MegaAbility) = when (a) {
        MegaAbility.DARKNESS -> darkLeft > 0f
        MegaAbility.ARMOR -> armorLeft > 0f
        MegaAbility.TIME_SLOW -> slowLeft > 0f
        MegaAbility.ECHO -> echoLeft > 0f
        MegaAbility.SANDSTORM -> sandLeft > 0f
        MegaAbility.SUBMERGE -> submergedLeft > 0f
        MegaAbility.GALE -> galeLeft > 0f
        MegaAbility.MIRROR -> mirrorLeft > 0f
        MegaAbility.SPLIT -> brain.figures.isNotEmpty()
        MegaAbility.PROPHECY -> prophecyLeft > 0f
        else -> false
    }

    override fun onPhase(n: Int) {
        // Everything lasting ends; the boss shifts (can't be hurt) while the new phase begins.
        darkLeft = 0f; galeLeft = 0f; armorLeft = 0f; slowLeft = 0f; mirrorLeft = 0f; echoLeft = 0f
        sandLeft = 0f; submergedLeft = 0f; splitLeft = 0f; prophecyLeft = 0f; prophecy = null; stunned = 0f
        brain.figures.clear()
        current = null
        lastAbility = null
        shift = SHIFT_TIME
        brain.bark(spec.phaseLines[n - 2])
        brain.warn(spec.phaseWarnings[n - 2], SHIFT_TIME + 0.6f)
        brain.delayAttack(SHIFT_TIME + 0.5f)
        brain.nextSpecialIn(SHIFT_TIME + 2.5f)
    }

    // ------------------------------------------------------------------
    // Rules
    // ------------------------------------------------------------------

    override fun onPlayerHit(p: Projectile): Outcome? {
        if (submergedLeft > 0f) return Outcome.MISS
        if (mirrorLeft > 0f) return Outcome.REFLECT
        hitFigures(p)?.let { return it }
        hitTarget(p)?.let { return it }
        if (galeLeft > 0f && abs(p.lane) > StormSpiritMech.HIT_HALF_WIDTH) {
            brain.cue(BossBrain.Cue.WIND_MISS, p.lane)
            return Outcome.MISS
        }
        if (darkLeft > 0f && p.has(Spell.LIGHTNING)) {
            darkLeft = 0f
            pop(tr(R.string.megamech_the_light_is_back), 0xFFFFF0A0.toInt())
        }
        if (slowLeft > 0f && p.has(Spell.ICE)) {
            slowLeft = 0f
            brain.cue(BossBrain.Cue.TIME_FREED)
            pop(tr(R.string.megamech_time_is_released), 0xFF9FF4FF.toInt())
        }
        return null
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        if (shift > 0f) { resisted(); return 0f }
        var d = damage
        if (stunned > 0f) d *= STUNNED_K
        if (armorLeft > 0f && p.combo == null) { d *= ARMOR_K; if (cueCooldown <= 0f) { cueCooldown = 1f; brain.cue(BossBrain.Cue.ARMOR) } }
        if (darkLeft > 0f) d *= DARK_K
        val stance = ph.stance
        if (stance != null) {
            val basic = ExpansionMech.basicOf(p)
            when {
                basic == stance -> { d *= RESIST_K; resisted() }
                basic != null && basic == weakness(stance) -> { d *= WEAK_K; brain.cue(BossBrain.Cue.WEAK_HIT, p.lane) }
            }
        }
        return d
    }

    private fun resisted() {
        if (cueCooldown > 0f) return
        cueCooldown = 1f
        brain.cue(BossBrain.Cue.RESISTED)
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        val landed = outcome == Outcome.HIT || outcome == Outcome.PIERCE
        if (p.id in drainShots) {
            drainShots.remove(p.id)
            if (landed) {
                val taken = engine.drainMana(Side.ME, DRAIN_MANA)
                engine.healFoe(taken * DRAIN_HEAL)
                brain.cue(BossBrain.Cue.DRAIN, 0f, taken)
            }
        }
        if (p.id in poisonShots) {
            poisonShots.remove(p.id)
            // One poisoning per volley.
            if (landed) { ScorpionMech.poisonPlayer(engine, brain); poisonShots.clear() }
        }
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        used[spell.id]++
        val want = prophecy ?: return
        if (prophecyLeft <= 0f) return
        if (spell != want && ExpansionMech.basicOf(spell) != want) return
        prophecyLeft = 0f
        prophecy = null
        stunned = STUN_TIME
        engine.damageBoss(PROPHECY_DAMAGE)
        brain.cue(BossBrain.Cue.SUCCESS, 0f, PROPHECY_DAMAGE)
        pop(tr(R.string.megamech_the_prophecy_came_true_against_him), 0xFFC8D0FF.toInt())
        brain.nextSpecialIn(STUN_TIME + gap())
    }

    override fun shotAlpha(p: Projectile): Float = sandAlpha(p, v.sand)

    // ------------------------------------------------------------------
    // What a smart player does (balance simulation)
    // ------------------------------------------------------------------

    override fun counterSpell(): Spell? = when {
        prophecy != null && prophecyLeft > 0f -> prophecy
        slowLeft > 0f -> Spell.ICE
        darkLeft > 0f -> Spell.LIGHTNING
        ph.stance != null -> weakness(ph.stance!!)
        else -> null
    }
    override fun holdFire(): Boolean = mirrorLeft > 0f || brain.special == BossBrain.Special.DECREE || submergedLeft > 0f || shift > 0f
    override fun avoid(): Set<Spell> = setOfNotNull(ph.stance)
    override fun bestLane(): Float? = when {
        aliveTargets > 0 -> targets.first { it.alive }.lane
        brain.figures.isNotEmpty() -> brain.realLane
        else -> null
    }
    /** Armor: a smart player chains two spells into a combo. */
    override fun wantsCombos(): Boolean = armorLeft > 0f

    override fun reset() {
        super.reset()
        current = null; lastAbility = null
        darkLeft = 0f; galeLeft = 0f; armorLeft = 0f; slowLeft = 0f; mirrorLeft = 0f; echoLeft = 0f
        sandLeft = 0f; submergedLeft = 0f; splitLeft = 0f; shift = 0f; stunned = 0f
        prophecy = null; prophecyLeft = 0f; summonedAt = -999f
        drainShots.clear(); poisonShots.clear(); used.fill(0)
        v.darkness = 0f; v.sand = 0f; v.wind = 0f; v.timeSlow = 0f
    }

    override val hiddenLeft: Float get() = max(submergedLeft, shift)
    override fun reveal() {
        if (submergedLeft > 0f) submergedLeft = 0.001f
        shift = 0f
    }

    companion object {
        /** The basic attack that hurts a boss in [stance] more (lightning has no weakness). */
        fun weakness(stance: Spell): Spell? = when (stance) {
            Spell.FIREBALL -> Spell.ICE
            Spell.ICE -> Spell.FIREBALL
            else -> null
        }

        /** All of a mega boss's attacks (tuned with BossBalanceTest). */
        const val DAMAGE_K = 0.6f
        const val SHIFT_TIME = 2.6f
        const val BEAM_CHARGE = 2.6f
        const val BEAM_DAMAGE = 24f
        const val BARRAGE_DAMAGE = 5f
        const val METEOR_DAMAGE = 9f
        const val DRAIN_DAMAGE = 6f
        const val DRAIN_MANA = 45f
        const val DRAIN_HEAL = 0.3f
        const val POISON_HIT = 4f
        const val DOOM_DAMAGE = 20f
        const val WAVE_DAMAGE = 24f
        const val PROPHECY_DAMAGE = 35f
        const val PROPHECY_WINDOW = 6f
        const val MINION_HP = 0.03f
        const val MINION_HEAL = 1f
        const val MINION_DAMAGE = 5f
        const val MINION_SHOT_EVERY = 6f
        const val SUMMON_EVERY = 22f
        const val RITUAL_TIME = 3.2f
        const val RITUAL_HEAL = 0.06f
        const val RITUAL_BREAK = 0.02f
        const val STUN_TIME = 3f
        const val STUNNED_K = 1.25f
        const val DARK_TIME = 10f
        const val DARK_K = 0.7f
        const val ARMOR_TIME = 8f
        const val ARMOR_K = 0.25f
        const val SLOW_TIME = 7f
        const val MIRROR_TIME = 2.6f
        const val SEAL_TIME = 7f
        const val ECHO_TIME = 10f
        const val ECHO_DELAY = 1.5f
        const val SAND_TIME = 9f
        const val GALE_TIME = 7f
        const val SPLIT_TIME = 12f
        const val SUBMERGE_TIME = 5f
        const val RESIST_K = 0.4f
        const val WEAK_K = 1.5f
    }
}
