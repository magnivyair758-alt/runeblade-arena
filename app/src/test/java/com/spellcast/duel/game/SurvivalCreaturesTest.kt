package com.spellcast.duel.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The creatures of the later waves, their tricks, and the mini-boss every ten waves. */
class SurvivalCreaturesTest {
    private fun newRun(seed: Int = 1): Pair<DuelEngine, SurvivalDirector> {
        val engine = DuelEngine(Wizard("me", 0, 0, 30), Wizard("horde", 0, 0, 10))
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

    /** A fight with exactly [kinds] on the field, none of them attacking yet. */
    private fun field(vararg kinds: EnemyKind, hp: Float = 1000f): Triple<DuelEngine, SurvivalDirector, List<Enemy>> {
        val (engine, d) = newRun()
        step(engine, d, DuelEngine.COUNTDOWN_SECONDS + SurvivalDirector.INTRO_TIME + 0.2f)
        assertEquals(SurvivalDirector.State.FIGHT, d.state)
        d.enemies.clear()
        val lanes = SurvivalDirector.LANES[kinds.size.coerceIn(1, 4) - 1]
        val list = kinds.mapIndexed { i, k -> Enemy(200 + i, k, lanes[i % lanes.size], hp, 0f).also { it.timer = 999f; it.appear = 1f } }
        d.enemies.addAll(list)
        engine.foe.hp = hp * kinds.size
        return Triple(engine, d, list)
    }

    private fun hit(engine: DuelEngine, d: SurvivalDirector, s: Spell, lane: Float) {
        engine.me.mana = DuelEngine.MAX_MANA
        engine.me.cooldowns.fill(0f)
        assertNull(engine.castLocal(s, true, lane = lane))
        step(engine, d, s.travelTime + 0.1f)
    }

    private fun dual(engine: DuelEngine, d: SurvivalDirector, a: Spell, b: Spell, lane: Float) {
        engine.me.mana = DuelEngine.MAX_MANA
        engine.me.cooldowns.fill(0f)
        assertNull(engine.castDualLocal(a, b, true, true, lane = lane))
        step(engine, d, maxOf(a.travelTime, b.travelTime) + 0.1f)
    }

    @Test
    fun aMiniBossLeadsEveryTenthWave() {
        val rnd = Random(5)
        val order = listOf(EnemyKind.TROLL_KING, EnemyKind.BANSHEE, EnemyKind.BONE_DRAGON, EnemyKind.DEMON_LORD)
        for (n in 1..300) {
            val c = SurvivalDirector.composition(n, rnd)
            val minis = c.filter { it.miniBoss }
            if (n % 10 == 0) {
                assertEquals("wave $n", listOf(order[(n / 10 - 1) % 4]), minis)
                assertEquals(3, c.size)
            } else {
                assertTrue("wave $n", minis.isEmpty())
            }
            assertTrue("wave $n has someone who fights: $c", c.any { !it.passive })
            for (k in SurvivalDirector.ONE_AT_A_TIME) assertTrue("wave $n: one $k at most", c.count { it == k } <= 1)
            assertFalse("slimelings only come from slimes", EnemyKind.SLIMELING in c)
            // Every creature turns up in its first wave.
            EnemyKind.entries.firstOrNull { it.firstWave == n && !it.miniBoss }?.let { assertTrue("$it debuts in wave $n", it in c) }
        }
        assertTrue("ten new creatures at least", EnemyKind.entries.count { it.firstWave in 11..99 && !it.miniBoss } >= 10)
    }

    @Test
    fun theMirrorKnightTurnsAsideSingleSpellsButNotCombos() {
        val (engine, d, l) = field(EnemyKind.MIRROR_KNIGHT)
        val k = l[0]
        k.guard = 10f
        hit(engine, d, Spell.FIREBALL, k.lane)
        assertEquals(1000f, k.hp, 0.01f)
        dual(engine, d, Spell.FIREBALL, Spell.ICE, k.lane)
        assertTrue(k.hp < 1000f)
        // With the mirror down, anything hits.
        k.guard = 0f; k.cycle = 99f
        val before = k.hp
        hit(engine, d, Spell.FIREBALL, k.lane)
        assertTrue(k.hp < before)
    }

    @Test
    fun theAssassinCanOnlyBeHitWhileItShowsItself() {
        val (engine, d, l) = field(EnemyKind.ASSASSIN, EnemyKind.APPRENTICE)
        val a = l[0]
        assertTrue(a.hidden)
        hit(engine, d, Spell.FIREBALL, a.lane)
        assertEquals(1000f, a.hp, 0.01f)
        a.guard = 5f
        assertFalse(a.hidden)
        hit(engine, d, Spell.FIREBALL, a.lane)
        assertTrue(a.hp < 1000f)
        // Its hiding always ends: it comes out to strike.
        a.guard = 0f; a.timer = 0f
        step(engine, d, 4f)
        assertTrue(a.attacks >= 1)
    }

    @Test
    fun theStormIgnoresLightningAndFearsIce() {
        val (engine, d, l) = field(EnemyKind.STORM)
        val storm = l[0]
        hit(engine, d, Spell.ICE, storm.lane)
        val (e2, d2, l2) = field(EnemyKind.APPRENTICE)
        hit(e2, d2, Spell.ICE, l2[0].lane)
        assertEquals(SurvivalDirector.STORM_ICE_K, (1000f - storm.hp) / (1000f - l2[0].hp), 0.01f)
        val before = storm.hp
        hit(engine, d, Spell.LIGHTNING, storm.lane)
        assertEquals(before, storm.hp, 0.01f)
    }

    @Test
    fun theDrakeShrugsOffPureFire() {
        val (engine, d, l) = field(EnemyKind.DRAKE)
        hit(engine, d, Spell.FIREBALL, l[0].lane)
        assertEquals(1000f, l[0].hp, 0.01f)
        hit(engine, d, Spell.ICE, l[0].lane)
        assertTrue(l[0].hp < 1000f)
    }

    @Test
    fun aTotemShieldsTheOthersUntilItFalls() {
        val (engine, d, l) = field(EnemyKind.APPRENTICE, EnemyKind.TOTEM)
        val (app, totem) = l
        hit(engine, d, Spell.FIREBALL, app.lane)
        val shielded = 1000f - app.hp
        totem.hp = 0f
        val before = app.hp
        hit(engine, d, Spell.FIREBALL, app.lane)
        assertEquals(SurvivalDirector.TOTEM_K, shielded / (before - app.hp), 0.01f)
    }

    @Test
    fun aSlimeSplitsInTwoWhenItBursts() {
        val (engine, d, l) = field(EnemyKind.SLIME, EnemyKind.APPRENTICE)
        l[0].hp = 1f
        hit(engine, d, Spell.FIREBALL, l[0].lane)
        assertFalse(l[0].alive)
        val lings = d.enemies.filter { it.kind == EnemyKind.SLIMELING }
        assertEquals(2, lings.size)
        assertTrue(lings.all { it.alive })
        // Slimelings don't split again.
        for (s in lings) { s.hp = 1f; hit(engine, d, Spell.FIREBALL, s.lane) }
        assertEquals(2, d.enemies.count { it.kind == EnemyKind.SLIMELING })
    }

    @Test
    fun theBeetleBlowsUpWhenItsFuseRunsOut() {
        val (engine, d, l) = field(EnemyKind.BOMBER, EnemyKind.TOTEM)
        val b = l[0]
        b.guard = 0.5f
        val hp = engine.me.hp
        step(engine, d, 2f)
        assertFalse(b.alive)
        assertTrue("the blast lands", engine.me.hp < hp)
        // A beetle never attacks on its own: only the fuse.
        assertEquals(0, b.attacks)
    }

    @Test
    fun theNecromancerRaisesOneFallenFriendOnce() {
        val (engine, d, l) = field(EnemyKind.NECROMANCER, EnemyKind.APPRENTICE)
        val (n, app) = l
        app.hp = 0f
        n.timer = 0f
        step(engine, d, EnemyKind.NECROMANCER.drawTime + 0.5f)
        assertTrue(app.alive)
        assertEquals(app.maxHp * SurvivalDirector.REVIVE_HP, app.hp, 0.01f)
        assertTrue(n.revived && app.revived)
        // Not a second time.
        app.hp = 0f
        n.timer = 0f
        step(engine, d, EnemyKind.NECROMANCER.drawTime + 0.5f)
        assertFalse(app.alive)
    }

    @Test
    fun theTrollKingsSlamStunsEveryThirdBlow() {
        val (engine, d, l) = field(EnemyKind.TROLL_KING)
        val t = l[0]
        t.attacks = 2
        t.timer = 0f
        val cues = ArrayList<SurvivalDirector.Cue>()
        d.onCue = { c, _, _, _ -> cues.add(c) }
        var stunned = false
        repeat(150) {
            step(engine, d, 1f / 30f)
            if (engine.me.stun > 0f) stunned = true
        }
        assertEquals(3, t.attacks)
        assertTrue(stunned)
        assertTrue(SurvivalDirector.Cue.EVENT in cues)
    }

    @Test
    fun everyCreatureFightsAndNoneGetsStuck() {
        for (k in EnemyKind.entries) {
            val kinds = if (k.passive) arrayOf(k, EnemyKind.APPRENTICE) else arrayOf(k)
            val (engine, d, l) = field(*kinds, hp = 100_000f)
            for (e in l) e.timer = 0.5f
            if (k == EnemyKind.BOMBER) l[0].guard = 3f
            val hp = engine.me.hp
            step(engine, d, 12f)
            assertTrue("$k hurts the player", engine.me.hp < hp || engine.phase.value != Phase.FIGHT)
            if (!k.passive && k.firstWave > 10) assertTrue("$k attacks", l[0].attacks > 0)
        }
    }

    @Test
    fun legendaryShotsAlwaysGetThrough() {
        val (_, d, l) = field(EnemyKind.MIRROR_KNIGHT, EnemyKind.ASSASSIN, EnemyKind.STORM, EnemyKind.DRAKE)
        l[0].guard = 5f
        for (e in l) {
            val p = Projectile(1, Spell.FIREBALL, Side.ME, 1f, 1f, 0f, false, kind = ShotKind.LEGENDARY)
            assertNull("$e", d.resists(e, p))
        }
    }

    @Test
    fun aCreatureNeverMetBeforeHoldsTheGameOnACard() {
        val (engine, d) = newRun()
        d.knownKinds = mutableSetOf(EnemyKind.SKELETON)
        // Jump to wave 13 (the skeleton's) by clearing waves and picking upgrades.
        var guard = 0
        while (d.wave < 13 && guard++ < 20_000) {
            step(engine, d, 0.5f)
            if (d.state == SurvivalDirector.State.FIGHT && d.firstSight.value.isEmpty()) for (e in d.enemies) e.hp = 0f
            d.choice.value?.let { d.pick(it.first()) }
            if (d.firstSight.value.isNotEmpty()) {
                val shown = d.firstSight.value
                assertTrue(engine.paused)
                assertTrue(shown.all { it.hasCard })
                assertFalse(EnemyKind.SKELETON in shown)
                d.dismissSighting()
                assertFalse(engine.paused)
                assertTrue(d.knownKinds!!.containsAll(shown))
            }
            engine.me.hp = engine.me.maxHp
        }
        assertEquals(13, d.wave)
        // Waves 10 and 12 brought the Troll King and the wisp: both were shown once.
        assertTrue(EnemyKind.TROLL_KING in d.knownKinds!!)
        assertTrue(EnemyKind.WISP in d.knownKinds!!)
        // Without a known list (demos, tests) no card ever stops the game.
        val (e2, d2) = newRun()
        assertNull(d2.knownKinds)
        assertTrue(d2.firstSight.value.isEmpty())
        assertFalse(e2.paused)
    }
}
