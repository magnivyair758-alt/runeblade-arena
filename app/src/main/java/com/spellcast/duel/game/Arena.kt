package com.spellcast.duel.game


import com.spellcast.duel.R
import com.spellcast.duel.tr
/** How much background detail to draw (never affects the spells themselves). */
enum class GraphicsQuality(val hebrew: String) {
    LOW(tr(R.string.arena_low)),
    MEDIUM(tr(R.string.arena_medium)),
    HIGH(tr(R.string.arena_high));

    companion object {
        fun byId(id: Int) = entries.getOrElse(id) { HIGH }
    }
}

/**
 * Where a duel takes place. Every arena is drawn procedurally (see fx/ArenaBackground), has its
 * own ambient particles, its own light that tints spell effects and its own ambient sound.
 */
enum class Arena(
    val hebrewName: String,
    val description: String,
    val unlockLevel: Int,
    val emoji: String,
    /** UI accent (card border, title glow). */
    val accent: Int,
    /** Light falling on spell effects: color = color * [tintMul] + [tintAdd] (RGB only). */
    val tintMul: Int,
    val tintAdd: Int,
) {
    TOWER(
        tr(R.string.arena_wizards_tower), tr(R.string.arena_a_starry_night_sky_floating_candles), 1, "🌙",
        0xFF9AB4FF.toInt(), 0xFFE4E8FF.toInt(), 0x00060414,
    ),
    CAVE(
        tr(R.string.arena_crystal_cave), tr(R.string.arena_glowing_crystals_that_pulse_when_a_s), 3, "💎",
        0xFF5CF0FF.toInt(), 0xFFC4F0FF.toInt(), 0x00001018,
    ),
    LIBRARY(
        tr(R.string.arena_ancient_library), tr(R.string.arena_huge_shelves_flying_books_and_pages), 6, "📚",
        0xFFFFC870.toInt(), 0xFFFFE6C0.toInt(), 0x00140800,
    ),
    VOLCANO(
        tr(R.string.combo_heart_of_the_volcano), tr(R.string.arena_glowing_lava_rising_sparks_air_shimm), 10, "🌋",
        0xFFFF6A2A.toInt(), 0xFFFFD0A8.toInt(), 0x00200400,
    ),
    SKY(
        tr(R.string.arena_sky_temple), tr(R.string.arena_above_the_clouds_drifting_clouds_sun), 15, "☁",
        0xFFFFE8A0.toInt(), 0xFFFFFAEC.toInt(), 0x00100E08,
    );

    val id: Int get() = ordinal
    fun unlocked(level: Int) = level >= unlockLevel

    companion object {
        /** Survival moves to the next arena every this many waves. */
        const val WAVES_PER_ARENA = 5

        fun byId(id: Int): Arena = entries.getOrElse(id) { TOWER }

        /** The arena where a campaign chapter's bosses are fought. */
        fun forChapter(c: Chapter): Arena = when (c) {
            Chapter.ELEMENTS -> TOWER
            Chapter.SHADOWS -> LIBRARY
            Chapter.FROZEN -> CAVE
            Chapter.TIME -> SKY
            Chapter.CHAOS -> VOLCANO
            Chapter.FOREST -> CAVE
            Chapter.DEPTHS -> CAVE
            Chapter.SKY_CITY -> SKY
            Chapter.STARS -> SKY
        }

        fun forBoss(b: Boss): Arena = forChapter(b.chapter)

        /** Survival tours every arena, five waves each. */
        fun forWave(wave: Int): Arena = entries[((wave - 1).coerceAtLeast(0) / WAVES_PER_ARENA) % entries.size]

        /** The saved choice if it's unlocked, otherwise the best unlocked arena below it. */
        fun usable(id: Int, level: Int): Arena {
            val a = byId(id)
            return if (a.unlocked(level)) a else entries.last { it.unlocked(level) }
        }
    }
}
