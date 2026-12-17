package com.spellcast.duel.update

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.spellcast.duel.ui.SpellcastTheme
import com.spellcast.duel.ui.UpdateDialog
import com.spellcast.duel.ui.UpdateSettingsPanel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The update dialog in each step, saved to app/build/snapshots for review. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class UpdateDialogShotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf<UpdateState>(UpdateState.Idle)

    private fun shot(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val small = android.graphics.Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        val dir = File("build/snapshots").apply { mkdirs() }
        java.io.FileOutputStream(File(dir, "update_$name.png")).use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun dialogSteps() {
        val updater = Updater(rule.activity, autoCheck = false, installedCode = 21)
        val info = ReleaseInfo(
            versionCode = 22, versionName = "1.0.22",
            notes = "Add a self-updater\n\n• Checks the latest GitHub release on start\n• Downloads and installs the new APK",
            apkUrl = "https://example.invalid/Spellcast.apk", apkSize = 41_491_159,
        )
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SpellcastTheme {
                    Box(Modifier.fillMaxSize()) {
                        val s = state
                        if (s.showsDialog) UpdateDialog(s, updater) else UpdateSettingsPanel(s, updater)
                    }
                }
            }
        }
        state = UpdateState.Available(info)
        rule.onNodeWithText("✨ גרסה חדשה זמינה! ✨").assertIsDisplayed()
        rule.onNodeWithText("גרסה ⁦1.0.22⁩ · בנייה 22").assertIsDisplayed()
        rule.onNodeWithTag("updateNow").assertIsDisplayed()
        rule.onNodeWithTag("updateLater").assertIsDisplayed()
        shot("available")

        state = UpdateState.Downloading(info, 16_600_000, 41_491_159)
        rule.onNodeWithTag("updateProgress", useUnmergedTree = true).assertExists()
        shot("downloading")

        state = UpdateState.NeedsPermission(info, File("x.apk"))
        rule.onNodeWithTag("updateSettings").assertIsDisplayed()
        shot("permission")

        state = UpdateState.ReadyToInstall(info, File("x.apk"))
        rule.onNodeWithTag("updateInstall").assertIsDisplayed()
        shot("ready")

        state = UpdateState.Offline
        rule.onNodeWithTag("checkUpdates").assertIsDisplayed()
        rule.onNodeWithText("אין חיבור לאינטרנט – נסה שוב מאוחר יותר.").assertIsDisplayed()
        shot("settings_offline")

        // "אחר כך" closes the dialog.
        state = UpdateState.Available(info)
        rule.onNodeWithTag("updateLater").performClick()
        rule.waitForIdle()
        assertEquals(UpdateState.Idle, updater.state.value)
    }
}
