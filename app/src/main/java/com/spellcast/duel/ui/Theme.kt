package com.spellcast.duel.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import com.spellcast.duel.R
import com.spellcast.duel.tr
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.fx.GameView
import com.spellcast.duel.fx.RuneArt
import com.spellcast.duel.fx.Scene
import com.spellcast.duel.game.Spell

object Palette {
    val night = Color(0xFF07040F)
    val panel = Color(0xCC160B2A)
    val panelBorder = Color(0xFF5B3A9E)
    val violet = Color(0xFFB46CFF)
    val cyan = Color(0xFF7FF3FF)
    val gold = Color(0xFFFFD54A)
    val ember = Color(0xFFFF8A3D)
    val text = Color(0xFFF2EAFF)
    val dim = Color(0xFFA99BC4)
    val green = Color(0xFF5CFF9A)
    val red = Color(0xFFFF4A5A)
}

@Composable
fun SpellcastTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.violet,
            secondary = Palette.cyan,
            background = Palette.night,
            surface = Color(0xFF140A24),
            onPrimary = Color.Black,
            onBackground = Palette.text,
            onSurface = Palette.text,
        ),
        typography = Fonts.typography,
        content = content,
    )
}

/** Glowing title text in the display font. */
fun glowStyle(color: Color, size: Int, weight: FontWeight = FontWeight.Black) = TextStyle(
    color = Color.White,
    fontSize = size.sp,
    fontWeight = weight,
    fontFamily = Fonts.display,
    fontSynthesis = androidx.compose.ui.text.font.FontSynthesis.None,
    textAlign = TextAlign.Center,
    shadow = Shadow(color = color, offset = Offset.Zero, blurRadius = size * 0.8f),
)

/** A [Scene] hosted in Compose. */
@Composable
fun GameSurface(scene: Scene, modifier: Modifier = Modifier, onView: (GameView) -> Unit = {}) {
    AndroidView(
        modifier = modifier,
        factory = { ctx -> GameView(ctx).also { it.scene = scene; onView(it) } },
        update = { it.scene = scene },
    )
}

/** A big ornate banner button: a beveled metal frame in [color], a soft pulse, and a squash on press. */
@Composable
fun MagicButton(
    text: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    color: Color = Palette.violet,
    enabled: Boolean = true,
    height: Dp = 64.dp,
    onClick: () -> Unit,
) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.4f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "p"
    )
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .pressScale(interaction)
            .alpha(if (enabled) 1f else 0.45f)
            .ornateFrame(color, 16.dp, glow = if (enabled) pulse * 0.8f else 0f, studs = height >= 50.dp)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null) {
                SoundEngine.play(Sfx.CLICK, 0.6f)
                onClick()
            }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = glowStyle(color, 20, FontWeight.Bold), maxLines = 1)
            if (sub != null) Text(sub, color = Palette.text.copy(alpha = 0.75f), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, border: Color = Palette.panelBorder, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .ornateFrame(border, 18.dp, fill = Color(0xF0120A22))
            .padding(18.dp),
        content = content,
    )
}

/**
 * Title bar with a back button (RTL: the arrow points right, at the start edge), the screen's
 * emblem when it has one, and an ornamental line under it.
 */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, help: String? = null, emblem: EmblemKind? = null, tint: Color = Palette.violet) {
    val guide = LocalGuide.current
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, start = 4.dp, end = 4.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { SoundEngine.play(Sfx.CLICK, 0.6f); onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr(R.string.theme_back), tint = Palette.text)
            }
            if (emblem != null) {
                Emblem(emblem, Modifier.size(44.dp))
                Spacer(Modifier.width(6.dp))
            }
            TitleText(title, androidx.compose.ui.graphics.lerp(tint, Color.White, 0.25f), 26, Modifier.weight(1f), align = TextAlign.Start)
            if (help != null && guide != null) {
                // "?" opens the guide at this screen's topic.
                IconButton(onClick = { SoundEngine.play(Sfx.CLICK, 0.6f); guide(help) }, modifier = Modifier.testTag("help_$help")) {
                    Text("?", style = glowStyle(Palette.cyan, 24), modifier = Modifier.semantics { contentDescription = tr(R.string.guide_help) })
                }
            } else Spacer(Modifier.width(48.dp))
        }
        OrnateDivider(androidx.compose.ui.graphics.lerp(tint, Palette.gold, 0.6f), Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(12.dp))
    }
}

/** Draws a spell's rune with the game's glow renderer. */
@Composable
fun RuneIcon(spell: Spell, modifier: Modifier = Modifier.size(56.dp), color: Int = spell.color, progress: Float = 1f) {
    androidx.compose.foundation.Canvas(modifier) {
        drawIntoCanvas { c ->
            RuneArt.draw(c.nativeCanvas, spell, size.width / 2f, size.height / 2f, size.minDimension * 0.8f, color, size.minDimension * 0.05f, progress)
        }
    }
}

@Composable
fun XpBar(progress: Float, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier.height(10.dp)) {
        val r = CornerRadius(size.height / 2f)
        drawRoundRect(Color(0xFF241238), cornerRadius = r)
        drawRoundRect(
            Brush.horizontalGradient(listOf(Palette.violet, Palette.cyan)),
            size = androidx.compose.ui.geometry.Size(size.width * progress.coerceIn(0f, 1f), size.height),
            cornerRadius = r,
        )
        drawRoundRect(Color.White.copy(alpha = 0.3f), cornerRadius = r, style = Stroke(1.dp.toPx()))
    }
}

@Composable
fun FullScreenBox(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        MagicBackdrop()
        content()
    }
}

@Composable
fun VerticalSpace(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun Centered(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Keeps the screen on while this composable is shown. */
@Composable
fun KeepScreenOn() {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}
