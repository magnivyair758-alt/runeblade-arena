package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import com.spellcast.duel.recognition.Precision
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.mutableFloatStateOf
import kotlin.math.roundToInt
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.BuildConfig
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.InputMode
import com.spellcast.duel.data.Profile
import com.spellcast.duel.data.Progression
import com.spellcast.duel.data.WizardColors
import com.spellcast.duel.fx.WizardArt
import com.spellcast.duel.game.Combo
import com.spellcast.duel.game.Difficulty
import com.spellcast.duel.game.MenuScene
import com.spellcast.duel.game.Spell
import com.spellcast.duel.input.HandTracker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scene = remember { MenuScene(context) }
    val rune = remember { Animatable(0f) }
    val title = remember { Animatable(0f) }
    var done by remember { mutableStateOf(false) }
    val finish = { if (!done) { done = true; onDone() } }
    LaunchedEffect(Unit) {
        SoundEngine.play(Sfx.WHOOSH, 0.7f, 0.7f)
        rune.animateTo(1f, tween(1300, easing = FastOutSlowInEasing))
        SoundEngine.play(Sfx.GONG, 0.8f)
        title.animateTo(1f, tween(700))
        delay(900)
        finish()
    }
    Box(
        Modifier.fillMaxSize().background(Palette.night)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { finish() },
        contentAlignment = Alignment.Center,
    ) {
        GameSurface(scene, Modifier.fillMaxSize())
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.Canvas(Modifier.size(200.dp).scale(0.9f + 0.2f * title.value)) {
                drawIntoCanvas { c ->
                    val nc = c.nativeCanvas
                    WizardArt.glowSprite(nc, size.width / 2, size.height / 2, size.width * 0.6f * (0.3f + rune.value), 0xFF7FF3FF.toInt(), 0.35f * rune.value)
                    com.spellcast.duel.fx.RuneArt.draw(nc, Spell.METEOR, size.width / 2, size.height / 2, size.width * 0.7f, 0xFF7FF3FF.toInt(), size.width * 0.03f, rune.value)
                }
            }
            Text(tr(R.string.app_name), style = glowStyle(Palette.cyan, 52), modifier = Modifier.alpha(title.value).scale(0.8f + 0.2f * title.value))
            Text(tr(R.string.menuscreens_wizard_duel), style = glowStyle(Palette.violet, 22, FontWeight.Bold), modifier = Modifier.alpha(title.value))
        }
    }
}

@Composable
fun ProfileChip(profile: Profile, onClick: () -> Unit) {
    Panel(
        Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() },
        border = Color(profile.glowColor),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WizardPortrait(profile.robeColor, profile.glowColor, Modifier.size(64.dp), profile.gear)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(profile.name, color = Palette.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                profile.title?.let { Text(profile.titleEmoji + " $it", style = glowStyle(Palette.ember, 14, FontWeight.Bold).copy(textAlign = TextAlign.Start)) }
                Text(tr(R.string.menuscreens_level_x_x_wins, profile.level, profile.wins), color = Palette.dim, fontSize = 13.sp)
                VerticalSpace(6.dp)
                XpBar(Progression.levelProgress(profile.xp), Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
fun WizardPortrait(robe: Int, glow: Int, modifier: Modifier, gear: com.spellcast.duel.game.Gear = com.spellcast.duel.game.Gear.DEFAULT) {
    val t by androidx.compose.animation.core.rememberInfiniteTransition(label = "portrait").animateFloat(
        initialValue = 0f, targetValue = 600f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            tween(600_000, easing = androidx.compose.animation.core.LinearEasing)
        ),
        label = "time",
    )
    androidx.compose.foundation.Canvas(modifier) {
        drawIntoCanvas { c ->
            val s = size.minDimension / 220f
            WizardArt.draw(c.nativeCanvas, size.width / 2f - 10f * s, size.height / 2f + 10f * s, s, robe, glow, t, 0f, 0f, gear)
        }
    }
}

@Composable
fun AiSelectScreen(profile: Profile, onBack: () -> Unit, onArena: () -> Unit = {}, onLoadout: (() -> Unit)? = null, onPick: (Difficulty) -> Unit) {
    FullScreenBox {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(tr(R.string.menuscreens_choose_an_opponent), onBack, help = "ai", emblem = EmblemKind.AI, tint = SectionTint.ai)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ArenaChip(profile, onClick = onArena)
                LoadoutQuickSwitch(profile, onLoadout)
                for (d in Difficulty.entries) {
                    Panel(
                        Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            SoundEngine.play(Sfx.CLICK, 0.6f); onPick(d)
                        },
                        border = Color(d.glow),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            WizardPortrait(d.robe, d.glow, Modifier.size(90.dp), d.gear)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(d.wizardName, style = glowStyle(Color(d.glow), 22).copy(textAlign = TextAlign.Start))
                                Text(d.title, color = Palette.dim, fontSize = 14.sp)
                                Text(tr(R.string.menuscreens_difficulty_x, d.hebrew), color = Palette.text, fontSize = 14.sp)
                                Text(tr(R.string.menuscreens_win) + ltr("+${d.xpWin} XP"), color = Palette.gold, fontSize = 13.sp)
                            }
                        }
                    }
                }
                Text(tr(R.string.menuscreens_tip_when_the_opponent_draws_a_rune_n), color = Palette.dim, fontSize = 14.sp)
                VerticalSpace(20.dp)
            }
        }
    }
}

