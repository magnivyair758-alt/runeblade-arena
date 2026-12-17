package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import com.spellcast.duel.game.MegaAbility.ARMOR
import com.spellcast.duel.game.MegaAbility.BARRAGE
import com.spellcast.duel.game.MegaAbility.BEAM
import com.spellcast.duel.game.MegaAbility.DARKNESS
import com.spellcast.duel.game.MegaAbility.DRAIN
import com.spellcast.duel.game.MegaAbility.ECHO
import com.spellcast.duel.game.MegaAbility.GALE
import com.spellcast.duel.game.MegaAbility.METEORS
import com.spellcast.duel.game.MegaAbility.MIRROR
import com.spellcast.duel.game.MegaAbility.POISON
import com.spellcast.duel.game.MegaAbility.PROPHECY
import com.spellcast.duel.game.MegaAbility.RITUAL
import com.spellcast.duel.game.MegaAbility.SANDSTORM
import com.spellcast.duel.game.MegaAbility.SEAL
import com.spellcast.duel.game.MegaAbility.SPLIT
import com.spellcast.duel.game.MegaAbility.SUBMERGE
import com.spellcast.duel.game.MegaAbility.SUMMON
import com.spellcast.duel.game.MegaAbility.TIME_SLOW

/** The nine mega bosses: phases, ability names and phase lines. */
object MegaSpecs {
    val all: Map<Boss, MegaSpec> by lazy { listOf(titan, night, winter, sphinx, heart, worldTree, serpent, colossus, twilight).associateBy { it.boss } }

    private val titan = MegaSpec(
        Boss.MEGA_TITAN,
        listOf(
            MegaPhase(listOf(BARRAGE, BEAM, RITUAL), Spell.FIREBALL, ShotKind.LAVA, 9f, stance = Spell.FIREBALL),
            MegaPhase(listOf(BARRAGE, SEAL, BEAM), Spell.ICE, ShotKind.FROST_ORB, 7.5f, stance = Spell.ICE),
            MegaPhase(listOf(GALE, BEAM, ARMOR), Spell.LIGHTNING, ShotKind.JOLT, 8f, stance = Spell.LIGHTNING),
            MegaPhase(listOf(METEORS, BEAM, RITUAL, BARRAGE), Spell.FIREBALL, ShotKind.CHAOS, 10f, enraged = true),
        ),
        mapOf(
            BARRAGE to tr(R.string.megaspecs_elemental_barrage), BEAM to tr(R.string.megaspecs_elemental_beam), RITUAL to tr(R.string.megaspecs_titan_s_heart), SEAL to tr(R.string.megaspecs_frost_seal),
            GALE to tr(R.string.megaspecs_lightning_storm), ARMOR to tr(R.string.megaspecs_magma_armor), METEORS to tr(R.string.combo_meteor_shower),
        ),
        listOf(tr(R.string.megaspecs_the_ice_is_mine_too), tr(R.string.megaspecs_feel_the_storm_in_your_bones), tr(R.string.megaspecs_enough_the_three_elements_together)),
        listOf(
            tr(R.string.megaspecs_phase_2_the_ice_titan_fire_hurts_it),
            tr(R.string.megaspecs_phase_3_the_lightning_titan_lightnin),
            tr(R.string.megaspecs_final_phase_all_the_elements_togethe),
        ),
        minion = MechTarget.Kind.WISP, meteor = ShotKind.DEBRIS, power = 1.13f,
    )

