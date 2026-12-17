package com.spellcast.duel.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SurvivalTest {
    private fun newRun(seed: Int = 1, level: Int = 6): Pair<DuelEngine, SurvivalDirector> {
        val engine = DuelEngine(Wizard("me", 0, 0, level), Wizard("horde", 0, 0, 10))
        val d = SurvivalDirector(engine, Random(seed))
        return engine to d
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

    private fun toFight(engine: DuelEngine, d: SurvivalDirector) {
        step(engine, d, DuelEngine.COUNTDOWN_SECONDS + SurvivalDirector.INTRO_TIME + 0.2f)
        assertEquals(SurvivalDirector.State.FIGHT, d.state)
    }

    /** Lets the player's spell [s] fly at [lane] and land. */
    private fun hit(engine: DuelEngine, d: SurvivalDirector, s: Spell, lane: Float) {
        engine.me.mana = DuelEngine.MAX_MANA
        engine.me.cooldowns.fill(0f)
        assertNull(engine.castLocal(s, true, lane = lane))
        step(engine, d, s.travelTime + 0.1f)
    }

    @Test
    fun wavesGrowAndBringNewEnemies() {
        val rnd = Random(3)
        assertEquals(listOf(EnemyKind.APPRENTICE), SurvivalDirector.composition(1, rnd))
        for (n in 1..30) {
            val c = SurvivalDirector.composition(n, rnd)
            assertTrue(c.size in 1..4)
            assertTrue("wave $n", c.all { it.firstWave <= n })
            EnemyKind.entries.firstOrNull { it.firstWave == n }?.let { assertTrue("$it debuts in wave $n", it in c) }
            assertTrue("no lonely healer", !(c.size == 1 && c[0] == EnemyKind.HEALER))
            assertTrue("one healer at most", c.count { it == EnemyKind.HEALER } <= 1)
        }
        assertEquals(4, SurvivalDirector.composition(12, rnd).size)
    }

    @Test
    fun spellsGoToTheEnemyYouPointAt() {
        val (engine, d) = newRun()
        toFight(engine, d)
        // Wave 1 has one enemy; jump to a wave with several.
        d.enemies.clear()
        val a = Enemy(100, EnemyKind.APPRENTICE, -0.55f, 40f, 0f)
        val b = Enemy(101, EnemyKind.APPRENTICE, 0.55f, 40f, 0f)
        d.enemies.addAll(listOf(a, b))
        engine.foe.hp = 80f
        hit(engine, d, Spell.FIREBALL, 0.55f)
        assertEquals(40f, a.hp, 0.01f)
        assertTrue(b.hp < 40f)
        // Aiming at a fallen enemy's spot hits the nearest one still standing.
        b.hp = 0f
        hit(engine, d, Spell.FIREBALL, 0.55f)
        assertTrue(a.hp < 40f)
    }

    @Test
    fun golemsOnlyFearLightningAndHealersMendTheirFriends() {
        val (engine, d) = newRun()
        toFight(engine, d)
        d.enemies.clear()
        val golem = Enemy(100, EnemyKind.GOLEM, 0f, 70f, 0f)
        d.enemies.add(golem)
        engine.foe.hp = 70f
        hit(engine, d, Spell.FIREBALL, 0f)
        assertEquals(70f, golem.hp, 0.01f)
        hit(engine, d, Spell.LIGHTNING, 0f)
        assertTrue(golem.hp < 70f)

        val healer = Enemy(101, EnemyKind.HEALER, 0.6f, 32f, 0f)
        healer.timer = 0f
        d.enemies.add(healer)
        engine.foe.hp += healer.hp
        val before = golem.hp
        step(engine, d, EnemyKind.HEALER.drawTime + 2.5f)
        assertTrue("the healer heals the golem", golem.hp > before)
    }

    @Test
    fun killsScoreWithAMultiplierThatBreaksWhenHurt() {
        val (engine, d) = newRun()
        toFight(engine, d)
        val e = d.enemies.single()
        e.hp = 5f
        engine.foe.hp = 5f
        hit(engine, d, Spell.FIREBALL, 0f)
        assertEquals(1, d.kills)
        assertEquals(1.25f, d.multiplier, 0.001f)
        // Kill points plus the wave bonus (+50% for a wave without getting hit).
        assertEquals(EnemyKind.APPRENTICE.points + SurvivalDirector.WAVE_BONUS * 3 / 2, d.score)
        // The wave is over: a short break and a choice of three upgrades.
        step(engine, d, SurvivalDirector.CLEAR_TIME + 0.2f)
        val offers = d.choice.value
        assertNotNull(offers)
        assertEquals(3, offers!!.toSet().size)
        assertTrue(engine.paused)
        assertEquals(1, d.wavesSurvived)
        d.pick(Upgrade.VITALITY)
        assertEquals(115f, engine.me.maxHp, 0.01f)
        assertEquals(2, d.wave)
        assertNull(d.choice.value)
        // Getting hit resets the multiplier.
        d.onPlayerDamaged(Projectile(999, Spell.FIREBALL, Side.FOE, 1f, 1f, 0f, false), 5f, Outcome.HIT)
        assertEquals(1f, d.multiplier, 0.001f)
    }

    @Test
    fun upgradesMakeSpellsStronger() {
        val (engine, d) = newRun()
        toFight(engine, d)
        val e = d.enemies.single()
        hit(engine, d, Spell.FIREBALL, 0f)
        val plain = e.maxHp - e.hp
        d.stacks[Upgrade.FIRE.ordinal] = 2
        val hp = e.hp
        hit(engine, d, Spell.FIREBALL, 0f)
        assertEquals(plain * (1f + Upgrade.FIRE.total(2)), hp - e.hp, 0.5f)
        d.stacks[Upgrade.SHIELD.ordinal] = 1
        step(engine, d, Spell.COMBO_WINDOW + 0.5f) // no Flame Shield combo
        engine.me.mana = DuelEngine.MAX_MANA
        engine.castLocal(Spell.SHIELD, true)
        assertEquals(Spell.SHIELD_DURATION * 1.3f, engine.me.shield, 0.05f)
    }

    @Test
    fun theRunOnlyEndsWhenThePlayerFalls() {
        val (engine, d) = newRun()
        toFight(engine, d)
        d.enemies.single().hp = 0f
        engine.foe.hp = 0f
        step(engine, d, 0.5f)
        assertEquals(Phase.FIGHT, engine.phase.value)
        engine.me.hp = 0f
        engine.damageBoss(0f)
        engine.forceKnockout(Side.ME)
        assertEquals(Side.FOE, engine.winner.value)
    }

    /** Retreating mid-wave ends the run at once as a fall, keeping what was earned. */
    @Test
    fun retreatingMidWaveCountsAsAFall() {
        val (engine, d) = newRun()
        toFight(engine, d)
        hit(engine, d, Spell.FIREBALL, d.living.first().lane)
        val score = d.score
        val kills = d.kills
        engine.paused = true
        d.retreat()
        assertTrue(d.retreated)
        assertEquals(Phase.OVER, engine.phase.value)
        assertEquals(Side.FOE, engine.winner.value)
        assertTrue(!engine.paused)
        assertEquals(score, d.score)
        assertEquals(kills, d.kills)
        // Nothing moves on afterwards.
        step(engine, d, 2f)
        assertEquals(Phase.OVER, engine.phase.value)
    }

    /** Retreating while the upgrade choice is open keeps the cleared wave. */
    @Test
    fun retreatingWhilePickingKeepsTheClearedWave() {
        val (engine, d) = newRun()
        toFight(engine, d)
        for (e in d.enemies) e.hp = 0f
        var guard = 0
        while (d.choice.value == null && guard++ < 600) step(engine, d, 1f / 30f)
        assertNotNull(d.choice.value)
        assertEquals(1, d.wavesSurvived)
        d.retreat()
        assertNull(d.choice.value)
        assertEquals(Phase.OVER, engine.phase.value)
        assertEquals(1, d.wavesSurvived)
    }

    // ------------------------------------------------------------------
    // Balance: a simulated player should get through several waves.
    // ------------------------------------------------------------------

    private fun simulate(seed: Int, skill: Float = 1f): Pair<Int, Float> {
        val (engine, d) = newRun(seed, level = 6)
        val rnd = Random(seed * 31 + 7)
        var t = 0f
        var next = 1.5f
        val seen = HashSet<Int>()
        val pending = ArrayList<Pair<Float, Int>>()
        while (engine.phase.value != Phase.OVER && t < 3600f) {
            val dt = 1f / 30f
            t += dt
            d.choice.value?.let { d.pick(it[rnd.nextInt(it.size)]) }
            if (engine.phase.value == Phase.FIGHT && !engine.paused) {
                for (p in engine.incoming(Side.ME)) {
                    if (!seen.add(p.id)) continue
                    val left = p.duration - p.t
                    val react = 0.45f + rnd.nextFloat() * 0.5f
                    if (rnd.nextFloat() < 0.4f * skill && react < left) pending.add(t + react to p.id)
                }
                val due = pending.filter { it.first <= t }
                pending.removeAll(due)
                for ((_, id) in due) if (engine.projectiles.any { it.id == id } && engine.me.shield <= 0f) engine.castLocal(Spell.SHIELD, true)
                if (t > next) {
                    next = t + 1.4f + rnd.nextFloat()
                    if (rnd.nextFloat() > 0.85f) continue // not recognized
                    val living = d.living
                    val healer = living.firstOrNull { it.kind == EnemyKind.HEALER }
                    val target = when {
                        healer != null && rnd.nextFloat() < 0.8f * skill -> healer
                        else -> living.filter { it.kind != EnemyKind.GOLEM }.minByOrNull { it.hp } ?: living.firstOrNull()
                    }
                    when {
                        engine.me.hp < 40f && rnd.nextFloat() < 0.5f -> engine.castLocal(Spell.HEAL, true)
                        target == null -> Unit
                        target.kind == EnemyKind.GOLEM -> engine.castLocal(Spell.LIGHTNING, true, lane = target.lane)
                        else -> {
                            val s = listOf(Spell.FIREBALL, Spell.FIREBALL, Spell.ICE, Spell.LIGHTNING)[rnd.nextInt(4)]
                            engine.castLocal(s, true, lane = target.lane)
                        }
                    }
                }
            }
            engine.update(dt)
            if (!engine.paused) d.update(dt)
            engine.events.clear()
        }
        return d.wave to t
    }

    @Test
    fun aDecentPlayerSurvivesSeveralWaves() {
        val runs = (1..30).map { simulate(it) }
        val waves = runs.map { it.first }.sorted()
        val median = waves[waves.size / 2]
        println("SURVIVAL waves reached: $waves, median $median, median run ${runs.map { it.second.toInt() }.sorted()[runs.size / 2]} s")
        val weak = (1..30).map { simulate(it, skill = 0.6f).first }.sorted()
        println("SURVIVAL weaker player: $weak")
        assertTrue("nobody dies in the first wave", waves.first() >= 2)
        assertTrue("median wave $median should be 6..16", median in 6..16)
    }
}
