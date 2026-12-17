package com.spellcast.duel.game


import com.spellcast.duel.R
import com.spellcast.duel.tr
/**
 * Named combos. Every pair of two different spells cast within [Spell.COMBO_WINDOW] is a combo:
 * 26 spells make 325 pairs. Of those, the classic 21 and 27 more are *signature* combos with
 * their own effect and look (the Blink family, "Blink + any attack", is one of them); the rest
 * are generated from the two spells' roles and elements (see [Recipe]). On top of that 16 secret
 * triples fire when three different spells are cast within [TRIPLE_WINDOW]. Order never matters.
 *
 * Costs and limits (on top of the spells' own mana):
 *  - regular pair: +10% of max mana, strong pair (Meteor, Nova or a 40+ mana spell): +20%,
 *    triple: +35%. Combos with Nova are free (Nova already takes all the mana);
 *  - a dual cast (both hands) of a pair: +5% more, and the combo is 30% stronger;
 *  - the same combo has an 8 s cooldown; a triple works once per duel;
 *  - Fortress and Divine Protection can't follow each other (or themselves);
 *  - combo heals are halved while the caster is above 70% HP;
 *  - defensive and healing combos tire the caster: each one makes the next within ~12 s 20%
 *    weaker (down to 40%), so turtling can't stretch a duel forever.
 *
 * ## Balance table
 * "Value" counts 1 HP of damage dealt or healed as 1. The spells' own values (a 40% shield /
 * dodge rate assumed for the opponent): Fire 14, Lightning 12, Ice 15 (9 + mana slow), Shield 8
 * (blocks ~0.55 of a 14-damage attack), Vortex 10, Heal 16, Meteor 34 (70 mana); expansion
 * spells about their damage, or 8..12 for self spells.
 * The combo's bonus is on top of both spells, so the gain is bonus / (value A + value B).
 * Target: +25..40% (never double); legendary triples aim for ~+40% of three spells.
 *
 * | Combo             | Pair value | Combo bonus                                          | Gain | Extra mana |
 * |-------------------|-----------:|------------------------------------------------------|-----:|-----------:|
 * | Steam Cloud       | 29 | blinds 3 s: foe defends half as often ≈ 9                    | 31%  | 10 |
 * | Shatter           | 27 | lightning ×1.75 on a slowed foe ≈ 9                          | 33%  | 10 |
 * | Firestorm         | 26 | 3 dps × 3 s = 9 (halved by shield)                           | 35%  | 10 |
 * | Mirror Wall       | 18 | 2 reflections in 6 s, ~25% used each ≈ 6                     | 33%  | 10 |
 * | Sanctuary         | 24 | 2 hp/s × 3.5 s = 7 + a longer shield ≈ 9                     | 37%  | 10 |
 * | Flame Shield      | 22 | 3 s shield (+2) + burn 3 dps × 3 s on a block (×0.55) ≈ 7    | 32%  | 10 |
 * | Fire Tornado      | 24 | 6 + burn 1.5 × 2 s + eats weak shots ≈ 8                     | 33%  | 10 |
 * | Phoenix           | 30 | 8 damage + heals a third (2.7) ≈ 10.7                        | 36%  | 10 |
 * | Static Barrier    | 20 | 3 s shield (+2) + 1 s stun on a block (≈ 5 × 0.55)           | 30%  | 10 |
 * | Storm Eye         | 22 | chain lightning 2 × 4 = 8                                    | 36%  | 10 |
 * | Adrenaline        | 28 | cooldowns −40% for 4 s ≈ one extra cast's edge ≈ 8           | 29%  | 10 |
 * | Frost Armor       | 23 | 3 s shield (+2) + 5 s mana slow on a block ≈ 7               | 30%  | 10 |
 * | Blizzard          | 25 | foe shots half speed for 3 s (easy blocks) + 2 s slow ≈ 8    | 32%  | 10 |
 * | Frozen Heart      | 31 | heal 8 + cleanse (avg ≈ 3) ≈ 11                              | 35%  | 10 |
 * | Meteor Shower     | 48 | 5 × 8 = 40 instead of 34, a shield stops only one ≈ 12       | 25%  | 20 |
 * | Thunder Star      | 46 | +4 damage + 1.5 s stun ≈ 12                                  | 26%  | 20 |
 * | Fortress          | 42 | 2 s of no damage at all (≈ 2 s × 5 dps) + shield ≈ 12        | 29%  | 20 |
 * | Comet             | 49 | +6 damage + 1.5 s freeze ≈ 14                                | 29%  | 20 |
 * | Life Drain        | 26 | 1.6 dps stolen for 3 s: 4.8 + 4.8 heal ≈ 9.6                 | 37%  | 20 |
 * | Black Hole        | 44 | swallows ~1 shot (≈ 8) + 10 explosion (half if shielded)≈ 15 | 34%  | 20 |
 * | Starfall Blessing | 50 | heal 10 + 7 unblockable damage ≈ 17                          | 34%  | 20 |
 * | Eclipse           | 33 | 8 unblockable + 2.5 s blind (≈ 4) ≈ 12                       | 36%  | 20 |
 * | Future Meteor     | 46 | a 20-damage meteor 2.5 s later (blocked ~40%) ≈ 12           | 26%  | 20 |
 * | Forest Fire       | 22 | burn 3 dps × 3 s + 1.5 s more roots ≈ 8                      | 36%  | 10 |
 * | Gas Blast         | 28 | 8 shield-piercing damage (12 on a poisoned foe) ≈ 9          | 32%  | 10 |
 * | Avalanche         | 28 | 3 × 4 shards (blockable) + 0.8 s freeze ≈ 9                  | 32%  | 10 |
 * | Eruption          | 44 | 4 × 5 lava drops, a shield stops one ≈ 14                    | 32%  | 20 |
 * | Holy Light        | 32 | heal 10 + cleanse + 5 s status guard ≈ 12                    | 38%  | 20 |
 * | Dark Pact         | 25 | 10 unblockable shadow damage                                 | 40%  | 10 |
 * | Mana Storm        | 26 | 12 mana stolen (≈ 4) + 4..12 damage ≈ 9                      | 35%  | 10 |
 * | Decoy Army        | 20 | 2 more decoy charges, ~30% used ≈ 7                          | 35%  | 10 |
 * | Spirit Storm      | 27 | 4 × 3 lightning spirits (×0.6 through shields) ≈ 9           | 33%  | 10 |
 * | Event Horizon     | 30 | swallows every incoming shot (≈ 8) + 1 s stun ≈ 11           | 37%  | 20 |
 * | Glass Storm       | 24 | 5 × 2.5 hidden shards (hard to block) ≈ 9                    | 37%  | 10 |
 * | Crystal Prison    | 21 | 1.2 s freeze ≈ 7                                             | 33%  | 10 |
 * | Bubble Shield     | 20 | 3.5 s shield (+3) + heal 6 on a block (×0.55) ≈ 6            | 30%  | 10 |
 * | Supernova         | 48 | 12 unblockable + 2 s blind ≈ 15                              | 31%  | 0  |
 * | Cursed Earth      | 22 | 6 s curse (+20% damage ≈ 5) + 0.5 s stun ≈ 7                 | 32%  | 10 |
 * | Ambush (Blink+atk)| 8+A| an echo of 45% of the attack that ignores shields & walls    | 30%  | 10/20 |
 * | Elemental Storm   | 41 | 10 unblockable + burn 2 × 3 s + slow ≈ 16                    | 39%  | 35 |
 * | Divine Protection | 34 | reflect everything 2.5 s (≈ 10) + 1.5 hp/s ≈ 14              | 41%  | 35 |
 * | Apocalypse        | 56 | 24 unblockable                                               | 43%  | 35 |
 * | Rebirth           | 64 | back to 50% from <25%, else heal 20 (≈ 22 typical)           | 34%  | 35 |
 * | Ice Age           | 33 | foe and its shots frozen 2.5 s ≈ 12.5                        | 38%  | 35 |
 * | Plasma Storm      | 36 | 3.5 dps × 4 s = 14, ignores shields                          | 39%  | 35 |
 * | Dawn              | 36 | heal 14 + cleanse + 6 s guard + 2 s shield ≈ 15              | 42%  | 35 |
 * | Ancient Forest    | 44 | 5 s roots + 3 dps × 5 s venom + 1.5 hp/s × 5 s ≈ 18          | 41%  | 35 |
 * | Eternal Night     | 38 | 16 unblockable + 6 s curse ≈ 16 (×fatigue-free)              | 42%  | 35 |
 * | Star Collapse     | 41 | swallows incoming (≈ 6) + 12 unblockable ≈ 15                | 37%  | 35 |
 * | Volcano           | 42 | 4 × 4 lava drops + burn 2 × 3 s ≈ 16                         | 38%  | 35 |
 * | Time Loop         | 30 | cooldowns reset + 25 mana + foe shots frozen 2 s ≈ 12        | 40%  | 35 |
 * | Trickster         | 30 | 2 more decoy charges + 5 s hidden shots ≈ 12                 | 40%  | 35 |
 * | Spirit Host       | 32 | 6 × 2.5 spirit shots (blockable) ≈ 12                        | 38%  | 35 |
 * | Prism             | 40 | 4 × 4 unblockable beams ≈ 16                                 | 40%  | 35 |
 * | Plague            | 40 | venom 3 dps × 5 s + 5 s curse ≈ 16                           | 40%  | 35 |
 *
 * Generated pairs (A = the attack's damage, its "punch"; status = the other spell's effect):
 *
 * | Recipe                     | Bonus                                              | Typical gain |
 * |----------------------------|----------------------------------------------------|-------------:|
 * | Fusion (attack + attack)   | merged shot of 30% of both + both elements' status | 30..38%      |
 * | Strike (attack + control)  | echo of 25% of A + the control status at half      | 28..35%      |
 * | Counter (attack + defense) | echo of 25% of A + a 1.5 s shield                  | 28..32%      |
 * | Leech (attack + heal)      | echo of 20% of A that heals 40% of A               | 27..33%      |
 * | Charged (attack + utility) | echo of 25% of A + 10 mana back                    | 30..36%      |
 * | Shelter (defense + heal)   | 1.5 s shield + 1.5 hp/s for 4 s                    | 30%          |
 * | Bulwark (defense + defense)| 2.5 s shield                                       | 28%          |
 * | Trap (defense + control)   | 1.5 s shield + the control status at 0.75          | 30..35%      |
 * | Binding (control + control)| both statuses again at 0.6                         | 30..36%      |
 * | Purify (heal + control)    | cleanse + heal 5 + the control status at half      | 32%          |
 * | Spring (heal + heal)       | heal 8 + cleanse + 4 s guard                       | 36%          |
 * | Surge (utility + other)    | 15 mana back + every cooldown 1 s shorter          | 30%          |
 *
 * Per mana the combos are close to neutral (e.g. Firestorm: 35 value for 55 mana vs 26 for
 * 45), so they reward timing and variety rather than spamming, and the 8 s cooldown stops
 * repeats. A dual cast adds +5 mana and makes the bonus ×1.3. ComboTest.generatedCombosStayInBalance
 * checks the generated recipes against these targets, and EngineSimulationTest runs full duels
 * with every loadout to make sure they still end.
 */
