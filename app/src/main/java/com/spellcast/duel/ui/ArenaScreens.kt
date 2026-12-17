package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Profile
import com.spellcast.duel.fx.ArenaBackground
import com.spellcast.duel.game.Arena
import com.spellcast.duel.game.GraphicsQuality
import kotlinx.coroutines.launch
import kotlin.math.sin

/** A live, animated miniature of an arena (the same renderer as the duel). */
@Composable
fun ArenaPreview(arena: Arena, quality: GraphicsQuality, modifier: Modifier = Modifier, locked: Boolean = false) {
    val bg = remember(arena) { ArenaBackground().also { it.arena = arena } }
    bg.quality = quality
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(bg) {
        var last = 0L
        var t = 0f
        while (true) {
            withInfiniteAnimationFrameNanos { now ->
                val dt = if (last == 0L) 0f else (now - last) / 1e9f
                last = now
                t += dt
                // Sway the layers so the parallax shows.
                bg.parallaxTarget = sin(t * 0.6f) * 0.9f
                bg.update(dt)
                frame = now
            }
        }
    }
    Canvas(modifier) {
        frame // redraw every frame
        drawIntoCanvas { bg.draw(it.nativeCanvas, size.width.toInt(), size.height.toInt()) }
        if (locked) drawRect(Color(0xA0000000))
    }
}

/** "Arena: <name> ›" — shown where a duel is set up; opens the arena picker. */
@Composable
fun ArenaChip(profile: Profile, label: String = tr(R.string.arenascreens_battle_arena), onClick: () -> Unit) {
    val a = profile.arena
    Panel(
        Modifier.fillMaxWidth().testTag("arenaChip").clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
            SoundEngine.play(Sfx.CLICK, 0.6f); onClick()
        },
        border = Color(a.accent),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArenaPreview(a, profile.graphics, Modifier.size(54.dp, 80.dp).clip(RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(label, color = Palette.dim, fontSize = 13.sp)
                Text("${a.emoji} ${a.hebrewName}", style = glowStyle(Color(a.accent), 20).copy(textAlign = TextAlign.Start))
            }
            Text(tr(R.string.arenascreens_change), color = Palette.cyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Pick the arena for AI and local duels. Locked arenas show the level that opens them. */
@Composable
fun ArenaSelectScreen(profile: Profile, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val current = profile.arena
    FullScreenBox {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(tr(R.string.arenascreens_choose_an_arena), onBack, help = "settings", emblem = EmblemKind.PLAY, tint = SectionTint.ai)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                for (a in Arena.entries) {
                    val unlocked = a.unlocked(profile.level)
                    val selected = a == current
                    Panel(
                        Modifier.fillMaxWidth().testTag("arena_${a.name}")
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (unlocked) {
                                    SoundEngine.play(Sfx.CLICK, 0.6f)
                                    scope.launch { AppGraph.repo.setArena(a) }
                                    onBack()
                                } else {
                                    SoundEngine.play(Sfx.FIZZLE, 0.4f)
                                }
                            },
                        border = if (selected) Palette.gold else if (unlocked) Color(a.accent) else Palette.dim,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(contentAlignment = Alignment.Center) {
                                ArenaPreview(
                                    a, profile.graphics,
                                    Modifier.size(108.dp, 168.dp).clip(RoundedCornerShape(14.dp))
                                        .border(if (selected) 2.dp else 1.dp, if (selected) Palette.gold else Color(0x55FFFFFF), RoundedCornerShape(14.dp)),
                                    locked = !unlocked,
                                )
                                if (!unlocked) Text("🔒", fontSize = 34.sp)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${a.emoji} ${a.hebrewName}", style = glowStyle(if (unlocked) Color(a.accent) else Palette.dim, 21).copy(textAlign = TextAlign.Start))
                                Text(a.description, color = Palette.text, fontSize = 14.sp)
                                when {
                                    !unlocked -> Text(tr(R.string.arenascreens_unlocks_at_level_x, a.unlockLevel), color = Palette.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    selected -> Text(tr(R.string.arenascreens_selected_arena), color = Palette.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    else -> Text(tr(R.string.arenascreens_tap_to_choose), color = Palette.cyan, fontSize = 14.sp)
                                }
                                Text(tr(R.string.arenascreens_in_the_campaign_x, chaptersOf(a)), color = Palette.dim, fontSize = 12.sp)
                            }
                        }
                    }
                }
                Panel(Modifier.fillMaxWidth()) {
                    Text(tr(R.string.arenascreens_where_do_you_see_the_arenas), color = Palette.gold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        tr(R.string.arenascreens_fights_vs_computer_and_local_duels_i) +
                            tr(R.string.arenascreens_in_the_campaign_and_boss_rush_every) +
                            tr(R.string.arenascreens_in_survival_the_arena_changes_every, Arena.WAVES_PER_ARENA) +
                            tr(R.string.arenascreens_you_can_lower_the_graphics_quality_i),
                        color = Palette.text, fontSize = 14.sp,
                    )
                }
                VerticalSpace(20.dp)
            }
        }
    }
}

private fun chaptersOf(a: Arena): String =
    com.spellcast.duel.game.Chapter.entries.filter { Arena.forChapter(it) == a }.joinToString(", ") { it.hebrewName }.ifEmpty { "—" }

/** Graphics-quality picker for the settings screen. */
@Composable
fun GraphicsQualityPanel(profile: Profile) {
    val scope = rememberCoroutineScope()
    Panel(Modifier.fillMaxWidth()) {
        Text(tr(R.string.arenascreens_graphics_quality), color = Palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        VerticalSpace(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (q in GraphicsQuality.entries) {
                val sel = profile.graphics == q
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .tabFrame(sel, Palette.violet, 12.dp)
                        .testTag("gfx_${q.name}")
                        .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); scope.launch { AppGraph.repo.setGraphics(q) } }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(q.hebrew, color = Palette.text, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) }
            }
        }
        VerticalSpace(8.dp)
        Text(
            when (profile.graphics) {
                GraphicsQuality.LOW -> tr(R.string.arenascreens_simple_backgrounds_and_few_backgroun)
                GraphicsQuality.MEDIUM -> tr(R.string.arenascreens_a_balance_between_beauty_and_speed)
                GraphicsQuality.HIGH -> tr(R.string.arenascreens_every_detail_more_candles_clouds_and)
            },
            color = Palette.dim, fontSize = 13.sp,
        )
        Text(tr(R.string.arenascreens_only_affects_the_arena_background_sp), color = Palette.dim, fontSize = 13.sp)
    }
}

/** A line for level-up messages when a new arena opens at [level], or null. */
fun arenaUnlockLine(level: Int): String? =
    Arena.entries.firstOrNull { it.unlockLevel == level && level > 1 }?.let { tr(R.string.arenascreens_new_arena_unlocked_x_x, it.emoji, it.hebrewName) }
