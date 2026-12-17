package com.spellcast.duel.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import com.spellcast.duel.game.DuelEngine
import com.spellcast.duel.game.Spell
import com.spellcast.duel.game.SurvivalDirector
import com.spellcast.duel.game.Upgrade
import com.spellcast.duel.game.UpgradeTier
import com.spellcast.duel.game.Wizard
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/** Snapshots of the results headers and the survival upgrade cards, which the flow test does not reach. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ResultsShotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        File("build/snapshots").mkdirs()
        java.io.FileOutputStream(File("build/snapshots/$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        AppGraph.init(rule.activity)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { SpellcastTheme { content() } }
        }
    }

    @Test fun resultHeaders() {
        show {
            FullScreenBox {
                Column(Modifier.fillMaxSize()) {
                    ResultHeader("ניצחון!", ResultMood.WIN, 44)
                    ResultHeader("ניצחון אגדי!", ResultMood.LEGEND)
                    ResultHeader("הפסד", ResultMood.LOSS, 44)
                    ResultHeader("הקרב הסתיים", ResultMood.NEUTRAL, 38)
                }
            }
        }
        rule.onNodeWithText("ניצחון!").assertExists()
        shot("results_headers")
    }

    @Test fun upgradeCards() {
        val engine = DuelEngine(Wizard("me", 0, 0, 60), Wizard("horde", 0, 0, 10))
        engine.playerSpells = Spell.classic
        val d = SurvivalDirector(engine, Random(3))
        val offers = listOf(
            Upgrade.entries.first { it.tier == UpgradeTier.LEGENDARY },
            Upgrade.entries.first { it.tier == UpgradeTier.RARE },
            Upgrade.entries.first { it.tier == UpgradeTier.COMMON },
        )
        show { FullScreenBox { UpgradeChoice(d, offers) } }
        rule.onNodeWithText(offers[0].hebrewName).assertExists()
        shot("survival_upgrades")
    }
}
