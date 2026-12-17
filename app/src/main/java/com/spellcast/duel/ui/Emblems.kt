package com.spellcast.duel.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** The illustrated emblem of each menu section, drawn in code (no image files). */
enum class EmblemKind(val glow: Color) {
    DAILY(Color(0xFFFF8A2A)),
    TRAINING(Color(0xFF6FE07A)),
    JOURNEY(Color(0xFFFFC94A)),
    SURVIVAL(Color(0xFFFF4A4A)),
    AI(Color(0xFFE0A060)),
    DUEL(Color(0xFF5AA8FF)),
    GROUP(Color(0xFF6FE07A)),
    SPELLBOOK(Color(0xFFB57BFF)),
    SHOP(Color(0xFF4AE0E8)),
    WARDROBE(Color(0xFFE0B060)),
    SETTINGS(Color(0xFFB8C0D8)),
    GUIDE(Color(0xFF7FD8FF)),
    RANK(Color(0xFFFFB040)),
    COIN(Color(0xFFFFD050)),
    PLAY(Color(0xFFFF6A4A)),
    MULTIPLAYER(Color(0xFF5AA8FF)),
    ORB(Color(0xFF9A7BFF)),
    PALETTE(Color(0xFFFF7AC8)),
    TROPHY(Color(0xFFFFD050)),
}

/** Draws [kind] filling [modifier]'s square; it breathes and flickers unless [animate] is off. */
@Composable
fun Emblem(kind: EmblemKind, modifier: Modifier, animate: Boolean = true, halo: Boolean = true) {
    val t = if (animate) {
        val v by rememberInfiniteTransition(label = "emblem").animateFloat(
            0f, 600f, infiniteRepeatable(tween(600_000, easing = LinearEasing)), label = "t",
        )
        v
    } else 0.8f
    Canvas(modifier) { drawEmblem(kind, t, halo) }
}

fun DrawScope.drawEmblem(kind: EmblemKind, t: Float, halo: Boolean = true) {
    val s = size.minDimension / 100f
    translate((size.width - 100f * s) / 2f, (size.height - 100f * s) / 2f) {
        scale(s, s, pivot = Offset.Zero) {
            if (halo) {
                val pulse = 0.75f + 0.25f * sin(t * 2.2f)
                drawCircle(
                    Brush.radialGradient(listOf(kind.glow.copy(alpha = 0.42f * pulse), Color.Transparent), Offset(50f, 52f), 50f),
                    50f, Offset(50f, 52f),
                )
            }
            when (kind) {
                EmblemKind.DAILY -> daily(t)
                EmblemKind.TRAINING -> training()
                EmblemKind.JOURNEY -> journey(t)
                EmblemKind.SURVIVAL -> survival()
                EmblemKind.AI -> ai(t)
                EmblemKind.DUEL -> duel(t)
                EmblemKind.GROUP -> group(t)
                EmblemKind.SPELLBOOK -> spellbook(t)
                EmblemKind.SHOP -> shop(t)
                EmblemKind.WARDROBE -> wardrobe()
                EmblemKind.SETTINGS -> settings(t)
                EmblemKind.GUIDE -> guide()
                EmblemKind.RANK -> rank(t)
                EmblemKind.COIN -> coin(t, spin = false)
                EmblemKind.PLAY -> play(t)
                EmblemKind.MULTIPLAYER -> multiplayer(t)
                EmblemKind.ORB -> orb(t)
                EmblemKind.PALETTE -> palette(t)
                EmblemKind.TROPHY -> trophy(t)
            }
        }
    }
}

// ---- palette and helpers ----

private val OUT = Color(0xFF170C14)
private val GOLD_L = Color(0xFFFFEBA6)
private val GOLD = Color(0xFFF2B33D)
private val GOLD_D = Color(0xFF8E5310)
private val WOOD_L = Color(0xFFB57A45)
private val WOOD_D = Color(0xFF5E3418)
private val STEEL_L = Color(0xFFF2F6FA)
private val STEEL_D = Color(0xFF7D8A9C)
private val BONE_L = Color(0xFFFFF8E8)
private val BONE_D = Color(0xFFC9B48E)
private val SKIN = Color(0xFFF2C9A0)

private fun v(top: Color, bottom: Color, y0: Float, y1: Float) = Brush.verticalGradient(listOf(top, bottom), y0, y1)
private fun h(left: Color, right: Color, x0: Float, x1: Float) = Brush.horizontalGradient(listOf(left, right), x0, x1)
private val goldV get() = Brush.verticalGradient(listOf(GOLD_L, GOLD, GOLD_D))
private fun gold(y0: Float, y1: Float) = Brush.verticalGradient(listOf(GOLD_L, GOLD, GOLD_D), y0, y1)

private fun poly(vararg xy: Float) = Path().apply {
    moveTo(xy[0], xy[1])
    var i = 2
    while (i < xy.size) { lineTo(xy[i], xy[i + 1]); i += 2 }
    close()
}

private fun rr(l: Float, t: Float, r: Float, b: Float, rad: Float) =
    Path().apply { addRoundRect(RoundRect(l, t, r, b, CornerRadius(rad))) }

private fun oval(cx: Float, cy: Float, rx: Float, ry: Float = rx) =
    Path().apply { addOval(Rect(cx - rx, cy - ry, cx + rx, cy + ry)) }

/** Fills [p] then draws the dark ink outline that gives the painted-icon look. */
private fun DrawScope.ink(p: Path, fill: Brush, w: Float = 2.4f) {
    drawPath(p, fill)
    if (w > 0f) drawPath(p, OUT, style = Stroke(w, join = StrokeJoin.Round, cap = StrokeCap.Round))
}

private fun DrawScope.ink(p: Path, fill: Color, w: Float = 2.4f) = ink(p, androidx.compose.ui.graphics.SolidColor(fill), w)

private fun DrawScope.line(x0: Float, y0: Float, x1: Float, y1: Float, c: Color, w: Float) =
    drawLine(c, Offset(x0, y0), Offset(x1, y1), w, StrokeCap.Round)

private fun DrawScope.shine(x0: Float, y0: Float, x1: Float, y1: Float, w: Float = 2f, a: Float = 0.7f) =
    line(x0, y0, x1, y1, Color.White.copy(alpha = a), w)

private fun DrawScope.sparkle(cx: Float, cy: Float, r: Float, c: Color = Color.White, a: Float = 1f) {
    if (a <= 0f) return
    val p = Path().apply {
        moveTo(cx, cy - r)
        quadraticTo(cx, cy, cx + r, cy)
        quadraticTo(cx, cy, cx, cy + r)
        quadraticTo(cx, cy, cx - r, cy)
        quadraticTo(cx, cy, cx, cy - r)
        close()
    }
    drawPath(p, c.copy(alpha = a))
}

private fun twinkle(t: Float, phase: Float) = (0.5f + 0.5f * sin(t * 3.1f + phase)).coerceIn(0f, 1f)

