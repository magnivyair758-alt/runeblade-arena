package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Profile
import com.spellcast.duel.game.MenuScene
import com.spellcast.duel.game.Spell
import com.spellcast.duel.net.LinkState
import com.spellcast.duel.net.NearbyDuel
import com.spellcast.duel.net.NetMsg
import kotlinx.coroutines.launch

/** Host or join a local duel; confirm the connection with the authentication code. */
@Composable
fun LobbyScreen(profile: Profile, onBack: () -> Unit, onStart: () -> Unit, onArena: () -> Unit = {}, onLoadout: (() -> Unit)? = null) {
    NearbyPermissionGate(onBack) { LobbyContent(profile, onBack, onStart, onArena, onLoadout) }
}

@Composable
private fun LobbyContent(profile: Profile, onBack: () -> Unit, onStart: () -> Unit, onArena: () -> Unit, onLoadout: (() -> Unit)?) {
    val context = LocalContext.current
    val nearby = remember { AppGraph.nearby(context) }
    val state by nearby.state.collectAsState()
    val endpoints by nearby.endpoints.collectAsState()
    val peer by nearby.peer.collectAsState()
    val starts by nearby.starts.collectAsState()
    val netArena by nearby.arena.collectAsState()
    // If this phone hosts, its arena is the one both phones play in.
    LaunchedEffect(profile.arena) { nearby.hostArena = profile.arena.ordinal }
    val initialStarts = remember { starts }
    var startedDuel by remember { mutableStateOf(false) }
    val scene = remember { MenuScene(context) }
    val hello = NetMsg.Hello(
        profile.name, profile.robe, profile.glow, profile.level, NearbyDuel.PROTOCOL_VERSION,
        profile.gear.hat.id, profile.gear.robe.id, profile.gear.staff.id, profile.spellPalette.encode(),
        profile.upgrades.encode(), if (profile.fairPlay) NetMsg.FAIR_ON else NetMsg.FAIR_OFF,
        com.spellcast.duel.BuildConfig.VERSION_CODE,
    )
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(starts) {
        if (starts != initialStarts && state is LinkState.Connected) {
            startedDuel = true
            onStart()
        }
    }
    DisposableEffect(Unit) {
        onDispose { if (!startedDuel) nearby.stop() }
    }

    Box(Modifier.fillMaxSize().background(Palette.night)) {
        GameSurface(scene, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(tr(R.string.lobbyscreen_local_duel), onBack = { nearby.stop(); onBack() }, help = "local", emblem = EmblemKind.DUEL, tint = SectionTint.duel)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (val s = state) {
                    LinkState.Idle, is LinkState.Failed, is LinkState.Disconnected -> {
                        Text(tr(R.string.grouplobbyscreen_your_wizard_x_level_x, profile.name, profile.level), color = Palette.text, fontSize = 17.sp)
                        if (s is LinkState.Failed) Text(s.message, color = Palette.red, fontSize = 15.sp)
                        if (s is LinkState.Disconnected) Text(tr(R.string.lobbyscreen_the_connection_with_x_was_lost, s.peerName), color = Palette.red, fontSize = 15.sp)
                        ArenaChip(profile, label = tr(R.string.lobbyscreen_your_arena_when_you_open_the_arena), onClick = onArena)
                        LoadoutQuickSwitch(profile, onLoadout)
                        FairPlayChip(profile.fairPlay, onToggle = { scope.launch { AppGraph.repo.setFairPlay(!profile.fairPlay) } })
                        UpgradeTotal(tr(R.string.lobby_your_upgrades_total_level_x, ltr("${profile.upgrades.totalLevel}")), "upgradeTotal_me")
                        Text(tr(R.string.lobbyscreen_the_setting_of_whoever_opens_the_are), color = Palette.dim, fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        MagicButton(tr(R.string.lobbyscreen_open_an_arena), sub = tr(R.string.lobbyscreen_your_friend_will_join_you), color = Palette.ember, height = 76.dp) { nearby.host(hello) }
                        MagicButton(tr(R.string.lobbyscreen_join_an_arena), sub = tr(R.string.lobbyscreen_find_an_arena_a_friend_opened), color = Palette.cyan, height = 76.dp) { nearby.join(hello) }
                        Panel(Modifier.fillMaxWidth()) {
                            Text(tr(R.string.grouplobbyscreen_how_does_it_work), color = Palette.gold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(
                                tr(R.string.lobbyscreen_1_one_phone_taps_open_an_arena_2_the),
                                color = Palette.text, fontSize = 14.sp,
                            )
                        }
                    }
                    LinkState.Advertising -> {
                        Searching(tr(R.string.lobbyscreen_the_arena_is_open), tr(R.string.lobbyscreen_waiting_for_a_wizard_to_join_your_na, profile.name))
                        Text(tr(R.string.lobbyscreen_fighting_in_x_x, profile.arena.emoji, profile.arena.hebrewName), color = Color(profile.arena.accent), fontSize = 16.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        FairPlayChip(nearby.localHello?.fairPlay != NetMsg.FAIR_OFF, onToggle = null)
                        MagicButton(tr(R.string.grouplobbyscreen_cancel), color = Palette.violet, height = 52.dp) { nearby.stop() }
                    }
                    LinkState.Discovering -> {
                        Searching(tr(R.string.lobbyscreen_looking_for_arenas), tr(R.string.lobbyscreen_make_sure_your_friend_tapped_open_an))
                        if (endpoints.isEmpty()) {
                            Text(tr(R.string.lobbyscreen_no_wizards_found_nearby_yet), color = Palette.dim, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        }
                        for (ep in endpoints) {
                            Panel(
                                Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                    SoundEngine.play(Sfx.CLICK); nearby.connectTo(ep)
                                },
                                border = Palette.cyan,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RuneIcon(Spell.METEOR, Modifier.size(40.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(ep.name, color = Palette.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                        Text(tr(R.string.lobbyscreen_tap_to_connect), color = Palette.dim, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                        MagicButton(tr(R.string.grouplobbyscreen_cancel), color = Palette.violet, height = 52.dp) { nearby.stop() }
                    }
                    is LinkState.Authenticating -> {
                        Panel(Modifier.fillMaxWidth(), border = Palette.gold) {
                            Text(tr(R.string.lobbyscreen_connecting_to_x, s.peerName), style = glowStyle(Palette.gold, 22), modifier = Modifier.fillMaxWidth())
                            VerticalSpace(10.dp)
                            Text(tr(R.string.lobbyscreen_make_sure_this_code_appears_on_both), color = Palette.text, fontSize = 15.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                            Text(s.digits, style = glowStyle(Palette.cyan, 56), modifier = Modifier.fillMaxWidth())
                            VerticalSpace(10.dp)
                            if (s.accepted) {
                                Text(tr(R.string.lobbyscreen_confirmed_waiting_for_x_to_confirm_t, s.peerName), color = Palette.green, fontSize = 15.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                            } else {
                                MagicButton(tr(R.string.lobbyscreen_the_code_matches_confirm), color = Palette.green) { nearby.acceptAuth() }
                                VerticalSpace(8.dp)
                                MagicButton(tr(R.string.lobbyscreen_reject), color = Palette.red, height = 50.dp) { nearby.rejectAuth() }
                            }
                        }
                    }
                    is LinkState.Connected -> {
                        Searching(tr(R.string.lobbyscreen_connected_to_x, s.peerName), if (peer == null) tr(R.string.lobbyscreen_exchanging_wizard_details) else tr(R.string.groupbattlescreen_the_fight_begins))
                        peer?.let { p ->
                            Text(tr(R.string.lobbyscreen_x_level_x, p.name, p.level), color = Palette.gold, fontSize = 18.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                            UpgradeTotal(tr(R.string.lobby_your_upgrades_total_level_x, ltr("${profile.upgrades.totalLevel}")), "upgradeTotal_me")
                            UpgradeTotal(
                                tr(R.string.lobby_x_upgrades_total_level_x, p.name, ltr("${com.spellcast.duel.game.UpgradeSet.parse(p.upgrades).totalLevel}")),
                                "upgradeTotal_peer",
                            )
                        }
                        val a = if (netArena >= 0) com.spellcast.duel.game.Arena.byId(netArena) else if (nearby.isHost) profile.arena else null
                        a?.let { Text(tr(R.string.lobbyscreen_arena_x_x, it.emoji, it.hebrewName), color = Color(it.accent), fontSize = 16.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
                        peer?.let { p ->
                            val hostHello = if (nearby.isHost) nearby.localHello else p
                            val hostFair = hostHello?.fairPlay != NetMsg.FAIR_OFF
                            FairPlayChip(
                                hostFair || !nearby.upgradesCount, onToggle = null,
                                note = if (!hostFair && !nearby.upgradesCount) FAIR_PLAY_FORCED_NOTE else null,
                            )
                        }
                    }
                }
                ReportProblemLink()
                VerticalSpace(24.dp)
            }
        }
    }
}

/** "✨ Your upgrades: total level 12" (all spell upgrade levels together). */
@Composable
private fun UpgradeTotal(text: String, tag: String) {
    Text(text, color = Palette.gold.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.fillMaxWidth().testTag(tag), textAlign = TextAlign.Center)
}

@Composable
private fun Searching(title: String, sub: String) {
    Panel(Modifier.fillMaxWidth(), border = Palette.violet) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val t by androidx.compose.animation.core.rememberInfiniteTransition(label = "search").animateFloat(
                initialValue = 0f, targetValue = 1f,
                animationSpec = androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1800)),
                label = "rune",
            )
            RuneIcon(Spell.VORTEX, Modifier.size(110.dp), progress = t)
        }
        Text(title, style = glowStyle(Palette.violet, 24), modifier = Modifier.fillMaxWidth())
        Text(sub, color = Palette.dim, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}
