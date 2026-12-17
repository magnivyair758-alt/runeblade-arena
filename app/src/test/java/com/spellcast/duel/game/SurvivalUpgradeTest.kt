package com.spellcast.duel.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The survival upgrade catalog, and that a run can never get stuck between waves. */
class SurvivalUpgradeTest {
    private fun newRun(seed: Int = 1): Pair<DuelEngine, SurvivalDirector> {
        val engine = DuelEngine(Wizard("me", 0, 0, 60), Wizard("horde", 0, 0, 10))
        engine.playerSpells = Spell.classic
        return engine to SurvivalDirector(engine, Random(seed))
    }

    private fun step(engine: DuelEngine, d: SurvivalDirector, seconds: Float) {
        var t = 0f
        while (t < seconds) {
            engine.update(1f / 30f)
            if (!engine.paused) d.update(1f / 30f)
            engine.events.clear()
            t += 1f / 30f
        }
    }

    /** Clears the wave at once and waits for the choice. */
    private fun clearWave(engine: DuelEngine, d: SurvivalDirector): List<Upgrade> {
        var guard = 0
        while (d.choice.value == null) {
            check(guard++ < 30 * 30) { "no choice after wave ${d.wave} (state ${d.state})" }
            engine.me.hp = engine.me.maxHp
            if (d.state == SurvivalDirector.State.FIGHT) for (e in d.enemies) e.hp = 0f
            step(engine, d, 1f / 30f)
        }
        return d.choice.value!!
    }

    @Test
    fun theCatalogIsBig() {
        val all = Upgrade.entries
        assertTrue("only ${all.size}", all.size >= 60)
        assertTrue(all.count { it.tier == UpgradeTier.LEGENDARY } >= 6)
        assertTrue(all.count { it.tier == UpgradeTier.BONUS } >= 3)
        assertEquals(all.size, all.map { it.ordinal }.toSet().size)
        for (u in all) {
            assertTrue("$u name", u.hebrewName.isNotBlank())
            assertTrue("$u description", u.description.isNotBlank())
            assertTrue("$u", !u.hebrewName.contains("%1") && !u.description.contains("%1"))
        }
        // The upgrades for every classic spell are reachable with the classic loadout.
        val (_, d) = newRun()
        assertTrue(all.count { d.available(it) } >= 40)
    }

    @Test
    fun levelsStackWithDiminishingReturns() {
        for (u in Upgrade.entries.filter { it.maxStacks > 1 || it.unlimited }) {
            var prevStep = Float.MAX_VALUE
            for (n in 0 until (if (u.unlimited) 40 else u.maxStacks)) {
                val step = u.step(n)
                if (u.perk.base == 0f) continue
                assertTrue("$u level ${n + 1}", step > 0f && step <= prevStep + 1e-5f)
                prevStep = step
            }
        }
        assertEquals(0.15f, Upgrade.FIRE.total(1), 1e-4f)
        assertTrue(Upgrade.FIRE.total(5) < 0.15f * 5)
    }

    @Test
    fun alwaysThreeDifferentChoicesEvenWhenEverythingIsMaxed() {
        val (_, d) = newRun()
        d.wave = 50
        for (u in Upgrade.entries) if (!u.unlimited) d.stacks[u.ordinal] = u.maxStacks
        repeat(20) {
            val o = d.offers()
            assertEquals(3, o.size)
            assertEquals(3, o.toSet().size)
            assertTrue(o.all { it.tier == UpgradeTier.BONUS })
        }
    }

    @Test
    fun skipAndRerollMoveOn() {
        val (engine, d) = newRun(3)
        step(engine, d, DuelEngine.COUNTDOWN_SECONDS + 0.1f)
        val first = clearWave(engine, d)
        val rerolls = d.rerolls
        d.reroll()
        assertEquals(rerolls - 1, d.rerolls)
        val second = d.choice.value!!
        assertEquals(3, second.size)
        assertTrue("same choices after a reroll", second.toSet() != first.toSet())
        val score = d.score
        val points = d.skipPoints
        d.skip()
        assertNull(d.choice.value)
        assertEquals(2, d.wave)
        assertEquals(score + points, d.score)
        assertTrue(!engine.paused)
        // Out of rerolls: nothing happens.
        clearWave(engine, d)
        repeat(5) { d.reroll() }
        assertEquals(0, d.rerolls)
        val last = d.choice.value
        d.reroll()
        assertEquals(last, d.choice.value)
    }

    @Test
    fun thePhoenixSavesOnce() {
        val (engine, d) = newRun()
        step(engine, d, DuelEngine.COUNTDOWN_SECONDS + SurvivalDirector.INTRO_TIME + 0.2f)
        d.stacks[Upgrade.of(Perk.PHOENIX).ordinal] = 1
        engine.me.hp = 0f
        step(engine, d, 0.1f)
        assertEquals(Phase.FIGHT, engine.phase.value)
        assertEquals(engine.me.maxHp * 0.5f, engine.me.hp, 1f)
        engine.me.hp = 0f
        step(engine, d, 0.1f)
        assertTrue(engine.phase.value != Phase.FIGHT)
    }

    /** Wave after wave, with every upgrade picked along the way, the choice never runs dry. */
    @Test
    fun survivalRunsToWave200() {
        val (engine, d) = newRun(11)
        val rnd = Random(5)
        step(engine, d, DuelEngine.COUNTDOWN_SECONDS + 0.1f)
        while (d.wave < 200) {
            val offers = clearWave(engine, d)
            assertEquals("wave ${d.wave}", 3, offers.size)
            assertEquals("wave ${d.wave}", 3, offers.toSet().size)
            assertTrue("wave ${d.wave}: $offers", offers.all { d.available(it) })
            val w = d.wave
            when {
                rnd.nextFloat() < 0.05f -> d.skip()
                rnd.nextFloat() < 0.05f && d.rerolls > 0 -> { d.reroll(); d.pick(d.choice.value!!.first()) }
                else -> d.pick(offers[rnd.nextInt(3)])
            }
            assertNull(d.choice.value)
            assertEquals(w + 1, d.wave)
        }
        assertEquals(Phase.FIGHT, engine.phase.value)
        // Everything that can be maxed was offered along the way.
        val maxed = Upgrade.entries.count { !it.unlimited && d.stack(it) >= it.maxStacks }
        assertTrue("maxed $maxed", maxed >= 30)
        assertTrue(engine.me.maxHp.isFinite() && engine.me.maxMana.isFinite())
    }

    /** Upgrades really change the fight: a stacked wizard hits much harder. */
    @Test
    fun stackedDamageAddsUp() {
        val (engine, d) = newRun()
        step(engine, d, DuelEngine.COUNTDOWN_SECONDS + SurvivalDirector.INTRO_TIME + 0.2f)
        val e = d.enemies.single()
        val p = Projectile(1, Spell.FIREBALL, Side.ME, 1f, 1f, 0f, false)
        assertEquals(0f, d.damageBonus(p, e), 1e-4f)
        d.stacks[Upgrade.FIRE.ordinal] = 1
        d.stacks[Upgrade.forElement(Element.FIRE).ordinal] = 1
        d.stacks[Upgrade.of(Perk.ALL_DAMAGE).ordinal] = 1
        assertEquals(0.15f + 0.10f + 0.06f + Perk.FIRST_STRIKE.base * 0f, d.damageBonus(p, e), 1e-3f)
        assertNotNull(d.choice)
    }
}
