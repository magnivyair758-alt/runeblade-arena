package com.spellcast.duel.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.R
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Profile
import com.spellcast.duel.fx.RuneArt
import com.spellcast.duel.game.Spell
import com.spellcast.duel.tr
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Opens the guide at a topic (null = the topic list). Provided by [AppRoot]; null in previews and tests. */
val LocalGuide = compositionLocalOf<((String?) -> Unit)?> { null }

/** The animated picture at the top of a guide topic. */
enum class GuideArt { DRAW, HAND, MANA, SHIELD, COMBO, TRIPLE, BOOK, MAP, BOSS, MEGA, WAVES, CALENDAR, ROBOT, PHONES, GROUP, SHOP, WARDROBE, LEVEL, GEAR }

class GuideTopic(
    val id: String, val emoji: String, val title: Int, val body: Int, val art: GuideArt,
    /** Where "Try now" goes (null = no button). */
    val tryNow: Screen?,
)

object Guide {
    val topics: List<GuideTopic> = listOf(
        GuideTopic("basics", "🔮", R.string.guide_basics_title, R.string.guide_basics_body, GuideArt.DRAW, Screen.Training()),
        GuideTopic("input", "✋", R.string.guide_input_title, R.string.guide_input_body, GuideArt.HAND, Screen.Settings),
        GuideTopic("mana", "💧", R.string.guide_mana_title, R.string.guide_mana_body, GuideArt.MANA, Screen.Training()),
        GuideTopic("defense", "🛡", R.string.guide_defense_title, R.string.guide_defense_body, GuideArt.SHIELD, Screen.Training(Spell.SHIELD)),
        GuideTopic("combos", "✨", R.string.guide_combos_title, R.string.guide_combos_body, GuideArt.COMBO, Screen.Spellbook),
        GuideTopic("triples", "🔱", R.string.guide_triples_title, R.string.guide_triples_body, GuideArt.TRIPLE, Screen.Spellbook),
        GuideTopic("loadout", "📖", R.string.guide_loadout_title, R.string.guide_loadout_body, GuideArt.BOOK, Screen.Loadout),
        GuideTopic("campaign", "🗺", R.string.guide_campaign_title, R.string.guide_campaign_body, GuideArt.MAP, Screen.Campaign),
        GuideTopic("signatures", "☄", R.string.guide_signatures_title, R.string.guide_signatures_body, GuideArt.BOSS, Screen.Bestiary()),
        GuideTopic("bestiary", "📜", R.string.guide_bestiary_title, R.string.guide_bestiary_body, GuideArt.BOOK, Screen.Bestiary()),
        GuideTopic("mega", "💀", R.string.guide_mega_title, R.string.guide_mega_body, GuideArt.MEGA, Screen.Campaign),
        GuideTopic("survival", "🌊", R.string.guide_survival_title, R.string.guide_survival_body, GuideArt.WAVES, Screen.SurvivalLobby),
        GuideTopic("daily", "📅", R.string.guide_daily_title, R.string.guide_daily_body, GuideArt.CALENDAR, Screen.Daily),
        GuideTopic("ai", "🤖", R.string.guide_ai_title, R.string.guide_ai_body, GuideArt.ROBOT, Screen.AiSelect),
        GuideTopic("local", "📡", R.string.guide_local_title, R.string.guide_local_body, GuideArt.PHONES, Screen.Lobby),
        GuideTopic("group", "👥", R.string.guide_group_title, R.string.guide_group_body, GuideArt.GROUP, Screen.GroupLobby),
        GuideTopic("shop", "💎", R.string.guide_shop_title, R.string.guide_shop_body, GuideArt.SHOP, Screen.Shop),
        GuideTopic("wardrobe", "🎩", R.string.guide_wardrobe_title, R.string.guide_wardrobe_body, GuideArt.WARDROBE, Screen.Wardrobe),
        GuideTopic("levels", "⭐", R.string.guide_levels_title, R.string.guide_levels_body, GuideArt.LEVEL, null),
        GuideTopic("settings", "⚙", R.string.guide_settings_title, R.string.guide_settings_body, GuideArt.GEAR, Screen.Settings),
    )

    fun topic(id: String?): GuideTopic? = topics.firstOrNull { it.id == id }

