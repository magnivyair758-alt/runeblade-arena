package com.spellcast.duel.net

import com.spellcast.duel.game.DuelEngine
import com.spellcast.duel.game.GroupHost
import com.spellcast.duel.game.Phase
import com.spellcast.duel.game.Spell
import com.spellcast.duel.game.UpgradeSet
import com.spellcast.duel.game.Wizard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/** "Fair battle" in PvP: upgrades count unless the host turns it on (or a phone is too old to know them). */
class FairPlayTest {
    private val ups = UpgradeSet(mapOf(Spell.FIREBALL to 5, Spell.SHIELD to 2))

    private fun hello(name: String, fair: Int, upgrades: String = ups.encode()) =
        NetMsg.Hello(name, 1, 2, 30, 6, upgrades = upgrades, fairPlay = fair)

    @Test
    fun helloCarriesUpgradesAndTheFairChoice() {
        val h = hello("מארח", NetMsg.FAIR_OFF)
        val back = NetMsg.decode(h.encode()) as NetMsg.Hello
        assertEquals(h, back)
        assertEquals(ups, UpgradeSet.parse(back.upgrades))
    }

    @Test
    fun anOlderHelloMeansFair() {
        // A Hello from the previous version: gear and colors but no upgrades.
        val bos = ByteArrayOutputStream()
        DataOutputStream(bos).apply {
            writeByte(1); writeUTF("ישן"); writeByte(1); writeByte(2); writeByte(7); writeShort(6)
            writeByte(0); writeByte(0); writeByte(0); writeUTF("")
        }
        val old = NetMsg.decode(bos.toByteArray()) as NetMsg.Hello
        assertEquals(NetMsg.FAIR_UNKNOWN, old.fairPlay)
        assertEquals("", old.upgrades)
        assertFalse(NetMsg.upgradesCount(hello("מארח", NetMsg.FAIR_OFF), old))
        assertFalse(NetMsg.upgradesCount(old, hello("אורח", NetMsg.FAIR_ON)))
    }

    @Test
    fun theHostDecides() {
        assertTrue(NetMsg.upgradesCount(hello("מארח", NetMsg.FAIR_OFF), hello("אורח", NetMsg.FAIR_ON)))
        assertFalse(NetMsg.upgradesCount(hello("מארח", NetMsg.FAIR_ON), hello("אורח", NetMsg.FAIR_OFF)))
        assertFalse(NetMsg.upgradesCount(hello("מארח", NetMsg.FAIR_OFF), null))
    }

    @Test
    fun aRemoteUpgradedFireballHitsHarder() {
        fun damage(set: UpgradeSet): Float {
            val w = { n: String -> Wizard(n, 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 60) }
            val e = DuelEngine(w("me"), w("foe"))
            e.foe.upgrades = set
            while (e.phase.value != Phase.FIGHT) e.update(0.1f)
            val before = e.me.hp
            e.remoteCast(1, Spell.FIREBALL, null, 0, 0f)
            repeat(150) { e.update(1f / 60f) }
            return before - e.me.hp
        }
        val plain = damage(UpgradeSet.NONE)
        val upgraded = damage(ups)
        assertTrue("plain $plain", plain > 0f)
        assertEquals(plain * ups.damageK(Spell.FIREBALL), upgraded, plain * 0.02f)
    }

    @Test
    fun groupRosterCarriesTheChoiceAndOldPhonesKeepItFair() {
        val host = GroupHost("1234", { _, _ -> })
        host.addHost(GroupMember(0, "מארח", 1, 1, 30, upgrades = ups.encode()))
        host.join(GroupMsg.Join("חדש", 0, 0, 5, 0, 0, 0, "", false, GroupHost.PROTOCOL_VERSION, ""))
        // Off by default: upgrades count unless the host turns the fair battle on.
        assertFalse(host.roster().fairPlay)
        host.setFairPlay(true)
        assertTrue(host.roster().fairPlay)
        assertFalse((GroupMsg.decode(host.roster().encode()) as GroupMsg.Roster).upgradesCount)
        host.setFairPlay(false)
        val r = GroupMsg.decode(host.roster().encode()) as GroupMsg.Roster
        assertFalse(r.fairPlay)
        assertTrue(r.upgradesCount)
        assertEquals(ups.encode(), r.members.first { it.id == 0 }.upgrades)
        // The host applies them itself too: a bot hit by the upgraded host's Fireball takes more.
        assertEquals(ups, host.upgradesOf(0))
        assertEquals(
            Spell.FIREBALL.damage * ups.damageK(Spell.FIREBALL),
            com.spellcast.duel.game.GroupRules.damageOf(Spell.FIREBALL, null, com.spellcast.duel.game.Combo.NONE, host.powerOf(0)), 0.001f,
        )
        // An older guest joins: its phone can't apply upgrades, so nobody's count.
        host.join(GroupMsg.Join("ישן", 0, 0, 5, 0, 0, 0, "", false, GroupHost.PROTOCOL_VERSION, null))
        val r2 = GroupMsg.decode(host.roster().encode()) as GroupMsg.Roster
        assertFalse(r2.fairPlay)
        assertFalse(r2.upgradesCount)
    }

    @Test
    fun olderJoinAndRosterStillDecode() {
        val bytes = GroupMsg.Join("ישן", 0, 0, 5, 0, 0, 0, "", false, 3, "x").encode()
        // Without the trailing upgrades: what an older phone sends.
        val old = GroupMsg.decode(bytes.copyOf(bytes.size - 3)) as GroupMsg.Join
        assertNull(old.upgrades)
        val rb = GroupMsg.Roster("1", 0, listOf(GroupMember(0, "א", 1, 1, 1)), fairPlay = false).encode()
        // fair flag (1) + upgrades UTF (2) + knowsUpgrades (1).
        val oldRoster = GroupMsg.decode(rb.copyOf(rb.size - 4)) as GroupMsg.Roster
        assertTrue(oldRoster.fairPlay)
        assertFalse(oldRoster.upgradesCount)
    }
}