class Combo private constructor(
    /** Stable name for saves (the old enum names for the classic 27). */
    val key: String,
    val hebrewName: String,
    val spells: List<Spell>,
    val color: Int,
    val glow: Int,
    val description: String,
    val tier: Tier,
    /** How a generated combo works; [Recipe.SIGNATURE] for hand-made ones. */
    val recipe: Recipe,
) {
    enum class Tier(val extraMana: Float, val hebrew: String) {
        REGULAR(10f, tr(R.string.combo_regular)), STRONG(20f, tr(R.string.combo_strong)), TRIPLE(35f, tr(R.string.combo_legendary))
    }

    /**
     * What a generated combo does, from the roles of its two spells. [nouns] name it (with the
     * element pair's word); later nouns are used when an earlier one would repeat a name.
     */
    enum class Recipe(val nouns: List<String>) {
        SIGNATURE(emptyList()),
        /** Blink + an attack: the attack strikes from an unexpected side. */
        AMBUSH(emptyList()),
        FUSION(listOf(tr(R.string.combo_fusion), tr(R.string.combo_smelting), tr(R.string.combo_union), tr(R.string.combo_weave), tr(R.string.combo_crucible), tr(R.string.spell_heart), tr(R.string.combo_core), tr(R.string.combo_soul))),
        STRIKE(listOf(tr(R.string.combo_strike), tr(R.string.combo_grip), tr(R.string.combo_shock), tr(R.string.combo_blow), tr(R.string.combo_pincer), tr(R.string.combo_claws), tr(R.string.combo_clutch), tr(R.string.combo_tempest))),
        COUNTER(listOf(tr(R.string.combo_revenge), tr(R.string.combo_repel), tr(R.string.combo_sting), tr(R.string.combo_riposte), tr(R.string.combo_thorn), tr(R.string.combo_spike), tr(R.string.combo_sword_shield), tr(R.string.combo_spark))),
        LEECH(listOf(tr(R.string.combo_drain), tr(R.string.combo_bite), tr(R.string.combo_thirst), tr(R.string.combo_theft), tr(R.string.combo_hunger), tr(R.string.combo_siphon), tr(R.string.combo_breath), tr(R.string.combo_taste))),
        CHARGED(listOf(tr(R.string.combo_charge), tr(R.string.combo_burst), tr(R.string.combo_leap), tr(R.string.combo_thrust), tr(R.string.combo_spark), tr(R.string.combo_engine), tr(R.string.combo_pulse), tr(R.string.combo_flash))),
        SHELTER(listOf(tr(R.string.combo_shelter), tr(R.string.combo_refuge), tr(R.string.combo_haven), tr(R.string.combo_nursery), tr(R.string.combo_nest), tr(R.string.combo_oasis), tr(R.string.combo_embrace), tr(R.string.combo_canopy))),
        BULWARK(listOf(tr(R.string.combo_wall), tr(R.string.combo_rampart), tr(R.string.combo_armor), tr(R.string.combo_tower), tr(R.string.combo_dome), tr(R.string.combo_mantle), tr(R.string.combo_belt), tr(R.string.combo_fence))),
        TRAP(listOf(tr(R.string.combo_trap), tr(R.string.combo_snare), tr(R.string.combo_net), tr(R.string.combo_web), tr(R.string.combo_dragnet), tr(R.string.combo_swamp), tr(R.string.combo_prison), tr(R.string.combo_circle))),
        BINDING(listOf(tr(R.string.combo_chains), tr(R.string.combo_shackles), tr(R.string.combo_manacles), tr(R.string.combo_ropes), tr(R.string.combo_knot), tr(R.string.combo_spell), tr(R.string.combo_grip), tr(R.string.combo_captivity))),
        PURIFY(listOf(tr(R.string.combo_purification), tr(R.string.combo_refining), tr(R.string.combo_bath), tr(R.string.combo_cleansing), tr(R.string.combo_blessing), tr(R.string.combo_remedy), tr(R.string.combo_immersion), tr(R.string.combo_clarity))),
        SPRING(listOf(tr(R.string.combo_spring), tr(R.string.combo_fountain), tr(R.string.combo_well), tr(R.string.combo_dew), tr(R.string.combo_source), tr(R.string.combo_stream), tr(R.string.combo_rain), tr(R.string.combo_lake))),
        SURGE(listOf(tr(R.string.combo_current), tr(R.string.combo_plenty), tr(R.string.survivalscreens_wave), tr(R.string.combo_treasure), tr(R.string.combo_river), tr(R.string.combo_source), tr(R.string.combo_flood), tr(R.string.combo_tide))),
    }

    /** Position in [entries]; the network code and cooldown slot. */
    var ordinal: Int = 0
        private set

    /** Saves use [key]; kept as `name` so older code reads naturally. */
    val name: String get() = key

    /** Network code: 0 = no combo, 1 = (old) generic combo, 2+ = combo. */
    val code: Int get() = FIRST_CODE + ordinal

    val isTriple: Boolean get() = spells.size == 3
    /** One of the 27 combos of the classic seven spells. */
    val isClassic: Boolean get() = ordinal < CLASSIC_COUNT

    /** Hand-made (its own effect and look), not generated. */
    val isSignature: Boolean get() = recipe == Recipe.SIGNATURE || recipe == Recipe.AMBUSH
    val a: Spell get() = spells[0]
    val b: Spell get() = spells[1]

    /** Extra mana for this combo; a dual cast pays [DUAL_EXTRA] more. Combos with Nova are free. */
    fun extraMana(dual: Boolean = false): Float =
        if (Spell.NOVA in spells) 0f else tier.extraMana + if (dual) DUAL_EXTRA else 0f

    /** Wizard level needed for all spells of the combo. */
    val unlockLevel: Int get() = spells.maxOf { it.unlockLevel }

    fun has(s: Spell) = s in spells

    fun partnerOf(s: Spell): Spell? = if (isTriple || s !in spells) null else spells.first { it != s }

    /** Can't be used right after itself or the other one of the pair (anti-stalling). */
    val noRepeat: Boolean get() = this == FORTRESS || this == DIVINE_PROTECTION

    /** Heals the caster (healing is halved above 70% HP). */
    val heals: Boolean get() = this in HEALING || recipe == Recipe.LEECH || recipe == Recipe.SHELTER ||
        recipe == Recipe.PURIFY || recipe == Recipe.SPRING

    /** Defends or heals: tires the caster (see [FATIGUE_STEP]). */
    val defensive: Boolean get() = heals || this in GUARDING || recipe == Recipe.SHELTER || recipe == Recipe.BULWARK ||
        recipe == Recipe.TRAP || recipe == Recipe.COUNTER

    /** The attack spell of a generated combo (the stronger one for a fusion), if any. */
    val attack: Spell? get() = spells.filter { it.role == Role.ATTACK }.maxByOrNull { punch(it) }
    /** The control spells of the combo. */
    val controls: List<Spell> get() = spells.filter { it.role == Role.CONTROL }

    override fun toString() = key

    companion object {
        const val NONE = 0
        const val GENERIC = 1
        private const val FIRST_CODE = 2
        /** The classic combos come first (and keep their codes and names). */
        const val CLASSIC_COUNT = 27

        /** Three different spells within this many seconds make a triple. */
        const val TRIPLE_WINDOW = 2.5f
        /** The same combo can't be used again for this long. */
        const val COOLDOWN = 8f
        const val DUAL_EXTRA = 5f
        /** A dual-cast combo is this much stronger. */
        const val DUAL_K = 1.3f
        /** Combo heals are multiplied by this above [HEAL_CAP_FRACTION] of max HP. */
        const val HIGH_HP_HEAL = 0.5f
        const val HEAL_CAP_FRACTION = 0.7f
        /** Each defensive or healing combo makes the next ones this much weaker... */
        const val FATIGUE_STEP = 0.2f
        /** ...down to this... */
        const val FATIGUE_MIN = 0.4f
        /** ...and the fatigue wears off at one step per this many seconds. */
        const val FATIGUE_DECAY = 12f

        const val STEAM_TIME = 3f
        const val FIRESTORM_TIME = 3f
        const val FIRESTORM_DPS = 3f
        const val FIRESTORM_TICK = 0.6f
        const val MIRROR_CHARGES = 2
        const val MIRROR_TIME = 6f
        const val SANCTUARY_TIME = 3.5f
        const val SANCTUARY_HPS = 2f
        const val SANCTUARY_TICK = 1f
        /** Shatter multiplies damage by 1 + this × strength. */
        const val SHATTER_BONUS = 0.75f

        const val SHIELD_COMBO_TIME = 3f
        const val FLAME_BURN_DPS = 3f
        const val BURN_TIME = 3f
        const val BURN_TICK = 0.5f
        const val STATIC_STUN = 1f
        const val FROST_ARMOR_SLOW = 5f
        const val TORNADO_DAMAGE = 6f
        const val TORNADO_TRAVEL = 2.6f
        const val TORNADO_BURN_DPS = 1.5f
        const val TORNADO_BURN_TIME = 2f
        const val PHOENIX_DAMAGE = 8f
        const val PHOENIX_TRAVEL = 1.1f
        const val PHOENIX_HEAL_FRACTION = 1f / 3f
        const val SHOWER_COUNT = 5
        const val SHOWER_DAMAGE = 8f
        const val SHOWER_GAP = 0.6f
        const val SHOWER_TRAVEL = 1.2f
        const val STORM_EYE_DAMAGE = 4f
        const val ADRENALINE_TIME = 4f
        const val ADRENALINE_COOLDOWN = 0.6f
        const val THUNDER_STAR_DAMAGE = 4f
        const val THUNDER_STAR_STUN = 1.5f
        const val FORTRESS_TIME = 2f
        const val BLIZZARD_TIME = 3f
        const val BLIZZARD_SLOW = 2f
        const val FROZEN_HEART_HEAL = 8f
        const val COMET_DAMAGE = 6f
        const val COMET_FREEZE = 1.5f
        const val DRAIN_TIME = 3f
        const val DRAIN_DPS = 1.6f
        const val DRAIN_TICK = 0.5f
        const val BLACK_HOLE_DAMAGE = 10f
        const val BLACK_HOLE_TRAVEL = 1.8f
        const val STARFALL_HEAL = 10f
        const val STARFALL_DAMAGE = 7f
        const val STARFALL_DELAY = 0.6f
        const val ELEMENTAL_DAMAGE = 10f
        const val ELEMENTAL_BURN_DPS = 2f
        const val DIVINE_TIME = 2.5f
        const val DIVINE_HPS = 1.5f
        const val APOCALYPSE_DAMAGE = 24f
        const val REBIRTH_LOW = 0.25f
        const val REBIRTH_TO = 0.5f
        const val REBIRTH_HEAL = 20f
        const val ICE_AGE_TIME = 2.5f
        const val PLASMA_DPS = 3.5f
        const val PLASMA_TIME = 4f
        const val LEGENDARY_TRAVEL = 1.1f

        // ---- signature pairs of the expansion ----
        const val ECLIPSE_BLIND = 2.5f
        const val ECLIPSE_DAMAGE = 8f
        const val FUTURE_DELAY = 2.5f
        const val FUTURE_DAMAGE = 20f
        const val FUTURE_TRAVEL = 0.55f
        /** Meteor after one's own Time Stop (or the other way round) costs this much of its mana. */
        const val FUTURE_COST_K = 0.5f
        const val FOREST_FIRE_DPS = 3f
        const val FOREST_FIRE_ROOT = 1.5f
        const val GAS_DAMAGE = 8f
        const val GAS_POISONED_K = 1.5f
        const val AVALANCHE_SHARDS = 3
        const val AVALANCHE_DAMAGE = 4f
        const val AVALANCHE_FREEZE = 0.8f
        const val ERUPTION_DROPS = 4
        const val ERUPTION_DAMAGE = 5f
        const val HOLY_HEAL = 10f
        const val HOLY_GUARD = 5f
        const val DARK_PACT_DAMAGE = 10f
        const val MANA_STORM_STEAL = 12f
        const val MANA_STORM_BASE = 4f
        const val MANA_STORM_MAX = 12f
        const val DECOY_EXTRA = 2
        const val DECOY_ARMY_TIME = 8f
        const val SPIRITS = 4
        const val SPIRIT_DAMAGE = 3f
        const val HORIZON_STUN = 1f
        const val GLASS_SHARDS = 5
        const val GLASS_DAMAGE = 2.5f
        const val PRISON_FREEZE = 1.2f
        const val BUBBLE_SHIELD_TIME = 3.5f
        const val BUBBLE_BLOCK_HEAL = 6f
        const val SUPERNOVA_DAMAGE = 12f
        const val SUPERNOVA_BLIND = 2f
        const val CURSED_EARTH_TIME = 6f
        const val CURSED_EARTH_STUN = 0.5f
        /** The Blink family: an echo of this much of the attack that ignores shields and walls. */
        const val AMBUSH_K = 0.45f

        // ---- triples of the expansion ----
        const val DAWN_HEAL = 14f
        const val DAWN_GUARD = 6f
        const val DAWN_SHIELD = 2f
        const val FOREST_ROOT = 5f
        const val FOREST_VENOM_DPS = 3f
        const val FOREST_TIME = 5f
        const val FOREST_HPS = 1.5f
        const val NIGHT_DAMAGE = 16f
        const val NIGHT_CURSE = 6f
        const val COLLAPSE_DAMAGE = 12f
        const val VOLCANO_DROPS = 4
        const val VOLCANO_DAMAGE = 4f
        const val LOOP_MANA = 25f
        const val LOOP_FREEZE = 2f
        const val TRICKSTER_SAND = 5f
        const val HOST_SHOTS = 6
        const val HOST_DAMAGE = 2.5f
        const val PRISM_BEAMS = 4
        const val PRISM_DAMAGE = 4f
        const val PLAGUE_DPS = 3f
        const val PLAGUE_TIME = 5f

        // ---- generated recipes ----
        const val FUSION_K = 0.3f
        const val ECHO_K = 0.25f
        const val LEECH_ECHO_K = 0.2f
        const val LEECH_HEAL_K = 0.4f
        const val ECHO_MIN = 3f
        const val STRIKE_STATUS_K = 0.5f
        const val COUNTER_SHIELD = 1.5f
        const val CHARGED_MANA = 10f
        const val SHELTER_SHIELD = 1.5f
        const val SHELTER_HPS = 1.5f
        const val SHELTER_TIME = 4f
        const val BULWARK_SHIELD = 2.5f
        const val TRAP_SHIELD = 1.5f
        const val TRAP_STATUS_K = 0.75f
        const val BINDING_STATUS_K = 0.6f
        const val PURIFY_HEAL = 5f
        const val PURIFY_STATUS_K = 0.5f
        const val SPRING_HEAL = 8f
        const val SPRING_GUARD = 4f
        const val SURGE_MANA = 15f
        const val SURGE_COOLDOWN = 1f

        /** Combos declared by hand, in order (their position is their network code). */
        private val registry = ArrayList<Combo>()

        private fun sig(key: String, name: String, spells: List<Spell>, color: Int, glow: Int, desc: String, tier: Tier): Combo =
            Combo(key, name, spells, color, glow, desc, tier, Recipe.SIGNATURE).also { it.ordinal = registry.size; registry.add(it) }


        // ---- the classic combos ----
        val STEAM = sig(
            "STEAM", tr(R.string.combo_steam_cloud), listOf(Spell.FIREBALL, Spell.ICE), 0xFFCFE3EE.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_a_thick_steam_cloud_covers_the_oppon), Tier.REGULAR,
        )
        val SHATTER = sig(
            "SHATTER", tr(R.string.combo_shatter), listOf(Spell.LIGHTNING, Spell.ICE), 0xFF6FE4FF.toInt(), 0xFFE6FCFF.toInt(),
            tr(R.string.combo_if_the_opponent_is_slowed_by_ice_the), Tier.REGULAR,
        )
        val FIRESTORM = sig(
            "FIRESTORM", tr(R.string.combo_firestorm), listOf(Spell.FIREBALL, Spell.LIGHTNING), 0xFFFF5A1F.toInt(), 0xFFFFD060.toInt(),
            tr(R.string.combo_a_rain_of_fire_falls_on_the_opponent), Tier.REGULAR,
        )
        val MIRROR = sig(
            "MIRROR", tr(R.string.combo_mirror_wall), listOf(Spell.SHIELD, Spell.VORTEX), 0xFFC8B4FF.toInt(), 0xFFF4EEFF.toInt(),
            tr(R.string.combo_a_mirror_wall_reflects_the_next_2_sp), Tier.REGULAR,
        )
        val SANCTUARY = sig(
            "SANCTUARY", tr(R.string.combo_sanctuary), listOf(Spell.HEAL, Spell.SHIELD), 0xFFFFD96A.toInt(), 0xFFFFF6D0.toInt(),
            tr(R.string.combo_a_long_shield_plus_steady_healing_of), Tier.REGULAR,
        )
        val FLAME_SHIELD = sig(
            "FLAME_SHIELD", tr(R.string.combo_flame_shield), listOf(Spell.FIREBALL, Spell.SHIELD), 0xFFFF7A1A.toInt(), 0xFFFFC040.toInt(),
            tr(R.string.combo_a_burning_shield_for_3_seconds_whoev), Tier.REGULAR,
        )
        val FIRE_TORNADO = sig(
            "FIRE_TORNADO", tr(R.string.combo_fire_tornado), listOf(Spell.FIREBALL, Spell.VORTEX), 0xFFFF6A20.toInt(), 0xFFFFE070.toInt(),
            tr(R.string.combo_a_spinning_fire_tornado_slowly_moves), Tier.REGULAR,
        )
        val PHOENIX = sig(
            "PHOENIX", tr(R.string.combo_phoenix), listOf(Spell.FIREBALL, Spell.HEAL), 0xFFFF8A2A.toInt(), 0xFFFFF0A0.toInt(),
            tr(R.string.combo_a_firebird_flies_at_the_opponent_whe), Tier.REGULAR,
        )
        val STATIC_BARRIER = sig(
            "STATIC_BARRIER", tr(R.string.combo_static_barrier), listOf(Spell.LIGHTNING, Spell.SHIELD), 0xFF8FD8FF.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_a_crackling_shield_for_3_seconds_who), Tier.REGULAR,
        )
        val STORM_EYE = sig(
            "STORM_EYE", tr(R.string.combo_eye_of_the_storm), listOf(Spell.LIGHTNING, Spell.VORTEX), 0xFF9C8CFF.toInt(), 0xFFE6E0FF.toInt(),
            tr(R.string.combo_chain_lightning_jumps_and_hits_the_o), Tier.REGULAR,
        )
        val ADRENALINE = sig(
            "ADRENALINE", tr(R.string.combo_adrenaline), listOf(Spell.LIGHTNING, Spell.HEAL), 0xFFFFE04A.toInt(), 0xFFFFFFC0.toInt(),
            tr(R.string.combo_for_4_seconds_the_cooldowns_of_all_y), Tier.REGULAR,
        )
        val FROST_ARMOR = sig(
            "FROST_ARMOR", tr(R.string.combo_frost_armor), listOf(Spell.SHIELD, Spell.ICE), 0xFFA8F0FF.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_a_crystal_shield_for_3_seconds_whoev), Tier.REGULAR,
        )
        val BLIZZARD = sig(
            "BLIZZARD", tr(R.string.combo_blizzard), listOf(Spell.ICE, Spell.VORTEX), 0xFFDFF6FF.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_a_snowstorm_slows_all_the_opponent_s), Tier.REGULAR,
        )
        val FROZEN_HEART = sig(
            "FROZEN_HEART", tr(R.string.combo_frozen_heart), listOf(Spell.ICE, Spell.HEAL), 0xFF7FD8FF.toInt(), 0xFFE0FFFF.toInt(),
            tr(R.string.combo_medium_healing_that_also_clears_ever), Tier.REGULAR,
        )
        val METEOR_SHOWER = sig(
            "METEOR_SHOWER", tr(R.string.combo_meteor_shower), listOf(Spell.FIREBALL, Spell.METEOR), 0xFFFF4A10.toInt(), 0xFFFFC060.toInt(),
            tr(R.string.combo_instead_of_one_meteor_5_small_meteor), Tier.STRONG,
        )
        val THUNDER_STAR = sig(
            "THUNDER_STAR", tr(R.string.combo_thunder_star), listOf(Spell.LIGHTNING, Spell.METEOR), 0xFFB8E0FF.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_the_meteor_is_wrapped_in_lightning_a), Tier.STRONG,
        )
        val FORTRESS = sig(
            "FORTRESS", tr(R.string.combo_fortress), listOf(Spell.SHIELD, Spell.METEOR), 0xFFD8C49A.toInt(), 0xFFFFF2C8.toInt(),
            tr(R.string.combo_a_huge_stone_dome_2_seconds_in_which), Tier.STRONG,
        )
        val COMET = sig(
            "COMET", tr(R.string.combo_comet), listOf(Spell.ICE, Spell.METEOR), 0xFF9FF4FF.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_an_ice_comet_that_freezes_the_oppone), Tier.STRONG,
        )
        val LIFE_DRAIN = sig(
            "LIFE_DRAIN", tr(R.string.combo_life_drain), listOf(Spell.VORTEX, Spell.HEAL), 0xFF5CFF7A.toInt(), 0xFFC8FFD0.toInt(),
            tr(R.string.combo_a_green_beam_steals_life_from_the_op), Tier.STRONG,
        )
        val BLACK_HOLE = sig(
            "BLACK_HOLE", tr(R.string.combo_black_hole), listOf(Spell.VORTEX, Spell.METEOR), 0xFF8A5CFF.toInt(), 0xFFE2C6FF.toInt(),
            tr(R.string.combo_a_black_hole_swallows_all_the_oppone), Tier.STRONG,
        )
        val STARFALL = sig(
            "STARFALL", tr(R.string.combo_starfall), listOf(Spell.HEAL, Spell.METEOR), 0xFFFFE89A.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_stars_fall_on_you_big_heal_and_on_th), Tier.STRONG,
        )
        val ELEMENTAL_STORM = sig(
            "ELEMENTAL_STORM", tr(R.string.combo_elemental_storm), listOf(Spell.FIREBALL, Spell.ICE, Spell.LIGHTNING), 0xFFFF6AD5.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_heavy_damage_that_goes_through_shiel), Tier.TRIPLE,
        )
        val DIVINE_PROTECTION = sig(
            "DIVINE_PROTECTION", tr(R.string.combo_divine_protection), listOf(Spell.SHIELD, Spell.HEAL, Spell.VORTEX), 0xFFFFF2A0.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_every_spell_that_reaches_you_goes_ba), Tier.TRIPLE,
        )
        val APOCALYPSE = sig(
            "APOCALYPSE", tr(R.string.combo_apocalypse), listOf(Spell.METEOR, Spell.VORTEX, Spell.LIGHTNING), 0xFFFF2A2A.toInt(), 0xFFFFD0A0.toInt(),
            tr(R.string.combo_the_strongest_hit_in_the_game_no_shi), Tier.TRIPLE,
        )
        val REBIRTH = sig(
            "REBIRTH", tr(R.string.combo_rebirth), listOf(Spell.FIREBALL, Spell.HEAL, Spell.METEOR), 0xFFFFB040.toInt(), 0xFFFFF6D0.toInt(),
            tr(R.string.combo_if_you_have_less_than_25_hp_back_to), Tier.TRIPLE,
        )
        val ICE_AGE = sig(
            "ICE_AGE", tr(R.string.combo_ice_age), listOf(Spell.ICE, Spell.VORTEX, Spell.SHIELD), 0xFFBFF8FF.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_freezes_the_opponent_and_all_their_s), Tier.TRIPLE,
        )
        val PLASMA_STORM = sig(
            "PLASMA_STORM", tr(R.string.combo_plasma_storm), listOf(Spell.LIGHTNING, Spell.FIREBALL, Spell.VORTEX), 0xFFE05CFF.toInt(), 0xFFFFD0FF.toInt(),
            tr(R.string.combo_plasma_burns_the_opponent_over_time), Tier.TRIPLE,
        )

        // ---- signature pairs of the expansion ----
        val ECLIPSE = sig(
            "ECLIPSE", tr(R.string.combo_eclipse), listOf(Spell.SHADOW_BOLT, Spell.LIGHT_BEAM), 0xFF2A1A3A.toInt(), 0xFFFFF0A0.toInt(),
            tr(R.string.combo_a_shadow_covers_the_light_the_oppone), Tier.STRONG,
        )
        val FUTURE_METEOR = sig(
            "FUTURE_METEOR", tr(R.string.combo_future_meteor), listOf(Spell.TIME_STOP, Spell.METEOR), 0xFFFFC85A.toInt(), 0xFFFFF4D0.toInt(),
            tr(R.string.combo_another_meteor_arrives_from_the_futu), Tier.STRONG,
        )
        val FOREST_FIRE = sig(
            "FOREST_FIRE", tr(R.string.combo_forest_fire), listOf(Spell.THORNS, Spell.FIREBALL), 0xFFFF6A1A.toInt(), 0xFFB8FF6A.toInt(),
            tr(R.string.combo_the_thorns_catch_fire_the_opponent_b), Tier.REGULAR,
        )
        val GAS_BLAST = sig(
            "GAS_BLAST", tr(R.string.combo_gas_blast), listOf(Spell.POISON_CLOUD, Spell.FIREBALL), 0xFFC8E04A.toInt(), 0xFFFFE070.toInt(),
            tr(R.string.combo_the_poison_cloud_explodes_8_damage_t), Tier.REGULAR,
        )
        val AVALANCHE = sig(
            "AVALANCHE", tr(R.string.combo_avalanche), listOf(Spell.EARTHQUAKE, Spell.ICE), 0xFFCFE8F4.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_3_blocks_of_ice_roll_toward_the_oppo), Tier.REGULAR,
        )
        val ERUPTION = sig(
            "ERUPTION", tr(R.string.combo_eruption), listOf(Spell.LAVA_BURST, Spell.EARTHQUAKE), 0xFFFF3A10.toInt(), 0xFFFFB050.toInt(),
            tr(R.string.combo_the_ground_opens_4_lumps_of_lava_bur), Tier.STRONG,
        )
        val HOLY_LIGHT = sig(
            "HOLY_LIGHT", tr(R.string.combo_holy_light), listOf(Spell.LIGHT_BEAM, Spell.HEAL), 0xFFFFF4B0.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_healing_light_10_hp_clears_every_bad), Tier.STRONG,
        )
        val DARK_PACT = sig(
            "DARK_PACT", tr(R.string.combo_dark_pact), listOf(Spell.BLOOD_PACT, Spell.SHADOW_BOLT), 0xFF8A1A4A.toInt(), 0xFFD8B8FF.toInt(),
            tr(R.string.combo_the_blood_you_sacrificed_returns_as), Tier.REGULAR,
        )
        val MANA_STORM = sig(
            "MANA_STORM", tr(R.string.combo_mana_storm), listOf(Spell.MANA_MAGNET, Spell.LIGHTNING), 0xFF6A9CFF.toInt(), 0xFFE6F0FF.toInt(),
            tr(R.string.combo_steals_12_more_mana_and_the_opponent), Tier.REGULAR,
        )
        val DECOY_ARMY = sig(
            "DECOY_ARMY", tr(R.string.combo_decoy_army), listOf(Spell.DECOY, Spell.BLINK), 0xFFE0D0FF.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_three_decoys_instead_of_one_the_next), Tier.REGULAR,
        )
        val SPIRIT_STORM = sig(
            "SPIRIT_STORM", tr(R.string.combo_lightning_spirits), listOf(Spell.FAMILIAR, Spell.LIGHTNING), 0xFF8FE8FF.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_4_lightning_spirits_leap_at_the_oppo), Tier.REGULAR,
        )
        val EVENT_HORIZON = sig(
            "EVENT_HORIZON", tr(R.string.combo_event_horizon), listOf(Spell.GRAVITY_WELL, Spell.TIME_STOP), 0xFF3A2A6A.toInt(), 0xFFFFD27A.toInt(),
            tr(R.string.combo_time_and_gravity_collapse_every_spel), Tier.STRONG,
        )
        val GLASS_STORM = sig(
            "GLASS_STORM", tr(R.string.combo_glass_storm), listOf(Spell.SANDSTORM, Spell.FIREBALL), 0xFFFFD8A0.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_the_fire_turns_the_sand_into_glass_5), Tier.REGULAR,
        )
        val CRYSTAL_PRISON = sig(
            "CRYSTAL_PRISON", tr(R.string.combo_crystal_prison), listOf(Spell.CAGE, Spell.ICE), 0xFFB8F4FF.toInt(), 0xFFFFE6B0.toInt(),
            tr(R.string.combo_a_cage_of_ice_closes_on_the_opponent), Tier.REGULAR,
        )
        val BUBBLE_SHIELD = sig(
            "BUBBLE_SHIELD", tr(R.string.combo_bubble_shield), listOf(Spell.BUBBLE, Spell.SHIELD), 0xFF8FE0FF.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_a_water_shield_for_3_5_seconds_when), Tier.REGULAR,
        )
        val SUPERNOVA = sig(
            "SUPERNOVA", tr(R.string.combo_supernova), listOf(Spell.NOVA, Spell.BLOOD_PACT), 0xFFFF6A8A.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_nova_and_then_blood_pact_the_star_ex), Tier.STRONG,
        )
        val CURSED_EARTH = sig(
            "CURSED_EARTH", tr(R.string.combo_cursed_earth), listOf(Spell.CURSE, Spell.EARTHQUAKE), 0xFF7A3AA8.toInt(), 0xFFE08AFF.toInt(),
            tr(R.string.combo_the_earth_itself_curses_the_opponent), Tier.REGULAR,
        )

        // ---- legendary triples of the expansion ----
        val DAWN = sig(
            "DAWN", tr(R.string.combo_eternal_dawn), listOf(Spell.HEAL, Spell.BUBBLE, Spell.SHIELD), 0xFFFFE8C0.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_heals_14_full_cleanse_a_shield_for_2), Tier.TRIPLE,
        )
        val ANCIENT_FOREST = sig(
            "ANCIENT_FOREST", tr(R.string.combo_ancient_forest), listOf(Spell.THORNS, Spell.POISON_CLOUD, Spell.HEAL), 0xFF4FB848.toInt(), 0xFFD8FF9A.toInt(),
            tr(R.string.combo_the_forest_awakens_the_opponent_is_t), Tier.TRIPLE,
        )
        val ETERNAL_NIGHT = sig(
            "ETERNAL_NIGHT", tr(R.string.combo_eternal_night), listOf(Spell.SHADOW_BOLT, Spell.CURSE, Spell.BLOOD_PACT), 0xFF4A1A6A.toInt(), 0xFFFF8AB8.toInt(),
            tr(R.string.combo_endless_night_16_damage_that_can_t_b), Tier.TRIPLE,
        )
        val STAR_COLLAPSE = sig(
            "STAR_COLLAPSE", tr(R.string.combo_star_collapse), listOf(Spell.GRAVITY_WELL, Spell.VORTEX, Spell.SHADOW_BOLT), 0xFF5A3ACF.toInt(), 0xFFE2C6FF.toInt(),
            tr(R.string.combo_a_collapsing_star_swallows_every_spe), Tier.TRIPLE,
        )
        val VOLCANO = sig(
            "VOLCANO", tr(R.string.combo_heart_of_the_volcano), listOf(Spell.FIREBALL, Spell.EARTHQUAKE, Spell.STONE_WALL), 0xFFFF4A10.toInt(), 0xFFFFD060.toInt(),
            tr(R.string.combo_a_volcano_erupts_4_lumps_of_lava_fal), Tier.TRIPLE,
        )
        val TIME_LOOP = sig(
            "TIME_LOOP", tr(R.string.combo_time_loop), listOf(Spell.TIME_STOP, Spell.BLINK, Spell.MANA_MAGNET), 0xFFFFD27A.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_goes_back_a_few_seconds_all_your_spe), Tier.TRIPLE,
        )
        val TRICKSTER = sig(
            "TRICKSTER", tr(R.string.combo_trickster), listOf(Spell.DECOY, Spell.BLINK, Spell.SANDSTORM), 0xFFE8D8B0.toInt(), 0xFFFFFFFF.toInt(),
            tr(R.string.combo_vanishes_into_the_sand_3_decoys_abso), Tier.TRIPLE,
        )
        val SPIRIT_HOST = sig(
            "SPIRIT_HOST", tr(R.string.combo_spirit_host), listOf(Spell.FAMILIAR, Spell.CAGE, Spell.MANA_MAGNET), 0xFF6CE0FF.toInt(), 0xFFE0FAFF.toInt(),
            tr(R.string.combo_the_cage_releases_a_whole_army_6_spi), Tier.TRIPLE,
        )
        val PRISM = sig(
            "PRISM", tr(R.string.combo_prism), listOf(Spell.LIGHT_BEAM, Spell.ICE, Spell.SHIELD), 0xFFFFFFFF.toInt(), 0xFFFF8AE0.toInt(),
            tr(R.string.combo_the_light_breaks_in_the_ice_into_a_r), Tier.TRIPLE,
        )
        val PLAGUE = sig(
            "PLAGUE", tr(R.string.combo_plague), listOf(Spell.POISON_CLOUD, Spell.CURSE, Spell.GRAVITY_WELL), 0xFF9AC83A.toInt(), 0xFFE08AFF.toInt(),
            tr(R.string.combo_a_magic_plague_strong_poison_and_a_c), Tier.TRIPLE,
        )

        private val HEALING by lazy {
            setOf(SANCTUARY, PHOENIX, FROZEN_HEART, LIFE_DRAIN, STARFALL, DIVINE_PROTECTION, REBIRTH, HOLY_LIGHT, BUBBLE_SHIELD, DAWN, ANCIENT_FOREST)
        }
        private val GUARDING by lazy {
            setOf(MIRROR, FLAME_SHIELD, STATIC_BARRIER, FROST_ARMOR, FORTRESS, DECOY_ARMY, EVENT_HORIZON, TRICKSTER)
        }

        /** Every combo: signature ones first, then the generated pairs. */
        val entries: List<Combo> by lazy { build() }
        val pairs: List<Combo> by lazy { entries.filter { !it.isTriple } }
        val triples: List<Combo> by lazy { entries.filter { it.isTriple } }
        val signatures: List<Combo> by lazy { entries.filter { it.isSignature } }

        private val pairTable: Array<Combo?> by lazy {
            val n = Spell.entries.size
            val t = arrayOfNulls<Combo>(n * n)
            for (c in pairs) { t[c.a.ordinal * n + c.b.ordinal] = c; t[c.b.ordinal * n + c.a.ordinal] = c }
            t
        }
        private val byKeyMap: Map<String, Combo> by lazy { entries.associateBy { it.key } }

        /** The pair combo of two different spells (every pair has one), or null for the same spell. */
        fun of(x: Spell, y: Spell): Combo? = if (x == y) null else pairTable[x.ordinal * Spell.entries.size + y.ordinal]

        /** The triple combo of three different spells, if there is one. */
        fun triple(x: Spell, y: Spell, z: Spell): Combo? {
            if (x == y || y == z || x == z) return null
            return triples.firstOrNull { it.has(x) && it.has(y) && it.has(z) }
        }

        fun byCode(code: Int): Combo? = entries.getOrNull(code - FIRST_CODE)
        fun byKey(key: String): Combo? = byKeyMap[key]
        /** Like an enum's valueOf: throws for an unknown key. */
        fun valueOf(key: String): Combo = byKey(key) ?: throw IllegalArgumentException("No combo $key")

        /** Damage a spell really deals, for combo math (over-time spells count their ticks). */
        fun punch(s: Spell): Float = when (s) {
            Spell.POISON_CLOUD -> s.damage + Spell.VENOM_DPS * Spell.VENOM_TIME
            Spell.FAMILIAR -> s.damage * Spell.FAMILIAR_SHOTS
            else -> s.damage
        }

        /** Damage of the echo shot of a generated combo with attack [s]. */
        fun echoDamage(s: Spell, k: Float = ECHO_K): Float = (punch(s) * k).coerceAtLeast(ECHO_MIN)

        /** Damage of the merged shot of a fusion of [x] and [y]. */
        fun fusionDamage(x: Spell, y: Spell): Float = (punch(x) + punch(y)) * FUSION_K

        /** The recipe of two different spells, from their roles (Blink + an attack is an ambush). */
        fun recipeOf(x: Spell, y: Spell): Recipe {
            if ((x == Spell.BLINK && y.role == Role.ATTACK) || (y == Spell.BLINK && x.role == Role.ATTACK)) return Recipe.AMBUSH
            val r = setOf(x.role, y.role)
            fun has(a: Role, b: Role = a) = if (a == b) x.role == a && y.role == a else a in r && b in r
            return when {
                has(Role.ATTACK) -> Recipe.FUSION
                has(Role.ATTACK, Role.CONTROL) -> Recipe.STRIKE
                has(Role.ATTACK, Role.DEFENSE) -> Recipe.COUNTER
                has(Role.ATTACK, Role.HEAL) -> Recipe.LEECH
                has(Role.ATTACK, Role.UTILITY) -> Recipe.CHARGED
                Role.UTILITY in r -> Recipe.SURGE
                has(Role.DEFENSE, Role.HEAL) -> Recipe.SHELTER
                has(Role.DEFENSE) -> Recipe.BULWARK
                has(Role.DEFENSE, Role.CONTROL) -> Recipe.TRAP
                has(Role.CONTROL) -> Recipe.BINDING
                has(Role.HEAL, Role.CONTROL) -> Recipe.PURIFY
                else -> Recipe.SPRING
            }
        }

        private fun build(): List<Combo> {
            val out = ArrayList<Combo>(registry)
            val names = registry.mapTo(HashSet()) { it.hebrewName }
            val all = Spell.entries
            for (i in all.indices) for (j in i + 1 until all.size) {
                val x = all[i]; val y = all[j]
                if (registry.any { !it.isTriple && it.has(x) && it.has(y) }) continue
                val c = generate(x, y, names)
                c.ordinal = out.size
                names.add(c.hebrewName)
                out.add(c)
            }
            return out
        }

        private fun generate(x: Spell, y: Spell, taken: Set<String>): Combo {
            val recipe = recipeOf(x, y)
            // The attack (or the more expensive spell) leads the name and the look.
            val (p, q) = if (y.role == Role.ATTACK && x.role != Role.ATTACK || (x.role == y.role && punch(y) > punch(x))) y to x else x to y
            val strong = x.isUltimate || y.isUltimate || x.manaCost >= 40f || y.manaCost >= 40f
            val tier = if (strong) Tier.STRONG else Tier.REGULAR
            val color = mix(p.color, q.color, 0.45f)
            val glow = mix(p.glow, q.glow, 0.5f)
            val name: String
            val key: String
            if (recipe == Recipe.AMBUSH) {
                val atk = if (x == Spell.BLINK) y else x
                key = "AMBUSH_${atk.name}"
                name = AMBUSH_NAMES[atk] ?: tr(R.string.combo_x_ambush, atk.hebrewName)
            } else {
                key = "P_${x.name}_${y.name}"
                val word = elementWord(p.element, q.element)
                name = recipe.nouns.map { tr(R.string.combo_noun_word, it, word) }.firstOrNull { it !in taken }
                    ?: tr(R.string.combo_x_x_of_x, recipe.nouns[0], word, p.hebrewName)
            }
            return Combo(key, name, listOf(p, q), color, glow, describe(recipe, p, q), tier, recipe)
        }

        private val AMBUSH_NAMES = mapOf(
            Spell.FAMILIAR to tr(R.string.combo_sneaking_familiar),
            Spell.NOVA to tr(R.string.combo_nova_from_the_shadows),
            Spell.POISON_CLOUD to tr(R.string.combo_sneaking_cloud),
        )

        /** The Hebrew word for a pair of elements, used in generated names. */
        fun elementWord(e1: Element, e2: Element): String {
            val (a, b) = if (e1.ordinal <= e2.ordinal) e1 to e2 else e2 to e1
            return ELEMENT_WORDS[a.ordinal * Element.entries.size + b.ordinal] ?: tr(R.string.combo_x_and_x, a.hebrewName, b.hebrewName)
        }

        private val ELEMENT_WORDS: Array<String?> by lazy {
            val n = Element.entries.size
            val t = arrayOfNulls<String>(n * n)
            fun w(a: Element, b: Element, s: String) {
                val (x, y) = if (a.ordinal <= b.ordinal) a to b else b to a
                t[x.ordinal * n + y.ordinal] = s
            }
            val F = Element.FIRE; val I = Element.ICE; val L = Element.LIGHTNING; val E = Element.EARTH; val W = Element.WATER
            val A = Element.AIR; val N = Element.NATURE; val S = Element.SHADOW; val G = Element.LIGHT; val AR = Element.ARCANE; val T = Element.TIME
            w(F, F, tr(R.string.combo_inferno)); w(F, I, tr(R.string.combo_vapor)); w(F, L, tr(R.string.combo_plasma)); w(F, E, tr(R.string.combo_magma)); w(F, W, tr(R.string.combo_steam)); w(F, A, tr(R.string.combo_blaze))
            w(F, N, tr(R.string.combo_ash)); w(F, S, tr(R.string.combo_black_fire)); w(F, G, tr(R.string.combo_sun)); w(F, AR, tr(R.string.combo_arcane_fire)); w(F, T, tr(R.string.combo_eternal_embers))
            w(I, I, tr(R.string.combo_glacier)); w(I, L, tr(R.string.combo_electric_hail)); w(I, E, tr(R.string.combo_frozen_ground)); w(I, W, tr(R.string.combo_frost)); w(I, A, tr(R.string.combo_snow))
            w(I, N, tr(R.string.combo_winter)); w(I, S, tr(R.string.combo_dark_chill)); w(I, G, tr(R.string.combo_aurora)); w(I, AR, tr(R.string.combo_crystal)); w(I, T, tr(R.string.combo_frozen_eternity))
            w(L, L, tr(R.string.combo_thunder)); w(L, E, tr(R.string.combo_thunder_rock)); w(L, W, tr(R.string.combo_storm)); w(L, A, tr(R.string.combo_thunder_wind)); w(L, N, tr(R.string.combo_green_lightning))
            w(L, S, tr(R.string.combo_black_lightning)); w(L, G, tr(R.string.combo_flash_2)); w(L, AR, tr(R.string.combo_arcane_charge)); w(L, T, tr(R.string.combo_acceleration))
            w(E, E, tr(R.string.combo_rock)); w(E, W, tr(R.string.combo_mud)); w(E, A, tr(R.string.combo_sand)); w(E, N, tr(R.string.combo_roots)); w(E, S, tr(R.string.combo_cave)); w(E, G, tr(R.string.combo_gemstone))
            w(E, AR, tr(R.string.combo_runes)); w(E, T, tr(R.string.combo_fossil))
            w(W, W, tr(R.string.combo_tide_2)); w(W, A, tr(R.string.combo_mist)); w(W, N, tr(R.string.combo_rain_2)); w(W, S, tr(R.string.combo_abyss)); w(W, G, tr(R.string.combo_rainbow)); w(W, AR, tr(R.string.combo_quicksilver))
            w(W, T, tr(R.string.combo_ebb_and_flow))
            w(A, A, tr(R.string.combo_gale)); w(A, N, tr(R.string.combo_leaves)); w(A, S, tr(R.string.combo_ghost)); w(A, G, tr(R.string.combo_dawn)); w(A, AR, tr(R.string.combo_ether)); w(A, T, tr(R.string.combo_echo))
            w(N, N, tr(R.string.combo_wild)); w(N, S, tr(R.string.combo_venom)); w(N, G, tr(R.string.combo_bloom)); w(N, AR, tr(R.string.combo_fairy)); w(N, T, tr(R.string.combo_seasons))
            w(S, S, tr(R.string.combo_darkness)); w(S, G, tr(R.string.combo_twilight)); w(S, AR, tr(R.string.combo_sorcery)); w(S, T, tr(R.string.combo_doom))
            w(G, G, tr(R.string.combo_radiance)); w(G, AR, tr(R.string.combo_stars)); w(G, T, tr(R.string.combo_eternity))
            w(AR, AR, tr(R.string.combo_mana)); w(AR, T, tr(R.string.combo_fate)); w(T, T, tr(R.string.combo_time))
            t
        }

        /** What an element adds to a fusion hit. */
        fun elementStatus(e: Element): String = when (e) {
            Element.FIRE -> tr(R.string.combo_burning)
            Element.ICE -> tr(R.string.combo_mana_slow)
            Element.LIGHTNING -> tr(R.string.combo_short_shock)
            Element.EARTH -> tr(R.string.combo_a_tremor_that_stuns_for_a_moment)
            Element.WATER -> tr(R.string.combo_slow)
            Element.AIR -> tr(R.string.combo_cooldown_delay)
            Element.NATURE -> tr(R.string.combo_poison)
            Element.SHADOW -> tr(R.string.combo_a_short_curse)
            Element.LIGHT -> tr(R.string.combo_a_glow_of_extra_damage)
            Element.ARCANE -> tr(R.string.combo_mana_theft)
            Element.TIME -> tr(R.string.combo_time_delay)
        }

        /** What a control spell's status is called in generated descriptions. */
        fun controlStatus(s: Spell): String = when (s) {
            Spell.EARTHQUAKE -> tr(R.string.combo_stun)
            Spell.TIME_STOP -> tr(R.string.combo_freezing_their_spells_in_the_air)
            Spell.THORNS -> tr(R.string.combo_roots_2)
            Spell.GRAVITY_WELL -> tr(R.string.combo_slowing_their_spells)
            Spell.SANDSTORM -> tr(R.string.combo_hiding_your_spells)
            Spell.CURSE -> tr(R.string.spell_curse)
            else -> tr(R.string.combo_slow)
        }

        private fun mix(a: Int, b: Int, t: Float): Int {
            fun ch(sh: Int) = ((((a ushr sh) and 0xFF) * (1f - t) + ((b ushr sh) and 0xFF) * t).toInt() and 0xFF) shl sh
            return ch(24) or ch(16) or ch(8) or ch(0)
        }

        private fun n(v: Float) = "⁦${Math.round(v)}⁩"

        private fun describe(r: Recipe, p: Spell, q: Spell): String = when (r) {
            Recipe.FUSION -> {
                val st = listOf(p.element, q.element).distinct().joinToString(tr(R.string.combo_and)) { elementStatus(it) }
                tr(R.string.combo_x_and_x_fuse_into_one_projectile_x_m, p.hebrewName, q.hebrewName, n(fusionDamage(p, q)), st)
            }
            Recipe.STRIKE -> tr(R.string.combo_an_echo_shot_of_x_x_damage_that_adds, p.hebrewName, n(echoDamage(p)), controlStatus(q))
            Recipe.COUNTER -> tr(R.string.combo_an_echo_shot_of_x_x_damage_and_a_sho, p.hebrewName, n(echoDamage(p)))
            Recipe.LEECH -> tr(R.string.combo_an_echo_shot_of_x_x_damage_that_heal, p.hebrewName, n(echoDamage(p, LEECH_ECHO_K)), n(punch(p) * LEECH_HEAL_K))
            Recipe.CHARGED -> tr(R.string.combo_an_echo_shot_of_x_x_damage_and_x_man, p.hebrewName, n(echoDamage(p)), n(CHARGED_MANA))
            Recipe.SHELTER -> tr(R.string.combo_a_short_shield_and_steady_healing_x, n(SHELTER_HPS * SHELTER_TIME), n(SHELTER_TIME))
            Recipe.BULWARK -> tr(R.string.combo_an_extra_shield_for_2_5_seconds)
            Recipe.TRAP -> tr(R.string.combo_a_short_shield_and_the_opponent_gets, controlStatus(if (p.role == Role.CONTROL) p else q))
            Recipe.BINDING -> tr(R.string.combo_both_effects_hit_the_opponent_again, controlStatus(p), controlStatus(q))
            Recipe.PURIFY -> tr(R.string.combo_clears_bad_effects_from_you_heals_x, n(PURIFY_HEAL), controlStatus(if (p.role == Role.CONTROL) p else q))
            Recipe.SPRING -> tr(R.string.combo_heals_x_cleanses_and_protects_from_t, n(SPRING_HEAL))
            Recipe.SURGE -> tr(R.string.combo_x_mana_comes_back_to_you_and_all_coo, n(SURGE_MANA))
            Recipe.AMBUSH -> {
                val atk = if (p == Spell.BLINK) q else p
                tr(R.string.combo_blink_moves_x_to_the_unexpected_side, atk.hebrewName, n(echoDamage(atk, AMBUSH_K)))
            }
            Recipe.SIGNATURE -> ""
        }
    }
}
