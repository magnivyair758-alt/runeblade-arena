package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import com.spellcast.duel.game.MatchMode
import com.spellcast.duel.game.MatchReport
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.PersonalShapes
import com.spellcast.duel.data.Profile
import com.spellcast.duel.recognition.SpellTemplates
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import com.spellcast.duel.fx.GameView
import com.spellcast.duel.game.AiWizard
import com.spellcast.duel.game.CastingSetup
import com.spellcast.duel.game.Difficulty
import com.spellcast.duel.game.DuelEngine
import com.spellcast.duel.game.DuelNet
import com.spellcast.duel.game.DuelScene
import com.spellcast.duel.game.Outcome
import com.spellcast.duel.game.Phase
import com.spellcast.duel.game.Side
import com.spellcast.duel.game.Spell
import com.spellcast.duel.game.TrainingScene
import com.spellcast.duel.game.Wizard
import com.spellcast.duel.input.HandTracker
import com.spellcast.duel.net.LinkState
import com.spellcast.duel.net.NearbyDuel
import com.spellcast.duel.net.NetMsg
import kotlinx.coroutines.launch

// ----------------------------------------------------------------------
// Training
// ----------------------------------------------------------------------

@Composable
fun TrainingScreen(profile: Profile, initial: Spell? = null, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val casting = remember { CastingSetup(HandTracker(context), profile.inputMode) }
    casting.mode = profile.inputMode
    var target by remember { mutableStateOf(initial ?: Spell.FIREBALL) }
    var dualLesson by remember { mutableStateOf(false) }
    var comboLesson by remember { mutableStateOf(false) }
    var teach by remember { mutableStateOf(false) }
    var successes by remember { mutableIntStateOf(0) }
    var levelUp by remember { mutableStateOf<Int?>(null) }
    val award = { xp: Int ->
        scope.launch {
            val (before, after) = AppGraph.repo.addXp(xp)
            if (after > before) { levelUp = after; SoundEngine.play(Sfx.LEVEL_UP) }
        }
    }
    val scene = remember {
        TrainingScene(
            context, casting, profile.glowColor,
            onResult = { tgt, got, _ ->
                scope.launch { AppGraph.repo.recordCast(got) }
                if (got == tgt) { successes++; award(XP_TRAINING) }
            },
            onLessonStep = { step ->
                successes++
                award(if (step == 2) XP_DUAL_LESSON else XP_TRAINING)
            },
            onTeach = { sp, pts -> scope.launch { AppGraph.repo.addCustomShape(sp, pts) } },
        )
    }
    scene.comboLesson = comboLesson
    scene.target = target
    scene.dualLesson = dualLesson
    // Training can practice any unlocked spell (plus the selected one), not just the loadout.
    scene.practiceSpells = profile.unlockedSpells.toSet()
    val canTeach = !dualLesson && !comboLesson && target !in SpellTemplates.lineSpells
    scene.teach = teach && canTeach
    KeepScreenOn()
    Box(Modifier.fillMaxSize().background(Palette.night)) {
        CastingCamera(casting)
        GameSurface(scene, Modifier.fillMaxSize())
        Column(Modifier.fillMaxWidth()) {
            ScreenHeader(tr(R.string.duelscreens_training), onBack, help = "basics", emblem = EmblemKind.TRAINING, tint = SectionTint.training)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp))
                        .tabFrame(dualLesson, Palette.gold, 14.dp)
                        .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); comboLesson = false; dualLesson = true }
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        Text("✋✋", fontSize = 15.sp, maxLines = 1, softWrap = false)
                    }
                    Text(tr(R.string.duelscreens_dual_casting), color = Palette.gold, fontSize = 11.sp)
                    Text(tr(R.string.duelscreens_lesson), color = Palette.dim, fontSize = 9.sp)
                }
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp))
                        .tabFrame(comboLesson, Color(0xFFFF6AD5), 14.dp)
                        .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); dualLesson = false; comboLesson = true }
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        Text("✦✦", fontSize = 17.sp, color = Color(0xFFFF6AD5), maxLines = 1, softWrap = false)
                    }
                    Text(tr(R.string.duelscreens_combos), color = Color(0xFFFF6AD5), fontSize = 11.sp)
                    Text(tr(R.string.duelscreens_lesson), color = Palette.dim, fontSize = 9.sp)
                }
                for (s in Spell.entries.sortedBy { if (profile.isUnlocked(it)) 0 else it.unlockLevel }) {
                    val sel = s == target && !dualLesson && !comboLesson
                    Column(
                        Modifier.clip(RoundedCornerShape(14.dp))
                            .tabFrame(sel, Color(s.color), 14.dp)
                            .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); target = s; dualLesson = false; comboLesson = false }
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        RuneIcon(s, Modifier.size(40.dp))
                        Text(s.hebrewName, color = Palette.text, fontSize = 11.sp)
                        if (!profile.isUnlocked(s)) Text(tr(R.string.duelscreens_level_x, s.unlockLevel), color = Palette.gold, fontSize = 9.sp)
                    }
                }
            }
        }
        if (canTeach) {
            val mine = profile.customShapes[target].orEmpty().size
            Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 52.dp, start = 16.dp, end = 16.dp)
                    .clip(RoundedCornerShape(14.dp)).background(Color(0x88000000)).padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (teach) tr(R.string.duelscreens_teaching_x, target.hebrewName) else tr(R.string.duelscreens_teach_my_shapes),
                        color = if (teach) Palette.gold else Palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            .background(if (teach) Palette.gold.copy(alpha = 0.25f) else Color(0x33FFFFFF))
                            .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); teach = !teach }
                            .padding(horizontal = 10.dp, vertical = 6.dp).testTag("teachToggle"),
                    )
                    if (mine > 0) Text(
                        tr(R.string.duelscreens_delete), color = Palette.dim, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x33FFFFFF))
                            .clickable { SoundEngine.play(Sfx.CLICK, 0.5f); scope.launch { AppGraph.repo.clearCustomShapes(target) } }
                            .padding(horizontal = 10.dp, vertical = 6.dp).testTag("teachClear"),
                    )
                }
                if (teach || mine > 0) Text(
                    when {
                        mine >= PersonalShapes.MIN_PER_SPELL -> tr(R.string.duelscreens_the_game_knows_your_style) + ltr("$mine/${PersonalShapes.MAX_PER_SPELL}") + ")" +
                            if (teach) tr(R.string.duelscreens_you_can_add_more) else ""
                        else -> tr(R.string.duelscreens_draw_x, target.hebrewName) + ltr("3–5") + tr(R.string.duelscreens_times_in_your_style_saved) + ltr("$mine/${PersonalShapes.MAX_PER_SPELL}")
                    },
                    color = Palette.dim, fontSize = 12.sp, textAlign = TextAlign.Center,
                )
            }
        }
        Text(
            if (teach && canTeach) tr(R.string.duelscreens_the_drawings_are_saved_and_used_for)
            else if (comboLesson) tr(R.string.duelscreens_successes_x_x_per_lesson_step, successes, ltr("+$XP_TRAINING XP"))
            else if (dualLesson) tr(R.string.duelscreens_successes_x_x_for_the_first_dual_cas, successes, ltr("+$XP_DUAL_LESSON XP"))
            else tr(R.string.duelscreens_successes_x_x_per_success, successes, ltr("+$XP_TRAINING XP")),
            color = Palette.dim, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
        )
        levelUp?.let { lvl -> LevelUpBanner(lvl) { levelUp = null } }
    }
}

