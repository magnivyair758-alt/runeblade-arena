package com.spellcast.duel.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import com.spellcast.duel.Lang
import com.spellcast.duel.R
import com.spellcast.duel.data.Profile
import com.spellcast.duel.game.Spell
import com.spellcast.duel.tr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp

/** The guide: topics, search, "Try now", spell pages and the "?" buttons. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class GuideTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(900)
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        val dir = File("build/snapshots").apply { mkdirs() }
        java.io.FileOutputStream(File(dir, "$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        AppGraph.init(rule.activity)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (Lang.isHebrew) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                SpellcastTheme { content() }
            }
        }
    }

    @Test fun everyTopicHasTextAndAUniqueId() {
        val ids = Guide.topics.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (t in Guide.topics) {
            assertTrue(t.id, tr(t.title).isNotBlank() && tr(t.body).length > 40)
        }
        // Search finds topics by words in their text, and spells by name.
        assertTrue(Guide.search("מאנה").any { it.id == "mana" })
        assertTrue(Guide.searchSpells(Spell.FIREBALL.hebrewName).contains(Spell.FIREBALL))
        assertTrue(Guide.search("zzzzqq").isEmpty())
    }

    @Test fun listSearchAndTopic() {
        val opened = mutableListOf<Screen>()
        show { GuideScreen(Profile(created = true), null, open = { opened += it }, onBack = {}) }
        rule.onNodeWithText(tr(R.string.guide_title)).assertExists()
        shot("guide_list")
        rule.onNodeWithTag("guide_search").performTextInput("קומבו")
        rule.waitForIdle()
        rule.onNodeWithTag("guide_topic_combos").assertExists()
        shot("guide_search")
        rule.onNodeWithTag("guide_topic_combos").performClick()
        assertEquals(Screen.Guide("combos"), opened.last())
    }

    @Test fun topicPageTryNow() {
        val opened = mutableListOf<Screen>()
        show { GuideScreen(Profile(created = true), "defense", open = { opened += it }, onBack = {}) }
        rule.onNodeWithTag("guide_art").assertExists()
        shot("guide_topic_defense")
        rule.onNodeWithTag("guide_try").performClick()
        assertEquals(Screen.Training(Spell.SHIELD), opened.last())
    }

    @Test fun spellPageWithShapeDemo() {
        val opened = mutableListOf<Screen>()
        show { GuideSpellScreen(Profile(created = true), Spell.FIREBALL, open = { opened += it }, onBack = {}) }
        rule.onNodeWithTag("guide_shape").assertExists()
        shot("guide_spell_fireball")
        rule.onNodeWithTag("guide_try").performClick()
        assertEquals(Screen.Training(Spell.FIREBALL), opened.last())
    }

    @Test fun helpButtonOpensTheGuide() {
        val asked = mutableListOf<String?>()
        show {
            CompositionLocalProvider(LocalGuide provides { asked += it }) {
                ScreenHeader("Shop", onBack = {}, help = "shop")
            }
        }
        rule.onNodeWithTag("help_shop").performClick()
        assertEquals(listOf<String?>("shop"), asked)
    }

    @Test fun guideInEnglish() {
        Lang.setForTest(rule.activity, Lang.Code.EN)
        try {
            show { GuideScreen(Profile(created = true), "local", open = {}, onBack = {}) }
            rule.onNodeWithText("Try now").assertExists()
            shot("en_guide_local")
        } finally {
            Lang.setForTest(rule.activity, Lang.Code.HE)
        }
    }

    @Test fun artFramesDraw() {
        // Every illustration draws (here all of them side by side, mid-loop).
        show {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 40.dp)) {
                for (row in GuideArt.entries.chunked(4)) androidx.compose.foundation.layout.Row {
                    for (a in row) GuideIllustration(a, androidx.compose.ui.Modifier.size(100.dp, 90.dp))
                }
            }
        }
        shot("guide_arts")
    }
}
