package com.spellcast.duel.game

import com.spellcast.duel.data.Loadouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The 21 expansion spells: their rules, loadouts and network sync. */
class SpellExpansionTest {

    private fun wizard(name: String) = Wizard(name, 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 60)

    private fun fight(): DuelEngine {
        val e = DuelEngine(wizard("me"), wizard("foe"))
        while (e.phase.value != Phase.FIGHT) e.update(0.1f)
        e.me.mana = 100f; e.foe.mana = 100f
        e.events.clear()
        return e
    }

    private fun DuelEngine.run(seconds: Float) = repeat((seconds * 60).toInt()) { update(1f / 60f) }
    private fun DuelEngine.impacts() = events.filterIsInstance<GameEvent.Impact>()
    private fun DuelEngine.ready() {
        me.cooldowns.fill(0f); foe.cooldowns.fill(0f); me.mana = 100f; foe.mana = 100f
        // Each step stands alone: no combo with the spell before it.
        me.lastSpell = null; me.prevSpell = null; foe.lastSpell = null; foe.prevSpell = null
    }

    @Test
    fun everySpellHasCompleteData() {
        assertEquals(26, Spell.entries.size)
        assertTrue(Spell.entries.none { it.id in Spell.REMOVED_IDS })
        for (s in Spell.entries) {
            assertEquals("ids are stable", s, Spell.byId(s.id))
            assertTrue("ids keep their order", s.ordinal == 0 || Spell.entries[s.ordinal - 1].id < s.id)
            assertTrue("$s name", s.hebrewName.isNotBlank() && s.shapeName.isNotBlank() && s.description.isNotBlank())
            assertTrue("$s unlock", s.unlockLevel in 1..60)
            if (!s.isClassic) assertTrue("$s unlocks between 5 and 60", s.unlockLevel in 5..60)
        }
        // Ultimates and Time Stop near the top.
        assertTrue(Spell.TIME_STOP.unlockLevel >= 50 && Spell.NOVA.unlockLevel >= 55)
        assertEquals(Spell.LOADOUT_SIZE, Spell.classic.size)
    }

    @Test
    fun stoneWallStopsTwoProjectiles() {
        val e = fight()
        e.castFoe(Spell.STONE_WALL)
        e.castLocal(Spell.ICE, true); e.run(1.6f); e.ready()
        e.castLocal(Spell.FIREBALL, true); e.run(1.6f); e.ready()
        e.castLocal(Spell.ICE, true); e.run(1.6f)
        val o = e.impacts().map { it.outcome }
        assertEquals(listOf(Outcome.WALL, Outcome.WALL, Outcome.HIT), o)
    }

    @Test
    fun shadowBoltIgnoresHalfOfShields() {
        val e = fight()
        e.castFoe(Spell.SHIELD)
        e.castLocal(Spell.SHADOW_BOLT, true)
        e.run(1.5f)
        val hit = e.impacts().single()
        assertEquals(Outcome.PIERCE, hit.outcome)
        assertEquals(Spell.SHADOW_BOLT.damage * Spell.SHADOW_PIERCE, hit.damage, 0.01f)
    }

    @Test
    fun novaNeedsFullMana() {
        val e = fight()
        e.me.mana = 90f
        assertEquals(CastFail.NOT_FULL, e.castLocal(Spell.NOVA, true))
        e.me.mana = 100f
        assertNull(e.castLocal(Spell.NOVA, true))
        assertTrue(e.me.mana < 1f)
        e.run(2.2f)
        assertEquals(Spell.NOVA.damage, 100f - e.foe.hp, 0.01f)
    }

    @Test
    fun curseAddsTwentyPercentDamage() {
        val e = fight()
        e.castLocal(Spell.CURSE, true)
        e.run(1.3f)
        assertTrue("cursed", e.foe.cursed > 0f)
        val before = e.foe.hp
        e.ready()
        e.castLocal(Spell.FIREBALL, true)
        e.run(1.6f)
        assertEquals(Spell.FIREBALL.damage * Spell.CURSE_K, before - e.foe.hp, 0.01f)
    }

    @Test
    fun bloodPactAndManaMagnet() {
        val e = fight()
        e.me.mana = 10f
        e.castLocal(Spell.BLOOD_PACT, true)
        assertEquals(100f - Spell.PACT_HP, e.me.hp, 0.01f)
        assertEquals(10f + Spell.PACT_MANA, e.me.mana, 0.01f)
        e.me.mana = 20f; e.foe.mana = 60f
        e.me.lastSpell = null // no Pact + Magnet combo here
        e.castLocal(Spell.MANA_MAGNET, true)
        assertEquals(60f - Spell.MAGNET_STEAL, e.foe.mana, 0.01f)
        assertEquals(20f - Spell.MANA_MAGNET.manaCost + Spell.MAGNET_STEAL, e.me.mana, 0.01f)
    }

    @Test
    fun blinkDodgesAndDecoyAbsorbs() {
        val e = fight()
        e.castFoe(Spell.BLINK)
        e.castLocal(Spell.LIGHTNING, true)
        e.run(0.9f)
        assertEquals(Outcome.DODGE, e.impacts().last().outcome)
        e.ready(); e.run(2f)
        e.castFoe(Spell.DECOY)
        e.castLocal(Spell.ICE, true)
        e.run(2f)
        assertEquals(Outcome.DECOY, e.impacts().last().outcome)
        assertEquals(100f, e.foe.hp, 0.01f)
    }

