package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr

/** How often an upgrade turns up between waves, and how it stacks. */
enum class UpgradeTier(val weight: Float) {
    COMMON(10f), RARE(4f), LEGENDARY(1.2f),
    /** Never runs out: offered whenever the pool can't fill three choices (and now and then anyway). */
    BONUS(0f),
}

/** What an upgrade does; [Upgrade] pairs it with a spell or element where it needs one. */
enum class Perk(val icon: String, val tier: UpgradeTier, val maxStacks: Int, val base: Float) {
    // The nine first upgrades (kept first).
    FIRE("🔥", UpgradeTier.COMMON, 5, 0.15f),
    ICE("❄", UpgradeTier.COMMON, 5, 0.15f),
    LIGHTNING("⚡", UpgradeTier.COMMON, 5, 0.15f),
    MANA("✦", UpgradeTier.COMMON, 4, 0.15f),
    SHIELD("🛡", UpgradeTier.COMMON, 3, 0.3f),
    WAVE_HEAL("💚", UpgradeTier.COMMON, 3, 12f),
    VITALITY("❤", UpgradeTier.COMMON, 3, 15f),
    VAMPIRE("🦇", UpgradeTier.COMMON, 3, 3f),
    COMBO("✨", UpgradeTier.COMMON, 3, 0.25f),

    // Damage.
    SPELL("💥", UpgradeTier.COMMON, 5, 0.15f),
    ELEMENT("🔮", UpgradeTier.COMMON, 5, 0.10f),
    ALL_DAMAGE("✴", UpgradeTier.COMMON, 8, 0.06f),
    DUAL("👐", UpgradeTier.COMMON, 4, 0.2f),
    CRIT("🎯", UpgradeTier.COMMON, 6, 0.06f),
    CRIT_POWER("💢", UpgradeTier.RARE, 4, 0.25f),
    EXECUTE("🗡", UpgradeTier.COMMON, 4, 0.3f),
    FIRST_STRIKE("⚔", UpgradeTier.COMMON, 4, 0.35f),
    STREAK("🔗", UpgradeTier.COMMON, 4, 0.04f),
    LAST_STAND("💔", UpgradeTier.COMMON, 3, 0.25f),
    SPLASH("💦", UpgradeTier.RARE, 4, 0.15f),
    GOLEM_BANE("⛏", UpgradeTier.COMMON, 3, 0.3f),
    HEALER_BANE("✚", UpgradeTier.COMMON, 3, 0.4f),
    IMP_BANE("🐞", UpgradeTier.COMMON, 3, 0.4f),
    WARLOCK_BANE("🌘", UpgradeTier.COMMON, 3, 0.3f),
    APPRENTICE_BANE("📕", UpgradeTier.COMMON, 3, 0.3f),

    // Staying alive.
    REGEN("🌱", UpgradeTier.COMMON, 5, 0.4f),
    ARMOR("⛑", UpgradeTier.COMMON, 6, 0.06f),
    FIZZLE("🌀", UpgradeTier.COMMON, 5, 0.05f),
    THORNS("🌵", UpgradeTier.COMMON, 4, 0.3f),
    COMBO_HEAL("💗", UpgradeTier.COMMON, 3, 4f),
    PERFECT_HEAL("🌟", UpgradeTier.COMMON, 3, 10f),

    // Mana and tempo.
    MAX_MANA("🔷", UpgradeTier.COMMON, 4, 15f),
    MANA_KILL("🔹", UpgradeTier.COMMON, 4, 8f),
    HASTE("⌛", UpgradeTier.COMMON, 5, 0.08f),
    KILL_HASTE("⏱", UpgradeTier.RARE, 3, 0.6f),
    THRIFT("💎", UpgradeTier.COMMON, 4, 0.08f),

    // Score.
    SCORE("⭐", UpgradeTier.COMMON, 5, 0.1f),
    GUARD("🔱", UpgradeTier.RARE, 2, 1f),
    MULT_CAP("📈", UpgradeTier.RARE, 3, 1f),
    WAVE_BONUS("🏁", UpgradeTier.COMMON, 4, 0.5f),

