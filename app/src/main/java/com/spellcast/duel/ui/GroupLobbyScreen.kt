package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.spellcast.duel.game.Gear
import com.spellcast.duel.game.GroupClient
import com.spellcast.duel.game.GroupHost
import com.spellcast.duel.game.MenuScene
import com.spellcast.duel.net.GroupMember
import com.spellcast.duel.net.GroupMode
import com.spellcast.duel.net.GroupMsg
import com.spellcast.duel.net.GroupSession
import com.spellcast.duel.net.MemberRole
import com.spellcast.duel.net.NearbyGroup
import kotlinx.coroutines.launch

/** This phone's wizard as a room member. */
fun groupMember(profile: Profile) = GroupMember(
    0, profile.name, profile.robe, profile.glow, profile.level,
    profile.gear.hat.id, profile.gear.robe.id, profile.gear.staff.id, profile.spellPalette.encode(),
    upgrades = profile.upgrades.encode(),
)

fun groupJoin(profile: Profile, spectator: Boolean) = GroupMsg.Join(
    profile.name, profile.robe, profile.glow, profile.level,
    profile.gear.hat.id, profile.gear.robe.id, profile.gear.staff.id, profile.spellPalette.encode(),
    spectator, GroupHost.PROTOCOL_VERSION, profile.upgrades.encode(),
)

/**
 * Subscribes the calling composable to every change of the client. (Composables that take the
 * client as a parameter are skipped when it is the same object, so each one observes it itself.)
 */
@Composable
internal fun GroupClient.observe(): Int = rev.collectAsState().value

/** Recomposes on every change of the session (and runs it every frame). */
@Composable
internal fun rememberGroupRev(session: GroupSession): Int {
    val rev by session.client.rev.collectAsState()
    FrameTicker(session) { dt -> session.tick(dt) }
    return rev
}

/** Open a room, join one (to play or to watch), or practice with bots. */
@Composable
fun GroupLobbyScreen(profile: Profile, onBack: () -> Unit, onArena: () -> Unit, onBattle: () -> Unit) {
    val context = LocalContext.current
    val scene = remember { MenuScene(context) }
    val session = AppGraph.groupSession
    // Host / join / watch need Nearby (and its permissions); practice doesn't.
    var nearbyAction by remember { mutableStateOf<String?>(null) }
    val leave = { AppGraph.leaveGroup(); nearbyAction = null }
    // Back from a room or a search leaves it (back from the menu here goes back as usual).
    androidx.activity.compose.BackHandler(enabled = session != null || nearbyAction != null) { leave() }

    Box(Modifier.fillMaxSize().background(Palette.night)) {
        GameSurface(scene, Modifier.fillMaxSize())
        when {
            session != null -> GroupRoom(profile, session, onLeave = leave, onArena = onArena, onBattle = onBattle)
            nearbyAction != null -> NearbyPermissionGate(onBack = { nearbyAction = null }) {
                GroupSearch(profile, nearbyAction!!, onCancel = leave)
            }
            else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                ScreenHeader(tr(R.string.grouplobbyscreen_group_battle), onBack = onBack, help = "group", emblem = EmblemKind.GROUP, tint = SectionTint.group)
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(tr(R.string.grouplobbyscreen_your_wizard_x_level_x, profile.name, profile.level), color = Palette.text, fontSize = 17.sp)
                    MagicButton(tr(R.string.grouplobbyscreen_open_a_room), sub = tr(R.string.grouplobbyscreen_friends_join_you_with_the_room_code), color = Palette.ember, height = 72.dp) { nearbyAction = "host" }
                    MagicButton(tr(R.string.grouplobbyscreen_join_a_room), sub = tr(R.string.grouplobbyscreen_find_a_room_a_friend_opened), color = Palette.cyan, height = 72.dp) { nearbyAction = "join" }
                    MagicButton(tr(R.string.grouplobbyscreen_watch_a_fight), sub = tr(R.string.grouplobbyscreen_join_as_a_spectator_no_fighting), color = Palette.violet, height = 72.dp) { nearbyAction = "watch" }
                    MagicButton(tr(R.string.grouplobbyscreen_practice_with_bots), sub = tr(R.string.grouplobbyscreen_on_this_phone_only), color = Palette.green, height = 72.dp, modifier = Modifier.testTag("groupPractice")) {
                        AppGraph.groupSession = GroupSession.host(groupMember(profile), code = "")
                    }
                    Panel(Modifier.fillMaxWidth()) {
                        Text(tr(R.string.grouplobbyscreen_how_does_it_work), color = Palette.gold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            tr(R.string.grouplobbyscreen_1_one_phone_taps_open_a_room_and_get) +
                                tr(R.string.grouplobbyscreen_2_friends_tap_join_a_room_and_pick_t) +
                                tr(R.string.grouplobbyscreen_3_the_host_picks_a_mode_2_vs_2_or_fr) +
                                tr(R.string.grouplobbyscreen_empty_spots_can_be_filled_with_bots) +
                                tr(R.string.grouplobbyscreen_bluetooth_and_wi_fi_need_to_be_on_no),
                            color = Palette.text, fontSize = 14.sp,
                        )
                    }
                    VerticalSpace(24.dp)
                }
            }
        }
    }
}

