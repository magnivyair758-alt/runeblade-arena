package com.spellcast.duel.game

import kotlin.math.max
import kotlin.math.min

/**
 * "מטבעות זהב": a second currency, earned only by winning hard things and spent only on
 * exclusive cosmetics (they never buy power). Bosses pay by how hard they are; the first
 * victory pays the most and repeats much less, so coins cannot be farmed on an easy boss.
 */
object Coins {
    /** What a boss is worth: later chapters more, a chapter's final more still, mega bosses far more. */
    fun bossBase(b: Boss): Int = when {
        b.isMega -> 60 + b.chapter.ordinal * 8
        else -> 8 + b.chapter.ordinal * 4 + (if (b.isFinal) 12 else 0)
    }

    /** Repeat victories pay a quarter (at least 2). */
    fun repeat(base: Int): Int = max(2, base / 4)

    /**
     * Coins for a won boss fight. [firstKill] is the first victory in this mode, [newThreeStars]
     * the first time three stars were reached. Easy mode pays half, Hard Mode half again more.
     */
    fun forBoss(b: Boss, firstKill: Boolean, stars: Int, newThreeStars: Boolean, difficulty: BossDifficulty): Int {
        val base = bossBase(b)
        var c = if (firstKill) base * 3 else repeat(base)
        if (newThreeStars) c += base else if (stars >= 3) c += base / 5
        c = when (difficulty) {
            BossDifficulty.EASY -> c / 2
            BossDifficulty.HARD -> c * 3 / 2
            else -> c
        }
        return max(1, c)
    }

    /** A Boss Rush run: a few coins per boss beaten, mega bosses much more, and a bonus for finishing. */
    fun forRush(defeated: Int, full: Boolean, short: Boolean, mega: Boolean): Int = when {
        mega -> defeated * 25 + (if (full) 150 else 0)
        short -> defeated * 4 + (if (full) 25 else 0)
        else -> defeated * 3 + (if (full) 80 else 0)
    }

    /** A Survival run: per wave survived, with a bonus every ten waves. */
    fun forSurvival(wavesSurvived: Int, kills: Int): Int =
        wavesSurvived * 3 + kills / 6 + (wavesSurvived / 10) * 20

    /** Completing the daily challenge; a longer streak pays a little more (up to a month). */
    fun forDaily(streak: Int): Int = 25 + min(streak, 30) * 2

    /**
     * Coins for progress made before coins existed (given once, save version 5): what each beaten
     * boss would have paid for its first victory, plus the three-star bonus.
     */
    fun backfill(stars: Map<Boss, Int>, campaignProgress: Int): Int {
        var total = 0
        for (b in Boss.entries) {
            val s = stars[b] ?: if (!b.isMega && b.ordinal < campaignProgress) 1 else 0
            if (s <= 0) continue
            total += bossBase(b) * 3 + (if (s >= 3) bossBase(b) else 0)
        }
        return total
    }
}