    // The horde.
    SLOW("🐌", UpgradeTier.COMMON, 5, 0.06f),
    LONG_RUNES("✍", UpgradeTier.COMMON, 4, 0.1f),
    FRAIL("🥀", UpgradeTier.COMMON, 4, 0.05f),
    OPENING("💫", UpgradeTier.COMMON, 4, 6f),

    // Legendary: once each.
    PHOENIX("🦅", UpgradeTier.LEGENDARY, 1, 0.5f),
    ARCHMAGE("🧙", UpgradeTier.LEGENDARY, 1, 0.3f),
    TIME_LORD("⏳", UpgradeTier.LEGENDARY, 1, 0.25f),
    CHAIN_STORM("🌩", UpgradeTier.LEGENDARY, 1, 0.25f),
    AEGIS("🔰", UpgradeTier.LEGENDARY, 1, 1f),
    MIDAS("👑", UpgradeTier.LEGENDARY, 1, 0.5f),
    SOUL_HARVEST("👻", UpgradeTier.LEGENDARY, 1, 0.005f),
    STARFALL("🌠", UpgradeTier.LEGENDARY, 1, 25f),
    EVERLASTING("♾", UpgradeTier.LEGENDARY, 1, 2f),

    // Bonus choices that never run out.
    FULL_HEAL("💖", UpgradeTier.BONUS, 0, 0f),
    TREASURE("💰", UpgradeTier.BONUS, 0, 200f),
    POWER_SHARD("🔸", UpgradeTier.BONUS, 0, 0.03f),
}

/**
 * One survival upgrade: a [perk], for one [spell] or [element] where the perk needs one.
 * Levels stack with diminishing returns ([total]); legendary ones come once, bonus ones never run out.
 */
class Upgrade private constructor(val ordinal: Int, val perk: Perk, val spell: Spell? = null, val element: Element? = null) {
    val tier: UpgradeTier get() = perk.tier
    val icon: String get() = if (element != null) ELEMENT_ICONS[element.ordinal] else perk.icon
    /** 0 = no limit. */
    val maxStacks: Int get() = perk.maxStacks
    val unlimited: Boolean get() = perk.maxStacks == 0

    val hebrewName: String get() = when {
        spell != null && perk == Perk.SPELL -> tr(R.string.srvup_spell_name, spell.hebrewName)
        element != null -> tr(R.string.srvup_element_name, element.hebrewName)
        else -> tr(NAMES.getValue(perk).first)
    }
    val description: String get() = when {
        spell != null && perk == Perk.SPELL -> tr(R.string.srvup_spell_desc, spell.hebrewName)
        element != null -> tr(R.string.srvup_element_desc, element.hebrewName)
        else -> tr(NAMES.getValue(perk).second)
    }

    /** The whole effect of [stacks] levels: each level adds 15% less than the one before. */
    fun total(stacks: Int): Float {
        if (stacks <= 0) return 0f
        if (perk == Perk.POWER_SHARD) return perk.base * (1f - Math.pow(SHARD_DECAY.toDouble(), stacks.toDouble()).toFloat()) / (1f - SHARD_DECAY)
        return perk.base * (1f - Math.pow(DECAY.toDouble(), stacks.toDouble()).toFloat()) / (1f - DECAY)
    }

    /** What the next level (after [stacks]) adds. */
    fun step(stacks: Int): Float = total(stacks + 1) - total(stacks)

    override fun toString() = when {
        spell != null -> "${perk.name}:${spell.name}"
        element != null -> "${perk.name}:${element.name}"
        else -> perk.name
    }

