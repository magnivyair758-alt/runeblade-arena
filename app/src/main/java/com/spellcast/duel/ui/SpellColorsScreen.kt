package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Profile
import com.spellcast.duel.data.ProfileRepository
import kotlinx.coroutines.launch
import com.spellcast.duel.fx.RuneArt
import com.spellcast.duel.fx.WizardArt
import com.spellcast.duel.game.ColorEffect
import com.spellcast.duel.game.Spell
import com.spellcast.duel.game.SpellColors
import com.spellcast.duel.game.SpellLook
import com.spellcast.duel.game.SpellPalette
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * "צבעי הלחשים": a color for each of the spells (presets or hue and saturation), and the earned
 * rainbow, shadow and gold looks. The opponent sees them too.
 */
@Composable
fun SpellColorsScreen(profile: Profile, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Spell?>(null) }
    val palette = profile.spellLooks
    FullScreenBox {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(tr(R.string.spellcolorsscreen_spell_colors), onBack, help = "wardrobe", emblem = EmblemKind.PALETTE, tint = SectionTint.colors)
            Text(
                tr(R.string.spellcolorsscreen_pick_a_color_for_each_spell_the_proj),
                color = Palette.dim, fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            )
            VerticalSpace(10.dp)
            val sp = editing
            if (sp != null) {
                SpellColorEditor(profile, sp, palette.look(sp), onDone = { editing = null }) { look ->
                    scope.launch { AppGraph.repo.setSpellLook(sp, look) }
                }
                VerticalSpace(12.dp)
            }
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in Spell.entries.chunked(4)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (s in row) {
                            SpellChip(s, palette, s == editing, Modifier.weight(1f)) {
                                SoundEngine.play(Sfx.CLICK, 0.5f)
                                editing = if (editing == s) null else s
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            VerticalSpace(14.dp)
            if (palette.looks.isNotEmpty()) {
                MagicButton(tr(R.string.spellcolorsscreen_reset_all_colors_to_the_original), color = Palette.dim, height = 48.dp, modifier = Modifier.padding(horizontal = 20.dp)) {
                    scope.launch { AppGraph.repo.resetSpellColors() }
                    editing = null
                }
            }
            VerticalSpace(24.dp)
        }
    }
}

