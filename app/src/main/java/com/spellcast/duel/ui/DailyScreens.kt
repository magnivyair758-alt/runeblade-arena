package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Profile
import com.spellcast.duel.data.ProfileRepository
import com.spellcast.duel.data.WizardColors
import com.spellcast.duel.game.ChallengeGoal
import com.spellcast.duel.game.DailyChallenge
import com.spellcast.duel.game.DuelEngine
import com.spellcast.duel.game.MatchReport
import com.spellcast.duel.game.Phase
import java.time.LocalDate
import java.time.LocalDateTime

/** Today as a local epoch day (the challenge changes at local midnight). */
fun today(): Long = LocalDate.now().toEpochDay()

// ----------------------------------------------------------------------
// Menu entry
// ----------------------------------------------------------------------

/** The menu button: today's challenge, the streak flame and a glowing badge while it isn't done. */
@Composable
fun DailyMenuButton(profile: Profile, onClick: () -> Unit) {
    val day = today()
    LaunchedEffect(day) { AppGraph.repo.ensureDaily(day) }
    val c = profile.daily(day)
    val done = profile.dailyDone(day)
    val streak = profile.streakNow(day)
    Box {
        MagicButton(
            (if (streak > 0) "🔥 " + ltr("$streak") + " · " else "") + tr(R.string.dailyscreens_daily_challenge),
            sub = if (done) tr(R.string.dailyscreens_done_today_come_back_tomorrow) else c?.text ?: tr(R.string.dailyscreens_a_new_challenge_awaits),
            color = Palette.ember,
            onClick = onClick,
        )
        if (!done) {
            val pulse by rememberInfiniteTransition(label = "badge").animateFloat(
                0.85f, 1.2f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "p",
            )
            Box(
                Modifier.align(Alignment.TopStart).offset(x = (-4).dp, y = (-4).dp).scale(pulse)
                    .size(26.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFFFFE08A), Color(0xFFFF5A1F))))
                    .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text("!", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp) }
        }
    }
}

// ----------------------------------------------------------------------
// The daily challenge screen
// ----------------------------------------------------------------------

@Composable
fun DailyScreen(profile: Profile, onBack: () -> Unit, onLoadout: (() -> Unit)? = null, onPlay: (ChallengeGoal) -> Unit) {
    val day = today()
    LaunchedEffect(day) { AppGraph.repo.ensureDaily(day) }
    val c = profile.daily(day)
    val done = profile.dailyDone(day)
    val streak = profile.streakNow(day)
    FullScreenBox {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(tr(R.string.dailyscreens_daily_challenge), onBack, help = "daily", emblem = EmblemKind.DAILY, tint = SectionTint.daily)
            Column(Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Flame(streak)
                Text(
                    if (streak > 0) ltr("$streak") + (if (streak == 1) tr(R.string.dailyscreens_day_streak) else tr(R.string.dailyscreens_day_streak_2)) else tr(R.string.dailyscreens_start_a_streak_today),
                    style = glowStyle(if (streak > 0) Palette.ember else Palette.dim, 26),
                )
                if (profile.dailyBestStreak > 0) Text(tr(R.string.dailyscreens_longest_streak) + ltr("${profile.dailyBestStreak}"), color = Palette.dim, fontSize = 13.sp)
                VerticalSpace(14.dp)
                Panel(Modifier.fillMaxWidth(), border = if (done) Palette.green else Palette.ember) {
                    val d = LocalDate.ofEpochDay(day)
                    Text(tr(R.string.dailyscreens_the_challenge_of) + ltr("${d.dayOfMonth}.${d.monthValue}.${d.year}"), color = Palette.dim, fontSize = 13.sp)
                    VerticalSpace(4.dp)
                    Text(c?.text ?: "...", color = Palette.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp)
                    VerticalSpace(10.dp)
                    if (c != null) {
                        val p = if (done) c.goal else profile.dailyProgress.coerceAtMost(c.goal)
                        ChallengeBar(p.toFloat() / c.goal, done)
                        VerticalSpace(4.dp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (c.kind.cumulative) tr(R.string.dailyscreens_adds_up_over_the_day) else tr(R.string.dailyscreens_in_one_fight), color = Palette.dim, fontSize = 12.sp)
                            Text(ltr("${"%,d".format(p)}/${"%,d".format(c.goal)}"), color = Palette.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        VerticalSpace(10.dp)
                        Text(
                            tr(R.string.dailyscreens_reward) + ltr("+${c.xp} XP") + if (c.cosmetic) tr(R.string.dailyscreens_a_special_wizard_color) else "",
                            color = Palette.gold, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                    if (done) {
                        VerticalSpace(8.dp)
                        Text(tr(R.string.dailyscreens_done_new_challenge_in) + untilMidnight(), color = Palette.green, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                VerticalSpace(16.dp)
                if (!done && c != null) {
                    val need = c.kind.needs
                    if (need != null && need !in profile.equipped) {
                        Text(
                            tr(R.string.dailyscreens_the_challenge_needs_x_x_it_s_not_in, need.hebrewName, need.shapeName),
                            color = Palette.ember, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        )
                        VerticalSpace(6.dp)
                        LoadoutQuickSwitch(profile, onLoadout)
                        VerticalSpace(10.dp)
                    }
                    MagicButton(
                        tr(R.string.dailyscreens_play_now), color = Palette.ember,
                        sub = when (c.kind.goal) {
                            ChallengeGoal.SURVIVAL -> tr(R.string.dailyscreens_to_survival)
                            ChallengeGoal.CAMPAIGN -> tr(R.string.dailyscreens_to_the_wizard_s_journey)
                            ChallengeGoal.AI -> tr(R.string.dailyscreens_to_a_fight_vs_computer)
                            ChallengeGoal.ANY -> tr(R.string.dailyscreens_every_fight_counts_computer_bosses_o)
                        },
                    ) { onPlay(c.kind.goal) }
                    VerticalSpace(16.dp)
                }
                Panel(Modifier.fillMaxWidth()) {
                    Text(tr(R.string.dailyscreens_streak_rewards), style = glowStyle(Palette.gold, 18).copy(textAlign = TextAlign.Start))
                    VerticalSpace(6.dp)
                    for ((days, xp) in DailyChallenge.MILESTONES) {
                        val reached = profile.dailyBestStreak >= days
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (reached) "✅" else "🔥", fontSize = 18.sp)
                            Text(
                                "  " + ltr("$days") + tr(R.string.dailyscreens_day_streak_2),
                                color = if (reached) Palette.green else Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(ltr("+$xp XP") + " 🎁", color = Palette.gold, fontSize = 14.sp)
                        }
                    }
                    VerticalSpace(6.dp)
                    Text(
                        tr(R.string.dailyscreens_special_colors_unlocked) + ltr("${profile.cosmetics.size}/${WizardColors.unlockOrder.size}") + tr(R.string.dailyscreens_choose_them_in_your_profile),
                        color = Palette.dim, fontSize = 13.sp,
                    )
                }
                VerticalSpace(28.dp)
            }
        }
    }
}

private fun untilMidnight(): String {
    val now = LocalDateTime.now()
    val mins = java.time.Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMinutes()
    return ltr("%d:%02d".format(mins / 60, mins % 60)) + tr(R.string.dailyscreens_hours)
}

@Composable
private fun Flame(streak: Int) {
    val t by rememberInfiniteTransition(label = "flame").animateFloat(0.9f, 1.12f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "f")
    Text("🔥", fontSize = 64.sp, modifier = Modifier.scale(if (streak > 0) t else 1f).alpha(if (streak > 0) 1f else 0.35f))
}

@Composable
private fun ChallengeBar(frac: Float, done: Boolean) {
    Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x55000000))) {
        Box(
            Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).height(16.dp).clip(RoundedCornerShape(8.dp))
                .background(Brush.horizontalGradient(if (done) listOf(Palette.green, Color(0xFFB6FF7A)) else listOf(Palette.ember, Palette.gold)))
        )
    }
}

