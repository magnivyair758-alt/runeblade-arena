package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import com.spellcast.duel.game.MatchMode
import com.spellcast.duel.game.MatchReport
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Profile
import com.spellcast.duel.data.SurvivalScore
import com.spellcast.duel.game.CastingSetup
import com.spellcast.duel.game.DuelEngine
import com.spellcast.duel.game.EnemyKind
import com.spellcast.duel.game.Phase
import com.spellcast.duel.game.SurvivalDirector
import com.spellcast.duel.game.Upgrade
import com.spellcast.duel.game.UpgradeTier
import com.spellcast.duel.game.Wizard
import com.spellcast.duel.input.HandTracker
import com.spellcast.duel.game.SurvivalArt
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import java.time.LocalDate

// ----------------------------------------------------------------------
// Survival lobby: rules, enemies and the top-10 table
// ----------------------------------------------------------------------

@Composable
fun SurvivalLobbyScreen(profile: Profile, onBack: () -> Unit, onLoadout: (() -> Unit)? = null, onStart: () -> Unit) {
    FullScreenBox {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(tr(R.string.menuscreens_survival), onBack, help = "survival", emblem = EmblemKind.SURVIVAL, tint = SectionTint.survival)
            Column(Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr(R.string.survivalscreens_how_many_waves_will_you_survive), style = glowStyle(Palette.red, 26))
                VerticalSpace(10.dp)
                Panel(Modifier.fillMaxWidth()) {
                    Text(
                        tr(R.string.survivalscreens_endless_waves_of_enemies_attack_from) +
                            tr(R.string.survivalscreens_with_touch_where_the_drawing_ends_in),
                        color = Palette.text, fontSize = 15.sp, lineHeight = 22.sp,
                    )
                    VerticalSpace(8.dp)
                    Text(tr(R.string.survivalscreens_points_for_every_kill_wave_bonus_com), color = Palette.dim, fontSize = 13.sp)
                }
                VerticalSpace(12.dp)
                Panel(Modifier.fillMaxWidth()) {
                    Text(tr(R.string.survivalscreens_the_enemies), style = glowStyle(Palette.gold, 18).copy(textAlign = TextAlign.Start))
                    for (k in EnemyKind.entries) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(k.hebrewName, color = Color(k.glow), fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.width(110.dp))
                            Text(
                                k.intro + (if (k.firstWave > 1) tr(R.string.survivalscreens_from_wave) + ltr("${k.firstWave}") + ")" else ""),
                                color = Palette.dim, fontSize = 13.sp, modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                VerticalSpace(12.dp)
                LoadoutQuickSwitch(profile, onLoadout)
                VerticalSpace(12.dp)
                HighScoreTable(profile.survivalScores, highlight = null)
                VerticalSpace(18.dp)
                MagicButton(tr(R.string.survivalscreens_start), color = Palette.red, onClick = onStart)
                VerticalSpace(28.dp)
            }
        }
    }
}

