package com.spellcast.duel.game

import com.spellcast.duel.data.Profile
import com.spellcast.duel.net.NetMsg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpellColorsTest {
    private val mine = SpellPalette.DEFAULT
        .with(Spell.FIREBALL, SpellLook(0xFF3A6BFF.toInt()))
        .with(Spell.ICE, SpellLook(null, ColorEffect.GOLDEN))
        .with(Spell.LIGHTNING, SpellLook(0xFFFF6AD8.toInt(), ColorEffect.RAINBOW))

    @Test
    fun paletteSavesAndLoads() {
        assertEquals(mine, SpellPalette.decode(mine.encode()))
        assertEquals(SpellPalette.DEFAULT, SpellPalette.decode(null))
        assertEquals(SpellPalette.DEFAULT, SpellPalette.decode("garbage,1:zz"))
        // Back to the original color removes the entry.
        assertTrue(mine.with(Spell.FIREBALL, SpellLook()).looks[Spell.FIREBALL] == null)
    }

    @Test
    fun spellColorsFollowTheActivePalette() {
        assertNull(SpellColors.current)
        assertEquals(Spell.FIREBALL.baseColor, Spell.FIREBALL.color)
        SpellColors.using(mine) {
            assertEquals(0xFF3A6BFF.toInt(), Spell.FIREBALL.color)
            assertEquals(0xFFFFC23A.toInt(), Spell.ICE.color)
            // Untouched spells keep their own colors.
            assertEquals(Spell.HEAL.baseColor, Spell.HEAL.color)
        }
        assertNull(SpellColors.current)
        assertEquals(Spell.ICE.baseGlow, Spell.ICE.glow)
    }

    @Test
    fun lockedEffectsFallBackToTheColor() {
        val p = Profile(spellLooks = mine)
        assertEquals(ColorEffect.NONE, p.spellPalette.effect(Spell.ICE))
        assertEquals(null, p.spellPalette.looks[Spell.ICE]) // gold without a color: nothing left
        assertEquals(SpellLook(0xFFFF6AD8.toInt()), p.spellPalette.looks[Spell.LIGHTNING])
        val all = p.copy(campaignProgress = Boss.campaign.size, dailyBestStreak = 7)
        assertEquals(mine, all.spellPalette)
    }

    @Test
    fun colorsTravelWithTheHello() {
        val h = NetMsg.Hello("א", 1, 2, 3, 5, 1, 2, 3, mine.encode())
        val back = NetMsg.decode(h.encode()) as NetMsg.Hello
        assertEquals(h, back)
        assertEquals(mine, SpellPalette.decode(back.colors))
    }

    @Test
    fun hsvRoundTrips() {
        for (h in listOf(0f, 60f, 120f, 200f, 300f)) assertEquals(h, SpellColors.hueOf(SpellColors.hsv(h, 1f, 1f)), 1.5f)
        assertEquals(0xFFFF0000.toInt(), SpellColors.hsv(0f, 1f, 1f))
    }
}
