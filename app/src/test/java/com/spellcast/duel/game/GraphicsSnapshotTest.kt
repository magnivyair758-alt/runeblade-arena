package com.spellcast.duel.game

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.data.InputMode
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The same three moments rendered at every graphics quality, for before / after comparisons of the
 * renderer (`-Dgfx.tag=before` names the files gfx_before_*). Deterministic: a fixed random source.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class GraphicsSnapshotTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val tag = System.getProperty("gfx.tag") ?: "now"

    private fun save(bmp: Bitmap, name: String) {
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        val dir = File("build/snapshots").apply { mkdirs() }
        java.io.FileOutputStream(File(dir, "gfx_${tag}_$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun wizard(name: String, robe: Int, glow: Int) = Wizard(name, robe, glow, 40)

    @Test
    fun moments() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        for (q in GraphicsQuality.entries) {
            // 1. A duel: a fireball in flight toward a shield, in the tower.
            GameRandom.source = kotlin.random.Random(5)
            run {
                val engine = DuelEngine(wizard("A", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt()), wizard("B", 0xFF9E1F3A.toInt(), 0xFFFF5C8A.toInt()))
                val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 60, false, {})
                scene.graphics = q
                scene.arena = Arena.TOWER
                fun run(n: Int) = repeat(n) { engine.me.mana = 100f; engine.foe.mana = 100f; engine.me.cooldowns.fill(0f); scene.update(1f / 60f, w, h) }
                run(260)
                engine.castLocal(Spell.FIREBALL, true)
                engine.castFoe(Spell.SHIELD)
                run(22)
                canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
                scene.draw(canvas, w, h)
                save(bmp, "${q.name.lowercase()}_duel")
                // 2. A generated combo bursting.
                val c = Combo.pairs.first { !it.isClassic && !it.isSignature }
                for ((i, sp) in c.spells.withIndex()) { if (i > 0) run(30); engine.castLocal(sp, true) }
                run(40)
                canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
                scene.draw(canvas, w, h)
                save(bmp, "${q.name.lowercase()}_combo")
            }
            // 3. A boss in its own arena.
            GameRandom.source = kotlin.random.Random(9)
            run {
                val boss = Boss.LAVA_DEMON
                val engine = DuelEngine(wizard("A", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt()), Wizard(boss.hebrewName, boss.robe, boss.glow, 40))
                val scene = DuelScene(context, engine, BossBrain(engine, boss), CastingSetup(null, InputMode.TOUCH), 40, false, {})
                scene.graphics = q
                fun run(n: Int) = repeat(n) { engine.me.hp = 100f; engine.me.mana = 100f; engine.me.cooldowns.fill(0f); scene.update(1f / 60f, w, h) }
                run(300)
                engine.castLocal(Spell.LIGHTNING, true)
                run(14)
                canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
                scene.draw(canvas, w, h)
                save(bmp, "${q.name.lowercase()}_boss")
            }
        }
        GameRandom.source = kotlin.random.Random.Default
        assertTrue(File("build/snapshots/gfx_${tag}_high_duel.png").exists())
    }
}
