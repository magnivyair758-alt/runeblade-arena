package com.spellcast.duel.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import com.spellcast.duel.Lang
import com.spellcast.duel.data.InputMode
import com.spellcast.duel.data.Profile
import com.spellcast.duel.game.CastingSetup
import com.spellcast.duel.game.Combo
import com.spellcast.duel.game.Difficulty
import com.spellcast.duel.game.DuelEngine
import com.spellcast.duel.game.DuelScene
import com.spellcast.duel.game.Spell
import com.spellcast.duel.game.Wizard
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The game in English: left-to-right screens and English text (snapshots for review). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class EnglishSnapshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun english() = Lang.setForTest(rule.activity, Lang.Code.EN)

    @After
    fun hebrew() = Lang.setForTest(rule.activity, Lang.Code.HE)

    private fun save(bmp: Bitmap, name: String) {
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        val dir = File("build/snapshots").apply { mkdirs() }
        java.io.FileOutputStream(File(dir, "$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        save(bmp, name)
    }

    @Test
    fun settingsInEnglish() {
        AppGraph.init(rule.activity)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (Lang.isHebrew) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                SpellcastTheme { SettingsScreen(Profile(created = true), onBack = {}) }
            }
        }
        rule.onNodeWithText("Settings").assertExists()
        rule.onNodeWithText("Casting method").assertExists()
        shot("en_settings")
    }

    @Test
    fun duelInEnglish() {
        val context = rule.activity
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val engine = DuelEngine(Wizard("Gabriel", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 60), Wizard("Aldra", Difficulty.MEDIUM.robe, Difficulty.MEDIUM.glow, 30))
        val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 60, false, {})
        fun run(frames: Int) = repeat(frames) { engine.me.mana = 160f; engine.me.maxMana = 160f; engine.me.cooldowns.fill(0f); scene.update(1f / 60f, w, h) }
        run(280)
        val c = Combo.pairs.first { !it.isClassic && !it.isSignature }
        for ((i, sp) in c.spells.withIndex()) {
            if (i > 0) run(40)
            engine.castLocal(sp, true)
        }
        run(12)
        canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
        scene.draw(canvas, w, h)
        save(bmp, "en_duel_combo")
        assertTrue(c.hebrewName, c.hebrewName.none { it in 'א'..'ת' } || Spell.FIREBALL.hebrewName.any { it in 'א'..'ת' })
    }
}
