package com.spellcast.duel.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every mega boss is a real event: 4-5 phases, 6+ named abilities, art and lines. */
class MegaSpecTest {
    @Test
    fun everyChapterHasAFullMegaBoss() {
        assertEquals(Chapter.entries.size, Boss.megas.size)
        for (c in Chapter.entries) {
            val b = c.mega
            assertTrue(b.isMega)
            assertEquals(c, b.chapter)
            val spec = MegaSpec.of(b)
            assertTrue("${b.name} phases", spec.phases in 4..5)
            assertEquals(spec.phases, b.phases)
            assertTrue("${b.name} has ${spec.abilities.size} abilities", spec.abilities.size >= 6)
            for (a in spec.abilities) assertTrue("${b.name} names $a", spec.names[a]?.isNotBlank() == true)
            // Every phase brings something: no phase repeats the one before it exactly.
            for (i in 1 until spec.phases) assertTrue("${b.name} phase ${i + 1}", spec.phaseList[i].abilities != spec.phaseList[i - 1].abilities)
            assertTrue(spec.phaseWarnings.all { it.isNotBlank() } && spec.phaseLines.all { it.isNotBlank() })
            assertTrue(b.maxHp > Boss.campaign.maxOf { it.maxHp })
        }
    }
}
