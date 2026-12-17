package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlin.random.Random

enum class Difficulty(
    val hebrew: String,
    val wizardName: String,
    val title: String,
    val robe: Int,
    val glow: Int,
    val thinkMin: Float,
    val thinkMax: Float,
    val drawSpeed: Float,
    val defendChance: Float,
    val reactMin: Float,
    val reactMax: Float,
    val level: Int,
    val xpWin: Int,
    val xpLoss: Int,
    /** Chance to chain a second, different attack right away for a COMBO. */
    val comboChance: Float,
) {
    EASY(tr(R.string.aiwizard_easy), tr(R.string.aiwizard_noni_the_apprentice), tr(R.string.aiwizard_a_stammering_apprentice), 0xFF3D6B4F.toInt(), 0xFF9CFFB0.toInt(), 1.5f, 2.3f, 0.9f, 0.3f, 0.5f, 0.75f, 2, 100, 30, 0.1f),
    MEDIUM(tr(R.string.aiwizard_medium), tr(R.string.aiwizard_aldra), tr(R.string.aiwizard_storm_witch), 0xFF1E3F7A.toInt(), 0xFF8FD8FF.toInt(), 1.0f, 1.6f, 1.2f, 0.55f, 0.3f, 0.48f, 8, 160, 40, 0.3f),
    HARD(tr(R.string.aiwizard_hard), tr(R.string.aiwizard_morbek), tr(R.string.boss_shadow_lord), 0xFF2A0F2E.toInt(), 0xFFFF3D5A.toInt(), 0.6f, 1.1f, 1.5f, 0.8f, 0.2f, 0.34f, 20, 250, 50, 0.5f);

    /** The AI's spells: the classic ones of its level plus a few expansion spells. */
    val spells: List<Spell>
        get() = Spell.classic.filter { it.unlockLevel <= level } + when (this) {
            EASY -> emptyList()
            MEDIUM -> listOf(Spell.POISON_CLOUD, Spell.STONE_WALL)
            HARD -> listOf(Spell.SHADOW_BOLT, Spell.EARTHQUAKE, Spell.THORNS, Spell.BUBBLE)
        }

    /** Each opponent's own outfit. */
    val gear: Gear
        get() = when (this) {
            EASY -> Gear(Hat.APPRENTICE, RobeStyle.SHORT, Staff.WAND)
            MEDIUM -> Gear(Hat.WIDE, RobeStyle.CAPE, Staff.STORM)
            HARD -> Gear(Hat.HORNS, RobeStyle.SHADOW, Staff.SKULL)
        }

    /** Chance to follow a spell with a partner on purpose for a named combo. */
    val namedComboChance: Float
        get() = when (this) { EASY -> 0.1f; MEDIUM -> 0.3f; HARD -> 0.5f }

    /** Chance to finish a pair combo with a third spell for a legendary triple. */
    val tripleChance: Float
        get() = when (this) { EASY -> 0f; MEDIUM -> 0.12f; HARD -> 0.35f }
}

/** Personality lines in Hebrew, per difficulty. */
object AiLines {
    enum class Moment { START, HIT_YOU, GOT_HIT, BLOCKED, LOW_HP, WIN, LOSE }