private fun flame(cx: Float, top: Float, w: Float, h: Float) = Path().apply {
    moveTo(cx, top)
    cubicTo(cx + w * 0.18f, top + h * 0.3f, cx + w * 0.55f, top + h * 0.5f, cx + w * 0.42f, top + h * 0.82f)
    quadraticTo(cx + w * 0.3f, top + h * 1.02f, cx, top + h)
    quadraticTo(cx - w * 0.3f, top + h * 1.02f, cx - w * 0.42f, top + h * 0.82f)
    cubicTo(cx - w * 0.55f, top + h * 0.5f, cx - w * 0.18f, top + h * 0.3f, cx, top)
    close()
}

private fun DrawScope.fire(cx: Float, top: Float, w: Float, h: Float, t: Float) {
    val f = 1f + 0.07f * sin(t * 11f) + 0.04f * sin(t * 17f)
    val hh = h * f
    val tt = top + h - hh
    ink(flame(cx, tt, w, hh), v(Color(0xFFFFD24A), Color(0xFFE0401A), tt, tt + hh), 2f)
    drawPath(flame(cx + 0.5f, tt + hh * 0.3f, w * 0.6f, hh * 0.68f), v(Color(0xFFFFF6B0), Color(0xFFFFA62A), tt + hh * 0.3f, tt + hh))
    drawPath(flame(cx + 0.5f, tt + hh * 0.58f, w * 0.3f, hh * 0.4f), Color(0xFFFFFFE6))
}

/** A sword pointing up, centred on (cx, cy), turned by [deg]. */
private fun DrawScope.sword(cx: Float, cy: Float, len: Float, deg: Float, blade: Color = STEEL_L, hilt: Color = GOLD) {
    rotate(deg, Offset(cx, cy)) {
        val top = cy - len / 2f
        val bot = cy + len / 2f
        val guardY = bot - len * 0.25f
        val bw = len * 0.055f
        ink(poly(cx - bw, guardY, cx - bw, top + bw * 2.4f, cx, top, cx + bw, top + bw * 2.4f, cx + bw, guardY), h(blade, STEEL_D, cx - bw, cx + bw), 2f)
        line(cx, top + bw * 2.6f, cx, guardY - 1f, Color.White.copy(alpha = 0.6f), 0.9f)
        ink(rr(cx - len * 0.16f, guardY, cx + len * 0.16f, guardY + len * 0.055f, 1.5f), v(GOLD_L, hilt, guardY, guardY + 4f), 1.8f)
        ink(rr(cx - bw * 0.8f, guardY + len * 0.055f, cx + bw * 0.8f, bot - len * 0.05f, 1f), v(Color(0xFF6B3A20), Color(0xFF3A1E10), guardY, bot), 1.6f)
        ink(oval(cx, bot - len * 0.03f, len * 0.045f), v(GOLD_L, hilt, bot - 4f, bot), 1.6f)
    }
}

// ---- the emblems ----

private fun DrawScope.daily(t: Float) {
    fire(50f, 3f, 32f, 31f, t)
    // posts
    ink(rr(28f, 26f, 33f, 82f, 1.5f), h(WOOD_L, WOOD_D, 28f, 33f), 2f)
    ink(rr(67f, 26f, 72f, 82f, 1.5f), h(WOOD_L, WOOD_D, 67f, 72f), 2f)
    // glass
    val glass = Path().apply {
        moveTo(35f, 30f); lineTo(65f, 30f)
        cubicTo(65f, 45f, 54f, 48f, 52f, 54f)
        cubicTo(54f, 60f, 65f, 63f, 65f, 78f)
        lineTo(35f, 78f)
        cubicTo(35f, 63f, 46f, 60f, 48f, 54f)
        cubicTo(46f, 48f, 35f, 45f, 35f, 30f)
        close()
    }
    drawPath(glass, Color(0x55BFEFFF))
    val flow = (t * 0.25f) % 1f
    val topSand = Path().apply {
        val y = 39f + 6f * flow
        moveTo(38f + 3f * flow, y); lineTo(62f - 3f * flow, y)
        cubicTo(60f, 46f, 53f, 49f, 50f, 53f)
        cubicTo(47f, 49f, 40f, 46f, 38f + 3f * flow, y)
        close()
    }
    drawPath(topSand, gold(38f, 54f))
    line(50f, 53f, 50f, 74f, GOLD, 1.6f)
    val pile = 66f - 6f * flow
    drawPath(Path().apply { moveTo(37f, 77.5f); quadraticTo(50f, pile, 63f, 77.5f); close() }, gold(pile, 78f))
    drawPath(glass, OUT, style = Stroke(2.2f, join = StrokeJoin.Round))
    shine(39f, 33f, 40f, 42f, 1.8f, 0.8f)
    shine(39f, 66f, 38.5f, 74f, 1.5f, 0.5f)
    // caps
    ink(rr(23f, 22f, 77f, 31f, 3f), gold(22f, 31f))
    ink(rr(23f, 77f, 77f, 86f, 3f), gold(77f, 86f))
    shine(27f, 24.5f, 73f, 24.5f, 1.4f, 0.6f)
    // trophy
    translate(62f, 58f) {
        scale(0.62f, 0.62f, pivot = Offset.Zero) {
            drawPath(Path().apply { addArc(Rect(-2f, 6f, 16f, 24f), 90f, 180f) }, OUT, style = Stroke(6f))
            drawPath(Path().apply { addArc(Rect(-2f, 6f, 16f, 24f), 90f, 180f) }, GOLD, style = Stroke(3f))
            drawPath(Path().apply { addArc(Rect(36f, 6f, 54f, 24f), -90f, 180f) }, OUT, style = Stroke(6f))
            drawPath(Path().apply { addArc(Rect(36f, 6f, 54f, 24f), -90f, 180f) }, GOLD, style = Stroke(3f))
            val cup = Path().apply {
                moveTo(6f, 4f); lineTo(46f, 4f)
                cubicTo(46f, 26f, 36f, 34f, 26f, 34f)
                cubicTo(16f, 34f, 6f, 26f, 6f, 4f); close()
            }
            ink(cup, gold(4f, 34f), 3f)
            ink(rr(22f, 33f, 30f, 44f, 1f), gold(33f, 44f), 2.6f)
            ink(rr(12f, 43f, 40f, 52f, 2f), v(WOOD_L, WOOD_D, 43f, 52f), 2.6f)
            sparkle(26f, 17f, 6f, Color.White, 0.9f)
            shine(11f, 9f, 13f, 20f, 2.4f, 0.7f)
        }
    }
}

