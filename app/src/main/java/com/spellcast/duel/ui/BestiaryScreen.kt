package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Profile
import com.spellcast.duel.game.Boss
import com.spellcast.duel.game.BossSignatures
import com.spellcast.duel.game.Chapter
import com.spellcast.duel.game.EnemyKind
import com.spellcast.duel.game.MegaSpec

/** A boss is in the bestiary once the player has reached it (it opened on the map). */
fun Profile.metBoss(b: Boss): Boolean = bossUnlocked(b) || bossDefeated(b)

/**
 * "ספר המפלצות": every boss the player has met, chapter by chapter, with its signature attacks
 * and how to beat it. Bosses not met yet are shadows.
 */
@Composable
fun BestiaryScreen(profile: Profile, start: Boss? = null, onBack: () -> Unit) {
    var chapter by remember { mutableStateOf(start?.chapter ?: Chapter.entries.lastOrNull { profile.chapterUnlocked(it) } ?: Chapter.ELEMENTS) }
    var open by remember { mutableStateOf(start) }
    var survival by remember { mutableStateOf(false) }
    var openCreature by remember { mutableStateOf<EnemyKind?>(null) }
    val chTheme = Color(chapter.theme)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(chapter.skyTop), Color(chapter.skyBottom), Palette.night)))) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(tr(R.string.bestiaryscreen_bestiary), onBack, help = "bestiary", emblem = EmblemKind.RANK, tint = SectionTint.survival)
            val met = Boss.entries.count { profile.metBoss(it) }
            if (!survival) Text(
                tr(R.string.bestiaryscreen_you_ve_met) + ltr("$met / ${Boss.entries.size}") + tr(R.string.bestiaryscreen_bosses_tap_a_boss_to_read_about_it),
                color = Palette.dim, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (c in Chapter.entries) {
                    val sel = c == chapter && !survival
                    val col = Color(c.theme)
                    Text(
                        "${c.emoji} ${c.hebrewName}",
                        color = if (sel) Palette.text else Palette.dim, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp))
                            .tabFrame(sel, col, 12.dp)
                            .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); chapter = c; open = null; survival = false }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Text(
                    tr(R.string.bestiary_survival_tab),
                    color = if (survival) Palette.text else Palette.dim, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                        .tabFrame(survival, Palette.red, 12.dp)
                        .testTag("bestiarySurvival")
                        .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); survival = true; openCreature = null }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            if (survival) {
                val kinds = EnemyKind.entries.filter { it != EnemyKind.SLIMELING }
                Text(tr(R.string.bestiary_survival_sub), color = Palette.dim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
                Text(
                    tr(R.string.bestiary_creatures_met, kinds.count { profile.metCreature(it) }, kinds.size),
                    color = Palette.cyan, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                for (k in kinds) {
                    CreatureEntry(profile, k, openCreature == k) {
                        SoundEngine.play(Sfx.CLICK, 0.5f)
                        openCreature = if (openCreature == k) null else k
                    }
                }
            } else {
                Text(chapter.subtitle, color = Palette.dim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                for (b in chapter.bosses + chapter.mega) {
                    BestiaryCard(profile, b, open == b, chTheme) {
                        SoundEngine.play(Sfx.CLICK, 0.5f)
                        open = if (open == b) null else b
                    }
                }
            }
            VerticalSpace(24.dp)
        }
    }
}

