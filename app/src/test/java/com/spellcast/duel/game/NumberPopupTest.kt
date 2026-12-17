package com.spellcast.duel.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.data.InputMode

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Heal and damage numbers: never "+0" or "-0", small ticks merged, nothing at full health. */
@RunWith(RobolectricTestRunner::class)
class NumberPopupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun scene(): Triple<DuelEngine, DuelScene, MutableList<String>> {
        val engine = DuelEngine(Wizard("A", 0, 0, 10), Wizard("B", 0, 0, 10))
        val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 10, false, {})
        while (engine.phase.value != Phase.FIGHT) scene.update(0.1f, 1080, 1920)
        val texts = ArrayList<String>()
        scene.fx.onText = { texts += it }
        return Triple(engine, scene, texts)
    }

    private val zero = Regex("^[+-]0$")
    private fun numbers(t: List<String>) = t.filter { Regex("^[+-]\\d+$").matches(it) }

    @Test
    fun aBossTrickleHealShowsMergedNumbersAndNeverZero() {
        val (engine, scene, texts) = scene()
        engine.foe.hp = 50f
        // A boss healing 3 HP a second, a little every frame, for 3 seconds.
        repeat(180) { engine.healFoe(3f / 60f); scene.update(1f / 60f, 1080, 1920) }
        repeat(60) { scene.update(1f / 60f, 1080, 1920) }
        val heals = numbers(texts).filter { it.startsWith("+") }
        assertTrue(texts.toString(), heals.none { zero.matches(it) })
        assertTrue("merged: $heals", heals.size in 3..8)
        assertEquals(9, heals.sumOf { it.drop(1).toInt() }, 2)
    }

    private fun assertEquals(expected: Int, actual: Int, slack: Int) = assertTrue("$actual vs $expected", kotlin.math.abs(actual - expected) <= slack)

    @Test
    fun healsAtFullHealthAndTinyHitsShowNothing() {
        val (engine, scene, texts) = scene()
        engine.foe.hp = engine.foe.maxHp
        repeat(30) { engine.healFoe(10f); scene.update(1f / 60f, 1080, 1920) }
        engine.me.hp = engine.me.maxHp
        engine.healPlayer(25f)
        repeat(120) { scene.update(1f / 60f, 1080, 1920) }
        assertTrue(texts.toString(), numbers(texts).isEmpty())
        // A big heal shows its real amount: 10 missing HP healed by 40 shows "+10".
        engine.foe.hp = engine.foe.maxHp - 10f
        engine.healFoe(40f)
        repeat(5) { scene.update(1f / 60f, 1080, 1920) }
        assertTrue(texts.toString(), "+10" in texts)
        assertTrue(numbers(texts).none { zero.matches(it) })
    }
}