private fun DrawScope.training() {
    // target
    val rings = listOf(25f to Color(0xFFD8402F), 19f to Color(0xFFF4E6C8), 13f to Color(0xFFD8402F), 7f to Color(0xFFF4E6C8), 3f to Color(0xFFD8402F))
    ink(oval(67f, 44f, 27f), v(WOOD_L, WOOD_D, 17f, 71f), 2.4f)
    for ((r, c) in rings) ink(oval(67f, 44f, r), v(c, c.copy(red = c.red * 0.78f, green = c.green * 0.78f, blue = c.blue * 0.78f), 44f - r, 44f + r), 1.6f)
    ink(poly(58f, 70f, 54f, 94f, 58f, 94f, 62f, 72f), h(WOOD_L, WOOD_D, 54f, 62f), 2f)
    ink(poly(76f, 70f, 80f, 94f, 76f, 94f, 72f, 72f), h(WOOD_L, WOOD_D, 72f, 80f), 2f)
    // arrow in the bull's-eye
    line(67f, 44f, 92f, 20f, OUT, 4.4f)
    line(67f, 44f, 92f, 20f, Color(0xFF9B6B3A), 2.2f)
    ink(poly(88f, 18f, 97f, 13f, 94f, 22f), Color(0xFFE84A4A), 1.6f)
    ink(poly(90f, 24f, 99f, 21f, 94f, 26f), Color(0xFFE84A4A), 1.6f)
    // dummy
    ink(rr(30f, 40f, 37f, 92f, 2f), h(WOOD_L, WOOD_D, 30f, 37f))
    ink(rr(16f, 88f, 52f, 95f, 2f), v(WOOD_L, WOOD_D, 88f, 95f))
    ink(rr(9f, 50f, 58f, 57f, 2.5f), v(WOOD_L, WOOD_D, 50f, 57f))
    for (x in listOf(9f, 58f)) for (k in -1..1) line(x, 53.5f, x + (if (x < 30) -5f else 5f), 53.5f + k * 3f, Color(0xFFE8C766), 1.3f)
    val sack = v(Color(0xFFE6C385), Color(0xFFA67C42), 44f, 78f)
    ink(rr(21f, 46f, 46f, 78f, 8f), sack)
    line(22f, 56f, 45f, 56f, Color(0xFF6E4A22), 2f)
    line(22f, 68f, 45f, 68f, Color(0xFF6E4A22), 2f)
    ink(oval(33.5f, 33f, 11f), v(Color(0xFFE6C385), Color(0xFFA67C42), 22f, 44f))
    line(28f, 30f, 31f, 33f, OUT, 1.6f); line(31f, 30f, 28f, 33f, OUT, 1.6f)
    line(36f, 30f, 39f, 33f, OUT, 1.6f); line(39f, 30f, 36f, 33f, OUT, 1.6f)
    line(29f, 38f, 38f, 38f, OUT, 1.4f)
    for (k in 0..3) line(28f + k * 3.5f, 22.5f, 26f + k * 4f, 18f, Color(0xFFE8C766), 1.3f)
}

private fun DrawScope.journey(t: Float) {
    // light rising from the pages
    drawPath(poly(30f, 52f, 70f, 52f, 86f, 4f, 14f, 4f), Brush.verticalGradient(listOf(Color.Transparent, GOLD_L.copy(alpha = 0.5f)), 4f, 52f))
    val spin = t * 40f
    rotate(spin, Offset(50f, 22f)) {
        drawCircle(GOLD_L.copy(alpha = 0.9f), 12f, Offset(50f, 22f), style = Stroke(1.6f))
        drawCircle(GOLD_L.copy(alpha = 0.7f), 8f, Offset(50f, 22f), style = Stroke(1f))
        for (k in 0 until 6) {
            val a = k * PI.toFloat() / 3f
            sparkle(50f + cos(a) * 12f, 22f + sin(a) * 12f, 2.4f, GOLD_L)
        }
    }
    sparkle(50f, 22f, 6f, Color.White, 0.7f + 0.3f * twinkle(t, 0f))
    sparkle(22f, 30f, 3.5f, GOLD_L, twinkle(t, 1f))
    sparkle(80f, 26f, 3f, GOLD_L, twinkle(t, 2.4f))
    // cover
    ink(poly(6f, 62f, 50f, 73f, 94f, 62f, 94f, 72f, 50f, 84f, 6f, 72f), v(Color(0xFF8E2A2A), Color(0xFF4A1010), 62f, 84f))
    line(8f, 68f, 50f, 79f, GOLD, 1.4f); line(50f, 79f, 92f, 68f, GOLD, 1.4f)
    // pages
    val left = Path().apply {
        moveTo(50f, 72f); cubicTo(38f, 64f, 22f, 61f, 9f, 64f)
        lineTo(12f, 34f); cubicTo(25f, 31f, 40f, 34f, 50f, 42f); close()
    }
    val right = Path().apply {
        moveTo(50f, 72f); cubicTo(62f, 64f, 78f, 61f, 91f, 64f)
        lineTo(88f, 34f); cubicTo(75f, 31f, 60f, 34f, 50f, 42f); close()
    }
    ink(left, h(Color(0xFFE9D7AE), Color(0xFFFFF6DE), 10f, 50f))
    ink(right, h(Color(0xFFFFF6DE), Color(0xFFE9D7AE), 50f, 90f))
    for (k in 0..3) {
        val y = 42f + k * 6f
        line(17f, y - 1f, 43f, y + 3f, Color(0x667A5530), 1.2f)
        line(57f, y + 3f, 83f, y - 1f, Color(0x667A5530), 1.2f)
    }
    line(50f, 42f, 50f, 72f, Color(0xFF7A5530), 1.6f)
    ink(poly(52f, 72f, 57f, 72f, 57f, 92f, 54.5f, 88f, 52f, 92f), Color(0xFFD8302F), 1.6f)
}

private fun DrawScope.survival() {
    sword(50f, 48f, 88f, -42f)
    sword(50f, 48f, 88f, 42f)
    val shield = Path().apply {
        moveTo(27f, 24f); lineTo(73f, 24f); lineTo(73f, 50f)
        cubicTo(73f, 68f, 61f, 79f, 50f, 88f)
        cubicTo(39f, 79f, 27f, 68f, 27f, 50f); close()
    }
    drawPath(shield, OUT, style = Stroke(9f, join = StrokeJoin.Round))
    drawPath(shield, Brush.linearGradient(listOf(Color(0xFFE6EBF2), Color(0xFF6C7686)), Offset(27f, 24f), Offset(73f, 88f)), style = Stroke(5f, join = StrokeJoin.Round))
    drawPath(shield, v(Color(0xFFE0442E), Color(0xFF6E0E0E), 24f, 88f))
    drawPath(shield, OUT, style = Stroke(1.4f, join = StrokeJoin.Round))
    shine(31f, 29f, 31f, 50f, 2f, 0.35f)
    // skull
    ink(oval(50f, 47f, 13f, 12f), v(BONE_L, BONE_D, 35f, 59f), 2.2f)
    ink(rr(43f, 54f, 57f, 66f, 3.5f), v(BONE_L, BONE_D, 54f, 66f), 2.2f)
    drawPath(oval(50f, 47f, 12f, 11f), v(BONE_L, BONE_D, 36f, 58f))
    ink(oval(45f, 49f, 3.6f, 4f), OUT, 0f)
    ink(oval(55f, 49f, 3.6f, 4f), OUT, 0f)
    drawCircle(Color(0xFFFF5040), 1.2f, Offset(45f, 49f))
    drawCircle(Color(0xFFFF5040), 1.2f, Offset(55f, 49f))
    ink(poly(50f, 53f, 48f, 57f, 52f, 57f), OUT, 0f)
    for (x in listOf(46.5f, 50f, 53.5f)) line(x, 60f, x, 65f, OUT, 1.2f)
}

