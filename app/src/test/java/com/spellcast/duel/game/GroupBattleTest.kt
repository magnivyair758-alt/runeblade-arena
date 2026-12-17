package com.spellcast.duel.game

import com.spellcast.duel.net.FinalBlow
import com.spellcast.duel.net.GroupMember
import com.spellcast.duel.net.GroupMode
import com.spellcast.duel.net.GroupMsg
import com.spellcast.duel.net.GroupSession
import com.spellcast.duel.net.GroupTransport
import com.spellcast.duel.net.MemberRole
import com.spellcast.duel.net.ResultRow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

class GroupBattleTest {
    @Before fun seed() { GameRandom.source = Random(7) }
    @After fun unseed() { GameRandom.source = Random.Default }

    private fun member(name: String) = GroupMember(0, name, 1, 2, 12, colors = "0:FF00FF|-:0")

    /** In-memory "radio": the host session and guest sessions call each other directly. */
    private class Net {
        lateinit var host: GroupSession
        val guests = HashMap<Int, GroupSession>()
        private var joining: GroupSession? = null

        val hostLink = object : GroupTransport {
            override fun sendTo(member: Int, bytes: ByteArray) { (guests[member] ?: joining)?.fromHost(bytes) }
            override fun sendAll(bytes: ByteArray) { guests.values.toList().forEach { it.fromHost(bytes) } }
            override fun sendHost(bytes: ByteArray) = Unit
            override fun close() = Unit
        }

        fun guest(j: GroupMsg.Join): GroupSession {
            var id = -1
            lateinit var me: GroupSession
            val link = object : GroupTransport {
                override fun sendTo(member: Int, bytes: ByteArray) = Unit
                override fun sendAll(bytes: ByteArray) = Unit
                override fun sendHost(bytes: ByteArray) {
                    if (id < 0) {
                        joining = me
                        id = host.guestJoined(bytes) { refusal -> me.fromHost(refusal) }
                        joining = null
                        if (id >= 0) { guests[id] = me; me.fromHost(host.host!!.roster().encode()) }
                    } else host.fromGuest(id, bytes)
                }
                override fun close() { if (id >= 0) { guests.remove(id); host.guestLost(id) } }
            }
            me = GroupSession.guest(j, link)
            me.hello()
            return me
        }
    }

    private fun join(name: String, spectator: Boolean = false) =
        GroupMsg.Join(name, 3, 1, 9, 2, 3, 1, "", spectator, GroupHost.PROTOCOL_VERSION)

    /** A player's engine on its session (what the battle screen builds). */
    private fun engineFor(s: GroupSession, name: String): DuelEngine {
        val bridge = GroupBridge(s.client)
        val e = DuelEngine(Wizard(name, 0, 0, 20), Wizard("?", 0, 0, 1), bridge)
        bridge.attach(e)
        s.client.bridge = bridge
        return e
    }

    private fun run(seconds: Float, sessions: List<GroupSession>, engines: List<DuelEngine>, until: () -> Boolean = { false }) {
        val dt = 1f / 30f
        var t = 0f
        while (t < seconds && !until()) {
            for (e in engines) e.update(dt)
            for (s in sessions) s.tick(dt)
            t += dt
        }
    }

    @Test
    fun messagesRoundTrip() {
        val msgs = listOf(
            join("דנה", spectator = true),
            GroupMsg.Welcome(-1, 1), GroupMsg.Welcome(3, 1),
            GroupMsg.Roster("4821", 1, listOf(GroupMember(0, "א", 1, 2, 3, 4, 5, 6, "x", MemberRole.BOT, 1, false), GroupMember(9, "ב", 0, 0, 1, role = MemberRole.SPECTATOR)), lobby = false),
            GroupMsg.Start(3, 2),
            GroupMsg.Cast(1, 2, 10_000_002, Spell.FIREBALL.id, 255, 0),
            GroupMsg.Impact(-1, 2, 7, Outcome.REFLECT.ordinal, 12.5f, 9),
            GroupMsg.MyHp(2, 55.5f), GroupMsg.HpTable(listOf(100f, 0f, 33f, 1f)),
            GroupMsg.Out(1, -1, true), GroupMsg.Out(1, 3, false),
            GroupMsg.Over(listOf(ResultRow(2, 1, 88f, 2, 300, 31f, 16f)), -1, 2, FinalBlow(2, 3, 1, 255, 300, 31f)),
            GroupMsg.Over(emptyList(), 1, -1, null),
            GroupMsg.Leave(9),
        )
        for (m in msgs) assertEquals(m, GroupMsg.decode(m.encode()))
    }

