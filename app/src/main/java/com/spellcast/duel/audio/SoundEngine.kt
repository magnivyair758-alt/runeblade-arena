package com.spellcast.duel.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random
import com.spellcast.duel.game.Combo
import com.spellcast.duel.game.Element
import com.spellcast.duel.game.Spell

/** Every sound in the game. All of them are synthesized in code, no audio files. */
enum class Sfx {
    WHOOSH, FIRE_CAST, LIGHTNING, BOOM, BIG_BOOM, SHIELD_HUM, BLOCK, ICE, HEAL, VORTEX,
    HIT, FIZZLE, COMBO, TICK, GONG, VICTORY, DEFEAT, CLICK, LEVEL_UP, REFLECT,
    COMBO_STEAM, COMBO_SHATTER, COMBO_FIRESTORM, COMBO_MIRROR, COMBO_SANCTUARY, DUAL_CAST,
    RUMBLE, CRYSTAL,
}

/**
 * A tiny software mixer: one streaming float AudioTrack, a mixing thread and voices made of
 * pre-synthesized sample buffers. Includes a looping ambient drone and a "magic pen" loop.
 */
object SoundEngine {
    const val RATE = 44100
    private const val BLOCK = 512

    private class Voice(val data: FloatArray, var pos: Float, val rate: Float, val gain: Float, val loop: Boolean, val tag: Int, val vocal: Boolean = false)
    private const val MAX_VOICES = 32

    private val buffers = HashMap<Sfx, FloatArray>()
    private val comboBuffers = java.util.concurrent.ConcurrentHashMap<Combo, FloatArray>()
    /** Cast and impact sounds of the expansion spells (made after the combos). */
    private val spellBuffers = java.util.concurrent.ConcurrentHashMap<Spell, FloatArray>()
    private val impactBuffers = java.util.concurrent.ConcurrentHashMap<Spell, FloatArray>()
    private val voices = ArrayList<Voice>()
    private val lock = Any()

    @Volatile private var ready = false
    @Volatile private var running = false
    @Volatile private var paused = false
    /** Volumes 0..1 from the settings: background music, sound effects and voices. */
    @Volatile var musicVolume = 0.7f
        private set
    @Volatile var sfxVolume = 1f
        private set
    @Volatile var voiceVolume = 0.8f
        private set
    /** While the player drags a slider, the engine follows the thumb (null = the saved value). */
    @Volatile private var previewMusic = -1f
    @Volatile private var previewSfx = -1f
    @Volatile private var previewVoice = -1f
    val soundOn get() = effSfx() > 0f
    private fun effMusic() = if (previewMusic >= 0f) previewMusic else musicVolume
    private fun effSfx() = if (previewSfx >= 0f) previewSfx else sfxVolume
    private fun effVoice() = if (previewVoice >= 0f) previewVoice else voiceVolume
    // Big hits push the music and the ambience down for a moment so they stand out.
    @Volatile private var duckKick = 0f
    private var duck = 0f

    // Layered element sounds and voices, made after the combos.
    private val elementKits = java.util.concurrent.ConcurrentHashMap<Element, ElementSounds.Kit>()
    private val subBooms = java.util.concurrent.CopyOnWriteArrayList<FloatArray>()
    private val vocals = java.util.concurrent.ConcurrentHashMap<Vocal, Array<FloatArray>>()
    @Volatile private var riser: FloatArray? = null

    private var drone: FloatArray? = null
    private var pen: FloatArray? = null
    @Volatile private var droneTarget = 0f
    private var droneGain = 0f
    @Volatile private var penTarget = 0f
    private var penGain = 0f
    private var dronePos = 0
    private var penPos = 0
    private var thread: Thread? = null
    // War drums under a mega boss fight: louder and faster with each phase.
    private var drums: FloatArray? = null
    @Volatile private var drumTarget = 0f
    @Volatile private var drumRate = 1f
    private var drumGain = 0f
    private var drumPos = 0f

    // Arena ambience: one looping bed per arena, built on demand and cross-faded.
    private val arenaLoops = java.util.concurrent.ConcurrentHashMap<Int, FloatArray>()
    private val arenaBuilding = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    @Volatile private var arenaWanted = -1
    private var arenaCur = -1
    private var arenaCurBuf: FloatArray? = null
    private var arenaCurPos = 0
    private var arenaCurGain = 0f
    private var arenaOldBuf: FloatArray? = null
    private var arenaOldPos = 0
    private var arenaOldGain = 0f
    // Cave echo: a feedback delay line on the sound effects.
    @Volatile private var echoTarget = 0f
    private var echoGain = 0f
    private val echoBuf = FloatArray((RATE * 0.29f).toInt())
    private var echoPos = 0

    /** Synthesizes everything on a background thread and starts the mixer. Safe to call twice. */
    fun init() {
        if (thread != null) return
        val t = Thread({ runMixer() }, "spellcast-audio")
        t.priority = Thread.MAX_PRIORITY
        thread = t
        running = true
        t.start()
    }

    fun setVolumes(music: Float, sfx: Float, voice: Float) {
        musicVolume = music.coerceIn(0f, 1f)
        sfxVolume = sfx.coerceIn(0f, 1f)
        voiceVolume = voice.coerceIn(0f, 1f)
        previewMusic = -1f; previewSfx = -1f; previewVoice = -1f
    }

    /** Follows a settings slider while it is dragged ([tag] is the slider's test tag). */
    fun previewVolume(tag: String, v: Float) {
        when (tag) {
            "musicVolume" -> previewMusic = v
            "sfxVolume" -> previewSfx = v
            "voiceVolume" -> previewVoice = v
        }
    }

    /** A sample of the effects at the new volume: a cast and a hit. */
    fun previewEffects() {
        castLayers(Element.FIRE, 0.8f)
        impact(Element.FIRE, 0.8f)
    }

    /** A sample of the voices at the new volume. */
    fun previewVoice() = vocal(Vocal.CHEER)

    /** Adds a voice, dropping the oldest when too many play at once. */
    private fun add(v: Voice) {
        synchronized(lock) {
            if (voices.size >= MAX_VOICES) voices.removeAt(0)
            voices.add(v)
        }
    }

    /** A little random pitch, so repeated sounds do not sound mechanical. */
    private fun jitter(spread: Float = 0.06f) = 1f - spread / 2f + Random.nextFloat() * spread
    /** And a little random loudness. */
    private fun gainJitter() = 0.9f + Random.nextFloat() * 0.2f

    fun play(s: Sfx, gain: Float = 1f, pitch: Float = 1f) {
        if (!ready || !soundOn) return
        val data = buffers[s] ?: return
        add(Voice(data, 0f, pitch * jitter(), gain * gainJitter(), false, s.ordinal))
    }

    /**
     * The layered cast of an element: a charge-up in its character and a whoosh as the spell
     * flies. [power] 0..1 scales them (a basic bolt is quiet, a big attack is full).
     */
    fun castLayers(e: Element, power: Float = 0.6f, travel: Boolean = true) {
        if (!ready || !soundOn) return
        val kit = elementKits[e] ?: return
        val p = power.coerceIn(0f, 1f)
        add(Voice(kit.charge, 0f, jitter(0.1f), (0.35f + 0.4f * p) * gainJitter(), false, 4000 + e.ordinal))
        if (travel) add(Voice(kit.travel, 0f, jitter(0.1f), (0.25f + 0.3f * p) * gainJitter(), false, 4100 + e.ordinal))
    }

    /**
     * The layered impact of an element. [strength] 0..1 sets how loud it is; strong hits add a low
     * boom under it and push the music down for a moment so they stand out.
     */
    fun impact(e: Element, strength: Float) {
        if (!ready || !soundOn) return
        val st = strength.coerceIn(0f, 1f)
        elementKits[e]?.let { kit ->
            val body = kit.impacts[Random.nextInt(kit.impacts.size)]
            add(Voice(body, 0f, jitter(0.1f) * (1.06f - 0.12f * st), (0.45f + 0.55f * st) * gainJitter(), false, 4200 + e.ordinal))
        }
        if (st >= 0.45f && subBooms.isNotEmpty()) {
            val b = subBooms[Random.nextInt(subBooms.size)]
            add(Voice(b, 0f, jitter(0.08f), (st - 0.25f) * 1.1f * gainJitter(), false, 4300))
        }
        if (st >= 0.5f) duckKick = max(duckKick, 0.25f + 0.4f * st)
    }

