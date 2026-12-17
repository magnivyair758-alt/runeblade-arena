package com.spellcast.duel.game

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.audio.Haptics
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.InputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ComboMotifTest {
    private val generated = Combo.pairs.filter(ComboMotif::applies)

    @Test
    fun everyGeneratedPairHasItsOwnMotif() {
        println("GENERATED ${generated.size} of ${Combo.pairs.size}")
        assertTrue(generated.size > 200)
        val codes = generated.map { assertNotNull(it.name, ComboMotif.of(it)); ComboMotif.of(it)!!.code }
        assertEquals("motifs must be unique", codes.size, codes.toSet().size)
        // Every shape is used, and signatures/classics keep their own art.
        assertEquals(ComboMotif.Shape.entries.toSet(), generated.map { ComboMotif.of(it)!!.shape }.toSet())
        for (c in Combo.entries.filter { it.isClassic || it.isTriple || it.recipe == Combo.Recipe.SIGNATURE }) assertTrue(ComboMotif.of(c) == null)
    }

    @Test
    fun seedDependsOnlyOnThePair() {
        for (c in generated) assertEquals(ComboMotif.seed(c), c.spells.map { it.name }.sorted().fold(0x5EEDL) { a, n -> a * 1_000_003L + n.hashCode() })
    }

    @Test
    fun pairsGetTheirOwnPitchAndVibration() {
        val pitches = generated.map { SoundEngine.comboPitch(it) }
        assertTrue(pitches.all { it in 0.85f..1.15f })
        assertTrue(pitches.toSet().size >= 20)
        val waves = generated.map { Haptics.pairWave(it).first.toList() to Haptics.pairWave(it).second.toList() }
        // Ordered spell pairs make the rhythms; only mirrored pairs could share one.
        assertTrue(waves.toSet().size > generated.size * 0.9)
        for ((t, a) in waves) assertEquals(t.size, a.size)
    }

    @Test
    fun motifSnapshots() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val dir = File("build/snapshots").apply { mkdirs() }
        val sample = ComboMotif.Shape.entries.map { sh -> generated.first { ComboMotif.of(it)!!.shape == sh } }
        for (q in listOf(GraphicsQuality.HIGH, GraphicsQuality.LOW)) for (c in sample) {
            if (q == GraphicsQuality.LOW && c != sample[0]) continue
            val engine = DuelEngine(
                Wizard("גבריאל", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 60),
                Wizard("אלדרה", Difficulty.MEDIUM.robe, Difficulty.MEDIUM.glow, 30),
            )
            val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 60, false, {})
            scene.graphics = q
            fun run(frames: Int) = repeat(frames) { engine.me.mana = 160f; engine.me.maxMana = 160f; engine.me.cooldowns.fill(0f); scene.update(1f / 60f, w, h) }
            run(200)
            for ((i, sp) in c.spells.withIndex()) {
                if (i > 0) run(40)
                engine.me.mana = 160f
                engine.castLocal(sp, true)
            }
            run(14)
            canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
            scene.draw(canvas, w, h)
            val small = Bitmap.createScaledBitmap(bmp, w / 2, h / 2, true)
            FileOutputStream(File(dir, "motif_${q.name.lowercase()}_${ComboMotif.of(c)!!.shape.name.lowercase()}.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
