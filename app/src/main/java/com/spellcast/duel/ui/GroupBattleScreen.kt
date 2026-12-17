package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import android.graphics.Paint
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Profile
import com.spellcast.duel.data.WizardColors
import com.spellcast.duel.fx.WizardArt
import com.spellcast.duel.game.Arena
import com.spellcast.duel.game.CastingSetup
import com.spellcast.duel.game.Combo
import com.spellcast.duel.game.DuelEngine
import com.spellcast.duel.game.Gear
import com.spellcast.duel.game.GroupBridge
import com.spellcast.duel.game.GroupClient
import com.spellcast.duel.game.GroupRules
import com.spellcast.duel.game.Outcome
import com.spellcast.duel.game.Spell
import com.spellcast.duel.game.Wizard
import com.spellcast.duel.input.HandTracker
import com.spellcast.duel.net.GroupMode
import com.spellcast.duel.net.GroupMsg
import com.spellcast.duel.net.GroupSession
import com.spellcast.duel.net.NetMsg
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

const val XP_GROUP_WIN = 120
const val XP_GROUP_LOSS = 40

/** A group battle: the player's own duel (with the targeting bar), or the spectator view. */
@Composable
fun GroupBattleScreen(profile: Profile, onRoom: () -> Unit, onExit: () -> Unit) {
    val session = AppGraph.groupSession
    if (session == null) {
        LaunchedEffect(Unit) { onExit() }
        return
    }
    rememberGroupRev(session)
    val c = session.client
    // Back in the room (the host chose to): leave the battle screen.
    LaunchedEffect(c.phase) { if (c.phase == GroupClient.Phase.LOBBY) onRoom() }
    var watching by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler { confirmExit = !confirmExit }
    var replayDone by remember { mutableStateOf(false) }
    var replayAgain by remember { mutableIntStateOf(0) }
    LaunchedEffect(c.round) { watching = false; replayDone = false }

    // XP for the player once per round.
    val over = c.over
    var paidRound by remember { mutableIntStateOf(-1) }
    LaunchedEffect(over, c.round) {
        if (over != null && !c.spectating && paidRound != c.round) {
            paidRound = c.round
            val won = c.iWon(over)
            AppGraph.repo.recordResult(won)
            AppGraph.repo.addXp(if (won) XP_GROUP_WIN else XP_GROUP_LOSS)
        }
    }

    Box(Modifier.fillMaxSize().background(Palette.night)) {
        if (c.spectating || watching) {
            SpectatorView(session, Modifier.fillMaxSize())
        } else {
            PlayerView(profile, session, onWatch = { watching = true }, onExit = onExit)
        }
        if (over != null) {
            val blow = over.blow
            // Spectators (and the knocked out) see the final blow in slow motion first.
            val autoReplay = (c.spectating || watching) && !replayDone
            if (blow != null && (autoReplay || replayAgain > 0)) {
                FinalBlowReplay(c, blow, Modifier.fillMaxSize()) { replayDone = true; replayAgain = 0 }
            } else {
                GroupResults(c, over, session, onReplay = { if (blow != null) replayAgain++ }, onExit = onExit)
            }
        }
        if (confirmExit) {
            Box(Modifier.fillMaxSize().background(Color(0xC005020C)), contentAlignment = Alignment.Center) {
                Panel(Modifier.padding(24.dp).fillMaxWidth(), border = Palette.cyan) {
                    Text(tr(R.string.groupbattlescreen_leave_the_fight), style = glowStyle(Palette.cyan, 30), modifier = Modifier.fillMaxWidth())
                    Text(
                        if (session.isHost) tr(R.string.groupbattlescreen_you_re_the_host_if_you_leave_the_fig) else tr(R.string.groupbattlescreen_your_wizard_will_leave_the_fight_and),
                        color = Palette.text, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    )
                    VerticalSpace(14.dp)
                    MagicButton(tr(R.string.groupbattlescreen_stay_in_the_fight), color = Palette.cyan, height = 54.dp) { confirmExit = false }
                    VerticalSpace(8.dp)
                    MagicButton(tr(R.string.groupbattlescreen_leave_the_fight_2), color = Palette.red, height = 50.dp, onClick = onExit)
                }
            }
        }
        if (c.hostLost) {
            Box(Modifier.fillMaxSize().background(Color(0xD005020C)), contentAlignment = Alignment.Center) {
                Panel(Modifier.padding(24.dp).fillMaxWidth(), border = Palette.red) {
                    Text(tr(R.string.groupbattlescreen_the_host_disconnected), style = glowStyle(Palette.red, 30), modifier = Modifier.fillMaxWidth())
                    VerticalSpace(8.dp)
                    Text(tr(R.string.groupbattlescreen_lost_contact_with_the_host_s_phone_a), color = Palette.text, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    VerticalSpace(14.dp)
                    MagicButton(tr(R.string.duelscreens_back_to_menu), color = Palette.violet, height = 52.dp, onClick = onExit)
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// The player's view
// ----------------------------------------------------------------------

@Composable
private fun PlayerView(profile: Profile, session: GroupSession, onWatch: () -> Unit, onExit: () -> Unit) {
    session.client.observe()
    val context = LocalContext.current
    val c = session.client
    val casting = remember { CastingSetup(HandTracker(context), profile.inputMode) }
    casting.mode = profile.inputMode
    val bridge = remember(session) {
        GroupBridge(c).also { b ->
            val engine = DuelEngine(
                Wizard(profile.name, profile.robeColor, profile.glowColor, profile.level, profile.gear, profile.spellPalette),
                Wizard("?", WizardColors.allRobes[2], WizardColors.allGlows[4], 1),
                b,
            )
            b.attach(engine)
            b.myUpgrades = profile.upgrades
            c.bridge = b
            if (c.phase == GroupClient.Phase.FIGHT) b.onStart()
        }
    }
    val engine = bridge.engine
    val scene = remember(session) { duelScene(context, engine, null, casting, profile, null, arena = Arena.byId(c.arena)) }
    scene.debug = profile.debug
    androidx.compose.runtime.DisposableEffect(session) { onDispose { if (c.bridge === bridge) c.bridge = null } }

    DuelFrame(engine, scene, casting) {
        AvatarBar(c, bridge, Modifier.fillMaxWidth().padding(top = 64.dp))
        FeedOverlay(c, Modifier.fillMaxSize())
        if (c.phase == GroupClient.Phase.FIGHT && !c.alive(c.myId)) {
            Box(Modifier.fillMaxSize().background(Color(0xA005020C)), contentAlignment = Alignment.Center) {
                Panel(Modifier.padding(24.dp).fillMaxWidth(), border = Palette.red) {
                    Text(tr(R.string.groupbattlescreen_you_re_out), style = glowStyle(Palette.red, 40), modifier = Modifier.fillMaxWidth())
                    Text(tr(R.string.groupbattlescreen_the_fight_goes_on_without_you_you_ca), color = Palette.text, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    VerticalSpace(14.dp)
                    MagicButton(tr(R.string.groupbattlescreen_keep_watching), color = Palette.cyan, onClick = onWatch, modifier = Modifier.testTag("keepWatching"))
                    VerticalSpace(8.dp)
                    MagicButton(tr(R.string.duelscreens_exit_to_menu), color = Palette.violet, height = 50.dp, onClick = onExit)
                }
            }
        }
    }
}

/** Everyone else along the top: tap an enemy to attack it, a teammate to heal / shield it. */
@Composable
private fun AvatarBar(c: GroupClient, bridge: GroupBridge, modifier: Modifier) {
    c.observe()
    val pulse by rememberInfiniteTransition(label = "bar").animateFloat(0f, 1f, infiniteRepeatable(tween(600)), label = "p")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in c.fighters.filter { it.id != c.myId }) {
                val alive = c.alive(m.id)
                val enemy = c.enemies(c.myId, m.id)
                val ring = when {
                    bridge.attackTarget == m.id -> Palette.red
                    bridge.supportTarget == m.id -> Palette.green
                    c.mode == GroupMode.TEAMS -> Color(GroupClient.TEAM_COLORS[m.team.coerceIn(0, 1)]).copy(alpha = 0.6f)
                    else -> Color(0x66FFFFFF)
                }
                val attacked = bridge.lastAttacker == m.id && c.time - bridge.lastAttackedAt < 1.2f
                Column(
                    Modifier.width(64.dp).alpha(if (alive) 1f else 0.35f)
                        .clickable(enabled = alive) { SoundEngine.play(Sfx.CLICK, 0.4f); bridge.select(m.id) }
                        .testTag("avatar_${m.id}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(54.dp).clip(CircleShape)
                                .background(if (attacked) Palette.red.copy(alpha = 0.25f + 0.35f * pulse) else Color(0x99100820))
                                .border(if (ring == Palette.red || ring == Palette.green) 3.dp else 1.5.dp, ring, CircleShape),
                        )
                        WizardPortrait(
                            WizardColors.allRobes.getOrElse(m.robe) { WizardColors.allRobes[0] },
                            WizardColors.allGlows.getOrElse(m.glow) { WizardColors.allGlows[0] },
                            Modifier.size(50.dp).clip(CircleShape), Gear.of(m.hat, m.robeStyle, m.staff),
                        )
                        if (!alive) Text("☠", fontSize = 24.sp)
                        if (bridge.attackTarget == m.id) Text("🎯", fontSize = 14.sp, modifier = Modifier.align(Alignment.TopEnd))
                        if (bridge.supportTarget == m.id) Text("💚", fontSize = 14.sp, modifier = Modifier.align(Alignment.TopEnd))
                    }
                    HpBar(c.hp.getOrElse(m.id) { 0f } / GroupRules.MAX_HP, if (enemy) Palette.red else Palette.green, Modifier.width(48.dp).height(5.dp))
                    Text(m.name, color = Palette.text, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
        if (c.phase == GroupClient.Phase.FIGHT && c.fightTime < 8f) {
            Text(
                if (c.mode == GroupMode.TEAMS) tr(R.string.groupbattlescreen_tap_an_opponent_to_attack_a_friend_t) else tr(R.string.groupbattlescreen_tap_a_wizard_to_attack_them),
                color = Palette.gold, fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x88000000)).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun HpBar(frac: Float, color: Color, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(3.dp)).background(Color(0x66000000))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(frac.coerceIn(0f, 1f)).background(color))
    }
}

/** The last important events, on the side of the arena. */
@Composable
private fun FeedOverlay(c: GroupClient, modifier: Modifier) {
    c.observe()
    val lines = c.feed.filter { !it.minor && c.time - it.at < 6f }.takeLast(3)
    Box(modifier.padding(start = 8.dp, top = 190.dp), contentAlignment = Alignment.TopStart) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for (l in lines) {
                Text(
                    l.text, color = Color(l.color), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.widthIn(max = 240.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

// ----------------------------------------------------------------------
// The spectator's view
// ----------------------------------------------------------------------

/** Frames since start: reading it inside a draw lambda redraws every frame. */
@Composable
private fun rememberFrames(): androidx.compose.runtime.State<Long> {
    val frame = remember { mutableLongStateOf(0L) }
    FrameTicker(Unit) { frame.longValue++ }
    return frame
}

/** Where each fighter stands in the spectator arena (fractions of the view). */
internal fun seatPositions(c: GroupClient): Map<Int, Pair<Float, Float>> {
    val f = c.fighters
    if (c.mode == GroupMode.TEAMS) {
        val out = HashMap<Int, Pair<Float, Float>>()
        for (team in 0..1) {
            val ms = f.filter { it.team == team }
            ms.forEachIndexed { i, m ->
                val x = if (ms.size == 1) 0.5f else 0.27f + 0.46f * i
                out[m.id] = x to if (team == 0) 0.74f else 0.3f
            }
        }
        return out
    }
    val spots = when (f.size) {
        3 -> listOf(0.5f to 0.76f, 0.2f to 0.34f, 0.8f to 0.34f)
        else -> listOf(0.27f to 0.76f, 0.73f to 0.76f, 0.27f to 0.32f, 0.73f to 0.32f)
    }
    return f.mapIndexed { i, m -> m.id to spots[i % spots.size] }.toMap()
}

@Composable
fun SpectatorView(session: GroupSession, modifier: Modifier) {
    val c = session.client
    c.observe()
    val frames = rememberFrames()
    val label = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = 0xFFF2EAFF.toInt() } }
    Column(modifier.background(Color(0xFF0B0618))) {
        Row(Modifier.fillMaxWidth().padding(top = 36.dp, start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(R.string.groupbattlescreen_spectator_mode), style = glowStyle(Palette.cyan, 22))
            Spacer(Modifier.weight(1f))
            Text(c.mode.hebrewName, color = Palette.gold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().weight(1.25f)) {
            Canvas(Modifier.fillMaxSize().testTag("spectatorArena")) {
                frames.value
                val w = size.width
                val h = size.height
                val s = min(w, h) / 640f
                val pos = seatPositions(c)
                drawIntoCanvas { cc ->
                    val nc = cc.nativeCanvas
                    // A floor ring.
                    WizardArt.glowSprite(nc, w / 2f, h * 0.53f, min(w, h) * 0.55f, 0xFF3A1E6E.toInt(), 0.5f)
                    for (m in c.fighters) {
                        val (fx, fy) = pos[m.id] ?: continue
                        val x = fx * w
                        val y = fy * h
                        val alive = c.alive(m.id) || c.phase == GroupClient.Phase.LOBBY
                        val robe = WizardColors.allRobes.getOrElse(m.robe) { WizardColors.allRobes[0] }
                        val glow = WizardColors.allGlows.getOrElse(m.glow) { WizardColors.allGlows[0] }
                        if (c.mode == GroupMode.TEAMS) WizardArt.glowSprite(nc, x, y + 70f * s, 90f * s, GroupClient.TEAM_COLORS[m.team.coerceIn(0, 1)], 0.35f)
                        val hit = c.bursts.filter { it.target == m.id && it.damage > 0f }.maxOfOrNull { 1f - (c.time - it.at) / 0.5f } ?: 0f
                        if (alive) WizardArt.draw(nc, x, y, s, robe, glow, c.time + m.id, hit.coerceIn(0f, 1f), 0f, Gear.of(m.hat, m.robeStyle, m.staff))
                        else { label.textSize = 54f * s; nc.drawText("☠", x, y + 10f * s, label) }
                        // Name and HP.
                        label.textSize = 26f * s
                        label.color = if (alive) 0xFFF2EAFF.toInt() else 0xFF8A7FA0.toInt()
                        nc.drawText(m.name, x, y + 118f * s, label)
                        val frac = (c.hp.getOrElse(m.id) { 0f } / GroupRules.MAX_HP).coerceIn(0f, 1f)
                        val bw = 120f * s
                        val by = y + 128f * s
                        label.color = 0x99000000.toInt()
                        nc.drawRect(x - bw / 2, by, x + bw / 2, by + 10f * s, label)
                        label.color = if (frac > 0.5f) 0xFF5CFF9A.toInt() else if (frac > 0.25f) 0xFFFFD54A.toInt() else 0xFFFF4A5A.toInt()
                        nc.drawRect(x - bw / 2, by, x - bw / 2 + bw * frac, by + 10f * s, label)
                        label.color = 0xFFF2EAFF.toInt()
                    }
                    // Self spells: a ring of the spell's glow.
                    for ((id, sp) in c.auras) {
                        val (fx, fy) = pos[id] ?: continue
                        val age = c.time - sp.second
                        WizardArt.glowSprite(nc, fx * w, fy * h, (80f + 40f * age) * s, c.palette(id).glow(sp.first), (1f - age / 1.5f) * 0.6f)
                    }
                    // Spells in flight, arcing from caster to target.
                    for (f in c.flights) {
                        val a = pos[f.from] ?: continue
                        val b = pos[f.target] ?: continue
                        val p = ((c.time - f.start) / f.duration).coerceIn(0f, 1f)
                        val pal = c.palette(f.from)
                        for (k in 0..5) {
                            val q = (p - k * 0.035f).coerceAtLeast(0f)
                            val x = (a.first + (b.first - a.first) * q) * w
                            val y = (a.second + (b.second - a.second) * q) * h - sin(q * PI.toFloat()) * h * 0.1f
                            WizardArt.glowSprite(nc, x, y, (if (k == 0) 34f else 22f - k * 2f) * s * (if (f.partner != null) 1.4f else 1f), if (k == 0) pal.glow(f.spell) else pal.color(f.spell), if (k == 0) 1f else 0.5f - k * 0.07f)
                        }
                    }
                    // Hits and blocks.
                    for (bu in c.bursts) {
                        val (fx, fy) = pos[bu.target] ?: continue
                        val age = c.time - bu.at
                        val blocked = bu.damage <= 0f && bu.outcome != Outcome.HIT
                        WizardArt.glowSprite(nc, fx * w, fy * h, (40f + 160f * age) * s, if (blocked) 0xFF9AD8FF.toInt() else bu.color, (1f - age / 1.2f).coerceIn(0f, 1f))
                        if (bu.damage >= 0.5f && age < 1f) {
                            label.textSize = 34f * s
                            label.color = 0xFFFF6A6A.toInt()
                            nc.drawText("-${kotlin.math.round(bu.damage).toInt()}", fx * w, fy * h - (90f + 60f * age) * s, label)
                            label.color = 0xFFF2EAFF.toInt()
                        }
                    }
                }
            }
            if (c.phase == GroupClient.Phase.FIGHT && c.fightTime < 0f) {
                Text(tr(R.string.groupbattlescreen_the_fight_begins), style = glowStyle(Palette.gold, 34), modifier = Modifier.align(Alignment.Center))
            }
        }
        // The live feed, newest first.
        Text(tr(R.string.groupbattlescreen_what_s_happening_in_the_arena), color = Palette.gold, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp)).background(Color(0x66000000)).padding(8.dp)
                .verticalScroll(rememberScrollState())
                .testTag("liveFeed"),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            val lines = c.feed.takeLast(14).reversed()
            if (lines.isEmpty()) Text(tr(R.string.groupbattlescreen_starting_in_a_moment), color = Palette.dim, fontSize = 13.sp)
            for (l in lines) {
                Text(l.text, color = Color(l.color).copy(alpha = if (l.minor) 0.7f else 1f), fontSize = if (l.minor) 12.sp else 14.sp, fontWeight = if (l.minor) FontWeight.Normal else FontWeight.Bold)
            }
        }
        VerticalSpace(10.dp)
    }
}

// ----------------------------------------------------------------------
// The final blow, in slow motion
// ----------------------------------------------------------------------

@Composable
fun FinalBlowReplay(c: GroupClient, blow: com.spellcast.duel.net.FinalBlow, modifier: Modifier, onDone: () -> Unit) {
    var t by remember { mutableFloatStateOf(0f) }
    var finished by remember { mutableStateOf(false) }
    FrameTicker(blow) { dt ->
        if (finished) return@FrameTicker
        val before = t
        t += dt
        if (before <= 3.6f && t > 3.6f) SoundEngine.play(Sfx.LEVEL_UP, 0.6f)
        if (t >= REPLAY_SECONDS) { finished = true; onDone() }
    }
    FinalBlowFrame(c, blow, t, modifier, onSkip = onDone)
}

const val REPLAY_SECONDS = 5.2f

/** One frame of the replay at [t] seconds (also drawn by snapshot tests). */
@Composable
fun FinalBlowFrame(c: GroupClient, blow: com.spellcast.duel.net.FinalBlow, t: Float, modifier: Modifier, onSkip: () -> Unit = {}) {
    val spell = Spell.byId(blow.spellId) ?: Spell.FIREBALL
    val partner = if (blow.partnerId == NetMsg.NO_SPELL) null else Spell.byId(blow.partnerId)
    val combo = Combo.byCode(blow.comboCode)
    val pal = c.palette(blow.attacker)
    val a = c.member(blow.attacker)
    val v = c.member(blow.victim)
    Box(modifier.background(Color(0xF005020C)).testTag("finalBlowReplay")) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val s = min(w, h) / 420f
            val ax = w * 0.27f
            val ay = h * 0.64f
            val vx = w * 0.73f
            val vy = h * 0.38f
            // 0.6 s to 3.6 s: the spell crosses at a quarter of its speed.
            val p = ((t - 0.6f) / 3f).coerceIn(0f, 1f)
            val boom = ((t - 3.6f) / 1.2f).coerceIn(0f, 1f)
            drawIntoCanvas { cc ->
                val nc = cc.nativeCanvas
                WizardArt.glowSprite(nc, w / 2, h / 2, min(w, h) * 0.6f, 0xFF2A1450.toInt(), 0.6f)
                if (a != null) WizardArt.draw(nc, ax, ay, s, WizardColors.allRobes.getOrElse(a.robe) { WizardColors.allRobes[0] }, WizardColors.allGlows.getOrElse(a.glow) { WizardColors.allGlows[0] }, t * 0.25f, 0f, if (p < 0.15f) 1f else 0f, Gear.of(a.hat, a.robeStyle, a.staff))
                if (v != null) {
                    val fall = boom * boom * 60f * s
                    if (boom < 0.95f) WizardArt.draw(nc, vx, vy + fall, s * (1f - boom * 0.2f), WizardColors.allRobes.getOrElse(v.robe) { WizardColors.allRobes[0] }, WizardColors.allGlows.getOrElse(v.glow) { WizardColors.allGlows[0] }, t * 0.25f, if (boom > 0f) 1f - boom else 0f, 0f, Gear.of(v.hat, v.robeStyle, v.staff))
                }
                if (boom <= 0f) {
                    for (k in 0..9) {
                        val q = (p - k * 0.02f).coerceAtLeast(0f)
                        val x = ax + (vx - ax) * q
                        val y = ay + (vy - ay) * q - sin(q * PI.toFloat()) * h * 0.08f
                        val r = (if (k == 0) 46f else 30f - k * 2f) * s * (if (partner != null || combo != null) 1.4f else 1f)
                        WizardArt.glowSprite(nc, x, y, r, if (k == 0) pal.glow(spell) else pal.color(partner ?: spell), if (k == 0) 1f else 0.55f - k * 0.05f)
                    }
                } else {
                    WizardArt.glowSprite(nc, vx, vy, (60f + 260f * boom) * s, pal.color(spell), 1f - boom * 0.8f)
                    WizardArt.glowSprite(nc, vx, vy, (30f + 120f * boom) * s, 0xFFFFFFFF.toInt(), 1f - boom)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr(R.string.groupbattlescreen_replay), color = Palette.dim, fontSize = 15.sp)
            Text(tr(R.string.groupbattlescreen_the_final_blow), style = glowStyle(Palette.gold, 34))
            Text(tr(R.string.groupbattlescreen_slow_motion_4), color = Palette.cyan, fontSize = 13.sp)
        }
        Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(bottom = 90.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${a?.name ?: "?"} ← ${spell.hebrewName}${partner?.let { " + " + it.hebrewName } ?: ""}",
                style = glowStyle(Color(pal.glow(spell)), 24),
            )
            combo?.let { Text("💥 ${it.hebrewName}", style = glowStyle(Palette.gold, 22)) }
            if (t > 3.6f) Text(tr(R.string.groupbattlescreen_x_is_out_x_damage, v?.name ?: "?", blow.damage.toInt()), style = glowStyle(Palette.red, 22))
        }
        Text(
            tr(R.string.groupbattlescreen_skip), color = Palette.text, fontSize = 14.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x66000000))
                .clickable { onSkip() }.padding(horizontal = 16.dp, vertical = 6.dp).testTag("skipReplay"),
        )
    }
}

// ----------------------------------------------------------------------
// Results
// ----------------------------------------------------------------------

@Composable
fun GroupResults(c: GroupClient, over: GroupMsg.Over, session: GroupSession?, onReplay: () -> Unit, onExit: () -> Unit) {
    c.observe()
    val host = session?.host
    val player = !c.spectating
    val won = player && c.iWon(over)
    Box(Modifier.fillMaxSize().background(Color(0xD805020C)), contentAlignment = Alignment.Center) {
        Panel(Modifier.padding(14.dp).fillMaxWidth().verticalScroll(rememberScrollState()), border = if (won) Palette.gold else Palette.violet) {
            ResultHeader(
                when {
                    !player -> tr(R.string.groupbattlescreen_the_fight_is_over)
                    won -> tr(R.string.campaignscreens_victory)
                    else -> tr(R.string.campaignscreens_defeat)
                },
                when { !player -> ResultMood.NEUTRAL; won -> ResultMood.WIN; else -> ResultMood.LOSS },
                38,
            )
            Text(c.winnerLine(over), color = Palette.text, fontSize = 17.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            if (player) Text(ltr("+${if (won) XP_GROUP_WIN else XP_GROUP_LOSS} XP"), style = glowStyle(Palette.cyan, 22), modifier = Modifier.fillMaxWidth())
            VerticalSpace(10.dp)
            // The table.
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                for ((title, wgt) in listOf(tr(R.string.bestiaryscreen_place) to 0.8f, tr(R.string.groupbattlescreen_wizard) to 2.2f, tr(R.string.groupbattlescreen_damage) to 1f, tr(R.string.groupbattlescreen_knockouts) to 1f, tr(R.string.groupbattlescreen_best_combo) to 2f)) {
                    Text(title, color = Palette.dim, fontSize = 11.sp, modifier = Modifier.weight(wgt), textAlign = TextAlign.Center)
                }
            }
            for (r in over.rows) {
                val m = c.member(r.id)
                val mvp = r.id == over.mvp
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (r.id == c.myId) Palette.cyan.copy(alpha = 0.12f) else Color(0x44000000))
                        .border(if (mvp) 1.5.dp else 0.dp, if (mvp) Palette.gold else Color.Transparent, RoundedCornerShape(12.dp))
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                        .testTag("resultRow_${r.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(listOf("🥇", "🥈", "🥉").getOrElse(r.place - 1) { "${r.place}" }, fontSize = 18.sp, modifier = Modifier.weight(0.8f), textAlign = TextAlign.Center)
                    Column(Modifier.weight(2.2f)) {
                        Text((m?.name ?: "?") + if (r.id == c.myId) tr(R.string.groupbattlescreen_you) else "", color = if (c.mode == GroupMode.TEAMS && m != null) Color(GroupClient.TEAM_COLORS[m.team.coerceIn(0, 1)]) else Palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (mvp) Text("⭐ MVP", color = Palette.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("${r.damage.toInt()}", color = Palette.text, fontSize = 14.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    Text("${r.kills}", color = Palette.text, fontSize = 14.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    Text(Combo.byCode(r.bestCombo)?.hebrewName ?: "—", color = if (r.bestCombo != 0) Palette.gold else Palette.dim, fontSize = 11.sp, modifier = Modifier.weight(2f), textAlign = TextAlign.Center, maxLines = 2)
                }
            }
            over.rows.firstOrNull { it.id == over.mvp }?.let { r ->
                VerticalSpace(6.dp)
                Text(
                    tr(R.string.groupbattlescreen_mvp_x_x_damage_x_knockouts, c.name(r.id), r.damage.toInt(), r.kills) + if (r.healing > 0f) tr(R.string.groupbattlescreen_x_healing, r.healing.toInt()) else "",
                    color = Palette.gold, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
            }
            VerticalSpace(12.dp)
            if (over.blow != null) {
                MagicButton(tr(R.string.groupbattlescreen_replay_of_the_final_blow), color = Palette.cyan, height = 50.dp, onClick = onReplay, modifier = Modifier.testTag("replayButton"))
                VerticalSpace(8.dp)
            }
            if (host != null && session != null) {
                MagicButton(tr(R.string.groupbattlescreen_another_round), color = Palette.ember, height = 56.dp, enabled = host.startProblem() == null, modifier = Modifier.testTag("groupAgain")) { session.hostAction { start() } }
                VerticalSpace(8.dp)
                MagicButton(tr(R.string.groupbattlescreen_back_to_the_room), color = Palette.green, height = 50.dp) { session.hostAction { toLobby() } }
                VerticalSpace(8.dp)
            } else {
                Text(tr(R.string.groupbattlescreen_the_host_will_decide_if_there_s_anot), color = Palette.dim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                VerticalSpace(8.dp)
            }
            MagicButton(tr(R.string.duelscreens_exit_to_menu), color = Palette.violet, height = 50.dp, onClick = onExit)
        }
    }
}