    /** A rising charge-up under a boss's big attack, stretched to last about [seconds]. */
    fun bossCharge(seconds: Float, gain: Float = 0.8f) {
        if (!ready || !soundOn) return
        val r = riser ?: return
        val rate = (2f / seconds.coerceAtLeast(0.3f)).coerceIn(0.55f, 2.2f)
        add(Voice(r, 0f, rate, gain * gainJitter(), false, 4400))
    }

    /** A wordless voice (grunts, roars, laughs, muttering) on the voices volume. */
    fun vocal(v: Vocal, gain: Float = 1f, pitch: Float = 1f) {
        if (!ready || effVoice() <= 0f) return
        val set = vocals[v] ?: return
        val data = set[Random.nextInt(set.size)]
        add(Voice(data, 0f, pitch * jitter(0.08f), gain * gainJitter(), false, 5000 + v.ordinal, vocal = true))
    }

    /** The combo's own synthesized sound. */
    fun playCombo(c: Combo, gain: Float = 1f) {
        if (!ready || !soundOn) return
        val data = comboBuffers[c] ?: expansionCombo(c) ?: buffers[Sfx.COMBO] ?: return
        add(Voice(data, 0f, comboPitch(c), gain, false, 1000 + c.ordinal))
    }

    /** Generated pairs that share elements share a sting; each pair gets its own pitch. */
    fun comboPitch(c: Combo): Float =
        if (!com.spellcast.duel.game.ComboMotif.applies(c)) 1f
        else 0.86f + Math.floorMod(com.spellcast.duel.game.ComboMotif.seed(c) ushr 5, 29L) * 0.01f

    /** The cast sound of an expansion spell (classic spells use their [Sfx]). */
    fun playSpell(s: Spell, gain: Float = 1f, pitch: Float = 1f) {
        if (!ready || !soundOn) return
        val data = spellBuffers[s] ?: buffers[Sfx.WHOOSH] ?: return
        add(Voice(data, 0f, pitch * (0.97f + Random.nextFloat() * 0.06f), gain, false, 2000 + s.ordinal))
    }

    /** The impact sound of an expansion attack spell. */
    fun playImpact(s: Spell, gain: Float = 1f) {
        if (!ready || !soundOn) return
        val data = impactBuffers[s] ?: buffers[Sfx.HIT] ?: return
        add(Voice(data, 0f, 0.97f + Random.nextFloat() * 0.06f, gain, false, 3000 + s.ordinal))
    }

    /**
     * Plays the ambient bed of arena [id] (Arena.ordinal), or none for -1. The cave also gets an
     * echo on every sound. Safe to call from any thread.
     */
    fun setArena(id: Int, echo: Boolean = false) {
        arenaWanted = id
        echoTarget = if (echo) 0.34f else 0f
        if (id < 0 || arenaLoops.containsKey(id) || !arenaBuilding.add(id)) return
        Thread({
            try { arenaLoops[id] = arenaAmbience(id) } catch (_: Throwable) {}
            arenaBuilding.remove(id)
        }, "spellcast-arena-synth").apply { priority = Thread.NORM_PRIORITY - 1; start() }
    }

    fun setAmbient(on: Boolean) { droneTarget = if (on) 0.55f else 0f }
    /**
     * Battle music intensity, 0 (off) to 1 (the last phase of a mega boss): the war drums get
     * louder and faster.
     */
    fun setIntensity(level: Float) {
        val l = level.coerceIn(0f, 1f)
        drumTarget = if (l <= 0f) 0f else 0.18f + 0.32f * l
        drumRate = 1f + 0.22f * l
    }
    fun setPen(on: Boolean) { penTarget = if (on) 0.22f else 0f }
    fun pause() { paused = true }
    fun resume() { paused = false }

