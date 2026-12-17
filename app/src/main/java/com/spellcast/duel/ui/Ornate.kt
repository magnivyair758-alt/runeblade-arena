package com.spellcast.duel.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.R
import kotlin.math.PI
import kotlin.math.sin

/**
 * The look of the menus: a decorative display font for titles (Suez One), a clean body font
 * (Rubik), both under the SIL Open Font License (texts in assets/licenses), ornate banner frames
 * and an animated backdrop. Glyphs a font lacks (emoji, symbols) fall back to the system fonts.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
object Fonts {
    val display = FontFamily(Font(R.font.suez_one))
    val body = FontFamily(
        Font(R.font.rubik, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
        Font(R.font.rubik, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
        Font(R.font.rubik, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
        Font(R.font.rubik, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
        Font(R.font.rubik, FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900))),
    )

    /** Material's type scale, every style in the body font. */
    val typography: Typography = Typography().let { t ->
        fun TextStyle.b() = copy(fontFamily = body)
        Typography(
            displayLarge = t.displayLarge.copy(fontFamily = display), displayMedium = t.displayMedium.copy(fontFamily = display),
            displaySmall = t.displaySmall.copy(fontFamily = display),
            headlineLarge = t.headlineLarge.b(), headlineMedium = t.headlineMedium.b(), headlineSmall = t.headlineSmall.b(),
            titleLarge = t.titleLarge.b(), titleMedium = t.titleMedium.b(), titleSmall = t.titleSmall.b(),
            bodyLarge = t.bodyLarge.b(), bodyMedium = t.bodyMedium.b(), bodySmall = t.bodySmall.b(),
            labelLarge = t.labelLarge.b(), labelMedium = t.labelMedium.b(), labelSmall = t.labelSmall.b(),
        )
    }
}

/** A title in the display font: a dark drop shadow under a colored glow. */
@Composable
fun TitleText(text: String, color: Color, size: Int, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center) {
    Box(modifier) {
        Text(
            text,
            style = TextStyle(
                color = Color(0xCC000000), fontSize = size.sp, fontFamily = Fonts.display, textAlign = align, fontSynthesis = FontSynthesis.None,
                shadow = Shadow(Color.Black, Offset(0f, size * 0.12f), size * 0.25f),
            ),
            modifier = Modifier.clearAndSetSemantics {}.graphicsLayer { translationY = size * 0.10f * density },
        )
        Text(text, style = glowStyle(color, size).copy(textAlign = align))
    }
}

/** A little bigger, then back: buttons squash while pressed. */
fun Modifier.pressScale(interaction: MutableInteractionSource, pressed: Float = 0.95f): Modifier = composed {
    val down by interaction.collectIsPressedAsState()
    val k by animateFloatAsState(if (down) pressed else 1f, spring(dampingRatio = 0.45f, stiffness = 900f), label = "press")
    graphicsLayer { scaleX = k; scaleY = k }
}

/** The metal of a frame: a light and a dark tone of [tint] mixed with old gold. */
class Metal(tint: Color) {
    val light = lerp(lerp(tint, Color(0xFFFFE9A8), 0.55f), Color.White, 0.25f)
    val mid = lerp(tint, Color(0xFFC8962E), 0.5f)
    val dark = lerp(lerp(tint, Color(0xFF5A3A10), 0.6f), Color.Black, 0.35f)
}

/**
 * Draws an ornate banner behind the content: a beveled metal frame with an inner line, corner
 * studs and diamonds, a deep gradient field with a faint woven texture and a top highlight.
 * [glow] (0..1) adds an outer halo.
 */
fun Modifier.ornateFrame(tint: Color, radius: Dp = 18.dp, glow: Float = 0f, fill: Color? = null, studs: Boolean = true): Modifier = drawBehind {
    drawOrnateFrame(tint, radius.toPx(), glow, fill, studs)
}