    @Test
    fun cageCatchesAndThrowsBack() {
        val e = fight()
        e.castFoe(Spell.CAGE)
        e.castLocal(Spell.FIREBALL, true)
        e.run(1.6f)
        assertEquals(Outcome.CAUGHT, e.impacts().last().outcome)
        assertTrue(e.foe.caged != null)
        e.ready()
        e.foe.mana = 0f
        assertTrue("throwing back is free", e.castFoe(Spell.CAGE))
        e.run(1.6f)
        val back = e.impacts().last()
        assertEquals(Side.ME, back.target)
        assertEquals(Outcome.HIT, back.outcome)
        assertTrue(e.me.hp < 100f)
    }

    @Test
    fun timeStopFreezesProjectilesAndThornsSlowCasting() {
        val e = fight()
        e.castLocal(Spell.LAVA_BURST, true)
        e.run(0.3f)
        e.castFoe(Spell.TIME_STOP)
        val p = e.projectiles.first { it.spell == Spell.LAVA_BURST }
        val t0 = p.t
        e.run(1.2f)
        assertEquals("frozen", t0, p.t, 0.02f)
        e.run(3f)
        e.ready(); e.events.clear()
        e.castLocal(Spell.THORNS, true)
        e.run(1.4f)
        assertTrue("rooted", e.foe.rooted > 0f)
        e.castFoe(Spell.FIREBALL)
        val cd = e.foe.cooldowns[Spell.FIREBALL.id]
        e.run(0.5f)
        // Cooldowns tick at half speed while rooted.
        assertEquals(cd - 0.25f, e.foe.cooldowns[Spell.FIREBALL.id], 0.05f)
    }

    @Test
    fun loadoutsAlwaysHaveSevenUnlockedSpells() {
        val unlocked = setOf(Spell.FIREBALL, Spell.SHIELD, Spell.CURSE, Spell.STONE_WALL)
        val l = Loadouts.sanitize(listOf(Spell.CURSE.id, Spell.NOVA.id, 99, Spell.CURSE.id, Spell.STONE_WALL.id)) { it in unlocked }
        assertEquals(7, l.size)
        assertEquals(listOf(Spell.CURSE, Spell.STONE_WALL), l.take(2))
        assertTrue("locked Nova removed", Spell.NOVA !in l)
        assertEquals(7, l.distinct().size)
        assertEquals(Spell.classic, Loadouts.sanitize(emptyList()) { true })
        val enc = Loadouts.encode(listOf(listOf(1, 2), emptyList(), listOf(27)))
        assertEquals(listOf(listOf(1, 2), emptyList(), listOf(27)), Loadouts.decode(enc))
    }

    /** Two networked engines casting every spell (including duals) must agree on HP and the winner. */
    @Test
    fun networkedDuelWithAllSpellsStaysInSync() {
        for (seed in 1..4) {
            val latency = 0.07f
            class Wire { val queue = ArrayList<Pair<Float, () -> Unit>>() }
            val toGuest = Wire(); val toHost = Wire()
            var now = 0f
            lateinit var host: DuelEngine
            lateinit var guest: DuelEngine
            fun bridge(isHost: Boolean, out: Wire, peer: () -> DuelEngine) = object : DuelNet {
                override val isHost = isHost
                override fun sendCast(projId: Int, spell: Spell, partner: Spell?, comboCode: Int) {
                    out.queue.add(now + latency to { peer().remoteCast(projId, spell, partner, comboCode, latency) })
                }
                override fun sendImpact(projId: Int, outcome: Outcome, damage: Float, newProjId: Int) {
                    out.queue.add(now + latency to { peer().remoteImpact(projId, outcome, damage, newProjId, latency) })
                }
                override fun sendHp(hostHp: Float, guestHp: Float) { out.queue.add(now + latency to { peer().remoteHp(hostHp, guestHp) }) }
                override fun sendGameOver(hostWon: Boolean) { out.queue.add(now + latency to { peer().remoteGameOver(!hostWon) }) }
            }
            host = DuelEngine(wizard("host"), wizard("guest"), bridge(true, toGuest) { guest })
            guest = DuelEngine(wizard("guest"), wizard("host"), bridge(false, toHost) { host })
            val rnd = Random(seed)
            val all = Spell.entries
            var hostNext = 1f; var guestNext = 1.3f
            fun deliver() { for (w in listOf(toGuest, toHost)) { val due = w.queue.filter { it.first <= now }; w.queue.removeAll(due); due.forEach { it.second() } } }
            while (now < 400f && !(host.phase.value == Phase.OVER && guest.phase.value == Phase.OVER)) {
                val dt = 1f / 60f
                now += dt
                deliver()
                if (host.phase.value == Phase.FIGHT && now > hostNext) {
                    hostNext = now + 0.6f + rnd.nextFloat()
                    if (rnd.nextFloat() < 0.2f) host.castDualLocal(all[rnd.nextInt(all.size)], all[rnd.nextInt(all.size)], true, true)
                    else host.castLocal(all[rnd.nextInt(all.size)], true)
                }
                if (guest.phase.value == Phase.FIGHT && now > guestNext) {
                    guestNext = now + 0.6f + rnd.nextFloat()
                    guest.castLocal(all[rnd.nextInt(all.size)], true)
                }
                host.update(dt); guest.update(dt)
                host.events.clear(); guest.events.clear()
            }
            repeat(60) { now += 1f / 60f; deliver() }
            println("seed $seed: host ${host.me.hp}/${host.foe.hp} guest ${guest.me.hp}/${guest.foe.hp} t=${"%.0f".format(now)}")
            assertEquals(Phase.OVER, host.phase.value)
            assertEquals(Phase.OVER, guest.phase.value)
            assertEquals(host.winner.value, guest.winner.value?.other)
            assertEquals(host.me.hp, guest.foe.hp, 0.01f)
            assertEquals(host.foe.hp, guest.me.hp, 0.01f)
        }
    }
}
