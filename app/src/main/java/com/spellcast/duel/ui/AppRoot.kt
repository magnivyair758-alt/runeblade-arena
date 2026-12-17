package com.spellcast.duel.ui

import android.content.Context
import com.spellcast.duel.recognition.SpellRecognizer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.spellcast.duel.audio.Sfx
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.spellcast.duel.audio.Haptics
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Profile
import com.spellcast.duel.data.ProfileRepository
import com.spellcast.duel.game.Boss
import com.spellcast.duel.game.BossDifficulty
import com.spellcast.duel.game.Difficulty
import com.spellcast.duel.net.NearbyDuel
import kotlinx.coroutines.launch
import com.spellcast.duel.update.showsDialog

/** App-wide singletons. */
object AppGraph {
    lateinit var repo: ProfileRepository
        private set
    /** Self-updater (GitHub Release "latest"). */
    lateinit var updater: com.spellcast.duel.update.Updater
        private set
    private var nearbyInstance: NearbyDuel? = null

    fun init(context: Context) {
        if (!::repo.isInitialized) repo = ProfileRepository(context.applicationContext)
        if (!::updater.isInitialized) updater = com.spellcast.duel.update.Updater(context.applicationContext)
    }

    /** Daily challenge progress made by a match (shown as a banner over any screen). */
    val dailyEvents = kotlinx.coroutines.flow.MutableSharedFlow<com.spellcast.duel.data.ProfileRepository.DailyOutcome>(extraBufferCapacity = 8)

    /** Counts a finished match toward today's challenge (outlives the screen). */
    fun report(r: com.spellcast.duel.game.MatchReport) {
        kotlinx.coroutines.MainScope().launch {
            repo.reportMatch(r)?.let { dailyEvents.tryEmit(it) }
        }
    }

    fun nearby(context: Context): NearbyDuel =
        nearbyInstance ?: NearbyDuel(context.applicationContext).also { nearbyInstance = it }

    private var groupInstance: com.spellcast.duel.net.NearbyGroup? = null

    /** Group battles over Nearby (3–4 phones and spectators). */
    fun nearbyGroup(context: Context): com.spellcast.duel.net.NearbyGroup =
        groupInstance ?: com.spellcast.duel.net.NearbyGroup(context.applicationContext).also { groupInstance = it }

    /** The group battle this phone is in (the room, then the battle), or null. */
    var groupSession by mutableStateOf<com.spellcast.duel.net.GroupSession?>(null)

    /** Leaves the group battle: tells the others, closes the links. */
    fun leaveGroup() {
        groupSession?.close()
        groupSession = null
        groupInstance?.stop()
    }
}

sealed class Screen {
    object Splash : Screen()
    object Menu : Screen()
    data class Hub(val hub: HubKind) : Screen()
    data class Training(val spell: com.spellcast.duel.game.Spell? = null) : Screen()
    object Loadout : Screen()
    object Shop : Screen()
    object Wardrobe : Screen()
    object SpellColors : Screen()
    object AiSelect : Screen()
    data class AiDuel(val difficulty: Difficulty) : Screen()
    object Lobby : Screen()
    object NetDuel : Screen()
    object GroupLobby : Screen()
    object GroupBattle : Screen()
    object Spellbook : Screen()
    data class ProfileEdit(val firstTime: Boolean) : Screen()
    object Settings : Screen()
    object Campaign : Screen()
    data class Bestiary(val start: Boss? = null) : Screen()
    data class BossIntro(val boss: Boss, val hard: Boolean = false) : Screen()
    data class BossRush(val short: Boolean = false, val mega: Boolean = false) : Screen()
    object SurvivalLobby : Screen()
    object Survival : Screen()
    object Daily : Screen()
    object ArenaSelect : Screen()
    /** The guide: the topic list (null) or one topic. */
    data class Guide(val topic: String? = null) : Screen()
    data class GuideSpell(val spell: com.spellcast.duel.game.Spell) : Screen()
    /** [resume]: a fight kept with "שמור ויצא", taken out of the save to go on with. */
    data class BossFight(val boss: Boss, val difficulty: BossDifficulty = BossDifficulty.NORMAL, val resume: String? = null) : Screen()
}

