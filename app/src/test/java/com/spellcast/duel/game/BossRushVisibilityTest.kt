package com.spellcast.duel.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.data.InputMode
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

/**
 * The whole Boss Rush and Mega Rush, the way the rush screen builds each fight (a fresh engine,
 * brain and scene, the player's HP carried over). A scripted player keeps casting at the real
 * boss. Every boss must be visible and hittable at the start, never hidden for long, and must go
 * down in reasonable time.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-mdpi")
class BossRushVisibilityTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val only = System.getProperty("rush.only")?.split(",")?.filter { it.isNotBlank() }
    private val snap = only != null
    private val bmp by lazy { android.graphics.Bitmap.createBitmap(W, H, android.graphics.Bitmap.Config.ARGB_8888) }
    private val with = IntArray(W * H)
    private val without = IntArray(W * H)

    private fun render(scene: DuelScene, into: IntArray) {
        val c = android.graphics.Canvas(bmp)
        c.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
        scene.draw(c, W, H)
        bmp.getPixels(into, 0, W, 0, 0, W, H)
    }

    /** Pixels that change when the opponent is drawn: how much of the boss really shows. */
    private fun shownPixels(scene: DuelScene): Int {
        render(scene, with)
        scene.probeHideFoe = true
        try { render(scene, without) } finally { scene.probeHideFoe = false }
        var n = 0
        for (i in with.indices) {
            val a = with[i]; val b = without[i]
            val d = kotlin.math.abs((a shr 16 and 255) - (b shr 16 and 255)) + kotlin.math.abs((a shr 8 and 255) - (b shr 8 and 255)) + kotlin.math.abs((a and 255) - (b and 255))
            if (d > 60) n++
        }
        return n
    }

    private fun shot(scene: DuelScene, name: String) {
        render(scene, with)
        val dir = java.io.File("build/snapshots/rush").apply { mkdirs() }
        java.io.FileOutputStream(java.io.File(dir, "$name.png")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @After fun reset() { GameRandom.source = Random.Default }

    private class Report(val boss: Boss, val startVisible: Float, val maxHidden: Float, val seconds: Float, val won: Boolean, val missRate: Float, val startPixels: Int, val minPixels: Int, val maxPixelHidden: Float, val maxOut: Float, val reveals: Int, val phases: Int, val phaseFail: String?)

    private fun fight(boss: Boss, carried: Float, seed: Int): Report {
        GameRandom.source = Random(seed)
        val engine = DuelEngine(Wizard("A", 0, 0, 60), Wizard(boss.hebrewName, boss.robe, boss.glow, 10))
        engine.me.hp = carried; engine.me.ghostHp = carried
        val brain = BossBrain(engine, boss, BossDifficulty.RUSH)
        val scene = DuelScene(context, engine, brain, CastingSetup(null, InputMode.TOUCH), 60, false, {})
        val w = W; val h = H
        var t = 0f
        var hidden = 0f
        var maxHidden = 0f
        var startVisible = -1f
        var casts = 0
        var misses = 0
        scene.onEventProbe = { e -> if (e is GameEvent.Impact && e.target == Side.FOE && e.outcome == Outcome.MISS) misses++ }
        var next = 0f
        var probe = 0.5f
        var startPixels = -1
        var minPixels = Int.MAX_VALUE
        var pixelHidden = 0f
        var maxPixelHidden = 0f
        var out = 0f
        var maxOut = 0f
        var phase = brain.mech?.phase ?: 1
        var phases = 0
        var phaseAt = -1f
        var phaseFail: String? = null
        val spells = listOf(Spell.FIREBALL, Spell.LIGHTNING, Spell.ICE, Spell.FIREBALL, Spell.SHADOW_BOLT)
        while (t < 300f && engine.phase.value != Phase.OVER) {
            engine.me.hp = engine.me.maxHp; engine.me.mana = engine.me.maxMana
            scene.update(1f / 30f, w, h)
            t += 1f / 30f
            if (engine.phase.value != Phase.FIGHT) continue
            val vis = scene.bossVisibility()
            if (snap && (t in 2f..2.04f || t in 6f..6.04f || t in 20f..20.04f)) shot(scene, "${boss.name}_${t.toInt()}")
            if (startVisible < 0f && t > 0.5f) startVisible = vis
            if (vis < 0.15f) { hidden += 1f / 30f; maxHidden = maxOf(maxHidden, hidden) } else hidden = 0f
            if (brain.outOfReach) { out += 1f / 30f; maxOut = maxOf(maxOut, out) } else out = 0f
            // After every phase change the boss must soon be on screen and hittable again.
            val ph = brain.mech?.phase ?: 1
            if (ph != phase) { phase = ph; phases++; phaseAt = t; probe = 0f }
            probe -= 1f / 30f
            if (probe <= 0f) {
                probe = PROBE_EVERY
                val px = shownPixels(scene)
                if (startPixels < 0) startPixels = px
                minPixels = minOf(minPixels, px)
                if (px < SHOWN_PIXELS) { pixelHidden += PROBE_EVERY; maxPixelHidden = maxOf(maxPixelHidden, pixelHidden) } else pixelHidden = 0f
                if (phaseAt >= 0f) {
                    if (px >= SHOWN_PIXELS && !brain.outOfReach) phaseAt = -1f
                    else if (t - phaseAt > HIDE_LIMIT && phaseFail == null) phaseFail = "phase $phase: $px px, out of reach ${brain.outOfReach}"
                }
            }
            next -= 1f / 30f
            if (next <= 0f) {
                next = 0.7f
                engine.me.cooldowns.fill(0f)
                // Aim like a player who knows the boss: the open lane, a target to break, a tentacle, or the real copy.
                val mech = brain.mech
                val lane = mech?.bestLane()
                    ?: mech?.laneTargets.orEmpty().firstOrNull { it.alive }?.lane
                    ?: brain.visuals.tentacles.firstOrNull { it.alive }?.lane
                    ?: brain.realLane
                if (engine.castLocal(spells[casts % spells.size], true, lane = lane) == null) casts++
            }
        }
        return Report(boss, startVisible, maxHidden, t, engine.foe.hp <= 0f, if (casts == 0) 1f else misses.toFloat() / casts, startPixels, minPixels, maxPixelHidden, maxOut, brain.reveals, phases, phaseFail)
    }

    private fun run(list: List<Boss>) {
        val bad = ArrayList<String>()
        for ((i, b) in list.withIndex()) {
            if (only != null && b.name !in only) continue
            val r = fight(b, DuelEngine.MAX_HP * 0.6f, 100 + i)
            println("RUSH ${b.name}: start=${"%.2f".format(r.startVisible)} maxHidden=${"%.1f".format(r.maxHidden)}s time=${r.seconds.toInt()}s won=${r.won} miss=${"%.2f".format(r.missRate)} px=${r.startPixels}/${r.minPixels} pxHidden=${r.maxPixelHidden}s out=${"%.1f".format(r.maxOut)}s reveals=${r.reveals} phases=${r.phases}")
            if (r.phaseFail != null) bad += "${b.name} after a phase change: ${r.phaseFail}"
            if (r.maxOut > HIDE_LIMIT + 0.5f) bad += "${b.name} out of reach for ${r.maxOut}s"
            if (r.startPixels < SHOWN_PIXELS) bad += "${b.name} not drawn at the start (${r.startPixels} px)"
            if (r.maxPixelHidden > HIDE_LIMIT) bad += "${b.name} not drawn for ${r.maxPixelHidden}s"
            if (r.startVisible < 0.5f) bad += "${b.name} starts hidden (${r.startVisible})"
            if (r.maxHidden > HIDE_LIMIT) bad += "${b.name} hidden for ${r.maxHidden}s"
            if (!r.won) bad += "${b.name} not beaten in ${r.seconds.toInt()}s (miss ${r.missRate})"
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun bossRush() = run(Boss.campaign)

    @Test fun megaRush() = run(Boss.megas)

    /** A hiding move that never ends (a bug) is cut short by the safety rule. */
    @Test fun stuckHidingIsUndone() {
        GameRandom.source = Random(7)
        val engine = DuelEngine(Wizard("A", 0, 0, 60), Wizard("B", 0, 0, 10))
        val brain = BossBrain(engine, Boss.SHADOW_THIEF, BossDifficulty.RUSH)
        val scene = DuelScene(context, engine, brain, CastingSetup(null, InputMode.TOUCH), 60, false, {})
        var t = 0f
        while (engine.phase.value != Phase.FIGHT) { scene.update(1f / 30f, W, H); t += 1f / 30f }
        brain.beginSpecial(BossBrain.Special.VANISH, 999f)
        var hiddenFor = 0f
        repeat(30 * 12) {
            engine.me.hp = engine.me.maxHp
            scene.update(1f / 30f, W, H)
            if (brain.outOfReach) hiddenFor += 1f / 30f
        }
        assertTrue("revealed ${brain.reveals}", brain.reveals >= 1)
        assertTrue("hidden $hiddenFor s", hiddenFor <= BossBrain.MAX_OUT_OF_REACH + 1f)
        assertTrue(scene.bossVisibility() > 0.9f)
        assertTrue(engine.castLocal(Spell.FIREBALL, true, lane = 0f) == null)
    }

    /** Copies with no real boss among them (a bug) give way to the boss itself. */
    @Test fun lostRealFigureComesBack() {
        GameRandom.source = Random(8)
        val engine = DuelEngine(Wizard("A", 0, 0, 60), Wizard("B", 0, 0, 10))
        val brain = BossBrain(engine, Boss.VAMPIRE, BossDifficulty.RUSH)
        val scene = DuelScene(context, engine, brain, CastingSetup(null, InputMode.TOUCH), 60, false, {})
        while (engine.phase.value != Phase.FIGHT) scene.update(1f / 30f, W, H)
        brain.figures.clear()
        brain.figures.add(BossFigure(-1f, false)); brain.figures.add(BossFigure(1f, false))
        assertTrue(brain.outOfReach)
        repeat(30 * 10) { engine.me.hp = engine.me.maxHp; scene.update(1f / 30f, W, H) }
        assertTrue(brain.reveals >= 1)
        assertTrue(brain.figures.isEmpty() || brain.figures.any { it.real && it.alive })
    }

    /** A flying boss the player's loadout can't reach (no lightning) lands within the limit. */
    @Test fun dragonWithoutLightningLands() {
        GameRandom.source = Random(9)
        val engine = DuelEngine(Wizard("A", 0, 0, 60), Wizard("B", 0, 0, 10))
        engine.playerSpells = Spell.classic - Spell.LIGHTNING
        val brain = BossBrain(engine, Boss.DRAGON, BossDifficulty.RUSH)
        val scene = DuelScene(context, engine, brain, CastingSetup(null, InputMode.TOUCH), 60, false, {})
        while (engine.phase.value != Phase.FIGHT) scene.update(1f / 30f, W, H)
        engine.foe.hp = engine.foe.maxHp * 0.5f // phase 2: in the air
        var out = 0f; var maxOut = 0f
        repeat(30 * 40) {
            engine.me.hp = engine.me.maxHp
            scene.update(1f / 30f, W, H)
            if (brain.outOfReach) { out += 1f / 30f; maxOut = maxOf(maxOut, out) } else out = 0f
        }
        println("dragon without lightning: longest flight ${maxOut}s, reveals ${brain.reveals}")
        assertTrue("flew $maxOut s", maxOut <= BossBrain.MAX_OUT_OF_REACH + 0.5f)
    }

    companion object {
        const val HIDE_LIMIT = 8f
        const val W = 411
        const val H = 891
        const val PROBE_EVERY = 1f
        /** Changed pixels that count as "the boss shows" (a wizard is several thousand). */
        const val SHOWN_PIXELS = 600
    }
}