    private val lines: Map<Difficulty, Map<Moment, List<String>>> = mapOf(
        Difficulty.EASY to mapOf(
            Moment.START to listOf(tr(R.string.aiwizard_uh_hello_i_m_still_learning_will_you), tr(R.string.aiwizard_i_ve_read_the_whole_spellbook_well_m)),
            Moment.HIT_YOU to listOf(tr(R.string.aiwizard_wow_did_that_work), tr(R.string.aiwizard_yes_did_you_see_that), tr(R.string.aiwizard_oops_sorry_actually_not_sorry)),
            Moment.GOT_HIT to listOf(tr(R.string.aiwizard_ow_that_hurts), tr(R.string.aiwizard_wait_i_wasn_t_ready), tr(R.string.aiwizard_the_teacher_didn_t_teach_us_that)),
            Moment.BLOCKED to listOf(tr(R.string.aiwizard_the_shield_worked_mom_will_be_proud), tr(R.string.aiwizard_ha_i_blocked_it)),
            Moment.LOW_HP to listOf(tr(R.string.aiwizard_maybe_we_take_a_short_break), tr(R.string.aiwizard_i_think_i_forgot_an_important_spell)),
            Moment.WIN to listOf(tr(R.string.aiwizard_i_won_i_m_going_to_tell_everyone)),
            Moment.LOSE to listOf(tr(R.string.aiwizard_well_back_to_the_library_to_study_mo)),
        ),
        Difficulty.MEDIUM to mapOf(
            Moment.START to listOf(tr(R.string.aiwizard_the_storm_is_already_waiting_for_you), tr(R.string.aiwizard_show_me_what_you_ve_learned_young_wi)),
            Moment.HIT_YOU to listOf(tr(R.string.aiwizard_did_you_feel_the_wind), tr(R.string.aiwizard_too_predictable), tr(R.string.aiwizard_lightning_waits_for_no_one)),
            Moment.GOT_HIT to listOf(tr(R.string.aiwizard_not_a_bad_hit_for_a_beginner), tr(R.string.aiwizard_now_you_ve_angered_the_storm)),
            Moment.BLOCKED to listOf(tr(R.string.aiwizard_you_thought_i_wouldn_t_see_that_comi), tr(R.string.aiwizard_too_transparent)),
            Moment.LOW_HP to listOf(tr(R.string.aiwizard_you_re_stronger_than_i_thought), tr(R.string.aiwizard_the_storm_weakening)),
            Moment.WIN to listOf(tr(R.string.aiwizard_the_storm_always_wins)),
            Moment.LOSE to listOf(tr(R.string.aiwizard_respect_you_earned_this_victory)),
        ),
        Difficulty.HARD to mapOf(
            Moment.START to listOf(tr(R.string.aiwizard_another_soul_who_came_to_die_in_my_a), tr(R.string.aiwizard_the_shadows_whisper_your_name_with_c)),
            Moment.HIT_YOU to listOf(tr(R.string.aiwizard_weak), tr(R.string.bosslines_is_that_all_you_ve_got), tr(R.string.aiwizard_kneel)),
            Moment.GOT_HIT to listOf(tr(R.string.aiwizard_a_scratch_nothing_more), tr(R.string.aiwizard_you_ll_pay_for_that)),
            Moment.BLOCKED to listOf(tr(R.string.aiwizard_your_magic_is_as_transparent_as_glas), tr(R.string.aiwizard_i_foresaw_this_before_you_were_born)),
            Moment.LOW_HP to listOf(tr(R.string.aiwizard_no_this_can_t_be), tr(R.string.aiwizard_the_shadows_have_left_me)),
            Moment.WIN to listOf(tr(R.string.aiwizard_the_shadows_swallow_another_wizard)),
            Moment.LOSE to listOf(tr(R.string.aiwizard_this_time_you_won_but_the_shadows_re)),
        ),
    )

    fun pick(d: Difficulty, m: Moment): String = lines[d]?.get(m)?.random(GameRandom) ?: ""
}

/** Anything that controls the opponent in single player: the AI wizard or a boss. */
interface FoeBrain {
    var onLine: ((String) -> Unit)?
    fun update(dt: Float)
    fun say(m: AiLines.Moment, force: Boolean = false)
}

/**
 * The AI wizard. It "draws" each rune for a while before the spell fires (a visible tell),
 * reacts to incoming spells with a difficulty-scaled chance and delay, heals when hurt and
 * saves up for a meteor on hard.
 */
class AiWizard(private val engine: DuelEngine, val difficulty: Difficulty) : FoeBrain {
    private var think = 1.5f
    private var drawing: Spell? = null
    private var drawTime = 0f
    private var drawTotal = 1f
    private val seen = HashSet<Int>()
    private val pendingDefense = ArrayList<Pair<Float, Int>>() // (time to react, projectile id)
    override var onLine: ((String) -> Unit)? = null
    private var lineCooldown = 0f
    private var saidLowHp = false
    /** Spells cast in the current combo chain. */
    private var chain = 0

    private val foe get() = engine.foe
    private val me get() = engine.me

    override fun say(m: AiLines.Moment, force: Boolean) {
        if (!force && lineCooldown > 0f) return
        if (!force && GameRandom.nextFloat() > 0.55f) return
        lineCooldown = 4f
        onLine?.invoke(AiLines.pick(difficulty, m))
    }

