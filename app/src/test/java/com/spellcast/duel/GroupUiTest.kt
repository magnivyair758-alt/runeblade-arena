package com.spellcast.duel

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import com.spellcast.duel.game.DuelEngine
import com.spellcast.duel.game.GameRandom
import com.spellcast.duel.game.GroupBridge
import com.spellcast.duel.game.GroupClient
import com.spellcast.duel.game.Wizard
import com.spellcast.duel.net.GroupMember
import com.spellcast.duel.net.GroupMode
import com.spellcast.duel.net.GroupSession
import com.spellcast.duel.ui.FinalBlowFrame
import com.spellcast.duel.ui.GroupResults
import com.spellcast.duel.ui.SpectatorView
import com.spellcast.duel.ui.SpellcastTheme
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

/** The spectator view, the slow-motion final blow and the results of a simulated group battle. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class GroupUiTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @After fun unseed() { GameRandom.source = Random.Default }

    private fun shot(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val small = android.graphics.Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        val dir = java.io.File("build/snapshots").apply { mkdirs() }
        java.io.FileOutputStream(java.io.File(dir, "group_$name.png")).use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A practice room: this phone's player (with its engine) and three bots. */
    private fun battle(mode: GroupMode): Pair<GroupSession, DuelEngine> {
        GameRandom.source = Random(11)
        val s = GroupSession.host(GroupMember(0, "מרלין", 1, 2, 20, 4, 3, 2, "0:33FF66|-:0"), code = "")
        s.hostAction { setMode(mode); addBot(); addBot(); addBot() }
        val bridge = GroupBridge(s.client)
        val e = DuelEngine(Wizard("מרלין", 0, 0, 20), Wizard("?", 0, 0, 1), bridge)
        bridge.attach(e)
        s.client.bridge = bridge
        s.hostAction { start() }
        return s to e
    }

    private fun advance(s: GroupSession, e: DuelEngine, seconds: Float, until: () -> Boolean = { false }) {
        var t = 0f
        while (t < seconds && !until()) {
            e.update(1f / 30f)
            s.tick(1f / 30f)
            t += 1f / 30f
        }
    }

    private var screen by mutableStateOf<(@androidx.compose.runtime.Composable () -> Unit)?>(null)

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        screen = content
        rule.waitForIdle()
    }

    @Test
    fun spectatorReplayAndResults() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SpellcastTheme { Box(Modifier.fillMaxSize()) { screen?.invoke() } }
            }
        }
        // Free for all, mid-battle: wizards, spells in flight and the live feed.
        val (s, e) = battle(GroupMode.FFA)
        advance(s, e, 12f)
        advance(s, e, 3f) { s.client.flights.isNotEmpty() }
        show { SpectatorView(s, Modifier.fillMaxSize()) }
        rule.onNodeWithTag("liveFeed").assertExists()
        assertTrue(s.client.feed.isNotEmpty())
        shot("spectator_ffa")

        // To the end: the final blow in slow motion, then the results.
        advance(s, e, 600f) { s.client.phase == GroupClient.Phase.OVER }
        val over = s.client.over
        assertNotNull(over)
        val blow = over!!.blow!!
        show { FinalBlowFrame(s.client, blow, 2.4f, Modifier.fillMaxSize()) }
        assertTrue(rule.onAllNodesWithText("המכה המכרעת!").fetchSemanticsNodes().isNotEmpty())
        shot("replay_flight")
        show { FinalBlowFrame(s.client, blow, 4.1f, Modifier.fillMaxSize()) }
        assertTrue(rule.onAllNodesWithText(s.client.name(blow.victim) + " הודח!", substring = true).fetchSemanticsNodes().isNotEmpty())
        shot("replay_impact")
        show { GroupResults(s.client, over, s, onReplay = {}, onExit = {}) }
        for (r in over.rows) rule.onNodeWithTag("resultRow_${r.id}").assertExists()
        assertTrue(rule.onAllNodesWithText("⭐ MVP").fetchSemanticsNodes().isNotEmpty())
        shot("results_ffa")

        // Two against two.
        val (t, te) = battle(GroupMode.TEAMS)
        advance(t, te, 10f)
        advance(t, te, 3f) { t.client.flights.size >= 2 }
        show { SpectatorView(t, Modifier.fillMaxSize()) }
        shot("spectator_teams")
        advance(t, te, 600f) { t.client.phase == GroupClient.Phase.OVER }
        show { GroupResults(t.client, t.client.over!!, t, onReplay = {}, onExit = {}) }
        assertTrue(rule.onAllNodesWithText("ניצח!", substring = true).fetchSemanticsNodes().isNotEmpty())
        shot("results_teams")
    }
}
