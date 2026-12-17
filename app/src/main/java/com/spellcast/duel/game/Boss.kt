package com.spellcast.duel.game


import com.spellcast.duel.R
import com.spellcast.duel.tr
/**
 * The five chapters of "Wizard's Journey", six bosses each. Every chapter has its own colors on
 * the map and a title for beating its final boss.
 */
enum class Chapter(
    val hebrewName: String,
    val subtitle: String,
    /** Main color of the chapter (map path, headers). */
    val theme: Int,
    /** Map background gradient, top to bottom. */
    val skyTop: Int,
    val skyBottom: Int,
    /** Title earned by defeating the chapter's final boss. */
    val title: String,
    val emoji: String,
) {
    ELEMENTS(tr(R.string.boss_valley_of_the_elements), tr(R.string.boss_fire_ice_lightning_and_the_ancient_d), 0xFFFF7A1A.toInt(), 0xFF0B0620.toInt(), 0xFF2A0A08.toInt(), tr(R.string.boss_dragon_slayer), "🐉"),
    SHADOWS(tr(R.string.boss_kingdom_of_shadows), tr(R.string.boss_thieves_illusions_and_creatures_of_t), 0xFFA05CFF.toInt(), 0xFF07030F.toInt(), 0xFF1E0A34.toInt(), tr(R.string.boss_shadow_hunter), "🦇"),
    FROZEN(tr(R.string.boss_the_frozen_kingdom), tr(R.string.boss_eternal_snow_storm_spirits_and_frost), 0xFF7FE0FF.toInt(), 0xFF040E1E.toInt(), 0xFF0E3048.toInt(), tr(R.string.boss_icebreaker), "❄"),
    TIME(tr(R.string.boss_desert_of_time), tr(R.string.boss_sand_mirrors_and_wizards_who_control), 0xFFFFC85A.toInt(), 0xFF140C04.toInt(), 0xFF3A2410.toInt(), tr(R.string.boss_master_of_time), "⌛"),
    CHAOS(tr(R.string.boss_gates_of_chaos), tr(R.string.boss_the_last_battle_for_the_world), 0xFFFF2A6A.toInt(), 0xFF120106.toInt(), 0xFF2E0A1C.toInt(), tr(R.string.boss_chaos_conqueror), "🔥"),
    FOREST(tr(R.string.boss_forest_of_souls), tr(R.string.boss_ancient_trees_spirits_and_forest_cre), 0xFF5CE08A.toInt(), 0xFF03100A.toInt(), 0xFF0E2A18.toInt(), tr(R.string.boss_forest_guardian), "🌲"),
    DEPTHS(tr(R.string.boss_depths_of_the_sea), tr(R.string.boss_sirens_ghost_ships_and_monsters_of_t), 0xFF3AA8FF.toInt(), 0xFF020A18.toInt(), 0xFF06284A.toInt(), tr(R.string.boss_lord_of_the_depths), "🌊"),
    SKY_CITY(tr(R.string.boss_the_sky_city), tr(R.string.boss_magic_machines_runes_and_a_king_who), 0xFFFFE08A.toInt(), 0xFF0E0A1E.toInt(), 0xFF3A3050.toInt(), tr(R.string.boss_sky_guardian), "🏰"),
    STARS(tr(R.string.boss_beyond_the_stars), tr(R.string.boss_the_void_beyond_the_world_and_the_en), 0xFFB08CFF.toInt(), 0xFF040210.toInt(), 0xFF180A30.toInt(), tr(R.string.boss_master_of_magic), "✨");

    val number: Int get() = ordinal + 1
    val bosses: List<Boss> get() = Boss.campaign.filter { it.chapter == this }
    /** The chapter's optional mega boss. */
    val mega: Boss get() = Boss.megaOf(this)
    /** The chapter's last boss, or null while the chapter isn't written yet. */
    val finalBoss: Boss? get() = bosses.lastOrNull()?.takeIf { it.isFinal }
}

/** Boss fight difficulty. Easy mode is offered after three losses in a row. */
enum class BossDifficulty(val hpK: Float, val damageK: Float, val cadenceK: Float, val maxStars: Int, val hebrew: String) {
    EASY(0.7f, 0.8f, 1.12f, 2, tr(R.string.campaignscreens_easy_mode)),
    NORMAL(1f, 1f, 1f, 3, tr(R.string.combo_regular)),
    HARD(1.2f, 1.25f, 0.88f, 3, tr(R.string.menuscreens_hard_mode)),
    /** Boss Rush: the bosses in a row with one HP bar, so each boss is shorter. */
    RUSH(0.4f, 0.9f, 1f, 3, tr(R.string.boss_boss_rush)),
}

/**
 * The bosses of "Wizard's Journey". Each has more HP than a normal wizard, a color theme,
 * Hebrew lines and a unique mechanic implemented in [BossBrain] (chapter 1) or a [BossMech].
 *
 * The order is the save format: the campaign progress stores how many bosses were beaten in
 * order, so new bosses are only ever added at the end.
 *
 * Balance target: a fight lasts about 1-3 minutes. A typical player deals roughly 3-5 damage
 * per second (mana regen 11/s at ~0.65 damage per mana, minus misses and defense), so HP ramps
 * from ~1 minute (280 HP, no tricks) to ~2.5 minutes for the chapter finals. See BossBalanceTest.
 */