    private val night = MegaSpec(
        Boss.MEGA_NIGHT,
        listOf(
            MegaPhase(listOf(DARKNESS, BARRAGE, DRAIN), Spell.FIREBALL, ShotKind.SHADOW, 9f),
            MegaPhase(listOf(SPLIT, DRAIN, BEAM), Spell.FIREBALL, ShotKind.SHADOW, 9.5f),
            MegaPhase(listOf(SUMMON, DARKNESS, MIRROR), Spell.FIREBALL, ShotKind.BAT, 9f),
            MegaPhase(listOf(BEAM, SPLIT, DRAIN, BARRAGE), Spell.FIREBALL, ShotKind.SHADOW, 10.5f, enraged = true),
        ),
        mapOf(
            DARKNESS to tr(R.string.megaspecs_endless_night), BARRAGE to tr(R.string.megaspecs_bat_swarm), DRAIN to tr(R.string.megaspecs_night_s_kiss), SPLIT to tr(R.string.megaspecs_three_mothers),
            BEAM to tr(R.string.megaspecs_black_moonbeam), SUMMON to tr(R.string.megaspecs_children_of_shadow), MIRROR to tr(R.string.megaspecs_night_mirror),
        ),
        listOf(tr(R.string.megaspecs_my_children_hide_inside_me), tr(R.string.megaspecs_come_to_me_children_of_shadow), tr(R.string.megaspecs_the_night_never_ends_never)),
        listOf(
            tr(R.string.megaspecs_phase_2_she_splits_look_for_the_shim),
            tr(R.string.megaspecs_phase_3_the_children_of_shadow_heal),
            tr(R.string.megaspecs_final_phase_the_whole_night_is_furio),
        ),
        minion = MechTarget.Kind.WISP, meteor = ShotKind.SHADOW, power = 1.28f,
    )

    private val winter = MegaSpec(
        Boss.MEGA_WINTER,
        listOf(
            MegaPhase(listOf(GALE, BARRAGE, BEAM), Spell.ICE, ShotKind.FROST_ORB, 9f),
            MegaPhase(listOf(ARMOR, SEAL, METEORS), Spell.ICE, ShotKind.BOULDER, 9f),
            MegaPhase(listOf(TIME_SLOW, GALE, BEAM), Spell.ICE, ShotKind.FROST_ORB, 9.5f),
            MegaPhase(listOf(METEORS, ARMOR, BARRAGE, BEAM), Spell.ICE, ShotKind.BOULDER, 9.5f, enraged = true),
        ),
        mapOf(
            GALE to tr(R.string.combo_blizzard), BARRAGE to tr(R.string.megaspecs_ice_splinters), BEAM to tr(R.string.megaspecs_winter_s_breath), ARMOR to tr(R.string.megaspecs_glacier_armor),
            SEAL to tr(R.string.megaspecs_frost_seal), METEORS to tr(R.string.combo_avalanche), TIME_SLOW to tr(R.string.megaspecs_time_freeze),
        ),
        listOf(tr(R.string.megaspecs_the_glacier_wraps_around_me), tr(R.string.megaspecs_even_time_freezes_before_me), tr(R.string.megaspecs_endless_winter)),
        listOf(
            tr(R.string.megaspecs_phase_2_glacier_armor_a_piercing_com),
            tr(R.string.megaspecs_phase_3_time_freezes_an_ice_shard_br),
            tr(R.string.megaspecs_final_phase_all_of_winter_falls_on_y),
        ),
        minion = MechTarget.Kind.WISP, meteor = ShotKind.AVALANCHE, power = 1.25f,
    )

