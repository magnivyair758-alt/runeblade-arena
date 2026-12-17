package com.spellcast.duel.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.game.ColorEffect
import com.spellcast.duel.game.Gear
import com.spellcast.duel.game.GearSet
import com.spellcast.duel.game.GearSlot
import com.spellcast.duel.game.GearUnlock
import com.spellcast.duel.game.Hat
import com.spellcast.duel.game.Rarity
import com.spellcast.duel.game.Staff
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

/** Items sold only for gold coins: full outfit sets, legendary staffs and spell trail effects. */
@RunWith(RobolectricTestRunner::class)
class CoinShopTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun theCatalogHasSetsStaffsAndEffects() {
        val items = Gear.coinItems
        assertTrue(items.size >= 8)
        for (set in listOf(GearSet.SUN, GearSet.AURORA)) {
            for (slot in GearSlot.entries) assertTrue("$set $slot", items.any { it.set == set && it.slot == slot })
        }
        assertTrue(items.count { it.slot == GearSlot.STAFF && it.rarity == Rarity.LEGENDARY } >= 3)
        for (item in items) {
            assertFalse(item.unlock.isProgress)
            assertTrue((item.unlock as GearUnlock.Coins).price > 0)
            assertTrue(item.hebrewName.isNotBlank())
        }
        // Not in the magic-point shop or its daily deals, and no computer wizard ever wears one.
        assertTrue(Gear.shopItems.none { it.unlock is GearUnlock.Coins })
        val rnd = Random(7)
        repeat(500) {
            val g = Gear.randomFor(3, rnd)
            assertTrue(listOf(g.hat, g.robe, g.staff).none { it.unlock is GearUnlock.Coins })
        }
        val effects = ColorEffect.entries.filter { it.coinPrice != null }
        assertTrue(effects.size >= 3)
        assertEquals(ColorEffect.entries.size, ColorEffect.entries.map { it.id }.toSet().size)
    }

    @Test
    fun buyingSpendsCoinsOnceAndUnlocks() = runBlocking {
        val repo = ProfileRepository(context)
        repo.clearForTest()
        repo.migrate()
        val crown = Hat.SUN_CROWN
        val price = (crown.unlock as GearUnlock.Coins).price
        assertFalse(repo.profile.first().gearUnlocked(crown))
        assertEquals(ProfileRepository.BuyResult.NOT_ENOUGH, repo.buyWithCoins(crown))
        repo.addCoins(price + 50)
        assertEquals(ProfileRepository.BuyResult.BOUGHT, repo.buyWithCoins(crown))
        var p = repo.profile.first()
        assertTrue(p.gearUnlocked(crown))
        assertEquals(50, p.goldCoins)
        // Buying again costs nothing more; magic-point purchases don't touch coin items.
        assertEquals(ProfileRepository.BuyResult.LOCKED, repo.buyWithCoins(crown))
        assertEquals(ProfileRepository.BuyResult.LOCKED, repo.buyGear(Staff.COMET, 1))
        assertEquals(50, repo.profile.first().goldCoins)
        // A bought item can be worn.
        repo.setGear(crown.slot, crown.id)
        assertEquals(crown, repo.profile.first().gear.hat)

        // Effects.
        val e = ColorEffect.AURORA
        assertFalse(p.effectUnlocked(e))
        assertEquals(ProfileRepository.BuyResult.NOT_ENOUGH, repo.buyEffect(e))
        repo.addCoins(e.coinPrice!!)
        assertEquals(ProfileRepository.BuyResult.BOUGHT, repo.buyEffect(e))
        p = repo.profile.first()
        assertTrue(p.effectUnlocked(e))
        assertFalse(p.effectUnlocked(ColorEffect.STARDUST))
        assertEquals(50, p.goldCoins)
        assertEquals(ProfileRepository.BuyResult.LOCKED, repo.buyEffect(ColorEffect.RAINBOW))
    }
}