// ----------------------------------------------------------------------
// Banner over any screen when a match moves the challenge
// ----------------------------------------------------------------------

@Composable
fun DailyToast() {
    var shown by remember { mutableStateOf<ProfileRepository.DailyOutcome?>(null) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        AppGraph.dailyEvents.collect { o ->
            shown = o
            visible = true
            if (o.completed) SoundEngine.play(Sfx.LEVEL_UP)
            kotlinx.coroutines.delay(if (o.completed) 5000 else 3000)
            visible = false
            kotlinx.coroutines.delay(400)
        }
    }
    Box(Modifier.fillMaxSize().padding(top = 80.dp, start = 16.dp, end = 16.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(visible, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
            val o = shown ?: return@AnimatedVisibility
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xF0201030))
                    .border(2.dp, if (o.completed) Palette.gold else Palette.ember, RoundedCornerShape(18.dp)).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (o.completed) {
                    Text(tr(R.string.dailyscreens_daily_challenge_complete), style = glowStyle(Palette.gold, 20))
                    Text(ltr("+${o.xp} XP") + " · " + ltr("${o.streak}") + tr(R.string.dailyscreens_day_streak_2), color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    if (o.coins > 0) CoinAmount(o.coins, size = 16)
                    o.milestone?.let { Text(tr(R.string.dailyscreens_streak_bonus_of) + ltr("$it") + tr(R.string.dailyscreens_days), color = Palette.ember, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                    for (id in o.cosmetics) Text(tr(R.string.dailyscreens_unlocked) + WizardColors.cosmeticName(id), color = Palette.cyan, fontSize = 14.sp)
                } else {
                    Text(tr(R.string.dailyscreens_daily_challenge_2) + ltr("${"%,d".format(o.after)}/${"%,d".format(o.challenge.goal)}"), color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(o.challenge.text, color = Palette.dim, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// Reporting finished matches
// ----------------------------------------------------------------------

/** Reports each finished match of [engine] once (again after a rematch). */
@Composable
fun ReportMatch(engine: DuelEngine, build: (won: Boolean, seconds: Float) -> MatchReport) {
    val phase by engine.phase.collectAsState()
    var start by remember(engine) { mutableFloatStateOf(engine.time) }
    var sent by remember(engine) { mutableStateOf(false) }
    LaunchedEffect(phase) {
        when (phase) {
            Phase.COUNTDOWN -> sent = false
            Phase.FIGHT -> if (!sent) start = engine.time
            Phase.OVER -> if (!sent) {
                sent = true
                val won = engine.winner.value == com.spellcast.duel.game.Side.ME
                AppGraph.report(build(won, (engine.time - start - engine.koSeconds).coerceAtLeast(0f)))
            }
            else -> Unit
        }
    }
}
