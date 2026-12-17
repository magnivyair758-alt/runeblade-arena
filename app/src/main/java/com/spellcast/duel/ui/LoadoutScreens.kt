package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Loadouts
import com.spellcast.duel.recognition.SpellRecognizer
import com.spellcast.duel.data.Profile
import com.spellcast.duel.game.Spell
import kotlinx.coroutines.launch

/** Why [s] is still locked, in Hebrew. */
fun unlockText(s: Spell): String {
    val b = Spell.bossUnlock(s)
    return if (b != null) tr(R.string.loadoutscreens_unlocks_at_level_x_or_by_beating_x, s.unlockLevel, b.hebrewName) else tr(R.string.loadoutscreens_unlocks_at_level_x, s.unlockLevel)
}

// ----------------------------------------------------------------------
// "ספר הלחשים שלי": three named loadouts of seven spells
// ----------------------------------------------------------------------

@Composable
fun LoadoutScreen(profile: Profile, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(profile.activeLoadout) }
    val picked = remember { mutableStateListOf<Spell>().apply { addAll(profile.loadout(profile.activeLoadout)) } }
    var name by remember { mutableStateOf(profile.loadoutName(profile.activeLoadout)) }
    var dirty by remember { mutableStateOf(false) }
    fun load(i: Int) {
        editing = i
        picked.clear(); picked.addAll(profile.loadout(i))
        name = profile.loadoutName(i)
        dirty = false
    }
    val save: () -> Unit = {
        if (picked.size == Spell.LOADOUT_SIZE) {
            val list = picked.toList()
            val n = name
            val i = editing
            scope.launch {
                AppGraph.repo.saveLoadout(i, list, n)
                AppGraph.repo.setActiveLoadout(i)
            }
            dirty = false
            SoundEngine.play(Sfx.LEVEL_UP, 0.5f)
        }
    }
    FullScreenBox {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(tr(R.string.loadoutscreens_my_spellbook), onBack, help = "loadout", emblem = EmblemKind.SPELLBOOK, tint = SectionTint.spellbook)
            Column(Modifier.padding(horizontal = 16.dp)) {
                // Loadout tabs.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0 until Loadouts.COUNT) {
                        val sel = i == editing
                        val active = i == profile.activeLoadout
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .tabFrame(sel, Palette.violet, 12.dp)
                                .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); load(i) }
                                .padding(vertical = 10.dp).testTag("loadoutTab$i"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text((if (active) "★ " else "") + profile.loadoutName(i), color = Palette.text, fontSize = 14.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                        }
                    }
                }
                VerticalSpace(8.dp)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(14); dirty = true },
                    label = { Text(tr(R.string.loadoutscreens_loadout_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Palette.cyan, unfocusedBorderColor = Palette.panelBorder,
                        focusedTextColor = Palette.text, unfocusedTextColor = Palette.text,
                    ),
                )
                VerticalSpace(8.dp)
                // The seven slots.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (i in 0 until Spell.LOADOUT_SIZE) {
                        val s = picked.getOrNull(i)
                        Box(
                            Modifier.weight(1f).size(46.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (s != null) Color(s.color).copy(alpha = 0.18f) else Color(0x33000000))
                                .border(1.dp, if (s != null) Color(s.glow) else Palette.panelBorder, RoundedCornerShape(10.dp))
                                .clickable(enabled = s != null) { if (s != null) { picked.remove(s); dirty = true; SoundEngine.play(Sfx.CLICK, 0.4f) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (s != null) RuneIcon(s, Modifier.size(38.dp)) else Text("+", color = Palette.dim, fontSize = 18.sp)
                        }
                    }
                }
                VerticalSpace(6.dp)
                Text(
                    if (picked.size == Spell.LOADOUT_SIZE) tr(R.string.loadoutscreens_in_battle_only_these_7_spells_are_re)
                    else tr(R.string.loadoutscreens_pick_exactly_7_spells_x_picked, picked.size),
                    color = if (picked.size == Spell.LOADOUT_SIZE) Palette.dim else Palette.gold, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
                SimilarShapesWarning(picked.toList())
                VerticalSpace(6.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MagicButton(
                        if (dirty || editing != profile.activeLoadout) tr(R.string.loadoutscreens_save_and_use) else tr(R.string.loadoutscreens_active), Modifier.weight(1f),
                        color = Palette.green, height = 48.dp,
                        enabled = picked.size == Spell.LOADOUT_SIZE && (dirty || editing != profile.activeLoadout), onClick = save,
                    )
                    MagicButton(tr(R.string.loadoutscreens_default), Modifier.weight(1f), color = Palette.dim, height = 48.dp) {
                        picked.clear(); picked.addAll(Spell.classic); dirty = true
                    }
                }
            }
            VerticalSpace(8.dp)
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(Spell.entries.sortedWith(compareBy({ !profile.isUnlocked(it) }, { it.unlockLevel }))) { s ->
                    LoadoutSpellRow(s, profile.isUnlocked(s), s in picked) {
                        if (s in picked) picked.remove(s)
                        else if (picked.size < Spell.LOADOUT_SIZE) picked.add(s)
                        else return@LoadoutSpellRow
                        dirty = true
                        SoundEngine.play(Sfx.CLICK, 0.5f)
                    }
                }
                item { VerticalSpace(24.dp) }
            }
        }
    }
}

