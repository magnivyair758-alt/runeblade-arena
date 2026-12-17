package com.spellcast.duel.audio

import com.spellcast.duel.game.Element
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The layered element sounds and the voices are real, clean and quick to make. */
class SynthTest {
    private fun check(name: String, x: FloatArray, maxSec: Float) {
        assertTrue("$name is empty", x.size > SoundEngine.RATE / 20)
        assertTrue("$name is too long", x.size <= SoundEngine.RATE * maxSec)
        var peak = 0f
        for (v in x) {
            assertTrue("$name has a bad sample", v.isFinite())
            peak = maxOf(peak, abs(v))
        }
        assertTrue("$name is silent ($peak)", peak > 0.05f)
        assertTrue("$name clips ($peak)", peak <= 1.6f)
    }

    @Test
    fun everyElementHasLayeredSounds() {
        val t0 = System.nanoTime()
        for (e in Element.entries) {
            val kit = ElementSounds.kit(e)
            check("$e charge", kit.charge, 2f)
            check("$e travel", kit.travel, 2f)
            kit.impacts.forEachIndexed { i, x -> check("$e impact $i", x, 3f) }
        }
        for (k in 0 until 3) check("boom $k", ElementSounds.subBoom(k), 1f)
        for (v in Vocal.entries) Vocals.build(v).forEachIndexed { i, x -> check("$v $i", x, 3f) }
        val sec = (System.nanoTime() - t0) / 1e9
        assertTrue("synthesis took $sec s", sec < 20)
    }
}
