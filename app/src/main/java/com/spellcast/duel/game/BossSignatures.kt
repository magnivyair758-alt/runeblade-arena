package com.spellcast.duel.game


import com.spellcast.duel.R
import com.spellcast.duel.tr
/**
 * The shape of a signature attack: how many shots, from where and how they fly.
 * Every boss's signature attacks use different patterns, and no two bosses share a
 * pattern with the same look ([ShotKind]).
 */
enum class SigPattern(
    /** The Hebrew tip shown in the warning (and in the bestiary). */
    val tip: String,
) {
    /** Three shots at once, fanning out. */
    FAN(tr(R.string.bosssignatures_a_fan_of_three_attacks_one_shield_st)),
    /** Four quick shots in a row. */
    CHAIN(tr(R.string.bosssignatures_four_attacks_in_a_row_keep_the_shiel)),
    /** Three shots that weave left and right. */
    ZIGZAG(tr(R.string.bosssignatures_three_twisting_attacks)),
    /** Two shots curving in from both sides. */
    PINCER(tr(R.string.bosssignatures_two_attacks_from_the_sides)),
    /** Five small shots that spiral in, one after the other. */
    SPIRAL(tr(R.string.bosssignatures_five_attacks_in_a_spiral)),
    /** One very fast shot. */
    SNIPE(tr(R.string.bosssignatures_a_very_fast_attack_react_quickly)),
    /** One slow, huge shot. */
    HEAVY(tr(R.string.bosssignatures_a_slow_extra_strong_attack_raise_a_s)),
    /** Two shots: the second comes when the shield is down. */
    DELAYED(tr(R.string.bosssignatures_two_attacks_the_second_one_is_late)),
    /** Three shots falling from three places. */
    RAIN(tr(R.string.bosssignatures_rain_from_three_directions)),
    /** Two crossing shots, then one in the middle. */
    CROSS(tr(R.string.bosssignatures_two_crossing_and_one_in_the_middle)),
    /** Five small shots in a long wave. */
    WAVE(tr(R.string.bosssignatures_a_wave_of_five_small_attacks)),
    /** Four shots that circle wide before they strike. */
    ORBIT(tr(R.string.bosssignatures_four_attacks_circling_the_arena)),
}

/** One named signature attack of a boss. */
class Signature(
    val name: String,
    val pattern: SigPattern,
    val shot: ShotKind,
    /** The spell the shots are made of (Ice slows: only the Ice Witch uses it). */
    val spell: Spell = Spell.FIREBALL,
)

object BossSignatures {
    private fun s(name: String, p: SigPattern, k: ShotKind, spell: Spell = Spell.FIREBALL) = Signature(name, p, k, spell)

