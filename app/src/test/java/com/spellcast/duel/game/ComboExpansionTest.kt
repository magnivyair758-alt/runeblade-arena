package com.spellcast.duel.game

import com.spellcast.duel.net.NetMsg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Stage B: a combo for every pair, the new signature combos and triples, balance and the book's data. */
class ComboExpansionTest {
    private fun fight(): DuelEngine {
        val e = DuelEngine(Wizard("me", 0, 0, 60), Wizard("foe", 0, 0, 60))
        while (e.phase.value != Phase.FIGHT) e.update(0.1f)
        e.me.mana = 100f; e.foe.mana = 100f
        return e
    }

    private fun DuelEngine.run(seconds: Float) { repeat((seconds * 60).toInt()) { update(1f / 60f) } }
    private fun DuelEngine.lastCast() = events.filterIsInstance<GameEvent.Cast>().last()

    /** Casts [a] then [b] with full mana before each, and returns the second cast. */
    private fun DuelEngine.pair(a: Spell, b: Spell, gap: Float = 0.2f): GameEvent.Cast {
        me.mana = 100f
        assertNull("$a", castLocal(a, true))
        run(gap)
        me.mana = 100f
        assertNull("$b", castLocal(b, true))
        return lastCast()
    }

    @Test
    fun everyPairOfSpellsIsACombo() {
        val n = Spell.entries.size
        assertEquals(26, n)
        assertEquals(n * (n - 1) / 2, Combo.pairs.size)
        assertEquals(325, Combo.pairs.size)
        assertEquals(16, Combo.triples.size)
        assertEquals(341, Combo.entries.size)
        // Nothing is left of the removed spells.
        assertTrue(Combo.entries.none { c -> c.spells.any { it.id in Spell.REMOVED_IDS } })
        val seen = HashSet<Combo>()
        for (x in Spell.entries) for (y in Spell.entries) {
            if (x == y) { assertNull(Combo.of(x, y)); continue }
            val c = Combo.of(x, y)
            assertNotNull("$x + $y", c)
            assertEquals("order doesn't matter", c, Combo.of(y, x))
            assertTrue(c!!.has(x) && c.has(y))
            seen.add(c)
        }
        assertEquals(325, seen.size)
        // Names, keys and codes are unique; codes and keys round-trip.
        assertEquals(Combo.entries.size, Combo.entries.map { it.hebrewName }.toSet().size)
        assertEquals(Combo.entries.size, Combo.entries.map { it.key }.toSet().size)
        for (c in Combo.entries) {
            assertEquals(c, Combo.byCode(c.code))
            assertEquals(c, Combo.byKey(c.key))
            assertTrue("${c.key}: ${c.description}", c.description.isNotBlank() && "null" !in c.description)
            assertTrue(c.hebrewName.isNotBlank())
        }
        // Signature combos: at least 36 pairs (the classic 21 kept) and the requested ones.
        val sigPairs = Combo.pairs.filter { it.isSignature }
        assertTrue("signature pairs: ${sigPairs.size}", sigPairs.size >= 36)
        assertEquals(Combo.ECLIPSE, Combo.of(Spell.SHADOW_BOLT, Spell.LIGHT_BEAM))
        assertEquals(Combo.FUTURE_METEOR, Combo.of(Spell.TIME_STOP, Spell.METEOR))
        assertEquals(Combo.FOREST_FIRE, Combo.of(Spell.THORNS, Spell.FIREBALL))
        for (atk in Spell.entries.filter { it.role == Role.ATTACK }) {
            assertEquals("Blink + $atk", Combo.Recipe.AMBUSH, Combo.of(Spell.BLINK, atk)!!.recipe)
        }
        assertEquals(10, Combo.triples.count { !it.isClassic })
    }

    @Test
    fun classicCombosKeepTheirNamesAndCodes() {
        // Saves store combo names and the network sends codes: the classic 27 must not move.
        assertEquals(2, Combo.STEAM.code)
        assertEquals("STEAM", Combo.STEAM.name)
        assertEquals(28, Combo.PLASMA_STORM.code)
        assertEquals(Combo.COMET, Combo.valueOf("COMET"))
        assertEquals(27, Combo.entries.count { it.isClassic })
        for (c in Combo.entries.take(27)) assertTrue(c.spells.all { it.isClassic })
    }

    @Test
    fun comboCodesFitTheNetworkMessage() {
        val last = Combo.entries.last()
        val msg = NetMsg.Cast(7, Spell.NOVA.id, NetMsg.NO_SPELL, 123L, last.code)
        val back = NetMsg.decode(msg.encode()) as NetMsg.Cast
        assertEquals(last.code, back.comboCode)
        assertEquals(last, Combo.byCode(back.comboCode))
    }

