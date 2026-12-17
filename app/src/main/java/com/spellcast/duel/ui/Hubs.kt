package com.spellcast.duel.ui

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.BuildConfig
import com.spellcast.duel.R
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Profile
import com.spellcast.duel.data.Progression
import com.spellcast.duel.game.Boss
import com.spellcast.duel.game.Chapter
import com.spellcast.duel.tr

/** The four hubs the main screen opens; each groups related screens under one themed banner. */
enum class HubKind(val emblem: EmblemKind, val tint: Color) {
    PLAY(EmblemKind.PLAY, Color(0xFFE0503A)),
    MULTI(EmblemKind.MULTIPLAYER, Color(0xFF3F86E8)),
    SPELLBOOK(EmblemKind.SPELLBOOK, Color(0xFF9A5AE6)),
    SHOP(EmblemKind.SHOP, Color(0xFF2FC4C8));

    val title: String
        get() = when (this) {
            PLAY -> tr(R.string.hub_play)
            MULTI -> tr(R.string.hub_multi)
            SPELLBOOK -> tr(R.string.menuscreens_spellbook)
            SHOP -> tr(R.string.hub_shop)
        }
    val sub: String
        get() = when (this) {
            PLAY -> tr(R.string.hub_play_sub)
            MULTI -> tr(R.string.hub_multi_sub)
            SPELLBOOK -> tr(R.string.hub_spellbook_sub)
            SHOP -> tr(R.string.hub_shop_sub)
        }
}

/** Section colors, shared by the main screen and the hubs. */
object SectionTint {
    val daily = Color(0xFFF07A1E)
    val training = Color(0xFF3FAF55)
    val journey = Color(0xFFE0A830)
    val survival = Color(0xFFD8342E)
    val ai = Color(0xFFC0783A)
    val duel = Color(0xFF3F86E8)
    val group = Color(0xFF3FAF55)
    val spellbook = Color(0xFF9A5AE6)
    val spells = Color(0xFF7A62E8)
    val shop = Color(0xFF2FC4C8)
    val wardrobe = Color(0xFFB8862E)
    val colors = Color(0xFFE05AAE)
    val settings = Color(0xFF8A90A8)
    val guide = Color(0xFF3FA8D8)
}

// ----------------------------------------------------------------------
// Building blocks
// ----------------------------------------------------------------------

/**
 * A big themed banner: an ornate frame in [tint] with a slow light sweep, the title in the
 * display font, a line below it and the section's illustrated emblem at the side.
 */
@Composable
fun SectionBanner(
    title: String,
    sub: String?,
    emblem: EmblemKind,
    tint: Color,
    modifier: Modifier = Modifier,
    height: Dp = 92.dp,
    badge: String? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val sweep by rememberInfiniteTransition(label = "sweep").animateFloat(
        -0.6f, 1.8f, infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "s",
    )
    val light = lerp(tint, Color.White, 0.45f)
    Box(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .pressScale(interaction)
                .ornateFrame(tint, 18.dp, glow = 0.55f)
                .drawBehind {
                    // A diagonal band of light crossing the field now and then.
                    val e = 5.dp.toPx()
                    clipRect(e, e, size.width - e, size.height - e) {
                        val x = sweep * size.width
                        drawRect(
                            Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent),
                                Offset(x - size.height, 0f), Offset(x, size.height),
                            ),
                        )
                    }
                }
                .clickable(interactionSource = interaction, indication = null) {
                    SoundEngine.play(Sfx.CLICK, 0.6f)
                    onClick()
                }
                .padding(start = 18.dp, end = 6.dp),
        ) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    TitleText(title, light, if (height >= 100.dp) 26 else 23, align = TextAlign.Start)
                    if (sub != null) Text(
                        sub, color = Palette.text.copy(alpha = 0.82f), fontSize = 13.sp, lineHeight = 16.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Emblem(emblem, Modifier.size(height + 4.dp))
            }
        }
        if (badge != null) Badge(badge, Modifier.align(Alignment.TopStart).offset(x = (-4).dp, y = (-6).dp))
    }
}

/** A round pulsing badge ("!", a count, a gift). */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier) {
    val pulse by rememberInfiniteTransition(label = "badge").animateFloat(
        0.88f, 1.15f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "p",
    )
    Box(
        modifier.scale(pulse).size(28.dp).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFFFFE08A), Color(0xFFFF5A1F))))
            .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp) }
}