    private fun runMixer() {
        try {
            synthesizeAll()
        } catch (_: Throwable) {
        }
        ready = true
        Thread({ synthesizeCombos() }, "spellcast-combo-synth").apply { priority = Thread.NORM_PRIORITY; start() }
        val minBuf = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(max(minBuf, BLOCK * 4 * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
        } catch (_: Throwable) {
            return
        }
        val out = FloatArray(BLOCK)
        var playing = false
        while (running) {
            if (paused) {
                if (playing) { track.pause(); track.flush(); playing = false }
                try { Thread.sleep(40) } catch (_: InterruptedException) {}
                continue
            }
            if (!playing) { track.play(); playing = true }
            mix(out)
            track.write(out, 0, BLOCK, AudioTrack.WRITE_BLOCKING)
        }
        track.release()
    }

    private fun mix(out: FloatArray) {
        java.util.Arrays.fill(out, 0f)
        val sfxVol = effSfx()
        val voiceVol = effVoice()
        val musicVol = effMusic()
        synchronized(lock) {
            val it = voices.iterator()
            while (it.hasNext()) {
                val v = it.next()
                var pos = v.pos
                val d = v.data
                val g = v.gain * if (v.vocal) voiceVol else sfxVol
                var i = 0
                while (i < out.size) {
                    val ip = pos.toInt()
                    if (ip >= d.size - 1) break
                    val frac = pos - ip
                    out[i] += (d[ip] * (1f - frac) + d[ip + 1] * frac) * g
                    pos += v.rate
                    i++
                }
                v.pos = pos
                if (pos.toInt() >= d.size - 1) it.remove()
            }
        }
        // Echo in the cave (sound effects only).
        val eTarget = if (sfxVol > 0f) echoTarget else 0f
        if (eTarget > 0f || echoGain > 0.001f) {
            for (i in out.indices) {
                echoGain += (eTarget - echoGain) * 0.001f
                val d = echoBuf[echoPos]
                echoBuf[echoPos] = out[i] + d * 0.42f
                out[i] += d * echoGain
                echoPos = (echoPos + 1) % echoBuf.size
            }
        }
        // Arena ambience: start the wanted loop once it is built, fading out the old one.
        val wanted = arenaWanted
        if (wanted != arenaCur) {
            val buf = if (wanted < 0) null else arenaLoops[wanted]
            if (wanted < 0 || buf != null) {
                arenaOldBuf = arenaCurBuf; arenaOldPos = arenaCurPos; arenaOldGain = arenaCurGain
                arenaCurBuf = buf; arenaCurPos = 0; arenaCurGain = 0f
                arenaCur = wanted
            }
        }
        val aTarget = if (arenaCurBuf != null) 0.5f * sfxVol else 0f
        val ab = arenaCurBuf
        val ob = arenaOldBuf
        // Ambient drone and pen loop with smoothed gains.
        val dr = drone
        val pn = pen
        val dTarget = droneTarget * (if (ab != null) 0.5f else 1f) * musicVol
        val pTarget = penTarget * sfxVol
        val dm = drums
        val dmTarget = if (dm != null) drumTarget * musicVol else 0f
        val kick = duckKick
        if (kick > duck) duck = kick
        duckKick = 0f
        val dmRate = drumRate
        for (i in out.indices) {
            val bg = 1f - duck
            duck *= 0.99996f
            drumGain += (dmTarget - drumGain) * 0.0002f
            if (dm != null && drumGain > 0.0005f) {
                val ip = drumPos.toInt()
                val frac = drumPos - ip
                out[i] += (dm[ip] * (1f - frac) + dm[(ip + 1) % dm.size] * frac) * drumGain * bg
                drumPos += dmRate
                if (drumPos >= dm.size) drumPos -= dm.size
            }
            if (ab != null) {
                arenaCurGain += (aTarget - arenaCurGain) * 0.00004f
                out[i] += ab[arenaCurPos] * arenaCurGain * bg
                arenaCurPos = (arenaCurPos + 1) % ab.size
            }
            if (ob != null) {
                arenaOldGain -= arenaOldGain * 0.00004f
                out[i] += ob[arenaOldPos] * arenaOldGain * bg
                arenaOldPos = (arenaOldPos + 1) % ob.size
                if (arenaOldGain < 0.0005f && i == out.size - 1) arenaOldBuf = null
            }
            droneGain += (dTarget - droneGain) * 0.0004f
            penGain += (pTarget - penGain) * 0.002f
            if (dr != null && droneGain > 0.0005f) {
                out[i] += dr[dronePos] * droneGain * bg
            }
            dronePos = if (dr != null) (dronePos + 1) % dr.size else 0
            if (pn != null && penGain > 0.0005f) {
                out[i] += pn[penPos] * penGain
            }
            penPos = if (pn != null) (penPos + 1) % pn.size else 0
            // Soft clip.
            out[i] = tanh(out[i] * 0.9f)
        }
    }

    // ------------------------------------------------------------------
    // Synthesis
    // ------------------------------------------------------------------

    private fun synthesizeAll() {
        buffers[Sfx.WHOOSH] = whoosh(0.45f, 400f, 2600f)
        buffers[Sfx.FIRE_CAST] = mixOf(whoosh(0.6f, 250f, 1800f), crackle(0.6f, 40f, 0.5f), 1f, 0.6f)
        buffers[Sfx.LIGHTNING] = lightning()
        buffers[Sfx.BOOM] = boom(1.2f, 90f, 0.8f)
        buffers[Sfx.BIG_BOOM] = reverb(boom(2.4f, 70f, 1f), 0.4f)
        buffers[Sfx.SHIELD_HUM] = shieldHum()
        buffers[Sfx.BLOCK] = clang()
        buffers[Sfx.ICE] = ice()
        buffers[Sfx.HEAL] = reverb(chimes(floatArrayOf(523f, 659f, 784f, 1046f), 0.09f, 1.3f), 0.35f)
        buffers[Sfx.VORTEX] = vortex()
        buffers[Sfx.HIT] = hit()
        buffers[Sfx.FIZZLE] = fizzle()
        buffers[Sfx.COMBO] = reverb(chimes(floatArrayOf(880f, 1318f, 1760f, 2637f), 0.05f, 0.9f), 0.3f)
        buffers[Sfx.TICK] = chimes(floatArrayOf(660f), 0f, 0.25f)
        buffers[Sfx.GONG] = reverb(gong(), 0.4f)
        buffers[Sfx.VICTORY] = reverb(chimes(floatArrayOf(523f, 659f, 784f, 1046f, 1318f, 1568f), 0.12f, 2.2f), 0.45f)
        buffers[Sfx.DEFEAT] = reverb(chimes(floatArrayOf(392f, 370f, 311f, 262f, 196f), 0.22f, 2.2f, soft = true), 0.45f)
        buffers[Sfx.CLICK] = chimes(floatArrayOf(1200f), 0f, 0.08f)
        buffers[Sfx.LEVEL_UP] = reverb(chimes(floatArrayOf(784f, 988f, 1175f, 1568f, 1976f, 2349f), 0.07f, 1.6f), 0.4f)
        buffers[Sfx.REFLECT] = mixOf(vortex(), clang(), 0.7f, 0.8f)
        buffers[Sfx.COMBO_STEAM] = steamHiss()
        buffers[Sfx.COMBO_SHATTER] = glassShatter()
        buffers[Sfx.COMBO_FIRESTORM] = firestormRoar()
        buffers[Sfx.COMBO_MIRROR] = mirrorShimmer()
        buffers[Sfx.COMBO_SANCTUARY] = sanctuaryChoir()
        buffers[Sfx.DUAL_CAST] = dualCast()
        buffers[Sfx.RUMBLE] = reverb(layer(2.6f, rumble(2.4f, 1f) to 0f, boom(1.6f, 48f, 0.9f) to 0.15f, crackle(1.8f, 30f, 0.25f) to 0.4f), 0.35f)
        buffers[Sfx.CRYSTAL] = reverb(chimes(floatArrayOf(1760f, 2637f, 3520f), 0.03f, 1.1f, soft = true), 0.5f)
        drone = ambientDrone()
        drums = warDrums()
    }

    /** Combo sounds are made after the basic ones so the game can play sounds sooner. */
    private fun synthesizeCombos() {
        // The layered element sounds and the voices come first: every cast uses them.
        try {
            for (k in 0 until 3) subBooms.add(ElementSounds.subBoom(k))
            riser = ElementSounds.bossRiser()
            for (e in Element.entries) elementKits[e] = ElementSounds.kit(e)
            for (v in Vocal.entries) vocals[v] = Vocals.build(v)
        } catch (_: Throwable) {
        }
        for (s in Spell.entries) {
            if (s.isClassic) continue
            try {
                spellBuffers[s] = spellSound(s)
                impactSound(s)?.let { impactBuffers[s] = it }
            } catch (_: Throwable) {
            }
        }
        for (c in Combo.entries) {
            if (!c.isClassic) continue
            try {
                comboBuffers[c] = comboSound(c)
            } catch (_: Throwable) {
            }
        }
        try {
            for (e in Element.entries) elementStings[e] = elementSting(e)
            flourishes[Combo.Tier.STRONG] = boom(1.2f, 70f, 0.6f)
            flourishes[Combo.Tier.TRIPLE] = layer(2.4f, gong() to 0f, choirChord(floatArrayOf(261.6f, 329.6f, 392f, 523.3f), 2f) to 0.2f)
        } catch (_: Throwable) {
        }
    }

    /** One short sound per element; the expansion's combos mix those of their spells. */
    private val elementStings = java.util.concurrent.ConcurrentHashMap<Element, FloatArray>()
    private val flourishes = java.util.concurrent.ConcurrentHashMap<Combo.Tier, FloatArray>()

    private fun elementSting(e: Element): FloatArray = when (e) {
        Element.FIRE -> layer(1.0f, crackle(0.9f, 70f, 0.5f) to 0f, whoosh(0.6f, 300f, 1400f) to 0f)
        Element.ICE -> ice()
        Element.LIGHTNING -> lightning()
        Element.EARTH -> layer(1.2f, rumble(1f, 0.9f) to 0f, boom(0.8f, 55f, 0.8f) to 0.05f)
        Element.WATER -> layer(1.1f, whoosh(0.9f, 150f, 900f) to 0f, drip(700f) to 0.3f, drip(900f) to 0.5f)
        Element.AIR -> wind(1f, 0.8f)
        Element.NATURE -> layer(1.2f, chimes(floatArrayOf(523f, 659f, 784f), 0.1f, 1f, soft = true) to 0f, bubble(240f) to 0.1f)
        Element.SHADOW -> sweep(1f, 330f, 90f, 0.3f, 4f)
        Element.LIGHT -> chimes(floatArrayOf(1568f, 2093f, 2637f), 0.07f, 1.1f)
        Element.ARCANE -> mirrorShimmer()
        Element.TIME -> chimes(floatArrayOf(1760f, 1760f, 1760f, 2349f), 0.18f, 1f)
    }

    /** The sound of an expansion combo: its spells' element sounds in turn, then its tier's flourish. */
    private fun expansionCombo(c: Combo): FloatArray? {
        if (c.isClassic || elementStings.isEmpty()) return null
        return try {
            val parts = ArrayList<Pair<FloatArray, Float>>()
            for ((i, e) in c.spells.map { it.element }.distinct().withIndex()) elementStings[e]?.let { parts.add(it to i * 0.12f) }
            if (c.isSignature) flourishes[c.tier]?.let { parts.add(it to 0.25f) }
            layer(1.2f, *parts.toTypedArray()).also { comboBuffers[c] = it }
        } catch (_: Throwable) {
            null
        }
    }

    /** A cast sound for each of the 21 expansion spells, from the same generators as the rest. */
    private fun spellSound(s: Spell): FloatArray = when (s) {
        Spell.STONE_WALL -> reverb(layer(1.2f, rumble(0.9f, 0.9f) to 0f, boom(0.6f, 70f, 0.9f) to 0.05f, crackle(0.6f, 40f, 0.3f) to 0.1f), 0.25f)
        Spell.EARTHQUAKE -> reverb(layer(1.4f, rumble(1.3f, 1f) to 0f, boom(1.0f, 45f, 1f) to 0.1f), 0.3f)
        Spell.POISON_CLOUD -> reverb(layer(1.2f, bubble(220f) to 0f, bubble(180f) to 0.12f, bubble(260f) to 0.25f, whoosh(1f, 200f, 700f) to 0f), 0.35f)
        Spell.MANA_MAGNET -> reverb(layer(1.2f, sweep(1.0f, 220f, 880f, 0.25f, 6f) to 0f, buzz(0.6f, 110f, 0.15f) to 0.1f), 0.3f)
        Spell.DECOY -> reverb(layer(1.0f, mirrorShimmer() to 0f, chimes(floatArrayOf(988f, 1318f), 0.08f, 0.6f, soft = true) to 0.1f), 0.4f)
        Spell.TIME_STOP -> reverb(layer(1.8f, tick(2000f) to 0f, tick(1600f) to 0.25f, tick(2000f) to 0.5f, sweep(1.2f, 900f, 120f, 0.25f, 0f) to 0.5f, gong() to 0.6f), 0.55f)
        Spell.SHADOW_BOLT -> reverb(layer(0.8f, whoosh(0.6f, 120f, 900f) to 0f, sweep(0.5f, 330f, 165f, 0.18f, 4f) to 0f), 0.4f)
        Spell.LIGHT_BEAM -> reverb(layer(0.9f, sweep(0.35f, 1500f, 4000f, 0.2f, 0f) to 0f, chimes(floatArrayOf(2093f, 3136f), 0.02f, 0.6f) to 0.05f), 0.35f)
        Spell.THORNS -> reverb(layer(1.0f, rustle() to 0f, rustle() to 0.15f, crackle(0.6f, 60f, 0.35f) to 0.1f), 0.2f)
        Spell.CAGE -> reverb(layer(0.9f, clang() to 0f, chimes(floatArrayOf(660f, 990f), 0.05f, 0.5f) to 0.05f), 0.35f)
        Spell.BLOOD_PACT -> reverb(layer(1.6f, heartbeat(floatArrayOf(0f, 0.32f, 0.9f)) to 0f, sweep(1.0f, 140f, 70f, 0.3f, 5f) to 0.2f), 0.4f)
        Spell.FAMILIAR -> reverb(layer(1.2f, chimes(floatArrayOf(784f, 1175f, 1568f), 0.06f, 0.8f) to 0f, sweep(0.5f, 600f, 1400f, 0.1f, 14f) to 0.2f), 0.4f)
        Spell.GRAVITY_WELL -> reverb(layer(1.8f, sweep(1.6f, 300f, 40f, 0.4f, 0f) to 0f, rumble(1.2f, 0.5f) to 0.3f), 0.45f)
        Spell.LAVA_BURST -> reverb(layer(1.4f, boom(0.9f, 60f, 0.8f) to 0f, bubble(120f) to 0.1f, bubble(150f) to 0.25f, crackle(1.0f, 70f, 0.45f) to 0f), 0.3f)
        Spell.BLINK -> layer(0.5f, sweep(0.15f, 800f, 3200f, 0.25f, 0f) to 0f, tick(3000f) to 0.15f)
        Spell.BUBBLE -> reverb(layer(1.0f, bubble(500f) to 0f, bubble(700f) to 0.1f, chimes(floatArrayOf(1046f, 1318f), 0.06f, 0.7f, soft = true) to 0.15f), 0.45f)
        Spell.SANDSTORM -> reverb(layer(2.0f, wind(1.9f, 1f) to 0f, crackle(1.6f, 90f, 0.2f, shaped = false) to 0.1f), 0.35f)
        Spell.CURSE -> reverb(layer(1.6f, choirChord(floatArrayOf(233f, 277f, 330f), 1.3f) to 0f, sweep(1.2f, 440f, 220f, 0.15f, 7f) to 0.2f), 0.5f)
        Spell.NOVA -> reverb(layer(2.6f, sweep(1.0f, 200f, 2400f, 0.3f, 0f) to 0f, choirChord(floatArrayOf(523.3f, 659.3f, 784f, 1046.5f), 1.8f) to 0.5f), 0.55f)
        else -> whoosh(0.45f, 400f, 2600f)
    }

    /** Impact sounds of the expansion attacks (null = the generic hit). */
    private fun impactSound(s: Spell): FloatArray? = when (s) {
        Spell.EARTHQUAKE -> reverb(layer(1.2f, boom(1f, 50f, 1f) to 0f, rumble(1f, 0.8f) to 0f), 0.3f)
        Spell.POISON_CLOUD -> reverb(layer(0.8f, bubble(200f) to 0f, bubble(160f) to 0.08f, whoosh(0.6f, 300f, 900f) to 0f), 0.3f)
        Spell.SHADOW_BOLT -> reverb(layer(0.8f, boom(0.6f, 110f, 0.6f) to 0f, sweep(0.5f, 220f, 110f, 0.2f, 0f) to 0f), 0.4f)
        Spell.LIGHT_BEAM -> reverb(layer(0.9f, sweep(0.4f, 3000f, 1200f, 0.2f, 0f) to 0f, chimes(floatArrayOf(2637f), 0f, 0.6f) to 0f), 0.4f)
        Spell.THORNS -> layer(0.6f, crackle(0.5f, 120f, 0.5f) to 0f, rustle() to 0f)
        Spell.FAMILIAR -> chimes(floatArrayOf(1568f), 0f, 0.25f)
        Spell.LAVA_BURST -> reverb(layer(1.6f, boom(1.4f, 55f, 1f) to 0f, crackle(1.2f, 80f, 0.5f) to 0.05f, bubble(110f) to 0.3f), 0.3f)
        Spell.CURSE -> reverb(layer(1.0f, sweep(0.8f, 330f, 110f, 0.25f, 9f) to 0f), 0.5f)
        Spell.NOVA -> reverb(layer(3f, boom(2.4f, 60f, 1f) to 0f, choirChord(floatArrayOf(523.3f, 784f, 1046.5f, 1568f), 2f) to 0.1f, glassShatter() to 0.05f), 0.6f)
        else -> null
    }

    // ------------------------------------------------------------------
    // All 27 combo sounds, built from the generators below.
    // ------------------------------------------------------------------

    private fun comboSound(c: Combo): FloatArray = when (c) {
        Combo.STEAM -> buffers[Sfx.COMBO_STEAM]!!
        Combo.SHATTER -> buffers[Sfx.COMBO_SHATTER]!!
        Combo.FIRESTORM -> buffers[Sfx.COMBO_FIRESTORM]!!
        Combo.MIRROR -> buffers[Sfx.COMBO_MIRROR]!!
        Combo.SANCTUARY -> buffers[Sfx.COMBO_SANCTUARY]!!
        Combo.FLAME_SHIELD -> reverb(layer(1.5f, shieldHum() to 0f, crackle(1.4f, 70f, 0.55f) to 0f, whoosh(0.5f, 300f, 1400f) to 0f), 0.3f)
        Combo.FIRE_TORNADO -> reverb(layer(2f, spin(vortex(), 7f) to 0f, spin(crackle(1.8f, 80f, 0.5f), 5f) to 0.1f, sweep(1.6f, 120f, 70f, 0.25f, 0f) to 0f), 0.3f)
        Combo.PHOENIX -> reverb(layer(1.6f, sweep(0.9f, 700f, 2600f, 0.22f, 9f) to 0f, sweep(0.6f, 1400f, 900f, 0.14f, 12f) to 0.55f, crackle(1.2f, 50f, 0.4f) to 0.1f, chimes(floatArrayOf(1568f, 2093f), 0.08f, 0.8f) to 0.6f), 0.45f)
        Combo.STATIC_BARRIER -> reverb(layer(1.4f, shieldHum() to 0f, buzz(1.2f, 120f, 0.35f) to 0f, lightning() to 0.05f), 0.2f)
        Combo.STORM_EYE -> reverb(layer(1.8f, vortex() to 0f, lightning() to 0.3f, lightning() to 0.65f, buzz(0.8f, 90f, 0.2f) to 0.3f), 0.35f)
        Combo.ADRENALINE -> reverb(layer(1.8f, heartbeat(floatArrayOf(0f, 0.45f, 0.8f, 1.08f, 1.3f)) to 0f, sweep(1.5f, 220f, 880f, 0.12f, 0f) to 0.1f, chimes(floatArrayOf(1318f, 1760f), 0.05f, 0.6f) to 1.3f), 0.2f)
        Combo.FROST_ARMOR -> reverb(layer(1.6f, ice() to 0f, shieldHum() to 0.05f, chimes(floatArrayOf(2093f, 2637f, 3136f), 0.06f, 1.2f) to 0.15f), 0.45f)
        Combo.BLIZZARD -> reverb(layer(2.2f, wind(2.1f, 0.9f) to 0f, chimes(floatArrayOf(2637f, 3136f, 2349f, 3520f), 0.25f, 1.6f, soft = true) to 0.2f), 0.5f)
        Combo.FROZEN_HEART -> reverb(layer(1.8f, chimes(floatArrayOf(2093f, 1568f, 1318f, 1046f), 0.1f, 1.4f) to 0f, chimes(floatArrayOf(523f, 659f, 784f), 0.09f, 1.2f, soft = true) to 0.35f, ice() to 0f), 0.5f)
        Combo.METEOR_SHOWER -> reverb(layer(3.4f, *Array(5) { i -> fallBoom(0.55f, 0.6f + 0.1f * i) to i * 0.6f }), 0.3f)
        Combo.THUNDER_STAR -> reverb(layer(2.4f, lightning() to 0f, lightning() to 0.25f, boom(2f, 65f, 1f) to 0.4f, buzz(1f, 80f, 0.25f) to 0.4f), 0.4f)
        Combo.FORTRESS -> reverb(layer(2.4f, rumble(1.6f, 0.9f) to 0f, gong() to 0.35f, clang() to 0.35f), 0.45f)
        Combo.COMET -> reverb(layer(2.2f, sweep(1.0f, 3200f, 900f, 0.12f, 0f) to 0f, boom(1.4f, 80f, 0.7f) to 0.9f, glassShatter() to 0.95f), 0.35f)
        Combo.LIFE_DRAIN -> reverb(layer(2.2f, spin(sweep(2f, 330f, 110f, 0.3f, 3f), 2.5f) to 0f, chimes(floatArrayOf(392f, 523f), 0.2f, 1.4f, soft = true) to 0.5f), 0.45f)
        Combo.BLACK_HOLE -> reverb(layer(2.8f, sweep(1.6f, 420f, 28f, 0.45f, 0f) to 0f, rumble(1.6f, 0.7f) to 0.2f, boom(1.4f, 55f, 1f) to 1.5f), 0.5f)
        Combo.STARFALL -> reverb(layer(2.4f, chimes(floatArrayOf(3136f, 2637f, 2349f, 2093f, 1760f, 1568f, 1318f), 0.07f, 1.6f) to 0f, boom(1.0f, 90f, 0.5f) to 0.65f, chimes(floatArrayOf(523f, 659f, 784f, 1046f), 0.08f, 1.2f, soft = true) to 0.7f), 0.55f)
        Combo.ELEMENTAL_STORM -> reverb(layer(3f, gong() to 0f, firestormRoar() to 0.2f, glassShatter() to 0.5f, lightning() to 0.8f, boom(2f, 60f, 1f) to 1f), 0.5f)
        Combo.DIVINE_PROTECTION -> reverb(layer(3f, gong() to 0f, choirChord(floatArrayOf(392f, 493.9f, 587.3f, 784f, 987.8f), 2.6f) to 0.1f, mirrorShimmer() to 0.4f), 0.6f)
        Combo.APOCALYPSE -> reverb(layer(3.4f, sweep(1.4f, 900f, 40f, 0.35f, 0f) to 0f, lightning() to 0.9f, boom(2.4f, 45f, 1f) to 1.2f, boom(2f, 70f, 1f) to 1.5f, rumble(1.8f, 0.8f) to 1.3f), 0.5f)
        Combo.REBIRTH -> reverb(layer(3f, sweep(1.2f, 400f, 2400f, 0.2f, 8f) to 0f, crackle(1.4f, 60f, 0.45f) to 0f, choirChord(floatArrayOf(261.6f, 329.6f, 392f, 523.3f), 2.2f) to 0.8f), 0.55f)
        Combo.ICE_AGE -> reverb(layer(3f, wind(2.6f, 1f) to 0f, glassShatter() to 0.3f, rumble(1.2f, 0.6f) to 0.3f, chimes(floatArrayOf(3520f, 2637f, 2093f), 0.15f, 1.6f) to 0.9f), 0.6f)
        Combo.PLASMA_STORM -> reverb(layer(3f, buzz(2.4f, 70f, 0.4f) to 0f, firestormRoar() to 0.1f, lightning() to 0.3f, lightning() to 0.9f, spin(sweep(1.6f, 600f, 300f, 0.15f, 0f), 6f) to 0.6f), 0.4f)
        else -> buffers[Sfx.COMBO]!!
    }

    /** Mixes sources, each starting at its own time (seconds), into a buffer [sec] long (or longer). */
    internal fun layer(sec: Float, vararg parts: Pair<FloatArray, Float>): FloatArray {
        var len = n(sec)
        for ((src, at) in parts) len = max(len, n(at) + src.size)
        val out = FloatArray(len)
        for ((src, at) in parts) {
            val start = n(at)
            for (i in src.indices) out[start + i] += src[i]
        }
        var peak = 0f
        for (v in out) peak = max(peak, abs(v))
        if (peak > 1f) for (i in out.indices) out[i] /= peak
        return out
    }

    /** A gliding tone from [f0] to [f1] with optional vibrato (Hz). */
    internal fun sweep(sec: Float, f0: Float, f1: Float, amp: Float, vibrato: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var ph = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val f = f0 * (f1 / f0).pow(t) * (1f + if (vibrato > 0f) 0.03f * sin(2 * PI * vibrato * i / RATE).toFloat() else 0f)
            ph += 2 * PI * f / RATE
            out[i] = (sin(ph).toFloat() + 0.3f * sin(2 * ph).toFloat()) * amp * env(i, len, 0.15f, 1.5f)
        }
        return out
    }

