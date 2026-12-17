package com.spellcast.duel.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyTest {
    private val start = java.time.LocalDate.of(2026, 1, 1).toEpochDay()

    @Test
    fun theDateDecidesTheChallenge() {
        for (d in start until start + 40) assertEquals(DailyChallenge.forDay(d, 30), DailyChallenge.forDay(d, 30))
        val kinds = (start until start + 120).map { DailyChallenge.forDay(it, 30).kind }.toSet()
        assertTrue("many different challenges: $kinds", kinds.size >= 12)
        assertTrue(ChallengeKind.entries.size >= 12)
        // A beginner never gets a challenge that needs a spell they don't have.
        for (d in start until start + 200) {
            val c = DailyChallenge.forDay(d, 1)
            assertTrue(c.kind.minLevel <= 1)
            assertTrue(c.goal in c.kind.goals)
            assertTrue(c.text.isNotBlank())
        }
    }

    @Test
    fun progressCountsTheRightThings() {
        val lightning = DailyChallenge(0, ChallengeKind.ONLY_LIGHTNING, 1, false)
        val win = MatchReport(MatchMode.AI, won = true, attackSpells = setOf(Spell.LIGHTNING))
        assertEquals(1, lightning.advance(0, win))
        assertEquals(0, lightning.advance(0, win.copy(attackSpells = setOf(Spell.LIGHTNING, Spell.FIREBALL))))
        assertEquals(0, lightning.advance(0, win.copy(won = false)))
        assertEquals(0, lightning.advance(0, win.copy(mode = MatchMode.SURVIVAL)))

        val noHeal = DailyChallenge(0, ChallengeKind.NO_HEAL_HARD, 1, false)
        assertEquals(1, noHeal.advance(0, MatchReport(MatchMode.AI, true, aiDifficulty = Difficulty.HARD)))
        assertEquals(0, noHeal.advance(0, MatchReport(MatchMode.AI, true, aiDifficulty = Difficulty.HARD, heals = 1)))
        assertEquals(0, noHeal.advance(0, MatchReport(MatchMode.AI, true, aiDifficulty = Difficulty.EASY)))

        // Cumulative: adds up over the day, capped at the goal.
        val blocks = DailyChallenge(0, ChallengeKind.BLOCKS, 5, false)
        val r = MatchReport(MatchMode.AI, false, blocks = 3)
        assertEquals(3, blocks.advance(0, r))
        assertEquals(5, blocks.advance(3, r))

        // Single match: the best match counts.
        val waves = DailyChallenge(0, ChallengeKind.SURVIVE_WAVES, 5, false)
        assertEquals(3, waves.advance(0, MatchReport(MatchMode.SURVIVAL, false, waves = 3)))
        assertEquals(3, waves.advance(3, MatchReport(MatchMode.SURVIVAL, false, waves = 2)))
        assertEquals(5, waves.advance(3, MatchReport(MatchMode.SURVIVAL, false, waves = 9)))

        val acc = DailyChallenge(0, ChallengeKind.ACCURACY, 10, false)
        assertEquals(10, acc.advance(0, MatchReport(MatchMode.AI, false, attempts = 11, recognized = 11)))
        assertEquals(0, acc.advance(0, MatchReport(MatchMode.AI, false, attempts = 12, recognized = 10)))

        val hp = DailyChallenge(0, ChallengeKind.WIN_HIGH_HP, 1, false)
        assertEquals(1, hp.advance(0, MatchReport(MatchMode.BOSS, true, hpLeft = 0.6f)))
        assertEquals(0, hp.advance(0, MatchReport(MatchMode.BOSS, true, hpLeft = 0.4f)))

        val fast = DailyChallenge(0, ChallengeKind.FAST_WIN, 1, false)
        assertEquals(1, fast.advance(0, MatchReport(MatchMode.AI, true, seconds = 45f)))
        assertEquals(0, fast.advance(0, MatchReport(MatchMode.AI, true, seconds = 75f)))
    }

    @Test
    fun streaksAndRewards() {
        assertEquals(1, DailyChallenge.nextStreak(-10, 0, 100))
        assertEquals(4, DailyChallenge.nextStreak(99, 3, 100))
        assertEquals(1, DailyChallenge.nextStreak(97, 6, 100))
        assertEquals(3, DailyChallenge.nextStreak(100, 3, 100))
        val order = listOf("robe8", "glow8", "robe9")
        val c = DailyChallenge(0, ChallengeKind.BLOCKS, 5, cosmetic = true)
        assertEquals(c.xp to listOf("robe8"), DailyChallenge.reward(c, 1, emptySet(), order))
        // Day 3 of a streak: milestone XP and a second color.
        assertEquals(c.xp + 300 to listOf("glow8", "robe9"), DailyChallenge.reward(c, 3, setOf("robe8"), order))
        // Everything unlocked already: XP instead.
        assertEquals(c.xp + 100 to emptyList<String>(), DailyChallenge.reward(c, 2, order.toSet(), order))
    }

    @Test
    fun matchStatsCountWhatThePlayerDid() {
        val engine = DuelEngine(Wizard("me", 0, 0, 30), Wizard("foe", 0, 0, 30))
        val s = MatchStats()
        repeat(200) { engine.update(1f / 30f) }
        for (e in engine.events) s.onEvent(e) // the countdown starts a fresh count
        engine.events.clear()
        s.onAttempt(Spell.FIREBALL); s.onAttempt(null)
        engine.castLocal(Spell.LIGHTNING, true)
        engine.foe.mana = 100f
        engine.me.mana = 100f
        engine.castLocal(Spell.HEAL, true)
        for (e in engine.events) s.onEvent(e)
        assertEquals(2, s.attempts)
        assertEquals(1, s.recognized)
        assertEquals(setOf(Spell.LIGHTNING), s.attackSpells)
        assertEquals(1, s.heals)
    }
}