    private val sphinx = MegaSpec(
        Boss.MEGA_SPHINX,
        listOf(
            MegaPhase(listOf(TIME_SLOW, PROPHECY, BARRAGE), Spell.FIREBALL, ShotKind.SAND, 9f),
            MegaPhase(listOf(SANDSTORM, BEAM, ECHO), Spell.FIREBALL, ShotKind.SUNBEAM, 9.5f),
            MegaPhase(listOf(PROPHECY, POISON, SEAL), Spell.FIREBALL, ShotKind.SAND, 9.5f),
            MegaPhase(listOf(ECHO, BEAM, TIME_SLOW, METEORS), Spell.FIREBALL, ShotKind.SUNBEAM, 10.5f, enraged = true),
        ),
        mapOf(
            TIME_SLOW to tr(R.string.megaspecs_the_hourglass), PROPHECY to tr(R.string.megaspecs_the_riddle), BARRAGE to tr(R.string.megaspecs_sun_arrows), SANDSTORM to tr(R.string.megaspecs_desert_storm),
            BEAM to tr(R.string.megaspecs_eye_of_the_sun), ECHO to tr(R.string.megaspecs_echo_of_time), POISON to tr(R.string.megaspecs_golden_scorpions), SEAL to tr(R.string.megaspecs_pyramid_seal), METEORS to tr(R.string.megaspecs_rain_of_stones),
        ),
        listOf(tr(R.string.megaspecs_the_sand_remembers_everything), tr(R.string.megaspecs_second_riddle_what_stings_and_cannot), tr(R.string.megaspecs_your_time_is_up)),
        listOf(
            tr(R.string.megaspecs_phase_2_the_desert_storm_hides_her_s),
            tr(R.string.megaspecs_phase_3_riddles_and_scorpions_heal_t),
            tr(R.string.megaspecs_final_phase_time_itself_is_collapsin),
        ),
        minion = MechTarget.Kind.EGG, meteor = ShotKind.DEBRIS, power = 1.12f,
    )

    private val heart = MegaSpec(
        Boss.MEGA_HEART,
        listOf(
            MegaPhase(listOf(MIRROR, BARRAGE, BEAM), Spell.FIREBALL, ShotKind.CHAOS, 9.5f),
            MegaPhase(listOf(METEORS, RITUAL, BARRAGE), Spell.FIREBALL, ShotKind.LAVA, 10f),
            MegaPhase(listOf(ARMOR, SEAL, BEAM), Spell.FIREBALL, ShotKind.SCYTHE, 10f),
            MegaPhase(listOf(SUMMON, DRAIN, SPLIT), Spell.FIREBALL, ShotKind.CHAOS, 10f),
            MegaPhase(listOf(BEAM, METEORS, MIRROR, BARRAGE), Spell.FIREBALL, ShotKind.CHAOS, 11f, enraged = true),
        ),
        mapOf(
            MIRROR to tr(R.string.megaspecs_chaos_mirror), BARRAGE to tr(R.string.megaspecs_chaos_barrage), BEAM to tr(R.string.megaspecs_chaos_beam), METEORS to tr(R.string.megaspecs_lava_rain), RITUAL to tr(R.string.megaspecs_heartbeat),
            ARMOR to tr(R.string.megaspecs_god_s_armor), SEAL to tr(R.string.megaspecs_chaos_seal), SUMMON to tr(R.string.megaspecs_shards_of_the_god), DRAIN to tr(R.string.megaspecs_chaos_hunger), SPLIT to tr(R.string.megaspecs_reflections),
        ),
        listOf(tr(R.string.megaspecs_lava_flows_in_my_veins), tr(R.string.megaspecs_the_armor_of_a_god_is_falling), tr(R.string.megaspecs_shards_of_the_god_rise), tr(R.string.megaspecs_the_heart_beats_slowly_and_then_boom)),
        listOf(
            tr(R.string.megaspecs_phase_2_lava_rain_and_a_ritual_break),
            tr(R.string.megaspecs_phase_3_god_s_armor_only_a_piercing),
            tr(R.string.megaspecs_phase_4_the_shards_of_the_god_heal_t),
            tr(R.string.megaspecs_final_phase_all_of_chaos_breaks_loos),
        ),
        minion = MechTarget.Kind.JEWEL, meteor = ShotKind.LAVA, power = 1.25f,
    )

