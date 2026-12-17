package com.spellcast.duel.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComboTest {
    private fun wizard(name: String) = Wizard(name, 0, 0, 30)

    private fun fight(): DuelEngine {
        val e = DuelEngine(wizard("me"), wizard("foe"))
        while (e.phase.value != Phase.FIGHT) e.update(0.1f)
        return e
    }

    private fun DuelEngine.run(seconds: Float) { repeat((seconds * 60).toInt()) { update(1f / 60f) } }
    private fun DuelEngine.refill() { me.mana = 100f; foe.mana = 100f }

    @Test
    fun pairsAreDetected() {
        assertEquals(Combo.STEAM, Combo.of(Spell.ICE, Spell.FIREBALL))
        assertEquals(Combo.SANCTUARY, Combo.of(Spell.SHIELD, Spell.HEAL))
        assertNull("same spell twice is not a combo", Combo.of(Spell.ICE, Spell.ICE))
        assertEquals(Combo.STARFALL, Combo.of(Spell.METEOR, Spell.HEAL))
        for (c in Combo.entries) assertEquals(c, Combo.byCode(c.code))
    }

    @Test
    fun steamCoversTheOpponent() {
        val e = fight(); e.refill()
        e.castLocal(Spell.FIREBALL, true)
        e.run(0.3f)
        e.castLocal(Spell.ICE, true)
        val cast = e.events.filterIsInstance<GameEvent.Cast>().last()
        assertEquals(Combo.STEAM, cast.named)
        assertEquals(Combo.STEAM_TIME, e.foe.steam, 0.01f)
        e.run(3.1f)
        assertEquals(0f, e.foe.steam, 0.01f)
    }

    @Test
    fun iceThenLightningShatters() {
        val e = fight(); e.refill()
        e.castLocal(Spell.ICE, true)
        e.run(0.2f)
        e.castLocal(Spell.LIGHTNING, true)
        e.run(2.5f)
        val impacts = e.events.filterIsInstance<GameEvent.Impact>()
        val bolt = impacts.first { it.p.spell == Spell.LIGHTNING }
        assertTrue("lightning should land after the ice and shatter: ${impacts.map { it.p.spell to it.damage }}", bolt.shatter)
        val k = 1f + Combo.SHATTER_BONUS
        assertEquals(Spell.LIGHTNING.damage * k, bolt.damage, 0.01f)
        assertEquals(100f - Spell.ICE.damage - Spell.LIGHTNING.damage * k, e.foe.hp, 0.01f)
    }

    @Test
    fun firestormRainsDamage() {
        val e = fight(); e.refill()
        e.foe.hp = 100f
        e.castLocal(Spell.FIREBALL, true)
        e.run(0.2f)
        e.castLocal(Spell.LIGHTNING, true)
        assertTrue(e.foe.firestorm > 0f)
        e.run(4f)
        val ticks = e.events.filterIsInstance<GameEvent.Tick>().filter { it.side == Side.FOE && !it.heal }
        assertEquals(Combo.FIRESTORM_TIME * Combo.FIRESTORM_DPS, ticks.sumOf { it.amount.toDouble() }.toFloat(), 0.5f)
    }

    @Test
    fun mirrorWallReflectsTwo() {
        val e = fight(); e.refill()
        e.castFoe(Spell.SHIELD)
        e.run(0.2f)
        e.castFoe(Spell.VORTEX)
        assertEquals(Combo.MIRROR_CHARGES, e.foe.mirrorCharges)
        e.run(0.1f)
        e.castLocal(Spell.FIREBALL, true)
        e.run(0.1f)
        e.castLocal(Spell.ICE, true)
        e.run(1.6f)
        val reflects = e.events.filterIsInstance<GameEvent.Impact>().count { it.target == Side.FOE && it.outcome == Outcome.REFLECT }
        assertEquals(2, reflects)
        assertEquals(0, e.foe.mirrorCharges)
    }

    @Test
    fun sanctuaryHealsOverTimeAndShields() {
        val e = fight(); e.refill()
        e.me.hp = 40f
        e.castLocal(Spell.HEAL, true)
        e.run(0.2f)
        e.castLocal(Spell.SHIELD, true)
        assertTrue(e.me.shield >= Combo.SANCTUARY_TIME - 0.01f)
        e.run(4.2f)
        val expected = 40f + Spell.HEAL_AMOUNT + Combo.SANCTUARY_TIME * Combo.SANCTUARY_HPS
        assertEquals(expected, e.me.hp, 0.5f)
    }

    @Test
    fun iceAndHealIsFrozenHeart() {
        val e = fight(); e.refill()
        e.castLocal(Spell.ICE, true)
        e.run(0.2f)
        e.castLocal(Spell.HEAL, true)
        val cast = e.events.filterIsInstance<GameEvent.Cast>().last()
        assertFalse(cast.combo)
        assertEquals(Combo.FROZEN_HEART, cast.named)
    }
}