@Composable
fun SpellbookScreen(profile: Profile, onBack: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    FullScreenBox {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(tr(R.string.menuscreens_spellbook), onBack, help = "combos", emblem = EmblemKind.ORB, tint = SectionTint.spells)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((i, label) in listOf(tr(R.string.menuscreens_spells), tr(R.string.menuscreens_combo_book)).withIndex()) {
                    val sel = i == tab
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .tabFrame(sel, Palette.violet, 12.dp)
                            .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); tab = i }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = Palette.text, fontSize = 15.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
            VerticalSpace(8.dp)
            if (tab == 1) {
                ComboBook(profile)
                return@Column
            }
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(Spell.entries) { s ->
                    val unlocked = profile.isUnlocked(s)
                    Panel(Modifier.fillMaxWidth(), border = if (unlocked) Color(s.color) else Palette.dim) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(84.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x66000000)),
                                contentAlignment = Alignment.Center,
                            ) {
                                RuneIcon(s, Modifier.size(72.dp), color = if (unlocked) s.color else 0xFF555060.toInt())
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.hebrewName, style = glowStyle(Color(s.color), 22).copy(textAlign = TextAlign.Start))
                                Text(tr(R.string.loadoutscreens_shape_x, s.shapeName), color = Palette.text, fontSize = 14.sp)
                                Text("${s.role.hebrewName} · ${s.elements.joinToString("/") { it.hebrewName }}", color = Palette.dim, fontSize = 13.sp)
                                if (!unlocked) Text("🔒 " + unlockText(s), color = Palette.gold, fontSize = 14.sp)
                            }
                        }
                        VerticalSpace(8.dp)
                        Text(s.description, color = Palette.text, fontSize = 14.sp)
                        VerticalSpace(6.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Stat(tr(R.string.menuscreens_mana), if (s == Spell.NOVA) ltr("100%") else s.manaCost.toInt().toString())
                            if (s.damage > 0f) Stat(tr(R.string.groupbattlescreen_damage), s.damage.toInt().toString())
                            Stat(tr(R.string.menuscreens_cooldown), tr(R.string.menuscreens_x_s, s.cooldown))
                            if (s.isProjectile) Stat(tr(R.string.menuscreens_flight), tr(R.string.menuscreens_x_s, s.travelTime))
                        }
                        VerticalSpace(6.dp)
                        Text("⚔ ${s.counters}", color = Palette.dim, fontSize = 13.sp)
                    }
                }
                item { VerticalSpace(24.dp) }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x55000000)).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = Palette.cyan, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(label, color = Palette.dim, fontSize = 11.sp)
    }
}

