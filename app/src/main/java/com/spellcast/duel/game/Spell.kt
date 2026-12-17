package com.spellcast.duel.game


import com.spellcast.duel.R
import com.spellcast.duel.tr
/** The elements spells belong to (combos are generated from them). */
enum class Element(val hebrewName: String, val color: Int) {
    FIRE(tr(R.string.spell_fire), 0xFFFF7A1A.toInt()),
    ICE(tr(R.string.spell_ice), 0xFF9FF4FF.toInt()),
    LIGHTNING(tr(R.string.spell_lightning), 0xFF8FD8FF.toInt()),
    EARTH(tr(R.string.spell_earth), 0xFFB8875A.toInt()),
    WATER(tr(R.string.spell_water), 0xFF3FA8FF.toInt()),
    AIR(tr(R.string.spell_air), 0xFFCFF5E8.toInt()),
    NATURE(tr(R.string.spell_nature), 0xFF7BE05A.toInt()),
    SHADOW(tr(R.string.spell_shadow), 0xFF8A5CC8.toInt()),
    LIGHT(tr(R.string.spell_light), 0xFFFFF0A0.toInt()),
    ARCANE(tr(R.string.spell_arcane), 0xFFB46CFF.toInt()),
    TIME(tr(R.string.spell_time), 0xFFFFD27A.toInt()),
}

/** What a spell is for. */
enum class Role(val hebrewName: String) {
    ATTACK(tr(R.string.spell_attack)), DEFENSE(tr(R.string.spell_defense)), HEAL(tr(R.string.spell_heal)), CONTROL(tr(R.string.spell_control)), UTILITY(tr(R.string.spell_utility)),
}

/**
 * All spells. Timings are in seconds, mana and HP on a 0..100 scale.
 *
 * @param travelTime projectile flight time from caster to target (0 for self spells).
 * @param unlockLevel wizard level needed to use the spell.
 */