/** Looking for rooms nearby (or opening one). */
@Composable
private fun GroupSearch(profile: Profile, action: String, onCancel: () -> Unit) {
    val context = LocalContext.current
    val ng = remember { AppGraph.nearbyGroup(context) }
    val state by ng.state.collectAsState()
    val rooms by ng.rooms.collectAsState()
    val ngSession by ng.session.collectAsState()
    LaunchedEffect(action) {
        AppGraph.nearby(context).stop()
        when (action) {
            "host" -> AppGraph.groupSession = ng.host(groupMember(profile))
            else -> ng.search(groupJoin(profile, spectator = action == "watch"))
        }
    }
    // A guest's session starts once the host accepted the link.
    LaunchedEffect(ngSession) { if (ngSession != null) AppGraph.groupSession = ngSession }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader(if (action == "watch") tr(R.string.grouplobbyscreen_watching_a_fight) else tr(R.string.grouplobbyscreen_joining_a_room), onBack = onCancel)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (val s = state) {
                is NearbyGroup.State.Lost -> {
                    Text(s.message, color = Palette.red, fontSize = 15.sp)
                    MagicButton(tr(R.string.campaignscreens_try_again), color = Palette.cyan, height = 56.dp) { ng.search(groupJoin(profile, spectator = action == "watch")) }
                }
                is NearbyGroup.State.Connecting -> Text(tr(R.string.grouplobbyscreen_connecting_to_room_x, s.room.code), style = glowStyle(Palette.cyan, 22), modifier = Modifier.fillMaxWidth())
                else -> {
                    Text(tr(R.string.grouplobbyscreen_looking_for_rooms), style = glowStyle(Palette.violet, 24), modifier = Modifier.fillMaxWidth())
                    Text(tr(R.string.grouplobbyscreen_pick_the_room_with_the_code_shown_on), color = Palette.dim, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    if (rooms.isEmpty()) Text(tr(R.string.grouplobbyscreen_no_rooms_found_nearby_yet), color = Palette.dim, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    for (r in rooms) {
                        Panel(
                            Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                SoundEngine.play(Sfx.CLICK); ng.connect(r)
                            },
                            border = Palette.cyan,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.code, style = glowStyle(Palette.gold, 30))
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(tr(R.string.grouplobbyscreen_x_s_room, r.hostName), color = Palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Text(if (action == "watch") tr(R.string.grouplobbyscreen_tap_to_watch) else tr(R.string.grouplobbyscreen_tap_to_join), color = Palette.dim, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
            MagicButton(tr(R.string.grouplobbyscreen_cancel), color = Palette.violet, height = 52.dp, onClick = onCancel)
        }
    }
}

/** The room: code, mode, who's in, bots, and the start button. */
@Composable
private fun GroupRoom(profile: Profile, session: GroupSession, onLeave: () -> Unit, onArena: () -> Unit, onBattle: () -> Unit) {
    rememberGroupRev(session)
    val c = session.client
    val host = session.host
    val seenRound = remember { c.round }
    LaunchedEffect(c.round, c.phase) {
        if (c.phase == GroupClient.Phase.FIGHT && c.round != seenRound) onBattle()
    }
    LaunchedEffect(profile.arena) { session.hostAction { arena = profile.arena.ordinal } }
    // The host's saved "fair battle" choice is the room's.
    LaunchedEffect(profile.fairPlay) { session.hostAction { setFairPlay(profile.fairPlay) } }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val practice = host != null && host.code.isEmpty()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader(if (practice) tr(R.string.grouplobbyscreen_group_practice) else tr(R.string.grouplobbyscreen_battle_room), onBack = onLeave)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (c.hostLost) {
                Panel(Modifier.fillMaxWidth(), border = Palette.red) {
                    Text(tr(R.string.grouplobbyscreen_the_host_closed_the_room), style = glowStyle(Palette.red, 24), modifier = Modifier.fillMaxWidth())
                    VerticalSpace(8.dp)
                    MagicButton(tr(R.string.theme_back), color = Palette.violet, height = 52.dp, onClick = onLeave)
                }
                return@Column
            }
            if (c.welcome == -1) {
                Panel(Modifier.fillMaxWidth(), border = Palette.red) {
                    Text(tr(R.string.grouplobbyscreen_can_t_join), style = glowStyle(Palette.red, 24), modifier = Modifier.fillMaxWidth())
                    Text(tr(R.string.grouplobbyscreen_the_room_is_full_or_the_phones_have), color = Palette.text, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    VerticalSpace(8.dp)
                    MagicButton(tr(R.string.theme_back), color = Palette.violet, height = 52.dp, onClick = onLeave)
                }
                return@Column
            }
            if (!practice) {
                Panel(Modifier.fillMaxWidth(), border = Palette.gold) {
                    Text(tr(R.string.grouplobbyscreen_room_code), color = Palette.dim, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Text(c.code.ifEmpty { "…" }, style = glowStyle(Palette.gold, 48), modifier = Modifier.fillMaxWidth().testTag("roomCode"))
                    Text(
                        if (host != null) tr(R.string.grouplobbyscreen_friends_pick_the_room_with_this_code) else tr(R.string.grouplobbyscreen_connected_to_the_room_waiting_for_th),
                        color = Palette.text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    )
                }
            }
            // The mode.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (m in GroupMode.entries) {
                    val sel = c.mode == m
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .tabFrame(sel, Palette.gold, 16.dp)
                            .alpha(if (sel || host != null) 1f else 0.5f)
                            .clickable(enabled = host != null) { SoundEngine.play(Sfx.CLICK, 0.5f); session.hostAction { setMode(m) } }
                            .padding(vertical = 10.dp, horizontal = 6.dp)
                            .testTag("mode_${m.name}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(if (m == GroupMode.TEAMS) "🤝" else "⚔", fontSize = 22.sp)
                        Text(m.hebrewName, color = if (sel) Palette.gold else Palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(m.sub, color = Palette.dim, fontSize = 11.sp, textAlign = TextAlign.Center)
                    }
                }
            }
            FairPlayChip(
                c.fairPlay,
                onToggle = if (host != null) ({ scope.launch { AppGraph.repo.setFairPlay(!profile.fairPlay) } }) else null,
                note = if (!c.fairPlay && !c.upgradesCount) FAIR_PLAY_FORCED_NOTE else null,
            )
            // The wizards.
            val fighters = c.fighters
            for (row in (0 until GroupMember.MAX_FIGHTERS).chunked(2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (seat in row) {
                        val m = fighters.firstOrNull { it.id == seat }
                        if (m != null) MemberCard(m, c, host, session, Modifier.weight(1f))
                        else EmptySeat(host != null, Modifier.weight(1f)) { session.hostAction { addBot() } }
                    }
                }
            }
            val watchers = c.members.filter { !it.fighter }
            Text(
                if (watchers.isEmpty()) tr(R.string.grouplobbyscreen_no_spectators_yet) else tr(R.string.grouplobbyscreen_spectators) + watchers.joinToString("، ") { it.name + if (it.id == c.myId) tr(R.string.groupbattlescreen_you) else "" },
                color = Palette.dim, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
            if (host != null) {
                ArenaChip(profile, label = tr(R.string.grouplobbyscreen_arena), onClick = onArena)
                val problem = host.startProblem()
                if (problem != null) Text(problem, color = Palette.gold, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                MagicButton(tr(R.string.grouplobbyscreen_start_the_fight), color = Palette.ember, enabled = problem == null, modifier = Modifier.testTag("groupStart")) {
                    session.hostAction { arena = profile.arena.ordinal; start() }
                }
            } else {
                Text(
                    if (c.spectating) tr(R.string.grouplobbyscreen_you_ll_watch_the_fight_as_soon_as_th) else tr(R.string.grouplobbyscreen_waiting_for_the_host_to_start_the_fi),
                    style = glowStyle(Palette.cyan, 18), modifier = Modifier.fillMaxWidth(),
                )
            }
            MagicButton(tr(R.string.grouplobbyscreen_leave_the_room), color = Palette.violet, height = 50.dp, onClick = onLeave)
            VerticalSpace(24.dp)
        }
    }
}

@Composable
private fun MemberCard(m: GroupMember, c: GroupClient, host: GroupHost?, session: GroupSession, modifier: Modifier) {
    c.observe()
    val teams = c.mode == GroupMode.TEAMS
    val teamColor = Color(GroupClient.TEAM_COLORS[m.team.coerceIn(0, 1)])
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x88140A24))
            .border(if (m.id == c.myId) 2.dp else 1.dp, if (teams) teamColor else if (m.id == c.myId) Palette.cyan else Palette.violet.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(8.dp)
            .testTag("member_${m.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            WizardPortrait(
                WizardColors.allRobes.getOrElse(m.robe) { WizardColors.allRobes[0] },
                WizardColors.allGlows.getOrElse(m.glow) { WizardColors.allGlows[0] },
                Modifier.size(78.dp), Gear.of(m.hat, m.robeStyle, m.staff),
            )
            if (host != null && m.role == MemberRole.BOT) {
                Box(
                    Modifier.align(Alignment.TopStart).size(26.dp).clip(CircleShape).background(Color(0xAA000000))
                        .clickable { SoundEngine.play(Sfx.CLICK, 0.4f); session.hostAction { remove(m.id) } }
                        .testTag("removeBot_${m.id}"),
                    contentAlignment = Alignment.Center,
                ) { Text("✕", color = Palette.red, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Text(m.name + if (m.id == c.myId) tr(R.string.groupbattlescreen_you) else "", color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(
            when {
                m.role == MemberRole.BOT -> tr(R.string.grouplobbyscreen_bot)
                m.id == 0 -> tr(R.string.grouplobbyscreen_host_level_x, m.level)
                else -> tr(R.string.duelscreens_level_x, m.level)
            },
            color = Palette.dim, fontSize = 12.sp,
        )
        if (m.role != MemberRole.BOT) {
            Text(
                tr(R.string.lobby_upgrades_x, ltr("${com.spellcast.duel.game.UpgradeSet.parse(m.upgrades).totalLevel}")),
                color = Palette.gold.copy(alpha = 0.85f), fontSize = 12.sp, modifier = Modifier.testTag("upgrades_${m.id}"),
            )
        }
        if (teams) {
            Text(
                GroupClient.TEAM_NAMES[m.team.coerceIn(0, 1)] + if (host != null) " ⇄" else "",
                color = teamColor, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = host != null) { SoundEngine.play(Sfx.CLICK, 0.4f); session.hostAction { switchTeam(m.id) } }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .testTag("team_${m.id}"),
            )
        }
    }
}

@Composable
private fun EmptySeat(canAddBot: Boolean, modifier: Modifier, onAddBot: () -> Unit) {
    Column(
        modifier.height(150.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x44000000))
            .border(1.dp, Palette.dim.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .clickable(enabled = canAddBot) { SoundEngine.play(Sfx.CLICK, 0.5f); onAddBot() }
            .padding(8.dp)
            .testTag(if (canAddBot) "addBot" else "emptySeat"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(if (canAddBot) "🤖" else "⌛", fontSize = 30.sp)
        Text(tr(R.string.grouplobbyscreen_empty_spot), color = Palette.dim, fontSize = 14.sp)
        if (canAddBot) Text(tr(R.string.grouplobbyscreen_add_a_bot), color = Palette.green, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