fun DrawScope.drawOrnateFrame(tint: Color, r: Float, glow: Float = 0f, fill: Color? = null, studs: Boolean = true) {
    val metal = Metal(tint)
    val w = size.width; val h = size.height
    val edge = 3.2.dp.toPx()
    // Outer halo.
    if (glow > 0f) for (i in 3 downTo 1) {
        val g = i * 4.dp.toPx()
        drawRoundRect(tint.copy(alpha = 0.12f * glow / i), Offset(-g, -g), Size(w + 2 * g, h + 2 * g), CornerRadius(r + g))
    }
    // Drop shadow.
    drawRoundRect(Color(0x99000000), Offset(0f, 3.dp.toPx()), Size(w, h), CornerRadius(r))
    // Metal rim: light at the top, dark at the bottom (a bevel).
    drawRoundRect(Brush.verticalGradient(listOf(metal.light, metal.mid, metal.dark, metal.mid)), cornerRadius = CornerRadius(r))
    // The field.
    val inner = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(edge, edge, w - edge, h - edge, CornerRadius(r - edge)))
    }
    val base = fill ?: lerp(tint, Color(0xFF0C0618), 0.72f)
    clipPath(inner) {
        drawRect(Brush.verticalGradient(listOf(lerp(base, tint, 0.28f), base, lerp(base, Color.Black, 0.45f))))
        // Woven texture: faint diagonal threads both ways.
        val step = 7.dp.toPx()
        var x = -h
        while (x < w) {
            drawLine(Color.White.copy(alpha = 0.035f), Offset(x, 0f), Offset(x + h, h), 1f)
            drawLine(Color.Black.copy(alpha = 0.10f), Offset(x + h, 0f), Offset(x, h), 1f)
            x += step
        }
        // Light from above and a soft vignette at the sides.
        drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.16f), 0.45f to Color.Transparent))
        drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.18f to Color.Transparent, 0.82f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f)))
    }
    // Inner engraved line.
    val inset = edge + 2.5.dp.toPx()
    drawRoundRect(
        metal.light.copy(alpha = 0.55f), Offset(inset, inset), Size(w - 2 * inset, h - 2 * inset), CornerRadius(r - inset),
        style = Stroke(1.dp.toPx()),
    )
    drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(edge, edge), Size(w - 2 * edge, h - 2 * edge), CornerRadius(r - edge), style = Stroke(1.dp.toPx()))
    if (!studs) return
    // Corner studs and diamonds on the top and bottom edges.
    val sr = 3.dp.toPx()
    for ((cx, cy) in listOf(r * 0.62f to r * 0.62f, w - r * 0.62f to r * 0.62f, r * 0.62f to h - r * 0.62f, w - r * 0.62f to h - r * 0.62f)) stud(cx, cy, sr, metal)
    if (w > 160.dp.toPx()) {
        diamond(w / 2f, edge / 2f + 0.5f, 6.dp.toPx(), metal)
        diamond(w / 2f, h - edge / 2f - 0.5f, 6.dp.toPx(), metal)
    }
}

private fun DrawScope.stud(cx: Float, cy: Float, r: Float, m: Metal) {
    drawCircle(Color.Black.copy(alpha = 0.6f), r * 1.25f, Offset(cx, cy + r * 0.3f))
    drawCircle(Brush.radialGradient(listOf(m.light, m.mid, m.dark), Offset(cx - r * 0.35f, cy - r * 0.35f), r * 1.4f), r, Offset(cx, cy))
}

private fun DrawScope.diamond(cx: Float, cy: Float, r: Float, m: Metal) {
    val p = Path().apply {
        moveTo(cx, cy - r * 0.75f); lineTo(cx + r, cy); lineTo(cx, cy + r * 0.75f); lineTo(cx - r, cy); close()
    }
    drawPath(p, Brush.verticalGradient(listOf(m.light, m.dark), cy - r, cy + r))
    drawPath(p, Color.Black.copy(alpha = 0.6f), style = Stroke(1f))
}

/**
 * The menus' living background: a deep night gradient, slow parallax layers of stars and
 * drifting motes in [tint], and a vignette. Cheap enough for every screen.
 */