/** The 21 pairs, 6 triples, costs, cooldowns and new effects. */
class AllCombosTest {
    private fun fight(): DuelEngine {
        val e = DuelEngine(Wizard("me", 0, 0, 30), Wizard("foe", 0, 0, 30))
        while (e.phase.value != Phase.FIGHT) e.update(0.1f)
        e.me.mana = 100f; e.foe.mana = 100f
        return e
    }

    private fun DuelEngine.run(seconds: Float) { repeat((seconds * 60).toInt()) { update(1f / 60f) } }
    private fun DuelEngine.lastCast() = events.filterIsInstance<GameEvent.Cast>().last()

    /** Casts [a] then [b] with full mana before each, and returns the second cast. */
    private fun DuelEngine.pair(a: Spell, b: Spell): GameEvent.Cast {
        me.mana = 100f
        assertNull(castLocal(a, true))
        run(0.2f)
        me.mana = 100f
        assertNull(castLocal(b, true))
        return lastCast()
    }

    @Test
    fun everyPairHasItsOwnNamedCombo() {
        assertEquals(21, Combo.pairs.count { it.isClassic })
        assertEquals(6, Combo.triples.count { it.isClassic })
        assertEquals(27, Combo.entries.count { it.isClassic })
        val seen = HashSet<Combo>()
        for (x in Spell.classic) for (y in Spell.classic) {
            if (x == y) continue
            val c = Combo.of(x, y)!!
            assertEquals("order doesn't matter", c, Combo.of(y, x))
            assertTrue(c.has(x) && c.has(y))
            seen.add(c)
        }
        assertEquals(21, seen.size)
        assertEquals(Combo.ELEMENTAL_STORM, Combo.triple(Spell.LIGHTNING, Spell.ICE, Spell.FIREBALL))
        assertEquals(Combo.APOCALYPSE, Combo.triple(Spell.METEOR, Spell.VORTEX, Spell.LIGHTNING))
        assertNull(Combo.triple(Spell.FIREBALL, Spell.SHIELD, Spell.ICE))
        for (c in Combo.entries) assertTrue(c.hebrewName.isNotBlank() && c.description.isNotBlank())
    }

    @Test
    fun everyPairTriggersInADuel() {
        for (c in Combo.pairs.filter { it.isClassic }) {
            val e = fight()
            val cast = e.pair(c.spells[0], c.spells[1])
            assertEquals("${c.spells}", c, cast.named)
        }
    }

    @Test
    fun comboCostsExtraMana() {
        val e = fight()
        e.castLocal(Spell.FIREBALL, true)
        e.me.mana = 50f
        e.castLocal(Spell.ICE, true)
        assertEquals(Combo.STEAM, e.lastCast().named)
        assertEquals(50f - Spell.ICE.manaCost - Combo.Tier.REGULAR.extraMana, e.me.mana, 0.01f)
        // Strong combos cost more.
        val f = fight()
        f.castLocal(Spell.ICE, true)
        f.run(0.2f)
        f.me.mana = 100f
        f.castLocal(Spell.METEOR, true)
        assertEquals(Combo.COMET, f.lastCast().named)
        assertEquals(100f - Spell.METEOR.manaCost - Combo.Tier.STRONG.extraMana, f.me.mana, 0.01f)
    }