    @Test
    fun everyPairTriggersInADuel() {
        for (c in Combo.pairs) {
            val e = fight()
            val cast = e.pair(c.spells[0], c.spells[1])
            assertEquals("${c.spells}", c, cast.named)
            e.run(4f) // let every effect play out without crashing
        }
    }

    @Test
    fun everyTripleTriggersInADuel() {
        for (c in Combo.triples) {
            val e = fight()
            e.me.maxMana = 200f
            e.me.mana = 100f
            assertNull(e.castLocal(c.spells[0], true))
            e.run(0.3f)
            e.me.mana = 100f
            assertNull(e.castLocal(c.spells[1], true))
            e.run(0.3f)
            e.me.mana = 200f
            assertNull(e.castLocal(c.spells[2], true))
            assertEquals("${c.spells}", c, e.lastCast().named)
            e.run(4f)
        }
    }

    @Test
    fun ambushGoesAroundAShield() {
        val e = fight()
        e.foe.shield = 10f
        e.pair(Spell.BLINK, Spell.FIREBALL)
        val ambush = e.projectiles.single { it.kind == ShotKind.AMBUSH }
        val dmg = ambush.baseDamage
        assertEquals(Spell.FIREBALL.damage * Combo.AMBUSH_K, dmg, 0.01f)
        e.run(2.5f)
        val impacts = e.events.filterIsInstance<GameEvent.Impact>()
        assertTrue(impacts.any { it.p.kind == ShotKind.AMBUSH && it.outcome == Outcome.HIT })
        assertEquals(100f - dmg, e.foe.hp, 0.01f)
    }

    @Test
    fun twoAttacksFuseIntoOneShot() {
        val e = fight()
        val cast = e.pair(Spell.SHADOW_BOLT, Spell.ICE)
        assertEquals(Combo.Recipe.FUSION, cast.named!!.recipe)
        val fused = e.projectiles.single { it.kind == ShotKind.FUSION }
        assertEquals(Combo.fusionDamage(Spell.SHADOW_BOLT, Spell.ICE), fused.baseDamage, 0.01f)
        assertNotNull(fused.partner)
    }

    @Test
    fun eclipseHitsThroughAShield() {
        val e = fight()
        e.foe.shield = 10f
        assertEquals(Combo.ECLIPSE, e.pair(Spell.SHADOW_BOLT, Spell.LIGHT_BEAM).named)
        assertTrue(e.foe.steam > 0f)
        e.run(0.6f)
        assertTrue(e.events.any { it is GameEvent.Effect && it.fx == Fx.COMBO_BLAST })
    }

    @Test
    fun futureMeteorIsCheaperAndArrivesLater() {
        val e = fight()
        e.me.mana = 100f
        assertNull(e.castLocal(Spell.TIME_STOP, true))
        e.run(0.2f)
        e.me.mana = 100f
        assertEquals(Spell.METEOR.manaCost * Combo.FUTURE_COST_K, e.costOf(e.me, Spell.METEOR), 0.01f)
        assertNull(e.castLocal(Spell.METEOR, true))
        assertEquals(Combo.FUTURE_METEOR, e.lastCast().named)
        assertEquals(100f - Spell.METEOR.manaCost * Combo.FUTURE_COST_K - Combo.Tier.STRONG.extraMana, e.me.mana, 0.01f)
        assertTrue(e.projectiles.none { it.kind == ShotKind.FUTURE })
        e.run(Combo.FUTURE_DELAY + 0.05f)
        assertTrue(e.projectiles.any { it.kind == ShotKind.FUTURE })
        // Without Time Stop just before, the meteor costs full price.
        assertEquals(Spell.METEOR.manaCost, fight().costOf(fight().me, Spell.METEOR), 0.01f)
    }

    @Test
    fun timeStopAndMeteorCanBeAffordedFromFullMana() {
        // From 100 mana with natural regen only: Time Stop, then Meteor within the window.
        val e = fight()
        e.me.mana = 100f
        assertNull(e.castLocal(Spell.TIME_STOP, true))
        e.run(1.2f)
        assertNull(e.castLocal(Spell.METEOR, true))
        assertEquals(Combo.FUTURE_METEOR, e.lastCast().named)
    }

    @Test
    fun decoyArmyTakesThreeSpells() {
        val e = fight()
        assertEquals(Combo.DECOY_ARMY, e.pair(Spell.DECOY, Spell.BLINK).named)
        e.me.blink = 0f
        repeat(3) {
            e.foe.mana = 100f
            e.foe.cooldowns.fill(0f)
            e.castFoe(Spell.FIREBALL)
            e.run(1.5f)
        }
        val decoyed = e.events.filterIsInstance<GameEvent.Impact>().count { it.target == Side.ME && it.outcome == Outcome.DECOY }
        assertEquals(3, decoyed)
        assertEquals(100f, e.me.hp, 0.01f)
    }