    /** Topics whose title or text contains [query] (case-insensitive); all topics for a blank query. */
    fun search(query: String): List<GuideTopic> {
        val q = query.trim()
        if (q.isEmpty()) return topics
        return topics.filter { tr(it.title).contains(q, ignoreCase = true) || tr(it.body).contains(q, ignoreCase = true) }
    }

    fun searchSpells(query: String): List<Spell> {
        val q = query.trim()
        if (q.isEmpty()) return Spell.entries
        return Spell.entries.filter {
            it.hebrewName.contains(q, ignoreCase = true) || it.shapeName.contains(q, ignoreCase = true) ||
                it.description.contains(q, ignoreCase = true) || it.name.contains(q, ignoreCase = true)
        }
    }
}

/** The topic list with search, or one topic's page. */
@Composable
fun GuideScreen(profile: Profile, topicId: String?, open: (Screen) -> Unit, onBack: () -> Unit) {
    val topic = Guide.topic(topicId)
    if (topic != null) {
        GuideTopicPage(topic, open, onBack)
        return
    }
    var query by rememberSaveable { mutableStateOf("") }
    val topics = Guide.search(query)
    val spells = Guide.searchSpells(query)
    FullScreenBox {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(tr(R.string.guide_title), onBack, emblem = EmblemKind.GUIDE, tint = SectionTint.guide)
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp).testTag("guide_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(30) },
                        label = { Text(tr(R.string.guide_search)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier.fillMaxWidth().testTag("guide_search"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Palette.cyan, unfocusedBorderColor = Palette.panelBorder,
                            focusedTextColor = Palette.text, unfocusedTextColor = Palette.text,
                        ),
                    )
                }
                if (topics.isEmpty() && spells.isEmpty()) item {
                    Text(tr(R.string.guide_no_results), color = Palette.dim, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().padding(20.dp), textAlign = TextAlign.Center)
                }
                if (topics.isNotEmpty()) item { SectionTitle(tr(R.string.guide_topics)) }
                items(topics, key = { it.id }) { t ->
                    Panel(Modifier.fillMaxWidth().clickable { SoundEngine.play(Sfx.CLICK, 0.5f); open(Screen.Guide(t.id)) }.testTag("guide_topic_${t.id}")) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.emoji, fontSize = 28.sp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(tr(t.title), color = Palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(tr(t.body).lineSequence().first(), color = Palette.dim, fontSize = 13.sp, maxLines = 2)
                            }
                        }
                    }
                }
                if (spells.isNotEmpty()) item { SectionTitle(tr(R.string.guide_spells)) }
                items(spells, key = { "spell_" + it.name }) { s ->
                    val unlocked = profile.isUnlocked(s)
                    Panel(Modifier.fillMaxWidth().clickable { SoundEngine.play(Sfx.CLICK, 0.5f); open(Screen.GuideSpell(s)) }, border = if (unlocked) Color(s.color).copy(alpha = 0.6f) else Palette.panelBorder) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RuneIcon(s, Modifier.size(44.dp), color = if (unlocked) s.color else 0xFF555060.toInt())
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.hebrewName, color = Palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(tr(R.string.loadoutscreens_shape_x, s.shapeName), color = Palette.dim, fontSize = 13.sp)
                            }
                            if (!unlocked) Text("🔒", fontSize = 18.sp)
                        }
                    }
                }
                item { VerticalSpace(24.dp) }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = glowStyle(Palette.gold, 20).copy(textAlign = TextAlign.Start), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
}

@Composable
private fun GuideTopicPage(topic: GuideTopic, open: (Screen) -> Unit, onBack: () -> Unit) {
    FullScreenBox {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(topic.emoji + " " + tr(topic.title), onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(18.dp)).background(Color(0x66000000)),
                    contentAlignment = Alignment.Center,
                ) { GuideIllustration(topic.art, Modifier.fillMaxSize().testTag("guide_art")) }
                VerticalSpace(16.dp)
                Text(tr(topic.body), color = Palette.text, fontSize = 16.sp, lineHeight = 23.sp)
                VerticalSpace(20.dp)
                topic.tryNow?.let { s ->
                    MagicButton(tr(R.string.guide_try_now), color = Palette.green, height = 58.dp, modifier = Modifier.testTag("guide_try")) { open(s) }
                }
                VerticalSpace(28.dp)
            }
        }
    }
}

