package com.spellcast.duel.game

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.data.InputMode
import com.spellcast.duel.recognition.SpellTemplates
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Runs the real scenes (simulation + drawing into a bitmap) for many frames. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SceneRenderTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val w = 540
    private val h = 1170
    private val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bmp)

    private fun stroke(scene: com.spellcast.duel.fx.Scene, spell: Spell, cx: Float, cy: Float, size: Float) {
        val pts = SpellTemplates.canonical(spell).let { com.spellcast.duel.recognition.DollarRecognizer.resample(it, 40) }
        val t0 = SystemClock.uptimeMillis()
        fun ev(action: Int, i: Int) = MotionEvent.obtain(t0, t0 + i * 16L, action,
            cx + (pts[i].x - 0.5f) * size, cy + (pts[i].y - 0.5f) * size, 0)
        scene.onTouch(ev(MotionEvent.ACTION_DOWN, 0))
        for (i in 1 until pts.size) scene.onTouch(ev(MotionEvent.ACTION_MOVE, i))
        scene.onTouch(ev(MotionEvent.ACTION_UP, pts.size - 1))
    }

    @Test
    fun duelSceneRunsAndRenders() {
        for (d in Difficulty.entries) {
            val engine = DuelEngine(Wizard("אני", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 30), Wizard(d.wizardName, d.robe, d.glow, d.level))
            val ai = AiWizard(engine, d)
            val casts = ArrayList<Spell?>()
            // All 26 spells equipped, so every spell's visuals are drawn.
            val scene = DuelScene(context, engine, ai, CastingSetup(null, InputMode.TOUCH), 60, debug = true, onCastAttempt = { casts.add(it) })
                .apply { activeSpells = Spell.entries; hintsExpanded = d.ordinal == 1 }
            var frame = 0
            val spells = Spell.entries
            while (engine.phase.value != Phase.OVER && frame < 60 * 240) {
                scene.update(1f / 60f, w, h)
                if (frame % 2 == 0) scene.draw(canvas, w, h)
                if (engine.phase.value == Phase.FIGHT && frame % 50 == 0) {
                    engine.me.mana = 100f
                    stroke(scene, spells[(frame / 50) % spells.size], w / 2f, h * 0.6f, 300f)
                }
                frame++
            }
            println("$d: frames=$frame phase=${engine.phase.value} casts=${casts.size} recognized=${casts.count { it != null }} particles=${scene.fx.particles.count}")
            assertTrue("strokes should be recognized: $casts", casts.count { it != null } >= casts.size * 0.8)
        }
    }

    /** Two fingers drawing two shapes at the same time, as one multi-touch gesture. */
    private fun twoFingerStrokes(scene: com.spellcast.duel.fx.Scene, a: Spell, b: Spell, size: Float, releaseGapFrames: Int = 0, between: () -> Unit = {}) {
        val pa = com.spellcast.duel.recognition.DollarRecognizer.resample(SpellTemplates.canonical(a), 40)
        val pb = com.spellcast.duel.recognition.DollarRecognizer.resample(SpellTemplates.canonical(b), 40)
        val ax = w * 0.27f; val bx = w * 0.73f; val cy = h * 0.55f
        val t0 = SystemClock.uptimeMillis()
        val props = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER },
            MotionEvent.PointerProperties().apply { id = 1; toolType = MotionEvent.TOOL_TYPE_FINGER })
        fun coords(i: Int, j: Int) = arrayOf(
            MotionEvent.PointerCoords().apply { x = ax + (pa[i].x - 0.5f) * size; y = cy + (pa[i].y - 0.5f) * size; pressure = 1f; this.size = 1f },
            MotionEvent.PointerCoords().apply { x = bx + (pb[j].x - 0.5f) * size; y = cy + (pb[j].y - 0.5f) * size; pressure = 1f; this.size = 1f },
        )
        fun ev(action: Int, count: Int, i: Int, j: Int, k: Int) =
            MotionEvent.obtain(t0, t0 + k * 16L, action, count, props.copyOf(count).requireNoNulls(), coords(i, j).copyOf(count).requireNoNulls(), 0, 0, 1f, 1f, 0, 0, 0, 0)
        scene.onTouch(ev(MotionEvent.ACTION_DOWN, 1, 0, 0, 0))
        scene.onTouch(ev(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, 0, 0, 1))
        for (i in 1 until pa.size) scene.onTouch(ev(MotionEvent.ACTION_MOVE, 2, i, i, i + 1))
        // Second finger lifts first (pointer index 1), then the first finger.
        scene.onTouch(ev(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, pa.size - 1, pb.size - 1, pa.size + 1))
        repeat(releaseGapFrames) { between() }
        scene.onTouch(ev(MotionEvent.ACTION_UP, 1, pa.size - 1, pb.size - 1, pa.size + 2))
    }

    @Test
    fun twoFingerDualCastInDuel() {
        val engine = DuelEngine(Wizard("אני", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 30), Wizard("יריב", 0, 0, 30))
        val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 30, debug = false, onCastAttempt = {})
        val casts = ArrayList<GameEvent.Cast>()
        while (engine.phase.value != Phase.FIGHT) scene.update(1f / 60f, w, h)
        scene.update(1f / 60f, w, h)
        engine.me.mana = 100f
        val seen = { engine.events.filterIsInstance<GameEvent.Cast>().forEach { casts.add(it) } }
        twoFingerStrokes(scene, Spell.FIREBALL, Spell.ICE, 260f)
        seen()
        repeat(5) { scene.update(1f / 60f, w, h); scene.draw(canvas, w, h) }
        println("dual casts: ${casts.map { "${it.spell}+${it.partner} named=${it.named}" }}")
        assertTrue("expected a dual Fireball+Ice: ${casts.map { it.spell to it.partner }}", casts.any { it.partner != null && it.named == Combo.STEAM })
        assertTrue(engine.foe.steam > Combo.STEAM_TIME)
        // Too far apart (more than 0.8 s): two single casts instead.
        repeat(200) { scene.update(1f / 60f, w, h) }
        engine.me.mana = 100f; engine.me.cooldowns.fill(0f); engine.me.dualCooldown = 0f
        casts.clear()
        twoFingerStrokes(scene, Spell.FIREBALL, Spell.ICE, 260f, releaseGapFrames = 60) {
            seen(); scene.update(1f / 60f, w, h)
        }
        seen()
        val mine = engine.projectiles.filter { it.from == Side.ME }
        println("slow casts: ${mine.map { "${it.spell} dual=${it.dual}" }}")
        assertTrue(mine.size == 2 && mine.none { it.dual })
    }

    @Test
    fun dualLessonProgresses() {
        val steps = ArrayList<Int>()
        val scene = TrainingScene(context, CastingSetup(null, InputMode.TOUCH), 0xFF7FF3FF.toInt(), onResult = { _, _, _ -> }, onLessonStep = { steps.add(it) })
        scene.dualLesson = true
        repeat(20) { scene.update(1f / 60f, w, h); scene.draw(canvas, w, h) }
        stroke(scene, Spell.FIREBALL, w * 0.28f, h * 0.55f, 240f)
        repeat(20) { scene.update(1f / 60f, w, h) }
        stroke(scene, Spell.ICE, w * 0.72f, h * 0.55f, 240f)
        repeat(20) { scene.update(1f / 60f, w, h) }
        twoFingerStrokes(scene, Spell.FIREBALL, Spell.ICE, 240f)
        repeat(30) { scene.update(1f / 60f, w, h); scene.draw(canvas, w, h) }
        println("lesson steps: $steps")
        assertTrue(steps.containsAll(listOf(0, 1, 2)))
        assertTrue(scene.lessonStep == 3)
    }

    @Test
    fun trainingAndMenuScenesRender() {
        val results = ArrayList<Triple<Spell, Spell?, Int>>()
        val scene = TrainingScene(context, CastingSetup(null, InputMode.TOUCH), 0xFF7FF3FF.toInt(), onResult = { t, g, a -> results.add(Triple(t, g, a)) })
        for (s in Spell.entries) {
            scene.target = s
            repeat(30) { scene.update(1f / 60f, w, h); scene.draw(canvas, w, h) }
            stroke(scene, s, w / 2f, h * 0.6f, 300f)
            repeat(60) { scene.update(1f / 60f, w, h); scene.draw(canvas, w, h) }
        }
        println("training results: $results")
        assertTrue(results.all { it.first == it.second })
        val menu = MenuScene(context)
        repeat(300) { menu.update(1f / 60f, w, h); menu.draw(canvas, w, h) }
    }
}