/** The XP bar of the header: a glowing gradient with a light running along it. */
@Composable
fun GlowXpBar(progress: Float, modifier: Modifier = Modifier) {
    val run by rememberInfiniteTransition(label = "xp").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "r",
    )
    Canvas(modifier.height(13.dp)) {
        val r = CornerRadius(size.height / 2f)
        val p = progress.coerceIn(0f, 1f)
        drawRoundRect(Color(0xFF1A0E2C), cornerRadius = r)
        if (p > 0f) {
            val w = size.width * p
            for (i in 3 downTo 1) {
                val g = i * 2.dp.toPx()
                drawRoundRect(Palette.cyan.copy(alpha = 0.10f), Offset(-g / 2f, -g / 2f), Size(w + g, size.height + g), CornerRadius(size.height / 2f + g))
            }
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF7A3FE0), Palette.violet, Palette.cyan), 0f, w), size = Size(w, size.height), cornerRadius = r)
            drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent), 0f, size.height * 0.6f), size = Size(w, size.height * 0.55f), cornerRadius = r)
            val x = run * w
            clipRect(0f, 0f, w, size.height) {
                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent), x - 24.dp.toPx(), x))
            }
        }
        drawRoundRect(Color(0xFFE8C766).copy(alpha = 0.7f), cornerRadius = r, style = Stroke(1.2.dp.toPx()))
    }
}

/** A small pill with an amount (magic points; gold coins come later). */
@Composable
fun CurrencyChip(icon: String, amount: Int, tint: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Color(0xAA000000))
            .border(1.dp, tint.copy(alpha = 0.7f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon, fontSize = 14.sp)
        Spacer(Modifier.width(4.dp))
        Text(ltr(String.format(java.util.Locale.US, "%,d", amount)), color = tint, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

/** The gold-coin balance: a spinning coin and the amount. */
@Composable
fun CoinChip(amount: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Color(0xAA000000))
            .border(1.dp, Palette.gold.copy(alpha = 0.8f), RoundedCornerShape(50))
            .padding(start = 4.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpinningCoin(Modifier.size(20.dp))
        Spacer(Modifier.width(4.dp))
        Text(ltr(String.format(java.util.Locale.US, "%,d", amount)), color = Palette.gold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

/** "+N" gold coins earned, for results screens and toasts. */
@Composable
fun CoinAmount(amount: Int, modifier: Modifier = Modifier, size: Int = 24) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        SpinningCoin(Modifier.size((size + 6).dp))
        Spacer(Modifier.width(6.dp))
        Text(ltr("+" + String.format(java.util.Locale.US, "%,d", amount)), style = glowStyle(Palette.gold, size))
        Spacer(Modifier.width(6.dp))
        Text(tr(R.string.coins_name), color = Palette.gold.copy(alpha = 0.85f), fontSize = (size * 0.6f).sp, fontWeight = FontWeight.Bold)
    }
}

/** A price in gold coins: a small coin and the amount. */
@Composable
fun CoinPrice(amount: Int, modifier: Modifier = Modifier, fontSize: Int = 13, spin: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        SpinningCoin(Modifier.size((fontSize + 5).dp), spin)
        Spacer(Modifier.width(3.dp))
        Text(ltr(String.format(java.util.Locale.US, "%,d", amount)), color = Palette.gold, fontWeight = FontWeight.Bold, fontSize = fontSize.sp)
    }
}

/** The player's card at the top of the main screen: rank emblem, name, title, level, wins, XP and avatar. */
@Composable
fun PlayerHeader(profile: Profile, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxWidth()
            .pressScale(interaction, 0.97f)
            .ornateFrame(Palette.gold, 22.dp, glow = 0.4f, fill = Color(0xF0150A28))
            .clickable(interactionSource = interaction, indication = null) { SoundEngine.play(Sfx.CLICK, 0.6f); onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(78.dp), contentAlignment = Alignment.Center) {
                Emblem(EmblemKind.RANK, Modifier.fillMaxSize())
                Box(
                    Modifier.align(Alignment.BottomCenter).offset(y = 4.dp).clip(RoundedCornerShape(50))
                        .background(Brush.verticalGradient(listOf(Color(0xFFFFE9A0), Color(0xFFC07A18))))
                        .border(1.5.dp, Color(0xFF3A1E08), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp),
                ) { Text(ltr("${profile.level}"), color = Color(0xFF2A1404), fontWeight = FontWeight.Black, fontSize = 13.sp) }
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                TitleText(profile.name, Palette.text, 23, align = TextAlign.Start)
                profile.title?.let {
                    Text(profile.titleEmoji + " $it", style = glowStyle(Palette.ember, 14, FontWeight.Bold).copy(textAlign = TextAlign.Start), maxLines = 1)
                }
                Text(tr(R.string.menuscreens_level_x_x_wins, profile.level, profile.wins), color = Palette.dim, fontSize = 13.sp)
                Spacer(Modifier.height(5.dp))
                GlowXpBar(Progression.levelProgress(profile.xp), Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoinChip(profile.goldCoins, Modifier.testTag("coinChip"))
                    CurrencyChip("✨", profile.magicPoints, Palette.cyan)
                }
            }
            Spacer(Modifier.width(4.dp))
            WizardPortrait(profile.robeColor, profile.glowColor, Modifier.size(92.dp), profile.gear)
        }
    }
}

