package com.spellcast.duel.audio

import com.spellcast.duel.audio.SoundEngine.RATE
import com.spellcast.duel.audio.SoundEngine.boom
import com.spellcast.duel.audio.SoundEngine.bubble
import com.spellcast.duel.audio.SoundEngine.buzz
import com.spellcast.duel.audio.SoundEngine.chimes
import com.spellcast.duel.audio.SoundEngine.choirChord
import com.spellcast.duel.audio.SoundEngine.crackle
import com.spellcast.duel.audio.SoundEngine.drip
import com.spellcast.duel.audio.SoundEngine.env
import com.spellcast.duel.audio.SoundEngine.layer
import com.spellcast.duel.audio.SoundEngine.n
import com.spellcast.duel.audio.SoundEngine.noise
import com.spellcast.duel.audio.SoundEngine.reverb
import com.spellcast.duel.audio.SoundEngine.rumble
import com.spellcast.duel.audio.SoundEngine.rustle
import com.spellcast.duel.audio.SoundEngine.sweep
import com.spellcast.duel.audio.SoundEngine.tick
import com.spellcast.duel.audio.SoundEngine.whoosh
import com.spellcast.duel.audio.SoundEngine.wind
import com.spellcast.duel.game.Element
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * The layered sounds of each element: a charge-up for the cast, a whoosh for the flight and a
 * few impact variants (so repeated hits do not sound alike), plus a shared low "boom" layer that
 * goes under strong hits. All synthesized from the same generators as the rest of the game.
 */
internal object ElementSounds {
    class Kit(val charge: FloatArray, val travel: FloatArray, val impacts: Array<FloatArray>)

    fun kit(e: Element): Kit = Kit(charge(e), travel(e), Array(2) { impact(e) })

