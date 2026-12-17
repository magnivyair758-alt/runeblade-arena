package com.spellcast.duel

import android.Manifest
import android.app.Application
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onFirst
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** Clicks through every screen of the real app to catch runtime crashes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class UiFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun waitText(text: String, timeoutMs: Long = 10_000) {
        println("STEP wait '$text' t=${System.currentTimeMillis() % 100000}")
        try {
            rule.waitUntil(timeoutMs) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: Throwable) {
            // Show what is on screen instead.
            val texts = rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().flatMap { root ->
                fun walk(n: androidx.compose.ui.semantics.SemanticsNode): List<String> =
                    ((n.config.firstOrNull { e -> e.key == androidx.compose.ui.semantics.SemanticsProperties.Text }?.value as? List<*>)?.map { x -> x.toString() } ?: emptyList()) + n.children.flatMap { walk(it) }
                walk(root)
            }
            println("STEP missing '$text'; on screen: $texts")
            throw e
        }
    }

    private var newSpellShot = false

    /** Spells unlocked by level or boss wins are introduced on the menu; dismiss them one by one. */
    private fun dismissNewSpells() {
        var guard = 0
        while (rule.onAllNodesWithText("✨ לחש חדש נפתח! ✨").fetchSemanticsNodes().isNotEmpty() && guard++ < 25) {
            if (!newSpellShot) { runFrames(1); shot("new_spell"); newSpellShot = true }
            // The exact button text ("הבא (עוד 6)", ..., "מעולה!") changes with every spell.
            val names = (1..25).map { "הבא (עוד $it)" } + "מעולה!"
            val label = names.firstOrNull { rule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() } ?: break
            println("STEP dismiss '$label'")
            rule.onAllNodesWithText(label)[0].performClick()
            rule.waitUntil(5_000) { rule.onAllNodesWithText(label).fetchSemanticsNodes().isEmpty() }
            runFrames(1)
        }
    }

    private fun hasTag(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** Waits for the main screen. */
    private fun waitMenu() {
        dismissNewSpells()
        rule.waitUntil(15_000) { hasTag("hub_PLAY") }
    }

    /** Goes back until the main screen shows. */
    private fun toMenu() {
        var guard = 0
        while (!hasTag("hub_PLAY") && guard++ < 6) back()
        waitMenu()
    }

    /** Opens one of the main screen's hubs. */
    private fun hub(name: String) {
        waitMenu()
        println("STEP hub '$name'")
        runCatching { rule.onNodeWithTag("hub_$name").performScrollTo() }
        rule.onNodeWithTag("hub_$name").performClick()
        rule.waitForIdle()
    }

    private fun click(text: String) {
        if (text != "תרגל עכשיו") dismissNewSpells()
        waitText(text)
        println("STEP click '$text'")
        // Long screens scroll: bring the node into view first (no-op outside a scroller).
        runCatching { rule.onAllNodesWithText(text)[0].performScrollTo() }
        rule.onAllNodesWithText(text)[0].performClick()
        rule.waitForIdle()
    }

    private fun tagClick(tag: String) {
        rule.waitUntil(10_000) { hasTag(tag) }
        println("STEP tag '$tag'")
        runCatching { rule.onNodeWithTag(tag).performScrollTo() }
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
    }

    private fun runFrames(seconds: Long) {
        repeat((seconds * 10).toInt()) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            rule.mainClock.advanceTimeBy(100)
        }
    }

    private fun shot(name: String) {
        try {
            rule.waitForIdle()
            val view = rule.activity.window.decorView
            val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bmp))
            val small = android.graphics.Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
            val dir = java.io.File("build/snapshots").apply { mkdirs() }
            java.io.FileOutputStream(java.io.File(dir, "ui_$name.png")).use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        } catch (t: Throwable) {
            println("shot failed: $t")
        }
    }

    private fun back() {
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    @Test
    fun clickThroughAllScreens() {
        // Splash -> first-time profile.
        waitText("צא להרפתקה!", 15_000)
        shot("profile_first")
        rule.onNode(hasText("שם הקוסם")).performTextReplacement("מרלין")
        click("צא להרפתקה!")

        // Menu.
        waitMenu()
        runFrames(1)
        shot("menu")
        hub("PLAY")
        waitText("אימון")
        runFrames(1)
        shot("hub_play")

        // Training: the camera explanation appears; choose touch.
        click("אימון")
        if (rule.onAllNodesWithText("שחק עם מגע").fetchSemanticsNodes().isNotEmpty()) click("שחק עם מגע")
        runFrames(2)
        click("ברק")
        runFrames(1)
        shot("training")
        // "למד את הצורות שלי": drawings of the selected spell are kept as personal shapes.
        rule.onNodeWithTag("teachToggle").performClick()
        waitText("✍ מלמד: ברק")
        runFrames(1)
        shot("training_teach")
        rule.onNodeWithTag("teachToggle").performClick()
        back()
        toMenu()
        hub("SPELLBOOK")
        waitText("ספר הלחשים שלי")
        runFrames(1)
        shot("hub_spellbook")

        // My spells: three loadouts of seven.
        click("ספר הלחשים שלי")
        waitText("שם הערכה")
        click("ערכה 2")
        click("ברירת מחדל")
        shot("loadout")
        back()

        // Spellbook.
        click("לחשים ושילובים")
        waitText("כדור אש")
        shot("spellbook")
        click("ספר השילובים")
        waitText("גילית 0 מתוך 341")
        shot("combo_book")
        click("חתימה")
        rule.onNodeWithTag("bookSpell23").performScrollTo().performClick()
        waitText("כדור אש + שיגור")
        shot("combo_book_filtered")
        rule.onNodeWithTag("bookSpell23").performScrollTo().performClick()
        click("אגדיים")
        waitText("שילוב סודי")
        back()
        toMenu()

        // Settings.
        click("הגדרות")
        click("מגע")
        click("מצב דיבאג (FPS, השהיה)")
        click("בינונית")
        // Precision: easy by default, saved when changed.
        waitText("רמת דיוק")
        rule.onNodeWithTag("precision_PRECISE").performScrollTo().performClick()
        waitText("רק ציורים מדויקים עובדים – כמעט אין טעויות בזיהוי.")
        rule.onNodeWithTag("precision_EASY").performScrollTo().performClick()
        waitText("סלחני: ציור בערך נכון מספיק. מומלץ לציור באוויר.")
        shot("settings")
        back()

        // Daily challenge: today's challenge, the streak and its rewards.
        click("אתגר יומי")
        waitText("פרסי רצף")
        runFrames(1)
        shot("daily")
        back()

        // Profile with stats.
        click("מרלין")
        waitText("סטטיסטיקות")
        shot("profile")
        click("שמור")

        // AI duel: countdown, a bit of fighting, pause, exit.
        hub("PLAY")
        click("קרב נגד מחשב")
        waitText("מורבק")
        shot("ai_select")
        // Arena picker: locked arenas say when they open; pick one and come back.
        click("החלף ›")
        waitText("בחירת זירה")
        runFrames(1)
        shot("arenas")
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("נפתח ברמה 15", substring = true))
        click("🔒 נפתח ברמה 15")
        waitText("בחירת זירה")
        click("✓ הזירה שנבחרה")
        waitText("מורבק")
        click("מורבק")
        runFrames(8)
        shot("ai_duel")
        click("II")
        waitText("המשחק מושהה")
        shot("paused")
        click("המשך")
        runFrames(2)
        click("II")
        click("יציאה לתפריט")
        waitMenu()

        // Campaign: map, a locked boss, the intro, a few seconds of the fight, pause, back to the map.
        click("מסע הקוסם")
        waitText("שוליית האש")
        runFrames(1)
        shot("campaign_map")
        click("???")
        click("שוליית האש")
        waitText("הילחם!")
        runFrames(1)
        shot("boss_intro")
        click("הילחם!")
        runFrames(8)
        shot("boss_fight")
        click("II")
        shot("boss_pause")
        // "שמור ויצא": the fight waits on the map, and "המשך קרב" brings it back.
        tagClick("saveExit")
        waitText("מסע הקוסם")
        rule.waitUntil(5_000) { hasTag("savedFight") }
        runFrames(1)
        shot("campaign_saved_fight")
        tagClick("continueFight")
        rule.waitUntil(5_000) { hasTag("bossPause").not() && kotlinx.coroutines.runBlocking { com.spellcast.duel.ui.AppGraph.repo.profile.first().savedFight == null } }
        runFrames(5)
        shot("boss_fight_resumed")
        // Saved again, then a new fight: saving it asks before replacing the kept one.
        click("II")
        tagClick("saveExit")
        waitText("מסע הקוסם")
        rule.waitUntil(5_000) { hasTag("savedFight") }
        click("שוליית האש")
        click("הילחם!")
        runFrames(5)
        click("II")
        tagClick("saveExit")
        waitText("להחליף את הקרב השמור?")
        shot("boss_save_overwrite")
        tagClick("confirmOverwrite")
        waitText("מסע הקוסם")
        // Dropping the kept fight.
        rule.waitUntil(5_000) { hasTag("discardFight") }
        tagClick("discardFight")
        tagClick("discardYes")
        rule.waitUntil(5_000) { !hasTag("savedFight") }
        // "פרוש" ends a fight without keeping it.
        click("שוליית האש")
        click("הילחם!")
        runFrames(3)
        click("II")
        tagClick("retreat")
        waitText("מסע הקוסם")
        runFrames(1)
        check(!hasTag("savedFight"))
        // Progress is saved: beat a few bosses and the map opens up.
        kotlinx.coroutines.runBlocking {
            for (b in com.spellcast.duel.game.Boss.campaign.take(5)) com.spellcast.duel.ui.AppGraph.repo.recordBossWin(b)
        }
        waitText("הדרקון הקדום")
        runFrames(1)
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("הדרקון הקדום"))
        shot("campaign_map_progress")
        click("הדרקון הקדום")
        waitText("הילחם!")
        runFrames(1)
        shot("boss_intro_dragon")
        back()
        kotlinx.coroutines.runBlocking { com.spellcast.duel.ui.AppGraph.repo.recordBossWin(com.spellcast.duel.game.Boss.DRAGON) }
        waitText("🐉 קוטל הדרקון 🐉")
        shot("campaign_done")
        back()
        waitMenu()
        waitText("🐉 קוטל הדרקון")
        shot("menu_title")

        // Survival: the lobby, a few seconds of the first wave, pause and leave.
        hub("PLAY")
        click("הישרדות")
        waitText("התחל!")
        shot("survival_lobby")
        click("התחל!")
        runFrames(8)
        shot("survival")
        click("II")
        waitText("ההישרדות מושהית")
        // Retreating counts as a fall: the run's results, then back to the lobby.
        click("נסיגה")
        waitText("נסיגה מהקרב")
        shot("survival_retreat")
        click("לטבלת השיאים")
        waitText("התחל!")
        toMenu()

        // All 54 bosses beaten: Hard Mode and the Boss Rush open on the map.
        kotlinx.coroutines.runBlocking {
            for (b in com.spellcast.duel.game.Boss.campaign) com.spellcast.duel.ui.AppGraph.repo.recordBossWin(b)
        }
        click("מסע הקוסם")
        waitText("⚔ קרב בוסים מלא")
        waitText("⚡ קרב בוסים קצר")
        runFrames(1)
        shot("campaign_complete")
        rule.onAllNodesWithText("💀 מצב קשה", substring = true)[0].performClick()
        rule.waitForIdle()
        click("שוליית האש")
        waitText("💀 הילחם במצב קשה")
        runFrames(1)
        shot("boss_intro_hard")
        back()
        click("⚔ קרב בוסים מלא")
        runFrames(8)
        shot("boss_rush")
        click("II")
        waitText("קרב הבוסים מושהה")
        click("פרישה (הריצה תאבד)")
        waitText("⚡ קרב בוסים קצר")
        click("⚡ קרב בוסים קצר")
        runFrames(8)
        shot("boss_rush_short")
        click("II")
        waitText("קרב הבוסים מושהה")
        click("פרישה (הריצה תאבד)")
        waitText("⚔ קרב בוסים מלא")
        back()
        waitMenu()

        // Beating bosses unlocked spells early (introduced on the menu); equip one.
        dismissNewSpells()
        hub("SPELLBOOK")
        click("ספר הלחשים שלי")
        waitText("שם הערכה")
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("ברק"))
        click("ברק") // take Lightning out to make room
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("רעידת אדמה"))
        click("רעידת אדמה")
        click("שמור והפעל")
        runFrames(1)
        shot("loadout_custom")
        // Two look-alike shapes (triangle and upside-down triangle) get a warning.
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("מערבולת"))
        click("מערבולת")
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("באר כבידה"))
        click("באר כבידה")
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("similarWarning").fetchSemanticsNodes().isNotEmpty() }
        shot("loadout_similar")
        back()

        // The wardrobe: every boss is beaten, so the new gear waits there.
        toMenu()
        runFrames(1)
        shot("menu_gift")
        hub("SHOP")
        runFrames(1)
        shot("hub_shop")
        click("ארון הבגדים 🎁")
        waitText("חדש!")
        runFrames(2)
        shot("wardrobe")
        click("כתר הדרקון")
        rule.onNodeWithTag("tab_ROBE").performClick()
        waitText("גלימת אש")
        click("גלימת אש")
        rule.onNodeWithTag("tab_STAFF").performClick()
        waitText("מטה הכוכב")
        click("מטה הכוכב") // locked: a 30-day streak
        waitText("30 ימים ברצף באתגר היומי", 3_000)
        runFrames(2)
        shot("wardrobe_locked")
        // Spell colors: a preset, an earned effect and a locked one.
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("🎨 צבעי הלחשים"))
        click("🎨 צבעי הלחשים")
        waitText("צבעי הלחשים")
        rule.onNodeWithTag("spellColor_FIREBALL").performClick()
        waitText("צבעים מוכנים")
        rule.onNodeWithTag("preset_כחול").performClick()
        rule.onNodeWithTag("effect_GOLDEN").performClick() // The Void is beaten: open
        rule.onNodeWithTag("effect_RAINBOW").performClick() // needs a 7-day streak
        waitText("🔒 🌈 קשת: 7 ימים ברצף באתגר היומי")
        runFrames(2)
        shot("spell_colors")
        kotlinx.coroutines.runBlocking {
            val p = com.spellcast.duel.ui.AppGraph.repo.profile.first()
            org.junit.Assert.assertEquals(com.spellcast.duel.game.ColorEffect.GOLDEN, p.spellPalette.effect(com.spellcast.duel.game.Spell.FIREBALL))
        }
        back()
        back()
        waitText("ארון הבגדים")
        toMenu()
        hub("MULTI")
        runFrames(1)
        shot("hub_multi")

        // Local duel: permission explanation first, then the lobby.
        click("דו־קרב מקומי")
        waitText("אשר הרשאות")
        shot("permissions")
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(
            Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )
        // Re-check happens on resume.
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        waitText("פתח זירה")
        shot("lobby")
        back()
        waitText("קרב קבוצתי")

        // Group battle: a practice room with bots, both modes, a few seconds of battle and targeting.
        click("קרב קבוצתי")
        waitText("פתח חדר")
        shot("group_menu")
        rule.onNodeWithTag("groupPractice").performClick()
        waitText("תרגול קבוצתי")
        waitText("צריך לפחות 3 קוסמים (אפשר להוסיף בוטים)")
        repeat(3) {
            rule.onAllNodesWithTag("addBot")[0].performScrollTo().performClick()
            rule.waitForIdle()
        }
        waitText("בוט הצל")
        rule.onNodeWithTag("mode_TEAMS").performClick()
        waitText("הצוות הכחול ⇄")
        runFrames(1)
        shot("group_room_teams")
        rule.onNodeWithTag("groupStart").performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("avatar_1").fetchSemanticsNodes().isNotEmpty() }
        runFrames(6)
        shot("group_battle")
        // Seat 2 is on our team: tap it to send heals and shields there.
        rule.onNodeWithTag("avatar_2").performClick()
        rule.waitForIdle()
        org.junit.Assert.assertEquals(2, com.spellcast.duel.ui.AppGraph.groupSession?.client?.bridge?.supportTarget)
        rule.onNodeWithTag("avatar_3").performClick()
        rule.waitForIdle()
        org.junit.Assert.assertEquals(3, com.spellcast.duel.ui.AppGraph.groupSession?.client?.bridge?.attackTarget)
        runFrames(1)
        shot("group_targets")
        back()
        waitText("לצאת מהקרב?")
        click("צא מהקרב")
        waitMenu()
        org.junit.Assert.assertNull(com.spellcast.duel.ui.AppGraph.groupSession)
    }
}
