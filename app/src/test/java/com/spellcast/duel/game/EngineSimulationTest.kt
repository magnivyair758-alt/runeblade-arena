package com.spellcast.duel.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EngineSimulationTest {

    private fun wizard(name: String) = Wizard(name, 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 30)

    @Test
    fun aiDuelsFinish() {
        for (d in Difficulty.entries) {
            val engine = DuelEngine(wizard("me"), wizard("ai"))
            val ai = AiWizard(engine, d)
            val rnd = Random(d.ordinal)
            var t = 0f
            var nextCast = 1f
            while (engine.phase.value != Phase.OVER && t < 400f) {
                val dt = 1f / 60f
                t += dt
                if (engine.phase.value == Phase.FIGHT && t > nextCast) {
                    nextCast = t + 0.8f + rnd.nextFloat()
                    engine.castLocal(Spell.entries[rnd.nextInt(Spell.entries.size)], unlocked = true)
                }
                engine.update(dt)
                ai.update(dt)
                engine.events.clear()
            }
            assertEquals("duel vs $d should end", Phase.OVER, engine.phase.value)
            println("vs $d: winner=${engine.winner.value} after ${"%.1f".format(t)}s  meHp=${engine.me.hp} aiHp=${engine.foe.hp}")
        }
    }

    /** Two engines connected through an in-memory link with latency: they must agree. */
    @Test
    fun networkedDuelStaysInSync() {
        val latency = 0.08f
        class Wire { val queue = ArrayList<Pair<Float, () -> Unit>>() }
        val toGuest = Wire()
        val toHost = Wire()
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
            override fun sendHp(hostHp: Float, guestHp: Float) {
                out.queue.add(now + latency to { peer().remoteHp(hostHp, guestHp) })
            }
            override fun sendGameOver(hostWon: Boolean) {
                out.queue.add(now + latency to { peer().remoteGameOver(!hostWon) })
            }
        }
        host = DuelEngine(wizard("host"), wizard("guest"), bridge(true, toGuest) { guest })
        guest = DuelEngine(wizard("guest"), wizard("host"), bridge(false, toHost) { host })

        val rnd = Random(3)
        var hostNext = 1f
        var guestNext = 1.4f
        val spells = listOf(Spell.FIREBALL, Spell.LIGHTNING, Spell.ICE, Spell.SHIELD, Spell.VORTEX, Spell.HEAL, Spell.METEOR)
        while (now < 300f && !(host.phase.value == Phase.OVER && guest.phase.value == Phase.OVER)) {
            val dt = 1f / 60f
            now += dt
            for (w in listOf(toGuest, toHost)) {
                val due = w.queue.filter { it.first <= now }
                w.queue.removeAll(due)
                due.forEach { it.second() }
            }
            if (host.phase.value == Phase.FIGHT && now > hostNext) {
                hostNext = now + 0.7f + rnd.nextFloat()
                if (rnd.nextFloat() < 0.3f) host.castDualLocal(spells[rnd.nextInt(6)], spells[rnd.nextInt(6)], true, true)
                else host.castLocal(spells[rnd.nextInt(spells.size)], true)
            }
            if (guest.phase.value == Phase.FIGHT && now > guestNext) {
                guestNext = now + 0.7f + rnd.nextFloat()
                guest.castLocal(spells[rnd.nextInt(spells.size)], true)
            }
            host.update(dt); guest.update(dt)
            host.events.clear(); guest.events.clear()
        }
        // Let the last messages land.
        repeat(60) {
            now += 1f / 60f
            for (w in listOf(toGuest, toHost)) { val due = w.queue.filter { it.first <= now }; w.queue.removeAll(due); due.forEach { it.second() } }
        }
        println("host: phase=${host.phase.value} winner=${host.winner.value} hp=${host.me.hp}/${host.foe.hp}")
        println("guest: phase=${guest.phase.value} winner=${guest.winner.value} hp=${guest.me.hp}/${guest.foe.hp}")
        assertEquals(Phase.OVER, host.phase.value)
        assertEquals(Phase.OVER, guest.phase.value)
        // Same winner from both points of view.
        assertEquals(host.winner.value, guest.winner.value?.other)
        // HP agrees (the guest is synced to the host).
        assertEquals(host.me.hp, guest.foe.hp, 0.01f)
        assertEquals(host.foe.hp, guest.me.hp, 0.01f)
        assertTrue(host.me.hp <= 0f || host.foe.hp <= 0f)
    }

    @Test
    fun shieldBlocksAndVortexReflects() {
        val engine = DuelEngine(wizard("me"), wizard("foe"))
        while (engine.phase.value != Phase.FIGHT) engine.update(0.1f)
        engine.me.mana = 100f; engine.foe.mana = 100f
        engine.castLocal(Spell.FIREBALL, true)
        engine.castFoe(Spell.SHIELD)
        repeat(120) { engine.update(1f / 60f) }
        val impacts = engine.events.filterIsInstance<GameEvent.Impact>()
        assertEquals(Outcome.BLOCK, impacts.first().outcome)
        assertEquals(100f, engine.foe.hp, 0.01f)

        engine.events.clear()
        engine.me.cooldowns.fill(0f); engine.foe.cooldowns.fill(0f)
        engine.me.mana = 100f; engine.foe.mana = 100f
        engine.castLocal(Spell.ICE, true)
        engine.castFoe(Spell.VORTEX)
        repeat(240) { engine.update(1f / 60f) }
        val outcomes = engine.events.filterIsInstance<GameEvent.Impact>().map { it.outcome to it.target }
        assertTrue("reflect then hit me: $outcomes", outcomes.contains(Outcome.REFLECT to Side.FOE) && outcomes.contains(Outcome.HIT to Side.ME))
        assertTrue(engine.me.hp < 100f)
        assertTrue("ice slows the victim", engine.me.slow > 0f)
    }
}