/** A compact framed button of the bottom bar. */
@Composable
fun RowScope.BarButton(label: String, emblem: EmblemKind, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier.weight(1f).height(62.dp)
            .pressScale(interaction)
            .ornateFrame(tint, 16.dp, studs = false)
            .clickable(interactionSource = interaction, indication = null) { SoundEngine.play(Sfx.CLICK, 0.6f); onClick() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Emblem(emblem, Modifier.size(46.dp), halo = false)
        Spacer(Modifier.width(6.dp))
        TitleText(label, lerp(tint, Color.White, 0.55f), 18)
    }
}

// ----------------------------------------------------------------------
// The main screen
// ----------------------------------------------------------------------

@Composable
fun MenuScreen(profile: Profile, nav: Navigator) {
    FullScreenBox {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(30.dp))
            TitleText(tr(R.string.app_name), Palette.cyan, 34)
            Spacer(Modifier.height(10.dp))
            PlayerHeader(profile) { nav.push(Screen.ProfileEdit(firstTime = false)) }
            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                DailyBanner(profile) { nav.push(Screen.Daily) }
                SectionBanner(
                    tr(R.string.campaignscreens_wizard_s_journey),
                    tr(R.string.menuscreens_a_journey_of) + ltr("${Boss.campaign.size}") + tr(R.string.menuscreens_bosses_in) + ltr("${Chapter.entries.size}") + tr(R.string.menuscreens_chapters_from_the_apprentice_to_the),
                    EmblemKind.JOURNEY, SectionTint.journey, height = 108.dp,
                    modifier = Modifier.testTag("menuCampaign"),
                ) { nav.push(Screen.Campaign) }
                for (hub in HubKind.entries) {
                    val gift = hub == HubKind.SHOP && profile.newGear.isNotEmpty()
                    SectionBanner(
                        hub.title, hub.sub, hub.emblem, hub.tint,
                        badge = if (gift) "🎁" else null,
                        modifier = Modifier.testTag("hub_${hub.name}"),
                    ) { nav.push(Screen.Hub(hub)) }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BarButton(tr(R.string.menuscreens_settings), EmblemKind.SETTINGS, SectionTint.settings) { nav.push(Screen.Settings) }
                BarButton(tr(R.string.guide_title), EmblemKind.GUIDE, SectionTint.guide, Modifier.testTag("menuGuide")) { nav.push(Screen.Guide()) }
            }
            Spacer(Modifier.height(14.dp))
            Text(tr(R.string.menuscreens_version_x, BuildConfig.VERSION_NAME), color = Palette.dim.copy(alpha = 0.6f), fontSize = 12.sp)
            Spacer(Modifier.height(22.dp))
        }
    }
}

/** The daily challenge's banner: today's goal, the streak and a "!" until it is done. */
@Composable
fun DailyBanner(profile: Profile, onClick: () -> Unit) {
    val day = today()
    LaunchedEffect(day) { AppGraph.repo.ensureDaily(day) }
    val c = profile.daily(day)
    val done = profile.dailyDone(day)
    val streak = profile.streakNow(day)
    SectionBanner(
        (if (streak > 0) "🔥 " + ltr("$streak") + " · " else "") + tr(R.string.dailyscreens_daily_challenge),
        if (done) tr(R.string.dailyscreens_done_today_come_back_tomorrow) else c?.text ?: tr(R.string.dailyscreens_a_new_challenge_awaits),
        EmblemKind.DAILY, SectionTint.daily,
        badge = if (done) null else "!",
        modifier = Modifier.testTag("menuDaily"),
        onClick = onClick,
    )
}