@Composable
private fun HighScoreTable(scores: List<SurvivalScore>, highlight: Int?) {
    Panel(Modifier.fillMaxWidth(), border = Palette.gold.copy(alpha = 0.6f)) {
        Text(tr(R.string.survivalscreens_leaderboard), style = glowStyle(Palette.gold, 18).copy(textAlign = TextAlign.Start))
        VerticalSpace(6.dp)
        if (scores.isEmpty()) {
            Text(tr(R.string.survivalscreens_no_records_yet_be_the_first), color = Palette.dim, fontSize = 14.sp)
            return@Panel
        }
        Row(Modifier.fillMaxWidth()) {
            Text("#", color = Palette.dim, fontSize = 12.sp, modifier = Modifier.width(28.dp))
            Text(tr(R.string.groupbattlescreen_wizard), color = Palette.dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(tr(R.string.survivalscreens_score), color = Palette.dim, fontSize = 12.sp, modifier = Modifier.width(72.dp))
            Text(tr(R.string.survivalscreens_wave), color = Palette.dim, fontSize = 12.sp, modifier = Modifier.width(34.dp))
            Text(tr(R.string.survivalscreens_date), color = Palette.dim, fontSize = 12.sp, modifier = Modifier.width(64.dp))
        }
        for ((i, s) in scores.withIndex()) {
            val me = highlight == i + 1
            val c = if (me) Palette.gold else if (i == 0) Palette.text else Palette.text.copy(alpha = 0.85f)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if (me) Palette.gold.copy(alpha = 0.15f) else Color.Transparent).padding(vertical = 3.dp),
            ) {
                Text(ltr("${i + 1}"), color = c, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
                Text(s.name, color = c, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Text(ltr("%,d".format(s.score)), color = c, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(72.dp))
                Text(ltr("${s.wave}"), color = c, fontSize = 14.sp, modifier = Modifier.width(34.dp))
                Text(shortDate(s.day), color = Palette.dim, fontSize = 12.sp, modifier = Modifier.width(64.dp))
            }
        }
    }
}

private fun shortDate(day: Long): String {
    val d = LocalDate.ofEpochDay(day)
    return ltr("${d.dayOfMonth}.${d.monthValue}.${d.year % 100}")
}

// ----------------------------------------------------------------------
// The run
// ----------------------------------------------------------------------

@Composable
fun SurvivalScreen(profile: Profile, onExit: () -> Unit) {
    val context = LocalContext.current
    val casting = remember { CastingSetup(HandTracker(context), profile.inputMode) }
    casting.mode = profile.inputMode
    var run by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    val engine = remember(run) {
        DuelEngine(
            Wizard(profile.name, profile.robeColor, profile.glowColor, profile.level, profile.gear, profile.spellPalette),
            Wizard(tr(R.string.survivalscreens_the_legion), 0xFF2A1A3A.toInt(), 0xFFB46CFF.toInt(), 10),
        ).also { it.me.upgrades = profile.upgrades }
    }
    val director = remember(run) {
        SurvivalDirector(engine).also { d -> d.knownKinds = EnemyKind.entries.filter { it.name in profile.seenCreatures }.toMutableSet() }
    }
    val cardScope = androidx.compose.runtime.rememberCoroutineScope()
    val scene = remember(run) { duelScene(context, engine, director, casting, profile, null, arena = com.spellcast.duel.game.Arena.forWave(1)) }
    scene.debug = profile.debug
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (engine.phase.value != Phase.OVER) { paused = true; engine.paused = true }
    }
    DuelFrame(engine, scene, casting) {
        ReportMatch(engine) { won, sec ->
            MatchReport.of(MatchMode.SURVIVAL, won, engine.me.hp / engine.me.maxHp, sec, scene.stats).copy(waves = director.wavesSurvived, kills = director.kills, score = director.score)
        }
        val choice by director.choice.collectAsState()
        val phase by engine.phase.collectAsState()
        choice?.let { UpgradeChoice(director, it) }
        val sighting by director.firstSight.collectAsState()
        if (sighting.isNotEmpty() && phase != Phase.OVER) {
            NewCreatureCard(sighting) {
                cardScope.launch { AppGraph.repo.markCreaturesSeen(sighting) }
                director.dismissSighting()
            }
        }
        SurvivalGameOver(engine, director, profile, onAgain = { paused = false; run++ }, onExit = onExit)
        // Pause works at every moment, the upgrade choice included.
        if (!paused && phase != Phase.OVER) PauseButton { paused = true; engine.paused = true }
        // Leaving the run (pause menu or the back gesture) counts as a fall: it ends on the game over screen.
        androidx.activity.compose.BackHandler(enabled = phase != Phase.OVER && !paused) { paused = true; engine.paused = true }
        if (paused && phase != Phase.OVER) {
            PauseOverlay(
                onResume = { paused = false; engine.paused = director.holding },
                onExit = { paused = false; director.retreat() },
                title = tr(R.string.survivalscreens_survival_paused), exitLabel = tr(R.string.survivalscreens_retreat),
                note = tr(R.string.survivalscreens_retreat_note),
            )
        }
    }
}