private fun DrawScope.ai(t: Float) {
    // crystals
    ink(poly(32f, 66f, 39f, 78f, 33f, 95f, 26f, 80f), Brush.linearGradient(listOf(Color(0xFFB8F6FF), Color(0xFF2A6FD0)), Offset(26f, 66f), Offset(39f, 95f)))
    ink(poly(68f, 66f, 74f, 80f, 67f, 95f, 61f, 78f), Brush.linearGradient(listOf(Color(0xFFB8F6FF), Color(0xFF2A6FD0)), Offset(61f, 66f), Offset(74f, 95f)))
    val big = poly(50f, 52f, 61f, 72f, 50f, 97f, 39f, 72f)
    ink(big, Brush.linearGradient(listOf(Color(0xFFE0FCFF), Color(0xFF3FB6F0), Color(0xFF1E4FB0)), Offset(39f, 52f), Offset(61f, 97f)))
    drawPath(poly(50f, 52f, 50f, 97f, 39f, 72f), Color.White.copy(alpha = 0.28f))
    line(39f, 72f, 61f, 72f, Color.White.copy(alpha = 0.5f), 1f)
    // energy between brain and crystal
    for (k in 0..2) {
        val p = ((t * 0.6f + k / 3f) % 1f)
        sparkle(44f + k * 6f, 54f - p * 12f, 2.4f, Color(0xFFBFF8FF), 1f - p)
    }
    // brain
    val bob = sin(t * 2f) * 1.5f
    translate(0f, bob) {
        val lobes = listOf(Offset(36f, 32f) to 12f, Offset(45f, 21f) to 11.5f, Offset(56f, 21f) to 11.5f, Offset(64f, 32f) to 12f, Offset(42f, 39f) to 10f, Offset(58f, 39f) to 10f)
        for ((c, r) in lobes) drawCircle(OUT, r + 2.4f, c)
        val pink = v(Color(0xFFFFC2D6), Color(0xFFD86A92), 9f, 50f)
        for ((c, r) in lobes) drawCircle(pink, r, c)
        line(50f, 12f, 50f, 47f, Color(0xFFA03E66), 1.8f)
        val folds = listOf(
            floatArrayOf(30f, 30f, 36f, 26f, 42f, 30f), floatArrayOf(34f, 40f, 40f, 36f, 46f, 40f),
            floatArrayOf(40f, 18f, 45f, 14f, 47f, 22f), floatArrayOf(58f, 30f, 64f, 26f, 70f, 30f),
            floatArrayOf(54f, 40f, 60f, 36f, 66f, 40f), floatArrayOf(53f, 22f, 55f, 14f, 60f, 18f),
        )
        for (f in folds) drawPath(Path().apply { moveTo(f[0], f[1]); quadraticTo(f[2], f[3], f[4], f[5]) }, Color(0xFFA03E66), style = Stroke(1.5f, cap = StrokeCap.Round))
        shine(33f, 25f, 38f, 21f, 2f, 0.6f)
    }
}

private fun DrawScope.phone(cx: Float, cy: Float, deg: Float, screen: Color, t: Float) {
    rotate(deg, Offset(cx, cy)) {
        ink(rr(cx - 13f, cy - 22f, cx + 13f, cy + 22f, 5f), v(Color(0xFF3A3F55), Color(0xFF14151F), cy - 22f, cy + 22f), 2.4f)
        drawPath(rr(cx - 10f, cy - 17f, cx + 10f, cy + 16f, 2f), v(screen.copy(alpha = 0.95f), screen.copy(red = screen.red * 0.35f, green = screen.green * 0.35f, blue = screen.blue * 0.5f), cy - 17f, cy + 16f))
        val glow = 0.6f + 0.4f * sin(t * 4f + cx)
        drawPath(poly(cx + 2f, cy - 12f, cx - 5f, cy + 1f, cx, cy + 1f, cx - 3f, cy + 11f, cx + 5f, cy - 2f, cx, cy - 2f), Color.White.copy(alpha = glow))
        drawCircle(Color(0xFF8890A8), 1.2f, Offset(cx, cy + 19f))
        shine(cx - 8f, cy - 15f, cx - 8f, cy - 6f, 1.4f, 0.5f)
    }
}

private fun DrawScope.duel(t: Float) {
    sword(50f, 44f, 70f, -40f)
    sword(50f, 44f, 70f, 40f)
    phone(30f, 62f, -14f, Color(0xFF4AB8FF), t)
    phone(70f, 62f, 14f, Color(0xFFFF6AD0), t)
    val p = 0.8f + 0.2f * sin(t * 6f)
    sparkle(50f, 26f, 9f * p, Color(0xFFFFF3B0))
    sparkle(50f, 26f, 4.5f * p, Color.White)
}

private fun DrawScope.flag(x: Float, color: Color, t: Float, right: Boolean) {
    ink(rr(x - 1.6f, 12f, x + 1.6f, 92f, 1f), h(WOOD_L, WOOD_D, x - 2f, x + 2f), 1.8f)
    ink(oval(x, 11f, 3f), gold(8f, 14f), 1.6f)
    val d = if (right) 1f else -1f
    val w = sin(t * 4f + x) * 2.5f
    val f = Path().apply {
        moveTo(x, 15f)
        quadraticTo(x + d * 10f, 13f + w, x + d * 22f, 16f)
        lineTo(x + d * 16f, 24f)
        lineTo(x + d * 22f, 32f)
        quadraticTo(x + d * 10f, 29f + w, x, 32f)
        close()
    }
    ink(f, v(color, color.copy(red = color.red * 0.5f, green = color.green * 0.5f, blue = color.blue * 0.5f), 13f, 33f), 1.8f)
}

private fun DrawScope.wizard(cx: Float, base: Float, k: Float, robe: Color) {
    val robeP = poly(cx - 12f * k, base, cx - 6f * k, base - 30f * k, cx + 6f * k, base - 30f * k, cx + 12f * k, base)
    ink(robeP, v(robe, robe.copy(red = robe.red * 0.45f, green = robe.green * 0.45f, blue = robe.blue * 0.45f), base - 30f * k, base))
    line(cx, base - 26f * k, cx, base - 1f, GOLD.copy(alpha = 0.8f), 1.2f * k)
    ink(oval(cx, base - 33f * k, 5.6f * k), SKIN, 1.8f)
    ink(poly(cx - 4.5f * k, base - 31f * k, cx + 4.5f * k, base - 31f * k, cx, base - 20f * k), BONE_L, 1.6f)
    ink(oval(cx, base - 37.5f * k, 11f * k, 2.6f * k), v(robe, robe.copy(alpha = 1f, red = robe.red * 0.5f, green = robe.green * 0.5f, blue = robe.blue * 0.5f), base - 40f * k, base - 35f * k), 1.8f)
    ink(poly(cx - 7.5f * k, base - 38f * k, cx + 7.5f * k, base - 38f * k, cx + 4f * k, base - 52f * k, cx + 9f * k, base - 60f * k), v(robe, robe.copy(red = robe.red * 0.5f, green = robe.green * 0.5f, blue = robe.blue * 0.5f), base - 60f * k, base - 38f * k), 1.8f)
    sparkle(cx, base - 45f * k, 2.2f * k, GOLD_L)
}