@Composable
fun MagicBackdrop(modifier: Modifier = Modifier.fillMaxSize(), tint: Color = Palette.violet) {
    val t by rememberInfiniteTransition(label = "backdrop").animateFloat(
        0f, 600f, infiniteRepeatable(tween(600_000, easing = LinearEasing)), label = "t",
    )
    val motes = remember { List(46) { Mote(it) } }
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0B0620), Palette.night, Color(0xFF05030B))))
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.16f), Color.Transparent), Offset(size.width * 0.75f, size.height * 0.18f), size.width * 0.8f), size.width * 0.8f, Offset(size.width * 0.75f, size.height * 0.18f))
        drawCircle(Brush.radialGradient(listOf(Palette.cyan.copy(alpha = 0.08f), Color.Transparent), Offset(size.width * 0.1f, size.height * 0.8f), size.width * 0.7f), size.width * 0.7f, Offset(size.width * 0.1f, size.height * 0.8f))
        drawScenery(t, tint)
        for (m in motes) {
            // Far layers move slowly, near ones faster and bigger (parallax).
            val speed = 4f + m.depth * 18f
            val y = ((m.y * size.height - t * speed) % size.height + size.height) % size.height
            val x = m.x * size.width + sin(t * 0.3f * (0.5f + m.depth) + m.phase) * 14.dp.toPx() * m.depth
            val tw = 0.55f + 0.45f * sin(t * (1.2f + m.depth * 2f) + m.phase)
            val r = (0.8f + m.depth * 2.2f).dp.toPx()
            val c = if (m.gold) Palette.gold else if (m.depth > 0.6f) tint else Color.White
            drawCircle(c.copy(alpha = 0.10f * tw * m.depth), r * 4f, Offset(x, y))
            drawCircle(c.copy(alpha = (0.25f + 0.55f * m.depth) * tw), r, Offset(x, y))
        }
        drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)), Offset(size.width / 2f, size.height / 2f), size.maxDimension * 0.75f))
    }
}

private class Mote(i: Int) {
    private val rnd = kotlin.random.Random(i * 7919 + 13)
    val x = rnd.nextFloat()
    val y = rnd.nextFloat()
    val depth = rnd.nextFloat()
    val phase = rnd.nextFloat() * 2f * PI.toFloat()
    val gold = rnd.nextFloat() < 0.15f
}

/** A thin ornamental divider: a line that fades out at both ends with a diamond in the middle. */
@Composable
fun OrnateDivider(color: Color = Palette.gold, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val y = size.height / 2f
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, color.copy(alpha = 0.8f), Color.Transparent)), Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
        diamond(size.width / 2f, y, 5.dp.toPx(), Metal(color))
    }
}

/** Centers content over the animated backdrop. */
@Composable
fun BackdropBox(tint: Color = Palette.violet, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        MagicBackdrop(tint = tint)
        content()
    }
}

/**
 * The frame of a tab or a choice chip: an ornate metal frame in [tint] when [selected], a dark
 * inset well with a thin rim otherwise.
 */
fun Modifier.tabFrame(selected: Boolean, tint: Color, radius: Dp = 12.dp): Modifier = drawBehind {
    if (selected) {
        drawOrnateFrame(tint, radius.toPx(), glow = 0.6f, studs = false)
    } else {
        val r = CornerRadius(radius.toPx())
        drawRoundRect(Brush.verticalGradient(listOf(Color(0x77000000), Color(0x44000000))), cornerRadius = r)
        drawRoundRect(lerp(tint, Color(0xFF8A80A0), 0.55f).copy(alpha = 0.5f), cornerRadius = r, style = Stroke(1.dp.toPx()))
        drawLine(Color.White.copy(alpha = 0.06f), Offset(radius.toPx(), 1.5.dp.toPx()), Offset(size.width - radius.toPx(), 1.5.dp.toPx()), 1.dp.toPx())
    }
}

