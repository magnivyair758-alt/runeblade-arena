package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import com.spellcast.duel.game.MatchMode
import com.spellcast.duel.game.MatchReport
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.spellcast.duel.data.RUSH_FULL_TITLE
import com.spellcast.duel.data.RUSH_TITLE
import com.spellcast.duel.game.Boss
import com.spellcast.duel.game.BossBrain
import com.spellcast.duel.game.BossDifficulty
import com.spellcast.duel.game.CastingSetup
import com.spellcast.duel.game.DuelEngine
import com.spellcast.duel.game.Phase
import com.spellcast.duel.game.Side
import com.spellcast.duel.game.Wizard
import com.spellcast.duel.input.HandTracker
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/**
 * Boss Rush: every boss beaten in the campaign, in a row, with one HP bar ([short]: only the
 * chapter finals). The player's HP carries over from fight to fight, with a partial heal
 * ([Boss.RUSH_HEAL]) between them.
 */
@Composable
fun BossRushScreen(profile: Profile, short: Boolean, onExit: () -> Unit, mega: Boolean = false) {
    val context = LocalContext.current
    val casting = remember { CastingSetup(HandTracker(context), profile.inputMode) }
    casting.mode = profile.inputMode
    // Fixed for the whole visit, so a profile update mid-run can't change the list.
    val bosses = remember {
        (if (mega) profile.rushMegaBosses else if (short) profile.rushShortBosses else profile.rushBosses).ifEmpty { listOf(Boss.campaign.first()) }
    }
    var run by remember { mutableIntStateOf(0) }
    var index by remember { mutableIntStateOf(0) }
    var carriedHp by remember { mutableFloatStateOf(DuelEngine.MAX_HP) }
    var totalTime by remember { mutableFloatStateOf(0f) }
    var paused by remember { mutableStateOf(false) }

    val boss = bosses[index]
    val engine = remember(run, index) {
        DuelEngine(
            Wizard(profile.name, profile.robeColor, profile.glowColor, profile.level, profile.gear, profile.spellPalette),
            Wizard(boss.hebrewName, boss.robe, boss.glow, 10),
        ).also { it.me.hp = carriedHp; it.me.ghostHp = carriedHp; it.me.upgrades = profile.upgrades }
    }
    val brain = remember(run, index) { BossBrain(engine, boss, BossDifficulty.RUSH) }
    val scene = remember(run, index) {
        duelScene(context, engine, brain, casting, profile, null, spellLevel = max(profile.level, bosses.maxOf { it.spellLevel }), arena = com.spellcast.duel.game.Arena.forBoss(boss))
    }
    scene.debug = profile.debug
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (engine.phase.value != Phase.OVER) { paused = true; engine.paused = true }
    }
    if (boss.isMega) MegaMusic(engine, brain)
    DuelFrame(engine, scene, casting) {
        ReportMatch(engine) { won, sec -> MatchReport.of(MatchMode.BOSS, won, engine.me.hp / engine.me.maxHp, sec, scene.stats) }
        RushTopBar(index, bosses.size, short, mega)
        RushResults(
            engine, brain, profile, bosses, short, mega, index, totalTime,
            onNext = { hp, t ->
                totalTime = t
                carriedHp = hp
                index += 1
            },
            onRestart = {
                totalTime = 0f
                carriedHp = DuelEngine.MAX_HP
                index = 0
                run += 1
            },
            onExit = onExit,
        )
        val phase by engine.phase.collectAsState()
        if (!paused && phase != Phase.OVER) PauseButton { paused = true; engine.paused = true }
        if (paused) {
            PauseOverlay(
                onResume = { paused = false; engine.paused = false },
                onExit = onExit, title = tr(R.string.bossrushscreen_boss_rush_paused), exitLabel = tr(R.string.bossrushscreen_quit_the_run_will_be_lost),
            )
        }
    }
}