    /** A deep sub-bass thump with a punchy click; [k] varies its pitch. */
    fun subBoom(k: Int): FloatArray {
        val len = n(0.75f)
        val out = FloatArray(len)
        val f0 = 62f + k * 7f
        var ph = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / RATE
            val f = f0 * exp(-t * 2.2f) + 30f
            ph += 2 * PI * f / RATE
            val body = sin(ph).toFloat() + 0.45f * sin(2 * ph).toFloat() // the octave is what phone speakers can play
            val a = (t / 0.006f).coerceAtMost(1f) * exp(-t * 4.2f)
            val click = if (t < 0.012f) noise() * (1f - t / 0.012f) * 0.5f else 0f
            out[i] = tanh((body * a + click) * 1.8f) * 0.9f
        }
        return out
    }

    /**
     * A boss winding up a big attack: a rising, swelling riser (noise and a detuned tone climbing
     * together) with a heartbeat-like pulse that speeds up. Two seconds; played faster or slower
     * to fit the wind-up.
     */
    fun bossRiser(): FloatArray {
        val sec = 2f
        val len = n(sec)
        val out = FloatArray(len)
        val band = Band()
        var p1 = 0.0; var p2 = 0.0
        var pulse = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val f = 70f * (8f).pow(t)
            p1 += 2 * PI * f / RATE; p2 += 2 * PI * f * 1.012 / RATE
            pulse += 2 * PI * (3.0 + 11.0 * t * t) / RATE
            val beat = 0.55f + 0.45f * (0.5f + 0.5f * sin(pulse).toFloat()).pow(3)
            val tone = (sin(p1).toFloat() + sin(p2).toFloat()) * 0.22f
            val air = band.bp(noise(), 300f + 3200f * t, 4f) * 0.8f
            out[i] = tanh((tone + air) * beat * 1.6f) * t.pow(1.4f) * 0.9f
        }
        return out
    }

    // ------------------------------------------------------------------
    // Cast: a short rising charge in the element's character.
    // ------------------------------------------------------------------

    private fun charge(e: Element): FloatArray = when (e) {
        Element.FIRE -> layer(0.6f, roar(0.55f, 140f, 520f, 0.9f, rising = true) to 0f, crackle(0.5f, 60f, 0.35f) to 0.05f)
        Element.ICE -> reverb(layer(0.6f, chimes(floatArrayOf(1568f, 2093f, 2637f, 3136f), 0.07f, 0.55f, soft = true) to 0f, hiss(0.5f, 5000f, 0.25f, rising = true) to 0f), 0.35f)
        Element.LIGHTNING -> layer(0.6f, whine(0.5f, 180f, 1300f, 0.35f) to 0f, buzz(0.5f, 95f, 0.18f) to 0.05f, crackle(0.5f, 140f, 0.25f) to 0.1f)
        Element.EARTH -> layer(0.6f, grind(0.55f, 0.9f) to 0f, rumble(0.5f, 0.5f) to 0.05f)
        Element.WATER -> layer(0.6f, bubble(300f) to 0f, bubble(380f) to 0.1f, bubble(470f) to 0.2f, bubble(560f) to 0.3f, whoosh(0.5f, 200f, 900f) to 0f)
        Element.AIR -> layer(0.6f, wind(0.55f, 0.9f) to 0f, whistle(0.5f, 900f, 1800f, 0.12f) to 0.05f)
        Element.NATURE -> reverb(layer(0.6f, rustle() to 0f, rustle() to 0.15f, chimes(floatArrayOf(659f, 784f, 988f), 0.08f, 0.5f, soft = true) to 0.1f), 0.3f)
        Element.SHADOW -> reverb(layer(0.7f, whisper(0.65f, 0.9f) to 0f, sweep(0.6f, 110f, 70f, 0.25f, 5f) to 0f), 0.45f)
        Element.LIGHT -> reverb(layer(0.6f, sweep(0.5f, 900f, 2600f, 0.12f, 6f) to 0f, chimes(floatArrayOf(2093f, 2637f, 3136f), 0.05f, 0.5f) to 0.15f), 0.45f)
        Element.ARCANE -> reverb(layer(0.6f, arcaneHum(0.55f, 110f, 220f) to 0f, sweep(0.45f, 440f, 1320f, 0.08f, 9f) to 0.05f), 0.4f)
        Element.TIME -> reverb(layer(0.6f, tick(2400f) to 0f, tick(2400f) to 0.16f, tick(2400f) to 0.28f, tick(2400f) to 0.37f, tick(3200f) to 0.44f, sweep(0.4f, 600f, 1200f, 0.08f, 0f) to 0.1f), 0.4f)
    }

    // ------------------------------------------------------------------
    // Travel: a whoosh that carries the element's color.
    // ------------------------------------------------------------------

    private fun travel(e: Element): FloatArray = when (e) {
        Element.FIRE -> layer(0.7f, roar(0.65f, 180f, 900f, 0.8f, rising = false) to 0f, crackle(0.6f, 90f, 0.3f) to 0f)
        Element.ICE -> layer(0.7f, hiss(0.65f, 6000f, 0.35f, rising = false) to 0f, whoosh(0.6f, 900f, 3200f) to 0f, chimes(floatArrayOf(3520f), 0f, 0.4f, soft = true) to 0.2f)
        Element.LIGHTNING -> layer(0.6f, crackle(0.55f, 260f, 0.45f) to 0f, buzz(0.55f, 120f, 0.2f) to 0f)
        Element.EARTH -> layer(0.7f, whoosh(0.65f, 120f, 600f) to 0f, rumble(0.6f, 0.45f) to 0f)
        Element.WATER -> layer(0.7f, whoosh(0.65f, 250f, 1300f) to 0f, bubble(420f) to 0.25f)
        Element.AIR -> layer(0.7f, whistle(0.65f, 1200f, 2400f, 0.1f) to 0f, wind(0.6f, 0.6f) to 0f)
        Element.NATURE -> layer(0.7f, whoosh(0.6f, 300f, 1500f) to 0f, rustle() to 0.1f)
        Element.SHADOW -> layer(0.8f, whoosh(0.7f, 90f, 500f) to 0f, whisper(0.7f, 0.5f) to 0f)
        Element.LIGHT -> layer(0.7f, whoosh(0.6f, 1200f, 4200f) to 0f, sweep(0.6f, 1760f, 2093f, 0.05f, 7f) to 0f)
        Element.ARCANE -> layer(0.7f, whoosh(0.6f, 400f, 2200f) to 0f, arcaneHum(0.6f, 165f, 165f) to 0f)
        Element.TIME -> layer(0.7f, whoosh(0.6f, 500f, 2600f) to 0f, tick(2800f) to 0.2f, tick(2800f) to 0.4f)
    }

    // ------------------------------------------------------------------
    // Impact: the body of the hit and the element's remains.
    // ------------------------------------------------------------------

    private fun impact(e: Element): FloatArray {
        val v = 0.9f + Random.nextFloat() * 0.2f // each variant is built a little differently
        return when (e) {
            Element.FIRE -> reverb(layer(1.3f, boom(0.7f, 95f * v, 0.7f) to 0f, roar(0.9f, 160f * v, 700f, 1.1f, rising = false) to 0f, crackle(1.2f, 55f, 0.4f) to 0.1f), 0.25f)
            Element.ICE -> reverb(layer(1.2f, shatter(0.9f, v) to 0f, boom(0.35f, 140f * v, 0.3f) to 0f, chimes(floatArrayOf(2637f * v, 3520f * v), 0.05f, 0.7f, soft = true) to 0.08f), 0.4f)
            Element.LIGHTNING -> reverb(layer(1.6f, zapCrack(0.25f) to 0f, thunder(1.4f, v) to 0.04f), 0.35f)
            Element.EARTH -> reverb(layer(1.3f, boom(0.9f, 70f * v, 1f) to 0f, gravel(0.9f) to 0.03f, rumble(1f, 0.6f) to 0f), 0.25f)
            Element.WATER -> reverb(layer(1.1f, splash(0.7f, v) to 0f, drip(800f * v) to 0.2f, drip(1100f * v) to 0.32f, drip(950f * v) to 0.45f), 0.3f)
            Element.AIR -> reverb(layer(1.0f, gust(0.8f, v) to 0f, boom(0.4f, 110f * v, 0.4f) to 0f), 0.3f)
            Element.NATURE -> reverb(layer(1.0f, crackle(0.5f, 160f, 0.55f) to 0f, boom(0.5f, 100f * v, 0.6f) to 0f, rustle() to 0.05f), 0.25f)
            Element.SHADOW -> reverb(layer(1.4f, boom(0.8f, 75f * v, 0.5f) to 0f, whisper(1.0f, 1.1f) to 0f, sweep(0.9f, 220f * v, 55f, 0.25f, 3f) to 0f), 0.55f)
            Element.LIGHT -> reverb(layer(1.4f, chimes(floatArrayOf(2093f * v, 2637f * v, 3136f * v, 4186f * v), 0.025f, 1.1f) to 0f, choirChord(floatArrayOf(523.3f, 659.3f, 784f), 0.9f) to 0f, boom(0.4f, 120f, 0.3f) to 0f), 0.5f)
            Element.ARCANE -> reverb(layer(1.2f, sweep(0.45f, 1800f * v, 300f, 0.25f, 0f) to 0f, arcaneHum(0.9f, 110f * v, 55f) to 0f, boom(0.5f, 100f * v, 0.5f) to 0f), 0.45f)
            Element.TIME -> reverb(layer(1.4f, bell(1.2f, 660f * v) to 0f, tick(3000f) to 0f, tick(2400f) to 0.06f, boom(0.45f, 110f, 0.4f) to 0f), 0.5f)
        }
    }

    // ------------------------------------------------------------------
    // Building blocks.
    // ------------------------------------------------------------------

    /** A roaring flame: low band-passed noise, its center gliding between [f0] and [f1]. */
    private fun roar(sec: Float, f0: Float, f1: Float, amp: Float, rising: Boolean): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var low = 0f; var band = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val f = if (rising) f0 + (f1 - f0) * t else f1 + (f0 - f1) * t
            val fc = 2f * sin(PI * f / RATE).toFloat()
            val high = noise() - low - 0.45f * band
            band += fc * high; low += fc * band
            val flicker = 0.75f + 0.25f * sin(2 * PI * 17 * i / RATE).toFloat()
            val shape = if (rising) t.pow(1.5f) * (1f - t).pow(0.3f) * 2f else env(i, len, 0.05f, 1.6f)
            out[i] = tanh(band * 2.2f) * amp * flicker * shape
        }
        return out
    }

    /** Frosty hiss: high-passed noise, rising or fading. */
    private fun hiss(sec: Float, center: Float, amp: Float, rising: Boolean): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var low = 0f; var band = 0f
        val fc = 2f * sin(PI * center / RATE).toFloat()
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val high = noise() - low - 0.7f * band
            band += fc * high; low += fc * band
            out[i] = (high * 0.4f + band * 0.6f) * amp * if (rising) t * t else env(i, len, 0.1f, 2f)
        }
        return out
    }

    /** A rising electric whine with a fast warble. */
    private fun whine(sec: Float, f0: Float, f1: Float, amp: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var ph = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val f = f0 * (f1 / f0).pow(t) * (1f + 0.02f * sin(2 * PI * 31 * i / RATE).toFloat())
            ph += 2 * PI * f / RATE
            val saw = (2.0 * (ph / (2 * PI) - Math.floor(ph / (2 * PI) + 0.5))).toFloat()
            out[i] = saw * amp * t.pow(0.8f) * (1f - t).pow(0.2f)
        }
        return out
    }

    /** Stone grinding on stone. */
    private fun grind(sec: Float, amp: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var low = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / len
            low += (noise() - low) * 0.03f
            val judder = 0.5f + 0.5f * sin(2 * PI * (11 + 9 * t) * i / RATE).toFloat()
            out[i] = low * 5f * judder * amp * t.pow(0.7f) * (1f - t).pow(0.3f)
        }
        return out
    }

    /** A thin whistle sliding from [f0] to [f1]. */
    private fun whistle(sec: Float, f0: Float, f1: Float, amp: Float): FloatArray = sweep(sec, f0, f1, amp, 5f)

    /**
     * A breathy whisper: noise through two moving vowel-like bands, in syllables, with a hiss on
     * top. Shadow's voice.
     */
    internal fun whisper(sec: Float, amp: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        val a = Band(); val b = Band(); val s = Band()
        val rate = 5f + Random.nextFloat() * 3f
        val seed = Random.nextFloat() * 6f
        for (i in 0 until len) {
            val t = i.toFloat() / RATE
            val f1 = 600f + 300f * sin(2 * PI * 1.3 * t + seed).toFloat()
            val f2 = 1500f + 700f * sin(2 * PI * 0.9 * t + seed * 2).toFloat()
            val x = noise()
            val syll = (0.5f + 0.5f * sin(2 * PI * rate * t + seed).toFloat()).pow(2)
            val v = a.bp(x, f1, 8f) * 1.2f + b.bp(x, f2, 10f) * 0.9f + s.bp(x, 5200f, 3f) * 0.35f
            out[i] = v * syll * amp * env(i, len, 0.25f, 1.2f)
        }
        return out
    }

    /** A detuned, phasing hum: arcane power. */
    private fun arcaneHum(sec: Float, f0: Float, f1: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var p1 = 0.0; var p2 = 0.0; var p3 = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val f = f0 * (f1 / f0).pow(t)
            p1 += 2 * PI * f / RATE; p2 += 2 * PI * f * 1.007 / RATE; p3 += 2 * PI * f * 2.003 / RATE
            val s = sin(p1).toFloat() + sin(p2).toFloat() + 0.5f * sin(p3).toFloat()
            out[i] = s * 0.18f * (0.7f + 0.3f * sin(2 * PI * 6 * i / RATE).toFloat()) * env(i, len, 0.3f, 1.2f)
        }
        return out
    }

    /** Ice breaking: a sharp crack, crunchy noise and a shower of bright detuned pings. */
    private fun shatter(sec: Float, v: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        val crack = n(0.03f)
        for (i in 0 until crack) out[i] += noise() * (1f - i.toFloat() / crack)
        val crunch = crackle(0.25f, 400f, 0.35f)
        for (i in crunch.indices) out[i] += crunch[i]
        repeat(28) {
            val start = n(Random.nextFloat().pow(2) * 0.5f)
            val f = (2600f + Random.nextFloat() * 5200f) * v
            val dur = n(0.06f + Random.nextFloat() * 0.2f)
            val a = 0.07f + Random.nextFloat() * 0.1f
            for (k in 0 until dur) {
                if (start + k >= len) break
                val t = k.toFloat() / RATE
                out[start + k] += (sin(2 * PI * f * t).toFloat() + 0.4f * sin(2 * PI * f * 2.76 * t).toFloat()) * exp(-t * 32f) * a
            }
        }
        return out
    }

    /** The snap of a lightning strike. */
    private fun zapCrack(sec: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var ph = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / len
            ph += 2 * PI * (2400.0 * exp(-t * 6.0) + 120.0) / RATE
            val sq = if (sin(ph) > 0) 1f else -1f
            out[i] = (sq * 0.35f + noise() * 0.8f) * (1f - t).pow(3)
        }
        return out
    }

    /** Rolling thunder: low noise in rumbling bursts that fade into the distance. */
    private fun thunder(sec: Float, v: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var low = 0f; var low2 = 0f
        val bursts = FloatArray(4) { Random.nextFloat() * 0.6f }
        for (i in 0 until len) {
            val t = i.toFloat() / len
            low += (noise() - low) * 0.02f * v
            low2 += (low - low2) * 0.2f
            var roll = 0.4f
            for (b in bursts) roll += exp(-((t - b) * 9f).pow(2)) * 0.6f
            out[i] = tanh(low2 * 9f * roll) * (1f - t).pow(1.3f) * 0.9f
        }
        return out
    }

    /** Falling rocks and gravel: a dense spray of low, short knocks. */
    private fun gravel(sec: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        repeat(26) {
            val start = n(Random.nextFloat().pow(1.6f) * sec * 0.8f)
            val f = 120f + Random.nextFloat() * 380f
            val dur = n(0.03f + Random.nextFloat() * 0.05f)
            val a = 0.15f + Random.nextFloat() * 0.25f
            for (k in 0 until dur) {
                if (start + k >= len) break
                val t = k.toFloat() / RATE
                out[start + k] += (sin(2 * PI * f * t).toFloat() + noise() * 0.6f) * exp(-t * 60f) * a
            }
        }
        return out
    }

    /** A splash: a burst of falling band noise. */
    private fun splash(sec: Float, v: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var low = 0f; var band = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val f = (2600f * exp(-t * 3f) + 300f) * v
            val fc = 2f * sin(PI * f / RATE).toFloat()
            val high = noise() - low - 0.5f * band
            band += fc * high; low += fc * band
            out[i] = (band * 1.2f + high * 0.2f) * (if (t < 0.02f) t / 0.02f else (1f - t).pow(2.2f))
        }
        return out
    }

    /** A sudden gust of wind. */
    private fun gust(sec: Float, v: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var low = 0f; var band = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val f = (400f + 1600f * sin(PI * t).toFloat()) * v
            val fc = 2f * sin(PI * f / RATE).toFloat()
            val high = noise() - low - 0.3f * band
            band += fc * high; low += fc * band
            out[i] = band * 1.1f * (if (t < 0.08f) t / 0.08f else (1f - t).pow(1.8f))
        }
        return out
    }

    /** A bell with inharmonic partials. */
    private fun bell(sec: Float, f: Float): FloatArray {
        val len = n(sec)
        val partials = floatArrayOf(1f, 2.01f, 2.76f, 4.1f, 5.4f)
        return FloatArray(len) { i ->
            val t = i.toFloat() / RATE
            var s = 0f
            for ((k, p) in partials.withIndex()) s += sin(2 * PI * f * p * t).toFloat() * exp(-t * (2f + k * 1.8f)) / (k + 1)
            s * 0.5f * (t / 0.003f).coerceAtMost(1f)
        }
    }

    /** A resonant band-pass filter (state variable). */
    internal class Band {
        private var low = 0f
        private var band = 0f
        fun bp(x: Float, f: Float, q: Float): Float {
            val fc = 2f * sin(PI * f / RATE).toFloat()
            val high = x - low - band / q
            band += fc * high
            low += fc * band
            return band
        }
    }
}