private fun DrawScope.group(t: Float) {
    flag(14f, Color(0xFF4A8CFF), t, right = true)
    flag(86f, Color(0xFFFF4A4A), t, right = false)
    wizard(50f, 78f, 0.9f, Color(0xFFB070FF))
    wizard(34f, 94f, 1f, Color(0xFF3F7FE8))
    wizard(66f, 94f, 1f, Color(0xFF3FBF63))
}

private fun DrawScope.spellbook(t: Float) {
    ink(rr(78f, 14f, 86f, 86f, 2f), h(Color(0xFFFFF6DE), Color(0xFFD6C49A), 78f, 86f))
    for (k in 0..8) line(79f, 20f + k * 7.5f, 85f, 20f + k * 7.5f, Color(0x667A5530), 0.8f)
    ink(rr(18f, 10f, 80f, 90f, 5f), Brush.linearGradient(listOf(Color(0xFF9A5AE6), Color(0xFF4A1A88), Color(0xFF2A0C54)), Offset(18f, 10f), Offset(80f, 90f)))
    ink(rr(18f, 10f, 28f, 90f, 4f), h(Color(0xFF3A1070), Color(0xFF5A2A98), 18f, 28f), 1.8f)
    for (y in listOf(22f, 78f)) ink(rr(17f, y - 2.5f, 29f, y + 2.5f, 1f), gold(y - 2.5f, y + 2.5f), 1.4f)
    // gold corners
    ink(poly(80f, 10f, 80f, 24f, 66f, 10f), gold(10f, 24f), 1.6f)
    ink(poly(80f, 90f, 80f, 76f, 66f, 90f), gold(76f, 90f), 1.6f)
    ink(poly(28f, 10f, 42f, 10f, 28f, 24f), gold(10f, 24f), 1.6f)
    ink(poly(28f, 90f, 42f, 90f, 28f, 76f), gold(76f, 90f), 1.6f)
    // rune circle and gem
    val cx = 54f
    val cy = 50f
    drawCircle(GOLD, 18f, Offset(cx, cy), style = Stroke(2f))
    drawCircle(GOLD.copy(alpha = 0.7f), 14f, Offset(cx, cy), style = Stroke(1f))
    for (k in 0 until 8) {
        val a = k * PI.toFloat() / 4f + t * 0.3f
        drawCircle(GOLD_L, 1.4f, Offset(cx + cos(a) * 16f, cy + sin(a) * 16f))
    }
    val p = 0.7f + 0.3f * sin(t * 3f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF8AF0).copy(alpha = 0.7f * p), Color.Transparent), Offset(cx, cy), 16f), 16f, Offset(cx, cy))
    val gem = poly(cx, cy - 10f, cx + 8f, cy, cx, cy + 10f, cx - 8f, cy)
    ink(gem, Brush.linearGradient(listOf(Color(0xFFFFD0FA), Color(0xFFD040C8), Color(0xFF701070)), Offset(cx - 8f, cy - 10f), Offset(cx + 8f, cy + 10f)), 2f)
    drawPath(poly(cx, cy - 10f, cx, cy + 10f, cx - 8f, cy), Color.White.copy(alpha = 0.3f))
    // clasp
    ink(rr(74f, 44f, 90f, 56f, 2f), gold(44f, 56f), 1.8f)
    shine(31f, 14f, 31f, 86f, 1.4f, 0.25f)
}

private fun DrawScope.coinAt(cx: Float, cy: Float, r: Float, flat: Float = 1f) {
    val ry = r * flat
    ink(oval(cx, cy + r * 0.22f, r, ry), GOLD_D, 1.6f)
    ink(oval(cx, cy, r, ry), Brush.linearGradient(listOf(GOLD_L, GOLD, GOLD_D), Offset(cx - r, cy - ry), Offset(cx + r, cy + ry)), 1.6f)
    drawPath(oval(cx, cy, r * 0.7f, ry * 0.7f), GOLD_D.copy(alpha = 0.6f), style = Stroke(1f))
}

private fun DrawScope.shop(t: Float) {
    // chest lid (open, tilted back) and glow
    ink(poly(10f, 56f, 6f, 38f, 52f, 30f, 60f, 54f), v(Color(0xFFA0602E), Color(0xFF5A2E12), 30f, 56f))
    line(10f, 48f, 55f, 41f, GOLD, 3f)
    val p = 0.75f + 0.25f * sin(t * 3f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF0A0).copy(alpha = 0.9f * p), Color.Transparent), Offset(35f, 54f), 26f), 26f, Offset(35f, 54f))
    for ((x, y) in listOf(20f to 55f, 28f to 52f, 37f to 54f, 46f to 52f, 54f to 55f, 32f to 49f, 42f to 48f)) coinAt(x, y, 5f, 0.45f)
    // chest body
    ink(rr(10f, 55f, 61f, 90f, 3f), v(Color(0xFFB06A34), Color(0xFF5A2E12), 55f, 90f))
    for (x in listOf(20f, 51f)) ink(rr(x - 2.5f, 55f, x + 2.5f, 90f, 1f), gold(55f, 90f), 1.6f)
    line(11f, 63f, 60f, 63f, Color(0xFF3A1C08), 1.4f)
    ink(rr(31f, 60f, 40f, 72f, 2f), gold(60f, 72f), 1.8f)
    drawCircle(OUT, 1.6f, Offset(35.5f, 65f))
    sparkle(26f, 40f, 4f, Color.White, twinkle(t, 0f))
    sparkle(48f, 36f, 3f, Color.White, twinkle(t, 2f))
    // money bag
    val bag = Path().apply {
        moveTo(72f, 46f)
        cubicTo(60f, 56f, 58f, 92f, 78f, 93f)
        lineTo(86f, 93f)
        cubicTo(102f, 92f, 100f, 56f, 88f, 46f)
        close()
    }
    ink(bag, v(Color(0xFFE2C083), Color(0xFF8C6230), 46f, 93f))
    ink(poly(71f, 34f, 76f, 40f, 84f, 40f, 89f, 34f, 86f, 46f, 74f, 46f), v(Color(0xFFE2C083), Color(0xFFA67C42), 34f, 46f))
    ink(rr(71f, 42f, 89f, 47f, 2.5f), Color(0xFF7A3A1A), 1.8f)
    coinAt(80f, 70f, 9f)
    sparkle(80f, 70f, 4.5f, GOLD_L)
    shine(68f, 56f, 66f, 72f, 2f, 0.35f)
}