    /** Amplitude-wobbles a sound, as if spinning around the listener. */
    internal fun spin(x: FloatArray, hz: Float): FloatArray {
        for (i in x.indices) x[i] *= 0.6f + 0.4f * sin(2 * PI * hz * i / RATE).toFloat()
        return x
    }

    /** An electric buzz: a clipped low tone with random crackles. */
    internal fun buzz(sec: Float, f: Float, amp: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        for (i in 0 until len) {
            val sq = tanh(6f * sin(2 * PI * f * i / RATE).toFloat())
            val crack = if (Random.nextFloat() < 0.004f) noise() * 3f else 0f
            out[i] = (sq * 0.5f + noise() * 0.15f + crack) * amp * env(i, len, 0.05f, 1.2f)
        }
        return out
    }

    /** Howling wind: band-passed noise whose center drifts. */
    internal fun wind(sec: Float, amp: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var low = 0f; var band = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / RATE
            val fcHz = 500f + 350f * sin(2 * PI * 0.7 * t).toFloat() + 150f * sin(2 * PI * 1.9 * t).toFloat()
            val fc = 2f * sin(PI * fcHz / RATE).toFloat()
            val high = noise() - low - 0.25f * band
            band += fc * high; low += fc * band
            out[i] = band * amp * env(i, len, 0.2f, 1.2f)
        }
        return out
    }

    /** A deep stone rumble. */
    internal fun rumble(sec: Float, amp: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var low = 0f
        for (i in 0 until len) {
            low += (noise() - low) * 0.008f
            out[i] = (low * 8f + 0.3f * sin(2 * PI * 42 * i / RATE).toFloat()) * amp * env(i, len, 0.1f, 1.4f)
        }
        return out
    }

    /** Heart thumps at the given times. */
    internal fun heartbeat(times: FloatArray): FloatArray {
        val len = n(times.last() + 0.5f)
        val out = FloatArray(len)
        for (at in times) {
            val start = n(at)
            for (k in 0 until n(0.22f)) {
                if (start + k >= len) break
                val t = k.toFloat() / RATE
                out[start + k] += sin(2 * PI * (70 - 60 * t) * t).toFloat() * exp(-t * 18f) * 0.9f
            }
        }
        return out
    }

    /** A small meteor: a falling whistle and a thud. */
    private fun fallBoom(sec: Float, pitch: Float): FloatArray {
        val wh = sweep(sec, 2000f * pitch, 500f * pitch, 0.1f, 0f)
        val b = boom(0.8f, 90f * pitch, 0.7f)
        val out = FloatArray(wh.size + b.size)
        for (i in wh.indices) out[i] += wh[i]
        for (i in b.indices) out[wh.size + i - min(wh.size, n(0.05f))] += b[i] * 0.7f
        return out
    }

    internal fun choirChord(freqs: FloatArray, sec: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        for (i in 0 until len) {
            val t = i.toFloat() / RATE
            val vib = 1f + 0.004f * sin(2 * PI * 5.2 * t).toFloat()
            var s = 0f
            for ((k, f) in freqs.withIndex()) {
                val ph = 2 * PI * f * vib * t
                s += (sin(ph).toFloat() + 0.35f * sin(2 * ph).toFloat() + 0.15f * sin(3 * ph).toFloat()) / (k + 2f)
            }
            out[i] = s * env(i, len, 0.25f, 1.3f) * 0.5f
        }
        return out
    }


    internal fun n(sec: Float) = (sec * RATE).toInt()
    internal fun noise() = Random.nextFloat() * 2f - 1f

    internal fun env(i: Int, total: Int, attack: Float, curve: Float = 3f): Float {
        val t = i.toFloat() / total
        val a = if (t < attack) t / attack else 1f
        val r = (1f - t).coerceAtLeast(0f).pow(curve)
        return a * r
    }

    /** Band-passed noise with a frequency sweep up then down. */
    internal fun whoosh(sec: Float, f0: Float, f1: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var low = 0f; var band = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val f = f0 + (f1 - f0) * sin(PI * t).toFloat()
            val fc = 2f * sin(PI * f / RATE).toFloat()
            val high = noise() - low - 0.6f * band
            band += fc * high
            low += fc * band
            out[i] = band * env(i, len, 0.25f, 1.6f) * 0.9f
        }
        return out
    }

    internal fun crackle(sec: Float, density: Float, amp: Float, shaped: Boolean = true): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var i = 0
        while (i < len) {
            i += (RATE / density * Random.nextFloat()).toInt() + 1
            val pop = n(0.002f + Random.nextFloat() * 0.006f)
            val a = amp * (0.3f + Random.nextFloat())
            for (k in 0 until pop) if (i + k < len) out[i + k] += noise() * a * (1f - k.toFloat() / pop)
        }
        if (shaped) for (k in 0 until len) out[k] *= env(k, len, 0.05f, 1.2f)
        return out
    }

    internal fun lightning(): FloatArray {
        val len = n(0.9f)
        val out = crackle(0.9f, 220f, 0.9f)
        var ph = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val f = 1800.0 * exp(-t * 4.0) + 90.0
            ph += 2 * PI * f / RATE
            val zap = (if (sin(ph) > 0) 1f else -1f) * 0.25f * (1f - t).pow(2)
            out[i] = out[i] + zap + noise() * 0.15f * (1f - t).pow(4)
        }
        return reverb(out, 0.25f)
    }

    internal fun boom(sec: Float, f0: Float, noiseAmt: Float): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        var ph = 0.0
        var low = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val f = f0 * exp(-t * 3.0).toFloat() + 28f
            ph += 2 * PI * f / RATE
            low += (noise() - low) * 0.04f
            val body = sin(ph).toFloat() * (1f - t).pow(2.2f)
            val rumble = low * noiseAmt * 3f * (1f - t).pow(1.5f)
            val crack = if (t < 0.03f) noise() * (1f - t / 0.03f) else 0f
            out[i] = tanh((body * 1.3f + rumble + crack * 0.7f) * 1.6f)
        }
        return out
    }

    internal fun shieldHum(): FloatArray {
        val len = n(1.3f)
        val out = FloatArray(len)
        val freqs = floatArrayOf(220f, 330f, 441f, 662f)
        for (i in 0 until len) {
            val t = i.toFloat() / RATE
            var s = 0f
            for ((k, f) in freqs.withIndex()) s += sin(2 * PI * f * t).toFloat() / (k + 1.5f)
            val trem = 0.75f + 0.25f * sin(2 * PI * 9 * t).toFloat()
            out[i] = s * trem * env(i, len, 0.08f, 1.3f) * 0.55f
        }
        return out
    }

    internal fun clang(): FloatArray {
        val len = n(0.9f)
        val out = FloatArray(len)
        val partials = floatArrayOf(523f, 1307f, 2011f, 3120f, 4410f)
        for (i in 0 until len) {
            val t = i.toFloat() / RATE
            var s = 0f
            for ((k, f) in partials.withIndex()) s += sin(2 * PI * f * t).toFloat() * exp(-t * (4f + k * 3f)) / (k + 1)
            out[i] = s * 0.8f + if (i < n(0.01f)) noise() * 0.4f else 0f
        }
        return reverb(out, 0.25f)
    }

    internal fun ice(): FloatArray {
        val len = n(0.8f)
        val out = FloatArray(len)
        repeat(14) {
            val start = n(Random.nextFloat() * 0.45f)
            val f = 1800f + Random.nextFloat() * 2600f
            val dur = n(0.18f)
            for (k in 0 until dur) {
                if (start + k >= len) break
                val t = k.toFloat() / RATE
                out[start + k] += sin(2 * PI * f * t).toFloat() * exp(-t * 22f) * 0.22f
            }
        }
        val hiss = whoosh(0.8f, 3000f, 7000f)
        for (i in 0 until len) out[i] += hiss[i] * 0.35f
        return reverb(out, 0.3f)
    }

    internal fun chimes(freqs: FloatArray, spacing: Float, sec: Float, soft: Boolean = false): FloatArray {
        val len = n(sec)
        val out = FloatArray(len)
        for ((idx, f) in freqs.withIndex()) {
            val start = n(idx * spacing)
            for (k in 0 until len - start) {
                val t = k.toFloat() / RATE
                val decay = exp(-t * if (soft) 2.2f else 3.2f)
                val atk = min(1f, t / 0.004f)
                val s = sin(2 * PI * f * t).toFloat() + 0.3f * sin(2 * PI * f * 2.01 * t).toFloat()
                out[start + k] += s * decay * atk * 0.28f
            }
        }
        return out
    }

    internal fun vortex(): FloatArray {
        val len = n(1.0f)
        val out = FloatArray(len)
        var low = 0f; var band = 0f
        var ph = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val lfo = 0.5f + 0.5f * sin(2 * PI * 7 * t * (1 + t)).toFloat()
            val f = 300f + 2200f * lfo
            val fc = 2f * sin(PI * f / RATE).toFloat()
            val high = noise() - low - 0.4f * band
            band += fc * high; low += fc * band
            ph += 2 * PI * (600.0 - 450.0 * t) / RATE
            out[i] = (band * 0.7f + sin(ph).toFloat() * 0.25f) * env(i, len, 0.15f, 1.5f)
        }
        return out
    }

    internal fun hit(): FloatArray {
        val len = n(0.5f)
        val out = FloatArray(len)
        var ph = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / len
            ph += 2 * PI * (130.0 * exp(-t * 4.0) + 45.0) / RATE
            out[i] = tanh((sin(ph).toFloat() * (1f - t).pow(3) + noise() * (1f - t).pow(10) * 0.8f) * 2f)
        }
        return out
    }

    internal fun fizzle(): FloatArray {
        val len = n(0.45f)
        val out = FloatArray(len)
        var low = 0f
        for (i in 0 until len) {
            low += (noise() - low) * 0.15f
            out[i] = low * env(i, len, 0.05f, 2.5f) * 1.6f
        }
        return out
    }

    internal fun gong(): FloatArray {
        val len = n(1.8f)
        val out = FloatArray(len)
        val partials = floatArrayOf(110f, 220.7f, 331f, 512f, 697f)
        for (i in 0 until len) {
            val t = i.toFloat() / RATE
            var s = 0f
            for ((k, f) in partials.withIndex()) s += sin(2 * PI * f * t).toFloat() * exp(-t * (1.2f + k)) / (k + 1)
            out[i] = s * min(1f, t / 0.01f) * 0.7f
        }
        return out
    }

    /** 8 second seamless loop: every frequency completes a whole number of cycles. */
    /** A two-bar loop of deep war drums with a low pulse (about 100 beats a minute). */
    private fun warDrums(): FloatArray {
        val beat = 0.6f
        val len = n(beat * 8)
        val out = FloatArray(len)
        // Hits: (beat, pitch Hz, loudness).
        val hits = listOf(
            Triple(0f, 58f, 1f), Triple(1f, 72f, 0.55f), Triple(1.5f, 72f, 0.4f), Triple(2f, 58f, 0.9f),
            Triple(3f, 90f, 0.6f), Triple(4f, 58f, 1f), Triple(5f, 72f, 0.55f), Triple(5.5f, 66f, 0.45f),
            Triple(6f, 58f, 0.9f), Triple(6.5f, 90f, 0.5f), Triple(7f, 104f, 0.6f), Triple(7.5f, 104f, 0.5f),
        )
        for ((at, f, amp) in hits) {
            val start = n(at * beat)
            val dur = n(0.45f)
            var ph = 0.0
            for (k in 0 until dur) {
                val idx = (start + k) % len
                val t = k.toFloat() / RATE
                val freq = f * (1f + 0.8f * exp(-t * 30f))
                ph += 2 * PI * freq / RATE
                val body = sin(ph).toFloat() * exp(-t * 7f)
                val skin = noise() * exp(-t * 45f) * 0.35f
                out[idx] += (body + skin) * amp * 0.8f
            }
        }
        // A low ominous pulse under the drums.
        for (i in 0 until len) {
            val t = i.toFloat() / RATE
            val swell = 0.5f + 0.5f * sin(2 * PI * t / (beat * 8)).toFloat()
            out[i] += sin(2 * PI * 36.7 * t).toFloat() * 0.12f * swell
        }
        return out
    }

    private fun ambientDrone(): FloatArray {
        val sec = 8
        val len = RATE * sec
        val out = FloatArray(len)
        val freqs = floatArrayOf(55f, 82.5f, 110f, 165f, 220.125f)
        val amps = floatArrayOf(0.35f, 0.22f, 0.18f, 0.08f, 0.05f)
        for (i in 0 until len) {
            val t = i.toDouble() / RATE
            var s = 0.0
            for (k in freqs.indices) {
                val lfo = 0.6 + 0.4 * sin(2 * PI * (k + 1) * t / sec + k)
                s += sin(2 * PI * freqs[k] * t) * amps[k] * lfo
            }
            out[i] = s.toFloat() * 0.6f
        }
        return out
    }

    /** A shimmering loop played while the player is drawing. */
    private fun penLoop(): FloatArray {
        val len = RATE * 2
        val out = FloatArray(len)
        var low = 0f; var band = 0f
        for (i in 0 until len) {
            val t = i.toDouble() / RATE
            val fc = 2f * sin(PI * 5000.0 / RATE).toFloat()
            val high = noise() - low - 0.3f * band
            band += fc * high; low += fc * band
            val shimmer = sin(2 * PI * 1760 * t) * 0.15 * (0.5 + 0.5 * sin(2 * PI * 3 * t))
            out[i] = band * 0.18f + shimmer.toFloat()
        }
        // Crossfade the ends to hide the seam of the noise.
        val fade = n(0.05f)
        for (i in 0 until fade) {
            val a = i.toFloat() / fade
            out[i] = out[i] * a + out[len - fade + i] * (1f - a)
        }
        return out
    }

    // ------------------------------------------------------------------
    // Named combo sounds
    // ------------------------------------------------------------------

    /** A pressure-release hiss over a soft low rumble, swelling then fading. */
    private fun steamHiss(): FloatArray {
        val len = n(1.6f)
        val out = FloatArray(len)
        var prev = 0f
        var low = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val nz = noise()
            val high = nz - prev // crude high-pass: bright hiss
            prev = nz
            low += (noise() - low) * 0.02f
            val swell = if (t < 0.12f) t / 0.12f else (1f - t).pow(1.4f)
            out[i] = (high * 0.35f * (0.6f + 0.4f * sin(2 * PI * 13 * t).toFloat()) + low * 2.2f) * swell
        }
        return reverb(out, 0.35f)
    }

    /** Breaking glass: a sharp crack and a shower of bright detuned pings. */
    internal fun glassShatter(): FloatArray {
        val len = n(1.3f)
        val out = FloatArray(len)
        for (i in 0 until n(0.04f)) out[i] += noise() * (1f - i.toFloat() / n(0.04f))
        repeat(40) {
            val start = n(Random.nextFloat().pow(2) * 0.7f)
            val f = 2500f + Random.nextFloat() * 6000f
            val dur = n(0.08f + Random.nextFloat() * 0.25f)
            val a = 0.08f + Random.nextFloat() * 0.12f
            for (k in 0 until dur) {
                if (start + k >= len) break
                val t = k.toFloat() / RATE
                out[start + k] += (sin(2 * PI * f * t).toFloat() + 0.4f * sin(2 * PI * f * 2.76 * t).toFloat()) * exp(-t * 30f) * a
            }
        }
        val zap = lightning()
        for (i in 0 until min(len, zap.size)) out[i] += zap[i] * 0.35f
        return reverb(out, 0.3f)
    }

    /** A roaring wall of fire: low band noise, dense crackle and a falling whoosh. */
    internal fun firestormRoar(): FloatArray {
        val len = n(1.9f)
        val out = FloatArray(len)
        var low = 0f; var band = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val fc = 2f * sin(PI * (180f + 220f * sin(PI * t).toFloat()) / RATE).toFloat()
            val high = noise() - low - 0.5f * band
            band += fc * high; low += fc * band
            out[i] = band * 1.4f * env(i, len, 0.1f, 1.2f)
        }
        val cr = crackle(1.9f, 90f, 0.55f)
        val wh = whoosh(1.2f, 900f, 200f)
        for (i in 0 until len) out[i] += cr[i] + (if (i < wh.size) wh[i] * 0.6f else 0f)
        return reverb(boomTail(out), 0.3f)
    }

    private fun boomTail(x: FloatArray): FloatArray {
        val b = boom(0.9f, 70f, 0.6f)
        for (i in b.indices) if (i < x.size) x[i] += b[i] * 0.5f
        return x
    }

    /** Shimmering bells with a slow chorus, like light bouncing between mirrors. */
    internal fun mirrorShimmer(): FloatArray {
        val len = n(1.7f)
        val out = FloatArray(len)
        val freqs = floatArrayOf(1046f, 1318f, 1568f, 2093f)
        for ((idx, f) in freqs.withIndex()) {
            val start = n(idx * 0.06f)
            for (k in 0 until len - start) {
                val t = k.toFloat() / RATE
                val decay = exp(-t * 2.4f)
                val s = sin(2 * PI * f * t).toFloat() + sin(2 * PI * f * 1.007 * t).toFloat() + 0.5f * sin(2 * PI * f * 0.5 * t).toFloat()
                out[start + k] += s * decay * min(1f, t / 0.01f) * 0.12f
            }
        }
        val sw = vortex()
        for (i in 0 until min(len, sw.size)) out[i] += sw[i] * 0.3f
        return reverb(out, 0.5f)
    }

    /** Two rising sweeps that meet in a bright chord and a deep impact. */
    private fun dualCast(): FloatArray {
        val len = n(1.6f)
        val out = FloatArray(len)
        var p1 = 0.0; var p2 = 0.0
        val rise = n(0.45f)
        for (i in 0 until rise) {
            val t = i.toFloat() / rise
            p1 += 2 * PI * (220.0 + 660.0 * t * t) / RATE
            p2 += 2 * PI * (330.0 + 990.0 * t * t) / RATE
            out[i] += (sin(p1).toFloat() + sin(p2).toFloat()) * 0.18f * t
        }
        val chord = chimes(floatArrayOf(523f, 784f, 1046f, 1568f), 0.0f, 1.1f)
        val b = boom(1.0f, 80f, 0.7f)
        for (i in chord.indices) if (rise + i < len) out[rise + i] += chord[i] * 0.9f
        for (i in b.indices) if (rise + i < len) out[rise + i] += b[i] * 0.6f
        return reverb(out, 0.35f)
    }

    /** A warm choir-like major chord with vibrato and soft bells. */
    private fun sanctuaryChoir(): FloatArray {
        val len = n(2.0f)
        val out = FloatArray(len)
        val freqs = floatArrayOf(261.6f, 329.6f, 392f, 523.3f, 659.3f)
        for (i in 0 until len) {
            val t = i.toFloat() / RATE
            val vib = 1f + 0.004f * sin(2 * PI * 5.5 * t).toFloat()
            var s = 0f
            for ((k, f) in freqs.withIndex()) {
                // Each voice: fundamental plus soft "vowel" partials.
                val ph = 2 * PI * f * vib * t
                s += (sin(ph).toFloat() + 0.35f * sin(2 * ph).toFloat() + 0.15f * sin(3 * ph).toFloat()) / (k + 2f)
            }
            out[i] = s * env(i, len, 0.25f, 1.3f) * 0.5f
        }
        val bells = chimes(floatArrayOf(1046f, 1318f, 1568f), 0.12f, 1.2f, soft = true)
        for (i in bells.indices) if (i < len) out[i] += bells[i] * 0.6f
        return reverb(out, 0.5f)
    }

    // ------------------------------------------------------------------
    // Arena ambience beds (8 s seamless loops)
    // ------------------------------------------------------------------

    private fun arenaAmbience(id: Int): FloatArray {
        val sec = 8f
        val len = n(sec)
        val out = FloatArray(len)
        fun put(src: FloatArray, at: Float, g: Float) {
            val start = n(at)
            for (i in src.indices) out[(start + i) % len] += src[i] * g
        }
        when (id) {
            0 -> { // Wizard tower: night breeze, candle crackle, a distant bell.
                put(steadyWind(sec, 0.35f, 380f, 0.25f), 0f, 1f)
                put(crackle(sec, 18f, 0.08f, shaped = false), 0f, 1f)
                put(reverb(chimes(floatArrayOf(392f), 0f, 3f, soft = true), 0.6f), 1.5f, 0.35f)
                put(reverb(chimes(floatArrayOf(587f), 0f, 3f, soft = true), 0.6f), 5.5f, 0.22f)
            }
            1 -> { // Crystal cave: water drops in a big echoing space, a low hum.
                put(hum(sec, 55f, 0.18f), 0f, 1f)
                val rnd = Random(11)
                repeat(9) { put(reverb(drip(900f + rnd.nextFloat() * 900f), 0.7f), rnd.nextFloat() * sec, 0.55f + rnd.nextFloat() * 0.4f) }
            }
            2 -> { // Ancient library: room tone, a slow clock, rustling pages.
                put(hum(sec, 70f, 0.06f), 0f, 1f)
                put(steadyWind(sec, 0.1f, 900f, 0.4f), 0f, 1f)
                for (t in 0 until 8) put(reverb(tick(if (t % 2 == 0) 2200f else 1900f), 0.4f), t.toFloat(), 0.35f)
                val rnd = Random(5)
                repeat(4) { put(rustle(), rnd.nextFloat() * sec, 0.5f) }
            }
            3 -> { // Volcano heart: deep roar, bubbling lava, crackling fire.
                put(steadyRumble(sec, 0.55f), 0f, 1f)
                put(crackle(sec, 60f, 0.12f, shaped = false), 0f, 1f)
                val rnd = Random(3)
                repeat(14) { put(bubble(120f + rnd.nextFloat() * 160f), rnd.nextFloat() * sec, 0.5f) }
            }
            else -> { // Sky temple: rushing wind and a soft airy choir.
                put(steadyWind(sec, 0.55f, 600f, 0.5f), 0f, 1f)
                put(airPad(sec), 0f, 0.5f)
            }
        }
        var peak = 0f
        for (v in out) peak = max(peak, abs(v))
        if (peak > 0.9f) for (i in out.indices) out[i] *= 0.9f / peak
        return out
    }

    /** Makes [gen] (len + fade samples long) loop seamlessly by blending its tail into its head. */
    private fun seamless(gen: FloatArray, len: Int): FloatArray {
        val fade = gen.size - len
        val out = gen.copyOf(len)
        for (i in 0 until fade) {
            val k = i.toFloat() / fade
            out[i] = gen[i] * k + gen[len + i] * (1f - k)
        }
        return out
    }

    /** Endless band-passed wind with gusts; its drift completes whole cycles in [sec]. */
    private fun steadyWind(sec: Float, amp: Float, center: Float, swing: Float): FloatArray {
        val len = n(sec)
        val gen = FloatArray(len + n(0.5f))
        var low = 0f; var band = 0f
        for (i in gen.indices) {
            val t = i.toFloat() / len
            val gust = 0.6f + 0.4f * sin(2 * PI * 2 * t).toFloat() * sin(2 * PI * 3 * t).toFloat()
            val fcHz = center * (1f + swing * sin(2 * PI * t).toFloat())
            val fc = 2f * sin(PI * fcHz / RATE).toFloat()
            val high = noise() - low - 0.3f * band
            band += fc * high; low += fc * band
            gen[i] = band * amp * gust
        }
        return seamless(gen, len)
    }

    private fun steadyRumble(sec: Float, amp: Float): FloatArray {
        val len = n(sec)
        val gen = FloatArray(len + n(0.5f))
        var low = 0f
        for (i in gen.indices) {
            low += (noise() - low) * 0.006f
            val t = i.toFloat() / len
            gen[i] = (low * 9f * (0.75f + 0.25f * sin(2 * PI * 4 * t).toFloat()) + 0.18f * sin(2 * PI * 38 * i / RATE).toFloat()) * amp
        }
        return seamless(gen, len)
    }

    /** A soft tone whose frequency fits the loop exactly. */
    private fun hum(sec: Float, f: Float, amp: Float): FloatArray {
        val len = n(sec)
        val cycles = (f * sec).toInt().toFloat()
        return FloatArray(len) { i ->
            val t = i.toFloat() / len
            (sin(2 * PI * cycles * t).toFloat() + 0.4f * sin(2 * PI * cycles * 2 * t).toFloat()) * amp * (0.8f + 0.2f * sin(2 * PI * 2 * t).toFloat())
        }
    }

    /** A water drop: a quick upward "plink". */
    internal fun drip(f: Float): FloatArray {
        val len = n(0.18f)
        var ph = 0.0
        return FloatArray(len) { i ->
            val t = i.toFloat() / RATE
            ph += 2 * PI * f * (1f + t * 9f) / RATE
            sin(ph).toFloat() * exp(-t * 30f) * 0.5f
        }
    }

    internal fun tick(f: Float): FloatArray {
        val len = n(0.05f)
        return FloatArray(len) { i -> val t = i.toFloat() / RATE; (sin(2 * PI * f * t).toFloat() * 0.5f + noise() * 0.3f) * exp(-t * 120f) * 0.6f }
    }

    /** A page turning: a short swish of bright noise. */
    internal fun rustle(): FloatArray {
        val len = n(0.35f)
        var prev = 0f
        return FloatArray(len) { i ->
            val x = noise(); val hp = x - prev; prev = x
            hp * env(i, len, 0.3f, 2f) * 0.18f * (0.6f + 0.4f * if (Random.nextFloat() < 0.02f) 2f else 1f)
        }
    }

    /** A thick lava bubble popping. */
    internal fun bubble(f: Float): FloatArray {
        val len = n(0.14f)
        var ph = 0.0
        return FloatArray(len) { i ->
            val t = i.toFloat() / len
            ph += 2 * PI * f * (1f + t * 1.6f) / RATE
            sin(ph).toFloat() * sin(PI * t).toFloat() * 0.55f
        }
    }

    /** A breathy major chord for the sky temple (whole cycles, so it loops). */
    private fun airPad(sec: Float): FloatArray {
        val len = n(sec)
        val freqs = floatArrayOf(261.6f, 392f, 523.3f, 659.3f)
        val out = FloatArray(len)
        for ((k, f) in freqs.withIndex()) {
            val cycles = (f * sec).toInt().toFloat()
            for (i in 0 until len) {
                val t = i.toFloat() / len
                val swell = 0.5f + 0.5f * sin(2 * PI * (t + k * 0.25f)).toFloat()
                out[i] += sin(2 * PI * cycles * t).toFloat() * swell * 0.06f
            }
        }
        val gen = FloatArray(len + n(0.3f))
        var low = 0f
        for (i in gen.indices) { low += (noise() - low) * 0.05f; gen[i] = low * 0.05f }
        val breath = seamless(gen, len)
        for (i in 0 until len) out[i] += breath[i]
        return out
    }

    internal fun mixOf(a: FloatArray, b: FloatArray, ga: Float, gb: Float): FloatArray {
        val out = FloatArray(max(a.size, b.size))
        for (i in a.indices) out[i] += a[i] * ga
        for (i in b.indices) out[i] += b[i] * gb
        return out
    }

    /** Small Schroeder reverb: 4 parallel combs + 2 series all-passes. Adds a tail. */
    internal fun reverb(input: FloatArray, wet: Float): FloatArray {
        val tail = n(0.8f)
        val len = input.size + tail
        val dry = FloatArray(len)
        System.arraycopy(input, 0, dry, 0, input.size)
        val acc = FloatArray(len)
        val combs = intArrayOf(1557, 1617, 1491, 1422)
        for (d in combs) {
            val buf = FloatArray(d)
            var idx = 0
            for (i in 0 until len) {
                val y = buf[idx]
                buf[idx] = dry[i] + y * 0.78f
                acc[i] += y
                idx = (idx + 1) % d
            }
        }
        for (d in intArrayOf(225, 556)) {
            val buf = FloatArray(d)
            var idx = 0
            for (i in 0 until len) {
                val b = buf[idx]
                val y = -acc[i] + b
                buf[idx] = acc[i] + b * 0.5f
                acc[i] = y
                idx = (idx + 1) % d
            }
        }
        val out = FloatArray(len)
        var peak = 0f
        for (i in 0 until len) {
            out[i] = dry[i] + acc[i] * wet * 0.25f
            peak = max(peak, abs(out[i]))
        }
        if (peak > 1f) for (i in 0 until len) out[i] /= peak
        return out
    }
}