/** A spell in its current color. */
@Composable
private fun SpellChip(s: Spell, palette: SpellPalette, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val t = rememberTime()
    val look = palette.look(s)
    Column(
        modifier.clip(RoundedCornerShape(14.dp))
            .tabFrame(selected, if (selected) Palette.gold else if (!look.isDefault) Palette.cyan else Palette.violet, 14.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
            .padding(vertical = 6.dp)
            .testTag("spellColor_${s.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(54.dp)) {
            t // animate rainbow
            drawIntoCanvas {
                val c = it.nativeCanvas
                WizardArt.glowSprite(c, size.width / 2f, size.height / 2f, size.width * 0.55f, palette.glow(s), 0.35f)
                RuneArt.draw(c, s, size.width / 2f, size.height / 2f, size.width * 0.62f, palette.color(s), size.width * 0.045f)
            }
        }
        Text(s.hebrewName, color = Palette.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center)
        if (look.effect != ColorEffect.NONE) Text(look.effect.emoji, fontSize = 10.sp)
    }
}

/** One spell's color: preview, presets, sliders and effects. */
@Composable
private fun SpellColorEditor(profile: Profile, s: Spell, saved: SpellLook, onDone: () -> Unit, save: (SpellLook) -> Unit) {
    // Edits show at once; the saved profile catches up a moment later.
    var look by remember(s) { mutableStateOf(saved) }
    val onChange: (SpellLook) -> Unit = { look = it; save(it) }
    val start = look.color ?: s.baseColor
    var hue by remember(s) { mutableFloatStateOf(SpellColors.hueOf(start)) }
    var sat by remember(s) { mutableFloatStateOf(saturationOf(start)) }
    var lockedTry by remember(s) { mutableStateOf<ColorEffect?>(null) }
    val scope = rememberCoroutineScope()
    val preview = SpellPalette(mapOf(s to look))
    Panel(Modifier.padding(horizontal = 12.dp).fillMaxWidth(), border = Color(preview.glow(s))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.hebrewName, style = glowStyle(Color(preview.color(s)), 24).copy(textAlign = TextAlign.Start))
                Text(
                    when {
                        look.isDefault -> tr(R.string.spellcolorsscreen_original_color)
                        look.effect != ColorEffect.NONE -> look.effect.emoji + " " + look.effect.hebrewName
                        else -> tr(R.string.spellcolorsscreen_custom_color)
                    },
                    color = Palette.dim, fontSize = 13.sp,
                )
            }
            ShotPreview(s, preview, Modifier.size(width = 150.dp, height = 84.dp))
        }
        VerticalSpace(8.dp)
        // Presets.
        Text(tr(R.string.spellcolorsscreen_ready_made_colors), color = Palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        VerticalSpace(4.dp)
        val presets = listOf(tr(R.string.spellcolorsscreen_original) to s.baseColor) + SpellColors.PRESETS
        for (row in presets.chunked(7)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((name, c) in row) {
                    val original = name == tr(R.string.spellcolorsscreen_original)
                    val sel = if (original) look.isDefault else look.effect == ColorEffect.NONE && look.color == c
                    Box(
                        Modifier.weight(1f).height(34.dp).clip(CircleShape)
                            .background(Color(c))
                            .border(if (sel) 3.dp else 1.dp, if (sel) Color.White else Color(0x55FFFFFF), CircleShape)
                            .clickable {
                                SoundEngine.play(Sfx.CLICK, 0.4f)
                                hue = SpellColors.hueOf(c); sat = saturationOf(c)
                                onChange(if (original) SpellLook() else SpellLook(c))
                            }
                            .testTag("preset_$name"),
                        contentAlignment = Alignment.Center,
                    ) { if (original) Text("↺", color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
                repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            VerticalSpace(6.dp)
        }
        // The picker: hue and saturation.
        Text(tr(R.string.spellcolorsscreen_color_picker), color = Palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Box(
            Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))
                .background(Brush.horizontalGradient((0..6).map { Color(SpellColors.hsv(it * 60f, 0.85f, 1f)) })),
        )
        Slider(
            value = hue, onValueChange = { hue = it }, valueRange = 0f..360f,
            onValueChangeFinished = { onChange(SpellLook(SpellColors.hsv(hue, sat, 1f))) },
            colors = SliderDefaults.colors(thumbColor = Color(SpellColors.hsv(hue, sat, 1f)), activeTrackColor = Color(0x00000000), inactiveTrackColor = Color(0x00000000)),
            modifier = Modifier.testTag("hueSlider"),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr(R.string.spellcolorsscreen_intensity), color = Palette.dim, fontSize = 13.sp)
            Spacer(Modifier.width(8.dp))
            Slider(
                value = sat, onValueChange = { sat = it }, valueRange = 0.1f..1f,
                onValueChangeFinished = { onChange(SpellLook(SpellColors.hsv(hue, sat, 1f))) },
                colors = SliderDefaults.colors(thumbColor = Color(SpellColors.hsv(hue, sat, 1f)), activeTrackColor = Color(SpellColors.hsv(hue, sat, 1f))),
                modifier = Modifier.weight(1f),
            )
        }
        // Effects.
        Text(tr(R.string.spellcolorsscreen_special_effects), color = Palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        VerticalSpace(4.dp)
        for (effectRow in ColorEffect.entries.filter { it != ColorEffect.NONE }.chunked(3)) Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (e in effectRow) {
                val open = profile.effectUnlocked(e)
                val sel = look.effect == e
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .tabFrame(sel, if (sel) Palette.gold else if (open) Palette.violet else Palette.dim, 12.dp)
                        .clickable {
                            if (open) {
                                SoundEngine.play(Sfx.CLICK, 0.5f)
                                lockedTry = null
                                onChange(if (sel) SpellLook(look.color) else SpellLook(look.color, e))
                            } else {
                                SoundEngine.play(Sfx.FIZZLE, 0.4f)
                                lockedTry = e
                            }
                        }
                        .padding(vertical = 6.dp)
                        .testTag("effect_${e.name}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(if (open) e.emoji else if (e.coinPrice != null) "💰" else "🔒", fontSize = 20.sp)
                    Text(e.hebrewName, color = if (open) Palette.text else Palette.dim, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    if (!open) e.coinPrice?.let { CoinPrice(it, fontSize = 11) }
                }
            }
        }
        lockedTry?.let { e ->
            VerticalSpace(4.dp)
            val price = e.coinPrice
            if (price == null) {
                Text("🔒 ${e.emoji} ${e.hebrewName}: ${e.condition}", color = Palette.gold, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            } else {
                // Sold for gold coins: buy it right here, then it's picked at once.
                Text("${e.emoji} ${e.hebrewName} · ${tr(R.string.coin_exclusive_badge)}", color = Palette.gold, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CoinChip(profile.goldCoins) }
                VerticalSpace(4.dp)
                MagicButton(
                    "💰 " + tr(R.string.gear_buy_with_coins, price), color = Palette.gold, height = 50.dp,
                    enabled = profile.goldCoins >= price, modifier = Modifier.testTag("buyEffect"),
                    sub = if (profile.goldCoins < price) tr(R.string.coin_not_enough) else null,
                ) {
                    scope.launch {
                        if (AppGraph.repo.buyEffect(e) == ProfileRepository.BuyResult.BOUGHT) {
                            SoundEngine.play(Sfx.LEVEL_UP, 0.7f)
                            lockedTry = null
                            onChange(SpellLook(look.color, e))
                        } else SoundEngine.play(Sfx.FIZZLE, 0.4f)
                    }
                }
            }
        }
        VerticalSpace(8.dp)
        MagicButton(tr(R.string.spellcolorsscreen_done), color = Palette.violet, height = 44.dp, onClick = onDone)
    }
}

/** A shot flying across: its glow, a trail and the effect's sparkle. */
@Composable
private fun ShotPreview(s: Spell, palette: SpellPalette, modifier: Modifier) {
    val t = rememberTime()
    Canvas(modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF0A0614))) {
        drawIntoCanvas {
            val c = it.nativeCanvas
            val w = size.width
            val h = size.height
            val p = (t * 0.6f) % 1f
            val x = w * (0.1f + 0.8f * p)
            val y = h / 2f + sin(p * 6.28f) * h * 0.18f
            val effect = palette.effect(s)
            for (i in 1..10) {
                val q = (p - i * 0.025f).coerceAtLeast(0f)
                val tx = w * (0.1f + 0.8f * q)
                val ty = h / 2f + sin(q * 6.28f) * h * 0.18f
                val col = when (effect) {
                    ColorEffect.RAINBOW -> SpellColors.hsv(i * 36f + t * 200f, 0.85f, 1f)
                    ColorEffect.AURORA -> SpellColors.hsv(150f + i * 13f + 30f * sin(t * 2f), 0.7f, 1f)
                    ColorEffect.STARDUST -> if (i % 2 == 0) 0xFFFFFFFF.toInt() else 0xFF8CB4FF.toInt()
                    else -> palette.glow(s)
                }
                WizardArt.glowSprite(c, tx, ty, h * (0.22f - i * 0.015f), col, 0.5f - i * 0.04f)
            }
            if (effect == ColorEffect.SHADOW) WizardArt.glowSprite(c, x, y, h * 0.55f, 0xFF0A0014.toInt(), 0.9f)
            if (effect == ColorEffect.BLUE_FLAME) WizardArt.glowSprite(c, x, y, h * 0.6f, 0xFF1A4CFF.toInt(), 0.6f)
            WizardArt.glowSprite(c, x, y, h * 0.45f, palette.color(s), 0.8f)
            WizardArt.glowSprite(c, x, y, h * 0.18f, palette.glow(s), 1f)
            if (effect == ColorEffect.STARDUST) for (i in 0 until 5) {
                val a = -t * 3f + i * 1.2566f
                WizardArt.glowSprite(c, x + cos(a) * h * 0.22f, y + sin(a) * h * 0.22f, h * (0.05f + 0.03f * sin(t * 13f + i)), 0xFFFFFFFF.toInt(), 0.95f)
            }
            if (effect == ColorEffect.GOLDEN || effect == ColorEffect.RAINBOW) {
                for (i in 0 until 4) {
                    val a = t * 5f + i * 1.571f
                    WizardArt.glowSprite(c, x + cos(a) * h * 0.25f, y + sin(a) * h * 0.25f, h * 0.07f,
                        if (effect == ColorEffect.GOLDEN) 0xFFFFF4C8.toInt() else SpellColors.hsv(i * 90f + t * 200f, 0.85f, 1f), 0.9f)
                }
            }
        }
    }
}

@Composable
private fun rememberTime(): Float {
    val t by rememberInfiniteTransition(label = "colors").animateFloat(
        0f, 600f, infiniteRepeatable(tween(600_000, easing = LinearEasing)), label = "t",
    )
    return t
}

private fun saturationOf(c: Int): Float {
    val r = ((c shr 16) and 0xFF) / 255f
    val g = ((c shr 8) and 0xFF) / 255f
    val b = (c and 0xFF) / 255f
    val max = maxOf(r, g, b)
    return if (max <= 0f) 0f else ((max - minOf(r, g, b)) / max).coerceIn(0.1f, 1f)
}
