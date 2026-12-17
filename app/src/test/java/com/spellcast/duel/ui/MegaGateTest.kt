package com.spellcast.duel.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import com.spellcast.duel.data.Profile
import com.spellcast.duel.game.Boss
import com.spellcast.duel.game.Chapter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The skull gate opens after the chapter's final and leads to the mega boss; snapshots for review. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class MegaGateTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val small = android.graphics.Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        val dir = File("build/snapshots").apply { mkdirs() }
        java.io.FileOutputStream(File(dir, "$name.png")).use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun gateOpensAfterTheFinalAndShowsTheIntro() {
        AppGraph.init(rule.activity)
        val repo = AppGraph.repo
        runBlocking {
            repo.clearForTest()
            repo.writeRaw("campaign_progress", Boss.BOSSES_PER_CHAPTER)
        }
        var picked: Boss? = null
        rule.setContent {
            val p by repo.profile.collectAsState(initial = Profile(created = true))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SpellcastTheme {
                    if (picked == null) CampaignMapScreen(p, onBack = {}) { b, _ -> picked = b }
                }
            }
        }
        rule.waitUntil(5000) { runCatching { rule.onNodeWithText("פרק 1").assertExists() }.isSuccess }
        rule.onNodeWithText("פרק 1").performClick()
        rule.onNodeWithTag("megaGate").performScrollTo()
        shot("mega_gate_open")
        rule.onNodeWithTag("megaGate").performClick()
        rule.waitForIdle()
        assertEquals(Chapter.entries.first().mega, picked)
    }

    @Test
    fun megaIntroCinematic() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SpellcastTheme { MegaIntroCinematic(Boss.MEGA_TITAN) {} }
            }
        }
        rule.mainClock.advanceTimeBy(1800)
        shot("mega_intro")
    }
}