/**
 * A round medallion behind the content (campaign nodes, portraits): a halo when [glow] > 0, a
 * drop shadow, a beveled metal ring in [tint] set with studs, and an engraved inner edge.
 * Pad the content by about 7.dp so it sits inside the ring.
 */
fun Modifier.medallion(tint: Color, glow: Float = 0f): Modifier = drawBehind {
    val m = Metal(tint)
    val r = size.minDimension / 2f
    val c = Offset(size.width / 2f, size.height / 2f)
    val rim = 7.dp.toPx()
    if (glow > 0f) drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.55f * glow), Color.Transparent), c, r * 1.35f), r * 1.35f, c)
    drawCircle(Color(0x99000000), r, c + Offset(0f, 3.dp.toPx()))
    drawCircle(Brush.verticalGradient(listOf(m.light, m.mid, m.dark, m.mid), c.y - r, c.y + r), r, c)
    drawCircle(Color.Black.copy(alpha = 0.55f), r - 0.5f, c, style = Stroke(1.dp.toPx()))
    drawCircle(m.light.copy(alpha = 0.7f), r - rim * 0.25f, c, style = Stroke(1.dp.toPx()))
    for (k in 0 until 12) {
        val a = k * PI.toFloat() / 6f
        stud(c.x + kotlin.math.cos(a) * (r - rim / 2f), c.y + kotlin.math.sin(a) * (r - rim / 2f), 1.6.dp.toPx(), m)
    }
    drawCircle(Color.Black.copy(alpha = 0.7f), r - rim, c, style = Stroke(1.5.dp.toPx()))
}

enum class ResultMood { WIN, LEGEND, LOSS, NEUTRAL }

/**
 * The top of a results screen: the emblem pops in over turning rays of light (a win) or a
 * dark red haze (a loss), with the title in the display font.
 */
@Composable
fun ResultHeader(title: String, mood: ResultMood, textSize: Int = 42) {
    val t by rememberInfiniteTransition(label = "result").animateFloat(
        0f, 360f, infiniteRepeatable(tween(36_000, easing = LinearEasing)), label = "t",
    )
    val pop = remember { androidx.compose.animation.core.Animatable(0.3f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 240f)) }
    val color = when (mood) {
        ResultMood.WIN, ResultMood.LEGEND -> Palette.gold
        ResultMood.LOSS -> Palette.red
        ResultMood.NEUTRAL -> Palette.violet
    }
    val emblem = when (mood) {
        ResultMood.WIN -> EmblemKind.TROPHY
        ResultMood.LEGEND -> EmblemKind.RANK
        ResultMood.LOSS -> EmblemKind.SURVIVAL
        ResultMood.NEUTRAL -> EmblemKind.MULTIPLAYER
    }
    Box(Modifier.fillMaxWidth().height(156.dp), contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.height * 0.95f
            if (mood == ResultMood.WIN || mood == ResultMood.LEGEND) {
                val n = 16
                for (k in 0 until n) {
                    val a = Math.toRadians((t + k * 360f / n).toDouble())
                    val a2 = Math.toRadians((t + k * 360f / n + 9f).toDouble())
                    val p = Path().apply {
                        moveTo(c.x, c.y)
                        lineTo(c.x + (kotlin.math.cos(a) * r).toFloat(), c.y + (kotlin.math.sin(a) * r).toFloat())
                        lineTo(c.x + (kotlin.math.cos(a2) * r).toFloat(), c.y + (kotlin.math.sin(a2) * r).toFloat())
                        close()
                    }
                    drawPath(p, Brush.radialGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent), c, r))
                }
            }
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = if (mood == ResultMood.LOSS) 0.35f else 0.45f), Color.Transparent), c, r * 0.7f), r * 0.7f, c)
        }
        Emblem(emblem, Modifier.size(104.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value })
        Box(Modifier.align(Alignment.BottomCenter).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
            TitleText(title, color, textSize)
        }
    }
}

/**
 * The far scenery of the backdrop: a moon, a mountain ridge with a castle and nearer hills,
 * each layer drifting sideways at its own speed (parallax), with mist between them.
 */
