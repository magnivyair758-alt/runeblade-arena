package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.Profile
import com.spellcast.duel.game.Boss
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The huge glowing skull gate at the end of a chapter's path: the way to the chapter's optional
 * mega boss. It opens once the chapter's final boss is beaten.
 */
@Composable
fun MegaGate(profile: Profile, mega: Boss, onTap: (Boolean) -> Unit) {
    val unlocked = profile.bossUnlocked(mega)
    val defeated = profile.bossDefeated(mega)
    val t by rememberInfiniteTransition(label = "gate").animateFloat(
        0f, 1000f, infiniteRepeatable(tween(1_000_000, easing = LinearEasing)), label = "t",
    )
    val theme = Color(mega.theme)
    Column(
        Modifier.fillMaxWidth().testTag("megaGate")
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onTap(unlocked) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (unlocked) tr(R.string.megagate_giant_s_gate) else tr(R.string.megagate_locked_gate),
            style = glowStyle(if (unlocked) Palette.red else Palette.dim, 18, FontWeight.Bold),
        )
        Canvas(Modifier.fillMaxWidth().height(250.dp)) { drawGate(t, theme, unlocked, defeated) }
        Text(
            if (unlocked) mega.hebrewName else "???",
            style = glowStyle(if (unlocked) theme else Palette.dim, 24, FontWeight.Bold),
        )
        Text(
            when {
                defeated -> starText(profile.stars(mega)) + tr(R.string.megagate_defeated)
                unlocked -> tr(R.string.megagate_optional_mega_boss) + mega.phases + tr(R.string.megagate_phases_tap_if_you_dare)
                else -> tr(R.string.megagate_defeat_x_to_open_the_gate, mega.chapter.finalBoss?.hebrewName ?: tr(R.string.megagate_the_last_boss))
            },
            color = if (defeated) Palette.gold else Palette.dim, fontSize = if (defeated) 16.sp else 13.sp,
            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

/** The stone arch, the skull and its glow. [t] is the time in seconds. */
private fun DrawScope.drawGate(t: Float, theme: Color, unlocked: Boolean, defeated: Boolean) {
    val cx = size.width / 2f
    val h = size.height
    val s = h / 250f
    val pulse = 0.5f + 0.5f * sin(t * 2.4f)
    val glow = if (unlocked) Color(0xFFFF3B3B) else Color(0xFF6E6688)
    val eye = if (defeated) Color(0xFFFFD27A) else if (unlocked) Color(0xFFFF4D2E) else Color(0xFF4A4460)
    // Aura and rays.
    if (unlocked) {
        drawCircle(
            Brush.radialGradient(listOf(theme.copy(alpha = 0.55f), glow.copy(alpha = 0.25f), Color.Transparent), Offset(cx, h * 0.5f), 150f * s),
            150f * s, Offset(cx, h * 0.5f),
        )
        for (i in 0 until 12) {
            val a = i / 12f * 2f * PI.toFloat() + t * 0.25f
            val r0 = 70f * s
            val r1 = (120f + 18f * sin(t * 3f + i)) * s
            drawLine(
                glow.copy(alpha = 0.18f + 0.12f * pulse), Offset(cx + cos(a) * r0, h * 0.5f + sin(a) * r0),
                Offset(cx + cos(a) * r1, h * 0.5f + sin(a) * r1), 5f * s, StrokeCap.Round,
            )
        }
    }
    // The arch: two pillars and a curved top.
    val stone = if (unlocked) Color(0xFF3A2F4A) else Color(0xFF26222F)
    val edge = if (unlocked) theme.copy(alpha = 0.6f + 0.4f * pulse) else Color(0x66A99BC4)
    val left = cx - 105f * s
    val right = cx + 105f * s
    val top = 40f * s
    val bottom = h - 6f * s
    for (x in listOf(left, right)) {
        drawRoundRect(stone, Offset(x - 16f * s, top + 50f * s), Size(32f * s, bottom - top - 50f * s), CornerRadius(4f * s))
        drawRoundRect(edge, Offset(x - 16f * s, top + 50f * s), Size(32f * s, bottom - top - 50f * s), CornerRadius(4f * s), style = Stroke(2f * s))
        // Glowing runes on the pillars.
        for (k in 0 until 4) {
            val y = top + 80f * s + k * 38f * s
            val a = if (unlocked) 0.35f + 0.6f * (0.5f + 0.5f * sin(t * 3f + k + x)) else 0.15f
            drawCircle(theme.copy(alpha = a), 4f * s, Offset(x, y))
        }
    }
    val arch = Path().apply {
        moveTo(left - 16f * s, top + 56f * s)
        cubicTo(left, top - 30f * s, right, top - 30f * s, right + 16f * s, top + 56f * s)
        lineTo(right - 16f * s, top + 60f * s)
        cubicTo(right - 20f * s, top, left + 20f * s, top, left + 16f * s, top + 60f * s)
        close()
    }
    drawPath(arch, stone)
    drawPath(arch, edge, style = Stroke(2f * s))
    // The dark doorway.
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFF06030C), if (unlocked) glow.copy(alpha = 0.35f) else Color(0xFF0E0A16))),
        Offset(left + 16f * s, top + 50f * s), Size(right - left - 32f * s, bottom - top - 50f * s), CornerRadius(8f * s),
    )
    // The skull.
    val sy = h * 0.52f + 4f * s * sin(t * 1.3f)
    val bone = if (unlocked) Color(0xFFEDE3D0) else Color(0xFF6D6779)
    drawCircle(bone, 52f * s, Offset(cx, sy - 12f * s))
    drawRoundRect(bone, Offset(cx - 34f * s, sy + 14f * s), Size(68f * s, 38f * s), CornerRadius(12f * s))
    // Cheekbones shading.
    drawCircle(Color(0x33000000), 18f * s, Offset(cx - 34f * s, sy + 12f * s))
    drawCircle(Color(0x33000000), 18f * s, Offset(cx + 34f * s, sy + 12f * s))
    // Eye sockets with burning eyes.
    for (side in listOf(-1f, 1f)) {
        val ex = cx + side * 20f * s
        val ey = sy - 4f * s
        drawOval(Color(0xFF0A0510), Offset(ex - 15f * s, ey - 13f * s), Size(30f * s, 26f * s))
        val ea = if (unlocked) 0.65f + 0.35f * pulse else 0.4f
        drawCircle(Brush.radialGradient(listOf(eye.copy(alpha = ea), Color.Transparent), Offset(ex, ey), 16f * s), 16f * s, Offset(ex, ey))
        drawCircle(eye.copy(alpha = ea), 4.5f * s, Offset(ex, ey))
    }
    // Nose.
    drawPath(Path().apply {
        moveTo(cx, sy + 8f * s); lineTo(cx - 7f * s, sy + 22f * s); lineTo(cx + 7f * s, sy + 22f * s); close()
    }, Color(0xFF0A0510))
    // Teeth.
    for (k in -3..3) {
        val x = cx + k * 8.5f * s
        drawLine(Color(0xFF3A3040), Offset(x, sy + 30f * s), Offset(x, sy + 50f * s), 2f * s)
    }
    drawLine(Color(0xFF3A3040), Offset(cx - 30f * s, sy + 40f * s), Offset(cx + 30f * s, sy + 40f * s), 2f * s)
    // A crack across the cranium.
    drawPath(Path().apply {
        moveTo(cx + 12f * s, sy - 62f * s); lineTo(cx + 4f * s, sy - 46f * s); lineTo(cx + 14f * s, sy - 36f * s); lineTo(cx + 6f * s, sy - 26f * s)
    }, Color(0x88302838), style = Stroke(2.2f * s))
    if (!unlocked) {
        // Chains across the gate.
        for (dir in listOf(-1f, 1f)) {
            val a = Offset(left + 10f * s, top + 70f * s + (if (dir > 0) 0f else 100f * s))
            val b = Offset(right - 10f * s, top + 70f * s + (if (dir > 0) 100f * s else 0f))
            for (k in 0..14) {
                val p = Offset(a.x + (b.x - a.x) * k / 14f, a.y + (b.y - a.y) * k / 14f)
                drawOval(Color(0xFF8A8399), Offset(p.x - 7f * s, p.y - 4.5f * s), Size(14f * s, 9f * s), style = Stroke(2.6f * s))
            }
        }
        drawCircle(Color(0xFF8A8399), 13f * s, Offset(cx, top + 120f * s))
        drawRoundRect(Color(0xFF5E5870), Offset(cx - 16f * s, top + 120f * s), Size(32f * s, 26f * s), CornerRadius(4f * s))
    }
    if (defeated) {
        // A golden crown of victory.
        val cy = sy - 70f * s
        val crown = Path().apply {
            moveTo(cx - 30f * s, cy + 14f * s); lineTo(cx - 30f * s, cy - 6f * s); lineTo(cx - 16f * s, cy + 4f * s)
            lineTo(cx, cy - 14f * s); lineTo(cx + 16f * s, cy + 4f * s); lineTo(cx + 30f * s, cy - 6f * s); lineTo(cx + 30f * s, cy + 14f * s); close()
        }
        drawPath(crown, Palette.gold)
        drawPath(crown, Color(0xFFFFF1C2), style = Stroke(1.5f * s))
    }
}