// ----------------------------------------------------------------------
// Hubs
// ----------------------------------------------------------------------

@Composable
fun HubScreen(hub: HubKind, profile: Profile, nav: Navigator) {
    Box(Modifier.fillMaxSize()) {
        MagicBackdrop(tint = hub.tint)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(hub.title, onBack = { nav.back() }, tint = hub.tint)
            Column(Modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Emblem(hub.emblem, Modifier.size(132.dp))
                Text(hub.sub, color = Palette.text.copy(alpha = 0.8f), fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                OrnateDivider(lerp(hub.tint, Palette.gold, 0.5f), Modifier.fillMaxWidth(0.7f).height(14.dp))
                Spacer(Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (hub) {
                        HubKind.PLAY -> {
                            SectionBanner(tr(R.string.duelscreens_training), tr(R.string.menuscreens_practice_every_spell_with_a_demo_and), EmblemKind.TRAINING, SectionTint.training) { nav.push(Screen.Training()) }
                            SectionBanner(
                                tr(R.string.menuscreens_survival),
                                profile.survivalBest?.let { tr(R.string.menuscreens_endless_waves_best) + ltr("%,d".format(it.score)) + tr(R.string.menuscreens_wave) + ltr("${it.wave}") + ")" }
                                    ?: tr(R.string.menuscreens_endless_waves_of_enemies),
                                EmblemKind.SURVIVAL, SectionTint.survival,
                            ) { nav.push(Screen.SurvivalLobby) }
                            SectionBanner(tr(R.string.menuscreens_fight_vs_computer), tr(R.string.menuscreens_three_difficulty_levels), EmblemKind.AI, SectionTint.ai) { nav.push(Screen.AiSelect) }
                            DailyBanner(profile) { nav.push(Screen.Daily) }
                        }
                        HubKind.MULTI -> {
                            SectionBanner(tr(R.string.lobbyscreen_local_duel), tr(R.string.menuscreens_two_phones_no_internet), EmblemKind.DUEL, SectionTint.duel) { nav.push(Screen.Lobby) }
                            SectionBanner(tr(R.string.grouplobbyscreen_group_battle), tr(R.string.menuscreens_up_to_4_wizards_2_vs_2_or_free_for_a), EmblemKind.GROUP, SectionTint.group) { nav.push(Screen.GroupLobby) }
                        }
                        HubKind.SPELLBOOK -> {
                            SectionBanner(tr(R.string.loadoutscreens_my_spellbook), tr(R.string.menuscreens_pick_7_spells_for_battle_x, profile.loadoutName(profile.activeLoadout)), EmblemKind.SPELLBOOK, SectionTint.spellbook) { nav.push(Screen.Loadout) }
                            SectionBanner(tr(R.string.menuscreens_spells_and_combos), tr(R.string.hub_spells_sub), EmblemKind.ORB, SectionTint.spells) { nav.push(Screen.Spellbook) }
                            SectionBanner(tr(R.string.hub_upgrades), tr(R.string.menuscreens_upgrade_your_spells) + ltr(String.format(java.util.Locale.US, "%,d", profile.magicPoints)) + tr(R.string.menuscreens_magic_points), EmblemKind.COIN, SectionTint.shop) { nav.push(Screen.Shop) }
                        }
                        HubKind.SHOP -> {
                            SectionBanner(
                                tr(R.string.menuscreens_magic_shop),
                                tr(R.string.menuscreens_upgrade_your_spells) + ltr(String.format(java.util.Locale.US, "%,d", profile.magicPoints)) + tr(R.string.menuscreens_magic_points),
                                EmblemKind.SHOP, SectionTint.shop, modifier = Modifier.testTag("menuShop"),
                            ) { nav.push(Screen.Shop) }
                            val newGear = profile.newGear.size
                            SectionBanner(
                                tr(R.string.menuscreens_wardrobe) + (if (newGear > 0) " 🎁" else ""),
                                if (newGear > 0) tr(R.string.menuscreens_new_items) + ltr("$newGear") else tr(R.string.menuscreens_hats_robes_and_staffs),
                                EmblemKind.WARDROBE, SectionTint.wardrobe,
                            ) { nav.push(Screen.Wardrobe) }
                            SectionBanner(tr(R.string.spellcolorsscreen_spell_colors), tr(R.string.hub_colors_sub), EmblemKind.PALETTE, SectionTint.colors) { nav.push(Screen.SpellColors) }
                        }
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}