    override fun update(dt: Float) {
        lineCooldown -= dt
        if (engine.phase.value != Phase.FIGHT) return

        if (!saidLowHp && foe.hp < 30f) { saidLowHp = true; say(AiLines.Moment.LOW_HP, force = true) }

        // Notice new incoming projectiles and maybe plan a defense.
        // A steam cloud on the AI hides incoming spells: it reacts later and less often.
        val blinded = foe.steam > 0f
        for (p in engine.incoming(Side.FOE)) {
            // Spells hidden by a Sandstorm are noticed only once they are close.
            if (p.concealed) continue
            if (seen.add(p.id)) {
                val chance = difficulty.defendChance * (if (p.spell == Spell.METEOR) 1.2f else 1f) * (if (blinded) 0.5f else 1f)
                if (GameRandom.nextFloat() < chance) {
                    val react = (difficulty.reactMin + GameRandom.nextFloat() * (difficulty.reactMax - difficulty.reactMin)) * (if (blinded) 2.2f else 1f)
                    pendingDefense.add(react to p.id)
                }
            }
        }
        val ready = pendingDefense.filter { it.first <= 0f }
        pendingDefense.replaceAll { (it.first - dt) to it.second }
        for (r in ready) {
            pendingDefense.remove(r)
            val stillComing = engine.incoming(Side.FOE).any { it.id == r.second }
            if (stillComing && foe.shield <= 0f && foe.vortex <= 0f && foe.wall <= 0f) startDefense()
        }

        if (drawing != null) {
            drawTime += dt
            foe.drawProgress = (drawTime / drawTotal).coerceIn(0f, 1f)
            if (drawTime >= drawTotal) {
                val s = drawing!!
                drawing = null
                foe.drawing = null
                if (!engine.castFoe(s)) { think = 0.4f; chain = 0 }
                else {
                    chain++
                    val partner = if (chain >= 3) null else if (chain == 2) tripleFinisher() else comboPartner(s)
                    if (partner != null) startDrawing(partner)
                    else if (chain >= 2) chain = 0
                    else if (s.isProjectile && GameRandom.nextFloat() < difficulty.comboChance) {
                        // Chain a different attack inside the combo window.
                        chooseAttack(exclude = s)?.let { startDrawing(it) }
                        chain = 0
                    } else chain = 0
                }
            }
            return
        }

        think -= dt
        if (think > 0f) return
        think = difficulty.thinkMin + GameRandom.nextFloat() * (difficulty.thinkMax - difficulty.thinkMin)
        chain = 0
        chooseAttack()?.let { startDrawing(it) }
    }

    private fun startDefense() {
        val canVortex = Spell.VORTEX in difficulty.spells && foe.mana >= Spell.VORTEX.manaCost &&
            foe.cooldowns[Spell.VORTEX.id] <= 0f && GameRandom.nextFloat() < 0.4f
        val canWall = !canVortex && usable(Spell.STONE_WALL) && engine.incoming(Side.FOE).size >= 2 && GameRandom.nextFloat() < 0.6f
        val spell = when {
            canVortex -> Spell.VORTEX
            canWall -> Spell.STONE_WALL
            !usable(Spell.SHIELD) && usable(Spell.STONE_WALL) -> Spell.STONE_WALL
            else -> Spell.SHIELD
        }
        if (foe.mana < spell.manaCost || foe.cooldowns[spell.id] > 0f) return
        startDrawing(spell, urgent = true)
    }

    private fun startDrawing(spell: Spell, urgent: Boolean = false) {
        drawing = spell
        drawTime = 0f
        val base = when (spell) {
            Spell.SHIELD -> 0.35f
            Spell.HEAL -> 0.3f
            Spell.ICE -> 0.45f
            Spell.FIREBALL -> 0.6f
            Spell.LIGHTNING -> 0.7f
            Spell.VORTEX -> 0.6f
            Spell.METEOR, Spell.NOVA -> 1.1f
            else -> 0.55f
        }
        // Thorns make the AI slower too.
        drawTotal = base / difficulty.drawSpeed * (if (urgent) 0.8f else 1f) * (if (foe.rooted > 0f) 1.5f else 1f)
        foe.drawing = spell
        foe.drawProgress = 0f
    }

    /** Mana the foe needs for [s] plus combo [c]. */
    private fun canAfford(s: Spell, c: Combo?): Boolean {
        val extra = if (c == null) 0f else c.extraMana() * foe.maxMana / DuelEngine.MAX_MANA
        return foe.mana >= s.manaCost + extra
    }

    private fun comboReady(c: Combo): Boolean =
        foe.comboCooldowns[c.ordinal] <= 0f && !(c.noRepeat && foe.lastNamed?.noRepeat == true) && !(c.isTriple && c in foe.usedTriples)

