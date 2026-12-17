package com.spellcast.duel.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BossTest {
    private fun setup(boss: Boss): Pair<DuelEngine, BossBrain> {
        val engine = DuelEngine(Wizard("me", 0, 0, 10), Wizard(boss.hebrewName, boss.robe, boss.glow, 10))
        val brain = BossBrain(engine, boss)
        // Skip the countdown.
        repeat(200) { engine.update(1f / 60f) }
        assertEquals(Phase.FIGHT, engine.phase.value)
        engine.events.clear()
        return engine to brain
    }

    /** Runs both engine and brain; keeps the player alive and full of mana when [god]. */
    private fun run(engine: DuelEngine, brain: BossBrain, seconds: Float, god: Boolean = true, until: () -> Boolean = { false }): Boolean {
        var t = 0f
        while (t < seconds) {
            if (god) { engine.me.hp = 100f; engine.me.mana = 100f }
            engine.update(1f / 60f); brain.update(1f / 60f)
            t += 1f / 60f
            if (until()) return true
        }
        return false
    }

    @Test
    fun bossesHaveMoreHpThanNormalWizards() {
        for (b in Boss.entries) {
            val (engine, _) = setup(b)
            assertTrue(b.maxHp > DuelEngine.MAX_HP * 2)
            assertEquals(b.maxHp, engine.foe.hp, 0.01f)
            assertEquals(b.maxHp, engine.foe.maxHp, 0.01f)
        }
        // The fights get harder: each chapter's final has the most HP in its chapter.
        assertTrue(Boss.DRAGON.maxHp == Chapter.ELEMENTS.bosses.maxOf { it.maxHp })
    }

    @Test
    fun restartKeepsBossHp() {
        val (engine, brain) = setup(Boss.NECROMANCER)
        engine.foe.hp = 10f
        brain.reset(); engine.restart()
        assertEquals(Boss.NECROMANCER.maxHp, engine.foe.hp, 0.01f)
    }

    @Test
    fun apprenticeOnlyCastsFire() {
        val (engine, brain) = setup(Boss.FIRE_APPRENTICE)
        val spells = HashSet<Spell>()
        run(engine, brain, 40f) { engine.projectiles.forEach { if (it.from == Side.FOE) spells.add(it.spell) }; false }
        assertEquals(setOf(Spell.FIREBALL), spells)
    }

    @Test
    fun iceWitchFiresBurstsOfThree() {
        val (engine, brain) = setup(Boss.ICE_WITCH)
        val burst = run(engine, brain, 60f) { engine.projectiles.count { it.from == Side.FOE && it.spell == Spell.ICE } >= 3 }
        assertTrue("no burst of 3 ice spikes", burst)
        // Her ice slows my mana.
        engine.projectiles.clear()
        run(engine, brain, 20f) { engine.me.slow > 0f }
        assertTrue(engine.me.slow > 0f)
    }

    @Test
    fun bigLightningStrikeIsTelegraphedAndBlockedByShield() {
        val (engine, brain) = setup(Boss.LIGHTNING_LORD)
        assertTrue(run(engine, brain, 16f) { brain.special == BossBrain.Special.BIG_STRIKE })
        assertNotNull(brain.warning)
        // About 15 s apart: the first one comes after ~12 s, charging for 3 s.
        assertTrue(run(engine, brain, 3.5f) { engine.projectiles.any { it.kind == ShotKind.BIG_STRIKE } })
        engine.castLocal(Spell.SHIELD, true)
        val before = engine.me.hp
        var impact: GameEvent.Impact? = null
        run(engine, brain, 2f, god = false) {
            impact = engine.events.filterIsInstance<GameEvent.Impact>().firstOrNull { it.p.kind == ShotKind.BIG_STRIKE }
            engine.events.clear()
            impact != null
        }
        assertEquals(Outcome.BLOCK, impact!!.outcome)
        assertEquals(before, engine.me.hp, 0.01f)
    }

    @Test
    fun bigLightningStrikeHurtsWithoutShield() {
        val (engine, brain) = setup(Boss.LIGHTNING_LORD)
        assertTrue(run(engine, brain, 16f) { engine.projectiles.any { it.kind == ShotKind.BIG_STRIKE } })
        var dmg = 0f
        run(engine, brain, 2f, god = false) {
            dmg = engine.events.filterIsInstance<GameEvent.Impact>().firstOrNull { it.p.kind == ShotKind.BIG_STRIKE }?.damage ?: 0f
            engine.events.clear()
            dmg > 0f
        }
        assertEquals(BossBrain.BIG_STRIKE_DAMAGE, dmg, 0.01f)
    }

    @Test
    fun mirrorSpiritReflectsDuringItsMirrorState() {
        val (engine, brain) = setup(Boss.MIRROR_SPIRIT)
        assertTrue(run(engine, brain, 10f) { brain.special == BossBrain.Special.MIRROR })
        assertNotNull("the mirror state is announced first", brain.warning)
        assertTrue(run(engine, brain, 2f) { brain.mirrored > 0f })
        engine.castLocal(Spell.FIREBALL, true)
        val hp = engine.foe.hp
        var outcome: Outcome? = null
        run(engine, brain, 2f) {
            outcome = engine.events.filterIsInstance<GameEvent.Impact>().firstOrNull { it.target == Side.FOE }?.outcome
            engine.events.clear()
            outcome != null
        }
        assertEquals(Outcome.REFLECT, outcome)
        assertEquals(hp, engine.foe.hp, 0.01f)
        // Once the glow is gone, spells hit again.
        assertTrue(run(engine, brain, 5f) { brain.mirrored <= 0f && brain.special == null })
        engine.me.cooldowns.fill(0f)
        engine.castLocal(Spell.LIGHTNING, true)
        outcome = null
        run(engine, brain, 1f) {
            outcome = engine.events.filterIsInstance<GameEvent.Impact>().firstOrNull { it.target == Side.FOE && it.p.from == Side.ME }?.outcome
            engine.events.clear()
            outcome != null
        }
        assertTrue(outcome == Outcome.HIT || outcome == Outcome.PIERCE)
    }

    @Test
    fun skullsCanBeSmashedByAimedSpells() {
        val (engine, brain) = setup(Boss.NECROMANCER)
        assertTrue(run(engine, brain, 10f) { engine.projectiles.any { it.kind == ShotKind.SKULL } })
        val skull = engine.projectiles.first { it.kind == ShotKind.SKULL }
        assertNull(engine.castLocal(Spell.FIREBALL, true, skull.id))
        var smashed = false
        run(engine, brain, 1f) {
            smashed = engine.events.any { it is GameEvent.SkullSmashed && it.skull.id == skull.id }
            engine.events.clear()
            smashed
        }
        assertTrue(smashed)
        assertFalse(engine.projectiles.any { it.id == skull.id })
    }

    @Test
    fun necromancerHealsUnlessInterrupted() {
        val (engine, brain) = setup(Boss.NECROMANCER)
        engine.foe.hp = 150f
        assertTrue(run(engine, brain, 120f) { brain.special == BossBrain.Special.HEAL })
        val hp = engine.foe.hp
        run(engine, brain, 2.5f) { brain.special == null }
        assertTrue("healed", engine.foe.hp > hp + BossBrain.NECRO_HEAL - 1f)
        // Interrupt the next ritual with a hit.
        assertTrue(run(engine, brain, 120f) { brain.special == BossBrain.Special.HEAL })
        val before = engine.foe.hp
        engine.foe.hp -= 5f // a hit lands during the ritual
        run(engine, brain, 2.5f) { brain.special == null }
        assertTrue("ritual broken", engine.foe.hp < before)
    }

    @Test
    fun dragonPhases() {
        val (engine, brain) = setup(Boss.DRAGON)
        assertEquals(1, brain.dragonPhase)
        assertEquals(listOf(BossBrain.PHASE2, BossBrain.PHASE3), brain.phaseMarkers)
        // Phase 1: fire breath, blocked by a shield.
        assertTrue(run(engine, brain, 12f) { brain.special == BossBrain.Special.BREATH })
        assertTrue(run(engine, brain, 2f) { engine.projectiles.any { it.kind == ShotKind.BREATH } })
        engine.castLocal(Spell.SHIELD, true)
        var outcome: Outcome? = null
        run(engine, brain, 1.5f) {
            outcome = engine.events.filterIsInstance<GameEvent.Impact>().firstOrNull { it.p.kind == ShotKind.BREATH }?.outcome
            engine.events.clear()
            outcome != null
        }
        assertEquals(Outcome.BLOCK, outcome)

        // Phase 2: takes off; only lightning hits while flying.
        engine.foe.hp = engine.foe.maxHp * 0.6f
        assertTrue(run(engine, brain, 5f) { brain.flying })
        assertEquals(2, brain.dragonPhase)
        engine.me.cooldowns.fill(0f)
        engine.castLocal(Spell.FIREBALL, true)
        outcome = null
        run(engine, brain, 2f) {
            outcome = engine.events.filterIsInstance<GameEvent.Impact>().firstOrNull { it.target == Side.FOE && it.p.spell == Spell.FIREBALL }?.outcome
            engine.events.clear()
            outcome != null || !brain.flying
        }
        if (brain.flying || outcome != null) assertEquals(Outcome.MISS, outcome)
        // It dives, then lands for a while.
        assertTrue(run(engine, brain, 15f) { engine.projectiles.any { it.kind == ShotKind.DIVE } })
        assertTrue(run(engine, brain, 3f) { !brain.flying })

        // Phase 3 below 30%: enraged.
        engine.foe.hp = engine.foe.maxHp * 0.25f
        run(engine, brain, 0.5f)
        assertEquals(3, brain.dragonPhase)
        assertTrue(brain.enraged)
        assertTrue(run(engine, brain, 4f) { !brain.flying })
    }

    @Test
    fun bossLinesExistForEveryMoment() {
        for (b in Boss.entries) for (m in AiLines.Moment.entries) {
            if (m.name in setOf("START", "HIT_YOU", "GOT_HIT", "BLOCKED", "LOW_HP", "WIN", "LOSE")) {
                assertTrue("$b $m", BossLines.pick(b, m).isNotBlank())
            }
        }
    }

    // ------------------------------------------------------------------
    // Campaign structure
    // ------------------------------------------------------------------

    @Test
    fun chaptersHaveSixBossesEndingWithAFinal() {
        for (c in Chapter.entries) {
            val bs = c.bosses
            if (bs.isEmpty()) continue
            assertEquals("${c.name} has 6 bosses", Boss.BOSSES_PER_CHAPTER, bs.size)
            assertTrue(bs.last().isFinal)
            assertEquals(c, bs.last().chapter)
            assertTrue("${c.name} final has the most HP", bs.last().maxHp == bs.maxOf { it.maxHp })
        }
        // The first six bosses (old saves) keep their place.
        assertEquals(Boss.DRAGON, Chapter.ELEMENTS.finalBoss)
        assertEquals(5, Boss.DRAGON.ordinal)
    }

    @Test
    fun starsFromHpAndTime() {
        val b = Boss.SHADOW_THIEF
        assertEquals(3, b.stars(0.8f, b.parSeconds - 1f))
        assertEquals(2, b.stars(0.8f, b.parSeconds * 1.5f))
        assertEquals(2, b.stars(0.2f, b.parSeconds))
        assertEquals(1, b.stars(0.1f, b.parSeconds * 2f))
        assertEquals("easy mode gives at most 2", 2, b.stars(1f, 1f, BossDifficulty.EASY))
    }

    @Test
    fun easyModeLowersHpAndDamage() {
        val engine = DuelEngine(Wizard("me", 0, 0, 10), Wizard("b", 0, 0, 10))
        BossBrain(engine, Boss.VAMPIRE, BossDifficulty.EASY)
        assertEquals(Boss.VAMPIRE.maxHp * 0.7f, engine.foe.maxHp, 0.01f)
    }

    @Test
    fun bossesPayManaForAttacks() {
        val (engine, brain) = setup(Boss.FIRE_APPRENTICE)
        assertEquals(BossBrain.BOSS_MANA, engine.foe.maxMana, 0.01f)
        engine.foe.mana = 0f
        engine.foe.manaRegen = 0f
        run(engine, brain, 10f)
        assertTrue("no mana, no fireballs", engine.projectiles.none { it.from == Side.FOE })
        engine.foe.manaRegen = BossBrain.BOSS_MANA_REGEN
        assertTrue(run(engine, brain, 10f) { engine.projectiles.any { it.from == Side.FOE } })
    }

    @Test
    fun hintShowsWhenStruggling() {
        val (engine, brain) = setup(Boss.BAT_KING)
        assertTrue(run(engine, brain, 60f) { brain.warning == Boss.BAT_KING.hint })
    }

    // ------------------------------------------------------------------
    // Chapter 2 mechanics
    // ------------------------------------------------------------------

    /** Lets a projectile of [side] land and returns its impact. */
    private fun impactOf(engine: DuelEngine, brain: BossBrain, seconds: Float, pred: (GameEvent.Impact) -> Boolean): GameEvent.Impact? {
        var hit: GameEvent.Impact? = null
        run(engine, brain, seconds, god = false) {
            hit = engine.events.filterIsInstance<GameEvent.Impact>().firstOrNull(pred)
            engine.events.clear()
            hit != null
        }
        return hit
    }

    @Test
    fun shadowThiefStealsManaWithDaggers() {
        val (engine, brain) = setup(Boss.SHADOW_THIEF)
        assertTrue(run(engine, brain, 8f) { engine.projectiles.any { it.kind == ShotKind.DAGGER } })
        engine.me.mana = 80f
        engine.me.manaRegen = 0f
        engine.foe.mana = 0f
        engine.foe.manaRegen = 0f
        val hit = impactOf(engine, brain, 3f) { it.p.kind == ShotKind.DAGGER && it.target == Side.ME }
        assertEquals(Outcome.HIT, hit!!.outcome)
        assertEquals(80f - ShadowThiefMech.STEAL, engine.me.mana, 0.5f)
        assertTrue("he keeps it", engine.foe.mana >= ShadowThiefMech.STEAL - 0.5f)
    }

    @Test
    fun puppeteerCopiesSpellsWhileTheStringsHold() {
        val (engine, brain) = setup(Boss.PUPPETEER)
        assertTrue(run(engine, brain, 12f) { brain.special == BossBrain.Special.PUPPET })
        assertNotNull(brain.warning)
        assertTrue(run(engine, brain, 2f) { brain.visuals.strings > 0f })
        engine.projectiles.clear()
        engine.castLocal(Spell.FIREBALL, true)
        assertTrue("copied back at me", run(engine, brain, 1f) { engine.projectiles.any { it.from == Side.FOE && it.spell == Spell.FIREBALL } })
        // After the strings, nothing is copied.
        assertTrue(run(engine, brain, 4f) { brain.visuals.strings <= 0f })
        engine.projectiles.clear()
        engine.me.cooldowns.fill(0f)
        engine.castLocal(Spell.ICE, true)
        run(engine, brain, 0.6f)
        assertTrue(engine.projectiles.none { it.from == Side.FOE && it.spell == Spell.ICE && it.t < 0.6f && it.baseDamage > 7f })
    }

    @Test
    fun illusionistFakesShatterAndOnlyTheRealOneIsHurt() {
        val (engine, brain) = setup(Boss.ILLUSIONIST)
        assertTrue(run(engine, brain, 3f) { brain.figures.size == 3 })
        val fake = brain.figures.first { !it.real }
        engine.projectiles.clear()
        val hp = engine.foe.hp
        engine.foe.shield = 0f
        engine.castLocal(Spell.LIGHTNING, true, lane = fake.lane)
        val miss = impactOf(engine, brain, 1.5f) { it.target == Side.FOE }
        assertEquals(Outcome.MISS, miss!!.outcome)
        assertFalse(fake.alive)
        assertEquals(hp, engine.foe.hp, 0.01f)
        engine.me.cooldowns.fill(0f)
        engine.foe.shield = 0f; engine.foe.vortex = 0f
        engine.castLocal(Spell.LIGHTNING, true, lane = brain.realLane)
        val hit = impactOf(engine, brain, 1.5f) { it.target == Side.FOE }
        assertTrue(hit!!.outcome == Outcome.HIT || hit.outcome == Outcome.PIERCE || hit.outcome == Outcome.BLOCK)
        assertTrue("the real one shimmers", run(engine, brain, 4f) { brain.figures.any { it.real && it.shimmer > 0.5f } })
    }

    @Test
    fun vampireHealsFromHitsAndFearsFire() {
        val (engine, brain) = setup(Boss.VAMPIRE)
        val mech = brain.mech as VampireMech
        val fire = Projectile(1, Spell.FIREBALL, Side.ME, 1f, 1f, 0f, false)
        assertEquals(14f * VampireMech.FIRE_K, mech.damageToBoss(fire, 14f), 0.01f)
        val ice = Projectile(3, Spell.ICE, Side.ME, 1f, 1f, 0f, false)
        assertEquals(9f, mech.damageToBoss(ice, 9f), 0.01f)
        engine.foe.hp = 200f
        assertTrue(run(engine, brain, 8f) { engine.projectiles.any { it.from == Side.FOE } })
        val before = engine.foe.hp
        val hit = impactOf(engine, brain, 3f) { it.target == Side.ME && it.damage > 0f }
        assertTrue("healed from the bite", engine.foe.hp > before + hit!!.damage * VampireMech.LIFESTEAL * 0.9f - 0.01f)
    }

    @Test
    fun batsLatchOnAndLightningScaresThemOff() {
        val (engine, brain) = setup(Boss.BAT_KING)
        assertTrue(run(engine, brain, 10f) { engine.projectiles.any { it.kind == ShotKind.BAT } })
        assertTrue(run(engine, brain, 4f) { brain.visuals.bats > 0 })
        val hp = engine.me.hp
        engine.me.hp = 100f
        run(engine, brain, 2.1f, god = false) { false }
        assertTrue("they drain", engine.me.hp < 100f || hp < 100f)
        engine.me.cooldowns.fill(0f); engine.me.mana = 100f
        engine.castLocal(Spell.LIGHTNING, true)
        assertEquals(0, brain.visuals.bats)
        assertTrue(engine.projectiles.none { it.kind == ShotKind.BAT })
    }

    @Test
    fun shadowLordPhases() {
        val (engine, brain) = setup(Boss.SHADOW_LORD)
        assertEquals(1, brain.phase)
        assertTrue("darkness", run(engine, brain, 3f) { brain.visuals.darkness > 0.8f })
        engine.foe.hp = engine.foe.maxHp * 0.6f
        run(engine, brain, 0.5f)
        assertEquals(2, brain.phase)
        assertEquals(3, brain.figures.size)
        assertTrue(run(engine, brain, 3f) { brain.visuals.darkness < 0.2f })
        engine.foe.hp = engine.foe.maxHp * 0.3f
        run(engine, brain, 0.5f)
        assertEquals(3, brain.phase)
        assertTrue(brain.figures.isEmpty())
        assertTrue(run(engine, brain, 8f) { brain.special == BossBrain.Special.GRAB })
        assertNotNull(brain.warning)
        // A spell in mid-air when the hands close is thrown back.
        assertTrue(run(engine, brain, 3f) { brain.charge > 0.75f })
        engine.projectiles.clear()
        engine.me.cooldowns.fill(0f)
        engine.castLocal(Spell.FIREBALL, true)
        val id = engine.projectiles.first { it.from == Side.ME }.id
        engine.projectiles.first { it.id == id }.t = 0.6f
        assertTrue(run(engine, brain, 1f) { brain.special == null })
        assertTrue("stolen", engine.projectiles.none { it.id == id } && engine.projectiles.any { it.from == Side.FOE && it.reflected })
    }

    // ------------------------------------------------------------------
    // Chapter 3-4 mechanics
    // ------------------------------------------------------------------

    private fun proj(id: Int, spell: Spell, lane: Float = 0f) = Projectile(id, spell, Side.ME, 1f, 1f, 0f, false).also { it.lane = lane }

    @Test
    fun snowGiantPerfectBlockStunsAndEarlyBlockCracks() {
        val (engine, brain) = setup(Boss.SNOW_GIANT)
        assertTrue(run(engine, brain, 12f) { brain.special == BossBrain.Special.AVALANCHE })
        assertNotNull(brain.warning)
        assertTrue(run(engine, brain, 3f) { engine.projectiles.any { it.kind == ShotKind.AVALANCHE } })
        val ava = engine.projectiles.first { it.kind == ShotKind.AVALANCHE }
        // Shield right before the impact: a perfect block.
        run(engine, brain, (ava.duration - ava.t - 0.3f).coerceAtLeast(0f))
        engine.me.cooldowns.fill(0f)
        engine.castLocal(Spell.SHIELD, true)
        assertTrue(run(engine, brain, 1f) { brain.visuals.stagger > 0f })
        val mech = brain.mech as SnowGiantMech
        assertEquals(10f * SnowGiantMech.STAGGER_K, mech.damageToBoss(proj(1, Spell.FIREBALL), 10f), 0.01f)
        // An early shield lets half of an avalanche through.
        val p = Projectile(99, Spell.FIREBALL, Side.FOE, 1f, 1f, 0f, false, baseDamage = 24f, kind = ShotKind.AVALANCHE)
        engine.me.hp = 100f
        brain.visuals.stagger = 0f
        run(engine, brain, 1.5f, god = false)
        val before = engine.me.hp
        mech.onPlayerDamaged(p, 0f, Outcome.BLOCK)
        assertEquals(before - SnowGiantMech.AVALANCHE_DAMAGE * SnowGiantMech.EARLY_PIERCE, engine.me.hp, 0.5f)
    }

    @Test
    fun stormWindPushesSpellsAside() {
        val (engine, brain) = setup(Boss.STORM_SPIRIT)
        assertTrue(brain.mech!!.freeAim)
        assertTrue(run(engine, brain, 8f) { brain.special == BossBrain.Special.GUST })
        assertNotNull(brain.warning)
        assertTrue(run(engine, brain, 3f) { kotlin.math.abs(brain.visuals.wind) > 0.9f })
        val dir = brain.visuals.wind
        engine.projectiles.clear()
        engine.foe.shield = 0f; engine.foe.vortex = 0f
        engine.castLocal(Spell.ICE, true)
        val miss = impactOf(engine, brain, 2f) { it.target == Side.FOE }
        assertEquals("a centered ice spike is blown away", Outcome.MISS, miss!!.outcome)
        // Aiming upwind lets the wind carry it in.
        engine.me.cooldowns.fill(0f); engine.me.mana = 100f
        engine.foe.shield = 0f; engine.foe.vortex = 0f
        engine.castLocal(Spell.ICE, true, lane = -dir * StormSpiritMech.WIND_SPEED * Spell.ICE.travelTime)
        val hit = impactOf(engine, brain, 2f) { it.target == Side.FOE }
        assertTrue(hit!!.outcome != Outcome.MISS)
    }

    @Test
    fun frostWolfBitesThriceUnlessChilled() {
        val (engine, brain) = setup(Boss.FROST_WOLF)
        assertTrue(run(engine, brain, 6f) { engine.projectiles.count { it.kind == ShotKind.FANG } >= 3 })
        val mech = brain.mech as FrostWolfMech
        mech.damageToBoss(proj(1, Spell.ICE), 9f)
        assertTrue(brain.visuals.chill > 0f)
        engine.projectiles.clear()
        assertTrue(run(engine, brain, 8f) { engine.projectiles.any { it.kind == ShotKind.FANG } })
        run(engine, brain, 0.5f)
        assertEquals(2, engine.projectiles.count { it.kind == ShotKind.FANG })
    }

    @Test
    fun iceQueenFreezesTheSpellYouUseMost() {
        val (engine, brain) = setup(Boss.ICE_QUEEN)
        repeat(3) { engine.me.cooldowns.fill(0f); engine.me.mana = 100f; engine.castLocal(Spell.LIGHTNING, true) }
        assertTrue(run(engine, brain, 10f) { brain.special == BossBrain.Special.SEAL })
        assertEquals(Spell.LIGHTNING, (brain.mech as IceQueenMech).target)
        assertTrue(brain.warning!!.contains(Spell.LIGHTNING.hebrewName))
        val hit = impactOf(engine, brain, 4f) { it.p.kind == ShotKind.FROST_ORB }
        assertEquals(Outcome.HIT, hit!!.outcome)
        assertTrue(engine.me.isSealed(Spell.LIGHTNING))
        engine.me.cooldowns.fill(0f); engine.me.mana = 100f
        assertEquals(CastFail.SEALED, engine.castLocal(Spell.LIGHTNING, true))
        assertNull(engine.castLocal(Spell.FIREBALL, true))
        run(engine, brain, IceQueenMech.SEAL_TIME + 0.1f)
        assertFalse(engine.me.isSealed(Spell.LIGHTNING))
    }

    @Test
    fun iceGolemOnlyFearsFire() {
        val (engine, brain) = setup(Boss.ICE_GOLEM)
        val mech = brain.mech as IceGolemMech
        assertEquals(10f * IceGolemMech.ARMOR_K, mech.damageToBoss(proj(1, Spell.ICE), 10f), 0.01f)
        assertEquals(10f * IceGolemMech.ARMOR_K, mech.damageToBoss(proj(2, Spell.LIGHTNING), 10f), 0.01f)
        assertEquals(10f * IceGolemMech.FIRE_K, mech.damageToBoss(proj(3, Spell.FIREBALL), 10f), 0.01f)
        assertEquals(10f * IceGolemMech.FIRE_K, mech.damageToBoss(proj(4, Spell.METEOR), 10f), 0.01f)
        assertTrue(run(engine, brain, 15f) { brain.special == BossBrain.Special.THAW })
        mech.damageToBoss(proj(5, Spell.FIREBALL), 10f)
        assertNull("fire breaks the re-freeze", brain.special)
    }

    @Test
    fun krakenTentaclesGuardTheBody() {
        val (engine, brain) = setup(Boss.FROZEN_KRAKEN)
        run(engine, brain, 0.2f)
        assertEquals(2, brain.visuals.tentacles.size)
        assertEquals(1, brain.phase)
        val mech = brain.mech!!
        assertEquals(Outcome.MISS, mech.onPlayerHit(proj(1, Spell.FIREBALL, 0f)))
        assertNull(mech.onPlayerHit(proj(2, Spell.FIREBALL, -1f)))
        // Destroy both tentacles: the body is exposed (phase 2).
        for (t in brain.visuals.tentacles.toList()) {
            val dealt = mech.damageToBoss(proj(3, Spell.FIREBALL, t.lane), 1000f)
            engine.foe.hp -= dealt
        }
        run(engine, brain, 0.3f)
        assertEquals(2, brain.phase)
        assertEquals(KrakenMech.P2, engine.foe.hp / engine.foe.maxHp, 0.02f)
        assertNull(mech.onPlayerHit(proj(4, Spell.FIREBALL, 0f)))
        engine.foe.hp = engine.foe.maxHp * 0.3f
        run(engine, brain, 0.3f)
        assertEquals(3, brain.phase)
        assertEquals(2, brain.visuals.tentacles.count { it.alive })
        assertEquals(Outcome.MISS, mech.onPlayerHit(proj(5, Spell.FIREBALL, 0f)))
    }

    @Test
    fun sandstormHidesSpellsUntilClose() {
        val (engine, brain) = setup(Boss.SAND_GUARDIAN)
        assertTrue(run(engine, brain, 14f) { brain.visuals.sand > 0.95f })
        val far = Projectile(1, Spell.FIREBALL, Side.FOE, 1f, 1f, 0f, false).also { it.t = 0.2f }
        val near = Projectile(2, Spell.FIREBALL, Side.FOE, 1f, 1f, 0f, false).also { it.t = 0.9f }
        assertTrue(brain.mech!!.shotAlpha(far) < 0.1f)
        assertTrue(brain.mech!!.shotAlpha(near) > 0.9f)
    }

    @Test
    fun mirrorDemonThrowsBackRepeatedSpells() {
        val (engine, brain) = setup(Boss.MIRROR_DEMON)
        engine.castLocal(Spell.FIREBALL, true)
        assertEquals(listOf(Spell.FIREBALL), brain.visuals.mirrorSpells)
        val first = engine.projectiles.first { it.from == Side.ME }
        assertNull(brain.mech!!.onPlayerHit(first))
        engine.me.cooldowns.fill(0f); engine.me.mana = 100f
        engine.castLocal(Spell.FIREBALL, true)
        val second = engine.projectiles.last { it.from == Side.ME }
        assertEquals(Outcome.REFLECT, brain.mech!!.onPlayerHit(second))
        engine.me.cooldowns.fill(0f); engine.me.mana = 100f
        engine.castLocal(Spell.ICE, true)
        assertNull(brain.mech!!.onPlayerHit(engine.projectiles.last { it.from == Side.ME }))
        // Below half HP he remembers two.
        engine.foe.hp = engine.foe.maxHp * 0.4f
        run(engine, brain, 0.2f)
        assertEquals(2, brain.visuals.mirrorSpells.size)
    }

    @Test
    fun timeWizardRewindsUnlessIceHitsHim() {
        val (engine, brain) = setup(Boss.TIME_WIZARD)
        assertTrue(run(engine, brain, 12f) { brain.special == BossBrain.Special.REWIND })
        engine.foe.hp = engine.foe.maxHp - 80f
        assertTrue(run(engine, brain, 4f) { brain.special == null })
        assertEquals("back to full", engine.foe.maxHp, engine.foe.hp, 1f)
        // Ice during the ritual freezes the clock.
        assertTrue(run(engine, brain, 16f) { brain.special == BossBrain.Special.REWIND })
        engine.foe.hp = engine.foe.maxHp - 80f
        val hp = engine.foe.hp
        brain.mech!!.damageToBoss(proj(1, Spell.ICE), 0f)
        assertNull(brain.special)
        run(engine, brain, 3f)
        assertTrue(engine.foe.hp <= hp + 0.01f)
    }

    @Test
    fun mummyRisesOnce() {
        val (engine, brain) = setup(Boss.MUMMY)
        engine.foe.hp = 1f
        engine.damageBoss(5f)
        run(engine, brain, 0.1f)
        assertEquals(Phase.FIGHT, engine.phase.value)
        assertEquals(MummyMech.REVIVE_HP, engine.foe.hp / engine.foe.maxHp, 0.01f)
        assertTrue(brain.visuals.revived)
        assertEquals(2, brain.phase)
        engine.foe.hp = 1f
        engine.damageBoss(5f)
        run(engine, brain, 0.1f)
        assertTrue(engine.phase.value == Phase.KO || engine.phase.value == Phase.OVER)
    }

    @Test
    fun scorpionPoisonGrowsUntilYouHeal() {
        val (engine, brain) = setup(Boss.GIANT_SCORPION)
        assertTrue(run(engine, brain, 10f) { brain.special == BossBrain.Special.STING })
        val hit = impactOf(engine, brain, 4f) { it.p.kind == ShotKind.STINGER }
        assertEquals(Outcome.HIT, hit!!.outcome)
        assertTrue(engine.me.poison > 0f)
        val dps = engine.me.poisonDps
        ScorpionMech.poisonPlayer(engine, brain)
        assertTrue("stronger", engine.me.poisonDps > dps)
        engine.me.hp = 50f
        engine.me.cooldowns.fill(0f); engine.me.mana = 100f
        engine.castLocal(Spell.HEAL, true)
        assertEquals(0f, engine.me.poison, 0.01f)
    }

    @Test
    fun pharaohPhasesAndTimeSlow() {
        val (engine, brain) = setup(Boss.PHARAOH)
        assertTrue(run(engine, brain, 12f) { brain.special == BossBrain.Special.SUNBEAM })
        engine.foe.hp = engine.foe.maxHp * 0.6f
        run(engine, brain, 0.2f)
        assertEquals(2, brain.phase)
        assertTrue(run(engine, brain, 12f) { brain.visuals.sand > 0.9f })
        engine.foe.hp = engine.foe.maxHp * 0.3f
        run(engine, brain, 0.2f)
        assertEquals(3, brain.phase)
        assertTrue(run(engine, brain, 8f) { brain.visuals.timeSlow > 0.9f })
        assertTrue(engine.me.slow > 0f)
        engine.me.cooldowns.fill(0f); engine.me.mana = 100f
        engine.castLocal(Spell.FIREBALL, true)
        run(engine, brain, 0.1f)
        assertTrue("my spells crawl", engine.projectiles.first { it.from == Side.ME }.slowFor > 0f)
        brain.mech!!.damageToBoss(proj(1, Spell.ICE), 5f)
        assertTrue(run(engine, brain, 1f) { brain.visuals.timeSlow < 0.1f })
    }

    // ------------------------------------------------------------------
    // Chapter 5 mechanics
    // ------------------------------------------------------------------

    private fun castNow(engine: DuelEngine, s: Spell) {
        engine.me.cooldowns.fill(0f); engine.me.mana = 100f
        engine.castLocal(s, true)
    }

    @Test
    fun lavaBurnsUnlessYouKeepCasting() {
        val (engine, brain) = setup(Boss.LAVA_DEMON)
        brain.visuals.heat = 0.95f
        engine.me.hp = 100f
        // Only the lava hurts here: no boss spells in the air.
        brain.delayAttack(5f)
        run(engine, brain, 1.2f, god = false)
        assertTrue("the lava burns", engine.me.hp < 100f)
        val heat = brain.visuals.heat
        castNow(engine, Spell.SHIELD)
        assertEquals(heat - LavaDemonMech.COOL_PER_CAST, brain.visuals.heat, 0.02f)
        // It heats up again on its own.
        brain.visuals.heat = 0f
        run(engine, brain, 3f)
        assertTrue(brain.visuals.heat > 0.25f)
    }

    @Test
    fun twinsRiseAgainUnlessBothFallWithinTenSeconds() {
        val (engine, brain) = setup(Boss.TWINS)
        val m = brain.mech as TwinsMech
        assertEquals(engine.foe.maxHp / 2f, m.hp[0], 0.01f)
        assertEquals(2, brain.figures.size)
        // Kill the fire twin with a spell drawn over it.
        val p = proj(1, Spell.FIREBALL, TwinsMech.LANES[0])
        assertNull(m.onPlayerHit(p))
        val dealt = m.damageToBoss(p, 999f)
        assertEquals(engine.foe.maxHp / 2f, dealt, 0.01f)
        engine.foe.hp -= dealt
        run(engine, brain, 0.1f)
        assertFalse(m.alive(0))
        assertTrue(m.window > 9f)
        // A spell drawn over the fallen twin misses.
        assertEquals(Outcome.MISS, m.onPlayerHit(proj(2, Spell.FIREBALL, TwinsMech.LANES[0])))
        // Ten seconds later it rises with 30%.
        assertTrue(run(engine, brain, 11f) { m.alive(0) })
        assertEquals(m.max[0] * TwinsMech.REVIVE_HP, m.hp[0], 0.5f)
        assertEquals(m.hp[0] + m.hp[1], engine.foe.hp, 0.5f)
        // Damage that isn't a spell (burns) is shared between the living twins.
        engine.damageBoss(10f)
        run(engine, brain, 0.05f)
        assertEquals(m.hp[0] + m.hp[1], engine.foe.hp, 0.5f)
        // Both fall within the window: the fight is won.
        engine.foe.hp -= m.damageToBoss(proj(3, Spell.FIREBALL, TwinsMech.LANES[0]), 999f)
        run(engine, brain, 0.1f)
        engine.damageBoss(m.hp[1] + 1f)
        run(engine, brain, 0.1f)
        assertTrue(engine.phase.value == Phase.KO || engine.phase.value == Phase.OVER)
    }

    @Test
    fun mimicCopiesYourLastSpell() {
        val (engine, brain) = setup(Boss.SPELL_MIMIC)
        castNow(engine, Spell.ICE)
        assertTrue(run(engine, brain, 8f) { engine.foe.drawing != null })
        assertEquals(Spell.ICE, engine.foe.drawing)
        assertEquals(listOf(Spell.ICE), brain.visuals.mimic)
        // Heal last: he heals too.
        run(engine, brain, 1f)
        castNow(engine, Spell.HEAL)
        engine.foe.hp = 100f
        engine.foe.mana = 150f
        assertTrue(run(engine, brain, 8f) { engine.foe.hp > 105f })
        // Below half HP he copies your last two spells.
        engine.foe.hp = engine.foe.maxHp * 0.4f
        castNow(engine, Spell.FIREBALL)
        run(engine, brain, 0.1f)
        assertEquals(listOf(Spell.FIREBALL, Spell.HEAL), brain.visuals.mimic)
    }

    @Test
    fun prophetDodgesYourFavouriteSpell() {
        val (engine, brain) = setup(Boss.BLIND_PROPHET)
        val m = brain.mech!!
        repeat(3) { castNow(engine, Spell.FIREBALL); run(engine, brain, 0.4f) }
        assertEquals(Spell.FIREBALL, brain.visuals.foreseen)
        castNow(engine, Spell.FIREBALL)
        val fire = engine.projectiles.last { it.from == Side.ME && it.spell == Spell.FIREBALL }
        assertEquals(Outcome.MISS, m.onPlayerHit(fire))
        // A different spell gets through.
        run(engine, brain, 2f)
        castNow(engine, Spell.LIGHTNING)
        val bolt = engine.projectiles.last { it.from == Side.ME && it.spell == Spell.LIGHTNING }
        assertNull(m.onPlayerHit(bolt))
    }

    @Test
    fun deathKnightArmorOnlyYieldsToCombos() {
        val (engine, brain) = setup(Boss.DEATH_KNIGHT)
        val m = brain.mech!!
        assertEquals(10f * DeathKnightMech.ARMOR_K, m.damageToBoss(proj(1, Spell.FIREBALL), 10f), 0.01f)
        val dual = Projectile(2, Spell.FIREBALL, Side.ME, 1.5f, 1f, 0f, false, partner = Spell.ICE, dual = true)
        assertEquals(10f, m.damageToBoss(dual, 10f), 0.01f)
        // Fire then ice quickly: a combo, which cracks the armor.
        castNow(engine, Spell.FIREBALL)
        run(engine, brain, 0.5f)
        castNow(engine, Spell.ICE)
        assertTrue(brain.visuals.crack > 0f)
        assertEquals(10f, m.damageToBoss(proj(3, Spell.LIGHTNING), 10f), 0.01f)
        run(engine, brain, DeathKnightMech.CRACK_TIME + 0.2f)
        assertEquals(10f * DeathKnightMech.ARMOR_K, m.damageToBoss(proj(4, Spell.LIGHTNING), 10f), 0.01f)
    }

    @Test
    fun chaosGodHasFourPhasesOfEarlierFinals() {
        val (engine, brain) = setup(Boss.CHAOS_GOD)
        val m = brain.mech!!
        assertEquals(4, Boss.CHAOS_GOD.phases)
        // 1: the dragon's flight - only lightning hits him in the air.
        assertTrue(run(engine, brain, 20f) { brain.flying })
        assertEquals(Outcome.MISS, m.onPlayerHit(proj(1, Spell.FIREBALL)))
        assertNull(m.onPlayerHit(proj(2, Spell.LIGHTNING)))
        // 2: darkness and three copies.
        engine.foe.hp = engine.foe.maxHp * 0.7f
        run(engine, brain, 2f)
        assertEquals(2, brain.phase)
        assertEquals(3, brain.figures.size)
        assertTrue(brain.visuals.darkness > 0.5f)
        // 3: tentacles guard the body.
        engine.foe.hp = engine.foe.maxHp * 0.45f
        run(engine, brain, 0.5f)
        assertEquals(3, brain.phase)
        assertEquals(2, brain.visuals.tentacles.count { it.alive })
        assertEquals(Outcome.MISS, m.onPlayerHit(proj(3, Spell.FIREBALL, 0f)))
        val t = brain.visuals.tentacles.first()
        assertNull(m.onPlayerHit(proj(4, Spell.FIREBALL, t.lane)))
        // 4: slowed time, broken by ice.
        brain.visuals.tentacles.forEach { it.hp = 0f }
        engine.foe.hp = engine.foe.maxHp * 0.2f
        run(engine, brain, 0.2f)
        assertEquals(4, brain.phase)
        assertTrue(run(engine, brain, 10f) { brain.visuals.timeSlow > 0.9f })
        m.damageToBoss(proj(5, Spell.ICE), 5f)
        assertTrue(run(engine, brain, 1f) { brain.visuals.timeSlow < 0.1f })
        // The cinematic finish lasts longer than a normal knockout.
        assertTrue(engine.koSeconds > DuelEngine.KO_SECONDS)
    }
}
