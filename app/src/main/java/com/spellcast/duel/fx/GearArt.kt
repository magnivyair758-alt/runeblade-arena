package com.spellcast.duel.fx

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.spellcast.duel.game.Gear
import com.spellcast.duel.game.GearSet
import com.spellcast.duel.game.Hat
import com.spellcast.duel.game.Rarity
import com.spellcast.duel.game.RobeStyle
import com.spellcast.duel.game.SpellColors
import com.spellcast.duel.game.Staff
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The wizard's gear, drawn on [WizardArt]'s figure. Coordinates follow the figure: the head is at
 * (cx, cy - 26s), the robe runs from cy - 18s to about cy + 80s, the staff stands at cx + 52..56s.
 */
object GearArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val add = FxAssets.additive()
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val rect = RectF()

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) = WizardArt.glowSprite(c, x, y, r, color, a)
    private fun lighten(c: Int, t: Float) = WizardArt.lighten(c, t)
    private fun darken(c: Int, t: Float) = WizardArt.darken(c, t)
    private fun alpha(c: Int, a: Float) = ParticleSystem.withAlpha(c, a)

    private const val GOLD = 0xFFFFC94A.toInt()
    private const val BONE = 0xFFEDE3CC.toInt()
    private const val WOOD = 0xFF4A2E1C.toInt()
    private const val ICE = 0xFFBFF2FF.toInt()
    private const val FIRE = 0xFFFF8A2A.toInt()

    // ------------------------------------------------------------------
    // Behind the body: capes.
    // ------------------------------------------------------------------

    fun back(c: Canvas, robe: RobeStyle, cx: Float, cy: Float, s: Float, color: Int, glowC: Int, time: Float) {
        val cape = when (robe) {
            RobeStyle.CAPE -> darken(color, 0.35f)
            RobeStyle.ROYAL -> 0xFF8A1A2A.toInt()
            RobeStyle.MOON -> 0xFF1A2A5A.toInt()
            RobeStyle.PHOENIX -> 0xFFB8401A.toInt()
            RobeStyle.ARCHMAGE -> 0xFF3A1470.toInt()
            RobeStyle.SUN -> 0xFFE8A020.toInt()
            RobeStyle.AURORA -> 0xFF0E3A4A.toInt()
            RobeStyle.TRAVELER -> darken(color, 0.45f)
            else -> return
        }
        val wave = sin(time * 1.7f) * 5f * s
        path.rewind()
        path.moveTo(cx - 22f * s, cy - 16f * s)
        path.quadTo(cx - 60f * s + wave, cy + 30f * s, cx - 58f * s + wave, cy + 82f * s)
        path.quadTo(cx, cy + 92f * s, cx + 58f * s - wave, cy + 82f * s)
        path.quadTo(cx + 60f * s - wave, cy + 30f * s, cx + 22f * s, cy - 16f * s)
        path.close()
        paint.shader = LinearGradient(cx, cy - 16f * s, cx, cy + 90f * s, lighten(cape, 0.1f), darken(cape, 0.5f), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        stroke.strokeWidth = 2.5f * s
        stroke.color = when (robe) {
            RobeStyle.ROYAL, RobeStyle.ARCHMAGE, RobeStyle.PHOENIX, RobeStyle.SUN -> GOLD
            RobeStyle.MOON -> 0xFFD8E0F0.toInt()
            RobeStyle.AURORA -> alpha(0xFF7AFFD8.toInt(), 0.8f)
            RobeStyle.TRAVELER -> darken(color, 0.6f)
            else -> alpha(glowC, 0.8f)
        }
        c.drawPath(path, stroke)
        if (robe == RobeStyle.AURORA) {
            // Northern lights rippling down the cape.
            for (i in 0 until 3) {
                val hue = 150f + i * 55f + 25f * sin(time * 0.9f + i)
                addStroke.strokeWidth = (5f - i) * s
                addStroke.color = alpha(SpellColors.hsv(hue, 0.65f, 1f), 0.35f + 0.2f * sin(time * 2f + i * 1.7f))
                path.rewind()
                val x0 = cx + (-30f + i * 30f) * s
                path.moveTo(x0, cy)
                path.quadTo(x0 + wave * 2f + 10f * s * sin(time + i), cy + 40f * s, x0 - wave, cy + 80f * s)
                c.drawPath(path, addStroke)
            }
        } else if (robe == RobeStyle.SUN) {
            glow(c, cx, cy + 50f * s, 50f * s, 0xFFFFD050.toInt(), 0.25f + 0.1f * sin(time * 2f))
        }
    }

    // ------------------------------------------------------------------
    // The robe.
    // ------------------------------------------------------------------

    fun robe(c: Canvas, robe: RobeStyle, cx: Float, cy: Float, s: Float, color: Int, glowC: Int, time: Float) {
        val bottom = if (robe == RobeStyle.SHORT) 52f else 74f
        if (robe == RobeStyle.SHORT) {
            // Legs and boots under a short tunic.
            paint.color = darken(color, 0.7f)
            c.drawRect(cx - 18f * s, cy + 40f * s, cx - 6f * s, cy + 74f * s, paint)
            c.drawRect(cx + 6f * s, cy + 40f * s, cx + 18f * s, cy + 74f * s, paint)
            paint.color = 0xFF2A1A10.toInt()
            rect.set(cx - 24f * s, cy + 70f * s, cx - 4f * s, cy + 82f * s); c.drawRoundRect(rect, 4f * s, 4f * s, paint)
            rect.set(cx + 4f * s, cy + 70f * s, cx + 24f * s, cy + 82f * s); c.drawRoundRect(rect, 4f * s, 4f * s, paint)
        }
        // The body.
        path.rewind()
        path.moveTo(cx - 20f * s, cy - 18f * s)
        path.lineTo(cx + 20f * s, cy - 18f * s)
        val hw = if (robe == RobeStyle.SHORT) 36f else 46f
        // The hem sways gently, as if in a breeze.
        val sway = sin(time * 1.6f) * 5f * s
        path.quadTo(cx + 36f * s + sway * 0.3f, cy + 30f * s, cx + hw * s + sway * 0.5f, cy + bottom * s)
        when (robe) {
            RobeStyle.SHADOW -> {
                // A torn, ragged hem.
                val n = 7
                for (i in 1..n) {
                    val x = cx + hw * s - i * (2f * hw * s / n)
                    val dip = if (i % 2 == 1) (12f + 4f * sin(time * 3f + i)) * s else 0f
                    path.lineTo(x + hw * s / n, cy + (bottom + 6f) * s + dip)
                    path.lineTo(x, cy + bottom * s)
                }
            }
            RobeStyle.TIDE -> {
                val n = 6
                for (i in 0 until n) {
                    val x0 = cx + hw * s - i * (2f * hw * s / n)
                    val x1 = x0 - 2f * hw * s / n
                    path.quadTo((x0 + x1) / 2f, cy + (bottom + 14f) * s + sin(time * 2.5f + i) * 3f * s, x1, cy + (bottom + 4f) * s)
                }
            }
            else -> path.quadTo(cx + sway, cy + (bottom + 10f) * s, cx - hw * s + sway * 0.5f, cy + bottom * s)
        }
        path.quadTo(cx - 36f * s + sway * 0.3f, cy + 30f * s, cx - 20f * s, cy - 18f * s)
        path.close()
        if (robe == RobeStyle.COSMIC || robe == RobeStyle.ENDLESS_NIGHT) {
            paint.shader = LinearGradient(cx, cy - 20f * s, cx, cy + 80f * s, 0xFF2A1A5A.toInt(), 0xFF07041A.toInt(), Shader.TileMode.CLAMP)
        } else if (robe == RobeStyle.CHAOS_HEART) {
            paint.shader = LinearGradient(cx, cy - 20f * s, cx, cy + 80f * s, 0xFF7A0A22.toInt(), 0xFF1A0208.toInt(), Shader.TileMode.CLAMP)
        } else if (robe == RobeStyle.SERPENT_SCALES) {
            paint.shader = LinearGradient(cx, cy - 20f * s, cx, cy + 80f * s, 0xFF1A6A5A.toInt(), 0xFF042420.toInt(), Shader.TileMode.CLAMP)
        } else if (fixedCloth(robe) != null) {
            val (top, bottomC) = fixedCloth(robe)!!
            paint.shader = LinearGradient(cx, cy - 20f * s, cx, cy + 80f * s, top, bottomC, Shader.TileMode.CLAMP)
        } else {
            paint.shader = LinearGradient(cx, cy - 20f * s, cx, cy + 80f * s, lighten(color, 0.25f), darken(color, 0.55f), Shader.TileMode.CLAMP)
        }
        c.drawPath(path, paint)
        paint.shader = null
        fabric(c, robe, cx, cy, s, glowC, time, bottom, hw, sway)

        // Belt.
        val belt = when (robe) {
            RobeStyle.ROYAL, RobeStyle.PHOENIX, RobeStyle.ARCHMAGE, RobeStyle.SUN -> GOLD
            RobeStyle.AURORA -> 0xFF8CF0FF.toInt()
            RobeStyle.TRAVELER -> 0xFFB89A6A.toInt()
            RobeStyle.MOON -> 0xFFD8E0F0.toInt()
            RobeStyle.DESERT -> 0xFFC89A50.toInt()
            RobeStyle.ARMORED -> 0xFF6A6470.toInt()
            else -> darken(color, 0.6f)
        }
        paint.color = belt
        c.drawRect(cx - 27f * s, cy + 16f * s, cx + 27f * s, cy + 23f * s, paint)
        add.color = alpha(glowC, 0.9f)
        c.drawCircle(cx, cy + 19.5f * s, 3.2f * s, add)

        when (robe) {
            RobeStyle.CLASSIC, RobeStyle.SHORT, RobeStyle.CAPE -> {}
            RobeStyle.ARMORED -> {
                // Pauldrons and a chest plate.
                paint.shader = LinearGradient(cx, cy - 20f * s, cx, cy + 10f * s, 0xFFC8C4D0.toInt(), 0xFF5A5664.toInt(), Shader.TileMode.CLAMP)
                rect.set(cx - 34f * s, cy - 22f * s, cx - 10f * s, cy - 4f * s); c.drawOval(rect, paint)
                rect.set(cx + 10f * s, cy - 22f * s, cx + 34f * s, cy - 4f * s); c.drawOval(rect, paint)
                path.rewind()
                path.moveTo(cx - 14f * s, cy - 10f * s); path.lineTo(cx + 14f * s, cy - 10f * s)
                path.lineTo(cx + 12f * s, cy + 14f * s); path.lineTo(cx, cy + 16f * s); path.lineTo(cx - 12f * s, cy + 14f * s); path.close()
                c.drawPath(path, paint)
                paint.shader = null
                add.color = alpha(glowC, 0.7f)
                c.drawCircle(cx, cy + 2f * s, 3f * s, add)
            }
            RobeStyle.STARS -> {
                val pts = floatArrayOf(-16f, 6f, 10f, 0f, -24f, 40f, 4f, 34f, 24f, 50f, -8f, 60f, 16f, 66f, -30f, 64f, 30f, 30f)
                for (i in 0 until pts.size / 2) {
                    val tw = 0.5f + 0.5f * sin(time * 3f + i * 1.7f)
                    star(c, cx + pts[i * 2] * s, cy + pts[i * 2 + 1] * s, (2.2f + tw) * s, 0xFFFFF4C0.toInt(), 0.6f + 0.4f * tw)
                }
            }
            RobeStyle.RUNES -> {
                addStroke.strokeWidth = 1.8f * s
                addStroke.color = alpha(glowC, 0.55f + 0.3f * sin(time * 2.4f))
                for (i in -2..2) {
                    val x = cx + i * 15f * s
                    val y = cy + 58f * s + abs(i) * 2f * s
                    c.drawLine(x - 4f * s, y - 5f * s, x + 4f * s, y + 5f * s, addStroke)
                    c.drawLine(x + 4f * s, y - 5f * s, x - 2f * s, y, addStroke)
                }
                c.drawLine(cx, cy - 14f * s, cx, cy + 14f * s, addStroke)
            }
            RobeStyle.FUR -> {
                paint.color = 0xFFF2EEE6.toInt()
                for (i in -3..3) c.drawCircle(cx + i * 6f * s, cy - 16f * s + abs(i) * 0.6f * s, 5f * s, paint)
                for (i in -6..6) c.drawCircle(cx + i * 7.2f * s, cy + 78f * s - abs(i) * 0.35f * s, 5.5f * s, paint)
                paint.color = 0xFFD8D0C4.toInt()
                for (i in -5..5 step 2) c.drawCircle(cx + i * 7.2f * s, cy + 80f * s, 2.5f * s, paint)
            }
            RobeStyle.DESERT -> {
                // A sash across the chest and banded hem.
                paint.color = 0xFFC89A50.toInt()
                path.rewind()
                path.moveTo(cx - 20f * s, cy - 16f * s); path.lineTo(cx - 12f * s, cy - 18f * s)
                path.lineTo(cx + 26f * s, cy + 16f * s); path.lineTo(cx + 18f * s, cy + 18f * s); path.close()
                c.drawPath(path, paint)
                stroke.strokeWidth = 3f * s
                stroke.color = 0xFFE8C88A.toInt()
                c.drawLine(cx - 40f * s, cy + 64f * s, cx + 40f * s, cy + 64f * s, stroke)
                stroke.color = 0xFF8A5A2A.toInt()
                c.drawLine(cx - 42f * s, cy + 70f * s, cx + 42f * s, cy + 70f * s, stroke)
            }
            RobeStyle.FLAME -> {
                for (i in -4..4) {
                    val x = cx + i * 10f * s
                    val h = (12f + 7f * sin(time * 8f + i * 1.9f)) * s
                    path.rewind()
                    path.moveTo(x - 6f * s, cy + 80f * s)
                    path.quadTo(x - 4f * s, cy + 80f * s - h * 0.6f, x + sin(time * 5f + i) * 2f * s, cy + 80f * s - h)
                    path.quadTo(x + 4f * s, cy + 80f * s - h * 0.6f, x + 6f * s, cy + 80f * s)
                    path.close()
                    add.color = alpha(if (i % 2 == 0) FIRE else 0xFFFFD050.toInt(), 0.85f)
                    c.drawPath(path, add)
                }
                glow(c, cx, cy + 76f * s, 46f * s, FIRE, 0.35f)
            }
            RobeStyle.ROYAL -> {
                // Ermine collar.
                paint.color = 0xFFF6F2EA.toInt()
                rect.set(cx - 30f * s, cy - 22f * s, cx + 30f * s, cy - 6f * s)
                c.drawRoundRect(rect, 8f * s, 8f * s, paint)
                paint.color = 0xFF14101A.toInt()
                for (i in -2..2) c.drawCircle(cx + i * 11f * s, cy - 14f * s, 1.6f * s, paint)
                stroke.strokeWidth = 2f * s
                stroke.color = GOLD
                c.drawLine(cx, cy - 6f * s, cx, cy + 16f * s, stroke)
            }
            RobeStyle.SHADOW -> {
                for (i in 0 until 4) {
                    val tt = (time * 0.4f + i * 0.25f) % 1f
                    glow(c, cx + (i - 1.5f) * 22f * s, cy + 84f * s - tt * 30f * s, 18f * s, 0xFF1A1428.toInt(), 0.6f * (1f - tt))
                }
                addStroke.strokeWidth = 1.5f * s
                addStroke.color = alpha(glowC, 0.35f)
                c.drawLine(cx - 10f * s, cy + 30f * s, cx - 16f * s, cy + 60f * s, addStroke)
                c.drawLine(cx + 12f * s, cy + 26f * s, cx + 20f * s, cy + 58f * s, addStroke)
            }
            RobeStyle.TIDE -> {
                addStroke.strokeWidth = 2.5f * s
                addStroke.color = alpha(0xFFBFF6FF.toInt(), 0.75f)
                path.rewind()
                path.moveTo(cx - 44f * s, cy + 70f * s)
                for (i in 0 until 6) {
                    val x0 = cx - 44f * s + i * 14.7f * s
                    path.quadTo(x0 + 7f * s, cy + 63f * s + sin(time * 3f + i) * 3f * s, x0 + 14.7f * s, cy + 70f * s)
                }
                c.drawPath(path, addStroke)
                for (i in 0 until 3) {
                    val tt = (time * 0.5f + i * 0.33f) % 1f
                    glow(c, cx + (i - 1) * 16f * s, cy + 50f * s - tt * 50f * s, 4f * s, 0xFFBFF6FF.toInt(), 0.7f * (1f - tt))
                }
            }
            RobeStyle.ENDLESS_NIGHT -> {
                // Deep night with slowly opening eyes and a silver crescent clasp.
                for (i in 0 until 5) {
                    val ex = cx + ((i * 23) % 50 - 25f) * s
                    val ey = cy + (30f + (i * 17) % 44) * s
                    val open = (0.5f + 0.5f * sin(time * 1.3f + i * 1.9f)).coerceAtLeast(0.1f)
                    rect.set(ex - 5f * s, ey - 2.2f * s * open, ex + 5f * s, ey + 2.2f * s * open)
                    add.color = alpha(0xFFC08CFF.toInt(), 0.85f)
                    c.drawOval(rect, add)
                    paint.color = 0xFF0A0614.toInt()
                    c.drawCircle(ex, ey, 1.2f * s * open, paint)
                }
                glow(c, cx, cy - 8f * s, 9f * s, 0xFFE8E8FF.toInt(), 0.8f)
                paint.color = darken(color, 0.6f)
                c.drawCircle(cx + 3f * s, cy - 9f * s, 4f * s, paint)
            }
            RobeStyle.CHAOS_HEART -> {
                // A crimson heart beating on the chest, with veins of light.
                val beat = 1f + 0.18f * maxOf(0f, sin(time * 6f)) * maxOf(0f, sin(time * 3f))
                val hx = cx
                val hy = cy + 2f * s
                val r = 7f * s * beat
                path.rewind()
                path.moveTo(hx, hy + r * 1.1f)
                path.cubicTo(hx - r * 1.8f, hy - r * 0.2f, hx - r * 0.8f, hy - r * 1.4f, hx, hy - r * 0.5f)
                path.cubicTo(hx + r * 0.8f, hy - r * 1.4f, hx + r * 1.8f, hy - r * 0.2f, hx, hy + r * 1.1f)
                path.close()
                paint.color = 0xFFE0103A.toInt()
                c.drawPath(path, paint)
                glow(c, hx, hy, 22f * s * beat, 0xFFFF2A5A.toInt(), 0.6f)
                addStroke.strokeWidth = 1.4f * s
                addStroke.color = alpha(0xFFFF4A6A.toInt(), 0.55f)
                for (i in -2..2) {
                    if (i == 0) continue
                    c.drawLine(hx + i * 3f * s, hy + 8f * s, hx + i * 9f * s, cy + 66f * s, addStroke)
                }
            }
            RobeStyle.SERPENT_SCALES -> {
                // Overlapping scales that shimmer down the robe.
                for (row in 0 until 6) {
                    val y = cy + (4f + row * 12f) * s
                    val n = 3 + row / 2
                    for (k in 0 until n) {
                        val x = cx + (k - (n - 1) / 2f) * 12f * s + (if (row % 2 == 1) 3f * s else 0f)
                        rect.set(x - 6f * s, y - 5f * s, x + 6f * s, y + 6f * s)
                        val sh = 0.35f + 0.35f * sin(time * 2.5f - row * 0.8f + k)
                        stroke.strokeWidth = 1.4f * s
                        stroke.color = alpha(0xFF6AF0C8.toInt(), sh + 0.2f)
                        c.drawArc(rect, 0f, 180f, false, stroke)
                    }
                }
            }
            RobeStyle.TRAVELER -> {
                // Patched cloth, a rope belt and a satchel strap.
                paint.color = darken(color, 0.25f)
                rect.set(cx - 30f * s, cy + 44f * s, cx - 16f * s, cy + 56f * s); c.drawRect(rect, paint)
                rect.set(cx + 12f * s, cy + 30f * s, cx + 24f * s, cy + 40f * s); c.drawRect(rect, paint)
                stroke.strokeWidth = 1f * s
                stroke.color = lighten(color, 0.3f)
                for (r in listOf(RectF(cx - 30f * s, cy + 44f * s, cx - 16f * s, cy + 56f * s), RectF(cx + 12f * s, cy + 30f * s, cx + 24f * s, cy + 40f * s))) {
                    var x = r.left
                    while (x < r.right) { c.drawLine(x, r.top, x + 2f * s, r.top, stroke); c.drawLine(x, r.bottom, x + 2f * s, r.bottom, stroke); x += 4f * s }
                }
                stroke.strokeWidth = 4f * s
                stroke.color = 0xFF6A4A2A.toInt()
                c.drawLine(cx - 18f * s, cy - 16f * s, cx + 30f * s, cy + 34f * s, stroke)
                paint.color = 0xFF5A3A20.toInt()
                rect.set(cx + 22f * s, cy + 30f * s, cx + 40f * s, cy + 46f * s); c.drawRoundRect(rect, 3f * s, 3f * s, paint)
                paint.color = 0xFFC8A878.toInt()
                c.drawCircle(cx + 31f * s, cy + 36f * s, 1.8f * s, paint)
            }
            RobeStyle.SCHOLAR -> {
                // An open front over a lighter inner panel, a book at the belt.
                paint.color = lighten(color, 0.45f)
                path.rewind()
                path.moveTo(cx - 6f * s, cy - 14f * s); path.lineTo(cx + 6f * s, cy - 14f * s)
                path.lineTo(cx + 14f * s, cy + 82f * s); path.lineTo(cx - 14f * s, cy + 82f * s); path.close()
                c.drawPath(path, paint)
                stroke.strokeWidth = 2f * s
                stroke.color = darken(color, 0.5f)
                c.drawLine(cx - 6f * s, cy - 14f * s, cx - 14f * s, cy + 82f * s, stroke)
                c.drawLine(cx + 6f * s, cy - 14f * s, cx + 14f * s, cy + 82f * s, stroke)
                for (i in 0 until 4) {
                    paint.color = darken(color, 0.4f)
                    c.drawCircle(cx, cy + (30f + i * 12f) * s, 1.8f * s, paint)
                }
                paint.color = 0xFF7A2A1A.toInt()
                rect.set(cx - 30f * s, cy + 18f * s, cx - 16f * s, cy + 36f * s); c.drawRoundRect(rect, 2f * s, 2f * s, paint)
                paint.color = 0xFFF0E6D0.toInt()
                c.drawRect(cx - 29f * s, cy + 20f * s, cx - 27f * s, cy + 34f * s, paint)
                paint.color = GOLD
                c.drawCircle(cx - 23f * s, cy + 27f * s, 1.8f * s, paint)
            }
            RobeStyle.FOREST -> {
                // Climbing vines with leaves and a few flowers.
                stroke.strokeWidth = 1.8f * s
                stroke.color = 0xFF8ADA5A.toInt()
                for (side in listOf(-1f, 1f)) {
                    path.rewind()
                    path.moveTo(cx + side * 34f * s, cy + 78f * s)
                    path.cubicTo(cx + side * 20f * s, cy + 58f * s, cx + side * 30f * s, cy + 34f * s, cx + side * 14f * s, cy + 12f * s)
                    c.drawPath(path, stroke)
                    for (k in 0 until 4) {
                        val t = k / 4f
                        leaf(c, cx + side * (32f - t * 16f) * s, cy + (70f - t * 56f) * s, 4.5f * s, side * 60f + sin(time * 2f + k) * 10f, if (k % 2 == 0) 0xFF5CCB4A.toInt() else 0xFF9AE06A.toInt())
                    }
                }
                paint.color = 0xFFFF9AD0.toInt()
                c.drawCircle(cx - 26f * s, cy + 48f * s, 2.4f * s, paint)
                paint.color = 0xFFFFF0A0.toInt()
                c.drawCircle(cx + 22f * s, cy + 40f * s, 2.2f * s, paint)
            }
            RobeStyle.MOON -> {
                // Silver crescents and stars stitched on night-blue cloth.
                for (i in 0 until 3) {
                    val mx = cx + (i - 1) * 20f * s
                    val my = cy + (40f + (i % 2) * 18f) * s
                    paint.color = 0xFFD8E0F0.toInt()
                    c.drawCircle(mx, my, 5f * s, paint)
                    paint.color = 0xFF14204A.toInt()
                    c.drawCircle(mx + 2.5f * s, my - 1f * s, 4.4f * s, paint)
                }
                for (i in 0 until 7) {
                    val px = cx + (((i * 29) % 56) - 28f) * s
                    val py = cy + (((i * 41) % 70) + 2f) * s
                    star(c, px, py, 1.8f * s, 0xFFFFFFFF.toInt(), 0.5f + 0.5f * sin(time * 2.4f + i * 1.9f))
                }
                glow(c, cx, cy - 6f * s, 10f * s, 0xFFCFE0FF.toInt(), 0.6f)
            }
            RobeStyle.DRAGON_SCALE -> {
                // Red-gold scales and spiked shoulder guards.
                for (row in 0 until 6) {
                    val y = cy + (4f + row * 12f) * s
                    val n = 3 + row / 2
                    for (k in 0 until n) {
                        val x = cx + (k - (n - 1) / 2f) * 12f * s + (if (row % 2 == 1) 3f * s else 0f)
                        rect.set(x - 6f * s, y - 5f * s, x + 6f * s, y + 6f * s)
                        val sh = 0.35f + 0.35f * sin(time * 2f - row * 0.7f + k)
                        stroke.strokeWidth = 1.5f * s
                        stroke.color = alpha(0xFFFFB040.toInt(), sh + 0.25f)
                        c.drawArc(rect, 0f, 180f, false, stroke)
                    }
                }
                for (side in listOf(-1f, 1f)) {
                    paint.shader = LinearGradient(cx, cy - 24f * s, cx, cy - 4f * s, 0xFF8A2A1A.toInt(), 0xFF2A0A06.toInt(), Shader.TileMode.CLAMP)
                    rect.set(cx + side * 10f * s - 12f * s, cy - 22f * s, cx + side * 10f * s + 12f * s, cy - 4f * s)
                    if (side > 0) rect.offset(12f * s, 0f) else rect.offset(-12f * s, 0f)
                    c.drawOval(rect, paint)
                    paint.shader = null
                    for (k in 0 until 3) {
                        val sx = rect.left + (k + 0.5f) * rect.width() / 3f
                        path.rewind()
                        path.moveTo(sx - 3f * s, rect.top + 3f * s); path.lineTo(sx + side * 2f * s, rect.top - 7f * s); path.lineTo(sx + 3f * s, rect.top + 3f * s); path.close()
                        paint.color = 0xFFE8D8B0.toInt()
                        c.drawPath(path, paint)
                    }
                }
            }
            RobeStyle.STORM -> {
                // Lightning stitched in light that flickers, and a cloudy hem.
                val flick = if (((time * 7f).toInt() % 5) == 0) 1f else 0.45f
                addStroke.strokeWidth = 2f * s
                addStroke.color = alpha(0xFFD8F0FF.toInt(), flick)
                for (side in listOf(-1f, 1f)) {
                    path.rewind()
                    path.moveTo(cx + side * 8f * s, cy + 2f * s)
                    path.lineTo(cx + side * 18f * s, cy + 22f * s); path.lineTo(cx + side * 10f * s, cy + 26f * s)
                    path.lineTo(cx + side * 24f * s, cy + 52f * s); path.lineTo(cx + side * 14f * s, cy + 56f * s)
                    path.lineTo(cx + side * 30f * s, cy + 74f * s)
                    c.drawPath(path, addStroke)
                }
                for (i in -3..3) glow(c, cx + i * 12f * s, cy + 80f * s + sin(time * 2f + i) * 2f * s, 12f * s, 0xFF8090A8.toInt(), 0.5f)
            }
            RobeStyle.PHOENIX -> {
                // Layers of feathers at the hem, their tips burning.
                for (row in 0 until 2) {
                    val y = cy + (60f + row * 10f) * s
                    for (i in -4..4) {
                        val x = cx + (i * 10f + row * 5f) * s
                        val h = (14f + 3f * sin(time * 5f + i + row)) * s
                        path.rewind()
                        path.moveTo(x - 5f * s, y - h * 0.3f)
                        path.quadTo(x, y - h * 0.5f, x + 5f * s, y - h * 0.3f)
                        path.lineTo(x, y + h * 0.6f)
                        path.close()
                        paint.color = if ((i + row) % 2 == 0) 0xFFE85A1A.toInt() else 0xFFFFA030.toInt()
                        c.drawPath(path, paint)
                        add.color = alpha(0xFFFFE070.toInt(), 0.5f + 0.4f * sin(time * 7f + i))
                        c.drawCircle(x, y + h * 0.45f, 1.8f * s, add)
                    }
                }
                glow(c, cx, cy + 70f * s, 44f * s, 0xFFFF8A20.toInt(), 0.35f)
                paint.color = GOLD
                c.drawCircle(cx, cy - 8f * s, 4f * s, paint)
                glow(c, cx, cy - 8f * s, 10f * s, 0xFFFFB040.toInt(), 0.7f)
            }
            RobeStyle.ARCHMAGE -> {
                // A high collar, gold bands and glowing runes that wander along the hem.
                paint.color = 0xFF2A0E50.toInt()
                path.rewind()
                path.moveTo(cx - 24f * s, cy - 16f * s); path.lineTo(cx - 30f * s, cy - 34f * s)
                path.lineTo(cx - 12f * s, cy - 20f * s); path.lineTo(cx + 12f * s, cy - 20f * s)
                path.lineTo(cx + 30f * s, cy - 34f * s); path.lineTo(cx + 24f * s, cy - 16f * s); path.close()
                c.drawPath(path, paint)
                stroke.strokeWidth = 1.6f * s
                stroke.color = GOLD
                c.drawPath(path, stroke)
                stroke.strokeWidth = 2.5f * s
                c.drawLine(cx, cy - 16f * s, cx, cy + 80f * s, stroke)
                addStroke.strokeWidth = 1.8f * s
                for (i in -3..3) {
                    val x = cx + i * 12f * s
                    val y = cy + 68f * s + abs(i) * 1.5f * s
                    addStroke.color = alpha(0xFFFFD27A.toInt(), 0.35f + 0.6f * (0.5f + 0.5f * sin(time * 2.5f - i * 0.9f)))
                    c.drawLine(x - 3f * s, y - 4f * s, x + 3f * s, y + 4f * s, addStroke)
                    c.drawLine(x + 3f * s, y - 4f * s, x - 1f * s, y, addStroke)
                }
                glow(c, cx, cy + 2f * s, 12f * s, 0xFFD08CFF.toInt(), 0.6f + 0.2f * sin(time * 3f))
                paint.color = 0xFFE8C8FF.toInt()
                c.drawCircle(cx, cy + 2f * s, 3f * s, paint)
            }
            RobeStyle.SUN -> {
                // A radiant sun disc on the chest, rays turning slowly, gold trim on the hem.
                val sx = cx; val sy = cy + 4f * s
                addStroke.strokeWidth = 2.2f * s
                for (i in 0 until 12) {
                    val a = time * 0.6f + i * 0.5236f
                    val r0 = 9f * s; val r1 = (16f + 3f * sin(time * 3f + i)) * s
                    addStroke.color = alpha(0xFFFFD050.toInt(), 0.85f)
                    c.drawLine(sx + cos(a) * r0, sy + sin(a) * r0, sx + cos(a) * r1, sy + sin(a) * r1, addStroke)
                }
                glow(c, sx, sy, 22f * s, 0xFFFFC030.toInt(), 0.55f + 0.15f * sin(time * 2.4f))
                paint.color = 0xFFFFE89A.toInt()
                c.drawCircle(sx, sy, 7.5f * s, paint)
                stroke.strokeWidth = 1.6f * s
                stroke.color = GOLD
                c.drawCircle(sx, sy, 7.5f * s, stroke)
                stroke.strokeWidth = 3f * s
                c.drawLine(cx - 40f * s, cy + 70f * s, cx + 40f * s, cy + 70f * s, stroke)
                for (i in -3..3) glow(c, cx + i * 12f * s, cy + 66f * s, 3f * s, 0xFFFFF4C8.toInt(), 0.5f + 0.4f * sin(time * 3f + i))
            }
            RobeStyle.AURORA -> {
                // Flowing bands of green, teal and violet light across the cloth, with tiny stars.
                for (i in 0 until 4) {
                    val hue = 140f + i * 40f + 30f * sin(time * 0.8f + i * 1.3f)
                    addStroke.strokeWidth = (6f - i) * s
                    addStroke.color = alpha(SpellColors.hsv(hue, 0.7f, 1f), 0.4f + 0.2f * sin(time * 1.9f + i))
                    path.rewind()
                    val y0 = cy + (6f + i * 16f) * s
                    path.moveTo(cx - 34f * s, y0)
                    path.cubicTo(cx - 12f * s, y0 - 12f * s * sin(time + i), cx + 10f * s, y0 + 12f * s * sin(time * 1.3f + i), cx + 36f * s, y0 - 4f * s)
                    c.drawPath(path, addStroke)
                }
                for (i in 0 until 6) {
                    val tw = 0.5f + 0.5f * sin(time * 2.8f + i * 1.9f)
                    glow(c, cx + (((i * 29) % 50) - 25f) * s, cy + (((i * 41) % 70)) * s, (1.5f + tw * 2f) * s, 0xFFFFFFFF.toInt(), 0.4f + 0.5f * tw)
                }
                glow(c, cx, cy + 2f * s, 10f * s, 0xFF7AFFD8.toInt(), 0.6f)
            }
            RobeStyle.COSMIC -> {
                glow(c, cx - 8f * s, cy + 36f * s, 30f * s, glowC, 0.45f)
                glow(c, cx + 14f * s, cy + 56f * s, 24f * s, 0xFFFF6AD8.toInt(), 0.3f)
                for (i in 0 until 12) {
                    val px = cx + (((i * 37) % 60) - 30f) * s
                    val py = cy + (((i * 53) % 84) - 6f) * s
                    val tw = 0.5f + 0.5f * sin(time * 2.6f + i * 2.1f)
                    glow(c, px, py, (2f + tw * 2f) * s, 0xFFFFFFFF.toInt(), 0.5f + 0.5f * tw)
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Hats.
    // ------------------------------------------------------------------

    /** Draws the face again on top of a hood or a headdress. */
    private fun face(c: Canvas, cx: Float, cy: Float, s: Float, glowC: Int, r: Float = 13f) {
        paint.color = 0xFF0A0610.toInt()
        c.drawCircle(cx, cy - 26f * s, r * s, paint)
        glow(c, cx - 5.5f * s, cy - 26f * s, 9f * s, glowC, 0.9f)
        glow(c, cx + 5.5f * s, cy - 26f * s, 9f * s, glowC, 0.9f)
        add.color = alpha(glowC, 0.95f)
        c.drawCircle(cx - 5.5f * s, cy - 26f * s, 2f * s, add)
        c.drawCircle(cx + 5.5f * s, cy - 26f * s, 2f * s, add)
    }

    fun hat(c: Canvas, hat: Hat, cx: Float, cy: Float, s: Float, color: Int, glowC: Int, time: Float) {
        val sway = sin(time * 1.3f) * 5f * s
        when (hat) {
            Hat.CLASSIC -> {
                path.rewind()
                path.moveTo(cx - 24f * s, cy - 36f * s)
                path.quadTo(cx - 6f * s, cy - 62f * s, cx + 14f * s + sway, cy - 96f * s)
                path.quadTo(cx + 8f * s, cy - 62f * s, cx + 24f * s, cy - 36f * s)
                path.close()
                paint.shader = LinearGradient(cx, cy - 96f * s, cx, cy - 36f * s, lighten(color, 0.15f), darken(color, 0.35f), Shader.TileMode.CLAMP)
                c.drawPath(path, paint)
                paint.shader = null
                brim(c, cx, cy, s, darken(color, 0.45f), 38f)
                add.color = alpha(glowC, 0.8f)
                c.drawCircle(cx + 2f * s, cy - 50f * s, 2.4f * s, add)
            }
            Hat.APPRENTICE -> {
                // A short floppy cone whose tip droops to the side.
                path.rewind()
                path.moveTo(cx - 20f * s, cy - 36f * s)
                path.quadTo(cx - 10f * s, cy - 66f * s, cx + 6f * s, cy - 70f * s)
                path.quadTo(cx + 26f * s + sway * 0.6f, cy - 70f * s, cx + 30f * s + sway, cy - 54f * s)
                path.quadTo(cx + 16f * s, cy - 58f * s, cx + 20f * s, cy - 36f * s)
                path.close()
                paint.shader = LinearGradient(cx, cy - 70f * s, cx, cy - 36f * s, lighten(color, 0.3f), darken(color, 0.25f), Shader.TileMode.CLAMP)
                c.drawPath(path, paint)
                paint.shader = null
                paint.color = 0xFFF2EEE6.toInt()
                c.drawCircle(cx + 30f * s + sway, cy - 53f * s, 4.5f * s, paint)
                brim(c, cx, cy, s, darken(color, 0.4f), 28f)
            }
            Hat.HOOD -> {
                path.rewind()
                path.moveTo(cx - 28f * s, cy - 8f * s)
                path.quadTo(cx - 32f * s, cy - 50f * s, cx + 2f * s, cy - 58f * s)
                path.quadTo(cx + 18f * s + sway * 0.4f, cy - 62f * s, cx + 12f * s, cy - 70f * s + sway * 0.3f)
                path.quadTo(cx + 34f * s, cy - 48f * s, cx + 28f * s, cy - 8f * s)
                path.close()
                paint.shader = LinearGradient(cx, cy - 66f * s, cx, cy - 8f * s, lighten(color, 0.1f), darken(color, 0.45f), Shader.TileMode.CLAMP)
                c.drawPath(path, paint)
                paint.shader = null
                face(c, cx, cy, s, glowC, 13f)
            }
            Hat.WIDE -> {
                brim(c, cx, cy, s, darken(color, 0.5f), 54f, 14f)
                path.rewind()
                path.moveTo(cx - 20f * s, cy - 40f * s)
                path.quadTo(cx - 14f * s, cy - 70f * s, cx + 2f * s + sway * 0.5f, cy - 76f * s)
                path.quadTo(cx + 16f * s, cy - 66f * s, cx + 20f * s, cy - 40f * s)
                path.close()
                paint.shader = LinearGradient(cx, cy - 76f * s, cx, cy - 40f * s, lighten(color, 0.1f), darken(color, 0.4f), Shader.TileMode.CLAMP)
                c.drawPath(path, paint)
                paint.shader = null
                paint.color = darken(glowC, 0.3f)
                c.drawRect(cx - 19f * s, cy - 48f * s, cx + 19f * s, cy - 42f * s, paint)
            }
            Hat.STARRY -> {
                path.rewind()
                path.moveTo(cx - 22f * s, cy - 36f * s)
                path.lineTo(cx + 4f * s + sway * 0.4f, cy - 124f * s)
                path.lineTo(cx + 22f * s, cy - 36f * s)
                path.close()
                paint.shader = LinearGradient(cx, cy - 124f * s, cx, cy - 36f * s, 0xFF3A2A8A.toInt(), 0xFF140A3A.toInt(), Shader.TileMode.CLAMP)
                c.drawPath(path, paint)
                paint.shader = null
                brim(c, cx, cy, s, 0xFF100828.toInt(), 38f)
                val pts = floatArrayOf(-8f, -50f, 8f, -62f, -2f, -78f, 4f, -96f, -4f, -66f)
                for (i in 0 until pts.size / 2) star(c, cx + pts[i * 2] * s, cy + pts[i * 2 + 1] * s, 2.4f * s, 0xFFFFF0A0.toInt(), 0.6f + 0.4f * sin(time * 3f + i))
                // A crescent moon at the tip.
                glow(c, cx + 4f * s + sway * 0.4f, cy - 126f * s, 12f * s, 0xFFFFF0A0.toInt(), 0.8f)
            }
            Hat.DRAGON_CROWN -> crown(c, cx, cy - 42f * s, s, GOLD, 0xFFFF3A2A.toInt(), time)
            Hat.HORNS -> {
                for (side in listOf(-1f, 1f)) {
                    path.rewind()
                    path.moveTo(cx + side * 8f * s, cy - 36f * s)
                    path.quadTo(cx + side * 34f * s, cy - 44f * s, cx + side * 30f * s, cy - 78f * s)
                    path.quadTo(cx + side * 24f * s, cy - 52f * s, cx + side * 14f * s, cy - 30f * s)
                    path.close()
                    paint.shader = LinearGradient(cx, cy - 78f * s, cx, cy - 30f * s, 0xFF5A4A6A.toInt(), 0xFF140E1A.toInt(), Shader.TileMode.CLAMP)
                    c.drawPath(path, paint)
                    paint.shader = null
                    glow(c, cx + side * 30f * s, cy - 78f * s, 6f * s, glowC, 0.8f)
                }
            }
            Hat.ICE_CROWN -> {
                val hs = floatArrayOf(18f, 30f, 42f, 30f, 18f)
                for (i in 0 until 5) {
                    val x = cx + (i - 2) * 9f * s
                    path.rewind()
                    path.moveTo(x - 5f * s, cy - 38f * s); path.lineTo(x, cy - (38f + hs[i]) * s); path.lineTo(x + 5f * s, cy - 38f * s); path.close()
                    paint.color = alpha(ICE, 0.85f)
                    c.drawPath(path, paint)
                    addStroke.strokeWidth = 1.2f * s
                    addStroke.color = alpha(0xFFFFFFFF.toInt(), 0.7f)
                    c.drawLine(x, cy - 40f * s, x, cy - (36f + hs[i]) * s, addStroke)
                }
                paint.color = 0xFF8AD8F0.toInt()
                c.drawRect(cx - 24f * s, cy - 42f * s, cx + 24f * s, cy - 36f * s, paint)
                glow(c, cx, cy - 60f * s, 34f * s, ICE, 0.25f + 0.1f * sin(time * 2f))
            }
            Hat.NEMES -> {
                // A striped pharaoh headdress falling to the shoulders.
                path.rewind()
                path.moveTo(cx - 20f * s, cy - 44f * s)
                path.quadTo(cx, cy - 52f * s, cx + 20f * s, cy - 44f * s)
                path.lineTo(cx + 30f * s, cy - 2f * s); path.lineTo(cx + 16f * s, cy - 6f * s)
                path.lineTo(cx + 14f * s, cy - 24f * s); path.lineTo(cx - 14f * s, cy - 24f * s)
                path.lineTo(cx - 16f * s, cy - 6f * s); path.lineTo(cx - 30f * s, cy - 2f * s)
                path.close()
                paint.color = GOLD
                c.drawPath(path, paint)
                c.save()
                c.clipPath(path)
                paint.color = 0xFF2A4AA8.toInt()
                for (i in 0 until 8) c.drawRect(cx - 40f * s, cy - 44f * s + i * 6f * s, cx + 40f * s, cy - 41f * s + i * 6f * s, paint)
                c.restore()
                face(c, cx, cy, s, glowC, 12f)
                // Cobra on the brow.
                paint.color = GOLD
                c.drawCircle(cx, cy - 46f * s, 3.5f * s, paint)
                glow(c, cx, cy - 46f * s, 6f * s, 0xFFFF3A2A.toInt(), 0.8f)
            }
            Hat.FLAME -> {
                paint.color = 0xFF3A2010.toInt()
                c.drawRect(cx - 20f * s, cy - 42f * s, cx + 20f * s, cy - 36f * s, paint)
                for (i in -2..2) {
                    val x = cx + i * 8f * s
                    val h = (16f + 10f * sin(time * 9f + i * 2.3f) + (2 - abs(i)) * 6f) * s
                    path.rewind()
                    path.moveTo(x - 6f * s, cy - 40f * s)
                    path.quadTo(x - 5f * s, cy - 40f * s - h * 0.6f, x + sin(time * 6f + i) * 3f * s, cy - 40f * s - h)
                    path.quadTo(x + 5f * s, cy - 40f * s - h * 0.6f, x + 6f * s, cy - 40f * s)
                    path.close()
                    add.color = alpha(if (i % 2 == 0) FIRE else 0xFFFFD050.toInt(), 0.9f)
                    c.drawPath(path, add)
                }
                glow(c, cx, cy - 56f * s, 34f * s, FIRE, 0.45f)
            }
            Hat.LEAVES -> {
                for (i in 0 until 11) {
                    val a = 3.4f + i * 0.28f
                    val lx = cx + cos(a) * 18f * s
                    val ly = cy - 30f * s + sin(a) * 14f * s
                    leaf(c, lx, ly, 7f * s, a * 57.3f + 90f + sin(time * 2f + i) * 6f, if (i % 2 == 0) 0xFF4FB848.toInt() else 0xFF8ADA5A.toInt())
                }
                paint.color = 0xFFFF9AD0.toInt()
                c.drawCircle(cx - 12f * s, cy - 42f * s, 3.5f * s, paint)
                paint.color = 0xFFFFF0A0.toInt()
                c.drawCircle(cx + 10f * s, cy - 43f * s, 3f * s, paint)
            }
            Hat.HALO -> {
                val y = cy - 52f * s + sin(time * 2f) * 2f * s
                addStroke.strokeWidth = 4f * s
                addStroke.color = alpha(0xFFFFF0B0.toInt(), 0.95f)
                rect.set(cx - 22f * s, y - 6f * s, cx + 22f * s, y + 6f * s)
                c.drawOval(rect, addStroke)
                glow(c, cx, y, 40f * s, 0xFFFFF0B0.toInt(), 0.45f)
            }
            Hat.FEATHER -> {
                // A rounded cavalier hat with a long feather.
                rect.set(cx - 22f * s, cy - 64f * s, cx + 22f * s, cy - 30f * s)
                paint.color = darken(color, 0.25f)
                c.drawArc(rect, 180f, 180f, true, paint)
                brim(c, cx, cy, s, darken(color, 0.5f), 42f, 10f)
                paint.color = GOLD
                c.drawRect(cx - 21f * s, cy - 50f * s, cx + 21f * s, cy - 45f * s, paint)
                val fx = sin(time * 1.8f) * 4f * s
                path.rewind()
                path.moveTo(cx - 14f * s, cy - 48f * s)
                path.quadTo(cx - 40f * s, cy - 70f * s, cx - 52f * s + fx, cy - 100f * s)
                path.quadTo(cx - 30f * s, cy - 78f * s, cx - 8f * s, cy - 50f * s)
                path.close()
                paint.color = lighten(glowC, 0.3f)
                c.drawPath(path, paint)
                stroke.strokeWidth = 1.2f * s
                stroke.color = darken(glowC, 0.3f)
                c.drawLine(cx - 12f * s, cy - 49f * s, cx - 50f * s + fx, cy - 98f * s, stroke)
            }
            Hat.TITAN_CROWN -> {
                // A heavy crown of stone with fire, ice and lightning gems.
                crown(c, cx, cy - 42f * s, s * 1.15f, 0xFF8A7A6A.toInt(), 0xFFFF7A1A.toInt(), time)
                glow(c, cx - 13f * s, cy - 48f * s, 6f * s, 0xFF7FE0FF.toInt(), 0.7f + 0.3f * sin(time * 3f + 1f))
                glow(c, cx + 13f * s, cy - 48f * s, 6f * s, 0xFFFFF070.toInt(), 0.7f + 0.3f * sin(time * 3f + 2f))
                paint.color = 0xFF7FE0FF.toInt(); c.drawCircle(cx - 13f * s, cy - 48f * s, 2.6f * s, paint)
                paint.color = 0xFFFFF070.toInt(); c.drawCircle(cx + 13f * s, cy - 48f * s, 2.6f * s, paint)
            }
            Hat.SPHINX_EYE -> {
                // A golden circlet with a watching eye and a striped back cloth.
                paint.color = 0xFF2A4A9A.toInt()
                path.rewind()
                path.moveTo(cx - 22f * s, cy - 40f * s); path.lineTo(cx - 30f * s, cy - 4f * s)
                path.lineTo(cx + 30f * s, cy - 4f * s); path.lineTo(cx + 22f * s, cy - 40f * s); path.close()
                c.drawPath(path, paint)
                stroke.strokeWidth = 2.4f * s
                stroke.color = GOLD
                for (i in 0 until 4) c.drawLine(cx - 24f * s - i * 1.5f * s, cy - 32f * s + i * 8f * s, cx + 24f * s + i * 1.5f * s, cy - 32f * s + i * 8f * s, stroke)
                face(c, cx, cy, s, glowC, 13f)
                paint.color = GOLD
                c.drawRect(cx - 22f * s, cy - 44f * s, cx + 22f * s, cy - 38f * s, paint)
                rect.set(cx - 8f * s, cy - 56f * s, cx + 8f * s, cy - 46f * s)
                c.drawOval(rect, paint)
                val look = sin(time * 0.9f) * 2.5f * s
                paint.color = 0xFF1A1208.toInt()
                c.drawCircle(cx + look, cy - 51f * s, 2.8f * s, paint)
                glow(c, cx + look, cy - 51f * s, 8f * s, 0xFF4AD8FF.toInt(), 0.7f)
            }
            Hat.TWILIGHT_CROWN -> {
                // Half sun, half moon: a ring of rays on one side and a crescent on the other.
                val y = cy - 48f * s
                for (i in 0 until 6) {
                    val a = 3.4f + i * 0.2f
                    addStroke.strokeWidth = 2.6f * s
                    addStroke.color = alpha(0xFFFFB040.toInt(), 0.7f + 0.3f * sin(time * 3f + i))
                    c.drawLine(cx + cos(a) * 14f * s, y + sin(a) * 14f * s, cx + cos(a) * 26f * s, y + sin(a) * 26f * s, addStroke)
                }
                paint.color = 0xFFFFC060.toInt()
                rect.set(cx - 14f * s, y - 14f * s, cx + 14f * s, y + 14f * s)
                c.drawArc(rect, 90f, 180f, true, paint)
                paint.color = 0xFFB8C8FF.toInt()
                c.drawArc(rect, 270f, 180f, true, paint)
                paint.color = 0xFF1A1440.toInt()
                c.drawCircle(cx + 9f * s, y - 2f * s, 9f * s, paint)
                glow(c, cx, y, 30f * s, 0xFFFF8AD0.toInt(), 0.45f)
                paint.color = 0xFF3A2A6A.toInt()
                c.drawRect(cx - 20f * s, cy - 40f * s, cx + 20f * s, cy - 35f * s, paint)
            }
            Hat.PLUMED_BERET -> {
                // A soft beret tilted to one side, with a long plume.
                c.save()
                c.rotate(-12f, cx, cy - 44f * s)
                rect.set(cx - 30f * s, cy - 58f * s, cx + 26f * s, cy - 36f * s)
                paint.shader = LinearGradient(cx, cy - 58f * s, cx, cy - 36f * s, lighten(color, 0.2f), darken(color, 0.45f), Shader.TileMode.CLAMP)
                c.drawOval(rect, paint)
                paint.shader = null
                paint.color = darken(color, 0.55f)
                rect.set(cx - 22f * s, cy - 44f * s, cx + 22f * s, cy - 36f * s)
                c.drawRoundRect(rect, 4f * s, 4f * s, paint)
                paint.color = lighten(color, 0.1f)
                c.drawCircle(cx - 2f * s, cy - 58f * s, 3f * s, paint)
                c.restore()
                val fx = sin(time * 2.2f) * 3f * s
                path.rewind()
                path.moveTo(cx + 14f * s, cy - 48f * s)
                path.quadTo(cx + 34f * s, cy - 62f * s, cx + 48f * s + fx, cy - 80f * s)
                path.quadTo(cx + 30f * s, cy - 58f * s, cx + 18f * s, cy - 44f * s)
                path.close()
                paint.color = 0xFFF4F0E8.toInt()
                c.drawPath(path, paint)
                stroke.strokeWidth = 1f * s
                stroke.color = 0xFFB8B0A0.toInt()
                c.drawLine(cx + 16f * s, cy - 46f * s, cx + 46f * s + fx, cy - 78f * s, stroke)
            }
            Hat.SCHOLAR_CAP -> {
                // A square mortarboard with a swinging tassel.
                paint.color = darken(color, 0.6f)
                rect.set(cx - 18f * s, cy - 48f * s, cx + 18f * s, cy - 36f * s)
                c.drawRoundRect(rect, 3f * s, 3f * s, paint)
                path.rewind()
                path.moveTo(cx - 34f * s, cy - 50f * s); path.lineTo(cx, cy - 60f * s)
                path.lineTo(cx + 34f * s, cy - 50f * s); path.lineTo(cx, cy - 42f * s); path.close()
                paint.shader = LinearGradient(cx, cy - 60f * s, cx, cy - 42f * s, lighten(darken(color, 0.5f), 0.15f), darken(color, 0.75f), Shader.TileMode.CLAMP)
                c.drawPath(path, paint)
                paint.shader = null
                val sw = sin(time * 2.4f) * 6f * s
                stroke.strokeWidth = 1.5f * s
                stroke.color = GOLD
                c.drawLine(cx, cy - 51f * s, cx + 24f * s + sw * 0.3f, cy - 48f * s, stroke)
                c.drawLine(cx + 24f * s + sw * 0.3f, cy - 48f * s, cx + 26f * s + sw, cy - 30f * s, stroke)
                paint.color = GOLD
                rect.set(cx + 23f * s + sw, cy - 32f * s, cx + 29f * s + sw, cy - 22f * s)
                c.drawRoundRect(rect, 2f * s, 2f * s, paint)
                c.drawCircle(cx, cy - 51f * s, 2.2f * s, paint)
            }
            Hat.CORAL_CROWN -> {
                // Branches of coral with pearls; bubbles drift up from it.
                paint.color = 0xFF2A6A8A.toInt()
                c.drawRect(cx - 21f * s, cy - 42f * s, cx + 21f * s, cy - 36f * s, paint)
                stroke.strokeWidth = 4f * s
                for (i in -2..2) {
                    val bx = cx + i * 9f * s
                    val h = (22f + (2 - abs(i)) * 9f) * s
                    stroke.color = if (i % 2 == 0) 0xFFFF7A6A.toInt() else 0xFFFFA07A.toInt()
                    c.drawLine(bx, cy - 40f * s, bx + i * 2f * s, cy - 40f * s - h, stroke)
                    stroke.strokeWidth = 2.6f * s
                    c.drawLine(bx + i * 1f * s, cy - 40f * s - h * 0.5f, bx + (i + 1.5f) * 3f * s, cy - 40f * s - h * 0.75f, stroke)
                    stroke.strokeWidth = 4f * s
                }
                paint.color = 0xFFF8F4F0.toInt()
                for (i in -2..2 step 2) {
                    c.drawCircle(cx + i * 9f * s, cy - 39f * s, 2.6f * s, paint)
                    glow(c, cx + i * 9f * s, cy - 39f * s, 5f * s, 0xFFFFFFFF.toInt(), 0.5f)
                }
                for (i in 0 until 3) {
                    val tt = (time * 0.6f + i * 0.33f) % 1f
                    stroke.strokeWidth = 1.2f * s
                    stroke.color = alpha(0xFFBFF6FF.toInt(), 0.8f * (1f - tt))
                    c.drawCircle(cx + (i - 1) * 12f * s + sin(tt * 9f) * 3f * s, cy - 70f * s - tt * 30f * s, (2f + tt * 2f) * s, stroke)
                }
            }
            Hat.MOON_CIRCLET -> {
                // A silver circlet with a crescent jewel and two tiny stars.
                stroke.strokeWidth = 3f * s
                stroke.color = 0xFFD8E0F0.toInt()
                rect.set(cx - 20f * s, cy - 44f * s, cx + 20f * s, cy - 34f * s)
                c.drawArc(rect, 180f, 180f, false, stroke)
                val y = cy - 54f * s
                glow(c, cx, y, 24f * s, 0xFFCFE0FF.toInt(), 0.45f + 0.15f * sin(time * 2f))
                paint.color = 0xFFEAF0FF.toInt()
                c.drawCircle(cx, y, 9f * s, paint)
                paint.color = darken(color, 0.6f)
                c.drawCircle(cx + 4.5f * s, y - 2f * s, 8f * s, paint)
                star(c, cx - 16f * s, y - 4f * s, 2.6f * s, 0xFFFFFFFF.toInt(), 0.6f + 0.4f * sin(time * 3f))
                star(c, cx + 17f * s, y + 2f * s, 2f * s, 0xFFFFFFFF.toInt(), 0.6f + 0.4f * sin(time * 3f + 2f))
            }
            Hat.STORM_HOOD -> {
                path.rewind()
                path.moveTo(cx - 28f * s, cy - 8f * s)
                path.quadTo(cx - 32f * s, cy - 52f * s, cx, cy - 60f * s)
                path.quadTo(cx + 34f * s, cy - 52f * s, cx + 28f * s, cy - 8f * s)
                path.close()
                paint.shader = LinearGradient(cx, cy - 60f * s, cx, cy - 8f * s, 0xFF5A6A80.toInt(), 0xFF141A24.toInt(), Shader.TileMode.CLAMP)
                c.drawPath(path, paint)
                paint.shader = null
                face(c, cx, cy, s, glowC, 13f)
                // Little clouds on the crown and sparks crawling along the edge.
                for (i in -1..1) glow(c, cx + i * 12f * s, cy - 60f * s + abs(i) * 4f * s, 12f * s, 0xFF8090A8.toInt(), 0.55f)
                val seed = (time * 10f).toInt()
                addStroke.strokeWidth = 1.6f * s
                addStroke.color = alpha(0xFFD8F0FF.toInt(), 0.9f)
                for (k in 0 until 2) {
                    if ((seed + k) % 3 == 0) continue
                    val side = if (k == 0) -1f else 1f
                    var x = cx + side * 26f * s
                    var y = cy - 40f * s
                    path.rewind(); path.moveTo(x, y)
                    for (i in 0 until 3) { x += side * (((seed * 5 + i * 7) % 5) - 1f) * s; y += 7f * s; path.lineTo(x, y) }
                    c.drawPath(path, addStroke)
                }
            }
            Hat.PHOENIX_CROWN -> {
                crown(c, cx, cy - 42f * s, s, GOLD, 0xFFFF6A1A.toInt(), time)
                // Fiery feathers rise from the crown.
                for (i in -2..2) {
                    val a = -1.5708f + i * 0.32f
                    val len = (26f + (2 - abs(i)) * 6f + 3f * sin(time * 6f + i)) * s
                    val bx = cx + i * 7f * s
                    val by = cy - 56f * s
                    path.rewind()
                    path.moveTo(bx - 3f * s, by)
                    path.quadTo(bx + cos(a - 0.3f) * len * 0.6f, by + sin(a - 0.3f) * len * 0.6f, bx + cos(a) * len, by + sin(a) * len)
                    path.quadTo(bx + cos(a + 0.3f) * len * 0.6f, by + sin(a + 0.3f) * len * 0.6f, bx + 3f * s, by)
                    path.close()
                    add.color = alpha(if (i % 2 == 0) 0xFFFF7A1A.toInt() else 0xFFFFD050.toInt(), 0.9f)
                    c.drawPath(path, add)
                }
                glow(c, cx, cy - 70f * s, 36f * s, 0xFFFF8A20.toInt(), 0.45f + 0.15f * sin(time * 4f))
            }
            Hat.ARCHMAGE -> {
                // A tall, banded hat with a glowing crescent at the tip and runes on the cone.
                val tipX = cx + 10f * s + sway
                path.rewind()
                path.moveTo(cx - 26f * s, cy - 36f * s)
                path.quadTo(cx - 8f * s, cy - 70f * s, tipX, cy - 122f * s)
                path.quadTo(cx + 10f * s, cy - 70f * s, cx + 26f * s, cy - 36f * s)
                path.close()
                paint.shader = LinearGradient(cx, cy - 122f * s, cx, cy - 36f * s, 0xFF6A2AB8.toInt(), 0xFF1E0A3A.toInt(), Shader.TileMode.CLAMP)
                c.drawPath(path, paint)
                paint.shader = null
                stroke.strokeWidth = 3f * s
                stroke.color = GOLD
                c.drawLine(cx - 21f * s, cy - 46f * s, cx + 21f * s, cy - 46f * s, stroke)
                stroke.strokeWidth = 2f * s
                c.drawLine(cx - 14f * s, cy - 66f * s, cx + 15f * s, cy - 66f * s, stroke)
                addStroke.strokeWidth = 1.6f * s
                addStroke.color = alpha(0xFFFFD27A.toInt(), 0.5f + 0.4f * sin(time * 2.5f))
                for (i in -1..1) {
                    val x = cx + i * 8f * s
                    val y = cy - 56f * s
                    c.drawLine(x - 2f * s, y - 3f * s, x + 2f * s, y + 3f * s, addStroke)
                    c.drawLine(x + 2f * s, y - 3f * s, x, y, addStroke)
                }
                brim(c, cx, cy, s, 0xFF14062A.toInt(), 42f)
                stroke.strokeWidth = 1.6f * s
                stroke.color = GOLD
                rect.set(cx - 42f * s, cy - 42f * s, cx + 42f * s, cy - 31f * s)
                c.drawOval(rect, stroke)
                glow(c, tipX, cy - 124f * s, 16f * s, 0xFFFFE0A0.toInt(), 0.9f)
                paint.color = 0xFFFFF0C0.toInt()
                c.drawCircle(tipX, cy - 124f * s, 5f * s, paint)
                paint.color = 0xFF1E0A3A.toInt()
                c.drawCircle(tipX + 2.5f * s, cy - 125f * s, 4.4f * s, paint)
            }
            Hat.SUN_CROWN -> {
                // A golden crown with a blazing sun disc and long rays fanning above it.
                val sx = cx; val sy = cy - 66f * s
                addStroke.strokeWidth = 2.6f * s
                for (i in 0 until 9) {
                    val a = PI.toFloat() + 0.2f + i * 0.34f
                    val len = (24f + 6f * sin(time * 3f + i * 0.8f)) * s
                    addStroke.color = alpha(if (i % 2 == 0) 0xFFFFD050.toInt() else 0xFFFFF4C8.toInt(), 0.9f)
                    c.drawLine(sx + cos(a) * 12f * s, sy + sin(a) * 12f * s, sx + cos(a) * (12f * s + len), sy + sin(a) * (12f * s + len), addStroke)
                }
                glow(c, sx, sy, 34f * s, 0xFFFFC030.toInt(), 0.5f + 0.15f * sin(time * 2.5f))
                paint.shader = RadialGradient(sx, sy - 3f * s, 12f * s, 0xFFFFFBE0.toInt(), 0xFFFFB020.toInt(), Shader.TileMode.CLAMP)
                c.drawCircle(sx, sy, 11f * s, paint)
                paint.shader = null
                crown(c, cx, cy - 42f * s, s, GOLD, 0xFFFF7A1A.toInt(), time)
            }
            Hat.AURORA_HOOD -> {
                path.rewind()
                path.moveTo(cx - 28f * s, cy - 8f * s)
                path.quadTo(cx - 32f * s, cy - 50f * s, cx + 2f * s, cy - 58f * s)
                path.quadTo(cx + 18f * s + sway * 0.4f, cy - 62f * s, cx + 12f * s, cy - 72f * s + sway * 0.3f)
                path.quadTo(cx + 34f * s, cy - 48f * s, cx + 28f * s, cy - 8f * s)
                path.close()
                paint.shader = LinearGradient(cx, cy - 70f * s, cx, cy - 8f * s, 0xFF2A7A8A.toInt(), 0xFF061A24.toInt(), Shader.TileMode.CLAMP)
                c.drawPath(path, paint)
                paint.shader = null
                // Light bands drifting across the hood.
                for (i in 0 until 3) {
                    val hue = 150f + i * 50f + 25f * sin(time * 1.1f + i)
                    addStroke.strokeWidth = (3.4f - i * 0.6f) * s
                    addStroke.color = alpha(SpellColors.hsv(hue, 0.65f, 1f), 0.55f + 0.25f * sin(time * 2.2f + i * 1.4f))
                    val y0 = cy - (52f - i * 10f) * s
                    path.rewind()
                    path.moveTo(cx - 24f * s + i * 3f * s, y0 + 8f * s)
                    path.quadTo(cx, y0 - 6f * s * sin(time * 1.6f + i), cx + 24f * s - i * 3f * s, y0 + 8f * s)
                    c.drawPath(path, addStroke)
                }
                glow(c, cx + 12f * s + sway * 0.3f, cy - 72f * s, 9f * s, 0xFF9AFFE0.toInt(), 0.8f)
                face(c, cx, cy, s, glowC, 13f)
            }
            Hat.VOID_CROWN -> {
                for (i in 0 until 7) {
                    val a = -2.7f + i * 0.4f
                    val bx = cx + cos(a) * 18f * s
                    val by = cy - 30f * s + sin(a) * 14f * s
                    val tx = cx + cos(a) * 34f * s
                    val ty = cy - 30f * s + sin(a) * 34f * s
                    path.rewind()
                    path.moveTo(bx - 3f * s, by); path.lineTo(tx, ty); path.lineTo(bx + 3f * s, by); path.close()
                    paint.color = 0xFF0A0614.toInt()
                    c.drawPath(path, paint)
                    glow(c, tx, ty, (4f + 2f * sin(time * 3f + i)) * s, 0xFFB08CFF.toInt(), 0.95f)
                }
                for (i in 0 until 3) {
                    val a = time * 1.5f + i * 2.09f
                    glow(c, cx + cos(a) * 30f * s, cy - 40f * s + sin(a) * 8f * s, 7f * s, 0xFF2A1450.toInt(), 0.9f)
                }
            }
        }
    }

    private fun brim(c: Canvas, cx: Float, cy: Float, s: Float, color: Int, half: Float, h: Float = 11f) {
        paint.color = color
        rect.set(cx - half * s, cy - 42f * s, cx + half * s, cy - (42f - h) * s)
        c.drawOval(rect, paint)
    }

    private fun crown(c: Canvas, x: Float, y: Float, s: Float, color: Int, gem: Int, time: Float) {
        path.rewind()
        path.moveTo(x - 22f * s, y + 6f * s)
        path.lineTo(x - 22f * s, y - 12f * s); path.lineTo(x - 11f * s, y - 2f * s); path.lineTo(x, y - 18f * s)
        path.lineTo(x + 11f * s, y - 2f * s); path.lineTo(x + 22f * s, y - 12f * s); path.lineTo(x + 22f * s, y + 6f * s)
        path.close()
        paint.shader = LinearGradient(x, y - 18f * s, x, y + 6f * s, lighten(color, 0.3f), darken(color, 0.3f), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        paint.color = gem
        c.drawCircle(x, y, 3.5f * s, paint)
        glow(c, x, y, 9f * s, gem, 0.6f + 0.3f * sin(time * 3f))
    }

    // ------------------------------------------------------------------
    // Staffs.
    // ------------------------------------------------------------------

    fun staff(c: Canvas, staff: Staff, cx: Float, cy: Float, s: Float, glowC: Int, time: Float, casting: Float) {
        val pulse = 1f + 0.12f * sin(time * 5f) + casting * 0.6f
        var ox = cx + 56f * s
        var oy = cy - 60f * s
        var orb = 1f
        when (staff) {
            Staff.CLASSIC -> shaft(c, cx, cy, s, WOOD)
            Staff.WAND -> {
                stroke.strokeWidth = 3.5f * s
                stroke.color = 0xFF2A1A10.toInt()
                c.drawLine(cx + 46f * s, cy + 16f * s, cx + 64f * s, cy - 26f * s, stroke)
                stroke.color = BONE
                stroke.strokeWidth = 3.8f * s
                c.drawLine(cx + 61f * s, cy - 18f * s, cx + 64f * s, cy - 26f * s, stroke)
                ox = cx + 65f * s; oy = cy - 29f * s; orb = 0.55f
            }
            Staff.CRYSTAL -> {
                shaft(c, cx, cy, s, 0xFF6A5A7A.toInt())
                path.rewind()
                path.moveTo(ox, oy - 18f * s); path.lineTo(ox + 8f * s, oy); path.lineTo(ox, oy + 12f * s); path.lineTo(ox - 8f * s, oy); path.close()
                paint.color = alpha(lighten(glowC, 0.4f), 0.9f)
                c.drawPath(path, paint)
                orb = 0.8f
            }
            Staff.TWISTED -> {
                path.rewind()
                path.moveTo(cx + 52f * s, cy + 82f * s)
                for (i in 1..8) path.lineTo(cx + 52f * s + i * 0.5f * s + sin(i * 1.6f) * 4f * s, cy + 82f * s - i * 16.75f * s)
                stroke.strokeWidth = 5f * s
                stroke.color = 0xFF3A2414.toInt()
                c.drawPath(path, stroke)
                stroke.strokeWidth = 2.5f * s
                // Curled top.
                rect.set(ox - 10f * s, oy - 8f * s, ox + 10f * s, oy + 12f * s)
                c.drawArc(rect, 90f, 270f, false, stroke)
            }
            Staff.SCEPTER -> {
                stroke.strokeWidth = 5f * s
                stroke.color = GOLD
                c.drawLine(cx + 50f * s, cy + 34f * s, cx + 56f * s, cy - 40f * s, stroke)
                crown(c, ox, cy - 50f * s, s * 0.5f, GOLD, 0xFFFF3A6A.toInt(), time)
                oy = cy - 52f * s; orb = 0.7f
            }
            Staff.SKULL -> {
                shaft(c, cx, cy, s, BONE)
                paint.color = BONE
                c.drawCircle(ox, oy, 10f * s, paint)
                c.drawRect(ox - 6f * s, oy + 4f * s, ox + 6f * s, oy + 12f * s, paint)
                paint.color = 0xFF14080A.toInt()
                c.drawCircle(ox - 4f * s, oy - 1f * s, 2.8f * s, paint)
                c.drawCircle(ox + 4f * s, oy - 1f * s, 2.8f * s, paint)
                glow(c, ox - 4f * s, oy - 1f * s, 5f * s, glowC, 0.9f)
                glow(c, ox + 4f * s, oy - 1f * s, 5f * s, glowC, 0.9f)
                orb = 0.6f
            }
            Staff.ICE -> {
                shaft(c, cx, cy, s, 0xFF8AB8D0.toInt())
                for (i in -2..2) {
                    val a = -1.571f + i * 0.45f
                    path.rewind()
                    path.moveTo(ox - 3f * s, oy + 4f * s)
                    path.lineTo(ox + cos(a) * 20f * s, oy + sin(a) * 20f * s)
                    path.lineTo(ox + 3f * s, oy + 4f * s); path.close()
                    paint.color = alpha(ICE, 0.9f)
                    c.drawPath(path, paint)
                }
                orb = 0.7f
            }
            Staff.SNAKE -> {
                shaft(c, cx, cy, s, WOOD)
                path.rewind()
                for (i in 0..20) {
                    val t = i / 20f
                    val x = cx + 52f * s + t * 4f * s + sin(t * 18f + time * 2f) * 6f * s
                    val y = cy + 60f * s - t * 112f * s
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                stroke.strokeWidth = 3.5f * s
                stroke.color = 0xFF3A8A3A.toInt()
                c.drawPath(path, stroke)
                paint.color = 0xFF3A8A3A.toInt()
                rect.set(ox - 7f * s, oy + 2f * s, ox + 7f * s, oy + 10f * s)
                c.drawOval(rect, paint)
                glow(c, ox - 2f * s, oy + 5f * s, 3f * s, 0xFFFFE040.toInt(), 1f)
                oy -= 6f * s; orb = 0.6f
            }
            Staff.TRIDENT -> {
                shaft(c, cx, cy, s, 0xFF9AB0B8.toInt())
                stroke.strokeWidth = 3.5f * s
                stroke.color = 0xFFC8DCE4.toInt()
                c.drawLine(ox - 12f * s, oy + 8f * s, ox + 12f * s, oy + 8f * s, stroke)
                for (i in -1..1) c.drawLine(ox + i * 12f * s, oy + 8f * s, ox + i * 12f * s, oy - (14f + (1 - abs(i)) * 6f) * s, stroke)
                orb = 0.6f
            }
            Staff.BRANCH -> {
                shaft(c, cx, cy, s, 0xFF5A4024.toInt())
                for (i in 0 until 4) {
                    val y = cy + 40f * s - i * 26f * s
                    val side = if (i % 2 == 0) 1f else -1f
                    leaf(c, cx + 54f * s + side * 8f * s, y, 6f * s, side * 50f + sin(time * 2f + i) * 8f, 0xFF5CCB4A.toInt())
                }
                paint.color = 0xFFFF9AD0.toInt()
                for (i in 0 until 5) {
                    val a = i * 1.257f + time * 0.5f
                    c.drawCircle(ox + cos(a) * 5f * s, oy + sin(a) * 5f * s, 3.5f * s, paint)
                }
                orb = 0.7f
            }
            Staff.KEY -> {
                stroke.strokeWidth = 5f * s
                stroke.color = GOLD
                c.drawLine(cx + 52f * s, cy + 82f * s, cx + 56f * s, cy - 46f * s, stroke)
                c.drawLine(cx + 52f * s, cy + 70f * s, cx + 64f * s, cy + 70f * s, stroke)
                c.drawLine(cx + 52f * s, cy + 60f * s, cx + 62f * s, cy + 60f * s, stroke)
                stroke.strokeWidth = 4f * s
                c.drawCircle(ox, oy, 11f * s, stroke)
                orb = 0.75f
            }
            Staff.HOURGLASS -> {
                shaft(c, cx, cy, s, 0xFF8A6A2A.toInt())
                paint.color = 0xFF8A6A2A.toInt()
                c.drawRect(ox - 10f * s, oy - 16f * s, ox + 10f * s, oy - 13f * s, paint)
                c.drawRect(ox - 10f * s, oy + 13f * s, ox + 10f * s, oy + 16f * s, paint)
                paint.color = 0xAAE8F0FF.toInt()
                path.rewind()
                path.moveTo(ox - 8f * s, oy - 13f * s); path.lineTo(ox + 8f * s, oy - 13f * s); path.lineTo(ox, oy)
                path.lineTo(ox + 8f * s, oy + 13f * s); path.lineTo(ox - 8f * s, oy + 13f * s); path.lineTo(ox, oy); path.close()
                c.drawPath(path, paint)
                val sand = (time * 0.2f) % 1f
                paint.color = 0xFFFFD27A.toInt()
                c.drawRect(ox - 5f * s * (1f - sand), oy - 9f * s * (1f - sand), ox + 5f * s * (1f - sand), oy - 1f * s, paint)
                c.drawRect(ox - 7f * s * sand, oy + 13f * s - 9f * s * sand, ox + 7f * s * sand, oy + 13f * s, paint)
                orb = 0.5f
            }
            Staff.STORM -> {
                shaft(c, cx, cy, s, 0xFF3A3E4A.toInt())
                addStroke.strokeWidth = 2.2f * s
                addStroke.color = alpha(0xFFD8F0FF.toInt(), 0.95f)
                val seed = (time * 12f).toInt()
                for (k in 0 until 2) {
                    path.rewind()
                    path.moveTo(ox, oy)
                    var x = ox
                    var y = oy
                    for (i in 0 until 4) {
                        x += (((seed * 7 + i * 13 + k * 31) % 11) - 5f) * 2f * s
                        y -= (6f + i) * s
                        path.lineTo(x, y)
                    }
                    c.drawPath(path, addStroke)
                }
                glow(c, ox, oy, 26f * s, 0xFFB8E0FF.toInt(), 0.6f)
            }
            Staff.STAR -> {
                shaft(c, cx, cy, s, 0xFFD8C890.toInt())
                star(c, ox, oy, 12f * s * pulse, 0xFFFFF0A0.toInt(), 1f)
                orb = 0.6f
            }
            Staff.WINTER -> {
                // A long ice spear with a turning snowflake.
                shaft(c, cx, cy, s, 0xFFB8E8FF.toInt())
                c.save()
                c.rotate(time * 30f, ox, oy)
                addStroke.strokeWidth = 2.4f * s
                addStroke.color = alpha(ICE, 0.95f)
                for (i in 0 until 6) {
                    val a = i * 1.047f
                    val ex = ox + cos(a) * 15f * s
                    val ey = oy + sin(a) * 15f * s
                    c.drawLine(ox, oy, ex, ey, addStroke)
                    val mx = ox + cos(a) * 9f * s
                    val my = oy + sin(a) * 9f * s
                    c.drawLine(mx, my, mx + cos(a + 0.7f) * 5f * s, my + sin(a + 0.7f) * 5f * s, addStroke)
                    c.drawLine(mx, my, mx + cos(a - 0.7f) * 5f * s, my + sin(a - 0.7f) * 5f * s, addStroke)
                }
                c.restore()
                orb = 0.6f
            }
            Staff.WORLD_TREE -> {
                // A living trunk that splits into glowing branches.
                stroke.strokeWidth = 6f * s
                stroke.color = 0xFF5A3A1E.toInt()
                c.drawLine(cx + 52f * s, cy + 82f * s, cx + 56f * s, cy - 40f * s, stroke)
                stroke.strokeWidth = 3f * s
                for (i in -1..1) c.drawLine(cx + 56f * s, cy - 36f * s, ox + i * 14f * s, oy - 14f * s + abs(i) * 6f * s, stroke)
                for (i in -1..1) {
                    val lx = ox + i * 14f * s
                    val ly = oy - 14f * s + abs(i) * 6f * s
                    leaf(c, lx, ly - 3f * s, 6f * s, i * 30f + sin(time * 2f + i) * 10f, 0xFF7AE05A.toInt())
                    glow(c, lx, ly - 3f * s, 7f * s, 0xFFB0FF7A.toInt(), 0.5f + 0.3f * sin(time * 2.5f + i))
                }
                orb = 0.55f
            }
            Staff.COLOSSUS -> {
                // A stone hammer with a glowing rune.
                shaft(c, cx, cy, s, 0xFF5A4A3A.toInt())
                paint.shader = LinearGradient(ox, oy - 12f * s, ox, oy + 12f * s, 0xFFB0A090.toInt(), 0xFF5A5048.toInt(), Shader.TileMode.CLAMP)
                rect.set(ox - 18f * s, oy - 11f * s, ox + 18f * s, oy + 11f * s)
                c.drawRoundRect(rect, 3f * s, 3f * s, paint)
                paint.shader = null
                addStroke.strokeWidth = 2f * s
                addStroke.color = alpha(0xFFFFA040.toInt(), 0.6f + 0.4f * sin(time * 3f))
                c.drawLine(ox - 6f * s, oy - 6f * s, ox + 6f * s, oy + 6f * s, addStroke)
                c.drawLine(ox + 6f * s, oy - 6f * s, ox, oy, addStroke)
                orb = 0.45f
            }
            Staff.BIRCH -> {
                shaft(c, cx, cy, s, 0xFFE8E4D8.toInt())
                paint.color = 0xFF2A2420.toInt()
                for (i in 0 until 7) {
                    val y = cy + 72f * s - i * 19f * s
                    val x = cx + 52f * s + (82f - (y - cy) / s) / 134f * 4f * s
                    c.drawRect(x - 2.5f * s, y, x + (if (i % 2 == 0) 1f else 2.5f) * s, y + 1.6f * s, paint)
                }
                leaf(c, ox - 6f * s, oy + 8f * s, 4f * s, -40f + sin(time * 2f) * 8f, 0xFFB8E070.toInt())
                orb = 0.6f
            }
            Staff.GLASS -> {
                // A slender glass wand with light running inside it.
                stroke.strokeWidth = 3.2f * s
                stroke.color = 0x88E8F0FF.toInt()
                c.drawLine(cx + 46f * s, cy + 18f * s, cx + 64f * s, cy - 30f * s, stroke)
                val run = (time * 0.8f) % 1f
                glow(c, cx + 46f * s + 18f * s * run, cy + 18f * s - 48f * s * run, 5f * s, 0xFFE0D0FF.toInt(), 0.9f)
                path.rewind()
                path.moveTo(cx + 64f * s, cy - 42f * s); path.lineTo(cx + 70f * s, cy - 32f * s)
                path.lineTo(cx + 64f * s, cy - 26f * s); path.lineTo(cx + 58f * s, cy - 32f * s); path.close()
                paint.color = 0xCCF4F0FF.toInt()
                c.drawPath(path, paint)
                ox = cx + 64f * s; oy = cy - 33f * s; orb = 0.55f
            }
            Staff.MOON -> {
                shaft(c, cx, cy, s, 0xFFB8C4D8.toInt())
                // A crescent cradling the orb.
                stroke.strokeWidth = 4f * s
                stroke.color = 0xFFE8EEFF.toInt()
                rect.set(ox - 14f * s, oy - 14f * s, ox + 14f * s, oy + 14f * s)
                c.drawArc(rect, 20f, 140f, false, stroke)
                star(c, ox - 14f * s, oy - 10f * s, 2.4f * s, 0xFFFFFFFF.toInt(), 0.6f + 0.4f * sin(time * 3f))
                orb = 0.65f
            }
            Staff.DRAGON_FANG -> {
                shaft(c, cx, cy, s, 0xFF3A1A14.toInt())
                // Two curved fangs holding a burning gem.
                for (side in listOf(-1f, 1f)) {
                    path.rewind()
                    path.moveTo(ox + side * 3f * s, oy + 12f * s)
                    path.quadTo(ox + side * 16f * s, oy + 4f * s, ox + side * 8f * s, oy - 16f * s)
                    path.quadTo(ox + side * 9f * s, oy, ox, oy + 12f * s)
                    path.close()
                    paint.color = 0xFFEDE3CC.toInt()
                    c.drawPath(path, paint)
                }
                paint.color = 0xFFE0281A.toInt()
                rect.set(ox - 5f * s, oy - 7f * s, ox + 5f * s, oy + 7f * s)
                c.drawOval(rect, paint)
                glow(c, ox, oy, 14f * s, 0xFFFF5030.toInt(), 0.7f + 0.3f * sin(time * 4f))
                orb = 0.55f
            }
            Staff.PHOENIX -> {
                stroke.strokeWidth = 5f * s
                stroke.color = GOLD
                c.drawLine(cx + 52f * s, cy + 82f * s, cx + 56f * s, cy - 48f * s, stroke)
                // Golden wings spread from the head, flapping slowly, with flame on top.
                val flap = sin(time * 3f) * 0.2f
                for (side in listOf(-1f, 1f)) {
                    path.rewind()
                    path.moveTo(ox, oy + 6f * s)
                    path.quadTo(ox + side * 18f * s, oy - (4f + flap * 20f) * s, ox + side * 26f * s, oy - (16f + flap * 30f) * s)
                    path.quadTo(ox + side * 14f * s, oy - 2f * s, ox + side * 4f * s, oy + 10f * s)
                    path.close()
                    paint.shader = LinearGradient(ox, oy - 16f * s, ox, oy + 10f * s, 0xFFFFE070.toInt(), 0xFFE85A1A.toInt(), Shader.TileMode.CLAMP)
                    c.drawPath(path, paint)
                    paint.shader = null
                }
                for (i in 0 until 4) {
                    val tt = (time * 1.2f + i * 0.25f) % 1f
                    glow(c, ox + sin(tt * 8f + i) * 4f * s, oy - 6f * s - tt * 26f * s, (7f - tt * 5f) * s, if (i % 2 == 0) 0xFFFF8A20.toInt() else 0xFFFFD050.toInt(), 0.9f * (1f - tt))
                }
                orb = 0.7f
            }
            Staff.ARCHMAGE -> {
                // A dark staff with gold bands, a tall crystal and two rune rings turning around it.
                shaft(c, cx, cy, s, 0xFF2A1440.toInt())
                stroke.strokeWidth = 6f * s
                stroke.color = GOLD
                for (i in 0 until 3) {
                    val y = cy + (40f - i * 34f) * s
                    c.drawLine(cx + 52.5f * s + i * 0.9f * s, y, cx + 53f * s + i * 0.9f * s, y + 3f * s, stroke)
                }
                path.rewind()
                path.moveTo(ox, oy - 22f * s); path.lineTo(ox + 7f * s, oy); path.lineTo(ox, oy + 10f * s); path.lineTo(ox - 7f * s, oy); path.close()
                paint.color = alpha(0xFFE8C8FF.toInt(), 0.92f)
                c.drawPath(path, paint)
                addStroke.strokeWidth = 1.6f * s
                for (k in 0 until 2) {
                    val r = (18f + k * 6f) * s
                    val rot = time * (if (k == 0) 1.6f else -1.1f)
                    rect.set(ox - r, oy - r * 0.35f, ox + r, oy + r * 0.35f)
                    addStroke.color = alpha(0xFFD08CFF.toInt(), 0.7f)
                    c.drawOval(rect, addStroke)
                    for (i in 0 until 5) {
                        val a = rot + i * 1.2566f
                        glow(c, ox + cos(a) * r, oy + sin(a) * r * 0.35f, 3.5f * s, 0xFFFFD27A.toInt(), 0.9f)
                    }
                }
                orb = 0.8f
            }
            Staff.SUN -> {
                // A white-gold staff crowned by a sun disc with turning rays.
                shaft(c, cx, cy, s, 0xFFF0E0B0.toInt())
                stroke.strokeWidth = 6.5f * s
                stroke.color = GOLD
                c.drawLine(cx + 53f * s, cy - 30f * s, cx + 53.5f * s, cy - 26f * s, stroke)
                c.drawLine(cx + 52.5f * s, cy + 20f * s, cx + 53f * s, cy + 24f * s, stroke)
                addStroke.strokeWidth = 2.4f * s
                for (i in 0 until 10) {
                    val a = time * 1.2f + i * 0.6283f
                    val r1 = (19f + 4f * sin(time * 4f + i)) * s
                    addStroke.color = alpha(0xFFFFD050.toInt(), 0.9f)
                    c.drawLine(ox + cos(a) * 10f * s, oy + sin(a) * 10f * s, ox + cos(a) * r1, oy + sin(a) * r1, addStroke)
                }
                paint.shader = RadialGradient(ox, oy - 2f * s, 10f * s, 0xFFFFFBE0.toInt(), 0xFFFFB020.toInt(), Shader.TileMode.CLAMP)
                c.drawCircle(ox, oy, 9f * s, paint)
                paint.shader = null
                orb = 0.85f
            }
            Staff.AURORA -> {
                // A pale birch staff with ribbons of northern light curling around its tip.
                shaft(c, cx, cy, s, 0xFFD8E4E8.toInt())
                for (i in 0 until 3) {
                    val hue = 150f + i * 55f + 25f * sin(time + i)
                    addStroke.strokeWidth = (3.2f - i * 0.5f) * s
                    addStroke.color = alpha(SpellColors.hsv(hue, 0.7f, 1f), 0.7f)
                    path.rewind()
                    for (j in 0..12) {
                        val t = j / 12f
                        val x = ox + sin(t * 9f + time * 3f + i * 2.1f) * (6f + t * 8f) * s
                        val y = oy + 30f * s - t * 52f * s
                        if (j == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    c.drawPath(path, addStroke)
                }
                path.rewind()
                path.moveTo(ox, oy - 14f * s); path.lineTo(ox + 6f * s, oy); path.lineTo(ox, oy + 8f * s); path.lineTo(ox - 6f * s, oy); path.close()
                paint.color = alpha(0xFFC8FFF0.toInt(), 0.9f)
                c.drawPath(path, paint)
                orb = 0.75f
            }
            Staff.COMET -> {
                // A dark iron staff; a blazing comet circles the crystal, its tail streaming behind it.
                shaft(c, cx, cy, s, 0xFF2A3040.toInt())
                paint.color = 0xFFDDEEFF.toInt()
                c.drawCircle(ox, oy, 6f * s, paint)
                for (k in 0 until 10) {
                    val a = time * 2.4f - k * 0.16f
                    val r = 20f * s
                    glow(c, ox + cos(a) * r, oy + sin(a) * r * 0.6f, (7f - k * 0.55f) * s,
                        if (k < 2) 0xFFFFFFFF.toInt() else 0xFF8CC8FF.toInt(), 0.95f * (1f - k / 10f))
                }
                for (i in 0 until 4) {
                    val tt = (time * 0.7f + i * 0.25f) % 1f
                    glow(c, ox + sin(i * 2.3f) * 26f * s, oy - 30f * s + tt * 50f * s, 2.5f * s, 0xFFFFFFFF.toInt(), 0.8f * sin(tt * PI.toFloat()))
                }
                orb = 0.9f
            }
            Staff.PRISM -> {
                // A silver staff holding a floating prism that splits its light into turning rainbow beams.
                shaft(c, cx, cy, s, 0xFFB8C0D0.toInt())
                for (i in 0 until 6) {
                    val a = time * 0.8f + i * 1.0472f
                    addStroke.strokeWidth = 2.2f * s
                    addStroke.color = alpha(SpellColors.hsv(i * 60f, 0.8f, 1f), 0.5f + 0.3f * sin(time * 3f + i))
                    c.drawLine(ox, oy, ox + cos(a) * 30f * s, oy + sin(a) * 30f * s, addStroke)
                }
                val bob = sin(time * 2f) * 2f * s
                path.rewind()
                path.moveTo(ox, oy - 13f * s + bob); path.lineTo(ox + 10f * s, oy + 7f * s + bob); path.lineTo(ox - 10f * s, oy + 7f * s + bob); path.close()
                paint.shader = LinearGradient(ox - 10f * s, oy, ox + 10f * s, oy, 0xFFFFFFFF.toInt(), 0xFFA8D8FF.toInt(), Shader.TileMode.CLAMP)
                c.drawPath(path, paint)
                paint.shader = null
                stroke.strokeWidth = 1.4f * s
                stroke.color = 0xFFFFFFFF.toInt()
                c.drawPath(path, stroke)
                orb = 0.8f
            }
            Staff.EMBER -> {
                shaft(c, cx, cy, s, 0xFF2A1810.toInt())
                for (i in 0 until 5) {
                    val tt = (time * 0.9f + i * 0.2f) % 1f
                    glow(c, ox + sin(tt * 7f + i) * 6f * s, oy - tt * 34f * s, (6f - tt * 4f) * s, if (i % 2 == 0) FIRE else 0xFFFFD050.toInt(), 0.9f * (1f - tt))
                }
                glow(c, ox, oy, 20f * s, FIRE, 0.7f)
            }
        }
        // The orb (or the staff's own glow), with the staff's own tip color pulsing in its heart.
        glow(c, ox, oy, 46f * s * pulse * orb, glowC, 0.6f)
        glow(c, ox, oy, 18f * s * pulse * orb, glowC, 1f)
        val beat = 0.5f + 0.5f * sin(time * 3.3f)
        glow(c, ox, oy, 11f * s * orb * (1f + 0.25f * beat), staff.tip, 0.45f + 0.35f * beat)
        if (casting > 0f) glow(c, ox, oy, 70f * s * casting, staff.tip, 0.55f * casting)
        // Epic and legendary staffs: sparks circling the crystal.
        val sparks = when (staff.rarity) { Rarity.EPIC -> 2; Rarity.LEGENDARY -> 4; else -> 0 }
        for (i in 0 until sparks) {
            val a = time * 2.6f + i * (2f * PI.toFloat() / sparks)
            val r = (15f + 3f * sin(time * 4f + i)) * s * orb.coerceAtLeast(0.7f)
            val front = sin(a) > 0f
            glow(c, ox + cos(a) * r, oy + sin(a) * r * 0.4f, (if (front) 4.5f else 3f) * s, lighten(staff.tip, 0.3f), if (front) 0.95f else 0.5f)
        }
        add.color = 0xFFFFFFFF.toInt()
        c.drawCircle(ox, oy, 4.5f * s * pulse * orb, add)
    }

    /** Silver, gold or glowing gold trim: each rarity is finer than the last. */
    private fun trimColor(r: Rarity): Int = when (r) {
        Rarity.COMMON -> 0
        Rarity.RARE -> 0xFFC8D4E8.toInt()
        Rarity.EPIC, Rarity.LEGENDARY -> GOLD
    }

    /** A point on the quadratic curve p0 → p1 → p2 at [t]. */
    private fun quad(p0: Float, p1: Float, p2: Float, t: Float) = (1 - t) * (1 - t) * p0 + 2 * (1 - t) * t * p1 + t * t * p2

    /**
     * Cloth detail over the robe body (still in [path]): shading at the sides, folds falling from the
     * belt and swaying with the hem, and the rarity's trim: silver for rare, gold with embroidery for
     * epic, and glowing runes along the hem for legendary.
     */
    private fun fabric(c: Canvas, robe: RobeStyle, cx: Float, cy: Float, s: Float, glowC: Int, time: Float, bottom: Float, hw: Float, sway: Float) {
        c.save()
        c.clipPath(path)
        // Light from the front-left: the cloth turns away at both edges.
        paint.shader = LinearGradient(
            cx - hw * s, 0f, cx + hw * s, 0f,
            intArrayOf(0x70000000, 0x00000000, 0x1CFFFFFF, 0x00000000, 0x8C000000.toInt()),
            floatArrayOf(0f, 0.28f, 0.42f, 0.6f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(cx - (hw + 8f) * s, cy - 20f * s, cx + (hw + 8f) * s, cy + (bottom + 30f) * s, paint)
        paint.shader = null
        // Folds: a shadow crease with a lit edge beside it.
        for (i in intArrayOf(-2, -1, 1, 2)) {
            val x0 = cx + i * 8f * s
            val x1 = cx + i * 17f * s + sway * (0.7f + 0.12f * i)
            path.rewind()
            path.moveTo(x0, cy + 24f * s)
            path.quadTo(x0 + (x1 - x0) * 0.25f, cy + bottom * 0.62f * s, x1, cy + (bottom + 8f) * s)
            stroke.strokeWidth = 2.6f * s
            stroke.color = 0x40000000
            c.drawPath(path, stroke)
            path.offset(2.2f * s, 0f)
            stroke.strokeWidth = 1.2f * s
            stroke.color = 0x22FFFFFF
            c.drawPath(path, stroke)
        }
        // Chest creases under the collar.
        stroke.strokeWidth = 1.6f * s
        stroke.color = 0x30000000
        for (i in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(cx + i * 6f * s, cy - 4f * s)
            path.quadTo(cx + i * 12f * s, cy + 4f * s, cx + i * 10f * s, cy + 14f * s)
            c.drawPath(path, stroke)
        }
        val trim = trimColor(robe.rarity)
        if (trim != 0) {
            val wavyHem = robe == RobeStyle.SHADOW || robe == RobeStyle.TIDE
            if (!wavyHem) {
                // The hem band follows the swaying hem.
                val lx = cx - hw * s + sway * 0.5f; val rx = cx + hw * s + sway * 0.5f
                val ey = cy + (bottom - 5f) * s; val my = cy + (bottom + 5f) * s
                path.rewind()
                path.moveTo(rx, ey); path.quadTo(cx + sway, my, lx, ey)
                stroke.strokeWidth = (if (robe.rarity == Rarity.RARE) 3.5f else 5f) * s
                stroke.color = trim
                c.drawPath(path, stroke)
                stroke.strokeWidth = 1f * s
                stroke.color = darken(trim, 0.45f)
                path.offset(0f, -3.4f * s)
                c.drawPath(path, stroke)
                if (robe.rarity >= Rarity.EPIC) {
                    // Embroidery: a row of little diamonds above the band.
                    paint.color = trim
                    val n = 9
                    for (k in 1 until n) {
                        val t = k / n.toFloat()
                        val x = quad(rx, cx + sway, lx, t)
                        val y = quad(ey, my, ey, t) - 9f * s
                        path.rewind()
                        path.moveTo(x, y - 2.6f * s); path.lineTo(x + 2f * s, y); path.lineTo(x, y + 2.6f * s); path.lineTo(x - 2f * s, y); path.close()
                        c.drawPath(path, paint)
                    }
                }
                if (robe.rarity == Rarity.LEGENDARY) {
                    // Glowing runes woven into the band, lighting up one after another.
                    addStroke.strokeWidth = 1.5f * s
                    val n = 7
                    for (k in 1 until n) {
                        val t = k / n.toFloat()
                        val x = quad(rx, cx + sway, lx, t)
                        val y = quad(ey, my, ey, t) + 0.5f * s
                        val lit = 0.45f + 0.55f * (0.5f + 0.5f * sin(time * 2.4f - k * 0.9f))
                        addStroke.color = alpha(lighten(glowC, 0.4f), lit)
                        rune(c, x, y, 3.2f * s, k)
                        glow(c, x, y, 7f * s, glowC, lit * 0.35f)
                    }
                }
            }
            // The collar: a V of trim, with a glowing gem for epic and legendary.
            stroke.strokeWidth = 2.6f * s
            stroke.color = trim
            path.rewind()
            path.moveTo(cx - 19f * s, cy - 16f * s); path.lineTo(cx, cy + 4f * s); path.lineTo(cx + 19f * s, cy - 16f * s)
            c.drawPath(path, stroke)
            if (robe.rarity >= Rarity.EPIC) {
                paint.color = robe.rarity.color
                c.drawCircle(cx, cy + 4f * s, 2.8f * s, paint)
                glow(c, cx, cy + 4f * s, 9f * s, robe.rarity.color, 0.55f + 0.3f * sin(time * 3f))
            }
        }
        c.restore()
    }

    /** A small glowing rune glyph (one of four shapes), drawn with [addStroke]. */
    private fun rune(c: Canvas, x: Float, y: Float, r: Float, kind: Int) {
        when (kind % 4) {
            0 -> { c.drawLine(x, y - r, x, y + r, addStroke); c.drawLine(x, y - r * 0.2f, x + r * 0.8f, y - r, addStroke) }
            1 -> { c.drawCircle(x, y, r * 0.7f, addStroke); c.drawLine(x - r, y, x + r, y, addStroke) }
            2 -> { path.rewind(); path.moveTo(x, y - r); path.lineTo(x + r, y + r); path.lineTo(x - r, y + r); path.close(); c.drawPath(path, addStroke) }
            else -> { c.drawLine(x - r, y - r, x + r, y + r, addStroke); c.drawLine(x + r, y - r, x - r, y + r, addStroke); c.drawLine(x - r, y, x + r, y, addStroke) }
        }
    }

    /**
     * A matching set's aura, drawn behind the wizard: a two-colored ring turning at the feet and
     * soft flames of the set's colors rising around the body.
     */
    fun setAura(c: Canvas, set: GearSet, cx: Float, cy: Float, footY: Float, s: Float, time: Float) {
        glow(c, cx, cy + 10f * s, 120f * s, set.aura, 0.22f + 0.06f * sin(time * 2f))
        rect.set(cx - 74f * s, footY + 44f * s, cx + 74f * s, footY + 70f * s)
        addStroke.strokeWidth = 3f * s
        val turn = time * 70f
        for (k in 0 until 3) {
            addStroke.color = alpha(set.aura, 0.75f)
            c.drawArc(rect, turn + k * 120f, 70f, false, addStroke)
            addStroke.color = alpha(set.aura2, 0.6f)
            c.drawArc(rect, -turn * 1.3f + k * 120f + 40f, 30f, false, addStroke)
        }
        for (i in 0 until 7) {
            val t = ((time * 0.45f + i / 7f) % 1f)
            val x = cx + sin(i * 2.3f) * 46f * s + sin(time * 2f + i) * 5f * s
            val y = footY + 58f * s - t * 160f * s
            val a = 0.55f * sin(t * PI.toFloat())
            glow(c, x, y, (16f - 9f * t) * s, if (i % 2 == 0) set.aura else set.aura2, a)
        }
    }

    /**
     * Floating runes circling legendary gear and motes rising from it. Pieces behind the wizard are
     * drawn first ([front] false), the rest over the body. Epic gear gets a few motes only.
     */
    fun legendary(c: Canvas, gear: Gear, cx: Float, cy: Float, s: Float, glowC: Int, time: Float, front: Boolean) {
        val top = gear.topRarity
        if (top < Rarity.EPIC) return
        val gold = Rarity.LEGENDARY.color
        if (top == Rarity.LEGENDARY) {
            val n = 6
            addStroke.strokeWidth = 1.8f * s
            for (i in 0 until n) {
                val a = time * 0.9f + i * (2f * PI.toFloat() / n)
                if ((sin(a) > 0f) != front) continue
                val x = cx + cos(a) * 66f * s
                val y = cy + 10f * s + sin(a) * 18f * s + sin(time * 2f + i) * 6f * s
                val depth = if (front) 1f else 0.5f
                addStroke.color = alpha(if (i % 2 == 0) gold else lighten(glowC, 0.3f), 0.85f * depth)
                rune(c, x, y, 5f * s * (0.8f + 0.2f * depth), i)
                glow(c, x, y, 12f * s, if (i % 2 == 0) gold else glowC, 0.35f * depth)
            }
        }
        if (!front) return
        val motes = if (top == Rarity.LEGENDARY) 9 else 4
        for (i in 0 until motes) {
            val t = ((time * 0.33f + i / motes.toFloat()) % 1f)
            val x = cx + sin(i * 1.9f) * 40f * s + sin(time * 1.5f + i * 2f) * 8f * s
            val y = cy + 76f * s - t * 140f * s
            glow(c, x, y, (5f - 2f * t) * s, if (i % 3 == 0) gold else glowC, 0.8f * sin(t * PI.toFloat()))
        }
    }

    /** Robes with cloth of their own color, whatever the wizard's robe color (top, bottom). */
    private fun fixedCloth(robe: RobeStyle): Pair<Int, Int>? = when (robe) {
        RobeStyle.FOREST -> 0xFF3A7A38.toInt() to 0xFF0C2410.toInt()
        RobeStyle.MOON -> 0xFF24346A.toInt() to 0xFF060A1E.toInt()
        RobeStyle.DRAGON_SCALE -> 0xFF8A2018.toInt() to 0xFF220604.toInt()
        RobeStyle.STORM -> 0xFF4A5A70.toInt() to 0xFF10161E.toInt()
        RobeStyle.PHOENIX -> 0xFFD8601E.toInt() to 0xFF4A1006.toInt()
        RobeStyle.ARCHMAGE -> 0xFF5A22A0.toInt() to 0xFF14062A.toInt()
        RobeStyle.SUN -> 0xFFFFF0C0.toInt() to 0xFFE0A030.toInt()
        RobeStyle.AURORA -> 0xFF1E5A6A.toInt() to 0xFF06141E.toInt()
        else -> null
    }

    private fun shaft(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        stroke.strokeWidth = 5f * s
        stroke.color = color
        c.drawLine(cx + 52f * s, cy + 82f * s, cx + 56f * s, cy - 52f * s, stroke)
    }

    // ------------------------------------------------------------------
    // Shapes.
    // ------------------------------------------------------------------

    private fun star(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) {
        path.rewind()
        for (i in 0 until 10) {
            val rr = if (i % 2 == 0) r else r * 0.45f
            val ang = -1.5708f + i * 0.6283f
            if (i == 0) path.moveTo(x + cos(ang) * rr, y + sin(ang) * rr) else path.lineTo(x + cos(ang) * rr, y + sin(ang) * rr)
        }
        path.close()
        add.color = alpha(color, a)
        c.drawPath(path, add)
        glow(c, x, y, r * 2.2f, color, a * 0.4f)
    }

    private fun leaf(c: Canvas, x: Float, y: Float, r: Float, rot: Float, color: Int) {
        c.save()
        c.rotate(rot, x, y)
        path.rewind()
        path.moveTo(x, y - r)
        path.quadTo(x + r * 0.7f, y, x, y + r)
        path.quadTo(x - r * 0.7f, y, x, y - r)
        paint.color = color
        c.drawPath(path, paint)
        c.restore()
    }

    @Suppress("unused")
    private fun radial(x: Float, y: Float, r: Float, a: Int, b: Int) = RadialGradient(x, y, r, a, b, Shader.TileMode.CLAMP)
}
