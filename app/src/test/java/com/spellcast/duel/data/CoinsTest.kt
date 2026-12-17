package com.spellcast.duel.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.game.Boss
import com.spellcast.duel.game.BossDifficulty
import com.spellcast.duel.game.Coins
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Gold coins: harder fights pay more, repeats pay less, and old saves get their coins once. */
@RunWith(RobolectricTestRunner::class)
class CoinsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun harderBossesPayMore() {
        val first = Boss.campaign.first()
        val late = Boss.campaign.last()
        val mega = Boss.megas.first()
        assertTrue(Coins.bossBase(late) > Coins.bossBase(first))
        assertTrue(Coins.bossBase(mega) > Coins.bossBase(late))
        // A chapter's final pays more than the boss before it.
        val final = Boss.campaign.first { it.isFinal }
        assertTrue(Coins.bossBase(final) > Coins.bossBase(Boss.campaign[final.ordinal - 1]))
    }

    @Test
    fun firstKillsAndThreeStarsPayMoreRepeatsLess() {
        val b = Boss.campaign[10]
        val n = BossDifficulty.NORMAL
        val firstKill = Coins.forBoss(b, true, 2, false, n)
        val repeat = Coins.forBoss(b, false, 2, false, n)
        val threeStars = Coins.forBoss(b, true, 3, true, n)
        assertTrue("$firstKill vs $repeat", firstKill >= repeat * 8)
        assertTrue(threeStars > firstKill)
        assertTrue(repeat >= 2)
        // Easy mode pays less, Hard Mode more.
        assertTrue(Coins.forBoss(b, true, 2, false, BossDifficulty.EASY) < firstKill)
        assertTrue(Coins.forBoss(b, true, 2, false, BossDifficulty.HARD) > firstKill)
    }

    @Test
    fun survivalRushAndDailyPay() {
        assertEquals(0, Coins.forSurvival(0, 0))
        assertTrue(Coins.forSurvival(20, 100) > Coins.forSurvival(10, 50) * 2 - 1)
        assertTrue(Coins.forRush(9, true, true, false) > Coins.forRush(9, false, true, false))
        assertTrue(Coins.forRush(3, false, false, true) > Coins.forRush(3, false, false, false))
        assertTrue(Coins.forDaily(30) > Coins.forDaily(1))
        assertEquals(Coins.forDaily(30), Coins.forDaily(300))
    }

    @Test
    fun oldSavesGetCoinsForBeatenBossesOnce() = runBlocking {
        val repo = ProfileRepository(context)
        repo.clearForTest()
        // A save from before coins: 12 campaign bosses beaten, one with three stars.
        repo.writeRaw("save_version", 4)
        repo.writeRaw("campaign_progress", 12)
        repo.writeRaw("boss_stars", "${Boss.campaign[0].name}:3,${Boss.campaign[1].name}:2")
        repo.migrate()
        val p = repo.profile.first()
        val expected = (0 until 12).sumOf { Coins.bossBase(Boss.campaign[it]) * 3 } + Coins.bossBase(Boss.campaign[0])
        assertEquals(expected, p.goldCoins)
        // Running again gives nothing more; spending works and never goes below zero.
        repo.migrate()
        assertEquals(expected, repo.profile.first().goldCoins)
        assertEquals(expected - 10, repo.addCoins(-10))
        assertEquals(0, repo.addCoins(-1_000_000))
    }

    @Test
    fun aNewPlayerStartsWithNoCoins() = runBlocking {
        val repo = ProfileRepository(context)
        repo.clearForTest()
        repo.migrate()
        assertEquals(0, repo.profile.first().goldCoins)
        assertEquals(25, repo.addCoins(25))
    }
}