    /**
     * Picks a partner for [first] that makes a named combo (same mana rules as the player:
     * the spell plus the combo's extra cost), or null. Healing combos are preferred when hurt,
     * shield combos when spells are coming.
     */
    private fun comboPartner(first: Spell): Spell? {
        if (GameRandom.nextFloat() >= difficulty.namedComboChance) return null
        val threatened = engine.incoming(Side.FOE).isNotEmpty()
        val options = ArrayList<Pair<Spell, Float>>()
        for (s in difficulty.spells) {
            if (s == first || !usable(s)) continue
            val c = Combo.of(first, s) ?: continue
            if (!comboReady(c) || !canAfford(s, c)) continue
            var weight = 1f
            if (c.heals) weight = if (foe.hp < foe.maxHp * 0.5f) 2.5f else 0.3f
            if (c == Combo.FLAME_SHIELD || c == Combo.STATIC_BARRIER || c == Combo.FROST_ARMOR || c == Combo.FORTRESS || c == Combo.MIRROR) {
                weight = if (threatened) 2f else 0.4f
            }
            if (c.tier == Combo.Tier.STRONG) weight *= 1.3f
            options.add(s to weight)
        }
        return weighted(options)
    }

    /** After a pair, a third spell that completes an unused legendary triple, or null. */
    private fun tripleFinisher(): Spell? {
        if (GameRandom.nextFloat() >= difficulty.tripleChance) return null
        val a = foe.prevSpell ?: return null
        val b = foe.lastSpell ?: return null
        for (c in Combo.triples) {
            if (!c.has(a) || !c.has(b) || a == b || !comboReady(c)) continue
            val third = c.spells.first { it != a && it != b }
            if (usable(third) && canAfford(third, c)) return third
        }
        return null
    }

    private fun weighted(options: List<Pair<Spell, Float>>): Spell? {
        if (options.isEmpty()) return null
        val total = options.sumOf { it.second.toDouble() }.toFloat()
        var r = GameRandom.nextFloat() * total
        for ((s, w) in options) {
            r -= w
            if (r <= 0f) return s
        }
        return options.last().first
    }

    private fun usable(s: Spell): Boolean {
        if (s !in difficulty.spells) return false
        if (foe.cooldowns[s.id] > 0f) return false
        return foe.mana >= s.manaCost
    }

    private fun chooseAttack(exclude: Spell? = null): Spell? {
        if (usable(Spell.METEOR) && GameRandom.nextFloat() < 0.35f) return Spell.METEOR
        if (foe.hp < 40f && usable(Spell.HEAL) && GameRandom.nextFloat() < 0.5f) return Spell.HEAL
        // On hard, save mana for a meteor sometimes.
        if (difficulty == Difficulty.HARD && exclude == null && foe.mana > 75f && GameRandom.nextFloat() < 0.15f) return null
        val options = ArrayList<Pair<Spell, Float>>()
        if (usable(Spell.FIREBALL) && exclude != Spell.FIREBALL) options.add(Spell.FIREBALL to 3f)
        if (usable(Spell.ICE) && exclude != Spell.ICE) options.add(Spell.ICE to (if (me.mana > 70f) 3f else 1.5f))
        if (usable(Spell.LIGHTNING) && exclude != Spell.LIGHTNING) options.add(Spell.LIGHTNING to (if (me.shield > 0f) 0.5f else 2.5f))
        if (usable(Spell.POISON_CLOUD) && exclude != Spell.POISON_CLOUD && foe.venom <= 0f) options.add(Spell.POISON_CLOUD to 1.2f)
        if (usable(Spell.SHADOW_BOLT) && exclude != Spell.SHADOW_BOLT) options.add(Spell.SHADOW_BOLT to (if (me.shield > 0f) 2.5f else 1.5f))
        if (usable(Spell.EARTHQUAKE) && exclude != Spell.EARTHQUAKE && me.stun <= 0f) options.add(Spell.EARTHQUAKE to 1.2f)
        if (usable(Spell.THORNS) && exclude != Spell.THORNS && me.rooted <= 0f) options.add(Spell.THORNS to 0.8f)
        if (foe.hp < 60f && usable(Spell.BUBBLE) && foe.guard <= 0f) options.add(Spell.BUBBLE to 0.8f)
        if (options.isEmpty()) return null
        val total = options.sumOf { it.second.toDouble() }.toFloat()
        var r = GameRandom.nextFloat() * total
        for ((s, w) in options) {
            r -= w
            if (r <= 0f) return s
        }
        return options.last().first
    }
}
