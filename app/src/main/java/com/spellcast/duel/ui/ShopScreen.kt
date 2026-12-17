package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Profile
import com.spellcast.duel.data.ProfileRepository
import com.spellcast.duel.game.Spell
import com.spellcast.duel.game.SpellUpgrades
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun points(n: Int) = ltr(String.format(java.util.Locale.US, "%,d", n))

/**
 * "חנות הקסם": spend magic points to upgrade every unlocked spell, with no level limit. Each card
 * shows the level, the exact bonus now and what the next level adds; a free reset gives
 * everything back once a day.
 */
@Composable
fun ShopScreen(profile: Profile, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf<Spell?>(null) }
    var message by remember { mutableStateOf<Pair<String, Color>?>(null) }
    LaunchedEffect(message) { if (message != null) { delay(2500); message = null } }
    val spells = profile.unlockedSpells.sortedBy { it.unlockLevel }
    val locked = Spell.entries.size - spells.size
    var wardrobe by remember { mutableStateOf(false) }
    FullScreenBox {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(tr(R.string.menuscreens_magic_shop), onBack, help = "shop", emblem = EmblemKind.SHOP, tint = SectionTint.shop)
            // Two tabs: spell upgrades and the wardrobe.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((i, label) in listOf("💎 " + tr(R.string.shop_tab_upgrades), "🎩 " + tr(R.string.shop_tab_wardrobe)).withIndex()) {
                    val sel = wardrobe == (i == 1)
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .tabFrame(sel, Palette.violet, 14.dp)
                            .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); wardrobe = i == 1 }
                            .padding(vertical = 10.dp)
                            .testTag(if (i == 1) "shopTab_wardrobe" else "shopTab_upgrades"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = if (sel) Palette.text else Palette.dim, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            VerticalSpace(6.dp)
            if (wardrobe) {
                WardrobeShop(profile)
                return@Column
            }
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Panel(Modifier.fillMaxWidth(), border = Palette.gold) {
                        Text(
                            tr(R.string.shopscreen_x_magic_points, points(profile.magicPoints)),
                            style = glowStyle(Palette.gold, 26), modifier = Modifier.fillMaxWidth().testTag("magicPoints"),
                        )
                        VerticalSpace(4.dp)
                        Text(
                            tr(R.string.shopscreen_every_xp_you_earn_also_adds_a_magic),
                            color = Palette.dim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        )
                        Text(
                            tr(R.string.shopscreen_upgrades_have_no_limit),
                            color = Palette.dim, fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        )
                        VerticalSpace(8.dp)
                        val canReset = profile.canResetUpgrades()
                        MagicButton(
                            tr(R.string.shopscreen_reset_upgrades),
                            sub = when {
                                profile.upgradeLevels.isEmpty() -> tr(R.string.shopscreen_no_upgrades_to_reset)
                                canReset -> tr(R.string.shopscreen_all_points_come_back_free_once_a_day)
                                else -> tr(R.string.shopscreen_today_s_free_reset_was_already_used)
                            },
                            color = Palette.cyan, height = 54.dp, enabled = canReset,
                            modifier = Modifier.testTag("resetUpgrades"),
                        ) {
                            scope.launch {
                                if (AppGraph.repo.resetUpgrades()) message = tr(R.string.shopscreen_upgrades_reset_all_points_are_back) to Palette.cyan
                            }
                        }
                    }
                }
                message?.let { (text, color) ->
                    item { Text(text, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
                }
                items(spells, key = { it.id }) { s ->
                    SpellUpgradeCard(profile, s, expanded = open == s, onToggle = { open = if (open == s) null else s }) {
                        scope.launch {
                            message = when (AppGraph.repo.buyUpgrade(s)) {
                                ProfileRepository.BuyResult.BOUGHT -> {
                                    SoundEngine.play(Sfx.LEVEL_UP, 0.6f)
                                    tr(R.string.shopscreen_x_upgraded_to_level_x, s.hebrewName, profile.upgradeLevel(s) + 1) to Palette.green
                                }
                                ProfileRepository.BuyResult.NOT_ENOUGH -> tr(R.string.shopscreen_not_enough_magic_points) to Palette.red
                                ProfileRepository.BuyResult.LOCKED -> tr(R.string.shopscreen_this_spell_is_still_locked) to Palette.dim
                            }
                        }
                    }
                }
                if (locked > 0) item {
                    Text(
                        tr(R.string.shopscreen_x_more_spells_will_appear_here_when, ltr("$locked")),
                        color = Palette.dim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), textAlign = TextAlign.Center,
                    )
                }
                item { VerticalSpace(24.dp) }
            }
        }
    }
}

@Composable
private fun SpellUpgradeCard(profile: Profile, s: Spell, expanded: Boolean, onToggle: () -> Unit, onBuy: () -> Unit) {
    val level = profile.upgradeLevel(s)
    val cost = SpellUpgrades.cost(level)
    Panel(Modifier.fillMaxWidth().testTag("shop_${s.name}"), border = if (level >= 10) Palette.gold else Palette.panelBorder) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
            RuneIcon(s, Modifier.size(46.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.hebrewName, color = Color(s.color), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        tr(R.string.duelscreens_level_x, ltr("$level")), color = if (level > 0) Palette.gold else Palette.dim,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("level_${s.name}"),
                    )
                }
                // How far towards the soft cap.
                Box(Modifier.padding(vertical = 3.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(SpellUpgrades.progress(level)).height(6.dp).background(Palette.gold))
                }
                Text(SpellUpgrades.summary(s, level), color = Palette.text, fontSize = 12.sp)
            }
            Text(if (expanded) "▲" else "▼", color = Palette.dim, fontSize = 14.sp)
        }
        VerticalSpace(6.dp)
        Text(
            tr(R.string.shopscreen_next_level_x, ltr("${level + 1}")) + SpellUpgrades.nextGain(s, level),
            color = Palette.cyan, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("next_${s.name}"),
        )
        VerticalSpace(6.dp)
        MagicButton(
            tr(R.string.shopscreen_upgrade_x, points(cost)), color = Palette.green, height = 46.dp,
            enabled = profile.magicPoints >= cost, modifier = Modifier.testTag("buy_${s.name}"), onClick = onBuy,
        )
        if (expanded) {
            VerticalSpace(8.dp)
            Text(tr(R.string.shopscreen_the_next_levels), color = Palette.dim, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            for (lv in level + 1..level + 5) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .background(if (lv == level + 1) Palette.cyan.copy(alpha = 0.12f) else Color.Transparent)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(ltr("$lv."), color = Palette.dim, fontSize = 13.sp, modifier = Modifier.width(30.dp))
                    Text(SpellUpgrades.summary(s, lv, examples = false), color = Palette.text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("${points(SpellUpgrades.cost(lv - 1))} ✨", color = Palette.gold, fontSize = 12.sp)
                }
            }
            VerticalSpace(4.dp)
            Text(tr(R.string.shopscreen_soft_cap_x, SpellUpgrades.summary(s, 1000, examples = false)), color = Palette.dim, fontSize = 12.sp)
        }
    }
}