@Composable
private fun BestiaryCard(profile: Profile, b: Boss, expanded: Boolean, chTheme: Color, onTap: () -> Unit) {
    val met = profile.metBoss(b)
    val theme = Color(b.theme)
    Panel(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp).testTag("beast_${b.name}")
            .clickable(enabled = met, onClick = onTap),
        border = if (b.isMega) Palette.red else if (met) theme else Color(0x55A99BC4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(64.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(theme.copy(alpha = if (met) 0.45f else 0.08f), Color(0xF00A0614)))),
                contentAlignment = Alignment.Center,
            ) {
                BossPortrait(b, Modifier.fillMaxSize().alpha(if (met) 1f else 0.1f), zoom = 0.9f)
                if (!met) Text("❔", fontSize = 24.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    (if (b.isMega) "💀 " else if (b.isFinal) "👑 " else "") + (if (met) b.hebrewName else "???"),
                    style = glowStyle(if (met) theme else Palette.dim, 19, FontWeight.Bold).copy(textAlign = TextAlign.Start),
                )
                Text(
                    if (met) b.title else if (b.isMega) tr(R.string.bestiaryscreen_mega_boss_unlocks_after_the_chapter) else tr(R.string.bestiaryscreen_you_haven_t_met_this_boss_yet),
                    color = Palette.dim, fontSize = 13.sp,
                )
                if (profile.bossDefeated(b)) Text(starText(profile.stars(b)), color = Palette.gold, fontSize = 14.sp)
            }
        }
        if (expanded && met) {
            VerticalSpace(8.dp)
            BossPortrait(b, Modifier.fillMaxWidth().height(170.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                BeastStat(tr(R.string.bestiaryscreen_hp), "❤ ${b.maxHp.toInt()}")
                if (b.phases > 1) BeastStat(tr(R.string.bestiaryscreen_phases), "${b.phases}")
                BeastStat(if (b.isMega) tr(R.string.bestiaryscreen_type) else tr(R.string.bestiaryscreen_place), if (b.isMega) tr(R.string.bestiaryscreen_mega) else tr(R.string.bestiaryscreen_boss_x, b.numberInChapter))
            }
            VerticalSpace(8.dp)
            Text("„${b.introLine}“", color = Palette.text, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            VerticalSpace(8.dp)
            Text(if (b.isMega) tr(R.string.bestiaryscreen_abilities) else tr(R.string.bestiaryscreen_special_attacks), style = glowStyle(chTheme, 17, FontWeight.Bold).copy(textAlign = TextAlign.Start))
            if (b.isMega) {
                val spec = MegaSpec.of(b)
                for (a in spec.abilities) {
                    Text("• " + spec.name(a), color = Palette.text, fontSize = 14.sp, modifier = Modifier.testTag("ability"))
                }
            } else {
                for (s in BossSignatures.of(b)) {
                    Text("• " + s.name, color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("ability"))
                    Text("   " + s.pattern.tip, color = Palette.dim, fontSize = 13.sp)
                }
            }
            VerticalSpace(8.dp)
            Text(tr(R.string.bestiaryscreen_how_to_win), style = glowStyle(Palette.gold, 17, FontWeight.Bold).copy(textAlign = TextAlign.Start))
            Text(b.howTo, color = Palette.text, fontSize = 14.sp, lineHeight = 21.sp)
            if (b.keySpells.isNotEmpty()) {
                VerticalSpace(6.dp)
                Text(tr(R.string.bestiaryscreen_helpful_spells) + b.keySpells.joinToString(", ") { "${it.hebrewName} (${it.shapeName})" },
                    color = Palette.cyan, fontSize = 13.sp)
            }
        }
    }
}

/** One survival creature: a shadow until met, then its picture, what it does and how to beat it. */
@Composable
private fun CreatureEntry(profile: Profile, k: EnemyKind, expanded: Boolean, onTap: () -> Unit) {
    val met = profile.metCreature(k)
    val glow = Color(k.glow)
    Panel(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp).testTag("creature_${k.name}")
            .clickable(enabled = met, onClick = onTap),
        border = if (k.miniBoss) Palette.red else if (met) glow else Color(0x55A99BC4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(64.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(glow.copy(alpha = if (met) 0.4f else 0.08f), Color(0xF00A0614)))),
                contentAlignment = Alignment.Center,
            ) {
                CreaturePortrait(k, Modifier.fillMaxSize().alpha(if (met) 1f else 0.1f), zoom = 0.85f)
                if (!met) Text("❔", fontSize = 24.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    (if (k.miniBoss) "👑 " else "") + (if (met) k.hebrewName else "???"),
                    style = glowStyle(if (met) glow else Palette.dim, 19, FontWeight.Bold).copy(textAlign = TextAlign.Start),
                )
                Text(
                    if (met) tr(R.string.srv_first_wave, k.firstWave) else tr(R.string.bestiary_creature_unknown),
                    color = Palette.dim, fontSize = 13.sp,
                )
            }
        }
        if (expanded && met) {
            VerticalSpace(8.dp)
            CreaturePortrait(k, Modifier.fillMaxWidth().height(170.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                BeastStat(tr(R.string.bestiaryscreen_hp), "❤ ${k.hp.toInt()}")
                BeastStat(tr(R.string.srv_stat_damage), "⚔ ${k.damage.toInt()}")
                BeastStat(tr(R.string.srv_stat_points), "★ ${k.points}")
            }
            VerticalSpace(8.dp)
            Text(k.intro, color = Palette.text, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            if (k.tip.isNotBlank()) {
                VerticalSpace(8.dp)
                Text(tr(R.string.bestiaryscreen_how_to_win), style = glowStyle(Palette.gold, 17, FontWeight.Bold).copy(textAlign = TextAlign.Start))
                Text(k.tip, color = Palette.text, fontSize = 14.sp, lineHeight = 21.sp)
            }
        }
    }
}

@Composable
private fun BeastStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Palette.cyan, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(label, color = Palette.dim, fontSize = 12.sp)
    }
}
