package com.spellcast.duel.game

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

/**
 * "שמור ויצא": every boss, saved in the middle of a fight, comes back exactly as it was (HP,
 * mana, cooldowns, effects, phase, the mechanic's own state) and the fight goes on from there.
 */
@RunWith(RobolectricTestRunner::class)
class FightSaveTest {
    @After fun resetRandom() { GameRandom.source = Random.Default }

    private fun newFight(boss: Boss, difficulty: BossDifficulty): Pair<DuelEngine, BossBrain> {
        val level = maxOf(4, boss.spellLevel)
        val engine = DuelEngine(Wizard("me", 0, 0, level), Wizard(boss.hebrewName, boss.robe, boss.glow, 10))
        return engine to BossBrain(engine, boss, difficulty)
    }

    /** A sturdy player who keeps attacking where the boss can be hit. */
    private fun play(engine: DuelEngine, brain: BossBrain, rnd: Random, seconds: Float, stop: () -> Boolean = { false }) {
        var t = 0f
        var next = 1f
        while (engine.phase.value != Phase.OVER && t < seconds && !stop()) {
            val dt = 1f / 30f
            t += dt
            engine.me.hp = maxOf(engine.me.hp, engine.me.maxHp * 0.6f)
            if (engine.phase.value == Phase.FIGHT && t > next) {
                next = t + 0.8f + rnd.nextFloat() * 0.6f
                val mech = brain.mech
                val targets = mech?.laneTargets.orEmpty().filter { it.alive }
                val tentacles = brain.visuals.tentacles.filter { it.alive }
                val lane = mech?.bestLane() ?: when {
                    targets.isNotEmpty() -> targets[rnd.nextInt(targets.size)].lane
                    tentacles.isNotEmpty() -> tentacles[rnd.nextInt(tentacles.size)].lane
                    brain.figures.any { it.alive } -> brain.realLane
                    else -> 0f
                }
                val spells = listOf(Spell.FIREBALL, Spell.ICE, Spell.LIGHTNING).filter { !engine.me.isSealed(it) }
                val s = mech?.counterSpell()?.takeIf { it != Spell.SHIELD && !engine.me.isSealed(it) } ?: spells[rnd.nextInt(spells.size)]
                engine.castLocal(s, true, -1, lane)
            }
            engine.update(dt); brain.update(dt)
            engine.events.clear()
        }
    }

    private fun comparable(json: String): String {
        val o = JSONObject(json)
        // The delayed "ghost" bar is reset on purpose (no slide from full).
        for (k in listOf("me", "foe")) o.getJSONObject(k).remove("Wizard.ghostHp")
        o.remove("summary")
        return o.toString()
    }

    @Test
    fun everyBossComesBackExactlyAndFightsOn() {
        var tested = 0
        var laterPhase = 0
        for (boss in Boss.entries) {
            for (difficulty in listOf(BossDifficulty.NORMAL)) {
                GameRandom.source = Random(boss.ordinal * 31 + 5)
                val rnd = Random(boss.ordinal)
                val (engine, brain) = newFight(boss, difficulty)
                play(engine, brain, rnd, 70f) { engine.foe.hp < engine.foe.maxHp * 0.4f }
                if (engine.phase.value == Phase.OVER) continue
                engine.me.burn = 3f; engine.me.burnDps = 2f
                engine.me.usedTriples.add(Combo.entries.first { it.isTriple })
                val saved = FightSave.capture(engine, brain)
                tested++
                if (brain.phase > 1) laterPhase++

                GameRandom.source = Random(99)
                val (engine2, brain2) = newFight(boss, difficulty)
                assertTrue(boss.name, FightSave.restore(saved, engine2, brain2))
                assertEquals(boss.name, comparable(saved), comparable(FightSave.capture(engine2, brain2)))
                assertEquals(boss.name, brain.phase, brain2.phase)
                assertEquals(boss.name, engine.foe.hp, engine2.foe.hp, 0.001f)
                assertEquals(boss.name, engine.me.mana, engine2.me.mana, 0.001f)
                assertEquals(boss.name, brain.fightTime, brain2.fightTime, 0.001f)
                assertTrue(boss.name, engine2.me.usedTriples.isNotEmpty())
                // It starts with a countdown, then fights on without trouble.
                assertEquals(Phase.COUNTDOWN, engine2.phase.value)
                val hpAtSave = engine2.foe.hp
                play(engine2, brain2, rnd, 40f)
                assertTrue(boss.name, brain2.phase >= brain.phase)
                assertTrue(boss.name, engine2.phase.value == Phase.OVER || engine2.foe.hp <= engine2.foe.maxHp)
                assertTrue("${boss.name} went on", engine2.phase.value == Phase.OVER || brain2.fightTime > brain.fightTime + 20f || engine2.foe.hp != hpAtSave)
            }
        }
        println("FightSaveTest: $tested of ${Boss.entries.size} bosses saved mid-fight, $laterPhase in a later phase")
        assertTrue(tested >= Boss.entries.size - 2)
        assertTrue(laterPhase >= 10)
    }

    @Test
    fun summaryAndBadSaves() {
        val boss = Boss.campaign[5]
        val (engine, brain) = newFight(boss, BossDifficulty.HARD)
        engine.foe.hp = engine.foe.maxHp * 0.5f
        engine.me.hp = engine.me.maxHp * 0.25f
        val saved = FightSave.capture(engine, brain)
        val s = FightSave.summary(saved)
        assertNotNull(s)
        assertEquals(boss, s!!.boss)
        assertEquals(BossDifficulty.HARD, s.difficulty)
        assertEquals(0.5f, s.bossHp, 0.001f)
        assertEquals(0.25f, s.myHp, 0.001f)
        assertEquals(null, FightSave.summary(null))
        assertEquals(null, FightSave.summary("not json"))
        assertEquals(null, FightSave.summary("{\"boss\":\"NO_SUCH_BOSS\"}"))
        // A save for another boss or difficulty is refused.
        val (e2, b2) = newFight(Boss.campaign[6], BossDifficulty.HARD)
        assertTrue(!FightSave.restore(saved, e2, b2))
        val (e3, b3) = newFight(boss, BossDifficulty.NORMAL)
        assertTrue(!FightSave.restore(saved, e3, b3))
        assertTrue(!FightSave.restore("garbage", e3, b3))
    }
}
