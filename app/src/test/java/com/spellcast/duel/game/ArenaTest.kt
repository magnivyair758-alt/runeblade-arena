package com.spellcast.duel.game

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.data.InputMode
import com.spellcast.duel.fx.ArenaBackground
import com.spellcast.duel.net.NetMsg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArenaTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun arenasUnlockWithLevelAndFallBack() {
        assertEquals(listOf(1, 3, 6, 10, 15), Arena.entries.map { it.unlockLevel })
        assertEquals(Arena.TOWER, Arena.usable(Arena.SKY.id, 1))
        assertEquals(Arena.CAVE, Arena.usable(Arena.VOLCANO.id, 4))
        assertEquals(Arena.VOLCANO, Arena.usable(Arena.VOLCANO.id, 10))
        assertEquals(Arena.TOWER, Arena.usable(99, 30))
    }

    @Test
    fun bossesAndSurvivalGetArenasAutomatically() {
        // Every chapter has its own arena, and every arena is used by a chapter.
        assertEquals(Arena.entries.toSet(), Chapter.entries.map { Arena.forChapter(it) }.toSet())
        assertEquals(Arena.TOWER, Arena.forBoss(Boss.campaign.first()))
        assertEquals(Arena.VOLCANO, Arena.forBoss(Boss.CHAOS_GOD))
        assertEquals(Arena.SKY, Arena.forBoss(Boss.campaign.last()))
        // Survival: five waves per arena, then it tours the next one and wraps around.
        assertEquals(Arena.TOWER, Arena.forWave(1))
        assertEquals(Arena.TOWER, Arena.forWave(5))
        assertEquals(Arena.CAVE, Arena.forWave(6))
        assertEquals(Arena.SKY, Arena.forWave(25))
        assertEquals(Arena.TOWER, Arena.forWave(26))
    }

    @Test
    fun hostArenaChoiceTravelsOverTheNetwork() {
        for (a in Arena.entries) assertEquals(NetMsg.ArenaPick(a.id), NetMsg.decode(NetMsg.ArenaPick(a.id).encode()))
        // Older messages still decode as before.
        assertEquals(NetMsg.Start, NetMsg.decode(NetMsg.Start.encode()))
    }

    @Test
    fun everyArenaDrawsAtEveryQuality() {
        val bmp = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        for (a in Arena.entries) for (q in GraphicsQuality.entries) {
            val bg = ArenaBackground()
            bg.arena = a; bg.quality = q
            bg.draw(canvas, 360, 640)
            repeat(300) { bg.update(1f / 30f); if (it % 30 == 0) bg.draw(canvas, 360, 640) }
            bg.onImpact(180f, 300f, 0xFFFF5020.toInt(), 1.5f)
            bg.draw(canvas, 360, 640)
            // The arena really paints something (not a flat color).
            val px = IntArray(360 * 640)
            bmp.getPixels(px, 0, 360, 0, 0, 360, 640)
            assertTrue("$a $q is flat", px.toSet().size > 50)
            bg.camera = true
            bg.draw(canvas, 360, 640)
        }
    }

    @Test
    fun backgroundThinsOutWhenSpellsAreBusy() {
        fun motesAfter(load: Float): Int {
            val bg = ArenaBackground()
            bg.arena = Arena.VOLCANO; bg.quality = GraphicsQuality.HIGH
            bg.draw(Canvas(Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888)), 400, 800)
            bg.load = load
            var sum = 0
            repeat(600) { bg.update(1f / 60f); sum += bg.moteCount }
            return sum
        }
        val calm = motesAfter(0f)
        val busy = motesAfter(1f)
        assertTrue("calm=$calm busy=$busy", busy < calm * 0.6f)
    }

    @Test
    fun volcanoRumblesEveryFewSeconds() {
        val bg = ArenaBackground()
        bg.arena = Arena.VOLCANO
        bg.draw(Canvas(Bitmap.createBitmap(200, 400, Bitmap.Config.ARGB_8888)), 200, 400)
        var rumbles = 0
        repeat(60 * 60) { bg.update(1f / 60f); if (bg.takeRumble()) rumbles++ }
        assertTrue("rumbles=$rumbles", rumbles in 3..6)
        // Other arenas never shake.
        val calm = ArenaBackground()
        calm.arena = Arena.LIBRARY
        calm.draw(Canvas(Bitmap.createBitmap(200, 400, Bitmap.Config.ARGB_8888)), 200, 400)
        repeat(60 * 60) { calm.update(1f / 60f); assertTrue(!calm.takeRumble()) }
    }

    @Test
    fun survivalToursTheArenas() {
        val engine = DuelEngine(Wizard("א", 0, 0, 10), Wizard("ב", 0, 0, 10))
        val d = SurvivalDirector(engine, kotlin.random.Random(1))
        val scene = DuelScene(context, engine, d, CastingSetup(null, InputMode.TOUCH), 10, false, {})
        scene.arena = Arena.forWave(1)
        val seen = ArrayList<Arena>()
        scene.onArenaChanged = { seen.add(it) }
        d.wave = 6
        scene.update(1f / 60f, 400, 800)
        assertEquals(Arena.CAVE, scene.arena)
        assertEquals(listOf(Arena.CAVE), seen)
        d.wave = 7
        scene.update(1f / 60f, 400, 800)
        assertEquals(1, seen.size)
        assertNotEquals(Arena.TOWER, scene.arena)
    }
}