private fun DrawScope.wardrobe() {
    // hanger
    drawPath(Path().apply { moveTo(50f, 18f); cubicTo(50f, 12f, 44f, 10f, 44f, 6f); cubicTo(44f, 2f, 52f, 2f, 53f, 6f) }, OUT, style = Stroke(4f, cap = StrokeCap.Round))
    drawPath(Path().apply { moveTo(50f, 18f); cubicTo(50f, 12f, 44f, 10f, 44f, 6f); cubicTo(44f, 2f, 52f, 2f, 53f, 6f) }, GOLD, style = Stroke(2f, cap = StrokeCap.Round))
    line(20f, 28f, 50f, 17f, OUT, 4.4f); line(80f, 28f, 50f, 17f, OUT, 4.4f)
    line(20f, 28f, 50f, 17f, WOOD_L, 2.4f); line(80f, 28f, 50f, 17f, WOOD_L, 2.4f)
    // robe
    val robe = poly(36f, 24f, 64f, 24f, 88f, 46f, 79f, 56f, 68f, 46f, 76f, 94f, 24f, 94f, 32f, 46f, 21f, 56f, 12f, 46f)
    ink(robe, Brush.linearGradient(listOf(Color(0xFF8A3FD0), Color(0xFF3A1270)), Offset(30f, 24f), Offset(70f, 94f)))
    // trim
    drawPath(Path().apply { moveTo(40f, 24f); lineTo(50f, 44f); lineTo(60f, 24f) }, OUT, style = Stroke(5f, join = StrokeJoin.Round))
    drawPath(Path().apply { moveTo(40f, 24f); lineTo(50f, 44f); lineTo(60f, 24f) }, GOLD, style = Stroke(3f, join = StrokeJoin.Round))
    line(50f, 44f, 50f, 93f, GOLD_D, 1.4f)
    ink(rr(25f, 88f, 75f, 94f, 1.5f), gold(88f, 94f), 1.6f)
    line(12f, 46f, 21f, 56f, GOLD, 2.2f); line(88f, 46f, 79f, 56f, GOLD, 2.2f)
    ink(rr(32f, 54f, 68f, 60f, 1.5f), gold(54f, 60f), 1.6f)
    ink(rr(46f, 53f, 54f, 61f, 1.5f), Color(0xFF40E0D0), 1.4f)
    for ((x, y) in listOf(38f to 70f, 62f to 76f, 42f to 82f, 58f to 66f, 30f to 80f, 69f to 86f)) sparkle(x, y, 2.6f, GOLD_L, 0.9f)
    shine(30f, 60f, 27f, 88f, 2f, 0.25f)
}

private fun DrawScope.settings(t: Float) {
    rotate(t * 12f, Offset(50f, 50f)) {
        val g = Path()
        val teeth = 9
        for (i in 0 until teeth) {
            val a0 = i * 2f * PI.toFloat() / teeth
            val step = 2f * PI.toFloat() / teeth
            val pts = listOf(a0 - step * 0.25f to 30f, a0 - step * 0.15f to 41f, a0 + step * 0.15f to 41f, a0 + step * 0.25f to 30f)
            for ((j, pr) in pts.withIndex()) {
                val (a, r) = pr
                val x = 50f + cos(a) * r
                val y = 50f + sin(a) * r
                if (i == 0 && j == 0) g.moveTo(x, y) else g.lineTo(x, y)
            }
            val aEnd = a0 + step * 0.75f
            g.lineTo(50f + cos(aEnd) * 30f, 50f + sin(aEnd) * 30f)
        }
        g.close()
        ink(g, Brush.linearGradient(listOf(STEEL_L, Color(0xFFB0BACB), Color(0xFF4E586A)), Offset(10f, 10f), Offset(90f, 90f)), 2.6f)
        drawCircle(Color(0xFF4E586A), 22f, Offset(50f, 50f), style = Stroke(1.4f))
        ink(oval(50f, 50f, 12f), v(Color(0xFF2A2F3E), Color(0xFF12141C), 38f, 62f), 2.4f)
    }
    drawCircle(Brush.radialGradient(listOf(Color(0xFF7FE8FF), Color(0xFF2A6FD0)), Offset(50f, 50f), 6f), 5.5f, Offset(50f, 50f))
    shine(26f, 36f, 32f, 28f, 2.2f, 0.5f)
}

private fun DrawScope.guide() {
    val parchment = v(Color(0xFFFFF4D6), Color(0xFFD9BE88), 16f, 84f)
    ink(rr(24f, 16f, 76f, 84f, 2f), parchment)
    for (k in 0..5) line(32f, 30f + k * 8f, if (k == 5) 54f else 68f, 30f + k * 8f, Color(0x887A5530), 1.6f)
    for (y in listOf(14f, 86f)) {
        ink(rr(16f, y - 6f, 84f, y + 6f, 6f), v(Color(0xFFE9D29E), Color(0xFFA88648), y - 6f, y + 6f))
        ink(oval(16f, y, 4f, 6f), gold(y - 6f, y + 6f), 1.8f)
        ink(oval(84f, y, 4f, 6f), gold(y - 6f, y + 6f), 1.8f)
    }
    // quill
    val q = Path().apply {
        moveTo(56f, 76f)
        cubicTo(62f, 60f, 76f, 40f, 94f, 30f)
        cubicTo(86f, 46f, 74f, 64f, 58f, 78f)
        close()
    }
    ink(q, Brush.linearGradient(listOf(Color.White, Color(0xFF9FD8FF)), Offset(94f, 30f), Offset(56f, 76f)), 2f)
    line(57f, 77f, 90f, 34f, Color(0xFF5A86B0), 1f)
    line(56f, 77f, 52f, 84f, OUT, 2.4f)
}