const val XP_TRAINING = 12
const val XP_DUAL_LESSON = 40
const val XP_NET_WIN = 150
const val XP_NET_LOSS = 50

@Composable
fun LevelUpBanner(level: Int, onDismiss: () -> Unit) {
    val unlocked = Spell.entries.filter { it.unlockLevel == level }
    LaunchedEffect(level) { kotlinx.coroutines.delay(3500); onDismiss() }
    Box(Modifier.fillMaxSize().padding(top = 140.dp), contentAlignment = Alignment.TopCenter) {
        Panel(Modifier.padding(24.dp), border = Palette.gold) {
            Text(tr(R.string.bossrushscreen_you_reached_level_x, level), style = glowStyle(Palette.gold, 28))
            for (s in unlocked) Text(tr(R.string.duelscreens_new_spell_unlocked_x_x, s.hebrewName, s.shapeName), color = Color(s.glow), fontSize = 16.sp)
            arenaUnlockLine(level)?.let { Text(it, color = Palette.cyan, fontSize = 16.sp) }
        }
    }
}

// ----------------------------------------------------------------------
// Duel against the AI
// ----------------------------------------------------------------------

@Composable
fun AiDuelScreen(profile: Profile, difficulty: Difficulty, onExit: () -> Unit) {
    val context = LocalContext.current
    val casting = remember { CastingSetup(HandTracker(context), profile.inputMode) }
    casting.mode = profile.inputMode
    val engine = remember {
        DuelEngine(
            Wizard(profile.name, profile.robeColor, profile.glowColor, profile.level, profile.gear, profile.spellPalette),
            Wizard(difficulty.wizardName, difficulty.robe, difficulty.glow, difficulty.level, difficulty.gear),
        ).also { it.me.upgrades = profile.upgrades }
    }
    val ai = remember { AiWizard(engine, difficulty) }
    val scene = remember { duelScene(context, engine, ai, casting, profile, null) }
    scene.debug = profile.debug
    var paused by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (engine.phase.value != Phase.OVER) { paused = true; engine.paused = true }
    }
    DuelFrame(engine, scene, casting) {
        ReportMatch(engine) { won, sec -> MatchReport.of(MatchMode.AI, won, engine.me.hp / engine.me.maxHp, sec, scene.stats, difficulty) }
        DuelResults(
            engine, profile,
            xpWin = difficulty.xpWin, xpLoss = difficulty.xpLoss,
            rematchLabel = tr(R.string.duelscreens_one_more_round),
            onRematch = { engine.restart() },
            onExit = onExit,
        )
        val phase by engine.phase.collectAsState()
        if (!paused && phase != Phase.OVER) PauseButton { paused = true; engine.paused = true }
        if (paused) PauseOverlay(onResume = { paused = false; engine.paused = false }, onExit = onExit)
    }
}

