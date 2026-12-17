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
 * The three stages of an attack (charge-up, flight, impact) for several elements, plus a block
 * and a miss, rendered to build/snapshots/attack_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class AttackStagesSnapshotTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun save(bmp: Bitmap, name: String) {
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 3, bmp.height / 3, true)
        val dir = File("build/snapshots").apply { mkdirs() }
        java.io.FileOutputStream(File(dir, "attack_$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun stages() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val only = System.getProperty("attack.only")
        for (spell in if (only == "BOSS") emptyList() else listOf(Spell.FIREBALL, Spell.ICE, Spell.LIGHTNING, Spell.SHADOW_BOLT, Spell.EARTHQUAKE, Spell.LIGHT_BEAM)) {
            if (only != null && spell.name != only) continue
            GameRandom.source = kotlin.random.Random(3)
            // Each spell is cast in a different matching set, to show the staffs' casting looks.
            val set = when (spell) {
                Spell.FIREBALL -> GearSet.FIRE
                Spell.ICE -> GearSet.ICE
                Spell.LIGHTNING -> GearSet.ARCHMAGE
                Spell.SHADOW_BOLT -> GearSet.SHADOW
                Spell.LIGHT_BEAM -> GearSet.PHOENIX
                else -> null
            }
            val gear = set?.let { Gear(it.hat, it.robe, it.staff) } ?: Gear.DEFAULT
            val engine = DuelEngine(Wizard("A", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 40, gear), Wizard("B", 0xFF9E1F3A.toInt(), 0xFFFF5C8A.toInt(), 40))
            val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 60, false, {})
            scene.graphics = GraphicsQuality.HIGH
            scene.arena = Arena.TOWER
            fun step() { engine.me.mana = 100f; engine.me.cooldowns.fill(0f); scene.update(1f / 60f, w, h) }
            fun shot(name: String) {
                canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
                scene.draw(canvas, w, h)
                save(bmp, "${spell.name.lowercase()}_$name")
            }
            repeat(260) { step() }
            engine.castLocal(spell, true)
            repeat(5) { step() }
            assertTrue("no charge-up for $spell", scene.attackFx.active > 0)
            shot("1cast")
            repeat(14) { step() }
            shot("2travel")
            val hp = engine.foe.hp
            var n = 0
            while (engine.foe.hp >= hp && n < 400) { step(); n++ }
            repeat(5) { step() }
            shot("3impact")
            repeat(30) { step() }
            shot("4after")
        }
        if (only == null) {
            // A shield takes a hit, and a miss.
            GameRandom.source = kotlin.random.Random(4)
            val engine = DuelEngine(Wizard("A", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 40), Wizard("B", 0xFF9E1F3A.toInt(), 0xFFFF5C8A.toInt(), 40))
            val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 60, false, {})
            fun step() { engine.me.mana = 100f; engine.foe.mana = 100f; engine.me.cooldowns.fill(0f); scene.update(1f / 60f, w, h) }
            repeat(260) { step() }
            engine.castLocal(Spell.FIREBALL, true)
            engine.castFoe(Spell.SHIELD)
            repeat(10) { step() }
            var n = 0
            while (engine.projectiles.isNotEmpty() && n < 400) { step(); n++ }
            repeat(4) { step() }
            canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
            scene.draw(canvas, w, h)
            save(bmp, "block")
        }
        if (only == null || only == "BOSS") {
            // A boss winding up a big attack: the warning zone on my side, half charged.
            GameRandom.source = kotlin.random.Random(6)
            val boss = Boss.LAVA_DEMON
            val engine = DuelEngine(Wizard("A", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 40), Wizard(boss.hebrewName, boss.robe, boss.glow, 40))
            val brain = BossBrain(engine, boss)
            val scene = DuelScene(context, engine, brain, CastingSetup(null, InputMode.TOUCH), 40, false, {})
            fun step() { engine.me.hp = 100f; scene.update(1f / 60f, w, h) }
            repeat(240) { step() }
            brain.beginSpecial(BossBrain.Special.ERUPTION, 3f)
            repeat(90) { step() }
            canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
            scene.draw(canvas, w, h)
            save(bmp, "boss_telegraph")
        }
    }
}