@Composable
private fun LoadoutSpellRow(s: Spell, unlocked: Boolean, picked: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .tabFrame(picked, if (unlocked) Color(s.color) else Palette.dim)
            .clickable(enabled = unlocked || picked) { onToggle() }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x66000000)), contentAlignment = Alignment.Center) {
            RuneIcon(s, Modifier.size(48.dp), color = if (unlocked) s.color else 0xFF555060.toInt())
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(s.hebrewName, style = glowStyle(if (unlocked) Color(s.color) else Palette.dim, 18).copy(textAlign = TextAlign.Start))
            Text(
                tr(R.string.loadoutscreens_x_x_shape_x, s.role.hebrewName, s.elements.joinToString("/") { it.hebrewName }, s.shapeName),
                color = Palette.text, fontSize = 12.sp,
            )
            Text(
                tr(R.string.loadoutscreens_mana_x, ltr(if (s == Spell.NOVA) "100%" else s.manaCost.toInt().toString())) +
                    (if (s.damage > 0f) tr(R.string.loadoutscreens_damage_x, ltr(s.damage.toInt().toString())) else "") +
                    tr(R.string.loadoutscreens_cooldown_x_s, ltr(s.cooldown.toString())),
                color = Palette.dim, fontSize = 12.sp,
            )
            if (!unlocked) Text("🔒 " + unlockText(s), color = Palette.gold, fontSize = 12.sp)
        }
        Text(if (picked) "✓" else if (unlocked) "+" else "", color = if (picked) Palette.green else Palette.dim, fontSize = 22.sp, fontWeight = FontWeight.Black)
    }
}

/** Quick loadout switch before a fight: the three loadouts as chips, plus a link to edit them. */
@Composable
fun LoadoutQuickSwitch(profile: Profile, onEdit: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    Panel(Modifier.fillMaxWidth(), border = Palette.violet) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr(R.string.loadoutscreens_spell_loadout), color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (onEdit != null) Text(tr(R.string.loadoutscreens_edit), color = Palette.cyan, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onEdit() }.padding(6.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0 until Loadouts.COUNT) {
                val sel = i == profile.activeLoadout
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .tabFrame(sel, Palette.violet, 10.dp)
                        .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); scope.launch { AppGraph.repo.setActiveLoadout(i) } }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(profile.loadoutName(i), color = Palette.text, fontSize = 13.sp, maxLines = 1) }
            }
        }
        VerticalSpace(6.dp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (s in profile.equipped) RuneIcon(s, Modifier.size(34.dp))
        }
        SimilarShapesWarning(profile.equipped, short = true)
    }
}

/**
 * Warns when two spells in [loadout] have shapes that sloppy drawings mix up. Unclear drawings
 * of either then fizzle (instead of casting the wrong one), so swapping one of them helps.
 */
@Composable
fun SimilarShapesWarning(loadout: List<Spell>, short: Boolean = false) {
    val pairs = SpellRecognizer.similarPairs(loadout)
    if (pairs.isEmpty()) return
    val names = pairs.joinToString(" · ") { (a, b) -> tr(R.string.loadoutscreens_x_x_and_x_x, a.hebrewName, a.shapeName, b.hebrewName, b.shapeName) }
    Text(
        if (short) tr(R.string.loadoutscreens_similar_shapes_in_the_loadout_x, names)
        else tr(R.string.loadoutscreens_similar_shapes_x_an_unclear_drawing, names),
        color = Palette.ember, fontSize = if (short) 12.sp else 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).testTag("similarWarning"), textAlign = TextAlign.Center,
    )
}

// ----------------------------------------------------------------------
// "New spell unlocked!"
// ----------------------------------------------------------------------

/** Full-screen announcement of a new spell with an animated drawing demo. */
@Composable
fun NewSpellOverlay(spell: Spell, more: Int, onTrain: () -> Unit, onDone: () -> Unit) {
    val t = rememberInfiniteTransition(label = "demo")
    val progress by t.animateFloat(0f, 1.25f, infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart), label = "p")
    val glow by t.animateFloat(0.5f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "g")
    // The backdrop swallows taps so nothing underneath is pressed by accident.
    Box(
        Modifier.fillMaxSize().background(Color(0xE605020C))
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Panel(Modifier.padding(20.dp).fillMaxWidth(), border = Color(spell.glow)) {
            Text(tr(R.string.loadoutscreens_new_spell_unlocked), style = glowStyle(Palette.gold, 26), modifier = Modifier.fillMaxWidth())
            VerticalSpace(6.dp)
            Text(spell.hebrewName, style = glowStyle(Color(spell.color), 36), modifier = Modifier.fillMaxWidth())
            Text(
                "${spell.role.hebrewName} · ${spell.elements.joinToString(" / ") { it.hebrewName }}",
                color = Palette.dim, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(170.dp).clip(RoundedCornerShape(24.dp)).background(Color(spell.color).copy(alpha = 0.08f * glow)))
                RuneIcon(spell, Modifier.size(150.dp), color = spell.glow, progress = progress.coerceAtMost(1f))
            }
            Text(tr(R.string.loadoutscreens_shape_x, spell.shapeName), color = Palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            VerticalSpace(6.dp)
            Text(spell.description, color = Palette.text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            VerticalSpace(4.dp)
            Text(tr(R.string.loadoutscreens_add_it_to_a_loadout_in_my_spellbook), color = Palette.dim, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            VerticalSpace(14.dp)
            MagicButton(tr(R.string.loadoutscreens_practice_now), color = Palette.green, height = 52.dp, onClick = onTrain)
            VerticalSpace(8.dp)
            MagicButton(if (more > 0) tr(R.string.loadoutscreens_next_x_more, more) else tr(R.string.loadoutscreens_great), color = Palette.violet, height = 48.dp, onClick = onDone)
        }
    }
}