    @Test
    fun bubbleShieldHealsWhenItBlocks() {
        val e = fight()
        e.me.hp = 50f
        assertEquals(Combo.BUBBLE_SHIELD, e.pair(Spell.BUBBLE, Spell.SHIELD).named)
        assertEquals(ShieldMod.BUBBLE, e.me.shieldMod)
        val before = e.me.hp
        e.castFoe(Spell.FIREBALL)
        e.run(1.6f)
        assertEquals(before + Combo.BUBBLE_BLOCK_HEAL, e.me.hp, 0.01f)
    }

    @Test
    fun supernovaFollowsNovaWithBloodPact() {
        val e = fight()
        e.me.mana = 100f
        assertNull(e.castLocal(Spell.NOVA, true))
        assertEquals(0f, e.me.mana, 0.01f)
        e.run(0.2f)
        assertNull(e.castLocal(Spell.BLOOD_PACT, true))
        assertEquals(Combo.SUPERNOVA, e.lastCast().named)
        assertTrue(e.me.mana > 40f)
    }

    @Test
    fun bloodPactPaysForItsOwnCombo() {
        // Shadow Bolt with little mana left, then Blood Pact: the pact's mana pays for Dark Pact.
        val e = fight()
        e.me.mana = 22f
        assertNull(e.castLocal(Spell.SHADOW_BOLT, true))
        e.run(0.2f)
        assertNull(e.castLocal(Spell.BLOOD_PACT, true))
        assertEquals(Combo.DARK_PACT, e.lastCast().named)
        assertTrue(e.me.mana >= 0f)
    }

    @Test
    fun defensiveCombosTireTheCaster() {
        val e = fight()
        // Two different defensive combos in a row: the second is weaker.
        assertEquals(Combo.Recipe.SHELTER, e.pair(Spell.STONE_WALL, Spell.BUBBLE).named!!.recipe)
        assertEquals(1f, e.me.fatigue, 0.05f)
        e.run(0.3f)
        e.me.cooldowns.fill(0f)
        e.me.lastSpell = null; e.me.prevSpell = null // a new chain (no Bubble Shield, no triple)
        val f = e.me.fatigue
        assertEquals(Combo.SANCTUARY, e.pair(Spell.SHIELD, Spell.HEAL).named)
        assertEquals(Combo.SANCTUARY_HPS * (1f - Combo.FATIGUE_STEP * f), e.me.sanctuaryHps, 0.05f)
        assertTrue(e.me.sanctuaryHps < Combo.SANCTUARY_HPS * 0.85f)
        // It wears off.
        e.run(Combo.FATIGUE_DECAY * 2.2f)
        assertEquals(0f, e.me.fatigue, 0.01f)
    }

    /** Rough value of a generated combo's bonus over its two spells (see Combo's balance table). */
    private fun gain(c: Combo): Float {
        fun value(s: Spell) = when (s.role) {
            Role.ATTACK -> Combo.punch(s)
            Role.HEAL -> 14f
            Role.DEFENSE -> 9f
            else -> maxOf(10f, Combo.punch(s))
        }
        val atk = c.attack
        val status = 3f
        val bonus = when (c.recipe) {
            Combo.Recipe.FUSION -> Combo.fusionDamage(c.a, c.b) + status
            Combo.Recipe.STRIKE -> Combo.echoDamage(atk!!) + status
            Combo.Recipe.COUNTER -> Combo.echoDamage(atk!!) + Combo.COUNTER_SHIELD * 2f
            Combo.Recipe.LEECH -> Combo.echoDamage(atk!!, Combo.LEECH_ECHO_K) + Combo.punch(atk) * Combo.LEECH_HEAL_K * 0.75f
            Combo.Recipe.CHARGED -> Combo.echoDamage(atk!!) + Combo.CHARGED_MANA * 0.4f
            Combo.Recipe.AMBUSH -> Combo.echoDamage(atk!!, Combo.AMBUSH_K) * 1.15f
            Combo.Recipe.SHELTER -> Combo.SHELTER_SHIELD * 2f + Combo.SHELTER_HPS * Combo.SHELTER_TIME * 0.75f
            Combo.Recipe.BULWARK -> Combo.BULWARK_SHIELD * 2f
            Combo.Recipe.TRAP -> Combo.TRAP_SHIELD * 2f + status
            Combo.Recipe.BINDING -> 2 * status * Combo.BINDING_STATUS_K * 2f
            Combo.Recipe.PURIFY -> Combo.PURIFY_HEAL * 0.75f + status
            Combo.Recipe.SPRING -> Combo.SPRING_HEAL * 0.75f + status
            Combo.Recipe.SURGE -> Combo.SURGE_MANA * 0.4f + 2f
            Combo.Recipe.SIGNATURE -> 0f
        }
        return bonus / (value(c.a) + value(c.b))
    }

