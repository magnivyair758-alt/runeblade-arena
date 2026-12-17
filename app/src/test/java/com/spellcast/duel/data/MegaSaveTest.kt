package com.spellcast.duel.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.game.Boss
import com.spellcast.duel.game.Chapter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Mega bosses: unlocked by the chapter's final, saved apart from the campaign order. */
@RunWith(RobolectricTestRunner::class)
class MegaSaveTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun megaWinIsSavedWithoutTouchingTheCampaign() = runBlocking {
        val repo = ProfileRepository(context)
        repo.clearForTest()
        val mega = Chapter.entries.first().mega
        var p = repo.profile.first()
        assertFalse(p.bossUnlocked(mega))
        assertFalse(p.bossDefeated(mega))

        // Beat the first chapter in order.
        val first = Chapter.entries.first()
        for (b in first.bosses) repo.recordBossFight(b, won = true, stars = 2)
        p = repo.profile.first()
        assertTrue(p.chapterDone(first))
        assertTrue(p.bossUnlocked(mega))
        assertFalse(p.bossDefeated(mega))
        assertFalse(p.hardUnlocked(mega))
        val progress = p.campaignProgress
        val stars = p.totalStars

        // A loss keeps it locked to "not beaten"; a win saves it.
        repo.recordBossFight(mega, won = false, stars = 0)
        assertFalse(repo.profile.first().bossDefeated(mega))
        val rec = repo.recordBossFight(mega, won = true, stars = 1)
        assertTrue(rec.firstClear)
        assertNull(rec.chapterDone)
        p = repo.profile.first()
        assertTrue(p.bossDefeated(mega))
        assertEquals(1, p.megaWins)
        assertEquals(1, p.stars(mega))
        // The campaign and its stars are unchanged.
        assertEquals(progress, p.campaignProgress)
        assertEquals(stars, p.totalStars)
        // A second win is not a first clear, but can raise the stars.
        val again = repo.recordBossFight(mega, won = true, stars = 3)
        assertFalse(again.firstClear)
        assertEquals(3, repo.profile.first().stars(mega))
        // Other megas are still locked.
        assertFalse(repo.profile.first().bossUnlocked(Boss.megas[1]))
    }
}
