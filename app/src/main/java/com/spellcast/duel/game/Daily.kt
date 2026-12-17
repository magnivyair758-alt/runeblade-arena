package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlin.random.Random

// ----------------------------------------------------------------------
// Daily challenge
// ----------------------------------------------------------------------

/** Where a finished match came from. */
enum class MatchMode { AI, BOSS, SURVIVAL, NET }

/** A finished match, as the daily challenge sees it. */
data class MatchReport(
    val mode: MatchMode,
    val won: Boolean,
    /** The player's HP left, 0..1. */
    val hpLeft: Float = 0f,
    val seconds: Float = 0f,
    val aiDifficulty: Difficulty? = null,
    val attempts: Int = 0,
    val recognized: Int = 0,
    val attackSpells: Set<Spell> = emptySet(),
    val heals: Int = 0,
    val namedCombos: Int = 0,
    val duals: Int = 0,
    val blocks: Int = 0,
    val meteorHits: Int = 0,
    val waves: Int = 0,
    val kills: Int = 0,
    val score: Int = 0,
) {
    companion object {
        fun of(mode: MatchMode, won: Boolean, hpLeft: Float, seconds: Float, s: MatchStats, ai: Difficulty? = null) = MatchReport(
            mode, won, hpLeft, seconds, ai, s.attempts, s.recognized, s.attackSpells.toSet(), s.heals, s.namedCombos,
            s.duals, s.blocks, s.meteorHits,
        )
    }
}

/** Which screen a challenge is played on (the "go" button). */
enum class ChallengeGoal { AI, SURVIVAL, CAMPAIGN, ANY }

/**
 * The kinds of daily challenges. [cumulative] ones add up over the day; the others need it
 * in a single match. [goals] are the possible targets (one is picked from the date).
 */
enum class ChallengeKind(val minLevel: Int, val cumulative: Boolean, val xp: Int, val goal: ChallengeGoal, val goals: IntArray) {
    ONLY_LIGHTNING(3, false, 260, ChallengeGoal.AI, intArrayOf(1)),
    ONLY_FIRE(1, false, 200, ChallengeGoal.AI, intArrayOf(1)),
    ONLY_ICE(1, false, 240, ChallengeGoal.AI, intArrayOf(1)),
    NO_HEAL_HARD(1, false, 300, ChallengeGoal.AI, intArrayOf(1)),
    SURVIVE_WAVES(1, false, 250, ChallengeGoal.SURVIVAL, intArrayOf(5, 6, 8)),
    COMBOS_IN_DUEL(1, false, 250, ChallengeGoal.ANY, intArrayOf(2, 3, 4)),
    WIN_HIGH_HP(1, false, 200, ChallengeGoal.ANY, intArrayOf(1)),
    ACCURACY(1, false, 150, ChallengeGoal.ANY, intArrayOf(10, 15)),
    BLOCKS(1, true, 180, ChallengeGoal.ANY, intArrayOf(5, 8)),
    AI_WINS(1, true, 220, ChallengeGoal.AI, intArrayOf(2, 3)),
    BOSS_WIN(1, false, 220, ChallengeGoal.CAMPAIGN, intArrayOf(1)),
    METEOR_HITS(10, true, 260, ChallengeGoal.ANY, intArrayOf(2, 3)),
    DUAL_CASTS(1, true, 200, ChallengeGoal.ANY, intArrayOf(3, 5)),
    SURVIVAL_KILLS(1, true, 220, ChallengeGoal.SURVIVAL, intArrayOf(15, 25)),
    FAST_WIN(1, false, 260, ChallengeGoal.AI, intArrayOf(1)),
    SURVIVAL_SCORE(1, false, 260, ChallengeGoal.SURVIVAL, intArrayOf(2000, 3000));

    /** The spell this challenge can't be done without (it must be in the loadout). */
    val needs: Spell? get() = when (this) {
        ONLY_LIGHTNING -> Spell.LIGHTNING
        ONLY_FIRE -> Spell.FIREBALL
        ONLY_ICE -> Spell.ICE
        METEOR_HITS -> Spell.METEOR
        else -> null
    }
}

/** Today's challenge: what to do ([goal] times), its reward and whether it also unlocks a cosmetic. */
data class DailyChallenge(val day: Long, val kind: ChallengeKind, val goal: Int, val cosmetic: Boolean) {
    val xp: Int get() = kind.xp

    /** The challenge in Hebrew. */
    val text: String get() = when (kind) {
        ChallengeKind.ONLY_LIGHTNING -> tr(R.string.daily_beat_the_computer_attacking_only_wit)
        ChallengeKind.ONLY_FIRE -> tr(R.string.daily_beat_the_computer_attacking_only_wit_2)
        ChallengeKind.ONLY_ICE -> tr(R.string.daily_beat_the_computer_attacking_only_wit_3)
        ChallengeKind.NO_HEAL_HARD -> tr(R.string.daily_beat_the_computer_on_hard_without_ca)
        ChallengeKind.SURVIVE_WAVES -> tr(R.string.daily_survive_x_waves_in_survival, n(goal))
        ChallengeKind.COMBOS_IN_DUEL -> tr(R.string.daily_perform_x_named_combos_in_one_fight, n(goal))
        ChallengeKind.WIN_HIGH_HP -> tr(R.string.daily_win_a_fight_with_more_than_x_hp_left, n(50))
        ChallengeKind.ACCURACY -> tr(R.string.daily_cast_x_spells_in_one_fight_with_over, n(goal), n(90))
        ChallengeKind.BLOCKS -> tr(R.string.daily_block_x_spells_with_the_shield, n(goal))
        ChallengeKind.AI_WINS -> tr(R.string.daily_beat_the_computer_x_times, n(goal))
        ChallengeKind.BOSS_WIN -> tr(R.string.daily_beat_a_boss_in_the_wizard_s_journey)
        ChallengeKind.METEOR_HITS -> tr(R.string.daily_hit_the_opponent_with_a_meteor_x_tim, n(goal))
        ChallengeKind.DUAL_CASTS -> tr(R.string.daily_perform_x_dual_casts_with_two_hands, n(goal))
        ChallengeKind.SURVIVAL_KILLS -> tr(R.string.daily_defeat_x_enemies_in_survival, n(goal))
        ChallengeKind.FAST_WIN -> tr(R.string.daily_beat_the_computer_within_x_seconds, n(FAST_SECONDS))
        ChallengeKind.SURVIVAL_SCORE -> tr(R.string.daily_get_x_points_in_one_survival_run, n(goal))
    }

