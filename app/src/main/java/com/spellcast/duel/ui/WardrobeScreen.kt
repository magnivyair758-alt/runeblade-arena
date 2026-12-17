package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.alpha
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
import com.spellcast.duel.game.Gear
import com.spellcast.duel.game.GearSlot
import com.spellcast.duel.game.GearUnlock
import kotlinx.coroutines.launch

/** One wardrobe item, whatever its slot, and whether this player has it. */
private class GearEntry(val item: com.spellcast.duel.game.GearItem, val unlocked: Boolean) {
    val slot get() = item.slot
    val id get() = item.id
    val key get() = item.key
    val name get() = item.hebrewName
    val unlock: GearUnlock get() = item.unlock
    fun on(g: Gear): Gear = g.with(item)
}

private fun items(profile: Profile, slot: GearSlot): List<GearEntry> =
    Gear.all.filter { it.slot == slot }.map { GearEntry(it, profile.gearUnlocked(it)) }

private fun worn(g: Gear, slot: GearSlot) = when (slot) {
    GearSlot.HAT -> g.hat.id
    GearSlot.ROBE -> g.robe.id
    GearSlot.STAFF -> g.staff.id
}

/**
 * "ארון הבגדים": hats, robes and staffs. Tapping an item puts it on; a locked item is tried
 * on in the preview and shows what unlocks it.
 */
@Composable
fun WardrobeScreen(profile: Profile, onColors: (() -> Unit)? = null, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(GearSlot.HAT) }
    var trying by remember { mutableStateOf<GearEntry?>(null) }
    // Items that are new on this visit keep their badge until the screen closes.
    val fresh = remember { profile.newGear.toSet() }
    LaunchedEffect(Unit) { if (fresh.isNotEmpty()) AppGraph.repo.markGearSeen(profile.newGearKeys) }
    val gear = profile.gear
    val preview = trying?.on(gear) ?: gear
    FullScreenBox {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(tr(R.string.menuscreens_wardrobe), onBack, help = "wardrobe", emblem = EmblemKind.WARDROBE, tint = SectionTint.wardrobe)
            if (onColors != null) {
                MagicButton(
                    tr(R.string.wardrobescreen_spell_colors), color = Palette.cyan, height = 52.dp,
                    sub = if (profile.spellLooks.looks.isEmpty()) tr(R.string.wardrobescreen_your_own_color_for_every_spell) else tr(R.string.wardrobescreen_spells_in_your_own_color) + ltr("${profile.spellLooks.looks.size}"),
                    modifier = Modifier.padding(horizontal = 16.dp).testTag("colorsButton"),
                    onClick = onColors,
                )
                VerticalSpace(6.dp)
            }
            // The preview.
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(220.dp).clip(RoundedCornerShape(110.dp))
                        .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(profile.glowColor).copy(alpha = 0.25f), Color(0x00000000)))),
                )
                WizardPortrait(profile.robeColor, profile.glowColor, Modifier.size(240.dp).testTag("wardrobePreview"), preview)
            }
            val t = trying
            if (t != null && !t.unlocked) {
                Text("🔒 ${t.name}", style = glowStyle(Palette.gold, 20), modifier = Modifier.fillMaxWidth())
                Text(rarityLabel(t.item.rarity), color = Color(t.item.rarity.color), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Text(t.unlock.emoji + " " + t.unlock.hebrew, color = Palette.text, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            } else {
                Text("${gear.hat.hebrewName} · ${gear.robe.hebrewName} · ${gear.staff.hebrewName}", color = Palette.dim, fontSize = 14.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                Text(tr(R.string.wardrobescreen_this_is_how_opponents_will_see_you_i), color = Palette.dim.copy(alpha = 0.7f), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            VerticalSpace(10.dp)
            // Tabs.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in GearSlot.entries) {
                    val sel = s == tab
                    val list = items(profile, s)
                    val newHere = list.any { it.key in fresh }
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .tabFrame(sel, Palette.violet, 14.dp)
                            .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); tab = s; trying = null }
                            .padding(vertical = 8.dp)
                            .testTag("tab_${s.name}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${s.emoji} ${s.hebrewName}" + (if (newHere) " •" else ""), color = if (sel) Palette.text else Palette.dim, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(ltr("${list.count { it.unlocked }}/${list.size}"), color = Palette.dim, fontSize = 12.sp)
                        }
                    }
                }
            }
            VerticalSpace(12.dp)
            // The items, three in a row.
            val list = items(profile, tab)
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in list.chunked(3)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (it in row) {
                            GearCard(profile, it, gear, selected = worn(gear, tab) == it.id, isNew = it.key in fresh, Modifier.weight(1f)) {
                                if (it.unlocked) {
                                    SoundEngine.play(Sfx.CLICK, 0.6f)
                                    trying = null
                                    scope.launch { AppGraph.repo.setGear(it.slot, it.id) }
                                } else {
                                    SoundEngine.play(Sfx.FIZZLE, 0.4f)
                                    trying = it
                                }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            VerticalSpace(24.dp)
        }
    }
}

@Composable
private fun GearCard(profile: Profile, item: GearEntry, gear: Gear, selected: Boolean, isNew: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val border = when {
        selected -> Palette.gold
        item.unlocked -> Color(item.item.rarity.color).copy(alpha = 0.8f)
        else -> Palette.dim.copy(alpha = 0.5f)
    }
    Column(
        modifier.clip(RoundedCornerShape(16.dp))
            .tabFrame(selected, border, 16.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
            .padding(6.dp)
            .testTag("gear_${item.key}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            WizardPortrait(profile.robeColor, profile.glowColor, Modifier.size(92.dp).alpha(if (item.unlocked) 1f else 0.45f), item.on(gear))
            if (!item.unlocked) Text("🔒", fontSize = 18.sp, modifier = Modifier.align(Alignment.BottomEnd))
            if (isNew) {
                Text(
                    tr(R.string.wardrobescreen_new), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(8.dp)).background(Palette.red).padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        Text(item.name, color = if (item.unlocked) Palette.text else Palette.dim, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
        Text(rarityLabel(item.item.rarity), color = Color(item.item.rarity.color), fontSize = 10.sp, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(
            when {
                selected -> tr(R.string.wardrobescreen_worn)
                item.unlocked -> tr(R.string.wardrobescreen_wear)
                else -> item.unlock.hebrew
            },
            color = when { selected -> Palette.gold; item.unlocked -> Palette.cyan; else -> Palette.dim },
            fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 13.sp, maxLines = 2,
        )
    }
}