internal fun duelScene(
    context: android.content.Context, engine: DuelEngine, ai: com.spellcast.duel.game.FoeBrain?, casting: CastingSetup,
    profile: Profile, nearby: NearbyDuel?, spellLevel: Int = profile.level,
    arena: com.spellcast.duel.game.Arena = profile.arena,
): DuelScene {
    val scope = kotlinx.coroutines.MainScope()
    return DuelScene(
        context, engine, ai, casting, spellLevel, profile.debug,
        onCastAttempt = { spell -> scope.launch { AppGraph.repo.recordCast(spell) } },
        latencyMs = { nearby?.rttMs?.value ?: -1 },
    ).apply {
        knownCombos = profile.discoveredCombos.toMutableSet()
        graphics = profile.graphics
        online = nearby != null
        this.arena = arena
        // Every mode fights with exactly the equipped loadout: the hint bar shows these seven and
        // the recognizer only matches their shapes.
        activeSpells = profile.equipped
        ownedSpells = profile.unlockedSpells.toSet()
        onComboPerformed = { c -> scope.launch { AppGraph.repo.recordCombo(c) } }
    }
}

/** Camera + arena + any overlays. */
@Composable
internal fun DuelFrame(engine: DuelEngine, scene: DuelScene, casting: CastingSetup, overlays: @Composable () -> Unit) {
    KeepScreenOn()
    var view by remember { mutableStateOf<GameView?>(null) }
    LaunchedEffect(view, scene) { view?.let { v -> scene.fpsProvider = { v.fps } } }
    // The arena's ambient sound plays while this duel is on screen.
    DisposableEffect(scene) {
        val play: (com.spellcast.duel.game.Arena) -> Unit = { a -> SoundEngine.setArena(a.ordinal, echo = a == com.spellcast.duel.game.Arena.CAVE) }
        scene.onArenaChanged = play
        play(scene.arena)
        onDispose {
            scene.onArenaChanged = null
            SoundEngine.setArena(-1)
        }
    }
    Box(Modifier.fillMaxSize().background(Palette.night)) {
        CastingCamera(casting)
        GameSurface(scene, Modifier.fillMaxSize()) { view = it }
        // Collapsible hint bar: bigger spell shapes with their names.
        var hints by remember { mutableStateOf(scene.hintsExpanded) }
        Box(Modifier.fillMaxSize().padding(bottom = 2.dp, start = 8.dp), contentAlignment = Alignment.BottomStart) {
            Text(
                if (hints) tr(R.string.duelscreens_hide_shapes) else tr(R.string.duelscreens_spell_shapes),
                color = Palette.text.copy(alpha = 0.8f), fontSize = 11.sp,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x55000000))
                    .clickable { hints = !hints; scene.hintsExpanded = hints; SoundEngine.play(Sfx.CLICK, 0.4f) }
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        overlays()
    }
}