    @Test
    fun withoutEnoughManaTheSpellIsCastNormally() {
        val e = fight()
        e.castLocal(Spell.FIREBALL, true)
        e.me.mana = Spell.ICE.manaCost + 5f
        assertNull(e.castLocal(Spell.ICE, true))
        val cast = e.lastCast()
        assertNull(cast.named)
        assertEquals(0f, e.foe.steam, 0.001f)
        val failed = e.events.filterIsInstance<GameEvent.ComboFailed>().single()
        assertEquals(Combo.STEAM, failed.combo)
        assertEquals(ComboFail.NO_MANA, failed.reason)
        assertEquals(5f, e.me.mana, 0.01f)
    }

    @Test
    fun sameComboHasAnEightSecondCooldown() {
        val e = fight()
        assertEquals(Combo.STEAM, e.pair(Spell.FIREBALL, Spell.ICE).named)
        e.run(1f)
        assertNull(e.pair(Spell.FIREBALL, Spell.ICE).named)
        assertEquals(ComboFail.COOLDOWN, e.events.filterIsInstance<GameEvent.ComboFailed>().last().reason)
        e.run(Combo.COOLDOWN)
        assertEquals(Combo.STEAM, e.pair(Spell.FIREBALL, Spell.ICE).named)
    }

    @Test
    fun triplesAreLegendaryAndOncePerDuel() {
        val e = fight()
        e.foe.shield = 5f
        e.pair(Spell.FIREBALL, Spell.ICE)
        e.run(0.2f)
        e.me.mana = 100f
        e.castLocal(Spell.LIGHTNING, true)
        val cast = e.lastCast()
        assertEquals(Combo.ELEMENTAL_STORM, cast.named)
        assertEquals(100f - Spell.LIGHTNING.manaCost - Combo.Tier.TRIPLE.extraMana, e.me.mana, 0.01f)
        val orb = e.projectiles.single { it.kind == ShotKind.LEGENDARY }
        e.run(1.3f)
        val hit = e.events.filterIsInstance<GameEvent.Impact>().first { it.p === orb }
        assertEquals("legendary damage ignores shields", Outcome.HIT, hit.outcome)
        assertEquals(Combo.ELEMENTAL_DAMAGE, hit.damage, 0.01f)
        assertTrue(e.foe.burn > 0f)
        // Again later: only the pair combos, never the triple.
        e.run(Combo.COOLDOWN + 1f)
        e.pair(Spell.FIREBALL, Spell.ICE)
        e.run(0.2f)
        e.me.mana = 100f
        e.castLocal(Spell.LIGHTNING, true)
        assertTrue(e.lastCast().named?.isTriple != true)
    }

    @Test
    fun fortressBlocksEverythingAndCannotRepeat() {
        val e = fight()
        assertEquals(Combo.FORTRESS, e.pair(Spell.SHIELD, Spell.METEOR).named)
        assertTrue(e.me.invulnerable > 1.5f)
        val hp = e.me.hp
        e.castFoe(Spell.LIGHTNING)
        e.run(0.8f)
        assertEquals(hp, e.me.hp, 0.01f)
        e.run(Combo.COOLDOWN + 0.5f)
        assertNull(e.pair(Spell.SHIELD, Spell.METEOR).named)
        assertEquals(ComboFail.REPEAT, e.events.filterIsInstance<GameEvent.ComboFailed>().last().reason)
    }

    @Test
    fun staticBarrierStunsTheAttacker() {
        val e = fight()
        assertEquals(Combo.STATIC_BARRIER, e.pair(Spell.LIGHTNING, Spell.SHIELD).named)
        e.castFoe(Spell.FIREBALL)
        e.run(1.35f)
        assertTrue(e.foe.stun > 0f)
        e.foe.mana = 100f
        assertFalse(e.castFoe(Spell.ICE))
        e.run(1.1f)
        assertTrue(e.castFoe(Spell.ICE))
    }