/** "Boss 7 / 30" at the top of the arena. */
@Composable
private fun RushTopBar(index: Int, total: Int, short: Boolean, mega: Boolean) {
    Box(Modifier.fillMaxSize().padding(top = 86.dp), contentAlignment = Alignment.TopCenter) {
        Text(
            (if (mega) tr(R.string.bossrushscreen_clash_of_giants) else if (short) tr(R.string.bossrushscreen_short_boss_rush) else tr(R.string.bossrushscreen_boss_rush)) + ltr("${index + 1}/$total"),
            color = Palette.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.background(Color(0x66000000), androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

/** Between fights: heal and move on. After a loss or the last boss: the run's summary. */
@Composable
private fun RushResults(
    engine: DuelEngine, brain: BossBrain, profile: Profile, bosses: List<Boss>, short: Boolean, mega: Boolean, index: Int, timeBefore: Float,
    onNext: (hp: Float, time: Float) -> Unit, onRestart: () -> Unit, onExit: () -> Unit,
) {
    val phase by engine.phase.collectAsState()
    val winner by engine.winner.collectAsState()
    var done by remember(engine) { mutableStateOf(false) }
    var xp by remember(engine) { mutableIntStateOf(0) }
    var coins by remember(engine) { mutableIntStateOf(0) }
    var newRecord by remember(engine) { mutableStateOf(false) }
    var levelUp by remember(engine) { mutableStateOf<Int?>(null) }
    val won = winner == Side.ME
    val total = bosses.size
    val last = index == total - 1
    val runOver = phase == Phase.OVER && (!won || last)
    val time = timeBefore + brain.fightTime
    val defeated = if (won) index + 1 else index
    LaunchedEffect(phase) {
        if (phase == Phase.OVER && won) SoundEngine.play(Sfx.TICK, 0.8f, 1.3f)
        if (runOver && !done) {
            done = true
            AppGraph.repo.recordResult(won)
            newRecord = AppGraph.repo.recordRush(defeated, total, time.toInt(), short, mega)
            xp = rushXp(defeated, won && last, short, mega)
            coins = com.spellcast.duel.game.Coins.forRush(defeated, won && last, short, mega)
            if (coins > 0) AppGraph.repo.addCoins(coins)
            val (before, after) = AppGraph.repo.addXp(xp)
            if (after > before) { levelUp = after; SoundEngine.play(Sfx.LEVEL_UP) }
        }
    }
    if (phase != Phase.OVER) return
    val boss = brain.boss
    Box(Modifier.fillMaxSize().background(Color(0xB005020C)), contentAlignment = Alignment.Center) {
        Panel(
            Modifier.padding(24.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
            border = if (won) Palette.gold else Palette.red,
        ) {
            if (!runOver) {
                // Interlude: heal and meet the next boss.
                val healK = if (mega) Boss.MEGA_RUSH_HEAL else Boss.RUSH_HEAL
                val heal = engine.me.maxHp * healK
                val hpNext = min(engine.me.maxHp, engine.me.hp + heal)
                val next = bosses[index + 1]
                Text(tr(R.string.bossrushscreen_x_defeated, boss.hebrewName), style = glowStyle(Palette.gold, 32), modifier = Modifier.fillMaxWidth())
                Text(
                    tr(R.string.bossrushscreen_boss) + ltr("${index + 1}/$total") + tr(R.string.bossrushscreen_time) + rushTime(time.toInt()),
                    color = Palette.dim, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                VerticalSpace(10.dp)
                Text(
                    "❤ " + ltr("${engine.me.hp.toInt()} → ${hpNext.toInt()}") + tr(R.string.bossrushscreen_heal) + ltr("+${(healK * 100).toInt()}%") + ")",
                    style = glowStyle(Palette.green, 20), modifier = Modifier.fillMaxWidth(),
                )
                if (next.chapter != boss.chapter) {
                    VerticalSpace(6.dp)
                    Text(next.chapter.hebrewName, style = glowStyle(Color(next.chapter.theme), 18), modifier = Modifier.fillMaxWidth())
                }
                VerticalSpace(6.dp)
                Text(tr(R.string.bossrushscreen_next_up_x, next.hebrewName), color = Color(next.theme), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Text(next.title, color = Palette.dim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                VerticalSpace(16.dp)
                MagicButton(tr(R.string.bossrushscreen_to_the_next_fight), color = Color(next.theme)) { SoundEngine.play(Sfx.CLICK); onNext(hpNext, time) }
                VerticalSpace(10.dp)
                MagicButton(tr(R.string.bossrushscreen_quit), color = Palette.violet, height = 48.dp, onClick = {
                    // Leaving between fights still counts the bosses beaten so far.
                    quitRun(defeated, total, time.toInt(), short, mega)
                    onExit()
                })
            } else {
                val full = won && last
                Text(
                    if (full) tr(R.string.bossrushscreen_you_beat_them_all) else tr(R.string.bossrushscreen_the_run_is_over),
                    style = glowStyle(if (full) Palette.gold else Palette.red, 38), modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (full) tr(R.string.bossrushscreen_all_x_bosses_defeated_in_a_row, ltr("$total")) else tr(R.string.bossrushscreen_x_stopped_you, boss.hebrewName),
                    color = Palette.text, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                VerticalSpace(10.dp)
                Text(tr(R.string.bossrushscreen_bosses_defeated) + ltr("$defeated/$total"), style = glowStyle(Palette.cyan, 22), modifier = Modifier.fillMaxWidth())
                Text(tr(R.string.bossrushscreen_time_2) + rushTime(time.toInt()), color = Palette.dim, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                if (newRecord) Text(tr(R.string.bossrushscreen_new_record), style = glowStyle(Palette.gold, 22), modifier = Modifier.fillMaxWidth())
                val newTitle = when {
                    short || mega || !full -> null
                    total >= Boss.campaign.size && !profile.rushFullComplete -> RUSH_FULL_TITLE
                    total >= Boss.CLASSIC_COUNT && !profile.rushComplete -> RUSH_TITLE
                    else -> null
                }
                if (mega && full && total >= Boss.megas.size) {
                    VerticalSpace(6.dp)
                    Text(tr(R.string.bossrushscreen_you_beat_all_the_giants_in_a_row), style = glowStyle(Palette.red, 22, FontWeight.Bold), modifier = Modifier.fillMaxWidth())
                }
                if (newTitle != null) {
                    VerticalSpace(6.dp)
                    Text(tr(R.string.bossrushscreen_you_earned_the_title), color = Palette.dim, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Text("⚔ $newTitle ⚔", style = glowStyle(Palette.ember, 30), modifier = Modifier.fillMaxWidth())
                }
                VerticalSpace(8.dp)
                if (done) Text(ltr("+$xp XP"), style = glowStyle(Palette.cyan, 26), modifier = Modifier.fillMaxWidth())
                if (done && coins > 0) CoinAmount(coins, Modifier.fillMaxWidth())
                levelUp?.let { lvl -> Text(tr(R.string.bossrushscreen_you_reached_level_x, lvl), style = glowStyle(Palette.gold, 22), modifier = Modifier.fillMaxWidth()) }
                VerticalSpace(18.dp)
                MagicButton(tr(R.string.bossrushscreen_new_run), color = Palette.ember, onClick = onRestart)
                VerticalSpace(10.dp)
                MagicButton(tr(R.string.bossrushscreen_back_to_the_map), color = Palette.violet, height = 52.dp, onClick = onExit)
            }
        }
    }
}

/** Saves a run the player left between fights (outlives the screen). */
private fun quitRun(defeated: Int, total: Int, seconds: Int, short: Boolean, mega: Boolean) {
    MainScope().launch {
        AppGraph.repo.recordRush(defeated, total, seconds, short, mega)
        AppGraph.repo.addXp(rushXp(defeated, false, short, mega))
        com.spellcast.duel.game.Coins.forRush(defeated, false, short, mega).takeIf { it > 0 }?.let { AppGraph.repo.addCoins(it) }
    }
}

/** Finals are worth more per boss, mega bosses far more; the short run's completion bonus is smaller. */
internal fun rushXp(defeated: Int, full: Boolean, short: Boolean, mega: Boolean = false): Int = when {
    mega -> defeated * Boss.RUSH_XP_PER_BOSS * 10 + (if (full) Boss.RUSH_XP_FULL else 0)
    else -> defeated * Boss.RUSH_XP_PER_BOSS * (if (short) 3 else 1) + (if (full) (if (short) Boss.RUSH_XP_FULL / 2 else Boss.RUSH_XP_FULL) else 0)
}
