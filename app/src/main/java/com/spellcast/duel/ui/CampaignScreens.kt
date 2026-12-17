package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import com.spellcast.duel.game.MatchMode
import com.spellcast.duel.game.MatchReport
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Spacer
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.HARD_FULL_TITLE
import com.spellcast.duel.data.HARD_TITLE
import com.spellcast.duel.data.Profile
import com.spellcast.duel.fx.BossArt
import com.spellcast.duel.game.Boss
import com.spellcast.duel.game.BossBrain
import com.spellcast.duel.game.BossDifficulty
import com.spellcast.duel.game.Chapter
import com.spellcast.duel.game.CastingSetup
import com.spellcast.duel.game.DuelEngine
import com.spellcast.duel.game.Phase
import com.spellcast.duel.game.Side
import com.spellcast.duel.game.Spell
import com.spellcast.duel.game.Wizard
import com.spellcast.duel.input.HandTracker
import kotlin.math.max

// ----------------------------------------------------------------------
// Campaign map
// ----------------------------------------------------------------------

/** Horizontal position (0..1, absolute left to right) of each boss on a chapter's winding path. */
private val NODE_X = floatArrayOf(0.5f, 0.74f, 0.27f, 0.73f, 0.28f, 0.5f)

/** "★★☆" for [n] of 3 stars. */
fun starText(n: Int): String = "★".repeat(n.coerceIn(0, 3)) + "☆".repeat(3 - n.coerceIn(0, 3))

/** The chapter the player is up to. */
private fun currentChapter(profile: Profile): Chapter {
    val next = Boss.campaign.getOrNull(profile.campaignProgress) ?: Boss.campaign.last()
    return next.chapter
}

/** The map remembers the Hard Mode switch while the app runs. */
private var hardMapMode by mutableStateOf(false)

