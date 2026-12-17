package com.spellcast.duel.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.spellcast.duel.game.Combo
import com.spellcast.duel.game.Spell

/** A distinct vibration pattern for every spell and for hits. */
object Haptics {
    private var vibrator: Vibrator? = null
    @Volatile var enabled = true

    fun init(context: Context) {
        vibrator = try {
            if (Build.VERSION.SDK_INT >= 31) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun cast(spell: Spell) { val (t, a) = castPattern(spell); wave(t, a) }

    /** The vibration of a single spell: timings and amplitudes. */
    fun castPattern(spell: Spell): Pair<LongArray, IntArray> = when (spell) {
        Spell.FIREBALL -> Pair(longArrayOf(0, 30, 40, 60), intArrayOf(0, 160, 0, 255))
        Spell.LIGHTNING -> Pair(longArrayOf(0, 15, 20, 15, 20, 15, 20, 40), intArrayOf(0, 255, 0, 200, 0, 255, 0, 180))
        Spell.SHIELD -> Pair(longArrayOf(0, 90), intArrayOf(0, 90))
        Spell.ICE -> Pair(longArrayOf(0, 18, 30, 18), intArrayOf(0, 140, 0, 220))
        Spell.VORTEX -> Pair(longArrayOf(0, 40, 40, 40, 40, 60), intArrayOf(0, 50, 100, 150, 210, 255))
        Spell.HEAL -> Pair(longArrayOf(0, 40, 90, 60), intArrayOf(0, 70, 0, 110))
        Spell.METEOR -> Pair(longArrayOf(0, 120, 60, 320), intArrayOf(0, 200, 0, 255))
        Spell.STONE_WALL -> Pair(longArrayOf(0, 140, 40, 140), intArrayOf(0, 230, 0, 230))
        Spell.EARTHQUAKE -> Pair(longArrayOf(0, 60, 20, 60, 20, 60, 20, 200), intArrayOf(0, 180, 0, 220, 0, 255, 0, 255))
        Spell.POISON_CLOUD -> Pair(longArrayOf(0, 30, 60, 30, 60, 30), intArrayOf(0, 90, 0, 110, 0, 130))
        Spell.MANA_MAGNET -> Pair(longArrayOf(0, 30, 30, 30, 30, 30, 30, 30), intArrayOf(0, 60, 0, 110, 0, 170, 0, 230))
        Spell.DECOY -> Pair(longArrayOf(0, 50, 50, 50), intArrayOf(0, 120, 0, 120))
        Spell.TIME_STOP -> Pair(longArrayOf(0, 10, 230, 10, 230, 10, 120, 300), intArrayOf(0, 255, 0, 255, 0, 255, 0, 120))
        Spell.SHADOW_BOLT -> Pair(longArrayOf(0, 70, 30, 25), intArrayOf(0, 90, 0, 230))
        Spell.LIGHT_BEAM -> Pair(longArrayOf(0, 200), intArrayOf(0, 255))
        Spell.THORNS -> Pair(longArrayOf(0, 10, 25, 10, 25, 10, 25, 10), intArrayOf(0, 200, 0, 200, 0, 200, 0, 200))
        Spell.CAGE -> Pair(longArrayOf(0, 25, 40, 90), intArrayOf(0, 255, 0, 120))
        Spell.BLOOD_PACT -> Pair(longArrayOf(0, 60, 120, 60, 300, 60, 120, 60), intArrayOf(0, 255, 0, 180, 0, 255, 0, 180))
        Spell.FAMILIAR -> Pair(longArrayOf(0, 20, 40, 20, 40, 60), intArrayOf(0, 150, 0, 170, 0, 210))
        Spell.GRAVITY_WELL -> Pair(longArrayOf(0, 80, 20, 80, 20, 260), intArrayOf(0, 255, 0, 200, 0, 120))
        Spell.LAVA_BURST -> Pair(longArrayOf(0, 100, 50, 60, 30, 180), intArrayOf(0, 220, 0, 160, 0, 255))
        Spell.BLINK -> Pair(longArrayOf(0, 8, 60, 8), intArrayOf(0, 255, 0, 255))
        Spell.BUBBLE -> Pair(longArrayOf(0, 25, 50, 25, 50, 25), intArrayOf(0, 80, 0, 60, 0, 40))
        Spell.SANDSTORM -> Pair(longArrayOf(0, 300), intArrayOf(0, 70))
        Spell.CURSE -> Pair(longArrayOf(0, 150, 80, 150, 80, 150), intArrayOf(0, 140, 0, 100, 0, 60))
        Spell.NOVA -> Pair(longArrayOf(0, 60, 40, 60, 40, 80, 60, 500), intArrayOf(0, 160, 0, 200, 0, 240, 0, 255))
    }

    /** Named combos get longer, stronger patterns than single spells; each has its own rhythm. */
    fun combo(c: Combo) = when (c) {
        Combo.STEAM -> wave(longArrayOf(0, 200, 60, 160, 60, 120), intArrayOf(0, 90, 0, 150, 0, 220))
        Combo.SHATTER -> wave(longArrayOf(0, 25, 20, 25, 20, 25, 30, 180), intArrayOf(0, 255, 0, 255, 0, 255, 0, 255))
        Combo.FIRESTORM -> wave(longArrayOf(0, 60, 30, 60, 30, 60, 30, 260), intArrayOf(0, 200, 0, 230, 0, 255, 0, 255))
        Combo.MIRROR -> wave(longArrayOf(0, 40, 40, 40, 40, 40, 40, 200), intArrayOf(0, 120, 0, 180, 0, 230, 0, 255))
        Combo.SANCTUARY -> wave(longArrayOf(0, 150, 80, 150, 80, 250), intArrayOf(0, 80, 0, 140, 0, 200))
        Combo.FLAME_SHIELD -> wave(longArrayOf(0, 120, 30, 40, 30, 40, 30, 40), intArrayOf(0, 120, 0, 220, 0, 200, 0, 180))
        Combo.FIRE_TORNADO -> wave(longArrayOf(0, 50, 30, 70, 30, 90, 30, 110, 30, 130), intArrayOf(0, 120, 0, 160, 0, 200, 0, 230, 0, 255))
        Combo.PHOENIX -> wave(longArrayOf(0, 40, 30, 60, 30, 90, 60, 220), intArrayOf(0, 100, 0, 170, 0, 230, 0, 140))
        Combo.STATIC_BARRIER -> wave(longArrayOf(0, 100, 20, 12, 20, 12, 20, 12, 20, 12), intArrayOf(0, 100, 0, 255, 0, 255, 0, 255, 0, 255))
        Combo.STORM_EYE -> wave(longArrayOf(0, 15, 20, 15, 120, 15, 20, 15, 30, 120), intArrayOf(0, 255, 0, 220, 0, 255, 0, 220, 0, 200))
        Combo.ADRENALINE -> wave(longArrayOf(0, 60, 80, 60, 200, 60, 60, 60, 140, 60, 40, 60), intArrayOf(0, 255, 0, 160, 0, 255, 0, 160, 0, 255, 0, 160))
        Combo.FROST_ARMOR -> wave(longArrayOf(0, 18, 30, 18, 30, 18, 40, 160), intArrayOf(0, 220, 0, 220, 0, 220, 0, 90))
        Combo.BLIZZARD -> wave(longArrayOf(0, 200, 40, 200, 40, 200), intArrayOf(0, 60, 0, 90, 0, 60))
        Combo.FROZEN_HEART -> wave(longArrayOf(0, 18, 40, 18, 120, 80, 80, 120), intArrayOf(0, 200, 0, 200, 0, 90, 0, 130))
        Combo.METEOR_SHOWER -> wave(longArrayOf(0, 90, 510, 90, 510, 90, 510, 90, 510, 120), intArrayOf(0, 220, 0, 220, 0, 220, 0, 220, 0, 255))
        Combo.THUNDER_STAR -> wave(longArrayOf(0, 15, 20, 15, 20, 15, 60, 400), intArrayOf(0, 255, 0, 255, 0, 255, 0, 255))
        Combo.FORTRESS -> wave(longArrayOf(0, 300, 60, 400), intArrayOf(0, 255, 0, 180))
        Combo.COMET -> wave(longArrayOf(0, 30, 30, 30, 30, 300, 40, 20, 20, 20), intArrayOf(0, 120, 0, 160, 0, 255, 0, 200, 0, 200))
        Combo.LIFE_DRAIN -> wave(longArrayOf(0, 120, 120, 120, 120, 120, 120, 120), intArrayOf(0, 160, 0, 140, 0, 120, 0, 100))
        Combo.BLACK_HOLE -> wave(longArrayOf(0, 60, 60, 60, 60, 60, 60, 60, 200, 350), intArrayOf(0, 255, 0, 200, 0, 140, 0, 80, 0, 255))
        Combo.STARFALL -> wave(longArrayOf(0, 20, 40, 20, 40, 20, 40, 20, 100, 200), intArrayOf(0, 150, 0, 170, 0, 190, 0, 210, 0, 160))
        Combo.ELEMENTAL_STORM -> wave(longArrayOf(0, 80, 30, 25, 20, 25, 30, 150, 60, 400), intArrayOf(0, 255, 0, 255, 0, 255, 0, 220, 0, 255))
        Combo.DIVINE_PROTECTION -> wave(longArrayOf(0, 250, 100, 250, 100, 500), intArrayOf(0, 120, 0, 180, 0, 255))
        Combo.APOCALYPSE -> wave(longArrayOf(0, 100, 50, 100, 50, 150, 50, 700), intArrayOf(0, 255, 0, 255, 0, 255, 0, 255))
        Combo.REBIRTH -> wave(longArrayOf(0, 60, 200, 60, 150, 60, 100, 500), intArrayOf(0, 120, 0, 160, 0, 200, 0, 255))
        Combo.ICE_AGE -> wave(longArrayOf(0, 20, 30, 20, 30, 20, 30, 600), intArrayOf(0, 255, 0, 255, 0, 255, 0, 120))
        Combo.PLASMA_STORM -> wave(longArrayOf(0, 12, 15, 12, 15, 12, 15, 12, 15, 300, 40, 300), intArrayOf(0, 255, 0, 255, 0, 255, 0, 255, 0, 200, 0, 255))
        // The expansion's generated pairs: both spells' own rhythms, then a merge.
        else -> if (!c.isTriple && !c.isSignature) pairPattern(c) else when (c.tier) {
            Combo.Tier.TRIPLE -> wave(longArrayOf(0, 80, 40, 80, 40, 120, 60, 400), intArrayOf(0, 180, 0, 220, 0, 255, 0, 255))
            Combo.Tier.STRONG -> wave(longArrayOf(0, 60, 40, 60, 60, 260), intArrayOf(0, 160, 0, 200, 0, 255))
            Combo.Tier.REGULAR -> wave(longArrayOf(0, 40, 40, 40, 60, 180), intArrayOf(0, 120, 0, 160, 0, 220))
        }
    }

    /** A generated pair's own pattern: the first spell, the second spell, then a merge as strong as the tier. */
    fun pairPattern(c: Combo) {
        val (t, a) = pairWave(c)
        wave(t, a)
    }

    fun pairWave(c: Combo): Pair<LongArray, IntArray> {
        val t = ArrayList<Long>()
        val a = ArrayList<Int>()
        for (sp in c.spells) {
            val (st, sa) = castPattern(sp)
            // Each pattern starts with a 0 ms pause; keep a short gap between the two spells.
            t.add(if (t.isEmpty()) 0L else 50L); a.add(0)
            for (i in 1 until st.size) { t.add(st[i]); a.add(sa[i]) }
        }
        t.add(60L); a.add(0)
        t.add(when (c.tier) { Combo.Tier.STRONG -> 260L; else -> 180L }); a.add(255)
        return t.toLongArray() to a.toIntArray()
    }

    /** Two quick pulses (one per hand) and a heavy merge. */
    fun dual() = wave(longArrayOf(0, 30, 50, 30, 60, 220), intArrayOf(0, 200, 0, 200, 0, 255))

    fun hitTaken(heavy: Boolean) = hitTaken(if (heavy) 0.8f else 0.4f)

    /** Getting hit: a jolt and a rumble, both longer and stronger the harder the hit ([strength] 0..1). */
    fun hitTaken(strength: Float) = wave(hitTakenPattern(strength))

    /** Hitting the foe: a short knock that grows with the hit. */
    fun hitDealt(strength: Float = 0.3f) = wave(hitDealtPattern(strength))

    fun hitTakenPattern(strength: Float): Pair<LongArray, IntArray> {
        val s = strength.coerceIn(0f, 1f)
        return longArrayOf(0, (40 + 60 * s).toLong(), (30 + 15 * s).toLong(), (60 + 200 * s).toLong()) to
            intArrayOf(0, (170 + 85 * s).toInt(), 0, (90 + 165 * s).toInt())
    }

    fun hitDealtPattern(strength: Float): Pair<LongArray, IntArray> {
        val s = strength.coerceIn(0f, 1f)
        return if (s < 0.5f) longArrayOf(0, (18 + 20 * s).toLong()) to intArrayOf(0, (90 + 90 * s).toInt())
        else longArrayOf(0, (30 + 30 * s).toLong(), 25, (40 + 60 * s).toLong()) to intArrayOf(0, (150 + 105 * s).toInt(), 0, (60 + 80 * s).toInt())
    }
    fun block() = wave(longArrayOf(0, 20, 20, 30), intArrayOf(0, 220, 0, 120))
    fun fizzle() = wave(longArrayOf(0, 12), intArrayOf(0, 60))
    fun knockout() = wave(longArrayOf(0, 150, 80, 500), intArrayOf(0, 255, 0, 200))
    fun tick() = wave(longArrayOf(0, 10), intArrayOf(0, 80))
    fun penDown() = wave(longArrayOf(0, 8), intArrayOf(0, 90))

    private fun wave(p: Pair<LongArray, IntArray>) = wave(p.first, p.second)

    private fun wave(timings: LongArray, amps: IntArray) {
        if (!enabled) return
        val v = vibrator ?: return
        try {
            if (!v.hasVibrator()) return
            val effect = if (v.hasAmplitudeControl()) VibrationEffect.createWaveform(timings, amps, -1)
            else VibrationEffect.createWaveform(timings, -1)
            v.vibrate(effect)
        } catch (_: Throwable) {
        }
    }
}