    @Test
    fun flameShieldBurnsAndFrostArmorSlows() {
        val e = fight()
        e.pair(Spell.FIREBALL, Spell.SHIELD)
        e.castFoe(Spell.ICE)
        e.run(1.5f)
        assertTrue(e.foe.burn > 0f)
        val f = fight()
        f.pair(Spell.ICE, Spell.SHIELD)
        f.castFoe(Spell.FIREBALL)
        f.run(1.4f)
        assertTrue(f.foe.slow > 3f)
    }

    @Test
    fun phoenixHealsAThirdOfItsDamage() {
        val e = fight()
        e.me.hp = 40f
        assertEquals(Combo.PHOENIX, e.pair(Spell.FIREBALL, Spell.HEAL).named)
        val afterHeal = e.me.hp
        e.run(1.5f)
        val bird = e.events.filterIsInstance<GameEvent.Impact>().first { it.p.kind == ShotKind.PHOENIX }
        assertEquals(Combo.PHOENIX_DAMAGE, bird.damage, 0.01f)
        assertEquals(afterHeal + Combo.PHOENIX_DAMAGE / 3f, e.me.hp, 0.05f)
    }

    @Test
    fun comboHealsAreHalvedAboveSeventyPercent() {
        val low = fight()
        low.me.hp = 40f
        low.pair(Spell.ICE, Spell.HEAL)
        assertEquals(40f + Spell.HEAL_AMOUNT + Combo.FROZEN_HEART_HEAL, low.me.hp, 0.01f)
        val high = fight()
        high.me.hp = 60f
        high.pair(Spell.ICE, Spell.HEAL)
        assertEquals(60f + Spell.HEAL_AMOUNT + Combo.FROZEN_HEART_HEAL * Combo.HIGH_HP_HEAL, high.me.hp, 0.01f)
    }

    @Test
    fun frozenHeartCleansesEverything() {
        val e = fight()
        e.me.burn = 3f; e.me.burnDps = 3f; e.me.poison = 99f; e.me.poisonDps = 2f; e.me.slow = 3f
        e.pair(Spell.ICE, Spell.HEAL)
        assertEquals(0f, e.me.burn, 0f)
        assertEquals(0f, e.me.poison, 0f)
        assertEquals(0f, e.me.slow, 0f)
    }

    @Test
    fun blackHoleSwallowsIncomingSpells() {
        val e = fight()
        e.castFoe(Spell.FIREBALL)
        e.foe.mana = 100f
        e.castFoe(Spell.ICE)
        assertEquals(2, e.incoming(Side.ME).size)
        assertEquals(Combo.BLACK_HOLE, e.pair(Spell.VORTEX, Spell.METEOR).named)
        assertEquals(0, e.incoming(Side.ME).size)
        assertTrue(e.events.filterIsInstance<GameEvent.Effect>().count { it.fx == Fx.SWALLOWED } >= 2)
    }

    @Test
    fun meteorShowerDropsFiveMeteors() {
        val e = fight()
        assertEquals(Combo.METEOR_SHOWER, e.pair(Spell.FIREBALL, Spell.METEOR).named)
        assertTrue("the big meteor is replaced", e.projectiles.none { it.spell == Spell.METEOR && it.kind == ShotKind.NORMAL })
        e.run(4.5f)
        val shower = e.events.filterIsInstance<GameEvent.Impact>().filter { it.p.kind == ShotKind.SHOWER }
        assertEquals(Combo.SHOWER_COUNT, shower.size)
        val total = shower.sumOf { it.damage.toDouble() }.toFloat()
        assertTrue("slightly more than one meteor", total > Spell.METEOR.damage && total < Spell.METEOR.damage * 1.4f)
    }

    @Test
    fun cometFreezesAndThunderStarStuns() {
        val e = fight()
        e.pair(Spell.METEOR, Spell.ICE)
        e.run(2.2f)
        assertTrue(e.foe.frozen > 0f)
        val f = fight()
        f.pair(Spell.LIGHTNING, Spell.METEOR)
        f.run(2.2f)
        assertTrue(f.foe.stun > 0f)
    }