    /** Progress this [r] makes: added up for cumulative challenges, the best match otherwise. */
    fun progressOf(r: MatchReport): Int {
        val duel = r.mode != MatchMode.SURVIVAL
        val onlyWith = { s: Spell -> r.mode == MatchMode.AI && r.won && r.attackSpells == setOf(s) }
        val p = when (kind) {
            ChallengeKind.ONLY_LIGHTNING -> if (onlyWith(Spell.LIGHTNING)) 1 else 0
            ChallengeKind.ONLY_FIRE -> if (onlyWith(Spell.FIREBALL)) 1 else 0
            ChallengeKind.ONLY_ICE -> if (onlyWith(Spell.ICE)) 1 else 0
            ChallengeKind.NO_HEAL_HARD -> if (r.mode == MatchMode.AI && r.won && r.aiDifficulty == Difficulty.HARD && r.heals == 0) 1 else 0
            ChallengeKind.SURVIVE_WAVES -> if (r.mode == MatchMode.SURVIVAL) r.waves else 0
            ChallengeKind.COMBOS_IN_DUEL -> r.namedCombos
            ChallengeKind.WIN_HIGH_HP -> if (duel && r.won && r.hpLeft > 0.5f) 1 else 0
            ChallengeKind.ACCURACY -> if (r.attempts > 0 && r.recognized.toFloat() / r.attempts > 0.9f) r.recognized else 0
            ChallengeKind.BLOCKS -> r.blocks
            ChallengeKind.AI_WINS -> if (r.mode == MatchMode.AI && r.won) 1 else 0
            ChallengeKind.BOSS_WIN -> if (r.mode == MatchMode.BOSS && r.won) 1 else 0
            ChallengeKind.METEOR_HITS -> r.meteorHits
            ChallengeKind.DUAL_CASTS -> r.duals
            ChallengeKind.SURVIVAL_KILLS -> if (r.mode == MatchMode.SURVIVAL) r.kills else 0
            ChallengeKind.FAST_WIN -> if (r.mode == MatchMode.AI && r.won && r.seconds <= FAST_SECONDS) 1 else 0
            ChallengeKind.SURVIVAL_SCORE -> if (r.mode == MatchMode.SURVIVAL) r.score else 0
        }
        return p.coerceAtLeast(0)
    }

    /** The new progress after [r], given the progress so far. */
    fun advance(old: Int, r: MatchReport): Int {
        val p = progressOf(r)
        return (if (kind.cumulative) old + p else maxOf(old, p)).coerceAtMost(goal)
    }

    companion object {
        const val FAST_SECONDS = 60

        private fun n(x: Int) = "⁦$x⁩"

        /**
         * The challenge of [day] (local epoch day). The date seeds the choice, so it is the same
         * all day; [level] only rules out challenges that need a spell the player doesn't have.
         */
        fun forDay(day: Long, level: Int): DailyChallenge {
            val rnd = Random(day * 7919L + 104_729L)
            val all = ChallengeKind.entries
            var kind = all[rnd.nextInt(all.size)]
            if (kind.minLevel > level) kind = ChallengeKind.ONLY_FIRE.takeIf { kind == ChallengeKind.ONLY_LIGHTNING } ?: ChallengeKind.DUAL_CASTS
            val goal = kind.goals[rnd.nextInt(kind.goals.size)]
            val cosmetic = rnd.nextFloat() < COSMETIC_CHANCE
            return DailyChallenge(day, kind, goal, cosmetic)
        }

        const val COSMETIC_CHANCE = 0.3f

        /** Streak milestones: days in a row -> bonus XP (each also unlocks a cosmetic). */
        val MILESTONES = linkedMapOf(3 to 300, 7 to 700, 30 to 3000)

        /** The streak after finishing [today]'s challenge, given the last day one was finished. */
        fun nextStreak(lastDone: Long, streak: Int, today: Long): Int = when (lastDone) {
            today -> maxOf(1, streak)
            today - 1 -> streak + 1
            else -> 1
        }

        /**
         * The reward for finishing [c] with [streak] days in a row: XP (challenge + milestone) and the
         * colors unlocked, in [order], skipping those already [owned] (+100 XP when none are left).
         */
        fun reward(c: DailyChallenge, streak: Int, owned: Set<String>, order: List<String>): Pair<Int, List<String>> {
            val milestone = MILESTONES[streak]
            var xp = c.xp + (milestone ?: 0)
            val have = owned.toMutableSet()
            val gained = ArrayList<String>()
            repeat((if (c.cosmetic) 1 else 0) + (if (milestone != null) 1 else 0)) {
                val next = order.firstOrNull { it !in have }
                if (next != null) { have.add(next); gained.add(next) } else xp += 100
            }
            return xp to gained
        }
    }
}