enum class Spell(
    val id: Int,
    val hebrewName: String,
    val shapeName: String,
    val manaCost: Float,
    val damage: Float,
    val cooldown: Float,
    val travelTime: Float,
    val unlockLevel: Int,
    /** The spell's own colors; [color] and [glow] give the colors to draw with (custom ones too). */
    val baseColor: Int,
    val baseGlow: Int,
    val description: String,
    val counters: String,
    val element: Element,
    val role: Role,
    /** A second element for hybrid spells (Lava Burst is fire and earth). */
    val element2: Element? = null,
) {
    FIREBALL(
        0, tr(R.string.spell_fireball), tr(R.string.spell_triangle), 20f, 14f, 0.8f, 1.3f, 1,
        0xFFFF7A1A.toInt(), 0xFFFFC040.toInt(),
        tr(R.string.spell_a_fast_ball_of_flame_with_medium_dam),
        tr(R.string.spell_blocked_by_a_shield_a_vortex_sends_i),
        Element.FIRE, Role.ATTACK,
    ),
    LIGHTNING(
        1, tr(R.string.spell_lightning), tr(R.string.spell_zigzag), 25f, 12f, 1.2f, 0.6f, 3,
        0xFF8FD8FF.toInt(), 0xFFE6F6FF.toInt(),
        tr(R.string.spell_very_fast_and_partly_pierces_shields),
        tr(R.string.spell_hard_to_block_in_time_a_shield_reduc),
        Element.LIGHTNING, Role.ATTACK,
    ),
    SHIELD(
        2, tr(R.string.spell_shield), tr(R.string.spell_circle), 15f, 0f, 1.5f, 0f, 1,
        0xFF5CC8FF.toInt(), 0xFFB0E8FF.toInt(),
        tr(R.string.spell_blocks_the_next_spell_that_hits_you),
        tr(R.string.spell_stops_fireball_ice_and_meteor_a_mete),
        Element.ARCANE, Role.DEFENSE,
    ),
    ICE(
        3, tr(R.string.spell_ice_shard), "V", 15f, 9f, 0.7f, 1.4f, 1,
        0xFF9FF4FF.toInt(), 0xFFFFFFFF.toInt(),
        tr(R.string.spell_low_damage_but_slows_the_opponent_s),
        tr(R.string.spell_blocked_by_a_shield_great_before_the),
        Element.ICE, Role.ATTACK,
    ),
    VORTEX(
        4, tr(R.string.spell_vortex), tr(R.string.spell_spiral), 30f, 0f, 2.5f, 0f, 6,
        0xFFB46CFF.toInt(), 0xFFE2C6FF.toInt(),
        tr(R.string.spell_absorbs_the_next_spell_that_reaches),
        tr(R.string.spell_turns_any_attack_spell_against_whoev),
        Element.AIR, Role.DEFENSE, Element.ARCANE,
    ),
    HEAL(
        5, tr(R.string.spell_heal), tr(R.string.spell_vertical_line), 25f, 0f, 4f, 0f, 1,
        0xFF5CFF9A.toInt(), 0xFFC8FFD8.toInt(),
        tr(R.string.spell_restores_16_hp),
        tr(R.string.spell_useful_after_a_barrage_doesn_t_block),
        Element.NATURE, Role.HEAL,
    ),
    METEOR(
        6, tr(R.string.spell_meteor), tr(R.string.spell_star), 70f, 34f, 8f, 2.0f, 10,
        0xFFFF3D1F.toInt(), 0xFFFFD27A.toInt(),
        tr(R.string.spell_ultimate_costs_70_mana_falls_from_th),
        tr(R.string.spell_a_shield_blocks_only_half_a_vortex_s),
        Element.FIRE, Role.ATTACK, Element.EARTH,
    ),

    // ---- The expansion spells (ids 7..27, appended so saved ids never change; 10 and 11, Wind Blade
    // and Water Wave, were removed and their ids are never reused) ----

    STONE_WALL(
        7, tr(R.string.spell_stone_wall), tr(R.string.spell_wall), 20f, 0f, 5f, 0f, 7,
        0xFFB8875A.toInt(), 0xFFE8D0A8.toInt(),
        tr(R.string.spell_a_wall_of_rocks_that_blocks_up_to_2),
        tr(R.string.spell_lightning_passes_over_the_wall_meteo),
        Element.EARTH, Role.DEFENSE,
    ),
    EARTHQUAKE(
        8, tr(R.string.spell_earthquake), "Z", 30f, 10f, 4f, 1.0f, 16,
        0xFFC8904A.toInt(), 0xFFFFD8A0.toInt(),
        tr(R.string.spell_a_shock_wave_through_the_ground_medi),
        tr(R.string.spell_a_shield_blocks_it_blink_dodges_it),
        Element.EARTH, Role.CONTROL,
    ),
    POISON_CLOUD(
        9, tr(R.string.spell_poison_cloud), "S", 25f, 4f, 3f, 1.5f, 9,
        0xFF8CE04A.toInt(), 0xFFD8FF9A.toInt(),
        tr(R.string.spell_a_slow_green_cloud_that_poisons_12_m),
        tr(R.string.spell_heal_and_bubble_clear_poison),
        Element.NATURE, Role.ATTACK,
    ),
    MANA_MAGNET(
        12, tr(R.string.spell_mana_magnet), "U", 10f, 0f, 6f, 0f, 23,
        0xFF5A8CFF.toInt(), 0xFFC8D8FF.toInt(),
        tr(R.string.spell_steals_up_to_22_mana_from_the_oppone),
        tr(R.string.spell_best_when_the_opponent_is_saving_man),
        Element.ARCANE, Role.UTILITY,
    ),
    DECOY(
        13, tr(R.string.spell_decoy), "8", 25f, 0f, 7f, 0f, 33,
        0xFFD8B8FF.toInt(), 0xFFFFFFFF.toInt(),
        tr(R.string.spell_a_magic_double_that_absorbs_the_next),
        tr(R.string.spell_absorbs_even_a_meteor_a_legendary_sp),
        Element.ARCANE, Role.DEFENSE,
    ),
    TIME_STOP(
        14, tr(R.string.spell_time_stop), tr(R.string.spell_infinity), 45f, 0f, 12f, 0f, 55,
        0xFFFFD27A.toInt(), 0xFFFFF4D0.toInt(),
        tr(R.string.spell_freezes_all_spells_in_the_air_for_1),
        tr(R.string.spell_time_to_raise_a_shield_or_cast_back),
        Element.TIME, Role.CONTROL,
    ),
    SHADOW_BOLT(
        15, tr(R.string.spell_shadow_bolt), "7", 20f, 13f, 1.0f, 1.1f, 14,
        0xFF8A5CC8.toInt(), 0xFFD8B8FF.toInt(),
        tr(R.string.spell_medium_damage_that_ignores_half_of_a),
        tr(R.string.spell_a_shield_blocks_only_half_a_vortex_s_2),
        Element.SHADOW, Role.ATTACK,
    ),
    LIGHT_BEAM(
        16, tr(R.string.spell_light_beam), "L", 40f, 16f, 3f, 0.12f, 48,
        0xFFFFF0A0.toInt(), 0xFFFFFFFF.toInt(),
        tr(R.string.spell_hits_almost_instantly_but_costs_a_lo),
        tr(R.string.spell_almost_impossible_to_react_to_only_a),
        Element.LIGHT, Role.ATTACK,
    ),
    THORNS(
        17, tr(R.string.spell_thorns), tr(R.string.spell_loops), 20f, 5f, 4f, 1.2f, 20,
        0xFF4FB848.toInt(), 0xFFB8FF9A.toInt(),
        tr(R.string.spell_thorny_roots_that_slow_the_opponent),
        tr(R.string.spell_a_bubble_protects_from_the_roots),
        Element.NATURE, Role.CONTROL,
    ),
    CAGE(
        18, tr(R.string.spell_cage), tr(R.string.spell_arc), 20f, 0f, 1.5f, 0f, 45,
        0xFFFFB84A.toInt(), 0xFFFFE6B0.toInt(),
        tr(R.string.spell_traps_the_next_spell_that_reaches_yo),
        tr(R.string.spell_the_trapped_spell_vanishes_after_8_s),
        Element.ARCANE, Role.DEFENSE,
    ),
    BLOOD_PACT(
        19, tr(R.string.spell_blood_pact), tr(R.string.spell_heart), 0f, 0f, 10f, 0f, 42,
        0xFFD81E3A.toInt(), 0xFFFF8A9A.toInt(),
        tr(R.string.spell_sacrifices_12_hp_and_instantly_gives),
        tr(R.string.spell_can_t_take_you_below_1_hp),
        Element.SHADOW, Role.UTILITY,
    ),
    FAMILIAR(
        20, tr(R.string.spell_summon_familiar), "α", 35f, 3f, 9f, 0f, 36,
        0xFF6CE0FF.toInt(), 0xFFE0FAFF.toInt(),
        tr(R.string.spell_a_magic_creature_that_fires_5_weak_s),
        tr(R.string.spell_each_shot_is_blocked_by_a_shield_per),
        Element.ARCANE, Role.ATTACK,
    ),
    GRAVITY_WELL(
        21, tr(R.string.spell_gravity_well), tr(R.string.spell_inverted_triangle), 30f, 0f, 8f, 0f, 51,
        0xFF6A4CFF.toInt(), 0xFFB8A8FF.toInt(),
        tr(R.string.spell_slows_the_opponent_s_spells_and_pull),
        tr(R.string.spell_strong_spells_come_out_of_it_slowly),
        Element.ARCANE, Role.CONTROL,
    ),
    LAVA_BURST(
        22, tr(R.string.spell_lava_burst), tr(R.string.spell_mountain), 40f, 24f, 3f, 2.2f, 30,
        0xFFFF4A1A.toInt(), 0xFFFFB050.toInt(),
        tr(R.string.spell_a_slow_lump_of_lava_with_very_high_d),
        tr(R.string.spell_slow_easy_to_block_smashes_a_stone_w),
        Element.FIRE, Role.ATTACK, Element.EARTH,
    ),
    BLINK(
        23, tr(R.string.spell_blink), tr(R.string.spell_angle), 15f, 0f, 5f, 0f, 27,
        0xFFE8FFF8.toInt(), 0xFF9AFFE0.toInt(),
        tr(R.string.spell_completely_dodges_the_next_spell_tha),
        tr(R.string.spell_needs_timing_cast_right_before_the_h),
        Element.AIR, Role.DEFENSE,
    ),
    BUBBLE(
        24, tr(R.string.spell_bubble), tr(R.string.spell_omega), 20f, 0f, 5f, 0f, 12,
        0xFF7FD8FF.toInt(), 0xFFE8FAFF.toInt(),
        tr(R.string.spell_heals_8_and_protects_from_the_next_b),
        tr(R.string.spell_the_protection_lasts_8_seconds),
        Element.WATER, Role.HEAL,
    ),
    SANDSTORM(
        25, tr(R.string.spell_sandstorm), tr(R.string.spell_hourglass), 25f, 0f, 9f, 0f, 39,
        0xFFE0B870.toInt(), 0xFFFFE8B8.toInt(),
        tr(R.string.spell_for_4_seconds_your_spells_are_hidden),
        tr(R.string.spell_combine_with_a_slow_spell_like_meteo),
        Element.EARTH, Role.CONTROL, Element.AIR,
    ),
    CURSE(
        26, tr(R.string.spell_curse), tr(R.string.spell_question_mark), 20f, 4f, 6f, 1.0f, 25,
        0xFF9A2AC8.toInt(), 0xFFE08AFF.toInt(),
        tr(R.string.spell_the_opponent_takes_20_more_damage_fo),
        tr(R.string.spell_a_bubble_protects_from_the_curse),
        Element.SHADOW, Role.CONTROL,
    ),
    NOVA(
        27, tr(R.string.spell_nova), tr(R.string.spell_diamond), 100f, 40f, 10f, 1.6f, 58,
        0xFFFFF4C0.toInt(), 0xFFFFFFFF.toInt(),
        tr(R.string.spell_ultimate_needs_full_mana_a_huge_expl),
        tr(R.string.spell_a_shield_blocks_only_half_decoy_and),
        Element.LIGHT, Role.ATTACK,
    );

    val isProjectile: Boolean get() = travelTime > 0f
    /** Ultimates need a lot of mana and can't go into a dual cast. */
    /** The color to draw with: the palette of whoever is being drawn ([SpellColors.current]), or the spell's own. */
    val color: Int get() = SpellColors.current?.color(this) ?: baseColor
    val glow: Int get() = SpellColors.current?.glow(this) ?: baseGlow

    val isUltimate: Boolean get() = this == METEOR || this == NOVA
    /** One of the seven spells of the original game. */
    val isClassic: Boolean get() = id < CLASSIC_COUNT
    /** Both elements (one or two). */
    val elements: List<Element> get() = listOfNotNull(element, element2)

    companion object {
        const val HEAL_AMOUNT = 16f
        const val SHIELD_DURATION = 2f
        const val VORTEX_DURATION = 1.6f
        const val ICE_SLOW_DURATION = 4f
        const val LIGHTNING_PIERCE = 0.4f
        const val METEOR_SHIELD_PIERCE = 0.5f
        const val COMBO_WINDOW = 1.5f
        const val COMBO_MULTIPLIER = 1.35f

        const val CLASSIC_COUNT = 7
        /** How many spells a loadout holds. */
        const val LOADOUT_SIZE = 7

        // Expansion spell numbers.
        const val WALL_CHARGES = 2
        const val WALL_TIME = 4f
        const val QUAKE_STUN = 1f
        const val VENOM_TIME = 5f
        const val VENOM_DPS = 2.4f
        const val MAGNET_STEAL = 22f
        const val DECOY_TIME = 6f
        const val TIME_STOP_TIME = 1.5f
        const val SHADOW_PIERCE = 0.5f
        const val ROOT_TIME = 3f
        const val CAGE_TIME = 4f
        const val CAGE_HOLD = 8f
        const val PACT_HP = 12f
        const val PACT_MANA = 45f
        const val FAMILIAR_SHOTS = 5
        const val FAMILIAR_GAP = 1.2f
        const val FAMILIAR_TRAVEL = 1.0f
        const val GRAVITY_TIME = 3f
        const val GRAVITY_SPEED = 0.35f
        const val BLINK_TIME = 1.5f
        const val BUBBLE_HEAL = 8f
        const val BUBBLE_TIME = 8f
        const val SANDSTORM_TIME = 4f
        /** Hidden projectiles show once they are this far along. */
        const val HIDDEN_UNTIL = 0.7f
        const val CURSE_TIME = 5f
        const val CURSE_K = 1.2f
        const val NOVA_SHIELD_PIERCE = 0.5f
        const val LAVA_WALL_PIERCE = 0.5f

        fun byId(id: Int): Spell? = entries.firstOrNull { it.id == id }

        /** Ids of spells that were removed from the game (Wind Blade, Water Wave): never reused. */
        val REMOVED_IDS = setOf(10, 11)

        /** Size for arrays indexed by [id] (ids have gaps where spells were removed). */
        val ID_SLOTS: Int = entries.maxOf { it.id } + 1

        /** The original seven spells: the default loadout. */
        val classic: List<Spell> get() = entries.filter { it.isClassic }

        /** Spells that can also be unlocked early by beating a boss for the first time. */
        fun bossUnlock(s: Spell): Boss? = when (s) {
            EARTHQUAKE -> Boss.SNOW_GIANT
            POISON_CLOUD -> Boss.GIANT_SCORPION
            SHADOW_BOLT -> Boss.SHADOW_LORD
            LAVA_BURST -> Boss.LAVA_DEMON
            SANDSTORM -> Boss.SAND_GUARDIAN
            DECOY -> Boss.MIRROR_DEMON
            CURSE -> Boss.NECROMANCER
            THORNS -> Boss.DRYAD
            CAGE -> Boss.SPIDER_QUEEN
            BUBBLE -> Boss.SIREN
            FAMILIAR -> Boss.ARCANE_ENGINEER
            BLINK -> Boss.GRIFFIN
            BLOOD_PACT -> Boss.ALCHEMIST
            GRAVITY_WELL -> Boss.COSMIC_DEVOURER
            TIME_STOP -> Boss.CHRONOMANCER
            LIGHT_BEAM -> Boss.NEWBORN_STAR
            NOVA -> Boss.THE_VOID
            else -> null
        }

        /** The spells a boss's first defeat unlocks early. */
        fun unlockedBy(b: Boss): List<Spell> = entries.filter { bossUnlock(it) == b }
    }
}