    companion object {
        const val DECAY = 0.85f
        const val SHARD_DECAY = 0.97f

        private val ELEMENT_ICONS = listOf("🔥", "❄", "⚡", "🪨", "💧", "🌪", "🌿", "🌑", "☀", "🔮", "⏳")

        /** Spells with their own damage upgrade (Fireball, Ice and Lightning have the first three). */
        private val spellPerks: List<Spell> = Spell.entries.filter {
            it.damage > 0f && it != Spell.FIREBALL && it != Spell.ICE && it != Spell.LIGHTNING
        }

        val entries: List<Upgrade> = buildList {
            var i = 0
            for (p in Perk.entries) when (p) {
                Perk.SPELL -> for (s in spellPerks) add(Upgrade(i++, p, spell = s))
                Perk.ELEMENT -> for (e in Element.entries) add(Upgrade(i++, p, element = e))
                Perk.FIRE -> add(Upgrade(i++, p, spell = Spell.FIREBALL))
                Perk.ICE -> add(Upgrade(i++, p, spell = Spell.ICE))
                Perk.LIGHTNING -> add(Upgrade(i++, p, spell = Spell.LIGHTNING))
                else -> add(Upgrade(i++, p))
            }
        }

        private val byPerk = entries.filter { it.spell == null && it.element == null || it.perk in setOf(Perk.FIRE, Perk.ICE, Perk.LIGHTNING) }.associateBy { it.perk }
        fun of(p: Perk): Upgrade = byPerk.getValue(p)
        /** The damage upgrade of [s], if it has one. */
        fun forSpell(s: Spell): Upgrade? = entries.firstOrNull { it.spell == s }
        fun forElement(e: Element): Upgrade = entries.first { it.perk == Perk.ELEMENT && it.element == e }

        val FIRE get() = of(Perk.FIRE)
        val ICE get() = of(Perk.ICE)
        val LIGHTNING get() = of(Perk.LIGHTNING)
        val MANA get() = of(Perk.MANA)
        val SHIELD get() = of(Perk.SHIELD)
        val WAVE_HEAL get() = of(Perk.WAVE_HEAL)
        val VITALITY get() = of(Perk.VITALITY)
        val VAMPIRE get() = of(Perk.VAMPIRE)
        val COMBO get() = of(Perk.COMBO)

        private val NAMES: Map<Perk, Pair<Int, Int>> = mapOf(
            Perk.FIRE to (R.string.survival_blazing_flame to R.string.survival_15_fireball_damage),
            Perk.ICE to (R.string.survival_sharp_ice to R.string.survival_15_ice_shard_damage),
            Perk.LIGHTNING to (R.string.survival_empowered_lightning to R.string.survival_15_lightning_damage),
            Perk.MANA to (R.string.survival_mana_flow to R.string.survival_mana_refills_15_faster),
            Perk.SHIELD to (R.string.survival_sturdy_shield to R.string.survival_the_shield_lasts_30_longer),
            Perk.WAVE_HEAL to (R.string.survival_second_wind to R.string.survival_heal_12_hp_at_the_start_of_every_wav),
            Perk.VITALITY to (R.string.survival_vitality to R.string.survival_15_max_hp_and_heals),
            Perk.VAMPIRE to (R.string.survival_life_steal to R.string.survival_every_kill_heals_3_hp),
            Perk.COMBO to (R.string.survival_combo_master to R.string.survival_25_combo_and_dual_cast_damage),
            Perk.ALL_DAMAGE to (R.string.srvup_all_damage to R.string.srvup_all_damage_d),
            Perk.DUAL to (R.string.srvup_dual to R.string.srvup_dual_d),
            Perk.CRIT to (R.string.srvup_crit to R.string.srvup_crit_d),
            Perk.CRIT_POWER to (R.string.srvup_crit_power to R.string.srvup_crit_power_d),
            Perk.EXECUTE to (R.string.srvup_execute to R.string.srvup_execute_d),
            Perk.FIRST_STRIKE to (R.string.srvup_first_strike to R.string.srvup_first_strike_d),
            Perk.STREAK to (R.string.srvup_streak to R.string.srvup_streak_d),
            Perk.LAST_STAND to (R.string.srvup_last_stand to R.string.srvup_last_stand_d),
            Perk.SPLASH to (R.string.srvup_splash to R.string.srvup_splash_d),
            Perk.GOLEM_BANE to (R.string.srvup_golem_bane to R.string.srvup_golem_bane_d),
            Perk.HEALER_BANE to (R.string.srvup_healer_bane to R.string.srvup_healer_bane_d),
            Perk.IMP_BANE to (R.string.srvup_imp_bane to R.string.srvup_imp_bane_d),
            Perk.WARLOCK_BANE to (R.string.srvup_warlock_bane to R.string.srvup_warlock_bane_d),
            Perk.APPRENTICE_BANE to (R.string.srvup_apprentice_bane to R.string.srvup_apprentice_bane_d),
            Perk.REGEN to (R.string.srvup_regen to R.string.srvup_regen_d),
            Perk.ARMOR to (R.string.srvup_armor to R.string.srvup_armor_d),
            Perk.FIZZLE to (R.string.srvup_fizzle to R.string.srvup_fizzle_d),
            Perk.THORNS to (R.string.srvup_thorns to R.string.srvup_thorns_d),
            Perk.COMBO_HEAL to (R.string.srvup_combo_heal to R.string.srvup_combo_heal_d),
            Perk.PERFECT_HEAL to (R.string.srvup_perfect_heal to R.string.srvup_perfect_heal_d),
            Perk.MAX_MANA to (R.string.srvup_max_mana to R.string.srvup_max_mana_d),
            Perk.MANA_KILL to (R.string.srvup_mana_kill to R.string.srvup_mana_kill_d),
            Perk.HASTE to (R.string.srvup_haste to R.string.srvup_haste_d),
            Perk.KILL_HASTE to (R.string.srvup_kill_haste to R.string.srvup_kill_haste_d),
            Perk.THRIFT to (R.string.srvup_thrift to R.string.srvup_thrift_d),
            Perk.SCORE to (R.string.srvup_score to R.string.srvup_score_d),
            Perk.GUARD to (R.string.srvup_guard to R.string.srvup_guard_d),
            Perk.MULT_CAP to (R.string.srvup_mult_cap to R.string.srvup_mult_cap_d),
            Perk.WAVE_BONUS to (R.string.srvup_wave_bonus to R.string.srvup_wave_bonus_d),
            Perk.SLOW to (R.string.srvup_slow to R.string.srvup_slow_d),
            Perk.LONG_RUNES to (R.string.srvup_long_runes to R.string.srvup_long_runes_d),
            Perk.FRAIL to (R.string.srvup_frail to R.string.srvup_frail_d),
            Perk.OPENING to (R.string.srvup_opening to R.string.srvup_opening_d),
            Perk.PHOENIX to (R.string.srvup_phoenix to R.string.srvup_phoenix_d),
            Perk.ARCHMAGE to (R.string.srvup_archmage to R.string.srvup_archmage_d),
            Perk.TIME_LORD to (R.string.srvup_time_lord to R.string.srvup_time_lord_d),
            Perk.CHAIN_STORM to (R.string.srvup_chain_storm to R.string.srvup_chain_storm_d),
            Perk.AEGIS to (R.string.srvup_aegis to R.string.srvup_aegis_d),
            Perk.MIDAS to (R.string.srvup_midas to R.string.srvup_midas_d),
            Perk.SOUL_HARVEST to (R.string.srvup_soul_harvest to R.string.srvup_soul_harvest_d),
            Perk.STARFALL to (R.string.srvup_starfall to R.string.srvup_starfall_d),
            Perk.EVERLASTING to (R.string.srvup_everlasting to R.string.srvup_everlasting_d),
            Perk.FULL_HEAL to (R.string.srvup_full_heal to R.string.srvup_full_heal_d),
            Perk.TREASURE to (R.string.srvup_treasure to R.string.srvup_treasure_d),
            Perk.POWER_SHARD to (R.string.srvup_power_shard to R.string.srvup_power_shard_d),
        )
    }
}
