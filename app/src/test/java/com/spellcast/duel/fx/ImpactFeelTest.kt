package com.spellcast.duel.fx

import com.spellcast.duel.audio.Haptics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Hit-stop timing and vibrations that grow with the hit. */
@RunWith(RobolectricTestRunner::class)
class ImpactFeelTest {
    @Test
    fun hitStopLastsAFewFramesAndNeverLong() {
        val s = ScreenFx()
        assertFalse(s.stopped)
        s.hitStop(0.07f)
        assertTrue(s.stopped)
        s.update(0.05f)
        assertTrue(s.stopped)
        s.update(0.03f)
        assertFalse(s.stopped)
        // Asking for a long freeze still gives at most 0.1 s.
        s.hitStop(2f)
        s.update(0.11f)
        assertFalse(s.stopped)
        s.hitStop(0.06f); s.reset()
        assertFalse(s.stopped)
    }

    private fun energy(p: Pair<LongArray, IntArray>): Long {
        assertEquals(p.first.size, p.second.size)
        assertTrue(p.second.all { it in 0..255 })
        return p.first.indices.sumOf { p.first[it] * p.second[it] }
    }

    @Test
    fun strongerHitsVibrateHarder() {
        var lastTaken = -1L
        var lastDealt = -1L
        for (i in 0..10) {
            val st = i / 10f
            val taken = energy(Haptics.hitTakenPattern(st))
            val dealt = energy(Haptics.hitDealtPattern(st))
            assertTrue("taken at $st", taken > lastTaken)
            assertTrue("dealt at $st", dealt > lastDealt)
            lastTaken = taken; lastDealt = dealt
        }
        // Being hit always shakes more than hitting.
        assertTrue(energy(Haptics.hitTakenPattern(0.5f)) > energy(Haptics.hitDealtPattern(0.5f)))
    }
}