/** One spell: its shape drawn again and again, what it does and "Try now" in training. */
@Composable
fun GuideSpellScreen(profile: Profile, spell: Spell, open: (Screen) -> Unit, onBack: () -> Unit) {
    val unlocked = profile.isUnlocked(spell)
    val t by rememberInfiniteTransition(label = "shape").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "shapeT",
    )
    // Draw for 70% of the loop, hold the finished rune, then start over.
    val progress = (t / 0.7f).coerceAtMost(1f)
    FullScreenBox {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(spell.hebrewName, onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                Text(tr(R.string.guide_shape_demo), color = Palette.dim, fontSize = 14.sp)
                VerticalSpace(6.dp)
                Box(
                    Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(18.dp)).background(Color(0x66000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(190.dp).testTag("guide_shape")) {
                        drawIntoCanvas { c ->
                            val sz = size.minDimension * 0.8f
                            // A faint full rune underneath, the bright one being drawn on top.
                            RuneArt.draw(c.nativeCanvas, spell, size.width / 2f, size.height / 2f, sz, spell.color, size.minDimension * 0.03f, 1f, alpha = 0.18f)
                            RuneArt.draw(c.nativeCanvas, spell, size.width / 2f, size.height / 2f, sz, spell.color, size.minDimension * 0.05f, progress)
                        }
                    }
                }
                VerticalSpace(12.dp)
                Text(tr(R.string.loadoutscreens_shape_x, spell.shapeName), color = Color(spell.color), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("${spell.role.hebrewName} · ${spell.elements.joinToString("/") { it.hebrewName }}", color = Palette.dim, fontSize = 14.sp)
                VerticalSpace(10.dp)
                Text(spell.description, color = Palette.text, fontSize = 16.sp, lineHeight = 23.sp)
                VerticalSpace(10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GuideStat(tr(R.string.menuscreens_mana), if (spell == Spell.NOVA) ltr("100%") else spell.manaCost.toInt().toString())
                    if (spell.damage > 0f) GuideStat(tr(R.string.groupbattlescreen_damage), spell.damage.toInt().toString())
                    GuideStat(tr(R.string.menuscreens_cooldown), tr(R.string.menuscreens_x_s, spell.cooldown))
                }
                VerticalSpace(8.dp)
                Text("⚔ ${spell.counters}", color = Palette.dim, fontSize = 14.sp)
                VerticalSpace(20.dp)
                if (unlocked) {
                    MagicButton(tr(R.string.guide_try_now), color = Palette.green, height = 58.dp, modifier = Modifier.testTag("guide_try")) { open(Screen.Training(spell)) }
                } else {
                    Text("🔒 " + unlockText(spell), color = Palette.gold, fontSize = 15.sp)
                }
                VerticalSpace(28.dp)
            }
        }
    }
}

@Composable
private fun GuideStat(label: String, value: String) {
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x44000000)).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Palette.dim, fontSize = 11.sp)
    }
}

/** A small looping animation per topic, drawn with the game's own runes and glows. */
@Composable
fun GuideIllustration(art: GuideArt, modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "art").animateFloat(
        0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Restart), label = "artT",
    )
    Canvas(modifier) { drawGuideArt(art, t) }
}

private fun DrawScope.rune(spell: Spell, x: Float, y: Float, s: Float, progress: Float = 1f, alpha: Float = 1f, color: Int = spell.color) {
    drawIntoCanvas { c -> RuneArt.draw(c.nativeCanvas, spell, x, y, s, color, s * 0.06f, progress, alpha) }
}

private fun DrawScope.glow(color: Color, c: Offset, r: Float, a: Float = 1f) {
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f * a), Color.Transparent), c, r), r, c)
}