private fun DrawScope.rank(t: Float) {
    // wings of light behind
    for (d in listOf(-1f, 1f)) {
        for (k in 0..3) {
            val p = poly(50f + d * 18f, 60f - k * 4f, 50f + d * (34f + k * 4f), 44f - k * 9f, 50f + d * (30f + k * 3f), 58f - k * 6f)
            ink(p, v(GOLD_L, GOLD_D, 20f, 64f), 1.6f)
        }
    }
    // skull
    ink(oval(50f, 56f, 20f, 19f), v(BONE_L, BONE_D, 37f, 75f))
    ink(rr(39f, 66f, 61f, 86f, 6f), v(BONE_L, BONE_D, 66f, 86f))
    drawPath(oval(50f, 56f, 18.8f, 17.8f), v(BONE_L, BONE_D, 38f, 74f))
    val eye = 0.6f + 0.4f * sin(t * 3f)
    for (x in listOf(42f, 58f)) {
        ink(oval(x, 60f, 5.6f, 6f), OUT, 0f)
        drawCircle(Color(0xFFFF7A2A).copy(alpha = eye), 2.2f, Offset(x, 60.5f))
    }
    ink(poly(50f, 66f, 47f, 72f, 53f, 72f), OUT, 0f)
    for (x in listOf(44f, 48f, 52f, 56f)) line(x, 77f, x, 84f, OUT, 1.4f)
    // crown
    val crown = poly(28f, 44f, 27f, 18f, 39f, 30f, 50f, 8f, 61f, 30f, 73f, 18f, 72f, 44f)
    ink(crown, gold(8f, 44f), 2.6f)
    ink(rr(26f, 38f, 74f, 46f, 2f), gold(38f, 46f), 2.2f)
    for ((x, y, c) in listOf(Triple(50f, 42f, Color(0xFFE02A4A)), Triple(37f, 42f, Color(0xFF2AB0E0)), Triple(63f, 42f, Color(0xFF2AB0E0)))) ink(oval(x, y, 2.6f), c, 1.2f)
    ink(oval(50f, 8f, 3f), Color(0xFFE02A4A), 1.4f)
    ink(oval(27f, 18f, 2.4f), GOLD_L, 1.2f)
    ink(oval(73f, 18f, 2.4f), GOLD_L, 1.2f)
    sparkle(58f, 22f, 4f, Color.White, twinkle(t, 0.5f))
}

/** The gold-coin emblem; with [spin] it turns on its axis (header animation). */
fun DrawScope.coin(t: Float, spin: Boolean) {
    val sx = if (spin) abs(cos(t * 1.6f)).coerceAtLeast(0.12f) else 1f
    scale(sx, 1f, pivot = Offset(50f, 50f)) {
        ink(oval(50f, 53f, 40f), GOLD_D, 2.6f)
        ink(oval(50f, 50f, 40f), Brush.linearGradient(listOf(GOLD_L, GOLD, GOLD_D), Offset(14f, 14f), Offset(86f, 86f)), 2.6f)
        drawCircle(GOLD_D, 31f, Offset(50f, 50f), style = Stroke(2.4f))
        drawCircle(GOLD_L.copy(alpha = 0.6f), 33f, Offset(50f, 50f), style = Stroke(1f))
        val star = Path()
        for (i in 0 until 10) {
            val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
            val r = if (i % 2 == 0) 22f else 9.5f
            val x = 50f + cos(a) * r
            val y = 51f + sin(a) * r
            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        translate(1.2f, 1.6f) { drawPath(star, GOLD_D) }
        drawPath(star, Brush.linearGradient(listOf(Color(0xFFFFF8D0), GOLD), Offset(30f, 30f), Offset(70f, 72f)))
        drawPath(Path().apply { addArc(Rect(18f, 18f, 82f, 82f), 200f, 60f) }, Color.White.copy(alpha = 0.6f), style = Stroke(3f, cap = StrokeCap.Round))
    }
    sparkle(76f, 22f, 6f, Color.White, twinkle(t, 0f))
}

private fun DrawScope.play(t: Float) {
    sword(50f, 52f, 86f, 38f, hilt = GOLD)
    // staff
    rotate(-38f, Offset(50f, 52f)) {
        ink(rr(47.5f, 22f, 52.5f, 96f, 2f), h(WOOD_L, WOOD_D, 47.5f, 52.5f))
        for (y in listOf(30f, 60f, 82f)) ink(rr(46.5f, y, 53.5f, y + 3f, 1f), gold(y, y + 3f), 1.2f)
        drawPath(Path().apply { moveTo(46f, 26f); cubicTo(38f, 20f, 40f, 8f, 50f, 6f); cubicTo(60f, 8f, 62f, 20f, 54f, 26f) }, OUT, style = Stroke(4.4f, cap = StrokeCap.Round))
        drawPath(Path().apply { moveTo(46f, 26f); cubicTo(38f, 20f, 40f, 8f, 50f, 6f); cubicTo(60f, 8f, 62f, 20f, 54f, 26f) }, GOLD, style = Stroke(2.4f, cap = StrokeCap.Round))
        val p = 0.75f + 0.25f * sin(t * 4f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB070).copy(alpha = 0.8f * p), Color.Transparent), Offset(50f, 16f), 18f), 18f, Offset(50f, 16f))
        ink(poly(50f, 8f, 56f, 16f, 50f, 25f, 44f, 16f), Brush.linearGradient(listOf(Color(0xFFFFF0C0), Color(0xFFFF6A2A), Color(0xFFA0200A)), Offset(44f, 8f), Offset(56f, 25f)), 2f)
    }
    sparkle(26f, 22f, 7f * (0.8f + 0.2f * sin(t * 5f)), Color(0xFFFFF0C0))
}

private fun DrawScope.hat(cx: Float, base: Float, color: Color, lean: Float) {
    val dark = color.copy(red = color.red * 0.45f, green = color.green * 0.45f, blue = color.blue * 0.45f)
    ink(oval(cx, base, 20f, 5f), v(color, dark, base - 5f, base + 5f))
    val cone = Path().apply {
        moveTo(cx - 13f, base - 1f); lineTo(cx + 13f, base - 1f)
        cubicTo(cx + 9f, base - 18f, cx + 4f + lean * 0.3f, base - 30f, cx + lean, base - 44f)
        cubicTo(cx - 2f, base - 30f, cx - 9f, base - 18f, cx - 13f, base - 1f)
        close()
    }
    ink(cone, h(color, dark, cx - 13f, cx + 13f))
    ink(rr(cx - 13f, base - 8f, cx + 13f, base - 3f, 1.5f), gold(base - 8f, base - 3f), 1.6f)
    sparkle(cx + lean * 0.3f, base - 20f, 3f, GOLD_L)
}

private fun DrawScope.multiplayer(t: Float) {
    hat(28f, 80f, Color(0xFF3F7FE8), lean = -14f)
    hat(72f, 80f, Color(0xFFE84A6A), lean = 14f)
    val p = 0.7f + 0.3f * sin(t * 8f)
    val bolt = poly(54f, 22f, 42f, 50f, 50f, 50f, 44f, 74f, 60f, 42f, 51f, 42f, 58f, 22f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF0A0).copy(alpha = 0.7f * p), Color.Transparent), Offset(50f, 48f), 24f), 24f, Offset(50f, 48f))
    ink(bolt, v(Color(0xFFFFFBD0), Color(0xFFFFB020), 22f, 74f), 2.2f)
}