    @Test
    fun idsTellWhoCast() {
        for (seat in 0..3) {
            val id = GroupIds.base(seat) + 4242
            assertEquals(seat, GroupIds.owner(id))
            // A combo spawn of that cast, and the spawn's cast.
            val spawn = DuelEngine.SPAWN_ID_BASE + id * 16 + 5
            assertEquals(seat, GroupIds.owner(spawn))
            assertEquals(id, GroupIds.castOf(spawn))
        }
    }

    @Test
    fun practiceFreeForAllEndsWithRanking() {
        val s = GroupSession.host(member("מארח"))
        val h = s.host!!
        assertNotNull(h.startProblem())
        repeat(3) { assertTrue(h.addBot()) }
        assertFalse("four seats only", h.addBot())
        assertNull(h.startProblem())
        val e = engineFor(s, "מארח")
        s.hostAction { start() }
        assertEquals(GroupClient.Phase.FIGHT, s.client.phase)
        assertTrue(s.client.bridge!!.attackTarget in 1..3)
        run(400f, listOf(s), listOf(e)) { s.client.phase == GroupClient.Phase.OVER }
        val over = s.client.over
        assertNotNull("the bots finish the battle", over)
        over!!
        assertEquals(listOf(1, 2, 3, 4), over.rows.map { it.place })
        assertEquals(4, over.rows.map { it.id }.toSet().size)
        assertTrue(over.mvp in 0..3)
        assertNotNull(over.blow)
        assertTrue("someone dealt damage", over.rows.sumOf { it.damage.toDouble() } > 300)
        assertTrue(s.client.feed.any { it.text.contains("הודח") })
        // The host phone's player was hit through its own engine.
        assertTrue(e.me.hp < GroupRules.MAX_HP)
    }

    @Test
    fun teamsHaveNoFriendlyFireAndCanHealATeammate() {
        val net = Net()
        val hs = GroupSession.host(member("מארח"), transport = net.hostLink)
        net.host = hs
        val gs = net.guest(join("אורח"))
        assertEquals(1, gs.client.myId)
        hs.hostAction { setMode(GroupMode.TEAMS); addBot(); addBot() }
        val h = hs.host!!
        // Seats 0 and 1 together.
        val partner = h.fighters.first { it.id != 0 && it.team == h.member(0)!!.team }.id
        if (partner != 1) hs.hostAction { switchTeam(partner); switchTeam(1) }
        assertEquals(h.member(0)!!.team, h.member(1)!!.team)
        assertNull(h.startProblem())
        val he = engineFor(hs, "מארח")
        val ge = engineFor(gs, "אורח")
        hs.hostAction { start() }
        assertEquals(GroupClient.Phase.FIGHT, gs.client.phase)
        assertEquals(GroupMode.TEAMS, gs.client.mode)
        // Targets are enemies only.
        assertTrue(gs.client.enemies(1, gs.client.bridge!!.attackTarget))
        run(GroupRules.COUNTDOWN + 0.2f, listOf(hs, gs), listOf(he, ge))
        // The guest heals the host: the host's engine heals.
        he.me.hp = 50f
        gs.client.bridge!!.select(0)
        assertEquals(0, gs.client.bridge!!.supportTarget)
        ge.me.mana = 100f
        assertNull(ge.castLocal(Spell.HEAL, true))
        assertTrue("the heal lands on the teammate", he.me.hp > 60f)
        assertEquals("not on the caster", GroupRules.MAX_HP, ge.me.hp, 0.01f)
        assertTrue(hs.client.feed.any { it.text.startsWith("💚 אורח ריפא את מארח") })
        // A while of battle: the bots never hit their own teammate.
        run(30f, listOf(hs, gs), listOf(he, ge))
        val botIds = h.fighters.filter { it.role == MemberRole.BOT }.map { it.id }
        val (b1, b2) = botIds.map { h.member(it)!! }
        assertEquals("the bots are a team", b1.team, b2.team)
        assertFalse(hs.client.feed.any { it.text.startsWith("${b1.name} פגע ב־${b2.name}") || it.text.startsWith("${b2.name} פגע ב־${b1.name}") })
        assertTrue(hs.client.feed.any { it.text.startsWith(b1.name) || it.text.startsWith(b2.name) })
        // Damage only counts between enemies; the feed shows hits.
        assertTrue(hs.client.feed.any { it.text.contains("פגע ב־") })
    }