class Navigator(initial: Screen) {
    var stack by mutableStateOf(listOf(initial))
        private set
    val current: Screen get() = stack.last()
    /** Whether the last move went deeper (push) or back; screen transitions slide accordingly. */
    var forward = true
        private set
    fun push(s: Screen) { forward = true; stack = stack + s }
    fun replace(s: Screen) { forward = true; stack = stack.dropLast(1) + s }
    fun back() { if (stack.size > 1) { forward = false; stack = stack.dropLast(1) } }
    fun home() { forward = false; stack = listOf(Screen.Menu) }
}

@Composable
fun AppRoot() {
    val nav = remember { Navigator(Screen.Splash) }
    val rootScope = rememberCoroutineScope()
    val profile by AppGraph.repo.profile.collectAsState(initial = Profile(created = true))

    // Keep audio / haptics in sync with settings.
    // Recognition settings: precision and the player's own drawings ("למד את הצורות שלי").
    SpellRecognizer.precision = profile.precision
    SpellRecognizer.setPersonal(profile.customShapes)
    LaunchedEffect(profile.sfxVolume, profile.musicVolume, profile.voiceVolume, profile.haptics) {
        SoundEngine.setVolumes(profile.musicVolume, profile.sfxVolume, profile.voiceVolume)
        Haptics.enabled = profile.haptics
    }

    BackHandler(enabled = nav.stack.size > 1) { nav.back() }

    // Updates: checked on start and when the app comes back (at most once every few hours),
    // and continued after the player allows "install unknown apps" in Android's settings.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) AppGraph.updater.onResume()
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val update by AppGraph.updater.state.collectAsState()

    CompositionLocalProvider(LocalLayoutDirection provides if (com.spellcast.duel.Lang.isHebrew) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        CompositionLocalProvider(LocalGuide provides { topic -> nav.push(Screen.Guide(topic)) }) {
        SpellcastTheme {
          Box(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = nav.current,
                transitionSpec = {
                    // Between menus the new screen also grows in slightly (a soft "zoom" into it); screens with
                    // a camera or a game surface only fade, since scaling a live surface can stutter.
                    if (initialState.isMenu() && targetState.isMenu()) {
                        // Deeper screens slide in from the reading direction's end, going back slides the other way.
                        val sign = (if (nav.forward) 1 else -1) * (if (com.spellcast.duel.Lang.isHebrew) -1 else 1)
                        val ease = androidx.compose.animation.core.FastOutSlowInEasing
                        (fadeIn(tween(300)) +
                            androidx.compose.animation.slideInHorizontally(tween(360, easing = ease)) { w -> sign * w / 5 } +
                            androidx.compose.animation.scaleIn(tween(360, easing = ease), initialScale = 0.97f)) togetherWith
                            (fadeOut(tween(220)) +
                                androidx.compose.animation.slideOutHorizontally(tween(300, easing = ease)) { w -> -sign * w / 6 } +
                                androidx.compose.animation.scaleOut(tween(300), targetScale = 0.98f))
                    } else {
                        fadeIn(tween(350)) togetherWith fadeOut(tween(250))
                    }
                },
                label = "nav",
            ) { screen ->
                when (screen) {
                    Screen.Splash -> SplashScreen {
                        nav.replace(Screen.Menu)
                        if (!profile.created) nav.push(Screen.ProfileEdit(firstTime = true))
                    }
                    Screen.Menu -> MenuScreen(profile, nav)
                    is Screen.Hub -> HubScreen(screen.hub, profile, nav)
                    is Screen.Training -> TrainingScreen(profile, screen.spell) { nav.back() }
                    Screen.Loadout -> LoadoutScreen(profile) { nav.back() }
                    Screen.Shop -> ShopScreen(profile) { nav.back() }
                    Screen.Wardrobe -> WardrobeScreen(profile, onColors = { nav.push(Screen.SpellColors) }) { nav.back() }
                    Screen.SpellColors -> SpellColorsScreen(profile) { nav.back() }
                    Screen.AiSelect -> AiSelectScreen(profile, onBack = { nav.back() }, onArena = { nav.push(Screen.ArenaSelect) }, onLoadout = { nav.push(Screen.Loadout) }) { nav.push(Screen.AiDuel(it)) }
                    Screen.ArenaSelect -> ArenaSelectScreen(profile) { nav.back() }
                    is Screen.AiDuel -> AiDuelScreen(profile, screen.difficulty, onExit = { nav.home() })
                    Screen.Lobby -> LobbyScreen(profile, onBack = { nav.back() }, onStart = { nav.push(Screen.NetDuel) }, onArena = { nav.push(Screen.ArenaSelect) }, onLoadout = { nav.push(Screen.Loadout) })
                    Screen.NetDuel -> NetDuelScreen(profile, onExit = { nav.home() })
                    Screen.GroupLobby -> GroupLobbyScreen(profile, onBack = { nav.back() }, onArena = { nav.push(Screen.ArenaSelect) }, onBattle = { nav.push(Screen.GroupBattle) })
                    Screen.GroupBattle -> GroupBattleScreen(profile, onRoom = { nav.back() }, onExit = { AppGraph.leaveGroup(); nav.home() })
                    Screen.Spellbook -> SpellbookScreen(profile) { nav.back() }
                    is Screen.ProfileEdit -> ProfileScreen(profile, screen.firstTime, onWardrobe = { nav.push(Screen.Wardrobe) }) { nav.back() }
                    Screen.Settings -> SettingsScreen(profile, update, onLoadout = { nav.push(Screen.Loadout) }) { nav.back() }
                    Screen.Campaign -> CampaignMapScreen(profile, onBack = { nav.back() }, onRush = { short -> nav.push(Screen.BossRush(short)) }, onMegaRush = { nav.push(Screen.BossRush(mega = true)) }, onBestiary = { nav.push(Screen.Bestiary()) }, onContinue = {
                        rootScope.launch {
                            val json = AppGraph.repo.takeSavedFight()
                            val s = com.spellcast.duel.game.FightSave.summary(json)
                            if (json != null && s != null) nav.push(Screen.BossFight(s.boss, s.difficulty, json))
                        }
                    }) { b, hard ->
                        nav.push(Screen.BossIntro(b, hard))
                    }
                    is Screen.BossIntro -> BossIntroScreen(profile, screen.boss, screen.hard, onBack = { nav.back() }, onLoadout = { nav.push(Screen.Loadout) }) { d -> nav.replace(Screen.BossFight(screen.boss, d)) }
                    is Screen.Guide -> GuideScreen(profile, screen.topic, open = { nav.push(it) }) { nav.back() }
                    is Screen.GuideSpell -> GuideSpellScreen(profile, screen.spell, open = { nav.push(it) }) { nav.back() }
                    is Screen.Bestiary -> BestiaryScreen(profile, screen.start) { nav.back() }
                    is Screen.BossRush -> BossRushScreen(profile, screen.short, onExit = { nav.back() }, mega = screen.mega)
                    Screen.SurvivalLobby -> SurvivalLobbyScreen(profile, onBack = { nav.back() }, onLoadout = { nav.push(Screen.Loadout) }, onStart = { nav.push(Screen.Survival) })
                    Screen.Survival -> SurvivalScreen(profile, onExit = { nav.back() })
                    Screen.Daily -> DailyScreen(profile, onBack = { nav.back() }, onLoadout = { nav.push(Screen.Loadout) }) { goal ->
                        nav.push(
                            when (goal) {
                                com.spellcast.duel.game.ChallengeGoal.SURVIVAL -> Screen.SurvivalLobby
                                com.spellcast.duel.game.ChallengeGoal.CAMPAIGN -> Screen.Campaign
                                else -> Screen.AiSelect
                            }
                        )
                    }
                    is Screen.BossFight -> BossFightScreen(
                        profile, screen.boss, screen.difficulty,
                        onExit = { nav.back() }, resume = screen.resume,
                        onRetryEasy = { nav.replace(Screen.BossFight(screen.boss, BossDifficulty.EASY)) },
                    )
                }
            }
            DailyToast()
            // Newly unlocked spells are introduced one by one on the main menu.
            val fresh = profile.newSpells
            val newSpellShown = nav.current == Screen.Menu && profile.created && fresh.isNotEmpty()
            if (newSpellShown) {
                val sp = fresh.first()
                val scope = rememberCoroutineScope()
                NewSpellOverlay(
                    sp, fresh.size - 1,
                    onTrain = { scope.launch { AppGraph.repo.markSpellsSeen(listOf(sp)) }; nav.push(Screen.Training(sp)) },
                    onDone = { SoundEngine.play(Sfx.CLICK, 0.5f); scope.launch { AppGraph.repo.markSpellsSeen(listOf(sp)) } },
                )
            }
            // "גרסה חדשה זמינה!" waits for a menu: it never interrupts a duel, a lobby or training.
            if (nav.current.isMenu() && !newSpellShown && update.showsDialog) {
                UpdateDialog(update, AppGraph.updater)
            }
          }
        }
        }
    }
}
