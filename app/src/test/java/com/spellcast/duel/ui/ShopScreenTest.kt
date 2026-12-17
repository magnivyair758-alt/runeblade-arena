package com.spellcast.duel.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import com.spellcast.duel.game.Gear
import com.spellcast.duel.game.GearUnlock
import com.spellcast.duel.game.Hat
import androidx.compose.ui.unit.LayoutDirection
import com.spellcast.duel.data.Profile
import com.spellcast.duel.data.Progression
import com.spellcast.duel.game.Spell
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** "חנות הקסם": buying from the screen, the daily reset, and a snapshot for review. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ShopScreenTest {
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
    fun buyAndResetFromTheShop() {
        AppGraph.init(rule.activity)
        val repo = AppGraph.repo
        runBlocking {
            repo.clearForTest()
            repo.writeRaw("xp", Progression.totalXpForLevel(30))
            repo.writeRaw("magic_points", 1200)
            repo.writeRaw("spell_upgrades", "${Spell.SHIELD.id}:5,${Spell.ICE.id}:2")
        }
        rule.setContent {
            val p by repo.profile.collectAsState(initial = Profile(created = true))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SpellcastTheme { ShopScreen(p) {} }
            }
        }
        rule.onNodeWithTag("magicPoints").assertIsDisplayed()
        rule.onNodeWithText("✨ ⁦1,200⁩ נקודות קסם").assertIsDisplayed()
        rule.onNodeWithText("כדור אש").performClick() // open the next levels
        rule.onNodeWithTag("level_FIREBALL", useUnmergedTree = true).assertTextEquals("רמה ⁦0⁩")
        rule.onNodeWithTag("next_FIREBALL").assertExists()
        shot("shop")

        rule.onNodeWithTag("buy_FIREBALL").performScrollTo().performClick()
        rule.waitUntil(5000) { runBlocking { repo.profile.first().upgradeLevel(Spell.FIREBALL) == 1 } }
        rule.onNodeWithText("✨ ⁦1,100⁩ נקודות קסם").assertExists()
        rule.onNodeWithTag("level_FIREBALL", useUnmergedTree = true).assertTextEquals("רמה ⁦1⁩")

        // Reset: Shield 5 (910), Ice 2 (230) and Fireball 1 (100) come back.
        rule.onNodeWithTag("resetUpgrades").performScrollTo().performClick()
        rule.waitUntil(5000) { runBlocking { repo.profile.first().upgradeLevels.isEmpty() } }
        assertEquals(1100 + 910 + 230 + 100, runBlocking { repo.profile.first().magicPoints })
        shot("shop_after_reset")
    }

    @Test
    fun wardrobeTabTryOnBuyAndHowToGet() {
        AppGraph.init(rule.activity)
        val repo = AppGraph.repo
        runBlocking {
            repo.clearForTest()
            repo.writeRaw("xp", Progression.totalXpForLevel(12))
            repo.writeRaw("magic_points", 2000)
        }
        rule.setContent {
            val p by repo.profile.collectAsState(initial = Profile(created = true))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SpellcastTheme { ShopScreen(p) {} }
            }
        }
        rule.onNodeWithTag("shopTab_wardrobe").performClick()
        rule.onNodeWithTag("wardrobePoints").assertIsDisplayed()
        rule.onNodeWithTag("shopPreview").assertIsDisplayed()
        rule.onNodeWithTag("dailyDeal").performScrollTo().assertIsDisplayed()
        shot("wardrobe_shop")
        // Hats that are still locked.
        rule.onNodeWithTag("wardrobeShop").performScrollToNode(hasTestTag("fType_1"))
        rule.onNodeWithTag("fType_1").performClick()
        rule.onNodeWithTag("fOwned_2").performClick()
        // Try on the plumed beret, then buy it (at the deal's price if it's on sale today).
        val beret = Hat.PLUMED_BERET
        val price = Gear.dailyDeals(today()).firstOrNull { it.first == beret }?.second ?: (beret.unlock as GearUnlock.Shop).price
        rule.onNodeWithTag("wardrobeShop").performScrollToNode(hasTestTag("shopGear_${beret.key}"))
        rule.onNodeWithTag("shopGear_${beret.key}").performClick()
        rule.onNodeWithTag("wardrobeShop").performScrollToNode(hasTestTag("tryingName"))
        rule.onNodeWithTag("tryingName").assertExists()
        shot("wardrobe_trying")
        rule.onNodeWithTag("buyTried").performClick()
        rule.waitUntil(5000) { runBlocking { repo.profile.first().gear.hat == beret } }
        assertEquals(2000 - price, runBlocking { repo.profile.first().magicPoints })
        // A legendary item earned only by a hard goal shows how to get it, and no buy button.
        rule.onNodeWithTag("wardrobeShop").performScrollToNode(hasTestTag("fRarity_4"))
        rule.onNodeWithTag("fRarity_4").performClick()
        rule.onNodeWithTag("wardrobeShop").performScrollToNode(hasTestTag("shopGear_${Hat.ARCHMAGE.key}"))
        rule.onNodeWithTag("shopGear_${Hat.ARCHMAGE.key}").performClick()
        rule.onNodeWithTag("wardrobeShop").performScrollToNode(hasTestTag("howToGet"))
        rule.onNodeWithTag("howToGet").assertExists()
        rule.onNodeWithTag("buyTried").assertDoesNotExist()
        shot("wardrobe_legendary")
    }

    @Test
    fun coinExclusivesBuyWithGoldCoins() {
        AppGraph.init(rule.activity)
        val repo = AppGraph.repo
        val crown = Hat.SUN_CROWN
        val price = (crown.unlock as GearUnlock.Coins).price
        runBlocking {
            repo.clearForTest()
            repo.writeRaw("xp", Progression.totalXpForLevel(12))
            repo.writeRaw("gold_coins", price + 300)
        }
        rule.setContent {
            val p by repo.profile.collectAsState(initial = Profile(created = true))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SpellcastTheme { ShopScreen(p) {} }
            }
        }
        rule.onNodeWithTag("shopTab_wardrobe").performClick()
        rule.onNodeWithTag("wardrobeCoins").assertIsDisplayed()
        rule.onNodeWithTag("wardrobeShop").performScrollToNode(hasTestTag("coinShop"))
        rule.onNodeWithTag("coinShop").assertIsDisplayed()
        shot("wardrobe_coin_shop")
        rule.onNodeWithTag("coin_${crown.key}").performScrollTo().performClick()
        rule.onNodeWithTag("wardrobeShop").performScrollToNode(hasTestTag("buyTriedCoins"))
        rule.onNodeWithTag("buyTriedCoins").assertExists()
        rule.onNodeWithTag("buyTried").assertDoesNotExist()
        shot("wardrobe_coin_trying")
        rule.onNodeWithTag("buyTriedCoins").performClick()
        rule.waitUntil(5000) { runBlocking { repo.profile.first().gear.hat == crown } }
        assertEquals(300, runBlocking { repo.profile.first().goldCoins })
    }
}