private fun DrawScope.orb(t: Float) {
    // stand
    ink(poly(30f, 92f, 70f, 92f, 64f, 80f, 36f, 80f), gold(80f, 92f))
    ink(rr(24f, 90f, 76f, 96f, 2f), v(WOOD_L, WOOD_D, 90f, 96f), 2f)
    for (d in listOf(-1f, 1f)) {
        val claw = Path().apply { moveTo(50f + d * 12f, 82f); quadraticTo(50f + d * 26f, 76f, 50f + d * 24f, 62f) }
        drawPath(claw, OUT, style = Stroke(5f, cap = StrokeCap.Round))
        drawPath(claw, GOLD, style = Stroke(2.6f, cap = StrokeCap.Round))
    }
    // ball
    val c = Offset(50f, 46f)
    drawCircle(OUT, 33.5f, c)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFD8C8FF), Color(0xFF6A3FD8), Color(0xFF1E0E58)), Offset(42f, 36f), 40f), 31.5f, c)
    // swirling runes inside
    for (k in 0 until 3) {
        val a = t * (0.9f + k * 0.35f) + k * 2.1f
        val r = 10f + k * 6f
        val arc = Path().apply { addArc(Rect(c.x - r, c.y - r * 0.55f, c.x + r, c.y + r * 0.55f), a * 57.3f, 140f) }
        drawPath(arc, listOf(Color(0xFF7FF3FF), Color(0xFFFF8AF0), GOLD_L)[k].copy(alpha = 0.85f), style = Stroke(2f, cap = StrokeCap.Round))
        sparkle(c.x + cos(a) * r, c.y + sin(a) * r * 0.55f, 2.6f, Color.White)
    }
    sparkle(c.x, c.y, 6f * (0.8f + 0.2f * sin(t * 4f)), Color.White, 0.9f)
    drawPath(Path().apply { addArc(Rect(24f, 20f, 76f, 72f), 200f, 55f) }, Color.White.copy(alpha = 0.7f), style = Stroke(3.2f, cap = StrokeCap.Round))
    drawCircle(Color.White.copy(alpha = 0.8f), 2.4f, Offset(36f, 30f))
}

private fun DrawScope.palette(t: Float) {
    val board = Path().apply {
        moveTo(50f, 14f)
        cubicTo(78f, 14f, 94f, 32f, 92f, 52f)
        cubicTo(90f, 70f, 74f, 72f, 70f, 66f)
        cubicTo(66f, 60f, 56f, 62f, 58f, 72f)
        cubicTo(60f, 84f, 50f, 88f, 40f, 86f)
        cubicTo(20f, 82f, 8f, 66f, 8f, 50f)
        cubicTo(8f, 28f, 26f, 14f, 50f, 14f)
        close()
    }
    ink(board, Brush.linearGradient(listOf(Color(0xFFE8C08A), Color(0xFF9A6630)), Offset(10f, 14f), Offset(90f, 86f)))
    ink(oval(72f, 50f, 5f), Color(0xFF3A2010), 1.6f)
    val blobs = listOf(Offset(30f, 30f) to Color(0xFFFF4A4A), Offset(50f, 26f) to Color(0xFFFFC83A), Offset(70f, 32f) to Color(0xFF4AE06A),
        Offset(22f, 50f) to Color(0xFF4AA8FF), Offset(28f, 69f) to Color(0xFFB070FF), Offset(44f, 76f) to Color(0xFFFF7AC8))
    for ((i, b) in blobs.withIndex()) {
        val (o, col) = b
        val pulse = 1f + 0.08f * sin(t * 3f + i)
        ink(oval(o.x, o.y, 6.5f * pulse, 5.5f * pulse), v(col.copy(red = (col.red + 0.25f).coerceAtMost(1f), green = (col.green + 0.25f).coerceAtMost(1f), blue = (col.blue + 0.25f).coerceAtMost(1f)), col, o.y - 6f, o.y + 6f), 1.8f)
        drawCircle(Color.White.copy(alpha = 0.6f), 1.6f, Offset(o.x - 2f, o.y - 2f))
    }
    // a wand painting a rainbow streak
    val streak = Path().apply { moveTo(46f, 52f); quadraticTo(60f, 40f, 82f, 22f) }
    for ((i, col) in listOf(Color(0xFFFF4A4A), Color(0xFFFFC83A), Color(0xFF4AE06A), Color(0xFF4AA8FF)).withIndex()) {
        translate(i * 1.6f, i * 1.6f) { drawPath(streak, col.copy(alpha = 0.8f), style = Stroke(1.8f, cap = StrokeCap.Round)) }
    }
    line(40f, 58f, 62f, 40f, OUT, 5f)
    line(40f, 58f, 62f, 40f, Color(0xFF2A1A3A), 3f)
    sparkle(84f, 20f, 6f * (0.8f + 0.2f * sin(t * 5f)), Color.White)
}

private fun DrawScope.trophy(t: Float) {
    for (d in listOf(-1f, 1f)) {
        val handle = Path().apply { moveTo(50f + d * 22f, 22f); cubicTo(50f + d * 40f, 20f, 50f + d * 40f, 46f, 50f + d * 18f, 50f) }
        drawPath(handle, OUT, style = Stroke(8f, cap = StrokeCap.Round))
        drawPath(handle, GOLD, style = Stroke(4.4f, cap = StrokeCap.Round))
    }
    val cup = Path().apply {
        moveTo(24f, 14f); lineTo(76f, 14f)
        cubicTo(76f, 44f, 64f, 58f, 50f, 58f)
        cubicTo(36f, 58f, 24f, 44f, 24f, 14f); close()
    }
    ink(cup, Brush.linearGradient(listOf(GOLD_L, GOLD, GOLD_D), Offset(24f, 14f), Offset(76f, 58f)), 2.8f)
    ink(oval(50f, 14f, 26f, 4.5f), v(GOLD_D, GOLD, 10f, 18f), 2.2f)
    ink(rr(45f, 57f, 55f, 72f, 1.5f), gold(57f, 72f), 2.2f)
    ink(rr(34f, 70f, 66f, 78f, 2f), gold(70f, 78f), 2.2f)
    ink(rr(28f, 77f, 72f, 90f, 2.5f), v(Color(0xFF7A3A1A), Color(0xFF3A1A08), 77f, 90f), 2.4f)
    ink(rr(40f, 80f, 60f, 87f, 1f), gold(80f, 87f), 1.4f)
    // a star on the cup
    val star = Path()
    for (i in 0 until 10) {
        val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
        val r = if (i % 2 == 0) 11f else 4.6f
        val x = 50f + cos(a) * r
        val y = 33f + sin(a) * r
        if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
    }
    star.close()
    ink(star, v(Color(0xFFFFF8D0), GOLD, 22f, 44f), 1.6f)
    shine(31f, 20f, 34f, 40f, 2.6f, 0.6f)
    sparkle(70f, 22f, 6f, Color.White, twinkle(t, 0f))
    sparkle(30f, 60f, 4f, Color.White, twinkle(t, 2f))
}

/** A gold coin turning on its axis (the header, results and prices). */
@Composable
fun SpinningCoin(modifier: Modifier, spin: Boolean = true) {
    val t by rememberInfiniteTransition(label = "coin").animateFloat(
        0f, 600f, infiniteRepeatable(tween(600_000, easing = LinearEasing)), label = "t",
    )
    Canvas(modifier) {
        val s = size.minDimension / 100f
        translate((size.width - 100f * s) / 2f, (size.height - 100f * s) / 2f) {
            scale(s, s, pivot = Offset.Zero) { coin(t, spin) }
        }
    }
}