@Composable
fun ProfileScreen(profile: Profile, firstTime: Boolean, onWardrobe: (() -> Unit)? = null, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(if (profile.created) profile.name else "") }
    var robe by remember { mutableIntStateOf(profile.robe.takeIf { it in WizardColors.allRobes.indices && profile.robeUnlocked(it) } ?: 0) }
    var glow by remember { mutableIntStateOf(profile.glow.takeIf { it in WizardColors.allGlows.indices && profile.glowUnlocked(it) } ?: 0) }
    val save = {
        scope.launch {
            AppGraph.repo.saveIdentity(name, robe, glow)
            onDone()
        }
        Unit
    }
    FullScreenBox {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(if (firstTime) tr(R.string.menuscreens_welcome_wizard) else tr(R.string.menuscreens_wizard_profile), onBack = save)
            Column(Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                WizardPortrait(WizardColors.allRobes[robe], WizardColors.allGlows[glow], Modifier.size(170.dp), profile.gear)
                if (!firstTime && onWardrobe != null) {
                    MagicButton(tr(R.string.menuscreens_wardrobe_2), color = Palette.gold, height = 48.dp, sub = profile.gear.hat.hebrewName + " · " + profile.gear.staff.hebrewName) {
                        scope.launch { AppGraph.repo.saveIdentity(name.ifBlank { profile.name }, robe, glow); onWardrobe() }
                    }
                    VerticalSpace(10.dp)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(16) },
                    label = { Text(tr(R.string.menuscreens_wizard_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Palette.cyan, unfocusedBorderColor = Palette.panelBorder,
                        focusedTextColor = Palette.text, unfocusedTextColor = Palette.text,
                    ),
                )
                VerticalSpace(16.dp)
                Text(tr(R.string.menuscreens_robe_color_x, WizardColors.allRobeNames[robe]), color = Palette.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth())
                ColorRow(WizardColors.allRobes, robe, profile::robeUnlocked) { robe = it }
                VerticalSpace(12.dp)
                Text(tr(R.string.menuscreens_staff_glow_x, WizardColors.allGlowNames[glow]), color = Palette.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth())
                ColorRow(WizardColors.allGlows, glow, profile::glowUnlocked) { glow = it }
                Text(tr(R.string.menuscreens_special_colors_unlock_in_the_daily_c), color = Palette.dim, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
                VerticalSpace(20.dp)
                MagicButton(if (firstTime) tr(R.string.menuscreens_begin_the_adventure) else tr(R.string.menuscreens_save), color = Palette.cyan, onClick = save)
                if (!firstTime) {
                    VerticalSpace(20.dp)
                    Panel(Modifier.fillMaxWidth()) {
                        Text(tr(R.string.menuscreens_statistics), style = glowStyle(Palette.violet, 20))
                        VerticalSpace(8.dp)
                        StatLine(tr(R.string.menuscreens_level), ltr("${profile.level} / ${Progression.MAX_LEVEL}"))
                        StatLine("XP", "${profile.xp}")
                        StatLine(tr(R.string.menuscreens_wins), "${profile.wins}")
                        StatLine(tr(R.string.menuscreens_losses), "${profile.losses}")
                        StatLine(tr(R.string.menuscreens_casting_accuracy), "${profile.accuracy}%  " + ltr("(${profile.castsRecognized}/${profile.castsAttempted})"))
                        StatLine(tr(R.string.menuscreens_favorite_spell), profile.favoriteSpell?.hebrewName ?: "—")
                        StatLine(tr(R.string.campaignscreens_wizard_s_journey), ltr("${profile.campaignProgress} / ${com.spellcast.duel.game.Boss.campaign.size}"))
                        StatLine(tr(R.string.menuscreens_boss_stars), ltr("${profile.totalStars} / ${com.spellcast.duel.game.Boss.campaign.size * 3}"))
                        StatLine(tr(R.string.menuscreens_mega_bosses), ltr("${profile.megaWins} / ${com.spellcast.duel.game.Boss.megas.size}") +
                            (if (profile.megaSlayer) "  🏆 " + com.spellcast.duel.game.Boss.MEGA_SLAYER_TITLE else ""))
                        if (profile.campaignComplete) {
                            StatLine(tr(R.string.menuscreens_hard_mode), ltr("${profile.hardProgress} / ${com.spellcast.duel.game.Boss.campaign.size}"))
                            StatLine(tr(R.string.menuscreens_boss_rush_record), ltr("${profile.rushBest} / ${com.spellcast.duel.game.Boss.campaign.size}") +
                                (if (profile.rushBestSeconds > 0) "  · " + rushTime(profile.rushBestSeconds) else ""))
                        }
                        StatLine(tr(R.string.menuscreens_titles), profile.allTitles.joinToString(" · ").ifEmpty { "—" })
                        StatLine(tr(R.string.duelscreens_combos), tr(R.string.combobookscreen_discovered_x_of_x, profile.discoveredCombos.size, Combo.entries.size))
                    }
                }
                VerticalSpace(28.dp)
            }
        }
    }
}