enum class Boss(
    val hebrewName: String,
    val title: String,
    val introLine: String,
    val howTo: String,
    val maxHp: Float,
    val robe: Int,
    val glow: Int,
    /** Theme color for UI and effects. */
    val theme: Int,
    val xpFirst: Int,
    val xpRepeat: Int,
) {
    // ---------------- Chapter 1: the Valley of Elements ----------------
    FIRE_APPRENTICE(
        tr(R.string.boss_fire_apprentice), tr(R.string.boss_ember_whisperer),
        tr(R.string.boss_fire_fire_everywhere_oh_sorry_i_mean),
        tr(R.string.boss_he_only_casts_fireballs_and_slowly_w),
        280f, 0xFF8A3212.toInt(), 0xFFFFA040.toInt(), 0xFFFF7A1A.toInt(), 200, 60
    ),
    ICE_WITCH(
        tr(R.string.boss_ice_witch), tr(R.string.boss_lady_of_the_white_storm),
        tr(R.string.boss_my_heart_froze_a_thousand_winters_ag),
        tr(R.string.boss_she_shoots_ice_shards_sometimes_in_a),
        280f, 0xFF1B4E78.toInt(), 0xFF9FF4FF.toInt(), 0xFF7FE0FF.toInt(), 260, 75
    ),
    LIGHTNING_LORD(
        tr(R.string.boss_lightning_lord), tr(R.string.boss_ruler_of_the_storm),
        tr(R.string.boss_did_you_hear_the_thunder_that_s_my_l),
        tr(R.string.boss_casts_lightning_very_fast_every_15_s),
        300f, 0xFF16224E.toInt(), 0xFF8FD8FF.toInt(), 0xFF8FB8FF.toInt(), 320, 90
    ),
    MIRROR_SPIRIT(
        tr(R.string.boss_mirror_spirit), tr(R.string.boss_your_reflection),
        tr(R.string.boss_every_spell_you_cast_will_come_back),
        tr(R.string.boss_every_few_seconds_she_starts_to_shim),
        320f, 0xFF3A3A5E.toInt(), 0xFFE6E0FF.toInt(), 0xFFC8B4FF.toInt(), 380, 105
    ),
    NECROMANCER(
        tr(R.string.boss_the_necromancer), tr(R.string.boss_lord_of_bones),
        tr(R.string.boss_the_dead_serve_me_soon_you_will_too),
        tr(R.string.boss_he_summons_skulls_that_float_toward),
        280f, 0xFF1A1A22.toInt(), 0xFF6CFF8A.toInt(), 0xFF5CFF7A.toInt(), 450, 120
    ),
    DRAGON(
        tr(R.string.boss_the_ancient_dragon), tr(R.string.boss_end_of_all_wizards),
        tr(R.string.boss_a_thousand_wizards_stood_here_before),
        tr(R.string.boss_phase_1_when_he_breathes_in_raise_a),
        385f, 0xFF5A1010.toInt(), 0xFFFF5A1F.toInt(), 0xFFFF3D1F.toInt(), 800, 200
    ),

    // ---------------- Chapter 2: the Shadow Kingdom ----------------
    SHADOW_THIEF(
        tr(R.string.boss_shadow_thief), tr(R.string.boss_pickpocket_of_darkness),
        tr(R.string.boss_your_mana_it_s_already_in_my_pocket),
        tr(R.string.boss_every_dagger_of_his_that_hits_you_st),
        290f, 0xFF241A33.toInt(), 0xFFB46CFF.toInt(), 0xFF9A6CFF.toInt(), 520, 130
    ),
    PUPPETEER(
        tr(R.string.boss_the_puppeteer), tr(R.string.boss_puller_of_strings),
        tr(R.string.boss_every_wizard_is_a_puppet_you_just_ha),
        tr(R.string.boss_when_a_purple_puppet_strings_warning),
        330f, 0xFF4A1A3A.toInt(), 0xFFFF6CD8.toInt(), 0xFFE06CFF.toInt(), 570, 140
    ),
    ILLUSIONIST(
        tr(R.string.boss_the_illusionist), tr(R.string.boss_lady_of_reflections),
        tr(R.string.boss_which_of_us_is_real_you_ll_never_kno),
        tr(R.string.boss_she_splits_into_three_figures_only_t),
        300f, 0xFF3A2A6A.toInt(), 0xFFFFE08A.toInt(), 0xFFD6B4FF.toInt(), 620, 150
    ),
    VAMPIRE(
        tr(R.string.boss_night_vampire), tr(R.string.boss_lord_of_blood),
        tr(R.string.boss_your_blood_smells_especially_sweet_t),
        tr(R.string.boss_every_hit_of_his_on_you_heals_him_bl),
        380f, 0xFF2A0A12.toInt(), 0xFFFF2A4A.toInt(), 0xFFE0203A.toInt(), 680, 160
    ),
    BAT_KING(
        tr(R.string.boss_bat_king), tr(R.string.boss_ruler_of_the_caves),
        tr(R.string.boss_hear_the_wings_they_re_coming_for_yo),
        tr(R.string.boss_he_sends_swarms_of_bats_a_bat_that_l),
        330f, 0xFF2A1E2E.toInt(), 0xFFFF5A5A.toInt(), 0xFFB05A7A.toInt(), 740, 170
    ),
    SHADOW_LORD(
        tr(R.string.boss_shadow_lord), tr(R.string.bosssignatures_crown_of_darkness),
        tr(R.string.boss_your_light_is_small_my_darkness_endl),
        tr(R.string.boss_phase_1_darkness_only_the_line_you_d),
        520f, 0xFF0E0618.toInt(), 0xFF8A3CFF.toInt(), 0xFF7A3CFF.toInt(), 1100, 260
    ),

    // ---------------- Chapter 3: the Frozen Kingdom ----------------
    SNOW_GIANT(
        tr(R.string.boss_snow_giant), tr(R.string.boss_the_walking_mountain),
        tr(R.string.boss_ho_ho_another_little_wizard_i_ll_ste),
        tr(R.string.boss_he_s_slow_but_every_blow_is_huge_and),
        470f, 0xFFB8D4E8.toInt(), 0xFF8FD8FF.toInt(), 0xFFBFE8FF.toInt(), 820, 190
    ),
    STORM_SPIRIT(
        tr(R.string.boss_storm_spirit), tr(R.string.boss_breath_of_the_north),
        tr(R.string.boss_hear_the_wind_howling_it_sings_your),
        tr(R.string.boss_gusts_of_wind_push_your_spells_aside),
        350f, 0xFF3A5A7A.toInt(), 0xFFD8F4FF.toInt(), 0xFF9FD8F0.toInt(), 880, 200
    ),
    FROST_WOLF(
        tr(R.string.boss_frost_wolf), tr(R.string.boss_the_white_hunter),
        tr(R.string.boss_grrrrr_i_smell_fear_and_warm_blood),
        tr(R.string.boss_he_attacks_fast_with_triple_bites_a),
        360f, 0xFF8AA4C0.toInt(), 0xFF6CF0FF.toInt(), 0xFF7FD0FF.toInt(), 940, 210
    ),
    ICE_QUEEN(
        tr(R.string.boss_ice_queen), tr(R.string.boss_crown_of_eternal_frost),
        tr(R.string.boss_all_your_spells_will_freeze_at_my_fe),
        tr(R.string.boss_every_few_seconds_she_aims_a_frost_b),
        330f, 0xFF1E3A6E.toInt(), 0xFFB8F8FF.toInt(), 0xFF8FE8FF.toInt(), 1000, 220
    ),
    ICE_GOLEM(
        tr(R.string.boss_ice_golem), tr(R.string.boss_the_frozen_guardian),
        tr(R.string.boss_i_am_the_ice_the_ice_doesn_t_break),
        tr(R.string.boss_his_ice_armor_swallows_70_of_the_dam),
        400f, 0xFF5A8AB0.toInt(), 0xFF4AD8FF.toInt(), 0xFF6FC8F0.toInt(), 1060, 230
    ),
    FROZEN_KRAKEN(
        tr(R.string.boss_frozen_kraken), tr(R.string.boss_ruler_of_the_frozen_depths),
        tr(R.string.boss_i_slept_a_thousand_years_under_the_i),
        tr(R.string.boss_phase_1_two_tentacles_protect_the_bo),
        500f, 0xFF1A3A5A.toInt(), 0xFF5CF0E0.toInt(), 0xFF4FD8E8.toInt(), 1600, 360
    ),

    // ---------------- Chapter 4: the Desert of Time ----------------
    SAND_GUARDIAN(
        tr(R.string.boss_sand_guardian), tr(R.string.boss_eye_of_the_desert),
        tr(R.string.boss_the_desert_swallowed_whole_armies_yo),
        tr(R.string.boss_he_raises_sandstorms_during_the_stor),
        410f, 0xFF8A6A3A.toInt(), 0xFFFFD27A.toInt(), 0xFFE8B860.toInt(), 1100, 240
    ),
    MIRROR_DEMON(
        tr(R.string.boss_mirror_demon), tr(R.string.boss_the_wicked_reflector),
        tr(R.string.boss_cast_something_anything_i_ll_remembe),
        tr(R.string.boss_he_remembers_your_last_attack_spell),
        380f, 0xFF4A2A2A.toInt(), 0xFFFF8A5A.toInt(), 0xFFFFA070.toInt(), 1160, 250
    ),
    TIME_WIZARD(
        tr(R.string.boss_time_wizard), tr(R.string.boss_keeper_of_the_clock),
        tr(R.string.boss_i_ve_already_beaten_you_we_just_have),
        tr(R.string.boss_when_his_clock_spins_he_returns_his),
        400f, 0xFF2A3A6A.toInt(), 0xFFFFE08A.toInt(), 0xFFD8C070.toInt(), 1220, 260
    ),
    MUMMY(
        tr(R.string.boss_the_mummy), tr(R.string.boss_the_king_who_didn_t_die),
        tr(R.string.boss_mmmmmm_who_dares_wake_the_king),
        tr(R.string.boss_his_bandages_stun_you_for_a_moment_r),
        320f, 0xFFC8B89A.toInt(), 0xFF7AFF9A.toInt(), 0xFFD8C8A0.toInt(), 1280, 270
    ),
    GIANT_SCORPION(
        tr(R.string.boss_giant_scorpion), tr(R.string.boss_sting_of_the_sands),
        tr(R.string.boss_click_click_my_venom_is_patient),
        tr(R.string.boss_when_the_stinger_rises_raise_a_shiel),
        400f, 0xFF5A3A1A.toInt(), 0xFF9AFF4A.toInt(), 0xFFC8A050.toInt(), 1340, 280
    ),
    PHARAOH(
        tr(R.string.boss_eternal_pharaoh), tr(R.string.boss_son_of_the_sun),
        tr(R.string.boss_i_was_here_when_the_pyramids_were_bu),
        tr(R.string.boss_phase_1_sunbeams_raise_a_shield_when),
        560f, 0xFF1A2A5A.toInt(), 0xFFFFD040.toInt(), 0xFFFFC83A.toInt(), 2000, 420
    ),

    // ---------------- Chapter 5: the Gates of Chaos ----------------
    LAVA_DEMON(
        tr(R.string.boss_lava_demon), tr(R.string.combo_heart_of_the_volcano),
        tr(R.string.boss_do_your_feet_feel_the_heat_yet_this),
        tr(R.string.boss_the_ground_under_your_feet_heats_up),
        420f, 0xFF3A0E06.toInt(), 0xFFFF6A1A.toInt(), 0xFFFF4A1A.toInt(), 1400, 290
    ),
    TWINS(
        tr(R.string.boss_the_twins), tr(R.string.bosssignatures_fire_and_frost),
        tr(R.string.boss_one_of_us_easy_both_of_us_good_luck),
        tr(R.string.boss_two_bosses_two_hp_bars_draw_above_th),
        380f, 0xFF4A1A3A.toInt(), 0xFFFFB0E0.toInt(), 0xFFFF7AB0.toInt(), 1460, 300
    ),
    SPELL_MIMIC(
        tr(R.string.boss_spell_mimic), tr(R.string.boss_everyone_s_face),
        tr(R.string.boss_i_have_no_spells_of_my_own_i_don_t_n),
        tr(R.string.boss_he_has_no_spells_of_his_own_every_at),
        360f, 0xFF2E2E3E.toInt(), 0xFFE0E0FF.toInt(), 0xFFB8B8E8.toInt(), 1520, 310
    ),
    BLIND_PROPHET(
        tr(R.string.boss_the_blind_prophet), tr(R.string.boss_the_eye_that_sees_all),
        tr(R.string.boss_i_have_no_eyes_i_don_t_need_eyes_to),
        tr(R.string.boss_he_foresees_the_attack_spell_you_ve),
        340f, 0xFFD8D0B8.toInt(), 0xFF8AF0FF.toInt(), 0xFF9AE8E0.toInt(), 1580, 320
    ),
    DEATH_KNIGHT(
        tr(R.string.boss_death_knight), tr(R.string.boss_the_armor_that_never_breaks),
        tr(R.string.boss_this_armor_stood_against_a_thousand),
        tr(R.string.boss_his_black_armor_swallows_65_of_the_d),
        300f, 0xFF141418.toInt(), 0xFF7AFFB0.toInt(), 0xFF6AD8A0.toInt(), 1640, 330
    ),
    CHAOS_GOD(
        tr(R.string.boss_god_of_chaos), tr(R.string.boss_the_end_and_beginning_of_all),
        tr(R.string.boss_dragons_shadows_depths_and_time_they),
        tr(R.string.boss_4_phases_each_with_the_power_of_an_e),
        545f, 0xFF1A0410.toInt(), 0xFFFF2A6A.toInt(), 0xFFFF2A6A.toInt(), 3000, 600
    ),

    // ---------------- Chapter 6: the Forest of Souls ----------------
    DRYAD(
        tr(R.string.boss_the_dryad), tr(R.string.boss_spirit_of_the_trees),
        tr(R.string.boss_every_leaf_in_this_forest_heals_me_a),
        tr(R.string.boss_she_grows_healing_flowers_on_the_sid),
        285f, 0xFF1E4A22.toInt(), 0xFF9AFF7A.toInt(), 0xFF6CE07A.toInt(), 1700, 340
    ),
    GHOST_HUNTER(
        tr(R.string.boss_spirit_hunter), tr(R.string.bosssignatures_the_arrow_that_never_misses),
        tr(R.string.boss_i_ve_hunted_a_thousand_spirits_one_w),
        tr(R.string.boss_every_arrow_that_hits_you_leaves_a_h),
        360f, 0xFF2A3428.toInt(), 0xFFD8FFB0.toInt(), 0xFFB8E890.toInt(), 1740, 345
    ),
    SPIDER_QUEEN(
        tr(R.string.boss_spider_queen), tr(R.string.boss_the_weaver),
        tr(R.string.boss_the_web_is_already_around_you_you_ju),
        tr(R.string.boss_her_webs_stick_to_you_and_weaken_you),
        310f, 0xFF1A1020.toInt(), 0xFFC07AFF.toInt(), 0xFFA070E0.toInt(), 1780, 350
    ),
    SHAMAN(
        tr(R.string.boss_the_shaman), tr(R.string.boss_voice_of_the_ancestors),
        tr(R.string.boss_the_ancestors_whisper_your_weaknesse),
        tr(R.string.boss_he_switches_masks_a_fire_mask_an_ice),
        400f, 0xFF4A2A14.toInt(), 0xFFFFC060.toInt(), 0xFFE0A050.toInt(), 1820, 355
    ),
    ANCIENT_TREANT(
        tr(R.string.boss_ancient_treant), tr(R.string.boss_roots_of_the_world),
        tr(R.string.boss_i_ve_seen_thousands_of_seasons_i_ll),
        tr(R.string.boss_the_tree_goes_through_seasons_in_spr),
        400f, 0xFF3A2A18.toInt(), 0xFF9AE070.toInt(), 0xFF8AC060.toInt(), 1860, 360
    ),
    FOREST_SPIRIT(
        tr(R.string.boss_forest_spirit), tr(R.string.boss_soul_of_the_forest),
        tr(R.string.boss_i_am_the_rain_i_am_the_root_i_am_the),
        tr(R.string.boss_3_phases_1_she_hides_among_three_tre),
        450f, 0xFF0E3A2A.toInt(), 0xFFA0FFD8.toInt(), 0xFF7AF0C0.toInt(), 3200, 620
    ),

    // ---------------- Chapter 7: the Depths of the Sea ----------------
    SIREN(
        tr(R.string.boss_the_siren), tr(R.string.boss_the_bewitching_song),
        tr(R.string.boss_come_listen_just_one_more_note),
        tr(R.string.boss_while_she_sings_your_mana_barely_ref),
        380f, 0xFF143A5A.toInt(), 0xFF8AE8FF.toInt(), 0xFF6AD0F0.toInt(), 1900, 365
    ),
    GHOST_PIRATE(
        tr(R.string.boss_ghost_pirate), tr(R.string.boss_captain_of_the_sunken_ship),
        tr(R.string.boss_my_ship_sank_a_hundred_years_ago_my),
        tr(R.string.boss_sometimes_he_becomes_a_ghost_spells),
        390f, 0xFF1E2A30.toInt(), 0xFF8AFFD0.toInt(), 0xFF70E0B8.toInt(), 1940, 370
    ),
    ELECTRIC_JELLYFISH(
        tr(R.string.boss_electric_jellyfish), tr(R.string.boss_the_glow_of_the_depths),
        tr(R.string.boss_bzzzzz_do_you_feel_it_in_your_teeth),
        tr(R.string.boss_her_stings_paralyze_you_for_a_second),
        330f, 0xFF3A1A5A.toInt(), 0xFFE08AFF.toInt(), 0xFFC07AFF.toInt(), 1980, 375
    ),
    CRAB_KING(
        tr(R.string.boss_crab_king), tr(R.string.boss_armor_of_the_deep),
        tr(R.string.boss_a_thousand_year_old_shell_good_luck),
        tr(R.string.boss_his_armor_barely_cracks_when_it_s_cl),
        360f, 0xFF5A1A10.toInt(), 0xFFFF9A6A.toInt(), 0xFFFF7A4A.toInt(), 2020, 380
    ),
    MAELSTROM(
        tr(R.string.boss_the_living_maelstrom), tr(R.string.boss_the_swallower),
        tr(R.string.boss_everything_comes_back_to_me_in_the_e),
        tr(R.string.boss_the_tide_keeps_rising_the_higher_it),
        360f, 0xFF0A2A4A.toInt(), 0xFF5AC8FF.toInt(), 0xFF3AA8FF.toInt(), 2060, 385
    ),
    LEVIATHAN(
        tr(R.string.boss_the_leviathan), tr(R.string.boss_king_of_the_depths),
        tr(R.string.boss_the_ocean_is_my_body_and_you_re_stan),
        tr(R.string.boss_3_phases_1_he_dives_can_t_be_hit_and),
        470f, 0xFF0A1A3A.toInt(), 0xFF4AE0FF.toInt(), 0xFF3AB8FF.toInt(), 3400, 640
    ),

    // ---------------- Chapter 8: the Sky City ----------------
    ARCANE_ENGINEER(
        tr(R.string.boss_arcane_engineer), tr(R.string.boss_builder_of_machines),
        tr(R.string.boss_why_cast_spells_myself_i_have_machin),
        tr(R.string.boss_he_builds_turrets_on_the_sides_and_e),
        330f, 0xFF4A3A20.toInt(), 0xFFFFD070.toInt(), 0xFFE0B050.toInt(), 2100, 390
    ),
    RUNE_GOLEM(
        tr(R.string.boss_rune_golem), tr(R.string.boss_the_engraved_guardian),
        tr(R.string.boss_three_runes_one_order_one_mistake_an),
        tr(R.string.boss_there_are_three_runes_on_his_chest_h),
        460f, 0xFF3A3A4A.toInt(), 0xFF7AE0FF.toInt(), 0xFF8AC8FF.toInt(), 2140, 395
    ),
    GRIFFIN(
        tr(R.string.boss_the_griffin), tr(R.string.boss_wings_of_the_storm),
        tr(R.string.boss_kreeee_it_s_hungry_and_you_look_like),
        tr(R.string.boss_when_he_screeches_he_snatches_your_n),
        340f, 0xFF6A4A20.toInt(), 0xFFFFE0A0.toInt(), 0xFFFFC870.toInt(), 2180, 400
    ),
    ALCHEMIST(
        tr(R.string.boss_the_alchemist), tr(R.string.boss_transmuter_of_matter),
        tr(R.string.boss_red_green_blue_which_color_would_you),
        tr(R.string.boss_his_potions_red_burns_green_poisons),
        400f, 0xFF2A4A3A.toInt(), 0xFF9AFF6A.toInt(), 0xFF7AE07A.toInt(), 2220, 405
    ),
    GATEKEEPER(
        tr(R.string.boss_the_gatekeeper), tr(R.string.boss_the_opener_and_closer),
        tr(R.string.boss_two_gates_one_is_open_will_you_choos),
        tr(R.string.boss_he_stands_between_two_gates_only_one),
        410f, 0xFF3A2A4A.toInt(), 0xFFFFE6A0.toInt(), 0xFFD8C080.toInt(), 2260, 410
    ),
    SKY_KING(
        tr(R.string.boss_the_fallen_sky_king), tr(R.string.boss_the_king_who_lost_the_sky),
        tr(R.string.boss_this_city_was_mine_the_sky_was_mine),
        tr(R.string.boss_3_phases_1_two_crown_stones_protect),
        600f, 0xFF3A2A10.toInt(), 0xFFFFE070.toInt(), 0xFFFFD050.toInt(), 3600, 660
    ),

    // ---------------- Chapter 9: Beyond the Stars ----------------
    COSMIC_DEVOURER(
        tr(R.string.boss_cosmic_devourer), tr(R.string.boss_the_hunger_without_end),
        tr(R.string.boss_i_ve_swallowed_stars_i_ve_swallowed),
        tr(R.string.boss_he_drains_your_mana_all_the_time_and),
        375f, 0xFF140A2A.toInt(), 0xFFFF6AE0.toInt(), 0xFFE060D0.toInt(), 2300, 415
    ),
    VOID_ORACLE(
        tr(R.string.boss_void_oracle), tr(R.string.boss_she_who_sees_what_never_was),
        tr(R.string.boss_i_ve_seen_how_this_ends_want_to_hear),
        tr(R.string.boss_she_declares_a_prophecy_a_spell_you),
        420f, 0xFF1A1440.toInt(), 0xFF9AA8FF.toInt(), 0xFF8A90F0.toInt(), 2340, 420
    ),
    DARK_DOPPELGANGER(
        tr(R.string.boss_dark_doppelganger), tr(R.string.boss_you_from_the_other_side),
        tr(R.string.boss_i_know_every_spell_of_yours_i_am_you),
        tr(R.string.boss_he_casts_the_spells_you_cast_recentl),
        360f, 0xFF0A0A14.toInt(), 0xFFB0B0FF.toInt(), 0xFF9090D0.toInt(), 2380, 425
    ),
    CHRONOMANCER(
        tr(R.string.boss_the_chronomancer), tr(R.string.boss_lord_of_clocks),
        tr(R.string.boss_i_ve_already_beaten_you_you_just_hav),
        tr(R.string.boss_every_attack_of_his_returns_as_an_ec),
        370f, 0xFF3A2A10.toInt(), 0xFFFFD27A.toInt(), 0xFFFFC060.toInt(), 2420, 430
    ),
    NEWBORN_STAR(
        tr(R.string.boss_the_newborn_star), tr(R.string.boss_light_of_genesis),
        tr(R.string.boss_i_was_born_a_moment_ago_and_i_alread),
        tr(R.string.boss_the_star_heats_up_until_it_explodes),
        380f, 0xFF4A3010.toInt(), 0xFFFFF0A0.toInt(), 0xFFFFE070.toInt(), 2460, 435
    ),
    THE_VOID(
        tr(R.string.boss_the_void), tr(R.string.boss_the_end_before_the_beginning),
        tr(R.string.boss_before_magic_there_was_the_void_afte),
        tr(R.string.boss_5_phases_1_the_void_swallows_regular),
        600f, 0xFF06040E.toInt(), 0xFFD0B0FF.toInt(), 0xFFB08CFF.toInt(), 5000, 800
    ),

    // ---------------- Mega bosses: one optional giant per chapter (after its final) ----------------
    MEGA_TITAN(
        tr(R.string.boss_elemental_titan), tr(R.string.boss_the_giant_born_of_fire_ice_and_light),
        tr(R.string.boss_three_elements_one_body_and_you_so_s),
        tr(R.string.boss_4_phases_the_titan_switches_elements),
        1060f, 0xFF4A1A0A.toInt(), 0xFFFFB050.toInt(), 0xFFFF8A2A.toInt(), 3000, 600
    ),
    MEGA_NIGHT(
        tr(R.string.boss_mother_of_night), tr(R.string.boss_the_shadow_from_which_all_shadows_we),
        tr(R.string.boss_every_shadow_you_met_was_my_child_no),
        tr(R.string.boss_4_phases_darkness_lightning_lights_u),
        900f, 0xFF120822.toInt(), 0xFFC08CFF.toInt(), 0xFFA05CFF.toInt(), 3200, 640
    ),
    MEGA_WINTER(
        tr(R.string.boss_eternal_winter), tr(R.string.boss_the_frost_colossus_beneath_the_ice),
        tr(R.string.boss_summer_is_dead_spring_is_dead_only_i),
        tr(R.string.boss_4_phases_a_snowstorm_blows_draw_on_t),
        940f, 0xFF0C2A48.toInt(), 0xFFB8F4FF.toInt(), 0xFF7FE0FF.toInt(), 3400, 680
    ),
    MEGA_SPHINX(
        tr(R.string.boss_sphinx_of_time), tr(R.string.boss_keeper_of_the_last_riddle),
        tr(R.string.boss_one_question_wizard_how_much_time_do),
        tr(R.string.boss_4_phases_she_slows_your_time_an_ice),
        1120f, 0xFF3A2808.toInt(), 0xFFFFE08A.toInt(), 0xFFFFC85A.toInt(), 3600, 720
    ),
    MEGA_HEART(
        tr(R.string.boss_heart_of_chaos), tr(R.string.boss_what_remained_when_the_god_fell),
        tr(R.string.boss_the_god_you_defeated_he_was_only_the),
        tr(R.string.boss_5_phases_each_a_different_chaos_mirr),
        880f, 0xFF3A0618.toInt(), 0xFFFF6A9A.toInt(), 0xFFFF2A6A.toInt(), 4000, 800
    ),
    MEGA_WORLD_TREE(
        tr(R.string.boss_the_corrupted_world_tree), tr(R.string.boss_the_root_that_poisoned_the_forest),
        tr(R.string.boss_for_a_thousand_years_i_drank_the_lig),
        tr(R.string.boss_4_phases_healing_flowers_on_the_side),
        850f, 0xFF0C2A14.toInt(), 0xFF9AFF8A.toInt(), 0xFF5CE08A.toInt(), 3800, 760
    ),
    MEGA_SERPENT(
        tr(R.string.boss_serpent_of_the_deep), tr(R.string.boss_the_wave_without_end),
        tr(R.string.boss_the_sea_remembers_every_ship_it_swal),
        tr(R.string.boss_4_phases_it_dives_save_mana_a_giant),
        860f, 0xFF06203A.toInt(), 0xFF8AD8FF.toInt(), 0xFF3AA8FF.toInt(), 4000, 800
    ),
    MEGA_COLOSSUS(
        tr(R.string.boss_sky_colossus), tr(R.string.boss_the_machine_that_built_the_city),
        tr(R.string.boss_i_ve_calculated_every_spell_you_ll_c),
        tr(R.string.boss_4_phases_turrets_on_the_sides_destro),
        960f, 0xFF2A2440.toInt(), 0xFFFFF0B0.toInt(), 0xFFFFE08A.toInt(), 4200, 840
    ),
    MEGA_TWILIGHT(
        tr(R.string.boss_the_last_twilight), tr(R.string.boss_what_comes_after_the_end),
        tr(R.string.boss_the_void_was_only_the_door_i_am_what),
        tr(R.string.boss_5_phases_all_the_abilities_of_the_wi),
        930f, 0xFF0A0418.toInt(), 0xFFE0C8FF.toInt(), 0xFFB08CFF.toInt(), 5000, 1000
    );

    val number: Int get() = ordinal + 1
    /** An optional giant after a chapter's final (not part of the campaign's order). */
    val isMega: Boolean get() = ordinal >= CAMPAIGN_COUNT
    /** The title a mega boss's first defeat gives (null for the campaign bosses). */
    val megaTitle: String? get() = when (this) {
        MEGA_TITAN -> tr(R.string.boss_titan_breaker)
        MEGA_NIGHT -> tr(R.string.boss_night_banisher)
        MEGA_WINTER -> tr(R.string.boss_winter_thawer)
        MEGA_SPHINX -> tr(R.string.boss_riddle_solver)
        MEGA_HEART -> tr(R.string.boss_heart_smasher)
        MEGA_WORLD_TREE -> tr(R.string.boss_tree_keeper)
        MEGA_SERPENT -> tr(R.string.boss_serpent_tamer)
        MEGA_COLOSSUS -> tr(R.string.boss_giant_feller)
        MEGA_TWILIGHT -> tr(R.string.boss_lord_of_twilight)
        else -> null
    }
    val chapter: Chapter get() = if (isMega) Chapter.entries[ordinal - CAMPAIGN_COUNT] else Chapter.entries[ordinal / BOSSES_PER_CHAPTER]
    /** 1..6 inside its chapter (a mega boss is the seventh). */
    val numberInChapter: Int get() = if (isMega) BOSSES_PER_CHAPTER + 1 else ordinal % BOSSES_PER_CHAPTER + 1

    /**
     * Spells up to this unlock level are available in this fight even for a lower-level
     * player, because the boss's mechanic needs them (lightning vs the dragon, vortex vs bats...).
     */
    val spellLevel: Int get() = when (this) {
        FIRE_APPRENTICE -> 1
        ICE_WITCH -> 3
        else -> 6
    }

    /** The last boss of its chapter (multi-phase, gives the chapter's title). */
    val isFinal: Boolean get() = !isMega && numberInChapter == BOSSES_PER_CHAPTER

    /** Number of phases (shown on the HP bar). */
    val phases: Int get() = when {
        isMega -> MegaSpec.of(this).phases
        this == THE_VOID -> 5
        this == CHAOS_GOD -> 4
        isFinal -> 3
        this == MUMMY -> 2
        else -> 1
    }

    /** A fight at or under this many seconds can earn 3 stars. */
    val parSeconds: Float get() = maxHp * PAR_SECONDS_PER_HP

    /** Shown when the player is struggling against this boss. */
    /**
     * Spells that help a lot against this boss (its "how to win" asks for them). Fights use only
     * the equipped loadout, so the boss intro warns when they aren't equipped.
     */
    val keySpells: List<Spell> get() = when (this) {
        FIRE_APPRENTICE, SHADOW_THIEF, PUPPETEER, SHADOW_LORD, SNOW_GIANT, ICE_QUEEN, FROZEN_KRAKEN, SAND_GUARDIAN,
        MUMMY, LAVA_DEMON, FOREST_SPIRIT, ELECTRIC_JELLYFISH, CRAB_KING, LEVIATHAN, GRIFFIN, SKY_KING -> listOf(Spell.SHIELD)
        ICE_WITCH, GIANT_SCORPION, GHOST_HUNTER, GHOST_PIRATE -> listOf(Spell.SHIELD, Spell.HEAL)
        LIGHTNING_LORD -> listOf(Spell.SHIELD, Spell.VORTEX)
        DRAGON, CHAOS_GOD, COSMIC_DEVOURER -> listOf(Spell.LIGHTNING, Spell.SHIELD)
        VAMPIRE, ICE_GOLEM, ANCIENT_TREANT -> listOf(Spell.FIREBALL)
        BAT_KING, SIREN -> listOf(Spell.LIGHTNING)
        FROST_WOLF, NEWBORN_STAR -> listOf(Spell.SHIELD, Spell.ICE)
        TIME_WIZARD, MAELSTROM, CHRONOMANCER -> listOf(Spell.ICE)
        PHARAOH -> listOf(Spell.SHIELD, Spell.HEAL, Spell.ICE)
        SPIDER_QUEEN -> listOf(Spell.FIREBALL, Spell.LIGHTNING)
        ALCHEMIST -> listOf(Spell.HEAL)
        MEGA_TITAN -> listOf(Spell.SHIELD, Spell.ICE, Spell.FIREBALL)
        MEGA_NIGHT -> listOf(Spell.SHIELD, Spell.LIGHTNING)
        MEGA_WINTER -> listOf(Spell.SHIELD, Spell.FIREBALL)
        MEGA_SPHINX -> listOf(Spell.SHIELD, Spell.ICE)
        MEGA_HEART, MEGA_COLOSSUS, MEGA_TWILIGHT -> listOf(Spell.SHIELD, Spell.HEAL)
        MEGA_WORLD_TREE -> listOf(Spell.FIREBALL, Spell.HEAL)
        MEGA_SERPENT -> listOf(Spell.SHIELD, Spell.LIGHTNING)
        else -> emptyList()
    }

    val hint: String get() = when (this) {
        FIRE_APPRENTICE -> tr(R.string.boss_hint_draw_a_circle_when_the_fireball)
        ICE_WITCH -> tr(R.string.boss_hint_after_a_volley_of_three_shards)
        LIGHTNING_LORD -> tr(R.string.boss_hint_when_the_giant_bolt_charges_rai)
        MIRROR_SPIRIT -> tr(R.string.boss_hint_when_she_shimmers_don_t_cast_an)
        NECROMANCER -> tr(R.string.boss_hint_draw_an_attack_spell_right_on_t)
        DRAGON -> tr(R.string.boss_hint_when_the_dragon_is_in_the_air_o)
        SHADOW_THIEF -> tr(R.string.boss_hint_block_the_daggers_with_a_shield)
        PUPPETEER -> tr(R.string.boss_hint_during_the_purple_strings_don_t)
        ILLUSIONIST -> tr(R.string.boss_hint_look_for_the_golden_sparkle_and)
        VAMPIRE -> tr(R.string.boss_hint_use_fireballs_they_hurt_the_vam)
        BAT_KING -> tr(R.string.boss_hint_bats_on_you_draw_lightning_zigz)
        SHADOW_LORD -> tr(R.string.boss_hint_when_the_shadow_hands_get_ready)
        SNOW_GIANT -> tr(R.string.boss_hint_wait_with_the_shield_until_the)
        STORM_SPIRIT -> tr(R.string.boss_hint_when_the_wind_blows_draw_on_the)
        FROST_WOLF -> tr(R.string.boss_hint_cast_an_ice_shard_v_on_the_wolf)
        ICE_QUEEN -> tr(R.string.boss_hint_when_she_aims_at_one_of_your_sp)
        ICE_GOLEM -> tr(R.string.boss_hint_only_fire_really_hurts_the_gole)
        FROZEN_KRAKEN -> tr(R.string.boss_hint_draw_the_spell_above_one_of_the)
        SAND_GUARDIAN -> tr(R.string.boss_hint_in_a_sandstorm_raise_a_shield_t)
        MIRROR_DEMON -> tr(R.string.boss_hint_never_cast_the_same_attack_spel)
        TIME_WIZARD -> tr(R.string.boss_hint_when_the_clock_spins_cast_an_ic)
        MUMMY -> tr(R.string.boss_hint_don_t_spend_everything_at_the_s)
        GIANT_SCORPION -> tr(R.string.boss_hint_poisoned_draw_heal_line_up_it_c)
        PHARAOH -> tr(R.string.boss_hint_in_phase_3_when_your_time_is_sl)
        LAVA_DEMON -> tr(R.string.boss_hint_don_t_wait_cast_a_spell_every_s)
        TWINS -> tr(R.string.boss_hint_don_t_kill_one_twin_too_fast_we)
        SPELL_MIMIC -> tr(R.string.boss_hint_after_an_attack_cast_a_shield_h)
        BLIND_PROPHET -> tr(R.string.boss_hint_don_t_cast_the_spell_in_the_eye)
        DEATH_KNIGHT -> tr(R.string.boss_hint_cast_two_different_spells_in_qu)
        CHAOS_GOD -> tr(R.string.boss_hint_phase_1_lightning_when_he_s_in)
        DRYAD -> tr(R.string.boss_hint_draw_the_spell_above_the_healin)
        GHOST_HUNTER -> tr(R.string.boss_hint_draw_heal_line_up_to_erase_the)
        SPIDER_QUEEN -> tr(R.string.boss_hint_a_web_on_you_a_fireball_triangl)
        SHAMAN -> tr(R.string.boss_hint_fire_mask_ice_ice_mask_lightnin)
        ANCIENT_TREANT -> tr(R.string.boss_hint_in_winter_only_a_fireball_gets)
        FOREST_SPIRIT -> tr(R.string.boss_hint_phase_1_aim_at_the_shimmering_o)
        SIREN -> tr(R.string.boss_hint_when_the_siren_sings_cast_light)
        GHOST_PIRATE -> tr(R.string.boss_hint_when_he_s_a_see_through_ghost_d)
        ELECTRIC_JELLYFISH -> tr(R.string.boss_hint_don_t_cast_lightning_on_her_it)
        CRAB_KING -> tr(R.string.boss_hint_attack_right_after_he_attacks_t)
        MAELSTROM -> tr(R.string.boss_hint_cast_an_ice_shard_v_when_the_ti)
        LEVIATHAN -> tr(R.string.boss_hint_when_he_dives_wait_and_save_man)
        ARCANE_ENGINEER -> tr(R.string.boss_hint_draw_the_spell_above_the_turret)
        RUNE_GOLEM -> tr(R.string.boss_hint_cast_the_spell_of_the_lit_rune)
        GRIFFIN -> tr(R.string.boss_hint_when_the_griffin_screeches_cast)
        ALCHEMIST -> tr(R.string.boss_hint_when_he_drinks_attack_right_awa)
        GATEKEEPER -> tr(R.string.boss_hint_draw_the_spell_above_the_open_g)
        SKY_KING -> tr(R.string.boss_hint_phase_1_smash_the_crown_stones)
        COSMIC_DEVOURER -> tr(R.string.boss_hint_lightning_scatters_the_hunger_w)
        VOID_ORACLE -> tr(R.string.boss_hint_cast_the_spell_in_the_prophecy)
        DARK_DOPPELGANGER -> tr(R.string.boss_hint_when_he_tries_to_swap_fates_att)
        CHRONOMANCER -> tr(R.string.boss_hint_your_mana_is_shrinking_an_ice_s)
        NEWBORN_STAR -> tr(R.string.boss_hint_an_ice_shard_cools_the_star_bef)
        THE_VOID -> tr(R.string.boss_hint_phase_1_combo_phase_2_the_shimm)
        MEGA_TITAN -> tr(R.string.boss_hint_cast_the_opposite_element_again)
        MEGA_NIGHT -> tr(R.string.boss_hint_in_the_darkness_lightning_zigza)
        MEGA_WINTER -> tr(R.string.boss_hint_in_the_storm_draw_on_the_side_t)
        MEGA_SPHINX -> tr(R.string.boss_hint_time_slowed_an_ice_shard_v_on_h)
        MEGA_HEART -> tr(R.string.boss_hint_during_the_mirror_don_t_cast_du)
        MEGA_WORLD_TREE -> tr(R.string.boss_hint_destroy_the_healing_flowers_fir)
        MEGA_SERPENT -> tr(R.string.boss_hint_when_it_dives_don_t_waste_mana)
        MEGA_COLOSSUS -> tr(R.string.boss_hint_destroy_the_turrets_with_runes)
        MEGA_TWILIGHT -> tr(R.string.boss_hint_mix_spells_save_mana_for_a_shie)
    }

    /** XP for a victory: Hard Mode pays more. */
    fun xpFor(first: Boolean, difficulty: BossDifficulty): Int = when (difficulty) {
        BossDifficulty.HARD -> if (first) xpRepeat * 3 else xpRepeat * 3 / 2
        else -> if (first) xpFirst else xpRepeat
    }

    /** 1-3 stars from the HP left (0..1) and the fight time. */
    fun stars(hpLeft: Float, seconds: Float, difficulty: BossDifficulty = BossDifficulty.NORMAL): Int {
        val s = when {
            hpLeft >= 0.6f && seconds <= parSeconds -> 3
            hpLeft >= 0.3f || seconds <= parSeconds * 1.3f -> 2
            else -> 1
        }
        return s.coerceAtMost(difficulty.maxStars)
    }

    companion object {
        const val BOSSES_PER_CHAPTER = 6
        /** The first five chapters (up to the God of Chaos): beating them opens Hard Mode and the Boss Rush. */
        const val CLASSIC_COUNT = 30
        /** The chapter finals: the short Boss Rush. */
        val finals: List<Boss> get() = entries.filter { it.isFinal }
        /** The campaign's bosses, in order (the mega bosses come after them in the enum). */
        const val CAMPAIGN_COUNT = 54
        val campaign: List<Boss> by lazy { entries.take(CAMPAIGN_COUNT) }
        /** The optional mega bosses, one per chapter. */
        val megas: List<Boss> by lazy { entries.drop(CAMPAIGN_COUNT) }
        /** The mega boss of [c]. */
        fun megaOf(c: Chapter): Boss = megas[c.ordinal]
        /** Title for beating every mega boss. */
        val MEGA_SLAYER_TITLE = tr(R.string.boss_giant_slayer)
        val DRAGON_SLAYER_TITLE = tr(R.string.boss_dragon_slayer)
        const val XP_LOSS = 30
        /** Extra XP the first time a boss is beaten with 3 stars. */
        const val XP_THREE_STARS = 100
        const val PAR_SECONDS_PER_HP = 0.3f
        /** Losses in a row before easy mode is offered. */
        const val EASY_AFTER_LOSSES = 3
        /** Boss Rush: share of max HP healed between fights. */
        const val RUSH_HEAL = 0.35f
        /** Between mega bosses in the Mega Rush. */
        const val MEGA_RUSH_HEAL = 0.6f
        /** Boss Rush: XP per boss defeated, and for finishing all of them. */
        const val RUSH_XP_PER_BOSS = 40
        const val RUSH_XP_FULL = 1500
    }
}