    @Test
    fun generatedCombosStayInBalance() {
        val gen = Combo.pairs.filter { it.recipe != Combo.Recipe.SIGNATURE }
        val gains = gen.map { it to gain(it) }
        for ((c, g) in gains) {
            assertTrue("${c.key} (${c.recipe}) gains ${"%.0f".format(g * 100)}%", g in 0.15f..0.6f)
        }
        val avg = gains.map { it.second }.average()
        println("BALANCE generated combos: ${gen.size}, average gain ${"%.1f".format(avg * 100)}%")
        for (r in Combo.Recipe.entries) {
            val rs = gains.filter { it.first.recipe == r }.map { it.second }
            if (rs.isNotEmpty()) println("  $r: ${rs.size} combos, ${"%.0f".format(rs.min() * 100)}..${"%.0f".format(rs.max() * 100)}%")
        }
        assertTrue("average gain ${avg * 100}%", avg in 0.25..0.40)
    }

    /** Random players with random loadouts of all 26 spells: duels end, combos fire, nothing crashes. */
    @Test
    fun duelsWithEveryLoadoutFinish() {
        var combos = 0
        val kinds = HashSet<Combo>()
        repeat(24) { g ->
            val rnd = Random(g)
            val loadouts = List(2) { Spell.entries.shuffled(rnd).take(Spell.LOADOUT_SIZE) }
            val e = DuelEngine(Wizard("a", 0, 0, 60), Wizard("b", 0, 0, 60))
            var t = 0f
            val next = floatArrayOf(1f, 1.3f)
            while (e.phase.value != Phase.OVER && t < 300f) {
                val dt = 1f / 30f
                t += dt
                if (e.phase.value == Phase.FIGHT) {
                    for (i in 0..1) if (t > next[i]) {
                        next[i] = t + 0.5f + rnd.nextFloat() * 0.9f
                        val s = loadouts[i][rnd.nextInt(Spell.LOADOUT_SIZE)]
                        if (i == 0) e.castLocal(s, true) else e.castFoe(s)
                    }
                }
                e.update(dt)
                for (ev in e.events) if (ev is GameEvent.Cast && ev.named != null) { combos++; kinds.add(ev.named!!) }
                e.events.clear()
            }
            assertEquals("duel $g should end (t=$t, hp ${e.me.hp}/${e.foe.hp})", Phase.OVER, e.phase.value)
        }
        println("SIM: $combos combos, ${kinds.size} different")
        assertTrue(kinds.size > 40)
    }

    /** A pure turtle (only defensive and healing spells) still loses to steady attacks in time. */
    @Test
    fun turtlingCannotStallForever() {
        val defense = listOf(Spell.SHIELD, Spell.HEAL, Spell.BUBBLE, Spell.STONE_WALL, Spell.CAGE, Spell.DECOY, Spell.BLINK)
        val attack = listOf(Spell.FIREBALL, Spell.LIGHTNING, Spell.ICE, Spell.SHADOW_BOLT, Spell.LAVA_BURST, Spell.POISON_CLOUD, Spell.CURSE)
        repeat(6) { g ->
            val rnd = Random(100 + g)
            val e = DuelEngine(Wizard("turtle", 0, 0, 60), Wizard("attacker", 0, 0, 60))
            var t = 0f
            val next = floatArrayOf(1f, 1.2f)
            while (e.phase.value != Phase.OVER && t < 400f) {
                val dt = 1f / 30f
                t += dt
                if (e.phase.value == Phase.FIGHT) {
                    if (t > next[0]) { next[0] = t + 0.4f + rnd.nextFloat() * 0.5f; e.castLocal(defense[rnd.nextInt(defense.size)], true) }
                    if (t > next[1]) { next[1] = t + 0.6f + rnd.nextFloat() * 0.6f; e.castFoe(attack[rnd.nextInt(attack.size)]) }
                }
                e.update(dt)
                e.events.clear()
            }
            println("TURTLE $g: over=${e.phase.value == Phase.OVER} after ${"%.0f".format(t)}s, winner=${e.winner.value}")
            assertEquals("turtle duel $g should end", Phase.OVER, e.phase.value)
        }
    }
}