/** Draws one frame of [art] at loop time [t] (0..1). */
fun DrawScope.drawGuideArt(art: GuideArt, t: Float) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val u = minOf(w, h)
    val tau = (2 * PI).toFloat()
    when (art) {
        GuideArt.DRAW -> {
            val p = (t / 0.7f).coerceAtMost(1f)
            glow(Color(Spell.FIREBALL.color), Offset(cx, cy), u * 0.45f, p)
            rune(Spell.FIREBALL, cx, cy, u * 0.6f, p)
            if (t > 0.72f) {
                // The finished spell flies off.
                val f = (t - 0.72f) / 0.28f
                drawCircle(Color(0xFFFFB347), u * 0.07f * (1f - f * 0.4f), Offset(cx + f * w * 0.45f, cy - f * h * 0.1f))
            }
        }
        GuideArt.HAND -> {
            // A fingertip tracing a circle, leaving a glowing trail.
            val a = t * tau
            val r = u * 0.28f
            for (k in 0 until 24) {
                val b = a - k * 0.09f
                drawCircle(Palette.cyan.copy(alpha = (1f - k / 24f) * 0.8f), u * 0.025f * (1f - k / 30f), Offset(cx + cos(b) * r, cy + sin(b) * r))
            }
            glow(Palette.cyan, Offset(cx + cos(a) * r, cy + sin(a) * r), u * 0.12f)
            drawCircle(Color.White, u * 0.03f, Offset(cx + cos(a) * r, cy + sin(a) * r))
        }
        GuideArt.MANA -> {
            val fill = if (t < 0.6f) 0.25f + t / 0.6f * 0.75f else 1f - (t - 0.6f) / 0.4f * 0.7f
            val bw = w * 0.7f
            val bh = u * 0.12f
            val x0 = cx - bw / 2f
            drawRoundRect(Color(0xFF14203A), Offset(x0, cy - bh / 2f), Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(bh / 2f))
            drawRoundRect(
                Brush.horizontalGradient(listOf(Color(0xFF2E6BFF), Palette.cyan), x0, x0 + bw),
                Offset(x0, cy - bh / 2f), Size(bw * fill, bh), androidx.compose.ui.geometry.CornerRadius(bh / 2f),
            )
            if (t >= 0.6f) rune(Spell.LIGHTNING, cx, cy - u * 0.3f, u * 0.28f, alpha = 1f - (t - 0.6f) / 0.4f)
        }
        GuideArt.SHIELD -> {
            val sx = cx + w * 0.22f
            glow(Palette.cyan, Offset(sx, cy), u * 0.3f)
            drawCircle(Palette.cyan.copy(alpha = 0.8f), u * 0.24f, Offset(sx, cy), style = Stroke(u * 0.02f))
            // The fireball flies in, hits the shield, bounces back.
            val bx = if (t < 0.5f) cx - w * 0.4f + (t / 0.5f) * (w * 0.62f - u * 0.24f) else sx - u * 0.24f - (t - 0.5f) / 0.5f * w * 0.5f
            drawCircle(Color(0xFFFF7A2E), u * 0.06f, Offset(bx, cy))
            if (t in 0.45f..0.6f) glow(Color.White, Offset(sx - u * 0.24f, cy), u * 0.2f)
        }
        GuideArt.COMBO -> {
            val m = (t / 0.55f).coerceAtMost(1f)
            if (t < 0.55f) {
                rune(Spell.FIREBALL, cx - w * 0.28f * (1f - m), cy, u * 0.32f)
                rune(Spell.ICE, cx + w * 0.28f * (1f - m), cy, u * 0.32f)
            } else {
                val f = (t - 0.55f) / 0.45f
                glow(Color(0xFFFF9AF0), Offset(cx, cy), u * (0.2f + f * 0.5f), 1f - f)
                for (k in 0 until 10) {
                    val a = k * tau / 10f
                    drawCircle(Color(if (k % 2 == 0) Spell.FIREBALL.color else Spell.ICE.color).copy(alpha = 1f - f), u * 0.025f, Offset(cx + cos(a) * u * 0.4f * f, cy + sin(a) * u * 0.4f * f))
                }
            }
        }
        GuideArt.TRIPLE -> {
            val spells = listOf(Spell.FIREBALL, Spell.LIGHTNING, Spell.ICE)
            val m = (t / 0.55f).coerceAtMost(1f)
            if (t < 0.55f) {
                spells.forEachIndexed { i, s ->
                    val a = i * tau / 3f - tau / 4f + t * 2f
                    rune(s, cx + cos(a) * u * 0.32f * (1f - m), cy + sin(a) * u * 0.32f * (1f - m), u * 0.24f)
                }
            } else {
                val f = (t - 0.55f) / 0.45f
                glow(Palette.gold, Offset(cx, cy), u * (0.25f + f * 0.6f), 1f - f * 0.8f)
                rotate(f * 180f, Offset(cx, cy)) {
                    for (k in 0 until 3) drawLine(Palette.gold.copy(alpha = 1f - f), Offset(cx, cy), Offset(cx + cos(k * tau / 3f) * u * 0.45f, cy + sin(k * tau / 3f) * u * 0.45f), u * 0.02f, StrokeCap.Round)
                }
            }
        }
        GuideArt.BOOK -> {
            val pageW = u * 0.42f
            val pageH = u * 0.55f
            drawRect(Color(0xFF3A2458), Offset(cx - pageW, cy - pageH / 2f), Size(pageW * 2f, pageH))
            drawLine(Palette.gold, Offset(cx, cy - pageH / 2f), Offset(cx, cy + pageH / 2f), u * 0.01f)
            // A turning page.
            val flip = cos(t * PI.toFloat())
            drawRect(Color(0xFF52357A), Offset(cx, cy - pageH / 2f), Size(pageW * flip.coerceAtLeast(0.02f), pageH))
            if (flip < 0f) drawRect(Color(0xFF52357A), Offset(cx + pageW * flip, cy - pageH / 2f), Size(-pageW * flip, pageH))
            rune(Spell.entries[(t * 3f).toInt().coerceAtMost(2) + 3], cx - pageW / 2f, cy, u * 0.22f)
        }
        GuideArt.MAP -> {
            // A dotted path through chapter stops, a marker walking along it.
            val pts = List(5) { i -> Offset(w * (0.15f + i * 0.175f), cy + sin(i * 1.7f) * h * 0.22f) }
            for (i in 0 until pts.size - 1) drawLine(Palette.gold.copy(alpha = 0.5f), pts[i], pts[i + 1], u * 0.012f, StrokeCap.Round)
            pts.forEach { drawCircle(Color(0xFF52357A), u * 0.05f, it); drawCircle(Palette.gold, u * 0.05f, it, style = Stroke(u * 0.01f)) }
            val seg = (t * 4f).coerceAtMost(3.999f)
            val i = seg.toInt()
            val f = seg - i
            val p = Offset(pts[i].x + (pts[i + 1].x - pts[i].x) * f, pts[i].y + (pts[i + 1].y - pts[i].y) * f)
            glow(Palette.cyan, p, u * 0.12f)
            drawCircle(Color.White, u * 0.03f, p)
        }
        GuideArt.BOSS, GuideArt.MEGA -> {
            val big = art == GuideArt.MEGA
            val c = if (big) Color(0xFFFF4A5A) else Color(0xFFB36BFF)
            val pulse = 1f + 0.06f * sin(t * tau * 2f)
            glow(c, Offset(cx, cy), u * 0.42f * pulse)
            drawCircle(Color(0xFF1A0E2A), u * (if (big) 0.26f else 0.2f) * pulse, Offset(cx, cy))
            drawCircle(c, u * (if (big) 0.26f else 0.2f) * pulse, Offset(cx, cy), style = Stroke(u * 0.015f))
            // Eyes.
            for (s in listOf(-1f, 1f)) drawCircle(c, u * 0.03f, Offset(cx + s * u * 0.07f, cy - u * 0.03f))
            // Warning flash and a shot coming out.
            val n = if (big) 3 else 1
            for (k in 0 until n) {
                val a = t * tau + k * tau / n
                drawCircle(c.copy(alpha = 0.8f), u * 0.035f, Offset(cx + cos(a) * u * 0.38f, cy + sin(a) * u * 0.38f))
            }
        }
        GuideArt.WAVES -> {
            for (k in 0 until 3) {
                val f = (t + k / 3f) % 1f
                val x = w * (1.05f - f * 1.1f)
                drawCircle(Color(0xFFFF4A5A).copy(alpha = 1f - f * 0.6f), u * 0.05f, Offset(x, cy - u * 0.2f + k * u * 0.2f))
            }
            rune(Spell.LIGHTNING, w * 0.15f, cy, u * 0.25f)
        }
        GuideArt.CALENDAR -> {
            val cols = 7
            val cell = minOf(w * 0.8f / cols, h * 0.6f / 2f)
            val x0 = cx - cell * cols / 2f
            val y0 = cy - cell
            val lit = (t * 14f).toInt()
            for (i in 0 until 14) {
                val o = Offset(x0 + (i % cols) * cell + cell / 2f, y0 + (i / cols) * cell + cell / 2f)
                drawCircle(if (i <= lit) Palette.ember else Color(0xFF2A1E40), cell * 0.35f, o)
                if (i == lit) glow(Palette.ember, o, cell)
            }
        }
        GuideArt.ROBOT -> {
            rune(Spell.FIREBALL, w * 0.25f, cy, u * 0.3f)
            rune(Spell.SHIELD, w * 0.75f, cy, u * 0.3f, color = 0xFFFF5C8A.toInt())
            val x = w * (0.3f + 0.4f * ((t * 2f) % 1f))
            drawCircle(Color(0xFFFFB347), u * 0.04f, Offset(x, cy))
        }
        GuideArt.PHONES, GuideArt.GROUP -> {
            val n = if (art == GuideArt.GROUP) 4 else 2
            val ph = Size(u * 0.18f, u * 0.32f)
            val xs = List(n) { i -> w * (i + 0.5f) / n }
            for (x in xs) {
                drawRoundRect(Color(0xFF241238), Offset(x - ph.width / 2f, cy - ph.height / 2f), ph, androidx.compose.ui.geometry.CornerRadius(u * 0.03f))
                drawRoundRect(Palette.cyan, Offset(x - ph.width / 2f, cy - ph.height / 2f), ph, androidx.compose.ui.geometry.CornerRadius(u * 0.03f), style = Stroke(u * 0.01f))
            }
            // Radio waves between them.
            for (k in 0 until 3) {
                val r = u * 0.08f + ((t + k / 3f) % 1f) * u * 0.25f
                drawCircle(Palette.cyan.copy(alpha = 1f - ((t + k / 3f) % 1f)), r, Offset(cx, cy), style = Stroke(u * 0.008f))
            }
        }
        GuideArt.SHOP -> {
            val r = u * 0.18f
            rotate(t * 360f, Offset(cx, cy)) {
                for (k in 0 until 4) {
                    val a = k * tau / 4f
                    drawLine(Palette.cyan, Offset(cx, cy), Offset(cx + cos(a) * r, cy + sin(a) * r), u * 0.02f, StrokeCap.Round)
                }
            }
            glow(Palette.cyan, Offset(cx, cy), u * 0.35f, 0.6f + 0.4f * sin(t * tau))
            for (k in 0 until 6) {
                val a = k * tau / 6f + t * tau
                drawCircle(Palette.gold, u * 0.02f, Offset(cx + cos(a) * u * 0.35f, cy + sin(a) * u * 0.35f))
            }
        }
        GuideArt.WARDROBE -> {
            val colors = listOf(Color(0xFF5B2A9E), Color(0xFF9E1F3A), Color(0xFF1F6B9E), Color(0xFF2E8B57))
            val i = (t * colors.size).toInt().coerceAtMost(colors.size - 1)
            // A robe (triangle) and a pointed hat changing color.
            val robe = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, cy - u * 0.15f); lineTo(cx + u * 0.2f, cy + u * 0.3f); lineTo(cx - u * 0.2f, cy + u * 0.3f); close()
            }
            drawPath(robe, colors[i])
            drawCircle(Color(0xFFF2D3B3), u * 0.07f, Offset(cx, cy - u * 0.2f))
            val hat = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, cy - u * 0.45f); lineTo(cx + u * 0.12f, cy - u * 0.25f); lineTo(cx - u * 0.12f, cy - u * 0.25f); close()
            }
            drawPath(hat, colors[(i + 2) % colors.size])
            glow(Palette.cyan, Offset(cx + u * 0.3f, cy - u * 0.1f), u * 0.1f)
        }
        GuideArt.LEVEL -> {
            val stars = 5
            for (k in 0 until stars) {
                val on = t * stars > k
                val o = Offset(w * (k + 0.5f) / stars, cy)
                drawCircle(if (on) Palette.gold else Color(0xFF2A1E40), u * 0.06f, o)
                if (on && t * stars < k + 1) glow(Palette.gold, o, u * 0.15f)
            }
        }
        GuideArt.GEAR -> {
            rotate(t * 120f, Offset(cx, cy)) {
                for (k in 0 until 8) {
                    val a = k * tau / 8f
                    drawLine(Palette.dim, Offset(cx + cos(a) * u * 0.18f, cy + sin(a) * u * 0.18f), Offset(cx + cos(a) * u * 0.27f, cy + sin(a) * u * 0.27f), u * 0.06f)
                }
                drawCircle(Palette.dim, u * 0.2f, Offset(cx, cy), style = Stroke(u * 0.06f))
            }
            glow(Palette.violet, Offset(cx, cy), u * 0.15f)
        }
    }
}