    @Test
    fun adrenalineShortensCooldowns() {
        val e = fight()
        e.pair(Spell.LIGHTNING, Spell.HEAL)
        assertTrue(e.me.adrenaline > 0f)
        e.me.mana = 100f
        e.castLocal(Spell.FIREBALL, true)
        assertEquals(Spell.FIREBALL.cooldown * Combo.ADRENALINE_COOLDOWN, e.me.cooldowns[Spell.FIREBALL.id], 0.01f)
    }

    @Test
    fun blizzardSlowsEnemyShotsAndIceAgeFreezesThem() {
        val e = fight()
        e.castFoe(Spell.FIREBALL)
        e.pair(Spell.ICE, Spell.VORTEX)
        val shot = e.incoming(Side.ME).single()
        val t = shot.t
        e.run(0.5f)
        assertEquals(t + 0.25f, shot.t, 0.03f)
    }

    @Test
    fun lifeDrainStopsAtAShield() {
        val e = fight()
        e.me.hp = 50f
        e.pair(Spell.VORTEX, Spell.HEAL)
        assertTrue(e.me.drain > 0f)
        e.run(1.1f)
        val drained = e.events.filterIsInstance<GameEvent.Tick>().count { it.kind == TickKind.DRAIN && !it.heal }
        assertTrue(drained >= 2)
        e.foe.shield = 2f
        e.run(0.6f)
        assertEquals(0f, e.me.drain, 0.001f)
        assertTrue(e.events.any { it is GameEvent.Effect && it.fx == Fx.DRAIN_BROKEN })
    }

    @Test
    fun stunnedWizardsCannotCast() {
        val e = fight()
        e.me.stun = 1f
        assertEquals(CastFail.STUNNED, e.castLocal(Spell.FIREBALL, true))
    }

    @Test
    fun rebirthRestoresToHalfWhenLow() {
        val e = fight()
        e.me.hp = 20f
        e.pair(Spell.FIREBALL, Spell.HEAL)
        e.run(0.2f)
        e.me.hp = 20f
        e.me.maxMana = 200f
        e.me.mana = 200f
        e.castLocal(Spell.METEOR, true)
        assertEquals(Combo.REBIRTH, e.lastCast().named)
        assertEquals(50f, e.me.hp, 0.01f)
    }

    @Test
    fun meteorCostsSeventyMana() {
        val e = fight()
        e.me.mana = Spell.METEOR.manaCost
        assertNull(e.castLocal(Spell.METEOR, true))
        assertEquals(0f, e.me.mana, 0.01f)
    }

    @Test
    fun hostValidatesTheGuestsCombos() {
        val net = object : DuelNet {
            override val isHost = true
            override fun sendCast(projId: Int, spell: Spell, partner: Spell?, comboCode: Int) {}
            override fun sendImpact(projId: Int, outcome: Outcome, damage: Float, newProjId: Int) {}
            override fun sendHp(hostHp: Float, guestHp: Float) {}
            override fun sendGameOver(hostWon: Boolean) {}
        }
        val e = DuelEngine(Wizard("host", 0, 0, 30), Wizard("guest", 0, 0, 30), net)
        while (e.phase.value != Phase.FIGHT) e.update(0.1f)
        // The guest claims Steam Cloud without the mana for it: ignored.
        e.foe.mana = Spell.ICE.manaCost
        e.remoteCast(1, Spell.ICE, null, Combo.STEAM.code, 0f)
        assertEquals(0f, e.me.steam, 0.001f)
        // With mana it goes through and costs the extra.
        e.foe.mana = 100f
        e.remoteCast(3, Spell.ICE, null, Combo.STEAM.code, 0f)
        assertTrue(e.me.steam > 0f)
        assertEquals(100f - Spell.ICE.manaCost - Combo.Tier.REGULAR.extraMana, e.foe.mana, 0.01f)
        // On cooldown: ignored.
        e.me.steam = 0f
        e.foe.mana = 100f
        e.remoteCast(5, Spell.ICE, null, Combo.STEAM.code, 0f)
        assertEquals(0f, e.me.steam, 0.001f)
    }
}