/** Victory / defeat screen with XP; records the result once per match. */
@Composable
private fun DuelResults(
    engine: DuelEngine,
    profile: Profile,
    xpWin: Int,
    xpLoss: Int,
    rematchLabel: String,
    rematchWaiting: Boolean = false,
    onRematch: () -> Unit,
    onExit: () -> Unit,
) {
    val phase by engine.phase.collectAsState()
    val winner by engine.winner.collectAsState()
    var recorded by remember { mutableStateOf(false) }
    var levelUp by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(phase) {
        if (phase == Phase.COUNTDOWN) recorded = false
        if (phase == Phase.OVER && !recorded) {
            recorded = true
            val won = winner == Side.ME
            AppGraph.repo.recordResult(won)
            val (before, after) = AppGraph.repo.addXp(if (won) xpWin else xpLoss)
            if (after > before) { levelUp = after; SoundEngine.play(Sfx.LEVEL_UP) }
        }
    }
    if (phase != Phase.OVER) return
    val won = winner == Side.ME
    Box(Modifier.fillMaxSize().background(Color(0xB005020C)), contentAlignment = Alignment.Center) {
        Panel(Modifier.padding(24.dp).fillMaxWidth(), border = if (won) Palette.gold else Palette.red) {
            ResultHeader(if (won) tr(R.string.campaignscreens_victory) else tr(R.string.campaignscreens_defeat), if (won) ResultMood.WIN else ResultMood.LOSS, 44)
            Text(
                if (won) tr(R.string.bossrushscreen_x_defeated, engine.foe.name) else tr(R.string.campaignscreens_x_won_this_time, engine.foe.name),
                color = Palette.text, fontSize = 17.sp, modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            VerticalSpace(10.dp)
            Text(ltr("+${if (won) xpWin else xpLoss} XP"), style = glowStyle(Palette.cyan, 26), modifier = Modifier.fillMaxWidth())
            levelUp?.let { lvl ->
                Text(tr(R.string.bossrushscreen_you_reached_level_x, lvl), style = glowStyle(Palette.gold, 22), modifier = Modifier.fillMaxWidth())
                for (s in Spell.entries.filter { it.unlockLevel in (profile.level + 1)..lvl || it.unlockLevel == lvl }) {
                    Text(tr(R.string.duelscreens_unlocked_x, s.hebrewName), color = Color(s.glow), fontSize = 15.sp, modifier = Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            VerticalSpace(18.dp)
            MagicButton(if (rematchWaiting) tr(R.string.duelscreens_waiting_for_the_opponent) else rematchLabel, color = Palette.ember, enabled = !rematchWaiting, onClick = onRematch)
            VerticalSpace(10.dp)
            MagicButton(tr(R.string.duelscreens_main_menu), color = Palette.violet, height = 52.dp, onClick = onExit)
        }
    }
}

@Composable
internal fun PauseOverlay(
    onResume: () -> Unit, onExit: () -> Unit, title: String = tr(R.string.duelscreens_game_paused),
    exitLabel: String = tr(R.string.duelscreens_exit_to_menu), note: String? = null,
) {
    Box(Modifier.fillMaxSize().background(Color(0xC005020C)), contentAlignment = Alignment.Center) {
        Panel(Modifier.padding(24.dp).fillMaxWidth(), border = Palette.cyan) {
            Text(title, style = glowStyle(Palette.cyan, 30), modifier = Modifier.fillMaxWidth())
            VerticalSpace(18.dp)
            MagicButton(tr(R.string.duelscreens_resume), color = Palette.cyan, onClick = onResume)
            VerticalSpace(10.dp)
            MagicButton(exitLabel, color = Palette.violet, height = 52.dp, onClick = onExit)
            note?.let {
                VerticalSpace(8.dp)
                Text(it, color = Palette.dim, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** Small pause button in the top corner of the arena. */
@Composable
internal fun PauseButton(onClick: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(top = 30.dp, end = 12.dp), contentAlignment = Alignment.TopEnd) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(Color(0x66000000))
                .border(1.dp, Color(0x55FFFFFF), CircleShape)
                .clickable { onClick() },
            contentAlignment = Alignment.Center,
        ) { Text("II", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp) }
    }
}

// ----------------------------------------------------------------------
// Network duel
// ----------------------------------------------------------------------

private class NearbyBridge(private val n: NearbyDuel) : DuelNet {
    override val isHost: Boolean get() = n.isHost
    override fun sendCast(projId: Int, spell: Spell, partner: Spell?, comboCode: Int) =
        n.send(NetMsg.Cast(projId, spell.id, partner?.id ?: NetMsg.NO_SPELL, n.now(), comboCode))
    override fun sendImpact(projId: Int, outcome: Outcome, damage: Float, newProjId: Int) =
        n.send(NetMsg.Impact(projId, outcome.ordinal, damage, newProjId))
    override fun sendHp(hostHp: Float, guestHp: Float) = n.send(NetMsg.HpSync(hostHp, guestHp))
    override fun sendGameOver(hostWon: Boolean) = n.send(NetMsg.GameOver(hostWon))
    override fun sendSnapshot(over: Boolean, hostWon: Boolean, hostHp: Float, guestHp: Float, hostMana: Float, guestMana: Float) =
        n.sendSnapshot(over, hostWon, hostHp, guestHp, hostMana, guestMana)
}

@Composable
fun NetDuelScreen(profile: Profile, onExit: () -> Unit) {
    val context = LocalContext.current
    val nearby = remember { AppGraph.nearby(context) }
    val peer by nearby.peer.collectAsState()
    val link by nearby.state.collectAsState()
    val starts by nearby.starts.collectAsState()
    val casting = remember { CastingSetup(HandTracker(context), profile.inputMode) }
    casting.mode = profile.inputMode
    val engine = remember {
        val p = peer
        DuelEngine(
            Wizard(profile.name, profile.robeColor, profile.glowColor, profile.level, profile.gear, profile.spellPalette),
            Wizard(p?.name ?: tr(R.string.duelscreens_opponent), com.spellcast.duel.data.WizardColors.allRobes.getOrElse(p?.robe ?: 2) { 0xFF9E1F3A.toInt() },
                com.spellcast.duel.data.WizardColors.allGlows.getOrElse(p?.glow ?: 4) { 0xFFFF5C8A.toInt() }, p?.level ?: 1,
                if (p != null) com.spellcast.duel.game.Gear.of(p.hat, p.robeStyle, p.staff) else com.spellcast.duel.game.Gear.DEFAULT,
                com.spellcast.duel.game.SpellPalette.decode(p?.colors)),
            NearbyBridge(nearby),
        ).also { applyNetUpgrades(it, nearby, profile) }
    }
    val arenaId by nearby.arena.collectAsState()
    val scene = remember {
        val id = nearby.arena.value
        duelScene(context, engine, null, casting, profile, nearby, arena = if (id >= 0) com.spellcast.duel.game.Arena.byId(id) else profile.arena)
    }
    // The host's arena choice (sent before every start) is the arena on both phones.
    LaunchedEffect(arenaId) { if (arenaId >= 0 && scene.arena.ordinal != arenaId) scene.arena = com.spellcast.duel.game.Arena.byId(arenaId) }
    scene.debug = profile.debug
    var localWantsRematch by remember { mutableStateOf(false) }
    var remoteWantsRematch by remember { mutableStateOf(false) }
    var peerPaused by remember { mutableStateOf(false) }
    var inForeground by remember { mutableStateOf(true) }
    val reconnectUntil by nearby.reconnectUntil.collectAsState()
    val resumes by nearby.resumes.collectAsState()
    val firstStart = remember { starts }
    val firstResume = remember { resumes }
    val versionOk = peer.let { it == null || it.version == NearbyDuel.PROTOCOL_VERSION }
    // The duel only runs while both phones are here and connected; anything else freezes it on this phone.
    LaunchedEffect(link, peerPaused, inForeground, versionOk) {
        engine.paused = link !is LinkState.Connected || peerPaused || !inForeground || !versionOk
    }
    // Back after a drop: the guest asks the host for the true state, both say whether they are here.
    LaunchedEffect(resumes) {
        if (resumes != firstResume) {
            nearby.send(NetMsg.Pause(!inForeground))
            if (!nearby.isHost) nearby.send(NetMsg.SnapshotReq)
        }
    }

    // Peer identity may arrive (again) after a reconnect.
    LaunchedEffect(peer) {
        applyNetUpgrades(engine, nearby, profile)
        peer?.let { p ->
            engine.foe.name = p.name
            engine.foe.robe = com.spellcast.duel.data.WizardColors.allRobes.getOrElse(p.robe) { engine.foe.robe }
            engine.foe.glow = com.spellcast.duel.data.WizardColors.allGlows.getOrElse(p.glow) { engine.foe.glow }
        }
    }
    // Every Start from the host (re)starts the match on both phones.
    LaunchedEffect(starts) {
        if (starts != firstStart) {
            engine.restart()
            localWantsRematch = false
            remoteWantsRematch = false
            peerPaused = false
        }
    }
    DisposableEffect(nearby) {
        nearby.listener = { msg ->
            when (msg) {
                is NetMsg.Cast -> Spell.byId(msg.spellId)?.let { engine.remoteCast(msg.projId, it, Spell.byId(msg.partnerId), msg.comboCode, nearby.elapsedSince(msg.castTime)) }
                is NetMsg.Impact -> engine.remoteImpact(msg.projId, Outcome.entries[msg.outcome.coerceIn(0, Outcome.entries.size - 1)], msg.damage, msg.newProjId, nearby.oneWaySeconds)
                is NetMsg.HpSync -> engine.remoteHp(msg.hostHp, msg.guestHp)
                is NetMsg.GameOver -> engine.remoteGameOver(iWon = !msg.hostWon)
                is NetMsg.Rematch -> {
                    remoteWantsRematch = true
                    if (nearby.isHost && localWantsRematch) nearby.startDuel()
                }
                is NetMsg.Pause -> peerPaused = msg.paused
                is NetMsg.Snapshot -> engine.remoteSnapshot(msg.phase == NetMsg.SNAP_OVER, msg.hostWon, msg.hostHp, msg.guestHp, msg.hostMana)
                is NetMsg.SnapshotReq -> engine.sendSnapshot()
                else -> Unit
            }
        }
        nearby.inDuel = true
        onDispose {
            nearby.inDuel = false
            nearby.listener = null
            nearby.stop()
        }
    }
    // Home button, screen off, a phone call: freeze the duel on both phones until this player is back.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { inForeground = false; engine.paused = true; nearby.send(NetMsg.Pause(true)) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        inForeground = true
        nearby.send(NetMsg.Pause(false))
        // The automatic reconnect may have given up while this phone was away: try again now.
        val l = nearby.state.value
        if (l is LinkState.Disconnected && !l.left && nearby.reconnectUntil.value == 0L) nearby.autoReconnect()
    }

    DuelFrame(engine, scene, casting) {
        ReportMatch(engine) { won, sec -> MatchReport.of(MatchMode.NET, won, engine.me.hp / engine.me.maxHp, sec, scene.stats) }
        DuelResults(
            engine, profile, XP_NET_WIN, XP_NET_LOSS,
            rematchLabel = if (remoteWantsRematch) tr(R.string.duelscreens_the_opponent_wants_another_round) else tr(R.string.duelscreens_one_more_round),
            rematchWaiting = localWantsRematch,
            onRematch = {
                localWantsRematch = true
                nearby.send(NetMsg.Rematch)
                if (nearby.isHost && remoteWantsRematch) nearby.startDuel()
            },
            onExit = onExit,
        )
        val peerHello = peer
        if (peerHello != null && !versionOk) VersionMismatchOverlay(peerHello, onExit)
        if (peerPaused && link is LinkState.Connected) {
            Box(Modifier.fillMaxSize().background(Color(0x9905020C)), contentAlignment = Alignment.Center) {
                Text(tr(R.string.duelscreens_x_left_the_game_for_a_moment_waiting, engine.foe.name), style = glowStyle(Palette.cyan, 22))
            }
        }
        val l = link
        when {
            l is LinkState.Connected -> Unit
            l is LinkState.Disconnected && l.left -> DuelClosedOverlay(engine.foe.name, onExit)
            reconnectUntil > 0L -> ReconnectingOverlay(engine.foe.name, reconnectUntil, (l as? LinkState.Failed)?.message, nearby::now, onExit)
            l is LinkState.Disconnected || l is LinkState.Failed ->
                DisconnectOverlay(peerName = engine.foe.name, onReconnect = { nearby.autoReconnect() }, onExit = onExit)
            else -> Unit
        }
        if (profile.debug) {
            val rtt by nearby.rttMs.collectAsState()
            Text("RTT $rtt ms  ${if (nearby.isHost) "HOST" else "GUEST"}", color = Palette.green, fontSize = 11.sp,
                modifier = Modifier.padding(top = 90.dp, start = 8.dp))
        }
    }
}

/** The link dropped mid-duel: a countdown while the phones find each other again by themselves. */
@Composable
private fun ReconnectingOverlay(peerName: String, until: Long, error: String?, now: () -> Long, onExit: () -> Unit) {
    var left by remember { mutableStateOf(((until - now()) / 1000).coerceAtLeast(0)) }
    LaunchedEffect(until) {
        while (true) {
            left = ((until - now() + 999) / 1000).coerceAtLeast(0)
            kotlinx.coroutines.delay(250)
        }
    }
    Box(Modifier.fillMaxSize().background(Color(0xC005020C)).testTag("reconnecting"), contentAlignment = Alignment.Center) {
        Panel(Modifier.padding(24.dp).fillMaxWidth(), border = Palette.cyan) {
            Text(tr(R.string.net_reconnecting_title), style = glowStyle(Palette.cyan, 28), modifier = Modifier.fillMaxWidth())
            VerticalSpace(8.dp)
            Text("$left", style = glowStyle(Palette.gold, 54), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            VerticalSpace(8.dp)
            Text(tr(R.string.net_reconnecting_body, peerName, left), color = Palette.text, fontSize = 15.sp)
            if (error != null) { VerticalSpace(6.dp); Text(error, color = Palette.red, fontSize = 14.sp) }
            VerticalSpace(16.dp)
            MagicButton(tr(R.string.duelscreens_back_to_menu), color = Palette.violet, height = 52.dp, onClick = onExit)
            ReportProblemLink()
        }
    }
}

/** The other player closed the duel on purpose: nothing to reconnect to. */
@Composable
private fun DuelClosedOverlay(peerName: String, onExit: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xD005020C)).testTag("duel_closed"), contentAlignment = Alignment.Center) {
        Panel(Modifier.padding(24.dp).fillMaxWidth(), border = Palette.violet) {
            Text(tr(R.string.net_duel_closed_title), style = glowStyle(Palette.violet, 28), modifier = Modifier.fillMaxWidth())
            VerticalSpace(10.dp)
            Text(tr(R.string.net_duel_closed_body, peerName), color = Palette.text, fontSize = 15.sp)
            VerticalSpace(18.dp)
            MagicButton(tr(R.string.duelscreens_back_to_menu), color = Palette.violet, height = 52.dp, onClick = onExit)
        }
    }
}

@Composable
private fun DisconnectOverlay(peerName: String, onReconnect: () -> Unit, onExit: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xD005020C)), contentAlignment = Alignment.Center) {
        Panel(Modifier.padding(24.dp).fillMaxWidth(), border = Palette.red) {
            Text(tr(R.string.duelscreens_disconnected), style = glowStyle(Palette.red, 30), modifier = Modifier.fillMaxWidth())
            VerticalSpace(10.dp)
            Text(tr(R.string.duelscreens_lost_contact_with_x_you_can_try_to_r, peerName), color = Palette.text, fontSize = 15.sp)
            VerticalSpace(18.dp)
            MagicButton(tr(R.string.duelscreens_reconnect), color = Palette.cyan, onClick = onReconnect)
            VerticalSpace(10.dp)
            MagicButton(tr(R.string.duelscreens_back_to_menu), color = Palette.violet, height = 52.dp, onClick = onExit)
            ReportProblemLink()
        }
    }
}

