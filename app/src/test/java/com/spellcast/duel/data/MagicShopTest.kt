package com.spellcast.duel.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.game.Spell
import com.spellcast.duel.game.SpellUpgrades
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Magic points, buying upgrades, the daily reset and the starting balance of an old save. */
@RunWith(RobolectricTestRunner::class)
class MagicShopTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun existingPlayerGetsAFairStartAndSpendingNeverLowersTheLevel() = runBlocking {
        val repo = ProfileRepository(context)
        repo.clearForTest()
        val xp = Progression.totalXpForLevel(20) + 40
        repo.writeRaw("xp", xp)
        repo.writeRaw("save_version", 2)
        repo.migrate()
        var p = repo.profile.first()
        assertEquals(xp / 2, p.magicPoints)
        assertEquals(20, p.level)
        // Running the migration again doesn't give the bonus twice.
        repo.migrate()
        assertEquals(xp / 2, repo.profile.first().magicPoints)

        // Earned XP goes to both.
        repo.addXp(300)
        p = repo.profile.first()
        assertEquals(xp + 300, p.xp)
        assertEquals(xp / 2 + 300, p.magicPoints)

        // Buy Fireball as far as the points go; XP and level never move.
        val before = p.magicPoints
        var spent = 0
        while (true) {
            val lv = repo.profile.first().upgradeLevel(Spell.FIREBALL)
            val r = repo.buyUpgrade(Spell.FIREBALL)
            if (r != ProfileRepository.BuyResult.BOUGHT) break
            spent += SpellUpgrades.cost(lv)
        }
        p = repo.profile.first()
        assertTrue(p.upgradeLevel(Spell.FIREBALL) >= 3)
        assertEquals(before - spent, p.magicPoints)
        assertEquals(xp + 300, p.xp)
        assertEquals(20, p.level)
        assertEquals(p.upgradeLevel(Spell.FIREBALL), p.upgrades.level(Spell.FIREBALL))

        // A locked spell can't be bought.
        assertEquals(ProfileRepository.BuyResult.LOCKED, repo.buyUpgrade(Spell.NOVA))

        // The free reset gives everything back, once a day.
        assertTrue(p.canResetUpgrades(100))
        assertTrue(repo.resetUpgrades(today = 100))
        p = repo.profile.first()
        assertEquals(before, p.magicPoints)
        assertEquals(0, p.upgradeLevel(Spell.FIREBALL))
        repo.buyUpgrade(Spell.FIREBALL)
        assertFalse(repo.profile.first().canResetUpgrades(100))
        assertFalse(repo.resetUpgrades(today = 100))
        assertTrue(repo.resetUpgrades(today = 101))
    }

    @Test
    fun oldFiveLevelUpgradesAreKeptAndTheDifferenceComesBack() = runBlocking {
        val repo = ProfileRepository(context)
        repo.clearForTest()
        repo.writeRaw("xp", Progression.totalXpForLevel(30))
        repo.writeRaw("save_version", 3)
        repo.writeRaw("magic_points", 500)
        repo.writeRaw("spell_upgrades", "${Spell.FIREBALL.id}:5,${Spell.SHIELD.id}:2")
        repo.migrate()
        val p = repo.profile.first()
        assertEquals(5, p.upgradeLevel(Spell.FIREBALL))
        assertEquals(2, p.upgradeLevel(Spell.SHIELD))
        // Old prices: 3250 and 350. New: 910 and 230.
        assertEquals(500 + (3250 - 910) + (350 - 230), p.magicPoints)
        repo.migrate()
        assertEquals(500 + (3250 - 910) + (350 - 230), repo.profile.first().magicPoints)
        // Level 6 and beyond can now be bought.
        assertEquals(ProfileRepository.BuyResult.BOUGHT, repo.buyUpgrade(Spell.FIREBALL))
        assertEquals(6, repo.profile.first().upgradeLevel(Spell.FIREBALL))
    }

    @Test
    fun aNewPlayerStartsWithNothingAndEarnsPoints() = runBlocking {
        val repo = ProfileRepository(context)
        repo.clearForTest()
        repo.migrate()
        assertEquals(0, repo.profile.first().magicPoints)
        repo.addXp(120)
        assertEquals(120, repo.profile.first().magicPoints)
        assertEquals(ProfileRepository.BuyResult.BOUGHT, repo.buyUpgrade(Spell.FIREBALL))
        assertEquals(ProfileRepository.BuyResult.NOT_ENOUGH, repo.buyUpgrade(Spell.FIREBALL))
        // "קרב הוגן" is off by default: upgrades count against friends.
        assertFalse(repo.profile.first().fairPlay)
    }
}