    private val worldTree = MegaSpec(
        Boss.MEGA_WORLD_TREE,
        listOf(
            MegaPhase(listOf(SUMMON, POISON, BARRAGE), Spell.FIREBALL, ShotKind.THORN, 9f),
            MegaPhase(listOf(SEAL, BEAM, POISON), Spell.FIREBALL, ShotKind.LEAF, 9.5f),
            MegaPhase(listOf(RITUAL, SUMMON, GALE), Spell.FIREBALL, ShotKind.SEED, 9.5f),
            MegaPhase(listOf(BARRAGE, POISON, BEAM, METEORS), Spell.FIREBALL, ShotKind.THORN, 10.5f, enraged = true),
        ),
        mapOf(
            SUMMON to tr(R.string.megaspecs_flowers_of_death), POISON to tr(R.string.megaspecs_poison_rain), BARRAGE to tr(R.string.megaspecs_thorn_barrage), SEAL to tr(R.string.megaspecs_grasping_roots),
            BEAM to tr(R.string.megaspecs_corrupted_light), RITUAL to tr(R.string.megaspecs_light_drinking), GALE to tr(R.string.megaspecs_leaf_storm), METEORS to tr(R.string.megaspecs_falling_fruit),
        ),
        listOf(tr(R.string.megaspecs_my_roots_run_deeper_than_any_spell), tr(R.string.megaspecs_i_drink_the_light_of_the_forest), tr(R.string.megaspecs_the_last_autumn)),
        listOf(
            tr(R.string.megaspecs_phase_2_grasping_roots_catch_spells),
            tr(R.string.megaspecs_phase_3_it_drinks_light_break_the_ri),
            tr(R.string.megaspecs_final_phase_the_corrupted_forest_is),
        ),
        minion = MechTarget.Kind.FLOWER, meteor = ShotKind.SEED, power = 1.12f,
    )

    private val serpent = MegaSpec(
        Boss.MEGA_SERPENT,
        listOf(
            MegaPhase(listOf(BARRAGE, SUBMERGE, BEAM), Spell.ICE, ShotKind.TIDE, 9f),
            MegaPhase(listOf(SUMMON, POISON, DRAIN), Spell.ICE, ShotKind.CLAW, 9.5f),
            MegaPhase(listOf(SUBMERGE, SANDSTORM, BEAM), Spell.ICE, ShotKind.TIDE, 9.5f),
            MegaPhase(listOf(BEAM, SUBMERGE, BARRAGE, DRAIN), Spell.ICE, ShotKind.TIDE, 10.5f, enraged = true),
        ),
        mapOf(
            BARRAGE to tr(R.string.megaspecs_scale_barrage), SUBMERGE to tr(R.string.megaspecs_dive), BEAM to tr(R.string.megaspecs_breath_of_the_deep), SUMMON to tr(R.string.megaspecs_serpent_eggs),
            POISON to tr(R.string.megaspecs_venom), DRAIN to tr(R.string.spell_vortex), SANDSTORM to tr(R.string.megaspecs_abyss_mist),
        ),
        listOf(tr(R.string.megaspecs_my_eggs_are_hatching), tr(R.string.megaspecs_the_mist_rises_from_the_deep), tr(R.string.megaspecs_the_whole_sea_rises_against_you)),
        listOf(
            tr(R.string.megaspecs_phase_2_the_serpent_s_eggs_hatch_des),
            tr(R.string.megaspecs_phase_3_mist_hides_its_attacks),
            tr(R.string.megaspecs_final_phase_the_serpent_is_furious),
        ),
        minion = MechTarget.Kind.EGG, meteor = ShotKind.TIDE, power = 1.21f,
    )

