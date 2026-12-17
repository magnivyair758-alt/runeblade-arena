package com.spellcast.duel.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.game.Combo
import com.spellcast.duel.game.Gear
import com.spellcast.duel.game.Hat
import com.spellcast.duel.game.RobeStyle
import com.spellcast.duel.game.Spell
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Saves from before Wind Blade (10) and Water Wave (11) were removed keep everything else. */
@RunWith(RobolectricTestRunner::class)
class SaveMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun removedSpellsLeaveTheLoadoutsAndCombosOfAnOldSave() = runBlocking {
        val repo = ProfileRepository(context)
        repo.clearForTest()
        // An old save: level 30 or so, Wind Blade and Water Wave in two loadouts and in the combo book.
        repo.writeRaw("xp", Progression.totalXpForLevel(30))
        repo.writeRaw("loadouts", "0,10,2,11,3,7,9|10,11|")
        repo.writeRaw("discovered_combos", "STEAM,TSUNAMI,ELECTRIC_STORM,FOREST_FIRE")
        repo.writeRaw("combo_counts", "STEAM:3,TSUNAMI:2,FOREST_FIRE:1")
        repo.writeRaw("spell_counts", "0:5,10:40,11:2")

        repo.migrate()
        val p = repo.profile.first()
        for (i in 0 until 2) {
            val l = p.loadout(i)
            assertEquals(Spell.LOADOUT_SIZE, l.size)
            assertEquals(l.size, l.distinct().size)
            assertTrue("loadout $i: $l", l.all { p.isUnlocked(it) })
            assertTrue(p.loadouts[i].none { it in Spell.REMOVED_IDS })
        }
        // The spells that were there stay, in their order; the two empty slots get other unlocked spells.
        assertEquals(listOf(Spell.FIREBALL, Spell.SHIELD, Spell.ICE, Spell.STONE_WALL, Spell.POISON_CLOUD), p.loadout(0).take(5))
        // A loadout that was never saved is still "the classic seven".
        assertTrue(p.loadouts.getOrNull(2).isNullOrEmpty())
        assertEquals(Spell.classic, p.loadout(2))

        assertEquals(setOf(Combo.STEAM, Combo.FOREST_FIRE), p.discoveredCombos)
        assertEquals(3, p.comboCounts[Combo.STEAM])
        assertFalse(p.spellCounts.keys.any { it in Spell.REMOVED_IDS })
        assertEquals(Spell.FIREBALL, p.favoriteSpell)

        // Running it again changes nothing.
        repo.migrate()
        assertEquals(p, repo.profile.first())
    }

    @Test
    fun oldSoundSwitchesBecomeVolumes() = runBlocking {
        val repo = ProfileRepository(context)
        repo.clearForTest()
        // A new player gets the default volumes.
        var p = repo.profile.first()
        assertEquals(DEFAULT_MUSIC_VOLUME, p.musicVolume)
        assertEquals(DEFAULT_SFX_VOLUME, p.sfxVolume)
        assertEquals(DEFAULT_VOICE_VOLUME, p.voiceVolume)
        // A save with the effects switched off and the music on.
        repo.writeRaw("sound", false)
        repo.writeRaw("music", true)
        repo.migrate()
        p = repo.profile.first()
        assertEquals(0f, p.sfxVolume)
        assertEquals(0f, p.voiceVolume)
        assertEquals(DEFAULT_MUSIC_VOLUME, p.musicVolume)
        // Music off: music volume 0. A slider value, once saved, wins over the old switch.
        repo.writeRaw("music", false)
        repo.setSfxVolume(0.4f)
        p = repo.profile.first()
        assertEquals(0f, p.musicVolume)
        assertEquals(0.4f, p.sfxVolume)
        assertEquals(0f, p.voiceVolume)
    }

    @Test
    fun boughtGearIsSavedAndOldGearKeepsWorking() = runBlocking {
        val repo = ProfileRepository(context)
        repo.clearForTest()
        // An old save wearing an old item, with points and no "gear_owned" key.
        repo.writeRaw("magic_points", 1000)
        var p = repo.profile.first()
        assertTrue(p.ownedGear.isEmpty())
        assertEquals(Gear.DEFAULT, p.gear)
        val beret = Hat.PLUMED_BERET
        val forest = RobeStyle.FOREST
        assertFalse(p.hatUnlocked(beret))
        assertEquals(ProfileRepository.BuyResult.NOT_ENOUGH, repo.buyGear(forest, 1200))
        assertEquals(ProfileRepository.BuyResult.BOUGHT, repo.buyGear(beret, 400))
        assertEquals(ProfileRepository.BuyResult.LOCKED, repo.buyGear(beret, 400))
        // A legendary earned item can't be bought.
        assertEquals(ProfileRepository.BuyResult.LOCKED, repo.buyGear(Hat.ARCHMAGE, 0))
        p = repo.profile.first()
        assertEquals(600, p.magicPoints)
        assertTrue(p.hatUnlocked(beret))
        assertFalse(beret.key in p.newGearKeys.toSet() - p.seenGear)
    }
}
