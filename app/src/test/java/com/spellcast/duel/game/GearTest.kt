package com.spellcast.duel.game

import com.spellcast.duel.data.Profile
import com.spellcast.duel.data.SurvivalScore
import com.spellcast.duel.net.NetMsg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class GearTest {
    @Test
    fun enoughItemsWithUniqueIdsAndHebrewNames() {
        assertTrue(Hat.entries.size >= 20)
        assertTrue(RobeStyle.entries.size >= 20)
        assertTrue(Staff.entries.size >= 20)
        assertEquals(Hat.entries.size, Hat.entries.map { it.id }.toSet().size)
        assertEquals(RobeStyle.entries.size, RobeStyle.entries.map { it.id }.toSet().size)
        assertEquals(Staff.entries.size, Staff.entries.map { it.id }.toSet().size)
        val hebrew = Regex("[֐-׿]")
        for (n in Hat.entries.map { it.hebrewName } + RobeStyle.entries.map { it.hebrewName } + Staff.entries.map { it.hebrewName }) {
            assertTrue(n, hebrew.containsMatchIn(n))
        }
        // Every kind of unlock is used.
        val all = Hat.entries.map { it.unlock } + RobeStyle.entries.map { it.unlock } + Staff.entries.map { it.unlock }
        assertTrue(all.any { it is GearUnlock.Level })
        assertTrue(all.any { it is GearUnlock.BossWin })
        assertTrue(all.any { it is GearUnlock.Streak })
        assertTrue(all.any { it is GearUnlock.SurvivalWave })
        assertTrue(all.any { it is GearUnlock.Shop })
        assertTrue(all.any { it is GearUnlock.ChapterDone })
        assertTrue(all.any { it is GearUnlock.ThreeStars })
        assertTrue(all.any { it is GearUnlock.Feat })
        // Every rarity in every slot, keys are unique, and every set is complete.
        for (slot in GearSlot.entries) {
            val items = Gear.all.filter { it.slot == slot }
            assertEquals(Rarity.entries.toSet(), items.map { it.rarity }.toSet())
        }
        assertEquals(Gear.all.size, Gear.all.map { it.key }.toSet().size)
        for (set in GearSet.entries) {
            assertEquals(set.name, 1, Hat.entries.count { it.set == set })
            assertEquals(set.name, 1, RobeStyle.entries.count { it.set == set })
            assertEquals(set.name, 1, Staff.entries.count { it.set == set })
            assertEquals(set, Gear(set.hat, set.robe, set.staff).fullSet)
        }
        assertEquals(null, Gear.DEFAULT.fullSet)
    }

    @Test
    fun shopPricesFollowRarityAndLegendariesAreEarned() {
        val shop = Gear.shopItems
        assertTrue(shop.size >= 10)
        for (item in shop) {
            val price = (item.unlock as GearUnlock.Shop).price
            assertTrue(item.rarity != Rarity.LEGENDARY)
            assertEquals(item.hebrewName, GearPrices.of(item.rarity), price)
        }
        // The best legendary items come from mega bosses and hard challenges (or gold coins, never magic points).
        assertTrue(Gear.all.filter { it.rarity == Rarity.LEGENDARY }.all { it.unlock.isProgress || it.unlock is GearUnlock.Coins })
        // Daily deals: 3 different shop items, cheaper than usual, the same all day, changing over days.
        val today = Gear.dailyDeals(20_000)
        assertEquals(3, today.map { it.first }.toSet().size)
        assertEquals(today, Gear.dailyDeals(20_000))
        for ((item, price) in today) assertTrue(price < (item.unlock as GearUnlock.Shop).price && price > 0)
        assertTrue((20_001L..20_010L).any { Gear.dailyDeals(it) != today })
        // Bought items are unlocked, and only those.
        val p = Profile(ownedGear = setOf(Hat.PLUMED_BERET.key))
        assertTrue(p.hatUnlocked(Hat.PLUMED_BERET))
        assertFalse(p.hatUnlocked(Hat.SCHOLAR_CAP))
    }

    @Test
    fun unlocksFollowProgressAndLockedGearIsNotWorn() {
        val fresh = Profile(hatId = Hat.VOID_CROWN.id, robeStyleId = RobeStyle.COSMIC.id, staffId = Staff.STAR.id)
        assertEquals(Gear.DEFAULT, fresh.gear)
        assertTrue(fresh.newGear.isEmpty())
        val done = fresh.copy(
            campaignProgress = Boss.campaign.size, dailyBestStreak = 60, xp = 10_000_000,
            survivalScores = listOf(SurvivalScore("x", 9999, 40, 1)),
            bossStars = Boss.entries.associateWith { 3 },
            hardProgress = Boss.campaign.size, rushBest = Boss.campaign.size,
            ownedGear = (Gear.shopItems + Gear.coinItems).map { it.key }.toSet(),
        )
        // The campaign alone doesn't open the mega bosses' gear.
        val noMegas = done.copy(bossStars = emptyMap())
        assertTrue(!noMegas.hatUnlocked(Hat.TITAN_CROWN) && !noMegas.staffUnlocked(Staff.COLOSSUS))
        assertEquals(Gear(Hat.VOID_CROWN, RobeStyle.COSMIC, Staff.STAR), done.gear)
        assertTrue(Hat.entries.all { done.hatUnlocked(it) })
        assertTrue(RobeStyle.entries.all { done.robeStyleUnlocked(it) })
        assertTrue(Staff.entries.all { done.staffUnlocked(it) })
        val seen = done.copy(seenGear = done.newGearKeys.toSet())
        assertTrue(seen.newGear.isEmpty())
        // A single boss win opens its own items only.
        val dragon = Profile(campaignProgress = Boss.DRAGON.ordinal + 1)
        assertTrue(dragon.hatUnlocked(Hat.DRAGON_CROWN))
        assertFalse(dragon.hatUnlocked(Hat.HORNS))
        assertEquals(listOf(GearSlot.HAT to Hat.DRAGON_CROWN.hebrewName), Gear.rewardsOf(Boss.DRAGON))
    }

    @Test
    fun gearTravelsInTheHelloAndOldHellosStillWork() {
        val h = NetMsg.Hello("גבריאל", 3, 4, 20, 5, Hat.HORNS.id, RobeStyle.FLAME.id, Staff.KEY.id)
        assertEquals(h, NetMsg.decode(h.encode()))
        // A Hello from an older version (no gear bytes).
        val bos = ByteArrayOutputStream()
        DataOutputStream(bos).apply { writeByte(1); writeUTF("ישן"); writeByte(1); writeByte(2); writeByte(7); writeShort(4) }
        val old = NetMsg.decode(bos.toByteArray()) as NetMsg.Hello
        assertEquals(Gear.DEFAULT, Gear.of(old.hat, old.robeStyle, old.staff))
        assertEquals("ישן", old.name)
    }
}