/** "12:34" for a Boss Rush time, as an LTR fragment. */
fun rushTime(seconds: Int) = ltr("%d:%02d".format(seconds / 60, seconds % 60))

/** Wraps text in a left-to-right isolate so "1 / 30" is not reordered inside Hebrew. */
fun ltr(text: String) = "\u2066$text\u2069"

@Composable
private fun StatLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = Palette.dim, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ColorRow(colors: List<Int>, selected: Int, unlocked: (Int) -> Boolean, onPick: (Int) -> Unit) {
    // Two rows of six: the free colors, then the special ones.
    for (row in colors.indices.chunked(6)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in row) {
                val open = unlocked(i)
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color(colors[i]).copy(alpha = if (open) 1f else 0.35f))
                        .border(if (i == selected) 3.dp else 1.dp, if (i == selected) Color.White else Color(0x55FFFFFF), CircleShape)
                        .clickable { if (open) { SoundEngine.play(Sfx.CLICK, 0.5f); onPick(i) } else SoundEngine.play(Sfx.FIZZLE, 0.4f) },
                    contentAlignment = Alignment.Center,
                ) { if (!open) Text("🔒", fontSize = 14.sp) }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    profile: Profile,
    update: com.spellcast.duel.update.UpdateState = com.spellcast.duel.update.UpdateState.Idle,
    onLoadout: () -> Unit = {},
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val modelOk = remember { HandTracker.modelAvailable(context) }
    FullScreenBox {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(tr(R.string.menuscreens_settings), onBack, help = "settings", emblem = EmblemKind.SETTINGS, tint = SectionTint.settings)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LanguagePanel()
                LocalGuide.current?.let { g ->
                    MagicButton("📘 " + tr(R.string.guide_title), sub = tr(R.string.guide_menu_sub), color = Palette.cyan, height = 58.dp, modifier = Modifier.testTag("settingsGuide")) { g(null) }
                }
                Panel(Modifier.fillMaxWidth()) {
                    Text(tr(R.string.menuscreens_casting_method), color = Palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    VerticalSpace(8.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (m in listOf(InputMode.AIR, InputMode.TOUCH, InputMode.AUTO)) {
                            val sel = profile.inputMode == m
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .tabFrame(sel, Palette.violet, 12.dp)
                                    .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); scope.launch { AppGraph.repo.setInputMode(m) } }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text(m.hebrew, color = Palette.text, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) }
                        }
                    }
                    VerticalSpace(8.dp)
                    Text(
                        when (profile.inputMode) {
                            InputMode.AIR -> tr(R.string.menuscreens_draw_in_the_air_in_front_of_the_fron)
                            InputMode.TOUCH -> tr(R.string.menuscreens_draw_on_the_screen_with_your_finger)
                            InputMode.AUTO -> tr(R.string.menuscreens_air_when_a_hand_is_in_the_camera_and)
                        },
                        color = Palette.dim, fontSize = 13.sp,
                    )
                    if (!modelOk) Text(tr(R.string.menuscreens_the_hand_recognition_model_is_missin), color = Palette.red, fontSize = 13.sp)
                }
                PrecisionPanel(profile)
                MagicButton(tr(R.string.loadoutscreens_my_spellbook), sub = tr(R.string.menuscreens_pick_the_7_spells_for_battle_up_to_3), color = Palette.violet, height = 60.dp, onClick = onLoadout)
                GraphicsQualityPanel(profile)
                Panel(Modifier.fillMaxWidth()) {
                    VolumeRow(tr(R.string.menuscreens_background_music), profile.musicVolume, "musicVolume", preview = null) { v -> scope.launch { AppGraph.repo.setMusicVolume(v) } }
                    VolumeRow(tr(R.string.menuscreens_sound_effects), profile.sfxVolume, "sfxVolume", preview = { SoundEngine.previewEffects() }) { v -> scope.launch { AppGraph.repo.setSfxVolume(v) } }
                    VolumeRow(tr(R.string.menuscreens_voices), profile.voiceVolume, "voiceVolume", preview = { SoundEngine.previewVoice() }) { v -> scope.launch { AppGraph.repo.setVoiceVolume(v) } }
                    ToggleRow(tr(R.string.menuscreens_vibration), profile.haptics) { v -> scope.launch { AppGraph.repo.setHaptics(v) } }
                    ToggleRow(tr(R.string.menuscreens_debug_mode_fps_latency), profile.debug) { v -> scope.launch { AppGraph.repo.setDebug(v) } }
                }
                UpdateSettingsPanel(update, AppGraph.updater)
                Text(tr(R.string.menuscreens_spellcast_version_x_build_x, ltr(BuildConfig.VERSION_NAME), BuildConfig.VERSION_CODE), color = Palette.dim, fontSize = 13.sp)
                VerticalSpace(20.dp)
            }
        }
    }
}