/**
 * The mega boss entrance: the screen goes dark, the skull flares, the giant's name slams in with a
 * shake. Tap to skip; [onDone] runs at the end.
 */
@Composable
fun MegaIntroCinematic(boss: Boss, onDone: () -> Unit) {
    var tSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(boss) {
        SoundEngine.play(Sfx.GONG, 0.9f)
        val start = withFrameNanos { it }
        var boomed = false
        while (tSec < DURATION) {
            val now = withFrameNanos { it }
            // A tap to skip sets the time to the end.
            if (tSec < DURATION) tSec = maxOf(tSec, (now - start) / 1e9f)
            if (!boomed && tSec > 1.1f) { boomed = true; SoundEngine.play(Sfx.BIG_BOOM, 1f) }
        }
        onDone()
    }
    val theme = Color(boss.theme)
    val reveal = ((tSec - 1.1f) / 0.35f).coerceIn(0f, 1f)
    val shake = if (tSec in 1.1f..1.7f) (1.7f - tSec) * 26f * sin(tSec * 90f) else 0f
    val fadeOut = ((DURATION - tSec) / 0.4f).coerceIn(0f, 1f)
    Box(
        Modifier.fillMaxSize().testTag("megaIntro").alpha(fadeOut)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { tSec = DURATION },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(0xF2050208))
            val c = Offset(size.width / 2f, size.height * 0.42f)
            val grow = (tSec / 1.1f).coerceIn(0f, 1f)
            val r = size.minDimension * (0.15f + 0.55f * grow)
            drawCircle(Brush.radialGradient(listOf(theme.copy(alpha = 0.5f * grow), Color.Transparent), c, r), r, c)
            if (reveal > 0f) {
                // The shock ring of the giant's arrival.
                val ring = size.minDimension * (0.2f + 1.2f * ((tSec - 1.1f) / 1.2f).coerceIn(0f, 1f))
                drawCircle(Color(0xFFFF4D2E).copy(alpha = (1f - (tSec - 1.1f) / 1.2f).coerceIn(0f, 1f) * 0.8f), ring, c, style = Stroke(10f))
                for (i in 0 until 16) {
                    val a = i / 16f * 2f * PI.toFloat()
                    val len = size.minDimension * 0.5f * reveal
                    drawLine(theme.copy(alpha = 0.25f * reveal), c, Offset(c.x + cos(a) * len, c.y + sin(a) * len), 6f, StrokeCap.Round)
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().graphicsLayer { translationX = shake; translationY = shake * 0.6f },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BossPortrait(boss, Modifier.fillMaxWidth().height(260.dp).alpha((tSec / 1.1f).coerceIn(0.05f, 1f)))
            Text(tr(R.string.megagate_mega_boss), style = glowStyle(Palette.red, 22, FontWeight.Bold), modifier = Modifier.alpha(reveal))
            Text(
                boss.hebrewName, style = glowStyle(theme, 46),
                modifier = Modifier.alpha(reveal).graphicsLayer { val k = 1.8f - 0.8f * reveal; scaleX = k; scaleY = k },
            )
            Text(boss.title, color = Palette.text, fontSize = 16.sp, modifier = Modifier.alpha(((tSec - 1.6f) / 0.4f).coerceIn(0f, 1f)))
        }
    }
}

private const val DURATION = 3.2f
