package com.spellcast.duel.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every boss has its own named attacks, and they really come in a fight. */
class BossSignatureTest {
    @Test
    fun everyBossHasItsOwnSignatureAttacks() {
        for (b in Boss.campaign) {
            val sigs = BossSignatures.of(b)
            val need = if (b.isFinal) 3 else 2
            assertTrue("${b.name}: ${sigs.size} signatures", sigs.size >= need)
            assertEquals("${b.name}: one pattern each", sigs.size, sigs.map { it.pattern }.toSet().size)
            for (s in sigs) assertTrue(s.name.isNotBlank())
        }
        val all = BossSignatures.all.values.flatten()
        // No two bosses share a name, nor a pattern with the same look.
        assertEquals(all.size, all.map { it.name }.toSet().size)
        assertEquals(all.size, all.map { it.pattern to it.shot }.toSet().size)
        // The Ice Witch alone uses Ice (it slows the player).
        assertTrue(all.filter { it.spell == Spell.ICE }.all { it in BossSignatures.of(Boss.ICE_WITCH) })
        // Mega bosses have their own 6+ abilities instead.
        for (m in Boss.megas) {
            assertTrue(BossSignatures.of(m).isEmpty())
            assertTrue(MegaSpec.of(m).abilities.size >= 6)
        }
    }

    @Test
    fun signatureAttacksAreUsedInEveryFight() {
        for (b in Boss.campaign) {
            val engine = DuelEngine(Wizard("me", 0, 0, 10), Wizard(b.hebrewName, b.robe, b.glow, 10))
            val brain = BossBrain(engine, b)
            repeat(200) { engine.update(1f / 60f) }
            var named = false
            var t = 0f
            while (t < 150f && brain.signaturesUsed < 2) {
                engine.me.hp = 100f; engine.me.mana = 100f
                engine.foe.hp = engine.foe.maxHp
                engine.update(1f / 60f); brain.update(1f / 60f)
                if (brain.signature != null && brain.warning?.startsWith(brain.signature!!.name) == true) named = true
                t += 1f / 60f
            }
            assertTrue("${b.name} used ${brain.signaturesUsed} signatures in 150 s", brain.signaturesUsed >= 2)
            assertTrue("${b.name} named its signature", named)
        }
    }
}