    private val colossus = MegaSpec(
        Boss.MEGA_COLOSSUS,
        listOf(
            MegaPhase(listOf(SUMMON, BARRAGE, BEAM), Spell.LIGHTNING, ShotKind.GEAR, 9f),
            MegaPhase(listOf(PROPHECY, ARMOR, METEORS), Spell.LIGHTNING, ShotKind.RUNE, 9.5f),
            MegaPhase(listOf(SEAL, ECHO, SUMMON), Spell.LIGHTNING, ShotKind.CANNON, 9.5f),
            MegaPhase(listOf(BEAM, ARMOR, BARRAGE, METEORS), Spell.LIGHTNING, ShotKind.GEAR, 10.5f, enraged = true),
        ),
        mapOf(
            SUMMON to tr(R.string.megaspecs_defense_turrets), BARRAGE to tr(R.string.megaspecs_gear_barrage), BEAM to tr(R.string.megaspecs_sky_beam), PROPHECY to tr(R.string.megaspecs_command_rune),
            ARMOR to tr(R.string.megaspecs_metal_armor), METEORS to tr(R.string.megaspecs_rain_of_shards), SEAL to tr(R.string.megaspecs_spell_lock), ECHO to tr(R.string.megaspecs_repeating_mechanism),
        ),
        listOf(tr(R.string.megaspecs_loading_command_runes), tr(R.string.megaspecs_mechanism_number_three_activate), tr(R.string.megaspecs_error_error_total_destruction)),
        listOf(
            tr(R.string.megaspecs_phase_2_runes_cast_the_spell_the_run),
            tr(R.string.megaspecs_phase_3_the_turrets_return_and_your),
            tr(R.string.megaspecs_final_phase_the_machine_goes_out_of),
        ),
        minion = MechTarget.Kind.TURRET, meteor = ShotKind.DEBRIS, power = 1.22f,
    )

    private val twilight = MegaSpec(
        Boss.MEGA_TWILIGHT,
        listOf(
            MegaPhase(listOf(DARKNESS, SPLIT, BARRAGE), Spell.FIREBALL, ShotKind.VOID, 9.5f),
            MegaPhase(listOf(SEAL, TIME_SLOW, BEAM), Spell.FIREBALL, ShotKind.STAR, 10f),
            MegaPhase(listOf(MIRROR, SUMMON, DRAIN), Spell.FIREBALL, ShotKind.VOID, 10f),
            MegaPhase(listOf(GALE, PROPHECY, ECHO, METEORS), Spell.FIREBALL, ShotKind.STAR, 10f),
            MegaPhase(listOf(BEAM, ARMOR, BARRAGE, METEORS, MIRROR), Spell.FIREBALL, ShotKind.VOID, 11.5f, enraged = true),
        ),
        mapOf(
            DARKNESS to tr(R.string.megaspecs_world_sunset), SPLIT to tr(R.string.megaspecs_shadows_of_the_end), BARRAGE to tr(R.string.megaspecs_dying_star_barrage), SEAL to tr(R.string.megaspecs_seal_of_the_end),
            TIME_SLOW to tr(R.string.megaspecs_the_last_moment), BEAM to tr(R.string.megaspecs_twilight_beam), MIRROR to tr(R.string.megaspecs_mirror_of_the_end), SUMMON to tr(R.string.megaspecs_star_embers),
            DRAIN to tr(R.string.megaspecs_the_great_drain), GALE to tr(R.string.megaspecs_void_spirit), PROPHECY to tr(R.string.megaspecs_the_last_prophecy), ECHO to tr(R.string.megaspecs_echo_of_eternity),
            ARMOR to tr(R.string.megaspecs_twilight_armor), METEORS to tr(R.string.megaspecs_falling_stars),
        ),
        listOf(tr(R.string.megaspecs_your_time_is_mine_now), tr(R.string.megaspecs_every_light_that_ever_was_i_steal_it), tr(R.string.megaspecs_hear_the_last_prophecy), tr(R.string.megaspecs_there_is_no_after_there_is_only_now)),
        listOf(
            tr(R.string.megaspecs_phase_2_time_and_your_spells_get_loc),
            tr(R.string.megaspecs_phase_3_mirrors_and_embers_don_t_cas),
            tr(R.string.megaspecs_phase_4_the_void_spirit_and_the_last),
            tr(R.string.megaspecs_final_phase_the_twilight_is_furious),
        ),
        minion = MechTarget.Kind.WISP, meteor = ShotKind.STAR, power = 1.25f,
    )
}