class DualCastTest {
    private fun fight(): DuelEngine {
        val e = DuelEngine(Wizard("me", 0, 0, 30), Wizard("foe", 0, 0, 30))
        while (e.phase.value != Phase.FIGHT) e.update(0.1f)
        e.me.mana = 100f; e.foe.mana = 100f
        return e
    }

    private fun DuelEngine.run(seconds: Float) { repeat((seconds * 60).toInt()) { update(1f / 60f) } }

    @Test
    fun dualFireballsMergeWithBonusDamage() {
        val e = fight()
        assertEquals(null, e.castDualLocal(Spell.FIREBALL, Spell.FIREBALL, true, true))
        assertEquals(100f - 2 * Spell.FIREBALL.manaCost, e.me.mana, 0.01f)
        assertEquals(1, e.projectiles.size)
        e.run(2f)
        val hit = e.events.filterIsInstance<GameEvent.Impact>().single()
        assertEquals(Spell.FIREBALL.damage * 2 * DuelEngine.DUAL_MULTIPLIER, hit.damage, 0.01f)
        assertTrue(hit.p.dual)
    }

    @Test
    fun dualComboIsStrongerAndHasSharedCooldown() {
        val e = fight()
        assertEquals(null, e.castDualLocal(Spell.FIREBALL, Spell.ICE, true, true))
        assertEquals(Combo.STEAM_TIME * Combo.DUAL_K, e.foe.steam, 0.01f)
        e.me.mana = 100f
        e.me.cooldowns.fill(0f)
        assertEquals(CastFail.DUAL_COOLDOWN, e.castDualLocal(Spell.SHIELD, Spell.HEAL, true, true))
        e.run(DuelEngine.DUAL_COOLDOWN + 0.1f)
        e.me.mana = 100f
        assertEquals(null, e.castDualLocal(Spell.SHIELD, Spell.HEAL, true, true))
        assertTrue(e.me.sanctuary > 0f && e.me.sanctuaryHps > Combo.SANCTUARY_HPS)
    }

    @Test
    fun dualNeedsManaForBothAndNoMeteor() {
        val e = fight()
        e.me.mana = 30f
        assertEquals(CastFail.NO_MANA, e.castDualLocal(Spell.FIREBALL, Spell.ICE, true, true))
        e.me.mana = 100f
        assertEquals(CastFail.DUAL_METEOR, e.castDualLocal(Spell.METEOR, Spell.ICE, true, true))
    }

    @Test
    fun dualLightningIcePiercesAndShatters() {
        val e = fight()
        e.castDualLocal(Spell.LIGHTNING, Spell.ICE, true, true)
        e.run(1.5f)
        val hit = e.events.filterIsInstance<GameEvent.Impact>().single()
        assertTrue(hit.shatter)
        val expected = (Spell.LIGHTNING.damage + Spell.ICE.damage) * DuelEngine.DUAL_MULTIPLIER * (1f + Combo.SHATTER_BONUS * Combo.DUAL_K)
        assertEquals(expected, hit.damage, 0.01f)
    }

    @Test
    fun casterHoldsSpellForTheOtherHand() {
        val d = DualCaster()
        assertEquals(0, d.stroke(Spell.FIREBALL, 0, otherDrawing = true).size)
        val r = d.stroke(Spell.ICE, 1, otherDrawing = false)
        assertTrue(r.single() is DualCaster.Action.Dual)
        // The other hand never finishes: released as a single after the window.
        assertEquals(0, d.stroke(Spell.SHIELD, 1, otherDrawing = true).size)
        var out = emptyList<DualCaster.Action>()
        repeat(60) { if (out.isEmpty()) out = d.update(1f / 60f) { true } }
        assertTrue((out.single() as DualCaster.Action.Single).spell == Spell.SHIELD)
        // One hand only: no delay at all.
        assertTrue(d.stroke(Spell.HEAL, 0, otherDrawing = false).single() is DualCaster.Action.Single)
    }
}