    /** The campaign bosses' signature attacks: two each, three for a chapter's final boss. */
    val all: Map<Boss, List<Signature>> = mapOf(
        // Chapter 1.
        Boss.FIRE_APPRENTICE to listOf(s(tr(R.string.bosssignatures_scattering_embers), SigPattern.FAN, ShotKind.NORMAL), s(tr(R.string.bosssignatures_spark_chain), SigPattern.CHAIN, ShotKind.NORMAL)),
        Boss.ICE_WITCH to listOf(s(tr(R.string.bosssignatures_frost_fan), SigPattern.FAN, ShotKind.FROST_ORB, Spell.ICE), s(tr(R.string.bosssignatures_storm_shards), SigPattern.ZIGZAG, ShotKind.FROST_ORB, Spell.ICE)),
        Boss.LIGHTNING_LORD to listOf(s(tr(R.string.bosssignatures_lightning_shower), SigPattern.RAIN, ShotKind.JOLT), s(tr(R.string.bosssignatures_thunder_strike), SigPattern.SNIPE, ShotKind.JOLT)),
        Boss.MIRROR_SPIRIT to listOf(s(tr(R.string.bosssignatures_double_reflection), SigPattern.PINCER, ShotKind.NORMAL), s(tr(R.string.bosssignatures_cross_of_mirrors), SigPattern.CROSS, ShotKind.NORMAL)),
        Boss.NECROMANCER to listOf(s(tr(R.string.bosssignatures_dance_of_skulls), SigPattern.ORBIT, ShotKind.SKULL), s(tr(R.string.bosssignatures_bone_harvest), SigPattern.WAVE, ShotKind.SKULL)),
        Boss.DRAGON to listOf(
            s(tr(R.string.bosssignatures_ember_shower), SigPattern.RAIN, ShotKind.LAVA), s(tr(R.string.bosssignatures_tail_of_fire), SigPattern.ORBIT, ShotKind.LAVA),
            s(tr(R.string.bosssignatures_dragon_s_sunball), SigPattern.HEAVY, ShotKind.LAVA),
        ),
        // Chapter 2.
        Boss.SHADOW_THIEF to listOf(s(tr(R.string.bosssignatures_daggers_from_the_shadows), SigPattern.FAN, ShotKind.DAGGER), s(tr(R.string.bosssignatures_knife_in_the_back), SigPattern.DELAYED, ShotKind.DAGGER)),
        Boss.PUPPETEER to listOf(s(tr(R.string.bosssignatures_puppet_dance), SigPattern.ZIGZAG, ShotKind.SHADOW), s(tr(R.string.bosssignatures_crossing_strings), SigPattern.CROSS, ShotKind.SHADOW)),
        Boss.ILLUSIONIST to listOf(s(tr(R.string.bosssignatures_spinning_illusion), SigPattern.SPIRAL, ShotKind.SHADOW), s(tr(R.string.bosssignatures_broken_mirrors), SigPattern.PINCER, ShotKind.SHADOW)),
        Boss.VAMPIRE to listOf(s(tr(R.string.bosssignatures_blood_flock), SigPattern.WAVE, ShotKind.BAT), s(tr(R.string.bosssignatures_midnight_bite), SigPattern.SNIPE, ShotKind.BAT)),
        Boss.BAT_KING to listOf(s(tr(R.string.bosssignatures_bat_cloud), SigPattern.CHAIN, ShotKind.BAT), s(tr(R.string.bosssignatures_dive_from_the_ceiling), SigPattern.RAIN, ShotKind.BAT)),
        Boss.SHADOW_LORD to listOf(
            s(tr(R.string.bosssignatures_crown_of_darkness), SigPattern.ORBIT, ShotKind.SHADOW), s(tr(R.string.bosssignatures_shadow_wave), SigPattern.WAVE, ShotKind.SHADOW),
            s(tr(R.string.bosssignatures_night_sword), SigPattern.HEAVY, ShotKind.SHADOW),
        ),
        // Chapter 3.
        Boss.SNOW_GIANT to listOf(s(tr(R.string.bosssignatures_rockslide), SigPattern.RAIN, ShotKind.BOULDER), s(tr(R.string.bosssignatures_giant_snowball), SigPattern.HEAVY, ShotKind.AVALANCHE)),
        Boss.STORM_SPIRIT to listOf(s(tr(R.string.combo_blizzard), SigPattern.ZIGZAG, ShotKind.AVALANCHE), s(tr(R.string.bosssignatures_frozen_gust), SigPattern.WAVE, ShotKind.AVALANCHE)),
        Boss.FROST_WOLF to listOf(s(tr(R.string.bosssignatures_wolf_pack), SigPattern.CHAIN, ShotKind.FANG), s(tr(R.string.bosssignatures_hunting_leap), SigPattern.SNIPE, ShotKind.FANG)),
        Boss.ICE_QUEEN to listOf(s(tr(R.string.bosssignatures_snowflake_dance), SigPattern.ORBIT, ShotKind.FROST_ORB), s(tr(R.string.bosssignatures_frost_cross), SigPattern.CROSS, ShotKind.FROST_ORB)),
        Boss.ICE_GOLEM to listOf(s(tr(R.string.bosssignatures_glacier_fist), SigPattern.HEAVY, ShotKind.BOULDER), s(tr(R.string.bosssignatures_ice_quake), SigPattern.FAN, ShotKind.BOULDER)),
        Boss.FROZEN_KRAKEN to listOf(
            s(tr(R.string.bosssignatures_circling_arms), SigPattern.PINCER, ShotKind.TENTACLE), s(tr(R.string.bosssignatures_lashing_arms), SigPattern.CHAIN, ShotKind.TENTACLE),
            s(tr(R.string.bosssignatures_frozen_whirlpool), SigPattern.SPIRAL, ShotKind.TENTACLE),
        ),
        // Chapter 4.
        Boss.SAND_GUARDIAN to listOf(s(tr(R.string.spell_sandstorm), SigPattern.WAVE, ShotKind.SAND), s(tr(R.string.bosssignatures_quicksand), SigPattern.DELAYED, ShotKind.SAND)),
        Boss.MIRROR_DEMON to listOf(s(tr(R.string.bosssignatures_mirror_rays), SigPattern.ZIGZAG, ShotKind.SUNBEAM), s(tr(R.string.bosssignatures_cross_of_reflections), SigPattern.CROSS, ShotKind.SUNBEAM)),
        Boss.TIME_WIZARD to listOf(s(tr(R.string.bosssignatures_a_moment_that_returns), SigPattern.DELAYED, ShotKind.TIME_ECHO), s(tr(R.string.bosssignatures_clock_hands), SigPattern.SPIRAL, ShotKind.TIME_ECHO)),
        Boss.MUMMY to listOf(s(tr(R.string.bosssignatures_flying_bandages), SigPattern.ZIGZAG, ShotKind.SAND), s(tr(R.string.bosssignatures_curse_of_the_tomb), SigPattern.HEAVY, ShotKind.SAND)),
        Boss.GIANT_SCORPION to listOf(s(tr(R.string.bosssignatures_double_sting), SigPattern.PINCER, ShotKind.STINGER), s(tr(R.string.bosssignatures_sting_shower), SigPattern.RAIN, ShotKind.STINGER)),
        Boss.PHARAOH to listOf(
            s(tr(R.string.bosssignatures_sunbeam), SigPattern.SNIPE, ShotKind.SUNBEAM), s(tr(R.string.bosssignatures_sun_wheel), SigPattern.ORBIT, ShotKind.SUNBEAM),
            s(tr(R.string.bosssignatures_golden_rain), SigPattern.RAIN, ShotKind.SUNBEAM),
        ),
        // Chapter 5.
        Boss.LAVA_DEMON to listOf(s(tr(R.string.bosssignatures_magma_burst), SigPattern.FAN, ShotKind.LAVA), s(tr(R.string.bosssignatures_lava_river), SigPattern.WAVE, ShotKind.LAVA)),
        Boss.TWINS to listOf(s(tr(R.string.bosssignatures_fire_and_frost), SigPattern.PINCER, ShotKind.TWIN), s(tr(R.string.bosssignatures_twins_dance), SigPattern.ZIGZAG, ShotKind.TWIN)),
        Boss.SPELL_MIMIC to listOf(s(tr(R.string.bosssignatures_delayed_mimicry), SigPattern.DELAYED, ShotKind.NORMAL), s(tr(R.string.bosssignatures_swirling_echo), SigPattern.SPIRAL, ShotKind.NORMAL)),
        Boss.BLIND_PROPHET to listOf(s(tr(R.string.bosssignatures_prophetic_gaze), SigPattern.SNIPE, ShotKind.EYE), s(tr(R.string.bosssignatures_eyes_everywhere), SigPattern.RAIN, ShotKind.EYE)),
        Boss.DEATH_KNIGHT to listOf(s(tr(R.string.bosssignatures_reaping_scythe), SigPattern.CROSS, ShotKind.SCYTHE), s(tr(R.string.bosssignatures_death_cut), SigPattern.HEAVY, ShotKind.SCYTHE)),
        Boss.CHAOS_GOD to listOf(
            s(tr(R.string.bosssignatures_chaos_storm), SigPattern.SPIRAL, ShotKind.CHAOS), s(tr(R.string.bosssignatures_splitting_chaos), SigPattern.FAN, ShotKind.CHAOS),
            s(tr(R.string.bosssignatures_world_collapse), SigPattern.RAIN, ShotKind.CHAOS),
        ),
        // Chapter 6.
        Boss.DRYAD to listOf(s(tr(R.string.bosssignatures_thorn_bloom), SigPattern.FAN, ShotKind.THORN), s(tr(R.string.bosssignatures_twisting_thorns), SigPattern.ZIGZAG, ShotKind.THORN)),
        Boss.GHOST_HUNTER to listOf(s(tr(R.string.bosssignatures_arrow_barrage), SigPattern.CHAIN, ShotKind.ARROW), s(tr(R.string.bosssignatures_the_arrow_that_never_misses), SigPattern.SNIPE, ShotKind.ARROW)),
        Boss.SPIDER_QUEEN to listOf(s(tr(R.string.bosssignatures_giant_web), SigPattern.HEAVY, ShotKind.WEB), s(tr(R.string.bosssignatures_crossing_webs), SigPattern.CROSS, ShotKind.WEB)),
        Boss.SHAMAN to listOf(s(tr(R.string.bosssignatures_ancestor_spirits), SigPattern.ORBIT, ShotKind.SPIRIT), s(tr(R.string.bosssignatures_ancestors_song), SigPattern.WAVE, ShotKind.SPIRIT)),
        Boss.ANCIENT_TREANT to listOf(s(tr(R.string.megaspecs_leaf_storm), SigPattern.SPIRAL, ShotKind.LEAF), s(tr(R.string.bosssignatures_root_seeds), SigPattern.DELAYED, ShotKind.SEED)),
        Boss.FOREST_SPIRIT to listOf(
            s(tr(R.string.bosssignatures_leaf_dance), SigPattern.WAVE, ShotKind.LEAF), s(tr(R.string.bosssignatures_seed_rain), SigPattern.RAIN, ShotKind.SEED),
            s(tr(R.string.bosssignatures_trap_flower), SigPattern.PINCER, ShotKind.SEED),
        ),
        // Chapter 7.
        Boss.SIREN to listOf(s(tr(R.string.bosssignatures_bewitching_song), SigPattern.WAVE, ShotKind.NOTE), s(tr(R.string.bosssignatures_crossing_notes), SigPattern.CROSS, ShotKind.NOTE)),
        Boss.GHOST_PIRATE to listOf(s(tr(R.string.bosssignatures_cannon_barrage), SigPattern.CHAIN, ShotKind.CANNON), s(tr(R.string.bosssignatures_ghost_shell), SigPattern.HEAVY, ShotKind.CANNON)),
        Boss.ELECTRIC_JELLYFISH to listOf(s(tr(R.string.bosssignatures_twisting_current), SigPattern.ZIGZAG, ShotKind.JOLT), s(tr(R.string.bosssignatures_current_net), SigPattern.FAN, ShotKind.JOLT)),
        Boss.CRAB_KING to listOf(s(tr(R.string.bosssignatures_pincers), SigPattern.PINCER, ShotKind.CLAW), s(tr(R.string.bosssignatures_pincer_strike), SigPattern.SNIPE, ShotKind.CLAW)),
        Boss.MAELSTROM to listOf(s(tr(R.string.bosssignatures_the_whirlpool), SigPattern.SPIRAL, ShotKind.TIDE), s(tr(R.string.bosssignatures_breaking_wave), SigPattern.WAVE, ShotKind.TIDE)),
        Boss.LEVIATHAN to listOf(
            s(tr(R.string.bosssignatures_leviathan_s_wave), SigPattern.HEAVY, ShotKind.TIDE), s(tr(R.string.bosssignatures_water_spout), SigPattern.FAN, ShotKind.TIDE),
            s(tr(R.string.bosssignatures_spray_shower), SigPattern.RAIN, ShotKind.TIDE),
        ),
        // Chapter 8.
        Boss.ARCANE_ENGINEER to listOf(s(tr(R.string.bosssignatures_gears), SigPattern.ORBIT, ShotKind.GEAR), s(tr(R.string.bosssignatures_assembly_line), SigPattern.CHAIN, ShotKind.GEAR)),
        Boss.RUNE_GOLEM to listOf(s(tr(R.string.bosssignatures_carved_runes), SigPattern.CROSS, ShotKind.RUNE), s(tr(R.string.bosssignatures_heavy_rune), SigPattern.HEAVY, ShotKind.RUNE)),
        Boss.GRIFFIN to listOf(s(tr(R.string.bosssignatures_feather_storm), SigPattern.FAN, ShotKind.FEATHER), s(tr(R.string.bosssignatures_talon_dive), SigPattern.SNIPE, ShotKind.FEATHER)),
        Boss.ALCHEMIST to listOf(s(tr(R.string.bosssignatures_exploding_potions), SigPattern.RAIN, ShotKind.POTION), s(tr(R.string.bosssignatures_chain_reaction), SigPattern.DELAYED, ShotKind.POTION)),
        Boss.GATEKEEPER to listOf(s(tr(R.string.bosssignatures_flying_keys), SigPattern.ZIGZAG, ShotKind.KEY), s(tr(R.string.bosssignatures_the_gate_closes), SigPattern.PINCER, ShotKind.KEY)),
        Boss.SKY_KING to listOf(
            s(tr(R.string.bosssignatures_skyfall), SigPattern.RAIN, ShotKind.DEBRIS), s(tr(R.string.bosssignatures_crown_shards), SigPattern.SPIRAL, ShotKind.DEBRIS),
            s(tr(R.string.bosssignatures_the_falling_king), SigPattern.HEAVY, ShotKind.DEBRIS),
        ),
        // Chapter 9.
        Boss.COSMIC_DEVOURER to listOf(s(tr(R.string.bosssignatures_swallow), SigPattern.HEAVY, ShotKind.VOID), s(tr(R.string.bosssignatures_galactic_hunger), SigPattern.WAVE, ShotKind.VOID)),
        Boss.VOID_ORACLE to listOf(s(tr(R.string.bosssignatures_void_vision), SigPattern.DELAYED, ShotKind.VOID), s(tr(R.string.bosssignatures_eye_of_the_void), SigPattern.SNIPE, ShotKind.VOID)),
        Boss.DARK_DOPPELGANGER to listOf(s(tr(R.string.bosssignatures_dark_reflection), SigPattern.CROSS, ShotKind.STAR), s(tr(R.string.bosssignatures_mirror_attack), SigPattern.CHAIN, ShotKind.STAR)),
        Boss.CHRONOMANCER to listOf(s(tr(R.string.combo_time_loop), SigPattern.ORBIT, ShotKind.TIME_ECHO), s(tr(R.string.bosssignatures_exploding_clock), SigPattern.RAIN, ShotKind.TIME_ECHO)),
        Boss.NEWBORN_STAR to listOf(s(tr(R.string.combo_supernova), SigPattern.FAN, ShotKind.STAR), s(tr(R.string.bosssignatures_rays_of_genesis), SigPattern.SPIRAL, ShotKind.STAR)),
        Boss.THE_VOID to listOf(
            s(tr(R.string.bosssignatures_final_judgment), SigPattern.HEAVY, ShotKind.DOOM), s(tr(R.string.bosssignatures_void_waves), SigPattern.ZIGZAG, ShotKind.DOOM),
            s(tr(R.string.bosssignatures_absolute_nothing), SigPattern.ORBIT, ShotKind.DOOM),
        ),
    )

    fun of(b: Boss): List<Signature> = all[b] ?: emptyList()

    /**
     * Damage factor of a boss's signature attacks (1 = the attack they replace). A final boss
     * has three and they come between its big specials, so they hit softer; the Kraken's
     * tentacle slams are often cancelled by the spells aimed at its tentacles, its curving
     * signature shots are not.
     */
    fun damageK(b: Boss): Float = when {
        b == Boss.FROZEN_KRAKEN -> 0.6f
        b == Boss.SKY_KING -> 1.1f
        // The first boss of chapter 3: its boulders hit hard enough to make it harder than the next chapter's start.
        b == Boss.SNOW_GIANT -> 0.7f
        // The first boss of chapter 5, the same way (eruptions).
        b == Boss.LAVA_DEMON -> 0.6f
        b.isFinal -> 0.85f
        else -> 1f
    }
}
