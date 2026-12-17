package com.spellcast.duel.data

import com.spellcast.duel.game.Boss
import com.spellcast.duel.game.Chapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saves from before chapters 6-9 keep everything they had earned. */
class ExpansionSaveTest {
    @Test
    fun oldCompleteSaveKeepsItsTitlesAndOpensTheNewChapters() {
        val old = Profile(campaignProgress = 30, hardProgress = 30, rushBest = 30, rushBestSeconds = 1500)
        assertTrue(old.campaignComplete)
        assertFalse(old.campaignAllComplete)
        assertTrue(old.hardComplete)
        assertTrue(old.rushComplete)
        assertFalse(old.hardFullComplete)
        assertFalse(old.rushFullComplete)
        assertEquals(HARD_TITLE, old.title)
        assertTrue(old.chapterUnlocked(Chapter.FOREST))
        assertTrue(old.bossUnlocked(Boss.DRYAD))
        assertFalse(old.chapterUnlocked(Chapter.DEPTHS))
        // Hard Mode of a new boss waits for its normal victory.
        assertFalse(old.hardUnlocked(Boss.DRYAD))
        assertTrue(old.hardUnlocked(Boss.CHAOS_GOD))
        assertEquals(30, old.rushBosses.size)
        assertEquals(5, old.rushShortBosses.size)
    }

    @Test
    fun theVoidGivesTheMasterTitle() {
        val all = Profile(campaignProgress = Boss.campaign.size)
        assertTrue(all.campaignAllComplete)
        assertEquals("שליט הקסם", all.title)
        assertEquals(Boss.campaign.size, all.rushBosses.size)
        assertEquals(Chapter.entries.size, all.rushShortBosses.size)
        val legend = all.copy(hardProgress = Boss.campaign.size)
        assertEquals(HARD_FULL_TITLE, legend.title)
        assertTrue(legend.hardUnlocked(Boss.THE_VOID))
    }

    @Test
    fun aNewPlayerHasNoTitle() {
        val p = Profile()
        assertNull(p.title)
        assertFalse(p.campaignComplete)
        assertTrue(p.rushShortBosses.isEmpty())
    }

    @Test
    fun everyBossHasLinesArtHintsAndPhases() {
        for (b in Boss.campaign) {
            for (m in com.spellcast.duel.game.AiLines.Moment.entries) {
                if (m.name in setOf("START", "HIT_YOU", "GOT_HIT", "BLOCKED", "LOW_HP", "WIN", "LOSE")) {
                    assertTrue("$b $m", com.spellcast.duel.game.BossLines.pick(b, m).isNotBlank())
                }
            }
        }
        assertEquals(5, Boss.THE_VOID.phases)
        assertEquals(9, Boss.finals.size)
    }
}
