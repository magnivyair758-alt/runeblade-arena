package com.spellcast.duel.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The reliable channel over a simulated bad radio: loss, duplicates, reordering, outages. */
class ReliableLinkTest {
    private class Wire(val rnd: Random, var drop: Double, var dup: Double, val maxDelay: Long) {
        val inFlight = mutableListOf<Pair<Long, ByteArray>>()
        var down = false
        fun put(now: Long, b: ByteArray) {
            if (down || rnd.nextDouble() < drop) return
            inFlight += (now + 5 + rnd.nextLong(maxDelay)) to b
            if (rnd.nextDouble() < dup) inFlight += (now + 5 + rnd.nextLong(maxDelay)) to b
        }
        fun due(now: Long): List<ByteArray> {
            val d = inFlight.filter { it.first <= now }
            inFlight.removeAll(d)
            return d.sortedBy { it.first }.map { it.second }
        }
    }

    private class Net(seed: Int, drop: Double, dup: Double, maxDelay: Long) {
        var now = 0L
        val rnd = Random(seed)
        val ab = Wire(rnd, drop, dup, maxDelay)
        val ba = Wire(rnd, drop, dup, maxDelay)
        val gotA = mutableListOf<String>()
        val gotB = mutableListOf<String>()
        var a = ReliableLink({ ab.put(now, it) }, { gotA += String(it) }, { now })
        var b = ReliableLink({ ba.put(now, it) }, { gotB += String(it) }, { now })

        fun step(ms: Long = 20) {
            now += ms
            ab.due(now).forEach { assertTrue(b.receive(it)) }
            ba.due(now).forEach { assertTrue(a.receive(it)) }
            a.tick(); b.tick()
        }
    }

    private fun exchange(seed: Int, drop: Double, dup: Double, maxDelay: Long, n: Int = 300) {
        val net = Net(seed, drop, dup, maxDelay)
        val sentA = mutableListOf<String>()
        val sentB = mutableListOf<String>()
        for (k in 0 until n) {
            if (net.rnd.nextBoolean()) { val m = "a$k"; sentA += m; net.a.send(m.toByteArray()) }
            else { val m = "b$k"; sentB += m; net.b.send(m.toByteArray()) }
            net.step(net.rnd.nextLong(1, 40))
        }
        var guard = 0
        while ((net.gotB.size < sentA.size || net.gotA.size < sentB.size) && guard++ < 20_000) net.step()
        assertEquals("seed $seed: every message of A arrives once, in order", sentA, net.gotB)
        assertEquals("seed $seed: every message of B arrives once, in order", sentB, net.gotA)
        // Once things settle both sides know everything was received.
        repeat(400) { net.step() }
        assertEquals(0, net.a.pending)
        assertEquals(0, net.b.pending)
    }

    @Test fun clean() = exchange(1, 0.0, 0.0, 30)

    @Test fun lossy() { for (seed in 1..20) exchange(seed, 0.3, 0.0, 30) }

    @Test fun duplicatesAndReordering() { for (seed in 1..20) exchange(seed, 0.0, 0.4, 400) }

    @Test fun everythingBad() { for (seed in 1..20) exchange(seed, 0.4, 0.3, 300) }

    @Test fun outageThenReconnect() {
        val net = Net(7, 0.0, 0.0, 30)
        val sent = (1..50).map { "m$it" }
        sent.take(10).forEach { net.a.send(it.toByteArray()); net.step() }
        // The radio drops for 6 seconds: messages sent meanwhile are lost.
        net.ab.down = true; net.ba.down = true
        sent.drop(10).forEach { net.a.send(it.toByteArray()); net.step(100) }
        assertTrue(net.gotB.size < 50)
        net.ab.down = false; net.ba.down = false
        net.a.resendAll()
        repeat(200) { net.step() }
        assertEquals(sent, net.gotB)
    }

    @Test fun peerRestartStartsOver() {
        val net = Net(3, 0.0, 0.0, 10)
        repeat(5) { net.a.send("old$it".toByteArray()); net.step() }
        repeat(20) { net.step() }
        assertEquals(5, net.gotB.size)
        // A's app restarts: a fresh link (new epoch) numbers from 1 again; B must not drop it as duplicates.
        net.a = ReliableLink({ net.ab.put(net.now, it) }, { net.gotA += String(it) }, { net.now })
        net.a.send("new".toByteArray())
        repeat(20) { net.step() }
        assertEquals("new", net.gotB.last())
    }

    @Test fun otherMessagesPassThrough() {
        val link = ReliableLink({}, {}, { 0L })
        assertEquals(false, link.receive(NetMsg.Ping(5).encode()))
        assertEquals(false, link.receive(NetMsg.Hello("x", 0, 0, 1, 7).encode()))
    }
}