    @Test
    fun aPlayerWhoLeavesIsOutAndSpectatorsFollow() {
        val net = Net()
        val hs = GroupSession.host(member("מארח"), transport = net.hostLink)
        net.host = hs
        val g1 = net.guest(join("שחר"))
        val g2 = net.guest(join("טל"))
        val watcher = net.guest(join("צופה", spectator = true))
        assertTrue(watcher.client.myId >= GroupMember.SPECTATOR_BASE)
        assertTrue(watcher.client.spectating)
        assertEquals(3, hs.host!!.fighters.size)
        val engines = listOf(engineFor(hs, "מארח"), engineFor(g1, "שחר"), engineFor(g2, "טל"))
        hs.hostAction { start() }
        assertEquals(GroupClient.Phase.FIGHT, watcher.client.phase)
        run(GroupRules.COUNTDOWN + 0.5f, listOf(hs, g1, g2, watcher), engines)
        // The host attacks: the spectator sees it fly.
        engines[0].me.mana = 100f
        assertNull(engines[0].castLocal(Spell.FIREBALL, true))
        assertTrue(watcher.client.flights.any { it.from == 0 })
        assertTrue(watcher.client.feed.any { it.minor && it.text.contains("כדור אש") })
        // Its target's phone resolves the hit and the attacker hears back.
        run(2f, listOf(hs, g1, g2, watcher), engines)
        assertTrue(watcher.client.feed.any { it.text.contains("מארח פגע ב־") || it.text.contains("חסם") })
        // שחר drops: it's out, the battle goes on between two.
        g1.transport!!.close()
        assertTrue(1 in hs.client.out)
        assertTrue(watcher.client.feed.any { it.text.contains("שחר התנתק") })
        assertEquals(GroupClient.Phase.FIGHT, hs.client.phase)
        // A spectator can't join the fighting.
        assertTrue(watcher.client.spectating)
        // טל loses all HP: the host wins.
        engines[2].me.hp = 0f
        run(0.5f, listOf(hs, g2, watcher), listOf(engines[0], engines[2]))
        val over = watcher.client.over
        assertNotNull(over)
        assertEquals(0, over!!.rows.first().id)
        assertTrue(hs.client.iWon(over))
        assertFalse(g2.client.iWon(over))
        assertEquals("🏆 מארח ניצח!", watcher.client.winnerLine(over))
    }

    @Test
    fun aFullRoomTurnsPlayersIntoSpectatorsOrAway() {
        val net = Net()
        val hs = GroupSession.host(member("מארח"), transport = net.hostLink)
        net.host = hs
        repeat(3) { net.guest(join("שחקן$it")) }
        val late = net.guest(join("מאחר"))
        assertEquals("no seat left", -1, late.client.welcome)
        val old = net.guest(GroupMsg.Join("ישן", 0, 0, 1, 0, 0, 0, "", false, 99))
        assertEquals("other versions are turned away", -1, old.client.welcome)
    }
}