/** עברית / English. Written in both languages so it is easy to find in either. */
@Composable
internal fun LanguagePanel() {
    val context = LocalContext.current
    Panel(Modifier.fillMaxWidth()) {
        Text(tr(R.string.menuscreens_language), color = Palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        VerticalSpace(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (code in com.spellcast.duel.Lang.Code.entries) {
                val sel = com.spellcast.duel.Lang.current == code
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .tabFrame(sel, Palette.violet, 12.dp)
                        .clickable {
                            SoundEngine.play(Sfx.CLICK, 0.5f)
                            (context as? android.app.Activity)?.let { com.spellcast.duel.Lang.change(it, code) }
                        }
                        .padding(vertical = 12.dp).testTag("lang_${code.tag}"),
                    contentAlignment = Alignment.Center,
                ) { Text(code.label, color = Palette.text, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) }
            }
        }
        VerticalSpace(6.dp)
        Text(tr(R.string.menuscreens_changing_the_language_restarts_the_g), color = Palette.dim, fontSize = 12.sp)
    }
}

/** "רמת דיוק": how strict spell recognition is. */
@Composable
internal fun PrecisionPanel(profile: Profile) {
    val scope = rememberCoroutineScope()
    Panel(Modifier.fillMaxWidth()) {
        Text(tr(R.string.menuscreens_precision), color = Palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        VerticalSpace(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (p in Precision.entries) {
                val sel = profile.precision == p
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .tabFrame(sel, Palette.violet, 12.dp)
                        .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); scope.launch { AppGraph.repo.setPrecision(p) } }
                        .padding(vertical = 12.dp).testTag("precision_${p.name}"),
                    contentAlignment = Alignment.Center,
                ) { Text(p.hebrew, color = Palette.text, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) }
            }
        }
        VerticalSpace(8.dp)
        Text(
            when (profile.precision) {
                Precision.EASY -> tr(R.string.menuscreens_forgiving_a_roughly_right_drawing_is)
                Precision.NORMAL -> tr(R.string.menuscreens_you_need_to_draw_the_shape_fairly_cl)
                Precision.PRECISE -> tr(R.string.menuscreens_only_precise_drawings_work_almost_no)
            },
            color = Palette.dim, fontSize = 13.sp,
        )
        Text(tr(R.string.menuscreens_tip_in_training_with_the_teach_my_sh), color = Palette.dim, fontSize = 12.sp)
    }
}

/**
 * A volume slider. The engine follows the thumb while it moves, so the player hears the change;
 * the value is saved when the thumb is let go, and a short sample plays.
 */
@Composable
private fun VolumeRow(label: String, value: Float, tag: String, preview: (() -> Unit)?, onChange: (Float) -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Palette.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text(
                if (v <= 0.001f) tr(R.string.menuscreens_volume_off) else tr(R.string.menuscreens_volume_x, (v * 100).roundToInt()),
                color = Palette.dim, fontSize = 13.sp,
            )
        }
        Slider(
            value = v,
            onValueChange = { v = it; SoundEngine.previewVolume(tag, it) },
            onValueChangeFinished = { onChange(v); preview?.invoke() },
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Palette.violet),
            modifier = Modifier.fillMaxWidth().testTag(tag),
        )
    }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Palette.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = value, onCheckedChange = { SoundEngine.play(Sfx.CLICK, 0.5f); onChange(it) },
            colors = SwitchDefaults.colors(checkedTrackColor = Palette.violet, checkedThumbColor = Color.White),
        )
    }
}