@Composable
fun CampaignMapScreen(
    profile: Profile, onBack: () -> Unit, onRush: (short: Boolean) -> Unit = {}, onMegaRush: () -> Unit = {},
    onBestiary: () -> Unit = {}, onContinue: () -> Unit = {}, onPick: (Boss, Boolean) -> Unit,
) {
    var hint by remember { mutableStateOf<String?>(null) }
    val hard = hardMapMode && profile.campaignComplete
    var chapter by remember { mutableStateOf(currentChapter(profile)) }
    // Switching between the normal and Hard Mode maps jumps to where that journey stands.
    LaunchedEffect(hard) {
        chapter = if (hard) (Boss.campaign.getOrNull(profile.hardProgress) ?: Boss.campaign.last()).chapter else currentChapter(profile)
    }
    val pulse by rememberInfiniteTransition(label = "map").animateFloat(
        0.4f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "pulse",
    )
    val flow by rememberInfiniteTransition(label = "flow").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "flow",
    )
    val chTheme = Color(chapter.theme)
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(chapter.skyTop), Color(chapter.skyBottom), Color(chapter.skyTop)))
        )
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(tr(R.string.campaignscreens_wizard_s_journey), onBack, help = "campaign", emblem = EmblemKind.JOURNEY, tint = SectionTint.journey)
            Text(
                tr(R.string.campaignscreens_defeated) + ltr("${profile.campaignProgress} / ${Boss.campaign.size}") + tr(R.string.campaignscreens_bosses) +
                    ltr("${profile.totalStars} / ${Boss.campaign.size * 3}"),
                color = Palette.dim, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            profile.title?.let { t ->
                val e = profile.titleEmoji
                Text("$e $t $e", style = glowStyle(Palette.ember, 20), modifier = Modifier.fillMaxWidth())
            }
            Text(
                tr(R.string.bestiaryscreen_bestiary),
                color = Palette.cyan, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().testTag("openBestiary").clickable { SoundEngine.play(Sfx.CLICK, 0.6f); onBestiary() }.padding(6.dp),
            )
            VerticalSpace(4.dp)
            profile.savedFight?.let { saved ->
                SavedFightCard(saved, onContinue)
                VerticalSpace(8.dp)
            }
            if (profile.megaRushOpen && !hard) {
                MagicButton(
                    tr(R.string.campaignscreens_clash_of_giants), color = Palette.red, height = 60.dp,
                    sub = tr(R.string.campaignscreens_giants_defeated_in_a_row_best) + ltr("${profile.rushMegaBest}/${profile.rushMegaBosses.size}") +
                        (if (profile.rushMegaSeconds > 0) " · " + rushTime(profile.rushMegaSeconds) else ""),
                    modifier = Modifier.padding(horizontal = 16.dp).testTag("megaRush"),
                    onClick = onMegaRush,
                )
                VerticalSpace(8.dp)
            }
            if (profile.campaignComplete) {
                // After the first 30: Hard Mode and the Boss Rush.
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (h in listOf(false, true)) {
                        val sel = h == hard
                        val col = if (h) Palette.red else Palette.cyan
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                .tabFrame(sel, col, 14.dp)
                                .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); hardMapMode = h }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (h) tr(R.string.campaignscreens_hard_mode) + ltr("${profile.hardProgress}/${Boss.campaign.size}") else tr(R.string.campaignscreens_normal_journey),
                                color = if (sel) Palette.text else Palette.dim, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                VerticalSpace(8.dp)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MagicButton(
                        tr(R.string.campaignscreens_full_boss_rush), color = Palette.gold, height = 64.dp,
                        sub = tr(R.string.campaignscreens_bosses_2) + ltr("${profile.rushBosses.size}") + tr(R.string.campaignscreens_best) + ltr("${profile.rushBest}") +
                            (if (profile.rushBestSeconds > 0) " · " + rushTime(profile.rushBestSeconds) else ""),
                        modifier = Modifier.weight(1f),
                        onClick = { onRush(false) },
                    )
                    MagicButton(
                        tr(R.string.campaignscreens_short_boss_rush), color = Palette.ember, height = 64.dp,
                        sub = tr(R.string.campaignscreens_final_bosses_only_best) + ltr("${profile.rushShortBest}/${profile.rushShortBosses.size}") +
                            (if (profile.rushShortSeconds > 0) " · " + rushTime(profile.rushShortSeconds) else ""),
                        modifier = Modifier.weight(1f),
                        onClick = { onRush(true) },
                    )
                }
                if (hard) {
                    Text(
                        tr(R.string.campaignscreens_in_hard_mode_bosses_have) + ltr("+30%") + tr(R.string.campaignscreens_hp) + ltr("+25%") + tr(R.string.campaignscreens_damage_and_are_faster_reward_3_xp_af) +
                            ltr("${Boss.CLASSIC_COUNT}") + tr(R.string.campaignscreens_bosses_the_title_x_and_after_all_of, HARD_TITLE, HARD_FULL_TITLE),
                        color = Palette.dim, fontSize = 13.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
            } else if (profile.campaignProgress >= Boss.BOSSES_PER_CHAPTER * 4) {
                Text(
                    tr(R.string.campaignscreens_beat_the_first) + ltr("${Boss.CLASSIC_COUNT}") + tr(R.string.campaignscreens_bosses_to_unlock_hard_mode_and_the_b),
                    color = Palette.dim, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                )
            }
            VerticalSpace(8.dp)
            // Chapter tabs.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (c in Chapter.entries) {
                    val open = profile.chapterUnlocked(c)
                    val sel = c == chapter
                    val col = Color(c.theme)
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .tabFrame(sel, if (open) col else Palette.dim, 14.dp)
                            .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); chapter = c }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(tr(R.string.campaignscreens_chapter_x, c.number), color = if (open) col else Palette.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            (if (!open) "🔒 " else if (profile.chapterDone(c)) "✓ " else "") + c.hebrewName,
                            color = if (open) Palette.text else Palette.dim, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            VerticalSpace(10.dp)
            // Chapter banner.
            val bosses = chapter.bosses
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${chapter.emoji} ${chapter.hebrewName} ${chapter.emoji}", style = glowStyle(chTheme, 26))
                Text(chapter.subtitle, color = Palette.dim, fontSize = 13.sp, textAlign = TextAlign.Center)
                if (bosses.isNotEmpty()) {
                    val st = bosses.sumOf { profile.stars(it) }
                    Text("⭐ " + ltr("$st / ${bosses.size * 3}") + tr(R.string.campaignscreens_title) + chapter.title + (if (profile.chapterDone(chapter)) " ✓" else ""),
                        color = if (profile.chapterDone(chapter)) Palette.gold else Palette.dim, fontSize = 13.sp)
                }
            }
            VerticalSpace(8.dp)
            if (bosses.isEmpty()) {
                Panel(Modifier.padding(20.dp).fillMaxWidth(), border = chTheme) {
                    Text(tr(R.string.campaignscreens_this_chapter_is_still_being_built_co), style = glowStyle(chTheme, 20), modifier = Modifier.fillMaxWidth())
                }
            } else if (!profile.chapterUnlocked(chapter)) {
                val prev = Chapter.entries.getOrNull(chapter.ordinal - 1)?.finalBoss
                Panel(Modifier.padding(20.dp).fillMaxWidth(), border = chTheme) {
                    Text("🔒", fontSize = 44.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Text(
                        if (prev != null) tr(R.string.campaignscreens_beat_x_to_unlock_x, prev.hebrewName, chapter.hebrewName) else tr(R.string.campaignscreens_chapter_locked),
                        color = Palette.text, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                ChapterPath(profile, bosses, pulse, flow, hard) { b, unlocked ->
                    if (unlocked) {
                        SoundEngine.play(Sfx.CLICK, 0.6f)
                        onPick(b, hard)
                    } else {
                        SoundEngine.play(Sfx.FIZZLE, 0.6f)
                        hint = if (hard && b.ordinal >= Boss.CLASSIC_COUNT && !profile.bossDefeated(b)) tr(R.string.campaignscreens_first_beat_x_in_the_normal_journey, b.hebrewName)
                        else tr(R.string.campaignscreens_beat_x_to_unlock_this_boss, Boss.campaign[b.ordinal - 1].hebrewName)
                    }
                }
                if (!hard && bosses.size == Boss.BOSSES_PER_CHAPTER) {
                    VerticalSpace(8.dp)
                    MegaGate(profile, chapter.mega) { open ->
                        if (open) { SoundEngine.play(Sfx.GONG, 0.7f); onPick(chapter.mega, false) }
                        else {
                            SoundEngine.play(Sfx.FIZZLE, 0.6f)
                            hint = tr(R.string.campaignscreens_beat_x_to_open_the_giant_s_gate, chapter.finalBoss?.hebrewName ?: "")
                        }
                    }
                }
            }
            VerticalSpace(24.dp)
        }
        hint?.let { msg ->
            LaunchedEffect(msg) { kotlinx.coroutines.delay(2200); hint = null }
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.BottomCenter) {
                Panel(Modifier.fillMaxWidth(), border = Palette.ember) {
                    Text(msg, color = Palette.text, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** The winding path through one chapter's bosses. */
@Composable
private fun ChapterPath(profile: Profile, bosses: List<Boss>, pulse: Float, flow: Float, hard: Boolean, onTap: (Boss, Boolean) -> Unit) {
    fun defeated(b: Boss) = if (hard) profile.hardDefeated(b) else profile.bossDefeated(b)
    fun unlockedB(b: Boss) = if (hard) profile.hardUnlocked(b) else profile.bossUnlocked(b)
    val nodeGap = 196.dp
    val nodeSize = 112.dp
    BoxWithConstraints(Modifier.fillMaxWidth().height(nodeGap * bosses.size), contentAlignment = AbsoluteAlignment.TopLeft) {
        val density = LocalDensity.current
        val widthPx = constraints.maxWidth.toFloat()
        val gapPx = with(density) { nodeGap.toPx() }
        fun center(i: Int) = Offset(widthPx * NODE_X[i % NODE_X.size], gapPx * (i + 0.42f))
        // The glowing path between the bosses.
        Canvas(Modifier.fillMaxSize()) {
            for (i in 0 until bosses.size - 1) {
                val a = center(i)
                val b = center(i + 1)
                val path = Path().apply {
                    moveTo(a.x, a.y)
                    cubicTo(a.x, a.y + gapPx * 0.55f, b.x, b.y - gapPx * 0.55f, b.x, b.y)
                }
                val done = defeated(bosses[i])
                val open = unlockedB(bosses[i + 1])
                val c = if (done) (if (hard) Palette.red else Palette.gold) else Color(bosses[i + 1].theme)
                if (done || open) {
                    drawPath(path, c.copy(alpha = 0.18f), style = Stroke(26.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(path, c.copy(alpha = 0.35f), style = Stroke(12.dp.toPx(), cap = StrokeCap.Round))
                }
                drawPath(
                    path, if (done || open) c else Color(0x66A99BC4),
                    style = Stroke(
                        3.dp.toPx(), cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14.dp.toPx(), 12.dp.toPx()), -flow * 26.dp.toPx()),
                    ),
                )
            }
        }
        for ((i, b) in bosses.withIndex()) {
            val c = center(i)
            val defeated = defeated(b)
            val unlocked = unlockedB(b)
            val nodeW = 160.dp
            Column(
                Modifier
                    .absoluteOffset(
                        x = with(density) { c.x.toDp() } - nodeW / 2,
                        y = with(density) { c.y.toDp() } - nodeSize / 2,
                    )
                    .width(nodeW)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onTap(b, unlocked) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val theme = Color(b.theme)
                val ring = when {
                    defeated -> if (hard) Palette.red else Palette.gold
                    unlocked -> theme.copy(alpha = 0.5f + 0.5f * pulse)
                    else -> Color(0x55A99BC4)
                }
                val metal = when {
                    defeated -> if (hard) Palette.red else Palette.gold
                    unlocked -> theme
                    else -> Color(0xFF5A5470)
                }
                Box(
                    Modifier.size(if (b.isFinal) nodeSize + 10.dp else nodeSize)
                        .medallion(metal, glow = if (unlocked && !defeated) pulse else if (defeated) 0.35f else 0f)
                        .padding(7.dp).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(theme.copy(alpha = if (unlocked) 0.45f else 0.1f), Color(0xF00A0614))))
                        .border(if (unlocked && !defeated) 2.dp else 0.dp, ring, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    BossPortrait(b, Modifier.fillMaxSize().alpha(if (unlocked) 1f else 0.12f), zoom = 0.9f)
                    if (!unlocked) Text("🔒", fontSize = 30.sp)
                }
                Text(
                    if (unlocked) b.hebrewName else "???",
                    style = glowStyle(if (unlocked) theme else Palette.dim, 17, FontWeight.Bold),
                )
                if (defeated && hard) {
                    Text(tr(R.string.campaignscreens_defeated_in_hard_mode), color = Palette.red, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                } else if (defeated) {
                    Text(starText(profile.stars(b)), color = Palette.gold, fontSize = 18.sp, letterSpacing = 2.sp)
                } else {
                    Text(
                        when {
                            unlocked -> if (b.isFinal) tr(R.string.campaignscreens_the_chapter_s_last_fight) else tr(R.string.campaignscreens_next_boss_tap_to_fight)
                            else -> tr(R.string.campaignscreens_locked)
                        },
                        color = Palette.dim, fontSize = 12.sp, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** An animated procedural portrait of [boss] filling [modifier]. */
@Composable
fun BossPortrait(boss: Boss, modifier: Modifier, zoom: Float = 1f) {
    val t by rememberInfiniteTransition(label = "boss").animateFloat(
        0f, 600f, infiniteRepeatable(tween(600_000, easing = LinearEasing)), label = "t",
    )
    Canvas(modifier) {
        drawIntoCanvas { c ->
            val m = size.minDimension
            // The figures are about 200 * s tall; the dragon is about 340 * s wide.
            val s = m / (210f * BossArt.widthFactor(boss)) * zoom
            val cy = size.height / 2f + (if (boss == Boss.DRAGON) 18f else 8f) * s
            BossArt.portrait(c.nativeCanvas, boss, size.width / 2f, cy, s, t)
        }
    }
}

// ----------------------------------------------------------------------
// Boss intro
// ----------------------------------------------------------------------

@Composable
fun BossIntroScreen(profile: Profile, boss: Boss, hard: Boolean = false, onBack: () -> Unit, onLoadout: (() -> Unit)? = null, onFight: (BossDifficulty) -> Unit) {
    val theme = Color(boss.theme)
    val first = if (hard) !profile.hardDefeated(boss) else !profile.bossDefeated(boss)
    var cinematic by remember(boss) { mutableStateOf(boss.isMega) }
    LaunchedEffect(boss) { if (!boss.isMega) SoundEngine.play(if (boss.isFinal) Sfx.BIG_BOOM else Sfx.GONG, 0.7f) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(boss.robe).copy(alpha = 0.55f), Color(boss.chapter.skyTop), Palette.night)))) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(
                if (boss.isMega) tr(R.string.campaignscreens_chapter_x_mega_boss, boss.chapter.number)
                else tr(R.string.campaignscreens_chapter_x_boss_x_of_x, boss.chapter.number, boss.numberInChapter, Boss.BOSSES_PER_CHAPTER), onBack,
            )
            Column(Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BossPortrait(boss, Modifier.fillMaxWidth().height(if (boss.isFinal) 250.dp else 230.dp))
                Text(boss.hebrewName, style = glowStyle(theme, 40))
                Text(boss.title, color = Palette.dim, fontSize = 15.sp)
                if (hard) Text(tr(R.string.campaignscreens_hard_mode_2), style = glowStyle(Palette.red, 22))
                if (!first && !hard) Text(starText(profile.stars(boss)), color = Palette.gold, fontSize = 22.sp, letterSpacing = 3.sp)
                VerticalSpace(14.dp)
                Panel(Modifier.fillMaxWidth(), border = theme) {
                    Text(
                        "„${boss.introLine}“",
                        color = Palette.text, fontSize = 18.sp, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    )
                }
                VerticalSpace(12.dp)
                Panel(Modifier.fillMaxWidth()) {
                    Text(tr(R.string.bestiaryscreen_how_to_win), style = glowStyle(Palette.gold, 18).copy(textAlign = TextAlign.Start))
                    VerticalSpace(6.dp)
                    Text(boss.howTo, color = Palette.text, fontSize = 15.sp, lineHeight = 22.sp)
                    val temp = profile.equipped.filter { it.isClassic && it.unlockLevel in (profile.level + 1)..boss.spellLevel }
                    if (temp.isNotEmpty()) {
                        VerticalSpace(8.dp)
                        Text(
                            tr(R.string.campaignscreens_in_this_fight_you_can_also_use) + temp.joinToString(", ") { it.hebrewName },
                            color = Palette.cyan, fontSize = 14.sp,
                        )
                    }
                    VerticalSpace(8.dp)
                    Text(
                        tr(R.string.campaignscreens_win_with_at_least_60_hp_within) + ltr("${boss.parSeconds.toInt()}") + tr(R.string.campaignscreens_seconds),
                        color = Palette.dim, fontSize = 13.sp,
                    )
                }
                VerticalSpace(12.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val d = if (hard) BossDifficulty.HARD else BossDifficulty.NORMAL
                    IntroStat(tr(R.string.bestiaryscreen_hp), "❤ ${(boss.maxHp * d.hpK).toInt()}")
                    IntroStat(if (first) tr(R.string.campaignscreens_reward) else tr(R.string.campaignscreens_repeat_reward), ltr("+${boss.xpFor(first, d)} XP"))
                    if (boss.isFinal) IntroStat(tr(R.string.campaignscreens_title_2), boss.chapter.title)
                    boss.megaTitle?.let { IntroStat(tr(R.string.campaignscreens_title_2), it) }
                    if (boss.phases > 1) IntroStat(tr(R.string.bestiaryscreen_phases), "${boss.phases}")
                }
                if (hard && profile.upgrades.isEmpty) {
                    VerticalSpace(8.dp)
                    Text(tr(R.string.campaignscreens_hard_mode_is_built_for_upgraded_wiza),
                        color = Palette.cyan, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                val reward = Spell.unlockedBy(boss).filter { !profile.isUnlocked(it) }
                if (reward.isNotEmpty()) {
                    VerticalSpace(8.dp)
                    Text(tr(R.string.campaignscreens_winning_unlocks_the_spell) + reward.joinToString(", ") { it.hebrewName },
                        color = Palette.gold, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                val gearReward = if (profile.bossDefeated(boss)) emptyList() else com.spellcast.duel.game.Gear.rewardsOf(boss)
                if (gearReward.isNotEmpty()) {
                    VerticalSpace(4.dp)
                    Text(tr(R.string.campaignscreens_winning_adds_to_your_wardrobe) + gearReward.joinToString(", ") { it.second },
                        color = Palette.gold, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                VerticalSpace(12.dp)
                LoadoutQuickSwitch(profile, onLoadout)
                val missing = boss.keySpells.filter { it !in profile.equipped }
                if (missing.isNotEmpty()) {
                    Text(
                        tr(R.string.campaignscreens_very_useful_against_this_boss) + missing.joinToString(", ") { "${it.hebrewName} (${it.shapeName})" } +
                            (if (missing.size == 1) tr(R.string.campaignscreens_it_s_not_in_your_loadout) else tr(R.string.campaignscreens_they_re_not_in_your_loadout)),
                        color = Palette.ember, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().testTag("bossMissingSpells"),
                    )
                }
                Text(tr(R.string.campaignscreens_in_battle_you_only_use_the_7_spells), color = Palette.dim, fontSize = 12.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                VerticalSpace(18.dp)
                if (hard) {
                    Text(
                        tr(R.string.campaignscreens_the_boss_has) + ltr("+30%") + tr(R.string.campaignscreens_hp) + ltr("+25%") + tr(R.string.campaignscreens_damage_and_attacks_faster),
                        color = Palette.dim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    )
                    VerticalSpace(8.dp)
                }
                MagicButton(if (hard) tr(R.string.campaignscreens_fight_in_hard_mode) else tr(R.string.campaignscreens_fight), color = if (hard) Palette.red else theme) {
                    onFight(if (hard) BossDifficulty.HARD else BossDifficulty.NORMAL)
                }
                if (boss.isMega && !profile.bossDefeated(boss)) {
                    VerticalSpace(4.dp)
                    val gi = com.spellcast.duel.data.WizardColors.megaGlowIndex(boss)
                    Text(tr(R.string.campaignscreens_winning_unlocks_a_special_glow) + com.spellcast.duel.data.WizardColors.allGlowNames[gi],
                        color = Color(com.spellcast.duel.data.WizardColors.allGlows[gi]), fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                if (boss.isMega) {
                    VerticalSpace(10.dp)
                    Text(tr(R.string.campaignscreens_mega_boss) + ltr("${boss.phases}") + tr(R.string.campaignscreens_phases_new_abilities_in_each_one_onl),
                        color = Palette.red, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                if (!hard && !boss.isMega && profile.easyOffered(boss)) {
                    VerticalSpace(12.dp)
                    Text(
                        tr(R.string.campaignscreens_you_lost_x_times_in_a_row_you_can_tr, profile.lossStreak(boss)),
                        color = Palette.dim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    )
                    VerticalSpace(6.dp)
                    MagicButton(
                        tr(R.string.campaignscreens_easy_mode), color = Palette.green, height = 56.dp,
                        sub = tr(R.string.campaignscreens_the_boss_has_less_hp_and_damage_up_t),
                    ) { onFight(BossDifficulty.EASY) }
                }
                VerticalSpace(28.dp)
            }
        }
        if (cinematic) MegaIntroCinematic(boss) { cinematic = false }
    }
}

/** "המשך קרב": the fight kept with "שמור ויצא", where it stands, and a way to drop it. */
@Composable
private fun SavedFightCard(saved: com.spellcast.duel.game.FightSave.Summary, onContinue: () -> Unit) {
    val scope = rememberCoroutineScope()
    var discard by remember { mutableStateOf(false) }
    val theme = Color(saved.boss.theme)
    Panel(Modifier.padding(horizontal = 16.dp).fillMaxWidth().testTag("savedFight"), border = Palette.gold) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BossPortrait(saved.boss, Modifier.size(72.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    tr(R.string.fight_continue_sub, saved.boss.hebrewName, saved.difficulty.hebrew, ltr("${saved.phase}")),
                    color = theme, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                )
                HpLine(tr(R.string.fight_boss_hp), saved.bossHp, Palette.red)
                HpLine(tr(R.string.fight_my_hp), saved.myHp, Palette.green)
                Text(tr(R.string.fight_fight_time, rushTime(saved.fightTime.roundToInt())), color = Palette.dim, fontSize = 11.sp)
            }
        }
        VerticalSpace(6.dp)
        if (discard) {
            Text(tr(R.string.fight_discard_confirm, saved.boss.hebrewName), color = Palette.text, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            VerticalSpace(6.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MagicButton(tr(R.string.fight_discard_yes), color = Palette.red, height = 46.dp, modifier = Modifier.weight(1f).testTag("discardYes")) {
                    discard = false
                    scope.launch { AppGraph.repo.clearSavedFight() }
                }
                MagicButton(tr(R.string.fight_cancel), color = Palette.violet, height = 46.dp, modifier = Modifier.weight(1f)) { discard = false }
            }
        } else {
            MagicButton(
                tr(R.string.fight_continue), color = Palette.gold, height = 58.dp, sub = tr(R.string.fight_resume_note),
                modifier = Modifier.testTag("continueFight"), onClick = onContinue,
            )
            Text(
                tr(R.string.fight_discard), color = Palette.dim, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable { discard = true }.padding(6.dp).testTag("discardFight"),
            )
        }
    }
}

@Composable
private fun HpLine(label: String, frac: Float, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Palette.dim, fontSize = 11.sp, modifier = Modifier.width(64.dp), maxLines = 1)
        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x55000000))) {
            Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
        }
        Spacer(Modifier.width(6.dp))
        Text(ltr("${(frac * 100).roundToInt()}%"), color = Palette.text, fontSize = 11.sp)
    }
}

@Composable
private fun IntroStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Palette.cyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(label, color = Palette.dim, fontSize = 12.sp)
    }
}

// ----------------------------------------------------------------------
// Boss fight
// ----------------------------------------------------------------------

@Composable
fun BossFightScreen(
    profile: Profile, boss: Boss, difficulty: BossDifficulty,
    onExit: () -> Unit, onRetryEasy: () -> Unit, resume: String? = null,
) {
    val context = LocalContext.current
    val casting = remember { CastingSetup(HandTracker(context), profile.inputMode) }
    casting.mode = profile.inputMode
    val engine = remember {
        DuelEngine(
            Wizard(profile.name, profile.robeColor, profile.glowColor, profile.level, profile.gear, profile.spellPalette),
            Wizard(boss.hebrewName, boss.robe, boss.glow, 10),
        ).also { it.me.upgrades = profile.upgrades }
    }
    // A fight kept with "שמור ויצא" goes on where it stopped (after the countdown).
    val brain = remember { BossBrain(engine, boss, difficulty).also { b -> resume?.let { com.spellcast.duel.game.FightSave.restore(it, engine, b) } } }
    val scene = remember { duelScene(context, engine, brain, casting, profile, null, spellLevel = max(profile.level, boss.spellLevel), arena = com.spellcast.duel.game.Arena.forBoss(boss)) }
    scene.debug = profile.debug
    var paused by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (engine.phase.value != Phase.OVER) { paused = true; engine.paused = true }
    }
    if (boss.isMega) MegaMusic(engine, brain)
    DuelFrame(engine, scene, casting) {
        ReportMatch(engine) { won, sec -> MatchReport.of(MatchMode.BOSS, won, engine.me.hp / engine.me.maxHp, sec, scene.stats) }
        BossResults(engine, brain, profile, onRetry = { brain.reset(); engine.restart() }, onRetryEasy = onRetryEasy, onExit = onExit)
        val phase by engine.phase.collectAsState()
        if (!paused && phase != Phase.OVER) PauseButton { paused = true; engine.paused = true }
        if (paused) BossPauseOverlay(
            profile, engine, brain,
            onResume = { paused = false; engine.paused = false },
            onRetreat = onExit,
            onSaved = onExit,
        )
    }
}

/**
 * The boss fight's pause: go on, "שמור ויצא" (keeps the whole fight to finish later, with a
 * warning before it replaces another saved fight) or "פרוש" (ends the fight without saving it).
 */
@Composable
internal fun BossPauseOverlay(
    profile: Profile, engine: DuelEngine, brain: BossBrain,
    onResume: () -> Unit, onRetreat: () -> Unit, onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val phase by engine.phase.collectAsState()
    val canSave = phase == Phase.FIGHT || phase == Phase.COUNTDOWN
    fun save() {
        if (saving) return
        saving = true
        val json = com.spellcast.duel.game.FightSave.capture(engine, brain)
        scope.launch {
            AppGraph.repo.saveFight(json)
            SoundEngine.play(Sfx.CLICK, 0.7f)
            onSaved()
        }
    }
    Box(Modifier.fillMaxSize().background(Color(0xC005020C)).testTag("bossPause"), contentAlignment = Alignment.Center) {
        Panel(Modifier.padding(24.dp).fillMaxWidth(), border = Palette.cyan) {
            val old = profile.savedFight
            if (confirm && old != null) {
                Text(tr(R.string.fight_overwrite_title), style = glowStyle(Palette.gold, 24), modifier = Modifier.fillMaxWidth())
                VerticalSpace(10.dp)
                Text(
                    tr(R.string.fight_overwrite_body, old.boss.hebrewName, ltr("${(old.bossHp * 100).roundToInt()}%")),
                    color = Palette.text, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                VerticalSpace(14.dp)
                MagicButton(tr(R.string.fight_overwrite_yes), color = Palette.gold, height = 54.dp, modifier = Modifier.testTag("confirmOverwrite")) { save() }
                VerticalSpace(8.dp)
                MagicButton(tr(R.string.fight_cancel), color = Palette.violet, height = 48.dp) { confirm = false }
            } else {
                Text(tr(R.string.duelscreens_game_paused), style = glowStyle(Palette.cyan, 30), modifier = Modifier.fillMaxWidth())
                VerticalSpace(18.dp)
                MagicButton(tr(R.string.duelscreens_resume), color = Palette.cyan, onClick = onResume)
                VerticalSpace(10.dp)
                MagicButton(
                    tr(R.string.fight_save_exit), color = Palette.gold, height = 54.dp, enabled = canSave,
                    sub = if (canSave) null else tr(R.string.fight_cant_save_now),
                    modifier = Modifier.testTag("saveExit"),
                ) { if (old != null) confirm = true else save() }
                VerticalSpace(10.dp)
                MagicButton(tr(R.string.fight_retreat), color = Palette.violet, height = 50.dp, modifier = Modifier.testTag("retreat"), onClick = onRetreat)
                VerticalSpace(8.dp)
                Text(tr(R.string.fight_save_note), color = Palette.dim, fontSize = 12.sp, lineHeight = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** Victory / defeat after a boss: stars, XP, campaign progress and chapter titles. */
@Composable
private fun BossResults(
    engine: DuelEngine, brain: BossBrain, profile: Profile,
    onRetry: () -> Unit, onRetryEasy: () -> Unit, onExit: () -> Unit,
) {
    val boss = brain.boss
    val phase by engine.phase.collectAsState()
    val winner by engine.winner.collectAsState()
    var recorded by remember { mutableStateOf(false) }
    var record by remember { mutableStateOf<com.spellcast.duel.data.ProfileRepository.BossRecord?>(null) }
    var xp by remember { mutableStateOf(0) }
    var coins by remember { mutableStateOf(0) }
    var levelUp by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(phase) {
        if (phase == Phase.COUNTDOWN) { recorded = false; record = null; levelUp = null; coins = 0 }
        if (phase == Phase.OVER && !recorded) {
            recorded = true
            val won = winner == Side.ME
            AppGraph.repo.recordResult(won)
            val stars = if (won) boss.stars(engine.me.hp / engine.me.maxHp, brain.fightTime, brain.difficulty) else 0
            val hard = brain.difficulty == BossDifficulty.HARD
            val r = AppGraph.repo.recordBossFight(boss, won, stars, hard)
            record = r
            xp = if (!won) Boss.XP_LOSS else boss.xpFor(if (hard) r.hardFirst else r.firstClear, brain.difficulty) +
                (if (r.newThreeStars) Boss.XP_THREE_STARS else 0)
            if (won) {
                coins = com.spellcast.duel.game.Coins.forBoss(boss, if (hard && !boss.isMega) r.hardFirst else r.firstClear, stars, r.newThreeStars, brain.difficulty)
                AppGraph.repo.addCoins(coins)
            }
            val (before, after) = AppGraph.repo.addXp(xp)
            if (after > before) { levelUp = after; SoundEngine.play(Sfx.LEVEL_UP) }
        }
    }
    if (phase != Phase.OVER) return
    val won = winner == Side.ME
    val r = record
    val hard = brain.difficulty == BossDifficulty.HARD
    val chapterDone = if (hard) null else r?.chapterDone
    val theme = Color(boss.theme)
    Box(Modifier.fillMaxSize().background(Color(if (chapterDone != null) 0x5005020C else 0xB005020C)), contentAlignment = Alignment.Center) {
        Panel(Modifier.padding(24.dp).fillMaxWidth().verticalScroll(rememberScrollState()), border = if (won) Palette.gold else Palette.red) {
            if (won && hard && r?.hardDone == true) {
                ResultHeader(tr(R.string.campaignscreens_legendary_victory), ResultMood.LEGEND)
                val all = boss.ordinal == Boss.campaign.lastIndex
                Text(
                    if (all) tr(R.string.campaignscreens_you_finished_all) + ltr("${Boss.campaign.size}") + tr(R.string.campaignscreens_bosses_in_hard_mode) else tr(R.string.campaignscreens_you_finished_the_classic_journey_in),
                    color = Palette.text, fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                VerticalSpace(10.dp)
                Text(tr(R.string.bossrushscreen_you_earned_the_title), color = Palette.dim, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                if (all) Text("👑 $HARD_FULL_TITLE 👑", style = glowStyle(Palette.gold, 32), modifier = Modifier.fillMaxWidth())
                else Text("💀 $HARD_TITLE 💀", style = glowStyle(Palette.red, 32), modifier = Modifier.fillMaxWidth())
            } else if (won && chapterDone != null) {
                ResultHeader(tr(R.string.campaignscreens_legendary_victory), ResultMood.LEGEND)
                Text(tr(R.string.bossrushscreen_x_defeated, boss.hebrewName), color = Palette.text, fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Text(tr(R.string.campaignscreens_you_finished_x, chapterDone.hebrewName), color = Color(chapterDone.theme), fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                VerticalSpace(10.dp)
                Text(tr(R.string.bossrushscreen_you_earned_the_title), color = Palette.dim, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Text("${chapterDone.emoji} ${chapterDone.title} ${chapterDone.emoji}", style = glowStyle(Palette.ember, 32), modifier = Modifier.fillMaxWidth())
            } else {
                ResultHeader(if (won) tr(R.string.campaignscreens_victory) else tr(R.string.campaignscreens_defeat), if (won) ResultMood.WIN else ResultMood.LOSS, 44)
                Text(
                    if (won) tr(R.string.bossrushscreen_x_defeated, boss.hebrewName) else tr(R.string.campaignscreens_x_won_this_time, boss.hebrewName),
                    color = Palette.text, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
            }
            if (won && r != null) {
                VerticalSpace(8.dp)
                if (hard) {
                    Text(tr(R.string.campaignscreens_defeated_in_hard_mode), style = glowStyle(Palette.red, 20), modifier = Modifier.fillMaxWidth())
                } else StarRow(r.stars)
                if (brain.difficulty == BossDifficulty.EASY) {
                    Text(tr(R.string.campaignscreens_in_easy_mode_you_can_get_up_to_2_sta), color = Palette.dim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                if (r.newThreeStars) {
                    Text(tr(R.string.campaignscreens_three_stars) + ltr("+${Boss.XP_THREE_STARS} XP") + tr(R.string.campaignscreens_bonus), style = glowStyle(Palette.gold, 16, FontWeight.Bold), modifier = Modifier.fillMaxWidth())
                }
            }
            VerticalSpace(10.dp)
            if (recorded) Text(ltr("+$xp XP"), style = glowStyle(Palette.cyan, 26), modifier = Modifier.fillMaxWidth())
            if (recorded && coins > 0) CoinAmount(coins, Modifier.fillMaxWidth().testTag("coinsEarned"))
            levelUp?.let { lvl ->
                Text(tr(R.string.bossrushscreen_you_reached_level_x, lvl), style = glowStyle(Palette.gold, 22), modifier = Modifier.fillMaxWidth())
            }
            if (won && !hard && r?.firstClear == true && boss.ordinal == Boss.CLASSIC_COUNT - 1) {
                VerticalSpace(6.dp)
                Text(tr(R.string.campaignscreens_you_completed_the_classic_wizard_s_j), style = glowStyle(Palette.gold, 20, FontWeight.Bold), modifier = Modifier.fillMaxWidth())
                Text(tr(R.string.campaignscreens_unlocked_hard_mode_and_boss_rush), style = glowStyle(Palette.ember, 17, FontWeight.Bold), modifier = Modifier.fillMaxWidth())
            }
            if (won && !hard && r?.firstClear == true && boss.ordinal == Boss.campaign.lastIndex) {
                VerticalSpace(6.dp)
                Text(tr(R.string.campaignscreens_you_completed_the_whole_wizard_s_jou) + ltr("${Boss.campaign.size}") + tr(R.string.campaignscreens_bosses_3), style = glowStyle(Palette.gold, 20, FontWeight.Bold), modifier = Modifier.fillMaxWidth())
            }
            if (won && !hard && r?.firstClear == true) {
                val gearReward = com.spellcast.duel.game.Gear.rewardsOf(boss)
                if (gearReward.isNotEmpty()) {
                    VerticalSpace(6.dp)
                    Text(tr(R.string.campaignscreens_new_in_your_wardrobe) + gearReward.joinToString(", ") { it.second },
                        style = glowStyle(Palette.gold, 17, FontWeight.Bold), modifier = Modifier.fillMaxWidth())
                }
            }
            if (won && boss.isMega && r?.firstClear == true) {
                VerticalSpace(6.dp)
                Text(tr(R.string.campaignscreens_you_defeated_a_mega_boss), style = glowStyle(Palette.red, 22, FontWeight.Bold), modifier = Modifier.fillMaxWidth())
                boss.megaTitle?.let {
                    Text(tr(R.string.campaignscreens_new_title_x, it), style = glowStyle(Palette.gold, 18, FontWeight.Bold), modifier = Modifier.fillMaxWidth())
                }
                val gi = com.spellcast.duel.data.WizardColors.megaGlowIndex(boss)
                Text(tr(R.string.campaignscreens_new_glow_below) + com.spellcast.duel.data.WizardColors.allGlowNames[gi],
                    style = glowStyle(Color(com.spellcast.duel.data.WizardColors.allGlows[gi]), 17, FontWeight.Bold), modifier = Modifier.fillMaxWidth())
                if (Boss.megas.all { it == boss || profile.bossDefeated(it) }) {
                    VerticalSpace(6.dp)
                    Text(tr(R.string.campaignscreens_achievement) + Boss.MEGA_SLAYER_TITLE + "!", style = glowStyle(Palette.gold, 24, FontWeight.Bold), modifier = Modifier.fillMaxWidth())
                    Text(tr(R.string.campaignscreens_you_defeated_all) + ltr("${Boss.megas.size}") + tr(R.string.campaignscreens_mega_bosses), color = Palette.text, fontSize = 15.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
            if (won && !boss.isMega && (if (hard) r?.hardFirst == true else r?.firstClear == true)) {
                val next = Boss.campaign.getOrNull(boss.ordinal + 1)
                if (next != null) {
                    VerticalSpace(6.dp)
                    val msg = if (next.chapter != boss.chapter) tr(R.string.campaignscreens_new_chapter_unlocked_x, next.chapter.hebrewName) else tr(R.string.campaignscreens_new_boss_unlocked_x, next.hebrewName)
                    Text(msg, style = glowStyle(Color(next.theme), 18, FontWeight.Bold), modifier = Modifier.fillMaxWidth())
                }
            }
            if (!won) {
                VerticalSpace(8.dp)
                Text(tr(R.string.campaignscreens_tip) + boss.howTo, color = Palette.dim, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            VerticalSpace(18.dp)
            if (won) {
                MagicButton(tr(R.string.campaignscreens_continue_the_journey), color = theme, onClick = onExit)
                VerticalSpace(10.dp)
                MagicButton(tr(R.string.campaignscreens_rematch), color = Palette.violet, height = 52.dp, onClick = onRetry)
            } else {
                MagicButton(tr(R.string.campaignscreens_try_again), color = Palette.ember, onClick = onRetry)
                if (brain.difficulty == BossDifficulty.NORMAL && !boss.isMega && (r?.lossStreak ?: 0) >= Boss.EASY_AFTER_LOSSES) {
                    VerticalSpace(10.dp)
                    MagicButton(tr(R.string.campaignscreens_try_easy_mode), color = Palette.green, height = 52.dp, sub = tr(R.string.campaignscreens_less_hp_for_the_boss_up_to_2_stars), onClick = onRetryEasy)
                }
                VerticalSpace(10.dp)
                MagicButton(tr(R.string.bossrushscreen_back_to_the_map), color = Palette.violet, height = 52.dp, onClick = onExit)
            }
        }
    }
}

/** Three stars that pop in one after the other. */
@Composable
private fun StarRow(n: Int) {
    var shown by remember { mutableStateOf(0) }
    LaunchedEffect(n) {
        shown = 0
        for (i in 1..3) {
            kotlinx.coroutines.delay(350)
            shown = i
            if (i <= n) SoundEngine.play(Sfx.TICK, 0.8f, 1f + i * 0.2f)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        for (i in 1..3) {
            val on = i <= n && i <= shown
            Text(
                if (i <= n) "★" else "☆",
                style = glowStyle(if (on) Palette.gold else Palette.dim.copy(alpha = 0.5f), if (on) 44 else 36),
                modifier = Modifier.padding(horizontal = 4.dp).alpha(if (i <= shown) 1f else 0.25f),
            )
        }
    }
}

/** The war drums of a mega boss fight: they build with every phase and stop when the fight ends. */
@Composable
fun MegaMusic(engine: DuelEngine, brain: BossBrain) {
    androidx.compose.runtime.DisposableEffect(brain) { onDispose { SoundEngine.setIntensity(0f) } }
    LaunchedEffect(brain) {
        while (true) {
            val phases = brain.boss.phases.coerceAtLeast(2)
            val level = if (engine.phase.value == Phase.OVER || engine.paused) 0f
            else 0.25f + 0.75f * (brain.phase - 1) / (phases - 1f)
            SoundEngine.setIntensity(level)
            kotlinx.coroutines.delay(300)
        }
    }
}