/** A survival creature drawn as in the game, gently animated. */
@Composable
fun CreaturePortrait(kind: EnemyKind, modifier: Modifier, zoom: Float = 1f) {
    val t by rememberInfiniteTransition(label = "creature").animateFloat(
        0f, 600f, infiniteRepeatable(tween(600_000, easing = androidx.compose.animation.core.LinearEasing)), label = "t",
    )
    androidx.compose.foundation.Canvas(modifier) {
        drawIntoCanvas { c ->
            // The figures are about 180 * s tall (wings make some wider).
            val s = size.minDimension / (190f * kind.size) * zoom
            SurvivalArt.portrait(c.nativeCanvas, kind, size.width / 2f, size.height / 2f - 4f * s, s, t)
        }
    }
}

/**
 * The first time a player ever meets a creature: the game holds on a card with its picture, what it
 * does and how to beat it. Several new ones in one wave come one after another.
 */
@Composable
internal fun NewCreatureCard(kinds: List<EnemyKind>, onDone: () -> Unit) {
    var index by remember(kinds) { mutableIntStateOf(0) }
    val kind = kinds[index.coerceIn(0, kinds.size - 1)]
    LaunchedEffect(kind) { SoundEngine.play(if (kind.miniBoss) Sfx.GONG else Sfx.LEVEL_UP, 0.6f) }
    val appear = remember(kind) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(kind) { appear.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 240f)) }
    val glow = Color(kind.glow)
    val frame = if (kind.miniBoss) Palette.red else Palette.gold
    Box(Modifier.fillMaxSize().background(Color(0xC805020C)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(22.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .graphicsLayer { scaleX = 0.8f + 0.2f * appear.value; scaleY = scaleX; alpha = appear.value.coerceIn(0f, 1f) }
                .ornateFrame(frame, 22.dp, glow = 0.8f, fill = Color(0xF0120A22))
                .padding(18.dp).testTag("creatureCard"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TitleText(if (kind.miniBoss) tr(R.string.srv_card_mini) else tr(R.string.srv_card_new), frame, 26)
            Box(
                Modifier.size(190.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Brush.radialGradient(listOf(glow.copy(alpha = 0.4f), Color(0xFF0A0614)))),
                contentAlignment = Alignment.Center,
            ) { CreaturePortrait(kind, Modifier.fillMaxSize(), zoom = 0.82f) }
            Text(kind.hebrewName, style = glowStyle(glow, 26, FontWeight.Bold))
            Text(tr(R.string.srv_first_wave, kind.firstWave), color = Palette.dim, fontSize = 13.sp)
            Spacer(Modifier.size(8.dp))
            Text(kind.intro, color = Palette.text, fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 21.sp)
            if (kind.tip.isNotBlank()) {
                Spacer(Modifier.size(10.dp))
                Text(tr(R.string.srv_card_how), style = glowStyle(Palette.gold, 17, FontWeight.Bold))
                Text(kind.tip, color = Palette.cyan, fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 21.sp)
            }
            Spacer(Modifier.size(6.dp))
            Text(tr(R.string.srv_card_saved), color = Palette.dim, fontSize = 12.sp)
            Spacer(Modifier.size(12.dp))
            val last = index >= kinds.size - 1
            MagicButton(
                if (last) tr(R.string.srv_card_got_it) else tr(R.string.srv_card_next),
                Modifier.testTag("creatureGotIt"), color = if (kind.miniBoss) Palette.red else Palette.violet, height = 54.dp,
            ) { if (last) onDone() else index++ }
        }
    }
}

/** Between waves: pick one of three upgrades, reroll them, or skip for a few points. */
@Composable
internal fun UpgradeChoice(d: SurvivalDirector, offers: List<Upgrade>) {
    LaunchedEffect(offers) { SoundEngine.play(Sfx.LEVEL_UP, 0.6f) }
    Box(Modifier.fillMaxSize().background(Color(0xB005020C)), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(20.dp).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            TitleText(tr(R.string.survivalscreens_wave_x_complete, d.wave), Palette.green, 32)
            Text(tr(R.string.survivalscreens_pick_one_upgrade), color = Palette.dim, fontSize = 15.sp)
            Text(tr(R.string.srvup_diminishing), color = Palette.dim.copy(alpha = 0.7f), fontSize = 12.sp)
            VerticalSpace(12.dp)
            for ((idx, u) in offers.withIndex()) {
                val lvl = d.stack(u)
                val color = when (u.tier) {
                    UpgradeTier.LEGENDARY -> Palette.gold
                    UpgradeTier.RARE -> Palette.violet
                    UpgradeTier.BONUS -> Palette.cyan
                    UpgradeTier.COMMON -> Palette.gold.copy(alpha = 0.55f)
                }
                val frame = when (u.tier) {
                    UpgradeTier.LEGENDARY -> Palette.gold
                    UpgradeTier.RARE -> Palette.violet
                    UpgradeTier.BONUS -> Palette.cyan
                    UpgradeTier.COMMON -> Color(0xFF8A90A8)
                }
                // The cards rise in one after another.
                val appear = remember(offers) { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(offers) {
                    kotlinx.coroutines.delay(idx * 110L)
                    appear.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.68f, stiffness = 260f))
                }
                val interaction = remember { MutableInteractionSource() }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp)
                        .graphicsLayer { alpha = appear.value.coerceIn(0f, 1f); translationY = (1f - appear.value) * 70.dp.toPx() }
                        .pressScale(interaction)
                        .ornateFrame(
                            frame, 18.dp,
                            glow = when (u.tier) { UpgradeTier.LEGENDARY -> 1f; UpgradeTier.RARE -> 0.55f; else -> 0.25f },
                            fill = if (u.tier == UpgradeTier.LEGENDARY) Color(0xF02A1E08) else null,
                            studs = false,
                        )
                        .clickable(interactionSource = interaction, indication = null) {
                            SoundEngine.play(Sfx.CLICK)
                            d.pick(u)
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(58.dp).medallion(frame).padding(7.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Brush.radialGradient(listOf(frame.copy(alpha = 0.45f), Color(0xFF0A0614)))),
                        contentAlignment = Alignment.Center,
                    ) { Text(u.icon, fontSize = 24.sp, textAlign = TextAlign.Center) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(u.hebrewName, color = Palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(u.description, color = Palette.dim, fontSize = 14.sp)
                        val tier = when (u.tier) {
                            UpgradeTier.LEGENDARY -> tr(R.string.srvup_tier_legendary)
                            UpgradeTier.RARE -> tr(R.string.srvup_tier_rare)
                            UpgradeTier.BONUS -> tr(R.string.srvup_tier_bonus)
                            UpgradeTier.COMMON -> null
                        }
                        tier?.let { Text(it, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                    Text(
                        when {
                            lvl == 0 -> tr(R.string.survivalscreens_new)
                            u.unlimited -> tr(R.string.survivalscreens_level) + ltr("${lvl + 1}")
                            else -> tr(R.string.survivalscreens_level) + ltr("${lvl + 1}/${u.maxStacks}")
                        },
                        color = if (lvl == 0) Palette.green else Palette.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            VerticalSpace(10.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MagicButton(
                    "🎲 " + tr(R.string.srvup_reroll, d.rerolls), Modifier.weight(1f), color = Palette.violet, height = 50.dp,
                    enabled = d.rerolls > 0,
                ) { SoundEngine.play(Sfx.CLICK); d.reroll() }
                MagicButton(tr(R.string.srvup_skip, d.skipPoints), Modifier.weight(1f), color = Palette.cyan, height = 50.dp) {
                    SoundEngine.play(Sfx.CLICK); d.skip()
                }
            }
        }
    }
}

/** The run is over: stats, the table and a celebration for a new record. */
@Composable
private fun SurvivalGameOver(engine: DuelEngine, d: SurvivalDirector, profile: Profile, onAgain: () -> Unit, onExit: () -> Unit) {
    val phase by engine.phase.collectAsState()
    var recorded by remember(d) { mutableStateOf(false) }
    var rank by remember(d) { mutableIntStateOf(0) }
    var xp by remember(d) { mutableIntStateOf(0) }
    var coins by remember(d) { mutableIntStateOf(0) }
    var levelUp by remember(d) { mutableStateOf<Int?>(null) }
    val previousBest = remember(d) { profile.survivalBest?.score ?: 0 }
    LaunchedEffect(phase) {
        if (phase == Phase.OVER && !recorded) {
            recorded = true
            rank = AppGraph.repo.recordSurvival(profile.name, d.score, d.wave)
            xp = 20 + d.wavesSurvived * 25 + d.kills * 2
            coins = com.spellcast.duel.game.Coins.forSurvival(d.wavesSurvived, d.kills)
            if (coins > 0) AppGraph.repo.addCoins(coins)
            val (before, after) = AppGraph.repo.addXp(xp)
            if (after > before) { levelUp = after; SoundEngine.play(Sfx.LEVEL_UP) }
            if (rank == 1) SoundEngine.play(Sfx.VICTORY) else SoundEngine.play(Sfx.DEFEAT, 0.6f)
        }
    }
    if (phase != Phase.OVER) return
    val record = recorded && rank == 1 && d.score > previousBest
    val pulse by rememberInfiniteTransition(label = "rec").animateFloat(
        0.92f, 1.08f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "s",
    )
    Box(Modifier.fillMaxSize().background(Color(0xC005020C)), contentAlignment = Alignment.Center) {
        Panel(Modifier.padding(20.dp).fillMaxWidth().verticalScroll(rememberScrollState()), border = if (record) Palette.gold else Palette.red) {
            if (record) {
                Box(Modifier.fillMaxWidth().scale(pulse)) { ResultHeader(tr(R.string.survivalscreens_new_record), ResultMood.WIN, 40) }
            } else {
                ResultHeader(
                    if (d.retreated) tr(R.string.survivalscreens_you_retreated) else tr(R.string.survivalscreens_you_fell_in_battle),
                    ResultMood.LOSS, 36,
                )
            }
            Text(ltr("%,d".format(d.score)) + tr(R.string.survivalscreens_points), style = glowStyle(Palette.gold, 28), modifier = Modifier.fillMaxWidth())
            if (recorded && rank > 1) {
                Text(tr(R.string.survivalscreens_you_made_the_leaderboard_in_place) + ltr("$rank") + "!", color = Palette.cyan, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            VerticalSpace(10.dp)
            Stat(tr(R.string.survivalscreens_waves_survived), ltr("${d.wavesSurvived}"))
            Stat(tr(R.string.survivalscreens_enemies_defeated), ltr("${d.kills}"))
            Stat(tr(R.string.survivalscreens_longest_kill_streak), ltr("${d.bestStreak}"))
            Stat(tr(R.string.survivalscreens_strongest_combo), d.bestCombo?.hebrewName ?: "—")
            Stat(tr(R.string.survivalscreens_spells_cast), ltr("${d.spellsCast}"))
            VerticalSpace(8.dp)
            if (recorded) Text(ltr("+$xp XP"), style = glowStyle(Palette.cyan, 24), modifier = Modifier.fillMaxWidth())
            if (recorded && coins > 0) CoinAmount(coins, Modifier.fillMaxWidth(), 20)
            levelUp?.let { Text(tr(R.string.bossrushscreen_you_reached_level_x, it), style = glowStyle(Palette.gold, 20), modifier = Modifier.fillMaxWidth()) }
            VerticalSpace(16.dp)
            MagicButton(tr(R.string.survivalscreens_play_again), color = Palette.red, onClick = onAgain)
            VerticalSpace(10.dp)
            MagicButton(tr(R.string.survivalscreens_to_the_leaderboard), color = Palette.violet, height = 52.dp, onClick = onExit)
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Palette.dim, fontSize = 15.sp)
        Text(value, color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