/** Two phones that speak different protocol versions: says which one needs the update. */
@Composable
private fun VersionMismatchOverlay(peer: NetMsg.Hello, onExit: () -> Unit) {
    val mine = com.spellcast.duel.BuildConfig.VERSION_CODE
    // Older builds sent no build number, so a lower protocol (or no number) means the other phone is behind.
    val iAmOlder = peer.version > NearbyDuel.PROTOCOL_VERSION || (peer.appVersion > mine && peer.version >= NearbyDuel.PROTOCOL_VERSION)
    Box(Modifier.fillMaxSize().background(Color(0xE005020C)), contentAlignment = Alignment.Center) {
        Panel(Modifier.padding(24.dp).fillMaxWidth(), border = Palette.red) {
            Text(tr(R.string.duelscreens_different_versions), style = glowStyle(Palette.red, 30), modifier = Modifier.fillMaxWidth().testTag("version_mismatch"))
            VerticalSpace(10.dp)
            Text(
                if (iAmOlder) tr(R.string.net_you_need_update, peer.name) else tr(R.string.net_peer_needs_update, peer.name),
                color = Palette.text, fontSize = 15.sp,
            )
            VerticalSpace(6.dp)
            Text(
                tr(R.string.net_versions_line, mine, peer.name, if (peer.appVersion > 0) peer.appVersion.toString() else tr(R.string.net_unknown_build)),
                color = Palette.dim, fontSize = 13.sp,
            )
            VerticalSpace(18.dp)
            if (iAmOlder) {
                MagicButton(tr(R.string.net_check_update), color = Palette.green, height = 52.dp) {
                    com.spellcast.duel.ui.AppGraph.updater.checkNow()
                    onExit()
                }
                VerticalSpace(10.dp)
            }
            MagicButton(tr(R.string.duelscreens_back_to_menu), color = Palette.violet, height = 52.dp, onClick = onExit)
            ReportProblemLink()
        }
    }
}

/** Spell upgrades count in a local duel unless the host turned "fair duel" on (both phones agree on it; the host is authoritative). */
private fun applyNetUpgrades(engine: DuelEngine, nearby: com.spellcast.duel.net.NearbyDuel, profile: Profile) {
    val on = nearby.upgradesCount
    engine.me.upgrades = if (on) profile.upgrades else com.spellcast.duel.game.UpgradeSet.NONE
    engine.foe.upgrades = if (on) com.spellcast.duel.game.UpgradeSet.parse(nearby.peer.value?.upgrades) else com.spellcast.duel.game.UpgradeSet.NONE
}
