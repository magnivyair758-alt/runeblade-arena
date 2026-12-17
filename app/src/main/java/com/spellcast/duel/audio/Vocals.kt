package com.spellcast.duel.audio

import com.spellcast.duel.audio.SoundEngine.RATE
import com.spellcast.duel.audio.SoundEngine.n
import com.spellcast.duel.audio.SoundEngine.noise
import com.spellcast.duel.audio.SoundEngine.reverb
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/** Voice sounds: no words, only wordless vocal sounds, on the "voices" volume. */
enum class Vocal {
    /** A boss winding up a big attack. */
    BOSS_ROAR,
    /** A short boss growl (hit, or a smaller attack). */
    BOSS_GROWL,
    /** A boss laughing at the player. */
    BOSS_LAUGH,
    /** A wizard's "hah!" when casting hard. */
    EFFORT,
    /** A wizard hurt by a strong hit. */
    PAIN,
    /** A wizard's cheer on a win. */
    CHEER,
    /** Gibberish muttering for a speech bubble. */
    MURMUR,
}

/**
 * Tiny formant synthesizer: a buzzing glottal source with a pitch contour, shaped by three vowel
 * bands, plus breath noise. Enough for grunts, roars and gibberish without any recordings.
 */
internal object Vocals {
    private class Vowel(val f1: Float, val f2: Float, val f3: Float)

    private val A = Vowel(800f, 1150f, 2900f)
    private val O = Vowel(450f, 800f, 2830f)
    private val U = Vowel(350f, 600f, 2400f)
    private val E = Vowel(400f, 1700f, 2600f)
    private val I = Vowel(300f, 2100f, 2900f)
    private val vowels = arrayOf(A, O, U, E, I)

    fun build(v: Vocal): Array<FloatArray> = Array(if (v == Vocal.MURMUR) 4 else 2) { make(v) }

    private fun make(v: Vocal): FloatArray = when (v) {
        Vocal.BOSS_ROAR -> reverb(voice(1.3f, floatArrayOf(70f, 95f, 80f, 55f), A, O, breath = 0.55f, growl = 0.8f, formantK = 0.72f, amp = 1f), 0.45f)
        Vocal.BOSS_GROWL -> reverb(voice(0.55f, floatArrayOf(85f, 70f), O, U, breath = 0.45f, growl = 0.7f, formantK = 0.75f, amp = 0.9f), 0.3f)
        Vocal.BOSS_LAUGH -> reverb(laugh(), 0.4f)
        Vocal.EFFORT -> voice(0.22f, floatArrayOf(190f, 230f, 160f), A, A, breath = 0.35f, growl = 0.1f, formantK = 1f, amp = 0.8f)
        Vocal.PAIN -> voice(0.4f, floatArrayOf(240f, 200f, 140f), U, O, breath = 0.3f, growl = 0.15f, formantK = 1f, amp = 0.8f)
        Vocal.CHEER -> reverb(voice(0.7f, floatArrayOf(210f, 290f, 330f, 300f), E, A, breath = 0.2f, growl = 0f, formantK = 1f, amp = 0.75f), 0.3f)
        Vocal.MURMUR -> murmur()
    }

    /**
     * One vocal sound [sec] long: its pitch follows [pitch] (Hz, spread evenly over the sound), its
     * vowel glides from [from] to [to]. [growl] adds a rough throat flutter, [formantK] scales the
     * vowel bands down for a huge creature.
     */
    private fun voice(
        sec: Float, pitch: FloatArray, from: Vowel, to: Vowel,
        breath: Float, growl: Float, formantK: Float, amp: Float,
    ): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        val b1 = ElementSounds.Band(); val b2 = ElementSounds.Band(); val b3 = ElementSounds.Band()
        val jit = 0.97f + Random.nextFloat() * 0.06f
        var ph = 0.0
        var peak = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val pos = t * (pitch.size - 1)
            val k = pos.toInt().coerceAtMost(pitch.size - 2)
            val f0 = (pitch[k] + (pitch[k + 1] - pitch[k]) * (pos - k)) * jit *
                (1f + 0.01f * sin(2 * PI * 5.5 * i / RATE).toFloat())
            ph += f0 / RATE
            // A glottal pulse: a saw with a softened edge.
            val saw = (2.0 * (ph - floor(ph + 0.5))).toFloat()
            val flutter = 1f + growl * sin(2 * PI * 28 * i / RATE).toFloat() * (0.6f + 0.4f * noise())
            val src = saw * flutter + noise() * breath
            val f1 = (from.f1 + (to.f1 - from.f1) * t) * formantK
            val f2 = (from.f2 + (to.f2 - from.f2) * t) * formantK
            val f3 = (from.f3 + (to.f3 - from.f3) * t) * formantK
            val y = b1.bp(src, f1, 6f) + b2.bp(src, f2, 8f) * 0.6f + b3.bp(src, f3, 10f) * 0.3f
            val e = (if (t < 0.08f) t / 0.08f else 1f) * (1f - t).pow(1.2f)
            out[i] = tanh(y * (1.4f + growl * 2f)) * e
            if (kotlin.math.abs(out[i]) > peak) peak = kotlin.math.abs(out[i])
        }
        if (peak > 0f) for (i in out.indices) out[i] *= amp / peak
        return out
    }

    /** "Ha ha ha": a few falling bursts of a deep voice. */
    private fun laugh(): FloatArray {
        val beats = 4
        val step = n(0.19f)
        val out = FloatArray(step * beats + n(0.3f))
        for (b in 0 until beats) {
            val f = 120f - b * 9f
            val h = voice(0.17f, floatArrayOf(f * 1.1f, f), A, O, breath = 0.5f, growl = 0.45f, formantK = 0.8f, amp = 0.9f - b * 0.12f)
            for (i in h.indices) out[b * step + i] += h[i]
        }
        return out
    }

    /** Gibberish: quick syllables with random vowels and a gentle rise and fall. */
    private fun murmur(): FloatArray {
        val syllables = 4 + Random.nextInt(4)
        val parts = ArrayList<FloatArray>()
        val base = 170f + Random.nextFloat() * 40f
        for (s in 0 until syllables) {
            val t = s.toFloat() / syllables
            val f = base * (1f + 0.18f * sin(PI * t).toFloat()) * (0.94f + Random.nextFloat() * 0.12f)
            val a = vowels[Random.nextInt(vowels.size)]
            val b = vowels[Random.nextInt(vowels.size)]
            parts.add(voice(0.07f + Random.nextFloat() * 0.07f, floatArrayOf(f, f * 0.95f), a, b, breath = 0.25f, growl = 0f, formantK = 1f, amp = 0.55f))
        }
        val gap = n(0.025f)
        val out = FloatArray(parts.sumOf { it.size + gap })
        var at = 0
        for (p in parts) { System.arraycopy(p, 0, out, at, p.size); at += p.size + gap }
        return out
    }
}