private fun DrawScope.drawScenery(t: Float, tint: Color) {
    val w = size.width
    val h = size.height
    val tau = 2f * PI.toFloat()
    // Moon.
    val moon = Offset(w * 0.82f, h * 0.11f)
    val mr = w * 0.06f
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF2D0).copy(alpha = 0.25f), Color.Transparent), moon, mr * 4f), mr * 4f, moon)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6E0), Color(0xFFD8C8A8)), moon - Offset(mr * 0.3f, mr * 0.3f), mr * 1.3f), mr, moon, alpha = 0.55f)
    for ((dx, dy, cr) in listOf(Triple(0.3f, 0.15f, 0.16f), Triple(-0.25f, 0.35f, 0.1f), Triple(0.05f, -0.35f, 0.08f))) {
        drawCircle(Color(0xFFB8A888).copy(alpha = 0.22f), mr * cr, moon + Offset(mr * dx, mr * dy))
    }
    // A periodic ridge (seamless when it wraps around).
    fun ridge(base: Float, amp: Float, shift: Float, k1: Int, k2: Int, k3: Int): Path = Path().apply {
        moveTo(0f, h)
        val steps = 48
        for (i in 0..steps) {
            val x = w * i / steps
            val u = (x + shift) / w
            val y = base - amp * (0.55f * sin(tau * k1 * u) + 0.3f * sin(tau * k2 * u + 1.3f) + 0.15f * sin(tau * k3 * u + 2.1f))
            lineTo(x, y)
        }
        lineTo(w, h)
        close()
    }
    val farShift = (t * 3.dp.toPx()) % w
    val far = ridge(h * 0.80f, h * 0.06f, farShift, 2, 5, 9)
    drawPath(far, Brush.verticalGradient(listOf(lerp(tint, Color(0xFF1A1030), 0.75f).copy(alpha = 0.55f), Color(0xFF0A0618).copy(alpha = 0.7f)), h * 0.7f, h))
    // A castle on the far ridge, drifting with it.
    val cx = ((w * 0.25f - farShift) % w + w) % w
    val base = h * 0.80f
    val castle = Path()
    for ((dx, tw, th) in listOf(Triple(-0.05f, 0.022f, 0.07f), Triple(0f, 0.03f, 0.1f), Triple(0.045f, 0.02f, 0.06f))) {
        val l = cx + dx * w
        val tt = base - th * h
        castle.addRect(androidx.compose.ui.geometry.Rect(l, tt, l + tw * w, base + 4f))
        castle.moveTo(l - tw * w * 0.2f, tt); castle.lineTo(l + tw * w * 0.5f, tt - th * h * 0.45f); castle.lineTo(l + tw * w * 1.2f, tt); castle.close()
    }
    castle.addRect(androidx.compose.ui.geometry.Rect(cx - 0.04f * w, base - 0.035f * h, cx + 0.06f * w, base + 4f))
    drawPath(castle, Color(0xFF0E0820).copy(alpha = 0.8f))
    // Lit windows.
    val flicker = 0.6f + 0.4f * sin(t * 2.3f)
    for ((dx, dy) in listOf(0.012f to 0.07f, 0.012f to 0.045f, -0.042f to 0.045f, 0.05f to 0.035f)) {
        drawRect(Color(0xFFFFC870).copy(alpha = 0.55f * flicker), Offset(cx + dx * w, base - dy * h), Size(2.dp.toPx(), 3.dp.toPx()))
    }
    // Mist, then nearer hills that drift faster.
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, tint.copy(alpha = 0.08f), Color.Transparent), h * 0.74f, h * 0.9f))
    val near = ridge(h * 0.9f, h * 0.045f, (t * 8.dp.toPx()) % w, 3, 7, 11)
    drawPath(near, Brush.verticalGradient(listOf(Color(0xFF0C0718).copy(alpha = 0.85f), Color(0xFF040209)), h * 0.84f, h))
}
